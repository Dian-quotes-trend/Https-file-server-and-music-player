package com.example.lanfilebox.hub

import android.content.Context
import android.util.Base64
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class BrowserDownloadStatus {
  DOWNLOADING,
  COMPLETED,
  FAILED,
  CANCELED,
}

private data class DownloadRequestSnapshot(
  val userAgent: String?,
  val cookieHeader: String?,
  val referer: String?,
)

private data class ActiveBlobTransfer(
  val tempFile: File,
  val downloadsDir: File,
  val fileName: String,
  val totalExpectedBytes: Long,
  val outputStream: FileOutputStream,
  var writtenBytes: Long = 0L,
  val startedAtMs: Long = System.currentTimeMillis(),
)

data class BrowserDownloadItem(
  val id: String,
  val url: String,
  val redactedUrl: String = BrowserDiagnostics.sanitizeUrlOriginAndPath(url),
  val fileName: String,
  val mimeType: String,
  val userAgent: String?,
  val contentDisposition: String?,
  val downloadedBytes: Long = 0L,
  val totalBytes: Long = -1L,
  val speedBytesPerSec: Long = 0L,
  val status: BrowserDownloadStatus = BrowserDownloadStatus.DOWNLOADING,
  val file: File? = null,
  val relativePath: String = "",
  val message: String = "",
  val canRetry: Boolean = true,
  val startedAtMs: Long = System.currentTimeMillis(),
) {
  val progressFraction: Float?
    get() =
      if (totalBytes > 0L) (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
      else null
}

/**
 * Process-scoped live download manager for the embedded browser.
 * Supports authenticated HTTP/HTTPS downloads via short-lived in-memory request snapshots
 * (never exposed in UI/state/notifications), data URIs, and bounded chunked blob transfers.
 */
object BrowserDownloadManager {
  const val MAX_BLOB_DOWNLOAD_BYTES: Long = 150L * 1024L * 1024L
  const val BLOB_CHUNK_BYTES: Int = 512 * 1024

  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private val cancelFlags = ConcurrentHashMap<String, Boolean>()
  private val requestSnapshots = ConcurrentHashMap<String, DownloadRequestSnapshot>()
  private val activeBlobTransfers = ConcurrentHashMap<String, ActiveBlobTransfer>()
  private val _downloads = MutableStateFlow<List<BrowserDownloadItem>>(emptyList())
  val downloads: StateFlow<List<BrowserDownloadItem>> = _downloads.asStateFlow()
  @Volatile private var appContext: Context? = null

  fun init(context: Context) {
    appContext = context.applicationContext
    BrowserDownloadNotificationHelper.ensureChannel(context.applicationContext)
  }

  fun activeCount(): Int = _downloads.value.count { it.status == BrowserDownloadStatus.DOWNLOADING }

  fun isDownloadCanceled(id: String): Boolean = cancelFlags[id] == true

  fun enqueueHttpDownload(
    url: String,
    rootDir: File,
    userAgent: String? = null,
    contentDisposition: String? = null,
    mimeType: String? = null,
    cookieHeader: String? = null,
    referer: String? = null,
    suggestedFileName: String? = null,
  ): BrowserDownloadItem {
    val initialName =
      BrowserPreferences.sanitizeDownloadFilename(
        rawFileName = suggestedFileName,
        url = url,
        mimeType = mimeType,
        contentDisposition = contentDisposition,
      )
    val id = UUID.randomUUID().toString()
    val redacted = BrowserDiagnostics.sanitizeUrlOriginAndPath(url)
    requestSnapshots[id] =
      DownloadRequestSnapshot(
        userAgent = userAgent,
        cookieHeader = cookieHeader,
        referer = referer,
      )
    val item =
      BrowserDownloadItem(
        id = id,
        url = url,
        redactedUrl = redacted,
        fileName = initialName,
        mimeType = mimeType.orEmpty().ifBlank { "application/octet-stream" },
        userAgent = userAgent,
        contentDisposition = contentDisposition,
        status = BrowserDownloadStatus.DOWNLOADING,
        message = "Starting download…",
      )
    cancelFlags[id] = false
    _downloads.update { current -> listOf(item) + current }
    BrowserDownloadNotificationHelper.notifyProgress(appContext, item, force = true)
    launchHttpJob(item, rootDir)
    return item
  }

  fun enqueueDataUriDownload(
    dataUri: String,
    rootDir: File,
    mimeTypeHint: String? = null,
    contentDisposition: String? = null,
  ): BrowserDownloadItem {
    val id = UUID.randomUUID().toString()
    val initialName =
      BrowserPreferences.sanitizeDownloadFilename(
        rawFileName = null,
        url = "https://local.export/export",
        mimeType = mimeTypeHint,
        contentDisposition = contentDisposition,
      )
    val item =
      BrowserDownloadItem(
        id = id,
        url = dataUri,
        redactedUrl = "data:<redacted>",
        fileName = initialName,
        mimeType = mimeTypeHint.orEmpty().ifBlank { "application/octet-stream" },
        userAgent = null,
        contentDisposition = contentDisposition,
        status = BrowserDownloadStatus.DOWNLOADING,
        message = "Saving exported file…",
      )
    _downloads.update { current -> listOf(item) + current }
    scope.launch {
      val result =
        BrowserPreferences.saveDataUriDownloadToSharedDownloads(
          dataUri = dataUri,
          rootDir = rootDir,
          mimeTypeHint = mimeTypeHint,
          contentDisposition = contentDisposition,
          maxBytes = MAX_BLOB_DOWNLOAD_BYTES,
        )
      _downloads.update { list ->
        list.map { existing ->
          if (existing.id != id) existing
          else existing.copy(
            fileName = result.fileName.ifBlank { existing.fileName },
            downloadedBytes = result.bytesWritten,
            totalBytes = result.bytesWritten,
            status = if (result.ok) BrowserDownloadStatus.COMPLETED else BrowserDownloadStatus.FAILED,
            file = result.file,
            relativePath = result.relativePath,
            message = result.message,
            speedBytesPerSec = 0L,
            canRetry = !result.ok && !result.isExpiredOrDenied,
          ).also { done ->
            BrowserDownloadNotificationHelper.notifyFinished(appContext, done)
          }
        }
      }
    }
    return item
  }

  /**
   * Starts a bounded, disk-streamed chunked blob download into canonical `<root>/Downloads`.
   * Returns the created download ID or null if the size limit or storage check failed.
   */
  fun beginChunkedBlobDownload(
    rootDir: File,
    mimeTypeHint: String? = null,
    contentDisposition: String? = null,
    totalBytes: Long = -1L,
    suggestedFileName: String? = null,
  ): Pair<String?, String> {
    if (totalBytes > MAX_BLOB_DOWNLOAD_BYTES) {
      val limitMb = MAX_BLOB_DOWNLOAD_BYTES / (1024L * 1024L)
      return null to "Blob download exceeds $limitMb MB in-memory safety limit."
    }
    val downloadsDir = BrowserPreferences.resolveSafeDownloadsDir(rootDir)
      ?: return null to "Shared Downloads folder is not accessible or writable."

    val safeName =
      BrowserPreferences.sanitizeDownloadFilename(
        rawFileName = suggestedFileName?.takeIf { it.isNotBlank() },
        url = "https://local.export/blob_download",
        mimeType = mimeTypeHint,
        contentDisposition = contentDisposition,
      )
    val id = UUID.randomUUID().toString()
    val tempFile = File(downloadsDir, ".part_blob_${System.nanoTime()}_$safeName")
    val stream =
      runCatching { FileOutputStream(tempFile) }.getOrElse {
        runCatching { tempFile.delete() }
        return null to "Could not prepare download file in /Downloads."
      }

    activeBlobTransfers[id] =
      ActiveBlobTransfer(
        tempFile = tempFile,
        downloadsDir = downloadsDir,
        fileName = safeName,
        totalExpectedBytes = totalBytes,
        outputStream = stream,
      )
    cancelFlags[id] = false
    val item =
      BrowserDownloadItem(
        id = id,
        url = "blob:<session>",
        redactedUrl = "blob:<session>",
        fileName = safeName,
        mimeType = mimeTypeHint.orEmpty().ifBlank { "application/octet-stream" },
        userAgent = null,
        contentDisposition = contentDisposition,
        downloadedBytes = 0L,
        totalBytes = totalBytes,
        status = BrowserDownloadStatus.DOWNLOADING,
        message = "Streaming blob to /Downloads…",
        canRetry = false,
      )
    _downloads.update { current -> listOf(item) + current }
    BrowserDownloadNotificationHelper.notifyProgress(appContext, item, force = true)
    return id to "Saving $safeName…"
  }

  fun appendBlobChunkBase64(id: String, base64Chunk: String): Result<Long> {
    val transfer = activeBlobTransfers[id]
      ?: return Result.failure(IllegalStateException("Blob download session not found."))
    if (cancelFlags[id] == true) {
      failChunkedBlobDownload(id, "Download canceled.", canceled = true)
      return Result.failure(InterruptedException("Download canceled."))
    }
    val bytes =
      runCatching { Base64.decode(base64Chunk, Base64.DEFAULT) }
        .getOrElse {
          failChunkedBlobDownload(id, "Corrupted blob chunk data.")
          return Result.failure(it)
        }
    val nextTotal = transfer.writtenBytes + bytes.size.toLong()
    if (nextTotal > MAX_BLOB_DOWNLOAD_BYTES) {
      val limitMb = MAX_BLOB_DOWNLOAD_BYTES / (1024L * 1024L)
      failChunkedBlobDownload(id, "Blob download exceeded $limitMb MB limit.")
      return Result.failure(IllegalStateException("Blob size limit exceeded."))
    }
    runCatching {
      transfer.outputStream.write(bytes)
    }.onFailure { err ->
      failChunkedBlobDownload(id, BrowserDiagnostics.redactSensitiveText(err.message).ifBlank { "Disk write failed." })
      return Result.failure(err)
    }
    transfer.writtenBytes = nextTotal
    val elapsedSec = ((System.currentTimeMillis() - transfer.startedAtMs).coerceAtLeast(250L)) / 1000.0
    val speed = (nextTotal / elapsedSec).toLong()
    _downloads.update { list ->
      list.map { existing ->
        if (existing.id != id || existing.status != BrowserDownloadStatus.DOWNLOADING) existing
        else existing.copy(
          downloadedBytes = nextTotal,
          speedBytesPerSec = speed,
          message =
            if (transfer.totalExpectedBytes > 0L) {
              "${BrowserPreferences.formatBytes(nextTotal)} / ${BrowserPreferences.formatBytes(transfer.totalExpectedBytes)}"
            } else {
              BrowserPreferences.formatBytes(nextTotal)
            },
        ).also { updated ->
          BrowserDownloadNotificationHelper.notifyProgress(appContext, updated, force = false)
        }
      }
    }
    return Result.success(nextTotal)
  }

  fun finishChunkedBlobDownload(id: String): BrowserDownloadResult {
    val transfer = activeBlobTransfers.remove(id)
      ?: return BrowserDownloadResult(ok = false, message = "Blob transfer already finished.")
    cancelFlags.remove(id)
    runCatching {
      transfer.outputStream.flush()
      transfer.outputStream.close()
    }
    val targetFile = BrowserPreferences.deduplicateDownloadFile(transfer.downloadsDir, transfer.fileName)
    val moved =
      runCatching {
        if (!transfer.tempFile.renameTo(targetFile)) {
          transfer.tempFile.copyTo(targetFile, overwrite = true)
          transfer.tempFile.delete()
        }
        true
      }.getOrElse {
        runCatching { transfer.tempFile.delete() }
        runCatching { targetFile.delete() }
        false
      }
    if (!moved) {
      failChunkedBlobDownload(id, "Could not finalize file in /Downloads.")
      return BrowserDownloadResult(ok = false, message = "Could not finalize file in /Downloads.")
    }
    _downloads.update { list ->
      list.map { existing ->
        if (existing.id != id) existing
        else existing.copy(
          fileName = targetFile.name,
          downloadedBytes = transfer.writtenBytes,
          totalBytes = transfer.writtenBytes,
          speedBytesPerSec = 0L,
          status = BrowserDownloadStatus.COMPLETED,
          file = targetFile,
          relativePath = "/Downloads/${targetFile.name}",
          message = "Saved ${targetFile.name} to /Downloads",
          canRetry = false,
        ).also { done ->
          BrowserDownloadNotificationHelper.notifyFinished(appContext, done)
          com.example.lanfilebox.AudioFeedbackManager.onFileDownloadComplete(appContext)
        }
      }
    }
    return BrowserDownloadResult(
      ok = true,
      file = targetFile,
      fileName = targetFile.name,
      relativePath = "/Downloads/${targetFile.name}",
      bytesWritten = transfer.writtenBytes,
      message = "Saved ${targetFile.name} to /Downloads",
    )
  }

  fun failChunkedBlobDownload(id: String, reason: String, canceled: Boolean = false) {
    val transfer = activeBlobTransfers.remove(id)
    cancelFlags.remove(id)
    if (transfer != null) {
      runCatching { transfer.outputStream.close() }
      runCatching { transfer.tempFile.delete() }
    }
    val nextStatus = if (canceled) BrowserDownloadStatus.CANCELED else BrowserDownloadStatus.FAILED
    val cleanMsg = BrowserDiagnostics.redactSensitiveText(reason, 180).ifBlank { "Blob download failed." }
    _downloads.update { list ->
      list.map { existing ->
        if (existing.id != id) existing
        else existing.copy(
          speedBytesPerSec = 0L,
          status = nextStatus,
          message = cleanMsg,
          canRetry = false,
        ).also { done ->
          BrowserDownloadNotificationHelper.notifyFinished(appContext, done)
        }
      }
    }
  }

  fun cancelDownload(id: String) {
    cancelFlags[id] = true
    requestSnapshots.remove(id)
    if (activeBlobTransfers.containsKey(id)) {
      failChunkedBlobDownload(id, "Download canceled.", canceled = true)
      return
    }
    _downloads.update { list ->
      list.map { item ->
        if (item.id == id && item.status == BrowserDownloadStatus.DOWNLOADING) {
          item.copy(
            status = BrowserDownloadStatus.CANCELED,
            speedBytesPerSec = 0L,
            message = "Download canceled.",
          )
        } else {
          item
        }
      }
    }
    BrowserDownloadNotificationHelper.cancelNotification(appContext, id)
  }

  fun retryDownload(id: String, rootDir: File) {
    val existing = _downloads.value.firstOrNull { it.id == id } ?: return
    if (existing.status == BrowserDownloadStatus.DOWNLOADING) return
    if (!existing.canRetry || existing.url.startsWith("blob:", ignoreCase = true)) {
      _downloads.update { list ->
        list.map {
          if (it.id == id) it.copy(message = "Reload the source page to obtain a fresh download link.")
          else it
        }
      }
      return
    }
    if (existing.url.startsWith("data:", ignoreCase = true)) {
      removeDownload(id)
      enqueueDataUriDownload(existing.url, rootDir, existing.mimeType, existing.contentDisposition)
      return
    }
    cancelFlags[id] = false
    requestSnapshots[id] =
      DownloadRequestSnapshot(
        userAgent = existing.userAgent,
        cookieHeader = null,
        referer = null,
      )
    val reset =
      existing.copy(
        downloadedBytes = 0L,
        totalBytes = -1L,
        speedBytesPerSec = 0L,
        status = BrowserDownloadStatus.DOWNLOADING,
        message = "Retrying…",
        startedAtMs = System.currentTimeMillis(),
      )
    _downloads.update { list -> list.map { if (it.id == id) reset else it } }
    launchHttpJob(reset, rootDir)
  }

  fun removeDownload(id: String) {
    cancelFlags[id] = true
    requestSnapshots.remove(id)
    activeBlobTransfers.remove(id)?.let { t ->
      runCatching { t.outputStream.close() }
      runCatching { t.tempFile.delete() }
    }
    _downloads.update { list -> list.filterNot { it.id == id } }
  }

  fun clearFinished() {
    _downloads.update { list ->
      list.filter { it.status == BrowserDownloadStatus.DOWNLOADING }
    }
  }

  private fun launchHttpJob(item: BrowserDownloadItem, rootDir: File) {
    val id = item.id
    val startMs = item.startedAtMs
    // Consume the short-lived header snapshot immediately so secrets do not stay in memory after launch.
    val snapshot = requestSnapshots.remove(id)
    scope.launch {
      val result =
        BrowserPreferences.downloadUrlToSharedDownloads(
          url = item.url,
          rootDir = rootDir,
          userAgent = snapshot?.userAgent ?: item.userAgent,
          contentDisposition = item.contentDisposition,
          mimeType = item.mimeType,
          cookieHeader = snapshot?.cookieHeader,
          referer = snapshot?.referer,
          suggestedFileName = item.fileName.takeIf { it.isNotBlank() && !it.startsWith("download_") },
          cookieLookup = { hopUrl ->
            runCatching { android.webkit.CookieManager.getInstance().getCookie(hopUrl) }.getOrNull()
          },
          maxBytes = Long.MAX_VALUE,
          isCanceled = { cancelFlags[id] == true },
          onProgress = { downloaded, total ->
            val elapsedSec = ((System.currentTimeMillis() - startMs).coerceAtLeast(250L)) / 1000.0
            val speed = (downloaded / elapsedSec).toLong()
            _downloads.update { list ->
              list.map { existing ->
                if (existing.id != id || existing.status != BrowserDownloadStatus.DOWNLOADING) existing
                else existing.copy(
                  downloadedBytes = downloaded,
                  totalBytes = total,
                  speedBytesPerSec = speed,
                  message =
                    if (total > 0L) {
                      "${BrowserPreferences.formatBytes(downloaded)} / ${BrowserPreferences.formatBytes(total)}"
                    } else {
                      BrowserPreferences.formatBytes(downloaded)
                    },
                ).also { updated ->
                  BrowserDownloadNotificationHelper.notifyProgress(appContext, updated, force = false)
                }
              }
            }
          },
        )
      val wasCanceled = cancelFlags.remove(id) == true
      _downloads.update { list ->
        list.map { existing ->
          if (existing.id != id) existing
          else {
            val nextStatus =
              when {
                result.ok -> BrowserDownloadStatus.COMPLETED
                wasCanceled || existing.status == BrowserDownloadStatus.CANCELED -> BrowserDownloadStatus.CANCELED
                else -> BrowserDownloadStatus.FAILED
              }
            existing.copy(
              fileName = result.fileName.ifBlank { existing.fileName },
              downloadedBytes = if (result.ok) result.bytesWritten else existing.downloadedBytes,
              totalBytes = if (result.ok) result.bytesWritten else existing.totalBytes,
              speedBytesPerSec = 0L,
              status = nextStatus,
              file = result.file,
              relativePath = result.relativePath,
              canRetry = !result.ok && !result.isExpiredOrDenied,
              message =
                if (nextStatus == BrowserDownloadStatus.CANCELED) "Download canceled."
                else BrowserDiagnostics.redactSensitiveText(result.message, 180),
            ).also { done ->
              BrowserDownloadNotificationHelper.notifyFinished(appContext, done)
              if (done.status == BrowserDownloadStatus.COMPLETED) {
                com.example.lanfilebox.AudioFeedbackManager.onFileDownloadComplete(appContext)
              }
            }
          }
        }
      }
    }
  }
}
