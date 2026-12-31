package com.example.lanfilebox.cloud

import android.content.Context
import com.example.lanfilebox.TelemetryAndReportManager
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

/**
 * Handles 7-day trial claims, Uganda Mobile Money payment submissions,
 * atomic replay-protection locks, and verified Admin console operations.
 */
class SubscriptionRepository(
  private val db: FirebaseFirestore,
  private val auth: FirebaseAuth = Firebase.auth,
) {
  constructor(context: Context) : this(CloudRepository.resolveNamedFirestore(context.applicationContext))

  private fun requireUser(): FirebaseUser =
    auth.currentUser
      ?: throw IllegalStateException("Please sign in with Google first.")

  private fun requireAdmin(): FirebaseUser {
    val user = requireUser()
    if (!AdminConfig.isAdminUser(user)) {
      throw SecurityException("Admin access is restricted to ${AdminConfig.ADMIN_DISPLAY_EMAIL}.")
    }
    return user
  }

  private fun sanitizeDocId(raw: String, fallback: String): String {
    val clean = raw.trim().replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(120)
    return if (clean.isNotEmpty()) clean else fallback
  }

  suspend fun checkTrialClaimed(context: Context, uid: String): Boolean {
    val installId = PublicMetricPayloadBuilder.sanitizeId(
      TelemetryAndReportManager.getSnapshot(context).installId,
      "install-unknown",
    )
    return try {
      val deviceClaim = db.collection("trial_claims").document(installId).get().await()
      if (deviceClaim.exists()) return true
      val entDoc = db.collection("users").document(uid)
        .collection("entitlements").document(CloudLimits.ENTITLEMENT_DOC_CURRENT)
        .get().await()
      entDoc.exists() && (entDoc.getString("source") == "trial" || entDoc.getString("tier") != "free")
    } catch (e: CancellationException) {
      throw e
    } catch (_: Exception) {
      false
    }
  }

  suspend fun claimFreeTrial(context: Context, user: FirebaseUser): Result<Long> {
    if (DeviceBanManager.isCurrentDeviceBanned(context)) {
      return Result.failure(IllegalStateException("This device is currently suspended by an administrator."))
    }
    val uid = user.uid
    val installId = PublicMetricPayloadBuilder.sanitizeId(
      TelemetryAndReportManager.getSnapshot(context).installId,
      "install-unknown",
    )
    val nowMs = System.currentTimeMillis()
    val expiresAtMs = SubscriptionPlan.TRIAL.computeExpiresAtMs(nowMs)
    val claimRef = db.collection("trial_claims").document(installId)
    val entRef = db.collection("users").document(uid)
      .collection("entitlements").document(CloudLimits.ENTITLEMENT_DOC_CURRENT)
    return try {
      val existingClaim = claimRef.get().await()
      if (existingClaim.exists()) {
        return Result.failure(IllegalStateException("This device has already used its 7-day free trial."))
      }
      val existingEnt = entRef.get().await()
      if (existingEnt.exists()) {
        val currentTier = existingEnt.getString("tier").orEmpty().lowercase(Locale.US)
        if (existingEnt.getBoolean("active") == true && existingEnt.getBoolean("proFeaturesUnlocked") == true) {
          return Result.failure(IllegalStateException("Your account already has an active plan ($currentTier)."))
        }
        if (existingEnt.getString("source") == "trial") {
          return Result.failure(IllegalStateException("Your Google account has already used its 7-day free trial."))
        }
      }

      val claimPayload = linkedMapOf<String, Any>(
        "installId" to installId,
        "userId" to uid,
        "createdAt" to FieldValue.serverTimestamp(),
      )
      val entPayload = linkedMapOf<String, Any>(
        "tier" to SubscriptionPlan.TRIAL.tier,
        "planName" to SubscriptionPlan.TRIAL.displayName,
        "active" to true,
        "proFeaturesUnlocked" to true,
        "expiresAtMs" to expiresAtMs,
        "source" to "trial",
        "trialInstallId" to installId,
        "updatedAt" to FieldValue.serverTimestamp(),
      )

      val batch = db.batch()
      batch.set(claimRef, claimPayload)
      batch.set(entRef, entPayload)
      batch.commit().await()
      Result.success(expiresAtMs)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, "users/$uid/entitlements/current")
      Result.failure(IllegalStateException(e.localizedMessage ?: "Could not start free trial.", e))
    }
  }

  suspend fun isTransactionUsed(normalizedTxId: String): Boolean {
    if (normalizedTxId.length < 5) return false
    val key = sanitizeDocId(normalizedTxId.uppercase(Locale.US), "")
    if (key.isEmpty()) return false
    return try {
      db.collection("used_transactions").document(key).get().await().exists()
    } catch (e: CancellationException) {
      throw e
    } catch (_: Exception) {
      false
    }
  }

  suspend fun submitPaymentAndApply(
    context: Context,
    user: FirebaseUser,
    plan: SubscriptionPlan,
    extracted: ExtractedReceipt,
    decision: ReceiptDecision,
    thumbnailBase64: String?,
    billingConfig: BillingConfig = BillingConfigManager.config.value,
    country: SupportedBillingCountry = SupportedBillingCountry.UG,
  ): Result<String> {
    if (DeviceBanManager.isCurrentDeviceBanned(context)) {
      return Result.failure(IllegalStateException("This device is currently suspended by an administrator."))
    }
    val expectedAmountUgx = billingConfig.amountFor(plan).coerceAtLeast(1_000L)
    val expectedLocal = billingConfig.localAmountFor(plan, country).coerceAtLeast(1L)
    val paidLocal = extracted.amountUgx.coerceAtLeast(0L)
    val paidUgxEq = billingConfig.toUgxEquivalent(paidLocal, country).coerceIn(0L, 10_000_000L)
    val uid = user.uid
    val installId = PublicMetricPayloadBuilder.sanitizeId(
      TelemetryAndReportManager.getSnapshot(context).installId,
      "install-unknown",
    )
    val subId = "pay_${UUID.randomUUID().toString().replace("-", "").take(20)}"
    val subRef = db.collection("payment_submissions").document(subId)
    val statusString = when (decision.status) {
      ReceiptDecisionStatus.AUTO_APPROVE -> "auto_approved"
      ReceiptDecisionStatus.PENDING_ADMIN_REVIEW -> "pending_review"
      ReceiptDecisionStatus.REJECT, ReceiptDecisionStatus.DUPLICATE -> "rejected"
    }
    val safeThumb = thumbnailBase64?.takeIf { it.length <= CloudLimits.MAX_RECEIPT_THUMB_BASE64_CHARS }
    val subPayload = linkedMapOf<String, Any?>(
      "userId" to uid,
      "userEmail" to (user.email?.trim().orEmpty().take(200)),
      "userDisplayName" to (user.displayName?.trim().orEmpty().ifBlank { "LAN FileBox User" }.take(120)),
      "installId" to installId,
      "selectedPlan" to plan.tier,
      "expectedAmountUgx" to expectedAmountUgx,
      "status" to statusString,
      "network" to extracted.network.take(48),
      "recipientName" to extracted.recipientName.take(120),
      "recipientPhone" to decision.normalizedPhone.ifBlank { extracted.recipientPhone }.take(32),
      "amountUgx" to paidUgxEq,
      "currency" to extracted.currency.ifBlank { country.currency }.take(12),
      "countryCode" to country.code.take(16),
      "amountLocal" to paidLocal.coerceIn(0L, 10_000_000L),
      "expectedAmountLocal" to expectedLocal.coerceIn(0L, 10_000_000L),
      "transactionId" to decision.normalizedTxId.take(64),
      "receiptDate" to extracted.receiptDate.take(64),
      "confidenceScore" to extracted.confidenceScore.coerceIn(0.0, 1.0),
      "aiSummary" to extracted.aiSummary.take(400),
      "receiptThumbBase64" to safeThumb,
      "createdAt" to FieldValue.serverTimestamp(),
      "updatedAt" to FieldValue.serverTimestamp(),
    ).filterValues { it != null }

    return try {
      if (decision.status == ReceiptDecisionStatus.AUTO_APPROVE && decision.normalizedTxId.length >= 5) {
        val txKey = sanitizeDocId(decision.normalizedTxId, subId)
        val txRef = db.collection("used_transactions").document(txKey)
        val entRef = db.collection("users").document(uid)
          .collection("entitlements").document(CloudLimits.ENTITLEMENT_DOC_CURRENT)
        val nowMs = System.currentTimeMillis()
        val expMs = plan.computeExpiresAtMs(nowMs)

        val txPayload = linkedMapOf<String, Any>(
          "txId" to txKey,
          "userId" to uid,
          "submissionId" to subId,
          "planTier" to plan.tier,
          "amountUgx" to paidUgxEq.coerceAtLeast(expectedAmountUgx),
          "createdAt" to FieldValue.serverTimestamp(),
        )
        val entPayload = linkedMapOf<String, Any>(
          "tier" to plan.tier,
          "planName" to plan.displayName,
          "active" to true,
          "proFeaturesUnlocked" to true,
          "expiresAtMs" to expMs,
          "source" to "ai_verified",
          "lastTransactionId" to txKey,
          "submissionId" to subId,
          "updatedAt" to FieldValue.serverTimestamp(),
        )

        val batch = db.batch()
        batch.set(txRef, txPayload)
        batch.set(subRef, subPayload)
        batch.set(entRef, entPayload)
        batch.commit().await()
      } else {
        subRef.set(subPayload).await()
      }
      Result.success(subId)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, "payment_submissions/$subId")
      Result.failure(IllegalStateException(e.localizedMessage ?: "Failed to record payment proof.", e))
    }
  }

  suspend fun redeemPromoCode(
    context: Context,
    user: FirebaseUser,
    rawCode: String,
  ): Result<PromoCodeDoc> {
    if (DeviceBanManager.isCurrentDeviceBanned(context)) {
      return Result.failure(IllegalStateException("This device is currently suspended by an administrator."))
    }
    val code = rawCode.trim().uppercase(Locale.US)
    if (!Regex("^[A-Z0-9_\\-]{4,24}$").matches(code)) {
      return Result.failure(IllegalArgumentException("Promo codes must be 4–24 letters, digits, '-' or '_'."))
    }
    val uid = user.uid
    val installId = PublicMetricPayloadBuilder.sanitizeId(
      TelemetryAndReportManager.getSnapshot(context).installId,
      "install-unknown",
    )
    val promoRef = db.collection("promo_codes").document(code)
    val redemptionRef = db.collection("promo_redemptions").document("${code}_${uid}")
    val entRef = db.collection("users").document(uid)
      .collection("entitlements").document(CloudLimits.ENTITLEMENT_DOC_CURRENT)
    return try {
      val existingRedemption = redemptionRef.get().await()
      if (existingRedemption.exists()) {
        return Result.failure(IllegalStateException("You have already redeemed promo code $code."))
      }
      val promoSnap = promoRef.get().await()
      if (!promoSnap.exists()) {
        return Result.failure(IllegalStateException("Promo code '$code' was not found."))
      }
      val promo = promoSnap.toObject(PromoCodeDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        ?: return Result.failure(IllegalStateException("Invalid promo code record."))
      val nowMs = System.currentTimeMillis()
      if (!promo.active) {
        return Result.failure(IllegalStateException("Promo code $code is currently paused."))
      }
      if (promo.usesCount >= promo.maxUses) {
        return Result.failure(IllegalStateException("Promo code $code has reached its redemption limit."))
      }
      if (promo.expiresAtMs in 1L..nowMs) {
        return Result.failure(IllegalStateException("Promo code $code has expired."))
      }
      val plan = SubscriptionPlan.fromTier(promo.tier) ?: SubscriptionPlan.MONTHLY
      val expMs = plan.computeExpiresAtMs(nowMs)
      val nextUses = promo.usesCount + 1L

      val redemptionPayload = linkedMapOf<String, Any?>(
        "code" to code,
        "userId" to uid,
        "userEmail" to (user.email?.trim()?.takeIf { it.isNotEmpty() }?.take(200)),
        "installId" to installId,
        "tier" to plan.tier,
        "createdAt" to FieldValue.serverTimestamp(),
      ).filterValues { it != null }

      val entPayload = linkedMapOf<String, Any>(
        "tier" to plan.tier,
        "planName" to promo.planName.ifBlank { "${plan.displayName} (Promo)" }.take(80),
        "active" to true,
        "proFeaturesUnlocked" to true,
        "expiresAtMs" to expMs,
        "source" to "promo_code",
        "lastTransactionId" to code,
        "updatedAt" to FieldValue.serverTimestamp(),
      )

      val batch = db.batch()
      batch.set(redemptionRef, redemptionPayload)
      batch.update(
        promoRef,
        mapOf(
          "usesCount" to nextUses,
          "updatedAt" to FieldValue.serverTimestamp(),
        ),
      )
      batch.set(entRef, entPayload)
      batch.commit().await()
      Result.success(promo.copy(usesCount = nextUses))
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, "promo_codes/$code")
      Result.failure(IllegalStateException(e.localizedMessage ?: "Could not redeem promo code.", e))
    }
  }

  fun observeUserPaymentSubmissions(uid: String): Flow<List<PaymentSubmissionDoc>> = flow {
    val activeUid = requireUser().uid
    require(activeUid == uid) { "Authenticated user mismatch for payment history." }
    emitAll(
      db.collection("payment_submissions")
        .whereEqualTo("userId", uid)
        .snapshots()
        .map { snap ->
          snap.toObjects(
            PaymentSubmissionDoc::class.java,
            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
          ).sortedByDescending { it.createdAt?.seconds ?: 0L }
        }
        .catch { error ->
          val fe = unwrapFirestoreError(error)
          if (fe == null && error is CancellationException) throw error
          throw error
        },
    )
  }

  // -------------------------------------------------------------------------
  // Admin-Only Queries & Manual Plan Controls (Kakumba19@gmail.com)
  // -------------------------------------------------------------------------

  fun observeAllDeviceMetrics(): Flow<List<AdminDeviceMetricDoc>> = flow {
    requireAdmin()
    emitAll(
      db.collection("public_device_metrics")
        .snapshots()
        .map { snap ->
          snap.toObjects(
            AdminDeviceMetricDoc::class.java,
            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
          ).sortedByDescending { it.updatedAt?.seconds ?: 0L }
        }
        .catch { error ->
          val fe = unwrapFirestoreError(error)
          if (fe == null && error is CancellationException) throw error
          val ex = fe ?: (error as? Exception)
          if (ex != null) handleFirestoreError(ex, OperationType.LIST, "public_device_metrics")
          throw error
        },
    )
  }

  fun observeAllUsers(): Flow<List<UserProfileDoc>> = flow {
    requireAdmin()
    emitAll(
      db.collection("users")
        .snapshots()
        .map { snap ->
          snap.toObjects(
            UserProfileDoc::class.java,
            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
          ).sortedByDescending { it.updatedAt?.seconds ?: 0L }
        }
        .catch { error ->
          val fe = unwrapFirestoreError(error)
          if (fe == null && error is CancellationException) throw error
          val ex = fe ?: (error as? Exception)
          if (ex != null) handleFirestoreError(ex, OperationType.LIST, "users")
          throw error
        },
    )
  }

  fun observeAllPaymentSubmissions(): Flow<List<PaymentSubmissionDoc>> = flow {
    requireAdmin()
    emitAll(
      db.collection("payment_submissions")
        .orderBy("createdAt", Query.Direction.DESCENDING)
        .snapshots()
        .map { snap ->
          snap.toObjects(
            PaymentSubmissionDoc::class.java,
            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
          )
        }
        .catch { error ->
          val fe = unwrapFirestoreError(error)
          if (fe == null && error is CancellationException) throw error
          val ex = fe ?: (error as? Exception)
          if (ex != null) handleFirestoreError(ex, OperationType.LIST, "payment_submissions")
          throw error
        },
    )
  }

  fun observeAllEntitlements(): Flow<List<AdminAccountEntitlement>> = flow {
    requireAdmin()
    emitAll(
      db.collectionGroup("entitlements")
        .snapshots()
        .map { snap ->
          snap.documents.mapNotNull { docSnap ->
            val userId = docSnap.reference.parent.parent?.id.orEmpty()
            if (userId.isBlank()) return@mapNotNull null
            val ent = docSnap.toObject(
              UserEntitlementDoc::class.java,
              DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
            ) ?: UserEntitlementDoc(id = docSnap.id)
            AdminAccountEntitlement(userId = userId, doc = ent)
          }
        }
        .catch { error ->
          val fe = unwrapFirestoreError(error)
          if (fe == null && error is CancellationException) throw error
          val ex = fe ?: (error as? Exception)
          if (ex != null) handleFirestoreError(ex, OperationType.LIST, "entitlements")
          throw error
        },
    )
  }

  fun observeAllTrialClaims(): Flow<List<TrialClaimDoc>> = flow {
    requireAdmin()
    emitAll(
      db.collection("trial_claims")
        .snapshots()
        .map { snap ->
          snap.toObjects(
            TrialClaimDoc::class.java,
            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
          )
        }
        .catch { error ->
          val fe = unwrapFirestoreError(error)
          if (fe == null && error is CancellationException) throw error
          val ex = fe ?: (error as? Exception)
          if (ex != null) handleFirestoreError(ex, OperationType.LIST, "trial_claims")
          throw error
        },
    )
  }

  fun observeAllBugReports(): Flow<List<PublicBugReportDoc>> = flow {
    requireAdmin()
    emitAll(
      db.collection("public_bug_reports")
        .orderBy("createdAt", Query.Direction.DESCENDING)
        .snapshots()
        .map { snap ->
          snap.toObjects(
            PublicBugReportDoc::class.java,
            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
          )
        }
        .catch { error ->
          val fe = unwrapFirestoreError(error)
          if (fe == null && error is CancellationException) throw error
          val ex = fe ?: (error as? Exception)
          if (ex != null) handleFirestoreError(ex, OperationType.LIST, "public_bug_reports")
          throw error
        },
    )
  }

  suspend fun adminSetBugReportStatus(reportId: String, resolved: Boolean): Result<Unit> {
    return try {
      val admin = requireAdmin()
      require(reportId.isNotBlank()) { "Missing report ID." }
      val nextStatus = if (resolved) "resolved" else "open"
      val payload = linkedMapOf<String, Any>(
        "status" to nextStatus,
        "resolvedBy" to (admin.email ?: AdminConfig.ADMIN_EMAIL).take(200),
        "updatedAt" to FieldValue.serverTimestamp(),
      )
      db.collection("public_bug_reports")
        .document(reportId)
        .update(payload)
        .await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, "public_bug_reports/$reportId")
      Result.failure(e)
    }
  }

  suspend fun adminFetchEntitlement(targetUid: String): Result<UserEntitlementDoc> {
    return try {
      requireAdmin()
      val snap = db.collection("users").document(targetUid)
        .collection("entitlements").document(CloudLimits.ENTITLEMENT_DOC_CURRENT)
        .get().await()
      val doc = if (snap.exists()) {
        snap.toObject(UserEntitlementDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
          ?: UserEntitlementDoc(id = snap.id)
      } else {
        UserEntitlementDoc(id = CloudLimits.ENTITLEMENT_DOC_CURRENT)
      }
      Result.success(doc)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Result.failure(e)
    }
  }

  suspend fun adminGrantPlan(
    targetUid: String,
    plan: SubscriptionPlan,
    txId: String? = null,
    submissionId: String? = null,
    installIdToSync: String? = null,
  ): Result<Unit> {
    return try {
      val admin = requireAdmin()
      val nowMs = System.currentTimeMillis()
      val expMs = plan.computeExpiresAtMs(nowMs)
      val entRef = db.collection("users").document(targetUid)
        .collection("entitlements").document(CloudLimits.ENTITLEMENT_DOC_CURRENT)
      val payload = linkedMapOf<String, Any?>(
        "tier" to plan.tier,
        "planName" to plan.displayName,
        "active" to true,
        "proFeaturesUnlocked" to true,
        "expiresAtMs" to expMs,
        "source" to if (submissionId != null) "admin_approved" else "admin_manual",
        "lastTransactionId" to txId?.takeIf { it.isNotBlank() }?.take(64),
        "submissionId" to submissionId?.takeIf { it.isNotBlank() }?.take(64),
        "grantedBy" to (admin.email ?: AdminConfig.ADMIN_EMAIL),
        "updatedAt" to FieldValue.serverTimestamp(),
      ).filterValues { it != null }

      val batch = db.batch()
      batch.set(entRef, payload)
      if (!installIdToSync.isNullOrBlank()) {
        val devRef = db.collection("public_device_metrics").document(installIdToSync)
        batch.update(devRef, mapOf("planTier" to plan.tier, "updatedAt" to FieldValue.serverTimestamp()))
      }
      batch.commit().await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, "users/$targetUid/entitlements/current")
      Result.failure(e)
    }
  }

  suspend fun adminRevokePlan(
    targetUid: String,
    installIdToSync: String? = null,
  ): Result<Unit> {
    return try {
      val admin = requireAdmin()
      val entRef = db.collection("users").document(targetUid)
        .collection("entitlements").document(CloudLimits.ENTITLEMENT_DOC_CURRENT)
      val payload = linkedMapOf<String, Any>(
        "tier" to "free",
        "planName" to "Free Tier",
        "active" to false,
        "proFeaturesUnlocked" to false,
        "expiresAtMs" to 0L,
        "source" to "admin_revoked",
        "grantedBy" to (admin.email ?: AdminConfig.ADMIN_EMAIL),
        "updatedAt" to FieldValue.serverTimestamp(),
      )
      val batch = db.batch()
      batch.set(entRef, payload)
      if (!installIdToSync.isNullOrBlank()) {
        val devRef = db.collection("public_device_metrics").document(installIdToSync)
        batch.update(devRef, mapOf("planTier" to "free", "updatedAt" to FieldValue.serverTimestamp()))
      }
      batch.commit().await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, "users/$targetUid/entitlements/current")
      Result.failure(e)
    }
  }

  suspend fun adminReviewSubmission(
    submission: PaymentSubmissionDoc,
    approve: Boolean,
    note: String,
  ): Result<Unit> {
    return try {
      val admin = requireAdmin()
      val subId = submission.id
      require(subId.isNotBlank()) { "Missing submission ID." }
      val subRef = db.collection("payment_submissions").document(subId)
      val batch = db.batch()

      val newStatus = if (approve) "approved" else "rejected"
      batch.update(
        subRef,
        linkedMapOf<String, Any>(
          "status" to newStatus,
          "reviewNote" to note.trim().take(240),
          "reviewedBy" to (admin.email ?: AdminConfig.ADMIN_EMAIL),
          "updatedAt" to FieldValue.serverTimestamp(),
        ),
      )

      if (approve && submission.userId.isNotBlank()) {
        val plan = SubscriptionPlan.fromTier(submission.selectedPlan) ?: SubscriptionPlan.MONTHLY
        val nowMs = System.currentTimeMillis()
        val expMs = plan.computeExpiresAtMs(nowMs)
        val entRef = db.collection("users").document(submission.userId)
          .collection("entitlements").document(CloudLimits.ENTITLEMENT_DOC_CURRENT)
        val entPayload = linkedMapOf<String, Any?>(
          "tier" to plan.tier,
          "planName" to plan.displayName,
          "active" to true,
          "proFeaturesUnlocked" to true,
          "expiresAtMs" to expMs,
          "source" to "admin_approved",
          "lastTransactionId" to submission.transactionId.takeIf { it.isNotBlank() }?.take(64),
          "submissionId" to subId,
          "grantedBy" to (admin.email ?: AdminConfig.ADMIN_EMAIL),
          "updatedAt" to FieldValue.serverTimestamp(),
        ).filterValues { it != null }
        batch.set(entRef, entPayload)

        val txClean = MobileMoneyReceiptRules.normalizeTransactionId(submission.transactionId)
        if (txClean.length >= 5) {
          val txKey = sanitizeDocId(txClean, subId)
          val txRef = db.collection("used_transactions").document(txKey)
          batch.set(
            txRef,
            linkedMapOf<String, Any>(
              "txId" to txKey,
              "userId" to submission.userId,
              "submissionId" to subId,
              "planTier" to plan.tier,
              "amountUgx" to submission.amountUgx.coerceAtLeast(plan.amountUgx),
              "createdAt" to FieldValue.serverTimestamp(),
            ),
          )
        }
      } else if (!approve && submission.status == "auto_approved" && submission.userId.isNotBlank()) {
        val entRef = db.collection("users").document(submission.userId)
          .collection("entitlements").document(CloudLimits.ENTITLEMENT_DOC_CURRENT)
        batch.set(
          entRef,
          linkedMapOf<String, Any>(
            "tier" to "free",
            "planName" to "Free Tier",
            "active" to false,
            "proFeaturesUnlocked" to false,
            "expiresAtMs" to 0L,
            "source" to "admin_revoked",
            "submissionId" to subId,
            "grantedBy" to (admin.email ?: AdminConfig.ADMIN_EMAIL),
            "updatedAt" to FieldValue.serverTimestamp(),
          ),
        )
        if (submission.installId.isNotBlank()) {
          val devRef = db.collection("public_device_metrics").document(submission.installId)
          batch.update(devRef, mapOf("planTier" to "free", "updatedAt" to FieldValue.serverTimestamp()))
        }
      }

      batch.commit().await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, "payment_submissions/${submission.id}")
      Result.failure(e)
    }
  }

  suspend fun adminSaveBillingConfig(
    context: Context,
    config: BillingConfig,
  ): Result<Unit> {
    return try {
      val admin = requireAdmin()
      val validationError = config.validate()
      if (validationError != null) {
        return Result.failure(IllegalArgumentException(validationError))
      }
      val serializedCountries = config.countryConfigs.entries.take(12).associate { (code, ov) ->
        code to mapOf(
          "phone" to ov.phone.trim().take(24),
          "name" to ov.name.trim().take(120),
          "notice" to ov.notice.trim().take(160),
          "monthlyPrice" to ov.monthlyPrice.coerceAtLeast(0L),
          "quarterlyPrice" to ov.quarterlyPrice.coerceAtLeast(0L),
          "lifetimePrice" to ov.lifetimePrice.coerceAtLeast(0L),
        )
      }
      val payload = linkedMapOf<String, Any>(
        "recipientPhone" to config.recipientPhone.trim().take(24),
        "recipientName" to config.recipientName.trim().take(120),
        "countryNotice" to config.countryNotice.trim().take(160),
        "monthlyPriceUgx" to config.monthlyPriceUgx,
        "quarterlyPriceUgx" to config.quarterlyPriceUgx,
        "lifetimePriceUgx" to config.lifetimePriceUgx,
        "currency" to config.currency.trim().ifBlank { "UGX" }.take(12),
        "multiCountryEnabled" to config.multiCountryEnabled,
        "enabledCountries" to config.enabledCountries.take(12),
        "countryConfigs" to serializedCountries,
        "updatedBy" to (admin.email ?: AdminConfig.ADMIN_EMAIL).take(200),
        "updatedAt" to FieldValue.serverTimestamp(),
      )
      db.collection(BillingConfig.COLLECTION)
        .document(BillingConfig.DOC_ID)
        .set(payload)
        .await()
      BillingConfigManager.updateImmediate(context, config)
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, "${BillingConfig.COLLECTION}/${BillingConfig.DOC_ID}")
      Result.failure(e)
    }
  }

  // -------------------------------------------------------------------------
  // Admin Promo Codes, Broadcast Notice & Device Abuse Controls
  // -------------------------------------------------------------------------

  fun observePromoCodes(): Flow<List<PromoCodeDoc>> = flow {
    requireAdmin()
    emitAll(
      db.collection("promo_codes")
        .snapshots()
        .map { snap ->
          snap.toObjects(
            PromoCodeDoc::class.java,
            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
          ).sortedByDescending { it.createdAt?.seconds ?: 0L }
        }
        .catch { error ->
          val fe = unwrapFirestoreError(error)
          if (fe == null && error is CancellationException) throw error
          val ex = fe ?: (error as? Exception)
          if (ex != null) handleFirestoreError(ex, OperationType.LIST, "promo_codes")
          throw error
        },
    )
  }

  suspend fun adminCreatePromoCode(
    rawCode: String,
    plan: SubscriptionPlan,
    maxUses: Long,
    validDays: Long?,
    note: String = "",
  ): Result<PromoCodeDoc> {
    return try {
      val admin = requireAdmin()
      val code = rawCode.trim().uppercase(Locale.US)
      require(Regex("^[A-Z0-9_\\-]{4,24}$").matches(code)) {
        "Promo code must be 4–24 uppercase letters, numbers, '-' or '_'."
      }
      require(maxUses in 1L..100_000L) { "Max uses must be between 1 and 100,000." }
      val expiresAtMs = if (validDays != null && validDays > 0L) {
        System.currentTimeMillis() + validDays * 24L * 60L * 60L * 1000L
      } else {
        0L
      }
      val planName = "${plan.displayName} (Promo)".take(80)
      val payload = linkedMapOf<String, Any?>(
        "code" to code,
        "tier" to plan.tier,
        "planName" to planName,
        "active" to true,
        "maxUses" to maxUses,
        "usesCount" to 0L,
        "expiresAtMs" to expiresAtMs,
        "note" to note.trim().take(160).ifBlank { null },
        "createdBy" to (admin.email ?: AdminConfig.ADMIN_EMAIL).take(200),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp(),
      ).filterValues { it != null }
      db.collection("promo_codes").document(code).set(payload).await()
      Result.success(
        PromoCodeDoc(
          id = code,
          code = code,
          tier = plan.tier,
          planName = planName,
          active = true,
          maxUses = maxUses,
          usesCount = 0L,
          expiresAtMs = expiresAtMs,
          note = note.trim().take(160).ifBlank { null },
          createdBy = admin.email ?: AdminConfig.ADMIN_EMAIL,
        ),
      )
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, "promo_codes/$rawCode")
      Result.failure(e)
    }
  }

  suspend fun adminSetPromoCodeActive(promo: PromoCodeDoc, active: Boolean): Result<Unit> {
    return try {
      requireAdmin()
      val code = promo.code.ifBlank { promo.id }
      require(code.isNotBlank()) { "Missing promo code ID." }
      val payload = linkedMapOf<String, Any?>(
        "code" to code,
        "tier" to promo.tier,
        "planName" to promo.planName.ifBlank { "Pro Promo" },
        "active" to active,
        "maxUses" to promo.maxUses.coerceIn(1L, 100_000L),
        "usesCount" to promo.usesCount.coerceIn(0L, promo.maxUses.coerceAtLeast(1L)),
        "expiresAtMs" to promo.expiresAtMs.coerceAtLeast(0L),
        "note" to promo.note?.take(160),
        "createdBy" to promo.createdBy?.take(200),
        "createdAt" to (promo.createdAt ?: FieldValue.serverTimestamp()),
        "updatedAt" to FieldValue.serverTimestamp(),
      ).filterValues { it != null }
      db.collection("promo_codes").document(code).set(payload).await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, "promo_codes/${promo.code}")
      Result.failure(e)
    }
  }

  suspend fun adminSaveBroadcastNotice(
    context: Context,
    title: String,
    message: String,
    severity: String,
    active: Boolean,
    actionLabel: String = "",
  ): Result<Unit> {
    return try {
      val admin = requireAdmin()
      val cleanTitle = title.trim().take(100)
      val cleanMessage = message.trim().take(400)
      require(cleanTitle.isNotEmpty()) { "Broadcast title cannot be empty." }
      require(cleanMessage.isNotEmpty()) { "Broadcast message cannot be empty." }
      val safeSeverity = if (severity in listOf("info", "warning", "critical")) severity else "info"
      val payload = linkedMapOf<String, Any?>(
        "title" to cleanTitle,
        "message" to cleanMessage,
        "severity" to safeSeverity,
        "active" to active,
        "actionLabel" to actionLabel.trim().take(40).ifBlank { null },
        "updatedBy" to (admin.email ?: AdminConfig.ADMIN_EMAIL).take(200),
        "updatedAt" to FieldValue.serverTimestamp(),
      ).filterValues { it != null }
      db.collection("app_config").document("broadcast").set(payload).await()
      BroadcastNoticeManager.updateImmediate(
        context,
        BroadcastNoticeDoc(
          id = "broadcast",
          title = cleanTitle,
          message = cleanMessage,
          severity = safeSeverity,
          active = active,
          actionLabel = actionLabel.trim().take(40).ifBlank { null },
          updatedBy = admin.email ?: AdminConfig.ADMIN_EMAIL,
        ),
      )
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, "app_config/broadcast")
      Result.failure(e)
    }
  }

  suspend fun adminClearBroadcastNotice(context: Context): Result<Unit> {
    return try {
      requireAdmin()
      db.collection("app_config").document("broadcast").delete().await()
      BroadcastNoticeManager.updateImmediate(context, null)
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.DELETE, "app_config/broadcast")
      Result.failure(e)
    }
  }

  fun observeDeviceBans(): Flow<List<DeviceBanDoc>> = flow {
    requireAdmin()
    emitAll(
      db.collection("device_bans")
        .snapshots()
        .map { snap ->
          snap.toObjects(
            DeviceBanDoc::class.java,
            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
          ).sortedByDescending { it.updatedAt?.seconds ?: 0L }
        }
        .catch { error ->
          val fe = unwrapFirestoreError(error)
          if (fe == null && error is CancellationException) throw error
          val ex = fe ?: (error as? Exception)
          if (ex != null) handleFirestoreError(ex, OperationType.LIST, "device_bans")
          throw error
        },
    )
  }

  suspend fun adminSetDeviceBanned(
    installId: String,
    banned: Boolean,
    reason: String,
    deviceName: String? = null,
    linkedEmail: String? = null,
  ): Result<Unit> {
    return try {
      val admin = requireAdmin()
      val cleanId = sanitizeDocId(installId, "")
      require(cleanId.isNotEmpty()) { "Invalid device install ID." }
      val banRef = db.collection("device_bans").document(cleanId)
      if (!banned) {
        banRef.delete().await()
      } else {
        val payload = linkedMapOf<String, Any?>(
          "installId" to cleanId,
          "banned" to true,
          "reason" to reason.trim().ifBlank { "Suspended by administrator" }.take(240),
          "deviceName" to deviceName?.trim()?.ifBlank { null }?.take(120),
          "linkedEmail" to linkedEmail?.trim()?.ifBlank { null }?.take(200),
          "bannedBy" to (admin.email ?: AdminConfig.ADMIN_EMAIL).take(200),
          "createdAt" to FieldValue.serverTimestamp(),
          "updatedAt" to FieldValue.serverTimestamp(),
        ).filterValues { it != null }
        banRef.set(payload).await()
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, "device_bans/$installId")
      Result.failure(e)
    }
  }
}
