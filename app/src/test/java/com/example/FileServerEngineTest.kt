package com.example

import android.app.Application
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import android.bluetooth.BluetoothClass
import com.example.lanfilebox.CallLogEntry
import com.example.lanfilebox.DeviceNotificationRecord
import com.example.lanfilebox.DisplayStatus
import com.example.lanfilebox.FileServerEngine
import com.example.lanfilebox.HostAppsManager
import com.example.lanfilebox.HostAudioManager
import com.example.lanfilebox.HostBluetoothManager
import com.example.lanfilebox.HostContactItem
import com.example.lanfilebox.HostDisplayManager
import com.example.lanfilebox.HostLocationFix
import com.example.lanfilebox.HostLocationManager
import com.example.lanfilebox.HostNotificationManager
import com.example.lanfilebox.HostPhoneManager
import com.example.lanfilebox.HostPlaybackState
import com.example.lanfilebox.HostSmsManager
import com.example.lanfilebox.HostUtilitiesManager
import com.example.lanfilebox.LanPinAuthenticator
import com.example.lanfilebox.LaunchableAppInfo
import com.example.lanfilebox.NotificationActionMeta
import com.example.lanfilebox.ServerAddressAnnouncer
import com.example.lanfilebox.SmsMessageItem
import com.example.lanfilebox.StorageOperations
import com.example.lanfilebox.ThumbnailManager
import com.example.lanfilebox.WebUiTemplate
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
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
  private lateinit var prefs: ServerPreferences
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
    prefs = ServerPreferences(context)
    prefs.clearPinCode()
    prefs.setLowBatteryThresholdPercent(ServerPreferences.LOW_BATTERY_OFF)
    prefs.setLowBatteryAction(ServerPreferences.ACTION_STOP_SERVER)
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
    val pinAuth =
      object : LanPinAuthenticator {
        override fun isPinLockEnabled(): Boolean = prefs.isPinLockActive()
        override fun verifyPin(candidate: String): Boolean = prefs.verifyPinCode(candidate)
        override fun isSessionCookieValid(cookieValue: String?): Boolean =
          prefs.isSessionTokenValid(cookieValue)
        override fun createSessionToken(): String = prefs.createSessionToken()
        override fun invalidateSessions() = prefs.bumpAuthEpoch()
      }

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
            pinLockEnabled = prefs.isPinLockActive(),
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
          statsProvider.toStatsJson(rootDir = tempRoot, prefs = prefs)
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
        onRequestCompleted = { method, path, statusCode, bytesSent ->
          ServerRuntimeBus.recordRequest(method, path, statusCode, bytesSent)
        },
        onThumbnailGet = { relPath ->
          val target = resolveSafe(relPath)
          if (target != null && target.exists() && target.isFile) {
            ThumbnailManager.getThumbnailBytes(target, context.cacheDir)
          } else {
            null
          }
        },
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
            method == "POST" && path == "/api/audio/sleep-timer" ->
              HostAudioManager.setSleepTimer(context, param("minutes").toIntOrNull() ?: -1)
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
            method == "POST" && path == "/api/host/volumes" ->
              HostUtilitiesManager.adjustStreamVolume(
                context,
                param("stream").ifBlank { "media" },
                param("delta").toIntOrNull(),
                param("percent").toIntOrNull(),
              )
            method == "POST" && path == "/api/host/ringer" ->
              HostUtilitiesManager.setRingerMode(context, param("mode"))
            method == "POST" && path == "/api/host/alert" ->
              HostUtilitiesManager.sendHostAlert(
                context,
                param("title"),
                param("message"),
                param("clear") == "1",
              )
            method == "POST" && path == "/api/host/screen" -> {
              val desired =
                when (param("on").lowercase()) {
                  "1", "true" -> true
                  "0", "false" -> false
                  else -> !prefs.isKeepScreenAwakeEnabled()
                }
              HostUtilitiesManager.setKeepScreenAwake(context, desired)
            }
            method == "POST" && path == "/api/host/volume-profile" ->
              HostUtilitiesManager.applyVolumeProfile(context, param("profile"))
            else -> 404 to """{"ok":false,"error":"Unknown host endpoint"}"""
          }
        },
        onPhoneApi = { method, path, queryParams, bodyParams ->
          fun param(key: String): String = bodyParams[key] ?: queryParams[key] ?: ""
          when {
            method == "GET" && path == "/api/phone/status" ->
              200 to HostPhoneManager.getStatusJson(context)
            method == "POST" && path == "/api/phone/dial" ->
              HostPhoneManager.placeCall(context, param("number"), param("simId"))
            method == "POST" && path == "/api/phone/sim" ->
              HostPhoneManager.selectSim(context, param("simId"))
            method == "POST" && path == "/api/phone/contacts/add" ->
              HostPhoneManager.addContact(context, param("name"), param("number"))
            method == "POST" && path == "/api/phone/contacts/delete" ->
              HostPhoneManager.deleteContact(context, param("id"))
            method == "POST" && path == "/api/phone/history/clear" ->
              HostPhoneManager.clearCallHistory(context)
            method == "GET" && path == "/api/phone/call-logs" ->
              200 to HostPhoneManager.getTodayCallLogsJson(context, param("type"))
            method == "GET" && path == "/api/phone/host-contacts" -> {
              val offset = param("offset").toIntOrNull() ?: 0
              val limit = param("limit").toIntOrNull() ?: 100
              200 to HostPhoneManager.searchHostContactsJson(context, param("q"), offset, limit)
            }
            else -> 404 to """{"ok":false,"error":"Unknown phone endpoint"}"""
          }
        },
        onBluetoothApi = { method, path, queryParams, bodyParams ->
          fun param(key: String): String = bodyParams[key] ?: queryParams[key] ?: ""
          when {
            method == "GET" && path == "/api/bt/status" ->
              200 to HostBluetoothManager.getStatusJson(context)
            method == "POST" && path == "/api/bt/enable" ->
              HostBluetoothManager.requestEnableBluetooth(context)
            method == "POST" && path == "/api/bt/scan" ->
              HostBluetoothManager.toggleScan(context, param("start") != "0")
            method == "POST" && path == "/api/bt/connect" ->
              HostBluetoothManager.connectOrPairDevice(context, param("address"))
            method == "POST" && path == "/api/bt/settings" ->
              HostBluetoothManager.openBluetoothSettings(context)
            else -> 404 to """{"ok":false,"error":"Unknown bluetooth endpoint"}"""
          }
        },
        onNotificationsApi = { method, path, queryParams, bodyParams ->
          fun param(key: String): String = bodyParams[key] ?: queryParams[key] ?: ""
          when {
            method == "GET" && path == "/api/notifications" -> {
              val clearableOnly =
                param("clearable") == "1" || param("clearable").equals("true", ignoreCase = true)
              200 to HostNotificationManager.getStatusJson(context, param("q"), param("pkg"), clearableOnly)
            }
            method == "POST" && path == "/api/notifications/dismiss" ->
              HostNotificationManager.dismissByKey(context, param("key"))
            method == "POST" && path == "/api/notifications/clear" ->
              HostNotificationManager.clearDismissible(context)
            method == "POST" && path == "/api/notifications/action" -> {
              val idx = param("index").toIntOrNull() ?: -1
              val reply = bodyParams["reply"] ?: queryParams["reply"]
              HostNotificationManager.triggerAction(context, param("key"), idx, reply)
            }
            else -> 404 to """{"ok":false,"error":"Unknown notifications endpoint"}"""
          }
        },
        onSmsApi = { method, path, queryParams, bodyParams ->
          fun param(key: String): String = bodyParams[key] ?: queryParams[key] ?: ""
          when {
            method == "GET" && path == "/api/sms/inbox" ->
              HostSmsManager.getSmsInboxJson(
                context,
                param("q"),
                param("offset").toIntOrNull() ?: 0,
                param("limit").toIntOrNull() ?: 50,
              )
            method == "POST" && path == "/api/sms/send" ->
              HostSmsManager.sendSms(context, param("number"), param("body"), param("simId").toIntOrNull())
            else -> 404 to """{"ok":false,"error":"Unknown SMS endpoint"}"""
          }
        },
        onDisplayApi = { method, path, queryParams, bodyParams ->
          fun param(key: String): String = bodyParams[key] ?: queryParams[key] ?: ""
          when {
            method == "GET" && path == "/api/display/status" ->
              200 to HostDisplayManager.getStatusJson(context)
            method == "POST" && path == "/api/display/brightness" -> {
              val auto =
                when (param("auto").lowercase()) {
                  "1", "true" -> true
                  "0", "false" -> false
                  else -> null
                }
              HostDisplayManager.setBrightness(context, param("percent").toIntOrNull(), auto)
            }
            method == "POST" && path == "/api/display/rotate" ->
              HostDisplayManager.setAutoRotate(context, param("enabled") == "1" || param("enabled") == "true")
            method == "POST" && path == "/api/display/timeout" ->
              HostDisplayManager.setScreenTimeout(context, param("timeoutMs").toIntOrNull() ?: -1)
            else -> 404 to """{"ok":false,"error":"Unknown display endpoint"}"""
          }
        },
        onAppsApi = { method, path, queryParams, bodyParams ->
          fun param(key: String): String = bodyParams[key] ?: queryParams[key] ?: ""
          when {
            method == "GET" && path == "/api/apps/list" ->
              200 to HostAppsManager.getInstalledAppsJson(context, param("q"), param("system") != "0")
            method == "POST" && path == "/api/apps/launch" ->
              HostAppsManager.launchApp(context, param("packageName"))
            else -> 404 to """{"ok":false,"error":"Unknown apps endpoint"}"""
          }
        },
        onLocationApi = { _, _, queryParams, bodyParams ->
          HostLocationManager.getLocationJson(context, (bodyParams["refresh"] ?: queryParams["refresh"]) == "1")
        },
        onAdminApi = { method, path, queryParams, bodyParams ->
          fun param(key: String): String = bodyParams[key] ?: queryParams[key] ?: ""
          when {
            method == "GET" && path == "/api/admin/status" ->
              200 to """{"ok":true,"versionName":"${BuildConfig.VERSION_NAME}","versionCode":${BuildConfig.VERSION_CODE},"keepCpuAwake":${prefs.isKeepCpuAwakeEnabled()},"keepWifiHighPerf":${prefs.isKeepWifiHighPerfEnabled()},"keepScreenAwake":${prefs.isKeepScreenAwakeEnabled()},"lowBatteryThresholdPercent":${prefs.getLowBatteryThresholdPercent()},"lowBatteryAction":"${prefs.getLowBatteryAction()}","recentRequests":[]}"""
            method == "POST" && path == "/api/admin/locks" -> {
              if (param("wake") == "1") prefs.setKeepCpuAwakeEnabled(true)
              if (param("wake") == "0") prefs.setKeepCpuAwakeEnabled(false)
              if (param("wifi") == "1") prefs.setKeepWifiHighPerfEnabled(true)
              if (param("wifi") == "0") prefs.setKeepWifiHighPerfEnabled(false)
              if (param("screen") == "1") prefs.setKeepScreenAwakeEnabled(true)
              if (param("screen") == "0") prefs.setKeepScreenAwakeEnabled(false)
              200 to """{"ok":true,"keepCpuAwake":${prefs.isKeepCpuAwakeEnabled()},"keepWifiHighPerf":${prefs.isKeepWifiHighPerfEnabled()},"keepScreenAwake":${prefs.isKeepScreenAwakeEnabled()}}"""
            }
            method == "POST" && path == "/api/admin/battery" -> {
              param("threshold").toIntOrNull()?.let { prefs.setLowBatteryThresholdPercent(it) }
              param("action").takeIf { it.isNotBlank() }?.let { prefs.setLowBatteryAction(it) }
              200 to """{"ok":true,"lowBatteryThresholdPercent":${prefs.getLowBatteryThresholdPercent()},"lowBatteryAction":"${prefs.getLowBatteryAction()}"}"""
            }
            method == "POST" && path == "/api/admin/restart" ->
              200 to """{"ok":true,"message":"Restarting"}"""
            else -> 404 to """{"ok":false,"error":"Unknown admin endpoint"}"""
          }
        },
        pinAuthenticator = pinAuth,
      )
    HostPhoneManager.resetForTest(context)
    HostNotificationManager.resetForTest(context)
    HostSmsManager.resetForTest()
    HostDisplayManager.resetForTest()
    HostAppsManager.resetForTest()
    HostLocationManager.resetForTest()
    ThumbnailManager.clearCache(context.cacheDir)
    engine.start()
  }

  @After
  fun tearDown() {
    prefs.clearPinCode()
    HostAudioManager.release()
    HostUtilitiesManager.release()
    HostBluetoothManager.release()
    HostPhoneManager.resetForTest(context)
    HostNotificationManager.resetForTest(context)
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
    assertTrue("Should apply dark theme background", html.contains("#0b1120"))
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
    assertTrue("Should include viewerCloseBtn", html.contains("viewerCloseBtn"))
    assertTrue("Should include addSubtitleBtn and viewerMaxBtn", html.contains("addSubtitleBtn") && html.contains("viewerMaxBtn"))
    assertTrue("Should include subtitle picker and overlay controls", html.contains("subtitlePickerBox") && html.contains("subLocalFileInput") && html.contains("subOverlay") && html.contains("parseSubtitles") && html.contains("modal-panel-max"))
    assertFalse("Must not invoke native fullscreen", html.contains("webkitEnterFullscreen") || html.contains("requestFullscreen"))
    assertTrue("Should include home-screen Play Music button", html.contains("playMusicBtn"))
    assertTrue("Should include host playback controls", html.contains("audioPrevBtn") && html.contains("audioNextBtn") && html.contains("audioBackBtn") && html.contains("audioFwdBtn") && html.contains("audioToggleBtn"))
    assertTrue("Should include audio queue, shuffle, and repeat controls", html.contains("audioShuffleBtn") && html.contains("audioRepeatBtn") && html.contains("audioQueueToggleBtn"))
    assertTrue("Should include remote host utility controls", html.contains("torchBtn") && html.contains("ringBtn") && html.contains("vibrateBtn") && html.contains("pushClipBtn") && html.contains("ttsSpeakBtn") && html.contains("snapBtn"))
    assertTrue("Should include list/grid gallery view toggle and thumbnail container", html.contains("viewListBtn") && html.contains("viewGridBtn") && html.contains("fileGridWrap"))
    assertTrue("Should include extended telemetry and stream/ringer/alert/screen controls", html.contains("telemetryCard") && html.contains("mediaVolUpBtn") && html.contains("ringerSilentBtn") && html.contains("sendAlertBtn") && html.contains("screenAwakeBtn"))
    assertTrue("Should include new folder and ZIP folder tools", html.contains("newFolderBtn") && html.contains("downloadCurrentZipBtn") && html.contains("downloadFilesZipBtn"))
    assertTrue("Should include 3-tab Web UI navigation and Overview vitals/services/quick-actions/tools", html.contains("tabOverviewBtn") && html.contains("tabFilesBtn") && html.contains("tabControlsBtn") && html.contains("tabOverviewPanel") && html.contains("tabFilesPanel") && html.contains("tabControlsPanel") && html.contains("vitalBatVal") && html.contains("vitalTempVal") && html.contains("vitalCpuVal") && html.contains("vitalRamVal") && html.contains("vitalStoVal") && html.contains("vitalNetVal") && html.contains("svcFilesRow") && html.contains("svcAudioRow") && html.contains("quickTorchTile") && html.contains("quickRingTile") && html.contains("screenAwakeCtrlBtn"))
    assertTrue("Web UI should allow configuring iPad UI vs Host audio playback", html.contains("audioTargetBrowserBtn") && html.contains("audioTargetHostBtn") && html.contains("ctrlAudioTargetBrowserBtn") && html.contains("ctrlAudioTargetHostBtn") && html.contains("viewerPlayOnHostBtn") && html.contains("lanbox_audio_target") && html.contains("data-audio-play") && html.contains("<audio id=\"persistentAudioEl\""))
    assertFalse("Spoken server URL announcer must have no UI", html.contains("announceUrl") || html.contains("Announce URL"))
    assertTrue("Should include Dian Sybex Tech branding", html.contains("Created by Dian Sybex Tech"))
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
    assertEquals("Created by Dian Sybex Tech", app.getString(R.string.brand_credit))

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

  @Test
  fun `thumbnail endpoint generates cached jpeg for image rejects text and blocks traversal`() {
    val imgFile = File(tempRoot, "sample_photo.png")
    val bmp = Bitmap.createBitmap(120, 80, Bitmap.Config.ARGB_8888).apply {
      eraseColor(Color.CYAN)
    }
    FileOutputStream(imgFile).use { fos ->
      bmp.compress(Bitmap.CompressFormat.PNG, 100, fos)
    }
    bmp.recycle()

    val listConn =
      URL("http://127.0.0.1:$port/api/list?path=%2F").openConnection() as HttpURLConnection
    assertEquals(200, listConn.responseCode)
    val listJson = listConn.inputStream.bufferedReader().readText()
    assertTrue(listJson.contains("\"kind\":\"image\""))
    assertTrue(listJson.contains("\"hasThumb\":true"))
    assertTrue(listJson.contains("\"kind\":\"folder\""))
    assertTrue(listJson.contains("\"kind\":\"code\""))

    val thumbConn =
      URL("http://127.0.0.1:$port/thumb?path=%2Fsample_photo.png")
        .openConnection() as HttpURLConnection
    assertEquals(200, thumbConn.responseCode)
    assertEquals("image/jpeg", thumbConn.getHeaderField("Content-Type"))
    val jpegBytes = thumbConn.inputStream.readBytes()
    assertTrue(jpegBytes.size > 32)
    assertEquals(0xFF, jpegBytes[0].toInt() and 0xFF)
    assertEquals(0xD8, jpegBytes[1].toInt() and 0xFF)
    assertTrue(ThumbnailManager.getCacheStats(context.cacheDir).fileCount >= 1)

    val textThumbConn =
      URL("http://127.0.0.1:$port/thumb?path=%2Fnotes.txt").openConnection() as HttpURLConnection
    assertEquals(404, textThumbConn.responseCode)

    val travThumbConn =
      URL("http://127.0.0.1:$port/thumb?path=%2F..%2Fsecret.png")
        .openConnection() as HttpURLConnection
    assertEquals(404, travThumbConn.responseCode)
  }

  @Test
  fun `spoken server address formats slowly and schedules exactly four announcements`() {
    val spokenText = ServerAddressAnnouncer.formatSpokenAddress("http://10.25.6.78:8080")
    assertTrue(spokenText.contains("H T T P"))
    assertTrue(spokenText.contains("1, 0, dot, 2, 5, dot, 6, dot, 7, 8"))
    assertTrue(spokenText.contains("colon, 8, 0, 8, 0"))

    val recordedDelays = ArrayList<Long>()
    val pendingTasks = ArrayList<Runnable>()
    val spokenLines = ArrayList<String>()

    val announcer =
      ServerAddressAnnouncer(
        context = null,
        initialDelayMs = 30_000L,
        repeatIntervalMs = 30_000L,
        maxAnnouncements = 4,
        scheduleCallback = { delayMs, runnable ->
          recordedDelays.add(delayMs)
          pendingTasks.add(runnable)
        },
        cancelCallbacks = { pendingTasks.clear() },
        customSpeak = { text -> spokenLines.add(text) },
      )

    announcer.start { "http://10.25.6.78:8080" }
    while (pendingTasks.isNotEmpty()) {
      val next = pendingTasks.removeAt(0)
      next.run()
    }
    assertEquals(listOf(30_000L, 30_000L, 30_000L, 30_000L), recordedDelays)
    assertEquals(4, spokenLines.size)

    spokenLines.clear()
    recordedDelays.clear()
    announcer.start { "http://10.25.6.78:8080" }
    pendingTasks.removeAt(0).run()
    assertEquals(1, spokenLines.size)
    announcer.stop()
    assertTrue(pendingTasks.isEmpty())
    assertEquals(1, spokenLines.size)
  }

  @Test
  fun `expanded stats telemetry and volume ringer alert screen endpoints work cleanly`() {
    // Trigger a regular non-polling request first so recentRequests captures it
    val listConn =
      URL("http://127.0.0.1:$port/api/list?path=%2F").openConnection() as HttpURLConnection
    assertEquals(200, listConn.responseCode)
    listConn.inputStream.close()

    val statsConn =
      URL("http://127.0.0.1:$port/api/stats").openConnection() as HttpURLConnection
    assertEquals(200, statsConn.responseCode)
    val statsJson = statsConn.inputStream.bufferedReader().readText()
    assertTrue(statsJson.contains("\"deviceModel\":"))
    assertTrue(statsJson.contains("\"ramTotalBytes\":"))
    assertTrue(statsJson.contains("\"cpuCores\":"))
    assertTrue(statsJson.contains("\"cpuLoadPercent\":"))
    assertTrue(statsJson.contains("\"rxBytesPerSec\":"))
    assertTrue(statsJson.contains("\"txBytesPerSec\":"))
    assertTrue(statsJson.contains("\"rxRateLabel\":"))
    assertTrue(statsJson.contains("\"txRateLabel\":"))
    assertTrue(statsJson.contains("\"batteryTempC\":"))
    assertTrue(statsJson.contains("\"thermalStatus\":"))
    assertTrue(statsJson.contains("\"wifiSignalDbm\":"))
    assertTrue(statsJson.contains("\"bytesServed\":"))
    assertTrue(statsJson.contains("\"recentRequests\":"))
    assertTrue(statsJson.contains("/api/list"))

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

    val (volCode, volJson) = postForm("/api/host/volumes", "stream=media&delta=1")
    assertEquals(200, volCode)
    assertTrue(volJson.contains("\"mediaVolumePercent\":"))

    val (ringerCode, ringerJson) = postForm("/api/host/ringer", "mode=normal")
    assertEquals(200, ringerCode)
    assertTrue(ringerJson.contains("\"ringerMode\":\"normal\""))

    val (alertCode, alertJson) =
      postForm("/api/host/alert", "title=iPad+Notice&message=Check+host+screen")
    assertEquals(200, alertCode)
    assertTrue(alertJson.contains("Check host screen"))

    val (clearCode, clearJson) = postForm("/api/host/alert", "clear=1")
    assertEquals(200, clearCode)
    assertTrue(clearJson.contains("\"activeAlertMessage\":\"\""))

    val (screenOnCode, screenOnJson) = postForm("/api/host/screen", "on=1")
    assertEquals(200, screenOnCode)
    assertTrue(screenOnJson.contains("\"keepScreenAwake\":true"))
    assertTrue(ServerPreferences(context).isKeepScreenAwakeEnabled())

    val (screenOffCode, screenOffJson) = postForm("/api/host/screen", "on=0")
    assertEquals(200, screenOffCode)
    assertTrue(screenOffJson.contains("\"keepScreenAwake\":false"))
    assertFalse(ServerPreferences(context).isKeepScreenAwakeEnabled())
  }

  @Test
  fun `subtitles endpoint discovers sidecars prioritizes exact stem and serves vtt srt mime types`() {
    val moviesDir = File(tempRoot, "Movies").apply { mkdirs() }
    File(moviesDir, "clip.mp4").writeText("fake video")
    File(moviesDir, "clip.en.srt").writeText("1\n00:00:01,000 --> 00:00:03,000\nHello world\n")
    File(moviesDir, "other.vtt").writeText("WEBVTT\n\n00:00:00.500 --> 00:00:02.000\nOther line\n")
    File(moviesDir, "film.mp4").writeText("fake film")
    File(moviesDir, "film.srt").writeText("1\n00:00:01,000 --> 00:00:02,000\nSRT line\n")
    File(moviesDir, "film.vtt").writeText("WEBVTT\n\n00:00:01.000 --> 00:00:02.000\nVTT line\n")

    val clipSubConn =
      URL("http://127.0.0.1:$port/api/subtitles?path=%2FMovies%2Fclip.mp4")
        .openConnection() as HttpURLConnection
    assertEquals(200, clipSubConn.responseCode)
    val clipJson = clipSubConn.inputStream.bufferedReader().readText()
    assertTrue(clipJson.contains("\"autoMatchName\":\"clip.en.srt\""))
    assertTrue(clipJson.contains("\"autoMatch\":\"/Movies/clip.en.srt\""))
    assertTrue(clipJson.contains("other.vtt"))

    val filmSubConn =
      URL("http://127.0.0.1:$port/api/subtitles?path=%2FMovies%2Ffilm.mp4")
        .openConnection() as HttpURLConnection
    assertEquals(200, filmSubConn.responseCode)
    val filmJson = filmSubConn.inputStream.bufferedReader().readText()
    assertTrue(filmJson.contains("\"autoMatchName\":\"film.vtt\""))
    assertTrue(filmJson.contains("\"matched\":true"))

    val badTravConn =
      URL("http://127.0.0.1:$port/api/subtitles?path=%2F..%2Fbad.mp4")
        .openConnection() as HttpURLConnection
    assertEquals(403, badTravConn.responseCode)

    val missingConn =
      URL("http://127.0.0.1:$port/api/subtitles?path=%2FMovies%2Fmissing.mp4")
        .openConnection() as HttpURLConnection
    assertEquals(404, missingConn.responseCode)

    val srtPreviewConn =
      URL("http://127.0.0.1:$port/preview?path=%2FMovies%2Fclip.en.srt")
        .openConnection() as HttpURLConnection
    assertEquals(200, srtPreviewConn.responseCode)
    assertTrue(srtPreviewConn.getHeaderField("Content-Type").startsWith("text/plain"))
    assertTrue(srtPreviewConn.inputStream.bufferedReader().readText().contains("Hello world"))

    val vttPreviewConn =
      URL("http://127.0.0.1:$port/preview?path=%2FMovies%2Fother.vtt")
        .openConnection() as HttpURLConnection
    assertEquals(200, vttPreviewConn.responseCode)
    assertTrue(vttPreviewConn.getHeaderField("Content-Type").startsWith("text/vtt"))
    assertTrue(vttPreviewConn.inputStream.bufferedReader().readText().contains("WEBVTT"))
  }

  @Test
  fun `phone ussd preservation contacts crud and phone bt http endpoints work cleanly`() {
    // USSD/MMI sanitization must preserve *, #, and +
    assertEquals("*100#", HostPhoneManager.sanitizeDialInput(" *100# "))
    assertEquals("+256700123456", HostPhoneManager.sanitizeDialInput("+256 700-123-456"))
    val telUri = HostPhoneManager.buildTelUri("*100#")
    assertEquals("tel", telUri.scheme)
    assertEquals("*100#", telUri.schemeSpecificPart)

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

    val (addCode, addJson) =
      postForm("/api/phone/contacts/add", "name=Balance+Check&number=%2A100%23")
    assertEquals(200, addCode)
    assertTrue(addJson.contains("Balance Check"))
    assertTrue(addJson.contains("*100#"))

    val saved = HostPhoneManager.statusState.value.contacts
    assertEquals(1, saved.size)
    val contactId = saved.first().id

    val phoneStatusConn =
      URL("http://127.0.0.1:$port/api/phone/status").openConnection() as HttpURLConnection
    assertEquals(200, phoneStatusConn.responseCode)
    val phoneStatusJson = phoneStatusConn.inputStream.bufferedReader().readText()
    assertTrue(phoneStatusJson.contains("\"contacts\":["))
    assertTrue(phoneStatusJson.contains("*100#"))

    // Dial without CALL_PHONE permission should return explicit 403 error message
    val (dialCode, dialJson) = postForm("/api/phone/dial", "number=%2A100%23")
    assertEquals(403, dialCode)
    assertTrue(dialJson.contains("permission"))

    val (delCode, delJson) =
      postForm("/api/phone/contacts/delete", "id=$contactId")
    assertEquals(200, delCode)
    assertTrue(delJson.contains("\"contacts\":[]"))
    assertTrue(delJson.contains("Removed Balance Check"))

    val btStatusConn =
      URL("http://127.0.0.1:$port/api/bt/status").openConnection() as HttpURLConnection
    assertEquals(200, btStatusConn.responseCode)
    val btJson = btStatusConn.inputStream.bufferedReader().readText()
    assertTrue(btJson.contains("\"pairedDevices\":["))
    assertTrue(btJson.contains("\"discoveredDevices\":["))

    assertEquals("other", HostBluetoothManager.classifyDeviceClass(null))
  }

  @Test
  fun `web ui renders 4 tabs with icons ipad phone keypad sim selector bt panel and strict es5`() {
    val htmlConn =
      URL("http://127.0.0.1:$port/").openConnection() as HttpURLConnection
    assertEquals(200, htmlConn.responseCode)
    val html = htmlConn.inputStream.bufferedReader().readText()

    assertTrue(html.contains("id=\"tabOverviewBtn\""))
    assertTrue(html.contains("id=\"tabFilesBtn\""))
    assertTrue(html.contains("id=\"tabControlsBtn\""))
    assertTrue(html.contains("id=\"tabPhoneBtBtn\""))
    assertTrue(html.contains("Phone &amp; BT"))
    assertTrue(html.contains("id=\"simSelectorBar\""))
    assertTrue(html.contains("id=\"phoneDialInput\""))
    assertTrue(html.contains("*100#"))
    assertTrue(html.contains("id=\"btPairedList\""))
    assertTrue(html.contains("id=\"btNearbyList\""))
    assertTrue(html.contains("Created by Dian Sybex Tech"))

    // Verify Apple Web App Home Screen meta tags & icon link, batch controls, viewer prev/next/auto-play, recent calls, lock button
    assertTrue(html.contains("name=\"apple-mobile-web-app-capable\" content=\"yes\""))
    assertTrue(html.contains("href=\"/apple-touch-icon.png\""))
    assertTrue(html.contains("id=\"lockSessionBtn\""))
    assertTrue(html.contains("id=\"batchActionBar\""))
    assertTrue(html.contains("id=\"batchSelectAllBtn\""))
    assertTrue(html.contains("id=\"batchZipBtn\""))
    assertTrue(html.contains("id=\"batchDeleteBtn\""))
    assertTrue(html.contains("id=\"batchHeaderChk\""))
    assertTrue(html.contains("id=\"viewerPrevBtn\""))
    assertTrue(html.contains("id=\"viewerNextBtn\""))
    assertTrue(html.contains("id=\"viewerAutoPlayBtn\""))
    assertTrue(html.contains("id=\"phoneSubTodayBtn\""))
    assertTrue(html.contains("id=\"phoneTodayPane\""))
    assertTrue(html.contains("id=\"contactsModeHostBtn\""))
    assertTrue(html.contains("id=\"hostContactsLoadMoreBtn\""))
    assertTrue(html.contains("id=\"tabAlertsBtn\""))
    assertTrue(html.contains("id=\"tabAlertsPanel\""))
    assertTrue(html.contains("id=\"phoneSubRecentBtn\""))
    assertTrue(html.contains("id=\"phoneRecentPane\""))
    assertTrue(html.contains("id=\"clearCallHistoryBtn\""))
    assertFalse("Per-file QR feature must not be present", html.contains("/api/qr"))
    assertFalse("CSS Grid must not be used for iOS 9.3.5 Safari", html.contains("display: grid"))
    assertFalse("CSS custom properties must not be used for iOS 9.3.5 Safari", html.contains("var(--"))

    // Verify strict iPad 2 / iOS 9.3.5 ES5 compliance inside <script>...</script>
    val scriptStart = html.indexOf("<script>")
    val scriptEnd = html.lastIndexOf("</script>")
    assertTrue(scriptStart > 0 && scriptEnd > scriptStart)
    val script = html.substring(scriptStart, scriptEnd)
    assertFalse(script.contains("const "))
    assertFalse(script.contains("let "))
    assertFalse(script.contains("=>"))
    assertFalse(script.contains("fetch("))

    // Guard against double-escaped HTML entities inside escapeHtml(...) calls
    assertFalse("Must not pass &bull; inside escapeHtml()", script.contains("&bull;\")"))
    assertFalse("Must not pass &bull; inside escapeHtml() args", Regex("escapeHtml\\([^)]*&bull;").containsMatchIn(script))

    // Verify responsive iOS 9.3.5 float/clearfix card grid (1 2 / 3 4 & 1 2 3 / 4 5 6)
    assertTrue(html.contains(".two-col-grid.three-col-wide"))
    assertTrue(html.contains("two-col-grid tools-grid"))
    assertTrue(html.contains("@media (min-width: 920px)"))
    assertTrue(html.contains("id=\"qaLogsBtn\""))
    val vitalTileCss = html.substringAfter(".vital-tile {").substringBefore("}")
    val actionTileCss = html.substringAfter(".action-tile {").substringBefore("}")
    assertTrue(vitalTileCss.contains("float: left"))
    assertTrue(actionTileCss.contains("float: left"))
    assertFalse("vital-tile must use float instead of inline-block on iOS 9.3.5 Safari", vitalTileCss.contains("inline-block"))
    assertFalse("action-tile must use float instead of inline-block on iOS 9.3.5 Safari", actionTileCss.contains("inline-block"))
  }

  @Test
  fun `lan pin lock gates web ui and api validates cookie handles logout and serves apple touch icon`() {
    assertFalse(prefs.isPinLockActive())
    assertFalse(prefs.setPinCode("12"))
    assertTrue(prefs.setPinCode("2580"))
    assertTrue(prefs.isPinLockActive())
    assertTrue(prefs.verifyPinCode("2580"))
    assertFalse(prefs.verifyPinCode("0000"))

    // Locked root returns 401 PIN gate HTML with strict ES5
    val lockedRoot = URL("http://127.0.0.1:$port/").openConnection() as HttpURLConnection
    assertEquals(401, lockedRoot.responseCode)
    val gateHtml = lockedRoot.errorStream.bufferedReader().readText()
    assertTrue(gateHtml.contains("LAN FileBox Locked"))
    assertTrue(gateHtml.contains("id=\"pinGateForm\""))
    assertTrue(gateHtml.contains("apple-touch-icon.png"))
    val gateScript = gateHtml.substringAfter("<script>").substringBefore("</script>")
    assertFalse(gateScript.contains("const "))
    assertFalse(gateScript.contains("let "))
    assertFalse(gateScript.contains("=>"))
    assertFalse(gateScript.contains("fetch("))

    // Locked API returns 401 JSON
    val lockedApi = URL("http://127.0.0.1:$port/api/list?path=%2F").openConnection() as HttpURLConnection
    assertEquals(401, lockedApi.responseCode)
    assertTrue(lockedApi.errorStream.bufferedReader().readText().contains("\"authRequired\":true"))

    // Apple touch icon remains accessible without auth and returns valid PNG bytes
    val iconConn = URL("http://127.0.0.1:$port/apple-touch-icon.png").openConnection() as HttpURLConnection
    assertEquals(200, iconConn.responseCode)
    assertEquals("image/png", iconConn.getHeaderField("Content-Type"))
    val iconBytes = iconConn.inputStream.readBytes()
    assertTrue(iconBytes.size > 24)
    assertEquals(0x89, iconBytes[0].toInt() and 0xFF)
    assertEquals(0x50, iconBytes[1].toInt() and 0xFF)
    assertEquals(0x4E, iconBytes[2].toInt() and 0xFF)
    assertEquals(0x47, iconBytes[3].toInt() and 0xFF)

    // Login with valid PIN issues HttpOnly cookie
    val loginConn =
      (URL("http://127.0.0.1:$port/api/auth/login").openConnection() as HttpURLConnection).apply {
        requestMethod = "POST"
        doOutput = true
        setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
        outputStream.use { it.write("pin=2580".toByteArray(StandardCharsets.UTF_8)) }
      }
    assertEquals(200, loginConn.responseCode)
    val setCookie = loginConn.getHeaderField("Set-Cookie") ?: ""
    assertTrue(setCookie.contains("lanbox_auth="))
    val cookiePair = setCookie.substringBefore(";")

    // Authenticated requests pass with cookie
    val authedList =
      (URL("http://127.0.0.1:$port/api/list?path=%2F").openConnection() as HttpURLConnection).apply {
        setRequestProperty("Cookie", cookiePair)
      }
    assertEquals(200, authedList.responseCode)
    assertTrue(authedList.inputStream.bufferedReader().readText().contains("notes.txt"))

    // Logout invalidates session epoch so old cookie becomes 401
    val logoutConn =
      (URL("http://127.0.0.1:$port/api/auth/logout").openConnection() as HttpURLConnection).apply {
        requestMethod = "POST"
        setRequestProperty("Cookie", cookiePair)
      }
    assertEquals(200, logoutConn.responseCode)

    val staleCookieConn =
      (URL("http://127.0.0.1:$port/api/list?path=%2F").openConnection() as HttpURLConnection).apply {
        setRequestProperty("Cookie", cookiePair)
      }
    assertEquals(401, staleCookieConn.responseCode)

    // 5 consecutive wrong PIN attempts trigger 429 cooldown
    for (attempt in 1..4) {
      val badConn =
        (URL("http://127.0.0.1:$port/api/auth/login").openConnection() as HttpURLConnection).apply {
          requestMethod = "POST"
          doOutput = true
          setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
          outputStream.use { it.write("pin=9999".toByteArray(StandardCharsets.UTF_8)) }
        }
      assertEquals("Attempt $attempt should be 401", 401, badConn.responseCode)
    }
    val fifthBadConn =
      (URL("http://127.0.0.1:$port/api/auth/login").openConnection() as HttpURLConnection).apply {
        requestMethod = "POST"
        doOutput = true
        setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
        outputStream.use { it.write("pin=9999".toByteArray(StandardCharsets.UTF_8)) }
      }
    assertEquals(429, fifthBadConn.responseCode)

    prefs.clearPinCode()
    assertFalse(prefs.isPinLockActive())
    val unlockedRoot = URL("http://127.0.0.1:$port/").openConnection() as HttpURLConnection
    assertEquals(200, unlockedRoot.responseCode)
  }

  @Test
  fun `batch zip and batch delete handle multiple selections and block traversal`() {
    File(tempRoot, "alpha.txt").writeText("Alpha content")
    File(tempRoot, "beta.txt").writeText("Beta content")

    val zipConn =
      (URL("http://127.0.0.1:$port/batch-zip").openConnection() as HttpURLConnection).apply {
        requestMethod = "POST"
        doOutput = true
        setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
        outputStream.use {
          it.write("path=%2Falpha.txt&path=%2Fdocs".toByteArray(StandardCharsets.UTF_8))
        }
      }
    assertEquals(200, zipConn.responseCode)
    assertEquals("application/zip", zipConn.getHeaderField("Content-Type"))
    val zipEntries = ArrayList<String>()
    ZipInputStream(zipConn.inputStream).use { zis ->
      while (true) {
        val entry = zis.nextEntry ?: break
        zipEntries.add(entry.name)
        zis.closeEntry()
      }
    }
    assertTrue(zipEntries.contains("alpha.txt"))
    assertTrue(zipEntries.contains("docs/guide.md"))

    val getZipConn =
      URL("http://127.0.0.1:$port/api/batch-zip?path=%2Fbeta.txt").openConnection() as HttpURLConnection
    assertEquals(200, getZipConn.responseCode)
    val getZipEntries = ArrayList<String>()
    ZipInputStream(getZipConn.inputStream).use { zis ->
      while (true) {
        val entry = zis.nextEntry ?: break
        getZipEntries.add(entry.name)
        zis.closeEntry()
      }
    }
    assertEquals(listOf("beta.txt"), getZipEntries)

    val delConn =
      (URL("http://127.0.0.1:$port/api/batch-delete").openConnection() as HttpURLConnection).apply {
        requestMethod = "POST"
        doOutput = true
        setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
        outputStream.use {
          it.write("path=%2Falpha.txt&path=%2F..%2Fescape.txt".toByteArray(StandardCharsets.UTF_8))
        }
      }
    assertEquals(200, delConn.responseCode)
    val delJson = delConn.inputStream.bufferedReader().readText()
    assertTrue(delJson.contains("\"deleted\":1"))
    assertTrue(delJson.contains("\"failed\":1"))
    assertFalse(File(tempRoot, "alpha.txt").exists())
    assertTrue(File(tempRoot, "beta.txt").exists())

    val rootDelConn =
      (URL("http://127.0.0.1:$port/api/batch-delete").openConnection() as HttpURLConnection).apply {
        requestMethod = "POST"
        doOutput = true
        setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
        outputStream.use { it.write("path=%2F".toByteArray(StandardCharsets.UTF_8)) }
      }
    assertEquals(400, rootDelConn.responseCode)
    assertTrue(tempRoot.exists())
  }

  @Test
  fun `recent dial history clears via api and low battery safeguard evaluates rules`() {
    HostPhoneManager.recordRecentCallForTest(context, "*100#", "SIM 1")
    val phoneConn =
      URL("http://127.0.0.1:$port/api/phone/status").openConnection() as HttpURLConnection
    assertEquals(200, phoneConn.responseCode)
    val phoneJson = phoneConn.inputStream.bufferedReader().readText()
    assertTrue(phoneJson.contains("\"recentCalls\":["))
    assertTrue(phoneJson.contains("*100#"))

    val clearConn =
      (URL("http://127.0.0.1:$port/api/phone/history/clear").openConnection() as HttpURLConnection).apply {
        requestMethod = "POST"
      }
    assertEquals(200, clearConn.responseCode)
    val clearJson = clearConn.inputStream.bufferedReader().readText()
    assertTrue(clearJson.contains("\"recentCalls\":[]"))

    prefs.setLowBatteryThresholdPercent(15)
    prefs.setLowBatteryAction(ServerPreferences.ACTION_SCREEN_ONLY)
    assertEquals(15, ServerPreferences(context).getLowBatteryThresholdPercent())
    assertEquals(ServerPreferences.ACTION_SCREEN_ONLY, ServerPreferences(context).getLowBatteryAction())

    val statsConn =
      URL("http://127.0.0.1:$port/api/stats").openConnection() as HttpURLConnection
    assertEquals(200, statsConn.responseCode)
    val statsJson = statsConn.inputStream.bufferedReader().readText()
    assertTrue(statsJson.contains("\"pinLockEnabled\":false"))
    assertTrue(statsJson.contains("\"lowBatteryThresholdPercent\":15"))
    assertTrue(statsJson.contains("\"lowBatteryAction\":\"screen_only\""))

    assertEquals(
      HttpFileServerService.Companion.BatterySafeguardDecision.NONE,
      HttpFileServerService.evaluateBatterySafeguard(
        percent = 10,
        isCharging = true,
        thresholdPercent = 15,
        action = ServerPreferences.ACTION_STOP_SERVER,
      ),
    )
    assertEquals(
      HttpFileServerService.Companion.BatterySafeguardDecision.NONE,
      HttpFileServerService.evaluateBatterySafeguard(
        percent = 10,
        isCharging = false,
        thresholdPercent = 0,
        action = ServerPreferences.ACTION_STOP_SERVER,
      ),
    )
    assertEquals(
      HttpFileServerService.Companion.BatterySafeguardDecision.NONE,
      HttpFileServerService.evaluateBatterySafeguard(
        percent = 25,
        isCharging = false,
        thresholdPercent = 15,
        action = ServerPreferences.ACTION_STOP_SERVER,
      ),
    )
    assertEquals(
      HttpFileServerService.Companion.BatterySafeguardDecision.STOP_SERVER,
      HttpFileServerService.evaluateBatterySafeguard(
        percent = 15,
        isCharging = false,
        thresholdPercent = 15,
        action = ServerPreferences.ACTION_STOP_SERVER,
      ),
    )
    assertEquals(
      HttpFileServerService.Companion.BatterySafeguardDecision.DISABLE_SCREEN_ONLY,
      HttpFileServerService.evaluateBatterySafeguard(
        percent = 12,
        isCharging = false,
        thresholdPercent = 15,
        action = ServerPreferences.ACTION_SCREEN_ONLY,
      ),
    )
  }

  @Test
  fun `notifications api returns full metadata filters remotely dismisses and respects pin lock`() {
    val now = System.currentTimeMillis()
    val rec1 =
      DeviceNotificationRecord(
        key = "0|com.whatsapp|1|chat|1000",
        id = 1,
        tag = "chat",
        packageName = "com.whatsapp",
        appLabel = "WhatsApp",
        title = "Alice",
        text = "Hi there",
        bigText = "Hi there — are we meeting at 5?",
        subText = "Messages",
        infoText = "info",
        summaryText = "1 unread",
        category = "msg",
        channelId = "chat_msgs",
        priority = 1,
        importance = "high",
        postTimeMs = now - 5_000L,
        timeLabel = "10:15",
        isOngoing = false,
        isClearable = true,
        isGroupSummary = false,
        groupKey = "group_wa",
        number = 2,
        tickerText = "Alice: Hi there",
        actionTitles = listOf("Reply", "Mark read"),
        extrasSummary = mapOf("android.title" to "Alice"),
      )
    val rec2 =
      DeviceNotificationRecord(
        key = "0|com.example|99|srv|1000",
        id = 99,
        tag = "srv",
        packageName = "com.example",
        appLabel = "LAN FileBox",
        title = "Server Online",
        text = "Running on :8080",
        bigText = "",
        subText = "",
        infoText = "",
        summaryText = "",
        category = "service",
        channelId = "server_ch",
        priority = -1,
        importance = "low",
        postTimeMs = now - 10_000L,
        timeLabel = "10:14",
        isOngoing = true,
        isClearable = false,
        isGroupSummary = false,
        groupKey = "",
        number = 0,
        tickerText = "",
        actionTitles = listOf("Stop"),
        extrasSummary = emptyMap(),
      )
    HostNotificationManager.setTestNotifications(context, listOf(rec1, rec2), accessGranted = true)

    val allConn = URL("http://127.0.0.1:$port/api/notifications").openConnection() as HttpURLConnection
    assertEquals(200, allConn.responseCode)
    val allJson = allConn.inputStream.bufferedReader().readText()
    assertTrue(allJson.contains("\"accessGranted\":true"))
    assertTrue(allJson.contains("\"totalCount\":2"))
    assertTrue(allJson.contains("\"channelId\":\"chat_msgs\""))
    assertTrue(allJson.contains("\"actionTitles\":[\"Reply\",\"Mark read\"]"))
    assertTrue(allJson.contains("\"groupKey\":\"group_wa\""))
    assertTrue(allJson.contains("\"extrasSummary\""))

    // Filter by query + clearable
    val filteredConn =
      URL("http://127.0.0.1:$port/api/notifications?q=meeting&clearable=1").openConnection() as HttpURLConnection
    assertEquals(200, filteredConn.responseCode)
    val filteredJson = filteredConn.inputStream.bufferedReader().readText()
    assertTrue(filteredJson.contains("com.whatsapp"))
    assertFalse(filteredJson.contains("Server Online"))

    // Ongoing notification cannot be dismissed
    val ongoingConn =
      (URL("http://127.0.0.1:$port/api/notifications/dismiss").openConnection() as HttpURLConnection).apply {
        requestMethod = "POST"
        doOutput = true
        setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
        outputStream.use {
          it.write("key=0%7Ccom.example%7C99%7Csrv%7C1000".toByteArray(StandardCharsets.UTF_8))
        }
      }
    assertEquals(400, ongoingConn.responseCode)

    // Missing notification returns 404
    val missingConn =
      (URL("http://127.0.0.1:$port/api/notifications/dismiss").openConnection() as HttpURLConnection).apply {
        requestMethod = "POST"
        doOutput = true
        setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
        outputStream.use { it.write("key=does_not_exist".toByteArray(StandardCharsets.UTF_8)) }
      }
    assertEquals(404, missingConn.responseCode)

    // Clearable notification dismisses cleanly (200)
    val dismissConn =
      (URL("http://127.0.0.1:$port/api/notifications/dismiss").openConnection() as HttpURLConnection).apply {
        requestMethod = "POST"
        doOutput = true
        setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
        outputStream.use {
          it.write("key=0%7Ccom.whatsapp%7C1%7Cchat%7C1000".toByteArray(StandardCharsets.UTF_8))
        }
      }
    assertEquals(200, dismissConn.responseCode)
    val afterDismiss = dismissConn.inputStream.bufferedReader().readText()
    assertTrue(afterDismiss.contains("\"totalCount\":1"))
    assertTrue(afterDismiss.contains("Server Online"))

    // Clear dismissible keeps ongoing
    HostNotificationManager.setTestNotifications(context, listOf(rec1, rec2), accessGranted = true)
    val clearConn =
      (URL("http://127.0.0.1:$port/api/notifications/clear").openConnection() as HttpURLConnection).apply {
        requestMethod = "POST"
      }
    assertEquals(200, clearConn.responseCode)
    val afterClear = clearConn.inputStream.bufferedReader().readText()
    assertTrue(afterClear.contains("\"totalCount\":1"))
    assertFalse(afterClear.contains("com.whatsapp"))

    // PIN lock gates notifications endpoint
    prefs.setPinCode("4321")
    val lockedConn = URL("http://127.0.0.1:$port/api/notifications").openConnection() as HttpURLConnection
    assertEquals(401, lockedConn.responseCode)
    prefs.clearPinCode()
  }

  @Test
  fun `media session activates on host playback responds to bluetooth actions and releases`() {
    val musicDir = File(tempRoot, "Music")
    val track1 = File(musicDir, "01_sunrise.mp3")
    HostAudioManager.playTargetOrAuto(context, tempRoot, track1, musicDir)
    assertTrue(HostAudioManager.isMediaSessionActive())
    assertEquals(HostPlaybackState.PLAYING, HostAudioManager.snapshot(context).state)

    HostAudioManager.dispatchMediaButtonAction(context, "pause")
    assertEquals(HostPlaybackState.PAUSED, HostAudioManager.snapshot(context).state)

    HostAudioManager.dispatchMediaButtonAction(context, "play")
    assertEquals(HostPlaybackState.PLAYING, HostAudioManager.snapshot(context).state)

    HostAudioManager.dispatchMediaButtonAction(context, "next")
    assertTrue(HostAudioManager.snapshot(context).trackName.contains("02_sunset"))

    HostAudioManager.dispatchMediaButtonAction(context, "prev")
    assertTrue(HostAudioManager.snapshot(context).trackName.contains("01_sunrise"))

    HostAudioManager.dispatchMediaButtonAction(context, "forward")
    HostAudioManager.dispatchMediaButtonAction(context, "back")
    HostAudioManager.dispatchMediaButtonAction(context, "stop")
    assertEquals(HostPlaybackState.STOPPED, HostAudioManager.snapshot(context).state)

    HostAudioManager.release()
    assertFalse(HostAudioManager.isMediaSessionActive())
  }

  @Test
  fun `today call log returns all daily entries without limit filters by type and respects pin lock`() {
    val now = System.currentTimeMillis()
    val midnight = HostPhoneManager.localMidnightEpochMs(now)
    assertTrue(midnight <= now)
    assertTrue(now - midnight < 24L * 60L * 60L * 1000L)

    val logs =
      listOf(
        CallLogEntry("1", "Bob", "+2567001", "missed", now - 1_000L, "10:20", 0L, "0s", "SIM 1"),
        CallLogEntry("2", "Carol", "+2567002", "incoming", now - 2_000L, "10:15", 45L, "45s", "SIM 1"),
        CallLogEntry("3", "Dan", "+2567003", "outgoing", now - 3_000L, "10:10", 90L, "1m 30s", "SIM 2"),
        CallLogEntry("4", "Eve", "+2567004", "rejected", now - 4_000L, "10:05", 0L, "0s", "SIM 1"),
        CallLogEntry("5", "Spam", "+2567005", "blocked", now - 5_000L, "10:00", 0L, "0s", "SIM 1"),
        CallLogEntry("6", "Yesterday", "+2567006", "missed", midnight - 60_000L, "23:59", 0L, "0s", "SIM 1"),
      )
    HostPhoneManager.setTestCallLogs(logs, permissionGranted = true)

    val allConn = URL("http://127.0.0.1:$port/api/phone/call-logs").openConnection() as HttpURLConnection
    assertEquals(200, allConn.responseCode)
    val allJson = allConn.inputStream.bufferedReader().readText()
    assertTrue(allJson.contains("\"totalCount\":5"))
    assertTrue(allJson.contains("\"missedCount\":1"))
    assertTrue(allJson.contains("\"incomingCount\":1"))
    assertTrue(allJson.contains("\"outgoingCount\":1"))
    assertTrue(allJson.contains("rejected"))
    assertTrue(allJson.contains("blocked"))
    assertFalse(allJson.contains("Yesterday"))

    val missedConn =
      URL("http://127.0.0.1:$port/api/phone/call-logs?type=missed").openConnection() as HttpURLConnection
    assertEquals(200, missedConn.responseCode)
    val missedJson = missedConn.inputStream.bufferedReader().readText()
    assertTrue(missedJson.contains("\"filteredCount\":1"))
    assertTrue(missedJson.contains("Bob"))
    assertFalse(missedJson.contains("Carol"))

    // PIN lock gates call logs endpoint
    prefs.setPinCode("4321")
    val lockedConn = URL("http://127.0.0.1:$port/api/phone/call-logs").openConnection() as HttpURLConnection
    assertEquals(401, lockedConn.responseCode)
    prefs.clearPinCode()
  }

  @Test
  fun `host contacts search paginates 100 per page filters by name and number and respects pin lock`() {
    val seed =
      (1..250).map { idx ->
        val padded = idx.toString().padStart(3, '0')
        HostContactItem(
          id = "$idx",
          name = if (idx == 187) "Zara Special" else "Contact $padded",
          number = "+2567000$padded",
          label = "Mobile",
        )
      }
    HostPhoneManager.setTestHostContacts(seed, permissionGranted = true)

    val p1Conn =
      URL("http://127.0.0.1:$port/api/phone/host-contacts?offset=0&limit=100").openConnection() as HttpURLConnection
    assertEquals(200, p1Conn.responseCode)
    val p1Json = p1Conn.inputStream.bufferedReader().readText()
    val p1Obj = org.json.JSONObject(p1Json)
    assertEquals(250, p1Obj.getInt("total"))
    assertEquals(100, p1Obj.getJSONArray("items").length())
    assertTrue(p1Obj.getBoolean("hasMore"))

    val p2Obj =
      org.json.JSONObject(
        URL("http://127.0.0.1:$port/api/phone/host-contacts?offset=100&limit=100").readText()
      )
    assertEquals(100, p2Obj.getJSONArray("items").length())
    assertTrue(p2Obj.getBoolean("hasMore"))

    val p3Obj =
      org.json.JSONObject(
        URL("http://127.0.0.1:$port/api/phone/host-contacts?offset=200&limit=100").readText()
      )
    assertEquals(50, p3Obj.getJSONArray("items").length())
    assertFalse(p3Obj.getBoolean("hasMore"))

    // Search by name
    val byNameObj =
      org.json.JSONObject(
        URL("http://127.0.0.1:$port/api/phone/host-contacts?q=Zara").readText()
      )
    assertEquals(1, byNameObj.getInt("total"))
    assertEquals("Zara Special", byNameObj.getJSONArray("items").getJSONObject(0).getString("name"))

    // Search by phone number
    val byNumObj =
      org.json.JSONObject(
        URL("http://127.0.0.1:$port/api/phone/host-contacts?q=00187").readText()
      )
    assertEquals(1, byNumObj.getInt("total"))
    assertEquals("Zara Special", byNumObj.getJSONArray("items").getJSONObject(0).getString("name"))

    // PIN lock gates host contacts endpoint
    prefs.setPinCode("4321")
    val lockedConn =
      URL("http://127.0.0.1:$port/api/phone/host-contacts?offset=0&limit=100").openConnection() as HttpURLConnection
    assertEquals(401, lockedConn.responseCode)
    prefs.clearPinCode()
  }

  @Test
  fun `v3 sms inbox pagination search send validation and pin lock`() {
    val now = System.currentTimeMillis()
    val seed =
      (1..65).map { idx ->
        SmsMessageItem(
          id = idx.toLong(),
          threadId = idx.toLong(),
          address = "+256700${idx.toString().padStart(4, '0')}",
          senderName = if (idx == 10) "Alice" else "",
          body = if (idx == 10) "Meeting at noon" else "Message $idx",
          dateMs = now - idx * 1_000L,
          timeLabel = "10:00",
          type = if (idx % 2 == 0) "sent" else "inbox",
          read = true,
          subId = 1,
        )
      }
    HostSmsManager.setTestSmsMessages(seed, readGranted = true, sendGranted = true)
    HostSmsManager.setTestSmsSendHandler { to, body, _ ->
      200 to """{"ok":true,"to":"$to","body":"$body"}"""
    }

    val p1 = org.json.JSONObject(URL("http://127.0.0.1:$port/api/sms/inbox?offset=0&limit=50").readText())
    assertEquals(65, p1.getInt("total"))
    assertEquals(50, p1.getJSONArray("items").length())
    assertTrue(p1.getBoolean("hasMore"))

    val filtered = org.json.JSONObject(URL("http://127.0.0.1:$port/api/sms/inbox?q=Meeting").readText())
    assertEquals(1, filtered.getInt("total"))
    assertEquals("Alice", filtered.getJSONArray("items").getJSONObject(0).getString("senderName"))

    // Empty body validation
    val badSend = (URL("http://127.0.0.1:$port/api/sms/send").openConnection() as HttpURLConnection).apply {
      requestMethod = "POST"
      doOutput = true
      outputStream.use { it.write("number=+2567001234&body=".toByteArray()) }
    }
    assertEquals(400, badSend.responseCode)

    // Valid send
    val okSend = (URL("http://127.0.0.1:$port/api/sms/send").openConnection() as HttpURLConnection).apply {
      requestMethod = "POST"
      doOutput = true
      outputStream.use { it.write("number=+2567001234&body=Hello".toByteArray()) }
    }
    assertEquals(200, okSend.responseCode)
    assertTrue(okSend.inputStream.bufferedReader().readText().contains("\"ok\":true"))

    // PIN gate
    prefs.setPinCode("4321")
    val locked = URL("http://127.0.0.1:$port/api/sms/inbox").openConnection() as HttpURLConnection
    assertEquals(401, locked.responseCode)
    prefs.clearPinCode()
  }

  @Test
  fun `v3 display controls update brightness rotate timeout reject ungranted and respect pin lock`() {
    HostDisplayManager.setTestDisplayState(
      DisplayStatus(
        writeSettingsGranted = false,
        brightnessRaw = 128,
        brightnessPercent = 50,
        autoBrightness = false,
        autoRotate = false,
        screenTimeoutMs = 60_000,
      )
    )
    val deniedConn = (URL("http://127.0.0.1:$port/api/display/brightness").openConnection() as HttpURLConnection).apply {
      requestMethod = "POST"
      doOutput = true
      outputStream.use { it.write("percent=80&auto=0".toByteArray()) }
    }
    assertEquals(403, deniedConn.responseCode)

    HostDisplayManager.setTestDisplayState(
      DisplayStatus(
        writeSettingsGranted = true,
        brightnessRaw = 128,
        brightnessPercent = 50,
        autoBrightness = false,
        autoRotate = false,
        screenTimeoutMs = 60_000,
      )
    )
    val bConn = (URL("http://127.0.0.1:$port/api/display/brightness").openConnection() as HttpURLConnection).apply {
      requestMethod = "POST"
      doOutput = true
      outputStream.use { it.write("percent=80&auto=0".toByteArray()) }
    }
    assertEquals(200, bConn.responseCode)
    assertEquals(80, org.json.JSONObject(bConn.inputStream.bufferedReader().readText()).getInt("brightnessPercent"))

    val rConn = (URL("http://127.0.0.1:$port/api/display/rotate").openConnection() as HttpURLConnection).apply {
      requestMethod = "POST"
      doOutput = true
      outputStream.use { it.write("enabled=1".toByteArray()) }
    }
    assertEquals(200, rConn.responseCode)
    assertTrue(org.json.JSONObject(rConn.inputStream.bufferedReader().readText()).getBoolean("autoRotate"))

    val tConn = (URL("http://127.0.0.1:$port/api/display/timeout").openConnection() as HttpURLConnection).apply {
      requestMethod = "POST"
      doOutput = true
      outputStream.use { it.write("timeoutMs=300000".toByteArray()) }
    }
    assertEquals(200, tConn.responseCode)
    assertEquals(300_000, org.json.JSONObject(tConn.inputStream.bufferedReader().readText()).getInt("screenTimeoutMs"))

    prefs.setPinCode("4321")
    val locked = URL("http://127.0.0.1:$port/api/display/status").openConnection() as HttpURLConnection
    assertEquals(401, locked.responseCode)
    prefs.clearPinCode()
  }

  @Test
  fun `v3 host app launcher filters launches returns 404 for missing and respects pin lock`() {
    HostAppsManager.setTestApps(
      listOf(
        LaunchableAppInfo("Calculator", "com.android.calculator2", true),
        LaunchableAppInfo("Notes Pro", "com.example.notes", false),
      )
    )
    val listObj = org.json.JSONObject(URL("http://127.0.0.1:$port/api/apps/list?q=notes").readText())
    assertEquals(1, listObj.getInt("count"))
    assertEquals("com.example.notes", listObj.getJSONArray("apps").getJSONObject(0).getString("packageName"))

    val okLaunch = (URL("http://127.0.0.1:$port/api/apps/launch").openConnection() as HttpURLConnection).apply {
      requestMethod = "POST"
      doOutput = true
      outputStream.use { it.write("packageName=com.example.notes".toByteArray()) }
    }
    assertEquals(200, okLaunch.responseCode)

    val missLaunch = (URL("http://127.0.0.1:$port/api/apps/launch").openConnection() as HttpURLConnection).apply {
      requestMethod = "POST"
      doOutput = true
      outputStream.use { it.write("packageName=com.missing.app".toByteArray()) }
    }
    assertEquals(404, missLaunch.responseCode)

    prefs.setPinCode("4321")
    val locked = URL("http://127.0.0.1:$port/api/apps/list").openConnection() as HttpURLConnection
    assertEquals(401, locked.responseCode)
    prefs.clearPinCode()
  }

  @Test
  fun `v3 gps location endpoint returns coordinates map link and respects pin lock`() {
    HostLocationManager.setTestLocation(
      HostLocationFix(
        latitude = 0.347596,
        longitude = 32.582520,
        accuracyMeters = 12f,
        provider = "gps",
        timestampMs = System.currentTimeMillis(),
        timeLabel = "10:15:00",
        mapsUrl = "https://maps.google.com/?q=0.347596,32.582520",
      )
    )
    val obj = org.json.JSONObject(URL("http://127.0.0.1:$port/api/location").readText())
    assertTrue(obj.getBoolean("ok"))
    assertEquals("gps", obj.getString("provider"))
    assertTrue(obj.getString("mapsUrl").contains("maps.google.com/?q=0.347596,32.582520"))

    prefs.setPinCode("4321")
    val locked = URL("http://127.0.0.1:$port/api/location").openConnection() as HttpURLConnection
    assertEquals(401, locked.responseCode)
    prefs.clearPinCode()
  }

  @Test
  fun `v3 notification quick reply and action triggers validate input and respect pin lock`() {
    val rec =
      DeviceNotificationRecord(
        key = "chat|1",
        id = 1,
        tag = "",
        packageName = "com.whatsapp",
        appLabel = "WhatsApp",
        title = "Alice",
        text = "Are you home?",
        bigText = "",
        subText = "",
        infoText = "",
        summaryText = "",
        category = "msg",
        channelId = "chats",
        priority = 1,
        importance = "High",
        postTimeMs = System.currentTimeMillis(),
        timeLabel = "10:20",
        isOngoing = false,
        isClearable = true,
        isGroupSummary = false,
        groupKey = "",
        number = 1,
        tickerText = "",
        actionTitles = listOf("Mark Read", "Reply"),
        extrasSummary = emptyMap(),
        actions =
          listOf(
            NotificationActionMeta(0, "Mark Read", false, ""),
            NotificationActionMeta(1, "Reply", true, "Type reply..."),
          ),
      )
    HostNotificationManager.setTestNotifications(context, listOf(rec), accessGranted = true)
    var captured: Triple<String, Int, String?>? = null
    HostNotificationManager.setTestActionHandler { k, idx, reply ->
      captured = Triple(k, idx, reply)
      true to "Done"
    }

    // Empty reply rejected
    val badReply = (URL("http://127.0.0.1:$port/api/notifications/action").openConnection() as HttpURLConnection).apply {
      requestMethod = "POST"
      doOutput = true
      outputStream.use { it.write("key=chat%7C1&index=1&reply=".toByteArray()) }
    }
    assertEquals(400, badReply.responseCode)

    // Valid quick reply
    val okReply = (URL("http://127.0.0.1:$port/api/notifications/action").openConnection() as HttpURLConnection).apply {
      requestMethod = "POST"
      doOutput = true
      outputStream.use { it.write("key=chat%7C1&index=1&reply=Yes%21".toByteArray()) }
    }
    assertEquals(200, okReply.responseCode)
    assertEquals(Triple("chat|1", 1, "Yes!"), captured)

    // Non-reply action button
    val okAct = (URL("http://127.0.0.1:$port/api/notifications/action").openConnection() as HttpURLConnection).apply {
      requestMethod = "POST"
      doOutput = true
      outputStream.use { it.write("key=chat%7C1&index=0".toByteArray()) }
    }
    assertEquals(200, okAct.responseCode)
    assertEquals(Triple("chat|1", 0, null), captured)

    prefs.setPinCode("4321")
    val locked = (URL("http://127.0.0.1:$port/api/notifications/action").openConnection() as HttpURLConnection).apply {
      requestMethod = "POST"
      doOutput = true
      outputStream.use { it.write("key=chat%7C1&index=0".toByteArray()) }
    }
    assertEquals(401, locked.responseCode)
    prefs.clearPinCode()
  }

  @Test
  fun `v3 remote server admin toggles locks updates battery rule and respects pin lock`() {
    val st = org.json.JSONObject(URL("http://127.0.0.1:$port/api/admin/status").readText())
    assertEquals("4.6", st.getString("versionName"))
    assertEquals(10, st.getInt("versionCode"))

    val lockConn = (URL("http://127.0.0.1:$port/api/admin/locks").openConnection() as HttpURLConnection).apply {
      requestMethod = "POST"
      doOutput = true
      outputStream.use { it.write("screen=1&wake=0".toByteArray()) }
    }
    assertEquals(200, lockConn.responseCode)
    assertTrue(prefs.isKeepScreenAwakeEnabled())
    assertFalse(prefs.isKeepCpuAwakeEnabled())

    val batConn = (URL("http://127.0.0.1:$port/api/admin/battery").openConnection() as HttpURLConnection).apply {
      requestMethod = "POST"
      doOutput = true
      outputStream.use { it.write("threshold=20&action=screen_only".toByteArray()) }
    }
    assertEquals(200, batConn.responseCode)
    assertEquals(20, prefs.getLowBatteryThresholdPercent())
    assertEquals(ServerPreferences.ACTION_SCREEN_ONLY, prefs.getLowBatteryAction())

    prefs.setPinCode("4321")
    val locked = URL("http://127.0.0.1:$port/api/admin/status").openConnection() as HttpURLConnection
    assertEquals(401, locked.responseCode)
    prefs.clearPinCode()
  }

  @Test
  fun `v3 web ui stays strict ES5 without css grid css vars or per file qr codes`() {
    val html =
      WebUiTemplate.buildHtml(
        currentPath = "/",
        batteryPercent = 85,
        isCharging = false,
        usedText = "10 GB",
        totalText = "64 GB",
        freeText = "54 GB",
        usedPercent = 16,
        initialItemsJson = "[]",
      )
    // Verify all v3.0 DOM anchors exist
    assertTrue(html.contains("id=\"adminCard\""))
    assertTrue(html.contains("id=\"displayCard\""))
    assertTrue(html.contains("id=\"appsCard\""))
    assertTrue(html.contains("id=\"locationCard\""))
    assertTrue(html.contains("id=\"phoneSubSmsBtn\""))
    assertTrue(html.contains("id=\"phoneSmsPane\""))
    assertTrue(html.contains("data-notif-reply-key"))
    assertTrue(html.contains("data-notif-action-key"))
    assertFalse(html.contains("/api/qr"))
    assertFalse(html.contains("display: grid"))
    assertFalse(html.contains("display:grid"))
    assertFalse(html.contains("var(--"))

    val scriptStart = html.indexOf("<script>")
    val scriptEnd = html.lastIndexOf("</script>")
    val js = html.substring(scriptStart, scriptEnd)
    assertFalse(js.contains("const "))
    assertFalse(js.contains("let "))
    assertFalse(js.contains("=>"))
    assertFalse(js.contains("fetch("))
    assertFalse(js.contains("`"))
    assertFalse(js.contains(".includes("))
    assertFalse(js.contains(".startsWith("))
    assertFalse(js.contains("Object.assign"))
  }

  @Test
  fun `v3 audio sleep timer sets cancels validates bounds and respects pin lock`() {
    fun postSleep(body: String): Pair<Int, String> {
      val conn =
        (URL("http://127.0.0.1:$port/api/audio/sleep-timer").openConnection() as HttpURLConnection)
          .apply {
            requestMethod = "POST"
            doOutput = true
            setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
            outputStream.use { it.write(body.toByteArray(StandardCharsets.UTF_8)) }
          }
      val stream = if (conn.responseCode in 200..299) conn.inputStream else conn.errorStream
      return conn.responseCode to stream?.bufferedReader()?.readText().orEmpty()
    }

    val (setCode, setJson) = postSleep("minutes=15")
    assertEquals(200, setCode)
    val setObj = org.json.JSONObject(setJson)
    assertTrue(setObj.getBoolean("sleepTimerActive"))
    assertTrue(setObj.getInt("sleepTimerRemainingSec") in 890..900)

    val (cancelCode, cancelJson) = postSleep("minutes=0")
    assertEquals(200, cancelCode)
    val cancelObj = org.json.JSONObject(cancelJson)
    assertFalse(cancelObj.getBoolean("sleepTimerActive"))
    assertEquals(0, cancelObj.getInt("sleepTimerRemainingSec"))

    val (badCode, _) = postSleep("minutes=999")
    assertEquals(400, badCode)

    prefs.setPinCode("4321")
    val (lockedCode, _) = postSleep("minutes=15")
    assertEquals(401, lockedCode)
    prefs.clearPinCode()
  }

  @Test
  fun `v3 host volume profiles apply valid presets reject unknown and respect pin lock`() {
    fun postProfile(profile: String): Pair<Int, String> {
      val conn =
        (URL("http://127.0.0.1:$port/api/host/volume-profile").openConnection() as HttpURLConnection)
          .apply {
            requestMethod = "POST"
            doOutput = true
            setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
            outputStream.use { it.write("profile=$profile".toByteArray(StandardCharsets.UTF_8)) }
          }
      val stream = if (conn.responseCode in 200..299) conn.inputStream else conn.errorStream
      return conn.responseCode to stream?.bufferedReader()?.readText().orEmpty()
    }

    val (nightCode, nightJson) = postProfile("night")
    assertEquals(200, nightCode)
    assertTrue(org.json.JSONObject(nightJson).getBoolean("ok"))

    val (muteCode, muteJson) = postProfile("mute")
    assertEquals(200, muteCode)
    assertTrue(org.json.JSONObject(muteJson).getBoolean("ok"))

    val (normalCode, normalJson) = postProfile("normal")
    assertEquals(200, normalCode)
    assertTrue(org.json.JSONObject(normalJson).getBoolean("ok"))

    val (loudCode, loudJson) = postProfile("loud")
    assertEquals(200, loudCode)
    assertTrue(org.json.JSONObject(loudJson).getBoolean("ok"))

    val (badCode, _) = postProfile("turbo")
    assertEquals(400, badCode)

    prefs.setPinCode("4321")
    val (lockedCode, _) = postProfile("night")
    assertEquals(401, lockedCode)
    prefs.clearPinCode()
  }

  @Test
  fun `v3 web ui includes mini player favorites resume slideshow sleep profiles and reply draft guard`() {
    val html =
      WebUiTemplate.buildHtml(
        currentPath = "/",
        batteryPercent = 85,
        isCharging = false,
        usedText = "10 GB",
        totalText = "64 GB",
        freeText = "54 GB",
        usedPercent = 16,
        initialItemsJson = "[]",
      )
    assertTrue(html.contains("id=\"persistentAudioEl\""))
    assertTrue(html.contains("id=\"miniPlayerBar\""))
    assertTrue(html.contains("id=\"miniHandoffBtn\""))
    assertTrue(html.contains("id=\"miniToggleBtn\""))
    assertTrue(html.contains("id=\"favFoldersBar\""))
    assertTrue(html.contains("id=\"pinCurrentFolderBtn\""))
    assertTrue(html.contains("id=\"viewerSlideshowBtn\""))
    assertTrue(html.contains("id=\"viewerSlideIntervalSelect\""))
    assertTrue(html.contains("id=\"viewerStartOverBtn\""))
    assertTrue(html.contains("id=\"audioSleepSelect\""))
    assertTrue(html.contains("id=\"volProfileMuteBtn\""))
    assertTrue(html.contains("id=\"volProfileNightBtn\""))
    assertTrue(html.contains("id=\"volProfileNormalBtn\""))
    assertTrue(html.contains("id=\"volProfileLoudBtn\""))
    assertTrue(html.contains("Browser UI"))
    assertTrue(html.contains("alertsReplyDrafts"))
    assertTrue(html.contains("isAlertsReplyFocused"))
    assertTrue(html.contains("mediaResumeMap"))
    assertTrue(html.contains("id=\"webVersionBadge\""))
    assertTrue(html.contains("v4.6"))
    assertTrue(html.contains("Host Control Console"))
  }
}
