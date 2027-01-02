package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.lanfilebox.AppUpdateCheckState
import com.example.lanfilebox.AppUpdateDownloadState
import com.example.lanfilebox.AppUpgradeManager
import com.example.lanfilebox.AppUpgradeNotice
import com.example.lanfilebox.AppUpgradeStatusSnapshot
import com.example.lanfilebox.AvailableAppUpdate
import com.example.lanfilebox.UpgradeCompatibilityStatus
import com.example.lanfilebox.whatsapp.WhatsAppArchiveVerifier
import com.example.ui.theme.AmberAccent
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.RoseError
import java.util.Locale

@Composable
fun AvailableAppUpdateBanner(
  update: AvailableAppUpdate,
  onDownload: () -> Unit,
  onCheckDetails: () -> Unit,
  onDismiss: () -> Unit,
  modifier: Modifier = Modifier,
  downloadState: AppUpdateDownloadState = AppUpdateDownloadState.Idle,
  onCancelDownload: () -> Unit = {},
  onOpenInstallPermission: () -> Unit = {},
  onInstallReadyApk: () -> Unit = {},
) {
  val hasSignatureConflict = update.compatibility?.requiresUninstall == true
  val isVerifiedReady = downloadState is AppUpdateDownloadState.ReadyToInstall && downloadState.tagName == update.tagName
  val needsPerm = downloadState is AppUpdateDownloadState.NeedsInstallPermission && downloadState.tagName == update.tagName
  val isDownloading = downloadState is AppUpdateDownloadState.Downloading && downloadState.tagName == update.tagName
  val isVerifying = downloadState is AppUpdateDownloadState.Verifying && downloadState.tagName == update.tagName
  val dlError = (downloadState as? AppUpdateDownloadState.Error)?.takeIf { it.tagName == update.tagName }

  val accent = when {
    dlError != null -> RoseError
    hasSignatureConflict -> AmberAccent
    isVerifiedReady -> EmeraldOnline
    needsPerm -> AmberAccent
    else -> MaterialTheme.colorScheme.primary
  }
  val sizeLabel =
    update.apkSizeBytes?.let { bytes ->
      String.format(Locale.US, " • %.1f MB", bytes.toFloat() / (1024f * 1024f))
    }.orEmpty()
  val badgeText =
    when {
      isVerifiedReady -> "SHA-256 Verified"
      hasSignatureConflict -> stringResource(R.string.update_badge_key_check)
      update.isZipBundle && update.versionCode != null -> "ZIP • code ${update.versionCode}"
      update.versionCode != null -> "code ${update.versionCode}"
      else -> "New"
    }
  val title =
    if (update.versionCode != null) {
      stringResource(R.string.update_available_title_code, update.versionName, update.versionCode)
    } else {
      stringResource(R.string.update_available_title, update.versionName)
    }
  val gradient =
    Brush.horizontalGradient(
      colors = listOf(
        accent.copy(alpha = 0.16f),
        MaterialTheme.colorScheme.surfaceContainerHigh,
      ),
    )

  Surface(
    shape = RoundedCornerShape(16.dp),
    border = BorderStroke(1.dp, accent.copy(alpha = 0.50f)),
    tonalElevation = 2.dp,
    modifier = modifier.fillMaxWidth().testTag("app_update_available_banner"),
  ) {
    Column(
      modifier = Modifier.background(gradient).padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(
          imageVector =
            when {
              isVerifiedReady -> Icons.Outlined.CheckCircle
              hasSignatureConflict || needsPerm || dlError != null -> Icons.Outlined.WarningAmber
              else -> Icons.Outlined.SystemUpdate
            },
          contentDescription = null,
          tint = accent,
          modifier = Modifier.size(20.dp),
        )
        Text(
          text = title,
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.Bold,
          color = MaterialTheme.colorScheme.onSurface,
          modifier = Modifier.weight(1f),
        )
        Surface(
          shape = RoundedCornerShape(999.dp),
          color = accent.copy(alpha = 0.16f),
        ) {
          Text(
            text = badgeText,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = accent,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
          )
        }
      }
      Text(
        text = buildString {
          append(update.releaseNotes)
          if (update.publishedAt.isNotBlank()) append(" (${update.publishedAt}$sizeLabel)")
          else if (sizeLabel.isNotBlank()) append(sizeLabel)
        },
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 3,
        overflow = TextOverflow.Ellipsis,
      )
      if (!update.apkSha256.isNullOrBlank() && !isDownloading && !isVerifying) {
        Text(
          text = "APK SHA-256: ${update.apkSha256.take(16)}…${update.apkSha256.takeLast(8)}",
          style = MaterialTheme.typography.labelSmall,
          fontFamily = FontFamily.Monospace,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }

      if (isDownloading) {
        val dl = downloadState as AppUpdateDownloadState.Downloading
        val progress =
          if (dl.totalBytes > 0L) (dl.bytesRead.toFloat() / dl.totalBytes.toFloat()).coerceIn(0f, 1f)
          else null
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
          Text(
            text = buildString {
              append(dl.phaseLabel)
              append(" ")
              append(WhatsAppArchiveVerifier.formatBytes(dl.bytesRead))
              if (dl.totalBytes > 0L) {
                append(" / ")
                append(WhatsAppArchiveVerifier.formatBytes(dl.totalBytes))
              }
            },
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = accent,
          )
          if (progress != null) {
            LinearProgressIndicator(
              progress = { progress },
              color = accent,
              modifier = Modifier.fillMaxWidth(),
            )
          } else {
            LinearProgressIndicator(
              color = accent,
              modifier = Modifier.fillMaxWidth(),
            )
          }
        }
      } else if (isVerifying) {
        val ver = downloadState as AppUpdateDownloadState.Verifying
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
          Text(
            text = ver.phaseLabel,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = accent,
          )
          LinearProgressIndicator(
            color = accent,
            modifier = Modifier.fillMaxWidth(),
          )
        }
      } else if (isVerifiedReady) {
        val ready = downloadState as AppUpdateDownloadState.ReadyToInstall
        Text(
          text = "SHA-256 verified (${ready.apkSha256.take(12)}…) • Ready to install over v${AppUpgradeManager.status.value.versionName}",
          style = MaterialTheme.typography.labelSmall,
          fontWeight = FontWeight.SemiBold,
          color = EmeraldOnline,
        )
      } else if (needsPerm) {
        Text(
          text = stringResource(R.string.update_status_needs_permission),
          style = MaterialTheme.typography.labelSmall,
          fontWeight = FontWeight.SemiBold,
          color = AmberAccent,
        )
      } else if (dlError != null) {
        Text(
          text = dlError.message,
          style = MaterialTheme.typography.labelSmall,
          fontWeight = FontWeight.Medium,
          color = RoseError,
        )
      } else if (hasSignatureConflict) {
        Text(
          text = stringResource(R.string.update_conflict_hint),
          style = MaterialTheme.typography.labelSmall,
          fontWeight = FontWeight.Medium,
          color = AmberAccent,
        )
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        when {
          isDownloading || isVerifying -> {
            OutlinedButton(
              onClick = onCancelDownload,
              modifier = Modifier.heightIn(min = 48.dp).testTag("app_update_cancel_btn"),
            ) {
              Text(stringResource(R.string.update_action_cancel))
            }
          }
          needsPerm -> {
            Button(
              onClick = onOpenInstallPermission,
              colors = ButtonDefaults.buttonColors(containerColor = AmberAccent),
              modifier = Modifier.heightIn(min = 48.dp).testTag("app_update_allow_install_btn"),
            ) {
              Icon(Icons.Outlined.Security, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(6.dp))
              Text(stringResource(R.string.update_action_allow_install), fontWeight = FontWeight.Bold)
            }
            OutlinedButton(
              onClick = onInstallReadyApk,
              modifier = Modifier.heightIn(min = 48.dp).testTag("app_update_install_ready_btn"),
            ) {
              Text(stringResource(R.string.update_action_install_ready))
            }
          }
          isVerifiedReady -> {
            Button(
              onClick = onInstallReadyApk,
              colors = ButtonDefaults.buttonColors(containerColor = EmeraldOnline),
              modifier = Modifier.heightIn(min = 48.dp).testTag("app_update_install_ready_btn"),
            ) {
              Icon(Icons.Outlined.SystemUpdate, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(6.dp))
              Text(stringResource(R.string.update_action_install_ready), fontWeight = FontWeight.Bold)
            }
          }
          else -> {
            Button(
              onClick = onDownload,
              colors = ButtonDefaults.buttonColors(containerColor = accent),
              modifier = Modifier.heightIn(min = 48.dp).testTag("app_update_download_btn"),
            ) {
              Icon(Icons.Outlined.SystemUpdate, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(6.dp))
              Text(
                text = when {
                  dlError != null -> stringResource(R.string.update_action_retry)
                  update.isDirectApk -> stringResource(R.string.update_action_download_install)
                  else -> stringResource(R.string.update_action_open_release)
                },
                fontWeight = FontWeight.Bold,
              )
            }
          }
        }
        OutlinedButton(
          onClick = onCheckDetails,
          modifier = Modifier.heightIn(min = 48.dp).testTag("app_update_details_btn"),
        ) {
          Text(stringResource(R.string.upgrade_action_details))
        }
        TextButton(
          onClick = onDismiss,
          modifier = Modifier.heightIn(min = 48.dp).testTag("app_update_dismiss_btn"),
        ) {
          Text(stringResource(R.string.update_action_later))
        }
      }
    }
  }
}

@Composable
fun AppUpgradeBanner(
  notice: AppUpgradeNotice,
  onViewDetails: () -> Unit,
  onDismiss: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val accent = if (notice.signatureMatch) EmeraldOnline else AmberAccent
  val title =
    if (notice.signatureMatch) {
      stringResource(R.string.upgrade_banner_title_ok, notice.toVersionName, notice.toVersionCode)
    } else {
      stringResource(R.string.upgrade_banner_title_warn, notice.toVersionName, notice.toVersionCode)
    }
  val gradient =
    Brush.horizontalGradient(
      colors = listOf(
        accent.copy(alpha = 0.16f),
        MaterialTheme.colorScheme.surfaceContainerHigh,
      ),
    )

  Surface(
    shape = RoundedCornerShape(16.dp),
    border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
    tonalElevation = 2.dp,
    modifier = modifier.fillMaxWidth().testTag("app_upgrade_banner"),
  ) {
    Column(
      modifier = Modifier.background(gradient).padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(
          imageVector = if (notice.signatureMatch) Icons.Outlined.SystemUpdate else Icons.Outlined.WarningAmber,
          contentDescription = null,
          tint = accent,
          modifier = Modifier.size(20.dp),
        )
        Text(
          text = title,
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.Bold,
          color = MaterialTheme.colorScheme.onSurface,
          modifier = Modifier.weight(1f),
        )
        Surface(
          shape = RoundedCornerShape(999.dp),
          color = accent.copy(alpha = 0.15f),
        ) {
          Text(
            text = notice.signingChannel.label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = accent,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
          )
        }
      }
      Text(
        text = notice.migrationSummary,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Button(
          onClick = onViewDetails,
          colors = ButtonDefaults.buttonColors(containerColor = accent),
          modifier = Modifier.heightIn(min = 48.dp).testTag("app_upgrade_details_btn"),
        ) {
          Icon(Icons.Outlined.VerifiedUser, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(6.dp))
          Text(stringResource(R.string.upgrade_action_details), fontWeight = FontWeight.Bold)
        }
        TextButton(
          onClick = onDismiss,
          modifier = Modifier.heightIn(min = 48.dp).testTag("app_upgrade_dismiss_btn"),
        ) {
          Text(stringResource(R.string.upgrade_action_dismiss))
        }
      }
    }
  }
}

@Composable
fun AppUpgradeHealthCard(
  snapshot: AppUpgradeStatusSnapshot,
  updateCheckState: AppUpdateCheckState = AppUpdateCheckState.Idle,
  onCheckForUpdates: () -> Unit = {},
  onOpenDetails: () -> Unit,
  onCopySha1: (String) -> Unit,
  modifier: Modifier = Modifier,
  downloadState: AppUpdateDownloadState = AppUpdateDownloadState.Idle,
  onDownloadAvailableUpdate: ((AvailableAppUpdate) -> Unit)? = null,
) {
  val accent = if (snapshot.lastMigrationOk) EmeraldOnline else AmberAccent
  val checkStatusText =
    when (updateCheckState) {
      AppUpdateCheckState.Idle -> null
      AppUpdateCheckState.Checking -> stringResource(R.string.update_status_checking)
      is AppUpdateCheckState.UpToDate -> stringResource(R.string.update_status_up_to_date)
      is AppUpdateCheckState.UpdateAvailable ->
        stringResource(R.string.update_available_title, updateCheckState.update.versionName)
      is AppUpdateCheckState.Error -> updateCheckState.message
    }
  OutlinedCard(
    shape = RoundedCornerShape(18.dp),
    colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = modifier.fillMaxWidth().testTag("app_upgrade_health_card"),
  ) {
    Column(
      modifier = Modifier.padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Icon(
          imageVector = Icons.Outlined.Security,
          contentDescription = null,
          tint = accent,
          modifier = Modifier.size(22.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = stringResource(R.string.upgrade_health_title),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
          )
          Text(
            text = "v${snapshot.versionName} (code ${snapshot.versionCode}) • ${snapshot.signingChannel.label}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
      Text(
        text = snapshot.lastMigrationSummary,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      if (checkStatusText != null) {
        val statusColor =
          when (updateCheckState) {
            is AppUpdateCheckState.UpdateAvailable -> MaterialTheme.colorScheme.primary
            is AppUpdateCheckState.Error -> AmberAccent
            is AppUpdateCheckState.UpToDate -> EmeraldOnline
            else -> MaterialTheme.colorScheme.onSurfaceVariant
          }
        Text(
          text = checkStatusText,
          style = MaterialTheme.typography.labelMedium,
          fontWeight = FontWeight.SemiBold,
          color = statusColor,
          modifier = Modifier.testTag("upgrade_health_status_label"),
        )
      }
      if (updateCheckState is AppUpdateCheckState.UpdateAvailable && onDownloadAvailableUpdate != null) {
        val avail = updateCheckState.update
        val isBusy = downloadState is AppUpdateDownloadState.Downloading || downloadState is AppUpdateDownloadState.Verifying
        Button(
          onClick = { onDownloadAvailableUpdate(avail) },
          enabled = !isBusy,
          colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
          modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("upgrade_health_install_update_btn"),
        ) {
          Icon(Icons.Outlined.SystemUpdate, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(6.dp))
          Text(
            text = when (downloadState) {
              is AppUpdateDownloadState.Downloading -> "${downloadState.phaseLabel}"
              is AppUpdateDownloadState.Verifying -> downloadState.phaseLabel
              is AppUpdateDownloadState.ReadyToInstall -> "Install v${avail.versionName} (SHA-256 Verified)"
              is AppUpdateDownloadState.NeedsInstallPermission -> "Install v${avail.versionName}"
              else -> if (avail.isDirectApk) "Download & Install v${avail.versionName}" else "Open v${avail.versionName} Release"
            },
            fontWeight = FontWeight.Bold,
          )
        }
      }
      if (snapshot.signingSha1.isNotBlank()) {
        Text(
          text = "SHA-1: ${snapshot.signingSha1}",
          style = MaterialTheme.typography.labelSmall,
          fontFamily = FontFamily.Monospace,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Button(
          onClick = onCheckForUpdates,
          enabled = updateCheckState !is AppUpdateCheckState.Checking,
          modifier = Modifier.heightIn(min = 48.dp).testTag("upgrade_health_check_updates_btn"),
        ) {
          Icon(Icons.Outlined.SystemUpdate, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(6.dp))
          Text(
            if (updateCheckState is AppUpdateCheckState.Checking) stringResource(R.string.update_status_checking_short)
            else stringResource(R.string.update_action_check_now),
          )
        }
        OutlinedButton(
          onClick = onOpenDetails,
          modifier = Modifier.heightIn(min = 48.dp).testTag("upgrade_health_check_btn"),
        ) {
          Text(stringResource(R.string.upgrade_action_check))
        }
      }
      if (snapshot.signingSha1.isNotBlank()) {
        OutlinedButton(
          onClick = { onCopySha1(snapshot.signingSha1) },
          modifier = Modifier.heightIn(min = 48.dp).testTag("upgrade_health_copy_sha1_btn"),
        ) {
          Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(6.dp))
          Text(stringResource(R.string.upgrade_action_copy_sha1))
        }
      }
    }
  }
}

@Composable
fun AppUpgradeDetailsDialog(
  snapshot: AppUpgradeStatusSnapshot,
  initialTargetCode: Int? = null,
  initialTargetSha1: String? = null,
  onCopyText: (label: String, value: String) -> Unit,
  onOpenAppInfo: () -> Unit,
  onDismiss: () -> Unit,
) {
  var targetCodeInput by remember(snapshot.versionCode, initialTargetCode) {
    mutableStateOf((initialTargetCode ?: (snapshot.versionCode + 1)).toString())
  }
  var targetSha1Input by remember(snapshot.signingSha1, initialTargetSha1) {
    mutableStateOf(initialTargetSha1 ?: snapshot.signingSha1)
  }

  val parsedTargetCode = targetCodeInput.trim().toIntOrNull()
  val compatResult =
    if (parsedTargetCode != null) {
      AppUpgradeManager.evaluateUpgradeCompatibility(
        currentVersionCode = snapshot.versionCode,
        currentVersionName = snapshot.versionName,
        currentSha1 = snapshot.signingSha1,
        targetVersionCode = parsedTargetCode,
        targetSha1 = targetSha1Input.ifBlank { null },
      )
    } else {
      null
    }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(
          imageVector = Icons.Outlined.SystemUpdate,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
        )
        Text(
          text = stringResource(R.string.upgrade_dialog_title),
          style = MaterialTheme.typography.titleLarge,
          fontWeight = FontWeight.Bold,
        )
      }
    },
    text = {
      Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = MaterialTheme.colorScheme.surfaceContainerHigh,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Text(
              text = "Installed: v${snapshot.versionName} (versionCode ${snapshot.versionCode})",
              style = MaterialTheme.typography.bodyMedium,
              fontWeight = FontWeight.SemiBold,
            )
            Text(
              text = "Signing channel: ${snapshot.signingChannel.label}",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
              text = snapshot.signingSha1.ifBlank { "SHA-1 unavailable in this environment" },
              style = MaterialTheme.typography.labelSmall,
              fontFamily = FontFamily.Monospace,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }

        HorizontalDivider()

        Text(
          text = stringResource(R.string.upgrade_preflight_title),
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.Bold,
        )
        OutlinedTextField(
          value = targetCodeInput,
          onValueChange = { input -> targetCodeInput = input.filter { it.isDigit() }.take(8) },
          label = { Text("Target APK versionCode") },
          singleLine = true,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          modifier = Modifier.fillMaxWidth().testTag("upgrade_target_code_input"),
        )
        OutlinedTextField(
          value = targetSha1Input,
          onValueChange = { targetSha1Input = it.take(70) },
          label = { Text("Target APK SHA-1 (optional)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("upgrade_target_sha1_input"),
        )
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          FilterChip(
            selected = AppUpgradeManager.normalizeSha1(targetSha1Input) == AppUpgradeManager.normalizeSha1(AppUpgradeManager.REGISTERED_RELEASE_SHA1),
            onClick = { targetSha1Input = AppUpgradeManager.REGISTERED_RELEASE_SHA1 },
            label = { Text("Release key") },
            modifier = Modifier.heightIn(min = 48.dp).testTag("upgrade_chip_release_key"),
          )
          FilterChip(
            selected = AppUpgradeManager.normalizeSha1(targetSha1Input) == AppUpgradeManager.normalizeSha1(AppUpgradeManager.REGISTERED_DEBUG_SHA1),
            onClick = { targetSha1Input = AppUpgradeManager.REGISTERED_DEBUG_SHA1 },
            label = { Text("Debug key") },
            modifier = Modifier.heightIn(min = 48.dp).testTag("upgrade_chip_debug_key"),
          )
        }

        if (compatResult != null) {
          val verdictColor =
            when (compatResult.status) {
              UpgradeCompatibilityStatus.COMPATIBLE -> EmeraldOnline
              UpgradeCompatibilityStatus.SIGNATURE_MISMATCH -> RoseError
              UpgradeCompatibilityStatus.DOWNGRADE_BLOCKED,
              UpgradeCompatibilityStatus.SAME_VERSION -> AmberAccent
            }
          val verdictIcon =
            if (compatResult.status == UpgradeCompatibilityStatus.COMPATIBLE) Icons.Outlined.CheckCircle
            else Icons.Outlined.WarningAmber

          Surface(
            shape = RoundedCornerShape(12.dp),
            color = verdictColor.copy(alpha = 0.12f),
            border = BorderStroke(1.dp, verdictColor.copy(alpha = 0.45f)),
            modifier = Modifier.fillMaxWidth().testTag("upgrade_verdict_card"),
          ) {
            Column(
              modifier = Modifier.padding(12.dp),
              verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                Icon(verdictIcon, contentDescription = null, tint = verdictColor, modifier = Modifier.size(18.dp))
                Text(
                  text = compatResult.title,
                  style = MaterialTheme.typography.titleSmall,
                  fontWeight = FontWeight.Bold,
                  color = verdictColor,
                )
              }
              Text(
                text = compatResult.detail,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
              )
              Text(
                text = compatResult.recommendedAction,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          OutlinedButton(
            onClick = { onCopyText("Upgrade Diagnostics", AppUpgradeManager.buildDiagnosticsText(snapshot)) },
            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("upgrade_copy_diag_btn"),
          ) {
            Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text("Copy Info")
          }
          OutlinedButton(
            onClick = onOpenAppInfo,
            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("upgrade_open_app_info_btn"),
          ) {
            Icon(Icons.Outlined.Settings, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text("App Info")
          }
        }
      }
    },
    confirmButton = {
      Button(
        onClick = onDismiss,
        modifier = Modifier.heightIn(min = 48.dp).testTag("upgrade_dialog_close_btn"),
      ) {
        Text(stringResource(R.string.upgrade_action_dismiss))
      }
    },
  )
}
