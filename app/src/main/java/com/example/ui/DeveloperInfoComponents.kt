package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.lanfilebox.DeveloperInfo
import com.example.lanfilebox.ReportDispatchResult
import com.example.lanfilebox.TelemetryAndReportManager
import com.example.lanfilebox.TelemetrySnapshot

@Composable
fun DeveloperContactCard(
  onOpenUrl: (url: String, fallbackCopy: String) -> Unit,
  onCopyText: (label: String, value: String) -> Unit,
) {
  OutlinedCard(
    shape = RoundedCornerShape(18.dp),
    colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier.fillMaxWidth().testTag("developer_contact_card"),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.padding(bottom = 6.dp),
      ) {
        Icon(
          imageVector = Icons.Outlined.Person,
          contentDescription = stringResource(R.string.section_developer_contact),
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(22.dp),
        )
        Column {
          Text(
            text = stringResource(R.string.section_developer_contact),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
          )
          Text(
            text = DeveloperInfo.CREDIT_LINE,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

      ContactActionRow(
        icon = Icons.AutoMirrored.Outlined.Chat,
        label = stringResource(R.string.label_whatsapp),
        value = DeveloperInfo.WHATSAPP_DISPLAY,
        rowTestTag = "contact_whatsapp_row",
        copyTestTag = "contact_whatsapp_copy",
        onClick = { onOpenUrl(DeveloperInfo.WHATSAPP_URL, DeveloperInfo.WHATSAPP_DISPLAY) },
        onCopy = { onCopyText("WhatsApp", DeveloperInfo.WHATSAPP_NUMBER) },
      )
      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

      ContactActionRow(
        icon = Icons.Outlined.Email,
        label = stringResource(R.string.label_email),
        value = DeveloperInfo.EMAIL,
        rowTestTag = "contact_email_row",
        copyTestTag = "contact_email_copy",
        onClick = { onOpenUrl(DeveloperInfo.EMAIL_URL, DeveloperInfo.EMAIL) },
        onCopy = { onCopyText("Email", DeveloperInfo.EMAIL) },
      )
      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

      ContactActionRow(
        icon = Icons.Outlined.Language,
        label = stringResource(R.string.label_website),
        value = DeveloperInfo.WEBSITE_HOST,
        rowTestTag = "contact_website_row",
        copyTestTag = "contact_website_copy",
        onClick = { onOpenUrl(DeveloperInfo.WEBSITE_URL, DeveloperInfo.WEBSITE_URL) },
        onCopy = { onCopyText("Website", DeveloperInfo.WEBSITE_URL) },
      )
      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

      ContactActionRow(
        icon = Icons.Outlined.Code,
        label = stringResource(R.string.label_github),
        value = DeveloperInfo.GITHUB_HANDLE,
        rowTestTag = "contact_github_row",
        copyTestTag = "contact_github_copy",
        onClick = { onOpenUrl(DeveloperInfo.GITHUB_URL, DeveloperInfo.GITHUB_URL) },
        onCopy = { onCopyText("GitHub", DeveloperInfo.GITHUB_URL) },
      )
    }
  }
}

@Composable
private fun ContactActionRow(
  icon: ImageVector,
  label: String,
  value: String,
  rowTestTag: String,
  copyTestTag: String,
  onClick: () -> Unit,
  onCopy: () -> Unit,
) {
  Row(
    modifier =
      Modifier.fillMaxWidth()
        .heightIn(min = 52.dp)
        .clickable(onClick = onClick)
        .padding(vertical = 4.dp)
        .testTag(rowTestTag),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Icon(
      imageVector = icon,
      contentDescription = label,
      tint = MaterialTheme.colorScheme.primary,
      modifier = Modifier.size(20.dp),
    )
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Text(
        text = value,
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = FontWeight.Medium,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
    IconButton(
      onClick = onCopy,
      modifier = Modifier.testTag(copyTestTag),
    ) {
      Icon(
        imageVector = Icons.Outlined.ContentCopy,
        contentDescription = "Copy $label",
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(18.dp),
      )
    }
    Icon(
      imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
      contentDescription = "Open $label",
      tint = MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.size(16.dp),
    )
  }
}

@Composable
fun UsageDiagnosticsConsentCard(
  snapshot: TelemetrySnapshot,
  isSyncing: Boolean,
  onToggleOptIn: (Boolean) -> Unit,
  onSyncNow: () -> Unit,
  onResetId: () -> Unit,
  onOpenBugReport: (includeCrash: Boolean) -> Unit,
  onOpenDiagnosticsViewer: (() -> Unit)? = null,
) {
  val (pillLabel, pillColor, pillIcon) =
    when {
      snapshot.webhookConfigured ->
        Triple("Connected", MaterialTheme.colorScheme.primary, Icons.Outlined.CheckCircle)
      else ->
        Triple("Cloud Bucket", MaterialTheme.colorScheme.primary, Icons.Outlined.CheckCircle)
    }

  OutlinedCard(
    shape = RoundedCornerShape(18.dp),
    colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier.fillMaxWidth().testTag("usage_diagnostics_card"),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.weight(1f),
        ) {
          Icon(
            imageVector = Icons.Outlined.CloudUpload,
            contentDescription = stringResource(R.string.section_usage_diagnostics),
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(22.dp),
          )
          Text(
            text = stringResource(R.string.section_usage_diagnostics),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
          )
        }
        Surface(
          shape = RoundedCornerShape(999.dp),
          color = pillColor.copy(alpha = 0.14f),
          border = BorderStroke(1.dp, pillColor.copy(alpha = 0.45f)),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Icon(
              imageVector = pillIcon,
              contentDescription = pillLabel,
              tint = pillColor,
              modifier = Modifier.size(14.dp),
            )
            Text(
              text = pillLabel,
              style = MaterialTheme.typography.labelSmall,
              color = pillColor,
              fontWeight = FontWeight.SemiBold,
            )
          }
        }
      }

      Row(
        modifier =
          Modifier.fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable { onToggleOptIn(!snapshot.optIn) },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = stringResource(R.string.label_telemetry_opt_in),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
          )
          Text(
            text = stringResource(R.string.desc_telemetry_opt_in),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        Switch(
          checked = snapshot.optIn,
          onCheckedChange = onToggleOptIn,
          modifier = Modifier.testTag("telemetry_opt_in_switch"),
        )
      }

      Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
      ) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(12.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          TelemetryStatRow("Device", snapshot.deviceName.ifBlank { "Android Device" })
          TelemetryStatRow("Country / Locale", snapshot.countryLabel.ifBlank { "Unknown" })
          TelemetryStatRow(
            "Opens (7d / Total)",
            "${snapshot.opensLast7Days} / ${snapshot.totalOpens}",
          )
          TelemetryStatRow("Active Days (7d)", "${snapshot.activeDaysLast7Days}")
          TelemetryStatRow("Server Starts", "${snapshot.serverStarts}")
          if (snapshot.queuedReportsCount > 0) {
            TelemetryStatRow("Queued Reports", "${snapshot.queuedReportsCount}")
          }
          TelemetryStatRow("Anonymous ID", snapshot.installId.take(8).ifBlank { "—" })
          TelemetryStatRow("Status", snapshot.lastStatus)
        }
      }

      if (!snapshot.webhookConfigured) {
        Text(
          text =
            "Anonymous device usage counters and bug reports upload directly to the write-only developer Firestore bucket (no sign-in needed). You can also send bug reports via Email or WhatsApp.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        OutlinedButton(
          onClick = onSyncNow,
          enabled = !isSyncing,
          modifier =
            Modifier.weight(1f).heightIn(min = 48.dp).testTag("telemetry_sync_button"),
        ) {
          if (isSyncing) {
            CircularProgressIndicator(
              modifier = Modifier.size(16.dp),
              strokeWidth = 2.dp,
            )
          } else {
            Icon(
              imageVector = Icons.Outlined.Sync,
              contentDescription = stringResource(R.string.action_sync_telemetry),
              modifier = Modifier.size(16.dp),
            )
          }
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            text = stringResource(R.string.action_sync_telemetry),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }

        OutlinedButton(
          onClick = onResetId,
          modifier =
            Modifier.weight(1f).heightIn(min = 48.dp).testTag("telemetry_reset_id_button"),
        ) {
          Icon(
            imageVector = Icons.Outlined.Refresh,
            contentDescription = stringResource(R.string.action_reset_install_id),
            modifier = Modifier.size(16.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            text = "Reset ID",
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }

      if (onOpenDiagnosticsViewer != null) {
        OutlinedButton(
          onClick = onOpenDiagnosticsViewer,
          modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("open_diagnostics_viewer_button"),
        ) {
          Icon(
            imageVector = Icons.Outlined.Analytics,
            contentDescription = stringResource(R.string.action_view_diagnostics),
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text(stringResource(R.string.action_view_diagnostics))
        }
      }

      Button(
        onClick = { onOpenBugReport(snapshot.hasPendingCrash) },
        modifier =
          Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("open_bug_report_button"),
      ) {
        Icon(
          imageVector = Icons.Outlined.BugReport,
          contentDescription = stringResource(R.string.action_report_bug),
          modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
          text = stringResource(R.string.action_report_bug),
          fontWeight = FontWeight.SemiBold,
        )
      }
    }
  }
}

@Composable
private fun TelemetryStatRow(label: String, value: String) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.Top,
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.padding(end = 8.dp),
    )
    Text(
      text = value,
      style = MaterialTheme.typography.bodySmall,
      fontWeight = FontWeight.Medium,
      fontFamily = FontFamily.Monospace,
      maxLines = 2,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

@Composable
fun CrashRecoveryBanner(
  onReviewAndSend: () -> Unit,
  onDismiss: () -> Unit,
) {
  OutlinedCard(
    shape = RoundedCornerShape(16.dp),
    colors =
      CardDefaults.outlinedCardColors(
        containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.25f)
      ),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
    modifier = Modifier.fillMaxWidth().testTag("crash_recovery_banner"),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Icon(
          imageVector = Icons.Outlined.WarningAmber,
          contentDescription = stringResource(R.string.crash_banner_title),
          tint = MaterialTheme.colorScheme.error,
          modifier = Modifier.size(22.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = stringResource(R.string.crash_banner_title),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
          )
          Text(
            text = stringResource(R.string.crash_banner_body),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        IconButton(
          onClick = onDismiss,
          modifier = Modifier.testTag("crash_banner_dismiss_button"),
        ) {
          Icon(
            imageVector = Icons.Outlined.Close,
            contentDescription = stringResource(R.string.action_dismiss),
            modifier = Modifier.size(18.dp),
          )
        }
      }
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
      ) {
        TextButton(
          onClick = onDismiss,
          modifier = Modifier.heightIn(min = 48.dp),
        ) {
          Text(stringResource(R.string.action_dismiss))
        }
        Button(
          onClick = onReviewAndSend,
          modifier = Modifier.heightIn(min = 48.dp).testTag("crash_banner_review_button"),
        ) {
          Text(stringResource(R.string.action_review_send))
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BugReportDialog(
  snapshot: TelemetrySnapshot,
  includeCrashDefault: Boolean,
  isSubmitting: Boolean,
  lastResult: ReportDispatchResult?,
  onDismiss: () -> Unit,
  onSubmit: (
    category: String,
    description: String,
    includeDeviceInfo: Boolean,
    includePendingCrash: Boolean,
  ) -> Unit,
  onSendEmail: (
    category: String,
    description: String,
    includeDeviceInfo: Boolean,
    includePendingCrash: Boolean,
  ) -> Unit,
  onSendWhatsApp: (
    category: String,
    description: String,
    includeDeviceInfo: Boolean,
    includePendingCrash: Boolean,
  ) -> Unit,
) {
  var selectedCategory by remember(includeCrashDefault) {
    mutableStateOf(
      if (includeCrashDefault && snapshot.hasPendingCrash) "Crash / Error"
      else TelemetryAndReportManager.BUG_CATEGORIES.first()
    )
  }
  var description by remember { mutableStateOf("") }
  var includeDeviceInfo by remember { mutableStateOf(true) }
  var includeCrash by remember(includeCrashDefault, snapshot.hasPendingCrash) {
    mutableStateOf(includeCrashDefault && snapshot.hasPendingCrash)
  }
  var showCrashPreview by remember { mutableStateOf(false) }

  AlertDialog(
    onDismissRequest = { if (!isSubmitting) onDismiss() },
    modifier = Modifier.testTag("bug_report_dialog"),
    title = {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(
          imageVector = Icons.Outlined.BugReport,
          contentDescription = stringResource(R.string.action_report_bug),
          tint = MaterialTheme.colorScheme.primary,
        )
        Text(stringResource(R.string.action_report_bug))
      }
    },
    text = {
      Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Text(
          text = "Category",
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          TelemetryAndReportManager.BUG_CATEGORIES.forEach { cat ->
            FilterChip(
              selected = selectedCategory == cat,
              onClick = { selectedCategory = cat },
              label = { Text(cat, maxLines = 1) },
              modifier = Modifier.heightIn(min = 48.dp),
            )
          }
        }

        OutlinedTextField(
          value = description,
          onValueChange = { if (it.length <= 2000) description = it },
          label = { Text("What happened?") },
          placeholder = { Text("Describe steps, error message, or device behavior…") },
          minLines = 3,
          maxLines = 6,
          modifier = Modifier.fillMaxWidth().testTag("bug_report_description_input"),
        )

        Row(
          modifier =
            Modifier.fillMaxWidth()
              .heightIn(min = 48.dp)
              .clickable { includeDeviceInfo = !includeDeviceInfo },
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Checkbox(
            checked = includeDeviceInfo,
            onCheckedChange = { includeDeviceInfo = it },
          )
          Text(
            text = "Attach safe device summary (model, Android, country/locale, app opens)",
            style = MaterialTheme.typography.bodySmall,
          )
        }

        if (snapshot.hasPendingCrash) {
          Row(
            modifier =
              Modifier.fillMaxWidth()
                .heightIn(min = 48.dp)
                .clickable { includeCrash = !includeCrash },
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Checkbox(
              checked = includeCrash,
              onCheckedChange = { includeCrash = it },
            )
            Text(
              text = "Attach sanitized crash trace",
              style = MaterialTheme.typography.bodySmall,
              modifier = Modifier.weight(1f),
            )
            TextButton(
              onClick = { showCrashPreview = !showCrashPreview },
              modifier = Modifier.heightIn(min = 48.dp),
            ) {
              Text(if (showCrashPreview) "Hide" else "Preview")
            }
          }
          if (showCrashPreview) {
            Surface(
              shape = RoundedCornerShape(8.dp),
              color = MaterialTheme.colorScheme.surfaceContainerHighest,
              border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
              Text(
                text = snapshot.pendingCrashSummary.take(800),
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier.fillMaxWidth().padding(8.dp),
              )
            }
          }
        }

        if (lastResult != null) {
          val bgColor =
            if (lastResult.uploaded) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
            else MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.55f)
          Surface(
            shape = RoundedCornerShape(10.dp),
            color = bgColor,
            modifier = Modifier.fillMaxWidth().testTag("bug_report_status_banner"),
          ) {
            Text(
              text = lastResult.statusMessage,
              style = MaterialTheme.typography.bodySmall,
              modifier = Modifier.padding(10.dp),
            )
          }
        }

        if (!snapshot.webhookConfigured && lastResult == null) {
          Text(
            text =
              "Reports upload straight to the open Firestore developer inbox (no sign-in required), or you can send directly via Email / WhatsApp below.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }

        Spacer(modifier = Modifier.height(2.dp))
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          OutlinedButton(
            onClick = {
              onSendEmail(selectedCategory, description, includeDeviceInfo, includeCrash)
            },
            enabled = description.isNotBlank(),
            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("bug_report_email_btn"),
          ) {
            Icon(
              imageVector = Icons.Outlined.Email,
              contentDescription = stringResource(R.string.action_send_email),
              modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text("Email", maxLines = 1)
          }
          OutlinedButton(
            onClick = {
              onSendWhatsApp(selectedCategory, description, includeDeviceInfo, includeCrash)
            },
            enabled = description.isNotBlank(),
            modifier =
              Modifier.weight(1f).heightIn(min = 48.dp).testTag("bug_report_whatsapp_btn"),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Outlined.Chat,
              contentDescription = stringResource(R.string.action_send_whatsapp),
              modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text("WhatsApp", maxLines = 1)
          }
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          onSubmit(selectedCategory, description, includeDeviceInfo, includeCrash)
        },
        enabled = !isSubmitting && description.isNotBlank(),
        modifier = Modifier.heightIn(min = 48.dp).testTag("bug_report_send_button"),
      ) {
        if (isSubmitting) {
          CircularProgressIndicator(
            modifier = Modifier.size(16.dp),
            strokeWidth = 2.dp,
            color = MaterialTheme.colorScheme.onPrimary,
          )
        } else {
          Icon(
            imageVector = Icons.AutoMirrored.Outlined.Send,
            contentDescription = stringResource(R.string.action_send_report),
            modifier = Modifier.size(16.dp),
          )
        }
        Spacer(modifier = Modifier.width(6.dp))
        Text(stringResource(R.string.action_send_report))
      }
    },
    dismissButton = {
      TextButton(
        onClick = onDismiss,
        enabled = !isSubmitting,
        modifier = Modifier.heightIn(min = 48.dp).testTag("bug_report_cancel_button"),
      ) {
        Text("Close")
      }
    },
  )
}
