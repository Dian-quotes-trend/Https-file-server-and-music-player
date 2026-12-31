package com.example

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.lanfilebox.hub.DialerPasscodeUtils

/**
 * Handles the secret dialer code (*#*#5263#*#* / LANF) from the Android Phone dialer
 * and immediately launches the full-screen Server Hub with no intermediate UI.
 *
 * Note: Android blocks third-party apps from intercepting digits typed into the
 * lock-screen emergency dialer.
 */
class SecretCodeHubReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent?) {
    if (intent?.action != ACTION_SECRET_CODE) return
    val host = intent.data?.host.orEmpty()
    if (host != DialerPasscodeUtils.DEFAULT_SECRET_CODE) return
    Log.i(TAG, "Secret code received; launching Server Hub")
    FsiScheduler.triggerHub(
      context = context.applicationContext,
      preferNotificationOnly = false,
      assumeForeground = false,
      forceImmediate = true,
      isFromAlarm = FsiScheduler.isDeviceLocked(context.applicationContext),
      isExplicitUserTrigger = true,
    )
  }

  companion object {
    private const val TAG = "SecretCodeHubReceiver"
    const val ACTION_SECRET_CODE = "android.provider.Telephony.SECRET_CODE"
  }
}
