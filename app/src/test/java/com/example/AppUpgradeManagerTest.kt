package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.lanfilebox.AppUpgradeManager
import com.example.lanfilebox.BuildSigningChannel
import com.example.lanfilebox.UpgradeCompatibilityStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AppUpgradeManagerTest {
  private lateinit var context: Context

  @Before
  fun setup() {
    context = ApplicationProvider.getApplicationContext()
    context.getSharedPreferences("lan_filebox_upgrade_state", Context.MODE_PRIVATE).edit().clear().commit()
  }

  @Test
  fun normalizeSha1_andClassifySigningChannel_handleRegisteredAndCustomKeys() {
    val normalizedRelease = AppUpgradeManager.normalizeSha1("6cd6e69cb8b9aaf9bd08623e870df855242f27ef")
    assertEquals(AppUpgradeManager.REGISTERED_RELEASE_SHA1, normalizedRelease)
    assertEquals(BuildSigningChannel.RELEASE, AppUpgradeManager.classifySigningChannel(normalizedRelease))

    val normalizedDebug = AppUpgradeManager.normalizeSha1("17:5b:69:b2:00:64:f1:b6:9c:a9:9c:50:8e:29:18:26:a5:f7:86:ed")
    assertEquals(AppUpgradeManager.REGISTERED_DEBUG_SHA1, normalizedDebug)
    assertEquals(BuildSigningChannel.DEBUG, AppUpgradeManager.classifySigningChannel(normalizedDebug))

    val custom = "AA:BB:CC:DD:EE:FF:00:11:22:33:44:55:66:77:88:99:AA:BB:CC:DD"
    assertEquals(BuildSigningChannel.CUSTOM, AppUpgradeManager.classifySigningChannel(custom))

    assertEquals("", AppUpgradeManager.normalizeSha1("invalid"))
    assertEquals(BuildSigningChannel.UNKNOWN, AppUpgradeManager.classifySigningChannel(null))
  }

  @Test
  fun evaluateUpgradeCompatibility_detectsCompatibleSignatureMismatchDowngradeAndSameVersion() {
    val compatible =
      AppUpgradeManager.evaluateUpgradeCompatibility(
        currentVersionCode = 12,
        currentVersionName = "4.7",
        currentSha1 = AppUpgradeManager.REGISTERED_RELEASE_SHA1,
        targetVersionCode = 13,
        targetVersionName = "4.8",
        targetSha1 = AppUpgradeManager.REGISTERED_RELEASE_SHA1,
      )
    assertEquals(UpgradeCompatibilityStatus.COMPATIBLE, compatible.status)
    assertFalse(compatible.requiresUninstall)

    val mismatch =
      AppUpgradeManager.evaluateUpgradeCompatibility(
        currentVersionCode = 12,
        currentVersionName = "4.7",
        currentSha1 = AppUpgradeManager.REGISTERED_DEBUG_SHA1,
        targetVersionCode = 13,
        targetVersionName = "4.8",
        targetSha1 = AppUpgradeManager.REGISTERED_RELEASE_SHA1,
      )
    assertEquals(UpgradeCompatibilityStatus.SIGNATURE_MISMATCH, mismatch.status)
    assertTrue(mismatch.requiresUninstall)

    val downgrade =
      AppUpgradeManager.evaluateUpgradeCompatibility(
        currentVersionCode = 12,
        currentVersionName = "4.7",
        currentSha1 = AppUpgradeManager.REGISTERED_RELEASE_SHA1,
        targetVersionCode = 11,
        targetVersionName = "4.6",
        targetSha1 = AppUpgradeManager.REGISTERED_RELEASE_SHA1,
      )
    assertEquals(UpgradeCompatibilityStatus.DOWNGRADE_BLOCKED, downgrade.status)
    assertFalse(downgrade.requiresUninstall)

    val same =
      AppUpgradeManager.evaluateUpgradeCompatibility(
        currentVersionCode = 12,
        currentVersionName = "4.7",
        currentSha1 = AppUpgradeManager.REGISTERED_RELEASE_SHA1,
        targetVersionCode = 12,
        targetVersionName = "4.7",
        targetSha1 = AppUpgradeManager.REGISTERED_RELEASE_SHA1,
      )
    assertEquals(UpgradeCompatibilityStatus.SAME_VERSION, same.status)
    assertFalse(same.requiresUninstall)
  }

  @Test
  fun init_detectsVersionUpgradePreservesPrefsAndPersistsDismiss() {
    val serverPrefs = ServerPreferences(context)
    serverPrefs.setPort(9099)

    // Seed previous older version state.
    context.getSharedPreferences("lan_filebox_upgrade_state", Context.MODE_PRIVATE)
      .edit()
      .putInt("last_seen_version_code", BuildConfig.VERSION_CODE - 1)
      .putString("last_seen_version_name", "4.6")
      .commit()

    AppUpgradeManager.init(context, forceRecheck = true)
    val snapshot = AppUpgradeManager.status.value
    assertNotNull("Expected active upgrade notice after version bump", snapshot.activeNotice)
    assertEquals(BuildConfig.VERSION_CODE - 1, snapshot.activeNotice?.fromVersionCode)
    assertEquals(BuildConfig.VERSION_CODE, snapshot.activeNotice?.toVersionCode)
    assertTrue(snapshot.activeNotice?.signatureMatch == true)
    assertEquals(9099, serverPrefs.getPort())

    AppUpgradeManager.dismissNotice(context)
    assertNull(AppUpgradeManager.status.value.activeNotice)

    // Re-init should keep the dismissed notice hidden for the same versionCode.
    AppUpgradeManager.init(context, forceRecheck = true)
    assertNull(AppUpgradeManager.status.value.activeNotice)
  }
}
