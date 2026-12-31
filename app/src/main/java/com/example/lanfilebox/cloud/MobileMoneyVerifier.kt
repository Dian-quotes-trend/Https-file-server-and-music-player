package com.example.lanfilebox.cloud

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import android.util.Log
import com.example.configureAppCheck
import com.example.ensureFirebaseAppInitialized
import com.example.isAppCheckInstalled
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import java.io.ByteArrayOutputStream
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

data class ExtractedReceipt(
  val isValidReceipt: Boolean = false,
  val network: String = "",
  val recipientName: String = "",
  val recipientPhone: String = "",
  val amountUgx: Long = 0L,
  val currency: String = "UGX",
  val transactionId: String = "",
  val receiptDate: String = "",
  val confidenceScore: Double = 0.0,
  val aiSummary: String = "",
)

enum class ReceiptDecisionStatus {
  AUTO_APPROVE,
  PENDING_ADMIN_REVIEW,
  DUPLICATE,
  REJECT,
}

data class ReceiptDecision(
  val status: ReceiptDecisionStatus,
  val reason: String,
  val normalizedTxId: String,
  val normalizedPhone: String,
)

data class PreparedReceiptImages(
  val analysisBitmap: Bitmap,
  val thumbnailBase64: String?,
)

/**
 * Pure-Kotlin Uganda Mobile Money receipt verification rules (easy to unit test on JVM).
 */
object MobileMoneyReceiptRules {
  const val HIGH_CONFIDENCE_THRESHOLD = 0.85
  const val REVIEW_CONFIDENCE_THRESHOLD = 0.40
  const val EXPECTED_LOCAL_PHONE = "0754851585"
  const val EXPECTED_CORE_9_DIGITS = "754851585"

  fun normalizeUgPhoneDigits(raw: String?): String =
    normalizePhoneForCountry(raw, SupportedBillingCountry.UG)

  fun normalizePhoneForCountry(
    raw: String?,
    country: SupportedBillingCountry = SupportedBillingCountry.UG,
  ): String {
    val digits = raw.orEmpty().filter { it.isDigit() }
    val prefix = country.dialPrefix
    if (prefix.isNotEmpty()) {
      return when {
        digits.length == 12 && digits.startsWith(prefix) -> "0${digits.substring(prefix.length)}"
        digits.length == 13 && digits.startsWith("0$prefix") -> "0${digits.substring(prefix.length + 1)}"
        digits.length == 9 && (digits.startsWith("7") || digits.startsWith("1") || digits.startsWith("8") || digits.startsWith("9") || digits.startsWith("2") || digits.startsWith("5")) ->
          "0$digits"
        digits.length == 10 && country == SupportedBillingCountry.NG && (digits.startsWith("7") || digits.startsWith("8") || digits.startsWith("9")) ->
          "0$digits"
        else -> digits
      }
    }
    return digits
  }

  fun isMatchingRecipientPhone(
    rawPhone: String?,
    expectedPhone: String = EXPECTED_LOCAL_PHONE,
    country: SupportedBillingCountry = SupportedBillingCountry.UG,
  ): Boolean {
    val normalized = normalizePhoneForCountry(rawPhone, country)
    val expNorm = normalizePhoneForCountry(expectedPhone, country)
    val expCore = if (expNorm.length >= 9) expNorm.takeLast(9) else expNorm
    if (normalized.isEmpty() || expCore.isEmpty()) return false
    return normalized == expNorm || normalized.endsWith(expCore)
  }

  fun isMatchingRecipientName(
    rawName: String?,
    expectedName: String = MobileMoneyConfig.RECIPIENT_NAME,
  ): Boolean {
    val tokens = rawName.orEmpty().lowercase(Locale.US).split(Regex("[^a-z]+")).filter { it.isNotBlank() }
    val expTokens = expectedName.lowercase(Locale.US).split(Regex("[^a-z]+")).filter { it.length >= 2 }
    if (tokens.isEmpty() || expTokens.isEmpty()) return false
    return expTokens.all { exp ->
      val prefix = if (exp.length >= 5) exp.take(exp.length - 1) else exp
      tokens.any { it == exp || it.startsWith(prefix) }
    }
  }

  fun isPartialRecipientName(
    rawName: String?,
    expectedName: String = MobileMoneyConfig.RECIPIENT_NAME,
  ): Boolean {
    val lower = rawName.orEmpty().lowercase(Locale.US)
    val expTokens = expectedName.lowercase(Locale.US).split(Regex("[^a-z]+")).filter { it.length >= 3 }
    return expTokens.any { it in lower }
  }

  fun isUgxCurrency(rawCurrency: String?): Boolean {
    val c = rawCurrency.orEmpty().trim().uppercase(Locale.US)
    return c.isEmpty() || c == "UGX" || c == "USH" || c == "UGSHS" || c == "UGSH" || "UGX" in c || "SHS" in c
  }

  fun isMatchingCountryCurrency(
    rawCurrency: String?,
    country: SupportedBillingCountry = SupportedBillingCountry.UG,
  ): Boolean {
    if (country == SupportedBillingCountry.UG) return isUgxCurrency(rawCurrency)
    val c = rawCurrency.orEmpty().trim().uppercase(Locale.US)
    if (c.isEmpty()) return true
    if (country.acceptedCurrencyTokens.any { it == c || it in c }) return true
    // Cross-border mobile remittances often show UGX at recipient settlement
    return isUgxCurrency(c)
  }

  fun normalizeTransactionId(rawTxId: String?): String {
    return rawTxId
      .orEmpty()
      .trim()
      .uppercase(Locale.US)
      .replace(Regex("[^A-Z0-9_\\-]"), "")
      .take(64)
  }

  fun evaluateDecision(
    extracted: ExtractedReceipt,
    plan: SubscriptionPlan,
    alreadyUsedTransaction: Boolean,
    billingConfig: BillingConfig = BillingConfig.DEFAULT,
    country: SupportedBillingCountry = SupportedBillingCountry.UG,
  ): ReceiptDecision {
    val effectiveBilling = billingConfig.forCountry(country)
    val expectedAmount = billingConfig.localAmountFor(plan, country)
    val expectedLabel = billingConfig.localPriceLabelFor(plan, country)
    val normTx = normalizeTransactionId(extracted.transactionId)
    val normPhone = normalizePhoneForCountry(extracted.recipientPhone, country)
    val phoneOk = isMatchingRecipientPhone(extracted.recipientPhone, effectiveBilling.recipientPhone, country)
    val nameOk = isMatchingRecipientName(extracted.recipientName, effectiveBilling.recipientName)
    val namePartial = isPartialRecipientName(extracted.recipientName, effectiveBilling.recipientName)
    val currencyOk = isMatchingCountryCurrency(extracted.currency, country)
    val paidUgxIfUgx =
      country != SupportedBillingCountry.UG && isUgxCurrency(extracted.currency) && !country.acceptedCurrencyTokens.any {
        it in extracted.currency.uppercase(Locale.US)
      }
    val expectedCompare = if (paidUgxIfUgx) billingConfig.amountFor(plan) else expectedAmount
    val amountOk = extracted.amountUgx >= expectedCompare && expectedCompare > 0L
    val amountClose = extracted.amountUgx > 0L && extracted.amountUgx >= (expectedCompare * 0.85).toLong()
    val confidence = extracted.confidenceScore.coerceIn(0.0, 1.0)

    if (!extracted.isValidReceipt) {
      return ReceiptDecision(
        status = ReceiptDecisionStatus.REJECT,
        reason = "This image does not look like a ${country.providersSummary} receipt.",
        normalizedTxId = normTx,
        normalizedPhone = normPhone,
      )
    }

    if (alreadyUsedTransaction && normTx.isNotEmpty()) {
      return ReceiptDecision(
        status = ReceiptDecisionStatus.DUPLICATE,
        reason = "Transaction ID $normTx has already been used for a subscription.",
        normalizedTxId = normTx,
        normalizedPhone = normPhone,
      )
    }

    if (!currencyOk) {
      return ReceiptDecision(
        status = ReceiptDecisionStatus.REJECT,
        reason = "Expected ${country.currency} or UGX receipt for ${country.displayName}, got '${extracted.currency}'.",
        normalizedTxId = normTx,
        normalizedPhone = normPhone,
      )
    }

    // Strict high-confidence auto-approval gate
    if (
      phoneOk &&
      nameOk &&
      amountOk &&
      normTx.length >= 5 &&
      confidence >= HIGH_CONFIDENCE_THRESHOLD
    ) {
      val displayCur = extracted.currency.ifBlank { country.currency }
      return ReceiptDecision(
        status = ReceiptDecisionStatus.AUTO_APPROVE,
        reason = "Verified $displayCur ${"%,d".format(Locale.US, extracted.amountUgx)} to ${effectiveBilling.recipientName} (${effectiveBilling.recipientPhone}).",
        normalizedTxId = normTx,
        normalizedPhone = normPhone,
      )
    }

    // Clear wrong recipient / wildly wrong amount -> reject directly
    if (!phoneOk && normPhone.isNotEmpty() && !nameOk && !namePartial) {
      return ReceiptDecision(
        status = ReceiptDecisionStatus.REJECT,
        reason = "Recipient does not match ${effectiveBilling.recipientName} (${effectiveBilling.recipientPhone}).",
        normalizedTxId = normTx,
        normalizedPhone = normPhone,
      )
    }

    if (extracted.amountUgx > 0L && !amountClose && !amountOk) {
      val displayCur = extracted.currency.ifBlank { country.currency }
      return ReceiptDecision(
        status = ReceiptDecisionStatus.REJECT,
        reason = "Amount $displayCur ${"%,d".format(Locale.US, extracted.amountUgx)} is less than $expectedLabel required for ${plan.displayName}.",
        normalizedTxId = normTx,
        normalizedPhone = normPhone,
      )
    }

    // Unclear / partial / lower confidence -> queue for Admin manual review
    if (confidence >= REVIEW_CONFIDENCE_THRESHOLD || phoneOk || namePartial) {
      val detail = buildList {
        if (!phoneOk) add("phone needs check")
        if (!nameOk) add("name needs check")
        if (!amountOk) add("amount needs check")
        if (normTx.length < 5) add("TX ID missing/blurry")
        if (confidence < HIGH_CONFIDENCE_THRESHOLD) add("confidence ${(confidence * 100).toInt()}%")
      }.joinToString(", ").ifBlank { "manual confirmation needed" }

      return ReceiptDecision(
        status = ReceiptDecisionStatus.PENDING_ADMIN_REVIEW,
        reason = "Queued for admin verification ($detail).",
        normalizedTxId = normTx,
        normalizedPhone = normPhone,
      )
    }

    return ReceiptDecision(
      status = ReceiptDecisionStatus.REJECT,
      reason = "Screenshot is too unclear to verify. Please upload a clear full receipt showing recipient, amount, and Transaction ID.",
      normalizedTxId = normTx,
      normalizedPhone = normPhone,
    )
  }
}

/**
 * Verifies Uganda Mobile Money screenshots using keyless Firebase AI Logic (Gemini vision).
 */
object MobileMoneyVerifier {
  private const val TAG = "MobileMoneyVerify"
  private const val PRIMARY_MODEL = "gemini-4-hydrogen"
  private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
  private const val PRIMARY_TIMEOUT_MS = 25_000L
  private const val FALLBACK_TIMEOUT_MS = 35_000L

  private val TRANSIENT_HTTP_REGEX = Regex("\\b(?:429|503|504)\\b")
  private val NON_TRANSIENT_HTTP_REGEX = Regex("\\b(?:400|401|403)\\b")
  private val TRANSIENT_PHRASES = listOf(
    "unavailable", "overloaded", "high demand", "resource exhausted",
    "resource_exhausted", "quota", "rate limit", "too many requests", "deadline exceeded",
  )

  private val receiptSchema = Schema.obj(
    properties = mapOf(
      "isValidReceipt" to Schema.boolean(description = "True only if this image is a genuine Mobile Money or remittance payment confirmation screenshot/SMS receipt."),
      "network" to Schema.string(description = "Payment network name, e.g. MTN MoMo, Airtel Money, M-Pesa, Tigo Pesa, OPay, or Unknown."),
      "recipientName" to Schema.string(description = "Recipient full name shown on receipt. Empty if unreadable."),
      "recipientPhone" to Schema.string(description = "Recipient phone number shown on receipt. Empty if unreadable."),
      "amountUgx" to Schema.integer(description = "Principal sent amount in whole currency units (exclude transaction fees/tax). 0 if unreadable."),
      "currency" to Schema.string(description = "Currency code shown on receipt, e.g. UGX, KES, TZS, RWF, GHS, NGN, USD."),
      "transactionId" to Schema.string(description = "Unique transaction ID / TID / M-Pesa code / Reference ID shown on receipt. Empty if missing."),
      "receiptDate" to Schema.string(description = "Date/time shown on receipt. Empty if missing."),
      "confidenceScore" to Schema.double(description = "0.0 to 1.0 confidence that this is an authentic, clear, unaltered payment confirmation."),
      "aiSummary" to Schema.string(description = "One short plain-English summary of what is visible and any doubts."),
    ),
  )

  private val systemPrompt = """
    You are a strict payment verification analyst for LAN FileBox supporting Mobile Money and transfer receipts across Uganda (UGX), Kenya (KES/M-Pesa), Tanzania (TZS), Rwanda (RWF), Ghana (GHS), Nigeria (NGN), and international USD transfers.
    The user message supplies the expected country, currency, recipient name, phone number, and plan amount.
    Rules:
    - Extract EXACTLY what appears in the image; never guess missing digits or names.
    - Exclude transfer fees/taxes when reporting amountUgx (report the principal integer amount sent to recipient).
    - If the image is a random photo, meme, blank screen, pending/failed payment, or obvious edited/tampered screenshot, set isValidReceipt=false and confidenceScore below 0.3.
    - If text is blurry, cropped, or missing Transaction ID, lower confidenceScore accordingly (0.45-0.78).
    - Only return confidenceScore >= 0.85 for crisp, complete, successful payment confirmations.
  """.trimIndent()

  private fun modelConfig(level: ThinkingLevel) = generationConfig {
    responseMimeType = "application/json"
    responseSchema = receiptSchema
    maxOutputTokens = 4096
    thinkingConfig = thinkingConfig {
      thinkingLevel = level
    }
  }

  private val primaryModel by lazy {
    Firebase.ai.generativeModel(
      modelName = PRIMARY_MODEL,
      generationConfig = modelConfig(ThinkingLevel.LOW),
      systemInstruction = content { text(systemPrompt) },
    )
  }

  private val fallbackModel by lazy {
    Firebase.ai.generativeModel(
      modelName = FALLBACK_MODEL,
      generationConfig = modelConfig(ThinkingLevel.MINIMAL),
      systemInstruction = content { text(systemPrompt) },
    )
  }

  private fun isTransientFailure(e: Exception): Boolean {
    if (e is RequestTimeoutException || e is QuotaExceededException) return true
    if (e is ServerException) {
      val msg = e.message.orEmpty().lowercase(Locale.US)
      if ("app check" in msg || NON_TRANSIENT_HTTP_REGEX.containsMatchIn(msg)) return false
      return TRANSIENT_HTTP_REGEX.containsMatchIn(msg) || TRANSIENT_PHRASES.any { it in msg }
    }
    return false
  }

  private suspend fun <T> runWithFallback(block: suspend (GenerativeModel) -> T): T {
    try {
      return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
    } catch (e: TimeoutCancellationException) {
      currentCoroutineContext().ensureActive()
      Log.w(TAG, "Primary receipt verifier timed out; trying fallback", e)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      if (!isTransientFailure(e)) throw e
      Log.w(TAG, "Primary receipt verifier hit transient failure; trying fallback", e)
    }
    return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
  }

  fun prepareImagesFromUri(context: Context, uri: Uri): Result<PreparedReceiptImages> {
    return runCatching {
      val resolver = context.contentResolver
      val rawBytes = resolver.openInputStream(uri)?.use { it.readBytes() }
        ?: throw IllegalStateException("Could not open selected screenshot.")
      if (rawBytes.isEmpty()) throw IllegalStateException("Selected image is empty.")
      if (rawBytes.size > 15 * 1024 * 1024) {
        throw IllegalArgumentException("Screenshot is too large (max 15 MB).")
      }

      val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
      BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, bounds)
      val maxSourceDim = maxOf(bounds.outWidth, bounds.outHeight).coerceAtLeast(1)
      var sample = 1
      while (maxSourceDim / (sample * 2) >= 1024) {
        sample *= 2
      }
      val decoded = BitmapFactory.decodeByteArray(
        rawBytes,
        0,
        rawBytes.size,
        BitmapFactory.Options().apply { inSampleSize = sample },
      ) ?: throw IllegalStateException("Unsupported image format.")

      val analysisBitmap = scaleDownIfNeeded(decoded, maxDim = 1024)
      val thumbBitmap = scaleDownIfNeeded(analysisBitmap, maxDim = 420)
      val thumbB64 = compressToBoundedBase64(thumbBitmap, CloudLimits.MAX_RECEIPT_THUMB_BASE64_CHARS)
      PreparedReceiptImages(
        analysisBitmap = analysisBitmap,
        thumbnailBase64 = thumbB64,
      )
    }
  }

  private fun scaleDownIfNeeded(src: Bitmap, maxDim: Int): Bitmap {
    val maxSide = maxOf(src.width, src.height)
    if (maxSide <= maxDim) return src
    val ratio = maxDim.toFloat() / maxSide.toFloat()
    val w = (src.width * ratio).toInt().coerceAtLeast(1)
    val h = (src.height * ratio).toInt().coerceAtLeast(1)
    return Bitmap.createScaledBitmap(src, w, h, true)
  }

  private fun compressToBoundedBase64(bitmap: Bitmap, maxChars: Int): String? {
    var quality = 70
    while (quality >= 25) {
      val out = ByteArrayOutputStream()
      bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)
      val encoded = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
      if (encoded.length <= maxChars) return encoded
      quality -= 15
    }
    return null
  }

  suspend fun analyzeReceipt(
    context: Context,
    bitmap: Bitmap,
    plan: SubscriptionPlan,
    billingConfig: BillingConfig = BillingConfigManager.config.value,
    country: SupportedBillingCountry = SupportedBillingCountry.UG,
  ): Result<ExtractedReceipt> {
    return try {
      val appCtx = context.applicationContext
      if (!ensureFirebaseAppInitialized(appCtx)) {
        return Result.failure(IllegalStateException("Cloud verification service is not initialized yet."))
      }
      if (!isAppCheckInstalled()) {
        configureAppCheck(appCtx, null)
      }

      val effectiveBilling = billingConfig.forCountry(country)
      val coreDigits = billingConfig.coreDigits(country)
      val expectedAmount = billingConfig.localAmountFor(plan, country)
      val expectedLabel = billingConfig.localPriceLabelFor(plan, country)
      val dialHint =
        if (country.dialPrefix.isNotEmpty()) "${country.dialPrefix}$coreDigits or +${country.dialPrefix}$coreDigits or 0$coreDigits"
        else effectiveBilling.recipientPhone
      val prompt = content {
        image(bitmap)
        text(
          "Verify this ${country.displayName} (${country.providersSummary}) payment screenshot for plan '${plan.displayName}' expecting $expectedLabel ($expectedAmount ${country.currency}) sent to ${effectiveBilling.recipientName} (${effectiveBilling.recipientPhone}; may appear as $dialHint). Return structured JSON only.",
        )
      }

      val jsonText = runWithFallback { model ->
        val sb = StringBuilder()
        model.generateContentStream(prompt).collect { chunk ->
          sb.append(chunk.text.orEmpty())
        }
        sb.toString()
      }

      if (jsonText.isBlank()) {
        return Result.failure(IllegalStateException("AI returned an empty analysis. Please try again."))
      }

      val obj = JSONObject(jsonText)
      Result.success(
        ExtractedReceipt(
          isValidReceipt = obj.optBoolean("isValidReceipt", false),
          network = obj.optString("network", "").trim().take(48),
          recipientName = obj.optString("recipientName", "").trim().take(120),
          recipientPhone = obj.optString("recipientPhone", "").trim().take(32),
          amountUgx = obj.optLong("amountUgx", 0L).coerceAtLeast(0L),
          currency = obj.optString("currency", country.currency).trim().take(12),
          transactionId = obj.optString("transactionId", "").trim().take(64),
          receiptDate = obj.optString("receiptDate", "").trim().take(64),
          confidenceScore = obj.optDouble("confidenceScore", 0.0).coerceIn(0.0, 1.0),
          aiSummary = obj.optString("aiSummary", "").trim().take(400),
        ),
      )
    } catch (e: TimeoutCancellationException) {
      Log.e(TAG, "Receipt verification timed out", e)
      Result.failure(IllegalStateException("Verification timed out. Check your internet connection and try again."))
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.e(TAG, "Receipt verification failed", e)
      val msg = e.localizedMessage?.trim().orEmpty()
      val friendly =
        if ("app check" in msg.lowercase(Locale.US) || "403" in msg) {
          "AI verification rejected by App Check (HTTP 403). Please update or restart the app and retry."
        } else {
          msg.ifBlank { "Unable to verify screenshot right now. Please try again." }
        }
      Result.failure(IllegalStateException(friendly, e))
    }
  }
}
