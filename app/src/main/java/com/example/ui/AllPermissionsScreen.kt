package com.example.ui

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.AccessibilityNew
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.BatterySaver
import androidx.compose.material.icons.outlined.Bluetooth
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Contacts
import androidx.compose.material.icons.outlined.DoNotDisturbOn
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Sms
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.FsiScheduler
import com.example.ServerPreferences
import com.example.lanfilebox.HostAccessibilityManager
import com.example.lanfilebox.HostDisplayManager
import com.example.lanfilebox.HostNotificationManager

private enum class PermissionFilter(val label: String) {
  ALL("All"),
  MISSING("Needs action"),
  GRANTED("Granted"),
}

private data class AppPermissionEntry(
  val id: String,
  val group: String,
  val title: String,
  val description: String,
  val icon: ImageVector,
  val granted: Boolean,
  val supported: Boolean = true,
  val actionLabel: String = if (granted) "Manage" else "Grant",
  val onAction: () -> Unit,
)

/**
 * Complete, centralized Permissions screen listing every permission LAN FileBox needs
 * (runtime, special access, background/FSI, phone/SMS, connectivity, and services) in one place.
 */
@Composable
fun AllPermissionsScreen(
  onBack: () -> Unit,
) {
  BackHandler(onBack = onBack)
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current
  var refreshTick by remember { mutableIntStateOf(0) }
  var filter by rememberSaveable { mutableStateOf(PermissionFilter.ALL) }

  DisposableEffect(lifecycleOwner) {
    val observer = LifecycleEventObserver { _, event ->
      if (event == Lifecycle.Event.ON_RESUME) refreshTick += 1
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
  }

  val runtimeLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestMultiplePermissions(),
  ) {
    refreshTick += 1
  }

  fun openAppDetails() {
    runCatching {
      context.startActivity(
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
      )
    }
  }

  fun launchRuntime(perms: Array<String>) {
    if (perms.isEmpty()) {
      openAppDetails()
      return
    }
    runCatching { runtimeLauncher.launch(perms) }.onFailure { openAppDetails() }
  }

  fun openStorageSettings() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
      runCatching {
        context.startActivity(
          Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:${context.packageName}"))
        )
      }.onFailure {
        runCatching { context.startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)) }
          .onFailure { openAppDetails() }
      }
    } else {
      val perms = if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.Q) {
        arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE)
      } else {
        arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
      }
      launchRuntime(perms)
    }
  }

  fun openNotificationSettings() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
      ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
    ) {
      launchRuntime(arrayOf(Manifest.permission.POST_NOTIFICATIONS))
    } else {
      runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
          context.startActivity(
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
          )
        } else {
          openAppDetails()
        }
      }.onFailure { openAppDetails() }
    }
  }

  @SuppressLint("BatteryLife")
  fun openBatteryOptimization() {
    val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
    val alreadyIgnoring = pm?.isIgnoringBatteryOptimizations(context.packageName) == true
    if (!alreadyIgnoring) {
      runCatching {
        context.startActivity(
          Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${context.packageName}"))
        )
      }.onFailure {
        runCatching { context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
          .onFailure { openAppDetails() }
      }
    } else {
      runCatching { context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
        .onFailure { openAppDetails() }
    }
  }

  val allEntries = remember(refreshTick) {
    buildCompletePermissionEntries(
      context = context,
      onOpenStorage = ::openStorageSettings,
      onOpenNotifications = ::openNotificationSettings,
      onOpenFullScreenIntent = { FsiScheduler.openFullScreenIntentSettings(context) },
      onOpenExactAlarm = { FsiScheduler.openExactAlarmSettings(context) },
      onOpenOverlay = { FsiScheduler.openOverlaySettings(context) },
      onOpenBattery = ::openBatteryOptimization,
      onRequestPhone = {
        launchRuntime(arrayOf(Manifest.permission.CALL_PHONE, Manifest.permission.READ_PHONE_STATE))
      },
      onRequestCallLog = { launchRuntime(arrayOf(Manifest.permission.READ_CALL_LOG)) },
      onRequestContacts = { launchRuntime(arrayOf(Manifest.permission.READ_CONTACTS)) },
      onRequestSms = { launchRuntime(arrayOf(Manifest.permission.READ_SMS, Manifest.permission.SEND_SMS)) },
      onRequestLocation = {
        launchRuntime(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
      },
      onRequestBluetooth = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
          launchRuntime(arrayOf(Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_SCAN))
        } else {
          openAppDetails()
        }
      },
      onRequestNearbyWifi = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
          launchRuntime(arrayOf(Manifest.permission.NEARBY_WIFI_DEVICES))
        } else {
          openAppDetails()
        }
      },
      onRequestCamera = { launchRuntime(arrayOf(Manifest.permission.CAMERA)) },
      onRequestMic = { launchRuntime(arrayOf(Manifest.permission.RECORD_AUDIO)) },
      onOpenWriteSettings = {
        runCatching {
          context.startActivity(
            Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${context.packageName}"))
          )
        }.onFailure { openAppDetails() }
      },
      onOpenDnd = {
        runCatching { context.startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)) }
          .onFailure { openAppDetails() }
      },
      onOpenNotificationListener = {
        runCatching { context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
          .onFailure { openAppDetails() }
      },
      onOpenAccessibility = {
        runCatching { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
          .onFailure { openAppDetails() }
      },
    )
  }

  val supportedEntries = remember(allEntries) { allEntries.filter { it.supported } }
  val grantedCount = remember(supportedEntries) { supportedEntries.count { it.granted } }
  val totalCount = supportedEntries.size.coerceAtLeast(1)
  val progressFraction = grantedCount.toFloat() / totalCount.toFloat()

  val filteredEntries = remember(allEntries, filter) {
    when (filter) {
      PermissionFilter.ALL -> allEntries
      PermissionFilter.MISSING -> allEntries.filter { it.supported && !it.granted }
      PermissionFilter.GRANTED -> allEntries.filter { it.supported && it.granted }
    }
  }
  val groupedEntries = remember(filteredEntries) { filteredEntries.groupBy { it.group } }

  Surface(
    color = MaterialTheme.colorScheme.background,
    modifier = Modifier
      .fillMaxSize()
      .testTag("all_permissions_screen"),
  ) {
    Column(
      modifier = Modifier
        .fillMaxSize()
        .statusBarsPadding()
        .navigationBarsPadding(),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      // Top bar
      Row(
        modifier = Modifier
          .widthIn(max = 900.dp)
          .fillMaxWidth()
          .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        IconButton(
          onClick = onBack,
          modifier = Modifier.testTag("all_permissions_back_btn"),
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
            contentDescription = "Back",
            tint = MaterialTheme.colorScheme.onBackground,
          )
        }
        Column(modifier = Modifier.weight(1f).padding(start = 4.dp)) {
          Text(
            text = "All Permissions",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
          )
          Text(
            text = "$grantedCount of $totalCount permissions enabled",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        IconButton(
          onClick = { refreshTick += 1 },
          modifier = Modifier.testTag("all_permissions_refresh_btn"),
        ) {
          Icon(
            imageVector = Icons.Outlined.Refresh,
            contentDescription = "Refresh permission status",
            tint = MaterialTheme.colorScheme.onBackground,
          )
        }
      }

      LazyColumn(
        modifier = Modifier
          .weight(1f)
          .widthIn(max = 900.dp)
          .fillMaxWidth()
          .testTag("all_permissions_list"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        // Overview progress summary card
        item {
          ElevatedCard(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.elevatedCardElevation(defaultElevation = 2.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier = Modifier.fillMaxWidth().padding(16.dp),
              verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                Box(
                  modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(
                      if (grantedCount == totalCount) Color(0x2622C55E)
                      else MaterialTheme.colorScheme.primaryContainer
                    ),
                  contentAlignment = Alignment.Center,
                ) {
                  Icon(
                    imageVector = if (grantedCount == totalCount) Icons.Outlined.CheckCircle else Icons.Outlined.Security,
                    contentDescription = null,
                    tint = if (grantedCount == totalCount) Color(0xFF16A34A) else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp),
                  )
                }
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = if (grantedCount == totalCount) "All permissions granted"
                    else "${totalCount - grantedCount} permission(s) need attention",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                  )
                  Text(
                    text = "Grant only what you want to use. Status updates automatically when you return from Settings.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }
              LinearProgressIndicator(
                progress = { progressFraction.coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth().height(8.dp).clip(CircleShape),
              )
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                PermissionFilter.entries.forEach { option ->
                  FilterChip(
                    selected = filter == option,
                    onClick = { filter = option },
                    label = { Text(option.label) },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("perm_filter_${option.name.lowercase()}"),
                  )
                }
              }
            }
          }
        }

        if (filteredEntries.isEmpty()) {
          item {
            Text(
              text = when (filter) {
                PermissionFilter.MISSING -> "Every supported permission is already granted."
                PermissionFilter.GRANTED -> "No permissions granted yet."
                PermissionFilter.ALL -> "No permissions found."
              },
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.padding(vertical = 24.dp, horizontal = 8.dp),
            )
          }
        } else {
          groupedEntries.forEach { (groupName, groupItems) ->
            item(key = "header_$groupName") {
              Text(
                text = groupName.uppercase(),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(top = 8.dp, start = 4.dp),
              )
            }
            items(groupItems, key = { it.id }) { entry ->
              PermissionEntryCard(entry = entry)
            }
          }
        }

        item {
          Spacer(modifier = Modifier.height(12.dp))
          OutlinedButton(
            onClick = ::openAppDetails,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("all_permissions_open_app_info"),
          ) {
            Text("Open Android App Info Page")
          }
          Spacer(modifier = Modifier.height(20.dp))
        }
      }
    }
  }
}

@Composable
private fun PermissionEntryCard(entry: AppPermissionEntry) {
  val statusColor = when {
    !entry.supported -> MaterialTheme.colorScheme.onSurfaceVariant
    entry.granted -> Color(0xFF16A34A)
    else -> MaterialTheme.colorScheme.error
  }
  val statusBg = when {
    !entry.supported -> MaterialTheme.colorScheme.surfaceVariant
    entry.granted -> Color(0x2016A34A)
    else -> MaterialTheme.colorScheme.errorContainer
  }
  val statusText = when {
    !entry.supported -> "Not required"
    entry.granted -> "Granted"
    else -> "Missing"
  }

  ElevatedCard(
    shape = RoundedCornerShape(18.dp),
    colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
    elevation = CardDefaults.elevatedCardElevation(defaultElevation = 1.5.dp),
    modifier = Modifier
      .fillMaxWidth()
      .testTag("all_perm_card_${entry.id}"),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 14.dp, vertical = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Box(
        modifier = Modifier
          .size(42.dp)
          .clip(RoundedCornerShape(12.dp))
          .background(statusBg),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = entry.icon,
          contentDescription = null,
          tint = statusColor,
          modifier = Modifier.size(22.dp),
        )
      }

      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Text(
            text = entry.title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
          )
          Surface(
            shape = CircleShape,
            color = statusBg,
            border = BorderStroke(0.5.dp, statusColor.copy(alpha = 0.35f)),
          ) {
            Text(
              text = statusText,
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.SemiBold,
              color = statusColor,
              modifier = Modifier.padding(horizontal = 7.dp, vertical = 1.dp),
            )
          }
        }
        Text(
          text = entry.description,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
      }

      if (entry.supported) {
        if (entry.granted) {
          OutlinedButton(
            onClick = entry.onAction,
            shape = RoundedCornerShape(12.dp),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
            modifier = Modifier.heightIn(min = 48.dp).testTag("all_perm_btn_${entry.id}"),
          ) {
            Text(entry.actionLabel, maxLines = 1)
          }
        } else {
          Button(
            onClick = entry.onAction,
            shape = RoundedCornerShape(12.dp),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
            modifier = Modifier.heightIn(min = 48.dp).testTag("all_perm_btn_${entry.id}"),
          ) {
            Text(entry.actionLabel, maxLines = 1)
          }
        }
      }
    }
  }
}

private fun hasPerm(context: Context, permission: String): Boolean =
  ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

private fun buildCompletePermissionEntries(
  context: Context,
  onOpenStorage: () -> Unit,
  onOpenNotifications: () -> Unit,
  onOpenFullScreenIntent: () -> Unit,
  onOpenExactAlarm: () -> Unit,
  onOpenOverlay: () -> Unit,
  onOpenBattery: () -> Unit,
  onRequestPhone: () -> Unit,
  onRequestCallLog: () -> Unit,
  onRequestContacts: () -> Unit,
  onRequestSms: () -> Unit,
  onRequestLocation: () -> Unit,
  onRequestBluetooth: () -> Unit,
  onRequestNearbyWifi: () -> Unit,
  onRequestCamera: () -> Unit,
  onRequestMic: () -> Unit,
  onOpenWriteSettings: () -> Unit,
  onOpenDnd: () -> Unit,
  onOpenNotificationListener: () -> Unit,
  onOpenAccessibility: () -> Unit,
): List<AppPermissionEntry> {
  val storageGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
    Environment.isExternalStorageManager() || ServerPreferences.hasSharedStorageWriteAccess(context)
  } else {
    hasPerm(context, Manifest.permission.READ_EXTERNAL_STORAGE) &&
      (Build.VERSION.SDK_INT > Build.VERSION_CODES.Q || hasPerm(context, Manifest.permission.WRITE_EXTERNAL_STORAGE))
  }
  val notifSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
  val notifGranted = !notifSupported || hasPerm(context, Manifest.permission.POST_NOTIFICATIONS)
  val fsiSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE
  val fsiGranted = FsiScheduler.canUseFullScreenIntent(context)
  val exactSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
  val exactGranted = FsiScheduler.canScheduleExactAlarms(context)
  val overlayGranted = Settings.canDrawOverlays(context)
  val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
  val batteryUnrestricted = pm?.isIgnoringBatteryOptimizations(context.packageName) == true
  val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
  val dndGranted = nm?.isNotificationPolicyAccessGranted == true
  val btSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
  val btGranted = !btSupported || (
    hasPerm(context, Manifest.permission.BLUETOOTH_CONNECT) &&
      hasPerm(context, Manifest.permission.BLUETOOTH_SCAN)
  )
  val nearbyWifiSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
  val nearbyWifiGranted = !nearbyWifiSupported || hasPerm(context, Manifest.permission.NEARBY_WIFI_DEVICES)

  return listOf(
    // Core Server & Background
    AppPermissionEntry(
      id = "storage",
      group = "Core Server & Always-On",
      title = "All Files Storage Access",
      description = "Browse, upload, download, edit, copy, and back up files across storage.",
      icon = Icons.Outlined.FolderOpen,
      granted = storageGranted,
      onAction = onOpenStorage,
    ),
    AppPermissionEntry(
      id = "notifications",
      group = "Core Server & Always-On",
      title = "Notifications",
      description = "Keep the server alive in the background and show transfer/WhatsApp alerts.",
      icon = Icons.Outlined.Notifications,
      granted = notifGranted,
      supported = notifSupported,
      onAction = onOpenNotifications,
    ),
    AppPermissionEntry(
      id = "full_screen_intent",
      group = "Core Server & Always-On",
      title = "Full-Screen Hub Alerts",
      description = "Open the full-screen Server Hub automatically on lock screen reminders.",
      icon = Icons.Outlined.Fullscreen,
      granted = fsiGranted,
      supported = fsiSupported,
      onAction = onOpenFullScreenIntent,
    ),
    AppPermissionEntry(
      id = "exact_alarm",
      group = "Core Server & Always-On",
      title = "Exact Alarms & Reminders",
      description = "Schedule reliable recurring Server Hub check-ins and timers.",
      icon = Icons.Outlined.Alarm,
      granted = exactGranted,
      supported = exactSupported,
      onAction = onOpenExactAlarm,
    ),
    AppPermissionEntry(
      id = "overlay",
      group = "Core Server & Always-On",
      title = "Display Over Other Apps",
      description = "Show the floating Hub bubble and allow shake-to-launch from any app.",
      icon = Icons.Outlined.Layers,
      granted = overlayGranted,
      onAction = onOpenOverlay,
    ),
    AppPermissionEntry(
      id = "battery",
      group = "Core Server & Always-On",
      title = "Unrestricted Battery",
      description = "Prevent Android from stopping the HTTP server when the screen sleeps.",
      icon = Icons.Outlined.BatterySaver,
      granted = batteryUnrestricted,
      onAction = onOpenBattery,
    ),

    // Phone, SMS & Contacts
    AppPermissionEntry(
      id = "phone",
      group = "Phone, Messages & Contacts",
      title = "Phone & SIM State",
      description = "Place calls, switch Dual-SIM slots, and view active call status.",
      icon = Icons.Outlined.Call,
      granted = hasPerm(context, Manifest.permission.CALL_PHONE) &&
        hasPerm(context, Manifest.permission.READ_PHONE_STATE),
      onAction = onRequestPhone,
    ),
    AppPermissionEntry(
      id = "call_log",
      group = "Phone, Messages & Contacts",
      title = "Call History",
      description = "Display recent and today's calls inside Phone & Web UI.",
      icon = Icons.Outlined.History,
      granted = hasPerm(context, Manifest.permission.READ_CALL_LOG),
      onAction = onRequestCallLog,
    ),
    AppPermissionEntry(
      id = "contacts",
      group = "Phone, Messages & Contacts",
      title = "Contacts",
      description = "Search names and numbers when dialing or messaging.",
      icon = Icons.Outlined.Contacts,
      granted = hasPerm(context, Manifest.permission.READ_CONTACTS),
      onAction = onRequestContacts,
    ),
    AppPermissionEntry(
      id = "sms",
      group = "Phone, Messages & Contacts",
      title = "SMS Read & Send",
      description = "Read message threads and send SMS replies.",
      icon = Icons.Outlined.Sms,
      granted = hasPerm(context, Manifest.permission.READ_SMS) &&
        hasPerm(context, Manifest.permission.SEND_SMS),
      onAction = onRequestSms,
    ),

    // Connectivity & Location
    AppPermissionEntry(
      id = "location",
      group = "Connectivity & Location",
      title = "Location (GPS & Wi-Fi SSID)",
      description = "Detect trusted Wi-Fi names for auto-start and support Find My Device.",
      icon = Icons.Outlined.LocationOn,
      granted = hasPerm(context, Manifest.permission.ACCESS_FINE_LOCATION) ||
        hasPerm(context, Manifest.permission.ACCESS_COARSE_LOCATION),
      onAction = onRequestLocation,
    ),
    AppPermissionEntry(
      id = "bluetooth",
      group = "Connectivity & Location",
      title = "Bluetooth Nearby Devices",
      description = "Scan, pair, and manage Bluetooth audio devices remotely.",
      icon = Icons.Outlined.Bluetooth,
      granted = btGranted,
      supported = btSupported,
      onAction = onRequestBluetooth,
    ),
    AppPermissionEntry(
      id = "nearby_wifi",
      group = "Connectivity & Location",
      title = "Nearby Wi-Fi Devices",
      description = "Discover and transfer files directly over Wi-Fi Direct (P2P).",
      icon = Icons.Outlined.Wifi,
      granted = nearbyWifiGranted,
      supported = nearbyWifiSupported,
      onAction = onRequestNearbyWifi,
    ),

    // Hardware & Special System Access
    AppPermissionEntry(
      id = "camera",
      group = "Device Controls & Special Access",
      title = "Camera & Flashlight",
      description = "Toggle the torch and capture optional remote snapshots.",
      icon = Icons.Outlined.CameraAlt,
      granted = hasPerm(context, Manifest.permission.CAMERA),
      onAction = onRequestCamera,
    ),
    AppPermissionEntry(
      id = "microphone",
      group = "Device Controls & Special Access",
      title = "Microphone",
      description = "Support voice notes and audio input inside web apps and features.",
      icon = Icons.Outlined.Mic,
      granted = hasPerm(context, Manifest.permission.RECORD_AUDIO),
      onAction = onRequestMic,
    ),
    AppPermissionEntry(
      id = "write_settings",
      group = "Device Controls & Special Access",
      title = "Modify System Settings",
      description = "Adjust screen brightness, auto-rotate, and screen timeout from Hub.",
      icon = Icons.Outlined.Tune,
      granted = HostDisplayManager.canWriteSettings(context),
      onAction = onOpenWriteSettings,
    ),
    AppPermissionEntry(
      id = "dnd",
      group = "Device Controls & Special Access",
      title = "Do Not Disturb Access",
      description = "Toggle Silent / Vibrate / DND ringer modes from Quick Controls.",
      icon = Icons.Outlined.DoNotDisturbOn,
      granted = dndGranted,
      onAction = onOpenDnd,
    ),
    AppPermissionEntry(
      id = "notification_listener",
      group = "Device Controls & Special Access",
      title = "Notification Listener",
      description = "Mirror incoming alerts and reply inside Messages & Web UI.",
      icon = Icons.Outlined.NotificationsActive,
      granted = HostNotificationManager.isAccessGranted(context),
      onAction = onOpenNotificationListener,
    ),
    AppPermissionEntry(
      id = "accessibility",
      group = "Device Controls & Special Access",
      title = "Accessibility Service",
      description = "Enable remote lock screen, screenshots, and system navigation actions.",
      icon = Icons.Outlined.AccessibilityNew,
      granted = HostAccessibilityManager.isServiceEnabledInSettings(context),
      onAction = onOpenAccessibility,
    ),
  )
}

/**
 * Compact full-width summary card rendered inside Settings home and Security/System categories
 * to open the complete All Permissions screen in one tap with live granted counts.
 */
@Composable
fun AllPermissionsEntryCard(
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current
  var refreshTick by remember { mutableIntStateOf(0) }

  DisposableEffect(lifecycleOwner) {
    val observer = LifecycleEventObserver { _, event ->
      if (event == Lifecycle.Event.ON_RESUME) refreshTick += 1
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
  }

  val counts = remember(refreshTick) {
    val entries = buildCompletePermissionEntries(
      context = context,
      onOpenStorage = {},
      onOpenNotifications = {},
      onOpenFullScreenIntent = {},
      onOpenExactAlarm = {},
      onOpenOverlay = {},
      onOpenBattery = {},
      onRequestPhone = {},
      onRequestCallLog = {},
      onRequestContacts = {},
      onRequestSms = {},
      onRequestLocation = {},
      onRequestBluetooth = {},
      onRequestNearbyWifi = {},
      onRequestCamera = {},
      onRequestMic = {},
      onOpenWriteSettings = {},
      onOpenDnd = {},
      onOpenNotificationListener = {},
      onOpenAccessibility = {},
    ).filter { it.supported }
    entries.count { it.granted } to entries.size
  }
  val grantedCount = counts.first
  val totalCount = counts.second
  val allGranted = grantedCount == totalCount && totalCount > 0
  val progress = if (totalCount > 0) grantedCount.toFloat() / totalCount.toFloat() else 0f
  val accent = if (allGranted) Color(0xFF10B981) else MaterialTheme.colorScheme.primary

  ElevatedCard(
    onClick = onClick,
    shape = RoundedCornerShape(20.dp),
    colors = CardDefaults.elevatedCardColors(
      containerColor = MaterialTheme.colorScheme.surface,
    ),
    elevation = CardDefaults.elevatedCardElevation(defaultElevation = 2.dp),
    modifier = modifier
      .fillMaxWidth()
      .testTag("settings_all_permissions_card"),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Box(
          modifier = Modifier
            .size(44.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(accent.copy(alpha = 0.14f)),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = Icons.Outlined.AdminPanelSettings,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(24.dp),
          )
        }
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "All Permissions",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Text(
            text = if (allGranted) {
              "All $totalCount app permissions are ready"
            } else {
              "$grantedCount of $totalCount granted • Tap to review & allow"
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
          )
        }
        Surface(
          shape = CircleShape,
          color = accent.copy(alpha = 0.14f),
        ) {
          Text(
            text = "$grantedCount/$totalCount",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = accent,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
          )
        }
      }
      LinearProgressIndicator(
        progress = { progress },
        color = accent,
        trackColor = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier
          .fillMaxWidth()
          .height(6.dp)
          .clip(CircleShape),
      )
    }
  }
}

