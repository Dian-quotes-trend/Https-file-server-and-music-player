package com.example

import android.app.Activity
import android.os.Bundle

/**
 * Zero-UI trampoline activity (Theme.QuickHubNoDisplay) that launches the full-screen
 * Server Hub instantaneously without flashing the companion console.
 */
class QuickHubLaunchActivity : Activity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    FsiScheduler.triggerHub(
      context = applicationContext,
      preferNotificationOnly = false,
      assumeForeground = true,
      forceImmediate = true,
      isFromAlarm = FsiScheduler.isDeviceLocked(applicationContext),
      isExplicitUserTrigger = true,
    )
    finish()
    @Suppress("DEPRECATION")
    overridePendingTransition(0, 0)
  }
}
