package com.example

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Receives recurring FSI Server Hub alarms as well as Dismiss/Snooze notification actions.
 * Manually schedules the next single-shot alarm on each trigger when reminders are active.
 */
class FsiAlarmReceiver : BroadcastReceiver() {

  override fun onReceive(context: Context, intent: Intent?) {
    val action = intent?.action ?: return
    when (action) {
      FsiScheduler.ACTION_FSI_ALARM -> {
        val pauseReason = FsiScheduler.getCurrentPauseReason(context)
        if (pauseReason == FsiScheduler.PauseReason.NONE) {
          FsiScheduler.showHubNotification(context, isFromAlarm = true)
        }
        // Always reschedule so reminders resume automatically after quiet hours or charging.
        if (FsiScheduler.getIntervalMinutes(context) > FsiScheduler.INTERVAL_OFF) {
          FsiScheduler.scheduleNext(context)
        }
      }
      FsiScheduler.ACTION_FSI_DISMISS -> {
        FsiScheduler.dismissCurrent(context)
      }
      FsiScheduler.ACTION_FSI_SNOOZE -> {
        FsiScheduler.snooze(context)
      }
    }
  }
}
