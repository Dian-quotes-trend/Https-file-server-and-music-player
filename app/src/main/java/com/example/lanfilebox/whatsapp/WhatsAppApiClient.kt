package com.example.lanfilebox.whatsapp

import android.content.Context
import android.util.Log
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.ArrayDeque
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONArray
import org.json.JSONObject

data class WhatsAppEventItem(
  val seq: Long,
  val event: String,
  val dataJson: String,
  val receivedAtMs: Long,
)

data class WhatsAppBridgeState(
  val engineState: String = "stopped", // stopped | runtime_missing | starting | running | error
  val connectionState: String = "idle", // idle | connecting | qr | open | closed | logged_out
  val phoneNumber: String = "",
  val contactsTotal: Int = 0,
  val contactsSaved: Int = 0,
  val chatsTotal: Int = 0,
  val statusesTotal: Int = 0,
  val runtimeAvailable: Boolean = false,
  val runtimeMessage: String = "",
  val sseConnected: Boolean = false,
  val startedAtMs: Long = 0L,
  val lastError: String = "",
  val waitingForLink: Boolean = false,
  val pairingState: String = "not_ready", // not_ready | qr_ready | pending_confirmation | paired
  val pairingCodeIssued: Boolean = false,
  val reconnectAttempt: Int = 0,
  val lastPhase: String = "",
  val initError: String = "",
  val lastDisconnectCode: String = "",
  val lastDisconnectSummary: String = "",
  val versionSource: String = "",
  val versionValue: String = "",
  val versionErrorsSummary: String = "",
  val baileysLoaded: Boolean? = null,
  val moduleExportsSummary: String = "",
  val recentDiagSummary: String = "",
  val sseLastPingMs: Long = 0L,
  val sseLastEventMs: Long = 0L,
  val sseReconnectCount: Int = 0,
  val syncUpsertsSeen: Int = 0,
  val syncMessagesStored: Int = 0,
  val syncMessagesSkipped: Int = 0,
  val syncLastMessageSkipReason: String = "",
  val syncLastUpsertAtMs: Long = 0L,
  val syncLastMessageStoredAtMs: Long = 0L,
  val syncStatusesSeen: Int = 0,
  val syncStatusesStored: Int = 0,
  val syncStatusesSkipped: Int = 0,
  val syncLastStatusSkipReason: String = "",
  val syncLastStatusStoredAtMs: Long = 0L,
  val syncStubEventsSeen: Int = 0,
  val syncAppendDropped: Int = 0,
  // Phase B: distinct receive-path observability dimensions
  val lastWsFrameAtMs: Long = 0L,
  val wsFramesSeen: Int = 0,
  val lastBaileysEventAtMs: Long = 0L,
  val baileysEventsSeen: Int = 0,
  val upsertBatchesSeen: Int = 0,
  val upsertBatchesProcessed: Int = 0,
  val lastUpsertProcessedAtMs: Long = 0L,
  val messagesEmitted: Int = 0,
  val lastMessageEmittedAtMs: Long = 0L,
  val pendingUpsertBatches: Int = 0,
  val pendingUpsertMessages: Int = 0,
  val oldestPendingUpsertAtMs: Long = 0L,
  val lastUpsertBatchDurationMs: Long = 0L,
  val maxUpsertBatchDurationMs: Long = 0L,
  val lastUpsertQueueLagMs: Long = 0L,
  val maxUpsertQueueLagMs: Long = 0L,
  val receivedPendingNotifications: Boolean? = null,
  val historySyncCount: Int = 0,
  val lastHistorySyncAtMs: Long = 0L,
  val lastHistorySyncProgress: Int? = null,
  val historySyncIsLatest: Boolean? = null,
  val wsReadyState: Int? = null,
  val sseLatestSeq: Long = 0L,
  val sseOldestSeq: Long = 0L,
)

data class ReceivePathProbeState(
  val active: Boolean = false,
  val startedAtMs: Long = 0L,
  val baseUpsertsSeen: Int = 0,
  val baseMessagesStored: Int = 0,
  val baseMessagesEmitted: Int = 0,
  val baseLatestSeq: Long = 0L,
  val baseUiMessagesSeen: Long = 0L,
  val baseConnectionState: String = "",
  val observedUpsert: Boolean = false,
  val observedStore: Boolean = false,
  val observedNodeEmit: Boolean = false,
  val observedAndroidSse: Boolean = false,
  val observedNativeUi: Boolean = false,
  val lastSuccessfulStage: String = "none", // none | upsert | store | node_emit | android_sse | native_ui
  val warning: String = "",
)

/**
 * Full REST + SSE client for the real wa-toolkit HTTP API bound to 127.0.0.1.
 * Buffers SSE events in memory with a monotonic seq cursor so legacy browsers
 * (including iPad 2 Safari) can poll GET /api/wa/events?since=<seq> reliably.
 */
object WhatsAppApiClient {
  private const val TAG = "WaApiClient"
  private const val CONNECT_TIMEOUT_MS = 4_000
  private const val READ_TIMEOUT_MS = 12_000
  private const val MAX_EVENT_BUFFER = 200

  private val _state = MutableStateFlow(WhatsAppBridgeState())
  val state: StateFlow<WhatsAppBridgeState> = _state.asStateFlow()

  private val _liveEvents =
    MutableSharedFlow<WhatsAppEventItem>(
      extraBufferCapacity = 256,
      onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
  val liveEvents: SharedFlow<WhatsAppEventItem> = _liveEvents.asSharedFlow()

  private val _probeState = MutableStateFlow(ReceivePathProbeState())
  val probeState: StateFlow<ReceivePathProbeState> = _probeState.asStateFlow()

  private val eventLock = Any()
  private val eventBuffer = ArrayDeque<WhatsAppEventItem>()
  private val seqCounter = AtomicLong(0L)
  private val uiMessagesObservedCounter = AtomicLong(0L)

  private class SseWorkerSession(
    val generation: Long,
    val cancelled: AtomicBoolean = AtomicBoolean(false),
    @Volatile var connection: HttpURLConnection? = null,
    @Volatile var thread: Thread? = null,
  )

  private val sseLifecycleLock = Any()
  private val sseReconnectLock = Any()
  private val sseGeneration = AtomicLong(0L)
  @Volatile private var activeSseSession: SseWorkerSession? = null

  // Injectable test hooks for deterministic SSE race & lifecycle verification.
  @Volatile internal var testSseConnectionFactory: ((String) -> HttpURLConnection)? = null
  @Volatile internal var testBeforeSseWorkerFinally: ((generation: Long) -> Unit)? = null
  @Volatile internal var testBeforeSseWorkerCleanup: ((generation: Long) -> Unit)? = null

  internal fun currentSseGenerationForTest(): Long = sseGeneration.get()
  internal fun hasActiveSseSessionForTest(): Boolean =
    synchronized(sseLifecycleLock) { activeSseSession?.let { !it.cancelled.get() } == true }
  internal fun activeSseConnectionForTest(): HttpURLConnection? =
    synchronized(sseLifecycleLock) { activeSseSession?.connection }
  internal fun activeSseThreadForTest(): Thread? =
    synchronized(sseLifecycleLock) { activeSseSession?.thread }

  fun updateEngineState(updater: (WhatsAppBridgeState) -> WhatsAppBridgeState) {
    _state.value = updater(_state.value)
    if (_probeState.value.active) {
      evaluateReceivePathProbe()
    }
  }

  fun resetForTest() {
    stopSse(waitMs = 200L)
    synchronized(eventLock) {
      eventBuffer.clear()
    }
    seqCounter.set(0L)
    uiMessagesObservedCounter.set(0L)
    testSseConnectionFactory = null
    testBeforeSseWorkerFinally = null
    testBeforeSseWorkerCleanup = null
    _probeState.value = ReceivePathProbeState()
    _state.value = WhatsAppBridgeState()
  }

  fun startReceivePathProbe(): ReceivePathProbeState {
    val cur = _state.value
    val latest = seqCounter.get()
    val uiCount = uiMessagesObservedCounter.get()
    val next =
      ReceivePathProbeState(
        active = true,
        startedAtMs = System.currentTimeMillis(),
        baseUpsertsSeen = cur.syncUpsertsSeen,
        baseMessagesStored = cur.syncMessagesStored,
        baseMessagesEmitted = cur.messagesEmitted,
        baseLatestSeq = latest,
        baseUiMessagesSeen = uiCount,
        baseConnectionState = cur.connectionState,
        lastSuccessfulStage = "none",
        warning = "",
      )
    _probeState.value = next
    return next
  }

  fun stopReceivePathProbe(): ReceivePathProbeState {
    val updated = _probeState.value.copy(active = false)
    _probeState.value = updated
    return updated
  }

  fun recordNativeUiMessageObserved() {
    uiMessagesObservedCounter.incrementAndGet()
    if (_probeState.value.active) {
      evaluateReceivePathProbe()
    }
  }

  internal fun evaluateReceivePathProbe(): ReceivePathProbeState {
    var result = _probeState.value
    _probeState.update { p ->
      if (!p.active) {
        result = p
        return@update p
      }
      val b = _state.value
      val latestSeq = seqCounter.get()
      val uiCount = uiMessagesObservedCounter.get()
      val obsUpsert = p.observedUpsert || b.syncUpsertsSeen > p.baseUpsertsSeen || (b.syncLastUpsertAtMs > p.startedAtMs && p.startedAtMs > 0L)
      val obsStore = p.observedStore || b.syncMessagesStored > p.baseMessagesStored || (b.syncLastMessageStoredAtMs > p.startedAtMs && p.startedAtMs > 0L)
      val obsEmit = p.observedNodeEmit || b.messagesEmitted > p.baseMessagesEmitted || (b.lastMessageEmittedAtMs > p.startedAtMs && p.startedAtMs > 0L)
      val obsSse = p.observedAndroidSse || (b.sseLastEventMs > p.startedAtMs && p.startedAtMs > 0L) || latestSeq > p.baseLatestSeq
      val obsUi = p.observedNativeUi || uiCount > p.baseUiMessagesSeen

      val lastStage =
        when {
          obsUi -> "native_ui"
          obsSse -> "android_sse"
          obsEmit -> "node_emit"
          obsStore -> "store"
          obsUpsert -> "upsert"
          else -> "none"
        }
      val warning =
        when {
          b.connectionState == "open" && !obsUpsert ->
            "Socket is open, but no messages.upsert event has been observed yet since the probe started."
          obsUpsert && !obsStore ->
            "Upsert observed, but message was not stored (check skip reason: ${b.syncLastMessageSkipReason.ifBlank { "unknown" }})."
          obsStore && !obsEmit ->
            "Message stored, but Node did not emit a live message event (check silent append or filter)."
          obsEmit && !obsSse ->
            "Node emitted message, but Android SSE has not received it (check SSE connection)."
          obsSse && !obsUi ->
            "Android SSE received event, but native UI did not observe a message event."
          else -> ""
        }
      val next =
        p.copy(
          observedUpsert = obsUpsert,
          observedStore = obsStore,
          observedNodeEmit = obsEmit,
          observedAndroidSse = obsSse,
          observedNativeUi = obsUi,
          lastSuccessfulStage = lastStage,
          warning = warning,
        )
      result = next
      next
    }
    return result
  }

  // ── Low-level Authenticated Loopback Requests ─────────────────────────────

  fun requestJson(
    context: Context,
    method: String,
    pathWithQuery: String,
    jsonBody: String? = null,
    requireAuth: Boolean = true,
    readTimeoutMs: Int = READ_TIMEOUT_MS,
  ): Pair<Int, String> {
    val base = WhatsAppKeystoreManager.baseUrl(context)
    val safePath = if (pathWithQuery.startsWith("/")) pathWithQuery else "/$pathWithQuery"
    val fullUrl = "$base$safePath"
    var conn: HttpURLConnection? = null
    return try {
      conn = (URL(fullUrl).openConnection() as HttpURLConnection).apply {
        requestMethod = method
        connectTimeout = CONNECT_TIMEOUT_MS
        readTimeout = readTimeoutMs
        setRequestProperty("Accept", "application/json")
        if (requireAuth) {
          val apiKey = WhatsAppKeystoreManager.getOrCreateApiKey(context)
          setRequestProperty("Authorization", "Bearer $apiKey")
        }
        if (jsonBody != null && (method == "POST" || method == "PUT")) {
          doOutput = true
          setRequestProperty("Content-Type", "application/json; charset=utf-8")
          val bytes = jsonBody.toByteArray(StandardCharsets.UTF_8)
          outputStream.use { it.write(bytes) }
        }
      }
      val code = conn.responseCode
      val stream = if (code in 200..399) conn.inputStream else conn.errorStream
      val text = stream?.bufferedReader(StandardCharsets.UTF_8)?.use { it.readText() }.orEmpty()
      code to text
    } catch (e: Exception) {
      val msg = (e.localizedMessage ?: "Loopback connection refused").replace("\"", "'")
      503 to """{"error":{"code":"ENGINE_OFFLINE","message":"$msg"}}"""
    } finally {
      runCatching { conn?.disconnect() }
    }
  }

  fun streamMediaTo(context: Context, mediaRelPath: String, out: OutputStream): Pair<Int, String> {
    val decodedParts = WhatsAppOfflineStore.decodeAndValidateMediaSegments(mediaRelPath)
      ?: return 403 to "application/octet-stream"
    val decodedRel = decodedParts.joinToString("/")
    val encoded =
      decodedParts.joinToString("/") { decoded ->
        URLEncoder.encode(decoded, "UTF-8").replace("+", "%20")
      }
    val fullUrl = "${WhatsAppKeystoreManager.baseUrl(context)}/v1/media/$encoded"
    var conn: HttpURLConnection? = null
    return try {
      val apiKey = WhatsAppKeystoreManager.getOrCreateApiKey(context)
      conn = (URL(fullUrl).openConnection() as HttpURLConnection).apply {
        requestMethod = "GET"
        connectTimeout = CONNECT_TIMEOUT_MS
        readTimeout = 30_000
        setRequestProperty("Authorization", "Bearer $apiKey")
      }
      val code = conn.responseCode
      val ctype = conn.contentType ?: "application/octet-stream"
      if (code in 200..299) {
        conn.inputStream.use { input ->
          val buf = ByteArray(16 * 1024)
          while (true) {
            val n = input.read(buf)
            if (n < 0) break
            out.write(buf, 0, n)
          }
          out.flush()
        }
        return code to ctype
      }
      if (code == 404 || code == 503) {
        val offlineFile = WhatsAppOfflineStore.resolveOfflineMediaFile(context, decodedRel)
        if (offlineFile != null) {
          offlineFile.inputStream().use { input ->
            val buf = ByteArray(16 * 1024)
            while (true) {
              val n = input.read(buf)
              if (n < 0) break
              out.write(buf, 0, n)
            }
            out.flush()
          }
          return 200 to WhatsAppOfflineStore.guessMimeType(offlineFile)
        }
      }
      code to ctype
    } catch (_: Exception) {
      val offlineFile = WhatsAppOfflineStore.resolveOfflineMediaFile(context, decodedRel)
      if (offlineFile != null) {
        runCatching {
          offlineFile.inputStream().use { input ->
            val buf = ByteArray(16 * 1024)
            while (true) {
              val n = input.read(buf)
              if (n < 0) break
              out.write(buf, 0, n)
            }
            out.flush()
          }
        }.onSuccess {
          return 200 to WhatsAppOfflineStore.guessMimeType(offlineFile)
        }
      }
      503 to "application/json; charset=utf-8"
    } finally {
      runCatching { conn?.disconnect() }
    }
  }

  // ── Typed wa-toolkit API Methods (Exact 1:1 Endpoint Mapping) ─────────────

  fun checkHealth(context: Context): Boolean {
    val (code, body) = requestJson(context, "GET", "/health", requireAuth = false)
    return code in 200..299 && body.contains("\"ok\"")
  }

  private fun optNullableString(obj: JSONObject?, key: String): String {
    if (obj == null || !obj.has(key) || obj.isNull(key)) return ""
    return obj.optString(key, "").trim()
  }

  internal fun formatVersionSummary(obj: JSONObject?): Pair<String, String> {
    if (obj == null || !obj.has("version") || obj.isNull("version")) return "" to ""
    val v = obj.optJSONObject("version") ?: return "" to ""
    val source = optNullableString(v, "source")
    val verArr = v.optJSONArray("version")
    val verStr =
      if (verArr != null && verArr.length() > 0) {
        (0 until verArr.length()).joinToString(".") { verArr.optInt(it, 0).toString() }
      } else {
        ""
      }
    return source to verStr
  }

  internal fun formatLastDisconnect(obj: JSONObject?): Pair<String, String> {
    if (obj == null || !obj.has("lastDisconnect") || obj.isNull("lastDisconnect")) return "" to ""
    val ld = obj.optJSONObject("lastDisconnect") ?: return "" to ""
    val code = if (ld.has("code") && !ld.isNull("code")) ld.opt("code")?.toString().orEmpty() else ""
    val reason = optNullableString(ld, "reason")
    val errName = optNullableString(ld, "errName")
    val errCode = optNullableString(ld, "errCode")
    val msg = optNullableString(ld, "message")
    val data = optNullableString(ld, "data")
    val fatal = ld.optBoolean("fatal", false)
    val retrying = ld.optBoolean("retryingFallback", false)
    val parts = mutableListOf<String>()
    if (code.isNotBlank()) parts.add("code=$code")
    if (reason.isNotBlank()) parts.add("reason=$reason")
    if (errCode.isNotBlank() && errCode != code) parts.add("errCode=$errCode")
    if (errName.isNotBlank() && errName != "Error") parts.add("errName=$errName")
    if (fatal) parts.add("fatal=true")
    if (retrying) parts.add("retryingFallback=true")
    val head = parts.joinToString(", ")
    val body = msg.ifBlank { data }
    val summary =
      when {
        head.isNotBlank() && body.isNotBlank() -> "$head: $body"
        head.isNotBlank() -> head
        else -> body
      }
    return code to summary
  }

  internal fun formatVersionErrors(obj: JSONObject?): String {
    val arr = obj?.optJSONArray("versionErrors") ?: return ""
    if (arr.length() == 0) return ""
    val lines = ArrayList<String>(arr.length())
    for (i in 0 until arr.length()) {
      val e = arr.optJSONObject(i) ?: continue
      val src = optNullableString(e, "source").ifBlank { "unknown" }
      val code = optNullableString(e, "code")
      val msg = optNullableString(e, "message")
      val codePart = if (code.isNotBlank()) " [$code]" else ""
      lines.add("$src$codePart: $msg")
    }
    return lines.joinToString("; ")
  }

  internal fun formatModuleExports(obj: JSONObject?): String {
    val info = obj?.optJSONObject("moduleInfo") ?: return ""
    val keys = info.keys()
    val missing = mutableListOf<String>()
    var present = 0
    while (keys.hasNext()) {
      val k = keys.next()
      if (info.optBoolean(k, false)) present++ else missing.add(k)
    }
    return if (missing.isEmpty()) "ok ($present exports present)" else "missing: ${missing.joinToString(", ")}"
  }

  internal fun formatRecentDiag(obj: JSONObject?): String {
    val arr = obj?.optJSONArray("recentDiag") ?: return ""
    if (arr.length() == 0) return ""
    val lines = ArrayList<String>(arr.length())
    val start = (arr.length() - 8).coerceAtLeast(0)
    for (i in start until arr.length()) {
      val e = arr.optJSONObject(i) ?: continue
      val stage = optNullableString(e, "stage").ifBlank { "info" }
      val detail = optNullableString(e, "detail")
      lines.add(if (detail.isNotBlank()) "$stage: $detail" else stage)
    }
    return lines.joinToString("\n")
  }

  internal fun applyStatusJson(obj: JSONObject, engineStateOverride: String? = "running") {
    val contacts = obj.optJSONObject("contacts")
    val nextConnState = optNullableString(obj, "state")
    val serverLastError = optNullableString(obj, "lastError")
    val waitingForLink = obj.optBoolean("waitingForLink", nextConnState == "qr")
    val pairingCodeIssued = obj.optBoolean("pairingCodeIssued", !obj.isNull("pairing"))
    val derivedPairingState =
      when {
        nextConnState == "open" -> "paired"
        pairingCodeIssued -> "pending_confirmation"
        waitingForLink || nextConnState == "qr" -> "qr_ready"
        else -> "not_ready"
      }
    val pairingState = optNullableString(obj, "pairingState").ifBlank { derivedPairingState }
    val (verSource, verValue) = formatVersionSummary(obj)
    val (discCode, discSummary) = formatLastDisconnect(obj)
    val versionErrors = formatVersionErrors(obj)
    val moduleExports = formatModuleExports(obj)
    val recentDiag = formatRecentDiag(obj)
    val initError = optNullableString(obj, "initError")
    val lastPhase = optNullableString(obj, "lastPhase")
    val baileysLoaded = if (obj.has("baileysLoaded") && !obj.isNull("baileysLoaded")) obj.optBoolean("baileysLoaded") else null
    val hasExplicitLastError = obj.has("lastError")

    val syncDiag = obj.optJSONObject("syncDiag")
    val topLastWsFrameAt = obj.optLong("lastWsFrameAt", 0L)
    val topLastBaileysEventAt = obj.optLong("lastBaileysEventAt", 0L)
    val topPendingNotif =
      if (obj.has("receivedPendingNotifications") && !obj.isNull("receivedPendingNotifications")) {
        obj.optBoolean("receivedPendingNotifications")
      } else {
        null
      }
    val topWsReadyState =
      if (obj.has("wsReadyState") && !obj.isNull("wsReadyState")) {
        obj.optInt("wsReadyState")
      } else {
        null
      }
    val diagPendingNotif =
      if (syncDiag != null && syncDiag.has("receivedPendingNotifications") && !syncDiag.isNull("receivedPendingNotifications")) {
        syncDiag.optBoolean("receivedPendingNotifications")
      } else {
        topPendingNotif
      }
    val diagHistoryProgress =
      if (syncDiag != null && syncDiag.has("lastHistorySyncProgress") && !syncDiag.isNull("lastHistorySyncProgress")) {
        syncDiag.optInt("lastHistorySyncProgress")
      } else {
        null
      }
    val diagHistoryLatest =
      if (syncDiag != null && syncDiag.has("historySyncIsLatest") && !syncDiag.isNull("historySyncIsLatest")) {
        syncDiag.optBoolean("historySyncIsLatest")
      } else {
        null
      }

    updateEngineState { cur ->
      val resolvedConn = nextConnState.ifBlank { cur.connectionState }
      val resolvedLastError =
        when {
          serverLastError.isNotBlank() -> serverLastError
          resolvedConn == "open" -> ""
          hasExplicitLastError && obj.isNull("lastError") -> if (cur.lastError.isNotBlank() && resolvedConn == "closed") cur.lastError else ""
          else -> cur.lastError
        }
      val resolvedWsFrameAt =
        syncDiag?.optLong("lastWsFrameAt", 0L)?.takeIf { it > 0L }
          ?: topLastWsFrameAt.takeIf { it > 0L }
          ?: cur.lastWsFrameAtMs
      val resolvedBaileysEventAt =
        syncDiag?.optLong("lastBaileysEventAt", 0L)?.takeIf { it > 0L }
          ?: topLastBaileysEventAt.takeIf { it > 0L }
          ?: cur.lastBaileysEventAtMs
      cur.copy(
        engineState = engineStateOverride ?: cur.engineState,
        connectionState = resolvedConn,
        phoneNumber = optNullableString(obj, "phone").ifBlank { optNullableString(obj, "number").ifBlank { cur.phoneNumber } },
        contactsTotal = contacts?.optInt("total", obj.optInt("contactsTotal", cur.contactsTotal)) ?: cur.contactsTotal,
        contactsSaved = contacts?.optInt("saved", obj.optInt("contactsSaved", cur.contactsSaved)) ?: cur.contactsSaved,
        lastError = resolvedLastError,
        waitingForLink = waitingForLink,
        pairingState = pairingState,
        pairingCodeIssued = pairingCodeIssued,
        reconnectAttempt = if (obj.has("reconnectAttempt") && !obj.isNull("reconnectAttempt")) obj.optInt("reconnectAttempt", cur.reconnectAttempt) else cur.reconnectAttempt,
        lastPhase = lastPhase.ifBlank { cur.lastPhase },
        initError = initError.ifBlank { if (resolvedConn == "open") "" else cur.initError },
        lastDisconnectCode = discCode.ifBlank { if (resolvedConn == "open") "" else cur.lastDisconnectCode },
        lastDisconnectSummary = discSummary.ifBlank { if (resolvedConn == "open") "" else cur.lastDisconnectSummary },
        versionSource = verSource.ifBlank { cur.versionSource },
        versionValue = verValue.ifBlank { cur.versionValue },
        versionErrorsSummary = versionErrors.ifBlank { if (resolvedConn == "open") "" else cur.versionErrorsSummary },
        baileysLoaded = baileysLoaded ?: cur.baileysLoaded,
        moduleExportsSummary = moduleExports.ifBlank { cur.moduleExportsSummary },
        recentDiagSummary = recentDiag.ifBlank { cur.recentDiagSummary },
        syncUpsertsSeen = syncDiag?.optInt("upsertsSeen", cur.syncUpsertsSeen) ?: cur.syncUpsertsSeen,
        syncMessagesStored = syncDiag?.optInt("messagesStored", cur.syncMessagesStored) ?: cur.syncMessagesStored,
        syncMessagesSkipped = syncDiag?.optInt("messagesSkipped", cur.syncMessagesSkipped) ?: cur.syncMessagesSkipped,
        syncLastMessageSkipReason = if (syncDiag != null) optNullableString(syncDiag, "lastMessageSkipReason").ifBlank { cur.syncLastMessageSkipReason } else cur.syncLastMessageSkipReason,
        syncLastUpsertAtMs = syncDiag?.optLong("lastUpsertAt", cur.syncLastUpsertAtMs) ?: cur.syncLastUpsertAtMs,
        syncLastMessageStoredAtMs = syncDiag?.optLong("lastMessageStoredAt", cur.syncLastMessageStoredAtMs) ?: cur.syncLastMessageStoredAtMs,
        syncStatusesSeen = syncDiag?.optInt("statusesSeen", cur.syncStatusesSeen) ?: cur.syncStatusesSeen,
        syncStatusesStored = syncDiag?.optInt("statusesStored", cur.syncStatusesStored) ?: cur.syncStatusesStored,
        syncStatusesSkipped = syncDiag?.optInt("statusesSkipped", cur.syncStatusesSkipped) ?: cur.syncStatusesSkipped,
        syncLastStatusSkipReason = if (syncDiag != null) optNullableString(syncDiag, "lastStatusSkipReason").ifBlank { cur.syncLastStatusSkipReason } else cur.syncLastStatusSkipReason,
        syncLastStatusStoredAtMs = syncDiag?.optLong("lastStatusStoredAt", cur.syncLastStatusStoredAtMs) ?: cur.syncLastStatusStoredAtMs,
        syncStubEventsSeen = syncDiag?.optInt("stubEventsSeen", cur.syncStubEventsSeen) ?: cur.syncStubEventsSeen,
        syncAppendDropped = syncDiag?.optInt("appendWindowDropped", cur.syncAppendDropped) ?: cur.syncAppendDropped,
        lastWsFrameAtMs = resolvedWsFrameAt,
        wsFramesSeen = syncDiag?.optInt("wsFramesSeen", cur.wsFramesSeen) ?: cur.wsFramesSeen,
        lastBaileysEventAtMs = resolvedBaileysEventAt,
        baileysEventsSeen = syncDiag?.optInt("baileysEventsSeen", cur.baileysEventsSeen) ?: cur.baileysEventsSeen,
        upsertBatchesSeen = syncDiag?.optInt("upsertBatchesSeen", cur.upsertBatchesSeen) ?: cur.upsertBatchesSeen,
        upsertBatchesProcessed = syncDiag?.optInt("upsertBatchesProcessed", cur.upsertBatchesProcessed) ?: cur.upsertBatchesProcessed,
        lastUpsertProcessedAtMs = syncDiag?.optLong("lastUpsertProcessedAt", cur.lastUpsertProcessedAtMs) ?: cur.lastUpsertProcessedAtMs,
        messagesEmitted = syncDiag?.optInt("messagesEmitted", cur.messagesEmitted) ?: cur.messagesEmitted,
        lastMessageEmittedAtMs = syncDiag?.optLong("lastMessageEmittedAt", cur.lastMessageEmittedAtMs) ?: cur.lastMessageEmittedAtMs,
        pendingUpsertBatches = syncDiag?.optInt("pendingUpsertBatches", cur.pendingUpsertBatches) ?: cur.pendingUpsertBatches,
        pendingUpsertMessages = syncDiag?.optInt("pendingUpsertMessages", cur.pendingUpsertMessages) ?: cur.pendingUpsertMessages,
        oldestPendingUpsertAtMs = syncDiag?.optLong("oldestPendingUpsertAt", cur.oldestPendingUpsertAtMs) ?: cur.oldestPendingUpsertAtMs,
        lastUpsertBatchDurationMs = syncDiag?.optLong("lastUpsertBatchDurationMs", cur.lastUpsertBatchDurationMs) ?: cur.lastUpsertBatchDurationMs,
        maxUpsertBatchDurationMs = syncDiag?.optLong("maxUpsertBatchDurationMs", cur.maxUpsertBatchDurationMs) ?: cur.maxUpsertBatchDurationMs,
        lastUpsertQueueLagMs = syncDiag?.optLong("lastUpsertQueueLagMs", cur.lastUpsertQueueLagMs) ?: cur.lastUpsertQueueLagMs,
        maxUpsertQueueLagMs = syncDiag?.optLong("maxUpsertQueueLagMs", cur.maxUpsertQueueLagMs) ?: cur.maxUpsertQueueLagMs,
        receivedPendingNotifications = diagPendingNotif ?: cur.receivedPendingNotifications,
        historySyncCount = syncDiag?.optInt("historySyncCount", cur.historySyncCount) ?: cur.historySyncCount,
        lastHistorySyncAtMs = syncDiag?.optLong("lastHistorySyncAt", cur.lastHistorySyncAtMs) ?: cur.lastHistorySyncAtMs,
        lastHistorySyncProgress = diagHistoryProgress ?: cur.lastHistorySyncProgress,
        historySyncIsLatest = diagHistoryLatest ?: cur.historySyncIsLatest,
        wsReadyState = topWsReadyState ?: cur.wsReadyState,
      )
    }
  }

  fun fetchStatus(context: Context): Pair<Int, String> {
    val (code, body) = requestJson(context, "GET", "/v1/status")
    if (code in 200..299) {
      runCatching {
        applyStatusJson(JSONObject(body), engineStateOverride = "running")
      }
    }
    return code to body
  }

  fun fetchQr(context: Context): Pair<Int, String> = requestJson(context, "GET", "/v1/qr")

  fun requestPairingCode(context: Context, number: String): Pair<Int, String> =
    requestJson(context, "POST", "/v1/pair", JSONObject().put("number", number).toString())

  fun pauseEngine(context: Context): Pair<Int, String> =
    requestJson(context, "POST", "/__android/pause", "{}")

  fun resumeEngine(context: Context): Pair<Int, String> =
    requestJson(context, "POST", "/__android/resume", "{}")

  fun recoverEngine(context: Context): Pair<Int, String> =
    requestJson(context, "POST", "/__android/recover", "{}", readTimeoutMs = 20_000)

  private fun isOfflineResponse(code: Int, body: String): Boolean =
    code == 503 && body.contains("ENGINE_OFFLINE")

  fun logout(context: Context): Pair<Int, String> {
    val res = requestJson(context, "POST", "/v1/logout", JSONObject().put("confirm", true).toString())
    if (res.first in 200..299) {
      WhatsAppOfflineStore.clearAll(context)
      updateEngineState {
        it.copy(
          connectionState = "logged_out",
          phoneNumber = "",
          contactsTotal = 0,
          contactsSaved = 0,
          chatsTotal = 0,
          statusesTotal = 0,
        )
      }
    }
    return res
  }

  fun listContacts(context: Context, search: String = "", savedOnly: Boolean? = null, limit: Int = 100, offset: Int = 0): Pair<Int, String> {
    val params = ArrayList<String>()
    if (search.isNotBlank()) params.add("search=${URLEncoder.encode(search, "UTF-8")}")
    if (savedOnly != null) params.add("saved=$savedOnly")
    params.add("limit=$limit")
    params.add("offset=$offset")
    val res = requestJson(context, "GET", "/v1/contacts?${params.joinToString("&")}")
    if (res.first in 200..299 && search.isBlank() && savedOnly == null && offset == 0) {
      WhatsAppOfflineStore.saveContacts(context, res.second)
    } else if (isOfflineResponse(res.first, res.second)) {
      WhatsAppOfflineStore.loadContactsJson(context, search, savedOnly, limit, offset)?.let { return 200 to it }
    }
    return res
  }

  fun getContact(context: Context, jid: String, picture: Boolean = false): Pair<Int, String> {
    val enc = URLEncoder.encode(jid, "UTF-8")
    return requestJson(context, "GET", "/v1/contacts/$enc${if (picture) "?picture=true" else ""}")
  }

  fun syncContacts(context: Context): Pair<Int, String> =
    requestJson(context, "POST", "/v1/contacts/sync", "{}")

  fun checkNumbers(context: Context, numbers: List<String>): Pair<Int, String> =
    requestJson(context, "POST", "/v1/contacts/check", JSONObject().put("numbers", JSONArray(numbers)).toString())

  fun listChats(context: Context, limit: Int = 100, offset: Int = 0): Pair<Int, String> {
    val res = requestJson(context, "GET", "/v1/chats?limit=$limit&offset=$offset")
    if (res.first in 200..299) {
      if (offset == 0) {
        WhatsAppOfflineStore.saveChats(context, res.second)
      }
      runCatching {
        val total = JSONObject(res.second).optInt("total", 0)
        updateEngineState { it.copy(chatsTotal = total) }
      }
      return res
    }
    if (isOfflineResponse(res.first, res.second)) {
      val cached = WhatsAppOfflineStore.loadChatsJson(context, limit, offset)
      if (cached != null) {
        runCatching {
          val total = JSONObject(cached).optInt("total", 0)
          updateEngineState { it.copy(chatsTotal = total) }
        }
        return 200 to cached
      }
    }
    return res
  }

  fun listMessages(context: Context, jid: String, limit: Int = 50, before: String? = null): Pair<Int, String> {
    val enc = URLEncoder.encode(jid, "UTF-8")
    val beforeQ = if (!before.isNullOrBlank()) "&before=${URLEncoder.encode(before, "UTF-8")}" else ""
    val res = requestJson(context, "GET", "/v1/chats/$enc/messages?limit=$limit$beforeQ")
    if (res.first in 200..299 && before.isNullOrBlank()) {
      WhatsAppOfflineStore.saveMessages(context, jid, res.second)
      return res
    }
    if (isOfflineResponse(res.first, res.second)) {
      WhatsAppOfflineStore.loadMessagesJson(context, jid, limit, before)?.let { return 200 to it }
    }
    return res
  }

  fun markRead(context: Context, jid: String, ids: List<String>? = null): Pair<Int, String> {
    val enc = URLEncoder.encode(jid, "UTF-8")
    val body = JSONObject()
    if (!ids.isNullOrEmpty()) body.put("ids", JSONArray(ids))
    return requestJson(context, "POST", "/v1/chats/$enc/read", body.toString())
  }

  fun setPresence(context: Context, jid: String, state: String): Pair<Int, String> {
    val enc = URLEncoder.encode(jid, "UTF-8")
    return requestJson(context, "POST", "/v1/chats/$enc/presence", JSONObject().put("state", state).toString())
  }

  fun sendMessage(context: Context, bodyJson: String): Pair<Int, String> =
    requestJson(context, "POST", "/v1/messages", bodyJson, readTimeoutMs = 60_000)

  fun reactMessage(context: Context, id: String, chat: String, emoji: String): Pair<Int, String> =
    requestJson(
      context,
      "POST",
      "/v1/messages/${URLEncoder.encode(id, "UTF-8")}/react",
      JSONObject().put("chat", chat).put("emoji", emoji).toString(),
    )

  fun editMessage(context: Context, id: String, chat: String, text: String): Pair<Int, String> =
    requestJson(
      context,
      "POST",
      "/v1/messages/${URLEncoder.encode(id, "UTF-8")}/edit",
      JSONObject().put("chat", chat).put("text", text).toString(),
    )

  fun downloadMessageMedia(context: Context, id: String, chat: String): Pair<Int, String> =
    requestJson(
      context,
      "POST",
      "/v1/messages/${URLEncoder.encode(id, "UTF-8")}/download",
      JSONObject().put("chat", chat).toString(),
    )

  fun deleteMessage(context: Context, id: String, chat: String): Pair<Int, String> =
    requestJson(
      context,
      "DELETE",
      "/v1/messages/${URLEncoder.encode(id, "UTF-8")}?chat=${URLEncoder.encode(chat, "UTF-8")}",
    )

  fun listStatuses(context: Context, poster: String? = null): Pair<Int, String> {
    val q = if (!poster.isNullOrBlank()) "?poster=${URLEncoder.encode(poster, "UTF-8")}" else ""
    val res = requestJson(context, "GET", "/v1/statuses$q")
    if (res.first in 200..299) {
      if (poster.isNullOrBlank()) {
        WhatsAppOfflineStore.saveStatuses(context, res.second)
      }
      runCatching {
        val count = JSONObject(res.second).optJSONArray("statuses")?.length() ?: 0
        updateEngineState { it.copy(statusesTotal = count) }
      }
      return res
    }
    if (isOfflineResponse(res.first, res.second)) {
      val cached = WhatsAppOfflineStore.loadStatusesJson(context, poster)
      if (cached != null) {
        runCatching {
          val count = JSONObject(cached).optJSONArray("statuses")?.length() ?: 0
          updateEngineState { it.copy(statusesTotal = count) }
        }
        return 200 to cached
      }
    }
    return res
  }

  fun postStatus(context: Context, bodyJson: String): Pair<Int, String> =
    requestJson(context, "POST", "/v1/statuses", bodyJson, readTimeoutMs = 60_000)

  fun viewStatus(context: Context, id: String, poster: String? = null): Pair<Int, String> {
    val body = JSONObject()
    if (!poster.isNullOrBlank()) body.put("poster", poster)
    return requestJson(context, "POST", "/v1/statuses/${URLEncoder.encode(id, "UTF-8")}/view", body.toString())
  }

  fun reactStatus(context: Context, id: String, poster: String?, emoji: String): Pair<Int, String> {
    val body = JSONObject().put("emoji", emoji)
    if (!poster.isNullOrBlank()) body.put("poster", poster)
    return requestJson(context, "POST", "/v1/statuses/${URLEncoder.encode(id, "UTF-8")}/react", body.toString())
  }

  fun downloadStatusMedia(context: Context, id: String, poster: String? = null): Pair<Int, String> {
    val body = JSONObject()
    if (!poster.isNullOrBlank()) body.put("poster", poster)
    return requestJson(context, "POST", "/v1/statuses/${URLEncoder.encode(id, "UTF-8")}/download", body.toString())
  }

  fun deleteStatus(context: Context, id: String): Pair<Int, String> =
    requestJson(context, "DELETE", "/v1/statuses/${URLEncoder.encode(id, "UTF-8")}")

  // ── SSE Stream Client + Legacy-Safe Poll Buffer ───────────────────────────

  private fun isSessionCurrent(session: SseWorkerSession): Boolean =
    !session.cancelled.get() && sseGeneration.get() == session.generation && activeSseSession === session

  fun startSse(context: Context) {
    val appCtx = context.applicationContext
    val session: SseWorkerSession
    synchronized(sseLifecycleLock) {
      val existing = activeSseSession
      if (existing != null && !existing.cancelled.get() && existing.thread?.isAlive == true) {
        return
      }
      val gen = sseGeneration.incrementAndGet()
      session = SseWorkerSession(generation = gen)
      activeSseSession = session
      val worker =
        Thread(
          { runSseWorker(appCtx, session) },
          "wa-sse-client-$gen",
        )
      worker.isDaemon = true
      session.thread = worker
      worker.start()
    }
  }

  private fun runSseWorker(appCtx: Context, session: SseWorkerSession) {
    var backoffMs = 1_000L
    var everConnected = false
    try {
      while (isSessionCurrent(session)) {
        var localConn: HttpURLConnection? = null
        try {
          val url = "${WhatsAppKeystoreManager.baseUrl(appCtx)}/v1/events"
          val factory = testSseConnectionFactory
          val conn =
            if (factory != null) {
              factory(url)
            } else {
              val apiKey = WhatsAppKeystoreManager.getOrCreateApiKey(appCtx)
              (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = 38_000 // Server pings every 15s; 38s silence catches half-open loopback sockets
                useCaches = false
                setRequestProperty("Accept", "text/event-stream")
                setRequestProperty("Cache-Control", "no-cache")
                setRequestProperty("Authorization", "Bearer $apiKey")
              }
            }
          localConn = conn
          synchronized(sseLifecycleLock) {
            if (!isSessionCurrent(session)) {
              runCatching { conn.disconnect() }
              return
            }
            session.connection = conn
          }
          if (conn.responseCode !in 200..299) {
            throw IllegalStateException("SSE HTTP ${conn.responseCode}")
          }
          if (!isSessionCurrent(session)) break
          backoffMs = 1_000L
          val isReconnect = everConnected
          everConnected = true
          val nowConnected = System.currentTimeMillis()
          synchronized(sseLifecycleLock) {
            if (isSessionCurrent(session)) {
              updateEngineState {
                it.copy(
                  sseConnected = true,
                  sseLastPingMs = nowConnected,
                  sseReconnectCount = if (isReconnect) it.sseReconnectCount + 1 else it.sseReconnectCount,
                )
              }
            }
          }
          if (isReconnect && isSessionCurrent(session)) {
            recordSseEvent("sse-reconnected", "{}")
          }
          BufferedReader(InputStreamReader(conn.inputStream, StandardCharsets.UTF_8)).use { reader ->
            var currentEvent = "message"
            val dataLines = StringBuilder()
            while (isSessionCurrent(session)) {
              val line = reader.readLine() ?: break
              if (!isSessionCurrent(session)) break
              when {
                line.startsWith(":") -> {
                  val pingAt = System.currentTimeMillis()
                  synchronized(sseLifecycleLock) {
                    if (isSessionCurrent(session)) {
                      updateEngineState { it.copy(sseLastPingMs = pingAt) }
                    }
                  }
                }
                line.startsWith("event:") -> currentEvent = line.substring(6).trim()
                line.startsWith("data:") -> {
                  if (dataLines.isNotEmpty()) dataLines.append('\n')
                  dataLines.append(line.substring(5).trim())
                }
                line.isEmpty() -> {
                  if (dataLines.isNotEmpty()) {
                    val evAt = System.currentTimeMillis()
                    val payload = dataLines.toString()
                    val evName = currentEvent
                    dataLines.setLength(0)
                    currentEvent = "message"
                    if (isSessionCurrent(session)) {
                      synchronized(sseLifecycleLock) {
                        if (isSessionCurrent(session)) {
                          updateEngineState { it.copy(sseLastEventMs = evAt, sseLastPingMs = evAt) }
                        }
                      }
                      recordSseEvent(evName, payload)
                    }
                  }
                }
              }
            }
          }
        } catch (e: Exception) {
          if (isSessionCurrent(session)) {
            Log.d(TAG, "SSE disconnected (gen=${session.generation}): ${e.message}")
          }
        } finally {
          testBeforeSseWorkerFinally?.invoke(session.generation)
          runCatching { localConn?.disconnect() }
          synchronized(sseLifecycleLock) {
            // Only clear this worker's own connection reference — never another generation's.
            if (session.connection === localConn) {
              session.connection = null
            }
            if (isSessionCurrent(session)) {
              updateEngineState { it.copy(sseConnected = false) }
            }
          }
        }
        if (isSessionCurrent(session)) {
          try {
            Thread.sleep(backoffMs)
          } catch (_: InterruptedException) {
            break
          }
          backoffMs = (backoffMs * 2L).coerceAtMost(5_000L)
        }
      }
    } finally {
      testBeforeSseWorkerCleanup?.invoke(session.generation)
      synchronized(sseLifecycleLock) {
        if (activeSseSession === session && sseGeneration.get() == session.generation) {
          activeSseSession = null
          updateEngineState { it.copy(sseConnected = false) }
        }
      }
    }
  }

  fun stopSse(waitMs: Long = 0L) {
    val old: SseWorkerSession?
    synchronized(sseLifecycleLock) {
      sseGeneration.incrementAndGet()
      old = activeSseSession
      activeSseSession = null
      old?.cancelled?.set(true)
      updateEngineState { it.copy(sseConnected = false) }
    }
    if (old != null) {
      val connToClose = old.connection
      old.connection = null
      runCatching { connToClose?.disconnect() }
      old.thread?.interrupt()
      if (waitMs > 0L && old.thread !== Thread.currentThread()) {
        runCatching { old.thread?.join(waitMs) }
      }
    }
  }

  fun reconnectSse(context: Context) {
    synchronized(sseReconnectLock) {
      stopSse(waitMs = 150L)
      startSse(context)
    }
  }

  internal fun recordSseEvent(eventName: String, dataJson: String) {
    val seq: Long
    val item: WhatsAppEventItem
    val oldest: Long
    synchronized(eventLock) {
      seq = seqCounter.incrementAndGet()
      item = WhatsAppEventItem(seq, eventName, dataJson, System.currentTimeMillis())
      eventBuffer.addLast(item)
      while (eventBuffer.size > MAX_EVENT_BUFFER) {
        eventBuffer.removeFirst()
      }
      oldest = eventBuffer.firstOrNull()?.seq ?: seq
    }
    updateEngineState { cur ->
      if (seq >= cur.sseLatestSeq) {
        cur.copy(sseLatestSeq = seq, sseOldestSeq = oldest)
      } else {
        cur
      }
    }
    _liveEvents.tryEmit(item)
    when (eventName) {
      "message", "message-edited", "message-deleted", "reaction", "message-status", "status" -> {
        updateEngineState { cur ->
          val promotedConn =
            if (cur.connectionState == "idle" || cur.connectionState == "closed" || cur.connectionState == "connecting") {
              "open"
            } else {
              cur.connectionState
            }
          cur.copy(
            engineState = if (cur.engineState == "stopped") cur.engineState else "running",
            connectionState = promotedConn,
          )
        }
      }
      "ready", "open" -> {
        runCatching {
          val obj = JSONObject(dataJson)
          if (eventName == "ready") {
            applyStatusJson(obj, engineStateOverride = null)
          } else {
            updateEngineState {
              it.copy(
                connectionState = optNullableString(obj, "state").ifBlank { "open" },
                pairingState = "paired",
                waitingForLink = false,
                phoneNumber = optNullableString(obj, "phone").ifBlank { optNullableString(obj, "number").ifBlank { it.phoneNumber } },
                lastError = "",
                lastDisconnectCode = "",
                lastDisconnectSummary = "",
                initError = "",
                reconnectAttempt = 0,
              )
            }
          }
        }
      }
      "close" -> {
        runCatching {
          val obj = if (dataJson.trim().startsWith("{")) JSONObject(dataJson) else JSONObject()
          val code = if (obj.has("code") && !obj.isNull("code")) obj.opt("code")?.toString().orEmpty() else ""
          val reason = optNullableString(obj, "reason")
          val errName = optNullableString(obj, "errName")
          val errCode = optNullableString(obj, "errCode")
          val msg = optNullableString(obj, "message")
          val fatal = obj.optBoolean("fatal", false)
          val retrying = obj.optBoolean("retryingFallback", false)
          val parts = mutableListOf<String>()
          if (code.isNotBlank()) parts.add("code=$code")
          if (reason.isNotBlank()) parts.add("reason=$reason")
          if (errCode.isNotBlank() && errCode != code) parts.add("errCode=$errCode")
          if (errName.isNotBlank() && errName != "Error") parts.add("errName=$errName")
          if (fatal) parts.add("fatal=true")
          if (retrying) parts.add("retryingFallback=true")
          val head = parts.joinToString(", ")
          val summary =
            when {
              head.isNotBlank() && msg.isNotBlank() -> "$head: $msg"
              head.isNotBlank() -> head
              msg.isNotBlank() -> msg
              else -> "closed without detail"
            }
          updateEngineState {
            it.copy(
              connectionState = "closed",
              waitingForLink = false,
              pairingState = "not_ready",
              lastPhase = "closed",
              lastDisconnectCode = code.ifBlank { it.lastDisconnectCode },
              lastDisconnectSummary = summary,
              lastError = msg.ifBlank { "Connection closed ($summary)" },
            )
          }
        }.onFailure {
          updateEngineState { cur -> cur.copy(connectionState = "closed", waitingForLink = false, pairingState = "not_ready") }
        }
      }
      "pairing-error" -> {
        runCatching {
          val obj = JSONObject(dataJson)
          val err = optNullableString(obj, "error").ifBlank { "Pairing request failed" }
          updateEngineState { it.copy(lastError = "Pairing error: $err", pairingCodeIssued = false) }
        }
      }
      "logged-out" -> updateEngineState {
        it.copy(
          connectionState = "logged_out",
          waitingForLink = false,
          pairingState = "not_ready",
          pairingCodeIssued = false,
          phoneNumber = "",
        )
      }
      "contacts-synced" -> {
        runCatching {
          val obj = JSONObject(dataJson)
          updateEngineState {
            it.copy(
              contactsTotal = obj.optInt("total", it.contactsTotal),
              contactsSaved = obj.optInt("saved", it.contactsSaved),
            )
          }
        }
      }
    }
  }

  fun readEventsSinceJson(sinceSeq: Long): String {
    val latest: Long
    val oldestSeq: Long
    val gap: Boolean
    val arr = JSONArray()
    synchronized(eventLock) {
      latest = seqCounter.get()
      val firstSeq = eventBuffer.firstOrNull()?.seq
      oldestSeq = firstSeq ?: latest
      gap =
        when {
          firstSeq != null -> (sinceSeq > 0L && sinceSeq < firstSeq - 1L) || (sinceSeq == 0L && firstSeq > 1L)
          latest > 0L && sinceSeq < latest -> true
          else -> false
        }
      for (item in eventBuffer) {
        if (item.seq > sinceSeq) {
          arr.put(
            JSONObject()
              .put("seq", item.seq)
              .put("event", item.event)
              .put("data", runCatching { JSONObject(item.dataJson) }.getOrDefault(JSONObject()))
              .put("ts", item.receivedAtMs),
          )
        }
      }
    }
    return JSONObject()
      .put("ok", true)
      .put("latestSeq", latest)
      .put("oldestSeq", oldestSeq)
      .put("gap", gap)
      .put("events", arr)
      .toString()
  }
}
