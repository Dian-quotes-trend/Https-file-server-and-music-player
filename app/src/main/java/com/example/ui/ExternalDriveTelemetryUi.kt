package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PieChart
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Thermostat
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.lanfilebox.DriveBenchmarkResult
import com.example.lanfilebox.DriveTemperatureReading
import com.example.lanfilebox.StorageVolumeInfo
import com.example.ui.theme.AmberAccent
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.RoseError

/**
 * Displays real free storage %, thermal reading, and sequential Read/Write speed benchmark
 * metrics for a connected external USB OTG or SD card drive.
 */
@Composable
fun ExternalDriveTelemetryPanel(
  volume: StorageVolumeInfo,
  temperature: DriveTemperatureReading?,
  benchmark: DriveBenchmarkResult?,
  onRunBenchmark: () -> Unit,
  modifier: Modifier = Modifier,
  compact: Boolean = false,
) {
  val tempC = temperature?.tempC ?: 0f
  val tempTint =
    when {
      tempC >= 45f -> RoseError
      tempC >= 39f -> AmberAccent
      else -> MaterialTheme.colorScheme.primary
    }

  Surface(
    shape = RoundedCornerShape(12.dp),
    color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.72f),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
    modifier = modifier.fillMaxWidth().testTag("external_drive_telemetry_${volume.id}"),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      // Top telemetry row: Free %, Temperature, Benchmark Read/Write
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        // Free % Pill
        if (volume.totalBytes > 0L) {
          MetricPill(
            icon = Icons.Outlined.PieChart,
            label = "${volume.freePercent}% free",
            tint = if (volume.freePercent <= 10) AmberAccent else EmeraldOnline,
            modifier = Modifier.testTag("drive_free_pct_${volume.id}"),
          )
        }

        // Temperature Pill
        MetricPill(
          icon = Icons.Outlined.Thermostat,
          label = temperature?.formattedChipText() ?: stringResource(R.string.drive_temp_unavailable),
          tint = tempTint,
          modifier = Modifier.weight(1f, fill = false).testTag("drive_temp_${volume.id}"),
        )
      }

      // Benchmark strip + Run Speed Test action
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
          val detail =
            when {
              !benchmark?.error.isNullOrBlank() -> benchmark.error.orEmpty()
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

        Spacer(modifier = Modifier.width(8.dp))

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
}

@Composable
private fun MetricPill(
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  label: String,
  tint: androidx.compose.ui.graphics.Color,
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
