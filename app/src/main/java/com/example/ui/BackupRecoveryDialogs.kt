package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.lanfilebox.AppBackupManager
import com.example.lanfilebox.BackupPreview
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
internal fun BackupPasswordDialog(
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

@Composable
internal fun BackupRestorePreviewDialog(
  sourceTitle: String,
  preview: BackupPreview,
  onDismiss: () -> Unit,
  onConfirmRestore: (createSafetySnapshot: Boolean) -> Unit,
) {
  var acknowledgedWaOverwrite by remember(preview) {
    mutableStateOf(!preview.willOverwriteActiveWhatsAppSession)
  }
  var createSafetySnapshot by remember(preview) { mutableStateOf(true) }
  val dateFmt = remember { SimpleDateFormat("MMM d, yyyy HH:mm", Locale.US) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Verify & Preview Restore") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
          text = "$sourceTitle • Verified (${AppBackupManager.formatByteSize(preview.byteSize)})",
          style = MaterialTheme.typography.bodySmall,
          fontWeight = FontWeight.SemiBold,
          color = MaterialTheme.colorScheme.primary,
        )
        Text(
          text =
            "Created ${dateFmt.format(Date(preview.createdAtMs.coerceAtLeast(0L)))} • App v${preview.appVersion}",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Surface(
          shape = RoundedCornerShape(12.dp),
          color = MaterialTheme.colorScheme.surfaceContainerHigh,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
          modifier = Modifier.fillMaxWidth().testTag("backup_preview_summary"),
        ) {
          Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Text(
              text = "Categories to be restored:",
              style = MaterialTheme.typography.labelMedium,
              fontWeight = FontWeight.SemiBold,
            )
            if (preview.settingsGroupsCount > 0) {
              Text(
                text = "• App settings & LAN PIN (${preview.settingsGroupsCount} group(s))" +
                  if (preview.willOverwriteLiveSettings) " — replaces current settings" else "",
                style = MaterialTheme.typography.bodySmall,
              )
            }
            if (preview.authFileCount > 0) {
              Text(
                text = "• WhatsApp session credentials (${preview.authFileCount} file(s))",
                style = MaterialTheme.typography.bodySmall,
              )
            }
            if (preview.storeFileCount + preview.configFileCount > 0) {
              Text(
                text = "• Saved WhatsApp chats & config (${preview.storeFileCount + preview.configFileCount} file(s))",
                style = MaterialTheme.typography.bodySmall,
              )
            }
          }
        }

        if (preview.willOverwriteActiveWhatsAppSession) {
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.errorContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.6f)),
            modifier = Modifier.fillMaxWidth().testTag("backup_wa_overwrite_warning"),
          ) {
            Column(
              modifier = Modifier.padding(12.dp),
              verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Icon(
                  imageVector = Icons.Outlined.WarningAmber,
                  contentDescription = "WhatsApp session overwrite warning",
                  tint = MaterialTheme.colorScheme.onErrorContainer,
                )
                Text(
                  text = "Active WhatsApp session will be replaced",
                  style = MaterialTheme.typography.labelMedium,
                  fontWeight = FontWeight.Bold,
                  color = MaterialTheme.colorScheme.onErrorContainer,
                )
              }
              Text(
                text = "Restoring this archive overwrites your currently linked WhatsApp device session. Keep the pre-restore safety snapshot enabled so you can recover if needed.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
              )
              Row(
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Checkbox(
                  checked = acknowledgedWaOverwrite,
                  onCheckedChange = { acknowledgedWaOverwrite = it },
                  modifier = Modifier.testTag("backup_wa_overwrite_confirm_checkbox"),
                )
                Text(
                  text = "I understand this replaces my current linked WhatsApp session",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onErrorContainer,
                  modifier = Modifier.weight(1f),
                )
              }
            }
          }
        }

        Row(
          modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Checkbox(
            checked = createSafetySnapshot,
            onCheckedChange = { createSafetySnapshot = it },
            modifier = Modifier.testTag("backup_pre_restore_safety_checkbox"),
          )
          Text(
            text = "Save a pre-restore safety snapshot of current data first",
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.weight(1f),
          )
        }
      }
    },
    confirmButton = {
      Button(
        onClick = { onConfirmRestore(createSafetySnapshot) },
        enabled = acknowledgedWaOverwrite,
        colors =
          if (preview.willOverwriteActiveWhatsAppSession) {
            ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
          } else {
            ButtonDefaults.buttonColors()
          },
        modifier = Modifier.heightIn(min = 48.dp).testTag("backup_preview_confirm_restore_btn"),
      ) {
        Text("Restore Now")
      }
    },
    dismissButton = {
      TextButton(
        onClick = onDismiss,
        modifier = Modifier.heightIn(min = 48.dp).testTag("backup_preview_cancel_btn"),
      ) {
        Text("Cancel")
      }
    },
  )
}
