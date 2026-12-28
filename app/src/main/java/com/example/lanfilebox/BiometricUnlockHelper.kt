package com.example.lanfilebox

import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import androidx.core.content.ContextCompat

/**
 * Lightweight framework BiometricPrompt helper (API 28+ / Build.VERSION_CODES.P) that works
 * directly with ComponentActivity without requiring FragmentActivity or extra dependencies.
 */
object BiometricUnlockHelper {

  fun isBiometricAvailable(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return false
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
      val bm = context.getSystemService(BiometricManager::class.java) ?: return false
      val res =
        runCatching {
          bm.canAuthenticate(
            BiometricManager.Authenticators.BIOMETRIC_WEAK or
              BiometricManager.Authenticators.DEVICE_CREDENTIAL
          )
        }.getOrElse {
          runCatching { bm.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK) }
            .getOrDefault(BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE)
        }
      res == BiometricManager.BIOMETRIC_SUCCESS
    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      val bm = context.getSystemService(BiometricManager::class.java) ?: return false
      @Suppress("DEPRECATION")
      runCatching { bm.canAuthenticate() == BiometricManager.BIOMETRIC_SUCCESS }.getOrDefault(false)
    } else {
      context.packageManager.hasSystemFeature(PackageManager.FEATURE_FINGERPRINT)
    }
  }

  fun authenticate(
    activity: Activity,
    title: String = "Unlock LAN FileBox",
    subtitle: String = "Confirm device owner identity",
    negativeButtonText: String = "Use PIN",
    onSuccess: () -> Unit,
    onFallbackPin: () -> Unit = {},
    onError: (String) -> Unit = {},
  ) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
      onFallbackPin()
      return
    }
    if (!isBiometricAvailable(activity)) {
      onFallbackPin()
      return
    }
    val executor = ContextCompat.getMainExecutor(activity)
    val cancellation = CancellationSignal()
    val builder =
      BiometricPrompt.Builder(activity)
        .setTitle(title)
        .setSubtitle(subtitle)
        .setNegativeButton(
          negativeButtonText,
          executor,
        ) { _, _ ->
          cancellation.cancel()
          onFallbackPin()
        }

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      runCatching { builder.setConfirmationRequired(false) }
    }

    val prompt = builder.build()
    prompt.authenticate(
      cancellation,
      executor,
      object : BiometricPrompt.AuthenticationCallback() {
        override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) {
          onSuccess()
        }

        override fun onAuthenticationFailed() {
          // Framework keeps sheet open until max attempts or cancel.
        }

        override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) {
          val msg = errString?.toString().orEmpty().trim()
          if (
            errorCode == BiometricPrompt.BIOMETRIC_ERROR_CANCELED ||
              errorCode == BiometricPrompt.BIOMETRIC_ERROR_USER_CANCELED
          ) {
            onFallbackPin()
          } else {
            onError(msg.ifBlank { "Biometric authentication unavailable. Use PIN to unlock." })
          }
        }
      },
    )
  }
}
