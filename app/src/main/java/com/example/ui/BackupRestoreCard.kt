package com.example.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Upload
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.lanfilebox.AppBackupManager
import com.example.lanfilebox.BackupOptions
import com.example.lanfilebox.BackupOutcome
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun BackupRestoreCard(
  onBeforeWhatsAppRestore: () -> Unit,
  onRestoreComplete: (BackupOutcome.Success) -> Unit,
  onToast: (String) -> Unit,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()

  var includeSettings by remember { mutableStateOf(true) }
  var includeWhatsAppAuth by remember { mutableStateOf(true) }
  var includeWhatsAppStore by remember { mutableStateOf(true) }
  var busy by remember { mutableStateOf(false) }
  var statusBanner by remember { mutableStateOf<Pair<Boolean, String>?>(null) }

  var pendingExportUri by remember { mutableStateOf<Uri?>(null) }
  var pendingImportUri by remember { mutableStateOf<Uri?>(null) }

  val exportLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.CreateDocument(AppBackupManager.DEFAULT_MIME_TYPE)
    ) { uri ->
      if (uri != null) {
        pendingExportUri = uri
      }
    }

  val importLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
      if (uri != null) {
        pendingImportUri = uri
      }
    }

  val hasSelection = includeSettings || includeWhatsAppAuth || includeWhatsAppStore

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
            text = "Encrypted Backup & Restore",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
          )
          Text(
            text = "Save your settings, WhatsApp login session, and messages into a password-protected streaming backup with no size or file-count limits.",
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

      Text(
        text = "Android also shows a \"Keep app data\" checkbox on uninstall for same-signed updates. For full protection across different keys or phones, export a password-encrypted backup.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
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
          onClick = {
            exportLauncher.launch(AppBackupManager.suggestedBackupFileName())
          },
          enabled = !busy && hasSelection,
          modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("backup_export_btn"),
        ) {
          if (busy) {
            CircularProgressIndicator(
              modifier = Modifier.size(16.dp),
              strokeWidth = 2.dp,
              color = MaterialTheme.colorScheme.onPrimary,
            )
          } else {
            Icon(Icons.Outlined.Upload, contentDescription = "Export backup", modifier = Modifier.size(18.dp))
          }
          Spacer(Modifier.width(6.dp))
          Text("Export")
        }

        OutlinedButton(
          onClick = {
            importLauncher.launch(arrayOf("*/*"))
          },
          enabled = !busy,
          modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("backup_import_btn"),
        ) {
          Icon(Icons.Outlined.Download, contentDescription = "Restore backup", modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(6.dp))
          Text("Restore")
        }
      }
    }
  }

  pendingExportUri?.let { destUri ->
    BackupPasswordDialog(
      title = "Encrypt Backup",
      subtitle = "Choose a password (at least ${AppBackupManager.MIN_PASSWORD_LENGTH} characters). You will need it to restore this file.",
      confirmLabel = "Save Backup",
      requireConfirmation = true,
      onDismiss = { pendingExportUri = null },
      onConfirm = { password ->
        pendingExportUri = null
        busy = true
        statusBanner = null
        val opts = BackupOptions(
          includeSettings = includeSettings,
          includeWhatsAppAuth = includeWhatsAppAuth,
          includeWhatsAppStore = includeWhatsAppStore,
        )
        scope.launch {
          val result = withContext(Dispatchers.IO) {
            AppBackupManager.exportToUri(context, destUri, password, opts)
          }
          busy = false
          when (result) {
            is BackupOutcome.Success -> {
              statusBanner = true to result.message
              onToast(result.message)
            }
            is BackupOutcome.Error -> {
              statusBanner = false to result.message
              onToast(result.message)
            }
          }
        }
      },
    )
  }

  pendingImportUri?.let { srcUri ->
    BackupPasswordDialog(
      title = "Restore Encrypted Backup",
      subtitle = "Enter the backup password. Existing settings and selected WhatsApp session files will be replaced safely after decryption.",
      confirmLabel = "Restore",
      requireConfirmation = false,
      onDismiss = { pendingImportUri = null },
      onConfirm = { password ->
        pendingImportUri = null
        busy = true
        statusBanner = null
        scope.launch {
          val result = withContext(Dispatchers.IO) {
            AppBackupManager.importFromUri(
              context = context,
              srcUri = srcUri,
              password = password,
              onBeforeWhatsAppRestore = onBeforeWhatsAppRestore,
            )
          }
          busy = false
          when (result) {
            is BackupOutcome.Success -> {
              statusBanner = true to result.message
              onRestoreComplete(result)
              onToast(result.message)
            }
            is BackupOutcome.Error -> {
              statusBanner = false to result.message
              onToast(result.message)
            }
          }
        }
      },
    )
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

@Composable
private fun BackupPasswordDialog(
  title: String,
  subtitle: String,
  confirmLabel: String,
  requireConfirmation: Boolean,
  onDismiss: () -> Unit,
  onConfirm: (String) -> Unit,
) {
  var password by remember { mutableStateOf("") }
  var confirmPassword by remember { mutableStateOf("") }
  var reveal by remember { mutableStateOf(false) }
  var validationError by remember { mutableStateOf<String?>(null) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(title) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
          text = subtitle,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedTextField(
          value = password,
          onValueChange = {
            password = it
            validationError = null
          },
          label = { Text("Backup password") },
          singleLine = true,
          visualTransformation = if (reveal) VisualTransformation.None else PasswordVisualTransformation(),
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
          trailingIcon = {
            IconButton(onClick = { reveal = !reveal }) {
              Icon(
                imageVector = if (reveal) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                contentDescription = if (reveal) "Hide password" else "Show password",
              )
            }
          },
          modifier = Modifier.fillMaxWidth().testTag("backup_password_input"),
        )
        if (requireConfirmation) {
          OutlinedTextField(
            value = confirmPassword,
            onValueChange = {
              confirmPassword = it
              validationError = null
            },
            label = { Text("Confirm password") },
            singleLine = true,
            visualTransformation = if (reveal) VisualTransformation.None else PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            modifier = Modifier.fillMaxWidth().testTag("backup_password_confirm_input"),
          )
        }
        validationError?.let { err ->
          Text(
            text = err,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
          )
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          when {
            requireConfirmation && password.length < AppBackupManager.MIN_PASSWORD_LENGTH -> {
              validationError = "Use at least ${AppBackupManager.MIN_PASSWORD_LENGTH} characters."
            }
            requireConfirmation && password != confirmPassword -> {
              validationError = "Passwords do not match."
            }
            !requireConfirmation && password.isEmpty() -> {
              validationError = "Enter your backup password."
            }
            else -> onConfirm(password)
          }
        },
        modifier = Modifier.heightIn(min = 48.dp).testTag("backup_dialog_confirm_btn"),
      ) {
        Text(confirmLabel)
      }
    },
    dismissButton = {
      TextButton(
        onClick = onDismiss,
        modifier = Modifier.heightIn(min = 48.dp).testTag("backup_dialog_cancel_btn"),
      ) {
        Text("Cancel")
      }
    },
  )
}
