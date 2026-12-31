package com.example.ui.hub

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.net.http.SslError
import android.os.Build
import android.print.PrintAttributes
import android.print.PrintManager
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import android.os.Message
import android.view.View
import android.view.ViewGroup
import android.webkit.ConsoleMessage
import android.webkit.CookieManager
import android.webkit.GeolocationPermissions
import android.webkit.JsPromptResult
import android.webkit.JsResult
import android.webkit.PermissionRequest
import android.webkit.RenderProcessGoneDetail
import android.webkit.SslErrorHandler
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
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
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Computer
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.DragHandle
import androidx.compose.material.icons.outlined.FindInPage
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.FullscreenExit
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.PlayCircleOutline
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material.icons.outlined.Tab
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material.icons.outlined.ViewAgenda
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.WarningAmber
import com.example.ui.mouseBackForwardNavigation
import com.example.ui.mouseDragToScroll
import com.example.ui.mouseDragToScrollLazy
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import com.example.LanFileBoxApp
import com.example.R
import com.example.ServerPreferences
import com.example.lanfilebox.hub.BrowserAdBlocker
import com.example.lanfilebox.hub.BrowserBookmark
import com.example.lanfilebox.hub.BrowserDiagnostics
import com.example.lanfilebox.hub.BrowserDiagnosticsSnapshot
import com.example.lanfilebox.hub.BrowserDownloadManager
import com.example.lanfilebox.hub.BrowserDownloadStatus
import com.example.lanfilebox.hub.BrowserHistoryEntry
import com.example.lanfilebox.hub.BrowserIntentOutcome
import com.example.lanfilebox.hub.BrowserPermissionCoordinator
import com.example.lanfilebox.hub.BrowserPreferences
import com.example.lanfilebox.hub.BrowserSiteCompatibilityPolicy
import com.example.lanfilebox.hub.BrowserUrlHelper
import com.example.lanfilebox.hub.BrowserWebViewBoundary
import com.example.lanfilebox.hub.BrowserWebViewConfig
import com.example.lanfilebox.hub.WebPermissionOutcome
import java.io.File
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

private fun destroyWebViewSafely(webView: WebView?) {
  val wv = webView ?: return
  runCatching { wv.stopLoading() }
  runCatching { wv.webChromeClient = null }
  runCatching { wv.webViewClient = WebViewClient() }
  runCatching { (wv.parent as? ViewGroup)?.removeView(wv) }
  runCatching { wv.removeAllViews() }
  runCatching { wv.destroy() }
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
  initialUrl: String? = null,
  onOpenDownloadsFolder: (() -> Unit)? = null,
  onBackToHub: () -> Unit,
) {
  val context = LocalContext.current
  val focusManager = LocalFocusManager.current
  val lifecycleOwner = LocalLifecycleOwner.current
  val toolbarColorArgb = MaterialTheme.colorScheme.surfaceContainerLow.toArgb()
  val downloadsList by BrowserDownloadManager.downloads.collectAsStateWithLifecycle()
  val activeDownloadCount = downloadsList.count { it.status == BrowserDownloadStatus.DOWNLOADING }
  val blockedTrackerCount by BrowserAdBlocker.blockedCount.collectAsStateWithLifecycle()
  var adBlockEnabled by remember(context) { mutableStateOf(BrowserAdBlocker.isEnabled(context)) }
  val currentAdBlockEnabled by rememberUpdatedState(adBlockEnabled)
  LaunchedEffect(context) { BrowserDownloadManager.init(context) }
  val sharedRootDir = remember(context) { ServerPreferences(context).getRootDirectory() }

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
  var rendererCrashedUrl by remember { mutableStateOf<String?>(null) }
  var webViewRef by remember { mutableStateOf<WebView?>(null) }
  var webViewGeneration by remember { mutableIntStateOf(0) }
  var pendingUrlToLoad by remember { mutableStateOf<String?>(null) }
  var pendingLoadNonce by remember { mutableIntStateOf(0) }
  var customFullscreenView by remember { mutableStateOf<View?>(null) }
  var customFullscreenCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }
  val permissionCoordinator = remember { BrowserPermissionCoordinator() }
  var pendingWebPermissionRequest by remember { mutableStateOf<PermissionRequest?>(null) }
  var popupWebView by remember { mutableStateOf<WebView?>(null) }
  var popupTitle by remember { mutableStateOf("") }
  var popupUrl by remember { mutableStateOf("") }
  var pendingJsDialog by remember { mutableStateOf<PendingJsDialog?>(null) }
  var jsPromptInput by remember { mutableStateOf("") }

  var bookmarks by remember { mutableStateOf(BrowserPreferences.getBookmarks(context)) }
  var history by remember { mutableStateOf(BrowserPreferences.getHistory(context)) }
  var incognitoEnabled by remember { mutableStateOf(BrowserPreferences.isIncognitoEnabled(context)) }
  var desktopMode by remember { mutableStateOf(false) }
  var userExplicitDesktopMode by remember { mutableStateOf(false) }
  var appFocusMode by remember { mutableStateOf(false) }
  var showBookmarksSheet by remember { mutableStateOf(false) }
  var showDownloadsSheet by remember { mutableStateOf(false) }
  var showTabsDialog by remember { mutableStateOf(false) }
  var showSiteInfoDialog by remember { mutableStateOf(false) }
  var showDiagnosticsDialog by remember { mutableStateOf(false) }
  var showOverflowMenu by remember { mutableStateOf(false) }
  var showFindBar by remember { mutableStateOf(false) }
  var findQuery by remember { mutableStateOf("") }
  var findMatchIndex by remember { mutableIntStateOf(0) }
  var findMatchTotal by remember { mutableIntStateOf(0) }
  var pageZoomPercent by remember { mutableIntStateOf(100) }
  var forceDarkPages by remember { mutableStateOf(false) }
  var showZoomDialog by remember { mutableStateOf(false) }
  var pendingFsiFileChooserRequest by remember { mutableStateOf<FsiFileChooserRequest?>(null) }
  var showPageMediaDialog by remember { mutableStateOf(false) }
  var scanningPageMedia by remember { mutableStateOf(false) }
  var detectedPageMedia by remember { mutableStateOf<List<DetectedPageMediaItem>>(emptyList()) }
  var pageSourceText by remember { mutableStateOf<String?>(null) }
  var pendingGeoPrompt by remember { mutableStateOf<Pair<String, android.webkit.GeolocationPermissions.Callback>?>(null) }
  val providerInfo = remember(context) { BrowserWebViewConfig.getWebViewProviderInfo(context) }
  var diagnostics by remember {
    mutableStateOf(
      BrowserDiagnosticsSnapshot(
        webViewPackage = providerInfo.packageName,
        webViewVersion = providerInfo.versionName,
      ),
    )
  }
  val isDownloadingFile = activeDownloadCount > 0

  // Chrome/Brave-style multi-tab state
  var tabs by remember { mutableStateOf(listOf(BrowserTabState(isIncognito = incognitoEnabled))) }
  var activeTabId by remember { mutableStateOf(tabs.first().id) }

  // Resizable 2×1 split view (1 column, 2 rows) with per-pane fullscreen expand
  var splitViewEnabled by remember { mutableStateOf(false) }
  var splitRatio by remember { mutableFloatStateOf(0.5f) }
  var splitTopUrl by remember { mutableStateOf("https://www.google.com/") }
  var splitBottomUrl by remember { mutableStateOf("https://www.youtube.com/") }
  var expandedSplitPane by remember { mutableStateOf<String?>(null) }

  LaunchedEffect(activeUrl, pageTitle, incognitoEnabled, desktopMode, activeTabId) {
    tabs =
      tabs.map { tab ->
        if (tab.id != activeTabId) tab
        else tab.copy(
          url = activeUrl,
          title = pageTitle.ifBlank { activeUrl?.let { Uri.parse(it).host ?: it } ?: "New Tab" },
          isIncognito = incognitoEnabled,
          isDesktopMode = desktopMode,
        )
      }
  }

  val currentIncognito by rememberUpdatedState(incognitoEnabled)
  val currentDesktopMode by rememberUpdatedState(desktopMode)
  val currentActiveUrl by rememberUpdatedState(activeUrl)
  val currentTabIdState by rememberUpdatedState(activeTabId)
  val currentWebViewGenState by rememberUpdatedState(webViewGeneration)

  val fileChooserLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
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
      permissionCoordinator.completeFileChooser(uris)
    }

  val webPermissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { results ->
      val granted =
        permissionCoordinator.completePendingPermission(
          context = context,
          grantResults = results,
          currentTabId = currentTabIdState,
          currentWebViewGeneration = currentWebViewGenState,
          currentPageUrl = currentActiveUrl,
        )
      pendingWebPermissionRequest = permissionCoordinator.pendingPermission?.request
      if (!granted && results.isNotEmpty() && results.values.any { !it }) {
        val act = context as? Activity
        val permanentlyDenied =
          act != null &&
            results.keys.any { perm ->
              results[perm] == false && !ActivityCompat.shouldShowRequestPermissionRationale(act, perm)
            }
        infoBanner =
          if (permanentlyDenied) {
            "Camera or microphone access was denied. Enable it in Android App Settings to allow this site."
          } else {
            "Camera or microphone permission was denied for this request."
          }
      }
    }

  fun closeCustomFullscreenView() {
    runCatching { customFullscreenCallback?.onCustomViewHidden() }
    customFullscreenCallback = null
    customFullscreenView = null
  }

  fun closePopupWebView() {
    val pv = popupWebView
    popupWebView = null
    popupTitle = ""
    popupUrl = ""
    destroyWebViewSafely(pv)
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

  fun cancelPendingPermissionsAndPrompts() {
    permissionCoordinator.cancelAll()
    pendingWebPermissionRequest = null
    pendingGeoPrompt = null
  }

  fun goHome() {
    closeCustomFullscreenView()
    closePopupWebView()
    cancelPendingJsDialog()
    cancelPendingPermissionsAndPrompts()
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
    rendererCrashedUrl = null
  }

  fun navigateToResolved(url: String) {
    focusManager.clearFocus()
    errorMessage = null
    lastFailedUrl = null
    // TikTok must use its true mobile website profile by default unless explicitly overridden.
    if (BrowserUrlHelper.isTikTokHost(url) && !userExplicitDesktopMode && desktopMode) {
      desktopMode = false
      webViewRef?.let { wv ->
        val baseUa = runCatching { WebSettings.getDefaultUserAgent(context) }.getOrNull()
        wv.settings.userAgentString = BrowserUrlHelper.buildModernUserAgent(baseUa, false)
      }
    }
    permissionCoordinator.onOriginNavigated(url)
    pendingWebPermissionRequest = permissionCoordinator.pendingPermission?.request
    if (permissionCoordinator.pendingGeolocation == null) pendingGeoPrompt = null
    if (rendererCrashedUrl != null) {
      rendererCrashedUrl = null
      webViewGeneration += 1
    }
    val initialRedacted = BrowserDiagnostics.sanitizeUrlOriginAndPath(url)
    diagnostics =
      diagnostics.copy(
        currentOrigin = BrowserDiagnostics.extractOrigin(url),
        initialHostPath = initialRedacted,
        finalHostPath = initialRedacted,
        navigationSequence = listOfNotNull(initialRedacted.takeIf { it.isNotBlank() }),
        lastMainFrameHttpStatus = null,
        lastMainFrameErrorCode = null,
        lastMainFrameErrorDesc = "",
        lastSslErrorCategory = "",
      )
    urlInput = url
    activeUrl = url
    pendingUrlToLoad = url
    pendingLoadNonce += 1
    isLoading = true
    loadProgress = 10
  }

  LaunchedEffect(initialUrl) {
    val safeInitial = com.example.lanfilebox.hub.AppIntentRouter.sanitizeWebUrl(initialUrl)
    if (safeInitial != null && activeUrl == null) {
      navigateToResolved(safeInitial)
    }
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
      BrowserUrlHelper.WebIntentResolution.SuppressSilently -> {
        diagnostics = diagnostics.copy(lastIntentOutcome = BrowserIntentOutcome.SUPPRESSED_AUTO_PROBE)
      }
      is BrowserUrlHelper.WebIntentResolution.LaunchExternal -> {
        runCatching { context.startActivity(result.intent) }
          .onSuccess {
            diagnostics = diagnostics.copy(lastIntentOutcome = BrowserIntentOutcome.EXTERNAL_LAUNCHED)
          }
          .onFailure {
            diagnostics = diagnostics.copy(lastIntentOutcome = BrowserIntentOutcome.BLOCKED)
            errorMessage = "Could not open the external app for this link."
          }
      }
      is BrowserUrlHelper.WebIntentResolution.LoadFallback -> {
        diagnostics = diagnostics.copy(lastIntentOutcome = BrowserIntentOutcome.FALLBACK_LOADED)
        if (targetView != null) {
          targetView.loadUrl(result.url)
        } else {
          navigateToResolved(result.url)
        }
      }
      is BrowserUrlHelper.WebIntentResolution.Blocked -> {
        diagnostics = diagnostics.copy(lastIntentOutcome = BrowserIntentOutcome.BLOCKED)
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
    if (!next) {
      BrowserSiteCompatibilityPolicy.clearPrivateSessionAllowlist()
    }
    infoBanner =
      if (next) "Private Mode ON: third-party cookies & visit history paused."
      else "Private Mode OFF."
  }

  fun toggleDesktopMode() {
    val next = !desktopMode
    userExplicitDesktopMode = next
    desktopMode = next
    webViewRef?.let { wv ->
      val baseUa = runCatching { WebSettings.getDefaultUserAgent(context) }.getOrNull()
      wv.settings.userAgentString = BrowserUrlHelper.buildModernUserAgent(baseUa, next)
      wv.settings.useWideViewPort = true
      wv.settings.loadWithOverviewMode = true
      wv.setInitialScale(0)
      if (activeUrl != null) {
        wv.reload()
      }
    }
    infoBanner = if (next) "Desktop layout mode ON" else "Mobile site mode ON"
  }

  fun allowCookiesAndReload() {
    if (!incognitoEnabled) return
    incognitoEnabled = false
    BrowserPreferences.setIncognitoEnabled(context, false)
    val cm = CookieManager.getInstance()
    webViewRef?.let { wv ->
      cm.setAcceptThirdPartyCookies(wv, true)
      cm.flush()
      if (activeUrl != null) {
        wv.reload()
      }
    }
    infoBanner = "Third-party cookies enabled for feed & login."
  }

  fun openInChromeBrowser(targetUrl: String? = activeUrl) {
    val target = targetUrl ?: return
    when (val handoff = BrowserUrlHelper.buildOpenInChromeIntent(context, target)) {
      is BrowserUrlHelper.BrowserHandoffTarget.Chrome -> {
        runCatching { context.startActivity(handoff.intent) }
          .onSuccess {
            diagnostics = diagnostics.copy(lastIntentOutcome = BrowserIntentOutcome.CHROME_HANDOFF)
            infoBanner = "Opened in Chrome (cookies & login state are not shared with WebView)."
          }
          .onFailure {
            errorMessage = "Could not launch Chrome."
          }
      }
      is BrowserUrlHelper.BrowserHandoffTarget.DefaultBrowser -> {
        runCatching { context.startActivity(handoff.intent) }
          .onSuccess {
            diagnostics = diagnostics.copy(lastIntentOutcome = BrowserIntentOutcome.DEFAULT_BROWSER_HANDOFF)
            infoBanner = "${handoff.fallbackReason} Login sessions are not shared."
          }
          .onFailure {
            errorMessage = "No browser app found to open this link."
          }
      }
      is BrowserUrlHelper.BrowserHandoffTarget.Unavailable -> {
        diagnostics = diagnostics.copy(lastIntentOutcome = BrowserIntentOutcome.BLOCKED)
        errorMessage = handoff.reason
      }
    }
  }

  fun openInCustomTab(targetUrl: String? = activeUrl) {
    val target = targetUrl ?: return
    val customTabIntent =
      BrowserUrlHelper.buildCustomTabIntent(
        context = context,
        url = target,
        toolbarColorArgb = toolbarColorArgb,
      ) ?: return
    runCatching {
      context.startActivity(customTabIntent)
    }.onSuccess {
      diagnostics = diagnostics.copy(lastIntentOutcome = BrowserIntentOutcome.CHROME_HANDOFF)
    }.onFailure {
      errorMessage = "No Custom Tab provider found; opening default browser."
      openInChromeBrowser(target)
    }
  }

  fun openInExternalBrowser() {
    openInChromeBrowser(activeUrl)
  }

  val trimMemoryGen by LanFileBoxApp.trimMemoryGeneration.collectAsStateWithLifecycle()
  LaunchedEffect(trimMemoryGen) {
    if (trimMemoryGen > 0L) {
      @Suppress("DEPRECATION")
      runCatching { webViewRef?.freeMemory() }
      runCatching { webViewRef?.clearCache(false) }
    }
  }

  LaunchedEffect(infoBanner) {
    if (infoBanner != null) {
      kotlinx.coroutines.delay(3_200L)
      infoBanner = null
    }
  }

  LaunchedEffect(customFullscreenView, appFocusMode, expandedSplitPane) {
    val activity = context as? Activity ?: return@LaunchedEffect
    val window = activity.window ?: return@LaunchedEffect
    val controller = WindowCompat.getInsetsController(window, window.decorView)
    if (customFullscreenView != null || appFocusMode || expandedSplitPane != null) {
      controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
      controller.hide(WindowInsetsCompat.Type.systemBars())
    } else {
      controller.show(WindowInsetsCompat.Type.systemBars())
    }
  }

  BackHandler {
    when {
      customFullscreenView != null -> closeCustomFullscreenView()
      expandedSplitPane != null -> expandedSplitPane = null
      popupWebView != null -> {
        val pv = popupWebView
        if (pv?.canGoBack() == true) pv.goBack() else closePopupWebView()
      }
      pendingJsDialog != null -> cancelPendingJsDialog()
      pageSourceText != null -> pageSourceText = null
      showDiagnosticsDialog -> showDiagnosticsDialog = false
      showSiteInfoDialog -> showSiteInfoDialog = false
      showBookmarksSheet -> showBookmarksSheet = false
      showFindBar -> closeFindBar()
      appFocusMode -> appFocusMode = false
      activeUrl != null && webViewRef?.canGoBack() == true -> webViewRef?.goBack()
      activeUrl != null -> goHome()
      else -> onBackToHub()
    }
  }

  DisposableEffect(lifecycleOwner) {
    val observer = LifecycleEventObserver { _, event ->
      when (event) {
        Lifecycle.Event.ON_RESUME -> {
          webViewRef?.onResume()
          webViewRef?.resumeTimers()
        }
        Lifecycle.Event.ON_PAUSE -> {
          webViewRef?.onPause()
          if (!currentIncognito) {
            runCatching { CookieManager.getInstance().flush() }
          }
        }
        else -> Unit
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose {
      lifecycleOwner.lifecycle.removeObserver(observer)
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
      cancelPendingPermissionsAndPrompts()
      // Main WebView destruction is owned exclusively by AndroidView.onRelease to avoid double-destroy.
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
            url = "https://www.tiktok.com/foryou",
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
    modifier =
      Modifier.fillMaxSize()
        .mouseBackForwardNavigation(
          onBack = {
            when {
              customFullscreenView != null -> closeCustomFullscreenView()
              popupWebView != null -> {
                if (popupWebView?.canGoBack() == true) popupWebView?.goBack()
                else closePopupWebView()
              }
              activeUrl != null && webViewRef?.canGoBack() == true -> webViewRef?.goBack()
              activeUrl != null -> goHome()
              else -> onBackToHub()
            }
          },
          onForward = {
            when {
              popupWebView != null && popupWebView?.canGoForward() == true ->
                popupWebView?.goForward()
              activeUrl != null && webViewRef?.canGoForward() == true ->
                webViewRef?.goForward()
            }
          },
        )
        .testTag("hub_browser_screen"),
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
                    modifier = Modifier.fillMaxWidth().padding(start = 10.dp, end = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    if (!isUrlFieldFocused && activeUrl != null) {
                      SiteFaviconAvatar(url = activeUrl, size = 20.dp)
                      Spacer(modifier = Modifier.width(2.dp))
                    }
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
                    if (!isUrlFieldFocused && activeUrl != null) {
                      IconButton(
                        onClick = { showSiteInfoDialog = true },
                        modifier = Modifier.testTag("hub_browser_site_info_button"),
                      ) {
                        Icon(
                          imageVector = leadingIcon,
                          contentDescription = leadingDesc ?: stringResource(R.string.browser_site_info),
                          tint = leadingTint,
                          modifier = Modifier.size(16.dp),
                        )
                      }
                    } else {
                      Icon(
                        imageVector = leadingIcon,
                        contentDescription = leadingDesc,
                        tint = leadingTint,
                        modifier = Modifier.size(16.dp),
                      )
                      Spacer(modifier = Modifier.width(6.dp))
                    }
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
                    if (urlInput.isNotEmpty() && isUrlFieldFocused) {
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
                    } else if (activeUrl != null) {
                      IconButton(
                        onClick = { toggleCurrentBookmark() },
                        modifier = Modifier.testTag("hub_browser_bookmark_star"),
                      ) {
                        Icon(
                          imageVector = if (isCurrentBookmarked) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                          contentDescription = if (isCurrentBookmarked) "Remove bookmark" else "Add bookmark",
                          tint = if (isCurrentBookmarked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                          modifier = Modifier.size(18.dp),
                        )
                      }
                    }
                  }
                }

                // Side Downloads button with active badge
                IconButton(
                  onClick = { showDownloadsSheet = true },
                  modifier = Modifier.testTag("hub_browser_downloads_button"),
                ) {
                  BadgedBox(
                    badge = {
                      if (activeDownloadCount > 0) {
                        Badge { Text("$activeDownloadCount") }
                      }
                    },
                  ) {
                    Icon(
                      imageVector = Icons.Outlined.Download,
                      contentDescription = stringResource(R.string.cd_browser_downloads),
                      tint =
                        if (activeDownloadCount > 0) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                }

                // Tab switcher button showing open tab count
                IconButton(
                  onClick = { showTabsDialog = true },
                  modifier = Modifier.testTag("hub_browser_tabs_button"),
                ) {
                  Surface(
                    shape = RoundedCornerShape(6.dp),
                    border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.onSurfaceVariant),
                    color = Color.Transparent,
                    modifier = Modifier.size(22.dp),
                  ) {
                    Box(contentAlignment = Alignment.Center) {
                      Text(
                        text = if (tabs.size > 99) "99" else "${tabs.size}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                      )
                    }
                  }
                }

                // Chrome/Brave-style overflow menu
                Box {
                  IconButton(
                    onClick = { showOverflowMenu = true },
                    modifier = Modifier.testTag("hub_browser_menu_button"),
                  ) {
                    Icon(
                      imageVector = Icons.Outlined.MoreVert,
                      contentDescription = stringResource(R.string.cd_browser_menu),
                    )
                  }
                  DropdownMenu(
                    expanded = showOverflowMenu,
                    onDismissRequest = { showOverflowMenu = false },
                  ) {
                    DropdownMenuItem(
                      text = { Text("Account & Google Sign-In") },
                      leadingIcon = { Icon(Icons.Outlined.AccountCircle, contentDescription = null) },
                      onClick = {
                        showOverflowMenu = false
                        com.example.SignInActivity.launch(context)
                      },
                    )
                    if (activeUrl != null) {
                      DropdownMenuItem(
                        text = { Text(if (isCurrentBookmarked) "Remove Bookmark" else "Add Bookmark") },
                        leadingIcon = {
                          Icon(
                            if (isCurrentBookmarked) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                            contentDescription = null,
                          )
                        },
                        onClick = {
                          showOverflowMenu = false
                          toggleCurrentBookmark()
                        },
                      )
                    }
                    DropdownMenuItem(
                      text = {
                        Text(if (desktopMode) "Switch to Mobile Site" else "Desktop Site")
                      },
                      leadingIcon = { Icon(Icons.Outlined.Computer, contentDescription = null) },
                      onClick = {
                        showOverflowMenu = false
                        toggleDesktopMode()
                      },
                    )
                    DropdownMenuItem(
                      text = {
                        Text(
                          if (splitViewEnabled) stringResource(R.string.browser_exit_split_view)
                          else stringResource(R.string.browser_split_view),
                        )
                      },
                      leadingIcon = { Icon(Icons.Outlined.ViewAgenda, contentDescription = null) },
                      onClick = {
                        showOverflowMenu = false
                        if (!splitViewEnabled) {
                          splitTopUrl = activeUrl ?: "https://www.google.com/"
                          splitBottomUrl =
                            history.firstOrNull { !it.url.equals(splitTopUrl, ignoreCase = true) }?.url
                              ?: "https://www.youtube.com/"
                        }
                        splitViewEnabled = !splitViewEnabled
                      },
                    )
                    DropdownMenuItem(
                      text = { Text(stringResource(R.string.browser_downloads)) },
                      leadingIcon = { Icon(Icons.Outlined.Download, contentDescription = null) },
                      onClick = {
                        showOverflowMenu = false
                        showDownloadsSheet = true
                      },
                    )
                    if (activeUrl != null) {
                      DropdownMenuItem(
                        text = { Text("Save Video / Subtitles") },
                        leadingIcon = { Icon(Icons.Outlined.Download, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                        onClick = {
                          showOverflowMenu = false
                          val wv = webViewRef
                          if (wv == null) {
                            infoBanner = "Load a page first to scan for videos or subtitles."
                          } else {
                            showPageMediaDialog = true
                            scanningPageMedia = true
                            detectedPageMedia = emptyList()
                            scanWebViewForDownloadableMedia(wv) { found ->
                              detectedPageMedia = found
                              scanningPageMedia = false
                            }
                          }
                        },
                      )
                    }
                    DropdownMenuItem(
                      text = { Text("Bookmarks & History") },
                      leadingIcon = { Icon(Icons.Outlined.Bookmarks, contentDescription = null) },
                      onClick = {
                        showOverflowMenu = false
                        bookmarks = BrowserPreferences.getBookmarks(context)
                        history = BrowserPreferences.getHistory(context)
                        showBookmarksSheet = true
                      },
                    )
                    DropdownMenuItem(
                      text = {
                        val suffix = if (adBlockEnabled && blockedTrackerCount > 0) " ($blockedTrackerCount)" else ""
                        Text("${stringResource(R.string.browser_adblock_menu)}$suffix")
                      },
                      leadingIcon = {
                        Icon(
                          Icons.Outlined.Shield,
                          contentDescription = null,
                          tint = if (adBlockEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                      },
                      onClick = {
                        showOverflowMenu = false
                        val next = !adBlockEnabled
                        adBlockEnabled = next
                        BrowserAdBlocker.setEnabled(context, next)
                        infoBanner = if (next) "Ad & Tracker Blocker enabled." else "Ad & Tracker Blocker paused."
                      },
                    )
                    DropdownMenuItem(
                      text = { Text(if (incognitoEnabled) "Exit Private Mode" else "Private Mode") },
                      leadingIcon = { Icon(Icons.Outlined.VisibilityOff, contentDescription = null) },
                      onClick = {
                        showOverflowMenu = false
                        toggleIncognito()
                      },
                    )
                    if (activeUrl != null) {
                      DropdownMenuItem(
                        text = { Text("Find in Page") },
                        leadingIcon = { Icon(Icons.Outlined.FindInPage, contentDescription = null) },
                        onClick = {
                          showOverflowMenu = false
                          showFindBar = !showFindBar
                        },
                      )
                      DropdownMenuItem(
                        text = { Text(stringResource(R.string.browser_focus_mode_label)) },
                        leadingIcon = { Icon(Icons.Outlined.Fullscreen, contentDescription = null) },
                        onClick = {
                          showOverflowMenu = false
                          appFocusMode = !appFocusMode
                        },
                      )
                      DropdownMenuItem(
                        text = { Text(stringResource(R.string.browser_copy_url)) },
                        leadingIcon = { Icon(Icons.Outlined.ContentCopy, contentDescription = null) },
                        onClick = {
                          showOverflowMenu = false
                          val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                          cm.setPrimaryClip(ClipData.newPlainText("URL", activeUrl))
                          infoBanner = "Link copied."
                        },
                      )
                      DropdownMenuItem(
                        text = { Text(stringResource(R.string.browser_share_url)) },
                        leadingIcon = { Icon(Icons.Outlined.Share, contentDescription = null) },
                        onClick = {
                          showOverflowMenu = false
                          runCatching {
                            val send = Intent(Intent.ACTION_SEND).apply {
                              type = "text/plain"
                              putExtra(Intent.EXTRA_TEXT, activeUrl)
                            }
                            context.startActivity(Intent.createChooser(send, "Share link"))
                          }
                        },
                      )
                      DropdownMenuItem(
                        text = { Text(stringResource(R.string.browser_open_in_chrome)) },
                        leadingIcon = { Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = null) },
                        onClick = {
                          showOverflowMenu = false
                          openInChromeBrowser(activeUrl)
                        },
                      )
                      DropdownMenuItem(
                        text = { Text(stringResource(R.string.browser_open_custom_tab)) },
                        leadingIcon = { Icon(Icons.Outlined.Public, contentDescription = null) },
                        onClick = {
                          showOverflowMenu = false
                          openInCustomTab(activeUrl)
                        },
                      )
                      DropdownMenuItem(
                        text = { Text(stringResource(R.string.browser_site_info)) },
                        leadingIcon = { Icon(Icons.Outlined.Shield, contentDescription = null) },
                        onClick = {
                          showOverflowMenu = false
                          showSiteInfoDialog = true
                        },
                      )
                      DropdownMenuItem(
                        text = { Text("${stringResource(R.string.browser_page_zoom)} ($pageZoomPercent%)") },
                        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                        onClick = {
                          showOverflowMenu = false
                          showZoomDialog = true
                        },
                      )
                      DropdownMenuItem(
                        text = { Text(if (forceDarkPages) "✓ ${stringResource(R.string.browser_force_dark)}" else stringResource(R.string.browser_force_dark)) },
                        leadingIcon = { Icon(Icons.Outlined.Lock, contentDescription = null) },
                        onClick = {
                          showOverflowMenu = false
                          val next = !forceDarkPages
                          forceDarkPages = next
                          webViewRef?.let { wv ->
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                              runCatching { wv.settings.isAlgorithmicDarkeningAllowed = next }
                            }
                            val css =
                              if (next) "document.documentElement.style.filter='invert(0.9) hue-rotate(180deg)';"
                              else "document.documentElement.style.filter='';"
                            runCatching { wv.evaluateJavascript(css, null) }
                          }
                          infoBanner = if (next) "Dark mode pages ON" else "Dark mode pages OFF"
                        },
                      )
                      DropdownMenuItem(
                        text = { Text(stringResource(R.string.browser_print_page)) },
                        leadingIcon = { Icon(Icons.Outlined.Share, contentDescription = null) },
                        onClick = {
                          showOverflowMenu = false
                          val wv = webViewRef
                          if (wv != null) {
                            runCatching {
                              val pm = context.getSystemService(Context.PRINT_SERVICE) as PrintManager
                              val jobName = pageTitle.ifBlank { "LANFileBox_Page" }
                              pm.print(jobName, wv.createPrintDocumentAdapter(jobName), PrintAttributes.Builder().build())
                            }.onFailure {
                              infoBanner = "Print service unavailable on this device."
                            }
                          }
                        },
                      )
                      DropdownMenuItem(
                        text = { Text(stringResource(R.string.browser_view_source)) },
                        leadingIcon = { Icon(Icons.Outlined.Code, contentDescription = null) },
                        onClick = {
                          showOverflowMenu = false
                          webViewRef?.evaluateJavascript("document.documentElement.outerHTML") { raw ->
                            val decoded =
                              runCatching {
                                org.json.JSONTokener(raw ?: "\"\"").nextValue()?.toString().orEmpty()
                              }.getOrDefault(raw.orEmpty())
                            pageSourceText = decoded.take(120_000).ifBlank { "Source unavailable." }
                          }
                        },
                      )
                    }
                    DropdownMenuItem(
                      text = { Text(stringResource(R.string.browser_diagnostics_title)) },
                      leadingIcon = { Icon(Icons.Outlined.BugReport, contentDescription = null) },
                      onClick = {
                        showOverflowMenu = false
                        showDiagnosticsDialog = true
                      },
                    )
                    HorizontalDivider()
                    DropdownMenuItem(
                      text = { Text(stringResource(R.string.browser_clear_data)) },
                      leadingIcon = { Icon(Icons.Outlined.DeleteOutline, contentDescription = null) },
                      onClick = {
                        showOverflowMenu = false
                        BrowserPreferences.clearHistory(context)
                        history = emptyList()
                        runCatching {
                          CookieManager.getInstance().removeAllCookies(null)
                          CookieManager.getInstance().flush()
                          webViewRef?.clearCache(true)
                          webViewRef?.clearFormData()
                          webViewRef?.clearHistory()
                        }
                        infoBanner = "Cleared history, cache & cookies."
                      },
                    )
                  }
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
                  selected = splitViewEnabled,
                  onClick = {
                    if (!splitViewEnabled) {
                      splitTopUrl = activeUrl ?: "https://www.google.com/"
                      splitBottomUrl =
                        history.firstOrNull { !it.url.equals(splitTopUrl, ignoreCase = true) }?.url
                          ?: "https://www.youtube.com/"
                    }
                    splitViewEnabled = !splitViewEnabled
                  },
                  label = { Text("2×1 Split") },
                  leadingIcon = {
                    Icon(
                      Icons.Outlined.ViewAgenda,
                      contentDescription = stringResource(R.string.browser_split_view),
                      modifier = Modifier.size(16.dp),
                    )
                  },
                  modifier = Modifier.heightIn(min = 48.dp).testTag("hub_browser_split_chip"),
                )
                FilterChip(
                  selected = adBlockEnabled,
                  onClick = {
                    val next = !adBlockEnabled
                    adBlockEnabled = next
                    BrowserAdBlocker.setEnabled(context, next)
                    infoBanner = if (next) "Ad & Tracker Blocker enabled." else "Ad & Tracker Blocker paused."
                  },
                  label = {
                    Text(
                      if (adBlockEnabled && blockedTrackerCount > 0) {
                        "${stringResource(R.string.browser_adblock_label)} ($blockedTrackerCount)"
                      } else {
                        stringResource(R.string.browser_adblock_label)
                      }
                    )
                  },
                  leadingIcon = {
                    Icon(
                      Icons.Outlined.Shield,
                      contentDescription = stringResource(R.string.browser_adblock_menu),
                      modifier = Modifier.size(16.dp),
                    )
                  },
                  modifier = Modifier.heightIn(min = 48.dp).testTag("hub_browser_adblock_chip"),
                )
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

        // Search bar live suggestions (bookmarks, recent history, direct URL, search)
        val suggestions =
          remember(isUrlFieldFocused, urlInput, bookmarks, history) {
            if (isUrlFieldFocused) {
              buildBrowserSuggestions(urlInput, bookmarks, history, maxItems = 8)
            } else {
              emptyList()
            }
          }
        AnimatedVisibility(visible = isUrlFieldFocused && suggestions.isNotEmpty() && !appFocusMode) {
          BrowserSuggestionsPanel(
            suggestions = suggestions,
            onSelect = { s ->
              focusManager.clearFocus()
              navigateToResolved(s.url)
            },
          )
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
          val crashedUrl = rendererCrashedUrl
          if (splitViewEnabled) {
            when (expandedSplitPane) {
              "top" -> {
                SplitWebPane(
                  paneLabel = "top",
                  url = splitTopUrl,
                  desktopMode = desktopMode,
                  incognito = incognitoEnabled,
                  adBlockEnabled = adBlockEnabled,
                  isExpandedFullscreen = true,
                  onToggleExpandFullscreen = { expandedSplitPane = null },
                  onUrlChanged = { splitTopUrl = it },
                  onDownloadEnqueued = { msg -> infoBanner = msg },
                  modifier = Modifier.fillMaxSize(),
                )
              }
              "bottom" -> {
                SplitWebPane(
                  paneLabel = "bottom",
                  url = splitBottomUrl,
                  desktopMode = desktopMode,
                  incognito = incognitoEnabled,
                  adBlockEnabled = adBlockEnabled,
                  isExpandedFullscreen = true,
                  onToggleExpandFullscreen = { expandedSplitPane = null },
                  onUrlChanged = { splitBottomUrl = it },
                  onDownloadEnqueued = { msg -> infoBanner = msg },
                  modifier = Modifier.fillMaxSize(),
                )
              }
              else -> {
                BoxWithConstraints(modifier = Modifier.fillMaxSize().testTag("hub_browser_split_view")) {
                  val dividerHeight = 36.dp
                  val usableHeight = (maxHeight - dividerHeight).coerceAtLeast(160.dp)
                  val topHeight = usableHeight * splitRatio
                  val bottomHeight = usableHeight - topHeight
                  Column(modifier = Modifier.fillMaxSize()) {
                    SplitWebPane(
                      paneLabel = "top",
                      url = splitTopUrl,
                      desktopMode = desktopMode,
                      incognito = incognitoEnabled,
                      adBlockEnabled = adBlockEnabled,
                      isExpandedFullscreen = false,
                      onToggleExpandFullscreen = { expandedSplitPane = "top" },
                      onUrlChanged = { splitTopUrl = it },
                      onDownloadEnqueued = { msg -> infoBanner = msg },
                      modifier = Modifier.height(topHeight),
                    )
                    // Draggable resize bar (1 column × 2 rows)
                    Surface(
                      modifier =
                        Modifier.fillMaxWidth()
                          .height(dividerHeight)
                          .pointerInput(usableHeight) {
                            val totalPx = usableHeight.toPx().coerceAtLeast(1f)
                            detectVerticalDragGestures { change, dragAmount ->
                              change.consume()
                              splitRatio = (splitRatio + dragAmount / totalPx).coerceIn(0.22f, 0.78f)
                            }
                          }
                          .testTag("hub_browser_split_handle"),
                      color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    ) {
                      Row(
                        modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                      ) {
                        Text(
                          text = "Drag to resize",
                          style = MaterialTheme.typography.labelSmall,
                          color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Icon(
                          imageVector = Icons.Outlined.DragHandle,
                          contentDescription = "Resize split panes",
                          tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                          IconButton(
                            onClick = { appFocusMode = !appFocusMode },
                            modifier = Modifier.testTag("hub_browser_split_fullscreen"),
                          ) {
                            Icon(
                              imageVector = if (appFocusMode) Icons.Outlined.FullscreenExit else Icons.Outlined.Fullscreen,
                              contentDescription = stringResource(R.string.browser_split_fullscreen),
                              modifier = Modifier.size(18.dp),
                            )
                          }
                          IconButton(
                            onClick = {
                              val prevTop = splitTopUrl
                              splitTopUrl = splitBottomUrl
                              splitBottomUrl = prevTop
                            },
                            modifier = Modifier.testTag("hub_browser_split_swap"),
                          ) {
                            Icon(
                              imageVector = Icons.Outlined.SwapVert,
                              contentDescription = stringResource(R.string.browser_swap_panes),
                              modifier = Modifier.size(18.dp),
                            )
                          }
                          IconButton(
                            onClick = {
                              expandedSplitPane = null
                              splitViewEnabled = false
                            },
                            modifier = Modifier.testTag("hub_browser_split_close"),
                          ) {
                            Icon(
                              imageVector = Icons.Outlined.Close,
                              contentDescription = stringResource(R.string.browser_exit_split_view),
                              modifier = Modifier.size(18.dp),
                            )
                          }
                        }
                      }
                    }
                    SplitWebPane(
                      paneLabel = "bottom",
                      url = splitBottomUrl,
                      desktopMode = desktopMode,
                      incognito = incognitoEnabled,
                      adBlockEnabled = adBlockEnabled,
                      isExpandedFullscreen = false,
                      onToggleExpandFullscreen = { expandedSplitPane = "bottom" },
                      onUrlChanged = { splitBottomUrl = it },
                      onDownloadEnqueued = { msg -> infoBanner = msg },
                      modifier = Modifier.height(bottomHeight),
                    )
                  }
                }
              }
            }
          } else if (urlToRender == null) {
            BrowserStartPage(
              shortcuts = shortcuts,
              onSelectShortcut = { navigateToResolved(it.url) },
              onOpenSignIn = { com.example.SignInActivity.launch(context) },
            )
          } else if (crashedUrl != null) {
            Column(
              modifier =
                Modifier.align(Alignment.Center)
                  .padding(24.dp)
                  .widthIn(max = 420.dp)
                  .testTag("hub_browser_renderer_crashed_card"),
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              Icon(
                imageVector = Icons.Outlined.WarningAmber,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(40.dp),
              )
              Text(
                text = "This page ran out of memory or closed unexpectedly.",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
              )
              Text(
                text = "Heavy video pages can overload the embedded WebView renderer. Retry here or open it in Chrome.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Button(
                  onClick = { navigateToResolved(crashedUrl) },
                  modifier = Modifier.heightIn(min = 48.dp).testTag("hub_browser_crash_retry"),
                ) {
                  Text(stringResource(R.string.browser_action_retry))
                }
                OutlinedButton(
                  onClick = { openInChromeBrowser(crashedUrl) },
                  modifier = Modifier.heightIn(min = 48.dp).testTag("hub_browser_crash_open_chrome"),
                ) {
                  Text(stringResource(R.string.browser_open_in_chrome))
                }
              }
              TextButton(
                onClick = { goHome() },
                modifier = Modifier.heightIn(min = 48.dp).testTag("hub_browser_crash_home"),
              ) {
                Text(stringResource(R.string.cd_browser_home))
              }
            }
          } else {
            key(webViewGeneration) {
              var lastAppliedNonce by remember { mutableIntStateOf(0) }
              var lastAppliedIncognito by remember { mutableStateOf(currentIncognito) }
              var alreadyDestroyed by remember { mutableStateOf(false) }
              AndroidView(
                modifier = Modifier.fillMaxSize().testTag("hub_browser_webview"),
                factory = { ctx ->
                  WebView(ctx).apply {
                    BrowserWebViewConfig.configurePublicWebView(
                      webView = this,
                      context = ctx,
                      boundary = BrowserWebViewBoundary.PUBLIC_TAB,
                      desktopMode = currentDesktopMode,
                      incognito = currentIncognito,
                    )
                    com.example.ui.attachWebViewMouseNavigation(
                      webView = this,
                      onNavigateBack = { if (canGoBack) goBack() else goHome() },
                      onNavigateForward = { if (canGoForward) goForward() },
                    )

                    setFindListener { activeOrdinal, numberOfMatches, _ ->
                      findMatchIndex = activeOrdinal
                      findMatchTotal = numberOfMatches
                    }

                    setDownloadListener { dlUrl, userAgent, contentDisposition, mimetype, _ ->
                      val scheme = runCatching { Uri.parse(dlUrl).scheme?.lowercase() }.getOrNull()
                      val rootDir = ServerPreferences(ctx).getRootDirectory()
                      when (scheme) {
                        "data" -> {
                          val item =
                            BrowserDownloadManager.enqueueDataUriDownload(
                              dataUri = dlUrl,
                              rootDir = rootDir,
                              mimeTypeHint = mimetype,
                              contentDisposition = contentDisposition,
                            )
                          infoBanner = "Saving ${item.fileName} to ${rootDir.name}/Downloads…"
                        }
                        "blob" -> {
                          extractAndEnqueueBlobDownload(
                            webView = this,
                            blobUrl = dlUrl,
                            rootDir = rootDir,
                            mimeType = mimetype,
                            contentDisposition = contentDisposition,
                          ) { msg -> infoBanner = msg }
                        }
                        else -> {
                          val cookieHdr = runCatching { CookieManager.getInstance().getCookie(dlUrl) }.getOrNull()
                          val item =
                            BrowserDownloadManager.enqueueHttpDownload(
                              url = dlUrl,
                              rootDir = rootDir,
                              userAgent = userAgent ?: settings.userAgentString,
                              contentDisposition = contentDisposition,
                              mimeType = mimetype,
                              cookieHeader = cookieHdr,
                              referer = this.url,
                            )
                          infoBanner = "Downloading ${item.fileName} (unlimited)…"
                        }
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
                            val hitScheme = runCatching { Uri.parse(hitExtra).scheme?.lowercase() }.getOrNull()
                            if (hitScheme == "blob" && view != null) {
                              val rootDir = ServerPreferences(view.context).getRootDirectory()
                              extractAndEnqueueBlobDownload(
                                webView = view,
                                blobUrl = hitExtra,
                                rootDir = rootDir,
                                mimeType = null,
                                contentDisposition = null,
                              ) { msg -> infoBanner = msg }
                              return false
                            }
                            if (hitScheme == "data" && view != null) {
                              val rootDir = ServerPreferences(view.context).getRootDirectory()
                              val item =
                                BrowserDownloadManager.enqueueDataUriDownload(
                                  dataUri = hitExtra,
                                  rootDir = rootDir,
                                  mimeTypeHint = null,
                                  contentDisposition = null,
                                )
                              infoBanner = "Saving ${item.fileName} to ${rootDir.name}/Downloads…"
                              return false
                            }
                            if (BrowserUrlHelper.isAllowedNavigationScheme(hitScheme)) {
                              navigateToResolved(hitExtra)
                              return false
                            }
                          }
                          val transport = resultMsg?.obj as? WebView.WebViewTransport ?: return false
                          val hostView = view ?: return false
                          val popup =
                            WebView(hostView.context).apply {
                              BrowserWebViewConfig.configurePublicWebView(
                                webView = this,
                                context = hostView.context,
                                boundary = BrowserWebViewBoundary.PUBLIC_POPUP,
                                desktopMode = currentDesktopMode,
                                incognito = currentIncognito,
                              )
                              com.example.ui.attachWebViewMouseNavigation(
                                webView = this,
                                onNavigateBack = { if (canGoBack()) goBack() else closePopupWebView() },
                                onNavigateForward = { if (canGoForward()) goForward() },
                              )
                              setDownloadListener { dlUrl, ua, disp, mime, _ ->
                                val scheme = runCatching { Uri.parse(dlUrl).scheme?.lowercase() }.getOrNull()
                                val rootDir = ServerPreferences(hostView.context).getRootDirectory()
                                when (scheme) {
                                  "data" -> {
                                    val item =
                                      BrowserDownloadManager.enqueueDataUriDownload(
                                        dataUri = dlUrl,
                                        rootDir = rootDir,
                                        mimeTypeHint = mime,
                                        contentDisposition = disp,
                                      )
                                    infoBanner = "Saving ${item.fileName} to ${rootDir.name}/Downloads…"
                                  }
                                  "blob" -> {
                                    extractAndEnqueueBlobDownload(
                                      webView = this,
                                      blobUrl = dlUrl,
                                      rootDir = rootDir,
                                      mimeType = mime,
                                      contentDisposition = disp,
                                    ) { msg -> infoBanner = msg }
                                  }
                                  else -> {
                                    val cookieHdr = runCatching { CookieManager.getInstance().getCookie(dlUrl) }.getOrNull()
                                    val item =
                                      BrowserDownloadManager.enqueueHttpDownload(
                                        url = dlUrl,
                                        rootDir = rootDir,
                                        userAgent = ua ?: settings.userAgentString,
                                        contentDisposition = disp,
                                        mimeType = mime,
                                        cookieHeader = cookieHdr,
                                        referer = this.url,
                                      )
                                    infoBanner = "Downloading ${item.fileName}…"
                                  }
                                }
                              }
                              webChromeClient =
                                object : WebChromeClient() {
                                  override fun onReceivedTitle(v: WebView?, title: String?) {
                                    popupTitle = title.orEmpty()
                                  }

                                  override fun onShowFileChooser(
                                    wv: WebView?,
                                    filePathCallback: ValueCallback<Array<Uri>>?,
                                    fileChooserParams: FileChooserParams?,
                                  ): Boolean {
                                    if (!permissionCoordinator.registerFileChooser(filePathCallback)) {
                                      return false
                                    }
                                    pendingFsiFileChooserRequest =
                                      FsiFileChooserRequest.fromWebViewParams(fileChooserParams)
                                    return true
                                  }

                                  override fun onPermissionRequest(request: PermissionRequest?) {
                                    if (request == null) return
                                    val decision =
                                      permissionCoordinator.onPermissionRequest(
                                        context = hostView.context,
                                        request = request,
                                        tabId = currentTabIdState,
                                        webViewGeneration = currentWebViewGenState,
                                        allowProtectedMedia = false,
                                      )
                                    pendingWebPermissionRequest = permissionCoordinator.pendingPermission?.request
                                    if (decision.outcome == WebPermissionOutcome.REQUEST_ANDROID_PERMISSIONS) {
                                      webPermissionLauncher.launch(decision.androidPermissionsToRequest.toTypedArray())
                                    }
                                  }

                                  override fun onPermissionRequestCanceled(request: PermissionRequest?) {
                                    permissionCoordinator.cancelMatchingRequest(request)
                                    pendingWebPermissionRequest = permissionCoordinator.pendingPermission?.request
                                  }

                                  override fun onCloseWindow(window: WebView?) {
                                    cancelPendingPermissionsAndPrompts()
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
                                    val scheme = uri.scheme?.lowercase()
                                    if (request.isForMainFrame == false && BrowserUrlHelper.isSubframeAllowedScheme(scheme)) {
                                      return false
                                    }
                                    if (scheme == "blob" && pv != null) {
                                      val rootDir = ServerPreferences(hostView.context).getRootDirectory()
                                      extractAndEnqueueBlobDownload(
                                        webView = pv,
                                        blobUrl = uri.toString(),
                                        rootDir = rootDir,
                                        mimeType = null,
                                        contentDisposition = null,
                                      ) { msg -> infoBanner = msg }
                                      return true
                                    }
                                    if (scheme == "data") {
                                      val rootDir = ServerPreferences(hostView.context).getRootDirectory()
                                      val item =
                                        BrowserDownloadManager.enqueueDataUriDownload(
                                          dataUri = uri.toString(),
                                          rootDir = rootDir,
                                          mimeTypeHint = null,
                                          contentDisposition = null,
                                        )
                                      infoBanner = "Saving ${item.fileName} to ${rootDir.name}/Downloads…"
                                      return true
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

                                  override fun shouldInterceptRequest(
                                    pv: WebView?,
                                    request: WebResourceRequest?,
                                  ): WebResourceResponse? {
                                    return BrowserAdBlocker.interceptIfBlocked(
                                      enabled = currentAdBlockEnabled,
                                      url = request?.url?.toString(),
                                      isMainFrame = request?.isForMainFrame == true,
                                      pageOriginUrl = popupUrl.ifBlank { currentActiveUrl },
                                      context = hostView.context,
                                      isIncognito = currentIncognito,
                                    )
                                  }

                                  override fun onPageStarted(pv: WebView?, url: String?, favicon: Bitmap?) {
                                    installBlobCaptureShim(pv)
                                  }

                                  override fun onPageFinished(pv: WebView?, url: String?) {
                                    installBlobCaptureShim(pv)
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
                                    diagnostics =
                                      diagnostics.copy(
                                        lastSslErrorCategory = BrowserDiagnostics.classifySslError(error?.primaryError),
                                      )
                                    cancelPendingPermissionsAndPrompts()
                                    closePopupWebView()
                                    errorMessage = "Popup blocked: security certificate is not trusted."
                                  }

                                  override fun onRenderProcessGone(
                                    pv: WebView?,
                                    detail: RenderProcessGoneDetail?,
                                  ): Boolean {
                                    diagnostics =
                                      diagnostics.copy(rendererCrashCount = diagnostics.rendererCrashCount + 1)
                                    cancelPendingPermissionsAndPrompts()
                                    closePopupWebView()
                                    errorMessage = "App popup window closed unexpectedly. Tap the link again to retry."
                                    return true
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

                        override fun onConsoleMessage(consoleMessage: ConsoleMessage?): Boolean {
                          if (consoleMessage != null) {
                            val updatedEvents =
                              BrowserDiagnostics.appendConsoleEntry(
                                existing = diagnostics.consoleEvents,
                                level = consoleMessage.messageLevel().name,
                                message = consoleMessage.message(),
                                sourceId = consoleMessage.sourceId(),
                                lineNumber = consoleMessage.lineNumber(),
                                verboseEnabled = diagnostics.verboseCollectionEnabled,
                              )
                            if (updatedEvents !== diagnostics.consoleEvents) {
                              diagnostics = diagnostics.copy(consoleEvents = updatedEvents)
                            }
                          }
                          return super.onConsoleMessage(consoleMessage)
                        }

                        override fun onShowFileChooser(
                          webView: WebView?,
                          filePathCallback: ValueCallback<Array<Uri>>?,
                          fileChooserParams: FileChooserParams?,
                        ): Boolean {
                          if (!permissionCoordinator.registerFileChooser(filePathCallback)) {
                            return false
                          }
                          pendingFsiFileChooserRequest =
                            FsiFileChooserRequest.fromWebViewParams(fileChooserParams)
                          return true
                        }

                        override fun onPermissionRequest(request: PermissionRequest?) {
                          if (request == null) return
                          val decision =
                            permissionCoordinator.onPermissionRequest(
                              context = ctx,
                              request = request,
                              tabId = currentTabIdState,
                              webViewGeneration = currentWebViewGenState,
                              allowProtectedMedia = false,
                            )
                          pendingWebPermissionRequest = permissionCoordinator.pendingPermission?.request
                          if (decision.outcome == WebPermissionOutcome.REQUEST_ANDROID_PERMISSIONS) {
                            webPermissionLauncher.launch(decision.androidPermissionsToRequest.toTypedArray())
                          } else if (decision.outcome == WebPermissionOutcome.BUSY_DENIED_INCOMING) {
                            infoBanner = "Finish the current site permission prompt first."
                          }
                        }

                        override fun onPermissionRequestCanceled(request: PermissionRequest?) {
                          permissionCoordinator.cancelMatchingRequest(request)
                          pendingWebPermissionRequest = permissionCoordinator.pendingPermission?.request
                        }

                        override fun onGeolocationPermissionsShowPrompt(
                          origin: String?,
                          callback: GeolocationPermissions.Callback?,
                        ) {
                          val accepted =
                            permissionCoordinator.onGeolocationPrompt(
                              context = ctx,
                              origin = origin,
                              callback = callback,
                              tabId = currentTabIdState,
                              webViewGeneration = currentWebViewGenState,
                            )
                          if (accepted) {
                            pendingGeoPrompt = permissionCoordinator.pendingGeolocation?.let { it.origin to it.callback }
                          }
                        }

                        override fun onGeolocationPermissionsHidePrompt() {
                          permissionCoordinator.resolvePendingGeolocation(
                            allow = false,
                            currentTabId = currentTabIdState,
                            currentWebViewGeneration = currentWebViewGenState,
                          )
                          pendingGeoPrompt = permissionCoordinator.pendingGeolocation?.let { it.origin to it.callback }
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
                          val scheme = uri.scheme?.lowercase()
                          if (request.isForMainFrame == false && BrowserUrlHelper.isSubframeAllowedScheme(scheme)) {
                            return false
                          }
                          if (scheme == "blob" && view != null) {
                            val rootDir = ServerPreferences(ctx).getRootDirectory()
                            extractAndEnqueueBlobDownload(
                              webView = view,
                              blobUrl = uri.toString(),
                              rootDir = rootDir,
                              mimeType = null,
                              contentDisposition = null,
                            ) { msg -> infoBanner = msg }
                            return true
                          }
                          if (scheme == "data") {
                            val rootDir = ServerPreferences(ctx).getRootDirectory()
                            val item =
                              BrowserDownloadManager.enqueueDataUriDownload(
                                dataUri = uri.toString(),
                                rootDir = rootDir,
                                mimeTypeHint = null,
                                contentDisposition = null,
                              )
                            infoBanner = "Saving ${item.fileName} to ${rootDir.name}/Downloads…"
                            return true
                          }
                          if (BrowserUrlHelper.isAllowedNavigationScheme(scheme)) {
                            val hop = uri.toString()
                            if (request.isForMainFrame != false && BrowserPreferences.isDirectDownloadSubtitleUrl(hop)) {
                              val cookieHdr = runCatching { CookieManager.getInstance().getCookie(hop) }.getOrNull()
                              val item =
                                BrowserDownloadManager.enqueueHttpDownload(
                                  url = hop,
                                  rootDir = ServerPreferences(ctx).getRootDirectory(),
                                  userAgent = view?.settings?.userAgentString,
                                  cookieHeader = cookieHdr,
                                  referer = view?.url ?: currentActiveUrl,
                                )
                              infoBanner = "Downloading subtitle ${item.fileName}…"
                              return true
                            }
                            if (request.isForMainFrame != false) {
                              diagnostics =
                                diagnostics.copy(
                                  lastIntentOutcome = BrowserIntentOutcome.INTERNAL_WEB,
                                  navigationSequence = BrowserDiagnostics.appendNavHop(diagnostics.navigationSequence, hop),
                                )
                            }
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

                        override fun shouldInterceptRequest(
                          view: WebView?,
                          request: WebResourceRequest?,
                        ): WebResourceResponse? {
                          return BrowserAdBlocker.interceptIfBlocked(
                            enabled = currentAdBlockEnabled,
                            url = request?.url?.toString(),
                            isMainFrame = request?.isForMainFrame == true,
                            pageOriginUrl = currentActiveUrl ?: view?.url,
                            context = ctx,
                            isIncognito = currentIncognito,
                          )
                        }

                        override fun onPageStarted(
                          view: WebView?,
                          url: String?,
                          favicon: Bitmap?,
                        ) {
                          installBlobCaptureShim(view)
                          if (!url.isNullOrBlank()) {
                            activeUrl = url
                            if (!isUrlFieldFocused) {
                              urlInput = url
                            }
                            permissionCoordinator.onOriginNavigated(url)
                            pendingWebPermissionRequest = permissionCoordinator.pendingPermission?.request
                            if (permissionCoordinator.pendingGeolocation == null) {
                              pendingGeoPrompt = null
                            }
                            val sanitized = BrowserDiagnostics.sanitizeUrlOriginAndPath(url)
                            diagnostics =
                              diagnostics.copy(
                                currentOrigin = BrowserDiagnostics.extractOrigin(url),
                                finalHostPath = sanitized,
                                navigationSequence = BrowserDiagnostics.appendNavHop(diagnostics.navigationSequence, url),
                              )
                          }
                          isLoading = true
                          canGoBack = view?.canGoBack() == true
                          canGoForward = view?.canGoForward() == true
                        }

                        override fun doUpdateVisitedHistory(
                          view: WebView?,
                          url: String?,
                          isReload: Boolean,
                        ) {
                          super.doUpdateVisitedHistory(view, url, isReload)
                          if (!url.isNullOrBlank() && BrowserUrlHelper.isAllowedNavigationScheme(Uri.parse(url).scheme)) {
                            activeUrl = url
                            if (!isUrlFieldFocused) {
                              urlInput = url
                            }
                            permissionCoordinator.onOriginNavigated(url)
                            pendingWebPermissionRequest = permissionCoordinator.pendingPermission?.request
                            if (permissionCoordinator.pendingGeolocation == null) {
                              pendingGeoPrompt = null
                            }
                            val sanitized = BrowserDiagnostics.sanitizeUrlOriginAndPath(url)
                            diagnostics =
                              diagnostics.copy(
                                currentOrigin = BrowserDiagnostics.extractOrigin(url),
                                finalHostPath = sanitized,
                                navigationSequence = BrowserDiagnostics.appendNavHop(diagnostics.navigationSequence, url),
                              )
                          }
                        }

                        override fun onPageFinished(view: WebView?, url: String?) {
                          installBlobCaptureShim(view)
                          isLoading = false
                          loadProgress = 100
                          if (!url.isNullOrBlank()) {
                            activeUrl = url
                            if (!isUrlFieldFocused) {
                              urlInput = url
                            }
                            permissionCoordinator.onOriginNavigated(url)
                            pendingWebPermissionRequest = permissionCoordinator.pendingPermission?.request
                            if (permissionCoordinator.pendingGeolocation == null) {
                              pendingGeoPrompt = null
                            }
                          }
                          val resolvedTitle = view?.title.orEmpty()
                          pageTitle = resolvedTitle
                          canGoBack = view?.canGoBack() == true
                          canGoForward = view?.canGoForward() == true
                          val effectiveUrl = url ?: currentActiveUrl
                          if (!effectiveUrl.isNullOrBlank()) {
                            val sanitized = BrowserDiagnostics.sanitizeUrlOriginAndPath(effectiveUrl)
                            diagnostics =
                              diagnostics.copy(
                                currentOrigin = BrowserDiagnostics.extractOrigin(effectiveUrl),
                                finalHostPath = sanitized,
                                pageTitle = resolvedTitle,
                                navigationSequence = BrowserDiagnostics.appendNavHop(diagnostics.navigationSequence, effectiveUrl),
                              )
                          }
                          if (!currentIncognito && !url.isNullOrBlank() && BrowserUrlHelper.isAllowedNavigationScheme(Uri.parse(url).scheme)) {
                            runCatching { CookieManager.getInstance().flush() }
                            history = BrowserPreferences.recordHistoryVisit(ctx, resolvedTitle, url)
                          }
                        }

                        override fun onReceivedHttpError(
                          view: WebView?,
                          request: WebResourceRequest?,
                          errorResponse: WebResourceResponse?,
                        ) {
                          if (request?.isForMainFrame == true) {
                            diagnostics =
                              diagnostics.copy(lastMainFrameHttpStatus = errorResponse?.statusCode)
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
                            diagnostics =
                              diagnostics.copy(
                                lastMainFrameErrorCode = code,
                                lastMainFrameErrorDesc = BrowserDiagnostics.redactSensitiveText(desc, 120),
                              )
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
                          diagnostics =
                            diagnostics.copy(
                              lastSslErrorCategory = BrowserDiagnostics.classifySslError(error?.primaryError),
                            )
                          errorMessage = "Connection blocked: security certificate is not trusted."
                          lastFailedUrl = error?.url
                        }

                        override fun onRenderProcessGone(
                          view: WebView?,
                          detail: RenderProcessGoneDetail?,
                        ): Boolean {
                          isLoading = false
                          val crashed = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && detail?.didCrash() == true
                          val failedUrl = currentActiveUrl ?: pendingUrlToLoad
                          lastFailedUrl = failedUrl
                          diagnostics =
                            diagnostics.copy(rendererCrashCount = diagnostics.rendererCrashCount + 1)
                          cancelPendingPermissionsAndPrompts()
                          errorMessage =
                            if (crashed) "Web page ran out of memory or crashed. Retry or open in Chrome."
                            else "Web page renderer closed to free memory. Retry or open in Chrome."
                          if (view === webViewRef) {
                            webViewRef = null
                          }
                          if (!alreadyDestroyed) {
                            alreadyDestroyed = true
                            destroyWebViewSafely(view)
                          }
                          rendererCrashedUrl = failedUrl
                          return true
                        }
                      }

                    lastAppliedNonce = pendingLoadNonce
                    loadUrl(pendingUrlToLoad ?: urlToRender)
                    webViewRef = this
                  }
                },
                update = { wv ->
                  if (lastAppliedIncognito != currentIncognito) {
                    lastAppliedIncognito = currentIncognito
                    CookieManager.getInstance().setAcceptThirdPartyCookies(wv, !currentIncognito)
                  }
                  val target = pendingUrlToLoad
                  if (target != null && lastAppliedNonce != pendingLoadNonce) {
                    lastAppliedNonce = pendingLoadNonce
                    wv.loadUrl(target)
                  }
                },
                onRelease = { wv ->
                  cancelPendingPermissionsAndPrompts()
                  if (currentIncognito && !alreadyDestroyed) {
                    runCatching {
                      wv.clearCache(true)
                      wv.clearFormData()
                      wv.clearHistory()
                      CookieManager.getInstance().removeSessionCookies(null)
                    }
                  }
                  if (webViewRef === wv) {
                    webViewRef = null
                  }
                  if (!alreadyDestroyed) {
                    alreadyDestroyed = true
                    destroyWebViewSafely(wv)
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

      // Zoom dialog
      if (showZoomDialog) {
        AlertDialog(
          onDismissRequest = { showZoomDialog = false },
          title = { Text("${stringResource(R.string.browser_page_zoom)} ($pageZoomPercent%)") },
          text = {
            Row(
              modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              listOf(75, 100, 125, 150, 200).forEach { pct ->
                FilterChip(
                  selected = pageZoomPercent == pct,
                  onClick = {
                    pageZoomPercent = pct
                    webViewRef?.settings?.textZoom = pct
                    showZoomDialog = false
                  },
                  label = { Text("$pct%") },
                  modifier = Modifier.heightIn(min = 48.dp),
                )
              }
            }
          },
          confirmButton = {
            TextButton(onClick = { showZoomDialog = false }) { Text(stringResource(R.string.action_close)) }
          },
        )
      }

      // View Source dialog
      val src = pageSourceText
      if (src != null) {
        AlertDialog(
          onDismissRequest = { pageSourceText = null },
          title = { Text(stringResource(R.string.browser_view_source)) },
          text = {
            Surface(
              shape = RoundedCornerShape(10.dp),
              color = MaterialTheme.colorScheme.surfaceContainer,
              modifier = Modifier.fillMaxWidth().heightIn(max = 380.dp),
            ) {
              Text(
                text = src,
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace, fontSize = 11.sp),
                modifier = Modifier.verticalScroll(rememberScrollState()).padding(10.dp),
              )
            }
          },
          confirmButton = {
            TextButton(onClick = { pageSourceText = null }) { Text(stringResource(R.string.action_close)) }
          },
        )
      }

      // Geolocation permission prompt
      val geo = pendingGeoPrompt
      if (geo != null) {
        AlertDialog(
          onDismissRequest = {
            permissionCoordinator.resolvePendingGeolocation(
              allow = false,
              currentTabId = currentTabIdState,
              currentWebViewGeneration = currentWebViewGenState,
            )
            pendingGeoPrompt = null
          },
          title = { Text("Location Request") },
          text = { Text("Allow ${geo.first} to access your device location?") },
          confirmButton = {
            Button(
              onClick = {
                permissionCoordinator.resolvePendingGeolocation(
                  allow = true,
                  currentTabId = currentTabIdState,
                  currentWebViewGeneration = currentWebViewGenState,
                )
                pendingGeoPrompt = null
              },
              modifier = Modifier.heightIn(min = 48.dp),
            ) { Text("Allow") }
          },
          dismissButton = {
            TextButton(
              onClick = {
                permissionCoordinator.resolvePendingGeolocation(
                  allow = false,
                  currentTabId = currentTabIdState,
                  currentWebViewGeneration = currentWebViewGenState,
                )
                pendingGeoPrompt = null
              },
              modifier = Modifier.heightIn(min = 48.dp),
            ) { Text("Block") }
          },
        )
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
            key(activePopup) {
              AndroidView(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                factory = { activePopup },
              )
            }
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

  if (showDownloadsSheet) {
    BrowserDownloadsDialog(
      downloads = downloadsList,
      rootDir = sharedRootDir,
      onCancelDownload = { BrowserDownloadManager.cancelDownload(it) },
      onRetryDownload = { BrowserDownloadManager.retryDownload(it, sharedRootDir) },
      onRemoveDownload = { BrowserDownloadManager.removeDownload(it) },
      onClearFinished = { BrowserDownloadManager.clearFinished() },
      onOpenFile = { file ->
        infoBanner = "Saved at ${file.name} in /Downloads"
        onOpenDownloadsFolder?.invoke()
      },
      onDeleteSavedFile = { file ->
        runCatching { file.delete() }
      },
      onOpenDownloadsFolder = onOpenDownloadsFolder,
      onDismiss = { showDownloadsSheet = false },
    )
  }

  pendingFsiFileChooserRequest?.let { chooserReq ->
    InAppFsiFileSelectorDialog(
      request = chooserReq,
      onFilesSelected = { uris ->
        pendingFsiFileChooserRequest = null
        permissionCoordinator.completeFileChooser(uris)
      },
      onCancel = {
        pendingFsiFileChooserRequest = null
        permissionCoordinator.completeFileChooser(null)
      },
    )
  }

  if (showPageMediaDialog) {
    AlertDialog(
      onDismissRequest = { showPageMediaDialog = false },
      modifier = Modifier.testTag("hub_browser_page_media_dialog"),
      title = { Text("Save Video / Subtitles") },
      text = {
        Column(
          modifier = Modifier.fillMaxWidth().heightIn(max = 380.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          when {
            scanningPageMedia -> {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(vertical = 12.dp),
              ) {
                CircularProgressIndicator(modifier = Modifier.size(22.dp))
                Text("Scanning page for videos, audio, and subtitles…", style = MaterialTheme.typography.bodySmall)
              }
            }
            detectedPageMedia.isEmpty() -> {
              Text(
                "No direct downloadable videos, audio, or subtitle links were found on this page yet. Start playing the video or open the subtitle page, then scan again.\n\nNote: Encrypted/DRM or segmented HLS streams may not expose a direct file URL.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            else -> {
              LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(detectedPageMedia, key = { it.url }) { media ->
                  Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier =
                      Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                          val targetWv = webViewRef
                          val rootDir = sharedRootDir
                          when {
                            media.url.startsWith("data:", ignoreCase = true) -> {
                              val item =
                                BrowserDownloadManager.enqueueDataUriDownload(
                                  dataUri = media.url,
                                  rootDir = rootDir,
                                  mimeTypeHint = media.mimeType,
                                  contentDisposition = media.suggestedName?.let { "attachment; filename=\"$it\"" },
                                )
                              infoBanner = "Saving ${item.fileName} to /Downloads…"
                            }
                            media.url.startsWith("blob:", ignoreCase = true) && targetWv != null -> {
                              extractAndEnqueueBlobDownload(
                                webView = targetWv,
                                blobUrl = media.url,
                                rootDir = rootDir,
                                mimeType = media.mimeType,
                                contentDisposition = media.suggestedName?.let { "attachment; filename=\"$it\"" },
                                suggestedFileName = media.suggestedName,
                              ) { msg -> infoBanner = msg }
                            }
                            else -> {
                              val cookieHdr = runCatching { CookieManager.getInstance().getCookie(media.url) }.getOrNull()
                              val item =
                                BrowserDownloadManager.enqueueHttpDownload(
                                  url = media.url,
                                  rootDir = rootDir,
                                  userAgent = targetWv?.settings?.userAgentString,
                                  mimeType = media.mimeType,
                                  cookieHeader = cookieHdr,
                                  referer = targetWv?.url ?: currentActiveUrl,
                                  suggestedFileName = media.suggestedName,
                                )
                              infoBanner = "Downloading ${item.fileName} to /Downloads…"
                            }
                          }
                          showPageMediaDialog = false
                        },
                  ) {
                    Row(
                      modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                      Icon(
                        imageVector = Icons.Outlined.Download,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                      )
                      Column(modifier = Modifier.weight(1f)) {
                        Text(
                          text = media.label,
                          style = MaterialTheme.typography.bodyMedium,
                          fontWeight = FontWeight.Medium,
                          maxLines = 2,
                          overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                          text = "${media.kind.uppercase()} • ${BrowserDiagnostics.sanitizeUrlOriginAndPath(media.url)}",
                          style = MaterialTheme.typography.labelSmall,
                          color = MaterialTheme.colorScheme.onSurfaceVariant,
                          maxLines = 1,
                          overflow = TextOverflow.Ellipsis,
                        )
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
        TextButton(
          onClick = { showPageMediaDialog = false },
          modifier = Modifier.heightIn(min = 48.dp),
        ) {
          Text(stringResource(R.string.action_close))
        }
      },
    )
  }

  if (showTabsDialog) {
    BrowserTabsDialog(
      tabs = tabs,
      activeTabId = activeTabId,
      onSelectTab = { id ->
        val selected = tabs.firstOrNull { it.id == id }
        if (selected != null) {
          cancelPendingPermissionsAndPrompts()
          activeTabId = selected.id
          incognitoEnabled = selected.isIncognito
          desktopMode = selected.isDesktopMode
          showTabsDialog = false
          splitViewEnabled = false
          if (selected.url != null) {
            navigateToResolved(selected.url)
          } else {
            goHome()
          }
        }
      },
      onCloseTab = { id ->
        cancelPendingPermissionsAndPrompts()
        val closed = tabs.firstOrNull { it.id == id }
        val remaining = tabs.filterNot { it.id == id }
        val closedLastIncognito = closed?.isIncognito == true && remaining.none { it.isIncognito }
        if (closedLastIncognito) {
          BrowserSiteCompatibilityPolicy.clearPrivateSessionAllowlist()
          runCatching {
            CookieManager.getInstance().removeSessionCookies(null)
            CookieManager.getInstance().flush()
          }
          runCatching {
            webViewRef?.clearCache(true)
            webViewRef?.clearFormData()
            webViewRef?.clearHistory()
          }
          infoBanner = "Private session data cleared."
        }
        if (remaining.isEmpty()) {
          val fresh = BrowserTabState(isIncognito = false)
          tabs = listOf(fresh)
          activeTabId = fresh.id
          incognitoEnabled = false
          goHome()
        } else {
          tabs = remaining
          if (activeTabId == id) {
            val next = remaining.first()
            activeTabId = next.id
            incognitoEnabled = next.isIncognito
            desktopMode = next.isDesktopMode
            if (next.url != null) navigateToResolved(next.url) else goHome()
          }
        }
      },
      onNewTab = { isPriv ->
        cancelPendingPermissionsAndPrompts()
        val fresh = BrowserTabState(isIncognito = isPriv, isDesktopMode = desktopMode)
        tabs = tabs + fresh
        activeTabId = fresh.id
        incognitoEnabled = isPriv
        showTabsDialog = false
        splitViewEnabled = false
        goHome()
      },
      onDismiss = { showTabsDialog = false },
    )
  }

  val liveSiteBypassed =
    BrowserSiteCompatibilityPolicy.isAdBlockBypassed(context, activeUrl, incognitoEnabled)
  val liveDiagnosticsSnapshot =
    diagnostics.copy(
      currentOrigin = BrowserDiagnostics.extractOrigin(activeUrl),
      pageTitle = pageTitle,
      effectiveProfile = if (desktopMode) "Desktop" else "Mobile",
      incognitoEnabled = incognitoEnabled,
      cookiePolicySummary =
        if (incognitoEnabled) "First-party only (Private Mode)"
        else "First-party & third-party enabled",
      adBlockEnabled = adBlockEnabled,
      siteAdBlockBypassed = liveSiteBypassed,
      blockedRequestCount = blockedTrackerCount,
      activeDownloadCount = activeDownloadCount,
      completedDownloadCount = downloadsList.count { it.status == BrowserDownloadStatus.COMPLETED },
      failedDownloadCount = downloadsList.count { it.status == BrowserDownloadStatus.FAILED },
      pendingPermissionCount = permissionCoordinator.activePermissionCount(),
      pendingFileChooserCount = permissionCoordinator.activeFileChooserCount(),
      pendingGeolocationCount = permissionCoordinator.activeGeolocationCount(),
      openPopupCount = if (popupWebView != null) 1 else 0,
      isMediaFullscreen = customFullscreenView != null,
    )

  val siteDialogUrl = activeUrl
  if (showSiteInfoDialog && siteDialogUrl != null) {
    val camAllowed =
      ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
    val micAllowed =
      ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    val locAllowed =
      ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
    BrowserSiteInfoDialog(
      origin = BrowserDiagnostics.extractOrigin(siteDialogUrl),
      registrableHost = BrowserSiteCompatibilityPolicy.extractRegistrableHost(siteDialogUrl),
      isSecureHttps = siteDialogUrl.startsWith("https://", ignoreCase = true),
      desktopMode = desktopMode,
      incognitoEnabled = incognitoEnabled,
      adBlockEnabled = adBlockEnabled,
      allowSiteResources = liveSiteBypassed,
      cameraPermissionGranted = camAllowed,
      micPermissionGranted = micAllowed,
      locationPermissionGranted = locAllowed,
      onToggleAllowSiteResources = { allow ->
        BrowserSiteCompatibilityPolicy.setAdBlockBypassed(
          context = context,
          pageUrl = siteDialogUrl,
          allowSiteResources = allow,
          isIncognito = incognitoEnabled,
        )
        webViewRef?.reload()
        infoBanner =
          if (allow) "Allowing site resources for this site."
          else "Shields active for this site."
      },
      onToggleDesktopMode = { toggleDesktopMode() },
      onOpenInChrome = { openInChromeBrowser(siteDialogUrl) },
      onOpenInCustomTab = { openInCustomTab(siteDialogUrl) },
      onReloadSite = {
        errorMessage = null
        webViewRef?.reload()
      },
      onCopyDiagnostics = {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val report = BrowserDiagnostics.formatRedactedReport(liveDiagnosticsSnapshot)
        cm.setPrimaryClip(ClipData.newPlainText("Browser Diagnostics", report))
        infoBanner = "Redacted diagnostics copied."
      },
      onDismiss = { showSiteInfoDialog = false },
    )
  }

  if (showDiagnosticsDialog) {
    BrowserDiagnosticsDialog(
      snapshot = liveDiagnosticsSnapshot,
      onToggleVerbose = { enabled ->
        diagnostics = diagnostics.copy(verboseCollectionEnabled = enabled)
      },
      onCopyReport = { report ->
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("Browser Diagnostics", report))
        infoBanner = "Redacted diagnostics copied."
      },
      onClearConsoleEvents = {
        diagnostics = diagnostics.copy(consoleEvents = emptyList(), navigationSequence = emptyList())
      },
      onDismiss = { showDiagnosticsDialog = false },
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
            val bookmarksListState = rememberLazyListState()
            LazyColumn(
              state = bookmarksListState,
              modifier = Modifier.mouseDragToScrollLazy(bookmarksListState),
              verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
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
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                  ) {
                    SiteFaviconAvatar(url = item.url, size = 24.dp)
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
            val historyListState = rememberLazyListState()
            LazyColumn(
              state = historyListState,
              modifier = Modifier.weight(1f, fill = false).mouseDragToScrollLazy(historyListState),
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
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                  ) {
                    SiteFaviconAvatar(url = h.url, size = 24.dp)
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
  onOpenSignIn: () -> Unit = {},
) {
  val startPageScrollState = rememberScrollState()
  Box(
    modifier = Modifier.fillMaxSize(),
    contentAlignment = Alignment.TopCenter,
  ) {
    Column(
      modifier =
        Modifier.widthIn(max = 600.dp)
          .fillMaxSize()
          .mouseDragToScroll(startPageScrollState)
          .verticalScroll(startPageScrollState)
          .padding(horizontal = 20.dp, vertical = 24.dp),
      verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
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
          Column(modifier = Modifier.weight(1f)) {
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
          IconButton(
            onClick = onOpenSignIn,
            modifier = Modifier.testTag("hub_browser_account_btn"),
          ) {
            Icon(
              imageVector = Icons.Outlined.AccountCircle,
              contentDescription = "Google Sign-In & Account",
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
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
                  if (shortcut.id == "local_server") {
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
                  } else {
                    SiteFaviconAvatar(url = shortcut.url, size = 34.dp)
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
