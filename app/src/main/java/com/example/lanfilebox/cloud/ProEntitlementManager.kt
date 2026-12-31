package com.example.lanfilebox.cloud

import android.content.Context
import android.util.Base64
import androidx.annotation.VisibleForTesting
import com.example.lanfilebox.TelemetryAndReportManager
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.Locale
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import kotlin.math.ceil
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

object AdminConfig {
  const val ADMIN_EMAIL = "kakumba19@gmail.com"
  const val ADMIN_DISPLAY_EMAIL = "Kakumba19@gmail.com"

  fun isAdminUser(user: FirebaseUser?): Boolean {
    if (user == null) return false
    return isAdminEmail(user.email, user.isEmailVerified)
  }

  fun isAdminEmail(email: String?, emailVerified: Boolean): Boolean {
    if (!emailVerified) return false
    return email?.trim()?.lowercase(Locale.US) == ADMIN_EMAIL
  }
}

object MobileMoneyConfig {
  const val RECIPIENT_PHONE = "0754851585"
  const val RECIPIENT_NAME = "Teddy Kirabo"
  const val COUNTRY_NOTICE = "Uganda • MTN Mobile Money / Airtel Money (UGX)"
  const val CURRENCY = "UGX"
}

enum class SubscriptionPlan(
  val tier: String,
  val displayName: String,
  val priceLabel: String,
  val amountUgx: Long,
  val durationDays: Int?,
  val badge: String? = null,
) {
  TRIAL(
    tier = "trial",
    displayName = "7-Day Free Trial",
    priceLabel = "UGX 0",
    amountUgx = 0L,
    durationDays = 7,
    badge = "Try Free",
  ),
  MONTHLY(
    tier = "monthly",
    displayName = "Monthly Pro",
    priceLabel = "UGX 4,000",
    amountUgx = 4_000L,
    durationDays = 30,
  ),
  QUARTERLY(
    tier = "quarterly",
    displayName = "3 Months Pro",
    priceLabel = "UGX 10,000",
    amountUgx = 10_000L,
    durationDays = 90,
    badge = "Save UGX 2,000",
  ),
  LIFETIME(
    tier = "lifetime",
    displayName = "Lifetime Pro",
    priceLabel = "UGX 15,000",
    amountUgx = 15_000L,
    durationDays = null,
    badge = "Best Value",
  );

  fun computeExpiresAtMs(fromMs: Long): Long {
    val days = durationDays ?: return 0L // 0L = lifetime / never expires
    return fromMs + days.toLong() * 24L * 60L * 60L * 1000L
  }

  companion object {
    val PAID_PLANS: List<SubscriptionPlan> = listOf(MONTHLY, QUARTERLY, LIFETIME)

    fun fromTier(raw: String?): SubscriptionPlan? =
      entries.firstOrNull { it.tier.equals(raw?.trim(), ignoreCase = true) }
  }
}

enum class ProFeature(
  val title: String,
  val freeSummary: String,
  val proSummary: String,
) {
  UNLIMITED_SHARES(
    title = "Temporary LAN Share Links",
    freeSummary = "Up to 2 active links",
    proSummary = "Unlimited expiring share links",
  ),
  AUDIO_ENHANCEMENTS(
    title = "Audio Crossfade & Waveform Visualizer",
    freeSummary = "Standard playback & queue",
    proSummary = "Smooth crossfade transitions & live waveform",
  ),
  IN_APP_BROWSER(
    title = "In-App Full Browser",
    freeSummary = "Locked on Free",
    proSummary = "Ad-blocker, downloads & site shortcuts",
  ),
  WIFI_DIRECT(
    title = "Wi-Fi Direct P2P Sharing",
    freeSummary = "Standard LAN Wi-Fi only",
    proSummary = "High-speed router-free P2P transfers",
  ),
  DRIVE_TELEMETRY(
    title = "USB OTG / SD Health & Speed Tests",
    freeSummary = "Basic free % only",
    proSummary = "Full benchmarks, thermal alerts & history",
  ),
  CLEANUP_WIZARD(
    title = "Storage Cleanup & Duplicate Finder",
    freeSummary = "Manual file cleanup only",
    proSummary = "One-tap smart scan & duplicate removal",
  ),
  UNLIMITED_BACKUP_RULES(
    title = "Trusted Wi-Fi Auto-Backup Rules",
    freeSummary = "0 scheduled SSID rules",
    proSummary = "Unlimited automatic Wi-Fi sync rules",
  ),
  CUSTOM_TLS_CERT(
    title = "Custom X.509 / PEM TLS Certificates",
    freeSummary = "Auto self-signed HTTPS",
    proSummary = "Import custom PEM/PKCS12 certs",
  ),
  PRIORITY_QUEUE(
    title = "Priority Resumable Transfer Queue",
    freeSummary = "Standard transfer speed",
    proSummary = "Multi-channel coordinated queue",
  ),
  DIAGNOSTICS_EXPORT(
    title = "Full Diagnostics & Audit Export",
    freeSummary = "Basic on-device summary",
    proSummary = "Full JSON bundle & extended trace history",
  ),
  CLOUD_SYNC(
    title = "Cloud Settings & File Sync",
    freeSummary = "Local device only",
    proSummary = "Encrypted settings backups & small file sync",
  ),
  WHATSAPP_TOOLS(
    title = "WhatsApp Bridge Tools",
    freeSummary = "Locked on Free",
    proSummary = "LAN WhatsApp bridge & web module",
  ),
  PHONE_LAUNCHER(
    title = "Dialer Code & Call Hub Triggers",
    freeSummary = "Icon / floating bar launch",
    proSummary = "Secret dialer code & outgoing call launch",
  ),
  GEMINI_ASSISTANT(
    title = "Gemini AI Assistant",
    freeSummary = "Locked on Free",
    proSummary = "Device-aware AI actions & chat",
  ),
  MUSIC_PLAYER(
    title = "Music Player & Queue",
    freeSummary = "Locked on Free",
    proSummary = "Full playback, queue, crossfade & waveform",
  ),
  FILE_VIEWER(
    title = "File Viewer & Media Players",
    freeSummary = "Browse folders only",
    proSummary = "Open photos, videos, PDFs, ZIPs, code & docs",
  ),
  UNLIMITED_CALLS(
    title = "Unlimited Phone Calls",
    freeSummary = "Up to 3 calls per day",
    proSummary = "Unlimited Hub & dialer calling",
  ),
}

data class ProStatusSnapshot(
  val isSignedIn: Boolean = false,
  val isPro: Boolean = false,
  val isAdmin: Boolean = false,
  val isExpired: Boolean = false,
  val isOfflineCached: Boolean = false,
  val tier: String = "free",
  val planName: String = "Free Tier",
  val expiresAtMs: Long = 0L,
  val userEmail: String? = null,
  val userUid: String? = null,
  val entitlementDoc: UserEntitlementDoc = UserEntitlementDoc(),
) {
  fun hasFeature(feature: ProFeature): Boolean = isPro || isAdmin

  fun daysRemaining(nowMs: Long = System.currentTimeMillis()): Int? {
    if (!isPro) return null
    if (isAdmin || tier == "lifetime" || tier == "supporter" || expiresAtMs <= 0L) return null
    val remMs = (expiresAtMs - nowMs).coerceAtLeast(0L)
    return ceil(remMs / (24.0 * 60.0 * 60.0 * 1000.0)).toInt().coerceAtLeast(0)
  }
}

/**
 * Tamper-resistant HMAC-signed 7-day offline Pro status cache.
 * Cleared immediately on sign-out or confirmed server revocation/expiry.
 */
object ProOfflineCache {
  const val OFFLINE_GRACE_MS = 7L * 24L * 60L * 60L * 1000L
  private const val PREFS_NAME = "lan_filebox_pro_cache"
  private const val KEY_UID = "uid"
  private const val KEY_EMAIL = "email"
  private const val KEY_TIER = "tier"
  private const val KEY_PLAN_NAME = "plan_name"
  private const val KEY_EXPIRES_AT = "expires_at_ms"
  private const val KEY_CACHED_AT = "cached_at_ms"
  private const val KEY_IS_ADMIN = "is_admin"
  private const val KEY_SIG = "sig"
  private const val APP_SECRET_PEPPER = "LanFileBox_7d_ProCache_v1"

  fun sync(context: Context, snapshot: ProStatusSnapshot, nowMs: Long = System.currentTimeMillis()) {
    val uid = snapshot.userUid?.trim().orEmpty()
    if (!snapshot.isSignedIn || uid.isBlank() || !snapshot.isPro) {
      clear(context)
      return
    }
    saveSnapshot(context, snapshot, nowMs)
  }

  fun saveSnapshot(
    context: Context,
    snapshot: ProStatusSnapshot,
    nowMs: Long = System.currentTimeMillis(),
  ) {
    val appCtx = context.applicationContext
    val uid = snapshot.userUid?.trim().orEmpty()
    if (uid.isBlank() || !snapshot.isSignedIn || !snapshot.isPro) return
    val email = snapshot.userEmail.orEmpty()
    val tier = snapshot.tier.ifBlank { "monthly" }
    val planName = snapshot.planName.ifBlank { "LAN FileBox Pro" }
    val expMs = snapshot.expiresAtMs.coerceAtLeast(0L)
    val isAdmin = snapshot.isAdmin
    val sig = computeSignature(
      installSalt = resolveInstallSalt(appCtx),
      uid = uid,
      isAdmin = isAdmin,
      tier = tier,
      planName = planName,
      expiresAtMs = expMs,
      cachedAtMs = nowMs,
    )
    appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .edit()
      .putString(KEY_UID, uid)
      .putString(KEY_EMAIL, email)
      .putString(KEY_TIER, tier)
      .putString(KEY_PLAN_NAME, planName)
      .putLong(KEY_EXPIRES_AT, expMs)
      .putLong(KEY_CACHED_AT, nowMs)
      .putBoolean(KEY_IS_ADMIN, isAdmin)
      .putString(KEY_SIG, sig)
      .apply()
  }

  fun loadValidCachedSnapshot(
    context: Context,
    expectedUid: String?,
    expectedIsAdmin: Boolean = false,
    expectedEmail: String? = null,
    nowMs: Long = System.currentTimeMillis(),
  ): ProStatusSnapshot? {
    val appCtx = context.applicationContext
    val uid = expectedUid?.trim().orEmpty()
    if (uid.isBlank()) return null

    val sp = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    val cachedUid = sp.getString(KEY_UID, null)?.trim().orEmpty()
    val cachedSig = sp.getString(KEY_SIG, null).orEmpty()
    if (cachedUid.isBlank() || cachedUid != uid || cachedSig.isBlank()) return null

    val tier = sp.getString(KEY_TIER, "free").orEmpty()
    val planName = sp.getString(KEY_PLAN_NAME, "LAN FileBox Pro").orEmpty()
    val expiresAtMs = sp.getLong(KEY_EXPIRES_AT, 0L)
    val cachedAtMs = sp.getLong(KEY_CACHED_AT, 0L)
    val isAdmin = sp.getBoolean(KEY_IS_ADMIN, false)
    val email = sp.getString(KEY_EMAIL, expectedEmail).orEmpty().ifBlank { expectedEmail.orEmpty() }

    val expectedSig = computeSignature(
      installSalt = resolveInstallSalt(appCtx),
      uid = cachedUid,
      isAdmin = isAdmin,
      tier = tier,
      planName = planName,
      expiresAtMs = expiresAtMs,
      cachedAtMs = cachedAtMs,
    )
    if (!MessageDigest.isEqual(
        expectedSig.toByteArray(StandardCharsets.UTF_8),
        cachedSig.toByteArray(StandardCharsets.UTF_8),
      )
    ) {
      clear(appCtx)
      return null
    }

    val ageMs = nowMs - cachedAtMs
    if (ageMs < 0L || ageMs > OFFLINE_GRACE_MS) {
      clear(appCtx)
      return null
    }

    val normTier = tier.lowercase(Locale.US)
    val isLifetime = isAdmin || expectedIsAdmin || normTier == "lifetime" || normTier == "supporter"
    if (!isLifetime && expiresAtMs > 0L && nowMs >= expiresAtMs) {
      clear(appCtx)
      return null
    }

    return ProStatusSnapshot(
      isSignedIn = true,
      isPro = true,
      isAdmin = isAdmin || expectedIsAdmin,
      isExpired = false,
      isOfflineCached = true,
      tier = normTier,
      planName = planName,
      expiresAtMs = if (isLifetime) 0L else expiresAtMs,
      userEmail = email.ifBlank { null },
      userUid = uid,
      entitlementDoc = UserEntitlementDoc(
        id = CloudLimits.ENTITLEMENT_DOC_CURRENT,
        tier = normTier,
        planName = planName,
        active = true,
        proFeaturesUnlocked = true,
        expiresAtMs = if (isLifetime) 0L else expiresAtMs,
        source = "offline_cache",
      ),
    )
  }

  fun clear(context: Context) {
    context.applicationContext
      .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .edit()
      .clear()
      .apply()
  }

  private fun resolveInstallSalt(context: Context): String =
    runCatching { TelemetryAndReportManager.getSnapshot(context).installId }
      .getOrDefault("lanfilebox-default-salt")

  private fun computeSignature(
    installSalt: String,
    uid: String,
    isAdmin: Boolean,
    tier: String,
    planName: String,
    expiresAtMs: Long,
    cachedAtMs: Long,
  ): String {
    val keyBytes = "$APP_SECRET_PEPPER:$installSalt:${uid.take(16)}".toByteArray(StandardCharsets.UTF_8)
    val payload = "$uid|$isAdmin|$tier|$planName|$expiresAtMs|$cachedAtMs".toByteArray(StandardCharsets.UTF_8)
    val mac = Mac.getInstance("HmacSHA256")
    mac.init(SecretKeySpec(keyBytes, "HmacSHA256"))
    return Base64.encodeToString(mac.doFinal(payload), Base64.NO_WRAP)
  }
}

object ProEntitlementManager {
  const val FREE_MAX_SHARE_LINKS = 2
  const val FREE_MAX_BACKUP_RULES = 0
  const val FREE_MAX_DAILY_CALLS = 3

  private val latestStatusFlow = MutableStateFlow(ProStatusSnapshot())
  private val testStatusOverrideFlow = MutableStateFlow<ProStatusSnapshot?>(null)

  @VisibleForTesting
  fun setTestStatusOverride(snapshot: ProStatusSnapshot?) {
    testStatusOverrideFlow.value = snapshot
    if (snapshot != null) {
      latestStatusFlow.value = snapshot
    }
  }

  fun fromEntitlement(
    isSignedIn: Boolean,
    doc: UserEntitlementDoc?,
    nowMs: Long = System.currentTimeMillis(),
    isAdmin: Boolean = false,
    userEmail: String? = null,
    userUid: String? = null,
  ): ProStatusSnapshot {
    val adminVerified = isSignedIn && isAdmin
    val resolved = doc ?: UserEntitlementDoc()
    val normTier = resolved.normalizedTier()
    val expMs = resolved.effectiveExpiresAtMs()
    val isLifetime = normTier == "lifetime" || normTier == "supporter"
    val expired = !adminVerified && !isLifetime && expMs > 0L && nowMs >= expMs
    val docUnlocked = isSignedIn && resolved.active && resolved.proFeaturesUnlocked && !expired
    val unlocked = adminVerified || docUnlocked

    val effectiveTier = when {
      docUnlocked -> normTier
      adminVerified -> "lifetime"
      else -> "free"
    }

    val resolvedPlanName =
      when {
        docUnlocked && resolved.planName.isNotBlank() -> resolved.planName
        docUnlocked && normTier == "trial" -> "7-Day Free Trial"
        docUnlocked && normTier == "monthly" -> "Monthly Pro"
        docUnlocked && normTier == "quarterly" -> "3 Months Pro"
        docUnlocked && normTier == "lifetime" -> "Lifetime Pro"
        adminVerified -> "Admin Pro (Unlimited)"
        unlocked -> "LAN FileBox Pro"
        expired -> "Expired (${resolved.planName.ifBlank { normTier }})"
        else -> "Free Tier"
      }

    return ProStatusSnapshot(
      isSignedIn = isSignedIn,
      isPro = unlocked,
      isAdmin = adminVerified,
      isExpired = expired,
      isOfflineCached = false,
      tier = effectiveTier,
      planName = resolvedPlanName,
      expiresAtMs = if (docUnlocked) expMs else 0L,
      userEmail = userEmail,
      userUid = userUid,
      entitlementDoc = resolved,
    )
  }

  fun currentCachedOrActiveStatus(
    context: Context,
    nowMs: Long = System.currentTimeMillis(),
  ): ProStatusSnapshot {
    testStatusOverrideFlow.value?.let { return it }

    val user = runCatching { FirebaseAuth.getInstance().currentUser }.getOrNull()
    if (user == null) {
      ProOfflineCache.clear(context)
      return ProStatusSnapshot(isSignedIn = false, isPro = false, isAdmin = false)
    }

    val isAdmin = AdminConfig.isAdminUser(user)
    if (isAdmin) {
      return ProStatusSnapshot(
        isSignedIn = true,
        isPro = true,
        isAdmin = true,
        tier = "lifetime",
        planName = "Admin Pro (Unlimited)",
        expiresAtMs = 0L,
        userEmail = user.email,
        userUid = user.uid,
      )
    }

    val latest = latestStatusFlow.value
    if (latest.isSignedIn && latest.userUid == user.uid) {
      val exp = latest.expiresAtMs
      val isLifetime = latest.tier == "lifetime" || latest.tier == "supporter"
      if (latest.isPro && (isLifetime || exp <= 0L || nowMs < exp)) {
        return latest
      }
      if (!latest.isPro && !latest.isOfflineCached) {
        return latest
      }
    }

    val cached = ProOfflineCache.loadValidCachedSnapshot(
      context = context,
      expectedUid = user.uid,
      expectedIsAdmin = false,
      expectedEmail = user.email,
      nowMs = nowMs,
    )
    if (cached != null) return cached

    return ProStatusSnapshot(
      isSignedIn = true,
      isPro = false,
      isAdmin = false,
      userEmail = user.email,
      userUid = user.uid,
    )
  }

  fun canAddShareLink(activeCount: Int, isPro: Boolean): Boolean {
    return isPro || activeCount < FREE_MAX_SHARE_LINKS
  }

  fun canAddBackupRule(existingCount: Int, isPro: Boolean): Boolean {
    return isPro || existingCount < FREE_MAX_BACKUP_RULES
  }

  fun canPlaceFreeCall(usedToday: Int, isPro: Boolean): Boolean {
    return isPro || usedToday < FREE_MAX_DAILY_CALLS
  }

  sealed interface TrialRetentionPrompt {
    val expiresAtMs: Long
    val isExpiredStage: Boolean

    data class ExpiringSoon(
      val hoursRemaining: Int,
      override val expiresAtMs: Long,
    ) : TrialRetentionPrompt {
      override val isExpiredStage: Boolean = false
    }

    data class ExpiredRecently(
      val expiredAgoHours: Int,
      override val expiresAtMs: Long,
    ) : TrialRetentionPrompt {
      override val isExpiredStage: Boolean = true
    }
  }

  private const val TRIAL_ENDING_WINDOW_MS = 24L * 60L * 60L * 1000L
  private const val TRIAL_EXPIRED_FOLLOWUP_WINDOW_MS = 14L * 24L * 60L * 60L * 1000L

  fun evaluateTrialRetentionPrompt(
    status: ProStatusSnapshot,
    nowMs: Long = System.currentTimeMillis(),
  ): TrialRetentionPrompt? {
    if (status.isAdmin || !status.isSignedIn) return null
    if (status.isPro && status.tier == "trial" && status.expiresAtMs > nowMs) {
      val remMs = status.expiresAtMs - nowMs
      if (remMs <= TRIAL_ENDING_WINDOW_MS) {
        val hrs = ceil(remMs / (60.0 * 60.0 * 1000.0)).toInt().coerceIn(1, 24)
        return TrialRetentionPrompt.ExpiringSoon(
          hoursRemaining = hrs,
          expiresAtMs = status.expiresAtMs,
        )
      }
      return null
    }
    if (!status.isPro && status.isExpired && status.entitlementDoc.normalizedTier() == "trial") {
      val expMs = status.entitlementDoc.effectiveExpiresAtMs()
      if (expMs > 0L && nowMs >= expMs) {
        val agoMs = nowMs - expMs
        if (agoMs <= TRIAL_EXPIRED_FOLLOWUP_WINDOW_MS) {
          val agoHours = (agoMs / (60L * 60L * 1000L)).toInt().coerceAtLeast(0)
          return TrialRetentionPrompt.ExpiredRecently(
            expiredAgoHours = agoHours,
            expiresAtMs = expMs,
          )
        }
      }
    }
    return null
  }

  @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
  fun observeStatus(context: Context): Flow<ProStatusSnapshot> {
    val appCtx = context.applicationContext
    val authFlow: Flow<FirebaseUser?> = callbackFlow {
      val auth = runCatching { FirebaseAuth.getInstance() }.getOrNull()
      if (auth == null) {
        trySend(null)
        awaitClose {}
        return@callbackFlow
      }
      trySend(auth.currentUser)
      val listener = FirebaseAuth.AuthStateListener { fa ->
        trySend(fa.currentUser)
      }
      auth.addAuthStateListener(listener)
      awaitClose { auth.removeAuthStateListener(listener) }
    }.distinctUntilChanged { a, b ->
      a?.uid == b?.uid && a?.email == b?.email && a?.isEmailVerified == b?.isEmailVerified
    }

    val liveFlow = authFlow.flatMapLatest { user ->
      if (user == null) {
        ProOfflineCache.clear(appCtx)
        val freeSnap = ProStatusSnapshot(isSignedIn = false, isPro = false, isAdmin = false)
        latestStatusFlow.value = freeSnap
        flowOf(freeSnap)
      } else {
        val adminFlag = AdminConfig.isAdminUser(user)
        val cachedFallback = ProOfflineCache.loadValidCachedSnapshot(
          context = appCtx,
          expectedUid = user.uid,
          expectedIsAdmin = adminFlag,
          expectedEmail = user.email,
        )
        CloudRepository(appCtx)
          .observeEntitlement(user.uid)
          .map { doc ->
            val snap = fromEntitlement(
              isSignedIn = true,
              doc = doc,
              isAdmin = adminFlag,
              userEmail = user.email,
              userUid = user.uid,
            )
            // When Firestore has no cached doc offline or returns empty default, preserve valid 7-day offline cache
            val resolvedSnap =
              if (!snap.isPro && !snap.isExpired && doc.updatedAt == null && doc.tier == "free" && cachedFallback != null) {
                cachedFallback
              } else {
                ProOfflineCache.sync(appCtx, snap)
                snap
              }
            latestStatusFlow.value = resolvedSnap
            resolvedSnap
          }
          .catch {
            val fallback =
              cachedFallback
                ?: fromEntitlement(
                  isSignedIn = true,
                  doc = null,
                  isAdmin = adminFlag,
                  userEmail = user.email,
                  userUid = user.uid,
                )
            latestStatusFlow.value = fallback
            emit(fallback)
          }
      }
    }

    return combine(liveFlow, testStatusOverrideFlow) { live, override ->
      val result = override ?: live
      latestStatusFlow.value = result
      result
    }.distinctUntilChanged()
  }
}

