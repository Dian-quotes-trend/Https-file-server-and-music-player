package com.example.lanfilebox

import android.content.Context
import android.os.Build
import android.util.Log
import com.example.BuildConfig
import java.io.PrintWriter
import java.io.StringWriter
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

data class TelemetrySnapshot(
  val optIn: Boolean = false,
  val installId: String = "",
  val webhookConfigured: Boolean = false,
  val totalOpens: Long = 0L,
  val opensLast7Days: Int = 0,
  val activeDaysLast7Days: Int = 0,
  val serverStarts: Long = 0L,
  val lastActiveDate: String = "",
  val lastSentAtMs: Long = 0L,
  val lastStatus: String = "Off (opt-in disabled)",
  val queuedReportsCount: Int = 0,
  val hasPendingCrash: Boolean = false,
  val pendingCrashSummary: String = "",
  val deviceName: String = "",
  val countryLabel: String = "",
  val timezone: String = "",
)

data class ReportDispatchResult(
  val ok: Boolean,
  val uploaded: Boolean,
  val queued: Boolean,
  val endpointConfigured: Boolean,
  val statusMessage: String,
)

data class DailyActivityPoint(
  val dateLabel: String,
  val shortDayLabel: String,
  val opensCount: Int,
)

data class LocalBugReportRecord(
  val reportId: String,
  val category: String,
  val summary: String,
  val status: String,
  val createdAtMs: Long,
  val hasCrashTrace: Boolean = false,
)

object TelemetryAndReportManager {
  private const val TAG = "TelemetryReport"
  private const val PREFS_NAME = "lan_filebox_telemetry"
  private const val KEY_OPT_IN = "telemetry_opt_in"
  private const val KEY_INSTALL_ID = "install_id"
  private const val KEY_TOTAL_OPENS = "total_opens"
  private const val KEY_SERVER_STARTS = "server_starts"
  private const val KEY_OPEN_TIMESTAMPS = "open_timestamps_json"
  private const val KEY_LAST_ACTIVE_DATE = "last_active_date"
  private const val KEY_LAST_SENT_AT_MS = "last_sent_at_ms"
  private const val KEY_LAST_STATUS = "last_status"
  private const val KEY_PENDING_REPORTS = "pending_reports_json"
  private const val KEY_PENDING_CRASH = "pending_crash_trace"
  private const val KEY_REPORT_HISTORY = "local_report_history_json"

  private const val SEVEN_DAYS_MS = 7L * 24L * 60L * 60L * 1000L
  private const val ONE_DAY_MS = 24L * 60L * 60L * 1000L
  private const val HEARTBEAT_INTERVAL_MS = 24L * 60L * 60L * 1000L
  private const val OPEN_DEBOUNCE_MS = 10_000L
  private const val MAX_OPEN_TIMESTAMPS = 200
  private const val MAX_PENDING_REPORTS = 10
  private const val MAX_REPORT_HISTORY = 20
  private const val MAX_CRASH_TRACE_CHARS = 3_000
  private const val MAX_DESCRIPTION_CHARS = 2_000
  private const val CONNECT_TIMEOUT_MS = 8_000
  private const val READ_TIMEOUT_MS = 12_000

  val BUG_CATEGORIES = listOf(
    "Crash / Error",
    "USB / SD Drive",
    "Web UI",
    "AI Assistant",
    "Audio / Controls",
    "Other",
  )

  private val PATH_SCRUB_REGEX = Regex("(?:/storage/[^\\s:;,)\"']+|/mnt/[^\\s:;,)\"']+|/data/user/[^\\s:;,)\"']+)")
  private val SECRET_SCRUB_REGEX = Regex("(?i)(token|pin|password|secret|authorization|cookie)\\s*[:=]\\s*[^\\s,;]+")

  private val lock = Any()
  @Volatile private var lastOpenRecordedAtMs = 0L
  @Volatile private var crashHandlerInstalled = false
  @Volatile internal var testWebhookUrlOverride: String? = null
  @Volatile internal var testTransport: ((url: String, jsonBody: String) -> Pair<Int, String>)? = null

  private val _state = MutableStateFlow(TelemetrySnapshot())
  val state: StateFlow<TelemetrySnapshot> = _state.asStateFlow()

  private fun prefs(context: Context) =
    context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

  fun resolvedWebhookUrl(): String {
    val raw = (testWebhookUrlOverride ?: BuildConfig.REPORT_WEBHOOK_URL).trim()
    return if (raw.startsWith("https://", ignoreCase = true)) raw else ""
  }

  fun isWebhookConfigured(): Boolean = resolvedWebhookUrl().isNotEmpty()

  fun installCrashHandler(context: Context) {
    if (crashHandlerInstalled) return
    val appCtx = context.applicationContext
    synchronized(lock) {
      if (crashHandlerInstalled) return
      crashHandlerInstalled = true
      val previous = Thread.getDefaultUncaughtExceptionHandler()
      Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
        runCatching {
          val sw = StringWriter()
          throwable.printStackTrace(PrintWriter(sw))
          val raw = "Thread: ${thread.name}\n${sw}"
          val sanitized = sanitizeCrashTrace(raw)
          prefs(appCtx).edit().putString(KEY_PENDING_CRASH, sanitized).commit()
        }
        previous?.uncaughtException(thread, throwable)
      }
    }
  }

  fun sanitizeCrashTrace(raw: String): String {
    return raw
      .replace(PATH_SCRUB_REGEX, "[redacted-path]")
      .replace(SECRET_SCRUB_REGEX, "$1=[redacted]")
      .trim()
      .take(MAX_CRASH_TRACE_CHARS)
  }

  fun getSnapshot(context: Context, nowMs: Long = System.currentTimeMillis()): TelemetrySnapshot {
    val p = prefs(context)
    val optIn = p.getBoolean(KEY_OPT_IN, false)
    val installId = ensureInstallId(context)
    val configured = isWebhookConfigured()
    val totalOpens = p.getLong(KEY_TOTAL_OPENS, 0L)
    val serverStarts = p.getLong(KEY_SERVER_STARTS, 0L)
    val timestamps = readOpenTimestamps(p)
    val (opens7d, days7d) = computeRolling7DayStats(timestamps, nowMs)
    val lastActive = p.getString(KEY_LAST_ACTIVE_DATE, "").orEmpty()
    val lastSentAt = p.getLong(KEY_LAST_SENT_AT_MS, 0L)
    val savedStatus = p.getString(KEY_LAST_STATUS, "").orEmpty()
    val status =
      when {
        !optIn -> "Off (opt-in disabled)"
        !configured -> "Endpoint not set (local counters only)"
        savedStatus.isNotBlank() -> savedStatus
        else -> "Ready to sync daily"
      }
    val crash = p.getString(KEY_PENDING_CRASH, "").orEmpty()
    val queuedCount = readPendingReports(p).length()
    val locale = Locale.getDefault()
    val countryName = locale.displayCountry.ifBlank { locale.country.ifBlank { "Unknown" } }
    val countryCode = locale.country.ifBlank { "UN" }
    val snap =
      TelemetrySnapshot(
        optIn = optIn,
        installId = installId,
        webhookConfigured = configured,
        totalOpens = totalOpens,
        opensLast7Days = opens7d,
        activeDaysLast7Days = days7d,
        serverStarts = serverStarts,
        lastActiveDate = lastActive,
        lastSentAtMs = lastSentAt,
        lastStatus = status,
        queuedReportsCount = queuedCount,
        hasPendingCrash = crash.isNotBlank(),
        pendingCrashSummary = crash,
        deviceName = buildDeviceDisplayName(),
        countryLabel = "$countryName ($countryCode)",
        timezone = TimeZone.getDefault().id,
      )
    _state.value = snap
    return snap
  }

  fun setOptIn(context: Context, enabled: Boolean, nowMs: Long = System.currentTimeMillis()): TelemetrySnapshot {
    val p = prefs(context)
    val status =
      when {
        !enabled -> "Off (opt-in disabled)"
        !isWebhookConfigured() -> "Endpoint not set (local counters only)"
        else -> "Ready to sync daily"
      }
    p.edit()
      .putBoolean(KEY_OPT_IN, enabled)
      .putString(KEY_LAST_STATUS, status)
      .apply()
    return getSnapshot(context, nowMs)
  }

  fun resetInstallId(context: Context, nowMs: Long = System.currentTimeMillis()): TelemetrySnapshot {
    val nextId = UUID.randomUUID().toString()
    prefs(context).edit()
      .putString(KEY_INSTALL_ID, nextId)
      .putLong(KEY_LAST_SENT_AT_MS, 0L)
      .apply()
    return getSnapshot(context, nowMs)
  }

  fun clearPendingCrash(context: Context, nowMs: Long = System.currentTimeMillis()): TelemetrySnapshot {
    prefs(context).edit().remove(KEY_PENDING_CRASH).apply()
    return getSnapshot(context, nowMs)
  }

  fun recordAppOpen(
    context: Context,
    nowMs: Long = System.currentTimeMillis(),
    ignoreDebounce: Boolean = false,
  ): TelemetrySnapshot {
    if (!ignoreDebounce && (nowMs - lastOpenRecordedAtMs) in 0L..OPEN_DEBOUNCE_MS) {
      return getSnapshot(context, nowMs)
    }
    lastOpenRecordedAtMs = nowMs
    val p = prefs(context)
    val nextTotal = p.getLong(KEY_TOTAL_OPENS, 0L) + 1L
    val timestamps = readOpenTimestamps(p).toMutableList()
    timestamps.add(nowMs)
    val trimmed = timestamps.takeLast(MAX_OPEN_TIMESTAMPS)
    val dateLabel = formatDateOnly(nowMs)
    p.edit()
      .putLong(KEY_TOTAL_OPENS, nextTotal)
      .putString(KEY_OPEN_TIMESTAMPS, JSONArray(trimmed).toString())
      .putString(KEY_LAST_ACTIVE_DATE, dateLabel)
      .apply()
    return getSnapshot(context, nowMs)
  }

  fun recordServerStart(context: Context, nowMs: Long = System.currentTimeMillis()): TelemetrySnapshot {
    val p = prefs(context)
    val nextStarts = p.getLong(KEY_SERVER_STARTS, 0L) + 1L
    p.edit()
      .putLong(KEY_SERVER_STARTS, nextStarts)
      .putString(KEY_LAST_ACTIVE_DATE, formatDateOnly(nowMs))
      .apply()
    return getSnapshot(context, nowMs)
  }

  fun shouldSendHeartbeat(context: Context, nowMs: Long = System.currentTimeMillis()): Boolean {
    val p = prefs(context)
    if (!p.getBoolean(KEY_OPT_IN, false)) return false
    if (!isWebhookConfigured()) return false
    val lastSent = p.getLong(KEY_LAST_SENT_AT_MS, 0L)
    if (lastSent <= 0L) return true
    return (nowMs - lastSent) >= HEARTBEAT_INTERVAL_MS
  }

  fun buildDeviceDisplayName(): String {
    val manufacturer = Build.MANUFACTURER.orEmpty().trim()
    val model = Build.MODEL.orEmpty().trim()
    if (manufacturer.isEmpty()) return model.ifEmpty { "Android Device" }
    if (model.startsWith(manufacturer, ignoreCase = true)) return model
    val cap = manufacturer.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.US) else it.toString() }
    return "$cap $model".trim()
  }

  /**
   * Builds a safe, non-GPS device snapshot using only OS build info, app version,
   * Android locale/country, timezone, and local usage frequency counters.
   */
  fun buildDeviceSnapshotJson(context: Context, nowMs: Long = System.currentTimeMillis()): JSONObject {
    val snap = getSnapshot(context, nowMs)
    val locale = Locale.getDefault()
    return JSONObject()
      .put("installId", snap.installId)
      .put("appName", DeveloperInfo.APP_NAME)
      .put("appVersion", BuildConfig.VERSION_NAME)
      .put("versionCode", BuildConfig.VERSION_CODE)
      .put("deviceManufacturer", Build.MANUFACTURER.orEmpty())
      .put("deviceModel", Build.MODEL.orEmpty())
      .put("deviceName", snap.deviceName)
      .put("androidVersion", Build.VERSION.RELEASE.orEmpty())
      .put("apiLevel", Build.VERSION.SDK_INT)
      .put("countryCode", locale.country.ifBlank { "UN" })
      .put("countryName", locale.displayCountry.ifBlank { "Unknown" })
      .put("locale", locale.toLanguageTag())
      .put("timezone", TimeZone.getDefault().id)
      .put("totalOpens", snap.totalOpens)
      .put("opensLast7Days", snap.opensLast7Days)
      .put("activeDaysLast7Days", snap.activeDaysLast7Days)
      .put("serverStarts", snap.serverStarts)
      .put("lastActiveDate", snap.lastActiveDate)
  }

  fun buildTelemetryPayloadJson(context: Context, nowMs: Long = System.currentTimeMillis()): JSONObject {
    return buildDeviceSnapshotJson(context, nowMs)
      .put("type", "telemetry")
      .put("timestampIso", formatIsoUtc(nowMs))
  }

  fun buildBugReportPayloadJson(
    context: Context,
    category: String,
    description: String,
    includeDeviceInfo: Boolean,
    crashTrace: String? = null,
    source: String = "android",
    nowMs: Long = System.currentTimeMillis(),
  ): JSONObject {
    val snap = getSnapshot(context, nowMs)
    val cleanCategory = category.trim().ifBlank { "Other" }.take(60)
    val cleanDesc = description.trim().take(MAX_DESCRIPTION_CHARS)
    val obj = JSONObject()
      .put("type", "bug_report")
      .put("reportId", UUID.randomUUID().toString().take(8))
      .put("installId", snap.installId)
      .put("appName", DeveloperInfo.APP_NAME)
      .put("appVersion", BuildConfig.VERSION_NAME)
      .put("versionCode", BuildConfig.VERSION_CODE)
      .put("category", cleanCategory)
      .put("description", cleanDesc)
      .put("includeDeviceInfo", includeDeviceInfo)
      .put("source", source)
      .put("timestampIso", formatIsoUtc(nowMs))
    if (includeDeviceInfo) {
      obj.put("deviceSnapshot", buildDeviceSnapshotJson(context, nowMs))
    }
    if (!crashTrace.isNullOrBlank()) {
      obj.put("crashTrace", sanitizeCrashTrace(crashTrace))
    }
    return obj
  }

  fun syncTelemetryIfDue(
    context: Context,
    force: Boolean = false,
    nowMs: Long = System.currentTimeMillis(),
  ): ReportDispatchResult {
    val p = prefs(context)
    if (!p.getBoolean(KEY_OPT_IN, false)) {
      val msg = "Usage sharing is turned off."
      return ReportDispatchResult(ok = false, uploaded = false, queued = false, endpointConfigured = isWebhookConfigured(), statusMessage = msg)
    }
    val url = resolvedWebhookUrl()
    if (url.isEmpty()) {
      val msg = "Drive webhook URL is not configured in this build yet."
      p.edit().putString(KEY_LAST_STATUS, msg).apply()
      getSnapshot(context, nowMs)
      return ReportDispatchResult(ok = false, uploaded = false, queued = false, endpointConfigured = false, statusMessage = msg)
    }
    if (!force && !shouldSendHeartbeat(context, nowMs)) {
      return ReportDispatchResult(ok = true, uploaded = false, queued = false, endpointConfigured = true, statusMessage = "Already synced within the last 24 hours.")
    }

    // Flush any queued bug reports first while we have a configured endpoint.
    flushQueuedReports(context)

    val payload = buildTelemetryPayloadJson(context, nowMs)
    val (code, body) = postJson(url, payload.toString())
    val success = isWebhookSuccess(code, body)
    return if (success) {
      val stamp = SimpleDateFormat("MMM dd HH:mm", Locale.US).format(Date(nowMs))
      val msg = "Synced $stamp"
      p.edit()
        .putLong(KEY_LAST_SENT_AT_MS, nowMs)
        .putString(KEY_LAST_STATUS, msg)
        .apply()
      getSnapshot(context, nowMs)
      ReportDispatchResult(ok = true, uploaded = true, queued = false, endpointConfigured = true, statusMessage = msg)
    } else {
      val msg = if (code <= 0) "Offline — will retry later" else "Sync failed (HTTP $code)"
      p.edit().putString(KEY_LAST_STATUS, msg).apply()
      getSnapshot(context, nowMs)
      ReportDispatchResult(ok = false, uploaded = false, queued = false, endpointConfigured = true, statusMessage = msg)
    }
  }

  fun submitBugReport(
    context: Context,
    category: String,
    description: String,
    includeDeviceInfo: Boolean = true,
    includePendingCrash: Boolean = false,
    source: String = "android",
    nowMs: Long = System.currentTimeMillis(),
  ): ReportDispatchResult {
    val cleanDesc = description.trim()
    if (cleanDesc.isEmpty()) {
      return ReportDispatchResult(
        ok = false,
        uploaded = false,
        queued = false,
        endpointConfigured = isWebhookConfigured(),
        statusMessage = "Please describe the bug or issue before sending.",
      )
    }
    val p = prefs(context)
    val crashTrace = if (includePendingCrash) p.getString(KEY_PENDING_CRASH, null) else null
    val payload = buildBugReportPayloadJson(
      context = context,
      category = category,
      description = cleanDesc,
      includeDeviceInfo = includeDeviceInfo,
      crashTrace = crashTrace,
      source = source,
      nowMs = nowMs,
    )
    val url = resolvedWebhookUrl()
    if (url.isEmpty()) {
      return ReportDispatchResult(
        ok = false,
        uploaded = false,
        queued = false,
        endpointConfigured = false,
        statusMessage = "Drive webhook URL is not configured in this build yet. Send via Email or WhatsApp below.",
      )
    }

    val (code, body) = postJson(url, payload.toString())
    return if (isWebhookSuccess(code, body)) {
      appendReportHistory(
        p = p,
        record =
          LocalBugReportRecord(
            reportId = payload.optString("reportId", UUID.randomUUID().toString().take(8)),
            category = category.trim().ifBlank { "Other" }.take(60),
            summary = cleanDesc.take(160),
            status = "Sent",
            createdAtMs = nowMs,
            hasCrashTrace = !crashTrace.isNullOrBlank(),
          ),
      )
      if (includePendingCrash) {
        p.edit().remove(KEY_PENDING_CRASH).apply()
      }
      getSnapshot(context, nowMs)
      ReportDispatchResult(
        ok = true,
        uploaded = true,
        queued = false,
        endpointConfigured = true,
        statusMessage = "Bug report sent to Dian Sybex Tech's Google Drive folder.",
      )
    } else {
      enqueueReport(p, payload)
      appendReportHistory(
        p = p,
        record =
          LocalBugReportRecord(
            reportId = payload.optString("reportId", UUID.randomUUID().toString().take(8)),
            category = category.trim().ifBlank { "Other" }.take(60),
            summary = cleanDesc.take(160),
            status = "Queued",
            createdAtMs = nowMs,
            hasCrashTrace = !crashTrace.isNullOrBlank(),
          ),
      )
      if (includePendingCrash) {
        p.edit().remove(KEY_PENDING_CRASH).apply()
      }
      getSnapshot(context, nowMs)
      val reason = if (code <= 0) "Offline" else "HTTP $code"
      ReportDispatchResult(
        ok = true,
        uploaded = false,
        queued = true,
        endpointConfigured = true,
        statusMessage = "$reason — saved locally to retry, or send now via Email / WhatsApp.",
      )
    }
  }

  fun flushQueuedReports(context: Context): Int {
    val url = resolvedWebhookUrl()
    if (url.isEmpty()) return 0
    val p = prefs(context)
    val queued = readPendingReports(p)
    if (queued.length() == 0) return 0
    val remaining = JSONArray()
    var sentCount = 0
    for (i in 0 until queued.length()) {
      val item = queued.optJSONObject(i) ?: continue
      val (code, body) = postJson(url, item.toString())
      if (isWebhookSuccess(code, body)) {
        sentCount++
      } else {
        remaining.put(item)
      }
    }
    p.edit().putString(KEY_PENDING_REPORTS, remaining.toString()).apply()
    getSnapshot(context)
    return sentCount
  }

  fun buildReadableReportText(
    context: Context,
    category: String,
    description: String,
    includeDeviceInfo: Boolean,
    crashTrace: String? = null,
  ): String {
    return buildString {
      append("${DeveloperInfo.APP_NAME} Bug Report\n")
      append("Category: ").append(category.trim().ifBlank { "Other" }).append('\n')
      append("Description:\n").append(description.trim()).append('\n')
      if (includeDeviceInfo) {
        val snap = getSnapshot(context)
        append("\nDevice Summary:\n")
        append("- Device: ").append(snap.deviceName).append('\n')
        append("- Android: ").append(Build.VERSION.RELEASE.orEmpty()).append(" (API ").append(Build.VERSION.SDK_INT).append(")\n")
        append("- App: v").append(BuildConfig.VERSION_NAME).append(" (build ").append(BuildConfig.VERSION_CODE).append(")\n")
        append("- Country/Locale: ").append(snap.countryLabel).append(" / ").append(Locale.getDefault().toLanguageTag()).append('\n')
        append("- Usage: ").append(snap.totalOpens).append(" opens (").append(snap.opensLast7Days).append(" in last 7d), ").append(snap.serverStarts).append(" server starts\n")
      }
      if (!crashTrace.isNullOrBlank()) {
        append("\nSanitized Crash Trace:\n").append(sanitizeCrashTrace(crashTrace).take(1_200)).append('\n')
      }
    }
  }

  fun recordCloudBugReport(
    context: Context,
    reportId: String,
    category: String,
    description: String,
    hasCrashTrace: Boolean,
    nowMs: Long = System.currentTimeMillis(),
  ) {
    appendReportHistory(
      p = prefs(context),
      record =
        LocalBugReportRecord(
          reportId = reportId.ifBlank { UUID.randomUUID().toString().take(8) },
          category = category.trim().ifBlank { "Other" }.take(60),
          summary = description.trim().take(160),
          status = "Cloud Bucket",
          createdAtMs = nowMs,
          hasCrashTrace = hasCrashTrace,
        ),
    )
  }

  fun getLocalReportHistory(context: Context): List<LocalBugReportRecord> {
    val raw = prefs(context).getString(KEY_REPORT_HISTORY, "[]").orEmpty()
    val list = ArrayList<LocalBugReportRecord>()
    runCatching {
      val arr = JSONArray(raw)
      for (i in 0 until arr.length()) {
        val obj = arr.optJSONObject(i) ?: continue
        list.add(
          LocalBugReportRecord(
            reportId = obj.optString("reportId", ""),
            category = obj.optString("category", "Other"),
            summary = obj.optString("summary", ""),
            status = obj.optString("status", "Logged"),
            createdAtMs = obj.optLong("createdAtMs", 0L),
            hasCrashTrace = obj.optBoolean("hasCrashTrace", false),
          ),
        )
      }
    }
    return list.sortedByDescending { it.createdAtMs }
  }

  fun getLast7DaysActivity(
    context: Context,
    nowMs: Long = System.currentTimeMillis(),
  ): List<DailyActivityPoint> {
    val timestamps = readOpenTimestamps(prefs(context))
    val dateFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    val shortFmt = SimpleDateFormat("EEE", Locale.US)
    val countsByDate = HashMap<String, Int>()
    for (ts in timestamps) {
      val key = dateFmt.format(Date(ts))
      countsByDate[key] = (countsByDate[key] ?: 0) + 1
    }
    val points = ArrayList<DailyActivityPoint>(7)
    for (daysAgo in 6 downTo 0) {
      val dayMs = nowMs - (daysAgo.toLong() * ONE_DAY_MS)
      val d = Date(dayMs)
      val dateKey = dateFmt.format(d)
      points.add(
        DailyActivityPoint(
          dateLabel = dateKey,
          shortDayLabel = shortFmt.format(d),
          opensCount = countsByDate[dateKey] ?: 0,
        ),
      )
    }
    return points
  }

  fun buildDiagnosticsExportJson(
    context: Context,
    serverStatus: String,
    port: Int,
    httpsActive: Boolean,
    privacySummaryText: String = "",
    nowMs: Long = System.currentTimeMillis(),
  ): String {
    val snap = getSnapshot(context, nowMs)
    val activity = getLast7DaysActivity(context, nowMs)
    val history = getLocalReportHistory(context)
    val root = JSONObject()
      .put("exportedAtIso", formatIsoUtc(nowMs))
      .put("deviceSnapshot", buildDeviceSnapshotJson(context, nowMs))
      .put(
        "runtime",
        JSONObject()
          .put("status", serverStatus)
          .put("port", port)
          .put("httpsActive", httpsActive)
          .put("telemetryOptIn", snap.optIn)
          .put("queuedReportsCount", snap.queuedReportsCount)
          .put("hasPendingCrash", snap.hasPendingCrash),
      )
    val daysArr = JSONArray()
    activity.forEach { pt ->
      daysArr.put(
        JSONObject()
          .put("date", pt.dateLabel)
          .put("day", pt.shortDayLabel)
          .put("opens", pt.opensCount),
      )
    }
    root.put("last7DaysActivity", daysArr)
    val histArr = JSONArray()
    history.forEach { r ->
      histArr.put(
        JSONObject()
          .put("reportId", r.reportId)
          .put("category", r.category)
          .put("status", r.status)
          .put("createdAtIso", formatIsoUtc(r.createdAtMs)),
      )
    }
    root.put("recentBugReports", histArr)
    if (snap.hasPendingCrash) {
      root.put("pendingCrashPreview", snap.pendingCrashSummary.take(800))
    }
    if (privacySummaryText.isNotBlank()) {
      root.put("privacyAuditPreview", sanitizeCrashTrace(privacySummaryText).take(1_500))
    }
    return root.toString(2)
  }

  private fun appendReportHistory(p: android.content.SharedPreferences, record: LocalBugReportRecord) {
    val raw = p.getString(KEY_REPORT_HISTORY, "[]").orEmpty()
    val arr = runCatching { JSONArray(raw) }.getOrDefault(JSONArray())
    val obj = JSONObject()
      .put("reportId", record.reportId)
      .put("category", record.category)
      .put("summary", record.summary)
      .put("status", record.status)
      .put("createdAtMs", record.createdAtMs)
      .put("hasCrashTrace", record.hasCrashTrace)
    arr.put(obj)
    val trimmed = JSONArray()
    val start = (arr.length() - MAX_REPORT_HISTORY).coerceAtLeast(0)
    for (i in start until arr.length()) {
      arr.optJSONObject(i)?.let { trimmed.put(it) }
    }
    p.edit().putString(KEY_REPORT_HISTORY, trimmed.toString()).apply()
  }

  internal fun computeRolling7DayStats(timestampsMs: List<Long>, nowMs: Long): Pair<Int, Int> {
    val cutoff = nowMs - SEVEN_DAYS_MS
    val dateFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    val recentDays = HashSet<String>()
    var recentCount = 0
    for (ts in timestampsMs) {
      if (ts in cutoff..nowMs) {
        recentCount++
        recentDays.add(dateFmt.format(Date(ts)))
      }
    }
    return recentCount to recentDays.size
  }

  internal fun isWebhookSuccess(code: Int, body: String): Boolean {
    if (code !in 200..299) return false
    val trimmed = body.trim()
    if (trimmed.startsWith("{")) {
      return runCatching { JSONObject(trimmed).optBoolean("ok", true) }.getOrDefault(false)
    }
    // Google Apps Script returns HTML error pages on script exceptions with HTTP 200.
    if (trimmed.contains("<!DOCTYPE", ignoreCase = true) || trimmed.contains("<html", ignoreCase = true)) {
      return false
    }
    return true
  }

  private fun postJson(urlStr: String, jsonBody: String): Pair<Int, String> {
    testTransport?.let { return it.invoke(urlStr, jsonBody) }
    var conn: HttpURLConnection? = null
    return try {
      conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
        requestMethod = "POST"
        connectTimeout = CONNECT_TIMEOUT_MS
        readTimeout = READ_TIMEOUT_MS
        doOutput = true
        instanceFollowRedirects = true
        setRequestProperty("Content-Type", "application/json; charset=utf-8")
        setRequestProperty("Accept", "application/json")
      }
      val bytes = jsonBody.toByteArray(StandardCharsets.UTF_8)
      conn.outputStream.use { it.write(bytes) }
      val code = conn.responseCode
      val stream = if (code in 200..399) conn.inputStream else conn.errorStream
      val text = stream?.bufferedReader(StandardCharsets.UTF_8)?.use { it.readText() }.orEmpty()
      code to text
    } catch (e: Exception) {
      Log.w(TAG, "Webhook dispatch failed", e)
      -1 to (e.localizedMessage ?: "Network error")
    } finally {
      runCatching { conn?.disconnect() }
    }
  }

  private fun ensureInstallId(context: Context): String {
    val p = prefs(context)
    val existing = p.getString(KEY_INSTALL_ID, null)
    if (!existing.isNullOrBlank()) return existing
    val created = UUID.randomUUID().toString()
    p.edit().putString(KEY_INSTALL_ID, created).apply()
    return created
  }

  private fun readOpenTimestamps(p: android.content.SharedPreferences): List<Long> {
    val raw = p.getString(KEY_OPEN_TIMESTAMPS, "[]").orEmpty()
    val result = ArrayList<Long>()
    runCatching {
      val arr = JSONArray(raw)
      for (i in 0 until arr.length()) {
        val v = arr.optLong(i, 0L)
        if (v > 0L) result.add(v)
      }
    }
    return result
  }

  private fun readPendingReports(p: android.content.SharedPreferences): JSONArray {
    return runCatching { JSONArray(p.getString(KEY_PENDING_REPORTS, "[]").orEmpty()) }
      .getOrDefault(JSONArray())
  }

  private fun enqueueReport(p: android.content.SharedPreferences, payload: JSONObject) {
    val arr = readPendingReports(p)
    arr.put(payload)
    val trimmed = JSONArray()
    val start = (arr.length() - MAX_PENDING_REPORTS).coerceAtLeast(0)
    for (i in start until arr.length()) {
      arr.optJSONObject(i)?.let { trimmed.put(it) }
    }
    p.edit().putString(KEY_PENDING_REPORTS, trimmed.toString()).apply()
  }

  private fun formatDateOnly(nowMs: Long): String {
    return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(nowMs))
  }

  private fun formatIsoUtc(nowMs: Long): String {
    val fmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
    fmt.timeZone = TimeZone.getTimeZone("UTC")
    return fmt.format(Date(nowMs))
  }

  internal fun resetForTest(context: Context) {
    testWebhookUrlOverride = null
    testTransport = null
    lastOpenRecordedAtMs = 0L
    prefs(context).edit().clear().commit()
    _state.value = TelemetrySnapshot()
  }
}
