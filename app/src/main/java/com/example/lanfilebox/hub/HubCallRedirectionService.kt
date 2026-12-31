package com.example.lanfilebox.hub

import android.net.Uri
import android.os.Build
import android.telecom.CallRedirectionService
import android.telecom.PhoneAccountHandle
import androidx.annotation.RequiresApi
import com.example.FsiScheduler
import com.example.ServerPreferences

/**
 * Android 10+ Call Redirection Service that intercepts outgoing calls matching either
 * the user's configured trigger phone number or salted-hash custom dialer passcode,
 * cancels the carrier call silently, and launches the full-screen Server Hub immediately.
 *
 * Standard emergency service numbers and normal phone calls never match and are
 * forwarded unmodified immediately.
 */
@RequiresApi(Build.VERSION_CODES.Q)
class HubCallRedirectionService : CallRedirectionService() {
  override fun onPlaceCall(
    handle: Uri,
    initialPhoneAccount: PhoneAccountHandle,
    allowInteractiveResponse: Boolean,
  ) {
    val digits = DialerPasscodeUtils.extractPlainDigitsFromHandle(handle.schemeSpecificPart)
    if (digits.isNotEmpty() && !DialerPasscodeUtils.isEmergencyNumber(digits)) {
      val prefs = ServerPreferences(applicationContext)
      val matchesPasscode =
        prefs.isDialerPasscodeConfigured() && prefs.verifyDialerPasscode(digits)
      val matchesTriggerNumber =
        prefs.isDialerTriggerNumberConfigured() && prefs.matchesDialerTriggerNumber(digits)
      if (matchesPasscode || matchesTriggerNumber) {
        cancelCall()
        FsiScheduler.triggerHub(
          context = applicationContext,
          preferNotificationOnly = false,
          assumeForeground = false,
          forceImmediate = true,
          isFromAlarm = FsiScheduler.isDeviceLocked(applicationContext),
          isExplicitUserTrigger = true,
        )
        return
      }
    }
    placeCallUnmodified()
  }
}
