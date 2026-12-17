package com.example

import android.content.Context
import android.net.ConnectivityManager
import android.net.LinkProperties
import java.net.Inet4Address
import java.net.NetworkInterface

object NetworkUtils {

  fun getLocalIpv4Addresses(context: Context): List<String> {
    val prioritized = LinkedHashSet<String>()
    val secondary = LinkedHashSet<String>()

    // 1. Check active network LinkProperties if available
    try {
      val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
      val activeNet = cm?.activeNetwork
      val linkProps: LinkProperties? = if (activeNet != null) cm.getLinkProperties(activeNet) else null
      linkProps?.linkAddresses?.forEach { linkAddr ->
        val addr = linkAddr.address
        if (addr is Inet4Address && !addr.isLoopbackAddress && !addr.isLinkLocalAddress) {
          addr.hostAddress?.let { prioritized.add(it) }
        }
      }
    } catch (_: Exception) {}

    // 2. Enumerate network interfaces (covers Wi-Fi hotspot & direct interfaces)
    try {
      val interfaces = NetworkInterface.getNetworkInterfaces()
      if (interfaces != null) {
        for (iface in interfaces) {
          if (!iface.isUp || iface.isLoopback) continue
          val name = iface.name.lowercase()
          val isWifiOrLan =
            name.startsWith("wlan") ||
              name.startsWith("ap") ||
              name.startsWith("eth") ||
              name.startsWith("en")
          for (addr in iface.inetAddresses) {
            if (addr is Inet4Address && !addr.isLoopbackAddress && !addr.isLinkLocalAddress) {
              val ip = addr.hostAddress ?: continue
              if (isWifiOrLan) {
                prioritized.add(ip)
              } else {
                secondary.add(ip)
              }
            }
          }
        }
      }
    } catch (_: Exception) {}

    val combined = ArrayList<String>(prioritized.size + secondary.size)
    combined.addAll(prioritized)
    for (ip in secondary) {
      if (!combined.contains(ip)) combined.add(ip)
    }
    return combined
  }

  fun getPrimaryIpv4(context: Context): String {
    return getLocalIpv4Addresses(context).firstOrNull() ?: "127.0.0.1"
  }
}
