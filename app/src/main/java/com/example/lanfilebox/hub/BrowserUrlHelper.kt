package com.example.lanfilebox.hub

import java.net.URLEncoder
import java.util.Locale

/**
 * Validates and normalizes user-entered URLs or search queries for the embedded Web Browser.
 * Restricts WebView navigation strictly to http/https schemes and converts plain queries to search URLs.
 */
object BrowserUrlHelper {

  sealed class UrlResolution {
    data object Empty : UrlResolution()
    data class Valid(val url: String) : UrlResolution()
    data class Blocked(val reason: String) : UrlResolution()
  }

  private val BLOCKED_SCHEMES =
    setOf(
      "javascript",
      "file",
      "content",
      "data",
      "blob",
      "vbscript",
      "intent",
      "about",
      "chrome",
      "market",
    )

  private val IPV4_REGEX = Regex("""^\d{1,3}(\.\d{1,3}){3}(:\d+)?(/.*)?$""")
  private val SCHEME_REGEX = Regex("""^([a-zA-Z][a-zA-Z0-9+.\-]*):""")
  private val DOMAIN_LIKE_REGEX = Regex("""^[a-zA-Z0-9\-]+(\.[a-zA-Z0-9\-]+)+(:\d+)?(/.*)?$""")

  fun resolveInput(rawInput: String): UrlResolution {
    val trimmed = rawInput.trim()
    if (trimmed.isEmpty()) return UrlResolution.Empty

    val schemeMatch = SCHEME_REGEX.find(trimmed)
    if (schemeMatch != null) {
      val scheme = schemeMatch.groupValues[1].lowercase(Locale.US)
      if (scheme in BLOCKED_SCHEMES) {
        return UrlResolution.Blocked("Unsupported or unsafe link type ($scheme:)")
      }
      if (scheme == "http" || scheme == "https") {
        val afterScheme = trimmed.substring(scheme.length + 1)
        if (!afterScheme.startsWith("//") || afterScheme.removePrefix("//").substringBefore('/').isBlank()) {
          return UrlResolution.Blocked("Enter a complete web address (e.g. https://example.com)")
        }
        return UrlResolution.Valid(trimmed)
      }
      // Could be host:port like localhost:8080 or example.com:8080
      val maybePort = trimmed.substring(scheme.length + 1).substringBefore('/')
      val isHostPort =
        maybePort.isNotEmpty() && maybePort.all { it.isDigit() } && !trimmed.contains(' ')
      if (isHostPort && (scheme == "localhost" || isLocalOrPrivateHost(scheme))) {
        return UrlResolution.Valid("http://$trimmed")
      }
      if (isHostPort && DOMAIN_LIKE_REGEX.matches(trimmed)) {
        return UrlResolution.Valid("https://$trimmed")
      }
      return UrlResolution.Blocked("Unsupported link scheme ($scheme:)")
    }

    if (!trimmed.contains(' ')) {
      val hostPart = trimmed.substringBefore('/').substringBefore('?')
      if (hostPart.equals("localhost", ignoreCase = true) || isLocalOrPrivateHost(hostPart)) {
        return UrlResolution.Valid("http://$trimmed")
      }
      if (IPV4_REGEX.matches(trimmed)) {
        val ipOnly = hostPart.substringBefore(':')
        val proto = if (isLocalOrPrivateHost(ipOnly)) "http" else "https"
        return UrlResolution.Valid("$proto://$trimmed")
      }
      if (DOMAIN_LIKE_REGEX.matches(trimmed)) {
        return UrlResolution.Valid("https://$trimmed")
      }
    }

    val encoded = URLEncoder.encode(trimmed, "UTF-8")
    return UrlResolution.Valid("https://duckduckgo.com/?q=$encoded")
  }

  fun isAllowedNavigationScheme(scheme: String?): Boolean {
    val clean = scheme?.lowercase(Locale.US).orEmpty()
    return clean == "http" || clean == "https"
  }

  fun isExternalLaunchScheme(scheme: String?): Boolean {
    val clean = scheme?.lowercase(Locale.US).orEmpty()
    return clean == "mailto" || clean == "tel"
  }

  fun isSafeHttps(url: String?): Boolean {
    return url?.trim()?.startsWith("https://", ignoreCase = true) == true
  }

  private fun isLocalOrPrivateHost(rawHost: String): Boolean {
    val h = rawHost.lowercase(Locale.US).substringBefore(':')
    return h == "localhost" ||
      h == "127.0.0.1" ||
      h.startsWith("192.168.") ||
      h.startsWith("10.") ||
      isPrivate172(h)
  }

  private fun isPrivate172(host: String): Boolean {
    if (!host.startsWith("172.")) return false
    val second = host.removePrefix("172.").substringBefore('.').toIntOrNull() ?: return false
    return second in 16..31
  }
}
