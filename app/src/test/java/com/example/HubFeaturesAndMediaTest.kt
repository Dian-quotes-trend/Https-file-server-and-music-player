package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.lanfilebox.FileServerEngine
import com.example.lanfilebox.HostAudioManager
import com.example.lanfilebox.HostPlaybackState
import com.example.lanfilebox.LanPinAuthenticator
import com.example.lanfilebox.StorageOperations
import com.example.lanfilebox.WebUiTemplate
import java.io.File
import java.net.HttpURLConnection
import java.net.ServerSocket
import java.net.URL
import java.nio.charset.StandardCharsets
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowMediaPlayer
import org.robolectric.shadows.util.DataSource

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class HubFeaturesAndMediaTest {

  private lateinit var context: Context
  private lateinit var tempRoot: File
  private lateinit var stagingDir: File
  private lateinit var prefs: ServerPreferences
  private lateinit var engine: FileServerEngine
  private var port: Int = 0

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    prefs = ServerPreferences(context)
    prefs.clearPinCode()
    tempRoot = File(context.cacheDir, "hub_media_test_${System.nanoTime()}").apply { mkdirs() }
    stagingDir = File(context.cacheDir, "hub_media_stage_${System.nanoTime()}").apply { mkdirs() }

    val mediaBytes = ByteArray(1024) { (it % 251).toByte() }
    File(tempRoot, "clip.mp4").writeBytes(mediaBytes)
    File(tempRoot, "photo.webp").writeBytes(byteArrayOf(0x52, 0x49, 0x46, 0x46))
    val musicDir = File(tempRoot, "Music").apply { mkdirs() }
    val song = File(musicDir, "Midnight_Echo.mp3").apply { writeText("fake-audio-bytes") }
    ShadowMediaPlayer.addMediaInfo(
      DataSource.toDataSource(song.absolutePath),
      ShadowMediaPlayer.MediaInfo(95_000, 0),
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
            File(tempRoot, reqPath.removePrefix("/")).takeIf { it.exists() && it.isDirectory }
              ?: tempRoot
          val stats = statsProvider.getStats(tempRoot)
          WebUiTemplate.buildHtml(
            currentPath = StorageOperations.toRelativeWebPath(tempRoot, targetDir),
            batteryPercent = stats.batteryPercent,
            isCharging = stats.isCharging,
            usedText = DeviceStats.formatBytes(stats.usedBytes),
            totalText = DeviceStats.formatBytes(stats.totalBytes),
            freeText = DeviceStats.formatBytes(stats.freeBytes),
            usedPercent = stats.usedPercent,
            initialItemsJson = StorageOperations.listItemsJson(tempRoot, targetDir, ""),
            pinLockEnabled = prefs.isPinLockActive(),
          )
        },
        onListJson = { relPath, query ->
          val dir = File(tempRoot, relPath.removePrefix("/")).takeIf { it.exists() && it.isDirectory } ?: tempRoot
          StorageOperations.listDirectoryPayloadJson(tempRoot, dir, query)
        },
        onStatsJson = { statsProvider.toStatsJson(rootDir = tempRoot, prefs = prefs) },
        onDeletePost = { 403 to """{"ok":false}""" },
        onUploadPost = { _, _, _, _ -> 403 to """{"ok":false}""" },
        bindAddress = "127.0.0.1",
        pinAuthenticator = pinAuth,
      )
    engine.start()
  }

  @After
  fun tearDown() {
    engine.stop()
    HostAudioManager.stop(context, clearQueue = true)
    prefs.clearPinCode()
    tempRoot.deleteRecursively()
    stagingDir.deleteRecursively()
  }

  @Test
  fun whatsappRouteAndTabQuery_serveStrictEs5Html_andPinRedirectPreservesRoute() {
    val htmlConn = (URL("http://127.0.0.1:$port/whatsapp").openConnection() as HttpURLConnection)
    assertEquals(200, htmlConn.responseCode)
    val html = htmlConn.inputStream.bufferedReader(StandardCharsets.UTF_8).readText()
    assertTrue("Root HTML must parse tab query parameter", html.contains("function getQueryParam(name)"))
    assertTrue("WhatsApp module must auto-open fullscreen for /whatsapp", html.contains("wmdOpenFullscreen"))

    // Verify all inline scripts remain strict ES5 for iOS 9.3.5 / embedded WebView
    val scriptBlocks = Regex("<script>([\\s\\S]*?)</script>").findAll(html).map { it.groupValues[1] }.toList()
    assertTrue(scriptBlocks.isNotEmpty())
    scriptBlocks.forEach { script ->
      val codeOnly = stripJsStringLiterals(script)
      assertFalse("Must not use const in ES5 script", Regex("\\bconst\\b").containsMatchIn(codeOnly))
      assertFalse("Must not use let in ES5 script", Regex("\\blet\\b").containsMatchIn(codeOnly))
      assertFalse("Must not use arrow functions in ES5 script", codeOnly.contains("=>"))
      assertFalse("Must not use fetch() in ES5 script", codeOnly.contains("fetch("))
    }

    // With PIN lock enabled, /whatsapp serves HTTP 401 + PIN gate HTML that preserves path + query + hash
    prefs.setPinCode("1234")
    prefs.setPinLockEnabled(true)
    val pinConn = (URL("http://127.0.0.1:$port/whatsapp").openConnection() as HttpURLConnection)
    assertEquals(401, pinConn.responseCode)
    val pinHtml = pinConn.errorStream.bufferedReader(StandardCharsets.UTF_8).readText()
    assertTrue(
      "PIN unlock must preserve pathname + search + hash",
      pinHtml.contains("window.location.pathname || \"/\"") && pinHtml.contains("window.location.hash"),
    )
  }

  @Test
  fun streamAndHead_returnCorrectMimeTypesAndHttp206PartialContent() {
    val headConn =
      (URL("http://127.0.0.1:$port/stream?path=/clip.mp4").openConnection() as HttpURLConnection).apply {
        requestMethod = "HEAD"
      }
    assertEquals(200, headConn.responseCode)
    assertEquals("video/mp4", headConn.getHeaderField("Content-Type"))
    assertEquals("bytes", headConn.getHeaderField("Accept-Ranges"))
    assertEquals("1024", headConn.getHeaderField("Content-Length"))

    val rangeConn =
      (URL("http://127.0.0.1:$port/stream?path=/clip.mp4").openConnection() as HttpURLConnection).apply {
        setRequestProperty("Range", "bytes=100-199")
      }
    assertEquals(206, rangeConn.responseCode)
    assertEquals("video/mp4", rangeConn.getHeaderField("Content-Type"))
    assertEquals("bytes 100-199/1024", rangeConn.getHeaderField("Content-Range"))
    val partial = rangeConn.inputStream.readBytes()
    assertEquals(100, partial.size)
    assertEquals((100 % 251).toByte(), partial[0])

    val imgConn = (URL("http://127.0.0.1:$port/preview?path=/photo.webp").openConnection() as HttpURLConnection)
    assertEquals(200, imgConn.responseCode)
    assertEquals("image/webp", imgConn.getHeaderField("Content-Type"))
  }

  @Test
  fun hostAudioManager_ensureQueueLoadedScansHostWithoutAutoStartingPlayback() {
    HostAudioManager.stop(context, clearQueue = true)
    HostAudioManager.ensureQueueLoaded(context, tempRoot)

    val queue = HostAudioManager.queueState.value
    assertEquals(1, queue.size)
    assertTrue(queue.first().title.contains("Midnight_Echo"))
    assertEquals(HostPlaybackState.STOPPED, HostAudioManager.statusState.value.state)
  }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ServerHub2mAndRoutingUiTest {

  private val resetPrefsRule =
    object : ExternalResource() {
      override fun before() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        ctx.getSharedPreferences("lan_filebox_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        FsiScheduler.cancelAll(ctx)
      }
    }

  val composeTestRule = createAndroidComposeRule<ServerHubActivity>()

  @get:Rule
  val ruleChain: RuleChain = RuleChain.outerRule(resetPrefsRule).around(composeTestRule)

  @Test
  fun serverHub_supports2mIntervalChip_andKeepsBrowseFilesInsideHub() {
    composeTestRule.waitForIdle()
    val ctx = ApplicationProvider.getApplicationContext<Context>()
    FsiScheduler.setIntervalMinutes(ctx, 2)
    assertEquals(2, FsiScheduler.getIntervalMinutes(ctx))

    // Browse Files opens the native ServerHubFilesScreen inside ServerHubActivity
    composeTestRule.onNodeWithTag("hub_action_browse_files").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("hub_files_back").assertIsDisplayed()
    composeTestRule.onNodeWithTag("hub_files_back").performClick()
    composeTestRule.waitForIdle()

    // Back to Hub preserves the activity and Hub controls remain active
    composeTestRule.onNodeWithTag("hub_action_whatsapp").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("hub_action_play_music").performScrollTo().assertIsDisplayed()
  }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MusicPlayerActivityUiTest {

  private lateinit var tempMusicRoot: File

  private val setupMusicRootRule =
    object : ExternalResource() {
      override fun before() {
        com.example.lanfilebox.cloud.ProEntitlementManager.setTestStatusOverride(
          com.example.lanfilebox.cloud.ProStatusSnapshot(isSignedIn = true, isPro = true, isAdmin = true, userEmail = "test@pro.com")
        )
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        ctx.getSharedPreferences("lan_filebox_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        HostAudioManager.stop(ctx, clearQueue = true)
        tempMusicRoot = File(ctx.cacheDir, "music_ui_test_${System.nanoTime()}").apply { mkdirs() }
        val track = File(tempMusicRoot, "Acoustic_Dawn.mp3").apply { writeText("audio") }
        ShadowMediaPlayer.addMediaInfo(
          DataSource.toDataSource(track.absolutePath),
          ShadowMediaPlayer.MediaInfo(60_000, 0),
        )
        ServerPreferences(ctx).setRootPath(tempMusicRoot.absolutePath)
      }

      override fun after() {
        com.example.lanfilebox.cloud.ProEntitlementManager.setTestStatusOverride(null)
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        HostAudioManager.stop(ctx, clearQueue = true)
        ServerPreferences(ctx).setRootPath("")
        tempMusicRoot.deleteRecursively()
      }
    }

  val composeTestRule = createAndroidComposeRule<MusicPlayerActivity>()

  @get:Rule
  val ruleChain: RuleChain = RuleChain.outerRule(setupMusicRootRule).around(composeTestRule)

  @Test
  fun musicPlayer_rendersSpotifyLayoutQueueSheetAndSleepTimer() {
    composeTestRule.waitUntil(timeoutMillis = 5_000L) {
      composeTestRule.onAllNodesWithTag("music_player_root").fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithTag("music_play_pause_button").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("music_queue_button").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("music_queue_sheet").assertIsDisplayed()
    composeTestRule.onNodeWithTag("music_queue_close_button").performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("music_sleep_timer_button").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("music_sleep_timer_dialog").assertIsDisplayed()
    composeTestRule.onNodeWithTag("music_sleep_chip_15").performClick()
    composeTestRule.waitForIdle()
  }
}

private fun stripJsStringLiterals(source: String): String {
  val out = StringBuilder(source.length)
  var i = 0
  val n = source.length
  while (i < n) {
    val ch = source[i]
    if (ch == '"' || ch == '\'') {
      val quote = ch
      out.append(quote).append(quote)
      i++
      while (i < n) {
        val c = source[i]
        if (c == '\\') {
          i += 2
          continue
        }
        if (c == quote) {
          i++
          break
        }
        if (c == '\n') {
          out.append('\n')
          i++
          break
        }
        i++
      }
      continue
    }
    out.append(ch)
    i++
  }
  return out.toString()
}
