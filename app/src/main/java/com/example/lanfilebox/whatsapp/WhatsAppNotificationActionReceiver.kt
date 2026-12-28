package com.example.lanfilebox.whatsapp

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.RemoteInput
import org.json.JSONObject

/**
 * Handles inline Direct Reply and Mark Read actions directly from incoming
 * WhatsApp notifications without forcing the user to open the app.
 */
class WhatsAppNotificationActionReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent?) {
    val action = intent?.action ?: return
    val chatJid = intent.getStringExtra(WhatsAppNotificationHelper.EXTRA_CHAT_JID)?.trim().orEmpty()
    if (chatJid.isEmpty()) return
    val appCtx = context.applicationContext

    when (action) {
      WhatsAppNotificationHelper.ACTION_MARK_READ -> {
        val pending = goAsync()
        Thread(
          {
            try {
              runCatching { WhatsAppApiClient.markRead(appCtx, chatJid) }
              WhatsAppNotificationHelper.clearChat(appCtx, chatJid)
            } finally {
              pending.finish()
            }
          },
          "wa-notif-mark-read",
        ).start()
      }

      WhatsAppNotificationHelper.ACTION_REPLY -> {
        val replyText =
          RemoteInput.getResultsFromIntent(intent)
            ?.getCharSequence(WhatsAppNotificationHelper.KEY_REPLY_TEXT)
            ?.toString()
            ?.trim()
            .orEmpty()
        if (replyText.isEmpty()) {
          WhatsAppNotificationHelper.clearChat(appCtx, chatJid)
          return
        }
        val quotedId = intent.getStringExtra(WhatsAppNotificationHelper.EXTRA_MSG_ID)?.trim().orEmpty()
        val pending = goAsync()
        Thread(
          {
            try {
              val body =
                JSONObject()
                  .put("to", chatJid)
                  .put("type", "text")
                  .put("text", replyText)
              if (quotedId.isNotEmpty()) {
                body.put("quoted", quotedId)
              }
              val (code, _) = WhatsAppApiClient.sendMessage(appCtx, body.toString())
              if (code in 200..299) {
                runCatching { WhatsAppApiClient.markRead(appCtx, chatJid) }
                WhatsAppNotificationHelper.clearChat(appCtx, chatJid)
              }
            } finally {
              pending.finish()
            }
          },
          "wa-notif-reply",
        ).start()
      }
    }
  }
}
