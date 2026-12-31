package com.example.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.lanfilebox.cloud.PublicBugReportDoc
import com.example.ui.theme.AmberAccent
import com.example.ui.theme.EmeraldOnline
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun AdminBugReportsTab(
  reports: List<PublicBugReportDoc>,
  onSetResolved: (PublicBugReportDoc, Boolean) -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  var filter by remember { mutableStateOf("open") } // all | open | crashes | resolved
  val listState = rememberLazyListState()

  val openCount = remember(reports) { reports.count { !it.status.equals("resolved", ignoreCase = true) } }
  val crashCount = remember(reports) { reports.count { !it.crashTrace.isNullOrBlank() } }
  val resolvedCount = remember(reports) { reports.count { it.status.equals("resolved", ignoreCase = true) } }

  val filtered = remember(reports, filter) {
    val sorted = reports.sortedWith(
      compareBy<PublicBugReportDoc> { if (it.status.equals("resolved", ignoreCase = true)) 1 else 0 }
        .thenByDescending { !it.crashTrace.isNullOrBlank() }
        .thenByDescending { it.createdAt?.seconds ?: 0L },
    )
    when (filter) {
      "open" -> sorted.filter { !it.status.equals("resolved", ignoreCase = true) }
      "crashes" -> sorted.filter { !it.crashTrace.isNullOrBlank() }
      "resolved" -> sorted.filter { it.status.equals("resolved", ignoreCase = true) }
      else -> sorted
    }
  }

  Column(
    modifier = modifier.fillMaxWidth().testTag("admin_bug_reports_tab"),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      BugStatPill("Open: $openCount", AmberAccent, Modifier.weight(1f))
      BugStatPill("Crashes: $crashCount", MaterialTheme.colorScheme.error, Modifier.weight(1f))
      BugStatPill("Resolved: $resolvedCount", EmeraldOnline, Modifier.weight(1f))
    }

    Row(
      modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      listOf(
        "open" to "Open",
        "crashes" to "Crash Traces",
        "resolved" to "Resolved",
        "all" to "All",
      ).forEach { (key, label) ->
        FilterChip(
          selected = filter == key,
          onClick = { filter = key },
          label = { Text(label) },
          modifier = Modifier.heightIn(min = 48.dp).testTag("admin_bugs_filter_$key"),
        )
      }
    }

    if (filtered.isEmpty()) {
      Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          modifier = Modifier.padding(16.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Icon(
            imageVector = Icons.Outlined.BugReport,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Text(
            text = "No bug reports in this view.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    } else {
      LazyColumn(
        state = listState,
        modifier = Modifier.weight(1f).fillMaxWidth().mouseDragToScrollLazy(listState),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        items(filtered, key = { it.id.ifBlank { "${it.installId}_${it.description.hashCode()}" } }) { report ->
          BugReportRowCard(
            report = report,
            onCopyTrace = { trace ->
              val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
              cm.setPrimaryClip(ClipData.newPlainText("Crash Trace", trace))
              Toast.makeText(context, "Crash trace copied", Toast.LENGTH_SHORT).show()
            },
            onSetResolved = { resolved -> onSetResolved(report, resolved) },
          )
        }
      }
    }
  }
}

@Composable
private fun BugStatPill(label: String, color: androidx.compose.ui.graphics.Color, modifier: Modifier = Modifier) {
  Surface(
    shape = RoundedCornerShape(10.dp),
    color = color.copy(alpha = 0.12f),
    border = BorderStroke(1.dp, color.copy(alpha = 0.35f)),
    modifier = modifier,
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
      color = color,
      fontWeight = FontWeight.Bold,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
    )
  }
}

@Composable
private fun BugReportRowCard(
  report: PublicBugReportDoc,
  onCopyTrace: (String) -> Unit,
  onSetResolved: (Boolean) -> Unit,
) {
  var showTrace by remember(report.id) { mutableStateOf(false) }
  val isResolved = report.status.equals("resolved", ignoreCase = true)
  val hasCrash = !report.crashTrace.isNullOrBlank()
  val accent = when {
    isResolved -> EmeraldOnline
    hasCrash -> MaterialTheme.colorScheme.error
    else -> AmberAccent
  }
  val dateStr = remember(report.createdAt) {
    report.createdAt?.toDate()?.let { d ->
      SimpleDateFormat("MMM d, HH:mm", Locale.US).format(Date(d.time))
    } ?: "Just now"
  }

  Surface(
    shape = RoundedCornerShape(14.dp),
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    border = BorderStroke(1.dp, accent.copy(alpha = 0.42f)),
    modifier = Modifier.fillMaxWidth().testTag("admin_bug_row_${report.id}"),
  ) {
    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          modifier = Modifier.weight(1f),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Icon(
            imageVector = if (hasCrash) Icons.Outlined.WarningAmber else Icons.Outlined.BugReport,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(16.dp),
          )
          Text(
            text = report.category.ifBlank { "General" },
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          if (hasCrash) {
            Surface(
              shape = RoundedCornerShape(999.dp),
              color = MaterialTheme.colorScheme.error.copy(alpha = 0.16f),
            ) {
              Text(
                text = "CRASH",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
              )
            }
          }
        }
        Surface(
          shape = RoundedCornerShape(999.dp),
          color = accent.copy(alpha = 0.16f),
        ) {
          Text(
            text = if (isResolved) "RESOLVED" else "OPEN",
            style = MaterialTheme.typography.labelSmall,
            color = accent,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
          )
        }
      }

      Text(
        text = report.description,
        style = MaterialTheme.typography.bodySmall,
      )

      val deviceLabel = buildString {
        append(report.deviceName?.takeIf { it.isNotBlank() } ?: "Unknown device")
        report.androidVersion?.takeIf { it.isNotBlank() }?.let { append(" • Android $it") }
        append(" • v${report.appVersion.ifBlank { "?" }}")
        report.countryCode?.takeIf { it.isNotBlank() }?.let { append(" • $it") }
        append(" • $dateStr")
      }
      Text(
        text = deviceLabel,
        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )

      if (hasCrash) {
        val trace = report.crashTrace.orEmpty()
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          TextButton(
            onClick = { showTrace = !showTrace },
            modifier = Modifier.heightIn(min = 48.dp).testTag("admin_bug_toggle_trace_${report.id}"),
          ) {
            Text(if (showTrace) "Hide Crash Trace" else "Show Crash Trace")
          }
          IconButton(onClick = { onCopyTrace(trace) }) {
            Icon(Icons.Outlined.ContentCopy, contentDescription = "Copy crash trace", modifier = Modifier.size(18.dp))
          }
        }
        if (showTrace) {
          Text(
            text = trace,
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier
              .fillMaxWidth()
              .background(MaterialTheme.colorScheme.surfaceContainerHighest, RoundedCornerShape(8.dp))
              .padding(8.dp),
          )
        }
      }

      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (!isResolved) {
          Button(
            onClick = { onSetResolved(true) },
            colors = ButtonDefaults.buttonColors(containerColor = EmeraldOnline),
            modifier = Modifier.heightIn(min = 48.dp).testTag("admin_bug_resolve_${report.id}"),
          ) {
            Icon(Icons.Outlined.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(5.dp))
            Text("Mark Resolved")
          }
        } else {
          OutlinedButton(
            onClick = { onSetResolved(false) },
            modifier = Modifier.heightIn(min = 48.dp).testTag("admin_bug_reopen_${report.id}"),
          ) {
            Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(5.dp))
            Text("Reopen")
          }
        }
      }
    }
  }
}
