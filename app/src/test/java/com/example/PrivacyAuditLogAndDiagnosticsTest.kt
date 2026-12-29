package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.lanfilebox.PrivacyAuditLog
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PrivacyAuditLogAndDiagnosticsTest {

  private lateinit var context: Context

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    PrivacyAuditLog.resetForTest(context)
  }

  @After
  fun tearDown() {
    PrivacyAuditLog.resetForTest(context)
  }

  @Test
  fun sanitizeText_redactsTokensPinsCoordinatesAndPhoneNumbers() {
    val raw = "token=abc123 pin:9876 loc=37.774929,-122.419416 phone=+15551234567"
    val clean = PrivacyAuditLog.sanitizeText(raw, maxLen = 200)
    assertFalse("token leaked: $clean", clean.contains("abc123"))
    assertFalse("pin leaked: $clean", clean.contains("9876"))
    assertFalse("lat leaked: $clean", clean.contains("37.774929"))
    assertFalse("lon leaked: $clean", clean.contains("-122.419416"))
    assertFalse("phone leaked: $clean", clean.contains("5551234567"))
    assertTrue(clean.contains("[redacted]"))
    assertTrue(clean.contains("[coord]"))
    assertTrue(clean.contains("[num]"))
  }

  @Test
  fun recordAndCapabilityToggle_boundsEntriesAndPersistsDisabledState() {
    assertTrue(PrivacyAuditLog.isCapabilityEnabled(context, PrivacyAuditLog.CAP_SMS))
    PrivacyAuditLog.setCapabilityEnabled(context, PrivacyAuditLog.CAP_SMS, false)
    assertFalse(PrivacyAuditLog.isCapabilityEnabled(context, PrivacyAuditLog.CAP_SMS))

    for (i in 1..70) {
      PrivacyAuditLog.record(
        context = context,
        actionType = "file_delete",
        actorRole = "lan",
        result = "allowed",
        summary = "item_$i",
        timestampMs = 1_000L + i,
      )
    }
    assertEquals(60, PrivacyAuditLog.entries.value.size)
    assertEquals("item_70", PrivacyAuditLog.entries.value.first().summary)

    val report =
      PrivacyAuditLog.buildRedactedSummaryReport(
        context = context,
        runtime =
          ServerRuntimeState(
            status = ServerStatus.RUNNING,
            port = 8080,
            bindIp = ServerPreferences.BIND_ALL_INTERFACES,
            configuredBindIp = "192.168.1.50",
            wildcardFallbackActive = true,
            primaryIp = "192.168.1.51",
            activeConnections = 2,
            rejectedConnections = 1,
            timedOutConnections = 3,
          ),
      )
    assertTrue(report.contains("Fallback active: true"))
    assertTrue(report.contains("loopback-only"))
    assertTrue(report.contains("rejected=1"))
    assertTrue(report.contains("timedOut=3"))
    assertTrue(report.contains("sms"))

    PrivacyAuditLog.clearEntries(context)
    assertTrue(PrivacyAuditLog.entries.value.isEmpty())
    // Clearing audit log must not re-enable disabled capabilities.
    assertFalse(PrivacyAuditLog.isCapabilityEnabled(context, PrivacyAuditLog.CAP_SMS))
  }
}
