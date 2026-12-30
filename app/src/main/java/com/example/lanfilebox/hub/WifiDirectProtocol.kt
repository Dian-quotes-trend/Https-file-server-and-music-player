package com.example.lanfilebox.hub

import java.security.MessageDigest
import java.util.Locale
import org.json.JSONArray
import org.json.JSONObject

/**
 * Pure-JVM framing, validation, and formatting helpers for LAN FileBox Wi-Fi Direct P2P transfers.
 */
object WifiDirectProtocol {
  const val DEFAULT_P2P_PORT = 8988
  const val PROTOCOL_MAGIC = "LFBX_P2P_V1"
  const val STREAM_BUFFER_BYTES = 32 * 1024
  const val MAX_HEADER_LINE_BYTES = 16 * 1024
  const val MAX_OFFERS_RETURNED = 100

  const val CMD_HELLO = "HELLO"
  const val CMD_PUSH_FILE = "PUSH_FILE"
  const val CMD_LIST_OFFERS = "LIST_OFFERS"
  const val CMD_PULL_FILE = "PULL_FILE"

  data class FrameHeader(
    val magic: String = PROTOCOL_MAGIC,
    val command: String,
    val transferId: String = "",
    val fileName: String = "",
    val sizeBytes: Long = 0L,
    val mimeType: String = "application/octet-stream",
    val sha256: String = "",
    val senderName: String = "",
    val listenPort: Int = DEFAULT_P2P_PORT,
    val offerId: String = "",
  )

  data class OfferedFileSummary(
    val offerId: String,
    val fileName: String,
    val sizeBytes: Long,
    val mimeType: String,
  )

  data class TransferAck(
    val ok: Boolean,
    val savedName: String = "",
    val verifiedSha256: Boolean = false,
    val error: String = "",
  )

  fun encodeHeaderLine(header: FrameHeader): String {
    val obj =
      JSONObject().apply {
        put("magic", header.magic)
        put("command", header.command)
        if (header.transferId.isNotEmpty()) put("transferId", header.transferId)
        if (header.fileName.isNotEmpty()) put("fileName", sanitizeFileName(header.fileName))
        if (header.sizeBytes > 0L) put("sizeBytes", header.sizeBytes)
        if (header.mimeType.isNotEmpty()) put("mimeType", header.mimeType.take(120))
        if (header.sha256.isNotEmpty()) put("sha256", header.sha256.lowercase(Locale.US).take(64))
        if (header.senderName.isNotEmpty()) put("senderName", header.senderName.take(80))
        if (header.listenPort in 1..65535) put("listenPort", header.listenPort)
        if (header.offerId.isNotEmpty()) put("offerId", header.offerId.take(64))
      }
    return obj.toString()
  }

  fun decodeHeaderLine(rawLine: String?): FrameHeader? {
    if (rawLine.isNullOrBlank() || rawLine.length > MAX_HEADER_LINE_BYTES) return null
    val obj = runCatching { JSONObject(rawLine.trim()) }.getOrNull() ?: return null
    val magic = obj.optString("magic", "")
    if (magic != PROTOCOL_MAGIC) return null
    val command = obj.optString("command", "").trim().uppercase(Locale.US)
    if (command.isEmpty()) return null
    val rawName = obj.optString("fileName", "")
    val sizeBytes = obj.optLong("sizeBytes", 0L).coerceAtLeast(0L)
    val listenPort = obj.optInt("listenPort", DEFAULT_P2P_PORT).let {
      if (it in 1..65535) it else DEFAULT_P2P_PORT
    }
    return FrameHeader(
      magic = magic,
      command = command,
      transferId = obj.optString("transferId", "").take(64),
      fileName = if (rawName.isNotBlank()) sanitizeFileName(rawName) else "",
      sizeBytes = sizeBytes,
      mimeType = obj.optString("mimeType", "application/octet-stream").ifBlank { "application/octet-stream" }.take(120),
      sha256 = obj.optString("sha256", "").trim().lowercase(Locale.US).take(64),
      senderName = obj.optString("senderName", "").trim().take(80),
      listenPort = listenPort,
      offerId = obj.optString("offerId", "").trim().take(64),
    )
  }

  fun encodeAck(ack: TransferAck): String {
    return JSONObject().apply {
      put("ok", ack.ok)
      if (ack.savedName.isNotEmpty()) put("savedName", ack.savedName)
      put("verifiedSha256", ack.verifiedSha256)
      if (ack.error.isNotEmpty()) put("error", ack.error.take(200))
    }.toString()
  }

  fun decodeAck(rawLine: String?): TransferAck {
    if (rawLine.isNullOrBlank()) return TransferAck(ok = false, error = "Empty peer response.")
    val obj = runCatching { JSONObject(rawLine.trim()) }.getOrNull()
      ?: return TransferAck(ok = false, error = "Malformed peer response.")
    return TransferAck(
      ok = obj.optBoolean("ok", false),
      savedName = obj.optString("savedName", ""),
      verifiedSha256 = obj.optBoolean("verifiedSha256", false),
      error = obj.optString("error", ""),
    )
  }

  fun encodeOffersList(offers: List<OfferedFileSummary>): String {
    val arr = JSONArray()
    offers.take(MAX_OFFERS_RETURNED).forEach { item ->
      arr.put(
        JSONObject().apply {
          put("offerId", item.offerId)
          put("fileName", sanitizeFileName(item.fileName))
          put("sizeBytes", item.sizeBytes.coerceAtLeast(0L))
          put("mimeType", item.mimeType.take(120))
        },
      )
    }
    return JSONObject().apply {
      put("ok", true)
      put("offers", arr)
    }.toString()
  }

  fun decodeOffersList(rawLine: String?): List<OfferedFileSummary> {
    if (rawLine.isNullOrBlank()) return emptyList()
    val obj = runCatching { JSONObject(rawLine.trim()) }.getOrNull() ?: return emptyList()
    if (!obj.optBoolean("ok", false)) return emptyList()
    val arr = obj.optJSONArray("offers") ?: return emptyList()
    return buildList {
      for (i in 0 until arr.length()) {
        val item = arr.optJSONObject(i) ?: continue
        val id = item.optString("offerId", "").trim()
        val name = sanitizeFileName(item.optString("fileName", ""))
        if (id.isNotEmpty() && name.isNotEmpty()) {
          add(
            OfferedFileSummary(
              offerId = id,
              fileName = name,
              sizeBytes = item.optLong("sizeBytes", 0L).coerceAtLeast(0L),
              mimeType = item.optString("mimeType", "application/octet-stream").ifBlank { "application/octet-stream" },
            ),
          )
        }
      }
    }
  }

  /**
   * Sanitizes a peer-supplied filename against path traversal, separators, null bytes, and reserved names.
   */
  fun sanitizeFileName(raw: String?): String {
    val base =
      (raw ?: "")
        .replace('\\', '/')
        .substringAfterLast('/')
        .replace(Regex("[\\u0000-\\u001F\\u007F<>:\"|?*]"), "_")
        .trim()
        .trim('.')
    if (base.isBlank() || base == "." || base == "..") {
      return "wifi_direct_file"
    }
    return if (base.length <= 160) base else {
      val ext = base.substringAfterLast('.', "")
      if (ext.isNotEmpty() && ext.length <= 16) {
        base.take(160 - ext.length - 1) + "." + ext
      } else {
        base.take(160)
      }
    }
  }

  fun digestBytesToHex(bytes: ByteArray): String {
    val md = MessageDigest.getInstance("SHA-256")
    return md.digest(bytes).joinToString("") { "%02x".format(Locale.US, it) }
  }

  fun MessageDigest.toLowerHex(): String =
    digest().joinToString("") { "%02x".format(Locale.US, it) }

  /**
   * Builds a standard WIFI: QR payload for connecting another device directly to the P2P Group Owner AP.
   */
  fun buildWifiQrPayload(ssid: String, passphrase: String): String {
    fun escapeQrField(v: String): String {
      return v
        .replace("\\", "\\\\")
        .replace(";", "\\;")
        .replace(",", "\\,")
        .replace(":", "\\:")
        .replace("\"", "\\\"")
    }
    val safeSsid = escapeQrField(ssid.trim())
    val safePass = escapeQrField(passphrase)
    return if (passphrase.isEmpty()) {
      "WIFI:T:nopass;S:$safeSsid;;"
    } else {
      "WIFI:T:WPA;S:$safeSsid;P:$safePass;;"
    }
  }

  fun peerStatusLabel(status: Int): String {
    return when (status) {
      0 -> "Connected"
      1 -> "Invited"
      2 -> "Failed"
      3 -> "Available"
      4 -> "Unavailable"
      else -> "Unknown"
    }
  }

  fun formatTransferSpeed(bytesPerSec: Long): String {
    if (bytesPerSec <= 0L) return "0 B/s"
    val kb = bytesPerSec / 1024.0
    val mb = kb / 1024.0
    return when {
      mb >= 1.0 -> String.format(Locale.US, "%.1f MB/s", mb)
      kb >= 1.0 -> String.format(Locale.US, "%.0f KB/s", kb)
      else -> "$bytesPerSec B/s"
    }
  }

  fun formatEta(remainingBytes: Long, bytesPerSec: Long): String {
    if (remainingBytes <= 0L || bytesPerSec <= 0L) return ""
    val secs = (remainingBytes / bytesPerSec).coerceAtLeast(1L)
    return when {
      secs < 60L -> "${secs}s left"
      secs < 3600L -> "${secs / 60L}m ${secs % 60L}s left"
      else -> "${secs / 3600L}h ${(secs % 3600L) / 60L}m left"
    }
  }
}
