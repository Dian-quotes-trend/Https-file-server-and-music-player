package com.example

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FsiSchedulerAndHubTest {

  private lateinit var context: Context
  private lateinit var alarmManager: AlarmManager
  private lateinit var notificationManager: NotificationManager

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    context.getSharedPreferences("lan_filebox_prefs", Context.MODE_PRIVATE).edit().clear().commit()
    alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    FsiScheduler.cancelAll(context)
    FsiScheduler.resetTriggerThrottleForTest()
  }

  @Test
  fun intervalPersistence_defaultsTo30AndSupportsAllOptions() {
    assertEquals(FsiScheduler.DEFAULT_INTERVAL_MINUTES, FsiScheduler.getIntervalMinutes(context))

    for (mins in listOf(2, 5, 10, 20, 30, 60)) {
      val scheduled = FsiScheduler.setIntervalMinutes(context, mins)
      assertEquals(mins, FsiScheduler.getIntervalMinutes(context))
      assertTrue("Expected positive trigger time for ${mins}m", scheduled > System.currentTimeMillis())
      assertEquals(scheduled, FsiScheduler.getNextTriggerTimeMs(context))
    }

    val offResult = FsiScheduler.setIntervalMinutes(context, FsiScheduler.INTERVAL_OFF)
    assertEquals(FsiScheduler.INTERVAL_OFF, FsiScheduler.getIntervalMinutes(context))
    assertEquals(0L, offResult)
    assertEquals(0L, FsiScheduler.getNextTriggerTimeMs(context))
  }

  @Test
  fun scheduleNext_schedulesSingleShotAlarm_notRepeating() {
    val now = 1_700_000_000_000L
    val trigger = FsiScheduler.scheduleNext(context, intervalMinutesOverride = 10, nowMs = now)
    assertEquals(now + 10 * 60_000L, trigger)

    val scheduled = shadowOf(alarmManager).peekNextScheduledAlarm()
    assertNotNull("Expected a scheduled single-shot alarm", scheduled)
    assertEquals(trigger, scheduled!!.triggerAtMs)
    assertEquals(AlarmManager.RTC_WAKEUP, scheduled.type)
    assertEquals("Must not use repeating alarm", 0L, scheduled.interval)
  }

  @Test
  fun dismissCurrent_clearsNotificationWithoutCancellingSchedule() {
    val trigger = FsiScheduler.setIntervalMinutes(context, 20)
    FsiScheduler.showHubNotification(context, isFromAlarm = true)
    assertNotNull(shadowOf(notificationManager).getNotification(FsiScheduler.NOTIFICATION_ID))

    FsiScheduler.dismissCurrent(context)

    assertNull(shadowOf(notificationManager).getNotification(FsiScheduler.NOTIFICATION_ID))
    assertEquals(trigger, FsiScheduler.getNextTriggerTimeMs(context))
    assertNotNull(shadowOf(alarmManager).peekNextScheduledAlarm())
  }

  @Test
  fun snooze_clearsNotificationAndReschedulesNextInterval() {
    FsiScheduler.setIntervalMinutes(context, 15) // invalid -> normalizes to 30
    assertEquals(FsiScheduler.DEFAULT_INTERVAL_MINUTES, FsiScheduler.getIntervalMinutes(context))

    FsiScheduler.setIntervalMinutes(context, 2)
    FsiScheduler.showHubNotification(context, isFromAlarm = true)
    val baseNow = 1_700_000_000_000L

    val nextTrigger = FsiScheduler.snooze(context, nowMs = baseNow)

    assertNull(shadowOf(notificationManager).getNotification(FsiScheduler.NOTIFICATION_ID))
    assertEquals(baseNow + 2 * 60_000L, nextTrigger)
    assertEquals(nextTrigger, shadowOf(alarmManager).peekNextScheduledAlarm()!!.triggerAtMs)
  }

  @Test
  fun cancelAll_clearsAlarmAndNotificationAndSavedTrigger() {
    FsiScheduler.setIntervalMinutes(context, 30)
    FsiScheduler.showHubNotification(context, isFromAlarm = true)

    FsiScheduler.cancelAll(context)

    assertNull(shadowOf(notificationManager).getNotification(FsiScheduler.NOTIFICATION_ID))
    assertNull(shadowOf(alarmManager).peekNextScheduledAlarm())
    assertEquals(0L, FsiScheduler.getNextTriggerTimeMs(context))
  }

  @Test
  fun fsiAlarmReceiver_postsHighPriorityNotificationAndReschedulesNext() {
    FsiScheduler.setIntervalMinutes(context, 10)
    val receiver = FsiAlarmReceiver()

    receiver.onReceive(context, Intent(FsiScheduler.ACTION_FSI_ALARM))

    val notice = shadowOf(notificationManager).getNotification(FsiScheduler.NOTIFICATION_ID)
    assertNotNull("Alarm receiver must post hub notification", notice)
    assertEquals(NotificationCompat.CATEGORY_ALARM, notice!!.category)
    assertEquals(NotificationCompat.VISIBILITY_PUBLIC, notice.visibility)
    assertNotNull(notice.contentIntent)
    assertNotNull("Next single-shot alarm must be rescheduled", shadowOf(alarmManager).peekNextScheduledAlarm())
    assertEquals("Must replace rather than stack alarms", 1, shadowOf(alarmManager).scheduledAlarms.size)

    receiver.onReceive(context, Intent(FsiScheduler.ACTION_FSI_DISMISS))
    assertNull(shadowOf(notificationManager).getNotification(FsiScheduler.NOTIFICATION_ID))
    assertNotNull("Dismiss must preserve recurring schedule", shadowOf(alarmManager).peekNextScheduledAlarm())

    receiver.onReceive(context, Intent(FsiScheduler.ACTION_FSI_ALARM))
    assertNotNull(shadowOf(notificationManager).getNotification(FsiScheduler.NOTIFICATION_ID))
    receiver.onReceive(context, Intent(FsiScheduler.ACTION_FSI_SNOOZE))
    assertNull(shadowOf(notificationManager).getNotification(FsiScheduler.NOTIFICATION_ID))
    assertNotNull(shadowOf(alarmManager).peekNextScheduledAlarm())
  }

  @Test
  fun bootReceiver_restoresScheduleWhenEnabled_andStaysOffWhenDisabled() {
    val bootReceiver = BootReceiver()
    FsiScheduler.setIntervalMinutes(context, 20)
    FsiScheduler.cancelAll(context)

    // Enabled case
    context.getSharedPreferences("lan_filebox_prefs", Context.MODE_PRIVATE)
      .edit()
      .putInt("fsi_interval_minutes", 20)
      .putLong("fsi_next_trigger_ms", 0L)
      .putBoolean("start_on_boot", false)
      .commit()
    bootReceiver.onReceive(context, Intent(Intent.ACTION_BOOT_COMPLETED))
    assertTrue(FsiScheduler.getNextTriggerTimeMs(context) > System.currentTimeMillis())
    assertNotNull(shadowOf(alarmManager).peekNextScheduledAlarm())

    // Disabled case
    FsiScheduler.setIntervalMinutes(context, FsiScheduler.INTERVAL_OFF)
    bootReceiver.onReceive(context, Intent(Intent.ACTION_MY_PACKAGE_REPLACED))
    assertEquals(0L, FsiScheduler.getNextTriggerTimeMs(context))
    assertNull(shadowOf(alarmManager).peekNextScheduledAlarm())
  }

  @Test
  fun manifestDeclaresFsiPermissions_serverHubActivityAndReceiver() {
    val pm = context.packageManager
    val pkgInfo =
      pm.getPackageInfo(
        context.packageName,
        PackageManager.GET_PERMISSIONS or
          PackageManager.GET_ACTIVITIES or
          PackageManager.GET_RECEIVERS,
      )

    val permissions = pkgInfo.requestedPermissions?.toSet().orEmpty()
    assertTrue(permissions.contains(Manifest.permission.USE_FULL_SCREEN_INTENT))
    assertTrue(permissions.contains(Manifest.permission.SCHEDULE_EXACT_ALARM))

    val hubActivity =
      pkgInfo.activities?.firstOrNull { it.name == ServerHubActivity::class.java.name }
    assertNotNull("ServerHubActivity must be declared in AndroidManifest.xml", hubActivity)
    assertFalse("ServerHubActivity must not be exported", hubActivity!!.exported)

    val fsiReceiver =
      pkgInfo.receivers?.firstOrNull { it.name == FsiAlarmReceiver::class.java.name }
    assertNotNull("FsiAlarmReceiver must be declared in AndroidManifest.xml", fsiReceiver)
    assertFalse("FsiAlarmReceiver must not be exported", fsiReceiver!!.exported)

    val musicActivity =
      pkgInfo.activities?.firstOrNull { it.name == MusicPlayerActivity::class.java.name }
    assertNotNull("MusicPlayerActivity must be declared in AndroidManifest.xml", musicActivity)
    assertFalse("MusicPlayerActivity must not be exported", musicActivity!!.exported)
  }

  @Test
  fun quietHours_handlesOvernightSameDayAndEqualWindows() {
    // Overnight window: 22:00 -> 07:00
    assertTrue(FsiScheduler.isWithinQuietHours(22, 0, 22, 0, 7, 0))
    assertTrue(FsiScheduler.isWithinQuietHours(23, 45, 22, 0, 7, 0))
    assertTrue(FsiScheduler.isWithinQuietHours(0, 15, 22, 0, 7, 0))
    assertTrue(FsiScheduler.isWithinQuietHours(6, 59, 22, 0, 7, 0))
    assertFalse(FsiScheduler.isWithinQuietHours(7, 0, 22, 0, 7, 0))
    assertFalse(FsiScheduler.isWithinQuietHours(15, 0, 22, 0, 7, 0))

    // Same-day window: 13:00 -> 15:00
    assertTrue(FsiScheduler.isWithinQuietHours(13, 0, 13, 0, 15, 0))
    assertTrue(FsiScheduler.isWithinQuietHours(14, 30, 13, 0, 15, 0))
    assertFalse(FsiScheduler.isWithinQuietHours(15, 0, 13, 0, 15, 0))
    assertFalse(FsiScheduler.isWithinQuietHours(12, 59, 13, 0, 15, 0))

    // Equal start/end means disabled
    assertFalse(FsiScheduler.isWithinQuietHours(10, 0, 10, 0, 10, 0))
  }

  @Test
  fun evaluatePauseReason_checksOffQuietHoursAndLowBattery() {
    val offRules = FsiScheduler.FsiRules(intervalMinutes = FsiScheduler.INTERVAL_OFF)
    assertEquals(
      FsiScheduler.PauseReason.OFF,
      FsiScheduler.evaluatePauseReason(offRules, 12, 0, batteryPercent = 80, isCharging = false),
    )

    val quietRules =
      FsiScheduler.FsiRules(
        intervalMinutes = 30,
        quietHoursEnabled = true,
        quietStartHour = 22,
        quietStartMinute = 0,
        quietEndHour = 7,
        quietEndMinute = 0,
        batteryPauseEnabled = true,
        batteryPauseThresholdPercent = 15,
      )
    assertEquals(
      FsiScheduler.PauseReason.QUIET_HOURS,
      FsiScheduler.evaluatePauseReason(quietRules, 23, 30, batteryPercent = 90, isCharging = true),
    )
    assertEquals(
      FsiScheduler.PauseReason.LOW_BATTERY,
      FsiScheduler.evaluatePauseReason(quietRules, 12, 0, batteryPercent = 15, isCharging = false),
    )
    assertEquals(
      FsiScheduler.PauseReason.NONE,
      FsiScheduler.evaluatePauseReason(quietRules, 12, 0, batteryPercent = 12, isCharging = true),
    )
    assertEquals(
      FsiScheduler.PauseReason.NONE,
      FsiScheduler.evaluatePauseReason(quietRules, 12, 0, batteryPercent = 16, isCharging = false),
    )
  }

  @Test
  fun fsiAlarmReceiver_suppressesNotificationDuringQuietHours_butReschedulesNextAlarm() {
    FsiScheduler.setIntervalMinutes(context, 10)
    // Cover all 24h except a single minute at 03:59 so test is deterministic at any clock time
    val cal = java.util.Calendar.getInstance()
    val startH = cal.get(java.util.Calendar.HOUR_OF_DAY)
    val endH = (startH + 2) % 24
    FsiScheduler.setQuietHours(
      context = context,
      enabled = true,
      startHour = startH,
      startMinute = 0,
      endHour = endH,
      endMinute = 0,
    )

    val receiver = FsiAlarmReceiver()
    receiver.onReceive(context, Intent(FsiScheduler.ACTION_FSI_ALARM))

    assertNull(
      "Notification must be suppressed during quiet hours",
      shadowOf(notificationManager).getNotification(FsiScheduler.NOTIFICATION_ID),
    )
    assertNotNull(
      "Alarm must still be rescheduled so reminders resume automatically",
      shadowOf(alarmManager).peekNextScheduledAlarm(),
    )
  }

  @Test
  fun clientTracking_normalizesIpsExcludesLoopbackCapsHistoryAndSkipsPolling() {
    ServerRuntimeBus.clearClientHistory()
    assertEquals("192.168.1.42", ServerRuntimeBus.normalizeClientIp("::ffff:192.168.1.42"))
    assertEquals("127.0.0.1", ServerRuntimeBus.normalizeClientIp("::1"))
    assertTrue(ServerRuntimeBus.isLoopbackIp("127.0.0.1"))
    assertFalse(ServerRuntimeBus.isLoopbackIp("192.168.1.42"))
    assertEquals(
      "Chrome on Android",
      ServerRuntimeBus.parseDeviceLabel("Mozilla/5.0 (Linux; Android 14) Chrome/126.0 Mobile"),
    )
    assertEquals(
      "Safari on iPhone",
      ServerRuntimeBus.parseDeviceLabel("Mozilla/5.0 (iPhone; CPU iPhone OS 17_0) Safari/604.1"),
    )

    val now = 1_700_000_000_000L
    // Polling request should NOT add a client entry
    ServerRuntimeBus.recordRequest(
      method = "GET",
      path = "/api/stats",
      statusCode = 200,
      bytesSent = 100L,
      clientIp = "192.168.1.99",
      userAgent = "Mozilla/5.0 Chrome/120.0",
      nowMs = now,
    )
    assertTrue(ServerRuntimeBus.state.value.clientHistory.isEmpty())

    // Loopback request recorded in history, excluded from external activeLanClientCount
    ServerRuntimeBus.recordRequest(
      method = "GET",
      path = "/",
      statusCode = 200,
      bytesSent = 512L,
      clientIp = "::1",
      userAgent = "Mozilla/5.0 (Linux; Android 14) Chrome/126.0",
      nowMs = now,
    )
    assertEquals(0, ServerRuntimeBus.state.value.activeLanClientCount(now))
    assertEquals(1, ServerRuntimeBus.state.value.clientHistory.size)

    // External LAN clients capped at MAX_CLIENT_HISTORY (40)
    for (i in 1..45) {
      ServerRuntimeBus.recordRequest(
        method = "GET",
        path = "/file$i.txt",
        statusCode = 200,
        bytesSent = 1024L,
        clientIp = "::ffff:192.168.1.$i",
        userAgent = "curl/8.0",
        nowMs = now + i,
      )
    }
    val snapshot = ServerRuntimeBus.state.value
    assertEquals(ServerRuntimeBus.MAX_CLIENT_HISTORY, snapshot.clientHistory.size)
    assertEquals(ServerRuntimeBus.MAX_CLIENT_HISTORY, snapshot.activeLanClientCount(now + 100))

    ServerRuntimeBus.clearClientHistory()
    assertTrue(ServerRuntimeBus.state.value.clientHistory.isEmpty())
    assertEquals(0, ServerRuntimeBus.state.value.activeLanClientCount(now + 100))
  }

  @Test
  fun shakeTriggerTracker_triggersOnceWithCooldown_andRespectsHubVisibilityAndToggle() {
    val prefs = ServerPreferences(context)
    assertTrue("Shake-to-open defaults to enabled", prefs.isShakeToOpenHubEnabled())
    prefs.setShakeToOpenHubEnabled(false)
    assertFalse(prefs.isShakeToOpenHubEnabled())
    prefs.setShakeToOpenHubEnabled(true)
    assertTrue(prefs.isShakeToOpenHubEnabled())

    val tracker = HttpFileServerService.ShakeTriggerTracker()
    // Baseline rest sample
    assertFalse(tracker.onAccelerationSample(0f, 9.81f, 0f, nowMs = 1_000L, hubAlreadyVisible = false))
    // Weak movement does not trigger
    assertFalse(tracker.onAccelerationSample(1f, 10.2f, 0.5f, nowMs = 1_100L, hubAlreadyVisible = false))

    // Two moderate spikes spaced >= 100ms trigger the hub
    assertFalse(tracker.onAccelerationSample(22f, 9.81f, 0f, nowMs = 1_250L, hubAlreadyVisible = false))
    assertTrue(tracker.onAccelerationSample(-22f, 9.81f, 0f, nowMs = 1_450L, hubAlreadyVisible = false))

    // Cooldown suppresses immediate re-trigger
    assertFalse(tracker.onAccelerationSample(32f, 0f, 0f, nowMs = 2_000L, hubAlreadyVisible = false))

    // Suppressed when hub is already visible or toggle is disabled
    assertFalse(tracker.onAccelerationSample(35f, 0f, 0f, nowMs = 7_000L, hubAlreadyVisible = true))
    assertFalse(
      tracker.onAccelerationSample(35f, 0f, 0f, nowMs = 7_500L, hubAlreadyVisible = false, enabled = false)
    )

    // Strong single spike triggers once cooldown elapsed and hub hidden
    assertTrue(tracker.onAccelerationSample(-35f, 0f, 0f, nowMs = 8_000L, hubAlreadyVisible = false, enabled = true))
  }

  @Test
  fun onServerStarted_fromBoot_postsImmediateAlarmCategoryFsiNotificationAndBypassesThrottle() {
    notificationManager.cancelAll()
    FsiScheduler.setIntervalMinutes(context, 10)
    // First trigger immediately at boot
    FsiScheduler.onServerStarted(context, fromBoot = true, fromHub = false)
    val first = shadowOf(notificationManager).getNotification(FsiScheduler.NOTIFICATION_ID)
    assertNotNull("Expected immediate FSI notification on server start from boot", first)
    assertEquals(android.app.Notification.CATEGORY_ALARM, first!!.category)
    assertEquals(NotificationCompat.VISIBILITY_PUBLIC, first.visibility)
    assertNotNull("Expected contentIntent on boot FSI notification", first.contentIntent)
    if (FsiScheduler.canUseFullScreenIntent(context)) {
      assertNotNull("Expected fullScreenIntent when FSI permission is granted", first.fullScreenIntent)
    }

    // Cancel and re-fire right away to verify forceImmediate bypasses duplicate window
    notificationManager.cancelAll()
    FsiScheduler.onServerStarted(context, fromBoot = true, fromHub = false)
    val second = shadowOf(notificationManager).getNotification(FsiScheduler.NOTIFICATION_ID)
    assertNotNull("Expected forceImmediate boot FSI to bypass duplicate window", second)
    assertEquals(android.app.Notification.CATEGORY_ALARM, second!!.category)
  }

  @Test
  fun manifestDeclaresOverlayPermission_andShakeThresholdsAreMonotonic() {
    val pkgInfo =
      context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS)
    val permissions = pkgInfo.requestedPermissions?.toSet().orEmpty()
    assertTrue(permissions.contains(Manifest.permission.SYSTEM_ALERT_WINDOW))

    val firm = ServerPreferences.computeShakeThresholds(0)
    val mid = ServerPreferences.computeShakeThresholds(50)
    val light = ServerPreferences.computeShakeThresholds(100)
    assertTrue("Higher sensitivity should lower spikeGForce", firm.spikeGForce > mid.spikeGForce && mid.spikeGForce > light.spikeGForce)
    assertTrue("Higher sensitivity should lower strongSingleSpikeGForce", firm.strongSingleSpikeGForce > mid.strongSingleSpikeGForce && mid.strongSingleSpikeGForce > light.strongSingleSpikeGForce)
    assertTrue("Higher sensitivity should lower minSpikeDelta", firm.minSpikeDelta > mid.minSpikeDelta && mid.minSpikeDelta > light.minSpikeDelta)

    // Tracker respects updated thresholds dynamically
    val tracker = HttpFileServerService.ShakeTriggerTracker()
    tracker.updateThresholds(
      spikeGForce = light.spikeGForce,
      strongSingleSpikeGForce = light.strongSingleSpikeGForce,
      minSpikeDelta = light.minSpikeDelta,
    )
    assertFalse(tracker.onAccelerationSample(0f, 9.81f, 0f, nowMs = 1_000L, hubAlreadyVisible = false))
    // Moderate spike (~1.75g, delta ~10) triggers under high sensitivity (100%)
    assertFalse(tracker.onAccelerationSample(14f, 9.81f, 0f, nowMs = 1_200L, hubAlreadyVisible = false))
    assertTrue(tracker.onAccelerationSample(-14f, 9.81f, 0f, nowMs = 1_400L, hubAlreadyVisible = false))
  }

  @Test
  fun onScreenWake_respectsSnoozeDeadlineAndToggle_withoutClearingRecurringInterval() {
    val prefs = ServerPreferences(context)
    val recurring = FsiScheduler.setIntervalMinutes(context, 30)
    assertTrue(recurring > 0L)

    val now = 1_800_000_000_000L
    // Snooze for 10m -> suppressed during snooze, recurring interval untouched
    val snoozedUntil = FsiScheduler.snoozeForMinutes(context, 10, nowMs = now)
    assertEquals(now + 10 * 60_000L, snoozedUntil)
    assertTrue(FsiScheduler.isSnoozed(context, nowMs = now + 1_000L))
    assertEquals(recurring, FsiScheduler.getNextTriggerTimeMs(context))
    assertFalse(FsiScheduler.onScreenWake(context, nowMs = now + 5 * 60_000L))

    // Once snooze expires, screen wake triggers Hub immediately
    assertFalse(FsiScheduler.isSnoozed(context, nowMs = snoozedUntil + 1_000L))
    assertTrue(FsiScheduler.onScreenWake(context, nowMs = snoozedUntil + 1_000L))

    // Disabled toggle suppresses wake trigger
    prefs.setWakeHubOnScreenOnEnabled(false)
    assertFalse(FsiScheduler.onScreenWake(context, nowMs = snoozedUntil + 10_000L))
  }
}
