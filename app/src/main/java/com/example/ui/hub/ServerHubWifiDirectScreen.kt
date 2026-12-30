package com.example.ui.hub

import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.LinkOff
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.outlined.WifiOff
import androidx.compose.material.icons.outlined.WifiTethering
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.DeviceStats
import com.example.R
import com.example.ServerPreferences
import com.example.lanfilebox.hub.WifiDirectPeer
import com.example.lanfilebox.hub.WifiDirectProtocol
import com.example.lanfilebox.hub.WifiDirectShareManager
import com.example.lanfilebox.hub.WifiDirectTransferDirection
import com.example.lanfilebox.hub.WifiDirectTransferItem
import com.example.lanfilebox.hub.WifiDirectTransferStatus

@Composable
fun ServerHubWifiDirectScreen(
  onOpenReceivedFolder: (String) -> Unit,
  onBackToHub: () -> Unit,
) {
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current
  val prefs = remember(context) { ServerPreferences(context) }
  val state by WifiDirectShareManager.state.collectAsStateWithLifecycle()

  var notice by remember { mutableStateOf<String?>(null) }
  var showQrDialog by remember { mutableStateOf(false) }
  var showSharedPicker by remember { mutableStateOf(false) }

  BackHandler { onBackToHub() }

  val permissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
      WifiDirectShareManager.refreshRadioAndPermissionState(context)
      if (WifiDirectShareManager.hasRequiredPermissions(context)) {
        WifiDirectShareManager.startDiscovery(context)
      }
    }

  val filePickerLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
      if (uris.isNotEmpty()) {
        WifiDirectShareManager.queueUris(context, uris)
        notice = "Added ${uris.size} file(s) to Wi-Fi Direct queue."
      }
    }

  DisposableEffect(lifecycleOwner) {
    WifiDirectShareManager.start(context)
    val observer = LifecycleEventObserver { _, event ->
      if (event == Lifecycle.Event.ON_RESUME) {
        WifiDirectShareManager.refreshRadioAndPermissionState(context)
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
  }

  Surface(
    modifier = Modifier.fillMaxSize().testTag("hub_wifi_direct_screen"),
    color = MaterialTheme.colorScheme.background,
  ) {
    Box(
      modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
      contentAlignment = Alignment.TopCenter,
    ) {
      Column(
        modifier = Modifier.widthIn(max = 600.dp).fillMaxSize(),
      ) {
        // Top Header Bar
        Surface(
          color = MaterialTheme.colorScheme.surface,
          tonalElevation = 2.dp,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            IconButton(
              onClick = onBackToHub,
              modifier = Modifier.testTag("wifi_direct_back_button"),
            ) {
              Icon(
                imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                contentDescription = stringResource(R.string.cd_hub_back_to_hub),
              )
            }
            Column(modifier = Modifier.weight(1f).padding(horizontal = 4.dp)) {
              Text(
                text = stringResource(R.string.wifi_direct_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Text(
                text =
                  when {
                    state.connection.groupFormed && state.connection.isGroupOwner ->
                      "AP-less Group Owner • Port ${state.listenPort}"
                    state.connection.groupFormed ->
                      "Linked to ${state.connection.groupOwnerIp} • Port ${state.listenPort}"
                    state.isListenerRunning ->
                      "Ready • Listening on port ${state.listenPort}"
                    else -> stringResource(R.string.wifi_direct_subtitle)
                  },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
            IconButton(
              onClick = { WifiDirectShareManager.refreshRadioAndPermissionState(context) },
              modifier = Modifier.testTag("wifi_direct_refresh_button"),
            ) {
              Icon(
                imageVector = Icons.Outlined.Refresh,
                contentDescription = "Refresh Wi-Fi Direct status",
              )
            }
          }
        }

        LazyColumn(
          modifier = Modifier.fillMaxSize(),
          contentPadding = PaddingValues(16.dp),
          verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
          // 1. Runtime Permission Banner
          item {
            AnimatedVisibility(visible = !state.hasRequiredPermission) {
              Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.secondaryContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth().testTag("wifi_direct_permission_card"),
              ) {
                Column(
                  modifier = Modifier.padding(14.dp),
                  verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                  ) {
                    Icon(
                      imageVector = Icons.Outlined.Security,
                      contentDescription = null,
                      tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                    Text(
                      text = stringResource(R.string.wifi_direct_perm_title),
                      style = MaterialTheme.typography.titleSmall,
                      fontWeight = FontWeight.Bold,
                      color = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                  }
                  Text(
                    text =
                      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        stringResource(R.string.wifi_direct_perm_desc_api33)
                      } else {
                        stringResource(R.string.wifi_direct_perm_desc_legacy)
                      },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                  )
                  Button(
                    onClick = { permissionLauncher.launch(WifiDirectShareManager.requiredPermissions()) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("wifi_direct_grant_perm_btn"),
                    shape = RoundedCornerShape(12.dp),
                  ) {
                    Text(stringResource(R.string.wifi_direct_grant_permission))
                  }
                }
              }
            }
          }

          // 2. Wi-Fi Radio Off Warning
          item {
            AnimatedVisibility(visible = !state.wifiEnabled) {
              Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.errorContainer,
                modifier = Modifier.fillMaxWidth().testTag("wifi_direct_wifi_off_card"),
              ) {
                Column(
                  modifier = Modifier.padding(14.dp),
                  verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                  ) {
                    Icon(
                      imageVector = Icons.Outlined.WifiOff,
                      contentDescription = null,
                      tint = MaterialTheme.colorScheme.onErrorContainer,
                    )
                    Text(
                      text = stringResource(R.string.wifi_direct_wifi_off_title),
                      style = MaterialTheme.typography.titleSmall,
                      fontWeight = FontWeight.Bold,
                      color = MaterialTheme.colorScheme.onErrorContainer,
                    )
                  }
                  Text(
                    text = stringResource(R.string.wifi_direct_wifi_off_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                  )
                  OutlinedButton(
                    onClick = {
                      runCatching {
                        val action =
                          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) Settings.Panel.ACTION_WIFI
                          else Settings.ACTION_WIFI_SETTINGS
                        context.startActivity(Intent(action))
                      }
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    shape = RoundedCornerShape(12.dp),
                  ) {
                    Text(stringResource(R.string.wifi_direct_open_wifi))
                  }
                }
              }
            }
          }

          // 3. Notice / Error Strip
          val bannerText = state.lastError ?: notice ?: state.statusMessage.takeIf { it.isNotBlank() }
          if (bannerText != null) {
            item {
              val isErr = state.lastError != null
              Surface(
                shape = RoundedCornerShape(12.dp),
                color =
                  if (isErr) MaterialTheme.colorScheme.errorContainer
                  else MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth().testTag("wifi_direct_status_banner"),
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  Icon(
                    imageVector = if (isErr) Icons.Outlined.ErrorOutline else Icons.Outlined.WifiTethering,
                    contentDescription = null,
                    tint =
                      if (isErr) MaterialTheme.colorScheme.onErrorContainer
                      else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                  )
                  Text(
                    text = bannerText,
                    style = MaterialTheme.typography.bodySmall,
                    color =
                      if (isErr) MaterialTheme.colorScheme.onErrorContainer
                      else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                  )
                }
              }
            }
          }

          // 4. Connection & AP-less Group Hero Card
          item {
            val conn = state.connection
            Surface(
              shape = RoundedCornerShape(20.dp),
              color = MaterialTheme.colorScheme.surfaceContainer,
              border =
                BorderStroke(
                  1.dp,
                  if (conn.groupFormed) MaterialTheme.colorScheme.primary
                  else MaterialTheme.colorScheme.outlineVariant,
                ),
              modifier = Modifier.fillMaxWidth().testTag("wifi_direct_hero_card"),
            ) {
              Column(
                modifier =
                  Modifier.fillMaxWidth()
                    .background(
                      Brush.verticalGradient(
                        listOf(
                          MaterialTheme.colorScheme.primary.copy(alpha = if (conn.groupFormed) 0.14f else 0.06f),
                          MaterialTheme.colorScheme.surfaceContainer,
                        ),
                      ),
                    )
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                  Surface(
                    shape = CircleShape,
                    color =
                      if (conn.groupFormed) MaterialTheme.colorScheme.primaryContainer
                      else MaterialTheme.colorScheme.surfaceContainerHighest,
                    modifier = Modifier.size(44.dp),
                  ) {
                    Box(contentAlignment = Alignment.Center) {
                      Icon(
                        imageVector = Icons.Outlined.WifiTethering,
                        contentDescription = null,
                        tint =
                          if (conn.groupFormed) MaterialTheme.colorScheme.primary
                          else MaterialTheme.colorScheme.onSurfaceVariant,
                      )
                    }
                  }
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      text = state.localDeviceName.ifBlank { Build.MODEL ?: "Android Device" },
                      style = MaterialTheme.typography.titleSmall,
                      fontWeight = FontWeight.Bold,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                      text =
                        when {
                          conn.groupFormed && conn.isGroupOwner ->
                            "Group Owner (${conn.groupOwnerIp}) • ${conn.connectedClientCount} peer(s)"
                          conn.groupFormed ->
                            "Connected to ${conn.groupOwnerIp}"
                          else -> "No access point needed • Port ${state.listenPort}"
                        },
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                }

                if (conn.groupFormed && conn.networkName.isNotBlank()) {
                  Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                    modifier = Modifier.fillMaxWidth(),
                  ) {
                    Column(
                      modifier = Modifier.padding(10.dp),
                      verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                      Text(
                        text = "Direct Group: ${conn.networkName}",
                        style = MaterialTheme.typography.labelMedium,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.SemiBold,
                      )
                      if (conn.passphrase.isNotEmpty()) {
                        Text(
                          text = "Passphrase: ${conn.passphrase}",
                          style = MaterialTheme.typography.labelSmall,
                          fontFamily = FontFamily.Monospace,
                          color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                      }
                      if (conn.discoveredPeerIp.isNotBlank()) {
                        Text(
                          text = "Active Peer: ${conn.discoveredPeerName} (${conn.discoveredPeerIp})",
                          style = MaterialTheme.typography.labelSmall,
                          color = MaterialTheme.colorScheme.primary,
                          fontWeight = FontWeight.Medium,
                        )
                      }
                    }
                  }
                }

                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                  Button(
                    onClick = {
                      if (!state.hasRequiredPermission) {
                        permissionLauncher.launch(WifiDirectShareManager.requiredPermissions())
                      } else if (state.isDiscovering) {
                        WifiDirectShareManager.stopDiscovery()
                      } else {
                        WifiDirectShareManager.startDiscovery(context)
                      }
                    },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("wifi_direct_scan_button"),
                    shape = RoundedCornerShape(12.dp),
                  ) {
                    if (state.isDiscovering) {
                      CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                      )
                      Spacer(modifier = Modifier.width(6.dp))
                      Text(stringResource(R.string.wifi_direct_stop_scan))
                    } else {
                      Icon(
                        imageVector = Icons.Outlined.WifiTethering,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                      )
                      Spacer(modifier = Modifier.width(6.dp))
                      Text(stringResource(R.string.wifi_direct_scan_peers))
                    }
                  }

                  if (conn.groupFormed) {
                    OutlinedButton(
                      onClick = { WifiDirectShareManager.disconnectGroup(context) },
                      modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("wifi_direct_disconnect_btn"),
                      shape = RoundedCornerShape(12.dp),
                      colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    ) {
                      Icon(imageVector = Icons.Outlined.LinkOff, contentDescription = null, modifier = Modifier.size(18.dp))
                      Spacer(modifier = Modifier.width(6.dp))
                      Text(stringResource(R.string.wifi_direct_disconnect))
                    }
                  } else {
                    OutlinedButton(
                      onClick = {
                        if (!state.hasRequiredPermission) {
                          permissionLauncher.launch(WifiDirectShareManager.requiredPermissions())
                        } else {
                          WifiDirectShareManager.createAutonomousGroup(context)
                        }
                      },
                      modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("wifi_direct_create_group_btn"),
                      shape = RoundedCornerShape(12.dp),
                    ) {
                      Text(stringResource(R.string.wifi_direct_create_group))
                    }
                  }
                }

                if (conn.groupFormed && conn.isGroupOwner && conn.networkName.isNotBlank()) {
                  OutlinedButton(
                    onClick = { showQrDialog = true },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("wifi_direct_show_qr_btn"),
                    shape = RoundedCornerShape(12.dp),
                  ) {
                    Icon(imageVector = Icons.Outlined.QrCode2, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.wifi_direct_show_qr))
                  }
                }
              }
            }
          }

          // 5. Discovered Peers Section
          item {
            Surface(
              shape = RoundedCornerShape(18.dp),
              color = MaterialTheme.colorScheme.surfaceContainerLow,
              border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
              modifier = Modifier.fillMaxWidth().testTag("wifi_direct_peers_card"),
            ) {
              Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                  Text(
                    text = "NEARBY PEERS (${state.peers.size})",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                  )
                  if (state.isDiscovering) {
                    Text(
                      text = "Scanning…",
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.tertiary,
                    )
                  }
                }
                if (state.peers.isEmpty()) {
                  Text(
                    text = stringResource(R.string.wifi_direct_empty_peers),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                } else {
                  state.peers.forEach { peer ->
                    WifiDirectPeerRow(
                      peer = peer,
                      onConnect = { WifiDirectShareManager.connectToPeer(context, peer.deviceAddress) },
                      onDisconnect = { WifiDirectShareManager.disconnectGroup(context) },
                    )
                  }
                }
              }
            }
          }

          // 6. Send Queue & Pickers
          item {
            Surface(
              shape = RoundedCornerShape(18.dp),
              color = MaterialTheme.colorScheme.surfaceContainerLow,
              border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
              modifier = Modifier.fillMaxWidth().testTag("wifi_direct_queue_card"),
            ) {
              Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                  Text(
                    text = "SEND QUEUE (${state.stagedSendQueue.size})",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                  )
                  if (state.stagedSendQueue.isNotEmpty()) {
                    TextButton(
                      onClick = { WifiDirectShareManager.clearSendQueue() },
                      modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                      Text(stringResource(R.string.wifi_direct_clear_queue))
                    }
                  }
                }

                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                  OutlinedButton(
                    onClick = { filePickerLauncher.launch(arrayOf("*/*")) },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("wifi_direct_pick_files_btn"),
                    shape = RoundedCornerShape(12.dp),
                  ) {
                    Icon(imageVector = Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.wifi_direct_pick_files))
                  }
                  OutlinedButton(
                    onClick = { showSharedPicker = true },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("wifi_direct_pick_shared_btn"),
                    shape = RoundedCornerShape(12.dp),
                  ) {
                    Icon(imageVector = Icons.Outlined.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.wifi_direct_pick_shared))
                  }
                }

                if (state.stagedSendQueue.isEmpty()) {
                  Text(
                    text = stringResource(R.string.wifi_direct_empty_queue),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                } else {
                  state.stagedSendQueue.forEach { queued ->
                    Row(
                      modifier = Modifier.fillMaxWidth(),
                      verticalAlignment = Alignment.CenterVertically,
                    ) {
                      Column(modifier = Modifier.weight(1f)) {
                        Text(
                          text = queued.fileName,
                          style = MaterialTheme.typography.bodyMedium,
                          fontWeight = FontWeight.Medium,
                          maxLines = 1,
                          overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                          text =
                            if (queued.sizeBytes > 0L) DeviceStats.formatBytes(queued.sizeBytes)
                            else queued.mimeType,
                          style = MaterialTheme.typography.labelSmall,
                          color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                      }
                      IconButton(onClick = { WifiDirectShareManager.removeQueuedFile(queued.id) }) {
                        Icon(
                          imageVector = Icons.Outlined.DeleteOutline,
                          contentDescription = "Remove ${queued.fileName} from queue",
                        )
                      }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                  }

                  Button(
                    onClick = { WifiDirectShareManager.sendQueuedFiles(context) },
                    enabled = state.connection.groupFormed,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("wifi_direct_send_btn"),
                    shape = RoundedCornerShape(12.dp),
                  ) {
                    Icon(
                      imageVector = Icons.AutoMirrored.Outlined.Send,
                      contentDescription = null,
                      modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.wifi_direct_send_now), fontWeight = FontWeight.Bold)
                  }
                }

                if (state.connection.groupFormed && !state.connection.isGroupOwner) {
                  OutlinedButton(
                    onClick = { WifiDirectShareManager.pullOffersFromHost(context) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("wifi_direct_pull_offers_btn"),
                    shape = RoundedCornerShape(12.dp),
                  ) {
                    Icon(
                      imageVector = Icons.Outlined.CloudDownload,
                      contentDescription = null,
                      modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.wifi_direct_pull_from_host))
                  }
                }
              }
            }
          }

          // 7. Remote Group Owner Offered Files (if client connected)
          if (state.remoteHostOffers.isNotEmpty() && state.connection.groupFormed && !state.connection.isGroupOwner) {
            item {
              Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth().testTag("wifi_direct_offers_card"),
              ) {
                Column(
                  modifier = Modifier.padding(14.dp),
                  verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  Text(
                    text = "SHARED BY HOST (${state.remoteHostOffers.size})",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                  )
                  state.remoteHostOffers.forEach { offer ->
                    Row(
                      modifier = Modifier.fillMaxWidth(),
                      verticalAlignment = Alignment.CenterVertically,
                    ) {
                      Column(modifier = Modifier.weight(1f)) {
                        Text(
                          text = offer.fileName,
                          style = MaterialTheme.typography.bodyMedium,
                          maxLines = 1,
                          overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                          text = DeviceStats.formatBytes(offer.sizeBytes),
                          style = MaterialTheme.typography.labelSmall,
                          color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                      }
                      OutlinedButton(
                        onClick = { WifiDirectShareManager.pullOfferedFile(context, offer) },
                        modifier = Modifier.heightIn(min = 48.dp),
                      ) {
                        Icon(imageVector = Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Receive")
                      }
                    }
                  }
                }
              }
            }
          }

          // 8. Live & Completed Transfers
          item {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Text(
                text = "TRANSFERS (${state.transfers.size})",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              if (state.transfers.any {
                  it.status == WifiDirectTransferStatus.COMPLETED ||
                    it.status == WifiDirectTransferStatus.FAILED ||
                    it.status == WifiDirectTransferStatus.CANCELED
                }
              ) {
                TextButton(
                  onClick = { WifiDirectShareManager.clearCompletedTransfers() },
                  modifier = Modifier.heightIn(min = 48.dp),
                ) {
                  Text("Clear finished")
                }
              }
            }
          }

          if (state.transfers.isEmpty()) {
            item {
              Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
              ) {
                Text(
                  text = stringResource(R.string.wifi_direct_empty_transfers),
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  modifier = Modifier.padding(16.dp),
                )
              }
            }
          } else {
            items(state.transfers, key = { it.id }) { transfer ->
              WifiDirectTransferCard(
                item = transfer,
                onCancel = { WifiDirectShareManager.cancelTransfer(transfer.id) },
                onOpenFolder = { onOpenReceivedFolder("/Wi-Fi Direct") },
                onSaveToDownloads = {
                  val res = WifiDirectShareManager.saveReceivedToDownloads(context, transfer)
                  notice =
                    res.fold(
                      onSuccess = { path -> "Saved to $path" },
                      onFailure = { err -> err.localizedMessage ?: "Failed to save to Downloads." },
                    )
                },
              )
            }
          }
        }
      }
    }
  }

  if (showQrDialog) {
    WifiDirectQrDialog(
      ssid = state.connection.networkName,
      passphrase = state.connection.passphrase,
      groupOwnerIp = state.connection.groupOwnerIp,
      onDismiss = { showQrDialog = false },
    )
  }

  if (showSharedPicker) {
    WifiDirectSharedFilePickerDialog(
      rootDir = prefs.getRootDirectory(),
      onSelectFile = { file ->
        WifiDirectShareManager.queueLocalFile(file)
        showSharedPicker = false
        notice = "Queued '${file.name}' for Wi-Fi Direct."
      },
      onDismiss = { showSharedPicker = false },
    )
  }
}

@Composable
private fun WifiDirectPeerRow(
  peer: WifiDirectPeer,
  onConnect: () -> Unit,
  onDisconnect: () -> Unit,
) {
  val isConnected = peer.status == 0
  Surface(
    shape = RoundedCornerShape(12.dp),
    color = MaterialTheme.colorScheme.surface,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
    modifier = Modifier.fillMaxWidth().testTag("wifi_direct_peer_${peer.deviceAddress}"),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Icon(
        imageVector = Icons.Outlined.Devices,
        contentDescription = null,
        tint = if (isConnected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Spacer(modifier = Modifier.width(10.dp))
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = peer.deviceName,
          style = MaterialTheme.typography.bodyMedium,
          fontWeight = FontWeight.SemiBold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = "${peer.statusLabel} • ${peer.deviceAddress}",
          style = MaterialTheme.typography.labelSmall,
          color = if (isConnected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      Spacer(modifier = Modifier.width(8.dp))
      if (isConnected) {
        OutlinedButton(
          onClick = onDisconnect,
          modifier = Modifier.heightIn(min = 48.dp),
        ) {
          Text(stringResource(R.string.wifi_direct_disconnect))
        }
      } else {
        Button(
          onClick = onConnect,
          modifier = Modifier.heightIn(min = 48.dp),
        ) {
          Text("Connect")
        }
      }
    }
  }
}

@Composable
private fun WifiDirectTransferCard(
  item: WifiDirectTransferItem,
  onCancel: () -> Unit,
  onOpenFolder: () -> Unit,
  onSaveToDownloads: () -> Unit,
) {
  val isSend = item.direction == WifiDirectTransferDirection.SEND
  Surface(
    shape = RoundedCornerShape(16.dp),
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
    modifier = Modifier.fillMaxWidth().testTag("wifi_direct_transfer_${item.id}"),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Icon(
          imageVector = if (isSend) Icons.Outlined.ArrowUpward else Icons.Outlined.ArrowDownward,
          contentDescription = if (isSend) "Sending" else "Receiving",
          tint = if (isSend) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary,
        )
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = item.fileName,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            text =
              buildString {
                append(if (isSend) "To " else "From ")
                append(item.peerLabel)
                if (item.totalBytes > 0L) {
                  append(" • ")
                  append(DeviceStats.formatBytes(item.bytesTransferred))
                  append(" / ")
                  append(DeviceStats.formatBytes(item.totalBytes))
                }
                if (item.status == WifiDirectTransferStatus.TRANSFERRING && item.speedBytesPerSec > 0L) {
                  append(" • ")
                  append(WifiDirectProtocol.formatTransferSpeed(item.speedBytesPerSec))
                }
              },
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        if (item.status == WifiDirectTransferStatus.TRANSFERRING || item.status == WifiDirectTransferStatus.CONNECTING) {
          IconButton(onClick = onCancel) {
            Icon(imageVector = Icons.Outlined.Close, contentDescription = "Cancel transfer")
          }
        } else if (item.status == WifiDirectTransferStatus.COMPLETED) {
          Icon(
            imageVector = if (item.verifiedSha256) Icons.Outlined.VerifiedUser else Icons.Outlined.CheckCircle,
            contentDescription = if (item.verifiedSha256) "Verified SHA-256" else "Completed",
            tint = MaterialTheme.colorScheme.tertiary,
          )
        }
      }

      if (item.status == WifiDirectTransferStatus.TRANSFERRING || item.status == WifiDirectTransferStatus.CONNECTING) {
        LinearProgressIndicator(
          progress = { item.progressFraction },
          modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
        )
      }

      if (item.errorMessage.isNotBlank()) {
        Text(
          text = item.errorMessage,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.error,
        )
      }

      if (!isSend && item.status == WifiDirectTransferStatus.COMPLETED && item.savedFile != null) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          OutlinedButton(
            onClick = onOpenFolder,
            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
          ) {
            Icon(imageVector = Icons.Outlined.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(stringResource(R.string.wifi_direct_open_received))
          }
          OutlinedButton(
            onClick = onSaveToDownloads,
            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
          ) {
            Icon(imageVector = Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(stringResource(R.string.wifi_direct_save_downloads))
          }
        }
      }
    }
  }
}
