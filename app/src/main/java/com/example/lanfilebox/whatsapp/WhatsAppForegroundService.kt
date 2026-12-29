package com.example.lanfilebox.whatsapp

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.Network
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Dedicated single-instance foreground service hosting the embedded local wa-toolkit
 * Node.js engine and SSE event client while Android permits background execution.
 */
class WhatsAppForegroundService : Service() {

  companion object {
    private const val CHANNEL_ID = "wa_engine_channel"
    private const val NOTIFICATION_ID = 4202
    private const val ACTION_START = "com.example.lanfilebox.WA_START"
    private const val ACTION_STOP = "com.example.lanfilebox.WA_STOP"
    private const val WAKE_LOCK_ACTIVE_TIMEOUT_MS = 3 * 60 * 1000L
    private const val WAKE_LOCK_DOZE_TIMEOUT_MS = 45 * 1000L
    private const val POLL_INTERACTIVE_MS = 10_000L
    private const val POLL_SCREEN_OFF_MS = 30_000L
    private const val POLL_POWER_SAVE_MS = 45_000L

    @Volatile private var instanceRunning = false
    @Volatile private var userRequestedStop = false
    private val bootInProgress = java.util.concurrent.atomic.AtomicBoolean(false)
    private val supervisorGeneration = java.util.concurrent.atomic.AtomicLong(0L)

    private const val PIPELINE_STALL_MS = 30_000L

    data class HealthDimensions(
      val processHealthy: Boolean,
      val socketOpen: Boolean,
      val upsertObserved: Boolean,
      val upsertLagMs: Long,
      val pendingUpsertBatches: Int,
      val sseHealthy: Boolean,
      val sseStale: Boolean,
      val oldestPendingAgeMs: Long = 0L,
      val pipelineStalled: Boolean = false,
    ) {
      val overallSummary: String
        get() =
          buildString {
            append("proc=").append(if (processHealthy) "ok" else "down")
            append(" sock=").append(if (socketOpen) "open" else "not_open")
            append(" upsert=").append(if (upsertObserved) "seen" else "none")
            if (pendingUpsertBatches > 0) append(" q=").append(pendingUpsertBatches)
            if (pipelineStalled) append(" stall=true")
            append(" sse=").append(if (sseHealthy) "live" else if (sseStale) "stale" else "off")
          }
    }

    /** Evaluates process, socket, upsert-activity, stall, and SSE health as distinct dimensions. */
    internal fun evaluateHealthDimensions(
      snap: WhatsAppBridgeState,
      apiHealthy: Boolean,
      nowMs: Long = System.currentTimeMillis(),
    ): HealthDimensions {
      val sseStale =
        !snap.sseConnected ||
          (snap.sseLastPingMs > 0L && nowMs - snap.sseLastPingMs >= 45_000L)
      val oldestPendingAgeMs =
        if (snap.pendingUpsertBatches > 0 && snap.oldestPendingUpsertAtMs > 0L) {
          (nowMs - snap.oldestPendingUpsertAtMs).coerceAtLeast(0L)
        } else {
          0L
        }
      val socketOpen = snap.connectionState == "open"
      val pendingTooOld = socketOpen && snap.pendingUpsertBatches > 0 && oldestPendingAgeMs >= PIPELINE_STALL_MS
      val wsActiveWhileUnprocessed =
        socketOpen &&
          snap.wsFramesSeen > 0 &&
          snap.lastWsFrameAtMs > 0L &&
          (nowMs - snap.lastWsFrameAtMs) in 0L..PIPELINE_STALL_MS &&
          snap.upsertBatchesSeen > snap.upsertBatchesProcessed &&
          snap.lastUpsertProcessedAtMs > 0L &&
          (nowMs - snap.lastUpsertProcessedAtMs) >= PIPELINE_STALL_MS
      return HealthDimensions(
        processHealthy = apiHealthy,
        socketOpen = socketOpen,
        upsertObserved = snap.syncUpsertsSeen > 0 || snap.syncLastUpsertAtMs > 0L,
        upsertLagMs = snap.lastUpsertQueueLagMs,
        pendingUpsertBatches = snap.pendingUpsertBatches,
        sseHealthy = snap.sseConnected && !sseStale,
        sseStale = sseStale,
        oldestPendingAgeMs = oldestPendingAgeMs,
        pipelineStalled = pendingTooOld || wsActiveWhileUnprocessed,
      )
    }

    /** Computes adaptive supervisor interval to save battery during screen-off/Doze. */
    internal fun computeAdaptivePollIntervalMs(
      isInteractive: Boolean,
      isPowerSaveMode: Boolean,
      isDeviceIdleMode: Boolean,
    ): Long =
      when {
        isPowerSaveMode || isDeviceIdleMode -> POLL_POWER_SAVE_MS
        !isInteractive -> POLL_SCREEN_OFF_MS
        else -> POLL_INTERACTIVE_MS
      }

    fun startService(context: Context): Pair<Boolean, String> {
      val appCtx = context.applicationContext
      WhatsAppStartupDiagnostics.markStage(appCtx, StartupStage.FGS_START_REQUESTED)
      val intent = Intent(appCtx, WhatsAppForegroundService::class.java).apply {
        action = ACTION_START
      }
      return try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
          appCtx.startForegroundService(intent)
        } else {
          appCtx.startService(intent)
        }
        true to "Foreground service start requested."
      } catch (t: Throwable) {
        val msg = "Could not start WhatsApp foreground service (${t.javaClass.simpleName}): ${t.message ?: "blocked by Android"}"
        WhatsAppStartupDiagnostics.recordHandledFailure(appCtx, StartupStage.FGS_START_REQUESTED, msg, t)
        false to msg
      }
    }

    fun stopService(context: Context) {
      val appCtx = context.applicationContext
      val intent = Intent(appCtx, WhatsAppForegroundService::class.java).apply {
        action = ACTION_STOP
      }
      runCatching { appCtx.startService(intent) }
    }

    fun isRunning(): Boolean = instanceRunning
  }

  private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private var notifCollectorJob: Job? = null
  private var networkCallback: ConnectivityManager.NetworkCallback? = null
  private var wakeLock: PowerManager.WakeLock? = null
  private var wifiLock: WifiManager.WifiLock? = null
  @Volatile private var supervisorThread: Thread? = null
  @Volatile private var lastHealthyOpenMs: Long = 0L
  @Volatile private var stuckSinceMs: Long = 0L
  @Volatile private var idleSinceMs: Long = 0L
  @Volatile private var closedSinceMs: Long = 0L
  @Volatile private var lastRecoverAttemptMs: Long = 0L
  @Volatile private var recoverBackoffIndex: Int = 0
  private val recoverBackoffsMs = longArrayOf(4_000L, 10_000L, 20_000L, 45_000L)

  override fun onBind(intent: Intent?): IBinder? = null

  override fun onCreate() {
    super.onCreate()
    createChannel()
    WhatsAppNotificationHelper.ensureChannel(this)
  }

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    if (intent?.action == ACTION_STOP) {
      userRequestedStop = true
      shutdownEngine()
      stopSelf()
      return START_NOT_STICKY
    }
    userRequestedStop = false

    WhatsAppStartupDiagnostics.markStage(applicationContext, StartupStage.FGS_ON_START_COMMAND)
    val fgOk =
      runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
          startForeground(
            NOTIFICATION_ID,
            buildNotification("Checking embedded WhatsApp engine…"),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
          )
        } else {
          startForeground(NOTIFICATION_ID, buildNotification("Checking embedded WhatsApp engine…"))
        }
      }
    if (fgOk.isFailure) {
      val err = fgOk.exceptionOrNull()
      val msg = "startForeground() failed (${err?.javaClass?.simpleName}): ${err?.message ?: "unknown error"}"
      WhatsAppStartupDiagnostics.recordHandledFailure(applicationContext, StartupStage.FGS_ON_START_COMMAND, msg, err)
      WhatsAppEngineManager.refreshCrashReportFromService(applicationContext)
      WhatsAppApiClient.updateEngineState {
        it.copy(engineState = "error", lastError = msg)
      }
      WhatsAppEngineManager.syncRuntimeStatusFromService("error", msg)
      instanceRunning = false
      stopSelf()
      return START_NOT_STICKY
    }
    WhatsAppStartupDiagnostics.markStage(applicationContext, StartupStage.FGS_START_FOREGROUND_OK)

    if (!instanceRunning) {
      instanceRunning = true
      acquireKeepAliveLocks()
      registerNetworkWatcher()
      startNotificationCollector()
      startSupervisorWatchdog()
      if (bootInProgress.compareAndSet(false, true)) {
        val appCtx = applicationContext
        val bootThread =
          Thread(
            {
              try {
                bootEngine()
              } catch (t: Throwable) {
                val msg = "WhatsApp boot failed (${t.javaClass.simpleName}): ${t.message ?: "unknown error"}"
                WhatsAppStartupDiagnostics.recordHandledFailure(appCtx, StartupStage.BOOT_ENGINE_BEGIN, msg, t)
                WhatsAppEngineManager.refreshCrashReportFromService(appCtx)
                WhatsAppApiClient.updateEngineState {
                  it.copy(engineState = "error", lastError = msg)
                }
                WhatsAppEngineManager.syncRuntimeStatusFromService("error", msg)
                runCatching { updateNotification("WhatsApp engine recovering…") }
                // Keep supervisor alive when the runtime exists so auto-recovery can retry.
                val hasRuntime = WhatsAppNodeBridge.inspectRuntime(appCtx).available
                if (!hasRuntime || userRequestedStop) {
                  instanceRunning = false
                  stopSupervisorWatchdog()
                  runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
                  stopSelf()
                }
              } finally {
                bootInProgress.set(false)
              }
            },
            "wa-engine-boot",
          )
        bootThread.isDaemon = true
        bootThread.start()
      }
    }
    val runtimeAvailable = WhatsAppNodeBridge.inspectRuntime(applicationContext).available
    return if (!userRequestedStop && runtimeAvailable) START_STICKY else START_NOT_STICKY
  }

  private fun bootEngine() {
    if (!instanceRunning) return
    WhatsAppStartupDiagnostics.markStage(applicationContext, StartupStage.BOOT_ENGINE_BEGIN)
    WhatsAppKeystoreManager.ensureStorageLayout(applicationContext)
    val check = WhatsAppNodeBridge.inspectRuntime(applicationContext)
    if (!check.available) {
      WhatsAppStartupDiagnostics.recordHandledFailure(applicationContext, StartupStage.RUNTIME_INSPECT_OK, check.detailMessage)
      WhatsAppApiClient.updateEngineState {
        it.copy(
          engineState = "runtime_missing",
          runtimeAvailable = false,
          runtimeMessage = check.detailMessage,
          lastError = check.detailMessage,
        )
      }
      WhatsAppEngineManager.syncRuntimeStatusFromService("runtime_missing", check.detailMessage)
      runCatching { updateNotification("WhatsApp runtime not installed (setup required)") }
      instanceRunning = false
      runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
      stopSelf()
      return
    }

    val port = WhatsAppKeystoreManager.getLoopbackPort(applicationContext)
    val apiKey = WhatsAppKeystoreManager.getOrCreateApiKey(applicationContext)
    WhatsAppApiClient.updateEngineState {
      it.copy(
        engineState = "starting",
        runtimeAvailable = true,
        runtimeMessage = check.detailMessage,
        startedAtMs = System.currentTimeMillis(),
        lastError = "",
      )
    }
    WhatsAppEngineManager.syncRuntimeStatusFromService("starting", "")
    val (ok, msg) = WhatsAppNodeBridge.launchIfAvailable(applicationContext, port, apiKey)
    if (!ok) {
      WhatsAppApiClient.updateEngineState {
        it.copy(engineState = "error", lastError = msg)
      }
      WhatsAppEngineManager.syncRuntimeStatusFromService("error", msg)
      runCatching { updateNotification("WhatsApp engine error") }
      instanceRunning = false
      runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
      stopSelf()
      return
    }

    WhatsAppStartupDiagnostics.markStage(applicationContext, StartupStage.HEALTH_CHECK_BEGIN, "127.0.0.1:$port")
    val waitThread =
      Thread(
        {
          try {
            var ready = false
            var exitedEarly = false
            for (i in 0 until 30) {
              if (!instanceRunning) return@Thread
              if (WhatsAppApiClient.checkHealth(applicationContext)) {
                ready = true
                break
              }
              if (i >= 2 && !WhatsAppNodeBridge.isEngineThreadActive()) {
                exitedEarly = true
                break
              }
              try {
                Thread.sleep(500L)
              } catch (_: InterruptedException) {
                return@Thread
              }
            }
            if (ready && instanceRunning) {
              WhatsAppStartupDiagnostics.markHealthy(applicationContext)
              runCatching { WhatsAppApiClient.fetchStatus(applicationContext) }
              runCatching { WhatsAppApiClient.startSse(applicationContext) }
              WhatsAppEngineManager.syncRuntimeStatusFromService("running", "")
              runCatching { updateNotification("Local WhatsApp engine active on 127.0.0.1:$port") }
            } else if (exitedEarly && instanceRunning) {
              val err =
                WhatsAppApiClient.state.value.lastError.ifBlank {
                  WhatsAppStartupDiagnostics.readJsLastErrorSummary(applicationContext).ifBlank {
                    "Embedded Node.js exited before the local API became ready on 127.0.0.1:$port."
                  }
                }
              WhatsAppApiClient.updateEngineState { it.copy(engineState = "error", lastError = err) }
              WhatsAppEngineManager.syncRuntimeStatusFromService("error", err)
              runCatching { updateNotification("WhatsApp engine exited during startup") }
              instanceRunning = false
              stopSupervisorWatchdog()
              runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
              stopSelf()
            } else if (instanceRunning) {
              val jsErr = WhatsAppStartupDiagnostics.readJsLastErrorSummary(applicationContext)
              val err =
                if (jsErr.isNotBlank()) {
                  "Local API health check timed out on 127.0.0.1:$port. Last JS error: $jsErr"
                } else {
                  "Local API health check timed out on 127.0.0.1:$port."
                }
              WhatsAppStartupDiagnostics.recordHandledFailure(applicationContext, StartupStage.HEALTH_CHECK_TIMEOUT, err)
              WhatsAppEngineManager.refreshCrashReportFromService(applicationContext)
              WhatsAppApiClient.updateEngineState {
                it.copy(engineState = "error", lastError = err)
              }
              WhatsAppEngineManager.syncRuntimeStatusFromService("error", err)
              runCatching { updateNotification("WhatsApp engine health check failed") }
            }
          } catch (t: Throwable) {
            val msg = "Health check watcher error (${t.javaClass.simpleName}): ${t.message ?: "unknown"}"
            WhatsAppStartupDiagnostics.recordHandledFailure(applicationContext, StartupStage.HEALTH_CHECK_BEGIN, msg, t)
            WhatsAppEngineManager.refreshCrashReportFromService(applicationContext)
            WhatsAppApiClient.updateEngineState { it.copy(engineState = "error", lastError = msg) }
            WhatsAppEngineManager.syncRuntimeStatusFromService("error", msg)
          }
        },
        "wa-health-wait",
      )
    waitThread.isDaemon = true
    waitThread.start()
  }

  private fun startNotificationCollector() {
    if (notifCollectorJob?.isActive == true) return
    val appCtx = applicationContext
    notifCollectorJob =
      serviceScope.launch {
        WhatsAppApiClient.liveEvents.collect { event ->
          runCatching {
            WhatsAppNotificationHelper.recordIncomingEvent(appCtx, event)
          }
        }
      }
  }

  private fun stopNotificationCollector() {
    notifCollectorJob?.cancel()
    notifCollectorJob = null
  }

  private fun startSupervisorWatchdog() {
    val existing = supervisorThread
    if (existing != null && existing.isAlive) return
    val appCtx = applicationContext
    val gen = supervisorGeneration.incrementAndGet()
    val worker =
      Thread(
        {
          var consecutiveHealthFails = 0
          while (instanceRunning && !userRequestedStop && supervisorGeneration.get() == gen) {
            val pm = appCtx.getSystemService(PowerManager::class.java)
            val isInteractive = pm?.isInteractive ?: true
            val isPowerSave = pm?.isPowerSaveMode ?: false
            val isIdle = pm?.isDeviceIdleMode ?: false
            val sleepMs = computeAdaptivePollIntervalMs(isInteractive, isPowerSave, isIdle)
            try {
              Thread.sleep(sleepMs)
            } catch (_: InterruptedException) {
              break
            }
            if (!instanceRunning || userRequestedStop || supervisorGeneration.get() != gen) break
            acquireKeepAliveLocks()
            if (bootInProgress.get()) continue
            if (!WhatsAppNodeBridge.isNodeProcessLaunched()) continue

            val healthy = WhatsAppApiClient.checkHealth(appCtx)
            if (healthy) {
              consecutiveHealthFails = 0
              runCatching { WhatsAppApiClient.fetchStatus(appCtx) }
            } else {
              consecutiveHealthFails += 1
            }

            if (!instanceRunning || userRequestedStop || supervisorGeneration.get() != gen) break
            val snap = WhatsAppApiClient.state.value
            val now = System.currentTimeMillis()
            val conn = snap.connectionState
            val dims = evaluateHealthDimensions(snap, healthy, now)
            if (dims.socketOpen && dims.processHealthy) {
              if (lastHealthyOpenMs == 0L) lastHealthyOpenMs = now
              stuckSinceMs = 0L
              idleSinceMs = 0L
              closedSinceMs = 0L
              if (now - lastHealthyOpenMs >= 90_000L) {
                recoverBackoffIndex = 0
              }
              if (dims.sseStale) {
                runCatching { WhatsAppApiClient.reconnectSse(appCtx) }
              }
              continue
            }

            lastHealthyOpenMs = 0L
            if (conn == "qr" || conn == "logged_out" || snap.waitingForLink) {
              stuckSinceMs = 0L
              idleSinceMs = 0L
              closedSinceMs = 0L
              continue
            }

            if (conn == "idle" && !snap.waitingForLink) {
              if (idleSinceMs == 0L) idleSinceMs = now
            } else {
              idleSinceMs = 0L
            }

            if (conn == "connecting" && !snap.waitingForLink) {
              if (stuckSinceMs == 0L) stuckSinceMs = now
            } else {
              stuckSinceMs = 0L
            }

            if (conn == "closed") {
              if (closedSinceMs == 0L) closedSinceMs = now
            } else {
              closedSinceMs = 0L
            }

            val shouldRecover =
              consecutiveHealthFails >= 2 ||
                snap.engineState == "error" ||
                (conn == "closed" && snap.lastDisconnectSummary.contains("fatal=true")) ||
                (idleSinceMs > 0L && now - idleSinceMs >= 15_000L) ||
                (stuckSinceMs > 0L && now - stuckSinceMs >= 45_000L) ||
                (closedSinceMs > 0L && now - closedSinceMs >= 45_000L)

            if (shouldRecover) {
              val waitMs = recoverBackoffsMs[recoverBackoffIndex.coerceIn(0, recoverBackoffsMs.lastIndex)]
              if (now - lastRecoverAttemptMs >= waitMs) {
                lastRecoverAttemptMs = now
                recoverBackoffIndex = (recoverBackoffIndex + 1).coerceAtMost(recoverBackoffsMs.lastIndex)
                runCatching { updateNotification("Auto-recovering WhatsApp connection…") }
                val (recCode, _) = WhatsAppApiClient.recoverEngine(appCtx)
                if (recCode in 200..299) {
                  consecutiveHealthFails = 0
                  stuckSinceMs = 0L
                  idleSinceMs = 0L
                  closedSinceMs = 0L
                  if (WhatsAppApiClient.checkHealth(appCtx)) {
                    WhatsAppApiClient.updateEngineState { it.copy(engineState = "running", lastError = "") }
                    WhatsAppEngineManager.syncRuntimeStatusFromService("running", "")
                  }
                  runCatching { WhatsAppApiClient.fetchStatus(appCtx) }
                  runCatching { WhatsAppApiClient.startSse(appCtx) }
                  val port = WhatsAppKeystoreManager.getLoopbackPort(appCtx)
                  runCatching { updateNotification("Local WhatsApp engine active on 127.0.0.1:$port") }
                }
              }
            }
          }
          if (supervisorThread === Thread.currentThread()) {
            supervisorThread = null
          }
        },
        "wa-supervisor",
      )
    worker.isDaemon = true
    supervisorThread = worker
    worker.start()
  }

  private fun stopSupervisorWatchdog() {
    supervisorGeneration.incrementAndGet()
    supervisorThread?.interrupt()
    supervisorThread = null
  }

  private fun registerNetworkWatcher() {
    val cm = getSystemService(ConnectivityManager::class.java) ?: return
    val cb =
      object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
          if (!instanceRunning || userRequestedStop || bootInProgress.get()) return
          Thread(
            {
              if (!instanceRunning || userRequestedStop || bootInProgress.get()) return@Thread
              val appCtx = applicationContext
              recoverBackoffIndex = 0
              val (code, _) = WhatsAppApiClient.fetchStatus(appCtx)
              val snap = WhatsAppApiClient.state.value
              if (snap.waitingForLink) return@Thread
              val needsRecover =
                code !in 200..299 ||
                  (snap.connectionState != "open" && snap.connectionState != "qr" && snap.connectionState != "logged_out")
              if (needsRecover) {
                val now = System.currentTimeMillis()
                if (WhatsAppNodeBridge.isNodeProcessLaunched() && now - lastRecoverAttemptMs >= 10_000L) {
                  lastRecoverAttemptMs = now
                  val (recCode, _) = WhatsAppApiClient.recoverEngine(appCtx)
                  if (recCode in 200..299 && WhatsAppApiClient.checkHealth(appCtx)) {
                    WhatsAppApiClient.updateEngineState { it.copy(engineState = "running", lastError = "") }
                    WhatsAppEngineManager.syncRuntimeStatusFromService("running", "")
                  }
                  runCatching { WhatsAppApiClient.fetchStatus(appCtx) }
                  runCatching { WhatsAppApiClient.startSse(appCtx) }
                }
              } else if (!snap.sseConnected) {
                runCatching { WhatsAppApiClient.startSse(appCtx) }
              }
            },
            "wa-net-recover",
          ).start()
        }
      }
    runCatching { cm.registerDefaultNetworkCallback(cb) }
    networkCallback = cb
  }

  private fun unregisterNetworkWatcher() {
    val cb = networkCallback ?: return
    val cm = getSystemService(ConnectivityManager::class.java)
    runCatching { cm?.unregisterNetworkCallback(cb) }
    networkCallback = null
  }

  private fun acquireKeepAliveLocks() {
    val pm = getSystemService(PowerManager::class.java)
    val isPowerSave = pm?.isPowerSaveMode ?: false
    val isIdle = pm?.isDeviceIdleMode ?: false
    val wakeTimeoutMs =
      if (isPowerSave || isIdle) WAKE_LOCK_DOZE_TIMEOUT_MS else WAKE_LOCK_ACTIVE_TIMEOUT_MS
    runCatching {
      if (wakeLock == null) {
        wakeLock = pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "LANFileBox:WhatsAppEngine")?.apply {
          setReferenceCounted(false)
        }
      }
      wakeLock?.acquire(wakeTimeoutMs)
    }
    runCatching {
      // Avoid pinning low-latency Wi-Fi radio while the device explicitly enters Power Save / Doze.
      if (isPowerSave || isIdle) {
        if (wifiLock?.isHeld == true) wifiLock?.release()
        return@runCatching
      }
      if (wifiLock == null) {
        val wm = applicationContext.getSystemService(WifiManager::class.java)
        @Suppress("DEPRECATION")
        val mode =
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            WifiManager.WIFI_MODE_FULL_LOW_LATENCY
          } else {
            WifiManager.WIFI_MODE_FULL_HIGH_PERF
          }
        wifiLock = wm?.createWifiLock(mode, "LANFileBox:WhatsAppWifi")?.apply {
          setReferenceCounted(false)
        }
      }
      if (wifiLock?.isHeld == false) {
        wifiLock?.acquire()
      }
    }
  }

  private fun releaseKeepAliveLocks() {
    runCatching {
      if (wakeLock?.isHeld == true) wakeLock?.release()
    }
    wakeLock = null
    runCatching {
      if (wifiLock?.isHeld == true) wifiLock?.release()
    }
    wifiLock = null
  }

  private fun shutdownEngine(pauseNode: Boolean = userRequestedStop) {
    instanceRunning = false
    bootInProgress.set(false)
    stopNotificationCollector()
    stopSupervisorWatchdog()
    unregisterNetworkWatcher()
    releaseKeepAliveLocks()
    WhatsAppApiClient.stopSse()
    if (pauseNode) {
      if (WhatsAppNodeBridge.isNodeProcessLaunched()) {
        Thread({ runCatching { WhatsAppApiClient.pauseEngine(applicationContext) } }, "wa-pause").start()
      }
      WhatsAppStartupDiagnostics.markStopped(applicationContext)
      WhatsAppApiClient.updateEngineState {
        it.copy(
          engineState = "stopped",
          sseConnected = false,
        )
      }
      WhatsAppEngineManager.syncRuntimeStatusFromService("stopped", "")
    }
  }

  override fun onTaskRemoved(rootIntent: Intent?) {
    // Keep the WhatsApp connection alive when the user swipes the task card away
    // unless they explicitly pressed Stop.
    if (!userRequestedStop && instanceRunning) {
      super.onTaskRemoved(rootIntent)
      return
    }
    super.onTaskRemoved(rootIntent)
  }

  override fun onDestroy() {
    // Only pause the embedded Node.js WhatsApp engine when the user explicitly stopped it.
    // On OS service restarts/recreation, leave Node alive so it never gets stuck in "idle".
    shutdownEngine(pauseNode = userRequestedStop)
    super.onDestroy()
  }

  private fun createChannel() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val nm = getSystemService(NotificationManager::class.java) ?: return
      val ch = NotificationChannel(
        CHANNEL_ID,
        "Local WhatsApp Engine",
        NotificationManager.IMPORTANCE_LOW,
      )
      ch.description = "Runs the local embedded WhatsApp personal-chat engine on 127.0.0.1"
      nm.createNotificationChannel(ch)
    }
  }

  private fun updateNotification(text: String) {
    val nm = getSystemService(NotificationManager::class.java) ?: return
    nm.notify(NOTIFICATION_ID, buildNotification(text))
  }

  private fun buildNotification(text: String): Notification {
    val pi =
      PendingIntent.getActivity(
        this,
        0,
        Intent(this, MainActivity::class.java),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
      )
    return NotificationCompat.Builder(this, CHANNEL_ID)
      .setSmallIcon(R.mipmap.ic_launcher)
      .setContentTitle("LAN FileBox • WhatsApp")
      .setContentText(text)
      .setOngoing(true)
      .setContentIntent(pi)
      .build()
  }
}
