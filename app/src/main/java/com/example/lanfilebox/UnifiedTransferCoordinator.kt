package com.example.lanfilebox

import android.content.Context
import com.example.ActiveTransferEntry
import com.example.ServerRuntimeBus
import com.example.ServerRuntimeState
import com.example.lanfilebox.hub.BrowserDownloadItem
import com.example.lanfilebox.hub.BrowserDownloadManager
import com.example.lanfilebox.hub.BrowserDownloadStatus
import com.example.lanfilebox.hub.WifiDirectShareManager
import com.example.lanfilebox.hub.WifiDirectState
import com.example.lanfilebox.hub.WifiDirectTransferDirection
import com.example.lanfilebox.hub.WifiDirectTransferItem
import com.example.lanfilebox.hub.WifiDirectTransferStatus
import java.io.File
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

enum class UnifiedTransferChannel(val label: String) {
  ALL("All"),
  LAN_HTTP("LAN HTTP"),
  RESUMABLE("Resumable"),
  WIFI_DIRECT("Wi-Fi Direct"),
  DOWNLOADS("Downloads"),
}

enum class UnifiedTransferStatus {
  ACTIVE,
  QUEUED,
  PAUSED,
  COMPLETED,
  FAILED,
  CANCELLED,
}

data class UnifiedTransferItem(
  val id: String,
  val rawId: String,
  val channel: UnifiedTransferChannel,
  val title: String,
  val directionLabel: String,
  val peerOrEndpoint: String,
  val bytesTransferred: Long,
  val totalBytes: Long,
  val speedBytesPerSec: Long,
  val status: UnifiedTransferStatus,
  val progressPercent: Int,
  val etaSeconds: Long?,
  val detailMessage: String = "",
  val canPause: Boolean = false,
  val canResume: Boolean = false,
  val canRetry: Boolean = false,
  val canCancel: Boolean = false,
  val timestampMs: Long = 0L,
)

data class UnifiedTransferSnapshot(
  val items: List<UnifiedTransferItem> = emptyList(),
  val activeCount: Int = 0,
  val queuedCount: Int = 0,
  val totalSpeedBytesPerSec: Long = 0L,
  val hasCleanablePartials: Boolean = false,
)

object UnifiedTransferCoordinator {

  fun estimateEtaSeconds(
    totalBytes: Long,
    transferredBytes: Long,
    speedBytesPerSec: Long,
  ): Long? {
    if (totalBytes <= 0L || speedBytesPerSec <= 0L) return null
    val remaining = (totalBytes - transferredBytes).coerceAtLeast(0L)
    if (remaining == 0L) return 0L
    return (remaining / speedBytesPerSec).coerceAtLeast(1L)
  }

  fun formatEta(seconds: Long?): String {
    if (seconds == null || seconds < 0L) return "—"
    if (seconds == 0L) return "Done"
    val hrs = seconds / 3600L
    val mins = (seconds % 3600L) / 60L
    val secs = seconds % 60L
    return when {
      hrs > 0L -> "${hrs}h ${mins}m"
      mins > 0L -> "${mins}m ${secs}s"
      else -> "${secs}s"
    }
  }

  fun observe(context: Context): Flow<UnifiedTransferSnapshot> {
    val appCtx = context.applicationContext
    val resumable = ResumableTransferManager.getInstance(appCtx)
    return combine(
      ServerRuntimeBus.state,
      resumable.transfersState,
      WifiDirectShareManager.state,
      BrowserDownloadManager.downloads,
    ) { runtime: ServerRuntimeState, resList: List<ResumableTransferRecord>, p2p: WifiDirectState, downloads: List<BrowserDownloadItem> ->
      mergeSnapshots(
        runtimeTransfers = runtime.activeTransfers,
        resumableTransfers = resList,
        wifiDirectTransfers = p2p.transfers,
        browserDownloads = downloads,
      )
    }
  }

  fun mergeSnapshots(
    runtimeTransfers: List<ActiveTransferEntry>,
    resumableTransfers: List<ResumableTransferRecord>,
    wifiDirectTransfers: List<WifiDirectTransferItem>,
    browserDownloads: List<BrowserDownloadItem>,
  ): UnifiedTransferSnapshot {
    val merged = ArrayList<UnifiedTransferItem>(
      runtimeTransfers.size + resumableTransfers.size + wifiDirectTransfers.size + browserDownloads.size,
    )

    runtimeTransfers.forEach { entry ->
      val pct =
        if (entry.totalBytes > 0L) ((entry.bytesTransferred * 100L) / entry.totalBytes).toInt().coerceIn(0, 100)
        else entry.progressPercent.coerceIn(0, 100)
      val eta = estimateEtaSeconds(entry.totalBytes, entry.bytesTransferred, entry.speedBytesPerSec)
      merged.add(
        UnifiedTransferItem(
          id = "lan:${entry.id}",
          rawId = entry.id,
          channel = UnifiedTransferChannel.LAN_HTTP,
          title = entry.fileName,
          directionLabel = if (entry.direction.equals("upload", ignoreCase = true)) "Upload" else "Download",
          peerOrEndpoint = entry.clientIp.ifBlank { "LAN client" },
          bytesTransferred = entry.bytesTransferred,
          totalBytes = entry.totalBytes,
          speedBytesPerSec = entry.speedBytesPerSec,
          status = UnifiedTransferStatus.ACTIVE,
          progressPercent = pct,
          etaSeconds = eta,
          detailMessage = "Live LAN stream",
          timestampMs = entry.updatedAtMs.coerceAtLeast(entry.startedAtMs),
        ),
      )
    }

    resumableTransfers.forEach { rec ->
      val mappedStatus =
        when (rec.status) {
          TransferStatus.RUNNING -> UnifiedTransferStatus.ACTIVE
          TransferStatus.QUEUED -> UnifiedTransferStatus.QUEUED
          TransferStatus.PAUSED -> UnifiedTransferStatus.PAUSED
          TransferStatus.COMPLETED -> UnifiedTransferStatus.COMPLETED
          TransferStatus.FAILED -> UnifiedTransferStatus.FAILED
          TransferStatus.CANCELLED -> UnifiedTransferStatus.CANCELLED
        }
      val eta =
        if (mappedStatus == UnifiedTransferStatus.ACTIVE) {
          estimateEtaSeconds(rec.totalBytes, rec.bytesTransferred, rec.speedBytesPerSec)
        } else {
          null
        }
      merged.add(
        UnifiedTransferItem(
          id = "resumable:${rec.id}",
          rawId = rec.id,
          channel = UnifiedTransferChannel.RESUMABLE,
          title = rec.fileName,
          directionLabel = if (rec.direction == TransferDirection.UPLOAD) "Upload" else "Download",
          peerOrEndpoint = rec.clientLabel,
          bytesTransferred = rec.bytesTransferred,
          totalBytes = rec.totalBytes,
          speedBytesPerSec = rec.speedBytesPerSec,
          status = mappedStatus,
          progressPercent = rec.progressPercent,
          etaSeconds = eta,
          detailMessage = rec.failureReason.ifBlank { "Chunked transfer" },
          canPause = rec.status == TransferStatus.RUNNING || rec.status == TransferStatus.QUEUED,
          canResume = rec.status == TransferStatus.PAUSED,
          canRetry = rec.status == TransferStatus.FAILED || rec.status == TransferStatus.PAUSED,
          canCancel = !rec.isTerminal,
          timestampMs = rec.updatedAtMs,
        ),
      )
    }

    wifiDirectTransfers.forEach { item ->
      val mappedStatus =
        when (item.status) {
          WifiDirectTransferStatus.TRANSFERRING -> UnifiedTransferStatus.ACTIVE
          WifiDirectTransferStatus.QUEUED, WifiDirectTransferStatus.CONNECTING -> UnifiedTransferStatus.QUEUED
          WifiDirectTransferStatus.COMPLETED -> UnifiedTransferStatus.COMPLETED
          WifiDirectTransferStatus.FAILED -> UnifiedTransferStatus.FAILED
          WifiDirectTransferStatus.CANCELED -> UnifiedTransferStatus.CANCELLED
        }
      val pct =
        if (item.totalBytes > 0L) ((item.bytesTransferred * 100L) / item.totalBytes).toInt().coerceIn(0, 100)
        else 0
      val eta =
        if (mappedStatus == UnifiedTransferStatus.ACTIVE) {
          estimateEtaSeconds(item.totalBytes, item.bytesTransferred, item.speedBytesPerSec)
        } else {
          null
        }
      merged.add(
        UnifiedTransferItem(
          id = "p2p:${item.id}",
          rawId = item.id,
          channel = UnifiedTransferChannel.WIFI_DIRECT,
          title = item.fileName,
          directionLabel = if (item.direction == WifiDirectTransferDirection.SEND) "P2P Send" else "P2P Receive",
          peerOrEndpoint = item.peerLabel.ifBlank { "Wi-Fi Direct peer" },
          bytesTransferred = item.bytesTransferred,
          totalBytes = item.totalBytes,
          speedBytesPerSec = item.speedBytesPerSec,
          status = mappedStatus,
          progressPercent = pct,
          etaSeconds = eta,
          detailMessage = item.errorMessage.ifBlank { item.savedDisplayPath },
          canCancel = mappedStatus == UnifiedTransferStatus.ACTIVE || mappedStatus == UnifiedTransferStatus.QUEUED,
          timestampMs = item.startedAtMs,
        ),
      )
    }

    browserDownloads.forEach { dl ->
      val mappedStatus =
        when (dl.status) {
          BrowserDownloadStatus.DOWNLOADING -> UnifiedTransferStatus.ACTIVE
          BrowserDownloadStatus.COMPLETED -> UnifiedTransferStatus.COMPLETED
          BrowserDownloadStatus.FAILED -> UnifiedTransferStatus.FAILED
          BrowserDownloadStatus.CANCELED -> UnifiedTransferStatus.CANCELLED
        }
      val pct =
        if (dl.totalBytes > 0L) ((dl.downloadedBytes * 100L) / dl.totalBytes).toInt().coerceIn(0, 100)
        else if (mappedStatus == UnifiedTransferStatus.COMPLETED) 100 else 0
      val eta =
        if (mappedStatus == UnifiedTransferStatus.ACTIVE) {
          estimateEtaSeconds(dl.totalBytes, dl.downloadedBytes, dl.speedBytesPerSec)
        } else {
          null
        }
      merged.add(
        UnifiedTransferItem(
          id = "dl:${dl.id}",
          rawId = dl.id,
          channel = UnifiedTransferChannel.DOWNLOADS,
          title = dl.fileName,
          directionLabel = "Browser Download",
          peerOrEndpoint = dl.redactedUrl,
          bytesTransferred = dl.downloadedBytes,
          totalBytes = dl.totalBytes,
          speedBytesPerSec = dl.speedBytesPerSec,
          status = mappedStatus,
          progressPercent = pct,
          etaSeconds = eta,
          detailMessage = dl.message,
          canRetry = dl.canRetry && (mappedStatus == UnifiedTransferStatus.FAILED || mappedStatus == UnifiedTransferStatus.CANCELLED),
          canCancel = mappedStatus == UnifiedTransferStatus.ACTIVE,
          timestampMs = dl.startedAtMs,
        ),
      )
    }

    val sorted =
      merged.sortedWith(
        compareBy<UnifiedTransferItem> { statusSortRank(it.status) }
          .thenByDescending { it.timestampMs },
      )
    val activeItems = sorted.filter { it.status == UnifiedTransferStatus.ACTIVE }
    val queuedCount = sorted.count { it.status == UnifiedTransferStatus.QUEUED || it.status == UnifiedTransferStatus.PAUSED }
    val totalSpeed = activeItems.sumOf { it.speedBytesPerSec.coerceAtLeast(0L) }
    val hasPartials =
      resumableTransfers.any {
        it.status == TransferStatus.FAILED || it.status == TransferStatus.CANCELLED || it.status == TransferStatus.PAUSED
      }

    return UnifiedTransferSnapshot(
      items = sorted,
      activeCount = activeItems.size,
      queuedCount = queuedCount,
      totalSpeedBytesPerSec = totalSpeed,
      hasCleanablePartials = hasPartials,
    )
  }

  private fun statusSortRank(status: UnifiedTransferStatus): Int =
    when (status) {
      UnifiedTransferStatus.ACTIVE -> 0
      UnifiedTransferStatus.QUEUED -> 1
      UnifiedTransferStatus.PAUSED -> 2
      UnifiedTransferStatus.FAILED -> 3
      UnifiedTransferStatus.COMPLETED -> 4
      UnifiedTransferStatus.CANCELLED -> 5
    }

  fun pauseItem(context: Context, item: UnifiedTransferItem) {
    if (item.channel == UnifiedTransferChannel.RESUMABLE) {
      ResumableTransferManager.getInstance(context).pauseTransfer(item.rawId)
    }
  }

  fun resumeItem(context: Context, item: UnifiedTransferItem) {
    if (item.channel == UnifiedTransferChannel.RESUMABLE) {
      ResumableTransferManager.getInstance(context).resumeTransfer(item.rawId)
    }
  }

  fun retryItem(context: Context, item: UnifiedTransferItem, rootDir: File) {
    when (item.channel) {
      UnifiedTransferChannel.RESUMABLE -> ResumableTransferManager.getInstance(context).retryTransfer(item.rawId)
      UnifiedTransferChannel.DOWNLOADS -> BrowserDownloadManager.retryDownload(item.rawId, rootDir)
      else -> Unit
    }
  }

  fun cancelItem(context: Context, item: UnifiedTransferItem) {
    when (item.channel) {
      UnifiedTransferChannel.RESUMABLE -> ResumableTransferManager.getInstance(context).cancelTransfer(item.rawId)
      UnifiedTransferChannel.WIFI_DIRECT -> WifiDirectShareManager.cancelTransfer(item.rawId)
      UnifiedTransferChannel.DOWNLOADS -> BrowserDownloadManager.cancelDownload(item.rawId)
      else -> Unit
    }
  }

  fun cleanupCompletedAndPartials(context: Context) {
    ResumableTransferManager.getInstance(context).cleanupAbandonedPartials()
    WifiDirectShareManager.clearCompletedTransfers()
    BrowserDownloadManager.clearFinished()
  }
}
