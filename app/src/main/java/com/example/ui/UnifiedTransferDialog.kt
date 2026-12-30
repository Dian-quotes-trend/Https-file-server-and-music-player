package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.DeviceStats
import com.example.R
import com.example.ServerPreferences
import com.example.lanfilebox.UnifiedTransferChannel
import com.example.lanfilebox.UnifiedTransferCoordinator
import com.example.lanfilebox.UnifiedTransferItem
import com.example.lanfilebox.UnifiedTransferSnapshot
import com.example.lanfilebox.UnifiedTransferStatus
import com.example.ui.theme.AmberAccent
import com.example.ui.theme.EmeraldOnline
import java.io.File

@Composable
fun UnifiedTransferDialog(
  rootDir: File? = null,
  onDismiss: () -> Unit,
) {
  val context = LocalContext.current
  val resolvedRoot = remember(context, rootDir) { rootDir ?: ServerPreferences(context).getRootDirectory() }
  val snapshotFlow = remember(context) { UnifiedTransferCoordinator.observe(context) }
  val snapshot by snapshotFlow.collectAsStateWithLifecycle(initialValue = UnifiedTransferSnapshot())
  var selectedChannel by remember { mutableStateOf(UnifiedTransferChannel.ALL) }

  val filteredItems =
    remember(snapshot.items, selectedChannel) {
      if (selectedChannel == UnifiedTransferChannel.ALL) snapshot.items
      else snapshot.items.filter { it.channel == selectedChannel }
    }

  AlertDialog(
    onDismissRequest = onDismiss,
    modifier = Modifier.testTag("unified_transfer_dialog"),
    title = {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.weight(1f),
        ) {
          Icon(
            imageVector = Icons.Outlined.SwapVert,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(22.dp),
          )
          Column {
            Text(
              text = stringResource(R.string.title_unified_transfers),
              style = MaterialTheme.typography.titleLarge,
              fontWeight = FontWeight.Bold,
            )
            Text(
              text = stringResource(R.string.subtitle_unified_transfers),
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
        if (snapshot.activeCount > 0) {
          Surface(
            shape = RoundedCornerShape(999.dp),
            color = EmeraldOnline.copy(alpha = 0.14f),
          ) {
            Text(
              text = "${snapshot.activeCount} live",
              style = MaterialTheme.typography.labelSmall,
              color = EmeraldOnline,
              fontWeight = FontWeight.Bold,
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            )
          }
        }
      }
    },
    text = {
      Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        if (snapshot.totalSpeedBytesPerSec > 0L || snapshot.queuedCount > 0) {
          Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.55f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = "Speed: ${DeviceStats.formatRateBytes(snapshot.totalSpeedBytesPerSec)}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold,
              )
              Text(
                text = "${snapshot.activeCount} active • ${snapshot.queuedCount} queued",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }

        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          UnifiedTransferChannel.entries.forEach { ch ->
            FilterChip(
              selected = selectedChannel == ch,
              onClick = { selectedChannel = ch },
              label = { Text(ch.label) },
              modifier = Modifier.heightIn(min = 48.dp).testTag("transfer_channel_chip_${ch.name}"),
            )
          }
        }

        if (filteredItems.isEmpty()) {
          Text(
            text = "No transfers in this channel right now. Start a LAN upload/download, Wi-Fi Direct share, or browser download to monitor speed and ETA here.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(vertical = 12.dp),
          )
        } else {
          LazyColumn(
            modifier = Modifier.fillMaxWidth().height(290.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            items(filteredItems, key = { it.id }) { item ->
              UnifiedTransferRow(
                item = item,
                onPause = { UnifiedTransferCoordinator.pauseItem(context, item) },
                onResume = { UnifiedTransferCoordinator.resumeItem(context, item) },
                onRetry = { UnifiedTransferCoordinator.retryItem(context, item, resolvedRoot) },
                onCancel = { UnifiedTransferCoordinator.cancelItem(context, item) },
              )
            }
          }
        }
      }
    },
    confirmButton = {
      TextButton(onClick = onDismiss) {
        Text("Close")
      }
    },
    dismissButton = {
      if (snapshot.items.any { it.status == UnifiedTransferStatus.COMPLETED || it.status == UnifiedTransferStatus.FAILED || it.status == UnifiedTransferStatus.CANCELLED || snapshot.hasCleanablePartials }) {
        TextButton(
          onClick = { UnifiedTransferCoordinator.cleanupCompletedAndPartials(context) },
          modifier = Modifier.testTag("unified_transfer_cleanup_btn"),
        ) {
          Icon(
            imageVector = Icons.Outlined.CleaningServices,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
          )
          Spacer(modifier = Modifier.width(4.dp))
          Text("Clean Done")
        }
      }
    },
  )
}

@Composable
private fun UnifiedTransferRow(
  item: UnifiedTransferItem,
  onPause: () -> Unit,
  onResume: () -> Unit,
  onRetry: () -> Unit,
  onCancel: () -> Unit,
) {
  val statusColor =
    when (item.status) {
      UnifiedTransferStatus.ACTIVE -> MaterialTheme.colorScheme.primary
      UnifiedTransferStatus.COMPLETED -> EmeraldOnline
      UnifiedTransferStatus.PAUSED, UnifiedTransferStatus.QUEUED -> AmberAccent
      UnifiedTransferStatus.FAILED -> MaterialTheme.colorScheme.error
      UnifiedTransferStatus.CANCELLED -> MaterialTheme.colorScheme.onSurfaceVariant
    }

  Surface(
    shape = RoundedCornerShape(12.dp),
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
    modifier = Modifier.fillMaxWidth().testTag("unified_transfer_item_${item.id}"),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
          Text(
            text = item.title,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            text = "${item.channel.label} • ${item.directionLabel} • ${item.peerOrEndpoint}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
        Text(
          text =
            when {
              item.totalBytes > 0L -> "${item.progressPercent}%"
              item.status == UnifiedTransferStatus.COMPLETED -> "Done"
              else -> DeviceStats.formatBytes(item.bytesTransferred)
            },
          style = MaterialTheme.typography.labelMedium,
          fontWeight = FontWeight.Bold,
          color = statusColor,
        )
      }

      if (item.status == UnifiedTransferStatus.ACTIVE || item.status == UnifiedTransferStatus.PAUSED || item.status == UnifiedTransferStatus.QUEUED) {
        if (item.totalBytes > 0L) {
          LinearProgressIndicator(
            progress = { (item.progressPercent / 100f).coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(999.dp)),
            color = statusColor,
          )
        } else {
          LinearProgressIndicator(
            modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(999.dp)),
            color = statusColor,
          )
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text =
            if (item.totalBytes > 0L) {
              "${DeviceStats.formatBytes(item.bytesTransferred)} / ${DeviceStats.formatBytes(item.totalBytes)}"
            } else {
              DeviceStats.formatBytes(item.bytesTransferred)
            },
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        val rightLabel =
          when {
            item.status == UnifiedTransferStatus.ACTIVE && item.speedBytesPerSec > 0L -> {
              val etaTxt = UnifiedTransferCoordinator.formatEta(item.etaSeconds)
              if (etaTxt != "—") "${DeviceStats.formatRateBytes(item.speedBytesPerSec)} • ETA $etaTxt"
              else DeviceStats.formatRateBytes(item.speedBytesPerSec)
            }
            item.detailMessage.isNotBlank() -> item.detailMessage
            else -> item.status.name.lowercase().replaceFirstChar { it.uppercaseChar() }
          }
        Text(
          text = rightLabel,
          style = MaterialTheme.typography.labelSmall,
          color = statusColor,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }

      if (item.canPause || item.canResume || item.canRetry || item.canCancel) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.End,
        ) {
          if (item.canPause) {
            IconButton(onClick = onPause) {
              Icon(Icons.Outlined.Pause, contentDescription = "Pause ${item.title}")
            }
          }
          if (item.canResume) {
            IconButton(onClick = onResume) {
              Icon(Icons.Outlined.PlayArrow, contentDescription = "Resume ${item.title}", tint = MaterialTheme.colorScheme.primary)
            }
          }
          if (item.canRetry) {
            IconButton(onClick = onRetry) {
              Icon(Icons.Outlined.Refresh, contentDescription = "Retry ${item.title}")
            }
          }
          if (item.canCancel) {
            IconButton(onClick = onCancel) {
              Icon(Icons.Outlined.Close, contentDescription = "Cancel ${item.title}", tint = MaterialTheme.colorScheme.error)
            }
          }
        }
      }
    }
  }
}
