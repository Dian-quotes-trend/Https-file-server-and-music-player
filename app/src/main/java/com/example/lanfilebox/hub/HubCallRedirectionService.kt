package com.example.lanfilebox.hub

import android.net.Uri
import android.os.Build
import android.telecom.CallRedirectionService
import android.telecom.PhoneAccountHandle
import androidx.annotation.RequiresApi
import com.example.FsiScheduler
import com.example.ServerPreferences

/**
 * Android 10+ Call Redirection Service that intercepts outgoing plain dialed numbers
 * matching the user's configured salted-hash passcode, cancels the carrier call silently,
 * and launches the full-screen Server Hub immediately.
 *
 * Normal phone calls never match and are forwarded unmodified immediately.
 * Note: Android blocks third-party apps from intercepting the lock-screen emergency dialer.
 */
@RequiresApi(Build.VERSION_CODES.Q)
class HubCallRedirectionService : CallRedirectionService() {
  override fun onPlaceCall(
    handle: Uri,
    initialPhoneAccount: PhoneAccountHandle,
    allowInteractiveResponse: Boolean,
  ) {
    val digits = DialerPasscodeUtils.extractPlainDigitsFromHandle(handle.schemeSpecificPart)
    val prefs = ServerPreferences(applicationContext)
    if (digits.isNotEmpty() && prefs.isDialerPasscodeConfigured() && prefs.verifyDialerPasscode(digits)) {
      cancelCall()
      FsiScheduler.triggerHub(
        context = applicationContext,
        preferNotificationOnly = false,
        assumeForeground = false,
        forceImmediate = true,
        isFromAlarm = FsiScheduler.isDeviceLocked(applicationContext),
      )
      return
    }
    placeCallUnmodified()
  }
}
