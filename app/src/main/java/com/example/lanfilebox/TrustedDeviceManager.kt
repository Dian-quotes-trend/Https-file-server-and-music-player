package com.example.lanfilebox

import android.content.Context
import com.example.DeviceStats
import com.example.ServerRuntimeBus
import java.io.File
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

data class TrustedDeviceRecord(
  val deviceId: String,
  val defaultLabel: String,
  val customLabel: String? = null,
  val lastIp: String,
  val knownIps: List<String> = emptyList(),
  val userAgent: String = "",
  val roleOverride: String = TrustedDeviceManager.ROLE_DEFAULT,
  val sessionEpoch: Long = 1L,
  val firstSeenMs: Long = 0L,
  val lastSeenMs: Long = 0L,
  val lastPath: String = "/",
  val requestCount: Long = 0L,
  val bytesServed: Long = 0L,
  val recentTransfers: List<String> = emptyList(),
  val isLoopback: Boolean = false,
  val blocked: Boolean = false,
  val cookieConfirmed: Boolean = false,
) {
  val label: String
    get() = customLabel?.takeIf { it.isNotBlank() } ?: defaultLabel

  fun isActiveAt(nowMs: Long, windowMs: Long = ServerRuntimeBus.ACTIVE_CLIENT_WINDOW_MS): Boolean {
    return (nowMs - lastSeenMs) in 0L..windowMs
  }
}

data class DeviceResolution(
  val deviceId: String,
  val newlyIssuedCookie: Boolean,
  val record: TrustedDeviceRecord,
)

/**
 * Durable remembered LAN device registry.
 *
 * Uses an HttpOnly device cookie (lanbox_dev) as primary durable identity so devices retain
 * their label, role, block status, and session isolation across DHCP IP address changes
 * and shared NAT/hotspot networks. Each device also maintains an independent sessionEpoch
 * so revoking or forgetting one device does not log out unrelated devices.
 */
object TrustedDeviceManager {
  const val DEVICE_COOKIE_NAME = "lanbox_dev"
  const val LOCAL_HUB_DEVICE_ID = "local_hub"

  const val ROLE_DEFAULT = "default"
  const val ROLE_ADMIN = "admin"
  const val ROLE_READONLY = "readonly"

  private const val STORE_FILE_NAME = "trusted_devices.json"
  private const val MAX_DEVICES = 60
  private const val MAX_KNOWN_IPS = 8
  private const val MAX_RECENT_TRANSFERS = 6
  private const val MAX_FORGOTTEN_IDS = 80
  private const val MAX_LABEL_LEN = 48

  private val lock = Any()
  @Volatile private var initialized = false
  private val recordsMap = LinkedHashMap<String, TrustedDeviceRecord>()
  private val forgottenIds = ArrayDeque<String>()

  private val _devices = MutableStateFlow<List<TrustedDeviceRecord>>(emptyList())
  val devices: StateFlow<List<TrustedDeviceRecord>> = _devices.asStateFlow()

  fun init(context: Context): List<TrustedDeviceRecord> {
    synchronized(lock) {
      if (initialized) return _devices.value
      loadLocked(context.applicationContext)
      initialized = true
      return _devices.value
    }
  }

  fun getDevices(context: Context): List<TrustedDeviceRecord> {
    if (!initialized) return init(context)
    return _devices.value
  }

  fun getDevice(context: Context, deviceId: String?): TrustedDeviceRecord? {
    val cleanId = sanitizeDeviceId(deviceId) ?: return null
    if (!initialized) init(context)
    synchronized(lock) {
      return recordsMap[cleanId]
    }
  }

  fun resolveIncomingDevice(
    context: Context,
    cookieDeviceId: String?,
    clientIp: String?,
    userAgent: String?,
    nowMs: Long = System.currentTimeMillis(),
  ): DeviceResolution? {
    val appCtx = context.applicationContext
    val normIp = ServerRuntimeBus.normalizeClientIp(clientIp)
    val validCookieId = sanitizeDeviceId(cookieDeviceId)
    if (normIp == "unknown" && validCookieId == null) return null

    if (!initialized) init(appCtx)
    val uaClean = userAgent?.trim().orEmpty().take(180)
    val derivedLabel = ServerRuntimeBus.parseDeviceLabel(uaClean)
    val isLoopback = normIp != "unknown" && ServerRuntimeBus.isLoopbackIp(normIp)

    synchronized(lock) {
      if (isLoopback) {
        val existing = recordsMap[LOCAL_HUB_DEVICE_ID]
        val updated =
          if (existing != null) {
            existing.copy(
              defaultLabel = if (uaClean.isNotBlank()) derivedLabel else existing.defaultLabel,
              lastIp = normIp,
              knownIps = mergeIpHistory(existing.knownIps, normIp),
              userAgent = uaClean.ifBlank { existing.userAgent },
              lastSeenMs = maxOf(existing.lastSeenMs, nowMs),
              isLoopback = true,
            )
          } else {
            TrustedDeviceRecord(
              deviceId = LOCAL_HUB_DEVICE_ID,
              defaultLabel = derivedLabel,
              lastIp = normIp,
              knownIps = listOf(normIp),
              userAgent = uaClean,
              firstSeenMs = nowMs,
              lastSeenMs = nowMs,
              isLoopback = true,
              cookieConfirmed = true,
            )
          }
        recordsMap[LOCAL_HUB_DEVICE_ID] = updated
        publishAndSaveLocked(appCtx)
        return DeviceResolution(LOCAL_HUB_DEVICE_ID, newlyIssuedCookie = false, record = updated)
      }

      if (validCookieId != null && !forgottenIds.contains(validCookieId)) {
        val existing = recordsMap[validCookieId]
        if (existing != null) {
          val updated =
            existing.copy(
              defaultLabel = if (uaClean.isNotBlank()) derivedLabel else existing.defaultLabel,
              lastIp = if (normIp != "unknown") normIp else existing.lastIp,
              knownIps = mergeIpHistory(existing.knownIps, normIp),
              userAgent = uaClean.ifBlank { existing.userAgent },
              lastSeenMs = maxOf(existing.lastSeenMs, nowMs),
              cookieConfirmed = true,
            )
          recordsMap[validCookieId] = updated
          publishAndSaveLocked(appCtx)
          return DeviceResolution(validCookieId, newlyIssuedCookie = false, record = updated)
        } else {
          val created =
            TrustedDeviceRecord(
              deviceId = validCookieId,
              defaultLabel = derivedLabel,
              lastIp = if (normIp != "unknown") normIp else "unknown",
              knownIps = if (normIp != "unknown") listOf(normIp) else emptyList(),
              userAgent = uaClean,
              firstSeenMs = nowMs,
              lastSeenMs = nowMs,
              cookieConfirmed = true,
            )
          putDeviceLocked(created)
          publishAndSaveLocked(appCtx)
          return DeviceResolution(validCookieId, newlyIssuedCookie = false, record = created)
        }
      }

      if (validCookieId == null && normIp != "unknown" && looksLikeStatelessCli(uaClean)) {
        val match =
          recordsMap.values.firstOrNull {
            !it.isLoopback && !it.cookieConfirmed && it.lastIp == normIp && it.userAgent == uaClean
          }
        if (match != null) {
          val updated = match.copy(lastSeenMs = maxOf(match.lastSeenMs, nowMs))
          recordsMap[match.deviceId] = updated
          publishAndSaveLocked(appCtx)
          return DeviceResolution(match.deviceId, newlyIssuedCookie = false, record = updated)
        }
      }

      val freshId = generateDeviceIdLocked()
      val created =
        TrustedDeviceRecord(
          deviceId = freshId,
          defaultLabel = derivedLabel,
          lastIp = if (normIp != "unknown") normIp else "unknown",
          knownIps = if (normIp != "unknown") listOf(normIp) else emptyList(),
          userAgent = uaClean,
          firstSeenMs = nowMs,
          lastSeenMs = nowMs,
          isLoopback = false,
          cookieConfirmed = false,
        )
      putDeviceLocked(created)
      publishAndSaveLocked(appCtx)
      return DeviceResolution(freshId, newlyIssuedCookie = true, record = created)
    }
  }

  fun isDeviceOrIpBlocked(context: Context, deviceId: String?, clientIp: String?): Boolean {
    if (IpBlocklistManager.isBlocked(context, clientIp)) return true
    val cleanId = sanitizeDeviceId(deviceId) ?: return false
    if (cleanId == LOCAL_HUB_DEVICE_ID) return false
    if (!initialized) init(context)
    synchronized(lock) {
      val rec = recordsMap[cleanId] ?: return false
      return !rec.isLoopback && rec.blocked
    }
  }

  fun getSessionValidationEpoch(context: Context, deviceId: String?): Long? {
    val cleanId = sanitizeDeviceId(deviceId) ?: return null
    if (!initialized) init(context)
    synchronized(lock) {
      if (forgottenIds.contains(cleanId)) return null
      val rec = recordsMap[cleanId] ?: return null
      if (!rec.isLoopback && rec.blocked) return null
      return rec.sessionEpoch
    }
  }

  fun getRoleOverride(context: Context, deviceId: String?): String {
    val cleanId = sanitizeDeviceId(deviceId) ?: return ROLE_DEFAULT
    if (!initialized) init(context)
    synchronized(lock) {
      return recordsMap[cleanId]?.roleOverride ?: ROLE_DEFAULT
    }
  }

  fun recordRequest(
    context: Context,
    deviceId: String?,
    clientIp: String?,
    userAgent: String?,
    path: String,
    bytesSent: Long,
    isPolling: Boolean,
    nowMs: Long = System.currentTimeMillis(),
  ) {
    val cleanId = sanitizeDeviceId(deviceId) ?: return
    val appCtx = context.applicationContext
    if (!initialized) init(appCtx)
    val normIp = ServerRuntimeBus.normalizeClientIp(clientIp)
    val uaClean = userAgent?.trim().orEmpty().take(180)
    val safeBytes = bytesSent.coerceAtLeast(0L)
    synchronized(lock) {
      val existing = recordsMap[cleanId] ?: return
      val nextReqCount = if (isPolling) existing.requestCount else existing.requestCount + 1L
      val nextPath = if (isPolling) existing.lastPath else path.take(80)
      val updated =
        existing.copy(
          defaultLabel =
            if (uaClean.isNotBlank() && existing.defaultLabel == "LAN Client") {
              ServerRuntimeBus.parseDeviceLabel(uaClean)
            } else {
              existing.defaultLabel
            },
          lastIp = if (normIp != "unknown") normIp else existing.lastIp,
          knownIps = mergeIpHistory(existing.knownIps, normIp),
          lastSeenMs = maxOf(existing.lastSeenMs, nowMs),
          lastPath = nextPath,
          requestCount = nextReqCount,
          bytesServed = existing.bytesServed + safeBytes,
        )
      recordsMap[cleanId] = updated
      publishAndSaveLocked(appCtx)
    }
  }

  fun recordTransfer(
    context: Context,
    deviceId: String?,
    clientIp: String?,
    direction: String,
    fileName: String,
    bytesTransferred: Long,
    nowMs: Long = System.currentTimeMillis(),
  ) {
    val appCtx = context.applicationContext
    if (!initialized) init(appCtx)
    val cleanName = fileName.trim().ifBlank { "file" }.take(38)
    val arrow = if (direction.equals("upload", ignoreCase = true)) "↑" else "↓"
    val sizeLabel = if (bytesTransferred > 0L) " (${DeviceStats.formatBytes(bytesTransferred)})" else ""
    val summary = "$arrow $cleanName$sizeLabel"
    val cleanId = sanitizeDeviceId(deviceId)
    val normIp = ServerRuntimeBus.normalizeClientIp(clientIp)

    synchronized(lock) {
      val target =
        cleanId?.let { recordsMap[it] }
          ?: recordsMap.values
            .filter { !it.isLoopback && it.lastIp == normIp }
            .maxByOrNull { it.lastSeenMs }
          ?: return
      val nextTransfers =
        (listOf(summary) + target.recentTransfers.filterNot { it == summary })
          .take(MAX_RECENT_TRANSFERS)
      recordsMap[target.deviceId] =
        target.copy(
          lastSeenMs = maxOf(target.lastSeenMs, nowMs),
          recentTransfers = nextTransfers,
        )
      publishAndSaveLocked(appCtx)
    }
  }

  fun renameDevice(context: Context, deviceId: String, newLabel: String): Pair<Boolean, String> {
    val cleanId = sanitizeDeviceId(deviceId) ?: return false to "Invalid device ID."
    val trimmed = newLabel.trim().take(MAX_LABEL_LEN)
    val appCtx = context.applicationContext
    if (!initialized) init(appCtx)
    synchronized(lock) {
      val rec = recordsMap[cleanId] ?: return false to "Device record not found."
      val updated = rec.copy(customLabel = trimmed.ifBlank { null })
      recordsMap[cleanId] = updated
      publishAndSaveLocked(appCtx)
      return true to
        if (trimmed.isBlank()) "Reset label to ${updated.defaultLabel}."
        else "Renamed device to ${updated.label}."
    }
  }

  fun setDeviceRole(context: Context, deviceId: String, roleOverride: String): Pair<Boolean, String> {
    val cleanId = sanitizeDeviceId(deviceId) ?: return false to "Invalid device ID."
    val cleanRole =
      when (roleOverride.lowercase(Locale.US)) {
        ROLE_ADMIN -> ROLE_ADMIN
        ROLE_READONLY -> ROLE_READONLY
        else -> ROLE_DEFAULT
      }
    val appCtx = context.applicationContext
    if (!initialized) init(appCtx)
    synchronized(lock) {
      val rec = recordsMap[cleanId] ?: return false to "Device record not found."
      if (rec.isLoopback && cleanRole == ROLE_READONLY) {
        return false to "Local Hub loopback cannot be restricted to read-only."
      }
      recordsMap[cleanId] = rec.copy(roleOverride = cleanRole)
      publishAndSaveLocked(appCtx)
      val desc =
        when (cleanRole) {
          ROLE_ADMIN -> "Admin access"
          ROLE_READONLY -> "Read-only access"
          else -> "Default PIN role"
        }
      return true to "${rec.label}: set to $desc."
    }
  }

  fun revokeDeviceSession(context: Context, deviceId: String): Pair<Boolean, String> {
    val cleanId = sanitizeDeviceId(deviceId) ?: return false to "Invalid device ID."
    val appCtx = context.applicationContext
    if (!initialized) init(appCtx)
    synchronized(lock) {
      val rec = recordsMap[cleanId] ?: return false to "Device record not found."
      val nextEpoch = rec.sessionEpoch + 1L
      recordsMap[cleanId] = rec.copy(sessionEpoch = nextEpoch)
      publishAndSaveLocked(appCtx)
      return true to "Revoked session for ${rec.label}; other devices remain active."
    }
  }

  fun setDeviceBlocked(context: Context, deviceId: String, blocked: Boolean): Pair<Boolean, String> {
    val cleanId = sanitizeDeviceId(deviceId) ?: return false to "Invalid device ID."
    val appCtx = context.applicationContext
    if (!initialized) init(appCtx)
    synchronized(lock) {
      val rec = recordsMap[cleanId] ?: return false to "Device record not found."
      if (rec.isLoopback && blocked) {
        return false to "Local Hub loopback cannot be blocked."
      }
      val nextEpoch = if (blocked) rec.sessionEpoch + 1L else rec.sessionEpoch
      recordsMap[cleanId] = rec.copy(blocked = blocked, sessionEpoch = nextEpoch)
      publishAndSaveLocked(appCtx)
      return true to if (blocked) "Blocked device ${rec.label}." else "Unblocked device ${rec.label}."
    }
  }

  fun forgetDevice(context: Context, deviceId: String): Pair<Boolean, String> {
    val cleanId = sanitizeDeviceId(deviceId) ?: return false to "Invalid device ID."
    val appCtx = context.applicationContext
    if (!initialized) init(appCtx)
    synchronized(lock) {
      val rec = recordsMap.remove(cleanId) ?: return false to "Device record not found."
      if (!rec.isLoopback) {
        if (!forgottenIds.contains(cleanId)) {
          forgottenIds.addLast(cleanId)
          while (forgottenIds.size > MAX_FORGOTTEN_IDS) {
            forgottenIds.removeFirst()
          }
        }
      }
      publishAndSaveLocked(appCtx)
      return true to "Forgot ${rec.label} and invalidated its saved session."
    }
  }

  internal fun sanitizeDeviceId(raw: String?): String? {
    val clean = raw?.trim().orEmpty()
    if (clean.length !in 6..48) return null
    if (!clean.all { it.isLetterOrDigit() || it == '_' || it == '-' }) return null
    return clean
  }

  internal fun resetForTest(context: Context) {
    synchronized(lock) {
      recordsMap.clear()
      forgottenIds.clear()
      File(context.applicationContext.filesDir, STORE_FILE_NAME).delete()
      _devices.value = emptyList()
      initialized = false
    }
  }

  private fun putDeviceLocked(record: TrustedDeviceRecord) {
    recordsMap[record.deviceId] = record
    if (recordsMap.size > MAX_DEVICES) {
      val oldestKey =
        recordsMap.values
          .filter { !it.isLoopback }
          .minByOrNull { it.lastSeenMs }
          ?.deviceId
      if (oldestKey != null && oldestKey != record.deviceId) {
        recordsMap.remove(oldestKey)
      }
    }
  }

  private fun generateDeviceIdLocked(): String {
    while (true) {
      val candidate = "dev_" + UUID.randomUUID().toString().replace("-", "").take(16)
      if (!recordsMap.containsKey(candidate) && !forgottenIds.contains(candidate)) {
        return candidate
      }
    }
  }

  private fun mergeIpHistory(existing: List<String>, ip: String): List<String> {
    if (ip.isBlank() || ip == "unknown") return existing
    return (listOf(ip) + existing.filterNot { it == ip }).take(MAX_KNOWN_IPS)
  }

  private fun looksLikeStatelessCli(ua: String): Boolean {
    if (ua.isBlank()) return false
    val lower = ua.lowercase(Locale.US)
    return "curl/" in lower ||
      "wget/" in lower ||
      "python" in lower ||
      "okhttp" in lower ||
      "httpurlconnection" in lower ||
      "java/" in lower
  }

  private fun publishAndSaveLocked(appCtx: Context) {
    val sorted = recordsMap.values.sortedByDescending { it.lastSeenMs }
    _devices.value = sorted
    runCatching {
      val root = JSONObject()
      val arr = JSONArray()
      for (rec in sorted) {
        val obj = JSONObject().apply {
          put("deviceId", rec.deviceId)
          put("defaultLabel", rec.defaultLabel)
          if (!rec.customLabel.isNullOrBlank()) put("customLabel", rec.customLabel)
          put("lastIp", rec.lastIp)
          put("knownIps", JSONArray(rec.knownIps))
          put("userAgent", rec.userAgent)
          put("roleOverride", rec.roleOverride)
          put("sessionEpoch", rec.sessionEpoch)
          put("firstSeenMs", rec.firstSeenMs)
          put("lastSeenMs", rec.lastSeenMs)
          put("lastPath", rec.lastPath)
          put("requestCount", rec.requestCount)
          put("bytesServed", rec.bytesServed)
          put("recentTransfers", JSONArray(rec.recentTransfers))
          put("isLoopback", rec.isLoopback)
          put("blocked", rec.blocked)
          put("cookieConfirmed", rec.cookieConfirmed)
        }
        arr.put(obj)
      }
      root.put("devices", arr)
      root.put("forgottenIds", JSONArray(forgottenIds.toList()))
      val target = File(appCtx.filesDir, STORE_FILE_NAME)
      val tmp = File(appCtx.filesDir, "$STORE_FILE_NAME.tmp")
      tmp.writeText(root.toString(), Charsets.UTF_8)
      if (!tmp.renameTo(target)) {
        target.writeText(root.toString(), Charsets.UTF_8)
        tmp.delete()
      }
    }
  }

  private fun loadLocked(appCtx: Context) {
    recordsMap.clear()
    forgottenIds.clear()
    val file = File(appCtx.filesDir, STORE_FILE_NAME)
    if (!file.isFile) {
      _devices.value = emptyList()
      return
    }
    runCatching {
      val root = JSONObject(file.readText(Charsets.UTF_8))
      val arr = root.optJSONArray("devices") ?: JSONArray()
      for (i in 0 until arr.length()) {
        val o = arr.optJSONObject(i) ?: continue
        val id = sanitizeDeviceId(o.optString("deviceId")) ?: continue
        val ipsArr = o.optJSONArray("knownIps")
        val ips = buildList {
          if (ipsArr != null) {
            for (j in 0 until ipsArr.length()) {
              val s = ipsArr.optString(j).trim()
              if (s.isNotEmpty()) add(s)
            }
          }
        }
        val xferArr = o.optJSONArray("recentTransfers")
        val xfers = buildList {
          if (xferArr != null) {
            for (j in 0 until xferArr.length()) {
              val s = xferArr.optString(j).trim()
              if (s.isNotEmpty()) add(s)
            }
          }
        }
        recordsMap[id] = TrustedDeviceRecord(
          deviceId = id,
          defaultLabel = o.optString("defaultLabel", "LAN Client"),
          customLabel = o.optString("customLabel", "").takeIf { it.isNotBlank() },
          lastIp = o.optString("lastIp", "unknown"),
          knownIps = ips,
          userAgent = o.optString("userAgent", ""),
          roleOverride = o.optString("roleOverride", ROLE_DEFAULT),
          sessionEpoch = o.optLong("sessionEpoch", 1L).coerceAtLeast(1L),
          firstSeenMs = o.optLong("firstSeenMs", 0L),
          lastSeenMs = o.optLong("lastSeenMs", 0L),
          lastPath = o.optString("lastPath", "/"),
          requestCount = o.optLong("requestCount", 0L),
          bytesServed = o.optLong("bytesServed", 0L),
          recentTransfers = xfers,
          isLoopback = o.optBoolean("isLoopback", false),
          blocked = o.optBoolean("blocked", false),
          cookieConfirmed = o.optBoolean("cookieConfirmed", false),
        )
      }
      val fArr = root.optJSONArray("forgottenIds")
      if (fArr != null) {
        for (i in 0 until fArr.length()) {
          val fId = sanitizeDeviceId(fArr.optString(i)) ?: continue
          forgottenIds.addLast(fId)
        }
      }
      _devices.value = recordsMap.values.sortedByDescending { it.lastSeenMs }
    }
  }
}
