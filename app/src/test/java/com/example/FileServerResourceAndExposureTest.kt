package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.lanfilebox.FileServerEngine
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.ServerSocket
import java.net.Socket
import java.net.URL
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class FileServerResourceAndExposureTest {

  private lateinit var context: Context
  private lateinit var tempDir: File
  private var engine: FileServerEngine? = null

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    tempDir = File(context.cacheDir, "fs_res_test_${System.nanoTime()}").apply { mkdirs() }
    context.getSharedPreferences("lan_filebox_prefs", Context.MODE_PRIVATE).edit().clear().commit()
  }

  @After
  fun tearDown() {
    engine?.stop()
    engine = null
    tempDir.deleteRecursively()
  }

  private fun freePort(): Int = ServerSocket(0).use { it.localPort }

  private fun createEngine(
    port: Int,
    maxConcurrentConnections: Int = 32,
    socketReadTimeoutMs: Int = 30_000,
    onStats: () -> String = { """{"ok":true}""" },
    onConnEvent: ((Long, Long) -> Unit)? = null,
  ): FileServerEngine {
    return FileServerEngine(
      rootDir = tempDir,
      port = port,
      bindAddress = "127.0.0.1",
      onRootHtml = { "<html><body>ok</body></html>" },
      onListJson = { _, _ -> """{"path":"/","items":[]}""" },
      onStatsJson = onStats,
      onDeletePost = { 200 to """{"ok":true}""" },
      onUploadPost = { _, _, _, _ -> 200 to """{"ok":true}""" },
      maxConcurrentConnections = maxConcurrentConnections,
      socketReadTimeoutMs = socketReadTimeoutMs,
      onConnectionEvent = onConnEvent,
    )
  }

  @Test
  fun overloadAboveMaxConnections_returns503AndReleasesSlots() {
    val port = freePort()
    val entered = CountDownLatch(2)
    val release = CountDownLatch(1)
    val eventRejected = AtomicInteger(0)
    val srv =
      createEngine(
        port = port,
        maxConcurrentConnections = 2,
        socketReadTimeoutMs = 5_000,
        onStats = {
          entered.countDown()
          release.await(4, TimeUnit.SECONDS)
          """{"ok":true}"""
        },
        onConnEvent = { rejected, _ -> eventRejected.set(rejected.toInt()) },
      )
    engine = srv
    srv.start()

    val pool = Executors.newFixedThreadPool(2)
    try {
      val f1 = pool.submit<Int> {
        val c = URL("http://127.0.0.1:$port/api/stats").openConnection() as HttpURLConnection
        c.connectTimeout = 2_000
        c.readTimeout = 5_000
        c.responseCode.also { c.disconnect() }
      }
      val f2 = pool.submit<Int> {
        val c = URL("http://127.0.0.1:$port/api/stats").openConnection() as HttpURLConnection
        c.connectTimeout = 2_000
        c.readTimeout = 5_000
        c.responseCode.also { c.disconnect() }
      }
      assertTrue("Both workers should be occupied", entered.await(3, TimeUnit.SECONDS))

      val overflowConn =
        (URL("http://127.0.0.1:$port/api/stats").openConnection() as HttpURLConnection).apply {
          connectTimeout = 2_000
          readTimeout = 2_000
        }
      assertEquals(503, overflowConn.responseCode)
      assertEquals("2", overflowConn.getHeaderField("Retry-After"))
      overflowConn.disconnect()
      assertTrue(srv.getRejectedConnectionsCount() >= 1L)
      assertTrue(eventRejected.get() >= 1)

      release.countDown()
      assertEquals(200, f1.get(5, TimeUnit.SECONDS))
      assertEquals(200, f2.get(5, TimeUnit.SECONDS))
    } finally {
      release.countDown()
      pool.shutdownNow()
    }

    val deadline = System.currentTimeMillis() + 2_000L
    while (srv.getActiveConnectionCount() > 0 && System.currentTimeMillis() < deadline) {
      Thread.sleep(20)
    }
    assertEquals(0, srv.getActiveConnectionCount())
  }

  @Test
  fun slowHeaders_timesOutAndReleasesSlot() {
    val port = freePort()
    val srv = createEngine(port = port, maxConcurrentConnections = 2, socketReadTimeoutMs = 300)
    engine = srv
    srv.start()

    Socket("127.0.0.1", port).use { sock ->
      sock.soTimeout = 2_000
      sock.getOutputStream().write("GET /api/stats HTTP/1.1\r\nHost: 127.0.0.1\r\n".toByteArray())
      sock.getOutputStream().flush()
      Thread.sleep(650)
    }

    val deadline = System.currentTimeMillis() + 2_000L
    while ((srv.getTimedOutConnectionsCount() == 0L || srv.getActiveConnectionCount() > 0) && System.currentTimeMillis() < deadline) {
      Thread.sleep(25)
    }
    assertTrue("Expected at least one timed-out connection", srv.getTimedOutConnectionsCount() >= 1L)
    assertEquals(0, srv.getActiveConnectionCount())
  }

  @Test
  fun clientDisconnectMidStream_andLargeFileRangeWorkCleanly() {
    val payload = ByteArray(256 * 1024) { idx -> (idx % 251).toByte() }
    val sampleFile = File(tempDir, "large_sample.bin").apply { writeBytes(payload) }
    val port = freePort()
    val srv = createEngine(port = port, maxConcurrentConnections = 4, socketReadTimeoutMs = 3_000)
    engine = srv
    srv.start()

    // /stream supports byte-range requests (206 Partial Content).
    val conn =
      (URL("http://127.0.0.1:$port/stream?path=/${sampleFile.name}").openConnection() as HttpURLConnection).apply {
        setRequestProperty("Range", "bytes=1024-4095")
        connectTimeout = 2_000
        readTimeout = 3_000
      }
    assertEquals(206, conn.responseCode)
    val rangeBytes = conn.inputStream.use { it.readBytes() }
    conn.disconnect()
    assertArrayEquals(payload.copyOfRange(1024, 4096), rangeBytes)

    // /download returns full attachment (200 OK).
    val dlConn =
      (URL("http://127.0.0.1:$port/download?path=/${sampleFile.name}").openConnection() as HttpURLConnection).apply {
        connectTimeout = 2_000
        readTimeout = 3_000
      }
    assertEquals(200, dlConn.responseCode)
    val dlBytes = dlConn.inputStream.use { it.readBytes() }
    dlConn.disconnect()
    assertEquals(payload.size, dlBytes.size)

    // Abrupt disconnect mid-headers releases slot.
    Socket("127.0.0.1", port).use { s ->
      s.getOutputStream().write("GET /download?path=/${sampleFile.name} HTTP/1.1\r\n".toByteArray())
      s.getOutputStream().flush()
    }
    val deadline = System.currentTimeMillis() + 2_000L
    while (srv.getActiveConnectionCount() > 0 && System.currentTimeMillis() < deadline) {
      Thread.sleep(20)
    }
    assertEquals(0, srv.getActiveConnectionCount())
  }

  @Test
  fun stopAndRestart_servesFreshRequestsCleanly() {
    val port = freePort()
    val first = createEngine(port = port, maxConcurrentConnections = 4)
    first.start()
    assertTrue(first.isActive())
    first.stop()
    assertFalse(first.isActive())
    assertEquals(0, first.getActiveConnectionCount())

    val second = createEngine(port = port, maxConcurrentConnections = 4)
    engine = second
    second.start()
    Socket("127.0.0.1", port).use { sock ->
      sock.soTimeout = 2_000
      sock.getOutputStream().write("GET /api/stats HTTP/1.1\r\nHost: 127.0.0.1\r\nConnection: close\r\n\r\n".toByteArray())
      sock.getOutputStream().flush()
      val statusLine = BufferedReader(InputStreamReader(sock.getInputStream())).readLine()
      assertTrue(statusLine.contains("200"))
    }
  }

  @Test
  fun networkBindExposurePolicy_neverSilentlyBroadensWithoutOptIn() {
    val prefs = ServerPreferences(context)
    assertFalse("Wildcard fallback must default to false", prefs.isAllowWildcardBindFallbackEnabled())
    prefs.setAllowWildcardBindFallbackEnabled(true)
    assertTrue(prefs.isAllowWildcardBindFallbackEnabled())
    assertTrue(prefs.load().allowWildcardBindFallback)

    assertFalse(
      HttpFileServerService.shouldFallbackToWildcardBind(
        configuredBindIp = "192.168.1.42",
        fallbackContextRequested = true,
        userAllowedWildcardFallback = false,
      ),
    )
    assertTrue(
      HttpFileServerService.shouldFallbackToWildcardBind(
        configuredBindIp = "192.168.1.42",
        fallbackContextRequested = true,
        userAllowedWildcardFallback = true,
      ),
    )
    assertFalse(
      HttpFileServerService.shouldFallbackToWildcardBind(
        configuredBindIp = "192.168.1.42",
        fallbackContextRequested = false,
        userAllowedWildcardFallback = true,
      ),
    )
    assertFalse(
      HttpFileServerService.shouldFallbackToWildcardBind(
        configuredBindIp = ServerPreferences.BIND_ALL_INTERFACES,
        fallbackContextRequested = true,
        userAllowedWildcardFallback = true,
      ),
    )

    val wildcardState =
      ServerRuntimeState(
        status = ServerStatus.RUNNING,
        bindIp = ServerPreferences.BIND_ALL_INTERFACES,
        primaryIp = "192.168.1.10",
      )
    assertTrue(wildcardState.isWildcardBind)
    assertTrue(wildcardState.isLanReachable)

    val loopbackState =
      ServerRuntimeState(
        status = ServerStatus.RUNNING,
        bindIp = "127.0.0.1",
        primaryIp = "127.0.0.1",
      )
    assertFalse(loopbackState.isWildcardBind)
    assertFalse(loopbackState.isLanReachable)
  }
}
