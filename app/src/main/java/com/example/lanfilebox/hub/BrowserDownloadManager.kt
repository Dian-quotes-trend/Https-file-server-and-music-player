package com.example.lanfilebox.hub

import android.content.Context
import java.io.File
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

data class BrowserDownloadItem(
  val id: String,
  val url: String,
  val fileName: String,
  val mimeType: String,
  val userAgent: String?,
  val contentDisposition: String?,
  val cookieHeader: String?,
  val referer: String? = null,
  val downloadedBytes: Long = 0L,
  val totalBytes: Long = -1L,
  val speedBytesPerSec: Long = 0L,
  val status: BrowserDownloadStatus = BrowserDownloadStatus.DOWNLOADING,
  val file: File? = null,
  val relativePath: String = "",
  val message: String = "",
  val startedAtMs: Long = System.currentTimeMillis(),
) {
  val progressFraction: Float?
    get() =
      if (totalBytes > 0L) (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
      else null
}

/**
 * Process-scoped live download manager for the embedded browser.
 * Supports unlimited file sizes, all MIME/file types, live progress tracking, cancelation, and retry.
 */
object BrowserDownloadManager {
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private val cancelFlags = ConcurrentHashMap<String, Boolean>()
  private val _downloads = MutableStateFlow<List<BrowserDownloadItem>>(emptyList())
  val downloads: StateFlow<List<BrowserDownloadItem>> = _downloads.asStateFlow()
  @Volatile private var appContext: Context? = null

  fun init(context: Context) {
    appContext = context.applicationContext
    BrowserDownloadNotificationHelper.ensureChannel(context.applicationContext)
  }

  fun activeCount(): Int = _downloads.value.count { it.status == BrowserDownloadStatus.DOWNLOADING }

  fun enqueueHttpDownload(
    url: String,
    rootDir: File,
    userAgent: String? = null,
    contentDisposition: String? = null,
    mimeType: String? = null,
    cookieHeader: String? = null,
    referer: String? = null,
  ): BrowserDownloadItem {
    val initialName =
      BrowserPreferences.sanitizeDownloadFilename(
        rawFileName = null,
        url = url,
        mimeType = mimeType,
        contentDisposition = contentDisposition,
      )
    val id = UUID.randomUUID().toString()
    val item =
      BrowserDownloadItem(
        id = id,
        url = url,
        fileName = initialName,
        mimeType = mimeType.orEmpty().ifBlank { "application/octet-stream" },
        userAgent = userAgent,
        contentDisposition = contentDisposition,
        cookieHeader = cookieHeader,
        referer = referer,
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
        fileName = initialName,
        mimeType = mimeTypeHint.orEmpty().ifBlank { "application/octet-stream" },
        userAgent = null,
        contentDisposition = contentDisposition,
        cookieHeader = null,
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
          maxBytes = Long.MAX_VALUE,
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
          ).also { done ->
            BrowserDownloadNotificationHelper.notifyFinished(appContext, done)
          }
        }
      }
    }
    return item
  }

  fun cancelDownload(id: String) {
    cancelFlags[id] = true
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
    if (existing.url.startsWith("data:", ignoreCase = true)) {
      removeDownload(id)
      enqueueDataUriDownload(existing.url, rootDir, existing.mimeType, existing.contentDisposition)
      return
    }
    cancelFlags[id] = false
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
    scope.launch {
      val result =
        BrowserPreferences.downloadUrlToSharedDownloads(
          url = item.url,
          rootDir = rootDir,
          userAgent = item.userAgent,
          contentDisposition = item.contentDisposition,
          mimeType = item.mimeType,
          cookieHeader = item.cookieHeader,
          referer = item.referer,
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
              message = if (nextStatus == BrowserDownloadStatus.CANCELED) "Download canceled." else result.message,
            ).also { done ->
              BrowserDownloadNotificationHelper.notifyFinished(appContext, done)
            }
          }
        }
      }
    }
  }
}
