package com.example.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Thermostat
import androidx.compose.material.icons.outlined.Vibration
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.DeviceStats
import com.example.R
import com.example.ServerRuntimeState
import com.example.ServerStatus
import com.example.lanfilebox.HostUtilitiesStatus
import com.example.ui.theme.AmberAccent
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.RoseError
import java.util.Locale

@Composable
fun RemoteHostAlertBanner(
  title: String,
  message: String,
  time: String,
  onDismiss: () -> Unit,
) {
  ElevatedCard(
    modifier = Modifier.fillMaxWidth().testTag("remote_host_alert_banner"),
    shape = RoundedCornerShape(16.dp),
    colors = CardDefaults.elevatedCardColors(
      containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
    ),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(14.dp),
      horizontalArrangement = Arrangement.spacedBy(12.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Icon(
        imageVector = Icons.Outlined.NotificationsActive,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
      )
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(
          text = buildString {
            append(title.ifBlank { "Remote Alert" })
            if (time.isNotBlank()) append(" • $time")
          },
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onPrimaryContainer,
        )
        Text(
          text = message,
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onPrimaryContainer,
        )
      }
      Button(
        onClick = onDismiss,
        colors = ButtonDefaults.buttonColors(
          containerColor = MaterialTheme.colorScheme.primary,
        ),
        modifier = Modifier.testTag("dismiss_host_alert_button"),
      ) {
        Text(stringResource(R.string.action_dismiss))
      }
    }
  }
}

@Composable
fun ExtendedTelemetrySection(
  stats: DeviceStats,
  runtime: ServerRuntimeState,
) {
  HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)

  Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(
          imageVector = Icons.Outlined.Memory,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.size(18.dp),
        )
        Text(
          text = "RAM: ${stats.formattedRamSummary()}",
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      Text(
        text = "${stats.ramUsedPercent}%",
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.secondary,
      )
    }
    LinearProgressIndicator(
      progress = { (stats.ramUsedPercent / 100f).coerceIn(0f, 1f) },
      modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(999.dp)),
    )
  }

  HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)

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
        imageVector = Icons.Outlined.Wifi,
        contentDescription = null,
        tint = if (stats.wifiConnected) EmeraldOnline else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(18.dp),
      )
      Text(
        text = stats.formattedWifiSummary(),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
    if (stats.wifiConnected) {
      Surface(
        shape = RoundedCornerShape(8.dp),
        color = EmeraldOnline.copy(alpha = 0.14f),
      ) {
        Text(
          text = "${stats.wifiSignalLevel}/4 bars",
          style = MaterialTheme.typography.labelSmall,
          color = EmeraldOnline,
          modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        )
      }
    }
  }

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
        imageVector = Icons.Outlined.Thermostat,
        contentDescription = null,
        tint =
          if (stats.batteryTempC >= 42f || stats.thermalStatus == "Hot" || stats.thermalStatus == "Critical") {
            RoseError
          } else {
            MaterialTheme.colorScheme.onSurfaceVariant
          },
        modifier = Modifier.size(18.dp),
      )
      val tempText =
        if (stats.batteryTempC > 0f) String.format(Locale.US, "%.1f°C", stats.batteryTempC)
        else "--°C"
      val voltText =
        if (stats.batteryVoltageMv > 0) String.format(Locale.US, "%.2fV", stats.batteryVoltageMv / 1000f)
        else "--V"
      Text(
        text = "$tempText • $voltText • ${stats.batteryHealth}",
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
    Surface(
      shape = RoundedCornerShape(8.dp),
      color =
        if (stats.thermalStatus == "Nominal" || stats.thermalStatus == "Normal") {
          EmeraldOnline.copy(alpha = 0.14f)
        } else {
          AmberAccent.copy(alpha = 0.16f)
        },
    ) {
      Text(
        text = "Thermal: ${stats.thermalStatus}",
        style = MaterialTheme.typography.labelSmall,
        color =
          if (stats.thermalStatus == "Nominal" || stats.thermalStatus == "Normal") EmeraldOnline
          else AmberAccent,
        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
      )
    }
  }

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
        imageVector = Icons.Outlined.Schedule,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(18.dp),
      )
      val serverUptime =
        if (runtime.status == ServerStatus.RUNNING) DeviceStats.formatDuration(runtime.currentUptimeMs())
        else "Stopped"
      Text(
        text = "Device ${DeviceStats.formatDuration(stats.deviceUptimeMs)} • Server $serverUptime",
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
    Spacer(modifier = Modifier.width(8.dp))
    Text(
      text = "${DeviceStats.formatBytes(runtime.bytesServed)} served",
      style = MaterialTheme.typography.labelMedium,
      color = MaterialTheme.colorScheme.primary,
    )
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HostRingerAndVolumeSection(
  utilities: HostUtilitiesStatus,
  onAdjustVolume: (stream: String, delta: Int) -> Unit,
  onSetRingerMode: (mode: String) -> Unit,
) {
  HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)

  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Text(
      text = "Volumes & Ringer Mode",
      style = MaterialTheme.typography.titleSmall,
      fontWeight = FontWeight.SemiBold,
    )

    StreamVolumeStepperRow(
      label = "Media",
      percent = utilities.mediaVolumePercent,
      onDecrease = { onAdjustVolume("media", -1) },
      onIncrease = { onAdjustVolume("media", 1) },
      minusTag = "media_vol_down_button",
      plusTag = "media_vol_up_button",
    )

    StreamVolumeStepperRow(
      label = "Ringtone",
      percent = utilities.ringVolumePercent,
      onDecrease = { onAdjustVolume("ring", -1) },
      onIncrease = { onAdjustVolume("ring", 1) },
      minusTag = "ring_vol_down_button",
      plusTag = "ring_vol_up_button",
    )

    StreamVolumeStepperRow(
      label = "Alarm",
      percent = utilities.alarmVolumePercent,
      onDecrease = { onAdjustVolume("alarm", -1) },
      onIncrease = { onAdjustVolume("alarm", 1) },
      minusTag = "alarm_vol_down_button",
      plusTag = "alarm_vol_up_button",
    )

    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      FilterChip(
        selected = utilities.ringerMode == "normal",
        onClick = { onSetRingerMode("normal") },
        label = { Text("Normal") },
        leadingIcon = {
          Icon(
            imageVector = Icons.Outlined.VolumeUp,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
          )
        },
        modifier = Modifier.testTag("ringer_normal_chip"),
      )
      FilterChip(
        selected = utilities.ringerMode == "vibrate",
        onClick = { onSetRingerMode("vibrate") },
        label = { Text("Vibrate") },
        leadingIcon = {
          Icon(
            imageVector = Icons.Outlined.Vibration,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
          )
        },
        modifier = Modifier.testTag("ringer_vibrate_chip"),
      )
      FilterChip(
        selected = utilities.ringerMode == "silent",
        onClick = { onSetRingerMode("silent") },
        label = { Text("Silent") },
        leadingIcon = {
          Icon(
            imageVector = Icons.Outlined.NotificationsOff,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
          )
        },
        modifier = Modifier.testTag("ringer_silent_chip"),
      )
    }

    if (!utilities.dndPolicyGranted) {
      Text(
        text = "Grant Do Not Disturb Access below to allow switching Ringer Mode to Silent.",
        style = MaterialTheme.typography.labelSmall,
        color = AmberAccent,
      )
    }
  }
}

@Composable
private fun StreamVolumeStepperRow(
  label: String,
  percent: Int,
  onDecrease: () -> Unit,
  onIncrease: () -> Unit,
  minusTag: String,
  plusTag: String,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = "$label: $percent%",
      style = MaterialTheme.typography.bodyMedium,
      modifier = Modifier.weight(1f),
    )
    Row(verticalAlignment = Alignment.CenterVertically) {
      IconButton(
        onClick = onDecrease,
        modifier = Modifier.testTag(minusTag),
      ) {
        Icon(
          imageVector = Icons.Outlined.Remove,
          contentDescription = "Decrease $label volume",
        )
      }
      IconButton(
        onClick = onIncrease,
        modifier = Modifier.testTag(plusTag),
      ) {
        Icon(
          imageVector = Icons.Outlined.Add,
          contentDescription = "Increase $label volume",
        )
      }
    }
  }
}
