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
import com.example.lanfilebox.ReportDispatchResult
import com.example.lanfilebox.StorageVolumeInfo
import com.example.lanfilebox.StorageVolumeRegistry
import com.example.lanfilebox.TelemetryAndReportManager
import com.example.lanfilebox.TelemetrySnapshot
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
) {
  val activeDisplayUrl: String
    get() {
      val ip =
        when {
          runtime.status == ServerStatus.RUNNING && runtime.primaryIp != "0.0.0.0" ->
            runtime.primaryIp
          settings.bindIp != ServerPreferences.BIND_ALL_INTERFACES -> settings.bindIp
          else -> discoveredIps.firstOrNull() ?: "127.0.0.1"
        }
      val activePort =
        if (runtime.status == ServerStatus.RUNNING) runtime.port else settings.port
      return "http://$ip:$activePort"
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
        _uiState.update { it.copy(runtime = runtime) }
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
      storagePermissionGranted = checkStoragePermission(),
      notificationPermissionGranted = checkNotificationPermission(),
      notificationListenerGranted = HostNotificationManager.isAccessGranted(appContext),
      cameraPermissionGranted = checkCameraPermission(),
      smsPermissionGranted = HostSmsManager.hasSmsPermissions(appContext),
      locationPermissionGranted = HostLocationManager.hasLocationPermission(appContext),
      writeSettingsGranted = HostDisplayManager.canWriteSettings(appContext),
      accessibilityEnabled = HostAccessibilityManager.isServiceEnabledInSettings(appContext),
      batteryOptimizationIgnored = checkBatteryOptimizationIgnored(),
      showLaunchSplash = true,
      showWalkthrough = !settings.onboardingCompleted,
      isWalkthroughReplay = false,
      rootPresets = buildRootPresets(),
    )
  }

  fun refreshEnvironment() {
    val currentSettings = prefs.load()
    val ips = NetworkUtils.getLocalIpv4Addresses(appContext)
    val stats = statsProvider.getStats(File(currentSettings.rootPath))
    HostUtilitiesManager.refreshStatus(appContext)
    HostPhoneManager.refreshStatus(appContext)
    HostBluetoothManager.refreshStatus(appContext)
    val vols = StorageVolumeRegistry.refresh(appContext, File(currentSettings.rootPath))
    val notifSnap = HostNotificationManager.refreshSnapshot(appContext)
    _uiState.update {
      it.copy(
        settings = currentSettings,
        deviceStats = stats,
        discoveredIps = ips,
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
        storageVolumes = vols,
      )
    }
  }

  fun refreshStorageVolumes() {
    val root = prefs.getRootDirectory()
    val vols = StorageVolumeRegistry.refresh(appContext, root)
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

  fun setLowBatteryThreshold(percent: Int) {
    prefs.setLowBatteryThresholdPercent(percent)
    _uiState.update { it.copy(settings = prefs.load()) }
  }

  fun setLowBatteryAction(action: String) {
    prefs.setLowBatteryAction(action)
    _uiState.update { it.copy(settings = prefs.load()) }
  }

  fun clearRecentCalls() {
    HostPhoneManager.clearCallHistory(appContext)
  }

  fun onAppOpened() {
    TelemetryAndReportManager.recordAppOpen(appContext)
    if (TelemetryAndReportManager.shouldSendHeartbeat(appContext)) {
      viewModelScope.launch {
        _uiState.update { it.copy(isTelemetrySyncing = true) }
        withContext(Dispatchers.IO) {
          TelemetryAndReportManager.syncTelemetryIfDue(appContext, force = false)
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
          TelemetryAndReportManager.submitBugReport(
            context = appContext,
            category = category,
            description = description,
            includeDeviceInfo = includeDeviceInfo,
            includePendingCrash = includePendingCrash,
            source = "android",
          )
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
