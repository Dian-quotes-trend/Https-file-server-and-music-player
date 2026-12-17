package com.example.lanfilebox

import android.content.Context
import android.media.AudioAttributes
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.util.Log
import java.net.URI
import java.util.Locale

class ServerAddressAnnouncer(
  context: Context?,
  private val initialDelayMs: Long = INITIAL_DELAY_MS,
  private val repeatIntervalMs: Long = REPEAT_INTERVAL_MS,
  private val maxAnnouncements: Int = MAX_ANNOUNCEMENTS,
  private val scheduleCallback: ((Long, Runnable) -> Unit)? = null,
  private val cancelCallbacks: (() -> Unit)? = null,
  private val customSpeak: ((String) -> Unit)? = null,
) {

  private val appContext = context?.applicationContext
  private val mainHandler = if (scheduleCallback == null) Handler(Looper.getMainLooper()) else null
  private val lock = Any()

  private var generation = 0L
  private var tts: TextToSpeech? = null
  private var ttsReady = false
  private var ttsInitStarted = false
  private var pendingSpeech: String? = null
  private val scheduledRunnables = ArrayList<Runnable>()

  fun start(resolveUrl: () -> String) {
    val activeGen: Long
    synchronized(lock) {
      cancelScheduledLocked()
      generation++
      activeGen = generation
      if (customSpeak == null && appContext != null && !ttsInitStarted) {
        initTtsLocked(appContext)
      }
    }
    scheduleAttempt(attempt = 1, delayMs = initialDelayMs, expectedGen = activeGen, resolveUrl = resolveUrl)
  }

  fun stop() {
    synchronized(lock) {
      generation++
      cancelScheduledLocked()
      pendingSpeech = null
    }
    if (customSpeak == null) {
      val runOnMain = Runnable { runCatching { tts?.stop() } }
      if (Looper.myLooper() == Looper.getMainLooper()) {
        runOnMain.run()
      } else {
        mainHandler?.post(runOnMain)
      }
    }
  }

  fun release() {
    synchronized(lock) {
      generation++
      cancelScheduledLocked()
      pendingSpeech = null
      ttsReady = false
      ttsInitStarted = false
    }
    if (customSpeak == null) {
      val engineRef: TextToSpeech?
      synchronized(lock) {
        engineRef = tts
        tts = null
      }
      val shutdownTask = Runnable {
        runCatching { engineRef?.stop() }
        runCatching { engineRef?.shutdown() }
      }
      if (Looper.myLooper() == Looper.getMainLooper()) {
        shutdownTask.run()
      } else {
        mainHandler?.post(shutdownTask)
      }
    }
  }

  private fun scheduleAttempt(
    attempt: Int,
    delayMs: Long,
    expectedGen: Long,
    resolveUrl: () -> String,
  ) {
    lateinit var task: Runnable
    task = Runnable {
      val shouldContinue: Boolean
      synchronized(lock) {
        scheduledRunnables.remove(task)
        shouldContinue = (expectedGen == generation)
      }
      if (!shouldContinue) return@Runnable

      val rawUrl = runCatching { resolveUrl() }.getOrDefault("").trim()
      if (rawUrl.isNotEmpty()) {
        val spokenText = formatSpokenAddress(rawUrl)
        speak(spokenText)
      }

      if (attempt < maxAnnouncements) {
        val stillActive = synchronized(lock) { expectedGen == generation }
        if (stillActive) {
          scheduleAttempt(
            attempt = attempt + 1,
            delayMs = repeatIntervalMs,
            expectedGen = expectedGen,
            resolveUrl = resolveUrl,
          )
        }
      }
    }

    synchronized(lock) {
      if (expectedGen != generation) return
      scheduledRunnables.add(task)
    }

    if (scheduleCallback != null) {
      scheduleCallback.invoke(delayMs, task)
    } else {
      mainHandler?.postDelayed(task, delayMs)
    }
  }

  private fun cancelScheduledLocked() {
    if (cancelCallbacks != null) {
      cancelCallbacks.invoke()
    } else {
      for (r in scheduledRunnables) {
        mainHandler?.removeCallbacks(r)
      }
    }
    scheduledRunnables.clear()
  }

  private fun speak(text: String) {
    if (customSpeak != null) {
      customSpeak.invoke(text)
      return
    }
    val ctx = appContext ?: return
    val speakOnMain = Runnable {
      val shouldDispatch: Boolean
      synchronized(lock) {
        if (!ttsInitStarted) {
          initTtsLocked(ctx)
        }
        if (ttsReady && tts != null) {
          shouldDispatch = true
        } else {
          pendingSpeech = text
          shouldDispatch = false
        }
      }
      if (shouldDispatch) {
        dispatchSpeakOnMain(text)
      }
    }
    if (Looper.myLooper() == Looper.getMainLooper()) {
      speakOnMain.run()
    } else {
      mainHandler?.post(speakOnMain)
    }
  }

  private fun initTtsLocked(ctx: Context) {
    if (ttsInitStarted) return
    ttsInitStarted = true
    val initTask = Runnable {
      var engine: TextToSpeech? = null
      engine =
        TextToSpeech(ctx) { status ->
          val queued: String?
          synchronized(lock) {
            if (status == TextToSpeech.SUCCESS) {
              ttsReady = true
              runCatching { engine?.setLanguage(Locale.US) }
              runCatching {
                engine?.setAudioAttributes(
                  AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
                )
              }
              runCatching { engine?.setSpeechRate(ANNOUNCEMENT_SPEECH_RATE) }
              queued = pendingSpeech
              pendingSpeech = null
            } else {
              ttsReady = false
              queued = null
              Log.w(TAG, "System TTS init failed with status $status")
            }
          }
          if (!queued.isNullOrBlank()) {
            dispatchSpeakOnMain(queued)
          }
        }
      synchronized(lock) { tts = engine }
    }
    if (Looper.myLooper() == Looper.getMainLooper()) {
      initTask.run()
    } else {
      mainHandler?.post(initTask)
    }
  }

  private fun dispatchSpeakOnMain(text: String) {
    val engine = synchronized(lock) { tts } ?: return
    runCatching {
      engine.setSpeechRate(ANNOUNCEMENT_SPEECH_RATE)
      engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, "lanbox_addr_${System.currentTimeMillis()}")
    }.onFailure { err ->
      Log.w(TAG, "Address announcement TTS speak failed", err)
    }
  }

  companion object {
    private const val TAG = "ServerAddressAnnouncer"
    const val INITIAL_DELAY_MS = 30_000L
    const val REPEAT_INTERVAL_MS = 30_000L
    const val MAX_ANNOUNCEMENTS = 4
    const val ANNOUNCEMENT_SPEECH_RATE = 0.72f

    fun formatSpokenAddress(url: String): String {
      val trimmed = url.trim()
      if (trimmed.isEmpty()) return ""
      val parsed = runCatching { URI(trimmed) }.getOrNull()
      val scheme = (parsed?.scheme ?: "http").lowercase(Locale.US)
      val schemeSpoken =
        scheme.map { it.uppercaseChar().toString() }.joinToString(" ")
      val host = parsed?.host?.takeIf { it.isNotBlank() } ?: trimmed
        .substringAfter("://", trimmed)
        .substringBefore('/')
        .substringBefore(':')
      val port =
        if (parsed != null && parsed.port > 0) {
          parsed.port.toString()
        } else {
          val afterProto = trimmed.substringAfter("://", trimmed).substringBefore('/')
          if (':' in afterProto) afterProto.substringAfter(':') else ""
        }

      val spokenHost = spellHostSlowly(host)
      return if (port.isNotEmpty()) {
        val spokenPort = spellTokenSlowly(port)
        "Server address: $schemeSpoken, colon, slash, slash, $spokenHost, colon, $spokenPort."
      } else {
        "Server address: $schemeSpoken, colon, slash, slash, $spokenHost."
      }
    }

    private fun spellHostSlowly(host: String): String {
      val parts = host.split('.')
      return parts.joinToString(", dot, ") { segment -> spellTokenSlowly(segment) }
    }

    private fun spellTokenSlowly(token: String): String {
      return token.trim().map { ch ->
        when (ch) {
          '.' -> "dot"
          ':' -> "colon"
          '-' -> "dash"
          else -> ch.toString()
        }
      }.joinToString(", ")
    }
  }
}
