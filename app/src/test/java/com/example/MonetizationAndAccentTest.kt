package com.example

import com.example.lanfilebox.AccentColorEngine
import com.example.lanfilebox.cloud.AdminAccountEntitlement
import com.example.lanfilebox.cloud.AdminAnalyticsEngine
import com.example.lanfilebox.cloud.AdminConfig
import com.example.lanfilebox.cloud.AdminDeviceMetricDoc
import com.example.lanfilebox.cloud.BillingConfig
import com.example.lanfilebox.cloud.ExtractedReceipt
import com.example.lanfilebox.cloud.MobileMoneyReceiptRules
import com.example.lanfilebox.cloud.PaymentSubmissionDoc
import com.example.lanfilebox.cloud.ProEntitlementManager
import com.example.lanfilebox.cloud.ProFeature
import com.example.lanfilebox.cloud.ReceiptDecisionStatus
import com.example.lanfilebox.cloud.SubscriptionPlan
import com.example.lanfilebox.cloud.TrialClaimDoc
import com.example.lanfilebox.cloud.UserEntitlementDoc
import com.example.lanfilebox.cloud.UserProfileDoc
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MonetizationAndAccentTest {

  @Test
  fun accentHexNormalizationBlocksCssInjection() {
    assertEquals("#22D3EE", AccentColorEngine.normalizeHex("#22d3ee"))
    assertEquals("#10B981", AccentColorEngine.normalizeHex(" 10b981 "))
    assertNull(AccentColorEngine.normalizeHex("red; } body { display: none;"))
    assertNull(AccentColorEngine.normalizeHex("#123"))
    assertNull(AccentColorEngine.normalizeHex("javascript:alert(1)"))
    assertNull(AccentColorEngine.normalizeHex("   "))

    assertEquals("", AccentColorEngine.buildWebUiAccentStyleBlock("red; } body {"))
    val css = AccentColorEngine.buildWebUiAccentStyleBlock("#8b5cf6")
    assertTrue(css.contains("--accent: #8B5CF6;"))
    assertTrue(css.contains("<style id=\"lanbox-accent-theme\">"))
  }

  @Test
  fun accentDerivedTokensMaintainReadableContrast() {
    val samples = listOf("#000000", "#FFFFFF", "#22D3EE", "#F59E0B", "#1E293B", "#FB7185")
    for (hex in samples) {
      val tokens = AccentColorEngine.deriveTokens(hex)
      val primary = AccentColorEngine.parseRgb(tokens.primaryHex)!!
      val onPrimary = AccentColorEngine.parseRgb(tokens.onPrimaryHex)!!
      val ratio = AccentColorEngine.contrastRatio(primary, onPrimary)
      assertTrue("Contrast ratio too low for $hex ($ratio)", ratio >= 4.5)
    }
  }

  @Test
  fun adminEmailRequiresVerifiedStatusAndIgnoresCase() {
    assertTrue(AdminConfig.isAdminEmail("Kakumba19@gmail.com", true))
    assertTrue(AdminConfig.isAdminEmail("  kakumba19@gmail.com  ", true))
    assertFalse(AdminConfig.isAdminEmail("kakumba19@gmail.com", false))
    assertFalse(AdminConfig.isAdminEmail("other@gmail.com", true))
  }

  @Test
  fun entitlementExpiryAndLifetimeBehavior() {
    val now = 1_700_000_000_000L
    val activeTrial = UserEntitlementDoc(
      tier = "trial",
      planName = "7-Day Free Trial",
      active = true,
      proFeaturesUnlocked = true,
      expiresAtMs = now + 3L * 24L * 60L * 60L * 1000L,
    )
    val trialSnap = ProEntitlementManager.fromEntitlement(isSignedIn = true, doc = activeTrial, nowMs = now)
    assertTrue(trialSnap.isPro)
    assertFalse(trialSnap.isExpired)
    assertEquals(3, trialSnap.daysRemaining(now))
    assertTrue(trialSnap.hasFeature(ProFeature.GEMINI_ASSISTANT))

    val expiredMonthly = UserEntitlementDoc(
      tier = "monthly",
      planName = "Monthly Pro",
      active = true,
      proFeaturesUnlocked = true,
      expiresAtMs = now - 1_000L,
    )
    val expiredSnap = ProEntitlementManager.fromEntitlement(isSignedIn = true, doc = expiredMonthly, nowMs = now)
    assertFalse(expiredSnap.isPro)
    assertTrue(expiredSnap.isExpired)
    assertEquals("free", expiredSnap.tier)
    assertNull(expiredSnap.daysRemaining(now))

    val lifetime = UserEntitlementDoc(
      tier = "lifetime",
      planName = "Lifetime Pro",
      active = true,
      proFeaturesUnlocked = true,
      expiresAtMs = 0L,
    )
    val lifetimeSnap = ProEntitlementManager.fromEntitlement(isSignedIn = true, doc = lifetime, nowMs = now)
    assertTrue(lifetimeSnap.isPro)
    assertFalse(lifetimeSnap.isExpired)
    assertNull(lifetimeSnap.daysRemaining(now))
  }

  @Test
  fun ugandaMobileMoneyReceiptRulesMatchAndGuardReplays() {
    assertTrue(MobileMoneyReceiptRules.isMatchingRecipientPhone("0754851585"))
    assertTrue(MobileMoneyReceiptRules.isMatchingRecipientPhone("+256 754 851 585"))
    assertTrue(MobileMoneyReceiptRules.isMatchingRecipientPhone("256754851585"))
    assertFalse(MobileMoneyReceiptRules.isMatchingRecipientPhone("0772123456"))

    assertTrue(MobileMoneyReceiptRules.isMatchingRecipientName("TEDDY KIRABO"))
    assertTrue(MobileMoneyReceiptRules.isMatchingRecipientName("Kirabo Teddy"))
    assertFalse(MobileMoneyReceiptRules.isMatchingRecipientName("John Doe"))

    val goodReceipt = ExtractedReceipt(
      isValidReceipt = true,
      network = "MTN Mobile Money",
      recipientName = "Teddy Kirabo",
      recipientPhone = "+256754851585",
      amountUgx = 10_000L,
      currency = "UGX",
      transactionId = "txn-12345678",
      receiptDate = "2026-12-30",
      confidenceScore = 0.94,
      aiSummary = "Clear MTN Uganda confirmation",
    )
    val autoDecision = MobileMoneyReceiptRules.evaluateDecision(
      extracted = goodReceipt,
      plan = SubscriptionPlan.QUARTERLY,
      alreadyUsedTransaction = false,
    )
    assertEquals(ReceiptDecisionStatus.AUTO_APPROVE, autoDecision.status)
    assertEquals("0754851585", autoDecision.normalizedPhone)
    assertEquals("TXN-12345678", autoDecision.normalizedTxId)

    val dupDecision = MobileMoneyReceiptRules.evaluateDecision(
      extracted = goodReceipt,
      plan = SubscriptionPlan.QUARTERLY,
      alreadyUsedTransaction = true,
    )
    assertEquals(ReceiptDecisionStatus.DUPLICATE, dupDecision.status)

    val lowConfDecision = MobileMoneyReceiptRules.evaluateDecision(
      extracted = goodReceipt.copy(confidenceScore = 0.65),
      plan = SubscriptionPlan.QUARTERLY,
      alreadyUsedTransaction = false,
    )
    assertEquals(ReceiptDecisionStatus.PENDING_ADMIN_REVIEW, lowConfDecision.status)

    val foreignCurrency = MobileMoneyReceiptRules.evaluateDecision(
      extracted = goodReceipt.copy(currency = "KES"),
      plan = SubscriptionPlan.MONTHLY,
      alreadyUsedTransaction = false,
    )
    assertEquals(ReceiptDecisionStatus.REJECT, foreignCurrency.status)

    val nonReceipt = MobileMoneyReceiptRules.evaluateDecision(
      extracted = goodReceipt.copy(isValidReceipt = false),
      plan = SubscriptionPlan.MONTHLY,
      alreadyUsedTransaction = false,
    )
    assertEquals(ReceiptDecisionStatus.REJECT, nonReceipt.status)

    assertNotNull(SubscriptionPlan.fromTier("lifetime"))
    assertEquals(15_000L, SubscriptionPlan.LIFETIME.amountUgx)
    assertEquals(4_000L, SubscriptionPlan.MONTHLY.amountUgx)
    assertEquals(10_000L, SubscriptionPlan.QUARTERLY.amountUgx)
  }

  @Test
  fun freeCallQuotaAndNewProFeaturesEnforced() {
    assertEquals(3, ProEntitlementManager.FREE_MAX_DAILY_CALLS)
    assertTrue(ProEntitlementManager.canPlaceFreeCall(usedToday = 0, isPro = false))
    assertTrue(ProEntitlementManager.canPlaceFreeCall(usedToday = 2, isPro = false))
    assertFalse(ProEntitlementManager.canPlaceFreeCall(usedToday = 3, isPro = false))
    assertFalse(ProEntitlementManager.canPlaceFreeCall(usedToday = 5, isPro = false))
    assertTrue(ProEntitlementManager.canPlaceFreeCall(usedToday = 10, isPro = true))

    val freeSnap = ProEntitlementManager.fromEntitlement(isSignedIn = false, doc = null)
    assertFalse(freeSnap.hasFeature(ProFeature.MUSIC_PLAYER))
    assertFalse(freeSnap.hasFeature(ProFeature.FILE_VIEWER))
    assertFalse(freeSnap.hasFeature(ProFeature.UNLIMITED_CALLS))

    val proDoc = UserEntitlementDoc(
      tier = "monthly",
      planName = "Monthly Pro",
      active = true,
      proFeaturesUnlocked = true,
      expiresAtMs = System.currentTimeMillis() + 86_400_000L,
    )
    val proSnap = ProEntitlementManager.fromEntitlement(isSignedIn = true, doc = proDoc)
    assertTrue(proSnap.hasFeature(ProFeature.MUSIC_PLAYER))
    assertTrue(proSnap.hasFeature(ProFeature.FILE_VIEWER))
    assertTrue(proSnap.hasFeature(ProFeature.UNLIMITED_CALLS))
  }

  @Test
  fun customBillingConfigUpdatesPricingAndReceiptRules() {
    val customBilling = BillingConfig(
      recipientPhone = "0772112233",
      recipientName = "Amina Nakato",
      countryNotice = "Uganda MTN & Airtel",
      monthlyPriceUgx = 5_000L,
      quarterlyPriceUgx = 12_000L,
      lifetimePriceUgx = 25_000L,
      currency = "UGX",
    )
    assertNull(customBilling.validate())
    assertEquals(5_000L, customBilling.amountFor(SubscriptionPlan.MONTHLY))
    assertEquals(12_000L, customBilling.amountFor(SubscriptionPlan.QUARTERLY))
    assertEquals(25_000L, customBilling.amountFor(SubscriptionPlan.LIFETIME))
    assertEquals("Save UGX 3,000", customBilling.badgeFor(SubscriptionPlan.QUARTERLY))
    assertEquals("0772112233", customBilling.normalizedLocalPhone())

    assertTrue(MobileMoneyReceiptRules.isMatchingRecipientPhone("+256 772 112233", customBilling.recipientPhone))
    assertFalse(MobileMoneyReceiptRules.isMatchingRecipientPhone("0754851585", customBilling.recipientPhone))
    assertTrue(MobileMoneyReceiptRules.isMatchingRecipientName("Nakato Amina", customBilling.recipientName))
    assertFalse(MobileMoneyReceiptRules.isMatchingRecipientName("Teddy Kirabo", customBilling.recipientName))

    val receipt = ExtractedReceipt(
      isValidReceipt = true,
      network = "Airtel Money",
      recipientName = "AMINA NAKATO",
      recipientPhone = "256772112233",
      amountUgx = 5_000L,
      currency = "UGX",
      transactionId = "AM-987654",
      receiptDate = "2026-12-31",
      confidenceScore = 0.95,
      aiSummary = "Matched custom admin recipient",
    )
    val decision = MobileMoneyReceiptRules.evaluateDecision(
      extracted = receipt,
      plan = SubscriptionPlan.MONTHLY,
      alreadyUsedTransaction = false,
      billingConfig = customBilling,
    )
    assertEquals(ReceiptDecisionStatus.AUTO_APPROVE, decision.status)
    assertEquals("0772112233", decision.normalizedPhone)

    val invalidBilling = customBilling.copy(monthlyPriceUgx = 500L)
    assertNotNull(invalidBilling.validate())
  }

  @Test
  fun adminAnalyticsEngineComputesActiveProAndTrialConversionRates() {
    val now = 1_750_000_000_000L
    val dayMs = 24L * 60L * 60L * 1000L

    // Users:
    // u1: Started trial -> converted to Monthly Pro (active, ai_verified)
    // u2: Started trial -> still on active Trial (expiring in 2 days)
    // u3: Started trial -> Trial expired, unconverted
    // u4: Skipped trial -> Direct Lifetime Pro (active, admin_manual)
    // u5: Signed-in Free user
    val users = listOf(
      UserProfileDoc(id = "u1", userId = "u1", displayName = "Alice", email = "alice@ug.com"),
      UserProfileDoc(id = "u2", userId = "u2", displayName = "Bob", email = "bob@ug.com"),
      UserProfileDoc(id = "u3", userId = "u3", displayName = "Carol", email = "carol@ug.com"),
      UserProfileDoc(id = "u4", userId = "u4", displayName = "Dan", email = "dan@ug.com"),
      UserProfileDoc(id = "u5", userId = "u5", displayName = "Eve", email = "eve@ug.com"),
    )

    val devices = listOf(
      AdminDeviceMetricDoc(id = "d1", installId = "d1", deviceManufacturer = "samsung", deviceModel = "SM-A546E", deviceName = "Samsung SM-A546E", countryName = "Uganda", opensLast7Days = 10, serverStarts = 3, signedIn = true, linkedUserId = "u1", linkedEmail = "alice@ug.com", planTier = "monthly"),
      AdminDeviceMetricDoc(id = "d2", installId = "d2", deviceManufacturer = "TECNO", deviceModel = "TECNO KJ5", deviceName = "TECNO KJ5", countryName = "Uganda", opensLast7Days = 5, serverStarts = 2, signedIn = true, linkedUserId = "u2", linkedEmail = "bob@ug.com", planTier = "trial"),
      AdminDeviceMetricDoc(id = "d3", installId = "d3", deviceManufacturer = "Infinix", deviceModel = "X6833B", deviceName = "Infinix X6833B", countryName = "Kenya", opensLast7Days = 0, serverStarts = 1, signedIn = true, linkedUserId = "u3", linkedEmail = "carol@ug.com", planTier = "trial"),
      AdminDeviceMetricDoc(id = "d4", installId = "d4", deviceManufacturer = "samsung", deviceModel = "SM-S928B", deviceName = "Samsung SM-S928B", countryName = "Uganda", opensLast7Days = 12, serverStarts = 4, signedIn = true, linkedUserId = "u4", linkedEmail = "dan@ug.com", planTier = "lifetime"),
      AdminDeviceMetricDoc(id = "d5", installId = "d5", deviceManufacturer = "Xiaomi", deviceModel = "23129RAA4G", deviceName = "Xiaomi 23129RAA4G", countryName = "Uganda", opensLast7Days = 2, serverStarts = 0, signedIn = true, linkedUserId = "u5", linkedEmail = "eve@ug.com", planTier = "free"),
      AdminDeviceMetricDoc(id = "d6", installId = "d6", deviceManufacturer = "Google", deviceModel = "Pixel 8", deviceName = "Google Pixel 8", countryName = "Uganda", opensLast7Days = 1, serverStarts = 0, signedIn = false, linkedUserId = null, planTier = "free"),
    )

    val entitlements = listOf(
      AdminAccountEntitlement("u1", UserEntitlementDoc(id = "current", tier = "monthly", planName = "Monthly Pro", active = true, proFeaturesUnlocked = true, expiresAtMs = now + 20 * dayMs, source = "ai_verified")),
      AdminAccountEntitlement("u2", UserEntitlementDoc(id = "current", tier = "trial", planName = "7-Day Free Trial", active = true, proFeaturesUnlocked = true, expiresAtMs = now + 2 * dayMs, source = "trial", trialInstallId = "d2")),
      AdminAccountEntitlement("u3", UserEntitlementDoc(id = "current", tier = "trial", planName = "7-Day Free Trial", active = true, proFeaturesUnlocked = true, expiresAtMs = now - dayMs, source = "trial", trialInstallId = "d3")),
      AdminAccountEntitlement("u4", UserEntitlementDoc(id = "current", tier = "lifetime", planName = "Lifetime Pro", active = true, proFeaturesUnlocked = true, expiresAtMs = 0L, source = "admin_manual")),
    )

    val trialClaims = listOf(
      TrialClaimDoc(id = "d1", installId = "d1", userId = "u1"),
      TrialClaimDoc(id = "d2", installId = "d2", userId = "u2"),
      TrialClaimDoc(id = "d3", installId = "d3", userId = "u3"),
    )

    val submissions = listOf(
      PaymentSubmissionDoc(id = "pay1", userId = "u1", userEmail = "alice@ug.com", selectedPlan = "monthly", expectedAmountUgx = 4_000L, amountUgx = 4_000L, status = "auto_approved", confidenceScore = 0.96),
      PaymentSubmissionDoc(id = "pay2", userId = "u4", userEmail = "dan@ug.com", selectedPlan = "lifetime", expectedAmountUgx = 15_000L, amountUgx = 15_000L, status = "approved", confidenceScore = 0.80),
      PaymentSubmissionDoc(id = "pay3", userId = "u5", userEmail = "eve@ug.com", selectedPlan = "quarterly", expectedAmountUgx = 10_000L, amountUgx = 10_000L, status = "pending_review", confidenceScore = 0.62),
    )

    val summary = AdminAnalyticsEngine.compute(
      devices = devices,
      users = users,
      entitlements = entitlements,
      trialClaims = trialClaims,
      submissions = submissions,
      billingConfig = BillingConfig(),
      nowMs = now,
    )

    assertEquals(6, summary.totalDevices)
    assertEquals(5, summary.signedInDevices)
    assertEquals(1, summary.guestDevices)
    assertEquals(5, summary.active7dDevices)
    assertEquals(5, summary.totalSignedInUsers)

    assertEquals(2, summary.activePaidSubscribers) // u1 Monthly + u4 Lifetime
    assertEquals(1, summary.activeTrialSubscribers) // u2
    assertEquals(3, summary.totalActiveUnlocked)
    assertEquals(1, summary.expiredTrialCount) // u3
    assertEquals(1, summary.expiringSoonCount) // u2 expires in 2d <= 72h
    assertEquals(1, summary.activeMonthlyCount)
    assertEquals(1, summary.activeLifetimeCount)

    // Trial conversion: u1, u2, u3 started trial (3 total); u1 converted (1/3 = 33.33%)
    assertEquals(3, summary.totalTrialsStarted)
    assertEquals(1, summary.convertedFromTrialCount)
    assertEquals(1, summary.expiredUnconvertedTrialsCount)
    assertEquals(1, summary.directPaidCount) // u4
    assertEquals(33.33, summary.trialConversionRatePercent, 0.1)
    assertEquals(40.0, summary.overallPaidConversionPercent, 0.1) // 2 paid / 5 signed-in accounts

    assertEquals(19_000L, summary.totalApprovedRevenueUgx)
    assertEquals(4_000L, summary.estimatedMrrUgx)
    assertEquals(1, summary.aiAutoApprovedCount)
    assertEquals(1, summary.adminApprovedSubmissionsCount)
    assertEquals(1, summary.pendingReviewCount)
    assertEquals(33.33, summary.aiAutoApprovalRatePercent, 0.1)

    assertEquals(1, summary.sourceAiVerifiedCount)
    assertEquals(1, summary.sourceAdminManualCount)
    assertEquals(1, summary.sourceTrialCount)

    assertEquals("Uganda", summary.topCountries.first().countryName)
    assertEquals(2, summary.topCountries.first().activeProCount)
    assertEquals(1, summary.topCountries.first().activeTrialCount)
    assertTrue(summary.subscriberRoster.first { it.userId == "u1" }.convertedFromTrial)
  }

  @Test
  fun evaluateTrialRetentionPrompt_triggersWithin24hAndPostExpiryFollowUpOnly() {
    val now = 1_750_000_000_000L
    val hourMs = 60L * 60L * 1000L

    // Trial with 36h remaining -> no prompt yet
    val earlyTrial = ProEntitlementManager.fromEntitlement(
      isSignedIn = true,
      doc = UserEntitlementDoc(
        tier = "trial",
        planName = "7-Day Free Trial",
        active = true,
        proFeaturesUnlocked = true,
        expiresAtMs = now + 36 * hourMs,
      ),
      nowMs = now,
    )
    assertNull(ProEntitlementManager.evaluateTrialRetentionPrompt(earlyTrial, nowMs = now))

    // Trial with 10h remaining -> ExpiringSoon
    val expiringTrial = ProEntitlementManager.fromEntitlement(
      isSignedIn = true,
      doc = UserEntitlementDoc(
        tier = "trial",
        planName = "7-Day Free Trial",
        active = true,
        proFeaturesUnlocked = true,
        expiresAtMs = now + 10 * hourMs,
      ),
      nowMs = now,
    )
    val soonPrompt = ProEntitlementManager.evaluateTrialRetentionPrompt(expiringTrial, nowMs = now)
    assertTrue(soonPrompt is ProEntitlementManager.TrialRetentionPrompt.ExpiringSoon)
    assertEquals(10, (soonPrompt as ProEntitlementManager.TrialRetentionPrompt.ExpiringSoon).hoursRemaining)
    assertFalse(soonPrompt.isExpiredStage)

    // Trial expired 6h ago -> ExpiredRecently
    val expiredTrial = ProEntitlementManager.fromEntitlement(
      isSignedIn = true,
      doc = UserEntitlementDoc(
        tier = "trial",
        planName = "7-Day Free Trial",
        active = true,
        proFeaturesUnlocked = true,
        expiresAtMs = now - 6 * hourMs,
      ),
      nowMs = now,
    )
    val expiredPrompt = ProEntitlementManager.evaluateTrialRetentionPrompt(expiredTrial, nowMs = now)
    assertTrue(expiredPrompt is ProEntitlementManager.TrialRetentionPrompt.ExpiredRecently)
    assertTrue(expiredPrompt!!.isExpiredStage)

    // Trial expired 20 days ago -> outside 14-day follow-up window
    val staleExpiredTrial = ProEntitlementManager.fromEntitlement(
      isSignedIn = true,
      doc = UserEntitlementDoc(
        tier = "trial",
        planName = "7-Day Free Trial",
        active = true,
        proFeaturesUnlocked = true,
        expiresAtMs = now - 20L * 24L * hourMs,
      ),
      nowMs = now,
    )
    assertNull(ProEntitlementManager.evaluateTrialRetentionPrompt(staleExpiredTrial, nowMs = now))

    // Paid monthly user & Admin never see trial retention prompts
    val adminSnap = expiringTrial.copy(isAdmin = true)
    assertNull(ProEntitlementManager.evaluateTrialRetentionPrompt(adminSnap, nowMs = now))

    val paidSnap = ProEntitlementManager.fromEntitlement(
      isSignedIn = true,
      doc = UserEntitlementDoc(
        tier = "monthly",
        planName = "Monthly Pro",
        active = true,
        proFeaturesUnlocked = true,
        expiresAtMs = now + 10 * hourMs,
      ),
      nowMs = now,
    )
    assertNull(ProEntitlementManager.evaluateTrialRetentionPrompt(paidSnap, nowMs = now))
  }
}
