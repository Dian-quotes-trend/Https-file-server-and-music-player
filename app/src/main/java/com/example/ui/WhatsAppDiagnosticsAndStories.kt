package com.example.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.lanfilebox.whatsapp.WaStatusGroup
import com.example.lanfilebox.whatsapp.WaStatusItem
import com.example.lanfilebox.whatsapp.WhatsAppBridgeState
import com.example.lanfilebox.whatsapp.WhatsAppViewModel
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun WhatsAppLiveDiagnosticsCard(
  bridge: WhatsAppBridgeState,
  onForceSync: () -> Unit,
  onReconnectStream: () -> Unit,
  onRecoverEngine: () -> Unit,
  onBuildCopyText: () -> String,
  onCopied: () -> Unit,
) {
  val context = LocalContext.current
  var expanded by rememberSaveable { mutableStateOf(false) }

  OutlinedCard(
    shape = RoundedCornerShape(18.dp),
    colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier.fillMaxWidth().testTag("wa_live_diag_card"),
  ) {
    Column(modifier = Modifier.fillMaxWidth()) {
      Row(
        modifier =
          Modifier.fillMaxWidth()
            .clickable { expanded = !expanded }
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .heightIn(min = 48.dp)
            .testTag("wa_live_diag_toggle"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Text("Live Sync Diagnostics", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
          Text(
            text =
              "Stream: ${if (bridge.sseConnected) "live" else "offline"} · Upserts: ${bridge.syncUpsertsSeen} · Statuses: ${bridge.syncStatusesStored}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        Surface(
          shape = RoundedCornerShape(8.dp),
          color =
            if (bridge.sseConnected) MaterialTheme.colorScheme.primaryContainer
            else MaterialTheme.colorScheme.errorContainer,
        ) {
          Text(
            text = if (bridge.sseConnected) "LIVE" else "STALLED",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color =
              if (bridge.sseConnected) MaterialTheme.colorScheme.onPrimaryContainer
              else MaterialTheme.colorScheme.onErrorContainer,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
          )
        }
        Icon(
          imageVector = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
          contentDescription = if (expanded) "Collapse diagnostics" else "Expand diagnostics",
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }

      AnimatedVisibility(visible = expanded) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
          val probe by com.example.lanfilebox.whatsapp.WhatsAppApiClient.probeState.collectAsState()
          DiagMetricRow("Connection / Phase", "${bridge.connectionState} / ${bridge.lastPhase.ifBlank { "idle" }}")
          DiagMetricRow("SSE Reconnects / Seq", "${bridge.sseReconnectCount} (${bridge.sseOldestSeq}..${bridge.sseLatestSeq})")
          DiagMetricRow("Last SSE Ping / Event", "${formatDiagAge(bridge.sseLastPingMs)} / ${formatDiagAge(bridge.sseLastEventMs)}")
          DiagMetricRow("WS Frame / Baileys Ev", "${formatDiagAge(bridge.lastWsFrameAtMs)} (${bridge.wsFramesSeen}) / ${formatDiagAge(bridge.lastBaileysEventAtMs)} (${bridge.baileysEventsSeen})")
          DiagMetricRow("Upserts / Batches", "${bridge.syncUpsertsSeen} / ${bridge.upsertBatchesSeen}→${bridge.upsertBatchesProcessed}")
          DiagMetricRow("Stored / Emitted / Skip", "${bridge.syncMessagesStored} / ${bridge.messagesEmitted} / ${bridge.syncMessagesSkipped}")
          DiagMetricRow("Queue / Lag / Dur", "${bridge.pendingUpsertBatches}b (${bridge.pendingUpsertMessages}m) · ${bridge.lastUpsertQueueLagMs}ms · ${bridge.lastUpsertBatchDurationMs}ms")
          DiagMetricRow("Stubs / Append / Hist", "${bridge.syncStubEventsSeen} / ${bridge.syncAppendDropped} / ${bridge.historySyncCount}")
          if (bridge.receivedPendingNotifications != null) {
            DiagMetricRow("Pending Notifications", "${bridge.receivedPendingNotifications}")
          }
          if (bridge.syncLastMessageSkipReason.isNotBlank()) {
            DiagMetricRow("Last Msg Skip", bridge.syncLastMessageSkipReason)
          }
          DiagMetricRow("Statuses Seen / Stored / Skipped", "${bridge.syncStatusesSeen} / ${bridge.syncStatusesStored} / ${bridge.syncStatusesSkipped}")
          if (bridge.syncLastStatusSkipReason.isNotBlank()) {
            DiagMetricRow("Last Status Skip", bridge.syncLastStatusSkipReason)
          }
          if (probe.active || probe.lastSuccessfulStage != "none") {
            Surface(
              shape = RoundedCornerShape(10.dp),
              color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
              modifier = Modifier.fillMaxWidth().testTag("wa_receive_probe_status"),
            ) {
              Column(
                modifier = Modifier.padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
              ) {
                Text(
                  text = if (probe.active) "Receive Probe Active — send a message from another device" else "Last Receive Probe",
                  style = MaterialTheme.typography.labelSmall,
                  fontWeight = FontWeight.Bold,
                  color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
                Text(
                  text = "Upsert:${if (probe.observedUpsert) "OK" else "–"} → Store:${if (probe.observedStore) "OK" else "–"} → Emit:${if (probe.observedNodeEmit) "OK" else "–"} → SSE:${if (probe.observedAndroidSse) "OK" else "–"} → UI:${if (probe.observedNativeUi) "OK" else "–"} (last: ${probe.lastSuccessfulStage})",
                  style = MaterialTheme.typography.labelSmall,
                  fontFamily = FontFamily.Monospace,
                  color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
                if (probe.warning.isNotBlank()) {
                  Text(
                    text = probe.warning,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                  )
                }
              }
            }
          }
          if (bridge.lastError.isNotBlank()) {
            Surface(
              shape = RoundedCornerShape(10.dp),
              color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Text(
                text = bridge.lastError,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.padding(10.dp),
              )
            }
          }

          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
              onClick = {
                if (probe.active) {
                  com.example.lanfilebox.whatsapp.WhatsAppApiClient.stopReceivePathProbe()
                } else {
                  com.example.lanfilebox.whatsapp.WhatsAppApiClient.startReceivePathProbe()
                }
              },
              modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("wa_diag_probe_btn"),
            ) {
              Text(if (probe.active) "Stop Probe" else "Test Receive")
            }
            OutlinedButton(
              onClick = onForceSync,
              modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("wa_diag_force_sync_btn"),
            ) {
              Icon(Icons.Outlined.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(4.dp))
              Text("Force Sync")
            }
          }
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
              onClick = onReconnectStream,
              modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("wa_diag_reconnect_sse_btn"),
            ) {
              Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(4.dp))
              Text("Reconnect")
            }
            OutlinedButton(
              onClick = onRecoverEngine,
              modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("wa_diag_recover_btn"),
            ) {
              Text("Recover Engine")
            }
          }
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
              onClick = {
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                cm?.setPrimaryClip(ClipData.newPlainText("WhatsApp Diagnostics", onBuildCopyText()))
                onCopied()
              },
              modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("wa_diag_copy_btn"),
            ) {
              Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(4.dp))
              Text("Copy Log")
            }
          }
        }
      }
    }
  }
}

@Composable
private fun DiagMetricRow(label: String, value: String) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.Top,
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.weight(0.52f),
    )
    Text(
      text = value,
      style = MaterialTheme.typography.labelSmall,
      fontFamily = FontFamily.Monospace,
      fontWeight = FontWeight.Medium,
      color = MaterialTheme.colorScheme.onSurface,
      modifier = Modifier.weight(0.48f),
    )
  }
}

private fun formatDiagAge(timestampMs: Long): String {
  if (timestampMs <= 0L) return "never"
  val sec = ((System.currentTimeMillis() - timestampMs) / 1000L).coerceAtLeast(0L)
  return when {
    sec < 60L -> "${sec}s ago"
    sec < 3600L -> "${sec / 60L}m ago"
    else -> "${sec / 3600L}h ago"
  }
}

@Composable
fun WhatsAppStoryGroupCard(
  group: WaStatusGroup,
  viewedIds: Set<String>,
  viewModel: WhatsAppViewModel,
) {
  var expanded by rememberSaveable(group.groupKey) { mutableStateOf(false) }
  var activeIndex by rememberSaveable(group.groupKey) { mutableIntStateOf(0) }
  val safeIndex = activeIndex.coerceIn(0, (group.items.size - 1).coerceAtLeast(0))
  val current = group.items.getOrNull(safeIndex)

  val ringColor =
    when {
      group.isMine -> MaterialTheme.colorScheme.outlineVariant
      group.hasUnviewed -> MaterialTheme.colorScheme.primary
      else -> MaterialTheme.colorScheme.outlineVariant
    }

  OutlinedCard(
    shape = RoundedCornerShape(16.dp),
    colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface),
    border =
      BorderStroke(
        width = if (group.hasUnviewed) 1.5.dp else 1.dp,
        color = if (group.hasUnviewed) MaterialTheme.colorScheme.primary.copy(alpha = 0.65f) else MaterialTheme.colorScheme.outlineVariant,
      ),
    modifier = Modifier.fillMaxWidth().testTag("wa_story_group_${group.groupKey}"),
  ) {
    Column(modifier = Modifier.fillMaxWidth()) {
      Row(
        modifier =
          Modifier.fillMaxWidth()
            .clickable {
              expanded = !expanded
              if (expanded) {
                val firstUnviewed = group.items.indexOfFirst { it.id !in viewedIds }
                if (firstUnviewed >= 0) activeIndex = firstUnviewed
              }
            }
            .padding(12.dp)
            .heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Box(
          modifier =
            Modifier.size(48.dp)
              .clip(CircleShape)
              .border(2.5.dp, ringColor, CircleShape)
              .padding(3.dp),
          contentAlignment = Alignment.Center,
        ) {
          WaAvatar(name = if (group.isMine) "Me" else group.displayName, size = 38.dp)
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(group.displayName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            Text(
              formatWaTimestamp(group.latestTimestamp),
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          val subtitle =
            buildString {
              append("${group.totalCount} update${if (group.totalCount == 1) "" else "s"}")
              if (!group.isMine && group.unviewedCount > 0) append(" · ${group.unviewedCount} new")
              if (!group.isMine && group.phone.isNotBlank() && !group.displayName.contains(group.phone)) {
                append(" · +${group.phone}")
              }
            }
          Text(
            subtitle,
            style = MaterialTheme.typography.labelSmall,
            color = if (group.hasUnviewed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        if (!group.isMine && group.unviewedCount > 0) {
          Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primary) {
            Text(
              text = "${group.unviewedCount}",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onPrimary,
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            )
          }
        }
        Icon(
          imageVector = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
          contentDescription = if (expanded) "Collapse updates" else "Open updates",
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }

      AnimatedVisibility(visible = expanded && current != null) {
        if (current != null) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            if (group.items.size > 1) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
              ) {
                group.items.forEachIndexed { idx, item ->
                  val barColor =
                    when {
                      idx == safeIndex -> MaterialTheme.colorScheme.primary
                      idx < safeIndex || item.id in viewedIds -> MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                      else -> MaterialTheme.colorScheme.outlineVariant
                    }
                  Box(
                    modifier =
                      Modifier.weight(1f)
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(barColor),
                  )
                }
              }
            }

            StoryUpdateBody(
              status = current,
              isViewed = current.fromMe || current.id in viewedIds,
              viewModel = viewModel,
            )

            if (group.items.size > 1) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                OutlinedButton(
                  onClick = { activeIndex = (safeIndex - 1).coerceAtLeast(0) },
                  enabled = safeIndex > 0,
                  modifier = Modifier.heightIn(min = 48.dp),
                ) {
                  Icon(Icons.Outlined.ChevronLeft, contentDescription = "Previous update", modifier = Modifier.size(18.dp))
                  Text("Prev")
                }
                Text(
                  "${safeIndex + 1} / ${group.items.size}",
                  style = MaterialTheme.typography.labelMedium,
                  fontFamily = FontFamily.Monospace,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedButton(
                  onClick = { activeIndex = (safeIndex + 1).coerceAtMost(group.items.size - 1) },
                  enabled = safeIndex < group.items.size - 1,
                  modifier = Modifier.heightIn(min = 48.dp),
                ) {
                  Text("Next")
                  Icon(Icons.Outlined.ChevronRight, contentDescription = "Next update", modifier = Modifier.size(18.dp))
                }
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun StoryUpdateBody(
  status: WaStatusItem,
  isViewed: Boolean,
  viewModel: WhatsAppViewModel,
) {
  val relMedia = status.mediaPath ?: status.mediaUrl
  val statusLabel =
    when {
      status.text.isNotBlank() -> status.text
      status.type == "image" -> "Photo status"
      status.type == "video" -> "Video status"
      status.type == "gif" -> "GIF status"
      status.type == "audio" || status.type == "voice" -> "Audio status"
      status.type == "sticker" -> "Sticker status"
      status.type == "document" -> status.fileName ?: "Document status"
      status.type == "video_note" -> "Video note status"
      else -> status.type.replaceFirstChar { it.uppercase() }
    }
  val sizeLabel =
    if (status.mediaSizeBytes >= 1_048_576L) {
      String.format(Locale.US, "%.1f MB", status.mediaSizeBytes / 1_048_576.0)
    } else if (status.mediaSizeBytes > 0L) {
      "${(status.mediaSizeBytes / 1024L).coerceAtLeast(1L)} KB"
    } else {
      ""
    }
  var previewBmp by remember(relMedia) { mutableStateOf<ImageBitmap?>(null) }
  if (!relMedia.isNullOrBlank() && (status.type == "image" || status.type == "sticker")) {
    LaunchedEffect(relMedia) {
      val file = viewModel.fetchCachedMediaFile(relMedia)
      if (file != null) {
        previewBmp =
          withContext(Dispatchers.IO) {
            runCatching { BitmapFactory.decodeFile(file.absolutePath)?.asImageBitmap() }.getOrNull()
          }
      }
    }
  }

  Column(
    modifier = Modifier.fillMaxWidth().testTag("wa_status_card_${status.id}"),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Text(
        formatWaTimestamp(status.timestamp),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      if (status.fromMe) {
        IconButton(
          onClick = { viewModel.deleteOwnStatus(status.id) },
          modifier = Modifier.testTag("wa_status_delete_${status.id}"),
        ) {
          Icon(Icons.Outlined.Delete, contentDescription = "Delete status", tint = MaterialTheme.colorScheme.error)
        }
      } else if (isViewed) {
        Text("Viewed", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
      }
    }

    if (previewBmp != null) {
      Image(
        bitmap = previewBmp!!,
        contentDescription = "Status media from ${status.posterName}",
        contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxWidth().height(190.dp).clip(RoundedCornerShape(10.dp)),
      )
    }

    if (status.hasMediaType) {
      val metaText = buildString {
        append(status.type.replace('_', ' ').uppercase())
        if (sizeLabel.isNotBlank()) append(" · $sizeLabel")
        if (!relMedia.isNullOrBlank()) append(" · Saved")
      }
      Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.surfaceContainerHighest) {
        Text(
          metaText,
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        )
      }
    }

    Text(statusLabel, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
      if (status.hasMediaType && relMedia.isNullOrBlank()) {
        OutlinedButton(
          onClick = { viewModel.downloadStatusMedia(status) },
          enabled = !status.isDownloadingMedia,
          modifier = Modifier.heightIn(min = 48.dp).testTag("wa_status_download_${status.id}"),
        ) {
          if (status.isDownloadingMedia) {
            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
            Spacer(Modifier.width(6.dp))
            Text("Downloading…")
          } else {
            Icon(Icons.Outlined.Download, contentDescription = "Download status media", modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("Download Media")
          }
        }
      } else if (!relMedia.isNullOrBlank()) {
        OutlinedButton(
          onClick = {
            viewModel.saveMediaToDownloads(relMedia, status.fileName ?: "status_${status.id}", status.mimetype)
          },
          modifier = Modifier.heightIn(min = 48.dp).testTag("wa_status_save_${status.id}"),
        ) {
          Icon(Icons.Outlined.Download, contentDescription = "Save status media to Downloads", modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(6.dp))
          Text("Save")
        }
      }
      if (!status.fromMe) {
        OutlinedButton(
          onClick = { viewModel.markStatusViewed(status) },
          modifier = Modifier.heightIn(min = 48.dp).testTag("wa_status_view_${status.id}"),
        ) {
          Icon(Icons.Outlined.Visibility, contentDescription = "Mark status viewed", modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(6.dp))
          Text(if (isViewed) "Viewed" else "Mark Viewed")
        }
      }
    }
  }
}
