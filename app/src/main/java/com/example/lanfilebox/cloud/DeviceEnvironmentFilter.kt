package com.example.lanfilebox.cloud

import android.os.Build
import java.util.Locale

/**
 * Identifies emulators, virtual test devices, and automated CI/build environments so they
 * neither upload synthetic metrics nor flood the Admin Console Active Devices dashboard.
 */
object DeviceEnvironmentFilter {

  private val EMULATOR_SUBSTRINGS = listOf(
    "sdk_gphone",
    "sdk_phone",
    "google_sdk",
    "android sdk built for",
    "aosp on ",
    "cuttlefish",
    "ranchu",
    "goldfish",
    "vsoc",
    "robolectric",
    "genymotion",
    "vbox86",
    "qemu",
    "emulator",
    "emu64",
    "gce_x86",
    "cf_x86",
    "cf_arm",
    "generic_x86",
    "generic_arm",
    "bluestacks",
    "bignox",
    "ldplayer",
    "droid4x",
    "build-tool",
  )

  private val EMULATOR_EXACT_TOKENS = setOf(
    "sdk",
    "generic",
    "emulator",
    "robolectric",
    "unknown",
    "vbox86p",
    "ranchu",
    "goldfish",
    "cuttlefish",
  )

  /**
   * Returns true when executing inside an Android emulator, streaming cloud preview emulator,
   * Robolectric test runner, or automated Gradle/JVM build tool.
   */
  fun isRunningInEmulatorOrBuildTool(): Boolean {
    if (isRobolectricPresent()) return true
    return isEmulatorBuildSignals(
      fingerprint = runCatching { Build.FINGERPRINT }.getOrDefault(""),
      model = runCatching { Build.MODEL }.getOrDefault(""),
      manufacturer = runCatching { Build.MANUFACTURER }.getOrDefault(""),
      brand = runCatching { Build.BRAND }.getOrDefault(""),
      device = runCatching { Build.DEVICE }.getOrDefault(""),
      product = runCatching { Build.PRODUCT }.getOrDefault(""),
      hardware = runCatching { Build.HARDWARE }.getOrDefault(""),
      board = runCatching { Build.BOARD }.getOrDefault(""),
      host = runCatching { Build.HOST }.getOrDefault(""),
    )
  }

  internal fun isEmulatorBuildSignals(
    fingerprint: String,
    model: String,
    manufacturer: String,
    brand: String,
    device: String,
    product: String,
    hardware: String,
    board: String,
    host: String = "",
  ): Boolean {
    val fp = fingerprint.trim().lowercase(Locale.ROOT)
    val mdl = model.trim().lowercase(Locale.ROOT)
    val mfg = manufacturer.trim().lowercase(Locale.ROOT)
    val br = brand.trim().lowercase(Locale.ROOT)
    val dev = device.trim().lowercase(Locale.ROOT)
    val prod = product.trim().lowercase(Locale.ROOT)
    val hw = hardware.trim().lowercase(Locale.ROOT)
    val brd = board.trim().lowercase(Locale.ROOT)
    val hst = host.trim().lowercase(Locale.ROOT)

    if (fp.startsWith("generic") || fp.startsWith("unknown") || fp.contains("robolectric")) return true
    if (br.startsWith("generic") && dev.startsWith("generic")) return true
    if (hw in setOf("goldfish", "ranchu", "cuttlefish", "vbox86") || hw.contains("ranchu") || hw.contains("goldfish")) {
      return true
    }
    if (brd.contains("goldfish") || brd.contains("ranchu") || brd.contains("cuttlefish") || brd.contains("unknown")) {
      if (mfg == "unknown" || prod in EMULATOR_EXACT_TOKENS || mdl.contains("sdk")) return true
    }
    if (prod in EMULATOR_EXACT_TOKENS || dev in EMULATOR_EXACT_TOKENS || mfg in EMULATOR_EXACT_TOKENS) {
      return true
    }
    if (hst.contains("buildbot") || hst.contains("kokoro")) return true

    val combined = "$fp $mdl $mfg $br $dev $prod $hw $brd"
    return EMULATOR_SUBSTRINGS.any { combined.contains(it) }
  }

  /**
   * Returns true if a stored Firestore [AdminDeviceMetricDoc] represents an emulator,
   * preview container, or automated build/test tool rather than a real user handset.
   */
  fun isEmulatorOrBuildMetric(doc: AdminDeviceMetricDoc): Boolean {
    return isEmulatorOrBuildFields(
      manufacturer = doc.deviceManufacturer,
      model = doc.deviceModel,
      deviceName = doc.deviceName,
      installId = doc.installId,
    )
  }

  internal fun isEmulatorOrBuildFields(
    manufacturer: String,
    model: String,
    deviceName: String,
    installId: String = "",
  ): Boolean {
    val mfg = manufacturer.trim().lowercase(Locale.ROOT)
    val mdl = model.trim().lowercase(Locale.ROOT)
    val name = deviceName.trim().lowercase(Locale.ROOT)
    val inst = installId.trim().lowercase(Locale.ROOT)

    if (mfg.isEmpty() && mdl.isEmpty() && name.isEmpty()) return true
    if (mfg in EMULATOR_EXACT_TOKENS || mdl in EMULATOR_EXACT_TOKENS || name in EMULATOR_EXACT_TOKENS) {
      return true
    }
    if (inst.startsWith("robolectric") || inst.startsWith("emu-") || inst.startsWith("test-")) {
      return true
    }
    val combined = "$mfg $mdl $name"
    return EMULATOR_SUBSTRINGS.any { combined.contains(it) }
  }

  private fun isRobolectricPresent(): Boolean {
    return runCatching {
      Class.forName("org.robolectric.Robolectric", false, DeviceEnvironmentFilter::class.java.classLoader)
      true
    }.getOrDefault(false)
  }
}
