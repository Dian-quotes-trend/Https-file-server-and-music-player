package com.example

import android.app.Application
import com.example.lanfilebox.StorageVolumeRegistry

class LanFileBoxApp : Application() {
  override fun onCreate() {
    super.onCreate()
    // Initialize FirebaseApp without installing App Check here; MainActivity.onCreate installs App Check with the launch Intent.
    ensureFirebaseAppInitialized(this)
    StorageVolumeRegistry.init(this)
  }
}
