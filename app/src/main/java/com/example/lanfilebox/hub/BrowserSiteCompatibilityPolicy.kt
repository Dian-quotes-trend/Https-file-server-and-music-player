package com.example.lanfilebox.hub

import android.content.Context
import android.net.Uri
import java.util.Collections
import java.util.Locale

data class SiteCompatibilityProfile(
  val normalizedHost: String?,
  val registrableHost: String?,
  val effectiveDesktopMode: Boolean,
  val defaultMobilePreferred: Boolean,
  val allowSiteResources: Boolean,
  val mediaAutoplayAllowed: Boolean,
)

/**
 * Manages per-site compatibility controls (ad-block allowlist, mobile-first overrides,
 * and private-session isolation) keyed by normalized registrable hosts so subdomain
 * suffixes like `instagram.com.attacker.example` can never inherit exceptions.
 */
object BrowserSiteCompatibilityPolicy {
  private const val PREFS_NAME = "lan_filebox_browser_site_policy"
  private const val KEY_ADBLOCK_ALLOWLIST = "site_adblock_allowlist_hosts"

  private val TWO_LABEL_PUBLIC_SUFFIXES =
    setOf(
      "co.uk",
      "org.uk",
      "ac.uk",
      "gov.uk",
      "com.au",
      "net.au",
      "org.au",
      "com.br",
      "com.mx",
      "co.jp",
      "ne.jp",
      "co.in",
      "org.in",
      "co.za",
      "co.nz",
      "com.sg",
      "com.hk",
      "com.tw",
      "com.tr",
      "com.ar",
    )

  private val IPV4_HOST_REGEX = Regex("""^\d{1,3}(\.\d{1,3}){3}$""")
  private val privateSessionAllowlist: MutableSet<String> =
    Collections.synchronizedSet(HashSet())

  fun extractRawHost(urlOrHost: String?): String? {
    val trimmed = urlOrHost?.trim().orEmpty()
    if (trimmed.isEmpty()) return null
    val parsedHost =
      if (trimmed.contains("://")) {
        runCatching { Uri.parse(trimmed).host }.getOrNull()
      } else {
        trimmed.substringBefore('/').substringBefore('?').substringBefore('#').substringBefore(':')
      }
    val clean = parsedHost?.lowercase(Locale.US)?.trimEnd('.')?.trim().orEmpty()
    if (clean.isEmpty() || clean.contains(' ') || clean.contains('@')) return null
    return clean
  }

  /**
   * Returns a normalized registrable host (e.g., `m.instagram.com` -> `instagram.com`,
   * `instagram.com.attacker.example` -> `attacker.example`, `127.0.0.1` -> `127.0.0.1`).
   */
  fun extractRegistrableHost(urlOrHost: String?): String? {
    val host = extractRawHost(urlOrHost) ?: return null
    if (host == "localhost" || host == "::1" || IPV4_HOST_REGEX.matches(host) || host.contains(':')) {
      return host
    }
    val labels = host.split('.').filter { it.isNotEmpty() }
    if (labels.size <= 2) return labels.joinToString(".")
    val lastTwo = "${labels[labels.size - 2]}.${labels[labels.size - 1]}"
    return if (lastTwo in TWO_LABEL_PUBLIC_SUFFIXES && labels.size >= 3) {
      labels.takeLast(3).joinToString(".")
    } else {
      lastTwo
    }
  }

  /**
   * Checks whether [pageUrl] matches [exceptionHost] strictly at host/subdomain label boundaries
   * AND shares the exact same registrable host.
   */
  fun hostMatchesException(pageUrl: String?, exceptionHost: String?): Boolean {
    val pageHost = extractRawHost(pageUrl) ?: return false
    val cleanException = extractRawHost(exceptionHost) ?: return false
    val pageReg = extractRegistrableHost(pageHost) ?: return false
    val excReg = extractRegistrableHost(cleanException) ?: return false
    if (pageReg != excReg) return false
    return pageHost == cleanException || pageHost.endsWith(".$cleanException")
  }

  fun getPersistentAllowlist(context: Context): Set<String> {
    val stored =
      context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        .getStringSet(KEY_ADBLOCK_ALLOWLIST, emptySet())
        .orEmpty()
    return stored.mapNotNull { extractRegistrableHost(it) }.toSet()
  }

  fun isAdBlockBypassed(
    context: Context?,
    pageUrl: String?,
    isIncognito: Boolean,
  ): Boolean {
    val regHost = extractRegistrableHost(pageUrl) ?: return false
    if (isIncognito) {
      return privateSessionAllowlist.any { hostMatchesException(pageUrl, it) } ||
        (context != null && getPersistentAllowlist(context).any { it == regHost && hostMatchesException(pageUrl, it) })
    }
    if (context == null) return false
    return getPersistentAllowlist(context).any { hostMatchesException(pageUrl, it) }
  }

  /**
   * Updates per-site resource allowlisting. Private/incognito sessions keep exceptions strictly
   * in memory unless the caller explicitly requests non-private persistent storage.
   */
  fun setAdBlockBypassed(
    context: Context,
    pageUrl: String?,
    allowSiteResources: Boolean,
    isIncognito: Boolean,
    persistPrivateToNormal: Boolean = false,
  ): Boolean {
    val regHost = extractRegistrableHost(pageUrl) ?: return false
    if (isIncognito && !persistPrivateToNormal) {
      if (allowSiteResources) {
        privateSessionAllowlist.add(regHost)
      } else {
        privateSessionAllowlist.remove(regHost)
      }
      return true
    }
    val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    val next = getPersistentAllowlist(context).toMutableSet()
    if (allowSiteResources) {
      next.add(regHost)
    } else {
      next.remove(regHost)
    }
    prefs.edit().putStringSet(KEY_ADBLOCK_ALLOWLIST, next).apply()
    return true
  }

  fun clearPrivateSessionAllowlist() {
    privateSessionAllowlist.clear()
  }

  fun clearAllPersistentAllowlist(context: Context) {
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .edit()
      .remove(KEY_ADBLOCK_ALLOWLIST)
      .apply()
  }

  fun resolveProfile(
    context: Context?,
    url: String?,
    userDesktopMode: Boolean,
    isIncognito: Boolean,
  ): SiteCompatibilityProfile {
    val normalized = extractRawHost(url)
    val registrable = extractRegistrableHost(url)
    val tikTokMobile = BrowserUrlHelper.isTikTokHost(url)
    // TikTok defaults to true mobile profile unless user explicitly toggled desktop mode on demand.
    val effectiveDesktop = userDesktopMode
    val bypassed = isAdBlockBypassed(context, url, isIncognito)
    return SiteCompatibilityProfile(
      normalizedHost = normalized,
      registrableHost = registrable,
      effectiveDesktopMode = effectiveDesktop,
      defaultMobilePreferred = tikTokMobile || registrable == "instagram.com" || registrable == "threads.net",
      allowSiteResources = bypassed,
      mediaAutoplayAllowed = false,
    )
  }
}
