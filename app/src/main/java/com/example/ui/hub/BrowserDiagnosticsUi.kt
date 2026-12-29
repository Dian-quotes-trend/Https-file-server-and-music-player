package com.example.ui.hub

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.lanfilebox.hub.BrowserDiagnostics
import com.example.lanfilebox.hub.BrowserDiagnosticsSnapshot

@Composable
fun BrowserSiteInfoDialog(
  origin: String,
  registrableHost: String?,
  isSecureHttps: Boolean,
  desktopMode: Boolean,
  incognitoEnabled: Boolean,
  adBlockEnabled: Boolean,
  allowSiteResources: Boolean,
  cameraPermissionGranted: Boolean,
  micPermissionGranted: Boolean,
  locationPermissionGranted: Boolean,
  onToggleAllowSiteResources: (Boolean) -> Unit,
  onToggleDesktopMode: () -> Unit,
  onOpenInChrome: () -> Unit,
  onOpenInCustomTab: () -> Unit,
  onReloadSite: () -> Unit,
  onCopyDiagnostics: () -> Unit,
  onDismiss: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    modifier = Modifier.testTag("hub_browser_site_info_dialog"),
    title = {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(
          imageVector = if (isSecureHttps) Icons.Outlined.Lock else Icons.Outlined.LockOpen,
          contentDescription = null,
          tint = if (isSecureHttps) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.error,
        )
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = registrableHost ?: origin,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            text =
              if (isSecureHttps) stringResource(R.string.browser_site_secure_https)
              else stringResource(R.string.browser_site_unencrypted),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    },
    text = {
      Column(
        modifier =
          Modifier.fillMaxWidth()
            .heightIn(max = 440.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        SiteInfoStatusRow(
          label = stringResource(R.string.browser_site_origin_label),
          value = origin,
        )
        SiteInfoStatusRow(
          label = stringResource(R.string.browser_site_profile_label),
          value = if (desktopMode) "Desktop Layout (WebView)" else "Mobile (WebView)",
        )
        SiteInfoStatusRow(
          label = stringResource(R.string.browser_site_cookies_label),
          value =
            if (incognitoEnabled) "First-party only (Private Mode)"
            else "First-party & third-party allowed",
        )
        SiteInfoStatusRow(
          label = stringResource(R.string.browser_site_permissions_label),
          value =
            buildString {
              append("Cam: ${if (cameraPermissionGranted) "Allowed" else "Off"}")
              append(" • Mic: ${if (micPermissionGranted) "Allowed" else "Off"}")
              append(" • Loc: ${if (locationPermissionGranted) "Allowed" else "Off"}")
            },
        )

        HorizontalDivider()

        Surface(
          shape = RoundedCornerShape(12.dp),
          color = MaterialTheme.colorScheme.surfaceContainer,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier =
              Modifier.fillMaxWidth()
                .heightIn(min = 56.dp)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Icon(
              imageVector = Icons.Outlined.Shield,
              contentDescription = null,
              tint = if (allowSiteResources) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary,
            )
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = stringResource(R.string.browser_allow_site_resources),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
              )
              Text(
                text =
                  if (!adBlockEnabled) "Global Shields paused."
                  else if (incognitoEnabled) "Applies to this private session only."
                  else "Bypass tracker/attribution blocks only on ${registrableHost ?: "this site"}.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Switch(
              checked = allowSiteResources,
              onCheckedChange = onToggleAllowSiteResources,
              enabled = registrableHost != null,
              modifier = Modifier.testTag("hub_browser_site_allow_resources_switch"),
            )
          }
        }

        Surface(
          shape = RoundedCornerShape(12.dp),
          color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Text(
            text = stringResource(R.string.browser_chrome_session_notice),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.padding(10.dp),
          )
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Button(
            onClick = {
              onDismiss()
              onOpenInChrome()
            },
            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("hub_browser_site_open_chrome"),
          ) {
            Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(stringResource(R.string.browser_open_in_chrome), maxLines = 1, overflow = TextOverflow.Ellipsis)
          }
          OutlinedButton(
            onClick = {
              onDismiss()
              onOpenInCustomTab()
            },
            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("hub_browser_site_open_custom_tab"),
          ) {
            Text(stringResource(R.string.browser_open_custom_tab), maxLines = 1, overflow = TextOverflow.Ellipsis)
          }
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          OutlinedButton(
            onClick = {
              onDismiss()
              onReloadSite()
            },
            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("hub_browser_site_reload"),
          ) {
            Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(stringResource(R.string.browser_reload_site))
          }
          OutlinedButton(
            onClick = onToggleDesktopMode,
            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("hub_browser_site_toggle_desktop"),
          ) {
            Text(if (desktopMode) "Mobile Mode" else "Desktop Mode")
          }
        }

        TextButton(
          onClick = onCopyDiagnostics,
          modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("hub_browser_site_copy_diag"),
        ) {
          Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text(stringResource(R.string.browser_copy_redacted_diagnostics))
        }
      }
    },
    confirmButton = {
      TextButton(
        onClick = onDismiss,
        modifier = Modifier.heightIn(min = 48.dp),
      ) {
        Text(stringResource(R.string.action_close))
      }
    },
  )
}

@Composable
private fun SiteInfoStatusRow(
  label: String,
  value: String,
) {
  Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Text(
      text = value,
      style = MaterialTheme.typography.bodySmall,
      fontWeight = FontWeight.Medium,
      color = MaterialTheme.colorScheme.onSurface,
    )
  }
}

@Composable
fun BrowserDiagnosticsDialog(
  snapshot: BrowserDiagnosticsSnapshot,
  onToggleVerbose: (Boolean) -> Unit,
  onCopyReport: (String) -> Unit,
  onClearConsoleEvents: () -> Unit,
  onDismiss: () -> Unit,
) {
  val reportText = BrowserDiagnostics.formatRedactedReport(snapshot)
  AlertDialog(
    onDismissRequest = onDismiss,
    modifier = Modifier.testTag("hub_browser_diagnostics_dialog"),
    title = {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(
          imageVector = Icons.Outlined.BugReport,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
        )
        Text(
          text = stringResource(R.string.browser_diagnostics_title),
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.Bold,
        )
      }
    },
    text = {
      Column(
        modifier = Modifier.fillMaxWidth().heightIn(max = 440.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = MaterialTheme.colorScheme.surfaceContainer,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier =
              Modifier.fillMaxWidth()
                .heightIn(min = 52.dp)
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = stringResource(R.string.browser_verbose_diagnostics_label),
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
              )
              Text(
                text = stringResource(R.string.browser_verbose_diagnostics_desc),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Switch(
              checked = snapshot.verboseCollectionEnabled,
              onCheckedChange = onToggleVerbose,
              modifier = Modifier.testTag("hub_browser_diag_verbose_switch"),
            )
          }
        }

        Surface(
          shape = RoundedCornerShape(10.dp),
          color = MaterialTheme.colorScheme.surfaceContainerLow,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
          modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
        ) {
          Text(
            text = reportText,
            style =
              MaterialTheme.typography.bodySmall.copy(
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                lineHeight = 15.sp,
              ),
            modifier =
              Modifier.fillMaxWidth()
                .heightIn(min = 160.dp, max = 300.dp)
                .verticalScroll(rememberScrollState())
                .padding(10.dp)
                .testTag("hub_browser_diag_report_text"),
          )
        }
      }
    },
    confirmButton = {
      Button(
        onClick = { onCopyReport(reportText) },
        modifier = Modifier.heightIn(min = 48.dp).testTag("hub_browser_diag_copy_btn"),
      ) {
        Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text(stringResource(R.string.browser_copy_redacted_diagnostics))
      }
    },
    dismissButton = {
      Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (snapshot.consoleEvents.isNotEmpty() || snapshot.navigationSequence.isNotEmpty()) {
          TextButton(
            onClick = onClearConsoleEvents,
            modifier = Modifier.heightIn(min = 48.dp),
          ) {
            Text("Clear Log")
          }
        }
        TextButton(
          onClick = onDismiss,
          modifier = Modifier.heightIn(min = 48.dp),
        ) {
          Text(stringResource(R.string.action_close))
        }
      }
    },
  )
}
