package com.example

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkRequest
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import kotlin.math.sqrt
import com.example.lanfilebox.CapabilityCatalog
import com.example.lanfilebox.DeveloperInfo
import com.example.lanfilebox.FileServerEngine
import com.example.lanfilebox.GeminiAssistantManager
import com.example.lanfilebox.HostAccessibilityManager
import com.example.lanfilebox.HostAppsManager
import com.example.lanfilebox.HostAudioManager
import com.example.lanfilebox.HostBluetoothManager
import com.example.lanfilebox.HostDisplayManager
import com.example.lanfilebox.HostLocationManager
import com.example.lanfilebox.HostNotificationManager
import com.example.lanfilebox.HostPhoneManager
import com.example.lanfilebox.HostSmsManager
import com.example.lanfilebox.HostUtilitiesManager
import com.example.lanfilebox.LanPinAuthenticator
import com.example.lanfilebox.SafDriveManager
import com.example.lanfilebox.ServerAddressAnnouncer
import com.example.lanfilebox.ShareAccessManager
import com.example.lanfilebox.StorageOperations
import com.example.lanfilebox.StorageVolumeRegistry
import com.example.lanfilebox.TelemetryAndReportManager
import com.example.lanfilebox.ThumbnailManager
import com.example.lanfilebox.TlsCertificateManager
import com.example.lanfilebox.WebUiTemplate
import com.example.lanfilebox.whatsapp.WhatsAppProxyHandler
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import org.json.JSONArray
import org.json.JSONObject

class HttpFileServerService : Service() {

  companion object {
    private const val TAG = "HttpFileServerService"
    private const val CHANNEL_ID = "lan_filebox_server_channel"
    private const val NOTIFICATION_ID = 4080

    const val ACTION_START = "com.example.action.START_SERVER"
    const val ACTION_STOP = "com.example.action.STOP_SERVER"
    const val ACTION_RESTART = "com.example.action.RESTART_SERVER"
    const val ACTION_UPDATE_LOCKS = "com.example.action.UPDATE_LOCKS"
    const val ACTION_UPDATE_ANNOUNCER = "com.example.action.UPDATE_ANNOUNCER"
    const val ACTION_TOGGLE_SHAKE = "com.example.action.TOGGLE_SHAKE"
    const val ACTION_SNOOZE_HUB_10M = "com.example.action.SNOOZE_HUB_10M"
    const val EXTRA_STARTED_FROM_BOOT = "extra_started_from_boot"

    private val _latestPeakGForce = kotlinx.coroutines.flow.MutableStateFlow(1.0f)
    val latestPeakGForce: kotlinx.coroutines.flow.StateFlow<Float> = _latestPeakGForce

    fun resetPeakGForce() {
      _latestPeakGForce.value = 1.0f
    }

    fun startService(context: Context) {
      val intent =
        Intent(context, HttpFileServerService::class.java).apply {
          action = ACTION_START
          putExtra(EXTRA_STARTED_FROM_BOOT, false)
        }
      ContextCompat.startForegroundService(context, intent)
    }

    fun startFromBoot(context: Context) {
      val intent =
        Intent(context, HttpFileServerService::class.java).apply {
          action = ACTION_START
          putExtra(EXTRA_STARTED_FROM_BOOT, true)
        }
      ContextCompat.startForegroundService(context, intent)
    }

    fun startFromHub(context: Context) {
      val intent =
        Intent(context, HttpFileServerService::class.java).apply {
          action = ACTION_START
          putExtra(EXTRA_STARTED_FROM_BOOT, false)
          putExtra(FsiScheduler.EXTRA_STARTED_FROM_HUB, true)
        }
      ContextCompat.startForegroundService(context, intent)
    }

    fun stopService(context: Context) {
      val intent = Intent(context, HttpFileServerService::class.java).apply { action = ACTION_STOP }
      context.startService(intent)
    }

    fun restartService(context: Context) {
      val intent =
        Intent(context, HttpFileServerService::class.java).apply { action = ACTION_RESTART }
      ContextCompat.startForegroundService(context, intent)
    }

    fun syncLocks(context: Context) {
      if (ServerRuntimeBus.state.value.status == ServerStatus.RUNNING) {
        val intent =
          Intent(context, HttpFileServerService::class.java).apply { action = ACTION_UPDATE_LOCKS }
        context.startService(intent)
      }
    }

    fun syncAnnouncer(context: Context) {
      if (ServerRuntimeBus.state.value.status == ServerStatus.RUNNING) {
        val intent =
          Intent(context, HttpFileServerService::class.java).apply { action = ACTION_UPDATE_ANNOUNCER }
        context.startService(intent)
      }
    }

    enum class BatterySafeguardDecision {
      NONE,
      DISABLE_SCREEN_ONLY,
      STOP_SERVER,
    }

    fun evaluateBatterySafeguard(
      percent: Int,
      isCharging: Boolean,
      thresholdPercent: Int,
      action: String,
    ): BatterySafeguardDecision {
      if (isCharging || thresholdPercent <= 0 || percent < 0 || percent > thresholdPercent) {
        return BatterySafeguardDecision.NONE
      }
      return if (action == ServerPreferences.ACTION_SCREEN_ONLY) {
        BatterySafeguardDecision.DISABLE_SCREEN_ONLY
      } else {
        BatterySafeguardDecision.STOP_SERVER
      }
    }

    /**
     * Explicit network exposure policy: never silently broaden from a pinned interface to
     * wildcard 0.0.0.0 unless the user explicitly opted into wildcard fallback.
     */
    internal fun shouldFallbackToWildcardBind(
      configuredBindIp: String,
      fallbackContextRequested: Boolean,
      userAllowedWildcardFallback: Boolean,
    ): Boolean {
      if (!fallbackContextRequested) return false
      if (!userAllowedWildcardFallback) return false
      return configuredBindIp.isNotBlank() &&
        configuredBindIp != ServerPreferences.BIND_ALL_INTERFACES
    }
  }

  class ShakeTriggerTracker(
    private val cooldownMs: Long = 4_000L,
    @Volatile private var spikeGForce: Float = 2.25f,
    @Volatile private var strongSingleSpikeGForce: Float = 3.10f,
    @Volatile private var minSpikeDelta: Float = 10.0f,
    private val minSpikeGapMs: Long = 100L,
    private val spikeWindowMs: Long = 900L,
  ) {
    private var hasLastSample = false
    private var lastX = 0f
    private var lastY = 0f
    private var lastZ = 0f
    private var lastSpikeAtMs = 0L
    private var lastTriggerAtMs = Long.MIN_VALUE
    @Volatile var lastGForce: Float = 1.0f
      private set

    fun updateThresholds(
      spikeGForce: Float,
      strongSingleSpikeGForce: Float,
      minSpikeDelta: Float,
    ) {
      this.spikeGForce = spikeGForce.coerceAtLeast(1.1f)
      this.strongSingleSpikeGForce = strongSingleSpikeGForce.coerceAtLeast(this.spikeGForce + 0.3f)
      this.minSpikeDelta = minSpikeDelta.coerceAtLeast(3.0f)
    }

    fun reset() {
      hasLastSample = false
      lastX = 0f
      lastY = 0f
      lastZ = 0f
      lastSpikeAtMs = 0L
      lastGForce = 1.0f
    }

    fun onAccelerationSample(
      x: Float,
      y: Float,
      z: Float,
      nowMs: Long,
      hubAlreadyVisible: Boolean,
      enabled: Boolean = true,
    ): Boolean {
      if (!enabled || hubAlreadyVisible) {
        lastSpikeAtMs = 0L
        return false
      }
      if (!hasLastSample) {
        hasLastSample = true
        lastX = x
        lastY = y
        lastZ = z
        return false
      }
      val dx = x - lastX
      val dy = y - lastY
      val dz = z - lastZ
      lastX = x
      lastY = y
      lastZ = z

      if (lastTriggerAtMs != Long.MIN_VALUE && nowMs - lastTriggerAtMs < cooldownMs) {
        return false
      }

      val delta = sqrt(dx * dx + dy * dy + dz * dz)
      val gx = x / SensorManager.GRAVITY_EARTH
      val gy = y / SensorManager.GRAVITY_EARTH
      val gz = z / SensorManager.GRAVITY_EARTH
      val gForce = sqrt(gx * gx + gy * gy + gz * gz)
      lastGForce = gForce

      if (gForce < spikeGForce || delta < minSpikeDelta) {
        if (lastSpikeAtMs > 0L && nowMs - lastSpikeAtMs > spikeWindowMs) {
          lastSpikeAtMs = 0L
        }
        return false
      }

      if (gForce >= strongSingleSpikeGForce && delta >= minSpikeDelta * 1.8f) {
        lastSpikeAtMs = 0L
        lastTriggerAtMs = nowMs
        return true
      }

      val elapsedSinceSpike = nowMs - lastSpikeAtMs
      return when {
        lastSpikeAtMs == 0L || elapsedSinceSpike > spikeWindowMs -> {
          lastSpikeAtMs = nowMs
          false
        }
        elapsedSinceSpike >= minSpikeGapMs -> {
          lastSpikeAtMs = 0L
          lastTriggerAtMs = nowMs
          true
        }
        else -> false
      }
    }
  }

  private lateinit var prefs: ServerPreferences
  private lateinit var statsProvider: DeviceStatsProvider
  private lateinit var addressAnnouncer: ServerAddressAnnouncer
  private val mainHandler = Handler(Looper.getMainLooper())
  private var engine: FileServerEngine? = null

  private var wakeLock: PowerManager.WakeLock? = null
  private var screenWakeLock: PowerManager.WakeLock? = null
  private var wifiLock: WifiManager.WifiLock? = null
  private var networkCallback: ConnectivityManager.NetworkCallback? = null
  private var batteryReceiver: BroadcastReceiver? = null
  private var sensorManager: SensorManager? = null
  private var shakeListener: SensorEventListener? = null
  private var screenStateReceiver: BroadcastReceiver? = null
  private val shakeTracker = ShakeTriggerTracker()
  private var lastPeakPublishMs: Long = 0L
  private var windowPeakG: Float = 1.0f
  private var currentNotifText: String = "Starting HTTP server…"
  private var lastTransferNotifMs: Long = 0L
  private var lastTransferNotifHadActive: Boolean = false

  private val pinAuthenticator =
    object : LanPinAuthenticator {
      override fun isPinLockEnabled(): Boolean = prefs.isPinLockActive()

      override fun verifyPin(candidate: String): Boolean = prefs.verifyPinCode(candidate)

      override fun isSessionCookieValid(cookieValue: String?): Boolean =
        prefs.isSessionTokenValid(cookieValue)

      override fun createSessionToken(): String = prefs.createSessionToken()

      override fun invalidateSessions() = prefs.bumpAuthEpoch()

      override fun verifyPinWithRole(candidate: String): String? =
        prefs.verifyPinWithRole(candidate)

      override fun createSessionTokenForRole(role: String): String =
        prefs.createSessionTokenForRole(role)

      override fun getSessionRole(cookieValue: String?): String? =
        prefs.getSessionRole(cookieValue)

      override fun isPublicGuestReadOnlyEnabled(): Boolean =
        prefs.isPublicGuestReadOnlyEnabled()

      override fun createSessionTokenForDevice(role: String, deviceId: String, deviceEpoch: Long): String =
        prefs.createSessionTokenForDevice(role, deviceId, deviceEpoch)

      override fun getSessionRoleForDevice(
        cookieValue: String?,
        deviceEpochLookup: ((String) -> Long?)?,
      ): String? = prefs.getSessionRoleForDevice(cookieValue, deviceEpochLookup)

      override fun invalidateDeviceSession(deviceId: String) {
        com.example.lanfilebox.TrustedDeviceManager.revokeDeviceSession(applicationContext, deviceId)
      }
    }

  override fun onCreate() {
    super.onCreate()
    prefs = ServerPreferences(this)
    statsProvider = DeviceStatsProvider(this)
    addressAnnouncer = ServerAddressAnnouncer(this)
    createNotificationChannel()
    ensureFirebaseAppInitialized(this)
    StorageVolumeRegistry.init(this)
    com.example.lanfilebox.TrustedDeviceManager.init(this)
    HostUtilitiesManager.init(this)
    HostPhoneManager.init(this)
    HostBluetoothManager.init(this)
    com.example.lanfilebox.cloud.DeviceBanManager.init(applicationContext)
    com.example.lanfilebox.cloud.DeviceBanManager.setOnBanDetectedListener {
      Handler(Looper.getMainLooper()).post {
        stopServerAndSelf(userStopped = false)
      }
    }
    com.example.lanfilebox.hub.FloatingHubBubbleManager.sync(this)
  }

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    val fromBoot = intent?.getBooleanExtra(EXTRA_STARTED_FROM_BOOT, false) == true
    val fromHub = intent?.getBooleanExtra(FsiScheduler.EXTRA_STARTED_FROM_HUB, false) == true
    when (intent?.action) {
      ACTION_STOP -> {
        stopServerAndSelf(userStopped = true)
        return START_NOT_STICKY
      }
      ACTION_RESTART -> {
        startForegroundWithNotice(buildNotification("Restarting HTTP server…"))
        stopEngine()
        startEngine("Restarted", fallbackToAllOnBindFailure = false, fromBoot = false, fromHub = fromHub)
      }
      ACTION_UPDATE_LOCKS -> {
        if (engine?.isActive() == true) {
          applyPowerAndWifiLocks()
          syncShakeDetector()
          updateNotification(currentNotifText)
        }
      }
      ACTION_UPDATE_ANNOUNCER -> {
        if (engine?.isActive() == true) {
          if (prefs.isAnnounceServerAddressEnabled()) {
            addressAnnouncer.start { ServerRuntimeBus.state.value.primaryUrl }
          } else {
            addressAnnouncer.stop()
          }
        }
      }
      ACTION_TOGGLE_SHAKE -> {
        val nextEnabled = !prefs.isShakeToOpenHubEnabled()
        prefs.setShakeToOpenHubEnabled(nextEnabled)
        if (engine?.isActive() == true) {
          applyPowerAndWifiLocks()
          syncShakeDetector()
          updateNotification(currentNotifText)
        }
      }
      ACTION_SNOOZE_HUB_10M -> {
        if (FsiScheduler.isSnoozeEnabled(applicationContext)) {
          FsiScheduler.snoozeForMinutes(applicationContext, 10)
        } else {
          FsiScheduler.clearSnooze(applicationContext)
          FsiScheduler.dismissCurrent(applicationContext)
        }
        if (engine?.isActive() == true) {
          updateNotification(currentNotifText)
        }
      }
      ACTION_START, null -> {
        val trigger =
          when {
            fromBoot -> "Boot Auto-Start"
            intent?.action == null -> "System Restart"
            else -> "Auto-Start"
          }
        startForegroundWithNotice(buildNotification("Starting HTTP server…"))
        if (engine?.isActive() != true) {
          startEngine(
            trigger,
            fallbackToAllOnBindFailure = fromBoot || intent?.action == null,
            fromBoot = fromBoot,
            fromHub = fromHub,
          )
        } else {
          refreshNetworkAndNotification()
          FsiScheduler.onServerStarted(applicationContext, fromBoot = fromBoot, fromHub = fromHub)
        }
      }
    }
    return START_STICKY
  }

  override fun onTimeout(startId: Int, fgsType: Int) {
    Log.w(TAG, "Foreground service timeout reached for type $fgsType; stopping cleanly")
    stopServerAndSelf(userStopped = false)
  }

  override fun onDestroy() {
    unregisterScreenStateWatcher()
    unregisterShakeDetector()
    unregisterBatteryWatcher()
    unregisterNetworkWatcher()
    stopEngine()
    addressAnnouncer.release()
    HostAudioManager.release()
    HostUtilitiesManager.release()
    HostBluetoothManager.release()
    releaseLocks()
    ServerRuntimeBus.update {
      it.copy(
        status = ServerStatus.STOPPED,
        startedAtElapsedMs = 0L,
        wakeLockHeld = false,
        wifiLockHeld = false,
        screenWakeLockHeld = false,
        activeConnections = 0,
      )
    }
    com.example.lanfilebox.AudioFeedbackManager.onServerStatusChanged(applicationContext, running = false)
    super.onDestroy()
  }

  override fun onBind(intent: Intent?): IBinder? = null

  private fun stopEngine() {
    addressAnnouncer.stop()
    engine?.stop()
    engine = null
  }

  private fun startEngine(
    triggerLabel: String,
    fallbackToAllOnBindFailure: Boolean,
    fromBoot: Boolean = false,
    fromHub: Boolean = false,
  ) {
    stopEngine()
    if (com.example.lanfilebox.cloud.DeviceBanManager.isCurrentDeviceBanned(applicationContext)) {
      ServerRuntimeBus.update {
        it.copy(
          status = ServerStatus.ERROR,
          errorMessage = "This device has been suspended by an administrator.",
        )
      }
      stopSelf()
      return
    }
    val rootDir = prefs.getRootDirectory()
    StorageVolumeRegistry.init(applicationContext)
    StorageVolumeRegistry.refresh(applicationContext, rootDir)
    val useHttps = prefs.isHttpsEnabled()
    val port = if (useHttps) prefs.getHttpsPort() else prefs.getPort()
    val scheme = if (useHttps) "https" else "http"
    val configuredBindIp = prefs.getBindIp()
    val ips = NetworkUtils.getLocalIpv4Addresses(this)
    val initialPrimaryIp = resolveDisplayIp(configuredBindIp, ips)

    ServerRuntimeBus.update {
      it.copy(
        status = ServerStatus.STARTING,
        port = port,
        bindIp = configuredBindIp,
        configuredBindIp = configuredBindIp,
        wildcardFallbackActive = false,
        rejectedConnections = 0L,
        timedOutConnections = 0L,
        ipAddresses = ips,
        primaryIp = initialPrimaryIp,
        lastStartTrigger = triggerLabel,
        errorMessage = null,
        stoppedByUser = false,
        httpsActive = useHttps,
      )
    }

    val sslContext =
      if (useHttps) {
        try {
          TlsCertificateManager.prepareServerSslContext(
            context = applicationContext,
            mode = prefs.getTlsMode(),
            validityDays = prefs.getTlsValidityDays(),
            sanHosts = ips,
          ).sslContext
        } catch (tlsEx: Exception) {
          // Never log private key material or silently downgrade HTTPS to HTTP.
          handleStartFailure(
            bindIp = configuredBindIp,
            port = port,
            ips = ips,
            primaryIp = initialPrimaryIp,
            triggerLabel = triggerLabel,
            e = tlsEx,
            httpsActive = true,
            customMessage =
              "HTTPS could not start: ${tlsEx.message ?: "TLS certificate error"}. Fix TLS settings or turn HTTPS off.",
          )
          return
        }
      } else {
        null
      }

    fun createEngineForBindIp(targetBindIp: String): FileServerEngine {
      return FileServerEngine(
        rootDir = rootDir,
        port = port,
        onRootHtml = { reqPath ->
          val targetDir =
            resolveSafeTarget(rootDir, reqPath)?.takeIf { it.exists() && it.isDirectory }
              ?: rootDir
          val webPath = StorageOperations.toRelativeWebPath(rootDir, targetDir)
          val itemsJson = StorageOperations.listItemsJson(rootDir, targetDir, "")
          val stats = statsProvider.getStats(rootDir)
          WebUiTemplate.buildHtml(
            currentPath = webPath,
            batteryPercent = stats.batteryPercent,
            isCharging = stats.isCharging,
            usedText = DeviceStats.formatBytes(stats.usedBytes),
            totalText = DeviceStats.formatBytes(stats.totalBytes),
            freeText = DeviceStats.formatBytes(stats.freeBytes),
            usedPercent = stats.usedPercent,
            initialItemsJson = itemsJson,
            deviceModel = stats.deviceModel,
            pinLockEnabled = prefs.isPinLockActive(),
            geminiEnabled = prefs.isGeminiEnabled(),
            accentHex = prefs.getAccentColorHex(),
            proUnlocked = com.example.lanfilebox.cloud.ProEntitlementManager.currentCachedOrActiveStatus(applicationContext).isPro,
          )
        },
        onRootHtmlWithRole = { reqPath, userRole ->
          val targetDir =
            resolveSafeTarget(rootDir, reqPath)?.takeIf { it.exists() && it.isDirectory }
              ?: rootDir
          val webPath = StorageOperations.toRelativeWebPath(rootDir, targetDir)
          val itemsJson = StorageOperations.listItemsJson(rootDir, targetDir, "")
          val stats = statsProvider.getStats(rootDir)
          WebUiTemplate.buildHtml(
            currentPath = webPath,
            batteryPercent = stats.batteryPercent,
            isCharging = stats.isCharging,
            usedText = DeviceStats.formatBytes(stats.usedBytes),
            totalText = DeviceStats.formatBytes(stats.totalBytes),
            freeText = DeviceStats.formatBytes(stats.freeBytes),
            usedPercent = stats.usedPercent,
            initialItemsJson = itemsJson,
            deviceModel = stats.deviceModel,
            pinLockEnabled = prefs.isPinLockActive(),
            geminiEnabled = prefs.isGeminiEnabled(),
            userRole = userRole,
            accentHex = prefs.getAccentColorHex(),
            proUnlocked = com.example.lanfilebox.cloud.ProEntitlementManager.currentCachedOrActiveStatus(applicationContext).isPro,
          )
        },
        onListJson = { relPath, query ->
          val targetDir = resolveSafeTarget(rootDir, relPath)
          if (targetDir == null || !targetDir.exists() || !targetDir.isDirectory) {
            """{"path":"/","items":[]}"""
          } else {
            StorageOperations.listDirectoryPayloadJson(rootDir, targetDir, query)
          }
        },
        onStatsJson = {
          statsProvider.toStatsJson(
            rootDir = rootDir,
            runtime = ServerRuntimeBus.state.value,
            thumbStats = ThumbnailManager.getCacheStats(cacheDir),
            prefs = prefs,
          )
        },
        onDeletePost = { relPath ->
          val target = resolveSafeTarget(rootDir, relPath)
          val result = deleteInternalTargetWithPolicy(rootDir, target, relPath)
          com.example.lanfilebox.PrivacyAuditLog.record(
            context = applicationContext,
            actionType = "file_delete",
            actorRole = "lan",
            result = if (result.first in 200..299) "allowed" else "failed",
          )
          result
        },
        onUploadPost = { relPath, rawBodyStream, contentTypeHeader, contentLength ->
          val targetDir = resolveSafeTarget(rootDir, relPath)
          if (targetDir == null) {
            403 to """{"ok":false,"error":"Path outside allowed root directory"}"""
          } else {
            val xferId = "ul_${System.nanoTime()}"
            ServerRuntimeBus.startTransfer(xferId, "upload", "Upload", "LAN Client", contentLength.coerceAtLeast(0L))
            var lastUiMs = 0L
            try {
              StorageOperations.handleMultipartUpload(
                rootDir = rootDir,
                initialTargetDir = targetDir,
                resolveSafe = { path -> resolveSafeTarget(rootDir, path) },
                stagingDir = cacheDir,
                rawBodyStream = rawBodyStream,
                contentTypeHeader = contentTypeHeader,
                contentLength = contentLength,
                onProgress = { fileName, bytes, total ->
                  val now = SystemClock.elapsedRealtime()
                  if (now - lastUiMs >= 180L || (total > 0L && bytes >= total)) {
                    lastUiMs = now
                    ServerRuntimeBus.updateTransfer(xferId, bytes, total.takeIf { it > 0L }, fileName)
                  }
                },
              )
            } finally {
              ServerRuntimeBus.finishTransfer(xferId)
            }
          }
        },
        bindAddress = targetBindIp,
        onRequestCompleted = { _, _, _, _ -> },
        onActiveConnectionsChanged = { activeCount ->
          ServerRuntimeBus.setActiveConnections(activeCount)
        },
        onClientRequestCompleted = { clientIp, userAgent, method, path, statusCode, bytesSent ->
          ServerRuntimeBus.recordRequest(
            method = method,
            path = path,
            statusCode = statusCode,
            bytesSent = bytesSent,
            clientIp = clientIp,
            userAgent = userAgent,
          )
        },
        onThumbnailGet = { relPath ->
          val target = resolveSafeTarget(rootDir, relPath)
          if (target != null && target.exists() && target.isFile) {
            ThumbnailManager.getThumbnailBytes(target, cacheDir)
          } else {
            null
          }
        },
        onAudioApi = { method, path, queryParams, bodyParams ->
          handleAudioApi(rootDir, method, path, queryParams, bodyParams)
        },
        onHostApi = { method, path, queryParams, bodyParams ->
          handleHostApi(rootDir, method, path, queryParams, bodyParams)
        },
        onPhoneApi = { method, path, queryParams, bodyParams ->
          guardedRemoteApi(com.example.lanfilebox.PrivacyAuditLog.CAP_PHONE, method) {
            handlePhoneApi(method, path, queryParams, bodyParams)
          }
        },
        onBluetoothApi = { method, path, queryParams, bodyParams ->
          guardedRemoteApi(com.example.lanfilebox.PrivacyAuditLog.CAP_BLUETOOTH, method) {
            handleBluetoothApi(method, path, queryParams, bodyParams)
          }
        },
        onNotificationsApi = { method, path, queryParams, bodyParams ->
          guardedRemoteApi(com.example.lanfilebox.PrivacyAuditLog.CAP_NOTIFICATIONS, method) {
            handleNotificationsApi(method, path, queryParams, bodyParams)
          }
        },
        onSmsApi = { method, path, queryParams, bodyParams ->
          guardedRemoteApi(com.example.lanfilebox.PrivacyAuditLog.CAP_SMS, method) {
            handleSmsApi(method, path, queryParams, bodyParams)
          }
        },
        onDisplayApi = { method, path, queryParams, bodyParams ->
          guardedRemoteApi(com.example.lanfilebox.PrivacyAuditLog.CAP_DISPLAY, method) {
            handleDisplayApi(method, path, queryParams, bodyParams)
          }
        },
        onAppsApi = { method, path, queryParams, bodyParams ->
          guardedRemoteApi(com.example.lanfilebox.PrivacyAuditLog.CAP_APPS, method) {
            handleAppsApi(method, path, queryParams, bodyParams)
          }
        },
        onLocationApi = { method, path, queryParams, bodyParams ->
          guardedRemoteApi(com.example.lanfilebox.PrivacyAuditLog.CAP_LOCATION, method) {
            handleLocationApi(method, path, queryParams, bodyParams)
          }
        },
        onAdminApi = { method, path, queryParams, bodyParams ->
          handleAdminApi(method, path, queryParams, bodyParams)
        },
        onDiagnosticsJson = {
          buildDiagnosticsJson()
        },
        onAccessibilityApi = { method, path, queryParams, bodyParams ->
          guardedRemoteApi(com.example.lanfilebox.PrivacyAuditLog.CAP_ACCESSIBILITY, method) {
            handleAccessibilityApi(method, path, queryParams, bodyParams)
          }
        },
        onAiApi = { method, path, queryParams, bodyParams ->
          handleAiApi(rootDir, method, path, queryParams, bodyParams)
        },
        onDrivesJson = {
          StorageVolumeRegistry.toDrivesJson(applicationContext, rootDir)
        },
        onResolveDriveRoot = { driveId ->
          StorageVolumeRegistry.getVolume(driveId, applicationContext, rootDir)
            ?.takeIf { it.readable && it.accessSource != "saf" }
            ?.rootDir
        },
        onDriveStatsJson = { driveId ->
          val vol = StorageVolumeRegistry.getVolume(driveId, applicationContext, rootDir)
          val targetRoot = vol?.rootDir ?: rootDir
          statsProvider.toStatsJson(
            rootDir = targetRoot,
            runtime = ServerRuntimeBus.state.value,
            thumbStats = ThumbnailManager.getCacheStats(cacheDir),
            prefs = prefs,
          )
        },
        onDriveThumbnailGet = { driveId, relPath ->
          val vol = StorageVolumeRegistry.getVolume(driveId, applicationContext, rootDir)
          val target =
            vol?.takeIf { it.accessSource != "saf" }
              ?.let { StorageVolumeRegistry.resolveSafeTarget(it, relPath) }
          if (target != null && target.exists() && target.isFile) {
            ThumbnailManager.getThumbnailBytes(target, cacheDir)
          } else {
            null
          }
        },
        onDriveListJson = { driveId, relPath, query, dirsOnly ->
          val vol = StorageVolumeRegistry.getVolume(driveId, applicationContext, rootDir)
          val tree =
            if (vol != null && vol.hasSafGrant && vol.accessSource == "saf" && !vol.treeUri.isNullOrBlank()) {
              Uri.parse(vol.treeUri)
            } else {
              null
            }
          tree?.let {
            SafDriveManager.listDirectoryPayloadJson(
              context = applicationContext,
              treeUri = it,
              driveId = vol!!.id,
              relPathRaw = relPath,
              query = query,
              dirsOnly = dirsOnly,
            )
          }
        },
        onDriveFileStream = { driveId, relPath, rangeHeader, forceDownload, out ->
          val vol = StorageVolumeRegistry.getVolume(driveId, applicationContext, rootDir)
          val tree =
            if (vol != null && vol.hasSafGrant && vol.accessSource == "saf" && !vol.treeUri.isNullOrBlank()) {
              Uri.parse(vol.treeUri)
            } else {
              null
            }
          tree?.let {
            SafDriveManager.streamFileWithRange(
              context = applicationContext,
              treeUri = it,
              relPath = relPath,
              rangeHeader = rangeHeader,
              forceDownload = forceDownload,
              out = out,
            )
          }
        },
        onDriveFileMeta = { driveId, relPath ->
          val vol = StorageVolumeRegistry.getVolume(driveId, applicationContext, rootDir)
          val tree =
            if (vol != null && vol.hasSafGrant && vol.accessSource == "saf" && !vol.treeUri.isNullOrBlank()) {
              Uri.parse(vol.treeUri)
            } else {
              null
            }
          tree?.let { SafDriveManager.getFileMeta(applicationContext, it, relPath) }
        },
        onDriveZipStream = { driveId, dirRel, out ->
          val vol = StorageVolumeRegistry.getVolume(driveId, applicationContext, rootDir)
          val tree =
            if (vol != null && vol.hasSafGrant && vol.accessSource == "saf" && !vol.treeUri.isNullOrBlank()) {
              Uri.parse(vol.treeUri)
            } else {
              null
            }
          if (tree != null) {
            SafDriveManager.streamFolderAsZip(applicationContext, tree, dirRel, out)
          } else {
            false
          }
        },
        onDriveMkdirPost = { driveId, parentRel, name ->
          val vol = StorageVolumeRegistry.getVolume(driveId, applicationContext, rootDir)
          val tree =
            if (vol != null && vol.hasSafGrant && vol.accessSource == "saf" && !vol.treeUri.isNullOrBlank()) {
              Uri.parse(vol.treeUri)
            } else {
              null
            }
          if (tree == null) {
            null
          } else if (!vol!!.writable) {
            403 to """{"ok":false,"error":"Drive '${StorageOperations.escapeJson(vol.label)}' is read-only."}"""
          } else {
            SafDriveManager.createFolder(applicationContext, tree, parentRel, name)
          }
        },
        onDriveRenamePost = { driveId, targetRel, newName ->
          val vol = StorageVolumeRegistry.getVolume(driveId, applicationContext, rootDir)
          val tree =
            if (vol != null && vol.hasSafGrant && vol.accessSource == "saf" && !vol.treeUri.isNullOrBlank()) {
              Uri.parse(vol.treeUri)
            } else {
              null
            }
          if (tree == null) {
            null
          } else if (!vol!!.writable) {
            403 to """{"ok":false,"error":"Drive '${StorageOperations.escapeJson(vol.label)}' is read-only."}"""
          } else {
            SafDriveManager.renameTarget(applicationContext, tree, targetRel, newName)
          }
        },
        onDriveDeletePost = { driveId, targetRel ->
          val vol = StorageVolumeRegistry.getVolume(driveId, applicationContext, rootDir)
          val tree =
            if (vol != null && vol.hasSafGrant && vol.accessSource == "saf" && !vol.treeUri.isNullOrBlank()) {
              Uri.parse(vol.treeUri)
            } else {
              null
            }
          when {
            tree != null ->
              if (!vol!!.writable) {
                403 to """{"ok":false,"error":"Drive '${StorageOperations.escapeJson(vol.label)}' is read-only."}"""
              } else {
                SafDriveManager.deleteTarget(applicationContext, tree, targetRel)
              }
            vol != null && prefs.isRecycleBinEnabled() -> {
              when (
                val res =
                  com.example.lanfilebox.RecycleBinManager.moveToTrash(
                    volume = vol,
                    relPath = targetRel,
                    retentionDays = prefs.getRecycleBinRetentionDays(),
                    appDataDir = applicationInfo?.dataDir?.let { File(it) },
                  )
              ) {
                is com.example.lanfilebox.RecycleBinOpResult.Moved ->
                  200 to """{"ok":true,"trashed":true,"trashId":"${StorageOperations.escapeJson(res.item.id)}"}"""
                is com.example.lanfilebox.RecycleBinOpResult.Failure ->
                  res.httpCode to """{"ok":false,"trashed":false,"error":"${StorageOperations.escapeJson(res.reason)}"}"""
                else -> 500 to """{"ok":false,"error":"Unexpected trash error"}"""
              }
            }
            else -> null
          }
        },
        onDriveBatchZipStream = { driveId, paths, out ->
          val vol = StorageVolumeRegistry.getVolume(driveId, applicationContext, rootDir)
          val tree =
            if (vol != null && vol.hasSafGrant && vol.accessSource == "saf" && !vol.treeUri.isNullOrBlank()) {
              Uri.parse(vol.treeUri)
            } else {
              null
            }
          if (tree != null) {
            SafDriveManager.streamBatchZip(applicationContext, tree, paths, out)
          } else {
            false
          }
        },
        onDriveBatchDeletePost = { driveId, paths ->
          val vol = StorageVolumeRegistry.getVolume(driveId, applicationContext, rootDir)
          val tree =
            if (vol != null && vol.hasSafGrant && vol.accessSource == "saf" && !vol.treeUri.isNullOrBlank()) {
              Uri.parse(vol.treeUri)
            } else {
              null
            }
          when {
            tree != null ->
              if (!vol!!.writable) {
                403 to """{"ok":false,"error":"Drive '${StorageOperations.escapeJson(vol.label)}' is read-only.","deleted":0,"failed":${paths.size}}"""
              } else {
                SafDriveManager.batchDelete(applicationContext, tree, paths)
              }
            vol != null && prefs.isRecycleBinEnabled() -> {
              val batch =
                com.example.lanfilebox.RecycleBinManager.batchMoveToTrash(
                  volume = vol,
                  paths = paths,
                  retentionDays = prefs.getRecycleBinRetentionDays(),
                  appDataDir = applicationInfo?.dataDir?.let { File(it) },
                )
              batch.httpCode to
                """{"ok":${batch.ok},"trashed":true,"deleted":${batch.succeededCount},"failed":${batch.failedCount},"error":"${StorageOperations.escapeJson(batch.lastError)}"}"""
            }
            else -> null
          }
        },
        onDriveUploadPost = { driveId, relPath, rawBodyStream, contentTypeHeader, contentLength ->
          val vol = StorageVolumeRegistry.getVolume(driveId, applicationContext, rootDir)
          if (vol == null) {
            404 to """{"ok":false,"error":"Storage drive is not mounted."}"""
          } else if (!vol.writable) {
            403 to """{"ok":false,"error":"Drive '${StorageOperations.escapeJson(vol.label)}' is read-only."}"""
          } else if (vol.hasSafGrant && vol.accessSource == "saf" && !vol.treeUri.isNullOrBlank()) {
            SafDriveManager.handleMultipartUpload(
              context = applicationContext,
              treeUri = Uri.parse(vol.treeUri),
              initialTargetRel = relPath,
              stagingDir = cacheDir,
              rawBodyStream = rawBodyStream,
              contentTypeHeader = contentTypeHeader,
              contentLength = contentLength,
            )
          } else {
            val targetDir = StorageVolumeRegistry.resolveSafeTarget(vol, relPath)
            if (targetDir == null) {
              403 to """{"ok":false,"error":"Path outside allowed storage root"}"""
            } else {
              val xferId = "ul_${System.nanoTime()}"
              ServerRuntimeBus.startTransfer(xferId, "upload", "Upload", "LAN Client", contentLength.coerceAtLeast(0L))
              var lastUiMs = 0L
              try {
                StorageOperations.handleMultipartUpload(
                  rootDir = vol.rootDir,
                  initialTargetDir = targetDir,
                  resolveSafe = { path -> StorageVolumeRegistry.resolveSafeTarget(vol, path) },
                  stagingDir = cacheDir,
                  rawBodyStream = rawBodyStream,
                  contentTypeHeader = contentTypeHeader,
                  contentLength = contentLength,
                  onProgress = { fileName, bytes, total ->
                    val now = SystemClock.elapsedRealtime()
                    if (now - lastUiMs >= 180L || (total > 0L && bytes >= total)) {
                      lastUiMs = now
                      ServerRuntimeBus.updateTransfer(xferId, bytes, total.takeIf { it > 0L }, fileName)
                    }
                  },
                )
              } finally {
                ServerRuntimeBus.finishTransfer(xferId)
              }
            }
          }
        },
        onMovePost = { srcDrive, dstDrive, destDirRel, paths ->
          val srcVol = StorageVolumeRegistry.getVolume(srcDrive, applicationContext, rootDir)
          val dstVol = StorageVolumeRegistry.getVolume(dstDrive, applicationContext, rootDir)
          when {
            srcVol == null ->
              404 to """{"ok":false,"error":"Source drive '${StorageOperations.escapeJson(srcDrive)}' is not mounted.","moved":0,"failed":${paths.size},"items":[]}"""
            !srcVol.readable ->
              403 to """{"ok":false,"error":"${StorageOperations.escapeJson(srcVol.accessHint.ifBlank { "Grant Drive Access to read '${srcVol.label}'." })}","moved":0,"failed":${paths.size},"items":[]}"""
            dstVol == null ->
              404 to """{"ok":false,"error":"Destination drive '${StorageOperations.escapeJson(dstDrive)}' is not mounted.","moved":0,"failed":${paths.size},"items":[]}"""
            !dstVol.readable ->
              403 to """{"ok":false,"error":"${StorageOperations.escapeJson(dstVol.accessHint.ifBlank { "Grant Drive Access to write '${dstVol.label}'." })}","moved":0,"failed":${paths.size},"items":[]}"""
            !srcVol.writable ->
              403 to """{"ok":false,"error":"Source drive '${StorageOperations.escapeJson(srcVol.label)}' is read-only.","moved":0,"failed":${paths.size},"items":[]}"""
            !dstVol.writable ->
              403 to """{"ok":false,"error":"Destination drive '${StorageOperations.escapeJson(dstVol.label)}' is read-only.","moved":0,"failed":${paths.size},"items":[]}"""
            srcVol.accessSource == "saf" || dstVol.accessSource == "saf" ->
              SafDriveManager.transferTargets(
                context = applicationContext,
                srcVol = srcVol,
                dstVol = dstVol,
                destDirRel = destDirRel,
                paths = paths,
                isCopy = false,
              )
            else ->
              StorageOperations.moveTargets(
                sourceRootDir = srcVol.rootDir,
                destRootDir = dstVol.rootDir,
                resolveSourceSafe = { rel -> StorageVolumeRegistry.resolveSafeTarget(srcVol, rel) },
                destDir = StorageVolumeRegistry.resolveSafeTarget(dstVol, destDirRel),
                paths = paths,
                sourceDriveId = srcVol.id,
                destDriveId = dstVol.id,
              )
          }
        },
        onCopyPost = { srcDrive, dstDrive, destDirRel, paths ->
          val srcVol = StorageVolumeRegistry.getVolume(srcDrive, applicationContext, rootDir)
          val dstVol = StorageVolumeRegistry.getVolume(dstDrive, applicationContext, rootDir)
          when {
            srcVol == null ->
              404 to """{"ok":false,"error":"Source drive '${StorageOperations.escapeJson(srcDrive)}' is not mounted.","copied":0,"failed":${paths.size},"items":[]}"""
            !srcVol.readable ->
              403 to """{"ok":false,"error":"${StorageOperations.escapeJson(srcVol.accessHint.ifBlank { "Grant Drive Access to read '${srcVol.label}'." })}","copied":0,"failed":${paths.size},"items":[]}"""
            dstVol == null ->
              404 to """{"ok":false,"error":"Destination drive '${StorageOperations.escapeJson(dstDrive)}' is not mounted.","copied":0,"failed":${paths.size},"items":[]}"""
            !dstVol.readable ->
              403 to """{"ok":false,"error":"${StorageOperations.escapeJson(dstVol.accessHint.ifBlank { "Grant Drive Access to write '${dstVol.label}'." })}","copied":0,"failed":${paths.size},"items":[]}"""
            !dstVol.writable ->
              403 to """{"ok":false,"error":"Destination drive '${StorageOperations.escapeJson(dstVol.label)}' is read-only.","copied":0,"failed":${paths.size},"items":[]}"""
            srcVol.accessSource == "saf" || dstVol.accessSource == "saf" ->
              SafDriveManager.transferTargets(
                context = applicationContext,
                srcVol = srcVol,
                dstVol = dstVol,
                destDirRel = destDirRel,
                paths = paths,
                isCopy = true,
              )
            else ->
              StorageOperations.copyTargets(
                sourceRootDir = srcVol.rootDir,
                destRootDir = dstVol.rootDir,
                resolveSourceSafe = { rel -> StorageVolumeRegistry.resolveSafeTarget(srcVol, rel) },
                destDir = StorageVolumeRegistry.resolveSafeTarget(dstVol, destDirRel),
                paths = paths,
                sourceDriveId = srcVol.id,
                destDriveId = dstVol.id,
              )
          }
        },
        onInfoApi = { method, path, _, bodyParams ->
          handleInfoApi(method, path, bodyParams)
        },
        onWhatsAppApi = { method, path, queryParams, rawBodyJson ->
          WhatsAppProxyHandler.handleApi(applicationContext, method, path, queryParams, rawBodyJson)
        },
        onWhatsAppMediaStream = { relPath, out ->
          WhatsAppProxyHandler.streamMedia(applicationContext, relPath, out)
        },
        pinAuthenticator = pinAuthenticator,
        sslContext = sslContext,
        onDriveSearchJson = { driveId, relPath, query ->
          val vol = StorageVolumeRegistry.getVolume(driveId, applicationContext, rootDir)
          val tree =
            if (vol != null && vol.hasSafGrant && vol.accessSource == "saf" && !vol.treeUri.isNullOrBlank()) {
              Uri.parse(vol.treeUri)
            } else {
              null
            }
          tree?.let {
            SafDriveManager.searchDirectoryPayloadJson(
              context = applicationContext,
              treeUri = it,
              driveId = vol!!.id,
              relPathRaw = relPath,
              query = query,
            )
          }
        },
        onGalleryJson = { driveId, kind ->
          val vol = StorageVolumeRegistry.getVolume(driveId, applicationContext, rootDir)
          val tree =
            if (vol != null && vol.hasSafGrant && vol.accessSource == "saf" && !vol.treeUri.isNullOrBlank()) {
              Uri.parse(vol.treeUri)
            } else {
              null
            }
          tree?.let {
            SafDriveManager.galleryEntriesPayloadJson(
              context = applicationContext,
              treeUri = it,
              driveId = vol!!.id,
              kindFilter = kind,
            )
          }
        },
        onShareApi = { method, path, queryParams, bodyParams ->
          handleShareApi(rootDir, method, path, queryParams, bodyParams)
        },
        onShareRequest = { method, path, queryParams, headers, out ->
          handleShareRequest(rootDir, method, path, queryParams, headers, out)
        },
        onTransferStart = { id, direction, fileName, clientIp, totalBytes ->
          ServerRuntimeBus.startTransfer(id, direction, fileName, clientIp, totalBytes)
          maybePostTransferNotification(force = true)
        },
        onTransferProgress = { id, bytesTransferred, totalBytes, fileName ->
          ServerRuntimeBus.updateTransfer(id, bytesTransferred, totalBytes, fileName)
          maybePostTransferNotification(force = false)
        },
        onTransferFinish = { id ->
          ServerRuntimeBus.finishTransfer(id)
          maybePostTransferNotification(force = true)
        },
        onCheckIpBlocked = { clientIp ->
          com.example.lanfilebox.IpBlocklistManager.isBlocked(applicationContext, clientIp)
        },
        onConnectionEvent = { rejected, timedOut ->
          ServerRuntimeBus.update {
            it.copy(
              rejectedConnections = rejected,
              timedOutConnections = timedOut,
            )
          }
        },
        onInternalBatchDeletePost = { paths ->
          val result = batchDeleteInternalWithPolicy(rootDir, paths)
          com.example.lanfilebox.PrivacyAuditLog.record(
            context = applicationContext,
            actionType = "file_batch_delete",
            actorRole = "lan",
            result = if (result.first in 200..299) "allowed" else "failed",
          )
          result
        },
        onTrashApi = { method, path, queryParams, bodyParams ->
          handleTrashApi(rootDir, method, path, queryParams, bodyParams)
        },
        onTransfersApi = { method, path, queryParams, bodyParams, bodyStream, contentLength, clientIp ->
          handleTransfersApi(
            rootDir = rootDir,
            method = method,
            path = path,
            queryParams = queryParams,
            bodyParams = bodyParams,
            bodyStream = bodyStream,
            contentLength = contentLength,
            clientIp = clientIp,
          )
        },
        onResolveClientDevice = { cookieDevId, clientIp, userAgent ->
          val resolved =
            com.example.lanfilebox.TrustedDeviceManager.resolveIncomingDevice(
              context = applicationContext,
              cookieDeviceId = cookieDevId,
              clientIp = clientIp,
              userAgent = userAgent,
            )
          resolved?.let { it.deviceId to it.newlyIssuedCookie }
        },
        onIsDeviceBlocked = { deviceId, clientIp ->
          com.example.lanfilebox.TrustedDeviceManager.isDeviceOrIpBlocked(
            context = applicationContext,
            deviceId = deviceId,
            clientIp = clientIp,
          )
        },
        onDeviceSessionEpochLookup = { deviceId ->
          com.example.lanfilebox.TrustedDeviceManager.getSessionValidationEpoch(
            context = applicationContext,
            deviceId = deviceId,
          )
        },
        onDeviceRoleOverrideLookup = { deviceId ->
          com.example.lanfilebox.TrustedDeviceManager.getRoleOverride(
            context = applicationContext,
            deviceId = deviceId,
          )
        },
        onDeviceRequestCompleted = { deviceId, clientIp, userAgent, method, path, _, bytesSent ->
          val isPolling =
            method == "GET" &&
              (path == "/api/audio/status" ||
                path == "/api/host/status" ||
                path == "/api/phone/status" ||
                path == "/api/bt/status" ||
                path == "/api/notifications" ||
                path == "/api/admin/status" ||
                path == "/api/display/status" ||
                path == "/api/telemetry" ||
                path == "/api/diagnostics" ||
                path == "/api/drives" ||
                path == "/api/accessibility/status" ||
                path == "/api/games/chess" ||
                path == "/api/stats")
          com.example.lanfilebox.TrustedDeviceManager.recordRequest(
            context = applicationContext,
            deviceId = deviceId,
            clientIp = clientIp,
            userAgent = userAgent,
            path = path,
            bytesSent = bytesSent,
            isPolling = isPolling,
          )
        },
        onDeviceTransferCompleted = { deviceId, clientIp, direction, fileName, bytesTransferred ->
          com.example.lanfilebox.TrustedDeviceManager.recordTransfer(
            context = applicationContext,
            deviceId = deviceId,
            clientIp = clientIp,
            direction = direction,
            fileName = fileName,
            bytesTransferred = bytesTransferred,
          )
          if (direction.equals("upload", ignoreCase = true)) {
            com.example.lanfilebox.AudioFeedbackManager.onFileUploadComplete(applicationContext)
          } else if (direction.equals("download", ignoreCase = true)) {
            com.example.lanfilebox.AudioFeedbackManager.onFileDownloadComplete(applicationContext)
          }
        },
        isProHost = {
          com.example.lanfilebox.cloud.ProEntitlementManager.currentCachedOrActiveStatus(applicationContext).isPro
        },
        isDeviceBanned = {
          com.example.lanfilebox.cloud.DeviceBanManager.isCurrentDeviceBanned(applicationContext)
        },
      )
    }

    runCatching {
      com.example.lanfilebox.ResumableTransferManager.getInstance(applicationContext).cleanupAbandonedPartials()
    }

    var effectiveBindIp = configuredBindIp
    var usedWildcardFallback = false
    val allowWildcardFallback = prefs.isAllowWildcardBindFallbackEnabled()
    var candidateEngine = createEngineForBindIp(effectiveBindIp)
    try {
      candidateEngine.start()
    } catch (firstEx: Exception) {
      candidateEngine.stop()
      if (
        shouldFallbackToWildcardBind(
          configuredBindIp = configuredBindIp,
          fallbackContextRequested = fallbackToAllOnBindFailure,
          userAllowedWildcardFallback = allowWildcardFallback,
        )
      ) {
        Log.w(TAG, "Bind to $configuredBindIp:$port failed; user-approved fallback to 0.0.0.0 active", firstEx)
        effectiveBindIp = ServerPreferences.BIND_ALL_INTERFACES
        usedWildcardFallback = true
        candidateEngine = createEngineForBindIp(effectiveBindIp)
        try {
          candidateEngine.start()
        } catch (secondEx: Exception) {
          candidateEngine.stop()
          handleStartFailure(effectiveBindIp, port, ips, initialPrimaryIp, triggerLabel, secondEx, httpsActive = useHttps)
          return
        }
      } else {
        val policyHint =
          if (
            fallbackToAllOnBindFailure &&
              !allowWildcardFallback &&
              configuredBindIp != ServerPreferences.BIND_ALL_INTERFACES
          ) {
            "Cannot bind selected interface $configuredBindIp:$port. Wildcard fallback (0.0.0.0) is disabled to prevent broadening exposure."
          } else {
            null
          }
        handleStartFailure(
          configuredBindIp,
          port,
          ips,
          initialPrimaryIp,
          triggerLabel,
          firstEx,
          httpsActive = useHttps,
          customMessage = policyHint,
        )
        return
      }
    }

    engine = candidateEngine
    val activePrimaryIp = resolveDisplayIp(effectiveBindIp, ips)
    applyPowerAndWifiLocks()
    registerNetworkWatcher()
    registerBatteryWatcher()
    syncShakeDetector()
    val url = "$scheme://$activePrimaryIp:$port"
    updateNotification("Serving at $url")
    ServerRuntimeBus.update {
      it.copy(
        status = ServerStatus.RUNNING,
        port = port,
        bindIp = effectiveBindIp,
        configuredBindIp = configuredBindIp,
        wildcardFallbackActive = usedWildcardFallback,
        ipAddresses = ips,
        primaryIp = activePrimaryIp,
        startedAtElapsedMs = SystemClock.elapsedRealtime(),
        lastStartTrigger = triggerLabel,
        errorMessage = null,
        stoppedByUser = false,
        httpsActive = useHttps,
      )
    }
    if (prefs.isAnnounceServerAddressEnabled()) {
      addressAnnouncer.start { ServerRuntimeBus.state.value.primaryUrl }
    } else {
      addressAnnouncer.stop()
    }
    runCatching { TelemetryAndReportManager.recordServerStart(applicationContext) }
    com.example.lanfilebox.AudioFeedbackManager.onServerStatusChanged(applicationContext, running = true)
    FsiScheduler.onServerStarted(applicationContext, fromBoot = fromBoot, fromHub = fromHub)
  }

  private fun handleStartFailure(
    bindIp: String,
    port: Int,
    ips: List<String>,
    primaryIp: String,
    triggerLabel: String,
    e: Exception,
    httpsActive: Boolean = false,
    customMessage: String? = null,
  ) {
    engine = null
    addressAnnouncer.stop()
    unregisterNetworkWatcher()
    Log.e(TAG, "Failed to start ${if (httpsActive) "HTTPS" else "HTTP"} on $bindIp:$port", e)
    releaseLocks()
    val message =
      customMessage ?: "Cannot bind $bindIp:$port (${e.message ?: "address or port unavailable"})"
    ServerRuntimeBus.update {
      it.copy(
        status = ServerStatus.ERROR,
        port = port,
        bindIp = bindIp,
        ipAddresses = ips,
        primaryIp = primaryIp,
        startedAtElapsedMs = 0L,
        lastStartTrigger = triggerLabel,
        errorMessage = message,
        wakeLockHeld = false,
        wifiLockHeld = false,
        screenWakeLockHeld = false,
        httpsActive = httpsActive,
      )
    }
    stopForeground(STOP_FOREGROUND_REMOVE)
    stopSelf()
  }

  private fun handleAudioApi(
    rootDir: File,
    method: String,
    path: String,
    queryParams: Map<String, String>,
    bodyParams: Map<String, String>,
  ): Pair<Int, String> {
    fun param(key: String): String = bodyParams[key] ?: queryParams[key] ?: ""
    val ctx = applicationContext
    return when {
      method == "GET" && path == "/api/audio/status" -> {
        200 to HostAudioManager.getStatusJson(ctx)
      }
      method == "POST" && path == "/api/audio/play" -> {
        val rawFilePath = param("path").trim()
        val rawDirPath = param("dir").trim()
        val targetFile =
          if (rawFilePath.isNotEmpty()) {
            val resolved = resolveSafeTarget(rootDir, rawFilePath)
            if (resolved == null) {
              return 403 to """{"ok":false,"error":"Audio path outside allowed root directory"}"""
            }
            resolved
          } else {
            null
          }
        val browseDir =
          if (rawDirPath.isNotEmpty()) resolveSafeTarget(rootDir, rawDirPath) else rootDir
        HostAudioManager.playTargetOrAuto(ctx, rootDir, targetFile, browseDir)
      }
      method == "POST" && path == "/api/audio/pause" -> {
        HostAudioManager.pause(ctx)
      }
      method == "POST" && path == "/api/audio/resume" -> {
        HostAudioManager.resume(ctx)
      }
      method == "POST" && path == "/api/audio/toggle" -> {
        val rawDirPath = param("dir").trim()
        val browseDir =
          if (rawDirPath.isNotEmpty()) resolveSafeTarget(rootDir, rawDirPath) else rootDir
        HostAudioManager.toggle(ctx, rootDir, browseDir)
      }
      method == "POST" && path == "/api/audio/next" -> {
        HostAudioManager.next(ctx)
      }
      method == "POST" && path == "/api/audio/prev" -> {
        HostAudioManager.previous(ctx)
      }
      method == "POST" && path == "/api/audio/forward" -> {
        val step = param("ms").toIntOrNull()?.coerceIn(1_000, 120_000) ?: 15_000
        HostAudioManager.seekBy(ctx, step)
      }
      method == "POST" && path == "/api/audio/back" -> {
        val step = param("ms").toIntOrNull()?.coerceIn(1_000, 120_000) ?: 15_000
        HostAudioManager.seekBy(ctx, -step)
      }
      method == "POST" && path == "/api/audio/seek" -> {
        val ms = param("ms").toIntOrNull() ?: 0
        HostAudioManager.seekTo(ctx, ms)
      }
      method == "POST" && path == "/api/audio/volume" -> {
        val delta = param("delta").toIntOrNull()
        val percent = param("percent").toIntOrNull()
        HostAudioManager.adjustVolume(ctx, delta, percent)
      }
      method == "POST" && path == "/api/audio/stop" -> {
        HostAudioManager.stop(ctx, clearQueue = false)
      }
      method == "GET" && path == "/api/audio/queue" -> {
        200 to HostAudioManager.getQueueJson(ctx)
      }
      method == "POST" && path == "/api/audio/shuffle" -> {
        HostAudioManager.toggleShuffle(ctx)
      }
      method == "POST" && path == "/api/audio/repeat" -> {
        HostAudioManager.cycleRepeat(ctx)
      }
      method == "POST" && path == "/api/audio/select" -> {
        val index = param("index").toIntOrNull() ?: -1
        HostAudioManager.selectTrack(ctx, index)
      }
      method == "POST" && path == "/api/audio/sleep-timer" -> {
        val minutes = param("minutes").toIntOrNull() ?: -1
        HostAudioManager.setSleepTimer(ctx, minutes)
      }
      else -> {
        404 to """{"ok":false,"error":"Unknown audio endpoint"}"""
      }
    }
  }

  private fun handleHostApi(
    rootDir: File,
    method: String,
    path: String,
    queryParams: Map<String, String>,
    bodyParams: Map<String, String>,
  ): Pair<Int, String> {
    fun param(key: String): String = bodyParams[key] ?: queryParams[key] ?: ""
    val ctx = applicationContext
    return when {
      method == "GET" && path == "/api/host/status" -> {
        200 to HostUtilitiesManager.getStatusJson(ctx)
      }
      method == "POST" && path == "/api/host/torch" -> {
        val desired =
          when (param("on").lowercase()) {
            "1", "true" -> true
            "0", "false" -> false
            else -> null
          }
        HostUtilitiesManager.toggleTorch(ctx, desired)
      }
      method == "POST" && path == "/api/host/ring" -> {
        val desired =
          when (param("on").lowercase()) {
            "1", "true" -> true
            "0", "false" -> false
            else -> null
          }
        HostUtilitiesManager.toggleRing(ctx, desired)
      }
      method == "POST" && path == "/api/host/vibrate" -> {
        HostUtilitiesManager.vibrate(ctx)
      }
      method == "GET" && path == "/api/host/clipboard" -> {
        HostUtilitiesManager.getClipboardJson(ctx)
      }
      method == "POST" && path == "/api/host/clipboard" -> {
        HostUtilitiesManager.setClipboard(ctx, param("text"))
      }
      method == "POST" && path == "/api/host/tts" -> {
        val stopOnly = param("stop") == "1"
        HostUtilitiesManager.speakText(ctx, param("text"), stopOnly)
      }
      method == "POST" && path == "/api/host/snapshot" -> {
        val rawDir = param("dir").trim()
        val targetDir =
          if (rawDir.isNotEmpty()) resolveSafeTarget(rootDir, rawDir) else null
        val lens = param("lens").ifBlank { "back" }
        val useFlash = param("flash") == "1"
        HostUtilitiesManager.takeSnapshot(ctx, rootDir, targetDir, lens, useFlash)
      }
      method == "POST" && path == "/api/host/volumes" -> {
        val ringer = param("ringer").trim()
        val stream = param("stream").trim()
        if (ringer.isNotEmpty() && stream.isEmpty()) {
          HostUtilitiesManager.setRingerMode(ctx, ringer)
        } else {
          HostUtilitiesManager.adjustStreamVolume(
            ctx,
            stream.ifBlank { "media" },
            param("delta").toIntOrNull(),
            param("percent").toIntOrNull(),
          )
        }
      }
      method == "POST" && path == "/api/host/ringer" -> {
        HostUtilitiesManager.setRingerMode(ctx, param("mode"))
      }
      method == "POST" && path == "/api/host/volume-profile" -> {
        HostUtilitiesManager.applyVolumeProfile(ctx, param("profile"))
      }
      method == "POST" && path == "/api/host/alert" -> {
        HostUtilitiesManager.sendHostAlert(
          ctx,
          param("title"),
          param("message"),
          param("clear") == "1",
        )
      }
      method == "POST" && path == "/api/host/screen" -> {
        val desired =
          when (param("on").lowercase()) {
            "1", "true" -> true
            "0", "false" -> false
            else -> !prefs.isKeepScreenAwakeEnabled()
          }
        HostUtilitiesManager.setKeepScreenAwake(ctx, desired)
      }
      else -> {
        404 to """{"ok":false,"error":"Unknown host utility endpoint"}"""
      }
    }
  }

  private fun handlePhoneApi(
    method: String,
    path: String,
    queryParams: Map<String, String>,
    bodyParams: Map<String, String>,
  ): Pair<Int, String> {
    fun param(key: String): String = bodyParams[key] ?: queryParams[key] ?: ""
    val ctx = applicationContext
    return when {
      method == "GET" && path == "/api/phone/status" -> {
        200 to HostPhoneManager.getStatusJson(ctx)
      }
      method == "POST" && path == "/api/phone/dial" -> {
        HostPhoneManager.placeCall(ctx, param("number"), param("simId"))
      }
      method == "POST" && path == "/api/phone/sim" -> {
        HostPhoneManager.selectSim(ctx, param("simId"))
      }
      method == "POST" && path == "/api/phone/contacts/add" -> {
        HostPhoneManager.addContact(ctx, param("name"), param("number"))
      }
      method == "POST" && path == "/api/phone/contacts/delete" -> {
        HostPhoneManager.deleteContact(ctx, param("id"))
      }
      method == "POST" && path == "/api/phone/history/clear" -> {
        HostPhoneManager.clearCallHistory(ctx)
      }
      method == "GET" && path == "/api/phone/call-logs" -> {
        200 to HostPhoneManager.getTodayCallLogsJson(ctx, param("type"))
      }
      method == "GET" && path == "/api/phone/host-contacts" -> {
        val offset = param("offset").toIntOrNull() ?: 0
        val limit = param("limit").toIntOrNull() ?: 100
        200 to HostPhoneManager.searchHostContactsJson(ctx, param("q"), offset, limit)
      }
      else -> {
        404 to """{"ok":false,"error":"Unknown phone endpoint"}"""
      }
    }
  }

  private fun handleNotificationsApi(
    method: String,
    path: String,
    queryParams: Map<String, String>,
    bodyParams: Map<String, String>,
  ): Pair<Int, String> {
    fun param(key: String): String = bodyParams[key] ?: queryParams[key] ?: ""
    val ctx = applicationContext
    return when {
      method == "GET" && path == "/api/notifications" -> {
        val clearableOnly = param("clearable") == "1" || param("clearable").equals("true", ignoreCase = true)
        200 to HostNotificationManager.getStatusJson(ctx, param("q"), param("pkg"), clearableOnly)
      }
      method == "POST" && path == "/api/notifications/dismiss" -> {
        HostNotificationManager.dismissByKey(ctx, param("key"))
      }
      method == "POST" && path == "/api/notifications/clear" -> {
        HostNotificationManager.clearDismissible(ctx)
      }
      method == "POST" && (path == "/api/notifications/action" || path == "/api/notifications/reply") -> {
        val idx = param("index").toIntOrNull() ?: if (path == "/api/notifications/reply") {
          HostNotificationManager.state.value.items
            .firstOrNull { it.key == param("key").trim() }
            ?.actions?.firstOrNull { it.supportsReply }?.index ?: 0
        } else {
          -1
        }
        val reply = bodyParams["reply"] ?: queryParams["reply"] ?: bodyParams["text"] ?: queryParams["text"]
        HostNotificationManager.triggerAction(ctx, param("key"), idx, reply)
      }
      else -> {
        404 to """{"ok":false,"error":"Unknown notifications endpoint"}"""
      }
    }
  }

  private fun handleSmsApi(
    method: String,
    path: String,
    queryParams: Map<String, String>,
    bodyParams: Map<String, String>,
  ): Pair<Int, String> {
    fun param(key: String): String = bodyParams[key] ?: queryParams[key] ?: ""
    val ctx = applicationContext
    return when {
      method == "GET" && path == "/api/sms/inbox" -> {
        val offset = param("offset").toIntOrNull() ?: 0
        val limit = param("limit").toIntOrNull() ?: 50
        HostSmsManager.getSmsInboxJson(ctx, param("q"), offset, limit)
      }
      method == "POST" && path == "/api/sms/send" -> {
        val simId = HostSmsManager.resolveSubscriptionId(ctx, param("simId"))
        HostSmsManager.sendSms(ctx, param("number"), param("body"), simId)
      }
      else -> {
        404 to """{"ok":false,"error":"Unknown SMS endpoint"}"""
      }
    }
  }

  private fun handleDisplayApi(
    method: String,
    path: String,
    queryParams: Map<String, String>,
    bodyParams: Map<String, String>,
  ): Pair<Int, String> {
    fun param(key: String): String = bodyParams[key] ?: queryParams[key] ?: ""
    val ctx = applicationContext
    return when {
      method == "GET" && path == "/api/display/status" -> {
        200 to HostDisplayManager.getStatusJson(ctx)
      }
      method == "POST" && path == "/api/display/brightness" -> {
        val percent = param("percent").toIntOrNull()
        val auto =
          when (param("auto").lowercase()) {
            "1", "true" -> true
            "0", "false" -> false
            else -> null
          }
        HostDisplayManager.setBrightness(ctx, percent, auto)
      }
      method == "POST" && path == "/api/display/rotate" -> {
        val enabled =
          when (param("enabled").lowercase()) {
            "1", "true" -> true
            "0", "false" -> false
            else -> !HostDisplayManager.getStatus(ctx).autoRotate
          }
        HostDisplayManager.setAutoRotate(ctx, enabled)
      }
      method == "POST" && path == "/api/display/timeout" -> {
        val timeoutMs = param("timeoutMs").toIntOrNull() ?: -1
        HostDisplayManager.setScreenTimeout(ctx, timeoutMs)
      }
      else -> {
        404 to """{"ok":false,"error":"Unknown display endpoint"}"""
      }
    }
  }

  private fun handleAppsApi(
    method: String,
    path: String,
    queryParams: Map<String, String>,
    bodyParams: Map<String, String>,
  ): Pair<Int, String> {
    fun param(key: String): String = bodyParams[key] ?: queryParams[key] ?: ""
    val ctx = applicationContext
    return when {
      method == "GET" && (path == "/api/apps" || path == "/api/apps/list") -> {
        val includeSystem = param("system") != "0" && !param("system").equals("false", ignoreCase = true)
        200 to HostAppsManager.getInstalledAppsJson(ctx, param("q"), includeSystem)
      }
      method == "POST" && path == "/api/apps/launch" -> {
        val pkg = param("packageName").ifBlank { param("package") }
        HostAppsManager.launchApp(ctx, pkg)
      }
      else -> {
        404 to """{"ok":false,"error":"Unknown apps endpoint"}"""
      }
    }
  }

  private fun handleLocationApi(
    method: String,
    path: String,
    queryParams: Map<String, String>,
    bodyParams: Map<String, String>,
  ): Pair<Int, String> {
    val refresh = (bodyParams["refresh"] ?: queryParams["refresh"]) == "1"
    return HostLocationManager.getLocationJson(applicationContext, refresh)
  }

  private fun handleAdminApi(
    method: String,
    path: String,
    queryParams: Map<String, String>,
    bodyParams: Map<String, String>,
  ): Pair<Int, String> {
    fun param(key: String): String = bodyParams[key] ?: queryParams[key] ?: ""
    return when {
      method == "GET" && path == "/api/admin/status" -> {
        200 to buildAdminStatusJson()
      }
      method == "POST" && path == "/api/admin/locks" -> {
        val wakeParam = param("wake").lowercase()
        val wifiParam = param("wifi").lowercase()
        val screenParam = param("screen").lowercase()
        if (wakeParam == "1" || wakeParam == "true") prefs.setKeepCpuAwakeEnabled(true)
        if (wakeParam == "0" || wakeParam == "false") prefs.setKeepCpuAwakeEnabled(false)
        if (wifiParam == "1" || wifiParam == "true") prefs.setKeepWifiHighPerfEnabled(true)
        if (wifiParam == "0" || wifiParam == "false") prefs.setKeepWifiHighPerfEnabled(false)
        if (screenParam == "1" || screenParam == "true") prefs.setKeepScreenAwakeEnabled(true)
        if (screenParam == "0" || screenParam == "false") prefs.setKeepScreenAwakeEnabled(false)
        mainHandler.post { applyPowerAndWifiLocks() }
        200 to buildAdminStatusJson(message = "Server locks updated.")
      }
      method == "POST" && path == "/api/admin/battery" -> {
        val thresholdParam = param("threshold").toIntOrNull()
        val actionParam = param("action").trim()
        if (thresholdParam != null) {
          prefs.setLowBatteryThresholdPercent(thresholdParam)
        }
        if (actionParam.isNotEmpty()) {
          prefs.setLowBatteryAction(actionParam)
        }
        200 to buildAdminStatusJson(message = "Battery rule updated.")
      }
      method == "POST" && path == "/api/admin/restart" -> {
        mainHandler.postDelayed({ restartService(applicationContext) }, 350L)
        200 to buildAdminStatusJson(message = "Restarting LAN FileBox server...")
      }
      else -> {
        404 to """{"ok":false,"error":"Unknown admin endpoint"}"""
      }
    }
  }

  private fun buildAdminStatusJson(message: String = ""): String {
    val runtime = ServerRuntimeBus.state.value
    val obj = JSONObject()
    obj.put("ok", true)
    obj.put("versionName", BuildConfig.VERSION_NAME)
    obj.put("versionCode", BuildConfig.VERSION_CODE)
    obj.put("releaseChannel", if (BuildConfig.DEBUG) "debug" else "production")
    obj.put("status", runtime.status.name)
    obj.put("port", runtime.port)
    obj.put("scheme", runtime.urlScheme)
    obj.put("httpsActive", runtime.httpsActive)
    obj.put("httpsEnabled", prefs.isHttpsEnabled())
    obj.put("httpsPort", prefs.getHttpsPort())
    obj.put("tlsMode", prefs.getTlsMode())
    obj.put("primaryUrl", runtime.primaryUrl)
    obj.put("requestsHandled", runtime.requestsHandled)
    obj.put("bytesServed", runtime.bytesServed)
    obj.put("uptimeMs", runtime.currentUptimeMs())
    obj.put("keepCpuAwake", prefs.isKeepCpuAwakeEnabled())
    obj.put("keepWifiHighPerf", prefs.isKeepWifiHighPerfEnabled())
    obj.put("keepScreenAwake", prefs.isKeepScreenAwakeEnabled())
    obj.put("wakeLockHeld", runtime.wakeLockHeld)
    obj.put("wifiLockHeld", runtime.wifiLockHeld)
    obj.put("screenWakeLockHeld", runtime.screenWakeLockHeld)
    obj.put("pinLockEnabled", prefs.isPinLockActive())
    obj.put("lowBatteryThresholdPercent", prefs.getLowBatteryThresholdPercent())
    obj.put("lowBatteryAction", prefs.getLowBatteryAction())
    if (message.isNotEmpty()) obj.put("message", message)

    val logsArr = JSONArray()
    for (entry in runtime.recentRequests) {
      val row = JSONObject()
      row.put("time", entry.time)
      row.put("method", entry.method)
      row.put("path", entry.path)
      row.put("statusCode", entry.statusCode)
      row.put("bytes", entry.bytes)
      logsArr.put(row)
    }
    obj.put("recentRequests", logsArr)
    obj.put("geminiEnabled", prefs.isGeminiEnabled())
    obj.put("accessibilityEnabled", HostAccessibilityManager.isServiceEnabledInSettings(applicationContext))
    return obj.toString()
  }

  private fun guardedRemoteApi(
    capabilityId: String,
    method: String,
    block: () -> Pair<Int, String>,
  ): Pair<Int, String> {
    if (!com.example.lanfilebox.PrivacyAuditLog.isCapabilityEnabled(applicationContext, capabilityId)) {
      com.example.lanfilebox.PrivacyAuditLog.record(
        context = applicationContext,
        actionType = "${capabilityId}_access",
        actorRole = "lan",
        result = "denied",
        summary = "disabled in privacy center",
      )
      return 403 to """{"ok":false,"error":"Remote $capabilityId access is disabled in Privacy & Permissions Center."}"""
    }
    val res = block()
    val shouldLog =
      method.equals("POST", ignoreCase = true) ||
        capabilityId == com.example.lanfilebox.PrivacyAuditLog.CAP_SMS ||
        capabilityId == com.example.lanfilebox.PrivacyAuditLog.CAP_LOCATION
    if (shouldLog) {
      com.example.lanfilebox.PrivacyAuditLog.record(
        context = applicationContext,
        actionType = "${capabilityId}_${method.lowercase()}",
        actorRole = "lan",
        result = if (res.first in 200..299) "allowed" else "failed",
      )
    }
    return res
  }

  private fun buildDiagnosticsJson(): String {
    val ctx = applicationContext
    val runtime = ServerRuntimeBus.state.value
    val notifGranted = HostNotificationManager.isAccessGranted(ctx)
    val allFilesGranted = ServerPreferences.hasSharedStorageWriteAccess(ctx)
    val accessEnabled = HostAccessibilityManager.isServiceEnabledInSettings(ctx)
    val geminiEnabled = prefs.isGeminiEnabled()
    val dndGranted = HostUtilitiesManager.statusState.value.dndPolicyGranted
    val cameraGranted =
      ContextCompat.checkSelfPermission(ctx, android.Manifest.permission.CAMERA) ==
        android.content.pm.PackageManager.PERMISSION_GRANTED
    val smsGranted = HostSmsManager.hasSmsPermissions(ctx)
    val locationGranted = HostLocationManager.hasLocationPermission(ctx)
    val writeSettingsGranted = HostDisplayManager.canWriteSettings(ctx)

    val obj = JSONObject()
    obj.put("ok", true)
    obj.put("versionName", BuildConfig.VERSION_NAME)
    obj.put("versionCode", BuildConfig.VERSION_CODE)
    obj.put("releaseChannel", if (BuildConfig.DEBUG) "debug" else "production")
    obj.put("serviceRunning", runtime.status == ServerStatus.RUNNING)
    obj.put("boundIp", runtime.primaryIp.ifBlank { runtime.bindIp })
    obj.put("configuredBindIp", runtime.configuredBindIp)
    obj.put("effectiveBindIp", runtime.bindIp)
    obj.put("isWildcardBind", runtime.isWildcardBind)
    obj.put("wildcardFallbackActive", runtime.wildcardFallbackActive)
    obj.put("isLanReachable", runtime.isLanReachable)
    obj.put("whatsappLoopbackOnly", true)
    obj.put("maxConcurrentConnections", engine?.getMaxConcurrentConnections() ?: FileServerEngine.DEFAULT_MAX_CONCURRENT_CONNECTIONS)
    obj.put("activeConnections", runtime.activeConnections)
    obj.put("rejectedConnections", runtime.rejectedConnections)
    obj.put("timedOutConnections", runtime.timedOutConnections)
    obj.put("port", runtime.port)
    obj.put("wakeLockHeld", runtime.wakeLockHeld)
    obj.put("wifiLockHeld", runtime.wifiLockHeld)
    obj.put("screenWakeLockHeld", runtime.screenWakeLockHeld)
    obj.put("notificationAccessGranted", notifGranted)
    obj.put("allFilesAccessGranted", allFilesGranted)
    obj.put("accessibilityEnabled", accessEnabled)
    obj.put("geminiEnabled", geminiEnabled)
    obj.put("lastBootStart", prefs.getLastBootStart())
    obj.put("lastStartTrigger", runtime.lastStartTrigger)
    obj.put(
      "capabilities",
      CapabilityCatalog.buildCatalogArray(
        allFilesGranted = allFilesGranted,
        notificationAccessGranted = notifGranted,
        accessibilityEnabled = accessEnabled,
        geminiEnabled = geminiEnabled,
        cameraGranted = cameraGranted,
        dndGranted = dndGranted,
        smsGranted = smsGranted,
        locationGranted = locationGranted,
        writeSettingsGranted = writeSettingsGranted,
      ),
    )
    return obj.toString()
  }

  private fun handleInfoApi(
    method: String,
    path: String,
    bodyParams: Map<String, String>,
  ): Pair<Int, String> {
    if (method == "GET" && path == "/api/info") {
      val snap = TelemetryAndReportManager.getSnapshot(applicationContext)
      val info = DeveloperInfo.toJsonObject()
        .put("ok", true)
        .put("appVersion", BuildConfig.VERSION_NAME)
        .put("versionCode", BuildConfig.VERSION_CODE)
        .put("webhookConfigured", snap.webhookConfigured)
        .put("deviceName", snap.deviceName)
        .put("countryLabel", snap.countryLabel)
        .put("telemetryOptIn", snap.optIn)
      return 200 to info.toString()
    }
    if (method == "POST" && path == "/api/report") {
      val category = bodyParams["category"].orEmpty().ifBlank { "Web UI" }
      val description = bodyParams["description"].orEmpty().trim()
      if (description.isEmpty()) {
        return 400 to JSONObject()
          .put("ok", false)
          .put("error", "Please describe the bug or issue before sending.")
          .toString()
      }
      val includeRaw = bodyParams["includeDeviceInfo"]?.trim()?.lowercase().orEmpty()
      val includeDeviceInfo = includeRaw != "0" && includeRaw != "false" && includeRaw != "off"
      val result =
        TelemetryAndReportManager.submitBugReport(
          context = applicationContext,
          category = category,
          description = description,
          includeDeviceInfo = includeDeviceInfo,
          includePendingCrash = false,
          source = "web_ui",
        )
      val readable =
        TelemetryAndReportManager.buildReadableReportText(
          context = applicationContext,
          category = category,
          description = description,
          includeDeviceInfo = includeDeviceInfo,
        )
      val encSubject = java.net.URLEncoder.encode("LAN FileBox Bug Report - $category", "UTF-8")
      val encBody = java.net.URLEncoder.encode(readable, "UTF-8")
      val resp = JSONObject()
        .put("ok", result.ok)
        .put("uploaded", result.uploaded)
        .put("queued", result.queued)
        .put("endpointConfigured", result.endpointConfigured)
        .put("message", result.statusMessage)
        .put("emailUrl", "${DeveloperInfo.EMAIL_URL}?subject=$encSubject&body=$encBody")
        .put("whatsappUrl", "${DeveloperInfo.WHATSAPP_URL}?text=$encBody")
      val code = if (result.ok) 200 else 503
      return code to resp.toString()
    }
    return 404 to """{"ok":false,"error":"Unknown info endpoint"}"""
  }

  private fun handleAccessibilityApi(
    method: String,
    path: String,
    queryParams: Map<String, String>,
    bodyParams: Map<String, String>,
  ): Pair<Int, String> {
    fun param(key: String): String = bodyParams[key] ?: queryParams[key] ?: ""
    val ctx = applicationContext
    return when {
      method == "GET" && path == "/api/accessibility/status" -> {
        200 to HostAccessibilityManager.getStatusJson(ctx)
      }
      method == "POST" && path == "/api/accessibility/action" -> {
        HostAccessibilityManager.performAction(ctx, param("action"), param("text"))
      }
      else -> {
        404 to CapabilityCatalog.elevatedUnavailableJson(
          reason = "Unknown accessibility endpoint.",
          requiredSetup = HostAccessibilityManager.REQUIRED_SETUP,
        )
      }
    }
  }

  private fun handleAiApi(
    rootDir: File,
    method: String,
    path: String,
    queryParams: Map<String, String>,
    bodyParams: Map<String, String>,
  ): Pair<Int, String> {
    fun param(key: String): String = bodyParams[key] ?: queryParams[key] ?: ""
    return when {
      method == "GET" && path == "/api/ai/status" -> {
        val enabled = prefs.isGeminiEnabled()
        val diag = getFirebaseInitDiagnostic(applicationContext)
        val obj = JSONObject()
        obj.put("ok", true)
        obj.put("geminiEnabled", enabled)
        obj.put("provider", "firebase_ai_logic")
        obj.put("firebaseReady", diag.firebaseInitialized && diag.appCheckInstalled)
        obj.put("firebaseInitialized", diag.firebaseInitialized)
        obj.put("appCheckInstalled", diag.appCheckInstalled)
        obj.put("hasGoogleServicesResources", diag.hasGoogleServicesResources)
        obj.put("modelName", GeminiAssistantManager.PRIMARY_MODEL_NAME)
        obj.put("fallbackModel", GeminiAssistantManager.FALLBACK_MODEL_NAME)
        obj.put("statusLabel", diag.statusLabel)
        obj.put("lastError", diag.errorDetail)
        200 to obj.toString()
      }
      method == "POST" && path == "/api/ai/chat" -> {
        val message = param("message").ifBlank { param("prompt") }.ifBlank { param("text") }
        val historyJson = param("history").ifBlank { "[]" }
        GeminiAssistantManager.handleChat(
          prefs = prefs,
          message = message,
          historyJson = historyJson,
          context = applicationContext,
        )
      }
      method == "POST" && path == "/api/ai/command" -> {
        val prompt = param("prompt").ifBlank { param("command") }.ifBlank { param("text") }
        val currentPath = param("path").ifBlank { "/" }
        val driveId = param("drive").ifBlank { StorageVolumeRegistry.INTERNAL_ID }
        val activeVol = StorageVolumeRegistry.getVolume(driveId, applicationContext, rootDir)
        val readableVol = activeVol?.takeIf { it.readable }
        val effectiveRoot = readableVol?.rootDir ?: rootDir
        GeminiAssistantManager.handleCommand(
          context = applicationContext,
          rootDir = rootDir,
          statsProvider = statsProvider,
          prefs = prefs,
          resolveSafe = { rel ->
            readableVol?.let { StorageVolumeRegistry.resolveSafeTarget(it, rel) }
              ?: resolveSafeTarget(rootDir, rel)
          },
          prompt = prompt,
          currentPath = currentPath,
          sourceDriveId = readableVol?.id ?: StorageVolumeRegistry.INTERNAL_ID,
          activeRootDir = effectiveRoot,
        )
      }
      method == "POST" && path == "/api/ai/confirm" -> {
        val token = param("token").ifBlank { param("confirmationToken") }
        val approveRaw = param("approve").lowercase()
        val approve = approveRaw == "1" || approveRaw == "true" || approveRaw == "yes"
        GeminiAssistantManager.confirmPendingAction(
          context = applicationContext,
          rootDir = rootDir,
          prefs = prefs,
          resolveSafe = { rel -> resolveSafeTarget(rootDir, rel) },
          token = token,
          approve = approve,
        )
      }
      else -> {
        if (!prefs.isGeminiEnabled()) {
          GeminiAssistantManager.disabledResponse()
        } else {
          404 to """{"ok":false,"error":"Unknown AI assistant endpoint"}"""
        }
      }
    }
  }

  private fun handleBluetoothApi(
    method: String,
    path: String,
    queryParams: Map<String, String>,
    bodyParams: Map<String, String>,
  ): Pair<Int, String> {
    fun param(key: String): String = bodyParams[key] ?: queryParams[key] ?: ""
    val ctx = applicationContext
    return when {
      method == "GET" && path == "/api/bt/status" -> {
        200 to HostBluetoothManager.getStatusJson(ctx)
      }
      method == "POST" && path == "/api/bt/enable" -> {
        HostBluetoothManager.requestEnableBluetooth(ctx)
      }
      method == "POST" && path == "/api/bt/scan" -> {
        val start = param("start") != "0" && param("start") != "false"
        HostBluetoothManager.toggleScan(ctx, start)
      }
      method == "POST" && path == "/api/bt/connect" -> {
        HostBluetoothManager.connectOrPairDevice(ctx, param("address"))
      }
      method == "POST" && path == "/api/bt/settings" -> {
        HostBluetoothManager.openBluetoothSettings(ctx)
      }
      else -> {
        404 to """{"ok":false,"error":"Unknown Bluetooth endpoint"}"""
      }
    }
  }

  private fun handleShareApi(
    rootDir: File,
    method: String,
    path: String,
    queryParams: Map<String, String>,
    bodyParams: Map<String, String>,
  ): Pair<Int, String> {
    fun param(key: String): String = bodyParams[key] ?: queryParams[key] ?: ""
    val ctx = applicationContext
    val baseUrl = ServerRuntimeBus.state.value.primaryUrl
    return when {
      method == "GET" && path == "/api/shares" -> {
        val shares = ShareAccessManager.listShares(ctx)
        val obj = JSONObject()
          .put("ok", true)
          .put("shares", ShareAccessManager.toJsonArray(shares, baseUrl))
        200 to obj.toString()
      }
      method == "POST" && path == "/api/shares/create" -> {
        val isPro =
          com.example.lanfilebox.cloud.ProEntitlementManager.currentCachedOrActiveStatus(ctx).isPro
        val activeShares = ShareAccessManager.listShares(ctx).count { it.isActive() }
        if (!com.example.lanfilebox.cloud.ProEntitlementManager.canAddShareLink(activeShares, isPro)) {
          return 403 to """{"ok":false,"error":"PRO_REQUIRED","feature":"UNLIMITED_SHARES","message":"Free tier allows up to ${com.example.lanfilebox.cloud.ProEntitlementManager.FREE_MAX_SHARE_LINKS} active share links. Upgrade to Pro for unlimited shares."}"""
        }
        val driveId = param("drive").ifBlank { StorageVolumeRegistry.INTERNAL_ID }
        val relPath = param("path").ifBlank { "/" }
        val expiresMinutes = param("expiresMinutes").toIntOrNull() ?: 60
        val maxUses = param("maxUses").toIntOrNull() ?: 0
        val vol = StorageVolumeRegistry.getVolume(driveId, ctx, rootDir)
          ?: return 404 to """{"ok":false,"error":"Storage drive not found."}"""
        var isDir = false
        var label = param("label").trim()
        if (vol.hasSafGrant && vol.accessSource == "saf" && !vol.treeUri.isNullOrBlank()) {
          val doc = SafDriveManager.resolveDocument(ctx, Uri.parse(vol.treeUri), relPath)
            ?: return 404 to """{"ok":false,"error":"Shared item not found on drive."}"""
          isDir = doc.isDirectory
          if (label.isEmpty()) label = doc.name.ifBlank { vol.label }
        } else {
          val target = StorageVolumeRegistry.resolveSafeTarget(vol, relPath)
            ?: return 403 to """{"ok":false,"error":"Path outside allowed root."}"""
          if (!target.exists()) {
            return 404 to """{"ok":false,"error":"Shared item not found."}"""
          }
          isDir = target.isDirectory
          if (label.isEmpty()) label = if (relPath == "/") vol.label else target.name
        }
        val entry = ShareAccessManager.createShare(
          context = ctx,
          driveId = vol.id,
          relPath = relPath,
          isDirectory = isDir,
          label = label,
          expiresInMinutes = expiresMinutes.coerceIn(0, 30 * 24 * 60),
          maxUses = maxUses.coerceIn(0, 10000),
        )
        val arr = ShareAccessManager.toJsonArray(listOf(entry), baseUrl)
        val resp = JSONObject()
          .put("ok", true)
          .put("share", arr.getJSONObject(0))
          .put("shareUrl", "${baseUrl.trimEnd('/')}/s/${entry.token}")
        200 to resp.toString()
      }
      method == "POST" && path == "/api/shares/revoke" -> {
        val token = param("token")
        val revoked = ShareAccessManager.revokeShare(ctx, token)
        200 to JSONObject().put("ok", revoked).toString()
      }
      else -> 404 to """{"ok":false,"error":"Unknown share endpoint"}"""
    }
  }

  private fun handleShareRequest(
    rootDir: File,
    method: String,
    path: String,
    queryParams: Map<String, String>,
    headers: Map<String, String>,
    out: BufferedOutputStream,
  ): Pair<Int, Long> {
    fun sendHtml(code: Int, reason: String, html: String): Pair<Int, Long> {
      val bytes = html.toByteArray(Charsets.UTF_8)
      val hdrs = listOf(
        "Content-Type: text/html; charset=utf-8",
        "Content-Length: ${bytes.size}",
        "Cache-Control: no-store",
        "Connection: close",
      )
      val sb = StringBuilder("HTTP/1.1 $code $reason\r\n")
      hdrs.forEach { sb.append(it).append("\r\n") }
      sb.append("\r\n")
      out.write(sb.toString().toByteArray(Charsets.ISO_8859_1))
      if (method != "HEAD") out.write(bytes)
      out.flush()
      return code to (if (method == "HEAD") 0L else bytes.size.toLong())
    }

    val parts = path.removePrefix("/s").trim('/').split('/')
    val token = parts.getOrNull(0).orEmpty().trim()
    val action = parts.getOrNull(1).orEmpty().trim().lowercase()
    val subPath = queryParams["sub"] ?: "/"
    val ctx = applicationContext

    val share =
      if (action == "download" || action == "zip") {
        ShareAccessManager.consumeShareUse(ctx, token)
      } else {
        ShareAccessManager.resolveActiveShare(ctx, token)
      }
        ?: return sendHtml(
          410,
          "Gone",
          ShareAccessManager.buildShareErrorHtml(
            "Share Link Unavailable",
            "This temporary guest link has expired, reached its usage limit, or was revoked by the host.",
          ),
        )

    val vol = StorageVolumeRegistry.getVolume(share.driveId, ctx, rootDir)
      ?: return sendHtml(
        404,
        "Not Found",
        ShareAccessManager.buildShareErrorHtml("Drive Offline", "The shared storage drive is currently disconnected."),
      )

    if (vol.hasSafGrant && vol.accessSource == "saf" && !vol.treeUri.isNullOrBlank()) {
      val treeUri = Uri.parse(vol.treeUri)
      val rel = ShareAccessManager.resolveSafeShareRelForSaf(share, subPath)
        ?: return sendHtml(403, "Forbidden", ShareAccessManager.buildShareErrorHtml("Access Denied", "Invalid subpath."))
      val doc = SafDriveManager.resolveDocument(ctx, treeUri, rel)
        ?: return sendHtml(404, "Not Found", ShareAccessManager.buildShareErrorHtml("Not Found", "Shared item was not found."))
      return when (action) {
        "download", "stream", "preview" -> {
          if (doc.isDirectory) {
            sendHtml(400, "Bad Request", ShareAccessManager.buildShareErrorHtml("Folder Share", "Use ZIP download for folders."))
          } else {
            SafDriveManager.streamFileWithRange(
              context = ctx,
              treeUri = treeUri,
              relPath = doc.relPath,
              rangeHeader = headers["range"],
              forceDownload = (action == "download"),
              out = out,
            )
          }
        }
        "zip" -> {
          val safeZip = doc.name.replace("\"", "_").ifBlank { "shared" } + ".zip"
          val sb = StringBuilder("HTTP/1.1 200 OK\r\n")
          sb.append("Content-Type: application/zip\r\n")
          sb.append("Content-Disposition: attachment; filename=\"$safeZip\"\r\n")
          sb.append("Cache-Control: no-store\r\n")
          sb.append("Connection: close\r\n\r\n")
          out.write(sb.toString().toByteArray(Charsets.ISO_8859_1))
          SafDriveManager.streamFolderAsZip(ctx, treeUri, doc.relPath, out)
          out.flush()
          200 to 0L
        }
        else -> {
          val children =
            if (doc.isDirectory) {
              val rawJson = SafDriveManager.listDirectoryPayloadJson(ctx, treeUri, vol.id, doc.relPath, "", false)
              val arr = runCatching { JSONObject(rawJson).optJSONArray("items") }.getOrNull() ?: JSONArray()
              buildList {
                for (i in 0 until arr.length()) {
                  val o = arr.optJSONObject(i) ?: continue
                  val cName = o.optString("name")
                  val cDir = o.optBoolean("isDirectory", false)
                  val cSize = o.optLong("size", 0L)
                  val childSub = if (subPath == "/") "/$cName" else "${subPath.trimEnd('/')}/$cName"
                  add(cName to Triple(cDir, cSize, childSub))
                }
              }
            } else {
              emptyList()
            }
          val html = ShareAccessManager.buildShareLandingHtml(
            share = share,
            subPath = subPath,
            targetName = doc.name.ifBlank { share.label },
            isTargetDir = doc.isDirectory,
            fileSizeBytes = doc.sizeBytes,
            children = children,
          )
          sendHtml(200, "OK", html)
        }
      }
    }

    val target = ShareAccessManager.resolveSafeShareTarget(share, vol.rootDir, subPath)
      ?: return sendHtml(403, "Forbidden", ShareAccessManager.buildShareErrorHtml("Access Denied", "Requested path is outside the shared scope or no longer exists."))

    return when (action) {
      "download", "stream", "preview" -> {
        if (!target.isFile) {
          sendHtml(400, "Bad Request", ShareAccessManager.buildShareErrorHtml("Folder Share", "Use ZIP download for folders."))
        } else {
          val len = target.length()
          val mime =
            when (target.extension.lowercase()) {
              "mp4", "m4v" -> "video/mp4"
              "mov" -> "video/quicktime"
              "webm" -> "video/webm"
              "mp3" -> "audio/mpeg"
              "m4a", "aac" -> "audio/mp4"
              "wav" -> "audio/wav"
              "jpg", "jpeg" -> "image/jpeg"
              "png" -> "image/png"
              "gif" -> "image/gif"
              "webp" -> "image/webp"
              "pdf" -> "application/pdf"
              "txt", "md", "log", "json" -> "text/plain; charset=utf-8"
              else -> "application/octet-stream"
            }
          val safeName = target.name.replace("\"", "_")
          val disp = if (action == "download") "attachment; filename=\"$safeName\"" else "inline; filename=\"$safeName\""
          val rangeHdr = if (action != "download") headers["range"] else null
          var start = 0L
          var end = (len - 1L).coerceAtLeast(0L)
          var partial = false
          if (!rangeHdr.isNullOrBlank() && rangeHdr.startsWith("bytes=", ignoreCase = true) && len > 0L) {
            val spec = rangeHdr.substring(6).substringBefore(',').trim()
            val dash = spec.indexOf('-')
            if (dash >= 0) {
              val sStr = spec.substring(0, dash).trim()
              val eStr = spec.substring(dash + 1).trim()
              val s = sStr.toLongOrNull()
              val e = eStr.toLongOrNull()
              if (s != null && s in 0L until len) {
                start = s
                end = if (e != null && e >= s) e.coerceAtMost(len - 1L) else (len - 1L)
                partial = true
              }
            }
          }
          val contentLen = if (len == 0L) 0L else (end - start + 1L)
          val statusCode = if (partial) 206 else 200
          val statusText = if (partial) "Partial Content" else "OK"
          val sb = StringBuilder("HTTP/1.1 $statusCode $statusText\r\n")
          sb.append("Content-Type: $mime\r\n")
          sb.append("Content-Disposition: $disp\r\n")
          sb.append("Accept-Ranges: bytes\r\n")
          if (partial) sb.append("Content-Range: bytes $start-$end/$len\r\n")
          sb.append("Content-Length: $contentLen\r\n")
          sb.append("Connection: close\r\n\r\n")
          out.write(sb.toString().toByteArray(Charsets.ISO_8859_1))
          var sent = 0L
          if (method != "HEAD" && contentLen > 0L) {
            FileInputStream(target).use { fis ->
              if (start > 0L) fis.channel.position(start)
              val buf = ByteArray(32 * 1024)
              var rem = contentLen
              while (rem > 0L) {
                val n = fis.read(buf, 0, minOf(buf.size.toLong(), rem).toInt())
                if (n <= 0) break
                out.write(buf, 0, n)
                rem -= n
                sent += n
              }
            }
          }
          out.flush()
          statusCode to sent
        }
      }
      "zip" -> {
        if (!target.isDirectory) {
          sendHtml(400, "Bad Request", ShareAccessManager.buildShareErrorHtml("Not a Folder", "ZIP export is for shared folders."))
        } else {
          val safeZip = target.name.replace("\"", "_").ifBlank { "shared" } + ".zip"
          val sb = StringBuilder("HTTP/1.1 200 OK\r\n")
          sb.append("Content-Type: application/zip\r\n")
          sb.append("Content-Disposition: attachment; filename=\"$safeZip\"\r\n")
          sb.append("Cache-Control: no-store\r\n")
          sb.append("Connection: close\r\n\r\n")
          out.write(sb.toString().toByteArray(Charsets.ISO_8859_1))
          StorageOperations.streamFolderAsZip(target, out)
          out.flush()
          200 to 0L
        }
      }
      else -> {
        val children =
          if (target.isDirectory) {
            target.listFiles().orEmpty()
              .filter {
                it.name != ".android_secure" &&
                  it.name != com.example.lanfilebox.RecycleBinManager.TRASH_DIR_NAME
              }
              .sortedWith(compareByDescending<File> { it.isDirectory }.thenBy { it.name.lowercase() })
              .map { f ->
                val childSub = if (subPath == "/" || subPath.isBlank()) "/${f.name}" else "${subPath.trimEnd('/')}/${f.name}"
                f.name to Triple(f.isDirectory, if (f.isDirectory) 0L else f.length(), childSub)
              }
          } else {
            emptyList()
          }
        val html = ShareAccessManager.buildShareLandingHtml(
          share = share,
          subPath = subPath,
          targetName = target.name.ifBlank { share.label },
          isTargetDir = target.isDirectory,
          fileSizeBytes = if (target.isFile) target.length() else 0L,
          children = children,
        )
        sendHtml(200, "OK", html)
      }
    }
  }

  private fun resolveSafeTarget(rootDir: File, relPath: String): File? {
    val canonicalRoot = rootDir.canonicalFile
    val cleaned = relPath.trim().replace('\\', '/').removePrefix("/")
    val candidate = if (cleaned.isEmpty()) canonicalRoot else File(canonicalRoot, cleaned)
    val canonicalTarget = candidate.canonicalFile
    val rootPath = canonicalRoot.path
    val targetPath = canonicalTarget.path
    val prefix = if (rootPath.endsWith(File.separator)) rootPath else rootPath + File.separator
    return if (targetPath == rootPath || targetPath.startsWith(prefix)) {
      canonicalTarget
    } else {
      null
    }
  }

  private fun deleteInternalTargetWithPolicy(
    rootDir: File,
    target: File?,
    relPath: String,
  ): Pair<Int, String> {
    if (!prefs.isRecycleBinEnabled()) {
      return StorageOperations.deleteTarget(rootDir, target)
    }
    val vol =
      StorageVolumeRegistry.getVolume(StorageVolumeRegistry.INTERNAL_ID, applicationContext, rootDir)
        ?: return StorageOperations.deleteTarget(rootDir, target)
    val support = com.example.lanfilebox.RecycleBinManager.canUseRecycleBin(vol)
    if (support !is com.example.lanfilebox.RecycleBinSupport.Supported) {
      return StorageOperations.deleteTarget(rootDir, target)
    }
    return when (
      val res =
        com.example.lanfilebox.RecycleBinManager.moveToTrash(
          volume = vol,
          relPath = relPath,
          retentionDays = prefs.getRecycleBinRetentionDays(),
          appDataDir = applicationInfo?.dataDir?.let { File(it) },
        )
    ) {
      is com.example.lanfilebox.RecycleBinOpResult.Moved ->
        200 to """{"ok":true,"trashed":true,"trashId":"${StorageOperations.escapeJson(res.item.id)}"}"""
      is com.example.lanfilebox.RecycleBinOpResult.Failure ->
        res.httpCode to """{"ok":false,"trashed":false,"error":"${StorageOperations.escapeJson(res.reason)}"}"""
      else -> 500 to """{"ok":false,"error":"Unable to move file to Recycle Bin."}"""
    }
  }

  private fun batchDeleteInternalWithPolicy(rootDir: File, paths: List<String>): Pair<Int, String> {
    if (!prefs.isRecycleBinEnabled()) {
      return StorageOperations.batchDelete(rootDir, { p -> resolveSafeTarget(rootDir, p) }, paths)
    }
    val vol =
      StorageVolumeRegistry.getVolume(StorageVolumeRegistry.INTERNAL_ID, applicationContext, rootDir)
        ?: return StorageOperations.batchDelete(rootDir, { p -> resolveSafeTarget(rootDir, p) }, paths)
    if (com.example.lanfilebox.RecycleBinManager.canUseRecycleBin(vol) !is com.example.lanfilebox.RecycleBinSupport.Supported) {
      return StorageOperations.batchDelete(rootDir, { p -> resolveSafeTarget(rootDir, p) }, paths)
    }
    val batch =
      com.example.lanfilebox.RecycleBinManager.batchMoveToTrash(
        volume = vol,
        paths = paths,
        retentionDays = prefs.getRecycleBinRetentionDays(),
        appDataDir = applicationInfo?.dataDir?.let { File(it) },
      )
    return batch.httpCode to
      """{"ok":${batch.ok},"trashed":true,"deleted":${batch.succeededCount},"failed":${batch.failedCount},"error":"${StorageOperations.escapeJson(batch.lastError)}"}"""
  }

  private fun handleTrashApi(
    rootDir: File,
    method: String,
    path: String,
    queryParams: Map<String, String>,
    bodyParams: Map<String, String>,
  ): Pair<Int, String> {
    val volumes = StorageVolumeRegistry.refresh(applicationContext, rootDir)
    com.example.lanfilebox.RecycleBinManager.purgeExpired(volumes)
    val driveId =
      (bodyParams["drive"] ?: queryParams["drive"])
        .orEmpty()
        .trim()
        .ifBlank { StorageVolumeRegistry.INTERNAL_ID }
    return when {
      method == "GET" && path == "/api/trash" -> {
        200 to
          com.example.lanfilebox.RecycleBinManager.toTrashListJson(
            volumes = volumes,
            activeDriveId = driveId,
            enabled = prefs.isRecycleBinEnabled(),
            retentionDays = prefs.getRecycleBinRetentionDays(),
          )
      }
      method == "POST" && path == "/api/trash/settings" -> {
        val enabledParam = bodyParams["enabled"] ?: queryParams["enabled"]
        if (enabledParam != null) {
          prefs.setRecycleBinEnabled(enabledParam == "1" || enabledParam.equals("true", ignoreCase = true))
        }
        val retentionParam = (bodyParams["retentionDays"] ?: queryParams["retentionDays"])?.toIntOrNull()
        if (retentionParam != null) {
          prefs.setRecycleBinRetentionDays(retentionParam)
        }
        200 to
          com.example.lanfilebox.RecycleBinManager.toTrashListJson(
            volumes = volumes,
            activeDriveId = driveId,
            enabled = prefs.isRecycleBinEnabled(),
            retentionDays = prefs.getRecycleBinRetentionDays(),
          )
      }
      method == "POST" && path == "/api/trash/restore" -> {
        val id = (bodyParams["id"] ?: queryParams["id"]).orEmpty().trim()
        val renameConflict = (bodyParams["renameOnConflict"] ?: queryParams["renameOnConflict"]) != "false"
        when (val res = com.example.lanfilebox.RecycleBinManager.restoreItem(id, volumes, renameConflict)) {
          is com.example.lanfilebox.RecycleBinOpResult.Restored -> {
            com.example.lanfilebox.PrivacyAuditLog.record(applicationContext, "trash_restore", "lan", "allowed")
            200 to """{"ok":true,"id":"${StorageOperations.escapeJson(id)}","renamedOnConflict":${res.renamedOnConflict}}"""
          }
          is com.example.lanfilebox.RecycleBinOpResult.Failure ->
            res.httpCode to """{"ok":false,"error":"${StorageOperations.escapeJson(res.reason)}"}"""
          else -> 500 to """{"ok":false,"error":"Restore failed"}"""
        }
      }
      method == "POST" && path == "/api/trash/delete" -> {
        val id = (bodyParams["id"] ?: queryParams["id"]).orEmpty().trim()
        when (val res = com.example.lanfilebox.RecycleBinManager.permanentlyDeleteItem(id, volumes)) {
          is com.example.lanfilebox.RecycleBinOpResult.Deleted -> {
            com.example.lanfilebox.PrivacyAuditLog.record(applicationContext, "trash_permanent_delete", "lan", "allowed")
            200 to """{"ok":true,"id":"${StorageOperations.escapeJson(id)}"}"""
          }
          is com.example.lanfilebox.RecycleBinOpResult.Failure ->
            res.httpCode to """{"ok":false,"error":"${StorageOperations.escapeJson(res.reason)}"}"""
          else -> 500 to """{"ok":false,"error":"Permanent delete failed"}"""
        }
      }
      method == "POST" && path == "/api/trash/empty" -> {
        val res = com.example.lanfilebox.RecycleBinManager.emptyBin(volumes)
        com.example.lanfilebox.PrivacyAuditLog.record(applicationContext, "trash_empty", "lan", if (res.failedCount == 0) "allowed" else "partial")
        200 to """{"ok":${res.failedCount == 0},"removed":${res.removedCount},"failed":${res.failedCount},"freedBytes":${res.freedBytes}}"""
      }
      else -> 404 to """{"ok":false,"error":"Unknown Recycle Bin endpoint"}"""
    }
  }

  private fun handleTransfersApi(
    rootDir: File,
    method: String,
    path: String,
    queryParams: Map<String, String>,
    bodyParams: Map<String, String>,
    bodyStream: java.io.BufferedInputStream?,
    contentLength: Long,
    clientIp: String?,
  ): Pair<Int, String> {
    val manager = com.example.lanfilebox.ResumableTransferManager.getInstance(applicationContext)
    fun param(name: String): String = (bodyParams[name] ?: queryParams[name]).orEmpty().trim()
    fun outcomeJson(res: com.example.lanfilebox.TransferOpResult): Pair<Int, String> {
      return when (res) {
        is com.example.lanfilebox.TransferOpResult.Success ->
          200 to JSONObject().put("ok", true).put("transfer", manager.recordToJson(res.record)).toString()
        is com.example.lanfilebox.TransferOpResult.Failure -> {
          val obj = JSONObject().put("ok", false).put("error", res.reason)
          if (res.record != null) obj.put("transfer", manager.recordToJson(res.record))
          res.httpCode to obj.toString()
        }
      }
    }

    return when {
      method == "GET" && path == "/api/transfers" -> {
        val id = param("id")
        if (id.isNotEmpty()) {
          val rec = manager.getTransfer(id)
          if (rec == null) 404 to """{"ok":false,"error":"Transfer not found"}"""
          else 200 to JSONObject().put("ok", true).put("transfer", manager.recordToJson(rec)).toString()
        } else {
          200 to manager.toTransfersJson()
        }
      }
      method == "POST" && path == "/api/transfers/init" -> {
        val driveId = param("drive").ifBlank { StorageVolumeRegistry.INTERNAL_ID }
        val vol = StorageVolumeRegistry.getVolume(driveId, applicationContext, rootDir)
          ?: return 404 to """{"ok":false,"error":"Storage drive not mounted"}"""
        val relDir = param("path").ifBlank { "/" }
        val fileName = param("fileName").ifBlank { param("name") }
        val totalBytes = param("totalBytes").toLongOrNull() ?: 0L
        val sha = param("sha256")
        val fp = param("fingerprint")
        val label = ServerRuntimeBus.normalizeClientIp(clientIp)
        outcomeJson(
          manager.initUpload(
            volume = vol,
            targetRelDir = relDir,
            rawFileName = fileName,
            totalBytes = totalBytes,
            expectedSha256 = sha,
            sourceFingerprint = fp,
            clientLabel = label,
          ),
        )
      }
      (method == "PUT" || method == "POST") && path == "/api/transfers/chunk" -> {
        val id = queryParams["id"].orEmpty().trim()
        val offset = queryParams["offset"]?.toLongOrNull() ?: -1L
        val fp = queryParams["fingerprint"]
        if (id.isEmpty() || offset < 0L || bodyStream == null || contentLength < 0L) {
          return 400 to """{"ok":false,"error":"Missing id, offset, or chunk stream"}"""
        }
        val maxChunkBytes = 32L * 1024L * 1024L
        if (contentLength > maxChunkBytes) {
          return 413 to """{"ok":false,"error":"Single chunk exceeds 32 MB ceiling; split into smaller chunks."}"""
        }
        outcomeJson(
          manager.appendUploadChunk(
            transferId = id,
            offset = offset,
            chunkStream = bodyStream,
            chunkLength = contentLength,
            sourceFingerprint = fp,
          ),
        )
      }
      method == "POST" && path == "/api/transfers/complete" -> {
        val id = param("id")
        val rec = manager.getTransfer(id)
          ?: return 404 to """{"ok":false,"error":"Transfer session not found"}"""
        val vol = StorageVolumeRegistry.getVolume(rec.driveId, applicationContext, rootDir)
          ?: return 404 to """{"ok":false,"error":"Target drive '${StorageOperations.escapeJson(rec.driveId)}' is not mounted."}"""
        outcomeJson(manager.finalizeUpload(id, vol))
      }
      method == "POST" && path == "/api/transfers/pause" -> outcomeJson(manager.pauseTransfer(param("id")))
      method == "POST" && path == "/api/transfers/resume" -> outcomeJson(manager.resumeTransfer(param("id"), param("fingerprint").ifBlank { null }))
      method == "POST" && path == "/api/transfers/retry" -> outcomeJson(manager.retryTransfer(param("id")))
      method == "POST" && path == "/api/transfers/cancel" -> outcomeJson(manager.cancelTransfer(param("id")))
      method == "POST" && path == "/api/transfers/cleanup" -> {
        val res = manager.cleanupAbandonedPartials()
        200 to """{"ok":true,"removedParts":${res.removedPartsCount},"freedBytes":${res.freedBytes},"prunedRecords":${res.prunedRecordsCount}}"""
      }
      else -> 404 to """{"ok":false,"error":"Unknown resumable transfers endpoint"}"""
    }
  }

  private fun registerNetworkWatcher() {
    if (networkCallback != null) return
    val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
    val callback =
      object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
          scheduleNetworkRefresh()
        }

        override fun onLinkPropertiesChanged(network: Network, linkProperties: LinkProperties) {
          scheduleNetworkRefresh()
        }

        override fun onLost(network: Network) {
          scheduleNetworkRefresh()
        }
      }
    try {
      cm.registerNetworkCallback(NetworkRequest.Builder().build(), callback)
      networkCallback = callback
    } catch (e: Exception) {
      Log.w(TAG, "Unable to register network callback", e)
    }
  }

  private fun unregisterNetworkWatcher() {
    val callback = networkCallback ?: return
    networkCallback = null
    val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
    runCatching { cm.unregisterNetworkCallback(callback) }
  }

  private fun registerBatteryWatcher() {
    if (batteryReceiver != null) return
    val receiver =
      object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
          if (intent?.action != Intent.ACTION_BATTERY_CHANGED) return
          val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
          val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
          if (level < 0 || scale <= 0) return
          val percent = ((level * 100f) / scale).toInt().coerceIn(0, 100)
          val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
          val isCharging =
            status == BatteryManager.BATTERY_STATUS_CHARGING ||
              status == BatteryManager.BATTERY_STATUS_FULL
          handleBatterySafeguard(percent, isCharging)
        }
      }
    try {
      ContextCompat.registerReceiver(
        this,
        receiver,
        IntentFilter(Intent.ACTION_BATTERY_CHANGED),
        ContextCompat.RECEIVER_NOT_EXPORTED,
      )
      batteryReceiver = receiver
    } catch (e: Exception) {
      Log.w(TAG, "Unable to register battery receiver", e)
    }
  }

  private fun unregisterBatteryWatcher() {
    val receiver = batteryReceiver ?: return
    batteryReceiver = null
    runCatching { unregisterReceiver(receiver) }
  }

  private fun syncShakeDetector() {
    val active = engine?.isActive() == true
    if (active) {
      registerScreenStateWatcher()
    } else {
      unregisterScreenStateWatcher()
    }
    val thresholds = ServerPreferences.computeShakeThresholds(prefs.getShakeSensitivity())
    shakeTracker.updateThresholds(
      spikeGForce = thresholds.spikeGForce,
      strongSingleSpikeGForce = thresholds.strongSingleSpikeGForce,
      minSpikeDelta = thresholds.minSpikeDelta,
    )
    if (active && prefs.isShakeToOpenHubEnabled()) {
      registerShakeDetector()
    } else {
      unregisterShakeDetector()
    }
  }

  private fun registerScreenStateWatcher() {
    if (screenStateReceiver != null) return
    val receiver =
      object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
          if (engine?.isActive() != true) return
          when (intent?.action) {
            Intent.ACTION_SCREEN_OFF -> {
              // Defeat OEM sensor muting/throttling when the display turns off.
              if (prefs.isShakeToOpenHubEnabled()) {
                applyPowerAndWifiLocks()
                registerShakeDetector(forceReregister = true)
              }
            }
            Intent.ACTION_SCREEN_ON -> {
              if (prefs.isShakeToOpenHubEnabled()) {
                applyPowerAndWifiLocks()
                registerShakeDetector(forceReregister = false)
              }
              if (prefs.isWakeHubOnScreenOnEnabled()) {
                FsiScheduler.onScreenWake(applicationContext)
              }
            }
            Intent.ACTION_USER_PRESENT -> {
              if (prefs.isShakeToOpenHubEnabled()) {
                applyPowerAndWifiLocks()
                registerShakeDetector(forceReregister = false)
              }
            }
          }
        }
      }
    val filter =
      IntentFilter().apply {
        addAction(Intent.ACTION_SCREEN_OFF)
        addAction(Intent.ACTION_SCREEN_ON)
        addAction(Intent.ACTION_USER_PRESENT)
      }
    runCatching {
      ContextCompat.registerReceiver(this, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
      screenStateReceiver = receiver
    }.onFailure {
      Log.w(TAG, "Unable to register screen-state receiver for shake/wake Hub triggers", it)
    }
  }

  private fun unregisterScreenStateWatcher() {
    val receiver = screenStateReceiver ?: return
    screenStateReceiver = null
    runCatching { unregisterReceiver(receiver) }
  }

  private fun registerShakeDetector(forceReregister: Boolean = false) {
    if (forceReregister && shakeListener != null) {
      unregisterShakeDetector()
    }
    if (shakeListener != null) return
    val sm = getSystemService(Context.SENSOR_SERVICE) as? SensorManager ?: return
    val accel = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) ?: return
    shakeTracker.reset()
    val thresholds = ServerPreferences.computeShakeThresholds(prefs.getShakeSensitivity())
    shakeTracker.updateThresholds(
      spikeGForce = thresholds.spikeGForce,
      strongSingleSpikeGForce = thresholds.strongSingleSpikeGForce,
      minSpikeDelta = thresholds.minSpikeDelta,
    )
    val listener =
      object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent?) {
          if (event?.sensor?.type != Sensor.TYPE_ACCELEROMETER) return
          if (event.values.size < 3) return
          val nowMs = SystemClock.elapsedRealtime()
          val triggered =
            shakeTracker.onAccelerationSample(
              x = event.values[0],
              y = event.values[1],
              z = event.values[2],
              nowMs = nowMs,
              hubAlreadyVisible = FsiScheduler.isHubVisible,
              enabled = prefs.isShakeToOpenHubEnabled(),
            )
          val g = shakeTracker.lastGForce
          if (g > windowPeakG) windowPeakG = g
          if (nowMs - lastPeakPublishMs >= 180L || triggered) {
            _latestPeakGForce.value = windowPeakG
            windowPeakG = g
            lastPeakPublishMs = nowMs
          }
          if (triggered) {
            mainHandler.post {
              if (engine?.isActive() == true && prefs.isShakeToOpenHubEnabled() && !FsiScheduler.isHubVisible) {
                FsiScheduler.wakeScreenBriefly(applicationContext)
                FsiScheduler.triggerHub(
                  context = applicationContext,
                  preferNotificationOnly = false,
                  forceImmediate = true,
                  isFromAlarm = true,
                )
              }
            }
          }
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
      }
    runCatching {
      // maxReportLatencyUs = 0 forces immediate non-batched delivery; mainHandler keeps callbacks alive.
      val registered =
        sm.registerListener(listener, accel, SensorManager.SENSOR_DELAY_GAME, 0, mainHandler) ||
          sm.registerListener(listener, accel, SensorManager.SENSOR_DELAY_UI, mainHandler)
      if (registered) {
        sensorManager = sm
        shakeListener = listener
      }
    }.onFailure {
      Log.w(TAG, "Unable to register accelerometer shake detector", it)
    }
  }

  private fun unregisterShakeDetector() {
    val listener = shakeListener ?: return
    shakeListener = null
    shakeTracker.reset()
    runCatching { sensorManager?.unregisterListener(listener) }
    sensorManager = null
  }

  private fun handleBatterySafeguard(percent: Int, isCharging: Boolean) {
    if (engine?.isActive() != true) return
    val threshold = prefs.getLowBatteryThresholdPercent()
    val action = prefs.getLowBatteryAction()
    when (evaluateBatterySafeguard(percent, isCharging, threshold, action)) {
      BatterySafeguardDecision.NONE -> renewCpuWakeLockIfNeeded()
      BatterySafeguardDecision.DISABLE_SCREEN_ONLY -> {
        if (prefs.isKeepScreenAwakeEnabled()) {
          HostUtilitiesManager.setKeepScreenAwake(applicationContext, false)
          ServerRuntimeBus.update {
            it.copy(lastActivity = "Auto-disabled Keep Screen Awake at $percent% battery")
          }
          updateNotification("Screen awake off at $percent% battery")
        }
        renewCpuWakeLockIfNeeded()
      }
      BatterySafeguardDecision.STOP_SERVER -> {
        ServerRuntimeBus.update {
          it.copy(lastActivity = "Low-battery auto-stop triggered at $percent%")
        }
        postBatteryAutoStopNotice(percent)
        stopServerAndSelf(userStopped = false)
      }
    }
  }

  private fun renewCpuWakeLockIfNeeded() {
    if (!prefs.isKeepCpuAwakeEnabled() && !prefs.isShakeToOpenHubEnabled()) return
    try {
      if (wakeLock == null) {
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock =
          pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "LANFileBox::ServerCpuLock").apply {
            setReferenceCounted(false)
          }
      }
      wakeLock?.acquire(30L * 60L * 1000L)
    } catch (e: Exception) {
      Log.w(TAG, "WakeLock renewal failed", e)
    }
  }

  private fun postBatteryAutoStopNotice(percent: Int) {
    runCatching {
      val openIntent =
        Intent(this, MainActivity::class.java).apply {
          flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
      val openPendingIntent =
        PendingIntent.getActivity(
          this,
          2,
          openIntent,
          PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
      val notice =
        NotificationCompat.Builder(this, CHANNEL_ID)
          .setSmallIcon(R.drawable.ic_launcher_foreground)
          .setContentTitle(getString(R.string.app_name))
          .setContentText("Server stopped automatically at $percent% battery.")
          .setAutoCancel(true)
          .setContentIntent(openPendingIntent)
          .build()
      val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
      nm.notify(NOTIFICATION_ID + 1, notice)
    }
  }

  private fun scheduleNetworkRefresh() {
    mainHandler.post {
      if (engine?.isActive() == true) {
        refreshNetworkAndNotification()
      }
    }
  }

  private fun refreshNetworkAndNotification() {
    val current = ServerRuntimeBus.state.value
    val useHttps = current.httpsActive
    val activePort =
      if (current.status == ServerStatus.RUNNING) current.port
      else if (useHttps) prefs.getHttpsPort()
      else prefs.getPort()
    val scheme = if (useHttps) "https" else "http"
    val bindIp = current.bindIp
    val ips = NetworkUtils.getLocalIpv4Addresses(this)
    val primaryIp = resolveDisplayIp(bindIp, ips)
    applyPowerAndWifiLocks()
    updateNotification("Serving at $scheme://$primaryIp:$activePort")
    ServerRuntimeBus.update {
      it.copy(
        status = ServerStatus.RUNNING,
        port = activePort,
        bindIp = bindIp,
        ipAddresses = ips,
        primaryIp = primaryIp,
        httpsActive = useHttps,
      )
    }
  }

  private fun resolveDisplayIp(bindIp: String, discoveredIps: List<String>): String {
    if (bindIp != ServerPreferences.BIND_ALL_INTERFACES && bindIp.isNotBlank()) {
      return bindIp
    }
    return discoveredIps.firstOrNull() ?: "127.0.0.1"
  }

  private fun stopServerAndSelf(userStopped: Boolean) {
    unregisterScreenStateWatcher()
    unregisterShakeDetector()
    unregisterBatteryWatcher()
    unregisterNetworkWatcher()
    stopEngine()
    releaseLocks()
    ServerRuntimeBus.update {
      it.copy(
        status = ServerStatus.STOPPED,
        startedAtElapsedMs = 0L,
        wakeLockHeld = false,
        wifiLockHeld = false,
        screenWakeLockHeld = false,
        activeConnections = 0,
        errorMessage = null,
        stoppedByUser = userStopped,
      )
    }
    stopForeground(STOP_FOREGROUND_REMOVE)
    stopSelf()
  }

  @Suppress("DEPRECATION")
  private fun applyPowerAndWifiLocks() {
    // Keep CPU awake whenever explicitly requested OR shake-to-open FSI needs always-on listening.
    val wantWake = prefs.isKeepCpuAwakeEnabled() || prefs.isShakeToOpenHubEnabled()
    val wantWifi = prefs.isKeepWifiHighPerfEnabled()
    val wantScreenAwake = prefs.isKeepScreenAwakeEnabled()

    try {
      if (wantWake) {
        if (wakeLock == null) {
          val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
          wakeLock =
            pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "LANFileBox::ServerCpuLock").apply {
              setReferenceCounted(false)
            }
        }
        wakeLock?.acquire(30L * 60L * 1000L)
      } else {
        if (wakeLock?.isHeld == true) {
          wakeLock?.release()
        }
      }
    } catch (e: Exception) {
      Log.w(TAG, "WakeLock update failed", e)
    }

    try {
      if (wantScreenAwake) {
        if (screenWakeLock == null) {
          val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
          screenWakeLock =
            pm.newWakeLock(
              PowerManager.SCREEN_DIM_WAKE_LOCK or PowerManager.ON_AFTER_RELEASE,
              "LANFileBox::ScreenAwakeLock",
            ).apply { setReferenceCounted(false) }
        }
        screenWakeLock?.acquire(30L * 60L * 1000L)
      } else {
        if (screenWakeLock?.isHeld == true) {
          screenWakeLock?.release()
        }
      }
    } catch (e: Exception) {
      Log.w(TAG, "ScreenWakeLock update failed", e)
    }

    try {
      if (wantWifi) {
        if (wifiLock == null) {
          val wm = applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
          val mode =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
              WifiManager.WIFI_MODE_FULL_LOW_LATENCY
            } else {
              WifiManager.WIFI_MODE_FULL_HIGH_PERF
            }
          wifiLock =
            wm.createWifiLock(mode, "LANFileBox::ServerWifiLock").apply {
              setReferenceCounted(false)
            }
        }
        if (wifiLock?.isHeld == false) {
          wifiLock?.acquire()
        }
      } else {
        if (wifiLock?.isHeld == true) {
          wifiLock?.release()
        }
      }
    } catch (e: Exception) {
      Log.w(TAG, "WifiLock update failed", e)
    }

    ServerRuntimeBus.update {
      it.copy(
        wakeLockHeld = wakeLock?.isHeld == true,
        wifiLockHeld = wifiLock?.isHeld == true,
        screenWakeLockHeld = screenWakeLock?.isHeld == true,
      )
    }
  }

  private fun releaseLocks() {
    try {
      if (wakeLock?.isHeld == true) {
        wakeLock?.release()
      }
    } catch (_: Exception) {}
    wakeLock = null

    try {
      if (screenWakeLock?.isHeld == true) {
        screenWakeLock?.release()
      }
    } catch (_: Exception) {}
    screenWakeLock = null

    try {
      if (wifiLock?.isHeld == true) {
        wifiLock?.release()
      }
    } catch (_: Exception) {}
    wifiLock = null
  }

  private fun startForegroundWithNotice(notification: Notification) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
      startForeground(
        NOTIFICATION_ID,
        notification,
        ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
      )
    } else {
      startForeground(NOTIFICATION_ID, notification)
    }
  }

  private fun maybePostTransferNotification(force: Boolean) {
    val active = ServerRuntimeBus.state.value.activeTransfers
    val now = SystemClock.elapsedRealtime()
    if (!force && active.isNotEmpty() && now - lastTransferNotifMs < 900L) return
    if (active.isEmpty() && !lastTransferNotifHadActive) return
    lastTransferNotifMs = now
    lastTransferNotifHadActive = active.isNotEmpty()
    val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
    val text =
      if (active.isEmpty()) {
        currentNotifText
      } else {
        val top = active.first()
        val arrow = if (top.direction.equals("upload", ignoreCase = true)) "↑" else "↓"
        val pct = if (top.totalBytes > 0L) " ${top.progressPercent}%" else ""
        val more = if (active.size > 1) " (+${active.size - 1})" else ""
        "$arrow ${top.fileName}$pct • ${DeviceStats.formatRateBytes(top.speedBytesPerSec)}$more"
      }
    runCatching { nm.notify(NOTIFICATION_ID, buildNotification(text, persistBaseText = false)) }
  }

  private fun updateNotification(contentText: String) {
    currentNotifText = contentText
    val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    nm.notify(NOTIFICATION_ID, buildNotification(contentText))
  }

  private fun buildNotification(contentText: String, persistBaseText: Boolean = true): Notification {
    if (persistBaseText) {
      currentNotifText = contentText
    }
    val openIntent =
      Intent(this, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
      }
    val openPendingIntent =
      PendingIntent.getActivity(
        this,
        0,
        openIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

    val hubIntent =
      Intent(this, ServerHubActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
      }
    val hubPendingIntent =
      PendingIntent.getActivity(
        this,
        3,
        hubIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

    val shakeEnabled = prefs.isShakeToOpenHubEnabled()
    val toggleShakeIntent =
      Intent(this, HttpFileServerService::class.java).apply { action = ACTION_TOGGLE_SHAKE }
    val toggleShakePendingIntent =
      PendingIntent.getService(
        this,
        4,
        toggleShakeIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

    val snoozeIntent =
      Intent(this, HttpFileServerService::class.java).apply { action = ACTION_SNOOZE_HUB_10M }
    val snoozePendingIntent =
      PendingIntent.getService(
        this,
        5,
        snoozeIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

    val stopIntent = Intent(this, HttpFileServerService::class.java).apply { action = ACTION_STOP }
    val stopPendingIntent =
      PendingIntent.getService(
        this,
        1,
        stopIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

    val nowMs = System.currentTimeMillis()
    val snoozeEnabled = FsiScheduler.isSnoozeEnabled(applicationContext)
    val snoozedUntil = FsiScheduler.getSnoozedUntilMs(applicationContext)
    val snoozeNote =
      if (snoozeEnabled && snoozedUntil > nowMs) {
        val remMin = ((snoozedUntil - nowMs) + 59_999L) / 60_000L
        " • Snoozed ${remMin}m"
      } else {
        ""
      }
    val shakeNote = if (shakeEnabled) "Shake ON" else "Shake OFF"
    val fullStatusLine = "$contentText • $shakeNote$snoozeNote"

    val builder =
      NotificationCompat.Builder(this, CHANNEL_ID)
        .setSmallIcon(R.drawable.ic_launcher_foreground)
        .setContentTitle(getString(R.string.app_name))
        .setContentText(fullStatusLine)
        .setStyle(NotificationCompat.BigTextStyle().bigText(fullStatusLine))
        .setOngoing(true)
        .setOnlyAlertOnce(true)
        .setContentIntent(openPendingIntent)
        .addAction(0, getString(R.string.notif_action_open_hub), hubPendingIntent)
        .addAction(
          0,
          getString(
            if (shakeEnabled) R.string.notif_action_pause_shake
            else R.string.notif_action_resume_shake
          ),
          toggleShakePendingIntent,
        )
    if (snoozeEnabled) {
      builder.addAction(0, getString(R.string.notif_action_snooze_10m), snoozePendingIntent)
    }
    return builder
      .addAction(
        android.R.drawable.ic_media_pause,
        getString(R.string.action_stop_server),
        stopPendingIntent,
      )
      .build()
  }

  private fun createNotificationChannel() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val channel =
        NotificationChannel(
            CHANNEL_ID,
            getString(R.string.notification_channel_name),
            NotificationManager.IMPORTANCE_LOW,
          )
          .apply { description = getString(R.string.notification_channel_desc) }
      val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
      nm.createNotificationChannel(channel)
    }
  }
}
