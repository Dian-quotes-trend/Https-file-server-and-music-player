package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.PieChart
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Thermostat
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.DeviceStats
import com.example.R
import com.example.lanfilebox.DriveBenchmarkRecord
import com.example.lanfilebox.DriveBenchmarkResult
import com.example.lanfilebox.DriveHealthLevel
import com.example.lanfilebox.DriveTemperatureReading
import com.example.lanfilebox.ExternalDriveTelemetryManager
import com.example.lanfilebox.StorageVolumeInfo
import com.example.ui.theme.AmberAccent
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.RoseError
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Displays real free storage %, thermal reading, drive health alerts, sequential Read/Write speed
 * benchmark metrics, and saved benchmark history for a connected external USB OTG or SD card drive.
 */
@Composable
fun ExternalDriveTelemetryPanel(
  volume: StorageVolumeInfo,
  temperature: DriveTemperatureReading?,
  benchmark: DriveBenchmarkResult?,
  onRunBenchmark: () -> Unit,
  modifier: Modifier = Modifier,
  compact: Boolean = false,
  history: List<DriveBenchmarkRecord> = emptyList(),
  onClearHistory: (() -> Unit)? = null,
) {
  val context = LocalContext.current
  LaunchedEffect(context) {
    ExternalDriveTelemetryManager.ensureLoaded(context)
  }

  var showHistoryDialog by remember { mutableStateOf(false) }

  val health =
    remember(volume.id, volume.totalBytes, volume.freePercent, temperature, benchmark, history) {
      ExternalDriveTelemetryManager.evaluateDriveHealth(volume, temperature, benchmark, history)
    }

  val tempC = temperature?.tempC ?: 0f
  val tempTint =
    when {
      tempC >= 45f -> RoseError
      tempC >= 39f -> AmberAccent
      else -> MaterialTheme.colorScheme.primary
    }

  val healthTint =
    when (health.level) {
      DriveHealthLevel.CRITICAL -> RoseError
      DriveHealthLevel.WARNING -> AmberAccent
      DriveHealthLevel.HEALTHY -> EmeraldOnline
    }
  val healthIcon =
    when (health.level) {
      DriveHealthLevel.CRITICAL -> Icons.Outlined.ErrorOutline
      DriveHealthLevel.WARNING -> Icons.Outlined.WarningAmber
      DriveHealthLevel.HEALTHY -> Icons.Outlined.CheckCircle
    }

  val readTrend =
    remember(history) {
      if (history.size >= 2) {
        ExternalDriveTelemetryManager.computeTrendDeltaPercent(history[0].readMBps, history[1].readMBps)
      } else null
    }
  val writeTrend =
    remember(history) {
      if (history.size >= 2) {
        ExternalDriveTelemetryManager.computeTrendDeltaPercent(history[0].writeMBps, history[1].writeMBps)
      } else null
    }

  Surface(
    shape = RoundedCornerShape(12.dp),
    color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.72f),
    border =
      BorderStroke(
        width = 1.dp,
        color =
          if (health.level == DriveHealthLevel.HEALTHY) {
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
          } else {
            healthTint.copy(alpha = 0.65f)
          },
      ),
    modifier = modifier.fillMaxWidth().testTag("external_drive_telemetry_${volume.id}"),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      // Top telemetry row: Health badge, Free %, Temperature
      Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        MetricPill(
          icon = healthIcon,
          label =
            if (health.level == DriveHealthLevel.HEALTHY) stringResource(R.string.drive_health_healthy)
            else health.headline,
          tint = healthTint,
          modifier = Modifier.testTag("drive_health_${volume.id}"),
        )

        if (volume.totalBytes > 0L) {
          MetricPill(
            icon = Icons.Outlined.PieChart,
            label = "${volume.freePercent}% free",
            tint = if (volume.freePercent <= 15) AmberAccent else EmeraldOnline,
            modifier = Modifier.testTag("drive_free_pct_${volume.id}"),
          )
        }

        MetricPill(
          icon = Icons.Outlined.Thermostat,
          label = temperature?.formattedChipText() ?: stringResource(R.string.drive_temp_unavailable),
          tint = tempTint,
          modifier = Modifier.testTag("drive_temp_${volume.id}"),
        )
      }

      // Health alerts banner when warnings or critical conditions are active
      if (health.alerts.isNotEmpty()) {
        Surface(
          shape = RoundedCornerShape(8.dp),
          color = healthTint.copy(alpha = 0.12f),
          border = BorderStroke(1.dp, healthTint.copy(alpha = 0.35f)),
          modifier = Modifier.fillMaxWidth().testTag("drive_health_alerts_${volume.id}"),
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
          ) {
            health.alerts.forEach { msg ->
              Text(
                text = "• $msg",
                style = MaterialTheme.typography.labelSmall,
                color = healthTint,
                fontWeight = FontWeight.Medium,
              )
            }
          }
        }
      }

      // Benchmark strip + History + Run Speed Test actions
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Icon(
              imageVector = Icons.Outlined.Speed,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(16.dp),
            )
            Text(
              text =
                if (benchmark == null) {
                  stringResource(R.string.drive_bench_not_run)
                } else if (benchmark.isRunning) {
                  stringResource(R.string.drive_bench_running)
                } else {
                  "Read ${benchmark.formattedRead()} • Write ${benchmark.formattedWrite()}"
                },
              style = MaterialTheme.typography.labelMedium,
              fontFamily = FontFamily.Monospace,
              fontWeight = FontWeight.SemiBold,
              color = MaterialTheme.colorScheme.onSurface,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.testTag("drive_bench_result_${volume.id}"),
            )
          }

          val trendText =
            buildList {
              readTrend?.let { d -> add("R ${if (d >= 0) "+$d" else "$d"}%") }
              writeTrend?.let { d -> add("W ${if (d >= 0) "+$d" else "$d"}%") }
            }.joinToString(" • ")

          val detail =
            when {
              !benchmark?.error.isNullOrBlank() -> benchmark.error.orEmpty()
              trendText.isNotBlank() && history.size >= 2 -> "vs prev: $trendText (${history.size} saved)"
              !benchmark?.note.isNullOrBlank() -> benchmark.note.orEmpty()
              !compact -> stringResource(R.string.drive_bench_hint)
              else -> ""
            }
          if (detail.isNotBlank()) {
            Text(
              text = detail,
              style = MaterialTheme.typography.labelSmall,
              color =
                if (!benchmark?.error.isNullOrBlank()) MaterialTheme.colorScheme.error
                else MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }

        Spacer(modifier = Modifier.width(4.dp))

        IconButton(
          onClick = { showHistoryDialog = true },
          modifier = Modifier.testTag("drive_history_btn_${volume.id}"),
        ) {
          Icon(
            imageVector = Icons.Outlined.History,
            contentDescription = stringResource(R.string.drive_history_action),
            tint = if (history.isNotEmpty()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }

        OutlinedButton(
          onClick = onRunBenchmark,
          enabled = volume.readable && benchmark?.isRunning != true,
          modifier = Modifier.heightIn(min = 48.dp).testTag("drive_benchmark_btn_${volume.id}"),
          shape = RoundedCornerShape(10.dp),
        ) {
          if (benchmark?.isRunning == true) {
            CircularProgressIndicator(
              modifier = Modifier.size(14.dp),
              strokeWidth = 2.dp,
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(stringResource(R.string.drive_bench_testing))
          } else {
            Text(
              if (benchmark?.readMBps != null) stringResource(R.string.drive_bench_retest)
              else stringResource(R.string.drive_bench_run),
            )
          }
        }
      }
    }
  }

  if (showHistoryDialog) {
    DriveBenchmarkHistoryDialog(
      driveLabel = volume.label,
      records = history,
      onClear = {
        onClearHistory?.invoke() ?: ExternalDriveTelemetryManager.clearHistory(context, volume.id)
      },
      onDismiss = { showHistoryDialog = false },
    )
  }
}

@Composable
private fun DriveBenchmarkHistoryDialog(
  driveLabel: String,
  records: List<DriveBenchmarkRecord>,
  onClear: () -> Unit,
  onDismiss: () -> Unit,
) {
  val dateFmt = remember { SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()) }
  val maxSpeed =
    remember(records) {
      records.flatMap { listOfNotNull(it.readMBps, it.writeMBps) }.maxOrNull()?.coerceAtLeast(1.0) ?: 1.0
    }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Column {
        Text(stringResource(R.string.drive_history_title), fontWeight = FontWeight.Bold)
        Text(
          driveLabel,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    },
    text = {
      if (records.isEmpty()) {
        Text(
          stringResource(R.string.drive_history_empty),
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      } else {
        Column(
          modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp).verticalScroll(rememberScrollState()),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          records.forEachIndexed { idx, rec ->
            Surface(
              shape = RoundedCornerShape(10.dp),
              color = MaterialTheme.colorScheme.surfaceContainerHigh,
              modifier = Modifier.fillMaxWidth().testTag("drive_history_item_$idx"),
            ) {
              Column(
                modifier = Modifier.fillMaxWidth().padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Text(
                    if (idx == 0) "Latest • ${dateFmt.format(Date(rec.measuredAtMs))}"
                    else dateFmt.format(Date(rec.measuredAtMs)),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (idx == 0) FontWeight.Bold else FontWeight.Medium,
                  )
                  rec.tempC?.let { c ->
                    Text(
                      String.format(Locale.US, "%.1f °C", c),
                      style = MaterialTheme.typography.labelSmall,
                      color = if (c >= 45f) RoseError else if (c >= 39f) AmberAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                }
                rec.readMBps?.let { r ->
                  SpeedHistoryBar(
                    label = "Read",
                    valueText = rec.formattedRead(),
                    fraction = (r / maxSpeed).toFloat().coerceIn(0.05f, 1f),
                    barColor = EmeraldOnline,
                  )
                }
                rec.writeMBps?.let { w ->
                  SpeedHistoryBar(
                    label = "Write",
                    valueText = rec.formattedWrite(),
                    fraction = (w / maxSpeed).toFloat().coerceIn(0.05f, 1f),
                    barColor = MaterialTheme.colorScheme.primary,
                  )
                }
                val meta =
                  buildList {
                    if (rec.testBytes > 0L) add(DeviceStats.formatBytes(rec.testBytes))
                    if (rec.note.isNotBlank()) add(rec.note)
                  }.joinToString(" • ")
                if (meta.isNotBlank()) {
                  Text(
                    meta,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
              }
            }
            if (idx < records.lastIndex) {
              HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
            }
          }
        }
      }
    },
    dismissButton = {
      if (records.isNotEmpty()) {
        TextButton(
          onClick = onClear,
          modifier = Modifier.heightIn(min = 48.dp).testTag("drive_history_clear_btn"),
        ) {
          Text(stringResource(R.string.drive_history_clear), color = MaterialTheme.colorScheme.error)
        }
      }
    },
    confirmButton = {
      TextButton(
        onClick = onDismiss,
        modifier = Modifier.heightIn(min = 48.dp).testTag("drive_history_close_btn"),
      ) {
        Text(stringResource(android.R.string.ok))
      }
    },
  )
}

@Composable
private fun SpeedHistoryBar(
  label: String,
  valueText: String,
  fraction: Float,
  barColor: Color,
) {
  Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
      Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
      Text(
        valueText,
        style = MaterialTheme.typography.labelSmall,
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.SemiBold,
      )
    }
    Box(
      modifier =
        Modifier.fillMaxWidth()
          .height(6.dp)
          .clip(RoundedCornerShape(3.dp))
          .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
    ) {
      Box(
        modifier =
          Modifier.fillMaxWidth(fraction)
            .height(6.dp)
            .clip(RoundedCornerShape(3.dp))
            .background(barColor),
      )
    }
  }
}

@Composable
private fun MetricPill(
  icon: ImageVector,
  label: String,
  tint: Color,
  modifier: Modifier = Modifier,
) {
  Surface(
    shape = RoundedCornerShape(8.dp),
    color = tint.copy(alpha = 0.12f),
    modifier = modifier,
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = tint,
        modifier = Modifier.size(14.dp),
      )
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.SemiBold,
        color = tint,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}
