package com.example.lanfilebox

import android.content.Context
import com.example.ServerRuntimeBus
import java.net.InetAddress
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray

/**
 * Manages persisted and live-enforced LAN client IP blocks.
 * Lookups in FileServerEngine use a volatile in-memory snapshot for zero per-packet disk I/O.
 */
object IpBlocklistManager {
  private const val PREFS_NAME = "lan_filebox_ip_blocklist"
  private const val KEY_BLOCKED_IPS = "blocked_ips"

  private val lock = Any()
  @Volatile private var initialized = false
  @Volatile private var cachedBlocked: Set<String> = emptySet()

  private val _blockedIps = MutableStateFlow<Set<String>>(emptySet())
  val blockedIps: StateFlow<Set<String>> = _blockedIps.asStateFlow()

  fun init(context: Context): Set<String> {
    synchronized(lock) {
      if (initialized) return cachedBlocked
      val loaded = readFromPrefs(context.applicationContext)
      cachedBlocked = loaded
      _blockedIps.value = loaded
      initialized = true
      return loaded
    }
  }

  fun normalizeIp(rawIp: String?): String? {
    val trimmed = rawIp?.trim().orEmpty()
    if (trimmed.isEmpty()) return null
    val normalized = ServerRuntimeBus.normalizeClientIp(trimmed)
    if (normalized.isBlank() || normalized == "unknown") return null
    val unbracketed = normalized.removePrefix("[").removeSuffix("]")
    val valid =
      runCatching {
        // Basic IPv4 / IPv6 sanity check without network DNS resolution
        if (unbracketed.any { it.isWhitespace() || it == '/' || it == '\\' }) return@runCatching false
        val ipv4 = Regex("^\\d{1,3}(\\.\\d{1,3}){3}$")
        if (ipv4.matches(unbracketed)) {
          return@runCatching unbracketed.split('.').all { seg ->
            val n = seg.toIntOrNull() ?: return@all false
            n in 0..255
          }
        }
        unbracketed.contains(':') &&
          unbracketed.all { ch -> ch in '0'..'9' || ch in 'a'..'f' || ch in 'A'..'F' || ch == ':' || ch == '.' } &&
          runCatching { InetAddress.getByName(unbracketed) }.isSuccess
      }.getOrDefault(false)
    return if (valid) unbracketed.lowercase() else null
  }

  fun isProtectedLoopback(rawIp: String?): Boolean {
    val clean = rawIp?.trim()?.removePrefix("[")?.removeSuffix("]")?.lowercase().orEmpty()
    if (clean.isEmpty()) return false
    if (ServerRuntimeBus.isLoopbackIp(clean)) return true
    val norm = normalizeIp(clean) ?: return false
    return ServerRuntimeBus.isLoopbackIp(norm) || norm == "0.0.0.0" || norm == "::"
  }

  fun isBlocked(context: Context, rawIp: String?): Boolean {
    if (!initialized) init(context)
    val norm = normalizeIp(rawIp) ?: return false
    if (isProtectedLoopback(norm)) return false
    return norm in cachedBlocked
  }

  fun getBlockedIps(context: Context): Set<String> {
    if (!initialized) return init(context)
    return cachedBlocked
  }

  fun blockIp(context: Context, rawIp: String?): Pair<Boolean, String> {
    if (!initialized) init(context)
    if (isProtectedLoopback(rawIp)) {
      return false to "Loopback address cannot be blocked."
    }
    val norm = normalizeIp(rawIp)
      ?: return false to "Enter a valid IPv4 or IPv6 address."
    synchronized(lock) {
      val next = (cachedBlocked + norm).toSortedSet()
      persist(context.applicationContext, next)
      cachedBlocked = next
      _blockedIps.value = next
    }
    return true to "Blocked LAN client $norm."
  }

  fun unblockIp(context: Context, rawIp: String?): Pair<Boolean, String> {
    if (!initialized) init(context)
    val norm = normalizeIp(rawIp)
      ?: return false to "Invalid IP address."
    var removed = false
    synchronized(lock) {
      if (norm in cachedBlocked) {
        val next = (cachedBlocked - norm).toSortedSet()
        persist(context.applicationContext, next)
        cachedBlocked = next
        _blockedIps.value = next
        removed = true
      }
    }
    return if (removed) true to "Unblocked $norm." else false to "$norm is not currently blocked."
  }

  fun clearAll(context: Context) {
    synchronized(lock) {
      persist(context.applicationContext, emptySet())
      cachedBlocked = emptySet()
      _blockedIps.value = emptySet()
      initialized = true
    }
  }

  internal fun resetForTest(context: Context) {
    synchronized(lock) {
      context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        .edit()
        .clear()
        .commit()
      cachedBlocked = emptySet()
      _blockedIps.value = emptySet()
      initialized = false
    }
  }

  private fun readFromPrefs(appContext: Context): Set<String> {
    val raw =
      appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        .getString(KEY_BLOCKED_IPS, null) ?: return emptySet()
    return runCatching {
      val arr = JSONArray(raw)
      buildSet {
        for (i in 0 until arr.length()) {
          val norm = normalizeIp(arr.optString(i))
          if (norm != null && !isProtectedLoopback(norm)) {
            add(norm)
          }
        }
      }.toSortedSet()
    }.getOrDefault(emptySet())
  }

  private fun persist(appContext: Context, ips: Set<String>) {
    val arr = JSONArray()
    ips.sorted().forEach { arr.put(it) }
    appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .edit()
      .putString(KEY_BLOCKED_IPS, arr.toString())
      .apply()
  }
}
