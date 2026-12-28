package com.example.ui.hub

import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.net.wifi.WifiManager
import android.nfc.NfcAdapter
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.AirplanemodeActive
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.BatterySaver
import androidx.compose.material.icons.outlined.BatteryStd
import androidx.compose.material.icons.outlined.Bluetooth
import androidx.compose.material.icons.outlined.BluetoothDisabled
import androidx.compose.material.icons.outlined.BrightnessAuto
import androidx.compose.material.icons.outlined.BrightnessHigh
import androidx.compose.material.icons.outlined.Cast
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.DoNotDisturbOn
import androidx.compose.material.icons.outlined.FlashlightOff
import androidx.compose.material.icons.outlined.FlashlightOn
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Nfc
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.ScreenLockRotation
import androidx.compose.material.icons.outlined.ScreenRotation
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SignalCellularAlt
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.Vibration
import androidx.compose.material.icons.outlined.VpnKey
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material.icons.outlined.WifiOff
import androidx.compose.material.icons.outlined.WifiTethering
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.lanfilebox.HostBluetoothManager
import com.example.lanfilebox.HostDisplayManager
import com.example.lanfilebox.HostLocationManager
import com.example.lanfilebox.HostUtilitiesManager
import kotlinx.coroutines.delay

private data class SystemPanelSnapshot(
  val wifiEnabled: Boolean = false,
  val wifiConnected: Boolean = false,
  val mobileDataConnected: Boolean = false,
  val vpnActive: Boolean = false,
  val airplaneOn: Boolean = false,
  val locationOn: Boolean = false,
  val nfcSupported: Boolean = false,
  val nfcEnabled: Boolean = false,
  val dndActive: Boolean = false,
  val batterySaverOn: Boolean = false,
  val darkThemeOn: Boolean = false,
  val batteryPct: Int = -1,
)

/**
 * Full-screen mobile Quick Settings / Control Center panel inside Server Hub.
 * Provides live hardware controls (Torch, Auto-Rotate, Brightness, Volumes, DND, Ringer,
 * Screen Awake, Timeout, Vibrate) and compliant Android Settings Panel shortcuts for
 * OS-protected radios (Wi-Fi, Hotspot, Mobile Data, Bluetooth, Airplane, NFC, VPN, etc.).
 */
@Composable
fun ServerHubQuickControlsScreen(
  onBackToHub: () -> Unit,
) {
  val context = LocalContext.current
  BackHandler { onBackToHub() }

  val utilStatus by HostUtilitiesManager.statusState.collectAsStateWithLifecycle()
  val btStatus by HostBluetoothManager.statusState.collectAsStateWithLifecycle()

  var displayStatus by remember { mutableStateOf(HostDisplayManager.getStatus(context)) }
  var sysState by remember { mutableStateOf(readSystemPanelSnapshot(context)) }
  var statusToast by remember { mutableStateOf<String?>(null) }

  var brightnessSlider by remember { mutableIntStateOf(displayStatus.brightnessPercent) }
  var mediaVolSlider by remember { mutableIntStateOf(utilStatus.mediaVolumePercent) }
  var ringVolSlider by remember { mutableIntStateOf(utilStatus.ringVolumePercent) }
  var alarmVolSlider by remember { mutableIntStateOf(utilStatus.alarmVolumePercent) }

  fun refreshAll() {
    HostUtilitiesManager.refreshStatus(context)
    HostBluetoothManager.refreshStatus(context)
    val nextDisplay = HostDisplayManager.getStatus(context)
    displayStatus = nextDisplay
    brightnessSlider = nextDisplay.brightnessPercent
    sysState = readSystemPanelSnapshot(context)
  }

  LaunchedEffect(Unit) {
    HostUtilitiesManager.init(context)
    HostBluetoothManager.init(context)
    refreshAll()
  }

  LaunchedEffect(utilStatus.mediaVolumePercent, utilStatus.ringVolumePercent, utilStatus.alarmVolumePercent) {
    mediaVolSlider = utilStatus.mediaVolumePercent
    ringVolSlider = utilStatus.ringVolumePercent
    alarmVolSlider = utilStatus.alarmVolumePercent
  }

  LaunchedEffect(statusToast) {
    if (statusToast != null) {
      delay(2_800L)
      statusToast = null
    }
  }

  fun launchSettingsSafe(intent: Intent, fallback: Intent? = null, label: String) {
    runCatching {
      intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      context.startActivity(intent)
    }.onFailure {
      if (fallback != null) {
        runCatching {
          fallback.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
          context.startActivity(fallback)
        }.onFailure {
          statusToast = "Could not open $label settings."
        }
      } else {
        statusToast = "Could not open $label settings."
      }
    }
  }

  fun openInternetPanel() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      launchSettingsSafe(
        Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY),
        Intent(Settings.ACTION_WIFI_SETTINGS),
        "Internet",
      )
    } else {
      launchSettingsSafe(Intent(Settings.ACTION_WIFI_SETTINGS), label = "Wi-Fi")
    }
  }

  fun openHotspotSettings() {
    val tetherIntent =
      Intent().apply {
        component = ComponentName("com.android.settings", "com.android.settings.TetherSettings")
      }
    launchSettingsSafe(tetherIntent, Intent(Settings.ACTION_WIRELESS_SETTINGS), "Hotspot")
  }

  fun openWriteSettingsPermission() {
    val intent =
      Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS).apply {
        data = Uri.parse("package:${context.packageName}")
      }
    launchSettingsSafe(intent, Intent(Settings.ACTION_SETTINGS), "System Settings")
  }

  fun toggleDnd() {
    val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
    if (!nm.isNotificationPolicyAccessGranted) {
      launchSettingsSafe(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS), label = "Do Not Disturb")
      statusToast = "Grant Do Not Disturb access to toggle directly."
      return
    }
    val nextFilter =
      if (sysState.dndActive) NotificationManager.INTERRUPTION_FILTER_ALL
      else NotificationManager.INTERRUPTION_FILTER_PRIORITY
    runCatching { nm.setInterruptionFilter(nextFilter) }
    refreshAll()
    statusToast = if (nextFilter == NotificationManager.INTERRUPTION_FILTER_ALL) "Do Not Disturb OFF" else "Do Not Disturb ON"
  }

  fun cycleRingerMode() {
    val next =
      when (utilStatus.ringerMode) {
        "normal" -> "vibrate"
        "vibrate" -> "silent"
        else -> "normal"
      }
    val (code, _) = HostUtilitiesManager.setRingerMode(context, next)
    if (code == 403) {
      launchSettingsSafe(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS), label = "Sound")
      statusToast = "Grant Do Not Disturb access for Silent mode."
    } else {
      statusToast = "Ringer: ${next.replaceFirstChar { it.uppercase() }}"
    }
    refreshAll()
  }

  Surface(
    modifier = Modifier.fillMaxSize().testTag("hub_quick_controls_screen"),
    color = MaterialTheme.colorScheme.background,
  ) {
    Column(
      modifier =
        Modifier.fillMaxSize()
          .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
      // Top Bar
      Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 2.dp,
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 6.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          IconButton(
            onClick = onBackToHub,
            modifier = Modifier.testTag("hub_quick_controls_back"),
          ) {
            Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back to Server Hub")
          }
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = stringResource(R.string.quick_controls_title),
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.Bold,
            )
            Text(
              text =
                if (sysState.batteryPct >= 0) "Battery ${sysState.batteryPct}% • Notification Panel Controls"
                else "Mobile Notification Panel Controls",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          if (sysState.batteryPct >= 0) {
            Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
              Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
              ) {
                Icon(Icons.Outlined.BatteryStd, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                Text("${sysState.batteryPct}%", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
              }
            }
          }
          IconButton(
            onClick = { refreshAll() },
            modifier = Modifier.testTag("hub_quick_controls_refresh"),
          ) {
            Icon(Icons.Outlined.Refresh, contentDescription = "Refresh statuses")
          }
        }
      }

      AnimatedVisibility(visible = statusToast != null) {
        Surface(
          modifier = Modifier.fillMaxWidth(),
          color = MaterialTheme.colorScheme.primaryContainer,
        ) {
          Text(
            text = statusToast.orEmpty(),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
          )
        }
      }

      Box(
        modifier = Modifier.weight(1f).fillMaxWidth(),
        contentAlignment = Alignment.TopCenter,
      ) {
        Column(
          modifier =
            Modifier.widthIn(max = 680.dp)
              .fillMaxSize()
              .verticalScroll(rememberScrollState())
              .padding(horizontal = 14.dp, vertical = 14.dp),
          verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
          // Brightness card
          Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                  Icon(Icons.Outlined.BrightnessHigh, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                  Text("Brightness", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                  Text("$brightnessSlider%", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                FilterChip(
                  selected = displayStatus.autoBrightness,
                  onClick = {
                    val (code, _) = HostDisplayManager.setBrightness(context, percent = null, auto = !displayStatus.autoBrightness)
                    if (code == 403) {
                      openWriteSettingsPermission()
                      statusToast = "Allow Modify System Settings to adjust brightness."
                    } else {
                      refreshAll()
                    }
                  },
                  leadingIcon = { Icon(Icons.Outlined.BrightnessAuto, contentDescription = null, modifier = Modifier.size(16.dp)) },
                  label = { Text("Auto") },
                  modifier = Modifier.heightIn(min = 48.dp),
                )
              }
              Slider(
                value = brightnessSlider.toFloat(),
                valueRange = 0f..100f,
                onValueChange = { brightnessSlider = it.toInt() },
                onValueChangeFinished = {
                  val (code, _) = HostDisplayManager.setBrightness(context, percent = brightnessSlider, auto = false)
                  if (code == 403) {
                    openWriteSettingsPermission()
                    statusToast = "Allow Modify System Settings to change brightness."
                  } else {
                    refreshAll()
                  }
                },
                modifier = Modifier.fillMaxWidth().testTag("qc_brightness_slider"),
              )
            }
          }

          // Connectivity Tiles
          Text("CONNECTIVITY", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)

          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            QuickTilePill(
              modifier = Modifier.weight(1f).testTag("qc_tile_wifi"),
              icon = if (sysState.wifiEnabled || sysState.wifiConnected) Icons.Outlined.Wifi else Icons.Outlined.WifiOff,
              title = "Wi-Fi",
              subtitle = when {
                sysState.wifiConnected -> "Connected"
                sysState.wifiEnabled -> "On"
                else -> "Off • Tap"
              },
              active = sysState.wifiConnected || sysState.wifiEnabled,
              onClick = {
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
                  val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
                  @Suppress("DEPRECATION")
                  runCatching { wm?.setWifiEnabled(!sysState.wifiEnabled) }
                  refreshAll()
                } else {
                  openInternetPanel()
                }
              },
            )
            QuickTilePill(
              modifier = Modifier.weight(1f).testTag("qc_tile_hotspot"),
              icon = Icons.Outlined.WifiTethering,
              title = "Hotspot",
              subtitle = "Tethering panel",
              active = false,
              onClick = { openHotspotSettings() },
            )
          }

          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            QuickTilePill(
              modifier = Modifier.weight(1f).testTag("qc_tile_data"),
              icon = Icons.Outlined.SignalCellularAlt,
              title = "Mobile Data",
              subtitle = if (sysState.mobileDataConnected) "Active" else "Data panel",
              active = sysState.mobileDataConnected,
              onClick = { openInternetPanel() },
            )
            QuickTilePill(
              modifier = Modifier.weight(1f).testTag("qc_tile_bluetooth"),
              icon = if (btStatus.enabled) Icons.Outlined.Bluetooth else Icons.Outlined.BluetoothDisabled,
              title = "Bluetooth",
              subtitle = when {
                !btStatus.enabled -> "Off • Tap"
                btStatus.pairedDevices.count { it.connected } > 0 -> "${btStatus.pairedDevices.count { it.connected }} connected"
                else -> "On"
              },
              active = btStatus.enabled,
              onClick = {
                if (!btStatus.enabled) {
                  HostBluetoothManager.requestEnableBluetooth(context)
                }
                HostBluetoothManager.openBluetoothSettings(context)
                refreshAll()
              },
            )
          }

          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            QuickTilePill(
              modifier = Modifier.weight(1f).testTag("qc_tile_airplane"),
              icon = Icons.Outlined.AirplanemodeActive,
              title = "Airplane Mode",
              subtitle = if (sysState.airplaneOn) "On" else "Off",
              active = sysState.airplaneOn,
              onClick = { launchSettingsSafe(Intent(Settings.ACTION_AIRPLANE_MODE_SETTINGS), label = "Airplane Mode") },
            )
            QuickTilePill(
              modifier = Modifier.weight(1f).testTag("qc_tile_location"),
              icon = Icons.Outlined.LocationOn,
              title = "Location",
              subtitle = if (sysState.locationOn) "On" else "Off",
              active = sysState.locationOn,
              onClick = { launchSettingsSafe(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS), label = "Location") },
            )
          }

          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            QuickTilePill(
              modifier = Modifier.weight(1f).testTag("qc_tile_nfc"),
              icon = Icons.Outlined.Nfc,
              title = "NFC",
              subtitle = when {
                !sysState.nfcSupported -> "Unavailable"
                sysState.nfcEnabled -> "On"
                else -> "Off"
              },
              active = sysState.nfcEnabled,
              onClick = { launchSettingsSafe(Intent(Settings.ACTION_NFC_SETTINGS), label = "NFC") },
            )
            QuickTilePill(
              modifier = Modifier.weight(1f).testTag("qc_tile_vpn"),
              icon = Icons.Outlined.VpnKey,
              title = "VPN",
              subtitle = if (sysState.vpnActive) "Connected" else "Off",
              active = sysState.vpnActive,
              onClick = { launchSettingsSafe(Intent(Settings.ACTION_VPN_SETTINGS), label = "VPN") },
            )
          }

          // Device & Utility Tiles
          Text("DEVICE & UTILITIES", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)

          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            QuickTilePill(
              modifier = Modifier.weight(1f).testTag("qc_tile_torch"),
              icon = if (utilStatus.torchOn) Icons.Outlined.FlashlightOn else Icons.Outlined.FlashlightOff,
              title = "Flashlight",
              subtitle = when {
                !utilStatus.torchSupported -> "No flash"
                utilStatus.torchOn -> "On"
                else -> "Off"
              },
              active = utilStatus.torchOn,
              onClick = {
                HostUtilitiesManager.toggleTorch(context, desired = null)
                refreshAll()
              },
            )
            QuickTilePill(
              modifier = Modifier.weight(1f).testTag("qc_tile_autorotate"),
              icon = if (displayStatus.autoRotate) Icons.Outlined.ScreenRotation else Icons.Outlined.ScreenLockRotation,
              title = "Auto-Rotate",
              subtitle = if (displayStatus.autoRotate) "On" else "Portrait lock",
              active = displayStatus.autoRotate,
              onClick = {
                val (code, _) = HostDisplayManager.setAutoRotate(context, !displayStatus.autoRotate)
                if (code == 403) {
                  openWriteSettingsPermission()
                  statusToast = "Allow Modify System Settings to toggle rotation."
                } else {
                  refreshAll()
                }
              },
            )
          }

          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            QuickTilePill(
              modifier = Modifier.weight(1f).testTag("qc_tile_dnd"),
              icon = Icons.Outlined.DoNotDisturbOn,
              title = "Do Not Disturb",
              subtitle = if (sysState.dndActive) "Active" else "Off",
              active = sysState.dndActive,
              onClick = { toggleDnd() },
            )
            QuickTilePill(
              modifier = Modifier.weight(1f).testTag("qc_tile_ringer"),
              icon = when (utilStatus.ringerMode) {
                "vibrate" -> Icons.Outlined.Vibration
                "silent" -> Icons.Outlined.NotificationsOff
                else -> Icons.Outlined.NotificationsActive
              },
              title = "Sound Mode",
              subtitle = utilStatus.ringerMode.replaceFirstChar { it.uppercase() },
              active = utilStatus.ringerMode == "normal",
              onClick = { cycleRingerMode() },
            )
          }

          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            QuickTilePill(
              modifier = Modifier.weight(1f).testTag("qc_tile_keep_awake"),
              icon = Icons.Outlined.PhoneAndroid,
              title = "Keep Awake",
              subtitle = if (utilStatus.keepScreenAwake) "Screen stays on" else "Normal sleep",
              active = utilStatus.keepScreenAwake,
              onClick = {
                HostUtilitiesManager.setKeepScreenAwake(context, !utilStatus.keepScreenAwake)
                refreshAll()
              },
            )
            QuickTilePill(
              modifier = Modifier.weight(1f).testTag("qc_tile_battery_saver"),
              icon = Icons.Outlined.BatterySaver,
              title = "Battery Saver",
              subtitle = if (sysState.batterySaverOn) "On" else "Off",
              active = sysState.batterySaverOn,
              onClick = { launchSettingsSafe(Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS), label = "Battery Saver") },
            )
          }

          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            QuickTilePill(
              modifier = Modifier.weight(1f).testTag("qc_tile_dark_theme"),
              icon = Icons.Outlined.DarkMode,
              title = "Dark Theme",
              subtitle = if (sysState.darkThemeOn) "On" else "Light",
              active = sysState.darkThemeOn,
              onClick = { launchSettingsSafe(Intent(Settings.ACTION_DISPLAY_SETTINGS), label = "Display") },
            )
            QuickTilePill(
              modifier = Modifier.weight(1f).testTag("qc_tile_cast"),
              icon = Icons.Outlined.Cast,
              title = "Cast Screen",
              subtitle = "Wireless display",
              active = false,
              onClick = { launchSettingsSafe(Intent(Settings.ACTION_CAST_SETTINGS), Intent(Settings.ACTION_DISPLAY_SETTINGS), "Cast") },
            )
          }

          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            QuickTilePill(
              modifier = Modifier.weight(1f).testTag("qc_tile_sync"),
              icon = Icons.Outlined.Sync,
              title = "Sync",
              subtitle = "Accounts & sync",
              active = false,
              onClick = { launchSettingsSafe(Intent(Settings.ACTION_SYNC_SETTINGS), label = "Sync") },
            )
            QuickTilePill(
              modifier = Modifier.weight(1f).testTag("qc_tile_vibrate"),
              icon = Icons.Outlined.Vibration,
              title = "Vibrate Pulse",
              subtitle = "Test haptic / find",
              active = false,
              onClick = {
                HostUtilitiesManager.vibrate(context)
                statusToast = "Vibrate pulse sent."
              },
            )
          }

          // Volume Sliders
          Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
              Text("VOLUME", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
              VolumeSliderRow(
                icon = Icons.Outlined.MusicNote,
                label = "Media",
                percent = mediaVolSlider,
                onChange = { mediaVolSlider = it },
                onFinish = { HostUtilitiesManager.adjustStreamVolume(context, "media", percent = mediaVolSlider) },
              )
              VolumeSliderRow(
                icon = Icons.AutoMirrored.Outlined.VolumeUp,
                label = "Ringtone",
                percent = ringVolSlider,
                onChange = { ringVolSlider = it },
                onFinish = { HostUtilitiesManager.adjustStreamVolume(context, "ring", percent = ringVolSlider) },
              )
              VolumeSliderRow(
                icon = Icons.Outlined.Alarm,
                label = "Alarm",
                percent = alarmVolSlider,
                onChange = { alarmVolSlider = it },
                onFinish = { HostUtilitiesManager.adjustStreamVolume(context, "alarm", percent = alarmVolSlider) },
              )
            }
          }

          // Screen Timeout
          Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
              Text("SCREEN TIMEOUT", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
              Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                listOf(
                  15_000 to "15s",
                  30_000 to "30s",
                  60_000 to "1m",
                  120_000 to "2m",
                  300_000 to "5m",
                  600_000 to "10m",
                  1_800_000 to "30m",
                ).forEach { (ms, label) ->
                  FilterChip(
                    selected = displayStatus.screenTimeoutMs == ms,
                    onClick = {
                      val (code, _) = HostDisplayManager.setScreenTimeout(context, ms)
                      if (code == 403) {
                        openWriteSettingsPermission()
                        statusToast = "Allow Modify System Settings to change timeout."
                      } else {
                        statusToast = "Screen timeout set to $label."
                        refreshAll()
                      }
                    },
                    label = { Text(label) },
                    modifier = Modifier.heightIn(min = 48.dp),
                  )
                }
              }
            }
          }

          // Battery & Doze Resilience Card
          val powerMgr = remember(context) { context.getSystemService(Context.POWER_SERVICE) as? PowerManager }
          val ignoringDoze =
            remember(sysState.batterySaverOn, sysState.batteryPct) {
              runCatching { powerMgr?.isIgnoringBatteryOptimizations(context.packageName) == true }.getOrDefault(false)
            }
          val isDozeIdle =
            remember(sysState.batterySaverOn, sysState.batteryPct) {
              if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                runCatching { powerMgr?.isDeviceIdleMode == true }.getOrDefault(false)
              } else {
                false
              }
            }
          Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
            modifier = Modifier.fillMaxWidth().testTag("qc_battery_resilience_card"),
          ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Text(
                  text = stringResource(R.string.qc_battery_resilience).uppercase(),
                  style = MaterialTheme.typography.labelSmall,
                  fontWeight = FontWeight.Bold,
                  color = MaterialTheme.colorScheme.primary,
                )
                Surface(
                  shape = RoundedCornerShape(8.dp),
                  color =
                    if (ignoringDoze) MaterialTheme.colorScheme.tertiaryContainer
                    else MaterialTheme.colorScheme.errorContainer,
                ) {
                  Text(
                    text = stringResource(if (ignoringDoze) R.string.qc_unrestricted else R.string.qc_optimized),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color =
                      if (ignoringDoze) MaterialTheme.colorScheme.onTertiaryContainer
                      else MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                  )
                }
              }
              Text(
                text =
                  "Power Save: ${if (sysState.batterySaverOn) "ON" else "OFF"} • Doze Idle: ${if (isDozeIdle) "Active" else "Normal"}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              Text(
                text = "Adaptive polling and rolling 30m WakeLocks lower standby battery draw while keeping connections resilient.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              OutlinedButton(
                onClick = {
                  val optIntent =
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !ignoringDoze) {
                      Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                    } else {
                      Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                    }
                  launchSettingsSafe(optIntent, Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS), "Battery Optimization")
                },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("qc_battery_optimization_button"),
              ) {
                Icon(Icons.Outlined.BatteryStd, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.size(6.dp))
                Text(if (ignoringDoze) "Manage Battery Settings" else "Set Unrestricted Battery")
              }
            }
          }

          // System Settings Shortcuts
          Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            OutlinedButton(onClick = { launchSettingsSafe(Intent(Settings.ACTION_SOUND_SETTINGS), label = "Sound") }, modifier = Modifier.heightIn(min = 48.dp)) {
              Icon(Icons.AutoMirrored.Outlined.VolumeUp, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.size(6.dp))
              Text("Sound")
            }
            OutlinedButton(onClick = { launchSettingsSafe(Intent(Settings.ACTION_DISPLAY_SETTINGS), label = "Display") }, modifier = Modifier.heightIn(min = 48.dp)) {
              Icon(Icons.Outlined.BrightnessHigh, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.size(6.dp))
              Text("Display")
            }
            OutlinedButton(
              onClick = {
                val notifIntent =
                  if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                  } else {
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                      data = Uri.parse("package:${context.packageName}")
                    }
                  }
                launchSettingsSafe(notifIntent, Intent(Settings.ACTION_SETTINGS), "Notifications")
              },
              modifier = Modifier.heightIn(min = 48.dp),
            ) {
              Icon(Icons.Outlined.Notifications, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.size(6.dp))
              Text("Notifications")
            }
            OutlinedButton(onClick = { launchSettingsSafe(Intent(Settings.ACTION_APPLICATION_SETTINGS), label = "Apps") }, modifier = Modifier.heightIn(min = 48.dp)) {
              Icon(Icons.Outlined.Apps, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.size(6.dp))
              Text("Apps")
            }
            OutlinedButton(onClick = { launchSettingsSafe(Intent(Settings.ACTION_SETTINGS), label = "Settings") }, modifier = Modifier.heightIn(min = 48.dp)) {
              Icon(Icons.Outlined.Settings, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.size(6.dp))
              Text("All Settings")
            }
          }

          Spacer(modifier = Modifier.height(16.dp))
        }
      }
    }
  }
}

@Composable
private fun QuickTilePill(
  icon: ImageVector,
  title: String,
  subtitle: String,
  active: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val bg = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainer
  val fg = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
  val subFg = if (active) MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.82f) else MaterialTheme.colorScheme.onSurfaceVariant
  val iconBg = if (active) MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.22f) else MaterialTheme.colorScheme.surfaceContainerHighest

  Surface(
    modifier =
      modifier.heightIn(min = 68.dp)
        .clip(RoundedCornerShape(20.dp))
        .clickable(onClick = onClick),
    shape = RoundedCornerShape(20.dp),
    color = bg,
    border = if (active) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Surface(shape = CircleShape, color = iconBg, modifier = Modifier.size(38.dp)) {
        Box(contentAlignment = Alignment.Center) {
          Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(20.dp))
        }
      }
      Column(modifier = Modifier.weight(1f)) {
        Text(title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = fg, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(subtitle, style = MaterialTheme.typography.labelSmall, color = subFg, maxLines = 1, overflow = TextOverflow.Ellipsis)
      }
    }
  }
}

@Composable
private fun VolumeSliderRow(
  icon: ImageVector,
  label: String,
  percent: Int,
  onChange: (Int) -> Unit,
  onFinish: () -> Unit,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Icon(icon, contentDescription = label, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
    Text(label, style = MaterialTheme.typography.bodySmall, modifier = Modifier.widthIn(min = 58.dp))
    Slider(
      value = percent.toFloat(),
      valueRange = 0f..100f,
      onValueChange = { onChange(it.toInt()) },
      onValueChangeFinished = onFinish,
      modifier = Modifier.weight(1f),
    )
    Text("$percent%", style = MaterialTheme.typography.labelSmall, modifier = Modifier.widthIn(min = 34.dp))
  }
}

private fun readSystemPanelSnapshot(context: Context): SystemPanelSnapshot {
  val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
  val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
  val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
  val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
  val bm = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
  val nfc = runCatching { NfcAdapter.getDefaultAdapter(context) }.getOrNull()

  val activeNet = cm?.activeNetwork
  val caps = if (activeNet != null) cm.getNetworkCapabilities(activeNet) else null
  val wifiConnected = caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
  val mobileConnected = caps?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true
  val vpnActive = caps?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true
  val wifiEnabled = runCatching { wm?.isWifiEnabled == true }.getOrDefault(false)
  val airplaneOn =
    runCatching { Settings.Global.getInt(context.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0) == 1 }
      .getOrDefault(false)
  val dndActive =
    runCatching {
      nm != null && nm.currentInterruptionFilter != NotificationManager.INTERRUPTION_FILTER_ALL
    }.getOrDefault(false)
  val darkTheme =
    (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
  val batteryPct = runCatching { bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1 }.getOrDefault(-1)

  return SystemPanelSnapshot(
    wifiEnabled = wifiEnabled,
    wifiConnected = wifiConnected,
    mobileDataConnected = mobileConnected,
    vpnActive = vpnActive,
    airplaneOn = airplaneOn,
    locationOn = HostLocationManager.isLocationEnabled(context),
    nfcSupported = nfc != null,
    nfcEnabled = nfc?.isEnabled == true,
    dndActive = dndActive,
    batterySaverOn = pm?.isPowerSaveMode == true,
    darkThemeOn = darkTheme,
    batteryPct = batteryPct,
  )
}
