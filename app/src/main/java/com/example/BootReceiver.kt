package com.example

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log

class BootReceiver : BroadcastReceiver() {
  companion object {
    private const val TAG = "BootReceiver"
    private const val ACTION_QUICKBOOT_POWERON = "android.intent.action.QUICKBOOT_POWERON"
    private const val ACTION_HTC_QUICKBOOT = "com.htc.intent.action.QUICKBOOT_POWERON"
  }

  override fun onReceive(context: Context, intent: Intent?) {
    val action = intent?.action ?: return
    if (
      action == Intent.ACTION_BOOT_COMPLETED ||
        action == ACTION_QUICKBOOT_POWERON ||
        action == ACTION_HTC_QUICKBOOT ||
        action == Intent.ACTION_MY_PACKAGE_REPLACED
    ) {
      if (action == Intent.ACTION_MY_PACKAGE_REPLACED) {
        try {
          com.example.lanfilebox.AppUpgradeManager.onPackageReplaced(context)
        } catch (e: Exception) {
          Log.e(TAG, "Failed to handle post-upgrade notification", e)
        }
      }
      val prefs = ServerPreferences(context)
      if (prefs.isStartOnBootEnabled()) {
        try {
          prefs.recordBootStartNow()
          HttpFileServerService.startFromBoot(context)
        } catch (e: Exception) {
          Log.e(TAG, "Failed to auto-start HTTP server on boot", e)
        }
      }
      try {
        FsiScheduler.restoreScheduleOnBoot(context)
      } catch (e: Exception) {
        Log.e(TAG, "Failed to restore FSI reminder schedule on boot", e)
      }
      try {
        TrustedWifiMonitor.syncWithPrefs(context)
      } catch (e: Exception) {
        Log.e(TAG, "Failed to restore Trusted Wi-Fi monitor on boot", e)
      }
      try {
        com.example.lanfilebox.hub.FloatingHubBubbleManager.sync(context)
      } catch (e: Exception) {
        Log.e(TAG, "Failed to restore floating Hub bubble on boot", e)
      }
    }
  }
}

