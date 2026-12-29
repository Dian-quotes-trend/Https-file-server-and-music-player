package com.example.ui.hub

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.InsertDriveFile
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.lanfilebox.hub.BrowserDownloadItem
import com.example.lanfilebox.hub.BrowserDownloadStatus
import com.example.lanfilebox.hub.BrowserPreferences
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun BrowserDownloadsDialog(
  downloads: List<BrowserDownloadItem>,
  rootDir: File,
  onCancelDownload: (String) -> Unit,
  onRetryDownload: (String) -> Unit,
  onRemoveDownload: (String) -> Unit,
  onClearFinished: () -> Unit,
  onOpenFile: (File) -> Unit,
  onDeleteSavedFile: (File) -> Unit,
  onOpenDownloadsFolder: (() -> Unit)? = null,
  onDismiss: () -> Unit,
) {
  var savedFiles by remember { mutableStateOf<List<File>>(emptyList()) }
  var refreshTick by remember { mutableStateOf(0) }
  val dateFmt = remember { SimpleDateFormat("MMM dd, HH:mm", Locale.US) }

  LaunchedEffect(rootDir, downloads.count { it.status == BrowserDownloadStatus.COMPLETED }, refreshTick) {
    savedFiles = withContext(Dispatchers.IO) { BrowserPreferences.listSavedDownloads(rootDir) }
  }

  val activeFilePaths =
    remember(downloads) {
      downloads.mapNotNull { it.file?.canonicalPath }.toSet()
    }
  val diskOnlyFiles =
    remember(savedFiles, activeFilePaths) {
      savedFiles.filter { runCatching { it.canonicalPath !in activeFilePaths }.getOrDefault(true) }
    }

  AlertDialog(
    onDismissRequest = onDismiss,
    modifier = Modifier.testTag("hub_browser_downloads_dialog"),
    title = {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(
          imageVector = Icons.Outlined.Download,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
        )
        Text(
          text = stringResource(R.string.browser_downloads),
          style = MaterialTheme.typography.titleLarge,
          modifier = Modifier.weight(1f),
        )
        if (onOpenDownloadsFolder != null) {
          IconButton(
            onClick = {
              onDismiss()
              onOpenDownloadsFolder()
            },
            modifier = Modifier.testTag("hub_browser_downloads_open_folder"),
          ) {
            Icon(
              imageVector = Icons.Outlined.FolderOpen,
              contentDescription = "Open Downloads folder",
            )
          }
        }
      }
    },
    text = {
      if (downloads.isEmpty() && diskOnlyFiles.isEmpty()) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Icon(
            imageVector = Icons.Outlined.Download,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(36.dp),
          )
          Text(
            text = stringResource(R.string.browser_downloads_empty),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      } else {
        LazyColumn(
          modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          if (downloads.isNotEmpty()) {
            item(key = "active_hdr") {
              Text(
                text = stringResource(R.string.browser_downloads_active_header),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            items(downloads, key = { it.id }) { item ->
              DownloadRowCard(
                item = item,
                onCancel = { onCancelDownload(item.id) },
                onRetry = { onRetryDownload(item.id) },
                onRemove = { onRemoveDownload(item.id) },
                onOpen = { item.file?.let(onOpenFile) },
              )
            }
          }
          if (diskOnlyFiles.isNotEmpty()) {
            if (downloads.isNotEmpty()) {
              item(key = "saved_div") {
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
              }
            }
            item(key = "saved_hdr") {
              Text(
                text = stringResource(R.string.browser_downloads_saved_header),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            items(diskOnlyFiles, key = { it.absolutePath }) { file ->
              Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier =
                  Modifier.fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onOpenFile(file) },
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  Icon(
                    imageVector = Icons.Outlined.InsertDriveFile,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp),
                  )
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      text = file.name,
                      style = MaterialTheme.typography.bodyMedium,
                      fontWeight = FontWeight.Medium,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                      text = "${BrowserPreferences.formatBytes(file.length())} • ${dateFmt.format(Date(file.lastModified()))}",
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                      maxLines = 1,
                    )
                  }
                  IconButton(
                    onClick = {
                      onDeleteSavedFile(file)
                      refreshTick++
                    },
                  ) {
                    Icon(
                      imageVector = Icons.Outlined.DeleteOutline,
                      contentDescription = "Delete ${file.name}",
                      tint = MaterialTheme.colorScheme.error,
                    )
                  }
                }
              }
            }
          }
        }
      }
    },
    confirmButton = {
      TextButton(
        onClick = onDismiss,
        modifier = Modifier.heightIn(min = 48.dp),
      ) {
        Text(stringResource(R.string.action_close))
      }
    },
    dismissButton =
      if (downloads.any { it.status != BrowserDownloadStatus.DOWNLOADING }) {
        {
          TextButton(
            onClick = onClearFinished,
            modifier = Modifier.heightIn(min = 48.dp),
          ) {
            Text("Clear Finished")
          }
        }
      } else {
        null
      },
  )
}

@Composable
private fun DownloadRowCard(
  item: BrowserDownloadItem,
  onCancel: () -> Unit,
  onRetry: () -> Unit,
  onRemove: () -> Unit,
  onOpen: () -> Unit,
) {
  val isDone = item.status == BrowserDownloadStatus.COMPLETED
  val isDownloading = item.status == BrowserDownloadStatus.DOWNLOADING
  val isFailedOrCanceled =
    item.status == BrowserDownloadStatus.FAILED || item.status == BrowserDownloadStatus.CANCELED

  Surface(
    shape = RoundedCornerShape(14.dp),
    color = MaterialTheme.colorScheme.surfaceContainer,
    border =
      if (isDownloading) BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f))
      else null,
    modifier =
      Modifier.fillMaxWidth()
        .clip(RoundedCornerShape(14.dp))
        .clickable(enabled = isDone && item.file != null) { onOpen() },
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(
          imageVector = Icons.Outlined.InsertDriveFile,
          contentDescription = null,
          tint =
            when (item.status) {
              BrowserDownloadStatus.COMPLETED -> MaterialTheme.colorScheme.tertiary
              BrowserDownloadStatus.FAILED -> MaterialTheme.colorScheme.error
              else -> MaterialTheme.colorScheme.primary
            },
          modifier = Modifier.size(22.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = item.fileName,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          val statusLine =
            when {
              isDownloading -> {
                val pct = item.progressFraction?.let { " (${(it * 100).toInt()}%)" }.orEmpty()
                val speed =
                  if (item.speedBytesPerSec > 0L) {
                    " • ${BrowserPreferences.formatBytes(item.speedBytesPerSec)}/s"
                  } else ""
                "${item.message}$pct$speed"
              }
              isDone -> "${BrowserPreferences.formatBytes(item.downloadedBytes)} • Saved"
              else -> item.message.ifBlank { item.status.name }
            }
          Text(
            text = statusLine,
            style = MaterialTheme.typography.labelSmall,
            color =
              if (item.status == BrowserDownloadStatus.FAILED) MaterialTheme.colorScheme.error
              else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
          )
        }
        if (isDownloading) {
          IconButton(onClick = onCancel) {
            Icon(
              imageVector = Icons.Outlined.Close,
              contentDescription = "Cancel download",
              tint = MaterialTheme.colorScheme.error,
            )
          }
        } else {
          if (isFailedOrCanceled && item.canRetry) {
            IconButton(onClick = onRetry) {
              Icon(
                imageVector = Icons.Outlined.Refresh,
                contentDescription = "Retry download",
                tint = MaterialTheme.colorScheme.primary,
              )
            }
          }
          IconButton(onClick = onRemove) {
            Icon(
              imageVector = Icons.Outlined.DeleteOutline,
              contentDescription = "Remove from list",
            )
          }
        }
      }
      if (isDownloading) {
        val fraction = item.progressFraction
        if (fraction != null) {
          LinearProgressIndicator(
            progress = { fraction },
            modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(4.dp)),
          )
        } else {
          LinearProgressIndicator(
            modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(4.dp)),
          )
        }
      }
    }
  }
}
