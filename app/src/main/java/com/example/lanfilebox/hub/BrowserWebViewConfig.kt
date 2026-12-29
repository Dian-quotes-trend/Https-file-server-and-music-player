package com.example.lanfilebox.hub

import android.annotation.SuppressLint
import android.content.Context
import android.os.Build
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebSettings
import android.webkit.WebView

enum class BrowserWebViewBoundary {
  PUBLIC_TAB,
  PUBLIC_POPUP,
  PUBLIC_SPLIT_PANE,
}

data class WebViewProviderInfo(
  val packageName: String,
  val versionName: String,
)

/**
 * Shared safe configuration profile for modern public browser WebViews (main tabs, popups,
 * and split panes). Preserves the separate local-loopback trust boundary for ServerHubActivity's
 * embedded ES5 LAN Web UI.
 */
object BrowserWebViewConfig {

  fun getWebViewProviderInfo(context: Context): WebViewProviderInfo {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val pkgInfo = runCatching { WebView.getCurrentWebViewPackage() }.getOrNull()
      if (pkgInfo != null) {
        return WebViewProviderInfo(
          packageName = pkgInfo.packageName.orEmpty().ifBlank { "android.webkit" },
          versionName = pkgInfo.versionName.orEmpty().ifBlank { "unknown" },
        )
      }
    }
    val defaultUa = runCatching { WebSettings.getDefaultUserAgent(context) }.getOrNull().orEmpty()
    val chromeVer = BrowserUrlHelper.extractWebViewChromiumVersion(defaultUa) ?: "system"
    return WebViewProviderInfo(
      packageName = "android.webkit",
      versionName = chromeVer,
    )
  }

  @SuppressLint("SetJavaScriptEnabled")
  fun configurePublicWebView(
    webView: WebView,
    context: Context,
    boundary: BrowserWebViewBoundary,
    desktopMode: Boolean,
    incognito: Boolean,
    mediaAutoplayAllowed: Boolean = false,
  ) {
    webView.layoutParams =
      ViewGroup.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT,
        ViewGroup.LayoutParams.MATCH_PARENT,
      )
    // Let Chromium choose compositor layers dynamically; forcing hardware layer + offscreen
    // preraster spikes GPU/renderer memory on heavy video feeds.
    webView.isFocusable = true
    webView.isFocusableInTouchMode = true
    webView.overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS

    val cm = CookieManager.getInstance()
    cm.setAcceptCookie(true)
    cm.setAcceptThirdPartyCookies(webView, !incognito)

    val defaultUa = runCatching { WebSettings.getDefaultUserAgent(context) }.getOrNull()
    webView.settings.apply {
      userAgentString = BrowserUrlHelper.buildModernUserAgent(defaultUa, desktopMode)
      javaScriptEnabled = true
      domStorageEnabled = true
      @Suppress("DEPRECATION")
      databaseEnabled = true
      // Keep local file/content URL access strictly disabled for public websites.
      allowFileAccess = false
      allowContentAccess = false
      @Suppress("DEPRECATION")
      allowFileAccessFromFileURLs = false
      @Suppress("DEPRECATION")
      allowUniversalAccessFromFileURLs = false
      // Least-permissive compatible mixed-content mode instead of blanket MIXED_CONTENT_ALWAYS_ALLOW.
      mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
      javaScriptCanOpenWindowsAutomatically = boundary != BrowserWebViewBoundary.PUBLIC_SPLIT_PANE
      setSupportMultipleWindows(boundary == BrowserWebViewBoundary.PUBLIC_TAB)
      @Suppress("DEPRECATION")
      setGeolocationEnabled(true)
      useWideViewPort = true
      loadWithOverviewMode = true
      setSupportZoom(true)
      builtInZoomControls = true
      displayZoomControls = false
      textZoom = 100
      layoutAlgorithm = WebSettings.LayoutAlgorithm.TEXT_AUTOSIZING
      offscreenPreRaster = false
      // Deliberate gesture requirement avoids unwanted background autoplay/power drain.
      mediaPlaybackRequiresUserGesture = !mediaAutoplayAllowed
      cacheMode = WebSettings.LOAD_DEFAULT
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        safeBrowsingEnabled = true
      }
    }
  }
}
