package com.example

import android.content.Context
import android.content.Intent
import android.util.Log
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.recaptcha.RecaptchaAppCheckProviderFactory

private const val TAG = "AppCheckInit"

private const val DEBUG_TOKEN_EXTRA = "FIREBASE_APPCHECK_DEBUG_TOKEN"
private const val DEBUG_STORE_PREFIX = "com.google.firebase.appcheck.debug.store."
private const val DEBUG_SECRET_KEY = "com.google.firebase.appcheck.debug.DEBUG_SECRET"
private const val RECAPTCHA_SITE_KEY_RES = "recaptcha_site_key"

@Volatile private var appCheckInstalled = false

fun isAppCheckInstalled(): Boolean = appCheckInstalled

fun ensureFirebaseAppInitialized(context: Context): Boolean {
  val appCtx = context.applicationContext ?: context
  return try {
    if (FirebaseApp.getApps(appCtx).isEmpty()) {
      val initialized = FirebaseApp.initializeApp(appCtx)
      if (initialized == null) {
        Log.e(
          TAG,
          "FirebaseApp.initializeApp returned null. Verify google-services.json resources are bundled.",
        )
        return false
      }
    }
    FirebaseApp.getApps(appCtx).isNotEmpty()
  } catch (e: Exception) {
    Log.e(TAG, "Failed to initialize FirebaseApp", e)
    runCatching { FirebaseApp.getApps(appCtx).isNotEmpty() }.getOrDefault(false)
  }
}

fun configureAppCheck(context: Context, intent: Intent?): Boolean {
  val appCtx = context.applicationContext ?: context
  return try {
    if (!ensureFirebaseAppInitialized(appCtx)) {
      return false
    }

    val debugToken =
      if (BuildConfig.DEBUG) intent?.getStringExtra(DEBUG_TOKEN_EXTRA) else null

    if (BuildConfig.DEBUG && !debugToken.isNullOrEmpty()) {
      val persistenceKey = FirebaseApp.getInstance().persistenceKey
      val prefs =
        appCtx.getSharedPreferences(
          "$DEBUG_STORE_PREFIX$persistenceKey",
          Context.MODE_PRIVATE,
        )
      // Synchronous commit ensures the secret is written before DebugAppCheckProviderFactory reads it.
      prefs.edit().putString(DEBUG_SECRET_KEY, debugToken).commit()
      Log.d(TAG, "App Check debug secret configured successfully.")
    }

    if (!appCheckInstalled) {
      if (BuildConfig.DEBUG) {
        if (debugToken.isNullOrEmpty()) {
          Log.w(TAG, "No debug token found in Intent extra.")
        }
        FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
          DebugAppCheckProviderFactory.getInstance()
        )
        appCheckInstalled = true
        Log.d(TAG, "DebugAppCheckProviderFactory installed.")
      } else {
        val resId =
          appCtx.resources.getIdentifier(RECAPTCHA_SITE_KEY_RES, "string", appCtx.packageName)
        if (resId != 0) {
          val siteKey = appCtx.getString(resId)
          if (siteKey.isNotBlank()) {
            FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
              RecaptchaAppCheckProviderFactory.getInstance(siteKey)
            )
            appCheckInstalled = true
            Log.d(TAG, "RecaptchaAppCheckProviderFactory installed.")
          } else {
            Log.e(TAG, "recaptcha_site_key resource string is blank.")
          }
        } else {
          Log.e(TAG, "recaptcha_site_key string resource not found in package.")
        }
      }
    }
    FirebaseApp.getApps(appCtx).isNotEmpty()
  } catch (e: Exception) {
    Log.e(TAG, "Failed to initialize Firebase App Check", e)
    runCatching { FirebaseApp.getApps(appCtx).isNotEmpty() }.getOrDefault(false)
  }
}
