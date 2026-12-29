package com.example.lanfilebox.hub

import android.net.Uri
import android.os.Build
import java.util.Locale

enum class BrowserIntentOutcome(val label: String) {
  NONE("None"),
  INTERNAL_WEB("Internal HTTP/HTTPS"),
  EXTERNAL_LAUNCHED("External app launched"),
  FALLBACK_LOADED("HTTPS fallback loaded"),
  SUPPRESSED_AUTO_PROBE("Auto deep-link suppressed"),
  BLOCKED("Blocked unsafe/unresolvable link"),
  CHROME_HANDOFF("Handed off to Chrome"),
  DEFAULT_BROWSER_HANDOFF("Handed off to default browser"),
}

data class BrowserConsoleEntry(
  val level: String,
  val message: String,
  val sourceHostPath: String,
  val lineNumber: Int,
  val timestampMs: Long = System.currentTimeMillis(),
)

data class BrowserDiagnosticsSnapshot(
  val androidRelease: String = Build.VERSION.RELEASE ?: "unknown",
  val androidApiLevel: Int = Build.VERSION.SDK_INT,
  val webViewPackage: String = "unknown",
  val webViewVersion: String = "unknown",
  val currentOrigin: String = "(start page)",
  val initialHostPath: String = "",
  val finalHostPath: String = "",
  val pageTitle: String = "",
  val navigationSequence: List<String> = emptyList(),
  val effectiveProfile: String = "Mobile",
  val incognitoEnabled: Boolean = false,
  val cookiePolicySummary: String = "First-party & third-party enabled",
  val adBlockEnabled: Boolean = true,
  val siteAdBlockBypassed: Boolean = false,
  val blockedRequestCount: Int = 0,
  val activeDownloadCount: Int = 0,
  val completedDownloadCount: Int = 0,
  val failedDownloadCount: Int = 0,
  val pendingPermissionCount: Int = 0,
  val pendingFileChooserCount: Int = 0,
  val pendingGeolocationCount: Int = 0,
  val openPopupCount: Int = 0,
  val lastMainFrameHttpStatus: Int? = null,
  val lastMainFrameErrorCode: Int? = null,
  val lastMainFrameErrorDesc: String = "",
  val lastSslErrorCategory: String = "",
  val rendererCrashCount: Int = 0,
  val lastIntentOutcome: BrowserIntentOutcome = BrowserIntentOutcome.NONE,
  val isMediaFullscreen: Boolean = false,
  val verboseCollectionEnabled: Boolean = false,
  val consoleEvents: List<BrowserConsoleEntry> = emptyList(),
)

/**
 * Collects redacted, main-frame-safe browser diagnostics without ever storing
 * query strings, fragments, cookies, authorization headers, tokens, or HTML content.
 */
object BrowserDiagnostics {
  private const val MAX_NAV_HOPS = 20
  private const val MAX_CONSOLE_ENTRIES = 25
  private const val MAX_CONSOLE_MSG_CHARS = 220

  private val SENSITIVE_KEY_VALUE_REGEX =
    Regex(
      """(?i)\b(access_token|refresh_token|id_token|auth_token|token|code|password|passwd|secret|cookie|authorization|sessionid|session_id|sig|signature|x-amz-[a-z0-9-]+)\s*[:=]\s*[^\s,;'"&]+""",
    )
  private val BEARER_REGEX = Regex("""(?i)\bBearer\s+[A-Za-z0-9\-._~+/]+=*""")
  private val INLINE_URL_QUERY_REGEX = Regex("""(https?://[^\s?#'"]+)\?[^\s'"]*""")

  fun sanitizeUrlOriginAndPath(rawUrl: String?): String {
    val trimmed = rawUrl?.trim().orEmpty()
    if (trimmed.isEmpty()) return ""
    val uri = runCatching { Uri.parse(trimmed) }.getOrNull() ?: return ""
    val scheme = uri.scheme?.lowercase(Locale.US).orEmpty()
    if (scheme.isEmpty()) return ""
    if (scheme !in setOf("http", "https")) {
      return "$scheme://<redacted>"
    }
    val host = uri.host?.lowercase(Locale.US).orEmpty()
    if (host.isEmpty()) return "$scheme://<invalid>"
    val portPart = if (uri.port > 0) ":${uri.port}" else ""
    val rawPath = uri.encodedPath.orEmpty().ifEmpty { "/" }
    return "$scheme://$host$portPart$rawPath"
  }

  fun extractOrigin(rawUrl: String?): String {
    val trimmed = rawUrl?.trim().orEmpty()
    if (trimmed.isEmpty()) return "(start page)"
    val uri = runCatching { Uri.parse(trimmed) }.getOrNull() ?: return "(invalid)"
    val scheme = uri.scheme?.lowercase(Locale.US).orEmpty()
    val host = uri.host?.lowercase(Locale.US).orEmpty()
    if (scheme.isEmpty() || host.isEmpty()) return "(non-web)"
    val portPart = if (uri.port > 0) ":${uri.port}" else ""
    return "$scheme://$host$portPart"
  }

  fun redactSensitiveText(raw: String?, maxChars: Int = MAX_CONSOLE_MSG_CHARS): String {
    val trimmed = raw?.trim().orEmpty()
    if (trimmed.isEmpty()) return ""
    val redacted =
      trimmed
        .replace(BEARER_REGEX, "Bearer <redacted>")
        .replace(SENSITIVE_KEY_VALUE_REGEX) { m -> "${m.groupValues[1]}=<redacted>" }
        .replace(INLINE_URL_QUERY_REGEX) { m -> "${m.groupValues[1]}?<redacted>" }
        .replace(Regex("""[\r\n\t]+"""), " ")
        .trim()
    return if (redacted.length <= maxChars) redacted else redacted.take(maxChars) + "…"
  }

  fun classifySslError(primaryError: Int?): String {
    return when (primaryError) {
      0 -> "SSL_NOT_YET_VALID"
      1 -> "SSL_EXPIRED"
      2 -> "SSL_ID_MISMATCH"
      3 -> "SSL_UNTRUSTED"
      4 -> "SSL_DATE_INVALID"
      5 -> "SSL_INVALID"
      null -> "SSL_UNKNOWN"
      else -> "SSL_ERROR_$primaryError"
    }
  }

  fun appendNavHop(existing: List<String>, rawUrl: String?): List<String> {
    val sanitized = sanitizeUrlOriginAndPath(rawUrl)
    if (sanitized.isEmpty()) return existing
    if (existing.lastOrNull() == sanitized) return existing
    return (existing + sanitized).takeLast(MAX_NAV_HOPS)
  }

  fun appendConsoleEntry(
    existing: List<BrowserConsoleEntry>,
    level: String,
    message: String?,
    sourceId: String?,
    lineNumber: Int,
    verboseEnabled: Boolean,
  ): List<BrowserConsoleEntry> {
    val upperLevel = level.uppercase(Locale.US)
    val isErrorOrWarning = upperLevel == "ERROR" || upperLevel == "WARNING"
    if (!isErrorOrWarning && !verboseEnabled) return existing
    val cleanMessage = redactSensitiveText(message)
    if (cleanMessage.isEmpty()) return existing
    val entry =
      BrowserConsoleEntry(
        level = upperLevel,
        message = cleanMessage,
        sourceHostPath = sanitizeUrlOriginAndPath(sourceId).ifEmpty { "(inline)" },
        lineNumber = lineNumber.coerceAtLeast(0),
      )
    return (existing + entry).takeLast(MAX_CONSOLE_ENTRIES)
  }

  fun formatRedactedReport(snapshot: BrowserDiagnosticsSnapshot): String {
    return buildString {
      appendLine("LAN FileBox Embedded Browser Diagnostics (Redacted)")
      appendLine("====================================================")
      appendLine("Android: ${snapshot.androidRelease} (API ${snapshot.androidApiLevel})")
      appendLine("WebView Provider: ${snapshot.webViewPackage} (${snapshot.webViewVersion})")
      appendLine("Current Origin: ${snapshot.currentOrigin}")
      if (snapshot.initialHostPath.isNotBlank()) {
        appendLine("Initial Navigation: ${snapshot.initialHostPath}")
      }
      if (snapshot.finalHostPath.isNotBlank()) {
        appendLine("Final Committed: ${snapshot.finalHostPath}")
      }
      if (snapshot.pageTitle.isNotBlank()) {
        appendLine("Page Title: ${redactSensitiveText(snapshot.pageTitle, 120)}")
      }
      appendLine("Profile: ${snapshot.effectiveProfile} | Incognito: ${snapshot.incognitoEnabled}")
      appendLine("Cookie Policy: ${snapshot.cookiePolicySummary}")
      appendLine(
        "Shields (Ad/Tracker Blocker): ${if (snapshot.adBlockEnabled) "ON" else "PAUSED"} | " +
          "Site Bypass: ${snapshot.siteAdBlockBypassed} | Blocked Count: ${snapshot.blockedRequestCount}",
      )
      appendLine(
        "Downloads: active=${snapshot.activeDownloadCount}, completed=${snapshot.completedDownloadCount}, failed=${snapshot.failedDownloadCount}",
      )
      appendLine(
        "Pending Prompts: permissions=${snapshot.pendingPermissionCount}, chooser=${snapshot.pendingFileChooserCount}, " +
          "geolocation=${snapshot.pendingGeolocationCount}, popups=${snapshot.openPopupCount}",
      )
      appendLine(
        "Main-Frame HTTP Status: ${snapshot.lastMainFrameHttpStatus ?: "none"} | " +
          "Error: ${snapshot.lastMainFrameErrorCode?.toString() ?: "none"} " +
          snapshot.lastMainFrameErrorDesc.takeIf { it.isNotBlank() }?.let { "(${redactSensitiveText(it, 120)})" }.orEmpty(),
      )
      appendLine("SSL Error Category: ${snapshot.lastSslErrorCategory.ifBlank { "none" }}")
      appendLine("Renderer Crash Count: ${snapshot.rendererCrashCount}")
      appendLine("Last Intent Decision: ${snapshot.lastIntentOutcome.label}")
      appendLine("Media Fullscreen: ${snapshot.isMediaFullscreen} | Verbose Capture: ${snapshot.verboseCollectionEnabled}")
      if (snapshot.navigationSequence.isNotEmpty()) {
        appendLine()
        appendLine("Main-Frame Nav Sequence (query/fragment stripped):")
        snapshot.navigationSequence.forEachIndexed { idx, hop ->
          appendLine("  ${idx + 1}. $hop")
        }
      }
      if (snapshot.consoleEvents.isNotEmpty()) {
        appendLine()
        appendLine("Console Events (redacted & bounded):")
        snapshot.consoleEvents.forEach { evt ->
          appendLine("  [${evt.level}] ${evt.message} @ ${evt.sourceHostPath}:${evt.lineNumber}")
        }
      }
    }.trimEnd()
  }
}
