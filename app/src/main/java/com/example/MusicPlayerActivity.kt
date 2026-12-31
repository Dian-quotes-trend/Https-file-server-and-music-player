package com.example

import android.graphics.BitmapFactory
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.QueueMusic
import androidx.compose.material.icons.automirrored.outlined.VolumeDown
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.RepeatOne
import androidx.compose.material.icons.outlined.Shuffle
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.SkipPrevious
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.lanfilebox.HostAudioManager
import com.example.lanfilebox.HostAudioQueueTrack
import com.example.lanfilebox.HostAudioStatus
import com.example.lanfilebox.HostPlaybackState
import com.example.lanfilebox.RepeatMode
import com.example.lanfilebox.AccentColorBus
import com.example.lanfilebox.cloud.ProEntitlementManager
import com.example.lanfilebox.cloud.ProFeature
import com.example.lanfilebox.cloud.ProStatusSnapshot
import com.example.ui.ProLockBadge
import com.example.ui.ProUpgradeDialog
import com.example.ui.mouseBackForwardNavigation
import com.example.ui.mouseDragToScroll
import com.example.ui.mouseDragToScrollLazy
import com.example.ui.theme.HubBackground
import com.example.ui.theme.HubOutline
import com.example.ui.theme.HubSurface
import com.example.ui.theme.HubSurfaceElevated
import com.example.ui.theme.ServerHubTheme
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private val SpotifyEmerald = Color(0xFF1DB954)
private val SpotifyEmeraldSoft = Color(0xFF163325)
private val PlayerBackdropTop = Color(0xFF162720)
private val PlayerBackdropMid = Color(0xFF121822)
private val PlayerBackdropBottom = HubBackground

class MusicPlayerActivity : ComponentActivity() {

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    configureLockScreenWindow()
    enableEdgeToEdge()
    AccentColorBus.update(ServerPreferences(applicationContext).getAccentColorHex())
    setContent {
      val themePreset = remember { ServerPreferences(this).getHubThemePreset() }
      val accentHex by AccentColorBus.accentHex.collectAsStateWithLifecycle()
      val proStatusFlow = remember { ProEntitlementManager.observeStatus(applicationContext) }
      val proStatus by proStatusFlow.collectAsStateWithLifecycle(initialValue = ProStatusSnapshot())
      var showPaywall by remember { mutableStateOf(false) }

      ServerHubTheme(preset = themePreset, accentHex = accentHex) {
        if (proStatus.hasFeature(ProFeature.MUSIC_PLAYER)) {
          MusicPlayerScreen(
            onBack = { finish() },
          )
        } else {
          Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
          ) {
            Column(
              modifier = Modifier.fillMaxSize().padding(24.dp),
              verticalArrangement = Arrangement.Center,
              horizontalAlignment = Alignment.CenterHorizontally,
            ) {
              ProLockBadge(label = "PRO MUSIC")
              Spacer(modifier = Modifier.height(14.dp))
              Text(
                text = "Music Player is a Pro Feature",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
              )
              Spacer(modifier = Modifier.height(8.dp))
              Text(
                text = "Unlock continuous queue playback, smooth crossfade transitions, and live waveform visualizers with a 7-day free trial or LAN FileBox Pro.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
              )
              Spacer(modifier = Modifier.height(20.dp))
              Button(
                onClick = { showPaywall = true },
                modifier = Modifier.heightIn(min = 48.dp).testTag("music_locked_upgrade_btn"),
              ) {
                Text("View Pro Plans")
              }
              Spacer(modifier = Modifier.height(8.dp))
              OutlinedButton(
                onClick = { SignInActivity.launch(this@MusicPlayerActivity) },
                modifier = Modifier.heightIn(min = 48.dp).testTag("music_locked_account_btn"),
              ) {
                Icon(
                  imageVector = Icons.Outlined.AccountCircle,
                  contentDescription = null,
                  modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(if (proStatus.isSignedIn) "Account & Plan" else "Sign in with Google")
              }
              Spacer(modifier = Modifier.height(8.dp))
              TextButton(
                onClick = { finish() },
                modifier = Modifier.heightIn(min = 48.dp),
              ) {
                Text("Back")
              }
            }
          }
          if (showPaywall) {
            ProUpgradeDialog(
              highlightedFeature = ProFeature.MUSIC_PLAYER,
              onOpenCloudSettings = { finish() },
              onDismiss = { showPaywall = false },
            )
          }
        }
      }
    }
  }

  @Suppress("DEPRECATION")
  private fun configureLockScreenWindow() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
      setShowWhenLocked(true)
      setTurnScreenOn(true)
    } else {
      window.addFlags(
        WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
          WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
      )
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MusicPlayerScreen(
  onBack: () -> Unit,
) {
  val context = LocalContext.current
  val prefs = remember(context) { ServerPreferences(context) }

  val status by HostAudioManager.statusState.collectAsStateWithLifecycle()
  val queue by HostAudioManager.queueState.collectAsStateWithLifecycle()
  var liveSnapshot by remember { mutableStateOf(status) }

  var isScrubbing by remember { mutableStateOf(false) }
  var scrubFraction by remember { mutableFloatStateOf(0f) }
  var albumArt by remember { mutableStateOf<ImageBitmap?>(null) }
  var showQueueSheet by remember { mutableStateOf(false) }
  var showSleepTimerDialog by remember { mutableStateOf(false) }

  LaunchedEffect(status) {
    liveSnapshot = status
  }

  // Scan host shared root once if queue has not been populated yet, without auto-starting playback.
  LaunchedEffect(Unit) {
    withContext(Dispatchers.IO) {
      HostAudioManager.ensureQueueLoaded(context, prefs.getRootDirectory())
    }
    liveSnapshot = HostAudioManager.snapshot(context)
  }

  // Live 500ms playback progress polling while actively playing.
  LaunchedEffect(status.state, status.trackPath) {
    while (status.state == HostPlaybackState.PLAYING) {
      delay(500L)
      liveSnapshot = HostAudioManager.snapshot(context)
    }
  }

  val currentTrack =
    remember(queue, liveSnapshot.queueIndex, liveSnapshot.trackName) {
      queue.firstOrNull { it.isCurrent }
        ?: queue.getOrNull(liveSnapshot.queueIndex)
    }

  val currentFilePath = currentTrack?.filePath.orEmpty()
  LaunchedEffect(currentFilePath) {
    albumArt =
      if (currentFilePath.isBlank()) {
        null
      } else {
        withContext(Dispatchers.IO) {
          val bytes = HostAudioManager.loadEmbeddedAlbumArt(currentFilePath)
          if (bytes != null) {
            runCatching {
              BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
            }.getOrNull()
          } else {
            null
          }
        }
      }
  }

  val displayTitle =
    when {
      liveSnapshot.trackName.isNotBlank() -> liveSnapshot.trackName.substringBeforeLast('.')
      currentTrack != null -> currentTrack.title
      else -> stringResource(R.string.music_no_track_title)
    }
  val displaySubtitle =
    when {
      currentTrack != null && currentTrack.artistOrFolder.isNotBlank() ->
        currentTrack.artistOrFolder
      queue.isNotEmpty() -> "${queue.size} tracks ready on host"
      else -> stringResource(R.string.music_no_track_subtitle)
    }

  val durationMs = liveSnapshot.durationMs.coerceAtLeast(0)
  val positionMs = liveSnapshot.positionMs.coerceIn(0, durationMs.coerceAtLeast(1))
  val actualFraction =
    if (durationMs > 0) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
  val sliderFraction = if (isScrubbing) scrubFraction else actualFraction
  val displayedElapsedMs =
    if (isScrubbing && durationMs > 0) (scrubFraction * durationMs).toInt() else positionMs

  fun togglePlayPause() {
    val rootDir = prefs.getRootDirectory()
    HostAudioManager.toggle(context, rootDir, rootDir)
  }

  val mainScrollState = rememberScrollState()
  Box(
    modifier =
      Modifier.fillMaxSize()
        .background(
          Brush.verticalGradient(
            colors = listOf(PlayerBackdropTop, PlayerBackdropMid, PlayerBackdropBottom)
          )
        )
        .mouseBackForwardNavigation(onBack = onBack)
        .windowInsetsPadding(WindowInsets.safeDrawing)
        .testTag("music_player_root"),
    contentAlignment = Alignment.TopCenter,
  ) {
    BoxWithConstraints(
      modifier = Modifier.fillMaxSize(),
      contentAlignment = Alignment.TopCenter,
    ) {
      val isWide = maxWidth >= 680.dp
      val portraitArtMax = if (maxHeight < 640.dp) 180.dp else 270.dp

      Column(
        modifier =
          Modifier.widthIn(max = if (isWide) 960.dp else 540.dp)
            .fillMaxSize()
            .mouseDragToScroll(mainScrollState)
            .verticalScroll(mainScrollState)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(if (maxHeight < 640.dp) 10.dp else 16.dp),
      ) {
        MusicTopBar(
          queueIndex = liveSnapshot.queueIndex,
          queueCount = queue.size.coerceAtLeast(liveSnapshot.queueCount),
          sleepTimerActive = liveSnapshot.sleepTimerActive,
          sleepTimerRemainingSec = liveSnapshot.sleepTimerRemainingSec,
          onBack = onBack,
          onOpenAccount = { SignInActivity.launch(context) },
          onOpenSleepTimer = { showSleepTimerDialog = true },
        )

        if (isWide) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(28.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            ArtworkCard(
              albumArt = albumArt,
              isPlaying = liveSnapshot.state == HostPlaybackState.PLAYING,
              modifier = Modifier.weight(0.9f).widthIn(max = 340.dp),
            )
            Column(
              modifier = Modifier.weight(1.1f),
              verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
              TrackMetadataBlock(
                title = displayTitle,
                subtitle = displaySubtitle,
                error = liveSnapshot.error,
              )
              PlaybackSeekSection(
                sliderFraction = sliderFraction,
                durationMs = durationMs,
                elapsedMs = displayedElapsedMs,
                canSeek = durationMs > 0 && liveSnapshot.state != HostPlaybackState.STOPPED,
                onValueChange = { next ->
                  isScrubbing = true
                  scrubFraction = next
                },
                onValueChangeFinished = {
                  if (durationMs > 0) {
                    HostAudioManager.seekTo(context, (scrubFraction * durationMs).toInt())
                  }
                  isScrubbing = false
                },
              )
              TransportControlsRow(
                audio = liveSnapshot,
                onShuffle = { HostAudioManager.toggleShuffle(context) },
                onPrevious = { HostAudioManager.previous(context) },
                onPlayPause = ::togglePlayPause,
                onNext = { HostAudioManager.next(context) },
                onRepeat = { HostAudioManager.cycleRepeat(context) },
              )
              VolumeAndQueueBar(
                volumePercent = liveSnapshot.volumePercent,
                queueCount = queue.size,
                onVolumeDown = { HostAudioManager.adjustVolume(context, deltaSteps = -1, targetPercent = null) },
                onVolumeUp = { HostAudioManager.adjustVolume(context, deltaSteps = 1, targetPercent = null) },
                onOpenQueue = { showQueueSheet = true },
              )
            }
          }
        } else {
          Spacer(modifier = Modifier.height(2.dp))
          Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center,
          ) {
            ArtworkCard(
              albumArt = albumArt,
              isPlaying = liveSnapshot.state == HostPlaybackState.PLAYING,
              modifier = Modifier.widthIn(max = portraitArtMax).fillMaxWidth(0.76f),
            )
          }

          TrackMetadataBlock(
            title = displayTitle,
            subtitle = displaySubtitle,
            error = liveSnapshot.error,
          )

          PlaybackSeekSection(
            sliderFraction = sliderFraction,
            durationMs = durationMs,
            elapsedMs = displayedElapsedMs,
            canSeek = durationMs > 0 && liveSnapshot.state != HostPlaybackState.STOPPED,
            onValueChange = { next ->
              isScrubbing = true
              scrubFraction = next
            },
            onValueChangeFinished = {
              if (durationMs > 0) {
                HostAudioManager.seekTo(context, (scrubFraction * durationMs).toInt())
              }
              isScrubbing = false
            },
          )

          TransportControlsRow(
            audio = liveSnapshot,
            onShuffle = { HostAudioManager.toggleShuffle(context) },
            onPrevious = { HostAudioManager.previous(context) },
            onPlayPause = ::togglePlayPause,
            onNext = { HostAudioManager.next(context) },
            onRepeat = { HostAudioManager.cycleRepeat(context) },
          )

          VolumeAndQueueBar(
            volumePercent = liveSnapshot.volumePercent,
            queueCount = queue.size,
            onVolumeDown = { HostAudioManager.adjustVolume(context, deltaSteps = -1, targetPercent = null) },
            onVolumeUp = { HostAudioManager.adjustVolume(context, deltaSteps = 1, targetPercent = null) },
            onOpenQueue = { showQueueSheet = true },
          )
        }
      }
    }
  }

  if (showQueueSheet) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
      onDismissRequest = { showQueueSheet = false },
      sheetState = sheetState,
      containerColor = HubSurface,
      contentColor = MaterialTheme.colorScheme.onSurface,
      modifier = Modifier.testTag("music_queue_sheet"),
    ) {
      Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = "${stringResource(R.string.music_queue_title)} (${queue.size})",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
          )
          TextButton(
            onClick = { showQueueSheet = false },
            modifier = Modifier.heightIn(min = 48.dp).testTag("music_queue_close_button"),
          ) {
            Text(stringResource(R.string.music_close_queue))
          }
        }

        if (queue.isEmpty()) {
          Surface(
            modifier = Modifier.fillMaxWidth().testTag("music_queue_empty"),
            shape = RoundedCornerShape(14.dp),
            color = HubSurfaceElevated,
          ) {
            Text(
              text = stringResource(R.string.music_empty_queue),
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.padding(18.dp),
            )
          }
        } else {
          val queueListState = rememberLazyListState()
          LazyColumn(
            state = queueListState,
            modifier =
              Modifier.fillMaxWidth()
                .heightIn(max = 420.dp)
                .mouseDragToScrollLazy(queueListState)
                .testTag("music_queue_list"),
            contentPadding = PaddingValues(vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            items(queue, key = { "${it.index}_${it.filePath}" }) { track ->
              QueueTrackRow(
                track = track,
                onClick = {
                  HostAudioManager.selectTrack(context, track.index)
                },
              )
            }
          }
        }
      }
    }
  }

  if (showSleepTimerDialog) {
    val presetMinutes = listOf(0, 15, 30, 45, 60)
    AlertDialog(
      onDismissRequest = { showSleepTimerDialog = false },
      modifier = Modifier.testTag("music_sleep_timer_dialog"),
      containerColor = HubSurface,
      title = { Text(stringResource(R.string.music_sleep_timer)) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text(
            text =
              if (liveSnapshot.sleepTimerActive) {
                "Stopping host audio in ${formatDuration(liveSnapshot.sleepTimerRemainingSec * 1000)}"
              } else {
                "Automatically stop music playback after:"
              },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            presetMinutes.forEach { mins ->
              val label = if (mins == 0) stringResource(R.string.music_sleep_off) else "${mins}m"
              FilterChip(
                selected =
                  (mins == 0 && !liveSnapshot.sleepTimerActive) ||
                    (mins > 0 && liveSnapshot.sleepTimerActive),
                onClick = {
                  HostAudioManager.setSleepTimer(context, mins)
                  showSleepTimerDialog = false
                },
                label = { Text(label) },
                modifier = Modifier.heightIn(min = 48.dp).testTag("music_sleep_chip_$mins"),
                colors =
                  FilterChipDefaults.filterChipColors(
                    selectedContainerColor = SpotifyEmeraldSoft,
                    selectedLabelColor = SpotifyEmerald,
                  ),
              )
            }
          }
        }
      },
      confirmButton = {
        TextButton(
          onClick = { showSleepTimerDialog = false },
          modifier = Modifier.heightIn(min = 48.dp),
        ) {
          Text(stringResource(R.string.action_dismiss))
        }
      },
    )
  }
}

@Composable
private fun MusicTopBar(
  queueIndex: Int,
  queueCount: Int,
  sleepTimerActive: Boolean,
  sleepTimerRemainingSec: Int,
  onBack: () -> Unit,
  onOpenAccount: () -> Unit = {},
  onOpenSleepTimer: () -> Unit,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    IconButton(
      onClick = onBack,
      modifier = Modifier.testTag("music_back_button"),
    ) {
      Icon(
        imageVector = Icons.Outlined.KeyboardArrowDown,
        contentDescription = stringResource(R.string.cd_music_back),
        tint = MaterialTheme.colorScheme.onBackground,
        modifier = Modifier.size(28.dp),
      )
    }

    Column(
      modifier = Modifier.weight(1f),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
      Text(
        text = stringResource(R.string.music_now_playing_header),
        style = MaterialTheme.typography.labelSmall,
        letterSpacing = 1.2.sp,
        color = SpotifyEmerald,
        fontWeight = FontWeight.Bold,
      )
      Text(
        text =
          if (queueCount > 0 && queueIndex >= 0) {
            "Track ${queueIndex + 1} of $queueCount"
          } else if (queueCount > 0) {
            "$queueCount tracks in library"
          } else {
            stringResource(R.string.music_player_title)
          },
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }

    IconButton(
      onClick = onOpenAccount,
      modifier = Modifier.testTag("music_account_btn"),
    ) {
      Icon(
        imageVector = Icons.Outlined.AccountCircle,
        contentDescription = "Google Sign-In & Account",
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }

    IconButton(
      onClick = onOpenSleepTimer,
      modifier = Modifier.testTag("music_sleep_timer_button"),
    ) {
      Icon(
        imageVector = Icons.Outlined.Bedtime,
        contentDescription = stringResource(R.string.cd_music_sleep_timer),
        tint =
          if (sleepTimerActive) SpotifyEmerald
          else MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
  if (sleepTimerActive && sleepTimerRemainingSec > 0) {
    Box(
      modifier = Modifier.fillMaxWidth(),
      contentAlignment = Alignment.Center,
    ) {
      Surface(
        shape = RoundedCornerShape(999.dp),
        color = SpotifyEmeraldSoft,
      ) {
        Text(
          text = "Sleep timer • ${formatDuration(sleepTimerRemainingSec * 1000)}",
          style = MaterialTheme.typography.labelSmall,
          color = SpotifyEmerald,
          modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
        )
      }
    }
  }
}

@Composable
private fun ArtworkCard(
  albumArt: ImageBitmap?,
  isPlaying: Boolean,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier.aspectRatio(1f).testTag("music_artwork_card"),
    shape = RoundedCornerShape(24.dp),
    color = HubSurfaceElevated,
    border =
      BorderStroke(
        width = 1.5.dp,
        color = if (isPlaying) SpotifyEmerald.copy(alpha = 0.65f) else HubOutline,
      ),
    shadowElevation = 12.dp,
  ) {
    if (albumArt != null) {
      Image(
        bitmap = albumArt,
        contentDescription = stringResource(R.string.cd_music_album_art),
        contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxSize(),
      )
    } else {
      Box(
        modifier =
          Modifier.fillMaxSize()
            .background(
              Brush.linearGradient(
                colors = listOf(Color(0xFF1D3B2F), Color(0xFF182235), Color(0xFF111622))
              )
            ),
        contentAlignment = Alignment.Center,
      ) {
        Surface(
          shape = CircleShape,
          color = SpotifyEmerald.copy(alpha = 0.16f),
          modifier = Modifier.size(104.dp),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = if (isPlaying) Icons.Outlined.GraphicEq else Icons.Outlined.MusicNote,
              contentDescription = stringResource(R.string.cd_music_album_art),
              tint = SpotifyEmerald,
              modifier = Modifier.size(54.dp),
            )
          }
        }
      }
    }
  }
}

@Composable
private fun TrackMetadataBlock(
  title: String,
  subtitle: String,
  error: String,
) {
  Column(
    modifier = Modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    Text(
      text = title,
      style = MaterialTheme.typography.headlineSmall,
      fontWeight = FontWeight.Bold,
      color = MaterialTheme.colorScheme.onBackground,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.testTag("music_track_title"),
    )
    Text(
      text = subtitle,
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.testTag("music_track_subtitle"),
    )
    if (error.isNotBlank()) {
      Text(
        text = error,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.error,
        modifier = Modifier.padding(top = 4.dp).testTag("music_error_text"),
      )
    }
  }
}

@Composable
private fun PlaybackSeekSection(
  sliderFraction: Float,
  durationMs: Int,
  elapsedMs: Int,
  canSeek: Boolean,
  onValueChange: (Float) -> Unit,
  onValueChangeFinished: () -> Unit,
) {
  Column(modifier = Modifier.fillMaxWidth()) {
    Slider(
      value = sliderFraction.coerceIn(0f, 1f),
      onValueChange = onValueChange,
      onValueChangeFinished = onValueChangeFinished,
      enabled = canSeek,
      modifier = Modifier.fillMaxWidth().testTag("music_seek_slider"),
      colors =
        SliderDefaults.colors(
          thumbColor = SpotifyEmerald,
          activeTrackColor = SpotifyEmerald,
          inactiveTrackColor = HubOutline,
        ),
    )
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Text(
        text = formatDuration(elapsedMs),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.testTag("music_elapsed_time"),
      )
      Text(
        text = formatDuration(durationMs),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.testTag("music_total_time"),
      )
    }
  }
}

@Composable
private fun TransportControlsRow(
  audio: HostAudioStatus,
  onShuffle: () -> Unit,
  onPrevious: () -> Unit,
  onPlayPause: () -> Unit,
  onNext: () -> Unit,
  onRepeat: () -> Unit,
) {
  val isPlaying = audio.state == HostPlaybackState.PLAYING
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    IconButton(
      onClick = onShuffle,
      modifier = Modifier.testTag("music_shuffle_button"),
    ) {
      Icon(
        imageVector = Icons.Outlined.Shuffle,
        contentDescription = stringResource(R.string.cd_music_shuffle),
        tint =
          if (audio.shuffleEnabled) SpotifyEmerald
          else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(24.dp),
      )
    }

    IconButton(
      onClick = onPrevious,
      modifier = Modifier.testTag("music_prev_button"),
    ) {
      Icon(
        imageVector = Icons.Outlined.SkipPrevious,
        contentDescription = stringResource(R.string.cd_music_previous),
        tint = MaterialTheme.colorScheme.onBackground,
        modifier = Modifier.size(34.dp),
      )
    }

    Surface(
      shape = CircleShape,
      color = SpotifyEmerald,
      modifier =
        Modifier.size(68.dp)
          .clip(CircleShape)
          .clickable(onClick = onPlayPause)
          .testTag("music_play_pause_button"),
      shadowElevation = 8.dp,
    ) {
      Box(contentAlignment = Alignment.Center) {
        Icon(
          imageVector = if (isPlaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
          contentDescription = stringResource(R.string.cd_music_play_pause),
          tint = Color(0xFF071A0E),
          modifier = Modifier.size(36.dp),
        )
      }
    }

    IconButton(
      onClick = onNext,
      modifier = Modifier.testTag("music_next_button"),
    ) {
      Icon(
        imageVector = Icons.Outlined.SkipNext,
        contentDescription = stringResource(R.string.cd_music_next),
        tint = MaterialTheme.colorScheme.onBackground,
        modifier = Modifier.size(34.dp),
      )
    }

    IconButton(
      onClick = onRepeat,
      modifier = Modifier.testTag("music_repeat_button"),
    ) {
      Icon(
        imageVector =
          if (audio.repeatMode == RepeatMode.ONE) Icons.Outlined.RepeatOne
          else Icons.Outlined.Repeat,
        contentDescription = stringResource(R.string.cd_music_repeat),
        tint =
          if (audio.repeatMode != RepeatMode.OFF) SpotifyEmerald
          else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(24.dp),
      )
    }
  }
}

@Composable
private fun VolumeAndQueueBar(
  volumePercent: Int,
  queueCount: Int,
  onVolumeDown: () -> Unit,
  onVolumeUp: () -> Unit,
  onOpenQueue: () -> Unit,
) {
  Row(
    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Surface(
      shape = RoundedCornerShape(24.dp),
      color = HubSurface,
      border = BorderStroke(1.dp, HubOutline),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
      ) {
        IconButton(
          onClick = onVolumeDown,
          modifier = Modifier.testTag("music_vol_down_button"),
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Outlined.VolumeDown,
            contentDescription = stringResource(R.string.cd_music_volume_down),
            tint = MaterialTheme.colorScheme.onSurface,
          )
        }
        Text(
          text = "${volumePercent}%",
          style = MaterialTheme.typography.labelMedium,
          fontWeight = FontWeight.SemiBold,
          color = MaterialTheme.colorScheme.onSurface,
          textAlign = TextAlign.Center,
          modifier = Modifier.widthIn(min = 38.dp),
        )
        IconButton(
          onClick = onVolumeUp,
          modifier = Modifier.testTag("music_vol_up_button"),
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Outlined.VolumeUp,
            contentDescription = stringResource(R.string.cd_music_volume_up),
            tint = MaterialTheme.colorScheme.onSurface,
          )
        }
      }
    }

    OutlinedButton(
      onClick = onOpenQueue,
      modifier = Modifier.heightIn(min = 48.dp).testTag("music_queue_button"),
      shape = RoundedCornerShape(24.dp),
      border = BorderStroke(1.dp, HubOutline),
    ) {
      Icon(
        imageVector = Icons.AutoMirrored.Outlined.QueueMusic,
        contentDescription = stringResource(R.string.cd_music_queue),
        tint = SpotifyEmerald,
        modifier = Modifier.size(18.dp),
      )
      Spacer(modifier = Modifier.width(6.dp))
      Text(
        text = "${stringResource(R.string.music_open_queue)} ($queueCount)",
        color = MaterialTheme.colorScheme.onSurface,
        fontWeight = FontWeight.SemiBold,
      )
    }
  }
}

@Composable
private fun QueueTrackRow(
  track: HostAudioQueueTrack,
  onClick: () -> Unit,
) {
  Surface(
    modifier =
      Modifier.fillMaxWidth()
        .heightIn(min = 56.dp)
        .clip(RoundedCornerShape(14.dp))
        .clickable(onClick = onClick)
        .testTag("music_queue_item_${track.index}"),
    shape = RoundedCornerShape(14.dp),
    color = if (track.isCurrent) SpotifyEmeraldSoft else HubSurfaceElevated,
    border =
      BorderStroke(
        width = 1.dp,
        color = if (track.isCurrent) SpotifyEmerald.copy(alpha = 0.7f) else HubOutline,
      ),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Icon(
        imageVector = if (track.isCurrent) Icons.Outlined.GraphicEq else Icons.Outlined.MusicNote,
        contentDescription = null,
        tint = if (track.isCurrent) SpotifyEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(20.dp),
      )
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text = track.title,
          style = MaterialTheme.typography.bodyLarge,
          fontWeight = if (track.isCurrent) FontWeight.Bold else FontWeight.Medium,
          color = if (track.isCurrent) SpotifyEmerald else MaterialTheme.colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = track.artistOrFolder,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
  }
}

private fun formatDuration(durationMs: Int): String {
  val totalSeconds = (durationMs / 1000).coerceAtLeast(0)
  val minutes = totalSeconds / 60
  val seconds = totalSeconds % 60
  return String.format(Locale.US, "%d:%02d", minutes, seconds)
}
