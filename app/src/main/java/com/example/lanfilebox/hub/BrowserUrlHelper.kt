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

  sealed class WebIntentResolution {
    data class LaunchExternal(val intent: Intent) : WebIntentResolution()
    data class LoadFallback(val url: String) : WebIntentResolution()
    data class Blocked(val reason: String) : WebIntentResolution()
    data object SuppressSilently : WebIntentResolution()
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

  private const val FALLBACK_CHROME_VERSION = "131.0.0.0"

  private const val FALLBACK_MOBILE_CHROME_UA =
    "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/$FALLBACK_CHROME_VERSION Mobile Safari/537.36"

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

  fun buildModernUserAgent(defaultUa: String?, desktopMode: Boolean): String {
    val raw = defaultUa?.trim().orEmpty()
    if (desktopMode) {
      val detectedVersion = CHROME_VERSION_REGEX.find(raw)?.groupValues?.getOrNull(1)
      val version = detectedVersion?.takeIf { it.isNotBlank() } ?: FALLBACK_CHROME_VERSION
      return "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/$version Safari/537.36"
    }
    if (raw.isEmpty()) return FALLBACK_MOBILE_CHROME_UA
    val stripped =
      raw
        .replace("; wv)", ")", ignoreCase = true)
        .replace("; wv;", ";", ignoreCase = true)
        .replace("; wv ", " ", ignoreCase = true)
        .replace(Regex("""\s+Version/\d+\.\d+(?:\.\d+)?(?=\s|$)"""), " ")
        .replace(Regex("""\s{2,}"""), " ")
        .trim()
    return if (stripped.contains("Chrome/", ignoreCase = true)) {
      stripped
    } else {
      FALLBACK_MOBILE_CHROME_UA
    }
  }

  fun isTikTokHost(url: String?): Boolean {
    val host = normalizeSiteHost(url) ?: return false
    return host == "tiktok.com" || host.endsWith(".tiktok.com")
  }

  fun isSameSiteHost(urlA: String?, urlB: String?): Boolean {
    val hostA = normalizeSiteHost(urlA) ?: return false
    val hostB = normalizeSiteHost(urlB) ?: return false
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

  private fun normalizeSiteHost(url: String?): String? {
    val raw = url?.trim().orEmpty()
    if (raw.isEmpty()) return null
    val host = runCatching { Uri.parse(raw).host?.lowercase(Locale.US) }.getOrNull().orEmpty()
    if (host.isEmpty()) return null
    return host
      .removePrefix("www.")
      .removePrefix("m.")
      .removePrefix("mobile.")
      .trimEnd('.')
      .ifEmpty { null }
  }

  /**
   * Builds a zero-dependency Chrome Custom Tab intent using standard Android extras.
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
      "com.android.chrome" in supported -> "com.android.chrome"
      supported.isNotEmpty() -> supported.first()
      else -> null
    }
  }

  /**
   * Decides how WebView should handle non-HTTP(S) navigations while rendering modern web apps.
   * Automatic (non-gesture) deep-link probes like TikTok/YouTube auto-redirects are suppressed
   * silently instead of interrupting page rendering or flashing error banners.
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
    return parseWebIntentUrl(
      rawUrl = trimmed,
      hostPackageName = hostPackageName,
      isActivityResolvable = isActivityResolvable,
    )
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

      return if (isActivityResolvable(parsedIntent)) {
        WebIntentResolution.LaunchExternal(parsedIntent)
      } else if (safeFallback != null) {
        WebIntentResolution.LoadFallback(safeFallback)
      } else {
        WebIntentResolution.Blocked("No installed app can open this link.")
      }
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
