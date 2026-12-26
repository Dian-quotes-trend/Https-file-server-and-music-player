package com.example.ui

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaPlayer
import android.net.Uri
import android.util.LruCache
import android.widget.MediaController
import android.widget.VideoView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Poll
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.lanfilebox.whatsapp.WaMessageItem
import com.example.lanfilebox.whatsapp.WhatsAppViewModel
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val waBitmapCache = object : LruCache<String, Bitmap>(24) {}

private val waAvatarColors =
  listOf(
    Color(0xFF00A884),
    Color(0xFF1E88E5),
    Color(0xFF5E35B1),
    Color(0xFFD81B60),
    Color(0xFFFB8C00),
    Color(0xFF00897B),
    Color(0xFF3949AB),
    Color(0xFF6D4C41),
  )

@Composable
fun WaAvatar(name: String, size: Dp = 44.dp, modifier: Modifier = Modifier) {
  val clean = name.trim().ifBlank { "WA" }
  val parts = clean.split(Regex("\\s+")).filter { it.isNotBlank() }
  val initials =
    if (parts.size >= 2) {
      "${parts[0].first().uppercaseChar()}${parts[1].first().uppercaseChar()}"
    } else {
      clean.take(2).uppercase()
    }
  val bg = waAvatarColors[abs(clean.hashCode()) % waAvatarColors.size]
  Box(
    modifier = modifier.size(size).clip(CircleShape).background(bg),
    contentAlignment = Alignment.Center,
  ) {
    Text(
      text = initials,
      color = Color.White,
      fontWeight = FontWeight.SemiBold,
      style = if (size >= 44.dp) MaterialTheme.typography.titleSmall else MaterialTheme.typography.labelMedium,
    )
  }
}

fun formatWaTimestamp(epochSeconds: Long, includeDateForOlder: Boolean = true): String {
  if (epochSeconds <= 0L) return ""
  val ms = if (epochSeconds > 10_000_000_000L) epochSeconds else epochSeconds * 1000L
  val now = Calendar.getInstance()
  val target = Calendar.getInstance().apply { timeInMillis = ms }
  val sameDay =
    now.get(Calendar.YEAR) == target.get(Calendar.YEAR) &&
      now.get(Calendar.DAY_OF_YEAR) == target.get(Calendar.DAY_OF_YEAR)
  if (sameDay || !includeDateForOlder) {
    return SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(ms))
  }
  val yesterday = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }
  if (yesterday.get(Calendar.YEAR) == target.get(Calendar.YEAR) &&
    yesterday.get(Calendar.DAY_OF_YEAR) == target.get(Calendar.DAY_OF_YEAR)
  ) {
    return "Yesterday"
  }
  return SimpleDateFormat("dd/MM/yy", Locale.getDefault()).format(Date(ms))
}

fun formatWaDuration(seconds: Int): String {
  if (seconds <= 0) return "0:00"
  val m = seconds / 60
  val s = seconds % 60
  return "%d:%02d".format(m, s)
}

fun formatWaBytes(bytes: Long): String {
  if (bytes <= 0L) return ""
  return when {
    bytes >= 1024L * 1024L -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
    bytes >= 1024L -> "${bytes / 1024L} KB"
    else -> "$bytes B"
  }
}

private suspend fun decodeBitmapFromFile(file: File, maxDim: Int = 900): Bitmap? =
  withContext(Dispatchers.IO) {
    runCatching {
      val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
      BitmapFactory.decodeFile(file.absolutePath, bounds)
      var sample = 1
      val largest = maxOf(bounds.outWidth, bounds.outHeight)
      while (largest / sample > maxDim) sample *= 2
      val opts = BitmapFactory.Options().apply { inSampleSize = sample }
      BitmapFactory.decodeFile(file.absolutePath, opts)
    }.getOrNull()
  }

@Composable
fun WaMediaContent(
  msg: WaMessageItem,
  chatJid: String,
  viewModel: WhatsAppViewModel,
  onPreviewImage: (File, String, String?) -> Unit,
  onPreviewVideo: (File, String, String?) -> Unit,
) {
  val context = LocalContext.current
  val mediaPath = msg.mediaPath
  when (msg.type) {
    "image", "sticker" -> {
      val isSticker = msg.type == "sticker"
      if (mediaPath == null) {
        WaDownloadMediaButton(
          label = if (isSticker) "Load sticker" else "Download photo",
          sizeText = formatWaBytes(msg.mediaSizeBytes),
          icon = Icons.Outlined.Image,
          loading = msg.isDownloadingMedia,
          onClick = { viewModel.downloadMessageMedia(chatJid, msg.id) },
        )
      } else {
        var bitmap by remember(mediaPath) { mutableStateOf(waBitmapCache.get(mediaPath)) }
        var cachedFile by remember(mediaPath) { mutableStateOf<File?>(null) }
        var loadFailed by remember(mediaPath) { mutableStateOf(false) }
        LaunchedEffect(mediaPath) {
          val file = viewModel.fetchCachedMediaFile(mediaPath)
          cachedFile = file
          if (file != null && bitmap == null) {
            val bmp = decodeBitmapFromFile(file, maxDim = if (isSticker) 420 else 960)
            if (bmp != null) {
              waBitmapCache.put(mediaPath, bmp)
              bitmap = bmp
            } else {
              loadFailed = true
            }
          } else if (file == null) {
            loadFailed = true
          }
        }
        val bmp = bitmap
        if (bmp != null) {
          Image(
            bitmap = bmp.asImageBitmap(),
            contentDescription = if (isSticker) "Sticker" else "Photo message",
            contentScale = if (isSticker) ContentScale.Fit else ContentScale.Crop,
            modifier =
              Modifier.fillMaxWidth()
                .heightIn(min = if (isSticker) 100.dp else 140.dp, max = if (isSticker) 160.dp else 260.dp)
                .clip(RoundedCornerShape(12.dp))
                .clickable { cachedFile?.let { onPreviewImage(it, msg.text, msg.mimetype) } },
          )
        } else if (loadFailed) {
          WaDownloadMediaButton(
            label = if (isSticker) "Retry sticker" else "Retry photo",
            sizeText = formatWaBytes(msg.mediaSizeBytes),
            icon = Icons.Outlined.Image,
            loading = msg.isDownloadingMedia,
            onClick = { viewModel.downloadMessageMedia(chatJid, msg.id) },
          )
        } else {
          Box(
            modifier = Modifier.fillMaxWidth().height(120.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceContainerHighest),
            contentAlignment = Alignment.Center,
          ) {
            CircularProgressIndicator(modifier = Modifier.size(26.dp), strokeWidth = 2.5.dp)
          }
        }
      }
    }

    "voice", "audio" -> {
      WaAudioMessagePlayer(
        msg = msg,
        chatJid = chatJid,
        viewModel = viewModel,
      )
    }

    "video", "gif", "video_note" -> {
      val scope = rememberCoroutineScope()
      var loadingFile by remember(msg.id) { mutableStateOf(false) }
      val label =
        when (msg.type) {
          "gif" -> "GIF"
          "video_note" -> "Video note"
          else -> "Video"
        }
      if (mediaPath == null) {
        WaDownloadMediaButton(
          label = "Download $label",
          sizeText = listOfNotNull(formatWaDuration(msg.durationSeconds).takeIf { msg.durationSeconds > 0 }, formatWaBytes(msg.mediaSizeBytes).takeIf { it.isNotBlank() }).joinToString(" · "),
          icon = Icons.Outlined.Videocam,
          loading = msg.isDownloadingMedia,
          onClick = { viewModel.downloadMessageMedia(chatJid, msg.id) },
        )
      } else {
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = Color(0xFF101D24),
          modifier =
            Modifier.fillMaxWidth()
              .height(148.dp)
              .clickable {
                if (!loadingFile) {
                  loadingFile = true
                  scope.launch {
                    val f = viewModel.fetchCachedMediaFile(mediaPath)
                    loadingFile = false
                    if (f != null) onPreviewVideo(f, msg.fileName ?: label, msg.mimetype)
                  }
                }
              },
        ) {
          Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            if (loadingFile) {
              CircularProgressIndicator(color = Color.White, modifier = Modifier.size(32.dp), strokeWidth = 2.5.dp)
            } else {
              Surface(shape = CircleShape, color = Color.White.copy(alpha = 0.22f), modifier = Modifier.size(54.dp)) {
                Box(contentAlignment = Alignment.Center) {
                  Icon(Icons.Outlined.PlayArrow, contentDescription = "Play $label", tint = Color.White, modifier = Modifier.size(32.dp))
                }
              }
            }
            Row(
              modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(10.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Icon(Icons.Outlined.Videocam, contentDescription = null, tint = Color.White.copy(alpha = 0.9f), modifier = Modifier.size(15.dp))
                Text(
                  text = listOfNotNull(label, formatWaDuration(msg.durationSeconds).takeIf { msg.durationSeconds > 0 }).joinToString(" · "),
                  style = MaterialTheme.typography.labelSmall,
                  color = Color.White,
                )
              }
              val sz = formatWaBytes(msg.mediaSizeBytes)
              if (sz.isNotBlank()) {
                Text(sz, style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.85f))
              }
            }
          }
        }
      }
    }

    "document" -> {
      val name = msg.fileName ?: msg.text.ifBlank { "Document" }
      val meta = listOfNotNull(msg.mimetype?.substringAfter("/")?.uppercase(), formatWaBytes(msg.mediaSizeBytes).takeIf { it.isNotBlank() }).joinToString(" · ")
      Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(10.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Icon(Icons.Outlined.Description, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
          Column(modifier = Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (meta.isNotBlank()) Text(meta, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
          }
          IconButton(
            onClick = {
              if (mediaPath != null) viewModel.saveMediaToDownloads(mediaPath, name, msg.mimetype)
              else viewModel.downloadMessageMedia(chatJid, msg.id)
            },
          ) {
            if (msg.isDownloadingMedia) {
              CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
            } else {
              Icon(Icons.Outlined.Download, contentDescription = if (mediaPath != null) "Save document" else "Download document")
            }
          }
        }
      }
    }

    "location" -> {
      val title = msg.locationName ?: "Shared location"
      val lat = msg.locationLat
      val lng = msg.locationLng
      Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
        modifier =
          Modifier.fillMaxWidth().clickable(enabled = lat != null && lng != null) {
            runCatching {
              val uri = Uri.parse("geo:$lat,$lng?q=$lat,$lng(${Uri.encode(title)})")
              context.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
          },
      ) {
        Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          Icon(Icons.Outlined.LocationOn, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(24.dp))
          Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
            val sub = msg.locationAddress ?: if (lat != null && lng != null) String.format(Locale.US, "%.5f, %.5f", lat, lng) else ""
            if (sub.isNotBlank()) Text(sub, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
          }
        }
      }
    }

    "contact" -> {
      Surface(shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f), modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          Icon(Icons.Outlined.Person, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
          Text(msg.contactSummary ?: "Shared contact", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
        }
      }
    }

    "poll" -> {
      Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          Icon(Icons.Outlined.Poll, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
          Text(msg.text.ifBlank { "Poll" }, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
        }
        msg.pollOptions.forEach { opt ->
          Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.surface.copy(alpha = 0.6f), modifier = Modifier.fillMaxWidth()) {
            Text(opt, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
          }
        }
      }
    }
  }
}

@Composable
private fun WaAudioMessagePlayer(
  msg: WaMessageItem,
  chatJid: String,
  viewModel: WhatsAppViewModel,
) {
  val scope = rememberCoroutineScope()
  var isPlaying by remember(msg.id) { mutableStateOf(false) }
  var isLoading by remember(msg.id) { mutableStateOf(false) }
  var progress by remember(msg.id) { mutableFloatStateOf(0f) }
  var posMs by remember(msg.id) { mutableIntStateOf(0) }
  var durMs by remember(msg.id) { mutableIntStateOf(msg.durationSeconds * 1000) }
  var player by remember(msg.id) { mutableStateOf<MediaPlayer?>(null) }
  val isVoice = msg.type == "voice" || msg.isPtt

  DisposableEffect(msg.id) {
    onDispose {
      runCatching {
        player?.stop()
        player?.release()
      }
      player = null
    }
  }

  LaunchedEffect(isPlaying, player) {
    while (isPlaying) {
      val mp = player ?: break
      runCatching {
        if (mp.isPlaying) {
          posMs = mp.currentPosition
          if (mp.duration > 0) {
            durMs = mp.duration
            progress = (posMs.toFloat() / mp.duration.toFloat()).coerceIn(0f, 1f)
          }
        }
      }
      delay(200L)
    }
  }

  Surface(
    shape = RoundedCornerShape(12.dp),
    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.68f),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      IconButton(
        onClick = {
          val mp = player
          if (mp != null) {
            if (isPlaying) {
              runCatching { mp.pause() }
              isPlaying = false
            } else {
              runCatching { mp.start() }
              isPlaying = true
            }
            return@IconButton
          }
          val mediaPath = msg.mediaPath
          if (mediaPath == null) {
            viewModel.downloadMessageMedia(chatJid, msg.id)
            return@IconButton
          }
          isLoading = true
          scope.launch {
            val file = viewModel.fetchCachedMediaFile(mediaPath)
            isLoading = false
            if (file == null) return@launch
            runCatching {
              val newPlayer =
                MediaPlayer().apply {
                  setDataSource(file.absolutePath)
                  prepare()
                  setOnCompletionListener {
                    isPlaying = false
                    progress = 0f
                    posMs = 0
                  }
                  durMs = duration.coerceAtLeast(msg.durationSeconds * 1000)
                  start()
                }
              player = newPlayer
              isPlaying = true
            }
          }
        },
      ) {
        when {
          isLoading || msg.isDownloadingMedia -> CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
          msg.mediaPath == null -> Icon(Icons.Outlined.Download, contentDescription = "Download audio")
          isPlaying -> Icon(Icons.Outlined.Pause, contentDescription = "Pause audio", tint = MaterialTheme.colorScheme.primary)
          else -> Icon(Icons.Outlined.PlayArrow, contentDescription = "Play audio", tint = MaterialTheme.colorScheme.primary)
        }
      }
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        LinearProgressIndicator(
          progress = { progress },
          modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
        )
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Icon(
              if (isVoice) Icons.Outlined.Mic else Icons.Outlined.AudioFile,
              contentDescription = null,
              modifier = Modifier.size(13.dp),
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
              if (isVoice) "Voice note" else (msg.fileName ?: "Audio"),
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
          Text(
            text = formatWaDuration(if (isPlaying || posMs > 0) posMs / 1000 else durMs / 1000),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
      if (msg.mediaPath != null) {
        IconButton(
          onClick = {
            viewModel.saveMediaToDownloads(
              msg.mediaPath,
              msg.fileName ?: "${if (isVoice) "voice" else "audio"}_${msg.id}.ogg",
              msg.mimetype,
            )
          },
        ) {
          Icon(Icons.Outlined.Download, contentDescription = "Save audio", modifier = Modifier.size(18.dp))
        }
      }
    }
  }
}

@Composable
private fun WaDownloadMediaButton(
  label: String,
  sizeText: String,
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  loading: Boolean,
  onClick: () -> Unit,
) {
  OutlinedButton(
    onClick = onClick,
    enabled = !loading,
    shape = RoundedCornerShape(10.dp),
    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
  ) {
    if (loading) {
      CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
    } else {
      Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
    }
    Spacer(Modifier.width(6.dp))
    Text(if (sizeText.isNotBlank()) "$label ($sizeText)" else label, maxLines = 1, overflow = TextOverflow.Ellipsis)
  }
}

@Composable
fun WaFullImageDialog(
  file: File,
  caption: String,
  onSave: () -> Unit,
  onDismiss: () -> Unit,
) {
  var bmp by remember(file.absolutePath) { mutableStateOf<Bitmap?>(null) }
  LaunchedEffect(file.absolutePath) { bmp = decodeBitmapFromFile(file, maxDim = 1800) }
  Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
      val b = bmp
      if (b != null) {
        Image(
          bitmap = b.asImageBitmap(),
          contentDescription = "Full photo preview",
          contentScale = ContentScale.Fit,
          modifier = Modifier.fillMaxSize(),
        )
      } else {
        CircularProgressIndicator(color = Color.White, modifier = Modifier.align(Alignment.Center))
      }
      Row(
        modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth().padding(12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        IconButton(onClick = onDismiss) { Icon(Icons.Outlined.Close, contentDescription = "Close", tint = Color.White) }
        IconButton(onClick = onSave) { Icon(Icons.Outlined.Download, contentDescription = "Save to Downloads", tint = Color.White) }
      }
      if (caption.isNotBlank()) {
        Surface(
          color = Color.Black.copy(alpha = 0.65f),
          modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth(),
        ) {
          Text(caption, color = Color.White, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(16.dp))
        }
      }
    }
  }
}

@Composable
fun WaVideoPlayerDialog(
  file: File,
  title: String,
  onSave: () -> Unit,
  onDismiss: () -> Unit,
) {
  Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
      AndroidView(
        factory = { ctx ->
          VideoView(ctx).apply {
            val ctrl = MediaController(ctx)
            ctrl.setAnchorView(this)
            setMediaController(ctrl)
            setVideoURI(Uri.fromFile(file))
            setOnPreparedListener { start() }
          }
        },
        modifier = Modifier.fillMaxWidth().align(Alignment.Center),
      )
      Row(
        modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth().padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
          IconButton(onClick = onDismiss) { Icon(Icons.Outlined.Close, contentDescription = "Close video", tint = Color.White) }
          Text(title, color = Color.White, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        IconButton(onClick = onSave) { Icon(Icons.Outlined.Download, contentDescription = "Save video", tint = Color.White) }
      }
    }
  }
}
