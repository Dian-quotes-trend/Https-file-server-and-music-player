package com.example.ui.hub

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.pdf.PdfRenderer
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
import android.widget.VideoView
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode as AnimRepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import android.annotation.SuppressLint
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.automirrored.outlined.QueueMusic
import androidx.compose.material.icons.outlined.Shuffle
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import org.json.JSONObject
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.NavigateBefore
import androidx.compose.material.icons.automirrored.outlined.NavigateNext
import androidx.compose.material.icons.automirrored.outlined.RotateRight
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.AspectRatio
import androidx.compose.material.icons.outlined.BrightnessMedium
import androidx.compose.material.icons.outlined.ClosedCaption
import androidx.compose.material.icons.outlined.ClosedCaptionDisabled
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material.icons.outlined.Forward10
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.FullscreenExit
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.RepeatOne
import androidx.compose.material.icons.outlined.Replay10
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.SkipPrevious
import androidx.compose.material.icons.outlined.Slideshow
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Subtitles
import androidx.compose.material.icons.outlined.TextDecrease
import androidx.compose.material.icons.outlined.TextIncrease
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Unarchive
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.WrapText
import androidx.compose.material.icons.outlined.ZoomIn
import androidx.compose.material.icons.outlined.ZoomOut
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material3.AlertDialog
import androidx.compose.ui.res.stringResource
import com.example.R
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.example.lanfilebox.RepeatMode
import com.example.lanfilebox.StorageOperations
import com.example.lanfilebox.ThumbnailManager
import com.example.lanfilebox.hub.BrowserPreferences
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.security.MessageDigest
import java.util.Locale
import java.util.zip.ZipFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class SubtitleCue(
  val startMs: Long,
  val endMs: Long,
  val text: String,
)

/**
 * Parses SRT or WebVTT subtitle content into timed cues.
 */
fun parseSubtitles(raw: String): List<SubtitleCue> {
  val clean = raw.replace("\r\n", "\n").replace("\r", "\n").removePrefix("\uFEFF")
  val blocks = clean.split(Regex("\n{2,}"))
  val cues = ArrayList<SubtitleCue>()
  val timeLineRegex = Regex("""(\d{1,2}:)?\d{2}:\d{2}[.,]\d{1,3}\s*-->\s*(\d{1,2}:)?\d{2}:\d{2}[.,]\d{1,3}""")
  for (block in blocks) {
    val lines = block.lines().map { it.trim() }.filter { it.isNotEmpty() }
    if (lines.isEmpty()) continue
    val timeIdx = lines.indexOfFirst { timeLineRegex.containsMatchIn(it) }
    if (timeIdx < 0) continue
    val match = timeLineRegex.find(lines[timeIdx]) ?: continue
    val parts = match.value.split("-->").map { it.trim() }
    if (parts.size != 2) continue
    val startMs = parseTimestampMs(parts[0]) ?: continue
    val endMs = parseTimestampMs(parts[1]) ?: continue
    val text =
      lines.drop(timeIdx + 1)
        .joinToString("\n")
        .replace(Regex("<[^>]+>"), "")
        .trim()
    if (text.isNotEmpty() && endMs > startMs) {
      cues.add(SubtitleCue(startMs, endMs, text))
    }
  }
  return cues.sortedBy { it.startMs }
}

private fun parseTimestampMs(token: String): Long? {
  val normalized = token.replace(',', '.').substringBefore(' ').trim()
  val hms = normalized.split(':')
  return runCatching {
    when (hms.size) {
      3 -> {
        val h = hms[0].toLong()
        val m = hms[1].toLong()
        val secParts = hms[2].split('.')
        val s = secParts[0].toLong()
        val ms = secParts.getOrNull(1)?.padEnd(3, '0')?.take(3)?.toLong() ?: 0L
        ((h * 3600L) + (m * 60L) + s) * 1000L + ms
      }
      2 -> {
        val m = hms[0].toLong()
        val secParts = hms[1].split('.')
        val s = secParts[0].toLong()
        val ms = secParts.getOrNull(1)?.padEnd(3, '0')?.take(3)?.toLong() ?: 0L
        ((m * 60L) + s) * 1000L + ms
      }
      else -> null
    }
  }.getOrNull()
}

private fun formatDurationMs(ms: Long): String {
  val totalSec = (ms.coerceAtLeast(0L) / 1000L)
  val h = totalSec / 3600L
  val m = (totalSec % 3600L) / 60L
  val s = totalSec % 60L
  return if (h > 0L) String.format(Locale.US, "%d:%02d:%02d", h, m, s)
  else String.format(Locale.US, "%02d:%02d", m, s)
}

private fun setImmersiveFullscreen(context: Context, immersive: Boolean, landscape: Boolean? = null) {
  val activity = context as? Activity ?: return
  val window = activity.window ?: return
  val controller = WindowCompat.getInsetsController(window, window.decorView)
  if (immersive) {
    controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    controller.hide(WindowInsetsCompat.Type.systemBars())
  } else {
    controller.show(WindowInsetsCompat.Type.systemBars())
  }
  if (landscape != null) {
    activity.requestedOrientation =
      if (landscape) ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
      else ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
  }
}

private fun setWindowBrightness(context: Context, brightness: Float?) {
  val activity = context as? Activity ?: return
  val attrs = activity.window.attributes
  attrs.screenBrightness = brightness ?: -1f
  activity.window.attributes = attrs
}

private enum class VideoResizeMode(val label: String) {
  FIT("Fit"),
  FILL("Fill"),
  ZOOM("Zoom"),
}

@Composable
fun InAppVideoPlayerOverlay(
  playlist: List<Pair<StorageOperations.FileEntry, File>>,
  initialIndex: Int,
  onShareLink: (StorageOperations.FileEntry) -> Unit,
  onDelete: (StorageOperations.FileEntry) -> Unit,
  onClose: () -> Unit,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  var currentIndex by remember(initialIndex, playlist) {
    mutableIntStateOf(initialIndex.coerceIn(0, (playlist.size - 1).coerceAtLeast(0)))
  }
  val currentPair = playlist.getOrNull(currentIndex)
  if (currentPair == null) {
    LaunchedEffect(Unit) { onClose() }
    return
  }
  val (entry, file) = currentPair

  var videoViewRef by remember { mutableStateOf<VideoView?>(null) }
  var mediaPlayerRef by remember { mutableStateOf<MediaPlayer?>(null) }
  var isPlaying by remember { mutableStateOf(true) }
  var isBuffering by remember { mutableStateOf(true) }
  var errorText by remember { mutableStateOf<String?>(null) }
  var positionMs by remember { mutableLongStateOf(0L) }
  var durationMs by remember { mutableLongStateOf(0L) }
  var isSeeking by remember { mutableStateOf(false) }

  var controlsVisible by remember { mutableStateOf(true) }
  var controlsInteractionTick by remember { mutableIntStateOf(0) }
  var controlsLocked by remember { mutableStateOf(false) }
  var isFullscreen by remember { mutableStateOf(false) }
  var isMuted by remember { mutableStateOf(false) }
  var volume by remember { mutableFloatStateOf(1f) }
  var showBrightnessBar by remember { mutableStateOf(false) }
  var playerBrightness by remember { mutableFloatStateOf(0.8f) }
  var loopEnabled by remember { mutableStateOf(false) }
  var playbackSpeed by remember { mutableFloatStateOf(1.0f) }
  var showSpeedMenu by remember { mutableStateOf(false) }
  var resizeMode by remember { mutableStateOf(VideoResizeMode.FIT) }
  var doubleTapFeedback by remember { mutableStateOf<String?>(null) }
  var showInfoDialog by remember { mutableStateOf(false) }
  var showDeleteConfirm by remember { mutableStateOf(false) }

  // Subtitles
  var subtitleCues by remember(file) { mutableStateOf<List<SubtitleCue>>(emptyList()) }
  var subtitleName by remember(file) { mutableStateOf<String?>(null) }
  var subtitlesEnabled by remember { mutableStateOf(true) }
  var showSubtitleMenu by remember { mutableStateOf(false) }
  var showInAppSubtitlePicker by remember { mutableStateOf(false) }

  // Auto-detect matching .srt or .vtt beside the video file
  LaunchedEffect(file) {
    val autoSub =
      withContext(Dispatchers.IO) {
        val base = file.nameWithoutExtension
        val parent = file.parentFile ?: return@withContext null
        val candidates = listOf(File(parent, "$base.srt"), File(parent, "$base.vtt"))
        val hit = candidates.firstOrNull { it.exists() && it.isFile && it.length() <= 2 * 1024 * 1024L }
          ?: return@withContext null
        val text = runCatching { hit.readText() }.getOrNull() ?: return@withContext null
        hit.name to parseSubtitles(text)
      }
    if (autoSub != null && autoSub.second.isNotEmpty()) {
      subtitleName = autoSub.first
      subtitleCues = autoSub.second
      subtitlesEnabled = true
    } else {
      subtitleName = null
      subtitleCues = emptyList()
    }
  }

  fun bumpControls() {
    controlsVisible = true
    controlsInteractionTick++
  }

  fun applyAudioVolume(mp: MediaPlayer?) {
    val level = if (isMuted) 0f else volume.coerceIn(0f, 1f)
    runCatching { mp?.setVolume(level, level) }
  }

  fun applySpeed(mp: MediaPlayer?, speed: Float) {
    if (mp != null) {
      runCatching {
        val params = mp.playbackParams
        params.speed = speed
        mp.playbackParams = params
        if (!isPlaying) mp.pause()
      }
    }
  }

  // Auto-hide controls after 3.5s when playing
  LaunchedEffect(controlsVisible, isPlaying, controlsInteractionTick, controlsLocked) {
    if (controlsVisible && isPlaying && !showSpeedMenu && !showSubtitleMenu && !showInfoDialog && !showDeleteConfirm) {
      delay(3_500L)
      controlsVisible = false
    }
  }

  LaunchedEffect(doubleTapFeedback) {
    if (doubleTapFeedback != null) {
      delay(700L)
      doubleTapFeedback = null
    }
  }

  // Progress poll
  LaunchedEffect(videoViewRef, isPlaying, isSeeking) {
    while (true) {
      val vv = videoViewRef
      if (vv != null && !isSeeking) {
        runCatching {
          val pos = vv.currentPosition.toLong().coerceAtLeast(0L)
          val dur = vv.duration.toLong().coerceAtLeast(0L)
          positionMs = pos
          if (dur > 0L) durationMs = dur
        }
      }
      delay(250L)
    }
  }

  // Manage system bars & orientation cleanly
  LaunchedEffect(isFullscreen) {
    setImmersiveFullscreen(context, immersive = true, landscape = isFullscreen)
  }

  DisposableEffect(Unit) {
    setImmersiveFullscreen(context, immersive = true, landscape = null)
    onDispose {
      setImmersiveFullscreen(context, immersive = false, landscape = false)
      setWindowBrightness(context, null)
      runCatching { videoViewRef?.stopPlayback() }
    }
  }

  BackHandler {
    when {
      isFullscreen -> isFullscreen = false
      else -> onClose()
    }
  }

  val activeSubtitleText =
    remember(subtitleCues, positionMs, subtitlesEnabled) {
      if (!subtitlesEnabled || subtitleCues.isEmpty()) ""
      else subtitleCues.firstOrNull { positionMs in it.startMs..it.endMs }?.text.orEmpty()
    }

  val videoScale =
    when (resizeMode) {
      VideoResizeMode.FIT -> 1f
      VideoResizeMode.FILL -> 1.18f
      VideoResizeMode.ZOOM -> 1.4f
    }

  Box(
    modifier =
      Modifier.fillMaxSize()
        .background(Color.Black)
        .testTag("hub_video_player_overlay")
        .pointerInput(controlsLocked) {
          detectTapGestures(
            onTap = {
              if (controlsVisible) {
                controlsVisible = false
              } else {
                bumpControls()
              }
            },
            onDoubleTap = { offset ->
              if (controlsLocked) {
                bumpControls()
                return@detectTapGestures
              }
              val vv = videoViewRef ?: return@detectTapGestures
              val delta = if (offset.x < size.width / 2f) -10_000 else 10_000
              val next = (vv.currentPosition + delta).coerceIn(0, durationMs.toInt().coerceAtLeast(0))
              runCatching { vv.seekTo(next) }
              positionMs = next.toLong()
              doubleTapFeedback = if (delta < 0) "−10s" else "+10s"
              bumpControls()
            },
          )
        }
        .pointerInput(controlsLocked, playlist.size, currentIndex) {
          if (controlsLocked || playlist.size <= 1) return@pointerInput
          var dragAccum = 0f
          detectHorizontalDragGestures(
            onDragStart = { dragAccum = 0f },
            onHorizontalDrag = { _, dragAmount -> dragAccum += dragAmount },
            onDragEnd = {
              when {
                dragAccum < -110f && currentIndex < playlist.lastIndex -> {
                  currentIndex++
                  doubleTapFeedback = "Next ▶"
                  bumpControls()
                }
                dragAccum > 110f && currentIndex > 0 -> {
                  currentIndex--
                  doubleTapFeedback = "◀ Previous"
                  bumpControls()
                }
              }
              dragAccum = 0f
            },
          )
        },
  ) {
    // Video surface
    AndroidView(
      modifier =
        Modifier.fillMaxSize()
          .graphicsLayer(scaleX = videoScale, scaleY = videoScale),
      factory = { ctx ->
        VideoView(ctx).apply {
          setOnPreparedListener { mp ->
            mediaPlayerRef = mp
            mp.isLooping = loopEnabled
            durationMs = mp.duration.toLong().coerceAtLeast(0L)
            isBuffering = false
            errorText = null
            applyAudioVolume(mp)
            applySpeed(mp, playbackSpeed)
            start()
            isPlaying = true
            bumpControls()
          }
          setOnCompletionListener {
            if (loopEnabled) {
              seekTo(0)
              start()
            } else if (currentIndex < playlist.lastIndex) {
              currentIndex++
            } else {
              isPlaying = false
              controlsVisible = true
            }
          }
          setOnErrorListener { _, _, _ ->
            isBuffering = false
            errorText = "Unable to decode this video format."
            controlsVisible = true
            true
          }
        }
      },
      update = { vv ->
        videoViewRef = vv
        val targetPath = file.absolutePath
        if (vv.tag != targetPath) {
          vv.tag = targetPath
          isBuffering = true
          errorText = null
          positionMs = 0L
          durationMs = 0L
          vv.setVideoURI(Uri.fromFile(file))
          vv.start()
          isPlaying = true
        }
      },
    )

    if (isBuffering && errorText == null) {
      CircularProgressIndicator(
        color = Color.White,
        modifier = Modifier.align(Alignment.Center),
      )
    }

    if (errorText != null) {
      Column(
        modifier = Modifier.align(Alignment.Center).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Text(errorText.orEmpty(), color = Color.White, style = MaterialTheme.typography.bodyMedium)
        OutlinedButton(onClick = { onShareLink(entry) }) {
          Text("Copy Share Link", color = Color.White)
        }
      }
    }

    // Double-tap seek pill
    AnimatedVisibility(
      visible = doubleTapFeedback != null,
      enter = fadeIn(),
      exit = fadeOut(),
      modifier = Modifier.align(Alignment.Center),
    ) {
      Surface(shape = RoundedCornerShape(24.dp), color = Color.Black.copy(alpha = 0.72f)) {
        Text(
          text = doubleTapFeedback.orEmpty(),
          color = Color.White,
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.Bold,
          modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
        )
      }
    }

    // Timed Subtitles overlay
    if (activeSubtitleText.isNotEmpty()) {
      Box(
        modifier =
          Modifier.align(Alignment.BottomCenter)
            .padding(horizontal = 24.dp, vertical = if (controlsVisible) 130.dp else 32.dp),
      ) {
        Surface(
          shape = RoundedCornerShape(6.dp),
          color = Color.Black.copy(alpha = 0.68f),
        ) {
          Text(
            text = activeSubtitleText,
            color = Color.White,
            fontSize = 16.sp,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
          )
        }
      }
    }

    // Auto-hiding Controls Overlay
    AnimatedVisibility(
      visible = controlsVisible,
      enter = fadeIn(),
      exit = fadeOut(),
      modifier = Modifier.fillMaxSize(),
    ) {
      Box(modifier = Modifier.fillMaxSize()) {
        // Lock button (always accessible when controls visible)
        if (controlsLocked) {
          IconButton(
            onClick = {
              controlsLocked = false
              bumpControls()
            },
            modifier =
              Modifier.align(Alignment.CenterStart)
                .padding(16.dp)
                .background(Color.Black.copy(alpha = 0.55f), CircleShape),
          ) {
            Icon(Icons.Outlined.Lock, contentDescription = "Unlock player controls", tint = Color.White)
          }
        } else {
          // Top gradient bar
          Column(
            modifier =
              Modifier.align(Alignment.TopCenter)
                .fillMaxWidth()
                .background(
                  Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.78f), Color.Transparent))
                )
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 6.dp, vertical = 6.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              IconButton(onClick = onClose, modifier = Modifier.testTag("video_player_close")) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Close video", tint = Color.White)
              }
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = entry.name,
                  color = Color.White,
                  style = MaterialTheme.typography.titleSmall,
                  fontWeight = FontWeight.SemiBold,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                if (subtitleName != null) {
                  Text(
                    text = "CC: $subtitleName",
                    color = Color(0xFF93C5FD),
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
              }
              // Subtitles menu
              Box {
                IconButton(
                  onClick = {
                    showSubtitleMenu = true
                    bumpControls()
                  },
                  modifier = Modifier.testTag("video_player_subtitles"),
                ) {
                  Icon(
                    imageVector = if (subtitlesEnabled && subtitleCues.isNotEmpty()) Icons.Outlined.ClosedCaption else Icons.Outlined.ClosedCaptionDisabled,
                    contentDescription = "Subtitles",
                    tint = Color.White,
                  )
                }
                DropdownMenu(expanded = showSubtitleMenu, onDismissRequest = { showSubtitleMenu = false }) {
                  DropdownMenuItem(
                    text = { Text("Add subtitle file (.srt / .vtt)") },
                    leadingIcon = { Icon(Icons.Outlined.Subtitles, contentDescription = null) },
                    onClick = {
                      showSubtitleMenu = false
                      showInAppSubtitlePicker = true
                    },
                  )
                  if (subtitleCues.isNotEmpty()) {
                    DropdownMenuItem(
                      text = { Text(if (subtitlesEnabled) "Hide subtitles" else "Show subtitles") },
                      onClick = {
                        subtitlesEnabled = !subtitlesEnabled
                        showSubtitleMenu = false
                      },
                    )
                    DropdownMenuItem(
                      text = { Text("Clear subtitles") },
                      onClick = {
                        subtitleCues = emptyList()
                        subtitleName = null
                        showSubtitleMenu = false
                      },
                    )
                  }
                }
              }
              if (showInAppSubtitlePicker) {
                InAppFilePickerModal(
                  initialFile = file,
                  allowedExtensions = setOf("srt", "vtt"),
                  title = "Select Subtitle File",
                  onFileSelected = { selFile: File ->
                    scope.launch {
                      val loaded = withContext(Dispatchers.IO) { runCatching { selFile.readText() }.getOrNull() }
                      if (!loaded.isNullOrBlank()) {
                        val parsed = parseSubtitles(loaded)
                        if (parsed.isNotEmpty()) {
                          subtitleCues = parsed
                          subtitleName = selFile.name
                          subtitlesEnabled = true
                        }
                      }
                    }
                  },
                  onDismiss = { showInAppSubtitlePicker = false },
                )
              }
              // Speed menu
              Box {
                IconButton(
                  onClick = {
                    showSpeedMenu = true
                    bumpControls()
                  },
                  modifier = Modifier.testTag("video_player_speed"),
                ) {
                  Icon(Icons.Outlined.Speed, contentDescription = "Playback speed", tint = Color.White)
                }
                DropdownMenu(expanded = showSpeedMenu, onDismissRequest = { showSpeedMenu = false }) {
                  listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f).forEach { sp ->
                    DropdownMenuItem(
                      text = { Text("${if (playbackSpeed == sp) "✓ " else ""}${sp}×") },
                      onClick = {
                        playbackSpeed = sp
                        applySpeed(mediaPlayerRef, sp)
                        showSpeedMenu = false
                        bumpControls()
                      },
                    )
                  }
                }
              }
              IconButton(onClick = { onShareLink(entry); bumpControls() }) {
                Icon(Icons.Outlined.Link, contentDescription = "Share link", tint = Color.White)
              }
              IconButton(onClick = { showInfoDialog = true; bumpControls() }) {
                Icon(Icons.Outlined.Info, contentDescription = "Video info", tint = Color.White)
              }
              IconButton(onClick = { showDeleteConfirm = true; bumpControls() }) {
                Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete video", tint = Color(0xFFFCA5A5))
              }
            }
          }

          // Center transport buttons
          Row(
            modifier = Modifier.align(Alignment.Center),
            horizontalArrangement = Arrangement.spacedBy(20.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            if (playlist.size > 1) {
              IconButton(
                onClick = {
                  if (currentIndex > 0) currentIndex--
                  bumpControls()
                },
                enabled = currentIndex > 0,
                modifier = Modifier.background(Color.Black.copy(alpha = 0.45f), CircleShape),
              ) {
                Icon(Icons.Outlined.SkipPrevious, contentDescription = "Previous video", tint = Color.White, modifier = Modifier.size(30.dp))
              }
            }
            IconButton(
              onClick = {
                val vv = videoViewRef
                if (vv != null) {
                  val next = (vv.currentPosition - 10_000).coerceAtLeast(0)
                  vv.seekTo(next)
                  positionMs = next.toLong()
                }
                bumpControls()
              },
              modifier = Modifier.background(Color.Black.copy(alpha = 0.45f), CircleShape),
            ) {
              Icon(Icons.Outlined.Replay10, contentDescription = "Rewind 10 seconds", tint = Color.White, modifier = Modifier.size(30.dp))
            }
            Surface(
              shape = CircleShape,
              color = Color.Black.copy(alpha = 0.58f),
              modifier =
                Modifier.size(68.dp)
                  .clip(CircleShape)
                  .clickable {
                    val vv = videoViewRef
                    if (vv != null) {
                      if (isPlaying) {
                        vv.pause()
                        isPlaying = false
                      } else {
                        vv.start()
                        applySpeed(mediaPlayerRef, playbackSpeed)
                        isPlaying = true
                      }
                    }
                    bumpControls()
                  }
                  .testTag("video_player_play_pause"),
            ) {
              Box(contentAlignment = Alignment.Center) {
                Icon(
                  imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                  contentDescription = if (isPlaying) "Pause" else "Play",
                  tint = Color.White,
                  modifier = Modifier.size(40.dp),
                )
              }
            }
            IconButton(
              onClick = {
                val vv = videoViewRef
                if (vv != null) {
                  val next = (vv.currentPosition + 10_000).coerceAtMost(durationMs.toInt().coerceAtLeast(0))
                  vv.seekTo(next)
                  positionMs = next.toLong()
                }
                bumpControls()
              },
              modifier = Modifier.background(Color.Black.copy(alpha = 0.45f), CircleShape),
            ) {
              Icon(Icons.Outlined.Forward10, contentDescription = "Forward 10 seconds", tint = Color.White, modifier = Modifier.size(30.dp))
            }
            if (playlist.size > 1) {
              IconButton(
                onClick = {
                  if (currentIndex < playlist.lastIndex) currentIndex++
                  bumpControls()
                },
                enabled = currentIndex < playlist.lastIndex,
                modifier = Modifier.background(Color.Black.copy(alpha = 0.45f), CircleShape),
              ) {
                Icon(Icons.Outlined.SkipNext, contentDescription = "Next video", tint = Color.White, modifier = Modifier.size(30.dp))
              }
            }
          }

          // Bottom gradient bar (seek + utility controls)
          Column(
            modifier =
              Modifier.align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(
                  Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f)))
                )
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 12.dp, vertical = 8.dp),
          ) {
            if (showBrightnessBar) {
              Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Icon(Icons.Outlined.BrightnessMedium, contentDescription = "Brightness", tint = Color.White, modifier = Modifier.size(18.dp))
                Slider(
                  value = playerBrightness,
                  onValueChange = {
                    playerBrightness = it
                    setWindowBrightness(context, it.coerceIn(0.05f, 1f))
                    bumpControls()
                  },
                  modifier = Modifier.weight(1f),
                  colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = Color.White),
                )
              }
            }

            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Text(formatDurationMs(positionMs), color = Color.White, style = MaterialTheme.typography.labelSmall)
              Slider(
                value = if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f,
                onValueChange = { frac ->
                  isSeeking = true
                  positionMs = (frac * durationMs).toLong()
                  bumpControls()
                },
                onValueChangeFinished = {
                  videoViewRef?.seekTo(positionMs.toInt())
                  isSeeking = false
                  bumpControls()
                },
                modifier = Modifier.weight(1f).testTag("video_player_seekbar"),
                colors = SliderDefaults.colors(
                  thumbColor = MaterialTheme.colorScheme.primary,
                  activeTrackColor = MaterialTheme.colorScheme.primary,
                  inactiveTrackColor = Color.White.copy(alpha = 0.3f),
                ),
              )
              Text(formatDurationMs(durationMs), color = Color.White, style = MaterialTheme.typography.labelSmall)
            }

            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                  onClick = {
                    isMuted = !isMuted
                    applyAudioVolume(mediaPlayerRef)
                    bumpControls()
                  },
                ) {
                  Icon(
                    imageVector = if (isMuted) Icons.AutoMirrored.Outlined.VolumeOff else Icons.AutoMirrored.Outlined.VolumeUp,
                    contentDescription = if (isMuted) "Unmute" else "Mute",
                    tint = Color.White,
                  )
                }
                IconButton(
                  onClick = {
                    showBrightnessBar = !showBrightnessBar
                    bumpControls()
                  },
                ) {
                  Icon(Icons.Outlined.BrightnessMedium, contentDescription = "Brightness control", tint = if (showBrightnessBar) Color(0xFFFDE047) else Color.White)
                }
                IconButton(
                  onClick = {
                    loopEnabled = !loopEnabled
                    mediaPlayerRef?.isLooping = loopEnabled
                    bumpControls()
                  },
                ) {
                  Icon(
                    imageVector = if (loopEnabled) Icons.Outlined.RepeatOne else Icons.Outlined.Repeat,
                    contentDescription = "Toggle loop",
                    tint = if (loopEnabled) Color(0xFF93C5FD) else Color.White,
                  )
                }
                IconButton(
                  onClick = {
                    controlsLocked = true
                    bumpControls()
                  },
                ) {
                  Icon(Icons.Outlined.LockOpen, contentDescription = "Lock controls", tint = Color.White)
                }
              }
              Row(verticalAlignment = Alignment.CenterVertically) {
                FilterChip(
                  selected = resizeMode != VideoResizeMode.FIT,
                  onClick = {
                    resizeMode =
                      when (resizeMode) {
                        VideoResizeMode.FIT -> VideoResizeMode.FILL
                        VideoResizeMode.FILL -> VideoResizeMode.ZOOM
                        VideoResizeMode.ZOOM -> VideoResizeMode.FIT
                      }
                    bumpControls()
                  },
                  leadingIcon = { Icon(Icons.Outlined.AspectRatio, contentDescription = null, modifier = Modifier.size(16.dp)) },
                  label = { Text(resizeMode.label) },
                  modifier = Modifier.heightIn(min = 48.dp),
                )
                Spacer(modifier = Modifier.width(4.dp))
                IconButton(
                  onClick = {
                    isFullscreen = !isFullscreen
                    bumpControls()
                  },
                  modifier = Modifier.testTag("video_player_fullscreen"),
                ) {
                  Icon(
                    imageVector = if (isFullscreen) Icons.Outlined.FullscreenExit else Icons.Outlined.Fullscreen,
                    contentDescription = if (isFullscreen) "Exit fullscreen" else "Fullscreen landscape",
                    tint = Color.White,
                  )
                }
              }
            }
          }
        }
      }
    }
  }

  if (showInfoDialog) {
    AlertDialog(
      onDismissRequest = { showInfoDialog = false },
      title = { Text(entry.name, maxLines = 2, overflow = TextOverflow.Ellipsis) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text("Path: ${entry.path}", style = MaterialTheme.typography.bodySmall)
          Text("Size: ${BrowserPreferences.formatBytes(entry.size)}", style = MaterialTheme.typography.bodySmall)
          Text("Duration: ${formatDurationMs(durationMs)}", style = MaterialTheme.typography.bodySmall)
          Text("Speed: ${playbackSpeed}×", style = MaterialTheme.typography.bodySmall)
          Text("Modified: ${entry.modified}", style = MaterialTheme.typography.bodySmall)
        }
      },
      confirmButton = {
        TextButton(onClick = { showInfoDialog = false }) { Text("Close") }
      },
    )
  }

  if (showDeleteConfirm) {
    AlertDialog(
      onDismissRequest = { showDeleteConfirm = false },
      title = { Text("Delete video?") },
      text = { Text("Delete \"${entry.name}\"? This cannot be undone.") },
      confirmButton = {
        Button(
          onClick = {
            showDeleteConfirm = false
            onDelete(entry)
            onClose()
          },
        ) { Text("Delete") }
      },
      dismissButton = {
        TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") }
      },
    )
  }
}

@Composable
fun InAppAudioPlayerOverlay(
  playlist: List<Pair<StorageOperations.FileEntry, File>>,
  initialIndex: Int,
  onShareLink: (StorageOperations.FileEntry) -> Unit,
  onDelete: (StorageOperations.FileEntry) -> Unit,
  onPlayInBackground: ((StorageOperations.FileEntry, File) -> Unit)? = null,
  onClose: () -> Unit,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  var shuffleEnabled by remember { mutableStateOf(false) }
  var repeatMode by remember { mutableStateOf(RepeatMode.OFF) }
  var crossfadeEnabled by remember { mutableStateOf(true) }
  var showQueueSheet by remember { mutableStateOf(false) }

  val effectivePlaylist = remember(playlist, shuffleEnabled, initialIndex) {
    if (shuffleEnabled) {
      val initialItem = playlist.getOrNull(initialIndex) ?: playlist.firstOrNull()
      if (initialItem != null) {
        val others = playlist.filter { it.first.path != initialItem.first.path }.shuffled()
        listOf(initialItem) + others
      } else {
        playlist.shuffled()
      }
    } else {
      playlist
    }
  }

  var currentIndex by remember(initialIndex, effectivePlaylist, shuffleEnabled) {
    val initialEntry = playlist.getOrNull(initialIndex)?.first
    val foundIdx = effectivePlaylist.indexOfFirst { it.first.path == initialEntry?.path }
    mutableIntStateOf(if (foundIdx >= 0) foundIdx else 0)
  }

  val currentPair = effectivePlaylist.getOrNull(currentIndex)
  if (currentPair == null) {
    LaunchedEffect(Unit) { onClose() }
    return
  }
  val (entry, file) = currentPair

  var player by remember { mutableStateOf<MediaPlayer?>(null) }
  var fadingOutPlayer by remember { mutableStateOf<MediaPlayer?>(null) }
  var isPlaying by remember { mutableStateOf(false) }
  var positionMs by remember { mutableLongStateOf(0L) }
  var durationMs by remember { mutableLongStateOf(0L) }
  var isSeeking by remember { mutableStateOf(false) }
  var isMuted by remember { mutableStateOf(false) }
  var isCrossfading by remember { mutableStateOf(false) }
  var autoCrossfadeTriggeredFor by remember { mutableStateOf<String?>(null) }
  var artworkCache by remember { mutableStateOf<Map<String, Bitmap?>>(emptyMap()) }
  var showDeleteConfirm by remember { mutableStateOf(false) }

  val crossfadeDurationMs = 1800L

  LaunchedEffect(file) {
    if (!artworkCache.containsKey(file.absolutePath)) {
      val decoded =
        withContext(Dispatchers.IO) {
          val bytes = ThumbnailManager.getThumbnailBytes(file, context.cacheDir) ?: return@withContext null
          BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        }
      artworkCache = artworkCache + (file.absolutePath to decoded)
    }
  }

  fun releaseMediaPlayerSafely(mp: MediaPlayer?) {
    if (mp == null) return
    runCatching {
      if (mp.isPlaying) mp.stop()
    }
    runCatching { mp.release() }
  }

  var activeFadeJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }

  LaunchedEffect(file) {
    activeFadeJob?.cancel()
    activeFadeJob = null
    val previousPlayer = player
    val shouldFade = crossfadeEnabled && previousPlayer != null
    val mp =
      MediaPlayer().apply {
        setAudioAttributes(
          AudioAttributes.Builder()
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .build()
        )
        runCatching {
          setDataSource(file.absolutePath)
          prepare()
          durationMs = duration.toLong().coerceAtLeast(0L)
          positionMs = 0L
          isLooping = (repeatMode == RepeatMode.ONE)
          val startVol = if (isMuted || shouldFade) 0f else 1f
          setVolume(startVol, startVol)
          start()
          isPlaying = true
        }
        setOnCompletionListener {
          if (autoCrossfadeTriggeredFor == file.absolutePath) return@setOnCompletionListener
          when (repeatMode) {
            RepeatMode.ONE -> {
              runCatching {
                seekTo(0)
                start()
              }
            }
            RepeatMode.ALL -> {
              currentIndex = (currentIndex + 1) % effectivePlaylist.size
            }
            RepeatMode.OFF -> {
              if (currentIndex < effectivePlaylist.lastIndex) {
                currentIndex++
              } else {
                isPlaying = false
              }
            }
          }
        }
      }
    player = mp
    autoCrossfadeTriggeredFor = null

    if (shouldFade && previousPlayer != null) {
      releaseMediaPlayerSafely(fadingOutPlayer)
      fadingOutPlayer = previousPlayer
      isCrossfading = true
      activeFadeJob =
        scope.launch {
          val steps = 18
          val stepDelay = (crossfadeDurationMs / steps).coerceAtLeast(40L)
          for (i in 1..steps) {
            val fraction = i.toFloat() / steps.toFloat()
            val eased = fraction * fraction * (3f - 2f * fraction)
            val inVol = if (isMuted) 0f else eased
            val outVol = if (isMuted) 0f else (1f - eased)
            runCatching { mp.setVolume(inVol, inVol) }
            runCatching { previousPlayer.setVolume(outVol, outVol) }
            delay(stepDelay)
          }
          releaseMediaPlayerSafely(previousPlayer)
          if (fadingOutPlayer === previousPlayer) fadingOutPlayer = null
          isCrossfading = false
          activeFadeJob = null
        }
    } else {
      releaseMediaPlayerSafely(fadingOutPlayer)
      fadingOutPlayer = null
      releaseMediaPlayerSafely(previousPlayer)
      isCrossfading = false
    }
  }

  // Ensure both active and fading-out players are released when leaving the overlay.
  DisposableEffect(Unit) {
    onDispose {
      activeFadeJob?.cancel()
      activeFadeJob = null
      releaseMediaPlayerSafely(fadingOutPlayer)
      fadingOutPlayer = null
      releaseMediaPlayerSafely(player)
      player = null
    }
  }

  LaunchedEffect(repeatMode, player) {
    player?.isLooping = (repeatMode == RepeatMode.ONE)
  }

  LaunchedEffect(isMuted, player) {
    if (!isCrossfading) {
      val v = if (isMuted) 0f else 1f
      runCatching { player?.setVolume(v, v) }
    }
  }

  LaunchedEffect(player, isSeeking, crossfadeEnabled, repeatMode, currentIndex, effectivePlaylist.size) {
    while (true) {
      val mp = player
      if (mp != null && !isSeeking) {
        runCatching {
          val pos = mp.currentPosition.toLong().coerceAtLeast(0L)
          val dur = mp.duration.toLong().coerceAtLeast(0L)
          positionMs = pos
          durationMs = dur
          val canAdvance =
            repeatMode == RepeatMode.ALL || (repeatMode == RepeatMode.OFF && currentIndex < effectivePlaylist.lastIndex)
          if (
            crossfadeEnabled &&
              canAdvance &&
              isPlaying &&
              dur > crossfadeDurationMs * 3 &&
              dur - pos <= crossfadeDurationMs &&
              autoCrossfadeTriggeredFor != file.absolutePath
          ) {
            autoCrossfadeTriggeredFor = file.absolutePath
            currentIndex = (currentIndex + 1) % effectivePlaylist.size
          }
        }
      }
      delay(200L)
    }
  }

  BackHandler { onClose() }

  Surface(
    modifier = Modifier.fillMaxSize().testTag("hub_audio_player_overlay"),
    color = MaterialTheme.colorScheme.background,
  ) {
    Column(
      modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = 20.dp, vertical = 14.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onClose) {
          Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Close audio player")
        }
        Text("Audio Player", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))

        IconButton(
          onClick = { showQueueSheet = true },
          modifier = Modifier.testTag("audio_queue_button"),
        ) {
          Icon(Icons.AutoMirrored.Outlined.QueueMusic, contentDescription = "Audio Queue (${effectivePlaylist.size})")
        }

        if (onPlayInBackground != null) {
          TextButton(
            onClick = {
              runCatching { player?.pause() }
              releaseMediaPlayerSafely(fadingOutPlayer)
              fadingOutPlayer = null
              isPlaying = false
              onPlayInBackground(entry, file)
              onClose()
            },
            modifier = Modifier.heightIn(min = 48.dp).testTag("hub_audio_play_background"),
          ) {
            Text(stringResource(R.string.player_play_background))
          }
        }
        IconButton(onClick = { onShareLink(entry) }) {
          Icon(Icons.Outlined.Link, contentDescription = "Share link")
        }
        IconButton(onClick = { showDeleteConfirm = true }) {
          Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete", tint = MaterialTheme.colorScheme.error)
        }
      }
      Spacer(modifier = Modifier.weight(1f))

      // Smooth crossfading album art card with subtle breathing scale when playing
      val artScale by animateFloatAsState(
        targetValue = if (isPlaying) 1.0f else 0.94f,
        animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing),
        label = "audio_artwork_scale",
      )
      Crossfade(
        targetState = currentPair,
        animationSpec = tween(durationMillis = 480, easing = FastOutSlowInEasing),
        label = "audio_artwork_crossfade",
      ) { (artEntry, artFile) ->
        Surface(
          shape = RoundedCornerShape(28.dp),
          color = MaterialTheme.colorScheme.surfaceContainerHigh,
          tonalElevation = 6.dp,
          modifier =
            Modifier.size(216.dp)
              .graphicsLayer {
                scaleX = artScale
                scaleY = artScale
              }
              .pointerInput(effectivePlaylist.size, currentIndex) {
                if (effectivePlaylist.size <= 1) return@pointerInput
                var dragAccum = 0f
                detectHorizontalDragGestures(
                  onDragStart = { dragAccum = 0f },
                  onHorizontalDrag = { _, dragAmount -> dragAccum += dragAmount },
                  onDragEnd = {
                    if (dragAccum < -90f && currentIndex < effectivePlaylist.lastIndex) currentIndex++
                    else if (dragAccum > 90f && currentIndex > 0) currentIndex--
                    dragAccum = 0f
                  },
                )
              },
        ) {
          val art = artworkCache[artFile.absolutePath]
          if (art != null) {
            Image(
              bitmap = art.asImageBitmap(),
              contentDescription = artEntry.name,
              contentScale = ContentScale.Crop,
              modifier = Modifier.fillMaxSize(),
            )
          } else {
            Box(
              contentAlignment = Alignment.Center,
              modifier = Modifier.background(
                Brush.linearGradient(
                  listOf(
                    MaterialTheme.colorScheme.primaryContainer,
                    MaterialTheme.colorScheme.secondaryContainer,
                  )
                )
              ),
            ) {
              Icon(
                Icons.Outlined.MusicNote,
                contentDescription = null,
                modifier = Modifier.size(82.dp),
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
              )
            }
          }
        }
      }

      Spacer(modifier = Modifier.height(18.dp))

      // Live animated waveform visualizer seeded per track and synced to playback progress
      val trackProgress = if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
      AudioWaveformVisualizer(
        trackSeed = file.absolutePath.hashCode(),
        isPlaying = isPlaying,
        isMuted = isMuted,
        progress = trackProgress,
        modifier = Modifier.fillMaxWidth().height(54.dp).padding(horizontal = 4.dp).testTag("audio_waveform_visualizer"),
      )

      Spacer(modifier = Modifier.height(14.dp))

      Crossfade(
        targetState = entry to currentIndex,
        animationSpec = tween(durationMillis = 380, easing = FastOutSlowInEasing),
        label = "audio_title_crossfade",
      ) { (shownEntry, shownIdx) ->
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
          Text(
            shownEntry.name,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
          )
          Spacer(modifier = Modifier.height(4.dp))
          Text(
            buildString {
              append("${BrowserPreferences.formatBytes(shownEntry.size)} • Track ${shownIdx + 1}/${effectivePlaylist.size}")
              if (isCrossfading) append(" • Crossfading…")
            },
            style = MaterialTheme.typography.bodySmall,
            color = if (isCrossfading) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      Spacer(modifier = Modifier.height(14.dp))
      Slider(
        value = trackProgress,
        onValueChange = {
          isSeeking = true
          positionMs = (it * durationMs).toLong()
        },
        onValueChangeFinished = {
          player?.seekTo(positionMs.toInt())
          isSeeking = false
        },
        modifier = Modifier.fillMaxWidth(),
      )
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(formatDurationMs(positionMs), style = MaterialTheme.typography.labelSmall)
        Text(formatDurationMs(durationMs), style = MaterialTheme.typography.labelSmall)
      }
      Spacer(modifier = Modifier.height(12.dp))
      Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(
          onClick = { if (currentIndex > 0) currentIndex-- else if (effectivePlaylist.isNotEmpty()) currentIndex = effectivePlaylist.lastIndex },
          enabled = effectivePlaylist.size > 1,
        ) {
          Icon(Icons.Outlined.SkipPrevious, contentDescription = "Previous track", modifier = Modifier.size(32.dp))
        }
        IconButton(onClick = { player?.let { val p = (it.currentPosition - 10_000).coerceAtLeast(0); it.seekTo(p); positionMs = p.toLong() } }) {
          Icon(Icons.Outlined.Replay10, contentDescription = "Rewind 10s", modifier = Modifier.size(28.dp))
        }
        Surface(
          shape = CircleShape,
          color = MaterialTheme.colorScheme.primary,
          modifier =
            Modifier.size(64.dp).clip(CircleShape).clickable {
              player?.let { mp ->
                if (isPlaying) {
                  mp.pause()
                  isPlaying = false
                } else {
                  mp.start()
                  isPlaying = true
                }
              }
            },
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
              contentDescription = if (isPlaying) "Pause" else "Play",
              tint = MaterialTheme.colorScheme.onPrimary,
              modifier = Modifier.size(36.dp),
            )
          }
        }
        IconButton(onClick = { player?.let { val p = (it.currentPosition + 10_000).coerceAtMost(durationMs.toInt()); it.seekTo(p); positionMs = p.toLong() } }) {
          Icon(Icons.Outlined.Forward10, contentDescription = "Forward 10s", modifier = Modifier.size(28.dp))
        }
        IconButton(
          onClick = { if (currentIndex < effectivePlaylist.lastIndex) currentIndex++ else if (effectivePlaylist.isNotEmpty()) currentIndex = 0 },
          enabled = effectivePlaylist.size > 1,
        ) {
          Icon(Icons.Outlined.SkipNext, contentDescription = "Next track", modifier = Modifier.size(32.dp))
        }
      }
      Spacer(modifier = Modifier.height(12.dp))
      Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        FilterChip(
          selected = shuffleEnabled,
          onClick = { shuffleEnabled = !shuffleEnabled },
          leadingIcon = { Icon(Icons.Outlined.Shuffle, contentDescription = null, modifier = Modifier.size(16.dp)) },
          label = { Text("Shuffle") },
          modifier = Modifier.heightIn(min = 48.dp).testTag("audio_shuffle_button"),
        )
        FilterChip(
          selected = repeatMode != RepeatMode.OFF,
          onClick = {
            repeatMode = when (repeatMode) {
              RepeatMode.OFF -> RepeatMode.ALL
              RepeatMode.ALL -> RepeatMode.ONE
              RepeatMode.ONE -> RepeatMode.OFF
            }
          },
          leadingIcon = {
            Icon(
              when (repeatMode) {
                RepeatMode.ONE -> Icons.Outlined.RepeatOne
                else -> Icons.Outlined.Repeat
              },
              contentDescription = null,
              modifier = Modifier.size(16.dp),
            )
          },
          label = {
            Text(
              when (repeatMode) {
                RepeatMode.OFF -> "Repeat Off"
                RepeatMode.ALL -> "Repeat All"
                RepeatMode.ONE -> "Repeat One"
              }
            )
          },
          modifier = Modifier.heightIn(min = 48.dp).testTag("audio_repeat_button"),
        )
        FilterChip(
          selected = crossfadeEnabled,
          onClick = { crossfadeEnabled = !crossfadeEnabled },
          leadingIcon = { Icon(Icons.Outlined.GraphicEq, contentDescription = null, modifier = Modifier.size(16.dp)) },
          label = { Text(if (crossfadeEnabled) "Crossfade On" else "Crossfade Off") },
          modifier = Modifier.heightIn(min = 48.dp).testTag("audio_crossfade_button"),
        )
        FilterChip(
          selected = isMuted,
          onClick = {
            isMuted = !isMuted
            val v = if (isMuted) 0f else 1f
            runCatching { player?.setVolume(v, v) }
            runCatching { fadingOutPlayer?.setVolume(0f, 0f) }
          },
          leadingIcon = {
            Icon(
              if (isMuted) Icons.AutoMirrored.Outlined.VolumeOff else Icons.AutoMirrored.Outlined.VolumeUp,
              contentDescription = null,
              modifier = Modifier.size(16.dp),
            )
          },
          label = { Text(if (isMuted) "Muted" else "Sound") },
          modifier = Modifier.heightIn(min = 48.dp),
        )
      }
      Spacer(modifier = Modifier.weight(1f))
    }
  }

  if (showQueueSheet) {
    Dialog(
      onDismissRequest = { showQueueSheet = false },
      properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
      Surface(
        modifier = Modifier.fillMaxWidth().fillMaxHeight(0.75f).padding(16.dp),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
      ) {
        Column(modifier = Modifier.fillMaxSize().padding(20.dp)) {
          Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.AutoMirrored.Outlined.QueueMusic, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(modifier = Modifier.width(12.dp))
            Text(
              "Audio Queue (${effectivePlaylist.size} tracks)",
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.Bold,
              modifier = Modifier.weight(1f),
            )
            IconButton(onClick = { showQueueSheet = false }) {
              Icon(Icons.Outlined.Close, contentDescription = "Close queue")
            }
          }
          Spacer(modifier = Modifier.height(10.dp))
          Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            FilterChip(
              selected = shuffleEnabled,
              onClick = { shuffleEnabled = !shuffleEnabled },
              leadingIcon = { Icon(Icons.Outlined.Shuffle, contentDescription = null, modifier = Modifier.size(14.dp)) },
              label = { Text("Shuffle") },
              modifier = Modifier.heightIn(min = 48.dp),
            )
            FilterChip(
              selected = repeatMode != RepeatMode.OFF,
              onClick = {
                repeatMode = when (repeatMode) {
                  RepeatMode.OFF -> RepeatMode.ALL
                  RepeatMode.ALL -> RepeatMode.ONE
                  RepeatMode.ONE -> RepeatMode.OFF
                }
              },
              leadingIcon = { Icon(Icons.Outlined.Repeat, contentDescription = null, modifier = Modifier.size(14.dp)) },
              label = { Text(repeatMode.name) },
              modifier = Modifier.heightIn(min = 48.dp),
            )
            FilterChip(
              selected = crossfadeEnabled,
              onClick = { crossfadeEnabled = !crossfadeEnabled },
              leadingIcon = { Icon(Icons.Outlined.GraphicEq, contentDescription = null, modifier = Modifier.size(14.dp)) },
              label = { Text("Crossfade") },
              modifier = Modifier.heightIn(min = 48.dp),
            )
          }
          Spacer(modifier = Modifier.height(10.dp))
          HorizontalDivider()
          Spacer(modifier = Modifier.height(8.dp))
          LazyColumn(
            modifier = Modifier.fillMaxWidth().weight(1f),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            items(effectivePlaylist.size) { idx ->
              val (itemEntry, _) = effectivePlaylist[idx]
              val isCurrent = (idx == currentIndex)
              Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (isCurrent) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier
                  .fillMaxWidth()
                  .testTag("queue_track_item_$idx")
                  .clickable {
                    currentIndex = idx
                    showQueueSheet = false
                  },
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth().padding(12.dp),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  if (isCurrent) {
                    AnimatedMiniEqualizerBars(
                      isPlaying = isPlaying && !isMuted,
                      color = MaterialTheme.colorScheme.primary,
                      modifier = Modifier.size(24.dp),
                    )
                  } else {
                    Icon(
                      imageVector = Icons.Outlined.AudioFile,
                      contentDescription = null,
                      tint = MaterialTheme.colorScheme.onSurfaceVariant,
                      modifier = Modifier.size(24.dp),
                    )
                  }
                  Spacer(modifier = Modifier.width(12.dp))
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      itemEntry.name,
                      style = MaterialTheme.typography.bodyMedium,
                      fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                      color = if (isCurrent) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                      BrowserPreferences.formatBytes(itemEntry.size),
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                  if (isCurrent) {
                    Text(
                      if (isPlaying) "Playing" else "Paused",
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.primary,
                      fontWeight = FontWeight.Bold,
                    )
                  }
                }
              }
            }
          }
        }
      }
    }
  }

  if (showDeleteConfirm) {
    AlertDialog(
      onDismissRequest = { showDeleteConfirm = false },
      title = { Text("Delete audio?") },
      text = { Text("Delete \"${entry.name}\"?") },
      confirmButton = {
        Button(onClick = { showDeleteConfirm = false; onDelete(entry); onClose() }) { Text("Delete") }
      },
      dismissButton = { TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") } },
    )
  }
}

@Composable
private fun AudioWaveformVisualizer(
  trackSeed: Int,
  isPlaying: Boolean,
  isMuted: Boolean,
  progress: Float,
  modifier: Modifier = Modifier,
) {
  val barCount = 34
  val primaryColor = MaterialTheme.colorScheme.primary
  val tertiaryColor = MaterialTheme.colorScheme.tertiary
  val idleTrackColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)

  // Deterministic track signature so each song exhibits a distinct waveform profile.
  val baseAmplitudes = remember(trackSeed) {
    val rng = java.util.Random(trackSeed.toLong())
    FloatArray(barCount) { idx ->
      val centerWeight = 1f - kotlin.math.abs((idx / (barCount - 1f)) - 0.5f) * 0.55f
      ((0.28f + rng.nextFloat() * 0.68f) * centerWeight).coerceIn(0.18f, 0.96f)
    }
  }

  val infinite = rememberInfiniteTransition(label = "audio_wave_anim")
  val phase by infinite.animateFloat(
    initialValue = 0f,
    targetValue = (2.0 * kotlin.math.PI).toFloat(),
    animationSpec = infiniteRepeatable(
      animation = tween(durationMillis = 1600, easing = LinearEasing),
      repeatMode = AnimRepeatMode.Restart,
    ),
    label = "audio_wave_phase",
  )

  val energy by animateFloatAsState(
    targetValue = if (isPlaying && !isMuted) 1f else if (isPlaying) 0.35f else 0.14f,
    animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing),
    label = "audio_wave_energy",
  )

  Canvas(modifier = modifier) {
    val slotW = size.width / barCount
    val barW = (slotW * 0.56f).coerceAtLeast(3f)
    val midY = size.height / 2f
    val maxH = size.height * 0.92f
    val minH = size.height * 0.12f

    for (i in 0 until barCount) {
      val x = i * slotW + (slotW - barW) / 2f
      val barPos = i.toFloat() / (barCount - 1).coerceAtLeast(1)
      val waveMod =
        if (isPlaying) {
          val w1 = kotlin.math.sin(phase * 1.0f + i * 0.52f)
          val w2 = kotlin.math.sin(phase * 2.0f - i * 0.37f) * 0.45f
          (0.62f + (w1 + w2) * 0.28f).coerceIn(0.28f, 1.15f)
        } else {
          0.55f
        }
      val amp = (baseAmplitudes[i] * waveMod * energy).coerceIn(0f, 1f)
      val barH = (minH + (maxH - minH) * amp).coerceAtMost(maxH)
      val isPlayed = barPos <= progress
      val barColor =
        if (isPlayed) {
          Brush.verticalGradient(listOf(primaryColor, tertiaryColor))
        } else {
          Brush.verticalGradient(listOf(idleTrackColor, idleTrackColor))
        }
      drawRoundRect(
        brush = barColor,
        topLeft = Offset(x, midY - barH / 2f),
        size = Size(barW, barH),
        cornerRadius = CornerRadius(barW / 2f, barW / 2f),
      )
    }
  }
}

@Composable
private fun AnimatedMiniEqualizerBars(
  isPlaying: Boolean,
  color: Color,
  modifier: Modifier = Modifier,
) {
  val infinite = rememberInfiniteTransition(label = "queue_eq_anim")
  val t by infinite.animateFloat(
    initialValue = 0f,
    targetValue = (2.0 * kotlin.math.PI).toFloat(),
    animationSpec = infiniteRepeatable(
      animation = tween(durationMillis = 900, easing = LinearEasing),
      repeatMode = AnimRepeatMode.Restart,
    ),
    label = "queue_eq_phase",
  )

  Canvas(modifier = modifier) {
    val barCount = 4
    val gap = size.width * 0.1f
    val barW = (size.width - gap * (barCount - 1)) / barCount
    for (i in 0 until barCount) {
      val fraction =
        if (isPlaying) {
          0.28f + 0.65f * ((kotlin.math.sin(t + i * 1.15f) + 1f) / 2f)
        } else {
          0.22f
        }
      val h = (size.height * fraction).coerceAtLeast(barW)
      drawRoundRect(
        color = color,
        topLeft = Offset(i * (barW + gap), size.height - h),
        size = Size(barW, h),
        cornerRadius = CornerRadius(barW / 2f, barW / 2f),
      )
    }
  }
}

@Composable
fun InAppImageViewerOverlay(
  images: List<Pair<StorageOperations.FileEntry, File>>,
  initialIndex: Int,
  onShareLink: (StorageOperations.FileEntry) -> Unit,
  onDelete: (StorageOperations.FileEntry) -> Unit,
  onClose: () -> Unit,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  if (images.isEmpty()) {
    LaunchedEffect(Unit) { onClose() }
    return
  }

  val pagerState =
    rememberPagerState(
      initialPage = initialIndex.coerceIn(0, images.lastIndex),
      pageCount = { images.size },
    )
  val currentPair = images.getOrNull(pagerState.currentPage) ?: images.first()
  val (entry, _) = currentPair

  var controlsVisible by remember { mutableStateOf(true) }
  var interactionTick by remember { mutableIntStateOf(0) }
  var slideshowEnabled by remember { mutableStateOf(false) }
  var slideshowSeconds by remember { mutableIntStateOf(3) }
  var rotationDeg by remember(pagerState.currentPage) { mutableFloatStateOf(0f) }
  var zoomScale by remember(pagerState.currentPage) { mutableFloatStateOf(1f) }
  var panOffset by remember(pagerState.currentPage) { mutableStateOf(Offset.Zero) }
  var showInfoDialog by remember { mutableStateOf(false) }
  var showDeleteConfirm by remember { mutableStateOf(false) }

  LaunchedEffect(Unit) { setImmersiveFullscreen(context, immersive = true) }
  DisposableEffect(Unit) { onDispose { setImmersiveFullscreen(context, immersive = false) } }

  LaunchedEffect(controlsVisible, slideshowEnabled, interactionTick) {
    if (controlsVisible && !showInfoDialog && !showDeleteConfirm) {
      delay(if (slideshowEnabled) 2_000L else 4_000L)
      controlsVisible = false
    }
  }

  LaunchedEffect(slideshowEnabled, slideshowSeconds, images.size) {
    if (slideshowEnabled && images.size > 1) {
      while (slideshowEnabled) {
        delay(slideshowSeconds * 1_000L)
        val next = (pagerState.currentPage + 1) % images.size
        pagerState.animateScrollToPage(next)
      }
    }
  }

  BackHandler { onClose() }

  Box(
    modifier =
      Modifier.fillMaxSize()
        .background(Color.Black)
        .testTag("hub_image_viewer_overlay"),
  ) {
    HorizontalPager(
      state = pagerState,
      userScrollEnabled = zoomScale <= 1.02f,
      modifier = Modifier.fillMaxSize(),
    ) { page ->
      val (imgEntry, imgFile) = images[page]
      var bmp by remember(imgFile) { mutableStateOf<Bitmap?>(null) }
      LaunchedEffect(imgFile) {
        bmp = withContext(Dispatchers.IO) { decodeViewerBitmap(imgFile, maxDim = 2048) }
      }
      Box(
        modifier =
          Modifier.fillMaxSize()
            .pointerInput(page) {
              detectTapGestures(
                onTap = {
                  controlsVisible = !controlsVisible
                  interactionTick++
                },
                onDoubleTap = {
                  if (zoomScale > 1.05f) {
                    zoomScale = 1f
                    panOffset = Offset.Zero
                  } else {
                    zoomScale = 2.5f
                  }
                  interactionTick++
                },
              )
            }
            .pointerInput(page) {
              detectTransformGestures { _, pan, zoom, _ ->
                if (zoom != 1f || zoomScale > 1.02f) {
                  val nextScale = (zoomScale * zoom).coerceIn(1f, 5f)
                  zoomScale = nextScale
                  if (nextScale > 1f) {
                    panOffset += pan
                  } else {
                    panOffset = Offset.Zero
                  }
                }
              }
            },
        contentAlignment = Alignment.Center,
      ) {
        val loaded = bmp
        if (loaded != null) {
          Image(
            bitmap = loaded.asImageBitmap(),
            contentDescription = imgEntry.name,
            contentScale = ContentScale.Fit,
            modifier =
              Modifier.fillMaxSize()
                .graphicsLayer(
                  scaleX = if (page == pagerState.currentPage) zoomScale else 1f,
                  scaleY = if (page == pagerState.currentPage) zoomScale else 1f,
                  translationX = if (page == pagerState.currentPage) panOffset.x else 0f,
                  translationY = if (page == pagerState.currentPage) panOffset.y else 0f,
                  rotationZ = if (page == pagerState.currentPage) rotationDeg else 0f,
                ),
          )
        } else {
          CircularProgressIndicator(color = Color.White)
        }
      }
    }

    // Slideshow badge when playing with hidden controls
    if (slideshowEnabled && !controlsVisible) {
      Surface(
        shape = RoundedCornerShape(20.dp),
        color = Color.Black.copy(alpha = 0.6f),
        modifier = Modifier.align(Alignment.TopEnd).windowInsetsPadding(WindowInsets.safeDrawing).padding(12.dp),
      ) {
        Text("Slideshow • ${slideshowSeconds}s", color = Color.White, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp))
      }
    }

    // Auto-hiding top & bottom controls
    AnimatedVisibility(
      visible = controlsVisible,
      enter = fadeIn(),
      exit = fadeOut(),
      modifier = Modifier.fillMaxSize(),
    ) {
      Box(modifier = Modifier.fillMaxSize()) {
        Row(
          modifier =
            Modifier.align(Alignment.TopCenter)
              .fillMaxWidth()
              .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.8f), Color.Transparent)))
              .windowInsetsPadding(WindowInsets.safeDrawing)
              .padding(horizontal = 6.dp, vertical = 6.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          IconButton(onClick = onClose, modifier = Modifier.testTag("image_viewer_close")) {
            Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Close image viewer", tint = Color.White)
          }
          Column(modifier = Modifier.weight(1f)) {
            Text(entry.name, color = Color.White, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("${pagerState.currentPage + 1} / ${images.size} • ${BrowserPreferences.formatBytes(entry.size)}", color = Color.White.copy(alpha = 0.78f), style = MaterialTheme.typography.labelSmall)
          }
          IconButton(
            onClick = {
              val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
              cm.setPrimaryClip(ClipData.newPlainText("File name", entry.name))
              interactionTick++
            },
          ) {
            Icon(Icons.Outlined.ContentCopy, contentDescription = "Copy filename", tint = Color.White)
          }
          IconButton(onClick = { showInfoDialog = true }) {
            Icon(Icons.Outlined.Info, contentDescription = "Image info", tint = Color.White)
          }
        }

        Column(
          modifier =
            Modifier.align(Alignment.BottomCenter)
              .fillMaxWidth()
              .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.82f))))
              .windowInsetsPadding(WindowInsets.safeDrawing)
              .padding(horizontal = 12.dp, vertical = 10.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          if (slideshowEnabled) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.Center,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text("Interval: ", color = Color.White, style = MaterialTheme.typography.labelSmall)
              listOf(3, 5, 8).forEach { sec ->
                FilterChip(
                  selected = slideshowSeconds == sec,
                  onClick = { slideshowSeconds = sec; interactionTick++ },
                  label = { Text("${sec}s") },
                  modifier = Modifier.padding(horizontal = 3.dp).heightIn(min = 48.dp),
                )
              }
            }
          }
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            IconButton(
              onClick = {
                scope.launch {
                  if (pagerState.currentPage > 0) pagerState.animateScrollToPage(pagerState.currentPage - 1)
                }
                interactionTick++
              },
              enabled = pagerState.currentPage > 0,
            ) {
              Icon(Icons.AutoMirrored.Outlined.NavigateBefore, contentDescription = "Previous image", tint = Color.White)
            }
            IconButton(
              onClick = {
                slideshowEnabled = !slideshowEnabled
                interactionTick++
              },
              modifier = Modifier.testTag("image_viewer_slideshow"),
            ) {
              Icon(
                imageVector = if (slideshowEnabled) Icons.Filled.Pause else Icons.Outlined.Slideshow,
                contentDescription = if (slideshowEnabled) "Pause slideshow" else "Start slideshow",
                tint = if (slideshowEnabled) Color(0xFF93C5FD) else Color.White,
              )
            }
            IconButton(
              onClick = {
                rotationDeg = (rotationDeg + 90f) % 360f
                interactionTick++
              },
            ) {
              Icon(Icons.AutoMirrored.Outlined.RotateRight, contentDescription = "Rotate 90 degrees", tint = Color.White)
            }
            IconButton(onClick = { onShareLink(entry); interactionTick++ }) {
              Icon(Icons.Outlined.Link, contentDescription = "Share link", tint = Color.White)
            }
            IconButton(
              onClick = { showDeleteConfirm = true },
              modifier = Modifier.testTag("image_viewer_delete"),
            ) {
              Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete image", tint = Color(0xFFFCA5A5))
            }
            IconButton(
              onClick = {
                scope.launch {
                  if (pagerState.currentPage < images.lastIndex) pagerState.animateScrollToPage(pagerState.currentPage + 1)
                }
                interactionTick++
              },
              enabled = pagerState.currentPage < images.lastIndex,
            ) {
              Icon(Icons.AutoMirrored.Outlined.NavigateNext, contentDescription = "Next image", tint = Color.White)
            }
          }
        }
      }
    }
  }

  if (showInfoDialog) {
    AlertDialog(
      onDismissRequest = { showInfoDialog = false },
      title = { Text(entry.name, maxLines = 2, overflow = TextOverflow.Ellipsis) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text("Path: ${entry.path}", style = MaterialTheme.typography.bodySmall)
          Text("Size: ${BrowserPreferences.formatBytes(entry.size)}", style = MaterialTheme.typography.bodySmall)
          Text("Modified: ${entry.modified}", style = MaterialTheme.typography.bodySmall)
        }
      },
      confirmButton = { TextButton(onClick = { showInfoDialog = false }) { Text("Close") } },
    )
  }

  if (showDeleteConfirm) {
    AlertDialog(
      onDismissRequest = { showDeleteConfirm = false },
      title = { Text("Delete image?") },
      text = { Text("Delete \"${entry.name}\"? This cannot be undone.") },
      confirmButton = {
        Button(
          onClick = {
            showDeleteConfirm = false
            onDelete(entry)
            if (images.size <= 1) onClose()
          },
        ) { Text("Delete") }
      },
      dismissButton = { TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") } },
    )
  }
}

@Composable
fun InAppPdfViewerOverlay(
  entry: StorageOperations.FileEntry,
  file: File,
  onShareLink: (StorageOperations.FileEntry) -> Unit,
  onDelete: (StorageOperations.FileEntry) -> Unit,
  onClose: () -> Unit,
) {
  var pageIndex by remember { mutableIntStateOf(0) }
  var pageCount by remember { mutableIntStateOf(0) }
  var pageBitmap by remember { mutableStateOf<Bitmap?>(null) }
  var zoom by remember { mutableFloatStateOf(1f) }
  var errorText by remember { mutableStateOf<String?>(null) }
  var showDelete by remember { mutableStateOf(false) }

  LaunchedEffect(file, pageIndex) {
    val result =
      withContext(Dispatchers.IO) {
        runCatching {
          ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
            PdfRenderer(pfd).use { renderer ->
              val total = renderer.pageCount
              val safeIdx = pageIndex.coerceIn(0, (total - 1).coerceAtLeast(0))
              if (total <= 0) return@use 0 to null
              renderer.openPage(safeIdx).use { page ->
                val bmp = Bitmap.createBitmap((page.width * 2).coerceAtMost(2048), (page.height * 2).coerceAtMost(2800), Bitmap.Config.ARGB_8888)
                bmp.eraseColor(android.graphics.Color.WHITE)
                page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                total to bmp
              }
            }
          }
        }
      }
    result.onSuccess { (total, bmp) ->
      pageCount = total
      pageBitmap = bmp
      errorText = if (total == 0) "This PDF has no pages." else null
    }.onFailure {
      errorText = "Unable to render PDF inside app."
    }
  }

  BackHandler { onClose() }

  Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
    Column(modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Close PDF") }
        Column(modifier = Modifier.weight(1f)) {
          Text(entry.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
          Text("Page ${if (pageCount > 0) pageIndex + 1 else 0} / $pageCount", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        IconButton(onClick = { zoom = (zoom - 0.25f).coerceAtLeast(1f) }) { Icon(Icons.Outlined.ZoomOut, contentDescription = "Zoom out") }
        IconButton(onClick = { zoom = (zoom + 0.25f).coerceAtMost(3f) }) { Icon(Icons.Outlined.ZoomIn, contentDescription = "Zoom in") }
        IconButton(onClick = { onShareLink(entry) }) { Icon(Icons.Outlined.Link, contentDescription = "Share link") }
        IconButton(onClick = { showDelete = true }) { Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete", tint = MaterialTheme.colorScheme.error) }
      }
      Box(
        modifier = Modifier.weight(1f).fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerLow),
        contentAlignment = Alignment.Center,
      ) {
        val bmp = pageBitmap
        when {
          errorText != null -> Text(errorText.orEmpty(), color = MaterialTheme.colorScheme.error)
          bmp != null -> Image(
            bitmap = bmp.asImageBitmap(),
            contentDescription = "PDF page ${pageIndex + 1}",
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize().padding(8.dp).graphicsLayer(scaleX = zoom, scaleY = zoom),
          )
          else -> CircularProgressIndicator()
        }
      }
      Row(
        modifier = Modifier.fillMaxWidth().padding(10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        OutlinedButton(onClick = { if (pageIndex > 0) pageIndex-- }, enabled = pageIndex > 0, modifier = Modifier.heightIn(min = 48.dp)) {
          Icon(Icons.AutoMirrored.Outlined.NavigateBefore, contentDescription = null)
          Text("Prev")
        }
        Text("${pageIndex + 1} / $pageCount", style = MaterialTheme.typography.labelLarge)
        OutlinedButton(onClick = { if (pageIndex < pageCount - 1) pageIndex++ }, enabled = pageIndex < pageCount - 1, modifier = Modifier.heightIn(min = 48.dp)) {
          Text("Next")
          Icon(Icons.AutoMirrored.Outlined.NavigateNext, contentDescription = null)
        }
      }
    }
  }

  if (showDelete) {
    AlertDialog(
      onDismissRequest = { showDelete = false },
      title = { Text("Delete PDF?") },
      text = { Text("Delete \"${entry.name}\"?") },
      confirmButton = { Button(onClick = { showDelete = false; onDelete(entry); onClose() }) { Text("Delete") } },
      dismissButton = { TextButton(onClick = { showDelete = false }) { Text("Cancel") } },
    )
  }
}

@Composable
fun InAppZipViewerOverlay(
  entry: StorageOperations.FileEntry,
  file: File,
  onShareLink: (StorageOperations.FileEntry) -> Unit,
  onDelete: (StorageOperations.FileEntry) -> Unit,
  onExtracted: ((String) -> Unit)? = null,
  onClose: () -> Unit,
) {
  val scope = rememberCoroutineScope()
  var zipEntries by remember { mutableStateOf<List<Pair<String, Long>>>(emptyList()) }
  var isLoading by remember { mutableStateOf(true) }
  var errorText by remember { mutableStateOf<String?>(null) }
  var showExtractDialog by remember { mutableStateOf(false) }
  var extractFolderName by remember(file) {
    mutableStateOf(file.nameWithoutExtension.ifBlank { "extracted" })
  }
  var isExtracting by remember { mutableStateOf(false) }
  var statusMessage by remember { mutableStateOf<String?>(null) }

  LaunchedEffect(file) {
    val res =
      withContext(Dispatchers.IO) {
        runCatching {
          ZipFile(file).use { zf ->
            zf.entries().asSequence().take(500).map { it.name to it.size }.toList()
          }
        }
      }
    res.onSuccess { zipEntries = it }.onFailure { errorText = "Could not inspect archive." }
    isLoading = false
  }

  BackHandler { if (!isExtracting) onClose() }

  Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
    Column(modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
      Row(modifier = Modifier.fillMaxWidth().padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { if (!isExtracting) onClose() }) {
          Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Close archive")
        }
        Column(modifier = Modifier.weight(1f)) {
          Text(entry.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
          Text("${zipEntries.size} entries • ${BrowserPreferences.formatBytes(entry.size)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (onExtracted != null && !isLoading && errorText == null) {
          IconButton(
            onClick = { showExtractDialog = true },
            enabled = !isExtracting,
            modifier = Modifier.testTag("hub_zip_extract_button"),
          ) {
            Icon(Icons.Outlined.Unarchive, contentDescription = "Unarchive / Extract ZIP", tint = MaterialTheme.colorScheme.primary)
          }
        }
        IconButton(onClick = { onShareLink(entry) }) { Icon(Icons.Outlined.Link, contentDescription = "Share link") }
        IconButton(onClick = { onDelete(entry); onClose() }) { Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete", tint = MaterialTheme.colorScheme.error) }
      }
      if (isExtracting) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          CircularProgressIndicator(modifier = Modifier.size(18.dp))
          Text("Extracting archive…", style = MaterialTheme.typography.bodySmall)
        }
      }
      statusMessage?.let { msg ->
        Surface(
          color = MaterialTheme.colorScheme.primaryContainer,
          modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
          shape = RoundedCornerShape(10.dp),
        ) {
          Text(msg, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.padding(10.dp))
        }
      }
      HorizontalDivider()
      Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
        when {
          isLoading -> CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
          errorText != null -> Text(errorText.orEmpty(), modifier = Modifier.align(Alignment.Center), color = MaterialTheme.colorScheme.error)
          else -> LazyColumn(contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(zipEntries, key = { it.first }) { (name, sz) ->
              Surface(shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
                Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                  Icon(Icons.Outlined.FolderZip, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                  Text(name, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                  if (sz >= 0L) Text(BrowserPreferences.formatBytes(sz), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
              }
            }
          }
        }
      }
    }
  }

  if (showExtractDialog) {
    AlertDialog(
      onDismissRequest = { if (!isExtracting) showExtractDialog = false },
      title = { Text("Unarchive / Extract ZIP") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text("Extract contents into a folder beside this archive:", style = MaterialTheme.typography.bodySmall)
          OutlinedTextField(
            value = extractFolderName,
            onValueChange = { extractFolderName = it },
            label = { Text("Destination folder") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("hub_zip_extract_folder_input"),
          )
        }
      },
      confirmButton = {
        Button(
          onClick = {
            val cleanFolder =
              extractFolderName.trim()
                .replace('/', '_')
                .replace('\\', '_')
                .replace("..", "_")
                .ifBlank { file.nameWithoutExtension.ifBlank { "extracted" } }
            val parent = file.parentFile ?: return@Button
            showExtractDialog = false
            isExtracting = true
            statusMessage = null
            scope.launch {
              val res = withContext(Dispatchers.IO) { extractZipSafely(file, File(parent, cleanFolder)) }
              isExtracting = false
              res.onSuccess { count ->
                val msg = "Extracted $count item(s) to \"$cleanFolder\"."
                statusMessage = msg
                onExtracted?.invoke(msg)
              }.onFailure { err ->
                statusMessage = "Extract failed: ${err.message ?: "Unknown error"}"
              }
            }
          },
          modifier = Modifier.heightIn(min = 48.dp).testTag("hub_zip_extract_confirm"),
        ) {
          Text("Extract")
        }
      },
      dismissButton = {
        TextButton(onClick = { showExtractDialog = false }, modifier = Modifier.heightIn(min = 48.dp)) {
          Text("Cancel")
        }
      },
    )
  }
}

private fun extractZipSafely(zipFile: File, destDir: File): Result<Int> = runCatching {
  if (!destDir.exists() && !destDir.mkdirs()) {
    throw IllegalStateException("Cannot create destination folder.")
  }
  val destCanonical = destDir.canonicalPath + File.separator
  val maxEntries = 5_000
  val maxTotalBytes = 2L * 1024L * 1024L * 1024L
  var count = 0
  var totalWritten = 0L
  val buf = ByteArray(32 * 1024)
  ZipFile(zipFile).use { zf ->
    val iter = zf.entries()
    while (iter.hasMoreElements()) {
      val ze = iter.nextElement()
      if (count >= maxEntries) break
      val outFile = File(destDir, ze.name)
      val outCanon = outFile.canonicalPath
      // Strict Zip Slip guard: refuse entries escaping destination directory.
      if (outCanon != destDir.canonicalPath && !outCanon.startsWith(destCanonical)) {
        continue
      }
      if (ze.isDirectory) {
        outFile.mkdirs()
        continue
      }
      outFile.parentFile?.mkdirs()
      zf.getInputStream(ze).use { input ->
        FileOutputStream(outFile).use { output ->
          while (true) {
            val n = input.read(buf)
            if (n == -1) break
            totalWritten += n.toLong()
            if (totalWritten > maxTotalBytes) {
              throw IllegalStateException("Archive exceeds 2 GB safety limit.")
            }
            output.write(buf, 0, n)
          }
          output.flush()
        }
      }
      count++
    }
  }
  count
}

@Composable
fun InAppTextReaderOverlay(
  entry: StorageOperations.FileEntry,
  content: String,
  file: File? = null,
  startInEditMode: Boolean = false,
  onSave: ((StorageOperations.FileEntry, File, String) -> Unit)? = null,
  onOpenAsHtml: ((StorageOperations.FileEntry, File, String) -> Unit)? = null,
  onShareLink: (StorageOperations.FileEntry) -> Unit,
  onDelete: (StorageOperations.FileEntry) -> Unit,
  onClose: () -> Unit,
) {
  val context = LocalContext.current
  val canEdit = file != null && onSave != null
  var savedText by remember(content) { mutableStateOf(content) }
  var editedText by remember(content) { mutableStateOf(content) }
  var editMode by remember(content, startInEditMode) { mutableStateOf(startInEditMode && canEdit) }
  var showDiscardConfirm by remember { mutableStateOf(false) }
  var fontSizeSp by remember { mutableFloatStateOf(13f) }
  var wrapLines by remember { mutableStateOf(true) }
  var searchOpen by remember { mutableStateOf(false) }
  var searchText by remember { mutableStateOf("") }
  var statusNote by remember { mutableStateOf<String?>(null) }

  val isDirty = editMode && editedText != savedText
  val isHtmlFile =
    remember(entry.name) {
      val ext = entry.name.substringAfterLast('.', "").lowercase(Locale.US)
      ext == "html" || ext == "htm" || ext == "xhtml"
    }

  val displayed =
    remember(savedText, searchText) {
      if (searchText.isBlank()) savedText
      else savedText.lines().filter { it.contains(searchText, ignoreCase = true) }.joinToString("\n")
        .ifBlank { "No lines match \"$searchText\"." }
    }

  fun requestClose() {
    if (isDirty) showDiscardConfirm = true else onClose()
  }

  BackHandler { requestClose() }

  Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
    Column(modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
      Row(modifier = Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { requestClose() }) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Close reader") }
        Text(
          text = if (isDirty) "${entry.name} *" else entry.name,
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.Bold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f),
        )
        if (isHtmlFile && file != null && onOpenAsHtml != null) {
          IconButton(
            onClick = { onOpenAsHtml(entry, file, editedText) },
            modifier = Modifier.testTag("hub_text_preview_html"),
          ) {
            Icon(Icons.Outlined.Language, contentDescription = "Preview HTML", tint = MaterialTheme.colorScheme.primary)
          }
        }
        if (canEdit) {
          if (editMode) {
            IconButton(
              onClick = {
                val targetFile = file ?: return@IconButton
                savedText = editedText
                onSave?.invoke(entry, targetFile, editedText)
                statusNote = "Saved changes."
              },
              enabled = editedText != savedText,
              modifier = Modifier.testTag("hub_text_save_button"),
            ) {
              Icon(
                Icons.Outlined.Save,
                contentDescription = "Save file",
                tint = if (editedText != savedText) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
          IconButton(
            onClick = {
              editMode = !editMode
              searchOpen = false
            },
            modifier = Modifier.testTag("hub_text_edit_toggle"),
          ) {
            Icon(
              imageVector = if (editMode) Icons.Outlined.Visibility else Icons.Outlined.Edit,
              contentDescription = if (editMode) "Switch to read view" else "Edit file",
              tint = if (editMode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            )
          }
        }
        if (!editMode) {
          IconButton(onClick = { searchOpen = !searchOpen }) { Icon(Icons.Outlined.Search, contentDescription = "Search text") }
          IconButton(onClick = { wrapLines = !wrapLines }) { Icon(Icons.Outlined.WrapText, contentDescription = "Toggle line wrap") }
        }
        IconButton(onClick = { fontSizeSp = (fontSizeSp - 2f).coerceAtLeast(9f) }) { Icon(Icons.Outlined.TextDecrease, contentDescription = "Decrease text size") }
        IconButton(onClick = { fontSizeSp = (fontSizeSp + 2f).coerceAtMost(24f) }) { Icon(Icons.Outlined.TextIncrease, contentDescription = "Increase text size") }
        IconButton(onClick = {
          val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
          cm.setPrimaryClip(ClipData.newPlainText(entry.name, if (editMode) editedText else savedText))
          statusNote = "Copied to clipboard."
        }) { Icon(Icons.Outlined.ContentCopy, contentDescription = "Copy text") }
      }
      statusNote?.let { note ->
        Surface(
          color = MaterialTheme.colorScheme.primaryContainer,
          modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 2.dp),
          shape = RoundedCornerShape(8.dp),
        ) {
          Text(note, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
        }
      }
      if (!editMode && searchOpen) {
        OutlinedTextField(
          value = searchText,
          onValueChange = { searchText = it },
          placeholder = { Text("Filter matching lines…") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
        )
      }
      HorizontalDivider()
      if (editMode) {
        OutlinedTextField(
          value = editedText,
          onValueChange = {
            editedText = it
            statusNote = null
          },
          textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace, fontSize = fontSizeSp.sp),
          modifier =
            Modifier.weight(1f)
              .fillMaxWidth()
              .padding(8.dp)
              .testTag("hub_text_editor_field"),
        )
      } else {
        val vScroll = rememberScrollState()
        val hScroll = rememberScrollState()
        Text(
          text = displayed,
          style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace, fontSize = fontSizeSp.sp),
          modifier =
            Modifier.weight(1f)
              .fillMaxWidth()
              .verticalScroll(vScroll)
              .let { if (wrapLines) it else it.horizontalScroll(hScroll) }
              .padding(12.dp),
        )
      }
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        if (editMode && editedText != savedText) {
          TextButton(onClick = { editedText = savedText; statusNote = "Reverted unsaved changes." }) {
            Text("Revert")
          }
        } else {
          Spacer(modifier = Modifier.width(4.dp))
        }
        Row {
          TextButton(onClick = { onShareLink(entry) }) { Text("Share Link") }
          TextButton(onClick = { onDelete(entry); onClose() }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
        }
      }
    }
  }

  if (showDiscardConfirm) {
    AlertDialog(
      onDismissRequest = { showDiscardConfirm = false },
      title = { Text("Unsaved changes") },
      text = { Text("Save your edits to \"${entry.name}\" before closing?") },
      confirmButton = {
        Button(
          onClick = {
            val targetFile = file
            if (targetFile != null && onSave != null) {
              onSave(entry, targetFile, editedText)
            }
            showDiscardConfirm = false
            onClose()
          },
        ) { Text("Save & Close") }
      },
      dismissButton = {
        Row {
          TextButton(onClick = { showDiscardConfirm = false; onClose() }) {
            Text("Discard", color = MaterialTheme.colorScheme.error)
          }
          TextButton(onClick = { showDiscardConfirm = false }) { Text("Cancel") }
        }
      },
    )
  }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun InAppHtmlViewerOverlay(
  entry: StorageOperations.FileEntry,
  file: File,
  initialHtml: String,
  onEditSource: (StorageOperations.FileEntry, File, String) -> Unit,
  onShareLink: (StorageOperations.FileEntry) -> Unit,
  onDelete: (StorageOperations.FileEntry) -> Unit,
  onClose: () -> Unit,
) {
  var jsEnabled by remember { mutableStateOf(false) }
  var reloadTick by remember { mutableIntStateOf(0) }
  var currentHtml by remember(initialHtml) { mutableStateOf(initialHtml) }
  var webViewRef by remember { mutableStateOf<WebView?>(null) }

  DisposableEffect(Unit) {
    onDispose {
      runCatching {
        webViewRef?.stopLoading()
        webViewRef?.destroy()
      }
      webViewRef = null
    }
  }

  BackHandler { onClose() }

  Surface(modifier = Modifier.fillMaxSize().testTag("hub_html_viewer_overlay"), color = MaterialTheme.colorScheme.background) {
    Column(modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
      Row(
        modifier = Modifier.fillMaxWidth().padding(4.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        IconButton(onClick = onClose) {
          Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Close HTML viewer")
        }
        Column(modifier = Modifier.weight(1f)) {
          Text(entry.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
          Text(if (jsEnabled) "In-FSI HTML Preview (JS on)" else "In-FSI HTML Preview (Safe mode)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        FilterChip(
          selected = jsEnabled,
          onClick = { jsEnabled = !jsEnabled; reloadTick++ },
          label = { Text("JS", maxLines = 1) },
          modifier = Modifier.heightIn(min = 48.dp),
        )
        IconButton(onClick = {
          currentHtml = runCatching { file.readText() }.getOrDefault(currentHtml)
          reloadTick++
        }) {
          Icon(Icons.Outlined.Refresh, contentDescription = "Reload HTML")
        }
        IconButton(
          onClick = { onEditSource(entry, file, currentHtml) },
          modifier = Modifier.testTag("hub_html_edit_source_button"),
        ) {
          Icon(Icons.Outlined.Edit, contentDescription = "Edit HTML source", tint = MaterialTheme.colorScheme.primary)
        }
        IconButton(onClick = { onShareLink(entry) }) {
          Icon(Icons.Outlined.Link, contentDescription = "Share link")
        }
        IconButton(onClick = { onDelete(entry); onClose() }) {
          Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete", tint = MaterialTheme.colorScheme.error)
        }
      }
      HorizontalDivider()
      AndroidView(
        modifier = Modifier.weight(1f).fillMaxWidth(),
        factory = { ctx ->
          WebView(ctx).apply {
            settings.apply {
              allowFileAccess = false
              allowContentAccess = false
              @Suppress("DEPRECATION")
              allowFileAccessFromFileURLs = false
              @Suppress("DEPRECATION")
              allowUniversalAccessFromFileURLs = false
              javaScriptEnabled = jsEnabled
              domStorageEnabled = false
              loadWithOverviewMode = true
              useWideViewPort = true
              builtInZoomControls = true
              displayZoomControls = false
              cacheMode = WebSettings.LOAD_NO_CACHE
            }
            webViewClient = object : WebViewClient() {}
            loadDataWithBaseURL("https://local.fsi/", currentHtml, "text/html", "UTF-8", null)
            tag = "$reloadTick|$jsEnabled|${currentHtml.hashCode()}"
            webViewRef = this
          }
        },
        update = { wv ->
          val key = "$reloadTick|$jsEnabled|${currentHtml.hashCode()}"
          if (wv.tag != key) {
            wv.tag = key
            wv.settings.javaScriptEnabled = jsEnabled
            wv.loadDataWithBaseURL("https://local.fsi/", currentHtml, "text/html", "UTF-8", null)
          }
        },
      )
    }
  }
}

@Composable
fun InAppFileInspectorOverlay(
  entry: StorageOperations.FileEntry,
  file: File,
  onShareLink: (StorageOperations.FileEntry) -> Unit,
  onDelete: (StorageOperations.FileEntry) -> Unit,
  onClose: () -> Unit,
) {
  val scope = rememberCoroutineScope()
  var sha256 by remember { mutableStateOf<String?>(null) }
  var computingHash by remember { mutableStateOf(false) }
  var hexPreview by remember { mutableStateOf("") }

  LaunchedEffect(file) {
    hexPreview =
      withContext(Dispatchers.IO) {
        runCatching {
          RandomAccessFile(file, "r").use { raf ->
            val buf = ByteArray(192.coerceAtMost(file.length().toInt().coerceAtLeast(0)))
            val n = raf.read(buf)
            if (n <= 0) "Empty file"
            else buf.take(n).chunked(8).joinToString("\n") { chunk ->
              val hex = chunk.joinToString(" ") { String.format(Locale.US, "%02X", it.toInt() and 0xFF) }
              val ascii = chunk.map { b -> val c = b.toInt() and 0xFF; if (c in 32..126) c.toChar() else '.' }.joinToString("")
              "$hex  |$ascii|"
            }
          }
        }.getOrDefault("Preview unavailable.")
      }
  }

  BackHandler { onClose() }

  Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
    Column(
      modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).verticalScroll(rememberScrollState()).padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Close inspector") }
        Text("File Inspector", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
      }
      Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainer, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)), modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text(entry.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
          Text("Path: ${entry.path}", style = MaterialTheme.typography.bodySmall)
          Text("Type: ${entry.kind} (${file.extension.uppercase(Locale.US).ifBlank { "BINARY" }})", style = MaterialTheme.typography.bodySmall)
          Text("Size: ${BrowserPreferences.formatBytes(entry.size)} (${entry.size} bytes)", style = MaterialTheme.typography.bodySmall)
          Text("Modified: ${entry.modified}", style = MaterialTheme.typography.bodySmall)
        }
      }
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = { onShareLink(entry) }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Share Link") }
        OutlinedButton(
          onClick = {
            if (computingHash) return@OutlinedButton
            computingHash = true
            scope.launch {
              sha256 =
                withContext(Dispatchers.IO) {
                  runCatching {
                    val md = MessageDigest.getInstance("SHA-256")
                    file.inputStream().use { input ->
                      val buf = ByteArray(64 * 1024)
                      while (true) {
                        val n = input.read(buf)
                        if (n == -1) break
                        md.update(buf, 0, n)
                      }
                    }
                    md.digest().joinToString("") { String.format(Locale.US, "%02x", it.toInt() and 0xFF) }
                  }.getOrDefault("Error computing checksum")
                }
              computingHash = false
            }
          },
          modifier = Modifier.heightIn(min = 48.dp),
        ) { Text(if (computingHash) "Hashing…" else "Compute SHA-256") }
        OutlinedButton(onClick = { onDelete(entry); onClose() }, modifier = Modifier.heightIn(min = 48.dp)) {
          Text("Delete", color = MaterialTheme.colorScheme.error)
        }
      }
      sha256?.let { hash ->
        Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
          Text("SHA-256: $hash", style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace), modifier = Modifier.padding(10.dp))
        }
      }
      Text("Header Preview (Hex)", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
      Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
        Text(hexPreview, style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace, fontSize = 11.sp), modifier = Modifier.padding(10.dp))
      }
    }
  }
}

private fun decodeViewerBitmap(file: File, maxDim: Int): Bitmap? {
  return runCatching {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.absolutePath, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sample = 1
    while (bounds.outWidth / sample > maxDim || bounds.outHeight / sample > maxDim) {
      sample *= 2
    }
    BitmapFactory.decodeFile(file.absolutePath, BitmapFactory.Options().apply { inSampleSize = sample })
  }.getOrNull()
}

@Composable
private fun InAppFilePickerModal(
  initialFile: File,
  allowedExtensions: Set<String>,
  title: String,
  onFileSelected: (File) -> Unit,
  onDismiss: () -> Unit,
) {
  var currentDir by remember { mutableStateOf(initialFile.parentFile?.takeIf { it.exists() && it.isDirectory } ?: initialFile) }
  val files =
    remember(currentDir) {
      runCatching {
        currentDir.listFiles()?.sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() })) ?: emptyList()
      }.getOrDefault(emptyList())
    }

  Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
    Surface(
      modifier = Modifier.fillMaxWidth(0.92f).heightIn(max = 520.dp).clip(RoundedCornerShape(20.dp)),
      color = MaterialTheme.colorScheme.surface,
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
      Column(
        modifier = Modifier.fillMaxWidth().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
          IconButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
            Icon(Icons.Outlined.Close, contentDescription = "Close")
          }
        }
        Text(
          text = currentDir.absolutePath,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.primary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        HorizontalDivider()

        LazyColumn(
          modifier = Modifier.fillMaxWidth().weight(1f),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          if (currentDir.parentFile != null) {
            item {
              Surface(
                onClick = { currentDir = currentDir.parentFile!! },
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  Icon(Icons.Outlined.Folder, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                  Text(".. (Parent Folder)", style = MaterialTheme.typography.bodyMedium)
                }
              }
            }
          }
          items(files, key = { it.absolutePath }) { f ->
            val isDir = f.isDirectory
            val ext = f.extension.lowercase()
            val valid = isDir || ext in allowedExtensions
            if (valid) {
              Surface(
                onClick = {
                  if (isDir) {
                    currentDir = f
                  } else {
                    onFileSelected(f)
                    onDismiss()
                  }
                },
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  Icon(
                    imageVector = if (isDir) Icons.Outlined.Folder else Icons.Outlined.Description,
                    contentDescription = null,
                    tint = if (isDir) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary,
                  )
                  Column(modifier = Modifier.weight(1f)) {
                    Text(f.name, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (!isDir) {
                      Text(BrowserPreferences.formatBytes(f.length()), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                  }
                }
              }
            }
          }
        }
      }
    }
  }
}

