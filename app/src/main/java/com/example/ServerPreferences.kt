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
    )
  }

  fun getPort(): Int {
    val saved =
      if (prefs.contains(KEY_PORT)) prefs.getInt(KEY_PORT, DEFAULT_PORT)
      else prefs.getInt(LEGACY_KEY_PORT, DEFAULT_PORT)
    return if (saved in MIN_PORT..MAX_PORT) saved else DEFAULT_PORT
  }

  fun setPort(port: Int) {
    prefs.edit().putInt(KEY_PORT, port.coerceIn(MIN_PORT, MAX_PORT)).commit()
  }

  fun getBindIp(): String {
    val saved = prefs.getString(KEY_BIND_IP, BIND_ALL_INTERFACES)?.trim()
    return if (saved.isNullOrEmpty()) BIND_ALL_INTERFACES else saved
  }

  fun setBindIp(bindIp: String) {
    val normalized = bindIp.trim().ifEmpty { BIND_ALL_INTERFACES }
    prefs.edit().putString(KEY_BIND_IP, normalized).commit()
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
    prefs.edit().putString(KEY_ROOT_PATH, path).commit()
  }

  fun isStartOnBootEnabled(): Boolean = prefs.getBoolean(KEY_START_ON_BOOT, true)

  fun setStartOnBootEnabled(enabled: Boolean) {
    prefs.edit().putBoolean(KEY_START_ON_BOOT, enabled).commit()
  }

  fun isKeepCpuAwakeEnabled(): Boolean {
    return if (prefs.contains(KEY_WAKE_LOCK_ENABLED)) {
      prefs.getBoolean(KEY_WAKE_LOCK_ENABLED, true)
    } else {
      prefs.getBoolean(LEGACY_KEY_KEEP_CPU_AWAKE, true)
    }
  }

  fun setKeepCpuAwakeEnabled(enabled: Boolean) {
    prefs.edit().putBoolean(KEY_WAKE_LOCK_ENABLED, enabled).commit()
  }

  fun isKeepWifiHighPerfEnabled(): Boolean = prefs.getBoolean(KEY_KEEP_WIFI_HIGH_PERF, true)

  fun setKeepWifiHighPerfEnabled(enabled: Boolean) {
    prefs.edit().putBoolean(KEY_KEEP_WIFI_HIGH_PERF, enabled).commit()
  }

  fun isKeepScreenAwakeEnabled(): Boolean = prefs.getBoolean(KEY_KEEP_SCREEN_AWAKE, false)

  fun setKeepScreenAwakeEnabled(enabled: Boolean) {
    prefs.edit().putBoolean(KEY_KEEP_SCREEN_AWAKE, enabled).commit()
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

    const val DEFAULT_PORT = 8080
    const val MIN_PORT = 1024
    const val MAX_PORT = 65535
    const val BIND_ALL_INTERFACES = "0.0.0.0"

    fun hasSharedStorageWriteAccess(context: Context): Boolean {
      return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        runCatching { Environment.isExternalStorageManager() }.getOrDefault(false)
      } else {
        val readOk =
          ContextCompat.checkSelfPermission(context, Manifest.permission.READ_EXTERNAL_STORAGE) ==
            PackageManager.PERMISSION_GRANTED
        val writeOk =
          Build.VERSION.SDK_INT > Build.VERSION_CODES.Q ||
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
