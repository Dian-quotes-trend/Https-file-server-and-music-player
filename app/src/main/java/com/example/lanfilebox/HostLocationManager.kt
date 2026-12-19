package com.example.lanfilebox

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import androidx.core.content.ContextCompat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import org.json.JSONObject

data class HostLocationFix(
  val latitude: Double,
  val longitude: Double,
  val accuracyMeters: Float,
  val provider: String,
  val timestampMs: Long,
  val timeLabel: String,
  val mapsUrl: String,
)

object HostLocationManager {

  @Volatile private var testPermissionOverride: Boolean? = null
  @Volatile private var testEnabledOverride: Boolean? = null
  @Volatile private var testLocation: HostLocationFix? = null

  fun hasLocationPermission(context: Context): Boolean {
    testPermissionOverride?.let { return it }
    val fine =
      ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED
    val coarse =
      ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED
    return fine || coarse
  }

  fun isLocationEnabled(context: Context): Boolean {
    testEnabledOverride?.let { return it }
    return runCatching {
      val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
      lm.isProviderEnabled(LocationManager.GPS_PROVIDER) ||
        lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
    }.getOrDefault(false)
  }

  @SuppressLint("MissingPermission")
  fun getLocationJson(context: Context, refreshFresh: Boolean = false): Pair<Int, String> {
    val permGranted = hasLocationPermission(context)
    val enabled = isLocationEnabled(context)

    if (!permGranted) {
      return 403 to buildResponse(
        ok = false,
        permissionGranted = false,
        locationEnabled = enabled,
        fix = null,
        error = "Location permission is not granted on the host device.",
      )
    }

    val overrideFix = testLocation
    if (overrideFix != null) {
      return 200 to buildResponse(
        ok = true,
        permissionGranted = true,
        locationEnabled = enabled,
        fix = overrideFix,
        error = "",
      )
    }

    val lm = runCatching {
      context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    }.getOrNull() ?: return 500 to buildResponse(
      ok = false,
      permissionGranted = true,
      locationEnabled = false,
      fix = null,
      error = "Location service unavailable on host.",
    )

    var bestLocation: Location? = null
    if (refreshFresh && enabled) {
      bestLocation = requestQuickSingleFix(lm)
    }
    if (bestLocation == null) {
      bestLocation = getFreshestLastKnown(lm)
    }

    if (bestLocation == null) {
      val msg =
        if (!enabled) "Location services are turned off on the host device."
        else "No GPS or network location fix available yet."
      return 200 to buildResponse(
        ok = false,
        permissionGranted = true,
        locationEnabled = enabled,
        fix = null,
        error = msg,
      )
    }

    val lat = bestLocation.latitude
    val lon = bestLocation.longitude
    val ts = bestLocation.time.takeIf { it > 0L } ?: System.currentTimeMillis()
    val fix =
      HostLocationFix(
        latitude = lat,
        longitude = lon,
        accuracyMeters = bestLocation.accuracy,
        provider = bestLocation.provider.orEmpty().ifBlank { "unknown" },
        timestampMs = ts,
        timeLabel = SimpleDateFormat("MMM dd, HH:mm:ss", Locale.US).format(Date(ts)),
        mapsUrl = String.format(Locale.US, "https://maps.google.com/?q=%.6f,%.6f", lat, lon),
      )

    return 200 to buildResponse(
      ok = true,
      permissionGranted = true,
      locationEnabled = enabled,
      fix = fix,
      error = "",
    )
  }

  @SuppressLint("MissingPermission")
  private fun getFreshestLastKnown(lm: LocationManager): Location? {
    val providers = listOf(
      LocationManager.GPS_PROVIDER,
      LocationManager.NETWORK_PROVIDER,
      LocationManager.PASSIVE_PROVIDER,
    )
    var best: Location? = null
    for (p in providers) {
      val loc = runCatching { lm.getLastKnownLocation(p) }.getOrNull() ?: continue
      if (best == null || loc.time > best.time) {
        best = loc
      }
    }
    return best
  }

  @SuppressLint("MissingPermission")
  @Suppress("DEPRECATION")
  private fun requestQuickSingleFix(lm: LocationManager): Location? {
    val provider =
      when {
        runCatching { lm.isProviderEnabled(LocationManager.GPS_PROVIDER) }.getOrDefault(false) ->
          LocationManager.GPS_PROVIDER
        runCatching { lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) }.getOrDefault(false) ->
          LocationManager.NETWORK_PROVIDER
        else -> return null
      }

    val result = AtomicReference<Location?>(null)
    val latch = CountDownLatch(1)
    val thread = HandlerThread("LanFileBoxLoc").apply { start() }
    val handler = Handler(thread.looper)

    val listener =
      object : LocationListener {
        override fun onLocationChanged(location: Location) {
          result.set(location)
          latch.countDown()
        }

        @Deprecated("Deprecated in Java")
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}

        override fun onProviderEnabled(provider: String) {}

        override fun onProviderDisabled(provider: String) {}
      }

    return try {
      runCatching {
        lm.requestSingleUpdate(provider, listener, thread.looper)
      }.onFailure {
        latch.countDown()
      }
      latch.await(4000L, TimeUnit.MILLISECONDS)
      runCatching { lm.removeUpdates(listener) }
      result.get()
    } finally {
      handler.removeCallbacksAndMessages(null)
      thread.quitSafely()
    }
  }

  private fun buildResponse(
    ok: Boolean,
    permissionGranted: Boolean,
    locationEnabled: Boolean,
    fix: HostLocationFix?,
    error: String,
  ): String {
    val obj = JSONObject()
    obj.put("ok", ok)
    obj.put("permissionGranted", permissionGranted)
    obj.put("locationEnabled", locationEnabled)
    obj.put("error", error)
    if (fix != null) {
      obj.put("latitude", fix.latitude)
      obj.put("longitude", fix.longitude)
      obj.put("accuracyMeters", fix.accuracyMeters.toDouble())
      obj.put("provider", fix.provider)
      obj.put("timestampMs", fix.timestampMs)
      obj.put("timeLabel", fix.timeLabel)
      obj.put("mapsUrl", fix.mapsUrl)
      obj.put(
        "coordsText",
        String.format(Locale.US, "%.6f, %.6f", fix.latitude, fix.longitude),
      )
    }
    return obj.toString()
  }

  fun setTestLocation(
    fix: HostLocationFix?,
    permissionGranted: Boolean = true,
    locationEnabled: Boolean = true,
  ) {
    testLocation = fix
    testPermissionOverride = permissionGranted
    testEnabledOverride = locationEnabled
  }

  fun resetForTest() {
    testLocation = null
    testPermissionOverride = null
    testEnabledOverride = null
  }
}
