package com.example

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.TrafficStats
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.PowerManager
import android.os.Process
import android.os.StatFs
import android.os.SystemClock
import com.example.lanfilebox.ThumbnailManager
import java.io.File
import java.util.Locale

data class DeviceStats(
  val batteryPercent: Int,
  val isCharging: Boolean,
  val usedBytes: Long,
  val freeBytes: Long,
  val totalBytes: Long,
  val usedPercent: Int,
  val batteryTempC: Float = 0f,
  val batteryVoltageMv: Int = 0,
  val batteryHealth: String = "Unknown",
  val ramUsedBytes: Long = 0L,
  val ramAvailBytes: Long = 0L,
  val ramTotalBytes: Long = 0L,
  val ramUsedPercent: Int = 0,
  val thermalStatus: String = "Normal",
  val deviceUptimeMs: Long = 0L,
  val wifiConnected: Boolean = false,
  val wifiSignalDbm: Int = -127,
  val wifiSignalLevel: Int = 0,
  val wifiLinkMbps: Int = 0,
  val wifiFreqMhz: Int = 0,
  val cpuCores: Int = Runtime.getRuntime().availableProcessors().coerceAtLeast(1),
  val cpuLoadPercent: Int = 0,
  val rxBytesPerSec: Long = 0L,
  val txBytesPerSec: Long = 0L,
  val deviceModel: String = Build.MODEL.orEmpty().ifBlank { "Android Host" },
) {
  fun formattedStorageSummary(): String {
    return "${formatBytes(usedBytes)} / ${formatBytes(totalBytes)} (${formatBytes(freeBytes)} free)"
  }

  fun formattedRamSummary(): String {
    return if (ramTotalBytes > 0L) {
      "${formatBytes(ramUsedBytes)} / ${formatBytes(ramTotalBytes)} ($ramUsedPercent%)"
    } else {
      "Unavailable"
    }
  }

  fun formattedWifiSummary(): String {
    if (!wifiConnected) return "Disconnected / Cellular"
    val band = if (wifiFreqMhz >= 4900) "5 GHz" else if (wifiFreqMhz > 0) "2.4 GHz" else "Wi-Fi"
    val speed = if (wifiLinkMbps > 0) " • $wifiLinkMbps Mbps" else ""
    val dbm = if (wifiSignalDbm > -120) " • $wifiSignalDbm dBm" else ""
    return "$band$speed$dbm"
  }

  companion object {
    fun formatBytes(bytes: Long): String {
      if (bytes < 0L) return "-"
      if (bytes < 1024L) return "$bytes B"
      val kb = bytes / 1024.0
      if (kb < 1024.0) return String.format(Locale.US, "%.1f KB", kb)
      val mb = kb / 1024.0
      if (mb < 1024.0) return String.format(Locale.US, "%.1f MB", mb)
      val gb = mb / 1024.0
      return String.format(Locale.US, "%.2f GB", gb)
    }

    fun formatRateBytes(bytesPerSec: Long): String {
      return "${formatBytes(bytesPerSec.coerceAtLeast(0L))}/s"
    }

    fun formatDuration(ms: Long): String {
      if (ms <= 0L) return "0s"
      val totalSec = ms / 1000L
      val days = totalSec / 86400L
      val hours = (totalSec % 86400L) / 3600L
      val mins = (totalSec % 3600L) / 60L
      val secs = totalSec % 60L
      return when {
        days > 0L -> "${days}d ${hours}h ${mins}m"
        hours > 0L -> "${hours}h ${mins}m ${secs}s"
        mins > 0L -> "${mins}m ${secs}s"
        else -> "${secs}s"
      }
    }
  }
}

class DeviceStatsProvider(private val context: Context) {

  private var lastWallSampleMs: Long = 0L
  private var lastCpuElapsedMs: Long = 0L
  private var lastRxBytes: Long = -1L
  private var lastTxBytes: Long = -1L
  private var lastNetSampleMs: Long = 0L

  fun getStats(rootDir: File? = null): DeviceStats {
    val bat = readBatteryInfo()
    val storage = readStorageInfo(rootDir)
    val ram = readRamInfo()
    val wifi = readWifiInfo()
    val thermal = readThermalStatus()
    val cpu = readCpuInfo()
    val netRates = readNetworkRates()
    val uptime = SystemClock.elapsedRealtime().coerceAtLeast(0L)
    val model =
      listOfNotNull(
          Build.MANUFACTURER?.takeIf { it.isNotBlank() },
          Build.MODEL?.takeIf { it.isNotBlank() },
        )
        .distinct()
        .joinToString(" ")
        .ifBlank { "Android Host" }

    return DeviceStats(
      batteryPercent = bat.percent,
      isCharging = bat.charging,
      usedBytes = storage.used,
      freeBytes = storage.free,
      totalBytes = storage.total,
      usedPercent = storage.usedPct,
      batteryTempC = bat.tempC,
      batteryVoltageMv = bat.voltageMv,
      batteryHealth = bat.health,
      ramUsedBytes = ram.usedBytes,
      ramAvailBytes = ram.availBytes,
      ramTotalBytes = ram.totalBytes,
      ramUsedPercent = ram.usedPercent,
      thermalStatus = thermal,
      deviceUptimeMs = uptime,
      wifiConnected = wifi.connected,
      wifiSignalDbm = wifi.dbm,
      wifiSignalLevel = wifi.level,
      wifiLinkMbps = wifi.linkMbps,
      wifiFreqMhz = wifi.freqMhz,
      cpuCores = cpu.cores,
      cpuLoadPercent = cpu.loadPercent,
      rxBytesPerSec = netRates.rxPerSec,
      txBytesPerSec = netRates.txPerSec,
      deviceModel = model,
    )
  }

  fun toStatsJson(
    rootDir: File? = null,
    runtime: ServerRuntimeState = ServerRuntimeBus.state.value,
    thumbStats: ThumbnailManager.CacheStats = ThumbnailManager.getCacheStats(context.cacheDir),
    prefs: ServerPreferences = ServerPreferences(context),
  ): String {
    val stats = getStats(rootDir)
    val tempFormatted = String.format(Locale.US, "%.1f", stats.batteryTempC)
    val serverUptime = runtime.currentUptimeMs()
    val pinLockEnabled = prefs.isPinLockActive()
    val lowBatThreshold = prefs.getLowBatteryThresholdPercent()
    val lowBatAction = prefs.getLowBatteryAction()
    return buildString(700) {
      append('{')
      append("\"deviceModel\":\"").append(escapeJson(stats.deviceModel)).append('"')
      append(",\"batteryPercent\":").append(stats.batteryPercent)
      append(",\"isCharging\":").append(stats.isCharging)
      append(",\"batteryTempC\":").append(tempFormatted)
      append(",\"batteryVoltageMv\":").append(stats.batteryVoltageMv)
      append(",\"batteryHealth\":\"").append(escapeJson(stats.batteryHealth)).append('"')
      append(",\"usedBytes\":").append(stats.usedBytes)
      append(",\"freeBytes\":").append(stats.freeBytes)
      append(",\"totalBytes\":").append(stats.totalBytes)
      append(",\"usedPercent\":").append(stats.usedPercent)
      append(",\"ramUsedBytes\":").append(stats.ramUsedBytes)
      append(",\"ramAvailBytes\":").append(stats.ramAvailBytes)
      append(",\"ramTotalBytes\":").append(stats.ramTotalBytes)
      append(",\"ramUsedPercent\":").append(stats.ramUsedPercent)
      append(",\"cpuCores\":").append(stats.cpuCores)
      append(",\"cpuLoadPercent\":").append(stats.cpuLoadPercent)
      append(",\"rxBytesPerSec\":").append(stats.rxBytesPerSec)
      append(",\"txBytesPerSec\":").append(stats.txBytesPerSec)
      append(",\"rxRateLabel\":\"").append(escapeJson(DeviceStats.formatRateBytes(stats.rxBytesPerSec))).append('"')
      append(",\"txRateLabel\":\"").append(escapeJson(DeviceStats.formatRateBytes(stats.txBytesPerSec))).append('"')
      append(",\"thermalStatus\":\"").append(escapeJson(stats.thermalStatus)).append('"')
      append(",\"deviceUptimeMs\":").append(stats.deviceUptimeMs)
      append(",\"deviceUptimeLabel\":\"").append(escapeJson(DeviceStats.formatDuration(stats.deviceUptimeMs))).append('"')
      append(",\"serverUptimeMs\":").append(serverUptime)
      append(",\"serverUptimeLabel\":\"").append(escapeJson(DeviceStats.formatDuration(serverUptime))).append('"')
      append(",\"wifiConnected\":").append(stats.wifiConnected)
      append(",\"wifiSignalDbm\":").append(stats.wifiSignalDbm)
      append(",\"wifiSignalLevel\":").append(stats.wifiSignalLevel)
      append(",\"wifiLinkMbps\":").append(stats.wifiLinkMbps)
      append(",\"wifiFreqMhz\":").append(stats.wifiFreqMhz)
      append(",\"wifiSummary\":\"").append(escapeJson(stats.formattedWifiSummary())).append('"')
      append(",\"requestsHandled\":").append(runtime.requestsHandled)
      append(",\"bytesServed\":").append(runtime.bytesServed)
      append(",\"thumbCacheFiles\":").append(thumbStats.fileCount)
      append(",\"thumbCacheBytes\":").append(thumbStats.totalBytes)
      append(",\"pinLockEnabled\":").append(pinLockEnabled)
      append(",\"geminiEnabled\":").append(prefs.isGeminiEnabled())
      append(",\"primaryIp\":\"").append(escapeJson(runtime.primaryIp)).append('"')
      append(",\"port\":").append(runtime.port)
      append(",\"capabilityTier\":\"STANDARD\"")
      append(",\"lowBatteryThresholdPercent\":").append(lowBatThreshold)
      append(",\"lowBatteryAction\":\"").append(escapeJson(lowBatAction)).append('"')
      append(",\"recentRequests\":[")
      runtime.recentRequests.forEachIndexed { idx, req ->
        if (idx > 0) append(',')
        append("{\"time\":\"").append(escapeJson(req.time)).append('"')
        append(",\"method\":\"").append(escapeJson(req.method)).append('"')
        append(",\"path\":\"").append(escapeJson(req.path)).append('"')
        append(",\"status\":").append(req.statusCode)
        append(",\"bytes\":").append(req.bytes).append('}')
      }
      append("]}")
    }
  }

  private data class BatteryInfo(
    val percent: Int,
    val charging: Boolean,
    val tempC: Float,
    val voltageMv: Int,
    val health: String,
  )

  private fun readBatteryInfo(): BatteryInfo {
    val batteryIntent: Intent? =
      try {
        context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
      } catch (_: Exception) {
        null
      }

    var pct = -1
    var charging = false
    var tempC = 0f
    var voltageMv = 0
    var health = "Normal"

    if (batteryIntent != null) {
      val level = batteryIntent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
      val scale = batteryIntent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
      if (level >= 0 && scale > 0) {
        pct = ((level * 100f) / scale).toInt().coerceIn(0, 100)
      }
      val status = batteryIntent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
      charging =
        status == BatteryManager.BATTERY_STATUS_CHARGING ||
          status == BatteryManager.BATTERY_STATUS_FULL
      val rawTemp = batteryIntent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0)
      if (rawTemp > 0) tempC = rawTemp / 10f
      val rawVolt = batteryIntent.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0)
      if (rawVolt > 0) voltageMv = rawVolt
      health =
        when (batteryIntent.getIntExtra(BatteryManager.EXTRA_HEALTH, BatteryManager.BATTERY_HEALTH_UNKNOWN)) {
          BatteryManager.BATTERY_HEALTH_GOOD -> "Good"
          BatteryManager.BATTERY_HEALTH_OVERHEAT -> "Overheat"
          BatteryManager.BATTERY_HEALTH_DEAD -> "Dead"
          BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> "Over Voltage"
          BatteryManager.BATTERY_HEALTH_COLD -> "Cold"
          BatteryManager.BATTERY_HEALTH_UNSPECIFIED_FAILURE -> "Failure"
          else -> "Normal"
        }
    }

    if (pct < 0) {
      val bm = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
      if (bm != null) {
        val prop = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        if (prop in 0..100) {
          pct = prop
        }
        charging = charging || bm.isCharging
      }
    }

    return BatteryInfo(
      percent = if (pct >= 0) pct else 100,
      charging = charging,
      tempC = tempC,
      voltageMv = voltageMv,
      health = health,
    )
  }

  private data class RamInfo(
    val usedBytes: Long,
    val availBytes: Long,
    val totalBytes: Long,
    val usedPercent: Int,
  )

  private fun readRamInfo(): RamInfo {
    val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
      ?: return RamInfo(0L, 0L, 0L, 0)
    val memInfo = ActivityManager.MemoryInfo()
    return try {
      am.getMemoryInfo(memInfo)
      val total = memInfo.totalMem.coerceAtLeast(0L)
      val avail = memInfo.availMem.coerceIn(0L, total)
      val used = (total - avail).coerceAtLeast(0L)
      val pct =
        if (total > 0L) ((used.toDouble() / total.toDouble()) * 100.0).toInt().coerceIn(0, 100)
        else 0
      RamInfo(used, avail, total, pct)
    } catch (_: Exception) {
      RamInfo(0L, 0L, 0L, 0)
    }
  }

  private fun readThermalStatus(): String {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return "Normal"
    val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return "Normal"
    return try {
      when (pm.currentThermalStatus) {
        PowerManager.THERMAL_STATUS_NONE -> "Nominal"
        PowerManager.THERMAL_STATUS_LIGHT -> "Warm"
        PowerManager.THERMAL_STATUS_MODERATE -> "Moderate"
        PowerManager.THERMAL_STATUS_SEVERE -> "Hot"
        PowerManager.THERMAL_STATUS_CRITICAL -> "Critical"
        PowerManager.THERMAL_STATUS_EMERGENCY -> "Emergency"
        PowerManager.THERMAL_STATUS_SHUTDOWN -> "Thermal Shutdown"
        else -> "Nominal"
      }
    } catch (_: Exception) {
      "Normal"
    }
  }

  private data class WifiMetricInfo(
    val connected: Boolean,
    val dbm: Int,
    val level: Int,
    val linkMbps: Int,
    val freqMhz: Int,
  )

  @Suppress("DEPRECATION")
  private fun readWifiInfo(): WifiMetricInfo {
    return try {
      val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
      var wifiTransport = false
      var info: WifiInfo? = null
      if (cm != null) {
        val active = cm.activeNetwork
        val caps = if (active != null) cm.getNetworkCapabilities(active) else null
        if (caps != null && caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) {
          wifiTransport = true
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            info = caps.transportInfo as? WifiInfo
          }
        }
      }
      val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
      if (info == null && wm != null && wm.isWifiEnabled) {
        info = runCatching { wm.connectionInfo }.getOrNull()
      }
      val rssi = info?.rssi ?: -127
      val validRssi = rssi in -119..-1
      val link = info?.linkSpeed?.takeIf { it > 0 } ?: 0
      val freq = info?.frequency?.takeIf { it > 0 } ?: 0
      val connected = wifiTransport || validRssi || link > 0
      val level =
        if (validRssi) {
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && wm != null) {
            runCatching { wm.calculateSignalLevel(rssi) }.getOrDefault(computeSignalBars(rssi))
          } else {
            computeSignalBars(rssi)
          }
        } else {
          0
        }
      WifiMetricInfo(
        connected = connected,
        dbm = rssi,
        level = level.coerceIn(0, 4),
        linkMbps = link,
        freqMhz = freq,
      )
    } catch (_: Exception) {
      WifiMetricInfo(false, -127, 0, 0, 0)
    }
  }

  private fun computeSignalBars(rssi: Int): Int {
    return when {
      rssi >= -55 -> 4
      rssi >= -67 -> 3
      rssi >= -78 -> 2
      rssi >= -88 -> 1
      else -> 0
    }
  }

  private data class StorageQuad(
    val used: Long,
    val free: Long,
    val total: Long,
    val usedPct: Int,
  )

  private fun readStorageInfo(rootDir: File?): StorageQuad {
    val candidate =
      when {
        rootDir != null && rootDir.exists() -> rootDir
        Environment.getExternalStorageDirectory().exists() ->
          Environment.getExternalStorageDirectory()
        else -> context.filesDir
      }

    return try {
      val stat = StatFs(candidate.absolutePath)
      val total = stat.totalBytes
      val free = stat.availableBytes
      val used = (total - free).coerceAtLeast(0L)
      val pct =
        if (total > 0L) {
          ((used.toDouble() / total.toDouble()) * 100.0).toInt().coerceIn(0, 100)
        } else {
          0
        }
      StorageQuad(used = used, free = free, total = total, usedPct = pct)
    } catch (_: Exception) {
      StorageQuad(used = 0L, free = 0L, total = 0L, usedPct = 0)
    }
  }

  private data class CpuInfo(val cores: Int, val loadPercent: Int)

  private fun readCpuInfo(): CpuInfo {
    val cores = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)
    val nowWall = SystemClock.elapsedRealtime()
    val nowCpu = runCatching { Process.getElapsedCpuTime() }.getOrDefault(0L)
    var loadPct = 0

    if (lastWallSampleMs > 0L && nowWall > lastWallSampleMs && nowCpu >= lastCpuElapsedMs) {
      val wallDelta = (nowWall - lastWallSampleMs).coerceAtLeast(1L)
      val cpuDelta = (nowCpu - lastCpuElapsedMs).coerceAtLeast(0L)
      loadPct = ((cpuDelta.toDouble() / (wallDelta.toDouble() * cores)) * 100.0).toInt().coerceIn(0, 100)
    }
    lastWallSampleMs = nowWall
    lastCpuElapsedMs = nowCpu

    if (loadPct == 0) {
      // Fallback: check current CPU frequency scaling ratio if readable on device
      val curFreq = readLongSysFile("/sys/devices/system/cpu/cpu0/cpufreq/scaling_cur_freq")
      val maxFreq = readLongSysFile("/sys/devices/system/cpu/cpu0/cpufreq/cpuinfo_max_freq")
      if (curFreq > 0L && maxFreq > 0L && maxFreq >= curFreq) {
        loadPct = ((curFreq.toDouble() / maxFreq.toDouble()) * 100.0).toInt().coerceIn(1, 100)
      }
    }

    return CpuInfo(cores = cores, loadPercent = loadPct)
  }

  private fun readLongSysFile(path: String): Long {
    return runCatching { File(path).takeIf { it.canRead() }?.readText()?.trim()?.toLongOrNull() ?: 0L }
      .getOrDefault(0L)
  }

  private data class NetRateInfo(val rxPerSec: Long, val txPerSec: Long)

  private fun readNetworkRates(): NetRateInfo {
    val nowMs = SystemClock.elapsedRealtime()
    val rxTotal = runCatching { TrafficStats.getTotalRxBytes() }.getOrDefault(-1L)
    val txTotal = runCatching { TrafficStats.getTotalTxBytes() }.getOrDefault(-1L)
    if (rxTotal < 0L || txTotal < 0L) {
      return NetRateInfo(0L, 0L)
    }
    var rxRate = 0L
    var txRate = 0L
    if (lastNetSampleMs > 0L && nowMs > lastNetSampleMs && lastRxBytes >= 0L && lastTxBytes >= 0L) {
      val dtMs = (nowMs - lastNetSampleMs).coerceAtLeast(1L)
      val dRx = (rxTotal - lastRxBytes).coerceAtLeast(0L)
      val dTx = (txTotal - lastTxBytes).coerceAtLeast(0L)
      rxRate = (dRx * 1000L) / dtMs
      txRate = (dTx * 1000L) / dtMs
    }
    lastNetSampleMs = nowMs
    lastRxBytes = rxTotal
    lastTxBytes = txTotal
    return NetRateInfo(rxPerSec = rxRate, txPerSec = txRate)
  }

  private fun escapeJson(value: String): String {
    val sb = StringBuilder(value.length + 8)
    for (ch in value) {
      when (ch) {
        '\\' -> sb.append("\\\\")
        '"' -> sb.append("\\\"")
        '\n' -> sb.append("\\n")
        '\r' -> sb.append("\\r")
        '\t' -> sb.append("\\t")
        else -> sb.append(ch)
      }
    }
    return sb.toString()
  }
}
