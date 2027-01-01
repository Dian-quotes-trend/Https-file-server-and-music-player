package com.example.lanfilebox

import com.example.lanfilebox.cloud.ProFeature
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
import java.net.SocketTimeoutException
import java.net.URLDecoder
import java.util.Locale
import java.util.concurrent.ExecutorService
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.SynchronousQueue
import java.util.concurrent.ThreadFactory
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLServerSocket

interface LanPinAuthenticator {
  fun isPinLockEnabled(): Boolean
  fun verifyPin(candidate: String): Boolean
  fun isSessionCookieValid(cookieValue: String?): Boolean
  fun createSessionToken(): String
  fun invalidateSessions()
  fun verifyPinWithRole(candidate: String): String? = if (verifyPin(candidate)) "admin" else null
  fun createSessionTokenForRole(role: String): String = createSessionToken()
  fun getSessionRole(cookieValue: String?): String? = if (isSessionCookieValid(cookieValue)) "admin" else null
  fun isPublicGuestReadOnlyEnabled(): Boolean = false
  fun createSessionTokenForDevice(role: String, deviceId: String, deviceEpoch: Long): String =
    createSessionTokenForRole(role)
  fun getSessionRoleForDevice(
    cookieValue: String?,
    deviceEpochLookup: ((String) -> Long?)?,
  ): String? = getSessionRole(cookieValue)
  fun invalidateDeviceSession(deviceId: String) {
    invalidateSessions()
  }
}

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
  private val onNotificationsApi:
    ((
      method: String,
      path: String,
      queryParams: Map<String, String>,
      bodyParams: Map<String, String>,
    ) -> Pair<Int, String>)? =
    null,
  private val onSmsApi:
    ((
      method: String,
      path: String,
      queryParams: Map<String, String>,
      bodyParams: Map<String, String>,
    ) -> Pair<Int, String>)? =
    null,
  private val onDisplayApi:
    ((
      method: String,
      path: String,
      queryParams: Map<String, String>,
      bodyParams: Map<String, String>,
    ) -> Pair<Int, String>)? =
    null,
  private val onAppsApi:
    ((
      method: String,
      path: String,
      queryParams: Map<String, String>,
      bodyParams: Map<String, String>,
    ) -> Pair<Int, String>)? =
    null,
  private val onLocationApi:
    ((
      method: String,
      path: String,
      queryParams: Map<String, String>,
      bodyParams: Map<String, String>,
    ) -> Pair<Int, String>)? =
    null,
  private val onAdminApi:
    ((
      method: String,
      path: String,
      queryParams: Map<String, String>,
      bodyParams: Map<String, String>,
    ) -> Pair<Int, String>)? =
    null,
  private val onDiagnosticsJson: (() -> String)? = null,
  private val onAccessibilityApi:
    ((
      method: String,
      path: String,
      queryParams: Map<String, String>,
      bodyParams: Map<String, String>,
    ) -> Pair<Int, String>)? =
    null,
  private val onAiApi:
    ((
      method: String,
      path: String,
      queryParams: Map<String, String>,
      bodyParams: Map<String, String>,
    ) -> Pair<Int, String>)? =
    null,
  private val onDrivesJson: (() -> String)? = null,
  private val onResolveDriveRoot: ((driveId: String) -> File?)? = null,
  private val onDriveStatsJson: ((driveId: String) -> String)? = null,
  private val onDriveThumbnailGet: ((driveId: String, relPath: String) -> ByteArray?)? = null,
  private val onDriveUploadPost:
    ((
      driveId: String,
      relPath: String,
      rawBodyStream: BufferedInputStream,
      contentTypeHeader: String,
      contentLength: Long,
    ) -> Pair<Int, String>)? =
    null,
  private val onDriveListJson:
    ((driveId: String, relPath: String, query: String, dirsOnly: Boolean) -> String?)? =
    null,
  private val onDriveFileStream:
    ((
      driveId: String,
      relPath: String,
      rangeHeader: String?,
      forceDownload: Boolean,
      out: OutputStream,
    ) -> Pair<Int, Long>?)? =
    null,
  private val onDriveFileMeta: ((driveId: String, relPath: String) -> Pair<String, Long>?)? = null,
  private val onDriveZipStream:
    ((driveId: String, dirRel: String, out: OutputStream) -> Boolean)? =
    null,
  private val onDriveMkdirPost:
    ((driveId: String, parentRel: String, name: String) -> Pair<Int, String>?)? =
    null,
  private val onDriveRenamePost:
    ((driveId: String, targetRel: String, newName: String) -> Pair<Int, String>?)? =
    null,
  private val onDriveDeletePost:
    ((driveId: String, targetRel: String) -> Pair<Int, String>?)? =
    null,
  private val onDriveBatchZipStream:
    ((driveId: String, paths: List<String>, out: OutputStream) -> Boolean)? =
    null,
  private val onDriveBatchDeletePost:
    ((driveId: String, paths: List<String>) -> Pair<Int, String>?)? =
    null,
  private val onMovePost:
    ((
      sourceDrive: String,
      destDrive: String,
      destDir: String,
      paths: List<String>,
    ) -> Pair<Int, String>)? =
    null,
  private val onCopyPost:
    ((
      sourceDrive: String,
      destDrive: String,
      destDir: String,
      paths: List<String>,
    ) -> Pair<Int, String>)? =
    null,
  private val onInfoApi:
    ((
      method: String,
      path: String,
      queryParams: Map<String, String>,
      bodyParams: Map<String, String>,
    ) -> Pair<Int, String>)? =
    null,
  private val onWhatsAppApi:
    ((
      method: String,
      path: String,
      queryParams: Map<String, String>,
      rawBodyJson: String,
    ) -> Pair<Int, String>)? =
    null,
  private val onWhatsAppMediaStream:
    ((relPath: String, out: OutputStream) -> Pair<Int, String>)? =
    null,
  private val pinAuthenticator: LanPinAuthenticator? = null,
  private val sslContext: SSLContext? = null,
  private val onActiveConnectionsChanged: ((Int) -> Unit)? = null,
  private val onClientRequestCompleted:
    ((
      clientIp: String?,
      userAgent: String?,
      method: String,
      path: String,
      statusCode: Int,
      bytesSent: Long,
    ) -> Unit)? =
    null,
  private val chessManager: com.example.lanfilebox.hub.ChessGameManager =
    com.example.lanfilebox.hub.ChessGameSession,
  private val onRootHtmlWithRole: ((currentPath: String, userRole: String) -> String)? = null,
  private val onDriveSearchJson: ((driveId: String, relPath: String, query: String) -> String?)? = null,
  private val onGalleryJson: ((driveId: String, kind: String) -> String?)? = null,
  private val onShareApi:
    ((
      method: String,
      path: String,
      queryParams: Map<String, String>,
      bodyParams: Map<String, String>,
    ) -> Pair<Int, String>)? =
    null,
  private val onShareRequest:
    ((
      method: String,
      path: String,
      queryParams: Map<String, String>,
      headers: Map<String, String>,
      out: BufferedOutputStream,
    ) -> Pair<Int, Long>)? =
    null,
  private val onTransferStart:
    ((id: String, direction: String, fileName: String, clientIp: String, totalBytes: Long) -> Unit)? =
    null,
  private val onTransferProgress:
    ((id: String, bytesTransferred: Long, totalBytes: Long?, fileName: String?) -> Unit)? =
    null,
  private val onTransferFinish: ((id: String) -> Unit)? = null,
  private val onCheckIpBlocked: ((String?) -> Boolean)? = null,
  private val maxConcurrentConnections: Int = DEFAULT_MAX_CONCURRENT_CONNECTIONS,
  private val socketReadTimeoutMs: Int = DEFAULT_SOCKET_READ_TIMEOUT_MS,
  private val onConnectionEvent: ((rejectedOverload: Long, timedOut: Long) -> Unit)? = null,
  private val onInternalBatchDeletePost: ((paths: List<String>) -> Pair<Int, String>)? = null,
  private val onTrashApi:
    ((
      method: String,
      path: String,
      queryParams: Map<String, String>,
      bodyParams: Map<String, String>,
    ) -> Pair<Int, String>)? =
    null,
  private val onTransfersApi:
    ((
      method: String,
      path: String,
      queryParams: Map<String, String>,
      bodyParams: Map<String, String>,
      bodyStream: BufferedInputStream?,
      contentLength: Long,
      clientIp: String?,
    ) -> Pair<Int, String>)? =
    null,
  private val onResolveClientDevice:
    ((cookieDeviceId: String?, clientIp: String?, userAgent: String?) -> Pair<String, Boolean>?)? =
    null,
  private val onIsDeviceBlocked: ((deviceId: String?, clientIp: String?) -> Boolean)? = null,
  private val onDeviceSessionEpochLookup: ((deviceId: String) -> Long?)? = null,
  private val onDeviceRoleOverrideLookup: ((deviceId: String?) -> String?)? = null,
  private val onDeviceRequestCompleted:
    ((
      deviceId: String?,
      clientIp: String?,
      userAgent: String?,
      method: String,
      path: String,
      statusCode: Int,
      bytesSent: Long,
    ) -> Unit)? =
    null,
  private val onDeviceTransferCompleted:
    ((deviceId: String?, clientIp: String?, direction: String, fileName: String, bytesTransferred: Long) -> Unit)? =
    null,
  private val isProHost: () -> Boolean = { true },
  private val isDeviceBanned: () -> Boolean = { false },
) {
  private val pendingDeviceSetCookie = ThreadLocal<String?>()
  private val currentRequestDeviceId = ThreadLocal<String?>()
  private val effectiveMaxConnections = maxConcurrentConnections.coerceIn(1, 256)
  private val effectiveReadTimeoutMs = socketReadTimeoutMs.coerceIn(200, 300_000)
  private val isRunning = AtomicBoolean(false)
  private val activeConnectionCount = AtomicInteger(0)
  private val rejectedConnectionsCount = AtomicLong(0L)
  private val timedOutConnectionsCount = AtomicLong(0L)
  private val workerThreadSeq = AtomicInteger(0)
  private var serverSocket: ServerSocket? = null
  private var acceptThread: Thread? = null
  private var pool: ExecutorService? = null
  private val authLock = Any()
  private var failedPinAttempts = 0
  private var pinLockoutUntilMs = 0L

  fun getActiveConnectionCount(): Int = activeConnectionCount.get().coerceAtLeast(0)
  fun getRejectedConnectionsCount(): Long = rejectedConnectionsCount.get()
  fun getTimedOutConnectionsCount(): Long = timedOutConnectionsCount.get()
  fun getMaxConcurrentConnections(): Int = effectiveMaxConnections

  @Volatile private var cachedTouchIconBytes: ByteArray? = null

  fun start() {
    if (isRunning.getAndSet(true)) return
    val socket =
      if (sslContext != null) {
        (sslContext.serverSocketFactory.createServerSocket() as SSLServerSocket).apply {
          val allowedProtocols =
            supportedProtocols.filter { it == "TLSv1.3" || it == "TLSv1.2" }.toTypedArray()
          if (allowedProtocols.isNotEmpty()) {
            enabledProtocols = allowedProtocols
          }
          val strongCiphers =
            supportedCipherSuites.filter { suite ->
              suite.startsWith("TLS_AES_") ||
                suite.startsWith("TLS_CHACHA20_") ||
                (suite.contains("ECDHE") &&
                  (suite.contains("AES_128_GCM") ||
                    suite.contains("AES_256_GCM") ||
                    suite.contains("CHACHA20")))
            }.toTypedArray()
          if (strongCiphers.isNotEmpty()) {
            enabledCipherSuites = strongCiphers
          }
          wantClientAuth = false
          needClientAuth = false
        }
      } else {
        ServerSocket()
      }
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
    val coreWorkers = minOf(4, effectiveMaxConnections)
    val workerFactory = ThreadFactory { r ->
      Thread(r, "lan-filebox-worker-${workerThreadSeq.incrementAndGet()}").apply { isDaemon = true }
    }
    val executor =
      ThreadPoolExecutor(
        coreWorkers,
        effectiveMaxConnections,
        WORKER_KEEP_ALIVE_SEC,
        TimeUnit.SECONDS,
        SynchronousQueue(),
        workerFactory,
        ThreadPoolExecutor.AbortPolicy(),
      )
    pool = executor
    val acceptor =
      Thread({
        while (isRunning.get()) {
          val client =
            try {
              socket.accept()
            } catch (e: IOException) {
              if (isRunning.get()) {
                // Transient accept failure while active; keep serving other requests.
              }
              continue
            }
          val slot = tryReserveConnectionSlot()
          if (!slot) {
            rejectOverloadedClient(client)
            continue
          }
          try {
            executor.execute { handleClient(client, slotReserved = true) }
          } catch (_: RejectedExecutionException) {
            releaseConnectionSlot()
            rejectOverloadedClient(client)
          }
        }
      }, "lan-filebox-accept").apply { isDaemon = true }
    acceptThread = acceptor
    acceptor.start()
  }

  private fun tryReserveConnectionSlot(): Boolean {
    while (true) {
      val current = activeConnectionCount.get()
      if (current >= effectiveMaxConnections) return false
      if (activeConnectionCount.compareAndSet(current, current + 1)) {
        onActiveConnectionsChanged?.invoke(current + 1)
        return true
      }
    }
  }

  private fun releaseConnectionSlot() {
    val remaining = activeConnectionCount.decrementAndGet().coerceAtLeast(0)
    onActiveConnectionsChanged?.invoke(remaining)
  }

  private fun rejectOverloadedClient(client: Socket) {
    val rejected = rejectedConnectionsCount.incrementAndGet()
    onConnectionEvent?.invoke(rejected, timedOutConnectionsCount.get())
    try {
      client.use { sock ->
        sock.soTimeout = OVERLOAD_RESPONSE_TIMEOUT_MS
        val out = BufferedOutputStream(sock.getOutputStream(), 1024)
        sendUtf8Response(
          out,
          503,
          "Service Unavailable",
          "application/json; charset=utf-8",
          """{"ok":false,"error":"Server busy. Too many active connections; retry shortly."}""",
          extraHeaders = listOf("Retry-After: 2"),
        )
      }
    } catch (_: IOException) {
      // Client closed before overload response completed.
    }
  }

  fun stop() {
    isRunning.set(false)
    try {
      serverSocket?.close()
    } catch (_: IOException) {}
    serverSocket = null
    acceptThread?.interrupt()
    acceptThread?.let { runCatching { it.join(1_000L) } }
    acceptThread = null
    pool?.shutdownNow()
    pool?.let { runCatching { it.awaitTermination(1_500L, TimeUnit.MILLISECONDS) } }
    pool = null
    activeConnectionCount.set(0)
    onActiveConnectionsChanged?.invoke(0)
  }

  fun isActive(): Boolean = isRunning.get()

  private fun handleClient(client: Socket, slotReserved: Boolean = false) {
    if (!slotReserved) {
      val activeNow = activeConnectionCount.incrementAndGet()
      onActiveConnectionsChanged?.invoke(activeNow)
    }
    try {
      client.use { sock ->
        val remoteIp = runCatching { sock.inetAddress?.hostAddress }.getOrNull()
        sock.soTimeout = effectiveReadTimeoutMs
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

        val cookieDeviceId = extractCookieValue(headers["cookie"], TrustedDeviceManager.DEVICE_COOKIE_NAME)
        val resolvedDevicePair = onResolveClientDevice?.invoke(cookieDeviceId, remoteIp, headers["user-agent"])
        val resolvedDeviceId = resolvedDevicePair?.first ?: cookieDeviceId
        currentRequestDeviceId.set(resolvedDeviceId)
        if (resolvedDevicePair?.second == true && resolvedDevicePair.first.isNotBlank()) {
          val secureAttr = if (sslContext != null) "; Secure" else ""
          pendingDeviceSetCookie.set(
            "Set-Cookie: ${TrustedDeviceManager.DEVICE_COOKIE_NAME}=${resolvedDevicePair.first}; Path=/; HttpOnly; SameSite=Lax; Max-Age=31536000$secureAttr",
          )
        } else {
          pendingDeviceSetCookie.remove()
        }

        fun finishMetric(code: Int, bytes: Long) {
          onRequestCompleted?.invoke(method, path, code, bytes)
          onClientRequestCompleted?.invoke(remoteIp, headers["user-agent"], method, path, code, bytes)
          onDeviceRequestCompleted?.invoke(resolvedDeviceId, remoteIp, headers["user-agent"], method, path, code, bytes)
        }

        val ipBlocked = onCheckIpBlocked?.invoke(remoteIp) == true
        val devBlocked = onIsDeviceBlocked?.invoke(resolvedDeviceId, remoteIp) == true
        if (ipBlocked || devBlocked) {
          val blockMsg =
            if (ipBlocked) """{"ok":false,"error":"This client IP is blocked by host."}"""
            else """{"ok":false,"error":"This device is blocked by host."}"""
          val sent =
            sendUtf8Response(
              out,
              403,
              "Forbidden",
              "application/json; charset=utf-8",
              blockMsg,
            )
          finishMetric(403, sent)
          return
        }

        if (isDeviceBanned()) {
          if (method == "HEAD") {
            sendHeaderOnly(out, 503, "Service Unavailable", listOf("Connection: close"))
            finishMetric(503, 0L)
          } else {
            val sent =
              sendUtf8Response(
                out,
                503,
                "Service Unavailable",
                "application/json; charset=utf-8",
                """{"ok":false,"error":"DEVICE_SUSPENDED","message":"This host device has been suspended by an administrator."}""",
              )
            finishMetric(503, sent)
          }
          return
        }

        // Public icon assets and auth endpoints bypass session check
        if (method == "GET" && (path == "/apple-touch-icon.png" || path == "/apple-touch-icon-precomposed.png")) {
          val iconBytes = getOrBuildAppleTouchIconPng()
          val extra =
            listOf(
              "Content-Type: image/png",
              "Content-Length: ${iconBytes.size}",
              "Cache-Control: public, max-age=86400",
              "Connection: close",
            )
          sendHeaderOnly(out, 200, "OK", extra)
          out.write(iconBytes)
          out.flush()
          finishMetric(200, iconBytes.size.toLong())
          return
        }

        if (method == "POST" && path == "/api/auth/login") {
          val bodyBytes = readExactBytes(input, contentLength.coerceAtMost(16 * 1024))
          val bodyParams = parseQuery(String(bodyBytes, Charsets.UTF_8))
          val candidate = bodyParams["pin"] ?: queryParams["pin"] ?: ""
          val auth = pinAuthenticator
          if (auth == null || !auth.isPinLockEnabled()) {
            val sent =
              sendUtf8Response(
                out,
                200,
                "OK",
                "application/json; charset=utf-8",
                """{"ok":true,"pinLockEnabled":false}""",
              )
            finishMetric(200, sent)
            return
          }
          val now = System.currentTimeMillis()
          val lockoutRemainingSec =
            synchronized(authLock) {
              if (now < pinLockoutUntilMs) ((pinLockoutUntilMs - now + 999L) / 1000L).toInt() else 0
            }
          if (lockoutRemainingSec > 0) {
            val sent =
              sendUtf8Response(
                out,
                429,
                "Too Many Requests",
                "application/json; charset=utf-8",
                """{"ok":false,"error":"Too many wrong PIN attempts. Wait ${lockoutRemainingSec}s.","authRequired":true,"retryAfterSec":$lockoutRemainingSec}""",
              )
            finishMetric(429, sent)
            return
          }
          val verifyRole = auth.verifyPinWithRole(candidate)
          if (verifyRole != null) {
            synchronized(authLock) {
              failedPinAttempts = 0
              pinLockoutUntilMs = 0L
            }
            val token =
              if (!resolvedDeviceId.isNullOrBlank()) {
                val devEpoch = onDeviceSessionEpochLookup?.invoke(resolvedDeviceId) ?: 1L
                auth.createSessionTokenForDevice(verifyRole, resolvedDeviceId, devEpoch)
              } else {
                auth.createSessionTokenForRole(verifyRole)
              }
            val roleOverride = onDeviceRoleOverrideLookup?.invoke(resolvedDeviceId)
            val uiRole =
              if (roleOverride == TrustedDeviceManager.ROLE_READONLY) "guest"
              else verifyRole
            val secureAttr = if (sslContext != null) "; Secure" else ""
            val sent =
              sendUtf8Response(
                out,
                200,
                "OK",
                "application/json; charset=utf-8",
                """{"ok":true,"pinLockEnabled":true,"role":"$uiRole"}""",
                listOf("Set-Cookie: $AUTH_COOKIE_NAME=$token; Path=/; HttpOnly; SameSite=Lax$secureAttr"),
              )
            finishMetric(200, sent)
          } else {
            val triggeredLockout =
              synchronized(authLock) {
                failedPinAttempts++
                if (failedPinAttempts >= MAX_PIN_ATTEMPTS) {
                  failedPinAttempts = 0
                  pinLockoutUntilMs = now + PIN_LOCKOUT_MS
                  true
                } else {
                  false
                }
              }
            val msg =
              if (triggeredLockout) {
                """{"ok":false,"error":"Incorrect PIN. Too many attempts — locked for 30s.","authRequired":true}"""
              } else {
                """{"ok":false,"error":"Incorrect PIN code.","authRequired":true}"""
              }
            val code = if (triggeredLockout) 429 else 401
            val statusText = if (triggeredLockout) "Too Many Requests" else "Unauthorized"
            val sent = sendUtf8Response(out, code, statusText, "application/json; charset=utf-8", msg)
            finishMetric(code, sent)
          }
          return
        }

        if (method == "POST" && path == "/api/auth/logout") {
          val devId = resolvedDeviceId
          if (!devId.isNullOrBlank()) {
            pinAuthenticator?.invalidateDeviceSession(devId)
          } else {
            pinAuthenticator?.invalidateSessions()
          }
          val secureAttr = if (sslContext != null) "; Secure" else ""
          val sent =
            sendUtf8Response(
              out,
              200,
              "OK",
              "application/json; charset=utf-8",
              """{"ok":true}""",
              listOf("Set-Cookie: $AUTH_COOKIE_NAME=; Path=/; Max-Age=0; HttpOnly; SameSite=Lax$secureAttr"),
            )
          finishMetric(200, sent)
          return
        }

        // Scoped temporary guest share links (/s/<token>...) bypass session cookie gate because
        // access is strictly limited by the unguessable token, expiry, and path containment.
        if ((method == "GET" || method == "HEAD") && (path == "/s" || path.startsWith("/s/"))) {
          val handler = onShareRequest
          if (handler != null) {
            val (code, sentBytes) = handler.invoke(method, path, queryParams, headers, out)
            finishMetric(code, sentBytes)
          } else {
            val sent = sendUtf8Response(out, 404, "Not Found", "text/plain; charset=utf-8", "Share link not supported")
            finishMetric(404, sent)
          }
          return
        }

        val authGuard = pinAuthenticator
        val baseRole: String =
          if (authGuard != null && authGuard.isPinLockEnabled()) {
            val sessionCookie = extractCookieValue(headers["cookie"], AUTH_COOKIE_NAME)
            val tokenRole = authGuard.getSessionRoleForDevice(sessionCookie, onDeviceSessionEpochLookup)
            if (tokenRole != null) {
              tokenRole
            } else if (authGuard.isPublicGuestReadOnlyEnabled()) {
              "guest"
            } else {
              when {
                method == "HEAD" -> {
                  sendHeaderOnly(out, 401, "Unauthorized", listOf("Connection: close"))
                  finishMetric(401, 0L)
                }
                method == "GET" && (path == "/" || path == "/whatsapp") -> {
                  val gateHtml = WebUiTemplate.buildPinGateHtml()
                  val sent = sendUtf8Response(out, 401, "Unauthorized", "text/html; charset=utf-8", gateHtml)
                  finishMetric(401, sent)
                }
                else -> {
                  val sent =
                    sendUtf8Response(
                      out,
                      401,
                      "Unauthorized",
                      "application/json; charset=utf-8",
                      """{"ok":false,"error":"PIN unlock required.","authRequired":true}""",
                    )
                  finishMetric(401, sent)
                }
              }
              return
            }
          } else {
            "admin"
          }

        val deviceRoleOverride = onDeviceRoleOverrideLookup?.invoke(resolvedDeviceId)
        val effectiveRole =
          when (deviceRoleOverride) {
            TrustedDeviceManager.ROLE_READONLY -> "guest"
            TrustedDeviceManager.ROLE_ADMIN -> if (baseRole == "admin" || baseRole == "guest") "admin" else baseRole
            else -> baseRole
          }

        if (effectiveRole == "guest") {
          val guestAllowed =
            when (method) {
              "GET", "HEAD" ->
                path == "/" ||
                  path == "/api/drives" ||
                  path == "/api/list" ||
                  path == "/api/search" ||
                  path == "/api/gallery" ||
                  path == "/api/stats" ||
                  path == "/api/telemetry" ||
                  path == "/api/subtitles" ||
                  path == "/api/text" ||
                  path == "/thumb" ||
                  path == "/preview" ||
                  path == "/stream" ||
                  path == "/download" ||
                  path == "/download-zip" ||
                  path == "/batch-zip" ||
                  path == "/api/batch-zip"
              "POST" -> path == "/batch-zip" || path == "/api/batch-zip"
              else -> false
            }
          if (!guestAllowed) {
            val errJson =
              if (deviceRoleOverride == TrustedDeviceManager.ROLE_READONLY) {
                """{"ok":false,"error":"This device is restricted to read-only access by host.","guestReadOnly":true}"""
              } else {
                """{"ok":false,"error":"Read-only guest access. Admin PIN required.","guestReadOnly":true}"""
              }
            val sent =
              sendUtf8Response(
                out,
                403,
                "Forbidden",
                "application/json; charset=utf-8",
                errJson,
              )
            finishMetric(403, sent)
            return
          }
        }

        if (!isProHost()) {
          val requiredFeature = requiredWebProFeature(path)
          if (requiredFeature != null) {
            if (method == "HEAD") {
              sendHeaderOnly(out, 403, "Forbidden", listOf("Connection: close"))
              finishMetric(403, 0L)
            } else {
              val sent =
                sendUtf8Response(
                  out,
                  403,
                  "Forbidden",
                  "application/json; charset=utf-8",
                  """{"ok":false,"error":"PRO_REQUIRED","feature":"${requiredFeature.name}","message":"Upgrade to LAN FileBox Pro on the host phone to unlock ${StorageOperations.escapeJson(requiredFeature.title)}."}""",
                )
              finishMetric(403, sent)
            }
            return
          }
        }

        when {
          method == "GET" && (path == "/" || path == "/whatsapp") -> {
            val reqPath = queryParams["path"] ?: "/"
            val html = onRootHtmlWithRole?.invoke(reqPath, effectiveRole) ?: onRootHtml(reqPath)
            val sent = sendUtf8Response(out, 200, "OK", "text/html; charset=utf-8", html)
            finishMetric(200, sent)
          }
          method == "GET" && path == "/api/drives" -> {
            val json =
              onDrivesJson?.invoke()
                ?: """{"ok":true,"defaultDrive":"internal","drives":[{"id":"internal","label":"Internal Storage","type":"INTERNAL","mountState":"mounted","isRemovable":false,"writable":${rootDir.canWrite()}}]}"""
            val sent = sendUtf8Response(out, 200, "OK", "application/json; charset=utf-8", json)
            finishMetric(200, sent)
          }
          method == "GET" && path == "/api/list" -> {
            val driveId = queryParams["drive"]?.trim().orEmpty().ifBlank { StorageVolumeRegistry.INTERNAL_ID }
            val reqPath = queryParams["path"] ?: "/"
            val q = queryParams["q"] ?: ""
            val dirsOnly = queryParams["dirsOnly"] == "1" || queryParams["dirsOnly"].equals("true", ignoreCase = true)
            val isDefaultInternal = driveId.equals(StorageVolumeRegistry.INTERNAL_ID, ignoreCase = true)
            if (isDefaultInternal && !dirsOnly) {
              if (resolveSafeForRoot(rootDir, reqPath) == null) {
                val sent = sendUtf8Response(
                  out,
                  403,
                  "Forbidden",
                  "application/json; charset=utf-8",
                  """{"ok":false,"drive":"${StorageOperations.escapeJson(driveId)}","path":"/","items":[],"error":"Path is outside allowed storage root."}""",
                )
                finishMetric(403, sent)
              } else {
                val json = onListJson(reqPath, q)
                val sent = sendUtf8Response(out, 200, "OK", "application/json; charset=utf-8", json)
                finishMetric(200, sent)
              }
            } else {
              val safJson =
                if (!isDefaultInternal) onDriveListJson?.invoke(driveId, reqPath, q, dirsOnly) else null
              if (safJson != null) {
                val sent = sendUtf8Response(out, 200, "OK", "application/json; charset=utf-8", safJson)
                finishMetric(200, sent)
              } else {
                val activeRoot = resolveDriveRoot(driveId)
                if (activeRoot == null) {
                  val sent = sendUtf8Response(
                    out,
                    404,
                    "Not Found",
                    "application/json; charset=utf-8",
                    """{"ok":false,"drive":"${StorageOperations.escapeJson(driveId)}","path":"/","items":[],"error":"Drive is not mounted or unavailable."}""",
                  )
                  finishMetric(404, sent)
                } else {
                  val targetDir = resolveSafeForRoot(activeRoot, reqPath)
                  if (targetDir == null) {
                    val sent = sendUtf8Response(
                      out,
                      403,
                      "Forbidden",
                      "application/json; charset=utf-8",
                      """{"ok":false,"drive":"${StorageOperations.escapeJson(driveId)}","path":"/","items":[],"error":"Path is outside allowed storage root."}""",
                    )
                    finishMetric(403, sent)
                  } else {
                    val json =
                      if (!targetDir.exists() || !targetDir.isDirectory) {
                        StorageOperations.listDirectoryPayloadJson(activeRoot, activeRoot, q, dirsOnly, driveId)
                      } else {
                        StorageOperations.listDirectoryPayloadJson(activeRoot, targetDir, q, dirsOnly, driveId)
                      }
                    val sent = sendUtf8Response(out, 200, "OK", "application/json; charset=utf-8", json)
                    finishMetric(200, sent)
                  }
                }
              }
            }
          }
          method == "GET" && path == "/api/search" -> {
            val driveId = queryParams["drive"]?.trim().orEmpty().ifBlank { StorageVolumeRegistry.INTERNAL_ID }
            val reqPath = queryParams["path"] ?: "/"
            val q = queryParams["q"] ?: ""
            val dirsOnly = queryParams["dirsOnly"] == "1" || queryParams["dirsOnly"].equals("true", ignoreCase = true)
            val isDefaultInternal = driveId.equals(StorageVolumeRegistry.INTERNAL_ID, ignoreCase = true)
            val safJson = if (!isDefaultInternal) onDriveSearchJson?.invoke(driveId, reqPath, q) else null
            if (safJson != null) {
              val sent = sendUtf8Response(out, 200, "OK", "application/json; charset=utf-8", safJson)
              finishMetric(200, sent)
            } else {
              val activeRoot = resolveDriveRoot(driveId)
              if (activeRoot == null) {
                val sent = sendUtf8Response(
                  out,
                  404,
                  "Not Found",
                  "application/json; charset=utf-8",
                  """{"ok":false,"drive":"${StorageOperations.escapeJson(driveId)}","path":"/","items":[],"error":"Drive is not mounted or unavailable."}""",
                )
                finishMetric(404, sent)
              } else {
                val targetDir = resolveSafeForRoot(activeRoot, reqPath)
                if (targetDir == null) {
                  val sent = sendUtf8Response(
                    out,
                    403,
                    "Forbidden",
                    "application/json; charset=utf-8",
                    """{"ok":false,"drive":"${StorageOperations.escapeJson(driveId)}","path":"/","items":[],"error":"Path is outside allowed storage root."}""",
                  )
                  finishMetric(403, sent)
                } else {
                  val json = StorageOperations.searchRecursivePayloadJson(activeRoot, targetDir, q, driveId, dirsOnly)
                  val sent = sendUtf8Response(out, 200, "OK", "application/json; charset=utf-8", json)
                  finishMetric(200, sent)
                }
              }
            }
          }
          method == "GET" && path == "/api/gallery" -> {
            val driveId = queryParams["drive"]?.trim().orEmpty().ifBlank { StorageVolumeRegistry.INTERNAL_ID }
            val kind = queryParams["kind"] ?: "all"
            val customJson = onGalleryJson?.invoke(driveId, kind)
            if (customJson != null) {
              val sent = sendUtf8Response(out, 200, "OK", "application/json; charset=utf-8", customJson)
              finishMetric(200, sent)
            } else {
              val activeRoot = resolveDriveRoot(driveId)
              if (activeRoot == null) {
                val sent = sendUtf8Response(
                  out,
                  404,
                  "Not Found",
                  "application/json; charset=utf-8",
                  """{"ok":false,"drive":"${StorageOperations.escapeJson(driveId)}","path":"/","items":[],"error":"Drive is not mounted."}""",
                )
                finishMetric(404, sent)
              } else {
                val json = StorageOperations.listGalleryPayloadJson(activeRoot, activeRoot, kind, driveId)
                val sent = sendUtf8Response(out, 200, "OK", "application/json; charset=utf-8", json)
                finishMetric(200, sent)
              }
            }
          }
          (method == "GET" || method == "POST") && (path == "/api/shares" || path.startsWith("/api/shares/")) -> {
            val bodyParams =
              if (method == "POST" && contentLength > 0L) {
                val bodyBytes = readExactBytes(input, contentLength.coerceAtMost(32 * 1024))
                parseBodyParams(String(bodyBytes, Charsets.UTF_8), headers["content-type"])
              } else {
                emptyMap()
              }
            val result = onShareApi?.invoke(method, path, queryParams, bodyParams)
            if (result != null) {
              val (code, json) = result
              val statusText = if (code in 200..299) "OK" else "Error"
              val sent = sendUtf8Response(out, code, statusText, "application/json; charset=utf-8", json)
              finishMetric(code, sent)
            } else {
              val sent = sendUtf8Response(out, 404, "Not Found", "application/json; charset=utf-8", """{"ok":false,"error":"Share links endpoint not configured"}""")
              finishMetric(404, sent)
            }
          }
          method == "GET" && (path == "/api/stats" || path == "/api/telemetry") -> {
            val driveId = queryParams["drive"]?.trim().orEmpty()
            val json =
              if (driveId.isNotEmpty() && !driveId.equals(StorageVolumeRegistry.INTERNAL_ID, ignoreCase = true) && onDriveStatsJson != null) {
                onDriveStatsJson.invoke(driveId)
              } else {
                onStatsJson()
              }
            val sent = sendUtf8Response(out, 200, "OK", "application/json; charset=utf-8", json)
            finishMetric(200, sent)
          }
          method == "GET" && path == "/api/diagnostics" -> {
            val json = onDiagnosticsJson?.invoke()
              ?: """{"ok":false,"error":"Diagnostics endpoint not configured"}"""
            val code = if (onDiagnosticsJson != null) 200 else 404
            val sent = sendUtf8Response(out, code, if (code == 200) "OK" else "Not Found", "application/json; charset=utf-8", json)
            finishMetric(code, sent)
          }
          (method == "GET" && path == "/api/info") || (method == "POST" && path == "/api/report") -> {
            val bodyParams =
              if (method == "POST" && contentLength > 0L) {
                val bodyBytes = readExactBytes(input, contentLength.coerceAtMost(32 * 1024))
                parseBodyParams(String(bodyBytes, Charsets.UTF_8), headers["content-type"])
              } else {
                emptyMap()
              }
            val result = onInfoApi?.invoke(method, path, queryParams, bodyParams)
            if (result != null) {
              val (code, json) = result
              val statusText = if (code in 200..299) "OK" else "Error"
              val sent = sendUtf8Response(out, code, statusText, "application/json; charset=utf-8", json)
              finishMetric(code, sent)
            } else {
              val sent = sendUtf8Response(out, 404, "Not Found", "application/json; charset=utf-8", """{"ok":false,"error":"Info endpoint not configured"}""")
              finishMetric(404, sent)
            }
          }
          method == "GET" && path.startsWith("/api/wa/media/") -> {
            val rel = path.removePrefix("/api/wa/media/")
            if (onWhatsAppMediaStream == null || rel.contains("..")) {
              val sent = sendUtf8Response(out, 404, "Not Found", "application/json; charset=utf-8", """{"error":{"code":"NOT_FOUND","message":"WhatsApp media unavailable."}}""")
              finishMetric(404, sent)
            } else {
              val baos = java.io.ByteArrayOutputStream()
              val (code, ctype) = onWhatsAppMediaStream.invoke(rel, baos)
              val bytes = baos.toByteArray()
              if (code in 200..299) {
                val safeType = ctype.substringBefore(";").ifBlank { "application/octet-stream" }
                val total = bytes.size
                val rangeHeader = headers["range"]
                val forceDownload = queryParams["download"] == "1" || queryParams["download"].equals("true", ignoreCase = true)
                val safeName = rel.substringAfterLast('/').replace(Regex("[^\\w.-]"), "_").ifBlank { "media" }
                val disp = if (forceDownload) "attachment; filename=\"$safeName\"" else "inline; filename=\"$safeName\""
                if (rangeHeader != null && rangeHeader.startsWith("bytes=", ignoreCase = true) && total > 0) {
                  val spec = rangeHeader.substring(6).split(",")[0].trim()
                  val parts = spec.split("-", limit = 2)
                  val startStr = parts.getOrNull(0)?.trim().orEmpty()
                  val endStr = parts.getOrNull(1)?.trim().orEmpty()
                  val start =
                    if (startStr.isEmpty()) {
                      val suffix = endStr.toIntOrNull() ?: -1
                      if (suffix <= 0) -1 else (total - suffix).coerceAtLeast(0)
                    } else {
                      startStr.toIntOrNull() ?: -1
                    }
                  val end =
                    if (startStr.isEmpty() || endStr.isEmpty()) {
                      total - 1
                    } else {
                      (endStr.toIntOrNull() ?: (total - 1)).coerceAtMost(total - 1)
                    }
                  if (start < 0 || start >= total || end < start) {
                    sendHeaderOnly(
                      out,
                      416,
                      "Range Not Satisfiable",
                      listOf(
                        "Content-Range: bytes */$total",
                        "Accept-Ranges: bytes",
                        "Connection: close",
                      ),
                    )
                    finishMetric(416, 0L)
                  } else {
                    val len = end - start + 1
                    sendHeaderOnly(
                      out,
                      206,
                      "Partial Content",
                      listOf(
                        "Content-Type: $safeType",
                        "Content-Length: $len",
                        "Content-Range: bytes $start-$end/$total",
                        "Accept-Ranges: bytes",
                        "Content-Disposition: $disp",
                        "Cache-Control: private, max-age=3600",
                        "X-Content-Type-Options: nosniff",
                        "Connection: close",
                      ),
                    )
                    out.write(bytes, start, len)
                    out.flush()
                    finishMetric(206, len.toLong())
                  }
                } else {
                  sendHeaderOnly(
                    out,
                    200,
                    "OK",
                    listOf(
                      "Content-Type: $safeType",
                      "Content-Length: $total",
                      "Accept-Ranges: bytes",
                      "Content-Disposition: $disp",
                      "Cache-Control: private, max-age=3600",
                      "X-Content-Type-Options: nosniff",
                      "Connection: close",
                    ),
                  )
                  out.write(bytes)
                  out.flush()
                  finishMetric(200, total.toLong())
                }
              } else {
                val sent = sendUtf8Response(out, code, "Error", "application/json; charset=utf-8", """{"error":{"code":"MEDIA_ERROR","message":"Could not fetch WhatsApp media."}}""")
                finishMetric(code, sent)
              }
            }
          }
          (method == "GET" || method == "POST" || method == "DELETE") && path.startsWith("/api/wa/") -> {
            val maxWaBodyBytes = 28L * 1024L * 1024L
            if (method == "POST" && contentLength > maxWaBodyBytes) {
              val sent =
                sendUtf8Response(
                  out,
                  413,
                  "Payload Too Large",
                  "application/json; charset=utf-8",
                  """{"error":{"code":"BODY_TOO_LARGE","message":"Request body is too large (max 28 MB)."}}""",
                )
              finishMetric(413, sent)
            } else {
              val rawBody =
                if (method == "POST" && contentLength > 0L) {
                  String(readExactBytes(input, contentLength), Charsets.UTF_8)
                } else {
                  ""
                }
              val result = onWhatsAppApi?.invoke(method, path, queryParams, rawBody)
              if (result != null) {
                val (rawCode, json) = result
                val code = if (rawCode == 401) 502 else rawCode
                val statusText =
                  when {
                    code in 200..299 -> "OK"
                    code == 502 -> "Bad Gateway"
                    else -> "Error"
                  }
                val sent = sendUtf8Response(out, code, statusText, "application/json; charset=utf-8", json)
                finishMetric(code, sent)
              } else {
                val sent = sendUtf8Response(out, 404, "Not Found", "application/json; charset=utf-8", """{"error":{"code":"NOT_FOUND","message":"WhatsApp proxy not configured."}}""")
                finishMetric(404, sent)
              }
            }
          }
          method == "GET" && path == "/api/subtitles" -> {
            val driveId = queryParams["drive"]?.trim().orEmpty().ifBlank { StorageVolumeRegistry.INTERNAL_ID }
            val activeRoot = resolveDriveRoot(driveId)
            val fileParam = queryParams["path"] ?: ""
            val targetFile = activeRoot?.let { resolveSafeForRoot(it, fileParam) }
            if (activeRoot == null) {
              val sent = sendUtf8Response(out, 404, "Not Found", "application/json; charset=utf-8", """{"ok":false,"error":"Drive not mounted","autoMatch":"","autoMatchName":"","candidates":[]}""")
              finishMetric(404, sent)
            } else if (targetFile == null) {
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
              val json = StorageOperations.findSubtitlesPayloadJson(activeRoot, targetFile)
              val sent = sendUtf8Response(out, 200, "OK", "application/json; charset=utf-8", json)
              finishMetric(200, sent)
            }
          }
          method == "GET" && path == "/thumb" -> {
            val driveId = queryParams["drive"]?.trim().orEmpty().ifBlank { StorageVolumeRegistry.INTERNAL_ID }
            val activeRoot = resolveDriveRoot(driveId)
            val fileParam = queryParams["path"] ?: ""
            val targetFile = activeRoot?.let { resolveSafeForRoot(it, fileParam) }
            if (targetFile == null || !targetFile.exists() || !targetFile.isFile) {
              val sent = sendUtf8Response(out, 404, "Not Found", "text/plain; charset=utf-8", "Not found")
              finishMetric(404, sent)
              return
            }
            val thumbBytes =
              if (driveId.equals(StorageVolumeRegistry.INTERNAL_ID, ignoreCase = true) || onDriveThumbnailGet == null) {
                onThumbnailGet?.invoke(fileParam)
              } else {
                onDriveThumbnailGet.invoke(driveId, fileParam)
              }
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
            val driveId = queryParams["drive"]?.trim().orEmpty().ifBlank { StorageVolumeRegistry.INTERNAL_ID }
            val fileParam = queryParams["path"] ?: ""
            val forceDownload = (path == "/download")
            val rangeHeader = headers["range"]
            val ifRangeHeader = headers["if-range"]
            val safStreamResult =
              if (!driveId.equals(StorageVolumeRegistry.INTERNAL_ID, ignoreCase = true)) {
                onDriveFileStream?.invoke(driveId, fileParam, rangeHeader, forceDownload, out)
              } else {
                null
              }
            if (safStreamResult != null) {
              finishMetric(safStreamResult.first, safStreamResult.second)
              return
            }
            val activeRoot = resolveDriveRoot(driveId)
            val targetFile = activeRoot?.let { resolveSafeForRoot(it, fileParam) }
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
            val (code, sent) =
              streamFileWithRange(
                out = out,
                file = targetFile,
                rangeHeader = rangeHeader,
                ifRangeHeader = ifRangeHeader,
                forceDownload = forceDownload,
                clientIp = remoteIp ?: "",
              )
            finishMetric(code, sent)
          }
          method == "GET" && path == "/download-zip" -> {
            val driveId = queryParams["drive"]?.trim().orEmpty().ifBlank { StorageVolumeRegistry.INTERNAL_ID }
            val dirParam = queryParams["path"] ?: "/"
            val activeRoot = resolveDriveRoot(driveId)
            val targetDir = activeRoot?.let { resolveSafeForRoot(it, dirParam) }
            if (activeRoot == null || targetDir == null || !targetDir.exists() || !targetDir.isDirectory) {
              if (!driveId.equals(StorageVolumeRegistry.INTERNAL_ID, ignoreCase = true) && onDriveZipStream != null) {
                val segName = dirParam.trim().trim('/').substringAfterLast('/').ifBlank { "LANFileBox_${driveId}" }
                val safeZipName = segName.replace("\"", "_") + ".zip"
                val extraHeaders =
                  listOf(
                    "Content-Type: application/zip",
                    "Content-Disposition: attachment; filename=\"$safeZipName\"",
                    "Cache-Control: no-store",
                    "Connection: close",
                  )
                sendHeaderOnly(out, 200, "OK", extraHeaders)
                val countingOut = CountingOutputStream(out)
                val ok = onDriveZipStream.invoke(driveId, dirParam, countingOut)
                out.flush()
                finishMetric(if (ok) 200 else 404, countingOut.bytesWritten)
                return
              }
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
              if (targetDir.canonicalFile == activeRoot.canonicalFile) "LANFileBox_${driveId}"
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
          (method == "POST" || method == "GET") && (path == "/batch-zip" || path == "/api/batch-zip") -> {
            val bodyStr =
              if (method == "POST" && contentLength > 0L) {
                val bodyBytes = readExactBytes(input, contentLength.coerceAtMost(2 * 1024 * 1024))
                String(bodyBytes, Charsets.UTF_8)
              } else {
                ""
              }
            val bodyParams = parseBodyParams(bodyStr, headers["content-type"])
            val driveId = (bodyParams["drive"] ?: queryParams["drive"]).orEmpty().trim().ifBlank { StorageVolumeRegistry.INTERNAL_ID }
            val activeRoot = resolveDriveRoot(driveId)
            val selectedPaths = extractBatchPaths(rawQuery, bodyStr)
            if (selectedPaths.isEmpty()) {
              val sent =
                sendUtf8Response(
                  out,
                  400,
                  "Bad Request",
                  "application/json; charset=utf-8",
                  """{"ok":false,"error":"No items selected for ZIP download"}""",
                )
              finishMetric(400, sent)
              return
            }
            if (activeRoot == null) {
              if (!driveId.equals(StorageVolumeRegistry.INTERNAL_ID, ignoreCase = true) && onDriveBatchZipStream != null) {
                val extraHeaders =
                  listOf(
                    "Content-Type: application/zip",
                    "Content-Disposition: attachment; filename=\"LANFileBox_Selected.zip\"",
                    "Cache-Control: no-store",
                    "Connection: close",
                  )
                sendHeaderOnly(out, 200, "OK", extraHeaders)
                val countingOut = CountingOutputStream(out)
                val ok = onDriveBatchZipStream.invoke(driveId, selectedPaths, countingOut)
                out.flush()
                finishMetric(if (ok) 200 else 404, countingOut.bytesWritten)
                return
              }
              val sent = sendUtf8Response(out, 404, "Not Found", "application/json; charset=utf-8", """{"ok":false,"error":"Drive not mounted"}""")
              finishMetric(404, sent)
              return
            }
            val extraHeaders =
              listOf(
                "Content-Type: application/zip",
                "Content-Disposition: attachment; filename=\"LANFileBox_Selected.zip\"",
                "Cache-Control: no-store",
                "Connection: close",
              )
            sendHeaderOnly(out, 200, "OK", extraHeaders)
            val countingOut = CountingOutputStream(out)
            StorageOperations.streamBatchZip(
              rootDir = activeRoot,
              resolveSafe = { p -> resolveSafeForRoot(activeRoot, p) },
              paths = selectedPaths,
              out = countingOut,
            )
            out.flush()
            finishMetric(200, countingOut.bytesWritten)
          }
          method == "POST" && path == "/api/batch-delete" -> {
            val bodyBytes = readExactBytes(input, contentLength.coerceAtMost(2 * 1024 * 1024))
            val bodyStr = String(bodyBytes, Charsets.UTF_8)
            val bodyParams = parseBodyParams(bodyStr, headers["content-type"])
            val driveId = (bodyParams["drive"] ?: queryParams["drive"]).orEmpty().trim().ifBlank { StorageVolumeRegistry.INTERNAL_ID }
            val selectedPaths = extractBatchPaths(rawQuery, bodyStr)
            val (code, msg) =
              when {
                !driveId.equals(StorageVolumeRegistry.INTERNAL_ID, ignoreCase = true) ->
                  onDriveBatchDeletePost?.invoke(driveId, selectedPaths)
                onInternalBatchDeletePost != null ->
                  onInternalBatchDeletePost.invoke(selectedPaths)
                else -> null
              } ?: run {
                val activeRoot = resolveDriveRoot(driveId)
                if (activeRoot == null) {
                  404 to """{"ok":false,"error":"Drive not mounted","deleted":0,"failed":${selectedPaths.size}}"""
                } else {
                  StorageOperations.batchDelete(
                    rootDir = activeRoot,
                    resolveSafe = { p -> resolveSafeForRoot(activeRoot, p) },
                    paths = selectedPaths,
                  )
                }
              }
            val statusText = if (code in 200..299) "OK" else "Error"
            val sent = sendUtf8Response(out, code, statusText, "application/json; charset=utf-8", msg)
            finishMetric(code, sent)
          }
          method == "POST" && (path == "/api/move" || path == "/api/copy") -> {
            val isCopy = path == "/api/copy"
            val countKey = if (isCopy) "copied" else "moved"
            val bodyBytes = readExactBytes(input, contentLength.coerceAtMost(2 * 1024 * 1024))
            val bodyStr = String(bodyBytes, Charsets.UTF_8)
            val bodyParams = parseBodyParams(bodyStr, headers["content-type"])
            val srcDrive =
              (bodyParams["sourceDrive"] ?: bodyParams["drive"] ?: queryParams["sourceDrive"] ?: queryParams["drive"])
                .orEmpty()
                .trim()
                .ifBlank { StorageVolumeRegistry.INTERNAL_ID }
            val dstDrive =
              (bodyParams["destDrive"] ?: queryParams["destDrive"] ?: srcDrive)
                .trim()
                .ifBlank { srcDrive }
            val destDirRel =
              (bodyParams["destDir"] ?: bodyParams["dest"] ?: queryParams["destDir"] ?: queryParams["dest"])
                .orEmpty()
                .trim()
                .ifBlank { "/" }
            val selectedPaths = extractBatchPaths(rawQuery, bodyStr)
            val customHandler = if (isCopy) onCopyPost else onMovePost
            val (code, msg) =
              if (customHandler != null) {
                customHandler.invoke(srcDrive, dstDrive, destDirRel, selectedPaths)
              } else {
                val srcRoot = resolveDriveRoot(srcDrive)
                val dstRoot = resolveDriveRoot(dstDrive)
                if (srcRoot == null || dstRoot == null) {
                  404 to """{"ok":false,"error":"One or both storage drives are not mounted.","$countKey":0,"failed":${selectedPaths.size},"items":[]}"""
                } else if (isCopy) {
                  StorageOperations.copyTargets(
                    sourceRootDir = srcRoot,
                    destRootDir = dstRoot,
                    resolveSourceSafe = { p -> resolveSafeForRoot(srcRoot, p) },
                    destDir = resolveSafeForRoot(dstRoot, destDirRel),
                    paths = selectedPaths,
                    sourceDriveId = srcDrive,
                    destDriveId = dstDrive,
                  )
                } else {
                  StorageOperations.moveTargets(
                    sourceRootDir = srcRoot,
                    destRootDir = dstRoot,
                    resolveSourceSafe = { p -> resolveSafeForRoot(srcRoot, p) },
                    destDir = resolveSafeForRoot(dstRoot, destDirRel),
                    paths = selectedPaths,
                    sourceDriveId = srcDrive,
                    destDriveId = dstDrive,
                  )
                }
              }
            val statusText = if (code in 200..299) "OK" else "Error"
            val sent = sendUtf8Response(out, code, statusText, "application/json; charset=utf-8", msg)
            finishMetric(code, sent)
          }
          method == "POST" && path == "/api/delete" -> {
            val bodyBytes = readExactBytes(input, contentLength.coerceAtMost(1024 * 1024))
            val bodyParams = parseBodyParams(String(bodyBytes, Charsets.UTF_8), headers["content-type"])
            val driveId = (bodyParams["drive"] ?: queryParams["drive"]).orEmpty().trim().ifBlank { StorageVolumeRegistry.INTERNAL_ID }
            val targetRel = bodyParams["path"] ?: queryParams["path"] ?: ""
            val (code, msg) =
              if (driveId.equals(StorageVolumeRegistry.INTERNAL_ID, ignoreCase = true)) {
                onDeletePost(targetRel)
              } else {
                onDriveDeletePost?.invoke(driveId, targetRel)
                  ?: run {
                    val activeRoot = resolveDriveRoot(driveId)
                    if (activeRoot == null) 404 to """{"ok":false,"error":"Drive not mounted"}"""
                    else StorageOperations.deleteTarget(activeRoot, resolveSafeForRoot(activeRoot, targetRel))
                  }
              }
            val statusText = if (code in 200..299) "OK" else "Error"
            val sent = sendUtf8Response(out, code, statusText, "application/json; charset=utf-8", msg)
            finishMetric(code, sent)
          }
          method == "POST" && path == "/api/mkdir" -> {
            val bodyBytes = readExactBytes(input, contentLength.coerceAtMost(64 * 1024))
            val bodyParams = parseBodyParams(String(bodyBytes, Charsets.UTF_8), headers["content-type"])
            val driveId = (bodyParams["drive"] ?: queryParams["drive"]).orEmpty().trim().ifBlank { StorageVolumeRegistry.INTERNAL_ID }
            val parentRel = bodyParams["path"] ?: queryParams["path"] ?: "/"
            val folderName = bodyParams["name"] ?: queryParams["name"] ?: ""
            val (code, msg) =
              (if (!driveId.equals(StorageVolumeRegistry.INTERNAL_ID, ignoreCase = true)) {
                onDriveMkdirPost?.invoke(driveId, parentRel, folderName)
              } else null) ?: run {
                val activeRoot = resolveDriveRoot(driveId)
                if (activeRoot == null) 404 to """{"ok":false,"error":"Drive not mounted"}"""
                else StorageOperations.createFolder(activeRoot, resolveSafeForRoot(activeRoot, parentRel), folderName)
              }
            val statusText = if (code in 200..299) "OK" else "Error"
            val sent = sendUtf8Response(out, code, statusText, "application/json; charset=utf-8", msg)
            finishMetric(code, sent)
          }
          method == "POST" && path == "/api/rename" -> {
            val bodyBytes = readExactBytes(input, contentLength.coerceAtMost(64 * 1024))
            val bodyParams = parseBodyParams(String(bodyBytes, Charsets.UTF_8), headers["content-type"])
            val driveId = (bodyParams["drive"] ?: queryParams["drive"]).orEmpty().trim().ifBlank { StorageVolumeRegistry.INTERNAL_ID }
            val targetRel = bodyParams["path"] ?: queryParams["path"] ?: ""
            val newName = bodyParams["newName"] ?: queryParams["newName"] ?: ""
            val (code, msg) =
              (if (!driveId.equals(StorageVolumeRegistry.INTERNAL_ID, ignoreCase = true)) {
                onDriveRenamePost?.invoke(driveId, targetRel, newName)
              } else null) ?: run {
                val activeRoot = resolveDriveRoot(driveId)
                if (activeRoot == null) 404 to """{"ok":false,"error":"Drive not mounted"}"""
                else StorageOperations.renameTarget(activeRoot, resolveSafeForRoot(activeRoot, targetRel), newName)
              }
            val statusText = if (code in 200..299) "OK" else "Error"
            val sent = sendUtf8Response(out, code, statusText, "application/json; charset=utf-8", msg)
            finishMetric(code, sent)
          }
          method == "GET" && path == "/api/text" -> {
            val driveId = queryParams["drive"]?.trim().orEmpty().ifBlank { StorageVolumeRegistry.INTERNAL_ID }
            val targetRel = queryParams["path"].orEmpty()
            val activeRoot = resolveDriveRoot(driveId)
            val (code, json) =
              if (activeRoot == null) {
                404 to """{"ok":false,"error":"Drive not mounted."}"""
              } else {
                StorageOperations.readTextFile(activeRoot, resolveSafeForRoot(activeRoot, targetRel))
              }
            val statusText = if (code in 200..299) "OK" else "Error"
            val sent = sendUtf8Response(out, code, statusText, "application/json; charset=utf-8", json)
            finishMetric(code, sent)
          }
          method == "POST" && path == "/api/text" -> {
            val maxBodyBytes = 3 * 1024 * 1024
            if (contentLength > maxBodyBytes.toLong()) {
              val sent = sendUtf8Response(
                out,
                413,
                "Payload Too Large",
                "application/json; charset=utf-8",
                """{"ok":false,"error":"File content exceeds the 2 MB browser editor limit."}""",
              )
              finishMetric(413, sent)
            } else {
              val bodyBytes = readExactBytes(input, contentLength.coerceAtMost(maxBodyBytes.toLong()))
              val bodyParams = parseBodyParams(String(bodyBytes, Charsets.UTF_8), headers["content-type"])
              val driveId = (bodyParams["drive"] ?: queryParams["drive"]).orEmpty().trim().ifBlank { StorageVolumeRegistry.INTERNAL_ID }
              val targetRel = bodyParams["path"] ?: queryParams["path"] ?: "/"
              val rawName = bodyParams["name"] ?: queryParams["name"] ?: ""
              val content = bodyParams["content"] ?: ""
              val mode = (bodyParams["mode"] ?: queryParams["mode"] ?: "save").trim().lowercase(Locale.ROOT)
              val createOnly = mode == "create"
              val activeRoot = resolveDriveRoot(driveId)
              val (code, json) =
                if (activeRoot == null) {
                  404 to """{"ok":false,"error":"Drive not mounted."}"""
                } else if (createOnly || rawName.isNotBlank()) {
                  val parentDir = resolveSafeForRoot(activeRoot, targetRel)
                  StorageOperations.writeTextFile(
                    rootDir = activeRoot,
                    parentDir = parentDir,
                    fileName = rawName,
                    content = content,
                    createOnly = createOnly,
                  )
                } else {
                  val targetFile = resolveSafeForRoot(activeRoot, targetRel)
                  val parentDir = targetFile?.parentFile
                  val fileName = targetFile?.name.orEmpty()
                  if (targetFile == null || parentDir == null || fileName.isBlank()) {
                    403 to """{"ok":false,"error":"Path outside allowed root directory."}"""
                  } else if (targetFile.isDirectory) {
                    400 to """{"ok":false,"error":"Target path is a folder, not a file."}"""
                  } else {
                    StorageOperations.writeTextFile(
                      rootDir = activeRoot,
                      parentDir = parentDir,
                      fileName = fileName,
                      content = content,
                      createOnly = false,
                    )
                  }
                }
              val statusText = if (code in 200..299) "OK" else "Error"
              val sent = sendUtf8Response(out, code, statusText, "application/json; charset=utf-8", json)
              finishMetric(code, sent)
            }
          }
          method == "POST" && path == "/api/upload" -> {
            val driveId = queryParams["drive"]?.trim().orEmpty().ifBlank { StorageVolumeRegistry.INTERNAL_ID }
            val targetRel = queryParams["path"] ?: "/"
            val cType = headers["content-type"] ?: ""
            val (code, msg) =
              if (driveId.equals(StorageVolumeRegistry.INTERNAL_ID, ignoreCase = true) || onDriveUploadPost == null) {
                onUploadPost(targetRel, input, cType, contentLength)
              } else {
                onDriveUploadPost.invoke(driveId, targetRel, input, cType, contentLength)
              }
            if (code in 200..299) {
              val labelName = queryParams["name"]?.takeIf { it.isNotBlank() } ?: targetRel.trim('/').ifBlank { "upload" }
              onDeviceTransferCompleted?.invoke(currentRequestDeviceId.get(), remoteIp, "upload", labelName, contentLength.coerceAtLeast(0L))
            }
            val statusText = if (code in 200..299) "OK" else "Error"
            val sent = sendUtf8Response(out, code, statusText, "application/json; charset=utf-8", msg)
            finishMetric(code, sent)
          }
          (method == "GET" || method == "POST" || method == "PUT") &&
            (path == "/api/transfers" || path.startsWith("/api/transfers/")) -> {
            val isRawChunk = path == "/api/transfers/chunk" && (method == "PUT" || method == "POST")
            val bodyParams =
              if (!isRawChunk && method == "POST" && contentLength > 0L) {
                val bodyBytes = readExactBytes(input, contentLength.coerceAtMost(128 * 1024))
                parseBodyParams(String(bodyBytes, Charsets.UTF_8), headers["content-type"])
              } else {
                emptyMap()
              }
            val result =
              onTransfersApi?.invoke(
                method,
                path,
                queryParams,
                bodyParams,
                if (isRawChunk) input else null,
                contentLength,
                remoteIp,
              )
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
                  """{"ok":false,"error":"Resumable transfers API not configured"}""",
                )
              finishMetric(404, sent)
            }
          }
          (method == "GET" || method == "POST") && (path == "/api/trash" || path.startsWith("/api/trash/")) -> {
            val bodyParams =
              if (method == "POST" && contentLength > 0L) {
                val bodyBytes = readExactBytes(input, contentLength.coerceAtMost(128 * 1024))
                parseBodyParams(String(bodyBytes, Charsets.UTF_8), headers["content-type"])
              } else {
                emptyMap()
              }
            val result = onTrashApi?.invoke(method, path, queryParams, bodyParams)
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
                  """{"ok":false,"error":"Recycle Bin API not configured"}""",
                )
              finishMetric(404, sent)
            }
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
          (method == "GET" || method == "POST") &&
            (path == "/api/notifications" || path.startsWith("/api/notifications/")) -> {
            val bodyParams =
              if (method == "POST" && contentLength > 0L) {
                val bodyBytes = readExactBytes(input, contentLength.coerceAtMost(64 * 1024))
                parseBodyParams(String(bodyBytes, Charsets.UTF_8), headers["content-type"])
              } else {
                emptyMap()
              }
            val result = onNotificationsApi?.invoke(method, path, queryParams, bodyParams)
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
                  """{"ok":false,"error":"Notifications endpoint not configured"}""",
                )
              finishMetric(404, sent)
            }
          }
          (method == "GET" || method == "POST") && path.startsWith("/api/sms/") -> {
            val bodyParams =
              if (method == "POST" && contentLength > 0L) {
                val bodyBytes = readExactBytes(input, contentLength.coerceAtMost(64 * 1024))
                parseQuery(String(bodyBytes, Charsets.UTF_8))
              } else {
                emptyMap()
              }
            val result = onSmsApi?.invoke(method, path, queryParams, bodyParams)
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
                  """{"ok":false,"error":"SMS endpoint not configured"}""",
                )
              finishMetric(404, sent)
            }
          }
          (method == "GET" || method == "POST") && path.startsWith("/api/display/") -> {
            val bodyParams =
              if (method == "POST" && contentLength > 0L) {
                val bodyBytes = readExactBytes(input, contentLength.coerceAtMost(32 * 1024))
                parseQuery(String(bodyBytes, Charsets.UTF_8))
              } else {
                emptyMap()
              }
            val result = onDisplayApi?.invoke(method, path, queryParams, bodyParams)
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
                  """{"ok":false,"error":"Display endpoint not configured"}""",
                )
              finishMetric(404, sent)
            }
          }
          (method == "GET" || method == "POST") && (path == "/api/apps" || path.startsWith("/api/apps/")) -> {
            val bodyParams =
              if (method == "POST" && contentLength > 0L) {
                val bodyBytes = readExactBytes(input, contentLength.coerceAtMost(32 * 1024))
                parseBodyParams(String(bodyBytes, Charsets.UTF_8), headers["content-type"])
              } else {
                emptyMap()
              }
            val result = onAppsApi?.invoke(method, path, queryParams, bodyParams)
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
                  """{"ok":false,"error":"Apps endpoint not configured"}""",
                )
              finishMetric(404, sent)
            }
          }
          (method == "GET" || method == "POST") &&
            (path == "/api/clipboard" || path.startsWith("/api/controls/")) -> {
            val bodyParams =
              if (method == "POST" && contentLength > 0L) {
                val bodyBytes = readExactBytes(input, contentLength.coerceAtMost(64 * 1024))
                parseBodyParams(String(bodyBytes, Charsets.UTF_8), headers["content-type"])
              } else {
                emptyMap()
              }
            val result =
              when {
                path == "/api/clipboard" || path == "/api/controls/clipboard" ->
                  onHostApi?.invoke(method, "/api/host/clipboard", queryParams, bodyParams)
                path == "/api/controls/torch" ->
                  onHostApi?.invoke(method, "/api/host/torch", queryParams, bodyParams)
                path == "/api/controls/volume" ->
                  onHostApi?.invoke(method, "/api/host/volumes", queryParams, bodyParams)
                path == "/api/controls/media" -> {
                  val mediaAction = (bodyParams["action"] ?: queryParams["action"] ?: "toggle").trim().lowercase()
                  val mappedPath =
                    when (mediaAction) {
                      "play" -> "/api/audio/play"
                      "pause" -> "/api/audio/pause"
                      "resume" -> "/api/audio/resume"
                      "next" -> "/api/audio/next"
                      "prev", "previous" -> "/api/audio/prev"
                      "stop" -> "/api/audio/stop"
                      else -> "/api/audio/toggle"
                    }
                  onAudioApi?.invoke("POST", mappedPath, queryParams, bodyParams)
                }
                else -> 404 to """{"ok":false,"error":"Unknown controls endpoint"}"""
              }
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
                  """{"ok":false,"error":"Controls endpoint not configured"}""",
                )
              finishMetric(404, sent)
            }
          }
          (method == "GET" || method == "POST") && path.startsWith("/api/accessibility/") -> {
            val bodyParams =
              if (method == "POST" && contentLength > 0L) {
                val bodyBytes = readExactBytes(input, contentLength.coerceAtMost(32 * 1024))
                parseBodyParams(String(bodyBytes, Charsets.UTF_8), headers["content-type"])
              } else {
                emptyMap()
              }
            val result = onAccessibilityApi?.invoke(method, path, queryParams, bodyParams)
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
                  """{"ok":false,"capabilityTier":"ELEVATED_OPTIONAL","reason":"Accessibility endpoint not configured"}""",
                )
              finishMetric(404, sent)
            }
          }
          (method == "GET" || method == "POST") && path.startsWith("/api/ai/") -> {
            val bodyParams =
              if (method == "POST" && contentLength > 0L) {
                val bodyBytes = readExactBytes(input, contentLength.coerceAtMost(64 * 1024))
                parseBodyParams(String(bodyBytes, Charsets.UTF_8), headers["content-type"])
              } else {
                emptyMap()
              }
            val result = onAiApi?.invoke(method, path, queryParams, bodyParams)
            if (result != null) {
              val (code, json) = result
              val statusText = if (code in 200..299) "OK" else "Error"
              val sent = sendUtf8Response(out, code, statusText, "application/json; charset=utf-8", json)
              finishMetric(code, sent)
            } else {
              val sent =
                sendUtf8Response(
                  out,
                  403,
                  "Forbidden",
                  "application/json; charset=utf-8",
                  """{"ok":false,"reason":"Gemini AI is disabled in host settings"}""",
                )
              finishMetric(403, sent)
            }
          }
          method == "GET" && path == "/api/location" -> {
            val result = onLocationApi?.invoke(method, path, queryParams, emptyMap())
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
                  """{"ok":false,"error":"Location endpoint not configured"}""",
                )
              finishMetric(404, sent)
            }
          }
          (method == "GET" || method == "POST") && path.startsWith("/api/admin/") -> {
            val bodyParams =
              if (method == "POST" && contentLength > 0L) {
                val bodyBytes = readExactBytes(input, contentLength.coerceAtMost(32 * 1024))
                parseQuery(String(bodyBytes, Charsets.UTF_8))
              } else {
                emptyMap()
              }
            val result = onAdminApi?.invoke(method, path, queryParams, bodyParams)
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
                  """{"ok":false,"error":"Admin endpoint not configured"}""",
                )
              finishMetric(404, sent)
            }
          }
          (method == "GET" || method == "POST") &&
            (path == "/api/games/chess" || path.startsWith("/api/games/chess/")) -> {
            val bodyParams =
              if (method == "POST" && contentLength > 0L) {
                val bodyBytes = readExactBytes(input, contentLength.coerceAtMost(32 * 1024))
                parseBodyParams(String(bodyBytes, Charsets.UTF_8), headers["content-type"])
              } else {
                emptyMap()
              }
            val (code, json) = chessManager.handleApi(method, path, queryParams, bodyParams)
            val statusText = if (code in 200..299) "OK" else "Error"
            val sent = sendUtf8Response(out, code, statusText, "application/json; charset=utf-8", json)
            finishMetric(code, sent)
          }
          method == "HEAD" && path.startsWith("/api/wa/media/") -> {
            val rel = path.removePrefix("/api/wa/media/")
            if (onWhatsAppMediaStream == null || rel.contains("..")) {
              sendHeaderOnly(out, 404, "Not Found", listOf("Connection: close"))
              finishMetric(404, 0L)
            } else {
              val baos = java.io.ByteArrayOutputStream()
              val (code, ctype) = onWhatsAppMediaStream.invoke(rel, baos)
              if (code in 200..299) {
                val safeType = ctype.substringBefore(";").ifBlank { "application/octet-stream" }
                val total = baos.size()
                sendHeaderOnly(
                  out,
                  200,
                  "OK",
                  listOf(
                    "Content-Type: $safeType",
                    "Content-Length: $total",
                    "Accept-Ranges: bytes",
                    "X-Content-Type-Options: nosniff",
                    "Connection: close",
                  ),
                )
                finishMetric(200, 0L)
              } else {
                sendHeaderOnly(out, code, "Error", listOf("Connection: close"))
                finishMetric(code, 0L)
              }
            }
          }
          method == "HEAD" && (path == "/preview" || path == "/stream" || path == "/download") -> {
            val driveId = queryParams["drive"]?.trim().orEmpty().ifBlank { StorageVolumeRegistry.INTERNAL_ID }
            val fileParam = queryParams["path"] ?: ""
            val safMeta =
              if (!driveId.equals(StorageVolumeRegistry.INTERNAL_ID, ignoreCase = true)) {
                onDriveFileMeta?.invoke(driveId, fileParam)
              } else {
                null
              }
            if (safMeta != null) {
              val (mime, length) = safMeta
              sendHeaderOnly(
                out,
                200,
                "OK",
                listOf(
                  "Content-Type: $mime",
                  "Content-Length: $length",
                  "Accept-Ranges: bytes",
                  "Connection: close",
                ),
              )
              finishMetric(200, 0L)
              return
            }
            val activeRoot = resolveDriveRoot(driveId)
            val targetFile = activeRoot?.let { resolveSafeForRoot(it, fileParam) }
            if (targetFile == null || !targetFile.exists() || !targetFile.isFile) {
              sendHeaderOnly(out, 404, "Not Found", emptyList())
              finishMetric(404, 0L)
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
            finishMetric(200, 0L)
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
    } catch (_: SocketTimeoutException) {
      val timedOut = timedOutConnectionsCount.incrementAndGet()
      onConnectionEvent?.invoke(rejectedConnectionsCount.get(), timedOut)
    } catch (_: IOException) {
      // Client (such as iPad 2 Safari) often closes/aborts media sockets mid-stream when scrubbing or closing player
    } finally {
      pendingDeviceSetCookie.remove()
      currentRequestDeviceId.remove()
      releaseConnectionSlot()
    }
  }

  private fun requiredWebProFeature(path: String): ProFeature? {
    return when {
      path == "/preview" ||
        path == "/stream" ||
        path == "/download" ||
        path == "/download-zip" ||
        path == "/batch-zip" ||
        path == "/api/batch-zip" ||
        path == "/thumb" ||
        path == "/api/subtitles" ||
        path == "/upload" ||
        path == "/api/upload" ||
        path == "/api/delete" ||
        path == "/api/batch-delete" ||
        path == "/api/mkdir" ||
        path == "/api/rename" ||
        path == "/api/text" ||
        path == "/api/move" ||
        path == "/api/copy" ||
        path == "/api/trash" ||
        path.startsWith("/api/trash/") ||
        path == "/api/transfers" ||
        path.startsWith("/api/transfers/") -> ProFeature.FILE_VIEWER

      path.startsWith("/api/audio/") -> ProFeature.MUSIC_PLAYER
      path.startsWith("/api/wa/") -> ProFeature.WHATSAPP_TOOLS
      path.startsWith("/api/ai/") -> ProFeature.GEMINI_ASSISTANT
      path == "/api/diagnostics" -> ProFeature.DIAGNOSTICS_EXPORT

      path.startsWith("/api/phone/") ||
        path.startsWith("/api/sms/") ||
        path.startsWith("/api/bt/") ||
        path == "/api/notifications" ||
        path.startsWith("/api/notifications/") ||
        path == "/api/apps" ||
        path.startsWith("/api/apps/") ||
        path.startsWith("/api/display/") ||
        path.startsWith("/api/accessibility/") ||
        path == "/api/location" ||
        path.startsWith("/api/host/") ||
        path.startsWith("/api/controls/") ||
        path == "/api/clipboard" -> ProFeature.PHONE_LAUNCHER

      else -> null
    }
  }

  private fun streamFileWithRange(
    out: BufferedOutputStream,
    file: File,
    rangeHeader: String?,
    forceDownload: Boolean,
    clientIp: String = "",
    ifRangeHeader: String? = null,
  ): Pair<Int, Long> {
    val fileLength = file.length()
    val etag = "\"${fileLength}-${file.lastModified()}\""
    val mime = guessMimeType(file.name)
    val safeName = file.name.replace("\"", "_")
    val disposition =
      if (forceDownload) {
        "attachment; filename=\"$safeName\""
      } else {
        "inline; filename=\"$safeName\""
      }
    val ifRangeClean = ifRangeHeader?.trim()
    val ifRangeMismatch = !ifRangeClean.isNullOrEmpty() && ifRangeClean != etag && ifRangeClean.trim('"') != etag.trim('"')
    var start = 0L
    var end = (fileLength - 1).coerceAtLeast(0L)
    var isPartial = false
    if (
      !ifRangeMismatch &&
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
                listOf("Content-Range: bytes */$fileLength", "ETag: $etag", "Connection: close"),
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
        "ETag: $etag",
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
    val trackTransfer = contentLength >= 128L * 1024L || forceDownload
    val transferId = if (trackTransfer) "dl_${System.nanoTime()}" else ""
    if (trackTransfer) {
      onTransferStart?.invoke(transferId, "download", file.name, clientIp, contentLength)
    }
    try {
      FileInputStream(file).use { fis ->
        if (start > 0L) {
          runCatching { fis.channel.position(start) }.onFailure {
            var skipped = 0L
            while (skipped < start) {
              val s = fis.skip(start - skipped)
              if (s <= 0) break
              skipped += s
            }
          }
        }
        val buffer = ByteArray(32 * 1024)
        var remaining = contentLength
        var sinceReport = 0L
        while (remaining > 0L) {
          val toRead = minOf(buffer.size.toLong(), remaining).toInt()
          val read = fis.read(buffer, 0, toRead)
          if (read <= 0) break
          out.write(buffer, 0, read)
          remaining -= read
          bytesSent += read
          sinceReport += read
          if (trackTransfer && sinceReport >= 128L * 1024L) {
            onTransferProgress?.invoke(transferId, bytesSent, contentLength, file.name)
            sinceReport = 0L
          }
        }
        out.flush()
      }
    } finally {
      if (trackTransfer) {
        onTransferFinish?.invoke(transferId)
      }
      if (forceDownload && bytesSent > 0L) {
        onDeviceTransferCompleted?.invoke(currentRequestDeviceId.get(), clientIp, "download", file.name, bytesSent)
      }
    }
    return statusCode to bytesSent
  }

  private fun resolveDriveRoot(driveId: String): File? {
    val clean = driveId.trim()
    if (clean.isEmpty() || clean.equals(StorageVolumeRegistry.INTERNAL_ID, ignoreCase = true)) {
      return rootDir
    }
    return onResolveDriveRoot?.invoke(clean)
  }

  fun resolveSafeFile(relPath: String): File? = resolveSafeForRoot(rootDir, relPath)

  fun resolveSafeForRoot(baseRoot: File, relPath: String): File? {
    val canonicalRoot = baseRoot.canonicalFile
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
    extraHeaders: List<String> = emptyList(),
  ): Long {
    val bytes = body.toByteArray(Charsets.UTF_8)
    val headers =
      buildList {
        add("Content-Type: $contentType")
        add("Content-Length: ${bytes.size}")
        add("Cache-Control: no-store")
        addAll(extraHeaders)
        add("Connection: close")
      }
    sendHeaderOnly(out, code, statusText, headers)
    out.write(bytes)
    out.flush()
    return bytes.size.toLong()
  }

  private fun sendRawBytesResponse(
    out: OutputStream,
    code: Int,
    statusText: String,
    contentType: String,
    bytes: ByteArray,
    cacheControl: String = "private, max-age=3600",
  ) {
    val headers =
      listOf(
        "Content-Type: $contentType",
        "Content-Length: ${bytes.size}",
        "Cache-Control: $cacheControl",
        "X-Content-Type-Options: nosniff",
        "Connection: close",
      )
    sendHeaderOnly(out, code, statusText, headers)
    out.write(bytes)
    out.flush()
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
    val extraDevCookie = pendingDeviceSetCookie.get()
    if (extraDevCookie != null) {
      pendingDeviceSetCookie.remove()
      sb.append(extraDevCookie).append("\r\n")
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

  private fun parseBodyParams(rawBody: String, contentType: String?): Map<String, String> {
    val trimmed = rawBody.trim()
    if (trimmed.isEmpty()) return emptyMap()
    val looksJson =
      (contentType?.contains("application/json", ignoreCase = true) == true) ||
        trimmed.startsWith("{")
    if (looksJson) {
      val map = mutableMapOf<String, String>()
      runCatching {
        val obj = org.json.JSONObject(trimmed)
        val keys = obj.keys()
        while (keys.hasNext()) {
          val k = keys.next()
          val v = obj.opt(k)
          map[k] = if (v == null || v === org.json.JSONObject.NULL) "" else v.toString()
        }
      }
      return map
    }
    return parseQuery(rawBody)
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

  private fun parseMultiParams(raw: String): Map<String, List<String>> {
    if (raw.isEmpty()) return emptyMap()
    val map = linkedMapOf<String, MutableList<String>>()
    for (pair in raw.split("&")) {
      if (pair.isEmpty()) continue
      val eq = pair.indexOf('=')
      val key = urlDecode(if (eq >= 0) pair.substring(0, eq) else pair)
      val value = urlDecode(if (eq >= 0) pair.substring(eq + 1) else "")
      map.getOrPut(key) { mutableListOf() }.add(value)
    }
    return map
  }

  private fun extractBatchPaths(rawQuery: String, rawBody: String): List<String> {
    val result = mutableListOf<String>()
    val trimmedBody = rawBody.trim()
    if (trimmedBody.startsWith("{")) {
      runCatching {
        val obj = org.json.JSONObject(trimmedBody)
        for (key in listOf("paths", "path")) {
          val arr = obj.optJSONArray(key)
          if (arr != null) {
            for (i in 0 until arr.length()) {
              val s = arr.optString(i).trim()
              if (s.isNotEmpty()) result.add(s)
            }
          } else {
            val single = obj.optString(key, "").trim()
            if (single.isNotEmpty()) result.add(single)
          }
        }
      }
    } else if (trimmedBody.startsWith("[")) {
      runCatching {
        val arr = org.json.JSONArray(trimmedBody)
        for (i in 0 until arr.length()) {
          val s = arr.optString(i).trim()
          if (s.isNotEmpty()) result.add(s)
        }
      }
    } else if (trimmedBody.isNotEmpty()) {
      val multi = parseMultiParams(trimmedBody)
      result.addAll(multi["path"].orEmpty())
      result.addAll(multi["paths"].orEmpty())
      result.addAll(multi["paths[]"].orEmpty())
    }
    if (rawQuery.isNotEmpty()) {
      val multiQ = parseMultiParams(rawQuery)
      result.addAll(multiQ["path"].orEmpty())
      result.addAll(multiQ["paths"].orEmpty())
      result.addAll(multiQ["paths[]"].orEmpty())
    }
    return result.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
  }

  private fun extractCookieValue(cookieHeader: String?, targetName: String): String? {
    if (cookieHeader.isNullOrBlank()) return null
    for (part in cookieHeader.split(';')) {
      val trimmed = part.trim()
      val eq = trimmed.indexOf('=')
      if (eq > 0 && trimmed.substring(0, eq).trim() == targetName) {
        return trimmed.substring(eq + 1).trim()
      }
    }
    return null
  }

  private fun getOrBuildAppleTouchIconPng(): ByteArray {
    cachedTouchIconBytes?.let { return it }
    val generated = buildAppleTouchIconPngBytes()
    cachedTouchIconBytes = generated
    return generated
  }

  private fun buildAppleTouchIconPngBytes(): ByteArray {
    return runCatching {
      val size = 180
      val bmp =
        android.graphics.Bitmap.createBitmap(size, size, android.graphics.Bitmap.Config.ARGB_8888)
      val canvas = android.graphics.Canvas(bmp)
      val bgPaint =
        android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
          color = 0xFF0F172A.toInt()
          style = android.graphics.Paint.Style.FILL
        }
      canvas.drawRect(0f, 0f, size.toFloat(), size.toFloat(), bgPaint)

      val cardPaint =
        android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
          color = 0xFF162234.toInt()
          style = android.graphics.Paint.Style.FILL
        }
      canvas.drawRoundRect(
        android.graphics.RectF(16f, 16f, 164f, 164f),
        28f,
        28f,
        cardPaint,
      )

      val borderPaint =
        android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
          color = 0xFF38BDF8.toInt()
          style = android.graphics.Paint.Style.STROKE
          strokeWidth = 4f
        }
      canvas.drawRoundRect(
        android.graphics.RectF(18f, 18f, 162f, 162f),
        28f,
        28f,
        borderPaint,
      )

      val tabPaint =
        android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
          color = 0xFF0284C7.toInt()
          style = android.graphics.Paint.Style.FILL
        }
      canvas.drawRoundRect(
        android.graphics.RectF(36f, 44f, 96f, 74f),
        10f,
        10f,
        tabPaint,
      )

      val folderPaint =
        android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
          color = 0xFF38BDF8.toInt()
          style = android.graphics.Paint.Style.FILL
        }
      canvas.drawRoundRect(
        android.graphics.RectF(36f, 58f, 144f, 134f),
        14f,
        14f,
        folderPaint,
      )

      val linePaint =
        android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
          color = 0xFF0F172A.toInt()
          style = android.graphics.Paint.Style.STROKE
          strokeWidth = 6f
          strokeCap = android.graphics.Paint.Cap.ROUND
        }
      canvas.drawLine(58f, 90f, 122f, 90f, linePaint)
      canvas.drawLine(58f, 108f, 104f, 108f, linePaint)

      val baos = java.io.ByteArrayOutputStream()
      bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, baos)
      bmp.recycle()
      baos.toByteArray()
    }.getOrElse {
      FALLBACK_1PX_PNG
    }
  }

  companion object {
    const val DEFAULT_MAX_CONCURRENT_CONNECTIONS = 32
    const val DEFAULT_SOCKET_READ_TIMEOUT_MS = 30_000
    private const val OVERLOAD_RESPONSE_TIMEOUT_MS = 2_000
    private const val WORKER_KEEP_ALIVE_SEC = 30L

    private const val AUTH_COOKIE_NAME = "lanbox_auth"
    private const val MAX_PIN_ATTEMPTS = 5
    private const val PIN_LOCKOUT_MS = 30_000L

    // Minimal valid 1x1 PNG fallback
    private val FALLBACK_1PX_PNG =
      byteArrayOf(
        0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
        0x00, 0x00, 0x00, 0x0D, 0x49, 0x48, 0x44, 0x52,
        0x00, 0x00, 0x00, 0x01, 0x00, 0x00, 0x00, 0x01,
        0x08, 0x06, 0x00, 0x00, 0x00, 0x1F, 0x15, 0xC4.toByte(), 0x89.toByte(),
        0x00, 0x00, 0x00, 0x0A, 0x49, 0x44, 0x41, 0x54,
        0x78, 0x9C.toByte(), 0x63, 0x00, 0x01, 0x00, 0x00, 0x05,
        0x00, 0x01, 0x0D, 0x0A, 0x2D, 0xB4.toByte(),
        0x00, 0x00, 0x00, 0x00, 0x49, 0x45, 0x4E, 0x44,
        0xAE.toByte(), 0x42, 0x60, 0x82.toByte(),
      )
  }
}
