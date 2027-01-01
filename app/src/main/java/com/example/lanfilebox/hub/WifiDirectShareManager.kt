package com.example.lanfilebox.hub

import android.Manifest
import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.NetworkInfo
import android.net.Uri
import android.net.wifi.WifiManager
import android.net.wifi.WpsInfo
import android.net.wifi.p2p.WifiP2pConfig
import android.net.wifi.p2p.WifiP2pDevice
import android.net.wifi.p2p.WifiP2pDeviceList
import android.net.wifi.p2p.WifiP2pManager
import android.os.Build
import android.os.Environment
import android.os.Looper
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.util.Log
import android.webkit.MimeTypeMap
import androidx.core.content.ContextCompat
import com.example.ServerPreferences
import com.example.lanfilebox.hub.WifiDirectProtocol.toLowerHex
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Manages Android Wi-Fi Direct (WifiP2pManager) peer discovery, AP-less P2P groups,
 * bidirectional TCP socket file transfers, SHA-256 verification, and receive-folder storage.
 */
object WifiDirectShareManager {
  private const val TAG = "WifiDirectShare"
  private const val RECEIVED_SUBDIR = "Wi-Fi Direct"
  private const val SOCKET_CONNECT_TIMEOUT_MS = 8_000
  private const val SOCKET_READ_TIMEOUT_MS = 45_000

  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private val cancelFlags = ConcurrentHashMap<String, Boolean>()
  private val started = AtomicBoolean(false)

  private val _state = MutableStateFlow(WifiDirectState())
  val state: StateFlow<WifiDirectState> = _state.asStateFlow()

  @Volatile private var appContext: Context? = null
  @Volatile private var p2pManager: WifiP2pManager? = null
  @Volatile private var p2pChannel: WifiP2pManager.Channel? = null
  @Volatile private var receiverRegistered = false
  @Volatile private var serverSocket: ServerSocket? = null
  @Volatile private var acceptJob: Job? = null

  private val receiver =
    object : BroadcastReceiver() {
      override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
          WifiManager.WIFI_STATE_CHANGED_ACTION -> refreshRadioAndPermissionState(context)
          WifiP2pManager.WIFI_P2P_STATE_CHANGED_ACTION -> {
            val p2pState = intent.getIntExtra(WifiP2pManager.EXTRA_WIFI_STATE, -1)
            val enabled = p2pState == WifiP2pManager.WIFI_P2P_STATE_ENABLED
            _state.update { it.copy(p2pEnabled = enabled, wifiEnabled = isWifiEnabled(context)) }
          }
          WifiP2pManager.WIFI_P2P_PEERS_CHANGED_ACTION -> {
            @Suppress("DEPRECATION")
            val directList =
              if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(WifiP2pManager.EXTRA_P2P_DEVICE_LIST, WifiP2pDeviceList::class.java)
              } else {
                intent.getParcelableExtra(WifiP2pManager.EXTRA_P2P_DEVICE_LIST)
              }
            if (directList != null) {
              applyDeviceList(directList.deviceList)
            } else {
              requestPeers(context)
            }
          }
          WifiP2pManager.WIFI_P2P_CONNECTION_CHANGED_ACTION -> {
            @Suppress("DEPRECATION")
            val networkInfo =
              if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(WifiP2pManager.EXTRA_NETWORK_INFO, NetworkInfo::class.java)
              } else {
                intent.getParcelableExtra(WifiP2pManager.EXTRA_NETWORK_INFO)
              }
            if (networkInfo == null || networkInfo.isConnected) {
              refreshConnectionDetails(context)
            } else {
              _state.update {
                it.copy(
                  connection = WifiDirectConnectionInfo(),
                  remoteHostOffers = emptyList(),
                  statusMessage = "Wi-Fi Direct link disconnected.",
                )
              }
            }
          }
          WifiP2pManager.WIFI_P2P_THIS_DEVICE_CHANGED_ACTION -> {
            @Suppress("DEPRECATION")
            val device =
              if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(WifiP2pManager.EXTRA_WIFI_P2P_DEVICE, WifiP2pDevice::class.java)
              } else {
                intent.getParcelableExtra(WifiP2pManager.EXTRA_WIFI_P2P_DEVICE)
              }
            if (device != null) {
              _state.update {
                it.copy(
                  localDeviceName = device.deviceName.orEmpty().ifBlank { Build.MODEL.orEmpty() },
                  localDeviceAddress = device.deviceAddress.orEmpty(),
                )
              }
            }
          }
        }
      }
    }

  fun requiredPermissions(): Array<String> {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      arrayOf(Manifest.permission.NEARBY_WIFI_DEVICES)
    } else {
      arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
    }
  }

  fun hasRequiredPermissions(context: Context): Boolean {
    return requiredPermissions().all { perm ->
      ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED
    }
  }

  fun isWifiEnabled(context: Context): Boolean {
    val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
    return runCatching { wm?.isWifiEnabled == true }.getOrDefault(false)
  }

  fun start(context: Context) {
    val appCtx = context.applicationContext
    appContext = appCtx
    if (p2pManager == null) {
      p2pManager = appCtx.getSystemService(Context.WIFI_P2P_SERVICE) as? WifiP2pManager
    }
    if (p2pChannel == null && p2pManager != null) {
      p2pChannel =
        p2pManager?.initialize(appCtx, Looper.getMainLooper()) {
          _state.update { it.copy(statusMessage = "Wi-Fi Direct channel reset.") }
        }
    }
    if (!receiverRegistered) {
      val filter =
        IntentFilter().apply {
          addAction(WifiManager.WIFI_STATE_CHANGED_ACTION)
          addAction(WifiP2pManager.WIFI_P2P_STATE_CHANGED_ACTION)
          addAction(WifiP2pManager.WIFI_P2P_PEERS_CHANGED_ACTION)
          addAction(WifiP2pManager.WIFI_P2P_CONNECTION_CHANGED_ACTION)
          addAction(WifiP2pManager.WIFI_P2P_THIS_DEVICE_CHANGED_ACTION)
        }
      runCatching {
        ContextCompat.registerReceiver(appCtx, receiver, filter, ContextCompat.RECEIVER_EXPORTED)
        receiverRegistered = true
      }
    }
    refreshRadioAndPermissionState(appCtx)
    ensureListenerRunning(appCtx)
    if (started.compareAndSet(false, true)) {
      refreshConnectionDetails(appCtx)
      requestThisDeviceInfo(appCtx)
    }
  }

  fun refreshRadioAndPermissionState(context: Context) {
    val hasPerm = hasRequiredPermissions(context)
    val wifiOn = isWifiEnabled(context)
    _state.update {
      it.copy(
        hasRequiredPermission = hasPerm,
        wifiEnabled = wifiOn,
        p2pEnabled = it.p2pEnabled || wifiOn,
        localDeviceName = it.localDeviceName.ifBlank { Build.MODEL ?: "Android Device" },
      )
    }
    if (hasPerm) {
      requestThisDeviceInfo(context)
      requestPeers(context)
      refreshConnectionDetails(context)
    }
  }

  @SuppressLint("MissingPermission")
  fun requestThisDeviceInfo(context: Context) {
    if (!hasRequiredPermissions(context)) return
    val mgr = p2pManager ?: return
    val ch = p2pChannel ?: return
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      runCatching {
        mgr.requestDeviceInfo(ch) { device ->
          if (device != null) {
            _state.update {
              it.copy(
                localDeviceName = device.deviceName.orEmpty().ifBlank { Build.MODEL.orEmpty() },
                localDeviceAddress = device.deviceAddress.orEmpty(),
              )
            }
          }
        }
      }
    }
  }

  @SuppressLint("MissingPermission")
  fun requestPeers(context: Context) {
    if (!hasRequiredPermissions(context)) return
    val mgr = p2pManager ?: return
    val ch = p2pChannel ?: return
    runCatching {
      mgr.requestPeers(ch) { peerList ->
        applyDeviceList(peerList.deviceList)
      }
    }
  }

  private fun applyDeviceList(devices: Collection<WifiP2pDevice>) {
    val mapped =
      devices.map { d ->
        WifiDirectPeer(
          deviceName = d.deviceName.orEmpty().ifBlank { d.deviceAddress ?: "Nearby Device" },
          deviceAddress = d.deviceAddress.orEmpty(),
          primaryDeviceType = d.primaryDeviceType.orEmpty(),
          status = d.status,
          isGroupOwner = d.isGroupOwner,
        )
      }.sortedWith(compareBy<WifiDirectPeer> { it.status != WifiP2pDevice.CONNECTED }.thenBy { it.deviceName.lowercase(Locale.US) })
    _state.update { it.copy(peers = mapped) }
  }

  @SuppressLint("MissingPermission")
  fun startDiscovery(context: Context) {
    start(context)
    if (!hasRequiredPermissions(context)) {
      _state.update { it.copy(lastError = "Grant Nearby Wi-Fi permission to scan peers.") }
      return
    }
    if (!isWifiEnabled(context)) {
      _state.update { it.copy(lastError = "Turn on Wi-Fi to discover Wi-Fi Direct peers.") }
      return
    }
    val mgr = p2pManager
    val ch = p2pChannel
    if (mgr == null || ch == null) {
      _state.update { it.copy(lastError = "Wi-Fi Direct hardware is unavailable on this device.") }
      return
    }
    _state.update { it.copy(isDiscovering = true, lastError = null, statusMessage = "Scanning for nearby Wi-Fi Direct peers…") }
    mgr.discoverPeers(
      ch,
      object : WifiP2pManager.ActionListener {
        override fun onSuccess() {
          _state.update { it.copy(isDiscovering = true, statusMessage = "Peer discovery active. Make sure Wi-Fi Direct is open on the other device.") }
          requestPeers(context)
        }

        override fun onFailure(reason: Int) {
          _state.update {
            it.copy(
              isDiscovering = false,
              lastError = p2pFailureReasonText(reason),
            )
          }
        }
      },
    )
  }

  fun stopDiscovery() {
    val mgr = p2pManager ?: return
    val ch = p2pChannel ?: return
    mgr.stopPeerDiscovery(
      ch,
      object : WifiP2pManager.ActionListener {
        override fun onSuccess() {
          _state.update { it.copy(isDiscovering = false, statusMessage = "Peer scan stopped.") }
        }

        override fun onFailure(reason: Int) {
          _state.update { it.copy(isDiscovering = false) }
        }
      },
    )
  }

  @SuppressLint("MissingPermission")
  fun connectToPeer(context: Context, peerAddress: String) {
    start(context)
    if (!hasRequiredPermissions(context)) {
      _state.update { it.copy(lastError = "Grant Nearby Wi-Fi permission first.") }
      return
    }
    val mgr = p2pManager ?: return
    val ch = p2pChannel ?: return
    val config =
      WifiP2pConfig().apply {
        deviceAddress = peerAddress
        wps.setup = WpsInfo.PBC
      }
    _state.update { it.copy(lastError = null, statusMessage = "Connecting to $peerAddress…") }
    mgr.connect(
      ch,
      config,
      object : WifiP2pManager.ActionListener {
        override fun onSuccess() {
          _state.update { it.copy(statusMessage = "Connection invitation sent. Accept prompt on peer device.") }
        }

        override fun onFailure(reason: Int) {
          _state.update { it.copy(lastError = "Failed to connect: ${p2pFailureReasonText(reason)}") }
        }
      },
    )
  }

  @SuppressLint("MissingPermission")
  fun createAutonomousGroup(context: Context) {
    start(context)
    if (!hasRequiredPermissions(context)) {
      _state.update { it.copy(lastError = "Grant Nearby Wi-Fi permission first.") }
      return
    }
    val mgr = p2pManager ?: return
    val ch = p2pChannel ?: return
    _state.update { it.copy(lastError = null, statusMessage = "Creating AP-less Wi-Fi Direct group…") }
    mgr.createGroup(
      ch,
      object : WifiP2pManager.ActionListener {
        override fun onSuccess() {
          _state.update { it.copy(statusMessage = "Wi-Fi Direct Group created. Peers can connect directly.") }
          refreshConnectionDetails(context)
        }

        override fun onFailure(reason: Int) {
          _state.update { it.copy(lastError = "Could not create Wi-Fi Direct group: ${p2pFailureReasonText(reason)}") }
        }
      },
    )
  }

  fun disconnectGroup(context: Context) {
    val mgr = p2pManager ?: return
    val ch = p2pChannel ?: return
    mgr.cancelConnect(ch, null)
    mgr.removeGroup(
      ch,
      object : WifiP2pManager.ActionListener {
        override fun onSuccess() {
          _state.update {
            it.copy(
              connection = WifiDirectConnectionInfo(),
              remoteHostOffers = emptyList(),
              statusMessage = "Wi-Fi Direct group closed.",
            )
          }
        }

        override fun onFailure(reason: Int) {
          refreshConnectionDetails(context)
        }
      },
    )
  }

  @SuppressLint("MissingPermission")
  fun refreshConnectionDetails(context: Context) {
    val mgr = p2pManager ?: return
    val ch = p2pChannel ?: return
    mgr.requestConnectionInfo(ch) { info ->
      if (info == null || !info.groupFormed) {
        _state.update {
          it.copy(
            connection = WifiDirectConnectionInfo(),
            remoteHostOffers = emptyList(),
          )
        }
        return@requestConnectionInfo
      }
      val goIp = info.groupOwnerAddress?.hostAddress.orEmpty()
      _state.update { prev ->
        prev.copy(
          isDiscovering = false,
          connection =
            prev.connection.copy(
              groupFormed = true,
              isGroupOwner = info.isGroupOwner,
              groupOwnerIp = goIp,
            ),
          statusMessage =
            if (info.isGroupOwner) "Group Owner ready at $goIp"
            else "Connected to Group Owner ($goIp)",
        )
      }
      if (hasRequiredPermissions(context)) {
        runCatching {
          mgr.requestGroupInfo(ch) { group ->
            if (group != null) {
              _state.update { prev ->
                prev.copy(
                  connection =
                    prev.connection.copy(
                      networkName = group.networkName.orEmpty(),
                      passphrase = group.passphrase.orEmpty(),
                      connectedClientCount = group.clientList?.size ?: 0,
                    ),
                )
              }
            }
          }
        }
      }
      if (!info.isGroupOwner && goIp.isNotBlank()) {
        scope.launch {
          sendHelloToGroupOwner(goIp)
          pullOffersFromHost(context)
        }
      }
    }
  }

  fun queueUris(context: Context, uris: List<Uri>) {
    if (uris.isEmpty()) return
    val resolver = context.contentResolver
    val newItems =
      uris.map { uri ->
        var name = "shared_file_${System.currentTimeMillis()}"
        var size = -1L
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
          if (c.moveToFirst()) {
            val ni = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            val si = c.getColumnIndex(OpenableColumns.SIZE)
            if (ni >= 0) c.getString(ni)?.trim()?.takeIf { it.isNotEmpty() }?.let { name = it }
            if (si >= 0 && !c.isNull(si)) size = c.getLong(si)
          }
        }
        val cleanName = WifiDirectProtocol.sanitizeFileName(name)
        val mime = resolver.getType(uri)?.takeIf { it.isNotBlank() } ?: guessMime(cleanName)
        WifiDirectQueuedFile(
          id = UUID.randomUUID().toString(),
          fileName = cleanName,
          sizeBytes = size.coerceAtLeast(0L),
          mimeType = mime,
          uri = uri,
        )
      }
    _state.update { it.copy(stagedSendQueue = it.stagedSendQueue + newItems, lastError = null) }
  }

  fun queueLocalFile(file: File): Boolean {
    if (!file.exists() || !file.isFile || !file.canRead()) return false
    val cleanName = WifiDirectProtocol.sanitizeFileName(file.name)
    val item =
      WifiDirectQueuedFile(
        id = UUID.randomUUID().toString(),
        fileName = cleanName,
        sizeBytes = file.length(),
        mimeType = guessMime(cleanName),
        localFile = file,
      )
    _state.update { prev ->
      if (prev.stagedSendQueue.any { it.localFile?.absolutePath == file.absolutePath }) prev
      else prev.copy(stagedSendQueue = prev.stagedSendQueue + item, lastError = null)
    }
    return true
  }

  fun removeQueuedFile(id: String) {
    _state.update { it.copy(stagedSendQueue = it.stagedSendQueue.filterNot { q -> q.id == id }) }
  }

  fun clearSendQueue() {
    _state.update { it.copy(stagedSendQueue = emptyList()) }
  }

  fun cancelTransfer(transferId: String) {
    cancelFlags[transferId] = true
  }

  fun clearCompletedTransfers() {
    _state.update { prev ->
      prev.copy(
        transfers =
          prev.transfers.filter {
            it.status == WifiDirectTransferStatus.QUEUED ||
              it.status == WifiDirectTransferStatus.CONNECTING ||
              it.status == WifiDirectTransferStatus.TRANSFERRING
          },
      )
    }
  }

  fun sendQueuedFiles(context: Context) {
    val snapshot = _state.value
    if (snapshot.stagedSendQueue.isEmpty()) {
      _state.update { it.copy(lastError = "Add one or more files to the queue first.") }
      return
    }
    val conn = snapshot.connection
    if (!conn.groupFormed) {
      _state.update { it.copy(lastError = "Connect to a Wi-Fi Direct peer or create a group first.") }
      return
    }
    val targetIp: String
    val targetPort: Int
    if (!conn.isGroupOwner && conn.groupOwnerIp.isNotBlank()) {
      targetIp = conn.groupOwnerIp
      targetPort = WifiDirectProtocol.DEFAULT_P2P_PORT
    } else if (conn.isGroupOwner && conn.discoveredPeerIp.isNotBlank()) {
      targetIp = conn.discoveredPeerIp
      targetPort = conn.discoveredPeerPort
    } else {
      _state.update {
        it.copy(
          statusMessage = "Waiting for peer to open LAN FileBox Wi-Fi Direct (or pull offered files from this Group Owner).",
          lastError = null,
        )
      }
      return
    }

    val batch = snapshot.stagedSendQueue
    _state.update { it.copy(stagedSendQueue = emptyList(), lastError = null) }
    scope.launch {
      batch.forEach { queued ->
        pushSingleQueuedFile(context.applicationContext, queued, targetIp, targetPort)
      }
    }
  }

  fun pullOffersFromHost(context: Context) {
    val conn = _state.value.connection
    if (!conn.groupFormed || conn.isGroupOwner || conn.groupOwnerIp.isBlank()) return
    scope.launch {
      runCatching {
        Socket().use { socket ->
          socket.connect(InetSocketAddress(conn.groupOwnerIp, WifiDirectProtocol.DEFAULT_P2P_PORT), SOCKET_CONNECT_TIMEOUT_MS)
          socket.soTimeout = SOCKET_READ_TIMEOUT_MS
          val out = BufferedOutputStream(socket.getOutputStream())
          val header =
            WifiDirectProtocol.FrameHeader(
              command = WifiDirectProtocol.CMD_LIST_OFFERS,
              senderName = _state.value.localDeviceName,
              listenPort = _state.value.listenPort,
            )
          out.write((WifiDirectProtocol.encodeHeaderLine(header) + "\n").toByteArray(StandardCharsets.UTF_8))
          out.flush()
          val input = BufferedInputStream(socket.getInputStream())
          val line = readHeaderLine(input)
          val offers = WifiDirectProtocol.decodeOffersList(line)
          _state.update { it.copy(remoteHostOffers = offers) }
        }
      }
    }
  }

  fun pullOfferedFile(context: Context, offer: WifiDirectProtocol.OfferedFileSummary) {
    val conn = _state.value.connection
    if (!conn.groupFormed || conn.isGroupOwner || conn.groupOwnerIp.isBlank()) return
    val appCtx = context.applicationContext
    val transferId = UUID.randomUUID().toString()
    upsertTransfer(
      WifiDirectTransferItem(
        id = transferId,
        direction = WifiDirectTransferDirection.RECEIVE,
        fileName = offer.fileName,
        peerLabel = conn.groupOwnerIp,
        totalBytes = offer.sizeBytes,
        status = WifiDirectTransferStatus.CONNECTING,
      ),
    )
    scope.launch {
      var tempFile: File? = null
      try {
        Socket().use { socket ->
          socket.connect(InetSocketAddress(conn.groupOwnerIp, WifiDirectProtocol.DEFAULT_P2P_PORT), SOCKET_CONNECT_TIMEOUT_MS)
          socket.soTimeout = SOCKET_READ_TIMEOUT_MS
          val out = BufferedOutputStream(socket.getOutputStream())
          val req =
            WifiDirectProtocol.FrameHeader(
              command = WifiDirectProtocol.CMD_PULL_FILE,
              transferId = transferId,
              offerId = offer.offerId,
              senderName = _state.value.localDeviceName,
            )
          out.write((WifiDirectProtocol.encodeHeaderLine(req) + "\n").toByteArray(StandardCharsets.UTF_8))
          out.flush()

          val input = BufferedInputStream(socket.getInputStream(), WifiDirectProtocol.STREAM_BUFFER_BYTES)
          val respHeader =
            WifiDirectProtocol.decodeHeaderLine(readHeaderLine(input))
              ?: throw IllegalStateException("Host did not return file header.")
          val dir = resolveReceiveDirectory(appCtx)
          val finalTarget = resolveUniqueTargetFile(dir, respHeader.fileName.ifBlank { offer.fileName })
          tempFile = File(dir, ".tmp_${transferId.take(12)}")
          val receivedSha =
            streamExactBytesWithDigest(
              input = input,
              targetFile = tempFile,
              expectedBytes = respHeader.sizeBytes,
              transferId = transferId,
            )
          if (!tempFile.renameTo(finalTarget)) {
            tempFile.copyTo(finalTarget, overwrite = true)
            tempFile.delete()
          }
          val verified = respHeader.sha256.isNotEmpty() && respHeader.sha256.equals(receivedSha, ignoreCase = true)
          updateTransfer(transferId) {
            it.copy(
              status = WifiDirectTransferStatus.COMPLETED,
              bytesTransferred = finalTarget.length(),
              verifiedSha256 = verified,
              savedFile = finalTarget,
              savedDisplayPath = "/$RECEIVED_SUBDIR/${finalTarget.name}",
            )
          }
          com.example.lanfilebox.AudioFeedbackManager.onFileUploadComplete(context)
        }
      } catch (e: Throwable) {
        runCatching { tempFile?.delete() }
        val canceled = cancelFlags.remove(transferId) == true
        updateTransfer(transferId) {
          it.copy(
            status = if (canceled) WifiDirectTransferStatus.CANCELED else WifiDirectTransferStatus.FAILED,
            errorMessage = if (canceled) "Canceled" else (e.localizedMessage ?: "Pull failed."),
          )
        }
      }
    }
  }

  fun saveReceivedToDownloads(context: Context, item: WifiDirectTransferItem): Result<String> {
    val src = item.savedFile ?: return Result.failure(IllegalStateException("File is no longer available."))
    if (!src.exists()) return Result.failure(IllegalStateException("File no longer exists on disk."))
    return runCatching {
      val cleanName = WifiDirectProtocol.sanitizeFileName(src.name)
      val mime = guessMime(cleanName)
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val values =
          ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, cleanName)
            put(MediaStore.Downloads.MIME_TYPE, mime)
            put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/LANFileBox")
          }
        val resolver = context.contentResolver
        val outUri =
          resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            ?: throw IllegalStateException("Could not create entry in Downloads.")
        FileInputStream(src).use { input ->
          resolver.openOutputStream(outUri)?.use { out ->
            input.copyTo(out, WifiDirectProtocol.STREAM_BUFFER_BYTES)
          } ?: throw IllegalStateException("Could not write to Downloads.")
        }
        "Downloads/LANFileBox/$cleanName"
      } else {
        val dlDir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir
        dlDir.mkdirs()
        val dest = resolveUniqueTargetFile(dlDir, cleanName)
        src.copyTo(dest, overwrite = false)
        dest.absolutePath
      }
    }
  }

  private fun ensureListenerRunning(context: Context) {
    if (acceptJob?.isActive == true) return
    acceptJob =
      scope.launch {
        val boundSocket =
          runCatching {
            ServerSocket().apply {
              reuseAddress = true
              bind(InetSocketAddress(WifiDirectProtocol.DEFAULT_P2P_PORT))
            }
          }.getOrElse {
            runCatching { ServerSocket(0) }.getOrNull()
          }
        if (boundSocket == null) {
          _state.update { it.copy(isListenerRunning = false, lastError = "Could not open Wi-Fi Direct transfer port.") }
          return@launch
        }
        serverSocket = boundSocket
        val port = boundSocket.localPort
        _state.update { it.copy(isListenerRunning = true, listenPort = port) }
        try {
          while (!boundSocket.isClosed) {
            val client = boundSocket.accept()
            scope.launch { handleIncomingSocket(context, client) }
          }
        } catch (e: Exception) {
          if (!boundSocket.isClosed) {
            Log.w(TAG, "P2P listener stopped: ${e.message}")
          }
        } finally {
          _state.update { it.copy(isListenerRunning = false) }
        }
      }
  }

  private fun handleIncomingSocket(context: Context, socket: Socket) {
    socket.use { sock ->
      sock.soTimeout = SOCKET_READ_TIMEOUT_MS
      val remoteIp = sock.inetAddress?.hostAddress.orEmpty()
      val input = BufferedInputStream(sock.getInputStream(), WifiDirectProtocol.STREAM_BUFFER_BYTES)
      val out = BufferedOutputStream(sock.getOutputStream(), WifiDirectProtocol.STREAM_BUFFER_BYTES)
      val line = readHeaderLine(input)
      val header = WifiDirectProtocol.decodeHeaderLine(line) ?: return

      when (header.command) {
        WifiDirectProtocol.CMD_HELLO -> {
          if (remoteIp.isNotBlank()) {
            _state.update { prev ->
              prev.copy(
                connection =
                  prev.connection.copy(
                    discoveredPeerIp = remoteIp,
                    discoveredPeerName = header.senderName.ifBlank { remoteIp },
                    discoveredPeerPort = header.listenPort,
                  ),
                statusMessage = "Peer ${header.senderName.ifBlank { remoteIp }} linked for direct transfer",
              )
            }
          }
          val ack = WifiDirectProtocol.encodeAck(WifiDirectProtocol.TransferAck(ok = true))
          out.write((ack + "\n").toByteArray(StandardCharsets.UTF_8))
          out.flush()
        }

        WifiDirectProtocol.CMD_LIST_OFFERS -> {
          val offers =
            _state.value.stagedSendQueue.map { q ->
              WifiDirectProtocol.OfferedFileSummary(
                offerId = q.id,
                fileName = q.fileName,
                sizeBytes = q.sizeBytes,
                mimeType = q.mimeType,
              )
            }
          out.write((WifiDirectProtocol.encodeOffersList(offers) + "\n").toByteArray(StandardCharsets.UTF_8))
          out.flush()
        }

        WifiDirectProtocol.CMD_PULL_FILE -> {
          val offer = _state.value.stagedSendQueue.firstOrNull { it.id == header.offerId } ?: return
          streamQueuedFileToSocket(context, offer, out, header.transferId.ifBlank { UUID.randomUUID().toString() }, remoteIp)
        }

        WifiDirectProtocol.CMD_PUSH_FILE -> {
          receivePushedFile(context, header, remoteIp, input, out)
        }
      }
    }
  }

  private fun receivePushedFile(
    context: Context,
    header: WifiDirectProtocol.FrameHeader,
    remoteIp: String,
    input: InputStream,
    out: BufferedOutputStream,
  ) {
    val transferId = header.transferId.ifBlank { UUID.randomUUID().toString() }
    val cleanName = WifiDirectProtocol.sanitizeFileName(header.fileName)
    val peerLabel = header.senderName.ifBlank { remoteIp.ifBlank { "Wi-Fi Direct Peer" } }
    upsertTransfer(
      WifiDirectTransferItem(
        id = transferId,
        direction = WifiDirectTransferDirection.RECEIVE,
        fileName = cleanName,
        peerLabel = peerLabel,
        totalBytes = header.sizeBytes,
        status = WifiDirectTransferStatus.TRANSFERRING,
      ),
    )
    var tempFile: File? = null
    try {
      val dir = resolveReceiveDirectory(context)
      val finalTarget = resolveUniqueTargetFile(dir, cleanName)
      tempFile = File(dir, ".tmp_${transferId.take(12)}")
      val receivedSha = streamExactBytesWithDigest(input, tempFile, header.sizeBytes, transferId)
      if (!tempFile.renameTo(finalTarget)) {
        tempFile.copyTo(finalTarget, overwrite = true)
        tempFile.delete()
      }
      val verified = header.sha256.isEmpty() || header.sha256.equals(receivedSha, ignoreCase = true)
      updateTransfer(transferId) {
        it.copy(
          status = WifiDirectTransferStatus.COMPLETED,
          bytesTransferred = finalTarget.length(),
          verifiedSha256 = verified,
          savedFile = finalTarget,
          savedDisplayPath = "/$RECEIVED_SUBDIR/${finalTarget.name}",
        )
      }
      com.example.lanfilebox.AudioFeedbackManager.onFileUploadComplete(context)
      val ack =
        WifiDirectProtocol.encodeAck(
          WifiDirectProtocol.TransferAck(ok = true, savedName = finalTarget.name, verifiedSha256 = verified),
        )
      out.write((ack + "\n").toByteArray(StandardCharsets.UTF_8))
      out.flush()
    } catch (e: Throwable) {
      runCatching { tempFile?.delete() }
      val canceled = cancelFlags.remove(transferId) == true
      updateTransfer(transferId) {
        it.copy(
          status = if (canceled) WifiDirectTransferStatus.CANCELED else WifiDirectTransferStatus.FAILED,
          errorMessage = if (canceled) "Canceled" else (e.localizedMessage ?: "Receive failed."),
        )
      }
      val ack = WifiDirectProtocol.encodeAck(WifiDirectProtocol.TransferAck(ok = false, error = e.message ?: "Failed"))
      runCatching {
        out.write((ack + "\n").toByteArray(StandardCharsets.UTF_8))
        out.flush()
      }
    }
  }

  private fun pushSingleQueuedFile(
    context: Context,
    queued: WifiDirectQueuedFile,
    targetIp: String,
    targetPort: Int,
  ) {
    val transferId = UUID.randomUUID().toString()
    upsertTransfer(
      WifiDirectTransferItem(
        id = transferId,
        direction = WifiDirectTransferDirection.SEND,
        fileName = queued.fileName,
        peerLabel = targetIp,
        totalBytes = queued.sizeBytes,
        status = WifiDirectTransferStatus.CONNECTING,
      ),
    )
    try {
      val (actualLength, sha256) = computeQueuedSizeAndSha256(context, queued)
      updateTransfer(transferId) { it.copy(totalBytes = actualLength, status = WifiDirectTransferStatus.TRANSFERRING) }
      Socket().use { socket ->
        socket.connect(InetSocketAddress(targetIp, targetPort), SOCKET_CONNECT_TIMEOUT_MS)
        socket.soTimeout = SOCKET_READ_TIMEOUT_MS
        val out = BufferedOutputStream(socket.getOutputStream(), WifiDirectProtocol.STREAM_BUFFER_BYTES)
        val header =
          WifiDirectProtocol.FrameHeader(
            command = WifiDirectProtocol.CMD_PUSH_FILE,
            transferId = transferId,
            fileName = queued.fileName,
            sizeBytes = actualLength,
            mimeType = queued.mimeType,
            sha256 = sha256,
            senderName = _state.value.localDeviceName,
            listenPort = _state.value.listenPort,
          )
        out.write((WifiDirectProtocol.encodeHeaderLine(header) + "\n").toByteArray(StandardCharsets.UTF_8))
        out.flush()
        streamQueuedInput(context, queued) { input ->
          val buf = ByteArray(WifiDirectProtocol.STREAM_BUFFER_BYTES)
          var sent = 0L
          val startMs = System.currentTimeMillis()
          var lastUiMs = 0L
          while (true) {
            if (cancelFlags[transferId] == true) throw IllegalStateException("Transfer canceled.")
            val n = input.read(buf)
            if (n <= 0) break
            out.write(buf, 0, n)
            sent += n
            val now = System.currentTimeMillis()
            if (now - lastUiMs >= 140L || sent == actualLength) {
              lastUiMs = now
              val elapsedMs = (now - startMs).coerceAtLeast(100L)
              val speed = (sent * 1000L) / elapsedMs
              updateTransfer(transferId) { it.copy(bytesTransferred = sent, speedBytesPerSec = speed) }
            }
          }
          out.flush()
        }
        val input = BufferedInputStream(socket.getInputStream())
        val ack = WifiDirectProtocol.decodeAck(readHeaderLine(input))
        if (!ack.ok) throw IllegalStateException(ack.error.ifBlank { "Peer rejected transfer." })
        updateTransfer(transferId) {
          it.copy(
            status = WifiDirectTransferStatus.COMPLETED,
            bytesTransferred = actualLength,
            verifiedSha256 = ack.verifiedSha256,
          )
        }
        com.example.lanfilebox.AudioFeedbackManager.onFileDownloadComplete(context)
      }
    } catch (e: Throwable) {
      val canceled = cancelFlags.remove(transferId) == true
      updateTransfer(transferId) {
        it.copy(
          status = if (canceled) WifiDirectTransferStatus.CANCELED else WifiDirectTransferStatus.FAILED,
          errorMessage = if (canceled) "Canceled" else (e.localizedMessage ?: "Send failed."),
        )
      }
    }
  }

  private fun streamQueuedFileToSocket(
    context: Context,
    queued: WifiDirectQueuedFile,
    out: BufferedOutputStream,
    transferId: String,
    remoteIp: String,
  ) {
    val (actualLength, sha256) = computeQueuedSizeAndSha256(context, queued)
    upsertTransfer(
      WifiDirectTransferItem(
        id = transferId,
        direction = WifiDirectTransferDirection.SEND,
        fileName = queued.fileName,
        peerLabel = remoteIp,
        totalBytes = actualLength,
        status = WifiDirectTransferStatus.TRANSFERRING,
      ),
    )
    try {
      val header =
        WifiDirectProtocol.FrameHeader(
          command = WifiDirectProtocol.CMD_PULL_FILE,
          transferId = transferId,
          fileName = queued.fileName,
          sizeBytes = actualLength,
          mimeType = queued.mimeType,
          sha256 = sha256,
          senderName = _state.value.localDeviceName,
        )
      out.write((WifiDirectProtocol.encodeHeaderLine(header) + "\n").toByteArray(StandardCharsets.UTF_8))
      out.flush()
      streamQueuedInput(context, queued) { input ->
        val buf = ByteArray(WifiDirectProtocol.STREAM_BUFFER_BYTES)
        var sent = 0L
        val startMs = System.currentTimeMillis()
        while (true) {
          val n = input.read(buf)
          if (n <= 0) break
          out.write(buf, 0, n)
          sent += n
          val speed = (sent * 1000L) / (System.currentTimeMillis() - startMs).coerceAtLeast(100L)
          updateTransfer(transferId) { it.copy(bytesTransferred = sent, speedBytesPerSec = speed) }
        }
        out.flush()
      }
      updateTransfer(transferId) {
        it.copy(status = WifiDirectTransferStatus.COMPLETED, bytesTransferred = actualLength, verifiedSha256 = true)
      }
    } catch (e: Throwable) {
      updateTransfer(transferId) {
        it.copy(status = WifiDirectTransferStatus.FAILED, errorMessage = e.localizedMessage ?: "Send failed.")
      }
    }
  }

  private fun sendHelloToGroupOwner(goIp: String) {
    runCatching {
      Socket().use { socket ->
        socket.connect(InetSocketAddress(goIp, WifiDirectProtocol.DEFAULT_P2P_PORT), SOCKET_CONNECT_TIMEOUT_MS)
        socket.soTimeout = SOCKET_CONNECT_TIMEOUT_MS
        val out = BufferedOutputStream(socket.getOutputStream())
        val hello =
          WifiDirectProtocol.FrameHeader(
            command = WifiDirectProtocol.CMD_HELLO,
            senderName = _state.value.localDeviceName,
            listenPort = _state.value.listenPort,
          )
        out.write((WifiDirectProtocol.encodeHeaderLine(hello) + "\n").toByteArray(StandardCharsets.UTF_8))
        out.flush()
        readHeaderLine(BufferedInputStream(socket.getInputStream()))
      }
    }
  }

  private fun streamExactBytesWithDigest(
    input: InputStream,
    targetFile: File,
    expectedBytes: Long,
    transferId: String,
  ): String {
    val digest = MessageDigest.getInstance("SHA-256")
    val buf = ByteArray(WifiDirectProtocol.STREAM_BUFFER_BYTES)
    var remaining = expectedBytes
    var received = 0L
    val startMs = System.currentTimeMillis()
    var lastUiMs = 0L
    FileOutputStream(targetFile).use { fos ->
      BufferedOutputStream(fos, WifiDirectProtocol.STREAM_BUFFER_BYTES).use { out ->
        while (remaining > 0L) {
          if (cancelFlags[transferId] == true) throw IllegalStateException("Transfer canceled.")
          val toRead = minOf(buf.size.toLong(), remaining).toInt()
          val n = input.read(buf, 0, toRead)
          if (n <= 0) throw IllegalStateException("Unexpected end of stream from peer.")
          out.write(buf, 0, n)
          digest.update(buf, 0, n)
          remaining -= n
          received += n
          val now = System.currentTimeMillis()
          if (now - lastUiMs >= 140L || remaining == 0L) {
            lastUiMs = now
            val speed = (received * 1000L) / (now - startMs).coerceAtLeast(100L)
            updateTransfer(transferId) { it.copy(bytesTransferred = received, speedBytesPerSec = speed) }
          }
        }
        out.flush()
      }
    }
    return digest.toLowerHex()
  }

  private fun readHeaderLine(input: InputStream): String? {
    val baos = ByteArrayOutputStream(256)
    var count = 0
    while (count < WifiDirectProtocol.MAX_HEADER_LINE_BYTES) {
      val b = input.read()
      if (b < 0) break
      if (b == '\n'.code) break
      if (b != '\r'.code) {
        baos.write(b)
      }
      count++
    }
    return if (baos.size() == 0) null else baos.toString(StandardCharsets.UTF_8.name())
  }

  private fun computeQueuedSizeAndSha256(context: Context, queued: WifiDirectQueuedFile): Pair<Long, String> {
    val md = MessageDigest.getInstance("SHA-256")
    val buf = ByteArray(WifiDirectProtocol.STREAM_BUFFER_BYTES)
    var total = 0L
    streamQueuedInput(context, queued) { input ->
      while (true) {
        val n = input.read(buf)
        if (n <= 0) break
        md.update(buf, 0, n)
        total += n
      }
    }
    return total to md.toLowerHex()
  }

  private fun streamQueuedInput(context: Context, queued: WifiDirectQueuedFile, reader: (InputStream) -> Unit) {
    val local = queued.localFile
    if (local != null) {
      FileInputStream(local).use { reader(it) }
      return
    }
    val uri = queued.uri ?: throw IllegalStateException("No file source for '${queued.fileName}'.")
    context.contentResolver.openInputStream(uri)?.use { reader(it) }
      ?: throw IllegalStateException("Cannot open '${queued.fileName}'.")
  }

  private fun resolveReceiveDirectory(context: Context): File {
    val preferred = File(ServerPreferences(context).getRootDirectory(), RECEIVED_SUBDIR)
    if ((preferred.exists() || preferred.mkdirs()) && preferred.canWrite()) {
      return preferred
    }
    return (context.getExternalFilesDir(RECEIVED_SUBDIR) ?: File(context.filesDir, RECEIVED_SUBDIR)).apply { mkdirs() }
  }

  private fun resolveUniqueTargetFile(dir: File, cleanName: String): File {
    var candidate = File(dir, cleanName)
    var idx = 1
    while (candidate.exists() && idx <= 999) {
      val base = cleanName.substringBeforeLast('.', cleanName)
      val ext = cleanName.substringAfterLast('.', "")
      val numbered = if (ext.isEmpty()) "${base}_$idx" else "${base}_$idx.$ext"
      candidate = File(dir, numbered)
      idx++
    }
    return candidate
  }

  private fun upsertTransfer(item: WifiDirectTransferItem) {
    _state.update { prev ->
      prev.copy(transfers = listOf(item) + prev.transfers.filterNot { it.id == item.id }.take(49))
    }
  }

  private fun updateTransfer(id: String, transform: (WifiDirectTransferItem) -> WifiDirectTransferItem) {
    _state.update { prev ->
      prev.copy(transfers = prev.transfers.map { if (it.id == id) transform(it) else it })
    }
  }

  private fun guessMime(fileName: String): String {
    val ext = fileName.substringAfterLast('.', "").lowercase(Locale.US)
    if (ext.isBlank()) return "application/octet-stream"
    return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "application/octet-stream"
  }

  private fun p2pFailureReasonText(reason: Int): String {
    return when (reason) {
      WifiP2pManager.P2P_UNSUPPORTED -> "Wi-Fi Direct is unsupported on this device."
      WifiP2pManager.BUSY -> "Wi-Fi Direct radio is busy. Try again in a moment."
      WifiP2pManager.ERROR -> "Wi-Fi Direct internal error. Make sure Wi-Fi is turned on."
      else -> "Wi-Fi Direct request failed (code $reason)."
    }
  }
}
