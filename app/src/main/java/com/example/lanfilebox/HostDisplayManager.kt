package com.example.lanfilebox

import android.content.Context
import android.provider.Settings
import kotlin.math.roundToInt
import org.json.JSONArray
import org.json.JSONObject

data class DisplayStatus(
  val writeSettingsGranted: Boolean,
  val brightnessRaw: Int,
  val brightnessPercent: Int,
  val autoBrightness: Boolean,
  val autoRotate: Boolean,
  val screenTimeoutMs: Int,
)

object HostDisplayManager {

  private val ALLOWED_TIMEOUTS_MS = listOf(
    15_000,
    30_000,
    60_000,
    120_000,
    300_000,
    600_000,
    1_800_000,
  )

  @Volatile private var testWriteSettingsOverride: Boolean? = null
  @Volatile private var testState: DisplayStatus? = null

  fun canWriteSettings(context: Context): Boolean {
    testWriteSettingsOverride?.let { return it }
    return runCatching { Settings.System.canWrite(context) }.getOrDefault(false)
  }

  fun getStatus(context: Context): DisplayStatus {
    testState?.let { return it.copy(writeSettingsGranted = canWriteSettings(context)) }
    val resolver = context.contentResolver
    val granted = canWriteSettings(context)
    val raw =
      runCatching { Settings.System.getInt(resolver, Settings.System.SCREEN_BRIGHTNESS) }
        .getOrDefault(128)
        .coerceIn(0, 255)
    val mode =
      runCatching { Settings.System.getInt(resolver, Settings.System.SCREEN_BRIGHTNESS_MODE) }
        .getOrDefault(Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
    val rotate =
      runCatching { Settings.System.getInt(resolver, Settings.System.ACCELEROMETER_ROTATION) }
        .getOrDefault(0)
    val timeout =
      runCatching { Settings.System.getInt(resolver, Settings.System.SCREEN_OFF_TIMEOUT) }
        .getOrDefault(60_000)

    return DisplayStatus(
      writeSettingsGranted = granted,
      brightnessRaw = raw,
      brightnessPercent = ((raw / 255.0) * 100.0).roundToInt().coerceIn(0, 100),
      autoBrightness = mode == Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC,
      autoRotate = rotate == 1,
      screenTimeoutMs = timeout,
    )
  }

  fun getStatusJson(context: Context, ok: Boolean = true, message: String = "", error: String = ""): String {
    val st = getStatus(context)
    val obj = JSONObject()
    obj.put("ok", ok)
    obj.put("writeSettingsGranted", st.writeSettingsGranted)
    obj.put("brightnessRaw", st.brightnessRaw)
    obj.put("brightnessPercent", st.brightnessPercent)
    obj.put("autoBrightness", st.autoBrightness)
    obj.put("autoRotate", st.autoRotate)
    obj.put("screenTimeoutMs", st.screenTimeoutMs)
    val timeouts = JSONArray()
    for (t in ALLOWED_TIMEOUTS_MS) timeouts.put(t)
    obj.put("allowedTimeoutsMs", timeouts)
    if (message.isNotEmpty()) obj.put("message", message)
    if (error.isNotEmpty()) obj.put("error", error)
    return obj.toString()
  }

  fun setBrightness(context: Context, percent: Int?, auto: Boolean?): Pair<Int, String> {
    if (!canWriteSettings(context)) {
      return 403 to getStatusJson(
        context,
        ok = false,
        error = "Modify System Settings permission is not granted on the host device.",
      )
    }
    val cur = getStatus(context)
    val targetAuto = auto ?: cur.autoBrightness
    val targetPercent = (percent ?: cur.brightnessPercent).coerceIn(0, 100)
    val targetRaw = ((targetPercent / 100.0) * 255.0).roundToInt().coerceIn(0, 255)

    val overrideState = testState
    if (overrideState != null) {
      testState = overrideState.copy(
        autoBrightness = targetAuto,
        brightnessPercent = targetPercent,
        brightnessRaw = targetRaw,
      )
      return 200 to getStatusJson(context, ok = true, message = "Display brightness updated.")
    }

    return runCatching {
      val resolver = context.contentResolver
      Settings.System.putInt(
        resolver,
        Settings.System.SCREEN_BRIGHTNESS_MODE,
        if (targetAuto) {
          Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC
        } else {
          Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
        },
      )
      if (!targetAuto || percent != null) {
        Settings.System.putInt(resolver, Settings.System.SCREEN_BRIGHTNESS, targetRaw)
      }
      200 to getStatusJson(context, ok = true, message = "Display brightness updated.")
    }.getOrElse { ex ->
      500 to getStatusJson(context, ok = false, error = ex.message ?: "Failed to update brightness.")
    }
  }

  fun setAutoRotate(context: Context, enabled: Boolean): Pair<Int, String> {
    if (!canWriteSettings(context)) {
      return 403 to getStatusJson(
        context,
        ok = false,
        error = "Modify System Settings permission is not granted on the host device.",
      )
    }
    val overrideState = testState
    if (overrideState != null) {
      testState = overrideState.copy(autoRotate = enabled)
      return 200 to getStatusJson(context, ok = true, message = "Auto-rotate updated.")
    }

    return runCatching {
      Settings.System.putInt(
        context.contentResolver,
        Settings.System.ACCELEROMETER_ROTATION,
        if (enabled) 1 else 0,
      )
      200 to getStatusJson(context, ok = true, message = "Auto-rotate updated.")
    }.getOrElse { ex ->
      500 to getStatusJson(context, ok = false, error = ex.message ?: "Failed to update auto-rotate.")
    }
  }

  fun setScreenTimeout(context: Context, timeoutMs: Int): Pair<Int, String> {
    if (!canWriteSettings(context)) {
      return 403 to getStatusJson(
        context,
        ok = false,
        error = "Modify System Settings permission is not granted on the host device.",
      )
    }
    if (!ALLOWED_TIMEOUTS_MS.contains(timeoutMs)) {
      return 400 to getStatusJson(
        context,
        ok = false,
        error = "Unsupported screen timeout value.",
      )
    }
    val overrideState = testState
    if (overrideState != null) {
      testState = overrideState.copy(screenTimeoutMs = timeoutMs)
      return 200 to getStatusJson(context, ok = true, message = "Screen timeout updated.")
    }

    return runCatching {
      Settings.System.putInt(
        context.contentResolver,
        Settings.System.SCREEN_OFF_TIMEOUT,
        timeoutMs,
      )
      200 to getStatusJson(context, ok = true, message = "Screen timeout updated.")
    }.getOrElse { ex ->
      500 to getStatusJson(context, ok = false, error = ex.message ?: "Failed to update screen timeout.")
    }
  }

  fun setTestDisplayState(state: DisplayStatus) {
    testWriteSettingsOverride = state.writeSettingsGranted
    testState = state
  }

  fun resetForTest() {
    testWriteSettingsOverride = null
    testState = null
  }
}
