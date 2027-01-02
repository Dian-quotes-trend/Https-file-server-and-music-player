package com.example.ui.hub

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.BatterySaver
import androidx.compose.material.icons.outlined.Bluetooth
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Router
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.BuildConfig
import com.example.FsiScheduler
import com.example.HttpFileServerService
import com.example.R
import com.example.ServerPreferences
import com.example.ServerRuntimeBus
import com.example.ServerStatus
import com.example.lanfilebox.AppUpdateChecker
import com.example.lanfilebox.AppUpgradeManager
import com.example.lanfilebox.cloud.ProFeature
import com.example.lanfilebox.cloud.ProStatusSnapshot
import com.example.AppsLauncherPrefsBus
import com.example.lanfilebox.hub.AndroidSettingsCategory
import com.example.lanfilebox.hub.MobileAppItem
import com.example.ui.AboutReleaseCard
import com.example.ui.AccentColorSettingsCard
import com.example.ui.AllPermissionsEntryCard
import com.example.ui.AndroidStyleSettingsScreen
import com.example.ui.AppUpgradeHealthCard
import com.example.ui.AppsLauncherLayoutCard
import com.example.ui.AudioFeedbackSettingsCard
import com.example.ui.DeveloperContactCard
import com.example.ui.FloatingHubAndDialerCard
import com.example.ui.SettingsQuickLaunchCard

/**
 * Full in-FSI Settings app wrapping [AndroidStyleSettingsScreen] with all 9 settings
 * categories live-synced to [ServerPreferences], [FsiScheduler], [AppsLauncherPrefsBus],
 * and [AppUpgradeManager], plus a direct gateway to [AllPermissionsEntryCard].
 */
@Composable
fun ServerHubSettingsScreen(
  accentHex: String?,
  proStatus: ProStatusSnapshot,
  onOpenAccentPicker: () -> Unit,
  onOpenAllPermissions: () -> Unit,
  onOpenArrangeApps: () -> Unit,
  onOpenAppsLauncher: () -> Unit,
  onLaunchApp: (MobileAppItem) -> Unit,
  onOpenSignIn: () -> Unit,
  onOpenProUpgrade: (ProFeature?) -> Unit,
  onOpenDiagnostics: () -> Unit,
  onOpenMainConsole: () -> Unit,
  onClose: () -> Unit,
) {
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current
  val prefs = remember(context) { ServerPreferences(context) }
  val runtime by ServerRuntimeBus.state.collectAsStateWithLifecycle()
  val appsLauncherPrefs by AppsLauncherPrefsBus.state.collectAsStateWithLifecycle()
  val upgradeSnapshot by AppUpgradeManager.status.collectAsStateWithLifecycle()
  val updateCheckState by AppUpdateChecker.state.collectAsStateWithLifecycle()
  val updateDownloadState by AppUpdateChecker.downloadState.collectAsStateWithLifecycle()

  val isRunning = runtime.status == ServerStatus.RUNNING
  var refreshTick by remember { mutableIntStateOf(0) }

  // Live preference state mirrors
  var portInput by remember { mutableStateOf(prefs.getPort().toString()) }
  var httpsEnabled by remember { mutableStateOf(prefs.isHttpsEnabled()) }
  var httpsPortInput by remember { mutableStateOf(prefs.getHttpsPort().toString()) }
  var wildcardFallback by remember { mutableStateOf(prefs.isAllowWildcardBindFallbackEnabled()) }
  var trustedWifiAuto by remember { mutableStateOf(prefs.isTrustedWifiAutoEnabled()) }
  var autoStopUntrusted by remember { mutableStateOf(prefs.isAutoStopOnUntrustedWifiEnabled()) }
  var startOnBoot by remember { mutableStateOf(prefs.isStartOnBootEnabled()) }
  var announceAddress by remember { mutableStateOf(prefs.isAnnounceServerAddressEnabled()) }
  var hubPrimaryLaunch by remember { mutableStateOf(prefs.isHubPrimaryLaunchEnabled()) }
  var keepCpuAwake by remember { mutableStateOf(prefs.isKeepCpuAwakeEnabled()) }
  var keepWifiHighPerf by remember { mutableStateOf(prefs.isKeepWifiHighPerfEnabled()) }
  var keepScreenAwake by remember { mutableStateOf(prefs.isKeepScreenAwakeEnabled()) }
  var shakeToOpen by remember { mutableStateOf(prefs.isShakeToOpenHubEnabled()) }
  var shakeSensitivity by remember { mutableIntStateOf(prefs.getShakeSensitivity()) }
  var wakeOnScreenOn by remember { mutableStateOf(prefs.isWakeHubOnScreenOnEnabled()) }
  var pinLockEnabled by remember { mutableStateOf(prefs.isPinLockEnabled()) }
  var pinConfigured by remember { mutableStateOf(prefs.isPinConfigured()) }
  var pinInput by remember { mutableStateOf("") }
  var biometricEnabled by remember { mutableStateOf(prefs.isBiometricUnlockEnabled()) }
  var guestPublicReadOnly by remember { mutableStateOf(prefs.isPublicGuestReadOnlyEnabled()) }
  var guestModeEnabled by remember { mutableStateOf(prefs.isGuestModeEnabled()) }
  var recycleBinEnabled by remember { mutableStateOf(prefs.isRecycleBinEnabled()) }
  var geminiEnabled by remember { mutableStateOf(prefs.isGeminiEnabled()) }
  var lowBatteryThreshold by remember { mutableIntStateOf(prefs.getLowBatteryThresholdPercent()) }

  fun syncFromPrefs() {
    prefs.syncAppsLauncherPrefsBus()
    portInput = prefs.getPort().toString()
    httpsEnabled = prefs.isHttpsEnabled()
    httpsPortInput = prefs.getHttpsPort().toString()
    wildcardFallback = prefs.isAllowWildcardBindFallbackEnabled()
    trustedWifiAuto = prefs.isTrustedWifiAutoEnabled()
    autoStopUntrusted = prefs.isAutoStopOnUntrustedWifiEnabled()
    startOnBoot = prefs.isStartOnBootEnabled()
    announceAddress = prefs.isAnnounceServerAddressEnabled()
    hubPrimaryLaunch = prefs.isHubPrimaryLaunchEnabled()
    keepCpuAwake = prefs.isKeepCpuAwakeEnabled()
    keepWifiHighPerf = prefs.isKeepWifiHighPerfEnabled()
    keepScreenAwake = prefs.isKeepScreenAwakeEnabled()
    shakeToOpen = prefs.isShakeToOpenHubEnabled()
    shakeSensitivity = prefs.getShakeSensitivity()
    wakeOnScreenOn = prefs.isWakeHubOnScreenOnEnabled()
    pinLockEnabled = prefs.isPinLockEnabled()
    pinConfigured = prefs.isPinConfigured()
    biometricEnabled = prefs.isBiometricUnlockEnabled()
    guestPublicReadOnly = prefs.isPublicGuestReadOnlyEnabled()
    guestModeEnabled = prefs.isGuestModeEnabled()
    recycleBinEnabled = prefs.isRecycleBinEnabled()
    geminiEnabled = prefs.isGeminiEnabled()
    lowBatteryThreshold = prefs.getLowBatteryThresholdPercent()
    refreshTick += 1
  }

  LaunchedEffect(Unit) {
    AppUpgradeManager.init(context)
    AppUpdateChecker.loadCachedState(context)
    syncFromPrefs()
  }

  DisposableEffect(lifecycleOwner) {
    val observer = LifecycleEventObserver { _, event ->
      if (event == Lifecycle.Event.ON_RESUME) {
        syncFromPrefs()
        AppUpdateChecker.refreshInstallPermissionIfPending(context)
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
  }

  fun showMessage(msg: String) {
    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
  }

  fun copyText(label: String, value: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText(label, value))
    showMessage("$label copied")
  }

  fun openExternalUrl(url: String, fallbackCopy: String) {
    runCatching {
      context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    }.onFailure {
      copyText("Link", fallbackCopy)
    }
  }

  fun restartServerIfRunning() {
    if (isRunning) {
      val intent = Intent(context, HttpFileServerService::class.java).apply {
        action = HttpFileServerService.ACTION_RESTART
      }
      runCatching { context.startService(intent) }
    }
  }

  AndroidStyleSettingsScreen(
    appVersionLabel = "v${BuildConfig.VERSION_NAME}",
    serverRunning = isRunning,
    onClose = onClose,
    headerContent = {
      item(key = "all_permissions_entry_top") {
        AllPermissionsEntryCard(
          onClick = onOpenAllPermissions,
        )
      }
    },
  ) { category ->
    when (category) {
      AndroidSettingsCategory.NETWORK_SERVER -> {
        item {
          SettingsSectionCard(
            title = "HTTP Server",
            subtitle = "Port, binding fallback & live restart controls",
            icon = Icons.Outlined.Router,
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              OutlinedTextField(
                value = portInput,
                onValueChange = { next -> portInput = next.filter { it.isDigit() }.take(5) },
                label = { Text("HTTP Port") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f),
              )
              Button(
                onClick = {
                  val parsed = portInput.toIntOrNull()
                  if (parsed != null && parsed in ServerPreferences.MIN_PORT..ServerPreferences.MAX_PORT) {
                    prefs.setPort(parsed)
                    restartServerIfRunning()
                    showMessage("Port updated to $parsed")
                  } else {
                    showMessage("Enter a port between ${ServerPreferences.MIN_PORT} and ${ServerPreferences.MAX_PORT}")
                  }
                },
                modifier = Modifier.heightIn(min = 48.dp),
              ) {
                Text("Apply")
              }
            }
            SettingsSwitchRow(
              title = "Allow wildcard bind fallback",
              subtitle = "Fall back to 0.0.0.0 if the selected interface is unavailable",
              checked = wildcardFallback,
              onCheckedChange = { enabled ->
                wildcardFallback = enabled
                prefs.setAllowWildcardBindFallbackEnabled(enabled)
              },
            )
            SettingsSwitchRow(
              title = "Enable HTTPS (TLS)",
              subtitle = "Encrypt LAN file transfers and Web UI traffic",
              checked = httpsEnabled,
              onCheckedChange = { enabled ->
                httpsEnabled = enabled
                prefs.setHttpsEnabled(enabled)
                restartServerIfRunning()
                showMessage(if (enabled) "HTTPS enabled" else "HTTPS disabled")
              },
            )
            if (httpsEnabled) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                OutlinedTextField(
                  value = httpsPortInput,
                  onValueChange = { next -> httpsPortInput = next.filter { it.isDigit() }.take(5) },
                  label = { Text("HTTPS Port") },
                  singleLine = true,
                  keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                  modifier = Modifier.weight(1f),
                )
                Button(
                  onClick = {
                    val parsed = httpsPortInput.toIntOrNull()
                    if (parsed != null && parsed in ServerPreferences.MIN_PORT..ServerPreferences.MAX_PORT) {
                      prefs.setHttpsPort(parsed)
                      restartServerIfRunning()
                      showMessage("HTTPS port updated to $parsed")
                    } else {
                      showMessage("Enter a valid port number")
                    }
                  },
                  modifier = Modifier.heightIn(min = 48.dp),
                ) {
                  Text("Apply")
                }
              }
            }
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Button(
                onClick = {
                  if (isRunning) {
                    ServerRuntimeBus.update { it.copy(stoppedByUser = true) }
                    HttpFileServerService.stopService(context)
                    showMessage("Stopping server…")
                  } else {
                    ServerRuntimeBus.update { it.copy(stoppedByUser = false) }
                    HttpFileServerService.startFromHub(context)
                    showMessage("Starting server…")
                  }
                },
                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
              ) {
                Text(if (isRunning) "Stop Server" else "Start Server")
              }
              OutlinedButton(
                onClick = {
                  restartServerIfRunning()
                  if (!isRunning) HttpFileServerService.startFromHub(context)
                  showMessage("Restarting server…")
                },
                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
              ) {
                Icon(Icons.Outlined.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.size(6.dp))
                Text("Restart")
              }
            }
          }
        }
        item {
          SettingsSectionCard(
            title = "Trusted Wi-Fi Automation",
            subtitle = "Auto-start or stop server when switching networks",
            icon = Icons.Outlined.Wifi,
          ) {
            SettingsSwitchRow(
              title = "Auto-start on trusted Wi-Fi",
              subtitle = "Launch the server automatically on saved networks",
              checked = trustedWifiAuto,
              onCheckedChange = { enabled ->
                trustedWifiAuto = enabled
                prefs.setTrustedWifiAutoEnabled(enabled)
              },
            )
            SettingsSwitchRow(
              title = "Auto-stop on untrusted Wi-Fi",
              subtitle = "Stop the server when leaving trusted networks",
              checked = autoStopUntrusted,
              onCheckedChange = { enabled ->
                autoStopUntrusted = enabled
                prefs.setAutoStopOnUntrustedWifiEnabled(enabled)
              },
            )
            Text(
              text = "Active folder: ${prefs.getRootDirectory().absolutePath}",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
      }

      AndroidSettingsCategory.CONNECTED_DEVICES -> {
        item {
          SettingsSectionCard(
            title = "Storage & Access",
            subtitle = "Active root directory and recycle bin settings",
            icon = Icons.Outlined.Storage,
          ) {
            Text(
              text = prefs.getRootDirectory().absolutePath,
              style = MaterialTheme.typography.bodyMedium,
              fontWeight = FontWeight.Medium,
            )
            SettingsSwitchRow(
              title = "Enable Recycle Bin",
              subtitle = "Move deleted files to Trash instead of deleting permanently",
              checked = recycleBinEnabled,
              onCheckedChange = { enabled ->
                recycleBinEnabled = enabled
                prefs.setRecycleBinEnabled(enabled)
              },
            )
            SettingsSwitchRow(
              title = "Public read-only guest access",
              subtitle = "Let LAN guests browse without signing in",
              checked = guestPublicReadOnly,
              onCheckedChange = { enabled ->
                guestPublicReadOnly = enabled
                prefs.setPublicGuestReadOnlyEnabled(enabled)
              },
            )
            SettingsSwitchRow(
              title = "Guest PIN mode",
              subtitle = "Allow separate read-only PIN sessions",
              checked = guestModeEnabled,
              onCheckedChange = { enabled ->
                if (enabled && !prefs.isGuestPinConfigured()) {
                  showMessage("Configure a Guest PIN in Main Console first")
                } else {
                  guestModeEnabled = enabled
                  prefs.setGuestModeEnabled(enabled)
                }
              },
            )
          }
        }
        item {
          SettingsSectionCard(
            title = "Bluetooth & Wireless",
            subtitle = "Quick shortcut to Android Bluetooth & Wi-Fi settings",
            icon = Icons.Outlined.Bluetooth,
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              OutlinedButton(
                onClick = {
                  runCatching { context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) }
                },
                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
              ) {
                Text("Bluetooth")
              }
              OutlinedButton(
                onClick = {
                  runCatching { context.startActivity(Intent(Settings.ACTION_WIFI_SETTINGS)) }
                },
                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
              ) {
                Text("Wi-Fi")
              }
            }
          }
        }
      }

      AndroidSettingsCategory.AUDIO_SOUND -> {
        item {
          AudioFeedbackSettingsCard(
            onShowMessage = ::showMessage,
          )
        }
      }

      AndroidSettingsCategory.DISPLAY_THEME -> {
        item {
          AppsLauncherLayoutCard(
            currentMode = appsLauncherPrefs.layoutMode,
            onSelectMode = { mode ->
              prefs.setAppsLayoutMode(mode)
              showMessage("Apps layout set to ${mode.shortLabel}")
            },
            onOpenArrangeMode = onOpenArrangeApps,
            onResetDefaults = {
              prefs.resetAppsLauncherLayout()
              showMessage(context.getString(R.string.apps_layout_reset_toast))
            },
          )
        }
        item {
          AccentColorSettingsCard(
            currentAccentHex = accentHex,
            onOpenPicker = onOpenAccentPicker,
            onQuickSelect = { hex ->
              prefs.setAccentColorHex(hex)
              showMessage("Accent color synced to Android app & Web UI")
            },
            onReset = {
              prefs.setAccentColorHex(null)
              showMessage("Accent reset to default")
            },
          )
        }
        item {
          FloatingHubAndDialerCard(
            onOpenOverlaySettings = { FsiScheduler.openOverlaySettings(context) },
            onOpenAccessibilitySettings = {
              runCatching { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
            },
            onShowMessage = ::showMessage,
          )
        }
      }

      AndroidSettingsCategory.APPS_SHORTCUTS -> {
        item {
          AppsLauncherLayoutCard(
            currentMode = appsLauncherPrefs.layoutMode,
            onSelectMode = { mode ->
              prefs.setAppsLayoutMode(mode)
              showMessage("Apps layout set to ${mode.shortLabel}")
            },
            onOpenArrangeMode = onOpenArrangeApps,
            onResetDefaults = {
              prefs.resetAppsLauncherLayout()
              showMessage(context.getString(R.string.apps_layout_reset_toast))
            },
          )
        }
        item {
          SettingsQuickLaunchCard(
            onOpenApp = onLaunchApp,
            onOpenLauncher = onOpenAppsLauncher,
          )
        }
        item {
          SettingsSectionCard(
            title = "AI Assistant",
            subtitle = "Toggle optional cloud Gemini assistant visibility",
            icon = Icons.Outlined.VerifiedUser,
          ) {
            SettingsSwitchRow(
              title = "Enable Gemini AI Assistant",
              subtitle = "Show AI chat & smart file helpers in Server Hub",
              checked = geminiEnabled,
              onCheckedChange = { enabled ->
                if (enabled && !proStatus.hasFeature(ProFeature.GEMINI_ASSISTANT)) {
                  onOpenProUpgrade(ProFeature.GEMINI_ASSISTANT)
                  showMessage("Gemini AI Assistant requires LAN FileBox Pro")
                } else {
                  geminiEnabled = enabled
                  prefs.setGeminiEnabled(enabled)
                  showMessage(
                    if (enabled) "Gemini AI Assistant enabled"
                    else "Gemini AI Assistant disabled (local mode)"
                  )
                }
              },
            )
          }
        }
      }

      AndroidSettingsCategory.SECURITY_PRIVACY -> {
        item {
          AllPermissionsEntryCard(onClick = onOpenAllPermissions)
        }
        item {
          SettingsSectionCard(
            title = "PIN Lock & Biometrics",
            subtitle = "Protect sensitive Hub actions and Web UI access",
            icon = Icons.Outlined.Lock,
          ) {
            SettingsSwitchRow(
              title = "Require PIN lock",
              subtitle = if (pinConfigured) "PIN is saved and ready" else "Set a 4–12 digit/char PIN below",
              checked = pinLockEnabled,
              onCheckedChange = { enabled ->
                if (enabled && !pinConfigured) {
                  showMessage("Save a 4–12 character PIN first")
                } else {
                  pinLockEnabled = enabled
                  prefs.setPinLockEnabled(enabled)
                  showMessage(if (enabled) "PIN lock enabled" else "PIN lock disabled")
                }
              },
            )
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              OutlinedTextField(
                value = pinInput,
                onValueChange = { pinInput = it.take(12) },
                label = { Text(if (pinConfigured) "New PIN" else "Set PIN (4–12)") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.weight(1f),
              )
              Button(
                onClick = {
                  if (prefs.setPinCode(pinInput)) {
                    pinInput = ""
                    pinConfigured = true
                    showMessage("PIN saved")
                  } else {
                    showMessage("PIN must be 4–12 characters")
                  }
                },
                modifier = Modifier.heightIn(min = 48.dp),
              ) {
                Text("Save")
              }
            }
            if (pinConfigured) {
              TextButton(
                onClick = {
                  prefs.clearPinCode()
                  pinConfigured = false
                  pinLockEnabled = false
                  showMessage("PIN cleared")
                },
                modifier = Modifier.heightIn(min = 48.dp),
              ) {
                Text("Clear Saved PIN")
              }
            }
            SettingsSwitchRow(
              title = "Biometric unlock",
              subtitle = "Allow fingerprint or face unlock inside Server Hub",
              checked = biometricEnabled,
              onCheckedChange = { enabled ->
                biometricEnabled = enabled
                prefs.setBiometricUnlockEnabled(enabled)
              },
            )
          }
        }
      }

      AndroidSettingsCategory.SYSTEM_POWER -> {
        item {
          AllPermissionsEntryCard(onClick = onOpenAllPermissions)
        }
        item {
          SettingsSectionCard(
            title = "Startup & Always-On Reliability",
            subtitle = "Keep the server running and launch Server Hub effortlessly",
            icon = Icons.Outlined.BatterySaver,
          ) {
            SettingsSwitchRow(
              title = "Start server on device boot",
              subtitle = "Automatically restore the HTTP server after reboot",
              checked = startOnBoot,
              onCheckedChange = { enabled ->
                startOnBoot = enabled
                prefs.setStartOnBootEnabled(enabled)
              },
            )
            SettingsSwitchRow(
              title = "Server Hub as primary launch screen",
              subtitle = "Open FSI directly when launching the app",
              checked = hubPrimaryLaunch,
              onCheckedChange = { enabled ->
                hubPrimaryLaunch = enabled
                prefs.setHubPrimaryLaunchEnabled(enabled)
              },
            )
            SettingsSwitchRow(
              title = "Announce server address",
              subtitle = "Show status & address alerts when server starts",
              checked = announceAddress,
              onCheckedChange = { enabled ->
                announceAddress = enabled
                prefs.setAnnounceServerAddressEnabled(enabled)
              },
            )
            SettingsSwitchRow(
              title = "Keep CPU awake (WakeLock)",
              subtitle = "Prevent sleep interruptions during transfers",
              checked = keepCpuAwake,
              onCheckedChange = { enabled ->
                keepCpuAwake = enabled
                prefs.setKeepCpuAwakeEnabled(enabled)
              },
            )
            SettingsSwitchRow(
              title = "Keep Wi-Fi high performance",
              subtitle = "Reduce Wi-Fi latency for browsing and media",
              checked = keepWifiHighPerf,
              onCheckedChange = { enabled ->
                keepWifiHighPerf = enabled
                prefs.setKeepWifiHighPerfEnabled(enabled)
              },
            )
            SettingsSwitchRow(
              title = "Keep screen awake while server runs",
              subtitle = "Helpful on dedicated LAN file server devices",
              checked = keepScreenAwake,
              onCheckedChange = { enabled ->
                keepScreenAwake = enabled
                prefs.setKeepScreenAwakeEnabled(enabled)
              },
            )
            HorizontalDivider()
            SettingsSwitchRow(
              title = "Shake to open Server Hub",
              subtitle = "Launch FSI from anywhere with a firm shake",
              checked = shakeToOpen,
              onCheckedChange = { enabled ->
                shakeToOpen = enabled
                prefs.setShakeToOpenHubEnabled(enabled)
              },
            )
            if (shakeToOpen) {
              Column {
                Text(
                  text = "Shake sensitivity: $shakeSensitivity%",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Slider(
                  value = shakeSensitivity.toFloat(),
                  onValueChange = { shakeSensitivity = it.toInt() },
                  onValueChangeFinished = { prefs.setShakeSensitivity(shakeSensitivity) },
                  valueRange = 10f..100f,
                )
              }
            }
            SettingsSwitchRow(
              title = "Wake Hub when screen turns on",
              subtitle = "Show Server Hub reminders after waking device",
              checked = wakeOnScreenOn,
              onCheckedChange = { enabled ->
                wakeOnScreenOn = enabled
                prefs.setWakeHubOnScreenOnEnabled(enabled)
              },
            )
            HorizontalDivider()
            Column {
              Text(
                text = if (lowBatteryThreshold == 0) {
                  "Low-battery safeguard: Off"
                } else {
                  "Low-battery safeguard: $lowBatteryThreshold%"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              Slider(
                value = lowBatteryThreshold.toFloat(),
                onValueChange = { lowBatteryThreshold = it.toInt() },
                onValueChangeFinished = { prefs.setLowBatteryThresholdPercent(lowBatteryThreshold) },
                valueRange = 0f..50f,
                steps = 9,
              )
            }
          }
        }
      }

      AndroidSettingsCategory.ACCOUNT_PRO -> {
        item {
          SettingsSectionCard(
            title = if (proStatus.isSignedIn) "Signed-in Account" else "Cloud Account",
            subtitle = proStatus.userEmail ?: "Sign in to sync your LAN FileBox Pro plan",
            icon = Icons.Outlined.AccountCircle,
          ) {
            Text(
              text = "Current plan: ${proStatus.planName}",
              style = MaterialTheme.typography.bodyMedium,
              fontWeight = FontWeight.SemiBold,
            )
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Button(
                onClick = onOpenSignIn,
                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
              ) {
                Text(if (proStatus.isSignedIn) "Manage Account" else "Sign In")
              }
              OutlinedButton(
                onClick = { onOpenProUpgrade(null) },
                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
              ) {
                Text(if (proStatus.isPro) "View Pro" else "Upgrade")
              }
            }
          }
        }
      }

      AndroidSettingsCategory.ABOUT_UPDATES -> {
        item {
          AppUpgradeHealthCard(
            snapshot = upgradeSnapshot,
            updateCheckState = updateCheckState,
            downloadState = updateDownloadState,
            onDownloadAvailableUpdate = { avail -> AppUpdateChecker.startOneTapUpdate(context, avail) },
            onCheckForUpdates = {
              AppUpdateChecker.checkNow(context, force = true)
              showMessage("Checking for updates…")
            },
            onOpenDetails = onOpenDiagnostics,
            onCopySha1 = { sha1 -> copyText("SHA-1 Fingerprint", sha1) },
          )
        }
        item {
          AboutReleaseCard()
        }
        item {
          DeveloperContactCard(
            onOpenUrl = ::openExternalUrl,
            onCopyText = ::copyText,
          )
        }
        item {
          OutlinedButton(
            onClick = onOpenMainConsole,
            modifier = Modifier
              .fillMaxWidth()
              .heightIn(min = 48.dp)
              .testTag("fsi_settings_open_main_console_btn"),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.size(8.dp))
            Text("Open Full Main Console")
          }
        }
      }
    }
    // Reference refreshTick to ensure recomposition after ON_RESUME
    if (refreshTick < 0) Unit
  }
}

@Composable
private fun SettingsSectionCard(
  title: String,
  subtitle: String,
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  content: @Composable () -> Unit,
) {
  OutlinedCard(
    shape = RoundedCornerShape(18.dp),
    colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
          modifier = Modifier.size(38.dp),
        ) {
          Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(8.dp),
          )
        }
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
          )
          Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
      content()
    }
  }
}

@Composable
private fun SettingsSwitchRow(
  title: String,
  subtitle: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .heightIn(min = 48.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = title,
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = FontWeight.Medium,
        color = MaterialTheme.colorScheme.onSurface,
      )
      Text(
        text = subtitle,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    Switch(
      checked = checked,
      onCheckedChange = onCheckedChange,
    )
  }
}
