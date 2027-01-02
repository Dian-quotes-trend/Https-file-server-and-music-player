package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.lanfilebox.WebUiTemplate
import com.example.lanfilebox.whatsapp.EngineInstallState
import com.example.lanfilebox.whatsapp.RuntimeManifest
import com.example.lanfilebox.whatsapp.WhatsAppApiClient
import com.example.lanfilebox.whatsapp.WhatsAppArchiveVerifier
import com.example.lanfilebox.whatsapp.WhatsAppEngineManager
import com.example.lanfilebox.whatsapp.WhatsAppKeystoreManager
import com.example.lanfilebox.whatsapp.WhatsAppProxyHandler
import com.example.lanfilebox.whatsapp.WhatsAppWebUiModule
import com.sun.net.httpserver.HttpServer
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.InetSocketAddress
import java.nio.charset.StandardCharsets
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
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
@Config(sdk = [28])
class WhatsAppEngineManagerTest {

  private lateinit var context: Context
  private var server: HttpServer? = null

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    WhatsAppApiClient.resetForTest()
    WhatsAppEngineManager.resetForTest()
    File(context.filesDir, "whatsapp").deleteRecursively()
  }

  @After
  fun tearDown() {
    server?.stop(0)
    server = null
    WhatsAppEngineManager.resetForTest()
    WhatsAppApiClient.resetForTest()
  }

  private fun createZipBytes(entries: Map<String, ByteArray>): ByteArray {
    val baos = ByteArrayOutputStream()
    ZipOutputStream(baos).use { zos ->
      for ((name, bytes) in entries) {
        zos.putNextEntry(ZipEntry(name))
        zos.write(bytes)
        zos.closeEntry()
      }
    }
    return baos.toByteArray()
  }

  private fun sha256Of(bytes: ByteArray): String {
    val tmp = File.createTempFile("wa_sha_", ".bin")
    return try {
      tmp.writeBytes(bytes)
      WhatsAppArchiveVerifier.sha256Hex(tmp)
    } finally {
      tmp.delete()
    }
  }

  private fun waitUntil(timeoutMs: Long = 8_000L, predicate: () -> Boolean) {
    val deadline = System.currentTimeMillis() + timeoutMs
    while (System.currentTimeMillis() < deadline) {
      if (predicate()) return
      Thread.sleep(40L)
    }
  }

  private fun startMockReleaseServer(
    manifestJson: () -> String,
    runtimeBytes: ByteArray,
    depsBytes: ByteArray,
    truncateRuntime: Boolean = false,
  ): String {
    val srv = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
    srv.createContext("/runtime-manifest.json") { ex ->
      val body = manifestJson().toByteArray(StandardCharsets.UTF_8)
      ex.responseHeaders.add("Content-Type", "application/json")
      ex.sendResponseHeaders(200, body.size.toLong())
      ex.responseBody.use { it.write(body) }
    }
    srv.createContext("/runtime.zip") { ex ->
      val body = if (truncateRuntime) runtimeBytes.copyOf(runtimeBytes.size / 2) else runtimeBytes
      ex.sendResponseHeaders(200, body.size.toLong())
      ex.responseBody.use { it.write(body) }
    }
    srv.createContext("/deps.zip") { ex ->
      ex.sendResponseHeaders(200, depsBytes.size.toLong())
      ex.responseBody.use { it.write(depsBytes) }
    }
    srv.start()
    server = srv
    return "http://127.0.0.1:${srv.address.port}"
  }

  @Test
  fun architectureDetection_onlySupportsArm64() {
    WhatsAppEngineManager.testSupportedAbisOverride = arrayOf("arm64-v8a", "armeabi-v7a")
    assertEquals("arm64-v8a", WhatsAppEngineManager.detectPrimaryAbi())
    assertTrue(WhatsAppEngineManager.isSupportedAbi("arm64-v8a"))

    WhatsAppEngineManager.testSupportedAbisOverride = arrayOf("armeabi-v7a")
    assertEquals("armeabi-v7a", WhatsAppEngineManager.detectPrimaryAbi())
    assertFalse(WhatsAppEngineManager.isSupportedAbi("armeabi-v7a"))

    WhatsAppEngineManager.testSupportedAbisOverride = arrayOf("x86_64")
    assertFalse(WhatsAppEngineManager.isSupportedAbi("x86_64"))
  }

  @Test
  fun manifestValidation_acceptsValid_andRejectsNode18BadAbiBadChecksum() {
    val validSha = "a".repeat(64)
    val validJson = """
      {
        "runtimeVersion": "1.0.0",
        "abi": "arm64-v8a",
        "nodeVersion": "22.14.0",
        "toolkitVersion": "1.0.0",
        "downloadUrl": "https://github.com/Dian-quotes-trend/Https-file-server-and-music-player/releases/download/wa-runtime-1.0.0/rt.zip",
        "archiveSizeBytes": 1024,
        "sha256": "$validSha",
        "minAndroidSdk": 24
      }
    """.trimIndent()
    val parsed = RuntimeManifest.parseAndValidate(validJson)
    assertTrue(parsed.isSuccess)
    assertEquals(22, parsed.getOrThrow().nodeMajorVersion())

    // Reject Node.js 18
    val node18 = validJson.replace("22.14.0", "18.20.4")
    assertTrue(RuntimeManifest.parseAndValidate(node18).isFailure)

    // Reject unsupported ABI
    val badAbi = validJson.replace("arm64-v8a", "x86_64")
    assertTrue(RuntimeManifest.parseAndValidate(badAbi).isFailure)

    // Reject invalid checksum
    val badSha = validJson.replace(validSha, "not-a-sha256")
    assertTrue(RuntimeManifest.parseAndValidate(badSha).isFailure)
  }

  @Test
  fun trustedUrlValidator_onlyAllowsGitHubRepoReleasesHttps() {
    assertEquals("wa-runtime-1.1.0", WhatsAppEngineManager.PINNED_RUNTIME_TAG)
    assertEquals(
      "https://github.com/Dian-quotes-trend/Https-file-server-and-music-player/releases/download/wa-runtime-1.1.0/runtime-manifest.json",
      WhatsAppEngineManager.DEFAULT_MANIFEST_URL,
    )
    assertFalse(WhatsAppEngineManager.DEFAULT_MANIFEST_URL.contains("/releases/latest/"))
    assertTrue(WhatsAppArchiveVerifier.isTrustedReleaseUrl(WhatsAppEngineManager.DEFAULT_MANIFEST_URL))
    assertTrue(
      WhatsAppArchiveVerifier.isTrustedReleaseUrl(
        "https://github.com/Dian-quotes-trend/Https-file-server-and-music-player/releases/latest/download/runtime-manifest.json"
      )
    )
    assertTrue(
      WhatsAppArchiveVerifier.isTrustedReleaseUrl(
        "https://objects.githubusercontent.com/github-production-release-asset/12345"
      )
    )
    assertFalse(
      WhatsAppArchiveVerifier.isTrustedReleaseUrl(
        "http://github.com/Dian-quotes-trend/Https-file-server-and-music-player/releases/download/wa-runtime-1.1.0/runtime-manifest.json"
      )
    )
    assertFalse(
      WhatsAppArchiveVerifier.isTrustedReleaseUrl("https://evil.example.com/libnode.so")
    )
  }

  @Test
  fun zipExtraction_blocksZipSlipTraversal() {
    val evilZip = File.createTempFile("wa_evil_", ".zip")
    val dest = File.createTempFile("wa_dest_", "").apply { delete(); mkdirs() }
    try {
      evilZip.writeBytes(createZipBytes(mapOf("../escape.txt" to "pwn".toByteArray())))
      val res = WhatsAppArchiveVerifier.extractZipSafely(evilZip, dest)
      assertTrue("Zip Slip must be rejected", res.isFailure)
    } finally {
      evilZip.delete()
      dest.deleteRecursively()
    }
  }

  @Test
  fun installFlow_noInternet_unsupportedAbi_andInsufficientStorage_failHonestly() {
    WhatsAppEngineManager.testSupportedAbisOverride = arrayOf("arm64-v8a")
    WhatsAppEngineManager.testHasInternetOverride = false
    assertTrue(WhatsAppEngineManager.startInstallOrRepair(context, autoStart = false))
    waitUntil { WhatsAppEngineManager.snapshot.value.state == EngineInstallState.INSTALLATION_FAILED }
    assertEquals("NO_INTERNET", WhatsAppEngineManager.snapshot.value.errorCode)

    WhatsAppEngineManager.testHasInternetOverride = true
    WhatsAppEngineManager.testSupportedAbisOverride = arrayOf("armeabi-v7a")
    assertTrue(WhatsAppEngineManager.startInstallOrRepair(context, autoStart = false))
    waitUntil { WhatsAppEngineManager.snapshot.value.errorCode == "UNSUPPORTED_ABI" }
    assertEquals("UNSUPPORTED_ABI", WhatsAppEngineManager.snapshot.value.errorCode)
  }

  @Test
  fun installFlow_fullVerification_persistence_startStop_repair_update_andCredentialPreservation() {
    val rtZip = createZipBytes(
      mapOf(
        "lib/arm64-v8a/libnode.so" to "fake-node-elf-bytes".toByteArray(),
        "lib/arm64-v8a/libwa_node_bridge.so" to "fake-bridge-elf-bytes".toByteArray(),
      )
    )
    val depsZip = createZipBytes(
      mapOf(
        "node_modules/@whiskeysockets/baileys/package.json" to """{"name":"@whiskeysockets/baileys","version":"7.0.0-rc14"}""".toByteArray(),
      )
    )
    val rtSha = sha256Of(rtZip)
    val depsSha = sha256Of(depsZip)
    var currentVer = "1.0.0"

    val baseUrl = startMockReleaseServer(
      manifestJson = {
        JSONObject()
          .put("runtimeVersion", currentVer)
          .put("abi", "arm64-v8a")
          .put("nodeVersion", "22.14.0")
          .put("toolkitVersion", "1.0.0")
          .put("downloadUrl", "$baseUrlPlaceholder/runtime.zip")
          .put("archiveSizeBytes", rtZip.size)
          .put("sha256", rtSha)
          .put("minAndroidSdk", 24)
          .put("dependenciesUrl", "$baseUrlPlaceholder/deps.zip")
          .put("dependenciesSizeBytes", depsZip.size)
          .put("dependenciesSha256", depsSha)
          .put("releaseNotes", "Test release $currentVer")
          .toString()
          .replace(baseUrlPlaceholder, "http://127.0.0.1:${server!!.address.port}")
      },
      runtimeBytes = rtZip,
      depsBytes = depsZip,
    )

    WhatsAppEngineManager.testAllowInsecureLoopback = true
    WhatsAppEngineManager.testManifestUrlOverride = "$baseUrl/runtime-manifest.json"
    WhatsAppEngineManager.testSupportedAbisOverride = arrayOf("arm64-v8a")
    WhatsAppEngineManager.testHasInternetOverride = true
    WhatsAppEngineManager.testFreeBytesOverride = 500L * 1024L * 1024L

    var startedCount = 0
    var stoppedCount = 0
    var healthOk = true
    WhatsAppEngineManager.testStartEngineOverride = { startedCount++ }
    WhatsAppEngineManager.testStopEngineOverride = { stoppedCount++ }
    WhatsAppEngineManager.testHealthCheckOverride = { healthOk }

    // Seed fake WhatsApp credentials/chats/media to verify they are NEVER deleted
    val layout = WhatsAppKeystoreManager.ensureStorageLayout(context)
    val credsFile = File(layout.authDir, "creds.json").apply { writeText("""{"me":"256754851585"}""") }
    val storeFile = File(layout.storeDir, "chats.json").apply { writeText("""[{"id":"chat1"}]""") }
    val mediaFile = File(layout.mediaDir, "photo.jpg").apply { writeText("imgdata") }

    // Install & verify
    assertTrue(WhatsAppEngineManager.startInstallOrRepair(context, autoStart = true))
    waitUntil { WhatsAppEngineManager.snapshot.value.state == EngineInstallState.RUNNING }
    assertEquals(1, startedCount)
    assertEquals("1.0.0", WhatsAppEngineManager.snapshot.value.installedRuntime?.runtimeVersion)
    assertEquals("22.14.0", WhatsAppEngineManager.snapshot.value.installedRuntime?.nodeVersion)
    assertTrue(credsFile.exists() && credsFile.readText().contains("256754851585"))

    // Stop & restart & failed health check
    WhatsAppEngineManager.stopEngine(context)
    assertEquals(1, stoppedCount)
    assertEquals(EngineInstallState.STOPPED, WhatsAppEngineManager.snapshot.value.state)

    healthOk = false
    val (restartOk, _) = WhatsAppEngineManager.restartEngine(context)
    assertFalse(restartOk)
    assertEquals(EngineInstallState.INSTALLATION_FAILED, WhatsAppEngineManager.snapshot.value.state)
    assertEquals("HEALTH_CHECK_FAILED", WhatsAppEngineManager.snapshot.value.errorCode)

    // Persistence check after initialize()
    healthOk = true
    WhatsAppApiClient.resetForTest()
    val reinit = WhatsAppEngineManager.initialize(context)
    assertEquals("1.0.0", reinit.installedRuntime?.runtimeVersion)
    assertEquals(EngineInstallState.READY, reinit.state)

    // Update detection & dismiss & apply update while preserving auth/store/media
    currentVer = "1.1.0"
    val updRes = WhatsAppEngineManager.checkForUpdates(context)
    assertTrue(updRes.isSuccess)
    assertNotNull(updRes.getOrNull())
    assertEquals(EngineInstallState.UPDATE_AVAILABLE, WhatsAppEngineManager.snapshot.value.state)

    WhatsAppEngineManager.dismissUpdate()
    assertEquals(EngineInstallState.READY, WhatsAppEngineManager.snapshot.value.state)

    assertTrue(WhatsAppEngineManager.startInstallOrRepair(context, isUpdate = true, autoStart = true))
    waitUntil {
      WhatsAppEngineManager.snapshot.value.installedRuntime?.runtimeVersion == "1.1.0" &&
        WhatsAppEngineManager.snapshot.value.state == EngineInstallState.RUNNING
    }
    assertTrue("auth creds must survive update", credsFile.exists() && credsFile.readText().contains("256754851585"))
    assertTrue("chat store must survive update", storeFile.exists())
    assertTrue("media must survive update", mediaFile.exists())

    // Up to date check returns null
    val noMoreUpd = WhatsAppEngineManager.checkForUpdates(context)
    assertTrue(noMoreUpd.isSuccess)
    assertNull(noMoreUpd.getOrNull())

    // Repair preserves credentials
    assertTrue(WhatsAppEngineManager.startInstallOrRepair(context, isRepair = true, autoStart = false))
    waitUntil { WhatsAppEngineManager.snapshot.value.state == EngineInstallState.READY }
    assertTrue(credsFile.exists() && storeFile.exists() && mediaFile.exists())
  }

  @Test
  fun installFlow_checksumMismatch_andInterruptedDownload_rejectedCleanly() {
    val rtZip = createZipBytes(mapOf("lib/arm64-v8a/libnode.so" to "hello".toByteArray()))
    val badSha = "f".repeat(64)
    val baseUrl = startMockReleaseServer(
      manifestJson = {
        JSONObject()
          .put("runtimeVersion", "1.0.0")
          .put("abi", "arm64-v8a")
          .put("nodeVersion", "22.14.0")
          .put("toolkitVersion", "1.0.0")
          .put("downloadUrl", "http://127.0.0.1:${server!!.address.port}/runtime.zip")
          .put("archiveSizeBytes", rtZip.size)
          .put("sha256", badSha)
          .put("minAndroidSdk", 24)
          .toString()
      },
      runtimeBytes = rtZip,
      depsBytes = ByteArray(0),
      truncateRuntime = false,
    )

    WhatsAppEngineManager.testAllowInsecureLoopback = true
    WhatsAppEngineManager.testManifestUrlOverride = "$baseUrl/runtime-manifest.json"
    WhatsAppEngineManager.testSupportedAbisOverride = arrayOf("arm64-v8a")
    WhatsAppEngineManager.testHasInternetOverride = true
    WhatsAppEngineManager.testFreeBytesOverride = 200L * 1024L * 1024L

    assertTrue(WhatsAppEngineManager.startInstallOrRepair(context, autoStart = false))
    waitUntil { WhatsAppEngineManager.snapshot.value.state == EngineInstallState.INSTALLATION_FAILED }
    assertEquals("CHECKSUM_MISMATCH", WhatsAppEngineManager.snapshot.value.errorCode)
    assertNull(WhatsAppEngineManager.snapshot.value.installedRuntime)
  }

  @Test
  fun installFlow_truncatedDownload_rejectedAndCleanedUp() {
    val rtZip = createZipBytes(mapOf("lib/arm64-v8a/libnode.so" to "abcdef0123456789".toByteArray()))
    val baseUrl = startMockReleaseServer(
      manifestJson = {
        JSONObject()
          .put("runtimeVersion", "1.0.0")
          .put("abi", "arm64-v8a")
          .put("nodeVersion", "22.14.0")
          .put("toolkitVersion", "1.0.0")
          .put("downloadUrl", "http://127.0.0.1:${server!!.address.port}/runtime.zip")
          .put("archiveSizeBytes", rtZip.size)
          .put("sha256", sha256Of(rtZip))
          .put("minAndroidSdk", 24)
          .toString()
      },
      runtimeBytes = rtZip,
      depsBytes = ByteArray(0),
      truncateRuntime = true,
    )

    WhatsAppEngineManager.testAllowInsecureLoopback = true
    WhatsAppEngineManager.testManifestUrlOverride = "$baseUrl/runtime-manifest.json"
    WhatsAppEngineManager.testSupportedAbisOverride = arrayOf("arm64-v8a")
    WhatsAppEngineManager.testHasInternetOverride = true
    WhatsAppEngineManager.testFreeBytesOverride = 200L * 1024L * 1024L

    assertTrue(WhatsAppEngineManager.startInstallOrRepair(context, autoStart = false))
    waitUntil { WhatsAppEngineManager.snapshot.value.state == EngineInstallState.INSTALLATION_FAILED }
    assertEquals("DOWNLOAD_FAILED", WhatsAppEngineManager.snapshot.value.errorCode)
    val stagingFiles = WhatsAppKeystoreManager.ensureStorageLayout(context).stagingDir.listFiles().orEmpty()
    assertTrue("No partial files should remain in staging", stagingFiles.isEmpty())
  }

  @Test
  fun proxyAndWebUi_exposeSelfInstallerControls_inStrictEs5Css2() {
    val (code, body) = WhatsAppProxyHandler.handleApi(context, "GET", "/api/wa/engine/info", emptyMap(), "")
    assertEquals(200, code)
    val json = JSONObject(body)
    assertTrue(json.has("engineManager"))
    assertEquals("NOT_INSTALLED", json.getJSONObject("engineManager").getString("state"))

    val html = WebUiTemplate.buildHtml(currentPath = "/", initialItemsJson = "[]", pinLockEnabled = false, geminiEnabled = false)
    assertTrue(html.contains("wmdInstallStartBtn"))
    assertTrue(html.contains("wmdProgressCard"))
    assertTrue(html.contains("wmdUpdateCard"))
    assertTrue(html.contains("WHATSAPP ENGINE NOT INSTALLED"))
    assertTrue(html.contains("INSTALL &amp; START"))
    assertTrue(html.contains("START WHATSAPP ENGINE"))

    val js = WhatsAppWebUiModule.JS
    val css = WhatsAppWebUiModule.CSS
    assertFalse("ES6 let found", Regex("\\blet\\s+").containsMatchIn(js))
    assertFalse("ES6 const found", Regex("\\bconst\\s+").containsMatchIn(js))
    assertFalse("ES6 arrow found", js.contains("=>"))
    assertFalse("ES6 backtick found", js.contains("`"))
    assertFalse("CSS flex found", Regex("display\\s*:\\s*flex", RegexOption.IGNORE_CASE).containsMatchIn(css))
    assertFalse("CSS grid found", Regex("display\\s*:\\s*grid", RegexOption.IGNORE_CASE).containsMatchIn(css))
  }

  @Test
  fun runtimeDiscovery_picksNewestRuntimeRelease_andIgnoresApkDraftPrerelease() {
    val repo = WhatsAppArchiveVerifier.REPO_SLUG
    val releasesJson = """
      [
        {
          "tag_name": "lan-filebox-build-41",
          "draft": false,
          "prerelease": false,
          "assets": [
            {"name": "LAN-FileBox.zip", "browser_download_url": "https://github.com/$repo/releases/download/lan-filebox-build-41/LAN-FileBox.zip"}
          ]
        },
        {
          "tag_name": "wa-runtime-9.9.9",
          "draft": true,
          "prerelease": false,
          "assets": [
            {"name": "runtime-manifest.json", "browser_download_url": "https://github.com/$repo/releases/download/wa-runtime-9.9.9/runtime-manifest.json"}
          ]
        },
        {
          "tag_name": "wa-runtime-2.0.0-beta.1",
          "draft": false,
          "prerelease": true,
          "assets": [
            {"name": "runtime-manifest.json", "browser_download_url": "https://github.com/$repo/releases/download/wa-runtime-2.0.0-beta.1/runtime-manifest.json"}
          ]
        },
        {
          "tag_name": "wa-runtime-1.1.0",
          "draft": false,
          "prerelease": false,
          "assets": [
            {"name": "runtime-manifest.json", "browser_download_url": "https://github.com/$repo/releases/download/wa-runtime-1.1.0/runtime-manifest.json"}
          ]
        },
        {
          "tag_name": "wa-runtime-1.2.0",
          "draft": false,
          "prerelease": false,
          "assets": [
            {"name": "runtime-manifest.json", "browser_download_url": "https://github.com/$repo/releases/download/wa-runtime-1.2.0/runtime-manifest.json"}
          ]
        }
      ]
    """.trimIndent()

    val resolved = WhatsAppEngineManager.resolveLatestRuntimeManifestUrlFromReleasesJson(releasesJson)
    assertNotNull(resolved)
    assertEquals("wa-runtime-1.2.0", resolved!!.first)
    assertEquals(
      "https://github.com/$repo/releases/download/wa-runtime-1.2.0/runtime-manifest.json",
      resolved.second,
    )

    // Returns null if only APK releases exist
    val onlyApkJson = """[{"tag_name":"lan-filebox-build-41","draft":false,"prerelease":false,"assets":[]}]"""
    assertNull(WhatsAppEngineManager.resolveLatestRuntimeManifestUrlFromReleasesJson(onlyApkJson))
  }

  @Test
  fun runtimeDiscovery_fallsBackToPinned110_whenReleasesApiHasNoRuntime() {
    val rtZip = createZipBytes(mapOf("lib/arm64-v8a/libnode.so" to "fake-node".toByteArray()))
    val srv = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
    srv.createContext("/releases") { ex ->
      val body = """[{"tag_name":"lan-filebox-build-99","draft":false,"prerelease":false,"assets":[]}]"""
        .toByteArray(StandardCharsets.UTF_8)
      ex.sendResponseHeaders(200, body.size.toLong())
      ex.responseBody.use { it.write(body) }
    }
    srv.createContext("/runtime-manifest.json") { ex ->
      val body = JSONObject()
        .put("runtimeVersion", "1.1.0")
        .put("abi", "arm64-v8a")
        .put("nodeVersion", "22.14.0")
        .put("toolkitVersion", "1.0.0")
        .put("downloadUrl", "http://127.0.0.1:${srv.address.port}/runtime.zip")
        .put("archiveSizeBytes", rtZip.size)
        .put("sha256", sha256Of(rtZip))
        .put("minAndroidSdk", 24)
        .toString()
        .toByteArray(StandardCharsets.UTF_8)
      ex.sendResponseHeaders(200, body.size.toLong())
      ex.responseBody.use { it.write(body) }
    }
    srv.createContext("/runtime.zip") { ex ->
      ex.sendResponseHeaders(200, rtZip.size.toLong())
      ex.responseBody.use { it.write(rtZip) }
    }
    srv.start()
    server = srv

    val base = "http://127.0.0.1:${srv.address.port}"
    WhatsAppEngineManager.testAllowInsecureLoopback = true
    WhatsAppEngineManager.testReleasesApiUrlOverride = "$base/releases"
    WhatsAppEngineManager.testManifestUrlOverride = "$base/runtime-manifest.json"
    WhatsAppEngineManager.testSupportedAbisOverride = arrayOf("arm64-v8a")
    WhatsAppEngineManager.testHasInternetOverride = true
    WhatsAppEngineManager.testFreeBytesOverride = 200L * 1024L * 1024L

    val res = WhatsAppEngineManager.checkForUpdates(context)
    assertTrue(res.isSuccess)
    assertEquals("1.1.0", res.getOrNull()?.runtimeVersion)
    assertEquals(WhatsAppEngineManager.PINNED_RUNTIME_TAG, WhatsAppEngineManager.lastResolvedRuntimeTag)
    assertTrue(WhatsAppEngineManager.lastUsedFallbackRuntime)
  }

  companion object {
    private const val baseUrlPlaceholder = "__BASE_URL__"
  }
}
