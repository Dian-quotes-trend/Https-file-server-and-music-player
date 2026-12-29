package com.example.lanfilebox.hub

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Build
import android.os.SystemClock
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/**
 * Lightweight, 100% offline procedural PCM sound engine for Ludo.
 * Zero network calls, zero external audio assets, throttled playback,
 * lifecycle-aware audio focus handling, and silent fallback on headless/restricted devices.
 */
class LudoSoundEngine(
  @Volatile var enabled: Boolean = true,
  context: Context? = null,
) {
  private val appContext = context?.applicationContext
  private val sampleRate = 22_050
  private val executor = Executors.newSingleThreadExecutor { r ->
    Thread(r, "LudoSound").apply { isDaemon = true }
  }
  private val lastPlayedMs = ConcurrentHashMap<LudoSoundEvent, Long>()
  private val clipCache = ConcurrentHashMap<LudoSoundEvent, ShortArray>()
  @Volatile private var released = false
  @Volatile private var activeTrack: AudioTrack? = null
  @Volatile private var activeFocusRequest: Any? = null

  /** Hook used by automated tests to observe dispatched sound events without audio hardware. */
  internal var onEventDispatchedForTest: ((LudoSoundEvent) -> Unit)? = null

  fun preload() {
    if (released) return
    runCatching {
      executor.execute {
        runCatching {
          LudoSoundEvent.entries.forEach { ev ->
            clipCache.getOrPut(ev) { synthesize(ev) }
          }
        }
      }
    }
  }

  fun play(event: LudoSoundEvent) {
    if (!enabled || released) return
    val now = SystemClock.uptimeMillis()
    val minGapMs = if (event == LudoSoundEvent.TOKEN_STEP) 65L else 45L
    val prev = lastPlayedMs[event] ?: 0L
    if (now - prev < minGapMs) return
    lastPlayedMs[event] = now
    onEventDispatchedForTest?.invoke(event)

    runCatching {
      executor.execute {
        if (!enabled || released) return@execute
        playPcmQuietly(clipCache.getOrPut(event) { synthesize(event) })
      }
    }
  }

  fun playAll(events: List<LudoSoundEvent>) {
    if (!enabled || released) return
    events.forEach { play(it) }
  }

  fun stopActivePlayback() {
    runCatching {
      activeTrack?.let { tr ->
        runCatching { tr.stop() }
        runCatching { tr.release() }
      }
      activeTrack = null
      abandonAudioFocus()
    }
  }

  fun release() {
    released = true
    stopActivePlayback()
    runCatching { executor.shutdownNow() }
    clipCache.clear()
  }

  private fun requestTransientFocus(): Boolean {
    val ctx = appContext ?: return true
    return runCatching {
      val am = ctx.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return true
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        val attrs =
          AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_GAME)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        val req =
          AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
            .setAudioAttributes(attrs)
            .setAcceptsDelayedFocusGain(false)
            .setOnAudioFocusChangeListener { change ->
              if (change == AudioManager.AUDIOFOCUS_LOSS || change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) {
                stopActivePlayback()
              }
            }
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

  private fun abandonAudioFocus() {
    val ctx = appContext ?: return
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

  private fun playPcmQuietly(pcm: ShortArray) {
    if (pcm.isEmpty() || released || !enabled) return
    var track: AudioTrack? = null
    try {
      if (!requestTransientFocus()) return
      activeTrack?.let { old ->
        runCatching { old.stop() }
        runCatching { old.release() }
      }
      val attrs =
        AudioAttributes.Builder()
          .setUsage(AudioAttributes.USAGE_GAME)
          .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
          .build()
      val fmt =
        AudioFormat.Builder()
          .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
          .setSampleRate(sampleRate)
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
      val durationMs = (pcm.size * 1000L) / sampleRate
      Thread.sleep((durationMs + 25L).coerceAtMost(700L))
    } catch (_: Throwable) {
      // Silent fallback on headless JVMs, emulators, or restricted audio policies.
    } finally {
      if (track != null) {
        runCatching { track.stop() }
        runCatching { track.release() }
        if (activeTrack === track) activeTrack = null
      }
      abandonAudioFocus()
    }
  }

  private fun synthesize(event: LudoSoundEvent): ShortArray =
    when (event) {
      LudoSoundEvent.DICE_ROLL -> concat(tone(320.0, 35, 0.22), tone(440.0, 35, 0.22), tone(360.0, 40, 0.22))
      LudoSoundEvent.DICE_SETTLE -> tone(580.0, 55, 0.28, decay = 8.0)
      LudoSoundEvent.TOKEN_STEP -> tone(660.0, 40, 0.2, decay = 10.0)
      LudoSoundEvent.TOKEN_ENTER -> concat(tone(420.0, 65, 0.25), tone(630.0, 90, 0.28))
      LudoSoundEvent.CAPTURE -> concat(tone(480.0, 70, 0.3), tone(240.0, 120, 0.32, decay = 5.0))
      LudoSoundEvent.TOKEN_HOME -> concat(tone(523.25, 80, 0.28), tone(659.25, 80, 0.28), tone(783.99, 140, 0.3))
      LudoSoundEvent.TURN_CHANGE -> tone(494.0, 50, 0.16, decay = 9.0)
      LudoSoundEvent.VICTORY -> concat(
        tone(523.25, 95, 0.28),
        tone(659.25, 95, 0.28),
        tone(783.99, 95, 0.28),
        tone(1046.5, 210, 0.32, decay = 3.5),
      )
      LudoSoundEvent.INVALID -> tone(190.0, 95, 0.24, decay = 6.0)
    }

  private fun tone(freqHz: Double, durationMs: Int, gain: Double, decay: Double = 6.0): ShortArray {
    val count = ((sampleRate * durationMs) / 1000).coerceAtLeast(1)
    val samples = ShortArray(count)
    for (i in 0 until count) {
      val t = i.toDouble() / sampleRate
      val progress = i.toDouble() / count
      val env = exp(-decay * progress) * (if (progress < 0.04) progress / 0.04 else 1.0)
      val value = sin(2.0 * PI * freqHz * t) * gain * env
      samples[i] = (value * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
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
}
