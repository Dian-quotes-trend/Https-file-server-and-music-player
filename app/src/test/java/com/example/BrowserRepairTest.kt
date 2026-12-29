package com.example

import android.Manifest
import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Base64
import android.webkit.GeolocationPermissions
import android.webkit.PermissionRequest
import android.webkit.ValueCallback
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.lanfilebox.hub.BrowserAdBlocker
import com.example.lanfilebox.hub.BrowserDiagnostics
import com.example.lanfilebox.hub.BrowserDiagnosticsSnapshot
import com.example.lanfilebox.hub.BrowserDownloadManager
import com.example.lanfilebox.hub.BrowserDownloadStatus
import com.example.lanfilebox.hub.BrowserIntentOutcome
import com.example.lanfilebox.hub.BrowserPermissionCoordinator
import com.example.lanfilebox.hub.BrowserPreferences
import com.example.lanfilebox.hub.BrowserSiteCompatibilityPolicy
import com.example.lanfilebox.hub.BrowserUrlHelper
import com.example.lanfilebox.hub.BrowserUrlHelper.BrowserHandoffTarget
import com.example.lanfilebox.hub.BrowserUrlHelper.UrlResolution
import com.example.lanfilebox.hub.BrowserUrlHelper.WebIntentResolution
import com.example.lanfilebox.hub.WebPermissionOutcome
import com.example.ui.hub.BrowserDiagnosticsDialog
import com.example.ui.hub.BrowserSiteInfoDialog
import com.example.ui.theme.LanFileBoxTheme
import java.io.File
import java.net.ServerSocket
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BrowserRepairTest {

  @get:Rule val composeTestRule = createComposeRule()

  private lateinit var context: Context
  private lateinit var tempRoot: File

  private class FakePermissionRequest(
    private val originUri: Uri?,
    private val requestedResources: Array<String>,
  ) : PermissionRequest() {
    var deniedCount = 0
    var grantedResources: Array<String>? = null

    override fun getOrigin(): Uri? = originUri

    override fun getResources(): Array<String> = requestedResources

    override fun grant(resources: Array<out String>?) {
      grantedResources = resources?.map { it }?.toTypedArray()
    }

    override fun deny() {
      deniedCount += 1
    }
  }

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    tempRoot = File(context.cacheDir, "browser_repair_${System.nanoTime()}").apply { mkdirs() }
    BrowserDownloadManager.init(context)
    BrowserDownloadManager.clearFinished()
    BrowserAdBlocker.setEnabled(context, true)
    BrowserAdBlocker.resetCount()
    BrowserSiteCompatibilityPolicy.clearPrivateSessionAllowlist()
    BrowserSiteCompatibilityPolicy.clearAllPersistentAllowlist(context)
  }

  @After
  fun tearDown() {
    BrowserSiteCompatibilityPolicy.clearPrivateSessionAllowlist()
    BrowserSiteCompatibilityPolicy.clearAllPersistentAllowlist(context)
    BrowserDownloadManager.clearFinished()
    runCatching { tempRoot.deleteRecursively() }
  }

  @Test
  fun urlAndIntentResolutionMatrix_enforcesSchemeComponentLoopAndDeterministicFallbacks() {
    // Typed input blocks dangerous & market schemes while allowing http/https/search
    assertTrue(BrowserUrlHelper.resolveInput("javascript:alert(1)") is UrlResolution.Blocked)
    assertTrue(BrowserUrlHelper.resolveInput("file:///etc/passwd") is UrlResolution.Blocked)
    assertTrue(BrowserUrlHelper.resolveInput("content://media/external") is UrlResolution.Blocked)
    assertTrue(BrowserUrlHelper.resolveInput("data:text/html,<script>") is UrlResolution.Blocked)
    assertTrue(BrowserUrlHelper.resolveInput("blob:https://example.com/1") is UrlResolution.Blocked)
    assertTrue(BrowserUrlHelper.resolveInput("vbscript:msgbox(1)") is UrlResolution.Blocked)
    assertTrue(BrowserUrlHelper.resolveInput("market://details?id=com.example") is UrlResolution.Blocked)
    assertEquals(
      UrlResolution.Valid("https://www.instagram.com/"),
      BrowserUrlHelper.resolveInput("https://www.instagram.com/"),
    )

    // HTTP/HTTPS internal navigation stays internal
    assertEquals(
      WebIntentResolution.LoadFallback("https://www.instagram.com/accounts/login/"),
      BrowserUrlHelper.decideIntentNavigation(
        rawUrl = "https://www.instagram.com/accounts/login/",
        currentPageUrl = "https://www.instagram.com/",
        hostPackageName = context.packageName,
        hasUserGesture = false,
        isForMainFrame = true,
        isActivityResolvable = { false },
      ),
    )

    // Non-gesture auto deep-link is silently suppressed
    assertEquals(
      WebIntentResolution.SuppressSilently,
      BrowserUrlHelper.decideIntentNavigation(
        rawUrl = "instagram://user?username=meta",
        currentPageUrl = "https://www.instagram.com/meta/",
        hostPackageName = context.packageName,
        hasUserGesture = false,
        isForMainFrame = true,
        isActivityResolvable = { true },
      ),
    )

    // User gesture + unresolvable Meta deep-link triggers deterministic HTTPS web fallback when on different page
    val igFallback =
      BrowserUrlHelper.decideIntentNavigation(
        rawUrl = "instagram://user?username=meta",
        currentPageUrl = "https://duckduckgo.com/",
        hostPackageName = context.packageName,
        hasUserGesture = true,
        isForMainFrame = true,
        isActivityResolvable = { false },
      )
    assertEquals(WebIntentResolution.LoadFallback("https://www.instagram.com/meta/"), igFallback)

    // Market deep-link without Play Store installed resolves to deterministic Play Store HTTPS URL
    val marketFallback =
      BrowserUrlHelper.decideIntentNavigation(
        rawUrl = "market://details?id=com.instagram.android",
        currentPageUrl = "https://www.instagram.com/",
        hostPackageName = context.packageName,
        hasUserGesture = true,
        isForMainFrame = true,
        isActivityResolvable = { false },
      )
    assertEquals(
      WebIntentResolution.LoadFallback("https://play.google.com/store/apps/details?id=com.instagram.android"),
      marketFallback,
    )

    // Strips component/selector and blocks self-package target on intent://
    val sanitizedIntent =
      BrowserUrlHelper.parseWebIntentUrl(
        rawUrl =
          "intent://watch?v=123#Intent;scheme=https;package=com.google.android.youtube;" +
            "component=com.example.EvilActivity;end",
        hostPackageName = context.packageName,
        isActivityResolvable = { true },
      ) as WebIntentResolution.LaunchExternal
    assertNull(sanitizedIntent.intent.component)
    assertNull(sanitizedIntent.intent.selector)

    val selfTargetBlocked =
      BrowserUrlHelper.parseWebIntentUrl(
        rawUrl = "intent://open#Intent;scheme=myapp;package=${context.packageName};end",
        hostPackageName = context.packageName,
        isActivityResolvable = { true },
      )
    assertTrue(selfTargetBlocked is WebIntentResolution.Blocked)

    // Dangerous target scheme and dangerous browser_fallback_url are both rejected
    val dangerousFallback =
      BrowserUrlHelper.parseWebIntentUrl(
        rawUrl = "intent://open#Intent;scheme=javascript;S.browser_fallback_url=javascript%3Aalert(1);end",
        hostPackageName = context.packageName,
        isActivityResolvable = { true },
      )
    assertTrue(dangerousFallback is WebIntentResolution.Blocked)

    // Malformed intent:// and unknown scheme rejected
    assertTrue(
      BrowserUrlHelper.parseWebIntentUrl("intent://bad[unclosed", context.packageName) { false }
        is WebIntentResolution.Blocked,
    )
    assertTrue(
      BrowserUrlHelper.parseWebIntentUrl("evilcustomscheme://payload", context.packageName) { true }
        is WebIntentResolution.Blocked,
    )

    // Suffix spoof rejection on TikTok / same-site checks
    assertFalse(BrowserUrlHelper.isTikTokHost("https://tiktok.com.attacker.example/"))
    assertFalse(BrowserUrlHelper.isSameSiteHost("https://instagram.com/", "https://instagram.com.attacker.example/"))
  }

  @Test
  fun siteCompatibilityPolicy_isolatesRegistrableHostsAndPrivateAllowlists() {
    assertEquals("instagram.com", BrowserSiteCompatibilityPolicy.extractRegistrableHost("https://m.instagram.com/reel/1"))
    assertEquals("attacker.example", BrowserSiteCompatibilityPolicy.extractRegistrableHost("https://instagram.com.attacker.example/"))
    assertEquals("bbc.co.uk", BrowserSiteCompatibilityPolicy.extractRegistrableHost("https://www.bbc.co.uk/news"))

    assertTrue(BrowserSiteCompatibilityPolicy.hostMatchesException("https://www.instagram.com/accounts/login", "instagram.com"))
    assertTrue(BrowserSiteCompatibilityPolicy.hostMatchesException("https://m.instagram.com/", "instagram.com"))
    assertFalse(BrowserSiteCompatibilityPolicy.hostMatchesException("https://instagram.com.attacker.example/", "instagram.com"))
    assertFalse(BrowserSiteCompatibilityPolicy.hostMatchesException("https://fakeinstagram.com/", "instagram.com"))

    // Normal allowlist bypasses tracker on instagram.com only
    assertTrue(
      BrowserSiteCompatibilityPolicy.setAdBlockBypassed(
        context = context,
        pageUrl = "https://www.instagram.com/",
        allowSiteResources = true,
        isIncognito = false,
      ),
    )
    assertNull(
      BrowserAdBlocker.interceptIfBlocked(
        enabled = true,
        url = "https://connect.facebook.net/doubleclick.net/beacon.js",
        isMainFrame = false,
        pageOriginUrl = "https://m.instagram.com/",
        context = context,
        isIncognito = false,
      ),
    )
    assertNull(
      BrowserAdBlocker.interceptIfBlocked(
        enabled = true,
        url = "https://doubleclick.net/pixel",
        isMainFrame = false,
        pageOriginUrl = "https://www.instagram.com/",
        context = context,
        isIncognito = false,
      ),
    )
    // Attacker suffix domain or unrelated domain MUST still be blocked!
    assertNotNull(
      BrowserAdBlocker.interceptIfBlocked(
        enabled = true,
        url = "https://doubleclick.net/pixel",
        isMainFrame = false,
        pageOriginUrl = "https://instagram.com.attacker.example/",
        context = context,
        isIncognito = false,
      ),
    )
    assertNotNull(
      BrowserAdBlocker.interceptIfBlocked(
        enabled = true,
        url = "https://doubleclick.net/pixel",
        isMainFrame = false,
        pageOriginUrl = "https://example.org/",
        context = context,
        isIncognito = false,
      ),
    )

    // Private allowlist stays out of persistent prefs and clears when private session closes
    assertTrue(
      BrowserSiteCompatibilityPolicy.setAdBlockBypassed(
        context = context,
        pageUrl = "https://threads.net/",
        allowSiteResources = true,
        isIncognito = true,
      ),
    )
    assertTrue(BrowserSiteCompatibilityPolicy.isAdBlockBypassed(context, "https://threads.net/", isIncognito = true))
    assertFalse(BrowserSiteCompatibilityPolicy.isAdBlockBypassed(context, "https://threads.net/", isIncognito = false))
    BrowserSiteCompatibilityPolicy.clearPrivateSessionAllowlist()
    assertFalse(BrowserSiteCompatibilityPolicy.isAdBlockBypassed(context, "https://threads.net/", isIncognito = true))
  }

  @Test
  fun redactedDiagnostics_stripsQueriesCookiesAndBearerTokens() {
    val sanitizedUrl =
      BrowserDiagnostics.sanitizeUrlOriginAndPath(
        "https://www.instagram.com/accounts/login/?next=%2F&token=SECRET123#frag",
      )
    assertEquals("https://www.instagram.com/accounts/login/", sanitizedUrl)
    assertFalse(sanitizedUrl.contains("SECRET123"))
    assertFalse(sanitizedUrl.contains("frag"))

    val redactedMsg =
      BrowserDiagnostics.redactSensitiveText(
        "Auth failed for https://api.instagram.com/oauth?code=MY_AUTH_CODE Authorization: Bearer abcdef.12345 session_id=SESS999",
      )
    assertFalse(redactedMsg.contains("MY_AUTH_CODE"))
    assertFalse(redactedMsg.contains("abcdef.12345"))
    assertFalse(redactedMsg.contains("SESS999"))
    assertTrue(redactedMsg.contains("<redacted>"))

    var events = emptyList<com.example.lanfilebox.hub.BrowserConsoleEntry>()
    // INFO ignored when verbose is OFF
    events = BrowserDiagnostics.appendConsoleEntry(events, "LOG", "harmless debug", "https://www.instagram.com/?k=1", 10, verboseEnabled = false)
    assertTrue(events.isEmpty())
    // ERROR kept and redacted even when verbose is OFF
    events = BrowserDiagnostics.appendConsoleEntry(events, "ERROR", "Failed cookie=XYZ", "https://www.instagram.com/?k=1", 12, verboseEnabled = false)
    assertEquals(1, events.size)
    assertFalse(events[0].message.contains("XYZ"))
    assertEquals("https://www.instagram.com/", events[0].sourceHostPath)

    val report =
      BrowserDiagnostics.formatRedactedReport(
        BrowserDiagnosticsSnapshot(
          webViewPackage = "com.google.android.webview",
          webViewVersion = "134.0.0.1",
          currentOrigin = "https://www.instagram.com",
          navigationSequence = listOf("https://www.instagram.com/"),
          lastMainFrameHttpStatus = 200,
          lastIntentOutcome = BrowserIntentOutcome.INTERNAL_WEB,
          consoleEvents = events,
        ),
      )
    assertTrue(report.contains("https://www.instagram.com/"))
    assertFalse(report.contains("XYZ"))
  }

  @Test
  fun permissionCoordinator_enforcesOriginScopeConcurrencyIsolationAndCleanup() {
    val app = context.applicationContext as Application
    val shadowApp = Shadows.shadowOf(app)
    shadowApp.denyPermissions(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO, Manifest.permission.ACCESS_FINE_LOCATION)

    val coordinator = BrowserPermissionCoordinator()

    // 1. Insecure HTTP origin immediately denied
    val httpReq = FakePermissionRequest(Uri.parse("http://example.com"), arrayOf(PermissionRequest.RESOURCE_VIDEO_CAPTURE))
    val httpDecision = coordinator.onPermissionRequest(context, httpReq, tabId = "tab1", webViewGeneration = 1)
    assertEquals(WebPermissionOutcome.DENIED_INSECURE_ORIGIN, httpDecision.outcome)
    assertEquals(1, httpReq.deniedCount)
    assertNull(coordinator.pendingPermission)

    // 2. MIDI_SYSEX and unconsented PROTECTED_MEDIA_ID are NOT silently granted alongside camera/audio
    val mixedReq =
      FakePermissionRequest(
        Uri.parse("https://meet.example.com"),
        arrayOf(
          PermissionRequest.RESOURCE_MIDI_SYSEX,
          PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID,
        ),
      )
    val mixedDecision = coordinator.onPermissionRequest(context, mixedReq, tabId = "tab1", webViewGeneration = 1)
    assertEquals(WebPermissionOutcome.DENIED_UNSUPPORTED, mixedDecision.outcome)
    assertEquals(1, mixedReq.deniedCount)

    // 3. First HTTPS camera request enters pending state; competing second request does NOT overwrite it
    val camReq1 = FakePermissionRequest(Uri.parse("https://cam.example.com"), arrayOf(PermissionRequest.RESOURCE_VIDEO_CAPTURE))
    val d1 = coordinator.onPermissionRequest(context, camReq1, tabId = "tab1", webViewGeneration = 1)
    assertEquals(WebPermissionOutcome.REQUEST_ANDROID_PERMISSIONS, d1.outcome)
    assertEquals(1, coordinator.activePermissionCount())

    val camReq2 = FakePermissionRequest(Uri.parse("https://other.example.com"), arrayOf(PermissionRequest.RESOURCE_AUDIO_CAPTURE))
    val d2 = coordinator.onPermissionRequest(context, camReq2, tabId = "tab1", webViewGeneration = 1)
    assertEquals(WebPermissionOutcome.BUSY_DENIED_INCOMING, d2.outcome)
    assertEquals(1, camReq2.deniedCount)
    assertTrue(coordinator.pendingPermission?.request === camReq1)

    // 4. Stale tab/generation/origin prevents grant even if Android user taps Allow after navigating
    val wrongOriginResult =
      coordinator.completePendingPermission(
        context = context,
        grantResults = mapOf(Manifest.permission.CAMERA to true),
        currentTabId = "tab2",
        currentWebViewGeneration = 1,
        currentPageUrl = "https://cam.example.com",
      )
    assertFalse(wrongOriginResult)
    assertEquals(1, camReq1.deniedCount)
    assertNull(camReq1.grantedResources)

    // 5. Same tab, generation, and origin with MIDI/DRM mixed in grants ONLY video capture
    shadowApp.grantPermissions(Manifest.permission.CAMERA)
    val camWithExtraReq =
      FakePermissionRequest(
        Uri.parse("https://cam.example.com"),
        arrayOf(
          PermissionRequest.RESOURCE_VIDEO_CAPTURE,
          PermissionRequest.RESOURCE_MIDI_SYSEX,
          PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID,
        ),
      )
    val d3 = coordinator.onPermissionRequest(context, camWithExtraReq, tabId = "tab1", webViewGeneration = 2)
    assertEquals(WebPermissionOutcome.GRANT_IMMEDIATELY, d3.outcome)
    assertArrayEquals(arrayOf(PermissionRequest.RESOURCE_VIDEO_CAPTURE), camWithExtraReq.grantedResources)

    // 6. Origin navigation invalidates active pending request cleanly
    shadowApp.denyPermissions(Manifest.permission.CAMERA)
    val pendingBeforeNav = FakePermissionRequest(Uri.parse("https://a.example.com"), arrayOf(PermissionRequest.RESOURCE_VIDEO_CAPTURE))
    coordinator.onPermissionRequest(context, pendingBeforeNav, tabId = "tab1", webViewGeneration = 2)
    coordinator.onOriginNavigated("https://b.example.com/")
    assertEquals(1, pendingBeforeNav.deniedCount)
    assertEquals(0, coordinator.activePermissionCount())

    // 7. Single-shot file chooser protection
    var chooser1Values: Array<Uri>? = arrayOf(Uri.parse("content://sentinel"))
    var chooser1Calls = 0
    val cb1 = ValueCallback<Array<Uri>> { uris ->
      chooser1Calls += 1
      chooser1Values = uris
    }
    var chooser2Calls = 0
    val cb2 = ValueCallback<Array<Uri>> { chooser2Calls += 1 }
    assertTrue(coordinator.registerFileChooser(cb1))
    assertFalse(coordinator.registerFileChooser(cb2))
    assertEquals(1, chooser2Calls)
    coordinator.completeFileChooser(arrayOf(Uri.parse("content://picked/1")))
    assertEquals(1, chooser1Calls)
    assertEquals(1, chooser1Values?.size)
    // Second completion is a no-op
    coordinator.completeFileChooser(null)
    assertEquals(1, chooser1Calls)

    // 8. Geolocation HTTPS & Android permission check + single-slot prompt resolution
    var geoAllowed: Boolean? = null
    val geoCb = GeolocationPermissions.Callback { _, allow, _ -> geoAllowed = allow }
    assertFalse(coordinator.onGeolocationPrompt(context, "http://insecure.example.com", geoCb, "tab1", 2))
    assertEquals(false, geoAllowed)
    shadowApp.grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION)
    assertTrue(coordinator.onGeolocationPrompt(context, "https://maps.example.com", geoCb, "tab1", 2))
    coordinator.resolvePendingGeolocation(allow = true, currentTabId = "tab1", currentWebViewGeneration = 2)
    assertEquals(true, geoAllowed)
  }

  @Test
  fun downloadManager_forwardsHeadersStripsStateHandlesRedirectsExpiredLinksAndChunkedBlobs() {
    var capturedHeaders = ""
    val server = ServerSocket(0)
    val port = server.localPort
    val serverThread = Thread {
      runCatching {
        fun drainHeaders(sock: java.net.Socket): String {
          val reader = sock.getInputStream().bufferedReader()
          val sb = StringBuilder()
          while (true) {
            val line = reader.readLine() ?: break
            if (line.isEmpty()) break
            sb.appendLine(line)
          }
          return sb.toString()
        }
        // Connection 1: /start -> 302 redirect to /final.bin
        server.accept().use { sock ->
          capturedHeaders = drainHeaders(sock)
          val resp =
            "HTTP/1.1 302 Found\r\n" +
              "Location: http://127.0.0.1:$port/final.bin\r\n" +
              "Connection: close\r\n" +
              "Content-Length: 0\r\n\r\n"
          sock.getOutputStream().write(resp.toByteArray())
          sock.getOutputStream().flush()
        }
        // Connection 2: /final.bin -> 200 OK
        server.accept().use { sock ->
          drainHeaders(sock)
          val body = "hello-authenticated-download".toByteArray()
          val resp =
            "HTTP/1.1 200 OK\r\n" +
              "Content-Type: text/plain\r\n" +
              "Content-Disposition: attachment; filename=\"../../evil.txt\"\r\n" +
              "Connection: close\r\n" +
              "Content-Length: ${body.size}\r\n\r\n"
          sock.getOutputStream().write(resp.toByteArray())
          sock.getOutputStream().write(body)
          sock.getOutputStream().flush()
        }
        // Connection 3: /expired -> 403 Forbidden
        server.accept().use { sock ->
          drainHeaders(sock)
          val resp = "HTTP/1.1 403 Forbidden\r\nConnection: close\r\nContent-Length: 0\r\n\r\n"
          sock.getOutputStream().write(resp.toByteArray())
          sock.getOutputStream().flush()
        }
      }
    }
    serverThread.start()

    try {
      val item =
        BrowserDownloadManager.enqueueHttpDownload(
          url = "http://127.0.0.1:$port/start?token=SECRET_DL",
          rootDir = tempRoot,
          userAgent = "CustomTestAgent/1.0",
          cookieHeader = "sessionid=SUPER_SECRET_COOKIE",
          referer = "https://www.instagram.com/reel/123/",
        )
      // Redacted URL never exposes ?token=...
      assertFalse(item.redactedUrl.contains("SECRET_DL"))

      // Wait briefly for IO download completion
      val deadline = System.currentTimeMillis() + 5_000L
      var finalItem = item
      while (System.currentTimeMillis() < deadline) {
        finalItem = BrowserDownloadManager.downloads.value.first { it.id == item.id }
        if (finalItem.status != BrowserDownloadStatus.DOWNLOADING) break
        Thread.sleep(30)
      }
      assertEquals("Failed: ${finalItem.message}", BrowserDownloadStatus.COMPLETED, finalItem.status)
      assertEquals("hello-authenticated-download", finalItem.file?.readText())
      assertEquals("_._evil.txt", finalItem.file?.name)
      assertEquals(
        BrowserPreferences.resolveSafeDownloadsDir(tempRoot)!!.canonicalPath,
        finalItem.file?.parentFile?.canonicalPath,
      )
      assertTrue(capturedHeaders.contains("SUPER_SECRET_COOKIE"))
      assertTrue(capturedHeaders.contains("CustomTestAgent/1.0"))

      // Expired 403 download sets canRetry = false and retryDownload refuses to re-launch
      val expiredItem =
        BrowserDownloadManager.enqueueHttpDownload(
          url = "http://127.0.0.1:$port/expired?sig=deadbeef",
          rootDir = tempRoot,
        )
      val expDeadline = System.currentTimeMillis() + 5_000L
      var doneExpired = expiredItem
      while (System.currentTimeMillis() < expDeadline) {
        doneExpired = BrowserDownloadManager.downloads.value.first { it.id == expiredItem.id }
        if (doneExpired.status != BrowserDownloadStatus.DOWNLOADING) break
        Thread.sleep(30)
      }
      assertEquals(BrowserDownloadStatus.FAILED, doneExpired.status)
      assertFalse(doneExpired.canRetry)
      val countBeforeRetry = BrowserDownloadManager.downloads.value.size
      BrowserDownloadManager.retryDownload(doneExpired.id, tempRoot)
      assertEquals(countBeforeRetry, BrowserDownloadManager.downloads.value.size)
    } finally {
      runCatching { server.close() }
      serverThread.join(1500)
    }

    // Chunked blob lifecycle: success
    val (blobId, msg) =
      BrowserDownloadManager.beginChunkedBlobDownload(
        rootDir = tempRoot,
        mimeTypeHint = "text/plain",
        contentDisposition = "attachment; filename=\"chunked.txt\"",
        totalBytes = 10L,
      )
    assertNotNull(msg, blobId)
    assertTrue(BrowserDownloadManager.appendBlobChunkBase64(blobId!!, Base64.encodeToString("hello".toByteArray(), Base64.NO_WRAP)).isSuccess)
    assertTrue(BrowserDownloadManager.appendBlobChunkBase64(blobId, Base64.encodeToString("world".toByteArray(), Base64.NO_WRAP)).isSuccess)
    val blobRes = BrowserDownloadManager.finishChunkedBlobDownload(blobId)
    assertTrue(blobRes.ok)
    assertEquals("helloworld", blobRes.file?.readText())
    assertTrue(
      BrowserPreferences.resolveSafeDownloadsDir(tempRoot)!!
        .listFiles()
        .orEmpty()
        .none { it.name.startsWith(".part_blob_") },
    )

    // Chunked blob oversized rejection
    val (overId, _) =
      BrowserDownloadManager.beginChunkedBlobDownload(
        rootDir = tempRoot,
        totalBytes = BrowserDownloadManager.MAX_BLOB_DOWNLOAD_BYTES + 1L,
      )
    assertNull(overId)

    // Chunked blob cancellation deletes temp file
    val (cancelBlobId, _) =
      BrowserDownloadManager.beginChunkedBlobDownload(
        rootDir = tempRoot,
        totalBytes = 100L,
      )
    BrowserDownloadManager.appendBlobChunkBase64(cancelBlobId!!, Base64.encodeToString("abc".toByteArray(), Base64.NO_WRAP))
    BrowserDownloadManager.failChunkedBlobDownload(cancelBlobId, "Canceled by user", canceled = true)
    assertTrue(
      BrowserPreferences.resolveSafeDownloadsDir(tempRoot)!!
        .listFiles()
        .orEmpty()
        .none { it.name.startsWith(".part_blob_") },
    )

    // Chrome handoff intent safety
    assertTrue(
      BrowserUrlHelper.buildOpenInChromeIntent(context, "javascript:alert(1)") is BrowserHandoffTarget.Unavailable,
    )
    assertEquals(
      "https://www.instagram.com/meta/",
      (BrowserUrlHelper.resolveDeterministicWebFallback("instagram://user?username=meta", "https://duckduckgo.com/")),
    )
  }

  @Test
  fun siteInfoDialog_rendersSiteStatusSwitchAndChromeHandoff() {
    var toggledSiteResources = false
    var openedChrome = false
    var openedCustomTab = false

    composeTestRule.setContent {
      LanFileBoxTheme(darkTheme = true) {
        BrowserSiteInfoDialog(
          origin = "https://www.instagram.com",
          registrableHost = "instagram.com",
          isSecureHttps = true,
          desktopMode = false,
          incognitoEnabled = false,
          adBlockEnabled = true,
          allowSiteResources = false,
          cameraPermissionGranted = false,
          micPermissionGranted = false,
          locationPermissionGranted = false,
          onToggleAllowSiteResources = { toggledSiteResources = it },
          onToggleDesktopMode = {},
          onOpenInChrome = { openedChrome = true },
          onOpenInCustomTab = { openedCustomTab = true },
          onReloadSite = {},
          onCopyDiagnostics = {},
          onDismiss = {},
        )
      }
    }

    composeTestRule.onNodeWithTag("hub_browser_site_info_dialog").assertIsDisplayed()
    composeTestRule.onNodeWithText("instagram.com").assertIsDisplayed()
    composeTestRule.onNodeWithTag("hub_browser_site_allow_resources_switch").performScrollTo().assertIsOff()
    composeTestRule.onNodeWithTag("hub_browser_site_allow_resources_switch").performClick()
    composeTestRule.waitForIdle()
    assertTrue(toggledSiteResources)

    composeTestRule.onNodeWithTag("hub_browser_site_open_chrome").performScrollTo().performClick()
    composeTestRule.onNodeWithTag("hub_browser_site_open_custom_tab").performScrollTo().performClick()
    assertTrue(openedChrome)
    assertTrue(openedCustomTab)
  }

  @Test
  fun diagnosticsDialog_rendersRedactedReportAndVerboseSwitch() {
    var verboseToggled = false
    var copiedReport = ""

    composeTestRule.setContent {
      LanFileBoxTheme(darkTheme = true) {
        BrowserDiagnosticsDialog(
          snapshot =
            BrowserDiagnosticsSnapshot(
              webViewPackage = "com.google.android.webview",
              webViewVersion = "134.0.0.1",
              currentOrigin = "https://www.instagram.com",
              verboseCollectionEnabled = false,
            ),
          onToggleVerbose = { verboseToggled = it },
          onCopyReport = { copiedReport = it },
          onClearConsoleEvents = {},
          onDismiss = {},
        )
      }
    }

    composeTestRule.onNodeWithTag("hub_browser_diagnostics_dialog").assertIsDisplayed()
    composeTestRule.onNodeWithTag("hub_browser_diag_verbose_switch").assertIsOff()
    composeTestRule.onNodeWithTag("hub_browser_diag_verbose_switch").performClick()
    composeTestRule.onNodeWithTag("hub_browser_diag_copy_btn").performClick()
    composeTestRule.waitForIdle()
    assertTrue(verboseToggled)
    assertTrue(copiedReport.contains("WebView Provider: com.google.android.webview (134.0.0.1)"))
  }
}
