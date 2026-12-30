package com.example.lanfilebox.hub

import android.net.Uri
import java.io.File

enum class WifiDirectTransferDirection {
  SEND,
  RECEIVE,
}

enum class WifiDirectTransferStatus {
  QUEUED,
  CONNECTING,
  TRANSFERRING,
  COMPLETED,
  FAILED,
  CANCELED,
}

data class WifiDirectPeer(
  val deviceName: String,
  val deviceAddress: String,
  val primaryDeviceType: String = "",
  val status: Int = 3,
  val isGroupOwner: Boolean = false,
) {
  val statusLabel: String
    get() = WifiDirectProtocol.peerStatusLabel(status)
}

data class WifiDirectConnectionInfo(
  val groupFormed: Boolean = false,
  val isGroupOwner: Boolean = false,
  val groupOwnerIp: String = "",
  val networkName: String = "",
  val passphrase: String = "",
  val connectedClientCount: Int = 0,
  val discoveredPeerIp: String = "",
  val discoveredPeerName: String = "",
  val discoveredPeerPort: Int = WifiDirectProtocol.DEFAULT_P2P_PORT,
)

data class WifiDirectQueuedFile(
  val id: String,
  val fileName: String,
  val sizeBytes: Long,
  val mimeType: String,
  val uri: Uri? = null,
  val localFile: File? = null,
)

data class WifiDirectTransferItem(
  val id: String,
  val direction: WifiDirectTransferDirection,
  val fileName: String,
  val peerLabel: String,
  val totalBytes: Long,
  val bytesTransferred: Long = 0L,
  val speedBytesPerSec: Long = 0L,
  val status: WifiDirectTransferStatus = WifiDirectTransferStatus.QUEUED,
  val verifiedSha256: Boolean = false,
  val savedFile: File? = null,
  val savedDisplayPath: String = "",
  val errorMessage: String = "",
  val startedAtMs: Long = System.currentTimeMillis(),
) {
  val progressFraction: Float
    get() =
      when {
        status == WifiDirectTransferStatus.COMPLETED -> 1f
        totalBytes > 0L -> (bytesTransferred.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
        else -> 0f
      }
}

data class WifiDirectState(
  val wifiEnabled: Boolean = false,
  val p2pEnabled: Boolean = false,
  val hasRequiredPermission: Boolean = false,
  val isDiscovering: Boolean = false,
  val localDeviceName: String = "",
  val localDeviceAddress: String = "",
  val peers: List<WifiDirectPeer> = emptyList(),
  val connection: WifiDirectConnectionInfo = WifiDirectConnectionInfo(),
  val isListenerRunning: Boolean = false,
  val listenPort: Int = WifiDirectProtocol.DEFAULT_P2P_PORT,
  val stagedSendQueue: List<WifiDirectQueuedFile> = emptyList(),
  val remoteHostOffers: List<WifiDirectProtocol.OfferedFileSummary> = emptyList(),
  val transfers: List<WifiDirectTransferItem> = emptyList(),
  val statusMessage: String = "",
  val lastError: String? = null,
)
