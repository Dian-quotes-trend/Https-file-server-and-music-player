package com.example

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.annotation.RequiresApi

@RequiresApi(Build.VERSION_CODES.N)
class ServerToggleTileService : TileService() {
  override fun onStartListening() {
    super.onStartListening()
    refreshTile()
  }

  override fun onClick() {
    super.onClick()
    val prefs = ServerPreferences(applicationContext)
    val running = ServerRuntimeBus.state.value.status == ServerStatus.RUNNING
    if (running) {
      prefs.setStoppedManuallyOnTrustedWifi(true)
      HttpFileServerService.stopService(applicationContext)
    } else {
      prefs.setStoppedManuallyOnTrustedWifi(false)
      HttpFileServerService.startService(applicationContext)
    }
    refreshTile()
  }

  private fun refreshTile() {
    val tile = qsTile ?: return
    val runtime = ServerRuntimeBus.state.value
    val running = runtime.status == ServerStatus.RUNNING
    tile.label = getString(R.string.tile_server_label)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      tile.subtitle =
        if (running) {
          ":${runtime.port}"
        } else {
          getString(R.string.tile_server_off)
        }
    }
    tile.state = if (running) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
    tile.updateTile()
  }
}

@RequiresApi(Build.VERSION_CODES.N)
class ServerHubTileService : TileService() {
  override fun onStartListening() {
    super.onStartListening()
    val tile = qsTile ?: return
    val runtime = ServerRuntimeBus.state.value
    tile.label = getString(R.string.tile_hub_label)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      tile.subtitle =
        if (runtime.status == ServerStatus.RUNNING) getString(R.string.tile_hub_ready)
        else getString(R.string.tile_server_off)
    }
    tile.state = if (runtime.status == ServerStatus.RUNNING) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
    tile.updateTile()
  }

  @SuppressLint("StartActivityAndCollapseDeprecated")
  override fun onClick() {
    super.onClick()
    val intent =
      Intent(applicationContext, ServerHubActivity::class.java).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
      }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
      val pi = PendingIntent.getActivity(
        applicationContext,
        9204,
        intent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )
      startActivityAndCollapse(pi)
    } else {
      @Suppress("DEPRECATION")
      startActivityAndCollapse(intent)
    }
  }
}
