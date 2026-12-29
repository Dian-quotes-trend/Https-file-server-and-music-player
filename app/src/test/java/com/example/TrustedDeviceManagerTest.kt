package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.lanfilebox.FileServerEngine
import com.example.lanfilebox.IpBlocklistManager
import com.example.lanfilebox.LanPinAuthenticator
import com.example.lanfilebox.StorageOperations
import com.example.lanfilebox.TrustedDeviceManager
import java.io.File
import java.net.HttpURLConnection
import java.net.ServerSocket
import java.net.URL
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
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
class TrustedDeviceManagerTest {

  private lateinit var context: Context
  private lateinit var prefs: ServerPreferences
  private lateinit var tempRoot: File
  private var engine: FileServerEngine? = null

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    prefs = ServerPreferences(context)
    prefs.clearPinCode()
    prefs.clearGuestPinCode()
    IpBlocklistManager.resetForTest(context)
    TrustedDeviceManager.resetForTest(context)
    tempRoot = File(context.cacheDir, "trusted_dev_test_${System.nanoTime()}").apply { mkdirs() }
    File(tempRoot, "sample.txt").writeText("device manager test file")
  }

  @After
  fun tearDown() {
    engine?.stop()
    engine = null
    TrustedDeviceManager.resetForTest(context)
    IpBlocklistManager.resetForTest(context)
    tempRoot.deleteRecursively()
  }

  @Test
  fun dhcpIpChangePreservesDeviceIdentityLabelAndRoleAcrossSharedNetworks() {
    val devA =
      TrustedDeviceManager.resolveIncomingDevice(
        context = context,
        cookieDeviceId = null,
        clientIp = "192.168.1.15",
        userAgent = "Mozilla/5.0 (Macintosh; Intel Mac OS X) Chrome/120.0",
        nowMs = 1_000L,
      )!!
    val devB =
      TrustedDeviceManager.resolveIncomingDevice(
        context = context,
        cookieDeviceId = null,
        clientIp = "192.168.1.15",
        userAgent = "Mozilla/5.0 (Macintosh; Intel Mac OS X) Chrome/120.0",
        nowMs = 1_100L,
      )!!

    assertTrue(devA.newlyIssuedCookie)
    assertTrue(devB.newlyIssuedCookie)
    assertNotEquals("Shared IP browsers must receive separate durable IDs", devA.deviceId, devB.deviceId)

    val (renamedOk, _) = TrustedDeviceManager.renameDevice(context, devA.deviceId, "Living Room Mac")
    assertTrue(renamedOk)
    val (roleOk, _) =
      TrustedDeviceManager.setDeviceRole(context, devA.deviceId, TrustedDeviceManager.ROLE_READONLY)
    assertTrue(roleOk)

    // DHCP assigns a new IP to devA later
    val devAAfterDhcp =
      TrustedDeviceManager.resolveIncomingDevice(
        context = context,
        cookieDeviceId = devA.deviceId,
        clientIp = "192.168.1.99",
        userAgent = "Mozilla/5.0 (Macintosh; Intel Mac OS X) Chrome/120.0",
        nowMs = 5_000L,
      )!!

    assertEquals(devA.deviceId, devAAfterDhcp.deviceId)
    assertFalse(devAAfterDhcp.newlyIssuedCookie)
    assertEquals("Living Room Mac", devAAfterDhcp.record.label)
    assertEquals(TrustedDeviceManager.ROLE_READONLY, devAAfterDhcp.record.roleOverride)
    assertEquals("192.168.1.99", devAAfterDhcp.record.lastIp)
    assertTrue(devAAfterDhcp.record.knownIps.containsAll(listOf("192.168.1.99", "192.168.1.15")))

    TrustedDeviceManager.recordTransfer(
      context = context,
      deviceId = devA.deviceId,
      clientIp = "192.168.1.99",
      direction = "download",
      fileName = "movie.mp4",
      bytesTransferred = 4096L,
    )
    val persisted = TrustedDeviceManager.getDevice(context, devA.deviceId)!!
    assertTrue(persisted.recentTransfers.any { it.contains("movie.mp4") })
  }

  @Test
  fun revokingOrForgettingOneDeviceLeavesUnrelatedDevicesSignedIn() {
    prefs.setPinCode("2468")
    prefs.setPinLockEnabled(true)

    val devA =
      TrustedDeviceManager.resolveIncomingDevice(
        context = context,
        cookieDeviceId = null,
        clientIp = "192.168.1.40",
        userAgent = "Firefox/122.0 Android",
      )!!
    val devB =
      TrustedDeviceManager.resolveIncomingDevice(
        context = context,
        cookieDeviceId = null,
        clientIp = "192.168.1.41",
        userAgent = "Safari/605 iPhone",
      )!!

    val port = startDeviceEngine()
    val tokenA = prefs.createSessionTokenForDevice(ServerPreferences.ROLE_ADMIN, devA.deviceId, devA.record.sessionEpoch)
    val tokenB = prefs.createSessionTokenForDevice(ServerPreferences.ROLE_ADMIN, devB.deviceId, devB.record.sessionEpoch)

    val cookieA = "${TrustedDeviceManager.DEVICE_COOKIE_NAME}=${devA.deviceId}; lanbox_auth=$tokenA"
    val cookieB = "${TrustedDeviceManager.DEVICE_COOKIE_NAME}=${devB.deviceId}; lanbox_auth=$tokenB"

    assertEquals(200, httpRequest(port, "GET", "/api/stats", cookieA).first)
    assertEquals(200, httpRequest(port, "GET", "/api/stats", cookieB).first)

    // Revoke ONLY Device A
    val (revokedOk, _) = TrustedDeviceManager.revokeDeviceSession(context, devA.deviceId)
    assertTrue(revokedOk)

    assertEquals(401, httpRequest(port, "GET", "/api/stats", cookieA).first)
    assertEquals(200, httpRequest(port, "GET", "/api/stats", cookieB).first)

    // Re-authenticate Device A cleanly, then forget Device A
    val devARefreshed = TrustedDeviceManager.getDevice(context, devA.deviceId)!!
    val tokenA2 = prefs.createSessionTokenForDevice(ServerPreferences.ROLE_ADMIN, devA.deviceId, devARefreshed.sessionEpoch)
    val cookieA2 = "${TrustedDeviceManager.DEVICE_COOKIE_NAME}=${devA.deviceId}; lanbox_auth=$tokenA2"
    assertEquals(200, httpRequest(port, "GET", "/api/stats", cookieA2).first)

    val (forgotOk, _) = TrustedDeviceManager.forgetDevice(context, devA.deviceId)
    assertTrue(forgotOk)
    assertNull(TrustedDeviceManager.getDevice(context, devA.deviceId))

    // Device A's session is rejected, Device B remains signed in
    assertEquals(401, httpRequest(port, "GET", "/api/stats", cookieA2).first)
    assertEquals(200, httpRequest(port, "GET", "/api/stats", cookieB).first)
  }

  @Test
  fun perDeviceReadOnlyBlocksMutationsAndBlockDeviceReturnsForbidden() {
    val devReadOnly =
      TrustedDeviceManager.resolveIncomingDevice(
        context = context,
        cookieDeviceId = null,
        clientIp = "192.168.1.50",
        userAgent = "Chrome/121.0 Windows",
      )!!
    val devAdmin =
      TrustedDeviceManager.resolveIncomingDevice(
        context = context,
        cookieDeviceId = null,
        clientIp = "192.168.1.51",
        userAgent = "Chrome/121.0 Linux",
      )!!

    TrustedDeviceManager.setDeviceRole(context, devReadOnly.deviceId, TrustedDeviceManager.ROLE_READONLY)
    val port = startDeviceEngine()

    val roCookie = "${TrustedDeviceManager.DEVICE_COOKIE_NAME}=${devReadOnly.deviceId}"
    val adminCookie = "${TrustedDeviceManager.DEVICE_COOKIE_NAME}=${devAdmin.deviceId}"

    // Read-only device can read stats & list, but cannot mutate
    assertEquals(200, httpRequest(port, "GET", "/api/stats", roCookie).first)
    val (roMkdirCode, roMkdirBody) = httpRequest(port, "POST", "/api/mkdir?path=/&name=blocked_dir", roCookie)
    assertEquals(403, roMkdirCode)
    assertTrue(roMkdirBody.contains("read-only", ignoreCase = true))

    // Admin device can mutate normally
    val (admMkdirCode, _) = httpRequest(port, "POST", "/api/mkdir?path=/&name=allowed_dir", adminCookie)
    assertEquals(200, admMkdirCode)
    assertTrue(File(tempRoot, "allowed_dir").isDirectory)

    // Blocking device rejects all requests with 403
    TrustedDeviceManager.setDeviceBlocked(context, devReadOnly.deviceId, true)
    assertEquals(403, httpRequest(port, "GET", "/api/stats", roCookie).first)
    assertEquals(200, httpRequest(port, "GET", "/api/stats", adminCookie).first)
  }

  @Test
  fun loopbackCannotBeBlockedOrRestrictedToReadOnly() {
    val local =
      TrustedDeviceManager.resolveIncomingDevice(
        context = context,
        cookieDeviceId = null,
        clientIp = "127.0.0.1",
        userAgent = "LocalHub",
      )!!
    assertEquals(TrustedDeviceManager.LOCAL_HUB_DEVICE_ID, local.deviceId)
    assertFalse(TrustedDeviceManager.setDeviceBlocked(context, local.deviceId, true).first)
    assertFalse(
      TrustedDeviceManager.setDeviceRole(context, local.deviceId, TrustedDeviceManager.ROLE_READONLY).first,
    )
    assertNotNull(TrustedDeviceManager.getDevice(context, local.deviceId))
  }

  private fun startDeviceEngine(): Int {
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
        override fun createSessionTokenForRole(role: String): String =
          prefs.createSessionTokenForRole(role)
        override fun getSessionRole(cookieValue: String?): String? = prefs.getSessionRole(cookieValue)
        override fun createSessionTokenForDevice(role: String, deviceId: String, deviceEpoch: Long): String =
          prefs.createSessionTokenForDevice(role, deviceId, deviceEpoch)
        override fun getSessionRoleForDevice(
          cookieValue: String?,
          deviceEpochLookup: ((String) -> Long?)?,
        ): String? = prefs.getSessionRoleForDevice(cookieValue, deviceEpochLookup)
        override fun invalidateDeviceSession(deviceId: String) {
          TrustedDeviceManager.revokeDeviceSession(context, deviceId)
        }
      }

    val srv =
      FileServerEngine(
        rootDir = tempRoot,
        port = port,
        onRootHtml = { "<html></html>" },
        onListJson = { _, _ -> StorageOperations.listItemsJson(tempRoot, tempRoot, "") },
        onStatsJson = { """{"ok":true}""" },
        onDeletePost = { """"ok"""".let { 200 to """{"ok":true}""" } },
        onUploadPost = { _, _, _, _ -> 200 to """{"ok":true}""" },
        bindAddress = "127.0.0.1",
        pinAuthenticator = auth,
        onResolveClientDevice = { cookieDevId, ip, ua ->
          // For test traffic on 127.0.0.1, honor explicit lanbox_dev cookie when provided
          val clean = TrustedDeviceManager.sanitizeDeviceId(cookieDevId)
          if (clean != null) {
            val rec = TrustedDeviceManager.getDevice(context, clean)
            if (rec != null) clean to false else {
              val res = TrustedDeviceManager.resolveIncomingDevice(context, clean, "192.168.1.90", ua)
              res?.let { it.deviceId to it.newlyIssuedCookie }
            }
          } else {
            val res = TrustedDeviceManager.resolveIncomingDevice(context, null, ip, ua)
            res?.let { it.deviceId to it.newlyIssuedCookie }
          }
        },
        onIsDeviceBlocked = { devId, ip ->
          TrustedDeviceManager.isDeviceOrIpBlocked(context, devId, ip)
        },
        onDeviceSessionEpochLookup = { devId ->
          TrustedDeviceManager.getSessionValidationEpoch(context, devId)
        },
        onDeviceRoleOverrideLookup = { devId ->
          TrustedDeviceManager.getRoleOverride(context, devId)
        },
      )
    srv.start()
    engine = srv
    return port
  }

  private fun httpRequest(
    port: Int,
    method: String,
    path: String,
    cookie: String? = null,
  ): Pair<Int, String> {
    val conn = (URL("http://127.0.0.1:$port$path").openConnection() as HttpURLConnection).apply {
      requestMethod = method
      connectTimeout = 4000
      readTimeout = 4000
      if (!cookie.isNullOrBlank()) {
        setRequestProperty("Cookie", cookie)
      }
      if (method == "POST") {
        doOutput = true
        outputStream.use { it.write(ByteArray(0)) }
      }
    }
    return try {
      val code = conn.responseCode
      val stream = if (code >= 400) conn.errorStream else conn.inputStream
      val body = stream?.bufferedReader()?.readText().orEmpty()
      code to body
    } finally {
      conn.disconnect()
    }
  }
}
