package com.example.lanfilebox

import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.io.OutputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.atomic.AtomicBoolean

class FileServerEngine(
  private val rootDir: File,
  private val port: Int,
  private val onRootHtml: (currentPath: String) -> String,
  private val onListJson: (relPath: String, query: String) -> String,
  private val onStatsJson: () -> String,
  private val onDeletePost: (relPath: String) -> Pair<Int, String>,
  private val onUploadPost:
    (
      relPath: String,
      rawBodyStream: BufferedInputStream,
      contentTypeHeader: String,
      contentLength: Long,
    ) -> Pair<Int, String>,
  private val bindAddress: String = "0.0.0.0",
  private val onRequestHandled: ((String) -> Unit)? = null,
  private val onRequestCompleted:
    ((method: String, path: String, statusCode: Int, bytesSent: Long) -> Unit)? =
    null,
  private val onThumbnailGet: ((relPath: String) -> ByteArray?)? = null,
  private val onAudioApi:
    ((
      method: String,
      path: String,
      queryParams: Map<String, String>,
      bodyParams: Map<String, String>,
    ) -> Pair<Int, String>)? =
    null,
  private val onHostApi:
    ((
      method: String,
      path: String,
      queryParams: Map<String, String>,
      bodyParams: Map<String, String>,
    ) -> Pair<Int, String>)? =
    null,
  private val onPhoneApi:
    ((
      method: String,
      path: String,
      queryParams: Map<String, String>,
      bodyParams: Map<String, String>,
    ) -> Pair<Int, String>)? =
    null,
  private val onBluetoothApi:
    ((
      method: String,
      path: String,
      queryParams: Map<String, String>,
      bodyParams: Map<String, String>,
    ) -> Pair<Int, String>)? =
    null,
) {
  private val isRunning = AtomicBoolean(false)
  private var serverSocket: ServerSocket? = null
  private var pool: ExecutorService? = null

  fun start() {
    if (isRunning.getAndSet(true)) return
    val socket = ServerSocket()
    try {
      socket.reuseAddress = true
      val cleanBind = bindAddress.trim()
      val address =
        if (cleanBind.isEmpty() || cleanBind == "0.0.0.0") {
          InetSocketAddress(port)
        } else {
          InetSocketAddress(InetAddress.getByName(cleanBind), port)
        }
      socket.bind(address)
    } catch (e: Exception) {
      isRunning.set(false)
      runCatching { socket.close() }
      throw e
    }
    serverSocket = socket
    val executor = Executors.newCachedThreadPool()
    pool = executor
    executor.execute {
      while (isRunning.get()) {
        try {
          val client = socket.accept()
          try {
            executor.execute { handleClient(client) }
          } catch (_: RejectedExecutionException) {
            runCatching { client.close() }
          }
        } catch (e: IOException) {
          if (isRunning.get()) e.printStackTrace()
        }
      }
    }
  }

  fun stop() {
    isRunning.set(false)
    try {
      serverSocket?.close()
    } catch (_: IOException) {}
    serverSocket = null
    pool?.shutdownNow()
    pool = null
  }

  fun isActive(): Boolean = isRunning.get()

  private fun handleClient(client: Socket) {
    try {
      client.use { sock ->
        sock.soTimeout = 30_000
        val input = BufferedInputStream(sock.getInputStream(), 64 * 1024)
        val out = BufferedOutputStream(sock.getOutputStream(), 64 * 1024)
        val requestLine = readLineAscii(input) ?: return
        val parts = requestLine.split(" ")
        if (parts.size < 2) return
        val method = parts[0].uppercase()
        val fullTarget = parts[1]
        val headers = mutableMapOf<String, String>()
        var contentLength = 0L
        while (true) {
          val line = readLineAscii(input) ?: break
          if (line.isEmpty()) break
          val colonIdx = line.indexOf(':')
          if (colonIdx > 0) {
            val name = line.substring(0, colonIdx).trim().lowercase()
            val value = line.substring(colonIdx + 1).trim()
            headers[name] = value
            if (name == "content-length") {
              contentLength = value.toLongOrNull() ?: 0L
            }
          }
        }
        val qIdx = fullTarget.indexOf('?')
        val rawPath = if (qIdx >= 0) fullTarget.substring(0, qIdx) else fullTarget
        val rawQuery = if (qIdx >= 0) fullTarget.substring(qIdx + 1) else ""
        val path = urlDecode(rawPath)
        val queryParams = parseQuery(rawQuery)
        onRequestHandled?.invoke("$method $path")

        fun finishMetric(code: Int, bytes: Long) {
          onRequestCompleted?.invoke(method, path, code, bytes)
        }

        when {
          method == "GET" && path == "/" -> {
            val reqPath = queryParams["path"] ?: "/"
            val html = onRootHtml(reqPath)
            val sent = sendUtf8Response(out, 200, "OK", "text/html; charset=utf-8", html)
            finishMetric(200, sent)
          }
          method == "GET" && path == "/api/list" -> {
            val reqPath = queryParams["path"] ?: "/"
            val q = queryParams["q"] ?: ""
            val json = onListJson(reqPath, q)
            val sent = sendUtf8Response(out, 200, "OK", "application/json; charset=utf-8", json)
            finishMetric(200, sent)
          }
          method == "GET" && path == "/api/stats" -> {
            val json = onStatsJson()
            val sent = sendUtf8Response(out, 200, "OK", "application/json; charset=utf-8", json)
            finishMetric(200, sent)
          }
          method == "GET" && path == "/api/subtitles" -> {
            val fileParam = queryParams["path"] ?: ""
            val targetFile = resolveSafeFile(fileParam)
            if (targetFile == null) {
              val sent =
                sendUtf8Response(
                  out,
                  403,
                  "Forbidden",
                  "application/json; charset=utf-8",
                  """{"ok":false,"error":"Path outside allowed root directory","autoMatch":"","autoMatchName":"","candidates":[]}""",
                )
              finishMetric(403, sent)
            } else if (!targetFile.exists() || !targetFile.isFile) {
              val sent =
                sendUtf8Response(
                  out,
                  404,
                  "Not Found",
                  "application/json; charset=utf-8",
                  """{"ok":false,"error":"Video not found","autoMatch":"","autoMatchName":"","candidates":[]}""",
                )
              finishMetric(404, sent)
            } else {
              val json = StorageOperations.findSubtitlesPayloadJson(rootDir, targetFile)
              val sent = sendUtf8Response(out, 200, "OK", "application/json; charset=utf-8", json)
              finishMetric(200, sent)
            }
          }
          method == "GET" && path == "/thumb" -> {
            val fileParam = queryParams["path"] ?: ""
            val targetFile = resolveSafeFile(fileParam)
            if (targetFile == null || !targetFile.exists() || !targetFile.isFile) {
              val sent = sendUtf8Response(out, 404, "Not Found", "text/plain; charset=utf-8", "Not found")
              finishMetric(404, sent)
              return
            }
            val thumbBytes = onThumbnailGet?.invoke(fileParam)
            if (thumbBytes == null || thumbBytes.isEmpty()) {
              val sent = sendUtf8Response(out, 404, "Not Found", "text/plain; charset=utf-8", "No thumbnail")
              finishMetric(404, sent)
              return
            }
            val extra =
              listOf(
                "Content-Type: image/jpeg",
                "Content-Length: ${thumbBytes.size}",
                "Cache-Control: public, max-age=3600",
                "Connection: close",
              )
            sendHeaderOnly(out, 200, "OK", extra)
            out.write(thumbBytes)
            out.flush()
            finishMetric(200, thumbBytes.size.toLong())
          }
          method == "GET" && (path == "/preview" || path == "/stream" || path == "/download") -> {
            val fileParam = queryParams["path"] ?: ""
            val targetFile = resolveSafeFile(fileParam)
            if (targetFile == null || !targetFile.exists() || !targetFile.isFile) {
              val sent =
                sendUtf8Response(
                  out,
                  404,
                  "Not Found",
                  "text/plain; charset=utf-8",
                  "File not found",
                )
              finishMetric(404, sent)
              return
            }
            val forceDownload = (path == "/download")
            val rangeHeader = headers["range"]
            val (code, sent) = streamFileWithRange(out, targetFile, rangeHeader, forceDownload)
            finishMetric(code, sent)
          }
          method == "GET" && path == "/download-zip" -> {
            val dirParam = queryParams["path"] ?: "/"
            val targetDir = resolveSafeFile(dirParam)
            if (targetDir == null || !targetDir.exists() || !targetDir.isDirectory) {
              val sent =
                sendUtf8Response(
                  out,
                  404,
                  "Not Found",
                  "text/plain; charset=utf-8",
                  "Folder not found",
                )
              finishMetric(404, sent)
              return
            }
            val rawName =
              if (targetDir.canonicalFile == rootDir.canonicalFile) "LANFileBox_Root"
              else targetDir.name
            val safeZipName = rawName.replace("\"", "_").ifBlank { "folder" } + ".zip"
            val extraHeaders =
              listOf(
                "Content-Type: application/zip",
                "Content-Disposition: attachment; filename=\"$safeZipName\"",
                "Cache-Control: no-store",
                "Connection: close",
              )
            sendHeaderOnly(out, 200, "OK", extraHeaders)
            val countingOut = CountingOutputStream(out)
            StorageOperations.streamFolderAsZip(targetDir, countingOut)
            out.flush()
            finishMetric(200, countingOut.bytesWritten)
          }
          method == "POST" && path == "/api/delete" -> {
            val bodyBytes = readExactBytes(input, contentLength.coerceAtMost(1024 * 1024))
            val bodyParams = parseQuery(String(bodyBytes, Charsets.UTF_8))
            val targetRel = bodyParams["path"] ?: queryParams["path"] ?: ""
            val (code, msg) = onDeletePost(targetRel)
            val statusText = if (code in 200..299) "OK" else "Error"
            val sent = sendUtf8Response(out, code, statusText, "application/json; charset=utf-8", msg)
            finishMetric(code, sent)
          }
          method == "POST" && path == "/api/mkdir" -> {
            val bodyBytes = readExactBytes(input, contentLength.coerceAtMost(64 * 1024))
            val bodyParams = parseQuery(String(bodyBytes, Charsets.UTF_8))
            val parentRel = bodyParams["path"] ?: queryParams["path"] ?: "/"
            val folderName = bodyParams["name"] ?: queryParams["name"] ?: ""
            val (code, msg) =
              StorageOperations.createFolder(rootDir, resolveSafeFile(parentRel), folderName)
            val statusText = if (code in 200..299) "OK" else "Error"
            val sent = sendUtf8Response(out, code, statusText, "application/json; charset=utf-8", msg)
            finishMetric(code, sent)
          }
          method == "POST" && path == "/api/rename" -> {
            val bodyBytes = readExactBytes(input, contentLength.coerceAtMost(64 * 1024))
            val bodyParams = parseQuery(String(bodyBytes, Charsets.UTF_8))
            val targetRel = bodyParams["path"] ?: queryParams["path"] ?: ""
            val newName = bodyParams["newName"] ?: queryParams["newName"] ?: ""
            val (code, msg) =
              StorageOperations.renameTarget(rootDir, resolveSafeFile(targetRel), newName)
            val statusText = if (code in 200..299) "OK" else "Error"
            val sent = sendUtf8Response(out, code, statusText, "application/json; charset=utf-8", msg)
            finishMetric(code, sent)
          }
          method == "POST" && path == "/api/upload" -> {
            val targetRel = queryParams["path"] ?: "/"
            val cType = headers["content-type"] ?: ""
            val (code, msg) = onUploadPost(targetRel, input, cType, contentLength)
            val statusText = if (code in 200..299) "OK" else "Error"
            val sent = sendUtf8Response(out, code, statusText, "application/json; charset=utf-8", msg)
            finishMetric(code, sent)
          }
          (method == "GET" || method == "POST") && path.startsWith("/api/audio/") -> {
            val bodyParams =
              if (method == "POST" && contentLength > 0L) {
                val bodyBytes = readExactBytes(input, contentLength.coerceAtMost(64 * 1024))
                parseQuery(String(bodyBytes, Charsets.UTF_8))
              } else {
                emptyMap()
              }
            val result = onAudioApi?.invoke(method, path, queryParams, bodyParams)
            if (result != null) {
              val (code, json) = result
              val statusText = if (code in 200..299) "OK" else "Error"
              val sent = sendUtf8Response(out, code, statusText, "application/json; charset=utf-8", json)
              finishMetric(code, sent)
            } else {
              val sent =
                sendUtf8Response(
                  out,
                  404,
                  "Not Found",
                  "application/json; charset=utf-8",
                  """{"ok":false,"error":"Audio endpoint not configured"}""",
                )
              finishMetric(404, sent)
            }
          }
          (method == "GET" || method == "POST") && path.startsWith("/api/host/") -> {
            val bodyParams =
              if (method == "POST" && contentLength > 0L) {
                val bodyBytes = readExactBytes(input, contentLength.coerceAtMost(128 * 1024))
                parseQuery(String(bodyBytes, Charsets.UTF_8))
              } else {
                emptyMap()
              }
            val result = onHostApi?.invoke(method, path, queryParams, bodyParams)
            if (result != null) {
              val (code, json) = result
              val statusText = if (code in 200..299) "OK" else "Error"
              val sent = sendUtf8Response(out, code, statusText, "application/json; charset=utf-8", json)
              finishMetric(code, sent)
            } else {
              val sent =
                sendUtf8Response(
                  out,
                  404,
                  "Not Found",
                  "application/json; charset=utf-8",
                  """{"ok":false,"error":"Host utility endpoint not configured"}""",
                )
              finishMetric(404, sent)
            }
          }
          (method == "GET" || method == "POST") && path.startsWith("/api/phone/") -> {
            val bodyParams =
              if (method == "POST" && contentLength > 0L) {
                val bodyBytes = readExactBytes(input, contentLength.coerceAtMost(64 * 1024))
                parseQuery(String(bodyBytes, Charsets.UTF_8))
              } else {
                emptyMap()
              }
            val result = onPhoneApi?.invoke(method, path, queryParams, bodyParams)
            if (result != null) {
              val (code, json) = result
              val statusText = if (code in 200..299) "OK" else "Error"
              val sent = sendUtf8Response(out, code, statusText, "application/json; charset=utf-8", json)
              finishMetric(code, sent)
            } else {
              val sent =
                sendUtf8Response(
                  out,
                  404,
                  "Not Found",
                  "application/json; charset=utf-8",
                  """{"ok":false,"error":"Phone endpoint not configured"}""",
                )
              finishMetric(404, sent)
            }
          }
          (method == "GET" || method == "POST") && path.startsWith("/api/bt/") -> {
            val bodyParams =
              if (method == "POST" && contentLength > 0L) {
                val bodyBytes = readExactBytes(input, contentLength.coerceAtMost(64 * 1024))
                parseQuery(String(bodyBytes, Charsets.UTF_8))
              } else {
                emptyMap()
              }
            val result = onBluetoothApi?.invoke(method, path, queryParams, bodyParams)
            if (result != null) {
              val (code, json) = result
              val statusText = if (code in 200..299) "OK" else "Error"
              val sent = sendUtf8Response(out, code, statusText, "application/json; charset=utf-8", json)
              finishMetric(code, sent)
            } else {
              val sent =
                sendUtf8Response(
                  out,
                  404,
                  "Not Found",
                  "application/json; charset=utf-8",
                  """{"ok":false,"error":"Bluetooth endpoint not configured"}""",
                )
              finishMetric(404, sent)
            }
          }
          method == "HEAD" && (path == "/preview" || path == "/stream" || path == "/download") -> {
            val fileParam = queryParams["path"] ?: ""
            val targetFile = resolveSafeFile(fileParam)
            if (targetFile == null || !targetFile.exists() || !targetFile.isFile) {
              sendHeaderOnly(out, 404, "Not Found", emptyList())
              return
            }
            val mime = guessMimeType(targetFile.name)
            val extra =
              listOf(
                "Content-Type: $mime",
                "Content-Length: ${targetFile.length()}",
                "Accept-Ranges: bytes",
                "Connection: close",
              )
            sendHeaderOnly(out, 200, "OK", extra)
          }
          else -> {
            sendUtf8Response(
              out,
              404,
              "Not Found",
              "text/plain; charset=utf-8",
              "Endpoint not found",
            )
          }
        }
      }
    } catch (_: IOException) {
      // Client (such as iPad 2 Safari) often closes/aborts media sockets mid-stream when scrubbing or closing player
    }
  }

  private fun streamFileWithRange(
    out: BufferedOutputStream,
    file: File,
    rangeHeader: String?,
    forceDownload: Boolean,
  ): Pair<Int, Long> {
    val fileLength = file.length()
    val mime = guessMimeType(file.name)
    val safeName = file.name.replace("\"", "_")
    val disposition =
      if (forceDownload) {
        "attachment; filename=\"$safeName\""
      } else {
        "inline; filename=\"$safeName\""
      }
    var start = 0L
    var end = (fileLength - 1).coerceAtLeast(0L)
    var isPartial = false
    if (
      !forceDownload &&
        rangeHeader != null &&
        rangeHeader.startsWith("bytes=", ignoreCase = true) &&
        fileLength > 0L
    ) {
      val spec = rangeHeader.substring(6).split(",")[0].trim()
      val dashIdx = spec.indexOf('-')
      if (dashIdx >= 0) {
        val startStr = spec.substring(0, dashIdx).trim()
        val endStr = spec.substring(dashIdx + 1).trim()
        try {
          if (startStr.isEmpty() && endStr.isNotEmpty()) {
            val suffixLen = endStr.toLong()
            start = (fileLength - suffixLen).coerceAtLeast(0L)
            end = fileLength - 1
            isPartial = true
          } else if (startStr.isNotEmpty()) {
            start = startStr.toLong()
            end = if (endStr.isNotEmpty()) endStr.toLong() else (fileLength - 1)
            if (start >= fileLength || start < 0 || end < start) {
              sendHeaderOnly(
                out,
                416,
                "Range Not Satisfiable",
                listOf("Content-Range: bytes */$fileLength", "Connection: close"),
              )
              return 416 to 0L
            }
            if (end >= fileLength) end = fileLength - 1
            isPartial = true
          }
        } catch (_: NumberFormatException) {
          isPartial = false
          start = 0L
          end = fileLength - 1
        }
      }
    }
    val contentLength = if (fileLength == 0L) 0L else (end - start + 1)
    val headers =
      mutableListOf(
        "Content-Type: $mime",
        "Content-Disposition: $disposition",
        "Accept-Ranges: bytes",
        "Content-Length: $contentLength",
        "Connection: close",
      )
    if (isPartial && fileLength > 0L) {
      headers.add(2, "Content-Range: bytes $start-$end/$fileLength")
    }
    val statusCode = if (isPartial) 206 else 200
    val statusText = if (isPartial) "Partial Content" else "OK"
    sendHeaderOnly(out, statusCode, statusText, headers)
    if (contentLength <= 0L) {
      out.flush()
      return statusCode to 0L
    }
    var bytesSent = 0L
    FileInputStream(file).use { fis ->
      if (start > 0L) {
        var skipped = 0L
        while (skipped < start) {
          val s = fis.skip(start - skipped)
          if (s <= 0) break
          skipped += s
        }
      }
      val buffer = ByteArray(32 * 1024)
      var remaining = contentLength
      while (remaining > 0L) {
        val toRead = minOf(buffer.size.toLong(), remaining).toInt()
        val read = fis.read(buffer, 0, toRead)
        if (read <= 0) break
        out.write(buffer, 0, read)
        remaining -= read
        bytesSent += read
      }
      out.flush()
    }
    return statusCode to bytesSent
  }

  fun resolveSafeFile(relPath: String): File? {
    val canonicalRoot = rootDir.canonicalFile
    val cleaned = relPath.trim().replace('\\', '/').removePrefix("/")
    val candidate = if (cleaned.isEmpty()) canonicalRoot else File(canonicalRoot, cleaned)
    val canonicalTarget = candidate.canonicalFile
    val rootPath = canonicalRoot.path
    val targetPath = canonicalTarget.path
    val prefix = if (rootPath.endsWith(File.separator)) rootPath else rootPath + File.separator
    if (targetPath == rootPath || targetPath.startsWith(prefix)) {
      return canonicalTarget
    }
    return null
  }

  fun guessMimeType(fileName: String): String {
    val lower = fileName.lowercase()
    return when {
      lower.endsWith(".mp4") || lower.endsWith(".m4v") -> "video/mp4"
      lower.endsWith(".mov") -> "video/quicktime"
      lower.endsWith(".mp3") -> "audio/mpeg"
      lower.endsWith(".m4a") || lower.endsWith(".aac") -> "audio/mp4"
      lower.endsWith(".wav") -> "audio/wav"
      lower.endsWith(".jpg") || lower.endsWith(".jpeg") -> "image/jpeg"
      lower.endsWith(".png") -> "image/png"
      lower.endsWith(".gif") -> "image/gif"
      lower.endsWith(".bmp") -> "image/bmp"
      lower.endsWith(".webp") -> "image/webp"
      lower.endsWith(".pdf") -> "application/pdf"
      lower.endsWith(".vtt") -> "text/vtt; charset=utf-8"
      lower.endsWith(".srt") -> "text/plain; charset=utf-8"
      lower.endsWith(".txt") || lower.endsWith(".log") || lower.endsWith(".md") ->
        "text/plain; charset=utf-8"
      lower.endsWith(".csv") -> "text/csv; charset=utf-8"
      lower.endsWith(".json") -> "application/json; charset=utf-8"
      lower.endsWith(".html") || lower.endsWith(".htm") -> "text/html; charset=utf-8"
      lower.endsWith(".css") -> "text/css; charset=utf-8"
      lower.endsWith(".js") -> "application/javascript; charset=utf-8"
      lower.endsWith(".xml") -> "application/xml; charset=utf-8"
      lower.endsWith(".zip") -> "application/zip"
      else -> "application/octet-stream"
    }
  }

  private fun sendUtf8Response(
    out: OutputStream,
    code: Int,
    statusText: String,
    contentType: String,
    body: String,
  ): Long {
    val bytes = body.toByteArray(Charsets.UTF_8)
    val headers =
      listOf(
        "Content-Type: $contentType",
        "Content-Length: ${bytes.size}",
        "Cache-Control: no-store",
        "Connection: close",
      )
    sendHeaderOnly(out, code, statusText, headers)
    out.write(bytes)
    out.flush()
    return bytes.size.toLong()
  }

  private class CountingOutputStream(private val target: OutputStream) : OutputStream() {
    var bytesWritten: Long = 0L
      private set

    override fun write(b: Int) {
      target.write(b)
      bytesWritten++
    }

    override fun write(b: ByteArray, off: Int, len: Int) {
      target.write(b, off, len)
      bytesWritten += len
    }

    override fun flush() {
      target.flush()
    }
  }

  private fun sendHeaderOnly(
    out: OutputStream,
    code: Int,
    statusText: String,
    headers: List<String>,
  ) {
    val sb = StringBuilder()
    sb.append("HTTP/1.1 ").append(code).append(" ").append(statusText).append("\r\n")
    for (h in headers) {
      sb.append(h).append("\r\n")
    }
    sb.append("\r\n")
    out.write(sb.toString().toByteArray(Charsets.ISO_8859_1))
    out.flush()
  }

  private fun readLineAscii(input: BufferedInputStream): String? {
    val out = java.io.ByteArrayOutputStream()
    var prev = -1
    while (true) {
      val b = input.read()
      if (b == -1) {
        return if (out.size() == 0) null else out.toString("ISO-8859-1")
      }
      if (b == '\n'.code) {
        if (prev == '\r'.code) {
          val bytes = out.toByteArray()
          return String(bytes, 0, (bytes.size - 1).coerceAtLeast(0), Charsets.ISO_8859_1)
        }
        return out.toString("ISO-8859-1")
      }
      out.write(b)
      prev = b
    }
  }

  private fun readExactBytes(input: BufferedInputStream, len: Long): ByteArray {
    if (len <= 0L) return ByteArray(0)
    val total = len.toInt()
    val buf = ByteArray(total)
    var offset = 0
    while (offset < total) {
      val r = input.read(buf, offset, total - offset)
      if (r <= 0) break
      offset += r
    }
    return if (offset == total) buf else buf.copyOf(offset)
  }

  private fun urlDecode(s: String): String {
    return try {
      URLDecoder.decode(s, "UTF-8")
    } catch (_: Exception) {
      s
    }
  }

  private fun parseQuery(query: String): Map<String, String> {
    if (query.isEmpty()) return emptyMap()
    val map = mutableMapOf<String, String>()
    for (pair in query.split("&")) {
      if (pair.isEmpty()) continue
      val eq = pair.indexOf('=')
      if (eq >= 0) {
        val k = urlDecode(pair.substring(0, eq))
        val v = urlDecode(pair.substring(eq + 1))
        map[k] = v
      } else {
        map[urlDecode(pair)] = ""
      }
    }
    return map
  }
}
