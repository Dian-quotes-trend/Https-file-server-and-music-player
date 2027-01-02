package com.example.ui.hub

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.BatteryAlert
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Nightlight
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ConnectedClientEntry
import com.example.DeviceStats
import com.example.FsiScheduler
import com.example.QrCodeGenerator
import com.example.R
import com.example.ServerPreferences
import com.example.ServerRuntimeBus
import com.example.TrustedWifiMonitor
import com.example.lanfilebox.ShareAccessManager
import com.example.lanfilebox.ShareLinkEntry
import com.example.lanfilebox.TrustedDeviceManager
import com.example.lanfilebox.TrustedDeviceRecord
import com.example.lanfilebox.hub.WifiDirectProtocol
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun HubQrCodeDialog(
  url: String,
  isHttps: Boolean,
  copied: Boolean,
  onCopy: () -> Unit,
  onDismiss: () -> Unit,
  activeWifiSsid: String = "",
  initialWifiPassphrase: String = "",
  onSaveWifiPassphrase: (ssid: String, passphrase: String) -> Unit = { _, _ -> },
  onCopyText: (label: String, value: String) -> Unit = { _, _ -> },
) {
  val context = LocalContext.current
  var selectedTab by remember { mutableIntStateOf(0) } // 0 = Server & Guest, 1 = Wi-Fi Connect
  var guestShare by remember {
    mutableStateOf<ShareLinkEntry?>(
      ShareAccessManager.listShares(context).firstOrNull {
        it.isActive() && it.label == "Quick Hub Guest"
      },
    )
  }
  var showGuestQrInstead by remember { mutableStateOf(false) }

  val detectedSsid = remember(activeWifiSsid) {
    activeWifiSsid.trim().ifBlank { TrustedWifiMonitor.readCurrentWifiSsid(context).orEmpty() }
  }
  var wifiSsid by remember(detectedSsid) { mutableStateOf(detectedSsid) }
  var wifiPassphrase by remember(initialWifiPassphrase) { mutableStateOf(initialWifiPassphrase) }
  var showWifiPassword by remember { mutableStateOf(false) }
  var localCopiedTag by remember { mutableStateOf<String?>(null) }

  val baseLanUrl = url.trimEnd('/')
  val activeGuestUrl = guestShare?.let { "$baseLanUrl/s/${it.token}" }
  val activeServerQrText = if (showGuestQrInstead && activeGuestUrl != null) activeGuestUrl else url
  val wifiQrPayload = remember(wifiSsid, wifiPassphrase) {
    if (wifiSsid.isBlank()) ""
    else WifiDirectProtocol.buildWifiQrPayload(wifiSsid, wifiPassphrase)
  }
  val activeQrPayload = if (selectedTab == 0) activeServerQrText else wifiQrPayload

  val qrBitmap by
    produceState<Bitmap?>(initialValue = null, key1 = activeQrPayload) {
      value =
        if (activeQrPayload.isBlank()) {
          null
        } else {
          withContext(Dispatchers.Default) {
            runCatching {
              QrCodeGenerator.renderBitmap(
                text = activeQrPayload,
                targetPixelSize = 640,
                quietZoneModules = QrCodeGenerator.DEFAULT_QUIET_ZONE_MODULES,
              )
            }.getOrNull()
          }
        }
    }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    Surface(
      modifier =
        Modifier.fillMaxWidth(0.92f)
          .clip(RoundedCornerShape(22.dp))
          .testTag("hub_qr_dialog"),
      shape = RoundedCornerShape(22.dp),
      color = MaterialTheme.colorScheme.surface,
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
      Column(
        modifier =
          Modifier.fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(
              imageVector = Icons.Outlined.QrCode2,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
            )
            Text(
              text = "Scan to Connect",
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.onSurface,
            )
          }
          IconButton(
            onClick = onDismiss,
            modifier = Modifier.testTag("hub_qr_close_button"),
          ) {
            Icon(
              imageVector = Icons.Outlined.Close,
              contentDescription = stringResource(R.string.cd_hub_close),
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          FilterChip(
            selected = selectedTab == 0,
            onClick = { selectedTab = 0 },
            label = { Text(stringResource(R.string.qr_tab_server_guest), maxLines = 1, overflow = TextOverflow.Ellipsis) },
            leadingIcon = {
              Icon(imageVector = Icons.Outlined.Link, contentDescription = null, modifier = Modifier.size(16.dp))
            },
            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("hub_qr_tab_server"),
          )
          FilterChip(
            selected = selectedTab == 1,
            onClick = { selectedTab = 1 },
            label = { Text(stringResource(R.string.qr_tab_wifi_connect), maxLines = 1, overflow = TextOverflow.Ellipsis) },
            leadingIcon = {
              Icon(imageVector = Icons.Outlined.Wifi, contentDescription = null, modifier = Modifier.size(16.dp))
            },
            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("hub_qr_tab_wifi"),
          )
        }

        // Pure-white quiet zone container ensures reliable camera scanning in dark mode.
        Surface(
          shape = RoundedCornerShape(16.dp),
          color = Color.White,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
          modifier =
            Modifier.fillMaxWidth(0.76f)
              .aspectRatio(1f)
              .testTag("hub_qr_image_container"),
        ) {
          Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(12.dp),
          ) {
            val bmp = qrBitmap
            when {
              activeQrPayload.isBlank() -> {
                Text(
                  text = "Enter your Wi-Fi network name below to generate a scannable join QR.",
                  style = MaterialTheme.typography.bodySmall,
                  color = Color(0xFF475569),
                  textAlign = TextAlign.Center,
                )
              }
              bmp != null -> {
                Image(
                  bitmap = bmp.asImageBitmap(),
                  contentDescription = "QR code",
                  contentScale = ContentScale.Fit,
                  filterQuality = FilterQuality.None,
                  modifier = Modifier.fillMaxWidth().aspectRatio(1f),
                )
              }
              else -> {
                CircularProgressIndicator(
                  color = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.size(32.dp),
                )
              }
            }
          }
        }

        if (selectedTab == 0) {
          Text(
            text = activeServerQrText,
            style = MaterialTheme.typography.bodyMedium,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.testTag("hub_qr_url_text"),
          )

          // 1-Tap Temporary Guest Link (30m)
          Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier = Modifier.padding(12.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              val currentGuest = guestShare?.takeIf { it.isActive() }
              Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Text(
                  text = "1-Tap Guest Pass",
                  style = MaterialTheme.typography.labelLarge,
                  fontWeight = FontWeight.Bold,
                  color = MaterialTheme.colorScheme.onSurface,
                )
                if (currentGuest != null) {
                  val minsLeft = ((currentGuest.expiresAtMs - System.currentTimeMillis()) / 60_000L)
                    .coerceAtLeast(1L)
                  Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                  ) {
                    Text(
                      text = "Code ${currentGuest.token.take(6).uppercase()} • ${minsLeft}m left",
                      style = MaterialTheme.typography.labelSmall,
                      fontWeight = FontWeight.SemiBold,
                      color = MaterialTheme.colorScheme.primary,
                      modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                  }
                }
              }

              if (currentGuest == null) {
                Text(
                  text = "Create a temporary read-only link (30 min, up to 15 opens) without sharing your Admin PIN.",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Button(
                  onClick = {
                    val created = ShareAccessManager.createShare(
                      context = context,
                      driveId = "internal",
                      relPath = "/",
                      isDirectory = true,
                      label = "Quick Hub Guest",
                      expiresInMinutes = 30,
                      maxUses = 15,
                    )
                    guestShare = created
                    showGuestQrInstead = true
                  },
                  modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("hub_qr_generate_guest_button"),
                  shape = RoundedCornerShape(12.dp),
                ) {
                  Icon(imageVector = Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                  Spacer(modifier = Modifier.width(6.dp))
                  Text("Create 30-Min Guest Code")
                }
              } else {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  FilterChip(
                    selected = !showGuestQrInstead,
                    onClick = { showGuestQrInstead = false },
                    label = { Text("Server QR", maxLines = 1) },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                  )
                  FilterChip(
                    selected = showGuestQrInstead,
                    onClick = { showGuestQrInstead = true },
                    label = { Text("Guest QR", maxLines = 1) },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                  )
                }
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  OutlinedButton(
                    onClick = {
                      onCopyText("Guest Link", "$baseLanUrl/s/${currentGuest.token}")
                      localCopiedTag = "guest"
                    },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    shape = RoundedCornerShape(10.dp),
                  ) {
                    Text(if (localCopiedTag == "guest") "Copied Link" else "Copy Guest")
                  }
                  OutlinedButton(
                    onClick = {
                      ShareAccessManager.revokeShare(context, currentGuest.token)
                      guestShare = null
                      showGuestQrInstead = false
                    },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    shape = RoundedCornerShape(10.dp),
                  ) {
                    Text("Revoke", color = MaterialTheme.colorScheme.error)
                  }
                }
              }
            }
          }

          if (isHttps) {
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.14f),
              border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.4f)),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Icon(
                  imageVector = Icons.Outlined.Security,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.tertiary,
                  modifier = Modifier.size(18.dp),
                )
                Text(
                  text = "HTTPS is active with a local certificate. Accept the browser trust warning on the client device to open files.",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurface,
                )
              }
            }
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            OutlinedButton(
              onClick = onDismiss,
              modifier = Modifier.weight(1f).heightIn(min = 48.dp),
              shape = RoundedCornerShape(12.dp),
            ) {
              Text("Close")
            }
            Button(
              onClick = {
                if (showGuestQrInstead && activeGuestUrl != null) {
                  onCopyText("Guest Link", activeGuestUrl)
                  localCopiedTag = "guest"
                } else {
                  onCopy()
                }
              },
              modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("hub_qr_copy_button"),
              shape = RoundedCornerShape(12.dp),
              colors =
                ButtonDefaults.buttonColors(
                  containerColor = MaterialTheme.colorScheme.primary,
                  contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
            ) {
              Icon(
                imageVector = if (copied || localCopiedTag == "guest") Icons.Outlined.Check else Icons.Outlined.ContentCopy,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
              )
              Spacer(modifier = Modifier.width(6.dp))
              Text(
                when {
                  showGuestQrInstead && localCopiedTag == "guest" -> "Copied"
                  showGuestQrInstead -> "Copy Guest"
                  copied -> "Copied"
                  else -> "Copy URL"
                },
              )
            }
          }
        } else {
          OutlinedTextField(
            value = wifiSsid,
            onValueChange = { wifiSsid = it },
            label = { Text("Wi-Fi Network (SSID)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("hub_qr_wifi_ssid_input"),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
          )
          OutlinedTextField(
            value = wifiPassphrase,
            onValueChange = {
              wifiPassphrase = it
              if (wifiSsid.isNotBlank()) {
                onSaveWifiPassphrase(wifiSsid, it)
              }
            },
            label = { Text("Wi-Fi Password (optional if open)") },
            singleLine = true,
            visualTransformation =
              if (showWifiPassword) VisualTransformation.None else PasswordVisualTransformation(),
            trailingIcon = {
              IconButton(onClick = { showWifiPassword = !showWifiPassword }) {
                Icon(
                  imageVector =
                    if (showWifiPassword) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                  contentDescription = if (showWifiPassword) "Hide password" else "Show password",
                )
              }
            },
            modifier = Modifier.fillMaxWidth().testTag("hub_qr_wifi_pass_input"),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
          )
          Text(
            text = "Scan with another phone’s Camera app to join the Wi-Fi network before opening the LAN URL.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
          )
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            OutlinedButton(
              onClick = onDismiss,
              modifier = Modifier.weight(1f).heightIn(min = 48.dp),
              shape = RoundedCornerShape(12.dp),
            ) {
              Text("Close")
            }
            Button(
              enabled = wifiSsid.isNotBlank(),
              onClick = {
                onSaveWifiPassphrase(wifiSsid, wifiPassphrase)
                val summary = if (wifiPassphrase.isBlank()) "SSID: $wifiSsid" else "SSID: $wifiSsid\nPassword: $wifiPassphrase"
                onCopyText("Wi-Fi Credentials", summary)
                localCopiedTag = "wifi"
              },
              modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("hub_qr_wifi_copy_button"),
              shape = RoundedCornerShape(12.dp),
            ) {
              Icon(
                imageVector = if (localCopiedTag == "wifi") Icons.Outlined.Check else Icons.Outlined.ContentCopy,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
              )
              Spacer(modifier = Modifier.width(6.dp))
              Text(if (localCopiedTag == "wifi") "Copied" else "Copy Wi-Fi")
            }
          }
        }
      }
    }
  }
}

@Composable
fun HubClientsHistoryDialog(
  activeConnections: Int,
  clients: List<ConnectedClientEntry>,
  blockedIps: Set<String> = emptySet(),
  onToggleBlockIp: (ip: String, shouldBlock: Boolean) -> Unit = { _, _ -> },
  onClearHistory: () -> Unit,
  onDismiss: () -> Unit,
  trustedDevices: List<TrustedDeviceRecord> = emptyList(),
  onRenameDevice: (deviceId: String, newLabel: String) -> Unit = { _, _ -> },
  onSetDeviceRole: (deviceId: String, role: String) -> Unit = { _, _ -> },
  onRevokeDeviceSession: (deviceId: String) -> Unit = {},
  onToggleBlockDevice: (deviceId: String, shouldBlock: Boolean) -> Unit = { _, _ -> },
  onForgetDevice: (deviceId: String) -> Unit = {},
) {
  val nowMs = System.currentTimeMillis()
  val lanDevices = remember(trustedDevices) { trustedDevices.filter { !it.isLoopback } }
  val lanClients = remember(clients) { clients.filter { !it.isLoopback } }
  val localClients = remember(clients) { clients.filter { it.isLoopback } }
  val knownIpsFromDevices = remember(lanDevices) { lanDevices.flatMap { it.knownIps + it.lastIp }.map { it.lowercase() }.toSet() }
  val historyIpSet = remember(clients, knownIpsFromDevices) {
    clients.map { it.ip.lowercase() }.toSet() + knownIpsFromDevices
  }
  val extraBlockedIps = remember(blockedIps, historyIpSet) {
    blockedIps.filterNot { it.lowercase() in historyIpSet }.sorted()
  }
  val activeLanCount =
    remember(lanDevices, lanClients, nowMs) {
      if (lanDevices.isNotEmpty()) {
        lanDevices.count { it.isActiveAt(nowMs, ServerRuntimeBus.ACTIVE_CLIENT_WINDOW_MS) }
      } else {
        lanClients.count { it.isActiveAt(nowMs, ServerRuntimeBus.ACTIVE_CLIENT_WINDOW_MS) }
      }
    }

  var renamingDevice by remember { mutableStateOf<TrustedDeviceRecord?>(null) }
  var renameDraft by remember { mutableStateOf("") }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    Surface(
      modifier =
        Modifier.fillMaxWidth(0.94f)
          .clip(RoundedCornerShape(22.dp))
          .testTag("hub_clients_dialog"),
      shape = RoundedCornerShape(22.dp),
      color = MaterialTheme.colorScheme.surface,
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
      Column(
        modifier = Modifier.fillMaxWidth().padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f),
          ) {
            Icon(
              imageVector = Icons.Outlined.Devices,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
            )
            Column {
              Text(
                text = "Trusted LAN Device Manager",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
              )
              Text(
                text = "$activeLanCount active (5m) • $activeConnections live socket${if (activeConnections == 1) "" else "s"}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
          IconButton(
            onClick = onDismiss,
            modifier = Modifier.testTag("hub_clients_close_button"),
          ) {
            Icon(
              imageVector = Icons.Outlined.Close,
              contentDescription = stringResource(R.string.cd_hub_close),
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))

        if (lanDevices.isEmpty() && clients.isEmpty() && extraBlockedIps.isEmpty()) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(
              imageVector = Icons.Outlined.Devices,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.size(36.dp),
            )
            Text(
              text = "No client requests recorded yet",
              style = MaterialTheme.typography.bodyMedium,
              fontWeight = FontWeight.SemiBold,
              color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
              text = "Remembered devices track identity across DHCP IP changes once they connect to your LAN URL.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              textAlign = TextAlign.Center,
            )
          }
        } else {
          LazyColumn(
            modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            if (lanDevices.isNotEmpty()) {
              item {
                Text(
                  text = "REMEMBERED LAN DEVICES (${lanDevices.size})",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              items(lanDevices, key = { "dev_${it.deviceId}" }) { device ->
                val ipBlocked = device.lastIp.lowercase() in blockedIps
                TrustedDeviceRow(
                  device = device,
                  nowMs = nowMs,
                  ipBlocked = ipBlocked,
                  onStartRename = {
                    renameDraft = device.customLabel ?: device.label
                    renamingDevice = device
                  },
                  onSelectRole = { role -> onSetDeviceRole(device.deviceId, role) },
                  onRevokeSession = { onRevokeDeviceSession(device.deviceId) },
                  onToggleBlock = { onToggleBlockDevice(device.deviceId, !device.blocked) },
                  onForget = { onForgetDevice(device.deviceId) },
                )
              }
            } else if (lanClients.isNotEmpty()) {
              item {
                Text(
                  text = "EXTERNAL LAN DEVICES (${lanClients.size})",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              items(lanClients, key = { it.ip }) { entry ->
                val isBlocked = entry.ip.lowercase() in blockedIps
                ClientHistoryRow(
                  entry = entry,
                  nowMs = nowMs,
                  isBlocked = isBlocked,
                  onToggleBlock = { onToggleBlockIp(entry.ip, !isBlocked) },
                )
              }
            }
            if (extraBlockedIps.isNotEmpty()) {
              item {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                  text = "BLOCKED LAN IPS (${extraBlockedIps.size})",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.error,
                )
              }
              items(extraBlockedIps, key = { "blocked_$it" }) { blockedIp ->
                Surface(
                  modifier = Modifier.fillMaxWidth(),
                  shape = RoundedCornerShape(12.dp),
                  color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f),
                  border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.4f)),
                ) {
                  Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                  ) {
                    Text(
                      text = blockedIp,
                      style = MaterialTheme.typography.bodySmall,
                      fontFamily = FontFamily.Monospace,
                      fontWeight = FontWeight.SemiBold,
                      color = MaterialTheme.colorScheme.error,
                      modifier = Modifier.weight(1f),
                    )
                    OutlinedButton(
                      onClick = { onToggleBlockIp(blockedIp, false) },
                      modifier = Modifier.heightIn(min = 48.dp).testTag("hub_client_block_$blockedIp"),
                    ) {
                      Text(stringResource(R.string.action_unblock_ip))
                    }
                  }
                }
              }
            }
            if (localClients.isNotEmpty()) {
              item {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                  text = "LOCAL HUB / LOOPBACK (${localClients.size})",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              items(localClients, key = { "local_${it.ip}" }) { entry ->
                ClientHistoryRow(
                  entry = entry,
                  nowMs = nowMs,
                  isBlocked = false,
                  onToggleBlock = null,
                )
              }
            }
          }
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          OutlinedButton(
            onClick = onClearHistory,
            enabled = clients.isNotEmpty(),
            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("hub_clients_clear_button"),
            shape = RoundedCornerShape(12.dp),
          ) {
            Icon(
              imageVector = Icons.Outlined.DeleteOutline,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text("Clear Log")
          }
          Button(
            onClick = onDismiss,
            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
            shape = RoundedCornerShape(12.dp),
          ) {
            Text("Done")
          }
        }
      }
    }
  }

  renamingDevice?.let { target ->
    AlertDialog(
      onDismissRequest = { renamingDevice = null },
      title = { Text("Rename Device") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text(
            text = "Give this remembered device a recognizable name (persists across DHCP IP changes).",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          OutlinedTextField(
            value = renameDraft,
            onValueChange = { renameDraft = it.take(48) },
            label = { Text("Device label") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("device_rename_input"),
          )
        }
      },
      confirmButton = {
        Button(
          onClick = {
            onRenameDevice(target.deviceId, renameDraft)
            renamingDevice = null
          },
          modifier = Modifier.heightIn(min = 48.dp).testTag("device_rename_save_btn"),
        ) {
          Text("Save")
        }
      },
      dismissButton = {
        TextButton(
          onClick = { renamingDevice = null },
          modifier = Modifier.heightIn(min = 48.dp),
        ) {
          Text("Cancel")
        }
      },
    )
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TrustedDeviceRow(
  device: TrustedDeviceRecord,
  nowMs: Long,
  ipBlocked: Boolean,
  onStartRename: () -> Unit,
  onSelectRole: (String) -> Unit,
  onRevokeSession: () -> Unit,
  onToggleBlock: () -> Unit,
  onForget: () -> Unit,
) {
  val isActive = device.isActiveAt(nowMs, ServerRuntimeBus.ACTIVE_CLIENT_WINDOW_MS)
  val isAnyBlocked = device.blocked || ipBlocked
  Surface(
    modifier = Modifier.fillMaxWidth().testTag("trusted_device_card_${device.deviceId}"),
    shape = RoundedCornerShape(14.dp),
    color =
      if (isAnyBlocked) MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.28f)
      else MaterialTheme.colorScheme.surfaceContainerHigh,
    border =
      BorderStroke(
        width = 1.dp,
        color =
          when {
            isAnyBlocked -> MaterialTheme.colorScheme.error.copy(alpha = 0.6f)
            isActive -> MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
            else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
          },
      ),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.weight(1f),
        ) {
          Box(
            modifier =
              Modifier.size(8.dp)
                .clip(CircleShape)
                .background(
                  when {
                    isAnyBlocked -> MaterialTheme.colorScheme.error
                    isActive -> MaterialTheme.colorScheme.tertiary
                    else -> MaterialTheme.colorScheme.outline
                  },
                ),
          )
          Text(
            text = device.label,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
          )
          if (isAnyBlocked) {
            Surface(shape = RoundedCornerShape(6.dp), color = MaterialTheme.colorScheme.error) {
              Text(
                text = "BLOCKED",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onError,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
              )
            }
          } else if (isActive) {
            Surface(
              shape = RoundedCornerShape(6.dp),
              color = MaterialTheme.colorScheme.primaryContainer,
            ) {
              Text(
                text = "LIVE",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
              )
            }
          }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
          Text(
            text = formatRelativeSeen(device.lastSeenMs, nowMs),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          IconButton(
            onClick = onStartRename,
            modifier = Modifier.testTag("device_rename_btn_${device.deviceId}"),
          ) {
            Icon(
              imageVector = Icons.Outlined.Edit,
              contentDescription = "Rename ${device.label}",
              modifier = Modifier.size(18.dp),
            )
          }
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        val pastCount = (device.knownIps.size - 1).coerceAtLeast(0)
        Text(
          text =
            if (pastCount > 0) "${device.lastIp} (DHCP +$pastCount past)"
            else device.lastIp,
          style = MaterialTheme.typography.bodySmall,
          fontFamily = FontFamily.Monospace,
          color = if (isAnyBlocked) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
        )
        Text(
          text = "${device.requestCount} req • ${DeviceStats.formatBytes(device.bytesServed)}",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }

      if (device.recentTransfers.isNotEmpty()) {
        Text(
          text = "Recent: ${device.recentTransfers.take(2).joinToString(" • ")}",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
      }

      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        val roles = listOf(
          TrustedDeviceManager.ROLE_DEFAULT to "Default",
          TrustedDeviceManager.ROLE_ADMIN to "Admin",
          TrustedDeviceManager.ROLE_READONLY to "Read-only",
        )
        roles.forEach { (roleKey, roleLabel) ->
          FilterChip(
            selected = device.roleOverride == roleKey,
            onClick = { onSelectRole(roleKey) },
            label = { Text(roleLabel) },
            modifier = Modifier.heightIn(min = 48.dp).testTag("device_role_${roleKey}_${device.deviceId}"),
          )
        }
      }

      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        OutlinedButton(
          onClick = onRevokeSession,
          modifier = Modifier.heightIn(min = 48.dp).testTag("device_revoke_btn_${device.deviceId}"),
        ) {
          Text("Revoke Session")
        }
        OutlinedButton(
          onClick = onToggleBlock,
          modifier = Modifier.heightIn(min = 48.dp).testTag("device_block_btn_${device.deviceId}"),
        ) {
          Text(
            text = if (device.blocked) "Unblock Device" else "Block Device",
            color = if (device.blocked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
          )
        }
        OutlinedButton(
          onClick = onForget,
          modifier = Modifier.heightIn(min = 48.dp).testTag("device_forget_btn_${device.deviceId}"),
        ) {
          Text("Forget")
        }
      }
    }
  }
}

@Composable
private fun ClientHistoryRow(
  entry: ConnectedClientEntry,
  nowMs: Long,
  isBlocked: Boolean = false,
  onToggleBlock: (() -> Unit)? = null,
) {
  val isActive = entry.isActiveAt(nowMs, ServerRuntimeBus.ACTIVE_CLIENT_WINDOW_MS)
  Surface(
    modifier = Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(12.dp),
    color =
      if (isBlocked) MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.28f)
      else MaterialTheme.colorScheme.surfaceContainerHigh,
    border =
      BorderStroke(
        width = 1.dp,
        color =
          when {
            isBlocked -> MaterialTheme.colorScheme.error.copy(alpha = 0.6f)
            isActive && !entry.isLoopback -> MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
            else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
          },
      ),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.weight(1f),
        ) {
          Box(
            modifier =
              Modifier.size(8.dp)
                .clip(CircleShape)
                .background(
                  when {
                    isBlocked -> MaterialTheme.colorScheme.error
                    entry.isLoopback -> MaterialTheme.colorScheme.onSurfaceVariant
                    isActive -> MaterialTheme.colorScheme.tertiary
                    else -> MaterialTheme.colorScheme.outline
                  }
                ),
          )
          Text(
            text = if (entry.isLoopback) "Local Hub (${entry.deviceLabel})" else entry.deviceLabel,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          if (isBlocked) {
            Surface(
              shape = RoundedCornerShape(6.dp),
              color = MaterialTheme.colorScheme.error,
            ) {
              Text(
                text = "BLOCKED",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onError,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
              )
            }
          }
        }
        Text(
          text = formatRelativeSeen(entry.lastSeenMs, nowMs),
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = entry.ip,
          style = MaterialTheme.typography.bodySmall,
          fontFamily = FontFamily.Monospace,
          color = if (isBlocked) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
        )
        Text(
          text = "${entry.requestCount} req • ${DeviceStats.formatBytes(entry.bytesServed)}",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text(
          text = entry.lastPath,
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f),
        )
        if (!entry.isLoopback && onToggleBlock != null) {
          Spacer(modifier = Modifier.width(8.dp))
          OutlinedButton(
            onClick = onToggleBlock,
            modifier = Modifier.heightIn(min = 48.dp).testTag("hub_client_block_${entry.ip}"),
          ) {
            Text(
              text = stringResource(if (isBlocked) R.string.action_unblock_ip else R.string.action_block_ip),
              color = if (isBlocked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
            )
          }
        }
      }
    }
  }
}

private fun formatRelativeSeen(lastSeenMs: Long, nowMs: Long): String {
  val diffSec = ((nowMs - lastSeenMs) / 1000L).coerceAtLeast(0L)
  return when {
    diffSec < 10L -> "Just now"
    diffSec < 60L -> "${diffSec}s ago"
    diffSec < 3600L -> "${diffSec / 60L}m ago"
    else -> "${diffSec / 3600L}h ago"
  }
}

@Composable
fun HubFsiRulesDialog(
  rules: FsiScheduler.FsiRules,
  pauseReason: FsiScheduler.PauseReason,
  onSaveQuietHours: (enabled: Boolean, startH: Int, startM: Int, endH: Int, endM: Int) -> Unit,
  onSaveBatteryPause: (enabled: Boolean, thresholdPercent: Int) -> Unit,
  onSaveAlarmAndSnooze: ((alarmEnabled: Boolean, snoozeEnabled: Boolean) -> Unit)? = null,
  onDismiss: () -> Unit,
) {
  var alarmEnabled by remember(rules) { mutableStateOf(rules.intervalMinutes > FsiScheduler.INTERVAL_OFF) }
  var snoozeEnabled by remember(rules) { mutableStateOf(rules.snoozeEnabled) }
  var quietEnabled by remember(rules) { mutableStateOf(rules.quietHoursEnabled) }
  var startHour by remember(rules) { mutableIntStateOf(rules.quietStartHour) }
  var startMin by remember(rules) { mutableIntStateOf(rules.quietStartMinute) }
  var endHour by remember(rules) { mutableIntStateOf(rules.quietEndHour) }
  var endMin by remember(rules) { mutableIntStateOf(rules.quietEndMinute) }
  var batteryEnabled by remember(rules) { mutableStateOf(rules.batteryPauseEnabled) }
  var batteryThreshold by remember(rules) { mutableIntStateOf(rules.batteryPauseThresholdPercent) }

  val statusLabel =
    when (pauseReason) {
      FsiScheduler.PauseReason.NONE -> "Reminders Active"
      FsiScheduler.PauseReason.OFF -> "Reminders Off"
      FsiScheduler.PauseReason.QUIET_HOURS -> "Currently Paused: Quiet Hours"
      FsiScheduler.PauseReason.LOW_BATTERY -> "Currently Paused: Low Battery"
    }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    Surface(
      modifier =
        Modifier.fillMaxWidth(0.94f)
          .clip(RoundedCornerShape(22.dp))
          .testTag("hub_rules_dialog"),
      shape = RoundedCornerShape(22.dp),
      color = MaterialTheme.colorScheme.surface,
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
      Column(
        modifier =
          Modifier.fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "FSI Reminder Rules",
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
              text = statusLabel,
              style = MaterialTheme.typography.bodySmall,
              color =
                if (pauseReason == FsiScheduler.PauseReason.NONE) MaterialTheme.colorScheme.tertiary
                else MaterialTheme.colorScheme.secondary,
            )
          }
          IconButton(
            onClick = onDismiss,
            modifier = Modifier.testTag("hub_rules_close_button"),
          ) {
            Icon(
              imageVector = Icons.Outlined.Close,
              contentDescription = stringResource(R.string.cd_hub_close),
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }

        // Alarm & Snooze Master Controls
        if (onSaveAlarmAndSnooze != null) {
          Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier = Modifier.fillMaxWidth().padding(14.dp),
              verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = stringResource(R.string.label_fsi_alarm_enabled),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                  )
                  Text(
                    text = stringResource(R.string.desc_fsi_alarm_enabled),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
                Switch(
                  checked = alarmEnabled,
                  onCheckedChange = { alarmEnabled = it },
                  modifier = Modifier.testTag("hub_rules_alarm_switch"),
                )
              }
              HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
              Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = stringResource(R.string.label_fsi_snooze_enabled),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                  )
                  Text(
                    text = stringResource(R.string.desc_fsi_snooze_enabled),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
                Switch(
                  checked = snoozeEnabled,
                  onCheckedChange = { snoozeEnabled = it },
                  modifier = Modifier.testTag("hub_rules_snooze_switch"),
                )
              }
            }
          }
        }

        // Quiet Hours Card
        Surface(
          shape = RoundedCornerShape(14.dp),
          color = MaterialTheme.colorScheme.surfaceContainerHigh,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f),
              ) {
                Icon(
                  imageVector = Icons.Outlined.Nightlight,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.primary,
                )
                Column {
                  Text(
                    text = "Quiet Hours",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                  )
                  Text(
                    text = "Supports overnight windows (e.g. 22:00 – 07:00)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }
              Switch(
                checked = quietEnabled,
                onCheckedChange = { quietEnabled = it },
                modifier = Modifier.testTag("hub_rules_quiet_switch"),
              )
            }

            if (quietEnabled) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                TimeStepperBox(
                  label = "Start",
                  hour = startHour,
                  minute = startMin,
                  onAdjust = { deltaMin ->
                    val total = (startHour * 60 + startMin + deltaMin + 1440) % 1440
                    startHour = total / 60
                    startMin = total % 60
                  },
                  modifier = Modifier.weight(1f),
                  minusTag = "hub_rules_start_minus",
                  plusTag = "hub_rules_start_plus",
                )
                TimeStepperBox(
                  label = "End",
                  hour = endHour,
                  minute = endMin,
                  onAdjust = { deltaMin ->
                    val total = (endHour * 60 + endMin + deltaMin + 1440) % 1440
                    endHour = total / 60
                    endMin = total % 60
                  },
                  modifier = Modifier.weight(1f),
                  minusTag = "hub_rules_end_minus",
                  plusTag = "hub_rules_end_plus",
                )
              }
            }
          }
        }

        // Low-Battery Pause Card
        Surface(
          shape = RoundedCornerShape(14.dp),
          color = MaterialTheme.colorScheme.surfaceContainerHigh,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f),
              ) {
                Icon(
                  imageVector = Icons.Outlined.BatteryAlert,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.secondary,
                )
                Column {
                  Text(
                    text = "Low-Battery Pause",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                  )
                  Text(
                    text = "Pause wake-ups while unplugged below threshold",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }
              Switch(
                checked = batteryEnabled,
                onCheckedChange = { batteryEnabled = it },
                modifier = Modifier.testTag("hub_rules_battery_switch"),
              )
            }

            if (batteryEnabled) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                FsiScheduler.VALID_BATTERY_PAUSE_THRESHOLDS.forEach { pct ->
                  FilterChip(
                    selected = batteryThreshold == pct,
                    onClick = { batteryThreshold = pct },
                    label = { Text("$pct%") },
                    modifier =
                      Modifier.weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("hub_rules_battery_chip_$pct"),
                    colors =
                      FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.primary,
                      ),
                  )
                }
              }
            }
          }
        }

        Text(
          text = "Quiet hours and low-battery pause skip notifications without deleting your recurring schedule, so reminders resume automatically.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          OutlinedButton(
            onClick = onDismiss,
            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
            shape = RoundedCornerShape(12.dp),
          ) {
            Text("Cancel")
          }
          Button(
            onClick = {
              onSaveAlarmAndSnooze?.invoke(alarmEnabled, snoozeEnabled)
              onSaveQuietHours(quietEnabled, startHour, startMin, endHour, endMin)
              onSaveBatteryPause(batteryEnabled, batteryThreshold)
              onDismiss()
            },
            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("hub_rules_save_button"),
            shape = RoundedCornerShape(12.dp),
            colors =
              ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
              ),
          ) {
            Text("Save Rules", fontWeight = FontWeight.Bold)
          }
        }
      }
    }
  }
}

@Composable
private fun TimeStepperBox(
  label: String,
  hour: Int,
  minute: Int,
  onAdjust: (deltaMinutes: Int) -> Unit,
  modifier: Modifier = Modifier,
  minusTag: String,
  plusTag: String,
) {
  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(12.dp),
    color = MaterialTheme.colorScheme.surface,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(8.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Text(
        text = FsiScheduler.formatClockTime(hour, minute),
        style = MaterialTheme.typography.titleMedium,
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary,
      )
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        IconButton(
          onClick = { onAdjust(-30) },
          modifier = Modifier.testTag(minusTag),
        ) {
          Icon(
            imageVector = Icons.Outlined.Remove,
            contentDescription = "Decrease $label time by 30 minutes",
            tint = MaterialTheme.colorScheme.onSurface,
          )
        }
        IconButton(
          onClick = { onAdjust(30) },
          modifier = Modifier.testTag(plusTag),
        ) {
          Icon(
            imageVector = Icons.Outlined.Add,
            contentDescription = "Increase $label time by 30 minutes",
            tint = MaterialTheme.colorScheme.onSurface,
          )
        }
      }
    }
  }
}

@Composable
fun HubPinPromptDialog(
  actionLabel: String,
  errorMessage: String?,
  canUseBiometric: Boolean = false,
  onUseBiometric: () -> Unit = {},
  onVerify: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  var pinInput by remember { mutableStateOf("") }
  var revealPin by remember { mutableStateOf(false) }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    Surface(
      modifier =
        Modifier.fillMaxWidth(0.9f)
          .clip(RoundedCornerShape(22.dp))
          .testTag("hub_pin_dialog"),
      shape = RoundedCornerShape(22.dp),
      color = MaterialTheme.colorScheme.surface,
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
      Column(
        modifier = Modifier.fillMaxWidth().padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f),
          ) {
            Icon(
              imageVector = Icons.Outlined.Lock,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
            )
            Column {
              Text(
                text = "PIN Verification Required",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
              )
              Text(
                text = "Enter your PIN to continue: $actionLabel",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
          IconButton(
            onClick = onDismiss,
            modifier = Modifier.testTag("hub_pin_close_button"),
          ) {
            Icon(
              imageVector = Icons.Outlined.Close,
              contentDescription = stringResource(R.string.cd_hub_close),
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }

        OutlinedTextField(
          value = pinInput,
          onValueChange = { raw ->
            pinInput = raw.filter { it.isDigit() || it.isLetter() }.take(ServerPreferences.MAX_PIN_LEN)
          },
          label = { Text("PIN (${ServerPreferences.MIN_PIN_LEN}–${ServerPreferences.MAX_PIN_LEN} chars)") },
          singleLine = true,
          visualTransformation = if (revealPin) VisualTransformation.None else PasswordVisualTransformation(),
          keyboardOptions =
            KeyboardOptions(
              keyboardType = KeyboardType.NumberPassword,
              imeAction = ImeAction.Done,
            ),
          keyboardActions =
            KeyboardActions(
              onDone = {
                if (pinInput.isNotBlank()) {
                  onVerify(pinInput)
                }
              }
            ),
          trailingIcon = {
            IconButton(
              onClick = { revealPin = !revealPin },
              modifier = Modifier.testTag("hub_pin_visibility_toggle"),
            ) {
              Icon(
                imageVector = if (revealPin) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                contentDescription = if (revealPin) "Hide PIN" else "Show PIN",
              )
            }
          },
          isError = !errorMessage.isNullOrBlank(),
          modifier = Modifier.fillMaxWidth().testTag("hub_pin_input"),
        )

        if (!errorMessage.isNullOrBlank()) {
          Text(
            text = errorMessage,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.testTag("hub_pin_error_text"),
          )
        }

        if (canUseBiometric) {
          OutlinedButton(
            onClick = onUseBiometric,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("hub_pin_biometric_button"),
            shape = RoundedCornerShape(12.dp),
          ) {
            Icon(
              imageVector = Icons.Outlined.Fingerprint,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(stringResource(R.string.action_unlock_biometric))
          }
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          OutlinedButton(
            onClick = onDismiss,
            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("hub_pin_cancel_button"),
            shape = RoundedCornerShape(12.dp),
          ) {
            Text("Cancel")
          }
          Button(
            onClick = { onVerify(pinInput) },
            enabled = pinInput.isNotBlank(),
            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("hub_pin_submit_button"),
            shape = RoundedCornerShape(12.dp),
            colors =
              ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
              ),
          ) {
            Text("Verify PIN", fontWeight = FontWeight.Bold)
          }
        }
      }
    }
  }
}
