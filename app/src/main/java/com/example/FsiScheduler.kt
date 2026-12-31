package com.example

import android.app.AlarmManager
import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import androidx.core.app.NotificationCompat

/**
 * Manages the recurring full-screen intent (FSI) Server Hub reminder schedule,
 * Android 14+ permission checks/settings redirects, and high-priority notifications.
 *
 * Uses single-shot AlarmManager.setExactAndAllowWhileIdle() (falling back to
 * setAndAllowWhileIdle() when exact alarm permission is denied) rather than
 * AlarmManager.setRepeating().
 */
object FsiScheduler {
  private const val TAG = "FsiScheduler"
  private const val PREFS_NAME = "lan_filebox_prefs"
  private const val KEY_INTERVAL_MINUTES = "fsi_interval_minutes"
  private const val KEY_LAST_ACTIVE_INTERVAL_MINUTES = "fsi_last_active_interval_minutes"
  private const val KEY_SNOOZE_ENABLED = "fsi_snooze_enabled"
  private const val KEY_NEXT_TRIGGER_MS = "fsi_next_trigger_ms"
  private const val KEY_SNOOZED_UNTIL_MS = "fsi_snoozed_until_ms"

  const val CHANNEL_ID = "lan_filebox_fsi_hub_channel"
  const val NOTIFICATION_ID = 4090

  private const val REQ_CODE_ALARM = 4091
  private const val REQ_CODE_OPEN_HUB = 4092
  private const val REQ_CODE_DISMISS = 4093
  private const val REQ_CODE_SNOOZE = 4094
  private const val DUPLICATE_LAUNCH_WINDOW_MS = 4_000L

  const val ACTION_FSI_ALARM = "com.example.action.FSI_HUB_ALARM"
  const val ACTION_FSI_DISMISS = "com.example.action.FSI_HUB_DISMISS"
  const val ACTION_FSI_SNOOZE = "com.example.action.FSI_HUB_SNOOZE"

  const val EXTRA_FROM_FSI = "extra_from_fsi"
  const val EXTRA_SKIP_HUB = "extra_skip_hub"
  const val EXTRA_OPEN_TAB = "extra_open_tab"
  const val EXTRA_STARTED_FROM_HUB = "extra_started_from_hub"

  const val TAB_OVERVIEW = "overview"
  const val TAB_CONTROLS_AUDIO = "controls_audio"
  const val TAB_WHATSAPP = "whatsapp"
  const val TAB_SETTINGS_SERVER = "settings_server"
  const val TAB_SETTINGS_SECURITY = "settings_security"

  const val INTERVAL_OFF = 0
  const val DEFAULT_INTERVAL_MINUTES = 30
  val VALID_INTERVALS_MINUTES = listOf(2, 5, 10, 20, 30, 60, INTERVAL_OFF)

  private const val KEY_QUIET_HOURS_ENABLED = "fsi_quiet_hours_enabled"
  private const val KEY_QUIET_START_HOUR = "fsi_quiet_start_hour"
  private const val KEY_QUIET_START_MIN = "fsi_quiet_start_min"
  private const val KEY_QUIET_END_HOUR = "fsi_quiet_end_hour"
  private const val KEY_QUIET_END_MIN = "fsi_quiet_end_min"
  private const val KEY_BATTERY_PAUSE_ENABLED = "fsi_battery_pause_enabled"
  private const val KEY_BATTERY_PAUSE_THRESHOLD = "fsi_battery_pause_threshold"

  const val DEFAULT_QUIET_START_HOUR = 22
  const val DEFAULT_QUIET_START_MIN = 0
  const val DEFAULT_QUIET_END_HOUR = 7
  const val DEFAULT_QUIET_END_MIN = 0
  const val DEFAULT_BATTERY_PAUSE_THRESHOLD = 15
  val VALID_BATTERY_PAUSE_THRESHOLDS = listOf(10, 15, 20, 25)

  enum class PauseReason {
    NONE,
    OFF,
    QUIET_HOURS,
    LOW_BATTERY,
  }

  data class FsiRules(
    val intervalMinutes: Int = DEFAULT_INTERVAL_MINUTES,
    val snoozeEnabled: Boolean = true,
    val quietHoursEnabled: Boolean = false,
    val quietStartHour: Int = DEFAULT_QUIET_START_HOUR,
    val quietStartMinute: Int = DEFAULT_QUIET_START_MIN,
    val quietEndHour: Int = DEFAULT_QUIET_END_HOUR,
    val quietEndMinute: Int = DEFAULT_QUIET_END_MIN,
    val batteryPauseEnabled: Boolean = true,
    val batteryPauseThresholdPercent: Int = DEFAULT_BATTERY_PAUSE_THRESHOLD,
  )

  @Volatile var isHubVisible: Boolean = false
  @Volatile private var lastHubTriggerElapsedMs: Long = 0L

  private fun prefs(context: Context) =
    context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

  fun getIntervalMinutes(context: Context): Int {
    val saved = prefs(context).getInt(KEY_INTERVAL_MINUTES, DEFAULT_INTERVAL_MINUTES)
    return if (saved in VALID_INTERVALS_MINUTES) saved else DEFAULT_INTERVAL_MINUTES
  }

  fun getRules(context: Context): FsiRules {
    val p = prefs(context)
    val savedThreshold = p.getInt(KEY_BATTERY_PAUSE_THRESHOLD, DEFAULT_BATTERY_PAUSE_THRESHOLD)
    val threshold =
      if (savedThreshold in VALID_BATTERY_PAUSE_THRESHOLDS) savedThreshold
      else DEFAULT_BATTERY_PAUSE_THRESHOLD
    return FsiRules(
      intervalMinutes = getIntervalMinutes(context),
      snoozeEnabled = isSnoozeEnabled(context),
      quietHoursEnabled = p.getBoolean(KEY_QUIET_HOURS_ENABLED, false),
      quietStartHour = p.getInt(KEY_QUIET_START_HOUR, DEFAULT_QUIET_START_HOUR).coerceIn(0, 23),
      quietStartMinute = p.getInt(KEY_QUIET_START_MIN, DEFAULT_QUIET_START_MIN).coerceIn(0, 59),
      quietEndHour = p.getInt(KEY_QUIET_END_HOUR, DEFAULT_QUIET_END_HOUR).coerceIn(0, 23),
      quietEndMinute = p.getInt(KEY_QUIET_END_MIN, DEFAULT_QUIET_END_MIN).coerceIn(0, 59),
      batteryPauseEnabled = p.getBoolean(KEY_BATTERY_PAUSE_ENABLED, true),
      batteryPauseThresholdPercent = threshold,
    )
  }

  fun isAlarmEnabled(context: Context): Boolean = getIntervalMinutes(context) > INTERVAL_OFF

  fun setAlarmEnabled(context: Context, enabled: Boolean): Long {
    return if (!enabled) {
      setIntervalMinutes(context, INTERVAL_OFF)
    } else {
      val saved = prefs(context).getInt(KEY_LAST_ACTIVE_INTERVAL_MINUTES, DEFAULT_INTERVAL_MINUTES)
      val restore = if (saved > INTERVAL_OFF && saved in VALID_INTERVALS_MINUTES) saved else DEFAULT_INTERVAL_MINUTES
      setIntervalMinutes(context, restore)
    }
  }

  fun isSnoozeEnabled(context: Context): Boolean =
    prefs(context).getBoolean(KEY_SNOOZE_ENABLED, true)

  fun setSnoozeEnabled(context: Context, enabled: Boolean) {
    prefs(context).edit().putBoolean(KEY_SNOOZE_ENABLED, enabled).apply()
    if (!enabled) {
      clearSnooze(context)
    }
  }

  /**
   * Turns off both scheduled alarm reminders and snooze so the Hub is launched
   * strictly on-demand via outgoing calls, dialer code, floating bar, or shortcuts.
   */
  fun disableAlarmAndSnooze(context: Context) {
    setAlarmEnabled(context, false)
    setSnoozeEnabled(context, false)
    cancelAll(context)
  }

  fun setQuietHours(
    context: Context,
    enabled: Boolean,
    startHour: Int,
    startMinute: Int,
    endHour: Int,
    endMinute: Int,
  ) {
    prefs(context)
      .edit()
      .putBoolean(KEY_QUIET_HOURS_ENABLED, enabled)
      .putInt(KEY_QUIET_START_HOUR, startHour.coerceIn(0, 23))
      .putInt(KEY_QUIET_START_MIN, startMinute.coerceIn(0, 59))
      .putInt(KEY_QUIET_END_HOUR, endHour.coerceIn(0, 23))
      .putInt(KEY_QUIET_END_MIN, endMinute.coerceIn(0, 59))
      .apply()
  }

  fun setBatteryPause(context: Context, enabled: Boolean, thresholdPercent: Int) {
    val normalized =
      if (thresholdPercent in VALID_BATTERY_PAUSE_THRESHOLDS) thresholdPercent
      else DEFAULT_BATTERY_PAUSE_THRESHOLD
    prefs(context)
      .edit()
      .putBoolean(KEY_BATTERY_PAUSE_ENABLED, enabled)
      .putInt(KEY_BATTERY_PAUSE_THRESHOLD, normalized)
      .apply()
  }

  /**
   * Returns true if the supplied clock time falls within [start, end), supporting overnight
   * ranges such as 22:00 -> 07:00 as well as same-day windows such as 13:00 -> 15:00.
   */
  fun isWithinQuietHours(
    hourOfDay: Int,
    minuteOfHour: Int,
    startHour: Int,
    startMinute: Int,
    endHour: Int,
    endMinute: Int,
  ): Boolean {
    val nowMin = hourOfDay.coerceIn(0, 23) * 60 + minuteOfHour.coerceIn(0, 59)
    val startMin = startHour.coerceIn(0, 23) * 60 + startMinute.coerceIn(0, 59)
    val endMin = endHour.coerceIn(0, 23) * 60 + endMinute.coerceIn(0, 59)
    if (startMin == endMin) return false
    return if (startMin < endMin) {
      nowMin in startMin until endMin
    } else {
      nowMin >= startMin || nowMin < endMin
    }
  }

  fun evaluatePauseReason(
    rules: FsiRules,
    hourOfDay: Int,
    minuteOfHour: Int,
    batteryPercent: Int,
    isCharging: Boolean,
  ): PauseReason {
    if (rules.intervalMinutes <= INTERVAL_OFF) return PauseReason.OFF
    if (
      rules.quietHoursEnabled &&
        isWithinQuietHours(
          hourOfDay = hourOfDay,
          minuteOfHour = minuteOfHour,
          startHour = rules.quietStartHour,
          startMinute = rules.quietStartMinute,
          endHour = rules.quietEndHour,
          endMinute = rules.quietEndMinute,
        )
    ) {
      return PauseReason.QUIET_HOURS
    }
    if (
      rules.batteryPauseEnabled &&
        !isCharging &&
        batteryPercent in 0..rules.batteryPauseThresholdPercent
    ) {
      return PauseReason.LOW_BATTERY
    }
    return PauseReason.NONE
  }

  fun getCurrentPauseReason(context: Context): PauseReason {
    val rules = getRules(context)
    val cal = java.util.Calendar.getInstance()
    val stats = DeviceStatsProvider(context).getStats()
    return evaluatePauseReason(
      rules = rules,
      hourOfDay = cal.get(java.util.Calendar.HOUR_OF_DAY),
      minuteOfHour = cal.get(java.util.Calendar.MINUTE),
      batteryPercent = stats.batteryPercent,
      isCharging = stats.isCharging,
    )
  }

  fun formatClockTime(hour: Int, minute: Int): String {
    return String.format(java.util.Locale.US, "%02d:%02d", hour.coerceIn(0, 23), minute.coerceIn(0, 59))
  }

  /**
   * Persists the reminder interval (2, 5, 10, 20, 30, 60, or 0 for Off) and immediately
   * reschedules or cancels the pending alarm.
   *
   * Returns the next scheduled epoch time in millis, or 0L if turned off.
   */
  fun setIntervalMinutes(context: Context, minutes: Int): Long {
    val normalized = if (minutes in VALID_INTERVALS_MINUTES) minutes else DEFAULT_INTERVAL_MINUTES
    val editor = prefs(context).edit().putInt(KEY_INTERVAL_MINUTES, normalized)
    if (normalized > INTERVAL_OFF) {
      editor.putInt(KEY_LAST_ACTIVE_INTERVAL_MINUTES, normalized)
    }
    editor.apply()
    return if (normalized == INTERVAL_OFF) {
      cancelAlarmOnly(context)
      dismissCurrent(context)
      0L
    } else {
      scheduleNext(context, intervalMinutesOverride = normalized)
    }
  }

  fun getNextTriggerTimeMs(context: Context): Long {
    return prefs(context).getLong(KEY_NEXT_TRIGGER_MS, 0L)
  }

  fun formatIntervalLabel(minutes: Int): String {
    return if (minutes <= INTERVAL_OFF) "Off" else "${minutes}m"
  }

  fun canUseFullScreenIntent(context: Context): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
      val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
      nm?.canUseFullScreenIntent() ?: true
    } else {
      true
    }
  }

  fun canScheduleExactAlarms(context: Context): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
      am?.canScheduleExactAlarms() ?: true
    } else {
      true
    }
  }

  fun canDrawOverlays(context: Context): Boolean =
    runCatching { Settings.canDrawOverlays(context) }.getOrDefault(false)

  fun openOverlaySettings(context: Context) {
    val intent =
      Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION).apply {
        data = Uri.parse("package:${context.packageName}")
      }
    launchSettingsIntent(context, intent)
  }

  fun openFullScreenIntentSettings(context: Context) {
    val intent =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
        Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT).apply {
          data = Uri.parse("package:${context.packageName}")
        }
      } else {
        appDetailsIntent(context)
      }
    launchSettingsIntent(context, intent)
  }

  fun openExactAlarmSettings(context: Context) {
    val intent =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
          data = Uri.parse("package:${context.packageName}")
        }
      } else {
        appDetailsIntent(context)
      }
    launchSettingsIntent(context, intent)
  }

  private fun appDetailsIntent(context: Context): Intent {
    return Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
      data = Uri.parse("package:${context.packageName}")
    }
  }

  private fun launchSettingsIntent(context: Context, intent: Intent) {
    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(intent) }.onFailure {
      runCatching {
        context.startActivity(appDetailsIntent(context).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
      }
    }
  }

  /**
   * Schedules the next single-shot alarm manually using setExactAndAllowWhileIdle()
   * when permitted, or falls back to setAndAllowWhileIdle() otherwise.
   */
  fun scheduleNext(
    context: Context,
    intervalMinutesOverride: Int? = null,
    nowMs: Long = System.currentTimeMillis(),
  ): Long {
    val appCtx = context.applicationContext
    val interval =
      (intervalMinutesOverride ?: getIntervalMinutes(appCtx)).let {
        if (it in VALID_INTERVALS_MINUTES) it else DEFAULT_INTERVAL_MINUTES
      }
    if (interval <= INTERVAL_OFF) {
      cancelAlarmOnly(appCtx)
      return 0L
    }

    val am = appCtx.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return 0L
    val pending = buildAlarmPendingIntent(appCtx)
    am.cancel(pending)

    val triggerAtMs = nowMs + interval * 60_000L
    val scheduledExact =
      if (canScheduleExactAlarms(appCtx)) {
        try {
          am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pending)
          true
        } catch (se: SecurityException) {
          Log.w(TAG, "Exact alarm denied at runtime; falling back to inexact idle alarm", se)
          false
        }
      } else {
        false
      }

    if (!scheduledExact) {
      try {
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pending)
      } catch (e: Exception) {
        Log.e(TAG, "Failed to schedule fallback FSI alarm", e)
        return 0L
      }
    }

    prefs(appCtx).edit().putLong(KEY_NEXT_TRIGGER_MS, triggerAtMs).apply()
    return triggerAtMs
  }

  /**
   * Cancels only the active FSI notification while keeping the recurring schedule intact.
   */
  fun dismissCurrent(context: Context) {
    val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
    nm?.cancel(NOTIFICATION_ID)
  }

  fun getSnoozedUntilMs(context: Context): Long {
    return prefs(context).getLong(KEY_SNOOZED_UNTIL_MS, 0L)
  }

  fun isSnoozed(context: Context, nowMs: Long = System.currentTimeMillis()): Boolean {
    if (!isSnoozeEnabled(context)) return false
    return getSnoozedUntilMs(context) > nowMs
  }

  fun snoozeForMinutes(
    context: Context,
    minutes: Int,
    nowMs: Long = System.currentTimeMillis(),
  ): Long {
    dismissCurrent(context)
    if (!isSnoozeEnabled(context)) {
      clearSnooze(context)
      return 0L
    }
    val safeMin = minutes.coerceAtLeast(1)
    val untilMs = nowMs + safeMin * 60_000L
    prefs(context).edit().putLong(KEY_SNOOZED_UNTIL_MS, untilMs).apply()
    return untilMs
  }

  fun clearSnooze(context: Context) {
    prefs(context).edit().putLong(KEY_SNOOZED_UNTIL_MS, 0L).apply()
  }

  /**
   * Dismisses the active notification and reschedules the next reminder using the
   * user's persisted interval. Also sets a snooze deadline matching that interval
   * (capped to 10m if interval is off) so wake-on-lock respects the snooze.
   * No-ops cleanly (dismiss only) when Snooze is configured to Off.
   */
  fun snooze(context: Context, nowMs: Long = System.currentTimeMillis()): Long {
    dismissCurrent(context)
    if (!isSnoozeEnabled(context)) {
      clearSnooze(context)
      return 0L
    }
    val interval = getIntervalMinutes(context)
    return if (interval > INTERVAL_OFF) {
      val nextTrigger = scheduleNext(context, intervalMinutesOverride = interval, nowMs = nowMs)
      prefs(context).edit().putLong(KEY_SNOOZED_UNTIL_MS, nextTrigger).apply()
      nextTrigger
    } else {
      snoozeForMinutes(context, 10, nowMs = nowMs)
      0L
    }
  }

  /**
   * Cancels the scheduled alarm, clears saved next trigger time, and dismisses the notification.
   */
  fun cancelAll(context: Context) {
    dismissCurrent(context)
    clearSnooze(context)
    cancelAlarmOnly(context)
  }

  private fun cancelAlarmOnly(context: Context) {
    val appCtx = context.applicationContext
    val am = appCtx.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
    am?.cancel(buildAlarmPendingIntent(appCtx))
    prefs(appCtx).edit().putLong(KEY_NEXT_TRIGGER_MS, 0L).apply()
  }

  /**
   * Restores the recurring alarm after device reboot or app update.
   */
  fun restoreScheduleOnBoot(context: Context, nowMs: Long = System.currentTimeMillis()): Long {
    val interval = getIntervalMinutes(context)
    return if (interval > INTERVAL_OFF) {
      scheduleNext(context, intervalMinutesOverride = interval, nowMs = nowMs)
    } else {
      cancelAlarmOnly(context)
      0L
    }
  }

  fun onMainActivityOpened(context: Context) {
    val appCtx = context.applicationContext
    ensureNextAlarmIfMissing(appCtx)
    triggerHub(appCtx, preferNotificationOnly = false, assumeForeground = true)
  }

  fun onServerStarted(context: Context, fromBoot: Boolean, fromHub: Boolean) {
    val appCtx = context.applicationContext
    ensureNextAlarmIfMissing(appCtx)
    if (!fromHub) {
      triggerHub(
        appCtx,
        preferNotificationOnly = false,
        assumeForeground = false,
        forceImmediate = true,
        isFromAlarm = fromBoot || isDeviceLocked(appCtx),
      )
    }
  }

  /**
   * Called on ACTION_SCREEN_ON while the server is running. Shows the Hub on every screen
   * wake when wake-on-screen-on is enabled and not currently snoozed.
   */
  fun onScreenWake(
    context: Context,
    nowMs: Long = System.currentTimeMillis(),
  ): Boolean {
    val appCtx = context.applicationContext
    if (!ServerPreferences(appCtx).isWakeHubOnScreenOnEnabled()) return false
    if (isSnoozed(appCtx, nowMs)) return false
    if (isHubVisible) return false
    triggerHub(
      context = appCtx,
      preferNotificationOnly = false,
      assumeForeground = false,
      forceImmediate = true,
      isFromAlarm = isDeviceLocked(appCtx),
    )
    return true
  }

  private fun ensureNextAlarmIfMissing(context: Context, nowMs: Long = System.currentTimeMillis()) {
    val interval = getIntervalMinutes(context)
    if (interval > INTERVAL_OFF) {
      val next = getNextTriggerTimeMs(context)
      if (next <= nowMs) {
        scheduleNext(context, intervalMinutesOverride = interval, nowMs = nowMs)
      }
    }
  }

  fun isDeviceLocked(context: Context): Boolean {
    val km = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager ?: return false
    return runCatching { km.isKeyguardLocked }.getOrDefault(false)
  }

  @Suppress("DEPRECATION")
  fun wakeScreenBriefly(context: Context, timeoutMs: Long = 4_000L) {
    runCatching {
      val pm = context.applicationContext.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
      if (!pm.isInteractive) {
        val wl =
          pm.newWakeLock(
            PowerManager.SCREEN_BRIGHT_WAKE_LOCK or
              PowerManager.ACQUIRE_CAUSES_WAKEUP or
              PowerManager.ON_AFTER_RELEASE,
            "LANFileBox::FsiWakeScreen",
          )
        wl.setReferenceCounted(false)
        wl.acquire(timeoutMs)
      }
    }
  }

  /**
   * Launches ServerHubActivity directly when permitted (foreground or SYSTEM_ALERT_WINDOW);
   * otherwise posts a high-priority notification with setFullScreenIntent(pi, true) (when allowed)
   * and a heads-up contentIntent fallback so the Hub opens reliably on boot, wake, or shake.
   */
  fun triggerHub(
    context: Context,
    preferNotificationOnly: Boolean = false,
    assumeForeground: Boolean = false,
    forceImmediate: Boolean = false,
    isFromAlarm: Boolean = false,
    isExplicitUserTrigger: Boolean = false,
  ) {
    val appCtx = context.applicationContext
    val nowElapsed = SystemClock.elapsedRealtime()
    if (isHubVisible && !isExplicitUserTrigger) return
    if (
      !forceImmediate &&
        !isExplicitUserTrigger &&
        lastHubTriggerElapsedMs > 0L &&
        nowElapsed - lastHubTriggerElapsedMs < DUPLICATE_LAUNCH_WINDOW_MS
    ) {
      return
    }
    lastHubTriggerElapsedMs = nowElapsed

    val inForeground = assumeForeground || LanFileBoxApp.isInForeground
    val locked = isDeviceLocked(appCtx)
    val overlayAllowed = canDrawOverlays(appCtx)

    if (isFromAlarm || forceImmediate || isExplicitUserTrigger) {
      wakeScreenBriefly(appCtx)
    }

    val launchIntent =
      Intent(appCtx, ServerHubActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        putExtra(EXTRA_FROM_FSI, isFromAlarm || (isExplicitUserTrigger && locked))
      }

    // Foreground or unlocked cross-app launch with overlay permission: start immediately.
    if (!preferNotificationOnly && !locked && (inForeground || overlayAllowed || isExplicitUserTrigger)) {
      val started = runCatching { appCtx.startActivity(launchIntent) }.isSuccess
      if (started) return
      showHubNotification(appCtx, isFromAlarm = isFromAlarm)
      return
    }

    // Explicit user trigger while locked (outgoing call, dialer code, floating bar, shortcut):
    // attempt direct start immediately (works with showWhenLocked/turnScreenOn & telecom/BAL exemptions)
    // and post a fallback FSI notification only when overlay is unavailable so lock-screen launch is reliable.
    if (isExplicitUserTrigger && !preferNotificationOnly) {
      if (locked && !overlayAllowed) {
        showHubNotification(appCtx, isFromAlarm = true)
      }
      val started = runCatching { appCtx.startActivity(launchIntent) }.isSuccess
      if (!started && !(locked && !overlayAllowed)) {
        showHubNotification(appCtx, isFromAlarm = true)
      }
      return
    }

    // Background / locked / boot start: always post the high-priority FSI notification first
    // so Android's full-screen intent fires reliably even if background activity starts are blocked.
    if (forceImmediate && !preferNotificationOnly) {
      showHubNotification(appCtx, isFromAlarm = true)
      if (overlayAllowed || !locked) {
        val directIntent =
          Intent(appCtx, ServerHubActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_FROM_FSI, true)
          }
        runCatching { appCtx.startActivity(directIntent) }
      }
    } else {
      showHubNotification(appCtx, isFromAlarm = isFromAlarm)
    }
  }

  /**
   * Fires a test Hub launch from Settings and returns a concise user-facing mode description.
   */
  fun testTriggerHub(context: Context): String {
    val appCtx = context.applicationContext
    val overlay = canDrawOverlays(appCtx)
    val fsi = canUseFullScreenIntent(appCtx)
    val locked = isDeviceLocked(appCtx)
    lastHubTriggerElapsedMs = 0L
    triggerHub(
      context = appCtx,
      preferNotificationOnly = false,
      assumeForeground = false,
      forceImmediate = true,
      isFromAlarm = locked || !overlay,
    )
    return when {
      overlay && !locked -> "Launched instantly via Overlay permission"
      fsi -> "Triggered via Full-Screen Intent notification"
      else -> "Posted heads-up fallback notification"
    }
  }

  fun ensureNotificationChannel(context: Context) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
      val existing = nm.getNotificationChannel(CHANNEL_ID)
      if (existing == null) {
        val channel =
          NotificationChannel(
              CHANNEL_ID,
              context.getString(R.string.fsi_channel_name),
              NotificationManager.IMPORTANCE_HIGH,
            )
            .apply {
              description = context.getString(R.string.fsi_channel_desc)
              lockscreenVisibility = Notification.VISIBILITY_PUBLIC
              setShowBadge(false)
              enableVibration(true)
              vibrationPattern = longArrayOf(0L, 180L, 120L, 180L)
            }
        nm.createNotificationChannel(channel)
      }
    }
  }

  fun buildHubNotification(context: Context, isFromAlarm: Boolean): Notification {
    val appCtx = context.applicationContext
    ensureNotificationChannel(appCtx)

    val hubIntent =
      Intent(appCtx, ServerHubActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        putExtra(EXTRA_FROM_FSI, isFromAlarm)
      }
    val openPendingIntent =
      PendingIntent.getActivity(
        appCtx,
        REQ_CODE_OPEN_HUB,
        hubIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

    val dismissIntent =
      Intent(appCtx, FsiAlarmReceiver::class.java).apply {
        action = ACTION_FSI_DISMISS
      }
    val dismissPendingIntent =
      PendingIntent.getBroadcast(
        appCtx,
        REQ_CODE_DISMISS,
        dismissIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

    val snoozeIntent =
      Intent(appCtx, FsiAlarmReceiver::class.java).apply {
        action = ACTION_FSI_SNOOZE
      }
    val snoozePendingIntent =
      PendingIntent.getBroadcast(
        appCtx,
        REQ_CODE_SNOOZE,
        snoozeIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

    val runtime = ServerRuntimeBus.state.value
    val bodyText =
      if (runtime.status == ServerStatus.RUNNING) {
        val ip =
          if (runtime.primaryIp != "0.0.0.0" && runtime.primaryIp.isNotBlank()) runtime.primaryIp
          else NetworkUtils.getPrimaryIpv4(appCtx)
        appCtx.getString(R.string.fsi_notif_running_format, "${runtime.urlScheme}://$ip:${runtime.port}/")
      } else {
        appCtx.getString(R.string.fsi_notif_stopped)
      }

    val builder =
      NotificationCompat.Builder(appCtx, CHANNEL_ID)
        .setSmallIcon(R.drawable.ic_launcher_foreground)
        .setContentTitle(appCtx.getString(R.string.fsi_notif_title))
        .setContentText(bodyText)
        .setCategory(NotificationCompat.CATEGORY_ALARM)
        .setPriority(NotificationCompat.PRIORITY_MAX)
        .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
        .setAutoCancel(true)
        .setContentIntent(openPendingIntent)
        .addAction(0, appCtx.getString(R.string.fsi_hub_dismiss), dismissPendingIntent)

    if (isSnoozeEnabled(appCtx) && getIntervalMinutes(appCtx) > INTERVAL_OFF) {
      builder.addAction(0, appCtx.getString(R.string.fsi_hub_snooze), snoozePendingIntent)
    }

    if (canUseFullScreenIntent(appCtx)) {
      builder.setFullScreenIntent(openPendingIntent, true)
    }

    return builder.build()
  }

  fun showHubNotification(context: Context, isFromAlarm: Boolean) {
    val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
    val notification = buildHubNotification(context, isFromAlarm)
    runCatching { nm.notify(NOTIFICATION_ID, notification) }.onFailure {
      Log.w(TAG, "Unable to post Server Hub FSI notification", it)
    }
  }

  internal fun resetTriggerThrottleForTest() {
    isHubVisible = false
    lastHubTriggerElapsedMs = 0L
  }

  private fun buildAlarmPendingIntent(context: Context): PendingIntent {
    val intent =
      Intent(context, FsiAlarmReceiver::class.java).apply {
        action = ACTION_FSI_ALARM
      }
    return PendingIntent.getBroadcast(
      context,
      REQ_CODE_ALARM,
      intent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
  }
}
