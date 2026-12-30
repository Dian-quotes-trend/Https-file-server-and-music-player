package com.example.lanfilebox.hub

import android.content.Context
import android.net.Uri
import android.os.Build
import android.webkit.MimeTypeMap
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.UUID

data class BrowserBookmark(
  val id: String,
  val title: String,
  val url: String,
  val pinnedQuickLink: Boolean = true,
  val createdAtMs: Long = System.currentTimeMillis(),
)

data class BrowserHistoryEntry(
  val id: String,
  val title: String,
  val url: String,
  val visitedAtMs: Long = System.currentTimeMillis(),
)

data class BrowserDownloadResult(
  val ok: Boolean,
  val file: File? = null,
  val fileName: String = "",
  val relativePath: String = "",
  val bytesWritten: Long = 0L,
  val message: String = "",
  val httpStatusCode: Int? = null,
  val isExpiredOrDenied: Boolean = false,
)

object BrowserPreferences {
  private const val PREFS_NAME = "lan_filebox_browser_prefs"
  private const val KEY_BOOKMARKS_JSON = "bookmarks_json"
  private const val KEY_HISTORY_JSON = "history_json"
  private const val KEY_INCOGNITO = "incognito_enabled"
  private const val MAX_BOOKMARKS = 60
  private const val MAX_HISTORY = 50
  const val MAX_DOWNLOAD_BYTES: Long = Long.MAX_VALUE

  fun isIncognitoEnabled(context: Context): Boolean {
    return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .getBoolean(KEY_INCOGNITO, false)
  }

  fun setIncognitoEnabled(context: Context, enabled: Boolean) {
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .edit()
      .putBoolean(KEY_INCOGNITO, enabled)
      .apply()
  }

  fun getBookmarks(context: Context): List<BrowserBookmark> {
    val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .getString(KEY_BOOKMARKS_JSON, null) ?: return emptyList()
    return runCatching {
      val arr = JSONArray(raw)
      buildList {
        for (i in 0 until arr.length()) {
          val o = arr.optJSONObject(i) ?: continue
          val url = o.optString("url").trim()
          if (url.isEmpty()) continue
          add(
            BrowserBookmark(
              id = o.optString("id").ifBlank { UUID.randomUUID().toString() },
              title = o.optString("title").ifBlank { url },
              url = url,
              pinnedQuickLink = o.optBoolean("pinnedQuickLink", true),
              createdAtMs = o.optLong("createdAtMs", 0L),
            ),
          )
        }
      }
    }.getOrDefault(emptyList())
  }

  fun isBookmarked(context: Context, url: String): Boolean {
    val norm = normalizeBookmarkUrl(url)
    if (norm.isEmpty()) return false
    return getBookmarks(context).any { normalizeBookmarkUrl(it.url).equals(norm, ignoreCase = true) }
  }

  fun addOrUpdateBookmark(
    context: Context,
    title: String,
    url: String,
    pinnedQuickLink: Boolean = true,
  ): List<BrowserBookmark> {
    val cleanUrl = normalizeBookmarkUrl(url)
    if (cleanUrl.isEmpty()) return getBookmarks(context)
    val cleanTitle = title.trim().ifBlank { deriveTitleFromUrl(cleanUrl) }.take(80)
    val current = getBookmarks(context).toMutableList()
    val existingIdx = current.indexOfFirst { normalizeBookmarkUrl(it.url).equals(cleanUrl, ignoreCase = true) }
    val updatedItem =
      if (existingIdx >= 0) {
        current[existingIdx].copy(
          title = cleanTitle,
          url = cleanUrl,
          pinnedQuickLink = pinnedQuickLink,
        )
      } else {
        BrowserBookmark(
          id = UUID.randomUUID().toString(),
          title = cleanTitle,
          url = cleanUrl,
          pinnedQuickLink = pinnedQuickLink,
          createdAtMs = System.currentTimeMillis(),
        )
      }
    if (existingIdx >= 0) {
      current.removeAt(existingIdx)
    }
    current.add(0, updatedItem)
    val trimmed = current.take(MAX_BOOKMARKS)
    saveBookmarks(context, trimmed)
    return trimmed
  }

  fun toggleQuickLinkPin(context: Context, id: String): List<BrowserBookmark> {
    val updated = getBookmarks(context).map {
      if (it.id == id) it.copy(pinnedQuickLink = !it.pinnedQuickLink) else it
    }
    saveBookmarks(context, updated)
    return updated
  }

  fun removeBookmarkByUrl(context: Context, url: String): List<BrowserBookmark> {
    val norm = normalizeBookmarkUrl(url)
    val updated = getBookmarks(context).filterNot {
      normalizeBookmarkUrl(it.url).equals(norm, ignoreCase = true)
    }
    saveBookmarks(context, updated)
    return updated
  }

  fun removeBookmarkById(context: Context, id: String): List<BrowserBookmark> {
    val updated = getBookmarks(context).filterNot { it.id == id }
    saveBookmarks(context, updated)
    return updated
  }

  private fun saveBookmarks(context: Context, list: List<BrowserBookmark>) {
    val arr = JSONArray()
    for (b in list) {
      arr.put(
        JSONObject()
          .put("id", b.id)
          .put("title", b.title)
          .put("url", b.url)
          .put("pinnedQuickLink", b.pinnedQuickLink)
          .put("createdAtMs", b.createdAtMs),
      )
    }
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .edit()
      .putString(KEY_BOOKMARKS_JSON, arr.toString())
      .apply()
  }

  fun getHistory(context: Context): List<BrowserHistoryEntry> {
    val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .getString(KEY_HISTORY_JSON, null) ?: return emptyList()
    return runCatching {
      val arr = JSONArray(raw)
      buildList {
        for (i in 0 until arr.length()) {
          val o = arr.optJSONObject(i) ?: continue
          val url = o.optString("url").trim()
          if (url.isEmpty()) continue
          add(
            BrowserHistoryEntry(
              id = o.optString("id").ifBlank { UUID.randomUUID().toString() },
              title = o.optString("title").ifBlank { url },
              url = url,
              visitedAtMs = o.optLong("visitedAtMs", 0L),
            ),
          )
        }
      }
    }.getOrDefault(emptyList())
  }

  fun recordHistoryVisit(context: Context, title: String, url: String): List<BrowserHistoryEntry> {
    if (isIncognitoEnabled(context)) return getHistory(context)
    val cleanUrl = normalizeBookmarkUrl(url)
    if (cleanUrl.isEmpty() || cleanUrl.startsWith("about:")) return getHistory(context)
    val cleanTitle = title.trim().ifBlank { deriveTitleFromUrl(cleanUrl) }.take(80)
    val filtered = getHistory(context).filterNot {
      normalizeBookmarkUrl(it.url).equals(cleanUrl, ignoreCase = true)
    }.toMutableList()
    filtered.add(
      0,
      BrowserHistoryEntry(
        id = UUID.randomUUID().toString(),
        title = cleanTitle,
        url = cleanUrl,
        visitedAtMs = System.currentTimeMillis(),
      ),
    )
    val trimmed = filtered.take(MAX_HISTORY)
    saveHistory(context, trimmed)
    return trimmed
  }

  fun removeHistoryItem(context: Context, id: String): List<BrowserHistoryEntry> {
    val updated = getHistory(context).filterNot { it.id == id }
    saveHistory(context, updated)
    return updated
  }

  fun clearHistory(context: Context) {
    saveHistory(context, emptyList())
  }

  private fun saveHistory(context: Context, list: List<BrowserHistoryEntry>) {
    val arr = JSONArray()
    for (h in list) {
      arr.put(
        JSONObject()
          .put("id", h.id)
          .put("title", h.title)
          .put("url", h.url)
          .put("visitedAtMs", h.visitedAtMs),
      )
    }
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .edit()
      .putString(KEY_HISTORY_JSON, arr.toString())
      .apply()
  }

  fun resolveExtensionFromMimeType(mimeType: String?): String? {
    val clean = mimeType?.substringBefore(';')?.trim()?.lowercase(Locale.US).orEmpty()
    if (clean.isEmpty()) return null
    val custom =
      when (clean) {
        "application/x-subrip", "text/srt", "application/srt", "text/x-srt" -> "srt"
        "text/vtt", "application/vtt" -> "vtt"
        "text/x-ass", "application/x-ass", "text/ass" -> "ass"
        "text/x-ssa", "application/x-ssa", "text/ssa" -> "ssa"
        "text/x-sub", "text/x-microdvd", "application/x-sub" -> "sub"
        "application/ttml+xml" -> "ttml"
        "text/lrc", "application/x-lrc" -> "lrc"
        "video/mp4", "application/mp4" -> "mp4"
        "video/webm" -> "webm"
        "video/quicktime" -> "mov"
        "video/x-matroska" -> "mkv"
        "video/x-flv" -> "flv"
        "video/3gpp" -> "3gp"
        "audio/mpeg", "audio/mp3" -> "mp3"
        "audio/mp4", "audio/x-m4a", "audio/m4a" -> "m4a"
        "audio/ogg", "application/ogg" -> "ogg"
        "audio/opus" -> "opus"
        "audio/flac", "audio/x-flac" -> "flac"
        "audio/wav", "audio/x-wav", "audio/wave" -> "wav"
        "audio/aac", "audio/x-aac" -> "aac"
        "application/zip", "application/x-zip-compressed" -> "zip"
        "application/x-rar-compressed", "application/vnd.rar" -> "rar"
        "application/x-7z-compressed" -> "7z"
        "application/gzip", "application/x-gzip" -> "gz"
        else -> null
      }
    if (custom != null) return custom
    return runCatching { MimeTypeMap.getSingleton().getExtensionFromMimeType(clean) }
      .getOrNull()
      ?.takeIf { it.isNotBlank() }
  }

  private val DIRECT_SUBTITLE_EXTENSIONS = setOf("srt", "vtt", "ass", "ssa", "sub", "sbv", "ttml", "lrc")
  private val KNOWN_DOWNLOAD_EXTENSIONS =
    DIRECT_SUBTITLE_EXTENSIONS + setOf(
      "mp4", "m4v", "mov", "mkv", "webm", "flv", "3gp", "avi",
      "mp3", "m4a", "aac", "wav", "ogg", "opus", "flac",
      "zip", "rar", "7z", "tar", "gz", "pdf", "apk", "epub", "doc", "docx", "xls", "xlsx", "ppt", "pptx",
    )

  fun isDirectDownloadSubtitleUrl(url: String): Boolean {
    val parsed = runCatching { Uri.parse(url.trim()) }.getOrNull() ?: return false
    val scheme = parsed.scheme?.lowercase(Locale.US).orEmpty()
    if (scheme != "http" && scheme != "https") return false
    val path = parsed.encodedPath.orEmpty().lowercase(Locale.US)
    val ext = path.substringAfterLast('/', "").substringAfterLast('.', "")
    return ext in DIRECT_SUBTITLE_EXTENSIONS
  }

  fun sanitizeDownloadFilename(
    rawFileName: String?,
    url: String,
    mimeType: String? = null,
    contentDisposition: String? = null,
  ): String {
    val dispName = parseContentDispositionFilename(contentDisposition)
    val urlLastSeg = runCatching {
      val seg = Uri.parse(url).lastPathSegment?.substringAfterLast('/')
      seg?.let { runCatching { java.net.URLDecoder.decode(it, "UTF-8") }.getOrDefault(it) }
    }.getOrNull()
    val chosen =
      listOfNotNull(rawFileName, dispName, urlLastSeg)
        .map { it.trim() }
        .firstOrNull { it.isNotEmpty() && it != "." && it != ".." }
        ?: "download"
    var sanitized = chosen
      .replace('/', '_')
      .replace('\\', '_')
      .replace("\u0000", "")
      .replace(Regex("[^A-Za-z0-9._ ()-]"), "_")
      .replace(Regex("\\.{2,}"), ".")
      .trim()
      .trimStart('.')
    if (sanitized.isEmpty() || sanitized == "." || sanitized == "..") {
      sanitized = "download_${System.currentTimeMillis()}"
    }
    if (sanitized.length > 140) {
      val ext = sanitized.substringAfterLast('.', "")
      sanitized =
        if (ext.isNotEmpty() && ext.length <= 10) {
          sanitized.substring(0, 125) + "." + ext
        } else {
          sanitized.take(140)
        }
    }
    val currentExt = sanitized.substringAfterLast('.', "").lowercase(Locale.US)
    val hasKnownExt = sanitized.contains('.') && currentExt in KNOWN_DOWNLOAD_EXTENSIONS
    if (!hasKnownExt && !mimeType.isNullOrBlank()) {
      val guessedExt = resolveExtensionFromMimeType(mimeType)
      if (!guessedExt.isNullOrBlank() && (!sanitized.contains('.') || currentExt in setOf("bin", "php", "aspx", "jsp", "cgi"))) {
        val base = if (sanitized.contains('.') && currentExt in setOf("bin", "php", "aspx", "jsp", "cgi")) {
          sanitized.substringBeforeLast('.')
        } else {
          sanitized
        }
        sanitized = "$base.$guessedExt"
      }
    }
    return sanitized
  }

  fun resolveSafeDownloadsDir(rootDir: File): File? {
    val canonRoot = runCatching { rootDir.canonicalFile }.getOrNull() ?: return null
    val candidate = File(canonRoot, "Downloads")
    val canonCandidate = runCatching { candidate.canonicalFile }.getOrNull() ?: return null
    val allowed = canonCandidate.path == canonRoot.path ||
      canonCandidate.path.startsWith(canonRoot.path + File.separator)
    if (!allowed) return null
    if (!canonCandidate.exists() && !canonCandidate.mkdirs()) return null
    if (!canonCandidate.isDirectory) return null
    return canonCandidate
  }

  fun deduplicateDownloadFile(downloadsDir: File, desiredName: String): File {
    var candidate = File(downloadsDir, desiredName)
    if (!candidate.exists()) return candidate
    val dot = desiredName.lastIndexOf('.')
    val stem = if (dot > 0) desiredName.substring(0, dot) else desiredName
    val ext = if (dot > 0) desiredName.substring(dot) else ""
    var idx = 1
    while (candidate.exists() && idx < 10_000) {
      candidate = File(downloadsDir, "$stem ($idx)$ext")
      idx++
    }
    return candidate
  }

  fun downloadUrlToSharedDownloads(
    url: String,
    rootDir: File,
    userAgent: String? = null,
    contentDisposition: String? = null,
    mimeType: String? = null,
    cookieHeader: String? = null,
    referer: String? = null,
    suggestedFileName: String? = null,
    cookieLookup: ((String) -> String?)? = null,
    maxBytes: Long = MAX_DOWNLOAD_BYTES,
    isCanceled: (() -> Boolean)? = null,
    onProgress: ((downloadedBytes: Long, totalBytes: Long) -> Unit)? = null,
  ): BrowserDownloadResult {
    val trimmed = url.trim()
    if (trimmed.startsWith("data:", ignoreCase = true)) {
      return saveDataUriDownloadToSharedDownloads(
        dataUri = trimmed,
        rootDir = rootDir,
        mimeTypeHint = mimeType,
        contentDisposition = contentDisposition,
        maxBytes = maxBytes,
      )
    }
    val parsed = runCatching { Uri.parse(trimmed) }.getOrNull()
    val scheme = parsed?.scheme?.lowercase(Locale.US).orEmpty()
    if (scheme == "blob") {
      return BrowserDownloadResult(
        ok = false,
        isExpiredOrDenied = true,
        message = "This temporary blob link must be saved directly from the active page. Reload the page and tap download again.",
      )
    }
    if (scheme in setOf("file", "content", "javascript", "about", "android-app", "intent")) {
      return BrowserDownloadResult(
        ok = false,
        message = "This local/internal link scheme cannot be downloaded directly.",
      )
    }
    val downloadsDir = resolveSafeDownloadsDir(rootDir)
      ?: return BrowserDownloadResult(
        ok = false,
        message = "Shared Downloads folder is not accessible or writable.",
      )

    val initialOrigin = runCatching {
      val ref = referer?.takeIf { it.isNotBlank() } ?: return@runCatching null
      val ru = URL(ref)
      if (ru.protocol.lowercase(Locale.US) in setOf("http", "https")) {
        val portPart = if (ru.port > 0 && ru.port != ru.defaultPort) ":${ru.port}" else ""
        "${ru.protocol}://${ru.host}$portPart"
      } else null
    }.getOrNull()

    var currentUrl = trimmed
    var conn: java.net.URLConnection? = null
    try {
      var redirects = 0
      while (true) {
        val u = URL(currentUrl)
        val proto = u.protocol.lowercase(Locale.US)
        if (proto in setOf("file", "jar")) {
          return BrowserDownloadResult(ok = false, message = "Blocked unsupported local redirect protocol.")
        }
        val opened = u.openConnection()
        conn = opened
        opened.connectTimeout = 20_000
        opened.readTimeout = 45_000
        if (!userAgent.isNullOrBlank()) opened.setRequestProperty("User-Agent", userAgent)
        val hopCookies =
          if (redirects == 0) {
            cookieHeader?.takeIf { it.isNotBlank() } ?: cookieLookup?.invoke(currentUrl)
          } else {
            cookieLookup?.invoke(currentUrl)
          }
        if (!hopCookies.isNullOrBlank()) opened.setRequestProperty("Cookie", hopCookies)
        if (!referer.isNullOrBlank()) opened.setRequestProperty("Referer", referer)
        if (!initialOrigin.isNullOrBlank()) opened.setRequestProperty("Origin", initialOrigin)
        opened.setRequestProperty("Accept", "*/*")
        opened.setRequestProperty("Accept-Language", "en-US,en;q=0.9")

        if (opened is HttpURLConnection) {
          opened.instanceFollowRedirects = false
          opened.requestMethod = "GET"
          val code = opened.responseCode
          if (code in 300..399) {
            val loc = opened.getHeaderField("Location").orEmpty().trim()
            opened.disconnect()
            if (loc.isEmpty() || redirects >= 15) {
              return BrowserDownloadResult(ok = false, message = "Too many redirects while downloading.")
            }
            val nextUrl = URL(u, loc)
            val nextProto = nextUrl.protocol.lowercase(Locale.US)
            if (nextProto !in setOf("http", "https")) {
              return BrowserDownloadResult(ok = false, message = "Blocked unsafe redirect protocol ($nextProto).")
            }
            currentUrl = nextUrl.toString()
            redirects++
            continue
          }
          if (code == 401 || code == 403 || code == 410) {
            opened.disconnect()
            return BrowserDownloadResult(
              ok = false,
              httpStatusCode = code,
              isExpiredOrDenied = true,
              message = "Download link expired or access denied (HTTP $code). Reload the page to try again.",
            )
          }
          if (code !in 200..299) {
            opened.disconnect()
            return BrowserDownloadResult(
              ok = false,
              httpStatusCode = code,
              message = "Download failed (HTTP $code).",
            )
          }
        }
        break
      }

      val activeConn = conn
      val respContentLen = activeConn.contentLengthLong
      if (maxBytes != Long.MAX_VALUE && respContentLen > maxBytes) {
        (activeConn as? HttpURLConnection)?.disconnect()
        return BrowserDownloadResult(
          ok = false,
          message = "File exceeds ${maxBytes / (1024L * 1024L)} MB browser download limit.",
        )
      }

      val serverDisposition = activeConn.getHeaderField("Content-Disposition") ?: contentDisposition
      val serverMime = activeConn.contentType ?: mimeType
      val safeName = sanitizeDownloadFilename(
        rawFileName = suggestedFileName,
        url = currentUrl,
        mimeType = serverMime,
        contentDisposition = serverDisposition,
      )
      val targetFile = deduplicateDownloadFile(downloadsDir, safeName)
      val tempFile = File(downloadsDir, ".part_${System.nanoTime()}_$safeName")

      var totalRead = 0L
      var lastReportedMs = 0L
      try {
        activeConn.getInputStream().use { input ->
          FileOutputStream(tempFile).use { output ->
            val buf = ByteArray(64 * 1024)
            while (true) {
              if (isCanceled?.invoke() == true) {
                throw InterruptedException("Download canceled.")
              }
              val read = input.read(buf)
              if (read == -1) break
              totalRead += read.toLong()
              if (maxBytes != Long.MAX_VALUE && totalRead > maxBytes) {
                throw IllegalStateException("File exceeds ${maxBytes / (1024L * 1024L)} MB limit.")
              }
              output.write(buf, 0, read)
              val now = System.currentTimeMillis()
              if (now - lastReportedMs >= 120L || (respContentLen > 0L && totalRead >= respContentLen)) {
                lastReportedMs = now
                onProgress?.invoke(totalRead, respContentLen)
              }
            }
            output.flush()
          }
        }
        onProgress?.invoke(totalRead, respContentLen)
        if (!tempFile.renameTo(targetFile)) {
          tempFile.copyTo(targetFile, overwrite = true)
          tempFile.delete()
        }
      } catch (t: Throwable) {
        runCatching { tempFile.delete() }
        runCatching { targetFile.delete() }
        val cleanMsg = BrowserDiagnostics.redactSensitiveText(t.message, 180)
        return BrowserDownloadResult(
          ok = false,
          message = cleanMsg.ifBlank { "Download interrupted." },
        )
      } finally {
        (activeConn as? HttpURLConnection)?.disconnect()
      }

      return BrowserDownloadResult(
        ok = true,
        file = targetFile,
        fileName = targetFile.name,
        relativePath = "/Downloads/${targetFile.name}",
        bytesWritten = totalRead,
        message = "Saved ${targetFile.name} to /Downloads",
      )
    } catch (t: Throwable) {
      runCatching { (conn as? HttpURLConnection)?.disconnect() }
      val cleanMsg = BrowserDiagnostics.redactSensitiveText(t.message, 180)
      return BrowserDownloadResult(
        ok = false,
        message = cleanMsg.ifBlank { "Could not download file." },
      )
    }
  }

  fun saveDataUriDownloadToSharedDownloads(
    dataUri: String,
    rootDir: File,
    mimeTypeHint: String? = null,
    contentDisposition: String? = null,
    maxBytes: Long = Long.MAX_VALUE,
  ): BrowserDownloadResult {
    val trimmed = dataUri.trim()
    if (!trimmed.startsWith("data:", ignoreCase = true)) {
      return BrowserDownloadResult(ok = false, message = "Unsupported data link.")
    }
    val commaIdx = trimmed.indexOf(',')
    if (commaIdx <= 5) {
      return BrowserDownloadResult(ok = false, message = "Malformed export data link.")
    }
    val meta = trimmed.substring(5, commaIdx)
    val payload = trimmed.substring(commaIdx + 1)
    val isBase64 = meta.split(';').any { it.trim().equals("base64", ignoreCase = true) }
    val declaredMime = meta.substringBefore(';').trim().ifBlank { mimeTypeHint ?: "application/octet-stream" }

    val bytes =
      try {
        if (isBase64) {
          android.util.Base64.decode(payload, android.util.Base64.DEFAULT)
        } else {
          java.net.URLDecoder.decode(payload, "UTF-8").toByteArray(Charsets.UTF_8)
        }
      } catch (_: Throwable) {
        return BrowserDownloadResult(ok = false, message = "Could not decode exported file data.")
      }
    if (maxBytes != Long.MAX_VALUE && bytes.size.toLong() > maxBytes) {
      return BrowserDownloadResult(
        ok = false,
        message = "Export exceeds ${maxBytes / (1024L * 1024L)} MB limit.",
      )
    }
    val downloadsDir = resolveSafeDownloadsDir(rootDir)
      ?: return BrowserDownloadResult(ok = false, message = "Shared Downloads folder is not accessible.")
    val safeName =
      sanitizeDownloadFilename(
        rawFileName = null,
        url = "https://local.export/export",
        mimeType = declaredMime,
        contentDisposition = contentDisposition,
      )
    val targetFile = deduplicateDownloadFile(downloadsDir, safeName)
    return try {
      FileOutputStream(targetFile).use { out ->
        out.write(bytes)
        out.flush()
      }
      BrowserDownloadResult(
        ok = true,
        file = targetFile,
        fileName = targetFile.name,
        relativePath = "/Downloads/${targetFile.name}",
        bytesWritten = bytes.size.toLong(),
        message = "Saved ${targetFile.name} to /Downloads",
      )
    } catch (t: Throwable) {
      runCatching { targetFile.delete() }
      BrowserDownloadResult(ok = false, message = t.message ?: "Failed to save export.")
    }
  }

  private fun parseContentDispositionFilename(header: String?): String? {
    if (header.isNullOrBlank()) return null
    val match = Regex("filename\\*?=(?:UTF-8''|\"?)([^\";\\r\\n]+)", RegexOption.IGNORE_CASE).find(header)
    val raw = match?.groupValues?.getOrNull(1)?.trim()?.trim('"') ?: return null
    return runCatching { java.net.URLDecoder.decode(raw, "UTF-8") }.getOrDefault(raw)
  }

  private fun normalizeBookmarkUrl(raw: String): String {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return ""
    val lower = trimmed.lowercase(Locale.US)
    return if (lower.startsWith("http://") || lower.startsWith("https://")) {
      trimmed
    } else {
      ""
    }
  }

  fun listSavedDownloads(rootDir: File): List<File> {
    val dir = resolveSafeDownloadsDir(rootDir) ?: return emptyList()
    return dir.listFiles()
      ?.filter { it.isFile && !it.name.startsWith(".part_") }
      ?.sortedByDescending { it.lastModified() }
      .orEmpty()
  }

  fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    val units = arrayOf("B", "KB", "MB", "GB", "TB")
    var value = bytes.toDouble()
    var unitIdx = 0
    while (value >= 1024.0 && unitIdx < units.lastIndex) {
      value /= 1024.0
      unitIdx++
    }
    return if (unitIdx == 0) "$bytes B" else String.format(Locale.US, "%.1f %s", value, units[unitIdx])
  }

  private fun deriveTitleFromUrl(url: String): String {
    return runCatching { Uri.parse(url).host.orEmpty().ifBlank { url } }.getOrDefault(url)
  }
}
