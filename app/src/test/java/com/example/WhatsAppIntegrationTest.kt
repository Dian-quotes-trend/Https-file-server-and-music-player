package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.lanfilebox.WebUiTemplate
import com.example.lanfilebox.whatsapp.WhatsAppApiClient
import com.example.lanfilebox.whatsapp.WhatsAppKeystoreManager
import com.example.lanfilebox.whatsapp.WhatsAppNodeBridge
import com.example.lanfilebox.whatsapp.WhatsAppProxyHandler
import com.example.lanfilebox.whatsapp.WhatsAppWebUiModule
import com.sun.net.httpserver.HttpServer
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.InetSocketAddress
import java.nio.charset.StandardCharsets
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WhatsAppIntegrationTest {

  private lateinit var context: Context

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    WhatsAppApiClient.resetForTest()
    WhatsAppKeystoreManager.testApiKeyOverride = null
    WhatsAppKeystoreManager.testPortOverride = null
  }

  @After
  fun tearDown() {
    WhatsAppApiClient.resetForTest()
    WhatsAppKeystoreManager.testApiKeyOverride = null
    WhatsAppKeystoreManager.testPortOverride = null
  }

  @Test
  fun keystoreManager_generatesPersistsRotatesKey_andCreatesPrivateLayout() {
    val key1 = WhatsAppKeystoreManager.getOrCreateApiKey(context)
    val key2 = WhatsAppKeystoreManager.getOrCreateApiKey(context)
    assertEquals(64, key1.length)
    assertTrue(key1.matches(Regex("^[0-9a-f]{64}$")))
    assertEquals(key1, key2)

    val rotated = WhatsAppKeystoreManager.rotateApiKey(context)
    assertEquals(64, rotated.length)
    assertNotEquals(key1, rotated)

    assertFalse(WhatsAppKeystoreManager.setLoopbackPort(context, 80))
    assertFalse(WhatsAppKeystoreManager.setLoopbackPort(context, 70000))
    assertTrue(WhatsAppKeystoreManager.setLoopbackPort(context, 39123))
    assertEquals(39123, WhatsAppKeystoreManager.getLoopbackPort(context))

    val layout = WhatsAppKeystoreManager.ensureStorageLayout(context)
    assertTrue(layout.rootDir.exists() && layout.rootDir.name == "whatsapp")
    assertTrue(layout.engineDir.exists())
    assertTrue(layout.authDir.exists())
    assertTrue(layout.storeDir.exists())
    assertTrue(layout.mediaDir.exists())
    assertTrue(layout.uploadsDir.exists())
    assertTrue(layout.logsDir.exists())
    assertTrue(layout.configDir.exists())
  }

  @Test
  fun nodeBridge_honestlyReportsRuntimeMissingWithoutLibNode() {
    val check = WhatsAppNodeBridge.inspectRuntime(context)
    assertFalse(check.available)
    assertFalse(check.hasLibNode)
    assertTrue(check.detailMessage.contains("libnode.so"))

    val (started, message) = WhatsAppNodeBridge.launchIfAvailable(context, 38411, "deadbeef")
    assertFalse(started)
    assertTrue(message.contains("libnode.so"))
  }

  @Test
  fun proxyHandler_engineInfo_start_events_andUnknownRoute_neverLeakKey() {
    val secretKey = "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef"
    WhatsAppKeystoreManager.testApiKeyOverride = secretKey

    val (infoCode, infoBody) =
      WhatsAppProxyHandler.handleApi(context, "GET", "/api/wa/engine/info", emptyMap(), "")
    assertEquals(200, infoCode)
    assertFalse("Bearer API key must NEVER leak to browser", infoBody.contains(secretKey))

    val info = JSONObject(infoBody)
    assertFalse(info.getBoolean("runtimeAvailable"))
    assertEquals("runtime_missing", info.getString("engineState"))
    val defaults = info.getJSONObject("privacyDefaults")
    assertTrue(defaults.getBoolean("personalOnly"))
    assertTrue(defaults.getBoolean("syncFullHistory"))
    assertTrue(defaults.getBoolean("autoDownloadMedia"))
    assertFalse(defaults.getBoolean("saveViewOnce"))
    assertFalse(defaults.getBoolean("autoViewStatus"))
    assertFalse(defaults.getBoolean("autoDownloadStatus"))
    assertEquals(300, defaults.getInt("maxMessagesPerChat"))

    val (startCode, startBody) =
      WhatsAppProxyHandler.handleApi(context, "POST", "/api/wa/engine/start", emptyMap(), "{}")
    assertEquals(503, startCode)
    assertTrue(startBody.contains("RUNTIME_MISSING"))

    val (evtCode, evtBody) =
      WhatsAppProxyHandler.handleApi(context, "GET", "/api/wa/events", mapOf("since" to "0"), "")
    assertEquals(200, evtCode)
    val evtJson = JSONObject(evtBody)
    assertTrue(evtJson.has("latestSeq"))
    assertTrue(evtJson.has("events"))

    val (unknownCode, unknownBody) =
      WhatsAppProxyHandler.handleApi(context, "GET", "/api/wa/does-not-exist", emptyMap(), "")
    assertEquals(404, unknownCode)
    assertTrue(unknownBody.contains("NOT_FOUND"))
  }

  @Test
  fun proxyHandler_forwardsAuthenticatedLoopbackCalls_andBlocksTraversal() {
    val secretKey = "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"
    var seenAuthHeader = ""
    var seenCheckMethod = ""
    var seenCheckBody = ""

    val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
    val port = server.address.port
    server.createContext("/v1/chats") { ex ->
      seenAuthHeader = ex.requestHeaders.getFirst("Authorization").orEmpty()
      val resp = """{"chats":[{"id":"256754851585@s.whatsapp.net","name":"Test"}]}""".toByteArray(StandardCharsets.UTF_8)
      ex.responseHeaders.add("Content-Type", "application/json")
      ex.sendResponseHeaders(200, resp.size.toLong())
      ex.responseBody.use { it.write(resp) }
    }
    server.createContext("/v1/contacts/check") { ex ->
      seenCheckMethod = ex.requestMethod
      seenCheckBody = ex.requestBody.bufferedReader(StandardCharsets.UTF_8).use { it.readText() }
      val resp = """{"results":[{"exists":true,"jid":"256754851585@s.whatsapp.net"}]}""".toByteArray(StandardCharsets.UTF_8)
      ex.responseHeaders.add("Content-Type", "application/json")
      ex.sendResponseHeaders(200, resp.size.toLong())
      ex.responseBody.use { it.write(resp) }
    }
    server.start()
    try {
      WhatsAppKeystoreManager.testApiKeyOverride = secretKey
      WhatsAppKeystoreManager.testPortOverride = port

      val (chatsCode, chatsBody) =
        WhatsAppProxyHandler.handleApi(context, "GET", "/api/wa/chats", mapOf("limit" to "10"), "")
      assertEquals(200, chatsCode)
      assertEquals("Bearer $secretKey", seenAuthHeader)
      assertTrue(chatsBody.contains("256754851585@s.whatsapp.net"))
      assertFalse(chatsBody.contains(secretKey))

      val (chkCode, chkBody) =
        WhatsAppProxyHandler.handleApi(
          context,
          "POST",
          "/api/wa/contacts/check",
          emptyMap(),
          """{"numbers":["256754851585"]}""",
        )
      assertEquals(200, chkCode)
      assertEquals("POST", seenCheckMethod)
      assertTrue(seenCheckBody.contains("256754851585"))
      assertTrue(chkBody.contains("exists"))

      val baos = ByteArrayOutputStream()
      val (travCode, _) = WhatsAppProxyHandler.streamMedia(context, "../../etc/passwd", baos)
      assertEquals(403, travCode)
    } finally {
      server.stop(0)
    }
  }

  @Test
  fun webUiModule_matchesWmdPalette_hidesHostChrome_andIsStrictEs5Css2() {
    val html =
      WebUiTemplate.buildHtml(
        currentPath = "/",
        initialItemsJson = "[]",
        pinLockEnabled = false,
        geminiEnabled = false,
      )
    assertTrue(html.contains("id=\"tabWhatsAppBtn\""))
    assertTrue(html.contains("id=\"waFullscreenOverlay\""))
    assertTrue(html.contains("id=\"wmdExitBtn\""))
    assertTrue(html.contains("#0f172a"))
    assertTrue(html.contains("#22c55e"))
    assertTrue(html.contains("#f8fafc"))
    assertTrue(html.contains("#dcfce7"))
    assertTrue(html.contains("#ecfdf5"))
    assertTrue(html.contains("#dbeafe"))
    assertTrue(html.contains("#fef3c7"))
    assertTrue(html.contains("topbar") && html.contains("nav-shell") && html.contains("miniPlayerBar"))

    // Verify strict ES5 + CSS2 in WhatsAppWebUiModule for iPad 2 Safari compatibility
    val js = WhatsAppWebUiModule.JS
    val css = WhatsAppWebUiModule.CSS
    assertFalse("ES6 let found", Regex("\\blet\\s+").containsMatchIn(js))
    assertFalse("ES6 const found", Regex("\\bconst\\s+").containsMatchIn(js))
    assertFalse("ES6 arrow function found", js.contains("=>"))
    assertFalse("ES6 template literal found", js.contains("`"))
    assertFalse("CSS flexbox found", Regex("display\\s*:\\s*flex", RegexOption.IGNORE_CASE).containsMatchIn(css))
    assertFalse("CSS grid found", Regex("display\\s*:\\s*grid", RegexOption.IGNORE_CASE).containsMatchIn(css))
    assertFalse("CSS custom property found", css.contains("var(--"))
  }

  @Test
  fun backupRules_excludePrivateWhatsAppDirectoryAndPrefs() {
    val backupXml = File("src/main/res/xml/backup_rules.xml").readText()
    val extractXml = File("src/main/res/xml/data_extraction_rules.xml").readText()

    assertTrue(backupXml.contains("whatsapp/"))
    assertTrue(backupXml.contains("lan_filebox_wa_prefs.xml"))
    assertTrue(extractXml.contains("whatsapp/"))
    assertTrue(extractXml.contains("lan_filebox_wa_prefs.xml"))
  }
}
