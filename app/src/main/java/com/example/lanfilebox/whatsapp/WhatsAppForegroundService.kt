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
    private val bootInProgress = java.util.concurrent.atomic.AtomicBoolean(false)

    fun startService(context: Context): Pair<Boolean, String> {
      val appCtx = context.applicationContext
      WhatsAppStartupDiagnostics.markStage(appCtx, StartupStage.FGS_START_REQUESTED)
      val intent = Intent(appCtx, WhatsAppForegroundService::class.java).apply {
        action = ACTION_START
      }
      return try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
          appCtx.startForegroundService(intent)
        } else {
          appCtx.startService(intent)
        }
        true to "Foreground service start requested."
      } catch (t: Throwable) {
        val msg = "Could not start WhatsApp foreground service (${t.javaClass.simpleName}): ${t.message ?: "blocked by Android"}"
        WhatsAppStartupDiagnostics.recordHandledFailure(appCtx, StartupStage.FGS_START_REQUESTED, msg, t)
        false to msg
      }
    }

    fun stopService(context: Context) {
      val appCtx = context.applicationContext
      val intent = Intent(appCtx, WhatsAppForegroundService::class.java).apply {
        action = ACTION_STOP
      }
      runCatching { appCtx.startService(intent) }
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

    WhatsAppStartupDiagnostics.markStage(applicationContext, StartupStage.FGS_ON_START_COMMAND)
    val fgOk =
      runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
          startForeground(
            NOTIFICATION_ID,
            buildNotification("Checking embedded WhatsApp engine…"),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
          )
        } else {
          startForeground(NOTIFICATION_ID, buildNotification("Checking embedded WhatsApp engine…"))
        }
      }
    if (fgOk.isFailure) {
      val err = fgOk.exceptionOrNull()
      val msg = "startForeground() failed (${err?.javaClass?.simpleName}): ${err?.message ?: "unknown error"}"
      WhatsAppStartupDiagnostics.recordHandledFailure(applicationContext, StartupStage.FGS_ON_START_COMMAND, msg, err)
      WhatsAppEngineManager.refreshCrashReportFromService(applicationContext)
      WhatsAppApiClient.updateEngineState {
        it.copy(engineState = "error", lastError = msg)
      }
      WhatsAppEngineManager.syncRuntimeStatusFromService("error", msg)
      instanceRunning = false
      stopSelf()
      return START_NOT_STICKY
    }
    WhatsAppStartupDiagnostics.markStage(applicationContext, StartupStage.FGS_START_FOREGROUND_OK)

    if (!instanceRunning) {
      instanceRunning = true
      registerNetworkWatcher()
      if (bootInProgress.compareAndSet(false, true)) {
        val appCtx = applicationContext
        val bootThread =
          Thread(
            {
              try {
                bootEngine()
              } catch (t: Throwable) {
                val msg = "WhatsApp boot failed (${t.javaClass.simpleName}): ${t.message ?: "unknown error"}"
                WhatsAppStartupDiagnostics.recordHandledFailure(appCtx, StartupStage.BOOT_ENGINE_BEGIN, msg, t)
                WhatsAppEngineManager.refreshCrashReportFromService(appCtx)
                WhatsAppApiClient.updateEngineState {
                  it.copy(engineState = "error", lastError = msg)
                }
                WhatsAppEngineManager.syncRuntimeStatusFromService("error", msg)
                runCatching { updateNotification("WhatsApp engine error") }
                instanceRunning = false
                runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
                stopSelf()
              } finally {
                bootInProgress.set(false)
              }
            },
            "wa-engine-boot",
          )
        bootThread.isDaemon = true
        bootThread.start()
      }
    }
    // Never use START_STICKY: prevents Android from crash-looping a failing embedded runtime.
    return START_NOT_STICKY
  }

  private fun bootEngine() {
    if (!instanceRunning) return
    WhatsAppStartupDiagnostics.markStage(applicationContext, StartupStage.BOOT_ENGINE_BEGIN)
    WhatsAppKeystoreManager.ensureStorageLayout(applicationContext)
    val check = WhatsAppNodeBridge.inspectRuntime(applicationContext)
    if (!check.available) {
      WhatsAppStartupDiagnostics.recordHandledFailure(applicationContext, StartupStage.RUNTIME_INSPECT_OK, check.detailMessage)
      WhatsAppApiClient.updateEngineState {
        it.copy(
          engineState = "runtime_missing",
          runtimeAvailable = false,
          runtimeMessage = check.detailMessage,
          lastError = check.detailMessage,
        )
      }
      WhatsAppEngineManager.syncRuntimeStatusFromService("runtime_missing", check.detailMessage)
      runCatching { updateNotification("WhatsApp runtime not installed (setup required)") }
      instanceRunning = false
      runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
      stopSelf()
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
      runCatching { updateNotification("WhatsApp engine error") }
      instanceRunning = false
      runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
      stopSelf()
      return
    }

    WhatsAppStartupDiagnostics.markStage(applicationContext, StartupStage.HEALTH_CHECK_BEGIN, "127.0.0.1:$port")
    val waitThread =
      Thread(
        {
          try {
            var ready = false
            var exitedEarly = false
            for (i in 0 until 30) {
              if (!instanceRunning) return@Thread
              if (WhatsAppApiClient.checkHealth(applicationContext)) {
                ready = true
                break
              }
              if (i >= 2 && !WhatsAppNodeBridge.isEngineThreadActive()) {
                exitedEarly = true
                break
              }
              try {
                Thread.sleep(500L)
              } catch (_: InterruptedException) {
                return@Thread
              }
            }
            if (ready && instanceRunning) {
              WhatsAppStartupDiagnostics.markHealthy(applicationContext)
              runCatching { WhatsAppApiClient.fetchStatus(applicationContext) }
              runCatching { WhatsAppApiClient.startSse(applicationContext) }
              WhatsAppEngineManager.syncRuntimeStatusFromService("running", "")
              runCatching { updateNotification("Local WhatsApp engine active on 127.0.0.1:$port") }
            } else if (exitedEarly && instanceRunning) {
              val err =
                WhatsAppApiClient.state.value.lastError.ifBlank {
                  WhatsAppStartupDiagnostics.readJsLastErrorSummary(applicationContext).ifBlank {
                    "Embedded Node.js exited before the local API became ready on 127.0.0.1:$port."
                  }
                }
              WhatsAppApiClient.updateEngineState { it.copy(engineState = "error", lastError = err) }
              WhatsAppEngineManager.syncRuntimeStatusFromService("error", err)
              runCatching { updateNotification("WhatsApp engine exited during startup") }
              instanceRunning = false
              runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
              stopSelf()
            } else if (instanceRunning) {
              val jsErr = WhatsAppStartupDiagnostics.readJsLastErrorSummary(applicationContext)
              val err =
                if (jsErr.isNotBlank()) {
                  "Local API health check timed out on 127.0.0.1:$port. Last JS error: $jsErr"
                } else {
                  "Local API health check timed out on 127.0.0.1:$port."
                }
              WhatsAppStartupDiagnostics.recordHandledFailure(applicationContext, StartupStage.HEALTH_CHECK_TIMEOUT, err)
              WhatsAppEngineManager.refreshCrashReportFromService(applicationContext)
              WhatsAppApiClient.updateEngineState {
                it.copy(engineState = "error", lastError = err)
              }
              WhatsAppEngineManager.syncRuntimeStatusFromService("error", err)
              runCatching { updateNotification("WhatsApp engine health check failed") }
            }
          } catch (t: Throwable) {
            val msg = "Health check watcher error (${t.javaClass.simpleName}): ${t.message ?: "unknown"}"
            WhatsAppStartupDiagnostics.recordHandledFailure(applicationContext, StartupStage.HEALTH_CHECK_BEGIN, msg, t)
            WhatsAppEngineManager.refreshCrashReportFromService(applicationContext)
            WhatsAppApiClient.updateEngineState { it.copy(engineState = "error", lastError = msg) }
            WhatsAppEngineManager.syncRuntimeStatusFromService("error", msg)
          }
        },
        "wa-health-wait",
      )
    waitThread.isDaemon = true
    waitThread.start()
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
    bootInProgress.set(false)
    unregisterNetworkWatcher()
    WhatsAppApiClient.stopSse()
    if (WhatsAppNodeBridge.isNodeProcessLaunched()) {
      Thread({ runCatching { WhatsAppApiClient.pauseEngine(applicationContext) } }, "wa-pause").start()
    }
    WhatsAppStartupDiagnostics.markStopped(applicationContext)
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
