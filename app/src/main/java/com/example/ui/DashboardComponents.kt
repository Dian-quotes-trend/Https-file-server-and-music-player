package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccessibilityNew
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.BatteryStd
import androidx.compose.material.icons.outlined.BrightnessHigh
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.FastForward
import androidx.compose.material.icons.outlined.FastRewind
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.FlashlightOff
import androidx.compose.material.icons.outlined.FlashlightOn
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.OpenInBrowser
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.PowerSettingsNew
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.RepeatOne
import androidx.compose.material.icons.outlined.ScreenLockPortrait
import androidx.compose.material.icons.outlined.SdStorage
import androidx.compose.material.icons.outlined.SettingsEthernet
import androidx.compose.material.icons.outlined.Shuffle
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.SkipPrevious
import androidx.compose.material.icons.outlined.Sms
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Vibration
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.runtime.DisposableEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.FsiScheduler
import com.example.HttpFileServerService
import com.example.ServerPreferences
import kotlin.math.roundToInt
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.DeviceStats
import com.example.MainUiState
import com.example.QrCodeGenerator
import com.example.R
import com.example.RootPreset
import com.example.ServerRuntimeState
import com.example.ServerStatus
import com.example.lanfilebox.HostAudioStatus
import com.example.lanfilebox.HostPlaybackState
import com.example.lanfilebox.HostUtilitiesStatus
import com.example.lanfilebox.ShareLinkEntry
import com.example.lanfilebox.RepeatMode as AudioRepeatMode
import com.example.ui.theme.AmberAccent
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.RoseError

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ServerHeroCard(
  uiState: MainUiState,
  onToggleServer: () -> Unit,
  onRestartServer: () -> Unit,
  onCopyUrl: (String) -> Unit,
  onOpenLocalBrowser: (String) -> Unit,
  onToggleQr: () -> Unit,
) {
  val runtime = uiState.runtime
  val isRunning = runtime.status == ServerStatus.RUNNING
  val isError = runtime.status == ServerStatus.ERROR
  val displayUrl = uiState.activeDisplayUrl

  val infiniteTransition = rememberInfiniteTransition(label = "statusPulse")
  val pulseAlpha by
    infiniteTransition.animateFloat(
      initialValue = 0.35f,
      targetValue = 1f,
      animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
      label = "pulseAlpha",
    )

  val statusColor =
    when (runtime.status) {
      ServerStatus.RUNNING -> EmeraldOnline
      ServerStatus.STARTING -> AmberAccent
      ServerStatus.ERROR -> RoseError
      ServerStatus.STOPPED -> MaterialTheme.colorScheme.onSurfaceVariant
    }

  val statusLabel =
    when (runtime.status) {
      ServerStatus.RUNNING -> stringResource(R.string.status_running)
      ServerStatus.STARTING -> stringResource(R.string.status_starting)
      ServerStatus.ERROR -> stringResource(R.string.status_error)
      ServerStatus.STOPPED -> stringResource(R.string.status_stopped)
    }

  ElevatedCard(
    modifier = Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(20.dp),
    colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
  ) {
    Column(modifier = Modifier.fillMaxWidth()) {
      Box(
        modifier =
          Modifier.fillMaxWidth()
            .background(
              Brush.linearGradient(
                colors =
                  listOf(
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                    MaterialTheme.colorScheme.secondary.copy(alpha = 0.08f),
                  )
              )
            )
            .padding(20.dp)
      ) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Box(
                modifier =
                  Modifier.size(12.dp)
                    .clip(CircleShape)
                    .background(statusColor.copy(alpha = if (isRunning) pulseAlpha else 1f))
              )
              Text(
                text = statusLabel,
                style = MaterialTheme.typography.titleMedium,
                color = statusColor,
                fontWeight = FontWeight.Bold,
              )
            }

            if (isRunning) {
              Surface(
                shape = RoundedCornerShape(999.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
              ) {
                Text(
                  text = "${runtime.requestsHandled} reqs",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onPrimaryContainer,
                  modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                )
              }
            }
          }

          Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(modifier = Modifier.padding(14.dp)) {
              Text(
                text = if (isRunning) "WEB PORTAL URL" else "PREVIEW LAN URL",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              Spacer(modifier = Modifier.height(4.dp))
              Text(
                text = displayUrl,
                style =
                  MaterialTheme.typography.titleLarge.copy(
                    fontFamily = MaterialTheme.typography.labelMedium.fontFamily
                  ),
                color = MaterialTheme.colorScheme.primary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
              )
              if (uiState.discoveredIps.size > 1) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                  text =
                    "Other interfaces: " +
                      uiState.discoveredIps.drop(1).joinToString(", ") {
                        "${uiState.activeDisplayScheme}://$it:${uiState.activeDisplayPort}"
                      },
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
          }

          if (isError && !runtime.errorMessage.isNullOrBlank()) {
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = RoseError.copy(alpha = 0.12f),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Text(
                text = runtime.errorMessage,
                style = MaterialTheme.typography.bodyMedium,
                color = RoseError,
                modifier = Modifier.padding(12.dp),
              )
            }
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Button(
              onClick = onToggleServer,
              modifier = Modifier.weight(1f).testTag("server_toggle_button"),
              colors =
                ButtonDefaults.buttonColors(
                  containerColor =
                    if (isRunning) RoseError else MaterialTheme.colorScheme.primary
                ),
            ) {
              Icon(
                imageVector = if (isRunning) Icons.Outlined.Stop else Icons.Outlined.PlayArrow,
                contentDescription = null,
              )
              Spacer(modifier = Modifier.width(6.dp))
              Text(
                text =
                  if (isRunning) stringResource(R.string.action_stop_server)
                  else stringResource(R.string.action_start_server)
              )
            }

            if (isRunning) {
              OutlinedButton(
                onClick = onRestartServer,
                modifier = Modifier.testTag("restart_server_button"),
              ) {
                Icon(imageVector = Icons.Outlined.Refresh, contentDescription = null)
                Spacer(modifier = Modifier.width(4.dp))
                Text(text = "Restart")
              }
            }
          }

          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            OutlinedButton(
              onClick = { onCopyUrl(displayUrl) },
              modifier = Modifier.testTag("copy_url_button"),
            ) {
              Icon(
                imageVector = Icons.Outlined.ContentCopy,
                contentDescription = stringResource(R.string.cd_copy_url),
                modifier = Modifier.size(18.dp),
              )
              Spacer(modifier = Modifier.width(6.dp))
              Text(stringResource(R.string.action_copy_url))
            }

            OutlinedButton(
              onClick = onToggleQr,
              modifier = Modifier.testTag("qr_toggle_button"),
            ) {
              Icon(
                imageVector = Icons.Outlined.QrCode2,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
              )
              Spacer(modifier = Modifier.width(6.dp))
              Text(
                if (uiState.showQrCode) stringResource(R.string.action_hide_qr)
                else stringResource(R.string.action_show_qr)
              )
            }

            if (isRunning) {
              OutlinedButton(
                onClick = { onOpenLocalBrowser("${runtime.urlScheme}://127.0.0.1:${runtime.port}") },
                modifier = Modifier.testTag("open_local_button"),
              ) {
                Icon(
                  imageVector = Icons.Outlined.OpenInBrowser,
                  contentDescription = null,
                  modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.action_open_browser))
              }
            }
          }

          AnimatedVisibility(visible = uiState.showQrCode) {
            QrCodePanel(url = displayUrl)
          }

          if (isRunning) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              StatusMiniPill(
                label = if (runtime.wakeLockHeld) "CPU Lock ON" else "CPU Lock OFF",
                active = runtime.wakeLockHeld,
              )
              StatusMiniPill(
                label = if (runtime.wifiLockHeld) "Wi-Fi Lock ON" else "Wi-Fi Lock OFF",
                active = runtime.wifiLockHeld,
              )
              if (!runtime.lastActivity.isNullOrBlank()) {
                Text(
                  text = runtime.lastActivity,
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                  modifier = Modifier.weight(1f),
                )
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun StatusMiniPill(label: String, active: Boolean) {
  Surface(
    shape = RoundedCornerShape(8.dp),
    color =
      if (active) EmeraldOnline.copy(alpha = 0.14f)
      else MaterialTheme.colorScheme.surfaceVariant,
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall,
      color = if (active) EmeraldOnline else MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
    )
  }
}

@Composable
fun QrCodePanel(url: String) {
  val matrix = remember(url) { QrCodeGenerator.generate(url) }
  val qrDescription = stringResource(R.string.cd_qr_code)

  Row(
    modifier =
      Modifier.fillMaxWidth()
        .clip(RoundedCornerShape(14.dp))
        .background(MaterialTheme.colorScheme.surface)
        .border(1.dp, MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(14.dp))
        .padding(14.dp),
    horizontalArrangement = Arrangement.spacedBy(14.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Surface(
      shape = RoundedCornerShape(10.dp),
      color = Color.White,
      modifier = Modifier.size(116.dp),
    ) {
      Canvas(
        modifier =
          Modifier.size(116.dp)
            .padding(8.dp)
            .semantics { contentDescription = qrDescription }
      ) {
        val count = matrix.size
        val cell = size.width / count.toFloat()
        for (r in 0 until count) {
          for (c in 0 until count) {
            if (matrix.modules[r][c]) {
              drawRect(
                color = Color.Black,
                topLeft = Offset(c * cell, r * cell),
                size = Size(cell + 0.4f, cell + 0.4f),
              )
            }
          }
        }
      }
    }

    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
      Text(
        text = "Quick Connect",
        style = MaterialTheme.typography.titleMedium,
      )
      Text(
        text = "Type the URL above into any browser on a laptop, TV, tablet, or phone, or scan this QR code on the same Wi-Fi.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Composable
fun DeviceTelemetryCard(
  stats: DeviceStats,
  runtime: ServerRuntimeState = ServerRuntimeState(),
) {
  ElevatedCard(
    modifier = Modifier.fillMaxWidth().testTag("device_telemetry_card"),
    shape = RoundedCornerShape(18.dp),
    colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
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
        ) {
          Icon(
            imageVector =
              if (stats.isCharging) Icons.Outlined.BatteryChargingFull
              else Icons.Outlined.BatteryStd,
            contentDescription = null,
            tint = if (stats.batteryPercent <= 20) RoseError else EmeraldOnline,
          )
          Text(
            text = "Battery: ${stats.batteryPercent}%" + if (stats.isCharging) " (Charging)" else "",
            style = MaterialTheme.typography.titleMedium,
          )
        }
        Text(
          text = "${stats.usedPercent}% used",
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.primary,
        )
      }

      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Icon(
            imageVector = Icons.Outlined.SdStorage,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
          )
          Text(
            text = stats.formattedStorageSummary(),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        LinearProgressIndicator(
          progress = { (stats.usedPercent / 100f).coerceIn(0f, 1f) },
          modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(999.dp)),
        )
      }

      ExtendedTelemetrySection(stats = stats, runtime = runtime)
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ServerConfigCard(
  uiState: MainUiState,
  onPortChange: (String) -> Unit,
  onApplyPort: () -> Unit,
  onSelectBindIp: (String) -> Unit,
  onSelectRoot: (RootPreset) -> Unit,
  onToggleWildcardFallback: ((Boolean) -> Unit)? = null,
) {
  ElevatedCard(
    modifier = Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(18.dp),
    colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(
          imageVector = Icons.Outlined.SettingsEthernet,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
        )
        Text("Server Configuration", style = MaterialTheme.typography.titleMedium)
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Top,
      ) {
        OutlinedTextField(
          value = uiState.portInput,
          onValueChange = onPortChange,
          label = { Text(stringResource(R.string.label_port)) },
          isError = uiState.portError != null,
          supportingText = {
            Text(uiState.portError ?: "Range 1024–65535 (default 8080)")
          },
          singleLine = true,
          keyboardOptions =
            KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
          keyboardActions = KeyboardActions(onDone = { onApplyPort() }),
          modifier = Modifier.weight(1f).testTag("port_input"),
        )
        Button(
          onClick = onApplyPort,
          modifier = Modifier.padding(top = 6.dp).testTag("apply_port_button"),
        ) {
          Text(stringResource(R.string.action_apply_port))
        }
      }

      HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)

      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
          text = "Bind Interface / IP",
          style = MaterialTheme.typography.titleMedium,
        )
        val isWildcardSelected = uiState.settings.bindIp == com.example.ServerPreferences.BIND_ALL_INTERFACES
        val runtime = uiState.runtime
        val reachabilityLabel =
          if (runtime.status == com.example.ServerStatus.RUNNING) {
            if (runtime.isLanReachable) "LAN reachable at ${runtime.primaryUrl}" else "Localhost only (${runtime.primaryUrl})"
          } else {
            "Server stopped"
          }
        Text(
          text =
            if (isWildcardSelected) {
              "0.0.0.0 (All network interfaces)"
            } else {
              "Bound strictly to ${uiState.settings.bindIp}"
            },
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
          text = reachabilityLabel,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.testTag("bind_reachability_status"),
        )
        if (isWildcardSelected || runtime.isWildcardBind && runtime.status == com.example.ServerStatus.RUNNING) {
          Row(
            modifier =
              Modifier
                .fillMaxWidth()
                .background(
                  color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f),
                  shape = RoundedCornerShape(10.dp),
                )
                .padding(horizontal = 10.dp, vertical = 8.dp)
                .testTag("wildcard_bind_warning"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(
              imageVector = Icons.Outlined.WarningAmber,
              contentDescription = "Wildcard network binding warning",
              tint = MaterialTheme.colorScheme.onErrorContainer,
              modifier = Modifier.size(18.dp),
            )
            Text(
              text =
                if (runtime.wildcardFallbackActive) {
                  "Fallback active: listening on 0.0.0.0 because ${runtime.configuredBindIp} was unavailable."
                } else {
                  "Wildcard bind (0.0.0.0): reachable on all active interfaces. WhatsApp stays loopback-only."
                },
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onErrorContainer,
            )
          }
        }
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          FilterChip(
            selected = isWildcardSelected,
            onClick = { onSelectBindIp(com.example.ServerPreferences.BIND_ALL_INTERFACES) },
            label = { Text("All (0.0.0.0)") },
            modifier = Modifier.testTag("bind_ip_all"),
          )
          uiState.discoveredIps.forEach { ip ->
            FilterChip(
              selected = uiState.settings.bindIp == ip,
              onClick = { onSelectBindIp(ip) },
              label = { Text(ip) },
              modifier = Modifier.testTag("bind_ip_$ip"),
            )
          }
        }
        if (!isWildcardSelected && onToggleWildcardFallback != null) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
              Text(
                text = "Allow 0.0.0.0 fallback on boot",
                style = MaterialTheme.typography.bodySmall,
              )
              Text(
                text = "Off by default so a missing interface never silently widens exposure.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Switch(
              checked = uiState.settings.allowWildcardBindFallback,
              onCheckedChange = onToggleWildcardFallback,
              modifier = Modifier.testTag("toggle_wildcard_bind_fallback"),
            )
          }
        }
      }

      HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)

      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Icon(
            imageVector = Icons.Outlined.FolderOpen,
            contentDescription = stringResource(R.string.cd_root_picker),
            tint = MaterialTheme.colorScheme.secondary,
            modifier = Modifier.size(18.dp),
          )
          Text(
            text = stringResource(R.string.label_root_dir),
            style = MaterialTheme.typography.titleMedium,
          )
        }

        Text(
          text = uiState.settings.rootPath,
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )

        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          uiState.rootPresets.forEach { preset ->
            val selected = uiState.settings.rootPath == preset.path
            FilterChip(
              selected = selected,
              onClick = { onSelectRoot(preset) },
              label = { Text(preset.label) },
              modifier = Modifier.testTag("root_preset_${preset.label.lowercase().replace(' ', '_')}"),
            )
          }
        }
      }
    }
  }
}

@Composable
fun ReliabilityTogglesCard(
  uiState: MainUiState,
  onBootToggle: (Boolean) -> Unit,
  onAnnounceServerAddressToggle: (Boolean) -> Unit = {},
  onHubPrimaryLaunchToggle: (Boolean) -> Unit = {},
  onWakeLockToggle: (Boolean) -> Unit,
  onWifiLockToggle: (Boolean) -> Unit,
  onScreenAwakeToggle: (Boolean) -> Unit = {},
  onShakeToOpenToggle: (Boolean) -> Unit = {},
  onShakeSensitivityChange: (Int) -> Unit = {},
  onWakeHubOnScreenOnToggle: (Boolean) -> Unit = {},
  onTestHubLaunch: () -> Unit = {},
  onRequestNotifications: () -> Unit = {},
  onOpenOverlaySettings: () -> Unit = {},
  onOpenFullScreenIntentSettings: () -> Unit = {},
  onOpenExactAlarmSettings: () -> Unit = {},
  onOpenBatterySettings: () -> Unit = {},
) {
  val peakG by HttpFileServerService.latestPeakGForce.collectAsStateWithLifecycle()
  var sliderValue by remember(uiState.settings.shakeSensitivity) {
    mutableFloatStateOf(uiState.settings.shakeSensitivity.toFloat())
  }
  val thresholds = remember(sliderValue) {
    ServerPreferences.computeShakeThresholds(sliderValue.roundToInt())
  }

  ElevatedCard(
    modifier = Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(18.dp),
    colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Text("Boot, Power & Hub Triggers", style = MaterialTheme.typography.titleMedium)

      ToggleSettingRow(
        icon = Icons.Outlined.PowerSettingsNew,
        title = stringResource(R.string.label_boot_start),
        subtitle = stringResource(R.string.desc_boot_start),
        checked = uiState.settings.startOnBoot,
        onCheckedChange = onBootToggle,
        testTag = "boot_switch",
      )

      HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)

      ToggleSettingRow(
        icon = Icons.Outlined.VolumeUp,
        title = stringResource(R.string.label_announce_server_address),
        subtitle = stringResource(R.string.desc_announce_server_address),
        checked = uiState.settings.announceServerAddress,
        onCheckedChange = onAnnounceServerAddressToggle,
        testTag = "announce_server_address_switch",
      )

      HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)

      ToggleSettingRow(
        icon = Icons.Outlined.Dashboard,
        title = stringResource(R.string.label_hub_primary_launch),
        subtitle = stringResource(R.string.desc_hub_primary_launch),
        checked = uiState.settings.launchHubAsPrimary,
        onCheckedChange = onHubPrimaryLaunchToggle,
        testTag = "hub_primary_launch_switch",
      )

      HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)

      ToggleSettingRow(
        icon = Icons.Outlined.BatteryStd,
        title = stringResource(R.string.label_wake_lock),
        subtitle = stringResource(R.string.desc_wake_lock),
        checked = uiState.settings.keepCpuAwake,
        onCheckedChange = onWakeLockToggle,
        testTag = "wake_lock_switch",
      )

      HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)

      ToggleSettingRow(
        icon = Icons.Outlined.Wifi,
        title = stringResource(R.string.label_wifi_lock),
        subtitle = stringResource(R.string.desc_wifi_lock),
        checked = uiState.settings.keepWifiHighPerf,
        onCheckedChange = onWifiLockToggle,
        testTag = "wifi_lock_switch",
      )

      HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)

      ToggleSettingRow(
        icon = Icons.Outlined.BrightnessHigh,
        title = stringResource(R.string.label_screen_awake),
        subtitle = stringResource(R.string.desc_screen_awake),
        checked = uiState.settings.keepScreenAwake,
        onCheckedChange = onScreenAwakeToggle,
        testTag = "screen_awake_switch",
      )

      HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)

      ToggleSettingRow(
        icon = Icons.Outlined.ScreenLockPortrait,
        title = stringResource(R.string.label_wake_hub_on_screen_on),
        subtitle = stringResource(R.string.desc_wake_hub_on_screen_on),
        checked = uiState.settings.wakeHubOnScreenOn,
        onCheckedChange = onWakeHubOnScreenOnToggle,
        testTag = "wake_hub_screen_on_switch",
      )

      HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)

      val fsiContext = LocalContext.current
      val fsiLifecycleOwner = LocalLifecycleOwner.current
      var alarmEnabled by remember { mutableStateOf(FsiScheduler.isAlarmEnabled(fsiContext)) }
      var snoozeEnabled by remember { mutableStateOf(FsiScheduler.isSnoozeEnabled(fsiContext)) }
      DisposableEffect(fsiLifecycleOwner) {
        val obs = LifecycleEventObserver { _, event ->
          if (event == Lifecycle.Event.ON_RESUME) {
            alarmEnabled = FsiScheduler.isAlarmEnabled(fsiContext)
            snoozeEnabled = FsiScheduler.isSnoozeEnabled(fsiContext)
          }
        }
        fsiLifecycleOwner.lifecycle.addObserver(obs)
        onDispose { fsiLifecycleOwner.lifecycle.removeObserver(obs) }
      }

      ToggleSettingRow(
        icon = Icons.Outlined.Alarm,
        title = stringResource(R.string.label_fsi_alarm_enabled),
        subtitle = stringResource(R.string.desc_fsi_alarm_enabled),
        checked = alarmEnabled,
        onCheckedChange = { enabled ->
          FsiScheduler.setAlarmEnabled(fsiContext, enabled)
          alarmEnabled = FsiScheduler.isAlarmEnabled(fsiContext)
        },
        testTag = "fsi_alarm_enabled_switch",
      )

      HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)

      ToggleSettingRow(
        icon = Icons.Outlined.NotificationsOff,
        title = stringResource(R.string.label_fsi_snooze_enabled),
        subtitle = stringResource(R.string.desc_fsi_snooze_enabled),
        checked = snoozeEnabled,
        onCheckedChange = { enabled ->
          FsiScheduler.setSnoozeEnabled(fsiContext, enabled)
          snoozeEnabled = enabled
        },
        testTag = "fsi_snooze_enabled_switch",
      )

      HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)

      ToggleSettingRow(
        icon = Icons.Outlined.Vibration,
        title = stringResource(R.string.label_shake_to_open),
        subtitle = stringResource(R.string.desc_shake_to_open),
        checked = uiState.settings.shakeToOpenHub,
        onCheckedChange = onShakeToOpenToggle,
        testTag = "shake_to_open_switch",
      )

      AnimatedVisibility(visible = uiState.settings.shakeToOpenHub) {
        Surface(
          modifier = Modifier.fillMaxWidth(),
          shape = RoundedCornerShape(14.dp),
          color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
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
              Text(
                text = stringResource(R.string.label_shake_sensitivity),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
              )
              Text(
                text =
                  "${sliderValue.roundToInt()}% • ${String.format(java.util.Locale.US, "%.2fg", thresholds.spikeGForce)}",
                style = MaterialTheme.typography.labelMedium,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.primary,
              )
            }
            Slider(
              value = sliderValue,
              onValueChange = { sliderValue = it },
              onValueChangeFinished = { onShakeSensitivityChange(sliderValue.roundToInt()) },
              valueRange = 0f..100f,
              modifier = Modifier.fillMaxWidth().testTag("shake_sensitivity_slider"),
            )
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = "Peak: ${String.format(java.util.Locale.US, "%.2fg", peakG)}",
                style = MaterialTheme.typography.labelMedium,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              OutlinedButton(
                onClick = onTestHubLaunch,
                modifier = Modifier.testTag("test_shake_hub_button"),
              ) {
                Icon(
                  imageVector = Icons.Outlined.Vibration,
                  contentDescription = null,
                  modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.action_test_shake_hub))
              }
            }
          }
        }
      }

      HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)

      Text(
        text = "Cross-App & Lock-Screen Readiness",
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      PermissionActionRow(
        icon = Icons.Outlined.NotificationsActive,
        title = "Persistent Service Notification",
        granted = uiState.notificationPermissionGranted,
        actionLabel = if (uiState.notificationPermissionGranted) "Allowed" else "Allow",
        onClick = onRequestNotifications,
        testTag = "hub_notif_readiness_button",
      )
      PermissionActionRow(
        icon = Icons.Outlined.ScreenLockPortrait,
        title = stringResource(R.string.label_fsi_permission),
        granted = uiState.fullScreenIntentGranted,
        actionLabel = if (uiState.fullScreenIntentGranted) "Ready" else "Enable",
        onClick = onOpenFullScreenIntentSettings,
        testTag = "hub_fsi_readiness_button",
      )
      PermissionActionRow(
        icon = Icons.Outlined.Layers,
        title = stringResource(R.string.label_overlay_permission),
        granted = uiState.overlayPermissionGranted,
        actionLabel = if (uiState.overlayPermissionGranted) "Ready" else "Enable",
        onClick = onOpenOverlaySettings,
        testTag = "hub_overlay_readiness_button",
      )
      PermissionActionRow(
        icon = Icons.Outlined.Alarm,
        title = stringResource(R.string.label_exact_alarm_permission),
        granted = uiState.exactAlarmGranted,
        actionLabel = if (uiState.exactAlarmGranted) "Ready" else "Allow",
        onClick = onOpenExactAlarmSettings,
        testTag = "hub_exact_alarm_readiness_button",
      )
      PermissionActionRow(
        icon = Icons.Outlined.BatteryChargingFull,
        title = "Unrestricted Battery",
        granted = uiState.batteryOptimizationIgnored,
        actionLabel = if (uiState.batteryOptimizationIgnored) "Ready" else "Configure",
        onClick = onOpenBatterySettings,
        testTag = "hub_battery_readiness_button",
      )
    }
  }
}

@Composable
private fun ToggleSettingRow(
  icon: ImageVector,
  title: String,
  subtitle: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
  testTag: String,
) {
  Row(
    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
    horizontalArrangement = Arrangement.spacedBy(12.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Icon(
      imageVector = icon,
      contentDescription = null,
      tint = MaterialTheme.colorScheme.primary,
    )
    Column(modifier = Modifier.weight(1f)) {
      Text(text = title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
      Text(
        text = subtitle,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    Switch(
      checked = checked,
      onCheckedChange = onCheckedChange,
      modifier = Modifier.testTag(testTag),
    )
  }
}

@Composable
fun PermissionsAndBatteryCard(
  uiState: MainUiState,
  onRequestStorage: () -> Unit,
  onRequestNotifications: () -> Unit,
  onRequestCamera: () -> Unit,
  onOpenBatterySettings: () -> Unit,
  onOpenDndSettings: () -> Unit = {},
  onOpenNotificationListenerSettings: () -> Unit = {},
  onRequestSms: () -> Unit = {},
  onRequestLocation: () -> Unit = {},
  onOpenWriteSettings: () -> Unit = {},
  onOpenAccessibilitySettings: () -> Unit = {},
  onOpenOverlaySettings: () -> Unit = {},
  onOpenFullScreenIntentSettings: () -> Unit = {},
  onOpenExactAlarmSettings: () -> Unit = {},
) {
  ElevatedCard(
    modifier = Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(18.dp),
    colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Text(
        text = stringResource(R.string.section_permissions),
        style = MaterialTheme.typography.titleMedium,
      )

      PermissionActionRow(
        icon = Icons.Outlined.FolderOpen,
        title = "Shared Storage Access",
        granted = uiState.storagePermissionGranted,
        actionLabel = if (uiState.storagePermissionGranted) "Granted" else "Grant Access",
        onClick = onRequestStorage,
        testTag = "storage_permission_button",
      )

      HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)

      PermissionActionRow(
        icon = Icons.Outlined.NotificationsActive,
        title = "Foreground Notification",
        granted = uiState.notificationPermissionGranted,
        actionLabel = if (uiState.notificationPermissionGranted) "Allowed" else "Allow",
        onClick = onRequestNotifications,
        testTag = "notification_permission_button",
      )

      HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)

      PermissionActionRow(
        icon = Icons.Outlined.ScreenLockPortrait,
        title = stringResource(R.string.label_fsi_permission),
        granted = uiState.fullScreenIntentGranted,
        actionLabel = if (uiState.fullScreenIntentGranted) "Ready" else "Enable",
        onClick = onOpenFullScreenIntentSettings,
        testTag = "fsi_permission_button",
      )

      HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)

      PermissionActionRow(
        icon = Icons.Outlined.Layers,
        title = stringResource(R.string.label_overlay_permission),
        granted = uiState.overlayPermissionGranted,
        actionLabel = if (uiState.overlayPermissionGranted) "Ready" else "Enable",
        onClick = onOpenOverlaySettings,
        testTag = "overlay_permission_button",
      )

      HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)

      PermissionActionRow(
        icon = Icons.Outlined.Alarm,
        title = stringResource(R.string.label_exact_alarm_permission),
        granted = uiState.exactAlarmGranted,
        actionLabel = if (uiState.exactAlarmGranted) "Ready" else "Allow",
        onClick = onOpenExactAlarmSettings,
        testTag = "exact_alarm_permission_button",
      )

      HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)

      PermissionActionRow(
        icon = Icons.Outlined.CameraAlt,
        title = stringResource(R.string.label_camera_access),
        granted = uiState.cameraPermissionGranted,
        actionLabel = if (uiState.cameraPermissionGranted) "Allowed" else "Grant",
        onClick = onRequestCamera,
        testTag = "camera_permission_button",
      )

      HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)

      PermissionActionRow(
        icon = Icons.Outlined.NotificationsOff,
        title = stringResource(R.string.label_dnd_access),
        granted = uiState.hostUtilities.dndPolicyGranted,
        actionLabel = if (uiState.hostUtilities.dndPolicyGranted) "Granted" else "Configure",
        onClick = onOpenDndSettings,
        testTag = "dnd_permission_button",
      )

      HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)

      PermissionActionRow(
        icon = Icons.Outlined.NotificationsActive,
        title =
          stringResource(R.string.label_notification_listener) +
            if (uiState.notificationListenerGranted) " (${uiState.notificationCount})" else "",
        granted = uiState.notificationListenerGranted,
        actionLabel = if (uiState.notificationListenerGranted) "Enabled" else "Enable",
        onClick = onOpenNotificationListenerSettings,
        testTag = "notification_listener_button",
      )

      HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)

      PermissionActionRow(
        icon = Icons.Outlined.Sms,
        title = stringResource(R.string.label_sms_access),
        granted = uiState.smsPermissionGranted,
        actionLabel = if (uiState.smsPermissionGranted) "Allowed" else "Grant",
        onClick = onRequestSms,
        testTag = "sms_permission_button",
      )

      HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)

      PermissionActionRow(
        icon = Icons.Outlined.LocationOn,
        title = stringResource(R.string.label_location_access),
        granted = uiState.locationPermissionGranted,
        actionLabel = if (uiState.locationPermissionGranted) "Allowed" else "Grant",
        onClick = onRequestLocation,
        testTag = "location_permission_button",
      )

      HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)

      PermissionActionRow(
        icon = Icons.Outlined.Tune,
        title = stringResource(R.string.label_write_settings),
        granted = uiState.writeSettingsGranted,
        actionLabel = if (uiState.writeSettingsGranted) "Enabled" else "Configure",
        onClick = onOpenWriteSettings,
        testTag = "write_settings_button",
      )

      HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)

      PermissionActionRow(
        icon = Icons.Outlined.AccessibilityNew,
        title = stringResource(R.string.label_accessibility_bridge),
        granted = uiState.accessibilityEnabled,
        actionLabel = if (uiState.accessibilityEnabled) "Enabled" else "Configure",
        onClick = onOpenAccessibilitySettings,
        testTag = "accessibility_bridge_button",
      )

      HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)

      PermissionActionRow(
        icon = Icons.Outlined.BatteryChargingFull,
        title = "Unrestricted Battery Mode",
        granted = uiState.batteryOptimizationIgnored,
        actionLabel = if (uiState.batteryOptimizationIgnored) "Unrestricted" else "Configure",
        onClick = onOpenBatterySettings,
        testTag = "battery_optimization_button",
      )
    }
  }
}

@Composable
private fun PermissionActionRow(
  icon: ImageVector,
  title: String,
  granted: Boolean,
  actionLabel: String,
  onClick: () -> Unit,
  testTag: String,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(10.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Icon(
      imageVector = if (granted) Icons.Outlined.CheckCircle else Icons.Outlined.WarningAmber,
      contentDescription = null,
      tint = if (granted) EmeraldOnline else AmberAccent,
    )
    Icon(
      imageVector = icon,
      contentDescription = null,
      tint = MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.size(18.dp),
    )
    Text(
      text = title,
      style = MaterialTheme.typography.bodyLarge,
      modifier = Modifier.weight(1f),
    )
    OutlinedButton(
      onClick = onClick,
      modifier = Modifier.testTag(testTag),
    ) {
      Text(actionLabel)
    }
  }
}

@Composable
fun SetupInstructionsCard(
  expanded: Boolean,
  activeUrl: String,
  onToggle: () -> Unit,
) {
  ElevatedCard(
    modifier = Modifier.fillMaxWidth().testTag("setup_guide_card"),
    shape = RoundedCornerShape(18.dp),
    colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
  ) {
    Column(modifier = Modifier.fillMaxWidth()) {
      Row(
        modifier =
          Modifier.fillMaxWidth()
            .clickable(onClick = onToggle)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Icon(
            imageVector = Icons.Outlined.Info,
            contentDescription = stringResource(R.string.cd_setup_guide),
            tint = MaterialTheme.colorScheme.primary,
          )
          Text(
            text = stringResource(R.string.section_setup_guide),
            style = MaterialTheme.typography.titleMedium,
          )
        }
        Icon(
          imageVector = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
          contentDescription = stringResource(R.string.cd_setup_guide),
        )
      }

      AnimatedVisibility(visible = expanded) {
        Column(
          modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Text(
            text = "1. Connect both your Android host device and your laptop, TV, tablet, or phone to the same Wi-Fi network (or Android Wi-Fi hotspot).",
            style = MaterialTheme.typography.bodyMedium,
          )
          Text(
            text = "2. Grant Shared Storage Access above if you want to browse Downloads or Internal Storage instead of Private App Storage.",
            style = MaterialTheme.typography.bodyMedium,
          )
          Text(
            text = "3. Tap Start Server, then open any web browser on your other device and enter: $activeUrl",
            style = MaterialTheme.typography.bodyMedium,
          )
          Text(
            text = "4. Bookmark the portal or add it to your Home Screen for instant one-tap access across any screen.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }
  }
}

@Composable
fun StorageAccessBanner(onGrantAccess: () -> Unit) {
  ElevatedCard(
    modifier = Modifier.fillMaxWidth().testTag("storage_banner_card"),
    shape = RoundedCornerShape(16.dp),
    colors =
      CardDefaults.elevatedCardColors(
        containerColor = AmberAccent.copy(alpha = 0.14f),
      ),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(14.dp),
      horizontalArrangement = Arrangement.spacedBy(12.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Icon(
        imageVector = Icons.Outlined.WarningAmber,
        contentDescription = null,
        tint = AmberAccent,
      )
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text = "All Files Access Needed",
          style = MaterialTheme.typography.titleMedium,
        )
        Text(
          text = "Grant All Files Access so the server can read, upload, and delete files across device storage.",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      Button(
        onClick = onGrantAccess,
        modifier = Modifier.testTag("banner_grant_storage_button"),
      ) {
        Text("Grant")
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BootDiagnosticsCard(
  uiState: MainUiState,
  onOpenBatterySettings: () -> Unit,
  onRequestStorage: () -> Unit,
) {
  val runtime = uiState.runtime
  val isRunning = runtime.status == ServerStatus.RUNNING
  ElevatedCard(
    modifier = Modifier.fillMaxWidth().testTag("boot_diagnostics_card"),
    shape = RoundedCornerShape(18.dp),
    colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Text("Boot & Service Diagnostics", style = MaterialTheme.typography.titleMedium)

      DiagnosticRow(
        label = "Start on Boot",
        value =
          if (uiState.settings.startOnBoot) {
            "Enabled (${if (uiState.settings.httpsEnabled) "HTTPS ${uiState.settings.httpsPort}" else "HTTP ${uiState.settings.port}"})"
          } else {
            "Disabled"
          },
        ok = uiState.settings.startOnBoot,
      )
      DiagnosticRow(
        label = "Foreground Service",
        value =
          if (isRunning) "Running (${runtime.lastStartTrigger})"
          else "Stopped (${runtime.lastStartTrigger})",
        ok = isRunning,
      )
      DiagnosticRow(
        label = "Bound Socket",
        value = "${uiState.settings.bindIp}:${uiState.activeDisplayPort} (${uiState.activeDisplayScheme.uppercase()})",
        ok = isRunning,
      )
      DiagnosticRow(
        label = "Device LAN URL",
        value = uiState.activeDisplayUrl,
        ok = uiState.discoveredIps.isNotEmpty(),
      )
      DiagnosticRow(
        label = "Wake / Wi-Fi Locks",
        value =
          "CPU: ${if (runtime.wakeLockHeld) "Held" else "Idle"} | Wi-Fi: ${if (runtime.wifiLockHeld) "Held" else "Idle"}",
        ok = runtime.wakeLockHeld || !isRunning,
      )
      DiagnosticRow(
        label = "Last Boot Start",
        value = uiState.settings.lastBootStart.ifBlank { "No boot start yet" },
        ok = uiState.settings.lastBootStart.isNotBlank(),
      )
      DiagnosticRow(
        label = "Accessibility Bridge",
        value = if (uiState.accessibilityEnabled) "Enabled (Elevated)" else "Off (Optional)",
        ok = uiState.accessibilityEnabled,
      )
      DiagnosticRow(
        label = "Gemini AI Assistant",
        value = if (uiState.settings.geminiEnabled) "Enabled (Firebase AI)" else "Off (Local only)",
        ok = uiState.settings.geminiEnabled,
      )

      HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)

      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        OutlinedButton(
          onClick = onOpenBatterySettings,
          modifier = Modifier.testTag("diag_battery_settings_button"),
        ) {
          Text(
            if (uiState.batteryOptimizationIgnored) "Battery: Unrestricted"
            else "Battery Optimization"
          )
        }
        OutlinedButton(
          onClick = onRequestStorage,
          modifier = Modifier.testTag("diag_storage_settings_button"),
        ) {
          Text(
            if (uiState.storagePermissionGranted) "All Files: Granted"
            else "All Files Access"
          )
        }
      }
    }
  }
}

@Composable
private fun DiagnosticRow(label: String, value: String, ok: Boolean) {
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
    Spacer(modifier = Modifier.width(8.dp))
    Text(
      text = value,
      style = MaterialTheme.typography.labelMedium,
      color = if (ok) EmeraldOnline else MaterialTheme.colorScheme.onSurface,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

@Composable
fun HostAudioPlayerCard(
  audio: HostAudioStatus,
  onPlayToggle: () -> Unit,
  onPrev: () -> Unit,
  onBack15: () -> Unit,
  onForward15: () -> Unit,
  onNext: () -> Unit,
  onStop: () -> Unit,
  onToggleShuffle: () -> Unit,
  onCycleRepeat: () -> Unit,
) {
  val isPlaying = audio.state == HostPlaybackState.PLAYING
  val isPaused = audio.state == HostPlaybackState.PAUSED
  val progress =
    if (audio.durationMs > 0) (audio.positionMs.toFloat() / audio.durationMs.toFloat()).coerceIn(0f, 1f)
    else 0f

  fun formatClock(ms: Int): String {
    val totalSec = (ms.coerceAtLeast(0)) / 1000
    val min = totalSec / 60
    val sec = totalSec % 60
    return "%02d:%02d".format(min, sec)
  }

  ElevatedCard(
    modifier = Modifier.fillMaxWidth().testTag("host_audio_card"),
    shape = RoundedCornerShape(18.dp),
    colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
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
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Icon(
            imageVector = Icons.Outlined.MusicNote,
            contentDescription = null,
            tint = if (isPlaying) EmeraldOnline else MaterialTheme.colorScheme.primary,
          )
          Text("Host Audio Player", style = MaterialTheme.typography.titleMedium)
        }
        StatusMiniPill(
          label =
            when {
              isPlaying -> "Playing"
              isPaused -> "Paused"
              else -> "Idle"
            },
          active = isPlaying,
        )
      }

      Text(
        text = audio.trackName.ifBlank { "No track playing (controllable from Web UI)" },
        style = MaterialTheme.typography.bodyLarge,
        fontWeight = FontWeight.Medium,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )

      if (audio.error.isNotBlank()) {
        Text(
          text = audio.error,
          style = MaterialTheme.typography.bodyMedium,
          color = RoseError,
        )
      }

      Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        LinearProgressIndicator(
          progress = { progress },
          modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(999.dp)),
        )
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text(
            text = "${formatClock(audio.positionMs)} / ${formatClock(audio.durationMs)}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          if (audio.queueCount > 0 && audio.queueIndex >= 0) {
            Text(
              text = "Track ${audio.queueIndex + 1} of ${audio.queueCount}",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        IconButton(onClick = onPrev, modifier = Modifier.testTag("audio_prev_button")) {
          Icon(imageVector = Icons.Outlined.SkipPrevious, contentDescription = "Previous track")
        }
        IconButton(onClick = onBack15, modifier = Modifier.testTag("audio_back_button")) {
          Icon(imageVector = Icons.Outlined.FastRewind, contentDescription = "Back 15 seconds")
        }
        FilledTonalIconButton(
          onClick = onPlayToggle,
          modifier = Modifier.testTag("audio_play_button"),
        ) {
          Icon(
            imageVector = if (isPlaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
            contentDescription = if (isPlaying) "Pause audio" else "Play audio",
          )
        }
        IconButton(onClick = onForward15, modifier = Modifier.testTag("audio_fwd_button")) {
          Icon(imageVector = Icons.Outlined.FastForward, contentDescription = "Forward 15 seconds")
        }
        IconButton(onClick = onNext, modifier = Modifier.testTag("audio_next_button")) {
          Icon(imageVector = Icons.Outlined.SkipNext, contentDescription = "Next track")
        }
        IconButton(onClick = onStop, modifier = Modifier.testTag("audio_stop_button")) {
          Icon(imageVector = Icons.Outlined.Stop, contentDescription = "Stop audio")
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        FilterChip(
          selected = audio.shuffleEnabled,
          onClick = onToggleShuffle,
          label = { Text(if (audio.shuffleEnabled) "Shuffle ON" else "Shuffle OFF") },
          leadingIcon = {
            Icon(
              imageVector = Icons.Outlined.Shuffle,
              contentDescription = null,
              modifier = Modifier.size(16.dp),
            )
          },
          modifier = Modifier.testTag("audio_shuffle_chip"),
        )
        FilterChip(
          selected = audio.repeatMode != AudioRepeatMode.OFF,
          onClick = onCycleRepeat,
          label = {
            Text(
              when (audio.repeatMode) {
                AudioRepeatMode.OFF -> "Repeat OFF"
                AudioRepeatMode.ALL -> "Repeat ALL"
                AudioRepeatMode.ONE -> "Repeat ONE"
              }
            )
          },
          leadingIcon = {
            Icon(
              imageVector =
                if (audio.repeatMode == AudioRepeatMode.ONE) Icons.Outlined.RepeatOne
                else Icons.Outlined.Repeat,
              contentDescription = null,
              modifier = Modifier.size(16.dp),
            )
          },
          modifier = Modifier.testTag("audio_repeat_chip"),
        )
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HostUtilitiesCard(
  utilities: HostUtilitiesStatus,
  onToggleTorch: () -> Unit,
  onToggleRing: () -> Unit,
  onVibrate: () -> Unit,
  onAdjustVolume: (stream: String, delta: Int) -> Unit = { _, _ -> },
  onSetRingerMode: (mode: String) -> Unit = {},
) {
  ElevatedCard(
    modifier = Modifier.fillMaxWidth().testTag("host_utilities_card"),
    shape = RoundedCornerShape(18.dp),
    colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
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
        Text(
          text = stringResource(R.string.section_host_utilities),
          style = MaterialTheme.typography.titleMedium,
        )
        StatusMiniPill(
          label =
            when {
              utilities.ringing -> "Ringing"
              utilities.torchOn -> "Torch ON"
              utilities.ttsSpeaking -> "Speaking"
              utilities.keepScreenAwake -> "Screen ON"
              else -> "Ready"
            },
          active =
            utilities.ringing ||
              utilities.torchOn ||
              utilities.ttsSpeaking ||
              utilities.keepScreenAwake,
        )
      }

      Text(
        text = "Control flashlight, ring/vibrate alerts, stream volumes, ringer mode, Wi-Fi clipboard sync, TTS, screen awake, and camera snapshots from any browser.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )

      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        OutlinedButton(
          onClick = onToggleTorch,
          enabled = utilities.torchSupported,
          modifier = Modifier.testTag("host_torch_button"),
        ) {
          Icon(
            imageVector =
              if (utilities.torchOn) Icons.Outlined.FlashlightOn
              else Icons.Outlined.FlashlightOff,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            when {
              !utilities.torchSupported -> "No Flash"
              utilities.torchOn -> "Flashlight ON"
              else -> "Flashlight OFF"
            }
          )
        }

        OutlinedButton(
          onClick = onToggleRing,
          modifier = Modifier.testTag("host_ring_button"),
        ) {
          Icon(
            imageVector = Icons.Outlined.VolumeUp,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(if (utilities.ringing) "Stop Ring" else "Ring Host")
        }

        OutlinedButton(
          onClick = onVibrate,
          modifier = Modifier.testTag("host_vibrate_button"),
        ) {
          Icon(
            imageVector = Icons.Outlined.Vibration,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text("Vibrate")
        }
      }

      HostRingerAndVolumeSection(
        utilities = utilities,
        onAdjustVolume = onAdjustVolume,
        onSetRingerMode = onSetRingerMode,
      )

      if (utilities.lastMessage.isNotBlank() || utilities.lastError.isNotBlank()) {
        Text(
          text = utilities.lastError.ifBlank { utilities.lastMessage },
          style = MaterialTheme.typography.labelMedium,
          color =
            if (utilities.lastError.isNotBlank()) RoseError
            else MaterialTheme.colorScheme.primary,
        )
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LanSecurityAndBatteryCard(
  uiState: MainUiState,
  onPinLockToggle: (Boolean) -> Unit,
  onSavePin: (String) -> Unit,
  onClearPin: () -> Unit,
  onSelectBatteryThreshold: (Int) -> Unit,
  onSelectBatteryAction: (String) -> Unit,
  onToggleBiometricUnlock: (Boolean) -> Unit = {},
  blockedClientIps: Set<String> = emptySet(),
  onBlockIp: (String) -> Pair<Boolean, String> = { false to "" },
  onUnblockIp: (String) -> Pair<Boolean, String> = { false to "" },
  onToast: (String) -> Unit = {},
  rememberedDeviceCount: Int = 0,
  onManageTrustedDevices: (() -> Unit)? = null,
) {
  var pinInput by rememberSaveable { mutableStateOf("") }
  var ipBlockInput by rememberSaveable { mutableStateOf("") }
  val settings = uiState.settings

  ElevatedCard(
    modifier = Modifier.fillMaxWidth().testTag("lan_security_battery_card"),
    shape = RoundedCornerShape(18.dp),
    colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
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
        Text(
          text = stringResource(R.string.section_pin_lock),
          style = MaterialTheme.typography.titleMedium,
        )
        StatusMiniPill(
          label =
            when {
              settings.pinLockEnabled && settings.pinConfigured -> "PIN Active"
              settings.pinConfigured -> "PIN Saved (Off)"
              else -> "Unprotected"
            },
          active = settings.pinLockEnabled && settings.pinConfigured,
        )
      }

      ToggleSettingRow(
        icon = Icons.Outlined.Lock,
        title = stringResource(R.string.label_pin_lock),
        subtitle = stringResource(R.string.desc_pin_lock),
        checked = settings.pinLockEnabled && settings.pinConfigured,
        onCheckedChange = onPinLockToggle,
        testTag = "pin_lock_switch",
      )

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Top,
      ) {
        OutlinedTextField(
          value = pinInput,
          onValueChange = { raw -> pinInput = raw.filter { it.isDigit() || it.isLetter() }.take(12) },
          label = { Text(if (settings.pinConfigured) "New PIN (4–12 chars)" else "Set PIN (4–12 chars)") },
          singleLine = true,
          visualTransformation = PasswordVisualTransformation(),
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword, imeAction = ImeAction.Done),
          keyboardActions =
            KeyboardActions(
              onDone = {
                if (pinInput.isNotBlank()) {
                  onSavePin(pinInput)
                  pinInput = ""
                }
              }
            ),
          modifier = Modifier.weight(1f).testTag("pin_code_input"),
        )
        Button(
          onClick = {
            onSavePin(pinInput)
            if (pinInput.trim().length >= com.example.ServerPreferences.MIN_PIN_LEN) {
              pinInput = ""
            }
          },
          modifier = Modifier.padding(top = 6.dp).testTag("save_pin_button"),
        ) {
          Text("Save PIN")
        }
      }

      if (settings.pinConfigured) {
        OutlinedButton(
          onClick = onClearPin,
          modifier = Modifier.testTag("clear_pin_button"),
        ) {
          Text("Clear Saved PIN & Unlock LAN")
        }
        ToggleSettingRow(
          icon = Icons.Outlined.Fingerprint,
          title = stringResource(R.string.label_biometric_unlock),
          subtitle = stringResource(R.string.desc_biometric_unlock),
          checked = settings.biometricUnlockEnabled,
          onCheckedChange = onToggleBiometricUnlock,
          testTag = "biometric_unlock_switch",
        )
      }

      HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)

      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
          text = stringResource(R.string.section_ip_blocklist),
          style = MaterialTheme.typography.titleMedium,
        )
        Text(
          text = stringResource(R.string.desc_ip_blocklist),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.Top,
        ) {
          OutlinedTextField(
            value = ipBlockInput,
            onValueChange = { ipBlockInput = it },
            label = { Text(stringResource(R.string.hint_ip_block_input)) },
            singleLine = true,
            modifier = Modifier.weight(1f).testTag("ip_block_input"),
          )
          Button(
            onClick = {
              val (ok, msg) = onBlockIp(ipBlockInput)
              if (ok) ipBlockInput = ""
              if (msg.isNotBlank()) onToast(msg)
            },
            modifier = Modifier.padding(top = 6.dp).heightIn(min = 48.dp).testTag("ip_block_add_button"),
          ) {
            Text(stringResource(R.string.action_block_ip))
          }
        }
        if (blockedClientIps.isNotEmpty()) {
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            blockedClientIps.sorted().forEach { blockedIp ->
              FilterChip(
                selected = true,
                onClick = {
                  val (_, msg) = onUnblockIp(blockedIp)
                  if (msg.isNotBlank()) onToast(msg)
                },
                label = { Text("$blockedIp ✕") },
                modifier = Modifier.heightIn(min = 48.dp).testTag("blocked_ip_chip_$blockedIp"),
              )
            }
          }
        }
      }

      if (onManageTrustedDevices != null) {
        HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text(
            text = "Trusted LAN Devices ($rememberedDeviceCount)",
            style = MaterialTheme.typography.titleMedium,
          )
          Text(
            text = "Label devices across DHCP IP changes, set Admin or Read-only access, inspect recent transfers, or revoke/forget single sessions.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          OutlinedButton(
            onClick = onManageTrustedDevices,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("manage_trusted_devices_button"),
          ) {
            Icon(
              imageVector = Icons.Outlined.Devices,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text("Manage Remembered Devices")
          }
        }
      }

      HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)

      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
          text = stringResource(R.string.section_low_battery),
          style = MaterialTheme.typography.titleMedium,
        )
        Text(
          text = stringResource(R.string.desc_low_battery),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          com.example.ServerPreferences.VALID_LOW_BATTERY_THRESHOLDS.forEach { pct ->
            val label = if (pct == 0) "Off" else "$pct%"
            FilterChip(
              selected = settings.lowBatteryThresholdPercent == pct,
              onClick = { onSelectBatteryThreshold(pct) },
              label = { Text(label) },
              modifier = Modifier.testTag("low_bat_chip_$pct"),
            )
          }
        }
        if (settings.lowBatteryThresholdPercent > 0) {
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            FilterChip(
              selected = settings.lowBatteryAction == com.example.ServerPreferences.ACTION_STOP_SERVER,
              onClick = { onSelectBatteryAction(com.example.ServerPreferences.ACTION_STOP_SERVER) },
              label = { Text("Stop Server") },
              modifier = Modifier.testTag("low_bat_action_stop"),
            )
            FilterChip(
              selected = settings.lowBatteryAction == com.example.ServerPreferences.ACTION_SCREEN_ONLY,
              onClick = { onSelectBatteryAction(com.example.ServerPreferences.ACTION_SCREEN_ONLY) },
              label = { Text("Screen Awake Off Only") },
              modifier = Modifier.testTag("low_bat_action_screen"),
            )
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TrustedWifiCard(
  uiState: MainUiState,
  onToggleAutoStart: (Boolean) -> Unit,
  onToggleAutoStop: (Boolean) -> Unit,
  onAddSsid: (String) -> Unit,
  onAddCurrentWifi: () -> Unit,
  onRemoveSsid: (String) -> Unit,
  onAddBackupRule: (String, String, String) -> Pair<Boolean, String> = { _, _, _ -> false to "" },
  onToggleBackupRule: (String, Boolean) -> Unit = { _, _ -> },
  onRemoveBackupRule: (String) -> Unit = {},
  onSyncBackupsNow: () -> Unit = {},
) {
  var ssidInput by rememberSaveable { mutableStateOf("") }
  var showAddRuleDialog by rememberSaveable { mutableStateOf(false) }
  var ruleLabelInput by rememberSaveable { mutableStateOf("") }
  var ruleSourceInput by rememberSaveable { mutableStateOf("") }
  var ruleDestInput by rememberSaveable { mutableStateOf("") }
  var ruleDialogError by remember { mutableStateOf<String?>(null) }

  val settings = uiState.settings
  val currentSsid = uiState.currentWifiSsid
  val wifiSync = uiState.wifiSync

  ElevatedCard(
    modifier = Modifier.fillMaxWidth().testTag("trusted_wifi_card"),
    shape = RoundedCornerShape(18.dp),
    colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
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
        ) {
          Icon(
            imageVector = Icons.Outlined.Wifi,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
          )
          Text(
            text = stringResource(R.string.section_trusted_wifi),
            style = MaterialTheme.typography.titleMedium,
          )
        }
        StatusMiniPill(
          label =
            if (settings.trustedWifiAutoEnabled && settings.trustedWifiSsids.isNotEmpty())
              "${settings.trustedWifiSsids.size} saved"
            else "Off",
          active = settings.trustedWifiAutoEnabled && settings.trustedWifiSsids.isNotEmpty(),
        )
      }

      ToggleSettingRow(
        icon = Icons.Outlined.PowerSettingsNew,
        title = stringResource(R.string.label_trusted_wifi_auto),
        subtitle = stringResource(R.string.desc_trusted_wifi_auto),
        checked = settings.trustedWifiAutoEnabled,
        onCheckedChange = onToggleAutoStart,
        testTag = "trusted_wifi_auto_switch",
      )

      ToggleSettingRow(
        icon = Icons.Outlined.Stop,
        title = stringResource(R.string.label_trusted_wifi_autostop),
        subtitle = stringResource(R.string.desc_trusted_wifi_autostop),
        checked = settings.autoStopOnUntrustedWifi,
        onCheckedChange = onToggleAutoStop,
        testTag = "trusted_wifi_autostop_switch",
      )

      HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text =
            if (!currentSsid.isNullOrBlank()) "Current Wi-Fi: $currentSsid"
            else "Current Wi-Fi: Unavailable (type SSID or allow Location)",
          style = MaterialTheme.typography.labelMedium,
          color =
            if (!currentSsid.isNullOrBlank()) EmeraldOnline
            else MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f),
        )
        Spacer(modifier = Modifier.width(8.dp))
        OutlinedButton(
          onClick = onAddCurrentWifi,
          enabled = !currentSsid.isNullOrBlank(),
          modifier = Modifier.heightIn(min = 48.dp).testTag("add_current_wifi_button"),
        ) {
          Icon(
            imageVector = Icons.Outlined.Add,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
          )
          Spacer(modifier = Modifier.width(4.dp))
          Text(stringResource(R.string.trusted_wifi_add_current))
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Top,
      ) {
        OutlinedTextField(
          value = ssidInput,
          onValueChange = { ssidInput = it.take(64) },
          label = { Text(stringResource(R.string.trusted_wifi_ssid_hint)) },
          singleLine = true,
          keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
          keyboardActions =
            KeyboardActions(
              onDone = {
                if (ssidInput.isNotBlank()) {
                  onAddSsid(ssidInput)
                  ssidInput = ""
                }
              }
            ),
          modifier = Modifier.weight(1f).testTag("trusted_wifi_ssid_input"),
        )
        Button(
          onClick = {
            if (ssidInput.isNotBlank()) {
              onAddSsid(ssidInput)
              ssidInput = ""
            }
          },
          modifier = Modifier.padding(top = 6.dp).heightIn(min = 48.dp).testTag("add_trusted_wifi_button"),
        ) {
          Text("Add")
        }
      }

      if (settings.trustedWifiSsids.isNotEmpty()) {
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          settings.trustedWifiSsids.sorted().forEach { ssid ->
            FilterChip(
              selected = currentSsid != null && currentSsid.equals(ssid, ignoreCase = true),
              onClick = { onRemoveSsid(ssid) },
              label = { Text(ssid) },
              trailingIcon = {
                Icon(
                  imageVector = Icons.Outlined.Close,
                  contentDescription = "Remove $ssid",
                  modifier = Modifier.size(16.dp),
                )
              },
              modifier = Modifier.heightIn(min = 48.dp).testTag("trusted_ssid_chip_$ssid"),
            )
          }
        }
      }

      HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)

      // Auto-sync backup folders over trusted Wi-Fi
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          modifier = Modifier.weight(1f),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Icon(
            imageVector = Icons.Outlined.Sync,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
          )
          Text(
            text = stringResource(R.string.section_trusted_wifi_sync),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
          )
        }
        StatusMiniPill(
          label = "${wifiSync.rules.count { it.enabled }} active",
          active = wifiSync.rules.any { it.enabled },
        )
      }

      Text(
        text = stringResource(R.string.desc_trusted_wifi_sync),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        FilledTonalButton(
          onClick = onSyncBackupsNow,
          enabled = !wifiSync.isSyncing && wifiSync.rules.any { it.enabled },
          modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("wifi_sync_now_button"),
        ) {
          if (wifiSync.isSyncing) {
            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
          } else {
            Icon(
              imageVector = Icons.Outlined.Sync,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
          }
          Spacer(modifier = Modifier.width(6.dp))
          Text(stringResource(R.string.action_sync_backups_now), maxLines = 1)
        }
        OutlinedButton(
          onClick = {
            ruleDialogError = null
            if (ruleSourceInput.isBlank()) {
              ruleSourceInput = "${settings.rootPath.trimEnd('/')}/DCIM"
            }
            if (ruleDestInput.isBlank()) {
              val removable = uiState.storageVolumes.firstOrNull { it.isRemovable && it.readable }
              ruleDestInput =
                removable?.treeUri?.takeIf { it.isNotBlank() && removable.accessSource == "saf" }
                  ?: "${(removable?.rootDir?.absolutePath ?: settings.rootPath).trimEnd('/')}/Backups"
            }
            if (ruleLabelInput.isBlank()) {
              ruleLabelInput = "DCIM Backup"
            }
            showAddRuleDialog = true
          },
          modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("wifi_add_backup_rule_button"),
        ) {
          Icon(
            imageVector = Icons.Outlined.Add,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(stringResource(R.string.action_add_backup_rule), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
      }

      if (wifiSync.isSyncing) {
        Text(
          text = "Mirroring backup folders…",
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.primary,
        )
      } else {
        wifiSync.lastSummary?.let { summary ->
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
            modifier = Modifier.fillMaxWidth().testTag("wifi_sync_summary_banner"),
          ) {
            Column(
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
              verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
              Text(
                text = summary.message.ifBlank { "Backup sync checked" },
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
                color =
                  if (summary.errorCount > 0) RoseError
                  else MaterialTheme.colorScheme.onSurface,
              )
              if (summary.bytesCopied > 0L || summary.skippedFiles > 0) {
                Text(
                  text =
                    "${summary.syncedFiles} copied (${DeviceStats.formatBytes(summary.bytesCopied)}) • ${summary.skippedFiles} up-to-date" +
                      (summary.ssid?.let { " • Wi-Fi: $it" } ?: ""),
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
          }
        }
      }

      if (wifiSync.rules.isEmpty()) {
        Text(
          text = stringResource(R.string.empty_backup_rules),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      } else {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          wifiSync.rules.forEach { rule ->
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
              modifier = Modifier.fillMaxWidth().testTag("backup_rule_row_${rule.id}"),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Icon(
                  imageVector = Icons.Outlined.FolderOpen,
                  contentDescription = null,
                  tint = if (rule.enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                  modifier = Modifier.size(20.dp),
                )
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                  Text(
                    text = rule.label,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                  Text(
                    text = "${rule.sourceDirPath} → ${if (rule.destDirPath.startsWith("content://")) "SAF Drive" else rule.destDirPath}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
                Switch(
                  checked = rule.enabled,
                  onCheckedChange = { onToggleBackupRule(rule.id, it) },
                  modifier = Modifier.testTag("backup_rule_switch_${rule.id}"),
                )
                IconButton(
                  onClick = { onRemoveBackupRule(rule.id) },
                  modifier = Modifier.testTag("backup_rule_delete_${rule.id}"),
                ) {
                  Icon(
                    imageVector = Icons.Outlined.DeleteOutline,
                    contentDescription = "Remove backup rule ${rule.label}",
                    tint = RoseError,
                    modifier = Modifier.size(20.dp),
                  )
                }
              }
            }
          }
        }
      }
    }
  }

  if (showAddRuleDialog) {
    val srcPresets =
      listOf(
        "DCIM" to "${settings.rootPath.trimEnd('/')}/DCIM",
        "Download" to "${settings.rootPath.trimEnd('/')}/Download",
        "Documents" to "${settings.rootPath.trimEnd('/')}/Documents",
        "Pictures" to "${settings.rootPath.trimEnd('/')}/Pictures",
      )
    AlertDialog(
      onDismissRequest = { showAddRuleDialog = false },
      modifier = Modifier.testTag("add_backup_rule_dialog"),
      title = { Text(stringResource(R.string.action_add_backup_rule)) },
      text = {
        Column(
          modifier = Modifier.verticalScroll(rememberScrollState()),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          OutlinedTextField(
            value = ruleLabelInput,
            onValueChange = { ruleLabelInput = it.take(48) },
            label = { Text(stringResource(R.string.label_backup_name)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("backup_rule_label_input"),
          )
          Text(
            text = "Quick Source Presets",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            srcPresets.forEach { (name, path) ->
              FilterChip(
                selected = ruleSourceInput == path,
                onClick = {
                  ruleSourceInput = path
                  if (ruleLabelInput.isBlank() || srcPresets.any { ruleLabelInput == "${it.first} Backup" }) {
                    ruleLabelInput = "$name Backup"
                  }
                },
                label = { Text(name) },
                modifier = Modifier.heightIn(min = 48.dp),
              )
            }
          }
          OutlinedTextField(
            value = ruleSourceInput,
            onValueChange = { ruleSourceInput = it },
            label = { Text(stringResource(R.string.label_backup_source)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("backup_rule_source_input"),
          )
          val destVolumes = uiState.storageVolumes.filter { it.readable && it.writable }
          if (destVolumes.isNotEmpty()) {
            Text(
              text = "Destination Drives",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(6.dp),
              verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              destVolumes.forEach { vol ->
                val target =
                  if (vol.hasSafGrant && vol.accessSource == "saf" && !vol.treeUri.isNullOrBlank()) {
                    vol.treeUri
                  } else {
                    "${vol.rootDir.absolutePath.trimEnd('/')}/Backups"
                  }
                FilterChip(
                  selected = ruleDestInput == target,
                  onClick = { ruleDestInput = target },
                  label = { Text(vol.label) },
                  modifier = Modifier.heightIn(min = 48.dp),
                )
              }
            }
          }
          OutlinedTextField(
            value = ruleDestInput,
            onValueChange = { ruleDestInput = it },
            label = { Text(stringResource(R.string.label_backup_dest)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("backup_rule_dest_input"),
          )
          ruleDialogError?.let { err ->
            Text(
              text = err,
              style = MaterialTheme.typography.bodySmall,
              color = RoseError,
            )
          }
        }
      },
      confirmButton = {
        Button(
          onClick = {
            val (ok, msg) = onAddBackupRule(ruleLabelInput, ruleSourceInput, ruleDestInput)
            if (ok) {
              showAddRuleDialog = false
              ruleLabelInput = ""
              ruleSourceInput = ""
              ruleDestInput = ""
              ruleDialogError = null
            } else {
              ruleDialogError = msg.ifBlank { "Please enter valid folders." }
            }
          },
          modifier = Modifier.heightIn(min = 48.dp).testTag("backup_rule_save_button"),
        ) {
          Text("Save Rule")
        }
      },
      dismissButton = {
        TextButton(
          onClick = { showAddRuleDialog = false },
          modifier = Modifier.heightIn(min = 48.dp),
        ) {
          Text(stringResource(R.string.action_cancel))
        }
      },
    )
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GuestModeAndSharesCard(
  uiState: MainUiState,
  baseUrl: String,
  browseCandidates: List<Pair<String, Boolean>>,
  onTogglePublicGuestReadOnly: (Boolean) -> Unit,
  onToggleGuestPinMode: (Boolean) -> Unit,
  onSaveGuestPin: (String) -> Unit,
  onClearGuestPin: () -> Unit,
  onCreateShare: (relPath: String, isDir: Boolean?, ttlMinutes: Int, maxUses: Int) -> Unit,
  onRevokeShare: (String) -> Unit,
  onClearInactiveShares: () -> Unit,
  onCopyShareUrl: (String) -> Unit,
) {
  val settings = uiState.settings
  var guestPinInput by rememberSaveable { mutableStateOf("") }
  var sharePathInput by rememberSaveable { mutableStateOf("/") }
  var selectedTtlMinutes by rememberSaveable { mutableIntStateOf(60) }
  var selectedMaxUses by rememberSaveable { mutableIntStateOf(0) }
  var qrShareUrl by remember { mutableStateOf<String?>(null) }
  val cleanBaseUrl = baseUrl.trimEnd('/')

  ElevatedCard(
    modifier = Modifier.fillMaxWidth().testTag("guest_mode_shares_card"),
    shape = RoundedCornerShape(18.dp),
    colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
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
        ) {
          Icon(
            imageVector = Icons.Outlined.Visibility,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
          )
          Text(
            text = stringResource(R.string.section_guest_mode),
            style = MaterialTheme.typography.titleMedium,
          )
        }
      }

      ToggleSettingRow(
        icon = Icons.Outlined.Visibility,
        title = stringResource(R.string.label_public_guest_readonly),
        subtitle = stringResource(R.string.desc_public_guest_readonly),
        checked = settings.publicGuestReadOnly,
        onCheckedChange = onTogglePublicGuestReadOnly,
        testTag = "public_guest_readonly_switch",
      )

      if (settings.pinLockEnabled && settings.pinConfigured) {
        HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)

        ToggleSettingRow(
          icon = Icons.Outlined.Lock,
          title = stringResource(R.string.label_guest_pin_enable),
          subtitle = stringResource(R.string.desc_guest_pin_enable),
          checked = settings.guestModeEnabled && settings.guestPinConfigured,
          onCheckedChange = onToggleGuestPinMode,
          testTag = "guest_pin_switch",
        )

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.Top,
        ) {
          OutlinedTextField(
            value = guestPinInput,
            onValueChange = { raw -> guestPinInput = raw.filter { it.isDigit() || it.isLetter() }.take(12) },
            label = { Text(if (settings.guestPinConfigured) "New Guest PIN (4–12)" else "Guest PIN (4–12)") },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword, imeAction = ImeAction.Done),
            keyboardActions =
              KeyboardActions(
                onDone = {
                  if (guestPinInput.isNotBlank()) {
                    onSaveGuestPin(guestPinInput)
                    guestPinInput = ""
                  }
                }
              ),
            modifier = Modifier.weight(1f).testTag("guest_pin_input"),
          )
          Button(
            onClick = {
              onSaveGuestPin(guestPinInput)
              if (guestPinInput.trim().length >= com.example.ServerPreferences.MIN_PIN_LEN) {
                guestPinInput = ""
              }
            },
            modifier = Modifier.padding(top = 6.dp).testTag("save_guest_pin_button"),
          ) {
            Text("Save")
          }
        }

        if (settings.guestPinConfigured) {
          OutlinedButton(
            onClick = onClearGuestPin,
            modifier = Modifier.testTag("clear_guest_pin_button"),
          ) {
            Text("Clear Guest PIN")
          }
        }
      }

      HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Icon(
            imageVector = Icons.Outlined.Link,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.secondary,
            modifier = Modifier.size(18.dp),
          )
          Text(
            text = stringResource(R.string.share_links_title),
            style = MaterialTheme.typography.titleMedium,
          )
        }
        if (uiState.activeShares.any { !it.isActive() }) {
          TextButton(onClick = onClearInactiveShares) {
            Text("Clear Expired")
          }
        }
      }

      if (browseCandidates.isNotEmpty()) {
        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          browseCandidates.take(12).forEach { (relPath, isDir) ->
            FilterChip(
              selected = sharePathInput == relPath,
              onClick = { sharePathInput = relPath },
              label = {
                Text(
                  text = if (relPath == "/") "Root (/)" else if (isDir) "${relPath.trimStart('/')}/" else relPath.trimStart('/'),
                  maxLines = 1,
                )
              },
            )
          }
        }
      }

      OutlinedTextField(
        value = sharePathInput,
        onValueChange = { sharePathInput = it },
        label = { Text("Shared path (e.g. / or /Downloads/video.mp4)") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag("share_path_input"),
      )

      Text(
        text = "Link Expiration",
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        val ttlOptions = listOf(15 to "15m", 60 to "1h", 1440 to "24h", 10080 to "7d", 0 to "No expiry")
        ttlOptions.forEach { (mins, label) ->
          FilterChip(
            selected = selectedTtlMinutes == mins,
            onClick = { selectedTtlMinutes = mins },
            label = { Text(label) },
          )
        }
      }

      Text(
        text = "Max Uses",
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        val useOptions = listOf(0 to "Unlimited", 1 to "1 use", 5 to "5 uses", 20 to "20 uses")
        useOptions.forEach { (uses, label) ->
          FilterChip(
            selected = selectedMaxUses == uses,
            onClick = { selectedMaxUses = uses },
            label = { Text(label) },
          )
        }
      }

      Button(
        onClick = {
          val match = browseCandidates.firstOrNull { it.first == sharePathInput }
          onCreateShare(sharePathInput, match?.second, selectedTtlMinutes, selectedMaxUses)
        },
        modifier = Modifier.fillMaxWidth().testTag("create_share_link_button"),
      ) {
        Icon(
          imageVector = Icons.Outlined.Link,
          contentDescription = null,
          modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(stringResource(R.string.share_links_create))
      }

      if (uiState.activeShares.isNotEmpty()) {
        HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
        uiState.activeShares.take(10).forEach { entry ->
          ShareLinkRow(
            entry = entry,
            shareUrl = if (cleanBaseUrl.isNotEmpty()) "$cleanBaseUrl/s/${entry.token}" else "/s/${entry.token}",
            onCopy = onCopyShareUrl,
            onShowQr = { url -> qrShareUrl = url },
            onRevoke = { onRevokeShare(entry.token) },
          )
        }
      }
    }
  }

  val activeQrUrl = qrShareUrl
  if (!activeQrUrl.isNullOrBlank()) {
    val qrBitmap = remember(activeQrUrl) { QrCodeGenerator.renderBitmap(activeQrUrl, 512) }
    AlertDialog(
      onDismissRequest = { qrShareUrl = null },
      title = { Text("Share Link QR") },
      text = {
        Column(
          modifier = Modifier.fillMaxWidth(),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Surface(color = Color.White, shape = RoundedCornerShape(12.dp)) {
            Image(
              bitmap = qrBitmap.asImageBitmap(),
              contentDescription = stringResource(R.string.cd_qr_code),
              modifier = Modifier.size(210.dp).padding(10.dp),
            )
          }
          Text(
            text = activeQrUrl,
            style = MaterialTheme.typography.labelSmall,
            fontFamily = FontFamily.Monospace,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
          )
        }
      },
      confirmButton = {
        Button(onClick = { onCopyShareUrl(activeQrUrl) }) {
          Text("Copy Link")
        }
      },
      dismissButton = {
        TextButton(onClick = { qrShareUrl = null }) {
          Text("Close")
        }
      },
    )
  }
}

@Composable
private fun ShareLinkRow(
  entry: ShareLinkEntry,
  shareUrl: String,
  onCopy: (String) -> Unit,
  onShowQr: (String) -> Unit,
  onRevoke: () -> Unit,
) {
  val now = System.currentTimeMillis()
  val isActive = entry.isActive(now)
  val statusLabel =
    when {
      entry.isExpired(now) -> "Expired"
      entry.isExhausted() -> "Limit reached"
      entry.expiresAtMs > 0L -> {
        val remMin = ((entry.expiresAtMs - now + 59_999L) / 60_000L).coerceAtLeast(1L)
        if (remMin >= 60L) "${remMin / 60L}h left" else "${remMin}m left"
      }
      else -> "Active"
    }
  val usesLabel =
    if (entry.maxUses > 0) "${entry.useCount}/${entry.maxUses} uses"
    else "${entry.useCount} uses"

  Surface(
    shape = RoundedCornerShape(12.dp),
    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
    modifier = Modifier.fillMaxWidth().testTag("share_row_${entry.token}"),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text = entry.label,
          style = MaterialTheme.typography.bodyMedium,
          fontWeight = FontWeight.SemiBold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = "${entry.relPath} • $statusLabel • $usesLabel",
          style = MaterialTheme.typography.labelSmall,
          color = if (isActive) MaterialTheme.colorScheme.onSurfaceVariant else RoseError,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      IconButton(onClick = { onCopy(shareUrl) }) {
        Icon(
          imageVector = Icons.Outlined.ContentCopy,
          contentDescription = "Copy share link",
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(18.dp),
        )
      }
      IconButton(onClick = { onShowQr(shareUrl) }) {
        Icon(
          imageVector = Icons.Outlined.QrCode2,
          contentDescription = "Show QR code for share link",
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(18.dp),
        )
      }
      IconButton(onClick = onRevoke) {
        Icon(
          imageVector = Icons.Outlined.DeleteOutline,
          contentDescription = "Revoke share link",
          tint = RoseError,
          modifier = Modifier.size(18.dp),
        )
      }
    }
  }
}

@Composable
fun BrandFooter() {
  Surface(
    modifier = Modifier.fillMaxWidth().testTag("brand_footer"),
    shape = RoundedCornerShape(14.dp),
    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
      horizontalArrangement = Arrangement.Center,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = "${stringResource(R.string.app_name)} \u2022 ${stringResource(R.string.brand_credit)}",
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}
