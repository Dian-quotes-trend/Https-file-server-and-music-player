package com.example.lanfilebox.whatsapp

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.Person
import androidx.core.app.RemoteInput
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject

/**
 * Manages grouped MessagingStyle notifications for incoming WhatsApp messages,
 * supporting Direct Reply (RemoteInput), Mark Read, active-chat suppression,
 * and a live unread count flow for the Server Hub badge.
 */
object WhatsAppNotificationHelper {
  const val CHANNEL_ID = "wa_messages_channel"
  const val GROUP_KEY = "com.example.lanfilebox.WA_MESSAGES"
  const val SUMMARY_NOTIFICATION_ID = 4300
  const val KEY_REPLY_TEXT = "key_wa_reply_text"
  const val EXTRA_CHAT_JID = "extra_wa_chat_jid"
  const val EXTRA_CHAT_TITLE = "extra_wa_chat_title"
  const val EXTRA_MSG_ID = "extra_wa_msg_id"
  const val ACTION_REPLY = "com.example.lanfilebox.WA_NOTIF_REPLY"
  const val ACTION_MARK_READ = "com.example.lanfilebox.WA_NOTIF_MARK_READ"

  private const val MAX_MESSAGES_PER_CHAT = 8
  private const val MAX_SEEN_IDS = 300

  data class ChatNotifLine(
    val id: String,
    val sender: String,
    val text: String,
    val timestampMs: Long,
  )

  private val lock = Any()
  private val seenMessageIds = LinkedHashSet<String>()
  private val unreadByChat = LinkedHashMap<String, MutableList<ChatNotifLine>>()
  private val chatTitles = HashMap<String, String>()
  @Volatile private var activeChatJid: String? = null

  private val _unreadCount = MutableStateFlow(0)
  val unreadCount: StateFlow<Int> = _unreadCount.asStateFlow()

  private val _unreadChatCount = MutableStateFlow(0)
  val unreadChatCount: StateFlow<Int> = _unreadChatCount.asStateFlow()

  fun setActiveChat(jid: String?) {
    activeChatJid = jid?.takeIf { it.isNotBlank() }
  }

  fun getActiveChat(): String? = activeChatJid

  fun ensureChannel(context: Context) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val nm = context.getSystemService(NotificationManager::class.java) ?: return
      val channel =
        NotificationChannel(
          CHANNEL_ID,
          context.getString(R.string.wa_messages_channel_name),
          NotificationManager.IMPORTANCE_HIGH,
        ).apply {
          description = context.getString(R.string.wa_messages_channel_desc)
          enableVibration(true)
        }
      nm.createNotificationChannel(channel)
    }
  }

  fun recordIncomingEvent(
    context: Context?,
    event: WhatsAppEventItem,
  ): Boolean {
    if (event.event != "message") return false
    val obj = runCatching { JSONObject(event.dataJson) }.getOrNull() ?: return false
    val fromMe = obj.optBoolean("fromMe", false)
    if (fromMe) return false
    val chatJid = obj.optString("chat", "").ifBlank { obj.optString("jid", "") }.trim()
    if (chatJid.isEmpty() || chatJid == "status@broadcast") return false
    val msgId = obj.optString("id", "").trim()
    val rawText = obj.optString("text", "").trim()
    val msgType = obj.optString("type", "text").trim()
    val displayBody =
      when {
        rawText.isNotEmpty() -> rawText
        msgType == "image" -> "Photo"
        msgType == "video" -> "Video"
        msgType == "audio" || msgType == "ptt" -> "Voice message"
        msgType == "document" -> "Document"
        msgType == "sticker" -> "Sticker"
        msgType == "location" -> "Location"
        else -> "New message"
      }
    val senderName =
      obj.optString("fromName", "")
        .ifBlank { obj.optString("pushName", "") }
        .ifBlank { obj.optString("chatName", "") }
        .ifBlank { chatJid.substringBefore('@') }
    val chatTitle =
      obj.optString("chatName", "")
        .ifBlank { senderName }
    val rawTs = obj.optLong("timestamp", 0L)
    val tsMs =
      when {
        rawTs <= 0L -> System.currentTimeMillis()
        rawTs < 10_000_000_000L -> rawTs * 1000L
        else -> rawTs
      }

    // Suppress notification if the user is actively viewing this exact chat.
    val active = activeChatJid
    if (active != null && WhatsAppJsonParser.jidsMatch(active, chatJid)) {
      return false
    }

    val added =
      recordIncomingMessage(
        chatJid = chatJid,
        chatTitle = chatTitle,
        msgId = msgId,
        senderName = senderName,
        text = displayBody,
        timestampMs = tsMs,
      )
    if (added && context != null) {
      postChatNotification(context.applicationContext, chatJid, msgId)
    }
    return added
  }

  /**
   * Pure state update separated for JVM unit testing without Android NotificationManager.
   */
  internal fun recordIncomingMessage(
    chatJid: String,
    chatTitle: String,
    msgId: String,
    senderName: String,
    text: String,
    timestampMs: Long,
  ): Boolean {
    val active = activeChatJid
    if (active != null && WhatsAppJsonParser.jidsMatch(active, chatJid)) {
      return false
    }
    synchronized(lock) {
      if (msgId.isNotEmpty() && !seenMessageIds.add(msgId)) {
        return false
      }
      while (seenMessageIds.size > MAX_SEEN_IDS) {
        val it = seenMessageIds.iterator()
        if (it.hasNext()) {
          it.next()
          it.remove()
        } else break
      }
      val list = unreadByChat.getOrPut(chatJid) { mutableListOf() }
      list.add(
        ChatNotifLine(
          id = msgId,
          sender = senderName.ifBlank { chatTitle },
          text = text,
          timestampMs = timestampMs,
        )
      )
      while (list.size > MAX_MESSAGES_PER_CHAT) {
        list.removeAt(0)
      }
      chatTitles[chatJid] = chatTitle.ifBlank { senderName }
      publishCountsLocked()
    }
    return true
  }

  fun clearChat(context: Context?, chatJid: String) {
    val matchedKeys =
      synchronized(lock) {
        val keys = unreadByChat.keys.filter { WhatsAppJsonParser.jidsMatch(it, chatJid) }
        keys.forEach { unreadByChat.remove(it) }
        publishCountsLocked()
        keys
      }
    if (context != null) {
      val nm = NotificationManagerCompat.from(context.applicationContext)
      nm.cancel(notificationIdForChat(chatJid))
      matchedKeys.forEach { nm.cancel(notificationIdForChat(it)) }
      if (_unreadChatCount.value == 0) {
        nm.cancel(SUMMARY_NOTIFICATION_ID)
      }
    }
  }

  fun clearAll(context: Context?) {
    val keys =
      synchronized(lock) {
        val copy = unreadByChat.keys.toList()
        unreadByChat.clear()
        publishCountsLocked()
        copy
      }
    if (context != null) {
      val nm = NotificationManagerCompat.from(context.applicationContext)
      keys.forEach { nm.cancel(notificationIdForChat(it)) }
      nm.cancel(SUMMARY_NOTIFICATION_ID)
    }
  }

  fun resetForTest() {
    synchronized(lock) {
      seenMessageIds.clear()
      unreadByChat.clear()
      chatTitles.clear()
      activeChatJid = null
      publishCountsLocked()
    }
  }

  private fun publishCountsLocked() {
    _unreadChatCount.value = unreadByChat.size
    _unreadCount.value = unreadByChat.values.sumOf { it.size }
  }

  internal fun notificationIdForChat(chatJid: String): Int {
    val hash = (chatJid.hashCode() and 0x0FFF)
    return SUMMARY_NOTIFICATION_ID + 1 + hash
  }

  private fun hasPostPermission(context: Context): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
        PackageManager.PERMISSION_GRANTED
    } else {
      true
    }
  }

  private fun postChatNotification(
    context: Context,
    chatJid: String,
    latestMsgId: String,
  ) {
    if (!hasPostPermission(context)) return
    ensureChannel(context)

    val (title, lines, totalUnread, totalChats) =
      synchronized(lock) {
        val t = chatTitles[chatJid] ?: chatJid.substringBefore('@')
        val l = unreadByChat[chatJid]?.toList().orEmpty()
        Quad(t, l, unreadByChat.values.sumOf { it.size }, unreadByChat.size)
      }
    if (lines.isEmpty()) return

    val notifId = notificationIdForChat(chatJid)
    val openIntent =
      Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        putExtra("open_tab", "whatsapp")
        putExtra(EXTRA_CHAT_JID, chatJid)
        putExtra(EXTRA_CHAT_TITLE, title)
      }
    val openPi =
      PendingIntent.getActivity(
        context,
        notifId,
        openIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

    val remoteInput =
      RemoteInput.Builder(KEY_REPLY_TEXT)
        .setLabel(context.getString(R.string.wa_notif_reply_hint))
        .build()

    val replyIntent =
      Intent(context, WhatsAppNotificationActionReceiver::class.java).apply {
        action = ACTION_REPLY
        putExtra(EXTRA_CHAT_JID, chatJid)
        putExtra(EXTRA_CHAT_TITLE, title)
        putExtra(EXTRA_MSG_ID, latestMsgId)
      }
    val replyFlags =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
      } else {
        PendingIntent.FLAG_UPDATE_CURRENT
      }
    val replyPi = PendingIntent.getBroadcast(context, notifId + 10_000, replyIntent, replyFlags)

    val replyAction =
      NotificationCompat.Action.Builder(
        R.drawable.ic_launcher_foreground,
        context.getString(R.string.wa_notif_reply_action),
        replyPi,
      )
        .addRemoteInput(remoteInput)
        .setAllowGeneratedReplies(true)
        .build()

    val markReadIntent =
      Intent(context, WhatsAppNotificationActionReceiver::class.java).apply {
        action = ACTION_MARK_READ
        putExtra(EXTRA_CHAT_JID, chatJid)
      }
    val markReadPi =
      PendingIntent.getBroadcast(
        context,
        notifId + 20_000,
        markReadIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )
    val markReadAction =
      NotificationCompat.Action.Builder(
        R.drawable.ic_launcher_foreground,
        context.getString(R.string.wa_notif_mark_read_action),
        markReadPi,
      ).build()

    val mePerson = Person.Builder().setName("You").build()
    val style = NotificationCompat.MessagingStyle(mePerson)
    if (chatJid.endsWith("@g.us")) {
      style.conversationTitle = title
      style.isGroupConversation = true
    }
    lines.forEach { line ->
      val person = Person.Builder().setName(line.sender).build()
      style.addMessage(line.text, line.timestampMs, person)
    }

    val notification =
      NotificationCompat.Builder(context, CHANNEL_ID)
        .setSmallIcon(R.mipmap.ic_launcher)
        .setContentTitle(title)
        .setContentText(lines.last().text)
        .setStyle(style)
        .setCategory(NotificationCompat.CATEGORY_MESSAGE)
        .setPriority(NotificationCompat.PRIORITY_HIGH)
        .setAutoCancel(true)
        .setGroup(GROUP_KEY)
        .setContentIntent(openPi)
        .addAction(replyAction)
        .addAction(markReadAction)
        .build()

    if (
      Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
          PackageManager.PERMISSION_GRANTED
    ) {
      return
    }
    val nm = NotificationManagerCompat.from(context)
    try {
      nm.notify(notifId, notification)
    } catch (_: SecurityException) {
      return
    }

    if (totalChats >= 1) {
      val summary =
        NotificationCompat.Builder(context, CHANNEL_ID)
          .setSmallIcon(R.mipmap.ic_launcher)
          .setContentTitle("WhatsApp")
          .setContentText("$totalUnread message(s) across $totalChats chat(s)")
          .setNumber(totalUnread)
          .setGroup(GROUP_KEY)
          .setGroupSummary(true)
          .setAutoCancel(true)
          .setContentIntent(openPi)
          .build()
      try {
        nm.notify(SUMMARY_NOTIFICATION_ID, summary)
      } catch (_: SecurityException) {
        return
      }
    }
  }

  private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
}
