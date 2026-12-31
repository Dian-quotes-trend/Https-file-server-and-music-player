package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.SdCard
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.Usb
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.BuildConfig
import com.example.DeviceStats
import com.example.MainUiState
import com.example.R
import com.example.lanfilebox.ExternalDriveTelemetryManager
import com.example.lanfilebox.StorageBreakdownAnalyzer
import com.example.lanfilebox.StorageBreakdownSnapshot
import com.example.lanfilebox.StorageVolumeInfo
import com.example.lanfilebox.StorageVolumeType
import com.example.ui.hub.StorageBreakdownChartCard
import com.example.ui.hub.StorageCleanupWizardDialog
import com.example.ui.theme.AmberAccent
import com.example.ui.theme.EmeraldOnline
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.runtime.rememberCoroutineScope

data class SubTabOption<T>(
  val value: T,
  val label: String,
  val testTag: String,
)

@Composable
fun <T> SegmentedSubTabBar(
  options: List<SubTabOption<T>>,
  selected: T,
  onSelect: (T) -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier.fillMaxWidth(),
    shape = RoundedCornerShape(14.dp),
    color = MaterialTheme.colorScheme.surface,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(4.dp),
      horizontalArrangement = Arrangement.spacedBy(4.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      options.forEach { opt ->
        val isSelected = opt.value == selected
        val bgColor =
          if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
          else MaterialTheme.colorScheme.surface
        val borderColor =
          if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
          else MaterialTheme.colorScheme.surface
        val textColor =
          if (isSelected) MaterialTheme.colorScheme.primary
          else MaterialTheme.colorScheme.onSurfaceVariant

        Surface(
          modifier =
            Modifier.weight(1f)
              .minimumInteractiveComponentSize()
              .clip(RoundedCornerShape(10.dp))
              .clickable { onSelect(opt.value) }
              .testTag(opt.testTag),
          shape = RoundedCornerShape(10.dp),
          color = bgColor,
          border = BorderStroke(1.dp, borderColor),
        ) {
          Box(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center,
          ) {
            Text(
              text = opt.label,
              style = MaterialTheme.typography.labelLarge,
              color = textColor,
              fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
      }
    }
  }
}

@Composable
fun VersionProductionPill(modifier: Modifier = Modifier) {
  val isDebug = BuildConfig.DEBUG
  val accentColor = if (isDebug) AmberAccent else EmeraldOnline
  val badgeLabel =
    if (isDebug) "v${BuildConfig.VERSION_NAME} \u2022 Dev"
    else "v${BuildConfig.VERSION_NAME} \u2022 Prod"

  Surface(
    modifier = modifier.testTag("production_version_badge"),
    shape = RoundedCornerShape(999.dp),
    color = accentColor.copy(alpha = 0.14f),
    border = BorderStroke(1.dp, accentColor.copy(alpha = 0.42f)),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
      Box(
        modifier = Modifier.size(6.dp).clip(CircleShape).background(accentColor)
      )
      Text(
        text = badgeLabel,
        style = MaterialTheme.typography.labelSmall,
        color = accentColor,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
      )
    }
  }
}

@Composable
fun HostCapabilitiesStatusCard(
  uiState: MainUiState,
  onOpenPermissions: () -> Unit,
) {
  val capabilities =
    listOf(
      Triple("Shared Storage Access", "Browse Downloads & internal folders", uiState.storagePermissionGranted),
      Triple("Do Not Disturb Access", "Silent ringer & Mute profile control", uiState.hostUtilities.dndPolicyGranted),
      Triple("Notification Listener", "Read alerts & send quick replies", uiState.notificationListenerGranted),
      Triple("SMS Inbox & Send", "Read messages & send via host SIM", uiState.smsPermissionGranted),
      Triple("GPS Location Access", "Find host coordinates from Web UI", uiState.locationPermissionGranted),
      Triple("Modify System Settings", "Brightness, rotate & screen timeout", uiState.writeSettingsGranted),
      Triple("Camera Snapshot Access", "Remote front/back photo captures", uiState.cameraPermissionGranted),
      Triple("Accessibility Bridge (Elevated)", "Optional Back/Home/Recents remote actions", uiState.accessibilityEnabled),
      Triple("Gemini AI Assistant (Optional)", "Keyless Firebase AI Logic (hidden when OFF)", uiState.settings.geminiEnabled),
      Triple("Battery Exemption", "Keep server alive in background", uiState.batteryOptimizationIgnored),
    )
  val readyCount = capabilities.count { it.third }

  OutlinedCard(
    modifier = Modifier.fillMaxWidth().testTag("host_capabilities_card"),
    shape = RoundedCornerShape(18.dp),
    colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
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
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "Remote Capability Readiness",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
          )
          Text(
            text = "$readyCount of ${capabilities.size} host capabilities ready",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        Surface(
          shape = RoundedCornerShape(999.dp),
          color =
            (if (readyCount == capabilities.size) EmeraldOnline else AmberAccent)
              .copy(alpha = 0.14f),
        ) {
          Text(
            text = "$readyCount/${capabilities.size}",
            style = MaterialTheme.typography.labelMedium,
            color = if (readyCount == capabilities.size) EmeraldOnline else AmberAccent,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
          )
        }
      }

      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

      capabilities.forEachIndexed { idx, (title, desc, granted) ->
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Icon(
            imageVector = if (granted) Icons.Outlined.CheckCircle else Icons.Outlined.WarningAmber,
            contentDescription = if (granted) "$title granted" else "$title action needed",
            tint = if (granted) EmeraldOnline else AmberAccent,
            modifier = Modifier.size(20.dp),
          )
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = title,
              style = MaterialTheme.typography.bodyMedium,
              fontWeight = FontWeight.Medium,
            )
            Text(
              text = desc,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          Text(
            text = if (granted) "Ready" else "Action",
            style = MaterialTheme.typography.labelSmall,
            color = if (granted) EmeraldOnline else AmberAccent,
            fontWeight = FontWeight.SemiBold,
          )
        }
        if (idx < capabilities.lastIndex) {
          HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
        }
      }

      Spacer(modifier = Modifier.height(2.dp))
      Button(
        onClick = onOpenPermissions,
        modifier = Modifier.fillMaxWidth().testTag("open_permissions_from_controls_btn"),
        shape = RoundedCornerShape(12.dp),
      ) {
        Icon(
          imageVector = Icons.Outlined.Security,
          contentDescription = null,
          modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text("Manage Permissions & Access")
      }
    }
  }
}

@Composable
fun AboutReleaseCard(
  onReplayWalkthrough: () -> Unit = {},
) {
  val isDebug = BuildConfig.DEBUG
  val channelLabel = if (isDebug) "Debug Build" else "Production Release"
  val accentColor = if (isDebug) AmberAccent else EmeraldOnline

  OutlinedCard(
    modifier = Modifier.fillMaxWidth().testTag("about_release_card"),
    shape = RoundedCornerShape(18.dp),
    colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
  ) {
    Box(
      modifier =
        Modifier.fillMaxWidth()
          .background(
            Brush.linearGradient(
              colors =
                listOf(
                  MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                  MaterialTheme.colorScheme.surface,
                )
            )
          )
          .padding(16.dp)
    ) {
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Icon(
              imageVector = Icons.Outlined.Verified,
              contentDescription = "Release status",
              tint = accentColor,
              modifier = Modifier.size(26.dp),
            )
            Column {
              Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
              )
              Text(
                text = stringResource(R.string.brand_credit),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
          Surface(
            shape = RoundedCornerShape(999.dp),
            color = accentColor.copy(alpha = 0.15f),
            border = BorderStroke(1.dp, accentColor.copy(alpha = 0.45f)),
          ) {
            Text(
              text = channelLabel,
              style = MaterialTheme.typography.labelSmall,
              color = accentColor,
              fontWeight = FontWeight.SemiBold,
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            )
          }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        AboutMetaRow("Version", "v${BuildConfig.VERSION_NAME}")
        AboutMetaRow("Build Code", "${BuildConfig.VERSION_CODE}")
        AboutMetaRow(stringResource(R.string.label_website), stringResource(R.string.brand_website))
        AboutMetaRow("Release Track", "Production (Permanent Upload Keystore)")

        FilledTonalButton(
          onClick = onReplayWalkthrough,
          modifier =
            Modifier.fillMaxWidth()
              .heightIn(min = 48.dp)
              .testTag("about_replay_walkthrough_button"),
        ) {
          Icon(
            imageVector = Icons.Outlined.PlayCircle,
            contentDescription = stringResource(R.string.action_replay_walkthrough),
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text(
            text = stringResource(R.string.action_replay_walkthrough),
            fontWeight = FontWeight.SemiBold,
          )
        }

        Surface(
          shape = RoundedCornerShape(12.dp),
          color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.65f),
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.Top,
          ) {
            Icon(
              imageVector = Icons.Outlined.Info,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(18.dp),
            )
            Text(
              text =
                "Release builds are signed via your configured upload keystore (KEYSTORE_PATH / my-upload-key.jks). Keep the same keystore for all future updates so devices upgrade smoothly without uninstalling.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }
    }
  }
}

@Composable
fun OptionalGeminiAssistantCard(
  geminiEnabled: Boolean,
  onToggleGemini: (Boolean) -> Unit,
  firebaseDiag: com.example.FirebaseInitDiagnostic? = null,
) {
  OutlinedCard(
    modifier = Modifier.fillMaxWidth().testTag("gemini_assistant_settings_card"),
    shape = RoundedCornerShape(18.dp),
    colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          modifier = Modifier.weight(1f),
        ) {
          Icon(
            imageVector = Icons.Outlined.AutoAwesome,
            contentDescription = null,
            tint = if (geminiEnabled) EmeraldOnline else MaterialTheme.colorScheme.primary,
          )
          Column {
            Text(
              text = stringResource(R.string.section_ai_assistant),
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.SemiBold,
            )
            Text(
              text = if (geminiEnabled) "ON • Assistant tab visible in Web UI" else "OFF • 100% local / zero AI calls",
              style = MaterialTheme.typography.bodySmall,
              color = if (geminiEnabled) EmeraldOnline else MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
        Switch(
          checked = geminiEnabled,
          onCheckedChange = onToggleGemini,
          modifier = Modifier.testTag("gemini_enabled_switch"),
        )
      }
      if (firebaseDiag != null) {
        val ready = firebaseDiag.firebaseInitialized && firebaseDiag.appCheckInstalled
        Surface(
          shape = RoundedCornerShape(10.dp),
          color =
            if (ready) EmeraldOnline.copy(alpha = 0.12f)
            else MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f),
          border =
            BorderStroke(
              1.dp,
              if (ready) EmeraldOnline.copy(alpha = 0.45f)
              else MaterialTheme.colorScheme.error.copy(alpha = 0.45f),
            ),
          modifier = Modifier.fillMaxWidth().testTag("gemini_firebase_status_banner"),
        ) {
          Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
          ) {
            Text(
              text =
                if (ready) "Firebase AI Ready • gemini-4-hydrogen (+ flash-lite fallback)"
                else "Firebase AI: ${firebaseDiag.statusLabel}",
              style = MaterialTheme.typography.labelMedium,
              fontWeight = FontWeight.SemiBold,
              color = if (ready) EmeraldOnline else MaterialTheme.colorScheme.onErrorContainer,
            )
            if (!ready && firebaseDiag.errorDetail.isNotBlank()) {
              Text(
                text = firebaseDiag.errorDetail,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
              )
            }
          }
        }
      }
      Text(
        text = stringResource(R.string.desc_gemini_enabled),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.6f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
      ) {
        Text(
          text =
            "Includes dedicated Chat and Actions sub-tabs in the Web UI. Actions can control flashlight, volume, brightness, ringer, apps, alerts, clipboard, speech, drives, and files. Destructive or external actions always require single-use confirmation.",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.padding(10.dp),
        )
      }
    }
  }
}

@Composable
fun StorageDrivesStatusCard(
  volumes: List<StorageVolumeInfo>,
  onRefresh: () -> Unit,
  allFilesGranted: Boolean = true,
  activeRootDir: File? = null,
  onGrantAllFilesAccess: (() -> Unit)? = null,
  onGrantSafDrive: ((StorageVolumeInfo?) -> Unit)? = null,
  onRevokeSafDrive: ((StorageVolumeInfo) -> Unit)? = null,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val benchmarks by ExternalDriveTelemetryManager.benchmarks.collectAsStateWithLifecycle()
  val benchmarkHistory by ExternalDriveTelemetryManager.benchmarkHistory.collectAsStateWithLifecycle()
  val temperatures by ExternalDriveTelemetryManager.temperatures.collectAsStateWithLifecycle()

  val scanTargetDir =
    remember(activeRootDir, volumes) {
      activeRootDir?.takeIf { it.exists() } ?: volumes.firstOrNull { it.readable && it.rootDir != null }?.rootDir
    }
  var breakdownSnapshot by remember { mutableStateOf<StorageBreakdownSnapshot?>(null) }
  var isBreakdownScanning by remember { mutableStateOf(false) }
  var scanNonce by remember { mutableIntStateOf(0) }
  var showCleanupWizard by remember { mutableStateOf(false) }

  LaunchedEffect(volumes) {
    withContext(Dispatchers.IO) {
      ExternalDriveTelemetryManager.refreshTemperaturesForVolumes(context, volumes)
    }
  }

  LaunchedEffect(scanTargetDir, scanNonce) {
    val target = scanTargetDir ?: return@LaunchedEffect
    isBreakdownScanning = true
    val result =
      withContext(Dispatchers.IO) {
        StorageBreakdownAnalyzer.analyze(
          rootDir = target,
          rootLabel = target.name.ifBlank { "Shared Root" },
        )
      }
    breakdownSnapshot = result
    isBreakdownScanning = false
  }
  OutlinedCard(
    modifier = Modifier.fillMaxWidth().testTag("storage_drives_card"),
    shape = RoundedCornerShape(18.dp),
    colors = CardDefaults.outlinedCardColors(
      containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "Storage Drives (OTG & SD)",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
          )
          Text(
            text = "${volumes.count { it.readable }} ready • ${volumes.size} detected",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        TextButton(
          onClick = onRefresh,
          modifier = Modifier.minimumInteractiveComponentSize().testTag("refresh_drives_button"),
        ) {
          Icon(
            imageVector = Icons.Outlined.Refresh,
            contentDescription = "Refresh drives",
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(4.dp))
          Text("Refresh")
        }
      }
      if (onGrantSafDrive != null) {
        FilledTonalButton(
          onClick = { onGrantSafDrive(null) },
          modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("drives_grant_saf_button"),
        ) {
          Icon(
            imageVector = Icons.Outlined.Usb,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text(stringResource(R.string.action_grant_saf_drive))
        }
      }
      OutlinedButton(
        onClick = { showCleanupWizard = true },
        modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("drives_cleanup_wizard_button"),
      ) {
        Icon(
          imageVector = Icons.Outlined.CleaningServices,
          contentDescription = null,
          modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(stringResource(R.string.cleanup_wizard_title))
      }
      if (!allFilesGranted && onGrantAllFilesAccess != null) {
        OutlinedButton(
          onClick = onGrantAllFilesAccess,
          modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("drives_grant_storage_button"),
        ) {
          Text("Grant All Files Access for OTG & SD")
        }
      }
      if (volumes.isEmpty()) {
        Text(
          text = "No storage volumes detected yet. Tap Refresh or plug in a USB OTG drive / SD card.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      } else {
        volumes.forEachIndexed { idx, vol ->
          val icon =
            when (vol.type) {
              StorageVolumeType.USB_OTG -> Icons.Outlined.Usb
              StorageVolumeType.SD_CARD -> Icons.Outlined.SdCard
              StorageVolumeType.INTERNAL -> Icons.Outlined.Storage
            }
          val badgeColor =
            when {
              !vol.readable -> AmberAccent
              vol.writable -> EmeraldOnline
              else -> AmberAccent
            }
          val badgeText =
            when {
              !vol.readable && vol.mountState == "detached" -> "Disconnected"
              !vol.readable && vol.mountState == "attached" -> "Permission Needed"
              !vol.readable -> "Access Needed"
              vol.hasSafGrant && vol.accessSource == "saf" && vol.writable -> "SAF • Read / Write"
              vol.hasSafGrant && vol.accessSource == "saf" -> "SAF • Read-Only"
              vol.writable -> "Read / Write"
              else -> "Read-Only"
            }
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Icon(
              imageVector = icon,
              contentDescription = vol.type.name,
              tint = if (vol.readable) MaterialTheme.colorScheme.primary else AmberAccent,
              modifier = Modifier.size(22.dp),
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(
                  text = vol.label,
                  style = MaterialTheme.typography.bodyMedium,
                  fontWeight = FontWeight.Medium,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                  modifier = Modifier.weight(1f),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                  text = badgeText,
                  style = MaterialTheme.typography.labelSmall,
                  color = badgeColor,
                  fontWeight = FontWeight.SemiBold,
                )
              }
              if (vol.totalBytes > 0L) {
                Text(
                  text =
                    "${DeviceStats.formatBytes(vol.freeBytes)} free of ${DeviceStats.formatBytes(vol.totalBytes)} (${vol.freePercent}% free)",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                LinearProgressIndicator(
                  progress = { (vol.usedPercent / 100f).coerceIn(0f, 1f) },
                  modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)),
                )
              }
              if (vol.type != StorageVolumeType.INTERNAL && vol.readable) {
                ExternalDriveTelemetryPanel(
                  volume = vol,
                  temperature = temperatures[vol.id],
                  benchmark = benchmarks[vol.id],
                  history = benchmarkHistory[vol.id].orEmpty(),
                  onClearHistory = {
                    ExternalDriveTelemetryManager.clearHistory(context, vol.id)
                  },
                  onRunBenchmark = {
                    scope.launch {
                      ExternalDriveTelemetryManager.runBenchmark(context, vol)
                    }
                  },
                )
              }
              if (vol.accessHint.isNotBlank()) {
                Text(
                  text = vol.accessHint,
                  style = MaterialTheme.typography.labelSmall,
                  color = AmberAccent,
                )
              }
              if (!vol.readable && !vol.hasSafGrant && vol.type != StorageVolumeType.INTERNAL && onGrantSafDrive != null) {
                OutlinedButton(
                  onClick = { onGrantSafDrive(vol) },
                  modifier = Modifier.minimumInteractiveComponentSize().testTag("drive_grant_saf_${vol.id}"),
                ) {
                  Text(stringResource(R.string.action_grant_access_short))
                }
              } else if (vol.hasSafGrant && vol.accessSource == "saf" && onRevokeSafDrive != null) {
                TextButton(
                  onClick = { onRevokeSafDrive(vol) },
                  modifier = Modifier.minimumInteractiveComponentSize().testTag("drive_revoke_saf_${vol.id}"),
                ) {
                  Text(stringResource(R.string.action_revoke_saf_access))
                }
              }
            }
          }
          if (idx < volumes.lastIndex) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
          }
        }
      }
      if (scanTargetDir != null) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
        StorageBreakdownChartCard(
          snapshot = breakdownSnapshot,
          isScanning = isBreakdownScanning,
          onRescan = { scanNonce++ },
        )
      }
    }
  }
  if (showCleanupWizard) {
    StorageCleanupWizardDialog(
      volumes = volumes,
      onDismiss = { showCleanupWizard = false },
      onCleanupCompleted = {
        onRefresh()
        scanNonce++
      },
    )
  }
}

@Composable
fun RemovableDriveAccessBanner(
  volume: StorageVolumeInfo,
  onGrantAccess: () -> Unit,
) {
  OutlinedCard(
    modifier = Modifier.fillMaxWidth().testTag("removable_drive_access_banner"),
    shape = RoundedCornerShape(16.dp),
    colors = CardDefaults.outlinedCardColors(
      containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
    ),
    border = BorderStroke(1.dp, AmberAccent.copy(alpha = 0.55f)),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Icon(
        imageVector =
          if (volume.type == StorageVolumeType.SD_CARD) Icons.Outlined.SdCard else Icons.Outlined.Usb,
        contentDescription = null,
        tint = AmberAccent,
        modifier = Modifier.size(22.dp),
      )
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text = stringResource(R.string.saf_banner_title_format, volume.label),
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.SemiBold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = stringResource(R.string.saf_banner_subtitle),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      Button(
        onClick = onGrantAccess,
        modifier = Modifier.minimumInteractiveComponentSize().testTag("overview_grant_saf_button"),
      ) {
        Text(stringResource(R.string.action_grant_access_short))
      }
    }
  }
}

@Composable
private fun AboutMetaRow(label: String, value: String) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Text(
      text = value,
      style = MaterialTheme.typography.labelMedium,
      color = MaterialTheme.colorScheme.onSurface,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}
