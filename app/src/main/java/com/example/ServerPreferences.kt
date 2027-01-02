package com.example

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import android.os.SystemClock
import androidx.core.content.ContextCompat
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class ServerStatus {
  STOPPED,
  STARTING,
  RUNNING,
  ERROR,
}

data class RequestLogEntry(
  val time: String,
  val method: String,
  val path: String,
  val statusCode: Int,
  val bytes: Long,
)

data class ConnectedClientEntry(
  val ip: String,
  val deviceLabel: String,
  val firstSeenMs: Long,
  val lastSeenMs: Long,
  val lastPath: String,
  val requestCount: Long,
  val bytesServed: Long,
  val isLoopback: Boolean,
) {
  fun isActiveAt(nowMs: Long, windowMs: Long = ServerRuntimeBus.ACTIVE_CLIENT_WINDOW_MS): Boolean {
    return (nowMs - lastSeenMs) in 0L..windowMs
  }
}

data class ActiveTransferEntry(
  val id: String,
  val direction: String,
  val fileName: String,
  val clientIp: String,
  val bytesTransferred: Long,
  val totalBytes: Long,
  val startedAtMs: Long,
  val updatedAtMs: Long,
) {
  val progressPercent: Int
    get() =
      if (totalBytes > 0L) ((bytesTransferred * 100L) / totalBytes).toInt().coerceIn(0, 100)
      else 0

  val speedBytesPerSec: Long
    get() {
      val elapsedMs = (updatedAtMs - startedAtMs).coerceAtLeast(250L)
      return (bytesTransferred * 1000L) / elapsedMs
    }
}

data class ServerRuntimeState(
  val status: ServerStatus = ServerStatus.STOPPED,
  val port: Int = ServerPreferences.DEFAULT_PORT,
  val bindIp: String = ServerPreferences.BIND_ALL_INTERFACES,
  val ipAddresses: List<String> = emptyList(),
  val primaryIp: String = "0.0.0.0",
  val requestsHandled: Long = 0L,
  val bytesServed: Long = 0L,
  val startedAtElapsedMs: Long = 0L,
  val recentRequests: List<RequestLogEntry> = emptyList(),
  val lastActivity: String? = null,
  val lastStartTrigger: String = "Not started",
  val errorMessage: String? = null,
  val wakeLockHeld: Boolean = false,
  val wifiLockHeld: Boolean = false,
  val screenWakeLockHeld: Boolean = false,
  val stoppedByUser: Boolean = false,
  val httpsActive: Boolean = false,
  val activeConnections: Int = 0,
  val clientHistory: List<ConnectedClientEntry> = emptyList(),
  val activeTransfers: List<ActiveTransferEntry> = emptyList(),
  val configuredBindIp: String = ServerPreferences.BIND_ALL_INTERFACES,
  val wildcardFallbackActive: Boolean = false,
  val rejectedConnections: Long = 0L,
  val timedOutConnections: Long = 0L,
) {
  val urlScheme: String
    get() = if (httpsActive) "https" else "http"

  val primaryUrl: String
    get() = "$urlScheme://$primaryIp:$port"

  val isWildcardBind: Boolean
    get() = bindIp.isBlank() || bindIp == ServerPreferences.BIND_ALL_INTERFACES

  val isLanReachable: Boolean
    get() =
      status == ServerStatus.RUNNING &&
        (isWildcardBind || (primaryIp.isNotBlank() && primaryIp != "127.0.0.1"))

  fun activeLanClientCount(nowMs: Long = System.currentTimeMillis()): Int {
    return clientHistory.count { !it.isLoopback && it.isActiveAt(nowMs) }
  }

  fun currentUptimeMs(nowElapsedMs: Long = SystemClock.elapsedRealtime()): Long {
    return if (status == ServerStatus.RUNNING && startedAtElapsedMs > 0L) {
      (nowElapsedMs - startedAtElapsedMs).coerceAtLeast(0L)
    } else {
      0L
    }
  }
}

object ServerRuntimeBus {
  private const val MAX_REQUEST_LOG = 25
  const val MAX_CLIENT_HISTORY = 40
  const val ACTIVE_CLIENT_WINDOW_MS = 5 * 60_000L

  private val _state = MutableStateFlow(ServerRuntimeState())
  val state: StateFlow<ServerRuntimeState> = _state.asStateFlow()

  fun update(transform: (ServerRuntimeState) -> ServerRuntimeState) {
    _state.update(transform)
  }

  fun setActiveConnections(count: Int) {
    val safeCount = count.coerceAtLeast(0)
    _state.update { it.copy(activeConnections = safeCount) }
  }

  fun startTransfer(
    id: String,
    direction: String,
    fileName: String,
    clientIp: String,
    totalBytes: Long,
    nowMs: Long = System.currentTimeMillis(),
  ) {
    val normIp = normalizeClientIp(clientIp)
    val entry = ActiveTransferEntry(
      id = id,
      direction = direction,
      fileName = fileName.ifBlank { "transfer" },
      clientIp = normIp,
      bytesTransferred = 0L,
      totalBytes = totalBytes.coerceAtLeast(0L),
      startedAtMs = nowMs,
      updatedAtMs = nowMs,
    )
    _state.update { prev ->
      val pruned = prev.activeTransfers.filterNot { it.id == id || (nowMs - it.updatedAtMs) > 45_000L }
      prev.copy(activeTransfers = (listOf(entry) + pruned).take(12))
    }
  }

  fun updateTransfer(
    id: String,
    bytesTransferred: Long,
    totalBytes: Long? = null,
    fileName: String? = null,
    nowMs: Long = System.currentTimeMillis(),
  ) {
    _state.update { prev ->
      val updated = prev.activeTransfers.map { item ->
        if (item.id == id) {
          item.copy(
            fileName = fileName?.takeIf { it.isNotBlank() } ?: item.fileName,
            bytesTransferred = bytesTransferred.coerceAtLeast(0L),
            totalBytes = totalBytes?.coerceAtLeast(0L) ?: item.totalBytes,
            updatedAtMs = nowMs,
          )
        } else {
          item
        }
      }
      prev.copy(activeTransfers = updated)
    }
  }

  fun finishTransfer(id: String) {
    _state.update { prev ->
      prev.copy(activeTransfers = prev.activeTransfers.filterNot { it.id == id })
    }
  }

  fun clearClientHistory() {
    _state.update { it.copy(clientHistory = emptyList()) }
  }

  fun normalizeClientIp(rawIp: String?): String {
    val trimmed = rawIp?.trim().orEmpty()
    if (trimmed.isEmpty()) return "unknown"
    return when {
      trimmed.startsWith("::ffff:", ignoreCase = true) -> trimmed.substring(7)
      trimmed == "::1" || trimmed == "0:0:0:0:0:0:0:1" -> "127.0.0.1"
      else -> trimmed
    }
  }

  fun isLoopbackIp(ip: String): Boolean {
    return ip == "127.0.0.1" || ip == "::1" || ip == "localhost"
  }

  fun parseDeviceLabel(userAgent: String?): String {
    val ua = userAgent?.trim().orEmpty()
    if (ua.isEmpty()) return "LAN Client"
    val lower = ua.lowercase(Locale.ROOT)
    val os =
      when {
        "ipad" in lower -> "iPad"
        "iphone" in lower -> "iPhone"
        "android" in lower -> "Android"
        "windows" in lower -> "Windows"
        "mac os x" in lower || "macintosh" in lower -> "macOS"
        "cros" in lower -> "ChromeOS"
        "linux" in lower -> "Linux"
        else -> ""
      }
    val browser =
      when {
        "edg/" in lower || "edge/" in lower -> "Edge"
        "opr/" in lower || "opera" in lower -> "Opera"
        "chrome/" in lower && "edg/" !in lower -> "Chrome"
        "firefox/" in lower -> "Firefox"
        "safari/" in lower && "chrome/" !in lower -> "Safari"
        "curl/" in lower -> "curl"
        "wget/" in lower -> "wget"
        else -> ""
      }
    return when {
      browser.isNotEmpty() && os.isNotEmpty() -> "$browser on $os"
      browser.isNotEmpty() -> browser
      os.isNotEmpty() -> os
      else -> ua.take(28)
    }
  }

  fun recordRequest(
    method: String,
    path: String,
    statusCode: Int,
    bytesSent: Long,
    clientIp: String? = null,
    userAgent: String? = null,
    nowMs: Long = System.currentTimeMillis(),
  ) {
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
    val safeBytes = bytesSent.coerceAtLeast(0L)
    val stamp = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date(nowMs))
    val normalizedIp = clientIp?.let { normalizeClientIp(it) }?.takeIf { it != "unknown" }
    val deviceLabel = if (normalizedIp != null) parseDeviceLabel(userAgent) else ""

    _state.update { prev ->
      val nextBytes = prev.bytesServed + safeBytes
      val updatedClients =
        if (normalizedIp != null && !isPolling) {
          val existing = prev.clientHistory.firstOrNull { it.ip == normalizedIp }
          if (existing == null && !isLoopbackIp(normalizedIp)) {
            com.example.lanfilebox.AudioFeedbackManager.onClientConnected(null, normalizedIp)
          }
          val entry =
            if (existing != null) {
              existing.copy(
                deviceLabel =
                  if (userAgent.isNullOrBlank()) existing.deviceLabel else deviceLabel,
                lastSeenMs = nowMs,
                lastPath = path.take(80),
                requestCount = existing.requestCount + 1L,
                bytesServed = existing.bytesServed + safeBytes,
              )
            } else {
              ConnectedClientEntry(
                ip = normalizedIp,
                deviceLabel = deviceLabel,
                firstSeenMs = nowMs,
                lastSeenMs = nowMs,
                lastPath = path.take(80),
                requestCount = 1L,
                bytesServed = safeBytes,
                isLoopback = isLoopbackIp(normalizedIp),
              )
            }
          (listOf(entry) + prev.clientHistory.filterNot { it.ip == normalizedIp })
            .take(MAX_CLIENT_HISTORY)
        } else {
          prev.clientHistory
        }

      if (isPolling) {
        prev.copy(bytesServed = nextBytes, clientHistory = updatedClients)
      } else {
        val summary = "$method $path"
        val entry =
          RequestLogEntry(
            time = stamp,
            method = method,
            path = path,
            statusCode = statusCode,
            bytes = safeBytes,
          )
        val updatedLog =
          (listOf(entry) + prev.recentRequests).take(MAX_REQUEST_LOG)
        prev.copy(
          requestsHandled = prev.requestsHandled + 1L,
          bytesServed = nextBytes,
          lastActivity = summary,
          recentRequests = updatedLog,
          clientHistory = updatedClients,
        )
      }
    }
  }
}

data class ServerSettings(
  val port: Int = ServerPreferences.DEFAULT_PORT,
  val bindIp: String = ServerPreferences.BIND_ALL_INTERFACES,
  val allowWildcardBindFallback: Boolean = false,
  val rootPath: String = ServerPreferences.defaultRootDirectory().absolutePath,
  val startOnBoot: Boolean = true,
  val announceServerAddress: Boolean = true,
  val keepCpuAwake: Boolean = true,
  val keepWifiHighPerf: Boolean = true,
  val keepScreenAwake: Boolean = false,
  val pinLockEnabled: Boolean = false,
  val pinConfigured: Boolean = false,
  val lowBatteryThresholdPercent: Int = ServerPreferences.LOW_BATTERY_OFF,
  val lowBatteryAction: String = ServerPreferences.ACTION_STOP_SERVER,
  val geminiEnabled: Boolean = false,
  val onboardingCompleted: Boolean = false,
  val lastBootStart: String = "",
  val httpsEnabled: Boolean = false,
  val httpsPort: Int = ServerPreferences.DEFAULT_HTTPS_PORT,
  val tlsMode: String = ServerPreferences.TLS_MODE_AUTO,
  val tlsValidityDays: Int = ServerPreferences.DEFAULT_TLS_VALIDITY_DAYS,
  val shakeToOpenHub: Boolean = true,
  val shakeSensitivity: Int = ServerPreferences.DEFAULT_SHAKE_SENSITIVITY,
  val wakeHubOnScreenOn: Boolean = true,
  val guestPinConfigured: Boolean = false,
  val guestModeEnabled: Boolean = false,
  val publicGuestReadOnly: Boolean = false,
  val trustedWifiAutoEnabled: Boolean = false,
  val trustedWifiSsids: Set<String> = emptySet(),
  val autoStopOnUntrustedWifi: Boolean = false,
  val launchHubAsPrimary: Boolean = true,
  val biometricUnlockEnabled: Boolean = true,
  val hubThemePreset: String = "modern_slate",
  val accentColorHex: String? = null,
  val recycleBinEnabled: Boolean = false,
  val recycleBinRetentionDays: Int = ServerPreferences.DEFAULT_RECYCLE_BIN_RETENTION_DAYS,
)

class ServerPreferences(context: Context) {
  private val appContext = context.applicationContext
  private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

  fun load(): ServerSettings {
    return ServerSettings(
      port = getPort(),
      bindIp = getBindIp(),
      allowWildcardBindFallback = isAllowWildcardBindFallbackEnabled(),
      rootPath = getRootDirectory().absolutePath,
      startOnBoot = isStartOnBootEnabled(),
      announceServerAddress = isAnnounceServerAddressEnabled(),
      keepCpuAwake = isKeepCpuAwakeEnabled(),
      keepWifiHighPerf = isKeepWifiHighPerfEnabled(),
      keepScreenAwake = isKeepScreenAwakeEnabled(),
      pinLockEnabled = isPinLockEnabled(),
      pinConfigured = isPinConfigured(),
      lowBatteryThresholdPercent = getLowBatteryThresholdPercent(),
      lowBatteryAction = getLowBatteryAction(),
      geminiEnabled = isGeminiEnabled(),
      onboardingCompleted = isOnboardingCompleted(),
      lastBootStart = getLastBootStart(),
      httpsEnabled = isHttpsEnabled(),
      httpsPort = getHttpsPort(),
      tlsMode = getTlsMode(),
      tlsValidityDays = getTlsValidityDays(),
      shakeToOpenHub = isShakeToOpenHubEnabled(),
      shakeSensitivity = getShakeSensitivity(),
      wakeHubOnScreenOn = isWakeHubOnScreenOnEnabled(),
      guestPinConfigured = isGuestPinConfigured(),
      guestModeEnabled = isGuestModeEnabled(),
      publicGuestReadOnly = isPublicGuestReadOnlyEnabled(),
      trustedWifiAutoEnabled = isTrustedWifiAutoEnabled(),
      trustedWifiSsids = getTrustedWifiSsids(),
      autoStopOnUntrustedWifi = isAutoStopOnUntrustedWifiEnabled(),
      launchHubAsPrimary = isHubPrimaryLaunchEnabled(),
      biometricUnlockEnabled = isBiometricUnlockEnabled(),
      hubThemePreset = getHubThemePreset(),
      accentColorHex = getAccentColorHex(),
      recycleBinEnabled = isRecycleBinEnabled(),
      recycleBinRetentionDays = getRecycleBinRetentionDays(),
    )
  }

  fun getHubThemePreset(): String {
    return prefs.getString(KEY_HUB_THEME_PRESET, "modern_slate") ?: "modern_slate"
  }

  fun setHubThemePreset(preset: String) {
    prefs.edit().putString(KEY_HUB_THEME_PRESET, preset).apply()
  }

  fun getAccentColorHex(): String? {
    val raw = prefs.getString(KEY_ACCENT_COLOR_HEX, null)
    return com.example.lanfilebox.AccentColorEngine.normalizeHex(raw)
  }

  fun setAccentColorHex(rawHex: String?) {
    val normalized = com.example.lanfilebox.AccentColorEngine.normalizeHex(rawHex)
    val editor = prefs.edit()
    if (normalized != null) {
      editor.putString(KEY_ACCENT_COLOR_HEX, normalized)
    } else {
      editor.remove(KEY_ACCENT_COLOR_HEX)
    }
    editor.apply()
    com.example.lanfilebox.AccentColorBus.update(normalized)
  }

  fun hasSeenIntroPaywall(): Boolean = prefs.getBoolean(KEY_INTRO_PAYWALL_SHOWN, false)

  fun markPaywallPromptShown(nowMs: Long = System.currentTimeMillis()) {
    prefs.edit()
      .putBoolean(KEY_INTRO_PAYWALL_SHOWN, true)
      .putLong(KEY_LAST_PAYWALL_PROMPT_MS, nowMs)
      .apply()
  }

  /**
   * Returns true on the very first launch (with intro benefits) or occasionally
   * (every 4th launch after at least 24 hours) for non-Pro users.
   */
  fun recordLaunchAndShouldShowPaywall(
    isPro: Boolean,
    nowMs: Long = System.currentTimeMillis(),
  ): Boolean {
    if (isPro) return false
    val launches = prefs.getInt(KEY_APP_LAUNCH_COUNT_FOR_PAYWALL, 0) + 1
    prefs.edit().putInt(KEY_APP_LAUNCH_COUNT_FOR_PAYWALL, launches).apply()
    if (!hasSeenIntroPaywall()) {
      markPaywallPromptShown(nowMs)
      return true
    }
    val lastShownMs = prefs.getLong(KEY_LAST_PAYWALL_PROMPT_MS, 0L)
    val dayMs = 24L * 60L * 60L * 1000L
    val shouldShow = (nowMs - lastShownMs) >= dayMs && (launches % 4 == 0)
    if (shouldShow) {
      markPaywallPromptShown(nowMs)
    }
    return shouldShow
  }

  fun getFreeCallsUsedToday(todayKey: String = currentDayKey()): Int {
    val savedDate = prefs.getString(KEY_FREE_CALLS_DATE, "")
    return if (savedDate == todayKey) prefs.getInt(KEY_FREE_CALLS_COUNT, 0) else 0
  }

  fun incrementFreeCallUsedToday(todayKey: String = currentDayKey()): Int {
    val next = getFreeCallsUsedToday(todayKey) + 1
    prefs.edit()
      .putString(KEY_FREE_CALLS_DATE, todayKey)
      .putInt(KEY_FREE_CALLS_COUNT, next)
      .apply()
    return next
  }

  private fun currentDayKey(): String {
    return java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
  }

  fun isTrialNudgeDismissed(
    expiresAtMs: Long,
    isExpiredStage: Boolean,
    nowMs: Long = System.currentTimeMillis(),
  ): Boolean {
    val savedExp = prefs.getLong(KEY_TRIAL_NUDGE_EXPIRES_MS, 0L)
    val savedStage = prefs.getBoolean(KEY_TRIAL_NUDGE_STAGE_EXPIRED, false)
    val dismissedAt = prefs.getLong(KEY_TRIAL_NUDGE_DISMISSED_AT_MS, 0L)
    if (savedExp != expiresAtMs || savedStage != isExpiredStage || dismissedAt <= 0L) return false
    val cooldownMs = if (isExpiredStage) 24L * 60L * 60L * 1000L else 12L * 60L * 60L * 1000L
    return (nowMs - dismissedAt) < cooldownMs
  }

  fun dismissTrialNudge(
    expiresAtMs: Long,
    isExpiredStage: Boolean,
    nowMs: Long = System.currentTimeMillis(),
  ) {
    prefs.edit()
      .putLong(KEY_TRIAL_NUDGE_EXPIRES_MS, expiresAtMs)
      .putBoolean(KEY_TRIAL_NUDGE_STAGE_EXPIRED, isExpiredStage)
      .putLong(KEY_TRIAL_NUDGE_DISMISSED_AT_MS, nowMs)
      .apply()
  }

  fun getAudioFeedbackSettings(): com.example.lanfilebox.AudioFeedbackSettings {
    return com.example.lanfilebox.AudioFeedbackSettings(
      enabled = prefs.getBoolean(KEY_AUDIO_FEEDBACK_ENABLED, true),
      volumePercent = prefs.getInt(KEY_AUDIO_FEEDBACK_VOLUME, 75).coerceIn(0, 100),
      uploadSoundEnabled = prefs.getBoolean(KEY_AUDIO_UPLOAD_SOUND_ENABLED, true),
      downloadSoundEnabled = prefs.getBoolean(KEY_AUDIO_DOWNLOAD_SOUND_ENABLED, true),
      connectionSoundEnabled = prefs.getBoolean(KEY_AUDIO_CONNECTION_SOUND_ENABLED, true),
      serverStatusSoundEnabled = prefs.getBoolean(KEY_AUDIO_SERVER_STATUS_SOUND_ENABLED, true),
    )
  }

  fun saveAudioFeedbackSettings(settings: com.example.lanfilebox.AudioFeedbackSettings) {
    prefs.edit()
      .putBoolean(KEY_AUDIO_FEEDBACK_ENABLED, settings.enabled)
      .putInt(KEY_AUDIO_FEEDBACK_VOLUME, settings.volumePercent.coerceIn(0, 100))
      .putBoolean(KEY_AUDIO_UPLOAD_SOUND_ENABLED, settings.uploadSoundEnabled)
      .putBoolean(KEY_AUDIO_DOWNLOAD_SOUND_ENABLED, settings.downloadSoundEnabled)
      .putBoolean(KEY_AUDIO_CONNECTION_SOUND_ENABLED, settings.connectionSoundEnabled)
      .putBoolean(KEY_AUDIO_SERVER_STATUS_SOUND_ENABLED, settings.serverStatusSoundEnabled)
      .apply()
  }

  fun getPort(): Int {
    val saved =
      if (prefs.contains(KEY_PORT)) prefs.getInt(KEY_PORT, DEFAULT_PORT)
      else prefs.getInt(LEGACY_KEY_PORT, DEFAULT_PORT)
    return if (saved in MIN_PORT..MAX_PORT) saved else DEFAULT_PORT
  }

  fun setPort(port: Int) {
    prefs.edit().putInt(KEY_PORT, port.coerceIn(MIN_PORT, MAX_PORT)).apply()
  }

  fun getBindIp(): String {
    val saved = prefs.getString(KEY_BIND_IP, BIND_ALL_INTERFACES)?.trim()
    return if (saved.isNullOrEmpty()) BIND_ALL_INTERFACES else saved
  }

  fun setBindIp(bindIp: String) {
    val normalized = bindIp.trim().ifEmpty { BIND_ALL_INTERFACES }
    prefs.edit().putString(KEY_BIND_IP, normalized).apply()
  }

  /**
   * Explicit opt-in policy: when false (default), pinning a specific interface will NEVER silently
   * broaden exposure to 0.0.0.0 if that interface disappears or fails to bind.
   */
  fun isAllowWildcardBindFallbackEnabled(): Boolean =
    prefs.getBoolean(KEY_ALLOW_WILDCARD_FALLBACK, false)

  fun setAllowWildcardBindFallbackEnabled(enabled: Boolean) {
    prefs.edit().putBoolean(KEY_ALLOW_WILDCARD_FALLBACK, enabled).apply()
  }

  fun getRootDirectory(): File {
    val saved = prefs.getString(KEY_ROOT_PATH, null)
    val candidate =
      if (!saved.isNullOrBlank()) {
        File(saved)
      } else {
        defaultRootDirectory()
      }
    if (candidate.exists() && candidate.isDirectory) return candidate
    val fallback = defaultRootDirectory()
    if (fallback.exists() && fallback.isDirectory) return fallback
    return appContext.getExternalFilesDir(null) ?: appContext.filesDir
  }

  fun setRootPath(path: String) {
    prefs.edit().putString(KEY_ROOT_PATH, path).apply()
  }

  fun isStartOnBootEnabled(): Boolean = prefs.getBoolean(KEY_START_ON_BOOT, true)

  fun setStartOnBootEnabled(enabled: Boolean) {
    prefs.edit().putBoolean(KEY_START_ON_BOOT, enabled).apply()
  }

  fun isAnnounceServerAddressEnabled(): Boolean = prefs.getBoolean(KEY_ANNOUNCE_SERVER_ADDRESS, true)

  fun setAnnounceServerAddressEnabled(enabled: Boolean) {
    prefs.edit().putBoolean(KEY_ANNOUNCE_SERVER_ADDRESS, enabled).apply()
  }

  fun isKeepCpuAwakeEnabled(): Boolean {
    return if (prefs.contains(KEY_WAKE_LOCK_ENABLED)) {
      prefs.getBoolean(KEY_WAKE_LOCK_ENABLED, true)
    } else {
      prefs.getBoolean(LEGACY_KEY_KEEP_CPU_AWAKE, true)
    }
  }

  fun setKeepCpuAwakeEnabled(enabled: Boolean) {
    prefs.edit().putBoolean(KEY_WAKE_LOCK_ENABLED, enabled).apply()
  }

  fun isKeepWifiHighPerfEnabled(): Boolean = prefs.getBoolean(KEY_KEEP_WIFI_HIGH_PERF, true)

  fun setKeepWifiHighPerfEnabled(enabled: Boolean) {
    prefs.edit().putBoolean(KEY_KEEP_WIFI_HIGH_PERF, enabled).apply()
  }

  fun isKeepScreenAwakeEnabled(): Boolean = prefs.getBoolean(KEY_KEEP_SCREEN_AWAKE, false)

  fun setKeepScreenAwakeEnabled(enabled: Boolean) {
    prefs.edit().putBoolean(KEY_KEEP_SCREEN_AWAKE, enabled).apply()
  }

  fun isShakeToOpenHubEnabled(): Boolean = prefs.getBoolean(KEY_SHAKE_TO_OPEN_HUB, true)

  fun setShakeToOpenHubEnabled(enabled: Boolean) {
    prefs.edit().putBoolean(KEY_SHAKE_TO_OPEN_HUB, enabled).apply()
  }

  fun getShakeSensitivity(): Int {
    return prefs.getInt(KEY_SHAKE_SENSITIVITY, DEFAULT_SHAKE_SENSITIVITY).coerceIn(0, 100)
  }

  fun setShakeSensitivity(sensitivity: Int) {
    prefs.edit().putInt(KEY_SHAKE_SENSITIVITY, sensitivity.coerceIn(0, 100)).apply()
  }

  fun isWakeHubOnScreenOnEnabled(): Boolean = prefs.getBoolean(KEY_WAKE_HUB_ON_SCREEN_ON, true)

  fun setWakeHubOnScreenOnEnabled(enabled: Boolean) {
    prefs.edit().putBoolean(KEY_WAKE_HUB_ON_SCREEN_ON, enabled).apply()
  }

  fun isFloatingHubEnabled(): Boolean = prefs.getBoolean(KEY_FLOATING_HUB_ENABLED, false)

  fun setFloatingHubEnabled(enabled: Boolean) {
    prefs.edit().putBoolean(KEY_FLOATING_HUB_ENABLED, enabled).apply()
  }

  fun getFloatingHubEdge(): String =
    com.example.lanfilebox.hub.FloatingHubGeometry.normalizeEdge(
      prefs.getString(KEY_FLOATING_HUB_EDGE, com.example.lanfilebox.hub.FloatingHubGeometry.EDGE_RIGHT),
    )

  fun getFloatingHubYFraction(): Float =
    prefs.getFloat(
      KEY_FLOATING_HUB_Y_FRACTION,
      com.example.lanfilebox.hub.FloatingHubGeometry.DEFAULT_Y_FRACTION,
    ).coerceIn(
      com.example.lanfilebox.hub.FloatingHubGeometry.MIN_Y_FRACTION,
      com.example.lanfilebox.hub.FloatingHubGeometry.MAX_Y_FRACTION,
    )

  fun saveFloatingHubPosition(edge: String, yFraction: Float) {
    prefs.edit()
      .putString(KEY_FLOATING_HUB_EDGE, com.example.lanfilebox.hub.FloatingHubGeometry.normalizeEdge(edge))
      .putFloat(
        KEY_FLOATING_HUB_Y_FRACTION,
        yFraction.coerceIn(
          com.example.lanfilebox.hub.FloatingHubGeometry.MIN_Y_FRACTION,
          com.example.lanfilebox.hub.FloatingHubGeometry.MAX_Y_FRACTION,
        ),
      )
      .apply()
  }

  fun isDialerPasscodeConfigured(): Boolean =
    !prefs.getString(KEY_DIALER_PASSCODE_HASH, null).isNullOrBlank()

  fun setDialerPasscode(rawPasscode: String): Boolean {
    if (!com.example.lanfilebox.hub.DialerPasscodeUtils.isValidPasscode(rawPasscode)) return false
    val digits = com.example.lanfilebox.hub.DialerPasscodeUtils.normalizeDigits(rawPasscode)
    val salt = generateRandomHex(16)
    val hash = sha256Hex("$salt:$digits")
    prefs.edit()
      .putString(KEY_DIALER_PASSCODE_SALT, salt)
      .putString(KEY_DIALER_PASSCODE_HASH, hash)
      .apply()
    return true
  }

  fun clearDialerPasscode() {
    prefs.edit()
      .remove(KEY_DIALER_PASSCODE_SALT)
      .remove(KEY_DIALER_PASSCODE_HASH)
      .apply()
  }

  fun verifyDialerPasscode(candidate: String): Boolean {
    val digits = com.example.lanfilebox.hub.DialerPasscodeUtils.normalizeDigits(candidate)
    if (digits.length < com.example.lanfilebox.hub.DialerPasscodeUtils.MIN_LENGTH) return false
    val salt = prefs.getString(KEY_DIALER_PASSCODE_SALT, null) ?: return false
    val expectedHex = prefs.getString(KEY_DIALER_PASSCODE_HASH, null) ?: return false
    val actualHex = sha256Hex("$salt:$digits")
    return java.security.MessageDigest.isEqual(
      actualHex.toByteArray(Charsets.UTF_8),
      expectedHex.toByteArray(Charsets.UTF_8),
    )
  }

  fun isDialerTriggerNumberConfigured(): Boolean =
    !prefs.getString(KEY_DIALER_TRIGGER_NUMBER_DIGITS, null).isNullOrBlank()

  fun getDialerTriggerNumberDisplay(): String =
    prefs.getString(KEY_DIALER_TRIGGER_NUMBER_DISPLAY, "") ?: ""

  fun getDialerTriggerNumberDigits(): String =
    prefs.getString(KEY_DIALER_TRIGGER_NUMBER_DIGITS, "") ?: ""

  fun setDialerTriggerNumber(rawNumber: String): Boolean {
    if (!com.example.lanfilebox.hub.DialerPasscodeUtils.isValidTriggerNumber(rawNumber)) return false
    val digits = com.example.lanfilebox.hub.DialerPasscodeUtils.normalizeDigits(rawNumber)
    val display = rawNumber.trim()
    prefs.edit()
      .putString(KEY_DIALER_TRIGGER_NUMBER_DIGITS, digits)
      .putString(KEY_DIALER_TRIGGER_NUMBER_DISPLAY, display)
      .apply()
    return true
  }

  fun clearDialerTriggerNumber() {
    prefs.edit()
      .remove(KEY_DIALER_TRIGGER_NUMBER_DIGITS)
      .remove(KEY_DIALER_TRIGGER_NUMBER_DISPLAY)
      .apply()
  }

  fun matchesDialerTriggerNumber(candidate: String): Boolean {
    val configured = getDialerTriggerNumberDigits()
    if (configured.isBlank()) return false
    return com.example.lanfilebox.hub.DialerPasscodeUtils.matchesTriggerNumber(candidate, configured)
  }

  fun isPinLockEnabled(): Boolean = prefs.getBoolean(KEY_PIN_LOCK_ENABLED, false)

  fun isPinConfigured(): Boolean = !prefs.getString(KEY_PIN_HASH, null).isNullOrBlank()

  fun isPinLockActive(): Boolean = isPinLockEnabled() && isPinConfigured()

  fun setPinLockEnabled(enabled: Boolean) {
    val nextEpoch = getAuthEpoch() + 1L
    prefs
      .edit()
      .putBoolean(KEY_PIN_LOCK_ENABLED, enabled)
      .putLong(KEY_AUTH_EPOCH, nextEpoch)
      .apply()
  }

  fun setPinCode(rawPin: String): Boolean {
    val clean = rawPin.trim()
    if (clean.length !in MIN_PIN_LEN..MAX_PIN_LEN) return false
    val salt = generateRandomHex(16)
    val hash = sha256Hex("$salt:$clean")
    val secret = ensureSessionSecretLocked()
    val nextEpoch = getAuthEpoch() + 1L
    prefs
      .edit()
      .putString(KEY_PIN_SALT, salt)
      .putString(KEY_PIN_HASH, hash)
      .putString(KEY_PIN_SECRET, secret)
      .putBoolean(KEY_PIN_LOCK_ENABLED, true)
      .putLong(KEY_AUTH_EPOCH, nextEpoch)
      .apply()
    return true
  }

  fun clearPinCode() {
    val nextEpoch = getAuthEpoch() + 1L
    prefs
      .edit()
      .remove(KEY_PIN_SALT)
      .remove(KEY_PIN_HASH)
      .putBoolean(KEY_PIN_LOCK_ENABLED, false)
      .putLong(KEY_AUTH_EPOCH, nextEpoch)
      .apply()
  }

  fun verifyPinCode(candidate: String): Boolean {
    val clean = candidate.trim()
    if (clean.isEmpty()) return false
    val salt = prefs.getString(KEY_PIN_SALT, null) ?: return false
    val expectedHex = prefs.getString(KEY_PIN_HASH, null) ?: return false
    val actualHex = sha256Hex("$salt:$clean")
    return java.security.MessageDigest.isEqual(
      actualHex.toByteArray(Charsets.UTF_8),
      expectedHex.toByteArray(Charsets.UTF_8),
    )
  }

  fun isGuestPinConfigured(): Boolean = !prefs.getString(KEY_GUEST_PIN_HASH, null).isNullOrBlank()

  fun isGuestModeEnabled(): Boolean = prefs.getBoolean(KEY_GUEST_MODE_ENABLED, false)

  fun setGuestModeEnabled(enabled: Boolean) {
    val nextEpoch = getAuthEpoch() + 1L
    prefs
      .edit()
      .putBoolean(KEY_GUEST_MODE_ENABLED, enabled)
      .putLong(KEY_AUTH_EPOCH, nextEpoch)
      .apply()
  }

  fun isPublicGuestReadOnlyEnabled(): Boolean = prefs.getBoolean(KEY_PUBLIC_GUEST_READ_ONLY, false)

  fun setPublicGuestReadOnlyEnabled(enabled: Boolean) {
    val nextEpoch = getAuthEpoch() + 1L
    prefs
      .edit()
      .putBoolean(KEY_PUBLIC_GUEST_READ_ONLY, enabled)
      .putLong(KEY_AUTH_EPOCH, nextEpoch)
      .apply()
  }

  fun setGuestPinCode(rawPin: String): Boolean {
    val clean = rawPin.trim()
    if (clean.length !in MIN_PIN_LEN..MAX_PIN_LEN) return false
    val salt = generateRandomHex(16)
    val hash = sha256Hex("$salt:$clean")
    val secret = ensureSessionSecretLocked()
    val nextEpoch = getAuthEpoch() + 1L
    prefs
      .edit()
      .putString(KEY_GUEST_PIN_SALT, salt)
      .putString(KEY_GUEST_PIN_HASH, hash)
      .putString(KEY_PIN_SECRET, secret)
      .putBoolean(KEY_GUEST_MODE_ENABLED, true)
      .putLong(KEY_AUTH_EPOCH, nextEpoch)
      .apply()
    return true
  }

  fun clearGuestPinCode() {
    val nextEpoch = getAuthEpoch() + 1L
    prefs
      .edit()
      .remove(KEY_GUEST_PIN_SALT)
      .remove(KEY_GUEST_PIN_HASH)
      .putBoolean(KEY_GUEST_MODE_ENABLED, false)
      .putLong(KEY_AUTH_EPOCH, nextEpoch)
      .apply()
  }

  fun verifyGuestPinCode(candidate: String): Boolean {
    if (!isGuestModeEnabled() || !isGuestPinConfigured()) return false
    val clean = candidate.trim()
    if (clean.isEmpty()) return false
    val salt = prefs.getString(KEY_GUEST_PIN_SALT, null) ?: return false
    val expectedHex = prefs.getString(KEY_GUEST_PIN_HASH, null) ?: return false
    val actualHex = sha256Hex("$salt:$clean")
    return java.security.MessageDigest.isEqual(
      actualHex.toByteArray(Charsets.UTF_8),
      expectedHex.toByteArray(Charsets.UTF_8),
    )
  }

  fun verifyPinWithRole(candidate: String): String? {
    if (verifyPinCode(candidate)) return ROLE_ADMIN
    if (verifyGuestPinCode(candidate)) return ROLE_GUEST
    return null
  }

  fun getAuthEpoch(): Long = prefs.getLong(KEY_AUTH_EPOCH, 1L)

  fun bumpAuthEpoch() {
    val nextEpoch = getAuthEpoch() + 1L
    prefs.edit().putLong(KEY_AUTH_EPOCH, nextEpoch).apply()
  }

  fun createSessionToken(): String = createSessionTokenForRole(ROLE_ADMIN)

  fun createSessionTokenForRole(role: String): String {
    val cleanRole = if (role == ROLE_GUEST) ROLE_GUEST else ROLE_ADMIN
    val secret = ensureSessionSecretLocked()
    val hash = prefs.getString(KEY_PIN_HASH, "").orEmpty()
    val guestHash = prefs.getString(KEY_GUEST_PIN_HASH, "").orEmpty()
    val epoch = getAuthEpoch()
    val sig = sha256Hex("lanbox_session|$cleanRole|$secret|$hash|$guestHash|$epoch")
    return "$cleanRole.$sig"
  }

  fun createSessionTokenForDevice(role: String, deviceId: String, deviceEpoch: Long): String {
    val cleanDevId = com.example.lanfilebox.TrustedDeviceManager.sanitizeDeviceId(deviceId)
      ?: return createSessionTokenForRole(role)
    val cleanRole = if (role == ROLE_GUEST) ROLE_GUEST else ROLE_ADMIN
    val secret = ensureSessionSecretLocked()
    val hash = prefs.getString(KEY_PIN_HASH, "").orEmpty()
    val guestHash = prefs.getString(KEY_GUEST_PIN_HASH, "").orEmpty()
    val globalEpoch = getAuthEpoch()
    val safeDevEpoch = deviceEpoch.coerceAtLeast(1L)
    val sig = sha256Hex("lanbox_session_v2|$cleanRole|$cleanDevId|$safeDevEpoch|$secret|$hash|$guestHash|$globalEpoch")
    return "$cleanRole.$cleanDevId.$safeDevEpoch.$sig"
  }

  fun getSessionRoleForDevice(
    token: String?,
    deviceEpochLookup: ((String) -> Long?)?,
  ): String? {
    if (!isPinLockActive()) return ROLE_ADMIN
    val candidate = token?.trim().orEmpty()
    if (candidate.isEmpty()) return null
    val parts = candidate.split('.')
    if (parts.size == 4) {
      val cleanRole = parts[0]
      if (cleanRole != ROLE_ADMIN && cleanRole != ROLE_GUEST) return null
      if (cleanRole == ROLE_GUEST && !isGuestModeEnabled()) return null
      val devId = com.example.lanfilebox.TrustedDeviceManager.sanitizeDeviceId(parts[1]) ?: return null
      val tokenEpoch = parts[2].toLongOrNull() ?: return null
      val activeDevEpoch = deviceEpochLookup?.invoke(devId) ?: return null
      if (activeDevEpoch != tokenEpoch) return null
      val expected = createSessionTokenForDevice(cleanRole, devId, tokenEpoch)
      return if (
        java.security.MessageDigest.isEqual(
          candidate.toByteArray(Charsets.UTF_8),
          expected.toByteArray(Charsets.UTF_8),
        )
      ) {
        cleanRole
      } else {
        null
      }
    }
    return getSessionRole(candidate)
  }

  fun getSessionRole(token: String?): String? {
    if (!isPinLockActive()) return ROLE_ADMIN
    val candidate = token?.trim().orEmpty()
    if (candidate.isEmpty()) return null
    val adminToken = createSessionTokenForRole(ROLE_ADMIN)
    if (java.security.MessageDigest.isEqual(
        candidate.toByteArray(Charsets.UTF_8),
        adminToken.toByteArray(Charsets.UTF_8),
      )
    ) {
      return ROLE_ADMIN
    }
    if (isGuestModeEnabled()) {
      val guestToken = createSessionTokenForRole(ROLE_GUEST)
      if (java.security.MessageDigest.isEqual(
          candidate.toByteArray(Charsets.UTF_8),
          guestToken.toByteArray(Charsets.UTF_8),
        )
      ) {
        return ROLE_GUEST
      }
    }
    // Backward compatibility with legacy unprefixed admin tokens
    val secret = ensureSessionSecretLocked()
    val hash = prefs.getString(KEY_PIN_HASH, "").orEmpty()
    val epoch = getAuthEpoch()
    val legacyAdmin = sha256Hex("lanbox_session|$secret|$hash|$epoch")
    if (java.security.MessageDigest.isEqual(
        candidate.toByteArray(Charsets.UTF_8),
        legacyAdmin.toByteArray(Charsets.UTF_8),
      )
    ) {
      return ROLE_ADMIN
    }
    return null
  }

  fun isSessionTokenValid(token: String?): Boolean {
    return getSessionRole(token) != null
  }

  fun isTrustedWifiAutoEnabled(): Boolean = prefs.getBoolean(KEY_TRUSTED_WIFI_AUTO, false)

  fun setTrustedWifiAutoEnabled(enabled: Boolean) {
    prefs.edit().putBoolean(KEY_TRUSTED_WIFI_AUTO, enabled).apply()
  }

  fun getTrustedWifiSsids(): Set<String> {
    val raw = prefs.getStringSet(KEY_TRUSTED_WIFI_SSIDS, emptySet()).orEmpty()
    return raw.mapNotNull { TrustedWifiMonitor.normalizeSsid(it) }.toSet()
  }

  fun setTrustedWifiSsids(ssids: Set<String>) {
    val cleaned = ssids.mapNotNull { TrustedWifiMonitor.normalizeSsid(it) }.toSet()
    prefs.edit().putStringSet(KEY_TRUSTED_WIFI_SSIDS, cleaned).apply()
  }

  fun addTrustedWifiSsid(ssid: String): Set<String> {
    val clean = TrustedWifiMonitor.normalizeSsid(ssid) ?: return getTrustedWifiSsids()
    val updated = getTrustedWifiSsids().filterNot { it.equals(clean, ignoreCase = true) }.toMutableSet()
    updated.add(clean)
    setTrustedWifiSsids(updated)
    return updated
  }

  fun removeTrustedWifiSsid(ssid: String): Set<String> {
    val updated = getTrustedWifiSsids().filterNot { it.equals(ssid.trim(), ignoreCase = true) }.toSet()
    setTrustedWifiSsids(updated)
    return updated
  }

  fun isAutoStopOnUntrustedWifiEnabled(): Boolean = prefs.getBoolean(KEY_TRUSTED_WIFI_AUTO_STOP, false)

  fun setAutoStopOnUntrustedWifiEnabled(enabled: Boolean) {
    prefs.edit().putBoolean(KEY_TRUSTED_WIFI_AUTO_STOP, enabled).apply()
  }

  fun wasStoppedManuallyOnTrustedWifi(): Boolean = prefs.getBoolean(KEY_TRUSTED_WIFI_MANUAL_STOP, false)

  fun setStoppedManuallyOnTrustedWifi(stopped: Boolean) {
    prefs.edit().putBoolean(KEY_TRUSTED_WIFI_MANUAL_STOP, stopped).apply()
  }

  fun isHubPrimaryLaunchEnabled(): Boolean = prefs.getBoolean(KEY_HUB_PRIMARY_LAUNCH, true)

  fun setHubPrimaryLaunchEnabled(enabled: Boolean) {
    prefs.edit().putBoolean(KEY_HUB_PRIMARY_LAUNCH, enabled).apply()
  }

  fun isBiometricUnlockEnabled(): Boolean = prefs.getBoolean(KEY_BIOMETRIC_UNLOCK_ENABLED, true)

  fun setBiometricUnlockEnabled(enabled: Boolean) {
    prefs.edit().putBoolean(KEY_BIOMETRIC_UNLOCK_ENABLED, enabled).apply()
  }

  fun getLowBatteryThresholdPercent(): Int {
    val saved = prefs.getInt(KEY_LOW_BATTERY_THRESHOLD, LOW_BATTERY_OFF)
    return if (saved in VALID_LOW_BATTERY_THRESHOLDS) saved else LOW_BATTERY_OFF
  }

  fun setLowBatteryThresholdPercent(percent: Int) {
    val normalized = if (percent in VALID_LOW_BATTERY_THRESHOLDS) percent else LOW_BATTERY_OFF
    prefs.edit().putInt(KEY_LOW_BATTERY_THRESHOLD, normalized).apply()
  }

  fun getLowBatteryAction(): String {
    val saved = prefs.getString(KEY_LOW_BATTERY_ACTION, ACTION_STOP_SERVER)
    return if (saved == ACTION_SCREEN_ONLY) ACTION_SCREEN_ONLY else ACTION_STOP_SERVER
  }

  fun setLowBatteryAction(action: String) {
    val normalized = if (action == ACTION_SCREEN_ONLY) ACTION_SCREEN_ONLY else ACTION_STOP_SERVER
    prefs.edit().putString(KEY_LOW_BATTERY_ACTION, normalized).apply()
  }

  fun isGeminiEnabled(): Boolean = prefs.getBoolean(KEY_GEMINI_ENABLED, false)

  fun setGeminiEnabled(enabled: Boolean) {
    prefs.edit().putBoolean(KEY_GEMINI_ENABLED, enabled).apply()
  }

  fun isHttpsEnabled(): Boolean = prefs.getBoolean(KEY_HTTPS_ENABLED, false)

  fun setHttpsEnabled(enabled: Boolean) {
    prefs.edit().putBoolean(KEY_HTTPS_ENABLED, enabled).apply()
  }

  fun getHttpsPort(): Int {
    val saved = prefs.getInt(KEY_HTTPS_PORT, DEFAULT_HTTPS_PORT)
    return if (saved in MIN_PORT..MAX_PORT) saved else DEFAULT_HTTPS_PORT
  }

  fun setHttpsPort(port: Int) {
    prefs.edit().putInt(KEY_HTTPS_PORT, port.coerceIn(MIN_PORT, MAX_PORT)).apply()
  }

  fun getTlsMode(): String {
    val saved = prefs.getString(KEY_TLS_MODE, TLS_MODE_AUTO)
    return if (saved == TLS_MODE_CUSTOM) TLS_MODE_CUSTOM else TLS_MODE_AUTO
  }

  fun setTlsMode(mode: String) {
    val normalized = if (mode == TLS_MODE_CUSTOM) TLS_MODE_CUSTOM else TLS_MODE_AUTO
    prefs.edit().putString(KEY_TLS_MODE, normalized).apply()
  }

  fun getTlsValidityDays(): Int {
    val saved = prefs.getInt(KEY_TLS_VALIDITY_DAYS, DEFAULT_TLS_VALIDITY_DAYS)
    return if (saved in VALID_TLS_VALIDITY_DAYS) saved else DEFAULT_TLS_VALIDITY_DAYS
  }

  fun setTlsValidityDays(days: Int) {
    val normalized = if (days in VALID_TLS_VALIDITY_DAYS) days else DEFAULT_TLS_VALIDITY_DAYS
    prefs.edit().putInt(KEY_TLS_VALIDITY_DAYS, normalized).apply()
  }

  fun isOnboardingCompleted(): Boolean = prefs.getBoolean(KEY_ONBOARDING_COMPLETED, false)

  fun setOnboardingCompleted(completed: Boolean) {
    prefs.edit().putBoolean(KEY_ONBOARDING_COMPLETED, completed).apply()
  }

  fun getLastBootStart(): String = prefs.getString(KEY_LAST_BOOT_START, "").orEmpty()

  fun recordBootStartNow(): String {
    val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
    prefs.edit().putString(KEY_LAST_BOOT_START, stamp).apply()
    return stamp
  }

  fun isRecycleBinEnabled(): Boolean = prefs.getBoolean(KEY_RECYCLE_BIN_ENABLED, false)

  fun setRecycleBinEnabled(enabled: Boolean) {
    prefs.edit().putBoolean(KEY_RECYCLE_BIN_ENABLED, enabled).apply()
  }

  fun getRecycleBinRetentionDays(): Int {
    val saved = prefs.getInt(KEY_RECYCLE_BIN_RETENTION_DAYS, DEFAULT_RECYCLE_BIN_RETENTION_DAYS)
    return if (saved in VALID_RECYCLE_BIN_RETENTION_DAYS) saved else DEFAULT_RECYCLE_BIN_RETENTION_DAYS
  }

  fun setRecycleBinRetentionDays(days: Int) {
    val normalized =
      if (days in VALID_RECYCLE_BIN_RETENTION_DAYS) days else DEFAULT_RECYCLE_BIN_RETENTION_DAYS
    prefs.edit().putInt(KEY_RECYCLE_BIN_RETENTION_DAYS, normalized).apply()
  }

  fun getCustomWebApps(): List<com.example.lanfilebox.hub.MobileAppItem> {
    return com.example.lanfilebox.hub.MobileAppsCatalog.decodeCustomWebAppsJson(
      prefs.getString(KEY_APPS_CUSTOM_JSON, null),
    )
  }

  fun addCustomWebApp(
    label: String,
    rawUrl: String,
    colorStart: Long,
    colorEnd: Long,
  ): com.example.lanfilebox.hub.MobileAppItem? {
    val id = "custom_${java.util.UUID.randomUUID().toString().take(8)}"
    val created =
      com.example.lanfilebox.hub.MobileAppsCatalog.buildCustomWebApp(
        id = id,
        label = label,
        url = rawUrl,
        colorStart = colorStart,
        colorEnd = colorEnd,
      ) ?: return null
    val updatedCustom = getCustomWebApps() + created
    val updatedOrder =
      com.example.lanfilebox.hub.MobileAppsCatalog.normalizeOrder(
        getAppsOrderIds() + created.id,
        com.example.lanfilebox.hub.MobileAppsCatalog.combinedCatalog(updatedCustom),
      )
    prefs.edit()
      .putString(KEY_APPS_CUSTOM_JSON, com.example.lanfilebox.hub.MobileAppsCatalog.encodeCustomWebAppsJson(updatedCustom))
      .putString(KEY_APPS_ORDER_CSV, com.example.lanfilebox.hub.MobileAppsCatalog.encodeOrderCsv(updatedOrder))
      .apply()
    syncAppsLauncherPrefsBus()
    return created
  }

  fun removeCustomWebApp(appId: String) {
    val updatedCustom = getCustomWebApps().filterNot { it.id == appId }
    val catalog = com.example.lanfilebox.hub.MobileAppsCatalog.combinedCatalog(updatedCustom)
    val updatedOrder = com.example.lanfilebox.hub.MobileAppsCatalog.normalizeOrder(getAppsOrderIds().filterNot { it == appId }, catalog)
    val updatedDock = com.example.lanfilebox.hub.MobileAppsCatalog.normalizeDockIds(
      getDockAppIds(catalog).filterNot { it == appId },
      catalog.map { it.id }.toSet(),
    )
    prefs.edit()
      .putString(KEY_APPS_CUSTOM_JSON, com.example.lanfilebox.hub.MobileAppsCatalog.encodeCustomWebAppsJson(updatedCustom))
      .putString(KEY_APPS_ORDER_CSV, com.example.lanfilebox.hub.MobileAppsCatalog.encodeOrderCsv(updatedOrder))
      .putString(KEY_APPS_DOCK_IDS_CSV, com.example.lanfilebox.hub.MobileAppsCatalog.encodeOrderCsv(updatedDock))
      .remove("$KEY_WEB_APP_LAST_URL_PREFIX$appId")
      .apply()
    syncAppsLauncherPrefsBus()
  }

  fun getDockAppIds(
    catalog: List<com.example.lanfilebox.hub.MobileAppItem> =
      com.example.lanfilebox.hub.MobileAppsCatalog.combinedCatalog(getCustomWebApps()),
  ): List<String> {
    val raw = prefs.getString(KEY_APPS_DOCK_IDS_CSV, null)
    val parsed = com.example.lanfilebox.hub.MobileAppsCatalog.parseOrderCsv(raw)
    return com.example.lanfilebox.hub.MobileAppsCatalog.normalizeDockIds(
      savedDockIds = parsed,
      validIds = catalog.map { it.id }.toSet(),
    )
  }

  fun toggleDockPin(appId: String): Boolean {
    val catalog = com.example.lanfilebox.hub.MobileAppsCatalog.combinedCatalog(getCustomWebApps())
    val validIds = catalog.map { it.id }.toSet()
    if (appId !in validIds) return false
    val current = getDockAppIds(catalog).toMutableList()
    val pinnedNow: Boolean
    if (appId in current) {
      if (current.size <= 1) return true
      current.remove(appId)
      pinnedNow = false
    } else {
      if (current.size >= com.example.lanfilebox.hub.MobileAppsCatalog.MAX_DOCK_APPS) {
        val dropIdx = current.indexOfFirst { it != "settings" }.let { if (it >= 0) it else 0 }
        current.removeAt(dropIdx)
      }
      current.add(appId)
      pinnedNow = true
    }
    prefs.edit()
      .putString(KEY_APPS_DOCK_IDS_CSV, com.example.lanfilebox.hub.MobileAppsCatalog.encodeOrderCsv(current))
      .apply()
    syncAppsLauncherPrefsBus()
    return pinnedNow
  }

  fun getRecentAppIds(): List<String> {
    val raw = prefs.getString(KEY_APPS_RECENT_IDS_CSV, null)
    return com.example.lanfilebox.hub.MobileAppsCatalog.parseOrderCsv(raw).take(6)
  }

  fun recordRecentApp(appId: String) {
    val clean = appId.trim()
    if (clean.isEmpty()) return
    val next = (listOf(clean) + getRecentAppIds().filterNot { it == clean }).take(6)
    prefs.edit()
      .putString(KEY_APPS_RECENT_IDS_CSV, com.example.lanfilebox.hub.MobileAppsCatalog.encodeOrderCsv(next))
      .apply()
    syncAppsLauncherPrefsBus()
  }

  fun getLastWebAppUrl(appId: String): String? {
    val cleanId = appId.trim()
    if (cleanId.isEmpty()) return null
    val raw = prefs.getString("$KEY_WEB_APP_LAST_URL_PREFIX$cleanId", null) ?: return null
    return if (com.example.lanfilebox.hub.MobileAppsCatalog.isSafeHttpsUrl(raw)) raw else null
  }

  fun saveLastWebAppUrl(appId: String, url: String) {
    val cleanId = appId.trim()
    if (cleanId.isEmpty()) return
    val safeUrl = com.example.lanfilebox.hub.AppIntentRouter.sanitizeWebUrl(url) ?: return
    if (!com.example.lanfilebox.hub.MobileAppsCatalog.isSafeHttpsUrl(safeUrl)) return
    prefs.edit().putString("$KEY_WEB_APP_LAST_URL_PREFIX$cleanId", safeUrl).apply()
  }

  fun clearLastWebAppUrl(appId: String) {
    val cleanId = appId.trim()
    if (cleanId.isEmpty()) return
    prefs.edit().remove("$KEY_WEB_APP_LAST_URL_PREFIX$cleanId").apply()
  }

  fun getSavedWifiQrPassphrase(ssid: String): String {
    val clean = ssid.trim()
    if (clean.isEmpty()) return ""
    return prefs.getString("$KEY_WIFI_QR_PASS_PREFIX${sha256Hex(clean).take(16)}", "").orEmpty()
  }

  fun saveWifiQrPassphrase(ssid: String, passphrase: String) {
    val clean = ssid.trim()
    if (clean.isEmpty()) return
    val key = "$KEY_WIFI_QR_PASS_PREFIX${sha256Hex(clean).take(16)}"
    prefs.edit().apply {
      if (passphrase.isEmpty()) remove(key) else putString(key, passphrase)
    }.apply()
  }

  fun getAppsLayoutMode(): com.example.lanfilebox.hub.AppsLayoutMode =
    com.example.lanfilebox.hub.AppsLayoutMode.fromStorageKey(
      prefs.getString(KEY_APPS_LAYOUT_MODE, null)
    )

  fun setAppsLayoutMode(mode: com.example.lanfilebox.hub.AppsLayoutMode) {
    prefs.edit().putString(KEY_APPS_LAYOUT_MODE, mode.storageKey).apply()
    syncAppsLauncherPrefsBus()
  }

  fun getAppsOrderIds(): List<String> {
    val catalog = com.example.lanfilebox.hub.MobileAppsCatalog.combinedCatalog(getCustomWebApps())
    val raw = prefs.getString(KEY_APPS_ORDER_CSV, null)
    val parsed = com.example.lanfilebox.hub.MobileAppsCatalog.parseOrderCsv(raw)
    return com.example.lanfilebox.hub.MobileAppsCatalog.normalizeOrder(parsed, catalog)
  }

  fun setAppsOrderIds(ids: List<String>) {
    val catalog = com.example.lanfilebox.hub.MobileAppsCatalog.combinedCatalog(getCustomWebApps())
    val normalized = com.example.lanfilebox.hub.MobileAppsCatalog.normalizeOrder(ids, catalog)
    prefs.edit()
      .putString(KEY_APPS_ORDER_CSV, com.example.lanfilebox.hub.MobileAppsCatalog.encodeOrderCsv(normalized))
      .apply()
    syncAppsLauncherPrefsBus()
  }

  fun resetAppsLauncherLayout() {
    val customApps = getCustomWebApps()
    val defaults = com.example.lanfilebox.hub.MobileAppsCatalog.defaultOrderIds(customApps)
    prefs.edit()
      .putString(KEY_APPS_LAYOUT_MODE, com.example.lanfilebox.hub.AppsLayoutMode.DEFAULT.storageKey)
      .remove(KEY_APPS_ORDER_CSV)
      .remove(KEY_APPS_DOCK_IDS_CSV)
      .apply()
    AppsLauncherPrefsBus.update(
      layoutMode = com.example.lanfilebox.hub.AppsLayoutMode.DEFAULT,
      orderedAppIds = defaults,
      customApps = customApps,
      dockAppIds = com.example.lanfilebox.hub.MobileAppsCatalog.DEFAULT_DOCK_IDS,
      recentAppIds = getRecentAppIds(),
    )
  }

  fun syncAppsLauncherPrefsBus() {
    val customApps = getCustomWebApps()
    val catalog = com.example.lanfilebox.hub.MobileAppsCatalog.combinedCatalog(customApps)
    AppsLauncherPrefsBus.update(
      layoutMode = getAppsLayoutMode(),
      orderedAppIds = getAppsOrderIds(),
      customApps = customApps,
      dockAppIds = getDockAppIds(catalog),
      recentAppIds = getRecentAppIds(),
    )
  }

  private fun ensureSessionSecretLocked(): String {
    val existing = prefs.getString(KEY_PIN_SECRET, null)
    if (!existing.isNullOrBlank()) return existing
    val created = generateRandomHex(24)
    prefs.edit().putString(KEY_PIN_SECRET, created).apply()
    return created
  }

  private fun generateRandomHex(byteCount: Int): String {
    val bytes = ByteArray(byteCount)
    java.security.SecureRandom().nextBytes(bytes)
    return bytesToHex(bytes)
  }

  private fun sha256Hex(input: String): String {
    val digest = java.security.MessageDigest.getInstance("SHA-256")
    val bytes = digest.digest(input.toByteArray(Charsets.UTF_8))
    return bytesToHex(bytes)
  }

  private fun bytesToHex(bytes: ByteArray): String {
    val sb = StringBuilder(bytes.size * 2)
    for (b in bytes) {
      val v = b.toInt() and 0xFF
      sb.append(HEX_CHARS[v ushr 4])
      sb.append(HEX_CHARS[v and 0x0F])
    }
    return sb.toString()
  }

  companion object {
    private const val PREFS_NAME = "lan_filebox_prefs"
    private const val LEGACY_KEY_PORT = "server_port"
    private const val LEGACY_KEY_KEEP_CPU_AWAKE = "keep_cpu_awake"
    private const val KEY_PORT = "port"
    private const val KEY_BIND_IP = "bind_ip"
    private const val KEY_ALLOW_WILDCARD_FALLBACK = "allow_wildcard_bind_fallback"
    private const val KEY_ROOT_PATH = "root_path"
    private const val KEY_START_ON_BOOT = "start_on_boot"
    private const val KEY_ANNOUNCE_SERVER_ADDRESS = "announce_server_address"
    private const val KEY_WAKE_LOCK_ENABLED = "wake_lock_enabled"
    private const val KEY_KEEP_WIFI_HIGH_PERF = "keep_wifi_high_perf"
    private const val KEY_KEEP_SCREEN_AWAKE = "keep_screen_awake"
    private const val KEY_PIN_LOCK_ENABLED = "pin_lock_enabled"
    private const val KEY_PIN_SALT = "pin_salt"
    private const val KEY_PIN_HASH = "pin_hash"
    private const val KEY_PIN_SECRET = "pin_secret"
    private const val KEY_AUTH_EPOCH = "auth_epoch"
    private const val KEY_LOW_BATTERY_THRESHOLD = "low_battery_threshold"
    private const val KEY_LOW_BATTERY_ACTION = "low_battery_action"
    private const val KEY_GEMINI_ENABLED = "gemini_enabled"
    private const val KEY_HTTPS_ENABLED = "https_enabled"
    private const val KEY_HTTPS_PORT = "https_port"
    private const val KEY_TLS_MODE = "tls_mode"
    private const val KEY_TLS_VALIDITY_DAYS = "tls_validity_days"
    private const val KEY_ONBOARDING_COMPLETED = "onboarding_completed"
    private const val KEY_LAST_BOOT_START = "last_boot_start"
    private const val KEY_SHAKE_TO_OPEN_HUB = "shake_to_open_hub"
    private const val KEY_SHAKE_SENSITIVITY = "shake_sensitivity"
    private const val KEY_WAKE_HUB_ON_SCREEN_ON = "wake_hub_on_screen_on"
    private const val KEY_GUEST_PIN_SALT = "guest_pin_salt"
    private const val KEY_GUEST_PIN_HASH = "guest_pin_hash"
    private const val KEY_GUEST_MODE_ENABLED = "guest_mode_enabled"
    private const val KEY_PUBLIC_GUEST_READ_ONLY = "public_guest_read_only"
    private const val KEY_TRUSTED_WIFI_AUTO = "trusted_wifi_auto"
    private const val KEY_TRUSTED_WIFI_SSIDS = "trusted_wifi_ssids"
    private const val KEY_TRUSTED_WIFI_AUTO_STOP = "trusted_wifi_auto_stop"
    private const val KEY_TRUSTED_WIFI_MANUAL_STOP = "trusted_wifi_manual_stop"
    private const val KEY_HUB_PRIMARY_LAUNCH = "hub_primary_launch"
    private const val KEY_BIOMETRIC_UNLOCK_ENABLED = "biometric_unlock_enabled"
    private const val KEY_HUB_THEME_PRESET = "hub_theme_preset"
    private const val KEY_ACCENT_COLOR_HEX = "accent_color_hex"
    private const val KEY_RECYCLE_BIN_ENABLED = "recycle_bin_enabled"
    private const val KEY_RECYCLE_BIN_RETENTION_DAYS = "recycle_bin_retention_days"
    private const val KEY_FLOATING_HUB_ENABLED = "floating_hub_enabled"
    private const val KEY_FLOATING_HUB_EDGE = "floating_hub_edge"
    private const val KEY_FLOATING_HUB_Y_FRACTION = "floating_hub_y_fraction"
    private const val KEY_DIALER_PASSCODE_SALT = "dialer_passcode_salt"
    private const val KEY_DIALER_PASSCODE_HASH = "dialer_passcode_hash"
    private const val KEY_DIALER_TRIGGER_NUMBER_DIGITS = "dialer_trigger_number_digits"
    private const val KEY_DIALER_TRIGGER_NUMBER_DISPLAY = "dialer_trigger_number_display"
    private const val KEY_INTRO_PAYWALL_SHOWN = "intro_paywall_shown"
    private const val KEY_LAST_PAYWALL_PROMPT_MS = "last_paywall_prompt_ms"
    private const val KEY_APP_LAUNCH_COUNT_FOR_PAYWALL = "app_launch_count_paywall"
    private const val KEY_TRIAL_NUDGE_EXPIRES_MS = "trial_nudge_expires_ms"
    private const val KEY_TRIAL_NUDGE_STAGE_EXPIRED = "trial_nudge_stage_expired"
    private const val KEY_TRIAL_NUDGE_DISMISSED_AT_MS = "trial_nudge_dismissed_at_ms"
    private const val KEY_FREE_CALLS_DATE = "free_calls_date"
    private const val KEY_FREE_CALLS_COUNT = "free_calls_count"
    private const val KEY_AUDIO_FEEDBACK_ENABLED = "audio_feedback_enabled"
    private const val KEY_AUDIO_FEEDBACK_VOLUME = "audio_feedback_volume"
    private const val KEY_AUDIO_UPLOAD_SOUND_ENABLED = "audio_upload_sound_enabled"
    private const val KEY_AUDIO_DOWNLOAD_SOUND_ENABLED = "audio_download_sound_enabled"
    private const val KEY_AUDIO_CONNECTION_SOUND_ENABLED = "audio_connection_sound_enabled"
    private const val KEY_AUDIO_SERVER_STATUS_SOUND_ENABLED = "audio_server_status_sound_enabled"
    private const val KEY_APPS_LAYOUT_MODE = "apps_layout_mode"
    private const val KEY_APPS_ORDER_CSV = "apps_order_csv"
    private const val KEY_APPS_CUSTOM_JSON = "apps_custom_web_json"
    private const val KEY_APPS_DOCK_IDS_CSV = "apps_dock_ids_csv"
    private const val KEY_APPS_RECENT_IDS_CSV = "apps_recent_ids_csv"
    private const val KEY_WEB_APP_LAST_URL_PREFIX = "webapp_last_url_"
    private const val KEY_WIFI_QR_PASS_PREFIX = "wifi_qr_pass_"
    private const val HEX_CHARS = "0123456789abcdef"

    const val DEFAULT_RECYCLE_BIN_RETENTION_DAYS = 14
    val VALID_RECYCLE_BIN_RETENTION_DAYS = listOf(7, 14, 30)

    const val ROLE_ADMIN = "admin"
    const val ROLE_GUEST = "guest"
    const val DEFAULT_SHAKE_SENSITIVITY = 55

    data class ShakeThresholds(
      val spikeGForce: Float,
      val strongSingleSpikeGForce: Float,
      val minSpikeDelta: Float,
    )

    /**
     * Maps user sensitivity [0..100] (higher = easier to trigger) monotonically to G-force
     * and delta acceleration thresholds.
     * At 0 (firm): spike=3.15g, single=4.00g, delta=16.0
     * At 55 (default): spike=2.27g, single=3.04g, delta=10.5
     * At 100 (light): spike=1.55g, single=2.25g, delta=6.0
     */
    fun computeShakeThresholds(sensitivity: Int): ShakeThresholds {
      val s = sensitivity.coerceIn(0, 100) / 100f
      val spike = 3.15f - s * 1.60f
      val strong = 4.00f - s * 1.75f
      val delta = 16.0f - s * 10.0f
      return ShakeThresholds(
        spikeGForce = spike,
        strongSingleSpikeGForce = strong,
        minSpikeDelta = delta,
      )
    }

    const val DEFAULT_PORT = 8080
    const val DEFAULT_HTTPS_PORT = 8443
    const val MIN_PORT = 1024
    const val MAX_PORT = 65535
    const val BIND_ALL_INTERFACES = "0.0.0.0"

    const val TLS_MODE_AUTO = "auto"
    const val TLS_MODE_CUSTOM = "custom"
    const val DEFAULT_TLS_VALIDITY_DAYS = 365
    val VALID_TLS_VALIDITY_DAYS = listOf(30, 90, 365, 825)

    const val MIN_PIN_LEN = 4
    const val MAX_PIN_LEN = 12

    const val LOW_BATTERY_OFF = 0
    val VALID_LOW_BATTERY_THRESHOLDS = listOf(0, 10, 15, 20, 25)
    const val ACTION_STOP_SERVER = "stop_server"
    const val ACTION_SCREEN_ONLY = "screen_only"

    fun hasSharedStorageWriteAccess(context: Context): Boolean {
      return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        runCatching { Environment.isExternalStorageManager() }.getOrDefault(false)
      } else {
        val readOk =
          ContextCompat.checkSelfPermission(context, Manifest.permission.READ_EXTERNAL_STORAGE) ==
            PackageManager.PERMISSION_GRANTED
        val writeOk =
          ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.WRITE_EXTERNAL_STORAGE,
          ) == PackageManager.PERMISSION_GRANTED
        readOk && writeOk
      }
    }

    fun defaultRootDirectory(): File {
      return Environment.getExternalStorageDirectory()
    }
  }
}

/**
 * In-memory snapshot of the user's Apps launcher layout and custom app order.
 */
data class AppsLauncherPrefsSnapshot(
  val layoutMode: com.example.lanfilebox.hub.AppsLayoutMode = com.example.lanfilebox.hub.AppsLayoutMode.DEFAULT,
  val orderedAppIds: List<String> = com.example.lanfilebox.hub.MobileAppsCatalog.defaultOrderIds(),
  val customApps: List<com.example.lanfilebox.hub.MobileAppItem> = emptyList(),
  val dockAppIds: List<String> = com.example.lanfilebox.hub.MobileAppsCatalog.DEFAULT_DOCK_IDS,
  val recentAppIds: List<String> = emptyList(),
)

/**
 * Process-wide observable state holder so changes from Settings immediately reflect
 * inside the full-screen Apps launcher and vice versa.
 */
object AppsLauncherPrefsBus {
  private val _state = kotlinx.coroutines.flow.MutableStateFlow(AppsLauncherPrefsSnapshot())
  val state: kotlinx.coroutines.flow.StateFlow<AppsLauncherPrefsSnapshot> = _state

  fun update(
    layoutMode: com.example.lanfilebox.hub.AppsLayoutMode,
    orderedAppIds: List<String>,
    customApps: List<com.example.lanfilebox.hub.MobileAppItem> = _state.value.customApps,
    dockAppIds: List<String> = _state.value.dockAppIds,
    recentAppIds: List<String> = _state.value.recentAppIds,
  ) {
    val catalog = com.example.lanfilebox.hub.MobileAppsCatalog.combinedCatalog(customApps)
    _state.value = AppsLauncherPrefsSnapshot(
      layoutMode = layoutMode,
      orderedAppIds = com.example.lanfilebox.hub.MobileAppsCatalog.normalizeOrder(orderedAppIds, catalog),
      customApps = customApps,
      dockAppIds = com.example.lanfilebox.hub.MobileAppsCatalog.normalizeDockIds(dockAppIds, catalog.map { it.id }.toSet()),
      recentAppIds = recentAppIds.distinct().take(6),
    )
  }
}

