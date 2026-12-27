package com.example.ui.hub

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.net.http.SslError
import android.os.Build
import android.os.Message
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.JsPromptResult
import android.webkit.JsResult
import android.webkit.PermissionRequest
import android.webkit.RenderProcessGoneDetail
import android.webkit.SslErrorHandler
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Computer
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.FindInPage
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.FullscreenExit
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.PlayCircleOutline
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import com.example.R
import com.example.ServerPreferences
import com.example.lanfilebox.hub.BrowserBookmark
import com.example.lanfilebox.hub.BrowserHistoryEntry
import com.example.lanfilebox.hub.BrowserPreferences
import com.example.lanfilebox.hub.BrowserUrlHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class BrowserShortcut(
  val id: String,
  val title: String,
  val domainLabel: String,
  val url: String,
  val icon: ImageVector,
)

private sealed interface PendingJsDialog {
  val message: String

  data class Alert(
    override val message: String,
    val result: JsResult,
  ) : PendingJsDialog

  data class Confirm(
    override val message: String,
    val result: JsResult,
  ) : PendingJsDialog

  data class Prompt(
    override val message: String,
    val defaultValue: String,
    val result: JsPromptResult,
  ) : PendingJsDialog
}

@SuppressLint("SetJavaScriptEnabled")
private fun configureModernWebView(
  webView: WebView,
  context: android.content.Context,
  desktopMode: Boolean,
  incognito: Boolean,
) {
  webView.layoutParams =
    ViewGroup.LayoutParams(
      ViewGroup.LayoutParams.MATCH_PARENT,
      ViewGroup.LayoutParams.MATCH_PARENT,
    )
  webView.setLayerType(View.LAYER_TYPE_HARDWARE, null)
  webView.isFocusable = true
  webView.isFocusableInTouchMode = true
  webView.overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS

  val cm = CookieManager.getInstance()
  cm.setAcceptCookie(true)
  cm.setAcceptThirdPartyCookies(webView, !incognito)

  val defaultUa = WebSettings.getDefaultUserAgent(context)
  webView.settings.apply {
    userAgentString = BrowserUrlHelper.buildModernUserAgent(defaultUa, desktopMode)
    javaScriptEnabled = true
    domStorageEnabled = true
    @Suppress("DEPRECATION")
    databaseEnabled = true
    allowFileAccess = false
    allowContentAccess = false
    @Suppress("DEPRECATION")
    allowFileAccessFromFileURLs = false
    @Suppress("DEPRECATION")
    allowUniversalAccessFromFileURLs = false
    mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
    javaScriptCanOpenWindowsAutomatically = true
    setSupportMultipleWindows(true)
    @Suppress("DEPRECATION")
    setGeolocationEnabled(false)
    useWideViewPort = true
    loadWithOverviewMode = true
    setSupportZoom(true)
    builtInZoomControls = true
    displayZoomControls = false
    textZoom = 100
    layoutAlgorithm = WebSettings.LayoutAlgorithm.TEXT_AUTOSIZING
    offscreenPreRaster = true
    mediaPlaybackRequiresUserGesture = false
    cacheMode = WebSettings.LOAD_DEFAULT
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      safeBrowsingEnabled = true
    }
  }
}

/**
 * Embedded modern & security-hardened web browser screen opened from the Server Hub.
 *
 * Security invariants:
 * - No JavaScript bridge (`addJavascriptInterface`) is registered.
 * - `allowFileAccess`, `allowContentAccess`, and `allowUniversalAccessFromFileURLs` stay disabled.
 * - SSL errors are strictly canceled (never bypassed).
 * - Only http/https URLs render inside the WebView; `intent://` & safe app deep-links sanitize
 *   `component`/`selector`, block self-package targets, and fall back to `browser_fallback_url`.
 * - Browser downloads write only inside canonical `<SharedRoot>/Downloads` with sanitized names.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun ServerHubBrowserScreen(
  localServerUrl: String,
  isServerRunning: Boolean,
  onBackToHub: () -> Unit,
) {
  val context = LocalContext.current
  val focusManager = LocalFocusManager.current
  val scope = rememberCoroutineScope()

  var urlInput by remember { mutableStateOf("") }
  var isUrlFieldFocused by remember { mutableStateOf(false) }
  var activeUrl by remember { mutableStateOf<String?>(null) }
  var pageTitle by remember { mutableStateOf("") }
  var loadProgress by remember { mutableIntStateOf(0) }
  var isLoading by remember { mutableStateOf(false) }
  var canGoBack by remember { mutableStateOf(false) }
  var canGoForward by remember { mutableStateOf(false) }
  var errorMessage by remember { mutableStateOf<String?>(null) }
  var infoBanner by remember { mutableStateOf<String?>(null) }
  var lastFailedUrl by remember { mutableStateOf<String?>(null) }
  var webViewRef by remember { mutableStateOf<WebView?>(null) }
  var webViewGeneration by remember { mutableIntStateOf(0) }
  var pendingUrlToLoad by remember { mutableStateOf<String?>(null) }
  var pendingLoadNonce by remember { mutableIntStateOf(0) }
  var customFullscreenView by remember { mutableStateOf<View?>(null) }
  var customFullscreenCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }
  var pendingFileChooserCallback by remember { mutableStateOf<ValueCallback<Array<Uri>>?>(null) }
  var popupWebView by remember { mutableStateOf<WebView?>(null) }
  var popupTitle by remember { mutableStateOf("") }
  var popupUrl by remember { mutableStateOf("") }
  var pendingJsDialog by remember { mutableStateOf<PendingJsDialog?>(null) }
  var jsPromptInput by remember { mutableStateOf("") }

  var bookmarks by remember { mutableStateOf(BrowserPreferences.getBookmarks(context)) }
  var history by remember { mutableStateOf(BrowserPreferences.getHistory(context)) }
  var incognitoEnabled by remember { mutableStateOf(BrowserPreferences.isIncognitoEnabled(context)) }
  var desktopMode by remember { mutableStateOf(false) }
  var appFocusMode by remember { mutableStateOf(false) }
  var showBookmarksSheet by remember { mutableStateOf(false) }
  var showFindBar by remember { mutableStateOf(false) }
  var findQuery by remember { mutableStateOf("") }
  var findMatchIndex by remember { mutableIntStateOf(0) }
  var findMatchTotal by remember { mutableIntStateOf(0) }
  var isDownloadingFile by remember { mutableStateOf(false) }

  val currentIncognito by rememberUpdatedState(incognitoEnabled)
  val currentDesktopMode by rememberUpdatedState(desktopMode)
  val currentActiveUrl by rememberUpdatedState(activeUrl)

  val fileChooserLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
      val callback = pendingFileChooserCallback
      pendingFileChooserCallback = null
      if (callback == null) return@rememberLauncherForActivityResult
      val data = result.data
      val uris =
        if (result.resultCode == Activity.RESULT_OK && data != null) {
          val clip = data.clipData
          if (clip != null && clip.itemCount > 0) {
            Array(clip.itemCount) { i -> clip.getItemAt(i).uri }
          } else {
            WebChromeClient.FileChooserParams.parseResult(result.resultCode, data)
          }
        } else {
          null
        }
      callback.onReceiveValue(uris)
    }

  fun closeCustomFullscreenView() {
    runCatching { customFullscreenCallback?.onCustomViewHidden() }
    customFullscreenCallback = null
    customFullscreenView = null
  }

  fun closePopupWebView() {
    popupWebView?.apply {
      stopLoading()
      destroy()
    }
    popupWebView = null
    popupTitle = ""
    popupUrl = ""
  }

  fun cancelPendingJsDialog() {
    when (val dlg = pendingJsDialog) {
      is PendingJsDialog.Alert -> runCatching { dlg.result.cancel() }
      is PendingJsDialog.Confirm -> runCatching { dlg.result.cancel() }
      is PendingJsDialog.Prompt -> runCatching { dlg.result.cancel() }
      null -> Unit
    }
    pendingJsDialog = null
  }

  fun closeFindBar() {
    showFindBar = false
    findQuery = ""
    findMatchIndex = 0
    findMatchTotal = 0
    webViewRef?.clearMatches()
  }

  fun goHome() {
    closeCustomFullscreenView()
    closePopupWebView()
    cancelPendingJsDialog()
    closeFindBar()
    appFocusMode = false
    webViewRef?.stopLoading()
    activeUrl = null
    pendingUrlToLoad = null
    pageTitle = ""
    urlInput = ""
    loadProgress = 0
    isLoading = false
    canGoBack = false
    canGoForward = false
    errorMessage = null
    lastFailedUrl = null
  }

  fun navigateToResolved(url: String) {
    focusManager.clearFocus()
    errorMessage = null
    lastFailedUrl = null
    urlInput = url
    activeUrl = url
    pendingUrlToLoad = url
    pendingLoadNonce += 1
    isLoading = true
    loadProgress = 10
  }

  fun handleWebIntentNavigation(
    rawUrl: String,
    targetView: WebView?,
    hasUserGesture: Boolean,
    isForMainFrame: Boolean,
  ) {
    val result =
      BrowserUrlHelper.decideIntentNavigation(
        rawUrl = rawUrl,
        currentPageUrl = currentActiveUrl,
        hostPackageName = context.packageName,
        hasUserGesture = hasUserGesture,
        isForMainFrame = isForMainFrame,
      ) { intent ->
        context.packageManager.resolveActivity(intent, 0) != null
      }
    when (result) {
      BrowserUrlHelper.WebIntentResolution.SuppressSilently -> Unit
      is BrowserUrlHelper.WebIntentResolution.LaunchExternal -> {
        runCatching { context.startActivity(result.intent) }.onFailure {
          errorMessage = "Could not open the external app for this link."
        }
      }
      is BrowserUrlHelper.WebIntentResolution.LoadFallback -> {
        if (targetView != null) {
          targetView.loadUrl(result.url)
        } else {
          navigateToResolved(result.url)
        }
      }
      is BrowserUrlHelper.WebIntentResolution.Blocked -> {
        errorMessage = result.reason
        lastFailedUrl = null
      }
    }
  }

  fun submitInput(raw: String) {
    when (val resolved = BrowserUrlHelper.resolveInput(raw)) {
      BrowserUrlHelper.UrlResolution.Empty -> Unit
      is BrowserUrlHelper.UrlResolution.Blocked -> {
        focusManager.clearFocus()
        errorMessage = resolved.reason
        lastFailedUrl = null
      }
      is BrowserUrlHelper.UrlResolution.Valid -> navigateToResolved(resolved.url)
    }
  }

  fun toggleCurrentBookmark() {
    val targetUrl = activeUrl ?: return
    val alreadySaved = bookmarks.any { it.url.equals(targetUrl, ignoreCase = true) }
    bookmarks =
      if (alreadySaved) {
        infoBanner = "Removed bookmark."
        BrowserPreferences.removeBookmarkByUrl(context, targetUrl)
      } else {
        val label = pageTitle.ifBlank { Uri.parse(targetUrl).host ?: targetUrl }
        infoBanner = "Saved bookmark & pinned to quick links."
        BrowserPreferences.addOrUpdateBookmark(context, label, targetUrl, pinnedQuickLink = true)
      }
  }

  fun toggleIncognito() {
    val next = !incognitoEnabled
    incognitoEnabled = next
    BrowserPreferences.setIncognitoEnabled(context, next)
    val cm = CookieManager.getInstance()
    webViewRef?.let { wv ->
      cm.setAcceptThirdPartyCookies(wv, !next)
      if (next) {
        cm.removeSessionCookies(null)
      }
      cm.flush()
    }
    infoBanner =
      if (next) "Private Mode ON: third-party cookies & visit history paused."
      else "Private Mode OFF."
  }

  fun toggleDesktopMode() {
    val next = !desktopMode
    desktopMode = next
    webViewRef?.let { wv ->
      val baseUa = WebSettings.getDefaultUserAgent(context)
      wv.settings.userAgentString = BrowserUrlHelper.buildModernUserAgent(baseUa, next)
      wv.settings.useWideViewPort = true
      wv.settings.loadWithOverviewMode = true
      wv.setInitialScale(0)
      if (activeUrl != null) {
        wv.reload()
      }
    }
    infoBanner = if (next) "Desktop site mode ON" else "Mobile site mode ON"
  }

  fun openInExternalBrowser() {
    val target = activeUrl ?: return
    val uri = runCatching { Uri.parse(target) }.getOrNull() ?: return
    if (!BrowserUrlHelper.isAllowedNavigationScheme(uri.scheme)) return
    runCatching {
      val viewIntent =
        Intent(Intent.ACTION_VIEW, uri).apply {
          addCategory(Intent.CATEGORY_BROWSABLE)
        }
      context.startActivity(viewIntent)
    }.onFailure {
      errorMessage = "No browser app found to open this link."
    }
  }

  LaunchedEffect(infoBanner) {
    if (infoBanner != null) {
      kotlinx.coroutines.delay(3_200L)
      infoBanner = null
    }
  }

  LaunchedEffect(customFullscreenView) {
    val activity = context as? Activity ?: return@LaunchedEffect
    val window = activity.window ?: return@LaunchedEffect
    val controller = WindowCompat.getInsetsController(window, window.decorView)
    if (customFullscreenView != null) {
      controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
      controller.hide(WindowInsetsCompat.Type.systemBars())
    } else {
      controller.show(WindowInsetsCompat.Type.systemBars())
    }
  }

  BackHandler {
    when {
      customFullscreenView != null -> closeCustomFullscreenView()
      popupWebView != null -> {
        val pv = popupWebView
        if (pv?.canGoBack() == true) pv.goBack() else closePopupWebView()
      }
      pendingJsDialog != null -> cancelPendingJsDialog()
      showBookmarksSheet -> showBookmarksSheet = false
      showFindBar -> closeFindBar()
      appFocusMode -> appFocusMode = false
      activeUrl != null && webViewRef?.canGoBack() == true -> webViewRef?.goBack()
      activeUrl != null -> goHome()
      else -> onBackToHub()
    }
  }

  DisposableEffect(Unit) {
    onDispose {
      val activity = context as? Activity
      val window = activity?.window
      if (window != null) {
        runCatching {
          WindowCompat.getInsetsController(window, window.decorView)
            .show(WindowInsetsCompat.Type.systemBars())
        }
      }
      closeCustomFullscreenView()
      closePopupWebView()
      cancelPendingJsDialog()
      pendingFileChooserCallback?.onReceiveValue(null)
      pendingFileChooserCallback = null
      webViewRef?.apply {
        stopLoading()
        if (currentIncognito) {
          clearCache(true)
          clearFormData()
          clearHistory()
          CookieManager.getInstance().removeSessionCookies(null)
        }
        destroy()
      }
      webViewRef = null
    }
  }

  val localServerLabel = stringResource(R.string.browser_shortcut_local_server)
  val shortcuts =
    remember(isServerRunning, localServerUrl, localServerLabel, bookmarks) {
      buildList {
        add(
          BrowserShortcut(
            id = "google",
            title = "Google",
            domainLabel = "google.com",
            url = "https://www.google.com/",
            icon = Icons.Outlined.Search,
          )
        )
        add(
          BrowserShortcut(
            id = "duckduckgo",
            title = "DuckDuckGo",
            domainLabel = "duckduckgo.com",
            url = "https://duckduckgo.com/",
            icon = Icons.Outlined.Public,
          )
        )
        add(
          BrowserShortcut(
            id = "youtube",
            title = "YouTube",
            domainLabel = "youtube.com",
            url = "https://m.youtube.com/",
            icon = Icons.Outlined.PlayCircleOutline,
          )
        )
        add(
          BrowserShortcut(
            id = "tiktok",
            title = "TikTok",
            domainLabel = "tiktok.com",
            url = "https://www.tiktok.com/",
            icon = Icons.Outlined.VideoLibrary,
          )
        )
        add(
          BrowserShortcut(
            id = "github",
            title = "GitHub",
            domainLabel = "github.com",
            url = "https://github.com/",
            icon = Icons.Outlined.Code,
          )
        )
        add(
          BrowserShortcut(
            id = "wikipedia",
            title = "Wikipedia",
            domainLabel = "wikipedia.org",
            url = "https://www.wikipedia.org/",
            icon = Icons.AutoMirrored.Outlined.MenuBook,
          )
        )
        if (isServerRunning && localServerUrl.isNotBlank()) {
          val hostLabel =
            runCatching {
              val parsed = Uri.parse(localServerUrl)
              "${parsed.host ?: "127.0.0.1"}:${parsed.port}"
            }.getOrDefault(localServerUrl)
          add(
            BrowserShortcut(
              id = "local_server",
              title = localServerLabel,
              domainLabel = hostLabel,
              url = localServerUrl,
              icon = Icons.Outlined.Storage,
            )
          )
        }
        bookmarks
          .filter { it.pinnedQuickLink }
          .take(8)
          .forEach { bm ->
            val domain = runCatching { Uri.parse(bm.url).host.orEmpty() }.getOrDefault(bm.url)
            add(
              BrowserShortcut(
                id = "bm_${bm.id}",
                title = bm.title,
                domainLabel = domain.ifBlank { bm.url },
                url = bm.url,
                icon = Icons.Filled.Bookmark,
              )
            )
          }
      }
    }

  val isCurrentBookmarked =
    remember(activeUrl, bookmarks) {
      val cur = activeUrl ?: return@remember false
      bookmarks.any { it.url.equals(cur, ignoreCase = true) }
    }
  val isCurrentHttps = BrowserUrlHelper.isSafeHttps(activeUrl)
  val isCurrentHttp = activeUrl?.startsWith("http://", ignoreCase = true) == true

  Surface(
    modifier = Modifier.fillMaxSize().testTag("hub_browser_screen"),
    color = MaterialTheme.colorScheme.background,
  ) {
    Box(
      modifier =
        Modifier.fillMaxSize()
          .windowInsetsPadding(WindowInsets.safeDrawing)
          .imePadding(),
    ) {
      Column(modifier = Modifier.fillMaxSize()) {
        // Top address bar + quick tool strip (collapsible in App Focus Mode)
        if (!appFocusMode || activeUrl == null) {
          Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            tonalElevation = 2.dp,
          ) {
            Column(modifier = Modifier.fillMaxWidth()) {
              Row(
                modifier =
                  Modifier.fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                IconButton(
                  onClick = onBackToHub,
                  modifier = Modifier.testTag("hub_browser_back_to_hub"),
                ) {
                  Icon(
                    imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                    contentDescription = stringResource(R.string.cd_browser_back_to_hub),
                    tint = MaterialTheme.colorScheme.onSurface,
                  )
                }

                Surface(
                  modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                  shape = RoundedCornerShape(24.dp),
                  color = MaterialTheme.colorScheme.surfaceContainerHigh,
                  border =
                    BorderStroke(
                      width = 1.dp,
                      color =
                        when {
                          incognitoEnabled -> MaterialTheme.colorScheme.tertiary
                          isUrlFieldFocused -> MaterialTheme.colorScheme.primary
                          else -> MaterialTheme.colorScheme.outlineVariant
                        },
                    ),
                ) {
                  Row(
                    modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    val leadingIcon =
                      when {
                        incognitoEnabled && (isUrlFieldFocused || activeUrl == null) -> Icons.Outlined.VisibilityOff
                        isUrlFieldFocused || activeUrl == null -> Icons.Outlined.Search
                        isCurrentHttps -> Icons.Outlined.Lock
                        isCurrentHttp -> Icons.Outlined.LockOpen
                        else -> Icons.Outlined.Public
                      }
                    val leadingTint =
                      when {
                        incognitoEnabled -> MaterialTheme.colorScheme.tertiary
                        !isUrlFieldFocused && isCurrentHttps -> MaterialTheme.colorScheme.tertiary
                        !isUrlFieldFocused && isCurrentHttp -> MaterialTheme.colorScheme.error
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                      }
                    val leadingDesc =
                      when {
                        !isUrlFieldFocused && isCurrentHttps ->
                          stringResource(R.string.cd_browser_secure_https)
                        !isUrlFieldFocused && isCurrentHttp ->
                          stringResource(R.string.cd_browser_unencrypted_http)
                        else -> null
                      }
                    Icon(
                      imageVector = leadingIcon,
                      contentDescription = leadingDesc,
                      tint = leadingTint,
                      modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(
                      modifier = Modifier.weight(1f).padding(vertical = 10.dp),
                      contentAlignment = Alignment.CenterStart,
                    ) {
                      if (urlInput.isEmpty()) {
                        Text(
                          text = stringResource(R.string.browser_url_placeholder),
                          style = MaterialTheme.typography.bodyMedium,
                          color = MaterialTheme.colorScheme.onSurfaceVariant,
                          maxLines = 1,
                          overflow = TextOverflow.Ellipsis,
                        )
                      }
                      BasicTextField(
                        value = urlInput,
                        onValueChange = { urlInput = it },
                        singleLine = true,
                        textStyle =
                          MaterialTheme.typography.bodyMedium.copy(
                            color = MaterialTheme.colorScheme.onSurface,
                          ),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        keyboardOptions =
                          KeyboardOptions(
                            keyboardType = KeyboardType.Uri,
                            imeAction = ImeAction.Go,
                          ),
                        keyboardActions = KeyboardActions(onGo = { submitInput(urlInput) }),
                        modifier =
                          Modifier.fillMaxWidth()
                            .onFocusChanged { focusState ->
                              isUrlFieldFocused = focusState.isFocused
                            }
                            .testTag("hub_browser_url_input"),
                      )
                    }
                    if (urlInput.isNotEmpty()) {
                      IconButton(
                        onClick = { urlInput = "" },
                        modifier = Modifier.testTag("hub_browser_clear_url"),
                      ) {
                        Icon(
                          imageVector = Icons.Outlined.Close,
                          contentDescription = stringResource(R.string.cd_browser_clear_url),
                          tint = MaterialTheme.colorScheme.onSurfaceVariant,
                          modifier = Modifier.size(18.dp),
                        )
                      }
                    }
                  }
                }

                if (activeUrl != null) {
                  IconButton(
                    onClick = { toggleCurrentBookmark() },
                    modifier = Modifier.testTag("hub_browser_bookmark_button"),
                  ) {
                    Icon(
                      imageVector =
                        if (isCurrentBookmarked) Icons.Filled.Bookmark
                        else Icons.Outlined.BookmarkBorder,
                      contentDescription = stringResource(R.string.cd_browser_bookmark),
                      tint =
                        if (isCurrentBookmarked) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                }

                IconButton(
                  onClick = {
                    if (isUrlFieldFocused || activeUrl == null) {
                      submitInput(urlInput)
                    } else {
                      val typed = urlInput.trim()
                      if (typed.isNotEmpty() && typed != activeUrl) {
                        submitInput(typed)
                      } else {
                        errorMessage = null
                        webViewRef?.reload()
                      }
                    }
                  },
                  modifier = Modifier.testTag("hub_browser_go_button"),
                ) {
                  Icon(
                    imageVector =
                      if (isUrlFieldFocused || activeUrl == null)
                        Icons.AutoMirrored.Outlined.ArrowForward
                      else Icons.Outlined.Refresh,
                    contentDescription =
                      if (isUrlFieldFocused || activeUrl == null)
                        stringResource(R.string.cd_browser_go)
                      else stringResource(R.string.cd_browser_reload),
                    tint = MaterialTheme.colorScheme.primary,
                  )
                }
              }

              // Secondary mode & utility strip
              Row(
                modifier =
                  Modifier.fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 10.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                FilterChip(
                  selected = incognitoEnabled,
                  onClick = { toggleIncognito() },
                  label = { Text("Private") },
                  leadingIcon = {
                    Icon(
                      Icons.Outlined.VisibilityOff,
                      contentDescription = stringResource(R.string.cd_browser_incognito),
                      modifier = Modifier.size(16.dp),
                    )
                  },
                  modifier = Modifier.heightIn(min = 48.dp).testTag("hub_browser_incognito_chip"),
                )
                FilterChip(
                  selected = desktopMode,
                  onClick = { toggleDesktopMode() },
                  label = { Text(stringResource(R.string.browser_desktop_mode_label)) },
                  leadingIcon = {
                    Icon(
                      Icons.Outlined.Computer,
                      contentDescription = stringResource(R.string.cd_browser_desktop_site),
                      modifier = Modifier.size(16.dp),
                    )
                  },
                  modifier = Modifier.heightIn(min = 48.dp).testTag("hub_browser_desktop_chip"),
                )
                if (activeUrl != null) {
                  FilterChip(
                    selected = appFocusMode,
                    onClick = { appFocusMode = !appFocusMode },
                    label = { Text(stringResource(R.string.browser_focus_mode_label)) },
                    leadingIcon = {
                      Icon(
                        imageVector = if (appFocusMode) Icons.Outlined.FullscreenExit else Icons.Outlined.Fullscreen,
                        contentDescription = stringResource(R.string.cd_browser_focus_mode),
                        modifier = Modifier.size(16.dp),
                      )
                    },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("hub_browser_focus_chip"),
                  )
                  FilterChip(
                    selected = showFindBar,
                    onClick = {
                      if (showFindBar) closeFindBar() else showFindBar = true
                    },
                    label = { Text("Find") },
                    leadingIcon = {
                      Icon(
                        Icons.Outlined.FindInPage,
                        contentDescription = stringResource(R.string.cd_browser_find),
                        modifier = Modifier.size(16.dp),
                      )
                    },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("hub_browser_find_chip"),
                  )
                }
                FilterChip(
                  selected = showBookmarksSheet,
                  onClick = {
                    bookmarks = BrowserPreferences.getBookmarks(context)
                    history = BrowserPreferences.getHistory(context)
                    showBookmarksSheet = true
                  },
                  label = { Text("Saved (${bookmarks.size})") },
                  leadingIcon = {
                    Icon(
                      Icons.Outlined.Bookmarks,
                      contentDescription = stringResource(R.string.cd_browser_bookmarks_history),
                      modifier = Modifier.size(16.dp),
                    )
                  },
                  modifier = Modifier.heightIn(min = 48.dp).testTag("hub_browser_library_chip"),
                )
              }

              if (isLoading && loadProgress in 1..99) {
                LinearProgressIndicator(
                  progress = { loadProgress / 100f },
                  modifier = Modifier.fillMaxWidth().height(3.dp),
                  color = MaterialTheme.colorScheme.primary,
                )
              } else {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
              }
            }
          }
        }

        // Incognito notice bar
        AnimatedVisibility(visible = incognitoEnabled) {
          Surface(
            modifier = Modifier.fillMaxWidth().testTag("hub_browser_incognito_banner"),
            color = MaterialTheme.colorScheme.tertiaryContainer,
          ) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(
                imageVector = Icons.Outlined.VisibilityOff,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onTertiaryContainer,
                modifier = Modifier.size(16.dp),
              )
              Text(
                text = stringResource(R.string.browser_incognito_banner),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onTertiaryContainer,
              )
            }
          }
        }

        // Find in Page bar
        AnimatedVisibility(visible = showFindBar && activeUrl != null) {
          Surface(
            modifier = Modifier.fillMaxWidth().testTag("hub_browser_find_bar"),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
          ) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              OutlinedTextField(
                value = findQuery,
                onValueChange = { q ->
                  findQuery = q
                  val wv = webViewRef
                  if (wv != null) {
                    if (q.isEmpty()) {
                      wv.clearMatches()
                      findMatchIndex = 0
                      findMatchTotal = 0
                    } else {
                      wv.findAllAsync(q)
                    }
                  }
                },
                placeholder = { Text(stringResource(R.string.browser_find_placeholder)) },
                singleLine = true,
                modifier = Modifier.weight(1f).testTag("hub_browser_find_input"),
              )
              Text(
                text =
                  if (findMatchTotal > 0) "${findMatchIndex + 1}/$findMatchTotal"
                  else if (findQuery.isNotEmpty()) "0/0"
                  else "",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              IconButton(
                onClick = { webViewRef?.findNext(false) },
                enabled = findQuery.isNotEmpty(),
                modifier = Modifier.testTag("hub_browser_find_prev"),
              ) {
                Icon(Icons.Outlined.KeyboardArrowUp, contentDescription = stringResource(R.string.browser_find_prev))
              }
              IconButton(
                onClick = { webViewRef?.findNext(true) },
                enabled = findQuery.isNotEmpty(),
                modifier = Modifier.testTag("hub_browser_find_next"),
              ) {
                Icon(Icons.Outlined.KeyboardArrowDown, contentDescription = stringResource(R.string.browser_find_next))
              }
              IconButton(
                onClick = { closeFindBar() },
                modifier = Modifier.testTag("hub_browser_find_close"),
              ) {
                Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.browser_find_close))
              }
            }
          }
        }

        // Info / Download status banner
        AnimatedVisibility(visible = infoBanner != null || isDownloadingFile) {
          Surface(
            modifier = Modifier.fillMaxWidth().testTag("hub_browser_info_banner"),
            color = MaterialTheme.colorScheme.primaryContainer,
          ) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(
                imageVector = Icons.Outlined.Download,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(18.dp),
              )
              Text(
                text = infoBanner ?: "Downloading file to Shared Downloads…",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.weight(1f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
        }

        // Inline error / blocked link banner
        AnimatedVisibility(visible = errorMessage != null) {
          val msg = errorMessage.orEmpty()
          Surface(
            modifier = Modifier.fillMaxWidth().testTag("hub_browser_error_banner"),
            color = MaterialTheme.colorScheme.errorContainer,
          ) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(
                imageVector = Icons.Outlined.WarningAmber,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.size(18.dp),
              )
              Text(
                text = msg,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.weight(1f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
              )
              if (lastFailedUrl != null) {
                TextButton(
                  onClick = {
                    val retryUrl = lastFailedUrl
                    if (retryUrl != null) navigateToResolved(retryUrl)
                  },
                  modifier = Modifier.heightIn(min = 48.dp).testTag("hub_browser_retry_button"),
                ) {
                  Text(
                    text = stringResource(R.string.browser_action_retry),
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    fontWeight = FontWeight.Bold,
                  )
                }
              }
              IconButton(
                onClick = {
                  errorMessage = null
                  lastFailedUrl = null
                },
                modifier = Modifier.testTag("hub_browser_dismiss_error"),
              ) {
                Icon(
                  imageVector = Icons.Outlined.Close,
                  contentDescription = stringResource(R.string.action_dismiss),
                  tint = MaterialTheme.colorScheme.onErrorContainer,
                  modifier = Modifier.size(18.dp),
                )
              }
            }
          }
        }

        // Content area: Start Page or Embedded WebView
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
          val urlToRender = activeUrl
          if (urlToRender == null) {
            BrowserStartPage(
              shortcuts = shortcuts,
              onSelectShortcut = { navigateToResolved(it.url) },
            )
          } else {
            key(webViewGeneration) {
              var lastAppliedNonce by remember { mutableIntStateOf(0) }
              AndroidView(
                modifier = Modifier.fillMaxSize().testTag("hub_browser_webview"),
                factory = { ctx ->
                  WebView(ctx).apply {
                    configureModernWebView(
                      webView = this,
                      context = ctx,
                      desktopMode = currentDesktopMode,
                      incognito = currentIncognito,
                    )

                    setFindListener { activeOrdinal, numberOfMatches, _ ->
                      findMatchIndex = activeOrdinal
                      findMatchTotal = numberOfMatches
                    }

                    setDownloadListener { dlUrl, userAgent, contentDisposition, mimetype, _ ->
                      val scheme = runCatching { Uri.parse(dlUrl).scheme?.lowercase() }.getOrNull()
                      val rootDir = ServerPreferences(ctx).getRootDirectory()
                      if (scheme == "data") {
                        isDownloadingFile = true
                        infoBanner = "Saving exported file to ${rootDir.name}/Downloads…"
                        scope.launch {
                          val res =
                            withContext(Dispatchers.IO) {
                              BrowserPreferences.saveDataUriDownloadToSharedDownloads(
                                dataUri = dlUrl,
                                rootDir = rootDir,
                                mimeTypeHint = mimetype,
                                contentDisposition = contentDisposition,
                              )
                            }
                          isDownloadingFile = false
                          infoBanner = res.message
                        }
                        return@setDownloadListener
                      }
                      if (scheme != "http" && scheme != "https") {
                        infoBanner = "Only HTTP/HTTPS or exported data links can be saved directly to Downloads."
                        return@setDownloadListener
                      }
                      val cookieHdr = runCatching { CookieManager.getInstance().getCookie(dlUrl) }.getOrNull()
                      isDownloadingFile = true
                      infoBanner = "Downloading to ${rootDir.name}/Downloads…"
                      scope.launch {
                        val res =
                          withContext(Dispatchers.IO) {
                            BrowserPreferences.downloadUrlToSharedDownloads(
                              url = dlUrl,
                              rootDir = rootDir,
                              userAgent = userAgent ?: settings.userAgentString,
                              contentDisposition = contentDisposition,
                              mimeType = mimetype,
                              cookieHeader = cookieHdr,
                            )
                          }
                        isDownloadingFile = false
                        infoBanner = res.message
                      }
                    }

                    webChromeClient =
                      object : WebChromeClient() {
                        override fun onProgressChanged(view: WebView?, newProgress: Int) {
                          loadProgress = newProgress
                          isLoading = newProgress in 1..99
                        }

                        override fun onReceivedTitle(view: WebView?, title: String?) {
                          pageTitle = title.orEmpty()
                        }

                        override fun onJsAlert(
                          view: WebView?,
                          url: String?,
                          message: String?,
                          result: JsResult?,
                        ): Boolean {
                          val r = result ?: return false
                          cancelPendingJsDialog()
                          pendingJsDialog = PendingJsDialog.Alert(message.orEmpty(), r)
                          return true
                        }

                        override fun onJsConfirm(
                          view: WebView?,
                          url: String?,
                          message: String?,
                          result: JsResult?,
                        ): Boolean {
                          val r = result ?: return false
                          cancelPendingJsDialog()
                          pendingJsDialog = PendingJsDialog.Confirm(message.orEmpty(), r)
                          return true
                        }

                        override fun onJsPrompt(
                          view: WebView?,
                          url: String?,
                          message: String?,
                          defaultValue: String?,
                          result: JsPromptResult?,
                        ): Boolean {
                          val r = result ?: return false
                          cancelPendingJsDialog()
                          jsPromptInput = defaultValue.orEmpty()
                          pendingJsDialog =
                            PendingJsDialog.Prompt(
                              message = message.orEmpty(),
                              defaultValue = defaultValue.orEmpty(),
                              result = r,
                            )
                          return true
                        }

                        override fun onCreateWindow(
                          view: WebView?,
                          isDialog: Boolean,
                          isUserGesture: Boolean,
                          resultMsg: Message?,
                        ): Boolean {
                          val hit = runCatching { view?.hitTestResult }.getOrNull()
                          val hitExtra = hit?.extra?.trim().orEmpty()
                          if (
                            !isDialog &&
                            (hit?.type == WebView.HitTestResult.SRC_ANCHOR_TYPE ||
                              hit?.type == WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE) &&
                            hitExtra.isNotBlank()
                          ) {
                            val hitScheme = runCatching { Uri.parse(hitExtra).scheme }.getOrNull()
                            if (BrowserUrlHelper.isAllowedNavigationScheme(hitScheme)) {
                              navigateToResolved(hitExtra)
                              return false
                            }
                          }
                          val transport = resultMsg?.obj as? WebView.WebViewTransport ?: return false
                          val hostView = view ?: return false
                          val popup =
                            WebView(hostView.context).apply {
                              configureModernWebView(
                                webView = this,
                                context = hostView.context,
                                desktopMode = currentDesktopMode,
                                incognito = currentIncognito,
                              )
                              webChromeClient =
                                object : WebChromeClient() {
                                  override fun onReceivedTitle(v: WebView?, title: String?) {
                                    popupTitle = title.orEmpty()
                                  }

                                  override fun onCloseWindow(window: WebView?) {
                                    closePopupWebView()
                                  }
                                }
                              webViewClient =
                                object : WebViewClient() {
                                  override fun shouldOverrideUrlLoading(
                                    pv: WebView?,
                                    request: WebResourceRequest?,
                                  ): Boolean {
                                    val uri = request?.url ?: return true
                                    val scheme = uri.scheme
                                    if (request.isForMainFrame == false && BrowserUrlHelper.isSubframeAllowedScheme(scheme)) {
                                      return false
                                    }
                                    if (BrowserUrlHelper.isAllowedNavigationScheme(scheme)) {
                                      popupUrl = uri.toString()
                                      return false
                                    }
                                    handleWebIntentNavigation(
                                      rawUrl = uri.toString(),
                                      targetView = pv,
                                      hasUserGesture = request.hasGesture(),
                                      isForMainFrame = request.isForMainFrame,
                                    )
                                    return true
                                  }

                                  override fun onPageFinished(pv: WebView?, url: String?) {
                                    if (!url.isNullOrBlank()) {
                                      popupUrl = url
                                    }
                                  }

                                  override fun onReceivedSslError(
                                    pv: WebView?,
                                    handler: SslErrorHandler?,
                                    error: SslError?,
                                  ) {
                                    handler?.cancel()
                                    closePopupWebView()
                                    errorMessage = "Popup blocked: security certificate is not trusted."
                                  }
                                }
                            }
                          closePopupWebView()
                          popupUrl = ""
                          popupTitle = ""
                          popupWebView = popup
                          transport.webView = popup
                          resultMsg.sendToTarget()
                          return true
                        }

                        override fun onShowFileChooser(
                          webView: WebView?,
                          filePathCallback: ValueCallback<Array<Uri>>?,
                          fileChooserParams: FileChooserParams?,
                        ): Boolean {
                          pendingFileChooserCallback?.onReceiveValue(null)
                          pendingFileChooserCallback = filePathCallback
                          val intent =
                            runCatching { fileChooserParams?.createIntent() }.getOrNull()
                              ?: Intent(Intent.ACTION_GET_CONTENT).apply {
                                addCategory(Intent.CATEGORY_OPENABLE)
                                type = "*/*"
                              }
                          return runCatching {
                            fileChooserLauncher.launch(intent)
                            true
                          }.getOrElse {
                            pendingFileChooserCallback = null
                            filePathCallback?.onReceiveValue(null)
                            false
                          }
                        }

                        override fun onPermissionRequest(request: PermissionRequest?) {
                          if (request == null) return
                          val protectedMedia =
                            request.resources.filter {
                              it == PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID
                            }
                          if (protectedMedia.isNotEmpty()) {
                            request.grant(protectedMedia.toTypedArray())
                          } else {
                            request.deny()
                          }
                        }

                        override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                          if (view == null) {
                            callback?.onCustomViewHidden()
                            return
                          }
                          customFullscreenCallback?.onCustomViewHidden()
                          customFullscreenView = view
                          customFullscreenCallback = callback
                        }

                        override fun onHideCustomView() {
                          customFullscreenCallback = null
                          customFullscreenView = null
                        }
                      }

                    webViewClient =
                      object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(
                          view: WebView?,
                          request: WebResourceRequest?,
                        ): Boolean {
                          val uri = request?.url ?: return true
                          val scheme = uri.scheme
                          if (request.isForMainFrame == false && BrowserUrlHelper.isSubframeAllowedScheme(scheme)) {
                            return false
                          }
                          if (BrowserUrlHelper.isAllowedNavigationScheme(scheme)) {
                            return false
                          }
                          handleWebIntentNavigation(
                            rawUrl = uri.toString(),
                            targetView = view,
                            hasUserGesture = request.hasGesture(),
                            isForMainFrame = request.isForMainFrame,
                          )
                          return true
                        }

                        override fun onPageStarted(
                          view: WebView?,
                          url: String?,
                          favicon: Bitmap?,
                        ) {
                          if (!url.isNullOrBlank()) {
                            activeUrl = url
                            if (!isUrlFieldFocused) {
                              urlInput = url
                            }
                          }
                          isLoading = true
                          canGoBack = view?.canGoBack() == true
                          canGoForward = view?.canGoForward() == true
                        }

                        override fun onPageFinished(view: WebView?, url: String?) {
                          isLoading = false
                          loadProgress = 100
                          if (!url.isNullOrBlank()) {
                            activeUrl = url
                            if (!isUrlFieldFocused) {
                              urlInput = url
                            }
                          }
                          val resolvedTitle = view?.title.orEmpty()
                          pageTitle = resolvedTitle
                          canGoBack = view?.canGoBack() == true
                          canGoForward = view?.canGoForward() == true
                          if (!currentIncognito && !url.isNullOrBlank() && BrowserUrlHelper.isAllowedNavigationScheme(Uri.parse(url).scheme)) {
                            history = BrowserPreferences.recordHistoryVisit(ctx, resolvedTitle, url)
                          }
                        }

                        override fun onReceivedError(
                          view: WebView?,
                          request: WebResourceRequest?,
                          error: WebResourceError?,
                        ) {
                          if (request?.isForMainFrame == true) {
                            val code = error?.errorCode ?: 0
                            val desc = error?.description?.toString().orEmpty()
                            if (
                              code == ERROR_UNSUPPORTED_SCHEME ||
                              desc.contains("ERR_ABORTED", ignoreCase = true)
                            ) {
                              return
                            }
                            isLoading = false
                            errorMessage =
                              if (desc.isNotBlank()) "Could not load page: $desc"
                              else "Could not load this website."
                            lastFailedUrl = request.url?.toString()
                          }
                        }

                        override fun onReceivedSslError(
                          view: WebView?,
                          handler: SslErrorHandler?,
                          error: SslError?,
                        ) {
                          handler?.cancel()
                          isLoading = false
                          errorMessage = "Connection blocked: security certificate is not trusted."
                          lastFailedUrl = error?.url
                        }

                        override fun onRenderProcessGone(
                          view: WebView?,
                          detail: RenderProcessGoneDetail?,
                        ): Boolean {
                          isLoading = false
                          val crashed = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && detail?.didCrash() == true
                          errorMessage =
                            if (crashed) "Web page ran out of memory or crashed. Tap Retry to reload."
                            else "Web page renderer restarted. Tap Retry to reload."
                          lastFailedUrl = currentActiveUrl
                          if (view === webViewRef) {
                            webViewRef = null
                          }
                          runCatching { view?.destroy() }
                          webViewGeneration += 1
                          return true
                        }
                      }

                    lastAppliedNonce = pendingLoadNonce
                    loadUrl(pendingUrlToLoad ?: urlToRender)
                    webViewRef = this
                  }
                },
                update = { wv ->
                  CookieManager.getInstance().setAcceptThirdPartyCookies(wv, !currentIncognito)
                  val target = pendingUrlToLoad
                  if (target != null && lastAppliedNonce != pendingLoadNonce) {
                    lastAppliedNonce = pendingLoadNonce
                    wv.loadUrl(target)
                  }
                },
                onRelease = { wv ->
                  wv.stopLoading()
                  wv.destroy()
                  if (webViewRef === wv) {
                    webViewRef = null
                  }
                },
              )
            }
          }

          if (appFocusMode && activeUrl != null) {
            Surface(
              modifier =
                Modifier.align(Alignment.TopEnd)
                  .padding(10.dp)
                  .heightIn(min = 48.dp)
                  .clip(RoundedCornerShape(24.dp))
                  .clickable { appFocusMode = false }
                  .testTag("hub_browser_exit_focus_pill"),
              shape = RoundedCornerShape(24.dp),
              color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.88f),
              border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
              shadowElevation = 4.dp,
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                Icon(
                  imageVector = Icons.Outlined.FullscreenExit,
                  contentDescription = stringResource(R.string.browser_exit_focus),
                  tint = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.size(18.dp),
                )
                Text(
                  text = stringResource(R.string.browser_exit_focus),
                  style = MaterialTheme.typography.labelMedium,
                  fontWeight = FontWeight.SemiBold,
                )
              }
            }
          }
        }

        // Bottom navigation bar (collapsible in App Focus Mode)
        if (!appFocusMode || activeUrl == null) {
          Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            tonalElevation = 2.dp,
          ) {
            Column(modifier = Modifier.fillMaxWidth()) {
              HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
              Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                IconButton(
                  onClick = { webViewRef?.goBack() },
                  enabled = activeUrl != null && canGoBack,
                  modifier = Modifier.testTag("hub_browser_nav_back"),
                ) {
                  Icon(
                    imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                    contentDescription = stringResource(R.string.cd_browser_back),
                  )
                }
                IconButton(
                  onClick = { webViewRef?.goForward() },
                  enabled = activeUrl != null && canGoForward,
                  modifier = Modifier.testTag("hub_browser_nav_forward"),
                ) {
                  Icon(
                    imageVector = Icons.AutoMirrored.Outlined.ArrowForward,
                    contentDescription = stringResource(R.string.cd_browser_forward),
                  )
                }
                IconButton(
                  onClick = { goHome() },
                  modifier = Modifier.testTag("hub_browser_nav_home"),
                ) {
                  Icon(
                    imageVector = Icons.Outlined.Home,
                    contentDescription = stringResource(R.string.cd_browser_home),
                  )
                }
                IconButton(
                  onClick = {
                    if (isLoading) {
                      webViewRef?.stopLoading()
                      isLoading = false
                    } else if (activeUrl != null) {
                      errorMessage = null
                      webViewRef?.reload()
                    }
                  },
                  enabled = activeUrl != null,
                  modifier = Modifier.testTag("hub_browser_nav_reload"),
                ) {
                  Icon(
                    imageVector = if (isLoading) Icons.Outlined.Close else Icons.Outlined.Refresh,
                    contentDescription =
                      if (isLoading) stringResource(R.string.cd_browser_stop)
                      else stringResource(R.string.cd_browser_reload),
                  )
                }
                IconButton(
                  onClick = { openInExternalBrowser() },
                  enabled = activeUrl != null,
                  modifier = Modifier.testTag("hub_browser_nav_external"),
                ) {
                  Icon(
                    imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                    contentDescription = stringResource(R.string.cd_browser_open_external),
                  )
                }
              }
            }
          }
        }
      }

      // Interactive OAuth / window.open() modal overlay
      val activePopup = popupWebView
      if (activePopup != null) {
        Surface(
          modifier =
            Modifier.fillMaxSize()
              .padding(8.dp)
              .zIndex(4f)
              .testTag("hub_browser_popup_overlay"),
          shape = RoundedCornerShape(18.dp),
          color = MaterialTheme.colorScheme.surface,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
          shadowElevation = 10.dp,
        ) {
          Column(modifier = Modifier.fillMaxSize()) {
            Row(
              modifier =
                Modifier.fillMaxWidth()
                  .background(MaterialTheme.colorScheme.surfaceContainerLow)
                  .padding(horizontal = 12.dp, vertical = 6.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(
                imageVector = Icons.Outlined.Public,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
              )
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = popupTitle.ifBlank { stringResource(R.string.browser_popup_title) },
                  style = MaterialTheme.typography.titleSmall,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                if (popupUrl.isNotBlank()) {
                  Text(
                    text = popupUrl,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
              }
              IconButton(
                onClick = { closePopupWebView() },
                modifier = Modifier.testTag("hub_browser_popup_close"),
              ) {
                Icon(
                  imageVector = Icons.Outlined.Close,
                  contentDescription = stringResource(R.string.action_close),
                )
              }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            AndroidView(
              modifier = Modifier.weight(1f).fillMaxWidth(),
              factory = { activePopup },
            )
          }
        }
      }

      // Fullscreen video container
      val fullscreenView = customFullscreenView
      if (fullscreenView != null) {
        Box(
          modifier =
            Modifier.fillMaxSize()
              .background(Color.Black)
              .zIndex(5f)
              .testTag("hub_browser_fullscreen_video"),
        ) {
          AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
              FrameLayout(ctx).apply {
                (fullscreenView.parent as? ViewGroup)?.removeView(fullscreenView)
                addView(
                  fullscreenView,
                  FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT,
                  ),
                )
              }
            },
          )
          Surface(
            modifier =
              Modifier.align(Alignment.TopEnd)
                .padding(12.dp)
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(24.dp))
                .clickable { closeCustomFullscreenView() }
                .testTag("hub_browser_exit_fullscreen_video"),
            shape = RoundedCornerShape(24.dp),
            color = Color.Black.copy(alpha = 0.65f),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f)),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Icon(
                imageVector = Icons.Outlined.FullscreenExit,
                contentDescription = stringResource(R.string.browser_exit_fullscreen),
                tint = Color.White,
                modifier = Modifier.size(18.dp),
              )
              Text(
                text = stringResource(R.string.browser_exit_fullscreen),
                style = MaterialTheme.typography.labelMedium,
                color = Color.White,
              )
            }
          }
        }
      }
    }
  }

  when (val dlg = pendingJsDialog) {
    is PendingJsDialog.Alert -> {
      AlertDialog(
        onDismissRequest = {
          runCatching { dlg.result.confirm() }
          pendingJsDialog = null
        },
        title = { Text(pageTitle.ifBlank { activeUrl ?: "Page Notice" }, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        text = { Text(dlg.message) },
        confirmButton = {
          TextButton(
            onClick = {
              runCatching { dlg.result.confirm() }
              pendingJsDialog = null
            },
            modifier = Modifier.heightIn(min = 48.dp),
          ) {
            Text("OK")
          }
        },
      )
    }
    is PendingJsDialog.Confirm -> {
      AlertDialog(
        onDismissRequest = {
          runCatching { dlg.result.cancel() }
          pendingJsDialog = null
        },
        title = { Text(pageTitle.ifBlank { activeUrl ?: "Confirm Action" }, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        text = { Text(dlg.message) },
        confirmButton = {
          TextButton(
            onClick = {
              runCatching { dlg.result.confirm() }
              pendingJsDialog = null
            },
            modifier = Modifier.heightIn(min = 48.dp),
          ) {
            Text("Confirm")
          }
        },
        dismissButton = {
          TextButton(
            onClick = {
              runCatching { dlg.result.cancel() }
              pendingJsDialog = null
            },
            modifier = Modifier.heightIn(min = 48.dp),
          ) {
            Text("Cancel")
          }
        },
      )
    }
    is PendingJsDialog.Prompt -> {
      AlertDialog(
        onDismissRequest = {
          runCatching { dlg.result.cancel() }
          pendingJsDialog = null
        },
        title = { Text(pageTitle.ifBlank { activeUrl ?: "Page Prompt" }, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        text = {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (dlg.message.isNotBlank()) {
              Text(dlg.message)
            }
            OutlinedTextField(
              value = jsPromptInput,
              onValueChange = { jsPromptInput = it },
              singleLine = true,
              modifier = Modifier.fillMaxWidth(),
            )
          }
        },
        confirmButton = {
          TextButton(
            onClick = {
              runCatching { dlg.result.confirm(jsPromptInput) }
              pendingJsDialog = null
            },
            modifier = Modifier.heightIn(min = 48.dp),
          ) {
            Text("OK")
          }
        },
        dismissButton = {
          TextButton(
            onClick = {
              runCatching { dlg.result.cancel() }
              pendingJsDialog = null
            },
            modifier = Modifier.heightIn(min = 48.dp),
          ) {
            Text("Cancel")
          }
        },
      )
    }
    null -> Unit
  }

  if (showBookmarksSheet) {
    BrowserLibraryDialog(
      bookmarks = bookmarks,
      history = history,
      onOpenUrl = { url ->
        showBookmarksSheet = false
        navigateToResolved(url)
      },
      onTogglePin = { id ->
        bookmarks = BrowserPreferences.toggleQuickLinkPin(context, id)
      },
      onDeleteBookmark = { id ->
        bookmarks = BrowserPreferences.removeBookmarkById(context, id)
      },
      onDeleteHistory = { id ->
        history = BrowserPreferences.removeHistoryItem(context, id)
      },
      onClearHistory = {
        BrowserPreferences.clearHistory(context)
        history = emptyList()
      },
      onDismiss = { showBookmarksSheet = false },
    )
  }
}

@Composable
private fun BrowserLibraryDialog(
  bookmarks: List<BrowserBookmark>,
  history: List<BrowserHistoryEntry>,
  onOpenUrl: (String) -> Unit,
  onTogglePin: (String) -> Unit,
  onDeleteBookmark: (String) -> Unit,
  onDeleteHistory: (String) -> Unit,
  onClearHistory: () -> Unit,
  onDismiss: () -> Unit,
) {
  var selectedTab by remember { mutableIntStateOf(0) }
  AlertDialog(
    onDismissRequest = onDismiss,
    modifier = Modifier.testTag("hub_browser_library_dialog"),
    title = {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        FilterChip(
          selected = selectedTab == 0,
          onClick = { selectedTab = 0 },
          label = { Text(stringResource(R.string.browser_bookmarks_tab) + " (${bookmarks.size})") },
          modifier = Modifier.heightIn(min = 48.dp).testTag("hub_browser_tab_bookmarks"),
        )
        FilterChip(
          selected = selectedTab == 1,
          onClick = { selectedTab = 1 },
          label = { Text(stringResource(R.string.browser_history_tab) + " (${history.size})") },
          modifier = Modifier.heightIn(min = 48.dp).testTag("hub_browser_tab_history"),
        )
      }
    },
    text = {
      Column(
        modifier = Modifier.fillMaxWidth().heightIn(max = 380.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        if (selectedTab == 0) {
          if (bookmarks.isEmpty()) {
            Text(
              text = stringResource(R.string.browser_empty_bookmarks),
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
              items(bookmarks, key = { it.id }) { item ->
                Surface(
                  shape = RoundedCornerShape(12.dp),
                  color = MaterialTheme.colorScheme.surfaceContainer,
                  modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable {
                    onOpenUrl(item.url)
                  },
                ) {
                  Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Column(modifier = Modifier.weight(1f)) {
                      Text(
                        text = item.title,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                      )
                      Text(
                        text = item.url,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                      )
                    }
                    IconButton(onClick = { onTogglePin(item.id) }) {
                      Icon(
                        imageVector = Icons.Outlined.PushPin,
                        contentDescription =
                          if (item.pinnedQuickLink) stringResource(R.string.browser_unpin_quick_link)
                          else stringResource(R.string.browser_pin_quick_link),
                        tint =
                          if (item.pinnedQuickLink) MaterialTheme.colorScheme.primary
                          else MaterialTheme.colorScheme.onSurfaceVariant,
                      )
                    }
                    IconButton(onClick = { onDeleteBookmark(item.id) }) {
                      Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = "Delete bookmark",
                      )
                    }
                  }
                }
              }
            }
          }
        } else {
          if (history.isEmpty()) {
            Text(
              text = stringResource(R.string.browser_empty_history),
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          } else {
            LazyColumn(
              modifier = Modifier.weight(1f, fill = false),
              verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              items(history, key = { it.id }) { h ->
                Surface(
                  shape = RoundedCornerShape(12.dp),
                  color = MaterialTheme.colorScheme.surfaceContainer,
                  modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable {
                    onOpenUrl(h.url)
                  },
                ) {
                  Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Column(modifier = Modifier.weight(1f)) {
                      Text(
                        text = h.title,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                      )
                      Text(
                        text = h.url,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                      )
                    }
                    IconButton(onClick = { onDeleteHistory(h.id) }) {
                      Icon(Icons.Outlined.DeleteOutline, contentDescription = "Remove visit")
                    }
                  }
                }
              }
            }
          }
        }
      }
    },
    confirmButton = {
      if (selectedTab == 1 && history.isNotEmpty()) {
        TextButton(
          onClick = onClearHistory,
          modifier = Modifier.heightIn(min = 48.dp).testTag("hub_browser_clear_history"),
        ) {
          Text(stringResource(R.string.browser_clear_history))
        }
      }
    },
    dismissButton = {
      TextButton(
        onClick = onDismiss,
        modifier = Modifier.heightIn(min = 48.dp),
      ) {
        Text(stringResource(R.string.action_close))
      }
    },
  )
}

@Composable
private fun BrowserStartPage(
  shortcuts: List<BrowserShortcut>,
  onSelectShortcut: (BrowserShortcut) -> Unit,
) {
  Box(
    modifier = Modifier.fillMaxSize(),
    contentAlignment = Alignment.TopCenter,
  ) {
    Column(
      modifier =
        Modifier.widthIn(max = 600.dp)
          .fillMaxSize()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 20.dp, vertical = 24.dp),
      verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.primaryContainer,
            modifier = Modifier.size(44.dp),
          ) {
            Box(contentAlignment = Alignment.Center) {
              Icon(
                imageVector = Icons.Outlined.Language,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(24.dp),
              )
            }
          }
          Column {
            Text(
              text = stringResource(R.string.browser_title),
              style = MaterialTheme.typography.titleLarge,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
              text = stringResource(R.string.browser_start_subtitle),
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }

      Text(
        text = stringResource(R.string.browser_quick_links),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        letterSpacing = 1.2.sp,
      )

      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        shortcuts.chunked(2).forEach { pair ->
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            pair.forEach { shortcut ->
              Surface(
                modifier =
                  Modifier.weight(1f)
                    .heightIn(min = 68.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .clickable { onSelectShortcut(shortcut) }
                    .testTag("hub_browser_shortcut_${shortcut.id}"),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                  Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                    modifier = Modifier.size(36.dp),
                  ) {
                    Box(contentAlignment = Alignment.Center) {
                      Icon(
                        imageVector = shortcut.icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                      )
                    }
                  }
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      text = shortcut.title,
                      style = MaterialTheme.typography.titleSmall,
                      fontWeight = FontWeight.SemiBold,
                      color = MaterialTheme.colorScheme.onSurface,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                      text = shortcut.domainLabel,
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                  }
                }
              }
            }
            if (pair.size == 1) {
              Spacer(modifier = Modifier.weight(1f))
            }
          }
        }
      }

      Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
      ) {
        Row(
          modifier = Modifier.padding(14.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Icon(
            imageVector = Icons.Outlined.Lock,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.tertiary,
            modifier = Modifier.size(18.dp),
          )
          Text(
            text = stringResource(R.string.browser_safety_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }
  }
}
