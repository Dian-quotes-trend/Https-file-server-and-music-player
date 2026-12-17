package com.example

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Environment
import android.os.StatFs
import java.io.File
import java.util.Locale

data class DeviceStats(
  val batteryPercent: Int,
  val isCharging: Boolean,
  val usedBytes: Long,
  val freeBytes: Long,
  val totalBytes: Long,
  val usedPercent: Int,
) {
  fun formattedStorageSummary(): String {
    return "${formatBytes(usedBytes)} / ${formatBytes(totalBytes)} (${formatBytes(freeBytes)} free)"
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
  }
}

class DeviceStatsProvider(private val context: Context) {

  fun getStats(rootDir: File? = null): DeviceStats {
    val (batteryPct, isCharging) = readBatteryInfo()
    val (used, free, total, usedPct) = readStorageInfo(rootDir)
    return DeviceStats(
      batteryPercent = batteryPct,
      isCharging = isCharging,
      usedBytes = used,
      freeBytes = free,
      totalBytes = total,
      usedPercent = usedPct,
    )
  }

  private fun readBatteryInfo(): Pair<Int, Boolean> {
    val batteryIntent: Intent? =
      try {
        context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
      } catch (_: Exception) {
        null
      }

    var pct = -1
    var charging = false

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

    return Pair(if (pct >= 0) pct else 100, charging)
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
}
