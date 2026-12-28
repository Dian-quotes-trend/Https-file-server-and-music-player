package com.example.ui.hub

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.BatteryAlert
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Nightlight
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ConnectedClientEntry
import com.example.DeviceStats
import com.example.FsiScheduler
import com.example.QrCodeGenerator
import com.example.R
import com.example.ServerPreferences
import com.example.ServerRuntimeBus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun HubQrCodeDialog(
  url: String,
  isHttps: Boolean,
  copied: Boolean,
  onCopy: () -> Unit,
  onDismiss: () -> Unit,
) {
  val qrBitmap by
    produceState<Bitmap?>(initialValue = null, key1 = url) {
      value =
        withContext(Dispatchers.Default) {
          runCatching {
            QrCodeGenerator.renderBitmap(
              text = url,
              targetPixelSize = 640,
              quietZoneModules = QrCodeGenerator.DEFAULT_QUIET_ZONE_MODULES,
            )
          }.getOrNull()
        }
    }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    Surface(
      modifier =
        Modifier.fillMaxWidth(0.92f)
          .clip(RoundedCornerShape(22.dp))
          .testTag("hub_qr_dialog"),
      shape = RoundedCornerShape(22.dp),
      color = MaterialTheme.colorScheme.surface,
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
      Column(
        modifier =
          Modifier.fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(
              imageVector = Icons.Outlined.QrCode2,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
            )
            Text(
              text = "Scan to Connect",
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.onSurface,
            )
          }
          IconButton(
            onClick = onDismiss,
            modifier = Modifier.testTag("hub_qr_close_button"),
          ) {
            Icon(
              imageVector = Icons.Outlined.Close,
              contentDescription = stringResource(R.string.cd_hub_close),
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }

        // Pure-white quiet zone container ensures reliable camera scanning in dark mode.
        Surface(
          shape = RoundedCornerShape(16.dp),
          color = Color.White,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
          modifier =
            Modifier.fillMaxWidth(0.78f)
              .aspectRatio(1f)
              .testTag("hub_qr_image_container"),
        ) {
          Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(12.dp),
          ) {
            val bmp = qrBitmap
            if (bmp != null) {
              Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = "QR code for $url",
                contentScale = ContentScale.Fit,
                filterQuality = FilterQuality.None,
                modifier = Modifier.fillMaxWidth().aspectRatio(1f),
              )
            } else {
              CircularProgressIndicator(
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(32.dp),
              )
            }
          }
        }

        Text(
          text = url,
          style = MaterialTheme.typography.bodyMedium,
          fontFamily = FontFamily.Monospace,
          fontWeight = FontWeight.SemiBold,
          color = MaterialTheme.colorScheme.primary,
          textAlign = TextAlign.Center,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.testTag("hub_qr_url_text"),
        )

        if (isHttps) {
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.14f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.4f)),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(
                imageVector = Icons.Outlined.Security,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.tertiary,
                modifier = Modifier.size(18.dp),
              )
              Text(
                text = "HTTPS is active with a local certificate. Accept the browser trust warning on the client device to open files.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
              )
            }
          }
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          OutlinedButton(
            onClick = onDismiss,
            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
            shape = RoundedCornerShape(12.dp),
          ) {
            Text("Close")
          }
          Button(
            onClick = onCopy,
            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("hub_qr_copy_button"),
            shape = RoundedCornerShape(12.dp),
            colors =
              ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
              ),
          ) {
            Icon(
              imageVector = if (copied) Icons.Outlined.Check else Icons.Outlined.ContentCopy,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(if (copied) "Copied" else "Copy URL")
          }
        }
      }
    }
  }
}

@Composable
fun HubClientsHistoryDialog(
  activeConnections: Int,
  clients: List<ConnectedClientEntry>,
  blockedIps: Set<String> = emptySet(),
  onToggleBlockIp: (ip: String, shouldBlock: Boolean) -> Unit = { _, _ -> },
  onClearHistory: () -> Unit,
  onDismiss: () -> Unit,
) {
  val nowMs = System.currentTimeMillis()
  val lanClients = remember(clients) { clients.filter { !it.isLoopback } }
  val localClients = remember(clients) { clients.filter { it.isLoopback } }
  val historyIpSet = remember(clients) { clients.map { it.ip.lowercase() }.toSet() }
  val extraBlockedIps = remember(blockedIps, historyIpSet) {
    blockedIps.filterNot { it.lowercase() in historyIpSet }.sorted()
  }
  val activeLanCount =
    remember(lanClients, nowMs) {
      lanClients.count { it.isActiveAt(nowMs, ServerRuntimeBus.ACTIVE_CLIENT_WINDOW_MS) }
    }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    Surface(
      modifier =
        Modifier.fillMaxWidth(0.94f)
          .clip(RoundedCornerShape(22.dp))
          .testTag("hub_clients_dialog"),
      shape = RoundedCornerShape(22.dp),
      color = MaterialTheme.colorScheme.surface,
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
      Column(
        modifier = Modifier.fillMaxWidth().padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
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
              imageVector = Icons.Outlined.Devices,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
            )
            Column {
              Text(
                text = "Connected LAN Clients",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
              )
              Text(
                text = "$activeLanCount active (5m) • $activeConnections in-flight socket${if (activeConnections == 1) "" else "s"}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
          IconButton(
            onClick = onDismiss,
            modifier = Modifier.testTag("hub_clients_close_button"),
          ) {
            Icon(
              imageVector = Icons.Outlined.Close,
              contentDescription = stringResource(R.string.cd_hub_close),
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))

        if (clients.isEmpty() && extraBlockedIps.isEmpty()) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(
              imageVector = Icons.Outlined.Devices,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.size(36.dp),
            )
            Text(
              text = "No client requests recorded yet",
              style = MaterialTheme.typography.bodyMedium,
              fontWeight = FontWeight.SemiBold,
              color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
              text = "Devices that browse or download from your LAN URL will appear here.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              textAlign = TextAlign.Center,
            )
          }
        } else {
          LazyColumn(
            modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            if (lanClients.isNotEmpty()) {
              item {
                Text(
                  text = "EXTERNAL LAN DEVICES (${lanClients.size})",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              items(lanClients, key = { it.ip }) { entry ->
                val isBlocked = entry.ip.lowercase() in blockedIps
                ClientHistoryRow(
                  entry = entry,
                  nowMs = nowMs,
                  isBlocked = isBlocked,
                  onToggleBlock = { onToggleBlockIp(entry.ip, !isBlocked) },
                )
              }
            }
            if (extraBlockedIps.isNotEmpty()) {
              item {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                  text = "BLOCKED LAN IPS (${extraBlockedIps.size})",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.error,
                )
              }
              items(extraBlockedIps, key = { "blocked_$it" }) { blockedIp ->
                Surface(
                  modifier = Modifier.fillMaxWidth(),
                  shape = RoundedCornerShape(12.dp),
                  color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f),
                  border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.4f)),
                ) {
                  Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                  ) {
                    Text(
                      text = blockedIp,
                      style = MaterialTheme.typography.bodySmall,
                      fontFamily = FontFamily.Monospace,
                      fontWeight = FontWeight.SemiBold,
                      color = MaterialTheme.colorScheme.error,
                      modifier = Modifier.weight(1f),
                    )
                    OutlinedButton(
                      onClick = { onToggleBlockIp(blockedIp, false) },
                      modifier = Modifier.heightIn(min = 48.dp).testTag("hub_client_block_$blockedIp"),
                    ) {
                      Text(stringResource(R.string.action_unblock_ip))
                    }
                  }
                }
              }
            }
            if (localClients.isNotEmpty()) {
              item {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                  text = "LOCAL HUB / LOOPBACK (${localClients.size})",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              items(localClients, key = { "local_${it.ip}" }) { entry ->
                ClientHistoryRow(
                  entry = entry,
                  nowMs = nowMs,
                  isBlocked = false,
                  onToggleBlock = null,
                )
              }
            }
          }
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          OutlinedButton(
            onClick = onClearHistory,
            enabled = clients.isNotEmpty(),
            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("hub_clients_clear_button"),
            shape = RoundedCornerShape(12.dp),
          ) {
            Icon(
              imageVector = Icons.Outlined.DeleteOutline,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text("Clear History")
          }
          Button(
            onClick = onDismiss,
            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
            shape = RoundedCornerShape(12.dp),
          ) {
            Text("Done")
          }
        }
      }
    }
  }
}

@Composable
private fun ClientHistoryRow(
  entry: ConnectedClientEntry,
  nowMs: Long,
  isBlocked: Boolean = false,
  onToggleBlock: (() -> Unit)? = null,
) {
  val isActive = entry.isActiveAt(nowMs, ServerRuntimeBus.ACTIVE_CLIENT_WINDOW_MS)
  Surface(
    modifier = Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(12.dp),
    color =
      if (isBlocked) MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.28f)
      else MaterialTheme.colorScheme.surfaceContainerHigh,
    border =
      BorderStroke(
        width = 1.dp,
        color =
          when {
            isBlocked -> MaterialTheme.colorScheme.error.copy(alpha = 0.6f)
            isActive && !entry.isLoopback -> MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
            else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
          },
      ),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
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
          Box(
            modifier =
              Modifier.size(8.dp)
                .clip(CircleShape)
                .background(
                  when {
                    isBlocked -> MaterialTheme.colorScheme.error
                    entry.isLoopback -> MaterialTheme.colorScheme.onSurfaceVariant
                    isActive -> MaterialTheme.colorScheme.tertiary
                    else -> MaterialTheme.colorScheme.outline
                  }
                ),
          )
          Text(
            text = if (entry.isLoopback) "Local Hub (${entry.deviceLabel})" else entry.deviceLabel,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          if (isBlocked) {
            Surface(
              shape = RoundedCornerShape(6.dp),
              color = MaterialTheme.colorScheme.error,
            ) {
              Text(
                text = "BLOCKED",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onError,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
              )
            }
          }
        }
        Text(
          text = formatRelativeSeen(entry.lastSeenMs, nowMs),
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = entry.ip,
          style = MaterialTheme.typography.bodySmall,
          fontFamily = FontFamily.Monospace,
          color = if (isBlocked) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
        )
        Text(
          text = "${entry.requestCount} req • ${DeviceStats.formatBytes(entry.bytesServed)}",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text(
          text = entry.lastPath,
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f),
        )
        if (!entry.isLoopback && onToggleBlock != null) {
          Spacer(modifier = Modifier.width(8.dp))
          OutlinedButton(
            onClick = onToggleBlock,
            modifier = Modifier.heightIn(min = 48.dp).testTag("hub_client_block_${entry.ip}"),
          ) {
            Text(
              text = stringResource(if (isBlocked) R.string.action_unblock_ip else R.string.action_block_ip),
              color = if (isBlocked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
            )
          }
        }
      }
    }
  }
}

private fun formatRelativeSeen(lastSeenMs: Long, nowMs: Long): String {
  val diffSec = ((nowMs - lastSeenMs) / 1000L).coerceAtLeast(0L)
  return when {
    diffSec < 10L -> "Just now"
    diffSec < 60L -> "${diffSec}s ago"
    diffSec < 3600L -> "${diffSec / 60L}m ago"
    else -> "${diffSec / 3600L}h ago"
  }
}

@Composable
fun HubFsiRulesDialog(
  rules: FsiScheduler.FsiRules,
  pauseReason: FsiScheduler.PauseReason,
  onSaveQuietHours: (enabled: Boolean, startH: Int, startM: Int, endH: Int, endM: Int) -> Unit,
  onSaveBatteryPause: (enabled: Boolean, thresholdPercent: Int) -> Unit,
  onDismiss: () -> Unit,
) {
  var quietEnabled by remember(rules) { mutableStateOf(rules.quietHoursEnabled) }
  var startHour by remember(rules) { mutableIntStateOf(rules.quietStartHour) }
  var startMin by remember(rules) { mutableIntStateOf(rules.quietStartMinute) }
  var endHour by remember(rules) { mutableIntStateOf(rules.quietEndHour) }
  var endMin by remember(rules) { mutableIntStateOf(rules.quietEndMinute) }
  var batteryEnabled by remember(rules) { mutableStateOf(rules.batteryPauseEnabled) }
  var batteryThreshold by remember(rules) { mutableIntStateOf(rules.batteryPauseThresholdPercent) }

  val statusLabel =
    when (pauseReason) {
      FsiScheduler.PauseReason.NONE -> "Reminders Active"
      FsiScheduler.PauseReason.OFF -> "Reminders Off"
      FsiScheduler.PauseReason.QUIET_HOURS -> "Currently Paused: Quiet Hours"
      FsiScheduler.PauseReason.LOW_BATTERY -> "Currently Paused: Low Battery"
    }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    Surface(
      modifier =
        Modifier.fillMaxWidth(0.94f)
          .clip(RoundedCornerShape(22.dp))
          .testTag("hub_rules_dialog"),
      shape = RoundedCornerShape(22.dp),
      color = MaterialTheme.colorScheme.surface,
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
      Column(
        modifier =
          Modifier.fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "FSI Reminder Rules",
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
              text = statusLabel,
              style = MaterialTheme.typography.bodySmall,
              color =
                if (pauseReason == FsiScheduler.PauseReason.NONE) MaterialTheme.colorScheme.tertiary
                else MaterialTheme.colorScheme.secondary,
            )
          }
          IconButton(
            onClick = onDismiss,
            modifier = Modifier.testTag("hub_rules_close_button"),
          ) {
            Icon(
              imageVector = Icons.Outlined.Close,
              contentDescription = stringResource(R.string.cd_hub_close),
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }

        // Quiet Hours Card
        Surface(
          shape = RoundedCornerShape(14.dp),
          color = MaterialTheme.colorScheme.surfaceContainerHigh,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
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
                  imageVector = Icons.Outlined.Nightlight,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.primary,
                )
                Column {
                  Text(
                    text = "Quiet Hours",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                  )
                  Text(
                    text = "Supports overnight windows (e.g. 22:00 – 07:00)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }
              Switch(
                checked = quietEnabled,
                onCheckedChange = { quietEnabled = it },
                modifier = Modifier.testTag("hub_rules_quiet_switch"),
              )
            }

            if (quietEnabled) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                TimeStepperBox(
                  label = "Start",
                  hour = startHour,
                  minute = startMin,
                  onAdjust = { deltaMin ->
                    val total = (startHour * 60 + startMin + deltaMin + 1440) % 1440
                    startHour = total / 60
                    startMin = total % 60
                  },
                  modifier = Modifier.weight(1f),
                  minusTag = "hub_rules_start_minus",
                  plusTag = "hub_rules_start_plus",
                )
                TimeStepperBox(
                  label = "End",
                  hour = endHour,
                  minute = endMin,
                  onAdjust = { deltaMin ->
                    val total = (endHour * 60 + endMin + deltaMin + 1440) % 1440
                    endHour = total / 60
                    endMin = total % 60
                  },
                  modifier = Modifier.weight(1f),
                  minusTag = "hub_rules_end_minus",
                  plusTag = "hub_rules_end_plus",
                )
              }
            }
          }
        }

        // Low-Battery Pause Card
        Surface(
          shape = RoundedCornerShape(14.dp),
          color = MaterialTheme.colorScheme.surfaceContainerHigh,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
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
                  imageVector = Icons.Outlined.BatteryAlert,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.secondary,
                )
                Column {
                  Text(
                    text = "Low-Battery Pause",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                  )
                  Text(
                    text = "Pause wake-ups while unplugged below threshold",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }
              Switch(
                checked = batteryEnabled,
                onCheckedChange = { batteryEnabled = it },
                modifier = Modifier.testTag("hub_rules_battery_switch"),
              )
            }

            if (batteryEnabled) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                FsiScheduler.VALID_BATTERY_PAUSE_THRESHOLDS.forEach { pct ->
                  FilterChip(
                    selected = batteryThreshold == pct,
                    onClick = { batteryThreshold = pct },
                    label = { Text("$pct%") },
                    modifier =
                      Modifier.weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("hub_rules_battery_chip_$pct"),
                    colors =
                      FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.primary,
                      ),
                  )
                }
              }
            }
          }
        }

        Text(
          text = "Quiet hours and low-battery pause skip notifications without deleting your recurring schedule, so reminders resume automatically.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          OutlinedButton(
            onClick = onDismiss,
            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
            shape = RoundedCornerShape(12.dp),
          ) {
            Text("Cancel")
          }
          Button(
            onClick = {
              onSaveQuietHours(quietEnabled, startHour, startMin, endHour, endMin)
              onSaveBatteryPause(batteryEnabled, batteryThreshold)
              onDismiss()
            },
            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("hub_rules_save_button"),
            shape = RoundedCornerShape(12.dp),
            colors =
              ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
              ),
          ) {
            Text("Save Rules", fontWeight = FontWeight.Bold)
          }
        }
      }
    }
  }
}

@Composable
private fun TimeStepperBox(
  label: String,
  hour: Int,
  minute: Int,
  onAdjust: (deltaMinutes: Int) -> Unit,
  modifier: Modifier = Modifier,
  minusTag: String,
  plusTag: String,
) {
  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(12.dp),
    color = MaterialTheme.colorScheme.surface,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(8.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Text(
        text = FsiScheduler.formatClockTime(hour, minute),
        style = MaterialTheme.typography.titleMedium,
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary,
      )
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        IconButton(
          onClick = { onAdjust(-30) },
          modifier = Modifier.testTag(minusTag),
        ) {
          Icon(
            imageVector = Icons.Outlined.Remove,
            contentDescription = "Decrease $label time by 30 minutes",
            tint = MaterialTheme.colorScheme.onSurface,
          )
        }
        IconButton(
          onClick = { onAdjust(30) },
          modifier = Modifier.testTag(plusTag),
        ) {
          Icon(
            imageVector = Icons.Outlined.Add,
            contentDescription = "Increase $label time by 30 minutes",
            tint = MaterialTheme.colorScheme.onSurface,
          )
        }
      }
    }
  }
}

@Composable
fun HubPinPromptDialog(
  actionLabel: String,
  errorMessage: String?,
  canUseBiometric: Boolean = false,
  onUseBiometric: () -> Unit = {},
  onVerify: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  var pinInput by remember { mutableStateOf("") }
  var revealPin by remember { mutableStateOf(false) }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    Surface(
      modifier =
        Modifier.fillMaxWidth(0.9f)
          .clip(RoundedCornerShape(22.dp))
          .testTag("hub_pin_dialog"),
      shape = RoundedCornerShape(22.dp),
      color = MaterialTheme.colorScheme.surface,
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
      Column(
        modifier = Modifier.fillMaxWidth().padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f),
          ) {
            Icon(
              imageVector = Icons.Outlined.Lock,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
            )
            Column {
              Text(
                text = "PIN Verification Required",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
              )
              Text(
                text = "Enter your PIN to continue: $actionLabel",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
          IconButton(
            onClick = onDismiss,
            modifier = Modifier.testTag("hub_pin_close_button"),
          ) {
            Icon(
              imageVector = Icons.Outlined.Close,
              contentDescription = stringResource(R.string.cd_hub_close),
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }

        OutlinedTextField(
          value = pinInput,
          onValueChange = { raw ->
            pinInput = raw.filter { it.isDigit() || it.isLetter() }.take(ServerPreferences.MAX_PIN_LEN)
          },
          label = { Text("PIN (${ServerPreferences.MIN_PIN_LEN}–${ServerPreferences.MAX_PIN_LEN} chars)") },
          singleLine = true,
          visualTransformation = if (revealPin) VisualTransformation.None else PasswordVisualTransformation(),
          keyboardOptions =
            KeyboardOptions(
              keyboardType = KeyboardType.NumberPassword,
              imeAction = ImeAction.Done,
            ),
          keyboardActions =
            KeyboardActions(
              onDone = {
                if (pinInput.isNotBlank()) {
                  onVerify(pinInput)
                }
              }
            ),
          trailingIcon = {
            IconButton(
              onClick = { revealPin = !revealPin },
              modifier = Modifier.testTag("hub_pin_visibility_toggle"),
            ) {
              Icon(
                imageVector = if (revealPin) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                contentDescription = if (revealPin) "Hide PIN" else "Show PIN",
              )
            }
          },
          isError = !errorMessage.isNullOrBlank(),
          modifier = Modifier.fillMaxWidth().testTag("hub_pin_input"),
        )

        if (!errorMessage.isNullOrBlank()) {
          Text(
            text = errorMessage,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.testTag("hub_pin_error_text"),
          )
        }

        if (canUseBiometric) {
          OutlinedButton(
            onClick = onUseBiometric,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("hub_pin_biometric_button"),
            shape = RoundedCornerShape(12.dp),
          ) {
            Icon(
              imageVector = Icons.Outlined.Fingerprint,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(stringResource(R.string.action_unlock_biometric))
          }
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          OutlinedButton(
            onClick = onDismiss,
            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("hub_pin_cancel_button"),
            shape = RoundedCornerShape(12.dp),
          ) {
            Text("Cancel")
          }
          Button(
            onClick = { onVerify(pinInput) },
            enabled = pinInput.isNotBlank(),
            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("hub_pin_submit_button"),
            shape = RoundedCornerShape(12.dp),
            colors =
              ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
              ),
          ) {
            Text("Verify PIN", fontWeight = FontWeight.Bold)
          }
        }
      }
    }
  }
}
