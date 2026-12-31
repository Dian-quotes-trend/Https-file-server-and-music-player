package com.example.lanfilebox.cloud

import android.content.Context
import android.os.Build
import androidx.annotation.Keep
import com.example.BuildConfig
import com.example.ServerPreferences
import com.example.lanfilebox.TelemetryAndReportManager
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.util.Locale
import java.util.TimeZone

object CloudLimits {
  const val MAX_CLOUD_FILE_BYTES = 524_288L // 512 KB raw binary (safely under 1 MiB Firestore doc cap)
  const val MAX_NOTE_CHARS = 200
  const val MAX_FILENAME_CHARS = 160
  const val MAX_DESCRIPTION_CHARS = 2_000
  const val MAX_CRASH_TRACE_CHARS = 3_000
  const val MAX_RECEIPT_THUMB_BASE64_CHARS = 120_000 // ~85 KB JPEG thumbnail safely inside 1 MiB doc
  const val ENTITLEMENT_DOC_CURRENT = "current"
}

sealed interface CloudUiState<out T> {
  data object Loading : CloudUiState<Nothing>
  data class Success<T>(val data: T) : CloudUiState<T>
  data class Error(val message: String) : CloudUiState<Nothing>
}

@Keep
@IgnoreExtraProperties
data class UserProfileDoc(
  @DocumentId val id: String = "",
  val userId: String = "",
  val displayName: String = "",
  val email: String? = null,
  val photoUrl: String? = null,
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class SettingsBackupDoc(
  @DocumentId val id: String = "",
  val deviceName: String = "",
  val appVersion: String = "",
  val versionCode: Long = 0L,
  val note: String? = null,
  val settings: Map<String, Any> = emptyMap(),
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class CloudUploadedFileDoc(
  @DocumentId val id: String = "",
  val fileName: String = "",
  val mimeType: String = "application/octet-stream",
  val sizeBytes: Long = 0L,
  val contentBase64: String = "",
  val deviceName: String = "",
  val note: String? = null,
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class UserEntitlementDoc(
  @DocumentId val id: String = "",
  val tier: String = "free",
  val planName: String = "Free Tier",
  val active: Boolean = false,
  val proFeaturesUnlocked: Boolean = false,
  val expiresAtMs: Long = 0L,
  val expiresAt: Timestamp? = null,
  val source: String = "",
  val trialInstallId: String? = null,
  val lastTransactionId: String? = null,
  val submissionId: String? = null,
  val grantedBy: String? = null,
  val updatedAt: Timestamp? = null,
) {
  fun normalizedTier(): String =
    when (tier.lowercase(Locale.US)) {
      "trial", "monthly", "quarterly", "lifetime", "pro", "supporter" -> tier.lowercase(Locale.US)
      else -> "free"
    }

  fun effectiveExpiresAtMs(): Long {
    if (expiresAtMs > 0L) return expiresAtMs
    return expiresAt?.toDate()?.time ?: 0L
  }
}

@Keep
@IgnoreExtraProperties
data class AdminDeviceMetricDoc(
  @DocumentId val id: String = "",
  val installId: String = "",
  val appVersion: String = "",
  val versionCode: Long = 0L,
  val deviceManufacturer: String = "",
  val deviceModel: String = "",
  val deviceName: String = "",
  val androidVersion: String = "",
  val apiLevel: Long = 0L,
  val countryCode: String = "",
  val countryName: String = "",
  val locale: String = "",
  val timezone: String = "",
  val totalOpens: Long = 0L,
  val opensLast7Days: Long = 0L,
  val activeDaysLast7Days: Long = 0L,
  val serverStarts: Long = 0L,
  val lastActiveDate: String = "",
  val signedIn: Boolean = false,
  val linkedUserId: String? = null,
  val linkedEmail: String? = null,
  val planTier: String = "free",
  val createdAt: Timestamp? = null,
  val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class PaymentSubmissionDoc(
  @DocumentId val id: String = "",
  val userId: String = "",
  val userEmail: String = "",
  val userDisplayName: String = "",
  val installId: String = "",
  val selectedPlan: String = "monthly",
  val expectedAmountUgx: Long = 4_000L,
  val status: String = "pending_review", // auto_approved | pending_review | approved | rejected
  val network: String = "",
  val recipientName: String = "",
  val recipientPhone: String = "",
  val amountUgx: Long = 0L,
  val currency: String = "UGX",
  val transactionId: String = "",
  val receiptDate: String = "",
  val confidenceScore: Double = 0.0,
  val aiSummary: String = "",
  val receiptThumbBase64: String? = null,
  val countryCode: String? = null,
  val amountLocal: Long? = null,
  val expectedAmountLocal: Long? = null,
  val reviewNote: String? = null,
  val reviewedBy: String? = null,
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
) {
  fun displayCurrency(): String = currency.ifBlank { "UGX" }
  fun displayPaidAmount(): Long = amountLocal ?: amountUgx
  fun displayExpectedAmount(): Long = expectedAmountLocal ?: expectedAmountUgx
}

@Keep
@IgnoreExtraProperties
data class PromoCodeDoc(
  @DocumentId val id: String = "",
  val code: String = "",
  val tier: String = "monthly",
  val planName: String = "Monthly Pro",
  val active: Boolean = true,
  val maxUses: Long = 10L,
  val usesCount: Long = 0L,
  val expiresAtMs: Long = 0L,
  val note: String? = null,
  val createdBy: String? = null,
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class BroadcastNoticeDoc(
  @DocumentId val id: String = "",
  val title: String = "",
  val message: String = "",
  val severity: String = "info", // info | warning | critical
  val active: Boolean = false,
  val actionLabel: String? = null,
  val updatedBy: String? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
) {
  fun versionKey(): String = "${title}|${message}|${severity}|${updatedAt?.seconds ?: 0L}"
}

@Keep
@IgnoreExtraProperties
data class DeviceBanDoc(
  @DocumentId val id: String = "",
  val installId: String = "",
  val banned: Boolean = false,
  val reason: String = "",
  val deviceName: String? = null,
  val linkedEmail: String? = null,
  val bannedBy: String = "",
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class TrialClaimDoc(
  @DocumentId val id: String = "",
  val installId: String = "",
  val userId: String = "",
  @ServerTimestamp val createdAt: Timestamp? = null,
)

data class AdminAccountEntitlement(
  val userId: String,
  val doc: UserEntitlementDoc,
)

@Keep
@IgnoreExtraProperties
data class PublicBugReportDoc(
  @DocumentId val id: String = "",
  val installId: String = "",
  val category: String = "",
  val description: String = "",
  val appVersion: String = "",
  val versionCode: Long = 0L,
  val source: String = "android",
  val includeDeviceInfo: Boolean = false,
  val deviceName: String? = null,
  val androidVersion: String? = null,
  val countryCode: String? = null,
  val totalOpens: Long? = null,
  val crashTrace: String? = null,
  val status: String = "open",
  val resolvedBy: String? = null,
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
)

/**
 * Exports and applies only safe, non-secret preferences to/from Firestore native Maps.
 * Hardware-bound keystore keys, PIN hashes, salts, and auth session secrets are never synced.
 */
object SafeSettingsBackupCodec {
  const val KEY_PORT = "port"
  const val KEY_BIND_IP = "bindIp"
  const val KEY_ALLOW_WILDCARD_FALLBACK = "allowWildcardBindFallback"
  const val KEY_START_ON_BOOT = "startOnBoot"
  const val KEY_ANNOUNCE_SERVER_ADDRESS = "announceServerAddress"
  const val KEY_WAKE_LOCK_ENABLED = "keepCpuAwake"
  const val KEY_WIFI_LOCK_ENABLED = "keepWifiHighPerf"
  const val KEY_KEEP_SCREEN_AWAKE = "keepScreenAwake"
  const val KEY_LOW_BATTERY_THRESHOLD = "lowBatteryThresholdPercent"
  const val KEY_LOW_BATTERY_ACTION = "lowBatteryAction"
  const val KEY_GEMINI_ENABLED = "geminiEnabled"
  const val KEY_HTTPS_ENABLED = "httpsEnabled"
  const val KEY_HTTPS_PORT = "httpsPort"
  const val KEY_TLS_MODE = "tlsMode"
  const val KEY_TLS_VALIDITY_DAYS = "tlsValidityDays"
  const val KEY_SHAKE_TO_OPEN_HUB = "shakeToOpenHub"
  const val KEY_SHAKE_SENSITIVITY = "shakeSensitivity"
  const val KEY_WAKE_HUB_ON_SCREEN_ON = "wakeHubOnScreenOn"
  const val KEY_FLOATING_HUB_ENABLED = "floatingHubEnabled"
  const val KEY_TRUSTED_WIFI_AUTO = "trustedWifiAutoEnabled"
  const val KEY_TRUSTED_WIFI_SSIDS = "trustedWifiSsids"
  const val KEY_TRUSTED_WIFI_AUTO_STOP = "autoStopOnUntrustedWifi"
  const val KEY_HUB_PRIMARY_LAUNCH = "launchHubAsPrimary"
  const val KEY_BIOMETRIC_UNLOCK_ENABLED = "biometricUnlockEnabled"
  const val KEY_HUB_THEME_PRESET = "hubThemePreset"
  const val KEY_ACCENT_COLOR_HEX = "accentColorHex"
  const val KEY_RECYCLE_BIN_ENABLED = "recycleBinEnabled"
  const val KEY_RECYCLE_BIN_RETENTION_DAYS = "recycleBinRetentionDays"
  const val KEY_TELEMETRY_OPT_IN = "telemetryOptIn"

  fun exportFromContext(context: Context): Map<String, Any> {
    val prefs = ServerPreferences(context)
    val telemetry = TelemetryAndReportManager.getSnapshot(context)
    return exportFromSettings(prefs, telemetry.optIn)
  }

  fun exportFromSettings(prefs: ServerPreferences, telemetryOptIn: Boolean): Map<String, Any> {
    val loaded = prefs.load()
    val map = linkedMapOf<String, Any>(
      KEY_PORT to loaded.port,
      KEY_BIND_IP to loaded.bindIp,
      KEY_ALLOW_WILDCARD_FALLBACK to loaded.allowWildcardBindFallback,
      KEY_START_ON_BOOT to loaded.startOnBoot,
      KEY_ANNOUNCE_SERVER_ADDRESS to loaded.announceServerAddress,
      KEY_WAKE_LOCK_ENABLED to loaded.keepCpuAwake,
      KEY_WIFI_LOCK_ENABLED to loaded.keepWifiHighPerf,
      KEY_KEEP_SCREEN_AWAKE to loaded.keepScreenAwake,
      KEY_LOW_BATTERY_THRESHOLD to loaded.lowBatteryThresholdPercent,
      KEY_LOW_BATTERY_ACTION to loaded.lowBatteryAction,
      KEY_GEMINI_ENABLED to loaded.geminiEnabled,
      KEY_HTTPS_ENABLED to loaded.httpsEnabled,
      KEY_HTTPS_PORT to loaded.httpsPort,
      KEY_TLS_MODE to loaded.tlsMode,
      KEY_TLS_VALIDITY_DAYS to loaded.tlsValidityDays,
      KEY_SHAKE_TO_OPEN_HUB to loaded.shakeToOpenHub,
      KEY_SHAKE_SENSITIVITY to loaded.shakeSensitivity,
      KEY_WAKE_HUB_ON_SCREEN_ON to loaded.wakeHubOnScreenOn,
      KEY_FLOATING_HUB_ENABLED to prefs.isFloatingHubEnabled(),
      KEY_TRUSTED_WIFI_AUTO to loaded.trustedWifiAutoEnabled,
      KEY_TRUSTED_WIFI_SSIDS to loaded.trustedWifiSsids.take(25),
      KEY_TRUSTED_WIFI_AUTO_STOP to loaded.autoStopOnUntrustedWifi,
      KEY_HUB_PRIMARY_LAUNCH to loaded.launchHubAsPrimary,
      KEY_BIOMETRIC_UNLOCK_ENABLED to loaded.biometricUnlockEnabled,
      KEY_HUB_THEME_PRESET to loaded.hubThemePreset,
      KEY_RECYCLE_BIN_ENABLED to loaded.recycleBinEnabled,
      KEY_RECYCLE_BIN_RETENTION_DAYS to loaded.recycleBinRetentionDays,
      KEY_TELEMETRY_OPT_IN to telemetryOptIn,
    )
    loaded.accentColorHex?.let { map[KEY_ACCENT_COLOR_HEX] = it }
    return map
  }

  fun applyToContext(context: Context, settingsMap: Map<String, Any>): Int {
    val prefs = ServerPreferences(context)
    var applied = 0

    fun intVal(key: String): Int? = (settingsMap[key] as? Number)?.toInt()
    fun boolVal(key: String): Boolean? = settingsMap[key] as? Boolean
    fun strVal(key: String): String? = settingsMap[key] as? String

    intVal(KEY_PORT)?.let { prefs.setPort(it); applied++ }
    strVal(KEY_BIND_IP)?.takeIf { it.isNotBlank() }?.let { prefs.setBindIp(it); applied++ }
    boolVal(KEY_ALLOW_WILDCARD_FALLBACK)?.let {
      prefs.setAllowWildcardBindFallbackEnabled(it)
      applied++
    }
    boolVal(KEY_START_ON_BOOT)?.let { prefs.setStartOnBootEnabled(it); applied++ }
    boolVal(KEY_ANNOUNCE_SERVER_ADDRESS)?.let {
      prefs.setAnnounceServerAddressEnabled(it)
      applied++
    }
    boolVal(KEY_WAKE_LOCK_ENABLED)?.let { prefs.setKeepCpuAwakeEnabled(it); applied++ }
    boolVal(KEY_WIFI_LOCK_ENABLED)?.let { prefs.setKeepWifiHighPerfEnabled(it); applied++ }
    boolVal(KEY_KEEP_SCREEN_AWAKE)?.let { prefs.setKeepScreenAwakeEnabled(it); applied++ }
    intVal(KEY_LOW_BATTERY_THRESHOLD)?.let { prefs.setLowBatteryThresholdPercent(it); applied++ }
    strVal(KEY_LOW_BATTERY_ACTION)?.let { prefs.setLowBatteryAction(it); applied++ }
    boolVal(KEY_GEMINI_ENABLED)?.let { prefs.setGeminiEnabled(it); applied++ }
    boolVal(KEY_HTTPS_ENABLED)?.let { prefs.setHttpsEnabled(it); applied++ }
    intVal(KEY_HTTPS_PORT)?.let { prefs.setHttpsPort(it); applied++ }
    strVal(KEY_TLS_MODE)?.let { prefs.setTlsMode(it); applied++ }
    intVal(KEY_TLS_VALIDITY_DAYS)?.let { prefs.setTlsValidityDays(it); applied++ }
    boolVal(KEY_SHAKE_TO_OPEN_HUB)?.let { prefs.setShakeToOpenHubEnabled(it); applied++ }
    intVal(KEY_SHAKE_SENSITIVITY)?.let { prefs.setShakeSensitivity(it); applied++ }
    boolVal(KEY_WAKE_HUB_ON_SCREEN_ON)?.let { prefs.setWakeHubOnScreenOnEnabled(it); applied++ }
    boolVal(KEY_FLOATING_HUB_ENABLED)?.let { prefs.setFloatingHubEnabled(it); applied++ }
    boolVal(KEY_TRUSTED_WIFI_AUTO)?.let { prefs.setTrustedWifiAutoEnabled(it); applied++ }
    (settingsMap[KEY_TRUSTED_WIFI_SSIDS] as? List<*>)?.let { rawList ->
      val ssids = rawList.mapNotNull { it as? String }.toSet()
      prefs.setTrustedWifiSsids(ssids)
      applied++
    }
    boolVal(KEY_TRUSTED_WIFI_AUTO_STOP)?.let {
      prefs.setAutoStopOnUntrustedWifiEnabled(it)
      applied++
    }
    boolVal(KEY_HUB_PRIMARY_LAUNCH)?.let { prefs.setHubPrimaryLaunchEnabled(it); applied++ }
    boolVal(KEY_BIOMETRIC_UNLOCK_ENABLED)?.let { prefs.setBiometricUnlockEnabled(it); applied++ }
    strVal(KEY_HUB_THEME_PRESET)?.takeIf { it.isNotBlank() }?.let {
      prefs.setHubThemePreset(it)
      applied++
    }
    strVal(KEY_ACCENT_COLOR_HEX)?.takeIf { it.isNotBlank() }?.let {
      prefs.setAccentColorHex(it)
      applied++
    }
    boolVal(KEY_RECYCLE_BIN_ENABLED)?.let { prefs.setRecycleBinEnabled(it); applied++ }
    intVal(KEY_RECYCLE_BIN_RETENTION_DAYS)?.let {
      prefs.setRecycleBinRetentionDays(it)
      applied++
    }
    boolVal(KEY_TELEMETRY_OPT_IN)?.let {
      TelemetryAndReportManager.setOptIn(context, it)
      applied++
    }

    return applied
  }
}

object PublicMetricPayloadBuilder {
  private val VALID_ID_REGEX = Regex("^[a-zA-Z0-9_\\-]+$")

  fun sanitizeId(raw: String, fallback: String): String {
    val clean = raw.trim().replace(Regex("[^a-zA-Z0-9_\\-]"), "-").take(128)
    return if (clean.isNotEmpty() && VALID_ID_REGEX.matches(clean)) clean else fallback
  }

  fun buildDeviceMetricMap(
    context: Context,
    signedIn: Boolean,
    includeCreatedAt: Boolean,
    linkedUserId: String? = null,
    linkedEmail: String? = null,
    planTier: String = "free",
    nowMs: Long = System.currentTimeMillis(),
  ): Map<String, Any> {
    val snap = TelemetryAndReportManager.getSnapshot(context, nowMs)
    val locale = Locale.getDefault()
    val installId = sanitizeId(snap.installId, "install-unknown")
    val countryCode = locale.country.ifBlank { "UN" }.take(16)
    val countryName = locale.displayCountry.ifBlank { "Unknown" }.take(80)
    val deviceName = snap.deviceName.ifBlank { "Android Device" }.take(120)
    val manufacturer = Build.MANUFACTURER.orEmpty().trim().take(80)
    val model = Build.MODEL.orEmpty().trim().take(80)
    val androidVersion = Build.VERSION.RELEASE.orEmpty().trim().take(32)
    val localeTag = locale.toLanguageTag().ifBlank { "en-US" }.take(40)
    val timezone = TimeZone.getDefault().id.ifBlank { "UTC" }.take(80)
    val appVersion = BuildConfig.VERSION_NAME.ifBlank { "1.0" }.take(32)
    val normalizedTier =
      when (planTier.lowercase(Locale.US)) {
        "trial", "monthly", "quarterly", "lifetime", "pro", "supporter" -> planTier.lowercase(Locale.US)
        else -> "free"
      }

    val map =
      linkedMapOf<String, Any>(
        "appVersion" to appVersion,
        "versionCode" to BuildConfig.VERSION_CODE.coerceIn(0, 1_000_000),
        "deviceManufacturer" to manufacturer,
        "deviceModel" to model,
        "deviceName" to deviceName,
        "androidVersion" to androidVersion,
        "apiLevel" to Build.VERSION.SDK_INT.coerceIn(21, 100),
        "countryCode" to countryCode,
        "countryName" to countryName,
        "locale" to localeTag,
        "timezone" to timezone,
        "totalOpens" to snap.totalOpens.coerceIn(0L, 100_000_000L),
        "opensLast7Days" to snap.opensLast7Days.coerceIn(0, 10_000_000),
        "activeDaysLast7Days" to snap.activeDaysLast7Days.coerceIn(0, 7),
        "serverStarts" to snap.serverStarts.coerceIn(0L, 100_000_000L),
        "lastActiveDate" to snap.lastActiveDate.take(32),
        "signedIn" to signedIn,
        "planTier" to normalizedTier,
      )
    if (!linkedUserId.isNullOrBlank()) {
      map["linkedUserId"] = sanitizeId(linkedUserId, "unknown")
    }
    if (!linkedEmail.isNullOrBlank()) {
      map["linkedEmail"] = linkedEmail.trim().take(200)
    }
    if (includeCreatedAt) {
      map["installId"] = installId
    }
    return map
  }
}
