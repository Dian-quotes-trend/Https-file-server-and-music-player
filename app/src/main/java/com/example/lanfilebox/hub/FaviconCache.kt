package com.example.lanfilebox.hub

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.LruCache
import androidx.compose.ui.graphics.Color
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Lightweight zero-dependency site favicon fetcher and LRU cache.
 * Falls back cleanly to a deterministic colored monogram when offline or unavailable.
 */
object FaviconCache {
  private const val MAX_CACHE_ENTRIES = 64
  private const val MAX_ICON_BYTES = 128 * 1024

  private val cache = LruCache<String, Bitmap>(MAX_CACHE_ENTRIES)
  private val failedHosts = ConcurrentHashMap.newKeySet<String>()

  private val FALLBACK_COLORS =
    listOf(
      Color(0xFF3B82F6),
      Color(0xFF10B981),
      Color(0xFFF59E0B),
      Color(0xFFEF4444),
      Color(0xFF8B5CF6),
      Color(0xFF06B6D4),
      Color(0xFFEC4899),
      Color(0xFF6366F1),
    )

  fun hostFromUrl(url: String?): String {
    val raw = url?.trim().orEmpty()
    if (raw.isEmpty()) return ""
    return runCatching {
      Uri.parse(raw).host?.lowercase(Locale.US)?.removePrefix("www.").orEmpty()
    }.getOrDefault("")
  }

  fun monogramForUrl(url: String?): String {
    val host = hostFromUrl(url)
    return host.firstOrNull()?.uppercaseChar()?.toString() ?: "W"
  }

  fun colorForUrl(url: String?): Color {
    val host = hostFromUrl(url)
    if (host.isEmpty()) return FALLBACK_COLORS.first()
    val idx = (host.hashCode() and 0x7FFFFFFF) % FALLBACK_COLORS.size
    return FALLBACK_COLORS[idx]
  }

  fun getCached(url: String?): Bitmap? {
    val host = hostFromUrl(url)
    if (host.isEmpty()) return null
    return cache.get(host)
  }

  suspend fun loadFavicon(url: String?): Bitmap? {
    val host = hostFromUrl(url)
    if (host.isEmpty() || host == "localhost" || host == "127.0.0.1") return null
    cache.get(host)?.let { return it }
    if (host in failedHosts) return null

    return withContext(Dispatchers.IO) {
      val candidates =
        listOf(
          "https://$host/favicon.ico",
          "https://www.google.com/s2/favicons?sz=64&domain=$host",
        )
      for (candidate in candidates) {
        val bmp = downloadBitmap(candidate)
        if (bmp != null) {
          cache.put(host, bmp)
          return@withContext bmp
        }
      }
      failedHosts.add(host)
      null
    }
  }

  private fun downloadBitmap(iconUrl: String): Bitmap? {
    var conn: HttpURLConnection? = null
    return runCatching {
      conn =
        (URL(iconUrl).openConnection() as HttpURLConnection).apply {
          connectTimeout = 3500
          readTimeout = 3500
          instanceFollowRedirects = true
          setRequestProperty("User-Agent", "Mozilla/5.0")
        }
      if (conn!!.responseCode !in 200..299) return null
      val out = ByteArrayOutputStream()
      conn!!.inputStream.use { input ->
        val buf = ByteArray(4096)
        while (out.size() < MAX_ICON_BYTES) {
          val n = input.read(buf)
          if (n == -1) break
          out.write(buf, 0, n)
        }
      }
      val bytes = out.toByteArray()
      if (bytes.isEmpty()) return null
      BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
    }.getOrNull().also {
      runCatching { conn?.disconnect() }
    }
  }
}
