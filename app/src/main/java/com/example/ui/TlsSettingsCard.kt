package com.example.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Https
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.MainUiState
import com.example.ServerPreferences
import com.example.ServerStatus
import com.example.lanfilebox.TlsCertStatus
import com.example.lanfilebox.TlsCertificateManager
import com.example.ui.theme.AmberAccent
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.RoseError

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TlsSettingsCard(
  uiState: MainUiState,
  onHttpsToggle: (Boolean) -> Unit,
  onHttpsPortChange: (String) -> Unit,
  onApplyHttpsPort: () -> Unit,
  onSelectMode: (String) -> Unit,
  onSelectValidityDays: (Int) -> Unit,
  onRegenerateAutoCert: () -> Unit,
  onClearAutoCert: () -> Unit,
  onImportCertUri: (Uri) -> Unit,
  onImportKeyUri: (Uri) -> Unit,
  onClearCustomCerts: () -> Unit,
  onRestartServer: () -> Unit,
) {
  val settings = uiState.settings
  val tlsInfo = uiState.tlsInfo
  val isCustom = settings.tlsMode == ServerPreferences.TLS_MODE_CUSTOM
  val isRunning = uiState.runtime.status == ServerStatus.RUNNING
  val activeScheme = if (isRunning) uiState.runtime.urlScheme else if (settings.httpsEnabled) "https" else "http"
  val displayHost =
    when {
      isRunning && uiState.runtime.primaryIp != "0.0.0.0" -> uiState.runtime.primaryIp
      settings.bindIp != ServerPreferences.BIND_ALL_INTERFACES -> settings.bindIp
      else -> uiState.discoveredIps.firstOrNull() ?: "127.0.0.1"
    }
  val httpsPreviewUrl = "https://$displayHost:${settings.httpsPort}"
  val activeUrl = uiState.activeDisplayUrl

  val certPickerLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
      if (uri != null) onImportCertUri(uri)
    }
  val keyPickerLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
      if (uri != null) onImportKeyUri(uri)
    }

  val statusLabel =
    when (tlsInfo.status) {
      TlsCertStatus.VALID -> "Valid"
      TlsCertStatus.EXPIRING_SOON -> "Expiring Soon"
      TlsCertStatus.EXPIRED -> "Expired"
      TlsCertStatus.MISSING -> "Missing"
      TlsCertStatus.INVALID -> "Invalid"
    }
  val statusColor =
    when (tlsInfo.status) {
      TlsCertStatus.VALID -> EmeraldOnline
      TlsCertStatus.EXPIRING_SOON -> AmberAccent
      TlsCertStatus.EXPIRED, TlsCertStatus.INVALID -> RoseError
      TlsCertStatus.MISSING -> MaterialTheme.colorScheme.onSurfaceVariant
    }

  ElevatedCard(
    modifier = Modifier.fillMaxWidth().testTag("tls_settings_card"),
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
          modifier = Modifier.weight(1f),
        ) {
          Icon(
            imageVector = Icons.Outlined.Https,
            contentDescription = null,
            tint = if (uiState.runtime.httpsActive) EmeraldOnline else MaterialTheme.colorScheme.primary,
          )
          Text(
            text = "SSL / TLS (HTTPS)",
            style = MaterialTheme.typography.titleMedium,
          )
        }
        Surface(
          shape = RoundedCornerShape(8.dp),
          color =
            if (uiState.runtime.httpsActive && isRunning) EmeraldOnline.copy(alpha = 0.14f)
            else if (settings.httpsEnabled) AmberAccent.copy(alpha = 0.14f)
            else MaterialTheme.colorScheme.surfaceVariant,
        ) {
          Text(
            text =
              when {
                isRunning && uiState.runtime.httpsActive -> "HTTPS Active"
                settings.httpsEnabled -> "HTTPS Pending"
                else -> "HTTP Mode"
              },
            style = MaterialTheme.typography.labelSmall,
            color =
              when {
                isRunning && uiState.runtime.httpsActive -> EmeraldOnline
                settings.httpsEnabled -> AmberAccent
                else -> MaterialTheme.colorScheme.onSurfaceVariant
              },
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
          )
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "Enable HTTPS",
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Medium,
          )
          Text(
            text = "Encrypt LAN file browsing, uploads, downloads, and streaming with TLS 1.2/1.3. Turn off for plain HTTP fallback.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        Switch(
          checked = settings.httpsEnabled,
          onCheckedChange = onHttpsToggle,
          enabled = !uiState.tlsBusy,
          modifier = Modifier.testTag("tls_https_toggle"),
        )
      }

      if (uiState.tlsRestartRequired && isRunning) {
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = AmberAccent.copy(alpha = 0.14f),
          modifier = Modifier.fillMaxWidth().testTag("tls_restart_banner"),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(
              imageVector = Icons.Outlined.WarningAmber,
              contentDescription = null,
              tint = AmberAccent,
            )
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "Restart required",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
              )
              Text(
                text = "TLS settings changed while the server is running.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Button(
              onClick = onRestartServer,
              modifier = Modifier.testTag("tls_restart_server_btn"),
            ) {
              Text("Restart")
            }
          }
        }
      }

      Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(
          modifier = Modifier.padding(12.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Text(
            text = "Active ${activeScheme.uppercase()} address",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Text(
            text = activeUrl,
            style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          if (settings.httpsEnabled && activeUrl != httpsPreviewUrl) {
            Text(
              text = "HTTPS after restart: $httpsPreviewUrl",
              style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
          Text(
            text = "WhatsApp loopback API remains local-only on 127.0.0.1.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Top,
      ) {
        OutlinedTextField(
          value = uiState.httpsPortInput,
          onValueChange = onHttpsPortChange,
          label = { Text("HTTPS Port") },
          isError = uiState.httpsPortError != null,
          supportingText = {
            Text(uiState.httpsPortError ?: "Range 1024–65535 (default 8443)")
          },
          singleLine = true,
          keyboardOptions =
            KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
          keyboardActions = KeyboardActions(onDone = { onApplyHttpsPort() }),
          modifier = Modifier.weight(1f).testTag("tls_port_input"),
        )
        Button(
          onClick = onApplyHttpsPort,
          enabled = !uiState.tlsBusy,
          modifier = Modifier.padding(top = 6.dp).testTag("tls_save_port_btn"),
        ) {
          Text("Apply")
        }
      }

      HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)

      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(text = "Certificate Mode", style = MaterialTheme.typography.titleSmall)
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          FilterChip(
            selected = !isCustom,
            onClick = { onSelectMode(ServerPreferences.TLS_MODE_AUTO) },
            enabled = !uiState.tlsBusy,
            leadingIcon = {
              Icon(
                imageVector = Icons.Outlined.AutoAwesome,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
              )
            },
            label = { Text("Auto-generated") },
            modifier = Modifier.testTag("tls_mode_auto"),
          )
          FilterChip(
            selected = isCustom,
            onClick = { onSelectMode(ServerPreferences.TLS_MODE_CUSTOM) },
            enabled = !uiState.tlsBusy,
            leadingIcon = {
              Icon(
                imageVector = Icons.Outlined.VerifiedUser,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
              )
            },
            label = { Text("Custom certificate") },
            modifier = Modifier.testTag("tls_mode_custom"),
          )
        }
      }

      if (!isCustom) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text(
            text = "Validity for generated certificate",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            ServerPreferences.VALID_TLS_VALIDITY_DAYS.forEach { days ->
              val label =
                when (days) {
                  30 -> "30d"
                  90 -> "90d"
                  365 -> "1 yr"
                  825 -> "825d"
                  else -> "${days}d"
                }
              FilterChip(
                selected = settings.tlsValidityDays == days,
                onClick = { onSelectValidityDays(days) },
                enabled = !uiState.tlsBusy,
                label = { Text(label) },
                modifier = Modifier.testTag("tls_validity_$days"),
              )
            }
          }
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Button(
              onClick = onRegenerateAutoCert,
              enabled = !uiState.tlsBusy,
              modifier = Modifier.testTag("tls_regen_btn"),
            ) {
              if (uiState.tlsBusy) {
                CircularProgressIndicator(
                  modifier = Modifier.size(16.dp),
                  strokeWidth = 2.dp,
                )
              } else {
                Icon(
                  imageVector = Icons.Outlined.Refresh,
                  contentDescription = null,
                  modifier = Modifier.size(18.dp),
                )
              }
              Spacer(modifier = Modifier.width(6.dp))
              Text(if (tlsInfo.status == TlsCertStatus.MISSING) "Generate" else "Regenerate")
            }
            if (tlsInfo.status != TlsCertStatus.MISSING) {
              OutlinedButton(
                onClick = onClearAutoCert,
                enabled = !uiState.tlsBusy,
                modifier = Modifier.testTag("tls_clear_auto_btn"),
              ) {
                Icon(
                  imageVector = Icons.Outlined.DeleteOutline,
                  contentDescription = null,
                  modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Clear")
              }
            }
          }
        }
      } else {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text(
            text = "Import an X.509 certificate (.pem/.crt) and matching unencrypted PKCS#8 or RSA PKCS#1 private key (.pem). Keys stay in app-private storage and are never served over the LAN.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Button(
              onClick = { certPickerLauncher.launch(arrayOf("*/*")) },
              enabled = !uiState.tlsBusy,
              modifier = Modifier.testTag("tls_import_cert_btn"),
            ) {
              Icon(
                imageVector = Icons.Outlined.UploadFile,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
              )
              Spacer(modifier = Modifier.width(6.dp))
              Text(if (tlsInfo.hasCustomCert) "Replace Cert" else "Import Cert")
            }
            OutlinedButton(
              onClick = { keyPickerLauncher.launch(arrayOf("*/*")) },
              enabled = !uiState.tlsBusy,
              modifier = Modifier.testTag("tls_import_key_btn"),
            ) {
              Icon(
                imageVector = Icons.Outlined.Key,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
              )
              Spacer(modifier = Modifier.width(6.dp))
              Text(if (tlsInfo.hasCustomKey) "Replace Key" else "Import Key")
            }
            if (tlsInfo.hasCustomCert || tlsInfo.hasCustomKey) {
              OutlinedButton(
                onClick = onClearCustomCerts,
                enabled = !uiState.tlsBusy,
                modifier = Modifier.testTag("tls_clear_custom_btn"),
              ) {
                Icon(
                  imageVector = Icons.Outlined.DeleteOutline,
                  contentDescription = null,
                  modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Clear")
              }
            }
          }
        }
      }

      Surface(
        shape = RoundedCornerShape(12.dp),
        color = statusColor.copy(alpha = 0.09f),
        modifier = Modifier.fillMaxWidth().testTag("tls_cert_status_box"),
      ) {
        Column(
          modifier = Modifier.padding(12.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = "Certificate Status",
              style = MaterialTheme.typography.labelMedium,
              fontWeight = FontWeight.SemiBold,
            )
            Text(
              text = statusLabel,
              style = MaterialTheme.typography.labelMedium,
              color = statusColor,
              fontWeight = FontWeight.Bold,
            )
          }
          Text(
            text = tlsInfo.message,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          if (tlsInfo.subject.isNotBlank()) {
            Text(
              text = "Subject: ${tlsInfo.subject}",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
          if (tlsInfo.notAfterMs > 0L) {
            val keySummary =
              if (tlsInfo.keyAlgorithm.isNotBlank() && tlsInfo.keySizeBits > 0) {
                " • ${tlsInfo.keyAlgorithm}-${tlsInfo.keySizeBits}"
              } else {
                ""
              }
            Text(
              text = "Expires: ${TlsCertificateManager.formatDateUtc(tlsInfo.notAfterMs)} UTC (${tlsInfo.daysUntilExpiry}d)$keySummary",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          if (tlsInfo.sha256Fingerprint.isNotBlank()) {
            Text(
              text = "SHA-256: ${tlsInfo.sha256Fingerprint}",
              style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
      }

      Surface(
        shape = RoundedCornerShape(12.dp),
        color = AmberAccent.copy(alpha = 0.10f),
        modifier = Modifier.fillMaxWidth().testTag("tls_trust_warning"),
      ) {
        Row(
          modifier = Modifier.padding(12.dp),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          verticalAlignment = Alignment.Top,
        ) {
          Icon(
            imageVector = Icons.Outlined.WarningAmber,
            contentDescription = null,
            tint = AmberAccent,
            modifier = Modifier.size(18.dp),
          )
          Text(
            text =
              if (isCustom) {
                "Custom certificates signed by a local or private CA must be trusted on each client device. Publicly trusted certificates generally require a real domain name and domain validation. Invalid or expired certificates stop HTTPS instead of downgrading to HTTP."
              } else {
                "Self-signed certificates encrypt traffic on your Wi-Fi, but browsers will show a trust warning until you accept or install the certificate on each device. For warning-free access, import a certificate trusted by your devices (public CAs require a domain)."
              },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }
  }
}
