package com.example.lanfilebox.whatsapp

import android.app.Application
import android.content.ContentValues
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.util.Base64
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.QrCodeGenerator
import java.io.File
import java.io.FileOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

class WhatsAppViewModel(application: Application) : AndroidViewModel(application) {
  companion object {
    const val QR_EXPIRY_MS = 60_000L
    private const val MAX_MEDIA_SEND_BYTES = 20 * 1024 * 1024

    internal fun extractQrPayload(body: String): String? {
      val trimmed = body.trim()
      if (!trimmed.startsWith("{")) return null
      return runCatching {
        val obj = JSONObject(trimmed)
        if (!obj.has("qr") || obj.isNull("qr")) return@runCatching null
        val raw = obj.opt("qr")
        if (raw is String && raw.isNotBlank()) raw else null
      }.getOrNull()
    }

    internal fun normalizeApiError(body: String, fallback: String): String {
      val trimmed = body.trim()
      if (trimmed.isEmpty()) return fallback
      val parsed =
        runCatching {
          val obj = JSONObject(trimmed)
          val errField = if (obj.has("error") && !obj.isNull("error")) obj.opt("error") else null
          when (errField) {
            is JSONObject -> {
              val msg = errField.opt("message")
              val code = errField.opt("code")
              when {
                msg is String && msg.isNotBlank() -> msg.trim()
                code is String && code.isNotBlank() -> code.trim()
                else -> ""
              }
            }
            is String -> errField.trim()
            else -> ""
          }.ifBlank {
            val msgField = if (obj.has("message") && !obj.isNull("message")) obj.opt("message") else null
            if (msgField is String && msgField.isNotBlank()) msgField.trim() else ""
          }
        }.getOrDefault("")
      val candidate = parsed.ifBlank { fallback }
      return if (candidate.contains("[object Object]")) fallback else candidate
    }
  }

  private val appContext = application.applicationContext
  private val _uiState = MutableStateFlow(WhatsAppUiState())
  val uiState: StateFlow<WhatsAppUiState> = _uiState.asStateFlow()
  private var qrExpiryJob: Job? = null
  private var statusPollJob: Job? = null
  private var liveFallbackPollJob: Job? = null
  private var lastConnState: String = ""

  init {
    viewModelScope.launch {
      WhatsAppApiClient.state.collect { b ->
        val prevConn = lastConnState
        lastConnState = b.connectionState
        _uiState.update { cur ->
          val shouldClearForOpen = b.connectionState == "open" && (cur.qrText.isNotBlank() || cur.qrBitmap != null || cur.qrState is WaQrState.Ready)
          val shouldExpireForClose =
            prevConn != b.connectionState &&
              (b.connectionState == "closed" || b.connectionState == "logged_out" || b.connectionState == "idle") &&
              (cur.qrText.isNotBlank() || cur.qrBitmap != null || cur.qrState is WaQrState.Ready)
          when {
            shouldClearForOpen -> {
              cancelQrExpiry()
              cur.copy(bridge = b, qrText = "", qrBitmap = null, qrState = WaQrState.Idle, pairingCode = "")
            }
            shouldExpireForClose -> {
              cancelQrExpiry()
              val reason =
                if (b.connectionState == "logged_out") {
                  "Session was logged out — recovering for a fresh QR code."
                } else {
                  "Connection closed — fetch a fresh QR code when ready."
                }
              cur.copy(bridge = b, qrText = "", qrBitmap = null, qrState = WaQrState.Expired(reason), pairingCode = "")
            }
            else -> cur.copy(bridge = b)
          }
        }
        if (b.engineState == "running" && !b.sseConnected) {
          WhatsAppApiClient.startSse(appContext)
        }
        if (prevConn != "open" && b.connectionState == "open") {
          refreshAllData()
        }
        updateAutoStatusPolling(b)
        updateLiveFallbackPolling(b)
      }
    }
    viewModelScope.launch {
      WhatsAppApiClient.liveEvents.collect { ev -> handleLiveEvent(ev) }
    }
    viewModelScope.launch {
      WhatsAppEngineManager.snapshot.collect { snap ->
        _uiState.update { it.copy(engine = snap) }
      }
    }
    val savedViewed = loadViewedStatusIds()
    if (savedViewed.isNotEmpty()) {
      _uiState.update { it.copy(viewedStatusIds = savedViewed) }
    }
    refreshRuntimeInfo()
  }

  private fun viewedPrefs() = appContext.getSharedPreferences("wa_viewed_statuses", android.content.Context.MODE_PRIVATE)

  private fun loadViewedStatusIds(): Set<String> =
    viewedPrefs().getStringSet("ids", emptySet())?.toSet().orEmpty()

  private fun persistViewedStatusId(id: String) {
    if (id.isBlank()) return
    val next = (_uiState.value.viewedStatusIds + id).toList().takeLast(200).toSet()
    viewedPrefs().edit().putStringSet("ids", next).apply()
    _uiState.update { it.copy(viewedStatusIds = next) }
  }

  internal fun handleLiveEvent(ev: WhatsAppEventItem) {
    val dataObj = runCatching { JSONObject(ev.dataJson) }.getOrNull() ?: return
    when (ev.event) {
      "message" -> {
        val msg = WhatsAppJsonParser.parseMessageObject(dataObj)
        if (msg.id.isBlank()) return
        WhatsAppApiClient.recordNativeUiMessageObserved()
        val activeJid = _uiState.value.activeChatJid
        val matchesActive = activeJid != null && WhatsAppJsonParser.jidsMatch(msg.chat, activeJid)
        _uiState.update { cur ->
          val updatedMessages =
            if (matchesActive) {
              val existingIdx = cur.messages.indexOfFirst { it.id == msg.id }
              if (existingIdx >= 0) {
                cur.messages.toMutableList().apply { set(existingIdx, msg) }
              } else {
                (cur.messages + msg).sortedBy { it.timestamp }
              }
            } else {
              cur.messages
            }
          val chats = cur.chats.toMutableList()
          val chatIdx = chats.indexOfFirst { WhatsAppJsonParser.jidsMatch(it.id, msg.chat) }
          if (chatIdx >= 0) {
            val old = chats.removeAt(chatIdx)
            val unread = if (matchesActive || msg.fromMe) 0 else old.unread + 1
            chats.add(
              0,
              old.copy(
                lastText = msg.text.ifBlank { msg.fileName.orEmpty() },
                lastType = msg.type,
                lastFromMe = msg.fromMe,
                lastViewOnce = msg.viewOnce,
                lastDeleted = msg.deleted,
                lastTimestamp = if (msg.timestamp > 0L) msg.timestamp else old.lastTimestamp,
                unread = unread,
              ),
            )
          } else if (msg.chat.isNotBlank()) {
            chats.add(
              0,
              WaChatSummary(
                id = msg.chat,
                displayName = dataObj.optString("chatName", "").takeIf { it.isNotBlank() && it != "null" }
                  ?: msg.fromName.takeIf { it.isNotBlank() && it != "me" }
                  ?: msg.chat.substringBefore("@"),
                phone = msg.chat.substringBefore("@").filter { it.isDigit() },
                lastText = msg.text.ifBlank { msg.fileName.orEmpty() },
                lastType = msg.type,
                lastFromMe = msg.fromMe,
                lastViewOnce = msg.viewOnce,
                lastDeleted = msg.deleted,
                lastTimestamp = msg.timestamp,
                unread = if (matchesActive || msg.fromMe) 0 else 1,
              ),
            )
          }
          cur.copy(messages = updatedMessages, chats = chats)
        }
        if (matchesActive && !msg.fromMe) {
          viewModelScope.launch(Dispatchers.IO) {
            WhatsAppApiClient.markRead(appContext, activeJid, listOf(msg.id))
          }
        }
      }
      "message-status" -> {
        val id = dataObj.optString("id", "")
        val status = dataObj.optString("status", "")
        if (id.isBlank() || status.isBlank()) return
        _uiState.update { cur ->
          cur.copy(messages = cur.messages.map { if (it.id == id) it.copy(status = status) else it })
        }
      }
      "message-deleted" -> {
        val id = dataObj.optString("id", "")
        if (id.isBlank()) return
        _uiState.update { cur ->
          cur.copy(messages = cur.messages.map { if (it.id == id) it.copy(deleted = true) else it })
        }
        viewModelScope.launch(Dispatchers.IO) { loadChatsInternal() }
      }
      "message-edited" -> {
        val edited = WhatsAppJsonParser.parseMessageObject(dataObj)
        if (edited.id.isBlank()) return
        _uiState.update { cur ->
          cur.copy(messages = cur.messages.map { if (it.id == edited.id) edited.copy(edited = true) else it })
        }
      }
      "reaction" -> {
        val messageId = dataObj.optString("messageId", "")
        val emoji = dataObj.optString("emoji", "")
        val from = dataObj.optString("from", "")
        val fromMe = dataObj.optBoolean("fromMe", false)
        val removed = dataObj.optBoolean("removed", emoji.isBlank())
        if (messageId.isBlank()) return
        _uiState.update { cur ->
          cur.copy(
            messages = cur.messages.map { m ->
              if (m.id != messageId) m
              else {
                val filtered = m.reactions.filterNot { it.from == from || (fromMe && it.fromMe) }
                val updated = if (removed || emoji.isBlank()) filtered else filtered + WaReactionItem(emoji, from, fromMe)
                m.copy(reactions = updated)
              }
            }
          )
        }
      }
      "status", "status-deleted" -> {
        viewModelScope.launch(Dispatchers.IO) { loadStatusesInternal() }
      }
      "contacts-synced", "contacts-updated", "history" -> {
        viewModelScope.launch(Dispatchers.IO) {
          loadChatsInternal()
          loadContactsInternal("")
        }
      }
      "sse-reconnected" -> {
        viewModelScope.launch(Dispatchers.IO) {
          loadChatsInternal()
          loadStatusesInternal()
          _uiState.value.activeChatJid?.let { jid ->
            val (code, body) = WhatsAppApiClient.listMessages(appContext, jid)
            if (code in 200..299) {
              _uiState.update { it.copy(messages = WhatsAppJsonParser.parseMessages(body)) }
            }
          }
        }
      }
    }
  }

  private fun updateAutoStatusPolling(b: WhatsAppBridgeState) {
    val shouldPoll =
      b.runtimeAvailable &&
        (b.engineState == "starting" ||
          (b.engineState == "running" && (b.connectionState == "idle" || b.connectionState == "connecting" || b.connectionState == "qr")))
    if (shouldPoll && statusPollJob == null) {
      statusPollJob =
        viewModelScope.launch {
          while (true) {
            delay(3_000L)
            val snap = WhatsAppApiClient.state.value
            if (!snap.runtimeAvailable || snap.engineState == "stopped" || snap.engineState == "runtime_missing") break
            withContext(Dispatchers.IO) { WhatsAppApiClient.fetchStatus(appContext) }
            if (WhatsAppApiClient.state.value.connectionState == "open") break
          }
          statusPollJob = null
        }
    } else if (!shouldPoll && statusPollJob != null) {
      statusPollJob?.cancel()
      statusPollJob = null
    }
  }

  private fun updateLiveFallbackPolling(b: WhatsAppBridgeState) {
    val now = System.currentTimeMillis()
    val sseStale = !b.sseConnected || (b.sseLastPingMs > 0L && now - b.sseLastPingMs > 50_000L)
    if (b.runtimeAvailable && b.engineState == "running" && b.connectionState == "open" && sseStale && b.sseConnected) {
      WhatsAppApiClient.reconnectSse(appContext)
    }
    val shouldFallbackPoll =
      b.runtimeAvailable && b.engineState == "running" && b.connectionState == "open" && sseStale
    if (shouldFallbackPoll && liveFallbackPollJob == null) {
      liveFallbackPollJob =
        viewModelScope.launch {
          while (true) {
            delay(4_000L)
            val snap = WhatsAppApiClient.state.value
            val loopNow = System.currentTimeMillis()
            val stillStale = !snap.sseConnected || (snap.sseLastPingMs > 0L && loopNow - snap.sseLastPingMs > 50_000L)
            if (!snap.runtimeAvailable || snap.engineState != "running" || snap.connectionState != "open" || !stillStale) {
              break
            }
            withContext(Dispatchers.IO) {
              loadChatsInternal()
              loadStatusesInternal()
              _uiState.value.activeChatJid?.let { jid ->
                val (code, body) = WhatsAppApiClient.listMessages(appContext, jid)
                if (code in 200..299) {
                  _uiState.update { it.copy(messages = WhatsAppJsonParser.parseMessages(body)) }
                }
              }
            }
          }
          liveFallbackPollJob = null
        }
    } else if (!shouldFallbackPoll && liveFallbackPollJob != null) {
      liveFallbackPollJob?.cancel()
      liveFallbackPollJob = null
    }
  }

  private fun cancelQrExpiry() {
    qrExpiryJob?.cancel()
    qrExpiryJob = null
  }

  private fun scheduleQrExpiry(updatedAtMs: Long) {
    cancelQrExpiry()
    qrExpiryJob =
      viewModelScope.launch {
        delay(QR_EXPIRY_MS)
        _uiState.update { cur ->
          val ready = cur.qrState as? WaQrState.Ready
          if (ready != null && ready.updatedAtMs == updatedAtMs) {
            cur.copy(
              qrText = "",
              qrBitmap = null,
              qrState = WaQrState.Expired("QR code expired. Tap below to fetch a fresh one."),
            )
          } else {
            cur
          }
        }
      }
  }

  fun refreshRuntimeInfo() {
    val engineSnap = WhatsAppEngineManager.initialize(appContext)
    val check = WhatsAppNodeBridge.inspectRuntime(appContext)
    val retentionDays = WhatsAppOfflineStore.getCacheRetentionDays(appContext)
    if (retentionDays > 0) {
      viewModelScope.launch(Dispatchers.IO) {
        WhatsAppOfflineStore.pruneCacheOlderThanDays(appContext, retentionDays)
        val refreshedBytes = WhatsAppOfflineStore.computeCacheSizeBytes(appContext)
        _uiState.update { it.copy(offlineCacheBytes = refreshedBytes) }
      }
    }
    val storage = WhatsAppKeystoreManager.computePrivateStorageBytes(appContext)
    val cacheBytes = WhatsAppOfflineStore.computeCacheSizeBytes(appContext)
    val port = WhatsAppKeystoreManager.getLoopbackPort(appContext)
    WhatsAppApiClient.updateEngineState {
      it.copy(
        engineState = if (!check.available) "runtime_missing" else it.engineState,
        runtimeAvailable = check.available,
        runtimeMessage = check.detailMessage,
      )
    }
    _uiState.update {
      it.copy(
        engine = engineSnap,
        storageBytes = storage,
        loopbackPort = port,
        cacheRetentionDays = retentionDays,
        offlineCacheBytes = cacheBytes,
      )
    }
    if (check.available && WhatsAppApiClient.state.value.engineState == "running") {
      WhatsAppApiClient.startSse(appContext)
      refreshAllData()
    } else {
      hydrateFromOfflineStore()
    }
  }

  private fun hydrateFromOfflineStore() {
    viewModelScope.launch(Dispatchers.IO) {
      val cachedChats = WhatsAppOfflineStore.loadChatsJson(appContext)?.let(WhatsAppJsonParser::parseChats).orEmpty()
      val cachedStatuses = WhatsAppOfflineStore.loadStatusesJson(appContext)?.let(WhatsAppJsonParser::parseStatuses).orEmpty()
      val cachedContacts =
        WhatsAppOfflineStore.loadContactsJson(appContext)?.let { raw ->
          val arr = runCatching { JSONObject(raw).optJSONArray("contacts") }.getOrNull() ?: return@let emptyList()
          (0 until arr.length()).mapNotNull { idx ->
            val o = arr.optJSONObject(idx) ?: return@mapNotNull null
            WaContactItem(
              jid = o.optString("jid", ""),
              name = o.optString("name", o.optString("jid", "")),
              phone = o.optString("phone", ""),
              saved = o.optBoolean("saved", false),
            )
          }
        }.orEmpty()
      if (cachedChats.isNotEmpty() || cachedStatuses.isNotEmpty() || cachedContacts.isNotEmpty()) {
        _uiState.update { cur ->
          cur.copy(
            chats = cur.chats.ifEmpty { cachedChats },
            contacts = cur.contacts.ifEmpty { cachedContacts },
            statuses = cur.statuses.ifEmpty { cachedStatuses },
          )
        }
      }
    }
  }

  fun installAndStart() {
    val started = WhatsAppEngineManager.startInstallOrRepair(appContext, autoStart = true)
    _uiState.update {
      it.copy(statusMessage = if (started) "Starting WhatsApp engine setup…" else "Installation is already in progress.")
    }
  }

  fun retryInstall() = installAndStart()

  fun cancelInstall() {
    WhatsAppEngineManager.cancelActiveOperation(appContext)
    _uiState.update { it.copy(statusMessage = "Setup cancelled.") }
  }

  fun repairInstallation() {
    val started = WhatsAppEngineManager.startInstallOrRepair(appContext, isRepair = true, autoStart = false)
    _uiState.update {
      it.copy(statusMessage = if (started) "Repairing WhatsApp engine installation…" else "Operation already running.")
    }
  }

  fun checkForUpdates() {
    viewModelScope.launch {
      _uiState.update { it.copy(isBusy = true) }
      val res = withContext(Dispatchers.IO) { WhatsAppEngineManager.checkForUpdates(appContext) }
      _uiState.update {
        it.copy(
          isBusy = false,
          statusMessage = res.fold(
            onSuccess = { upd ->
              if (upd != null) "Update ${upd.runtimeVersion} available (Node ${upd.nodeVersion})."
              else "WhatsApp engine is up to date."
            },
            onFailure = { err -> err.message ?: "Could not check for updates." },
          ),
        )
      }
    }
  }

  fun updateNow() {
    val started = WhatsAppEngineManager.startInstallOrRepair(appContext, isUpdate = true, autoStart = true)
    _uiState.update {
      it.copy(statusMessage = if (started) "Downloading runtime update…" else "Operation already running.")
    }
  }

  fun dismissUpdate() = WhatsAppEngineManager.dismissUpdate()

  fun dismissCrashReport() {
    WhatsAppEngineManager.dismissCrashReport(appContext)
    _uiState.update { it.copy(statusMessage = "Startup diagnostics cleared.") }
  }

  fun startEngine() {
    val (ok, msg) = WhatsAppEngineManager.startEngine(appContext)
    _uiState.update { it.copy(statusMessage = msg) }
    if (!ok) refreshRuntimeInfo()
  }

  fun stopEngine() {
    cancelQrExpiry()
    statusPollJob?.cancel()
    statusPollJob = null
    liveFallbackPollJob?.cancel()
    liveFallbackPollJob = null
    WhatsAppEngineManager.stopEngine(appContext)
    _uiState.update {
      it.copy(
        statusMessage = "Local WhatsApp engine stopped.",
        qrText = "",
        qrBitmap = null,
        qrState = WaQrState.Idle,
        pairingCode = "",
      )
    }
  }

  fun restartEngine() {
    viewModelScope.launch {
      val (_, msg) = withContext(Dispatchers.IO) { WhatsAppEngineManager.restartEngine(appContext) }
      _uiState.update { it.copy(statusMessage = msg) }
    }
  }

  fun checkHealth() {
    viewModelScope.launch {
      _uiState.update { it.copy(isBusy = true) }
      val report = withContext(Dispatchers.IO) { WhatsAppEngineManager.checkHealth(appContext) }
      _uiState.update { it.copy(isBusy = false, statusMessage = report.detail) }
    }
  }

  fun refreshAllData() {
    viewModelScope.launch {
      _uiState.update { it.copy(isBusy = true) }
      withContext(Dispatchers.IO) {
        WhatsAppApiClient.fetchStatus(appContext)
        loadChatsInternal()
        loadContactsInternal("")
        loadStatusesInternal()
        _uiState.value.activeChatJid?.let { jid ->
          val (code, body) = WhatsAppApiClient.listMessages(appContext, jid)
          if (code in 200..299) {
            _uiState.update { it.copy(messages = WhatsAppJsonParser.parseMessages(body)) }
          }
        }
      }
      _uiState.update { it.copy(isBusy = false) }
    }
  }

  fun ensureQrAutoLoaded() {
    val st = _uiState.value
    if (st.bridge.connectionState == "qr" && (st.qrState is WaQrState.Idle || st.qrState is WaQrState.Expired)) {
      fetchQr()
    }
  }

  fun fetchQr() {
    cancelQrExpiry()
    _uiState.update { it.copy(qrState = WaQrState.Loading, qrBitmap = null, qrText = "") }
    viewModelScope.launch {
      val (code, body) = withContext(Dispatchers.IO) { WhatsAppApiClient.fetchQr(appContext) }
      if (code in 200..299) {
        val qr = extractQrPayload(body)
        if (qr == null) {
          _uiState.update {
            it.copy(
              qrText = "",
              qrBitmap = null,
              qrState = WaQrState.Error("No valid QR code string was returned."),
              statusMessage = "No valid QR code is waiting right now.",
            )
          }
          return@launch
        }
        val renderRes = withContext(Dispatchers.Default) {
          runCatching { QrCodeGenerator.renderBitmap(qr, targetPixelSize = 720) }
        }
        renderRes.fold(
          onSuccess = { bmp ->
            val ts = System.currentTimeMillis()
            _uiState.update {
              it.copy(
                qrText = qr,
                qrBitmap = bmp,
                qrState = WaQrState.Ready(ts),
                statusMessage = "QR code ready — scan in WhatsApp > Linked Devices.",
              )
            }
            scheduleQrExpiry(ts)
          },
          onFailure = { err ->
            val msg = err.message?.takeIf { it.isNotBlank() } ?: "Could not render QR image."
            _uiState.update { it.copy(qrText = "", qrBitmap = null, qrState = WaQrState.Error(msg), statusMessage = msg) }
          },
        )
      } else {
        val errMsg =
          extractErr(
            body,
            if (code == 404) "No QR code is waiting yet. Wait a moment and retry."
            else "QR unavailable (HTTP $code).",
          )
        _uiState.update { it.copy(qrText = "", qrBitmap = null, qrState = WaQrState.Error(errMsg), statusMessage = errMsg) }
      }
    }
  }

  fun requestPairingCode(countryCode: String, phone: String) {
    val digits = (countryCode + phone).filter { it.isDigit() }
    if (digits.length < 8) {
      _uiState.update { it.copy(statusMessage = "Enter country code and phone number.") }
      return
    }
    viewModelScope.launch {
      _uiState.update { it.copy(isBusy = true) }
      val (code, body) = withContext(Dispatchers.IO) { WhatsAppApiClient.requestPairingCode(appContext, digits) }
      if (code in 200..299) {
        val pc = runCatching { JSONObject(body).optString("code", JSONObject(body).optString("pairingCode", "")) }.getOrDefault("")
        _uiState.update {
          it.copy(
            isBusy = false,
            pairingCode = pc,
            statusMessage = if (pc.isNotBlank()) "Pairing code ready — enter it on your phone to finish linking." else "WhatsApp did not return a pairing code.",
          )
        }
        withContext(Dispatchers.IO) { WhatsAppApiClient.fetchStatus(appContext) }
      } else {
        _uiState.update { it.copy(isBusy = false, pairingCode = "", statusMessage = extractErr(body, "Could not request pairing code.")) }
      }
    }
  }

  fun logout() {
    viewModelScope.launch {
      _uiState.update { it.copy(isBusy = true) }
      val (code, body) = withContext(Dispatchers.IO) { WhatsAppApiClient.logout(appContext) }
      if (code in 200..299) {
        cancelQrExpiry()
        WhatsAppForegroundService.stopService(appContext)
        _uiState.update {
          it.copy(
            isBusy = false,
            qrText = "",
            qrBitmap = null,
            qrState = WaQrState.Idle,
            pairingCode = "",
            chats = emptyList(),
            messages = emptyList(),
            contacts = emptyList(),
            statuses = emptyList(),
            activeChatJid = null,
            statusMessage = "Logged out and local session cleared.",
          )
        }
      } else {
        _uiState.update { it.copy(isBusy = false, statusMessage = extractErr(body, "Logout failed.")) }
      }
    }
  }

  fun searchContacts(query: String, savedOnly: Boolean = false) {
    viewModelScope.launch {
      withContext(Dispatchers.IO) { loadContactsInternal(query, if (savedOnly) true else null) }
    }
  }

  fun syncContacts() {
    viewModelScope.launch {
      _uiState.update { it.copy(isBusy = true) }
      val (code, body) = withContext(Dispatchers.IO) { WhatsAppApiClient.syncContacts(appContext) }
      if (code in 200..299) {
        withContext(Dispatchers.IO) { loadContactsInternal("") }
        _uiState.update { it.copy(isBusy = false, statusMessage = "Contacts sync requested.") }
      } else {
        _uiState.update { it.copy(isBusy = false, statusMessage = extractErr(body, "Contact sync unavailable.")) }
      }
    }
  }

  fun openChat(jid: String, title: String) {
    WhatsAppNotificationHelper.setActiveChat(jid)
    WhatsAppNotificationHelper.clearChat(appContext, jid)
    _uiState.update { cur ->
      cur.copy(
        activeChatJid = jid,
        activeChatTitle = title,
        messages = emptyList(),
        replyingTo = null,
        chats = cur.chats.map { if (WhatsAppJsonParser.jidsMatch(it.id, jid)) it.copy(unread = 0) else it },
      )
    }
    viewModelScope.launch {
      withContext(Dispatchers.IO) {
        val (code, body) = WhatsAppApiClient.listMessages(appContext, jid, limit = 80)
        if (code in 200..299) {
          val parsed = WhatsAppJsonParser.parseMessages(body)
          val isOffline = body.contains("\"offline\":true")
          _uiState.update { cur ->
            if (cur.activeChatJid == jid) cur.copy(messages = parsed) else cur
          }
          if (!isOffline && parsed.any { !it.fromMe }) {
            WhatsAppApiClient.markRead(appContext, jid)
          }
        }
      }
    }
  }

  fun refreshActiveChat() {
    val jid = _uiState.value.activeChatJid ?: return
    val title = _uiState.value.activeChatTitle
    viewModelScope.launch(Dispatchers.IO) {
      val (code, body) = WhatsAppApiClient.listMessages(appContext, jid, limit = 80)
      if (code in 200..299) {
        val parsed = WhatsAppJsonParser.parseMessages(body)
        _uiState.update { cur ->
          if (cur.activeChatJid == jid) cur.copy(messages = parsed, activeChatTitle = title) else cur
        }
      }
      loadChatsInternal()
    }
  }

  fun closeChat() {
    WhatsAppNotificationHelper.setActiveChat(null)
    _uiState.update { it.copy(activeChatJid = null, activeChatTitle = "", messages = emptyList(), replyingTo = null) }
  }

  fun setReplyingTo(msg: WaMessageItem?) {
    _uiState.update { it.copy(replyingTo = msg) }
  }

  fun sendTextMessage(toJid: String, text: String, quotedId: String? = _uiState.value.replyingTo?.id) {
    val clean = text.trim()
    if (clean.isEmpty()) return
    viewModelScope.launch {
      val json = JSONObject().put("to", toJid).put("type", "text").put("text", clean)
      if (!quotedId.isNullOrBlank()) {
        json.put("quoted", quotedId)
      }
      val (code, body) = withContext(Dispatchers.IO) { WhatsAppApiClient.sendMessage(appContext, json.toString()) }
      if (code in 200..299) {
        _uiState.update { it.copy(replyingTo = null) }
        runCatching {
          val sentMsg = WhatsAppJsonParser.parseMessageObject(JSONObject(body))
          if (sentMsg.id.isNotBlank()) {
            _uiState.update { cur ->
              val msgs = if (cur.messages.any { it.id == sentMsg.id }) cur.messages else cur.messages + sentMsg
              cur.copy(messages = msgs)
            }
          }
        }
        withContext(Dispatchers.IO) { loadChatsInternal() }
      } else {
        _uiState.update { it.copy(statusMessage = extractErr(body, "Failed to send message.")) }
      }
    }
  }

  fun sendImageFromUri(toJid: String, uri: Uri, caption: String = "") {
    sendMediaFromUri(toJid = toJid, uri = uri, caption = caption, forcedType = "image")
  }

  fun sendMediaFromUri(
    toJid: String,
    uri: Uri,
    caption: String = "",
    forcedType: String? = null,
    quotedId: String? = _uiState.value.replyingTo?.id,
  ) {
    viewModelScope.launch {
      _uiState.update { it.copy(isBusy = true, statusMessage = "Sending attachment…") }
      val res =
        withContext(Dispatchers.IO) {
          runCatching {
            val cr = appContext.contentResolver
            var fileName = "attachment"
            cr.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
              if (c.moveToFirst()) {
                c.getString(0)?.takeIf { it.isNotBlank() }?.let { fileName = it }
              }
            }
            val rawMime = cr.getType(uri)?.takeIf { it.isNotBlank() } ?: guessMimeFromName(fileName)
            val resolvedType = forcedType ?: inferWaMediaType(rawMime, fileName)
            val effectiveMime =
              when {
                rawMime.isNotBlank() && rawMime != "application/octet-stream" -> rawMime
                resolvedType == "image" -> "image/jpeg"
                resolvedType == "video" -> "video/mp4"
                resolvedType == "audio" -> "audio/mpeg"
                else -> "application/octet-stream"
              }
            if (fileName == "attachment") {
              fileName =
                when (resolvedType) {
                  "image" -> "photo.jpg"
                  "video" -> "video.mp4"
                  "audio" -> "audio.mp3"
                  else -> "document"
                }
            }
            val bytes = cr.openInputStream(uri)?.use { it.readBytes() } ?: error("Could not read selected file.")
            if (bytes.size > MAX_MEDIA_SEND_BYTES) error("File is larger than 20 MB.")
            val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
            val payload =
              JSONObject()
                .put("to", toJid)
                .put("type", resolvedType)
                .put("fileName", fileName)
                .put("media", JSONObject().put("base64", b64).put("mimetype", effectiveMime).put("fileName", fileName))
            if (caption.trim().isNotEmpty()) {
              payload.put("caption", caption.trim())
            }
            if (!quotedId.isNullOrBlank()) {
              payload.put("quoted", quotedId)
            }
            resolvedType to WhatsAppApiClient.sendMessage(appContext, payload.toString())
          }
        }
      res.fold(
        onSuccess = { (typeLabel, resp) ->
          val (code, body) = resp
          if (code in 200..299) {
            _uiState.update { it.copy(isBusy = false, replyingTo = null, statusMessage = "") }
            refreshActiveChat()
          } else {
            _uiState.update { it.copy(isBusy = false, statusMessage = extractErr(body, "Failed to send $typeLabel.")) }
          }
        },
        onFailure = { err ->
          _uiState.update { it.copy(isBusy = false, statusMessage = err.message ?: "Failed to send attachment.") }
        },
      )
    }
  }

  private fun guessMimeFromName(name: String): String {
    val ext = name.substringAfterLast('.', "").lowercase()
    return when (ext) {
      "jpg", "jpeg" -> "image/jpeg"
      "png" -> "image/png"
      "webp" -> "image/webp"
      "gif" -> "image/gif"
      "mp4" -> "video/mp4"
      "3gp" -> "video/3gpp"
      "mov" -> "video/quicktime"
      "mp3" -> "audio/mpeg"
      "m4a" -> "audio/mp4"
      "aac" -> "audio/aac"
      "ogg", "opus" -> "audio/ogg"
      "amr" -> "audio/amr"
      "pdf" -> "application/pdf"
      else -> "application/octet-stream"
    }
  }

  private fun inferWaMediaType(mime: String, fileName: String): String {
    val m = mime.lowercase()
    if (m.startsWith("image/") && m != "image/webp") return "image"
    if (m.startsWith("video/")) return "video"
    if (m.startsWith("audio/")) return "audio"
    val ext = fileName.substringAfterLast('.', "").lowercase()
    return when (ext) {
      "jpg", "jpeg", "png", "gif" -> "image"
      "mp4", "3gp", "mov" -> "video"
      "mp3", "m4a", "aac", "ogg", "opus", "amr" -> "audio"
      else -> "document"
    }
  }

  fun downloadMessageMedia(chatJid: String, messageId: String) {
    _uiState.update { cur ->
      cur.copy(messages = cur.messages.map { if (it.id == messageId) it.copy(isDownloadingMedia = true) else it })
    }
    viewModelScope.launch {
      val (code, body) = withContext(Dispatchers.IO) { WhatsAppApiClient.downloadMessageMedia(appContext, messageId, chatJid) }
      if (code in 200..299) {
        val obj = runCatching { JSONObject(body) }.getOrNull()
        val relPath = obj?.optString("path", "")?.takeIf { it.isNotBlank() && it != "null" }
        val url = obj?.optString("url", "")?.takeIf { it.isNotBlank() && it != "null" }
        val mime = obj?.optString("mimetype", "")?.takeIf { it.isNotBlank() && it != "null" }
        _uiState.update { cur ->
          cur.copy(
            messages = cur.messages.map { m ->
              if (m.id == messageId) {
                m.copy(
                  isDownloadingMedia = false,
                  mediaPath = relPath ?: m.mediaPath,
                  mediaUrl = url ?: m.mediaUrl,
                  mimetype = mime ?: m.mimetype,
                )
              } else m
            }
          )
        }
      } else {
        _uiState.update { cur ->
          cur.copy(
            statusMessage = extractErr(body, "Media download failed."),
            messages = cur.messages.map { if (it.id == messageId) it.copy(isDownloadingMedia = false) else it },
          )
        }
      }
    }
  }

  suspend fun fetchCachedMediaFile(mediaRelPath: String): File? =
    withContext(Dispatchers.IO) {
      val cleanRel = mediaRelPath.trimStart('/')
      if (cleanRel.isBlank() || cleanRel.contains("..")) return@withContext null
      val cacheDir = File(appContext.cacheDir, "wa_media").apply { mkdirs() }
      val safeName = cleanRel.replace(Regex("[^a-zA-Z0-9._-]"), "_")
      val outFile = File(cacheDir, safeName)
      if (outFile.exists() && outFile.length() > 0L) return@withContext outFile
      val tmpFile = File(cacheDir, "$safeName.tmp")
      val (code, _) =
        FileOutputStream(tmpFile).use { fos ->
          WhatsAppApiClient.streamMediaTo(appContext, cleanRel, fos)
        }
      if (code in 200..299 && tmpFile.length() > 0L) {
        tmpFile.renameTo(outFile)
        outFile
      } else {
        tmpFile.delete()
        null
      }
    }

  fun saveMediaToDownloads(mediaRelPath: String, displayName: String, mimetype: String?) {
    viewModelScope.launch {
      val file = fetchCachedMediaFile(mediaRelPath)
      if (file == null) {
        _uiState.update { it.copy(statusMessage = "Could not download media file.") }
        return@launch
      }
      val savedName = displayName.ifBlank { file.name }
      val res =
        withContext(Dispatchers.IO) {
          runCatching {
            val safeMime = mimetype?.substringBefore(";")?.takeIf { it.isNotBlank() } ?: "application/octet-stream"
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
              val values =
                ContentValues().apply {
                  put(MediaStore.Downloads.DISPLAY_NAME, savedName)
                  put(MediaStore.Downloads.MIME_TYPE, safeMime)
                  put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/LANFileBox")
                  put(MediaStore.Downloads.IS_PENDING, 1)
                }
              val uri = appContext.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: error("Could not create Downloads entry.")
              appContext.contentResolver.openOutputStream(uri)?.use { out ->
                file.inputStream().use { inp -> inp.copyTo(out) }
              } ?: error("Could not write file.")
              values.clear()
              values.put(MediaStore.Downloads.IS_PENDING, 0)
              appContext.contentResolver.update(uri, values, null, null)
            } else {
              val dir = File(appContext.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "LANFileBox").apply { mkdirs() }
              file.copyTo(File(dir, savedName), overwrite = true)
            }
          }
        }
      _uiState.update {
        it.copy(
          statusMessage = res.fold(
            onSuccess = { "Saved $savedName to Downloads." },
            onFailure = { e -> e.message ?: "Failed to save file." },
          )
        )
      }
    }
  }

  fun reactToMessage(chatJid: String, messageId: String, emoji: String) {
    viewModelScope.launch(Dispatchers.IO) {
      val (code, body) = WhatsAppApiClient.reactMessage(appContext, messageId, chatJid, emoji)
      if (code !in 200..299) {
        _uiState.update { it.copy(statusMessage = extractErr(body, "Could not send reaction.")) }
      }
    }
  }

  fun deleteMessage(chatJid: String, messageId: String) {
    viewModelScope.launch(Dispatchers.IO) {
      val (code, body) = WhatsAppApiClient.deleteMessage(appContext, messageId, chatJid)
      if (code in 200..299) {
        _uiState.update { cur ->
          cur.copy(messages = cur.messages.map { if (it.id == messageId) it.copy(deleted = true) else it })
        }
      } else {
        _uiState.update { it.copy(statusMessage = extractErr(body, "Could not delete message.")) }
      }
    }
  }

  fun postTextStatus(text: String, bgHex: String = "#1B8755") {
    val clean = text.trim()
    if (clean.isEmpty()) return
    viewModelScope.launch {
      val payload =
        JSONObject()
          .put("type", "text")
          .put("text", clean)
          .put("backgroundColor", bgHex)
          .toString()
      val (code, body) = withContext(Dispatchers.IO) { WhatsAppApiClient.postStatus(appContext, payload) }
      if (code in 200..299) {
        withContext(Dispatchers.IO) { loadStatusesInternal() }
        _uiState.update { it.copy(statusMessage = "Status published.") }
      } else {
        _uiState.update { it.copy(statusMessage = extractErr(body, "Failed to publish status.")) }
      }
    }
  }

  fun downloadStatusMedia(status: WaStatusItem) {
    _uiState.update { cur ->
      cur.copy(statuses = cur.statuses.map { if (it.id == status.id) it.copy(isDownloadingMedia = true) else it })
    }
    viewModelScope.launch {
      val (code, body) = withContext(Dispatchers.IO) {
        WhatsAppApiClient.downloadStatusMedia(appContext, status.id, status.poster.ifBlank { null })
      }
      if (code in 200..299) {
        withContext(Dispatchers.IO) { loadStatusesInternal() }
        _uiState.update { it.copy(statusMessage = "Status media downloaded.") }
      } else {
        _uiState.update { cur ->
          cur.copy(
            statuses = cur.statuses.map { if (it.id == status.id) it.copy(isDownloadingMedia = false) else it },
            statusMessage = extractErr(body, "Could not download status media."),
          )
        }
      }
    }
  }

  fun markStatusViewed(status: WaStatusItem) {
    viewModelScope.launch {
      val (code, body) = withContext(Dispatchers.IO) {
        WhatsAppApiClient.viewStatus(appContext, status.id, status.poster.ifBlank { null })
      }
      if (code in 200..299) {
        persistViewedStatusId(status.id)
      }
      _uiState.update {
        it.copy(
          statusMessage = if (code in 200..299) "Status marked as viewed." else extractErr(body, "Could not mark status as viewed.")
        )
      }
    }
  }

  fun refreshStatuses() {
    viewModelScope.launch {
      withContext(Dispatchers.IO) { loadStatusesInternal() }
    }
  }

  fun reconnectLiveStream() {
    viewModelScope.launch {
      withContext(Dispatchers.IO) {
        WhatsAppApiClient.reconnectSse(appContext)
        WhatsAppApiClient.fetchStatus(appContext)
        loadChatsInternal()
        loadStatusesInternal()
        _uiState.value.activeChatJid?.let { jid ->
          val (code, body) = WhatsAppApiClient.listMessages(appContext, jid)
          if (code in 200..299) {
            _uiState.update { it.copy(messages = WhatsAppJsonParser.parseMessages(body)) }
          }
        }
      }
      _uiState.update { it.copy(statusMessage = "Live stream reconnected and synced.") }
    }
  }

  fun recoverEngine() {
    viewModelScope.launch {
      val (code, body) = withContext(Dispatchers.IO) { WhatsAppApiClient.recoverEngine(appContext) }
      if (code in 200..299) {
        withContext(Dispatchers.IO) {
          WhatsAppApiClient.fetchStatus(appContext)
          WhatsAppApiClient.reconnectSse(appContext)
          loadChatsInternal()
          loadStatusesInternal()
        }
        _uiState.update { it.copy(statusMessage = "WhatsApp connection recovered.") }
      } else {
        _uiState.update { it.copy(statusMessage = extractErr(body, "Could not recover WhatsApp engine.")) }
      }
    }
  }

  fun buildDiagnosticsText(): String {
    val b = _uiState.value.bridge
    val p = WhatsAppApiClient.probeState.value
    val dims = WhatsAppForegroundService.evaluateHealthDimensions(b, b.engineState == "running")
    fun redact(raw: String): String =
      raw
        .replace(Regex("(?i)(token|pin|password|secret|authorization|cookie|apikey)\\s*[:=]\\s*[^\\s,;]+"), "$1=[redacted]")
        .replace(Regex("\\b\\d{7,15}@(?:s\\.whatsapp\\.net|lid|g\\.us)\\b"), "[redacted-jid]")
        .replace(Regex("\\+?\\b\\d{8,15}\\b"), "[redacted-number]")
    return buildString {
      appendLine("LAN FileBox WhatsApp Live Diagnostics")
      appendLine("Engine: ${b.engineState} | Connection: ${b.connectionState} | Phase: ${b.lastPhase}")
      appendLine("Dimensions: ${dims.overallSummary}")
      if (dims.pipelineStalled) {
        appendLine("Warning: Incoming-message pipeline appears stalled (oldestPendingAgeMs=${dims.oldestPendingAgeMs})")
      }
      appendLine("SSE: ${if (b.sseConnected) "connected" else "disconnected"} | Reconnects: ${b.sseReconnectCount} | Seq: ${b.sseOldestSeq}..${b.sseLatestSeq}")
      appendLine("Last SSE ping ms: ${b.sseLastPingMs} | Last event ms: ${b.sseLastEventMs}")
      appendLine("WS frames: ${b.wsFramesSeen} (last=${b.lastWsFrameAtMs}) | Baileys events: ${b.baileysEventsSeen} (last=${b.lastBaileysEventAtMs})")
      appendLine("Upserts seen: ${b.syncUpsertsSeen} (last=${b.syncLastUpsertAtMs}) | Batches: ${b.upsertBatchesSeen}/${b.upsertBatchesProcessed} (lastProc=${b.lastUpsertProcessedAtMs}) | Stubs: ${b.syncStubEventsSeen} | Silent append: ${b.syncAppendDropped}")
      appendLine("Messages stored/emitted/skipped: ${b.syncMessagesStored}/${b.messagesEmitted}/${b.syncMessagesSkipped} | Last stored ms: ${b.syncLastMessageStoredAtMs} | Last skip: ${b.syncLastMessageSkipReason.ifBlank { "none" }}")
      appendLine("Upsert queue: batches=${b.pendingUpsertBatches} msgs=${b.pendingUpsertMessages} oldestAgeMs=${dims.oldestPendingAgeMs} | lagMs=${b.lastUpsertQueueLagMs}/${b.maxUpsertQueueLagMs} | durMs=${b.lastUpsertBatchDurationMs}/${b.maxUpsertBatchDurationMs}")
      appendLine("History syncs: ${b.historySyncCount} | receivedPendingNotifications: ${b.receivedPendingNotifications?.toString() ?: "unknown"}")
      appendLine("Statuses seen/stored/skipped: ${b.syncStatusesSeen}/${b.syncStatusesStored}/${b.syncStatusesSkipped} | Last skip: ${b.syncLastStatusSkipReason.ifBlank { "none" }}")
      if (p.active || p.lastSuccessfulStage != "none") {
        appendLine("Receive probe: active=${p.active} lastStage=${p.lastSuccessfulStage} (upsert=${p.observedUpsert} store=${p.observedStore} emit=${p.observedNodeEmit} sse=${p.observedAndroidSse} ui=${p.observedNativeUi})")
        if (p.warning.isNotBlank()) appendLine("Probe warning: ${redact(p.warning)}")
      }
      if (b.lastError.isNotBlank()) appendLine("Last error: ${redact(b.lastError)}")
      if (b.lastDisconnectSummary.isNotBlank()) appendLine("Last disconnect: ${redact(b.lastDisconnectSummary)}")
      if (b.recentDiagSummary.isNotBlank()) {
        appendLine("Recent trace:")
        appendLine(redact(b.recentDiagSummary))
      }
    }.trim()
  }

  fun deleteOwnStatus(id: String) {
    viewModelScope.launch {
      val (code, body) = withContext(Dispatchers.IO) { WhatsAppApiClient.deleteStatus(appContext, id) }
      if (code in 200..299) {
        withContext(Dispatchers.IO) { loadStatusesInternal() }
      } else {
        _uiState.update { it.copy(statusMessage = extractErr(body, "Could not delete status.")) }
      }
    }
  }

  private fun loadChatsInternal() {
    val (code, body) = WhatsAppApiClient.listChats(appContext)
    if (code !in 200..299) return
    val out = WhatsAppJsonParser.parseChats(body)
    _uiState.update { it.copy(chats = out) }
  }

  private fun loadContactsInternal(search: String, savedOnly: Boolean? = null) {
    val (code, body) = WhatsAppApiClient.listContacts(appContext, search = search, savedOnly = savedOnly)
    if (code !in 200..299) return
    val arr = runCatching { JSONObject(body).optJSONArray("contacts") }.getOrNull() ?: return
    val out = ArrayList<WaContactItem>(arr.length())
    for (i in 0 until arr.length()) {
      val o = arr.optJSONObject(i) ?: continue
      out.add(
        WaContactItem(
          jid = o.optString("jid", ""),
          name = o.optString("name", o.optString("jid", "")),
          phone = o.optString("phone", ""),
          saved = o.optBoolean("saved", false),
        )
      )
    }
    _uiState.update { it.copy(contacts = out) }
  }

  private fun loadStatusesInternal() {
    val (code, body) = WhatsAppApiClient.listStatuses(appContext)
    if (code !in 200..299) return
    val out = WhatsAppJsonParser.parseStatuses(body)
    _uiState.update { it.copy(statuses = out) }
  }

  fun searchCachedMessages(query: String) {
    val trimmed = query.trim()
    if (trimmed.length < 2) {
      _uiState.update { it.copy(cachedSearchResults = emptyList()) }
      return
    }
    viewModelScope.launch {
      val hits = withContext(Dispatchers.IO) {
        WhatsAppOfflineStore.searchCachedMessages(appContext, trimmed, limit = 40)
      }
      _uiState.update { it.copy(cachedSearchResults = hits) }
    }
  }

  fun updateCacheRetentionDays(days: Int) {
    WhatsAppOfflineStore.setCacheRetentionDays(appContext, days)
    _uiState.update { it.copy(cacheRetentionDays = days) }
    viewModelScope.launch {
      val removed = withContext(Dispatchers.IO) {
        if (days > 0) WhatsAppOfflineStore.pruneCacheOlderThanDays(appContext, days) else 0
      }
      val bytes = withContext(Dispatchers.IO) { WhatsAppOfflineStore.computeCacheSizeBytes(appContext) }
      _uiState.update {
        it.copy(
          offlineCacheBytes = bytes,
          statusMessage =
            when {
              days <= 0 -> "Offline cache auto-cleanup disabled."
              removed > 0 -> "Auto-cleanup set to ${days}d and removed $removed old item(s)."
              else -> "Auto-cleanup set to ${days}d."
            },
        )
      }
    }
  }

  fun clearMediaCacheNow() {
    viewModelScope.launch {
      val freed = withContext(Dispatchers.IO) { WhatsAppOfflineStore.clearOfflineAndMediaCache(appContext) }
      val bytes = withContext(Dispatchers.IO) { WhatsAppOfflineStore.computeCacheSizeBytes(appContext) }
      val storage = withContext(Dispatchers.IO) { WhatsAppKeystoreManager.computePrivateStorageBytes(appContext) }
      _uiState.update {
        it.copy(
          offlineCacheBytes = bytes,
          storageBytes = storage,
          cachedSearchResults = emptyList(),
          statusMessage = "Cleared cached messages & media (${com.example.DeviceStats.formatBytes(freed)} freed).",
        )
      }
    }
  }

  fun listSharedStorageCandidates(rootDir: File, query: String = ""): List<File> {
    if (!rootDir.exists() || !rootDir.isDirectory) return emptyList()
    val q = query.trim().lowercase()
    val out = ArrayList<File>()
    fun walk(dir: File, depth: Int) {
      if (depth > 3 || out.size >= 150) return
      val children = dir.listFiles() ?: return
      for (f in children) {
        if (f.name.startsWith(".")) continue
        if (f.isDirectory) {
          walk(f, depth + 1)
        } else if (f.isFile && f.length() in 1L..MAX_MEDIA_SEND_BYTES.toLong()) {
          if (q.isEmpty() || f.name.lowercase().contains(q)) {
            out.add(f)
          }
        }
      }
    }
    walk(rootDir, 0)
    return out.sortedByDescending { it.lastModified() }.take(80)
  }

  fun sendSharedStorageFile(toJid: String, file: File, caption: String = "") {
    if (!file.isFile) {
      _uiState.update { it.copy(statusMessage = "Selected file does not exist.") }
      return
    }
    sendLocalFileInternal(
      toJid = toJid,
      file = file,
      forcedType = null,
      forcedMime = null,
      caption = caption,
      deleteAfterSend = false,
    )
  }

  fun sendVoiceNoteFile(toJid: String, audioFile: File, isOpusOgg: Boolean) {
    if (!audioFile.isFile || audioFile.length() == 0L) {
      runCatching { audioFile.delete() }
      _uiState.update { it.copy(statusMessage = "Recorded voice note was empty.") }
      return
    }
    sendLocalFileInternal(
      toJid = toJid,
      file = audioFile,
      forcedType = if (isOpusOgg) "voice" else "audio",
      forcedMime = if (isOpusOgg) "audio/ogg; codecs=opus" else "audio/mp4",
      caption = "",
      deleteAfterSend = true,
    )
  }

  private fun sendLocalFileInternal(
    toJid: String,
    file: File,
    forcedType: String?,
    forcedMime: String?,
    caption: String,
    deleteAfterSend: Boolean,
  ) {
    val quotedId = _uiState.value.replyingTo?.id
    viewModelScope.launch {
      _uiState.update { it.copy(isBusy = true, statusMessage = "Sending ${file.name}…") }
      val res =
        withContext(Dispatchers.IO) {
          try {
            if (file.length() > MAX_MEDIA_SEND_BYTES) error("File is larger than 20 MB.")
            val fileName = file.name.ifBlank { "attachment" }
            val effectiveMime = forcedMime ?: guessMimeFromName(fileName)
            val resolvedType = forcedType ?: inferWaMediaType(effectiveMime, fileName)
            val bytes = file.readBytes()
            val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
            val mediaObj =
              JSONObject()
                .put("base64", b64)
                .put("mimetype", effectiveMime)
                .put("fileName", fileName)
            if (resolvedType == "voice") {
              mediaObj.put("ptt", true)
            }
            val payload =
              JSONObject()
                .put("to", toJid)
                .put("type", resolvedType)
                .put("fileName", fileName)
                .put("media", mediaObj)
            if (caption.trim().isNotEmpty()) {
              payload.put("caption", caption.trim())
            }
            if (!quotedId.isNullOrBlank()) {
              payload.put("quoted", quotedId)
            }
            Result.success(resolvedType to WhatsAppApiClient.sendMessage(appContext, payload.toString()))
          } catch (t: Throwable) {
            Result.failure(t)
          } finally {
            if (deleteAfterSend) {
              runCatching { file.delete() }
            }
          }
        }
      res.fold(
        onSuccess = { (typeLabel, resp) ->
          val (code, body) = resp
          if (code in 200..299) {
            _uiState.update { it.copy(isBusy = false, replyingTo = null, statusMessage = "") }
            refreshActiveChat()
          } else {
            _uiState.update { it.copy(isBusy = false, statusMessage = extractErr(body, "Failed to send $typeLabel.")) }
          }
        },
        onFailure = { err ->
          _uiState.update { it.copy(isBusy = false, statusMessage = err.message ?: "Failed to send file.") }
        },
      )
    }
  }

  private fun extractErr(body: String, fallback: String): String = normalizeApiError(body, fallback)
}
