package com.example.lanfilebox.hub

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
import androidx.core.content.ContextCompat
import com.example.R
import com.example.ServerHubActivity
import java.util.concurrent.ConcurrentHashMap

/**
 * Posts throttled live progress notifications for embedded browser downloads
 * with a Cancel action button and clean completion/failure states.
 */
object BrowserDownloadNotificationHelper {
  const val CHANNEL_ID = "browser_downloads_channel"
  const val ACTION_CANCEL_DOWNLOAD = "com.example.lanfilebox.CANCEL_BROWSER_DOWNLOAD"
  const val EXTRA_DOWNLOAD_ID = "extra_download_id"

  private const val BASE_NOTIFICATION_ID = 4600
  private const val PROGRESS_THROTTLE_MS = 550L

  private val lastUpdateMsById = ConcurrentHashMap<String, Long>()

  fun ensureChannel(context: Context) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val nm = context.getSystemService(NotificationManager::class.java) ?: return
      val ch =
        NotificationChannel(
          CHANNEL_ID,
          context.getString(R.string.downloads_channel_name),
          NotificationManager.IMPORTANCE_LOW,
        ).apply {
          description = context.getString(R.string.downloads_channel_desc)
          setShowBadge(false)
        }
      nm.createNotificationChannel(ch)
    }
  }

  private fun notificationId(id: String): Int = BASE_NOTIFICATION_ID + (id.hashCode() and 0x03FF)

  private fun hasPostPermission(context: Context): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
        PackageManager.PERMISSION_GRANTED
    } else {
      true
    }
  }

  fun notifyProgress(
    context: Context?,
    item: BrowserDownloadItem,
    force: Boolean = false,
  ) {
    val ctx = context?.applicationContext ?: return
    if (!hasPostPermission(ctx)) return
    val now = System.currentTimeMillis()
    if (!force) {
      val prev = lastUpdateMsById[item.id] ?: 0L
      if (now - prev < PROGRESS_THROTTLE_MS) return
    }
    lastUpdateMsById[item.id] = now
    ensureChannel(ctx)

    val notifId = notificationId(item.id)
    val openIntent =
      Intent(ctx, ServerHubActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
      }
    val openPi =
      PendingIntent.getActivity(
        ctx,
        notifId,
        openIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

    val cancelIntent =
      Intent(ctx, BrowserDownloadActionReceiver::class.java).apply {
        action = ACTION_CANCEL_DOWNLOAD
        putExtra(EXTRA_DOWNLOAD_ID, item.id)
      }
    val cancelPi =
      PendingIntent.getBroadcast(
        ctx,
        notifId + 10_000,
        cancelIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

    val progressMax = if (item.totalBytes > 0L) 100 else 0
    val progressVal =
      if (item.totalBytes > 0L) {
        ((item.downloadedBytes * 100L) / item.totalBytes).toInt().coerceIn(0, 100)
      } else {
        0
      }
    val indeterminate = item.totalBytes <= 0L

    val speedLabel =
      if (item.speedBytesPerSec > 0L) " • ${BrowserPreferences.formatBytes(item.speedBytesPerSec)}/s"
      else ""
    val sizeLabel =
      if (item.totalBytes > 0L) {
        "${BrowserPreferences.formatBytes(item.downloadedBytes)} / ${BrowserPreferences.formatBytes(item.totalBytes)}"
      } else {
        BrowserPreferences.formatBytes(item.downloadedBytes)
      }

    val notif =
      NotificationCompat.Builder(ctx, CHANNEL_ID)
        .setSmallIcon(android.R.drawable.stat_sys_download)
        .setContentTitle(item.fileName)
        .setContentText("$sizeLabel$speedLabel")
        .setProgress(progressMax, progressVal, indeterminate)
        .setOngoing(true)
        .setOnlyAlertOnce(true)
        .setPriority(NotificationCompat.PRIORITY_LOW)
        .setContentIntent(openPi)
        .addAction(0, ctx.getString(R.string.action_cancel), cancelPi)
        .build()

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
      ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
    ) {
      return
    }
    try {
      NotificationManagerCompat.from(ctx).notify(notifId, notif)
    } catch (_: SecurityException) {
    }
  }

  fun notifyFinished(
    context: Context?,
    item: BrowserDownloadItem,
  ) {
    lastUpdateMsById.remove(item.id)
    val ctx = context?.applicationContext ?: return
    if (!hasPostPermission(ctx)) return
    ensureChannel(ctx)

    val notifId = notificationId(item.id)
    val nm = NotificationManagerCompat.from(ctx)
    if (item.status == BrowserDownloadStatus.CANCELED) {
      nm.cancel(notifId)
      return
    }

    val ok = item.status == BrowserDownloadStatus.COMPLETED
    val openIntent =
      Intent(ctx, ServerHubActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
      }
    val openPi =
      PendingIntent.getActivity(
        ctx,
        notifId,
        openIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

    val notif =
      NotificationCompat.Builder(ctx, CHANNEL_ID)
        .setSmallIcon(
          if (ok) android.R.drawable.stat_sys_download_done
          else android.R.drawable.stat_notify_error
        )
        .setContentTitle(item.fileName)
        .setContentText(
          if (ok) "Saved to /Downloads (${BrowserPreferences.formatBytes(item.downloadedBytes)})"
          else item.message.ifBlank { "Download failed." }
        )
        .setAutoCancel(true)
        .setOngoing(false)
        .setPriority(NotificationCompat.PRIORITY_LOW)
        .setContentIntent(openPi)
        .build()

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
      ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
    ) {
      return
    }
    try {
      nm.notify(notifId, notif)
    } catch (_: SecurityException) {
    }
  }

  fun cancelNotification(context: Context?, id: String) {
    lastUpdateMsById.remove(id)
    val ctx = context?.applicationContext ?: return
    runCatching { NotificationManagerCompat.from(ctx).cancel(notificationId(id)) }
  }
}
