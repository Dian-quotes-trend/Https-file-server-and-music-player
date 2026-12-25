package com.example.ui

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.HealthAndSafety
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.lanfilebox.whatsapp.EngineInstallState
import com.example.lanfilebox.whatsapp.EngineManagerSnapshot
import com.example.lanfilebox.whatsapp.ProvisionStepStatus
import com.example.lanfilebox.whatsapp.WhatsAppArchiveVerifier
import com.example.lanfilebox.whatsapp.WhatsAppBridgeState

/**
 * Pterodactyl-style self-installing server provisioning & lifecycle console for the
 * local WhatsApp Node.js 20+ engine.
 */
@Composable
fun WhatsAppEngineProvisionCard(
  engine: EngineManagerSnapshot,
  bridge: WhatsAppBridgeState,
  loopbackPort: Int,
  onInstallAndStart: () -> Unit,
  onCancel: () -> Unit,
  onRetry: () -> Unit,
  onStart: () -> Unit,
  onStop: () -> Unit,
  onRestart: () -> Unit,
  onCheckHealth: () -> Unit,
  onRepair: () -> Unit,
  onCheckUpdates: () -> Unit,
  onUpdateNow: () -> Unit,
  onDismissUpdate: () -> Unit,
  onDismissCrashReport: () -> Unit = {},
  onRefresh: () -> Unit,
) {
  Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    // Update available banner
    val upd = engine.availableUpdate
    if (upd != null && upd.runtimeVersion != engine.updateDismissedVersion && !engine.isProvisioning()) {
      OutlinedCard(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.outlinedCardColors(
          containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth().testTag("wa_update_available_card"),
      ) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Outlined.SystemUpdate, contentDescription = "Update available", tint = MaterialTheme.colorScheme.primary)
            Text("UPDATE AVAILABLE", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
          }
          Text(
            text = "Current version: ${engine.installedRuntime?.runtimeVersion ?: "none"}\nNew version: ${upd.runtimeVersion} (Node ${upd.nodeVersion})",
            style = MaterialTheme.typography.bodySmall,
            fontFamily = FontFamily.Monospace,
          )
          if (upd.releaseNotes.isNotBlank()) {
            Text(upd.releaseNotes, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
          }
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            Button(
              onClick = onUpdateNow,
              modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("wa_update_now_btn"),
            ) {
              Text("UPDATE NOW")
            }
            OutlinedButton(
              onClick = onDismissUpdate,
              modifier = Modifier.heightIn(min = 48.dp).testTag("wa_update_later_btn"),
            ) {
              Text("LATER")
            }
          }
        }
      }
    }

    when {
      engine.isProvisioning() -> {
        ProvisioningProgressCard(engine = engine, onCancel = onCancel)
      }
      engine.state == EngineInstallState.NOT_INSTALLED ||
        engine.state == EngineInstallState.RUNTIME_MISSING ||
        (engine.state == EngineInstallState.INSTALLATION_FAILED && !engine.isInstalledAndReady()) -> {
        NotInstalledOrFailedCard(
          engine = engine,
          onInstallAndStart = onInstallAndStart,
          onRetry = if (engine.installedRuntime != null && engine.errorCode in setOf("STARTUP_CRASH", "ENGINE_START_ERROR", "FGS_START_FAILED")) onStart else onRetry,
        )
      }
      else -> {
        InstalledConsoleCard(
          engine = engine,
          bridge = bridge,
          loopbackPort = loopbackPort,
          onStart = onStart,
          onStop = onStop,
          onRestart = onRestart,
          onCheckHealth = onCheckHealth,
          onRepair = onRepair,
          onCheckUpdates = onCheckUpdates,
          onRefresh = onRefresh,
        )
      }
    }

    val health = engine.lastHealth
    if (health != null && health.diagnosticReport.isNotBlank()) {
      DiagnosticReportCard(report = health)
    }

    val crash = engine.lastCrashReport
    if (crash != null) {
      StartupCrashDiagnosticsCard(
        report = crash,
        onDismiss = onDismissCrashReport,
      )
    }

    if (engine.runtimeWxNotice.isNotBlank()) {
      OutlinedCard(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.outlinedCardColors(
          containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.25f)
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth().testTag("wa_wx_notice_card"),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(14.dp),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Icon(Icons.Outlined.WarningAmber, contentDescription = "Android W^X notice", tint = MaterialTheme.colorScheme.tertiary)
          Text(
            text = engine.runtimeWxNotice,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }
  }
}

@Composable
private fun DiagnosticReportCard(
  report: com.example.lanfilebox.whatsapp.EngineHealthReport,
) {
  val context = androidx.compose.ui.platform.LocalContext.current
  val isHealthy = report.ok && report.baileysHealthy
  val isDegraded = report.apiResponsive && !report.baileysHealthy
  val accentColor =
    when {
      isHealthy -> MaterialTheme.colorScheme.primary
      isDegraded -> MaterialTheme.colorScheme.tertiary
      else -> MaterialTheme.colorScheme.error
    }
  val containerColor =
    when {
      isHealthy -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.18f)
      isDegraded -> MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.2f)
      else -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.22f)
    }
  val headline =
    when {
      isHealthy -> "WHATSAPP HEALTH DIAGNOSTICS — OK"
      report.apiResponsive -> "BAILEYS NOT READY (API HEALTHY)"
      else -> "WHATSAPP DIAGNOSTICS — OFFLINE"
    }

  OutlinedCard(
    shape = RoundedCornerShape(14.dp),
    colors = CardDefaults.outlinedCardColors(containerColor = containerColor),
    border = BorderStroke(1.dp, accentColor.copy(alpha = 0.6f)),
    modifier = Modifier.fillMaxWidth().testTag("wa_diag_report_card"),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(
          imageVector = when {
            isHealthy -> Icons.Outlined.CheckCircle
            isDegraded -> Icons.Outlined.WarningAmber
            else -> Icons.Outlined.ErrorOutline
          },
          contentDescription = headline,
          tint = accentColor,
        )
        Text(
          text = headline,
          style = MaterialTheme.typography.labelLarge,
          fontWeight = FontWeight.Bold,
          color = accentColor,
        )
      }
      Text(
        text = report.detail,
        style = MaterialTheme.typography.bodySmall,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurface,
      )
      Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Text(
          text = report.diagnosticReport.take(2400),
          style = MaterialTheme.typography.labelSmall,
          fontFamily = FontFamily.Monospace,
          modifier = Modifier.padding(10.dp),
        )
      }
      OutlinedButton(
        onClick = {
          val cb = context.getSystemService(android.content.ClipboardManager::class.java)
          cb?.setPrimaryClip(android.content.ClipData.newPlainText("WA Diagnostic Report", report.diagnosticReport))
          android.widget.Toast.makeText(context, "Diagnostic report copied", android.widget.Toast.LENGTH_SHORT).show()
        },
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("wa_copy_diag_report_btn"),
      ) {
        Text("COPY DIAGNOSTIC REPORT", fontWeight = FontWeight.SemiBold)
      }
    }
  }
}

@Composable
private fun StartupCrashDiagnosticsCard(
  report: com.example.lanfilebox.whatsapp.StartupCrashReport,
  onDismiss: () -> Unit,
) {
  val context = androidx.compose.ui.platform.LocalContext.current
  val formatted = androidx.compose.runtime.remember(report) { report.formatForUser() }
  OutlinedCard(
    shape = RoundedCornerShape(14.dp),
    colors = CardDefaults.outlinedCardColors(
      containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.22f)
    ),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.55f)),
    modifier = Modifier.fillMaxWidth().testTag("wa_startup_crash_card"),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(Icons.Outlined.ErrorOutline, contentDescription = "Startup crash", tint = MaterialTheme.colorScheme.error)
        Text(
          text = "LAST STARTUP DIAGNOSTICS",
          style = MaterialTheme.typography.labelLarge,
          fontWeight = FontWeight.Bold,
          color = MaterialTheme.colorScheme.error,
        )
      }
      Text(
        text = report.summaryLine(),
        style = MaterialTheme.typography.bodySmall,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurface,
      )
      Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Text(
          text = formatted.take(1600),
          style = MaterialTheme.typography.labelSmall,
          fontFamily = FontFamily.Monospace,
          modifier = Modifier.padding(10.dp),
        )
      }
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        OutlinedButton(
          onClick = {
            val cb = context.getSystemService(android.content.ClipboardManager::class.java)
            cb?.setPrimaryClip(android.content.ClipData.newPlainText("WA Startup Diagnostics", formatted))
            android.widget.Toast.makeText(context, "Diagnostics copied", android.widget.Toast.LENGTH_SHORT).show()
          },
          modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("wa_copy_crash_diag_btn"),
        ) {
          Text("COPY REPORT")
        }
        TextButton(
          onClick = onDismiss,
          modifier = Modifier.heightIn(min = 48.dp).testTag("wa_dismiss_crash_diag_btn"),
        ) {
          Text("DISMISS")
        }
      }
    }
  }
}

@Composable
private fun NotInstalledOrFailedCard(
  engine: EngineManagerSnapshot,
  onInstallAndStart: () -> Unit,
  onRetry: () -> Unit,
) {
  val failed = engine.state == EngineInstallState.INSTALLATION_FAILED
  OutlinedCard(
    shape = RoundedCornerShape(18.dp),
    colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(
      1.dp,
      if (failed) MaterialTheme.colorScheme.error.copy(alpha = 0.6f)
      else MaterialTheme.colorScheme.outlineVariant,
    ),
    modifier = Modifier.fillMaxWidth().testTag("wa_not_installed_card"),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(18.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Icon(
          imageVector = if (failed) Icons.Outlined.ErrorOutline else Icons.Outlined.CloudDownload,
          contentDescription = null,
          tint = if (failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(28.dp),
        )
        Text(
          text = if (failed) "INSTALLATION FAILED" else "WHATSAPP ENGINE NOT INSTALLED",
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.Bold,
        )
      }
      Text(
        text = "Install the local WhatsApp runtime to enable WhatsApp connectivity on this device.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
      EngineMetaLine("Device Architecture", "${engine.deviceAbi.ifBlank { "unknown" }} (${if (engine.abiSupported) "supported" else "unsupported"})")
      EngineMetaLine("Free Storage", WhatsAppArchiveVerifier.formatBytes(engine.freeStorageBytes))
      EngineMetaLine("Runtime Requirement", "Node.js 20+ (arm64-v8a)")

      if (engine.errorMessage.isNotBlank()) {
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f),
          modifier = Modifier.fillMaxWidth().testTag("wa_error_banner"),
        ) {
          Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            if (engine.errorCode.isNotBlank()) {
              Text(
                text = engine.errorCode,
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.error,
              )
            }
            Text(
              text = engine.errorMessage,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onErrorContainer,
            )
          }
        }
      }

      Button(
        onClick = if (failed) onRetry else onInstallAndStart,
        modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).testTag("wa_install_start_btn"),
      ) {
        Icon(Icons.Outlined.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        val retryLabel =
          if (engine.installedRuntime != null && engine.errorCode in setOf("STARTUP_CRASH", "ENGINE_START_ERROR", "FGS_START_FAILED")) {
            "RETRY START"
          } else {
            "RETRY INSTALLATION"
          }
        Text(if (failed) retryLabel else "INSTALL & START", fontWeight = FontWeight.Bold)
      }
    }
  }
}

@Composable
private fun ProvisioningProgressCard(
  engine: EngineManagerSnapshot,
  onCancel: () -> Unit,
) {
  val pct = engine.progressPercent.coerceIn(0, 100)
  OutlinedCard(
    shape = RoundedCornerShape(18.dp),
    colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
    modifier = Modifier.fillMaxWidth().testTag("wa_setup_progress_card"),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(18.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text("WHATSAPP ENGINE SETUP", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text(
          text = "[ $pct% ]",
          style = MaterialTheme.typography.labelLarge,
          fontFamily = FontFamily.Monospace,
          color = MaterialTheme.colorScheme.primary,
          fontWeight = FontWeight.Bold,
        )
      }
      Text(
        text = engine.currentOperation.ifBlank { "Preparing installation…" },
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      LinearProgressIndicator(
        progress = { pct / 100f },
        modifier = Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp)),
      )
      if (engine.totalBytes > 0L) {
        Text(
          text = "${WhatsAppArchiveVerifier.formatBytes(engine.downloadedBytes)} / ${WhatsAppArchiveVerifier.formatBytes(engine.totalBytes)}",
          style = MaterialTheme.typography.labelSmall,
          fontFamily = FontFamily.Monospace,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
      engine.steps.forEach { step ->
        val statusText =
          when (step.status) {
            ProvisionStepStatus.WAITING -> "Waiting…"
            ProvisionStepStatus.ACTIVE -> step.detail.ifBlank { "In progress…" }
            ProvisionStepStatus.DONE -> step.detail.ifBlank { "Done" }
            ProvisionStepStatus.FAILED -> step.detail.ifBlank { "Failed" }
            ProvisionStepStatus.SKIPPED -> "Skipped"
          }
        val statusColor =
          when (step.status) {
            ProvisionStepStatus.DONE -> MaterialTheme.colorScheme.primary
            ProvisionStepStatus.FAILED -> MaterialTheme.colorScheme.error
            ProvisionStepStatus.ACTIVE -> MaterialTheme.colorScheme.tertiary
            else -> MaterialTheme.colorScheme.onSurfaceVariant
          }
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(step.label, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
          Text(statusText, style = MaterialTheme.typography.labelSmall, fontFamily = FontFamily.Monospace, color = statusColor)
        }
      }
      if (engine.canCancel) {
        TextButton(
          onClick = onCancel,
          modifier = Modifier.align(Alignment.End).heightIn(min = 48.dp).testTag("wa_cancel_setup_btn"),
        ) {
          Text("Cancel Setup", color = MaterialTheme.colorScheme.error)
        }
      }
    }
  }
}

@Composable
private fun InstalledConsoleCard(
  engine: EngineManagerSnapshot,
  bridge: WhatsAppBridgeState,
  loopbackPort: Int,
  onStart: () -> Unit,
  onStop: () -> Unit,
  onRestart: () -> Unit,
  onCheckHealth: () -> Unit,
  onRepair: () -> Unit,
  onCheckUpdates: () -> Unit,
  onRefresh: () -> Unit,
) {
  val isRunning = engine.state == EngineInstallState.RUNNING || bridge.engineState == "running"
  val isStarting = engine.state == EngineInstallState.STARTING || bridge.engineState == "starting"
  val uptimeText = formatUptime(engine.lastHealth?.uptimeMs ?: 0L)

  OutlinedCard(
    shape = RoundedCornerShape(18.dp),
    colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(
      1.dp,
      if (isRunning) MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
      else MaterialTheme.colorScheme.outlineVariant,
    ),
    modifier = Modifier.fillMaxWidth().testTag("wa_dashboard_card"),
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
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          Icon(
            imageVector = Icons.Outlined.CheckCircle,
            contentDescription = null,
            tint = if (isRunning) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Text("Local WhatsApp Engine", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        }
        Text(
          text = engine.state.name,
          style = MaterialTheme.typography.labelSmall,
          fontFamily = FontFamily.Monospace,
          fontWeight = FontWeight.Bold,
          color = if (isRunning) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
      val health = engine.lastHealth
      val apiHealthLabel =
        when {
          health == null -> "Unchecked"
          health.apiResponsive -> "Healthy (127.0.0.1:$loopbackPort)"
          else -> "Unreachable (127.0.0.1:$loopbackPort)"
        }
      val baileysState =
        if (health != null && health.connectionState.isNotBlank() && health.connectionState != "unknown") {
          health.connectionState
        } else {
          bridge.connectionState
        }
      val pairingState = health?.pairingState?.takeIf { it.isNotBlank() } ?: bridge.pairingState
      val reconnects = health?.reconnectAttempt ?: bridge.reconnectAttempt
      val lastErrorText =
        health?.baileysLastError?.takeIf { it.isNotBlank() }
          ?: bridge.lastError.takeIf { it.isNotBlank() }
          ?: health?.lastDisconnectSummary?.takeIf { it.isNotBlank() }
          ?: bridge.lastDisconnectSummary

      EngineMetaLine("Node.js Version", engine.installedRuntime?.nodeVersion.orEmpty().ifBlank { "20+" })
      EngineMetaLine("Toolkit Version", engine.installedRuntime?.toolkitVersion ?: "1.0.0")
      EngineMetaLine("Runtime Version", engine.installedRuntime?.runtimeVersion.orEmpty().ifBlank { "bundled" })
      EngineMetaLine("Local API Health", apiHealthLabel)
      EngineMetaLine("Connected Number", bridge.phoneNumber.ifBlank { "Not linked" })
      EngineMetaLine("Baileys State", baileysState)
      EngineMetaLine("Pairing State", pairingState)
      EngineMetaLine("Reconnect Attempts", reconnects.toString())
      if (bridge.lastPhase.isNotBlank()) {
        EngineMetaLine("Last Phase", bridge.lastPhase)
      }
      EngineMetaLine("Engine Uptime", uptimeText)
      EngineMetaLine("Contacts / Chats", "${bridge.contactsTotal} / ${bridge.chatsTotal}")
      EngineMetaLine("Statuses (24h)", "${bridge.statusesTotal}")

      if (lastErrorText.isNotBlank() && baileysState != "open") {
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f),
          modifier = Modifier.fillMaxWidth().testTag("wa_baileys_error_banner"),
        ) {
          Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
              text = "BAILEYS ERROR / DISCONNECT REASON",
              style = MaterialTheme.typography.labelSmall,
              fontFamily = FontFamily.Monospace,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.error,
            )
            Text(
              text = lastErrorText,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onErrorContainer,
            )
          }
        }
      }

      if (!isRunning && !isStarting) {
        Button(
          onClick = onStart,
          modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("wa_start_engine_btn"),
        ) {
          Icon(Icons.Outlined.PlayArrow, contentDescription = "Start engine", modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(6.dp))
          Text("START WHATSAPP ENGINE", fontWeight = FontWeight.Bold)
        }
      } else {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          Button(
            onClick = onStop,
            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("wa_stop_engine_btn"),
          ) {
            Icon(Icons.Outlined.Stop, contentDescription = "Stop engine", modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(4.dp))
            Text("STOP ENGINE")
          }
          OutlinedButton(
            onClick = onRestart,
            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("wa_restart_engine_btn"),
          ) {
            Icon(Icons.Outlined.RestartAlt, contentDescription = "Restart engine", modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(4.dp))
            Text("RESTART ENGINE")
          }
        }
      }

      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(
          onClick = onCheckHealth,
          modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("wa_check_health_btn"),
        ) {
          Icon(Icons.Outlined.HealthAndSafety, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(4.dp))
          Text("HEALTH")
        }
        OutlinedButton(
          onClick = onRepair,
          modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("wa_repair_btn"),
        ) {
          Icon(Icons.Outlined.Build, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(4.dp))
          Text("REPAIR")
        }
      }

      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(
          onClick = onCheckUpdates,
          modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("wa_check_updates_btn"),
        ) {
          Icon(Icons.Outlined.SystemUpdate, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(6.dp))
          Text("CHECK FOR UPDATES")
        }
        OutlinedButton(
          onClick = onRefresh,
          modifier = Modifier.heightIn(min = 48.dp).testTag("wa_refresh_btn"),
        ) {
          Icon(Icons.Outlined.Refresh, contentDescription = "Refresh")
        }
      }
    }
  }
}

@Composable
private fun EngineMetaLine(label: String, value: String) {
  Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
    Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Text(value, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Medium)
  }
}

private fun formatUptime(ms: Long): String {
  if (ms <= 0L) return "—"
  val totalSec = ms / 1000L
  val hrs = totalSec / 3600L
  val mins = (totalSec % 3600L) / 60L
  val secs = totalSec % 60L
  return if (hrs > 0L) "${hrs}h ${mins}m ${secs}s" else "${mins}m ${secs}s"
}
