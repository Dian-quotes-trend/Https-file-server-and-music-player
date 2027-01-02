package com.example

import android.Manifest
import android.app.Activity
import android.bluetooth.BluetoothAdapter
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.ContactsContract
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarDefaults
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.lanfilebox.DeveloperInfo
import com.example.lanfilebox.HostBluetoothManager
import com.example.lanfilebox.ResumableTransferManager
import com.example.lanfilebox.SafDriveManager
import com.example.lanfilebox.StorageVolumeInfo
import com.example.lanfilebox.StorageVolumeType
import com.example.lanfilebox.TelemetryAndReportManager
import com.example.lanfilebox.TrustedDeviceManager
import com.example.lanfilebox.whatsapp.WhatsAppViewModel
import com.example.ui.AboutReleaseCard
import com.example.ui.BackupRestoreCard
import com.example.ui.WhatsAppTabScreen
import com.example.ui.hub.HubClientsHistoryDialog
import com.example.ui.BootDiagnosticsCard
import com.example.ui.BrandFooter
import com.example.ui.BugReportDialog
import com.example.ui.CrashRecoveryBanner
import com.example.ui.DeveloperContactCard
import com.example.ui.DiagnosticsViewerDialog
import com.example.ui.FeatureSearchDialog
import com.example.ui.FirstRunWalkthroughScreen
import com.example.ui.FloatingHubAndDialerCard
import com.example.ui.GuestModeAndSharesCard
import com.example.ui.HostAudioPlayerCard
import com.example.ui.LogoDrawSplashOverlay
import com.example.ui.HostBluetoothCard
import com.example.ui.PaywallPromptSession
import com.example.ui.ProLockBadge
import com.example.ui.ProUpgradeDialog
import com.example.ui.ResumableTransfersCard
import com.example.ui.mouseBackForwardNavigation
import com.example.ui.mouseDragToScrollLazy
import com.example.ui.HostCapabilitiesStatusCard
import com.example.ui.HostContactsCard
import com.example.ui.HostPhoneDialerCard
import com.example.ui.HostRecentCallsCard
import com.example.ui.HostTodayCallsCard
import com.example.ui.HostUtilitiesCard
import com.example.ui.LanSecurityAndBatteryCard
import com.example.ui.LiveTransfersCard
import com.example.ui.OptionalGeminiAssistantCard
import com.example.ui.RemovableDriveAccessBanner
import com.example.ui.StorageDrivesStatusCard
import com.example.ui.OverviewHeroCard
import com.example.ui.PermissionsAndBatteryCard
import com.example.ui.PrivacyPermissionsCenterScreen
import com.example.ui.QuickActionsSection
import com.example.ui.ReliabilityTogglesCard
import com.example.ui.AudioFeedbackSettingsCard
import com.example.ui.RemoteHostAlertBanner
import com.example.ui.SegmentedSubTabBar
import com.example.ui.ServerConfigCard
import com.example.ui.ServicesStackSection
import com.example.ui.SettingsCloudAccountCard
import com.example.ui.SetupInstructionsCard
import com.example.ui.StorageAccessBanner
import com.example.ui.SubTabOption
import com.example.ui.TlsSettingsCard
import com.example.ui.TrustedWifiCard
import com.example.ui.UnifiedTransferDialog
import com.example.ui.UsageDiagnosticsConsentCard
import com.example.ui.VersionProductionPill
import com.example.ui.VitalsGridSection
import androidx.compose.foundation.BorderStroke
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.OutlinedCard
import com.example.lanfilebox.AccentColorBus
import com.example.lanfilebox.cloud.BillingConfigManager
import com.example.lanfilebox.cloud.ProEntitlementManager
import com.example.lanfilebox.cloud.ProFeature
import com.example.lanfilebox.cloud.ProStatusSnapshot
import com.example.ui.AccentColorPickerDialog
import com.example.ui.AccentColorSettingsCard
import com.example.ui.AdminConsoleDialog
import com.example.lanfilebox.AppUpdateCheckState
import com.example.lanfilebox.AppUpdateChecker
import com.example.lanfilebox.AppUpdateDownloadState
import com.example.lanfilebox.AppUpgradeManager
import com.example.ui.AppUpgradeBanner
import com.example.ui.AppUpgradeDetailsDialog
import com.example.ui.AppUpgradeHealthCard
import com.example.ui.AvailableAppUpdateBanner
import com.example.ui.TrialRetentionBanner
import com.example.ui.theme.LanFileBoxTheme
import com.example.lanfilebox.FeatureSpotlightCatalog
import com.example.lanfilebox.SpotlightDestination
import com.example.lanfilebox.hub.AndroidSettingsCategory
import com.example.lanfilebox.hub.MobileAppAction
import com.example.lanfilebox.hub.MobileAppItem
import com.example.lanfilebox.hub.MobileAppsCatalog
import com.example.ui.AllPermissionsEntryCard
import com.example.ui.AllPermissionsScreen
import com.example.ui.AndroidStyleSettingsScreen
import com.example.ui.AppsEntryCard
import com.example.ui.AppsLauncherLayoutCard
import com.example.ui.MobileAppsLauncherScreen
import com.example.ui.SettingsQuickLaunchCard
import java.io.File
import java.net.URLEncoder
import kotlinx.coroutines.launch

private enum class AppTab(
  val titleRes: Int,
  val labelRes: Int,
  val selectedIcon: ImageVector,
  val unselectedIcon: ImageVector,
  val testTag: String,
) {
  OVERVIEW(
    titleRes = R.string.nav_overview,
    labelRes = R.string.nav_overview,
    selectedIcon = Icons.Filled.Dashboard,
    unselectedIcon = Icons.Outlined.Dashboard,
    testTag = "nav_tab_overview",
  ),
  CONTROLS(
    titleRes = R.string.nav_controls,
    labelRes = R.string.nav_controls,
    selectedIcon = Icons.Filled.Tune,
    unselectedIcon = Icons.Outlined.Tune,
    testTag = "nav_tab_controls",
  ),
  PHONE_BT(
    titleRes = R.string.title_phone_bt,
    labelRes = R.string.nav_phone_bt,
    selectedIcon = Icons.Filled.Call,
    unselectedIcon = Icons.Outlined.Call,
    testTag = "nav_tab_phone_bt",
  ),
  WHATSAPP(
    titleRes = R.string.nav_whatsapp,
    labelRes = R.string.nav_whatsapp,
    selectedIcon = Icons.AutoMirrored.Filled.Chat,
    unselectedIcon = Icons.AutoMirrored.Outlined.Chat,
    testTag = "nav_tab_whatsapp",
  ),
  SETTINGS(
    titleRes = R.string.nav_settings,
    labelRes = R.string.nav_settings,
    selectedIcon = Icons.Filled.Settings,
    unselectedIcon = Icons.Outlined.Settings,
    testTag = "nav_tab_settings",
  ),
}

private enum class ControlsSubTab(val label: String, val testTag: String) {
  AUDIO("Audio", "controls_subtab_audio"),
  HARDWARE("Hardware", "controls_subtab_hardware"),
  STATUS("Readiness", "controls_subtab_status"),
}

private enum class PhoneSubTab(val label: String, val testTag: String) {
  DIALER("Dialer", "phone_subtab_dialer"),
  CALLS("Calls", "phone_subtab_calls"),
  CONTACTS("Contacts", "phone_subtab_contacts"),
  BLUETOOTH("Bluetooth", "phone_subtab_bt"),
}

private enum class SettingsSubTab(val label: String, val testTag: String) {
  SERVER("Server", "settings_subtab_server"),
  SECURITY("Security", "settings_subtab_security"),
  PERMISSIONS("Access", "settings_subtab_permissions"),
  ABOUT("About", "settings_subtab_about"),
}

class MainActivity : ComponentActivity() {

  private val viewModel: ServerViewModel by viewModels {
    ViewModelProvider.AndroidViewModelFactory(application)
  }
  private val waViewModel: WhatsAppViewModel by viewModels {
    ViewModelProvider.AndroidViewModelFactory(application)
  }

  private val requestedHubTabState = mutableStateOf<String?>(null)

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    TelemetryAndReportManager.installCrashHandler(applicationContext)
    // Configure Firebase App Check with launch intent before any UI or Firebase calls.
    configureAppCheck(this, intent)
    val handledExternalIntent = applyHubRouteIntent(intent)
    AccentColorBus.update(ServerPreferences(applicationContext).getAccentColorHex())
    enableEdgeToEdge()
    setContent {
      val accentHex by AccentColorBus.accentHex.collectAsStateWithLifecycle()
      LanFileBoxTheme(accentHex = accentHex) {
        LanFileBoxScreen(
          viewModel = viewModel,
          waViewModel = waViewModel,
          requestedTabKey = requestedHubTabState.value,
          onRequestedTabHandled = { requestedHubTabState.value = null },
        )
      }
    }
    val launchPrefs = ServerPreferences(applicationContext)
    if (
      savedInstanceState == null &&
        !handledExternalIntent &&
        intent?.getBooleanExtra(FsiScheduler.EXTRA_SKIP_HUB, false) != true &&
        !intent.hasExtra(FsiScheduler.EXTRA_OPEN_TAB) &&
        launchPrefs.isOnboardingCompleted() &&
        launchPrefs.isHubPrimaryLaunchEnabled()
    ) {
      FsiScheduler.onMainActivityOpened(this)
    }
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    applyHubRouteIntent(intent)
  }

  private fun applyHubRouteIntent(intent: Intent?): Boolean {
    if (intent == null) return false
    val command = com.example.lanfilebox.hub.AppIntentRouter.parse(intent)
    if (command != null) {
      intent.putExtra(com.example.lanfilebox.hub.AppIntentRouter.EXTRA_COMMAND_HANDLED, true)
      when (command) {
        is com.example.lanfilebox.hub.AppIntentCommand.SetServerRunning -> {
          if (command.running) {
            ServerRuntimeBus.update { it.copy(stoppedByUser = false) }
            HttpFileServerService.startService(this)
          } else {
            ServerRuntimeBus.update { it.copy(stoppedByUser = true) }
            HttpFileServerService.stopService(this)
          }
          requestedHubTabState.value = FsiScheduler.TAB_OVERVIEW
        }
        is com.example.lanfilebox.hub.AppIntentCommand.OpenMainTab -> {
          requestedHubTabState.value = command.tabKey
        }
        com.example.lanfilebox.hub.AppIntentCommand.OpenMusicPlayer -> {
          startActivity(Intent(this, MusicPlayerActivity::class.java))
        }
        is com.example.lanfilebox.hub.AppIntentCommand.OpenHubFeature -> {
          val hubIntent =
            Intent(this, ServerHubActivity::class.java).apply {
              flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
              putExtra(com.example.lanfilebox.hub.AppIntentRouter.EXTRA_HUB_FEATURE, command.featureKey)
              if (!command.browserUrl.isNullOrBlank()) {
                putExtra(com.example.lanfilebox.hub.AppIntentRouter.EXTRA_HUB_BROWSER_URL, command.browserUrl)
              }
            }
          startActivity(hubIntent)
        }
      }
      return true
    }

    val tab = intent.getStringExtra(FsiScheduler.EXTRA_OPEN_TAB)
    if (!tab.isNullOrBlank()) {
      requestedHubTabState.value = tab
      return true
    }
    return false
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LanFileBoxScreen(
  viewModel: ServerViewModel,
  waViewModel: WhatsAppViewModel? = null,
  requestedTabKey: String? = null,
  onRequestedTabHandled: () -> Unit = {},
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val ctx = LocalContext.current
  val fallbackVmStore = remember(waViewModel, ctx) {
    if (waViewModel == null) androidx.lifecycle.ViewModelStore() else null
  }
  val resolvedWaVm = waViewModel ?: remember(fallbackVmStore, ctx) {
    val app = ctx.applicationContext as android.app.Application
    androidx.lifecycle.ViewModelProvider(
      fallbackVmStore!!,
      androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.getInstance(app),
    )[WhatsAppViewModel::class.java]
  }
  androidx.compose.runtime.DisposableEffect(fallbackVmStore) {
    onDispose { fallbackVmStore?.clear() }
  }
  val waUiState by resolvedWaVm.uiState.collectAsStateWithLifecycle()
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current
  val snackbarHostState = remember { SnackbarHostState() }
  val scope = rememberCoroutineScope()
  var currentTab by rememberSaveable { mutableStateOf(AppTab.OVERVIEW) }
  var controlsSubTab by rememberSaveable { mutableStateOf(ControlsSubTab.AUDIO) }
  var phoneSubTab by rememberSaveable { mutableStateOf(PhoneSubTab.DIALER) }
  var settingsSubTab by rememberSaveable { mutableStateOf(SettingsSubTab.SERVER) }
  var pendingSafVolume by remember { mutableStateOf<StorageVolumeInfo?>(null) }
  var dismissedSafPromptIds by remember { mutableStateOf(setOf<String>()) }

  LaunchedEffect(requestedTabKey) {
    if (!requestedTabKey.isNullOrBlank()) {
      when (requestedTabKey) {
        FsiScheduler.TAB_CONTROLS_AUDIO -> {
          controlsSubTab = ControlsSubTab.AUDIO
          currentTab = AppTab.CONTROLS
        }
        FsiScheduler.TAB_WHATSAPP -> {
          currentTab = AppTab.WHATSAPP
        }
        FsiScheduler.TAB_SETTINGS_SERVER -> {
          settingsSubTab = SettingsSubTab.SERVER
          currentTab = AppTab.SETTINGS
        }
        else -> {
          currentTab = AppTab.OVERVIEW
        }
      }
      onRequestedTabHandled()
    }
  }

  val driveNeedingSaf =
    remember(uiState.storageVolumes) {
      uiState.storageVolumes.firstOrNull {
        it.type != StorageVolumeType.INTERNAL && !it.readable && !it.hasSafGrant
      }
    }
  val promptSafVolume =
    remember(driveNeedingSaf, dismissedSafPromptIds, uiState.showLaunchSplash, uiState.showWalkthrough) {
      if (uiState.showLaunchSplash || uiState.showWalkthrough) null
      else driveNeedingSaf?.takeIf { it.id !in dismissedSafPromptIds }
    }

  BackHandler(enabled = !uiState.showLaunchSplash && !uiState.showWalkthrough && currentTab != AppTab.OVERVIEW) {
    currentTab = AppTab.OVERVIEW
  }

  DisposableEffect(lifecycleOwner) {
    val observer = LifecycleEventObserver { _, event ->
      when (event) {
        Lifecycle.Event.ON_START -> viewModel.onAppOpened()
        Lifecycle.Event.ON_RESUME -> {
          viewModel.refreshEnvironment()
          viewModel.syncClipboardFromForeground()
          AppUpdateChecker.refreshInstallPermissionIfPending(context)
        }
        else -> Unit
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
  }

  val keepWindowScreenOn =
    (uiState.settings.keepScreenAwake || uiState.hostUtilities.keepScreenAwake) &&
      uiState.runtime.status == ServerStatus.RUNNING
  DisposableEffect(context, keepWindowScreenOn) {
    val activityWindow = (context as? Activity)?.window
    if (keepWindowScreenOn) {
      activityWindow?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    } else {
      activityWindow?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }
    onDispose {
      activityWindow?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }
  }

  val legacyStorageLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
      viewModel.refreshEnvironment()
    }

  fun showToastMessage(msg: String) {
    scope.launch { snackbarHostState.showSnackbar(msg) }
  }

  fun openNotificationSettings() {
    val intent =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
          putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        }
      } else {
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
          data = Uri.parse("package:${context.packageName}")
        }
      }
    runCatching { context.startActivity(intent) }.onFailure {
      showToastMessage("Open system Settings to allow notifications.")
    }
  }

  val notificationLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      viewModel.refreshEnvironment()
      if (!granted) {
        openNotificationSettings()
      }
    }

  val cameraLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      viewModel.refreshEnvironment()
      if (!granted) {
        showToastMessage("Camera permission can be enabled in App Settings for remote snapshots.")
      }
    }

  val phonePermissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
      viewModel.refreshEnvironment()
    }

  val directoryPermissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
      viewModel.refreshEnvironment()
    }

  val btPermissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
      viewModel.refreshEnvironment()
    }

  val btEnableLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
      viewModel.clearBluetoothEnablePrompt()
      viewModel.refreshEnvironment()
    }

  val pickContactLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
      val uri = result.data?.data
      if (result.resultCode == Activity.RESULT_OK && uri != null) {
        val (_, msg) = viewModel.importPickedContact(uri)
        showToastMessage(msg)
      }
    }

  val safDriveLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
      val treeUri = result.data?.data
      val targetVolume = pendingSafVolume
      pendingSafVolume = null
      if (result.resultCode == Activity.RESULT_OK && treeUri != null) {
        val rawFlags =
          result.data?.flags?.and(
            Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
          ) ?: 0
        val grantFlags =
          if (rawFlags != 0) rawFlags
          else Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        val grant = SafDriveManager.saveGrant(context, treeUri, targetVolume, grantFlags)
        viewModel.refreshStorageVolumes()
        if (grant != null) {
          showToastMessage(context.getString(R.string.saf_grant_success_format, grant.label))
        } else {
          showToastMessage(context.getString(R.string.saf_grant_failed))
        }
      }
    }

  fun openSafDrivePicker(volume: StorageVolumeInfo?) {
    pendingSafVolume = volume
    val intent = SafDriveManager.buildOpenTreeIntent(context, volume)
    runCatching { safDriveLauncher.launch(intent) }.onFailure {
      pendingSafVolume = null
      showToastMessage("No system Files picker found to grant folder access.")
    }
  }

  LaunchedEffect(Unit) {
    HostBluetoothManager.enablePromptEvents.collect {
      runCatching {
        btEnableLauncher.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
      }.onFailure {
        viewModel.openBluetoothSettings()
      }
    }
  }

  fun requestPhonePermissions() {
    phonePermissionLauncher.launch(
      arrayOf(
        Manifest.permission.CALL_PHONE,
        Manifest.permission.READ_PHONE_STATE,
        Manifest.permission.READ_CALL_LOG,
        Manifest.permission.READ_CONTACTS,
      )
    )
  }

  fun requestCallLogPermission() {
    directoryPermissionLauncher.launch(arrayOf(Manifest.permission.READ_CALL_LOG))
  }

  fun requestContactsPermission() {
    directoryPermissionLauncher.launch(arrayOf(Manifest.permission.READ_CONTACTS))
  }

  fun requestSmsPermissions() {
    directoryPermissionLauncher.launch(
      arrayOf(
        Manifest.permission.READ_SMS,
        Manifest.permission.SEND_SMS,
      )
    )
  }

  fun requestLocationPermissions() {
    directoryPermissionLauncher.launch(
      arrayOf(
        Manifest.permission.ACCESS_FINE_LOCATION,
        Manifest.permission.ACCESS_COARSE_LOCATION,
      )
    )
  }

  fun requestBtPermissions() {
    val perms =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        arrayOf(
          Manifest.permission.BLUETOOTH_CONNECT,
          Manifest.permission.BLUETOOTH_SCAN,
        )
      } else {
        arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
      }
    btPermissionLauncher.launch(perms)
  }

  fun pickPhoneContact() {
    val intent = Intent(Intent.ACTION_PICK, ContactsContract.CommonDataKinds.Phone.CONTENT_URI)
    runCatching { pickContactLauncher.launch(intent) }.onFailure {
      showToastMessage("No system Contacts picker found; add contacts manually.")
    }
  }

  fun requestCameraAccess() {
    if (uiState.cameraPermissionGranted) {
      showToastMessage("Camera Snapshot Access already granted.")
    } else {
      cameraLauncher.launch(Manifest.permission.CAMERA)
    }
  }

  fun requestStorageAccess() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
      val appIntent =
        Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION).apply {
          data = Uri.parse("package:${context.packageName}")
        }
      val fallbackIntent = Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)
      try {
        context.startActivity(appIntent)
      } catch (_: Exception) {
        runCatching { context.startActivity(fallbackIntent) }
      }
    } else {
      val perms =
        arrayOf(
          Manifest.permission.READ_EXTERNAL_STORAGE,
          Manifest.permission.WRITE_EXTERNAL_STORAGE,
        )
      legacyStorageLauncher.launch(perms)
    }
  }

  fun requestNotificationAccess() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      if (uiState.notificationPermissionGranted) {
        openNotificationSettings()
      } else {
        notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
      }
    } else {
      openNotificationSettings()
    }
  }

  fun openBatteryOptimizationSettings() {
    val intent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
    val fallbackIntent =
      Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
        data = Uri.parse("package:${context.packageName}")
      }
    runCatching { context.startActivity(intent) }.onFailure {
      runCatching { context.startActivity(fallbackIntent) }.onFailure {
        showToastMessage("Open system Battery settings to allow unrestricted background execution.")
      }
    }
  }

  fun openDndPolicySettings() {
    val intent = Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
    val fallbackIntent =
      Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
        data = Uri.parse("package:${context.packageName}")
      }
    runCatching { context.startActivity(intent) }.onFailure {
      runCatching { context.startActivity(fallbackIntent) }.onFailure {
        showToastMessage("Open system Do Not Disturb access settings for LAN FileBox.")
      }
    }
  }

  fun openNotificationListenerSettings() {
    val intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
    val fallbackIntent =
      Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
        data = Uri.parse("package:${context.packageName}")
      }
    runCatching { context.startActivity(intent) }.onFailure {
      runCatching { context.startActivity(fallbackIntent) }.onFailure {
        showToastMessage("Open system Notification Access settings to enable LAN FileBox Alerts Bridge.")
      }
    }
  }

  fun openWriteSettings() {
    val intent =
      Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS).apply {
        data = Uri.parse("package:${context.packageName}")
      }
    val fallbackIntent =
      Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
        data = Uri.parse("package:${context.packageName}")
      }
    runCatching { context.startActivity(intent) }.onFailure {
      runCatching { context.startActivity(fallbackIntent) }.onFailure {
        showToastMessage("Open system Settings to allow modifying display settings.")
      }
    }
  }

  fun openAccessibilitySettings() {
    val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
    val fallbackIntent =
      Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
        data = Uri.parse("package:${context.packageName}")
      }
    runCatching { context.startActivity(intent) }.onFailure {
      runCatching { context.startActivity(fallbackIntent) }.onFailure {
        showToastMessage("Open Android Accessibility settings to enable LAN FileBox Remote Navigation Bridge.")
      }
    }
  }

  fun copyUrl(url: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText("LAN FileBox URL", url))
    showToastMessage("Copied $url")
  }

  fun copyText(label: String, value: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText("LAN FileBox $label", value))
    showToastMessage("Copied $label: $value")
  }

  fun openExternalUrl(url: String, fallbackCopy: String) {
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
    runCatching { context.startActivity(intent) }.onFailure {
      copyText("Link", fallbackCopy)
    }
  }

  fun sendBugReportEmail(
    category: String,
    description: String,
    includeDeviceInfo: Boolean,
    includePendingCrash: Boolean,
  ) {
    val crash = if (includePendingCrash) uiState.telemetry.pendingCrashSummary else null
    val body =
      TelemetryAndReportManager.buildReadableReportText(
        context = context,
        category = category,
        description = description,
        includeDeviceInfo = includeDeviceInfo,
        crashTrace = crash,
      )
    val intent =
      Intent(Intent.ACTION_SENDTO).apply {
        data = Uri.parse(DeveloperInfo.EMAIL_URL)
        putExtra(Intent.EXTRA_SUBJECT, "LAN FileBox Bug Report - $category")
        putExtra(Intent.EXTRA_TEXT, body)
      }
    runCatching { context.startActivity(intent) }.onFailure {
      copyText("Bug Report", body)
    }
  }

  fun sendBugReportWhatsApp(
    category: String,
    description: String,
    includeDeviceInfo: Boolean,
    includePendingCrash: Boolean,
  ) {
    val crash = if (includePendingCrash) uiState.telemetry.pendingCrashSummary else null
    val body =
      TelemetryAndReportManager.buildReadableReportText(
        context = context,
        category = category,
        description = description,
        includeDeviceInfo = includeDeviceInfo,
        crashTrace = crash,
      )
    val encoded = runCatching { URLEncoder.encode(body, "UTF-8") }.getOrDefault("")
    val url = "${DeveloperInfo.WHATSAPP_URL}?text=$encoded"
    openExternalUrl(url, DeveloperInfo.WHATSAPP_DISPLAY)
  }

  fun openLocalBrowser(url: String) {
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
    runCatching { context.startActivity(intent) }.onFailure {
      showToastMessage("No web browser found to preview $url")
    }
  }

  var showPrivacyCenter by remember { mutableStateOf(false) }
  var showAllPermissions by rememberSaveable { mutableStateOf(false) }
  var showTrustedDevicesDialog by remember { mutableStateOf(false) }
  var showFeatureSearch by remember { mutableStateOf(false) }
  var showUnifiedTransfers by remember { mutableStateOf(false) }
  var showProUpgrade by remember { mutableStateOf(false) }
  var isIntroPaywall by remember { mutableStateOf(false) }
  var highlightedProFeature by remember { mutableStateOf<ProFeature?>(null) }
  var showAccentPicker by remember { mutableStateOf(false) }
  var showAdminConsole by remember { mutableStateOf(false) }
  var showDiagnosticsViewer by remember { mutableStateOf(false) }
  var showUpgradeDetails by remember { mutableStateOf(false) }
  var showMobileApps by rememberSaveable { mutableStateOf(false) }
  var startAppsInEditMode by rememberSaveable { mutableStateOf(false) }
  var showAndroidSettings by rememberSaveable { mutableStateOf(false) }
  val appsLauncherPrefs by AppsLauncherPrefsBus.state.collectAsStateWithLifecycle()
  val appPrefsStore = remember(context) { ServerPreferences(context) }
  LaunchedEffect(appPrefsStore) {
    appPrefsStore.syncAppsLauncherPrefsBus()
  }
  val orderedLauncherApps = remember(appsLauncherPrefs.orderedAppIds, appsLauncherPrefs.customApps) {
    MobileAppsCatalog.orderedAllApps(appsLauncherPrefs.orderedAppIds, appsLauncherPrefs.customApps)
  }
  val dockLauncherApps = remember(appsLauncherPrefs.dockAppIds, appsLauncherPrefs.customApps) {
    MobileAppsCatalog.resolvedDockApps(
      appsLauncherPrefs.dockAppIds,
      MobileAppsCatalog.combinedCatalog(appsLauncherPrefs.customApps),
    )
  }
  var pendingCheckTargetCode by remember { mutableStateOf<Int?>(null) }
  var pendingCheckTargetSha1 by remember { mutableStateOf<String?>(null) }
  val upgradeStatus by AppUpgradeManager.status.collectAsStateWithLifecycle()
  val updateCheckState by AppUpdateChecker.state.collectAsStateWithLifecycle()
  val updateDownloadState by AppUpdateChecker.downloadState.collectAsStateWithLifecycle()
  LaunchedEffect(Unit) {
    AppUpdateChecker.checkInBackgroundIfDue(context)
    AppUpdateChecker.refreshInstallPermissionIfPending(context)
  }
  var settingsFilterQuery by rememberSaveable { mutableStateOf("") }
  val accentHex by AccentColorBus.accentHex.collectAsStateWithLifecycle()
  val proStatusFlow = remember(context) { ProEntitlementManager.observeStatus(context) }
  val proStatus by proStatusFlow.collectAsStateWithLifecycle(initialValue = ProStatusSnapshot())
  val billingConfig by BillingConfigManager.config.collectAsStateWithLifecycle()
  val latestProStatus by rememberUpdatedState(proStatus)
  val prefsForPaywall = remember(context) { ServerPreferences(context) }
  var trialNudgeDismissVersion by remember { mutableIntStateOf(0) }
  val trialRetentionPrompt = remember(proStatus, trialNudgeDismissVersion) {
    val prompt = ProEntitlementManager.evaluateTrialRetentionPrompt(proStatus)
    if (prompt != null && !prefsForPaywall.isTrialNudgeDismissed(prompt.expiresAtMs, prompt.isExpiredStage)) {
      prompt
    } else {
      null
    }
  }
  val trustedDevices by TrustedDeviceManager.devices.collectAsStateWithLifecycle()
  val transferManager = remember(context) { ResumableTransferManager.getInstance(context) }
  val resumableQueue by transferManager.transfersState.collectAsStateWithLifecycle()
  LaunchedEffect(Unit) {
    BillingConfigManager.init(context)
    TrustedDeviceManager.init(context)
  }
  LaunchedEffect(uiState.showWalkthrough) {
    if (!uiState.showWalkthrough && !PaywallPromptSession.autoPromptAttempted) {
      PaywallPromptSession.autoPromptAttempted = true
      kotlinx.coroutines.delay(950L)
      val currentPro = latestProStatus
      if (!currentPro.isPro && !currentPro.isAdmin) {
        val firstTime = !prefsForPaywall.hasSeenIntroPaywall()
        if (prefsForPaywall.recordLaunchAndShouldShowPaywall(isPro = false)) {
          isIntroPaywall = firstTime
          highlightedProFeature = null
          showProUpgrade = true
        }
      }
    }
  }

  Box(
    modifier =
      Modifier.fillMaxSize().mouseBackForwardNavigation(
        onBack = {
          if (currentTab != AppTab.OVERVIEW) {
            currentTab = AppTab.OVERVIEW
          }
        }
      ),
  ) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
      val useRail = maxWidth >= 600.dp

      Scaffold(
      modifier = Modifier.fillMaxSize(),
      containerColor = MaterialTheme.colorScheme.background,
      contentWindowInsets = WindowInsets.safeDrawing,
      snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
      topBar = {
        TopAppBar(
          colors =
            TopAppBarDefaults.topAppBarColors(
              containerColor = MaterialTheme.colorScheme.background,
              titleContentColor = MaterialTheme.colorScheme.onBackground,
            ),
          title = {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Icon(
                imageVector = Icons.Outlined.Dns,
                contentDescription = stringResource(R.string.cd_server_icon),
                tint = MaterialTheme.colorScheme.primary,
              )
              Column {
                Text(
                  text = stringResource(currentTab.titleRes),
                  style = MaterialTheme.typography.headlineSmall,
                  fontWeight = FontWeight.Bold,
                  modifier = Modifier.testTag("top_bar_title"),
                )
                Text(
                  text = "${stringResource(R.string.app_name)} \u2022 ${stringResource(R.string.brand_credit)}",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
          },
          actions = {
            IconButton(
              onClick = { SignInActivity.launch(context) },
              modifier = Modifier.testTag("main_account_btn"),
            ) {
              Icon(
                imageVector =
                  if (proStatus.isSignedIn) Icons.Outlined.VerifiedUser
                  else Icons.Outlined.AccountCircle,
                contentDescription =
                  if (proStatus.isSignedIn) "Account & Plan" else "Sign in with Google",
                tint =
                  if (proStatus.isSignedIn) MaterialTheme.colorScheme.primary
                  else MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            IconButton(
              onClick = { showFeatureSearch = true },
              modifier = Modifier.testTag("main_feature_search_btn"),
            ) {
              Icon(
                imageVector = Icons.Outlined.Search,
                contentDescription = stringResource(R.string.action_feature_search),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            FilledTonalButton(
              onClick = {
                FsiScheduler.triggerHub(
                  context = context,
                  assumeForeground = true,
                  forceImmediate = true,
                )
              },
              contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
              modifier = Modifier.heightIn(min = 48.dp).padding(end = 6.dp).testTag("main_open_hub_button"),
            ) {
              Icon(
                imageVector = Icons.Outlined.Dashboard,
                contentDescription = stringResource(R.string.cd_open_server_hub),
                modifier = Modifier.size(18.dp),
              )
              Spacer(modifier = Modifier.width(6.dp))
              Text(stringResource(R.string.action_open_server_hub), maxLines = 1)
            }
            VersionProductionPill(modifier = Modifier.padding(end = 10.dp))
          },
        )
      },
      bottomBar = {
        if (!useRail) {
          NavigationBar(
            modifier = Modifier.testTag("bottom_nav_bar"),
            containerColor = MaterialTheme.colorScheme.surface,
            windowInsets = NavigationBarDefaults.windowInsets,
          ) {
            AppTab.entries.forEach { tab ->
              val selected = currentTab == tab
              val label = stringResource(tab.labelRes)
              NavigationBarItem(
                selected = selected,
                onClick = { currentTab = tab },
                icon = {
                  Icon(
                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                    contentDescription = label,
                  )
                },
                label = { Text(label) },
                modifier = Modifier.testTag(tab.testTag),
              )
            }
          }
        }
      },
    ) { innerPadding ->
      Row(
        modifier = Modifier.fillMaxSize().padding(innerPadding),
      ) {
        if (useRail) {
          NavigationRail(
            modifier = Modifier.fillMaxHeight().testTag("side_nav_rail"),
            containerColor = MaterialTheme.colorScheme.surface,
          ) {
            AppTab.entries.forEach { tab ->
              val selected = currentTab == tab
              val label = stringResource(tab.labelRes)
              NavigationRailItem(
                selected = selected,
                onClick = { currentTab = tab },
                icon = {
                  Icon(
                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                    contentDescription = label,
                  )
                },
                label = { Text(label) },
                modifier = Modifier.testTag(tab.testTag),
              )
            }
          }
        }

        Box(
          modifier = Modifier.weight(1f).fillMaxHeight(),
          contentAlignment = Alignment.TopCenter,
        ) {
          when (currentTab) {
            AppTab.OVERVIEW -> {
              val overviewListState = rememberLazyListState()
              LazyColumn(
                state = overviewListState,
                modifier =
                  Modifier.widthIn(max = 960.dp)
                    .fillMaxWidth()
                    .mouseDragToScrollLazy(overviewListState)
                    .testTag("overview_lazy_list"),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
              ) {
                (updateCheckState as? AppUpdateCheckState.UpdateAvailable)
                  ?.takeIf { !it.dismissed }
                  ?.let { available ->
                    item(key = "app_update_available_banner") {
                      AvailableAppUpdateBanner(
                        update = available.update,
                        downloadState = updateDownloadState,
                        onDownload = {
                          AppUpdateChecker.startOneTapUpdate(context, available.update)
                        },
                        onCancelDownload = { AppUpdateChecker.cancelDownload() },
                        onOpenInstallPermission = {
                          if (!AppUpdateChecker.openInstallUnknownAppsSettings(context)) {
                            showToastMessage("Open Android Settings -> Install unknown apps to allow installation.")
                          }
                        },
                        onInstallReadyApk = {
                          val dl = updateDownloadState
                          val path = when (dl) {
                            is AppUpdateDownloadState.ReadyToInstall -> dl.apkPath
                            is AppUpdateDownloadState.NeedsInstallPermission -> dl.apkPath
                            else -> null
                          }
                          if (path == null || !AppUpdateChecker.installDownloadedApk(context, java.io.File(path))) {
                            AppUpdateChecker.startOneTapUpdate(context, available.update)
                          }
                        },
                        onCheckDetails = {
                          pendingCheckTargetCode = available.update.versionCode
                          pendingCheckTargetSha1 = available.update.signingSha1
                          showUpgradeDetails = true
                        },
                        onDismiss = { AppUpdateChecker.dismissUpdate(context, available.update.tagName) },
                      )
                    }
                  }
                upgradeStatus.activeNotice?.let { upgradeNotice ->
                  item(key = "app_upgrade_banner") {
                    AppUpgradeBanner(
                      notice = upgradeNotice,
                      onViewDetails = {
                        pendingCheckTargetCode = null
                        pendingCheckTargetSha1 = null
                        showUpgradeDetails = true
                      },
                      onDismiss = { AppUpgradeManager.dismissNotice(context) },
                    )
                  }
                }
                if (trialRetentionPrompt != null) {
                  item(key = "trial_retention_banner") {
                    TrialRetentionBanner(
                      prompt = trialRetentionPrompt,
                      billingConfig = billingConfig,
                      onUpgradeNow = {
                        isIntroPaywall = false
                        highlightedProFeature = null
                        showProUpgrade = true
                      },
                      onDismiss = {
                        prefsForPaywall.dismissTrialNudge(
                          expiresAtMs = trialRetentionPrompt.expiresAtMs,
                          isExpiredStage = trialRetentionPrompt.isExpiredStage,
                        )
                        trialNudgeDismissVersion += 1
                      },
                    )
                  }
                }
                if (uiState.telemetry.hasPendingCrash) {
                  item {
                    CrashRecoveryBanner(
                      onReviewAndSend = { viewModel.openBugReport(includeCrash = true) },
                      onDismiss = { viewModel.dismissPendingCrash() },
                    )
                  }
                }
                if (!uiState.storagePermissionGranted) {
                  item {
                    StorageAccessBanner(onGrantAccess = ::requestStorageAccess)
                  }
                }
                if (driveNeedingSaf != null) {
                  item {
                    RemovableDriveAccessBanner(
                      volume = driveNeedingSaf,
                      onGrantAccess = { openSafDrivePicker(driveNeedingSaf) },
                    )
                  }
                }
                if (uiState.hostUtilities.activeAlertMessage.isNotBlank()) {
                  item {
                    RemoteHostAlertBanner(
                      title = uiState.hostUtilities.activeAlertTitle,
                      message = uiState.hostUtilities.activeAlertMessage,
                      time = uiState.hostUtilities.activeAlertTime,
                      onDismiss = { viewModel.dismissHostAlert() },
                    )
                  }
                }
                item {
                  OverviewHeroCard(
                    uiState = uiState,
                    onToggleServer = { viewModel.toggleServer() },
                    onRestartServer = { viewModel.restartServer() },
                    onCopyUrl = ::copyUrl,
                    onOpenLocalBrowser = ::openLocalBrowser,
                    onToggleQr = { viewModel.toggleQrCode() },
                  )
                }
                item {
                  AppsEntryCard(
                    onClick = { showMobileApps = true },
                  )
                }
                item {
                  AppsEntryCard(
                    onClick = { showMobileApps = true },
                  )
                }
                if (uiState.runtime.activeTransfers.isNotEmpty()) {
                  item {
                    LiveTransfersCard(transfers = uiState.runtime.activeTransfers)
                  }
                }
                if (resumableQueue.isNotEmpty()) {
                  item {
                    ResumableTransfersCard(
                      records = resumableQueue,
                      onPause = { transferManager.pauseTransfer(it) },
                      onResume = { transferManager.resumeTransfer(it) },
                      onRetry = { transferManager.retryTransfer(it) },
                      onCancel = { transferManager.cancelTransfer(it) },
                      onCleanupPartials = { transferManager.cleanupAbandonedPartials() },
                      onOpenTransferCenter = { showUnifiedTransfers = true },
                    )
                  }
                }
                item {
                  VitalsGridSection(
                    stats = uiState.deviceStats,
                    runtime = uiState.runtime,
                  )
                }
                item {
                  ServicesStackSection(
                    uiState = uiState,
                    onOpenControls = {
                      controlsSubTab = ControlsSubTab.AUDIO
                      currentTab = AppTab.CONTROLS
                    },
                    onOpenSettings = {
                      settingsSubTab = SettingsSubTab.SERVER
                      currentTab = AppTab.SETTINGS
                    },
                  )
                }
                item {
                  QuickActionsSection(
                    screenAwake = uiState.settings.keepScreenAwake,
                    isRunning = uiState.runtime.status == ServerStatus.RUNNING,
                    onToggleScreenAwake = { viewModel.setKeepScreenAwake(it) },
                    onOpenHardware = {
                      controlsSubTab = ControlsSubTab.HARDWARE
                      currentTab = AppTab.CONTROLS
                    },
                    onOpenAudio = {
                      controlsSubTab = ControlsSubTab.AUDIO
                      currentTab = AppTab.CONTROLS
                    },
                    onOpenLocalBrowser = {
                      openLocalBrowser(
                        if (uiState.runtime.status == ServerStatus.RUNNING) {
                          "${uiState.runtime.urlScheme}://127.0.0.1:${uiState.runtime.port}"
                        } else {
                          uiState.activeDisplayUrl
                        }
                      )
                    },
                    onOpenServerConfig = {
                      settingsSubTab = SettingsSubTab.SERVER
                      currentTab = AppTab.SETTINGS
                    },
                    onOpenPermissions = {
                      settingsSubTab = SettingsSubTab.PERMISSIONS
                      currentTab = AppTab.SETTINGS
                    },
                    onOpenSetupGuide = {
                      settingsSubTab = SettingsSubTab.ABOUT
                      currentTab = AppTab.SETTINGS
                    },
                  )
                }
                item {
                  BrandFooter()
                }
              }
            }

            AppTab.CONTROLS -> {
              Column(
                modifier = Modifier.widthIn(max = 960.dp).fillMaxSize().padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
              ) {
                SegmentedSubTabBar(
                  options = ControlsSubTab.entries.map { SubTabOption(it, it.label, it.testTag) },
                  selected = controlsSubTab,
                  onSelect = { controlsSubTab = it },
                )
                AnimatedContent(
                  targetState = controlsSubTab,
                  transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(140)) },
                  label = "controlsSubTabContent",
                  modifier = Modifier.weight(1f).fillMaxWidth(),
                ) { subTab ->
                  val controlsListState = rememberLazyListState()
                  LazyColumn(
                    state = controlsListState,
                    modifier =
                      Modifier.fillMaxSize()
                        .mouseDragToScrollLazy(controlsListState)
                        .testTag("controls_lazy_list"),
                    contentPadding = PaddingValues(bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                  ) {
                    if (uiState.hostUtilities.activeAlertMessage.isNotBlank()) {
                      item {
                        RemoteHostAlertBanner(
                          title = uiState.hostUtilities.activeAlertTitle,
                          message = uiState.hostUtilities.activeAlertMessage,
                          time = uiState.hostUtilities.activeAlertTime,
                          onDismiss = { viewModel.dismissHostAlert() },
                        )
                      }
                    }
                    when (subTab) {
                      ControlsSubTab.AUDIO -> {
                        item {
                          val musicAllowed = proStatus.hasFeature(ProFeature.MUSIC_PLAYER)
                          val promptMusicPro: () -> Unit = {
                            highlightedProFeature = ProFeature.MUSIC_PLAYER
                            showProUpgrade = true
                          }
                          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (!musicAllowed) {
                              Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                              ) {
                                Text(
                                  text = "Music Player requires Pro",
                                  style = MaterialTheme.typography.labelMedium,
                                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                TextButton(
                                  onClick = promptMusicPro,
                                  modifier = Modifier.heightIn(min = 48.dp).testTag("controls_music_upgrade_btn"),
                                ) {
                                  ProLockBadge(label = "PRO MUSIC")
                                }
                              }
                            }
                            HostAudioPlayerCard(
                              audio = uiState.hostAudio,
                              onPlayToggle = { if (musicAllowed) viewModel.playOrToggleAudio() else promptMusicPro() },
                              onPrev = { if (musicAllowed) viewModel.prevAudio() else promptMusicPro() },
                              onBack15 = { if (musicAllowed) viewModel.backAudio15s() else promptMusicPro() },
                              onForward15 = { if (musicAllowed) viewModel.forwardAudio15s() else promptMusicPro() },
                              onNext = { if (musicAllowed) viewModel.nextAudio() else promptMusicPro() },
                              onStop = { viewModel.stopAudio() },
                              onToggleShuffle = { if (musicAllowed) viewModel.toggleShuffle() else promptMusicPro() },
                              onCycleRepeat = { if (musicAllowed) viewModel.cycleRepeat() else promptMusicPro() },
                            )
                          }
                        }
                      }
                      ControlsSubTab.HARDWARE -> {
                        item {
                          HostUtilitiesCard(
                            utilities = uiState.hostUtilities,
                            onToggleTorch = { viewModel.toggleTorch() },
                            onToggleRing = { viewModel.toggleRing() },
                            onVibrate = { viewModel.vibrateHost() },
                            onAdjustVolume = { stream, delta ->
                              viewModel.adjustHostStreamVolume(stream, delta)
                            },
                            onSetRingerMode = { mode -> viewModel.setHostRingerMode(mode) },
                          )
                        }
                      }
                      ControlsSubTab.STATUS -> {
                        item {
                          HostCapabilitiesStatusCard(
                            uiState = uiState,
                            onOpenPermissions = {
                              settingsSubTab = SettingsSubTab.PERMISSIONS
                              currentTab = AppTab.SETTINGS
                            },
                          )
                        }
                      }
                    }
                    item {
                      BrandFooter()
                    }
                  }
                }
              }
            }

            AppTab.PHONE_BT -> {
              Column(
                modifier = Modifier.widthIn(max = 960.dp).fillMaxSize().padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
              ) {
                SegmentedSubTabBar(
                  options = PhoneSubTab.entries.map { SubTabOption(it, it.label, it.testTag) },
                  selected = phoneSubTab,
                  onSelect = { phoneSubTab = it },
                )
                AnimatedContent(
                  targetState = phoneSubTab,
                  transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(140)) },
                  label = "phoneSubTabContent",
                  modifier = Modifier.weight(1f).fillMaxWidth(),
                ) { subTab ->
                  val callsUnlimited = proStatus.hasFeature(ProFeature.UNLIMITED_CALLS)
                  var freeCallsUsed by remember(currentTab) {
                    mutableStateOf(prefsForPaywall.getFreeCallsUsedToday())
                  }
                  val dialWithFreeQuota: (String, String) -> Unit = { num, simId ->
                    val usedNow = prefsForPaywall.getFreeCallsUsedToday()
                    if (!ProEntitlementManager.canPlaceFreeCall(usedNow, isPro = callsUnlimited)) {
                      freeCallsUsed = usedNow
                      highlightedProFeature = ProFeature.UNLIMITED_CALLS
                      showProUpgrade = true
                      showToastMessage(
                        "Daily free call limit reached (${ProEntitlementManager.FREE_MAX_DAILY_CALLS}/${ProEntitlementManager.FREE_MAX_DAILY_CALLS}). Upgrade to Pro for unlimited calls."
                      )
                    } else {
                      viewModel.dialPhoneNumber(num, simId)
                      if (!callsUnlimited) {
                        val updated = prefsForPaywall.incrementFreeCallUsedToday()
                        freeCallsUsed = updated
                        val left = (ProEntitlementManager.FREE_MAX_DAILY_CALLS - updated).coerceAtLeast(0)
                        showToastMessage("Free calls left today: $left / ${ProEntitlementManager.FREE_MAX_DAILY_CALLS}")
                      }
                    }
                  }
                  val phoneListState = rememberLazyListState()
                  LazyColumn(
                    state = phoneListState,
                    modifier =
                      Modifier.fillMaxSize()
                        .mouseDragToScrollLazy(phoneListState)
                        .testTag("phone_bt_lazy_list"),
                    contentPadding = PaddingValues(bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                  ) {
                    if (!callsUnlimited && subTab != PhoneSubTab.BLUETOOTH) {
                      item {
                        androidx.compose.material3.Surface(
                          modifier = Modifier.fillMaxWidth().testTag("main_phone_free_quota_banner"),
                          shape = RoundedCornerShape(14.dp),
                          color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f),
                          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
                        ) {
                          Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                          ) {
                            Text(
                              text = "Free calls today: $freeCallsUsed / ${ProEntitlementManager.FREE_MAX_DAILY_CALLS}",
                              style = MaterialTheme.typography.labelMedium,
                              color = MaterialTheme.colorScheme.onSecondaryContainer,
                              modifier = Modifier.weight(1f),
                            )
                            TextButton(
                              onClick = {
                                highlightedProFeature = ProFeature.UNLIMITED_CALLS
                                showProUpgrade = true
                              },
                              modifier = Modifier.heightIn(min = 48.dp).testTag("main_phone_upgrade_btn"),
                            ) {
                              ProLockBadge(label = "UNLIMITED")
                            }
                          }
                        }
                      }
                    }
                    when (subTab) {
                      PhoneSubTab.DIALER -> {
                        item {
                          HostPhoneDialerCard(
                            phone = uiState.hostPhone,
                            onRequestPhonePermissions = ::requestPhonePermissions,
                            onSelectSim = { simId -> viewModel.selectSimSlot(simId) },
                            onDialNumber = { num, simId ->
                              dialWithFreeQuota(num, simId)
                            },
                          )
                        }
                      }
                      PhoneSubTab.CALLS -> {
                        item {
                          HostTodayCallsCard(
                            callLogPermissionGranted = uiState.hostPhone.callLogPermissionGranted,
                            todayCallLogs = uiState.hostPhone.todayCallLogs,
                            selectedSimId = uiState.hostPhone.selectedSimId,
                            onRequestCallLogPermission = ::requestCallLogPermission,
                            onDialNumber = { num, simId ->
                              dialWithFreeQuota(num, simId)
                            },
                          )
                        }
                        item {
                          HostRecentCallsCard(
                            recentCalls = uiState.hostPhone.recentCalls,
                            selectedSimId = uiState.hostPhone.selectedSimId,
                            onDialNumber = { num, simId ->
                              dialWithFreeQuota(num, simId)
                            },
                            onClearHistory = {
                              viewModel.clearRecentCalls()
                              showToastMessage("Cleared dial history")
                            },
                          )
                        }
                      }
                      PhoneSubTab.CONTACTS -> {
                        item {
                          HostContactsCard(
                            contacts = uiState.hostPhone.contacts,
                            selectedSimId = uiState.hostPhone.selectedSimId,
                            contactsPermissionGranted = uiState.hostPhone.contactsPermissionGranted,
                            onRequestContactsPermission = ::requestContactsPermission,
                            onAddContact = { name, number ->
                              viewModel.addPhoneContact(name, number)
                              showToastMessage("Saved contact $name")
                            },
                            onDeleteContact = { id -> viewModel.deletePhoneContact(id) },
                            onPickSystemContact = ::pickPhoneContact,
                            onDialNumber = { num, simId ->
                              dialWithFreeQuota(num, simId)
                            },
                          )
                        }
                      }
                      PhoneSubTab.BLUETOOTH -> {
                        item {
                          HostBluetoothCard(
                            bt = uiState.hostBluetooth,
                            onRequestBtPermissions = ::requestBtPermissions,
                            onEnableBt = { viewModel.enableBluetooth() },
                            onToggleScan = { start -> viewModel.toggleBluetoothScan(start) },
                            onConnectDevice = { addr -> viewModel.connectBluetoothDevice(addr) },
                            onOpenBtSettings = { viewModel.openBluetoothSettings() },
                          )
                        }
                      }
                    }
                    item {
                      BrandFooter()
                    }
                  }
                }
              }
            }

            AppTab.WHATSAPP -> {
              WhatsAppTabScreen(
                uiState = waUiState,
                viewModel = resolvedWaVm,
                onOpenBackupSettings = {
                  settingsSubTab = SettingsSubTab.SECURITY
                  currentTab = AppTab.SETTINGS
                },
              )
            }

            AppTab.SETTINGS -> {
              Column(
                modifier = Modifier.widthIn(max = 960.dp).fillMaxSize().padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
              ) {
                SegmentedSubTabBar(
                  options = SettingsSubTab.entries.map { SubTabOption(it, it.label, it.testTag) },
                  selected = settingsSubTab,
                  onSelect = { settingsSubTab = it },
                )
                AnimatedContent(
                  targetState = settingsSubTab,
                  transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(140)) },
                  label = "settingsSubTabContent",
                  modifier = Modifier.weight(1f).fillMaxWidth(),
                ) { subTab ->
                  val settingsListState = rememberLazyListState()
                  LazyColumn(
                    state = settingsListState,
                    modifier =
                      Modifier.fillMaxSize()
                        .mouseDragToScrollLazy(settingsListState)
                        .testTag("settings_lazy_list"),
                    contentPadding = PaddingValues(bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                  ) {
                    when (subTab) {
                      SettingsSubTab.SERVER -> {
                        if (!uiState.storagePermissionGranted) {
                          item {
                            StorageAccessBanner(onGrantAccess = ::requestStorageAccess)
                          }
                        }
                        item {
                          ServerConfigCard(
                            uiState = uiState,
                            onPortChange = { viewModel.onPortInputChanged(it) },
                            onApplyPort = {
                              viewModel.applyPort()
                              if (
                                uiState.portInput.toIntOrNull() in
                                  ServerPreferences.MIN_PORT..ServerPreferences.MAX_PORT
                              ) {
                                showToastMessage("Port updated to ${uiState.portInput}")
                              }
                            },
                            onSelectBindIp = { ip ->
                              viewModel.selectBindIp(ip)
                              showToastMessage("Bind IP set to $ip")
                            },
                            onSelectRoot = { preset ->
                              viewModel.selectRootPath(preset.path)
                              showToastMessage("Root set to ${preset.label}")
                            },
                            onToggleWildcardFallback = { enabled ->
                              viewModel.setAllowWildcardBindFallback(enabled)
                              showToastMessage(
                                if (enabled) "Wildcard fallback allowed on boot"
                                else "Strict interface binding enforced",
                              )
                            },
                          )
                        }
                        item {
                          ReliabilityTogglesCard(
                            uiState = uiState,
                            onBootToggle = { viewModel.setStartOnBoot(it) },
                            onAnnounceServerAddressToggle = { viewModel.setAnnounceServerAddress(it) },
                            onHubPrimaryLaunchToggle = { enabled ->
                              viewModel.setHubPrimaryLaunch(enabled)
                              showToastMessage(
                                if (enabled) "Server Hub set as primary launch screen"
                                else "Main console set as primary launch screen"
                              )
                            },
                            onWakeLockToggle = { viewModel.setKeepCpuAwake(it) },
                            onWifiLockToggle = { viewModel.setKeepWifiHighPerf(it) },
                            onScreenAwakeToggle = { viewModel.setKeepScreenAwake(it) },
                            onShakeToOpenToggle = { viewModel.setShakeToOpenHub(it) },
                            onShakeSensitivityChange = { value ->
                              viewModel.setShakeSensitivity(value)
                              showToastMessage("Shake sensitivity set to $value%")
                            },
                            onWakeHubOnScreenOnToggle = { viewModel.setWakeHubOnScreenOn(it) },
                            onTestHubLaunch = {
                              val outcome = FsiScheduler.testTriggerHub(context)
                              showToastMessage(outcome)
                            },
                            onRequestNotifications = ::requestNotificationAccess,
                            onOpenOverlaySettings = { FsiScheduler.openOverlaySettings(context) },
                            onOpenFullScreenIntentSettings = { FsiScheduler.openFullScreenIntentSettings(context) },
                            onOpenExactAlarmSettings = { FsiScheduler.openExactAlarmSettings(context) },
                            onOpenBatterySettings = ::openBatteryOptimizationSettings,
                          )
                        }
                        item {
                          AudioFeedbackSettingsCard(
                            onShowMessage = ::showToastMessage,
                          )
                        }
                        item {
                          FloatingHubAndDialerCard(
                            onOpenOverlaySettings = { FsiScheduler.openOverlaySettings(context) },
                            onOpenAccessibilitySettings = ::openAccessibilitySettings,
                            onShowMessage = ::showToastMessage,
                          )
                        }
                        item {
                          TrustedWifiCard(
                            uiState = uiState,
                            onToggleAutoStart = { enabled ->
                              viewModel.setTrustedWifiAutoEnabled(enabled)
                              showToastMessage(
                                if (enabled) "Trusted Wi-Fi auto-start enabled"
                                else "Trusted Wi-Fi auto-start disabled"
                              )
                            },
                            onToggleAutoStop = { enabled ->
                              viewModel.setAutoStopOnUntrustedWifi(enabled)
                            },
                            onAddSsid = { ssid ->
                              val (_, msg) = viewModel.addTrustedWifiSsid(ssid)
                              showToastMessage(msg)
                            },
                            onAddCurrentWifi = {
                              showToastMessage(viewModel.addCurrentWifiToTrusted())
                            },
                            onRemoveSsid = { ssid ->
                              viewModel.removeTrustedWifiSsid(ssid)
                              showToastMessage("Removed '$ssid' from trusted networks")
                            },
                            onAddBackupRule = { label, src, dst ->
                              val (rule, msg) = viewModel.addWifiBackupRule(label, src, dst)
                              if (rule != null) showToastMessage(msg)
                              (rule != null) to msg
                            },
                            onToggleBackupRule = { ruleId, enabled ->
                              viewModel.toggleWifiBackupRule(ruleId, enabled)
                            },
                            onRemoveBackupRule = { ruleId ->
                              viewModel.removeWifiBackupRule(ruleId)
                              showToastMessage("Backup rule removed")
                            },
                            onSyncBackupsNow = {
                              viewModel.runWifiBackupSyncNow()
                              showToastMessage("Syncing backup folders…")
                            },
                          )
                        }
                        item {
                          StorageDrivesStatusCard(
                            volumes = uiState.storageVolumes,
                            onRefresh = {
                              viewModel.refreshStorageVolumes()
                              showToastMessage("Storage drives refreshed")
                            },
                            allFilesGranted = uiState.storagePermissionGranted,
                            activeRootDir = File(uiState.settings.rootPath),
                            onGrantAllFilesAccess = { requestStorageAccess() },
                            onGrantSafDrive = ::openSafDrivePicker,
                            onRevokeSafDrive = { vol ->
                              SafDriveManager.revokeGrant(context, vol.id)
                              viewModel.refreshStorageVolumes()
                              showToastMessage(context.getString(R.string.saf_revoke_success_format, vol.label))
                            },
                          )
                        }
                        item {
                          AccentColorSettingsCard(
                            currentAccentHex = accentHex,
                            onOpenPicker = { showAccentPicker = true },
                            onQuickSelect = { hex ->
                              ServerPreferences(context).setAccentColorHex(hex)
                              showToastMessage("Accent color synced to Android app & Web UI")
                            },
                            onReset = {
                              ServerPreferences(context).setAccentColorHex(null)
                              showToastMessage("Accent reset to default")
                            },
                          )
                        }
                        if (proStatus.isAdmin) {
                          item {
                            OutlinedCard(
                              shape = RoundedCornerShape(18.dp),
                              colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface),
                              border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)),
                              modifier = Modifier.fillMaxWidth().testTag("admin_console_settings_card"),
                            ) {
                              Row(
                                modifier = Modifier.fillMaxWidth().padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                              ) {
                                Icon(
                                  imageVector = Icons.Outlined.AdminPanelSettings,
                                  contentDescription = "Admin console",
                                  tint = MaterialTheme.colorScheme.primary,
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                  Text(
                                    text = "Admin Console",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                  )
                                  Text(
                                    text = "Active devices, plans & Mobile Money proofs",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                  )
                                }
                                Button(
                                  onClick = { showAdminConsole = true },
                                  modifier = Modifier.heightIn(min = 48.dp).testTag("open_admin_console_button"),
                                ) {
                                  Text("Open")
                                }
                              }
                            }
                          }
                        }
                        item {
                          SettingsCloudAccountCard(
                            onSettingsRestored = { viewModel.refreshEnvironment() },
                            onOpenBugReport = {
                              viewModel.openBugReport(uiState.telemetry.hasPendingCrash)
                            },
                            onOpenProPlans = {
                              highlightedProFeature = null
                              showProUpgrade = true
                            },
                            onToast = ::showToastMessage,
                          )
                        }
                        item {
                          val firebaseDiag = remember(uiState.settings.geminiEnabled, uiState.runtime.status) {
                            getFirebaseInitDiagnostic(context)
                          }
                          OptionalGeminiAssistantCard(
                            geminiEnabled = uiState.settings.geminiEnabled,
                            onToggleGemini = { enabled ->
                              if (enabled && !proStatus.hasFeature(ProFeature.GEMINI_ASSISTANT)) {
                                highlightedProFeature = ProFeature.GEMINI_ASSISTANT
                                showProUpgrade = true
                                showToastMessage("Gemini AI Assistant requires LAN FileBox Pro")
                              } else {
                                viewModel.setGeminiEnabled(enabled)
                                showToastMessage(
                                  if (enabled) "Gemini AI Assistant enabled (Chat & Actions visible)"
                                  else "Gemini AI Assistant disabled (100% local mode)"
                                )
                              }
                            },
                            firebaseDiag = firebaseDiag,
                          )
                        }
                      }
                      SettingsSubTab.SECURITY -> {
                        item {
                          TlsSettingsCard(
                            uiState = uiState,
                            onHttpsToggle = { enabled ->
                              viewModel.setHttpsEnabled(enabled) { msg -> showToastMessage(msg) }
                            },
                            onHttpsPortChange = viewModel::onHttpsPortInputChanged,
                            onApplyHttpsPort = {
                              viewModel.applyHttpsPort { msg -> showToastMessage(msg) }
                            },
                            onSelectMode = { mode ->
                              viewModel.setTlsMode(mode) { msg -> showToastMessage(msg) }
                            },
                            onSelectValidityDays = { days ->
                              viewModel.setTlsValidityDays(days) { msg -> showToastMessage(msg) }
                            },
                            onRegenerateAutoCert = {
                              viewModel.regenerateAutoCertificate { msg -> showToastMessage(msg) }
                            },
                            onClearAutoCert = {
                              viewModel.clearAutoCertificate { msg -> showToastMessage(msg) }
                            },
                            onImportCertUri = { uri ->
                              viewModel.importCustomCertificate(uri) { msg -> showToastMessage(msg) }
                            },
                            onImportKeyUri = { uri ->
                              viewModel.importCustomPrivateKey(uri) { msg -> showToastMessage(msg) }
                            },
                            onClearCustomCerts = {
                              viewModel.clearCustomCertificates { msg -> showToastMessage(msg) }
                            },
                            onRestartServer = {
                              viewModel.restartServer()
                              showToastMessage("Restarting server with updated TLS settings…")
                            },
                          )
                        }
                        item {
                          LanSecurityAndBatteryCard(
                            uiState = uiState,
                            onPinLockToggle = { enabled ->
                              if (!viewModel.setPinLockEnabled(enabled)) {
                                showToastMessage("Enter a 4–12 character PIN and tap Save PIN first.")
                              } else {
                                showToastMessage(
                                  if (enabled) "LAN PIN lock enabled" else "LAN PIN lock disabled"
                                )
                              }
                            },
                            onSavePin = { pin ->
                              val (_, msg) = viewModel.savePinCode(pin)
                              showToastMessage(msg)
                            },
                            onClearPin = {
                              viewModel.clearPinCode()
                              showToastMessage("Saved PIN cleared; LAN access unlocked")
                            },
                            onSelectBatteryThreshold = { pct ->
                              viewModel.setLowBatteryThreshold(pct)
                              showToastMessage(
                                if (pct == 0) "Low-battery auto-stop turned off"
                                else "Low-battery safeguard set to $pct%"
                              )
                            },
                            onSelectBatteryAction = { action ->
                              viewModel.setLowBatteryAction(action)
                            },
                            onToggleBiometricUnlock = { enabled ->
                              viewModel.setBiometricUnlockEnabled(enabled)
                              showToastMessage(
                                if (enabled) "Biometric Hub unlock enabled"
                                else "Biometric Hub unlock disabled"
                              )
                            },
                            blockedClientIps = uiState.blockedClientIps,
                            onBlockIp = { rawIp -> viewModel.blockClientIp(rawIp) },
                            onUnblockIp = { rawIp -> viewModel.unblockClientIp(rawIp) },
                            onToast = ::showToastMessage,
                            rememberedDeviceCount = trustedDevices.count { !it.isLoopback },
                            onManageTrustedDevices = { showTrustedDevicesDialog = true },
                          )
                        }
                        item {
                          val shareCandidates = remember(uiState.settings.rootPath, settingsSubTab) {
                            viewModel.listShareBrowseCandidates()
                          }
                          GuestModeAndSharesCard(
                            uiState = uiState,
                            baseUrl = uiState.activeDisplayUrl,
                            browseCandidates = shareCandidates,
                            onTogglePublicGuestReadOnly = { enabled ->
                              viewModel.setPublicGuestReadOnly(enabled)
                              showToastMessage(
                                if (enabled) "Public read-only guest access enabled"
                                else "Public guest access disabled"
                              )
                            },
                            onToggleGuestPinMode = { enabled ->
                              if (!viewModel.setGuestModeEnabled(enabled)) {
                                showToastMessage("Save a 4–12 character Guest PIN first.")
                              } else {
                                showToastMessage(
                                  if (enabled) "Read-only Guest PIN enabled"
                                  else "Read-only Guest PIN disabled"
                                )
                              }
                            },
                            onSaveGuestPin = { pin ->
                              val (_, msg) = viewModel.saveGuestPinCode(pin)
                              showToastMessage(msg)
                            },
                            onClearGuestPin = {
                              viewModel.clearGuestPinCode()
                              showToastMessage("Guest PIN cleared")
                            },
                            onCreateShare = { relPath, isDir, ttlMinutes, maxUses ->
                              val (entry, msg) = viewModel.createShareLink(relPath, isDir, ttlMinutes, maxUses)
                              if (entry != null) {
                                val fullUrl = "${uiState.activeDisplayUrl.trimEnd('/')}/s/${entry.token}"
                                copyUrl(fullUrl)
                              } else {
                                showToastMessage(msg)
                              }
                            },
                            onRevokeShare = { token ->
                              viewModel.revokeShareLink(token)
                              showToastMessage("Share link revoked")
                            },
                            onClearInactiveShares = {
                              val count = viewModel.clearInactiveShares()
                              showToastMessage("Cleared $count inactive share link(s)")
                            },
                            onCopyShareUrl = ::copyUrl,
                          )
                        }
                        item {
                          BackupRestoreCard(
                            onBeforeWhatsAppRestore = {
                              resolvedWaVm.stopEngine()
                            },
                            onRestoreComplete = { result ->
                              viewModel.refreshEnvironment()
                              if (result.summary.authFileCount > 0 || result.summary.storeFileCount > 0) {
                                resolvedWaVm.refreshRuntimeInfo()
                              }
                            },
                            onToast = { msg -> showToastMessage(msg) },
                          )
                        }
                      }
                      SettingsSubTab.PERMISSIONS -> {
                        if (!uiState.storagePermissionGranted) {
                          item {
                            StorageAccessBanner(onGrantAccess = ::requestStorageAccess)
                          }
                        }
                        item {
                          androidx.compose.material3.ElevatedCard(
                            onClick = { showPrivacyCenter = true },
                            modifier = Modifier.fillMaxWidth().testTag("open_privacy_center_card"),
                            shape = RoundedCornerShape(16.dp),
                            colors =
                              androidx.compose.material3.CardDefaults.elevatedCardColors(
                                containerColor = MaterialTheme.colorScheme.surface,
                              ),
                          ) {
                            Row(
                              modifier = Modifier.fillMaxWidth().padding(16.dp),
                              verticalAlignment = Alignment.CenterVertically,
                              horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                              Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                Text(
                                  text = "Privacy & Permissions Center",
                                  style = MaterialTheme.typography.titleMedium,
                                )
                                Text(
                                  text = "Review permissions, active LAN sessions, capability switches & audit log",
                                  style = MaterialTheme.typography.bodySmall,
                                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                              }
                              Icon(
                                imageVector = Icons.Outlined.Security,
                                contentDescription = "Open Privacy and Permissions Center",
                                tint = MaterialTheme.colorScheme.primary,
                              )
                            }
                          }
                        }
                        item {
                          BootDiagnosticsCard(
                            uiState = uiState,
                            onOpenBatterySettings = ::openBatteryOptimizationSettings,
                            onRequestStorage = ::requestStorageAccess,
                          )
                        }
                        item {
                          PermissionsAndBatteryCard(
                            uiState = uiState,
                            onRequestStorage = ::requestStorageAccess,
                            onRequestNotifications = ::requestNotificationAccess,
                            onRequestCamera = ::requestCameraAccess,
                            onOpenBatterySettings = ::openBatteryOptimizationSettings,
                            onOpenDndSettings = ::openDndPolicySettings,
                            onOpenNotificationListenerSettings = ::openNotificationListenerSettings,
                            onRequestSms = ::requestSmsPermissions,
                            onRequestLocation = ::requestLocationPermissions,
                            onOpenWriteSettings = ::openWriteSettings,
                            onOpenAccessibilitySettings = ::openAccessibilitySettings,
                            onOpenOverlaySettings = { FsiScheduler.openOverlaySettings(context) },
                            onOpenFullScreenIntentSettings = { FsiScheduler.openFullScreenIntentSettings(context) },
                            onOpenExactAlarmSettings = { FsiScheduler.openExactAlarmSettings(context) },
                          )
                        }
                      }
                      SettingsSubTab.ABOUT -> {
                        item {
                          AppUpgradeHealthCard(
                            snapshot = upgradeStatus,
                            updateCheckState = updateCheckState,
                            downloadState = updateDownloadState,
                            onDownloadAvailableUpdate = { avail -> AppUpdateChecker.startOneTapUpdate(context, avail) },
                            onCheckForUpdates = { AppUpdateChecker.checkInBackgroundIfDue(context, force = true) },
                            onOpenDetails = {
                              pendingCheckTargetCode = null
                              pendingCheckTargetSha1 = null
                              showUpgradeDetails = true
                            },
                            onCopySha1 = { sha1 -> copyText("App SHA-1", sha1) },
                          )
                        }
                        item {
                          AboutReleaseCard(
                            onReplayWalkthrough = { viewModel.openWalkthroughReplay() },
                          )
                        }
                        item {
                          DeveloperContactCard(
                            onOpenUrl = ::openExternalUrl,
                            onCopyText = ::copyText,
                          )
                        }
                        item {
                          UsageDiagnosticsConsentCard(
                            snapshot = uiState.telemetry,
                            isSyncing = uiState.isTelemetrySyncing,
                            onToggleOptIn = { viewModel.setTelemetryOptIn(it) },
                            onSyncNow = { viewModel.syncTelemetryNow() },
                            onResetId = {
                              viewModel.resetTelemetryInstallId()
                              showToastMessage("Generated a new anonymous install ID.")
                            },
                            onOpenBugReport = { includeCrash ->
                              viewModel.openBugReport(includeCrash)
                            },
                          )
                        }
                        item {
                          SetupInstructionsCard(
                            expanded = uiState.showSetupGuide,
                            activeUrl = uiState.activeDisplayUrl,
                            onToggle = { viewModel.toggleSetupGuide() },
                          )
                        }
                      }
                    }
                    item {
                      BrandFooter()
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

    AnimatedVisibility(
      visible = uiState.showWalkthrough,
      enter = fadeIn(tween(220)),
      exit = fadeOut(tween(200)),
    ) {
      FirstRunWalkthroughScreen(
        uiState = uiState,
        isReplay = uiState.isWalkthroughReplay,
        onRequestStorage = ::requestStorageAccess,
        onRequestNotifications = ::requestNotificationAccess,
        onOpenBatterySettings = ::openBatteryOptimizationSettings,
        onOpenNotificationListenerSettings = ::openNotificationListenerSettings,
        onOpenAccessibilitySettings = ::openAccessibilitySettings,
        onRequestCamera = ::requestCameraAccess,
        onRequestSms = ::requestSmsPermissions,
        onRequestLocation = ::requestLocationPermissions,
        onCopyUrl = ::copyUrl,
        onFinish = { viewModel.completeOnboarding() },
        onDismiss = { viewModel.dismissWalkthrough() },
      )
    }

    if (promptSafVolume != null) {
      AlertDialog(
        onDismissRequest = {
          dismissedSafPromptIds = dismissedSafPromptIds + promptSafVolume.id
        },
        modifier = Modifier.testTag("saf_prompt_dialog"),
        title = { Text(stringResource(R.string.saf_prompt_title)) },
        text = {
          Text(stringResource(R.string.saf_prompt_body_format, promptSafVolume.label))
        },
        confirmButton = {
          Button(
            onClick = {
              dismissedSafPromptIds = dismissedSafPromptIds + promptSafVolume.id
              openSafDrivePicker(promptSafVolume)
            },
            modifier = Modifier.testTag("saf_prompt_grant_button"),
          ) {
            Text(stringResource(R.string.action_grant_access_short))
          }
        },
        dismissButton = {
          TextButton(
            onClick = {
              dismissedSafPromptIds = dismissedSafPromptIds + promptSafVolume.id
            },
            modifier = Modifier.testTag("saf_prompt_later_button"),
          ) {
            Text(stringResource(R.string.action_later))
          }
        },
      )
    }

    if (uiState.showBugReportDialog) {
      BugReportDialog(
        snapshot = uiState.telemetry,
        includeCrashDefault = uiState.bugReportIncludeCrash,
        isSubmitting = uiState.isSubmittingReport,
        lastResult = uiState.lastReportResult,
        onDismiss = { viewModel.dismissBugReport() },
        onSubmit = { cat, desc, includeInfo, includeCrash ->
          viewModel.submitBugReport(cat, desc, includeInfo, includeCrash)
        },
        onSendEmail = ::sendBugReportEmail,
        onSendWhatsApp = ::sendBugReportWhatsApp,
      )
    }

    fun openHubFeatureFromLauncher(featureKey: String, browserUrl: String? = null) {
      val hubIntent = Intent(context, ServerHubActivity::class.java).apply {
        putExtra(com.example.lanfilebox.hub.AppIntentRouter.EXTRA_HUB_FEATURE, featureKey)
        val safeUrl = com.example.lanfilebox.hub.AppIntentRouter.sanitizeWebUrl(browserUrl)
        if (safeUrl != null) {
          putExtra(com.example.lanfilebox.hub.AppIntentRouter.EXTRA_HUB_BROWSER_URL, safeUrl)
        }
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
      }
      runCatching { context.startActivity(hubIntent) }.onFailure {
        showToastMessage("Unable to open requested feature")
      }
    }

    fun launchMobileApp(item: MobileAppItem) {
      appPrefsStore.recordRecentApp(item.id)
      if (item.category == com.example.lanfilebox.hub.MobileAppCategory.WEB) {
        val safeUrl =
          when (val action = item.action) {
            is MobileAppAction.OpenHubFeature ->
              com.example.lanfilebox.hub.AppIntentRouter.sanitizeWebUrl(action.browserUrl)
            else -> null
          }
        if (safeUrl != null) {
          val hubIntent = Intent(context, ServerHubActivity::class.java).apply {
            putExtra(
              com.example.lanfilebox.hub.AppIntentRouter.EXTRA_HUB_FEATURE,
              com.example.lanfilebox.hub.AppIntentRouter.FEATURE_WEB_APP,
            )
            putExtra(com.example.lanfilebox.hub.AppIntentRouter.EXTRA_HUB_BROWSER_URL, safeUrl)
            putExtra(com.example.lanfilebox.hub.AppIntentRouter.EXTRA_WEB_APP_ID, item.id)
            putExtra(com.example.lanfilebox.hub.AppIntentRouter.EXTRA_WEB_APP_TITLE, item.label)
            putExtra(com.example.lanfilebox.hub.AppIntentRouter.EXTRA_WEB_APP_ACCENT, item.badgeColorStart)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
          }
          runCatching { context.startActivity(hubIntent) }.onFailure {
            showToastMessage("Unable to open ${item.label}")
          }
        }
        return
      }
      when (val action = item.action) {
        is MobileAppAction.OpenHubFeature -> {
          openHubFeatureFromLauncher(action.featureKey, action.browserUrl)
        }
        MobileAppAction.OpenMusicPlayer -> {
          runCatching {
            context.startActivity(Intent(context, MusicPlayerActivity::class.java))
          }.onFailure {
            showToastMessage("Unable to open Music Player")
          }
        }
        MobileAppAction.OpenWebUi -> {
          val localUrl =
            if (uiState.runtime.status == ServerStatus.RUNNING) {
              "${uiState.runtime.urlScheme}://127.0.0.1:${uiState.runtime.port}"
            } else {
              uiState.activeDisplayUrl
            }
          val safeUrl = com.example.lanfilebox.hub.AppIntentRouter.sanitizeWebUrl(localUrl)
          if (safeUrl != null) {
            openHubFeatureFromLauncher(
              com.example.lanfilebox.hub.AppIntentRouter.FEATURE_BROWSER,
              safeUrl,
            )
          } else {
            openLocalBrowser(localUrl)
          }
        }
        MobileAppAction.OpenAndroidSettings -> {
          showAndroidSettings = true
        }
      }
    }

    AnimatedVisibility(
      visible = showMobileApps,
      enter = fadeIn(tween(200)),
      exit = fadeOut(tween(160)),
    ) {
      MobileAppsLauncherScreen(
        serverRunning = uiState.runtime.status == ServerStatus.RUNNING,
        batteryPercent = uiState.deviceStats.batteryPercent,
        isCharging = uiState.deviceStats.isCharging,
        layoutMode = appsLauncherPrefs.layoutMode,
        orderedApps = orderedLauncherApps,
        startInEditMode = startAppsInEditMode,
        onOrderChange = { ids -> appPrefsStore.setAppsOrderIds(ids) },
        onResetLayout = {
          appPrefsStore.resetAppsLauncherLayout()
          showToastMessage(context.getString(R.string.apps_layout_reset_toast))
        },
        onLaunchApp = ::launchMobileApp,
        dockApps = dockLauncherApps,
        onAddCustomWebApp = { label, url, colorStart, colorEnd ->
          val created = appPrefsStore.addCustomWebApp(label, url, colorStart, colorEnd)
          if (created != null) {
            showToastMessage(context.getString(R.string.apps_custom_added_toast, created.label))
          } else {
            showToastMessage(context.getString(R.string.apps_custom_invalid_url))
          }
        },
        onRemoveCustomApp = { appId ->
          appPrefsStore.removeCustomWebApp(appId)
        },
        onToggleDockPin = { appId ->
          val pinnedNow = appPrefsStore.toggleDockPin(appId)
          showToastMessage(
            context.getString(
              if (pinnedNow) R.string.apps_dock_pinned_toast else R.string.apps_dock_unpinned_toast,
            ),
          )
        },
        onSearchWeb = { safeSearchUrl ->
          val hubIntent = Intent(context, ServerHubActivity::class.java).apply {
            putExtra(
              com.example.lanfilebox.hub.AppIntentRouter.EXTRA_HUB_FEATURE,
              com.example.lanfilebox.hub.AppIntentRouter.FEATURE_WEB_APP,
            )
            putExtra(com.example.lanfilebox.hub.AppIntentRouter.EXTRA_HUB_BROWSER_URL, safeSearchUrl)
            putExtra(com.example.lanfilebox.hub.AppIntentRouter.EXTRA_WEB_APP_ID, "search_web")
            putExtra(com.example.lanfilebox.hub.AppIntentRouter.EXTRA_WEB_APP_TITLE, "Search")
            putExtra(com.example.lanfilebox.hub.AppIntentRouter.EXTRA_WEB_APP_ACCENT, 0xFF4285F4L)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
          }
          runCatching { context.startActivity(hubIntent) }.onFailure {
            showToastMessage("Unable to open Search")
          }
        },
        onClose = {
          startAppsInEditMode = false
          showMobileApps = false
        },
      )
    }

    AnimatedVisibility(
      visible = showAndroidSettings,
      enter = fadeIn(tween(200)),
      exit = fadeOut(tween(160)),
    ) {
      AndroidStyleSettingsScreen(
        appVersionLabel = "v${BuildConfig.VERSION_NAME}",
        serverRunning = uiState.runtime.status == ServerStatus.RUNNING,
        onClose = { showAndroidSettings = false },
        headerContent = {
          item(key = "main_all_permissions_entry") {
            AllPermissionsEntryCard(
              onClick = { showAllPermissions = true },
            )
          }
        },
      ) { category ->
        when (category) {
          AndroidSettingsCategory.NETWORK_SERVER -> {
            item {
              ServerConfigCard(
                uiState = uiState,
                onPortChange = { viewModel.onPortInputChanged(it) },
                onApplyPort = {
                  viewModel.applyPort()
                  if (
                    uiState.portInput.toIntOrNull() in
                      ServerPreferences.MIN_PORT..ServerPreferences.MAX_PORT
                  ) {
                    showToastMessage("Port updated to ${uiState.portInput}")
                  }
                },
                onSelectBindIp = { ip ->
                  viewModel.selectBindIp(ip)
                  showToastMessage("Bind IP set to $ip")
                },
                onSelectRoot = { preset ->
                  viewModel.selectRootPath(preset.path)
                  showToastMessage("Root set to ${preset.label}")
                },
                onToggleWildcardFallback = { enabled ->
                  viewModel.setAllowWildcardBindFallback(enabled)
                  showToastMessage(
                    if (enabled) "Wildcard fallback allowed on boot"
                    else "Strict interface binding enforced",
                  )
                },
              )
            }
            item {
              TlsSettingsCard(
                uiState = uiState,
                onHttpsToggle = { enabled ->
                  viewModel.setHttpsEnabled(enabled) { msg -> showToastMessage(msg) }
                },
                onHttpsPortChange = viewModel::onHttpsPortInputChanged,
                onApplyHttpsPort = {
                  viewModel.applyHttpsPort { msg -> showToastMessage(msg) }
                },
                onSelectMode = { mode ->
                  viewModel.setTlsMode(mode) { msg -> showToastMessage(msg) }
                },
                onSelectValidityDays = { days ->
                  viewModel.setTlsValidityDays(days) { msg -> showToastMessage(msg) }
                },
                onRegenerateAutoCert = {
                  viewModel.regenerateAutoCertificate { msg -> showToastMessage(msg) }
                },
                onClearAutoCert = {
                  viewModel.clearAutoCertificate { msg -> showToastMessage(msg) }
                },
                onImportCertUri = { uri ->
                  viewModel.importCustomCertificate(uri) { msg -> showToastMessage(msg) }
                },
                onImportKeyUri = { uri ->
                  viewModel.importCustomPrivateKey(uri) { msg -> showToastMessage(msg) }
                },
                onClearCustomCerts = {
                  viewModel.clearCustomCertificates { msg -> showToastMessage(msg) }
                },
                onRestartServer = {
                  viewModel.restartServer()
                  showToastMessage("Restarting server with updated TLS settings…")
                },
              )
            }
            item {
              TrustedWifiCard(
                uiState = uiState,
                onToggleAutoStart = { enabled ->
                  viewModel.setTrustedWifiAutoEnabled(enabled)
                  showToastMessage(
                    if (enabled) "Trusted Wi-Fi auto-start enabled"
                    else "Trusted Wi-Fi auto-start disabled"
                  )
                },
                onToggleAutoStop = { enabled ->
                  viewModel.setAutoStopOnUntrustedWifi(enabled)
                },
                onAddSsid = { ssid ->
                  val (_, msg) = viewModel.addTrustedWifiSsid(ssid)
                  showToastMessage(msg)
                },
                onAddCurrentWifi = {
                  showToastMessage(viewModel.addCurrentWifiToTrusted())
                },
                onRemoveSsid = { ssid ->
                  viewModel.removeTrustedWifiSsid(ssid)
                  showToastMessage("Removed '$ssid' from trusted networks")
                },
                onAddBackupRule = { label, src, dst ->
                  val (rule, msg) = viewModel.addWifiBackupRule(label, src, dst)
                  if (rule != null) showToastMessage(msg)
                  (rule != null) to msg
                },
                onToggleBackupRule = { ruleId, enabled ->
                  viewModel.toggleWifiBackupRule(ruleId, enabled)
                },
                onRemoveBackupRule = { ruleId ->
                  viewModel.removeWifiBackupRule(ruleId)
                  showToastMessage("Backup rule removed")
                },
                onSyncBackupsNow = {
                  viewModel.runWifiBackupSyncNow()
                  showToastMessage("Syncing backup folders…")
                },
              )
            }
            item {
              BackupRestoreCard(
                onBeforeWhatsAppRestore = { resolvedWaVm.stopEngine() },
                onRestoreComplete = { result ->
                  viewModel.refreshEnvironment()
                  if (result.summary.authFileCount > 0 || result.summary.storeFileCount > 0) {
                    resolvedWaVm.refreshRuntimeInfo()
                  }
                },
                onToast = { msg -> showToastMessage(msg) },
              )
            }
          }
          AndroidSettingsCategory.CONNECTED_DEVICES -> {
            item {
              StorageDrivesStatusCard(
                volumes = uiState.storageVolumes,
                onRefresh = {
                  viewModel.refreshStorageVolumes()
                  showToastMessage("Storage drives refreshed")
                },
                allFilesGranted = uiState.storagePermissionGranted,
                activeRootDir = File(uiState.settings.rootPath),
                onGrantAllFilesAccess = { requestStorageAccess() },
                onGrantSafDrive = ::openSafDrivePicker,
                onRevokeSafDrive = { vol ->
                  SafDriveManager.revokeGrant(context, vol.id)
                  viewModel.refreshStorageVolumes()
                  showToastMessage(context.getString(R.string.saf_revoke_success_format, vol.label))
                },
              )
            }
            item {
              val shareCandidates = remember(uiState.settings.rootPath) {
                viewModel.listShareBrowseCandidates()
              }
              GuestModeAndSharesCard(
                uiState = uiState,
                baseUrl = uiState.activeDisplayUrl,
                browseCandidates = shareCandidates,
                onTogglePublicGuestReadOnly = { enabled ->
                  viewModel.setPublicGuestReadOnly(enabled)
                  showToastMessage(
                    if (enabled) "Public read-only guest access enabled"
                    else "Public guest access disabled"
                  )
                },
                onToggleGuestPinMode = { enabled ->
                  if (!viewModel.setGuestModeEnabled(enabled)) {
                    showToastMessage("Save a 4–12 character Guest PIN first.")
                  } else {
                    showToastMessage(
                      if (enabled) "Read-only Guest PIN enabled"
                      else "Read-only Guest PIN disabled"
                    )
                  }
                },
                onSaveGuestPin = { pin ->
                  val (_, msg) = viewModel.saveGuestPinCode(pin)
                  showToastMessage(msg)
                },
                onClearGuestPin = {
                  viewModel.clearGuestPinCode()
                  showToastMessage("Guest PIN cleared")
                },
                onCreateShare = { relPath, isDir, ttlMinutes, maxUses ->
                  val (entry, msg) = viewModel.createShareLink(relPath, isDir, ttlMinutes, maxUses)
                  if (entry != null) {
                    val fullUrl = "${uiState.activeDisplayUrl.trimEnd('/')}/s/${entry.token}"
                    copyUrl(fullUrl)
                  } else {
                    showToastMessage(msg)
                  }
                },
                onRevokeShare = { token ->
                  viewModel.revokeShareLink(token)
                  showToastMessage("Share link revoked")
                },
                onClearInactiveShares = {
                  val count = viewModel.clearInactiveShares()
                  showToastMessage("Cleared $count inactive share link(s)")
                },
                onCopyShareUrl = ::copyUrl,
              )
            }
            item {
              HostBluetoothCard(
                bt = uiState.hostBluetooth,
                onRequestBtPermissions = ::requestBtPermissions,
                onEnableBt = { viewModel.enableBluetooth() },
                onToggleScan = { start -> viewModel.toggleBluetoothScan(start) },
                onConnectDevice = { addr -> viewModel.connectBluetoothDevice(addr) },
                onOpenBtSettings = { viewModel.openBluetoothSettings() },
              )
            }
          }
          AndroidSettingsCategory.AUDIO_SOUND -> {
            item {
              AudioFeedbackSettingsCard(
                onShowMessage = ::showToastMessage,
              )
            }
            item {
              val musicAllowed = proStatus.hasFeature(ProFeature.MUSIC_PLAYER)
              val promptMusicPro: () -> Unit = {
                highlightedProFeature = ProFeature.MUSIC_PLAYER
                showProUpgrade = true
              }
              HostAudioPlayerCard(
                audio = uiState.hostAudio,
                onPlayToggle = { if (musicAllowed) viewModel.playOrToggleAudio() else promptMusicPro() },
                onPrev = { if (musicAllowed) viewModel.prevAudio() else promptMusicPro() },
                onBack15 = { if (musicAllowed) viewModel.backAudio15s() else promptMusicPro() },
                onForward15 = { if (musicAllowed) viewModel.forwardAudio15s() else promptMusicPro() },
                onNext = { if (musicAllowed) viewModel.nextAudio() else promptMusicPro() },
                onStop = { viewModel.stopAudio() },
                onToggleShuffle = { if (musicAllowed) viewModel.toggleShuffle() else promptMusicPro() },
                onCycleRepeat = { if (musicAllowed) viewModel.cycleRepeat() else promptMusicPro() },
              )
            }
          }
          AndroidSettingsCategory.DISPLAY_THEME -> {
            item {
              AppsLauncherLayoutCard(
                currentMode = appsLauncherPrefs.layoutMode,
                onSelectMode = { mode -> appPrefsStore.setAppsLayoutMode(mode) },
                onOpenArrangeMode = {
                  startAppsInEditMode = true
                  showAndroidSettings = false
                  showMobileApps = true
                },
                onResetDefaults = {
                  appPrefsStore.resetAppsLauncherLayout()
                  showToastMessage(context.getString(R.string.apps_layout_reset_toast))
                },
              )
            }
            item {
              AccentColorSettingsCard(
                currentAccentHex = accentHex,
                onOpenPicker = { showAccentPicker = true },
                onQuickSelect = { hex ->
                  ServerPreferences(context).setAccentColorHex(hex)
                  showToastMessage("Accent color synced to Android app & Web UI")
                },
                onReset = {
                  ServerPreferences(context).setAccentColorHex(null)
                  showToastMessage("Accent reset to default")
                },
              )
            }
            item {
              FloatingHubAndDialerCard(
                onOpenOverlaySettings = { FsiScheduler.openOverlaySettings(context) },
                onOpenAccessibilitySettings = ::openAccessibilitySettings,
                onShowMessage = ::showToastMessage,
              )
            }
          }
          AndroidSettingsCategory.APPS_SHORTCUTS -> {
            item {
              AppsLauncherLayoutCard(
                currentMode = appsLauncherPrefs.layoutMode,
                onSelectMode = { mode -> appPrefsStore.setAppsLayoutMode(mode) },
                onOpenArrangeMode = {
                  startAppsInEditMode = true
                  showAndroidSettings = false
                  showMobileApps = true
                },
                onResetDefaults = {
                  appPrefsStore.resetAppsLauncherLayout()
                  showToastMessage(context.getString(R.string.apps_layout_reset_toast))
                },
              )
            }
            item {
              SettingsQuickLaunchCard(
                onOpenApp = ::launchMobileApp,
                onOpenLauncher = {
                  startAppsInEditMode = false
                  showAndroidSettings = false
                  showMobileApps = true
                },
              )
            }
            item {
              val firebaseDiag = remember(uiState.settings.geminiEnabled, uiState.runtime.status) {
                getFirebaseInitDiagnostic(context)
              }
              OptionalGeminiAssistantCard(
                geminiEnabled = uiState.settings.geminiEnabled,
                onToggleGemini = { enabled ->
                  if (enabled && !proStatus.hasFeature(ProFeature.GEMINI_ASSISTANT)) {
                    highlightedProFeature = ProFeature.GEMINI_ASSISTANT
                    showProUpgrade = true
                    showToastMessage("Gemini AI Assistant requires LAN FileBox Pro")
                  } else {
                    viewModel.setGeminiEnabled(enabled)
                    showToastMessage(
                      if (enabled) "Gemini AI Assistant enabled (Chat & Actions visible)"
                      else "Gemini AI Assistant disabled (100% local mode)"
                    )
                  }
                },
                firebaseDiag = firebaseDiag,
              )
            }
          }
          AndroidSettingsCategory.SECURITY_PRIVACY -> {
            item {
              AllPermissionsEntryCard(onClick = { showAllPermissions = true })
            }
            item {
              androidx.compose.material3.ElevatedCard(
                onClick = { showPrivacyCenter = true },
                modifier = Modifier.fillMaxWidth().testTag("android_settings_privacy_center_card"),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.elevatedCardColors(
                  containerColor = MaterialTheme.colorScheme.surface,
                ),
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth().padding(16.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                  Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(
                      text = "Privacy & Permissions Center",
                      style = MaterialTheme.typography.titleMedium,
                      fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                      text = "Review permissions, active LAN sessions, capability switches & audit log",
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                  Icon(
                    imageVector = Icons.Outlined.Security,
                    contentDescription = stringResource(R.string.android_settings_open_privacy_center),
                    tint = MaterialTheme.colorScheme.primary,
                  )
                }
              }
            }
            item {
              LanSecurityAndBatteryCard(
                uiState = uiState,
                onPinLockToggle = { enabled ->
                  if (!viewModel.setPinLockEnabled(enabled)) {
                    showToastMessage("Enter a 4–12 character PIN and tap Save PIN first.")
                  } else {
                    showToastMessage(
                      if (enabled) "LAN PIN lock enabled" else "LAN PIN lock disabled"
                    )
                  }
                },
                onSavePin = { pin ->
                  val (_, msg) = viewModel.savePinCode(pin)
                  showToastMessage(msg)
                },
                onClearPin = {
                  viewModel.clearPinCode()
                  showToastMessage("Saved PIN cleared; LAN access unlocked")
                },
                onSelectBatteryThreshold = { pct ->
                  viewModel.setLowBatteryThreshold(pct)
                  showToastMessage(
                    if (pct == 0) "Low-battery auto-stop turned off"
                    else "Low-battery safeguard set to $pct%"
                  )
                },
                onSelectBatteryAction = { action ->
                  viewModel.setLowBatteryAction(action)
                },
                onToggleBiometricUnlock = { enabled ->
                  viewModel.setBiometricUnlockEnabled(enabled)
                  showToastMessage(
                    if (enabled) "Biometric Hub unlock enabled"
                    else "Biometric Hub unlock disabled"
                  )
                },
                blockedClientIps = uiState.blockedClientIps,
                onBlockIp = { rawIp -> viewModel.blockClientIp(rawIp) },
                onUnblockIp = { rawIp -> viewModel.unblockClientIp(rawIp) },
                onToast = ::showToastMessage,
                rememberedDeviceCount = trustedDevices.count { !it.isLoopback },
                onManageTrustedDevices = { showTrustedDevicesDialog = true },
              )
            }
            item {
              UsageDiagnosticsConsentCard(
                snapshot = uiState.telemetry,
                isSyncing = uiState.isTelemetrySyncing,
                onToggleOptIn = { viewModel.setTelemetryOptIn(it) },
                onSyncNow = { viewModel.syncTelemetryNow() },
                onResetId = {
                  viewModel.resetTelemetryInstallId()
                  showToastMessage("Generated a new anonymous install ID.")
                },
                onOpenBugReport = { includeCrash ->
                  viewModel.openBugReport(includeCrash)
                },
              )
            }
          }
          AndroidSettingsCategory.SYSTEM_POWER -> {
            item {
              AllPermissionsEntryCard(onClick = { showAllPermissions = true })
            }
            item {
              ReliabilityTogglesCard(
                uiState = uiState,
                onBootToggle = { viewModel.setStartOnBoot(it) },
                onAnnounceServerAddressToggle = { viewModel.setAnnounceServerAddress(it) },
                onHubPrimaryLaunchToggle = { enabled ->
                  viewModel.setHubPrimaryLaunch(enabled)
                  showToastMessage(
                    if (enabled) "Server Hub set as primary launch screen"
                    else "Main console set as primary launch screen"
                  )
                },
                onWakeLockToggle = { viewModel.setKeepCpuAwake(it) },
                onWifiLockToggle = { viewModel.setKeepWifiHighPerf(it) },
                onScreenAwakeToggle = { viewModel.setKeepScreenAwake(it) },
                onShakeToOpenToggle = { viewModel.setShakeToOpenHub(it) },
                onShakeSensitivityChange = { value ->
                  viewModel.setShakeSensitivity(value)
                  showToastMessage("Shake sensitivity set to $value%")
                },
                onWakeHubOnScreenOnToggle = { viewModel.setWakeHubOnScreenOn(it) },
                onTestHubLaunch = {
                  val outcome = FsiScheduler.testTriggerHub(context)
                  showToastMessage(outcome)
                },
                onRequestNotifications = ::requestNotificationAccess,
                onOpenOverlaySettings = { FsiScheduler.openOverlaySettings(context) },
                onOpenFullScreenIntentSettings = { FsiScheduler.openFullScreenIntentSettings(context) },
                onOpenExactAlarmSettings = { FsiScheduler.openExactAlarmSettings(context) },
                onOpenBatterySettings = ::openBatteryOptimizationSettings,
              )
            }
            item {
              BootDiagnosticsCard(
                uiState = uiState,
                onOpenBatterySettings = ::openBatteryOptimizationSettings,
                onRequestStorage = ::requestStorageAccess,
              )
            }
            item {
              PermissionsAndBatteryCard(
                uiState = uiState,
                onRequestStorage = ::requestStorageAccess,
                onRequestNotifications = ::requestNotificationAccess,
                onRequestCamera = ::requestCameraAccess,
                onOpenBatterySettings = ::openBatteryOptimizationSettings,
                onOpenDndSettings = ::openDndPolicySettings,
                onOpenNotificationListenerSettings = ::openNotificationListenerSettings,
                onRequestSms = ::requestSmsPermissions,
                onRequestLocation = ::requestLocationPermissions,
                onOpenWriteSettings = ::openWriteSettings,
                onOpenAccessibilitySettings = ::openAccessibilitySettings,
                onOpenOverlaySettings = { FsiScheduler.openOverlaySettings(context) },
                onOpenFullScreenIntentSettings = { FsiScheduler.openFullScreenIntentSettings(context) },
                onOpenExactAlarmSettings = { FsiScheduler.openExactAlarmSettings(context) },
              )
            }
          }
          AndroidSettingsCategory.ACCOUNT_PRO -> {
            item {
              SettingsCloudAccountCard(
                onSettingsRestored = { viewModel.refreshEnvironment() },
                onOpenBugReport = {
                  viewModel.openBugReport(uiState.telemetry.hasPendingCrash)
                },
                onOpenProPlans = {
                  highlightedProFeature = null
                  showProUpgrade = true
                },
                onToast = ::showToastMessage,
              )
            }
            if (proStatus.isAdmin) {
              item {
                OutlinedCard(
                  shape = RoundedCornerShape(18.dp),
                  colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface),
                  border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)),
                  modifier = Modifier.fillMaxWidth().testTag("android_settings_admin_card"),
                ) {
                  Row(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                  ) {
                    Icon(
                      imageVector = Icons.Outlined.AdminPanelSettings,
                      contentDescription = "Admin console",
                      tint = MaterialTheme.colorScheme.primary,
                    )
                    Column(modifier = Modifier.weight(1f)) {
                      Text(
                        text = "Admin Console",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                      )
                      Text(
                        text = "Active devices, plans & Mobile Money proofs",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                      )
                    }
                    Button(
                      onClick = { showAdminConsole = true },
                      modifier = Modifier.heightIn(min = 48.dp).testTag("android_settings_open_admin_btn"),
                    ) {
                      Text("Open")
                    }
                  }
                }
              }
            }
          }
          AndroidSettingsCategory.ABOUT_UPDATES -> {
            item {
              AppUpgradeHealthCard(
                snapshot = upgradeStatus,
                updateCheckState = updateCheckState,
                downloadState = updateDownloadState,
                onDownloadAvailableUpdate = { avail -> AppUpdateChecker.startOneTapUpdate(context, avail) },
                onCheckForUpdates = { AppUpdateChecker.checkInBackgroundIfDue(context, force = true) },
                onOpenDetails = {
                  pendingCheckTargetCode = null
                  pendingCheckTargetSha1 = null
                  showUpgradeDetails = true
                },
                onCopySha1 = { sha1 -> copyText("App SHA-1", sha1) },
              )
            }
            item {
              AboutReleaseCard(
                onReplayWalkthrough = {
                  showAndroidSettings = false
                  viewModel.openWalkthroughReplay()
                },
              )
            }
            item {
              DeveloperContactCard(
                onOpenUrl = ::openExternalUrl,
                onCopyText = ::copyText,
              )
            }
            item {
              SetupInstructionsCard(
                expanded = uiState.showSetupGuide,
                activeUrl = uiState.activeDisplayUrl,
                onToggle = { viewModel.toggleSetupGuide() },
              )
            }
          }
        }
      }
    }

    if (uiState.showLaunchSplash) {
      LogoDrawSplashOverlay(
        onFinished = { viewModel.finishLaunchSplash() },
      )
    }
    if (showAllPermissions) {
      AllPermissionsScreen(
        onBack = { showAllPermissions = false },
      )
    }
    if (showPrivacyCenter) {
      PrivacyPermissionsCenterScreen(
        runtime = uiState.runtime,
        onBack = { showPrivacyCenter = false },
        onOpenStorageSettings = ::requestStorageAccess,
        onOpenNotificationSettings = ::requestNotificationAccess,
        onOpenNotificationListenerSettings = ::openNotificationListenerSettings,
        onOpenAccessibilitySettings = ::openAccessibilitySettings,
        onOpenSmsSettings = ::requestSmsPermissions,
        onOpenLocationSettings = ::requestLocationPermissions,
        onOpenWriteSettings = ::openWriteSettings,
        onOpenCameraSettings = ::requestCameraAccess,
        onOpenPhoneSettings = {
          runCatching {
            val intent =
              Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", context.packageName, null),
              )
            context.startActivity(intent)
          }
        },
        onCopySummary = { summary ->
          copyText("Privacy Summary", summary)
        },
      )
    }
    if (showTrustedDevicesDialog) {
      HubClientsHistoryDialog(
        activeConnections = uiState.runtime.activeConnections,
        clients = uiState.runtime.clientHistory,
        blockedIps = uiState.blockedClientIps,
        onToggleBlockIp = { ip, shouldBlock ->
          val (_, msg) =
            if (shouldBlock) viewModel.blockClientIp(ip)
            else viewModel.unblockClientIp(ip)
          if (msg.isNotBlank()) showToastMessage(msg)
        },
        onClearHistory = { ServerRuntimeBus.clearClientHistory() },
        onDismiss = { showTrustedDevicesDialog = false },
        trustedDevices = trustedDevices,
        onRenameDevice = { devId, label ->
          val (_, msg) = TrustedDeviceManager.renameDevice(context, devId, label)
          showToastMessage(msg)
        },
        onSetDeviceRole = { devId, role ->
          val (_, msg) = TrustedDeviceManager.setDeviceRole(context, devId, role)
          showToastMessage(msg)
        },
        onRevokeDeviceSession = { devId ->
          val (_, msg) = TrustedDeviceManager.revokeDeviceSession(context, devId)
          showToastMessage(msg)
        },
        onToggleBlockDevice = { devId, shouldBlock ->
          val (_, msg) = TrustedDeviceManager.setDeviceBlocked(context, devId, shouldBlock)
          showToastMessage(msg)
        },
        onForgetDevice = { devId ->
          val (_, msg) = TrustedDeviceManager.forgetDevice(context, devId)
          showToastMessage(msg)
        },
      )
    }

    if (showFeatureSearch) {
      FeatureSearchDialog(
        geminiEnabled = uiState.settings.geminiEnabled,
        onSelectEntry = { entry ->
          when (val dest = entry.destination) {
            is SpotlightDestination.MainTab -> {
              currentTab = AppTab.SETTINGS
              if (dest.tabKey == FsiScheduler.TAB_SETTINGS_SECURITY) {
                settingsSubTab = SettingsSubTab.SECURITY
              } else {
                settingsSubTab = SettingsSubTab.SERVER
              }
              if (dest.settingsFilter.isNotBlank()) {
                settingsFilterQuery = dest.settingsFilter
              }
            }
            is SpotlightDestination.HubFeature -> {
              val hubIntent = Intent(context, ServerHubActivity::class.java).apply {
                putExtra(com.example.lanfilebox.hub.AppIntentRouter.EXTRA_HUB_FEATURE, dest.featureKey)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
              }
              context.startActivity(hubIntent)
            }
            is SpotlightDestination.Action -> {
              when (dest.actionId) {
                FeatureSpotlightCatalog.ACTION_UNIFIED_TRANSFERS -> showUnifiedTransfers = true
                FeatureSpotlightCatalog.ACTION_PRO_UPGRADE -> showProUpgrade = true
                FeatureSpotlightCatalog.ACTION_DIAGNOSTICS_VIEWER -> showDiagnosticsViewer = true
                FeatureSpotlightCatalog.ACTION_PRIVACY_CENTER -> showPrivacyCenter = true
              }
            }
          }
        },
        onDismiss = { showFeatureSearch = false },
      )
    }

    if (showUnifiedTransfers) {
      UnifiedTransferDialog(
        rootDir = File(uiState.settings.rootPath),
        onDismiss = { showUnifiedTransfers = false },
      )
    }

    if (showProUpgrade) {
      ProUpgradeDialog(
        highlightedFeature = highlightedProFeature,
        isIntroPresentation = isIntroPaywall,
        onOpenAdminConsole =
          if (proStatus.isAdmin) {
            {
              showProUpgrade = false
              isIntroPaywall = false
              showAdminConsole = true
            }
          } else null,
        onOpenCloudSettings = {
          currentTab = AppTab.SETTINGS
          settingsSubTab = SettingsSubTab.SERVER
        },
        onDismiss = {
          showProUpgrade = false
          isIntroPaywall = false
          highlightedProFeature = null
        },
      )
    }

    if (showAccentPicker) {
      AccentColorPickerDialog(
        initialAccentHex = accentHex,
        onApply = { chosenHex ->
          ServerPreferences(context).setAccentColorHex(chosenHex)
          showAccentPicker = false
          showToastMessage(
            if (chosenHex != null) "Accent $chosenHex synced to app & Web UI"
            else "Accent reset to default"
          )
        },
        onDismiss = { showAccentPicker = false },
      )
    }

    if (showAdminConsole && proStatus.isAdmin) {
      AdminConsoleDialog(onDismiss = { showAdminConsole = false })
    }

    if (showDiagnosticsViewer) {
      DiagnosticsViewerDialog(
        snapshot = uiState.telemetry,
        runtime = uiState.runtime,
        onCopyDiagnostics = { summary -> copyText("Redacted Diagnostics", summary) },
        onOpenBugReport = { includeCrash -> viewModel.openBugReport(includeCrash) },
        onDismiss = { showDiagnosticsViewer = false },
      )
    }

    if (showUpgradeDetails) {
      AppUpgradeDetailsDialog(
        snapshot = upgradeStatus,
        initialTargetCode = pendingCheckTargetCode,
        initialTargetSha1 = pendingCheckTargetSha1,
        onCopyText = ::copyText,
        onOpenAppInfo = { AppUpgradeManager.openAppInfoSettings(context) },
        onDismiss = {
          showUpgradeDetails = false
          pendingCheckTargetCode = null
          pendingCheckTargetSha1 = null
        },
      )
    }
  }
}
