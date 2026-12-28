package com.example

import android.content.Context
import android.net.Uri
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.lanfilebox.SafDriveManager
import com.example.lanfilebox.StorageVolumeRegistry
import com.example.lanfilebox.ThumbnailManager
import com.example.lanfilebox.TrustedWifiSyncManager
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class WorkflowUpgradesTest {

  private lateinit var context: Context
  private lateinit var tempDir: File

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    tempDir = File(context.cacheDir, "workflow_upgrade_test_${System.nanoTime()}").apply { mkdirs() }
    TrustedWifiSyncManager.resetForTest(context)
    StorageVolumeRegistry.resetForTest()
  }

  @After
  fun tearDown() {
    TrustedWifiSyncManager.resetForTest(context)
    StorageVolumeRegistry.resetForTest()
    tempDir.deleteRecursively()
  }

  @Test
  fun trustedWifiSyncManager_copiesDeltaFiles_skipsUnchanged_andBlocksCycles() {
    val srcDir = File(tempDir, "DCIM").apply { mkdirs() }
    val nestedDir = File(srcDir, "Camera").apply { mkdirs() }
    val dstDir = File(tempDir, "BackupDest").apply { mkdirs() }

    val fileA = File(srcDir, "photo1.jpg").apply { writeText("photo-payload-one") }
    val fileB = File(nestedDir, "clip.txt").apply { writeText("nested-note") }
    File(srcDir, ".hidden_skip").writeText("ignored")

    // First sync copies both non-hidden files
    val first = TrustedWifiSyncManager.syncFolderPair(srcDir, dstDir)
    assertEquals(2, first.syncedFiles)
    assertEquals(0, first.skippedFiles)
    assertEquals(0, first.errorCount)
    assertEquals("photo-payload-one", File(dstDir, "photo1.jpg").readText())
    assertEquals("nested-note", File(dstDir, "Camera/clip.txt").readText())
    assertFalse(File(dstDir, ".hidden_skip").exists())

    // Second sync skips identical files
    val second = TrustedWifiSyncManager.syncFolderPair(srcDir, dstDir)
    assertEquals(0, second.syncedFiles)
    assertEquals(2, second.skippedFiles)
    assertEquals(0, second.errorCount)

    // Updating one file triggers delta copy only for the modified file
    fileA.writeText("photo-payload-updated-longer")
    val third = TrustedWifiSyncManager.syncFolderPair(srcDir, dstDir)
    assertEquals(1, third.syncedFiles)
    assertEquals(1, third.skippedFiles)
    assertEquals("photo-payload-updated-longer", File(dstDir, "photo1.jpg").readText())
    assertEquals(fileB.length(), File(dstDir, "Camera/clip.txt").length())

    // Adding rules rejects self/nested cycles and accepts content:// SAF destinations
    val (cycleRule, _) =
      TrustedWifiSyncManager.addRule(context, "Bad Cycle", srcDir.absolutePath, nestedDir.absolutePath)
    assertNull(cycleRule)

    val (goodRule, _) =
      TrustedWifiSyncManager.addRule(context, "DCIM Backup", srcDir.absolutePath, dstDir.absolutePath)
    assertNotNull(goodRule)

    val (safRule, _) =
      TrustedWifiSyncManager.addRule(
        context,
        "USB SAF Backup",
        srcDir.absolutePath,
        "content://com.android.externalstorage.documents/tree/1A2B-3C4D%3A",
      )
    assertNotNull(safRule)

    // Blocking sync runs enabled local rule and persists summary
    TrustedWifiSyncManager.setRuleEnabled(context, safRule!!.id, false)
    val runRes = TrustedWifiSyncManager.runSyncBlocking(context, ssid = "HomeWiFi", force = true)
    assertEquals(0, runRes.errorCount)
    assertEquals("HomeWiFi", runRes.ssid)
    assertNotNull(TrustedWifiSyncManager.state.value.lastSummary)
  }

  @Test
  fun serverPreferences_hubPrimaryLaunchDefaultsTrue_andTogglesCleanly() {
    val prefs = ServerPreferences(context)
    context.getSharedPreferences("lan_filebox_prefs", Context.MODE_PRIVATE).edit().clear().commit()
    assertTrue("Hub should launch as primary UI by default", prefs.isHubPrimaryLaunchEnabled())
    assertTrue(prefs.load().launchHubAsPrimary)

    prefs.setHubPrimaryLaunchEnabled(false)
    assertFalse(prefs.isHubPrimaryLaunchEnabled())
    assertFalse(prefs.load().launchHubAsPrimary)

    prefs.setHubPrimaryLaunchEnabled(true)
    assertTrue(prefs.isHubPrimaryLaunchEnabled())
  }

  @Test
  fun thumbnailManager_trimForMemoryPressure_deletesNegativeMarkersAndOldestFiles() {
    val cacheBase = File(tempDir, "thumb_cache_base").apply { mkdirs() }
    val thumbDir = File(cacheBase, "thumbnails").apply { mkdirs() }
    val noneMarker = File(thumbDir, "deadbeef.none").apply { writeText("") }
    val tmpFile = File(thumbDir, "partial.tmp").apply { writeText("partial") }
    val jpgFile = File(thumbDir, "kept.jpg").apply { writeBytes(ByteArray(128) { 1 }) }

    ThumbnailManager.trimForMemoryPressure(cacheBase)

    assertFalse(noneMarker.exists())
    assertFalse(tmpFile.exists())
    assertTrue(jpgFile.exists())
    assertEquals(1, ThumbnailManager.getCacheStats(cacheBase).fileCount)
  }

  @Test
  fun safDriveManager_unreachableTreeUri_returnsFalse() {
    val missing = Uri.parse("content://com.android.externalstorage.documents/tree/DEAD-BEEF%3A")
    assertFalse(SafDriveManager.isTreeUriReachable(context, missing))
  }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ServerHubNativeWhatsAppUiTest {

  private val resetRule =
    object : ExternalResource() {
      override fun before() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        ctx.getSharedPreferences("lan_filebox_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        FsiScheduler.cancelAll(ctx)
      }
    }

  val composeRule = createAndroidComposeRule<ServerHubActivity>()

  @get:Rule
  val ruleChain: RuleChain = RuleChain.outerRule(resetRule).around(composeRule)

  @Test
  fun hubHeaderShowsSettingsButton_andWhatsAppTileOpensNativeScreenWithoutWebView() {
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("hub_header_settings_button").assertIsDisplayed()

    composeRule.onNodeWithTag("hub_action_whatsapp").performScrollTo().performClick()
    composeRule.waitForIdle()

    composeRule.onNodeWithTag("hub_whatsapp_screen").assertIsDisplayed()
    composeRule.onNodeWithTag("hub_wa_tab_chats").assertIsDisplayed()
    composeRule.onNodeWithTag("hub_whatsapp_back").performClick()
    composeRule.waitForIdle()

    composeRule.onNodeWithTag("hub_action_whatsapp").performScrollTo().assertIsDisplayed()
  }
}
