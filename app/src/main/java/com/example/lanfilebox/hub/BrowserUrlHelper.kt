package com.example.lanfilebox.hub

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import java.net.URLEncoder
import java.util.Locale

/**
 * Validates and normalizes user-entered URLs or search queries for the embedded Web Browser.
 * Restricts WebView navigation strictly to http/https schemes, safely resolves modern site intent://
 * handoffs with browser_fallback_url support, and builds modern Chrome-compatible User-Agents.
 */
object BrowserUrlHelper {

  sealed class UrlResolution {
    data object Empty : UrlResolution()
    data class Valid(val url: String) : UrlResolution()
    data class Blocked(val reason: String) : UrlResolution()
  }

  sealed class BrowserHandoffTarget {
    data class Chrome(val intent: Intent) : BrowserHandoffTarget()
    data class DefaultBrowser(val intent: Intent, val fallbackReason: String) : BrowserHandoffTarget()
    data class Unavailable(val reason: String) : BrowserHandoffTarget()
  }

  sealed class WebIntentResolution {
    data class LaunchExternal(val intent: Intent) : WebIntentResolution()
    data class LoadFallback(val url: String) : WebIntentResolution()
    data object SuppressSilently : WebIntentResolution()
    data class Blocked(val reason: String) : WebIntentResolution()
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

  private val SUBFRAME_ALLOWED_SCHEMES =
    setOf("http", "https", "about", "blob", "data")

  private val SAFE_APP_DEEP_LINK_SCHEMES =
    setOf(
      "mailto",
      "tel",
      "sms",
      "smsto",
      "youtube",
      "vnd.youtube",
      "tiktok",
      "instagram",
      "fb",
      "fb-messenger",
      "threads",
      "snssdk1233",
      "snssdk1180",
      "github",
      "whatsapp",
      "tg",
      "market",
    )

  private val DANGEROUS_INTENT_DATA_SCHEMES =
    setOf("javascript", "file", "content", "data", "blob", "vbscript")

  const val CHROME_PACKAGE_NAME = "com.android.chrome"

  private const val FALLBACK_GENERIC_MOBILE_UA =
    "Mozilla/5.0 (Linux; Android 10; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Safari/537.36"

  private const val FALLBACK_GENERIC_DESKTOP_UA =
    "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Safari/537.36"

  private const val CUSTOM_TABS_ACTION = "android.support.customtabs.action.CustomTabsService"
  private const val EXTRA_CUSTOM_TABS_SESSION = "android.support.customtabs.extra.SESSION"
  private const val EXTRA_CUSTOM_TABS_TOOLBAR_COLOR = "android.support.customtabs.extra.TOOLBAR_COLOR"
  private const val EXTRA_CUSTOM_TABS_TITLE_VISIBILITY = "android.support.customtabs.extra.TITLE_VISIBILITY"
  private const val EXTRA_CUSTOM_TABS_SHARE_STATE = "androidx.browser.customtabs.extra.SHARE_STATE"

  private val CHROME_VERSION_REGEX = Regex("""Chrome/(\d+(?:\.\d+)*)""", RegexOption.IGNORE_CASE)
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
        val hint =
          if (scheme == "market") "Play Store links can only open from web pages, not directly as a page address."
          else "Unsupported or unsafe link type ($scheme:)"
        return UrlResolution.Blocked(hint)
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

  fun isSubframeAllowedScheme(scheme: String?): Boolean {
    val clean = scheme?.lowercase(Locale.US).orEmpty()
    return clean in SUBFRAME_ALLOWED_SCHEMES
  }

  fun isExternalLaunchScheme(scheme: String?): Boolean {
    val clean = scheme?.lowercase(Locale.US).orEmpty()
    return clean == "mailto" || clean == "tel"
  }

  fun isSafeAppDeepLinkScheme(scheme: String?): Boolean {
    val clean = scheme?.lowercase(Locale.US).orEmpty()
    return clean in SAFE_APP_DEEP_LINK_SCHEMES
  }

  fun extractWebViewChromiumVersion(defaultUa: String?): String? {
    val raw = defaultUa?.trim().orEmpty()
    if (raw.isEmpty()) return null
    return CHROME_VERSION_REGEX.find(raw)?.groupValues?.getOrNull(1)?.takeIf { it.isNotBlank() }
  }

  /**
   * Builds a compatibility User-Agent from the actual system WebView identity without ever
   * fabricating a fake Chrome version. Desktop mode adjusts only the layout/platform tokens to
   * request desktop layout while preserving the real WebView Chromium token when available.
   */
  fun buildModernUserAgent(defaultUa: String?, desktopMode: Boolean): String {
    val raw = defaultUa?.trim().orEmpty()
    val detectedVersion = extractWebViewChromiumVersion(raw)
    if (desktopMode) {
      return if (detectedVersion != null) {
        "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/$detectedVersion Safari/537.36"
      } else {
        FALLBACK_GENERIC_DESKTOP_UA
      }
    }
    if (raw.isEmpty()) return FALLBACK_GENERIC_MOBILE_UA
    val stripped =
      raw
        .replace("; wv)", ")", ignoreCase = true)
        .replace("; wv;", ";", ignoreCase = true)
        .replace("; wv ", " ", ignoreCase = true)
        .replace(Regex("""\s+Version/\d+\.\d+(?:\.\d+)?(?=\s|$)"""), " ")
        .replace(Regex("""\s{2,}"""), " ")
        .trim()
    return stripped.ifEmpty { FALLBACK_GENERIC_MOBILE_UA }
  }

  fun isTikTokHost(url: String?): Boolean {
    val regHost = BrowserSiteCompatibilityPolicy.extractRegistrableHost(url) ?: return false
    return regHost == "tiktok.com"
  }

  fun isSameSiteHost(urlA: String?, urlB: String?): Boolean {
    val hostA = BrowserSiteCompatibilityPolicy.extractRegistrableHost(urlA) ?: return false
    val hostB = BrowserSiteCompatibilityPolicy.extractRegistrableHost(urlB) ?: return false
    return hostA == hostB
  }

  fun isSameSiteHostAndPath(urlA: String?, urlB: String?): Boolean {
    if (!isSameSiteHost(urlA, urlB)) return false
    val pathA = normalizeSitePath(urlA)
    val pathB = normalizeSitePath(urlB)
    return pathA == pathB
  }

  private fun normalizeSitePath(url: String?): String {
    val raw = url?.trim().orEmpty()
    if (raw.isEmpty()) return "/"
    val path = runCatching { Uri.parse(raw).encodedPath.orEmpty() }.getOrDefault("")
    val trimmed = path.trimEnd('/')
    return if (trimmed.isEmpty()) "/" else trimmed.lowercase(Locale.US)
  }

  /**
   * Builds a two-tier real external browser handoff target:
   * 1. Explicit `com.android.chrome` when installed and able to resolve HTTPS/HTTP VIEW intents.
   * 2. Otherwise falls back to the system default browser (`ACTION_VIEW` + `CATEGORY_BROWSABLE`).
   * Keeps WebView completely distinct from Chrome rather than claiming Chrome parity.
   */
  fun buildOpenInChromeIntent(
    context: Context,
    url: String,
    isActivityResolvableOverride: ((Intent) -> Boolean)? = null,
  ): BrowserHandoffTarget {
    val trimmed = url.trim()
    val uri = runCatching { Uri.parse(trimmed) }.getOrNull()
      ?: return BrowserHandoffTarget.Unavailable("Invalid web link.")
    if (!isAllowedNavigationScheme(uri.scheme)) {
      return BrowserHandoffTarget.Unavailable("Only http/https web links can open in an external browser.")
    }

    val resolver: (Intent) -> Boolean =
      isActivityResolvableOverride
        ?: { candidate ->
          val resolved = runCatching { context.packageManager.resolveActivity(candidate, 0) }.getOrNull()
          val pkg = resolved?.activityInfo?.packageName
          resolved != null && pkg != context.packageName
        }

    val chromeIntent =
      Intent(Intent.ACTION_VIEW, uri).apply {
        addCategory(Intent.CATEGORY_BROWSABLE)
        setPackage(CHROME_PACKAGE_NAME)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
    if (resolver(chromeIntent)) {
      return BrowserHandoffTarget.Chrome(chromeIntent)
    }

    val defaultIntent =
      Intent(Intent.ACTION_VIEW, uri).apply {
        addCategory(Intent.CATEGORY_BROWSABLE)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
    return if (resolver(defaultIntent)) {
      BrowserHandoffTarget.DefaultBrowser(
        intent = defaultIntent,
        fallbackReason = "Google Chrome is not installed; opening your default browser.",
      )
    } else {
      BrowserHandoffTarget.Unavailable("No external browser is available on this device.")
    }
  }

  /**
   * Builds a separate Chrome Custom Tab handoff intent using standard Android extras.
   * Returns null if [url] is not http/https or cannot be parsed.
   */
  fun buildCustomTabIntent(
    context: Context,
    url: String,
    toolbarColorArgb: Int,
  ): Intent? {
    val trimmed = url.trim()
    val uri = runCatching { Uri.parse(trimmed) }.getOrNull() ?: return null
    if (!isAllowedNavigationScheme(uri.scheme)) return null

    val intent =
      Intent(Intent.ACTION_VIEW, uri).apply {
        addCategory(Intent.CATEGORY_BROWSABLE)
        putExtras(
          Bundle().apply {
            putBinder(EXTRA_CUSTOM_TABS_SESSION, null)
          }
        )
        putExtra(EXTRA_CUSTOM_TABS_TOOLBAR_COLOR, toolbarColorArgb)
        putExtra(EXTRA_CUSTOM_TABS_TITLE_VISIBILITY, 1) // SHOW_PAGE_TITLE
        putExtra(EXTRA_CUSTOM_TABS_SHARE_STATE, 1) // SHARE_STATE_ON
      }

    val pm = context.packageManager
    val customTabProvider = resolvePreferredCustomTabPackage(pm, uri)
    if (customTabProvider != null) {
      intent.`package` = customTabProvider
    }
    return intent
  }

  private fun resolvePreferredCustomTabPackage(pm: PackageManager, uri: Uri): String? {
    val viewIntent = Intent(Intent.ACTION_VIEW, uri).addCategory(Intent.CATEGORY_BROWSABLE)
    val resolvedBrowsers =
      runCatching { pm.queryIntentActivities(viewIntent, 0) }
        .getOrDefault(emptyList())
        .mapNotNull { it.activityInfo?.packageName }
        .distinct()
    if (resolvedBrowsers.isEmpty()) return null

    val supported =
      resolvedBrowsers.filter { pkg ->
        val serviceIntent = Intent(CUSTOM_TABS_ACTION).setPackage(pkg)
        runCatching { pm.resolveService(serviceIntent, 0) != null }.getOrDefault(false)
      }
    return when {
      CHROME_PACKAGE_NAME in supported -> CHROME_PACKAGE_NAME
      supported.isNotEmpty() -> supported.first()
      else -> null
    }
  }

  /**
   * Derives a safe, deterministic HTTPS web fallback for safe direct app deep-links when the
   * native app is not installed. Rejects anything that would loop back onto [currentPageUrl].
   */
  fun resolveDeterministicWebFallback(
    rawUrl: String,
    currentPageUrl: String? = null,
  ): String? {
    val uri = runCatching { Uri.parse(rawUrl.trim()) }.getOrNull() ?: return null
    val scheme = uri.scheme?.lowercase(Locale.US).orEmpty()
    val host = uri.host?.lowercase(Locale.US).orEmpty()

    val candidate: String? =
      when (scheme) {
        "market" -> {
          if (host == "details") {
            val query = uri.encodedQuery.orEmpty()
            if (query.isNotBlank()) "https://play.google.com/store/apps/details?$query"
            else "https://play.google.com/store"
          } else {
            null
          }
        }
        "instagram" -> {
          val username = uri.getQueryParameter("username")?.trim()?.takeIf { it.isNotBlank() && !it.contains('/') && !it.contains('?') }
          val mediaId = uri.getQueryParameter("id")?.trim()?.takeIf { it.isNotBlank() && !it.contains('/') }
          when {
            host == "user" && username != null -> "https://www.instagram.com/${Uri.encode(username)}/"
            host == "media" && mediaId != null -> "https://www.instagram.com/p/${Uri.encode(mediaId)}/"
            else -> "https://www.instagram.com/"
          }
        }
        "threads" -> "https://www.threads.net/"
        "fb" -> {
          val seg = uri.lastPathSegment?.trim().orEmpty()
          if (host == "profile" && seg.isNotBlank() && seg.all { it.isDigit() }) {
            "https://m.facebook.com/profile.php?id=$seg"
          } else {
            "https://m.facebook.com/"
          }
        }
        "vnd.youtube" -> {
          val videoId = uri.schemeSpecificPart.removePrefix("//").substringBefore('?').substringBefore('/').trim()
          if (videoId.isNotBlank() && videoId.matches(Regex("""[A-Za-z0-9_-]{6,20}"""))) {
            "https://m.youtube.com/watch?v=$videoId"
          } else {
            "https://m.youtube.com/"
          }
        }
        "youtube" -> "https://m.youtube.com/"
        "tiktok", "snssdk1233", "snssdk1180" -> "https://www.tiktok.com/"
        "github" -> "https://github.com/"
        else -> null
      }

    val safe = candidate ?: return null
    if (isSameSiteHostAndPath(safe, currentPageUrl)) return null
    return safe
  }

  /**
   * Decides how WebView should handle non-HTTP(S) navigations while rendering modern web apps.
   * Automatic (non-gesture) deep-link probes like TikTok/YouTube auto-redirects are suppressed
   * silently instead of interrupting page rendering or flashing error banners.
   * User-initiated direct app links safely fall back to deterministic HTTPS pages when possible.
   */
  fun decideIntentNavigation(
    rawUrl: String,
    currentPageUrl: String?,
    hostPackageName: String,
    hasUserGesture: Boolean,
    isForMainFrame: Boolean,
    isActivityResolvable: (Intent) -> Boolean,
  ): WebIntentResolution {
    val trimmed = rawUrl.trim()
    val scheme = runCatching { Uri.parse(trimmed).scheme?.lowercase(Locale.US) }.getOrNull().orEmpty()
    if (isAllowedNavigationScheme(scheme)) {
      return WebIntentResolution.LoadFallback(trimmed)
    }
    if (!hasUserGesture) {
      if (scheme == "intent" && isForMainFrame) {
        val parsed = runCatching { Intent.parseUri(trimmed, Intent.URI_INTENT_SCHEME) }.getOrNull()
        val fallbackRaw = parsed?.getStringExtra("browser_fallback_url")?.trim()
        val safeFallback =
          fallbackRaw?.takeIf { fb ->
            val fbScheme = runCatching { Uri.parse(fb).scheme }.getOrNull()
            isAllowedNavigationScheme(fbScheme) &&
              !fb.equals(currentPageUrl.orEmpty().trim(), ignoreCase = true) &&
              !isSameSiteHostAndPath(fb, currentPageUrl)
          }
        if (safeFallback != null) {
          return WebIntentResolution.LoadFallback(safeFallback)
        }
      }
      return WebIntentResolution.SuppressSilently
    }

    val parsed =
      parseWebIntentUrl(
        rawUrl = trimmed,
        hostPackageName = hostPackageName,
        isActivityResolvable = isActivityResolvable,
      )
    if (parsed is WebIntentResolution.LoadFallback) {
      if (parsed.url.equals(currentPageUrl.orEmpty().trim(), ignoreCase = true) ||
        isSameSiteHostAndPath(parsed.url, currentPageUrl)
      ) {
        return WebIntentResolution.Blocked("Already on fallback page; preventing redirect loop.")
      }
      return parsed
    }
    if (parsed is WebIntentResolution.Blocked && isSafeAppDeepLinkScheme(scheme)) {
      val webFallback = resolveDeterministicWebFallback(trimmed, currentPageUrl)
      if (webFallback != null) {
        return WebIntentResolution.LoadFallback(webFallback)
      }
    }
    return parsed
  }

  /**
   * Resolves intent:// and safe app deep-link URLs triggered from inside WebView pages
   * (e.g., YouTube, TikTok, GitHub SSO/app links) without exposing internal components or local URIs.
   */
  fun parseWebIntentUrl(
    rawUrl: String,
    hostPackageName: String,
    isActivityResolvable: (Intent) -> Boolean,
  ): WebIntentResolution {
    val trimmed = rawUrl.trim()
    val scheme = runCatching { Uri.parse(trimmed).scheme?.lowercase(Locale.US) }.getOrNull().orEmpty()
    if (isAllowedNavigationScheme(scheme)) {
      return WebIntentResolution.LoadFallback(trimmed)
    }

    if (scheme == "intent") {
      val parsedIntent =
        runCatching { Intent.parseUri(trimmed, Intent.URI_INTENT_SCHEME) }.getOrNull()
          ?: return WebIntentResolution.Blocked("Malformed app link.")

      // Strip explicit component/selector to prevent intent redirection to arbitrary non-browsable targets
      parsedIntent.component = null
      parsedIntent.selector = null
      parsedIntent.addCategory(Intent.CATEGORY_BROWSABLE)
      parsedIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

      val fallbackRaw = parsedIntent.getStringExtra("browser_fallback_url")?.trim()
      val safeFallback =
        fallbackRaw?.takeIf { fb ->
          val fbScheme = runCatching { Uri.parse(fb).scheme }.getOrNull()
          isAllowedNavigationScheme(fbScheme)
        }

      val targetPkg = parsedIntent.`package`?.trim().orEmpty()
      if (targetPkg.isNotEmpty() && targetPkg == hostPackageName) {
        return if (safeFallback != null) {
          WebIntentResolution.LoadFallback(safeFallback)
        } else {
          WebIntentResolution.Blocked("Blocked self-targeting app link.")
        }
      }

      val dataScheme = parsedIntent.data?.scheme?.lowercase(Locale.US).orEmpty()
      if (dataScheme in DANGEROUS_INTENT_DATA_SCHEMES) {
        return if (safeFallback != null) {
          WebIntentResolution.LoadFallback(safeFallback)
        } else {
          WebIntentResolution.Blocked("Blocked unsafe link scheme ($dataScheme:)")
        }
      }

      if (dataScheme.isNotEmpty() && !isAllowedNavigationScheme(dataScheme) && !isSafeAppDeepLinkScheme(dataScheme)) {
        return if (safeFallback != null) {
          WebIntentResolution.LoadFallback(safeFallback)
        } else {
          WebIntentResolution.Blocked("Blocked unsupported link type ($dataScheme:)")
        }
      }

      if (isActivityResolvable(parsedIntent)) {
        return WebIntentResolution.LaunchExternal(parsedIntent)
      }
      if (safeFallback != null) {
        return WebIntentResolution.LoadFallback(safeFallback)
      }
      if (dataScheme == "market" && parsedIntent.data != null) {
        val marketFallback = resolveDeterministicWebFallback(parsedIntent.data.toString())
        if (marketFallback != null) {
          return WebIntentResolution.LoadFallback(marketFallback)
        }
      }
      return WebIntentResolution.Blocked("No installed app can open this link.")
    }

    if (isSafeAppDeepLinkScheme(scheme)) {
      val uri = runCatching { Uri.parse(trimmed) }.getOrNull()
        ?: return WebIntentResolution.Blocked("Invalid app link.")
      val extIntent =
        Intent(Intent.ACTION_VIEW, uri).apply {
          addCategory(Intent.CATEGORY_BROWSABLE)
          addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
      return if (isActivityResolvable(extIntent)) {
        WebIntentResolution.LaunchExternal(extIntent)
      } else {
        WebIntentResolution.Blocked("No app installed to open $scheme links.")
      }
    }

    return WebIntentResolution.Blocked("Blocked unsupported link type (${scheme.ifBlank { "unknown" }}:)")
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
