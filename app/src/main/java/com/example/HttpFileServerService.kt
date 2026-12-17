package com.example

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkRequest
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.lanfilebox.FileServerEngine
import com.example.lanfilebox.HostAudioManager
import com.example.lanfilebox.HostUtilitiesManager
import com.example.lanfilebox.StorageOperations
import com.example.lanfilebox.WebUiTemplate
import java.io.File
import java.util.concurrent.atomic.AtomicLong

class HttpFileServerService : Service() {

  companion object {
    private const val TAG = "HttpFileServerService"
    private const val CHANNEL_ID = "lan_filebox_server_channel"
    private const val NOTIFICATION_ID = 4080

    const val ACTION_START = "com.example.action.START_SERVER"
    const val ACTION_STOP = "com.example.action.STOP_SERVER"
    const val ACTION_RESTART = "com.example.action.RESTART_SERVER"
    const val ACTION_UPDATE_LOCKS = "com.example.action.UPDATE_LOCKS"
    const val EXTRA_STARTED_FROM_BOOT = "extra_started_from_boot"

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
  }

  private lateinit var prefs: ServerPreferences
  private lateinit var statsProvider: DeviceStatsProvider
  private val mainHandler = Handler(Looper.getMainLooper())
  private var engine: FileServerEngine? = null
  private val requestsHandled = AtomicLong(0L)

  private var wakeLock: PowerManager.WakeLock? = null
  private var wifiLock: WifiManager.WifiLock? = null
  private var networkCallback: ConnectivityManager.NetworkCallback? = null

  override fun onCreate() {
    super.onCreate()
    prefs = ServerPreferences(this)
    statsProvider = DeviceStatsProvider(this)
    createNotificationChannel()
    HostUtilitiesManager.init(this)
  }

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    val fromBoot = intent?.getBooleanExtra(EXTRA_STARTED_FROM_BOOT, false) == true
    when (intent?.action) {
      ACTION_STOP -> {
        stopServerAndSelf(userStopped = true)
        return START_NOT_STICKY
      }
      ACTION_RESTART -> {
        startForegroundWithNotice(buildNotification("Restarting HTTP server…"))
        stopEngine()
        startEngine("Restarted", fallbackToAllOnBindFailure = false)
      }
      ACTION_UPDATE_LOCKS -> {
        if (engine?.isActive() == true) {
          applyPowerAndWifiLocks()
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
          startEngine(trigger, fallbackToAllOnBindFailure = fromBoot || intent?.action == null)
        } else {
          refreshNetworkAndNotification()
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
    unregisterNetworkWatcher()
    stopEngine()
    HostAudioManager.release()
    HostUtilitiesManager.release()
    releaseLocks()
    ServerRuntimeBus.update {
      it.copy(
        status = ServerStatus.STOPPED,
        wakeLockHeld = false,
        wifiLockHeld = false,
      )
    }
    super.onDestroy()
  }

  override fun onBind(intent: Intent?): IBinder? = null

  private fun stopEngine() {
    engine?.stop()
    engine = null
  }

  private fun startEngine(triggerLabel: String, fallbackToAllOnBindFailure: Boolean) {
    stopEngine()
    val rootDir = prefs.getRootDirectory()
    val port = prefs.getPort()
    val configuredBindIp = prefs.getBindIp()
    val ips = NetworkUtils.getLocalIpv4Addresses(this)
    val initialPrimaryIp = resolveDisplayIp(configuredBindIp, ips)

    ServerRuntimeBus.update {
      it.copy(
        status = ServerStatus.STARTING,
        port = port,
        bindIp = configuredBindIp,
        ipAddresses = ips,
        primaryIp = initialPrimaryIp,
        lastStartTrigger = triggerLabel,
        errorMessage = null,
        stoppedByUser = false,
      )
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
          val stats = statsProvider.getStats(rootDir)
          """{"batteryPercent":${stats.batteryPercent},"isCharging":${stats.isCharging},"usedBytes":${stats.usedBytes},"freeBytes":${stats.freeBytes},"totalBytes":${stats.totalBytes},"usedPercent":${stats.usedPercent}}"""
        },
        onDeletePost = { relPath ->
          val target = resolveSafeTarget(rootDir, relPath)
          StorageOperations.deleteTarget(rootDir, target)
        },
        onUploadPost = { relPath, rawBodyStream, contentTypeHeader, contentLength ->
          val targetDir = resolveSafeTarget(rootDir, relPath)
          if (targetDir == null) {
            403 to """{"ok":false,"error":"Path outside allowed root directory"}"""
          } else {
            StorageOperations.handleMultipartUpload(
              rootDir = rootDir,
              initialTargetDir = targetDir,
              resolveSafe = { path -> resolveSafeTarget(rootDir, path) },
              stagingDir = cacheDir,
              rawBodyStream = rawBodyStream,
              contentTypeHeader = contentTypeHeader,
              contentLength = contentLength,
            )
          }
        },
        bindAddress = targetBindIp,
        onRequestHandled = { summary ->
          if (summary != "GET /api/audio/status" && summary != "GET /api/host/status") {
            val count = requestsHandled.incrementAndGet()
            ServerRuntimeBus.update {
              it.copy(requestsHandled = count, lastActivity = summary)
            }
          }
        },
        onAudioApi = { method, path, queryParams, bodyParams ->
          handleAudioApi(rootDir, method, path, queryParams, bodyParams)
        },
        onHostApi = { method, path, queryParams, bodyParams ->
          handleHostApi(rootDir, method, path, queryParams, bodyParams)
        },
      )
    }

    var effectiveBindIp = configuredBindIp
    var candidateEngine = createEngineForBindIp(effectiveBindIp)
    try {
      candidateEngine.start()
    } catch (firstEx: Exception) {
      candidateEngine.stop()
      if (fallbackToAllOnBindFailure && configuredBindIp != ServerPreferences.BIND_ALL_INTERFACES) {
        Log.w(TAG, "Bind to $configuredBindIp:$port failed on boot; falling back to 0.0.0.0", firstEx)
        effectiveBindIp = ServerPreferences.BIND_ALL_INTERFACES
        candidateEngine = createEngineForBindIp(effectiveBindIp)
        try {
          candidateEngine.start()
        } catch (secondEx: Exception) {
          candidateEngine.stop()
          handleStartFailure(effectiveBindIp, port, ips, initialPrimaryIp, triggerLabel, secondEx)
          return
        }
      } else {
        handleStartFailure(configuredBindIp, port, ips, initialPrimaryIp, triggerLabel, firstEx)
        return
      }
    }

    engine = candidateEngine
    val activePrimaryIp = resolveDisplayIp(effectiveBindIp, ips)
    applyPowerAndWifiLocks()
    registerNetworkWatcher()
    val url = "http://$activePrimaryIp:$port"
    updateNotification("Serving at $url")
    ServerRuntimeBus.update {
      it.copy(
        status = ServerStatus.RUNNING,
        port = port,
        bindIp = effectiveBindIp,
        ipAddresses = ips,
        primaryIp = activePrimaryIp,
        lastStartTrigger = triggerLabel,
        errorMessage = null,
        stoppedByUser = false,
      )
    }
  }

  private fun handleStartFailure(
    bindIp: String,
    port: Int,
    ips: List<String>,
    primaryIp: String,
    triggerLabel: String,
    e: Exception,
  ) {
    engine = null
    unregisterNetworkWatcher()
    Log.e(TAG, "Failed to bind $bindIp:$port", e)
    releaseLocks()
    val message = "Cannot bind $bindIp:$port (${e.message ?: "address or port unavailable"})"
    ServerRuntimeBus.update {
      it.copy(
        status = ServerStatus.ERROR,
        port = port,
        bindIp = bindIp,
        ipAddresses = ips,
        primaryIp = primaryIp,
        lastStartTrigger = triggerLabel,
        errorMessage = message,
        wakeLockHeld = false,
        wifiLockHeld = false,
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
      else -> {
        404 to """{"ok":false,"error":"Unknown host utility endpoint"}"""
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

  private fun scheduleNetworkRefresh() {
    mainHandler.post {
      if (engine?.isActive() == true) {
        refreshNetworkAndNotification()
      }
    }
  }

  private fun refreshNetworkAndNotification() {
    val port = prefs.getPort()
    val bindIp = ServerRuntimeBus.state.value.bindIp
    val ips = NetworkUtils.getLocalIpv4Addresses(this)
    val primaryIp = resolveDisplayIp(bindIp, ips)
    applyPowerAndWifiLocks()
    updateNotification("Serving at http://$primaryIp:$port")
    ServerRuntimeBus.update {
      it.copy(
        status = ServerStatus.RUNNING,
        port = port,
        bindIp = bindIp,
        ipAddresses = ips,
        primaryIp = primaryIp,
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
    unregisterNetworkWatcher()
    stopEngine()
    releaseLocks()
    ServerRuntimeBus.update {
      it.copy(
        status = ServerStatus.STOPPED,
        wakeLockHeld = false,
        wifiLockHeld = false,
        errorMessage = null,
        stoppedByUser = userStopped,
      )
    }
    stopForeground(STOP_FOREGROUND_REMOVE)
    stopSelf()
  }

  @Suppress("DEPRECATION")
  private fun applyPowerAndWifiLocks() {
    val wantWake = prefs.isKeepCpuAwakeEnabled()
    val wantWifi = prefs.isKeepWifiHighPerfEnabled()

    try {
      if (wantWake) {
        if (wakeLock == null) {
          val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
          wakeLock =
            pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "LANFileBox::ServerCpuLock").apply {
              setReferenceCounted(false)
            }
        }
        if (wakeLock?.isHeld == false) {
          wakeLock?.acquire()
        }
      } else {
        if (wakeLock?.isHeld == true) {
          wakeLock?.release()
        }
      }
    } catch (e: Exception) {
      Log.w(TAG, "WakeLock update failed", e)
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

  private fun updateNotification(contentText: String) {
    val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    nm.notify(NOTIFICATION_ID, buildNotification(contentText))
  }

  private fun buildNotification(contentText: String): Notification {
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

    val stopIntent = Intent(this, HttpFileServerService::class.java).apply { action = ACTION_STOP }
    val stopPendingIntent =
      PendingIntent.getService(
        this,
        1,
        stopIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

    return NotificationCompat.Builder(this, CHANNEL_ID)
      .setSmallIcon(R.drawable.ic_launcher_foreground)
      .setContentTitle(getString(R.string.app_name))
      .setContentText(contentText)
      .setOngoing(true)
      .setOnlyAlertOnce(true)
      .setContentIntent(openPendingIntent)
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
