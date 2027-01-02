package com.example

import com.example.lanfilebox.cloud.AdminAnalyticsEngine
import com.example.lanfilebox.cloud.AdminDeviceMetricDoc
import com.example.lanfilebox.cloud.DeviceEnvironmentFilter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DeviceEnvironmentFilterTest {

  @Test
  fun detectsEmulatorsPreviewContainersAndBuildTools_whileAllowingRealPhones() {
    // Typical Android Studio / Cloud / CI / Robolectric emulator signatures
    assertTrue(
      DeviceEnvironmentFilter.isEmulatorBuildSignals(
        fingerprint = "google/sdk_gphone64_x86_64/emu64x:15/AP31/12345:userdebug/dev-keys",
        model = "sdk_gphone64_x86_64",
        manufacturer = "Google",
        brand = "google",
        device = "emu64x",
        product = "sdk_gphone64_x86_64",
        hardware = "ranchu",
        board = "goldfish_x86_64",
      ),
    )
    assertTrue(
      DeviceEnvironmentFilter.isEmulatorBuildSignals(
        fingerprint = "robolectric",
        model = "robolectric",
        manufacturer = "robolectric",
        brand = "robolectric",
        device = "robolectric",
        product = "robolectric",
        hardware = "robolectric",
        board = "robolectric",
      ),
    )
    assertTrue(
      DeviceEnvironmentFilter.isEmulatorBuildSignals(
        fingerprint = "generic/aosp_cf_x86_64_phone/vsoc_x86_64:14/test-keys",
        model = "Cuttlefish x86_64 phone",
        manufacturer = "Google",
        brand = "Android",
        device = "vsoc_x86_64",
        product = "aosp_cf_x86_64_phone",
        hardware = "cutf_cvm",
        board = "cutf",
      ),
    )

    // Genuine user phones must NOT be flagged
    assertFalse(
      DeviceEnvironmentFilter.isEmulatorBuildSignals(
        fingerprint = "samsung/e3qxxx/e3q:15/AP3A/S928BXXU:user/release-keys",
        model = "SM-S928B",
        manufacturer = "samsung",
        brand = "samsung",
        device = "e3q",
        product = "e3qxxx",
        hardware = "qcom",
        board = "pineapple",
      ),
    )
    assertFalse(
      DeviceEnvironmentFilter.isEmulatorBuildSignals(
        fingerprint = "TECNO/KJ5-OP/TECNO-KJ5:14/UP1A:user/release-keys",
        model = "TECNO KJ5",
        manufacturer = "TECNO",
        brand = "TECNO",
        device = "TECNO-KJ5",
        product = "KJ5-OP",
        hardware = "mt6768",
        board = "k68v1",
      ),
    )
  }

  @Test
  fun adminAnalyticsEngine_ignoresEmulatorDocsByDefaultAndCountsFiltered() {
    val realPhone = AdminDeviceMetricDoc(
      id = "real_1",
      installId = "inst_real_1",
      deviceManufacturer = "samsung",
      deviceModel = "SM-S928B",
      deviceName = "Samsung SM-S928B",
      countryName = "Uganda",
      totalOpens = 25,
      opensLast7Days = 7,
      signedIn = true,
      linkedUserId = "user_1",
      linkedEmail = "alice@ug.com",
      planTier = "quarterly",
    )
    val fakeEmus = (1..105).map { idx ->
      AdminDeviceMetricDoc(
        id = "emu_$idx",
        installId = "inst_emu_$idx",
        deviceManufacturer = "Google",
        deviceModel = "sdk_gphone64_x86_64",
        deviceName = "Google sdk_gphone64_x86_64",
        countryName = "United States",
        totalOpens = 2,
        opensLast7Days = 2,
        signedIn = false,
      )
    }

    val summaryDefault = AdminAnalyticsEngine.compute(
      devices = listOf(realPhone) + fakeEmus,
      users = emptyList(),
      entitlements = emptyList(),
      trialClaims = emptyList(),
      submissions = emptyList(),
    )
    assertEquals(1, summaryDefault.totalDevices)
    assertEquals(105, summaryDefault.filteredEmulatorDevicesCount)
    assertEquals(1, summaryDefault.active7dDevices)
    assertEquals(25L, summaryDefault.totalOpens)

    val summaryIncluded = AdminAnalyticsEngine.compute(
      devices = listOf(realPhone) + fakeEmus,
      users = emptyList(),
      entitlements = emptyList(),
      trialClaims = emptyList(),
      submissions = emptyList(),
      includeEmulators = true,
    )
    assertEquals(106, summaryIncluded.totalDevices)
    assertEquals(105, summaryIncluded.filteredEmulatorDevicesCount)
  }
}
