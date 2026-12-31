package com.example

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.lanfilebox.cloud.AdminAccountEntitlement
import com.example.lanfilebox.cloud.AdminAnalyticsEngine
import com.example.lanfilebox.cloud.AdminDeviceMetricDoc
import com.example.lanfilebox.cloud.BillingConfig
import com.example.lanfilebox.cloud.PaymentSubmissionDoc
import com.example.lanfilebox.cloud.ProEntitlementManager
import com.example.lanfilebox.cloud.PublicBugReportDoc
import com.example.lanfilebox.cloud.TrialClaimDoc
import com.example.lanfilebox.cloud.UserEntitlementDoc
import com.example.lanfilebox.cloud.UserProfileDoc
import com.example.ui.AdminAnalyticsDashboard
import com.example.ui.AdminBugReportsTab
import com.example.ui.TrialRetentionBanner
import com.example.ui.theme.ServerHubTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AdminAnalyticsUiTest {

  @get:Rule
  val composeRule = createComposeRule()

  @Test
  fun adminAnalyticsDashboard_rendersActiveProMetricsConversionFunnelAndRosterFilters() {
    val now = 1_750_000_000_000L
    val dayMs = 24L * 60L * 60L * 1000L
    val analytics = AdminAnalyticsEngine.compute(
      devices = listOf(
        AdminDeviceMetricDoc(id = "d1", installId = "d1", countryName = "Uganda", opensLast7Days = 8, signedIn = true, linkedUserId = "u1", linkedEmail = "alice@ug.com", planTier = "quarterly"),
        AdminDeviceMetricDoc(id = "d2", installId = "d2", countryName = "Uganda", opensLast7Days = 4, signedIn = true, linkedUserId = "u2", linkedEmail = "bob@ug.com", planTier = "trial"),
      ),
      users = listOf(
        UserProfileDoc(id = "u1", userId = "u1", displayName = "Alice", email = "alice@ug.com"),
        UserProfileDoc(id = "u2", userId = "u2", displayName = "Bob", email = "bob@ug.com"),
      ),
      entitlements = listOf(
        AdminAccountEntitlement("u1", UserEntitlementDoc(id = "current", tier = "quarterly", planName = "3 Months Pro", active = true, proFeaturesUnlocked = true, expiresAtMs = now + 80 * dayMs, source = "ai_verified")),
        AdminAccountEntitlement("u2", UserEntitlementDoc(id = "current", tier = "trial", planName = "7-Day Free Trial", active = true, proFeaturesUnlocked = true, expiresAtMs = now + 5 * dayMs, source = "trial", trialInstallId = "d2")),
      ),
      trialClaims = listOf(
        TrialClaimDoc(id = "d1", installId = "d1", userId = "u1"),
        TrialClaimDoc(id = "d2", installId = "d2", userId = "u2"),
      ),
      submissions = listOf(
        PaymentSubmissionDoc(id = "p1", userId = "u1", userEmail = "alice@ug.com", selectedPlan = "quarterly", expectedAmountUgx = 10_000L, amountUgx = 10_000L, status = "auto_approved", confidenceScore = 0.95),
      ),
      billingConfig = BillingConfig(),
      nowMs = now,
    )

    composeRule.setContent {
      ServerHubTheme {
        AdminAnalyticsDashboard(analytics = analytics, billingConfig = BillingConfig())
      }
    }
    composeRule.waitForIdle()

    composeRule.onNodeWithTag("admin_analytics_dashboard").assertIsDisplayed()
    composeRule.onNodeWithTag("admin_analytics_hero_card").assertIsDisplayed()
    composeRule.onNodeWithTag("admin_kpi_active_pro").assertIsDisplayed()
    composeRule.onNodeWithTag("admin_kpi_trial_conversion").assertIsDisplayed()
    composeRule.onNodeWithTag("admin_analytics_funnel_card").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("admin_analytics_tiers_card").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("admin_analytics_roster_card").performScrollTo().assertIsDisplayed()

    composeRule.onNodeWithTag("admin_roster_filter_converted").performScrollTo().performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("admin_roster_filter_trial").performScrollTo().performClick()
    composeRule.waitForIdle()
  }

  @Test
  fun adminBugReportsTab_expandsCrashTraceFiltersAndTriggersResolutionCallback() {
    val reports = listOf(
      PublicBugReportDoc(
        id = "bug_crash_1",
        installId = "dev_1",
        category = "Crash Report",
        description = "Native player crashed on FLAC seek.",
        crashTrace = "java.lang.IllegalStateException: Bad seek offset\n  at MusicPlayer.seek(Music.kt:42)",
        appVersion = "4.7",
        deviceName = "Pixel 9",
        androidVersion = "15",
        countryCode = "UG",
        status = "open",
      ),
      PublicBugReportDoc(
        id = "bug_done_2",
        installId = "dev_2",
        category = "Web UI",
        description = "Old fixed layout bug.",
        appVersion = "4.6",
        status = "resolved",
      ),
    )

    var resolvedTargetId: String? = null
    var resolvedValue: Boolean? = null

    composeRule.setContent {
      ServerHubTheme {
        Column(modifier = Modifier.fillMaxSize()) {
          AdminBugReportsTab(
            reports = reports,
            onSetResolved = { doc, resolved ->
              resolvedTargetId = doc.id
              resolvedValue = resolved
            },
          )
        }
      }
    }
    composeRule.waitForIdle()

    composeRule.onNodeWithTag("admin_bug_reports_tab").assertIsDisplayed()
    composeRule.onNodeWithTag("admin_bug_row_bug_crash_1").assertIsDisplayed()
    composeRule.onNodeWithTag("admin_bug_toggle_trace_bug_crash_1").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithText("java.lang.IllegalStateException: Bad seek offset\n  at MusicPlayer.seek(Music.kt:42)").assertIsDisplayed()

    composeRule.onNodeWithTag("admin_bug_resolve_bug_crash_1").performClick()
    composeRule.waitForIdle()
    assertEquals("bug_crash_1", resolvedTargetId)
    assertEquals(true, resolvedValue)

    composeRule.onNodeWithTag("admin_bugs_filter_resolved").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("admin_bug_row_bug_done_2").assertIsDisplayed()
  }

  @Test
  fun trialRetentionBanner_displaysCountdownPricingAndTriggersActions() {
    var upgraded = false
    var dismissed = false
    val prompt = ProEntitlementManager.TrialRetentionPrompt.ExpiringSoon(
      hoursRemaining = 8,
      expiresAtMs = 1_750_000_000_000L,
    )

    composeRule.setContent {
      ServerHubTheme {
        TrialRetentionBanner(
          prompt = prompt,
          billingConfig = BillingConfig(monthlyPriceUgx = 4_000L),
          onUpgradeNow = { upgraded = true },
          onDismiss = { dismissed = true },
        )
      }
    }
    composeRule.waitForIdle()

    composeRule.onNodeWithTag("trial_retention_banner").assertIsDisplayed()
    composeRule.onNodeWithText("Your 7-Day Trial ends in 8h").assertIsDisplayed()
    composeRule.onNodeWithTag("trial_nudge_upgrade_btn").performClick()
    composeRule.onNodeWithTag("trial_nudge_dismiss_btn").performClick()
    assertTrue(upgraded)
    assertTrue(dismissed)
  }

  @Test
  fun serverPreferences_trialNudgeCooldownRespectsStageAndExpiry() {
    val context = ApplicationProvider.getApplicationContext<android.content.Context>()
    val prefs = ServerPreferences(context)
    val expiresAt = 1_750_100_000_000L
    val t0 = 1_750_000_000_000L
    val hourMs = 60L * 60L * 1000L

    assertFalse(prefs.isTrialNudgeDismissed(expiresAt, isExpiredStage = false, nowMs = t0))
    prefs.dismissTrialNudge(expiresAt, isExpiredStage = false, nowMs = t0)
    // Still inside 12h cooldown for expiring-soon stage
    assertTrue(prefs.isTrialNudgeDismissed(expiresAt, isExpiredStage = false, nowMs = t0 + 6 * hourMs))
    // Cooldown ends after 12h
    assertFalse(prefs.isTrialNudgeDismissed(expiresAt, isExpiredStage = false, nowMs = t0 + 13 * hourMs))
    // Stage transition to expired ignores prior expiring-soon dismissal
    assertFalse(prefs.isTrialNudgeDismissed(expiresAt, isExpiredStage = true, nowMs = t0 + 1 * hourMs))

    prefs.dismissTrialNudge(expiresAt, isExpiredStage = true, nowMs = t0)
    // Post-expiry cooldown is 24h
    assertTrue(prefs.isTrialNudgeDismissed(expiresAt, isExpiredStage = true, nowMs = t0 + 18 * hourMs))
    assertFalse(prefs.isTrialNudgeDismissed(expiresAt, isExpiredStage = true, nowMs = t0 + 25 * hourMs))
  }
}
