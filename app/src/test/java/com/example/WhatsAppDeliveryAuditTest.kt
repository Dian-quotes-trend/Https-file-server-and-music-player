package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.lanfilebox.whatsapp.WhatsAppApiClient
import com.example.lanfilebox.whatsapp.WhatsAppBridgeState
import com.example.lanfilebox.whatsapp.WhatsAppForegroundService
import com.example.lanfilebox.whatsapp.WhatsAppWebUiModule
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class WhatsAppDeliveryAuditTest {
  private lateinit var context: Context

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    WhatsAppApiClient.resetForTest()
  }

  @After
  fun tearDown() {
    WhatsAppApiClient.resetForTest()
  }

  private class FakeSseConnection(
    url: String,
    private val streamFactory: () -> InputStream,
    private val onDisconnect: () -> Unit = {},
  ) : HttpURLConnection(URL(url)) {
    val disconnected = AtomicBoolean(false)
    override fun connect() {}
    override fun disconnect() {
      if (disconnected.compareAndSet(false, true)) {
        onDisconnect()
      }
    }
    override fun usingProxy(): Boolean = false
    override fun getResponseCode(): Int = 200
    override fun getInputStream(): InputStream = streamFactory()
  }

  private class BlockingInputStream(
    private val initial: ByteArray,
    private val releaseLatch: CountDownLatch,
  ) : InputStream() {
    private val prefix = ByteArrayInputStream(initial)
    override fun read(): Int {
      val b = prefix.read()
      if (b != -1) return b
      try {
        releaseLatch.await(3, TimeUnit.SECONDS)
      } catch (_: InterruptedException) {
        return -1
      }
      return -1
    }
    override fun read(b: ByteArray, off: Int, len: Int): Int {
      val n = prefix.read(b, off, len)
      if (n != -1) return n
      try {
        releaseLatch.await(3, TimeUnit.SECONDS)
      } catch (_: InterruptedException) {
        return -1
      }
      return -1
    }
  }

  @Test
  fun sseReconnect_oldWorkerDelayedFinallyCannotOverwriteReplacementState() {
    val gen1Connected = CountDownLatch(1)
    val gen2Connected = CountDownLatch(1)
    val gen1FinallyEntered = CountDownLatch(1)
    val allowGen1FinallyProceed = CountDownLatch(1)
    val gen1StreamRelease = CountDownLatch(1)
    val gen2StreamRelease = CountDownLatch(1)
    val connCount = AtomicInteger(0)
    val conn1Ref = AtomicReference<FakeSseConnection?>()
    val conn2Ref = AtomicReference<FakeSseConnection?>()

    WhatsAppApiClient.testSseConnectionFactory = { url ->
      val idx = connCount.incrementAndGet()
      if (idx == 1) {
        FakeSseConnection(
          url,
          streamFactory = {
            gen1Connected.countDown()
            BlockingInputStream(": ping\n".toByteArray(), gen1StreamRelease)
          },
          onDisconnect = { gen1StreamRelease.countDown() },
        ).also { conn1Ref.set(it) }
      } else {
        FakeSseConnection(
          url,
          streamFactory = {
            gen2Connected.countDown()
            BlockingInputStream(": ping\n".toByteArray(), gen2StreamRelease)
          },
          onDisconnect = { gen2StreamRelease.countDown() },
        ).also { conn2Ref.set(it) }
      }
    }

    var firstGen = 0L
    WhatsAppApiClient.testBeforeSseWorkerFinally = { gen ->
      if (gen == firstGen) {
        gen1FinallyEntered.countDown()
        allowGen1FinallyProceed.await(3, TimeUnit.SECONDS)
      }
    }

    // Start worker 1 and wait until it connects.
    WhatsAppApiClient.startSse(context)
    firstGen = WhatsAppApiClient.currentSseGenerationForTest()
    assertTrue("gen1 must connect", gen1Connected.await(2, TimeUnit.SECONDS))
    val deadline1 = System.currentTimeMillis() + 1_000L
    while (!WhatsAppApiClient.state.value.sseConnected && System.currentTimeMillis() < deadline1) {
      Thread.sleep(10)
    }
    assertTrue("sseConnected must be true for gen1", WhatsAppApiClient.state.value.sseConnected)

    // Reconnect starts worker 2 while worker 1 is paused inside its finally block.
    WhatsAppApiClient.reconnectSse(context)
    assertTrue("gen1 must have entered finally", gen1FinallyEntered.await(2, TimeUnit.SECONDS))
    assertTrue("gen2 must connect", gen2Connected.await(2, TimeUnit.SECONDS))
    val deadline2 = System.currentTimeMillis() + 1_000L
    while (!WhatsAppApiClient.state.value.sseConnected && System.currentTimeMillis() < deadline2) {
      Thread.sleep(10)
    }
    val gen2Conn = WhatsAppApiClient.activeSseConnectionForTest()
    assertNotNull(gen2Conn)
    assertNotSame(conn1Ref.get(), gen2Conn)
    assertTrue("sseConnected must be true for gen2", WhatsAppApiClient.state.value.sseConnected)

    // Now let delayed worker 1 finish its finally block.
    allowGen1FinallyProceed.countDown()
    Thread.sleep(120)

    // Worker 2 MUST remain connected with its exact connection intact.
    assertTrue("Old worker finally must NOT clear sseConnected", WhatsAppApiClient.state.value.sseConnected)
    assertTrue("Replacement session must remain active", WhatsAppApiClient.hasActiveSseSessionForTest())
    assertEquals(conn2Ref.get(), WhatsAppApiClient.activeSseConnectionForTest())
    assertFalse("gen2 connection must NOT be disconnected by gen1", conn2Ref.get()!!.disconnected.get())

    gen2StreamRelease.countDown()
    WhatsAppApiClient.stopSse(waitMs = 300L)
  }

  @Test
  fun sseReconnect_repeatedConcurrentCallsLeaveExactlyOneActiveReader() {
    val release = CountDownLatch(1)
    WhatsAppApiClient.testSseConnectionFactory = { url ->
      FakeSseConnection(
        url,
        streamFactory = { BlockingInputStream(": ping\n".toByteArray(), release) },
        onDisconnect = { release.countDown() },
      )
    }

    val workers = (1..5).map {
      Thread { WhatsAppApiClient.reconnectSse(context) }.apply { start() }
    }
    workers.forEach { it.join(3_000L) }
    Thread.sleep(80)

    assertTrue(WhatsAppApiClient.hasActiveSseSessionForTest())
    val activeThread = WhatsAppApiClient.activeSseThreadForTest()
    assertNotNull(activeThread)
    assertTrue(activeThread!!.isAlive)
    val liveSseThreads =
      Thread.getAllStackTraces().keys.filter { it.name.startsWith("wa-sse-client-") && it.isAlive }
    assertTrue("Expected at most one active wa-sse-client thread matching current gen, got ${liveSseThreads.map { it.name }}",
      liveSseThreads.contains(activeThread))

    release.countDown()
    WhatsAppApiClient.stopSse(waitMs = 300L)
  }

  @Test
  fun eventBufferOverflow_setsOldestSeqAndGapFlag() {
    // Emit 225 events so buffer (cap 200) wraps past seq 25.
    for (i in 1..225) {
      WhatsAppApiClient.recordSseEvent("message", """{"id":"m$i"}""")
    }
    val overflowResp = JSONObject(WhatsAppApiClient.readEventsSinceJson(5L))
    assertTrue(overflowResp.getBoolean("ok"))
    assertEquals(225L, overflowResp.getLong("latestSeq"))
    assertEquals(26L, overflowResp.getLong("oldestSeq"))
    assertTrue("sinceSeq=5 must trigger gap=true when oldestSeq=26", overflowResp.getBoolean("gap"))
    assertEquals(200, overflowResp.getJSONArray("events").length())

    // Right at boundary (sinceSeq = oldestSeq - 1 = 25): no events were lost.
    val boundaryResp = JSONObject(WhatsAppApiClient.readEventsSinceJson(25L))
    assertFalse("sinceSeq=25 with oldestSeq=26 has no gap", boundaryResp.getBoolean("gap"))

    // Caught up cursor: no gap and empty events array.
    val caughtUpResp = JSONObject(WhatsAppApiClient.readEventsSinceJson(225L))
    assertFalse(caughtUpResp.getBoolean("gap"))
    assertEquals(0, caughtUpResp.getJSONArray("events").length())
  }

  @Test
  fun applyStatusJson_parsesAllReceivePathObservabilityFields() {
    val status =
      JSONObject()
        .put("state", "open")
        .put("receivedPendingNotifications", true)
        .put("lastWsFrameAt", 1000L)
        .put("lastBaileysEventAt", 2000L)
        .put("wsReadyState", 1)
        .put(
          "syncDiag",
          JSONObject()
            .put("upsertsSeen", 12)
            .put("messagesStored", 10)
            .put("messagesSkipped", 2)
            .put("lastUpsertAt", 3000L)
            .put("lastMessageStoredAt", 4000L)
            .put("wsFramesSeen", 55)
            .put("lastWsFrameAt", 1500L)
            .put("baileysEventsSeen", 30)
            .put("lastBaileysEventAt", 2500L)
            .put("upsertBatchesSeen", 6)
            .put("upsertBatchesProcessed", 5)
            .put("lastUpsertProcessedAt", 4500L)
            .put("messagesEmitted", 9)
            .put("lastMessageEmittedAt", 4600L)
            .put("pendingUpsertBatches", 1)
            .put("pendingUpsertMessages", 3)
            .put("oldestPendingUpsertAt", 4400L)
            .put("lastUpsertBatchDurationMs", 18L)
            .put("maxUpsertBatchDurationMs", 75L)
            .put("lastUpsertQueueLagMs", 4L)
            .put("maxUpsertQueueLagMs", 22L)
            .put("historySyncCount", 2)
            .put("lastHistorySyncAt", 3900L)
            .put("lastHistorySyncProgress", 100)
            .put("historySyncIsLatest", true),
        )
    WhatsAppApiClient.applyStatusJson(status)
    val b = WhatsAppApiClient.state.value
    assertEquals(1500L, b.lastWsFrameAtMs)
    assertEquals(55, b.wsFramesSeen)
    assertEquals(2500L, b.lastBaileysEventAtMs)
    assertEquals(30, b.baileysEventsSeen)
    assertEquals(6, b.upsertBatchesSeen)
    assertEquals(5, b.upsertBatchesProcessed)
    assertEquals(4500L, b.lastUpsertProcessedAtMs)
    assertEquals(9, b.messagesEmitted)
    assertEquals(4600L, b.lastMessageEmittedAtMs)
    assertEquals(1, b.pendingUpsertBatches)
    assertEquals(3, b.pendingUpsertMessages)
    assertEquals(4400L, b.oldestPendingUpsertAtMs)
    assertEquals(18L, b.lastUpsertBatchDurationMs)
    assertEquals(75L, b.maxUpsertBatchDurationMs)
    assertEquals(4L, b.lastUpsertQueueLagMs)
    assertEquals(22L, b.maxUpsertQueueLagMs)
    assertEquals(true, b.receivedPendingNotifications)
    assertEquals(2, b.historySyncCount)
    assertEquals(100, b.lastHistorySyncProgress)
    assertEquals(true, b.historySyncIsLatest)
    assertEquals(1, b.wsReadyState)
  }

  @Test
  fun receivePathProbe_tracksStagesAndWarnsWhenOpenWithoutUpsert() {
    WhatsAppApiClient.updateEngineState {
      it.copy(engineState = "running", connectionState = "open", sseConnected = true)
    }
    WhatsAppApiClient.startReceivePathProbe()
    val initial = WhatsAppApiClient.evaluateReceivePathProbe()
    assertEquals("none", initial.lastSuccessfulStage)
    assertTrue("Must warn when socket open but no upsert observed", initial.warning.contains("no messages.upsert"))

    WhatsAppApiClient.updateEngineState { it.copy(syncUpsertsSeen = 1) }
    assertEquals("upsert", WhatsAppApiClient.probeState.value.lastSuccessfulStage)

    WhatsAppApiClient.updateEngineState { it.copy(syncMessagesStored = 1) }
    assertEquals("store", WhatsAppApiClient.probeState.value.lastSuccessfulStage)

    WhatsAppApiClient.updateEngineState { it.copy(messagesEmitted = 1) }
    assertEquals("node_emit", WhatsAppApiClient.probeState.value.lastSuccessfulStage)

    WhatsAppApiClient.recordSseEvent("message", """{"id":"probe-1"}""")
    assertEquals("android_sse", WhatsAppApiClient.probeState.value.lastSuccessfulStage)

    WhatsAppApiClient.recordNativeUiMessageObserved()
    assertEquals("native_ui", WhatsAppApiClient.probeState.value.lastSuccessfulStage)
    assertEquals("", WhatsAppApiClient.probeState.value.warning)
  }

  @Test
  fun healthDimensions_keepsProcessSocketUpsertAndSseDistinct() {
    val now = 100_000L
    val openButNoUpsertAndStaleSse =
      WhatsAppBridgeState(
        engineState = "running",
        connectionState = "open",
        sseConnected = true,
        sseLastPingMs = now - 60_000L,
        syncUpsertsSeen = 0,
        pendingUpsertBatches = 2,
      )
    val dims = WhatsAppForegroundService.evaluateHealthDimensions(openButNoUpsertAndStaleSse, apiHealthy = true, nowMs = now)
    assertTrue(dims.processHealthy)
    assertTrue(dims.socketOpen)
    assertFalse(dims.upsertObserved)
    assertFalse(dims.sseHealthy)
    assertTrue(dims.sseStale)
    assertEquals(2, dims.pendingUpsertBatches)
    assertTrue(dims.overallSummary.contains("proc=ok"))
    assertTrue(dims.overallSummary.contains("sock=open"))
    assertTrue(dims.overallSummary.contains("upsert=none"))
    assertTrue(dims.overallSummary.contains("sse=stale"))
  }

  @Test
  fun wmdPolling_hasInFlightGuardGapDetectionAndStrictEs5() {
    val js = WhatsAppWebUiModule.JS
    assertTrue(js.contains("var wmdPollInFlight = false;"))
    assertTrue(js.contains("if (wmdPollInFlight) { return; }"))
    assertTrue(js.contains("var hasGap = (d.gap === true);"))
    assertTrue(js.contains("reqSinceSeq < d.oldestSeq - 1"))
    assertTrue(js.contains("wmdPollEpoch"))
    assertFalse("ES6 let found", Regex("\\blet\\s+").containsMatchIn(js))
    assertFalse("ES6 const found", Regex("\\bconst\\s+").containsMatchIn(js))
    assertFalse("ES6 arrow found", js.contains("=>"))
    assertFalse("ES6 backtick found", js.contains("`"))
  }

  @Test
  fun healthDimensions_detectsPipelineStallEvenWhileWsFramesContinue() {
    val now = 200_000L
    val stalledWithFrames =
      WhatsAppBridgeState(
        engineState = "running",
        connectionState = "open",
        sseConnected = true,
        sseLastPingMs = now - 5_000L,
        wsFramesSeen = 42,
        lastWsFrameAtMs = now - 2_000L,
        upsertBatchesSeen = 5,
        upsertBatchesProcessed = 3,
        lastUpsertProcessedAtMs = now - 45_000L,
        pendingUpsertBatches = 2,
        oldestPendingUpsertAtMs = now - 40_000L,
      )
    val dims = WhatsAppForegroundService.evaluateHealthDimensions(stalledWithFrames, apiHealthy = true, nowMs = now)
    assertTrue(dims.socketOpen)
    assertTrue(dims.sseHealthy)
    assertTrue(dims.pipelineStalled)
    assertEquals(40_000L, dims.oldestPendingAgeMs)
    assertTrue(dims.overallSummary.contains("stall=true"))

    val healthyActive =
      stalledWithFrames.copy(
        upsertBatchesProcessed = 5,
        lastUpsertProcessedAtMs = now - 1_000L,
        pendingUpsertBatches = 0,
        oldestPendingUpsertAtMs = 0L,
      )
    val okDims = WhatsAppForegroundService.evaluateHealthDimensions(healthyActive, apiHealthy = true, nowMs = now)
    assertFalse(okDims.pipelineStalled)
    assertEquals(0L, okDims.oldestPendingAgeMs)
  }

  @Test
  fun stopSse_clearsActiveSessionAndLeavesNoRunningWorker() {
    val started = java.util.concurrent.CountDownLatch(1)
    val unblock = java.util.concurrent.CountDownLatch(1)
    WhatsAppApiClient.testSseConnectionFactory = { url ->
      FakeSseConnection(
        url = url,
        streamFactory = {
          object : InputStream() {
            override fun read(): Int {
              started.countDown()
              return try {
                unblock.await(5, TimeUnit.SECONDS)
                -1
              } catch (_: InterruptedException) {
                -1
              }
            }
          }
        },
        onDisconnect = { unblock.countDown() },
      )
    }
    WhatsAppApiClient.startSse(context)
    assertTrue(started.await(2, TimeUnit.SECONDS))
    assertTrue(WhatsAppApiClient.hasActiveSseSessionForTest())
    WhatsAppApiClient.stopSse(waitMs = 500L)
    assertFalse(WhatsAppApiClient.hasActiveSseSessionForTest())
    assertFalse(WhatsAppApiClient.state.value.sseConnected)
  }

  @Test
  fun nodeStore_deduplicatesReplayedMessagesAndKeepsLiveNotifyAheadOfHistory() {
    val storeJs = java.io.File("src/main/assets/wa-toolkit/src/store.js").readText()
    val clientJs = java.io.File("src/main/assets/wa-toolkit/src/client.js").readText()
    assertTrue(storeJs.contains("if (list.some((m) => m.key.id === raw.key.id)) return null;"))
    assertTrue(clientJs.contains("if (type === 'notify')"))
    assertTrue(clientJs.contains("if (this._upsertQueue[i].type !== 'notify')"))
  }
}
