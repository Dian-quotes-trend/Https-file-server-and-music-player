package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.ServerRuntimeState
import com.example.lanfilebox.PrivacyAuditLog
import com.example.lanfilebox.TelemetryAndReportManager
import com.example.lanfilebox.TelemetrySnapshot
import com.example.ui.theme.AmberAccent
import com.example.ui.theme.EmeraldOnline
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun DiagnosticsViewerDialog(
  snapshot: TelemetrySnapshot,
  runtime: ServerRuntimeState,
  onCopyDiagnostics: (String) -> Unit,
  onOpenBugReport: (Boolean) -> Unit,
  onDismiss: () -> Unit,
) {
  val context = LocalContext.current
  val activity = remember(snapshot.totalOpens, snapshot.opensLast7Days) {
    TelemetryAndReportManager.getLast7DaysActivity(context)
  }
  val reportHistory = remember(snapshot.queuedReportsCount, snapshot.lastStatus) {
    TelemetryAndReportManager.getLocalReportHistory(context)
  }
  val auditEntries by PrivacyAuditLog.entries.collectAsStateWithLifecycle()

  val barPrimary = MaterialTheme.colorScheme.primary
  val barTrack = MaterialTheme.colorScheme.surfaceVariant

  AlertDialog(
    onDismissRequest = onDismiss,
    modifier = Modifier.testTag("diagnostics_viewer_dialog"),
    title = {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(
          imageVector = Icons.Outlined.Analytics,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(22.dp),
        )
        Text(
          text = stringResource(R.string.title_diagnostics_viewer),
          style = MaterialTheme.typography.titleLarge,
          fontWeight = FontWeight.Bold,
        )
      }
    },
    text = {
      Column(
        modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        // KPI strip
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          DiagKpiChip(modifier = Modifier.weight(1f), label = "7d Opens", value = "${snapshot.opensLast7Days}")
          DiagKpiChip(modifier = Modifier.weight(1f), label = "Total", value = "${snapshot.totalOpens}")
          DiagKpiChip(modifier = Modifier.weight(1f), label = "Days (7d)", value = "${snapshot.activeDaysLast7Days}")
          DiagKpiChip(modifier = Modifier.weight(1f), label = "Starts", value = "${snapshot.serverStarts}")
        }

        // 7-day open bar chart rendered with Canvas
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = MaterialTheme.colorScheme.surfaceContainerLow,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Text(
              text = "7-Day App Open Activity",
              style = MaterialTheme.typography.labelMedium,
              fontWeight = FontWeight.SemiBold,
            )
            val maxCount = (activity.maxOfOrNull { it.opensCount } ?: 1).coerceAtLeast(1)
            Canvas(
              modifier = Modifier.fillMaxWidth().height(72.dp).testTag("diagnostics_usage_chart"),
            ) {
              val n = activity.size.coerceAtLeast(1)
              val slotW = size.width / n.toFloat()
              val barW = (slotW * 0.56f).coerceAtLeast(6f)
              activity.forEachIndexed { idx, point ->
                val x = idx * slotW + (slotW - barW) / 2f
                drawRoundRect(
                  color = barTrack,
                  topLeft = Offset(x, 0f),
                  size = Size(barW, size.height),
                  cornerRadius = CornerRadius(6f, 6f),
                )
                if (point.opensCount > 0) {
                  val barH = ((point.opensCount.toFloat() / maxCount.toFloat()) * size.height)
                    .coerceAtLeast(8f)
                  drawRoundRect(
                    color = barPrimary,
                    topLeft = Offset(x, size.height - barH),
                    size = Size(barW, barH),
                    cornerRadius = CornerRadius(6f, 6f),
                  )
                }
              }
            }
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              activity.forEach { pt ->
                Text(
                  text = "${pt.shortDayLabel}\n${pt.opensCount}",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
          }
        }

        // Pending crash trace
        if (snapshot.hasPendingCrash) {
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier = Modifier.fillMaxWidth().padding(12.dp),
              verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Text(
                text = "Pending Sanitized Crash Trace",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.error,
              )
              Text(
                text = snapshot.pendingCrashSummary.take(450),
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace,
                maxLines = 6,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
        }

        // Bug report log
        Text(
          text = "Local Bug Report Log (${reportHistory.size})",
          style = MaterialTheme.typography.labelMedium,
          fontWeight = FontWeight.SemiBold,
        )
        if (reportHistory.isEmpty()) {
          Text(
            text = "No bug reports logged on this device yet.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        } else {
          reportHistory.take(6).forEach { rec ->
            val stamp =
              if (rec.createdAtMs > 0L) {
                SimpleDateFormat("MMM dd HH:mm", Locale.US).format(Date(rec.createdAtMs))
              } else ""
            val badgeColor =
              when (rec.status) {
                "Sent", "Cloud Bucket" -> EmeraldOnline
                "Queued" -> AmberAccent
                else -> MaterialTheme.colorScheme.primary
              }
            Surface(
              shape = RoundedCornerShape(10.dp),
              color = MaterialTheme.colorScheme.surfaceContainerLow,
              border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Column(
                modifier = Modifier.fillMaxWidth().padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Text(
                    text = rec.category,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                  )
                  Text(
                    text = "${rec.status} • $stamp",
                    style = MaterialTheme.typography.labelSmall,
                    color = badgeColor,
                  )
                }
                if (rec.summary.isNotBlank()) {
                  Text(
                    text = rec.summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
              }
            }
          }
        }

        // Privacy audit snippet
        Text(
          text = "Recent Privacy Audit Events (${auditEntries.size})",
          style = MaterialTheme.typography.labelMedium,
          fontWeight = FontWeight.SemiBold,
        )
        if (auditEntries.isEmpty()) {
          Text(
            text = "No privacy audit events recorded yet.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        } else {
          auditEntries.take(5).forEach { entry ->
            Text(
              text = "• ${entry.actionType} (${entry.actorRole}) -> ${entry.result}",
              style = MaterialTheme.typography.labelSmall,
              fontFamily = FontFamily.Monospace,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }

        OutlinedButton(
          onClick = {
            val privacySummary =
              auditEntries.take(10).joinToString("\n") {
                "${it.actionType} [${it.actorRole}] => ${it.result} ${it.summary}".trim()
              }
            val bundle =
              TelemetryAndReportManager.buildDiagnosticsExportJson(
                context = context,
                serverStatus = runtime.status.name,
                port = runtime.port,
                httpsActive = runtime.httpsActive,
                privacySummaryText = privacySummary,
              )
            onCopyDiagnostics(bundle)
          },
          modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("diagnostics_copy_json_btn"),
        ) {
          Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text(stringResource(R.string.action_copy_diagnostics))
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          onDismiss()
          onOpenBugReport(snapshot.hasPendingCrash)
        },
        modifier = Modifier.heightIn(min = 48.dp).testTag("diagnostics_report_bug_btn"),
      ) {
        Icon(Icons.Outlined.BugReport, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text(stringResource(R.string.action_report_bug))
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text("Close")
      }
    },
  )
}

@Composable
private fun DiagKpiChip(
  modifier: Modifier = Modifier,
  label: String,
  value: String,
) {
  Surface(
    shape = RoundedCornerShape(10.dp),
    color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.6f),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = modifier,
  ) {
    Column(
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Text(
        text = value,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary,
      )
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
      )
    }
  }
}
