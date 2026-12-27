package com.example

import android.app.Activity
import android.app.Application
import android.os.Bundle
import com.example.lanfilebox.StorageVolumeRegistry
import java.util.concurrent.atomic.AtomicInteger

class LanFileBoxApp : Application() {

  override fun onCreate() {
    super.onCreate()
    // Initialize FirebaseApp without installing App Check here; MainActivity.onCreate installs App Check with the launch Intent.
    ensureFirebaseAppInitialized(this)
    StorageVolumeRegistry.init(this)
    TrustedWifiMonitor.syncWithPrefs(this)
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

  companion object {
    private val startedActivityCount = AtomicInteger(0)

    val isInForeground: Boolean
      get() = startedActivityCount.get() > 0
  }
}
