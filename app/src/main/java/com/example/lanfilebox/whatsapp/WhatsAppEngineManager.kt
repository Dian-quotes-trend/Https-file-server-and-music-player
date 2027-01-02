package com.example.lanfilebox.whatsapp

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.StatFs
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONObject

/**
 * Self-installing lifecycle & provisioning manager for the local WhatsApp Node.js 20+ engine.
 *
 * Uses a versioned runtime manifest published through GitHub Releases, validates SHA-256
 * checksums before extraction, extracts safely into app-private storage, swaps atomically
 * with automatic rollback on failure, and NEVER deletes auth/, store/, or media/.
 *
 * Note on Android 10+ (API 29+): SELinux W^X forbids dlopen() of .so libraries from writable
 * app data directories. Bundled APK nativeLibraryDir libs load cleanly via System.loadLibrary();
 * downloaded .so packages are verified honestly and report an actionable notice when W^X applies.
 */
object WhatsAppEngineManager {
  const val PINNED_RUNTIME_TAG = "wa-runtime-1.1.0"
  const val DEFAULT_MANIFEST_URL =
    "https://github.com/${WhatsAppArchiveVerifier.REPO_SLUG}/releases/download/$PINNED_RUNTIME_TAG/runtime-manifest.json"
  const val DEFAULT_RELEASES_API_URL =
    "https://api.github.com/repos/${WhatsAppArchiveVerifier.REPO_SLUG}/releases?per_page=30"
  private const val STATE_FILE_NAME = "state.json"
  private const val EXTRA_STORAGE_BUFFER_BYTES = 32L * 1024L * 1024L
  private const val MAX_REDIRECTS = 5
  private const val CONNECT_TIMEOUT_MS = 10_000
  private const val READ_TIMEOUT_MS = 30_000

  private val _snapshot = MutableStateFlow(EngineManagerSnapshot())
  val snapshot: StateFlow<EngineManagerSnapshot> = _snapshot.asStateFlow()

  private val installingLock = AtomicBoolean(false)
  private val cancelRequested = AtomicBoolean(false)
  @Volatile private var activeWorker: Thread? = null

  // Injectable overrides strictly for unit testing without live GitHub/WhatsApp servers.
  @Volatile internal var testManifestUrlOverride: String? = null
  @Volatile internal var testReleasesApiUrlOverride: String? = null
  @Volatile internal var testAllowInsecureLoopback: Boolean = false
  @Volatile internal var testSupportedAbisOverride: Array<String>? = null
  @Volatile internal var testFreeBytesOverride: Long? = null
  @Volatile internal var testHasInternetOverride: Boolean? = null
  @Volatile internal var testHealthCheckOverride: ((Context) -> Boolean)? = null
  @Volatile internal var testStatusFetchOverride: ((Context) -> Pair<Int, String>)? = null
  @Volatile internal var testStartEngineOverride: ((Context) -> Unit)? = null
  @Volatile internal var testStopEngineOverride: ((Context) -> Unit)? = null
  @Volatile var lastResolvedRuntimeTag: String = PINNED_RUNTIME_TAG
    private set
  @Volatile var lastUsedFallbackRuntime: Boolean = false
    private set

  fun resetForTest() {
    cancelRequested.set(true)
    activeWorker?.interrupt()
    activeWorker = null
    installingLock.set(false)
    cancelRequested.set(false)
    testManifestUrlOverride = null
    testReleasesApiUrlOverride = null
    testAllowInsecureLoopback = false
    testSupportedAbisOverride = null
    testFreeBytesOverride = null
    testHasInternetOverride = null
    testHealthCheckOverride = null
    testStatusFetchOverride = null
    testStartEngineOverride = null
    testStopEngineOverride = null
    lastResolvedRuntimeTag = PINNED_RUNTIME_TAG
    lastUsedFallbackRuntime = false
    _snapshot.value = EngineManagerSnapshot()
  }

  fun initialize(context: Context): EngineManagerSnapshot {
    val appCtx = context.applicationContext
    val layout = WhatsAppKeystoreManager.ensureStorageLayout(appCtx)
    val abi = detectPrimaryAbi()
    val abiOk = isSupportedAbi(abi)
    val freeBytes = queryFreeStorageBytes(layout.rootDir)
    val persisted = loadPersistedRecord(layout.installationDir)
    val check = WhatsAppNodeBridge.inspectRuntime(appCtx)
    val wxNotice = computeWxNotice(check)

    val effectiveInstalled =
      when {
        check.hasBundledNativeLibs && check.hasToolkitAssets && check.hasNodeModules -> {
          persisted ?: InstalledRuntimeRecord(
            runtimeVersion = "bundled",
            nodeVersion = "20+",
            toolkitVersion = "1.0.0",
            abi = abi,
            sha256 = "",
            installedAtMs = System.currentTimeMillis(),
            sourceMode = "bundled_apk",
          )
        }
        check.available && persisted != null -> persisted
        else -> null
      }

    val crashReport = WhatsAppStartupDiagnostics.inspectPreviousRun(appCtx)
    val crashLatched = WhatsAppStartupDiagnostics.isCrashLatched(appCtx) && crashReport != null
    val liveEngineState = WhatsAppApiClient.state.value.engineState
    val nextState =
      when {
        installingLock.get() -> _snapshot.value.state
        effectiveInstalled != null && liveEngineState == "running" -> EngineInstallState.RUNNING
        effectiveInstalled != null && liveEngineState == "starting" -> EngineInstallState.STARTING
        crashLatched -> EngineInstallState.INSTALLATION_FAILED
        persisted != null && !check.available -> EngineInstallState.RUNTIME_MISSING
        effectiveInstalled != null -> {
          val dismissed = _snapshot.value.updateDismissedVersion
          val upd = _snapshot.value.availableUpdate
          if (upd != null && upd.runtimeVersion != dismissed &&
            WhatsAppArchiveVerifier.compareVersions(effectiveInstalled.runtimeVersion, upd.runtimeVersion) < 0
          ) {
            EngineInstallState.UPDATE_AVAILABLE
          } else {
            EngineInstallState.READY
          }
        }
        _snapshot.value.state == EngineInstallState.INSTALLATION_FAILED -> EngineInstallState.INSTALLATION_FAILED
        else -> EngineInstallState.NOT_INSTALLED
      }

    _snapshot.update { cur ->
      cur.copy(
        state = nextState,
        deviceAbi = abi,
        abiSupported = abiOk,
        freeStorageBytes = freeBytes,
        installedRuntime = effectiveInstalled ?: persisted,
        runtimeWxNotice = wxNotice,
        lastCrashReport = crashReport,
        errorCode = if (crashLatched) "STARTUP_CRASH" else cur.errorCode,
        errorMessage = if (crashLatched) crashReport.summaryLine() else cur.errorMessage,
        canRetry = if (crashLatched) true else cur.canRetry,
      )
    }
    return _snapshot.value
  }

  fun detectPrimaryAbi(): String {
    val abis = testSupportedAbisOverride ?: Build.SUPPORTED_ABIS ?: emptyArray()
    return abis.firstOrNull { it == RuntimeManifest.SUPPORTED_ABI } ?: abis.firstOrNull().orEmpty().ifBlank { "unknown" }
  }

  fun isSupportedAbi(abi: String): Boolean = abi == RuntimeManifest.SUPPORTED_ABI

  fun queryFreeStorageBytes(dir: File): Long {
    testFreeBytesOverride?.let { return it }
    return runCatching {
      val target = if (dir.exists()) dir else dir.parentFile ?: dir
      val stat = StatFs(target.absolutePath)
      stat.availableBlocksLong * stat.blockSizeLong
    }.getOrDefault(0L)
  }

  fun hasInternetConnection(context: Context): Boolean {
    testHasInternetOverride?.let { return it }
    return runCatching {
      val cm = context.getSystemService(ConnectivityManager::class.java) ?: return false
      val net = cm.activeNetwork ?: return false
      val caps = cm.getNetworkCapabilities(net) ?: return false
      caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }.getOrDefault(false)
  }

  fun manifestUrl(): String = testManifestUrlOverride?.takeIf { it.isNotBlank() } ?: DEFAULT_MANIFEST_URL

  fun releasesApiUrl(): String = testReleasesApiUrlOverride?.takeIf { it.isNotBlank() } ?: DEFAULT_RELEASES_API_URL

  /**
   * Scans the GitHub Releases JSON array, ignores drafts, prereleases, and non-runtime releases
   * (such as APK releases), requires a `runtime-manifest.json` asset on a trusted HTTPS release URL,
   * and returns the highest semver `(tagName, manifestUrl)` pair.
   */
  internal fun resolveLatestRuntimeManifestUrlFromReleasesJson(
    jsonBody: String,
    allowLoopbackForTest: Boolean = false,
  ): Pair<String, String>? {
    val array = runCatching { org.json.JSONArray(jsonBody) }.getOrNull() ?: return null
    var bestTag: String? = null
    var bestVersion: String? = null
    var bestUrl: String? = null

    for (i in 0 until array.length()) {
      val obj = array.optJSONObject(i) ?: continue
      if (obj.optBoolean("draft", false) || obj.optBoolean("prerelease", false)) continue
      val tag = obj.optString("tag_name", "").trim()
      if (!tag.lowercase(java.util.Locale.US).startsWith("wa-runtime-")) continue
      val version = tag.substring(11).trim()
      if (version.isEmpty()) continue

      val assets = obj.optJSONArray("assets") ?: continue
      var manifestAssetUrl: String? = null
      for (j in 0 until assets.length()) {
        val asset = assets.optJSONObject(j) ?: continue
        val name = asset.optString("name", "").trim()
        if (name.equals("runtime-manifest.json", ignoreCase = true)) {
          val candidateUrl = asset.optString("browser_download_url", "").trim()
          if (candidateUrl.isNotEmpty() &&
            WhatsAppArchiveVerifier.isTrustedReleaseUrl(candidateUrl, allowLoopbackForTest)
          ) {
            manifestAssetUrl = candidateUrl
            break
          }
        }
      }
      if (manifestAssetUrl == null) continue

      if (bestVersion == null || WhatsAppArchiveVerifier.compareVersions(bestVersion, version) < 0) {
        bestTag = tag
        bestVersion = version
        bestUrl = manifestAssetUrl
      }
    }

    return if (bestTag != null && bestUrl != null) bestTag to bestUrl else null
  }

  fun startInstallOrRepair(
    context: Context,
    isRepair: Boolean = false,
    isUpdate: Boolean = false,
    autoStart: Boolean = true,
  ): Boolean {
    if (!installingLock.compareAndSet(false, true)) {
      return false // Duplicate installation prevented
    }
    cancelRequested.set(false)
    val appCtx = context.applicationContext
    val worker =
      Thread(
        {
          try {
            executeProvisioningFlow(appCtx, isRepair = isRepair, isUpdate = isUpdate, autoStart = autoStart)
          } catch (t: Throwable) {
            val msg = "Provisioning failed (${t.javaClass.simpleName}): ${t.message ?: "unexpected error"}"
            val report = WhatsAppStartupDiagnostics.recordHandledFailure(appCtx, StartupStage.POST_INSTALL_HANDOFF, msg, t)
            runCatching { cleanupStagingAndPartials(WhatsAppKeystoreManager.ensureStorageLayout(appCtx)) }
            _snapshot.update {
              it.copy(
                state = EngineInstallState.INSTALLATION_FAILED,
                currentOperation = "Setup failed",
                errorCode = "PROVISION_CRASH",
                errorMessage = msg,
                lastCrashReport = report,
                canCancel = false,
                canRetry = true,
              )
            }
          } finally {
            installingLock.set(false)
            activeWorker = null
          }
        },
        "wa-engine-installer",
      )
    worker.isDaemon = true
    activeWorker = worker
    worker.start()
    return true
  }

  fun cancelActiveOperation(context: Context) {
    cancelRequested.set(true)
    activeWorker?.interrupt()
    val layout = WhatsAppKeystoreManager.ensureStorageLayout(context.applicationContext)
    cleanupStagingAndPartials(layout)
    val hasInstalled = loadPersistedRecord(layout.installationDir) != null && WhatsAppNodeBridge.inspectRuntime(context).available
    _snapshot.update {
      it.copy(
        state = if (hasInstalled) EngineInstallState.READY else EngineInstallState.NOT_INSTALLED,
        currentOperation = "Setup cancelled.",
        progressPercent = 0,
        canCancel = false,
        canRetry = !hasInstalled,
        errorCode = "CANCELLED",
        errorMessage = "Installation cancelled. Partial staging files were cleaned up.",
      )
    }
  }

  fun checkForUpdates(context: Context): Result<RuntimeManifest?> {
    val appCtx = context.applicationContext
    if (!hasInternetConnection(appCtx)) {
      return Result.failure(IllegalStateException("No internet connection available to check for updates."))
    }
    val manifestRes = fetchAndValidateManifest()
    return manifestRes.map { manifest ->
      if (Build.VERSION.SDK_INT < manifest.minAndroidSdk) {
        return@map null
      }
      val installed = loadPersistedRecord(WhatsAppKeystoreManager.ensureStorageLayout(appCtx).installationDir)
      val newer =
        installed == null ||
          WhatsAppArchiveVerifier.compareVersions(installed.runtimeVersion, manifest.runtimeVersion) < 0
      if (newer) {
        _snapshot.update {
          it.copy(
            availableUpdate = manifest,
            state = if (installed != null && it.state != EngineInstallState.RUNNING) {
              EngineInstallState.UPDATE_AVAILABLE
            } else {
              it.state
            },
            currentOperation = "Update ${manifest.runtimeVersion} available (Node ${manifest.nodeVersion}).",
          )
        }
        manifest
      } else {
        _snapshot.update {
          it.copy(
            availableUpdate = null,
            currentOperation = "WhatsApp engine is up to date (${installed.runtimeVersion}).",
          )
        }
        null
      }
    }
  }

  fun dismissUpdate() {
    _snapshot.update { cur ->
      val dismissed = cur.availableUpdate?.runtimeVersion.orEmpty()
      val next =
        if (cur.state == EngineInstallState.UPDATE_AVAILABLE && cur.installedRuntime != null) {
          EngineInstallState.READY
        } else {
          cur.state
        }
      cur.copy(updateDismissedVersion = dismissed, state = next)
    }
  }

  fun startEngine(context: Context): Pair<Boolean, String> {
    val appCtx = context.applicationContext
    val check = WhatsAppNodeBridge.inspectRuntime(appCtx)
    if (!check.available) {
      _snapshot.update {
        it.copy(
          state = EngineInstallState.RUNTIME_MISSING,
          errorCode = "RUNTIME_MISSING",
          errorMessage = check.detailMessage,
          canRetry = true,
        )
      }
      return false to check.detailMessage
    }
    val wxNotice = computeWxNotice(check)
    if (wxNotice.isNotBlank() && !check.hasBundledNativeLibs && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      // Honest Android 10+ W^X check — don't claim RUNNING when SELinux blocks writable dlopen()
      _snapshot.update {
        it.copy(
          state = EngineInstallState.INSTALLATION_FAILED,
          runtimeWxNotice = wxNotice,
          errorCode = "WX_RESTRICTED",
          errorMessage = wxNotice,
          canRetry = true,
        )
      }
      return false to wxNotice
    }
    _snapshot.update {
      it.copy(
        state = EngineInstallState.STARTING,
        currentOperation = "Starting local WhatsApp engine…",
        errorCode = "",
        errorMessage = "",
        canCancel = false,
        canRetry = false,
      )
    }
    testStartEngineOverride?.let {
      it(appCtx)
      val ok = testHealthCheckOverride?.invoke(appCtx) ?: true
      _snapshot.update { s ->
        s.copy(
          state = if (ok) EngineInstallState.RUNNING else EngineInstallState.INSTALLATION_FAILED,
          currentOperation = if (ok) "Engine running on 127.0.0.1" else "Health check failed",
          errorCode = if (ok) "" else "HEALTH_CHECK_FAILED",
          errorMessage = if (ok) "" else "Local engine did not pass /health after startup.",
        )
      }
      return ok to if (ok) "Engine running" else "Health check failed"
    }
    WhatsAppStartupDiagnostics.beginAttempt(appCtx, "start_engine")
    val (started, startMsg) = WhatsAppForegroundService.startService(appCtx)
    if (!started) {
      val report = WhatsAppStartupDiagnostics.getLastCrashReport(appCtx)
      _snapshot.update {
        it.copy(
          state = EngineInstallState.INSTALLATION_FAILED,
          currentOperation = "Failed to start engine",
          errorCode = "FGS_START_FAILED",
          errorMessage = startMsg,
          lastCrashReport = report,
          canRetry = true,
        )
      }
      return false to startMsg
    }
    return true to "Starting local WhatsApp engine on 127.0.0.1…"
  }

  fun dismissCrashReport(context: Context) {
    WhatsAppStartupDiagnostics.clearCrashReport(context.applicationContext)
    _snapshot.update { cur ->
      val resetState =
        if (cur.state == EngineInstallState.INSTALLATION_FAILED && cur.installedRuntime != null) {
          EngineInstallState.STOPPED
        } else {
          cur.state
        }
      cur.copy(
        state = resetState,
        lastCrashReport = null,
        errorCode = if (cur.errorCode == "STARTUP_CRASH") "" else cur.errorCode,
        errorMessage = if (cur.errorCode == "STARTUP_CRASH") "" else cur.errorMessage,
      )
    }
  }

  fun stopEngine(context: Context) {
    val appCtx = context.applicationContext
    _snapshot.update {
      it.copy(state = EngineInstallState.STOPPING, currentOperation = "Stopping local WhatsApp engine…")
    }
    testStopEngineOverride?.invoke(appCtx) ?: WhatsAppForegroundService.stopService(appCtx)
    val installed = loadPersistedRecord(WhatsAppKeystoreManager.ensureStorageLayout(appCtx).installationDir)
    _snapshot.update {
      it.copy(
        state = if (installed != null || WhatsAppNodeBridge.inspectRuntime(appCtx).available) EngineInstallState.STOPPED else EngineInstallState.NOT_INSTALLED,
        currentOperation = "Engine stopped.",
      )
    }
  }

  fun restartEngine(context: Context): Pair<Boolean, String> {
    stopEngine(context)
    runCatching { Thread.sleep(300L) }
    return startEngine(context)
  }

  fun buildEngineInfoJson(context: Context): JSONObject {
    val appCtx = context.applicationContext
    val check = WhatsAppNodeBridge.inspectRuntime(appCtx)
    val mgr = initialize(appCtx)
    val snap = WhatsAppApiClient.state.value
    val storageBytes = WhatsAppKeystoreManager.computePrivateStorageBytes(appCtx)
    val apiKeyForRedaction = runCatching { WhatsAppKeystoreManager.getOrCreateApiKey(appCtx) }.getOrDefault("")
    val jsErr = redactSecrets(WhatsAppStartupDiagnostics.readJsLastErrorSummary(appCtx), apiKeyForRedaction)
    val safeCrashJson =
      mgr.lastCrashReport?.let { runCatching { JSONObject(redactSecrets(it.toJson().toString(), apiKeyForRedaction)) }.getOrNull() }
    return JSONObject()
      .put("ok", true)
      .put("runtimeAvailable", check.available)
      .put("hasLibNode", check.hasLibNode)
      .put("hasJniBridge", check.hasJniBridge)
      .put("hasToolkitAssets", check.hasToolkitAssets)
      .put("hasNodeModules", check.hasNodeModules)
      .put("hasBundledNativeLibs", check.hasBundledNativeLibs)
      .put("hasLibCppShared", check.hasLibCppShared)
      .put("libNodeLocation", check.libNodeLocation)
      .put("jniBridgeLocation", check.jniBridgeLocation)
      .put("libCppLocation", check.libCppLocation)
      .put("nativeLibDiagnostics", check.nativeLibDiagnostics)
      .put("runtimeMessage", check.detailMessage)
      .put("engineState", if (!check.available) "runtime_missing" else snap.engineState)
      .put("connectionState", snap.connectionState)
      .put("pairingState", snap.pairingState)
      .put("waitingForLink", snap.waitingForLink)
      .put("pairingCodeIssued", snap.pairingCodeIssued)
      .put("reconnectAttempt", snap.reconnectAttempt)
      .put("lastError", redactSecrets(snap.lastError, apiKeyForRedaction))
      .put("lastPhase", snap.lastPhase)
      .put("initError", redactSecrets(snap.initError, apiKeyForRedaction))
      .put("lastDisconnect", redactSecrets(snap.lastDisconnectSummary, apiKeyForRedaction))
      .put("versionSource", snap.versionSource)
      .put("versionValue", snap.versionValue)
      .put("versionErrors", redactSecrets(snap.versionErrorsSummary, apiKeyForRedaction))
      .put("baileysLoaded", snap.baileysLoaded ?: JSONObject.NULL)
      .put("moduleExports", snap.moduleExportsSummary)
      .put("recentDiag", redactSecrets(snap.recentDiagSummary, apiKeyForRedaction))
      .put("jsLastError", jsErr)
      .put("phoneNumber", snap.phoneNumber)
      .put("contactsTotal", snap.contactsTotal)
      .put("contactsSaved", snap.contactsSaved)
      .put("chatsTotal", snap.chatsTotal)
      .put("statusesTotal", snap.statusesTotal)
      .put("sseConnected", snap.sseConnected)
      .put("sseLastPingMs", snap.sseLastPingMs)
      .put("sseLastEventMs", snap.sseLastEventMs)
      .put("sseReconnectCount", snap.sseReconnectCount)
      .put("sseLatestSeq", snap.sseLatestSeq)
      .put("sseOldestSeq", snap.sseOldestSeq)
      .put(
        "healthDimensions",
        run {
          val dims = WhatsAppForegroundService.evaluateHealthDimensions(snap, snap.engineState == "running")
          JSONObject()
            .put("processHealthy", dims.processHealthy)
            .put("socketOpen", dims.socketOpen)
            .put("upsertObserved", dims.upsertObserved)
            .put("pendingUpsertBatches", dims.pendingUpsertBatches)
            .put("upsertLagMs", dims.upsertLagMs)
            .put("sseHealthy", dims.sseHealthy)
            .put("sseStale", dims.sseStale)
        },
      )
      .put(
        "receiveProbe",
        run {
          val p = WhatsAppApiClient.probeState.value
          JSONObject()
            .put("active", p.active)
            .put("lastSuccessfulStage", p.lastSuccessfulStage)
            .put("observedUpsert", p.observedUpsert)
            .put("observedStore", p.observedStore)
            .put("observedNodeEmit", p.observedNodeEmit)
            .put("observedAndroidSse", p.observedAndroidSse)
            .put("observedNativeUi", p.observedNativeUi)
            .put("warning", p.warning)
        },
      )
      .put(
        "syncDiag",
        JSONObject()
          .put("upsertsSeen", snap.syncUpsertsSeen)
          .put("messagesStored", snap.syncMessagesStored)
          .put("messagesSkipped", snap.syncMessagesSkipped)
          .put("lastMessageSkipReason", redactSecrets(snap.syncLastMessageSkipReason, apiKeyForRedaction))
          .put("lastUpsertAt", snap.syncLastUpsertAtMs)
          .put("lastMessageStoredAt", snap.syncLastMessageStoredAtMs)
          .put("statusesSeen", snap.syncStatusesSeen)
          .put("statusesStored", snap.syncStatusesStored)
          .put("statusesSkipped", snap.syncStatusesSkipped)
          .put("lastStatusSkipReason", redactSecrets(snap.syncLastStatusSkipReason, apiKeyForRedaction))
          .put("lastStatusStoredAt", snap.syncLastStatusStoredAtMs)
          .put("stubEventsSeen", snap.syncStubEventsSeen)
          .put("appendWindowDropped", snap.syncAppendDropped)
          .put("wsFramesSeen", snap.wsFramesSeen)
          .put("lastWsFrameAt", snap.lastWsFrameAtMs)
          .put("baileysEventsSeen", snap.baileysEventsSeen)
          .put("lastBaileysEventAt", snap.lastBaileysEventAtMs)
          .put("upsertBatchesSeen", snap.upsertBatchesSeen)
          .put("upsertBatchesProcessed", snap.upsertBatchesProcessed)
          .put("lastUpsertProcessedAt", snap.lastUpsertProcessedAtMs)
          .put("messagesEmitted", snap.messagesEmitted)
          .put("lastMessageEmittedAt", snap.lastMessageEmittedAtMs)
          .put("pendingUpsertBatches", snap.pendingUpsertBatches)
          .put("pendingUpsertMessages", snap.pendingUpsertMessages)
          .put("oldestPendingUpsertAt", snap.oldestPendingUpsertAtMs)
          .put("lastUpsertBatchDurationMs", snap.lastUpsertBatchDurationMs)
          .put("maxUpsertBatchDurationMs", snap.maxUpsertBatchDurationMs)
          .put("lastUpsertQueueLagMs", snap.lastUpsertQueueLagMs)
          .put("maxUpsertQueueLagMs", snap.maxUpsertQueueLagMs)
          .put("receivedPendingNotifications", snap.receivedPendingNotifications ?: JSONObject.NULL)
          .put("historySyncCount", snap.historySyncCount)
          .put("lastHistorySyncAt", snap.lastHistorySyncAtMs)
          .put("lastHistorySyncProgress", snap.lastHistorySyncProgress ?: JSONObject.NULL)
          .put("historySyncIsLatest", snap.historySyncIsLatest ?: JSONObject.NULL),
      )
      .put("startedAtMs", snap.startedAtMs)
      .put("privateStorageBytes", storageBytes)
      .put("loopbackPort", WhatsAppKeystoreManager.getLoopbackPort(appCtx))
      .put("lastCrashReport", safeCrashJson ?: JSONObject.NULL)
      .put("engineManager", mgr.toJson())
      .put(
        "privacyDefaults",
        JSONObject()
          .put("personalOnly", true)
          .put("syncFullHistory", true)
          .put("autoDownloadMedia", false)
          .put("saveViewOnce", false)
          .put("autoViewStatus", false)
          .put("autoDownloadStatus", false)
          .put("maxMessagesPerChat", 300),
      )
  }

  internal fun redactSecrets(text: String, apiKey: String = ""): String {
    var out = text
    if (apiKey.length >= 8) {
      out = out.replace(apiKey, "[REDACTED_API_KEY]")
    }
    out = out.replace(Regex("""(?i)Bearer\s+[A-Za-z0-9._\-]{8,}"""), "Bearer [REDACTED]")
    out = out.replace(Regex(""""qr"\s*:\s*"[^"]+""""), """"qr":"[REDACTED_QR]"""")
    out = out.replace(Regex(""""pairingCode"\s*:\s*"[^"]+""""), """"pairingCode":"[REDACTED_CODE]"""")
    out = out.replace(Regex("""(?i)(Pairing code for\s+\+?\d+:\s*)[A-Za-z0-9\-]+"""), "$1[REDACTED_CODE]")
    return out
  }

  fun checkHealth(context: Context): EngineHealthReport {
    val appCtx = context.applicationContext
    val layout = WhatsAppKeystoreManager.ensureStorageLayout(appCtx)
    val check = WhatsAppNodeBridge.inspectRuntime(appCtx)
    val persisted = loadPersistedRecord(layout.installationDir)
    val port = WhatsAppKeystoreManager.getLoopbackPort(appCtx)
    val now = System.currentTimeMillis()
    val apiKeyForRedaction = runCatching { WhatsAppKeystoreManager.getOrCreateApiKey(appCtx) }.getOrDefault("")
    val apiOk = testHealthCheckOverride?.invoke(appCtx) ?: WhatsAppApiClient.checkHealth(appCtx)

    var statusHttpCode = 0
    var statusFetchError = ""
    if (apiOk || testStatusFetchOverride != null) {
      val (sCode, sBody) = testStatusFetchOverride?.invoke(appCtx) ?: WhatsAppApiClient.fetchStatus(appCtx)
      statusHttpCode = sCode
      if (sCode in 200..299) {
        if (testStatusFetchOverride != null) {
          runCatching {
            WhatsAppApiClient.applyStatusJson(JSONObject(sBody), engineStateOverride = "running")
          }.onFailure { err ->
            statusFetchError = "Invalid /v1/status JSON: ${err.message ?: "parse error"}"
          }
        }
      } else {
        val parsedErr = runCatching {
          val obj = JSONObject(sBody)
          obj.optJSONObject("error")?.optString("message").orEmpty().ifBlank { obj.optString("message", "") }
        }.getOrDefault("")
        statusFetchError = "HTTP $sCode${if (parsedErr.isNotBlank()) ": $parsedErr" else ""}"
      }
    }

    val engineInfo = buildEngineInfoJson(appCtx)
    val bridge = WhatsAppApiClient.state.value
    val crashReport = WhatsAppStartupDiagnostics.inspectPreviousRun(appCtx)
    val jsLastError = WhatsAppStartupDiagnostics.readJsLastErrorSummary(appCtx)
    val jsTraceTail =
      runCatching {
        val f = WhatsAppStartupDiagnostics.jsTraceLogFile(appCtx)
        if (!f.isFile) "" else f.readText(StandardCharsets.UTF_8).trim().takeLast(1800)
      }.getOrDefault("")

    val startedAt = bridge.startedAtMs
    val uptime = if (apiOk && startedAt > 0L) (now - startedAt).coerceAtLeast(0L) else 0L
    val connState = bridge.connectionState.ifBlank { "unknown" }
    val baileysLoaded = bridge.baileysLoaded
    val versionSummary =
      buildString {
        if (bridge.versionValue.isNotBlank()) append(bridge.versionValue)
        if (bridge.versionSource.isNotBlank()) {
          if (isNotEmpty()) append(" ")
          append("(${bridge.versionSource})")
        }
      }
    val crashSummary = crashReport?.summaryLine().orEmpty()
    val apiInfoSummary =
      "engineState=${engineInfo.optString("engineState")} runtimeAvailable=${engineInfo.optBoolean("runtimeAvailable")} " +
        "storage=${WhatsAppArchiveVerifier.formatBytes(engineInfo.optLong("privateStorageBytes", 0L))} " +
        "libs=[${check.nativeLibDiagnostics.ifBlank { "none" }}]"

    val statusOk = statusHttpCode in 200..299
    val baileysHealthy = apiOk && statusOk && (connState == "open" || connState == "qr")
    val ok = check.available && apiOk && baileysHealthy

    val closedReason =
      sequenceOf(
        bridge.lastError,
        bridge.lastDisconnectSummary,
        bridge.initError,
        jsLastError,
        statusFetchError,
      ).firstOrNull { it.isNotBlank() }.orEmpty()

    val detail =
      when {
        !check.available -> check.detailMessage
        !apiOk -> "Runtime installed, but local API on 127.0.0.1:$port is not responding."
        !statusOk -> "Local API OK (127.0.0.1:$port), but /v1/status failed ($statusFetchError)."
        connState == "open" -> "Healthy on 127.0.0.1:$port (WhatsApp connected)"
        connState == "qr" -> "Local API OK on 127.0.0.1:$port; Baileys ready for QR scan or pairing code"
        connState == "logged_out" -> "Local API OK, but WhatsApp is logged out${if (closedReason.isNotBlank()) ": $closedReason" else "."}"
        connState == "closed" -> "Local API OK, but Baileys is closed: ${closedReason.ifBlank { "no disconnect reason reported by Baileys" }}"
        else -> "Local API OK, Baileys state is '$connState' (not ready to pair yet)${if (closedReason.isNotBlank()) ": $closedReason" else ""}"
      }

    val fmt = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.US)
    val nodeVer = persisted?.nodeVersion.orEmpty().ifBlank { if (check.hasBundledNativeLibs) "20+" else "" }
    val runtimeVer = persisted?.runtimeVersion.orEmpty().ifBlank { if (check.hasBundledNativeLibs) "bundled" else "not_installed" }
    val toolkitVer = persisted?.toolkitVersion ?: "1.0.0"

    val rawDiagnosticReport =
      buildString {
        appendLine("LAN FileBox WhatsApp Diagnostic Report")
        appendLine("Checked: ${fmt.format(java.util.Date(now))}")
        appendLine("App: ${com.example.BuildConfig.VERSION_NAME} (code ${com.example.BuildConfig.VERSION_CODE})")
        appendLine("Runtime: $runtimeVer | Node: ${nodeVer.ifBlank { "unknown" }} | Toolkit: $toolkitVer")
        appendLine("Summary: $detail")
        appendLine("--- Local API & Engine Info ---")
        appendLine("Loopback: 127.0.0.1:$port | /health: ${if (apiOk) "OK" else "FAIL"} | /v1/status: ${if (statusHttpCode > 0) "HTTP $statusHttpCode" else "not queried"}")
        if (statusFetchError.isNotBlank()) appendLine("Status fetch error: $statusFetchError")
        appendLine("Engine info: $apiInfoSummary")
        appendLine("SSE connected: ${bridge.sseConnected} | Reconnects: ${bridge.sseReconnectCount} | Seq: ${bridge.sseOldestSeq}..${bridge.sseLatestSeq} | Uptime: ${uptime / 1000L}s")
        val dims = WhatsAppForegroundService.evaluateHealthDimensions(bridge, apiOk, now)
        appendLine("Health dimensions: ${dims.overallSummary}")
        appendLine("--- Receive-Path Counters ---")
        appendLine("WS frames: ${bridge.wsFramesSeen} (last=${bridge.lastWsFrameAtMs}) | Baileys events: ${bridge.baileysEventsSeen} (last=${bridge.lastBaileysEventAtMs})")
        appendLine("Upserts: ${bridge.syncUpsertsSeen} (batches=${bridge.upsertBatchesSeen}/${bridge.upsertBatchesProcessed}, last=${bridge.syncLastUpsertAtMs}, processed=${bridge.lastUpsertProcessedAtMs})")
        appendLine("Stored: ${bridge.syncMessagesStored} (last=${bridge.syncLastMessageStoredAtMs}) | Emitted: ${bridge.messagesEmitted} (last=${bridge.lastMessageEmittedAtMs}) | Skipped: ${bridge.syncMessagesSkipped}")
        appendLine("Upsert queue: batches=${bridge.pendingUpsertBatches}, msgs=${bridge.pendingUpsertMessages}, lagMs=${bridge.lastUpsertQueueLagMs}/${bridge.maxUpsertQueueLagMs}, durMs=${bridge.lastUpsertBatchDurationMs}/${bridge.maxUpsertBatchDurationMs}")
        appendLine("History syncs: ${bridge.historySyncCount} | receivedPendingNotifications: ${bridge.receivedPendingNotifications?.toString() ?: "unknown"}")
        appendLine("--- Baileys Diagnostics ---")
        appendLine("Connection state: $connState")
        appendLine("Pairing state: ${bridge.pairingState} (waitingForLink=${bridge.waitingForLink}, pairingCodeIssued=${bridge.pairingCodeIssued})")
        appendLine("Reconnect attempts: ${bridge.reconnectAttempt}")
        appendLine("Baileys loaded: ${baileysLoaded?.toString() ?: "unknown"}")
        if (bridge.lastPhase.isNotBlank()) appendLine("Last phase: ${bridge.lastPhase}")
        if (versionSummary.isNotBlank()) appendLine("WA version: $versionSummary")
        if (bridge.moduleExportsSummary.isNotBlank()) appendLine("Module exports: ${bridge.moduleExportsSummary}")
        if (bridge.initError.isNotBlank()) appendLine("Init error: ${bridge.initError}")
        if (bridge.lastDisconnectSummary.isNotBlank()) appendLine("Last disconnect: ${bridge.lastDisconnectSummary}")
        if (bridge.lastError.isNotBlank()) appendLine("Last error: ${bridge.lastError}")
        if (bridge.versionErrorsSummary.isNotBlank()) appendLine("Version lookup errors: ${bridge.versionErrorsSummary}")
        if (bridge.recentDiagSummary.isNotBlank()) {
          appendLine("--- Recent Baileys Events ---")
          appendLine(bridge.recentDiagSummary)
        }
        if (crashReport != null) {
          appendLine("--- Latest Startup / Crash Diagnostics ---")
          appendLine(crashReport.summaryLine())
          if (crashReport.exitDescription.isNotBlank()) appendLine("Exit detail: ${crashReport.exitDescription}")
          if (crashReport.javaError.isNotBlank()) appendLine("Startup error: ${crashReport.javaError.trim().take(600)}")
        }
        if (jsLastError.isNotBlank()) {
          appendLine("--- JS Last Error (wa-last-error.json) ---")
          appendLine(jsLastError.take(800))
        }
        if (jsTraceTail.isNotBlank()) {
          appendLine("--- JS Entry Trace Tail ---")
          appendLine(jsTraceTail)
        }
      }.trim()

    val safeDiagnosticReport = redactSecrets(rawDiagnosticReport, apiKeyForRedaction)
    val safeDetail = redactSecrets(detail, apiKeyForRedaction)
    val safeLastError = redactSecrets(bridge.lastError, apiKeyForRedaction)

    val report =
      EngineHealthReport(
        ok = ok,
        checkedAtMs = now,
        loopbackPort = port,
        runtimePresent = check.hasLibNode,
        depsPresent = check.hasNodeModules,
        bridgePresent = check.hasJniBridge,
        apiResponsive = apiOk,
        nodeVersion = nodeVer,
        toolkitVersion = toolkitVer,
        uptimeMs = uptime,
        detail = safeDetail,
        connectionState = connState,
        pairingState = bridge.pairingState,
        waitingForLink = bridge.waitingForLink,
        reconnectAttempt = bridge.reconnectAttempt,
        baileysLastError = safeLastError,
        lastPhase = bridge.lastPhase,
        initError = redactSecrets(bridge.initError, apiKeyForRedaction),
        lastDisconnectSummary = redactSecrets(bridge.lastDisconnectSummary, apiKeyForRedaction),
        versionSummary = versionSummary,
        versionErrorsSummary = redactSecrets(bridge.versionErrorsSummary, apiKeyForRedaction),
        baileysLoaded = baileysLoaded,
        moduleExportsSummary = bridge.moduleExportsSummary,
        recentDiagSummary = redactSecrets(bridge.recentDiagSummary, apiKeyForRedaction),
        jsLastError = redactSecrets(jsLastError, apiKeyForRedaction),
        jsTraceTail = redactSecrets(jsTraceTail, apiKeyForRedaction),
        crashSummary = crashSummary,
        apiInfoSummary = apiInfoSummary,
        statusHttpCode = statusHttpCode,
        baileysHealthy = baileysHealthy,
        diagnosticReport = safeDiagnosticReport,
      )
    _snapshot.update { it.copy(lastHealth = report, lastCrashReport = crashReport ?: it.lastCrashReport) }
    return report
  }

  fun syncRuntimeStatusFromService(engineState: String, lastError: String) {
    if (installingLock.get() && !(engineState == "error" && _snapshot.value.state == EngineInstallState.STARTING)) return
    _snapshot.update { cur ->
      val mapped =
        when (engineState) {
          "running" -> EngineInstallState.RUNNING
          "starting" -> EngineInstallState.STARTING
          "stopped" -> if (cur.installedRuntime != null) EngineInstallState.STOPPED else cur.state
          "runtime_missing" -> EngineInstallState.RUNTIME_MISSING
          "error" -> EngineInstallState.INSTALLATION_FAILED
          else -> cur.state
        }
      cur.copy(
        state = mapped,
        errorCode = if (engineState == "error") "ENGINE_START_ERROR" else cur.errorCode,
        errorMessage = if (engineState == "error") lastError else cur.errorMessage,
        canRetry = if (engineState == "error") true else cur.canRetry,
      )
    }
  }

  internal fun refreshCrashReportFromService(context: Context) {
    val report = WhatsAppStartupDiagnostics.getLastCrashReport(context.applicationContext) ?: return
    _snapshot.update { it.copy(lastCrashReport = report) }
  }

  private fun executeProvisioningFlow(
    context: Context,
    isRepair: Boolean,
    isUpdate: Boolean,
    autoStart: Boolean,
  ) {
    val layout = WhatsAppKeystoreManager.ensureStorageLayout(context)
    val steps = EngineManagerSnapshot.defaultSteps().toMutableList()

    fun updateStep(index: Int, status: ProvisionStepStatus, detail: String = "") {
      steps[index] = steps[index].copy(status = status, detail = detail)
    }

    fun fail(code: String, message: String, activeStepIdx: Int = -1) {
      if (activeStepIdx in steps.indices) updateStep(activeStepIdx, ProvisionStepStatus.FAILED, message)
      cleanupStagingAndPartials(layout)
      _snapshot.update {
        it.copy(
          state = EngineInstallState.INSTALLATION_FAILED,
          currentOperation = "Setup failed",
          steps = steps.toList(),
          errorCode = code,
          errorMessage = message,
          canCancel = false,
          canRetry = true,
        )
      }
    }

    // Step 1: Device & connectivity check
    _snapshot.update {
      it.copy(
        state = EngineInstallState.CHECKING_DEVICE,
        progressPercent = 5,
        currentOperation = if (isRepair) "Checking damaged or missing files…" else "Checking device compatibility…",
        steps = steps.toList(),
        errorCode = "",
        errorMessage = "",
        canCancel = true,
        canRetry = false,
        downloadedBytes = 0L,
        totalBytes = 0L,
      )
    }
    if (!hasInternetConnection(context)) {
      fail("NO_INTERNET", "No internet connection. Connect to Wi-Fi or mobile data and tap Retry.")
      return
    }
    val abi = detectPrimaryAbi()
    if (!isSupportedAbi(abi)) {
      fail(
        "UNSUPPORTED_ABI",
        "Unsupported CPU architecture ($abi). Only arm64-v8a Android devices are currently supported.",
      )
      return
    }
    if (cancelRequested.get()) return

    // Step 2: Retrieve & validate manifest
    _snapshot.update { it.copy(progressPercent = 12, currentOperation = "Retrieving runtime manifest…") }
    val manifestRes = fetchAndValidateManifest()
    val manifest = manifestRes.getOrElse { err ->
      fail("MANIFEST_ERROR", err.message ?: "Could not load runtime manifest from GitHub Releases.")
      return
    }
    if (Build.VERSION.SDK_INT < manifest.minAndroidSdk) {
      fail(
        "ANDROID_VERSION_UNSUPPORTED",
        "This runtime requires Android API ${manifest.minAndroidSdk}+ (device is API ${Build.VERSION.SDK_INT}).",
      )
      return
    }

    // Check whether this APK already packages the native arm64-v8a runtime in nativeLibraryDir.
    val initialCheck = WhatsAppNodeBridge.inspectRuntime(context)
    val nativeAlreadyBundled = initialCheck.hasBundledNativeLibs
    if (!nativeAlreadyBundled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      fail(
        "APK_RUNTIME_MISSING",
        "This APK does not include the packaged arm64-v8a native runtime (libnode.so / libwa_node_bridge.so). Android 10+ (API ${Build.VERSION.SDK_INT}) blocks loading downloaded .so libraries from writable storage (SELinux W^X). Run Build WhatsApp Runtime Release, then rebuild and install the runtime-enabled APK.",
      )
      return
    }

    // Step 3: Storage check (count only packages we actually download)
    val dlArchiveSize = if (nativeAlreadyBundled) 0L else manifest.archiveSizeBytes
    val expectedTotalBytes = dlArchiveSize + manifest.dependenciesSizeBytes
    val requiredBytes = expectedTotalBytes * 3L + EXTRA_STORAGE_BUFFER_BYTES
    val freeBytes = queryFreeStorageBytes(layout.rootDir)
    if (freeBytes > 0L && freeBytes < requiredBytes) {
      fail(
        "INSUFFICIENT_STORAGE",
        "Not enough free storage. Need ${WhatsAppArchiveVerifier.formatBytes(requiredBytes)}, available ${WhatsAppArchiveVerifier.formatBytes(freeBytes)}.",
      )
      return
    }
    if (cancelRequested.get()) return

    // Step 4: Download native runtime package ONLY on pre-Android 10 when not already packaged in the APK.
    val runtimeZip = File(layout.verifiedCacheDir, "runtime-${manifest.runtimeVersion}-${manifest.abi}.zip")
    if (nativeAlreadyBundled) {
      updateStep(0, ProvisionStepStatus.DONE, "Packaged inside APK")
      _snapshot.update {
        it.copy(
          state = EngineInstallState.DOWNLOADING_DEPENDENCIES,
          progressPercent = 45,
          currentOperation = "Native runtime found in APK. Preparing JS dependencies…",
          steps = steps.toList(),
          totalBytes = expectedTotalBytes,
        )
      }
    } else {
      updateStep(0, ProvisionStepStatus.ACTIVE, "Downloading Node ${manifest.nodeVersion}…")
      _snapshot.update {
        it.copy(
          state = EngineInstallState.DOWNLOADING_RUNTIME,
          progressPercent = 20,
          currentOperation = "Downloading runtime package…",
          steps = steps.toList(),
          totalBytes = expectedTotalBytes,
        )
      }
      if (runtimeZip.exists() && WhatsAppArchiveVerifier.verifyChecksum(runtimeZip, manifest.sha256)) {
        updateStep(0, ProvisionStepStatus.DONE, "Verified cache reused")
        _snapshot.update { it.copy(downloadedBytes = dlArchiveSize, progressPercent = 50, steps = steps.toList()) }
      } else {
        val dlRes =
          downloadFileWithProgress(
            url = manifest.downloadUrl,
            targetFile = runtimeZip,
            partDir = layout.stagingDir,
            expectedSize = manifest.archiveSizeBytes,
            baseDownloaded = 0L,
            totalExpected = expectedTotalBytes,
          )
        if (dlRes.isFailure) {
          if (cancelRequested.get()) return
          fail("DOWNLOAD_FAILED", dlRes.exceptionOrNull()?.message ?: "Runtime download interrupted.", 0)
          return
        }
        updateStep(0, ProvisionStepStatus.DONE, "Downloaded")
      }
    }
    if (cancelRequested.get()) return

    // Step 5: Download toolkit dependencies package (pure JavaScript, no native .so) if declared separately
    var depsZip: File? = null
    if (manifest.dependenciesUrl.isNotBlank()) {
      updateStep(1, ProvisionStepStatus.ACTIVE, "Downloading toolkit dependencies…")
      _snapshot.update {
        it.copy(
          state = EngineInstallState.DOWNLOADING_DEPENDENCIES,
          progressPercent = 55,
          currentOperation = "Downloading toolkit dependencies…",
          steps = steps.toList(),
        )
      }
      val targetDeps = File(layout.verifiedCacheDir, "deps-${manifest.runtimeVersion}.zip")
      if (targetDeps.exists() && WhatsAppArchiveVerifier.verifyChecksum(targetDeps, manifest.dependenciesSha256)) {
        updateStep(1, ProvisionStepStatus.DONE, "Verified cache reused")
      } else {
        val dlDeps =
          downloadFileWithProgress(
            url = manifest.dependenciesUrl,
            targetFile = targetDeps,
            partDir = layout.stagingDir,
            expectedSize = manifest.dependenciesSizeBytes,
            baseDownloaded = dlArchiveSize,
            totalExpected = expectedTotalBytes,
          )
        if (dlDeps.isFailure) {
          if (cancelRequested.get()) return
          fail("DEPS_DOWNLOAD_FAILED", dlDeps.exceptionOrNull()?.message ?: "Dependencies download interrupted.", 1)
          return
        }
        updateStep(1, ProvisionStepStatus.DONE, "Downloaded")
      }
      depsZip = targetDeps
    } else {
      updateStep(1, ProvisionStepStatus.DONE, "Included in runtime package")
    }
    if (cancelRequested.get()) return

    // Step 6: Verify SHA-256 checksums
    _snapshot.update {
      it.copy(
        state = EngineInstallState.VERIFYING_DOWNLOADS,
        progressPercent = 72,
        currentOperation = "Verifying SHA-256 checksums…",
        steps = steps.toList(),
      )
    }
    if (!nativeAlreadyBundled && !WhatsAppArchiveVerifier.verifyChecksum(runtimeZip, manifest.sha256)) {
      runtimeZip.delete()
      fail("CHECKSUM_MISMATCH", "Runtime archive SHA-256 verification failed. File rejected for safety.", 0)
      return
    }
    if (depsZip != null && !WhatsAppArchiveVerifier.verifyChecksum(depsZip, manifest.dependenciesSha256)) {
      depsZip.delete()
      fail("CHECKSUM_MISMATCH", "Dependencies archive SHA-256 verification failed. File rejected for safety.", 1)
      return
    }

    // Step 7: Extract into staging (atomic — never touch live runtime/ or auth/ yet!)
    updateStep(2, ProvisionStepStatus.ACTIVE, "Extracting & checking files…")
    _snapshot.update {
      it.copy(
        state = EngineInstallState.INSTALLING,
        progressPercent = 80,
        currentOperation = "Extracting into private staging storage…",
        steps = steps.toList(),
      )
    }
    val stagedRuntime = File(layout.stagingDir, "runtime_next").apply { deleteRecursively(); mkdirs() }
    if (!nativeAlreadyBundled) {
      val extractRuntimeRes = WhatsAppArchiveVerifier.extractZipSafely(runtimeZip, stagedRuntime) { cancelRequested.get() }
      if (extractRuntimeRes.isFailure) {
        if (cancelRequested.get()) return
        fail("CORRUPT_ARCHIVE", extractRuntimeRes.exceptionOrNull()?.message ?: "Failed to extract runtime archive.", 2)
        return
      }
    }
    var stagedDeps: File? = null
    if (depsZip != null) {
      stagedDeps = File(layout.stagingDir, "deps_next").apply { deleteRecursively(); mkdirs() }
      val extractDepsRes = WhatsAppArchiveVerifier.extractZipSafely(depsZip, stagedDeps) { cancelRequested.get() }
      if (extractDepsRes.isFailure) {
        if (cancelRequested.get()) return
        fail("CORRUPT_ARCHIVE", extractDepsRes.exceptionOrNull()?.message ?: "Failed to extract dependencies archive.", 1)
        return
      }
    }

    // Validate native libs & JS deps inside staging before swapping
    val stagedLibNode = findFileRecursive(stagedRuntime, "libnode.so")
    val stagedBridge = findFileRecursive(stagedRuntime, "libwa_node_bridge.so")
    val bundledCheck = WhatsAppNodeBridge.inspectRuntime(context)
    val hasLibNodeAnywhere = stagedLibNode != null || bundledCheck.hasBundledNativeLibs
    val hasBridgeAnywhere = stagedBridge != null || bundledCheck.hasBundledNativeLibs
    if (!hasLibNodeAnywhere || !hasBridgeAnywhere) {
      fail("MISSING_NATIVE_LIB", "Runtime package is missing required native libraries (libnode.so / libwa_node_bridge.so).", 2)
      return
    }
    val stagedNodeModules = stagedDeps?.let { File(it, "node_modules") }?.takeIf { it.exists() }
      ?: File(stagedRuntime, "node_modules").takeIf { it.exists() }
      ?: File(layout.engineDir, "node_modules").takeIf { it.exists() }
    if (stagedNodeModules == null || !File(stagedNodeModules, "@whiskeysockets/baileys").exists()) {
      fail("MISSING_DEPENDENCIES", "Toolkit dependency @whiskeysockets/baileys was not found in the package.", 1)
      return
    }
    updateStep(2, ProvisionStepStatus.DONE, "Verified")

    // Step 8: Atomic swap with backup & rollback (preserving auth/, store/, media/!)
    updateStep(3, ProvisionStepStatus.ACTIVE, "Swapping atomically & verifying…")
    _snapshot.update {
      it.copy(
        state = EngineInstallState.VERIFYING_INSTALLATION,
        progressPercent = 92,
        currentOperation = "Finalizing installation & running checks…",
        steps = steps.toList(),
      )
    }
    val prevRuntimeBackup = File(layout.backupDir, "runtime_prev").apply { deleteRecursively() }
    val prevModulesBackup = File(layout.backupDir, "node_modules_prev").apply { deleteRecursively() }
    val targetModules = File(layout.engineDir, "node_modules")
    val swapped = runCatching {
      if ((isUpdate || isRepair) && WhatsAppForegroundService.isRunning()) {
        stopEngine(context)
      }
      if (!nativeAlreadyBundled) {
        if (layout.runtimeDir.exists() && layout.runtimeDir.listFiles()?.isNotEmpty() == true) {
          layout.runtimeDir.copyRecursively(prevRuntimeBackup, overwrite = true)
        }
        layout.runtimeDir.deleteRecursively()
        stagedRuntime.copyRecursively(layout.runtimeDir, overwrite = true)
        layout.runtimeDir.walkTopDown().filter { it.name.endsWith(".so") }.forEach { it.setReadOnly() }
      }

      if (stagedDeps != null) {
        val nextModulesSrc = File(stagedDeps, "node_modules")
        if (nextModulesSrc.exists()) {
          if (targetModules.exists() && targetModules.listFiles()?.isNotEmpty() == true) {
            targetModules.copyRecursively(prevModulesBackup, overwrite = true)
          }
          targetModules.deleteRecursively()
          nextModulesSrc.copyRecursively(targetModules, overwrite = true)
        }
      } else if (!nativeAlreadyBundled && File(layout.runtimeDir, "node_modules").exists()) {
        if (targetModules.exists() && targetModules.listFiles()?.isNotEmpty() == true) {
          targetModules.copyRecursively(prevModulesBackup, overwrite = true)
        }
        targetModules.deleteRecursively()
        File(layout.runtimeDir, "node_modules").copyRecursively(targetModules, overwrite = true)
      }

      // Extract toolkit JS source if not already present (never overwrites auth/store/media)
      WhatsAppNodeBridge.extractToolkitAssetsIfNeeded(context)
    }

    if (swapped.isFailure) {
      // Roll back previous runtime AND node_modules cleanly
      if (prevRuntimeBackup.exists()) {
        runCatching {
          layout.runtimeDir.deleteRecursively()
          prevRuntimeBackup.copyRecursively(layout.runtimeDir, overwrite = true)
        }
      }
      if (prevModulesBackup.exists()) {
        runCatching {
          targetModules.deleteRecursively()
          prevModulesBackup.copyRecursively(targetModules, overwrite = true)
        }
      }
      prevRuntimeBackup.deleteRecursively()
      prevModulesBackup.deleteRecursively()
      fail("INSTALL_SWAP_FAILED", swapped.exceptionOrNull()?.message ?: "Atomic installation failed; previous runtime restored.", 3)
      return
    }

    val record =
      InstalledRuntimeRecord(
        runtimeVersion = manifest.runtimeVersion,
        nodeVersion = manifest.nodeVersion,
        toolkitVersion = manifest.toolkitVersion,
        abi = manifest.abi,
        sha256 = manifest.sha256,
        installedAtMs = System.currentTimeMillis(),
        sourceMode = if (bundledCheck.hasBundledNativeLibs) "bundled_apk" else "downloaded_private",
      )
    savePersistedRecord(layout.installationDir, record)
    prevRuntimeBackup.deleteRecursively()
    prevModulesBackup.deleteRecursively()
    cleanupStagingAndPartials(layout)

    val postCheck = WhatsAppNodeBridge.inspectRuntime(context)
    val wxNotice = computeWxNotice(postCheck)
    updateStep(3, ProvisionStepStatus.DONE, "Verified")
    _snapshot.update {
      it.copy(
        state = if (autoStart) EngineInstallState.STARTING else EngineInstallState.READY,
        progressPercent = 100,
        currentOperation = if (autoStart) {
          "Installation verified. Starting local WhatsApp engine…"
        } else if (isUpdate) {
          "Updated to ${manifest.runtimeVersion}."
        } else {
          "WhatsApp engine ready."
        },
        steps = steps.toList(),
        installedRuntime = record,
        availableUpdate = null,
        runtimeWxNotice = wxNotice,
        canCancel = false,
        canRetry = false,
        errorCode = "",
        errorMessage = "",
      )
    }

    // Step 9: Start engine and check health if requested
    if (autoStart) {
      startEngine(context)
    }
  }

  private fun fetchAndValidateManifest(): Result<RuntimeManifest> {
    val explicitOverride = testManifestUrlOverride?.takeIf { it.isNotBlank() }
    val releasesOverride = testReleasesApiUrlOverride?.takeIf { it.isNotBlank() }

    if (explicitOverride != null && releasesOverride == null) {
      lastResolvedRuntimeTag = PINNED_RUNTIME_TAG
      lastUsedFallbackRuntime = false
      return fetchAndValidateManifestAt(explicitOverride, PINNED_RUNTIME_TAG)
    }

    // Step 1: Try discovering the newest non-APK wa-runtime-* release from GitHub Releases API.
    val apiUrl = releasesApiUrl()
    if (WhatsAppArchiveVerifier.isTrustedReleaseUrl(apiUrl, testAllowInsecureLoopback)) {
      val listRes = httpGetTextWithRedirects(apiUrl, acceptHeader = "application/vnd.github+json")
      val discovered = listRes.getOrNull()?.let {
        resolveLatestRuntimeManifestUrlFromReleasesJson(it, testAllowInsecureLoopback)
      }
      if (discovered != null) {
        val (discoveredTag, discoveredManifestUrl) = discovered
        val candidateRes = fetchAndValidateManifestAt(discoveredManifestUrl, discoveredTag)
        if (candidateRes.isSuccess) {
          lastResolvedRuntimeTag = discoveredTag
          lastUsedFallbackRuntime = false
          return candidateRes
        }
      }
    }

    // Step 2: Gracefully fall back to the pinned wa-runtime-1.1.0 release manifest.
    val fallbackUrl = explicitOverride ?: DEFAULT_MANIFEST_URL
    lastResolvedRuntimeTag = PINNED_RUNTIME_TAG
    lastUsedFallbackRuntime = true
    return fetchAndValidateManifestAt(fallbackUrl, PINNED_RUNTIME_TAG)
  }

  private fun fetchAndValidateManifestAt(urlStr: String, tagLabel: String): Result<RuntimeManifest> {
    if (!WhatsAppArchiveVerifier.isTrustedReleaseUrl(urlStr, testAllowInsecureLoopback)) {
      return Result.failure(SecurityException("Manifest URL is not a trusted GitHub Releases HTTPS URL."))
    }
    val textRes = httpGetTextWithRedirects(urlStr, tagLabel = tagLabel)
    val body = textRes.getOrElse { return Result.failure(it) }
    val manifestRes = RuntimeManifest.parseAndValidate(body)
    val manifest = manifestRes.getOrElse { return Result.failure(it) }
    if (!WhatsAppArchiveVerifier.isTrustedReleaseUrl(manifest.downloadUrl, testAllowInsecureLoopback)) {
      return Result.failure(SecurityException("Runtime download URL is not a trusted GitHub Releases HTTPS URL."))
    }
    if (manifest.dependenciesUrl.isNotBlank() &&
      !WhatsAppArchiveVerifier.isTrustedReleaseUrl(manifest.dependenciesUrl, testAllowInsecureLoopback)
    ) {
      return Result.failure(SecurityException("Dependencies download URL is not a trusted GitHub Releases HTTPS URL."))
    }
    return Result.success(manifest)
  }

  private fun httpGetTextWithRedirects(
    urlStr: String,
    acceptHeader: String = "application/json",
    tagLabel: String = PINNED_RUNTIME_TAG,
  ): Result<String> {
    var currentUrl = urlStr
    repeat(MAX_REDIRECTS) {
      if (!WhatsAppArchiveVerifier.isTrustedReleaseUrl(currentUrl, testAllowInsecureLoopback)) {
        return Result.failure(SecurityException("Blocked redirect to untrusted host: $currentUrl"))
      }
      var conn: HttpURLConnection? = null
      try {
        conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
          instanceFollowRedirects = false
          requestMethod = "GET"
          connectTimeout = CONNECT_TIMEOUT_MS
          readTimeout = READ_TIMEOUT_MS
          setRequestProperty("Accept", acceptHeader)
        }
        val code = conn.responseCode
        if (code in 300..399) {
          val loc = conn.getHeaderField("Location").orEmpty()
          if (loc.isBlank()) return Result.failure(IllegalStateException("Redirect missing Location header."))
          currentUrl = URL(URL(currentUrl), loc).toString()
        } else if (code in 200..299) {
          val body = conn.inputStream.bufferedReader(StandardCharsets.UTF_8).use { it.readText() }
          return Result.success(body)
        } else {
          return Result.failure(IllegalStateException("Runtime manifest unavailable (HTTP $code) for $tagLabel. Publish a runtime release first."))
        }
      } catch (e: Exception) {
        return Result.failure(IllegalStateException("Failed to fetch manifest: ${e.message ?: "network error"}"))
      } finally {
        runCatching { conn?.disconnect() }
      }
    }
    return Result.failure(IllegalStateException("Too many redirects fetching runtime manifest."))
  }

  private fun downloadFileWithProgress(
    url: String,
    targetFile: File,
    partDir: File,
    expectedSize: Long,
    baseDownloaded: Long,
    totalExpected: Long,
  ): Result<File> {
    var currentUrl = url
    val partFile = File(partDir, "${targetFile.name}.part")
    partFile.parentFile?.mkdirs()

    repeat(MAX_REDIRECTS) {
      if (!WhatsAppArchiveVerifier.isTrustedReleaseUrl(currentUrl, testAllowInsecureLoopback)) {
        return Result.failure(SecurityException("Blocked download from untrusted host: $currentUrl"))
      }
      var conn: HttpURLConnection? = null
      try {
        conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
          instanceFollowRedirects = false
          requestMethod = "GET"
          connectTimeout = CONNECT_TIMEOUT_MS
          readTimeout = READ_TIMEOUT_MS
        }
        val code = conn.responseCode
        if (code in 300..399) {
          val loc = conn.getHeaderField("Location").orEmpty()
          if (loc.isBlank()) return Result.failure(IllegalStateException("Download redirect missing Location."))
          currentUrl = URL(URL(currentUrl), loc).toString()
        } else if (code in 200..299) {
          val buf = ByteArray(16 * 1024)
          var written = 0L
          conn.inputStream.use { input ->
            FileOutputStream(partFile).use { output ->
              while (true) {
                if (cancelRequested.get()) {
                  partFile.delete()
                  return Result.failure(InterruptedException("Download cancelled."))
                }
                val n = input.read(buf)
                if (n <= 0) break
                output.write(buf, 0, n)
                written += n
                val overallDl = baseDownloaded + written
                val pct =
                  if (totalExpected > 0L) {
                    (20 + ((overallDl.toDouble() / totalExpected.toDouble()) * 50.0)).toInt().coerceIn(20, 70)
                  } else {
                    45
                  }
                _snapshot.update { it.copy(downloadedBytes = overallDl, progressPercent = pct) }
              }
            }
          }
          if (expectedSize > 0L && written != expectedSize) {
            partFile.delete()
            return Result.failure(IllegalStateException("Download incomplete: received $written of $expectedSize bytes."))
          }
          targetFile.parentFile?.mkdirs()
          if (targetFile.exists()) targetFile.delete()
          if (!partFile.renameTo(targetFile)) {
            partFile.copyTo(targetFile, overwrite = true)
            partFile.delete()
          }
          return Result.success(targetFile)
        } else {
          return Result.failure(IllegalStateException("Download failed (HTTP $code)."))
        }
      } catch (e: Exception) {
        partFile.delete()
        return Result.failure(IllegalStateException("Download interrupted: ${e.message ?: "network error"}"))
      } finally {
        runCatching { conn?.disconnect() }
      }
    }
    return Result.failure(IllegalStateException("Too many redirects while downloading runtime."))
  }

  private fun computeWxNotice(check: RuntimeCheckResult): String {
    return if (!check.hasBundledNativeLibs && check.hasPrivateNativeLibs && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      "Runtime downloaded & verified in private storage, but Android 10+ (API ${Build.VERSION.SDK_INT}) blocks loading downloaded .so binaries from writable data folders (W^X). Install the runtime-enabled APK release built with NDK r29+ to execute libnode.so directly."
    } else {
      ""
    }
  }

  private fun cleanupStagingAndPartials(layout: WhatsAppStorageLayout) {
    runCatching {
      layout.stagingDir.listFiles()?.forEach { it.deleteRecursively() }
    }
  }

  private fun findFileRecursive(dir: File, name: String): File? {
    if (!dir.exists()) return null
    return dir.walkTopDown().firstOrNull { it.isFile && it.name == name }
  }

  private fun savePersistedRecord(installDir: File, record: InstalledRuntimeRecord) {
    runCatching {
      installDir.mkdirs()
      File(installDir, STATE_FILE_NAME).writeText(record.toJson().toString(), StandardCharsets.UTF_8)
    }
  }

  internal fun loadPersistedRecord(installDir: File): InstalledRuntimeRecord? {
    val file = File(installDir, STATE_FILE_NAME)
    if (!file.exists()) return null
    return runCatching {
      InstalledRuntimeRecord.fromJson(JSONObject(file.readText(StandardCharsets.UTF_8)))
    }.getOrNull()
  }
}
