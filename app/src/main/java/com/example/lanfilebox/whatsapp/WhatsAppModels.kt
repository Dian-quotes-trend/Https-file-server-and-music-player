package com.example.lanfilebox.whatsapp

import android.graphics.Bitmap
import org.json.JSONObject

data class WaReactionItem(
  val emoji: String,
  val from: String,
  val fromMe: Boolean,
)

data class WaChatSummary(
  val id: String,
  val displayName: String,
  val phone: String,
  val lastText: String,
  val lastType: String = "text",
  val lastFromMe: Boolean = false,
  val lastViewOnce: Boolean = false,
  val lastDeleted: Boolean = false,
  val lastTimestamp: Long = 0L,
  val unread: Int = 0,
) {
  fun previewSnippet(): String {
    if (lastDeleted) return "This message was deleted"
    val typeLabel =
      when (lastType) {
        "image" -> "Photo"
        "video" -> "Video"
        "gif" -> "GIF"
        "voice" -> "Voice message"
        "audio" -> "Audio"
        "video_note" -> "Video note"
        "sticker" -> "Sticker"
        "document" -> "Document"
        "location" -> "Location"
        "contact" -> "Contact"
        "poll" -> "Poll"
        "deleted" -> "This message was deleted"
        else -> ""
      }
    val prefix = if (lastViewOnce) "View once · " else ""
    val body = lastText.trim()
    val content =
      when {
        typeLabel.isNotBlank() && body.isNotBlank() && lastType != "document" -> "$typeLabel: $body"
        typeLabel.isNotBlank() && body.isNotBlank() && lastType == "document" -> body
        typeLabel.isNotBlank() -> typeLabel
        body.isNotBlank() -> body
        else -> phone
      }
    return prefix + content
  }
}

data class WaMessageItem(
  val id: String,
  val chat: String = "",
  val fromMe: Boolean,
  val fromName: String = "",
  val text: String,
  val type: String,
  val timestamp: Long,
  val status: String,
  val viewOnce: Boolean,
  val edited: Boolean = false,
  val deleted: Boolean = false,
  val mediaPath: String? = null,
  val mediaUrl: String? = null,
  val mimetype: String? = null,
  val fileName: String? = null,
  val mediaSizeBytes: Long = 0L,
  val durationSeconds: Int = 0,
  val isPtt: Boolean = false,
  val isGif: Boolean = false,
  val isAnimated: Boolean = false,
  val locationLat: Double? = null,
  val locationLng: Double? = null,
  val locationName: String? = null,
  val locationAddress: String? = null,
  val contactSummary: String? = null,
  val pollOptions: List<String> = emptyList(),
  val quotedId: String? = null,
  val quotedFrom: String? = null,
  val reactions: List<WaReactionItem> = emptyList(),
  val isDownloadingMedia: Boolean = false,
) {
  val hasMediaType: Boolean
    get() = type in setOf("image", "video", "gif", "audio", "voice", "sticker", "document", "video_note")

  fun replyPreviewText(): String {
    if (deleted) return "This message was deleted"
    val body = text.trim()
    val label =
      when (type) {
        "image" -> "Photo"
        "video" -> "Video"
        "gif" -> "GIF"
        "voice" -> "Voice message"
        "audio" -> fileName ?: "Audio"
        "video_note" -> "Video note"
        "sticker" -> "Sticker"
        "document" -> fileName ?: "Document"
        "location" -> locationName ?: "Location"
        "contact" -> contactSummary ?: "Contact"
        "poll" -> "Poll"
        else -> ""
      }
    return when {
      type == "document" && !fileName.isNullOrBlank() -> fileName
      label.isNotBlank() && body.isNotBlank() -> "$label: $body"
      label.isNotBlank() -> label
      body.isNotBlank() -> body
      else -> "Message"
    }
  }
}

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
  val posterPhone: String = "",
  val fromMe: Boolean,
  val type: String,
  val text: String,
  val timestamp: Long,
  val mediaPath: String? = null,
  val mediaUrl: String? = null,
  val mimetype: String? = null,
  val fileName: String? = null,
  val mediaSizeBytes: Long = 0L,
  val durationSeconds: Int = 0,
  val isDownloadingMedia: Boolean = false,
) {
  val hasMediaType: Boolean
    get() = type in setOf("image", "video", "gif", "audio", "voice", "sticker", "document", "video_note")
}

data class WaStatusGroup(
  val groupKey: String,
  val displayName: String,
  val phone: String,
  val isMine: Boolean,
  val items: List<WaStatusItem>,
  val latestTimestamp: Long,
  val unviewedCount: Int,
) {
  val totalCount: Int get() = items.size
  val hasUnviewed: Boolean get() = unviewedCount > 0
}

sealed interface WaQrState {
  data object Idle : WaQrState
  data object Loading : WaQrState
  data class Ready(val updatedAtMs: Long) : WaQrState
  data class Expired(val reason: String) : WaQrState
  data class Error(val message: String) : WaQrState
}

data class CachedMessageSearchHit(
  val chatJid: String,
  val chatName: String,
  val messageId: String,
  val senderName: String,
  val snippet: String,
  val timestamp: Long,
)

data class WhatsAppUiState(
  val bridge: WhatsAppBridgeState = WhatsAppBridgeState(),
  val engine: EngineManagerSnapshot = EngineManagerSnapshot(),
  val qrText: String = "",
  val qrBitmap: Bitmap? = null,
  val qrState: WaQrState = WaQrState.Idle,
  val pairingCode: String = "",
  val statusMessage: String = "",
  val isBusy: Boolean = false,
  val chats: List<WaChatSummary> = emptyList(),
  val activeChatJid: String? = null,
  val activeChatTitle: String = "",
  val messages: List<WaMessageItem> = emptyList(),
  val replyingTo: WaMessageItem? = null,
  val contacts: List<WaContactItem> = emptyList(),
  val statuses: List<WaStatusItem> = emptyList(),
  val viewedStatusIds: Set<String> = emptySet(),
  val storageBytes: Long = 0L,
  val loopbackPort: Int = WhatsAppKeystoreManager.DEFAULT_PORT,
  val cacheRetentionDays: Int = 0,
  val offlineCacheBytes: Long = 0L,
  val cachedSearchResults: List<CachedMessageSearchHit> = emptyList(),
)

internal object WhatsAppJsonParser {
  fun parseMessageObject(o: JSONObject): WaMessageItem {
    val media = o.optJSONObject("media")
    val loc = o.optJSONObject("location")
    val contactsArr = o.optJSONArray("contacts")
    val contactSummary =
      if (contactsArr != null && contactsArr.length() > 0) {
        val names = ArrayList<String>(contactsArr.length())
        for (i in 0 until contactsArr.length()) {
          val n = contactsArr.optJSONObject(i)?.optString("name", "").orEmpty().trim()
          if (n.isNotEmpty()) names.add(n)
        }
        names.joinToString(", ").ifBlank { "${contactsArr.length()} contact(s)" }
      } else {
        null
      }
    val optsArr = o.optJSONArray("options")
    val pollOptions =
      if (optsArr != null) {
        (0 until optsArr.length()).mapNotNull { idx -> optsArr.optString(idx, "").takeIf { it.isNotBlank() } }
      } else {
        emptyList()
      }
    val rxArr = o.optJSONArray("reactions")
    val reactions =
      if (rxArr != null) {
        (0 until rxArr.length()).mapNotNull { idx ->
          val r = rxArr.optJSONObject(idx) ?: return@mapNotNull null
          val em = r.optString("emoji", "")
          if (em.isBlank()) null
          else WaReactionItem(emoji = em, from = r.optString("from", ""), fromMe = r.optBoolean("fromMe", false))
        }
      } else {
        emptyList()
      }
    val quoted = o.optJSONObject("quoted")
    val mediaPath = media?.optString("path", "")?.takeIf { it.isNotBlank() && it != "null" }
    val mediaUrl = media?.optString("url", "")?.takeIf { it.isNotBlank() && it != "null" }
    val mimetype = media?.optString("mimetype", "")?.takeIf { it.isNotBlank() && it != "null" }
    val fileName = media?.optString("fileName", "")?.takeIf { it.isNotBlank() && it != "null" }
    val locName = loc?.optString("name", "")?.takeIf { it.isNotBlank() && it != "null" }
    val locAddr = loc?.optString("address", "")?.takeIf { it.isNotBlank() && it != "null" }
    return WaMessageItem(
      id = o.optString("id", ""),
      chat = o.optString("chat", ""),
      fromMe = o.optBoolean("fromMe", false),
      fromName = o.optString("fromName", "").takeIf { it != "null" }.orEmpty(),
      text = o.optString("text", ""),
      type = o.optString("type", "text").ifBlank { "text" },
      timestamp = o.optLong("timestamp", 0L),
      status = o.optString("status", "").takeIf { it != "null" }.orEmpty(),
      viewOnce = o.optBoolean("viewOnce", false),
      edited = o.optBoolean("edited", false),
      deleted = o.optBoolean("deleted", false),
      mediaPath = mediaPath,
      mediaUrl = mediaUrl,
      mimetype = mimetype,
      fileName = fileName,
      mediaSizeBytes = media?.optLong("size", 0L) ?: 0L,
      durationSeconds = media?.optInt("seconds", 0) ?: 0,
      isPtt = media?.optBoolean("ptt", false) ?: false,
      isGif = media?.optBoolean("gif", false) ?: false,
      isAnimated = media?.optBoolean("animated", false) ?: false,
      locationLat = if (loc != null && loc.has("latitude") && !loc.isNull("latitude")) loc.optDouble("latitude") else null,
      locationLng = if (loc != null && loc.has("longitude") && !loc.isNull("longitude")) loc.optDouble("longitude") else null,
      locationName = locName,
      locationAddress = locAddr,
      contactSummary = contactSummary,
      pollOptions = pollOptions,
      quotedId = quoted?.optString("id", "")?.takeIf { it.isNotBlank() && it != "null" },
      quotedFrom = quoted?.optString("from", "")?.takeIf { it.isNotBlank() && it != "null" },
      reactions = reactions,
    )
  }

  fun parseMessages(body: String): List<WaMessageItem> {
    val arr = runCatching { JSONObject(body).optJSONArray("messages") }.getOrNull() ?: return emptyList()
    val out = ArrayList<WaMessageItem>(arr.length())
    for (i in 0 until arr.length()) {
      val o = arr.optJSONObject(i) ?: continue
      out.add(parseMessageObject(o))
    }
    return out
  }

  fun parseChats(body: String): List<WaChatSummary> {
    val arr = runCatching { JSONObject(body).optJSONArray("chats") }.getOrNull() ?: return emptyList()
    val out = ArrayList<WaChatSummary>(arr.length())
    for (i in 0 until arr.length()) {
      val o = arr.optJSONObject(i) ?: continue
      val contact = o.optJSONObject("contact")
      val id = o.optString("id", "")
      val name = contact?.optString("name", "").takeIf { !it.isNullOrBlank() && it != "null" } ?: o.optString("name", id)
      val phone = contact?.optString("phone", "").takeIf { !it.isNullOrBlank() && it != "null" }.orEmpty()
      val last = o.optJSONObject("lastMessage")
      out.add(
        WaChatSummary(
          id = id,
          displayName = name,
          phone = phone,
          lastText = last?.optString("text", "").takeIf { !it.isNullOrBlank() && it != "null" }.orEmpty(),
          lastType = last?.optString("type", "text").takeIf { !it.isNullOrBlank() && it != "null" } ?: "text",
          lastFromMe = last?.optBoolean("fromMe", false) ?: false,
          lastViewOnce = last?.optBoolean("viewOnce", false) ?: false,
          lastDeleted = last?.optBoolean("deleted", false) ?: false,
          lastTimestamp = last?.optLong("timestamp", o.optLong("lastMessageAt", o.optLong("timestamp", 0L))) ?: o.optLong("lastMessageAt", 0L),
          unread = o.optInt("unreadCount", o.optInt("unread", 0)),
        )
      )
    }
    return out
  }

  private fun optCleanString(o: JSONObject?, key: String): String {
    if (o == null || !o.has(key) || o.isNull(key)) return ""
    val value = o.optString(key, "").trim()
    return if (value.equals("null", ignoreCase = true)) "" else value
  }

  fun parseStatuses(body: String): List<WaStatusItem> {
    val arr = runCatching { JSONObject(body).optJSONArray("statuses") }.getOrNull() ?: return emptyList()
    val out = ArrayList<WaStatusItem>(arr.length())
    for (i in 0 until arr.length()) {
      val o = arr.optJSONObject(i) ?: continue
      val media = o.optJSONObject("media")
      val poster = optCleanString(o, "poster").ifBlank { optCleanString(o, "from") }
      val phoneFromJid =
        if (poster.endsWith("@s.whatsapp.net")) poster.substringBefore("@").filter { it.isDigit() }
        else ""
      val posterPhone = optCleanString(o, "posterPhone").ifBlank { phoneFromJid }
      val rawName =
        optCleanString(o, "fromName")
          .ifBlank { optCleanString(o, "posterName") }
          .ifBlank { optCleanString(o, "pushName") }
      val fromMe = o.optBoolean("fromMe", false)
      val displaySender =
        when {
          fromMe -> "My Status"
          rawName.isNotBlank() && !rawName.endsWith("@lid") -> rawName
          posterPhone.isNotBlank() -> "+$posterPhone"
          rawName.isNotBlank() -> rawName
          poster.isNotBlank() -> poster
          else -> "Unknown"
        }
      out.add(
        WaStatusItem(
          id = optCleanString(o, "id"),
          poster = poster,
          posterName = displaySender,
          posterPhone = posterPhone,
          fromMe = fromMe,
          type = optCleanString(o, "type").ifBlank { "text" },
          text = optCleanString(o, "text"),
          timestamp = o.optLong("timestamp", 0L),
          mediaPath = optCleanString(media, "path").ifBlank { null },
          mediaUrl = optCleanString(media, "url").ifBlank { null },
          mimetype = optCleanString(media, "mimetype").ifBlank { null },
          fileName = optCleanString(media, "fileName").ifBlank { null },
          mediaSizeBytes = media?.optLong("size", 0L) ?: 0L,
          durationSeconds = media?.optInt("seconds", 0) ?: 0,
        )
      )
    }
    return out
  }

  fun jidsMatch(a: String?, b: String?): Boolean {
    if (a.isNullOrBlank() || b.isNullOrBlank()) return false
    val ca = a.trim().lowercase()
    val cb = b.trim().lowercase()
    if (ca == cb) return true
    val da = ca.substringBefore("@").substringBefore(":").filter { it.isDigit() }
    val db = cb.substringBefore("@").substringBefore(":").filter { it.isDigit() }
    return da.isNotEmpty() && da == db
  }

  fun groupStatusesBySender(
    statuses: List<WaStatusItem>,
    viewedIds: Set<String> = emptySet(),
  ): List<WaStatusGroup> {
    if (statuses.isEmpty()) return emptyList()
    val grouped = LinkedHashMap<String, MutableList<WaStatusItem>>()
    for (s in statuses) {
      val key =
        when {
          s.fromMe -> "__me__"
          s.posterPhone.isNotBlank() -> "pn:${s.posterPhone}"
          s.poster.isNotBlank() -> "jid:${s.poster.trim().lowercase()}"
          else -> "name:${s.posterName.trim().lowercase()}"
        }
      grouped.getOrPut(key) { mutableListOf() }.add(s)
    }
    return grouped.entries.map { (key, rawList) ->
      val ordered = rawList.sortedBy { it.timestamp }
      val first = ordered.last()
      val isMine = first.fromMe
      val bestName =
        if (isMine) {
          "My Status"
        } else {
          ordered.firstOrNull { !it.posterName.endsWith("@lid") && it.posterName.isNotBlank() }?.posterName
            ?: first.posterName
        }
      val bestPhone = ordered.firstOrNull { it.posterPhone.isNotBlank() }?.posterPhone.orEmpty()
      val unviewed = if (isMine) 0 else ordered.count { it.id !in viewedIds }
      WaStatusGroup(
        groupKey = key,
        displayName = bestName,
        phone = bestPhone,
        isMine = isMine,
        items = ordered,
        latestTimestamp = ordered.maxOfOrNull { it.timestamp } ?: 0L,
        unviewedCount = unviewed,
      )
    }.sortedWith(
      compareByDescending<WaStatusGroup> { it.isMine }
        .thenByDescending { it.hasUnviewed }
        .thenByDescending { it.latestTimestamp }
    )
  }
}
