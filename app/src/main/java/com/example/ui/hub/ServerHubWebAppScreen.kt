package com.example.ui.hub

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DesktopWindows
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Smartphone
import androidx.compose.material.icons.outlined.SpaceDashboard
import androidx.compose.material.icons.outlined.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.R
import com.example.lanfilebox.hub.AppIntentRouter
import com.example.lanfilebox.hub.MobileAppItem
import com.example.lanfilebox.hub.MobileAppsCatalog
import com.example.ui.RealAppIconBadge
import com.example.ui.attachWebViewMouseNavigation
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import org.json.JSONObject

internal data class WebAppOfflineSnapshot(
  val archiveFile: File,
  val url: String,
  val savedAtMs: Long,
  val appId: String = "",
  val title: String = "",
  val sizeBytes: Long = 0L,
)

internal object WebAppOfflineArchiveStore {
  private const val DIR_NAME = "webapp_snapshots"
  private const val PREFS_NAME = "lan_filebox_webapp_prefs"
  private const val DESKTOP_USER_AGENT =
    "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Safari/537.36"

  private fun sanitizeAppId(appId: String): String {
    val clean = appId.trim().replace(Regex("[^a-zA-Z0-9._-]"), "_")
    return clean.ifBlank { "webapp" }.take(64)
  }

  private fun snapshotDir(context: Context): File =
    File(context.applicationContext.filesDir, DIR_NAME).apply {
      if (!exists()) mkdirs()
    }

  fun archiveFileFor(context: Context, appId: String): File =
    File(snapshotDir(context), "${sanitizeAppId(appId)}.mht")

  private fun metaFileFor(context: Context, appId: String): File =
    File(snapshotDir(context), "${sanitizeAppId(appId)}.meta.json")

  fun isDesktopMode(context: Context, appId: String): Boolean {
    return runCatching {
      context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        .getBoolean("desktop_${sanitizeAppId(appId)}", false)
    }.getOrDefault(false)
  }

  fun setDesktopMode(context: Context, appId: String, enabled: Boolean) {
    runCatching {
      context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        .edit()
        .putBoolean("desktop_${sanitizeAppId(appId)}", enabled)
        .apply()
    }
  }

  fun buildUserAgent(defaultUa: String?, desktopMode: Boolean): String {
    if (desktopMode) return DESKTOP_USER_AGENT
    return defaultUa
      ?.replace("; wv", "")
      ?.replace("Version/4.0 ", "")
      .orEmpty()
  }

  fun recordSavedMetadata(
    context: Context,
    appId: String,
    url: String,
    savedAtMs: Long = System.currentTimeMillis(),
    title: String = "",
  ) {
    runCatching {
      val obj = JSONObject().apply {
        put("appId", sanitizeAppId(appId))
        put("url", url)
        put("title", title)
        put("savedAtMs", savedAtMs)
      }
      metaFileFor(context, appId).writeText(obj.toString())
    }
  }

  fun getSavedSnapshot(context: Context, appId: String): WebAppOfflineSnapshot? {
    val cleanId = sanitizeAppId(appId)
    val archive = archiveFileFor(context, cleanId)
    if (!archive.exists() || archive.length() <= 0L) return null
    val meta = runCatching { JSONObject(metaFileFor(context, cleanId).readText()) }.getOrNull()
    val savedAtMs = meta?.optLong("savedAtMs", archive.lastModified()) ?: archive.lastModified()
    val url = meta?.optString("url", "").orEmpty()
    val title = meta?.optString("title", "").orEmpty().ifBlank { cleanId }
    return WebAppOfflineSnapshot(
      archiveFile = archive,
      url = url,
      savedAtMs = savedAtMs,
      appId = cleanId,
      title = title,
      sizeBytes = archive.length(),
    )
  }

  fun listSnapshots(context: Context): List<WebAppOfflineSnapshot> {
    val dir = snapshotDir(context)
    val files = dir.listFiles { f -> f.isFile && f.name.endsWith(".mht") && f.length() > 0L }.orEmpty()
    return files.mapNotNull { archive ->
      val appId = archive.name.removeSuffix(".mht")
      getSavedSnapshot(context, appId)
    }.sortedByDescending { it.savedAtMs }
  }

  fun deleteSnapshot(context: Context, appId: String): Boolean {
    val cleanId = sanitizeAppId(appId)
    val deletedArchive = archiveFileFor(context, cleanId).delete()
    metaFileFor(context, cleanId).delete()
    return deletedArchive
  }

  fun clearAllSnapshots(context: Context): Int {
    val dir = snapshotDir(context)
    var count = 0
    dir.listFiles().orEmpty().forEach { f ->
      if (f.isFile && f.delete() && f.name.endsWith(".mht")) {
        count++
      }
    }
    return count
  }

  fun formatSavedTimestamp(savedAtMs: Long): String {
    if (savedAtMs <= 0L) return "recently"
    return runCatching {
      SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date(savedAtMs))
    }.getOrDefault("recently")
  }

  fun formatSize(bytes: Long): String {
    return when {
      bytes >= 1024L * 1024L -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
      bytes >= 1024L -> "${bytes / 1024L} KB"
      else -> "$bytes B"
    }
  }
}

/**
 * Full-screen standalone Web App host rendered inside FSI with zero browser chrome
 * (no address bar, tabs, bookmarks, or browser toolbar). Feels like a native app.
 *
 * Remembers the last visited HTTPS URL per [appId], saves an offline WebArchive snapshot
 * of the last loaded screen so it stays viewable offline, offers a discreet floating
 * Quick App Switcher pill, and routes Back through web history until returning to Apps home.
 */
@OptIn(ExperimentalMaterial3Api::class)
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun ServerHubWebAppScreen(
  appTitle: String,
  initialUrl: String,
  accentColor: Color,
  onBackToApps: () -> Unit,
  appId: String = "webapp",
  rememberedUrl: String? = null,
  recentApps: List<MobileAppItem> = emptyList(),
  onPersistLastUrl: (String) -> Unit = {},
  onClearLastUrl: () -> Unit = {},
  onSwitchApp: (MobileAppItem) -> Unit = {},
  onCloseToHub: (() -> Unit)? = null,
) {
  val context = LocalContext.current
  val safeInitialUrl = remember(initialUrl) {
    AppIntentRouter.sanitizeWebUrl(initialUrl) ?: "https://www.google.com"
  }
  val startUrl = remember(safeInitialUrl, rememberedUrl) {
    rememberedUrl?.takeIf { MobileAppsCatalog.isSafeHttpsUrl(it) } ?: safeInitialUrl
  }

  var webViewRef by remember { mutableStateOf<WebView?>(null) }
  var progress by remember { mutableIntStateOf(0) }
  var isLoading by remember { mutableStateOf(true) }
  var loadError by remember { mutableStateOf<String?>(null) }
  var showingOfflineSnapshot by remember { mutableStateOf(false) }
  var offlineSavedAtMs by remember { mutableLongStateOf(0L) }
  var lastLiveAttemptUrl by remember(startUrl) { mutableStateOf(startUrl) }
  var mainFrameFailedThisLoad by remember { mutableStateOf(false) }
  var customView by remember { mutableStateOf<View?>(null) }
  var customViewCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }
  var showSwitcherSheet by remember { mutableStateOf(false) }
  var showSnapshotsDialog by remember { mutableStateOf(false) }
  var savedSnapshotsList by remember { mutableStateOf<List<WebAppOfflineSnapshot>>(emptyList()) }
  var desktopMode by remember(appId) { mutableStateOf(WebAppOfflineArchiveStore.isDesktopMode(context, appId)) }
  var defaultMobileUa by remember { mutableStateOf<String?>(null) }
  var pullRefreshDistancePx by remember { mutableFloatStateOf(0f) }

  fun exitFullscreenVideo() {
    val cb = customViewCallback
    customView = null
    customViewCallback = null
    runCatching { cb?.onCustomViewHidden() }
  }

  fun retryLivePage(targetUrl: String? = null) {
    val wv = webViewRef ?: return
    val urlToLoad = targetUrl ?: lastLiveAttemptUrl.takeIf { MobileAppsCatalog.isSafeHttpsUrl(it) } ?: startUrl
    showingOfflineSnapshot = false
    mainFrameFailedThisLoad = false
    loadError = null
    isLoading = true
    pullRefreshDistancePx = 0f
    wv.settings.allowFileAccess = false
    wv.settings.cacheMode = WebSettings.LOAD_DEFAULT
    wv.loadUrl(urlToLoad)
  }

  fun openSnapshotOffline(snapshot: WebAppOfflineSnapshot) {
    val wv = webViewRef ?: return
    showSnapshotsDialog = false
    showSwitcherSheet = false
    showingOfflineSnapshot = true
    offlineSavedAtMs = snapshot.savedAtMs
    loadError = null
    isLoading = false
    wv.settings.allowFileAccess = true
    wv.loadUrl(Uri.fromFile(snapshot.archiveFile).toString())
  }

  fun toggleDesktopMode() {
    val next = !desktopMode
    desktopMode = next
    WebAppOfflineArchiveStore.setDesktopMode(context, appId, next)
    webViewRef?.let { wv ->
      wv.settings.userAgentString = WebAppOfflineArchiveStore.buildUserAgent(defaultMobileUa ?: wv.settings.userAgentString, next)
      wv.settings.useWideViewPort = true
      wv.settings.loadWithOverviewMode = true
      retryLivePage()
    }
  }

  fun handleBack() {
    val wv = webViewRef
    when {
      showSnapshotsDialog -> showSnapshotsDialog = false
      showSwitcherSheet -> showSwitcherSheet = false
      customView != null -> exitFullscreenVideo()
      showingOfflineSnapshot -> onBackToApps()
      wv != null && wv.canGoBack() -> wv.goBack()
      else -> onBackToApps()
    }
  }

  BackHandler { handleBack() }

  DisposableEffect(appId) {
    onDispose {
      exitFullscreenVideo()
      webViewRef?.let { wv ->
        runCatching { CookieManager.getInstance().flush() }
        runCatching {
          wv.stopLoading()
          wv.destroy()
        }
      }
      webViewRef = null
    }
  }

  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(MaterialTheme.colorScheme.background)
      .testTag("fsi_webapp_fullscreen_screen"),
  ) {
    // Full-screen WebView edge-to-edge within safe system bars & keyboard IME
    androidx.compose.runtime.key(appId, safeInitialUrl) {
      AndroidView(
        modifier = Modifier
          .fillMaxSize()
          .statusBarsPadding()
          .navigationBarsPadding()
          .imePadding(),
        factory = { ctx ->
          WebView(ctx).apply {
            layoutParams = ViewGroup.LayoutParams(
              ViewGroup.LayoutParams.MATCH_PARENT,
              ViewGroup.LayoutParams.MATCH_PARENT,
            )
            settings.apply {
              javaScriptEnabled = true
              domStorageEnabled = true
              databaseEnabled = false
              allowFileAccess = false
              allowContentAccess = false
              @Suppress("DEPRECATION")
              allowFileAccessFromFileURLs = false
              @Suppress("DEPRECATION")
              allowUniversalAccessFromFileURLs = false
              javaScriptCanOpenWindowsAutomatically = false
              setSupportMultipleWindows(false)
              loadWithOverviewMode = true
              useWideViewPort = true
              builtInZoomControls = true
              displayZoomControls = false
              mediaPlaybackRequiresUserGesture = false
              cacheMode = WebSettings.LOAD_DEFAULT
              mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
              defaultMobileUa = WebAppOfflineArchiveStore.buildUserAgent(settings.userAgentString, false)
              userAgentString = WebAppOfflineArchiveStore.buildUserAgent(defaultMobileUa, desktopMode)
            }
            runCatching {
              val cm = CookieManager.getInstance()
              cm.setAcceptCookie(true)
              cm.setAcceptThirdPartyCookies(this, true)
            }

            // Lightweight pull-to-refresh only when scrolled to top (scrollY == 0)
            var pullStartY = -1f
            setOnTouchListener { v, event ->
              when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                  pullStartY = if (v.scrollY <= 0 && !isLoading) event.y else -1f
                  pullRefreshDistancePx = 0f
                }
                MotionEvent.ACTION_MOVE -> {
                  if (pullStartY >= 0f && v.scrollY <= 0) {
                    val dy = event.y - pullStartY
                    if (dy > 24f) {
                      pullRefreshDistancePx = dy.coerceAtMost(240f)
                    } else if (dy < 0f) {
                      pullStartY = -1f
                      pullRefreshDistancePx = 0f
                    }
                  } else {
                    pullStartY = -1f
                    pullRefreshDistancePx = 0f
                  }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                  val shouldReload = pullStartY >= 0f && pullRefreshDistancePx >= 180f
                  pullStartY = -1f
                  pullRefreshDistancePx = 0f
                  if (shouldReload) {
                    retryLivePage()
                  }
                }
              }
              false
            }

            webViewClient = object : WebViewClient() {
              override fun shouldOverrideUrlLoading(
                view: WebView?,
                request: WebResourceRequest?,
              ): Boolean {
                val uri = request?.url ?: return false
                val scheme = uri.scheme?.lowercase().orEmpty()
                return when (scheme) {
                  "http", "https" -> {
                    showingOfflineSnapshot = false
                    view?.settings?.allowFileAccess = false
                    false
                  }
                  "tel", "mailto", "sms" -> {
                    runCatching {
                      ctx.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }
                    true
                  }
                  else -> true // Block file://, content://, javascript:, and unknown schemes
                }
              }

              override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                val isFileArchive = url?.startsWith("file://") == true
                if (!isFileArchive) {
                  showingOfflineSnapshot = false
                  view?.settings?.allowFileAccess = false
                  mainFrameFailedThisLoad = false
                  if (!url.isNullOrBlank() && MobileAppsCatalog.isSafeHttpsUrl(url)) {
                    lastLiveAttemptUrl = url
                  }
                }
                isLoading = !isFileArchive
                loadError = null
              }

              override fun onPageFinished(view: WebView?, url: String?) {
                isLoading = false
                progress = 100
                runCatching { CookieManager.getInstance().flush() }
                val isLiveHttps = !url.isNullOrBlank() && MobileAppsCatalog.isSafeHttpsUrl(url)
                if (isLiveHttps && !showingOfflineSnapshot && !mainFrameFailedThisLoad) {
                  view?.settings?.allowFileAccess = false
                  onPersistLastUrl(url)
                  val archiveFile = WebAppOfflineArchiveStore.archiveFileFor(ctx, appId)
                  runCatching {
                    view?.saveWebArchive(archiveFile.absolutePath, false) { savedPath ->
                      if (!savedPath.isNullOrBlank()) {
                        WebAppOfflineArchiveStore.recordSavedMetadata(ctx, appId, url, title = appTitle)
                      }
                    }
                  }
                } else if (url?.startsWith("file://") == true) {
                  // Disable file access immediately after reading our single app-private archive
                  view?.settings?.allowFileAccess = false
                }
              }

              override fun onReceivedError(
                view: WebView?,
                request: WebResourceRequest?,
                error: WebResourceError?,
              ) {
                if (request?.isForMainFrame == true) {
                  val failingUrl = request.url?.toString()
                  if (failingUrl?.startsWith("file://") == true) {
                    isLoading = false
                    showingOfflineSnapshot = false
                    view?.settings?.allowFileAccess = false
                    loadError = "Unable to load $appTitle. Check your internet connection."
                    return
                  }
                  mainFrameFailedThisLoad = true
                  isLoading = false
                  val snapshot = WebAppOfflineArchiveStore.getSavedSnapshot(ctx, appId)
                  if (snapshot != null && view != null) {
                    showingOfflineSnapshot = true
                    offlineSavedAtMs = snapshot.savedAtMs
                    loadError = null
                    view.settings.allowFileAccess = true
                    view.loadUrl(Uri.fromFile(snapshot.archiveFile).toString())
                  } else {
                    loadError = error?.description?.toString()?.takeIf { it.isNotBlank() }
                      ?: "Unable to load $appTitle. Check your internet connection."
                  }
                }
              }

              override fun onRenderProcessGone(
                view: WebView?,
                detail: RenderProcessGoneDetail?,
              ): Boolean {
                loadError = "$appTitle stopped unexpectedly. Tap Retry to reopen."
                webViewRef = null
                return true
              }
            }

            webChromeClient = object : WebChromeClient() {
              override fun onProgressChanged(view: WebView?, newProgress: Int) {
                progress = newProgress
                if (newProgress >= 100) isLoading = false
              }

              override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                if (view == null) return
                if (customView != null) {
                  callback?.onCustomViewHidden()
                  return
                }
                customView = view
                customViewCallback = callback
              }

              override fun onHideCustomView() {
                exitFullscreenVideo()
              }
            }

            attachWebViewMouseNavigation(
              webView = this,
              onNavigateBack = { handleBack() },
              onNavigateForward = { if (canGoBackOrForward(1)) goForward() },
            )

            webViewRef = this
            loadUrl(startUrl)
          }
        },
      )
    }

    // Discreet offline snapshot pill banner when viewing saved last screen offline
    if (showingOfflineSnapshot && loadError == null && customView == null) {
      val savedLabel = remember(offlineSavedAtMs) {
        WebAppOfflineArchiveStore.formatSavedTimestamp(offlineSavedAtMs)
      }
      Surface(
        shape = RoundedCornerShape(999.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.94f),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.45f)),
        shadowElevation = 4.dp,
        modifier = Modifier
          .align(Alignment.TopCenter)
          .statusBarsPadding()
          .padding(horizontal = 12.dp, vertical = 8.dp)
          .testTag("fsi_webapp_offline_banner"),
      ) {
        Row(
          modifier = Modifier.padding(start = 12.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Icon(
            imageVector = Icons.Outlined.CloudOff,
            contentDescription = null,
            tint = accentColor,
            modifier = Modifier.size(16.dp),
          )
          Text(
            text = stringResource(R.string.webapp_offline_banner_format, savedLabel),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          TextButton(
            onClick = { retryLivePage() },
            modifier = Modifier.heightIn(min = 48.dp).testTag("fsi_webapp_offline_retry_btn"),
          ) {
            Text(stringResource(R.string.webapp_retry_live), fontWeight = FontWeight.Bold)
          }
        }
      }
    }

    // Pull-to-refresh floating indicator
    if (pullRefreshDistancePx > 40f && customView == null) {
      val progressFrac = (pullRefreshDistancePx / 180f).coerceIn(0f, 1f)
      Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shadowElevation = 6.dp,
        modifier = Modifier
          .align(Alignment.TopCenter)
          .statusBarsPadding()
          .padding(top = 12.dp)
          .size(40.dp)
          .testTag("fsi_webapp_pull_refresh_indicator"),
      ) {
        Box(contentAlignment = Alignment.Center) {
          CircularProgressIndicator(
            progress = { progressFrac },
            color = accentColor,
            strokeWidth = 3.dp,
            modifier = Modifier.size(22.dp),
          )
        }
      }
    }

    // Ultra-slim top loading bar (disappears automatically once loaded)
    AnimatedVisibility(
      visible = isLoading && progress < 100 && loadError == null && !showingOfflineSnapshot,
      enter = fadeIn(),
      exit = fadeOut(),
      modifier = Modifier
        .align(Alignment.TopCenter)
        .statusBarsPadding()
        .fillMaxWidth(),
    ) {
      LinearProgressIndicator(
        progress = { (progress / 100f).coerceIn(0.05f, 1f) },
        color = accentColor,
        trackColor = Color.Transparent,
        modifier = Modifier.fillMaxWidth().height(2.5.dp),
      )
    }

    // Native fullscreen video overlay when a web app plays fullscreen media
    val videoView = customView
    if (videoView != null) {
      Box(
        modifier = Modifier
          .fillMaxSize()
          .background(Color.Black),
      ) {
        AndroidView(
          modifier = Modifier.fillMaxSize(),
          factory = { ctx ->
            FrameLayout(ctx).apply {
              layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
              )
            }
          },
          update = { container ->
            container.removeAllViews()
            (videoView.parent as? ViewGroup)?.removeView(videoView)
            container.addView(
              videoView,
              FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
              ),
            )
          },
        )
      }
    }

    // Subtle edge pill to open Quick App Switcher without adding any browser top bar
    if (videoView == null && loadError == null) {
      Surface(
        onClick = { showSwitcherSheet = true },
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.88f),
        shadowElevation = 6.dp,
        modifier = Modifier
          .align(Alignment.BottomEnd)
          .navigationBarsPadding()
          .imePadding()
          .padding(end = 12.dp, bottom = 14.dp)
          .minimumInteractiveComponentSize()
          .testTag("fsi_webapp_switcher_pill"),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Icon(
            imageVector = Icons.Outlined.Layers,
            contentDescription = "Switch app or quick actions",
            tint = accentColor,
            modifier = Modifier.size(18.dp),
          )
        }
      }
    }

    // Clean full-screen offline / load error overlay (when no offline saved copy exists yet)
    val errorText = loadError
    if (errorText != null) {
      Surface(
        color = MaterialTheme.colorScheme.background,
        modifier = Modifier
          .fillMaxSize()
          .statusBarsPadding()
          .navigationBarsPadding(),
      ) {
        Column(
          modifier = Modifier
            .fillMaxSize()
            .padding(28.dp),
          verticalArrangement = Arrangement.Center,
          horizontalAlignment = Alignment.CenterHorizontally,
        ) {
          Icon(
            imageVector = Icons.Outlined.WifiOff,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(56.dp),
          )
          Spacer(modifier = Modifier.height(14.dp))
          Text(
            text = "$appTitle couldn't load",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
          )
          Spacer(modifier = Modifier.height(6.dp))
          Text(
            text = errorText,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
          )
          Spacer(modifier = Modifier.height(22.dp))
          Button(
            onClick = {
              val wv = webViewRef
              if (wv != null) {
                retryLivePage()
              } else {
                onBackToApps()
              }
            },
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.heightIn(min = 48.dp).testTag("fsi_webapp_retry_btn"),
          ) {
            Text("Try Again")
          }
          Spacer(modifier = Modifier.height(10.dp))
          OutlinedButton(
            onClick = onBackToApps,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.heightIn(min = 48.dp).testTag("fsi_webapp_back_btn"),
          ) {
            Text("Back to Apps")
          }
        }
      }
    }

    if (showSwitcherSheet) {
      val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
      ModalBottomSheet(
        onDismissRequest = { showSwitcherSheet = false },
        sheetState = sheetState,
      ) {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 8.dp)
            .navigationBarsPadding(),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Text(
            text = appTitle,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
          )

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            OutlinedButton(
              onClick = {
                showSwitcherSheet = false
                retryLivePage()
              },
              modifier = Modifier.weight(1f).heightIn(min = 48.dp),
            ) {
              Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(4.dp))
              Text("Reload", maxLines = 1)
            }
            OutlinedButton(
              onClick = {
                showSwitcherSheet = false
                onClearLastUrl()
                retryLivePage(safeInitialUrl)
              },
              modifier = Modifier.weight(1f).heightIn(min = 48.dp),
            ) {
              Icon(Icons.Outlined.Home, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(4.dp))
              Text("Start Page", maxLines = 1)
            }
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            OutlinedButton(
              onClick = {
                showSwitcherSheet = false
                toggleDesktopMode()
              },
              modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("switcher_desktop_mode_btn"),
            ) {
              Icon(
                if (desktopMode) Icons.Outlined.Smartphone else Icons.Outlined.DesktopWindows,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
              )
              Spacer(Modifier.width(4.dp))
              Text(
                if (desktopMode) stringResource(R.string.webapp_mobile_mode)
                else stringResource(R.string.webapp_desktop_mode),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
            OutlinedButton(
              onClick = {
                savedSnapshotsList = WebAppOfflineArchiveStore.listSnapshots(context)
                showSwitcherSheet = false
                showSnapshotsDialog = true
              },
              modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("switcher_snapshots_btn"),
            ) {
              Icon(Icons.Outlined.FolderZip, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(4.dp))
              Text(stringResource(R.string.webapp_snapshots_title), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
          }

          if (recentApps.isNotEmpty()) {
            HorizontalDivider()
            Text(
              text = "Quick Switch Apps",
              style = MaterialTheme.typography.labelLarge,
              fontWeight = FontWeight.SemiBold,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(androidx.compose.foundation.rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
              recentApps.filterNot { it.id == appId }.forEach { candidate ->
                Column(
                  modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .clickable {
                      showSwitcherSheet = false
                      onSwitchApp(candidate)
                    }
                    .padding(6.dp)
                    .testTag("quick_switch_${candidate.id}"),
                  horizontalAlignment = Alignment.CenterHorizontally,
                  verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                  RealAppIconBadge(item = candidate, iconSize = 46.dp, elevated = false)
                  Text(
                    text = candidate.label,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
              }
            }
          }

          HorizontalDivider()
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Button(
              onClick = {
                showSwitcherSheet = false
                onBackToApps()
              },
              modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("switcher_all_apps_btn"),
            ) {
              Icon(Icons.Outlined.Apps, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(6.dp))
              Text("All Apps")
            }
            if (onCloseToHub != null) {
              OutlinedButton(
                onClick = {
                  showSwitcherSheet = false
                  onCloseToHub()
                },
                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("switcher_hub_btn"),
              ) {
                Icon(Icons.Outlined.SpaceDashboard, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Server Hub")
              }
            }
          }
          Spacer(Modifier.height(8.dp))
        }
      }
    }

    if (showSnapshotsDialog) {
      AlertDialog(
        onDismissRequest = { showSnapshotsDialog = false },
        title = { Text(stringResource(R.string.webapp_snapshots_title), fontWeight = FontWeight.Bold) },
        text = {
          if (savedSnapshotsList.isEmpty()) {
            Text(
              text = stringResource(R.string.webapp_snapshots_empty),
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          } else {
            LazyColumn(
              modifier = Modifier.fillMaxWidth().heightIn(max = 280.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              items(savedSnapshotsList, key = { it.appId }) { snap ->
                Surface(
                  shape = RoundedCornerShape(12.dp),
                  color = MaterialTheme.colorScheme.surfaceContainerLow,
                  border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                  modifier = Modifier.fillMaxWidth(),
                ) {
                  Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                  ) {
                    Column(modifier = Modifier.weight(1f)) {
                      Text(
                        text = snap.title.ifBlank { snap.appId },
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                      )
                      Text(
                        text = "${WebAppOfflineArchiveStore.formatSavedTimestamp(snap.savedAtMs)} • ${WebAppOfflineArchiveStore.formatSize(snap.sizeBytes)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                      )
                    }
                    TextButton(
                      onClick = { openSnapshotOffline(snap) },
                      modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                      Text(stringResource(R.string.webapp_open_offline))
                    }
                    IconButton(
                      onClick = {
                        WebAppOfflineArchiveStore.deleteSnapshot(context, snap.appId)
                        savedSnapshotsList = WebAppOfflineArchiveStore.listSnapshots(context)
                      },
                    ) {
                      Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = "Delete snapshot for ${snap.title}",
                        tint = MaterialTheme.colorScheme.error,
                      )
                    }
                  }
                }
              }
            }
          }
        },
        confirmButton = {
          TextButton(
            onClick = { showSnapshotsDialog = false },
            modifier = Modifier.heightIn(min = 48.dp),
          ) {
            Text(stringResource(R.string.action_cancel))
          }
        },
        dismissButton = {
          if (savedSnapshotsList.isNotEmpty()) {
            TextButton(
              onClick = {
                WebAppOfflineArchiveStore.clearAllSnapshots(context)
                savedSnapshotsList = emptyList()
              },
              modifier = Modifier.heightIn(min = 48.dp).testTag("snapshots_clear_all_btn"),
            ) {
              Text(
                stringResource(R.string.webapp_snapshots_clear_all),
                color = MaterialTheme.colorScheme.error,
              )
            }
          }
        },
      )
    }
  }
}
