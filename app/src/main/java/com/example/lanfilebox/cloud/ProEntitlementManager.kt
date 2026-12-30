package com.example.lanfilebox.cloud

import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

enum class ProFeature(
  val title: String,
  val freeSummary: String,
  val proSummary: String,
) {
  UNLIMITED_SHARES(
    title = "Temporary LAN Share Links",
    freeSummary = "Up to 3 active links",
    proSummary = "Unlimited expiring share links",
  ),
  UNLIMITED_BACKUP_RULES(
    title = "Trusted Wi-Fi Auto-Backup Rules",
    freeSummary = "1 scheduled folder sync rule",
    proSummary = "Unlimited automatic SSID sync rules",
  ),
  CUSTOM_TLS_CERT(
    title = "Custom X.509 / PEM Certificates",
    freeSummary = "Auto self-signed HTTPS",
    proSummary = "Import custom PEM/PKCS12 certs + Pro badge",
  ),
  DIAGNOSTICS_EXPORT(
    title = "Full Diagnostics & Audit Export",
    freeSummary = "On-device 7-day chart & history",
    proSummary = "Priority JSON bundle & extended trace history",
  ),
  PRIORITY_QUEUE(
    title = "Concurrent Transfer Coordination",
    freeSummary = "Standard unified queue controls",
    proSummary = "Multi-channel priority queue & Pro status",
  ),
}

data class ProStatusSnapshot(
  val isSignedIn: Boolean = false,
  val isPro: Boolean = false,
  val tier: String = "free",
  val planName: String = "Free Tier",
  val entitlementDoc: UserEntitlementDoc = UserEntitlementDoc(),
) {
  fun hasFeature(feature: ProFeature): Boolean {
    return when (feature) {
      ProFeature.UNLIMITED_SHARES,
      ProFeature.UNLIMITED_BACKUP_RULES,
      ProFeature.CUSTOM_TLS_CERT,
      ProFeature.DIAGNOSTICS_EXPORT,
      ProFeature.PRIORITY_QUEUE -> isPro
    }
  }
}

object ProEntitlementManager {
  const val FREE_MAX_SHARE_LINKS = 3
  const val FREE_MAX_BACKUP_RULES = 1

  fun fromEntitlement(isSignedIn: Boolean, doc: UserEntitlementDoc?): ProStatusSnapshot {
    val resolved = doc ?: UserEntitlementDoc()
    val unlocked = isSignedIn && resolved.active && resolved.proFeaturesUnlocked
    return ProStatusSnapshot(
      isSignedIn = isSignedIn,
      isPro = unlocked,
      tier = if (unlocked) resolved.normalizedTier() else "free",
      planName = if (unlocked) resolved.planName.ifBlank { "LAN FileBox Pro" } else "Free Tier",
      entitlementDoc = resolved,
    )
  }

  fun canAddShareLink(activeCount: Int, isPro: Boolean): Boolean {
    return isPro || activeCount < FREE_MAX_SHARE_LINKS
  }

  fun canAddBackupRule(existingCount: Int, isPro: Boolean): Boolean {
    return isPro || existingCount < FREE_MAX_BACKUP_RULES
  }

  @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
  fun observeStatus(context: android.content.Context): Flow<ProStatusSnapshot> {
    val appCtx = context.applicationContext
    val authFlow: Flow<String?> = callbackFlow {
      val auth = runCatching { FirebaseAuth.getInstance() }.getOrNull()
      if (auth == null) {
        trySend(null)
        awaitClose {}
        return@callbackFlow
      }
      trySend(auth.currentUser?.uid)
      val listener = FirebaseAuth.AuthStateListener { fa ->
        trySend(fa.currentUser?.uid)
      }
      auth.addAuthStateListener(listener)
      awaitClose { auth.removeAuthStateListener(listener) }
    }.distinctUntilChanged()

    return authFlow.flatMapLatest { uid ->
      if (uid.isNullOrBlank()) {
        flowOf(ProStatusSnapshot(isSignedIn = false, isPro = false))
      } else {
        CloudRepository(appCtx)
          .observeEntitlement(uid)
          .map { doc -> fromEntitlement(isSignedIn = true, doc = doc) }
          .catch { emit(ProStatusSnapshot(isSignedIn = true, isPro = false)) }
      }
    }
  }
}
