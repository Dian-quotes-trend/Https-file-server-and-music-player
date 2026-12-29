package com.example.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.lanfilebox.AppBackupManager
import com.example.lanfilebox.BackupHistoryManager
import com.example.lanfilebox.BackupInspectOutcome
import com.example.lanfilebox.BackupOptions
import com.example.lanfilebox.BackupOutcome
import com.example.lanfilebox.BackupPreview
import com.example.lanfilebox.BackupSnapshotEntry
import com.example.lanfilebox.BackupSnapshotOutcome
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private sealed class PendingBackupAuthAction {
  data class ExportToUri(val uri: Uri) : PendingBackupAuthAction()
  data object CreateLocalSnapshot : PendingBackupAuthAction()
  data class VerifyFileUri(val uri: Uri) : PendingBackupAuthAction()
  data class VerifySnapshot(val snapshot: BackupSnapshotEntry) : PendingBackupAuthAction()
  data class PrepareSnapshotRestore(val snapshot: BackupSnapshotEntry) : PendingBackupAuthAction()
}

private data class VerifiedRestoreTarget(
  val title: String,
  val preview: BackupPreview,
  val password: String,
  val uri: Uri? = null,
  val snapshotId: String? = null,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BackupRestoreCard(
  onBeforeWhatsAppRestore: () -> Unit,
  onRestoreComplete: (BackupOutcome.Success) -> Unit,
  onToast: (String) -> Unit,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val historyState by BackupHistoryManager.state.collectAsStateWithLifecycle()

  LaunchedEffect(Unit) {
    withContext(Dispatchers.IO) {
      BackupHistoryManager.init(context)
    }
  }

  var includeSettings by remember { mutableStateOf(true) }
  var includeWhatsAppAuth by remember { mutableStateOf(true) }
  var includeWhatsAppStore by remember { mutableStateOf(true) }
  var busy by remember { mutableStateOf(false) }
  var statusBanner by remember { mutableStateOf<Pair<Boolean, String>?>(null) }

  var pendingAction by remember { mutableStateOf<PendingBackupAuthAction?>(null) }
  var pendingSnapshotExportId by remember { mutableStateOf<String?>(null) }
  var verifiedRestoreTarget by remember { mutableStateOf<VerifiedRestoreTarget?>(null) }
  var deletingSnapshot by remember { mutableStateOf<BackupSnapshotEntry?>(null) }

  val exportLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.CreateDocument(AppBackupManager.DEFAULT_MIME_TYPE),
    ) { uri ->
      if (uri != null) {
        val snapId = pendingSnapshotExportId
        if (snapId != null) {
          pendingSnapshotExportId = null
          busy = true
          scope.launch {
            val (ok, msg) = withContext(Dispatchers.IO) {
              BackupHistoryManager.exportSnapshotToUri(context, snapId, uri)
            }
            busy = false
            statusBanner = ok to msg
            onToast(msg)
          }
        } else {
          pendingAction = PendingBackupAuthAction.ExportToUri(uri)
        }
      } else {
        pendingSnapshotExportId = null
      }
    }

  val importLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
      if (uri != null) {
        pendingAction = PendingBackupAuthAction.VerifyFileUri(uri)
      }
    }

  val hasSelection = includeSettings || includeWhatsAppAuth || includeWhatsAppStore
  val dateFmt = remember { SimpleDateFormat("MMM d, HH:mm", Locale.US) }

  OutlinedCard(
    shape = RoundedCornerShape(20.dp),
    colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier.fillMaxWidth().testTag("backup_restore_card"),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(18.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Icon(
          imageVector = Icons.Outlined.Lock,
          contentDescription = "Encrypted backup",
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(22.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "Encrypted Backup & Recovery",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
          )
          Text(
            text = "Save versioned AES-256-GCM snapshots, verify integrity before restoring, or export encrypted archives off-device.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

      BackupCheckboxRow(
        label = "App settings & LAN PIN",
        checked = includeSettings,
        enabled = !busy,
        tag = "backup_opt_settings",
        onCheckedChange = { includeSettings = it },
      )
      BackupCheckboxRow(
        label = "WhatsApp session (creds & keys)",
        checked = includeWhatsAppAuth,
        enabled = !busy,
        tag = "backup_opt_wa_auth",
        onCheckedChange = { includeWhatsAppAuth = it },
      )
      BackupCheckboxRow(
        label = "Saved WhatsApp messages & contacts",
        checked = includeWhatsAppStore,
        enabled = !busy,
        tag = "backup_opt_wa_store",
        onCheckedChange = { includeWhatsAppStore = it },
      )

      statusBanner?.let { (isOk, msg) ->
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = if (isOk) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
          else MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f),
          modifier = Modifier.fillMaxWidth().testTag("backup_status_banner"),
        ) {
          Text(
            text = msg,
            style = MaterialTheme.typography.bodySmall,
            color = if (isOk) MaterialTheme.colorScheme.onSurface
            else MaterialTheme.colorScheme.onErrorContainer,
            modifier = Modifier.padding(12.dp),
          )
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Button(
          onClick = { pendingAction = PendingBackupAuthAction.CreateLocalSnapshot },
          enabled = !busy && hasSelection,
          modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("backup_save_snapshot_btn"),
        ) {
          if (busy) {
            CircularProgressIndicator(
              modifier = Modifier.size(16.dp),
              strokeWidth = 2.dp,
              color = MaterialTheme.colorScheme.onPrimary,
            )
          } else {
            Icon(Icons.Outlined.Save, contentDescription = "Save snapshot", modifier = Modifier.size(18.dp))
          }
          Spacer(Modifier.width(6.dp))
          Text("Snapshot")
        }

        OutlinedButton(
          onClick = {
            pendingSnapshotExportId = null
            exportLauncher.launch(AppBackupManager.suggestedBackupFileName())
          },
          enabled = !busy && hasSelection,
          modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("backup_export_btn"),
        ) {
          Icon(Icons.Outlined.Upload, contentDescription = "Export backup", modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(6.dp))
          Text("Export")
        }
      }

      OutlinedButton(
        onClick = { importLauncher.launch(arrayOf("*/*")) },
        enabled = !busy,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("backup_import_btn"),
      ) {
        Icon(Icons.Outlined.Download, contentDescription = "Verify and restore backup", modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text("Restore from Encrypted File…")
      }

      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(
          imageVector = Icons.Outlined.History,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(18.dp),
        )
        Text(
          text =
            "Snapshot History (${historyState.snapshots.size}/${historyState.maxSnapshots} • ${
              AppBackupManager.formatByteSize(historyState.totalBytesUsed)
            } / ${historyState.maxStorageMb} MB)",
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.SemiBold,
        )
      }

      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        BackupHistoryManager.ALLOWED_MAX_SNAPSHOTS.forEach { countCap ->
          FilterChip(
            selected = historyState.maxSnapshots == countCap,
            onClick = {
              scope.launch(Dispatchers.IO) {
                BackupHistoryManager.updateRetentionConfig(context, countCap, historyState.maxStorageMb)
              }
            },
            label = { Text("Keep $countCap") },
            modifier = Modifier.heightIn(min = 48.dp).testTag("backup_keep_count_$countCap"),
          )
        }
        BackupHistoryManager.ALLOWED_MAX_STORAGE_MB.forEach { mbCap ->
          FilterChip(
            selected = historyState.maxStorageMb == mbCap,
            onClick = {
              scope.launch(Dispatchers.IO) {
                BackupHistoryManager.updateRetentionConfig(context, historyState.maxSnapshots, mbCap)
              }
            },
            label = { Text("${mbCap}MB cap") },
            modifier = Modifier.heightIn(min = 48.dp).testTag("backup_cap_mb_$mbCap"),
          )
        }
      }

      if (historyState.snapshots.isEmpty()) {
        Text(
          text = "No local snapshots yet. Tap Snapshot to keep an encrypted recovery checkpoint here.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.testTag("backup_history_empty"),
        )
      } else {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          historyState.snapshots.forEach { snap ->
            SnapshotHistoryItem(
              snap = snap,
              dateFmt = dateFmt,
              busy = busy,
              onVerify = { pendingAction = PendingBackupAuthAction.VerifySnapshot(snap) },
              onRestore = { pendingAction = PendingBackupAuthAction.PrepareSnapshotRestore(snap) },
              onExport = {
                pendingSnapshotExportId = snap.id
                exportLauncher.launch(snap.fileName)
              },
              onDelete = { deletingSnapshot = snap },
            )
          }
        }
      }
    }
  }

  pendingAction?.let { action ->
    val isCreate = action is PendingBackupAuthAction.ExportToUri || action is PendingBackupAuthAction.CreateLocalSnapshot
    BackupPasswordDialog(
      title =
        when (action) {
          is PendingBackupAuthAction.ExportToUri -> "Encrypt Backup"
          is PendingBackupAuthAction.CreateLocalSnapshot -> "Save Encrypted Snapshot"
          is PendingBackupAuthAction.VerifyFileUri -> "Verify & Preview Backup"
          is PendingBackupAuthAction.VerifySnapshot -> "Verify Snapshot Integrity"
          is PendingBackupAuthAction.PrepareSnapshotRestore -> "Preview Snapshot Restore"
        },
      subtitle =
        when {
          isCreate -> "Choose a password (at least ${AppBackupManager.MIN_PASSWORD_LENGTH} characters) to encrypt with AES-256-GCM."
          action is PendingBackupAuthAction.VerifySnapshot -> "Enter the snapshot password to verify archive integrity and metadata."
          else -> "Enter the backup password to verify integrity and preview affected categories before restoring."
        },
      confirmLabel = if (isCreate) "Encrypt & Save" else "Verify",
      requireConfirmation = isCreate,
      onDismiss = { pendingAction = null },
      onConfirm = { password ->
        pendingAction = null
        busy = true
        statusBanner = null
        val opts = BackupOptions(
          includeSettings = includeSettings,
          includeWhatsAppAuth = includeWhatsAppAuth,
          includeWhatsAppStore = includeWhatsAppStore,
        )
        scope.launch {
          when (action) {
            is PendingBackupAuthAction.ExportToUri -> {
              val res = withContext(Dispatchers.IO) {
                AppBackupManager.exportToUri(context, action.uri, password, opts)
              }
              busy = false
              when (res) {
                is BackupOutcome.Success -> {
                  statusBanner = true to res.message
                  onToast(res.message)
                }
                is BackupOutcome.Error -> {
                  statusBanner = false to res.message
                  onToast(res.message)
                }
              }
            }
            is PendingBackupAuthAction.CreateLocalSnapshot -> {
              val res = withContext(Dispatchers.IO) {
                BackupHistoryManager.createSnapshot(context, password, opts)
              }
              busy = false
              when (res) {
                is BackupSnapshotOutcome.Success -> {
                  statusBanner = true to res.message
                  onToast(res.message)
                }
                is BackupSnapshotOutcome.Error -> {
                  statusBanner = false to res.message
                  onToast(res.message)
                }
              }
            }
            is PendingBackupAuthAction.VerifyFileUri -> {
              val res = withContext(Dispatchers.IO) {
                AppBackupManager.inspectUri(context, action.uri, password)
              }
              busy = false
              when (res) {
                is BackupInspectOutcome.Success -> {
                  verifiedRestoreTarget = VerifiedRestoreTarget(
                    title = "Selected backup file",
                    preview = res.preview,
                    password = password,
                    uri = action.uri,
                  )
                }
                is BackupInspectOutcome.Error -> {
                  statusBanner = false to res.message
                  onToast(res.message)
                }
              }
            }
            is PendingBackupAuthAction.VerifySnapshot -> {
              val res = withContext(Dispatchers.IO) {
                BackupHistoryManager.verifySnapshot(context, action.snapshot.id, password)
              }
              busy = false
              when (res) {
                is BackupInspectOutcome.Success -> {
                  statusBanner = true to "${action.snapshot.label}: ${res.message}"
                  onToast(res.message)
                }
                is BackupInspectOutcome.Error -> {
                  statusBanner = false to res.message
                  onToast(res.message)
                }
              }
            }
            is PendingBackupAuthAction.PrepareSnapshotRestore -> {
              val res = withContext(Dispatchers.IO) {
                BackupHistoryManager.verifySnapshot(context, action.snapshot.id, password)
              }
              busy = false
              when (res) {
                is BackupInspectOutcome.Success -> {
                  verifiedRestoreTarget = VerifiedRestoreTarget(
                    title = action.snapshot.label,
                    preview = res.preview,
                    password = password,
                    snapshotId = action.snapshot.id,
                  )
                }
                is BackupInspectOutcome.Error -> {
                  statusBanner = false to res.message
                  onToast(res.message)
                }
              }
            }
          }
        }
      },
    )
  }

  verifiedRestoreTarget?.let { target ->
    BackupRestorePreviewDialog(
      sourceTitle = target.title,
      preview = target.preview,
      onDismiss = { verifiedRestoreTarget = null },
      onConfirmRestore = { saveSafety ->
        verifiedRestoreTarget = null
        busy = true
        statusBanner = null
        scope.launch {
          val outcome = withContext(Dispatchers.IO) {
            when {
              target.snapshotId != null -> BackupHistoryManager.restoreSnapshot(
                context = context,
                snapshotId = target.snapshotId,
                password = target.password,
                saveSafetySnapshotBeforeRestore = saveSafety,
                onBeforeWhatsAppRestore = onBeforeWhatsAppRestore,
              )
              target.uri != null -> BackupHistoryManager.restoreUriWithSafety(
                context = context,
                srcUri = target.uri,
                password = target.password,
                saveSafetySnapshotBeforeRestore = saveSafety,
                onBeforeWhatsAppRestore = onBeforeWhatsAppRestore,
              )
              else -> BackupOutcome.Error("Invalid restore source.")
            }
          }
          busy = false
          when (outcome) {
            is BackupOutcome.Success -> {
              statusBanner = true to outcome.message
              onRestoreComplete(outcome)
              onToast(outcome.message)
            }
            is BackupOutcome.Error -> {
              statusBanner = false to outcome.message
              onToast(outcome.message)
            }
          }
        }
      },
    )
  }

  deletingSnapshot?.let { snap ->
    AlertDialog(
      onDismissRequest = { deletingSnapshot = null },
      title = { Text("Delete Snapshot?") },
      text = { Text("Remove ${snap.label} (${AppBackupManager.formatByteSize(snap.byteSize)}) from local backup history?") },
      confirmButton = {
        Button(
          onClick = {
            deletingSnapshot = null
            scope.launch(Dispatchers.IO) {
              BackupHistoryManager.deleteSnapshot(context, snap.id)
            }
          },
          modifier = Modifier.heightIn(min = 48.dp),
        ) {
          Text("Delete")
        }
      },
      dismissButton = {
        TextButton(
          onClick = { deletingSnapshot = null },
          modifier = Modifier.heightIn(min = 48.dp),
        ) {
          Text("Cancel")
        }
      },
    )
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SnapshotHistoryItem(
  snap: BackupSnapshotEntry,
  dateFmt: SimpleDateFormat,
  busy: Boolean,
  onVerify: () -> Unit,
  onRestore: () -> Unit,
  onExport: () -> Unit,
  onDelete: () -> Unit,
) {
  val categories = remember(snap) {
    buildList {
      if (snap.includeSettings) add("Settings")
      if (snap.includeWhatsAppAuth) add("WA Auth")
      if (snap.includeWhatsAppStore) add("WA Chats")
    }.joinToString(" • ")
  }
  Surface(
    shape = RoundedCornerShape(14.dp),
    color = MaterialTheme.colorScheme.surfaceContainerHigh,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier.fillMaxWidth().testTag("backup_snapshot_card_${snap.id}"),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = snap.label,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
          )
          Text(
            text = "${dateFmt.format(Date(snap.createdAtMs))} • ${AppBackupManager.formatByteSize(snap.byteSize)}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        val statusText =
          when (snap.verifiedOk) {
            true -> "Verified"
            false -> "Check Failed"
            null -> "Unverified"
          }
        Surface(
          shape = RoundedCornerShape(6.dp),
          color =
            when (snap.verifiedOk) {
              true -> MaterialTheme.colorScheme.primaryContainer
              false -> MaterialTheme.colorScheme.errorContainer
              null -> MaterialTheme.colorScheme.surfaceVariant
            },
        ) {
          Text(
            text = statusText,
            style = MaterialTheme.typography.labelSmall,
            color =
              when (snap.verifiedOk) {
                true -> MaterialTheme.colorScheme.onPrimaryContainer
                false -> MaterialTheme.colorScheme.onErrorContainer
                null -> MaterialTheme.colorScheme.onSurfaceVariant
              },
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
          )
        }
      }
      if (categories.isNotBlank()) {
        Text(
          text = categories,
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        OutlinedButton(
          onClick = onVerify,
          enabled = !busy,
          modifier = Modifier.heightIn(min = 48.dp).testTag("snap_verify_${snap.id}"),
        ) {
          Text("Verify")
        }
        OutlinedButton(
          onClick = onRestore,
          enabled = !busy,
          modifier = Modifier.heightIn(min = 48.dp).testTag("snap_restore_${snap.id}"),
        ) {
          Text("Restore")
        }
        OutlinedButton(
          onClick = onExport,
          enabled = !busy,
          modifier = Modifier.heightIn(min = 48.dp).testTag("snap_export_${snap.id}"),
        ) {
          Text("Export")
        }
        TextButton(
          onClick = onDelete,
          enabled = !busy,
          modifier = Modifier.heightIn(min = 48.dp).testTag("snap_delete_${snap.id}"),
        ) {
          Text("Delete", color = MaterialTheme.colorScheme.error)
        }
      }
    }
  }
}

@Composable
private fun BackupCheckboxRow(
  label: String,
  checked: Boolean,
  enabled: Boolean,
  tag: String,
  onCheckedChange: (Boolean) -> Unit,
) {
  Row(
    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Checkbox(
      checked = checked,
      onCheckedChange = onCheckedChange,
      enabled = enabled,
      modifier = Modifier.testTag(tag),
    )
    Text(
      text = label,
      style = MaterialTheme.typography.bodyMedium,
      modifier = Modifier.padding(start = 4.dp).weight(1f),
    )
  }
}
