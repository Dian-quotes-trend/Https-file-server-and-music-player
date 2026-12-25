package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.lanfilebox.whatsapp.StartupStage
import com.example.lanfilebox.whatsapp.WhatsAppApiClient
import com.example.lanfilebox.whatsapp.WhatsAppEngineManager
import com.example.lanfilebox.whatsapp.WhatsAppKeystoreManager
import com.example.lanfilebox.whatsapp.WhatsAppNodeBridge
import com.example.lanfilebox.whatsapp.WhatsAppProxyHandler
import com.example.lanfilebox.whatsapp.WhatsAppStartupDiagnostics
import com.example.lanfilebox.whatsapp.WhatsAppWebUiModule
import com.sun.net.httpserver.HttpServer
import java.io.File
import java.net.InetSocketAddress
import java.nio.charset.StandardCharsets
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class WhatsAppDiagnosticsHealthTest {
  private lateinit var context: Context
  private var server: HttpServer? = null
  private var origNativeDir: String? = null
  private var fakeNativeDir: File? = null

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    WhatsAppApiClient.resetForTest()
    WhatsAppEngineManager.resetForTest()
    WhatsAppNodeBridge.resetForTest()
    WhatsAppStartupDiagnostics.resetForTest(context)
    WhatsAppKeystoreManager.testApiKeyOverride = null
    WhatsAppKeystoreManager.testPortOverride = null
    File(context.filesDir, "whatsapp").deleteRecursively()
  }

  @After
  fun tearDown() {
    server?.stop(0)
    server = null
    origNativeDir?.let { context.applicationInfo.nativeLibraryDir = it }
    fakeNativeDir?.deleteRecursively()
    WhatsAppKeystoreManager.testApiKeyOverride = null
    WhatsAppKeystoreManager.testPortOverride = null
    WhatsAppEngineManager.resetForTest()
    WhatsAppNodeBridge.resetForTest()
    WhatsAppApiClient.resetForTest()
    WhatsAppStartupDiagnostics.resetForTest(context)
  }

  private fun setupBundledRuntimeFixtures() {
    val tmpDir = java.nio.file.Files.createTempDirectory("wa_diag_rt_").toFile()
    fakeNativeDir = tmpDir
    File(tmpDir, "libnode.so").writeBytes(byteArrayOf(1, 2, 3))
    File(tmpDir, "libwa_node_bridge.so").writeBytes(byteArrayOf(4, 5, 6))
    origNativeDir = context.applicationInfo.nativeLibraryDir
    context.applicationInfo.nativeLibraryDir = tmpDir.absolutePath
    WhatsAppNodeBridge.testSupportedAbisOverride = arrayOf("arm64-v8a")

    val engineDir = File(context.filesDir, "whatsapp/engine").apply { mkdirs() }
    File(engineDir, "android-entry.js").writeText("'use strict';")
    File(engineDir, "src").mkdirs()
    File(engineDir, "src/config.js").writeText("'use strict';")
    File(engineDir, "node_modules/@whiskeysockets/baileys").mkdirs()
  }

  @Test
  fun checkHealth_closedBaileysWithHealthyApi_reportsFullDiagnosticsAndNotReady() {
    setupBundledRuntimeFixtures()
    val secretKey = "deadbeefdeadbeefdeadbeefdeadbeefdeadbeefdeadbeefdeadbeefdeadbeef"
    val fakeQr = "2@secret-qr-payload-never-leak"
    var seenAuth = ""

    val statusJson =
      JSONObject()
        .put("state", "closed")
        .put("waitingForLink", false)
        .put("pairingState", "not_ready")
        .put("pairingCodeIssued", false)
        .put("reconnectAttempt", 3)
        .put("baileysLoaded", true)
        .put("lastPhase", "closed")
        .put("lastError", "Connection closed (code=428, reason=CONNECTION_CLOSED, errCode=UNABLE_TO_GET_ISSUER_CERT_LOCALLY): unable to get local issuer certificate")
        .put("initError", JSONObject.NULL)
        .put(
          "lastDisconnect",
          JSONObject()
            .put("code", 428)
            .put("reason", "CONNECTION_CLOSED")
            .put("errCode", "UNABLE_TO_GET_ISSUER_CERT_LOCALLY")
            .put("message", "unable to get local issuer certificate")
            .put("fatal", false),
        )
        .put(
          "version",
          JSONObject()
            .put("source", "default")
            .put("version", JSONObject.NULL),
        )
        .put(
          "versionErrors",
          JSONArray().put(
            JSONObject()
              .put("source", "waWeb")
              .put("code", "ENOTFOUND")
              .put("message", "ENOTFOUND web.whatsapp.com"),
          ),
        )
        .put(
          "moduleInfo",
          JSONObject()
            .put("makeWASocket", true)
            .put("useMultiFileAuthState", true),
        )
        .put(
          "recentDiag",
          JSONArray().put(
            JSONObject()
              .put("stage", "close")
              .put("detail", "TLS error with \"$secretKey\" and \"qr\":\"$fakeQr\" and Pairing code for +256700000000: ABCD-1234"),
          ),
        )
        .put("contacts", JSONObject().put("total", 0).put("saved", 0))
        .toString()

    val srv = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
    val port = srv.address.port
    srv.createContext("/health") { ex ->
      val body = """{"ok":true}""".toByteArray(StandardCharsets.UTF_8)
      ex.responseHeaders.add("Content-Type", "application/json")
      ex.sendResponseHeaders(200, body.size.toLong())
      ex.responseBody.use { it.write(body) }
    }
    srv.createContext("/v1/status") { ex ->
      seenAuth = ex.requestHeaders.getFirst("Authorization").orEmpty()
      val body = statusJson.toByteArray(StandardCharsets.UTF_8)
      ex.responseHeaders.add("Content-Type", "application/json")
      ex.sendResponseHeaders(200, body.size.toLong())
      ex.responseBody.use { it.write(body) }
    }
    srv.start()
    server = srv

    WhatsAppKeystoreManager.testApiKeyOverride = secretKey
    WhatsAppKeystoreManager.testPortOverride = port

    WhatsAppStartupDiagnostics.jsTraceLogFile(context).writeText(
      "[2026-12-25T00:00:00Z] JS_ENTRY_LOADED: node=v22.14.0 arch=arm64 platform=android pid=123 tlsRoots=0\n"
    )
    WhatsAppStartupDiagnostics.recordHandledFailure(
      context,
      StartupStage.JNI_START_NODE_RETURNED,
      "previous diagnostic marker",
    )

    val report = WhatsAppEngineManager.checkHealth(context)

    assertEquals("Bearer $secretKey", seenAuth)
    assertTrue("Local API /health must be reported responsive", report.apiResponsive)
    assertFalse("Closed Baileys must NOT be reported healthy", report.baileysHealthy)
    assertFalse("Overall health ok must be false when Baileys is closed", report.ok)
    assertEquals("closed", report.connectionState)
    assertEquals("not_ready", report.pairingState)
    assertEquals(3, report.reconnectAttempt)
    assertTrue(report.baileysLastError.contains("UNABLE_TO_GET_ISSUER_CERT_LOCALLY"))
    assertTrue(report.detail.contains("Baileys is closed"))
    assertTrue(report.diagnosticReport.contains("Connection state: closed"))
    assertTrue(report.diagnosticReport.contains("Pairing state: not_ready"))
    assertTrue(report.diagnosticReport.contains("Reconnect attempts: 3"))
    assertTrue(report.diagnosticReport.contains("ENOTFOUND web.whatsapp.com"))
    assertTrue(report.diagnosticReport.contains("tlsRoots=0"))
    assertTrue(report.diagnosticReport.contains("previous diagnostic marker"))
    assertFalse("API key must NEVER appear in diagnostic report", report.diagnosticReport.contains(secretKey))
    assertFalse("QR payload must NEVER appear in diagnostic report", report.diagnosticReport.contains(fakeQr))
    assertFalse("Pairing code must NEVER appear in diagnostic report", report.diagnosticReport.contains("ABCD-1234"))

    // Verify /api/wa/engine/info and /api/wa/engine/health expose the same diagnostics cleanly.
    val (infoCode, infoBody) = WhatsAppProxyHandler.handleApi(context, "GET", "/api/wa/engine/info", emptyMap(), "")
    assertEquals(200, infoCode)
    val info = JSONObject(infoBody)
    assertEquals("closed", info.getString("connectionState"))
    assertEquals("not_ready", info.getString("pairingState"))
    assertEquals(3, info.getInt("reconnectAttempt"))
    assertTrue(info.getString("lastError").contains("UNABLE_TO_GET_ISSUER_CERT_LOCALLY"))
    assertFalse(infoBody.contains(secretKey))

    val (healthCode, healthBody) = WhatsAppProxyHandler.handleApi(context, "GET", "/api/wa/engine/health", emptyMap(), "")
    assertEquals(503, healthCode)
    val healthJson = JSONObject(healthBody)
    assertTrue(healthJson.getBoolean("apiResponsive"))
    assertFalse(healthJson.getBoolean("baileysHealthy"))
    assertEquals("closed", healthJson.getString("connectionState"))
    assertTrue(healthJson.getString("diagnosticReport").contains("UNABLE_TO_GET_ISSUER_CERT_LOCALLY"))
    assertFalse(healthBody.contains(secretKey))
  }

  @Test
  fun apiClient_fetchStatusPreservesLastErrorAndHandlesJsonNull() {
    val srv = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
    var payload =
      JSONObject()
        .put("state", "closed")
        .put("lastError", "Connection closed (code=405, reason=VERSION_OUTDATED)")
        .put("initError", JSONObject.NULL)
        .put("reconnectAttempt", 1)
        .toString()
    srv.createContext("/v1/status") { ex ->
      val body = payload.toByteArray(StandardCharsets.UTF_8)
      ex.responseHeaders.add("Content-Type", "application/json")
      ex.sendResponseHeaders(200, body.size.toLong())
      ex.responseBody.use { it.write(body) }
    }
    srv.start()
    server = srv
    WhatsAppKeystoreManager.testApiKeyOverride = "00112233445566778899aabbccddeeff00112233445566778899aabbccddeeff"
    WhatsAppKeystoreManager.testPortOverride = srv.address.port

    val (code1, _) = WhatsAppApiClient.fetchStatus(context)
    assertEquals(200, code1)
    assertEquals("Connection closed (code=405, reason=VERSION_OUTDATED)", WhatsAppApiClient.state.value.lastError)
    assertEquals("", WhatsAppApiClient.state.value.initError)

    // Subsequent status returning null lastError while still closed must keep prior error context.
    payload =
      JSONObject()
        .put("state", "closed")
        .put("lastError", JSONObject.NULL)
        .put("reconnectAttempt", 2)
        .toString()
    WhatsAppApiClient.fetchStatus(context)
    assertEquals("Connection closed (code=405, reason=VERSION_OUTDATED)", WhatsAppApiClient.state.value.lastError)
    assertEquals(2, WhatsAppApiClient.state.value.reconnectAttempt)

    // SSE close event captures disconnect details instead of discarding them.
    WhatsAppApiClient.recordSseEvent(
      "close",
      """{"code":428,"reason":"CONNECTION_CLOSED","errCode":"ECONNRESET","message":"read ECONNRESET"}""",
    )
    assertEquals("closed", WhatsAppApiClient.state.value.connectionState)
    assertEquals("428", WhatsAppApiClient.state.value.lastDisconnectCode)
    assertTrue(WhatsAppApiClient.state.value.lastError.contains("ECONNRESET"))
  }

  @Test
  fun checkHealth_statusEndpointFailureIsReportedHonesty() {
    setupBundledRuntimeFixtures()
    WhatsAppEngineManager.testHealthCheckOverride = { true }
    WhatsAppEngineManager.testStatusFetchOverride = {
      401 to """{"error":{"code":"UNAUTHORIZED","message":"Missing or invalid API key"}}"""
    }

    val report = WhatsAppEngineManager.checkHealth(context)
    assertTrue(report.apiResponsive)
    assertFalse(report.baileysHealthy)
    assertFalse(report.ok)
    assertEquals(401, report.statusHttpCode)
    assertTrue(report.detail.contains("HTTP 401"))
    assertTrue(report.diagnosticReport.contains("Missing or invalid API key"))
  }

  @Test
  fun webUiDiagnosticsPanel_containsCopyButtonAndRemainsStrictEs5() {
    assertTrue(WhatsAppWebUiModule.HTML.contains("wmdDiagBox"))
    assertTrue(WhatsAppWebUiModule.HTML.contains("wmdCopyDiagBtn"))
    assertTrue(WhatsAppWebUiModule.HTML.contains("COPY DIAGNOSTIC REPORT"))
    val js = WhatsAppWebUiModule.JS
    assertFalse("ES6 let found", Regex("\\blet\\s+").containsMatchIn(js))
    assertFalse("ES6 const found", Regex("\\bconst\\s+").containsMatchIn(js))
    assertFalse("ES6 arrow found", js.contains("=>"))
    assertFalse("ES6 backtick found", js.contains("`"))
  }
}
