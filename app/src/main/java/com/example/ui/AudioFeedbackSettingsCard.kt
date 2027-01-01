package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.VolumeMute
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.lanfilebox.AudioFeedbackManager
import com.example.lanfilebox.AudioFeedbackSettings
import com.example.lanfilebox.AudioFeedbackType

/**
 * Settings card for configurable audio feedback and subtle sound effects.
 * Allows users to toggle sound effects globally, adjust volume, and configure
 * individual audio alerts for file uploads, downloads, connection events, and server status.
 */
@Composable
fun AudioFeedbackSettingsCard(
  modifier: Modifier = Modifier,
  onShowMessage: ((String) -> Unit)? = null,
) {
  val context = LocalContext.current
  val settings by AudioFeedbackManager.settings.collectAsStateWithLifecycle()

  val iconTint by animateColorAsState(
    targetValue = if (settings.enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
    animationSpec = tween(durationMillis = 250),
    label = "audio_icon_tint",
  )

  OutlinedCard(
    shape = RoundedCornerShape(18.dp),
    colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
    modifier = modifier.fillMaxWidth().testTag("audio_feedback_settings_card"),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(18.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      // Header: Title, Description, and Master Switch
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Surface(
          shape = CircleShape,
          color = iconTint.copy(alpha = 0.12f),
          modifier = Modifier.size(44.dp),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = if (settings.enabled) Icons.Outlined.VolumeUp else Icons.Outlined.VolumeMute,
              contentDescription = stringResource(R.string.audio_feedback_title),
              tint = iconTint,
              modifier = Modifier.size(24.dp),
            )
          }
        }

        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = stringResource(R.string.audio_feedback_title),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
          )
          Text(
            text = stringResource(R.string.audio_feedback_desc),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }

        Switch(
          checked = settings.enabled,
          onCheckedChange = { checked ->
            AudioFeedbackManager.updateSettings(context, settings.copy(enabled = checked))
            onShowMessage?.invoke(if (checked) "Sound effects enabled" else "Sound effects muted")
          },
          modifier = Modifier.testTag("audio_feedback_master_toggle"),
          colors = SwitchDefaults.colors(
            checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
            checkedTrackColor = MaterialTheme.colorScheme.primary,
          ),
        )
      }

      // Volume & Sub-Toggles (only visible when master toggle is enabled)
      AnimatedVisibility(visible = settings.enabled) {
        Column(
          modifier = Modifier.fillMaxWidth(),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          HorizontalDivider(
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
            thickness = 1.dp,
          )

          // Volume Slider
          Column(modifier = Modifier.fillMaxWidth()) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = stringResource(R.string.audio_feedback_volume_label),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
              )
              Text(
                text = "${settings.volumePercent}%",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
              )
            }

            Slider(
              value = settings.volumePercent.toFloat(),
              onValueChange = { newVal ->
                val intVal = newVal.toInt().coerceIn(0, 100)
                if (intVal != settings.volumePercent) {
                  AudioFeedbackManager.updateSettings(context, settings.copy(volumePercent = intVal))
                }
              },
              onValueChangeFinished = {
                // Play subtle preview at the new volume
                AudioFeedbackManager.play(context, AudioFeedbackType.FILE_UPLOAD_COMPLETE, forcePreview = true)
              },
              valueRange = 0f..100f,
              modifier = Modifier.fillMaxWidth().testTag("audio_feedback_volume_slider"),
              colors = SliderDefaults.colors(
                thumbColor = MaterialTheme.colorScheme.primary,
                activeTrackColor = MaterialTheme.colorScheme.primary,
                inactiveTrackColor = MaterialTheme.colorScheme.surfaceVariant,
              ),
            )
          }

          Text(
            text = stringResource(R.string.audio_feedback_events_section),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            letterSpacing = 1.2.sp,
          )

          // Event 1: File Uploads
          AudioEventRow(
            icon = Icons.Outlined.CloudUpload,
            title = stringResource(R.string.audio_upload_sound_title),
            subtitle = stringResource(R.string.audio_upload_sound_desc),
            enabled = settings.uploadSoundEnabled,
            switchTag = "audio_upload_sound_toggle",
            playTag = "audio_test_upload_btn",
            onToggle = { checked ->
              AudioFeedbackManager.updateSettings(context, settings.copy(uploadSoundEnabled = checked))
            },
            onPlaySample = {
              AudioFeedbackManager.play(context, AudioFeedbackType.FILE_UPLOAD_COMPLETE, forcePreview = true)
            },
          )

          // Event 2: File Downloads
          AudioEventRow(
            icon = Icons.Outlined.CloudDownload,
            title = stringResource(R.string.audio_download_sound_title),
            subtitle = stringResource(R.string.audio_download_sound_desc),
            enabled = settings.downloadSoundEnabled,
            switchTag = "audio_download_sound_toggle",
            playTag = "audio_test_download_btn",
            onToggle = { checked ->
              AudioFeedbackManager.updateSettings(context, settings.copy(downloadSoundEnabled = checked))
            },
            onPlaySample = {
              AudioFeedbackManager.play(context, AudioFeedbackType.FILE_DOWNLOAD_COMPLETE, forcePreview = true)
            },
          )

          // Event 3: Connection Alerts
          AudioEventRow(
            icon = Icons.Outlined.Devices,
            title = stringResource(R.string.audio_connection_sound_title),
            subtitle = stringResource(R.string.audio_connection_sound_desc),
            enabled = settings.connectionSoundEnabled,
            switchTag = "audio_connection_sound_toggle",
            playTag = "audio_test_connection_btn",
            onToggle = { checked ->
              AudioFeedbackManager.updateSettings(context, settings.copy(connectionSoundEnabled = checked))
            },
            onPlaySample = {
              AudioFeedbackManager.play(context, AudioFeedbackType.CLIENT_CONNECTED, forcePreview = true)
            },
          )

          // Event 4: Server Status
          AudioEventRow(
            icon = Icons.Outlined.Dns,
            title = stringResource(R.string.audio_server_sound_title),
            subtitle = stringResource(R.string.audio_server_sound_desc),
            enabled = settings.serverStatusSoundEnabled,
            switchTag = "audio_server_sound_toggle",
            playTag = "audio_test_server_btn",
            onToggle = { checked ->
              AudioFeedbackManager.updateSettings(context, settings.copy(serverStatusSoundEnabled = checked))
            },
            onPlaySample = {
              AudioFeedbackManager.play(context, AudioFeedbackType.SERVER_STATUS, forcePreview = true)
            },
          )
        }
      }

      // Muted hint message when master toggle is off
      AnimatedVisibility(visible = !settings.enabled) {
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(
              imageVector = Icons.Outlined.VolumeMute,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.size(16.dp),
            )
            Text(
              text = stringResource(R.string.audio_feedback_muted_hint),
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
private fun AudioEventRow(
  icon: ImageVector,
  title: String,
  subtitle: String,
  enabled: Boolean,
  switchTag: String,
  playTag: String,
  onToggle: (Boolean) -> Unit,
  onPlaySample: () -> Unit,
) {
  Row(
    modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Icon(
      imageVector = icon,
      contentDescription = null,
      tint = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
      modifier = Modifier.size(20.dp),
    )

    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = title,
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = FontWeight.SemiBold,
        color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Text(
        text = subtitle,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }

    // Play sample preview button with built-in minimum 48dp touch target
    IconButton(
      onClick = onPlaySample,
      modifier = Modifier.testTag(playTag),
    ) {
      Icon(
        imageVector = Icons.Outlined.PlayArrow,
        contentDescription = "${stringResource(R.string.audio_play_sample)} $title",
        tint = MaterialTheme.colorScheme.primary,
        modifier = Modifier.size(20.dp),
      )
    }

    Switch(
      checked = enabled,
      onCheckedChange = onToggle,
      modifier = Modifier.testTag(switchTag),
      colors = SwitchDefaults.colors(
        checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
        checkedTrackColor = MaterialTheme.colorScheme.primary,
      ),
    )
  }
}
