package com.example.lanfilebox.hub

import android.content.Context
import android.net.Uri
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import com.example.ServerPreferences
import com.example.lanfilebox.StorageVolumeRegistry
import com.example.lanfilebox.ThumbnailManager
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.util.Locale

/**
 * Serves local loopback /thumb, /preview, and /stream media requests directly inside the
 * Server Hub's embedded WebView with full HTTP Range (206 Partial Content) support.
 *
 * This avoids self-signed TLS rejections, dropped SameSite cookies, and stalled loopback
 * sockets inside Chromium's HTML5 <video> and <img> pipelines while enforcing canonical
 * path confinement and PIN authorization checks.
 */
object HubLocalMediaInterceptor {

  data class ByteRange(val start: Long, val end: Long) {
    val contentLength: Long get() = (end - start + 1L).coerceAtLeast(0L)
  }

  /**
   * Parses a single HTTP byte-range header (e.g. "bytes=0-1023", "bytes=1024-", "bytes=-512").
   * Returns null if header is absent/malformed (caller serves 200 OK).
   * Sets [unsatisfiable] via sentinel start == -1L when the requested range exceeds file length.
   */
  fun parseByteRange(rangeHeader: String?, fileLength: Long): ByteRange? {
    if (rangeHeader.isNullOrBlank() || fileLength <= 0L) return null
    if (!rangeHeader.startsWith("bytes=", ignoreCase = true)) return null
    val spec = rangeHeader.substring(6).split(",")[0].trim()
    val dashIdx = spec.indexOf('-')
    if (dashIdx < 0) return null
    val startStr = spec.substring(0, dashIdx).trim()
    val endStr = spec.substring(dashIdx + 1).trim()
    return try {
      when {
        startStr.isEmpty() && endStr.isNotEmpty() -> {
          val suffixLen = endStr.toLong()
          if (suffixLen <= 0L) return ByteRange(-1L, -1L)
          val start = (fileLength - suffixLen).coerceAtLeast(0L)
          ByteRange(start, fileLength - 1L)
        }
        startStr.isNotEmpty() -> {
          val start = startStr.toLong()
          val end = if (endStr.isNotEmpty()) endStr.toLong() else (fileLength - 1L)
          if (start < 0L || start >= fileLength || end < start) {
            ByteRange(-1L, -1L)
          } else {
            ByteRange(start, end.coerceAtMost(fileLength - 1L))
          }
        }
        else -> null
      }
    } catch (_: NumberFormatException) {
      null
    }
  }

  fun guessMimeType(fileName: String): String {
    val lower = fileName.lowercase(Locale.US)
    return when {
      lower.endsWith(".mp4") || lower.endsWith(".m4v") -> "video/mp4"
      lower.endsWith(".mov") -> "video/quicktime"
      lower.endsWith(".webm") -> "video/webm"
      lower.endsWith(".mkv") -> "video/x-matroska"
      lower.endsWith(".3gp") -> "video/3gpp"
      lower.endsWith(".avi") -> "video/x-msvideo"
      lower.endsWith(".mp3") -> "audio/mpeg"
      lower.endsWith(".m4a") || lower.endsWith(".m4b") || lower.endsWith(".aac") -> "audio/mp4"
      lower.endsWith(".wav") -> "audio/wav"
      lower.endsWith(".ogg") || lower.endsWith(".oga") -> "audio/ogg"
      lower.endsWith(".opus") -> "audio/opus"
      lower.endsWith(".flac") -> "audio/flac"
      lower.endsWith(".jpg") || lower.endsWith(".jpeg") -> "image/jpeg"
      lower.endsWith(".png") -> "image/png"
      lower.endsWith(".gif") -> "image/gif"
      lower.endsWith(".bmp") -> "image/bmp"
      lower.endsWith(".webp") -> "image/webp"
      lower.endsWith(".svg") -> "image/svg+xml"
      lower.endsWith(".avif") -> "image/avif"
      lower.endsWith(".heic") || lower.endsWith(".heif") -> "image/heic"
      lower.endsWith(".pdf") -> "application/pdf"
      lower.endsWith(".vtt") -> "text/vtt"
      lower.endsWith(".srt") -> "text/plain"
      lower.endsWith(".txt") || lower.endsWith(".log") || lower.endsWith(".md") -> "text/plain"
      lower.endsWith(".csv") -> "text/csv"
      lower.endsWith(".json") -> "application/json"
      lower.endsWith(".html") || lower.endsWith(".htm") -> "text/html"
      lower.endsWith(".css") -> "text/css"
      lower.endsWith(".js") -> "application/javascript"
      lower.endsWith(".xml") -> "application/xml"
      lower.endsWith(".zip") -> "application/zip"
      else -> "application/octet-stream"
    }
  }

  fun intercept(
    context: Context,
    request: WebResourceRequest,
    allowedPort: Int,
    pinSessionAuthorized: Boolean,
  ): WebResourceResponse? {
    val uri = request.url ?: return null
    val scheme = uri.scheme?.lowercase(Locale.US).orEmpty()
    if (scheme != "http" && scheme != "https") return null
    val host = uri.host?.lowercase(Locale.US).orEmpty()
    if (host != "127.0.0.1" && host != "localhost" && host != "::1") return null
    val port = uri.port
    if (port > 0 && port != allowedPort) return null

    val path = uri.path.orEmpty()
    if (path != "/thumb" && path != "/preview" && path != "/stream") return null

    val method = request.method?.uppercase(Locale.US) ?: "GET"
    if (method != "GET" && method != "HEAD") return null

    val prefs = ServerPreferences(context)
    if (prefs.isPinLockActive() && !pinSessionAuthorized && !prefs.isPublicGuestReadOnlyEnabled()) {
      val cookieHeader = findHeaderIgnoreCase(request.requestHeaders, "Cookie")
      val token = extractCookieValue(cookieHeader, "lanbox_auth")
      if (!prefs.isSessionTokenValid(token)) {
        return textResponse(401, "Unauthorized", "PIN unlock required")
      }
    }

    val driveId =
      uri.getQueryParameter("drive")?.trim().orEmpty().ifBlank { StorageVolumeRegistry.INTERNAL_ID }
    val relPath = uri.getQueryParameter("path").orEmpty()
    val rootDir = prefs.getRootDirectory()
    val volume = StorageVolumeRegistry.getVolume(driveId, context, rootDir) ?: return null
    if (volume.accessSource == "saf") {
      val treeUri = volume.treeUri?.let { runCatching { Uri.parse(it) }.getOrNull() }
        ?: return textResponse(404, "Not Found", "Drive permission missing")
      if (path == "/thumb") {
        val thumbBytes = com.example.lanfilebox.SafDriveManager.getThumbnailBytes(context, treeUri, relPath)
          ?: return textResponse(404, "Not Found", "No thumbnail")
        val headers =
          mapOf(
            "Content-Length" to thumbBytes.size.toString(),
            "Cache-Control" to "public, max-age=3600",
            "X-Content-Type-Options" to "nosniff",
          )
        val body = if (method == "HEAD") ByteArrayInputStream(ByteArray(0)) else ByteArrayInputStream(thumbBytes)
        return WebResourceResponse("image/jpeg", null, 200, "OK", headers, body)
      }
      val rangeHeader = findHeaderIgnoreCase(request.requestHeaders, "Range")
      val res = com.example.lanfilebox.SafDriveManager.openDocumentRangeResponse(
        context = context,
        treeUri = treeUri,
        relPath = relPath,
        rangeHeader = rangeHeader,
      )
      if (res.statusCode == 404 || res.statusCode == 403) {
        return textResponse(res.statusCode, res.reasonPhrase, res.reasonPhrase)
      }
      if (res.statusCode == 416) {
        return WebResourceResponse(
          "text/plain",
          "utf-8",
          416,
          "Range Not Satisfiable",
          mapOf(
            "Content-Range" to "bytes */${res.totalLength}",
            "Accept-Ranges" to "bytes",
          ),
          ByteArrayInputStream(ByteArray(0)),
        )
      }
      val safeName = res.fileName.replace("\"", "_")
      val headers = linkedMapOf(
        "Accept-Ranges" to "bytes",
        "Content-Length" to res.contentLength.toString(),
        "Content-Disposition" to "inline; filename=\"$safeName\"",
        "X-Content-Type-Options" to "nosniff",
      )
      if (res.statusCode == 206) {
        headers["Content-Range"] = "bytes ${res.startByte}-${res.endByte}/${res.totalLength}"
      } else if (res.mimeType.startsWith("image/")) {
        headers["Cache-Control"] = "private, max-age=300"
      }
      val stream: InputStream =
        if (method == "HEAD") {
          runCatching { res.stream?.close() }
          ByteArrayInputStream(ByteArray(0))
        } else {
          res.stream ?: ByteArrayInputStream(ByteArray(0))
        }
      val encoding = if (res.mimeType.startsWith("text/") || res.mimeType == "application/json") "utf-8" else null
      return WebResourceResponse(
        res.mimeType,
        encoding,
        res.statusCode,
        res.reasonPhrase,
        headers,
        stream,
      )
    }

    val targetFile = StorageVolumeRegistry.resolveSafeTarget(volume, relPath)
      ?: return textResponse(403, "Forbidden", "Path outside allowed root")
    if (!targetFile.exists() || !targetFile.isFile || !targetFile.canRead()) {
      return textResponse(404, "Not Found", "File not found")
    }

    if (path == "/thumb") {
      val thumbBytes = ThumbnailManager.getThumbnailBytes(targetFile, context.cacheDir)
        ?: return textResponse(404, "Not Found", "No thumbnail")
      val headers =
        mapOf(
          "Content-Length" to thumbBytes.size.toString(),
          "Cache-Control" to "public, max-age=3600",
          "X-Content-Type-Options" to "nosniff",
        )
      val body = if (method == "HEAD") ByteArrayInputStream(ByteArray(0)) else ByteArrayInputStream(thumbBytes)
      return WebResourceResponse("image/jpeg", null, 200, "OK", headers, body)
    }

    return buildFileRangeResponse(
      file = targetFile,
      rangeHeader = findHeaderIgnoreCase(request.requestHeaders, "Range"),
      headOnly = (method == "HEAD"),
    )
  }

  private fun buildFileRangeResponse(
    file: File,
    rangeHeader: String?,
    headOnly: Boolean,
  ): WebResourceResponse {
    val fileLength = file.length()
    val mime = guessMimeType(file.name)
    val safeName = file.name.replace("\"", "_")
    val parsedRange = parseByteRange(rangeHeader, fileLength)

    if (parsedRange != null && parsedRange.start == -1L) {
      return WebResourceResponse(
        "text/plain",
        "utf-8",
        416,
        "Range Not Satisfiable",
        mapOf(
          "Content-Range" to "bytes */$fileLength",
          "Accept-Ranges" to "bytes",
        ),
        ByteArrayInputStream(ByteArray(0)),
      )
    }

    val start = parsedRange?.start ?: 0L
    val end = parsedRange?.end ?: (fileLength - 1L).coerceAtLeast(0L)
    val isPartial = parsedRange != null
    val contentLength = if (fileLength == 0L) 0L else (end - start + 1L)

    val headers = linkedMapOf(
      "Accept-Ranges" to "bytes",
      "Content-Length" to contentLength.toString(),
      "Content-Disposition" to "inline; filename=\"$safeName\"",
      "X-Content-Type-Options" to "nosniff",
    )
    if (isPartial) {
      headers["Content-Range"] = "bytes $start-$end/$fileLength"
    } else if (mime.startsWith("image/")) {
      headers["Cache-Control"] = "private, max-age=300"
    }

    val stream: InputStream =
      if (headOnly || contentLength <= 0L) {
        ByteArrayInputStream(ByteArray(0))
      } else {
        openBoundedStream(file, start, contentLength)
      }

    val encoding = if (mime.startsWith("text/") || mime == "application/json") "utf-8" else null
    return WebResourceResponse(
      mime,
      encoding,
      if (isPartial) 206 else 200,
      if (isPartial) "Partial Content" else "OK",
      headers,
      stream,
    )
  }

  private fun openBoundedStream(file: File, start: Long, maxBytes: Long): InputStream {
    val fis = FileInputStream(file)
    if (start > 0L) {
      runCatching { fis.channel.position(start) }.onFailure {
        var skipped = 0L
        while (skipped < start) {
          val s = fis.skip(start - skipped)
          if (s <= 0L) break
          skipped += s
        }
      }
    }
    return BoundedInputStream(fis, maxBytes)
  }

  private class BoundedInputStream(
    private val delegate: InputStream,
    private var remaining: Long,
  ) : InputStream() {
    override fun read(): Int {
      if (remaining <= 0L) return -1
      val b = delegate.read()
      if (b >= 0) remaining--
      return b
    }

    override fun read(b: ByteArray, off: Int, len: Int): Int {
      if (remaining <= 0L) return -1
      val toRead = minOf(len.toLong(), remaining).toInt()
      val read = delegate.read(b, off, toRead)
      if (read > 0) remaining -= read
      return read
    }

    override fun available(): Int = minOf(delegate.available().toLong(), remaining).toInt()

    override fun close() = delegate.close()
  }

  private fun findHeaderIgnoreCase(headers: Map<String, String>?, name: String): String? {
    if (headers.isNullOrEmpty()) return null
    for ((k, v) in headers) {
      if (k.equals(name, ignoreCase = true)) return v
    }
    return null
  }

  private fun extractCookieValue(cookieHeader: String?, name: String): String? {
    if (cookieHeader.isNullOrBlank()) return null
    for (part in cookieHeader.split(";")) {
      val trimmed = part.trim()
      val eq = trimmed.indexOf('=')
      if (eq > 0 && trimmed.substring(0, eq).trim() == name) {
        return trimmed.substring(eq + 1).trim()
      }
    }
    return null
  }

  private fun textResponse(code: Int, reason: String, body: String): WebResourceResponse {
    return WebResourceResponse(
      "text/plain",
      "utf-8",
      code,
      reason,
      mapOf("Cache-Control" to "no-store"),
      ByteArrayInputStream(body.toByteArray(Charsets.UTF_8)),
    )
  }
}
