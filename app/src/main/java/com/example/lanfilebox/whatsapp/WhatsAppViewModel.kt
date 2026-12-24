package com.example.lanfilebox.whatsapp

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

data class WaChatSummary(
  val id: String,
  val displayName: String,
  val phone: String,
  val lastText: String,
  val lastTimestamp: Long,
  val unread: Int,
)

data class WaMessageItem(
  val id: String,
  val fromMe: Boolean,
  val text: String,
  val type: String,
  val timestamp: Long,
  val status: String,
  val viewOnce: Boolean,
)

data class WaContactItem(
  val jid: String,
  val name: String,
  val phone: String,
  val saved: Boolean,
)

data class WaStatusItem(
  val id: String,
  val poster: String,
  val posterName: String,
  val fromMe: Boolean,
  val type: String,
  val text: String,
  val timestamp: Long,
)

data class WhatsAppUiState(
  val bridge: WhatsAppBridgeState = WhatsAppBridgeState(),
  val engine: EngineManagerSnapshot = EngineManagerSnapshot(),
  val qrText: String = "",
  val pairingCode: String = "",
  val statusMessage: String = "",
  val isBusy: Boolean = false,
  val chats: List<WaChatSummary> = emptyList(),
  val activeChatJid: String? = null,
  val activeChatTitle: String = "",
  val messages: List<WaMessageItem> = emptyList(),
  val contacts: List<WaContactItem> = emptyList(),
  val statuses: List<WaStatusItem> = emptyList(),
  val storageBytes: Long = 0L,
  val loopbackPort: Int = WhatsAppKeystoreManager.DEFAULT_PORT,
)

class WhatsAppViewModel(application: Application) : AndroidViewModel(application) {
  private val appContext = application.applicationContext
  private val _uiState = MutableStateFlow(WhatsAppUiState())
  val uiState: StateFlow<WhatsAppUiState> = _uiState.asStateFlow()

  init {
    viewModelScope.launch {
      WhatsAppApiClient.state.collect { b ->
        _uiState.update { it.copy(bridge = b) }
      }
    }
    viewModelScope.launch {
      WhatsAppEngineManager.snapshot.collect { snap ->
        _uiState.update { it.copy(engine = snap) }
      }
    }
    refreshRuntimeInfo()
  }

  fun refreshRuntimeInfo() {
    val engineSnap = WhatsAppEngineManager.initialize(appContext)
    val check = WhatsAppNodeBridge.inspectRuntime(appContext)
    val storage = WhatsAppKeystoreManager.computePrivateStorageBytes(appContext)
    val port = WhatsAppKeystoreManager.getLoopbackPort(appContext)
    WhatsAppApiClient.updateEngineState {
      it.copy(
        engineState = if (!check.available) "runtime_missing" else it.engineState,
        runtimeAvailable = check.available,
        runtimeMessage = check.detailMessage,
      )
    }
    _uiState.update { it.copy(engine = engineSnap, storageBytes = storage, loopbackPort = port) }
    if (check.available && WhatsAppApiClient.state.value.engineState == "running") {
      refreshAllData()
    }
  }

  fun installAndStart() {
    val started = WhatsAppEngineManager.startInstallOrRepair(appContext, autoStart = true)
    if (!started) {
      _uiState.update { it.copy(statusMessage = "Installation is already in progress.") }
    } else {
      _uiState.update { it.copy(statusMessage = "Starting WhatsApp engine setup…") }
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

  fun dismissUpdate() {
    WhatsAppEngineManager.dismissUpdate()
  }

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
    WhatsAppEngineManager.stopEngine(appContext)
    _uiState.update { it.copy(statusMessage = "Local WhatsApp engine stopped.", qrText = "", pairingCode = "") }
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
      }
      _uiState.update { it.copy(isBusy = false) }
    }
  }

  fun fetchQr() {
    viewModelScope.launch {
      val (code, body) = withContext(Dispatchers.IO) { WhatsAppApiClient.fetchQr(appContext) }
      if (code in 200..299) {
        val qr = runCatching { JSONObject(body).optString("qr", "") }.getOrDefault("")
        _uiState.update { it.copy(qrText = qr, statusMessage = if (qr.isNotBlank()) "QR updated — scan in WhatsApp Linked Devices." else "No QR waiting.") }
      } else {
        _uiState.update { it.copy(qrText = "", statusMessage = extractErr(body, "No QR available right now.")) }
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
            statusMessage = if (pc.isNotBlank()) "Pairing code generated — enter it on your phone to finish linking." else "WhatsApp did not return a pairing code.",
          )
        }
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
        WhatsAppForegroundService.stopService(appContext)
        _uiState.update {
          it.copy(
            isBusy = false,
            qrText = "",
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
    _uiState.update { it.copy(activeChatJid = jid, activeChatTitle = title, messages = emptyList()) }
    viewModelScope.launch {
      withContext(Dispatchers.IO) {
        val (code, body) = WhatsAppApiClient.listMessages(appContext, jid)
        if (code in 200..299) {
          val parsed = parseMessages(body)
          _uiState.update { it.copy(messages = parsed) }
        }
      }
    }
  }

  fun closeChat() {
    _uiState.update { it.copy(activeChatJid = null, activeChatTitle = "", messages = emptyList()) }
  }

  fun sendTextMessage(toJid: String, text: String) {
    val clean = text.trim()
    if (clean.isEmpty()) return
    viewModelScope.launch {
      val payload = JSONObject().put("to", toJid).put("type", "text").put("text", clean).toString()
      val (code, body) = withContext(Dispatchers.IO) { WhatsAppApiClient.sendMessage(appContext, payload) }
      if (code in 200..299) {
        openChat(toJid, _uiState.value.activeChatTitle.ifBlank { toJid })
      } else {
        _uiState.update { it.copy(statusMessage = extractErr(body, "Failed to send message.")) }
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
    val arr = runCatching { JSONObject(body).optJSONArray("chats") }.getOrNull() ?: return
    val out = ArrayList<WaChatSummary>(arr.length())
    for (i in 0 until arr.length()) {
      val o = arr.optJSONObject(i) ?: continue
      val contact = o.optJSONObject("contact")
      val id = o.optString("id", "")
      val name = contact?.optString("name", "").orEmpty().ifBlank { o.optString("name", id) }
      val phone = contact?.optString("phone", "").orEmpty()
      val last = o.optJSONObject("lastMessage")
      out.add(
        WaChatSummary(
          id = id,
          displayName = name,
          phone = phone,
          lastText = last?.optString("text", last.optString("type", "")).orEmpty(),
          lastTimestamp = last?.optLong("timestamp", o.optLong("timestamp", 0L)) ?: 0L,
          unread = o.optInt("unreadCount", 0),
        )
      )
    }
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
    val arr = runCatching { JSONObject(body).optJSONArray("statuses") }.getOrNull() ?: return
    val out = ArrayList<WaStatusItem>(arr.length())
    for (i in 0 until arr.length()) {
      val o = arr.optJSONObject(i) ?: continue
      out.add(
        WaStatusItem(
          id = o.optString("id", ""),
          poster = o.optString("poster", ""),
          posterName = o.optString("fromName", o.optString("posterName", o.optString("poster", ""))),
          fromMe = o.optBoolean("fromMe", false),
          type = o.optString("type", "text"),
          text = o.optString("text", ""),
          timestamp = o.optLong("timestamp", 0L),
        )
      )
    }
    _uiState.update { it.copy(statuses = out) }
  }

  private fun parseMessages(body: String): List<WaMessageItem> {
    val arr = runCatching { JSONObject(body).optJSONArray("messages") }.getOrNull() ?: return emptyList()
    val out = ArrayList<WaMessageItem>(arr.length())
    for (i in 0 until arr.length()) {
      val o = arr.optJSONObject(i) ?: continue
      out.add(
        WaMessageItem(
          id = o.optString("id", ""),
          fromMe = o.optBoolean("fromMe", false),
          text = o.optString("text", ""),
          type = o.optString("type", "text"),
          timestamp = o.optLong("timestamp", 0L),
          status = o.optString("status", ""),
          viewOnce = o.optBoolean("viewOnce", false),
        )
      )
    }
    return out
  }

  private fun extractErr(body: String, fallback: String): String {
    return runCatching {
      val obj = JSONObject(body)
      obj.optJSONObject("error")?.optString("message").orEmpty()
        .ifBlank { obj.optString("message", fallback) }
    }.getOrDefault(fallback)
  }
}
