package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.lanfilebox.DeveloperInfo
import com.example.lanfilebox.TelemetryAndReportManager
import com.example.lanfilebox.WebUiTemplate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class TelemetryAndReportManagerTest {

  private lateinit var context: Context

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    TelemetryAndReportManager.resetForTest(context)
  }

  @After
  fun tearDown() {
    TelemetryAndReportManager.resetForTest(context)
  }

  @Test
  fun optInDefaultsToOffAndNeverSendsHeartbeat() {
    var calls = 0
    TelemetryAndReportManager.testWebhookUrlOverride = "https://example.com/exec"
    TelemetryAndReportManager.testTransport = { _, _ ->
      calls++
      200 to """{"ok":true}"""
    }

    val snap = TelemetryAndReportManager.getSnapshot(context)
    assertFalse(snap.optIn)
    assertFalse(TelemetryAndReportManager.shouldSendHeartbeat(context))

    val result = TelemetryAndReportManager.syncTelemetryIfDue(context, force = true)
    assertFalse(result.uploaded)
    assertEquals(0, calls)
  }

  @Test
  fun rolling7DayUsageCountsAndServerStartsAreAccurate() {
    val dayMs = 24L * 60L * 60L * 1000L
    val base = 1_760_000_000_000L

    TelemetryAndReportManager.recordAppOpen(context, nowMs = base - 10 * dayMs, ignoreDebounce = true)
    TelemetryAndReportManager.recordAppOpen(context, nowMs = base - 2 * dayMs, ignoreDebounce = true)
    TelemetryAndReportManager.recordAppOpen(context, nowMs = base - 2 * dayMs + 60_000L, ignoreDebounce = true)
    TelemetryAndReportManager.recordAppOpen(context, nowMs = base, ignoreDebounce = true)
    TelemetryAndReportManager.recordServerStart(context, nowMs = base)
    TelemetryAndReportManager.recordServerStart(context, nowMs = base)

    val snap = TelemetryAndReportManager.getSnapshot(context, nowMs = base)
    assertEquals(4L, snap.totalOpens)
    assertEquals(3, snap.opensLast7Days)
    assertEquals(2, snap.activeDaysLast7Days)
    assertEquals(2L, snap.serverStarts)
  }

  @Test
  fun heartbeatIsThrottledToOncePer24Hours() {
    var calls = 0
    TelemetryAndReportManager.testWebhookUrlOverride = "https://example.com/exec"
    TelemetryAndReportManager.testTransport = { _, _ ->
      calls++
      200 to """{"ok":true}"""
    }

    val now = 1_760_000_000_000L
    TelemetryAndReportManager.setOptIn(context, true, nowMs = now)
    assertTrue(TelemetryAndReportManager.shouldSendHeartbeat(context, nowMs = now))

    val first = TelemetryAndReportManager.syncTelemetryIfDue(context, force = false, nowMs = now)
    assertTrue(first.uploaded)
    assertEquals(1, calls)

    // 1 hour later -> throttled
    val hourMs = 60L * 60L * 1000L
    assertFalse(TelemetryAndReportManager.shouldSendHeartbeat(context, nowMs = now + hourMs))
    val second = TelemetryAndReportManager.syncTelemetryIfDue(context, force = false, nowMs = now + hourMs)
    assertFalse(second.uploaded)
    assertEquals(1, calls)

    // 25 hours later -> allowed
    val later = now + 25L * hourMs
    assertTrue(TelemetryAndReportManager.shouldSendHeartbeat(context, nowMs = later))
    val third = TelemetryAndReportManager.syncTelemetryIfDue(context, force = false, nowMs = later)
    assertTrue(third.uploaded)
    assertEquals(2, calls)
  }

  @Test
  fun crashTraceSanitizerRedactsPathsAndSecretsAndCapsLength() {
    val raw = buildString {
      append("java.lang.IllegalStateException: boom at /storage/emulated/0/DCIM/private.jpg\n")
      append("also /mnt/media_rw/USB123/secret.pdf and /data/user/0/com.example/files/a.db\n")
      append("pin=123456 token: abcdef12345 password=hunter2 secret=xyz cookie=sid=999\n")
      append("x".repeat(4_000))
    }
    val cleaned = TelemetryAndReportManager.sanitizeCrashTrace(raw)
    assertFalse(cleaned.contains("/storage/"))
    assertFalse(cleaned.contains("/mnt/media_rw/"))
    assertFalse(cleaned.contains("/data/user/"))
    assertFalse(cleaned.contains("123456"))
    assertFalse(cleaned.contains("hunter2"))
    assertTrue(cleaned.contains("[redacted-path]"))
    assertTrue(cleaned.contains("[redacted]"))
    assertTrue(cleaned.length <= 3_000)
  }

  @Test
  fun resetInstallIdRotatesUuidAndClearsLastSent() {
    val first = TelemetryAndReportManager.getSnapshot(context)
    val rotated = TelemetryAndReportManager.resetInstallId(context)
    assertNotEquals(first.installId, rotated.installId)
    assertEquals(0L, rotated.lastSentAtMs)
  }

  @Test
  fun unconfiguredWebhookReportsHonestlyWithoutFakingUpload() {
    TelemetryAndReportManager.testWebhookUrlOverride = ""
    val result =
      TelemetryAndReportManager.submitBugReport(
        context = context,
        category = "Web UI",
        description = "Button does not respond on tablet",
        includeDeviceInfo = true,
      )
    assertFalse(result.endpointConfigured)
    assertFalse(result.uploaded)
    assertFalse(result.ok)
    assertTrue(result.statusMessage.contains("not configured", ignoreCase = true))
  }

  @Test
  fun failedBugReportQueuesBoundedToTenAndFlushesOnRecovery() {
    var shouldFail = true
    var sentCalls = 0
    TelemetryAndReportManager.testWebhookUrlOverride = "https://example.com/exec"
    TelemetryAndReportManager.testTransport = { _, _ ->
      sentCalls++
      if (shouldFail) -1 to "offline" else 200 to """{"ok":true}"""
    }

    for (i in 1..12) {
      val res =
        TelemetryAndReportManager.submitBugReport(
          context = context,
          category = "Other",
          description = "Issue #$i",
          includeDeviceInfo = true,
        )
      assertTrue(res.queued)
      assertFalse(res.uploaded)
    }

    assertEquals(10, TelemetryAndReportManager.getSnapshot(context).queuedReportsCount)

    shouldFail = false
    val flushed = TelemetryAndReportManager.flushQueuedReports(context)
    assertEquals(10, flushed)
    assertEquals(0, TelemetryAndReportManager.getSnapshot(context).queuedReportsCount)
  }

  @Test
  fun isWebhookSuccessRejectsHtmlErrorsAndFalseOk() {
    assertTrue(TelemetryAndReportManager.isWebhookSuccess(200, """{"ok":true}"""))
    assertFalse(TelemetryAndReportManager.isWebhookSuccess(200, """{"ok":false,"error":"bad"}"""))
    assertFalse(TelemetryAndReportManager.isWebhookSuccess(200, """<!DOCTYPE html><html>Exception</html>"""))
    assertFalse(TelemetryAndReportManager.isWebhookSuccess(500, "Server error"))
    assertFalse(TelemetryAndReportManager.isWebhookSuccess(-1, "Offline"))
  }

  @Test
  fun buildDeviceSnapshotContainsLocaleOnlyWithoutGps() {
    val json = TelemetryAndReportManager.buildDeviceSnapshotJson(context)
    assertTrue(json.has("deviceName"))
    assertTrue(json.has("countryCode"))
    assertTrue(json.has("countryName"))
    assertTrue(json.has("locale"))
    assertTrue(json.has("timezone"))
    assertFalse(json.has("latitude"))
    assertFalse(json.has("longitude"))
    assertFalse(json.has("gps"))
  }

  @Test
  fun webUiContainsDianSybexTechBrandingContactsAndReportWiring() {
    val html =
      WebUiTemplate.buildHtml(
        currentPath = "/",
        batteryPercent = 90,
        isCharging = false,
        usedText = "10 GB",
        totalText = "64 GB",
        freeText = "54 GB",
        usedPercent = 16,
        initialItemsJson = "[]",
        deviceModel = "Test Device",
        pinLockEnabled = false,
        geminiEnabled = false,
      )
    assertTrue(html.contains(DeveloperInfo.DEVELOPER_NAME))
    assertTrue(html.contains(DeveloperInfo.WHATSAPP_NUMBER))
    assertTrue(html.contains(DeveloperInfo.EMAIL))
    assertTrue(html.contains(DeveloperInfo.WEBSITE_HOST))
    assertTrue(html.contains(DeveloperInfo.GITHUB_HANDLE))
    assertTrue(html.contains("/api/report"))
    assertFalse(html.contains("diansybextech.com"))
    assertFalse(html.contains("Created by diansybextech"))
  }
}
