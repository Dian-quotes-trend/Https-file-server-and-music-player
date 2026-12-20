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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.MainUiState
import com.example.R
import com.example.ui.theme.AmberAccent
import com.example.ui.theme.EmeraldOnline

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
fun AboutReleaseCard() {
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
        AboutMetaRow("Package ID", BuildConfig.APPLICATION_ID)
        AboutMetaRow("Release Track", "Production (Permanent Upload Keystore)")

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
