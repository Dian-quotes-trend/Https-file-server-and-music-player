package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.lanfilebox.FileServerEngine
import com.example.lanfilebox.LanPinAuthenticator
import com.example.lanfilebox.TlsCertStatus
import com.example.lanfilebox.TlsCertificateManager
import com.example.lanfilebox.TlsOperationResult
import java.io.ByteArrayOutputStream
import java.io.File
import java.math.BigInteger
import java.net.HttpURLConnection
import java.net.ServerSocket
import java.net.Socket
import java.net.URL
import java.nio.charset.StandardCharsets
import java.security.KeyPairGenerator
import java.security.PrivateKey
import java.security.SecureRandom
import java.security.Signature
import java.security.cert.X509Certificate
import java.text.SimpleDateFormat
import java.util.Base64
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TlsHttpsServerTest {

  private lateinit var context: Context
  private lateinit var tempRoot: File

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    tempRoot = java.nio.file.Files.createTempDirectory("lanfilebox_tls_test_").toFile()
    TlsCertificateManager.clearAutoCertificate(context)
    TlsCertificateManager.clearCustomCertificates(context)
    context.getSharedPreferences("lan_filebox_prefs", Context.MODE_PRIVATE).edit().clear().commit()
  }

  @After
  fun tearDown() {
    TlsCertificateManager.clearAutoCertificate(context)
    TlsCertificateManager.clearCustomCertificates(context)
    tempRoot.deleteRecursively()
  }

  @Test
  fun autoCertificateGenerationCreatesValidRsa2048CertWithSans() {
    val result = TlsCertificateManager.generateSelfSignedCertificate(
      context = context,
      validityDays = 90,
      sanHosts = listOf("192.168.1.42", "lanbox.local"),
    )
    assertTrue("Expected success, got $result", result is TlsOperationResult.Success)
    val info = (result as TlsOperationResult.Success).info
    assertEquals(TlsCertStatus.VALID, info.status)
    assertEquals("RSA", info.keyAlgorithm)
    assertEquals(2048, info.keySizeBits)
    assertTrue(info.subject.contains("LAN FileBox"))
    assertTrue("Expected SHA-256 fingerprint format", info.sha256Fingerprint.split(":").size == 32)
    assertTrue("Expected ~90 days validity, got ${info.daysUntilExpiry}", info.daysUntilExpiry in 88..91)

    val certs = TlsCertificateManager.parseCertificates(TlsCertificateManager.autoCertFile(context).readBytes())
    assertEquals(1, certs.size)
    val sans = certs.first().subjectAlternativeNames.orEmpty().map { it[1].toString() }
    assertTrue(sans.contains("localhost"))
    assertTrue(sans.contains("127.0.0.1"))
    assertTrue(sans.contains("192.168.1.42"))
    assertTrue(sans.contains("lanbox.local"))
  }

  @Test
  fun customCertAndPkcs8KeyImportAndPrepareSslContext() {
    val (certPem, pkcs8Pem, _) = generateTestCertAndKey(validityDays = 30)
    val certRes = TlsCertificateManager.importCustomCertificateBytes(context, certPem.toByteArray(StandardCharsets.US_ASCII))
    assertTrue(certRes is TlsOperationResult.Success)
    assertEquals(TlsCertStatus.MISSING, (certRes as TlsOperationResult.Success).info.status)

    val keyRes = TlsCertificateManager.importCustomPrivateKeyBytes(context, pkcs8Pem.toByteArray(StandardCharsets.US_ASCII))
    assertTrue(keyRes is TlsOperationResult.Success)
    assertTrue((keyRes as TlsOperationResult.Success).info.isUsable)

    val prepared = TlsCertificateManager.prepareServerSslContext(
      context = context,
      mode = ServerPreferences.TLS_MODE_CUSTOM,
      validityDays = 30,
      sanHosts = emptyList(),
    )
    assertNotNull(prepared.sslContext)
    assertEquals(ServerPreferences.TLS_MODE_CUSTOM, prepared.info.mode)
  }

  @Test
  fun invalidAndEncryptedAndWeakAndMismatchedKeysAreRejected() {
    // Invalid cert PEM
    val badCert = TlsCertificateManager.importCustomCertificateBytes(context, "not a certificate".toByteArray())
    assertTrue(badCert is TlsOperationResult.Error)

    // Invalid key PEM
    val badKey = TlsCertificateManager.importCustomPrivateKeyBytes(context, "not a key".toByteArray())
    assertTrue(badKey is TlsOperationResult.Error)

    // Encrypted key rejected
    val encryptedPem = "-----BEGIN ENCRYPTED PRIVATE KEY-----\nMIIF\n-----END ENCRYPTED PRIVATE KEY-----\n"
    val encRes = TlsCertificateManager.importCustomPrivateKeyBytes(context, encryptedPem.toByteArray())
    assertTrue(encRes is TlsOperationResult.Error)
    assertTrue((encRes as TlsOperationResult.Error).message.contains("Encrypted", ignoreCase = true))

    // Weak RSA-1024 key rejected
    val weakKp = KeyPairGenerator.getInstance("RSA").apply { initialize(1024, SecureRandom()) }.generateKeyPair()
    val weakPem = encodePem("PRIVATE KEY", weakKp.private.encoded)
    val weakRes = TlsCertificateManager.importCustomPrivateKeyBytes(context, weakPem.toByteArray())
    assertTrue(weakRes is TlsOperationResult.Error)
    assertTrue((weakRes as TlsOperationResult.Error).message.contains("weak", ignoreCase = true))

    // Mismatched certificate and key rejected
    val (certA, _, _) = generateTestCertAndKey(validityDays = 30)
    val (_, keyB, _) = generateTestCertAndKey(validityDays = 30)
    assertTrue(TlsCertificateManager.importCustomCertificateBytes(context, certA.toByteArray()) is TlsOperationResult.Success)
    val mismatchRes = TlsCertificateManager.importCustomPrivateKeyBytes(context, keyB.toByteArray())
    assertTrue(mismatchRes is TlsOperationResult.Error)
    assertTrue((mismatchRes as TlsOperationResult.Error).message.contains("match", ignoreCase = true))

    val inspected = TlsCertificateManager.inspect(context, ServerPreferences.TLS_MODE_CUSTOM)
    assertEquals(TlsCertStatus.INVALID, inspected.status)
    var threw = false
    try {
      TlsCertificateManager.prepareServerSslContext(context, ServerPreferences.TLS_MODE_CUSTOM, 30, emptyList())
    } catch (_: IllegalStateException) {
      threw = true
    }
    assertTrue("Expected prepareServerSslContext to fail closed on mismatched key", threw)
  }

  @Test
  fun expiredCertificateIsDetectedAndBlocksHttpsStartWithoutDowngrade() {
    val (expiredCertPem, expiredKeyPem, _) = generateTestCertAndKey(
      validityDays = 1,
      notBeforeOffsetMs = -10L * 86_400_000L,
      notAfterOffsetMs = -2L * 86_400_000L,
    )
    assertTrue(TlsCertificateManager.importCustomCertificateBytes(context, expiredCertPem.toByteArray()) is TlsOperationResult.Success)
    assertTrue(TlsCertificateManager.importCustomPrivateKeyBytes(context, expiredKeyPem.toByteArray()) is TlsOperationResult.Success)

    val info = TlsCertificateManager.inspect(context, ServerPreferences.TLS_MODE_CUSTOM)
    assertEquals(TlsCertStatus.EXPIRED, info.status)
    assertFalse(info.isUsable)

    var threw = false
    try {
      TlsCertificateManager.prepareServerSslContext(context, ServerPreferences.TLS_MODE_CUSTOM, 30, emptyList())
    } catch (e: IllegalStateException) {
      threw = true
      assertTrue(e.message.orEmpty().contains("expired", ignoreCase = true))
    }
    assertTrue("Expected expired custom cert to throw instead of downgrading", threw)
  }

  @Test
  fun httpModeContinuesToServeDownloadsUploadsAndRangeRequests() {
    val port = allocateFreePort()
    File(tempRoot, "hello.txt").writeText("0123456789")
    val engine = createEngine(port = port, sslContext = null, pinAuth = null)
    engine.start()
    try {
      val conn = URL("http://127.0.0.1:$port/download?path=/hello.txt").openConnection() as HttpURLConnection
      conn.connectTimeout = 5000
      conn.readTimeout = 5000
      assertEquals(200, conn.responseCode)
      assertEquals("0123456789", conn.inputStream.bufferedReader().use { it.readText() })
      conn.disconnect()

      val rangeConn = URL("http://127.0.0.1:$port/stream?path=/hello.txt").openConnection() as HttpURLConnection
      rangeConn.setRequestProperty("Range", "bytes=2-5")
      assertEquals(206, rangeConn.responseCode)
      assertEquals("2345", rangeConn.inputStream.bufferedReader().use { it.readText() })
      rangeConn.disconnect()
    } finally {
      engine.stop()
    }
  }

  @Test
  fun httpsModeSupportsTlsHandshakeUploadDownloadRangeAuthCookieAndConcurrency() {
    val prepared = TlsCertificateManager.prepareServerSslContext(
      context = context,
      mode = ServerPreferences.TLS_MODE_AUTO,
      validityDays = 30,
      sanHosts = listOf("127.0.0.1"),
    )
    val port = allocateFreePort()
    File(tempRoot, "sample.txt").writeText("ABCDEFGHIJ")
    val pinAuth = TestPinAuthenticator("2468")
    val engine = createEngine(port = port, sslContext = prepared.sslContext, pinAuth = pinAuth)
    engine.start()
    val clientSsl = trustSingleCertSslContext(TlsCertificateManager.parseCertificates(TlsCertificateManager.autoCertFile(context).readBytes()).first())
    try {
      // 1. Verify modern TLS protocol negotiated
      val probe = clientSsl.socketFactory.createSocket("127.0.0.1", port) as SSLSocket
      probe.use {
        it.soTimeout = 5000
        it.startHandshake()
        val proto = it.session.protocol
        assertTrue("Expected TLSv1.2 or TLSv1.3, got $proto", proto == "TLSv1.2" || proto == "TLSv1.3")
      }

      // 2. Plain HTTP client talking to HTTPS socket must NOT silently succeed
      val plainConn = URL("http://127.0.0.1:$port/api/stats").openConnection() as HttpURLConnection
      plainConn.connectTimeout = 3000
      plainConn.readTimeout = 3000
      var plainFailed = false
      try {
        plainConn.responseCode
      } catch (_: Exception) {
        plainFailed = true
      } finally {
        plainConn.disconnect()
      }
      assertTrue("Plain HTTP must fail on HTTPS port (no downgrade)", plainFailed)

      // 3. Unauthenticated request is blocked by PIN lock (401)
      val unauth = openHttps(clientSsl, "https://127.0.0.1:$port/api/stats")
      assertEquals(401, unauth.responseCode)
      unauth.disconnect()

      // 4. Login returns Secure; HttpOnly; SameSite=Lax cookie
      val login = openHttps(clientSsl, "https://127.0.0.1:$port/api/auth/login", method = "POST")
      login.doOutput = true
      login.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
      login.outputStream.use { it.write("pin=2468".toByteArray(StandardCharsets.UTF_8)) }
      assertEquals(200, login.responseCode)
      val setCookie = login.getHeaderField("Set-Cookie").orEmpty()
      assertTrue("Expected Secure cookie flag, got: $setCookie", setCookie.contains("Secure"))
      assertTrue("Expected HttpOnly cookie flag, got: $setCookie", setCookie.contains("HttpOnly"))
      val cookiePair = setCookie.substringBefore(';')
      login.disconnect()

      // 5. Upload over HTTPS
      val upload = openHttps(clientSsl, "https://127.0.0.1:$port/api/upload?path=/uploaded.txt", method = "POST")
      upload.doOutput = true
      upload.setRequestProperty("Cookie", cookiePair)
      upload.setRequestProperty("Content-Type", "application/octet-stream")
      val uploadBytes = "hello-over-tls".toByteArray(StandardCharsets.UTF_8)
      upload.setFixedLengthStreamingMode(uploadBytes.size)
      upload.outputStream.use { it.write(uploadBytes) }
      assertEquals(200, upload.responseCode)
      upload.disconnect()
      assertEquals("hello-over-tls", File(tempRoot, "uploaded.txt").readText())

      // 6. Download over HTTPS
      val download = openHttps(clientSsl, "https://127.0.0.1:$port/download?path=/sample.txt")
      download.setRequestProperty("Cookie", cookiePair)
      assertEquals(200, download.responseCode)
      assertEquals("ABCDEFGHIJ", download.inputStream.bufferedReader().use { it.readText() })
      download.disconnect()

      // 7. Range streaming (206 Partial Content) over HTTPS
      val stream = openHttps(clientSsl, "https://127.0.0.1:$port/stream?path=/sample.txt")
      stream.setRequestProperty("Cookie", cookiePair)
      stream.setRequestProperty("Range", "bytes=3-6")
      assertEquals(206, stream.responseCode)
      assertEquals("DEFG", stream.inputStream.bufferedReader().use { it.readText() })
      stream.disconnect()

      // 8. Concurrent HTTPS connections
      val pool = Executors.newFixedThreadPool(6)
      val results = java.util.Collections.synchronizedList(mutableListOf<Int>())
      repeat(10) {
        pool.submit {
          val c = openHttps(clientSsl, "https://127.0.0.1:$port/api/stats")
          c.setRequestProperty("Cookie", cookiePair)
          results.add(c.responseCode)
          c.disconnect()
        }
      }
      pool.shutdown()
      assertTrue(pool.awaitTermination(15, TimeUnit.SECONDS))
      assertEquals(10, results.size)
      assertTrue("All concurrent HTTPS requests should return 200, got $results", results.all { it == 200 })
    } finally {
      engine.stop()
    }
  }

  @Test
  fun preferencesPersistHttpsConfigAndRuntimeUrlReflectsScheme() {
    val prefs = ServerPreferences(context)
    // Default is HTTP (HTTPS optional / OFF by default)
    assertFalse(prefs.isHttpsEnabled())
    assertEquals(ServerPreferences.DEFAULT_HTTPS_PORT, prefs.getHttpsPort())
    assertEquals(ServerPreferences.TLS_MODE_AUTO, prefs.getTlsMode())

    prefs.setHttpsEnabled(true)
    prefs.setHttpsPort(9443)
    prefs.setTlsMode(ServerPreferences.TLS_MODE_CUSTOM)
    prefs.setTlsValidityDays(90)

    // Re-read via fresh instance to simulate restart persistence
    val reloaded = ServerPreferences(context).load()
    assertTrue(reloaded.httpsEnabled)
    assertEquals(9443, reloaded.httpsPort)
    assertEquals(ServerPreferences.TLS_MODE_CUSTOM, reloaded.tlsMode)
    assertEquals(90, reloaded.tlsValidityDays)

    val httpState = ServerRuntimeState(port = 8080, primaryIp = "192.168.1.10", httpsActive = false)
    assertEquals("http://192.168.1.10:8080", httpState.primaryUrl)
    val httpsState = ServerRuntimeState(port = 9443, primaryIp = "192.168.1.10", httpsActive = true)
    assertEquals("https://192.168.1.10:9443", httpsState.primaryUrl)
  }

  // ── Helpers ────────────────────────────────────────────────────────────────────

  private fun createEngine(
    port: Int,
    sslContext: SSLContext?,
    pinAuth: LanPinAuthenticator?,
  ): FileServerEngine {
    return FileServerEngine(
      rootDir = tempRoot,
      port = port,
      bindAddress = "127.0.0.1",
      onRootHtml = { "<html>ok</html>" },
      onListJson = { _, _ -> """{"path":"/","items":[]}""" },
      onStatsJson = { """{"ok":true}""" },
      onDeletePost = { 200 to """{"ok":true}""" },
      onUploadPost = { relPath, stream, _, contentLen ->
        val name = relPath.trim('/').ifBlank { "upload.bin" }
        val buf = ByteArray(contentLen.coerceAtLeast(0L).toInt())
        var read = 0
        while (read < buf.size) {
          val n = stream.read(buf, read, buf.size - read)
          if (n <= 0) break
          read += n
        }
        File(tempRoot, name).writeBytes(buf.copyOf(read))
        200 to """{"ok":true}"""
      },
      pinAuthenticator = pinAuth,
      sslContext = sslContext,
    )
  }

  private fun openHttps(sslContext: SSLContext, url: String, method: String = "GET"): HttpsURLConnection {
    return (URL(url).openConnection() as HttpsURLConnection).apply {
      sslSocketFactory = sslContext.socketFactory
      hostnameVerifier = javax.net.ssl.HostnameVerifier { _, _ -> true }
      requestMethod = method
      setRequestProperty("Connection", "close")
      connectTimeout = 5000
      readTimeout = 5000
    }
  }

  private fun trustSingleCertSslContext(cert: X509Certificate): SSLContext {
    val tm = object : X509TrustManager {
      override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) {}
      override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {
        val leaf = chain?.firstOrNull() ?: throw java.security.cert.CertificateException("No server cert")
        if (!leaf.encoded.contentEquals(cert.encoded)) {
          throw java.security.cert.CertificateException("Unexpected server certificate")
        }
      }
      override fun getAcceptedIssuers(): Array<X509Certificate> = arrayOf(cert)
    }
    return SSLContext.getInstance("TLS").apply {
      init(null, arrayOf<TrustManager>(tm), SecureRandom())
    }
  }

  private fun allocateFreePort(): Int = ServerSocket(0).use { it.localPort }

  private class TestPinAuthenticator(private val pin: String) : LanPinAuthenticator {
    private val token = "tok_" + BigInteger(64, SecureRandom()).toString(16)
    override fun isPinLockEnabled(): Boolean = true
    override fun verifyPin(candidate: String): Boolean = candidate == pin
    override fun isSessionCookieValid(cookieValue: String?): Boolean = cookieValue == token
    override fun createSessionToken(): String = token
    override fun invalidateSessions() {}
  }

  private fun generateTestCertAndKey(
    validityDays: Int,
    notBeforeOffsetMs: Long = -60_000L,
    notAfterOffsetMs: Long = validityDays.toLong() * 86_400_000L,
  ): Triple<String, String, PrivateKey> {
    val kp = KeyPairGenerator.getInstance("RSA").apply { initialize(2048, SecureRandom()) }.generateKeyPair()
    val now = System.currentTimeMillis()
    val notBefore = Date(now + notBeforeOffsetMs)
    val notAfter = Date(now + notAfterOffsetMs)
    val der = buildMinimalX509(
      serial = BigInteger(64, SecureRandom()).abs().let { if (it == BigInteger.ZERO) BigInteger.ONE else it },
      cn = "Test Local Server",
      notBefore = notBefore,
      notAfter = notAfter,
      pubKeyDer = kp.public.encoded,
      privKey = kp.private,
    )
    return Triple(encodePem("CERTIFICATE", der), encodePem("PRIVATE KEY", kp.private.encoded), kp.private)
  }

  private fun encodePem(label: String, der: ByteArray): String {
    val b64 = Base64.getMimeEncoder(64, "\n".toByteArray(StandardCharsets.US_ASCII)).encodeToString(der)
    return "-----BEGIN $label-----\n$b64\n-----END $label-----\n"
  }

  private fun buildMinimalX509(
    serial: BigInteger,
    cn: String,
    notBefore: Date,
    notAfter: Date,
    pubKeyDer: ByteArray,
    privKey: PrivateKey,
  ): ByteArray {
    val sha256Rsa = byteArrayOf(0x2A, 0x86.toByte(), 0x48, 0x86.toByte(), 0xF7.toByte(), 0x0D, 0x01, 0x01, 0x0B)
    val sigAlg = derSeq(derTag(0x06, sha256Rsa), byteArrayOf(0x05, 0x00))
    val name = derSeq(derTag(0x31, derSeq(derTag(0x06, byteArrayOf(0x55, 0x04, 0x03)), derTag(0x0C, cn.toByteArray(StandardCharsets.UTF_8)))))
    val utc = TimeZone.getTimeZone("UTC")
    val fmt = SimpleDateFormat("yyMMddHHmmss'Z'", Locale.US).apply { timeZone = utc }
    val validity = derSeq(
      derTag(0x17, fmt.format(notBefore).toByteArray(StandardCharsets.US_ASCII)),
      derTag(0x17, fmt.format(notAfter).toByteArray(StandardCharsets.US_ASCII)),
    )
    val version = derTag(0xA0, derTag(0x02, BigInteger.valueOf(2).toByteArray()))
    val tbs = derSeq(version, derTag(0x02, serial.toByteArray()), sigAlg, name, validity, name, pubKeyDer)
    val sig = Signature.getInstance("SHA256withRSA").run {
      initSign(privKey)
      update(tbs)
      sign()
    }
    val bitStr = derTag(0x03, byteArrayOf(0x00) + sig)
    return derSeq(tbs, sigAlg, bitStr)
  }

  private fun derSeq(vararg items: ByteArray): ByteArray {
    val out = ByteArrayOutputStream()
    items.forEach { out.write(it) }
    return derTag(0x30, out.toByteArray())
  }

  private fun derTag(tag: Int, content: ByteArray): ByteArray {
    val out = ByteArrayOutputStream()
    out.write(tag)
    val len = content.size
    if (len < 128) {
      out.write(len)
    } else {
      val lenBytes = mutableListOf<Int>()
      var v = len
      while (v > 0) {
        lenBytes.add(v and 0xFF)
        v = v ushr 8
      }
      out.write(0x80 or lenBytes.size)
      for (i in lenBytes.lastIndex downTo 0) out.write(lenBytes[i])
    }
    out.write(content)
    return out.toByteArray()
  }
}
