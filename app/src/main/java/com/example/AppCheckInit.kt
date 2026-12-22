package com.example

import android.content.Context
import android.content.Intent
import android.util.Log
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.recaptcha.RecaptchaAppCheckProviderFactory

private const val TAG = "AppCheckInit"

private const val DEBUG_TOKEN_EXTRA = "FIREBASE_APPCHECK_DEBUG_TOKEN"
private const val DEBUG_STORE_PREFIX = "com.google.firebase.appcheck.debug.store."
private const val DEBUG_SECRET_KEY = "com.google.firebase.appcheck.debug.DEBUG_SECRET"
private const val RECAPTCHA_SITE_KEY_RES = "recaptcha_site_key"

@Volatile private var appCheckInstalled = false
@Volatile private var lastFirebaseInitError: String = ""

data class FirebaseInitDiagnostic(
  val firebaseInitialized: Boolean,
  val appCheckInstalled: Boolean,
  val hasGoogleServicesResources: Boolean,
  val projectId: String,
  val statusLabel: String,
  val errorDetail: String,
)

fun isAppCheckInstalled(): Boolean = appCheckInstalled

private fun readStringResource(context: Context, name: String): String {
  val resId = context.resources.getIdentifier(name, "string", context.packageName)
  if (resId == 0) return ""
  return runCatching { context.getString(resId).trim() }.getOrDefault("")
}

private fun buildOptionsFromResources(context: Context): FirebaseOptions? {
  val appId = readStringResource(context, "google_app_id")
  val apiKey = readStringResource(context, "google_api_key")
  val projectId = readStringResource(context, "project_id")
  if (appId.isEmpty() || apiKey.isEmpty() || projectId.isEmpty()) {
    return null
  }
  val builder =
    FirebaseOptions.Builder()
      .setApplicationId(appId)
      .setApiKey(apiKey)
      .setProjectId(projectId)
  val senderId = readStringResource(context, "gcm_defaultSenderId")
  if (senderId.isNotEmpty()) {
    builder.setGcmSenderId(senderId)
  }
  val bucket = readStringResource(context, "google_storage_bucket")
  if (bucket.isNotEmpty()) {
    builder.setStorageBucket(bucket)
  }
  return builder.build()
}

fun getFirebaseInitDiagnostic(context: Context): FirebaseInitDiagnostic {
  val appCtx = context.applicationContext ?: context
  val appId = readStringResource(appCtx, "google_app_id")
  val apiKey = readStringResource(appCtx, "google_api_key")
  val projectId = readStringResource(appCtx, "project_id")
  val hasRes = appId.isNotEmpty() && apiKey.isNotEmpty() && projectId.isNotEmpty()
  val initialized = runCatching { FirebaseApp.getApps(appCtx).isNotEmpty() }.getOrDefault(false)
  val errorDetail =
    when {
      initialized && appCheckInstalled -> ""
      !hasRes ->
        "This APK was built without app/google-services.json resources (missing google_app_id/api_key/project_id). Push app/google-services.json and install the freshly built APK."
      lastFirebaseInitError.isNotBlank() -> lastFirebaseInitError
      !initialized ->
        "FirebaseApp did not initialize yet. Restart LAN FileBox or reinstall the latest APK."
      !appCheckInstalled ->
        if (BuildConfig.DEBUG) "Open LAN FileBox once so App Check initializes with the launch intent."
        else "App Check release key (recaptcha_site_key) is missing or blank in this build."
      else -> ""
    }
  val statusLabel =
    when {
      initialized && appCheckInstalled -> "Ready"
      !hasRes -> "Missing Config"
      !initialized -> "Not Initialized"
      !appCheckInstalled -> "App Check Pending"
      else -> "Ready"
    }
  return FirebaseInitDiagnostic(
    firebaseInitialized = initialized,
    appCheckInstalled = appCheckInstalled,
    hasGoogleServicesResources = hasRes,
    projectId = projectId,
    statusLabel = statusLabel,
    errorDetail = errorDetail,
  )
}

fun ensureFirebaseAppInitialized(context: Context): Boolean {
  val appCtx = context.applicationContext ?: context
  return try {
    if (FirebaseApp.getApps(appCtx).isEmpty()) {
      var initialized = FirebaseApp.initializeApp(appCtx)
      if (initialized == null) {
        val fallbackOptions = buildOptionsFromResources(appCtx)
        if (fallbackOptions != null) {
          initialized = FirebaseApp.initializeApp(appCtx, fallbackOptions)
        }
      }
      if (initialized == null) {
        val msg =
          if (readStringResource(appCtx, "google_app_id").isEmpty()) {
            "This APK was built without app/google-services.json resources. Rebuild with app/google-services.json included and reinstall."
          } else {
            "FirebaseApp.initializeApp returned null despite bundled resources. Restart LAN FileBox."
          }
        lastFirebaseInitError = msg
        Log.e(TAG, msg)
        return false
      }
    }
    if (FirebaseApp.getApps(appCtx).isNotEmpty()) {
      lastFirebaseInitError = ""
      true
    } else {
      lastFirebaseInitError = "FirebaseApp list remained empty after initialization."
      false
    }
  } catch (e: Exception) {
    lastFirebaseInitError = e.localizedMessage ?: "Failed to initialize FirebaseApp."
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
        lastFirebaseInitError = ""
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
            lastFirebaseInitError = ""
            Log.d(TAG, "RecaptchaAppCheckProviderFactory installed.")
          } else {
            lastFirebaseInitError = "recaptcha_site_key resource string is blank."
            Log.e(TAG, lastFirebaseInitError)
          }
        } else {
          lastFirebaseInitError = "recaptcha_site_key string resource not found in package."
          Log.e(TAG, lastFirebaseInitError)
        }
      }
    }
    FirebaseApp.getApps(appCtx).isNotEmpty()
  } catch (e: Exception) {
    lastFirebaseInitError = e.localizedMessage ?: "Failed to initialize Firebase App Check."
    Log.e(TAG, "Failed to initialize Firebase App Check", e)
    runCatching { FirebaseApp.getApps(appCtx).isNotEmpty() }.getOrDefault(false)
  }
}
