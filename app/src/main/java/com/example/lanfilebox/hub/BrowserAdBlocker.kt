package com.example.lanfilebox.hub

import android.content.Context
import android.net.Uri
import android.webkit.WebResourceResponse
import java.io.ByteArrayInputStream
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Fast, lightweight built-in ad & tracker host blocker for the embedded browser.
 * Never touches loopback/LAN addresses and never alters page JS APIs.
 */
object BrowserAdBlocker {
  private const val PREFS_NAME = "lan_filebox_browser_prefs"
  private const val KEY_AD_BLOCK_ENABLED = "ad_block_enabled"

  private val _blockedCount = MutableStateFlow(0)
  val blockedCount: StateFlow<Int> = _blockedCount.asStateFlow()

  // Focused, low-false-positive list of major ad networks & tracking beacons.
  private val blockedDomainSuffixes =
    setOf(
      "doubleclick.net",
      "googlesyndication.com",
      "googleadservices.com",
      "google-analytics.com",
      "googletagmanager.com",
      "adservice.google.com",
      "pagead2.googlesyndication.com",
      "adnxs.com",
      "adsrvr.org",
      "advertising.com",
      "amazon-adsystem.com",
      "taboola.com",
      "outbrain.com",
      "criteo.com",
      "criteo.net",
      "pubmatic.com",
      "rubiconproject.com",
      "openx.net",
      "casalemedia.com",
      "scorecardresearch.com",
      "quantserve.com",
      "moatads.com",
      "hotjar.com",
      "mixpanel.com",
      "branch.io",
      "appsflyer.com",
      "adjust.com",
      "popads.net",
      "popcash.net",
      "propellerads.com",
      "exoclick.com",
      "mgid.com",
      "revcontent.com",
      "zedo.com",
      "adcolony.com",
      "applovin.com",
      "unityads.unity3d.com",
      "chartboost.com",
      "bidswitch.net",
      "sharethrough.com",
      "teads.tv",
      "yieldmo.com",
      "smartadserver.com",
      "media.net",
    )

  fun isEnabled(context: Context): Boolean {
    return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .getBoolean(KEY_AD_BLOCK_ENABLED, true)
  }

  fun setEnabled(context: Context, enabled: Boolean) {
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .edit()
      .putBoolean(KEY_AD_BLOCK_ENABLED, enabled)
      .apply()
  }

  fun resetCount() {
    _blockedCount.value = 0
  }

  fun shouldBlockUrl(url: String?): Boolean {
    if (url.isNullOrBlank()) return false
    val host =
      runCatching { Uri.parse(url).host?.lowercase(Locale.US) }.getOrNull()
        ?.takeIf { it.isNotBlank() }
        ?: return false
    return shouldBlockHost(host)
  }

  internal fun shouldBlockHost(rawHost: String): Boolean {
    val host = rawHost.trim().lowercase(Locale.US).trimEnd('.')
    if (host.isEmpty() || host == "localhost" || host == "127.0.0.1" || host == "::1") {
      return false
    }
    var candidate = host
    while (true) {
      if (candidate in blockedDomainSuffixes) return true
      val dot = candidate.indexOf('.')
      if (dot < 0 || dot >= candidate.lastIndex) return false
      candidate = candidate.substring(dot + 1)
    }
  }

  fun interceptIfBlocked(
    enabled: Boolean,
    url: String?,
    isMainFrame: Boolean,
    pageOriginUrl: String? = null,
    context: Context? = null,
    isIncognito: Boolean = false,
    bypassSiteResources: Boolean = false,
  ): WebResourceResponse? {
    if (!enabled || isMainFrame) return null
    if (bypassSiteResources) return null
    if (pageOriginUrl != null &&
      BrowserSiteCompatibilityPolicy.isAdBlockBypassed(context, pageOriginUrl, isIncognito)
    ) {
      return null
    }
    if (!shouldBlockUrl(url)) return null
    _blockedCount.value = _blockedCount.value + 1
    return WebResourceResponse(
      "text/plain",
      "UTF-8",
      200,
      "OK",
      mapOf("Cache-Control" to "no-store"),
      ByteArrayInputStream(ByteArray(0)),
    )
  }
}
