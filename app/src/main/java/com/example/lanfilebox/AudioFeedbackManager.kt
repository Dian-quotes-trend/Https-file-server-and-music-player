package com.example.lanfilebox

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Build
import android.os.SystemClock
import com.example.ServerPreferences
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Audio feedback sound types with subtle, pleasant sound effects for server activities.
 */
enum class AudioFeedbackType(
  val label: String,
  val description: String,
) {
  FILE_UPLOAD_COMPLETE(
    label = "Upload Complete",
    description = "Plays a subtle ascending chime when a file finishes uploading to this device",
  ),
  FILE_DOWNLOAD_COMPLETE(
    label = "Download Complete",
    description = "Plays a gentle chime when a file download completes",
  ),
  CLIENT_CONNECTED(
    label = "Device Connected",
    description = "Plays a soft alert when a new LAN device connects to the server",
  ),
  CLIENT_DISCONNECTED(
    label = "Device Disconnected",
    description = "Plays a subtle tone when a LAN device disconnects",
  ),
  SERVER_STATUS(
    label = "Server Started / Stopped",
    description = "Plays a gentle chime when the file server starts or stops",
  ),
}

/**
 * Data model for configurable audio feedback settings.
 */
data class AudioFeedbackSettings(
  val enabled: Boolean = true,
  val volumePercent: Int = 75,
  val uploadSoundEnabled: Boolean = true,
  val downloadSoundEnabled: Boolean = true,
  val connectionSoundEnabled: Boolean = true,
  val serverStatusSoundEnabled: Boolean = true,
) {
  val volumeFraction: Float
    get() = (volumePercent.coerceIn(0, 100) / 100f)

  fun isTypeEnabled(type: AudioFeedbackType): Boolean {
    if (!enabled) return false
    return when (type) {
      AudioFeedbackType.FILE_UPLOAD_COMPLETE -> uploadSoundEnabled
      AudioFeedbackType.FILE_DOWNLOAD_COMPLETE -> downloadSoundEnabled
      AudioFeedbackType.CLIENT_CONNECTED, AudioFeedbackType.CLIENT_DISCONNECTED -> connectionSoundEnabled
      AudioFeedbackType.SERVER_STATUS -> serverStatusSoundEnabled
    }
  }
}

/**
 * Lightweight, 100% offline procedural PCM sound engine for audio feedback in LAN FileBox.
 * Produces subtle, pleasant acoustic chimes using AudioTrack synthesis.
 * Zero external audio assets, throttled playback to prevent audio spam, and safe headless fallback.
 */
object AudioFeedbackManager {
  const val SAMPLE_RATE: Int = 22_050
  private const val MIN_THROTTLE_GAP_MS: Long = 350L

  private val executor = Executors.newSingleThreadExecutor { r ->
    Thread(r, "AudioFeedbackThread").apply { isDaemon = true }
  }

  private val lastPlayedMs = ConcurrentHashMap<AudioFeedbackType, Long>()
  private val clipCache = ConcurrentHashMap<Pair<AudioFeedbackType, Int>, ShortArray>()
  private val knownClientIps = ConcurrentHashMap.newKeySet<String>()

  @Volatile private var activeTrack: AudioTrack? = null
  @Volatile private var activeFocusRequest: Any? = null
  @Volatile private var appContext: Context? = null

  private val _settings = MutableStateFlow(AudioFeedbackSettings())
  val settings: StateFlow<AudioFeedbackSettings> = _settings.asStateFlow()

  /** Hook used by automated tests to verify audio feedback dispatch without real audio hardware. */
  var onSoundDispatchedForTest: ((AudioFeedbackType) -> Unit)? = null

  fun init(context: Context) {
    appContext = context.applicationContext
    val prefs = ServerPreferences(context)
    val loaded = prefs.getAudioFeedbackSettings()
    _settings.value = loaded
  }

  fun resetForTest(context: Context) {
    lastPlayedMs.clear()
    knownClientIps.clear()
    clipCache.clear()
    onSoundDispatchedForTest = null
    init(context)
  }

  fun currentSettings(): AudioFeedbackSettings = _settings.value

  fun updateSettings(context: Context, newSettings: AudioFeedbackSettings) {
    _settings.value = newSettings
    clipCache.clear()
    ServerPreferences(context).saveAudioFeedbackSettings(newSettings)
  }

  fun play(
    context: Context?,
    type: AudioFeedbackType,
    forcePreview: Boolean = false,
  ) {
    val ctx = context?.applicationContext ?: appContext
    if (ctx != null && appContext == null) {
      appContext = ctx
    }

    val current = _settings.value
    if (!forcePreview && !current.isTypeEnabled(type)) {
      return
    }

    val now = SystemClock.uptimeMillis()
    if (!forcePreview) {
      val prev = lastPlayedMs[type]
      if (prev != null && (now - prev < MIN_THROTTLE_GAP_MS)) return
      lastPlayedMs[type] = now
    }

    onSoundDispatchedForTest?.invoke(type)

    val volumeFraction = current.volumeFraction
    if (volumeFraction <= 0f && !forcePreview) return

    runCatching {
      executor.execute {
        runCatching {
          val volKey = (volumeFraction * 100).toInt()
          val pcm = clipCache.getOrPut(type to volKey) {
            synthesize(type, volumeFraction)
          }
          playPcmQuietly(ctx, pcm)
        }
      }
    }
  }

  fun onFileUploadComplete(context: Context?) {
    play(context, AudioFeedbackType.FILE_UPLOAD_COMPLETE)
  }

  fun onFileDownloadComplete(context: Context?) {
    play(context, AudioFeedbackType.FILE_DOWNLOAD_COMPLETE)
  }

  fun onClientConnected(context: Context?, clientIp: String = "") {
    val cleanIp = clientIp.trim()
    if (cleanIp.isNotEmpty()) {
      val isNew = knownClientIps.add(cleanIp)
      if (!isNew) return
    }
    play(context, AudioFeedbackType.CLIENT_CONNECTED)
  }

  fun onClientDisconnected(context: Context?, clientIp: String = "") {
    val cleanIp = clientIp.trim()
    if (cleanIp.isNotEmpty()) {
      knownClientIps.remove(cleanIp)
    }
    play(context, AudioFeedbackType.CLIENT_DISCONNECTED)
  }

  fun onServerStatusChanged(context: Context?, running: Boolean) {
    if (!running) {
      knownClientIps.clear()
    }
    play(context, AudioFeedbackType.SERVER_STATUS)
  }

  fun clearKnownClients() {
    knownClientIps.clear()
  }

  fun synthesizeForTesting(type: AudioFeedbackType, volumeFraction: Float = 0.75f): ShortArray {
    return synthesize(type, volumeFraction)
  }

  private fun synthesize(type: AudioFeedbackType, volumeFraction: Float): ShortArray =
    when (type) {
      AudioFeedbackType.FILE_UPLOAD_COMPLETE ->
        concat(
          tone(freqHz = 523.25, durationMs = 55, gain = 0.20, decay = 5.0, volumeScale = volumeFraction),
          tone(freqHz = 659.25, durationMs = 55, gain = 0.22, decay = 5.0, volumeScale = volumeFraction),
          tone(freqHz = 783.99, durationMs = 150, gain = 0.25, decay = 6.5, volumeScale = volumeFraction),
        )

      AudioFeedbackType.FILE_DOWNLOAD_COMPLETE ->
        concat(
          tone(freqHz = 587.33, durationMs = 60, gain = 0.20, decay = 5.0, volumeScale = volumeFraction),
          tone(freqHz = 880.00, durationMs = 140, gain = 0.24, decay = 6.0, volumeScale = volumeFraction),
        )

      AudioFeedbackType.CLIENT_CONNECTED ->
        concat(
          tone(freqHz = 440.00, durationMs = 65, gain = 0.18, decay = 4.5, volumeScale = volumeFraction),
          tone(freqHz = 554.37, durationMs = 130, gain = 0.22, decay = 5.5, volumeScale = volumeFraction),
        )

      AudioFeedbackType.CLIENT_DISCONNECTED ->
        concat(
          tone(freqHz = 440.00, durationMs = 60, gain = 0.18, decay = 5.0, volumeScale = volumeFraction),
          tone(freqHz = 349.23, durationMs = 110, gain = 0.20, decay = 7.0, volumeScale = volumeFraction),
        )

      AudioFeedbackType.SERVER_STATUS ->
        concat(
          tone(freqHz = 392.00, durationMs = 50, gain = 0.18, decay = 5.0, volumeScale = volumeFraction),
          tone(freqHz = 493.88, durationMs = 50, gain = 0.20, decay = 5.0, volumeScale = volumeFraction),
          tone(freqHz = 587.33, durationMs = 120, gain = 0.22, decay = 6.0, volumeScale = volumeFraction),
        )
    }

  private fun tone(
    freqHz: Double,
    durationMs: Int,
    gain: Double,
    decay: Double = 6.0,
    harmonicGain: Double = 0.18,
    volumeScale: Float = 1.0f,
  ): ShortArray {
    val count = ((SAMPLE_RATE * durationMs) / 1000).coerceAtLeast(1)
    val samples = ShortArray(count)
    val effectiveGain = (gain * volumeScale.coerceIn(0f, 1f)).coerceIn(0.0, 1.0)
    val rampLength = (count * 0.08).toInt().coerceAtLeast(1)
    for (i in 0 until count) {
      val t = i.toDouble() / SAMPLE_RATE
      val progress = i.toDouble() / count
      val attack = if (i < rampLength) (i.toDouble() / rampLength) else 1.0
      val env = attack * exp(-decay * progress)
      val wave = sin(2.0 * PI * freqHz * t) + harmonicGain * sin(4.0 * PI * freqHz * t)
      val sample = wave * effectiveGain * env
      samples[i] = (sample * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
    }
    return samples
  }

  private fun concat(vararg parts: ShortArray): ShortArray {
    val total = parts.sumOf { it.size }
    val out = ShortArray(total)
    var offset = 0
    for (part in parts) {
      part.copyInto(out, offset)
      offset += part.size
    }
    return out
  }

  private fun playPcmQuietly(context: Context?, pcm: ShortArray) {
    if (pcm.isEmpty()) return
    var track: AudioTrack? = null
    try {
      if (!requestTransientFocus(context)) return
      activeTrack?.let { old ->
        runCatching { old.stop() }
        runCatching { old.release() }
      }
      val attrs =
        AudioAttributes.Builder()
          .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
          .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
          .build()
      val fmt =
        AudioFormat.Builder()
          .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
          .setSampleRate(SAMPLE_RATE)
          .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
          .build()
      val byteCount = pcm.size * 2
      track =
        AudioTrack.Builder()
          .setAudioAttributes(attrs)
          .setAudioFormat(fmt)
          .setBufferSizeInBytes(byteCount)
          .setTransferMode(AudioTrack.MODE_STATIC)
          .build()
      track.write(pcm, 0, pcm.size)
      activeTrack = track
      track.play()
      val durationMs = (pcm.size * 1000L) / SAMPLE_RATE
      Thread.sleep((durationMs + 20L).coerceAtMost(550L))
    } catch (_: Throwable) {
      // Graceful silent fallback on headless JVMs, emulators, or restricted policies
    } finally {
      if (track != null) {
        runCatching { track.stop() }
        runCatching { track.release() }
        if (activeTrack === track) activeTrack = null
      }
      abandonAudioFocus(context)
    }
  }

  private fun requestTransientFocus(context: Context?): Boolean {
    val ctx = context ?: appContext ?: return true
    return runCatching {
      val am = ctx.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return true
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        val attrs =
          AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        val req =
          AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
            .setAudioAttributes(attrs)
            .setAcceptsDelayedFocusGain(false)
            .build()
        val granted = am.requestAudioFocus(req) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        if (granted) {
          activeFocusRequest = req
        }
        granted
      } else {
        true
      }
    }.getOrDefault(true)
  }

  private fun abandonAudioFocus(context: Context?) {
    val ctx = context ?: appContext ?: return
    runCatching {
      val am = ctx.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        (activeFocusRequest as? AudioFocusRequest)?.let { req ->
          am.abandonAudioFocusRequest(req)
        }
      }
      activeFocusRequest = null
    }
  }
}
