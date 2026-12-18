package com.example.lanfilebox

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.bluetooth.BluetoothA2dp
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothHeadset
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.R
import java.util.LinkedHashMap
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

data class BtDeviceInfo(
  val name: String,
  val address: String,
  val category: String,
  val paired: Boolean,
  val connected: Boolean,
  val rssi: Int? = null,
)

data class HostBluetoothStatus(
  val supported: Boolean = false,
  val enabled: Boolean = false,
  val permissionsGranted: Boolean = false,
  val connectPermissionGranted: Boolean = false,
  val scanPermissionGranted: Boolean = false,
  val locationPermissionRequired: Boolean = false,
  val locationPermissionGranted: Boolean = true,
  val scanning: Boolean = false,
  val adapterName: String = "",
  val pairedDevices: List<BtDeviceInfo> = emptyList(),
  val discoveredDevices: List<BtDeviceInfo> = emptyList(),
  val pendingEnablePrompt: Boolean = false,
  val lastMessage: String = "",
  val lastError: String = "",
)

object HostBluetoothManager {

  private const val BT_PROMPT_CHANNEL_ID = "lan_filebox_bt_prompt_channel"
  private const val BT_PROMPT_NOTIFICATION_ID = 4082
  private const val SCAN_TIMEOUT_MS = 18_000L

  private val lock = Any()
  private val mainHandler = Handler(Looper.getMainLooper())
  private val discoveredMap = LinkedHashMap<String, BtDeviceInfo>()

  private var appContextRef: Context? = null
  private var receiverRegistered = false
  private var proxiesRequested = false
  private var a2dpProxy: BluetoothA2dp? = null
  private var headsetProxy: BluetoothHeadset? = null
  private var scanning = false
  private var pendingEnablePrompt = false
  private var lastMessage = ""
  private var lastError = ""
  private var scanStopRunnable: Runnable? = null

  private val _statusState = MutableStateFlow(HostBluetoothStatus())
  val statusState: StateFlow<HostBluetoothStatus> = _statusState.asStateFlow()

  private val _enablePromptEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 4)
  val enablePromptEvents: SharedFlow<Unit> = _enablePromptEvents.asSharedFlow()

  private val profileListener =
    object : BluetoothProfile.ServiceListener {
      override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
        synchronized(lock) {
          when (profile) {
            BluetoothProfile.A2DP -> a2dpProxy = proxy as? BluetoothA2dp
            BluetoothProfile.HEADSET -> headsetProxy = proxy as? BluetoothHeadset
          }
          appContextRef?.let { publishLocked(it) }
        }
      }

      override fun onServiceDisconnected(profile: Int) {
        synchronized(lock) {
          when (profile) {
            BluetoothProfile.A2DP -> a2dpProxy = null
            BluetoothProfile.HEADSET -> headsetProxy = null
          }
          appContextRef?.let { publishLocked(it) }
        }
      }
    }

  private val btReceiver =
    object : BroadcastReceiver() {
      @SuppressLint("MissingPermission")
      override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        synchronized(lock) {
          val ctx = appContextRef ?: context.applicationContext
          when (action) {
            BluetoothAdapter.ACTION_STATE_CHANGED -> {
              val state = intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR)
              if (state == BluetoothAdapter.STATE_ON) {
                pendingEnablePrompt = false
                lastError = ""
                lastMessage = "Host Bluetooth turned ON"
                ensureProfileProxiesLocked(ctx)
              } else if (state == BluetoothAdapter.STATE_OFF) {
                scanning = false
                discoveredMap.clear()
                lastMessage = "Host Bluetooth turned OFF"
              }
              publishLocked(ctx)
            }
            BluetoothAdapter.ACTION_DISCOVERY_STARTED -> {
              scanning = true
              lastError = ""
              lastMessage = "Scanning nearby Bluetooth devices..."
              publishLocked(ctx)
            }
            BluetoothAdapter.ACTION_DISCOVERY_FINISHED -> {
              scanning = false
              scanStopRunnable?.let { mainHandler.removeCallbacks(it) }
              scanStopRunnable = null
              lastMessage = "Scan complete (${discoveredMap.size} nearby found)"
              publishLocked(ctx)
            }
            BluetoothDevice.ACTION_FOUND -> {
              val device: BluetoothDevice? =
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                  intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
                } else {
                  @Suppress("DEPRECATION")
                  intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
                }
              val addr = device?.address?.trim().orEmpty()
              if (device != null && addr.isNotEmpty()) {
                val rssiRaw = intent.getShortExtra(BluetoothDevice.EXTRA_RSSI, Short.MIN_VALUE).toInt()
                val rssiVal = if (rssiRaw != Short.MIN_VALUE.toInt()) rssiRaw else null
                val rawName =
                  if (hasConnectPermission(ctx)) {
                    runCatching { device.name }.getOrNull().orEmpty()
                  } else {
                    ""
                  }
                val bonded =
                  if (hasConnectPermission(ctx)) {
                    runCatching { device.bondState == BluetoothDevice.BOND_BONDED }.getOrDefault(false)
                  } else {
                    false
                  }
                val category =
                  if (hasConnectPermission(ctx)) {
                    classifyDeviceClass(runCatching { device.bluetoothClass }.getOrNull())
                  } else {
                    "other"
                  }
                val existing = discoveredMap[addr]
                discoveredMap[addr] =
                  BtDeviceInfo(
                    name = rawName.ifBlank { existing?.name ?: "Bluetooth Device ($addr)" },
                    address = addr,
                    category = if (category != "other") category else (existing?.category ?: "other"),
                    paired = bonded,
                    connected = false,
                    rssi = rssiVal ?: existing?.rssi,
                  )
                publishLocked(ctx)
              }
            }
            BluetoothDevice.ACTION_BOND_STATE_CHANGED -> {
              val bondState = intent.getIntExtra(BluetoothDevice.EXTRA_BOND_STATE, BluetoothDevice.ERROR)
              if (bondState == BluetoothDevice.BOND_BONDED) {
                lastError = ""
                lastMessage = "Bluetooth device paired on host"
              }
              publishLocked(ctx)
            }
            BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED,
            BluetoothHeadset.ACTION_CONNECTION_STATE_CHANGED -> {
              publishLocked(ctx)
            }
          }
        }
      }
    }

  fun init(context: Context) {
    val appCtx = context.applicationContext
    synchronized(lock) {
      appContextRef = appCtx
      if (!receiverRegistered) {
        val filter =
          IntentFilter().apply {
            addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
            addAction(BluetoothAdapter.ACTION_DISCOVERY_STARTED)
            addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED)
            addAction(BluetoothDevice.ACTION_FOUND)
            addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED)
            addAction(BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED)
            addAction(BluetoothHeadset.ACTION_CONNECTION_STATE_CHANGED)
          }
        runCatching {
          ContextCompat.registerReceiver(appCtx, btReceiver, filter, ContextCompat.RECEIVER_EXPORTED)
          receiverRegistered = true
        }
      }
      ensureProfileProxiesLocked(appCtx)
      publishLocked(appCtx)
    }
  }

  @SuppressLint("MissingPermission")
  fun release() {
    synchronized(lock) {
      val ctx = appContextRef
      scanStopRunnable?.let { mainHandler.removeCallbacks(it) }
      scanStopRunnable = null
      if (scanning && ctx != null && hasScanPermission(ctx)) {
        runCatching { getAdapter(ctx)?.cancelDiscovery() }
      }
      scanning = false
      if (receiverRegistered && ctx != null) {
        runCatching { ctx.unregisterReceiver(btReceiver) }
        receiverRegistered = false
      }
      val adapter = ctx?.let { getAdapter(it) }
      if (adapter != null) {
        a2dpProxy?.let { runCatching { adapter.closeProfileProxy(BluetoothProfile.A2DP, it) } }
        headsetProxy?.let { runCatching { adapter.closeProfileProxy(BluetoothProfile.HEADSET, it) } }
      }
      a2dpProxy = null
      headsetProxy = null
      proxiesRequested = false
    }
  }

  fun refreshStatus(context: Context): HostBluetoothStatus {
    init(context)
    val appCtx = context.applicationContext
    synchronized(lock) {
      ensureProfileProxiesLocked(appCtx)
      return publishLocked(appCtx)
    }
  }

  fun getStatusJson(context: Context): String {
    val st = refreshStatus(context)
    return toJson(st, ok = true)
  }

  @SuppressLint("MissingPermission")
  @Suppress("DEPRECATION")
  fun requestEnableBluetooth(context: Context): Pair<Int, String> {
    init(context)
    val appCtx = context.applicationContext
    val adapter = getAdapter(appCtx)
    synchronized(lock) {
      if (adapter == null) {
        lastError = "Bluetooth hardware is not available on this host device."
        val st = publishLocked(appCtx)
        return 400 to toJson(st, ok = false)
      }
      if (!hasConnectPermission(appCtx)) {
        lastError = "Grant Nearby Devices / Bluetooth permission in LAN FileBox on host first."
        val st = publishLocked(appCtx)
        return 403 to toJson(st, ok = false)
      }
      if (adapter.isEnabled) {
        pendingEnablePrompt = false
        lastError = ""
        lastMessage = "Host Bluetooth is already ON"
        val st = publishLocked(appCtx)
        return 200 to toJson(st, ok = true)
      }

      if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
        val enabledNow = runCatching { adapter.enable() }.getOrDefault(false)
        if (enabledNow) {
          pendingEnablePrompt = false
          lastError = ""
          lastMessage = "Turning host Bluetooth ON..."
          val st = publishLocked(appCtx)
          return 200 to toJson(st, ok = true)
        }
      }

      pendingEnablePrompt = true
      lastError = ""
      lastMessage = "Bluetooth confirmation prompt sent to host phone screen (Android 13+ policy)"
      _enablePromptEvents.tryEmit(Unit)
      postEnablePromptNotification(appCtx)
      val st = publishLocked(appCtx)
      return 200 to toJson(st, ok = true)
    }
  }

  fun clearPendingEnablePrompt(context: Context) {
    synchronized(lock) {
      pendingEnablePrompt = false
      publishLocked(context.applicationContext)
    }
  }

  @SuppressLint("MissingPermission")
  fun toggleScan(context: Context, start: Boolean): Pair<Int, String> {
    init(context)
    val appCtx = context.applicationContext
    val adapter = getAdapter(appCtx)
    synchronized(lock) {
      if (adapter == null) {
        lastError = "Bluetooth hardware is not available on this host device."
        val st = publishLocked(appCtx)
        return 400 to toJson(st, ok = false)
      }
      if (!hasScanPermission(appCtx) || !hasConnectPermission(appCtx) || !hasLocationPermissionIfRequired(appCtx)) {
        lastError = "Bluetooth scan permissions missing. Grant Nearby Devices access on host."
        val st = publishLocked(appCtx)
        return 403 to toJson(st, ok = false)
      }
      if (!adapter.isEnabled) {
        lastError = "Turn host Bluetooth ON before scanning for nearby devices."
        val st = publishLocked(appCtx)
        return 400 to toJson(st, ok = false)
      }

      if (!start) {
        runCatching { adapter.cancelDiscovery() }
        scanning = false
        scanStopRunnable?.let { mainHandler.removeCallbacks(it) }
        scanStopRunnable = null
        lastError = ""
        lastMessage = "Bluetooth scan stopped"
        val st = publishLocked(appCtx)
        return 200 to toJson(st, ok = true)
      }

      discoveredMap.clear()
      if (adapter.isDiscovering) {
        runCatching { adapter.cancelDiscovery() }
      }
      val started = runCatching { adapter.startDiscovery() }.getOrDefault(false)
      if (!started) {
        scanning = false
        lastError = "Could not start Bluetooth discovery on host (ensure Bluetooth is ON)."
        val st = publishLocked(appCtx)
        return 500 to toJson(st, ok = false)
      }
      scanning = true
      lastError = ""
      lastMessage = "Scanning for nearby Bluetooth devices..."
      scanStopRunnable?.let { mainHandler.removeCallbacks(it) }
      val stopTask =
        Runnable {
          synchronized(lock) {
            if (scanning) {
              runCatching { adapter.cancelDiscovery() }
              scanning = false
              lastMessage = "Scan finished (${discoveredMap.size} nearby found)"
              publishLocked(appCtx)
            }
          }
        }
      scanStopRunnable = stopTask
      mainHandler.postDelayed(stopTask, SCAN_TIMEOUT_MS)
      val st = publishLocked(appCtx)
      return 200 to toJson(st, ok = true)
    }
  }

  @SuppressLint("MissingPermission")
  fun connectOrPairDevice(context: Context, rawAddress: String): Pair<Int, String> {
    init(context)
    val appCtx = context.applicationContext
    val address = rawAddress.trim().uppercase()
    val adapter = getAdapter(appCtx)
    synchronized(lock) {
      if (adapter == null) {
        lastError = "Bluetooth hardware unavailable."
        val st = publishLocked(appCtx)
        return 400 to toJson(st, ok = false)
      }
      if (!hasConnectPermission(appCtx)) {
        lastError = "Grant Bluetooth permission in LAN FileBox on host first."
        val st = publishLocked(appCtx)
        return 403 to toJson(st, ok = false)
      }
      if (!adapter.isEnabled) {
        lastError = "Turn host Bluetooth ON before connecting."
        val st = publishLocked(appCtx)
        return 400 to toJson(st, ok = false)
      }
      if (!BluetoothAdapter.checkBluetoothAddress(address)) {
        lastError = "Invalid Bluetooth device address."
        val st = publishLocked(appCtx)
        return 400 to toJson(st, ok = false)
      }

      if (scanning && hasScanPermission(appCtx)) {
        runCatching { adapter.cancelDiscovery() }
        scanning = false
      }

      val device =
        runCatching { adapter.getRemoteDevice(address) }.getOrNull()
          ?: run {
            lastError = "Bluetooth device not found."
            val st = publishLocked(appCtx)
            return 404 to toJson(st, ok = false)
          }
      val devName = runCatching { device.name }.getOrNull()?.ifBlank { null } ?: address
      val bonded = runCatching { device.bondState == BluetoothDevice.BOND_BONDED }.getOrDefault(false)

      if (!bonded) {
        val pairingStarted = runCatching { device.createBond() }.getOrDefault(false)
        if (pairingStarted) {
          lastError = ""
          lastMessage = "Pairing requested with $devName — confirm on host phone if prompted."
          val st = publishLocked(appCtx)
          return 200 to toJson(st, ok = true)
        } else {
          openBluetoothSettings(appCtx)
          lastError = ""
          lastMessage = "Opened host Bluetooth Settings to pair with $devName."
          val st = publishLocked(appCtx)
          return 200 to toJson(st, ok = true)
        }
      }

      val connectedAttempted = tryReflectiveAudioConnectLocked(device)
      if (connectedAttempted) {
        lastError = ""
        lastMessage = "Connecting host audio to $devName..."
        val st = publishLocked(appCtx)
        return 200 to toJson(st, ok = true)
      }

      openBluetoothSettings(appCtx)
      lastError = ""
      lastMessage = "$devName is paired. Opened host Bluetooth Settings to finish connection."
      val st = publishLocked(appCtx)
      return 200 to toJson(st, ok = true)
    }
  }

  fun openBluetoothSettings(context: Context): Pair<Int, String> {
    val appCtx = context.applicationContext
    val opened =
      runCatching {
        val intent =
          Intent(Settings.ACTION_BLUETOOTH_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
          }
        appCtx.startActivity(intent)
        true
      }.getOrDefault(false)
    synchronized(lock) {
      if (opened) {
        lastError = ""
        lastMessage = "Opened Bluetooth Settings on host phone"
      } else {
        lastError = "Unable to open system Bluetooth Settings."
      }
      val st = publishLocked(appCtx)
      return (if (opened) 200 else 500) to toJson(st, ok = opened)
    }
  }

  private fun tryReflectiveAudioConnectLocked(device: BluetoothDevice): Boolean {
    var invoked = false
    a2dpProxy?.let { proxy ->
      val res =
        runCatching {
          val m = proxy.javaClass.getMethod("connect", BluetoothDevice::class.java)
          m.invoke(proxy, device) as? Boolean ?: true
        }.getOrDefault(false)
      if (res) invoked = true
    }
    headsetProxy?.let { proxy ->
      val res =
        runCatching {
          val m = proxy.javaClass.getMethod("connect", BluetoothDevice::class.java)
          m.invoke(proxy, device) as? Boolean ?: true
        }.getOrDefault(false)
      if (res) invoked = true
    }
    return invoked
  }

  private fun ensureProfileProxiesLocked(context: Context) {
    if (proxiesRequested) return
    val adapter = getAdapter(context) ?: return
    if (!hasConnectPermission(context) || !adapter.isEnabled) return
    proxiesRequested = true
    runCatching { adapter.getProfileProxy(context, profileListener, BluetoothProfile.A2DP) }
    runCatching { adapter.getProfileProxy(context, profileListener, BluetoothProfile.HEADSET) }
  }

  @SuppressLint("MissingPermission")
  private fun publishLocked(context: Context): HostBluetoothStatus {
    val adapter = getAdapter(context)
    val supported =
      adapter != null || context.packageManager.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH)
    val connectOk = hasConnectPermission(context)
    val scanOk = hasScanPermission(context)
    val locRequired = Build.VERSION.SDK_INT < Build.VERSION_CODES.S
    val locOk = hasLocationPermissionIfRequired(context)
    val permsOk = connectOk && scanOk && locOk
    val enabled = runCatching { adapter?.isEnabled == true }.getOrDefault(false)

    val connectedAddrs = HashSet<String>()
    if (connectOk && enabled) {
      runCatching { a2dpProxy?.connectedDevices?.forEach { it.address?.let(connectedAddrs::add) } }
      runCatching { headsetProxy?.connectedDevices?.forEach { it.address?.let(connectedAddrs::add) } }
    }

    val pairedList =
      if (adapter != null && connectOk && enabled) {
        runCatching { adapter.bondedDevices.orEmpty() }
          .getOrDefault(emptySet())
          .map { dev ->
            val addr = dev.address.orEmpty()
            val name = runCatching { dev.name }.getOrNull().orEmpty().ifBlank { addr }
            val cat = classifyDeviceClass(runCatching { dev.bluetoothClass }.getOrNull())
            BtDeviceInfo(
              name = name,
              address = addr,
              category = cat,
              paired = true,
              connected = addr in connectedAddrs,
            )
          }
          .sortedWith(compareByDescending<BtDeviceInfo> { it.connected }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.name })
      } else {
        emptyList()
      }

    val pairedAddrs = pairedList.map { it.address }.toHashSet()
    val nearbyList = discoveredMap.values.filterNot { it.address in pairedAddrs }
    val adapterName =
      if (adapter != null && connectOk) {
        runCatching { adapter.name }.getOrNull().orEmpty()
      } else {
        ""
      }

    val next =
      HostBluetoothStatus(
        supported = supported,
        enabled = enabled,
        permissionsGranted = permsOk,
        connectPermissionGranted = connectOk,
        scanPermissionGranted = scanOk,
        locationPermissionRequired = locRequired,
        locationPermissionGranted = locOk,
        scanning = scanning,
        adapterName = adapterName,
        pairedDevices = pairedList,
        discoveredDevices = nearbyList,
        pendingEnablePrompt = pendingEnablePrompt && !enabled,
        lastMessage = lastMessage,
        lastError = lastError,
      )
    _statusState.value = next
    return next
  }

  private fun postEnablePromptNotification(context: Context) {
    val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val ch =
        NotificationChannel(
          BT_PROMPT_CHANNEL_ID,
          "Bluetooth Enable Prompts",
          NotificationManager.IMPORTANCE_HIGH,
        )
      nm.createNotificationChannel(ch)
    }
    val btIntent =
      Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
    val pending =
      PendingIntent.getActivity(
        context,
        2,
        btIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )
    val notice =
      NotificationCompat.Builder(context, BT_PROMPT_CHANNEL_ID)
        .setSmallIcon(R.drawable.ic_launcher_foreground)
        .setContentTitle("Turn Bluetooth ON")
        .setContentText("Web console requested Bluetooth. Tap to confirm on this phone.")
        .setPriority(NotificationCompat.PRIORITY_HIGH)
        .setAutoCancel(true)
        .setContentIntent(pending)
        .build()
    nm.notify(BT_PROMPT_NOTIFICATION_ID, notice)
  }

  fun classifyDeviceClass(btClass: BluetoothClass?): String {
    if (btClass == null) return "other"
    return when (btClass.majorDeviceClass) {
      BluetoothClass.Device.Major.AUDIO_VIDEO -> "audio"
      BluetoothClass.Device.Major.PHONE -> "phone"
      BluetoothClass.Device.Major.COMPUTER -> "computer"
      BluetoothClass.Device.Major.WEARABLE -> "wearable"
      BluetoothClass.Device.Major.PERIPHERAL -> "peripheral"
      else -> "other"
    }
  }

  @Suppress("DEPRECATION")
  private fun getAdapter(context: Context): BluetoothAdapter? {
    val mgr = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    return mgr?.adapter ?: BluetoothAdapter.getDefaultAdapter()
  }

  fun hasConnectPermission(context: Context): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) ==
        PackageManager.PERMISSION_GRANTED
    } else {
      true
    }
  }

  fun hasScanPermission(context: Context): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_SCAN) ==
        PackageManager.PERMISSION_GRANTED
    } else {
      true
    }
  }

  fun hasLocationPermissionIfRequired(context: Context): Boolean {
    return if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
      ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED
    } else {
      true
    }
  }

  private fun toJson(status: HostBluetoothStatus, ok: Boolean): String {
    val obj = JSONObject()
    obj.put("ok", ok)
    obj.put("supported", status.supported)
    obj.put("enabled", status.enabled)
    obj.put("permissionsGranted", status.permissionsGranted)
    obj.put("connectPermissionGranted", status.connectPermissionGranted)
    obj.put("scanPermissionGranted", status.scanPermissionGranted)
    obj.put("locationPermissionRequired", status.locationPermissionRequired)
    obj.put("locationPermissionGranted", status.locationPermissionGranted)
    obj.put("scanning", status.scanning)
    obj.put("adapterName", status.adapterName)
    obj.put("pendingEnablePrompt", status.pendingEnablePrompt)
    obj.put("lastMessage", status.lastMessage)
    obj.put("lastError", status.lastError)

    val pairedArr = JSONArray()
    for (dev in status.pairedDevices) {
      pairedArr.put(deviceToJson(dev))
    }
    obj.put("pairedDevices", pairedArr)

    val nearbyArr = JSONArray()
    for (dev in status.discoveredDevices) {
      nearbyArr.put(deviceToJson(dev))
    }
    obj.put("discoveredDevices", nearbyArr)
    return obj.toString()
  }

  private fun deviceToJson(dev: BtDeviceInfo): JSONObject {
    val dObj = JSONObject()
    dObj.put("name", dev.name)
    dObj.put("address", dev.address)
    dObj.put("category", dev.category)
    dObj.put("paired", dev.paired)
    dObj.put("connected", dev.connected)
    if (dev.rssi != null) {
      dObj.put("rssi", dev.rssi)
    }
    return dObj
  }
}
