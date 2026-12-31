package com.example.ui.hub

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.net.Uri
import android.net.http.SslError
import android.os.Build
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.core.content.ContextCompat
import com.example.lanfilebox.hub.BrowserSiteCompatibilityPolicy
import com.example.lanfilebox.hub.BrowserWebViewBoundary
import com.example.lanfilebox.hub.BrowserWebViewConfig
import com.example.ui.attachWebViewMouseNavigation
import android.Manifest
import android.content.pm.PackageManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.FullscreenExit
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.R
import com.example.lanfilebox.hub.BrowserAdBlocker
import com.example.lanfilebox.hub.BrowserBookmark
import com.example.lanfilebox.hub.BrowserDownloadManager
import com.example.lanfilebox.hub.BrowserHistoryEntry
import com.example.lanfilebox.hub.BrowserUrlHelper
import com.example.lanfilebox.hub.FaviconCache
import com.example.ServerPreferences
import java.util.UUID

data class BrowserTabState(
  val id: String = UUID.randomUUID().toString(),
  val url: String? = null,
  val title: String = "New Tab",
  val isIncognito: Boolean = false,
  val isDesktopMode: Boolean = false,
)

data class BrowserSuggestion(
  val key: String,
  val title: String,
  val subtitle: String,
  val url: String,
  val kind: Kind,
) {
  enum class Kind {
    SEARCH,
    DIRECT_URL,
    BOOKMARK,
    HISTORY,
  }
}

@Composable
fun SiteFaviconAvatar(
  url: String?,
  modifier: Modifier = Modifier,
  size: Dp = 24.dp,
) {
  var bitmap by remember(url) { mutableStateOf(FaviconCache.getCached(url)) }

  LaunchedEffect(url) {
    if (bitmap == null && !url.isNullOrBlank()) {
      bitmap = FaviconCache.loadFavicon(url)
    }
  }

  val bmp = bitmap
  Box(
    modifier =
      modifier
        .size(size)
        .clip(CircleShape)
        .background(if (bmp != null) Color.White else FaviconCache.colorForUrl(url)),
    contentAlignment = Alignment.Center,
  ) {
    if (bmp != null) {
      Image(
        bitmap = bmp.asImageBitmap(),
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxSize().padding(2.dp),
      )
    } else {
      Text(
        text = FaviconCache.monogramForUrl(url),
        color = Color.White,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Bold,
      )
    }
  }
}

fun buildBrowserSuggestions(
  query: String,
  bookmarks: List<BrowserBookmark>,
  history: List<BrowserHistoryEntry>,
  maxItems: Int = 8,
): List<BrowserSuggestion> {
  val trimmed = query.trim()
  val qLower = trimmed.lowercase()
  val out = ArrayList<BrowserSuggestion>(maxItems)
  val seenUrls = HashSet<String>()

  if (trimmed.isNotEmpty()) {
    val resolved = BrowserUrlHelper.resolveInput(trimmed)
    if (resolved is BrowserUrlHelper.UrlResolution.Valid) {
      val looksLikeSearch = resolved.url.startsWith("https://duckduckgo.com/?q=")
      if (looksLikeSearch) {
        out.add(
          BrowserSuggestion(
            key = "search_$trimmed",
            title = trimmed,
            subtitle = "Search with DuckDuckGo",
            url = resolved.url,
            kind = BrowserSuggestion.Kind.SEARCH,
          )
        )
      } else {
        seenUrls.add(resolved.url.lowercase())
        out.add(
          BrowserSuggestion(
            key = "direct_${resolved.url}",
            title = trimmed,
            subtitle = resolved.url,
            url = resolved.url,
            kind = BrowserSuggestion.Kind.DIRECT_URL,
          )
        )
      }
    }
  }

  val bookmarkMatches =
    bookmarks.filter {
      qLower.isEmpty() ||
        it.title.lowercase().contains(qLower) ||
        it.url.lowercase().contains(qLower)
    }
  for (bm in bookmarkMatches) {
    if (out.size >= maxItems) break
    val norm = bm.url.lowercase()
    if (seenUrls.add(norm)) {
      out.add(
        BrowserSuggestion(
          key = "bm_${bm.id}",
          title = bm.title,
          subtitle = bm.url,
          url = bm.url,
          kind = BrowserSuggestion.Kind.BOOKMARK,
        )
      )
    }
  }

  val historyMatches =
    history.filter {
      qLower.isEmpty() ||
        it.title.lowercase().contains(qLower) ||
        it.url.lowercase().contains(qLower)
    }
  for (h in historyMatches) {
    if (out.size >= maxItems) break
    val norm = h.url.lowercase()
    if (seenUrls.add(norm)) {
      out.add(
        BrowserSuggestion(
          key = "hist_${h.id}",
          title = h.title,
          subtitle = h.url,
          url = h.url,
          kind = BrowserSuggestion.Kind.HISTORY,
        )
      )
    }
  }

  return out
}

@Composable
fun BrowserSuggestionsPanel(
  suggestions: List<BrowserSuggestion>,
  onSelect: (BrowserSuggestion) -> Unit,
  modifier: Modifier = Modifier,
) {
  if (suggestions.isEmpty()) return
  Surface(
    modifier = modifier.fillMaxWidth().testTag("hub_browser_suggestions_panel"),
    color = MaterialTheme.colorScheme.surfaceContainerHigh,
    shape = RoundedCornerShape(bottomStart = 18.dp, bottomEnd = 18.dp),
    shadowElevation = 6.dp,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
  ) {
    LazyColumn(
      modifier = Modifier.fillMaxWidth().heightIn(max = 280.dp),
    ) {
      items(suggestions, key = { it.key }) { item ->
        Row(
          modifier =
            Modifier.fillMaxWidth()
              .heightIn(min = 52.dp)
              .clickable { onSelect(item) }
              .padding(horizontal = 14.dp, vertical = 8.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          when (item.kind) {
            BrowserSuggestion.Kind.SEARCH ->
              Icon(
                imageVector = Icons.Outlined.Search,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp),
              )
            BrowserSuggestion.Kind.DIRECT_URL ->
              SiteFaviconAvatar(url = item.url, size = 24.dp)
            BrowserSuggestion.Kind.BOOKMARK ->
              SiteFaviconAvatar(url = item.url, size = 24.dp)
            BrowserSuggestion.Kind.HISTORY ->
              SiteFaviconAvatar(url = item.url, size = 24.dp)
          }
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = item.title,
              style = MaterialTheme.typography.bodyMedium,
              fontWeight = FontWeight.Medium,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text = item.subtitle,
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
          when (item.kind) {
            BrowserSuggestion.Kind.BOOKMARK ->
              Icon(
                imageVector = Icons.Outlined.Star,
                contentDescription = "Bookmark",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(16.dp),
              )
            BrowserSuggestion.Kind.HISTORY ->
              Icon(
                imageVector = Icons.Outlined.History,
                contentDescription = "Recent visit",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp),
              )
            else -> Unit
          }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f))
      }
    }
  }
}

@Composable
fun BrowserTabsDialog(
  tabs: List<BrowserTabState>,
  activeTabId: String,
  onSelectTab: (String) -> Unit,
  onCloseTab: (String) -> Unit,
  onNewTab: (incognito: Boolean) -> Unit,
  onDismiss: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    modifier = Modifier.testTag("hub_browser_tabs_dialog"),
    title = {
      Text(
        text = "${stringResource(R.string.browser_tabs_title)} (${tabs.size})",
        style = MaterialTheme.typography.titleLarge,
      )
    },
    text = {
      Column(
        modifier = Modifier.fillMaxWidth().heightIn(max = 400.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Button(
            onClick = { onNewTab(false) },
            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("hub_browser_new_tab_btn"),
          ) {
            Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Text(" Tab")
          }
          OutlinedButton(
            onClick = { onNewTab(true) },
            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("hub_browser_new_private_tab_btn"),
          ) {
            Icon(Icons.Outlined.VisibilityOff, contentDescription = null, modifier = Modifier.size(18.dp))
            Text(" Private")
          }
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          items(tabs, key = { it.id }) { tab ->
            val isActive = tab.id == activeTabId
            Surface(
              shape = RoundedCornerShape(14.dp),
              color =
                if (isActive) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.surfaceContainer,
              border =
                if (isActive) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                else null,
              modifier =
                Modifier.fillMaxWidth()
                  .clip(RoundedCornerShape(14.dp))
                  .clickable { onSelectTab(tab.id) },
            ) {
              Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                if (tab.isIncognito) {
                  Icon(
                    imageVector = Icons.Outlined.VisibilityOff,
                    contentDescription = "Private tab",
                    tint = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.size(22.dp),
                  )
                } else {
                  SiteFaviconAvatar(url = tab.url, size = 24.dp)
                }
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = tab.title.ifBlank { "New Tab" },
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                  Text(
                    text = tab.url ?: "Start page",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
                IconButton(
                  onClick = { onCloseTab(tab.id) },
                ) {
                  Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = "Close tab",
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
        onClick = onDismiss,
        modifier = Modifier.heightIn(min = 48.dp),
      ) {
        Text(stringResource(R.string.action_close))
      }
    },
  )
}

/**
 * Installs a lightweight, idempotent in-page shim that keeps recently created `Blob` object URLs
 * readable even when websites immediately call `URL.revokeObjectURL(...)` after `a.click()`,
 * and remembers the `download` filename attribute that Android WebView otherwise drops.
 */
fun installBlobCaptureShim(webView: WebView?) {
  val wv = webView ?: return
  val shimJs =
    """
    (function(){
      if (window.__lfbBlobShimInstalled) return;
      window.__lfbBlobShimInstalled = true;
      var MAX_ENTRIES = 16;
      var REVOKE_DELAY_MS = 15000;
      var store = window.__lfbBlobStore = window.__lfbBlobStore || {};
      var order = window.__lfbBlobOrder = window.__lfbBlobOrder || [];
      var names = window.__lfbBlobNames = window.__lfbBlobNames || {};
      var origCreate = (typeof URL !== 'undefined' && typeof URL.createObjectURL === 'function')
        ? URL.createObjectURL.bind(URL) : null;
      var origRevoke = (typeof URL !== 'undefined' && typeof URL.revokeObjectURL === 'function')
        ? URL.revokeObjectURL.bind(URL) : null;

      function rememberName(url, rawName) {
        if (!url || typeof url !== 'string' || url.indexOf('blob:') !== 0) return;
        var clean = String(rawName || '').trim();
        if (!clean) return;
        names[url] = clean;
        if (store[url]) store[url].name = clean;
      }

      function evictIfNeeded() {
        while (order.length > MAX_ENTRIES) {
          var oldest = order.shift();
          var rec = store[oldest];
          if (rec) {
            if (rec.revokeTimer) clearTimeout(rec.revokeTimer);
            delete store[oldest];
            if (origRevoke && rec.revokedByPage) {
              try { origRevoke(oldest); } catch(e) {}
            }
          }
          delete names[oldest];
        }
      }

      if (origCreate) {
        URL.createObjectURL = function(obj) {
          var out = origCreate(obj);
          try {
            if (out && typeof out === 'string' && out.indexOf('blob:') === 0 &&
                typeof Blob !== 'undefined' && obj instanceof Blob) {
              store[out] = {
                blob: obj,
                type: obj.type || '',
                name: names[out] || '',
                revokedByPage: false,
                revokeTimer: null
              };
              order.push(out);
              evictIfNeeded();
            }
          } catch(e) {}
          return out;
        };
      }

      if (origRevoke) {
        URL.revokeObjectURL = function(u) {
          try {
            var rec = (u && store[u]) ? store[u] : null;
            if (rec) {
              rec.revokedByPage = true;
              if (!rec.revokeTimer) {
                rec.revokeTimer = setTimeout(function() {
                  var r = store[u];
                  delete store[u];
                  delete names[u];
                  if (r && origRevoke) {
                    try { origRevoke(u); } catch(e) {}
                  }
                }, REVOKE_DELAY_MS);
              }
              return;
            }
          } catch(e) {}
          return origRevoke(u);
        };
      }

      if (typeof HTMLAnchorElement !== 'undefined' && HTMLAnchorElement.prototype &&
          typeof HTMLAnchorElement.prototype.click === 'function') {
        var origAnchorClick = HTMLAnchorElement.prototype.click;
        HTMLAnchorElement.prototype.click = function() {
          try {
            var href = this.getAttribute('href') || this.href || '';
            var dl = this.getAttribute('download') || this.download || '';
            if (href && dl) rememberName(href, dl);
          } catch(e) {}
          return origAnchorClick.apply(this, arguments);
        };
      }

      document.addEventListener('click', function(ev) {
        try {
          var node = ev.target;
          while (node && node !== document) {
            if (node.tagName && node.tagName.toLowerCase() === 'a') {
              var href = node.getAttribute('href') || node.href || '';
              var dl = node.getAttribute('download') || node.download || '';
              if (href && dl) rememberName(href, dl);
              break;
            }
            node = node.parentNode;
          }
        } catch(e) {}
      }, true);
    })();
    """.trimIndent()
  runCatching { wv.evaluateJavascript(shimJs, null) }
}

/**
 * Streams a WebView `blob:` URL into `<SharedRoot>/Downloads` using bounded fixed-size slices
 * (`Blob.slice` + `FileReader.readAsDataURL` per 512 KB chunk), avoiding full-file base64
 * memory copies and never exposing an unrestricted `addJavascriptInterface`.
 */
fun extractAndEnqueueBlobDownload(
  webView: WebView,
  blobUrl: String,
  rootDir: java.io.File,
  mimeType: String?,
  contentDisposition: String?,
  suggestedFileName: String? = null,
  onMessage: (String) -> Unit,
) {
  if (!blobUrl.trim().startsWith("blob:", ignoreCase = true)) {
    onMessage("Reload the page to download this temporary file link.")
    return
  }
  val safeJsUrl = org.json.JSONObject.quote(blobUrl)
  val token = UUID.randomUUID().toString().replace("-", "")
  val chunkSize = BrowserDownloadManager.BLOB_CHUNK_BYTES
  val maxBytes = BrowserDownloadManager.MAX_BLOB_DOWNLOAD_BYTES

  val initJs =
    """
    (function(){
      window.__lfbBlob = window.__lfbBlob || {};
      var store = window.__lfbBlobStore || {};
      var names = window.__lfbBlobNames || {};
      var captured = store[$safeJsUrl];
      var capturedName = (captured && captured.name) ? captured.name : (names[$safeJsUrl] || '');
      var slot = { state: 'loading', size: 0, type: '', name: capturedName, chunk: '', error: '', _blob: null };
      window.__lfbBlob['$token'] = slot;

      function isMediaElementBlob(u) {
        try {
          var media = document.querySelectorAll('video,audio');
          for (var i = 0; i < media.length; i++) {
            if (media[i].currentSrc === u || media[i].getAttribute('src') === u) return true;
          }
        } catch(e) {}
        return false;
      }

      function failWithReadError(detail) {
        slot.state = 'error';
        if (isMediaElementBlob($safeJsUrl)) {
          slot.error = 'This media uses a live stream (MediaSource blob) and cannot be saved directly as a single file.';
        } else {
          slot.error = detail || 'Could not read blob resource. Reload the page and try again.';
        }
      }

      function acceptBlob(b) {
        if (!b || b.size <= 0) { slot.state = 'error'; slot.error = 'Empty blob download.'; return; }
        if (b.size > $maxBytes) { slot.state = 'error'; slot.error = 'Blob exceeds safety limit.'; return; }
        slot._blob = b;
        slot.size = b.size;
        slot.type = b.type || (captured && captured.type) || '';
        slot.name = slot.name || capturedName || '';
        slot.state = 'meta_ready';
      }

      if (captured && captured.blob) {
        acceptBlob(captured.blob);
        return;
      }

      function tryXhr() {
        try {
          var xhr = new XMLHttpRequest();
          xhr.open('GET', $safeJsUrl, true);
          xhr.responseType = 'blob';
          xhr.onload = function(){
            if (xhr.status === 0 || (xhr.status >= 200 && xhr.status < 300)) {
              acceptBlob(xhr.response);
            } else {
              failWithReadError('Could not read blob (HTTP ' + xhr.status + ').');
            }
          };
          xhr.onerror = function(){
            failWithReadError('Could not read blob resource.');
          };
          xhr.send();
        } catch(e) {
          failWithReadError('Could not read blob resource.');
        }
      }
      if (typeof fetch === 'function') {
        fetch($safeJsUrl).then(function(r){
          if (!r || !r.ok) { throw new Error('HTTP ' + (r ? r.status : 'error')); }
          return r.blob();
        }).then(acceptBlob).catch(tryXhr);
      } else {
        tryXhr();
      }
    })();
    """.trimIndent()

  onMessage("Preparing bounded blob download…")
  webView.evaluateJavascript(initJs, null)

  val handler = android.os.Handler(android.os.Looper.getMainLooper())
  var downloadId: String? = null
  var offset = 0L
  var totalSize = 0L
  var metaPolls = 0
  var chunkPolls = 0
  var aborted = false

  fun cleanupJsSlot() {
    runCatching {
      webView.evaluateJavascript("delete (window.__lfbBlob||{})['$token'];", null)
    }
  }

  fun abortTransfer(reason: String) {
    if (aborted) return
    aborted = true
    cleanupJsSlot()
    val id = downloadId
    if (id != null) {
      BrowserDownloadManager.failChunkedBlobDownload(id, reason)
    }
    onMessage(reason)
  }

  fun requestNextChunk() {
    if (aborted) return
    val id = downloadId ?: return
    if (BrowserDownloadManager.isDownloadCanceled(id)) {
      aborted = true
      cleanupJsSlot()
      return
    }
    if (offset >= totalSize) {
      cleanupJsSlot()
      val res = BrowserDownloadManager.finishChunkedBlobDownload(id)
      onMessage(res.message.ifBlank { "Saved blob download." })
      return
    }
    val end = minOf(offset + chunkSize.toLong(), totalSize)
    chunkPolls = 0
    val sliceJs =
      """
      (function(){
        var slot = (window.__lfbBlob||{})['$token'];
        if (!slot || !slot._blob) return;
        slot.state = 'chunk_pending';
        slot.chunk = '';
        var slice = slot._blob.slice($offset, $end);
        var fr = new FileReader();
        fr.onloadend = function(){
          var res = fr.result || '';
          var comma = res.indexOf(',');
          slot.chunk = comma >= 0 ? res.substring(comma + 1) : '';
          slot.state = 'chunk_ready';
        };
        fr.onerror = function(){ slot.state = 'error'; slot.error = 'Chunk read failed.'; };
        fr.readAsDataURL(slice);
      })();
      """.trimIndent()
    webView.evaluateJavascript(sliceJs, null)

    fun pollChunk() {
      if (aborted) return
      if (BrowserDownloadManager.isDownloadCanceled(id)) {
        aborted = true
        cleanupJsSlot()
        return
      }
      chunkPolls++
      if (chunkPolls > 60) {
        abortTransfer("Blob chunk transfer timed out.")
        return
      }
      webView.evaluateJavascript(
        "(function(){var o=(window.__lfbBlob||{})['$token'];if(!o)return '';if(o.state==='chunk_pending')return 'PENDING';var c=o.chunk||'';o.chunk='';return JSON.stringify({state:o.state,chunk:c,error:o.error||''});})();",
      ) { raw ->
        if (aborted) return@evaluateJavascript
        val decoded =
          runCatching {
            org.json.JSONTokener(raw ?: "\"\"").nextValue()?.toString().orEmpty()
          }.getOrDefault("")
        when {
          decoded == "PENDING" -> handler.postDelayed(::pollChunk, 120L)
          decoded.startsWith("{") -> {
            val obj = runCatching { org.json.JSONObject(decoded) }.getOrNull()
            val state = obj?.optString("state").orEmpty()
            if (state == "chunk_ready") {
              val b64 = obj?.optString("chunk").orEmpty()
              val appendRes = BrowserDownloadManager.appendBlobChunkBase64(id, b64)
              if (appendRes.isSuccess) {
                offset = end
                requestNextChunk()
              } else {
                abortTransfer(appendRes.exceptionOrNull()?.message ?: "Could not save blob chunk.")
              }
            } else {
              abortTransfer(obj?.optString("error").orEmpty().ifBlank { "Blob download failed." })
            }
          }
          else -> abortTransfer("Blob download interrupted.")
        }
      }
    }
    handler.postDelayed(::pollChunk, 60L)
  }

  fun pollMeta() {
    if (aborted) return
    metaPolls++
    if (metaPolls > 60) {
      abortTransfer("Blob preparation timed out.")
      return
    }
    webView.evaluateJavascript(
      "(function(){var o=(window.__lfbBlob||{})['$token'];if(!o)return '';if(o.state==='loading')return 'LOADING';return JSON.stringify({state:o.state,size:o.size||0,type:o.type||'',name:o.name||'',error:o.error||''});})();",
    ) { raw ->
      if (aborted) return@evaluateJavascript
      val decoded =
        runCatching {
          org.json.JSONTokener(raw ?: "\"\"").nextValue()?.toString().orEmpty()
        }.getOrDefault("")
      when {
        decoded == "LOADING" -> handler.postDelayed(::pollMeta, 150L)
        decoded.startsWith("{") -> {
          val obj = runCatching { org.json.JSONObject(decoded) }.getOrNull()
          val state = obj?.optString("state").orEmpty()
          if (state == "meta_ready") {
            totalSize = obj?.optLong("size") ?: 0L
            val resolvedType = obj?.optString("type").orEmpty().ifBlank { mimeType.orEmpty() }
            val resolvedName =
              suggestedFileName?.takeIf { it.isNotBlank() }
                ?: obj?.optString("name")?.takeIf { it.isNotBlank() }
            val (createdId, msg) =
              BrowserDownloadManager.beginChunkedBlobDownload(
                rootDir = rootDir,
                mimeTypeHint = resolvedType,
                contentDisposition = contentDisposition,
                totalBytes = totalSize,
                suggestedFileName = resolvedName,
              )
            if (createdId == null) {
              abortTransfer(msg)
            } else {
              downloadId = createdId
              onMessage(msg)
              requestNextChunk()
            }
          } else {
            abortTransfer(obj?.optString("error").orEmpty().ifBlank { "Could not read blob download." })
          }
        }
        else -> abortTransfer("Could not read blob download.")
      }
    }
  }
  handler.postDelayed(::pollMeta, 60L)
}

data class DetectedPageMediaItem(
  val url: String,
  val label: String,
  val kind: String, // "video", "audio", "subtitle", "file"
  val mimeType: String? = null,
  val suggestedName: String? = null,
)

/**
 * Inspects the active WebView DOM (and TikTok hydration JSON if present) for downloadable
 * videos, audio tracks, subtitle files (.srt/.vtt/.ass/.ssa/.sub/.ttml), and direct download links.
 */
fun scanWebViewForDownloadableMedia(
  webView: WebView,
  onResult: (List<DetectedPageMediaItem>) -> Unit,
) {
  val js =
    """
    (function(){
      var found = [];
      var seen = {};
      function add(url, label, kind, mime, name) {
        if (!url || typeof url !== 'string') return;
        var u = url.trim();
        if (!u) return;
        if (u.indexOf('javascript:') === 0 || u.indexOf('about:') === 0) return;
        if (seen[u]) return;
        seen[u] = true;
        found.push({ url: u, label: label || '', kind: kind || 'file', mime: mime || '', name: name || '' });
      }
      var title = (document.title || 'media').replace(/[^A-Za-z0-9._ -]/g, '_').slice(0, 60).trim() || 'media';
      var vids = document.querySelectorAll('video');
      for (var i = 0; i < vids.length; i++) {
        var v = vids[i];
        var vSrc = v.currentSrc || v.getAttribute('src') || '';
        if (vSrc) add(vSrc, 'Video #' + (i + 1) + (vSrc.indexOf('blob:') === 0 ? ' (blob)' : ''), 'video', 'video/mp4', title + '_' + (i + 1) + '.mp4');
        var vSources = v.querySelectorAll('source');
        for (var j = 0; j < vSources.length; j++) {
          var s = vSources[j].src || vSources[j].getAttribute('src') || '';
          var st = vSources[j].type || 'video/mp4';
          if (s) add(s, 'Video source ' + (j + 1), 'video', st, title + '_' + (i + 1) + '.mp4');
        }
        var tracks = v.querySelectorAll('track');
        for (var k = 0; k < tracks.length; k++) {
          var tr = tracks[k];
          var ts = tr.src || tr.getAttribute('src') || '';
          var tl = tr.label || tr.srclang || ('Subtitle ' + (k + 1));
          if (ts) add(ts, 'Subtitle: ' + tl, 'subtitle', 'text/vtt', title + '_' + (tr.srclang || 'sub') + '.vtt');
        }
      }
      var auds = document.querySelectorAll('audio');
      for (var a = 0; a < auds.length; a++) {
        var au = auds[a];
        var aSrc = au.currentSrc || au.getAttribute('src') || '';
        if (aSrc) add(aSrc, 'Audio #' + (a + 1), 'audio', 'audio/mpeg', title + '_' + (a + 1) + '.mp3');
      }
      var anchors = document.querySelectorAll('a[href]');
      var subRe = /\.(srt|vtt|ass|ssa|sub|sbv|ttml|lrc)(\?|$|#)/i;
      var mediaRe = /\.(mp4|m4v|mov|mkv|webm|mp3|m4a|flac|wav|ogg|opus|zip|rar|7z)(\?|$|#)/i;
      for (var l = 0; l < anchors.length; l++) {
        var el = anchors[l];
        var href = el.href || '';
        var dlAttr = el.getAttribute('download');
        var txt = (el.textContent || '').trim().slice(0, 50);
        if (dlAttr !== null) {
          add(href, txt || dlAttr || 'Download link', 'file', '', dlAttr || '');
        } else if (subRe.test(href)) {
          add(href, 'Subtitle: ' + (txt || href.split('/').pop().split('?')[0]), 'subtitle', '', '');
        } else if (mediaRe.test(href)) {
          var k = /\.(mp3|m4a|flac|wav|ogg|opus)(\?|$|#)/i.test(href) ? 'audio' : (/\.(zip|rar|7z)(\?|$|#)/i.test(href) ? 'file' : 'video');
          add(href, txt || href.split('/').pop().split('?')[0], k, '', '');
        }
      }
      // TikTok hydration JSON extraction (best-effort for public video streams in page)
      var scriptIds = ['__UNIVERSAL_DATA_FOR_REHYDRATION__', 'SIGI_STATE'];
      for (var si = 0; si < scriptIds.length; si++) {
        try {
          var sc = document.getElementById(scriptIds[si]);
          if (!sc || !sc.textContent) continue;
          var raw = sc.textContent;
          var re = /"(downloadAddr|playAddr)"\s*:\s*"(https?:[^"]+)"/g;
          var m;
          var tIdx = 0;
          while ((m = re.exec(raw)) !== null && tIdx < 6) {
            var decoded = m[2].replace(/\\u002F/g, '/').replace(/\\u0026/g, '&').replace(/\\\//g, '/');
            add(decoded, 'TikTok ' + (m[1] === 'downloadAddr' ? 'Download' : 'Video') + ' #' + (tIdx + 1), 'video', 'video/mp4', title + '_tiktok_' + (tIdx + 1) + '.mp4');
            tIdx++;
          }
        } catch(e) {}
      }
      return JSON.stringify(found.slice(0, 30));
    })();
    """.trimIndent()
  webView.evaluateJavascript(js) { raw ->
    val decoded =
      runCatching { org.json.JSONTokener(raw ?: "\"[]\"").nextValue()?.toString().orEmpty() }
        .getOrDefault("[]")
    val list =
      runCatching {
        val arr = org.json.JSONArray(decoded)
        buildList {
          for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val u = o.optString("url").trim()
            if (u.isEmpty()) continue
            add(
              DetectedPageMediaItem(
                url = u,
                label = o.optString("label").ifBlank { u.substringAfterLast('/').substringBefore('?').ifBlank { "Media item" } },
                kind = o.optString("kind").ifBlank { "file" },
                mimeType = o.optString("mime").takeIf { it.isNotBlank() },
                suggestedName = o.optString("name").takeIf { it.isNotBlank() },
              ),
            )
          }
        }
      }.getOrDefault(emptyList())
    onResult(list)
  }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun SplitWebPane(
  paneLabel: String,
  url: String,
  desktopMode: Boolean,
  incognito: Boolean,
  adBlockEnabled: Boolean = true,
  isExpandedFullscreen: Boolean = false,
  onToggleExpandFullscreen: (() -> Unit)? = null,
  onUrlChanged: (String) -> Unit,
  onDownloadEnqueued: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  var input by remember(url) { mutableStateOf(url) }
  var progress by remember { mutableIntStateOf(0) }
  var isLoading by remember { mutableStateOf(false) }
  var crashedUrl by remember { mutableStateOf<String?>(null) }
  var generation by remember { mutableIntStateOf(0) }
  var webViewRef by remember { mutableStateOf<WebView?>(null) }
  var loadNonce by remember { mutableIntStateOf(0) }
  var targetUrl by remember(url) { mutableStateOf(url) }

  fun submit(raw: String) {
    val resolved = BrowserUrlHelper.resolveInput(raw)
    if (resolved is BrowserUrlHelper.UrlResolution.Valid) {
      crashedUrl = null
      targetUrl = resolved.url
      input = resolved.url
      loadNonce += 1
      onUrlChanged(resolved.url)
    }
  }

  Column(modifier = modifier.fillMaxWidth()) {
    Surface(
      modifier = Modifier.fillMaxWidth(),
      color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        IconButton(
          onClick = { webViewRef?.goBack() },
          modifier = Modifier.testTag("split_pane_${paneLabel}_back"),
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
            contentDescription = "Back in $paneLabel pane",
            modifier = Modifier.size(18.dp),
          )
        }
        SiteFaviconAvatar(url = targetUrl, size = 20.dp)
        Box(
          modifier = Modifier.weight(1f).padding(horizontal = 8.dp, vertical = 6.dp),
          contentAlignment = Alignment.CenterStart,
        ) {
          BasicTextField(
            value = input,
            onValueChange = { input = it },
            singleLine = true,
            textStyle = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurface),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
            keyboardActions = KeyboardActions(onGo = { submit(input) }),
            modifier = Modifier.fillMaxWidth().testTag("split_pane_${paneLabel}_url"),
          )
        }
        IconButton(
          onClick = {
            if (crashedUrl != null) {
              val retry = crashedUrl ?: targetUrl
              crashedUrl = null
              generation += 1
              targetUrl = retry
            } else {
              webViewRef?.reload()
            }
          },
          modifier = Modifier.testTag("split_pane_${paneLabel}_reload"),
        ) {
          Icon(
            imageVector = Icons.Outlined.Refresh,
            contentDescription = "Reload $paneLabel pane",
            modifier = Modifier.size(18.dp),
          )
        }
        if (onToggleExpandFullscreen != null) {
          IconButton(
            onClick = onToggleExpandFullscreen,
            modifier = Modifier.testTag("split_pane_${paneLabel}_fullscreen"),
          ) {
            Icon(
              imageVector = if (isExpandedFullscreen) Icons.Outlined.FullscreenExit else Icons.Outlined.Fullscreen,
              contentDescription = if (isExpandedFullscreen) "Restore split view" else "Expand $paneLabel pane fullscreen",
              modifier = Modifier.size(18.dp),
            )
          }
        }
      }
    }

    if (isLoading && progress in 1..99) {
      LinearProgressIndicator(
        progress = { progress / 100f },
        modifier = Modifier.fillMaxWidth().height(2.dp),
      )
    }

    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
      if (crashedUrl != null) {
        Column(
          modifier = Modifier.align(Alignment.Center).padding(16.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Icon(
            imageVector = Icons.Outlined.WarningAmber,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.error,
          )
          Text(
            text = "Pane closed to free memory.",
            style = MaterialTheme.typography.bodySmall,
          )
          Button(
            onClick = {
              crashedUrl = null
              generation += 1
            },
            modifier = Modifier.heightIn(min = 48.dp),
          ) {
            Text(stringResource(R.string.browser_action_retry))
          }
        }
      } else {
        key(generation) {
          var alreadyDestroyed by remember { mutableStateOf(false) }
          var lastNonce by remember { mutableIntStateOf(0) }
          var lastExternalUrl by remember { mutableStateOf(url) }
          AndroidView(
            modifier = Modifier.fillMaxSize().testTag("split_pane_${paneLabel}_webview"),
            factory = { ctx ->
              WebView(ctx).apply {
                BrowserWebViewConfig.configurePublicWebView(
                  webView = this,
                  context = ctx,
                  boundary = BrowserWebViewBoundary.PUBLIC_SPLIT_PANE,
                  desktopMode = desktopMode,
                  incognito = incognito,
                )
                attachWebViewMouseNavigation(this)
                setDownloadListener { dlUrl, ua, disp, mime, _ ->
                  val rootDir = ServerPreferences(ctx).getRootDirectory()
                  val scheme = runCatching { Uri.parse(dlUrl).scheme?.lowercase() }.getOrNull()
                  when (scheme) {
                    "data" -> {
                      val item = BrowserDownloadManager.enqueueDataUriDownload(dlUrl, rootDir, mime, disp)
                      onDownloadEnqueued("Saving ${item.fileName}…")
                    }
                    "blob" -> {
                      extractAndEnqueueBlobDownload(
                        webView = this,
                        blobUrl = dlUrl,
                        rootDir = rootDir,
                        mimeType = mime,
                        contentDisposition = disp,
                        onMessage = onDownloadEnqueued,
                      )
                    }
                    else -> {
                      val cookie = runCatching { CookieManager.getInstance().getCookie(dlUrl) }.getOrNull()
                      val item =
                        BrowserDownloadManager.enqueueHttpDownload(
                          url = dlUrl,
                          rootDir = rootDir,
                          userAgent = ua ?: settings.userAgentString,
                          contentDisposition = disp,
                          mimeType = mime,
                          cookieHeader = cookie,
                          referer = this.url,
                        )
                      onDownloadEnqueued("Downloading ${item.fileName}…")
                    }
                  }
                }
                webChromeClient =
                  object : WebChromeClient() {
                    override fun onProgressChanged(view: WebView?, newProgress: Int) {
                      progress = newProgress
                      isLoading = newProgress in 1..99
                    }

                    override fun onPermissionRequest(request: android.webkit.PermissionRequest?) {
                      if (request == null) return
                      val secure = request.origin?.scheme?.equals("https", ignoreCase = true) == true
                      if (!secure) {
                        runCatching { request.deny() }
                        return
                      }
                      // Only grant camera/audio in split pane when Android runtime permission is already held;
                      // never silently auto-grant MIDI or protected media.
                      val grantable =
                        request.resources.filter { res ->
                          when (res) {
                            android.webkit.PermissionRequest.RESOURCE_VIDEO_CAPTURE ->
                              ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA) ==
                                PackageManager.PERMISSION_GRANTED
                            android.webkit.PermissionRequest.RESOURCE_AUDIO_CAPTURE ->
                              ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) ==
                                PackageManager.PERMISSION_GRANTED
                            else -> false
                          }
                        }
                      if (grantable.isNotEmpty()) runCatching { request.grant(grantable.toTypedArray()) }
                      else runCatching { request.deny() }
                    }
                  }
                webViewClient =
                  object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(
                      view: WebView?,
                      request: WebResourceRequest?,
                    ): Boolean {
                      val reqUri = request?.url ?: return true
                      val scheme = reqUri.scheme?.lowercase()
                      if (request.isForMainFrame == false && BrowserUrlHelper.isSubframeAllowedScheme(scheme)) {
                        return false
                      }
                      if (scheme == "blob" && view != null) {
                        val rootDir = ServerPreferences(ctx).getRootDirectory()
                        extractAndEnqueueBlobDownload(
                          webView = view,
                          blobUrl = reqUri.toString(),
                          rootDir = rootDir,
                          mimeType = null,
                          contentDisposition = null,
                          onMessage = onDownloadEnqueued,
                        )
                        return true
                      }
                      if (scheme == "data") {
                        val rootDir = ServerPreferences(ctx).getRootDirectory()
                        val item = BrowserDownloadManager.enqueueDataUriDownload(reqUri.toString(), rootDir, null, null)
                        onDownloadEnqueued("Saving ${item.fileName}…")
                        return true
                      }
                      if (BrowserUrlHelper.isAllowedNavigationScheme(scheme)) return false
                      return true
                    }

                    override fun shouldInterceptRequest(
                      view: WebView?,
                      request: WebResourceRequest?,
                    ): WebResourceResponse? {
                      return BrowserAdBlocker.interceptIfBlocked(
                        enabled = adBlockEnabled,
                        url = request?.url?.toString(),
                        isMainFrame = request?.isForMainFrame == true,
                        pageOriginUrl = targetUrl,
                        context = ctx,
                        isIncognito = incognito,
                      )
                    }

                    override fun onPageStarted(
                      view: WebView?,
                      url: String?,
                      favicon: android.graphics.Bitmap?,
                    ) {
                      installBlobCaptureShim(view)
                    }

                    override fun onPageFinished(view: WebView?, loadedUrl: String?) {
                      isLoading = false
                      installBlobCaptureShim(view)
                      if (!loadedUrl.isNullOrBlank()) {
                        input = loadedUrl
                        targetUrl = loadedUrl
                        onUrlChanged(loadedUrl)
                      }
                    }

                    override fun onReceivedError(
                      view: WebView?,
                      request: WebResourceRequest?,
                      error: WebResourceError?,
                    ) {
                      if (request?.isForMainFrame == true) isLoading = false
                    }

                    override fun onReceivedSslError(
                      view: WebView?,
                      handler: SslErrorHandler?,
                      error: SslError?,
                    ) {
                      handler?.cancel()
                    }

                    override fun onRenderProcessGone(
                      view: WebView?,
                      detail: RenderProcessGoneDetail?,
                    ): Boolean {
                      isLoading = false
                      if (view === webViewRef) webViewRef = null
                      if (!alreadyDestroyed) {
                        alreadyDestroyed = true
                        runCatching { view?.stopLoading() }
                        runCatching { view?.webChromeClient = null }
                        runCatching { view?.webViewClient = WebViewClient() }
                        runCatching { (view?.parent as? ViewGroup)?.removeView(view) }
                        runCatching { view?.destroy() }
                      }
                      crashedUrl = targetUrl
                      return true
                    }
                  }
                lastNonce = loadNonce
                loadUrl(targetUrl)
                webViewRef = this
              }
            },
            update = { wv ->
              if (url != lastExternalUrl) {
                lastExternalUrl = url
                targetUrl = url
                input = url
                wv.loadUrl(url)
              } else if (lastNonce != loadNonce) {
                lastNonce = loadNonce
                wv.loadUrl(targetUrl)
              }
            },
            onRelease = { wv ->
              if (webViewRef === wv) webViewRef = null
              if (!alreadyDestroyed) {
                alreadyDestroyed = true
                runCatching { wv.stopLoading() }
                runCatching { wv.webChromeClient = null }
                runCatching { wv.webViewClient = WebViewClient() }
                runCatching { (wv.parent as? ViewGroup)?.removeView(wv) }
                runCatching { wv.destroy() }
              }
            },
          )
        }
      }
    }
  }
}
