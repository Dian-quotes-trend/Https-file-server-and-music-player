package com.example.ui.hub

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.InsertDriveFile
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.RestoreFromTrash
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.DeviceStats
import com.example.R
import com.example.ServerPreferences
import com.example.lanfilebox.RecycleBinManager
import com.example.lanfilebox.RecycleBinOpResult
import com.example.lanfilebox.RecycleBinSupport
import com.example.lanfilebox.StorageVolumeInfo
import com.example.lanfilebox.TrashedItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RecycleBinSheet(
  volumes: List<StorageVolumeInfo>,
  activeVolume: StorageVolumeInfo?,
  onChanged: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val prefs = remember(context) { ServerPreferences(context) }

  var binEnabled by remember { mutableStateOf(prefs.isRecycleBinEnabled()) }
  var retentionDays by remember { mutableIntStateOf(prefs.getRecycleBinRetentionDays()) }
  var items by remember { mutableStateOf<List<TrashedItem>>(emptyList()) }
  var totalBytes by remember { mutableStateOf(0L) }
  var statusMsg by remember { mutableStateOf<String?>(null) }
  var isBusy by remember { mutableStateOf(false) }
  var confirmEmpty by remember { mutableStateOf(false) }
  var reloadNonce by remember { mutableIntStateOf(0) }

  val activeSupport = remember(activeVolume) { RecycleBinManager.canUseRecycleBin(activeVolume) }

  LaunchedEffect(volumes, reloadNonce) {
    val loaded =
      withContext(Dispatchers.IO) {
        RecycleBinManager.purgeExpired(volumes)
        val list = RecycleBinManager.listTrashItems(volumes)
        val bytes = list.sumOf { it.sizeBytes.coerceAtLeast(0L) }
        list to bytes
      }
    items = loaded.first
    totalBytes = loaded.second
  }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    Surface(
      modifier =
        Modifier.fillMaxWidth(0.95f)
          .clip(RoundedCornerShape(22.dp))
          .testTag("recycle_bin_dialog"),
      shape = RoundedCornerShape(22.dp),
      color = MaterialTheme.colorScheme.surface,
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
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
              imageVector = Icons.Outlined.RestoreFromTrash,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
            )
            Column {
              Text(
                text = stringResource(R.string.recycle_bin_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
              )
              Text(
                text = "${items.size} item(s) • ${DeviceStats.formatBytes(totalBytes)} in trash",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag("recycle_bin_usage_label"),
              )
            }
          }
          IconButton(
            onClick = onDismiss,
            modifier = Modifier.testTag("recycle_bin_close_button"),
          ) {
            Icon(
              imageVector = Icons.Outlined.Close,
              contentDescription = stringResource(R.string.action_close),
            )
          }
        }

        // Opt-in toggle
        Surface(
          shape = RoundedCornerShape(14.dp),
          color = MaterialTheme.colorScheme.surfaceContainerHigh,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                Text(
                  text = stringResource(R.string.recycle_bin_enable_label),
                  style = MaterialTheme.typography.bodyMedium,
                  fontWeight = FontWeight.SemiBold,
                )
                Text(
                  text = stringResource(R.string.recycle_bin_enable_desc),
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              Switch(
                checked = binEnabled,
                onCheckedChange = { checked ->
                  binEnabled = checked
                  prefs.setRecycleBinEnabled(checked)
                  statusMsg =
                    if (checked) "Recycle Bin enabled for supported drives."
                    else "Recycle Bin disabled; deletes will permanently remove files."
                },
                modifier = Modifier.testTag("recycle_bin_toggle"),
              )
            }

            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Text(
                text = "Auto-purge after",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ServerPreferences.VALID_RECYCLE_BIN_RETENTION_DAYS.forEach { days ->
                  FilterChip(
                    selected = retentionDays == days,
                    onClick = {
                      retentionDays = days
                      prefs.setRecycleBinRetentionDays(days)
                    },
                    label = { Text("${days}d") },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("recycle_bin_retention_$days"),
                  )
                }
              }
            }
          }
        }

        if (activeSupport is RecycleBinSupport.Unsupported) {
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.secondaryContainer,
            modifier = Modifier.fillMaxWidth().testTag("recycle_bin_limitation_banner"),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(10.dp),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalAlignment = Alignment.Top,
            ) {
              Icon(
                imageVector = Icons.Outlined.Info,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.size(18.dp),
              )
              Text(
                text = activeSupport.reason,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
              )
            }
          }
        }

        if (!statusMsg.isNullOrBlank()) {
          Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.primaryContainer,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text(
              text = statusMsg.orEmpty(),
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onPrimaryContainer,
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            )
          }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        if (items.isEmpty()) {
          Box(
            modifier = Modifier.fillMaxWidth().heightIn(min = 140.dp).padding(16.dp).testTag("recycle_bin_empty_state"),
            contentAlignment = Alignment.Center,
          ) {
            Column(
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Icon(
                imageVector = Icons.Outlined.DeleteOutline,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(32.dp),
              )
              Text(
                text = stringResource(R.string.recycle_bin_empty),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
              )
              Text(
                text = "Files deleted while Recycle Bin is enabled can be restored from here before they expire.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        } else {
          val nowMs = System.currentTimeMillis()
          LazyColumn(
            modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp).testTag("recycle_bin_list"),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            items(items, key = { it.id }) { item ->
              val msLeft = (item.expiresAtMs - nowMs).coerceAtLeast(0L)
              val daysLeft = ((msLeft + 86_400_000L - 1L) / 86_400_000L).toInt()
              Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth().testTag("recycle_bin_item_${item.id}"),
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth().padding(10.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  Icon(
                    imageVector =
                      if (item.isDirectory) Icons.Outlined.Folder
                      else Icons.AutoMirrored.Outlined.InsertDriveFile,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp),
                  )
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      text = item.name,
                      style = MaterialTheme.typography.bodyMedium,
                      fontWeight = FontWeight.SemiBold,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                      text = "${item.driveLabel}:${item.originalRelPath} • ${DeviceStats.formatBytes(item.sizeBytes)}",
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                      text = "Expires in $daysLeft day(s)",
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                  IconButton(
                    enabled = !isBusy,
                    onClick = {
                      isBusy = true
                      scope.launch {
                        val res = withContext(Dispatchers.IO) {
                          RecycleBinManager.restoreItem(item.id, volumes, renameOnConflict = true)
                        }
                        isBusy = false
                        when (res) {
                          is RecycleBinOpResult.Restored -> {
                            val suffix = if (res.renamedOnConflict) " (renamed to avoid conflict)" else ""
                            val msg = "Restored \"${item.name}\"$suffix."
                            statusMsg = msg
                            reloadNonce++
                            onChanged(msg)
                          }
                          is RecycleBinOpResult.Failure -> {
                            statusMsg = res.reason
                          }
                          else -> Unit
                        }
                      }
                    },
                    modifier = Modifier.testTag("recycle_bin_restore_${item.id}"),
                  ) {
                    Icon(
                      imageVector = Icons.Outlined.RestoreFromTrash,
                      contentDescription = "Restore ${item.name}",
                      tint = MaterialTheme.colorScheme.primary,
                    )
                  }
                  IconButton(
                    enabled = !isBusy,
                    onClick = {
                      isBusy = true
                      scope.launch {
                        val res = withContext(Dispatchers.IO) {
                          RecycleBinManager.permanentlyDeleteItem(item.id, volumes)
                        }
                        isBusy = false
                        when (res) {
                          is RecycleBinOpResult.Deleted -> {
                            statusMsg = "Permanently deleted \"${item.name}\"."
                            reloadNonce++
                          }
                          is RecycleBinOpResult.Failure -> {
                            statusMsg = res.reason
                          }
                          else -> Unit
                        }
                      }
                    },
                    modifier = Modifier.testTag("recycle_bin_delete_${item.id}"),
                  ) {
                    Icon(
                      imageVector = Icons.Outlined.DeleteForever,
                      contentDescription = "Permanently delete ${item.name}",
                      tint = MaterialTheme.colorScheme.error,
                    )
                  }
                }
              }
            }
          }
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          OutlinedButton(
            onClick = { confirmEmpty = true },
            enabled = !isBusy && items.isNotEmpty(),
            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("recycle_bin_empty_button"),
          ) {
            Icon(Icons.Outlined.DeleteSweep, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.recycle_bin_empty_action))
          }
          Button(
            onClick = onDismiss,
            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
          ) {
            Text(stringResource(R.string.action_close))
          }
        }
      }
    }
  }

  if (confirmEmpty) {
    AlertDialog(
      onDismissRequest = { confirmEmpty = false },
      title = { Text("Empty Recycle Bin?") },
      text = {
        Text(
          "Permanently delete all ${items.size} item(s) (${DeviceStats.formatBytes(totalBytes)}) from Recycle Bin? This cannot be undone."
        )
      },
      confirmButton = {
        Button(
          onClick = {
            confirmEmpty = false
            isBusy = true
            scope.launch {
              val res = withContext(Dispatchers.IO) { RecycleBinManager.emptyBin(volumes) }
              isBusy = false
              val msg =
                if (res.failedCount == 0) {
                  "Emptied ${res.removedCount} item(s) (${DeviceStats.formatBytes(res.freedBytes)})."
                } else {
                  "Emptied ${res.removedCount} item(s); ${res.failedCount} failed."
                }
              statusMsg = msg
              reloadNonce++
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
          modifier = Modifier.heightIn(min = 48.dp).testTag("recycle_bin_confirm_empty_button"),
        ) {
          Text("Empty Forever")
        }
      },
      dismissButton = {
        TextButton(
          onClick = { confirmEmpty = false },
          modifier = Modifier.heightIn(min = 48.dp),
        ) {
          Text(stringResource(R.string.action_cancel))
        }
      },
    )
  }
}
