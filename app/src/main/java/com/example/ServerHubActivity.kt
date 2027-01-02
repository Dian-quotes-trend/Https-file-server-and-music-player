package com.example

import android.annotation.SuppressLint
import android.app.KeyguardManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.net.http.SslError
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.webkit.ConsoleMessage
import android.webkit.CookieManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.SslErrorHandler
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.AccessAlarm
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.BatteryStd
import androidx.compose.material.icons.outlined.BrightnessHigh
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.Casino
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.FlashlightOff
import androidx.compose.material.icons.outlined.FlashlightOn
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.PowerSettingsNew
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.ScreenLockPortrait
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.outlined.Vibration
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material.icons.outlined.WifiTethering
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.lanfilebox.BiometricUnlockHelper
import com.example.lanfilebox.HostAudioManager
import com.example.lanfilebox.HostDisplayManager
import com.example.lanfilebox.HostNotificationManager
import com.example.lanfilebox.HostPlaybackState
import com.example.lanfilebox.HostUtilitiesManager
import com.example.lanfilebox.IpBlocklistManager
import com.example.lanfilebox.TrustedDeviceManager
import com.example.lanfilebox.hub.BrowserDownloadManager
import com.example.lanfilebox.hub.BrowserDownloadStatus
import com.example.lanfilebox.hub.HubLayoutPrefs
import com.example.lanfilebox.hub.HubSessionLockManager
import com.example.ui.hub.HubFloatingAssistantOverlay
import com.example.ui.hub.ServerHubAssistantScreen
import com.example.lanfilebox.hub.HubLocalMediaInterceptor
import com.example.lanfilebox.whatsapp.WhatsAppApiClient
import com.example.lanfilebox.whatsapp.WhatsAppNotificationHelper
import com.example.ui.hub.HubClientsHistoryDialog
import com.example.ui.hub.HubFsiRulesDialog
import com.example.ui.attachWebViewMouseNavigation
import com.example.ui.mouseBackForwardNavigation
import com.example.ui.mouseDragToScroll
import com.example.ui.hub.HubPinPromptDialog
import com.example.ui.hub.HubQrCodeDialog
import com.example.ui.hub.ServerHubAlertsScreen
import com.example.ui.hub.ServerHubBrowserScreen
import com.example.ui.hub.ServerHubChessScreen
import com.example.ui.hub.ServerHubFilesScreen
import com.example.ui.hub.ServerHubLudoScreen
import com.example.ui.hub.ServerHubMessagesScreen
import com.example.ui.hub.ServerHubPhoneScreen
import com.example.ui.hub.ServerHubQuickControlsScreen
import com.example.ui.hub.ServerHubTouchScreen
import com.example.ui.hub.FsiFileChooserRequest
import com.example.lanfilebox.hub.WifiDirectShareManager
import com.example.lanfilebox.hub.WifiDirectTransferStatus
import com.example.ui.hub.InAppFsiFileSelectorDialog
import com.example.ui.AllPermissionsScreen
import com.example.ui.AppsEntryCard
import com.example.ui.MobileAppsLauncherScreen
import com.example.ui.hub.ServerHubSettingsScreen
import com.example.ui.hub.ServerHubWebAppScreen
import com.example.ui.hub.ServerHubWhatsAppScreen
import com.example.ui.hub.ServerHubWifiDirectScreen
import com.example.AppsLauncherPrefsBus
import com.example.lanfilebox.hub.MobileAppAction
import com.example.lanfilebox.hub.MobileAppCategory
import com.example.lanfilebox.hub.MobileAppItem
import com.example.lanfilebox.hub.MobileAppsCatalog
import com.example.ui.FeatureSearchDialog
import com.example.ui.UnifiedTransferDialog
import com.example.ui.ProUpgradeDialog
import com.example.ui.TrialRetentionBanner
import com.example.ui.DiagnosticsViewerDialog
import com.example.lanfilebox.FeatureSpotlightCatalog
import com.example.lanfilebox.SpotlightDestination
import com.example.lanfilebox.TelemetryAndReportManager
import com.example.lanfilebox.hub.AppIntentRouter
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.ColorLens
import com.example.lanfilebox.AccentColorBus
import com.example.lanfilebox.AccentColorEngine
import com.example.lanfilebox.cloud.ProEntitlementManager
import com.example.lanfilebox.cloud.ProFeature
import com.example.lanfilebox.cloud.ProStatusSnapshot
import com.example.lanfilebox.AppUpdateCheckState
import com.example.lanfilebox.AppUpdateChecker
import com.example.lanfilebox.AppUpdateDownloadState
import com.example.lanfilebox.AppUpgradeManager
import com.example.ui.AccentColorPickerDialog
import com.example.ui.AdminConsoleDialog
import com.example.ui.AppUpgradeDetailsDialog
import com.example.ui.AvailableAppUpdateBanner
import com.example.ui.PaywallPromptSession
import com.example.ui.ProLockBadge
import com.example.ui.theme.ServerHubTheme
import com.example.ui.theme.ServerHubThemeOptions
import java.io.File
import java.net.NetworkInterface
import java.util.Locale
import kotlinx.coroutines.delay

private data class ActiveWebAppSession(
  val id: String,
  val title: String,
  val initialUrl: String,
  val accentColor: Long,
)

/**
 * Standalone full-screen lock-screen Server Hub.
 * Renders a lightweight native Jetpack Compose status/control screen first with zero
 * WebView allocation, and lazily creates the embedded ES5 Web UI WebView only when tapped.
 */
class ServerHubActivity : ComponentActivity() {

  private val requestedFeatureKeyState = mutableStateOf<String?>(null)
  private val requestedBrowserUrlState = mutableStateOf<String?>(null)
  private val requestedWebAppIdState = mutableStateOf<String?>(null)
  private val requestedWebAppTitleState = mutableStateOf<String?>(null)
  private val requestedWebAppAccentState = mutableStateOf<Long?>(null)
  private val requestedFeatureNonceState = mutableIntStateOf(0)

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    configureLockScreenWindow()
    enableEdgeToEdge()
    applyIncomingFeatureIntent(intent)
    AccentColorBus.update(ServerPreferences(applicationContext).getAccentColorHex())
    setContent {
      val prefs = remember(this) { ServerPreferences(this) }
      var hubThemePreset by remember { mutableStateOf(prefs.getHubThemePreset()) }
      val accentHex by AccentColorBus.accentHex.collectAsStateWithLifecycle()
      ServerHubTheme(preset = hubThemePreset, accentHex = accentHex) {
        ServerHubScreen(
          currentThemePreset = hubThemePreset,
          initialFeatureKey = requestedFeatureKeyState.value,
          initialBrowserUrl = requestedBrowserUrlState.value,
          initialWebAppId = requestedWebAppIdState.value,
          initialWebAppTitle = requestedWebAppTitleState.value,
          initialWebAppAccent = requestedWebAppAccentState.value,
          initialFeatureNonce = requestedFeatureNonceState.intValue,
          onInitialFeatureHandled = {
            requestedFeatureKeyState.value = null
            requestedBrowserUrlState.value = null
            requestedWebAppIdState.value = null
            requestedWebAppTitleState.value = null
            requestedWebAppAccentState.value = null
          },
          onThemePresetChanged = { preset ->
            prefs.setHubThemePreset(preset)
            hubThemePreset = preset
          },
          onDismissAndClose = {
            HubSessionLockManager.onHubClosedOrStopped(this)
            FsiScheduler.dismissCurrent(this)
            finish()
          },
          onSnoozeAndClose = {
            HubSessionLockManager.onHubClosedOrStopped(this)
            FsiScheduler.snooze(this)
            finish()
          },
          onOpenMainDestination = { tab ->
            openMainActivityWithUnlock(tab)
          },
          onOpenMusicPlayer = {
            startActivity(Intent(this, MusicPlayerActivity::class.java))
          },
        )
      }
    }
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    applyIncomingFeatureIntent(intent)
  }

  private fun applyIncomingFeatureIntent(intent: Intent?) {
    val feature = intent?.getStringExtra(com.example.lanfilebox.hub.AppIntentRouter.EXTRA_HUB_FEATURE)
    if (!feature.isNullOrBlank()) {
      requestedFeatureKeyState.value = feature
      requestedBrowserUrlState.value =
        com.example.lanfilebox.hub.AppIntentRouter.sanitizeWebUrl(
          intent.getStringExtra(com.example.lanfilebox.hub.AppIntentRouter.EXTRA_HUB_BROWSER_URL),
        )
      requestedWebAppIdState.value =
        intent.getStringExtra(com.example.lanfilebox.hub.AppIntentRouter.EXTRA_WEB_APP_ID)
      requestedWebAppTitleState.value =
        intent.getStringExtra(com.example.lanfilebox.hub.AppIntentRouter.EXTRA_WEB_APP_TITLE)
      requestedWebAppAccentState.value =
        if (intent.hasExtra(com.example.lanfilebox.hub.AppIntentRouter.EXTRA_WEB_APP_ACCENT)) {
          intent.getLongExtra(com.example.lanfilebox.hub.AppIntentRouter.EXTRA_WEB_APP_ACCENT, 0xFF2563EB)
        } else {
          null
        }
      requestedFeatureNonceState.intValue += 1
    }
  }

  override fun onResume() {
    super.onResume()
    FsiScheduler.isHubVisible = true
    FsiScheduler.dismissCurrent(this)
    com.example.lanfilebox.hub.FloatingHubBubbleManager.setHubVisible(this, true)
    HubSessionLockManager.onHubResumed(this, ServerPreferences(applicationContext).getAuthEpoch())
  }

  override fun onPause() {
    FsiScheduler.isHubVisible = false
    com.example.lanfilebox.hub.FloatingHubBubbleManager.setHubVisible(this, false)
    super.onPause()
  }

  override fun onStop() {
    HubSessionLockManager.onHubClosedOrStopped(this)
    super.onStop()
  }

  @Suppress("DEPRECATION")
  private fun configureLockScreenWindow() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
      setShowWhenLocked(true)
      setTurnScreenOn(true)
    } else {
      window.addFlags(
        WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
          WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
      )
    }
  }

  private fun openMainActivityWithUnlock(tab: String) {
    val launchMain = {
      val intent =
        Intent(this, MainActivity::class.java).apply {
          flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
          putExtra(FsiScheduler.EXTRA_SKIP_HUB, true)
          putExtra(FsiScheduler.EXTRA_OPEN_TAB, tab)
        }
      startActivity(intent)
      finish()
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val km = getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
      if (km?.isKeyguardLocked == true) {
        km.requestDismissKeyguard(
          this,
          object : KeyguardManager.KeyguardDismissCallback() {
            override fun onDismissSucceeded() {
              launchMain()
            }

            override fun onDismissCancelled() {
              // Stay on hub if user cancels unlock
            }

            override fun onDismissError() {
              launchMain()
            }
          },
        )
        return
      }
    }
    launchMain()
  }
}

private data class NetworkDisplayInfo(
  val title: String,
  val subtitle: String,
)

private data class PendingProtectedAction(
  val label: String,
  val onAuthorized: () -> Unit,
)

@Composable
private fun ServerHubScreen(
  currentThemePreset: String,
  initialFeatureKey: String? = null,
  initialBrowserUrl: String? = null,
  initialWebAppId: String? = null,
  initialWebAppTitle: String? = null,
  initialWebAppAccent: Long? = null,
  initialFeatureNonce: Int = 0,
  onInitialFeatureHandled: () -> Unit = {},
  onThemePresetChanged: (String) -> Unit,
  onDismissAndClose: () -> Unit,
  onSnoozeAndClose: () -> Unit,
  onOpenMainDestination: (String) -> Unit,
  onOpenMusicPlayer: () -> Unit = {},
) {
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current
  val prefs = remember(context) { ServerPreferences(context) }
  val statsProvider = remember(context) { DeviceStatsProvider(context) }

  val runtime by ServerRuntimeBus.state.collectAsStateWithLifecycle()
  val audioState by HostAudioManager.statusState.collectAsStateWithLifecycle()
  val utilityState by HostUtilitiesManager.statusState.collectAsStateWithLifecycle()
  val waBridgeState by WhatsAppApiClient.state.collectAsStateWithLifecycle()
  val waUnreadCount by WhatsAppNotificationHelper.unreadCount.collectAsStateWithLifecycle()
  val downloads by BrowserDownloadManager.downloads.collectAsStateWithLifecycle()
  val notifSnapshot by HostNotificationManager.state.collectAsStateWithLifecycle()
  val wifiDirectState by WifiDirectShareManager.state.collectAsStateWithLifecycle()
  val activeDownloadCount = downloads.count { it.status == BrowserDownloadStatus.DOWNLOADING }

  var stats by remember { mutableStateOf(statsProvider.getStats(prefs.getRootDirectory())) }
  val isPowerSaveMode =
    remember(stats.batteryPercent, stats.isCharging) {
      val pm = context.getSystemService(Context.POWER_SERVICE) as? android.os.PowerManager
      runCatching { pm?.isPowerSaveMode == true }.getOrDefault(false)
    }
  var networkInfo by remember { mutableStateOf(readNetworkDisplayInfo(context, stats)) }
  var displayStatus by remember { mutableStateOf(HostDisplayManager.getStatus(context)) }
  var fsiRules by remember { mutableStateOf(FsiScheduler.getRules(context)) }
  var pauseReason by remember { mutableStateOf(FsiScheduler.getCurrentPauseReason(context)) }
  var selectedInterval by remember { mutableIntStateOf(fsiRules.intervalMinutes) }
  var nextTriggerMs by remember { mutableLongStateOf(FsiScheduler.getNextTriggerTimeMs(context)) }
  var canFullScreenIntent by remember { mutableStateOf(FsiScheduler.canUseFullScreenIntent(context)) }
  var canExactAlarm by remember { mutableStateOf(FsiScheduler.canScheduleExactAlarms(context)) }
  var copiedFeedback by remember { mutableStateOf(false) }
  var quickControlNotice by remember { mutableStateOf<String?>(null) }
  var showWebUi by remember { mutableStateOf(false) }
  var hasCreatedWebUi by remember { mutableStateOf(false) }
  var webRouteUrl by remember { mutableStateOf("") }
  var webRouteNonce by remember { mutableIntStateOf(0) }
  var lastRequestedWebRoute by remember { mutableStateOf<String?>(null) }
  var showChess by remember { mutableStateOf(false) }
  var showLudo by remember { mutableStateOf(false) }
  var showWebBrowser by remember { mutableStateOf(false) }
  var browserInitialUrl by remember { mutableStateOf<String?>(null) }
  var showFilesBrowser by remember { mutableStateOf(false) }
  var filesInitialPath by remember { mutableStateOf("/") }
  var filesInitialShowBreakdown by remember { mutableStateOf(false) }
  var showPhoneDialer by remember { mutableStateOf(false) }
  var showQuickControls by remember { mutableStateOf(false) }
  var showAlerts by remember { mutableStateOf(false) }
  var showMessages by remember { mutableStateOf(false) }
  var showTouch by remember { mutableStateOf(false) }
  var showWhatsApp by remember { mutableStateOf(false) }
  var showAssistant by remember { mutableStateOf(false) }
  var showWifiDirect by remember { mutableStateOf(false) }
  var showCustomizeDialog by remember { mutableStateOf(false) }
  var showFeatureSearch by remember { mutableStateOf(false) }
  var showUnifiedTransfers by remember { mutableStateOf(false) }
  var showProUpgrade by remember { mutableStateOf(false) }
  var isIntroPaywall by remember { mutableStateOf(false) }
  var highlightedProFeature by remember { mutableStateOf<ProFeature?>(null) }
  var showAccentPicker by remember { mutableStateOf(false) }
  var showAdminConsole by remember { mutableStateOf(false) }
  var showDiagnosticsViewer by remember { mutableStateOf(false) }
  var showAppsLauncher by remember { mutableStateOf(false) }
  var startAppsInEditMode by remember { mutableStateOf(false) }
  var returnToAppsOnBack by remember { mutableStateOf(false) }
  var activeWebApp by remember { mutableStateOf<ActiveWebAppSession?>(null) }
  var showFullSettings by remember { mutableStateOf(false) }
  var showAllPermissions by remember { mutableStateOf(false) }
  val appsLauncherPrefs by AppsLauncherPrefsBus.state.collectAsStateWithLifecycle()
  val combinedCatalog = remember(appsLauncherPrefs.customApps) {
    MobileAppsCatalog.combinedCatalog(appsLauncherPrefs.customApps)
  }
  val orderedLauncherApps = remember(appsLauncherPrefs.orderedAppIds, appsLauncherPrefs.customApps) {
    MobileAppsCatalog.orderedAllApps(appsLauncherPrefs.orderedAppIds, appsLauncherPrefs.customApps)
  }
  val dockLauncherApps = remember(appsLauncherPrefs.dockAppIds, combinedCatalog) {
    MobileAppsCatalog.resolvedDockApps(appsLauncherPrefs.dockAppIds, combinedCatalog)
  }
  val recentSwitcherApps = remember(appsLauncherPrefs.recentAppIds, dockLauncherApps, combinedCatalog) {
    val byId = combinedCatalog.associateBy { it.id }
    val recents = appsLauncherPrefs.recentAppIds.mapNotNull { byId[it] }
    (recents + dockLauncherApps).distinctBy { it.id }.take(6)
  }
  val accentHex by AccentColorBus.accentHex.collectAsStateWithLifecycle()
  val proStatusFlow = remember(context) { ProEntitlementManager.observeStatus(context) }
  val proStatus by proStatusFlow.collectAsStateWithLifecycle(initialValue = ProStatusSnapshot())
  val billingConfig by com.example.lanfilebox.cloud.BillingConfigManager.config.collectAsStateWithLifecycle()
  var trialNudgeDismissVersion by remember { mutableIntStateOf(0) }
  val trialRetentionPrompt = remember(proStatus, trialNudgeDismissVersion) {
    val prompt = ProEntitlementManager.evaluateTrialRetentionPrompt(proStatus)
    if (prompt != null && !prefs.isTrialNudgeDismissed(prompt.expiresAtMs, prompt.isExpiredStage)) {
      prompt
    } else {
      null
    }
  }
  val latestProStatus by rememberUpdatedState(proStatus)
  val upgradeStatus by AppUpgradeManager.status.collectAsStateWithLifecycle()
  val updateCheckState by AppUpdateChecker.state.collectAsStateWithLifecycle()
  val updateDownloadState by AppUpdateChecker.downloadState.collectAsStateWithLifecycle()
  var showUpgradeDetails by remember { mutableStateOf(false) }
  var pendingCheckTargetCode by remember { mutableStateOf<Int?>(null) }
  var pendingCheckTargetSha1 by remember { mutableStateOf<String?>(null) }
  LaunchedEffect(Unit) {
    AppUpdateChecker.checkInBackgroundIfDue(context)
    AppUpdateChecker.refreshInstallPermissionIfPending(context)
  }
  LaunchedEffect(Unit) {
    prefs.syncAppsLauncherPrefsBus()
    com.example.lanfilebox.cloud.BillingConfigManager.init(context)
    if (!PaywallPromptSession.autoPromptAttempted) {
      PaywallPromptSession.autoPromptAttempted = true
      delay(950L)
      val currentPro = latestProStatus
      if (!currentPro.isPro && !currentPro.isAdmin) {
        val firstTime = !prefs.hasSeenIntroPaywall()
        if (prefs.recordLaunchAndShouldShowPaywall(isPro = false)) {
          isIntroPaywall = firstTime
          highlightedProFeature = null
          showProUpgrade = true
        }
      }
    }
  }
  val blockedIps by IpBlocklistManager.blockedIps.collectAsStateWithLifecycle()
  val trustedDevices by TrustedDeviceManager.devices.collectAsStateWithLifecycle()
  val trimMemoryGen by LanFileBoxApp.trimMemoryGeneration.collectAsStateWithLifecycle()
  var pinnedCardIds by remember(context) { mutableStateOf(HubLayoutPrefs.getPinnedIds(context)) }
  var orderedCardIds by remember(context) { mutableStateOf(HubLayoutPrefs.getOrderedIds(context)) }
  var pinLockActive by remember { mutableStateOf(prefs.isPinLockActive()) }
  val lockStateVersion by HubSessionLockManager.stateVersion.collectAsStateWithLifecycle()
  var hubUnlocked by remember {
    mutableStateOf(
      !prefs.isPinLockActive() || HubSessionLockManager.isUnlocked(context, prefs.getAuthEpoch()),
    )
  }
  var pinSessionAuthorized by remember { mutableStateOf(hubUnlocked && prefs.isPinLockActive()) }
  var showQrDialog by remember { mutableStateOf(false) }
  var showClientsDialog by remember { mutableStateOf(false) }
  var showRulesDialog by remember { mutableStateOf(false) }
  var pendingPinAction by remember { mutableStateOf<PendingProtectedAction?>(null) }
  var failedPinAttempts by remember { mutableIntStateOf(0) }
  var pinLockoutUntilMs by remember { mutableLongStateOf(0L) }
  var pinError by remember { mutableStateOf<String?>(null) }
  var lockGateNonce by remember { mutableIntStateOf(0) }

  fun syncSessionLockState(forceCheck: Boolean = false) {
    val active = prefs.isPinLockActive()
    pinLockActive = active
    val epoch = prefs.getAuthEpoch()
    val unlocked = !active || HubSessionLockManager.isUnlocked(context, epoch)
    if (hubUnlocked && !unlocked) {
      lockGateNonce += 1
    } else if (forceCheck && !unlocked) {
      lockGateNonce += 1
    }
    hubUnlocked = unlocked
    pinSessionAuthorized = unlocked && active
  }

  // Track PIN setup changes inside Hub Settings without locking the user mid-session
  var pinActiveBeforeSettings by remember { mutableStateOf(prefs.isPinLockActive()) }
  LaunchedEffect(showFullSettings) {
    if (showFullSettings) {
      pinActiveBeforeSettings = prefs.isPinLockActive()
    } else {
      val activeNow = prefs.isPinLockActive()
      if (activeNow && hubUnlocked) {
        // User just configured or toggled PIN while already unlocked inside Settings
        HubSessionLockManager.markUnlocked(context, prefs.getAuthEpoch())
      } else if (!activeNow && pinActiveBeforeSettings) {
        HubSessionLockManager.lockNow(context)
      }
      syncSessionLockState()
    }
  }

  LaunchedEffect(lockStateVersion) {
    syncSessionLockState()
  }

  fun refreshSnapshot() {
    val latestStats = statsProvider.getStats(prefs.getRootDirectory())
    stats = latestStats
    networkInfo = readNetworkDisplayInfo(context, latestStats)
    displayStatus = HostDisplayManager.getStatus(context)
    val latestRules = FsiScheduler.getRules(context)
    fsiRules = latestRules
    selectedInterval = latestRules.intervalMinutes
    pauseReason = FsiScheduler.getCurrentPauseReason(context)
    nextTriggerMs = FsiScheduler.getNextTriggerTimeMs(context)
    canFullScreenIntent = FsiScheduler.canUseFullScreenIntent(context)
    canExactAlarm = FsiScheduler.canScheduleExactAlarms(context)
    HostUtilitiesManager.refreshStatus(context)
  }

  DisposableEffect(lifecycleOwner) {
    HostUtilitiesManager.init(context)
    BrowserDownloadManager.init(context)
    IpBlocklistManager.init(context)
    TrustedDeviceManager.init(context)
    HostNotificationManager.refreshSnapshot(context)
    val observer = LifecycleEventObserver { _, event ->
      when (event) {
        Lifecycle.Event.ON_RESUME -> {
          refreshSnapshot()
          AppUpdateChecker.refreshInstallPermissionIfPending(context)
          val active = prefs.isPinLockActive()
          pinLockActive = active
          val unlocked = !active || HubSessionLockManager.onHubResumed(context, prefs.getAuthEpoch())
          if (!unlocked && hubUnlocked) lockGateNonce += 1
          hubUnlocked = unlocked
          pinSessionAuthorized = unlocked && active
        }
        Lifecycle.Event.ON_STOP -> {
          HubSessionLockManager.onHubClosedOrStopped(context)
        }
        else -> Unit
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
  }

  // Live lightweight polling only while hub is open and showing native home view
  LaunchedEffect(
    hubUnlocked, showWebUi, showChess, showLudo, showWebBrowser, showWhatsApp, showAssistant,
    showWifiDirect, showAppsLauncher, activeWebApp, showFullSettings, showAllPermissions,
    showMessages, showTouch, showFilesBrowser, showPhoneDialer, showQuickControls, showAlerts,
  ) {
    while (
      hubUnlocked &&
      !showWebUi && !showChess && !showLudo && !showWebBrowser && !showWhatsApp &&
      !showAssistant && !showWifiDirect && !showAppsLauncher && activeWebApp == null &&
      !showFullSettings && !showAllPermissions && !showMessages && !showTouch &&
      !showFilesBrowser && !showPhoneDialer && !showQuickControls && !showAlerts
    ) {
      refreshSnapshot()
      delay(3_000L)
    }
  }

  // Release idle hidden Web UI WebView after 45s or immediately on system low-memory trim
  LaunchedEffect(showWebUi, hasCreatedWebUi) {
    if (hasCreatedWebUi && !showWebUi) {
      delay(45_000L)
      if (!showWebUi) {
        hasCreatedWebUi = false
        lastRequestedWebRoute = null
      }
    }
  }

  LaunchedEffect(trimMemoryGen) {
    if (trimMemoryGen > 0L && hasCreatedWebUi && !showWebUi) {
      hasCreatedWebUi = false
      lastRequestedWebRoute = null
    }
  }

  LaunchedEffect(copiedFeedback) {
    if (copiedFeedback) {
      delay(2_000L)
      copiedFeedback = false
    }
  }

  LaunchedEffect(quickControlNotice) {
    if (quickControlNotice != null) {
      delay(3_500L)
      quickControlNotice = null
    }
  }

  fun exitSubScreenToOrigin(clear: () -> Unit) {
    clear()
    if (returnToAppsOnBack) {
      returnToAppsOnBack = false
      showAppsLauncher = true
    }
  }

  BackHandler(enabled = showChess) {
    exitSubScreenToOrigin { showChess = false }
  }

  BackHandler(enabled = showLudo) {
    exitSubScreenToOrigin { showLudo = false }
  }

  val isRunning = runtime.status == ServerStatus.RUNNING
  val isStarting = runtime.status == ServerStatus.STARTING
  val isHttps = if (isRunning) runtime.httpsActive else prefs.isHttpsEnabled()
  val activeScheme = if (isHttps) "https" else "http"
  val activePort =
    when {
      isRunning -> runtime.port
      prefs.isHttpsEnabled() -> prefs.getHttpsPort()
      else -> prefs.getPort()
    }
  val displayIp =
    remember(runtime.primaryIp, runtime.status, stats.wifiConnected) {
      when {
        isRunning && runtime.primaryIp != "0.0.0.0" && runtime.primaryIp.isNotBlank() ->
          runtime.primaryIp
        else -> NetworkUtils.getPrimaryIpv4(context)
      }
    }
  val activeLanUrl = "$activeScheme://$displayIp:$activePort/"
  val loopbackWebUrl = "$activeScheme://127.0.0.1:$activePort/"

  fun copyActiveAddress() {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText("LAN FileBox URL", activeLanUrl))
    copiedFeedback = true
  }

  fun toggleServer() {
    if (isRunning || isStarting) {
      ServerRuntimeBus.update { it.copy(stoppedByUser = true) }
      HttpFileServerService.stopService(context)
    } else {
      ServerRuntimeBus.update { it.copy(stoppedByUser = false) }
      HttpFileServerService.startFromHub(context)
    }
  }

  fun runSensitiveAction(label: String, action: () -> Unit) {
    val authEpoch = prefs.getAuthEpoch()
    if (!prefs.isPinLockActive() || HubSessionLockManager.isUnlocked(context, authEpoch)) {
      hubUnlocked = true
      action()
      return
    }
    hubUnlocked = false
    pinSessionAuthorized = false
    pinError = null
    pendingPinAction = PendingProtectedAction(label = label) {
      HubSessionLockManager.markUnlocked(context, prefs.getAuthEpoch())
      hubUnlocked = true
      pinSessionAuthorized = true
      action()
    }
  }

  fun openAuthorizedWebRoute(targetUrl: String) {
    if (prefs.isPinLockActive()) {
      pinSessionAuthorized = true
      HubSessionLockManager.markUnlocked(context, prefs.getAuthEpoch())
      hubUnlocked = true
      runCatching {
        val token = prefs.createSessionToken()
        val cm = CookieManager.getInstance()
        cm.setAcceptCookie(true)
        val secureAttr = if (isHttps) "; Secure" else ""
        cm.setCookie(loopbackWebUrl, "lanbox_auth=$token; Path=/; HttpOnly; SameSite=Lax$secureAttr")
        cm.flush()
      }
    }
    hasCreatedWebUi = true
    if (lastRequestedWebRoute != targetUrl) {
      lastRequestedWebRoute = targetUrl
      webRouteUrl = targetUrl
      webRouteNonce += 1
    } else if (webRouteUrl.isBlank()) {
      webRouteUrl = targetUrl
      webRouteNonce += 1
    }
    showWebUi = true
  }

  fun clearAllSubScreens() {
    showWebUi = false
    showChess = false
    showLudo = false
    showWebBrowser = false
    browserInitialUrl = null
    showFilesBrowser = false
    showPhoneDialer = false
    showQuickControls = false
    showAlerts = false
    showMessages = false
    showTouch = false
    showWhatsApp = false
    showAssistant = false
    showWifiDirect = false
    showFullSettings = false
    showAllPermissions = false
    activeWebApp = null
  }

  fun launchMobileAppFromFsi(item: MobileAppItem) {
    prefs.recordRecentApp(item.id)
    if (item.category == MobileAppCategory.WEB) {
      val safeUrl =
        when (val action = item.action) {
          is MobileAppAction.OpenHubFeature ->
            AppIntentRouter.sanitizeWebUrl(action.browserUrl)
          else -> null
        }
      if (safeUrl != null) {
        clearAllSubScreens()
        activeWebApp = ActiveWebAppSession(
          id = item.id,
          title = item.label,
          initialUrl = safeUrl,
          accentColor = item.badgeColorStart,
        )
      }
      return
    }
    when (val action = item.action) {
      is MobileAppAction.OpenHubFeature -> {
        when (action.featureKey) {
          AppIntentRouter.FEATURE_HUB -> {
            clearAllSubScreens()
            showAppsLauncher = false
            returnToAppsOnBack = false
          }
          AppIntentRouter.FEATURE_APPS -> {
            clearAllSubScreens()
            startAppsInEditMode = false
            showAppsLauncher = true
          }
          AppIntentRouter.FEATURE_FILES -> {
            runSensitiveAction("Browse Files") {
              clearAllSubScreens()
              showAppsLauncher = false
              returnToAppsOnBack = true
              filesInitialPath = "/"
              showFilesBrowser = true
            }
          }
          AppIntentRouter.FEATURE_BROWSER -> {
            clearAllSubScreens()
            showAppsLauncher = false
            returnToAppsOnBack = true
            browserInitialUrl = AppIntentRouter.sanitizeWebUrl(action.browserUrl)
            showWebBrowser = true
          }
          AppIntentRouter.FEATURE_LUDO -> {
            clearAllSubScreens()
            showAppsLauncher = false
            returnToAppsOnBack = true
            showLudo = true
          }
          AppIntentRouter.FEATURE_CHESS -> {
            clearAllSubScreens()
            showAppsLauncher = false
            returnToAppsOnBack = true
            showChess = true
          }
          AppIntentRouter.FEATURE_WHATSAPP -> {
            runSensitiveAction("WhatsApp") {
              clearAllSubScreens()
              showAppsLauncher = false
              returnToAppsOnBack = true
              showWhatsApp = true
            }
          }
          AppIntentRouter.FEATURE_MESSAGES -> {
            runSensitiveAction("Messages") {
              clearAllSubScreens()
              showAppsLauncher = false
              returnToAppsOnBack = true
              showMessages = true
            }
          }
          AppIntentRouter.FEATURE_ALERTS -> {
            clearAllSubScreens()
            showAppsLauncher = false
            returnToAppsOnBack = true
            showAlerts = true
          }
          AppIntentRouter.FEATURE_QUICK_CONTROLS -> {
            clearAllSubScreens()
            showAppsLauncher = false
            returnToAppsOnBack = true
            showQuickControls = true
          }
          AppIntentRouter.FEATURE_TOUCH -> {
            clearAllSubScreens()
            showAppsLauncher = false
            returnToAppsOnBack = true
            showTouch = true
          }
          AppIntentRouter.FEATURE_PHONE -> {
            runSensitiveAction("Phone & SMS") {
              clearAllSubScreens()
              showAppsLauncher = false
              returnToAppsOnBack = true
              showPhoneDialer = true
            }
          }
          AppIntentRouter.FEATURE_ASSISTANT -> {
            clearAllSubScreens()
            showAppsLauncher = false
            returnToAppsOnBack = true
            showAssistant = true
          }
          AppIntentRouter.FEATURE_WIFI_DIRECT -> {
            runSensitiveAction("Wi-Fi Direct") {
              clearAllSubScreens()
              showAppsLauncher = false
              returnToAppsOnBack = true
              showWifiDirect = true
            }
          }
          AppIntentRouter.FEATURE_SETTINGS -> {
            clearAllSubScreens()
            showAppsLauncher = false
            returnToAppsOnBack = true
            showFullSettings = true
          }
          AppIntentRouter.FEATURE_PERMISSIONS -> {
            clearAllSubScreens()
            showAppsLauncher = false
            returnToAppsOnBack = true
            showAllPermissions = true
          }
        }
      }
      MobileAppAction.OpenMusicPlayer -> {
        onOpenMusicPlayer()
      }
      MobileAppAction.OpenWebUi -> {
        clearAllSubScreens()
        showAppsLauncher = false
        returnToAppsOnBack = true
        openAuthorizedWebRoute(loopbackWebUrl)
      }
      MobileAppAction.OpenAndroidSettings -> {
        clearAllSubScreens()
        showAppsLauncher = false
        returnToAppsOnBack = true
        showFullSettings = true
      }
    }
  }

  LaunchedEffect(initialFeatureNonce, initialFeatureKey) {
    val key = initialFeatureKey ?: return@LaunchedEffect
    if (initialFeatureNonce <= 0) return@LaunchedEffect
    clearAllSubScreens()
    when (key) {
      com.example.lanfilebox.hub.AppIntentRouter.FEATURE_HUB -> {
        showAppsLauncher = false
        returnToAppsOnBack = false
      }
      com.example.lanfilebox.hub.AppIntentRouter.FEATURE_APPS -> {
        startAppsInEditMode = false
        showAppsLauncher = true
      }
      com.example.lanfilebox.hub.AppIntentRouter.FEATURE_WEB_APP -> {
        val safeUrl = com.example.lanfilebox.hub.AppIntentRouter.sanitizeWebUrl(initialBrowserUrl)
        if (safeUrl != null) {
          val resolvedWebId = initialWebAppId?.takeIf { it.isNotBlank() } ?: "webapp"
          if (resolvedWebId != "webapp") {
            prefs.recordRecentApp(resolvedWebId)
          }
          showAppsLauncher = true
          activeWebApp = ActiveWebAppSession(
            id = resolvedWebId,
            title = initialWebAppTitle?.takeIf { it.isNotBlank() } ?: "App",
            initialUrl = safeUrl,
            accentColor = initialWebAppAccent ?: 0xFF2563EB,
          )
        }
      }
      com.example.lanfilebox.hub.AppIntentRouter.FEATURE_SETTINGS -> {
        showFullSettings = true
      }
      com.example.lanfilebox.hub.AppIntentRouter.FEATURE_PERMISSIONS -> {
        showAllPermissions = true
      }
      com.example.lanfilebox.hub.AppIntentRouter.FEATURE_FILES -> {
        runSensitiveAction("Browse Files") {
          filesInitialPath = "/"
          showFilesBrowser = true
        }
      }
      com.example.lanfilebox.hub.AppIntentRouter.FEATURE_BROWSER -> {
        browserInitialUrl = com.example.lanfilebox.hub.AppIntentRouter.sanitizeWebUrl(initialBrowserUrl)
        showWebBrowser = true
      }
      com.example.lanfilebox.hub.AppIntentRouter.FEATURE_LUDO -> showLudo = true
      com.example.lanfilebox.hub.AppIntentRouter.FEATURE_CHESS -> showChess = true
      com.example.lanfilebox.hub.AppIntentRouter.FEATURE_WHATSAPP -> {
        runSensitiveAction("WhatsApp") { showWhatsApp = true }
      }
      com.example.lanfilebox.hub.AppIntentRouter.FEATURE_MESSAGES -> {
        runSensitiveAction("Messages") { showMessages = true }
      }
      com.example.lanfilebox.hub.AppIntentRouter.FEATURE_ALERTS -> showAlerts = true
      com.example.lanfilebox.hub.AppIntentRouter.FEATURE_QUICK_CONTROLS -> showQuickControls = true
      com.example.lanfilebox.hub.AppIntentRouter.FEATURE_TOUCH -> showTouch = true
      com.example.lanfilebox.hub.AppIntentRouter.FEATURE_PHONE -> {
        runSensitiveAction("Phone & SMS") { showPhoneDialer = true }
      }
      com.example.lanfilebox.hub.AppIntentRouter.FEATURE_ASSISTANT -> {
        showAssistant = true
      }
      com.example.lanfilebox.hub.AppIntentRouter.FEATURE_WIFI_DIRECT -> {
        runSensitiveAction("Wi-Fi Direct") { showWifiDirect = true }
      }
    }
    onInitialFeatureHandled()
  }

  // First-launch / post-inactivity Hub lock gate: once unlocked, all Hub features and mini-apps
  // stay unlocked without re-prompting until 30s after Hub closes or the screen turns off.
  if (pinLockActive && !hubUnlocked) {
    ServerHubLockGateOverlay(
      prefs = prefs,
      lockGateNonce = lockGateNonce,
      failedPinAttempts = failedPinAttempts,
      pinLockoutUntilMs = pinLockoutUntilMs,
      pinError = pinError,
      onPinFailure = { failed, lockoutUntil, err ->
        failedPinAttempts = failed
        pinLockoutUntilMs = lockoutUntil
        pinError = err
      },
      onUnlocked = {
        failedPinAttempts = 0
        pinLockoutUntilMs = 0L
        pinError = null
        HubSessionLockManager.markUnlocked(context, prefs.getAuthEpoch())
        hubUnlocked = true
        pinSessionAuthorized = true
      },
      onClose = onDismissAndClose,
    )
    return
  }

  val webAppActive = activeWebApp
  if (webAppActive != null) {
    ServerHubWebAppScreen(
      appTitle = webAppActive.title,
      initialUrl = webAppActive.initialUrl,
      accentColor = Color(webAppActive.accentColor),
      onBackToApps = {
        activeWebApp = null
        showAppsLauncher = true
      },
      appId = webAppActive.id,
      rememberedUrl = prefs.getLastWebAppUrl(webAppActive.id),
      recentApps = recentSwitcherApps,
      onPersistLastUrl = { visitedUrl ->
        prefs.saveLastWebAppUrl(webAppActive.id, visitedUrl)
      },
      onClearLastUrl = {
        prefs.clearLastWebAppUrl(webAppActive.id)
      },
      onSwitchApp = { nextItem ->
        activeWebApp = null
        launchMobileAppFromFsi(nextItem)
      },
      onCloseToHub = {
        activeWebApp = null
        showAppsLauncher = false
        returnToAppsOnBack = false
      },
    )
    return
  }

  if (showAllPermissions) {
    AllPermissionsScreen(onBack = { exitSubScreenToOrigin { showAllPermissions = false } })
    return
  }

  // Sub-screens that don't rely on Settings/Launcher global dialogs can still return early below

  if (showChess) {
    ServerHubChessScreen(onBackToHub = { exitSubScreenToOrigin { showChess = false } })
    return
  }

  if (showLudo) {
    ServerHubLudoScreen(onBackToHub = { exitSubScreenToOrigin { showLudo = false } })
    return
  }

  if (showFilesBrowser) {
    ServerHubFilesScreen(
      activeLanBaseUrl = activeLanUrl,
      initialRelativePath = filesInitialPath,
      initialShowBreakdown = filesInitialShowBreakdown,
      isPro = proStatus.hasFeature(ProFeature.FILE_VIEWER),
      onRequirePro = { feat ->
        highlightedProFeature = feat
        showProUpgrade = true
      },
      onOpenWifiDirect = {
        showFilesBrowser = false
        showWifiDirect = true
      },
      onBackToHub = {
        exitSubScreenToOrigin {
          showFilesBrowser = false
          filesInitialPath = "/"
          filesInitialShowBreakdown = false
        }
      },
    )
    return
  }

  if (showWifiDirect) {
    ServerHubWifiDirectScreen(
      onOpenReceivedFolder = { relPath ->
        showWifiDirect = false
        filesInitialPath = relPath
        showFilesBrowser = true
      },
      onBackToHub = { exitSubScreenToOrigin { showWifiDirect = false } },
    )
    return
  }

  if (showPhoneDialer) {
    ServerHubPhoneScreen(
      isPro = proStatus.hasFeature(ProFeature.UNLIMITED_CALLS),
      onRequirePro = { feat ->
        highlightedProFeature = feat
        showProUpgrade = true
      },
      onBackToHub = { exitSubScreenToOrigin { showPhoneDialer = false } },
    )
    return
  }

  if (showQuickControls) {
    ServerHubQuickControlsScreen(onBackToHub = { exitSubScreenToOrigin { showQuickControls = false } })
    return
  }

  if (showTouch) {
    ServerHubTouchScreen(
      onBackToHub = { exitSubScreenToOrigin { showTouch = false } },
      onOpenQuickControls = {
        showTouch = false
        showQuickControls = true
      },
    )
    return
  }

  if (showMessages) {
    ServerHubMessagesScreen(
      onBackToHub = { exitSubScreenToOrigin { showMessages = false } },
      onOpenAlerts = {
        showMessages = false
        showAlerts = true
      },
    )
    return
  }

  if (showAlerts) {
    ServerHubAlertsScreen(onBackToHub = { exitSubScreenToOrigin { showAlerts = false } })
    return
  }

  if (showWhatsApp) {
    ServerHubWhatsAppScreen(
      onBackToHub = { exitSubScreenToOrigin { showWhatsApp = false } },
      onOpenSettingsBackup = {
        showWhatsApp = false
        onOpenMainDestination(FsiScheduler.TAB_SETTINGS_SERVER)
      },
    )
    return
  }

  if (showAssistant) {
    ServerHubAssistantScreen(
      isGeminiEnabled = prefs.isGeminiEnabled(),
      activeRootDir = prefs.getRootDirectory(),
      onOpenSettings = {
        showAssistant = false
        returnToAppsOnBack = false
        showFullSettings = true
      },
      onOpenFiles = {
        showAssistant = false
        runSensitiveAction("Browse Files") {
          filesInitialPath = "/"
          showFilesBrowser = true
        }
      },
      onBackToHub = { exitSubScreenToOrigin { showAssistant = false } },
    )
    return
  }

  if (showWebBrowser) {
    ServerHubBrowserScreen(
      localServerUrl = loopbackWebUrl,
      isServerRunning = isRunning,
      initialUrl = browserInitialUrl,
      onOpenDownloadsFolder = {
        showWebBrowser = false
        browserInitialUrl = null
        filesInitialPath = "/Downloads"
        showFilesBrowser = true
      },
      onBackToHub = {
        exitSubScreenToOrigin {
          showWebBrowser = false
          browserInitialUrl = null
        }
      },
    )
    return
  }

  if (showFullSettings) {
    ServerHubSettingsScreen(
      accentHex = accentHex,
      proStatus = proStatus,
      onOpenAccentPicker = { showAccentPicker = true },
      onOpenAllPermissions = { showAllPermissions = true },
      onOpenArrangeApps = {
        startAppsInEditMode = true
        returnToAppsOnBack = false
        showFullSettings = false
        showAppsLauncher = true
      },
      onOpenAppsLauncher = {
        startAppsInEditMode = false
        returnToAppsOnBack = false
        showFullSettings = false
        showAppsLauncher = true
      },
      onLaunchApp = { app ->
        showFullSettings = false
        launchMobileAppFromFsi(app)
      },
      onOpenSignIn = { SignInActivity.launch(context) },
      onOpenProUpgrade = { feat ->
        highlightedProFeature = feat
        showProUpgrade = true
      },
      onOpenDiagnostics = { showDiagnosticsViewer = true },
      onOpenMainConsole = {
        showFullSettings = false
        onOpenMainDestination(FsiScheduler.TAB_OVERVIEW)
      },
      onClose = {
        exitSubScreenToOrigin { showFullSettings = false }
      },
    )
  } else if (showAppsLauncher) {
    MobileAppsLauncherScreen(
      serverRunning = isRunning,
      batteryPercent = stats.batteryPercent,
      isCharging = stats.isCharging,
      layoutMode = appsLauncherPrefs.layoutMode,
      orderedApps = orderedLauncherApps,
      startInEditMode = startAppsInEditMode,
      onOrderChange = { ids -> prefs.setAppsOrderIds(ids) },
      onResetLayout = {
        prefs.resetAppsLauncherLayout()
        quickControlNotice = context.getString(R.string.apps_layout_reset_toast)
      },
      onLaunchApp = ::launchMobileAppFromFsi,
      dockApps = dockLauncherApps,
      onAddCustomWebApp = { label, url, colorStart, colorEnd ->
        val created = prefs.addCustomWebApp(label, url, colorStart, colorEnd)
        quickControlNotice =
          if (created != null) {
            context.getString(R.string.apps_custom_added_toast, created.label)
          } else {
            context.getString(R.string.apps_custom_invalid_url)
          }
      },
      onRemoveCustomApp = { appId ->
        prefs.removeCustomWebApp(appId)
      },
      onToggleDockPin = { appId ->
        val pinnedNow = prefs.toggleDockPin(appId)
        quickControlNotice = context.getString(
          if (pinnedNow) R.string.apps_dock_pinned_toast else R.string.apps_dock_unpinned_toast,
        )
      },
      onSearchWeb = { safeSearchUrl ->
        activeWebApp = ActiveWebAppSession("search_web", "Search", safeSearchUrl, 0xFF4285F4)
      },
      onClose = {
        startAppsInEditMode = false
        returnToAppsOnBack = false
        showAppsLauncher = false
      },
    )
  } else {
  Box(modifier = Modifier.fillMaxSize()) {

  Surface(
    modifier =
      Modifier.fillMaxSize().mouseBackForwardNavigation(
        onBack = {
          when {
            pendingPinAction != null -> {
              pinError = null
              pendingPinAction = null
            }
            showProUpgrade -> showProUpgrade = false
            showAdminConsole -> showAdminConsole = false
            showAccentPicker -> showAccentPicker = false
            showFeatureSearch -> showFeatureSearch = false
            showUnifiedTransfers -> showUnifiedTransfers = false
            showCustomizeDialog -> showCustomizeDialog = false
            showDiagnosticsViewer -> showDiagnosticsViewer = false
            showQrDialog -> showQrDialog = false
            showClientsDialog -> showClientsDialog = false
            showRulesDialog -> showRulesDialog = false
            else -> onDismissAndClose()
          }
        }
      ),
    color = MaterialTheme.colorScheme.background,
  ) {
    Box(
      modifier =
        Modifier.fillMaxSize()
          .windowInsetsPadding(WindowInsets.safeDrawing),
      contentAlignment = Alignment.TopCenter,
    ) {
      Column(
        modifier =
          Modifier.widthIn(max = 600.dp)
            .fillMaxSize(),
      ) {
        // Scrollable body + Floating Quick-Assistant Overlay
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
        val hubScrollState = rememberScrollState()
        Column(
          modifier =
            Modifier.fillMaxSize()
              .mouseDragToScroll(hubScrollState)
              .verticalScroll(hubScrollState)
              .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 84.dp),
          verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
          HubTopHeader(
            status = runtime.status,
            port = activePort,
            waConnectionState = waBridgeState.connectionState,
            waUnreadCount = waUnreadCount,
            activeDownloadCount = activeDownloadCount,
            notificationCount = notifSnapshot.items.size,
            hasActiveTransfers = runtime.activeTransfers.isNotEmpty(),
            isPowerSaveMode = isPowerSaveMode,
            isSignedIn = proStatus.isSignedIn,
            onOpenSignIn = { SignInActivity.launch(context) },
            onOpenSettings = {
              returnToAppsOnBack = false
              showFullSettings = true
            },
            onOpenSearch = { showFeatureSearch = true },
            onOpenTransfers = { showUnifiedTransfers = true },
            onCustomize = { showCustomizeDialog = true },
            onClose = onDismissAndClose,
          )

          ServerAddressCard(
            url = activeLanUrl,
            isRunning = isRunning,
            isStarting = isStarting,
            isHttps = isHttps,
            copied = copiedFeedback,
            onCopy = ::copyActiveAddress,
            onShowQr = { runSensitiveAction("Show QR Code") { showQrDialog = true } },
          )

          AppsEntryCard(
            onClick = {
              startAppsInEditMode = false
              showAppsLauncher = true
            },
          )

          (updateCheckState as? AppUpdateCheckState.UpdateAvailable)
            ?.takeIf { !it.dismissed }
            ?.let { available ->
              AvailableAppUpdateBanner(
                update = available.update,
                downloadState = updateDownloadState,
                onDownload = { AppUpdateChecker.startOneTapUpdate(context, available.update) },
                onCancelDownload = { AppUpdateChecker.cancelDownload() },
                onOpenInstallPermission = {
                  if (!AppUpdateChecker.openInstallUnknownAppsSettings(context)) {
                    quickControlNotice = "Allow Install unknown apps in Android Settings."
                  }
                },
                onInstallReadyApk = {
                  val dl = updateDownloadState
                  val path = when (dl) {
                    is AppUpdateDownloadState.ReadyToInstall -> dl.apkPath
                    is AppUpdateDownloadState.NeedsInstallPermission -> dl.apkPath
                    else -> null
                  }
                  if (path == null || !AppUpdateChecker.installDownloadedApk(context, File(path))) {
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

          // Android 14+ Permissions prompt banner (only when missing)
          AnimatedVisibility(visible = !canFullScreenIntent || !canExactAlarm) {
            PermissionWarningCard(
              missingFullScreen = !canFullScreenIntent,
              missingExactAlarm = !canExactAlarm,
              onOpenFullScreenSettings = { FsiScheduler.openFullScreenIntentSettings(context) },
              onOpenExactAlarmSettings = { FsiScheduler.openExactAlarmSettings(context) },
            )
          }

          if (trialRetentionPrompt != null) {
            TrialRetentionBanner(
              prompt = trialRetentionPrompt,
              billingConfig = billingConfig,
              onUpgradeNow = {
                isIntroPaywall = false
                highlightedProFeature = null
                showProUpgrade = true
              },
              onDismiss = {
                prefs.dismissTrialNudge(
                  expiresAtMs = trialRetentionPrompt.expiresAtMs,
                  isExpiredStage = trialRetentionPrompt.isExpiredStage,
                )
                trialNudgeDismissVersion += 1
              },
            )
          }

          // Phone State 2x2 Grid (all real live telemetry)
          Text(
            text = "DEVICE & SERVER STATUS",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            letterSpacing = 1.2.sp,
          )

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            val animatedBatteryPct by animateIntAsState(
              targetValue = stats.batteryPercent.coerceIn(0, 100),
              animationSpec = tween(durationMillis = 550, easing = FastOutSlowInEasing),
              label = "hub_battery_pct",
            )
            val batteryGaugeColor =
              when {
                stats.batteryPercent <= 20 -> MaterialTheme.colorScheme.error
                stats.isCharging -> MaterialTheme.colorScheme.tertiary
                else -> MaterialTheme.colorScheme.primary
              }
            HubStatCard(
              modifier = Modifier.weight(1f).testTag("hub_stat_battery"),
              icon =
                if (stats.isCharging) Icons.Outlined.BatteryChargingFull
                else Icons.Outlined.BatteryStd,
              iconTint = batteryGaugeColor,
              label = "Battery",
              value = "${animatedBatteryPct}%",
              sublabel =
                buildString {
                  append(if (stats.isCharging) "Charging" else "On battery")
                  if (stats.batteryTempC > 0f) {
                    append(" • ${String.format(Locale.US, "%.1f", stats.batteryTempC)}°C")
                  }
                },
              gaugeProgress = (stats.batteryPercent / 100f).coerceIn(0.05f, 1f),
              gaugeColor = batteryGaugeColor,
              pulseGauge = stats.isCharging || stats.batteryPercent <= 15,
            )
            HubStatCard(
              modifier = Modifier.weight(1f).testTag("hub_stat_storage"),
              icon = Icons.Outlined.Storage,
              iconTint = MaterialTheme.colorScheme.primary,
              label = "Storage Free",
              value = DeviceStats.formatBytes(stats.freeBytes),
              sublabel = "of ${DeviceStats.formatBytes(stats.totalBytes)} (${stats.usedPercent}% used)",
              iconContentDescription = "Open storage breakdown and files",
              onClick = {
                runSensitiveAction("Storage Breakdown") {
                  filesInitialPath = "/"
                  filesInitialShowBreakdown = true
                  showFilesBrowser = true
                }
              },
            )
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            HubStatCard(
              modifier = Modifier.weight(1f).testTag("hub_stat_network"),
              icon = Icons.Outlined.Wifi,
              iconTint =
                if (stats.wifiConnected || networkInfo.title.contains("Hotspot"))
                  MaterialTheme.colorScheme.tertiary
                else MaterialTheme.colorScheme.onSurfaceVariant,
              label = "Wi-Fi / Hotspot",
              value = networkInfo.title,
              sublabel = networkInfo.subtitle,
            )
            val activeClients = runtime.activeLanClientCount()
            val totalSeenLan = runtime.clientHistory.count { !it.isLoopback }
            val clientsValue = "$activeClients active"
            val clientsSub =
              if (isRunning) {
                "${runtime.activeConnections} in-flight • ${runtime.requestsHandled} reqs"
              } else {
                "$totalSeenLan seen • Port $activePort"
              }
            HubStatCard(
              modifier = Modifier.weight(1f).testTag("hub_stat_clients"),
              icon = Icons.Outlined.Devices,
              iconTint =
                if (activeClients > 0) MaterialTheme.colorScheme.tertiary
                else MaterialTheme.colorScheme.secondary,
              label = stringResource(R.string.fsi_hub_clients),
              value = clientsValue,
              sublabel = clientsSub,
              iconContentDescription = stringResource(R.string.cd_hub_clients),
              onClick = { runSensitiveAction("View LAN Clients") { showClientsDialog = true } },
            )
          }

          val animatedCpuPct by animateIntAsState(
            targetValue = stats.cpuLoadPercent.coerceIn(0, 100),
            animationSpec = tween(durationMillis = 550, easing = FastOutSlowInEasing),
            label = "hub_cpu_pct",
          )
          val cpuGaugeColor =
            when {
              stats.cpuLoadPercent >= 85 -> MaterialTheme.colorScheme.error
              stats.cpuLoadPercent >= 65 -> MaterialTheme.colorScheme.tertiary
              else -> MaterialTheme.colorScheme.primary
            }
          HubStatCard(
            modifier = Modifier.fillMaxWidth().testTag("hub_stat_cpu"),
            icon = Icons.Outlined.Speed,
            iconTint = cpuGaugeColor,
            label = "CPU Load",
            value = "${animatedCpuPct}%",
            sublabel =
              "${stats.cpuCores} cores • " +
                when {
                  stats.cpuLoadPercent >= 85 -> "High load"
                  stats.cpuLoadPercent >= 65 -> "Moderate load"
                  else -> "Smooth"
                },
            gaugeProgress = (stats.cpuLoadPercent / 100f).coerceIn(0.06f, 1f),
            gaugeColor = cpuGaugeColor,
            pulseGauge = stats.cpuLoadPercent >= 75,
          )

          if (runtime.activeTransfers.isNotEmpty()) {
            HubLiveTransfersStrip(transfers = runtime.activeTransfers)
          }

          // Quick Hardware Controls Row
          Text(
            text = "QUICK CONTROLS",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            letterSpacing = 1.2.sp,
          )

          QuickHardwareControlsRow(
            torchOn = utilityState.torchOn,
            torchSupported = utilityState.torchSupported,
            ringerMode = utilityState.ringerMode,
            keepAwake = utilityState.keepScreenAwake,
            brightnessPercent = displayStatus.brightnessPercent,
            autoBrightness = displayStatus.autoBrightness,
            notice = quickControlNotice,
            onToggleTorch = {
              val (code, _) = HostUtilitiesManager.toggleTorch(context)
              if (code != 200) {
                quickControlNotice =
                  HostUtilitiesManager.statusState.value.lastError.ifBlank {
                    "Flashlight unavailable on this device."
                  }
              }
            },
            onCycleRinger = {
              val nextMode =
                when (utilityState.ringerMode) {
                  "normal" -> "vibrate"
                  "vibrate" -> "silent"
                  else -> "normal"
                }
              val (code, _) = HostUtilitiesManager.setRingerMode(context, nextMode)
              if (code == 403) {
                quickControlNotice = "Grant Do Not Disturb access to switch to Silent."
                runCatching {
                  context.startActivity(
                    Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
                  )
                }
              } else if (code != 200) {
                quickControlNotice =
                  HostUtilitiesManager.statusState.value.lastError.ifBlank {
                    "Could not change ringer mode."
                  }
              } else {
                quickControlNotice = "Ringer: ${nextMode.replaceFirstChar { it.uppercaseChar() }}"
              }
            },
            onToggleKeepAwake = {
              val next = !utilityState.keepScreenAwake
              HostUtilitiesManager.setKeepScreenAwake(context, next)
              quickControlNotice = if (next) "Screen awake lock ON" else "Screen awake lock OFF"
            },
            onCycleBrightness = {
              if (!HostDisplayManager.canWriteSettings(context)) {
                quickControlNotice = "Allow Modify System Settings to adjust brightness."
                runCatching {
                  context.startActivity(
                    Intent(
                      Settings.ACTION_MANAGE_WRITE_SETTINGS,
                      Uri.parse("package:${context.packageName}"),
                    )
                  )
                }
              } else {
                val nextPct =
                  when {
                    displayStatus.brightnessPercent < 35 -> 50
                    displayStatus.brightnessPercent < 80 -> 90
                    else -> 20
                  }
                val (code, _) = HostDisplayManager.setBrightness(context, nextPct, auto = false)
                displayStatus = HostDisplayManager.getStatus(context)
                quickControlNotice =
                  if (code == 200) "Brightness set to $nextPct%" else "Failed to update brightness."
              }
            },
          )

          // Quick Actions (pinned + custom ordered cards)
          val isPlayingMusic = audioState.state == HostPlaybackState.PLAYING
          val cardMetaMap =
            mapOf(
              HubLayoutPrefs.CARD_PLAY_CHESS to
                Triple("hub_action_play_chess", Icons.Outlined.SportsEsports, MaterialTheme.colorScheme.primary),
              HubLayoutPrefs.CARD_PLAY_LUDO to
                Triple("hub_action_play_ludo", Icons.Outlined.Casino, MaterialTheme.colorScheme.tertiary),
              HubLayoutPrefs.CARD_PLAY_MUSIC to
                Triple(
                  "hub_action_play_music",
                  if (isPlayingMusic) Icons.Outlined.Pause else Icons.Outlined.MusicNote,
                  MaterialTheme.colorScheme.secondary,
                ),
              HubLayoutPrefs.CARD_BROWSE_FILES to
                Triple("hub_action_browse_files", Icons.Outlined.FolderOpen, MaterialTheme.colorScheme.primary),
              HubLayoutPrefs.CARD_WIFI_DIRECT to
                Triple("hub_action_wifi_direct", Icons.Outlined.WifiTethering, MaterialTheme.colorScheme.tertiary),
              HubLayoutPrefs.CARD_TOGGLE_SERVER to
                Triple(
                  "hub_action_toggle_server",
                  Icons.Outlined.PowerSettingsNew,
                  if (isRunning || isStarting) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.tertiary,
                ),
              HubLayoutPrefs.CARD_AUDIO_CONTROLS to
                Triple("hub_action_audio_controls", Icons.Outlined.Tune, MaterialTheme.colorScheme.secondary),
              HubLayoutPrefs.CARD_WHATSAPP to
                Triple("hub_action_whatsapp", Icons.AutoMirrored.Outlined.Chat, MaterialTheme.colorScheme.tertiary),
              HubLayoutPrefs.CARD_ALERTS to
                Triple("hub_action_alerts", Icons.Outlined.NotificationsActive, MaterialTheme.colorScheme.primary),
              HubLayoutPrefs.CARD_ASSISTANT to
                Triple("hub_action_assistant", Icons.Outlined.AutoAwesome, MaterialTheme.colorScheme.tertiary),
              HubLayoutPrefs.CARD_PHONE to
                Triple("hub_action_phone", Icons.Outlined.Call, MaterialTheme.colorScheme.tertiary),
              HubLayoutPrefs.CARD_QUICK_CONTROLS to
                Triple("hub_action_quick_controls", Icons.Outlined.Tune, MaterialTheme.colorScheme.primary),
              HubLayoutPrefs.CARD_OPEN_WEB_UI to
                Triple("hub_action_open_web_ui", Icons.Outlined.Language, MaterialTheme.colorScheme.primary),
              HubLayoutPrefs.CARD_WEB_BROWSER to
                Triple("hub_action_web_browser", Icons.Outlined.Public, MaterialTheme.colorScheme.secondary),
            )

          @Composable
          fun RenderHubCard(cardId: String, modifier: Modifier) {
            val meta = cardMetaMap[cardId] ?: return
            val (tag, icon, accent) = meta
            when (cardId) {
              HubLayoutPrefs.CARD_PLAY_CHESS ->
                HubActionTile(
                  modifier = modifier.testTag(tag),
                  icon = icon,
                  accentColor = accent,
                  title = stringResource(R.string.fsi_hub_play_chess),
                  subtitle = "Offline • AI or 2P",
                  contentDescription = stringResource(R.string.cd_hub_play_chess),
                  onClick = { showChess = true },
                )
              HubLayoutPrefs.CARD_PLAY_LUDO ->
                HubActionTile(
                  modifier = modifier.testTag(tag),
                  icon = icon,
                  accentColor = accent,
                  title = stringResource(R.string.fsi_hub_play_ludo),
                  subtitle = "Classic Ludo • 2–4 players",
                  contentDescription = stringResource(R.string.cd_hub_play_ludo),
                  onClick = { showLudo = true },
                )
              HubLayoutPrefs.CARD_PLAY_MUSIC -> {
                val musicLocked = !proStatus.hasFeature(ProFeature.MUSIC_PLAYER)
                HubActionTile(
                  modifier = modifier.testTag(tag),
                  icon = icon,
                  accentColor = accent,
                  title = stringResource(R.string.fsi_hub_play_music),
                  subtitle =
                    when {
                      musicLocked -> "Pro • Queue, crossfade & waveform"
                      isPlayingMusic && audioState.trackName.isNotBlank() -> "Playing • ${audioState.trackName}"
                      audioState.state == HostPlaybackState.PAUSED && audioState.trackName.isNotBlank() ->
                        "Paused • ${audioState.trackName}"
                      else -> "Open Music Player"
                    },
                  isProLocked = musicLocked,
                  contentDescription = stringResource(R.string.cd_hub_play_music),
                  onClick = {
                    if (musicLocked) {
                      highlightedProFeature = ProFeature.MUSIC_PLAYER
                      showProUpgrade = true
                    } else {
                      onOpenMusicPlayer()
                    }
                  },
                )
              }
              HubLayoutPrefs.CARD_BROWSE_FILES ->
                HubActionTile(
                  modifier = modifier.testTag(tag),
                  icon = icon,
                  accentColor = accent,
                  title = stringResource(R.string.fsi_hub_browse_files),
                  subtitle =
                    if (proStatus.hasFeature(ProFeature.FILE_VIEWER)) "Favorites, recent & viewers"
                    else "Browse folders • Pro to view",
                  badgeCount = runtime.activeTransfers.size,
                  contentDescription = stringResource(R.string.cd_hub_browse_files),
                  onClick = {
                    runSensitiveAction("Browse Files") {
                      filesInitialPath = "/"
                      showFilesBrowser = true
                    }
                  },
                )
              HubLayoutPrefs.CARD_WIFI_DIRECT -> {
                val activeP2pCount =
                  wifiDirectState.transfers.count {
                    it.status == WifiDirectTransferStatus.TRANSFERRING ||
                      it.status == WifiDirectTransferStatus.CONNECTING
                  }
                val p2pSub =
                  when {
                    activeP2pCount > 0 -> "$activeP2pCount active P2P transfer(s)"
                    wifiDirectState.connection.groupFormed ->
                      "Linked • ${wifiDirectState.connection.groupOwnerIp}"
                    wifiDirectState.peers.isNotEmpty() ->
                      "${wifiDirectState.peers.size} peer(s) nearby"
                    else -> stringResource(R.string.fsi_hub_wifi_direct_subtitle)
                  }
                val wifiDirectLocked = !proStatus.hasFeature(ProFeature.WIFI_DIRECT)
                HubActionTile(
                  modifier = modifier.testTag(tag),
                  icon = icon,
                  accentColor = accent,
                  title = stringResource(R.string.fsi_hub_wifi_direct),
                  subtitle = if (wifiDirectLocked) "Pro • Router-free P2P sharing" else p2pSub,
                  badgeCount = if (wifiDirectLocked) 0 else activeP2pCount,
                  isProLocked = wifiDirectLocked,
                  contentDescription = stringResource(R.string.cd_hub_wifi_direct),
                  onClick = {
                    if (wifiDirectLocked) {
                      highlightedProFeature = ProFeature.WIFI_DIRECT
                      showProUpgrade = true
                    } else {
                      runSensitiveAction("Wi-Fi Direct") { showWifiDirect = true }
                    }
                  },
                )
              }
              HubLayoutPrefs.CARD_TOGGLE_SERVER ->
                HubActionTile(
                  modifier = modifier.testTag(tag),
                  icon = icon,
                  accentColor = accent,
                  title =
                    when {
                      isRunning -> "Stop Server"
                      isStarting -> "Starting…"
                      else -> "Start Server"
                    },
                  subtitle = if (isRunning) "Stop foreground service" else "Serve local files now",
                  contentDescription = stringResource(R.string.cd_hub_toggle_server),
                  onClick = {
                    val label = if (isRunning || isStarting) "Stop Server" else "Start Server"
                    runSensitiveAction(label) { toggleServer() }
                  },
                )
              HubLayoutPrefs.CARD_AUDIO_CONTROLS -> {
                val audioLocked = !proStatus.hasFeature(ProFeature.MUSIC_PLAYER)
                HubActionTile(
                  modifier = modifier.testTag(tag),
                  icon = icon,
                  accentColor = accent,
                  title = stringResource(R.string.fsi_hub_audio_controls),
                  subtitle = if (audioLocked) "Pro • Queue, seek & volume" else "Queue, seek & volume",
                  isProLocked = audioLocked,
                  contentDescription = stringResource(R.string.cd_hub_audio_controls),
                  onClick = {
                    if (audioLocked) {
                      highlightedProFeature = ProFeature.MUSIC_PLAYER
                      showProUpgrade = true
                    } else {
                      runSensitiveAction("Audio Controls") {
                        onOpenMainDestination(FsiScheduler.TAB_CONTROLS_AUDIO)
                      }
                    }
                  },
                )
              }
              HubLayoutPrefs.CARD_WHATSAPP -> {
                val waLocked = false
                HubActionTile(
                  modifier = modifier.testTag(tag),
                  icon = icon,
                  accentColor = accent,
                  title = stringResource(R.string.fsi_hub_whatsapp),
                  subtitle =
                    when {
                      waLocked -> "Pro • LAN bridge & chats"
                      waUnreadCount > 0 -> "$waUnreadCount unread • ${waBridgeState.connectionState}"
                      waBridgeState.connectionState == "open" -> "Live & connected"
                      else -> "Chats, media & offline search"
                    },
                  badgeCount = if (waLocked) 0 else waUnreadCount,
                  isProLocked = waLocked,
                  contentDescription = stringResource(R.string.cd_hub_whatsapp),
                  onClick = {
                    if (waLocked) {
                      highlightedProFeature = ProFeature.WHATSAPP_TOOLS
                      showProUpgrade = true
                    } else {
                      runSensitiveAction("WhatsApp") { showWhatsApp = true }
                    }
                  },
                )
              }
              HubLayoutPrefs.CARD_ALERTS ->
                HubActionTile(
                  modifier = modifier.testTag(tag),
                  icon = icon,
                  accentColor = accent,
                  title = stringResource(R.string.fsi_hub_alerts),
                  subtitle = stringResource(R.string.fsi_hub_alerts_subtitle),
                  badgeCount = notifSnapshot.items.size,
                  contentDescription = stringResource(R.string.cd_hub_alerts),
                  onClick = { runSensitiveAction("Alerts & Clipboard") { showAlerts = true } },
                )
              HubLayoutPrefs.CARD_ASSISTANT -> {
                val aiLocked = !proStatus.hasFeature(ProFeature.GEMINI_ASSISTANT)
                HubActionTile(
                  modifier = modifier.testTag(tag),
                  icon = icon,
                  accentColor = accent,
                  title = stringResource(R.string.fsi_hub_assistant),
                  subtitle =
                    when {
                      aiLocked -> "Pro • Gemini AI assistant"
                      prefs.isGeminiEnabled() -> stringResource(R.string.fsi_hub_assistant_subtitle)
                      else -> "Tap to enable in Settings"
                    },
                  isProLocked = aiLocked,
                  contentDescription = stringResource(R.string.cd_hub_assistant),
                  onClick = {
                    if (aiLocked) {
                      highlightedProFeature = ProFeature.GEMINI_ASSISTANT
                      showProUpgrade = true
                    } else {
                      runSensitiveAction("AI Assistant") { showAssistant = true }
                    }
                  },
                )
              }
              HubLayoutPrefs.CARD_PHONE ->
                HubActionTile(
                  modifier = modifier.testTag(tag),
                  icon = icon,
                  accentColor = accent,
                  title = stringResource(R.string.fsi_hub_phone),
                  subtitle = stringResource(R.string.fsi_hub_phone_subtitle),
                  contentDescription = stringResource(R.string.cd_hub_phone),
                  onClick = { runSensitiveAction("Phone & SMS") { showPhoneDialer = true } },
                )
              HubLayoutPrefs.CARD_QUICK_CONTROLS ->
                HubActionTile(
                  modifier = modifier.testTag(tag),
                  icon = icon,
                  accentColor = accent,
                  title = stringResource(R.string.fsi_hub_quick_controls),
                  subtitle = stringResource(R.string.fsi_hub_quick_controls_subtitle),
                  contentDescription = stringResource(R.string.cd_hub_quick_controls),
                  onClick = { runSensitiveAction("Quick Controls") { showQuickControls = true } },
                )
              HubLayoutPrefs.CARD_OPEN_WEB_UI ->
                HubActionTile(
                  modifier = modifier.testTag(tag),
                  icon = icon,
                  accentColor = accent,
                  title = stringResource(R.string.fsi_hub_open_web_ui),
                  subtitle = "Lazy embedded browser at $loopbackWebUrl",
                  contentDescription = stringResource(R.string.cd_hub_open_web_ui),
                  highlighted = true,
                  onClick = { runSensitiveAction("Open ES5 Web UI") { openAuthorizedWebRoute(loopbackWebUrl) } },
                )
              HubLayoutPrefs.CARD_WEB_BROWSER -> {
                val browserLocked = !proStatus.hasFeature(ProFeature.IN_APP_BROWSER)
                HubActionTile(
                  modifier = modifier.testTag(tag),
                  icon = icon,
                  accentColor = accent,
                  title = stringResource(R.string.fsi_hub_web_browser),
                  subtitle =
                    when {
                      browserLocked -> "Pro • Ad-block & downloads"
                      activeDownloadCount > 0 -> "$activeDownloadCount active download(s)"
                      else -> stringResource(R.string.fsi_hub_web_browser_subtitle)
                    },
                  badgeCount = if (browserLocked) 0 else activeDownloadCount,
                  isProLocked = browserLocked,
                  contentDescription = stringResource(R.string.cd_hub_web_browser),
                  onClick = {
                    if (browserLocked) {
                      highlightedProFeature = ProFeature.IN_APP_BROWSER
                      showProUpgrade = true
                    } else {
                      runSensitiveAction("Web Browser") { showWebBrowser = true }
                    }
                  },
                )
              }
            }
          }

          val bottomDedicatedIds =
            remember {
              setOf(HubLayoutPrefs.CARD_OPEN_WEB_UI, HubLayoutPrefs.CARD_WEB_BROWSER)
            }
          val pinnedList = orderedCardIds.filter { it in pinnedCardIds && it !in bottomDedicatedIds }
          val otherList = orderedCardIds.filterNot { it in pinnedCardIds || it in bottomDedicatedIds }

          if (pinnedList.isNotEmpty()) {
            Text(
              text = stringResource(R.string.hub_pinned_section),
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.primary,
              letterSpacing = 1.2.sp,
              modifier = Modifier.testTag("hub_pinned_section_header"),
            )
            pinnedList.chunked(2).forEach { pair ->
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
              ) {
                pair.forEach { cardId ->
                  RenderHubCard(cardId = cardId, modifier = Modifier.weight(1f))
                }
                if (pair.size == 1) {
                  Spacer(modifier = Modifier.weight(1f))
                }
              }
            }
          }

          if (otherList.isNotEmpty()) {
            Text(
              text = stringResource(R.string.hub_all_cards_section),
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              letterSpacing = 1.2.sp,
            )
            otherList.chunked(2).forEach { pair ->
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
              ) {
                pair.forEach { cardId ->
                  RenderHubCard(cardId = cardId, modifier = Modifier.weight(1f))
                }
                if (pair.size == 1) {
                  Spacer(modifier = Modifier.weight(1f))
                }
              }
            }
          }

          // Dedicated 2 bottom full-width cards for ES5 Web UI and Web Browser
          val orderedBottomCards =
            orderedCardIds.filter { it in bottomDedicatedIds }.ifEmpty {
              listOf(HubLayoutPrefs.CARD_OPEN_WEB_UI, HubLayoutPrefs.CARD_WEB_BROWSER)
            }
          orderedBottomCards.forEach { bottomId ->
            when (bottomId) {
              HubLayoutPrefs.CARD_OPEN_WEB_UI ->
                HubBottomWideCard(
                  modifier = Modifier.testTag("hub_action_open_web_ui"),
                  icon = Icons.Outlined.Language,
                  accentColor = MaterialTheme.colorScheme.primary,
                  title = stringResource(R.string.fsi_hub_open_web_ui),
                  subtitle = "Lazy embedded browser at $loopbackWebUrl",
                  contentDescription = stringResource(R.string.cd_hub_open_web_ui),
                  highlighted = true,
                  onClick = { runSensitiveAction("Open ES5 Web UI") { openAuthorizedWebRoute(loopbackWebUrl) } },
                )
              HubLayoutPrefs.CARD_WEB_BROWSER -> {
                val browserLocked = !proStatus.hasFeature(ProFeature.IN_APP_BROWSER)
                HubBottomWideCard(
                  modifier = Modifier.testTag("hub_action_web_browser"),
                  icon = Icons.Outlined.Public,
                  accentColor = MaterialTheme.colorScheme.secondary,
                  title = stringResource(R.string.fsi_hub_web_browser),
                  subtitle =
                    when {
                      browserLocked -> "Pro • Ad-block, downloads & shortcuts"
                      activeDownloadCount > 0 -> "$activeDownloadCount active download(s)"
                      else -> stringResource(R.string.fsi_hub_web_browser_subtitle)
                    },
                  badgeCount = if (browserLocked) 0 else activeDownloadCount,
                  isProLocked = browserLocked,
                  contentDescription = stringResource(R.string.cd_hub_web_browser),
                  highlighted = false,
                  onClick = {
                    if (browserLocked) {
                      highlightedProFeature = ProFeature.IN_APP_BROWSER
                      showProUpgrade = true
                    } else {
                      runSensitiveAction("Web Browser") { showWebBrowser = true }
                    }
                  },
                )
              }
            }
          }

          // Reminder controls + Snooze & Dismiss cards placed cleanly at the bottom of the scroll list
          FsiControlsBar(
            selectedIntervalMinutes = selectedInterval,
            snoozeEnabled = fsiRules.snoozeEnabled,
            nextTriggerMs = nextTriggerMs,
            exactAlarmGranted = canExactAlarm,
            pauseReason = pauseReason,
            onSelectInterval = { minutes ->
              selectedInterval = minutes
              nextTriggerMs = FsiScheduler.setIntervalMinutes(context, minutes)
              fsiRules = FsiScheduler.getRules(context)
              pauseReason = FsiScheduler.getCurrentPauseReason(context)
            },
            onOpenRules = { runSensitiveAction("FSI Reminder Rules") { showRulesDialog = true } },
            onDismiss = onDismissAndClose,
            onSnooze = onSnoozeAndClose,
          )
        }
        HubFloatingAssistantOverlay(
          isServerRunning = isRunning || isStarting,
          torchOn = utilityState.torchOn,
          isGeminiEnabled = prefs.isGeminiEnabled(),
          activeRootDir = prefs.getRootDirectory(),
          onToggleServer = {
            val label = if (isRunning || isStarting) "Stop Server" else "Start Server"
            runSensitiveAction(label) { toggleServer() }
          },
          onToggleTorch = {
            val (code, _) = HostUtilitiesManager.toggleTorch(context)
            if (code != 200) {
              quickControlNotice =
                HostUtilitiesManager.statusState.value.lastError.ifBlank {
                  "Flashlight unavailable on this device."
                }
            }
          },
          onRingDevice = {
            HostUtilitiesManager.toggleRing(context)
          },
          onOpenFiles = {
            runSensitiveAction("Browse Files") {
              filesInitialPath = "/"
              showFilesBrowser = true
            }
          },
          onOpenFullAssistant = {
            runSensitiveAction("AI Assistant") { showAssistant = true }
          },
        )
        }
      }
    }
  }

    if (hasCreatedWebUi) {
      LazyEmbeddedWebUiPane(
        visible = showWebUi,
        isServerRunning = isRunning,
        targetUrl = webRouteUrl.ifBlank { loopbackWebUrl },
        routeNonce = webRouteNonce,
        allowedLanIp = displayIp,
        allowedPort = activePort,
        pinSessionAuthorized = pinSessionAuthorized,
        onStartServer = ::toggleServer,
        onBackToHub = { exitSubScreenToOrigin { showWebUi = false } },
      )
    }
  }
  }

  if (showQrDialog) {
    val activeWifiSsid = remember(wifiDirectState.connection, stats.wifiConnected) {
      if (wifiDirectState.connection.groupFormed && wifiDirectState.connection.networkName.isNotBlank()) {
        wifiDirectState.connection.networkName
      } else {
        TrustedWifiMonitor.readCurrentWifiSsid(context).orEmpty()
      }
    }
    val initialWifiPass = remember(activeWifiSsid, wifiDirectState.connection) {
      if (wifiDirectState.connection.groupFormed && wifiDirectState.connection.passphrase.isNotBlank()) {
        wifiDirectState.connection.passphrase
      } else {
        prefs.getSavedWifiQrPassphrase(activeWifiSsid)
      }
    }
    HubQrCodeDialog(
      url = activeLanUrl,
      isHttps = isHttps,
      copied = copiedFeedback,
      onCopy = ::copyActiveAddress,
      onDismiss = { showQrDialog = false },
      activeWifiSsid = activeWifiSsid,
      initialWifiPassphrase = initialWifiPass,
      onSaveWifiPassphrase = { ssid, pass -> prefs.saveWifiQrPassphrase(ssid, pass) },
      onCopyText = { label, value ->
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("LAN FileBox $label", value))
        quickControlNotice = "Copied $label"
      },
    )
  }

  if (showUpgradeDetails) {
    AppUpgradeDetailsDialog(
      snapshot = upgradeStatus,
      initialTargetCode = pendingCheckTargetCode,
      initialTargetSha1 = pendingCheckTargetSha1,
      onCopyText = { label, value ->
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("LAN FileBox $label", value))
        quickControlNotice = "Copied $label"
      },
      onOpenAppInfo = { AppUpgradeManager.openAppInfoSettings(context) },
      onDismiss = {
        showUpgradeDetails = false
        pendingCheckTargetCode = null
        pendingCheckTargetSha1 = null
      },
    )
  }

  if (showClientsDialog) {
    HubClientsHistoryDialog(
      activeConnections = runtime.activeConnections,
      clients = runtime.clientHistory,
      blockedIps = blockedIps,
      onToggleBlockIp = { ip, shouldBlock ->
        val (_, msg) =
          if (shouldBlock) IpBlocklistManager.blockIp(context, ip)
          else IpBlocklistManager.unblockIp(context, ip)
        quickControlNotice = msg
      },
      onClearHistory = { ServerRuntimeBus.clearClientHistory() },
      onDismiss = { showClientsDialog = false },
      trustedDevices = trustedDevices,
      onRenameDevice = { devId, label ->
        val (_, msg) = TrustedDeviceManager.renameDevice(context, devId, label)
        quickControlNotice = msg
      },
      onSetDeviceRole = { devId, role ->
        val (_, msg) = TrustedDeviceManager.setDeviceRole(context, devId, role)
        quickControlNotice = msg
      },
      onRevokeDeviceSession = { devId ->
        val (_, msg) = TrustedDeviceManager.revokeDeviceSession(context, devId)
        quickControlNotice = msg
      },
      onToggleBlockDevice = { devId, shouldBlock ->
        val (_, msg) = TrustedDeviceManager.setDeviceBlocked(context, devId, shouldBlock)
        quickControlNotice = msg
      },
      onForgetDevice = { devId ->
        val (_, msg) = TrustedDeviceManager.forgetDevice(context, devId)
        quickControlNotice = msg
      },
    )
  }

  if (showRulesDialog) {
    HubFsiRulesDialog(
      rules = fsiRules,
      pauseReason = pauseReason,
      onSaveQuietHours = { enabled, sh, sm, eh, em ->
        FsiScheduler.setQuietHours(context, enabled, sh, sm, eh, em)
        fsiRules = FsiScheduler.getRules(context)
        pauseReason = FsiScheduler.getCurrentPauseReason(context)
      },
      onSaveBatteryPause = { enabled, threshold ->
        FsiScheduler.setBatteryPause(context, enabled, threshold)
        fsiRules = FsiScheduler.getRules(context)
        pauseReason = FsiScheduler.getCurrentPauseReason(context)
      },
      onSaveAlarmAndSnooze = { alarmOn, snoozeOn ->
        FsiScheduler.setAlarmEnabled(context, alarmOn)
        FsiScheduler.setSnoozeEnabled(context, snoozeOn)
        fsiRules = FsiScheduler.getRules(context)
        selectedInterval = fsiRules.intervalMinutes
        nextTriggerMs = FsiScheduler.getNextTriggerTimeMs(context)
        pauseReason = FsiScheduler.getCurrentPauseReason(context)
      },
      onDismiss = { showRulesDialog = false },
    )
  }

  if (showCustomizeDialog) {
    HubCustomizeLayoutDialog(
      orderedIds = orderedCardIds,
      pinnedIds = pinnedCardIds,
      currentThemePreset = currentThemePreset,
      currentAccentHex = accentHex,
      isAdmin = proStatus.isAdmin,
      onSelectTheme = onThemePresetChanged,
      onOpenAccentPicker = {
        showCustomizeDialog = false
        showAccentPicker = true
      },
      onOpenAdminConsole = {
        showCustomizeDialog = false
        showAdminConsole = true
      },
      onTogglePin = { id -> pinnedCardIds = HubLayoutPrefs.togglePinned(context, id) },
      onMove = { id, delta -> orderedCardIds = HubLayoutPrefs.moveCard(context, id, delta) },
      onReset = {
        val (defPins, defOrder) = HubLayoutPrefs.reset(context)
        pinnedCardIds = defPins
        orderedCardIds = defOrder
      },
      onDismiss = { showCustomizeDialog = false },
    )
  }

  if (showFeatureSearch) {
    FeatureSearchDialog(
      geminiEnabled = prefs.isGeminiEnabled(),
      onSelectEntry = { entry ->
        showFeatureSearch = false
        when (val dest = entry.destination) {
          is SpotlightDestination.MainTab -> {
            onOpenMainDestination(dest.tabKey)
          }
          is SpotlightDestination.HubFeature -> {
            when (dest.featureKey) {
              AppIntentRouter.FEATURE_FILES -> { showFilesBrowser = true }
              AppIntentRouter.FEATURE_WIFI_DIRECT -> {
                if (proStatus.hasFeature(ProFeature.WIFI_DIRECT)) showWifiDirect = true
                else { highlightedProFeature = ProFeature.WIFI_DIRECT; showProUpgrade = true }
              }
              AppIntentRouter.FEATURE_BROWSER -> {
                if (proStatus.hasFeature(ProFeature.IN_APP_BROWSER)) showWebBrowser = true
                else { highlightedProFeature = ProFeature.IN_APP_BROWSER; showProUpgrade = true }
              }
              AppIntentRouter.FEATURE_LUDO -> { showLudo = true }
              AppIntentRouter.FEATURE_CHESS -> { showChess = true }
              AppIntentRouter.FEATURE_WHATSAPP -> {
                if (proStatus.hasFeature(ProFeature.WHATSAPP_TOOLS)) showWhatsApp = true
                else { highlightedProFeature = ProFeature.WHATSAPP_TOOLS; showProUpgrade = true }
              }
              AppIntentRouter.FEATURE_ALERTS -> { showAlerts = true }
              AppIntentRouter.FEATURE_MESSAGES -> { showMessages = true }
              AppIntentRouter.FEATURE_QUICK_CONTROLS -> { showQuickControls = true }
              AppIntentRouter.FEATURE_TOUCH -> { showTouch = true }
              AppIntentRouter.FEATURE_PHONE -> { showPhoneDialer = true }
              AppIntentRouter.FEATURE_ASSISTANT -> {
                if (proStatus.hasFeature(ProFeature.GEMINI_ASSISTANT)) showAssistant = true
                else { highlightedProFeature = ProFeature.GEMINI_ASSISTANT; showProUpgrade = true }
              }
              else -> Unit
            }
          }
          is SpotlightDestination.Action -> {
            when (dest.actionId) {
              FeatureSpotlightCatalog.ACTION_UNIFIED_TRANSFERS -> showUnifiedTransfers = true
              FeatureSpotlightCatalog.ACTION_PRO_UPGRADE -> showProUpgrade = true
              FeatureSpotlightCatalog.ACTION_DIAGNOSTICS_VIEWER -> showDiagnosticsViewer = true
              FeatureSpotlightCatalog.ACTION_PRIVACY_CENTER -> {
                onOpenMainDestination(FsiScheduler.TAB_SETTINGS_SERVER)
              }
            }
          }
        }
      },
      onDismiss = { showFeatureSearch = false },
    )
  }

  if (showUnifiedTransfers) {
    UnifiedTransferDialog(
      rootDir = prefs.getRootDirectory(),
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
        onOpenMainDestination(FsiScheduler.TAB_SETTINGS_SERVER)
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
        prefs.setAccentColorHex(chosenHex)
        showAccentPicker = false
      },
      onDismiss = { showAccentPicker = false },
    )
  }

  if (showAdminConsole && proStatus.isAdmin) {
    AdminConsoleDialog(onDismiss = { showAdminConsole = false })
  }

  if (showDiagnosticsViewer) {
    DiagnosticsViewerDialog(
      snapshot = TelemetryAndReportManager.getSnapshot(context),
      runtime = runtime,
      onCopyDiagnostics = { summary ->
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("Redacted Diagnostics", summary))
      },
      onOpenBugReport = { _ -> },
      onDismiss = { showDiagnosticsViewer = false },
    )
  }

  val pending = pendingPinAction
  if (pending != null) {
    val hostActivity = remember(context) { context.findHostActivity() }
    val canBio =
      remember(context, hostActivity) {
        hostActivity != null &&
          prefs.isBiometricUnlockEnabled() &&
          BiometricUnlockHelper.isBiometricAvailable(context)
      }
    HubPinPromptDialog(
      actionLabel = pending.label,
      errorMessage = pinError,
      canUseBiometric = canBio,
      onUseBiometric = {
        val act = hostActivity
        if (act != null) {
          BiometricUnlockHelper.authenticate(
            activity = act,
            title = "Unlock ${pending.label}",
            subtitle = "Confirm device owner to authorize Hub action",
            onSuccess = {
              failedPinAttempts = 0
              pinLockoutUntilMs = 0L
              pinError = null
              pendingPinAction = null
              pending.onAuthorized()
            },
            onFallbackPin = {
              pinError = "Enter your PIN to continue."
            },
            onError = { err ->
              pinError = err
            },
          )
        }
      },
      onVerify = { candidate ->
        val now = System.currentTimeMillis()
        if (now < pinLockoutUntilMs) {
          val remainSec = ((pinLockoutUntilMs - now + 999L) / 1000L).toInt().coerceAtLeast(1)
          pinError = "Too many failed attempts. Try again in ${remainSec}s."
          return@HubPinPromptDialog
        }
        if (prefs.verifyPinCode(candidate)) {
          failedPinAttempts = 0
          pinLockoutUntilMs = 0L
          pinError = null
          pendingPinAction = null
          pending.onAuthorized()
        } else {
          failedPinAttempts += 1
          if (failedPinAttempts >= 5) {
            pinLockoutUntilMs = now + 30_000L
            failedPinAttempts = 0
            pinError = "Too many failed attempts. Locked for 30s."
          } else {
            val left = 5 - failedPinAttempts
            pinError = "Incorrect PIN. $left attempt${if (left == 1) "" else "s"} remaining."
          }
        }
      },
      onDismiss = {
        pinError = null
        pendingPinAction = null
      },
    )
  }
}

@Composable
private fun ServerHubLockGateOverlay(
  prefs: ServerPreferences,
  lockGateNonce: Int,
  failedPinAttempts: Int,
  pinLockoutUntilMs: Long,
  pinError: String?,
  onPinFailure: (failedCount: Int, lockoutUntilMs: Long, message: String) -> Unit,
  onUnlocked: () -> Unit,
  onClose: () -> Unit,
) {
  val context = LocalContext.current
  val hostActivity = remember(context) { context.findHostActivity() }
  val canBio =
    remember(context, hostActivity) {
      hostActivity != null &&
        prefs.isBiometricUnlockEnabled() &&
        BiometricUnlockHelper.isBiometricAvailable(context)
    }
  var pinDraft by remember { mutableStateOf("") }
  var showDigits by remember { mutableStateOf(false) }

  fun launchBiometric() {
    val act = hostActivity ?: return
    BiometricUnlockHelper.authenticate(
      activity = act,
      title = "Unlock Server Hub",
      subtitle = "Verify device owner once for this session",
      onSuccess = onUnlocked,
      onFallbackPin = {
        onPinFailure(failedPinAttempts, pinLockoutUntilMs, "Enter your PIN to unlock Server Hub.")
      },
      onError = { err ->
        onPinFailure(failedPinAttempts, pinLockoutUntilMs, err)
      },
    )
  }

  LaunchedEffect(lockGateNonce, canBio) {
    if (canBio) {
      launchBiometric()
    }
  }

  BackHandler { onClose() }

  fun submitPin() {
    val now = System.currentTimeMillis()
    if (now < pinLockoutUntilMs) {
      val remainSec = ((pinLockoutUntilMs - now + 999L) / 1000L).toInt().coerceAtLeast(1)
      onPinFailure(failedPinAttempts, pinLockoutUntilMs, "Too many failed attempts. Try again in ${remainSec}s.")
      return
    }
    if (prefs.verifyPinCode(pinDraft)) {
      pinDraft = ""
      onUnlocked()
    } else {
      val nextAttempts = failedPinAttempts + 1
      if (nextAttempts >= 5) {
        onPinFailure(0, now + 30_000L, "Too many failed attempts. Locked for 30s.")
      } else {
        val left = 5 - nextAttempts
        onPinFailure(nextAttempts, pinLockoutUntilMs, "Incorrect PIN. $left attempt${if (left == 1) "" else "s"} remaining.")
      }
    }
  }

  Surface(
    modifier = Modifier.fillMaxSize().testTag("hub_lock_gate_screen"),
    color = MaterialTheme.colorScheme.background,
  ) {
    Box(
      modifier = Modifier
        .fillMaxSize()
        .windowInsetsPadding(WindowInsets.safeDrawing)
        .padding(24.dp),
      contentAlignment = Alignment.Center,
    ) {
      Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        tonalElevation = 4.dp,
        modifier = Modifier.fillMaxWidth().widthIn(max = 420.dp),
      ) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(22.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
          Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer,
            modifier = Modifier.size(64.dp),
          ) {
            Box(contentAlignment = Alignment.Center) {
              Icon(
                imageVector = Icons.Outlined.Lock,
                contentDescription = stringResource(R.string.hub_lock_title),
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(30.dp),
              )
            }
          }
          Text(
            text = stringResource(R.string.hub_lock_title),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
          )
          Text(
            text = stringResource(R.string.hub_lock_subtitle),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          OutlinedTextField(
            value = pinDraft,
            onValueChange = { next ->
              pinDraft = next.filter { ch -> ch.isDigit() }.take(12)
            },
            label = { Text(stringResource(R.string.hub_lock_pin_hint)) },
            singleLine = true,
            visualTransformation = if (showDigits) VisualTransformation.None else PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { submitPin() }),
            trailingIcon = {
              IconButton(onClick = { showDigits = !showDigits }) {
                Icon(
                  imageVector = if (showDigits) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                  contentDescription = if (showDigits) "Hide PIN" else "Show PIN",
                )
              }
            },
            isError = pinError != null,
            modifier = Modifier.fillMaxWidth().testTag("hub_lock_pin_input"),
          )
          pinError?.let { err ->
            Text(
              text = err,
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.error,
              modifier = Modifier.fillMaxWidth(),
            )
          }
          Button(
            onClick = { submitPin() },
            enabled = pinDraft.length >= 4,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("hub_lock_unlock_btn"),
          ) {
            Text(stringResource(R.string.hub_lock_unlock_action), fontWeight = FontWeight.Bold)
          }
          if (canBio) {
            OutlinedButton(
              onClick = { launchBiometric() },
              shape = RoundedCornerShape(14.dp),
              modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("hub_lock_biometric_btn"),
            ) {
              Text(stringResource(R.string.action_unlock_biometric))
            }
          }
          TextButton(
            onClick = onClose,
            modifier = Modifier.heightIn(min = 48.dp).testTag("hub_lock_close_btn"),
          ) {
            Text(stringResource(R.string.hub_lock_close_action))
          }
        }
      }
    }
  }
}

private tailrec fun Context.findHostActivity(): android.app.Activity? {
  return when (this) {
    is android.app.Activity -> this
    is android.content.ContextWrapper -> baseContext.findHostActivity()
    else -> null
  }
}

@Composable
private fun HubTopHeader(
  status: ServerStatus,
  port: Int,
  waConnectionState: String,
  waUnreadCount: Int,
  activeDownloadCount: Int,
  notificationCount: Int,
  hasActiveTransfers: Boolean,
  isPowerSaveMode: Boolean,
  isSignedIn: Boolean = false,
  onOpenSignIn: () -> Unit = {},
  onOpenSettings: () -> Unit,
  onOpenSearch: () -> Unit,
  onOpenTransfers: () -> Unit,
  onCustomize: () -> Unit,
  onClose: () -> Unit,
) {
  val infiniteTransition = rememberInfiniteTransition(label = "hubStatusPulse")
  val pulseAlpha by
    infiniteTransition.animateFloat(
      initialValue = 1f,
      targetValue = 0.35f,
      animationSpec =
        infiniteRepeatable(
          animation = tween(durationMillis = 1000, easing = FastOutSlowInEasing),
          repeatMode = RepeatMode.Reverse,
        ),
      label = "pulseAlpha",
    )

  val (badgeText, badgeColor) =
    when (status) {
      ServerStatus.RUNNING -> stringResource(R.string.fsi_hub_running) to MaterialTheme.colorScheme.primary
      ServerStatus.STARTING -> stringResource(R.string.fsi_hub_starting) to MaterialTheme.colorScheme.secondary
      ServerStatus.ERROR -> stringResource(R.string.fsi_hub_error) to MaterialTheme.colorScheme.error
      ServerStatus.STOPPED -> stringResource(R.string.fsi_hub_stopped) to MaterialTheme.colorScheme.error
    }

  Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Row(
        modifier = Modifier.weight(1f),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = MaterialTheme.colorScheme.primaryContainer,
          modifier = Modifier.size(40.dp),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = Icons.Outlined.AccessAlarm,
              contentDescription = stringResource(R.string.cd_hub_alarm_icon),
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(22.dp),
            )
          }
        }
        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
          Text(
            text = stringResource(R.string.fsi_hub_title),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
            letterSpacing = 0.8.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.testTag("hub_status_badge"),
          ) {
            Box(
              modifier =
                Modifier.size(8.dp)
                  .alpha(if (status == ServerStatus.RUNNING || status == ServerStatus.STARTING) pulseAlpha else 1f)
                  .clip(CircleShape)
                  .background(badgeColor),
            )
            Text(
              text = badgeText,
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.SemiBold,
              color = badgeColor,
            )
          }
        }
      }

      Row(verticalAlignment = Alignment.CenterVertically) {
        TextButton(
          onClick = onCustomize,
          modifier = Modifier.heightIn(min = 48.dp).testTag("hub_customize_button"),
        ) {
          Icon(
            imageVector = Icons.Outlined.PushPin,
            contentDescription = stringResource(R.string.hub_customize_layout),
            modifier = Modifier.size(16.dp),
          )
          Spacer(modifier = Modifier.width(4.dp))
          Text(stringResource(R.string.hub_customize_layout), maxLines = 1)
        }
        IconButton(
          onClick = onOpenSignIn,
          modifier = Modifier.testTag("hub_header_account_btn"),
        ) {
          Icon(
            imageVector = if (isSignedIn) Icons.Outlined.VerifiedUser else Icons.Outlined.AccountCircle,
            contentDescription = if (isSignedIn) "Account & Plan" else "Sign in with Google",
            tint =
              if (isSignedIn) MaterialTheme.colorScheme.primary
              else MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        IconButton(
          onClick = onOpenSettings,
          modifier = Modifier.testTag("hub_header_settings_button"),
        ) {
          Icon(
            imageVector = Icons.Outlined.Settings,
            contentDescription = stringResource(R.string.cd_hub_app_settings),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        IconButton(
          onClick = onClose,
          modifier = Modifier.testTag("hub_header_close_button"),
        ) {
          Icon(
            imageVector = Icons.Outlined.Close,
            contentDescription = stringResource(R.string.cd_hub_close),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }

    // Live status pill strip
    Row(
      modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      HubStatusPill(
        label = if (status == ServerStatus.RUNNING) "Server :$port" else "Server OFF",
        active = status == ServerStatus.RUNNING,
      )
      HubStatusPill(
        label =
          when {
            waUnreadCount > 0 -> "WA $waUnreadCount new"
            waConnectionState == "open" -> "WA Live"
            else -> "WA ${waConnectionState.replaceFirstChar { it.uppercaseChar() }}"
          },
        active = waConnectionState == "open" || waUnreadCount > 0,
      )
      if (activeDownloadCount > 0) {
        HubStatusPill(label = "$activeDownloadCount DL", active = true)
      }
      if (notificationCount > 0) {
        HubStatusPill(label = "$notificationCount Alerts", active = true)
      }
      if (isPowerSaveMode) {
        HubStatusPill(label = "Power Save", active = false)
      }
    }
  }
}

@Composable
private fun HubStatusPill(label: String, active: Boolean) {
  Surface(
    shape = RoundedCornerShape(999.dp),
    color =
      if (active) MaterialTheme.colorScheme.primaryContainer
      else MaterialTheme.colorScheme.surfaceContainerHigh,
    border =
      BorderStroke(
        width = 1.dp,
        color =
          if (active) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
          else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
      ),
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall,
      fontWeight = FontWeight.SemiBold,
      color =
        if (active) MaterialTheme.colorScheme.onPrimaryContainer
        else MaterialTheme.colorScheme.onSurfaceVariant,
      maxLines = 1,
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
    )
  }
}

@Composable
private fun ServerAddressCard(
  url: String,
  isRunning: Boolean,
  isStarting: Boolean,
  isHttps: Boolean,
  copied: Boolean,
  onCopy: () -> Unit,
  onShowQr: () -> Unit,
) {
  Surface(
    modifier =
      Modifier.fillMaxWidth()
        .heightIn(min = 48.dp)
        .clip(RoundedCornerShape(18.dp))
        .clickable(onClick = onCopy)
        .testTag("hub_server_address_card"),
    shape = RoundedCornerShape(18.dp),
    color = MaterialTheme.colorScheme.surface,
    border =
      BorderStroke(
        width = 1.dp,
        color =
          if (isRunning) MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
          else MaterialTheme.colorScheme.outline,
      ),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Text(
            text = "ACTIVE SERVER ADDRESS",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            letterSpacing = 0.9.sp,
          )
          Surface(
            shape = RoundedCornerShape(6.dp),
            color =
              if (isHttps) MaterialTheme.colorScheme.tertiary.copy(alpha = 0.16f)
              else MaterialTheme.colorScheme.surfaceVariant,
          ) {
            Text(
              text = if (isHttps) "HTTPS TLS" else "HTTP",
              style = MaterialTheme.typography.labelSmall,
              color =
                if (isHttps) MaterialTheme.colorScheme.tertiary
                else MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            )
          }
        }
        Text(
          text = url,
          style = MaterialTheme.typography.titleMedium,
          fontFamily = FontFamily.Monospace,
          fontWeight = FontWeight.Bold,
          color =
            if (isRunning) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.testTag("hub_server_address_text"),
        )
        Text(
          text =
            when {
              copied -> "Copied to clipboard"
              isRunning -> "Tap card to copy LAN URL"
              isStarting -> "Server is starting…"
              else -> "Server stopped — tap Start Server"
            },
          style = MaterialTheme.typography.bodySmall,
          color =
            if (copied) MaterialTheme.colorScheme.tertiary
            else MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      Spacer(modifier = Modifier.width(6.dp))
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = MaterialTheme.colorScheme.surfaceContainerHigh,
          modifier =
            Modifier.size(48.dp)
              .clip(RoundedCornerShape(12.dp))
              .clickable(onClick = onShowQr)
              .testTag("hub_qr_button"),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = Icons.Outlined.QrCode2,
              contentDescription = stringResource(R.string.cd_hub_qr_code),
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(22.dp),
            )
          }
        }
        Surface(
          shape = RoundedCornerShape(12.dp),
          color =
            if (copied) MaterialTheme.colorScheme.tertiary.copy(alpha = 0.18f)
            else MaterialTheme.colorScheme.primaryContainer,
          modifier =
            Modifier.size(48.dp)
              .clip(RoundedCornerShape(12.dp))
              .clickable(onClick = onCopy)
              .testTag("hub_copy_button"),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = if (copied) Icons.Outlined.Check else Icons.Outlined.ContentCopy,
              contentDescription = stringResource(R.string.cd_hub_copy_address),
              tint =
                if (copied) MaterialTheme.colorScheme.tertiary
                else MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(20.dp),
            )
          }
        }
      }
    }
  }
}

@Composable
private fun PermissionWarningCard(
  missingFullScreen: Boolean,
  missingExactAlarm: Boolean,
  onOpenFullScreenSettings: () -> Unit,
  onOpenExactAlarmSettings: () -> Unit,
) {
  Surface(
    modifier = Modifier.fillMaxWidth().testTag("hub_permission_warning_card"),
    shape = RoundedCornerShape(14.dp),
    color = MaterialTheme.colorScheme.surfaceContainerHigh,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f)),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(
          imageVector = Icons.Outlined.WarningAmber,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.error,
          modifier = Modifier.size(20.dp),
        )
        Text(
          text = "Android 14+ Reminder Permissions Needed",
          style = MaterialTheme.typography.labelLarge,
          color = MaterialTheme.colorScheme.onSurface,
        )
      }
      Text(
        text = "Fallback heads-up notifications and inexact alarms are active until granted.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        if (missingFullScreen) {
          OutlinedButton(
            onClick = onOpenFullScreenSettings,
            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("hub_perm_fsi_button"),
          ) {
            Icon(
              imageVector = Icons.Outlined.NotificationsActive,
              contentDescription = null,
              modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text("Full-Screen", maxLines = 1, overflow = TextOverflow.Ellipsis)
          }
        }
        if (missingExactAlarm) {
          OutlinedButton(
            onClick = onOpenExactAlarmSettings,
            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("hub_perm_alarm_button"),
          ) {
            Icon(
              imageVector = Icons.Outlined.Schedule,
              contentDescription = null,
              modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text("Exact Alarm", maxLines = 1, overflow = TextOverflow.Ellipsis)
          }
        }
      }
    }
  }
}

@Composable
private fun HubStatCard(
  modifier: Modifier = Modifier,
  icon: ImageVector,
  iconTint: Color,
  label: String,
  value: String,
  sublabel: String,
  iconContentDescription: String? = null,
  gaugeProgress: Float? = null,
  gaugeColor: Color = iconTint,
  pulseGauge: Boolean = false,
  onClick: (() -> Unit)? = null,
) {
  val animatedGaugeColor by animateColorAsState(
    targetValue = gaugeColor,
    animationSpec = tween(durationMillis = 450, easing = FastOutSlowInEasing),
    label = "hub_stat_gauge_color",
  )
  val animatedProgress by animateFloatAsState(
    targetValue = (gaugeProgress ?: 0f).coerceIn(0f, 1f),
    animationSpec = tween(durationMillis = 680, easing = FastOutSlowInEasing),
    label = "hub_stat_gauge_progress",
  )
  val pulseScale =
    if (pulseGauge && gaugeProgress != null) {
      val transition = rememberInfiniteTransition(label = "hub_stat_pulse")
      transition.animateFloat(
        initialValue = 0.08f,
        targetValue = 0.24f,
        animationSpec =
          infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
          ),
        label = "hub_stat_pulse_alpha",
      ).value
    } else {
      0f
    }

  Surface(
    modifier =
      modifier.let { base ->
        if (onClick != null) {
          base.heightIn(min = 48.dp).clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick)
        } else {
          base
        }
      },
    shape = RoundedCornerShape(16.dp),
    color = MaterialTheme.colorScheme.surface,
    border =
      BorderStroke(
        width = 1.dp,
        color =
          if (onClick != null) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
          else MaterialTheme.colorScheme.outline.copy(alpha = 0.7f),
      ),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        if (gaugeProgress != null) {
          val trackColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.28f)
          Box(
            modifier = Modifier.size(34.dp),
            contentAlignment = Alignment.Center,
          ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
              if (pulseScale > 0f) {
                drawCircle(color = animatedGaugeColor.copy(alpha = pulseScale))
              }
              val strokeWidth = 3.dp.toPx()
              drawCircle(
                color = trackColor,
                style = Stroke(width = strokeWidth),
              )
              drawArc(
                color = animatedGaugeColor,
                startAngle = -90f,
                sweepAngle = 360f * animatedProgress,
                useCenter = false,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
              )
            }
            Icon(
              imageVector = icon,
              contentDescription = iconContentDescription,
              tint = animatedGaugeColor,
              modifier = Modifier.size(16.dp),
            )
          }
        } else {
          Icon(
            imageVector = icon,
            contentDescription = iconContentDescription,
            tint = iconTint,
            modifier = Modifier.size(18.dp),
          )
        }
        Text(
          text = label,
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      Text(
        text = value,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Text(
        text = sublabel,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
private fun HubLiveTransfersStrip(
  transfers: List<ActiveTransferEntry>,
) {
  Surface(
    modifier = Modifier.fillMaxWidth().testTag("hub_live_transfers_strip"),
    shape = RoundedCornerShape(16.dp),
    color = MaterialTheme.colorScheme.surface,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "LIVE TRANSFERS",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.primary,
          letterSpacing = 1.0.sp,
          fontWeight = FontWeight.SemiBold,
        )
        Text(
          text = "${transfers.size} active",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.tertiary,
          fontWeight = FontWeight.Bold,
        )
      }
      transfers.take(3).forEach { entry ->
        val isUpload = entry.direction.equals("upload", ignoreCase = true)
        val tint = if (isUpload) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.tertiary
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Icon(
              imageVector = if (isUpload) Icons.Outlined.ArrowUpward else Icons.Outlined.ArrowDownward,
              contentDescription = if (isUpload) "Upload" else "Download",
              tint = tint,
              modifier = Modifier.size(14.dp),
            )
            Text(
              text = entry.fileName,
              style = MaterialTheme.typography.labelMedium,
              fontWeight = FontWeight.Medium,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f),
            )
            Text(
              text =
                if (entry.totalBytes > 0L) "${entry.progressPercent}% • ${DeviceStats.formatRateBytes(entry.speedBytesPerSec)}"
                else DeviceStats.formatRateBytes(entry.speedBytesPerSec),
              style = MaterialTheme.typography.labelSmall,
              color = tint,
            )
          }
          if (entry.totalBytes > 0L) {
            LinearProgressIndicator(
              progress = { (entry.progressPercent / 100f).coerceIn(0f, 1f) },
              modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(999.dp)),
              color = tint,
            )
          } else {
            LinearProgressIndicator(
              modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(999.dp)),
              color = tint,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun QuickHardwareControlsRow(
  torchOn: Boolean,
  torchSupported: Boolean,
  ringerMode: String,
  keepAwake: Boolean,
  brightnessPercent: Int,
  autoBrightness: Boolean,
  notice: String?,
  onToggleTorch: () -> Unit,
  onCycleRinger: () -> Unit,
  onToggleKeepAwake: () -> Unit,
  onCycleBrightness: () -> Unit,
) {
  Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      QuickControlChip(
        modifier = Modifier.weight(1f).testTag("hub_quick_torch"),
        icon = if (torchOn) Icons.Outlined.FlashlightOn else Icons.Outlined.FlashlightOff,
        label = if (!torchSupported) "No Torch" else if (torchOn) "Torch On" else "Torch",
        active = torchOn,
        onClick = onToggleTorch,
      )
      val ringerIcon =
        when (ringerMode) {
          "silent" -> Icons.Outlined.NotificationsOff
          "vibrate" -> Icons.Outlined.Vibration
          else -> Icons.AutoMirrored.Outlined.VolumeUp
        }
      val ringerLabel =
        when (ringerMode) {
          "silent" -> "Silent"
          "vibrate" -> "Vibrate"
          else -> "Ring"
        }
      QuickControlChip(
        modifier = Modifier.weight(1f).testTag("hub_quick_ringer"),
        icon = ringerIcon,
        label = ringerLabel,
        active = ringerMode != "normal",
        onClick = onCycleRinger,
      )
      QuickControlChip(
        modifier = Modifier.weight(1f).testTag("hub_quick_awake"),
        icon = Icons.Outlined.ScreenLockPortrait,
        label = if (keepAwake) "Awake On" else "Awake",
        active = keepAwake,
        onClick = onToggleKeepAwake,
      )
      QuickControlChip(
        modifier = Modifier.weight(1f).testTag("hub_quick_brightness"),
        icon = Icons.Outlined.BrightnessHigh,
        label = if (autoBrightness) "Auto" else "$brightnessPercent%",
        active = brightnessPercent >= 80,
        onClick = onCycleBrightness,
      )
    }
    AnimatedVisibility(visible = !notice.isNullOrBlank()) {
      Text(
        text = notice.orEmpty(),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(horizontal = 4.dp).testTag("hub_quick_control_notice"),
      )
    }
  }
}

@Composable
private fun QuickControlChip(
  modifier: Modifier = Modifier,
  icon: ImageVector,
  label: String,
  active: Boolean,
  onClick: () -> Unit,
) {
  Surface(
    modifier =
      modifier
        .heightIn(min = 52.dp)
        .clip(RoundedCornerShape(14.dp))
        .clickable(onClick = onClick),
    shape = RoundedCornerShape(14.dp),
    color =
      if (active) MaterialTheme.colorScheme.primaryContainer
      else MaterialTheme.colorScheme.surface,
    border =
      BorderStroke(
        width = 1.dp,
        color =
          if (active) MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)
          else MaterialTheme.colorScheme.outline.copy(alpha = 0.75f),
      ),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 8.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
      Icon(
        imageVector = icon,
        contentDescription = label,
        tint =
          if (active) MaterialTheme.colorScheme.primary
          else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(18.dp),
      )
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
        color =
          if (active) MaterialTheme.colorScheme.onPrimaryContainer
          else MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
private fun HubActionTile(
  modifier: Modifier = Modifier,
  icon: ImageVector,
  accentColor: Color,
  title: String,
  subtitle: String,
  contentDescription: String,
  badgeCount: Int = 0,
  highlighted: Boolean = false,
  isProLocked: Boolean = false,
  onClick: () -> Unit,
) {
  Surface(
    modifier =
      modifier
        .heightIn(min = 84.dp)
        .clip(RoundedCornerShape(16.dp))
        .alpha(if (isProLocked) 0.78f else 1f)
        .clickable(onClick = onClick),
    shape = RoundedCornerShape(16.dp),
    color =
      if (highlighted) MaterialTheme.colorScheme.primaryContainer
      else MaterialTheme.colorScheme.surface,
    border =
      BorderStroke(
        width = 1.dp,
        color =
          if (highlighted) accentColor.copy(alpha = 0.7f)
          else if (isProLocked) MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
          else MaterialTheme.colorScheme.outline.copy(alpha = 0.8f),
      ),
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
        Icon(
          imageVector = icon,
          contentDescription = contentDescription,
          tint = if (isProLocked) MaterialTheme.colorScheme.onSurfaceVariant else accentColor,
          modifier = Modifier.size(22.dp),
        )
        if (isProLocked) {
          ProLockBadge()
        } else if (badgeCount > 0) {
          Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primary,
          ) {
            Text(
              text = if (badgeCount > 99) "99+" else "$badgeCount",
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.onPrimary,
              modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            )
          }
        }
      }
      Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Bold,
        color =
          if (highlighted) MaterialTheme.colorScheme.onPrimaryContainer
          else MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Text(
        text = subtitle,
        style = MaterialTheme.typography.bodySmall,
        color =
          if (highlighted) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.82f)
          else MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
private fun HubBottomWideCard(
  modifier: Modifier = Modifier,
  icon: ImageVector,
  accentColor: Color,
  title: String,
  subtitle: String,
  contentDescription: String,
  badgeCount: Int = 0,
  highlighted: Boolean = false,
  isProLocked: Boolean = false,
  onClick: () -> Unit,
) {
  Surface(
    modifier =
      modifier
        .fillMaxWidth()
        .heightIn(min = 64.dp)
        .clip(RoundedCornerShape(16.dp))
        .alpha(if (isProLocked) 0.78f else 1f)
        .clickable(onClick = onClick),
    shape = RoundedCornerShape(16.dp),
    color =
      if (highlighted) MaterialTheme.colorScheme.primaryContainer
      else MaterialTheme.colorScheme.surface,
    border =
      BorderStroke(
        width = 1.dp,
        color =
          if (highlighted) accentColor.copy(alpha = 0.7f)
          else if (isProLocked) MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
          else MaterialTheme.colorScheme.outline.copy(alpha = 0.8f),
      ),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Surface(
        shape = RoundedCornerShape(12.dp),
        color =
          if (highlighted) MaterialTheme.colorScheme.surface.copy(alpha = 0.28f)
          else if (isProLocked) MaterialTheme.colorScheme.surfaceVariant
          else accentColor.copy(alpha = 0.14f),
        modifier = Modifier.size(42.dp),
      ) {
        Box(contentAlignment = Alignment.Center) {
          Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (isProLocked) MaterialTheme.colorScheme.onSurfaceVariant else accentColor,
            modifier = Modifier.size(22.dp),
          )
        }
      }
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text = title,
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.Bold,
          color =
            if (highlighted) MaterialTheme.colorScheme.onPrimaryContainer
            else MaterialTheme.colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = subtitle,
          style = MaterialTheme.typography.bodySmall,
          color =
            if (highlighted) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.84f)
            else MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      if (isProLocked) {
        ProLockBadge()
      } else if (badgeCount > 0) {
        Surface(
          shape = CircleShape,
          color = MaterialTheme.colorScheme.primary,
        ) {
          Text(
            text = if (badgeCount > 99) "99+" else "$badgeCount",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
          )
        }
      }
      Icon(
        imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
        contentDescription = null,
        tint =
          if (highlighted) MaterialTheme.colorScheme.onPrimaryContainer
          else MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Composable
private fun HubCustomizeLayoutDialog(
  orderedIds: List<String>,
  pinnedIds: Set<String>,
  currentThemePreset: String,
  currentAccentHex: String? = null,
  isAdmin: Boolean = false,
  onSelectTheme: (String) -> Unit,
  onOpenAccentPicker: () -> Unit = {},
  onOpenAdminConsole: () -> Unit = {},
  onTogglePin: (String) -> Unit,
  onMove: (String, Int) -> Unit,
  onReset: () -> Unit,
  onDismiss: () -> Unit,
) {
  val labelMap =
    mapOf(
      HubLayoutPrefs.CARD_BROWSE_FILES to "Browse Files",
      HubLayoutPrefs.CARD_WIFI_DIRECT to "Wi-Fi Direct",
      HubLayoutPrefs.CARD_WHATSAPP to "WhatsApp",
      HubLayoutPrefs.CARD_ALERTS to "Alerts & Clipboard",
      HubLayoutPrefs.CARD_ASSISTANT to "AI Assistant",
      HubLayoutPrefs.CARD_QUICK_CONTROLS to "Quick Controls",
      HubLayoutPrefs.CARD_PHONE to "Phone & SMS",
      HubLayoutPrefs.CARD_PLAY_MUSIC to "Music Player",
      HubLayoutPrefs.CARD_TOGGLE_SERVER to "Start / Stop Server",
      HubLayoutPrefs.CARD_AUDIO_CONTROLS to "Audio Controls",
      HubLayoutPrefs.CARD_PLAY_CHESS to "Play Chess",
      HubLayoutPrefs.CARD_PLAY_LUDO to "Play Ludo",
      HubLayoutPrefs.CARD_OPEN_WEB_UI to "Open ES5 Web UI",
      HubLayoutPrefs.CARD_WEB_BROWSER to "Web Browser",
    )

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Hub Settings & Customization") },
    text = {
      Column(
        modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Text(
          text = "COLOR SCHEME (${ServerHubThemeOptions.size})",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.primary,
          fontWeight = FontWeight.Bold,
        )
        Column(
          modifier = Modifier.fillMaxWidth(),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          ServerHubThemeOptions.chunked(2).forEach { pair ->
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              pair.forEach { opt ->
                val selected = currentThemePreset == opt.id
                Surface(
                  onClick = { onSelectTheme(opt.id) },
                  shape = RoundedCornerShape(14.dp),
                  color =
                    if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f)
                    else MaterialTheme.colorScheme.surfaceContainer,
                  border =
                    BorderStroke(
                      width = if (selected) 1.5.dp else 1.dp,
                      color =
                        if (selected) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                    ),
                  modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("hub_theme_chip_${opt.id}"),
                ) {
                  Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                  ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                      Box(
                        modifier =
                          Modifier.size(12.dp)
                            .clip(CircleShape)
                            .background(opt.backgroundSwatch),
                      )
                      Box(
                        modifier =
                          Modifier.size(12.dp)
                            .clip(CircleShape)
                            .background(opt.primarySwatch),
                      )
                      Box(
                        modifier =
                          Modifier.size(12.dp)
                            .clip(CircleShape)
                            .background(opt.secondarySwatch),
                      )
                    }
                    Text(
                      text = opt.label,
                      style = MaterialTheme.typography.labelMedium,
                      fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                      modifier = Modifier.weight(1f),
                    )
                  }
                }
              }
              if (pair.size == 1) {
                Spacer(modifier = Modifier.weight(1f))
              }
            }
          }
        }

        Spacer(modifier = Modifier.height(4.dp))
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = MaterialTheme.colorScheme.surfaceContainer,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
          modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onOpenAccentPicker)
            .testTag("hub_customize_accent_row"),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            val dotHex = AccentColorEngine.normalizeHex(currentAccentHex) ?: AccentColorEngine.DEFAULT_ACCENT_HEX
            Box(
              modifier = Modifier
                .size(22.dp)
                .clip(CircleShape)
                .background(Color(AccentColorEngine.toArgb(dotHex))),
            )
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "Custom Accent Color",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
              )
              Text(
                text = "$dotHex • Synced to Web UI",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Icon(
              imageVector = Icons.Outlined.ColorLens,
              contentDescription = "Choose accent color",
              tint = MaterialTheme.colorScheme.primary,
            )
          }
        }
        if (isAdmin) {
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)),
            modifier = Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(12.dp))
              .clickable(onClick = onOpenAdminConsole)
              .testTag("hub_customize_admin_row"),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Icon(
                imageVector = Icons.Outlined.AdminPanelSettings,
                contentDescription = "Open Admin Console",
                tint = MaterialTheme.colorScheme.primary,
              )
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = "Admin Console",
                  style = MaterialTheme.typography.bodyMedium,
                  fontWeight = FontWeight.Bold,
                )
                Text(
                  text = "Users, plans & payment proofs",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
          }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
          text = "HUB CARDS LAYOUT",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.primary,
          fontWeight = FontWeight.Bold,
        )

        orderedIds.forEachIndexed { idx, id ->
          val pinned = id in pinnedIds
          Surface(
            shape = RoundedCornerShape(12.dp),
            color =
              if (pinned) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
              else MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = labelMap[id] ?: id,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (pinned) FontWeight.SemiBold else FontWeight.Normal,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              IconButton(onClick = { onMove(id, -1) }, enabled = idx > 0) {
                Icon(Icons.Outlined.ArrowUpward, contentDescription = "Move up", modifier = Modifier.size(18.dp))
              }
              IconButton(onClick = { onMove(id, 1) }, enabled = idx < orderedIds.lastIndex) {
                Icon(Icons.Outlined.ArrowDownward, contentDescription = "Move down", modifier = Modifier.size(18.dp))
              }
              IconButton(onClick = { onTogglePin(id) }) {
                Icon(
                  imageVector = Icons.Outlined.PushPin,
                  contentDescription = if (pinned) "Unpin card" else "Pin card",
                  tint = if (pinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                  modifier = Modifier.size(18.dp),
                )
              }
            }
          }
        }
      }
    },
    confirmButton = {
      Button(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
        Text("Done")
      }
    },
    dismissButton = {
      TextButton(onClick = onReset, modifier = Modifier.heightIn(min = 48.dp)) {
        Text("Reset Cards")
      }
    },
  )
}

@Composable
private fun FsiControlsBar(
  selectedIntervalMinutes: Int,
  snoozeEnabled: Boolean,
  nextTriggerMs: Long,
  exactAlarmGranted: Boolean,
  pauseReason: FsiScheduler.PauseReason,
  onSelectInterval: (Int) -> Unit,
  onOpenRules: () -> Unit,
  onDismiss: () -> Unit,
  onSnooze: () -> Unit,
) {
  val statusHint =
    remember(selectedIntervalMinutes, snoozeEnabled, nextTriggerMs, exactAlarmGranted, pauseReason) {
      when (pauseReason) {
        FsiScheduler.PauseReason.OFF ->
          if (!snoozeEnabled) "Alarms & snooze off • Call/Code/Bar"
          else "Reminders off"
        FsiScheduler.PauseReason.QUIET_HOURS -> "Paused: Quiet Hours"
        FsiScheduler.PauseReason.LOW_BATTERY -> "Paused: Low Battery"
        FsiScheduler.PauseReason.NONE -> {
          val mode = if (exactAlarmGranted) "exact" else "fallback"
          if (nextTriggerMs > System.currentTimeMillis()) {
            val remainMin =
              ((nextTriggerMs - System.currentTimeMillis() + 30_000L) / 60_000L).coerceAtLeast(1L)
            "Active • next in ~${remainMin}m ($mode)"
          } else {
            "Active • ${selectedIntervalMinutes}m ($mode)"
          }
        }
      }
    }

  val statusColor =
    when (pauseReason) {
      FsiScheduler.PauseReason.NONE -> MaterialTheme.colorScheme.tertiary
      FsiScheduler.PauseReason.QUIET_HOURS,
      FsiScheduler.PauseReason.LOW_BATTERY -> MaterialTheme.colorScheme.secondary
      FsiScheduler.PauseReason.OFF -> MaterialTheme.colorScheme.onSurfaceVariant
    }

  Column(
    modifier = Modifier.fillMaxWidth().testTag("hub_fsi_controls_bar"),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Text(
      text = "REMINDER & HUB ACTIONS",
      style = MaterialTheme.typography.labelMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      letterSpacing = 1.2.sp,
    )

    // Compact reminder status + interval selector card
    Surface(
      modifier = Modifier.fillMaxWidth(),
      color = MaterialTheme.colorScheme.surfaceContainer,
      shape = RoundedCornerShape(18.dp),
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
    ) {
      Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Surface(
            shape = RoundedCornerShape(8.dp),
            color = statusColor.copy(alpha = 0.16f),
            modifier = Modifier.testTag("hub_pause_status_pill"),
          ) {
            Text(
              text = statusHint,
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.SemiBold,
              color = statusColor,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            )
          }
          TextButton(
            onClick = onOpenRules,
            modifier = Modifier.heightIn(min = 48.dp).testTag("hub_rules_button"),
          ) {
            Icon(
              imageVector = Icons.Outlined.Tune,
              contentDescription = stringResource(R.string.cd_hub_rules),
              modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(stringResource(R.string.fsi_hub_rules), maxLines = 1)
          }
        }
        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          FsiScheduler.VALID_INTERVALS_MINUTES.forEach { minutes ->
            val selected = selectedIntervalMinutes == minutes
            val label = FsiScheduler.formatIntervalLabel(minutes)
            FilterChip(
              selected = selected,
              onClick = { onSelectInterval(minutes) },
              label = { Text(label) },
              modifier = Modifier.heightIn(min = 48.dp).testTag("hub_interval_chip_$label"),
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

    // Snooze card only shown when Snooze is enabled
    if (snoozeEnabled) {
      HubBottomWideCard(
        modifier = Modifier.testTag("hub_snooze_button"),
        icon = Icons.Outlined.AccessAlarm,
        accentColor = MaterialTheme.colorScheme.primary,
        title =
          if (selectedIntervalMinutes > FsiScheduler.INTERVAL_OFF) {
            "${stringResource(R.string.fsi_hub_snooze)} (${selectedIntervalMinutes}m)"
          } else {
            stringResource(R.string.fsi_hub_snooze)
          },
        subtitle =
          if (selectedIntervalMinutes > FsiScheduler.INTERVAL_OFF) {
            "Pause alerts & close Hub for ${selectedIntervalMinutes} minute(s)"
          } else {
            "Select an interval above to enable snooze"
          },
        contentDescription = stringResource(R.string.fsi_hub_snooze),
        highlighted = selectedIntervalMinutes > FsiScheduler.INTERVAL_OFF,
        onClick = {
          if (selectedIntervalMinutes > FsiScheduler.INTERVAL_OFF) {
            onSnooze()
          }
        },
      )
    }

    HubBottomWideCard(
      modifier = Modifier.testTag("hub_dismiss_button"),
      icon = Icons.Outlined.Close,
      accentColor = MaterialTheme.colorScheme.onSurfaceVariant,
      title = stringResource(R.string.fsi_hub_dismiss),
      subtitle = "Close Server Hub and return to your screen",
      contentDescription = stringResource(R.string.fsi_hub_dismiss),
      highlighted = false,
      onClick = onDismiss,
    )
  }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun LazyEmbeddedWebUiPane(
  visible: Boolean,
  isServerRunning: Boolean,
  targetUrl: String,
  routeNonce: Int,
  allowedLanIp: String,
  allowedPort: Int,
  pinSessionAuthorized: Boolean,
  onStartServer: () -> Unit,
  onBackToHub: () -> Unit,
) {
  val resolvedPort =
    remember(targetUrl, allowedPort) {
      runCatching { Uri.parse(targetUrl).port }.getOrNull()?.takeIf { it > 0 } ?: allowedPort
    }
  val currentAllowedPort by rememberUpdatedState(resolvedPort)
  val currentPinAuthorized by rememberUpdatedState(pinSessionAuthorized)
  var loadProgress by remember { mutableIntStateOf(0) }
  var webViewRef by remember { mutableStateOf<WebView?>(null) }
  var lastAppliedNonce by remember { mutableIntStateOf(0) }
  var lastVisibility by remember { mutableStateOf(visible) }
  var alreadyDestroyed by remember { mutableStateOf(false) }
  var pendingFileChooserCallback by remember { mutableStateOf<ValueCallback<Array<Uri>>?>(null) }
  var pendingFsiFileChooserRequest by remember { mutableStateOf<FsiFileChooserRequest?>(null) }
  var customFullscreenView by remember { mutableStateOf<View?>(null) }
  var customFullscreenCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }

  fun closeCustomFullscreenView() {
    runCatching { customFullscreenCallback?.onCustomViewHidden() }
    customFullscreenCallback = null
    customFullscreenView = null
  }

  BackHandler(enabled = visible) {
    if (customFullscreenView != null) {
      closeCustomFullscreenView()
    } else if (webViewRef?.canGoBack() == true) {
      webViewRef?.goBack()
    } else {
      onBackToHub()
    }
  }

  DisposableEffect(Unit) {
    onDispose {
      closeCustomFullscreenView()
      pendingFileChooserCallback?.onReceiveValue(null)
      pendingFileChooserCallback = null
      // WebView destruction is owned exclusively by AndroidView.onRelease to avoid double-destroy.
    }
  }

  Surface(
    modifier =
      Modifier.fillMaxSize()
        .zIndex(if (visible) 2f else -1f)
        .alpha(if (visible) 1f else 0f),
    color = MaterialTheme.colorScheme.background,
  ) {
    Box(
      modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
      if (!isServerRunning) {
        if (visible) {
          Column(
            modifier =
              Modifier.align(Alignment.Center).padding(24.dp).testTag("hub_webui_stopped_state"),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Icon(
              imageVector = Icons.Outlined.Language,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(44.dp),
            )
            Text(
              text = "Local server is stopped",
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
              text = "Start the server to load the ES5 Web UI at $targetUrl",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(
              onClick = onStartServer,
              modifier = Modifier.heightIn(min = 48.dp).testTag("hub_webui_start_server_button"),
            ) {
              Icon(imageVector = Icons.Outlined.PlayArrow, contentDescription = null)
              Spacer(modifier = Modifier.width(6.dp))
              Text(stringResource(R.string.action_start_server))
            }
            TextButton(
              onClick = onBackToHub,
              modifier = Modifier.heightIn(min = 48.dp),
            ) {
              Text(stringResource(R.string.fsi_hub_back_to_hub))
            }
          }
        }
      } else {
        AndroidView(
          modifier = Modifier.fillMaxSize().testTag("hub_embedded_webview"),
          factory = { ctx ->
            WebView(ctx).apply {
              layoutParams =
                ViewGroup.LayoutParams(
                  ViewGroup.LayoutParams.MATCH_PARENT,
                  ViewGroup.LayoutParams.MATCH_PARENT,
                )
              // Let Chromium manage its own compositor layer to avoid renderer GPU OOM crashes.
              CookieManager.getInstance().setAcceptCookie(true)
              CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
              settings.javaScriptEnabled = true
              settings.domStorageEnabled = true
              settings.mediaPlaybackRequiresUserGesture = false
              settings.allowFileAccess = false
              settings.allowContentAccess = true
              @Suppress("DEPRECATION")
              settings.allowFileAccessFromFileURLs = false
              @Suppress("DEPRECATION")
              settings.allowUniversalAccessFromFileURLs = false
              settings.useWideViewPort = true
              settings.loadWithOverviewMode = true
              settings.setSupportZoom(true)
              settings.builtInZoomControls = true
              settings.displayZoomControls = false
              settings.textZoom = 100
              settings.layoutAlgorithm = WebSettings.LayoutAlgorithm.TEXT_AUTOSIZING
              settings.offscreenPreRaster = false
              settings.cacheMode = WebSettings.LOAD_DEFAULT
              settings.mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
              attachWebViewMouseNavigation(this, onNavigateBack = onBackToHub)
              webChromeClient =
                object : WebChromeClient() {
                  override fun onProgressChanged(view: WebView?, newProgress: Int) {
                    loadProgress = newProgress
                  }

                  override fun onConsoleMessage(consoleMessage: ConsoleMessage?): Boolean {
                    if (consoleMessage != null) {
                      Log.d(
                        "HubWebView",
                        "[${consoleMessage.messageLevel()}] ${consoleMessage.message()} (${consoleMessage.sourceId()}:${consoleMessage.lineNumber()})",
                      )
                    }
                    return false
                  }

                  override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                    if (view == null) {
                      callback?.onCustomViewHidden()
                      return
                    }
                    customFullscreenCallback?.onCustomViewHidden()
                    customFullscreenView = view
                    customFullscreenCallback = callback
                  }

                  override fun onHideCustomView() {
                    customFullscreenCallback = null
                    customFullscreenView = null
                  }

                  override fun onShowFileChooser(
                    webView: WebView?,
                    filePathCallback: ValueCallback<Array<Uri>>?,
                    fileChooserParams: FileChooserParams?,
                  ): Boolean {
                    pendingFileChooserCallback?.onReceiveValue(null)
                    pendingFileChooserCallback = filePathCallback
                    pendingFsiFileChooserRequest =
                      FsiFileChooserRequest.fromWebViewParams(fileChooserParams)
                    return true
                  }
                }
              webViewClient =
                object : WebViewClient() {
                  override fun shouldInterceptRequest(
                    view: WebView?,
                    request: WebResourceRequest?,
                  ): WebResourceResponse? {
                    val req = request ?: return null
                    return HubLocalMediaInterceptor.intercept(
                      context = view?.context ?: ctx,
                      request = req,
                      allowedPort = currentAllowedPort,
                      pinSessionAuthorized = currentPinAuthorized,
                    )
                  }

                  override fun shouldOverrideUrlLoading(
                    view: WebView?,
                    request: WebResourceRequest?,
                  ): Boolean {
                    val uri = request?.url ?: return false
                    val scheme = uri.scheme?.lowercase(Locale.US).orEmpty()
                    val host = uri.host?.lowercase(Locale.US).orEmpty()
                    if (scheme == "http" || scheme == "https") {
                      val isLocalHost =
                        host == "127.0.0.1" ||
                          host == "localhost" ||
                          host == "::1" ||
                          (allowedLanIp.isNotBlank() && host == allowedLanIp.lowercase(Locale.US))
                      if (isLocalHost) {
                        return false
                      }
                      return false
                    }
                    if (scheme == "mailto" || scheme == "tel" || scheme == "whatsapp") {
                      runCatching {
                        view?.context?.startActivity(Intent(Intent.ACTION_VIEW, uri))
                      }
                      return true
                    }
                    return false
                  }

                  override fun onReceivedError(
                    view: WebView?,
                    request: WebResourceRequest?,
                    error: WebResourceError?,
                  ) {
                    Log.w(
                      "HubWebView",
                      "WebView error (${error?.errorCode}): ${error?.description} url=${request?.url}",
                    )
                  }

                  override fun onReceivedHttpError(
                    view: WebView?,
                    request: WebResourceRequest?,
                    errorResponse: WebResourceResponse?,
                  ) {
                    Log.w(
                      "HubWebView",
                      "WebView HTTP ${errorResponse?.statusCode} ${errorResponse?.reasonPhrase} url=${request?.url}",
                    )
                  }

                  @SuppressLint("WebViewClientOnReceivedSslError")
                  override fun onReceivedSslError(
                    view: WebView?,
                    handler: SslErrorHandler?,
                    error: SslError?,
                  ) {
                    // Allow self-signed TLS for local loopback/LAN inside the embedded hub WebView.
                    val host = runCatching { Uri.parse(error?.url).host?.lowercase(Locale.US) }.getOrNull()
                    if (
                      host == "127.0.0.1" ||
                        host == "localhost" ||
                        (allowedLanIp.isNotBlank() && host == allowedLanIp.lowercase(Locale.US))
                    ) {
                      handler?.proceed()
                    } else {
                      handler?.cancel()
                    }
                  }

                  override fun onRenderProcessGone(
                    view: WebView?,
                    detail: RenderProcessGoneDetail?,
                  ): Boolean {
                    if (view === webViewRef) {
                      webViewRef = null
                    }
                    if (!alreadyDestroyed) {
                      alreadyDestroyed = true
                      view?.let { wv ->
                        runCatching { wv.stopLoading() }
                        runCatching { wv.webChromeClient = null }
                        runCatching { wv.webViewClient = WebViewClient() }
                        runCatching { (wv.parent as? ViewGroup)?.removeView(wv) }
                        runCatching { wv.removeAllViews() }
                        runCatching { wv.destroy() }
                      }
                    }
                    onBackToHub()
                    return true
                  }
                }
              lastAppliedNonce = routeNonce
              loadUrl(targetUrl)
              webViewRef = this
            }
          },
          update = { wv ->
            wv.visibility = if (visible) View.VISIBLE else View.GONE
            if (visible != lastVisibility) {
              lastVisibility = visible
              if (visible) {
                wv.onResume()
                wv.resumeTimers()
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                  runCatching {
                    wv.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, false)
                  }
                }
              } else {
                wv.onPause()
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                  runCatching {
                    wv.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_WAIVED, true)
                  }
                }
              }
            }
            if (wv.url.isNullOrBlank() || lastAppliedNonce != routeNonce) {
              lastAppliedNonce = routeNonce
              wv.loadUrl(targetUrl)
            }
          },
          onRelease = { wv ->
            if (webViewRef === wv) {
              webViewRef = null
            }
            if (!alreadyDestroyed) {
              alreadyDestroyed = true
              runCatching { wv.stopLoading() }
              runCatching { wv.webChromeClient = null }
              runCatching { wv.webViewClient = WebViewClient() }
              runCatching { (wv.parent as? ViewGroup)?.removeView(wv) }
              runCatching { wv.removeAllViews() }
              runCatching { wv.destroy() }
            }
          },
        )

        val fullscreenView = customFullscreenView
        if (fullscreenView != null && visible) {
          Box(
            modifier =
              Modifier.fillMaxSize()
                .background(Color.Black)
                .zIndex(5f)
                .testTag("hub_webview_fullscreen_video"),
          ) {
            AndroidView(
              modifier = Modifier.fillMaxSize(),
              factory = { ctx ->
                FrameLayout(ctx).apply {
                  (fullscreenView.parent as? ViewGroup)?.removeView(fullscreenView)
                  addView(
                    fullscreenView,
                    FrameLayout.LayoutParams(
                      ViewGroup.LayoutParams.MATCH_PARENT,
                      ViewGroup.LayoutParams.MATCH_PARENT,
                    ),
                  )
                }
              },
            )
          }
        }

        if (visible && loadProgress in 1..99) {
          LinearProgressIndicator(
            progress = { loadProgress / 100f },
            modifier = Modifier.fillMaxWidth().height(3.dp).align(Alignment.TopCenter),
            color = MaterialTheme.colorScheme.primary,
          )
        }
      }

      pendingFsiFileChooserRequest?.let { req ->
        InAppFsiFileSelectorDialog(
          request = req,
          onFilesSelected = { uris ->
            val cb = pendingFileChooserCallback
            pendingFileChooserCallback = null
            pendingFsiFileChooserRequest = null
            cb?.onReceiveValue(uris)
          },
          onCancel = {
            val cb = pendingFileChooserCallback
            pendingFileChooserCallback = null
            pendingFsiFileChooserRequest = null
            cb?.onReceiveValue(null)
          },
        )
      }

      if (visible) {
        // Floating Back to Hub pill button
        Surface(
          modifier =
            Modifier.align(Alignment.BottomEnd)
              .padding(16.dp)
              .heightIn(min = 48.dp)
              .clip(RoundedCornerShape(24.dp))
              .clickable(onClick = onBackToHub)
              .testTag("hub_back_to_native_button"),
          shape = RoundedCornerShape(24.dp),
          color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.94f),
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)),
          shadowElevation = 6.dp,
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
              contentDescription = stringResource(R.string.cd_hub_back_to_hub),
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(18.dp),
            )
            Text(
              text = stringResource(R.string.fsi_hub_back_to_hub),
              style = MaterialTheme.typography.labelLarge,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.onSurface,
            )
          }
        }
      }
    }
  }
}

@Suppress("DEPRECATION")
private fun readNetworkDisplayInfo(context: Context, stats: DeviceStats): NetworkDisplayInfo {
  val hotspotActive =
    runCatching {
      val ifaces = NetworkInterface.getNetworkInterfaces() ?: return@runCatching false
      ifaces.toList().any { iface ->
        iface.isUp &&
          !iface.isLoopback &&
          (iface.name.startsWith("ap", ignoreCase = true) ||
            iface.name.startsWith("softap", ignoreCase = true) ||
            iface.name.startsWith("rndis", ignoreCase = true))
      }
    }.getOrDefault(false)

  if (hotspotActive && !stats.wifiConnected) {
    return NetworkDisplayInfo(
      title = "Hotspot Active",
      subtitle = "Serving on local AP",
    )
  }

  if (!stats.wifiConnected) {
    return NetworkDisplayInfo(
      title = "Offline / Cellular",
      subtitle = "Connect Wi-Fi or Hotspot",
    )
  }

  var rawSsid: String? = null
  runCatching {
    val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && cm != null) {
      val caps = cm.activeNetwork?.let { cm.getNetworkCapabilities(it) }
      if (caps != null && caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) {
        rawSsid = (caps.transportInfo as? WifiInfo)?.ssid
      }
    }
    val unknownSsid =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) WifiManager.UNKNOWN_SSID
      else "<unknown ssid>"
    if (rawSsid.isNullOrBlank() || rawSsid == unknownSsid || rawSsid == "<unknown ssid>") {
      val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
      rawSsid = wm?.connectionInfo?.ssid
    }
  }

  val unknownSsid =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) WifiManager.UNKNOWN_SSID
    else "<unknown ssid>"
  val cleanSsid =
    rawSsid
      ?.trim()
      ?.removePrefix("\"")
      ?.removeSuffix("\"")
      ?.takeIf { it.isNotBlank() && it != "<unknown ssid>" && it != unknownSsid }

  return if (cleanSsid != null) {
    NetworkDisplayInfo(
      title = cleanSsid,
      subtitle = stats.formattedWifiSummary(),
    )
  } else {
    NetworkDisplayInfo(
      title = if (hotspotActive) "Wi-Fi + Hotspot" else "Wi-Fi Connected",
      subtitle = stats.formattedWifiSummary(),
    )
  }
}
