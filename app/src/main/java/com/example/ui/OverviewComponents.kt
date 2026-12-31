package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.BatteryStd
import androidx.compose.material.icons.outlined.BrightnessHigh
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.FlashlightOff
import androidx.compose.material.icons.outlined.FlashlightOn
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material.icons.outlined.ListAlt
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.OpenInBrowser
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.SdStorage
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material.icons.outlined.Thermostat
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ActiveTransferEntry
import com.example.DeviceStats
import com.example.MainUiState
import com.example.R
import com.example.ServerRuntimeState
import com.example.ServerStatus
import com.example.lanfilebox.HostAudioStatus
import com.example.lanfilebox.HostPlaybackState
import com.example.lanfilebox.HostUtilitiesStatus
import com.example.ui.theme.AmberAccent
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.RoseError
import java.util.Locale

@Composable
fun SectionHeader(
  title: String,
  subtitle: String? = null,
) {
  Column(
    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp),
    verticalArrangement = Arrangement.spacedBy(2.dp),
  ) {
    Text(
      text = title,
      style = MaterialTheme.typography.titleMedium,
      color = MaterialTheme.colorScheme.primary,
      fontWeight = FontWeight.SemiBold,
    )
    if (!subtitle.isNullOrBlank()) {
      Text(
        text = subtitle,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Composable
fun OverviewHeroCard(
  uiState: MainUiState,
  onToggleServer: () -> Unit,
  onRestartServer: () -> Unit,
  onCopyUrl: (String) -> Unit,
  onOpenLocalBrowser: (String) -> Unit,
  onToggleQr: () -> Unit,
) {
  val runtime = uiState.runtime
  val isRunning = runtime.status == ServerStatus.RUNNING
  val isStarting = runtime.status == ServerStatus.STARTING
  val isError = runtime.status == ServerStatus.ERROR
  val displayUrl = uiState.activeDisplayUrl
  val activeServiceCount = if (isRunning) 4 else 0

  val infiniteTransition = rememberInfiniteTransition(label = "heroStatusPulse")
  val pulseAlpha by
    infiniteTransition.animateFloat(
      initialValue = 0.4f,
      targetValue = 1f,
      animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
      label = "heroPulseAlpha",
    )

  val statusColor =
    when (runtime.status) {
      ServerStatus.RUNNING -> EmeraldOnline
      ServerStatus.STARTING -> AmberAccent
      ServerStatus.ERROR -> RoseError
      ServerStatus.STOPPED -> MaterialTheme.colorScheme.onSurfaceVariant
    }

  val statusShort =
    when (runtime.status) {
      ServerStatus.RUNNING -> stringResource(R.string.status_running_short)
      ServerStatus.STARTING -> stringResource(R.string.status_starting)
      ServerStatus.ERROR -> stringResource(R.string.status_error)
      ServerStatus.STOPPED -> stringResource(R.string.status_stopped_short)
    }

  ElevatedCard(
    modifier = Modifier.fillMaxWidth().testTag("overview_hero_card"),
    shape = RoundedCornerShape(24.dp),
    colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
  ) {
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
          .padding(18.dp)
    ) {
      Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Surface(
            shape = RoundedCornerShape(999.dp),
            color = statusColor.copy(alpha = 0.14f),
            border = BorderStroke(1.dp, statusColor.copy(alpha = 0.35f)),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Box(
                modifier =
                  Modifier.size(8.dp)
                    .clip(CircleShape)
                    .background(statusColor.copy(alpha = if (isRunning) pulseAlpha else 1f))
              )
              Text(
                text = statusShort,
                style = MaterialTheme.typography.labelMedium,
                color = statusColor,
                fontWeight = FontWeight.SemiBold,
              )
            }
          }

          Text(
            text = uiState.deviceStats.deviceModel,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
              text = if (isRunning) "$activeServiceCount of 4 services" else "Services paused",
              style = MaterialTheme.typography.titleLarge,
              fontWeight = FontWeight.Bold,
            )
            Text(
              text =
                if (isRunning) {
                  "HTTP Server \u2022 Audio \u2022 Phone & BT \u2022 Controls"
                } else {
                  "Tap Start to open LAN portal"
                },
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }

          Spacer(modifier = Modifier.width(10.dp))

          Button(
            onClick = onToggleServer,
            shape = RoundedCornerShape(999.dp),
            colors =
              ButtonDefaults.buttonColors(
                containerColor = if (isRunning || isStarting) RoseError else MaterialTheme.colorScheme.primary
              ),
            modifier = Modifier.testTag("server_toggle_button"),
          ) {
            Text(
              text = if (isRunning || isStarting) "Stop" else "Start",
              fontWeight = FontWeight.SemiBold,
            )
          }
        }

        if (isError && !runtime.errorMessage.isNullOrBlank()) {
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = RoseError.copy(alpha = 0.14f),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text(
              text = runtime.errorMessage,
              style = MaterialTheme.typography.bodySmall,
              color = RoseError,
              modifier = Modifier.padding(12.dp),
            )
          }
        }

        Surface(
          shape = RoundedCornerShape(18.dp),
          color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column {
            Row(
              modifier =
                Modifier.fillMaxWidth()
                  .clickable(enabled = isRunning) {
                    onOpenLocalBrowser("${runtime.urlScheme}://127.0.0.1:${runtime.port}")
                  }
                  .padding(horizontal = 14.dp, vertical = 12.dp)
                  .testTag("open_local_button"),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                  text = if (isRunning) "Open dashboard" else "Configured LAN URL",
                  style = MaterialTheme.typography.labelMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                  text = displayUrl,
                  style = MaterialTheme.typography.titleMedium,
                  color = MaterialTheme.colorScheme.primary,
                  fontWeight = FontWeight.SemiBold,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
              Icon(
                imageVector = Icons.Outlined.OpenInBrowser,
                contentDescription = stringResource(R.string.action_open_browser),
                tint = MaterialTheme.colorScheme.primary,
              )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.12f))

            Row(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 2.dp),
              horizontalArrangement = Arrangement.SpaceEvenly,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier =
                  Modifier.minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { onCopyUrl(displayUrl) }
                    .padding(horizontal = 12.dp, vertical = 12.dp)
                    .testTag("copy_url_button"),
              ) {
                Icon(
                  imageVector = Icons.Outlined.ContentCopy,
                  contentDescription = stringResource(R.string.cd_copy_url),
                  tint = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                  text = "Copy",
                  style = MaterialTheme.typography.labelMedium,
                  color = MaterialTheme.colorScheme.primary,
                )
              }

              Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier =
                  Modifier.minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onToggleQr)
                    .padding(horizontal = 12.dp, vertical = 12.dp)
                    .testTag("qr_toggle_button"),
              ) {
                Icon(
                  imageVector = Icons.Outlined.QrCode2,
                  contentDescription = stringResource(R.string.action_show_qr),
                  tint = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                  text = if (uiState.showQrCode) "Hide QR" else "QR",
                  style = MaterialTheme.typography.labelMedium,
                  color = MaterialTheme.colorScheme.primary,
                )
              }

              if (isRunning) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  modifier =
                    Modifier.minimumInteractiveComponentSize()
                      .clip(RoundedCornerShape(10.dp))
                      .clickable(onClick = onRestartServer)
                      .padding(horizontal = 12.dp, vertical = 12.dp)
                      .testTag("restart_server_button"),
                ) {
                  Icon(
                    imageVector = Icons.Outlined.Refresh,
                    contentDescription = stringResource(R.string.action_restart_server),
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp),
                  )
                  Spacer(modifier = Modifier.width(6.dp))
                  Text(
                    text = "Restart",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                  )
                }
              }
            }
          }
        }

        AnimatedVisibility(visible = uiState.showQrCode) {
          QrCodePanel(url = displayUrl)
        }
      }
    }
  }
}

@Composable
fun VitalsGridSection(
  stats: DeviceStats,
  runtime: ServerRuntimeState,
) {
  Column(
    modifier = Modifier.fillMaxWidth().testTag("device_telemetry_card"),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    SectionHeader(title = "Vitals")

    val tempRatio = if (stats.batteryTempC > 0f) (stats.batteryTempC / 60f).coerceIn(0.08f, 1f) else 0.4f
    val tempValue =
      if (stats.batteryTempC > 0f) String.format(Locale.US, "%.0f \u00B0C", stats.batteryTempC)
      else "-- \u00B0C"
    val voltSub =
      if (stats.batteryVoltageMv > 0) String.format(Locale.US, "%.2fV \u2022 %s", stats.batteryVoltageMv / 1000f, stats.thermalStatus)
      else stats.thermalStatus

    val netRateRatio =
      if (stats.wifiConnected) (0.25f + (stats.wifiSignalLevel.coerceIn(0, 4) * 0.18f)).coerceIn(0.1f, 1f)
      else 0.08f
    val netRxText = "\u2193 ${DeviceStats.formatRateBytes(stats.rxBytesPerSec)}"
    val netTxText =
      if (stats.wifiLinkMbps > 0) "\u2191 ${DeviceStats.formatRateBytes(stats.txBytesPerSec)} \u2022 ${stats.wifiLinkMbps}M"
      else "\u2191 ${DeviceStats.formatRateBytes(stats.txBytesPerSec)}"

    val vitalTiles: List<@Composable (Modifier) -> Unit> =
      listOf(
        { tileModifier ->
          val animatedBattery by animateIntAsState(
            targetValue = stats.batteryPercent.coerceIn(0, 100),
            animationSpec = tween(durationMillis = 600, easing = FastOutSlowInEasing),
            label = "overview_battery_pct",
          )
          VitalTileCard(
            modifier = tileModifier,
            testTag = "vital_card_battery",
            label = "Battery",
            value = "$animatedBattery%",
            subtitle = if (stats.isCharging) "Charging" else "On battery",
            progress = (stats.batteryPercent / 100f).coerceIn(0.05f, 1f),
            ringColor =
              when {
                stats.batteryPercent <= 20 -> RoseError
                stats.isCharging -> EmeraldOnline
                else -> AmberAccent
              },
            icon = if (stats.isCharging) Icons.Outlined.BatteryChargingFull else Icons.Outlined.BatteryStd,
            pulseGauge = stats.isCharging || stats.batteryPercent <= 15,
          )
        },
        { tileModifier ->
          VitalTileCard(
            modifier = tileModifier,
            testTag = "vital_card_temperature",
            label = "Temperature",
            value = tempValue,
            subtitle = voltSub,
            progress = tempRatio,
            ringColor = if (stats.batteryTempC >= 42f) RoseError else AmberAccent,
            icon = Icons.Outlined.Thermostat,
            pulseGauge = stats.batteryTempC >= 42f,
          )
        },
        { tileModifier ->
          val animatedCpu by animateIntAsState(
            targetValue = stats.cpuLoadPercent.coerceIn(0, 100),
            animationSpec = tween(durationMillis = 550, easing = FastOutSlowInEasing),
            label = "overview_cpu_pct",
          )
          VitalTileCard(
            modifier = tileModifier,
            testTag = "vital_card_cpu",
            label = "CPU",
            value = "$animatedCpu%",
            subtitle = "${stats.cpuCores} cores",
            progress = (stats.cpuLoadPercent / 100f).coerceIn(0.06f, 1f),
            ringColor =
              when {
                stats.cpuLoadPercent >= 85 -> RoseError
                stats.cpuLoadPercent >= 65 -> AmberAccent
                else -> MaterialTheme.colorScheme.primary
              },
            icon = Icons.Outlined.Speed,
            pulseGauge = stats.cpuLoadPercent >= 75,
          )
        },
        { tileModifier ->
          VitalTileCard(
            modifier = tileModifier,
            testTag = "vital_card_memory",
            label = "Memory",
            value = if (stats.ramTotalBytes > 0L) DeviceStats.formatBytes(stats.ramAvailBytes) else "--",
            subtitle =
              if (stats.ramTotalBytes > 0L) "free of ${DeviceStats.formatBytes(stats.ramTotalBytes)}"
              else "Unavailable",
            progress = (stats.ramUsedPercent / 100f).coerceIn(0.06f, 1f),
            ringColor = MaterialTheme.colorScheme.secondary,
            icon = Icons.Outlined.Memory,
          )
        },
        { tileModifier ->
          VitalTileCard(
            modifier = tileModifier,
            testTag = "vital_card_storage",
            label = "Storage",
            value = DeviceStats.formatBytes(stats.freeBytes),
            subtitle = "free of ${DeviceStats.formatBytes(stats.totalBytes)}",
            progress = (stats.usedPercent / 100f).coerceIn(0.06f, 1f),
            ringColor = EmeraldOnline,
            icon = Icons.Outlined.SdStorage,
          )
        },
        { tileModifier ->
          VitalTileCard(
            modifier = tileModifier,
            testTag = "vital_card_network",
            label = "Network",
            value = netRxText,
            subtitle = netTxText,
            progress = netRateRatio,
            ringColor = MaterialTheme.colorScheme.primary,
            icon = Icons.Outlined.SwapVert,
          )
        },
      )

    ResponsiveTileGrid(tiles = vitalTiles, maxColumnsWide = 3)

    val uptimeLabel =
      if (runtime.status == ServerStatus.RUNNING) DeviceStats.formatDuration(runtime.currentUptimeMs())
      else "Server stopped"
    Text(
      text = "${stats.formattedWifiSummary()} \u2022 Up: $uptimeLabel \u2022 ${DeviceStats.formatBytes(runtime.bytesServed)} served",
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.padding(horizontal = 4.dp),
    )
  }
}

@Composable
private fun ResponsiveTileGrid(
  tiles: List<@Composable (Modifier) -> Unit>,
  maxColumnsWide: Int = 3,
) {
  BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
    val columns =
      when {
        maxWidth >= 600.dp -> maxColumnsWide.coerceAtMost(tiles.size).coerceAtLeast(1)
        maxWidth >= 280.dp -> 2.coerceAtMost(tiles.size).coerceAtLeast(1)
        else -> 1
      }
    if (columns == 1) {
      Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        tiles.forEach { renderTile ->
          renderTile(Modifier.fillMaxWidth())
        }
      }
    } else {
      Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        tiles.chunked(columns).forEach { rowTiles ->
          Row(
            modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Max),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            rowTiles.forEach { renderTile ->
              renderTile(Modifier.weight(1f).fillMaxHeight())
            }
            repeat(columns - rowTiles.size) {
              Spacer(modifier = Modifier.weight(1f))
            }
          }
        }
      }
    }
  }
}

@Composable
private fun VitalTileCard(
  modifier: Modifier = Modifier,
  testTag: String,
  label: String,
  value: String,
  subtitle: String,
  progress: Float,
  ringColor: Color,
  icon: ImageVector,
  pulseGauge: Boolean = false,
) {
  ElevatedCard(
    modifier = modifier.testTag(testTag),
    shape = RoundedCornerShape(18.dp),
    colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        RingGaugeIcon(
          progress = progress,
          color = ringColor,
          icon = icon,
          pulse = pulseGauge,
        )
        Text(
          text = label,
          style = MaterialTheme.typography.labelLarge,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text = value,
          style = MaterialTheme.typography.titleLarge,
          fontWeight = FontWeight.Bold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = subtitle,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
  }
}

@Composable
private fun RingGaugeIcon(
  progress: Float,
  color: Color,
  icon: ImageVector,
  pulse: Boolean = false,
) {
  val trackColor = MaterialTheme.colorScheme.surfaceVariant
  val animatedProgress by animateFloatAsState(
    targetValue = progress.coerceIn(0f, 1f),
    animationSpec = tween(durationMillis = 680, easing = FastOutSlowInEasing),
    label = "ring_gauge_progress",
  )
  val animatedColor by animateColorAsState(
    targetValue = color,
    animationSpec = tween(durationMillis = 450, easing = FastOutSlowInEasing),
    label = "ring_gauge_color",
  )
  val pulseAlpha =
    if (pulse) {
      val transition = rememberInfiniteTransition(label = "ring_gauge_pulse")
      val anim by transition.animateFloat(
        initialValue = 0.08f,
        targetValue = 0.28f,
        animationSpec = infiniteRepeatable(
          animation = tween(durationMillis = 1200, easing = FastOutSlowInEasing),
          repeatMode = RepeatMode.Reverse,
        ),
        label = "ring_pulse_alpha",
      )
      anim
    } else {
      0f
    }

  Box(
    modifier = Modifier.size(34.dp),
    contentAlignment = Alignment.Center,
  ) {
    Canvas(modifier = Modifier.size(34.dp)) {
      if (pulseAlpha > 0f) {
        drawCircle(color = animatedColor.copy(alpha = pulseAlpha))
      }
      val stroke = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
      drawArc(
        color = trackColor,
        startAngle = 0f,
        sweepAngle = 360f,
        useCenter = false,
        style = stroke,
      )
      drawArc(
        color = animatedColor,
        startAngle = -90f,
        sweepAngle = 360f * animatedProgress,
        useCenter = false,
        style = stroke,
      )
    }
    Icon(
      imageVector = icon,
      contentDescription = null,
      tint = animatedColor,
      modifier = Modifier.size(16.dp),
    )
  }
}

@Composable
fun ServicesStackSection(
  uiState: MainUiState,
  onOpenControls: () -> Unit,
  onOpenSettings: () -> Unit,
) {
  var logsExpanded by rememberSaveable { mutableStateOf(false) }
  val isRunning = uiState.runtime.status == ServerStatus.RUNNING
  val audio = uiState.hostAudio

  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    SectionHeader(title = "Services")

    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
      val audioStatusText =
        when (audio.state) {
          HostPlaybackState.PLAYING -> "Playing"
          HostPlaybackState.PAUSED -> "Paused"
          HostPlaybackState.STOPPED -> "Idle"
        }
      val audioStatusColor =
        when (audio.state) {
          HostPlaybackState.PLAYING -> EmeraldOnline
          HostPlaybackState.PAUSED -> AmberAccent
          HostPlaybackState.STOPPED -> MaterialTheme.colorScheme.onSurfaceVariant
        }
      val audioIconTint =
        if (audio.state == HostPlaybackState.PLAYING) EmeraldOnline
        else MaterialTheme.colorScheme.primary

      if (maxWidth >= 600.dp) {
        Row(
          modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Max),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          ServiceStatusRowCard(
            modifier = Modifier.weight(1f).fillMaxHeight(),
            testTag = "service_http_card",
            icon = Icons.Outlined.Dns,
            iconTint = if (isRunning) EmeraldOnline else MaterialTheme.colorScheme.primary,
            title = "HTTP File Server",
            subtitle = "Browse, upload, ZIP & stream on port ${uiState.settings.port}",
            statusText = if (isRunning) "Running" else "Stopped",
            statusColor = if (isRunning) EmeraldOnline else MaterialTheme.colorScheme.onSurfaceVariant,
            onClick = onOpenSettings,
          )
          ServiceStatusRowCard(
            modifier = Modifier.weight(1f).fillMaxHeight(),
            testTag = "service_audio_card",
            icon = Icons.Outlined.MusicNote,
            iconTint = audioIconTint,
            title = "Host Audio Player",
            subtitle = audio.trackName.ifBlank { "Manage host music & playback queue" },
            statusText = audioStatusText,
            statusColor = audioStatusColor,
            onClick = onOpenControls,
          )
        }
      } else {
        Column(
          modifier = Modifier.fillMaxWidth(),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          ServiceStatusRowCard(
            modifier = Modifier.fillMaxWidth(),
            testTag = "service_http_card",
            icon = Icons.Outlined.Dns,
            iconTint = if (isRunning) EmeraldOnline else MaterialTheme.colorScheme.primary,
            title = "HTTP File Server",
            subtitle = "Browse, upload, ZIP & stream on port ${uiState.settings.port}",
            statusText = if (isRunning) "Running" else "Stopped",
            statusColor = if (isRunning) EmeraldOnline else MaterialTheme.colorScheme.onSurfaceVariant,
            onClick = onOpenSettings,
          )
          ServiceStatusRowCard(
            modifier = Modifier.fillMaxWidth(),
            testTag = "service_audio_card",
            icon = Icons.Outlined.MusicNote,
            iconTint = audioIconTint,
            title = "Host Audio Player",
            subtitle = audio.trackName.ifBlank { "Manage host music & playback queue" },
            statusText = audioStatusText,
            statusColor = audioStatusColor,
            onClick = onOpenControls,
          )
        }
      }
    }

    ElevatedCard(
      modifier =
        Modifier.fillMaxWidth()
          .clip(RoundedCornerShape(18.dp))
          .clickable { logsExpanded = !logsExpanded }
          .testTag("service_logs_card"),
      shape = RoundedCornerShape(18.dp),
      colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
      Column(modifier = Modifier.fillMaxWidth()) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
          horizontalArrangement = Arrangement.spacedBy(12.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Box(
            modifier =
              Modifier.size(40.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              imageVector = Icons.Outlined.ListAlt,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(20.dp),
            )
          }
          Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
              text = "Service logs",
              style = MaterialTheme.typography.titleSmall,
              fontWeight = FontWeight.SemiBold,
            )
            Text(
              text =
                uiState.runtime.lastActivity?.let { "$it \u2022 ${uiState.runtime.requestsHandled} reqs" }
                  ?: "Recent activity across services (${uiState.runtime.requestsHandled} reqs)",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
          Icon(
            imageVector = if (logsExpanded) Icons.Outlined.ExpandLess else Icons.Outlined.ChevronRight,
            contentDescription = "Toggle service logs",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }

        AnimatedVisibility(visible = logsExpanded) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
            if (uiState.runtime.recentRequests.isEmpty()) {
              Text(
                text = "No HTTP requests recorded yet.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            } else {
              uiState.runtime.recentRequests.take(8).forEach { entry ->
                Text(
                  text = "[${entry.time}] ${entry.method} ${entry.path} -> HTTP ${entry.statusCode} (${DeviceStats.formatBytes(entry.bytes)})",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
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
private fun ServiceStatusRowCard(
  modifier: Modifier = Modifier,
  testTag: String,
  icon: ImageVector,
  iconTint: Color,
  title: String,
  subtitle: String,
  statusText: String,
  statusColor: Color,
  onClick: () -> Unit,
) {
  ElevatedCard(
    modifier =
      modifier
        .clip(RoundedCornerShape(18.dp))
        .clickable(onClick = onClick)
        .testTag(testTag),
    shape = RoundedCornerShape(18.dp),
    colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
      horizontalArrangement = Arrangement.spacedBy(12.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Box(
        modifier =
          Modifier.size(40.dp)
            .clip(CircleShape)
            .background(iconTint.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = icon,
          contentDescription = null,
          tint = iconTint,
          modifier = Modifier.size(20.dp),
        )
      }
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text = title,
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.SemiBold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = subtitle,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      Surface(
        shape = RoundedCornerShape(999.dp),
        color = statusColor.copy(alpha = 0.14f),
      ) {
        Text(
          text = statusText,
          style = MaterialTheme.typography.labelSmall,
          color = statusColor,
          fontWeight = FontWeight.SemiBold,
          modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
        )
      }
    }
  }
}

@Composable
fun QuickActionsSection(
  screenAwake: Boolean,
  isRunning: Boolean,
  onToggleScreenAwake: (Boolean) -> Unit,
  onOpenHardware: () -> Unit,
  onOpenAudio: () -> Unit,
  onOpenLocalBrowser: () -> Unit,
  onOpenServerConfig: () -> Unit,
  onOpenPermissions: () -> Unit,
  onOpenSetupGuide: () -> Unit,
) {
  Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    SectionHeader(title = "Quick actions")

    val actionTiles: List<@Composable (Modifier) -> Unit> =
      listOf(
        { tileModifier ->
          QuickActionTile(
            modifier = tileModifier,
            testTag = "quick_action_controls",
            icon = Icons.Outlined.Tune,
            title = "Remote deck",
            subtitle = "Ring, volumes & torch",
            onClick = onOpenHardware,
          )
        },
        { tileModifier ->
          QuickActionTile(
            modifier = tileModifier,
            testTag = "quick_action_browser",
            icon = Icons.Outlined.FolderOpen,
            title = "Web browser",
            subtitle = if (isRunning) "Open web portal" else "Preview portal",
            onClick = onOpenLocalBrowser,
          )
        },
        { tileModifier ->
          QuickActionTile(
            modifier = tileModifier,
            testTag = "quick_action_audio",
            icon = Icons.Outlined.MusicNote,
            title = "Audio queue",
            subtitle = "Host music player",
            onClick = onOpenAudio,
          )
        },
        { tileModifier ->
          QuickActionTile(
            modifier = tileModifier,
            testTag = "quick_action_config",
            icon = Icons.Outlined.Settings,
            title = "Port & folder",
            subtitle = "Change bind & root",
            onClick = onOpenServerConfig,
          )
        },
        { tileModifier ->
          QuickActionTile(
            modifier = tileModifier,
            testTag = "quick_action_permissions",
            icon = Icons.Outlined.Security,
            title = "Permissions",
            subtitle = "Files, camera & DND",
            onClick = onOpenPermissions,
          )
        },
        { tileModifier ->
          QuickActionTile(
            modifier = tileModifier,
            testTag = "quick_action_guide",
            icon = Icons.Outlined.HelpOutline,
            title = "Setup guide",
            subtitle = "Any browser tips",
            onClick = onOpenSetupGuide,
          )
        },
      )

    ResponsiveTileGrid(tiles = actionTiles, maxColumnsWide = 3)

    ElevatedCard(
      modifier = Modifier.fillMaxWidth().testTag("quick_screen_awake_card"),
      shape = RoundedCornerShape(18.dp),
      colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Box(
          modifier =
            Modifier.size(40.dp)
              .clip(CircleShape)
              .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = Icons.Outlined.BrightnessHigh,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(20.dp),
          )
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Text(
            text = stringResource(R.string.label_screen_awake),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
          )
          Text(
            text = "Prevents host display sleep while server runs",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        Switch(
          checked = screenAwake,
          onCheckedChange = onToggleScreenAwake,
          modifier = Modifier.testTag("overview_screen_awake_switch"),
        )
      }
    }
  }
}

@Composable
private fun QuickActionTile(
  modifier: Modifier = Modifier,
  testTag: String,
  icon: ImageVector,
  title: String,
  subtitle: String,
  onClick: () -> Unit,
) {
  ElevatedCard(
    modifier =
      modifier
        .clip(RoundedCornerShape(18.dp))
        .clickable(onClick = onClick)
        .testTag(testTag),
    shape = RoundedCornerShape(18.dp),
    colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Box(
        modifier =
          Modifier.size(38.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = icon,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(20.dp),
        )
      }
      Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text = title,
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.SemiBold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = subtitle,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
  }
}

@Composable
fun OverviewToolsSection(
  utilities: HostUtilitiesStatus,
  onToggleTorch: () -> Unit,
  onToggleRing: () -> Unit,
) {
  Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    SectionHeader(
      title = "Tools",
      subtitle = "Instant hardware controls on host",
    )

    val toolTiles: List<@Composable (Modifier) -> Unit> =
      listOf(
        { tileModifier ->
          QuickActionTile(
            modifier = tileModifier,
            testTag = "quick_tool_torch",
            icon = if (utilities.torchOn) Icons.Outlined.FlashlightOn else Icons.Outlined.FlashlightOff,
            title =
              when {
                !utilities.torchSupported -> "No Flash"
                utilities.torchOn -> "Torch ON"
                else -> "Flashlight"
              },
            subtitle = if (utilities.torchOn) "Tap to turn off" else "Tap to toggle",
            onClick = onToggleTorch,
          )
        },
        { tileModifier ->
          QuickActionTile(
            modifier = tileModifier,
            testTag = "quick_tool_ring",
            icon = Icons.Outlined.NotificationsActive,
            title = if (utilities.ringing) "Stop Ring" else "Find Host",
            subtitle = if (utilities.ringing) "Ringing now" else "Sound ring alert",
            onClick = onToggleRing,
          )
        },
      )

    ResponsiveTileGrid(tiles = toolTiles, maxColumnsWide = 2)
  }
}

@Composable
fun LiveTransfersCard(
  transfers: List<ActiveTransferEntry>,
) {
  if (transfers.isEmpty()) return

  ElevatedCard(
    modifier = Modifier.fillMaxWidth().testTag("live_transfers_card"),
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
          text = stringResource(R.string.section_live_transfers),
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.primary,
          fontWeight = FontWeight.SemiBold,
        )
        Surface(
          shape = RoundedCornerShape(999.dp),
          color = EmeraldOnline.copy(alpha = 0.14f),
        ) {
          Text(
            text = "${transfers.size} active",
            style = MaterialTheme.typography.labelSmall,
            color = EmeraldOnline,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
          )
        }
      }

      transfers.forEachIndexed { idx, entry ->
        if (idx > 0) {
          HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
        }
        val isUpload = entry.direction.equals("upload", ignoreCase = true)
        val dirTint = if (isUpload) AmberAccent else EmeraldOnline
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Box(
              modifier =
                Modifier.size(28.dp)
                  .clip(CircleShape)
                  .background(dirTint.copy(alpha = 0.14f)),
              contentAlignment = Alignment.Center,
            ) {
              Icon(
                imageVector = if (isUpload) Icons.Outlined.ArrowUpward else Icons.Outlined.ArrowDownward,
                contentDescription = if (isUpload) "Upload" else "Download",
                tint = dirTint,
                modifier = Modifier.size(16.dp),
              )
            }
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = entry.fileName,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Text(
                text = "${if (isUpload) "Upload from" else "Download to"} ${entry.clientIp}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
            Text(
              text =
                if (entry.totalBytes > 0L) "${entry.progressPercent}%"
                else DeviceStats.formatBytes(entry.bytesTransferred),
              style = MaterialTheme.typography.labelMedium,
              fontWeight = FontWeight.Bold,
              color = dirTint,
            )
          }

          if (entry.totalBytes > 0L) {
            LinearProgressIndicator(
              progress = { (entry.progressPercent / 100f).coerceIn(0f, 1f) },
              modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(999.dp)),
              color = dirTint,
            )
          } else {
            LinearProgressIndicator(
              modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(999.dp)),
              color = dirTint,
            )
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text(
              text =
                if (entry.totalBytes > 0L) {
                  "${DeviceStats.formatBytes(entry.bytesTransferred)} / ${DeviceStats.formatBytes(entry.totalBytes)}"
                } else {
                  "${DeviceStats.formatBytes(entry.bytesTransferred)} transferred"
                },
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
              text = DeviceStats.formatRateBytes(entry.speedBytesPerSec),
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.primary,
            )
          }
        }
      }
    }
  }
}

@Composable
fun ResumableTransfersCard(
  records: List<com.example.lanfilebox.ResumableTransferRecord>,
  onPause: (String) -> Unit,
  onResume: (String) -> Unit,
  onRetry: (String) -> Unit,
  onCancel: (String) -> Unit,
  onCleanupPartials: () -> Unit,
  onOpenTransferCenter: (() -> Unit)? = null,
) {
  if (records.isEmpty()) return

  ElevatedCard(
    modifier = Modifier.fillMaxWidth().testTag("resumable_transfers_card"),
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
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "Resumable Transfer Queue",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.SemiBold,
          )
          Text(
            text = "${records.size} tracked session(s) • Persisted across restarts",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
          if (onOpenTransferCenter != null) {
            TextButton(
              onClick = onOpenTransferCenter,
              modifier = Modifier.minimumInteractiveComponentSize().testTag("resumable_open_transfer_center"),
            ) {
              Text(stringResource(R.string.action_open_transfers))
            }
          }
          TextButton(
            onClick = onCleanupPartials,
            modifier = Modifier.minimumInteractiveComponentSize().testTag("resumable_transfers_cleanup"),
          ) {
            Text("Clean Partials")
          }
        }
      }

      records.take(6).forEachIndexed { idx, rec ->
        if (idx > 0) {
          HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
        }
        val statusColor =
          when (rec.status) {
            com.example.lanfilebox.TransferStatus.COMPLETED -> EmeraldOnline
            com.example.lanfilebox.TransferStatus.FAILED -> MaterialTheme.colorScheme.error
            com.example.lanfilebox.TransferStatus.PAUSED -> AmberAccent
            com.example.lanfilebox.TransferStatus.CANCELLED -> MaterialTheme.colorScheme.onSurfaceVariant
            else -> MaterialTheme.colorScheme.primary
          }
        Column(
          modifier = Modifier.fillMaxWidth().testTag("resumable_transfer_item_${rec.id}"),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
              Text(
                text = rec.fileName,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Text(
                text = "${rec.direction.name.lowercase()} • ${rec.status.name.lowercase()} • ${rec.clientLabel}",
                style = MaterialTheme.typography.labelSmall,
                color = statusColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
            Text(
              text = "${rec.progressPercent}%",
              style = MaterialTheme.typography.labelMedium,
              fontWeight = FontWeight.Bold,
              color = statusColor,
            )
          }

          LinearProgressIndicator(
            progress = { (rec.progressPercent / 100f).coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(999.dp)),
            color = statusColor,
          )

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text =
                if (rec.totalBytes > 0L) "${DeviceStats.formatBytes(rec.bytesTransferred)} / ${DeviceStats.formatBytes(rec.totalBytes)}"
                else DeviceStats.formatBytes(rec.bytesTransferred),
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (rec.speedBytesPerSec > 0L && rec.status == com.example.lanfilebox.TransferStatus.RUNNING) {
              Text(
                text = DeviceStats.formatRateBytes(rec.speedBytesPerSec),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
              )
            }
          }

          if (rec.failureReason.isNotBlank()) {
            Text(
              text = rec.failureReason,
              style = MaterialTheme.typography.bodySmall,
              color =
                if (rec.status == com.example.lanfilebox.TransferStatus.FAILED) MaterialTheme.colorScheme.error
                else MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }

          if (!rec.isTerminal) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.End,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              if (rec.status == com.example.lanfilebox.TransferStatus.RUNNING || rec.status == com.example.lanfilebox.TransferStatus.QUEUED) {
                IconButton(
                  onClick = { onPause(rec.id) },
                  modifier = Modifier.testTag("resumable_pause_${rec.id}"),
                ) {
                  Icon(Icons.Outlined.Pause, contentDescription = "Pause ${rec.fileName}")
                }
              }
              if (rec.status == com.example.lanfilebox.TransferStatus.PAUSED) {
                IconButton(
                  onClick = { onResume(rec.id) },
                  modifier = Modifier.testTag("resumable_resume_${rec.id}"),
                ) {
                  Icon(Icons.Outlined.PlayArrow, contentDescription = "Resume ${rec.fileName}", tint = MaterialTheme.colorScheme.primary)
                }
              }
              if (rec.status == com.example.lanfilebox.TransferStatus.FAILED || rec.status == com.example.lanfilebox.TransferStatus.PAUSED) {
                IconButton(
                  onClick = { onRetry(rec.id) },
                  modifier = Modifier.testTag("resumable_retry_${rec.id}"),
                ) {
                  Icon(Icons.Outlined.Refresh, contentDescription = "Retry ${rec.fileName}")
                }
              }
              IconButton(
                onClick = { onCancel(rec.id) },
                modifier = Modifier.testTag("resumable_cancel_${rec.id}"),
              ) {
                Icon(Icons.Outlined.Close, contentDescription = "Cancel ${rec.fileName}", tint = MaterialTheme.colorScheme.error)
              }
            }
          }
        }
      }
    }
  }
}
