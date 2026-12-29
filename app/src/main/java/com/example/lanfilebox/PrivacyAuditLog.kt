package com.example.lanfilebox

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

/**
 * Privacy-safe audit entry. Strictly excludes message contents, SMS bodies,
 * contact details, precise GPS coordinates, credentials, and session tokens.
 */
data class PrivacyAuditEntry(
  val id: String,
  val actionType: String,
  val actorRole: String,
  val timestampMs: Long,
  val result: String,
  val summary: String = "",
)

/**
 * Local bounded audit log and per-capability remote-access kill switches.
 * All remote capabilities default to enabled so existing behavior is preserved.
 */
object PrivacyAuditLog {
  private const val PREFS_NAME = "lan_filebox_privacy_audit"
  private const val KEY_ENTRIES = "audit_entries_json"
  private const val KEY_DISABLED_CAPS = "disabled_remote_capabilities"
  private const val MAX_ENTRIES = 60

  const val CAP_SMS = "sms"
  const val CAP_LOCATION = "location"
  const val CAP_NOTIFICATIONS = "notifications"
  const val CAP_PHONE = "phone"
  const val CAP_APPS = "apps"
  const val CAP_ACCESSIBILITY = "accessibility"
  const val CAP_BLUETOOTH = "bluetooth"
  const val CAP_DISPLAY = "display"

  val ALL_REMOTE_CAPABILITIES = listOf(
    CAP_SMS,
    CAP_LOCATION,
    CAP_NOTIFICATIONS,
    CAP_PHONE,
    CAP_APPS,
    CAP_ACCESSIBILITY,
    CAP_BLUETOOTH,
    CAP_DISPLAY,
  )

  private val SECRET_REGEX =
    Regex("(?i)(token|pin|password|secret|authorization|cookie|apikey)\\s*[:=]\\s*[^\\s,;]+")
  private val PHONE_REGEX = Regex("\\+?\\b\\d{7,15}\\b")
  private val COORD_REGEX = Regex("-?\\d{1,3}\\.\\d{4,}")

  private val lock = Any()
  private val _entries = MutableStateFlow<List<PrivacyAuditEntry>>(emptyList())
  val entries: StateFlow<List<PrivacyAuditEntry>> = _entries.asStateFlow()

  private val _disabledCapabilities = MutableStateFlow<Set<String>>(emptySet())
  val disabledCapabilities: StateFlow<Set<String>> = _disabledCapabilities.asStateFlow()

  @Volatile private var loaded = false

  private fun prefs(context: Context) =
    context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

  fun ensureLoaded(context: Context) {
    if (loaded) return
    synchronized(lock) {
      if (loaded) return
      val p = prefs(context)
      _entries.value = readEntriesLocked(p)
      _disabledCapabilities.value =
        p.getStringSet(KEY_DISABLED_CAPS, emptySet())?.toSet().orEmpty()
      loaded = true
    }
  }

  fun isCapabilityEnabled(context: Context, capabilityId: String): Boolean {
    ensureLoaded(context)
    return capabilityId !in _disabledCapabilities.value
  }

  fun setCapabilityEnabled(context: Context, capabilityId: String, enabled: Boolean) {
    ensureLoaded(context)
    synchronized(lock) {
      val next =
        if (enabled) _disabledCapabilities.value - capabilityId
        else _disabledCapabilities.value + capabilityId
      _disabledCapabilities.value = next
      prefs(context).edit().putStringSet(KEY_DISABLED_CAPS, next).apply()
    }
    record(
      context = context,
      actionType = "capability_toggle",
      actorRole = "local",
      result = if (enabled) "enabled" else "disabled",
      summary = capabilityId,
    )
  }

  fun record(
    context: Context,
    actionType: String,
    actorRole: String,
    result: String,
    summary: String = "",
    timestampMs: Long = System.currentTimeMillis(),
  ) {
    ensureLoaded(context)
    val cleanAction = sanitizeText(actionType, maxLen = 40).ifBlank { "unknown" }
    val cleanRole = sanitizeText(actorRole, maxLen = 20).ifBlank { "lan" }
    val cleanResult = sanitizeText(result, maxLen = 24).ifBlank { "unknown" }
    val cleanSummary = sanitizeText(summary, maxLen = 64)
    val entry =
      PrivacyAuditEntry(
        id = "${timestampMs}_${(System.nanoTime() and 0xFFFF)}",
        actionType = cleanAction,
        actorRole = cleanRole,
        timestampMs = timestampMs,
        result = cleanResult,
        summary = cleanSummary,
      )
    synchronized(lock) {
      val updated = (listOf(entry) + _entries.value).take(MAX_ENTRIES)
      _entries.value = updated
      writeEntriesLocked(prefs(context), updated)
    }
  }

  fun clearEntries(context: Context) {
    ensureLoaded(context)
    synchronized(lock) {
      _entries.value = emptyList()
      prefs(context).edit().remove(KEY_ENTRIES).apply()
    }
  }

  fun sanitizeText(raw: String, maxLen: Int = 80): String {
    return raw
      .replace(SECRET_REGEX, "$1=[redacted]")
      .replace(COORD_REGEX, "[coord]")
      .replace(PHONE_REGEX, "[num]")
      .replace(Regex("[\\r\\n\\t]+"), " ")
      .trim()
      .take(maxLen)
  }

  fun buildRedactedSummaryReport(
    context: Context,
    runtime: com.example.ServerRuntimeState,
  ): String {
    ensureLoaded(context)
    val disabled = _disabledCapabilities.value
    val recent = _entries.value.take(20)
    return buildString {
      appendLine("LAN FileBox Privacy & Exposure Summary")
      appendLine("Status: ${runtime.status} | Scheme: ${runtime.urlScheme.uppercase()} | Port: ${runtime.port}")
      appendLine("Configured bind: ${runtime.configuredBindIp} | Effective bind: ${runtime.bindIp}")
      appendLine("Wildcard bind: ${runtime.isWildcardBind} | Fallback active: ${runtime.wildcardFallbackActive} | LAN reachable: ${runtime.isLanReachable}")
      appendLine("WhatsApp engine: loopback-only")
      appendLine("Connections: active=${runtime.activeConnections} rejected=${runtime.rejectedConnections} timedOut=${runtime.timedOutConnections}")
      appendLine("Disabled remote capabilities: ${if (disabled.isEmpty()) "none" else disabled.sorted().joinToString(",")}")
      appendLine("Recent remote actions (${recent.size}):")
      for (e in recent) {
        appendLine("- [${e.result}] ${e.actionType} (${e.actorRole})${if (e.summary.isNotBlank()) " • ${e.summary}" else ""}")
      }
    }.trim()
  }

  private fun readEntriesLocked(p: android.content.SharedPreferences): List<PrivacyAuditEntry> {
    val raw = p.getString(KEY_ENTRIES, "[]").orEmpty()
    val out = ArrayList<PrivacyAuditEntry>()
    runCatching {
      val arr = JSONArray(raw)
      for (i in 0 until arr.length()) {
        val o = arr.optJSONObject(i) ?: continue
        out.add(
          PrivacyAuditEntry(
            id = o.optString("id", ""),
            actionType = o.optString("actionType", "unknown"),
            actorRole = o.optString("actorRole", "lan"),
            timestampMs = o.optLong("timestampMs", 0L),
            result = o.optString("result", "unknown"),
            summary = o.optString("summary", ""),
          ),
        )
      }
    }
    return out.take(MAX_ENTRIES)
  }

  private fun writeEntriesLocked(
    p: android.content.SharedPreferences,
    items: List<PrivacyAuditEntry>,
  ) {
    val arr = JSONArray()
    for (e in items) {
      arr.put(
        JSONObject()
          .put("id", e.id)
          .put("actionType", e.actionType)
          .put("actorRole", e.actorRole)
          .put("timestampMs", e.timestampMs)
          .put("result", e.result)
          .put("summary", e.summary),
      )
    }
    p.edit().putString(KEY_ENTRIES, arr.toString()).apply()
  }

  internal fun resetForTest(context: Context) {
    synchronized(lock) {
      loaded = false
      _entries.value = emptyList()
      _disabledCapabilities.value = emptySet()
      prefs(context).edit().clear().commit()
    }
  }
}
