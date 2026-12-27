package com.example.lanfilebox.whatsapp

import android.content.Context
import android.webkit.MimeTypeMap
import java.io.File
import java.util.Locale
import org.json.JSONArray
import org.json.JSONObject

/**
 * Persists normalized WhatsApp chats, messages, contacts, and statuses in app-private storage
 * so synced conversations remain readable even when the local Node.js engine is offline.
 * Also provides safe read-only fallback for already-downloaded media inside layout.mediaDir.
 */
object WhatsAppOfflineStore {
  private const val FILE_CHATS = "offline_chats.json"
  private const val FILE_CONTACTS = "offline_contacts.json"
  private const val FILE_STATUSES = "offline_statuses.json"
  private const val DIR_MESSAGES = "offline_messages"

  private fun storeDir(context: Context): File =
    WhatsAppKeystoreManager.ensureStorageLayout(context).storeDir

  private fun messagesDir(context: Context): File =
    File(storeDir(context), DIR_MESSAGES).apply { if (!exists()) mkdirs() }

  private fun safeKey(jid: String): String =
    jid.trim().replace(Regex("[^a-zA-Z0-9@._-]"), "_").ifBlank { "unknown" }

  private fun writeAtomic(target: File, content: String) {
    runCatching {
      target.parentFile?.mkdirs()
      val tmp = File(target.parentFile, "${target.name}.tmp")
      tmp.writeText(content, Charsets.UTF_8)
      if (!tmp.renameTo(target)) {
        target.writeText(content, Charsets.UTF_8)
        tmp.delete()
      }
    }
  }

  private fun readFileOrNull(file: File): String? {
    if (!file.isFile) return null
    return runCatching { file.readText(Charsets.UTF_8) }.getOrNull()?.takeIf { it.isNotBlank() }
  }

  private fun markOffline(obj: JSONObject): String =
    obj.put("offline", true).toString()

  fun saveChats(context: Context, rawJson: String) {
    runCatching {
      val obj = JSONObject(rawJson)
      if (!obj.has("chats")) return
      writeAtomic(File(storeDir(context), FILE_CHATS), obj.toString())
    }
  }

  fun saveContacts(context: Context, rawJson: String) {
    runCatching {
      val obj = JSONObject(rawJson)
      if (!obj.has("contacts")) return
      writeAtomic(File(storeDir(context), FILE_CONTACTS), obj.toString())
    }
  }

  fun saveStatuses(context: Context, rawJson: String) {
    runCatching {
      val obj = JSONObject(rawJson)
      if (!obj.has("statuses")) return
      writeAtomic(File(storeDir(context), FILE_STATUSES), obj.toString())
    }
  }

  fun saveMessages(context: Context, jid: String, rawJson: String) {
    if (jid.isBlank()) return
    runCatching {
      val obj = JSONObject(rawJson)
      if (!obj.has("messages")) return
      writeAtomic(File(messagesDir(context), "${safeKey(jid)}.json"), obj.toString())
    }
  }

  fun loadChatsJson(context: Context, limit: Int = 100, offset: Int = 0): String? {
    val cached = readFileOrNull(File(storeDir(context), FILE_CHATS))
    if (cached != null) {
      return runCatching {
        val obj = JSONObject(cached)
        val arr = obj.optJSONArray("chats") ?: JSONArray()
        val sliced = JSONArray()
        val start = offset.coerceAtLeast(0).coerceAtMost(arr.length())
        val end = (start + limit.coerceAtLeast(1)).coerceAtMost(arr.length())
        for (i in start until end) sliced.put(arr.opt(i))
        markOffline(JSONObject().put("total", arr.length()).put("chats", sliced))
      }.getOrNull()
    }
    return buildChatsFromRawStore(context, limit, offset)
  }

  fun loadContactsJson(
    context: Context,
    search: String = "",
    savedOnly: Boolean? = null,
    limit: Int = 100,
    offset: Int = 0,
  ): String? {
    val cached = readFileOrNull(File(storeDir(context), FILE_CONTACTS))
    val baseArray: JSONArray? =
      if (cached != null) {
        runCatching { JSONObject(cached).optJSONArray("contacts") }.getOrNull()
      } else {
        buildContactsArrayFromRawStore(context)
      }
    if (baseArray == null) return null
    val q = search.trim().lowercase(Locale.ROOT)
    val qDigits = q.filter { it.isDigit() }
    val filtered = ArrayList<JSONObject>(baseArray.length())
    for (i in 0 until baseArray.length()) {
      val c = baseArray.optJSONObject(i) ?: continue
      val isSaved = c.optBoolean("saved", false)
      if (savedOnly != null && isSaved != savedOnly) continue
      if (q.isNotEmpty()) {
        val name = c.optString("name", "").lowercase(Locale.ROOT)
        val push = c.optString("pushName", "").lowercase(Locale.ROOT)
        val phone = c.optString("phone", "")
        val match = name.contains(q) || push.contains(q) || (qDigits.isNotEmpty() && phone.contains(qDigits))
        if (!match) continue
      }
      filtered.add(c)
    }
    val sliced = JSONArray()
    val start = offset.coerceAtLeast(0).coerceAtMost(filtered.size)
    val end = (start + limit.coerceAtLeast(1)).coerceAtMost(filtered.size)
    for (i in start until end) sliced.put(filtered[i])
    return markOffline(JSONObject().put("total", filtered.size).put("contacts", sliced))
  }

  fun loadMessagesJson(
    context: Context,
    jid: String,
    limit: Int = 50,
    before: String? = null,
  ): String? {
    if (jid.isBlank()) return null
    val cached = readFileOrNull(File(messagesDir(context), "${safeKey(jid)}.json"))
    val arr: JSONArray? =
      if (cached != null) {
        runCatching { JSONObject(cached).optJSONArray("messages") }.getOrNull()
      } else {
        buildMessagesArrayFromRawStore(context, jid)
      }
    if (arr == null) return null
    val list = ArrayList<JSONObject>(arr.length())
    for (i in 0 until arr.length()) {
      val m = arr.optJSONObject(i) ?: continue
      list.add(m)
    }
    val trimmed =
      if (!before.isNullOrBlank()) {
        val idx = list.indexOfFirst { it.optString("id", "") == before }
        if (idx >= 0) list.subList(0, idx) else list
      } else {
        list
      }
    val start = (trimmed.size - limit.coerceAtLeast(1)).coerceAtLeast(0)
    val out = JSONArray()
    for (i in start until trimmed.size) out.put(trimmed[i])
    return markOffline(JSONObject().put("messages", out))
  }

  fun loadStatusesJson(context: Context, poster: String? = null): String? {
    val cached = readFileOrNull(File(storeDir(context), FILE_STATUSES))
    val arr: JSONArray? =
      if (cached != null) {
        runCatching { JSONObject(cached).optJSONArray("statuses") }.getOrNull()
      } else {
        buildStatusesArrayFromRawStore(context)
      }
    if (arr == null) return null
    val out = JSONArray()
    for (i in 0 until arr.length()) {
      val s = arr.optJSONObject(i) ?: continue
      if (!poster.isNullOrBlank()) {
        val sp = s.optString("poster", "")
        if (!WhatsAppJsonParser.jidsMatch(sp, poster)) continue
      }
      out.put(s)
    }
    return markOffline(JSONObject().put("statuses", out))
  }

  fun decodeAndValidateMediaSegments(mediaRelPath: String): List<String>? {
    val cleanRel = mediaRelPath.trim().trimStart('/')
    if (cleanRel.isBlank() || cleanRel.contains('\\') || cleanRel.contains('\u0000')) return null
    val rawParts = cleanRel.split('/')
    val decodedParts = ArrayList<String>(rawParts.size)
    for (seg in rawParts) {
      if (seg.isEmpty() || seg == "." || seg == "..") return null
      val decoded =
        runCatching { java.net.URLDecoder.decode(seg.replace("+", "%2B"), "UTF-8") }
          .getOrNull() ?: return null
      if (
        decoded.isEmpty() ||
          decoded == "." ||
          decoded == ".." ||
          decoded.contains('/') ||
          decoded.contains('\\') ||
          decoded.contains('\u0000')
      ) {
        return null
      }
      decodedParts.add(decoded)
    }
    return decodedParts
  }

  fun resolveOfflineMediaFile(context: Context, mediaRelPath: String): File? {
    val decodedParts = decodeAndValidateMediaSegments(mediaRelPath) ?: return null
    val safeRel = decodedParts.joinToString(File.separator)
    val mediaRoot = WhatsAppKeystoreManager.ensureStorageLayout(context).mediaDir
    return runCatching {
      val rootCanonical = mediaRoot.canonicalFile
      val candidate = File(rootCanonical, safeRel).canonicalFile
      val prefix = rootCanonical.path + File.separator
      if (candidate.path.startsWith(prefix) && candidate.isFile) candidate else null
    }.getOrNull()
  }

  fun guessMimeType(file: File): String {
    val ext = file.extension.lowercase(Locale.ROOT)
    val fromMap = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
    if (!fromMap.isNullOrBlank()) return fromMap
    return when (ext) {
      "jpg", "jpeg" -> "image/jpeg"
      "png" -> "image/png"
      "webp" -> "image/webp"
      "gif" -> "image/gif"
      "mp4" -> "video/mp4"
      "ogg", "opus" -> "audio/ogg"
      "mp3" -> "audio/mpeg"
      "m4a" -> "audio/mp4"
      "pdf" -> "application/pdf"
      else -> "application/octet-stream"
    }
  }

  private const val CACHE_PREFS = "wa_offline_cache_prefs"
  private const val KEY_RETENTION_DAYS = "cache_retention_days"
  val VALID_RETENTION_DAYS = listOf(0, 7, 14, 30, 90)

  fun getCacheRetentionDays(context: Context): Int {
    val saved = context.getSharedPreferences(CACHE_PREFS, Context.MODE_PRIVATE)
      .getInt(KEY_RETENTION_DAYS, 0)
    return if (saved in VALID_RETENTION_DAYS) saved else 0
  }

  fun setCacheRetentionDays(context: Context, days: Int) {
    val norm = if (days in VALID_RETENTION_DAYS) days else 0
    context.getSharedPreferences(CACHE_PREFS, Context.MODE_PRIVATE)
      .edit()
      .putInt(KEY_RETENTION_DAYS, norm)
      .apply()
  }

  fun clearAll(context: Context) {
    val dir = storeDir(context)
    runCatching { File(dir, FILE_CHATS).delete() }
    runCatching { File(dir, FILE_CONTACTS).delete() }
    runCatching { File(dir, FILE_STATUSES).delete() }
    runCatching { File(dir, DIR_MESSAGES).deleteRecursively() }
  }

  fun computeCacheSizeBytes(context: Context): Long {
    var total = 0L
    val dir = storeDir(context)
    listOf(FILE_CHATS, FILE_CONTACTS, FILE_STATUSES).forEach { name ->
      val f = File(dir, name)
      if (f.isFile) total += f.length()
    }
    val msgDir = File(dir, DIR_MESSAGES)
    if (msgDir.isDirectory) {
      msgDir.listFiles()?.forEach { if (it.isFile) total += it.length() }
    }
    val mediaCache = File(context.cacheDir, "wa_media")
    if (mediaCache.isDirectory) {
      mediaCache.listFiles()?.forEach { if (it.isFile) total += it.length() }
    }
    return total
  }

  fun clearOfflineAndMediaCache(context: Context): Long {
    val before = computeCacheSizeBytes(context)
    clearAll(context)
    runCatching { File(context.cacheDir, "wa_media").deleteRecursively() }
    return before
  }

  fun pruneCacheOlderThanDays(
    context: Context,
    days: Int,
    nowMs: Long = System.currentTimeMillis(),
  ): Int {
    if (days <= 0) return 0
    val cutoffSec = (nowMs / 1000L) - (days.toLong() * 86_400L)
    val cutoffMs = nowMs - (days.toLong() * 86_400_000L)
    var removedCount = 0

    val msgDir = File(storeDir(context), DIR_MESSAGES)
    if (msgDir.isDirectory) {
      msgDir.listFiles()?.forEach { file ->
        if (!file.isFile || file.extension != "json") return@forEach
        runCatching {
          val raw = readFileOrNull(file) ?: return@forEach
          val obj = JSONObject(raw)
          val arr = obj.optJSONArray("messages") ?: return@forEach
          val kept = JSONArray()
          var fileChanged = false
          for (i in 0 until arr.length()) {
            val m = arr.optJSONObject(i) ?: continue
            val ts = normalizeTimestampSeconds(m.optLong("timestamp", 0L))
            if (ts in 1L until cutoffSec) {
              removedCount++
              fileChanged = true
            } else {
              kept.put(m)
            }
          }
          if (fileChanged) {
            if (kept.length() == 0) {
              file.delete()
            } else {
              writeAtomic(file, JSONObject(obj.toString()).put("messages", kept).toString())
            }
          }
        }
      }
    }

    val mediaCache = File(context.cacheDir, "wa_media")
    if (mediaCache.isDirectory) {
      mediaCache.listFiles()?.forEach { f ->
        if (f.isFile && f.lastModified() in 1L until cutoffMs) {
          if (f.delete()) removedCount++
        }
      }
    }
    return removedCount
  }

  fun searchCachedMessages(
    context: Context,
    query: String,
    limit: Int = 50,
  ): List<CachedMessageSearchHit> {
    val q = query.trim().lowercase(Locale.ROOT)
    if (q.length < 2) return emptyList()

    val chatNames = HashMap<String, String>()
    readFileOrNull(File(storeDir(context), FILE_CHATS))?.let { raw ->
      runCatching {
        val arr = JSONObject(raw).optJSONArray("chats") ?: JSONArray()
        for (i in 0 until arr.length()) {
          val o = arr.optJSONObject(i) ?: continue
          val id = o.optString("id", "")
          val contactName = o.optJSONObject("contact")?.optString("name", "").orEmpty()
          val name = contactName.takeIf { it.isNotBlank() && it != "null" } ?: o.optString("name", id)
          if (id.isNotBlank() && name.isNotBlank()) chatNames[id] = name
        }
      }
    }

    val hits = ArrayList<CachedMessageSearchHit>()
    val seenIds = HashSet<String>()
    val msgDir = File(storeDir(context), DIR_MESSAGES)
    if (msgDir.isDirectory) {
      msgDir.listFiles()?.forEach { file ->
        if (!file.isFile || file.extension != "json") return@forEach
        runCatching {
          val obj = JSONObject(readFileOrNull(file) ?: return@forEach)
          val arr = obj.optJSONArray("messages") ?: return@forEach
          for (i in 0 until arr.length()) {
            val m = arr.optJSONObject(i) ?: continue
            val text = m.optString("text", "")
            val fileName = m.optJSONObject("media")?.optString("fileName", "").orEmpty()
            val fromName = m.optString("fromName", "").takeIf { it != "null" }.orEmpty()
            val chatJid = m.optString("chat", "").ifBlank { file.nameWithoutExtension }
            val hay = "$text\n$fileName\n$fromName".lowercase(Locale.ROOT)
            if (!hay.contains(q)) continue
            val msgId = m.optString("id", "")
            if (msgId.isNotBlank() && !seenIds.add("$chatJid|$msgId")) continue
            val snippet = text.trim().ifBlank { fileName.trim() }.ifBlank { "[media]" }
            val resolvedChat = chatNames[chatJid] ?: fromName.takeIf { it.isNotBlank() && it != "me" } ?: chatJid.substringBefore("@")
            hits.add(
              CachedMessageSearchHit(
                chatJid = chatJid,
                chatName = resolvedChat,
                messageId = msgId,
                senderName = fromName.ifBlank { resolvedChat },
                snippet = snippet.take(160),
                timestamp = m.optLong("timestamp", 0L),
              ),
            )
          }
        }
      }
    }

    // Fallback: also inspect raw wa-toolkit messages/*.json when normalized offline_messages isn't written yet
    val rawMsgDir = File(storeDir(context), "messages")
    if (hits.size < limit && rawMsgDir.isDirectory) {
      val contacts = readRawContactsMap(storeDir(context))
      rawMsgDir.listFiles()?.forEach { file ->
        if (!file.isFile || file.extension != "json") return@forEach
        val chatJid = file.nameWithoutExtension
        runCatching {
          val arr = JSONArray(readFileOrNull(file) ?: return@forEach)
          for (i in 0 until arr.length()) {
            val raw = arr.optJSONObject(i) ?: continue
            val m = extractRawMessageFields(raw, contacts, chatJid) ?: continue
            val text = m.optString("text", "")
            val fileName = m.optJSONObject("media")?.optString("fileName", "").orEmpty()
            val fromName = m.optString("fromName", "")
            val hay = "$text\n$fileName\n$fromName".lowercase(Locale.ROOT)
            if (!hay.contains(q)) continue
            val msgId = m.optString("id", "")
            if (msgId.isNotBlank() && !seenIds.add("$chatJid|$msgId")) continue
            val snippet = text.trim().ifBlank { fileName.trim() }.ifBlank { "[media]" }
            val resolvedChat = chatNames[chatJid] ?: fromName.takeIf { it.isNotBlank() && it != "me" } ?: chatJid.substringBefore("@")
            hits.add(
              CachedMessageSearchHit(
                chatJid = chatJid,
                chatName = resolvedChat,
                messageId = msgId,
                senderName = fromName.ifBlank { resolvedChat },
                snippet = snippet.take(160),
                timestamp = m.optLong("timestamp", 0L),
              ),
            )
          }
        }
      }
    }

    return hits.sortedByDescending { normalizeTimestampSeconds(it.timestamp) }.take(limit.coerceAtLeast(1))
  }

  private fun normalizeTimestampSeconds(ts: Long): Long {
    return if (ts > 10_000_000_000L) ts / 1000L else ts
  }

  // ── Raw wa-toolkit store/*.json fallback parsers ───────────────────────────

  private fun readRawContactsMap(dir: File): Map<String, JSONObject> {
    val raw = readFileOrNull(File(dir, "contacts.json")) ?: return emptyMap()
    val map = HashMap<String, JSONObject>()
    runCatching {
      val obj = JSONObject(raw)
      val arr = obj.optJSONArray("contacts") ?: JSONArray()
      for (i in 0 until arr.length()) {
        val c = arr.optJSONObject(i) ?: continue
        val id = c.optString("id", "")
        if (id.isNotBlank()) map[id] = c
      }
    }
    return map
  }

  private fun contactDescriptor(id: String, raw: JSONObject?): JSONObject {
    val pn = raw?.optString("pn", "")?.takeIf { it.isNotBlank() && it != "null" }
      ?: id.takeIf { it.endsWith("@s.whatsapp.net") }
    val phone = pn?.substringBefore("@")?.filter { it.isDigit() }.orEmpty()
    val savedName = raw?.optString("name", "")?.takeIf { it.isNotBlank() && it != "null" }
    val verified = raw?.optString("verifiedName", "")?.takeIf { it.isNotBlank() && it != "null" }
    val push = raw?.optString("notify", "")?.takeIf { it.isNotBlank() && it != "null" }
    val display = savedName ?: verified ?: push ?: if (phone.isNotEmpty()) "+$phone" else id
    return JSONObject()
      .put("jid", id)
      .put("phone", phone)
      .put("name", display)
      .put("savedName", savedName ?: JSONObject.NULL)
      .put("pushName", push ?: JSONObject.NULL)
      .put("verifiedName", verified ?: JSONObject.NULL)
      .put("saved", savedName != null)
  }

  private fun buildChatsFromRawStore(context: Context, limit: Int, offset: Int): String? {
    val dir = storeDir(context)
    val raw = readFileOrNull(File(dir, "chats.json")) ?: return null
    return runCatching {
      val contacts = readRawContactsMap(dir)
      val arr = JSONArray(raw)
      val list = ArrayList<JSONObject>(arr.length())
      for (i in 0 until arr.length()) {
        val c = arr.optJSONObject(i) ?: continue
        val id = c.optString("id", "")
        if (id.isBlank()) continue
        val unread = c.optInt("unread", 0)
        val out = JSONObject()
          .put("id", id)
          .put("lastMessageAt", c.optLong("lastMessageAt", 0L))
          .put("unread", unread)
          .put("unreadCount", unread)
          .put("contact", contactDescriptor(id, contacts[id]))
        c.optJSONObject("lastMessage")?.let { out.put("lastMessage", it) }
        list.add(out)
      }
      list.sortByDescending { it.optLong("lastMessageAt", 0L) }
      val sliced = JSONArray()
      val start = offset.coerceAtLeast(0).coerceAtMost(list.size)
      val end = (start + limit.coerceAtLeast(1)).coerceAtMost(list.size)
      for (i in start until end) sliced.put(list[i])
      markOffline(JSONObject().put("total", list.size).put("chats", sliced))
    }.getOrNull()
  }

  private fun buildContactsArrayFromRawStore(context: Context): JSONArray? {
    val dir = storeDir(context)
    val map = readRawContactsMap(dir)
    if (map.isEmpty()) return null
    val list = map.entries.map { (id, rec) -> contactDescriptor(id, rec) }
      .sortedBy { it.optString("name", "~").lowercase(Locale.ROOT) }
    val arr = JSONArray()
    for (c in list) arr.put(c)
    return arr
  }

  private fun unwrapRawMessage(msg: JSONObject?): Pair<JSONObject, Boolean> {
    var cur = msg ?: JSONObject()
    var viewOnce = false
    val voKeys = listOf("viewOnceMessage", "viewOnceMessageV2", "viewOnceMessageV2Extension")
    val plainKeys = listOf("ephemeralMessage", "documentWithCaptionMessage", "editedMessage", "botInvokeMessage", "lottieStickerMessage")
    for (i in 0 until 6) {
      val vo = voKeys.firstOrNull { cur.optJSONObject(it)?.optJSONObject("message") != null }
      if (vo != null) {
        viewOnce = true
        cur = cur.getJSONObject(vo).getJSONObject("message")
        continue
      }
      val pw = plainKeys.firstOrNull { cur.optJSONObject(it)?.optJSONObject("message") != null }
      if (pw != null) {
        cur = cur.getJSONObject(pw).getJSONObject("message")
        continue
      }
      break
    }
    return cur to viewOnce
  }

  private fun extractRawMessageFields(raw: JSONObject, contacts: Map<String, JSONObject>, chatId: String): JSONObject? {
    val key = raw.optJSONObject("key") ?: return null
    val id = key.optString("id", "")
    if (id.isBlank()) return null
    val fromMe = key.optBoolean("fromMe", false)
    val ts = raw.optLong("messageTimestamp", 0L)
    val (content, viewOnce) = unwrapRawMessage(raw.optJSONObject("message"))
    var type = "text"
    var text = ""
    var mediaObj: JSONObject? = null
    when {
      content.has("conversation") -> { type = "text"; text = content.optString("conversation", "") }
      content.has("extendedTextMessage") -> { type = "text"; text = content.optJSONObject("extendedTextMessage")?.optString("text", "").orEmpty() }
      content.has("imageMessage") -> {
        val m = content.optJSONObject("imageMessage")
        type = "image"; text = m?.optString("caption", "").orEmpty()
        mediaObj = JSONObject().put("mimetype", m?.optString("mimetype", "")).put("size", m?.optLong("fileLength", 0L) ?: 0L)
      }
      content.has("videoMessage") -> {
        val m = content.optJSONObject("videoMessage")
        type = if (m?.optBoolean("gifPlayback", false) == true) "gif" else "video"
        text = m?.optString("caption", "").orEmpty()
        mediaObj = JSONObject().put("mimetype", m?.optString("mimetype", "")).put("size", m?.optLong("fileLength", 0L) ?: 0L)
      }
      content.has("audioMessage") -> {
        val m = content.optJSONObject("audioMessage")
        type = if (m?.optBoolean("ptt", false) == true) "voice" else "audio"
        mediaObj = JSONObject().put("mimetype", m?.optString("mimetype", "")).put("size", m?.optLong("fileLength", 0L) ?: 0L).put("seconds", m?.optInt("seconds", 0) ?: 0)
      }
      content.has("documentMessage") -> {
        val m = content.optJSONObject("documentMessage")
        type = "document"; text = m?.optString("caption", "").orEmpty()
        mediaObj = JSONObject().put("mimetype", m?.optString("mimetype", "")).put("fileName", m?.optString("fileName", "")).put("size", m?.optLong("fileLength", 0L) ?: 0L)
      }
      content.has("stickerMessage") -> {
        val m = content.optJSONObject("stickerMessage")
        type = "sticker"
        mediaObj = JSONObject().put("mimetype", m?.optString("mimetype", "")).put("size", m?.optLong("fileLength", 0L) ?: 0L)
      }
      content.has("ptvMessage") -> {
        val m = content.optJSONObject("ptvMessage")
        type = "video_note"
        mediaObj = JSONObject().put("mimetype", m?.optString("mimetype", "")).put("size", m?.optLong("fileLength", 0L) ?: 0L)
      }
      else -> { type = "unknown" }
    }
    val mediaPath = raw.optString("_mediaPath", "").takeIf { it.isNotBlank() && it != "null" }
    if (mediaPath != null) {
      val target = mediaObj ?: JSONObject()
      val urlPath = "/v1/media/" + mediaPath.split('/').joinToString("/") { java.net.URLEncoder.encode(it, "UTF-8").replace("+", "%20") }
      target.put("path", mediaPath).put("url", urlPath)
      mediaObj = target
    }
    val desc = contactDescriptor(chatId, contacts[chatId])
    val pushName = raw.optString("pushName", "").takeIf { it.isNotBlank() && it != "null" }
      ?: raw.optString("_pushName", "").takeIf { it.isNotBlank() && it != "null" }
    val fromName = if (fromMe) "me" else (desc.optString("name", "").takeIf { it.isNotBlank() && it != chatId } ?: pushName ?: desc.optString("name", chatId))
    val out = JSONObject()
      .put("id", id)
      .put("chat", chatId)
      .put("fromMe", fromMe)
      .put("fromName", fromName)
      .put("timestamp", ts)
      .put("type", type)
      .put("text", text)
      .put("viewOnce", viewOnce)
      .put("deleted", raw.optBoolean("_deleted", false))
      .put("edited", raw.optBoolean("_edited", false))
    if (mediaObj != null) out.put("media", mediaObj)
    return out
  }

  private fun buildMessagesArrayFromRawStore(context: Context, jid: String): JSONArray? {
    val dir = storeDir(context)
    val rawFile = File(File(dir, "messages"), "${safeKey(jid)}.json")
    val rawText = readFileOrNull(rawFile) ?: return null
    return runCatching {
      val contacts = readRawContactsMap(dir)
      val arr = JSONArray(rawText)
      val out = JSONArray()
      for (i in 0 until arr.length()) {
        val obj = arr.optJSONObject(i) ?: continue
        extractRawMessageFields(obj, contacts, jid)?.let { out.put(it) }
      }
      out
    }.getOrNull()
  }

  private fun buildStatusesArrayFromRawStore(context: Context): JSONArray? {
    val dir = storeDir(context)
    val rawText = readFileOrNull(File(dir, "statuses.json")) ?: return null
    return runCatching {
      val contacts = readRawContactsMap(dir)
      val arr = JSONArray(rawText)
      val out = JSONArray()
      for (i in 0 until arr.length()) {
        val entry = arr.optJSONObject(i) ?: continue
        val poster = entry.optString("poster", "")
        val raw = entry.optJSONObject("raw") ?: continue
        val item = extractRawMessageFields(raw, contacts, poster) ?: continue
        val desc = contactDescriptor(poster, contacts[poster])
        val phone = desc.optString("phone", "")
        val resolvedName = if (item.optBoolean("fromMe", false)) "me" else item.optString("fromName", poster)
        item.put("poster", poster)
        item.put("posterPhone", phone.ifBlank { JSONObject.NULL })
        item.put("posterName", resolvedName)
        item.put("fromName", resolvedName)
        if (item.optLong("timestamp", 0L) <= 0L) {
          item.put("timestamp", entry.optLong("receivedAt", 0L))
        }
        out.put(item)
      }
      out
    }.getOrNull()
  }
}
