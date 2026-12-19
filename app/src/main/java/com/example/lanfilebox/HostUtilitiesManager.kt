package com.example.lanfilebox

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.ImageFormat
import android.media.AudioManager
import android.hardware.camera2.CameraAccessException
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.TotalCaptureResult
import android.media.AudioAttributes
import android.media.ImageReader
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Size
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.HttpFileServerService
import com.example.MainActivity
import com.example.R
import com.example.ServerPreferences
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class HostUtilitiesStatus(
  val torchSupported: Boolean = false,
  val torchOn: Boolean = false,
  val ringing: Boolean = false,
  val ttsReady: Boolean = false,
  val ttsSpeaking: Boolean = false,
  val clipboardText: String = "",
  val clipboardNote: String = "",
  val lastSnapshotName: String = "",
  val lastSnapshotPath: String = "",
  val cameraAvailable: Boolean = false,
  val cameraPermissionGranted: Boolean = false,
  val mediaVolumePercent: Int = 50,
  val ringVolumePercent: Int = 50,
  val alarmVolumePercent: Int = 50,
  val ringerMode: String = "normal",
  val dndPolicyGranted: Boolean = true,
  val keepScreenAwake: Boolean = false,
  val activeAlertTitle: String = "",
  val activeAlertMessage: String = "",
  val activeAlertTime: String = "",
  val lastMessage: String = "",
  val lastError: String = "",
)

object HostUtilitiesManager {

  private const val RING_AUTO_STOP_MS = 30_000L
  private const val ALERT_CHANNEL_ID = "lan_filebox_alerts_channel"
  private const val ALERT_NOTIFICATION_ID = 4081

  private val lock = Any()
  private val cameraCaptureLock = Any()
  private val mainHandler = Handler(Looper.getMainLooper())

  private var initialized = false
  private var torchCameraId: String? = null
  private var torchSupported = false
  private var torchOn = false
  private var torchCallbackRegistered = false

  private var ringPlayer: MediaPlayer? = null
  private var ringing = false
  private var ringStopRunnable: Runnable? = null

  private var ttsInstance: TextToSpeech? = null
  private var ttsReady = false
  private var ttsSpeaking = false
  private var ttsInitStarted = false
  private var pendingTtsText: String? = null

  private var cachedClipboardText: String = ""
  private var clipboardNote: String = ""
  private var lastSnapshotName: String = ""
  private var lastSnapshotPath: String = ""
  private var activeAlertTitle: String = ""
  private var activeAlertMessage: String = ""
  private var activeAlertTime: String = ""
  private var lastMessage: String = ""
  private var lastError: String = ""

  private val _statusState = MutableStateFlow(HostUtilitiesStatus())
  val statusState: StateFlow<HostUtilitiesStatus> = _statusState.asStateFlow()

  private val torchCallback =
    object : CameraManager.TorchCallback() {
      override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
        synchronized(lock) {
          if (torchCameraId == null || torchCameraId == cameraId) {
            torchOn = enabled
            publishLocked(appContextRef)
          }
        }
      }

      override fun onTorchModeUnavailable(cameraId: String) {
        synchronized(lock) {
          if (torchCameraId == cameraId) {
            torchOn = false
            publishLocked(appContextRef)
          }
        }
      }
    }

  private var appContextRef: Context? = null

  fun init(context: Context) {
    val appCtx = context.applicationContext
    synchronized(lock) {
      appContextRef = appCtx
      if (!initialized) {
        initialized = true
        detectHardwareLocked(appCtx)
      }
      if (!torchCallbackRegistered) {
        val cm = appCtx.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
        if (cm != null) {
          runCatching {
            cm.registerTorchCallback(torchCallback, mainHandler)
            torchCallbackRegistered = true
          }
        }
      }
      publishLocked(appCtx)
    }
  }

  fun release() {
    synchronized(lock) {
      stopRingLocked()
      if (torchOn && torchCameraId != null) {
        val ctx = appContextRef
        val cm = ctx?.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
        runCatching { torchCameraId?.let { cm?.setTorchMode(it, false) } }
        torchOn = false
      }
      if (torchCallbackRegistered) {
        val cm = appContextRef?.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
        runCatching { cm?.unregisterTorchCallback(torchCallback) }
        torchCallbackRegistered = false
      }
      runCatching { ttsInstance?.stop() }
      runCatching { ttsInstance?.shutdown() }
      ttsInstance = null
      ttsReady = false
      ttsSpeaking = false
      ttsInitStarted = false
      pendingTtsText = null
      publishLocked(appContextRef)
    }
  }

  fun getStatusJson(context: Context): String {
    init(context)
    synchronized(lock) {
      val st = buildStatusLocked(context.applicationContext)
      _statusState.value = st
      return toJson(st, ok = true)
    }
  }

  fun toggleTorch(context: Context, desired: Boolean? = null): Pair<Int, String> {
    init(context)
    val appCtx = context.applicationContext
    val camId: String?
    val nextState: Boolean
    synchronized(lock) {
      detectHardwareLocked(appCtx)
      camId = torchCameraId
      if (!torchSupported || camId == null) {
        lastError = "Flashlight hardware not available on this host device."
        val st = buildStatusLocked(appCtx)
        _statusState.value = st
        return 400 to toJson(st, ok = false)
      }
      nextState = desired ?: !torchOn
    }

    val cm = appCtx.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
    if (cm == null) {
      synchronized(lock) {
        lastError = "Camera service unavailable."
        val st = buildStatusLocked(appCtx)
        _statusState.value = st
        return 500 to toJson(st, ok = false)
      }
    }

    val resolvedCamId = camId ?: return 400 to toJson(HostUtilitiesStatus(), ok = false)
    return try {
      cm.setTorchMode(resolvedCamId, nextState)
      synchronized(lock) {
        torchOn = nextState
        lastError = ""
        lastMessage = if (nextState) "Host flashlight turned ON" else "Host flashlight turned OFF"
        val st = buildStatusLocked(appCtx)
        _statusState.value = st
        200 to toJson(st, ok = true)
      }
    } catch (e: Exception) {
      synchronized(lock) {
        lastError = "Unable to toggle flashlight: ${e.message ?: "hardware busy"}"
        val st = buildStatusLocked(appCtx)
        _statusState.value = st
        500 to toJson(st, ok = false)
      }
    }
  }

  fun toggleRing(context: Context, desired: Boolean? = null): Pair<Int, String> {
    init(context)
    val appCtx = context.applicationContext
    synchronized(lock) {
      val nextRing = desired ?: !ringing
      if (!nextRing) {
        stopRingLocked()
        lastError = ""
        lastMessage = "Host ring alert stopped"
        val st = buildStatusLocked(appCtx)
        _statusState.value = st
        return 200 to toJson(st, ok = true)
      }

      stopRingLocked()
      val uri =
        RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
          ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
          ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)

      if (uri == null) {
        lastError = "No default alert ringtone configured on host."
        val st = buildStatusLocked(appCtx)
        _statusState.value = st
        return 404 to toJson(st, ok = false)
      }

      val mp = MediaPlayer()
      return try {
        mp.setAudioAttributes(
          AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        )
        mp.setDataSource(appCtx, uri)
        mp.isLooping = true
        mp.prepare()
        mp.start()
        ringPlayer = mp
        ringing = true
        lastError = ""
        lastMessage = "Ringing host device (auto-stops in 30s)"
        val stopTask = Runnable {
          synchronized(lock) {
            if (ringing) {
              stopRingLocked()
              lastMessage = "Host ring alert timed out"
              publishLocked(appContextRef)
            }
          }
        }
        ringStopRunnable = stopTask
        mainHandler.postDelayed(stopTask, RING_AUTO_STOP_MS)
        val st = buildStatusLocked(appCtx)
        _statusState.value = st
        200 to toJson(st, ok = true)
      } catch (e: Exception) {
        runCatching { mp.release() }
        ringPlayer = null
        ringing = false
        lastError = "Could not start ring alert: ${e.message ?: "audio error"}"
        val st = buildStatusLocked(appCtx)
        _statusState.value = st
        500 to toJson(st, ok = false)
      }
    }
  }

  @Suppress("DEPRECATION")
  fun vibrate(context: Context): Pair<Int, String> {
    init(context)
    val appCtx = context.applicationContext
    val vibrator =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val vm = appCtx.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
        vm?.defaultVibrator
      } else {
        appCtx.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
      }

    if (vibrator == null || !vibrator.hasVibrator()) {
      synchronized(lock) {
        lastError = "Vibration motor not available on host device."
        val st = buildStatusLocked(appCtx)
        _statusState.value = st
        return 400 to toJson(st, ok = false)
      }
    }

    val pattern = longArrayOf(0L, 280L, 120L, 280L, 120L, 450L)
    runCatching {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        vibrator.vibrate(VibrationEffect.createWaveform(pattern, -1))
      } else {
        vibrator.vibrate(pattern, -1)
      }
    }.onFailure { err ->
      synchronized(lock) {
        lastError = "Vibration failed: ${err.message ?: "error"}"
        val st = buildStatusLocked(appCtx)
        _statusState.value = st
        return 500 to toJson(st, ok = false)
      }
    }

    synchronized(lock) {
      lastError = ""
      lastMessage = "Host device vibrated"
      val st = buildStatusLocked(appCtx)
      _statusState.value = st
      return 200 to toJson(st, ok = true)
    }
  }

  fun syncClipboardFromForeground(context: Context) {
    val appCtx = context.applicationContext
    if (Looper.myLooper() != Looper.getMainLooper()) {
      mainHandler.post { syncClipboardFromForeground(appCtx) }
      return
    }
    val text = readSystemClipboardOnMain(appCtx)
    if (text != null) {
      synchronized(lock) {
        cachedClipboardText = text
        clipboardNote = "Synced from host clipboard"
        publishLocked(appCtx)
      }
    }
  }

  fun getClipboardJson(context: Context): Pair<Int, String> {
    init(context)
    val appCtx = context.applicationContext
    val liveText = readSystemClipboardSync(appCtx)
    synchronized(lock) {
      if (liveText != null) {
        cachedClipboardText = liveText
        clipboardNote = "Live host clipboard"
      } else if (cachedClipboardText.isNotEmpty()) {
        if (clipboardNote.isEmpty()) {
          clipboardNote = "Showing last synced clipboard (open LAN FileBox on host to refresh)"
        }
      } else {
        clipboardNote = "Clipboard empty (Android restricts background reads until host app is open)"
      }
      lastError = ""
      val st = buildStatusLocked(appCtx)
      _statusState.value = st
      return 200 to toJson(st, ok = true)
    }
  }

  fun setClipboard(context: Context, text: String): Pair<Int, String> {
    init(context)
    val appCtx = context.applicationContext
    val ok = writeSystemClipboardSync(appCtx, text)
    synchronized(lock) {
      cachedClipboardText = text
      clipboardNote =
        if (ok) "Pushed to host clipboard"
        else "Saved in LAN FileBox buffer (host clipboard update delayed)"
      lastError = ""
      lastMessage = "Clipboard updated on host (${text.length} chars)"
      val st = buildStatusLocked(appCtx)
      _statusState.value = st
      return 200 to toJson(st, ok = true)
    }
  }

  fun speakText(context: Context, text: String, stopOnly: Boolean = false): Pair<Int, String> {
    init(context)
    val appCtx = context.applicationContext
    if (stopOnly) {
      mainHandler.post { runCatching { ttsInstance?.stop() } }
      synchronized(lock) {
        pendingTtsText = null
        ttsSpeaking = false
        lastError = ""
        lastMessage = "Host speech stopped"
        val st = buildStatusLocked(appCtx)
        _statusState.value = st
        return 200 to toJson(st, ok = true)
      }
    }

    val clean = text.trim().take(500)
    if (clean.isEmpty()) {
      synchronized(lock) {
        lastError = "Enter text to speak on host."
        val st = buildStatusLocked(appCtx)
        _statusState.value = st
        return 400 to toJson(st, ok = false)
      }
    }

    ensureTtsInitialized(appCtx)
    val readyNow: Boolean
    synchronized(lock) {
      readyNow = ttsReady
      if (!readyNow) {
        pendingTtsText = clean
      }
    }

    if (readyNow) {
      dispatchTtsSpeak(clean)
      synchronized(lock) {
        lastError = ""
        lastMessage = "Speaking on host: \"${clean.take(40)}\""
        val st = buildStatusLocked(appCtx)
        _statusState.value = st
        return 200 to toJson(st, ok = true)
      }
    }

    synchronized(lock) {
      ttsSpeaking = true
      lastError = ""
      lastMessage = "Initializing host speech engine…"
      val st = buildStatusLocked(appCtx)
      _statusState.value = st
      return 200 to toJson(st, ok = true)
    }
  }

  fun adjustStreamVolume(
    context: Context,
    streamName: String,
    delta: Int? = null,
    percent: Int? = null,
  ): Pair<Int, String> {
    init(context)
    val appCtx = context.applicationContext
    val am = appCtx.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    if (am == null) {
      synchronized(lock) {
        lastError = "Audio service unavailable."
        val st = buildStatusLocked(appCtx)
        _statusState.value = st
        return 500 to toJson(st, ok = false)
      }
    }

    val (streamType, displayLabel) =
      when (streamName.trim().lowercase(Locale.US)) {
        "ring", "ringtone" -> AudioManager.STREAM_RING to "Ringtone"
        "alarm" -> AudioManager.STREAM_ALARM to "Alarm"
        "media", "music", "" -> AudioManager.STREAM_MUSIC to "Media"
        else -> {
          synchronized(lock) {
            lastError = "Unsupported volume stream '$streamName'."
            val st = buildStatusLocked(appCtx)
            _statusState.value = st
            return 400 to toJson(st, ok = false)
          }
        }
      }

    if (am.isVolumeFixed) {
      synchronized(lock) {
        lastError = "Host device volume is fixed by hardware policy."
        val st = buildStatusLocked(appCtx)
        _statusState.value = st
        return 400 to toJson(st, ok = false)
      }
    }

    val minVol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) am.getStreamMinVolume(streamType) else 0
    val maxVol = am.getStreamMaxVolume(streamType).coerceAtLeast(1)
    val current = am.getStreamVolume(streamType)
    val target =
      when {
        percent != null -> {
          val clampedPct = percent.coerceIn(0, 100)
          minVol + Math.round(((maxVol - minVol) * clampedPct) / 100.0).toInt()
        }
        delta != null -> {
          val step = if (delta > 0) 1 else if (delta < 0) -1 else 0
          (current + step).coerceIn(minVol, maxVol)
        }
        else -> current
      }

    return try {
      am.setStreamVolume(streamType, target, 0)
      val pctNow = readStreamPercent(am, streamType)
      synchronized(lock) {
        lastError = ""
        lastMessage = "$displayLabel volume set to $pctNow%"
        val st = buildStatusLocked(appCtx)
        _statusState.value = st
        200 to toJson(st, ok = true)
      }
    } catch (e: SecurityException) {
      synchronized(lock) {
        lastError = "Grant Do Not Disturb Access in LAN FileBox to modify $displayLabel volume."
        val st = buildStatusLocked(appCtx)
        _statusState.value = st
        403 to toJson(st, ok = false)
      }
    } catch (e: Exception) {
      synchronized(lock) {
        lastError = "Could not adjust $displayLabel volume: ${e.message ?: "error"}"
        val st = buildStatusLocked(appCtx)
        _statusState.value = st
        500 to toJson(st, ok = false)
      }
    }
  }

  fun setRingerMode(context: Context, mode: String): Pair<Int, String> {
    init(context)
    val appCtx = context.applicationContext
    val am = appCtx.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    if (am == null) {
      synchronized(lock) {
        lastError = "Audio service unavailable."
        val st = buildStatusLocked(appCtx)
        _statusState.value = st
        return 500 to toJson(st, ok = false)
      }
    }

    val cleanMode = mode.trim().lowercase(Locale.US)
    val targetMode =
      when (cleanMode) {
        "normal" -> AudioManager.RINGER_MODE_NORMAL
        "vibrate" -> AudioManager.RINGER_MODE_VIBRATE
        "silent" -> AudioManager.RINGER_MODE_SILENT
        else -> {
          synchronized(lock) {
            lastError = "Unknown ringer mode '$mode'."
            val st = buildStatusLocked(appCtx)
            _statusState.value = st
            return 400 to toJson(st, ok = false)
          }
        }
      }

    val dndGranted = isDndPolicyGranted(appCtx)
    if (!dndGranted && targetMode == AudioManager.RINGER_MODE_SILENT) {
      synchronized(lock) {
        lastError = "Grant Do Not Disturb Access in LAN FileBox to switch Ringer Mode to Silent."
        val st = buildStatusLocked(appCtx)
        _statusState.value = st
        return 403 to toJson(st, ok = false)
      }
    }

    return try {
      am.ringerMode = targetMode
      val label =
        when (am.ringerMode) {
          AudioManager.RINGER_MODE_SILENT -> "Silent"
          AudioManager.RINGER_MODE_VIBRATE -> "Vibrate"
          else -> "Normal"
        }
      synchronized(lock) {
        lastError = ""
        lastMessage = "Host ringer mode set to $label"
        val st = buildStatusLocked(appCtx)
        _statusState.value = st
        200 to toJson(st, ok = true)
      }
    } catch (_: SecurityException) {
      synchronized(lock) {
        lastError = "Grant Do Not Disturb Access in LAN FileBox to change Ringer Mode."
        val st = buildStatusLocked(appCtx)
        _statusState.value = st
        403 to toJson(st, ok = false)
      }
    } catch (e: Exception) {
      synchronized(lock) {
        lastError = "Unable to set ringer mode: ${e.message ?: "error"}"
        val st = buildStatusLocked(appCtx)
        _statusState.value = st
        500 to toJson(st, ok = false)
      }
    }
  }

  fun applyVolumeProfile(context: Context, profile: String): Pair<Int, String> {
    init(context)
    val appCtx = context.applicationContext
    val am = appCtx.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    if (am == null) {
      synchronized(lock) {
        lastError = "Audio service unavailable."
        val st = buildStatusLocked(appCtx)
        _statusState.value = st
        return 500 to toJson(st, ok = false)
      }
    }

    val cleanProfile = profile.trim().lowercase(Locale.US)
    val mediaPct: Int
    val ringPct: Int
    val alarmPct: Int? // null keeps Alarm unchanged for safety on Mute
    val desiredRinger: Int
    val label: String

    when (cleanProfile) {
      "mute" -> {
        mediaPct = 0
        ringPct = 0
        alarmPct = null
        desiredRinger = AudioManager.RINGER_MODE_SILENT
        label = "Mute"
      }
      "night" -> {
        mediaPct = 20
        ringPct = 20
        alarmPct = 50
        desiredRinger = AudioManager.RINGER_MODE_NORMAL
        label = "Night"
      }
      "normal" -> {
        mediaPct = 55
        ringPct = 65
        alarmPct = 75
        desiredRinger = AudioManager.RINGER_MODE_NORMAL
        label = "Normal"
      }
      "loud" -> {
        mediaPct = 90
        ringPct = 100
        alarmPct = 100
        desiredRinger = AudioManager.RINGER_MODE_NORMAL
        label = "Loud"
      }
      else -> {
        synchronized(lock) {
          lastError = "Unknown volume profile '$profile'."
          val st = buildStatusLocked(appCtx)
          _statusState.value = st
          return 400 to toJson(st, ok = false)
        }
      }
    }

    if (am.isVolumeFixed) {
      synchronized(lock) {
        lastError = "Host device volume is fixed by hardware policy."
        val st = buildStatusLocked(appCtx)
        _statusState.value = st
        return 400 to toJson(st, ok = false)
      }
    }

    fun setStreamPercent(streamType: Int, pct: Int) {
      val minVol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) am.getStreamMinVolume(streamType) else 0
      val maxVol = am.getStreamMaxVolume(streamType).coerceAtLeast(1)
      val target = minVol + Math.round(((maxVol - minVol) * pct.coerceIn(0, 100)) / 100.0).toInt()
      am.setStreamVolume(streamType, target, 0)
    }

    val dndGranted = isDndPolicyGranted(appCtx)
    val notes = ArrayList<String>()

    runCatching { setStreamPercent(AudioManager.STREAM_MUSIC, mediaPct) }
    if (alarmPct != null) {
      runCatching { setStreamPercent(AudioManager.STREAM_ALARM, alarmPct) }
    }

    if (desiredRinger == AudioManager.RINGER_MODE_SILENT) {
      if (dndGranted) {
        runCatching { am.ringerMode = AudioManager.RINGER_MODE_SILENT }
        notes.add("Alarms kept unchanged")
      } else {
        runCatching { am.ringerMode = AudioManager.RINGER_MODE_VIBRATE }
        notes.add("Vibrate set (grant DND Access for full Silent); alarms unchanged")
      }
    } else {
      val ringerOk = runCatching { am.ringerMode = desiredRinger }.isSuccess
      if (!ringerOk) notes.add("Ringer mode locked by DND")
      val ringVolOk = runCatching { setStreamPercent(AudioManager.STREAM_RING, ringPct) }.isSuccess
      if (!ringVolOk && !dndGranted) notes.add("Grant DND Access to adjust Ringtone")
    }

    val summary =
      if (notes.isEmpty()) "Applied $label volume profile."
      else "Applied $label profile — ${notes.joinToString("; ")}."

    synchronized(lock) {
      lastError = ""
      lastMessage = summary
      val st = buildStatusLocked(appCtx)
      _statusState.value = st
      return 200 to toJson(st, ok = true)
    }
  }

  fun sendHostAlert(
    context: Context,
    title: String,
    message: String,
    clearOnly: Boolean = false,
  ): Pair<Int, String> {
    init(context)
    val appCtx = context.applicationContext
    val nm = appCtx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
    if (clearOnly) {
      runCatching { nm?.cancel(ALERT_NOTIFICATION_ID) }
      synchronized(lock) {
        activeAlertTitle = ""
        activeAlertMessage = ""
        activeAlertTime = ""
        lastError = ""
        lastMessage = "Host alert dismissed"
        val st = buildStatusLocked(appCtx)
        _statusState.value = st
        return 200 to toJson(st, ok = true)
      }
    }

    val cleanMessage = message.trim().take(300)
    if (cleanMessage.isEmpty()) {
      synchronized(lock) {
        lastError = "Enter an alert message to send to the host screen."
        val st = buildStatusLocked(appCtx)
        _statusState.value = st
        return 400 to toJson(st, ok = false)
      }
    }

    val cleanTitle = title.trim().ifBlank { "Remote Alert" }.take(80)
    val stamp = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())

    if (nm != null) {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        val channel =
          NotificationChannel(
            ALERT_CHANNEL_ID,
            "Remote Host Alerts",
            NotificationManager.IMPORTANCE_HIGH,
          ).apply {
            description = "Alerts sent from remote LAN browsers to the host screen"
          }
        runCatching { nm.createNotificationChannel(channel) }
      }

      val hasNotifPerm =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
          ContextCompat.checkSelfPermission(appCtx, Manifest.permission.POST_NOTIFICATIONS) ==
          PackageManager.PERMISSION_GRANTED
      if (hasNotifPerm) {
        val openIntent =
          Intent(appCtx, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
          }
        val pi =
          PendingIntent.getActivity(
            appCtx,
            2,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
          )
        val notification =
          NotificationCompat.Builder(appCtx, ALERT_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(cleanTitle)
            .setContentText(cleanMessage)
            .setStyle(NotificationCompat.BigTextStyle().bigText(cleanMessage))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()
        runCatching { nm.notify(ALERT_NOTIFICATION_ID, notification) }
      }
    }

    synchronized(lock) {
      activeAlertTitle = cleanTitle
      activeAlertMessage = cleanMessage
      activeAlertTime = stamp
      lastError = ""
      lastMessage = "Alert sent to host screen ($stamp)"
      val st = buildStatusLocked(appCtx)
      _statusState.value = st
      return 200 to toJson(st, ok = true)
    }
  }

  fun setKeepScreenAwake(context: Context, enabled: Boolean): Pair<Int, String> {
    init(context)
    val appCtx = context.applicationContext
    ServerPreferences(appCtx).setKeepScreenAwakeEnabled(enabled)
    runCatching { HttpFileServerService.syncLocks(appCtx) }
    synchronized(lock) {
      lastError = ""
      lastMessage =
        if (enabled) "Keep host screen awake enabled" else "Keep host screen awake disabled"
      val st = buildStatusLocked(appCtx)
      _statusState.value = st
      return 200 to toJson(st, ok = true)
    }
  }

  @SuppressLint("MissingPermission")
  fun takeSnapshot(
    context: Context,
    rootDir: File,
    targetDir: File?,
    lens: String,
    useFlash: Boolean,
  ): Pair<Int, String> {
    init(context)
    val appCtx = context.applicationContext
    if (
      ContextCompat.checkSelfPermission(appCtx, Manifest.permission.CAMERA) !=
        PackageManager.PERMISSION_GRANTED
    ) {
      synchronized(lock) {
        lastError = "Camera permission required. Tap Grant under Camera Snapshot Access in LAN FileBox."
        val st = buildStatusLocked(appCtx)
        _statusState.value = st
        return 403 to toJson(st, ok = false)
      }
    }

    val cm = appCtx.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
    if (cm == null) {
      synchronized(lock) {
        lastError = "Camera service unavailable."
        val st = buildStatusLocked(appCtx)
        _statusState.value = st
        return 500 to toJson(st, ok = false)
      }
    }

    val wantFront = lens.equals("front", ignoreCase = true)
    val camId = selectCameraId(cm, wantFront)
    if (camId == null) {
      synchronized(lock) {
        lastError = "No camera found on host device."
        val st = buildStatusLocked(appCtx)
        _statusState.value = st
        return 404 to toJson(st, ok = false)
      }
    }

    synchronized(cameraCaptureLock) {
      val destDir =
        when {
          targetDir != null && targetDir.exists() && targetDir.isDirectory -> targetDir
          else -> File(rootDir, "LANFileBox_Captures").apply { mkdirs() }
        }
      if (!destDir.exists() && !destDir.mkdirs()) {
        synchronized(lock) {
          lastError = "Cannot create snapshot folder. Grant All Files Access."
          val st = buildStatusLocked(appCtx)
          _statusState.value = st
          return 403 to toJson(st, ok = false)
        }
      }

      val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
      val outFile = File(destDir, "capture_$stamp.jpg")

      val chars = runCatching { cm.getCameraCharacteristics(camId) }.getOrNull()
      val jpegSize = chooseJpegSize(chars)
      val jpegOrientation = chars?.get(CameraCharacteristics.SENSOR_ORIENTATION) ?: 0
      val hasFlash = chars?.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true

      val thread = HandlerThread("LanFileBoxCam").apply { start() }
      val camHandler = Handler(thread.looper)
      val reader = ImageReader.newInstance(jpegSize.width, jpegSize.height, ImageFormat.JPEG, 1)
      val doneLatch = CountDownLatch(1)
      val finished = AtomicBoolean(false)
      var captureError: String? = null
      var openedDevice: CameraDevice? = null
      var activeSession: CameraCaptureSession? = null

      fun finish(err: String?) {
        if (finished.compareAndSet(false, true)) {
          captureError = err
          doneLatch.countDown()
        }
      }

      reader.setOnImageAvailableListener({ r ->
        val img = r.acquireLatestImage()
        if (img == null) {
          finish("Empty camera frame")
          return@setOnImageAvailableListener
        }
        try {
          val buffer = img.planes[0].buffer
          val bytes = ByteArray(buffer.remaining())
          buffer.get(bytes)
          FileOutputStream(outFile).use { fos -> fos.write(bytes) }
          finish(null)
        } catch (e: Exception) {
          finish("Failed saving snapshot: ${e.message ?: "write error"}")
        } finally {
          img.close()
        }
      }, camHandler)

      try {
        cm.openCamera(
          camId,
          object : CameraDevice.StateCallback() {
            override fun onOpened(camera: CameraDevice) {
              openedDevice = camera
              try {
                @Suppress("DEPRECATION")
                camera.createCaptureSession(
                  listOf(reader.surface),
                  object : CameraCaptureSession.StateCallback() {
                    override fun onConfigured(session: CameraCaptureSession) {
                      activeSession = session
                      try {
                        val req =
                          camera.createCaptureRequest(CameraDevice.TEMPLATE_STILL_CAPTURE).apply {
                            addTarget(reader.surface)
                            set(
                              CaptureRequest.CONTROL_AF_MODE,
                              CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE,
                            )
                            set(
                              CaptureRequest.CONTROL_AE_MODE,
                              CaptureRequest.CONTROL_AE_MODE_ON,
                            )
                            if (useFlash && hasFlash) {
                              set(CaptureRequest.FLASH_MODE, CaptureRequest.FLASH_MODE_SINGLE)
                            }
                            set(CaptureRequest.JPEG_ORIENTATION, jpegOrientation)
                          }
                        session.capture(
                          req.build(),
                          object : CameraCaptureSession.CaptureCallback() {
                            override fun onCaptureCompleted(
                              s: CameraCaptureSession,
                              request: CaptureRequest,
                              result: TotalCaptureResult,
                            ) {
                              // ImageReader listener handles saving and countdown
                            }
                          },
                          camHandler,
                        )
                      } catch (e: Exception) {
                        finish("Capture request error: ${e.message ?: "camera error"}")
                      }
                    }

                    override fun onConfigureFailed(session: CameraCaptureSession) {
                      finish("Camera session configuration failed.")
                    }
                  },
                  camHandler,
                )
              } catch (e: Exception) {
                finish("Camera session error: ${e.message ?: "failed"}")
              }
            }

            override fun onDisconnected(camera: CameraDevice) {
              finish("Camera disconnected.")
            }

            override fun onError(camera: CameraDevice, error: Int) {
              finish("Camera error code $error (bring LAN FileBox to foreground if blocked).")
            }
          },
          camHandler,
        )

        if (!doneLatch.await(10, TimeUnit.SECONDS)) {
          captureError = "Camera capture timed out. Bring LAN FileBox app on host to foreground."
        }
      } catch (e: CameraAccessException) {
        captureError =
          when (e.reason) {
            CameraAccessException.CAMERA_DISABLED ->
              "Host camera is disabled by policy or background restriction. Open LAN FileBox on host."
            CameraAccessException.CAMERA_IN_USE,
            CameraAccessException.MAX_CAMERAS_IN_USE ->
              "Host camera is currently in use by another app."
            else -> "Camera access failed: ${e.message ?: "permission or background restriction"}"
          }
      } catch (e: SecurityException) {
        captureError = "Camera permission denied or restricted while backgrounded."
      } catch (e: Exception) {
        captureError = "Camera capture failed: ${e.message ?: "unexpected error"}"
      } finally {
        runCatching { activeSession?.close() }
        runCatching { openedDevice?.close() }
        runCatching { reader.close() }
        runCatching { thread.quitSafely() }
      }

      synchronized(lock) {
        if (captureError == null && outFile.exists() && outFile.length() > 0L) {
          val rel = StorageOperations.toRelativeWebPath(rootDir, outFile)
          lastSnapshotName = outFile.name
          lastSnapshotPath = rel
          lastError = ""
          lastMessage = "Captured ${outFile.name}"
          val st = buildStatusLocked(appCtx)
          _statusState.value = st
          return 200 to toJson(st, ok = true)
        } else {
          runCatching { if (outFile.exists()) outFile.delete() }
          lastError = captureError ?: "Unable to save camera photo."
          val st = buildStatusLocked(appCtx)
          _statusState.value = st
          return 500 to toJson(st, ok = false)
        }
      }
    }
  }

  private fun stopRingLocked() {
    ringStopRunnable?.let { mainHandler.removeCallbacks(it) }
    ringStopRunnable = null
    ringPlayer?.let { mp ->
      runCatching { if (mp.isPlaying) mp.stop() }
      runCatching { mp.reset() }
      runCatching { mp.release() }
    }
    ringPlayer = null
    ringing = false
  }

  private fun detectHardwareLocked(appCtx: Context) {
    val cm = appCtx.getSystemService(Context.CAMERA_SERVICE) as? CameraManager ?: return
    val ids = runCatching { cm.cameraIdList }.getOrNull() ?: return
    var fallbackFlashId: String? = null
    var rearFlashId: String? = null
    for (id in ids) {
      val chars = runCatching { cm.getCameraCharacteristics(id) }.getOrNull() ?: continue
      val hasFlash = chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
      if (hasFlash) {
        val facing = chars.get(CameraCharacteristics.LENS_FACING)
        if (facing == CameraCharacteristics.LENS_FACING_BACK && rearFlashId == null) {
          rearFlashId = id
        } else if (fallbackFlashId == null) {
          fallbackFlashId = id
        }
      }
    }
    torchCameraId = rearFlashId ?: fallbackFlashId
    torchSupported = torchCameraId != null
  }

  private fun selectCameraId(cm: CameraManager, wantFront: Boolean): String? {
    val ids = runCatching { cm.cameraIdList }.getOrNull() ?: return null
    val targetFacing =
      if (wantFront) CameraCharacteristics.LENS_FACING_FRONT
      else CameraCharacteristics.LENS_FACING_BACK
    for (id in ids) {
      val chars = runCatching { cm.getCameraCharacteristics(id) }.getOrNull() ?: continue
      if (chars.get(CameraCharacteristics.LENS_FACING) == targetFacing) {
        return id
      }
    }
    return ids.firstOrNull()
  }

  private fun chooseJpegSize(chars: CameraCharacteristics?): Size {
    val map = chars?.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
    val sizes = map?.getOutputSizes(ImageFormat.JPEG) ?: return Size(1280, 960)
    val preferred =
      sizes
        .filter { it.width in 640..1920 && it.height in 480..1440 }
        .maxByOrNull { it.width * it.height }
    return preferred ?: sizes.minByOrNull { it.width * it.height } ?: Size(1280, 960)
  }

  private fun readSystemClipboardSync(appCtx: Context): String? {
    if (Looper.myLooper() == Looper.getMainLooper()) {
      return readSystemClipboardOnMain(appCtx)
    }
    var result: String? = null
    val latch = CountDownLatch(1)
    mainHandler.post {
      result = readSystemClipboardOnMain(appCtx)
      latch.countDown()
    }
    runCatching { latch.await(800, TimeUnit.MILLISECONDS) }
    return result
  }

  private fun readSystemClipboardOnMain(appCtx: Context): String? {
    return runCatching {
      val cm = appCtx.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        ?: return@runCatching null
      if (!cm.hasPrimaryClip()) return@runCatching null
      val clip = cm.primaryClip ?: return@runCatching null
      if (clip.itemCount <= 0) return@runCatching null
      clip.getItemAt(0)?.coerceToText(appCtx)?.toString()
    }.getOrNull()
  }

  private fun writeSystemClipboardSync(appCtx: Context, text: String): Boolean {
    if (Looper.myLooper() == Looper.getMainLooper()) {
      return writeSystemClipboardOnMain(appCtx, text)
    }
    var ok = false
    val latch = CountDownLatch(1)
    mainHandler.post {
      ok = writeSystemClipboardOnMain(appCtx, text)
      latch.countDown()
    }
    runCatching { latch.await(800, TimeUnit.MILLISECONDS) }
    return ok
  }

  private fun writeSystemClipboardOnMain(appCtx: Context, text: String): Boolean {
    return runCatching {
      val cm = appCtx.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        ?: return@runCatching false
      cm.setPrimaryClip(ClipData.newPlainText("LAN FileBox Clipboard", text))
      true
    }.getOrDefault(false)
  }

  private fun ensureTtsInitialized(appCtx: Context) {
    synchronized(lock) {
      if (ttsInitStarted) return
      ttsInitStarted = true
    }
    mainHandler.post {
      var engineRef: TextToSpeech? = null
      engineRef =
        TextToSpeech(appCtx) { status ->
          val queued: String?
          synchronized(lock) {
            if (status == TextToSpeech.SUCCESS) {
              ttsReady = true
              runCatching { engineRef?.setLanguage(Locale.getDefault()) }
              queued = pendingTtsText
              pendingTtsText = null
            } else {
              ttsReady = false
              ttsSpeaking = false
              queued = null
              lastError = "Host Text-to-Speech unavailable on this device."
            }
            publishLocked(appCtx)
          }
          if (!queued.isNullOrBlank()) {
            dispatchTtsSpeak(queued)
          }
        }
      engineRef.setOnUtteranceProgressListener(
        object : UtteranceProgressListener() {
          override fun onStart(utteranceId: String?) {
            synchronized(lock) {
              ttsSpeaking = true
              publishLocked(appContextRef)
            }
          }

          override fun onDone(utteranceId: String?) {
            synchronized(lock) {
              ttsSpeaking = false
              publishLocked(appContextRef)
            }
          }

          @Deprecated("Deprecated in Java")
          override fun onError(utteranceId: String?) {
            synchronized(lock) {
              ttsSpeaking = false
              lastError = "Speech playback failed on host."
              publishLocked(appContextRef)
            }
          }
        }
      )
      synchronized(lock) { ttsInstance = engineRef }
    }
  }

  private fun dispatchTtsSpeak(text: String) {
    mainHandler.post {
      val tts = synchronized(lock) { ttsInstance }
      if (tts != null) {
        val utteranceId = "lanbox_${System.currentTimeMillis()}"
        runCatching {
          tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
        }
      }
    }
  }

  private fun publishLocked(appCtx: Context?) {
    _statusState.value = buildStatusLocked(appCtx)
  }

  fun refreshStatus(context: Context) {
    init(context)
    synchronized(lock) {
      publishLocked(context.applicationContext)
    }
  }

  private fun isDndPolicyGranted(appCtx: Context?): Boolean {
    if (appCtx == null) return true
    val nm = appCtx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
      ?: return true
    return runCatching { nm.isNotificationPolicyAccessGranted }.getOrDefault(false)
  }

  private fun readStreamPercent(am: AudioManager?, streamType: Int): Int {
    if (am == null) return 50
    val minVol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) am.getStreamMinVolume(streamType) else 0
    val maxVol = am.getStreamMaxVolume(streamType)
    val span = (maxVol - minVol).coerceAtLeast(1)
    val cur = am.getStreamVolume(streamType).coerceIn(minVol, maxVol.coerceAtLeast(minVol))
    return (((cur - minVol) * 100f) / span.toFloat()).toInt().coerceIn(0, 100)
  }

  private fun buildStatusLocked(appCtx: Context?): HostUtilitiesStatus {
    val camPerm =
      appCtx != null &&
        ContextCompat.checkSelfPermission(appCtx, Manifest.permission.CAMERA) ==
        PackageManager.PERMISSION_GRANTED
    val hasCamHardware =
      appCtx?.packageManager?.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY) == true ||
        run {
          val cm = appCtx?.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
          (runCatching { cm?.cameraIdList?.isNotEmpty() }.getOrNull() == true)
        }
    val am = appCtx?.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    val ringerStr =
      when (runCatching { am?.ringerMode }.getOrNull()) {
        AudioManager.RINGER_MODE_SILENT -> "silent"
        AudioManager.RINGER_MODE_VIBRATE -> "vibrate"
        else -> "normal"
      }
    val screenAwake = appCtx?.let { ServerPreferences(it).isKeepScreenAwakeEnabled() } ?: false

    return HostUtilitiesStatus(
      torchSupported = torchSupported,
      torchOn = torchOn,
      ringing = ringing,
      ttsReady = ttsReady,
      ttsSpeaking = ttsSpeaking,
      clipboardText = cachedClipboardText,
      clipboardNote = clipboardNote,
      lastSnapshotName = lastSnapshotName,
      lastSnapshotPath = lastSnapshotPath,
      cameraAvailable = hasCamHardware,
      cameraPermissionGranted = camPerm,
      mediaVolumePercent = readStreamPercent(am, AudioManager.STREAM_MUSIC),
      ringVolumePercent = readStreamPercent(am, AudioManager.STREAM_RING),
      alarmVolumePercent = readStreamPercent(am, AudioManager.STREAM_ALARM),
      ringerMode = ringerStr,
      dndPolicyGranted = isDndPolicyGranted(appCtx),
      keepScreenAwake = screenAwake,
      activeAlertTitle = activeAlertTitle,
      activeAlertMessage = activeAlertMessage,
      activeAlertTime = activeAlertTime,
      lastMessage = lastMessage,
      lastError = lastError,
    )
  }

  private fun toJson(status: HostUtilitiesStatus, ok: Boolean): String {
    return buildString {
      append("{\"ok\":").append(ok)
      append(",\"torchSupported\":").append(status.torchSupported)
      append(",\"torchOn\":").append(status.torchOn)
      append(",\"ringing\":").append(status.ringing)
      append(",\"ttsReady\":").append(status.ttsReady)
      append(",\"ttsSpeaking\":").append(status.ttsSpeaking)
      append(",\"clipboardText\":\"").append(escapeJson(status.clipboardText)).append('"')
      append(",\"clipboardNote\":\"").append(escapeJson(status.clipboardNote)).append('"')
      append(",\"lastSnapshotName\":\"").append(escapeJson(status.lastSnapshotName)).append('"')
      append(",\"lastSnapshotPath\":\"").append(escapeJson(status.lastSnapshotPath)).append('"')
      append(",\"cameraAvailable\":").append(status.cameraAvailable)
      append(",\"cameraPermissionGranted\":").append(status.cameraPermissionGranted)
      append(",\"mediaVolumePercent\":").append(status.mediaVolumePercent)
      append(",\"ringVolumePercent\":").append(status.ringVolumePercent)
      append(",\"alarmVolumePercent\":").append(status.alarmVolumePercent)
      append(",\"ringerMode\":\"").append(escapeJson(status.ringerMode)).append('"')
      append(",\"dndPolicyGranted\":").append(status.dndPolicyGranted)
      append(",\"keepScreenAwake\":").append(status.keepScreenAwake)
      append(",\"activeAlertTitle\":\"").append(escapeJson(status.activeAlertTitle)).append('"')
      append(",\"activeAlertMessage\":\"").append(escapeJson(status.activeAlertMessage)).append('"')
      append(",\"activeAlertTime\":\"").append(escapeJson(status.activeAlertTime)).append('"')
      append(",\"message\":\"").append(escapeJson(status.lastMessage)).append('"')
      append(",\"error\":\"").append(escapeJson(status.lastError)).append('"')
      append('}')
    }
  }

  private fun escapeJson(value: String): String {
    val sb = StringBuilder(value.length + 8)
    for (ch in value) {
      when (ch) {
        '\\' -> sb.append("\\\\")
        '"' -> sb.append("\\\"")
        '\b' -> sb.append("\\b")
        '\u000C' -> sb.append("\\f")
        '\n' -> sb.append("\\n")
        '\r' -> sb.append("\\r")
        '\t' -> sb.append("\\t")
        else -> {
          if (ch.code < 0x20) {
            sb.append(String.format(Locale.US, "\\u%04x", ch.code))
          } else {
            sb.append(ch)
          }
        }
      }
    }
    return sb.toString()
  }
}
