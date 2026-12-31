package com.example.lanfilebox.cloud

import android.content.Context
import android.telephony.TelephonyManager
import android.util.Log
import com.google.firebase.firestore.ListenerRegistration
import java.util.Locale
import kotlin.math.roundToLong
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

enum class SupportedBillingCountry(
  val code: String,
  val displayName: String,
  val currency: String,
  val providersSummary: String,
  val dialPrefix: String,
  val ugxToLocalMultiplier: Double,
  val defaultMonthly: Long,
  val defaultQuarterly: Long,
  val defaultLifetime: Long,
  val acceptedCurrencyTokens: List<String>,
) {
  UG(
    code = "UG",
    displayName = "Uganda",
    currency = "UGX",
    providersSummary = "MTN Mobile Money / Airtel Money",
    dialPrefix = "256",
    ugxToLocalMultiplier = 1.0,
    defaultMonthly = 4_000L,
    defaultQuarterly = 10_000L,
    defaultLifetime = 15_000L,
    acceptedCurrencyTokens = listOf("UGX", "USH", "UGSH", "UGSHS", "SHS"),
  ),
  KE(
    code = "KE",
    displayName = "Kenya",
    currency = "KES",
    providersSummary = "M-Pesa / Airtel Money Kenya",
    dialPrefix = "254",
    ugxToLocalMultiplier = 0.036,
    defaultMonthly = 150L,
    defaultQuarterly = 380L,
    defaultLifetime = 550L,
    acceptedCurrencyTokens = listOf("KES", "KSH", "KSHS"),
  ),
  TZ(
    code = "TZ",
    displayName = "Tanzania",
    currency = "TZS",
    providersSummary = "M-Pesa TZ / Tigo Pesa / Airtel Money",
    dialPrefix = "255",
    ugxToLocalMultiplier = 0.72,
    defaultMonthly = 2_900L,
    defaultQuarterly = 7_200L,
    defaultLifetime = 10_800L,
    acceptedCurrencyTokens = listOf("TZS", "TSH", "TSHS"),
  ),
  RW(
    code = "RW",
    displayName = "Rwanda",
    currency = "RWF",
    providersSummary = "MTN MoMo / Airtel Money Rwanda",
    dialPrefix = "250",
    ugxToLocalMultiplier = 0.38,
    defaultMonthly = 1_500L,
    defaultQuarterly = 3_800L,
    defaultLifetime = 5_700L,
    acceptedCurrencyTokens = listOf("RWF", "FRW"),
  ),
  GH(
    code = "GH",
    displayName = "Ghana",
    currency = "GHS",
    providersSummary = "MTN MoMo / Telecel Cash",
    dialPrefix = "233",
    ugxToLocalMultiplier = 0.0045,
    defaultMonthly = 18L,
    defaultQuarterly = 45L,
    defaultLifetime = 68L,
    acceptedCurrencyTokens = listOf("GHS", "GHC", "CEDI", "CEDIS"),
  ),
  NG(
    code = "NG",
    displayName = "Nigeria",
    currency = "NGN",
    providersSummary = "OPay / PalmPay / Bank Transfer",
    dialPrefix = "234",
    ugxToLocalMultiplier = 0.45,
    defaultMonthly = 1_800L,
    defaultQuarterly = 4_500L,
    defaultLifetime = 6_800L,
    acceptedCurrencyTokens = listOf("NGN", "NAIRA"),
  ),
  INTL(
    code = "INTL",
    displayName = "International",
    currency = "USD",
    providersSummary = "Mobile Remittance / WorldRemit / Wise",
    dialPrefix = "",
    ugxToLocalMultiplier = 0.00027,
    defaultMonthly = 2L,
    defaultQuarterly = 4L,
    defaultLifetime = 6L,
    acceptedCurrencyTokens = listOf("USD", "US$", "$"),
  );

  companion object {
    fun fromCode(raw: String?): SupportedBillingCountry? {
      val upper = raw?.trim()?.uppercase(Locale.US).orEmpty()
      return entries.firstOrNull { it.code == upper }
    }

    fun detectFromContext(context: Context): SupportedBillingCountry {
      val tm = runCatching { context.getSystemService(TelephonyManager::class.java) }.getOrNull()
      val simIso = runCatching { tm?.simCountryIso }.getOrNull()?.trim()?.uppercase(Locale.US)
      val netIso = runCatching { tm?.networkCountryIso }.getOrNull()?.trim()?.uppercase(Locale.US)
      val localeIso = Locale.getDefault().country.trim().uppercase(Locale.US)
      val candidates = listOfNotNull(
        simIso?.takeIf { it.length == 2 },
        netIso?.takeIf { it.length == 2 },
        localeIso.takeIf { it.length == 2 },
      )
      for (iso in candidates) {
        fromCode(iso)?.let { return it }
      }
      return if (candidates.isEmpty() || candidates.first() == "UG") UG else INTL
    }
  }
}

data class CountryBillingOverride(
  val phone: String = "",
  val name: String = "",
  val notice: String = "",
  val monthlyPrice: Long = 0L,
  val quarterlyPrice: Long = 0L,
  val lifetimePrice: Long = 0L,
)

data class BillingConfig(
  val recipientPhone: String = MobileMoneyConfig.RECIPIENT_PHONE,
  val recipientName: String = MobileMoneyConfig.RECIPIENT_NAME,
  val countryNotice: String = MobileMoneyConfig.COUNTRY_NOTICE,
  val monthlyPriceUgx: Long = SubscriptionPlan.MONTHLY.amountUgx,
  val quarterlyPriceUgx: Long = SubscriptionPlan.QUARTERLY.amountUgx,
  val lifetimePriceUgx: Long = SubscriptionPlan.LIFETIME.amountUgx,
  val currency: String = MobileMoneyConfig.CURRENCY,
  val multiCountryEnabled: Boolean = true,
  val enabledCountries: List<String> = SupportedBillingCountry.entries.map { it.code },
  val countryConfigs: Map<String, CountryBillingOverride> = emptyMap(),
) {
  fun amountFor(plan: SubscriptionPlan): Long = when (plan) {
    SubscriptionPlan.TRIAL -> 0L
    SubscriptionPlan.MONTHLY -> monthlyPriceUgx.coerceAtLeast(1_000L)
    SubscriptionPlan.QUARTERLY -> quarterlyPriceUgx.coerceAtLeast(1_000L)
    SubscriptionPlan.LIFETIME -> lifetimePriceUgx.coerceAtLeast(1_000L)
  }

  fun availableCountries(): List<SupportedBillingCountry> {
    if (!multiCountryEnabled) return listOf(SupportedBillingCountry.UG)
    val allowed = enabledCountries.mapNotNull { SupportedBillingCountry.fromCode(it) }.distinct()
    return if (allowed.isEmpty()) SupportedBillingCountry.entries else allowed
  }

  fun resolvedCountryPhone(country: SupportedBillingCountry): String {
    val custom = countryConfigs[country.code]?.phone?.trim().orEmpty()
    return custom.ifBlank { recipientPhone }
  }

  fun resolvedCountryName(country: SupportedBillingCountry): String {
    val custom = countryConfigs[country.code]?.name?.trim().orEmpty()
    return custom.ifBlank { recipientName }
  }

  fun resolvedCountryNotice(country: SupportedBillingCountry): String {
    val custom = countryConfigs[country.code]?.notice?.trim().orEmpty()
    return when {
      custom.isNotBlank() -> custom
      country == SupportedBillingCountry.UG -> countryNotice
      else -> "${country.displayName} • ${country.providersSummary} (${country.currency})"
    }
  }

  fun localAmountFor(plan: SubscriptionPlan, country: SupportedBillingCountry): Long {
    if (plan == SubscriptionPlan.TRIAL) return 0L
    if (country == SupportedBillingCountry.UG) return amountFor(plan)
    val custom = countryConfigs[country.code]
    val explicit = when (plan) {
      SubscriptionPlan.TRIAL -> 0L
      SubscriptionPlan.MONTHLY -> custom?.monthlyPrice ?: 0L
      SubscriptionPlan.QUARTERLY -> custom?.quarterlyPrice ?: 0L
      SubscriptionPlan.LIFETIME -> custom?.lifetimePrice ?: 0L
    }
    if (explicit > 0L) return explicit
    val ugx = amountFor(plan)
    val raw = ugx * country.ugxToLocalMultiplier
    return when {
      country.currency == "USD" -> raw.roundToLong().coerceAtLeast(1L)
      raw >= 1_000.0 -> ((raw / 100.0).roundToLong() * 100L).coerceAtLeast(100L)
      raw >= 50.0 -> ((raw / 10.0).roundToLong() * 10L).coerceAtLeast(10L)
      else -> raw.roundToLong().coerceAtLeast(1L)
    }
  }

  fun toUgxEquivalent(localAmount: Long, country: SupportedBillingCountry): Long {
    if (localAmount <= 0L) return 0L
    if (country == SupportedBillingCountry.UG) return localAmount
    val mult = country.ugxToLocalMultiplier.takeIf { it > 0.0 } ?: 1.0
    return (localAmount / mult).roundToLong().coerceIn(0L, 10_000_000L)
  }

  fun priceLabelFor(plan: SubscriptionPlan): String =
    "$currency ${"%,d".format(Locale.US, amountFor(plan))}"

  fun localPriceLabelFor(plan: SubscriptionPlan, country: SupportedBillingCountry): String =
    if (plan == SubscriptionPlan.TRIAL) "${country.currency} 0"
    else "${country.currency} ${"%,d".format(Locale.US, localAmountFor(plan, country))}"

  fun badgeFor(plan: SubscriptionPlan, country: SupportedBillingCountry = SupportedBillingCountry.UG): String? =
    when (plan) {
      SubscriptionPlan.TRIAL -> plan.badge
      SubscriptionPlan.MONTHLY -> null
      SubscriptionPlan.QUARTERLY -> {
        val monthly = localAmountFor(SubscriptionPlan.MONTHLY, country)
        val quarterly = localAmountFor(SubscriptionPlan.QUARTERLY, country)
        val savings = (monthly * 3L) - quarterly
        if (savings > 0L) "Save ${country.currency} ${"%,d".format(Locale.US, savings)}" else null
      }
      SubscriptionPlan.LIFETIME -> "Best Value"
    }

  fun normalizedLocalPhone(country: SupportedBillingCountry = SupportedBillingCountry.UG): String =
    MobileMoneyReceiptRules.normalizePhoneForCountry(resolvedCountryPhone(country), country)

  fun coreDigits(country: SupportedBillingCountry = SupportedBillingCountry.UG): String {
    val norm = normalizedLocalPhone(country)
    return if (norm.length >= 9) norm.takeLast(9) else norm
  }

  fun forCountry(country: SupportedBillingCountry): BillingConfig {
    if (country == SupportedBillingCountry.UG) return this
    return BillingConfig(
      recipientPhone = resolvedCountryPhone(country),
      recipientName = resolvedCountryName(country),
      countryNotice = resolvedCountryNotice(country),
      monthlyPriceUgx = monthlyPriceUgx,
      quarterlyPriceUgx = quarterlyPriceUgx,
      lifetimePriceUgx = lifetimePriceUgx,
      currency = country.currency,
      multiCountryEnabled = multiCountryEnabled,
      enabledCountries = enabledCountries,
      countryConfigs = countryConfigs,
    )
  }

  fun validate(): String? {
    val cleanPhone = recipientPhone.filter { it.isDigit() }
    if (cleanPhone.length < 7 || cleanPhone.length > 15) {
      return "Enter a valid Mobile Money phone number (7–15 digits)."
    }
    if (recipientName.trim().length < 2) {
      return "Enter the recipient's full name."
    }
    if (countryNotice.trim().length < 2) {
      return "Enter the network / country notice."
    }
    if (monthlyPriceUgx !in 1_000L..10_000_000L ||
      quarterlyPriceUgx !in 1_000L..10_000_000L ||
      lifetimePriceUgx !in 1_000L..10_000_000L
    ) {
      return "Plan prices must be between UGX 1,000 and UGX 10,000,000."
    }
    return null
  }

  companion object {
    val DEFAULT = BillingConfig()
    const val COLLECTION = "app_config"
    const val DOC_ID = "billing"
  }
}

/**
 * Live cloud-synced Mobile Money recipient details and multi-country plan pricing.
 * Caches locally in SharedPreferences so paywalls display latest configured values immediately offline.
 */
object BillingConfigManager {
  private const val TAG = "BillingConfigManager"
  private const val PREFS_NAME = "lan_filebox_billing_cache"
  private const val KEY_PHONE = "phone"
  private const val KEY_NAME = "name"
  private const val KEY_NOTICE = "notice"
  private const val KEY_MONTHLY = "monthly_ugx"
  private const val KEY_QUARTERLY = "quarterly_ugx"
  private const val KEY_LIFETIME = "lifetime_ugx"
  private const val KEY_MULTI_COUNTRY = "multi_country_enabled"
  private const val KEY_ENABLED_COUNTRIES = "enabled_countries_json"
  private const val KEY_COUNTRY_CONFIGS = "country_configs_json"

  private val _config = MutableStateFlow(BillingConfig.DEFAULT)
  val config: StateFlow<BillingConfig> = _config.asStateFlow()

  @Volatile private var listener: ListenerRegistration? = null
  @Volatile private var initialized = false

  fun init(context: Context) {
    val appCtx = context.applicationContext
    loadCache(appCtx)
    if (initialized && listener != null) return
    initialized = true
    runCatching {
      val db = CloudRepository.resolveNamedFirestore(appCtx)
      listener?.remove()
      listener = db.collection(BillingConfig.COLLECTION)
        .document(BillingConfig.DOC_ID)
        .addSnapshotListener { snap, err ->
          if (err != null) {
            Log.w(TAG, "Billing config listener error: ${err.message}")
            return@addSnapshotListener
          }
          if (snap == null || !snap.exists()) return@addSnapshotListener
          val phone = snap.getString("recipientPhone")?.trim().takeUnless { it.isNullOrBlank() }
            ?: MobileMoneyConfig.RECIPIENT_PHONE
          val name = snap.getString("recipientName")?.trim().takeUnless { it.isNullOrBlank() }
            ?: MobileMoneyConfig.RECIPIENT_NAME
          val notice = snap.getString("countryNotice")?.trim().takeUnless { it.isNullOrBlank() }
            ?: MobileMoneyConfig.COUNTRY_NOTICE
          val monthly = (snap.getLong("monthlyPriceUgx") ?: SubscriptionPlan.MONTHLY.amountUgx)
            .coerceIn(1_000L, 10_000_000L)
          val quarterly = (snap.getLong("quarterlyPriceUgx") ?: SubscriptionPlan.QUARTERLY.amountUgx)
            .coerceIn(1_000L, 10_000_000L)
          val lifetime = (snap.getLong("lifetimePriceUgx") ?: SubscriptionPlan.LIFETIME.amountUgx)
            .coerceIn(1_000L, 10_000_000L)
          val multiCountry = snap.getBoolean("multiCountryEnabled") ?: true
          @Suppress("UNCHECKED_CAST")
          val enabledList = (snap.get("enabledCountries") as? List<*>)
            ?.mapNotNull { it as? String }
            ?.takeIf { it.isNotEmpty() }
            ?: SupportedBillingCountry.entries.map { it.code }
          val countryOverrides = parseCountryConfigsFromMap(snap.get("countryConfigs") as? Map<*, *>)

          val updated = BillingConfig(
            recipientPhone = phone,
            recipientName = name,
            countryNotice = notice,
            monthlyPriceUgx = monthly,
            quarterlyPriceUgx = quarterly,
            lifetimePriceUgx = lifetime,
            multiCountryEnabled = multiCountry,
            enabledCountries = enabledList,
            countryConfigs = countryOverrides,
          )
          _config.value = updated
          saveCache(appCtx, updated)
        }
    }.onFailure {
      initialized = false
      Log.w(TAG, "Failed to attach billing config listener", it)
    }
  }

  fun updateImmediate(context: Context, updated: BillingConfig) {
    _config.value = updated
    saveCache(context.applicationContext, updated)
  }

  private fun parseCountryConfigsFromMap(raw: Map<*, *>?): Map<String, CountryBillingOverride> {
    if (raw == null) return emptyMap()
    val result = linkedMapOf<String, CountryBillingOverride>()
    for ((k, v) in raw) {
      val code = (k as? String)?.trim()?.uppercase(Locale.US) ?: continue
      val entry = v as? Map<*, *> ?: continue
      result[code] = CountryBillingOverride(
        phone = (entry["phone"] as? String).orEmpty(),
        name = (entry["name"] as? String).orEmpty(),
        notice = (entry["notice"] as? String).orEmpty(),
        monthlyPrice = (entry["monthlyPrice"] as? Number)?.toLong() ?: 0L,
        quarterlyPrice = (entry["quarterlyPrice"] as? Number)?.toLong() ?: 0L,
        lifetimePrice = (entry["lifetimePrice"] as? Number)?.toLong() ?: 0L,
      )
    }
    return result
  }

  private fun encodeCountryConfigsJson(map: Map<String, CountryBillingOverride>): String {
    val root = JSONObject()
    map.forEach { (code, ov) ->
      root.put(
        code,
        JSONObject().apply {
          put("phone", ov.phone)
          put("name", ov.name)
          put("notice", ov.notice)
          put("monthlyPrice", ov.monthlyPrice)
          put("quarterlyPrice", ov.quarterlyPrice)
          put("lifetimePrice", ov.lifetimePrice)
        },
      )
    }
    return root.toString()
  }

  private fun decodeCountryConfigsJson(raw: String?): Map<String, CountryBillingOverride> {
    if (raw.isNullOrBlank()) return emptyMap()
    return runCatching {
      val obj = JSONObject(raw)
      val out = linkedMapOf<String, CountryBillingOverride>()
      obj.keys().forEach { code ->
        val item = obj.optJSONObject(code) ?: return@forEach
        out[code] = CountryBillingOverride(
          phone = item.optString("phone", ""),
          name = item.optString("name", ""),
          notice = item.optString("notice", ""),
          monthlyPrice = item.optLong("monthlyPrice", 0L),
          quarterlyPrice = item.optLong("quarterlyPrice", 0L),
          lifetimePrice = item.optLong("lifetimePrice", 0L),
        )
      }
      out
    }.getOrDefault(emptyMap())
  }

  private fun loadCache(context: Context) {
    val sp = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    if (!sp.contains(KEY_PHONE) && !sp.contains(KEY_MONTHLY)) return
    val enabled = runCatching {
      val arr = JSONArray(sp.getString(KEY_ENABLED_COUNTRIES, "[]") ?: "[]")
      List(arr.length()) { idx -> arr.optString(idx) }.filter { it.isNotBlank() }
    }.getOrDefault(emptyList()).ifEmpty { SupportedBillingCountry.entries.map { it.code } }

    _config.value = BillingConfig(
      recipientPhone = sp.getString(KEY_PHONE, MobileMoneyConfig.RECIPIENT_PHONE)
        ?.takeIf { it.isNotBlank() } ?: MobileMoneyConfig.RECIPIENT_PHONE,
      recipientName = sp.getString(KEY_NAME, MobileMoneyConfig.RECIPIENT_NAME)
        ?.takeIf { it.isNotBlank() } ?: MobileMoneyConfig.RECIPIENT_NAME,
      countryNotice = sp.getString(KEY_NOTICE, MobileMoneyConfig.COUNTRY_NOTICE)
        ?.takeIf { it.isNotBlank() } ?: MobileMoneyConfig.COUNTRY_NOTICE,
      monthlyPriceUgx = sp.getLong(KEY_MONTHLY, SubscriptionPlan.MONTHLY.amountUgx).coerceIn(1_000L, 10_000_000L),
      quarterlyPriceUgx = sp.getLong(KEY_QUARTERLY, SubscriptionPlan.QUARTERLY.amountUgx).coerceIn(1_000L, 10_000_000L),
      lifetimePriceUgx = sp.getLong(KEY_LIFETIME, SubscriptionPlan.LIFETIME.amountUgx).coerceIn(1_000L, 10_000_000L),
      multiCountryEnabled = sp.getBoolean(KEY_MULTI_COUNTRY, true),
      enabledCountries = enabled,
      countryConfigs = decodeCountryConfigsJson(sp.getString(KEY_COUNTRY_CONFIGS, null)),
    )
  }

  private fun saveCache(context: Context, cfg: BillingConfig) {
    val enabledJson = JSONArray().apply {
      cfg.enabledCountries.forEach { put(it) }
    }.toString()
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .edit()
      .putString(KEY_PHONE, cfg.recipientPhone)
      .putString(KEY_NAME, cfg.recipientName)
      .putString(KEY_NOTICE, cfg.countryNotice)
      .putLong(KEY_MONTHLY, cfg.monthlyPriceUgx)
      .putLong(KEY_QUARTERLY, cfg.quarterlyPriceUgx)
      .putLong(KEY_LIFETIME, cfg.lifetimePriceUgx)
      .putBoolean(KEY_MULTI_COUNTRY, cfg.multiCountryEnabled)
      .putString(KEY_ENABLED_COUNTRIES, enabledJson)
      .putString(KEY_COUNTRY_CONFIGS, encodeCountryConfigsJson(cfg.countryConfigs))
      .apply()
  }
}
