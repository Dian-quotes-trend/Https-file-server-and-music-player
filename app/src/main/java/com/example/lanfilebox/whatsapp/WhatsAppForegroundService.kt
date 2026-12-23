package com.example.lanfilebox.whatsapp

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.Network
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R

/**
 * Dedicated single-instance foreground service hosting the embedded local wa-toolkit
 * Node.js engine and SSE event client while Android permits background execution.
 */
class WhatsAppForegroundService : Service() {

  companion object {
    private const val CHANNEL_ID = "wa_engine_channel"
    private const val NOTIFICATION_ID = 4202
    private const val ACTION_START = "com.example.lanfilebox.WA_START"
    private const val ACTION_STOP = "com.example.lanfilebox.WA_STOP"

    @Volatile private var instanceRunning = false

    fun startService(context: Context) {
      val intent = Intent(context, WhatsAppForegroundService::class.java).apply {
        action = ACTION_START
      }
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        context.startForegroundService(intent)
      } else {
        context.startService(intent)
      }
    }

    fun stopService(context: Context) {
      val intent = Intent(context, WhatsAppForegroundService::class.java).apply {
        action = ACTION_STOP
      }
      context.startService(intent)
    }

    fun isRunning(): Boolean = instanceRunning
  }

  private var networkCallback: ConnectivityManager.NetworkCallback? = null

  override fun onBind(intent: Intent?): IBinder? = null

  override fun onCreate() {
    super.onCreate()
    createChannel()
  }

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    if (intent?.action == ACTION_STOP) {
      shutdownEngine()
      stopSelf()
      return START_NOT_STICKY
    }

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
      startForeground(
        NOTIFICATION_ID,
        buildNotification("Checking embedded WhatsApp engine…"),
        ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
      )
    } else {
      startForeground(NOTIFICATION_ID, buildNotification("Checking embedded WhatsApp engine…"))
    }

    if (!instanceRunning) {
      instanceRunning = true
      registerNetworkWatcher()
      bootEngine()
    }
    return START_STICKY
  }

  private fun bootEngine() {
    WhatsAppKeystoreManager.ensureStorageLayout(applicationContext)
    val check = WhatsAppNodeBridge.inspectRuntime(applicationContext)
    if (!check.available) {
      WhatsAppApiClient.updateEngineState {
        it.copy(
          engineState = "runtime_missing",
          runtimeAvailable = false,
          runtimeMessage = check.detailMessage,
          lastError = check.detailMessage,
        )
      }
      WhatsAppEngineManager.syncRuntimeStatusFromService("runtime_missing", check.detailMessage)
      updateNotification("WhatsApp runtime not installed (setup required)")
      return
    }

    val port = WhatsAppKeystoreManager.getLoopbackPort(applicationContext)
    val apiKey = WhatsAppKeystoreManager.getOrCreateApiKey(applicationContext)
    WhatsAppApiClient.updateEngineState {
      it.copy(
        engineState = "starting",
        runtimeAvailable = true,
        runtimeMessage = check.detailMessage,
        startedAtMs = System.currentTimeMillis(),
        lastError = "",
      )
    }
    WhatsAppEngineManager.syncRuntimeStatusFromService("starting", "")
    val (ok, msg) = WhatsAppNodeBridge.launchIfAvailable(applicationContext, port, apiKey)
    if (!ok) {
      WhatsAppApiClient.updateEngineState {
        it.copy(engineState = "error", lastError = msg)
      }
      WhatsAppEngineManager.syncRuntimeStatusFromService("error", msg)
      updateNotification("WhatsApp engine error")
      return
    }

    Thread(
      {
        var ready = false
        for (i in 0 until 20) {
          if (!instanceRunning) return@Thread
          if (WhatsAppApiClient.checkHealth(applicationContext)) {
            ready = true
            break
          }
          try {
            Thread.sleep(500L)
          } catch (_: InterruptedException) {
            return@Thread
          }
        }
        if (ready && instanceRunning) {
          WhatsAppApiClient.fetchStatus(applicationContext)
          WhatsAppApiClient.startSse(applicationContext)
          WhatsAppEngineManager.syncRuntimeStatusFromService("running", "")
          updateNotification("Local WhatsApp engine active on 127.0.0.1:$port")
        } else if (instanceRunning) {
          val err = "Local API health check timed out on 127.0.0.1:$port."
          WhatsAppApiClient.updateEngineState {
            it.copy(engineState = "error", lastError = err)
          }
          WhatsAppEngineManager.syncRuntimeStatusFromService("error", err)
          updateNotification("WhatsApp engine health check failed")
        }
      },
      "wa-health-wait",
    ).start()
  }

  private fun registerNetworkWatcher() {
    val cm = getSystemService(ConnectivityManager::class.java) ?: return
    val cb =
      object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
          if (instanceRunning && WhatsAppApiClient.state.value.engineState == "running") {
            Thread { WhatsAppApiClient.fetchStatus(applicationContext) }.start()
          }
        }
      }
    runCatching { cm.registerDefaultNetworkCallback(cb) }
    networkCallback = cb
  }

  private fun unregisterNetworkWatcher() {
    val cb = networkCallback ?: return
    val cm = getSystemService(ConnectivityManager::class.java)
    runCatching { cm?.unregisterNetworkCallback(cb) }
    networkCallback = null
  }

  private fun shutdownEngine() {
    instanceRunning = false
    unregisterNetworkWatcher()
    WhatsAppApiClient.stopSse()
    if (WhatsAppNodeBridge.isNodeProcessLaunched()) {
      Thread({ runCatching { WhatsAppApiClient.pauseEngine(applicationContext) } }, "wa-pause").start()
    }
    WhatsAppApiClient.updateEngineState {
      it.copy(
        engineState = "stopped",
        sseConnected = false,
      )
    }
    WhatsAppEngineManager.syncRuntimeStatusFromService("stopped", "")
  }

  override fun onDestroy() {
    shutdownEngine()
    super.onDestroy()
  }

  private fun createChannel() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val nm = getSystemService(NotificationManager::class.java) ?: return
      val ch = NotificationChannel(
        CHANNEL_ID,
        "Local WhatsApp Engine",
        NotificationManager.IMPORTANCE_LOW,
      )
      ch.description = "Runs the local embedded WhatsApp personal-chat engine on 127.0.0.1"
      nm.createNotificationChannel(ch)
    }
  }

  private fun updateNotification(text: String) {
    val nm = getSystemService(NotificationManager::class.java) ?: return
    nm.notify(NOTIFICATION_ID, buildNotification(text))
  }

  private fun buildNotification(text: String): Notification {
    val pi =
      PendingIntent.getActivity(
        this,
        0,
        Intent(this, MainActivity::class.java),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
      )
    return NotificationCompat.Builder(this, CHANNEL_ID)
      .setSmallIcon(R.mipmap.ic_launcher)
      .setContentTitle("LAN FileBox • WhatsApp")
      .setContentText(text)
      .setOngoing(true)
      .setContentIntent(pi)
      .build()
  }
}
