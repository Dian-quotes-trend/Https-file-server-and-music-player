package com.example.lanfilebox.cloud

import java.util.Locale

data class CountryAnalyticsRow(
  val countryName: String,
  val deviceCount: Int,
  val activeProCount: Int,
  val activeTrialCount: Int,
)

data class SubscriberAnalyticsRow(
  val userId: String,
  val label: String,
  val email: String?,
  val tier: String,
  val planName: String,
  val source: String,
  val isActive: Boolean,
  val isPaid: Boolean,
  val isTrial: Boolean,
  val isExpired: Boolean,
  val convertedFromTrial: Boolean,
  val expiresAtMs: Long,
  val daysRemaining: Int?,
  val countryName: String?,
)

data class PlanTierSummary(
  val tier: String,
  val label: String,
  val activeCount: Int,
  val approvedSubmissions: Int,
  val revenueUgx: Long,
)

data class AdminAnalyticsSummary(
  val totalDevices: Int = 0,
  val filteredEmulatorDevicesCount: Int = 0,
  val signedInDevices: Int = 0,
  val guestDevices: Int = 0,
  val active7dDevices: Int = 0,
  val totalSignedInUsers: Int = 0,
  val totalOpens: Long = 0L,
  val totalServerStarts: Long = 0L,

  // Active Pro & Trial subscribers
  val activePaidSubscribers: Int = 0,
  val activeTrialSubscribers: Int = 0,
  val totalActiveUnlocked: Int = 0,
  val freeUsersCount: Int = 0,
  val expiredPaidCount: Int = 0,
  val expiredTrialCount: Int = 0,
  val expiringSoonCount: Int = 0,

  // Paid breakdown
  val activeMonthlyCount: Int = 0,
  val activeQuarterlyCount: Int = 0,
  val activeLifetimeCount: Int = 0,
  val activeLegacyProCount: Int = 0,

  // Trial funnel & conversion rates
  val totalTrialsStarted: Int = 0,
  val convertedFromTrialCount: Int = 0,
  val expiredUnconvertedTrialsCount: Int = 0,
  val directPaidCount: Int = 0,
  val trialConversionRatePercent: Double = 0.0,
  val overallPaidConversionPercent: Double = 0.0,
  val signInRatePercent: Double = 0.0,

  // Acquisition source counts (for active unlocked subscribers)
  val sourceAiVerifiedCount: Int = 0,
  val sourceAdminApprovedCount: Int = 0,
  val sourceAdminManualCount: Int = 0,
  val sourceTrialCount: Int = 0,

  // Revenue & Mobile Money pipeline
  val totalApprovedRevenueUgx: Long = 0L,
  val estimatedMrrUgx: Long = 0L,
  val totalSubmissions: Int = 0,
  val aiAutoApprovedCount: Int = 0,
  val adminApprovedSubmissionsCount: Int = 0,
  val pendingReviewCount: Int = 0,
  val rejectedCount: Int = 0,
  val aiAutoApprovalRatePercent: Double = 0.0,
  val averageAiConfidencePercent: Double = 0.0,

  val tierBreakdown: List<PlanTierSummary> = emptyList(),
  val topCountries: List<CountryAnalyticsRow> = emptyList(),
  val subscriberRoster: List<SubscriberAnalyticsRow> = emptyList(),
)

object AdminAnalyticsEngine {

  private const val EXPIRING_SOON_WINDOW_MS = 3L * 24L * 60L * 60L * 1000L
  private val PAID_TIERS = setOf("monthly", "quarterly", "lifetime", "pro", "supporter")

  fun compute(
    devices: List<AdminDeviceMetricDoc>,
    users: List<UserProfileDoc>,
    entitlements: List<AdminAccountEntitlement>,
    trialClaims: List<TrialClaimDoc>,
    submissions: List<PaymentSubmissionDoc>,
    billingConfig: BillingConfig = BillingConfig(),
    nowMs: Long = System.currentTimeMillis(),
    includeEmulators: Boolean = false,
  ): AdminAnalyticsSummary {
    val filteredEmulatorCount = devices.count { DeviceEnvironmentFilter.isEmulatorOrBuildMetric(it) }
    val effectiveDevices =
      if (includeEmulators) devices
      else devices.filterNot { DeviceEnvironmentFilter.isEmulatorOrBuildMetric(it) }

    val entByUid = linkedMapOf<String, UserEntitlementDoc>()
    for (item in entitlements) {
      val existing = entByUid[item.userId]
      if (existing == null || item.doc.id == CloudLimits.ENTITLEMENT_DOC_CURRENT) {
        entByUid[item.userId] = item.doc
      }
    }

    val userByUid = users.associateBy { it.userId.ifBlank { it.id } }

    // Map userIds -> primary device country/name for enriching subscriber rows
    val devicesByUid = linkedMapOf<String, MutableList<AdminDeviceMetricDoc>>()
    for (dev in effectiveDevices) {
      val uid = dev.linkedUserId?.takeIf { it.isNotBlank() } ?: continue
      devicesByUid.getOrPut(uid) { mutableListOf() }.add(dev)
    }

    val approvedSubmissionsByUid = submissions
      .filter { it.status == "auto_approved" || it.status == "approved" }
      .groupBy { it.userId }

    // Trial cohort: every unique userId or installId that has ever started a 7-day trial
    val trialClaimUserIds = linkedSetOf<String>()
    val claimedInstallIdsWithoutUid = linkedSetOf<String>()
    for (claim in trialClaims) {
      val uid = claim.userId.trim()
      val inst = claim.installId.trim().ifBlank { claim.id.trim() }
      if (uid.isNotBlank()) {
        trialClaimUserIds.add(uid)
      } else if (inst.isNotBlank()) {
        claimedInstallIdsWithoutUid.add(inst)
      }
    }
    for ((uid, ent) in entByUid) {
      if (ent.source.equals("trial", ignoreCase = true) ||
        ent.normalizedTier() == "trial" ||
        !ent.trialInstallId.isNullOrBlank()
      ) {
        trialClaimUserIds.add(uid)
      }
    }

    // Also inspect all known UIDs across users, entitlements, devices, trialClaims, submissions
    val allKnownUids = linkedSetOf<String>()
    allKnownUids.addAll(userByUid.keys.filter { it.isNotBlank() })
    allKnownUids.addAll(entByUid.keys.filter { it.isNotBlank() })
    allKnownUids.addAll(devicesByUid.keys.filter { it.isNotBlank() })
    allKnownUids.addAll(trialClaimUserIds)
    submissions.mapNotNullTo(allKnownUids) { it.userId.takeIf(String::isNotBlank) }

    var activePaid = 0
    var activeTrials = 0
    var expiredPaid = 0
    var expiredTrials = 0
    var expiringSoon = 0
    var activeMonthly = 0
    var activeQuarterly = 0
    var activeLifetime = 0
    var activeLegacyPro = 0

    var sourceAiVerified = 0
    var sourceAdminApproved = 0
    var sourceAdminManual = 0
    var sourceTrial = 0

    var convertedTrials = 0
    var directPaid = 0

    val countryStats = linkedMapOf<String, MutableList<Int>>() // [devices, activePro, activeTrials]
    fun ensureCountry(name: String): MutableList<Int> =
      countryStats.getOrPut(name) { mutableListOf(0, 0, 0) }

    for (dev in effectiveDevices) {
      val cName = dev.countryName.trim().ifBlank { dev.countryCode.trim().ifBlank { "Unknown" } }
      ensureCountry(cName)[0] += 1
    }

    val roster = mutableListOf<SubscriberAnalyticsRow>()
    val activeTierByUid = linkedMapOf<String, String>()

    for (uid in allKnownUids) {
      val entDoc = entByUid[uid]
      val snap = ProEntitlementManager.fromEntitlement(
        isSignedIn = true,
        doc = entDoc,
        nowMs = nowMs,
        userEmail = userByUid[uid]?.email,
        userUid = uid,
      )
      val rawTier = entDoc?.normalizedTier() ?: "free"
      val startedTrial = uid in trialClaimUserIds
      val hasPaidApproval = !approvedSubmissionsByUid[uid].isNullOrEmpty()
      val isCurrentlyPaid = snap.isPro && snap.tier in PAID_TIERS
      val isCurrentlyTrial = snap.isPro && snap.tier == "trial"
      val isExpiredPaid = !snap.isPro && snap.isExpired && rawTier in PAID_TIERS
      val isExpiredTrial = !snap.isPro && snap.isExpired && rawTier == "trial"
      val hasEverConvertedToPaid = isCurrentlyPaid || isExpiredPaid || hasPaidApproval

      if (startedTrial && hasEverConvertedToPaid) {
        convertedTrials += 1
      } else if (!startedTrial && hasEverConvertedToPaid) {
        directPaid += 1
      }

      if (isCurrentlyPaid) {
        activePaid += 1
        activeTierByUid[uid] = snap.tier
        when (snap.tier) {
          "monthly" -> activeMonthly += 1
          "quarterly" -> activeQuarterly += 1
          "lifetime" -> activeLifetime += 1
          else -> activeLegacyPro += 1
        }
      } else if (isCurrentlyTrial) {
        activeTrials += 1
        activeTierByUid[uid] = "trial"
      } else if (isExpiredPaid) {
        expiredPaid += 1
      } else if (isExpiredTrial) {
        expiredTrials += 1
      }

      if (snap.isPro && snap.expiresAtMs > nowMs && (snap.expiresAtMs - nowMs) <= EXPIRING_SOON_WINDOW_MS) {
        expiringSoon += 1
      }

      if (snap.isPro) {
        when (entDoc?.source?.lowercase(Locale.US)) {
          "ai_verified" -> sourceAiVerified += 1
          "admin_approved" -> sourceAdminApproved += 1
          "admin_manual" -> sourceAdminManual += 1
          "trial" -> sourceTrial += 1
          else -> {
            if (isCurrentlyTrial) sourceTrial += 1 else sourceAdminManual += 1
          }
        }
      }

      val primaryDev = devicesByUid[uid]?.maxByOrNull { it.updatedAt?.seconds ?: 0L }
      val devCountry = primaryDev?.countryName?.trim()?.ifBlank { primaryDev.countryCode.trim() }
      if (!devCountry.isNullOrBlank()) {
        val bucket = ensureCountry(devCountry)
        if (isCurrentlyPaid) bucket[1] += 1
        if (isCurrentlyTrial) bucket[2] += 1
      }

      if (isCurrentlyPaid || isCurrentlyTrial || isExpiredPaid || isExpiredTrial) {
        val profile = userByUid[uid]
        val resolvedEmail = profile?.email
          ?: primaryDev?.linkedEmail
          ?: approvedSubmissionsByUid[uid]?.firstOrNull()?.userEmail
        val resolvedName = profile?.displayName?.takeIf { it.isNotBlank() }
          ?: resolvedEmail?.substringBefore('@')
          ?: primaryDev?.deviceName?.takeIf { it.isNotBlank() }
          ?: uid.take(10)

        roster.add(
          SubscriberAnalyticsRow(
            userId = uid,
            label = resolvedName,
            email = resolvedEmail,
            tier = if (snap.isPro) snap.tier else rawTier,
            planName = snap.planName,
            source = entDoc?.source.orEmpty().ifBlank { if (isCurrentlyTrial) "trial" else "manual" },
            isActive = snap.isPro,
            isPaid = isCurrentlyPaid,
            isTrial = isCurrentlyTrial,
            isExpired = snap.isExpired,
            convertedFromTrial = startedTrial && hasEverConvertedToPaid,
            expiresAtMs = snap.expiresAtMs,
            daysRemaining = snap.daysRemaining(nowMs),
            countryName = devCountry,
          ),
        )
      }
    }

    // Account for any orphan device-level trials with no linked user doc
    val unmatchedDeviceTrials = effectiveDevices.count { dev ->
      dev.planTier.equals("trial", ignoreCase = true) && dev.linkedUserId.isNullOrBlank()
    }
    val totalTrialsStarted = trialClaimUserIds.size + claimedInstallIdsWithoutUid.size + unmatchedDeviceTrials
    val expiredUnconvertedTrials = (totalTrialsStarted - activeTrials - convertedTrials).coerceAtLeast(0)
    val trialConversionRate =
      if (totalTrialsStarted > 0) (convertedTrials.toDouble() * 100.0) / totalTrialsStarted.toDouble() else 0.0

    val totalSignedInAccounts = allKnownUids.size.coerceAtLeast(effectiveDevices.count { it.signedIn })
    val overallPaidConversion =
      if (totalSignedInAccounts > 0) (activePaid.toDouble() * 100.0) / totalSignedInAccounts.toDouble() else 0.0

    val totalDevices = effectiveDevices.size
    val signedInDevices = effectiveDevices.count { it.signedIn }
    val guestDevices = (totalDevices - signedInDevices).coerceAtLeast(0)
    val active7dDevices = effectiveDevices.count { it.opensLast7Days > 0L || it.activeDaysLast7Days > 0L }
    val signInRate =
      if (totalDevices > 0) (signedInDevices.toDouble() * 100.0) / totalDevices.toDouble() else 0.0

    // Payment submissions analytics
    val approvedSubs = submissions.filter { it.status == "auto_approved" || it.status == "approved" }
    val totalRevenueUgx = approvedSubs.sumOf { sub ->
      if (sub.amountUgx > 0L) sub.amountUgx else sub.expectedAmountUgx
    }
    val monthlySubs = approvedSubs.filter { it.selectedPlan.equals("monthly", ignoreCase = true) }
    val quarterlySubs = approvedSubs.filter { it.selectedPlan.equals("quarterly", ignoreCase = true) }
    val lifetimeSubs = approvedSubs.filter { it.selectedPlan.equals("lifetime", ignoreCase = true) }

    val aiAutoCount = submissions.count { it.status == "auto_approved" }
    val adminAppCount = submissions.count { it.status == "approved" }
    val pendingCount = submissions.count { it.status == "pending_review" }
    val rejectedCount = submissions.count { it.status == "rejected" }
    val aiAutoRate =
      if (submissions.isNotEmpty()) (aiAutoCount.toDouble() * 100.0) / submissions.size.toDouble() else 0.0
    val avgConfidence =
      if (submissions.isNotEmpty()) submissions.map { it.confidenceScore * 100.0 }.average() else 0.0

    val estMrrUgx =
      (activeMonthly.toLong() * billingConfig.monthlyPriceUgx) +
        (activeQuarterly.toLong() * (billingConfig.quarterlyPriceUgx / 3L))

    val tierBreakdown = listOf(
      PlanTierSummary(
        tier = "monthly",
        label = "Monthly Pro",
        activeCount = activeMonthly,
        approvedSubmissions = monthlySubs.size,
        revenueUgx = monthlySubs.sumOf { if (it.amountUgx > 0L) it.amountUgx else it.expectedAmountUgx },
      ),
      PlanTierSummary(
        tier = "quarterly",
        label = "3 Months Pro",
        activeCount = activeQuarterly,
        approvedSubmissions = quarterlySubs.size,
        revenueUgx = quarterlySubs.sumOf { if (it.amountUgx > 0L) it.amountUgx else it.expectedAmountUgx },
      ),
      PlanTierSummary(
        tier = "lifetime",
        label = "Lifetime Pro",
        activeCount = activeLifetime + activeLegacyPro,
        approvedSubmissions = lifetimeSubs.size,
        revenueUgx = lifetimeSubs.sumOf { if (it.amountUgx > 0L) it.amountUgx else it.expectedAmountUgx },
      ),
      PlanTierSummary(
        tier = "trial",
        label = "7-Day Free Trial",
        activeCount = activeTrials,
        approvedSubmissions = 0,
        revenueUgx = 0L,
      ),
    )

    val topCountries = countryStats.entries
      .map { (name, counts) ->
        CountryAnalyticsRow(
          countryName = name,
          deviceCount = counts[0],
          activeProCount = counts[1],
          activeTrialCount = counts[2],
        )
      }
      .sortedWith(
        compareByDescending<CountryAnalyticsRow> { it.activeProCount }
          .thenByDescending { it.deviceCount },
      )
      .take(6)

    val sortedRoster = roster.sortedWith(
      compareByDescending<SubscriberAnalyticsRow> { it.isPaid }
        .thenByDescending { it.isTrial }
        .thenByDescending { it.isActive }
        .thenByDescending { it.convertedFromTrial }
        .thenBy { it.label.lowercase(Locale.US) },
    )

    val totalUnlocked = activePaid + activeTrials
    val freeUsers = (totalSignedInAccounts - totalUnlocked - expiredPaid - expiredTrials).coerceAtLeast(0)

    return AdminAnalyticsSummary(
      totalDevices = totalDevices,
      filteredEmulatorDevicesCount = filteredEmulatorCount,
      signedInDevices = signedInDevices,
      guestDevices = guestDevices,
      active7dDevices = active7dDevices,
      totalSignedInUsers = totalSignedInAccounts,
      totalOpens = effectiveDevices.sumOf { it.totalOpens },
      totalServerStarts = effectiveDevices.sumOf { it.serverStarts },
      activePaidSubscribers = activePaid,
      activeTrialSubscribers = activeTrials,
      totalActiveUnlocked = totalUnlocked,
      freeUsersCount = freeUsers,
      expiredPaidCount = expiredPaid,
      expiredTrialCount = expiredTrials,
      expiringSoonCount = expiringSoon,
      activeMonthlyCount = activeMonthly,
      activeQuarterlyCount = activeQuarterly,
      activeLifetimeCount = activeLifetime,
      activeLegacyProCount = activeLegacyPro,
      totalTrialsStarted = totalTrialsStarted,
      convertedFromTrialCount = convertedTrials,
      expiredUnconvertedTrialsCount = expiredUnconvertedTrials,
      directPaidCount = directPaid,
      trialConversionRatePercent = trialConversionRate,
      overallPaidConversionPercent = overallPaidConversion,
      signInRatePercent = signInRate,
      sourceAiVerifiedCount = sourceAiVerified,
      sourceAdminApprovedCount = sourceAdminApproved,
      sourceAdminManualCount = sourceAdminManual,
      sourceTrialCount = sourceTrial,
      totalApprovedRevenueUgx = totalRevenueUgx,
      estimatedMrrUgx = estMrrUgx,
      totalSubmissions = submissions.size,
      aiAutoApprovedCount = aiAutoCount,
      adminApprovedSubmissionsCount = adminAppCount,
      pendingReviewCount = pendingCount,
      rejectedCount = rejectedCount,
      aiAutoApprovalRatePercent = aiAutoRate,
      averageAiConfidencePercent = avgConfidence,
      tierBreakdown = tierBreakdown,
      topCountries = topCountries,
      subscriberRoster = sortedRoster,
    )
  }
}
