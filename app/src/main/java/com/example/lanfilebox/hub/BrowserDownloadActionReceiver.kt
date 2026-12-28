package com.example.lanfilebox.hub

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Cancels an active embedded browser download directly from its progress notification.
 */
class BrowserDownloadActionReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent?) {
    if (intent?.action != BrowserDownloadNotificationHelper.ACTION_CANCEL_DOWNLOAD) return
    val id = intent.getStringExtra(BrowserDownloadNotificationHelper.EXTRA_DOWNLOAD_ID)?.trim().orEmpty()
    if (id.isEmpty()) return
    BrowserDownloadManager.cancelDownload(id)
    BrowserDownloadNotificationHelper.cancelNotification(context, id)
  }
}
