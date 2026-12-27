package com.example.lanfilebox

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import java.io.File
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class HostPlaybackState {
  STOPPED,
  PLAYING,
  PAUSED,
}

enum class RepeatMode {
  OFF,
  ALL,
  ONE,
}

data class HostAudioStatus(
  val state: HostPlaybackState = HostPlaybackState.STOPPED,
  val trackName: String = "",
  val trackPath: String = "",
  val positionMs: Int = 0,
  val durationMs: Int = 0,
  val queueIndex: Int = -1,
  val queueCount: Int = 0,
  val volumePercent: Int = 70,
  val shuffleEnabled: Boolean = false,
  val repeatMode: RepeatMode = RepeatMode.OFF,
  val sleepTimerActive: Boolean = false,
  val sleepTimerRemainingSec: Int = 0,
  val sleepTimerEndsAtMs: Long = 0L,
  val error: String = "",
)

data class HostAudioQueueTrack(
  val index: Int,
  val title: String,
  val artistOrFolder: String,
  val relPath: String,
  val filePath: String,
  val isCurrent: Boolean,
)

object HostAudioManager {

  private const val MAX_SCAN_TRACKS = 500
  private const val MAX_SCAN_DEPTH = 8
  private const val DEFAULT_SEEK_STEP_MS = 15_000
  private const val MEDIA_CHANNEL_ID = "lan_filebox_media_channel"
  private const val MEDIA_NOTIFICATION_ID = 4085
  private const val ACTION_MEDIA_PREV = "com.example.lanfilebox.MEDIA_PREV"
  private const val ACTION_MEDIA_TOGGLE = "com.example.lanfilebox.MEDIA_TOGGLE"
  private const val ACTION_MEDIA_NEXT = "com.example.lanfilebox.MEDIA_NEXT"
  private const val ACTION_MEDIA_STOP = "com.example.lanfilebox.MEDIA_STOP"

  private val audioExtensions =
    setOf("mp3", "m4a", "aac", "wav", "ogg", "flac", "opus")

  private val lock = Any()
  private var mediaPlayer: MediaPlayer? = null
  private var activeRootDir: File? = null
  private var orderedQueue: List<File> = emptyList()
  private var queue: List<File> = emptyList()
  private var queueIndex: Int = -1
  private var currentState: HostPlaybackState = HostPlaybackState.STOPPED
  private var shuffleEnabled: Boolean = false
  private var repeatMode: RepeatMode = RepeatMode.OFF
  private var currentError: String = ""
  private var cachedDurationMs: Int = 0
  private var appContextRef: Context? = null
  private var focusRequest: AudioFocusRequest? = null
  private var mediaSession: MediaSession? = null
  private var mediaActionReceiver: BroadcastReceiver? = null
  private var mediaChannelCreated: Boolean = false
  private val sleepHandler: Handler by lazy { Handler(Looper.getMainLooper()) }
  private var sleepRunnable: Runnable? = null
  private var sleepTimerEndsAtMs: Long = 0L

  private val _statusState = MutableStateFlow(HostAudioStatus())
  val statusState: StateFlow<HostAudioStatus> = _statusState.asStateFlow()

  private val _queueState = MutableStateFlow<List<HostAudioQueueTrack>>(emptyList())
  val queueState: StateFlow<List<HostAudioQueueTrack>> = _queueState.asStateFlow()

  fun isMediaSessionActive(): Boolean = synchronized(lock) { mediaSession?.isActive == true }

  fun dispatchMediaButtonAction(context: Context, action: String) {
    val appCtx = context.applicationContext
    when (action) {
      "play" -> resume(appCtx)
      "pause" -> pause(appCtx)
      "toggle" -> {
        val root = synchronized(lock) { activeRootDir } ?: appCtx.filesDir
        toggle(appCtx, root, root)
      }
      "next" -> next(appCtx)
      "prev", "previous" -> previous(appCtx)
      "ff", "forward" -> seekBy(appCtx, DEFAULT_SEEK_STEP_MS)
      "rew", "rewind", "back" -> seekBy(appCtx, -DEFAULT_SEEK_STEP_MS)
      "stop" -> stop(appCtx, clearQueue = false)
    }
  }

  private val focusListener =
    AudioManager.OnAudioFocusChangeListener { focusChange ->
      synchronized(lock) {
        when (focusChange) {
          AudioManager.AUDIOFOCUS_LOSS,
          AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
            val mp = mediaPlayer
            if (mp != null && currentState == HostPlaybackState.PLAYING) {
              runCatching {
                if (mp.isPlaying) mp.pause()
              }
              currentState = HostPlaybackState.PAUSED
              publishLocked(appContextRef)
            }
          }
          AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
            runCatching { mediaPlayer?.setVolume(0.3f, 0.3f) }
          }
          AudioManager.AUDIOFOCUS_GAIN -> {
            runCatching { mediaPlayer?.setVolume(1.0f, 1.0f) }
          }
        }
      }
    }

  fun isAudioFile(name: String): Boolean {
    val dot = name.lastIndexOf('.')
    if (dot < 0 || dot == name.length - 1) return false
    return name.substring(dot + 1).lowercase(Locale.US) in audioExtensions
  }

  fun snapshot(context: Context): HostAudioStatus {
    synchronized(lock) {
      appContextRef = context.applicationContext
      return buildStatusLocked(context.applicationContext)
    }
  }

  fun getStatusJson(context: Context): String {
    synchronized(lock) {
      appContextRef = context.applicationContext
      val status = buildStatusLocked(context.applicationContext)
      _statusState.value = status
      publishQueueLocked()
      return toJson(status)
    }
  }

  fun ensureQueueLoaded(context: Context, rootDir: File): List<HostAudioQueueTrack> {
    val appCtx = context.applicationContext
    val alreadyHasQueue =
      synchronized(lock) {
        appContextRef = appCtx
        if (activeRootDir == null) activeRootDir = rootDir
        queue.isNotEmpty()
      }
    if (!alreadyHasQueue) {
      val scanned = scanLibraryAudioFiles(rootDir)
      synchronized(lock) {
        appContextRef = appCtx
        activeRootDir = rootDir
        if (queue.isEmpty() && scanned.isNotEmpty()) {
          orderedQueue = scanned
          queue = if (shuffleEnabled) scanned.shuffled() else scanned
        }
        val st = buildStatusLocked(appCtx)
        _statusState.value = st
        publishQueueLocked()
        return _queueState.value
      }
    }
    return synchronized(lock) {
      publishQueueLocked()
      _queueState.value
    }
  }

  fun loadEmbeddedAlbumArt(filePath: String): ByteArray? {
    if (filePath.isBlank()) return null
    val retriever = MediaMetadataRetriever()
    return try {
      retriever.setDataSource(filePath)
      retriever.embeddedPicture
    } catch (_: Exception) {
      null
    } finally {
      runCatching { retriever.release() }
    }
  }

  fun playTargetOrAuto(
    context: Context,
    rootDir: File,
    targetFile: File?,
    browseDir: File?,
  ): Pair<Int, String> {
    synchronized(lock) {
      val appCtx = context.applicationContext
      appContextRef = appCtx
      activeRootDir = rootDir

      if (targetFile != null) {
        if (!targetFile.exists() || !targetFile.isFile) {
          currentError = "Audio file not found."
          val st = buildStatusLocked(appCtx)
          _statusState.value = st
          return 404 to toJson(st, ok = false)
        }
        if (!isAudioFile(targetFile.name)) {
          currentError = "Unsupported audio format."
          val st = buildStatusLocked(appCtx)
          _statusState.value = st
          return 400 to toJson(st, ok = false)
        }
        val folderQueue = scanFolderAudioFiles(targetFile.parentFile)
        val newQueue = if (folderQueue.isNotEmpty()) folderQueue else listOf(targetFile)
        val targetCanonical = targetFile.canonicalPath
        orderedQueue = newQueue
        if (shuffleEnabled) {
          val others = newQueue.filter { it.canonicalPath != targetCanonical }.shuffled()
          queue = listOf(targetFile) + others
          queueIndex = 0
        } else {
          val foundIdx = newQueue.indexOfFirst { it.canonicalPath == targetCanonical }
          queue = newQueue
          queueIndex = if (foundIdx >= 0) foundIdx else 0
        }
        return startQueueIndexLocked(appCtx, queueIndex)
      }

      // Play Music trigger without specific file path
      if (currentState == HostPlaybackState.PAUSED && mediaPlayer != null && queueIndex in queue.indices) {
        return resumeLocked(appCtx)
      }
      if (currentState == HostPlaybackState.PLAYING && mediaPlayer != null && queueIndex in queue.indices) {
        currentError = ""
        val st = buildStatusLocked(appCtx)
        _statusState.value = st
        return 200 to toJson(st, ok = true)
      }

      val initialQueue =
        scanFolderAudioFiles(browseDir).ifEmpty { scanLibraryAudioFiles(rootDir) }
      if (initialQueue.isEmpty()) {
        currentError = "No audio files found on host device."
        val st = buildStatusLocked(appCtx)
        _statusState.value = st
        return 404 to toJson(st, ok = false)
      }

      orderedQueue = initialQueue
      queue = if (shuffleEnabled) initialQueue.shuffled() else initialQueue
      queueIndex = 0
      return startQueueIndexLocked(appCtx, 0)
    }
  }

  fun pause(context: Context): Pair<Int, String> {
    synchronized(lock) {
      val appCtx = context.applicationContext
      appContextRef = appCtx
      val mp = mediaPlayer
      if (mp != null && currentState == HostPlaybackState.PLAYING) {
        runCatching {
          if (mp.isPlaying) mp.pause()
        }
        currentState = HostPlaybackState.PAUSED
      }
      currentError = ""
      val st = buildStatusLocked(appCtx)
      _statusState.value = st
      syncMediaSessionLocked(appCtx, st)
      return 200 to toJson(st, ok = true)
    }
  }

  fun resume(context: Context): Pair<Int, String> {
    synchronized(lock) {
      val appCtx = context.applicationContext
      appContextRef = appCtx
      return resumeLocked(appCtx)
    }
  }

  fun toggle(context: Context, rootDir: File, browseDir: File?): Pair<Int, String> {
    synchronized(lock) {
      val appCtx = context.applicationContext
      appContextRef = appCtx
      return when (currentState) {
        HostPlaybackState.PLAYING -> pause(appCtx)
        HostPlaybackState.PAUSED -> resumeLocked(appCtx)
        HostPlaybackState.STOPPED -> playTargetOrAuto(appCtx, rootDir, null, browseDir)
      }
    }
  }

  fun next(context: Context): Pair<Int, String> {
    synchronized(lock) {
      val appCtx = context.applicationContext
      appContextRef = appCtx
      if (queue.isEmpty()) {
        currentError = "Music queue is empty. Tap Play Music first."
        val st = buildStatusLocked(appCtx)
        _statusState.value = st
        return 404 to toJson(st, ok = false)
      }
      val nextIdx = (queueIndex + 1) % queue.size
      return startQueueIndexLocked(appCtx, nextIdx)
    }
  }

  fun previous(context: Context): Pair<Int, String> {
    synchronized(lock) {
      val appCtx = context.applicationContext
      appContextRef = appCtx
      if (queue.isEmpty()) {
        currentError = "Music queue is empty. Tap Play Music first."
        val st = buildStatusLocked(appCtx)
        _statusState.value = st
        return 404 to toJson(st, ok = false)
      }
      val prevIdx = if (queueIndex <= 0) queue.size - 1 else queueIndex - 1
      return startQueueIndexLocked(appCtx, prevIdx)
    }
  }

  fun seekBy(context: Context, deltaMs: Int = DEFAULT_SEEK_STEP_MS): Pair<Int, String> {
    synchronized(lock) {
      val appCtx = context.applicationContext
      appContextRef = appCtx
      val mp = mediaPlayer
      if (mp == null || currentState == HostPlaybackState.STOPPED) {
        currentError = "No active track to seek."
        val st = buildStatusLocked(appCtx)
        _statusState.value = st
        return 400 to toJson(st, ok = false)
      }
      val duration = readDurationLocked(mp)
      val currentPos = readPositionLocked(mp)
      val maxTarget = if (duration > 500) duration - 250 else duration.coerceAtLeast(0)
      val newPos = (currentPos + deltaMs).coerceIn(0, maxTarget.coerceAtLeast(0))
      runCatching { mp.seekTo(newPos) }
      currentError = ""
      val st = buildStatusLocked(appCtx)
      _statusState.value = st
      syncMediaSessionLocked(appCtx, st)
      return 200 to toJson(st, ok = true)
    }
  }

  fun seekTo(context: Context, positionMs: Int): Pair<Int, String> {
    synchronized(lock) {
      val appCtx = context.applicationContext
      appContextRef = appCtx
      val mp = mediaPlayer
      if (mp == null || currentState == HostPlaybackState.STOPPED) {
        currentError = "No active track to seek."
        val st = buildStatusLocked(appCtx)
        _statusState.value = st
        return 400 to toJson(st, ok = false)
      }
      val duration = readDurationLocked(mp)
      val maxTarget = if (duration > 500) duration - 250 else duration.coerceAtLeast(0)
      val clamped = positionMs.coerceIn(0, maxTarget.coerceAtLeast(0))
      runCatching { mp.seekTo(clamped) }
      currentError = ""
      val st = buildStatusLocked(appCtx)
      _statusState.value = st
      syncMediaSessionLocked(appCtx, st)
      return 200 to toJson(st, ok = true)
    }
  }

  fun adjustVolume(context: Context, deltaSteps: Int?, targetPercent: Int?): Pair<Int, String> {
    synchronized(lock) {
      val appCtx = context.applicationContext
      appContextRef = appCtx
      val am = appCtx.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
      if (am != null) {
        val maxVol = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val curVol = am.getStreamVolume(AudioManager.STREAM_MUSIC)
        val nextVol =
          when {
            targetPercent != null -> ((targetPercent.coerceIn(0, 100) / 100.0) * maxVol).toInt()
            deltaSteps != null -> (curVol + deltaSteps).coerceIn(0, maxVol)
            else -> curVol
          }
        runCatching { am.setStreamVolume(AudioManager.STREAM_MUSIC, nextVol, 0) }
      }
      val st = buildStatusLocked(appCtx)
      _statusState.value = st
      return 200 to toJson(st, ok = true)
    }
  }

  fun toggleShuffle(context: Context): Pair<Int, String> {
    synchronized(lock) {
      val appCtx = context.applicationContext
      appContextRef = appCtx
      shuffleEnabled = !shuffleEnabled
      val currentTrack = queue.getOrNull(queueIndex)
      if (orderedQueue.isNotEmpty()) {
        if (shuffleEnabled) {
          if (currentTrack != null) {
            val currentCanonical = currentTrack.canonicalPath
            val rest = orderedQueue.filter { it.canonicalPath != currentCanonical }.shuffled()
            queue = listOf(currentTrack) + rest
            queueIndex = 0
          } else {
            queue = orderedQueue.shuffled()
            queueIndex = 0
          }
        } else {
          queue = orderedQueue
          queueIndex =
            if (currentTrack != null) {
              val currentCanonical = currentTrack.canonicalPath
              queue.indexOfFirst { it.canonicalPath == currentCanonical }.coerceAtLeast(0)
            } else {
              0
            }
        }
      }
      currentError = ""
      val st = buildStatusLocked(appCtx)
      _statusState.value = st
      publishQueueLocked()
      return 200 to toJson(st, ok = true)
    }
  }

  fun cycleRepeat(context: Context): Pair<Int, String> {
    synchronized(lock) {
      val appCtx = context.applicationContext
      appContextRef = appCtx
      repeatMode =
        when (repeatMode) {
          RepeatMode.OFF -> RepeatMode.ALL
          RepeatMode.ALL -> RepeatMode.ONE
          RepeatMode.ONE -> RepeatMode.OFF
        }
      currentError = ""
      val st = buildStatusLocked(appCtx)
      _statusState.value = st
      return 200 to toJson(st, ok = true)
    }
  }

  fun selectTrack(context: Context, index: Int): Pair<Int, String> {
    synchronized(lock) {
      val appCtx = context.applicationContext
      appContextRef = appCtx
      if (queue.isEmpty()) {
        currentError = "Music queue is empty. Tap Play Music first."
        val st = buildStatusLocked(appCtx)
        _statusState.value = st
        return 404 to toJson(st, ok = false)
      }
      if (index !in queue.indices) {
        currentError = "Track index out of range."
        val st = buildStatusLocked(appCtx)
        _statusState.value = st
        return 404 to toJson(st, ok = false)
      }
      return startQueueIndexLocked(appCtx, index)
    }
  }

  fun getQueueJson(context: Context): String {
    synchronized(lock) {
      appContextRef = context.applicationContext
      val root = activeRootDir
      val sb = StringBuilder(queue.size * 80 + 64)
      sb.append("{\"ok\":true")
      sb.append(",\"shuffle\":").append(shuffleEnabled)
      sb.append(",\"repeat\":\"").append(repeatToString(repeatMode)).append('"')
      sb.append(",\"queueIndex\":").append(queueIndex)
      sb.append(",\"items\":[")
      queue.forEachIndexed { idx, file ->
        if (idx > 0) sb.append(',')
        val relPath =
          if (root != null) runCatching { StorageOperations.toRelativeWebPath(root, file) }.getOrDefault("")
          else ""
        sb.append("{\"index\":").append(idx)
        sb.append(",\"name\":\"").append(escapeJson(file.name)).append('"')
        sb.append(",\"path\":\"").append(escapeJson(relPath)).append('"')
        sb.append(",\"current\":").append(idx == queueIndex)
        sb.append('}')
      }
      sb.append("]}")
      return sb.toString()
    }
  }

  fun setSleepTimer(context: Context, minutes: Int): Pair<Int, String> {
    synchronized(lock) {
      val appCtx = context.applicationContext
      appContextRef = appCtx
      if (minutes < 0 || minutes > 240) {
        currentError = "Sleep timer must be between 0 and 240 minutes."
        val st = buildStatusLocked(appCtx)
        _statusState.value = st
        return 400 to toJson(st, ok = false)
      }
      cancelSleepTimerLocked()
      if (minutes > 0) {
        val delayMs = minutes * 60_000L
        sleepTimerEndsAtMs = System.currentTimeMillis() + delayMs
        val task = Runnable {
          stop(appCtx, clearQueue = false)
        }
        sleepRunnable = task
        sleepHandler.postDelayed(task, delayMs)
      }
      currentError = ""
      val st = buildStatusLocked(appCtx)
      _statusState.value = st
      return 200 to toJson(st, ok = true)
    }
  }

  private fun cancelSleepTimerLocked() {
    sleepRunnable?.let { sleepHandler.removeCallbacks(it) }
    sleepRunnable = null
    sleepTimerEndsAtMs = 0L
  }

  fun stop(context: Context? = null, clearQueue: Boolean = false): Pair<Int, String> {
    synchronized(lock) {
      val appCtx = context?.applicationContext ?: appContextRef
      cancelSleepTimerLocked()
      releasePlayerLocked(appCtx)
      currentState = HostPlaybackState.STOPPED
      currentError = ""
      cachedDurationMs = 0
      if (clearQueue) {
        orderedQueue = emptyList()
        queue = emptyList()
        queueIndex = -1
      }
      val st = buildStatusLocked(appCtx)
      _statusState.value = st
      publishQueueLocked()
      if (clearQueue) {
        releaseMediaSessionLocked(appCtx)
      } else if (appCtx != null) {
        syncMediaSessionLocked(appCtx, st)
      }
      return 200 to toJson(st, ok = true)
    }
  }

  fun release() {
    stop(appContextRef, clearQueue = true)
  }

  private fun resumeLocked(appCtx: Context): Pair<Int, String> {
    val mp = mediaPlayer
    if (mp == null || queueIndex !in queue.indices) {
      return if (queue.isNotEmpty()) {
        startQueueIndexLocked(appCtx, queueIndex.coerceIn(0, queue.lastIndex))
      } else {
        currentError = "No track loaded. Tap Play Music to scan and play."
        val st = buildStatusLocked(appCtx)
        _statusState.value = st
        404 to toJson(st, ok = false)
      }
    }
    requestAudioFocusLocked(appCtx)
    return try {
      mp.start()
      currentState = HostPlaybackState.PLAYING
      currentError = ""
      val st = buildStatusLocked(appCtx)
      _statusState.value = st
      syncMediaSessionLocked(appCtx, st)
      200 to toJson(st, ok = true)
    } catch (e: Exception) {
      currentError = e.message ?: "Unable to resume playback"
      val st = buildStatusLocked(appCtx)
      _statusState.value = st
      500 to toJson(st, ok = false)
    }
  }

  private fun startQueueIndexLocked(appCtx: Context, index: Int): Pair<Int, String> {
    if (index !in queue.indices) {
      currentError = "Track index out of range."
      val st = buildStatusLocked(appCtx)
      _statusState.value = st
      return 404 to toJson(st, ok = false)
    }
    val track = queue[index]
    if (!track.exists() || !track.isFile) {
      currentError = "Track file missing: ${track.name}"
      val st = buildStatusLocked(appCtx)
      _statusState.value = st
      return 404 to toJson(st, ok = false)
    }

    releasePlayerLocked(appCtx)
    queueIndex = index
    cachedDurationMs = 0

    val player = MediaPlayer()
    return try {
      player.setAudioAttributes(
        AudioAttributes.Builder()
          .setUsage(AudioAttributes.USAGE_MEDIA)
          .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
          .build()
      )
      runCatching { player.setWakeMode(appCtx, PowerManager.PARTIAL_WAKE_LOCK) }
      player.setDataSource(track.absolutePath)
      player.prepare()
      cachedDurationMs = runCatching { player.duration.coerceAtLeast(0) }.getOrDefault(0)
      player.setOnCompletionListener { completedPlayer ->
        synchronized(lock) {
          if (mediaPlayer !== completedPlayer) return@synchronized
          when {
            repeatMode == RepeatMode.ONE -> {
              startQueueIndexLocked(appCtx, queueIndex)
            }
            queueIndex + 1 < queue.size -> {
              startQueueIndexLocked(appCtx, queueIndex + 1)
            }
            repeatMode == RepeatMode.ALL && queue.isNotEmpty() -> {
              startQueueIndexLocked(appCtx, 0)
            }
            else -> {
              runCatching { completedPlayer.seekTo(0) }
              currentState = HostPlaybackState.STOPPED
              publishLocked(appCtx)
            }
          }
        }
      }
      player.setOnErrorListener { failedPlayer, what, extra ->
        synchronized(lock) {
          if (mediaPlayer !== failedPlayer) return@synchronized true
          currentError = "Playback error ($what/$extra)"
          currentState = HostPlaybackState.STOPPED
          releasePlayerLocked(appCtx)
          publishLocked(appCtx)
          true
        }
      }
      requestAudioFocusLocked(appCtx)
      player.start()
      mediaPlayer = player
      currentState = HostPlaybackState.PLAYING
      currentError = ""
      val st = buildStatusLocked(appCtx)
      _statusState.value = st
      publishQueueLocked()
      syncMediaSessionLocked(appCtx, st)
      200 to toJson(st, ok = true)
    } catch (e: Exception) {
      runCatching { player.release() }
      mediaPlayer = null
      currentState = HostPlaybackState.STOPPED
      currentError = "Unable to play '${track.name}': ${e.message ?: "unsupported or denied"}"
      val st = buildStatusLocked(appCtx)
      _statusState.value = st
      500 to toJson(st, ok = false)
    }
  }

  private fun releasePlayerLocked(appCtx: Context?) {
    mediaPlayer?.let { mp ->
      runCatching {
        if (mp.isPlaying) mp.stop()
      }
      runCatching { mp.reset() }
      runCatching { mp.release() }
    }
    mediaPlayer = null
    abandonAudioFocusLocked(appCtx)
  }

  @Suppress("DEPRECATION")
  private fun requestAudioFocusLocked(appCtx: Context) {
    val am = appCtx.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val req =
        AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
          .setAudioAttributes(
            AudioAttributes.Builder()
              .setUsage(AudioAttributes.USAGE_MEDIA)
              .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
              .build()
          )
          .setOnAudioFocusChangeListener(focusListener)
          .build()
      focusRequest = req
      runCatching { am.requestAudioFocus(req) }
    } else {
      runCatching {
        am.requestAudioFocus(
          focusListener,
          AudioManager.STREAM_MUSIC,
          AudioManager.AUDIOFOCUS_GAIN,
        )
      }
    }
  }

  @Suppress("DEPRECATION")
  private fun abandonAudioFocusLocked(appCtx: Context?) {
    val ctx = appCtx ?: return
    val am = ctx.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      focusRequest?.let { req -> runCatching { am.abandonAudioFocusRequest(req) } }
      focusRequest = null
    } else {
      runCatching { am.abandonAudioFocus(focusListener) }
    }
  }

  private fun readPositionLocked(mp: MediaPlayer?): Int {
    if (mp == null || currentState == HostPlaybackState.STOPPED) return 0
    return runCatching { mp.currentPosition.coerceAtLeast(0) }.getOrDefault(0)
  }

  private fun readDurationLocked(mp: MediaPlayer?): Int {
    if (mp == null) return cachedDurationMs
    val d = runCatching { mp.duration }.getOrDefault(-1)
    if (d > 0) cachedDurationMs = d
    return cachedDurationMs
  }

  private fun publishQueueLocked() {
    val root = activeRootDir
    val mapped =
      queue.mapIndexed { idx, file ->
        val relPath =
          if (root != null) runCatching { StorageOperations.toRelativeWebPath(root, file) }.getOrDefault("")
          else ""
        val cleanTitle = file.name.substringBeforeLast('.').ifBlank { file.name }
        val folder = file.parentFile?.name?.ifBlank { "Host Storage" } ?: "Host Storage"
        HostAudioQueueTrack(
          index = idx,
          title = cleanTitle,
          artistOrFolder = folder,
          relPath = relPath,
          filePath = file.absolutePath,
          isCurrent = idx == queueIndex,
        )
      }
    _queueState.value = mapped
  }

  private fun publishLocked(appCtx: Context?) {
    val st = buildStatusLocked(appCtx)
    _statusState.value = st
    publishQueueLocked()
    if (appCtx != null) {
      syncMediaSessionLocked(appCtx, st)
    }
  }

  private fun ensureMediaSessionLocked(appCtx: Context): MediaSession? {
    mediaSession?.let { return it }
    return runCatching {
      val session =
        MediaSession(appCtx, "LANFileBoxAudio").apply {
          setCallback(
            object : MediaSession.Callback() {
              override fun onPlay() {
                dispatchMediaButtonAction(appCtx, "play")
              }

              override fun onPause() {
                dispatchMediaButtonAction(appCtx, "pause")
              }

              override fun onSkipToNext() {
                dispatchMediaButtonAction(appCtx, "next")
              }

              override fun onSkipToPrevious() {
                dispatchMediaButtonAction(appCtx, "prev")
              }

              override fun onFastForward() {
                dispatchMediaButtonAction(appCtx, "ff")
              }

              override fun onRewind() {
                dispatchMediaButtonAction(appCtx, "rew")
              }

              override fun onSeekTo(pos: Long) {
                seekTo(appCtx, pos.toInt().coerceAtLeast(0))
              }

              override fun onStop() {
                dispatchMediaButtonAction(appCtx, "stop")
              }
            }
          )
        }
      mediaSession = session
      registerMediaActionReceiverLocked(appCtx)
      session
    }.getOrNull()
  }

  private fun registerMediaActionReceiverLocked(appCtx: Context) {
    if (mediaActionReceiver != null) return
    val receiver =
      object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
          val action = intent?.action ?: return
          when (action) {
            ACTION_MEDIA_PREV -> dispatchMediaButtonAction(appCtx, "prev")
            ACTION_MEDIA_TOGGLE -> dispatchMediaButtonAction(appCtx, "toggle")
            ACTION_MEDIA_NEXT -> dispatchMediaButtonAction(appCtx, "next")
            ACTION_MEDIA_STOP -> dispatchMediaButtonAction(appCtx, "stop")
          }
        }
      }
    val filter =
      IntentFilter().apply {
        addAction(ACTION_MEDIA_PREV)
        addAction(ACTION_MEDIA_TOGGLE)
        addAction(ACTION_MEDIA_NEXT)
        addAction(ACTION_MEDIA_STOP)
      }
    runCatching {
      ContextCompat.registerReceiver(
        appCtx,
        receiver,
        filter,
        ContextCompat.RECEIVER_NOT_EXPORTED,
      )
      mediaActionReceiver = receiver
    }
  }

  private fun ensureMediaChannelLocked(appCtx: Context) {
    if (mediaChannelCreated || Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
    runCatching {
      val nm = appCtx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
      val channel =
        NotificationChannel(
            MEDIA_CHANNEL_ID,
            appCtx.getString(R.string.media_notification_channel_name),
            NotificationManager.IMPORTANCE_LOW,
          )
          .apply {
            description = appCtx.getString(R.string.media_notification_channel_desc)
            setShowBadge(false)
          }
      nm.createNotificationChannel(channel)
      mediaChannelCreated = true
    }
  }

  private fun syncMediaSessionLocked(appCtx: Context, status: HostAudioStatus) {
    val nm = appCtx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
    if (status.state == HostPlaybackState.STOPPED) {
      mediaSession?.let { session ->
        runCatching {
          session.setPlaybackState(
            PlaybackState.Builder()
              .setActions(PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PLAY_PAUSE)
              .setState(PlaybackState.STATE_STOPPED, 0L, 0f)
              .build()
          )
          session.isActive = false
        }
      }
      runCatching { nm?.cancel(MEDIA_NOTIFICATION_ID) }
      return
    }

    val session = ensureMediaSessionLocked(appCtx) ?: return
    val track = queue.getOrNull(queueIndex)
    val cleanTitle =
      status.trackName.substringBeforeLast('.').ifBlank { "Host Audio" }
    val folderSubtitle =
      track?.parentFile?.name?.ifBlank { "LAN FileBox Audio" } ?: "LAN FileBox Audio"
    val queueLabel =
      if (status.queueCount > 0 && status.queueIndex >= 0) {
        "Track ${status.queueIndex + 1} of ${status.queueCount}"
      } else {
        "LAN FileBox"
      }

    val pbState =
      if (status.state == HostPlaybackState.PLAYING) {
        PlaybackState.STATE_PLAYING
      } else {
        PlaybackState.STATE_PAUSED
      }
    val actionsMask =
      PlaybackState.ACTION_PLAY or
        PlaybackState.ACTION_PAUSE or
        PlaybackState.ACTION_PLAY_PAUSE or
        PlaybackState.ACTION_SKIP_TO_NEXT or
        PlaybackState.ACTION_SKIP_TO_PREVIOUS or
        PlaybackState.ACTION_STOP or
        PlaybackState.ACTION_SEEK_TO or
        PlaybackState.ACTION_FAST_FORWARD or
        PlaybackState.ACTION_REWIND

    runCatching {
      session.setMetadata(
        MediaMetadata.Builder()
          .putString(MediaMetadata.METADATA_KEY_TITLE, cleanTitle)
          .putString(MediaMetadata.METADATA_KEY_ARTIST, folderSubtitle)
          .putString(MediaMetadata.METADATA_KEY_ALBUM, queueLabel)
          .putLong(MediaMetadata.METADATA_KEY_DURATION, status.durationMs.toLong().coerceAtLeast(0L))
          .build()
      )
      session.setPlaybackState(
        PlaybackState.Builder()
          .setActions(actionsMask)
          .setState(
            pbState,
            status.positionMs.toLong().coerceAtLeast(0L),
            if (status.state == HostPlaybackState.PLAYING) 1f else 0f,
          )
          .build()
      )
      session.isActive = true
    }

    if (nm != null) {
      ensureMediaChannelLocked(appCtx)
      runCatching {
        val openIntent =
          Intent(appCtx, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
          }
        val openPending =
          PendingIntent.getActivity(
            appCtx,
            10,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
          )
        fun actionPending(action: String, reqCode: Int): PendingIntent {
          val i = Intent(action).apply { setPackage(appCtx.packageName) }
          return PendingIntent.getBroadcast(
            appCtx,
            reqCode,
            i,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
          )
        }
        val isPlaying = status.state == HostPlaybackState.PLAYING
        val builder =
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(appCtx, MEDIA_CHANNEL_ID)
          } else {
            @Suppress("DEPRECATION") Notification.Builder(appCtx)
          }
        builder
          .setSmallIcon(R.drawable.ic_launcher_foreground)
          .setContentTitle(cleanTitle)
          .setContentText("$folderSubtitle • $queueLabel")
          .setContentIntent(openPending)
          .setOngoing(isPlaying)
          .setOnlyAlertOnce(true)
          .setVisibility(Notification.VISIBILITY_PUBLIC)
          .addAction(
            Notification.Action.Builder(
              android.R.drawable.ic_media_previous,
              "Previous",
              actionPending(ACTION_MEDIA_PREV, 11),
            ).build()
          )
          .addAction(
            Notification.Action.Builder(
              if (isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play,
              if (isPlaying) "Pause" else "Play",
              actionPending(ACTION_MEDIA_TOGGLE, 12),
            ).build()
          )
          .addAction(
            Notification.Action.Builder(
              android.R.drawable.ic_media_next,
              "Next",
              actionPending(ACTION_MEDIA_NEXT, 13),
            ).build()
          )
          .addAction(
            Notification.Action.Builder(
              android.R.drawable.ic_menu_close_clear_cancel,
              "Stop",
              actionPending(ACTION_MEDIA_STOP, 14),
            ).build()
          )
          .setStyle(
            Notification.MediaStyle()
              .setMediaSession(session.sessionToken)
              .setShowActionsInCompactView(0, 1, 2)
          )
        nm.notify(MEDIA_NOTIFICATION_ID, builder.build())
      }
    }
  }

  private fun releaseMediaSessionLocked(appCtx: Context?) {
    if (appCtx != null) {
      val nm = appCtx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
      runCatching { nm?.cancel(MEDIA_NOTIFICATION_ID) }
      mediaActionReceiver?.let { receiver ->
        runCatching { appCtx.unregisterReceiver(receiver) }
      }
    }
    mediaActionReceiver = null
    mediaSession?.let { session ->
      runCatching {
        session.isActive = false
        session.release()
      }
    }
    mediaSession = null
  }

  private fun buildStatusLocked(appCtx: Context?): HostAudioStatus {
    val track = queue.getOrNull(queueIndex)
    val root = activeRootDir
    val relPath =
      if (track != null && root != null) {
        runCatching { StorageOperations.toRelativeWebPath(root, track) }.getOrDefault("")
      } else {
        ""
      }
    val volumePct = readVolumePercent(appCtx)
    val nowMs = System.currentTimeMillis()
    val remMs = sleepTimerEndsAtMs - nowMs
    val timerActive = sleepTimerEndsAtMs > 0L && remMs > 0L
    if (sleepTimerEndsAtMs > 0L && !timerActive) {
      cancelSleepTimerLocked()
    }
    val remSec = if (timerActive) ((remMs + 999L) / 1000L).toInt().coerceAtLeast(1) else 0
    return HostAudioStatus(
      state = currentState,
      trackName = track?.name ?: "",
      trackPath = relPath,
      positionMs = readPositionLocked(mediaPlayer),
      durationMs = readDurationLocked(mediaPlayer),
      queueIndex = queueIndex,
      queueCount = queue.size,
      volumePercent = volumePct,
      shuffleEnabled = shuffleEnabled,
      repeatMode = repeatMode,
      sleepTimerActive = timerActive,
      sleepTimerRemainingSec = remSec,
      sleepTimerEndsAtMs = if (timerActive) sleepTimerEndsAtMs else 0L,
      error = currentError,
    )
  }

  private fun repeatToString(mode: RepeatMode): String =
    when (mode) {
      RepeatMode.OFF -> "off"
      RepeatMode.ALL -> "all"
      RepeatMode.ONE -> "one"
    }

  private fun readVolumePercent(appCtx: Context?): Int {
    val ctx = appCtx ?: return 70
    val am = ctx.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return 70
    val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
    val cur = am.getStreamVolume(AudioManager.STREAM_MUSIC).coerceIn(0, max)
    return ((cur * 100.0) / max).toInt().coerceIn(0, 100)
  }

  private fun scanFolderAudioFiles(dir: File?): List<File> {
    if (dir == null || !dir.exists() || !dir.isDirectory) return emptyList()
    val children = dir.listFiles() ?: return emptyList()
    return children
      .filter { it.isFile && isAudioFile(it.name) }
      .sortedBy { it.name.lowercase(Locale.US) }
  }

  private fun scanLibraryAudioFiles(rootDir: File): List<File> {
    val found = ArrayList<File>()
    fun walk(dir: File, depth: Int) {
      if (found.size >= MAX_SCAN_TRACKS || depth > MAX_SCAN_DEPTH) return
      val children = dir.listFiles() ?: return
      val sorted = children.sortedBy { it.name.lowercase(Locale.US) }
      for (entry in sorted) {
        if (found.size >= MAX_SCAN_TRACKS) return
        val name = entry.name
        if (name.startsWith(".")) continue
        if (entry.isDirectory) {
          if (name.equals("Android", ignoreCase = true) && depth == 0) continue
          walk(entry, depth + 1)
        } else if (entry.isFile && isAudioFile(name)) {
          found.add(entry)
        }
      }
    }
    walk(rootDir, 0)
    return found
  }

  private fun toJson(status: HostAudioStatus, ok: Boolean = true): String {
    val stateStr =
      when (status.state) {
        HostPlaybackState.PLAYING -> "playing"
        HostPlaybackState.PAUSED -> "paused"
        HostPlaybackState.STOPPED -> "stopped"
      }
    return buildString {
      append("{\"ok\":").append(ok)
      append(",\"state\":\"").append(stateStr).append('"')
      append(",\"trackName\":\"").append(escapeJson(status.trackName)).append('"')
      append(",\"trackPath\":\"").append(escapeJson(status.trackPath)).append('"')
      append(",\"positionMs\":").append(status.positionMs)
      append(",\"durationMs\":").append(status.durationMs)
      append(",\"queueIndex\":").append(status.queueIndex)
      append(",\"queueCount\":").append(status.queueCount)
      append(",\"volumePercent\":").append(status.volumePercent)
      append(",\"shuffle\":").append(status.shuffleEnabled)
      append(",\"repeat\":\"").append(repeatToString(status.repeatMode)).append('"')
      append(",\"sleepTimerActive\":").append(status.sleepTimerActive)
      append(",\"sleepTimerRemainingSec\":").append(status.sleepTimerRemainingSec)
      append(",\"sleepTimerEndsAtMs\":").append(status.sleepTimerEndsAtMs)
      append(",\"error\":\"").append(escapeJson(status.error)).append('"')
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
