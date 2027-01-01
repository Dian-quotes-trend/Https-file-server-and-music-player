package com.example.ui.hub

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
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
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.lanfilebox.hub.AppIntentRouter
import com.example.ui.attachWebViewMouseNavigation

/**
 * Full-screen standalone Web App host rendered inside FSI with zero browser chrome
 * (no address bar, tabs, bookmarks, or browser toolbar). Feels like a native app.
 *
 * Back button navigates cleanly through the web app's internal history until reaching
 * the entry page, then returns straight to the Apps launcher home screen.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun ServerHubWebAppScreen(
  appTitle: String,
  initialUrl: String,
  accentColor: Color,
  onBackToApps: () -> Unit,
) {
  val context = LocalContext.current
  val safeInitialUrl = remember(initialUrl) {
    AppIntentRouter.sanitizeWebUrl(initialUrl) ?: "https://www.google.com"
  }

  var webViewRef by remember { mutableStateOf<WebView?>(null) }
  var progress by remember { mutableIntStateOf(0) }
  var isLoading by remember { mutableStateOf(true) }
  var loadError by remember { mutableStateOf<String?>(null) }
  var customView by remember { mutableStateOf<View?>(null) }
  var customViewCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }

  fun exitFullscreenVideo() {
    val cb = customViewCallback
    customView = null
    customViewCallback = null
    runCatching { cb?.onCustomViewHidden() }
  }

  fun handleBack() {
    val wv = webViewRef
    when {
      customView != null -> exitFullscreenVideo()
      wv != null && wv.canGoBack() -> wv.goBack()
      else -> onBackToApps()
    }
  }

  BackHandler { handleBack() }

  DisposableEffect(Unit) {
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
            userAgentString = settings.userAgentString
              ?.replace("; wv", "")
              ?.replace("Version/4.0 ", "")
          }
          runCatching {
            val cm = CookieManager.getInstance()
            cm.setAcceptCookie(true)
            cm.setAcceptThirdPartyCookies(this, true)
          }

          webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(
              view: WebView?,
              request: WebResourceRequest?,
            ): Boolean {
              val uri = request?.url ?: return false
              val scheme = uri.scheme?.lowercase().orEmpty()
              return when (scheme) {
                "http", "https" -> false
                "tel", "mailto", "sms" -> {
                  runCatching {
                    ctx.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                  }
                  true
                }
                else -> true // Block unsafe schemes (file://, content://, javascript:, data:)
              }
            }

            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
              isLoading = true
              loadError = null
            }

            override fun onPageFinished(view: WebView?, url: String?) {
              isLoading = false
              progress = 100
              runCatching { CookieManager.getInstance().flush() }
            }

            override fun onReceivedError(
              view: WebView?,
              request: WebResourceRequest?,
              error: WebResourceError?,
            ) {
              if (request?.isForMainFrame == true) {
                isLoading = false
                loadError = error?.description?.toString()?.takeIf { it.isNotBlank() }
                  ?: "Unable to load $appTitle. Check your internet connection."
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
          loadUrl(safeInitialUrl)
        }
      },
    )

    // Ultra-slim top loading bar (disappears automatically once loaded)
    AnimatedVisibility(
      visible = isLoading && progress < 100 && loadError == null,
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

    // Clean full-screen offline / load error overlay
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
              loadError = null
              isLoading = true
              val wv = webViewRef
              if (wv != null) {
                if (wv.url.isNullOrBlank()) wv.loadUrl(safeInitialUrl) else wv.reload()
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
  }
}
