package com.example

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.core.content.IntentCompat
import androidx.test.core.app.ApplicationProvider
import com.example.lanfilebox.FileServerEngine
import com.example.lanfilebox.SafDriveManager
import com.example.lanfilebox.StorageVolumeInfo
import com.example.lanfilebox.StorageVolumeRegistry
import com.example.lanfilebox.StorageVolumeType
import java.io.File
import java.net.HttpURLConnection
import java.net.ServerSocket
import java.net.URL
import java.nio.charset.StandardCharsets
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SafDriveManagerTest {

  private lateinit var context: Context
  private lateinit var internalRoot: File
  private var engine: FileServerEngine? = null
  private var port: Int = 0

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    internalRoot = File(context.cacheDir, "saf_test_${System.nanoTime()}").apply { mkdirs() }
    StorageVolumeRegistry.resetForTest()
  }

  @After
  fun tearDown() {
    engine?.stop()
    engine = null
    StorageVolumeRegistry.resetForTest()
    internalRoot.deleteRecursively()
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

  @Test
  fun `toVolumeJson includes hasSafGrant and accessSource fields`() {
    val safVol =
      StorageVolumeInfo(
        id = "usb-1a2b-3c4d",
        label = "USB Drive (1A2B-3C4D)",
        type = StorageVolumeType.USB_OTG,
        rootDir = File("/storage/1A2B-3C4D"),
        mountState = "mounted",
        isRemovable = true,
        writable = true,
        totalBytes = 0L,
        freeBytes = 0L,
        usedBytes = 0L,
        usedPercent = 0,
        readable = true,
        treeUri = "content://com.android.externalstorage.documents/tree/1A2B-3C4D%3A",
        hasSafGrant = true,
        accessSource = "saf",
      )
    val json = StorageVolumeRegistry.toVolumeJson(safVol)
    assertTrue(json.getBoolean("readable"))
    assertTrue(json.getBoolean("writable"))
    assertTrue(json.getBoolean("hasSafGrant"))
    assertEquals("saf", json.getString("accessSource"))

    val fileVol = safVol.copy(id = "usb-file", hasSafGrant = false, accessSource = "file")
    val fileJson = StorageVolumeRegistry.toVolumeJson(fileVol)
    assertFalse(fileJson.getBoolean("hasSafGrant"))
    assertEquals("file", fileJson.getString("accessSource"))
  }

  @Test
  fun `buildOpenTreeIntent requests persistable read write tree access`() {
    val vol =
      StorageVolumeInfo(
        id = "usb-1a2b-3c4d",
        label = "USB Flash",
        type = StorageVolumeType.USB_OTG,
        rootDir = File("/storage/1A2B-3C4D"),
        mountState = "mounted",
        isRemovable = true,
        writable = false,
        totalBytes = 0L,
        freeBytes = 0L,
        usedBytes = 0L,
        usedPercent = 0,
        readable = false,
      )
    val intent = SafDriveManager.buildOpenTreeIntent(context, vol)
    assertEquals(Intent.ACTION_OPEN_DOCUMENT_TREE, intent.action)
    assertTrue((intent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION) != 0)
    assertTrue((intent.flags and Intent.FLAG_GRANT_WRITE_URI_PERMISSION) != 0)
    assertTrue((intent.flags and Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION) != 0)
    val initialUri =
      IntentCompat.getParcelableExtra(intent, DocumentsContract.EXTRA_INITIAL_URI, Uri::class.java)
    assertNotNull(initialUri)
    assertTrue(initialUri.toString().contains("1A2B-3C4D"))
  }

  @Test
  fun `resolveDocument rejects path traversal segments`() {
    val treeUri = Uri.parse("content://com.android.externalstorage.documents/tree/1A2B-3C4D%3A")
    assertNull(SafDriveManager.resolveDocument(context, treeUri, "../secret.txt"))
    assertNull(SafDriveManager.resolveDocument(context, treeUri, "/Movies/../../etc/passwd"))
  }

  @Test
  fun `file server engine delegates non internal routes to saf callbacks`() {
    port = ServerSocket(0).use { it.localPort }
    var lastMkdir = ""
    var lastRename = ""
    var lastDelete = ""
    var zipCalled = false
    var batchZipCalled = false
    var batchDeleteCount = 0

    val srv =
      FileServerEngine(
        rootDir = internalRoot,
        port = port,
        onRootHtml = { "<html></html>" },
        onListJson = { _, _ -> """{"ok":true,"drive":"internal","items":[]}""" },
        onStatsJson = { """{"ok":true}""" },
        onDeletePost = { 200 to """{"ok":true,"source":"internal"}""" },
        onUploadPost = { _, _, _, _ -> 200 to """{"ok":true}""" },
        onResolveDriveRoot = { null },
        onDriveListJson = { driveId, relPath, _, _ ->
          if (driveId == "usb-saf") {
            """{"ok":true,"drive":"usb-saf","path":"$relPath","accessSource":"saf","items":[{"name":"clip.mp4","isDirectory":false,"modified":"2026-12-21 10:00","hasThumb":false}]}"""
          } else {
            null
          }
        },
        onDriveFileStream = { driveId, relPath, _, _, out ->
          if (driveId == "usb-saf" && relPath == "/hello.txt") {
            val bytes = "SAF-CONTENT".toByteArray(Charsets.UTF_8)
            val header =
              "HTTP/1.1 200 OK\r\nContent-Type: text/plain\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\n\r\n"
            out.write(header.toByteArray(Charsets.ISO_8859_1))
            out.write(bytes)
            out.flush()
            200 to bytes.size.toLong()
          } else {
            null
          }
        },
        onDriveZipStream = { driveId, _, out ->
          if (driveId == "usb-saf") {
            zipCalled = true
            out.write(byteArrayOf(0x50, 0x4B, 0x05, 0x06))
            true
          } else {
            false
          }
        },
        onDriveBatchZipStream = { driveId, paths, out ->
          if (driveId == "usb-saf" && paths.size == 2) {
            batchZipCalled = true
            out.write(byteArrayOf(0x50, 0x4B, 0x05, 0x06))
            true
          } else {
            false
          }
        },
        onDriveBatchDeletePost = { driveId, paths ->
          if (driveId == "usb-saf") {
            batchDeleteCount = paths.size
            200 to """{"ok":true,"deleted":${paths.size},"failed":0}"""
          } else null
        },
        onDriveMkdirPost = { driveId, parentRel, name ->
          if (driveId == "usb-saf") {
            lastMkdir = "$parentRel|$name"
            200 to """{"ok":true,"name":"$name"}"""
          } else null
        },
        onDriveRenamePost = { driveId, targetRel, newName ->
          if (driveId == "usb-saf") {
            lastRename = "$targetRel|$newName"
            200 to """{"ok":true,"name":"$newName"}"""
          } else null
        },
        onDriveDeletePost = { driveId, targetRel ->
          if (driveId == "usb-saf") {
            lastDelete = targetRel
            200 to """{"ok":true,"deleted":"$targetRel"}"""
          } else null
        },
      )
    engine = srv
    srv.start()

    val (listCode, listBody) = request("GET", "/api/list?drive=usb-saf&path=/Movies")
    assertEquals(200, listCode)
    val listJson = JSONObject(listBody)
    assertEquals("saf", listJson.getString("accessSource"))
    assertEquals("/Movies", listJson.getString("path"))
    assertFalse(listJson.getJSONArray("items").getJSONObject(0).getBoolean("isDirectory"))

    val (dlCode, dlBody) = request("GET", "/download?drive=usb-saf&path=/hello.txt")
    assertEquals(200, dlCode)
    assertEquals("SAF-CONTENT", dlBody)

    val (zipCode, _) = request("GET", "/download-zip?drive=usb-saf&path=/Movies")
    assertEquals(200, zipCode)
    assertTrue(zipCalled)

    val (bZipCode, _) = request("POST", "/batch-zip", "drive=usb-saf&path=%2Fa.txt&path=%2Fb.txt")
    assertEquals(200, bZipCode)
    assertTrue(batchZipCalled)

    val (bDelCode, bDelBody) = request("POST", "/api/batch-delete", "drive=usb-saf&path=%2Fa.txt&path=%2Fb.txt")
    assertEquals(200, bDelCode)
    assertEquals(2, batchDeleteCount)
    assertEquals(2, JSONObject(bDelBody).getInt("deleted"))

    val (mkdirCode, _) = request("POST", "/api/mkdir", "drive=usb-saf&path=/&name=Trips")
    assertEquals(200, mkdirCode)
    assertEquals("/|Trips", lastMkdir)

    val (renCode, _) = request("POST", "/api/rename", "drive=usb-saf&path=/a.txt&newName=b.txt")
    assertEquals(200, renCode)
    assertEquals("/a.txt|b.txt", lastRename)

    val (delCode, _) = request("POST", "/api/delete", "drive=usb-saf&path=/b.txt")
    assertEquals(200, delCode)
    assertEquals("/b.txt", lastDelete)

    // Internal drive still uses its own handler.
    val (intDelCode, intDelBody) = request("POST", "/api/delete", "drive=internal&path=/x.txt")
    assertEquals(200, intDelCode)
    assertEquals("internal", JSONObject(intDelBody).getString("source"))
  }

  @Test
  fun `transferTargets blocks root cycle and same folder moves`() {
    val safVol =
      StorageVolumeInfo(
        id = "usb-saf",
        label = "USB SAF",
        type = StorageVolumeType.USB_OTG,
        rootDir = File("/storage/1A2B-3C4D"),
        mountState = "mounted",
        isRemovable = true,
        writable = true,
        totalBytes = 0L,
        freeBytes = 0L,
        usedBytes = 0L,
        usedPercent = 0,
        readable = true,
        treeUri = "content://com.android.externalstorage.documents/tree/1A2B-3C4D%3A",
        hasSafGrant = true,
        accessSource = "saf",
      )

    val (rootCode, rootBody) =
      SafDriveManager.transferTargets(context, safVol, safVol, "/Backup", listOf("/"), isCopy = false)
    assertEquals(400, rootCode)
    assertFalse(JSONObject(rootBody).getBoolean("ok"))

    val (cycleCode, cycleBody) =
      SafDriveManager.transferTargets(context, safVol, safVol, "/Movies/Sub", listOf("/Movies"), isCopy = false)
    assertEquals(400, cycleCode)
    assertFalse(JSONObject(cycleBody).getBoolean("ok"))

    val (sameCode, sameBody) =
      SafDriveManager.transferTargets(context, safVol, safVol, "/Movies", listOf("/Movies/clip.mp4"), isCopy = false)
    assertEquals(400, sameCode)
    assertFalse(JSONObject(sameBody).getBoolean("ok"))
  }
}
