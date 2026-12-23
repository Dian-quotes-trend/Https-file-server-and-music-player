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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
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

  private val eventLock = Any()
  private val eventBuffer = ArrayDeque<WhatsAppEventItem>()
  private val seqCounter = AtomicLong(0L)

  private val sseRunning = AtomicBoolean(false)
  @Volatile private var sseThread: Thread? = null
  @Volatile private var activeSseConn: HttpURLConnection? = null

  fun updateEngineState(updater: (WhatsAppBridgeState) -> WhatsAppBridgeState) {
    _state.value = updater(_state.value)
  }

  fun resetForTest() {
    stopSse()
    synchronized(eventLock) {
      eventBuffer.clear()
    }
    seqCounter.set(0L)
    _state.value = WhatsAppBridgeState()
  }

  // ── Low-level Authenticated Loopback Requests ─────────────────────────────

  fun requestJson(
    context: Context,
    method: String,
    pathWithQuery: String,
    jsonBody: String? = null,
    requireAuth: Boolean = true,
  ): Pair<Int, String> {
    val base = WhatsAppKeystoreManager.baseUrl(context)
    val safePath = if (pathWithQuery.startsWith("/")) pathWithQuery else "/$pathWithQuery"
    val fullUrl = "$base$safePath"
    var conn: HttpURLConnection? = null
    return try {
      conn = (URL(fullUrl).openConnection() as HttpURLConnection).apply {
        requestMethod = method
        connectTimeout = CONNECT_TIMEOUT_MS
        readTimeout = READ_TIMEOUT_MS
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
    val cleanRel = mediaRelPath.trimStart('/')
    if (cleanRel.contains("..")) return 403 to "application/octet-stream"
    val encoded = cleanRel.split('/').joinToString("/") { URLEncoder.encode(it, "UTF-8") }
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
      }
      code to ctype
    } catch (_: Exception) {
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

  fun fetchStatus(context: Context): Pair<Int, String> {
    val (code, body) = requestJson(context, "GET", "/v1/status")
    if (code in 200..299) {
      runCatching {
        val obj = JSONObject(body)
        val contacts = obj.optJSONObject("contacts")
        updateEngineState {
          it.copy(
            engineState = "running",
            connectionState = obj.optString("state", it.connectionState),
            phoneNumber = obj.optString("phone", obj.optString("number", it.phoneNumber)),
            contactsTotal = contacts?.optInt("total", obj.optInt("contactsTotal", it.contactsTotal)) ?: it.contactsTotal,
            contactsSaved = contacts?.optInt("saved", obj.optInt("contactsSaved", it.contactsSaved)) ?: it.contactsSaved,
            lastError = "",
          )
        }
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

  fun logout(context: Context): Pair<Int, String> {
    val res = requestJson(context, "POST", "/v1/logout", JSONObject().put("confirm", true).toString())
    if (res.first in 200..299) {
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
    return requestJson(context, "GET", "/v1/contacts?${params.joinToString("&")}")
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
      runCatching {
        val total = JSONObject(res.second).optInt("total", 0)
        updateEngineState { it.copy(chatsTotal = total) }
      }
    }
    return res
  }

  fun listMessages(context: Context, jid: String, limit: Int = 50, before: String? = null): Pair<Int, String> {
    val enc = URLEncoder.encode(jid, "UTF-8")
    val beforeQ = if (!before.isNullOrBlank()) "&before=${URLEncoder.encode(before, "UTF-8")}" else ""
    return requestJson(context, "GET", "/v1/chats/$enc/messages?limit=$limit$beforeQ")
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
    requestJson(context, "POST", "/v1/messages", bodyJson)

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
      runCatching {
        val count = JSONObject(res.second).optJSONArray("statuses")?.length() ?: 0
        updateEngineState { it.copy(statusesTotal = count) }
      }
    }
    return res
  }

  fun postStatus(context: Context, bodyJson: String): Pair<Int, String> =
    requestJson(context, "POST", "/v1/statuses", bodyJson)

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

  fun startSse(context: Context) {
    if (!sseRunning.compareAndSet(false, true)) return
    val appCtx = context.applicationContext
    val worker =
      Thread(
        {
          var backoffMs = 1_500L
          while (sseRunning.get()) {
            var conn: HttpURLConnection? = null
            try {
              val url = "${WhatsAppKeystoreManager.baseUrl(appCtx)}/v1/events"
              val apiKey = WhatsAppKeystoreManager.getOrCreateApiKey(appCtx)
              conn = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = 45_000
                setRequestProperty("Accept", "text/event-stream")
                setRequestProperty("Authorization", "Bearer $apiKey")
              }
              activeSseConn = conn
              if (conn.responseCode !in 200..299) {
                throw IllegalStateException("SSE HTTP ${conn.responseCode}")
              }
              backoffMs = 1_500L
              updateEngineState { it.copy(sseConnected = true, lastError = "") }
              BufferedReader(InputStreamReader(conn.inputStream, StandardCharsets.UTF_8)).use { reader ->
                var currentEvent = "message"
                val dataLines = StringBuilder()
                while (sseRunning.get()) {
                  val line = reader.readLine() ?: break
                  when {
                    line.startsWith(":") -> Unit // keepalive ping
                    line.startsWith("event:") -> currentEvent = line.substring(6).trim()
                    line.startsWith("data:") -> {
                      if (dataLines.isNotEmpty()) dataLines.append('\n')
                      dataLines.append(line.substring(5).trim())
                    }
                    line.isEmpty() -> {
                      if (dataLines.isNotEmpty()) {
                        recordSseEvent(currentEvent, dataLines.toString())
                        dataLines.setLength(0)
                        currentEvent = "message"
                      }
                    }
                  }
                }
              }
            } catch (e: Exception) {
              if (sseRunning.get()) {
                Log.d(TAG, "SSE disconnected: ${e.message}")
              }
            } finally {
              updateEngineState { it.copy(sseConnected = false) }
              runCatching { conn?.disconnect() }
              activeSseConn = null
            }
            if (sseRunning.get()) {
              try {
                Thread.sleep(backoffMs)
              } catch (_: InterruptedException) {
                break
              }
              backoffMs = (backoffMs * 2L).coerceAtMost(20_000L)
            }
          }
        },
        "wa-sse-client",
      )
    worker.isDaemon = true
    sseThread = worker
    worker.start()
  }

  fun stopSse() {
    sseRunning.set(false)
    runCatching { activeSseConn?.disconnect() }
    activeSseConn = null
    sseThread?.interrupt()
    sseThread = null
    updateEngineState { it.copy(sseConnected = false) }
  }

  internal fun recordSseEvent(eventName: String, dataJson: String) {
    val seq = seqCounter.incrementAndGet()
    val item = WhatsAppEventItem(seq, eventName, dataJson, System.currentTimeMillis())
    synchronized(eventLock) {
      eventBuffer.addLast(item)
      while (eventBuffer.size > MAX_EVENT_BUFFER) {
        eventBuffer.removeFirst()
      }
    }
    when (eventName) {
      "ready", "open" -> {
        runCatching {
          val obj = JSONObject(dataJson)
          updateEngineState {
            it.copy(
              connectionState = obj.optString("state", "open"),
              phoneNumber = obj.optString("phone", obj.optString("number", it.phoneNumber)),
            )
          }
        }
      }
      "close" -> updateEngineState { it.copy(connectionState = "closed") }
      "logged-out" -> updateEngineState { it.copy(connectionState = "logged_out", phoneNumber = "") }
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
    val latest = seqCounter.get()
    val arr = JSONArray()
    synchronized(eventLock) {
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
      .put("events", arr)
      .toString()
  }
}
