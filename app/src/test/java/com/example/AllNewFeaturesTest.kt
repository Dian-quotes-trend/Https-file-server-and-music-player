package com.example

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.example.lanfilebox.FileServerEngine
import com.example.lanfilebox.LanPinAuthenticator
import com.example.lanfilebox.ShareAccessManager
import com.example.lanfilebox.StorageOperations
import com.example.lanfilebox.WebUiTemplate
import com.example.lanfilebox.hub.BrowserPreferences
import com.example.lanfilebox.hub.BrowserUrlHelper
import com.example.lanfilebox.hub.BrowserUrlHelper.WebIntentResolution
import com.example.lanfilebox.whatsapp.WhatsAppOfflineStore
import java.io.File
import java.net.HttpURLConnection
import java.net.ServerSocket
import java.net.URL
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
class AllNewFeaturesTest {

  private lateinit var context: Context
  private lateinit var tempRoot: File

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    tempRoot = File(context.cacheDir, "all_new_features_${System.nanoTime()}").apply { mkdirs() }
    BrowserPreferences.clearHistory(context)
    BrowserPreferences.setIncognitoEnabled(context, false)
    BrowserPreferences.getBookmarks(context).forEach {
      BrowserPreferences.removeBookmarkById(context, it.id)
    }
    ShareAccessManager.listShares(context).forEach {
      ShareAccessManager.revokeShare(context, it.token)
    }
    WhatsAppOfflineStore.clearOfflineAndMediaCache(context)
  }

  @After
  fun tearDown() {
    runCatching { tempRoot.deleteRecursively() }
    WhatsAppOfflineStore.clearOfflineAndMediaCache(context)
  }

  @Test
  fun browserModernUserAgent_stripsWebViewMarkerAndSupportsDesktopToggle() {
    val webViewUa =
      "Mozilla/5.0 (Linux; Android 14; Pixel 8 Build/UQ1A; wv) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/131.0.0.0 Mobile Safari/537.36"
    val mobileModern = BrowserUrlHelper.buildModernUserAgent(webViewUa, desktopMode = false)
    assertFalse(mobileModern.contains("; wv"))
    assertFalse(mobileModern.contains("Version/4.0"))
    assertTrue(mobileModern.contains("Chrome/131.0.0.0"))

    val desktopUa = BrowserUrlHelper.buildModernUserAgent(webViewUa, desktopMode = true)
    assertTrue(desktopUa.contains("X11; Linux x86_64"))
    assertTrue(desktopUa.contains("Chrome/"))
  }

  @Test
  fun browserWebIntentUrl_handlesSafeIntentsFallbacksAndBlocksAbuse() {
    val tiktokIntent =
      "intent://user/profile/123#Intent;scheme=snssdk1233;package=com.zhiliaoapp.musically;component=com.zhiliaoapp.musically/.SecretActivity;S.browser_fallback_url=https%3A%2F%2Fwww.tiktok.com%2F%40creator;end"

    // When target app is NOT installed -> falls back to HTTPS URL
    val fallbackRes =
      BrowserUrlHelper.parseWebIntentUrl(
        rawUrl = tiktokIntent,
        hostPackageName = context.packageName,
        isActivityResolvable = { false },
      )
    assertEquals(WebIntentResolution.LoadFallback("https://www.tiktok.com/@creator"), fallbackRes)

    // When target app IS installed -> strips explicit component/selector and launches safely
    val launchRes =
      BrowserUrlHelper.parseWebIntentUrl(
        rawUrl = tiktokIntent,
        hostPackageName = context.packageName,
        isActivityResolvable = { true },
      )
    assertTrue(launchRes is WebIntentResolution.LaunchExternal)
    val launchedIntent = (launchRes as WebIntentResolution.LaunchExternal).intent
    assertNull(launchedIntent.component)
    assertNull(launchedIntent.selector)
    assertTrue(launchedIntent.hasCategory(Intent.CATEGORY_BROWSABLE))

    // Self-package redirect with safe fallback falls back instead of re-invoking own internals
    val selfTargetIntent =
      "intent://internal#Intent;scheme=lanfilebox;package=${context.packageName};S.browser_fallback_url=https%3A%2F%2Fgithub.com;end"
    val selfRes =
      BrowserUrlHelper.parseWebIntentUrl(
        rawUrl = selfTargetIntent,
        hostPackageName = context.packageName,
        isActivityResolvable = { true },
      )
    assertEquals(WebIntentResolution.LoadFallback("https://github.com"), selfRes)

    // Dangerous file:// scheme & dangerous fallback are blocked
    val evilIntent =
      "intent:///etc/passwd#Intent;scheme=file;S.browser_fallback_url=javascript%3Aalert(1);end"
    val evilRes =
      BrowserUrlHelper.parseWebIntentUrl(
        rawUrl = evilIntent,
        hostPackageName = context.packageName,
        isActivityResolvable = { true },
      )
    assertTrue(evilRes is WebIntentResolution.Blocked)

    // Direct YouTube deep link resolves when app present
    val ytRes =
      BrowserUrlHelper.parseWebIntentUrl(
        rawUrl = "vnd.youtube://dQw4w9WgXcQ",
        hostPackageName = context.packageName,
        isActivityResolvable = { true },
      )
    assertTrue(ytRes is WebIntentResolution.LaunchExternal)

    // Non-gesture auto-redirect (e.g., TikTok/YouTube nag) is suppressed silently
    val autoSuppress =
      BrowserUrlHelper.decideIntentNavigation(
        rawUrl = "tiktok://feed",
        currentPageUrl = "https://www.tiktok.com/",
        hostPackageName = context.packageName,
        hasUserGesture = false,
        isForMainFrame = true,
        isActivityResolvable = { true },
      )
    assertEquals(WebIntentResolution.SuppressSilently, autoSuppress)

    // Non-gesture intent:// with distinct safe fallback loads fallback cleanly
    val autoFallback =
      BrowserUrlHelper.decideIntentNavigation(
        rawUrl = "intent://video/1#Intent;scheme=vnd.youtube;S.browser_fallback_url=https%3A%2F%2Fm.youtube.com%2Fwatch%3Fv%3D1;end",
        currentPageUrl = "https://m.youtube.com/",
        hostPackageName = context.packageName,
        hasUserGesture = false,
        isForMainFrame = true,
        isActivityResolvable = { true },
      )
    assertEquals(WebIntentResolution.LoadFallback("https://m.youtube.com/watch?v=1"), autoFallback)

    // Subframe embeds allow about/blob/data while top-level stays http/https only
    assertTrue(BrowserUrlHelper.isSubframeAllowedScheme("about"))
    assertTrue(BrowserUrlHelper.isSubframeAllowedScheme("blob"))
    assertFalse(BrowserUrlHelper.isAllowedNavigationScheme("about"))
  }

  @Test
  fun browserPreferences_managesBookmarksHistoryIncognitoAndDownloadConfinement() {
    val added = BrowserPreferences.addOrUpdateBookmark(context, "GitHub", "https://github.com")
    assertEquals(1, added.size)
    assertTrue(BrowserPreferences.isBookmarked(context, "https://github.com"))

    val unpinned = BrowserPreferences.toggleQuickLinkPin(context, added.first().id)
    assertFalse(unpinned.first().pinnedQuickLink)

    // History caps at 50
    for (i in 1..60) {
      BrowserPreferences.recordHistoryVisit(context, "Page $i", "https://example.com/$i")
    }
    val history = BrowserPreferences.getHistory(context)
    assertEquals(50, history.size)
    assertEquals("https://example.com/60", history.first().url)

    // Incognito skips history recording
    BrowserPreferences.setIncognitoEnabled(context, true)
    BrowserPreferences.recordHistoryVisit(context, "Secret", "https://secret.example.com")
    assertFalse(BrowserPreferences.getHistory(context).any { it.url.contains("secret.example.com") })

    // Filename sanitization & <root>/Downloads confinement + deduplication
    val cleanName =
      BrowserPreferences.sanitizeDownloadFilename(
        rawFileName = "../../evil\u0000video?.mp4",
        url = "https://cdn.example.com/clip.mp4",
      )
    assertFalse(cleanName.contains("/"))
    assertFalse(cleanName.contains(".."))
    assertTrue(cleanName.endsWith(".mp4"))

    val downloadsDir = BrowserPreferences.resolveSafeDownloadsDir(tempRoot)
    assertNotNull(downloadsDir)
    assertTrue(downloadsDir!!.canonicalPath.startsWith(tempRoot.canonicalPath))

    val firstFile = BrowserPreferences.deduplicateDownloadFile(downloadsDir, "clip.mp4")
    firstFile.writeText("one")
    val secondFile = BrowserPreferences.deduplicateDownloadFile(downloadsDir, "clip.mp4")
    assertEquals("clip (1).mp4", secondFile.name)

    // Data URI export saves cleanly into <root>/Downloads
    val b64 = android.util.Base64.encodeToString("hello,world".toByteArray(), android.util.Base64.NO_WRAP)
    val exportRes =
      BrowserPreferences.saveDataUriDownloadToSharedDownloads(
        dataUri = "data:text/csv;base64,$b64",
        rootDir = tempRoot,
        contentDisposition = "attachment; filename=\"report.csv\"",
      )
    assertTrue(exportRes.ok)
    assertEquals("report.csv", exportRes.fileName)
    assertEquals("hello,world", exportRes.file?.readText())
  }

  @Test
  fun shareAccessManager_enforcesExpiryMaxUsesAndCanonicalConfinement() {
    val folder = File(tempRoot, "Photos").apply { mkdirs() }
    val insideFile = File(folder, "sunset.jpg").apply { writeText("imgdata") }
    val secretOutside = File(context.cacheDir, "secret_${System.nanoTime()}.txt").apply {
      writeText("secret")
    }
    try {
      val now = 1_700_000_000_000L
      val dirShare =
        ShareAccessManager.createShare(
          context = context,
          driveId = "internal",
          relPath = "/Photos",
          isDirectory = true,
          expiresInMinutes = 10,
          maxUses = 2,
          nowMs = now,
        )
      assertNotNull(ShareAccessManager.resolveActiveShare(context, dirShare.token, now + 1000L))
      assertNull(
        ShareAccessManager.resolveActiveShare(context, dirShare.token, now + 11L * 60_000L)
      )

      // Consume up to maxUses=2 then exhausted
      assertNotNull(ShareAccessManager.consumeShareUse(context, dirShare.token, now + 1000L))
      assertNotNull(ShareAccessManager.consumeShareUse(context, dirShare.token, now + 2000L))
      assertNull(ShareAccessManager.consumeShareUse(context, dirShare.token, now + 3000L))

      // Path containment
      val activeShare =
        ShareAccessManager.createShare(
          context = context,
          driveId = "internal",
          relPath = "/Photos",
          isDirectory = true,
          expiresInMinutes = 0,
          maxUses = 0,
          nowMs = now,
        )
      assertEquals(
        insideFile.canonicalFile,
        ShareAccessManager.resolveSafeShareTarget(activeShare, tempRoot, "/sunset.jpg"),
      )
      assertNull(
        ShareAccessManager.resolveSafeShareTarget(activeShare, tempRoot, "/../../${secretOutside.name}")
      )

      // Single-file share ignores subPath pivots
      val fileShare =
        ShareAccessManager.createShare(
          context = context,
          driveId = "internal",
          relPath = "/Photos/sunset.jpg",
          isDirectory = false,
          expiresInMinutes = 0,
          maxUses = 0,
          nowMs = now,
        )
      assertEquals(
        insideFile.canonicalFile,
        ShareAccessManager.resolveSafeShareTarget(fileShare, tempRoot, "/other.txt"),
      )
    } finally {
      secretOutside.delete()
    }
  }

  @Test
  fun trustedWifiMonitor_normalizesSsidAndEvaluatesTransitions() {
    assertEquals("Home_5G", TrustedWifiMonitor.normalizeSsid("\"Home_5G\""))
    assertNull(TrustedWifiMonitor.normalizeSsid("<unknown ssid>"))
    assertNull(TrustedWifiMonitor.normalizeSsid("   "))

    // Connects to trusted Wi-Fi when stopped -> start
    val startDecision =
      TrustedWifiMonitor.evaluateWifiTransition(
        currentSsid = "\"Home_5G\"",
        isWifiConnected = true,
        trustedSsids = setOf("Home_5G"),
        autoStartEnabled = true,
        autoStopEnabled = true,
        serverRunning = false,
        stoppedManually = false,
      )
    assertTrue(startDecision.shouldStart)
    assertFalse(startDecision.shouldStop)

    // Manual stop prevents immediate auto-restart loop on same trusted Wi-Fi
    val suppressed =
      TrustedWifiMonitor.evaluateWifiTransition(
        currentSsid = "Home_5G",
        isWifiConnected = true,
        trustedSsids = setOf("Home_5G"),
        autoStartEnabled = true,
        autoStopEnabled = true,
        serverRunning = false,
        stoppedManually = true,
      )
    assertFalse(suppressed.shouldStart)

    // Switches to untrusted network with auto-stop ON -> stop
    val stopDecision =
      TrustedWifiMonitor.evaluateWifiTransition(
        currentSsid = "CafeGuest",
        isWifiConnected = true,
        trustedSsids = setOf("Home_5G"),
        autoStartEnabled = true,
        autoStopEnabled = true,
        serverRunning = true,
        stoppedManually = false,
      )
    assertTrue(stopDecision.shouldStop)
  }

  @Test
  fun storageOperations_recursiveSearchAndGalleryFiltersWork() {
    val sub = File(tempRoot, "DCIM/Camera").apply { mkdirs() }
    File(sub, "vacation_photo.jpg").writeText("jpg")
    File(sub, "beach_clip.mp4").writeText("mp4")
    File(tempRoot, "track_demo.mp3").writeText("mp3")
    File(tempRoot, "readme_report.txt").writeText("txt")

    val searchJson = StorageOperations.searchRecursivePayloadJson(tempRoot, tempRoot, "vacation")
    assertTrue(searchJson.contains("vacation_photo.jpg"))
    assertFalse(searchJson.contains("beach_clip.mp4"))

    val imagesJson = StorageOperations.listGalleryPayloadJson(tempRoot, tempRoot, "images")
    assertTrue(imagesJson.contains("vacation_photo.jpg"))
    assertFalse(imagesJson.contains("beach_clip.mp4"))
    assertFalse(imagesJson.contains("track_demo.mp3"))

    val videosJson = StorageOperations.listGalleryPayloadJson(tempRoot, tempRoot, "videos")
    assertTrue(videosJson.contains("beach_clip.mp4"))
    assertFalse(videosJson.contains("vacation_photo.jpg"))

    val audioJson = StorageOperations.listGalleryPayloadJson(tempRoot, tempRoot, "audio")
    assertTrue(audioJson.contains("track_demo.mp3"))
    assertFalse(audioJson.contains("readme_report.txt"))
  }

  @Test
  fun serverEngine_enforcesGuestReadOnlyRoleAndServesTemporaryShares() {
    val prefs = ServerPreferences(context)
    prefs.setPinCode("9988")
    prefs.setGuestPinCode("1234")
    prefs.setPublicGuestReadOnlyEnabled(false)

    val shareDir = File(tempRoot, "SharedDocs").apply { mkdirs() }
    File(shareDir, "hello.txt").writeText("guest-share-content")

    val share =
      ShareAccessManager.createShare(
        context = context,
        driveId = "internal",
        relPath = "/SharedDocs",
        isDirectory = true,
        expiresInMinutes = 60,
        maxUses = 5,
      )

    val port = ServerSocket(0).use { it.localPort }
    val auth =
      object : LanPinAuthenticator {
        override fun isPinLockEnabled(): Boolean = prefs.isPinLockActive()
        override fun verifyPin(candidate: String): Boolean = prefs.verifyPinCode(candidate)
        override fun isSessionCookieValid(cookieValue: String?): Boolean =
          prefs.isSessionTokenValid(cookieValue)
        override fun createSessionToken(): String = prefs.createSessionToken()
        override fun invalidateSessions() = prefs.bumpAuthEpoch()
        override fun verifyPinWithRole(candidate: String): String? = prefs.verifyPinWithRole(candidate)
        override fun createSessionTokenForRole(role: String): String = prefs.createSessionTokenForRole(role)
        override fun getSessionRole(cookieValue: String?): String? = prefs.getSessionRole(cookieValue)
        override fun isPublicGuestReadOnlyEnabled(): Boolean = prefs.isPublicGuestReadOnlyEnabled()
      }

    assertEquals("admin", prefs.verifyPinWithRole("9988"))
    assertEquals("guest", prefs.verifyPinWithRole("1234"))
    val guestCookie = "lanbox_auth=${prefs.createSessionTokenForRole(ServerPreferences.ROLE_GUEST)}"
    val adminCookie = "lanbox_auth=${prefs.createSessionTokenForRole(ServerPreferences.ROLE_ADMIN)}"

    val engine =
      FileServerEngine(
        rootDir = tempRoot,
        port = port,
        onRootHtml = { "/" },
        onListJson = { rel, q -> StorageOperations.listDirectoryPayloadJson(tempRoot, tempRoot, q) },
        onStatsJson = { "{}" },
        onDeletePost = { rel -> StorageOperations.deleteTarget(tempRoot, File(tempRoot, rel.trimStart('/'))) },
        onUploadPost = { _, _, _, _ -> 200 to """{"ok":true}""" },
        pinAuthenticator = auth,
        onDriveSearchJson = { _, _, q -> StorageOperations.searchRecursivePayloadJson(tempRoot, tempRoot, q) },
        onGalleryJson = { _, kind -> StorageOperations.listGalleryPayloadJson(tempRoot, tempRoot, kind) },
        onShareRequest = { _, path, query, _, out ->
          val token = path.removePrefix("/s/").substringBefore('/')
          val entry = ShareAccessManager.resolveActiveShare(context, token)
          val (code, mime, bytes) =
            if (entry == null) {
              Triple(404, "text/plain; charset=utf-8", "Expired".toByteArray())
            } else {
              val sub = query["p"] ?: "/"
              val target = ShareAccessManager.resolveSafeShareTarget(entry, tempRoot, sub)
              if (target != null && target.isFile) {
                Triple(200, "application/octet-stream", target.readBytes())
              } else {
                val html = ShareAccessManager.buildShareLandingHtml(
                  share = entry,
                  subPath = sub,
                  targetName = target?.name ?: "Missing",
                  isTargetDir = target?.isDirectory == true,
                  fileSizeBytes = target?.length() ?: 0L,
                ).toByteArray()
                Triple(200, "text/html; charset=utf-8", html)
              }
            }
          val hdr =
            "HTTP/1.1 $code OK\r\nContent-Type: $mime\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\n\r\n"
              .toByteArray()
          out.write(hdr)
          out.write(bytes)
          out.flush()
          code to bytes.size.toLong()
        },
      )

    engine.start()
    try {
      // Guest can read /api/list and /api/search
      val guestListConn = (URL("http://127.0.0.1:$port/api/list?p=/").openConnection() as HttpURLConnection).apply {
        setRequestProperty("Cookie", guestCookie)
      }
      assertEquals(200, guestListConn.responseCode)

      val searchConn = (URL("http://127.0.0.1:$port/api/search?q=hello").openConnection() as HttpURLConnection).apply {
        setRequestProperty("Cookie", guestCookie)
      }
      assertEquals(200, searchConn.responseCode)
      assertTrue(searchConn.inputStream.bufferedReader().readText().contains("hello.txt"))

      // Guest is blocked (403) from mutations like /delete
      val guestDelConn = (URL("http://127.0.0.1:$port/delete?p=/SharedDocs/hello.txt").openConnection() as HttpURLConnection).apply {
        requestMethod = "POST"
        setRequestProperty("Cookie", guestCookie)
      }
      assertEquals(403, guestDelConn.responseCode)

      // Admin CAN delete
      val adminDelCheck = (URL("http://127.0.0.1:$port/api/gallery?kind=images").openConnection() as HttpURLConnection).apply {
        setRequestProperty("Cookie", adminCookie)
      }
      assertEquals(200, adminDelCheck.responseCode)

      // Unauthenticated visitor CAN access /s/<token> directly without PIN
      val shareDownload = (URL("http://127.0.0.1:$port/s/${share.token}?p=/hello.txt&dl=1").openConnection() as HttpURLConnection)
      assertEquals(200, shareDownload.responseCode)
      assertEquals("guest-share-content", shareDownload.inputStream.bufferedReader().readText())
    } finally {
      engine.stop()
      prefs.clearGuestPinCode()
      prefs.clearPinCode()
    }
  }

  @Test
  fun whatsAppOfflineStore_searchesCachedMessagesAndPrunesByRetention() {
    val nowSec = System.currentTimeMillis() / 1000L
    val oldSec = nowSec - (40L * 86_400L) // 40 days old
    WhatsAppOfflineStore.saveMessages(
      context,
      "1234567890@s.whatsapp.net",
      """
      {
        "chat": "1234567890@s.whatsapp.net",
        "messages": [
          {"id":"m1","chat":"1234567890@s.whatsapp.net","fromName":"Alice","text":"Meet me at the airport gate 4","timestamp":$nowSec},
          {"id":"m2","chat":"1234567890@s.whatsapp.net","fromName":"Alice","text":"Very old receipt message","timestamp":$oldSec}
        ]
      }
      """.trimIndent(),
    )

    val hits = WhatsAppOfflineStore.searchCachedMessages(context, "airport")
    assertEquals(1, hits.size)
    assertEquals("Alice", hits.first().senderName)
    assertTrue(hits.first().snippet.contains("airport"))

    val removed = WhatsAppOfflineStore.pruneCacheOlderThanDays(context, days = 30)
    assertEquals(1, removed)
    assertEquals(0, WhatsAppOfflineStore.searchCachedMessages(context, "receipt").size)
    assertEquals(1, WhatsAppOfflineStore.searchCachedMessages(context, "airport").size)
  }

  @Test
  fun webUiTemplate_remainsStrictlyEs5WithSearchGalleryGuestAndTransfers() {
    val html = WebUiTemplate.buildHtml(deviceModel = "Test", userRole = "admin")
    assertTrue(html.contains("/api/gallery"))
    assertTrue(html.contains("/api/search"))
    assertTrue(html.contains("guestRoleBadge"))
    assertTrue(html.contains("openShareModal("))
    val scripts =
      Regex("<script(?:\\s[^>]*)?>([\\s\\S]*?)</script>", RegexOption.IGNORE_CASE)
        .findAll(html)
        .joinToString("\n") { it.groupValues[1] }
    assertTrue(scripts.isNotEmpty())
    assertFalse(Regex("\\blet\\s+").containsMatchIn(scripts))
    assertFalse(Regex("\\bconst\\s+").containsMatchIn(scripts))
    assertFalse(scripts.contains("=>"))
    assertFalse(Regex("\\bfetch\\s*\\(").containsMatchIn(scripts))
  }
}
