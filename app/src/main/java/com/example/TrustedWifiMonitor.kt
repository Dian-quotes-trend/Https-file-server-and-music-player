package com.example

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.os.Build

data class TrustedWifiDecision(
  val shouldStart: Boolean = false,
  val shouldStop: Boolean = false,
  val reason: String = "",
)

object TrustedWifiMonitor {
  @Volatile private var registered = false
  @Volatile private var callback: ConnectivityManager.NetworkCallback? = null
  @Volatile private var appContext: Context? = null

  fun normalizeSsid(raw: String?): String? {
    val trimmed = raw?.trim().orEmpty()
    if (trimmed.isEmpty()) return null
    val unquoted =
      if (trimmed.length >= 2 && trimmed.startsWith("\"") && trimmed.endsWith("\"")) {
        trimmed.substring(1, trimmed.length - 1).trim()
      } else {
        trimmed
      }
    if (unquoted.isEmpty()) return null
    if (unquoted.equals("<unknown ssid>", ignoreCase = true)) return null
    if (unquoted.equals("unknown ssid", ignoreCase = true)) return null
    return unquoted
  }

  @Suppress("DEPRECATION")
  fun readCurrentWifiSsid(context: Context): String? {
    val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
    if (cm != null) {
      val active = cm.activeNetwork
      val caps = if (active != null) cm.getNetworkCapabilities(active) else null
      if (caps != null && caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
          val info = caps.transportInfo as? WifiInfo
          val normalized = normalizeSsid(info?.ssid)
          if (normalized != null) return normalized
        }
      }
    }
    return runCatching {
      val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
      normalizeSsid(wm?.connectionInfo?.ssid)
    }.getOrNull()
  }

  fun isWifiConnected(context: Context): Boolean {
    val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
    val active = cm.activeNetwork ?: return false
    val caps = cm.getNetworkCapabilities(active) ?: return false
    return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
  }

  fun evaluateWifiTransition(
    currentSsid: String?,
    isWifiConnected: Boolean,
    trustedSsids: Set<String>,
    autoStartEnabled: Boolean,
    autoStopEnabled: Boolean,
    serverRunning: Boolean,
    stoppedManually: Boolean,
  ): TrustedWifiDecision {
    if (!autoStartEnabled || trustedSsids.isEmpty()) {
      return TrustedWifiDecision()
    }
    val normSsid = normalizeSsid(currentSsid)
    val onTrustedWifi =
      isWifiConnected &&
        normSsid != null &&
        trustedSsids.any { it.equals(normSsid, ignoreCase = true) }

    if (onTrustedWifi) {
      if (!serverRunning && !stoppedManually) {
        return TrustedWifiDecision(
          shouldStart = true,
          reason = "Trusted Wi-Fi '$normSsid' connected",
        )
      }
      return TrustedWifiDecision()
    }

    // Disconnect or switch to untrusted network: stop only if auto-stop is enabled and
    // either Wi-Fi disconnected completely or a known non-trusted SSID is active.
    val confirmedUntrusted = !isWifiConnected || normSsid != null
    if (autoStopEnabled && serverRunning && confirmedUntrusted) {
      val reason =
        if (!isWifiConnected) "Wi-Fi disconnected"
        else "Left trusted Wi-Fi (connected to '$normSsid')"
      return TrustedWifiDecision(shouldStop = true, reason = reason)
    }
    return TrustedWifiDecision()
  }

  fun syncWithPrefs(context: Context) {
    val appCtx = context.applicationContext
    appContext = appCtx
    val prefs = ServerPreferences(appCtx)
    val syncRulesActive = com.example.lanfilebox.TrustedWifiSyncManager.init(appCtx).rules.any { it.enabled }
    if ((prefs.isTrustedWifiAutoEnabled() || syncRulesActive) && prefs.getTrustedWifiSsids().isNotEmpty()) {
      register(appCtx)
      checkNow(appCtx)
    } else {
      unregister()
    }
  }

  fun register(context: Context) {
    if (registered) return
    val appCtx = context.applicationContext
    appContext = appCtx
    val cm = appCtx.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
    val cb = object : ConnectivityManager.NetworkCallback() {
      override fun onAvailable(network: Network) {
        checkNow(appCtx)
      }

      override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
        checkNow(appCtx)
      }

      override fun onLost(network: Network) {
        checkNow(appCtx)
      }
    }
    val request = NetworkRequest.Builder()
      .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
      .build()
    runCatching {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        cm.registerNetworkCallback(request, cb)
      } else {
        cm.registerNetworkCallback(request, cb)
      }
      callback = cb
      registered = true
    }
  }

  fun unregister() {
    if (!registered) return
    val ctx = appContext ?: return
    val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
    val cb = callback
    if (cm != null && cb != null) {
      runCatching { cm.unregisterNetworkCallback(cb) }
    }
    callback = null
    registered = false
  }

  fun checkNow(context: Context) {
    val appCtx = context.applicationContext
    val prefs = ServerPreferences(appCtx)
    val trusted = prefs.getTrustedWifiSsids()
    val autoEnabled = prefs.isTrustedWifiAutoEnabled()
    val autoStop = prefs.isAutoStopOnUntrustedWifiEnabled()
    val currentSsid = readCurrentWifiSsid(appCtx)
    val wifiConnected = isWifiConnected(appCtx)
    val normSsid = normalizeSsid(currentSsid)
    val onTrustedWifi =
      wifiConnected &&
        normSsid != null &&
        trusted.any { it.equals(normSsid, ignoreCase = true) }
    val running = ServerRuntimeBus.state.value.status == ServerStatus.RUNNING
    val decision = evaluateWifiTransition(
      currentSsid = currentSsid,
      isWifiConnected = wifiConnected,
      trustedSsids = trusted,
      autoStartEnabled = autoEnabled,
      autoStopEnabled = autoStop,
      serverRunning = running,
      stoppedManually = prefs.wasStoppedManuallyOnTrustedWifi(),
    )
    if (decision.shouldStart) {
      HttpFileServerService.startService(appCtx)
    } else if (decision.shouldStop) {
      HttpFileServerService.stopService(appCtx)
    }
    com.example.lanfilebox.TrustedWifiSyncManager.onTrustedWifiEvaluated(
      context = appCtx,
      onTrustedWifi = onTrustedWifi,
      ssid = normSsid,
    )
  }
}
