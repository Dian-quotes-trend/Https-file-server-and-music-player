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
) {
  val primaryUrl: String
    get() = "http://$primaryIp:$port"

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
  private val _state = MutableStateFlow(ServerRuntimeState())
  val state: StateFlow<ServerRuntimeState> = _state.asStateFlow()

  fun update(transform: (ServerRuntimeState) -> ServerRuntimeState) {
    _state.update(transform)
  }

  fun recordRequest(method: String, path: String, statusCode: Int, bytesSent: Long) {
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
          path == "/api/stats")
    val safeBytes = bytesSent.coerceAtLeast(0L)
    val stamp = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
    _state.update { prev ->
      val nextBytes = prev.bytesServed + safeBytes
      if (isPolling) {
        prev.copy(bytesServed = nextBytes)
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
        )
      }
    }
  }
}

data class ServerSettings(
  val port: Int = ServerPreferences.DEFAULT_PORT,
  val bindIp: String = ServerPreferences.BIND_ALL_INTERFACES,
  val rootPath: String = ServerPreferences.defaultRootDirectory().absolutePath,
  val startOnBoot: Boolean = true,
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
)

class ServerPreferences(context: Context) {
  private val appContext = context.applicationContext
  private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

  fun load(): ServerSettings {
    return ServerSettings(
      port = getPort(),
      bindIp = getBindIp(),
      rootPath = getRootDirectory().absolutePath,
      startOnBoot = isStartOnBootEnabled(),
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
    )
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

  fun getAuthEpoch(): Long = prefs.getLong(KEY_AUTH_EPOCH, 1L)

  fun bumpAuthEpoch() {
    val nextEpoch = getAuthEpoch() + 1L
    prefs.edit().putLong(KEY_AUTH_EPOCH, nextEpoch).apply()
  }

  fun createSessionToken(): String {
    val secret = ensureSessionSecretLocked()
    val hash = prefs.getString(KEY_PIN_HASH, "").orEmpty()
    val epoch = getAuthEpoch()
    return sha256Hex("lanbox_session|$secret|$hash|$epoch")
  }

  fun isSessionTokenValid(token: String?): Boolean {
    if (!isPinLockActive()) return true
    val candidate = token?.trim().orEmpty()
    if (candidate.isEmpty()) return false
    val expected = createSessionToken()
    return java.security.MessageDigest.isEqual(
      candidate.toByteArray(Charsets.UTF_8),
      expected.toByteArray(Charsets.UTF_8),
    )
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
    private const val KEY_ROOT_PATH = "root_path"
    private const val KEY_START_ON_BOOT = "start_on_boot"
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
    private const val KEY_ONBOARDING_COMPLETED = "onboarding_completed"
    private const val KEY_LAST_BOOT_START = "last_boot_start"
    private const val HEX_CHARS = "0123456789abcdef"

    const val DEFAULT_PORT = 8080
    const val MIN_PORT = 1024
    const val MAX_PORT = 65535
    const val BIND_ALL_INTERFACES = "0.0.0.0"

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
