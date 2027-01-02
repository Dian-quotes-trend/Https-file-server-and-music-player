package com.example

import android.app.Activity
import android.app.Application
import android.content.BroadcastReceiver
import android.content.ComponentCallbacks2
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Bundle
import com.example.lanfilebox.StorageVolumeRegistry
import com.example.lanfilebox.ThumbnailManager
import com.example.lanfilebox.TrustedWifiSyncManager
import com.example.lanfilebox.hub.HubSessionLockManager
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class LanFileBoxApp : Application() {

  private val screenLockReceiver =
    object : BroadcastReceiver() {
      override fun onReceive(context: Context?, intent: Intent?) {
        val ctx = context?.applicationContext ?: this@LanFileBoxApp
        when (intent?.action) {
          Intent.ACTION_SCREEN_OFF -> HubSessionLockManager.onScreenOff(ctx)
          Intent.ACTION_SCREEN_ON -> {
            val epoch = runCatching { ServerPreferences(ctx).getAuthEpoch() }.getOrDefault(1L)
            HubSessionLockManager.onScreenOn(ctx, epoch)
          }
        }
      }
    }

  override fun onCreate() {
    super.onCreate()
    // Initialize FirebaseApp without installing App Check here; MainActivity.onCreate installs App Check with the launch Intent.
    ensureFirebaseAppInitialized(this)
    com.example.lanfilebox.cloud.BillingConfigManager.init(this)
    StorageVolumeRegistry.init(this)
    com.example.lanfilebox.AudioFeedbackManager.init(this)
    com.example.lanfilebox.AppUpgradeManager.init(this)
    TrustedWifiMonitor.syncWithPrefs(this)
    TrustedWifiSyncManager.init(this)
    runCatching {
      val filter =
        IntentFilter().apply {
          addAction(Intent.ACTION_SCREEN_OFF)
          addAction(Intent.ACTION_SCREEN_ON)
        }
      registerReceiver(screenLockReceiver, filter)
    }
    registerActivityLifecycleCallbacks(
      object : ActivityLifecycleCallbacks {
        override fun onActivityStarted(activity: Activity) {
          startedActivityCount.incrementAndGet()
        }

        override fun onActivityStopped(activity: Activity) {
          val updated = startedActivityCount.decrementAndGet()
          if (updated < 0) startedActivityCount.set(0)
        }

        override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
        override fun onActivityResumed(activity: Activity) = Unit
        override fun onActivityPaused(activity: Activity) = Unit
        override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
        override fun onActivityDestroyed(activity: Activity) = Unit
      }
    )
  }

  @Suppress("DEPRECATION")
  override fun onTrimMemory(level: Int) {
    super.onTrimMemory(level)
    if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) {
      _trimMemoryGeneration.value = _trimMemoryGeneration.value + 1L
      Thread {
        runCatching { ThumbnailManager.trimForMemoryPressure(cacheDir) }
      }.start()
    }
  }

  companion object {
    private val startedActivityCount = AtomicInteger(0)
    private val _trimMemoryGeneration = MutableStateFlow(0L)
    val trimMemoryGeneration: StateFlow<Long> = _trimMemoryGeneration.asStateFlow()

    val isInForeground: Boolean
      get() = startedActivityCount.get() > 0
  }
}
