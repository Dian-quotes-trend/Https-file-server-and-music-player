package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.lanfilebox.FileServerEngine
import com.example.lanfilebox.GeminiAssistantManager
import com.example.lanfilebox.StorageOperations
import com.example.lanfilebox.StorageVolumeInfo
import com.example.lanfilebox.StorageVolumeRegistry
import com.example.lanfilebox.StorageVolumeType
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
class StorageVolumesAndMoveTest {

  private lateinit var context: Context
  private lateinit var prefs: ServerPreferences
  private lateinit var statsProvider: DeviceStatsProvider
  private lateinit var internalRoot: File
  private lateinit var usbRoot: File
  private lateinit var sdRoot: File
  private lateinit var engine: FileServerEngine
  private var port: Int = 0

  private fun makeVolume(id: String, label: String, type: StorageVolumeType, dir: File): StorageVolumeInfo {
    return StorageVolumeInfo(
      id = id,
      label = label,
      type = type,
      rootDir = dir,
      mountState = "mounted",
      isRemovable = type != StorageVolumeType.INTERNAL,
      writable = dir.canWrite(),
      totalBytes = 64L * 1024L * 1024L * 1024L,
      freeBytes = 48L * 1024L * 1024L * 1024L,
      usedBytes = 16L * 1024L * 1024L * 1024L,
      usedPercent = 25,
    )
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

    val base = File(context.cacheDir, "volumes_move_test_${System.nanoTime()}").apply { mkdirs() }
    internalRoot = File(base, "internal").apply { mkdirs() }
    usbRoot = File(base, "usb_otg").apply { mkdirs() }
    sdRoot = File(base, "sd_card").apply { mkdirs() }

    File(internalRoot, "docs").mkdirs()
    File(internalRoot, "archive").mkdirs()
    File(internalRoot, "report.txt").writeText("Quarterly report payload")
    File(internalRoot, "alpha.txt").writeText("Alpha batch")
    File(internalRoot, "beta.txt").writeText("Beta batch")
    File(internalRoot, "docs/nested.txt").writeText("Nested")
    File(usbRoot, "otg_photo.jpg").writeBytes(ByteArray(32) { it.toByte() })
    File(usbRoot, "incoming").mkdirs()
    File(sdRoot, "music").mkdirs()

    StorageVolumeRegistry.setTestVolumes(
      listOf(
        makeVolume("internal", "Internal Storage", StorageVolumeType.INTERNAL, internalRoot),
        makeVolume("usb-sandisk", "USB Flash Drive", StorageVolumeType.USB_OTG, usbRoot),
        makeVolume("sd-1234", "SD Card", StorageVolumeType.SD_CARD, sdRoot),
      ),
    )

    port = ServerSocket(0).use { it.localPort }
    engine =
      FileServerEngine(
        rootDir = internalRoot,
        port = port,
        onRootHtml = { relPath ->
          WebUiTemplate.buildHtml(
            currentPath = relPath,
            deviceModel = "Test Host",
            geminiEnabled = prefs.isGeminiEnabled(),
          )
        },
        onListJson = { _, _ -> "[]" },
        onStatsJson = { statsProvider.toStatsJson(internalRoot) },
        onDeletePost = { 404 to """{"ok":false}""" },
        onUploadPost = { _, _, _, _ -> 200 to """{"ok":true}""" },
        onDrivesJson = { StorageVolumeRegistry.toDrivesJson(context, internalRoot) },
        onResolveDriveRoot = { driveId ->
          StorageVolumeRegistry.getVolume(driveId, context, internalRoot)?.rootDir
        },
        onDriveStatsJson = { driveId ->
          val root = StorageVolumeRegistry.getVolume(driveId, context, internalRoot)?.rootDir ?: internalRoot
          statsProvider.toStatsJson(root)
        },
        onMovePost = { srcDrive, dstDrive, dstDir, paths ->
          val srcVol = StorageVolumeRegistry.getVolume(srcDrive, context, internalRoot)
          val dstVol = StorageVolumeRegistry.getVolume(dstDrive, context, internalRoot)
          if (srcVol == null) {
            404 to """{"ok":false,"error":"Source storage drive not found or disconnected."}"""
          } else if (dstVol == null) {
            404 to """{"ok":false,"error":"Destination storage drive not found or disconnected."}"""
          } else {
            StorageOperations.moveTargets(
              sourceRootDir = srcVol.rootDir,
              destRootDir = dstVol.rootDir,
              resolveSourceSafe = { rel -> StorageVolumeRegistry.resolveSafeTarget(srcVol, rel) },
              destDir = StorageVolumeRegistry.resolveSafeTarget(dstVol, dstDir),
              paths = paths,
              sourceDriveId = srcVol.id,
              destDriveId = dstVol.id,
            )
          }
        },
        onAiApi = { method, path, _, bodyParams ->
          when {
            method == "POST" && path == "/api/ai/chat" -> {
              GeminiAssistantManager.handleChat(
                prefs = prefs,
                message = bodyParams["message"].orEmpty(),
                historyJson = bodyParams["history"].orEmpty().ifBlank { "[]" },
              )
            }
            method == "POST" && path == "/api/ai/confirm" -> {
              val approveRaw = bodyParams["approve"].orEmpty().lowercase()
              val approve = approveRaw == "1" || approveRaw == "true" || approveRaw == "yes"
              GeminiAssistantManager.confirmPendingAction(
                context = context,
                rootDir = internalRoot,
                prefs = prefs,
                resolveSafe = { rel ->
                  val vol = StorageVolumeRegistry.getVolume("internal", context, internalRoot)!!
                  StorageVolumeRegistry.resolveSafeTarget(vol, rel)
                },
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
    StorageVolumeRegistry.resetForTest()
    internalRoot.parentFile?.deleteRecursively()
  }

  @Test
  fun `drives endpoint lists mounted volumes and browses otg securely`() {
    val (drivesCode, drivesBody) = request("GET", "/api/drives")
    assertEquals(200, drivesCode)
    val drivesJson = JSONObject(drivesBody)
    assertTrue(drivesJson.getBoolean("ok"))
    val arr = drivesJson.getJSONArray("drives")
    assertEquals(3, arr.length())
    assertEquals("internal", arr.getJSONObject(0).getString("id"))
    assertEquals("USB_OTG", arr.getJSONObject(1).getString("type"))
    assertTrue(arr.getJSONObject(1).getBoolean("writable"))
    assertEquals("mounted", arr.getJSONObject(1).getString("mountState"))
    assertEquals("SD_CARD", arr.getJSONObject(2).getString("type"))

    val (otgCode, otgBody) = request("GET", "/api/list?drive=usb-sandisk&path=/")
    assertEquals(200, otgCode)
    val otgJson = JSONObject(otgBody)
    val otgItems = otgJson.getJSONArray("items")
    val names = mutableListOf<String>()
    for (i in 0 until otgItems.length()) {
      names.add(otgItems.getJSONObject(i).getString("name"))
    }
    assertTrue(names.contains("otg_photo.jpg"))
    assertTrue(names.contains("incoming"))

    // Unknown drive returns 404.
    val (missingCode, _) = request("GET", "/api/list?drive=usb-gone&path=/")
    assertEquals(404, missingCode)

    // Path traversal on OTG drive is blocked.
    val (travCode, _) = request("GET", "/api/list?drive=usb-sandisk&path=../internal")
    assertEquals(403, travCode)
  }

  @Test
  fun `list dirsOnly returns folders only for move folder picker`() {
    val (code, body) = request("GET", "/api/list?path=/&dirsOnly=1")
    assertEquals(200, code)
    val items = JSONObject(body).getJSONArray("items")
    assertTrue(items.length() >= 2)
    for (i in 0 until items.length()) {
      assertTrue(items.getJSONObject(i).getBoolean("isDirectory"))
    }
  }

  @Test
  fun `move supports same drive single and batch plus cross drive verified move`() {
    // Same-drive single move
    val (sCode, sBody) =
      request(
        "POST",
        "/api/move",
        """{"sourceDrive":"internal","destDrive":"internal","destDir":"/docs","path":["/report.txt"]}""",
        "application/json",
      )
    assertEquals(200, sCode)
    assertEquals(1, JSONObject(sBody).getInt("moved"))
    assertFalse(File(internalRoot, "report.txt").exists())
    assertTrue(File(internalRoot, "docs/report.txt").exists())

    // Same-drive batch move via form encoding
    val (bCode, bBody) =
      request(
        "POST",
        "/api/move",
        "sourceDrive=internal&destDrive=internal&destDir=%2Farchive&path=%2Falpha.txt&path=%2Fbeta.txt",
      )
    assertEquals(200, bCode)
    assertEquals(2, JSONObject(bBody).getInt("moved"))
    assertFalse(File(internalRoot, "alpha.txt").exists())
    assertFalse(File(internalRoot, "beta.txt").exists())
    assertTrue(File(internalRoot, "archive/alpha.txt").exists())
    assertTrue(File(internalRoot, "archive/beta.txt").exists())

    // Cross-drive move: internal -> USB OTG (verified copy + delete source)
    val originalContent = File(internalRoot, "docs/report.txt").readText()
    val (xCode, xBody) =
      request(
        "POST",
        "/api/move",
        """{"sourceDrive":"internal","destDrive":"usb-sandisk","destDir":"/incoming","path":["/docs/report.txt"]}""",
        "application/json",
      )
    assertEquals(200, xCode)
    assertEquals(1, JSONObject(xBody).getInt("moved"))
    assertFalse(File(internalRoot, "docs/report.txt").exists())
    val movedFile = File(usbRoot, "incoming/report.txt")
    assertTrue(movedFile.exists())
    assertEquals(originalContent, movedFile.readText())
  }

  @Test
  fun `move blocks conflicts cycle moves and drive root moves`() {
    // Conflict (409)
    File(internalRoot, "docs/alpha.txt").writeText("existing")
    val (confCode, _) =
      request(
        "POST",
        "/api/move",
        "sourceDrive=internal&destDrive=internal&destDir=%2Fdocs&path=%2Falpha.txt",
      )
    assertEquals(409, confCode)
    assertTrue(File(internalRoot, "alpha.txt").exists())

    // Moving folder into itself (400)
    val (cycleCode, _) =
      request(
        "POST",
        "/api/move",
        "sourceDrive=internal&destDrive=internal&destDir=%2Fdocs&path=%2Fdocs",
      )
    assertEquals(400, cycleCode)

    // Moving drive root (400)
    val (rootCode, _) =
      request(
        "POST",
        "/api/move",
        "sourceDrive=internal&destDrive=internal&destDir=%2Farchive&path=%2F",
      )
    assertEquals(400, rootCode)
  }

  @Test
  fun `ai chat is blocked when disabled and web ui wires drives move and chat subtabs`() {
    val (chatCode, chatBody) =
      request("POST", "/api/ai/chat", "message=Hello%20Gemini&history=%5B%5D")
    assertEquals(403, chatCode)
    assertFalse(JSONObject(chatBody).getBoolean("ok"))

    val htmlOff = WebUiTemplate.buildHtml(geminiEnabled = false)
    assertTrue(htmlOff.contains("""id="drivesSwitcherBar""""))
    assertTrue(htmlOff.contains("""id="batchMoveBtn""""))
    assertTrue(htmlOff.contains("""id="moveModal""""))
    assertFalse(htmlOff.contains("""id="aiSubChatPanel""""))
    assertFalse(htmlOff.contains("""id="aiSubActionsPanel""""))

    val htmlOn = WebUiTemplate.buildHtml(geminiEnabled = true)
    assertTrue(htmlOn.contains("""id="aiSubChatBtn""""))
    assertTrue(htmlOn.contains("""id="aiSubActionsBtn""""))
    assertTrue(htmlOn.contains("""id="aiSubChatPanel""""))
    assertTrue(htmlOn.contains("""id="aiSubActionsPanel""""))
    assertTrue(htmlOn.contains("""id="aiPureChatInput""""))
    assertTrue(htmlOn.contains("""id="aiQuickChipsBar""""))
  }

  @Test
  fun `move_file confirmation token moves once and rejects replay`() {
    prefs.setGeminiEnabled(true)
    val srcFile = File(internalRoot, "report.txt")
    val dstFile = File(internalRoot, "archive/report.txt")
    assertTrue(srcFile.exists())

    val tok =
      GeminiAssistantManager.createPendingConfirmation(
        tool = "move_file",
        summary = "Move '/report.txt' to '/archive'?",
        args = mapOf("path" to "/report.txt", "destDir" to "/archive", "sourceDrive" to "internal", "destDrive" to "internal"),
      )
    val (okCode, okBody) =
      request("POST", "/api/ai/confirm", """{"token":"${tok.token}","approve":"1"}""", "application/json")
    assertEquals(200, okCode)
    assertTrue(JSONObject(okBody).getBoolean("confirmed"))
    assertFalse(srcFile.exists())
    assertTrue(dstFile.exists())

    val (replayCode, _) =
      request("POST", "/api/ai/confirm", """{"token":"${tok.token}","approve":"1"}""", "application/json")
    assertEquals(404, replayCode)
  }

  @Test
  fun `copy preserves originals for single batch cross drive and blocks conflicts`() {
    val origReport = File(internalRoot, "report.txt")
    val origText = origReport.readText()

    // Copy single file to USB OTG — original MUST still exist!
    val (xCode, xBody) =
      request(
        "POST",
        "/api/copy",
        """{"sourceDrive":"internal","destDrive":"usb-sandisk","destDir":"/incoming","paths":["/report.txt"]}""",
        "application/json",
      )
    assertEquals(200, xCode)
    assertEquals(1, JSONObject(xBody).getInt("copied"))
    assertTrue(origReport.exists())
    val otgCopy = File(usbRoot, "incoming/report.txt")
    assertTrue(otgCopy.exists())
    assertEquals(origText, otgCopy.readText())

    // Batch copy same-drive into /archive — originals remain!
    val (bCode, bBody) =
      request(
        "POST",
        "/api/copy",
        "sourceDrive=internal&destDrive=internal&destDir=%2Farchive&path=%2Falpha.txt&path=%2Fbeta.txt",
      )
    assertEquals(200, bCode)
    assertEquals(2, JSONObject(bBody).getInt("copied"))
    assertTrue(File(internalRoot, "alpha.txt").exists())
    assertTrue(File(internalRoot, "beta.txt").exists())
    assertTrue(File(internalRoot, "archive/alpha.txt").exists())
    assertTrue(File(internalRoot, "archive/beta.txt").exists())

    // Copying into the same folder returns 409 conflict.
    val (sameCode, _) =
      request(
        "POST",
        "/api/copy",
        "sourceDrive=internal&destDrive=internal&destDir=%2F&path=%2Freport.txt",
      )
    assertEquals(409, sameCode)

    // Copying folder into itself returns 400.
    val (cycleCode, _) =
      request(
        "POST",
        "/api/copy",
        "sourceDrive=internal&destDrive=internal&destDir=%2Fdocs&path=%2Fdocs",
      )
    assertEquals(400, cycleCode)

    // Web UI includes Copy Selected button and data-copy handlers.
    val html = WebUiTemplate.buildHtml(geminiEnabled = false)
    assertTrue(html.contains("""id="batchCopyBtn""""))
    assertTrue(html.contains("""data-copy="1""""))
    assertTrue(html.contains("/api/copy"))
    assertTrue(html.contains("overflow-x: auto;"))
    assertTrue(html.contains("table-layout: auto;"))
  }

  @Test
  fun `unreadable mounted drive emits readable false and accessHint honestly`() {
    val locked =
      StorageVolumeInfo(
        id = "usb-locked",
        label = "USB Drive (LOCKED)",
        type = StorageVolumeType.USB_OTG,
        rootDir = File(usbRoot.parentFile, "locked_missing"),
        mountState = "mounted",
        isRemovable = true,
        writable = false,
        totalBytes = 0L,
        freeBytes = 0L,
        usedBytes = 0L,
        usedPercent = 0,
        readable = false,
        accessHint = "Grant All Files Access in Settings → Access to browse this drive.",
      )
    StorageVolumeRegistry.setTestVolumes(
      listOf(
        makeVolume("internal", "Internal Storage", StorageVolumeType.INTERNAL, internalRoot),
        locked,
      ),
    )

    val (code, body) = request("GET", "/api/drives")
    assertEquals(200, code)
    val json = JSONObject(body)
    assertTrue(json.has("allFilesAccessGranted"))
    assertTrue(json.has("usbMassStorageCount"))
    val usb = json.getJSONArray("drives").getJSONObject(1)
    assertEquals("usb-locked", usb.getString("id"))
    assertFalse(usb.getBoolean("readable"))
    assertTrue(usb.getString("accessHint").contains("All Files Access"))
  }

  @Test
  fun `internal list blocks traversal and delete_file confirm respects sourceDrive`() {
    val (travCode, _) = request("GET", "/api/list?drive=internal&path=../outside")
    assertEquals(403, travCode)

    // Same filename on both internal and USB OTG — deleting on USB must keep internal untouched!
    val internalTwin = File(internalRoot, "twin.txt").apply { writeText("internal-keep") }
    val usbTwin = File(usbRoot, "twin.txt").apply { writeText("usb-delete") }
    prefs.setGeminiEnabled(true)

    val tok =
      GeminiAssistantManager.createPendingConfirmation(
        tool = "delete_file",
        summary = "Delete '/twin.txt' from 'usb-sandisk'?",
        args = mapOf("path" to "/twin.txt", "sourceDrive" to "usb-sandisk"),
      )
    val (okCode, okBody) =
      request("POST", "/api/ai/confirm", """{"token":"${tok.token}","approve":"1"}""", "application/json")
    assertEquals(200, okCode)
    assertTrue(JSONObject(okBody).getBoolean("confirmed"))
    assertTrue(internalTwin.exists())
    assertFalse(usbTwin.exists())
  }
}
