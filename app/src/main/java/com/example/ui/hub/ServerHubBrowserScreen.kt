package com.example.ui.hub

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.net.http.SslError
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.PlayCircleOutline
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import com.example.lanfilebox.hub.BrowserUrlHelper

private data class BrowserShortcut(
  val id: String,
  val title: String,
  val domainLabel: String,
  val url: String,
  val icon: ImageVector,
)

/**
 * Embedded hardened web browser screen opened from the Server Hub.
 *
 * Security invariants:
 * - No JavaScript bridge (`addJavascriptInterface`) is registered.
 * - File, content, universal file, and mixed-content access are disabled.
 * - Only http/https schemes load inside the WebView; mailto/tel hand off to Android intents;
 *   all other schemes (javascript:, file:, content:, data:, intent:, etc.) are blocked.
 * - SSL errors are strictly canceled (never bypassed).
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

  var urlInput by remember { mutableStateOf("") }
  var isUrlFieldFocused by remember { mutableStateOf(false) }
  var activeUrl by remember { mutableStateOf<String?>(null) }
  var pageTitle by remember { mutableStateOf("") }
  var loadProgress by remember { mutableIntStateOf(0) }
  var isLoading by remember { mutableStateOf(false) }
  var canGoBack by remember { mutableStateOf(false) }
  var canGoForward by remember { mutableStateOf(false) }
  var errorMessage by remember { mutableStateOf<String?>(null) }
  var lastFailedUrl by remember { mutableStateOf<String?>(null) }
  var webViewRef by remember { mutableStateOf<WebView?>(null) }
  var pendingUrlToLoad by remember { mutableStateOf<String?>(null) }
  var pendingLoadNonce by remember { mutableIntStateOf(0) }
  var customFullscreenView by remember { mutableStateOf<View?>(null) }
  var customFullscreenCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }

  fun closeCustomFullscreenView() {
    runCatching { customFullscreenCallback?.onCustomViewHidden() }
    customFullscreenCallback = null
    customFullscreenView = null
  }

  fun goHome() {
    closeCustomFullscreenView()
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

  fun openInExternalBrowser() {
    val target = activeUrl ?: return
    val uri = runCatching { Uri.parse(target) }.getOrNull() ?: return
    if (!BrowserUrlHelper.isAllowedNavigationScheme(uri.scheme)) return
    runCatching {
      context.startActivity(Intent(Intent.ACTION_VIEW, uri))
    }.onFailure {
      errorMessage = "No browser app found to open this link."
    }
  }

  BackHandler {
    when {
      customFullscreenView != null -> closeCustomFullscreenView()
      activeUrl != null && webViewRef?.canGoBack() == true -> webViewRef?.goBack()
      activeUrl != null -> goHome()
      else -> onBackToHub()
    }
  }

  DisposableEffect(Unit) {
    onDispose {
      closeCustomFullscreenView()
      webViewRef?.apply {
        stopLoading()
        destroy()
      }
      webViewRef = null
    }
  }

  val localServerLabel = stringResource(R.string.browser_shortcut_local_server)
  val shortcuts =
    remember(isServerRunning, localServerUrl, localServerLabel) {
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
            id = "wikipedia",
            title = "Wikipedia",
            domainLabel = "wikipedia.org",
            url = "https://www.wikipedia.org/",
            icon = Icons.AutoMirrored.Outlined.MenuBook,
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
            id = "youtube",
            title = "YouTube",
            domainLabel = "youtube.com",
            url = "https://m.youtube.com/",
            icon = Icons.Outlined.PlayCircleOutline,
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
      }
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
        // Top address bar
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
                      if (isUrlFieldFocused) MaterialTheme.colorScheme.primary
                      else MaterialTheme.colorScheme.outlineVariant,
                  ),
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  val leadingIcon =
                    when {
                      isUrlFieldFocused || activeUrl == null -> Icons.Outlined.Search
                      isCurrentHttps -> Icons.Outlined.Lock
                      isCurrentHttp -> Icons.Outlined.LockOpen
                      else -> Icons.Outlined.Public
                    }
                  val leadingTint =
                    when {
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
            var lastAppliedNonce by remember { mutableIntStateOf(0) }
            AndroidView(
              modifier = Modifier.fillMaxSize().testTag("hub_browser_webview"),
              factory = { ctx ->
                WebView(ctx).apply {
                  CookieManager.getInstance().setAcceptCookie(true)
                  CookieManager.getInstance().setAcceptThirdPartyCookies(this, false)
                  settings.javaScriptEnabled = true
                  settings.domStorageEnabled = true
                  settings.allowFileAccess = false
                  settings.allowContentAccess = false
                  @Suppress("DEPRECATION")
                  settings.allowFileAccessFromFileURLs = false
                  @Suppress("DEPRECATION")
                  settings.allowUniversalAccessFromFileURLs = false
                  settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                  settings.javaScriptCanOpenWindowsAutomatically = false
                  settings.setSupportMultipleWindows(false)
                  @Suppress("DEPRECATION")
                  settings.setGeolocationEnabled(false)
                  settings.useWideViewPort = true
                  settings.loadWithOverviewMode = true
                  settings.builtInZoomControls = true
                  settings.displayZoomControls = false
                  settings.mediaPlaybackRequiresUserGesture = true
                  settings.cacheMode = WebSettings.LOAD_DEFAULT

                  webChromeClient =
                    object : WebChromeClient() {
                      override fun onProgressChanged(view: WebView?, newProgress: Int) {
                        loadProgress = newProgress
                        isLoading = newProgress in 1..99
                      }

                      override fun onReceivedTitle(view: WebView?, title: String?) {
                        pageTitle = title.orEmpty()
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
                        if (BrowserUrlHelper.isAllowedNavigationScheme(scheme)) {
                          return false
                        }
                        if (BrowserUrlHelper.isExternalLaunchScheme(scheme)) {
                          runCatching {
                            view?.context?.startActivity(Intent(Intent.ACTION_VIEW, uri))
                          }
                          return true
                        }
                        errorMessage = "Blocked unsupported link type (${scheme.orEmpty()}:)"
                        lastFailedUrl = null
                        return true
                      }

                      override fun onPageStarted(
                        view: WebView?,
                        url: String?,
                        favicon: android.graphics.Bitmap?,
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
                        pageTitle = view?.title.orEmpty()
                        canGoBack = view?.canGoBack() == true
                        canGoForward = view?.canGoForward() == true
                      }

                      override fun onReceivedError(
                        view: WebView?,
                        request: WebResourceRequest?,
                        error: WebResourceError?,
                      ) {
                        if (request?.isForMainFrame == true) {
                          isLoading = false
                          val desc = error?.description?.toString().orEmpty()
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
                    }

                  lastAppliedNonce = pendingLoadNonce
                  loadUrl(pendingUrlToLoad ?: urlToRender)
                  webViewRef = this
                }
              },
              update = { wv ->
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

        // Bottom navigation bar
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
        }
      }
    }
  }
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
