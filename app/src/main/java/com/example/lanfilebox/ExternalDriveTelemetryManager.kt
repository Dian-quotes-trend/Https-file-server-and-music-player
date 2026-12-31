package com.example.lanfilebox

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.provider.DocumentsContract
import com.example.DeviceStats
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

enum class DriveHealthLevel { HEALTHY, WARNING, CRITICAL }

data class DriveHealthAssessment(
  val level: DriveHealthLevel,
  val headline: String,
  val alerts: List<String> = emptyList(),
)

data class DriveBenchmarkRecord(
  val readMBps: Double? = null,
  val writeMBps: Double? = null,
  val testBytes: Long = 0L,
  val measuredAtMs: Long = 0L,
  val note: String = "",
  val tempC: Float? = null,
) {
  fun formattedRead(): String =
    readMBps?.let { String.format(Locale.US, "%.1f MB/s", it) } ?: "—"

  fun formattedWrite(): String =
    writeMBps?.let { String.format(Locale.US, "%.1f MB/s", it) } ?: "—"
}

data class DriveTemperatureReading(
  val tempC: Float?,
  val sourceLabel: String,
  val thermalState: String,
  val isDedicatedSensor: Boolean,
) {
  fun formattedChipText(): String {
    return if (tempC != null && tempC > 0f) {
      String.format(Locale.US, "%.1f °C • %s", tempC, sourceLabel)
    } else {
      "Thermal: $thermalState"
    }
  }
}

data class DriveBenchmarkResult(
  val volumeId: String,
  val isRunning: Boolean = false,
  val readMBps: Double? = null,
  val writeMBps: Double? = null,
  val testBytes: Long = 0L,
  val measuredAtMs: Long = 0L,
  val note: String = "",
  val error: String? = null,
) {
  fun formattedRead(): String =
    readMBps?.let { String.format(Locale.US, "%.1f MB/s", it) } ?: "—"

  fun formattedWrite(): String =
    writeMBps?.let { String.format(Locale.US, "%.1f MB/s", it) } ?: "—"
}

/**
 * Probes thermal sensors and runs real sequential Read/Write speed benchmarks
 * on mounted external USB OTG and SD card volumes (both direct File and SAF).
 */
object ExternalDriveTelemetryManager {
  private const val DEFAULT_BENCHMARK_BYTES = 4L * 1024L * 1024L
  private const val COMPACT_BENCHMARK_BYTES = 1L * 1024L * 1024L
  private const val MIN_FREE_FOR_BENCHMARK_BYTES = 4L * 1024L * 1024L
  private const val FULL_BENCHMARK_FREE_THRESHOLD = 24L * 1024L * 1024L
  private const val READ_ONLY_SAMPLE_CAP_BYTES = 8L * 1024L * 1024L
  private const val MIN_READ_ONLY_SAMPLE_BYTES = 64L * 1024L
  private const val IO_CHUNK_BYTES = 64 * 1024
  private const val PREFS_NAME = "lan_filebox_drive_telemetry"
  private const val KEY_HISTORY_JSON = "drive_benchmark_history_v1"
  private const val MAX_HISTORY_PER_VOLUME = 10

  private val volumeMutexes = ConcurrentHashMap<String, Mutex>()
  private val loadLock = Any()
  @Volatile private var historyLoaded = false

  private val _benchmarks = MutableStateFlow<Map<String, DriveBenchmarkResult>>(emptyMap())
  val benchmarks: StateFlow<Map<String, DriveBenchmarkResult>> = _benchmarks.asStateFlow()

  private val _benchmarkHistory = MutableStateFlow<Map<String, List<DriveBenchmarkRecord>>>(emptyMap())
  val benchmarkHistory: StateFlow<Map<String, List<DriveBenchmarkRecord>>> = _benchmarkHistory.asStateFlow()

  private val _temperatures = MutableStateFlow<Map<String, DriveTemperatureReading>>(emptyMap())
  val temperatures: StateFlow<Map<String, DriveTemperatureReading>> = _temperatures.asStateFlow()

  fun ensureLoaded(context: Context) {
    if (historyLoaded) return
    synchronized(loadLock) {
      if (historyLoaded) return
      val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      val raw = prefs.getString(KEY_HISTORY_JSON, null)
      if (!raw.isNullOrBlank()) {
        val parsed = deserializeHistory(raw)
        if (parsed.isNotEmpty()) {
          _benchmarkHistory.value = parsed
          _benchmarks.update { existing ->
            val merged = existing.toMutableMap()
            parsed.forEach { (volId, list) ->
              if (!merged.containsKey(volId) && list.isNotEmpty()) {
                val latest = list.first()
                merged[volId] =
                  DriveBenchmarkResult(
                    volumeId = volId,
                    readMBps = latest.readMBps,
                    writeMBps = latest.writeMBps,
                    testBytes = latest.testBytes,
                    measuredAtMs = latest.measuredAtMs,
                    note = latest.note,
                  )
              }
            }
            merged
          }
        }
      }
      historyLoaded = true
    }
  }

  fun clearHistory(context: Context, volumeId: String) {
    ensureLoaded(context)
    val updated = _benchmarkHistory.value - volumeId
    _benchmarkHistory.value = updated
    persistHistory(context, updated)
  }

  private fun appendHistory(context: Context, result: DriveBenchmarkResult, tempC: Float?) {
    if (result.error != null || (result.readMBps == null && result.writeMBps == null)) return
    ensureLoaded(context)
    val record =
      DriveBenchmarkRecord(
        readMBps = result.readMBps,
        writeMBps = result.writeMBps,
        testBytes = result.testBytes,
        measuredAtMs = if (result.measuredAtMs > 0L) result.measuredAtMs else System.currentTimeMillis(),
        note = result.note,
        tempC = tempC,
      )
    val currentList = _benchmarkHistory.value[result.volumeId].orEmpty()
    val nextList = (listOf(record) + currentList).take(MAX_HISTORY_PER_VOLUME)
    val updated = _benchmarkHistory.value + (result.volumeId to nextList)
    _benchmarkHistory.value = updated
    persistHistory(context, updated)
  }

  private fun persistHistory(context: Context, map: Map<String, List<DriveBenchmarkRecord>>) {
    runCatching {
      val root = JSONObject()
      map.forEach { (volId, records) ->
        val arr = JSONArray()
        records.forEach { r ->
          val obj = JSONObject()
          if (r.readMBps != null) obj.put("r", r.readMBps)
          if (r.writeMBps != null) obj.put("w", r.writeMBps)
          obj.put("b", r.testBytes)
          obj.put("t", r.measuredAtMs)
          obj.put("n", r.note)
          if (r.tempC != null) obj.put("c", r.tempC.toDouble())
          arr.put(obj)
        }
        root.put(volId, arr)
      }
      context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        .edit()
        .putString(KEY_HISTORY_JSON, root.toString())
        .apply()
    }
  }

  internal fun deserializeHistory(rawJson: String): Map<String, List<DriveBenchmarkRecord>> =
    runCatching {
      val root = JSONObject(rawJson)
      val out = linkedMapOf<String, List<DriveBenchmarkRecord>>()
      val keys = root.keys()
      while (keys.hasNext()) {
        val volId = keys.next()
        val arr = root.optJSONArray(volId) ?: continue
        val list = mutableListOf<DriveBenchmarkRecord>()
        for (i in 0 until arr.length()) {
          val obj = arr.optJSONObject(i) ?: continue
          val read = if (obj.has("r") && !obj.isNull("r")) obj.optDouble("r").takeIf { !it.isNaN() && it >= 0.0 } else null
          val write = if (obj.has("w") && !obj.isNull("w")) obj.optDouble("w").takeIf { !it.isNaN() && it >= 0.0 } else null
          val temp = if (obj.has("c") && !obj.isNull("c")) obj.optDouble("c").toFloat().takeIf { !it.isNaN() } else null
          list +=
            DriveBenchmarkRecord(
              readMBps = read,
              writeMBps = write,
              testBytes = obj.optLong("b", 0L),
              measuredAtMs = obj.optLong("t", 0L),
              note = obj.optString("n", ""),
              tempC = temp,
            )
        }
        if (list.isNotEmpty()) out[volId] = list.take(MAX_HISTORY_PER_VOLUME)
      }
      out
    }.getOrDefault(emptyMap())

  fun computeTrendDeltaPercent(current: Double?, previous: Double?): Int? {
    if (current == null || previous == null || previous <= 0.05) return null
    val pct = (((current - previous) / previous) * 100.0).toInt()
    return pct.coerceIn(-99, 999)
  }

  fun evaluateDriveHealth(
    volume: StorageVolumeInfo,
    temperature: DriveTemperatureReading?,
    benchmark: DriveBenchmarkResult?,
    history: List<DriveBenchmarkRecord>,
  ): DriveHealthAssessment {
    val alerts = mutableListOf<String>()
    var level = DriveHealthLevel.HEALTHY

    fun elevate(next: DriveHealthLevel, message: String) {
      alerts += message
      if (next.ordinal > level.ordinal) level = next
    }

    // 1. Thermal checks
    val tempC = temperature?.tempC
    val thermalState = temperature?.thermalState?.lowercase(Locale.US).orEmpty()
    when {
      tempC != null && tempC >= 45f ->
        elevate(DriveHealthLevel.CRITICAL, String.format(Locale.US, "High temp (%.1f °C) — let drive cool before heavy writes", tempC))
      thermalState.contains("critical") || thermalState.contains("emergency") || thermalState.contains("shutdown") ->
        elevate(DriveHealthLevel.CRITICAL, "System thermal status is $thermalState")
      tempC != null && tempC >= 39f ->
        elevate(DriveHealthLevel.WARNING, String.format(Locale.US, "Drive is warm (%.1f °C)", tempC))
      thermalState.contains("severe") || thermalState.contains("hot") ->
        elevate(DriveHealthLevel.WARNING, "Elevated thermal status ($thermalState)")
    }

    // 2. Free storage space checks
    if (volume.totalBytes > 0L) {
      when {
        volume.freePercent <= 5 ->
          elevate(DriveHealthLevel.CRITICAL, "Critically low space (${volume.freePercent}% free)")
        volume.freePercent <= 15 ->
          elevate(DriveHealthLevel.WARNING, "Low free space (${volume.freePercent}% free)")
      }
    }

    // 3. Benchmark error check
    if (!benchmark?.error.isNullOrBlank()) {
      elevate(DriveHealthLevel.WARNING, "Last speed test failed: ${benchmark?.error}")
    }

    // 4. Speed degradation check against best recorded history (requires >= 2 runs)
    if (history.size >= 2) {
      val latest = history.first()
      val priorBestRead = history.drop(1).mapNotNull { it.readMBps }.maxOrNull()
      val priorBestWrite = history.drop(1).mapNotNull { it.writeMBps }.maxOrNull()
      if (latest.writeMBps != null && priorBestWrite != null && priorBestWrite >= 1.0 && latest.writeMBps < priorBestWrite * 0.55) {
        val dropPct = (((priorBestWrite - latest.writeMBps) / priorBestWrite) * 100.0).toInt()
        elevate(DriveHealthLevel.WARNING, "Write speed down $dropPct% vs best — check cable or port")
      } else if (latest.readMBps != null && priorBestRead != null && priorBestRead >= 1.0 && latest.readMBps < priorBestRead * 0.55) {
        val dropPct = (((priorBestRead - latest.readMBps) / priorBestRead) * 100.0).toInt()
        elevate(DriveHealthLevel.WARNING, "Read speed down $dropPct% vs best — check connection")
      }
    }

    val headline =
      when (level) {
        DriveHealthLevel.CRITICAL -> "Critical Alert"
        DriveHealthLevel.WARNING -> "Health Warning"
        DriveHealthLevel.HEALTHY -> "Healthy"
      }
    return DriveHealthAssessment(level = level, headline = headline, alerts = alerts)
  }

  fun normalizeThermalRawValue(rawValue: Double): Float? {
    if (rawValue.isNaN() || rawValue.isInfinite() || rawValue == 0.0) return null
    val celsius =
      when {
        kotlin.math.abs(rawValue) >= 1000.0 -> (rawValue / 1000.0).toFloat()
        kotlin.math.abs(rawValue) >= 150.0 -> (rawValue / 10.0).toFloat()
        else -> rawValue.toFloat()
      }
    return if (celsius in -20.0f..110.0f) celsius else null
  }

  fun classifySensorPriority(typeName: String): Int {
    val t = typeName.trim().lowercase(Locale.US)
    if (t.isEmpty()) return 0
    val storageOrUsb =
      listOf("usb", "otg", "sdcard", "sd_card", "mmc", "ufs", "emmc", "flash", "storage", "nvme", "scsi")
    if (storageOrUsb.any { t.contains(it) }) return 3
    val portOrPower = listOf("typec", "port", "chg", "charger", "pmic", "conn")
    if (portOrPower.any { t.contains(it) }) return 2
    val boardOrSkin = listOf("skin", "board", "quiet", "batt", "battery", "xo_therm")
    if (boardOrSkin.any { t.contains(it) }) return 1
    return 0
  }

  fun computeSpeedMBps(bytes: Long, elapsedNanos: Long): Double {
    if (bytes <= 0L || elapsedNanos <= 0L) return 0.0
    val seconds = elapsedNanos.toDouble() / 1_000_000_000.0
    val megabytes = bytes.toDouble() / (1024.0 * 1024.0)
    return (megabytes / seconds).coerceAtLeast(0.0)
  }

  fun readDriveTemperature(context: Context, volume: StorageVolumeInfo): DriveTemperatureReading {
    val appCtx = context.applicationContext
    val thermalState = readPowerManagerThermalStatus(appCtx)

    // Probe kernel thermal zones and hwmon sensors first for storage/USB-specific thermistors.
    var bestPriority = 0
    var bestTemp: Float? = null
    var bestLabel = ""

    fun considerCandidate(label: String, rawText: String?) {
      val parsed = rawText?.trim()?.toDoubleOrNull() ?: return
      val temp = normalizeThermalRawValue(parsed) ?: return
      val priority = classifySensorPriority(label)
      if (priority > bestPriority || (priority == bestPriority && priority > 0 && bestTemp == null)) {
        bestPriority = priority
        bestTemp = temp
        bestLabel = label
      }
    }

    // 1. /sys/block/sd* and mmcblk* device hwmon
    val blockDirs = runCatching { File("/sys/block").listFiles() }.getOrNull().orEmpty()
    for (blk in blockDirs) {
      val name = blk.name
      val matchUsb = volume.type == StorageVolumeType.USB_OTG && name.startsWith("sd")
      val matchSd = volume.type == StorageVolumeType.SD_CARD && name.startsWith("mmcblk")
      if (!matchUsb && !matchSd) continue
      val hwmonRoot = File(blk, "device/hwmon")
      val hwmons = runCatching { hwmonRoot.listFiles() }.getOrNull().orEmpty()
      for (hm in hwmons) {
        val raw = runCatching { File(hm, "temp1_input").readText() }.getOrNull()
        val label =
          if (volume.type == StorageVolumeType.USB_OTG) "USB Drive Sensor"
          else "SD Card Sensor"
        considerCandidate(label, raw)
      }
    }

    // 2. /sys/class/thermal/thermal_zone*
    val zones = runCatching { File("/sys/class/thermal").listFiles() }.getOrNull().orEmpty()
    for (zone in zones) {
      if (!zone.name.startsWith("thermal_zone")) continue
      val zType = runCatching { File(zone, "type").readText().trim() }.getOrNull().orEmpty()
      val zTemp = runCatching { File(zone, "temp").readText() }.getOrNull()
      if (zType.isNotEmpty() && zTemp != null) {
        considerCandidate(zType, zTemp)
      }
    }

    // 3. /sys/class/hwmon/hwmon*
    val hwmons = runCatching { File("/sys/class/hwmon").listFiles() }.getOrNull().orEmpty()
    for (hm in hwmons) {
      val hmName = runCatching { File(hm, "name").readText().trim() }.getOrNull().orEmpty()
      val raw = runCatching { File(hm, "temp1_input").readText() }.getOrNull()
      if (hmName.isNotEmpty() && raw != null) {
        considerCandidate(hmName, raw)
      }
    }

    val reading =
      if (bestTemp != null && bestPriority >= 2) {
        DriveTemperatureReading(
          tempC = bestTemp,
          sourceLabel =
            if (bestPriority >= 3) {
              if (volume.type == StorageVolumeType.USB_OTG) "USB Sensor" else "Storage Sensor"
            } else {
              "USB Port Sensor"
            },
          thermalState = thermalState,
          isDedicatedSensor = bestPriority >= 3,
        )
      } else {
        val batTemp = readBatteryTempC(appCtx) ?: bestTemp
        DriveTemperatureReading(
          tempC = batTemp,
          sourceLabel = if (batTemp != null) "Host Thermal ($thermalState)" else thermalState,
          thermalState = thermalState,
          isDedicatedSensor = false,
        )
      }

    _temperatures.update { it + (volume.id to reading) }
    return reading
  }

  fun refreshTemperaturesForVolumes(context: Context, volumes: List<StorageVolumeInfo>) {
    ensureLoaded(context)
    volumes
      .filter { it.type != StorageVolumeType.INTERNAL && it.readable }
      .forEach { vol -> readDriveTemperature(context, vol) }
  }

  suspend fun runBenchmark(
    context: Context,
    volume: StorageVolumeInfo,
  ): DriveBenchmarkResult {
    ensureLoaded(context)
    val mutex = volumeMutexes.getOrPut(volume.id) { Mutex() }
    return mutex.withLock {
      val existing = _benchmarks.value[volume.id]
      if (existing?.isRunning == true) return@withLock existing

      _benchmarks.update {
        it + (
          volume.id to
            DriveBenchmarkResult(
              volumeId = volume.id,
              isRunning = true,
              readMBps = existing?.readMBps,
              writeMBps = existing?.writeMBps,
              testBytes = existing?.testBytes ?: 0L,
              measuredAtMs = existing?.measuredAtMs ?: 0L,
              note = "Running benchmark…",
            )
          )
      }

      val result =
        withContext(Dispatchers.IO) {
          executeBenchmarkIo(context.applicationContext, volume)
        }
      val temp = readDriveTemperature(context, volume)
      _benchmarks.update { it + (volume.id to result) }
      appendHistory(context, result, temp.tempC)
      result
    }
  }

  private fun executeBenchmarkIo(
    context: Context,
    volume: StorageVolumeInfo,
  ): DriveBenchmarkResult {
    if (!volume.readable) {
      return DriveBenchmarkResult(
        volumeId = volume.id,
        error = "Grant drive access first to run speed benchmark.",
      )
    }

    // Decide whether we can write+read or only read.
    val canWriteFile =
      volume.accessSource != "saf" && volume.writable && volume.rootDir.exists() && volume.rootDir.canWrite()
    val safTreeUri = volume.treeUri?.let { runCatching { Uri.parse(it) }.getOrNull() }
    val canWriteSaf = volume.accessSource == "saf" && volume.writable && safTreeUri != null

    if (canWriteFile || canWriteSaf) {
      if (volume.totalBytes > 0L && volume.freeBytes < MIN_FREE_FOR_BENCHMARK_BYTES) {
        return DriveBenchmarkResult(
          volumeId = volume.id,
          error = "Insufficient free space (< 4 MB) for write benchmark.",
        )
      }
      val targetBytes =
        if (volume.totalBytes > 0L && volume.freeBytes < FULL_BENCHMARK_FREE_THRESHOLD) {
          COMPACT_BENCHMARK_BYTES
        } else {
          DEFAULT_BENCHMARK_BYTES
        }
      return if (canWriteFile) {
        benchmarkDirectFile(volume, targetBytes)
      } else {
        benchmarkSafTree(context, volume, safTreeUri!!, targetBytes)
      }
    }

    // Read-only fallback benchmark on an existing file.
    return if (volume.accessSource == "saf" && safTreeUri != null) {
      benchmarkSafReadOnly(context, volume, safTreeUri)
    } else {
      benchmarkDirectReadOnly(volume)
    }
  }

  private fun benchmarkDirectFile(volume: StorageVolumeInfo, targetBytes: Long): DriveBenchmarkResult {
    val tempFile = File(volume.rootDir, ".lanfilebox_bench_${UUID.randomUUID().toString().take(8)}.bin")
    val chunk = buildPatternChunk()
    return try {
      val writeStart = System.nanoTime()
      FileOutputStream(tempFile).use { fos ->
        var remaining = targetBytes
        while (remaining > 0L) {
          val n = minOf(chunk.size.toLong(), remaining).toInt()
          fos.write(chunk, 0, n)
          remaining -= n
        }
        fos.flush()
        runCatching { fos.fd.sync() }
      }
      val writeElapsed = (System.nanoTime() - writeStart).coerceAtLeast(1L)

      val readBuf = ByteArray(IO_CHUNK_BYTES)
      var totalRead = 0L
      val readStart = System.nanoTime()
      FileInputStream(tempFile).use { fis ->
        while (true) {
          val n = fis.read(readBuf)
          if (n <= 0) break
          totalRead += n
        }
      }
      val readElapsed = (System.nanoTime() - readStart).coerceAtLeast(1L)

      DriveBenchmarkResult(
        volumeId = volume.id,
        readMBps = computeSpeedMBps(totalRead, readElapsed),
        writeMBps = computeSpeedMBps(targetBytes, writeElapsed),
        testBytes = targetBytes,
        measuredAtMs = System.currentTimeMillis(),
        note = "${DeviceStats.formatBytes(targetBytes)} sequential I/O",
      )
    } catch (e: Throwable) {
      DriveBenchmarkResult(
        volumeId = volume.id,
        error = e.localizedMessage ?: "Benchmark failed on ${volume.label}.",
      )
    } finally {
      runCatching { tempFile.delete() }
    }
  }

  private fun benchmarkSafTree(
    context: Context,
    volume: StorageVolumeInfo,
    treeUri: Uri,
    targetBytes: Long,
  ): DriveBenchmarkResult {
    val cr = context.contentResolver
    val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
    val parentDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, rootDocId)
    val fileName = ".lanfilebox_bench_${UUID.randomUUID().toString().take(8)}.bin"
    var createdDocUri: Uri? = null
    val chunk = buildPatternChunk()

    return try {
      createdDocUri =
        DocumentsContract.createDocument(cr, parentDocUri, "application/octet-stream", fileName)
          ?: return DriveBenchmarkResult(
            volumeId = volume.id,
            error = "Drive provider refused temporary benchmark file.",
          )

      val writeStart = System.nanoTime()
      val pfd = runCatching { cr.openFileDescriptor(createdDocUri, "rw") }.getOrNull()
      if (pfd != null) {
        pfd.use { descriptor ->
          FileOutputStream(descriptor.fileDescriptor).use { fos ->
            var remaining = targetBytes
            while (remaining > 0L) {
              val n = minOf(chunk.size.toLong(), remaining).toInt()
              fos.write(chunk, 0, n)
              remaining -= n
            }
            fos.flush()
            runCatching { descriptor.fileDescriptor.sync() }
          }
        }
      } else {
        cr.openOutputStream(createdDocUri, "wt")?.use { out ->
          var remaining = targetBytes
          while (remaining > 0L) {
            val n = minOf(chunk.size.toLong(), remaining).toInt()
            out.write(chunk, 0, n)
            remaining -= n
          }
          out.flush()
        } ?: throw IllegalStateException("Unable to open drive output stream.")
      }
      val writeElapsed = (System.nanoTime() - writeStart).coerceAtLeast(1L)

      val readBuf = ByteArray(IO_CHUNK_BYTES)
      var totalRead = 0L
      val readStart = System.nanoTime()
      cr.openInputStream(createdDocUri)?.use { input ->
        while (true) {
          val n = input.read(readBuf)
          if (n <= 0) break
          totalRead += n
        }
      } ?: throw IllegalStateException("Unable to open drive input stream.")
      val readElapsed = (System.nanoTime() - readStart).coerceAtLeast(1L)

      DriveBenchmarkResult(
        volumeId = volume.id,
        readMBps = computeSpeedMBps(totalRead, readElapsed),
        writeMBps = computeSpeedMBps(targetBytes, writeElapsed),
        testBytes = targetBytes,
        measuredAtMs = System.currentTimeMillis(),
        note = "${DeviceStats.formatBytes(targetBytes)} SAF sequential I/O",
      )
    } catch (e: Throwable) {
      DriveBenchmarkResult(
        volumeId = volume.id,
        error = e.localizedMessage ?: "SAF benchmark failed on ${volume.label}.",
      )
    } finally {
      createdDocUri?.let { uri -> runCatching { DocumentsContract.deleteDocument(cr, uri) } }
    }
  }

  private fun benchmarkDirectReadOnly(volume: StorageVolumeInfo): DriveBenchmarkResult {
    val sample = findReadableSampleFile(volume.rootDir, maxDepth = 3)
      ?: return DriveBenchmarkResult(
        volumeId = volume.id,
        note = "Read-only drive (no >= 64 KB sample file found)",
      )
    val buf = ByteArray(IO_CHUNK_BYTES)
    return try {
      var totalRead = 0L
      val start = System.nanoTime()
      FileInputStream(sample).use { fis ->
        while (totalRead < READ_ONLY_SAMPLE_CAP_BYTES) {
          val n = fis.read(buf)
          if (n <= 0) break
          totalRead += n
        }
      }
      val elapsed = (System.nanoTime() - start).coerceAtLeast(1L)
      DriveBenchmarkResult(
        volumeId = volume.id,
        readMBps = computeSpeedMBps(totalRead, elapsed),
        writeMBps = null,
        testBytes = totalRead,
        measuredAtMs = System.currentTimeMillis(),
        note = "Read-only drive (${DeviceStats.formatBytes(totalRead)} read)",
      )
    } catch (e: Throwable) {
      DriveBenchmarkResult(
        volumeId = volume.id,
        error = e.localizedMessage ?: "Read benchmark failed.",
      )
    }
  }

  private fun benchmarkSafReadOnly(
    context: Context,
    volume: StorageVolumeInfo,
    treeUri: Uri,
  ): DriveBenchmarkResult {
    val rootDocId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull()
    val entries =
      if (rootDocId != null) SafDriveManager.listChildren(context, treeUri, rootDocId, "")
      else emptyList()
    val sample =
      entries.firstOrNull { !it.isDirectory && it.sizeBytes >= MIN_READ_ONLY_SAMPLE_BYTES }
        ?: return DriveBenchmarkResult(
          volumeId = volume.id,
          note = "Read-only SAF drive (no >= 64 KB sample file in root)",
        )
    val buf = ByteArray(IO_CHUNK_BYTES)
    return try {
      var totalRead = 0L
      val start = System.nanoTime()
      context.contentResolver.openInputStream(sample.docUri)?.use { input ->
        while (totalRead < READ_ONLY_SAMPLE_CAP_BYTES) {
          val n = input.read(buf)
          if (n <= 0) break
          totalRead += n
        }
      } ?: throw IllegalStateException("Unable to read sample file.")
      val elapsed = (System.nanoTime() - start).coerceAtLeast(1L)
      DriveBenchmarkResult(
        volumeId = volume.id,
        readMBps = computeSpeedMBps(totalRead, elapsed),
        writeMBps = null,
        testBytes = totalRead,
        measuredAtMs = System.currentTimeMillis(),
        note = "Read-only SAF (${DeviceStats.formatBytes(totalRead)} read)",
      )
    } catch (e: Throwable) {
      DriveBenchmarkResult(
        volumeId = volume.id,
        error = e.localizedMessage ?: "SAF read benchmark failed.",
      )
    }
  }

  private fun findReadableSampleFile(dir: File, maxDepth: Int): File? {
    if (maxDepth < 0 || !dir.exists() || !dir.isDirectory) return null
    val children = runCatching { dir.listFiles() }.getOrNull().orEmpty()
    children.firstOrNull { it.isFile && it.canRead() && it.length() >= MIN_READ_ONLY_SAMPLE_BYTES }
      ?.let { return it }
    for (sub in children) {
      if (sub.isDirectory && !sub.name.startsWith(".")) {
        findReadableSampleFile(sub, maxDepth - 1)?.let { return it }
      }
    }
    return null
  }

  private fun buildPatternChunk(): ByteArray {
    return ByteArray(IO_CHUNK_BYTES) { idx -> ((idx * 31 + 17) and 0xFF).toByte() }
  }

  private fun readBatteryTempC(context: Context): Float? {
    val intent =
      runCatching { context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) }
        .getOrNull() ?: return null
    val raw = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0)
    return if (raw > 0) raw / 10f else null
  }

  private fun readPowerManagerThermalStatus(context: Context): String {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return "Normal"
    val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return "Normal"
    return runCatching {
      when (pm.currentThermalStatus) {
        PowerManager.THERMAL_STATUS_NONE -> "Nominal"
        PowerManager.THERMAL_STATUS_LIGHT -> "Warm"
        PowerManager.THERMAL_STATUS_MODERATE -> "Moderate"
        PowerManager.THERMAL_STATUS_SEVERE -> "Hot"
        PowerManager.THERMAL_STATUS_CRITICAL -> "Critical"
        PowerManager.THERMAL_STATUS_EMERGENCY -> "Emergency"
        PowerManager.THERMAL_STATUS_SHUTDOWN -> "Shutdown"
        else -> "Nominal"
      }
    }.getOrDefault("Normal")
  }
}
