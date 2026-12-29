package com.example.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ServerPreferences
import com.example.ServerRuntimeState
import com.example.ServerStatus
import com.example.lanfilebox.HostAccessibilityManager
import com.example.lanfilebox.HostDisplayManager
import com.example.lanfilebox.HostLocationManager
import com.example.lanfilebox.HostNotificationManager
import com.example.lanfilebox.HostPhoneManager
import com.example.lanfilebox.HostSmsManager
import com.example.lanfilebox.PrivacyAuditLog
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class PermissionCapabilityRow(
  val id: String,
  val title: String,
  val dependentFeatures: String,
  val granted: Boolean,
  val supported: Boolean = true,
  val capabilityToggleId: String? = null,
  val onOpenSettings: () -> Unit,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PrivacyPermissionsCenterScreen(
  runtime: ServerRuntimeState,
  onBack: () -> Unit,
  onOpenStorageSettings: () -> Unit,
  onOpenNotificationSettings: () -> Unit,
  onOpenNotificationListenerSettings: () -> Unit,
  onOpenAccessibilitySettings: () -> Unit,
  onOpenSmsSettings: () -> Unit,
  onOpenLocationSettings: () -> Unit,
  onOpenWriteSettings: () -> Unit,
  onOpenCameraSettings: () -> Unit,
  onOpenPhoneSettings: () -> Unit = onOpenWriteSettings,
  onCopySummary: (String) -> Unit,
) {
  BackHandler(onBack = onBack)
  val context = LocalContext.current
  LaunchedEffect(Unit) { PrivacyAuditLog.ensureLoaded(context) }

  val auditEntries by PrivacyAuditLog.entries.collectAsStateWithLifecycle()
  val disabledCaps by PrivacyAuditLog.disabledCapabilities.collectAsStateWithLifecycle()

  val rows =
    buildPermissionRows(
      context = context,
      onOpenStorageSettings = onOpenStorageSettings,
      onOpenNotificationSettings = onOpenNotificationSettings,
      onOpenNotificationListenerSettings = onOpenNotificationListenerSettings,
      onOpenAccessibilitySettings = onOpenAccessibilitySettings,
      onOpenSmsSettings = onOpenSmsSettings,
      onOpenLocationSettings = onOpenLocationSettings,
      onOpenWriteSettings = onOpenWriteSettings,
      onOpenCameraSettings = onOpenCameraSettings,
      onOpenPhoneSettings = onOpenPhoneSettings,
    )

  val nowMs = System.currentTimeMillis()
  val activeClients = runtime.clientHistory.filter { !it.isLoopback && it.isActiveAt(nowMs) }
  val timeFmt = SimpleDateFormat("HH:mm:ss", Locale.US)

  Scaffold(
    topBar = {
      TopAppBar(
        title = { Text("Privacy & Permissions") },
        navigationIcon = {
          IconButton(
            onClick = onBack,
            modifier = Modifier.testTag("privacy_center_back_button"),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
              contentDescription = "Back",
            )
          }
        },
        actions = {
          IconButton(
            onClick = { onCopySummary(PrivacyAuditLog.buildRedactedSummaryReport(context, runtime)) },
            modifier = Modifier.testTag("privacy_center_copy_summary"),
          ) {
            Icon(
              imageVector = Icons.Outlined.ContentCopy,
              contentDescription = "Copy redacted privacy summary",
            )
          }
        },
      )
    },
  ) { innerPadding ->
    LazyColumn(
      modifier =
        Modifier
          .fillMaxSize()
          .padding(innerPadding)
          .padding(horizontal = 16.dp)
          .widthIn(max = 600.dp)
          .testTag("privacy_center_list"),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      item {
        ExposureSummaryCard(runtime = runtime)
      }

      item {
        Text(
          text = "Permissions & Remote Capabilities",
          style = MaterialTheme.typography.titleMedium,
          modifier = Modifier.padding(top = 4.dp),
        )
      }

      items(rows, key = { it.id }) { row ->
        val capEnabled =
          row.capabilityToggleId == null || row.capabilityToggleId !in disabledCaps
        PermissionCapabilityCard(
          row = row,
          remoteEnabled = capEnabled,
          onToggleRemote = { enabled ->
            row.capabilityToggleId?.let { capId ->
              PrivacyAuditLog.setCapabilityEnabled(context, capId, enabled)
            }
          },
        )
      }

      item {
        ActiveSessionsCard(activeClients = activeClients, timeFmt = timeFmt)
      }

      item {
        ElevatedCard(
          modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp),
          shape = RoundedCornerShape(16.dp),
          colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Text(
                text = "Recent Sensitive Actions (${auditEntries.size})",
                style = MaterialTheme.typography.titleMedium,
              )
              if (auditEntries.isNotEmpty()) {
                TextButton(
                  onClick = { PrivacyAuditLog.clearEntries(context) },
                  modifier = Modifier.testTag("privacy_clear_audit_log"),
                ) {
                  Icon(
                    imageVector = Icons.Outlined.DeleteOutline,
                    contentDescription = "Clear audit log",
                    modifier = Modifier.size(16.dp),
                  )
                  Text("Clear", modifier = Modifier.padding(start = 4.dp))
                }
              }
            }
            Text(
              text = "Logs action type, role, timestamp, and outcome only. No SMS text, messages, location coordinates, or tokens are stored.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (auditEntries.isEmpty()) {
              Text(
                text = "No sensitive remote actions recorded yet.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 8.dp),
              )
            } else {
              auditEntries.take(20).forEachIndexed { idx, entry ->
                if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                Row(
                  modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                  Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(
                      text = entry.actionType.replace('_', ' ').replaceFirstChar { it.uppercase() },
                      style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                    )
                    val meta = buildString {
                      append("Role: ").append(entry.actorRole)
                      if (entry.summary.isNotBlank()) append(" • ").append(entry.summary)
                      append(" • ").append(timeFmt.format(Date(entry.timestampMs)))
                    }
                    Text(
                      text = meta,
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                  Surface(
                    shape = RoundedCornerShape(8.dp),
                    color =
                      when (entry.result) {
                        "denied", "disabled", "failed" -> MaterialTheme.colorScheme.errorContainer
                        else -> MaterialTheme.colorScheme.secondaryContainer
                      },
                  ) {
                    Text(
                      text = entry.result.uppercase(),
                      style = MaterialTheme.typography.labelSmall,
                      color =
                        when (entry.result) {
                          "denied", "disabled", "failed" -> MaterialTheme.colorScheme.onErrorContainer
                          else -> MaterialTheme.colorScheme.onSecondaryContainer
                        },
                      modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                  }
                }
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun ExposureSummaryCard(runtime: ServerRuntimeState) {
  ElevatedCard(
    modifier = Modifier.fillMaxWidth().testTag("privacy_exposure_card"),
    shape = RoundedCornerShape(16.dp),
    colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(
          imageVector = if (runtime.isWildcardBind) Icons.Outlined.WarningAmber else Icons.Outlined.Security,
          contentDescription = "Network exposure status",
          tint =
            if (runtime.isWildcardBind) MaterialTheme.colorScheme.error
            else MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(20.dp),
        )
        Text("Network Exposure & Limits", style = MaterialTheme.typography.titleMedium)
      }
      val statusLine =
        if (runtime.status == ServerStatus.RUNNING) {
          "${runtime.urlScheme.uppercase()} listening on ${runtime.bindIp}:${runtime.port} (${if (runtime.isLanReachable) "LAN reachable" else "local only"})"
        } else {
          "Server stopped • Configured bind: ${runtime.configuredBindIp}"
        }
      Text(statusLine, style = MaterialTheme.typography.bodyMedium)
      if (runtime.wildcardFallbackActive) {
        Text(
          text = "Fallback active: bound to 0.0.0.0 because ${runtime.configuredBindIp} was unavailable.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.error,
        )
      }
      Text(
        text = "WhatsApp Node/API: loopback-only (127.0.0.1). Never exposed to LAN.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Text(
        text = "Connections: ${runtime.activeConnections} active • ${runtime.rejectedConnections} rejected (503) • ${runtime.timedOutConnections} timed out",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Composable
private fun PermissionCapabilityCard(
  row: PermissionCapabilityRow,
  remoteEnabled: Boolean,
  onToggleRemote: (Boolean) -> Unit,
) {
  val statusText =
    when {
      !row.supported -> "Unavailable on this Android version"
      !row.granted -> "Waiting for permission"
      row.capabilityToggleId != null && !remoteEnabled -> "Disabled by you"
      else -> "Enabled"
    }
  val badgeBg =
    when {
      !row.supported || !row.granted -> MaterialTheme.colorScheme.surfaceVariant
      row.capabilityToggleId != null && !remoteEnabled -> MaterialTheme.colorScheme.errorContainer
      else -> MaterialTheme.colorScheme.secondaryContainer
    }
  val badgeFg =
    when {
      !row.supported || !row.granted -> MaterialTheme.colorScheme.onSurfaceVariant
      row.capabilityToggleId != null && !remoteEnabled -> MaterialTheme.colorScheme.onErrorContainer
      else -> MaterialTheme.colorScheme.onSecondaryContainer
    }

  ElevatedCard(
    modifier = Modifier.fillMaxWidth().testTag("privacy_perm_${row.id}"),
    shape = RoundedCornerShape(14.dp),
    colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text(row.title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
        Surface(shape = RoundedCornerShape(8.dp), color = badgeBg) {
          Text(
            text = statusText,
            style = MaterialTheme.typography.labelSmall,
            color = badgeFg,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
          )
        }
      }
      Text(
        text = row.dependentFeatures,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        TextButton(
          onClick = row.onOpenSettings,
          modifier = Modifier.testTag("privacy_open_${row.id}"),
        ) {
          Icon(
            imageVector = Icons.Outlined.Settings,
            contentDescription = "Open settings for ${row.title}",
            modifier = Modifier.size(16.dp),
          )
          Text("Settings", modifier = Modifier.padding(start = 4.dp))
        }
        if (row.capabilityToggleId != null) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
              text = if (remoteEnabled) "LAN On" else "LAN Off",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.padding(end = 6.dp),
            )
            Switch(
              checked = remoteEnabled,
              onCheckedChange = onToggleRemote,
              modifier = Modifier.testTag("privacy_toggle_${row.id}"),
            )
          }
        }
      }
    }
  }
}

@Composable
private fun ActiveSessionsCard(
  activeClients: List<com.example.ConnectedClientEntry>,
  timeFmt: SimpleDateFormat,
) {
  ElevatedCard(
    modifier = Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(16.dp),
    colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Text(
        text = "Active LAN Sessions (${activeClients.size})",
        style = MaterialTheme.typography.titleMedium,
      )
      if (activeClients.isEmpty()) {
        Text(
          text = "No remote LAN devices active in the last 5 minutes.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      } else {
        activeClients.forEachIndexed { idx, client ->
          if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
          Column(modifier = Modifier.padding(vertical = 4.dp)) {
            Text(
              text = "${client.ip} (${client.deviceLabel})",
              style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
            )
            Text(
              text = "${client.requestCount} requests • Last seen ${timeFmt.format(Date(client.lastSeenMs))}",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }
    }
  }
}

private fun buildPermissionRows(
  context: Context,
  onOpenStorageSettings: () -> Unit,
  onOpenNotificationSettings: () -> Unit,
  onOpenNotificationListenerSettings: () -> Unit,
  onOpenAccessibilitySettings: () -> Unit,
  onOpenSmsSettings: () -> Unit,
  onOpenLocationSettings: () -> Unit,
  onOpenWriteSettings: () -> Unit,
  onOpenCameraSettings: () -> Unit,
  onOpenPhoneSettings: () -> Unit,
): List<PermissionCapabilityRow> {
  val postNotifGranted =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
        PackageManager.PERMISSION_GRANTED
    } else {
      true
    }
  val cameraGranted =
    ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
      PackageManager.PERMISSION_GRANTED
  return listOf(
    PermissionCapabilityRow(
      id = "storage",
      title = "All Files Storage Access",
      dependentFeatures = "LAN file browser, uploads, downloads, copy/move, and backup tools.",
      granted = ServerPreferences.hasSharedStorageWriteAccess(context),
      onOpenSettings = onOpenStorageSettings,
    ),
    PermissionCapabilityRow(
      id = "notifications_post",
      title = "App Notifications",
      dependentFeatures = "Server foreground status, transfer alerts, and incoming WhatsApp alerts.",
      granted = postNotifGranted,
      supported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU,
      onOpenSettings = onOpenNotificationSettings,
    ),
    PermissionCapabilityRow(
      id = "notification_listener",
      title = "Notification Listener",
      dependentFeatures = "Mirror and dismiss phone notifications from the LAN browser.",
      granted = HostNotificationManager.isAccessGranted(context),
      capabilityToggleId = PrivacyAuditLog.CAP_NOTIFICATIONS,
      onOpenSettings = onOpenNotificationListenerSettings,
    ),
    PermissionCapabilityRow(
      id = "sms",
      title = "SMS Read / Send",
      dependentFeatures = "View SMS threads and send replies from the LAN browser.",
      granted = HostSmsManager.hasSmsPermissions(context),
      capabilityToggleId = PrivacyAuditLog.CAP_SMS,
      onOpenSettings = onOpenSmsSettings,
    ),
    PermissionCapabilityRow(
      id = "location",
      title = "Device Location",
      dependentFeatures = "Find-my-device GPS coordinates and Wi-Fi SSID detection.",
      granted = HostLocationManager.hasLocationPermission(context),
      capabilityToggleId = PrivacyAuditLog.CAP_LOCATION,
      onOpenSettings = onOpenLocationSettings,
    ),
    PermissionCapabilityRow(
      id = "phone",
      title = "Phone / Calls / Contacts",
      dependentFeatures = "Dialer, call status, call log, and contact lookup on LAN.",
      granted = HostPhoneManager.hasReadPhoneStatePermission(context),
      capabilityToggleId = PrivacyAuditLog.CAP_PHONE,
      onOpenSettings = onOpenPhoneSettings,
    ),
    PermissionCapabilityRow(
      id = "accessibility",
      title = "Accessibility Service",
      dependentFeatures = "Remote screen lock, screenshot, and global navigation actions.",
      granted = HostAccessibilityManager.isServiceEnabledInSettings(context),
      capabilityToggleId = PrivacyAuditLog.CAP_ACCESSIBILITY,
      onOpenSettings = onOpenAccessibilitySettings,
    ),
    PermissionCapabilityRow(
      id = "display",
      title = "Modify System Settings",
      dependentFeatures = "Remote brightness, screen timeout, and display controls.",
      granted = HostDisplayManager.canWriteSettings(context),
      capabilityToggleId = PrivacyAuditLog.CAP_DISPLAY,
      onOpenSettings = onOpenWriteSettings,
    ),
    PermissionCapabilityRow(
      id = "camera",
      title = "Camera",
      dependentFeatures = "Flashlight / camera preview actions when requested.",
      granted = cameraGranted,
      onOpenSettings = onOpenCameraSettings,
    ),
  )
}
