package com.example

import android.app.Application
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.example.lanfilebox.FileServerEngine
import com.example.lanfilebox.HostAudioManager
import com.example.lanfilebox.HostUtilitiesManager
import com.example.lanfilebox.StorageOperations
import com.example.lanfilebox.WebUiTemplate
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.ServerSocket
import java.net.URL
import java.nio.charset.StandardCharsets
import java.util.zip.ZipInputStream
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowMediaPlayer
import org.robolectric.shadows.util.DataSource

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FileServerEngineTest {

  private lateinit var context: Context
  private lateinit var tempRoot: File
  private lateinit var stagingDir: File
  private lateinit var engine: FileServerEngine
  private var port: Int = 0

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

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    tempRoot = File(context.cacheDir, "http_server_test_${System.nanoTime()}").apply { mkdirs() }
    stagingDir = File(context.cacheDir, "http_staging_test_${System.nanoTime()}").apply { mkdirs() }
    File(tempRoot, "notes.txt").writeText("Hello iPad 2 Safari!")
    File(tempRoot, "docs").mkdirs()
    File(tempRoot, "docs/guide.md").writeText("# Guide\nTest content")
    val musicDir = File(tempRoot, "Music").apply { mkdirs() }
    val track1 = File(musicDir, "01_sunrise.mp3").apply { writeText("fake mp3 1") }
    val track2 = File(musicDir, "02_sunset.mp3").apply { writeText("fake mp3 2") }
    ShadowMediaPlayer.addMediaInfo(
      DataSource.toDataSource(track1.absolutePath),
      ShadowMediaPlayer.MediaInfo(120_000, 0),
    )
    ShadowMediaPlayer.addMediaInfo(
      DataSource.toDataSource(track2.absolutePath),
      ShadowMediaPlayer.MediaInfo(180_000, 0),
    )

    val statsProvider = DeviceStatsProvider(context)
    port = ServerSocket(0).use { it.localPort }
    engine =
      FileServerEngine(
        rootDir = tempRoot,
        port = port,
        onRootHtml = { reqPath ->
          val targetDir =
            resolveSafe(reqPath)?.takeIf { it.exists() && it.isDirectory } ?: tempRoot
          val webPath = StorageOperations.toRelativeWebPath(tempRoot, targetDir)
          val itemsJson = StorageOperations.listItemsJson(tempRoot, targetDir, "")
          val stats = statsProvider.getStats(tempRoot)
          WebUiTemplate.buildHtml(
            currentPath = webPath,
            batteryPercent = stats.batteryPercent,
            isCharging = stats.isCharging,
            usedText = DeviceStats.formatBytes(stats.usedBytes),
            totalText = DeviceStats.formatBytes(stats.totalBytes),
            freeText = DeviceStats.formatBytes(stats.freeBytes),
            usedPercent = stats.usedPercent,
            initialItemsJson = itemsJson,
          )
        },
        onListJson = { relPath, query ->
          val targetDir = resolveSafe(relPath)
          if (targetDir == null || !targetDir.exists() || !targetDir.isDirectory) {
            """{"path":"/","items":[]}"""
          } else {
            StorageOperations.listDirectoryPayloadJson(tempRoot, targetDir, query)
          }
        },
        onStatsJson = {
          val stats = statsProvider.getStats(tempRoot)
          """{"batteryPercent":${stats.batteryPercent},"isCharging":${stats.isCharging},"usedBytes":${stats.usedBytes},"freeBytes":${stats.freeBytes},"totalBytes":${stats.totalBytes},"usedPercent":${stats.usedPercent}}"""
        },
        onDeletePost = { relPath ->
          val target = resolveSafe(relPath)
          StorageOperations.deleteTarget(tempRoot, target)
        },
        onUploadPost = { relPath, rawBodyStream, contentTypeHeader, contentLength ->
          val targetDir = resolveSafe(relPath)
          if (targetDir == null) {
            403 to """{"ok":false,"error":"Path outside allowed root directory"}"""
          } else {
            StorageOperations.handleMultipartUpload(
              rootDir = tempRoot,
              initialTargetDir = targetDir,
              resolveSafe = { p -> resolveSafe(p) },
              stagingDir = stagingDir,
              rawBodyStream = rawBodyStream,
              contentTypeHeader = contentTypeHeader,
              contentLength = contentLength,
            )
          }
        },
        bindAddress = "127.0.0.1",
        onAudioApi = { method, path, queryParams, bodyParams ->
          fun param(key: String): String = bodyParams[key] ?: queryParams[key] ?: ""
          when {
            method == "GET" && path == "/api/audio/status" ->
              200 to HostAudioManager.getStatusJson(context)
            method == "POST" && path == "/api/audio/play" -> {
              val rawPath = param("path").trim()
              val target = if (rawPath.isNotEmpty()) resolveSafe(rawPath) else null
              val dirParam = param("dir").trim()
              val browseDir = if (dirParam.isNotEmpty()) resolveSafe(dirParam) else tempRoot
              HostAudioManager.playTargetOrAuto(context, tempRoot, target, browseDir)
            }
            method == "POST" && path == "/api/audio/pause" -> HostAudioManager.pause(context)
            method == "POST" && path == "/api/audio/toggle" ->
              HostAudioManager.toggle(context, tempRoot, tempRoot)
            method == "POST" && path == "/api/audio/next" -> HostAudioManager.next(context)
            method == "POST" && path == "/api/audio/prev" -> HostAudioManager.previous(context)
            method == "POST" && path == "/api/audio/forward" ->
              HostAudioManager.seekBy(context, param("ms").toIntOrNull() ?: 15_000)
            method == "POST" && path == "/api/audio/back" ->
              HostAudioManager.seekBy(context, -(param("ms").toIntOrNull() ?: 15_000))
            method == "POST" && path == "/api/audio/stop" ->
              HostAudioManager.stop(context, clearQueue = false)
            method == "GET" && path == "/api/audio/queue" ->
              200 to HostAudioManager.getQueueJson(context)
            method == "POST" && path == "/api/audio/shuffle" ->
              HostAudioManager.toggleShuffle(context)
            method == "POST" && path == "/api/audio/repeat" ->
              HostAudioManager.cycleRepeat(context)
            method == "POST" && path == "/api/audio/select" ->
              HostAudioManager.selectTrack(context, param("index").toIntOrNull() ?: -1)
            else -> 404 to """{"ok":false,"error":"Unknown audio endpoint"}"""
          }
        },
        onHostApi = { method, path, queryParams, bodyParams ->
          fun param(key: String): String = bodyParams[key] ?: queryParams[key] ?: ""
          when {
            method == "GET" && path == "/api/host/status" ->
              200 to HostUtilitiesManager.getStatusJson(context)
            method == "POST" && path == "/api/host/vibrate" ->
              HostUtilitiesManager.vibrate(context)
            method == "GET" && path == "/api/host/clipboard" ->
              HostUtilitiesManager.getClipboardJson(context)
            method == "POST" && path == "/api/host/clipboard" ->
              HostUtilitiesManager.setClipboard(context, param("text"))
            method == "POST" && path == "/api/host/tts" ->
              HostUtilitiesManager.speakText(context, param("text"), param("stop") == "1")
            method == "POST" && path == "/api/host/snapshot" ->
              HostUtilitiesManager.takeSnapshot(
                context,
                tempRoot,
                tempRoot,
                param("lens").ifBlank { "back" },
                param("flash") == "1",
              )
            else -> 404 to """{"ok":false,"error":"Unknown host endpoint"}"""
          }
        },
      )
    engine.start()
  }

  @After
  fun tearDown() {
    HostAudioManager.release()
    HostUtilitiesManager.release()
    engine.stop()
    tempRoot.deleteRecursively()
    stagingDir.deleteRecursively()
  }

  @Test
  fun `resolveSafeFile blocks parent traversal`() {
    assertNull(engine.resolveSafeFile("../secret.txt"))
    assertNull(engine.resolveSafeFile("/docs/../../etc/passwd"))
  }

  @Test
  fun `root html serves dark theme es5 compatible javascript and viewer modal`() {
    val conn = URL("http://127.0.0.1:$port/").openConnection() as HttpURLConnection
    assertEquals(200, conn.responseCode)
    val html = conn.inputStream.bufferedReader().readText()
    assertTrue("Should apply dark theme background", html.contains("#0f141b"))
    assertFalse("Must not use CSS custom properties", html.contains("var(--"))
    assertFalse("Must not use CSS Grid", html.contains("display: grid"))
    val scriptPart = html.substringAfter("<script>").substringBefore("</script>")
    assertFalse("Must not use const in ES5 script", scriptPart.contains("const "))
    assertFalse("Must not use let in ES5 script", scriptPart.contains("let "))
    assertFalse("Must not use arrow functions in ES5 script", scriptPart.contains("=>"))
    assertFalse("Must not use fetch() in ES5 script", scriptPart.contains("fetch("))
    assertTrue("Should contain XMLHttpRequest", scriptPart.contains("XMLHttpRequest"))
    assertTrue("Should include viewerModal", html.contains("viewerModal"))
    assertTrue("Should include viewerDownloadBtn", html.contains("viewerDownloadBtn"))
    assertTrue("Should include viewerDeleteBtn", html.contains("viewerDeleteBtn"))
    assertTrue("Should include home-screen Play Music button", html.contains("playMusicBtn"))
    assertTrue("Should include host playback controls", html.contains("audioPrevBtn") && html.contains("audioNextBtn") && html.contains("audioBackBtn") && html.contains("audioFwdBtn") && html.contains("audioToggleBtn"))
    assertTrue("Should include audio queue, shuffle, and repeat controls", html.contains("audioShuffleBtn") && html.contains("audioRepeatBtn") && html.contains("audioQueueToggleBtn"))
    assertTrue("Should include remote host utility controls", html.contains("torchBtn") && html.contains("ringBtn") && html.contains("vibrateBtn") && html.contains("pushClipBtn") && html.contains("ttsSpeakBtn") && html.contains("snapBtn"))
    assertTrue("Should include new folder and ZIP folder tools", html.contains("newFolderBtn") && html.contains("downloadCurrentZipBtn"))
    assertFalse("Web UI should control host rather than playing audio locally", html.contains("<audio"))
    assertTrue("Should include diansybextech branding", html.contains("Created by diansybextech"))
    assertTrue("Should pre-render notes.txt", html.contains("notes.txt"))
  }

  @Test
  fun `host audio remote api plays pauses forwards backs and skips tracks`() {
    fun postAudio(endpoint: String, body: String = ""): Pair<Int, String> {
      val conn =
        (URL("http://127.0.0.1:$port/api/audio/$endpoint").openConnection() as HttpURLConnection)
          .apply {
            requestMethod = "POST"
            doOutput = true
            setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
            outputStream.use { it.write(body.toByteArray(StandardCharsets.UTF_8)) }
          }
      val stream = if (conn.responseCode in 200..299) conn.inputStream else conn.errorStream
      val text = stream?.bufferedReader()?.readText().orEmpty()
      return conn.responseCode to text
    }

    val (playCode, playJson) = postAudio("play", "dir=%2F")
    assertEquals(200, playCode)
    assertTrue(playJson.contains("\"state\":\"playing\""))
    assertTrue(playJson.contains("01_sunrise.mp3"))

    val (fwdCode, fwdJson) = postAudio("forward", "ms=15000")
    assertEquals(200, fwdCode)
    assertTrue(fwdJson.contains("\"state\":\"playing\""))

    val (backCode, _) = postAudio("back", "ms=15000")
    assertEquals(200, backCode)

    val (pauseCode, pauseJson) = postAudio("pause")
    assertEquals(200, pauseCode)
    assertTrue(pauseJson.contains("\"state\":\"paused\""))

    val (resumeCode, resumeJson) = postAudio("toggle")
    assertEquals(200, resumeCode)
    assertTrue(resumeJson.contains("\"state\":\"playing\""))

    val (nextCode, nextJson) = postAudio("next")
    assertEquals(200, nextCode)
    assertTrue(nextJson.contains("02_sunset.mp3"))

    val (prevCode, prevJson) = postAudio("prev")
    assertEquals(200, prevCode)
    assertTrue(prevJson.contains("01_sunrise.mp3"))

    val (shuffleCode, shuffleJson) = postAudio("shuffle")
    assertEquals(200, shuffleCode)
    assertTrue(shuffleJson.contains("\"shuffle\":true"))

    val (repeatCode, repeatJson) = postAudio("repeat")
    assertEquals(200, repeatCode)
    assertTrue(repeatJson.contains("\"repeat\":\"all\""))

    val queueConn =
      URL("http://127.0.0.1:$port/api/audio/queue").openConnection() as HttpURLConnection
    assertEquals(200, queueConn.responseCode)
    val queueJson = queueConn.inputStream.bufferedReader().readText()
    assertTrue(queueJson.contains("01_sunrise.mp3"))
    assertTrue(queueJson.contains("02_sunset.mp3"))

    val (selectCode, _) = postAudio("select", "index=1")
    assertEquals(200, selectCode)

    val (stopCode, stopJson) = postAudio("stop")
    assertEquals(200, stopCode)
    assertTrue(stopJson.contains("\"state\":\"stopped\""))
  }

  @Test
  fun `api list and search filter files`() {
    val listConn =
      URL("http://127.0.0.1:$port/api/list?path=%2F").openConnection() as HttpURLConnection
    assertEquals(200, listConn.responseCode)
    val listJson = listConn.inputStream.bufferedReader().readText()
    assertTrue(listJson.contains("notes.txt"))
    assertTrue(listJson.contains("docs"))

    val searchConn =
      URL("http://127.0.0.1:$port/api/list?path=%2F&q=guide")
        .openConnection() as HttpURLConnection
    assertEquals(200, searchConn.responseCode)
    val searchJson = searchConn.inputStream.bufferedReader().readText()
    assertTrue(searchJson.contains("guide.md"))
    assertFalse(searchJson.contains("notes.txt"))
  }

  @Test
  fun `stream and preview support inline disposition and byte ranges`() {
    val conn =
      (URL("http://127.0.0.1:$port/stream?path=%2Fnotes.txt").openConnection() as
          HttpURLConnection)
        .apply { setRequestProperty("Range", "bytes=0-4") }
    assertEquals(206, conn.responseCode)
    assertTrue(conn.getHeaderField("Content-Disposition").startsWith("inline"))
    assertEquals("bytes", conn.getHeaderField("Accept-Ranges"))
    assertEquals("bytes 0-4/20", conn.getHeaderField("Content-Range"))
    assertEquals("Hello", conn.inputStream.bufferedReader().readText())

    val suffixConn =
      (URL("http://127.0.0.1:$port/preview?path=%2Fnotes.txt").openConnection() as
          HttpURLConnection)
        .apply { setRequestProperty("Range", "bytes=-7") }
    assertEquals(206, suffixConn.responseCode)
    assertEquals("bytes 13-19/20", suffixConn.getHeaderField("Content-Range"))
    assertEquals("Safari!", suffixConn.inputStream.bufferedReader().readText())

    val badRangeConn =
      (URL("http://127.0.0.1:$port/stream?path=%2Fnotes.txt").openConnection() as
          HttpURLConnection)
        .apply { setRequestProperty("Range", "bytes=999-1000") }
    assertEquals(416, badRangeConn.responseCode)
  }

  @Test
  fun `head and download return expected headers and attachment disposition`() {
    val headConn =
      (URL("http://127.0.0.1:$port/stream?path=%2Fnotes.txt").openConnection() as
          HttpURLConnection)
        .apply { requestMethod = "HEAD" }
    assertEquals(200, headConn.responseCode)
    assertEquals("bytes", headConn.getHeaderField("Accept-Ranges"))
    assertEquals("20", headConn.getHeaderField("Content-Length"))

    val conn =
      URL("http://127.0.0.1:$port/download?path=%2Fnotes.txt").openConnection() as HttpURLConnection
    assertEquals(200, conn.responseCode)
    assertTrue(conn.getHeaderField("Content-Disposition").startsWith("attachment"))
    assertEquals("Hello iPad 2 Safari!", conn.inputStream.bufferedReader().readText())
  }

  @Test
  fun `multipart upload saves file and delete removes it`() {
    val boundary = "----WebKitFormBoundaryTest1234"
    val payload =
      ByteArrayOutputStream().apply {
        fun w(s: String) = write(s.toByteArray(StandardCharsets.UTF_8))
        w("--$boundary\r\n")
        w("Content-Disposition: form-data; name=\"path\"\r\n\r\n")
        w("/docs\r\n")
        w("--$boundary\r\n")
        w("Content-Disposition: form-data; name=\"file\"; filename=\"ipad_note.txt\"\r\n")
        w("Content-Type: text/plain\r\n\r\n")
        w("Uploaded from Safari 9!")
        w("\r\n--$boundary--\r\n")
      }.toByteArray()

    val uploadConn =
      (URL("http://127.0.0.1:$port/api/upload").openConnection() as HttpURLConnection).apply {
        requestMethod = "POST"
        doOutput = true
        setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
        setFixedLengthStreamingMode(payload.size)
        outputStream.use { it.write(payload) }
      }
    assertEquals(200, uploadConn.responseCode)
    val uploadedFile = File(tempRoot, "docs/ipad_note.txt")
    assertTrue(uploadedFile.exists())
    assertEquals("Uploaded from Safari 9!", uploadedFile.readText())

    val deleteConn =
      (URL("http://127.0.0.1:$port/api/delete").openConnection() as HttpURLConnection).apply {
        requestMethod = "POST"
        doOutput = true
        setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
        outputStream.use {
          it.write("path=%2Fdocs%2Fipad_note.txt".toByteArray(StandardCharsets.UTF_8))
        }
      }
    assertEquals(200, deleteConn.responseCode)
    assertFalse(uploadedFile.exists())
  }

  @Test
  fun `boot receiver schedules foreground service and preferences persist port`() {
    val app = context as Application
    val prefs = ServerPreferences(app)
    prefs.setPort(9095)
    assertEquals(9095, ServerPreferences(app).getPort())
    assertEquals("Created by diansybextech", app.getString(R.string.brand_credit))

    val shadowApp = Shadows.shadowOf(app)
    shadowApp.clearStartedServices()

    prefs.setStartOnBootEnabled(false)
    BootReceiver().onReceive(app, Intent(Intent.ACTION_BOOT_COMPLETED))
    assertEquals(null, shadowApp.nextStartedService)

    prefs.setStartOnBootEnabled(true)
    BootReceiver().onReceive(app, Intent(Intent.ACTION_BOOT_COMPLETED))
    val startedFromBoot = shadowApp.nextStartedService
    assertTrue(startedFromBoot != null)
    assertEquals(HttpFileServerService::class.java.name, startedFromBoot?.component?.className)
    assertTrue(startedFromBoot?.getBooleanExtra(HttpFileServerService.EXTRA_STARTED_FROM_BOOT, false) == true)

    shadowApp.clearStartedServices()
    BootReceiver().onReceive(app, Intent(Intent.ACTION_MY_PACKAGE_REPLACED))
    val startedAfterUpdate = shadowApp.nextStartedService
    assertTrue(startedAfterUpdate != null)
    assertEquals(HttpFileServerService::class.java.name, startedAfterUpdate?.component?.className)
  }

  @Test
  fun `qr generator produces valid square matrix`() {
    val qr = QrCodeGenerator.generate("http://192.168.1.50:8080")
    assertTrue(qr.size >= 21)
    assertEquals(qr.size, qr.modules.size)
    assertTrue(qr.modules[0][0])
    assertTrue(qr.modules[3][3])
  }

  @Test
  fun `mkdir rename and folder zip download stream valid archive`() {
    fun postForm(endpoint: String, body: String): Pair<Int, String> {
      val conn =
        (URL("http://127.0.0.1:$port$endpoint").openConnection() as HttpURLConnection).apply {
          requestMethod = "POST"
          doOutput = true
          setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
          outputStream.use { it.write(body.toByteArray(StandardCharsets.UTF_8)) }
        }
      val stream = if (conn.responseCode in 200..299) conn.inputStream else conn.errorStream
      return conn.responseCode to stream?.bufferedReader()?.readText().orEmpty()
    }

    val (mkdirCode, _) = postForm("/api/mkdir", "path=%2F&name=MyProjects")
    assertEquals(200, mkdirCode)
    assertTrue(File(tempRoot, "MyProjects").isDirectory)

    val (badMkdirCode, _) = postForm("/api/mkdir", "path=%2F&name=..%2Fbad")
    assertEquals(400, badMkdirCode)

    val (renameCode, _) = postForm("/api/rename", "path=%2Fnotes.txt&newName=readme.txt")
    assertEquals(200, renameCode)
    assertFalse(File(tempRoot, "notes.txt").exists())
    assertTrue(File(tempRoot, "readme.txt").exists())

    val zipConn =
      URL("http://127.0.0.1:$port/download-zip?path=%2Fdocs").openConnection() as HttpURLConnection
    assertEquals(200, zipConn.responseCode)
    assertEquals("application/zip", zipConn.getHeaderField("Content-Type"))
    val entryNames = ArrayList<String>()
    ZipInputStream(zipConn.inputStream).use { zis ->
      while (true) {
        val entry = zis.nextEntry ?: break
        entryNames.add(entry.name)
        zis.closeEntry()
      }
    }
    assertTrue(entryNames.contains("guide.md"))
  }

  @Test
  fun `host utilities clipboard sync tts and camera permission check work cleanly`() {
    val statusConn =
      URL("http://127.0.0.1:$port/api/host/status").openConnection() as HttpURLConnection
    assertEquals(200, statusConn.responseCode)
    assertTrue(statusConn.inputStream.bufferedReader().readText().contains("\"ok\":true"))

    val pushConn =
      (URL("http://127.0.0.1:$port/api/host/clipboard").openConnection() as HttpURLConnection)
        .apply {
          requestMethod = "POST"
          doOutput = true
          setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
          outputStream.use {
            it.write("text=Hello+from+iPad+Safari".toByteArray(StandardCharsets.UTF_8))
          }
        }
    assertEquals(200, pushConn.responseCode)
    val pushJson = pushConn.inputStream.bufferedReader().readText()
    assertTrue(pushJson.contains("Hello from iPad Safari"))

    val pullConn =
      URL("http://127.0.0.1:$port/api/host/clipboard").openConnection() as HttpURLConnection
    assertEquals(200, pullConn.responseCode)
    assertTrue(pullConn.inputStream.bufferedReader().readText().contains("Hello from iPad Safari"))

    val snapConn =
      (URL("http://127.0.0.1:$port/api/host/snapshot").openConnection() as HttpURLConnection)
        .apply {
          requestMethod = "POST"
          doOutput = true
          setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
          outputStream.use { it.write("lens=back".toByteArray(StandardCharsets.UTF_8)) }
        }
    assertEquals(403, snapConn.responseCode)
    val snapErr = snapConn.errorStream.bufferedReader().readText()
    assertTrue(snapErr.contains("Camera permission required"))
  }
}
