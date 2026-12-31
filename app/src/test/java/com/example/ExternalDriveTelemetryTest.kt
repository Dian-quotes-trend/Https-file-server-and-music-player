package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.lanfilebox.ExternalDriveTelemetryManager
import com.example.lanfilebox.StorageVolumeInfo
import com.example.lanfilebox.StorageVolumeRegistry
import com.example.lanfilebox.StorageVolumeType
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExternalDriveTelemetryTest {

  private lateinit var context: Context
  private lateinit var tempRoot: File

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    tempRoot = File(context.cacheDir, "ext_drive_telemetry_test_${System.nanoTime()}").apply {
      mkdirs()
    }
  }

  @After
  fun tearDown() {
    tempRoot.deleteRecursively()
  }

  private fun volume(
    id: String = "usb-test",
    dir: File = tempRoot,
    totalBytes: Long = 100L * 1024L * 1024L,
    freeBytes: Long = 75L * 1024L * 1024L,
    readable: Boolean = true,
    writable: Boolean = true,
  ): StorageVolumeInfo {
    val used = (totalBytes - freeBytes).coerceAtLeast(0L)
    val usedPct = if (totalBytes > 0L) ((used * 100L) / totalBytes).toInt().coerceIn(0, 100) else 0
    return StorageVolumeInfo(
      id = id,
      label = "USB Drive (TEST)",
      type = StorageVolumeType.USB_OTG,
      rootDir = dir,
      mountState = "mounted",
      isRemovable = true,
      writable = writable,
      totalBytes = totalBytes,
      freeBytes = freeBytes,
      usedBytes = used,
      usedPercent = usedPct,
      readable = readable,
    )
  }

  @Test
  fun `freePercent computes accurately and exports in volume json`() {
    assertEquals(0, volume(totalBytes = 0L, freeBytes = 0L).freePercent)
    assertEquals(75, volume(totalBytes = 1000L, freeBytes = 750L).freePercent)
    assertEquals(100, volume(totalBytes = 1000L, freeBytes = 1500L).freePercent)
    assertEquals(0, volume(totalBytes = 1000L, freeBytes = -50L).freePercent)

    val json = StorageVolumeRegistry.toVolumeJson(volume(totalBytes = 1000L, freeBytes = 640L))
    assertEquals(64, json.getInt("freePercent"))
    assertEquals(36, json.getInt("usedPercent"))
  }

  @Test
  fun `normalizeThermalRawValue converts millidegrees decidegrees celsius and filters invalid`() {
    assertEquals(35.4f, ExternalDriveTelemetryManager.normalizeThermalRawValue(35400.0)!!, 0.01f)
    assertEquals(35.4f, ExternalDriveTelemetryManager.normalizeThermalRawValue(354.0)!!, 0.01f)
    assertEquals(36.5f, ExternalDriveTelemetryManager.normalizeThermalRawValue(36.5)!!, 0.01f)
    assertNull(ExternalDriveTelemetryManager.normalizeThermalRawValue(0.0))
    assertNull(ExternalDriveTelemetryManager.normalizeThermalRawValue(Double.NaN))
    assertNull(ExternalDriveTelemetryManager.normalizeThermalRawValue(250000.0))
    assertNull(ExternalDriveTelemetryManager.normalizeThermalRawValue(-50.0))
  }

  @Test
  fun `classifySensorPriority prioritizes storage usb over port and board sensors`() {
    assertEquals(3, ExternalDriveTelemetryManager.classifySensorPriority("usb_otg_therm"))
    assertEquals(3, ExternalDriveTelemetryManager.classifySensorPriority("ufs-thermal"))
    assertEquals(3, ExternalDriveTelemetryManager.classifySensorPriority("sdcard_sensor"))
    assertEquals(2, ExternalDriveTelemetryManager.classifySensorPriority("typec_port_temp"))
    assertEquals(1, ExternalDriveTelemetryManager.classifySensorPriority("battery"))
    assertEquals(0, ExternalDriveTelemetryManager.classifySensorPriority("gpu-usr"))
  }

  @Test
  fun `computeSpeedMBps calculates throughput safely`() {
    assertEquals(0.0, ExternalDriveTelemetryManager.computeSpeedMBps(0L, 1_000_000_000L), 0.001)
    assertEquals(0.0, ExternalDriveTelemetryManager.computeSpeedMBps(1024L * 1024L, 0L), 0.001)
    assertEquals(
      20.0,
      ExternalDriveTelemetryManager.computeSpeedMBps(10L * 1024L * 1024L, 500_000_000L),
      0.01,
    )
  }

  @Test
  fun `runBenchmark measures real read write speeds and cleans up temp file`() = runBlocking {
    val driveDir = File(tempRoot, "writable_usb").apply { mkdirs() }
    val vol = volume(id = "usb-bench-rw", dir = driveDir, writable = true, readable = true)

    val result = ExternalDriveTelemetryManager.runBenchmark(context, vol)
    assertNull(result.error)
    assertNotNull(result.readMBps)
    assertNotNull(result.writeMBps)
    assertTrue((result.readMBps ?: 0.0) > 0.0)
    assertTrue((result.writeMBps ?: 0.0) > 0.0)
    assertTrue(result.testBytes > 0L)
    assertTrue(
      "Benchmark temp files must be deleted after completion",
      driveDir.listFiles().orEmpty().none { it.name.startsWith(".lanfilebox_bench_") },
    )
  }

  @Test
  fun `runBenchmark supports read only fallback and reports unreadable error`() = runBlocking {
    val roDir = File(tempRoot, "ro_sd").apply { mkdirs() }
    File(roDir, "sample.bin").writeBytes(ByteArray(128 * 1024) { (it and 0xFF).toByte() })
    val roVol = volume(id = "sd-bench-ro", dir = roDir, writable = false, readable = true)

    val roResult = ExternalDriveTelemetryManager.runBenchmark(context, roVol)
    assertNull(roResult.error)
    assertNotNull(roResult.readMBps)
    assertNull(roResult.writeMBps)
    assertTrue((roResult.readMBps ?: 0.0) > 0.0)

    val lockedVol = volume(id = "usb-locked", dir = File(tempRoot, "missing"), writable = false, readable = false)
    val lockedResult = ExternalDriveTelemetryManager.runBenchmark(context, lockedVol)
    assertNotNull(lockedResult.error)
  }

  @Test
  fun `readDriveTemperature updates telemetry state cleanly`() {
    val vol = volume(id = "usb-temp-check")
    val reading = ExternalDriveTelemetryManager.readDriveTemperature(context, vol)
    assertTrue(reading.thermalState.isNotBlank())
    assertTrue(reading.formattedChipText().isNotBlank())
    assertEquals(reading, ExternalDriveTelemetryManager.temperatures.value[vol.id])
  }

  @Test
  fun `evaluateDriveHealth flags thermal space and speed drop alerts properly`() {
    val healthyVol = volume(totalBytes = 100L, freeBytes = 60L)
    val warmReading = com.example.lanfilebox.DriveTemperatureReading(41.5f, "USB Sensor", "Warm", true)
    val hotReading = com.example.lanfilebox.DriveTemperatureReading(47.0f, "USB Sensor", "Hot", true)
    val coolReading = com.example.lanfilebox.DriveTemperatureReading(32.0f, "USB Sensor", "Nominal", true)

    assertEquals(
      com.example.lanfilebox.DriveHealthLevel.HEALTHY,
      ExternalDriveTelemetryManager.evaluateDriveHealth(healthyVol, coolReading, null, emptyList()).level,
    )

    val warmAssessment = ExternalDriveTelemetryManager.evaluateDriveHealth(healthyVol, warmReading, null, emptyList())
    assertEquals(com.example.lanfilebox.DriveHealthLevel.WARNING, warmAssessment.level)
    assertTrue(warmAssessment.alerts.any { it.contains("warm", ignoreCase = true) })

    val hotAssessment = ExternalDriveTelemetryManager.evaluateDriveHealth(healthyVol, hotReading, null, emptyList())
    assertEquals(com.example.lanfilebox.DriveHealthLevel.CRITICAL, hotAssessment.level)
    assertTrue(hotAssessment.alerts.any { it.contains("High temp", ignoreCase = true) })

    val lowSpaceVol = volume(totalBytes = 100L, freeBytes = 4L)
    assertEquals(
      com.example.lanfilebox.DriveHealthLevel.CRITICAL,
      ExternalDriveTelemetryManager.evaluateDriveHealth(lowSpaceVol, coolReading, null, emptyList()).level,
    )

    val degradedHistory =
      listOf(
        com.example.lanfilebox.DriveBenchmarkRecord(readMBps = 40.0, writeMBps = 8.0, testBytes = 4_000_000L, measuredAtMs = 2000L),
        com.example.lanfilebox.DriveBenchmarkRecord(readMBps = 45.0, writeMBps = 25.0, testBytes = 4_000_000L, measuredAtMs = 1000L),
      )
    val dropAssessment = ExternalDriveTelemetryManager.evaluateDriveHealth(healthyVol, coolReading, null, degradedHistory)
    assertEquals(com.example.lanfilebox.DriveHealthLevel.WARNING, dropAssessment.level)
    assertTrue(dropAssessment.alerts.any { it.contains("Write speed down", ignoreCase = true) })
  }

  @Test
  fun `computeTrendDeltaPercent and deserializeHistory handle valid and malformed inputs`() {
    assertEquals(25, ExternalDriveTelemetryManager.computeTrendDeltaPercent(25.0, 20.0))
    assertEquals(-50, ExternalDriveTelemetryManager.computeTrendDeltaPercent(10.0, 20.0))
    assertNull(ExternalDriveTelemetryManager.computeTrendDeltaPercent(10.0, null))
    assertNull(ExternalDriveTelemetryManager.computeTrendDeltaPercent(10.0, 0.0))

    val parsed =
      ExternalDriveTelemetryManager.deserializeHistory(
        """{"usb-1":[{"r":42.5,"w":18.2,"b":4194304,"t":12345,"n":"seq","c":35.0}]}""",
      )
    assertEquals(1, parsed["usb-1"]?.size)
    assertEquals(42.5, parsed["usb-1"]!!.first().readMBps!!, 0.01)
    assertEquals(35.0f, parsed["usb-1"]!!.first().tempC!!, 0.01f)
    assertTrue(ExternalDriveTelemetryManager.deserializeHistory("{bad-json").isEmpty())
  }
}
