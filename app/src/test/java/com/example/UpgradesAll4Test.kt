package com.example

import android.os.Build
import androidx.test.core.app.ApplicationProvider
import com.example.lanfilebox.FeatureSpotlightCatalog
import com.example.lanfilebox.SpotlightCategory
import com.example.lanfilebox.TelemetryAndReportManager
import com.example.lanfilebox.UnifiedTransferCoordinator
import com.example.lanfilebox.UnifiedTransferStatus
import com.example.lanfilebox.cloud.ProEntitlementManager
import com.example.lanfilebox.cloud.ProFeature
import com.example.lanfilebox.cloud.UserEntitlementDoc
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class UpgradesAll4Test {

  private lateinit var context: android.content.Context

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    TelemetryAndReportManager.resetForTest(context)
  }

  @Test
  fun testFeatureSpotlightSearchAndScoring() {
    val results = FeatureSpotlightCatalog.search("wifi direct", SpotlightCategory.ALL, includeGemini = true)
    assertFalse(results.isEmpty())
    assertEquals("hub_wifi_direct", results[0].id)

    val cloudResults = FeatureSpotlightCatalog.search("cloud", SpotlightCategory.CLOUD_PRO, includeGemini = true)
    assertFalse(cloudResults.isEmpty())
  }

  @Test
  fun testUnifiedTransferEtaAndMerging() {
    val eta = UnifiedTransferCoordinator.estimateEtaSeconds(10_000L, 2_000L, 2_000L)
    assertEquals(4L, eta)
    assertEquals("4s", UnifiedTransferCoordinator.formatEta(4L))
    assertEquals("Done", UnifiedTransferCoordinator.formatEta(0L))

    val snapshot = UnifiedTransferCoordinator.mergeSnapshots(
      runtimeTransfers = emptyList(),
      resumableTransfers = emptyList(),
      wifiDirectTransfers = emptyList(),
      browserDownloads = emptyList(),
    )
    assertEquals(0, snapshot.items.size)
    assertEquals(0, snapshot.activeCount)
  }

  @Test
  fun testProEntitlementManagerLimits() {
    val freeSnap = ProEntitlementManager.fromEntitlement(isSignedIn = true, doc = UserEntitlementDoc(tier = "free", active = false))
    assertFalse(freeSnap.isPro)
    assertTrue(ProEntitlementManager.canAddShareLink(1, freeSnap.isPro))
    assertFalse(ProEntitlementManager.canAddShareLink(2, freeSnap.isPro))
    assertFalse(ProEntitlementManager.canAddShareLink(3, freeSnap.isPro))
    assertFalse(ProEntitlementManager.canAddBackupRule(0, freeSnap.isPro))
    assertFalse(ProEntitlementManager.canAddBackupRule(1, freeSnap.isPro))
    assertFalse(freeSnap.hasFeature(ProFeature.CUSTOM_TLS_CERT))

    val proSnap = ProEntitlementManager.fromEntitlement(
      isSignedIn = true,
      doc = UserEntitlementDoc(tier = "pro", active = true, proFeaturesUnlocked = true, planName = "Pro Tier"),
    )
    assertTrue(proSnap.isPro)
    assertTrue(ProEntitlementManager.canAddShareLink(10, proSnap.isPro))
    assertTrue(ProEntitlementManager.canAddBackupRule(5, proSnap.isPro))
    assertTrue(proSnap.hasFeature(ProFeature.CUSTOM_TLS_CERT))
  }

  @Test
  fun testTelemetryActivityAndBugLogHistory() {
    TelemetryAndReportManager.recordAppOpen(context, nowMs = System.currentTimeMillis())
    val activity = TelemetryAndReportManager.getLast7DaysActivity(context)
    assertEquals(7, activity.size)
    assertTrue(activity.last().opensCount >= 1)

    TelemetryAndReportManager.recordCloudBugReport(
      context = context,
      reportId = "rep_test123",
      category = "USB / SD Drive",
      description = "Test bug report history entry",
      hasCrashTrace = false,
    )
    val history = TelemetryAndReportManager.getLocalReportHistory(context)
    assertEquals(1, history.size)
    assertEquals("rep_test123", history[0].reportId)
    assertEquals("Cloud Bucket", history[0].status)

    val exportJson = TelemetryAndReportManager.buildDiagnosticsExportJson(
      context = context,
      serverStatus = "RUNNING",
      port = 8080,
      httpsActive = false,
      privacySummaryText = "capability_toggle [local] => enabled sms",
    )
    assertTrue(exportJson.contains("RUNNING"))
    assertTrue(exportJson.contains("rep_test123"))
  }
}
