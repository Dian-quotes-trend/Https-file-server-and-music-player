package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.lanfilebox.CapabilityCatalog
import com.example.lanfilebox.CapabilityTier
import com.example.lanfilebox.FileServerEngine
import com.example.lanfilebox.GeminiAssistantManager
import com.example.lanfilebox.HostAccessibilityManager
import com.example.lanfilebox.WebUiTemplate
import java.io.File
import java.net.HttpURLConnection
import java.net.ServerSocket
import java.net.URL
import java.nio.charset.StandardCharsets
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
class GeminiAndDiagnosticsTest {

  private lateinit var context: Context
  private lateinit var prefs: ServerPreferences
  private lateinit var statsProvider: DeviceStatsProvider
  private lateinit var tempRoot: File
  private lateinit var engine: FileServerEngine
  private var port: Int = 0

  private val lastCapturedCalls = mutableListOf<String>()

  private fun resolveSafe(relPath: String): File? {
    val canonicalRoot = tempRoot.canonicalFile
    val cleaned = relPath.trim().replace('\\', '/').removePrefix("/")
    val candidate = if (cleaned.isEmpty()) canonicalRoot else File(canonicalRoot, cleaned)
    val canonicalTarget = candidate.canonicalFile
    val rootPath = canonicalRoot.path
    val targetPath = canonicalTarget.path
    return if (targetPath == rootPath || targetPath.startsWith(rootPath + File.separator)) {
      canonicalTarget
    } else {
      null
    }
  }

  private fun request(
    method: String,
    path: String,
    body: String? = null,
    contentType: String = "application/x-www-form-urlencoded",
  ): Pair<Int, String> {
    val conn = URL("http://127.0.0.1:$port$path").openConnection() as HttpURLConnection
    conn.requestMethod = method
    conn.connectTimeout = 4_000
    conn.readTimeout = 4_000
    if (body != null) {
      conn.doOutput = true
      conn.setRequestProperty("Content-Type", contentType)
      conn.outputStream.use { it.write(body.toByteArray(StandardCharsets.UTF_8)) }
    }
    val code = conn.responseCode
    val stream = if (code in 200..399) conn.inputStream else conn.errorStream
    val text = stream?.bufferedReader(StandardCharsets.UTF_8)?.use { it.readText() }.orEmpty()
    conn.disconnect()
    return code to text
  }

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    prefs = ServerPreferences(context)
    prefs.setGeminiEnabled(false)
    prefs.clearPinCode()
    statsProvider = DeviceStatsProvider(context)
    GeminiAssistantManager.clearPendingTokensForTest()
    HostAccessibilityManager.resetForTest()
    lastCapturedCalls.clear()

    tempRoot = File(context.cacheDir, "gemini_diag_test_${System.nanoTime()}").apply { mkdirs() }
    File(tempRoot, "sample.txt").writeText("Hello assistant")

    port = ServerSocket(0).use { it.localPort }
    engine =
      FileServerEngine(
        rootDir = tempRoot,
        port = port,
        onRootHtml = { relPath ->
          WebUiTemplate.buildHtml(
            currentPath = relPath,
            deviceModel = "Test Host",
            geminiEnabled = prefs.isGeminiEnabled(),
          )
        },
        onListJson = { _, _ -> "[]" },
        onStatsJson = { statsProvider.toStatsJson(tempRoot) },
        onDeletePost = { relPath ->
          val target = resolveSafe(relPath)
          if (target != null && target.exists() && target.delete()) {
            200 to """{"ok":true}"""
          } else {
            404 to """{"ok":false}"""
          }
        },
        onUploadPost = { _, _, _, _ -> 200 to """{"ok":true}""" },
        onHostApi = { method, path, queryParams, bodyParams ->
          lastCapturedCalls.add("$method $path q=$queryParams b=$bodyParams")
          when {
            method == "GET" && path == "/api/host/clipboard" -> 200 to """{"ok":true,"text":"copied"}"""
            method == "POST" && path == "/api/host/clipboard" -> {
              200 to JSONObject().put("ok", true).put("text", bodyParams["text"].orEmpty()).toString()
            }
            method == "POST" && path == "/api/host/volumes" -> {
              200 to JSONObject()
                .put("ok", true)
                .put("stream", bodyParams["stream"].orEmpty())
                .put("percent", bodyParams["percent"].orEmpty())
                .toString()
            }
            method == "POST" && path == "/api/host/torch" -> {
              200 to JSONObject().put("ok", true).put("torchOn", bodyParams["on"].orEmpty()).toString()
            }
            else -> 404 to """{"ok":false}"""
          }
        },
        onAudioApi = { method, path, _, bodyParams ->
          lastCapturedCalls.add("$method $path b=$bodyParams")
          200 to JSONObject().put("ok", true).put("audioPath", path).toString()
        },
        onAppsApi = { method, path, _, _ ->
          lastCapturedCalls.add("$method $path")
          200 to """{"ok":true,"apps":[{"label":"Settings","packageName":"com.android.settings"}]}"""
        },
        onNotificationsApi = { method, path, _, bodyParams ->
          lastCapturedCalls.add("$method $path b=$bodyParams")
          200 to JSONObject()
            .put("ok", true)
            .put("key", bodyParams["key"].orEmpty())
            .put("replyText", bodyParams["replyText"].orEmpty())
            .toString()
        },
        onDiagnosticsJson = {
          val obj = JSONObject()
          obj.put("ok", true)
          obj.put("serviceRunning", true)
          obj.put("boundIp", "192.168.1.42")
          obj.put("port", port)
          obj.put("wakeLockHeld", true)
          obj.put("wifiLockHeld", false)
          obj.put("notificationAccessGranted", false)
          obj.put("allFilesAccessGranted", true)
          obj.put("accessibilityEnabled", HostAccessibilityManager.isServiceEnabledInSettings(context))
          obj.put("geminiEnabled", prefs.isGeminiEnabled())
          obj.put("lastBootStart", prefs.getLastBootStart())
          obj.put(
            "capabilities",
            CapabilityCatalog.buildCatalogArray(
              allFilesGranted = true,
              notificationAccessGranted = false,
              accessibilityEnabled = false,
              geminiEnabled = prefs.isGeminiEnabled(),
              cameraGranted = false,
              dndGranted = false,
              smsGranted = false,
              locationGranted = false,
              writeSettingsGranted = false,
            ),
          )
          obj.toString()
        },
        onAccessibilityApi = { method, path, _, bodyParams ->
          when {
            method == "GET" && path == "/api/accessibility/status" -> {
              200 to HostAccessibilityManager.getStatusJson(context)
            }
            method == "POST" && path == "/api/accessibility/action" -> {
              HostAccessibilityManager.performAction(
                context,
                bodyParams["action"].orEmpty(),
                bodyParams["text"].orEmpty(),
              )
            }
            else -> 404 to """{"ok":false}"""
          }
        },
        onAiApi = { method, path, _, bodyParams ->
          when {
            method == "GET" && path == "/api/ai/status" -> {
              200 to JSONObject().put("ok", true).put("geminiEnabled", prefs.isGeminiEnabled()).toString()
            }
            method == "POST" && path == "/api/ai/command" -> {
              GeminiAssistantManager.handleCommand(
                context = context,
                rootDir = tempRoot,
                statsProvider = statsProvider,
                prefs = prefs,
                resolveSafe = ::resolveSafe,
                prompt = bodyParams["prompt"].orEmpty(),
                currentPath = bodyParams["path"].orEmpty().ifBlank { "/" },
              )
            }
            method == "POST" && path == "/api/ai/confirm" -> {
              val approveRaw = bodyParams["approve"].orEmpty().lowercase()
              val approve = approveRaw == "1" || approveRaw == "true" || approveRaw == "yes"
              GeminiAssistantManager.confirmPendingAction(
                context = context,
                rootDir = tempRoot,
                prefs = prefs,
                resolveSafe = ::resolveSafe,
                token = bodyParams["token"].orEmpty(),
                approve = approve,
              )
            }
            else -> 404 to """{"ok":false}"""
          }
        },
      )
    engine.start()
  }

  @After
  fun tearDown() {
    engine.stop()
    GeminiAssistantManager.clearPendingTokensForTest()
    HostAccessibilityManager.resetForTest()
    tempRoot.deleteRecursively()
  }

  @Test
  fun `gemini disabled by default returns 403 and hides assistant tab completely`() {
    assertFalse(prefs.isGeminiEnabled())

    val (cmdCode, cmdBody) =
      request("POST", "/api/ai/command", """{"prompt":"check battery"}""", "application/json")
    assertEquals(403, cmdCode)
    val cmdJson = JSONObject(cmdBody)
    assertFalse(cmdJson.getBoolean("ok"))
    assertEquals("Gemini AI is disabled in host settings", cmdJson.getString("reason"))

    val (confCode, _) =
      request("POST", "/api/ai/confirm", """{"token":"abc","approve":"1"}""", "application/json")
    assertEquals(403, confCode)

    val htmlOff = WebUiTemplate.buildHtml(geminiEnabled = false)
    assertFalse(htmlOff.contains("""id="tabAssistantBtn""""))
    assertFalse(htmlOff.contains("""id="tabAssistantPanel""""))
    assertTrue(htmlOff.contains("""id="tabDiagnosticsBtn""""))
    assertTrue(htmlOff.contains("""id="tabDiagnosticsPanel""""))
    assertTrue(htmlOff.contains("""id="a11yBackBtn""""))

    val htmlOn = WebUiTemplate.buildHtml(geminiEnabled = true)
    assertTrue(htmlOn.contains("""id="tabAssistantBtn""""))
    assertTrue(htmlOn.contains("""id="tabAssistantPanel""""))
    assertTrue(htmlOn.contains("""id="aiConfirmYesBtn""""))
  }

  @Test
  fun `confirmation tokens are single use cancellable and enforce expiry`() {
    prefs.setGeminiEnabled(true)
    val targetFile = File(tempRoot, "sample.txt")
    assertTrue(targetFile.exists())

    // Cancel preserves file and consumes token.
    val cancelTok =
      GeminiAssistantManager.createPendingConfirmation(
        tool = "delete_file",
        summary = "Delete '/sample.txt'?",
        args = mapOf("path" to "/sample.txt"),
      )
    val (cancelCode, cancelBody) =
      request("POST", "/api/ai/confirm", """{"token":"${cancelTok.token}","approve":"0"}""", "application/json")
    assertEquals(200, cancelCode)
    assertTrue(JSONObject(cancelBody).getBoolean("cancelled"))
    assertTrue(targetFile.exists())

    // Replaying consumed token fails with 404.
    val (replayCancelCode, _) =
      request("POST", "/api/ai/confirm", """{"token":"${cancelTok.token}","approve":"1"}""", "application/json")
    assertEquals(404, replayCancelCode)
    assertTrue(targetFile.exists())

    // Expired token is pruned and rejected.
    val expiredTok =
      GeminiAssistantManager.createPendingConfirmation(
        tool = "delete_file",
        summary = "Delete expired?",
        args = mapOf("path" to "/sample.txt"),
        nowMs = System.currentTimeMillis() - 10 * 60 * 1000L,
      )
    val (expCode, _) =
      request("POST", "/api/ai/confirm", """{"token":"${expiredTok.token}","approve":"1"}""", "application/json")
    assertEquals(404, expCode)
    assertTrue(targetFile.exists())

    // Valid approval executes delete_file once and cannot be replayed.
    val deleteTok =
      GeminiAssistantManager.createPendingConfirmation(
        tool = "delete_file",
        summary = "Delete '/sample.txt'?",
        args = mapOf("path" to "/sample.txt"),
      )
    val (okCode, okBody) =
      request("POST", "/api/ai/confirm", """{"token":"${deleteTok.token}","approve":"1"}""", "application/json")
    assertEquals(200, okCode)
    assertTrue(JSONObject(okBody).getBoolean("confirmed"))
    assertFalse(targetFile.exists())

    val (replayCode, _) =
      request("POST", "/api/ai/confirm", """{"token":"${deleteTok.token}","approve":"1"}""", "application/json")
    assertEquals(404, replayCode)
  }

  @Test
  fun `diagnostics and capability catalog report all tiers accurately`() {
    val (code, body) = request("GET", "/api/diagnostics")
    assertEquals(200, code)
    val json = JSONObject(body)
    assertTrue(json.getBoolean("serviceRunning"))
    assertEquals("192.168.1.42", json.getString("boundIp"))
    assertEquals(port, json.getInt("port"))
    assertTrue(json.has("wakeLockHeld"))
    assertTrue(json.has("wifiLockHeld"))
    assertTrue(json.has("notificationAccessGranted"))
    assertTrue(json.has("allFilesAccessGranted"))
    assertTrue(json.has("accessibilityEnabled"))
    assertFalse(json.getBoolean("geminiEnabled"))
    assertTrue(json.has("lastBootStart"))

    val caps = json.getJSONArray("capabilities")
    val tiers = mutableSetOf<String>()
    for (i in 0 until caps.length()) {
      tiers.add(caps.getJSONObject(i).getString("tier"))
    }
    assertTrue(tiers.contains(CapabilityTier.STANDARD.name))
    assertTrue(tiers.contains(CapabilityTier.ELEVATED_OPTIONAL.name))
    assertTrue(tiers.contains(CapabilityTier.UNSUPPORTED_API.name))
  }

  @Test
  fun `accessibility bridge fails gracefully when disabled and handles json action when enabled`() {
    HostAccessibilityManager.setTestState(enabled = false)
    val (offCode, offBody) =
      request("POST", "/api/accessibility/action", """{"action":"home"}""", "application/json")
    assertEquals(403, offCode)
    val offJson = JSONObject(offBody)
    assertFalse(offJson.getBoolean("ok"))
    assertEquals(CapabilityTier.ELEVATED_OPTIONAL.name, offJson.getString("capabilityTier"))
    assertTrue(offJson.getString("reason").isNotBlank())
    assertTrue(offJson.getString("requiredSetup").isNotBlank())

    HostAccessibilityManager.setTestState(
      enabled = true,
      handler = { action, text ->
        200 to JSONObject()
          .put("ok", true)
          .put("capabilityTier", CapabilityTier.ELEVATED_OPTIONAL.name)
          .put("action", action)
          .put("text", text)
          .put("message", "Executed $action")
          .toString()
      },
    )
    val (onCode, onBody) =
      request("POST", "/api/accessibility/action", """{"action":"click","text":"Allow"}""", "application/json")
    assertEquals(200, onCode)
    val onJson = JSONObject(onBody)
    assertTrue(onJson.getBoolean("ok"))
    assertEquals("click", onJson.getString("action"))
    assertEquals("Allow", onJson.getString("text"))
  }

  @Test
  fun `normalized endpoints and json post bodies route properly`() {
    val (telCode, telBody) = request("GET", "/api/telemetry")
    assertEquals(200, telCode)
    assertTrue(JSONObject(telBody).has("batteryPercent"))

    val (appsCode, appsBody) = request("GET", "/api/apps")
    assertEquals(200, appsCode)
    assertTrue(JSONObject(appsBody).getBoolean("ok"))

    val (clipGetCode, clipGetBody) = request("GET", "/api/clipboard")
    assertEquals(200, clipGetCode)
    assertEquals("copied", JSONObject(clipGetBody).getString("text"))

    val (clipPostCode, clipPostBody) =
      request("POST", "/api/clipboard", """{"text":"from ipad"}""", "application/json")
    assertEquals(200, clipPostCode)
    assertEquals("from ipad", JSONObject(clipPostBody).getString("text"))

    val (volCode, volBody) =
      request("POST", "/api/controls/volume", """{"stream":"media","percent":65}""", "application/json")
    assertEquals(200, volCode)
    assertEquals("65", JSONObject(volBody).getString("percent"))

    val (torchCode, torchBody) =
      request("POST", "/api/controls/torch", """{"on":true}""", "application/json")
    assertEquals(200, torchCode)
    assertEquals("true", JSONObject(torchBody).getString("torchOn"))

    val (mediaCode, mediaBody) =
      request("POST", "/api/controls/media", """{"action":"next"}""", "application/json")
    assertEquals(200, mediaCode)
    assertEquals("/api/audio/next", JSONObject(mediaBody).getString("audioPath"))

    val (replyCode, replyBody) =
      request("POST", "/api/notifications/reply", """{"key":"k1","replyText":"On my way"}""", "application/json")
    assertEquals(200, replyCode)
    assertEquals("On my way", JSONObject(replyBody).getString("replyText"))
  }
}
