package com.example

import android.Manifest
import android.app.Application
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import android.os.PowerManager
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import android.net.Uri
import com.example.lanfilebox.HostAccessibilityManager
import com.example.lanfilebox.HostAudioManager
import com.example.lanfilebox.HostAudioStatus
import com.example.lanfilebox.HostBluetoothManager
import com.example.lanfilebox.HostBluetoothStatus
import com.example.lanfilebox.HostDisplayManager
import com.example.lanfilebox.HostLocationManager
import com.example.lanfilebox.HostNotificationManager
import com.example.lanfilebox.HostPhoneManager
import com.example.lanfilebox.HostPhoneStatus
import com.example.lanfilebox.HostPlaybackState
import com.example.lanfilebox.HostSmsManager
import com.example.lanfilebox.HostUtilitiesManager
import com.example.lanfilebox.HostUtilitiesStatus
import com.example.lanfilebox.IpBlocklistManager
import com.example.lanfilebox.ReportDispatchResult
import com.example.lanfilebox.ShareAccessManager
import com.example.lanfilebox.ShareLinkEntry
import com.example.lanfilebox.StorageVolumeInfo
import com.example.lanfilebox.StorageVolumeRegistry
import com.example.lanfilebox.TelemetryAndReportManager
import com.example.lanfilebox.TelemetrySnapshot
import com.example.lanfilebox.TlsCertificateInfo
import com.example.lanfilebox.TlsCertificateManager
import com.example.lanfilebox.TlsOperationResult
import com.example.lanfilebox.TrustedWifiSyncManager
import com.example.lanfilebox.TrustedWifiSyncState
import com.example.lanfilebox.cloud.CloudRepository
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class RootPreset(val label: String, val path: String)

data class MainUiState(
  val runtime: ServerRuntimeState = ServerRuntimeState(),
  val settings: ServerSettings = ServerSettings(),
  val deviceStats: DeviceStats = DeviceStats(100, false, 0L, 0L, 0L, 0),
  val discoveredIps: List<String> = emptyList(),
  val portInput: String = ServerPreferences.DEFAULT_PORT.toString(),
  val portError: String? = null,
  val storagePermissionGranted: Boolean = false,
  val notificationPermissionGranted: Boolean = true,
  val notificationListenerGranted: Boolean = false,
  val notificationCount: Int = 0,
  val cameraPermissionGranted: Boolean = false,
  val smsPermissionGranted: Boolean = false,
  val locationPermissionGranted: Boolean = false,
  val writeSettingsGranted: Boolean = false,
  val accessibilityEnabled: Boolean = false,
  val batteryOptimizationIgnored: Boolean = false,
  val overlayPermissionGranted: Boolean = false,
  val fullScreenIntentGranted: Boolean = true,
  val exactAlarmGranted: Boolean = true,
  val showQrCode: Boolean = true,
  val showSetupGuide: Boolean = false,
  val showLaunchSplash: Boolean = true,
  val showWalkthrough: Boolean = false,
  val isWalkthroughReplay: Boolean = false,
  val rootPresets: List<RootPreset> = emptyList(),
  val storageVolumes: List<StorageVolumeInfo> = emptyList(),
  val hostAudio: HostAudioStatus = HostAudioStatus(),
  val hostUtilities: HostUtilitiesStatus = HostUtilitiesStatus(),
  val hostPhone: HostPhoneStatus = HostPhoneStatus(),
  val hostBluetooth: HostBluetoothStatus = HostBluetoothStatus(),
  val telemetry: TelemetrySnapshot = TelemetrySnapshot(),
  val isTelemetrySyncing: Boolean = false,
  val showBugReportDialog: Boolean = false,
  val bugReportIncludeCrash: Boolean = false,
  val isSubmittingReport: Boolean = false,
  val lastReportResult: ReportDispatchResult? = null,
  val tlsInfo: TlsCertificateInfo = TlsCertificateInfo(),
  val httpsPortInput: String = ServerPreferences.DEFAULT_HTTPS_PORT.toString(),
  val httpsPortError: String? = null,
  val tlsBusy: Boolean = false,
  val tlsRestartRequired: Boolean = false,
  val currentWifiSsid: String? = null,
  val activeShares: List<ShareLinkEntry> = emptyList(),
  val wifiSync: TrustedWifiSyncState = TrustedWifiSyncState(),
  val blockedClientIps: Set<String> = emptySet(),
) {
  val isHttpsDisplayed: Boolean
    get() =
      if (runtime.status == ServerStatus.RUNNING) runtime.httpsActive
      else settings.httpsEnabled

  val activeDisplayScheme: String
    get() = if (isHttpsDisplayed) "https" else "http"

  val activeDisplayPort: Int
    get() =
      when {
        runtime.status == ServerStatus.RUNNING -> runtime.port
        settings.httpsEnabled -> settings.httpsPort
        else -> settings.port
      }

  val activeDisplayUrl: String
    get() {
      val ip =
        when {
          runtime.status == ServerStatus.RUNNING && runtime.primaryIp != "0.0.0.0" ->
            runtime.primaryIp
          settings.bindIp != ServerPreferences.BIND_ALL_INTERFACES -> settings.bindIp
          else -> discoveredIps.firstOrNull() ?: "127.0.0.1"
        }
      return "$activeDisplayScheme://$ip:$activeDisplayPort"
    }
}

class ServerViewModel(application: Application) : AndroidViewModel(application) {

  private val appContext = application.applicationContext
  private val prefs = ServerPreferences(appContext)
  private val statsProvider = DeviceStatsProvider(appContext)

  private val _uiState = MutableStateFlow(createInitialState())
  val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

  init {
    viewModelScope.launch {
      ServerRuntimeBus.state.collect { runtime ->
        _uiState.update { prev ->
          val stillNeedsRestart =
            if (runtime.status == ServerStatus.RUNNING) prev.tlsRestartRequired else false
          prev.copy(runtime = runtime, tlsRestartRequired = stillNeedsRestart)
        }
      }
    }
    viewModelScope.launch {
      HostAudioManager.statusState.collect { audio ->
        _uiState.update { it.copy(hostAudio = audio) }
      }
    }
    HostUtilitiesManager.init(appContext)
    viewModelScope.launch {
      HostUtilitiesManager.statusState.collect { utils ->
        _uiState.update { it.copy(hostUtilities = utils) }
      }
    }
    HostPhoneManager.init(appContext)
    viewModelScope.launch {
      HostPhoneManager.statusState.collect { phone ->
        _uiState.update { it.copy(hostPhone = phone) }
      }
    }
    HostBluetoothManager.init(appContext)
    viewModelScope.launch {
      HostBluetoothManager.statusState.collect { bt ->
        _uiState.update { it.copy(hostBluetooth = bt) }
      }
    }
    viewModelScope.launch {
      HostNotificationManager.state.collect { snap ->
        _uiState.update {
          it.copy(
            notificationListenerGranted = snap.accessGranted,
            notificationCount = snap.items.size,
          )
        }
      }
    }
    StorageVolumeRegistry.init(appContext)
    viewModelScope.launch {
      StorageVolumeRegistry.volumesState.collect { vols ->
        _uiState.update { it.copy(storageVolumes = vols) }
      }
    }
    TelemetryAndReportManager.getSnapshot(appContext)
    viewModelScope.launch {
      TelemetryAndReportManager.state.collect { snap ->
        _uiState.update { it.copy(telemetry = snap) }
      }
    }
    TrustedWifiSyncManager.init(appContext)
    viewModelScope.launch {
      TrustedWifiSyncManager.state.collect { syncState ->
        _uiState.update { it.copy(wifiSync = syncState) }
      }
    }
    IpBlocklistManager.init(appContext)
    viewModelScope.launch {
      IpBlocklistManager.blockedIps.collect { blocked ->
        _uiState.update { it.copy(blockedClientIps = blocked) }
      }
    }
    ensureAutoStartedOnLaunch()
    viewModelScope.launch {
      while (isActive) {
        refreshEnvironment()
        delay(5_000L)
      }
    }
    viewModelScope.launch {
      while (isActive) {
        if (_uiState.value.hostAudio.state == HostPlaybackState.PLAYING) {
          val live = HostAudioManager.snapshot(appContext)
          _uiState.update { it.copy(hostAudio = live) }
        }
        delay(1_000L)
      }
    }
  }

  private fun ensureAutoStartedOnLaunch() {
    val runtime = ServerRuntimeBus.state.value
    if (
      prefs.isStartOnBootEnabled() &&
        runtime.status == ServerStatus.STOPPED &&
        !runtime.stoppedByUser
    ) {
      runCatching { HttpFileServerService.startService(appContext) }
    }
  }

  private fun createInitialState(): MainUiState {
    val settings = prefs.load()
    return MainUiState(
      runtime = ServerRuntimeBus.state.value,
      settings = settings,
      deviceStats = statsProvider.getStats(File(settings.rootPath)),
      discoveredIps = NetworkUtils.getLocalIpv4Addresses(appContext),
      portInput = settings.port.toString(),
      httpsPortInput = settings.httpsPort.toString(),
      tlsInfo = TlsCertificateManager.inspect(appContext, settings.tlsMode),
      storagePermissionGranted = checkStoragePermission(),
      notificationPermissionGranted = checkNotificationPermission(),
      notificationListenerGranted = HostNotificationManager.isAccessGranted(appContext),
      cameraPermissionGranted = checkCameraPermission(),
      smsPermissionGranted = HostSmsManager.hasSmsPermissions(appContext),
      locationPermissionGranted = HostLocationManager.hasLocationPermission(appContext),
      writeSettingsGranted = HostDisplayManager.canWriteSettings(appContext),
      accessibilityEnabled = HostAccessibilityManager.isServiceEnabledInSettings(appContext),
      batteryOptimizationIgnored = checkBatteryOptimizationIgnored(),
      overlayPermissionGranted = FsiScheduler.canDrawOverlays(appContext),
      fullScreenIntentGranted = FsiScheduler.canUseFullScreenIntent(appContext),
      exactAlarmGranted = FsiScheduler.canScheduleExactAlarms(appContext),
      showLaunchSplash = true,
      showWalkthrough = !settings.onboardingCompleted,
      isWalkthroughReplay = false,
      rootPresets = buildRootPresets(),
      currentWifiSsid = TrustedWifiMonitor.readCurrentWifiSsid(appContext),
      activeShares = ShareAccessManager.listShares(appContext),
      blockedClientIps = IpBlocklistManager.getBlockedIps(appContext),
    )
  }

  fun refreshEnvironment() {
    val currentSettings = prefs.load()
    val ips = NetworkUtils.getLocalIpv4Addresses(appContext)
    val stats = statsProvider.getStats(File(currentSettings.rootPath))
    val tlsInfo = TlsCertificateManager.inspect(appContext, currentSettings.tlsMode)
    HostUtilitiesManager.refreshStatus(appContext)
    HostPhoneManager.refreshStatus(appContext)
    HostBluetoothManager.refreshStatus(appContext)
    val vols = StorageVolumeRegistry.refresh(appContext, File(currentSettings.rootPath))
    val notifSnap = HostNotificationManager.refreshSnapshot(appContext)
    val wifiSsid = TrustedWifiMonitor.readCurrentWifiSsid(appContext)
    val shares = ShareAccessManager.listShares(appContext)
    _uiState.update {
      it.copy(
        settings = currentSettings,
        deviceStats = stats,
        discoveredIps = ips,
        tlsInfo = tlsInfo,
        storagePermissionGranted = checkStoragePermission(),
        notificationPermissionGranted = checkNotificationPermission(),
        notificationListenerGranted = notifSnap.accessGranted,
        notificationCount = notifSnap.items.size,
        cameraPermissionGranted = checkCameraPermission(),
        smsPermissionGranted = HostSmsManager.hasSmsPermissions(appContext),
        locationPermissionGranted = HostLocationManager.hasLocationPermission(appContext),
        writeSettingsGranted = HostDisplayManager.canWriteSettings(appContext),
        accessibilityEnabled = HostAccessibilityManager.isServiceEnabledInSettings(appContext),
        batteryOptimizationIgnored = checkBatteryOptimizationIgnored(),
        overlayPermissionGranted = FsiScheduler.canDrawOverlays(appContext),
        fullScreenIntentGranted = FsiScheduler.canUseFullScreenIntent(appContext),
        exactAlarmGranted = FsiScheduler.canScheduleExactAlarms(appContext),
        storageVolumes = vols,
        currentWifiSsid = wifiSsid,
        activeShares = shares,
      )
    }
  }

  fun refreshStorageVolumes() {
    val root = prefs.getRootDirectory()
    val vols = StorageVolumeRegistry.reprobeDrives(appContext, root)
    _uiState.update { it.copy(storageVolumes = vols) }
  }

  fun toggleServer() {
    val status = _uiState.value.runtime.status
    if (status == ServerStatus.RUNNING || status == ServerStatus.STARTING) {
      ServerRuntimeBus.update { it.copy(stoppedByUser = true) }
      HttpFileServerService.stopService(appContext)
    } else {
      ServerRuntimeBus.update { it.copy(stoppedByUser = false) }
      HttpFileServerService.startService(appContext)
    }
  }

  fun restartServer() {
    _uiState.update { it.copy(tlsRestartRequired = false) }
    ServerRuntimeBus.update { it.copy(stoppedByUser = false) }
    HttpFileServerService.restartService(appContext)
  }

  fun onPortInputChanged(raw: String) {
    val filtered = raw.filter { it.isDigit() }.take(5)
    _uiState.update { it.copy(portInput = filtered, portError = null) }
  }

  fun applyPort() {
    val parsed = _uiState.value.portInput.toIntOrNull()
    if (parsed == null || parsed !in ServerPreferences.MIN_PORT..ServerPreferences.MAX_PORT) {
      _uiState.update {
        it.copy(
          portError =
            "Port must be between ${ServerPreferences.MIN_PORT} and ${ServerPreferences.MAX_PORT}"
        )
      }
      return
    }
    prefs.setPort(parsed)
    val updated = prefs.load()
    _uiState.update { it.copy(settings = updated, portError = null) }
    if (_uiState.value.runtime.status == ServerStatus.RUNNING) {
      HttpFileServerService.restartService(appContext)
    }
  }

  fun selectBindIp(bindIp: String) {
    prefs.setBindIp(bindIp)
    val updated = prefs.load()
    _uiState.update { it.copy(settings = updated) }
    if (_uiState.value.runtime.status == ServerStatus.RUNNING) {
      HttpFileServerService.restartService(appContext)
    }
  }

  fun setAllowWildcardBindFallback(enabled: Boolean) {
    prefs.setAllowWildcardBindFallbackEnabled(enabled)
    _uiState.update { it.copy(settings = prefs.load()) }
  }

  fun selectRootPath(path: String) {
    prefs.setRootPath(path)
    val updated = prefs.load()
    val stats = statsProvider.getStats(File(updated.rootPath))
    _uiState.update { it.copy(settings = updated, deviceStats = stats) }
    if (_uiState.value.runtime.status == ServerStatus.RUNNING) {
      HttpFileServerService.restartService(appContext)
    }
  }

  fun setStartOnBoot(enabled: Boolean) {
    prefs.setStartOnBootEnabled(enabled)
    _uiState.update { it.copy(settings = prefs.load()) }
  }

  fun setAnnounceServerAddress(enabled: Boolean) {
    prefs.setAnnounceServerAddressEnabled(enabled)
    _uiState.update { it.copy(settings = prefs.load()) }
    HttpFileServerService.syncAnnouncer(appContext)
  }

  fun setKeepCpuAwake(enabled: Boolean) {
    prefs.setKeepCpuAwakeEnabled(enabled)
    _uiState.update { it.copy(settings = prefs.load()) }
    HttpFileServerService.syncLocks(appContext)
  }

  fun setKeepWifiHighPerf(enabled: Boolean) {
    prefs.setKeepWifiHighPerfEnabled(enabled)
    _uiState.update { it.copy(settings = prefs.load()) }
    HttpFileServerService.syncLocks(appContext)
  }

  fun setGeminiEnabled(enabled: Boolean) {
    prefs.setGeminiEnabled(enabled)
    _uiState.update { it.copy(settings = prefs.load()) }
  }

  fun setShakeToOpenHub(enabled: Boolean) {
    prefs.setShakeToOpenHubEnabled(enabled)
    _uiState.update { it.copy(settings = prefs.load()) }
    HttpFileServerService.syncLocks(appContext)
  }

  fun setShakeSensitivity(sensitivity: Int) {
    prefs.setShakeSensitivity(sensitivity)
    _uiState.update { it.copy(settings = prefs.load()) }
    HttpFileServerService.syncLocks(appContext)
  }

  fun setWakeHubOnScreenOn(enabled: Boolean) {
    prefs.setWakeHubOnScreenOnEnabled(enabled)
    _uiState.update { it.copy(settings = prefs.load()) }
    HttpFileServerService.syncLocks(appContext)
  }

  fun setHubPrimaryLaunch(enabled: Boolean) {
    prefs.setHubPrimaryLaunchEnabled(enabled)
    _uiState.update { it.copy(settings = prefs.load()) }
  }

  fun clearHubSnooze() {
    FsiScheduler.clearSnooze(appContext)
    HttpFileServerService.syncLocks(appContext)
  }

  fun toggleQrCode() {
    _uiState.update { it.copy(showQrCode = !it.showQrCode) }
  }

  fun toggleSetupGuide() {
    _uiState.update { it.copy(showSetupGuide = !it.showSetupGuide) }
  }

  fun finishLaunchSplash() {
    _uiState.update { prev ->
      val needsOnboarding = !prev.settings.onboardingCompleted
      prev.copy(
        showLaunchSplash = false,
        showWalkthrough = prev.showWalkthrough || needsOnboarding,
      )
    }
  }

  fun completeOnboarding() {
    prefs.setOnboardingCompleted(true)
    _uiState.update {
      it.copy(
        settings = prefs.load(),
        showWalkthrough = false,
        isWalkthroughReplay = false,
      )
    }
  }

  fun openWalkthroughReplay() {
    _uiState.update {
      it.copy(
        showLaunchSplash = false,
        showWalkthrough = true,
        isWalkthroughReplay = true,
      )
    }
  }

  fun dismissWalkthrough() {
    if (_uiState.value.isWalkthroughReplay) {
      _uiState.update {
        it.copy(
          showWalkthrough = false,
          isWalkthroughReplay = false,
        )
      }
    } else {
      completeOnboarding()
    }
  }

  fun playOrToggleAudio() {
    val rootDir = prefs.getRootDirectory()
    HostAudioManager.toggle(appContext, rootDir, rootDir)
  }

  fun nextAudio() {
    HostAudioManager.next(appContext)
  }

  fun prevAudio() {
    HostAudioManager.previous(appContext)
  }

  fun forwardAudio15s() {
    HostAudioManager.seekBy(appContext, 15_000)
  }

  fun backAudio15s() {
    HostAudioManager.seekBy(appContext, -15_000)
  }

  fun stopAudio() {
    HostAudioManager.stop(appContext, clearQueue = false)
  }

  fun toggleShuffle() {
    HostAudioManager.toggleShuffle(appContext)
  }

  fun cycleRepeat() {
    HostAudioManager.cycleRepeat(appContext)
  }

  fun toggleTorch() {
    HostUtilitiesManager.toggleTorch(appContext)
  }

  fun toggleRing() {
    HostUtilitiesManager.toggleRing(appContext)
  }

  fun vibrateHost() {
    HostUtilitiesManager.vibrate(appContext)
  }

  fun syncClipboardFromForeground() {
    HostUtilitiesManager.syncClipboardFromForeground(appContext)
  }

  fun setKeepScreenAwake(enabled: Boolean) {
    HostUtilitiesManager.setKeepScreenAwake(appContext, enabled)
    _uiState.update { it.copy(settings = prefs.load()) }
  }

  fun dismissHostAlert() {
    HostUtilitiesManager.sendHostAlert(appContext, "", "", clearOnly = true)
  }

  fun adjustHostStreamVolume(stream: String, delta: Int) {
    HostUtilitiesManager.adjustStreamVolume(appContext, stream, delta = delta)
  }

  fun setHostRingerMode(mode: String) {
    HostUtilitiesManager.setRingerMode(appContext, mode)
  }

  fun selectSimSlot(simId: String) {
    HostPhoneManager.selectSim(appContext, simId)
  }

  fun dialPhoneNumber(number: String, simId: String = "") {
    HostPhoneManager.placeCall(appContext, number, simId)
  }

  fun addPhoneContact(name: String, number: String) {
    HostPhoneManager.addContact(appContext, name, number)
  }

  fun deletePhoneContact(id: String) {
    HostPhoneManager.deleteContact(appContext, id)
  }

  fun importPickedContact(uri: Uri): Pair<Boolean, String> {
    return HostPhoneManager.importPickedPhoneContact(appContext, uri)
  }

  fun enableBluetooth() {
    HostBluetoothManager.requestEnableBluetooth(appContext)
  }

  fun clearBluetoothEnablePrompt() {
    HostBluetoothManager.clearPendingEnablePrompt(appContext)
    HostBluetoothManager.refreshStatus(appContext)
  }

  fun toggleBluetoothScan(start: Boolean) {
    HostBluetoothManager.toggleScan(appContext, start)
  }

  fun connectBluetoothDevice(address: String) {
    HostBluetoothManager.connectOrPairDevice(appContext, address)
  }

  fun openBluetoothSettings() {
    HostBluetoothManager.openBluetoothSettings(appContext)
  }

  fun setPinLockEnabled(enabled: Boolean): Boolean {
    if (enabled && !prefs.isPinConfigured()) {
      return false
    }
    prefs.setPinLockEnabled(enabled)
    _uiState.update { it.copy(settings = prefs.load()) }
    return true
  }

  fun savePinCode(rawPin: String): Pair<Boolean, String> {
    val clean = rawPin.trim()
    if (clean.length !in ServerPreferences.MIN_PIN_LEN..ServerPreferences.MAX_PIN_LEN) {
      return false to
        "PIN must be ${ServerPreferences.MIN_PIN_LEN}–${ServerPreferences.MAX_PIN_LEN} characters."
    }
    val ok = prefs.setPinCode(clean)
    _uiState.update { it.copy(settings = prefs.load()) }
    return if (ok) {
      true to "LAN PIN lock enabled."
    } else {
      false to "Unable to save PIN."
    }
  }

  fun clearPinCode() {
    prefs.clearPinCode()
    _uiState.update { it.copy(settings = prefs.load()) }
  }

  fun setBiometricUnlockEnabled(enabled: Boolean) {
    prefs.setBiometricUnlockEnabled(enabled)
    _uiState.update { it.copy(settings = prefs.load()) }
  }

  fun blockClientIp(rawIp: String): Pair<Boolean, String> {
    val result = IpBlocklistManager.blockIp(appContext, rawIp)
    _uiState.update { it.copy(blockedClientIps = IpBlocklistManager.getBlockedIps(appContext)) }
    return result
  }

  fun unblockClientIp(rawIp: String): Pair<Boolean, String> {
    val result = IpBlocklistManager.unblockIp(appContext, rawIp)
    _uiState.update { it.copy(blockedClientIps = IpBlocklistManager.getBlockedIps(appContext)) }
    return result
  }

  fun setLowBatteryThreshold(percent: Int) {
    prefs.setLowBatteryThresholdPercent(percent)
    _uiState.update { it.copy(settings = prefs.load()) }
  }

  fun setLowBatteryAction(action: String) {
    prefs.setLowBatteryAction(action)
    _uiState.update { it.copy(settings = prefs.load()) }
  }

  fun setTrustedWifiAutoEnabled(enabled: Boolean) {
    prefs.setTrustedWifiAutoEnabled(enabled)
    _uiState.update { it.copy(settings = prefs.load()) }
    TrustedWifiMonitor.syncWithPrefs(appContext)
  }

  fun setAutoStopOnUntrustedWifi(enabled: Boolean) {
    prefs.setAutoStopOnUntrustedWifiEnabled(enabled)
    _uiState.update { it.copy(settings = prefs.load()) }
    TrustedWifiMonitor.syncWithPrefs(appContext)
  }

  fun addTrustedWifiSsid(rawSsid: String): Pair<Boolean, String> {
    val clean = TrustedWifiMonitor.normalizeSsid(rawSsid)
      ?: return false to "Enter a valid Wi-Fi SSID."
    prefs.addTrustedWifiSsid(clean)
    _uiState.update { it.copy(settings = prefs.load()) }
    TrustedWifiMonitor.syncWithPrefs(appContext)
    return true to "Added '$clean' to trusted Wi-Fi networks."
  }

  fun addCurrentWifiToTrusted(): String {
    val ssid = TrustedWifiMonitor.readCurrentWifiSsid(appContext)
    if (ssid == null) {
      return "Current Wi-Fi SSID unavailable. Grant Location access or enter the SSID manually."
    }
    prefs.addTrustedWifiSsid(ssid)
    _uiState.update { it.copy(settings = prefs.load(), currentWifiSsid = ssid) }
    TrustedWifiMonitor.syncWithPrefs(appContext)
    return "Added '$ssid' to trusted Wi-Fi networks."
  }

  fun removeTrustedWifiSsid(ssid: String) {
    prefs.removeTrustedWifiSsid(ssid)
    _uiState.update { it.copy(settings = prefs.load()) }
    TrustedWifiMonitor.syncWithPrefs(appContext)
  }

  fun addWifiBackupRule(label: String, sourcePath: String, destPath: String): Pair<Boolean, String> {
    val (rule, msg) = TrustedWifiSyncManager.addRule(appContext, label, sourcePath, destPath)
    if (rule != null) {
      TrustedWifiMonitor.syncWithPrefs(appContext)
    }
    return (rule != null) to msg
  }

  fun toggleWifiBackupRule(ruleId: String, enabled: Boolean) {
    TrustedWifiSyncManager.setRuleEnabled(appContext, ruleId, enabled)
    TrustedWifiMonitor.syncWithPrefs(appContext)
  }

  fun removeWifiBackupRule(ruleId: String) {
    TrustedWifiSyncManager.removeRule(appContext, ruleId)
    TrustedWifiMonitor.syncWithPrefs(appContext)
  }

  fun runWifiBackupSyncNow(): String {
    val ssid = TrustedWifiMonitor.readCurrentWifiSsid(appContext)
    TrustedWifiSyncManager.triggerManualSyncAsync(appContext, ssid = ssid)
    return "Running folder backup sync…"
  }

  fun setGuestModeEnabled(enabled: Boolean): Boolean {
    if (enabled && !prefs.isGuestPinConfigured()) {
      return false
    }
    prefs.setGuestModeEnabled(enabled)
    _uiState.update { it.copy(settings = prefs.load()) }
    return true
  }

  fun setPublicGuestReadOnly(enabled: Boolean) {
    prefs.setPublicGuestReadOnlyEnabled(enabled)
    _uiState.update { it.copy(settings = prefs.load()) }
  }

  fun saveGuestPinCode(rawPin: String): Pair<Boolean, String> {
    val clean = rawPin.trim()
    if (clean.length !in ServerPreferences.MIN_PIN_LEN..ServerPreferences.MAX_PIN_LEN) {
      return false to
        "Guest PIN must be ${ServerPreferences.MIN_PIN_LEN}–${ServerPreferences.MAX_PIN_LEN} characters."
    }
    val ok = prefs.setGuestPinCode(clean)
    _uiState.update { it.copy(settings = prefs.load()) }
    return if (ok) {
      true to "Read-only Guest PIN enabled."
    } else {
      false to "Unable to save Guest PIN."
    }
  }

  fun clearGuestPinCode() {
    prefs.clearGuestPinCode()
    _uiState.update { it.copy(settings = prefs.load()) }
  }

  fun refreshShares() {
    _uiState.update { it.copy(activeShares = ShareAccessManager.listShares(appContext)) }
  }

  fun createShareLink(
    relPath: String,
    isDirectory: Boolean? = null,
    ttlMinutes: Int = 60,
    maxUses: Int = 0,
  ): Pair<ShareLinkEntry?, String> {
    val root = prefs.getRootDirectory()
    val cleanRel =
      relPath.trim().let {
        when {
          it.isEmpty() || it == "/" -> "/"
          it.startsWith("/") -> it
          else -> "/$it"
        }
      }
    val target =
      if (cleanRel == "/") root
      else File(root, cleanRel.trimStart('/'))
    val canonRoot = runCatching { root.canonicalFile }.getOrNull()
    val canonTarget = runCatching { target.canonicalFile }.getOrNull()
    val inside =
      canonRoot != null &&
        canonTarget != null &&
        (canonTarget.path == canonRoot.path ||
          canonTarget.path.startsWith(canonRoot.path + File.separator))
    if (!inside || canonTarget?.exists() != true) {
      return null to "Path not found inside shared folder: $cleanRel"
    }
    val dirFlag = isDirectory ?: canonTarget.isDirectory
    val created =
      ShareAccessManager.createShare(
        context = appContext,
        driveId = "internal",
        relPath = cleanRel,
        isDirectory = dirFlag,
        expiresInMinutes = ttlMinutes,
        maxUses = maxUses,
      )
    refreshShares()
    return created to "Created temporary share link for ${created.label}."
  }

  fun revokeShareLink(token: String) {
    ShareAccessManager.revokeShare(appContext, token)
    refreshShares()
  }

  fun clearInactiveShares(): Int {
    val removed = ShareAccessManager.clearInactiveShares(appContext)
    refreshShares()
    return removed
  }

  fun listShareBrowseCandidates(): List<Pair<String, Boolean>> {
    val root = prefs.getRootDirectory()
    if (!root.exists() || !root.isDirectory) return listOf("/" to true)
    val items = mutableListOf<Pair<String, Boolean>>("/" to true)
    val children =
      root.listFiles()
        ?.filter { !it.name.startsWith(".") }
        ?.sortedWith(compareBy<File>({ !it.isDirectory }, { it.name.lowercase() }))
        .orEmpty()
    for (child in children.take(20)) {
      items.add("/${child.name}" to child.isDirectory)
    }
    return items
  }

  fun onHttpsPortInputChanged(raw: String) {
    val filtered = raw.filter { it.isDigit() }.take(5)
    _uiState.update { it.copy(httpsPortInput = filtered, httpsPortError = null) }
  }

  fun applyHttpsPort(onResult: (String) -> Unit) {
    val parsed = _uiState.value.httpsPortInput.toIntOrNull()
    if (parsed == null || parsed !in ServerPreferences.MIN_PORT..ServerPreferences.MAX_PORT) {
      _uiState.update {
        it.copy(
          httpsPortError =
            "Port must be between ${ServerPreferences.MIN_PORT} and ${ServerPreferences.MAX_PORT}"
        )
      }
      return
    }
    prefs.setHttpsPort(parsed)
    val updated = prefs.load()
    val runningHttps = _uiState.value.runtime.status == ServerStatus.RUNNING && _uiState.value.runtime.httpsActive
    _uiState.update {
      it.copy(
        settings = updated,
        httpsPortInput = parsed.toString(),
        httpsPortError = null,
        tlsRestartRequired = it.tlsRestartRequired || runningHttps,
      )
    }
    onResult(
      if (runningHttps) "HTTPS port saved ($parsed). Restart server to apply."
      else "HTTPS port saved ($parsed)."
    )
  }

  fun setHttpsEnabled(enabled: Boolean, onResult: (String) -> Unit) {
    prefs.setHttpsEnabled(enabled)
    val updated = prefs.load()
    val isRunning = _uiState.value.runtime.status == ServerStatus.RUNNING
    val matchesActive = _uiState.value.runtime.httpsActive == enabled
    _uiState.update {
      it.copy(
        settings = updated,
        tlsRestartRequired = isRunning && !matchesActive,
      )
    }
    if (enabled && updated.tlsMode == ServerPreferences.TLS_MODE_AUTO && !_uiState.value.tlsInfo.isUsable) {
      regenerateAutoCertificate(onResult = { msg ->
        onResult(if (isRunning) "$msg Restart server to enable HTTPS." else msg)
      })
    } else {
      onResult(
        when {
          isRunning && !matchesActive ->
            if (enabled) "HTTPS enabled. Tap Restart Server to switch from HTTP."
            else "HTTPS disabled. Tap Restart Server to switch back to HTTP."
          enabled -> "HTTPS enabled for next server start."
          else -> "HTTPS disabled. Server will use HTTP."
        }
      )
    }
  }

  fun setTlsMode(mode: String, onResult: (String) -> Unit) {
    val normalized =
      if (mode == ServerPreferences.TLS_MODE_CUSTOM) ServerPreferences.TLS_MODE_CUSTOM
      else ServerPreferences.TLS_MODE_AUTO
    prefs.setTlsMode(normalized)
    val updated = prefs.load()
    val info = TlsCertificateManager.inspect(appContext, normalized)
    val runningHttps = _uiState.value.runtime.status == ServerStatus.RUNNING && _uiState.value.runtime.httpsActive
    _uiState.update {
      it.copy(
        settings = updated,
        tlsInfo = info,
        tlsRestartRequired = it.tlsRestartRequired || runningHttps,
      )
    }
    onResult(
      if (normalized == ServerPreferences.TLS_MODE_CUSTOM) {
        if (runningHttps) "Switched to custom certificate mode. Restart server to apply."
        else "Switched to custom certificate mode."
      } else {
        if (runningHttps) "Switched to auto-generated certificate. Restart server to apply."
        else "Switched to auto-generated certificate."
      }
    )
  }

  fun setTlsValidityDays(days: Int, onResult: (String) -> Unit) {
    prefs.setTlsValidityDays(days)
    val updated = prefs.load()
    _uiState.update { it.copy(settings = updated) }
    onResult("Auto-certificate validity set to $days days for future renewals.")
  }

  fun regenerateAutoCertificate(onResult: (String) -> Unit) {
    if (_uiState.value.tlsBusy) return
    viewModelScope.launch {
      _uiState.update { it.copy(tlsBusy = true) }
      val result =
        withContext(Dispatchers.IO) {
          val ips = NetworkUtils.getLocalIpv4Addresses(appContext)
          TlsCertificateManager.generateSelfSignedCertificate(
            context = appContext,
            validityDays = prefs.getTlsValidityDays(),
            sanHosts = ips,
          )
        }
      val info = TlsCertificateManager.inspect(appContext, prefs.getTlsMode())
      val runningHttps =
        _uiState.value.runtime.status == ServerStatus.RUNNING &&
          _uiState.value.runtime.httpsActive &&
          prefs.getTlsMode() == ServerPreferences.TLS_MODE_AUTO
      _uiState.update {
        it.copy(
          tlsBusy = false,
          tlsInfo = info,
          tlsRestartRequired = it.tlsRestartRequired || (runningHttps && result is TlsOperationResult.Success),
        )
      }
      val msg =
        when (result) {
          is TlsOperationResult.Success ->
            if (runningHttps) "${result.message} Restart server to apply." else result.message
          is TlsOperationResult.Error -> result.message
        }
      onResult(msg)
    }
  }

  fun clearAutoCertificate(onResult: (String) -> Unit) {
    viewModelScope.launch {
      _uiState.update { it.copy(tlsBusy = true) }
      val result = withContext(Dispatchers.IO) { TlsCertificateManager.clearAutoCertificate(appContext) }
      val info = TlsCertificateManager.inspect(appContext, prefs.getTlsMode())
      val runningAutoHttps =
        _uiState.value.runtime.status == ServerStatus.RUNNING &&
          _uiState.value.runtime.httpsActive &&
          prefs.getTlsMode() == ServerPreferences.TLS_MODE_AUTO
      _uiState.update {
        it.copy(
          tlsBusy = false,
          tlsInfo = info,
          tlsRestartRequired = it.tlsRestartRequired || runningAutoHttps,
        )
      }
      onResult((result as TlsOperationResult.Success).message)
    }
  }

  fun importCustomCertificate(uri: Uri, onResult: (String) -> Unit) {
    viewModelScope.launch {
      _uiState.update { it.copy(tlsBusy = true) }
      val result = withContext(Dispatchers.IO) { TlsCertificateManager.importCustomCertificateFromUri(appContext, uri) }
      val info = TlsCertificateManager.inspect(appContext, prefs.getTlsMode())
      val runningCustomHttps =
        _uiState.value.runtime.status == ServerStatus.RUNNING &&
          _uiState.value.runtime.httpsActive &&
          prefs.getTlsMode() == ServerPreferences.TLS_MODE_CUSTOM
      _uiState.update {
        it.copy(
          tlsBusy = false,
          tlsInfo = info,
          tlsRestartRequired = it.tlsRestartRequired || (runningCustomHttps && result is TlsOperationResult.Success),
        )
      }
      onResult(
        when (result) {
          is TlsOperationResult.Success ->
            if (runningCustomHttps) "${result.message} Restart server to apply." else result.message
          is TlsOperationResult.Error -> result.message
        }
      )
    }
  }

  fun importCustomPrivateKey(uri: Uri, onResult: (String) -> Unit) {
    viewModelScope.launch {
      _uiState.update { it.copy(tlsBusy = true) }
      val result = withContext(Dispatchers.IO) { TlsCertificateManager.importCustomPrivateKeyFromUri(appContext, uri) }
      val info = TlsCertificateManager.inspect(appContext, prefs.getTlsMode())
      val runningCustomHttps =
        _uiState.value.runtime.status == ServerStatus.RUNNING &&
          _uiState.value.runtime.httpsActive &&
          prefs.getTlsMode() == ServerPreferences.TLS_MODE_CUSTOM
      _uiState.update {
        it.copy(
          tlsBusy = false,
          tlsInfo = info,
          tlsRestartRequired = it.tlsRestartRequired || (runningCustomHttps && result is TlsOperationResult.Success),
        )
      }
      onResult(
        when (result) {
          is TlsOperationResult.Success ->
            if (runningCustomHttps) "${result.message} Restart server to apply." else result.message
          is TlsOperationResult.Error -> result.message
        }
      )
    }
  }

  fun clearCustomCertificates(onResult: (String) -> Unit) {
    viewModelScope.launch {
      _uiState.update { it.copy(tlsBusy = true) }
      val result = withContext(Dispatchers.IO) { TlsCertificateManager.clearCustomCertificates(appContext) }
      val info = TlsCertificateManager.inspect(appContext, prefs.getTlsMode())
      val runningCustomHttps =
        _uiState.value.runtime.status == ServerStatus.RUNNING &&
          _uiState.value.runtime.httpsActive &&
          prefs.getTlsMode() == ServerPreferences.TLS_MODE_CUSTOM
      _uiState.update {
        it.copy(
          tlsBusy = false,
          tlsInfo = info,
          tlsRestartRequired = it.tlsRestartRequired || runningCustomHttps,
        )
      }
      onResult((result as TlsOperationResult.Success).message)
    }
  }

  fun clearRecentCalls() {
    HostPhoneManager.clearCallHistory(appContext)
  }

  @Volatile private var publicMetricSyncedThisSession = false

  fun onAppOpened() {
    TelemetryAndReportManager.recordAppOpen(appContext)
    if (!publicMetricSyncedThisSession || TelemetryAndReportManager.shouldSendHeartbeat(appContext)) {
      viewModelScope.launch {
        _uiState.update { it.copy(isTelemetrySyncing = true) }
        val uploadedCloud =
          withContext(Dispatchers.IO) {
            runCatching {
              CloudRepository(appContext).uploadPublicDeviceMetric(appContext).isSuccess
            }.getOrDefault(false)
          }
        if (uploadedCloud) {
          publicMetricSyncedThisSession = true
        }
        if (TelemetryAndReportManager.shouldSendHeartbeat(appContext)) {
          withContext(Dispatchers.IO) {
            TelemetryAndReportManager.syncTelemetryIfDue(appContext, force = false)
          }
        }
        _uiState.update { it.copy(isTelemetrySyncing = false) }
      }
    }
  }

  fun setTelemetryOptIn(enabled: Boolean) {
    TelemetryAndReportManager.setOptIn(appContext, enabled)
    if (enabled && TelemetryAndReportManager.shouldSendHeartbeat(appContext)) {
      syncTelemetryNow()
    }
  }

  fun resetTelemetryInstallId() {
    TelemetryAndReportManager.resetInstallId(appContext)
  }

  fun syncTelemetryNow() {
    if (_uiState.value.isTelemetrySyncing) return
    viewModelScope.launch {
      _uiState.update { it.copy(isTelemetrySyncing = true) }
      withContext(Dispatchers.IO) {
        val cloudOk =
          runCatching {
            CloudRepository(appContext).uploadPublicDeviceMetric(appContext).isSuccess
          }.getOrDefault(false)
        if (cloudOk) {
          publicMetricSyncedThisSession = true
        }
        TelemetryAndReportManager.syncTelemetryIfDue(appContext, force = true)
      }
      _uiState.update { it.copy(isTelemetrySyncing = false) }
    }
  }

  fun openBugReport(includeCrash: Boolean) {
    _uiState.update {
      it.copy(
        showBugReportDialog = true,
        bugReportIncludeCrash = includeCrash && it.telemetry.hasPendingCrash,
        lastReportResult = null,
      )
    }
  }

  fun dismissBugReport() {
    _uiState.update {
      it.copy(
        showBugReportDialog = false,
        bugReportIncludeCrash = false,
        lastReportResult = null,
      )
    }
  }

  fun submitBugReport(
    category: String,
    description: String,
    includeDeviceInfo: Boolean,
    includePendingCrash: Boolean,
  ) {
    if (_uiState.value.isSubmittingReport) return
    viewModelScope.launch {
      _uiState.update { it.copy(isSubmittingReport = true, lastReportResult = null) }
      val result =
        withContext(Dispatchers.IO) {
          val pendingCrash =
            if (includePendingCrash) TelemetryAndReportManager.getSnapshot(appContext).pendingCrashSummary
            else null
          val cloudRes =
            runCatching {
              CloudRepository(appContext).uploadPublicBugReport(
                context = appContext,
                category = category,
                description = description,
                includeDeviceInfo = includeDeviceInfo,
                crashTrace = pendingCrash,
                source = "android",
              )
            }.getOrElse { Result.failure(it) }

          val webhookRes =
            if (TelemetryAndReportManager.isWebhookConfigured()) {
              TelemetryAndReportManager.submitBugReport(
                context = appContext,
                category = category,
                description = description,
                includeDeviceInfo = includeDeviceInfo,
                includePendingCrash = includePendingCrash,
                source = "android",
              )
            } else {
              null
            }

          if (cloudRes.isSuccess) {
            if (includePendingCrash) {
              TelemetryAndReportManager.clearPendingCrash(appContext)
            }
            val reportId = cloudRes.getOrNull().orEmpty()
            TelemetryAndReportManager.recordCloudBugReport(
              context = appContext,
              reportId = reportId,
              category = category,
              description = description,
              hasCrashTrace = !pendingCrash.isNullOrBlank(),
            )
            TelemetryAndReportManager.getSnapshot(appContext)
            ReportDispatchResult(
              ok = true,
              uploaded = true,
              queued = false,
              endpointConfigured = true,
              statusMessage =
                "Bug report uploaded to developer cloud bucket (ID: $reportId). Thank you!",
            )
          } else if (webhookRes != null) {
            webhookRes
          } else {
            val reason = cloudRes.exceptionOrNull()?.localizedMessage ?: "Network unavailable"
            ReportDispatchResult(
              ok = false,
              uploaded = false,
              queued = false,
              endpointConfigured = true,
              statusMessage =
                "Cloud upload failed ($reason). You can send directly via Email or WhatsApp below.",
            )
          }
        }
      _uiState.update { it.copy(isSubmittingReport = false, lastReportResult = result) }
    }
  }

  fun dismissPendingCrash() {
    TelemetryAndReportManager.clearPendingCrash(appContext)
  }

  private fun checkStoragePermission(): Boolean {
    return ServerPreferences.hasSharedStorageWriteAccess(appContext)
  }

  private fun checkNotificationPermission(): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      ContextCompat.checkSelfPermission(appContext, Manifest.permission.POST_NOTIFICATIONS) ==
        PackageManager.PERMISSION_GRANTED
    } else {
      true
    }
  }

  private fun checkCameraPermission(): Boolean {
    return ContextCompat.checkSelfPermission(appContext, Manifest.permission.CAMERA) ==
      PackageManager.PERMISSION_GRANTED
  }

  private fun checkBatteryOptimizationIgnored(): Boolean {
    val pm = appContext.getSystemService(PowerManager::class.java) ?: return false
    return pm.isIgnoringBatteryOptimizations(appContext.packageName)
  }

  private fun buildRootPresets(): List<RootPreset> {
    val extRoot = Environment.getExternalStorageDirectory()
    val downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
    val documents = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS)
    val dcim = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DCIM)
    val appFiles = appContext.getExternalFilesDir(null) ?: appContext.filesDir

    return listOf(
      RootPreset("Shared Root", extRoot.absolutePath),
      RootPreset("Downloads", downloads.absolutePath),
      RootPreset("Documents", documents.absolutePath),
      RootPreset("DCIM", dcim.absolutePath),
      RootPreset("Private App Storage", appFiles.absolutePath),
    )
  }
}
