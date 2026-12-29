package com.example.ui

import android.Manifest
import android.content.pm.PackageManager
import android.media.MediaRecorder
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.automirrored.outlined.Reply
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.DoneAll
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.PermMedia
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.DeviceStats
import com.example.R
import com.example.ServerPreferences
import com.example.lanfilebox.whatsapp.CachedMessageSearchHit
import com.example.lanfilebox.whatsapp.WaChatSummary
import com.example.lanfilebox.whatsapp.WaMessageItem
import com.example.lanfilebox.whatsapp.WhatsAppUiState
import com.example.lanfilebox.whatsapp.WhatsAppViewModel
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun WaChatsListView(
  chats: List<WaChatSummary>,
  cachedSearchResults: List<CachedMessageSearchHit> = emptyList(),
  onSearchMessages: (String) -> Unit = {},
  onOpenSearchHit: (CachedMessageSearchHit) -> Unit = {},
  onOpenChat: (WaChatSummary) -> Unit,
  onRefresh: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var search by remember { mutableStateOf("") }
  val filtered =
    remember(chats, search) {
      val q = search.trim().lowercase()
      if (q.isEmpty()) chats
      else chats.filter {
        it.displayName.lowercase().contains(q) ||
          it.phone.lowercase().contains(q) ||
          it.lastText.lowercase().contains(q)
      }
    }
  val hasMsgQuery = search.trim().length >= 2
  Column(modifier = modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      OutlinedTextField(
        value = search,
        onValueChange = { next ->
          search = next
          onSearchMessages(next)
        },
        placeholder = { Text(stringResource(R.string.wa_search_cached_messages)) },
        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
        singleLine = true,
        shape = RoundedCornerShape(24.dp),
        modifier = Modifier.weight(1f).testTag("wa_chat_search_input"),
      )
      IconButton(onClick = onRefresh, modifier = Modifier.testTag("wa_chats_refresh_btn")) {
        Icon(Icons.Outlined.Refresh, contentDescription = "Refresh chats")
      }
    }
    if (filtered.isEmpty() && (!hasMsgQuery || cachedSearchResults.isEmpty())) {
      val isSearching = search.isNotBlank()
      OutlinedCard(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth().testTag("wa_chats_empty_card"),
      ) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(28.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.size(56.dp),
          ) {
            Box(contentAlignment = Alignment.Center) {
              Icon(
                imageVector = if (isSearching) Icons.Outlined.SearchOff else Icons.AutoMirrored.Outlined.Chat,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(26.dp),
              )
            }
          }
          Text(
            text = if (isSearching) "No matching chats" else "No conversations yet",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Text(
            text =
              if (chats.isEmpty()) "Link your WhatsApp account to load chats and receive live messages."
              else "No chats or cached messages match \"$search\".",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
          )
          OutlinedButton(
            onClick = { if (isSearching) search = "" else onRefresh() },
            modifier = Modifier.heightIn(min = 48.dp).testTag("wa_chats_empty_action_btn"),
          ) {
            Icon(
              imageVector = if (isSearching) Icons.Outlined.Close else Icons.Outlined.Refresh,
              contentDescription = null,
              modifier = Modifier.size(16.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(if (isSearching) "Clear Search" else "Refresh")
          }
        }
      }
    } else {
      Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.weight(1f).fillMaxWidth(),
      ) {
        LazyColumn(modifier = Modifier.fillMaxSize().testTag("wa_chats_list")) {
          items(filtered, key = { it.id }) { chat ->
            WaChatListRow(chat = chat, onClick = { onOpenChat(chat) })
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f), modifier = Modifier.padding(start = 74.dp))
          }
          if (hasMsgQuery && cachedSearchResults.isNotEmpty()) {
            item {
              Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
              ) {
                Text(
                  text = "CACHED MESSAGES (${cachedSearchResults.size})",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.primary,
                  fontWeight = FontWeight.Bold,
                  modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                )
              }
            }
            items(cachedSearchResults, key = { "${it.chatJid}_${it.messageId}_${it.timestamp}" }) { hit ->
              Row(
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable { onOpenSearchHit(hit) }.padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                WaAvatar(name = hit.chatName, size = 36.dp)
                Column(modifier = Modifier.weight(1f)) {
                  Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(hit.chatName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    Text(formatWaTimestamp(hit.timestamp), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                  }
                  Text(
                    text = "${hit.senderName}: ${hit.snippet}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
              }
              HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f), modifier = Modifier.padding(start = 60.dp))
            }
          }
        }
      }
    }
  }
}

@Composable
private fun WaChatListRow(chat: WaChatSummary, onClick: () -> Unit) {
  Row(
    modifier = Modifier.fillMaxWidth().heightIn(min = 68.dp).clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    WaAvatar(name = chat.displayName, size = 48.dp)
    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(
          text = chat.displayName,
          style = MaterialTheme.typography.bodyLarge,
          fontWeight = if (chat.unread > 0) FontWeight.Bold else FontWeight.SemiBold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f).padding(end = 8.dp),
        )
        Text(
          text = formatWaTimestamp(chat.lastTimestamp),
          style = MaterialTheme.typography.labelSmall,
          color = if (chat.unread > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
          fontWeight = if (chat.unread > 0) FontWeight.SemiBold else FontWeight.Normal,
        )
      }
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
          if (chat.lastFromMe && !chat.lastDeleted) {
            Icon(Icons.Outlined.DoneAll, contentDescription = null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
          }
          val typeIcon =
            when (chat.lastType) {
              "image" -> Icons.Outlined.Image
              "video", "gif", "video_note" -> Icons.Outlined.Videocam
              "voice", "audio" -> Icons.Outlined.Mic
              "document" -> Icons.Outlined.Description
              "location" -> Icons.Outlined.LocationOn
              else -> null
            }
          if (typeIcon != null && !chat.lastDeleted) {
            Icon(typeIcon, contentDescription = null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
          }
          Text(
            text = chat.previewSnippet(),
            style = MaterialTheme.typography.bodySmall,
            color = if (chat.unread > 0) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = if (chat.unread > 0) FontWeight.Medium else FontWeight.Normal,
            fontStyle = if (chat.lastDeleted) FontStyle.Italic else FontStyle.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
        if (chat.unread > 0) {
          Spacer(Modifier.width(8.dp))
          Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primary) {
            Text(
              text = if (chat.unread > 99) "99+" else "${chat.unread}",
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.onPrimary,
              modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
            )
          }
        }
      }
    }
  }
}

@Composable
fun WaChatThreadView(
  uiState: WhatsAppUiState,
  activeJid: String,
  viewModel: WhatsAppViewModel,
  modifier: Modifier = Modifier,
) {
  BackHandler { viewModel.closeChat() }

  val context = LocalContext.current
  val listState = rememberLazyListState()
  val scope = rememberCoroutineScope()
  var draft by remember { mutableStateOf("") }
  var showAttachMenu by remember { mutableStateOf(false) }
  var showSharedStoragePicker by remember { mutableStateOf(false) }
  var previewImage by remember { mutableStateOf<Pair<File, WaMessageItem>?>(null) }
  var previewVideo by remember { mutableStateOf<Pair<File, WaMessageItem>?>(null) }

  var isRecording by remember { mutableStateOf(false) }
  var recordingSeconds by remember { mutableIntStateOf(0) }
  var recordingFile by remember { mutableStateOf<File?>(null) }
  var recordingOpus by remember { mutableStateOf(false) }
  var activeRecorder by remember { mutableStateOf<MediaRecorder?>(null) }
  var voiceErrorNotice by remember { mutableStateOf<String?>(null) }

  val msgById = remember(uiState.messages) { uiState.messages.associateBy { it.id } }

  fun stopAndReleaseRecorder(deleteFile: Boolean) {
    val rec = activeRecorder
    activeRecorder = null
    isRecording = false
    runCatching { rec?.stop() }
    runCatching { rec?.release() }
    if (deleteFile) {
      recordingFile?.let { runCatching { it.delete() } }
      recordingFile = null
    }
  }

  @Suppress("DEPRECATION")
  fun beginVoiceRecording() {
    voiceErrorNotice = null
    val supportsOpusOgg = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
    val outFile =
      File(
        context.cacheDir,
        if (supportsOpusOgg) "wa_voice_${System.currentTimeMillis()}.ogg"
        else "wa_voice_${System.currentTimeMillis()}.m4a",
      )
    val recorder =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) MediaRecorder(context)
      else MediaRecorder()
    val started =
      runCatching {
        recorder.setAudioSource(MediaRecorder.AudioSource.MIC)
        if (supportsOpusOgg) {
          recorder.setOutputFormat(MediaRecorder.OutputFormat.OGG)
          recorder.setAudioEncoder(MediaRecorder.AudioEncoder.OPUS)
        } else {
          recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
          recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
          recorder.setAudioSamplingRate(44100)
          recorder.setAudioEncodingBitRate(96_000)
        }
        recorder.setOutputFile(outFile.absolutePath)
        recorder.prepare()
        recorder.start()
        true
      }.getOrElse { err ->
        runCatching { recorder.release() }
        runCatching { outFile.delete() }
        voiceErrorNotice = err.message ?: "Could not access microphone."
        false
      }
    if (started) {
      activeRecorder = recorder
      recordingFile = outFile
      recordingOpus = supportsOpusOgg
      recordingSeconds = 0
      isRecording = true
    }
  }

  val micPermissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      if (granted) {
        beginVoiceRecording()
      } else {
        voiceErrorNotice = "Microphone permission denied. Enable it in Settings to record voice notes."
      }
    }

  DisposableEffect(activeJid) {
    onDispose {
      stopAndReleaseRecorder(deleteFile = true)
    }
  }

  LaunchedEffect(isRecording) {
    while (isRecording) {
      delay(1_000L)
      recordingSeconds += 1
    }
  }

  val mediaPicker =
    rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
      if (uri != null) {
        viewModel.sendMediaFromUri(activeJid, uri, caption = draft)
        draft = ""
      }
    }

  val audioPicker =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
      if (uri != null) {
        viewModel.sendMediaFromUri(activeJid, uri, caption = draft, forcedType = "audio")
        draft = ""
      }
    }

  val docPicker =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
      if (uri != null) {
        viewModel.sendMediaFromUri(activeJid, uri, caption = draft, forcedType = "document")
        draft = ""
      }
    }

  LaunchedEffect(uiState.messages.size) {
    if (uiState.messages.isNotEmpty()) {
      listState.animateScrollToItem(uiState.messages.lastIndex)
    }
  }

  Column(modifier = modifier.fillMaxSize()) {
    // Thread Header
    Surface(
      shape = RoundedCornerShape(14.dp),
      color = MaterialTheme.colorScheme.surface,
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        IconButton(onClick = { viewModel.closeChat() }, modifier = Modifier.testTag("wa_thread_back_btn")) {
          Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back to chats")
        }
        WaAvatar(name = uiState.activeChatTitle.ifBlank { activeJid }, size = 38.dp)
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = uiState.activeChatTitle.ifBlank { activeJid },
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            text = if (uiState.bridge.sseConnected) "Live updates active" else activeJid.substringBefore("@"),
            style = MaterialTheme.typography.labelSmall,
            color = if (uiState.bridge.sseConnected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
          )
        }
        IconButton(onClick = { viewModel.refreshActiveChat() }, modifier = Modifier.testTag("wa_thread_refresh_btn")) {
          Icon(Icons.Outlined.Refresh, contentDescription = "Refresh messages")
        }
      }
    }

    // Message bubbles
    LazyColumn(
      state = listState,
      modifier = Modifier.weight(1f).fillMaxWidth().testTag("wa_thread_messages"),
      contentPadding = PaddingValues(vertical = 10.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      if (uiState.messages.isEmpty()) {
        item {
          Column(
            modifier = Modifier.fillMaxWidth().padding(28.dp).testTag("wa_thread_empty_state"),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Surface(
              shape = CircleShape,
              color = MaterialTheme.colorScheme.surfaceContainerHigh,
              border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
              modifier = Modifier.size(52.dp),
            ) {
              Box(contentAlignment = Alignment.Center) {
                Icon(
                  imageVector = Icons.AutoMirrored.Outlined.Chat,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.size(24.dp),
                )
              }
            }
            Text(
              text = "No messages yet",
              style = MaterialTheme.typography.titleSmall,
              fontWeight = FontWeight.SemiBold,
              color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
              text = "Send a message below to start chatting.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
          }
        }
      } else {
        items(uiState.messages, key = { it.id }) { msg ->
          val quotedTarget = msg.quotedId?.let { msgById[it] }
          WaMessageBubble(
            msg = msg,
            quotedTarget = quotedTarget,
            chatTitle = uiState.activeChatTitle.ifBlank { activeJid.substringBefore("@") },
            chatJid = activeJid,
            viewModel = viewModel,
            onReply = { viewModel.setReplyingTo(msg) },
            onJumpToMessage = { targetId ->
              val idx = uiState.messages.indexOfFirst { it.id == targetId }
              if (idx >= 0) {
                scope.launch { listState.animateScrollToItem(idx) }
              }
            },
            onPreviewImage = { file, _, _ -> previewImage = file to msg },
            onPreviewVideo = { file, _, _ -> previewVideo = file to msg },
          )
        }
      }
    }

    // Active reply preview bar
    val replying = uiState.replyingTo
    if (replying != null) {
      Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp).testTag("wa_reply_preview_bar"),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Column(modifier = Modifier.weight(1f)) {
            val senderLabel = if (replying.fromMe) "You" else replying.fromName.ifBlank { uiState.activeChatTitle.ifBlank { activeJid.substringBefore("@") } }
            Text(
              text = "Replying to $senderLabel",
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.SemiBold,
              color = MaterialTheme.colorScheme.primary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text = replying.replyPreviewText(),
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
          IconButton(
            onClick = { viewModel.setReplyingTo(null) },
            modifier = Modifier.testTag("wa_reply_cancel_btn"),
          ) {
            Icon(Icons.Outlined.Close, contentDescription = "Cancel reply")
          }
        }
      }
    }

    // Composer or Voice Recording bar
    if (voiceErrorNotice != null) {
      Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.errorContainer,
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text(
            text = voiceErrorNotice.orEmpty(),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onErrorContainer,
            modifier = Modifier.weight(1f),
          )
          IconButton(onClick = { voiceErrorNotice = null }) {
            Icon(Icons.Outlined.Close, contentDescription = "Dismiss")
          }
        }
      }
    }

    if (isRecording) {
      Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp).testTag("wa_voice_recording_bar"),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Box(
            modifier = Modifier.size(10.dp).clip(CircleShape).background(MaterialTheme.colorScheme.error),
          )
          Text(
            text = "${stringResource(R.string.wa_voice_recording)} (${formatWaDuration(recordingSeconds)})",
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f),
          )
          IconButton(
            onClick = { stopAndReleaseRecorder(deleteFile = true) },
            modifier = Modifier.testTag("wa_voice_cancel_btn"),
          ) {
            Icon(
              imageVector = Icons.Outlined.DeleteOutline,
              contentDescription = stringResource(R.string.wa_voice_cancel),
              tint = MaterialTheme.colorScheme.error,
            )
          }
          FilledIconButton(
            onClick = {
              val file = recordingFile
              val opus = recordingOpus
              stopAndReleaseRecorder(deleteFile = false)
              recordingFile = null
              if (file != null) {
                viewModel.sendVoiceNoteFile(activeJid, file, opus)
              }
            },
            modifier = Modifier.size(48.dp).testTag("wa_voice_send_btn"),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Outlined.Send,
              contentDescription = stringResource(R.string.wa_voice_send),
            )
          }
        }
      }
    } else {
      Row(
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Box {
          IconButton(
            onClick = { showAttachMenu = true },
            modifier = Modifier.testTag("wa_attach_menu_btn"),
          ) {
            Icon(Icons.Outlined.AttachFile, contentDescription = "Attach media or file")
          }
          DropdownMenu(expanded = showAttachMenu, onDismissRequest = { showAttachMenu = false }) {
            DropdownMenuItem(
              text = { Text("Photo or Video") },
              leadingIcon = { Icon(Icons.Outlined.PermMedia, contentDescription = null) },
              modifier = Modifier.testTag("wa_attach_photo_btn"),
              onClick = {
                showAttachMenu = false
                mediaPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
              },
            )
            DropdownMenuItem(
              text = { Text("Audio") },
              leadingIcon = { Icon(Icons.Outlined.AudioFile, contentDescription = null) },
              modifier = Modifier.testTag("wa_attach_audio_btn"),
              onClick = {
                showAttachMenu = false
                audioPicker.launch(arrayOf("audio/*"))
              },
            )
            DropdownMenuItem(
              text = { Text("Document / File") },
              leadingIcon = { Icon(Icons.Outlined.Description, contentDescription = null) },
              modifier = Modifier.testTag("wa_attach_doc_btn"),
              onClick = {
                showAttachMenu = false
                docPicker.launch(arrayOf("*/*"))
              },
            )
            DropdownMenuItem(
              text = { Text(stringResource(R.string.wa_pick_shared_storage)) },
              leadingIcon = { Icon(Icons.Outlined.FolderOpen, contentDescription = null) },
              modifier = Modifier.testTag("wa_attach_shared_storage_btn"),
              onClick = {
                showAttachMenu = false
                showSharedStoragePicker = true
              },
            )
          }
        }
        OutlinedTextField(
          value = draft,
          onValueChange = { draft = it },
          placeholder = { Text(if (replying != null) "Reply…" else "Message…") },
          shape = RoundedCornerShape(24.dp),
          maxLines = 4,
          modifier = Modifier.weight(1f).testTag("wa_composer_input"),
        )
        if (draft.isNotBlank()) {
          FilledIconButton(
            onClick = {
              viewModel.sendTextMessage(activeJid, draft)
              draft = ""
            },
            modifier = Modifier.size(48.dp).testTag("wa_composer_send_btn"),
          ) {
            Icon(Icons.AutoMirrored.Outlined.Send, contentDescription = "Send message")
          }
        } else {
          FilledIconButton(
            onClick = {
              val granted =
                ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                  PackageManager.PERMISSION_GRANTED
              if (granted) {
                beginVoiceRecording()
              } else {
                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
              }
            },
            modifier = Modifier.size(48.dp).testTag("wa_composer_mic_btn"),
          ) {
            Icon(Icons.Outlined.Mic, contentDescription = stringResource(R.string.wa_record_voice_note))
          }
        }
      }
    }
  }

  if (showSharedStoragePicker) {
    WaSharedStoragePickerDialog(
      viewModel = viewModel,
      onSelectFile = { file ->
        showSharedStoragePicker = false
        viewModel.sendSharedStorageFile(activeJid, file, caption = draft)
        draft = ""
      },
      onDismiss = { showSharedStoragePicker = false },
    )
  }

  previewImage?.let { (file, msg) ->
    WaFullImageDialog(
      file = file,
      caption = msg.text,
      onSave = {
        val rel = msg.mediaPath ?: return@WaFullImageDialog
        viewModel.saveMediaToDownloads(rel, msg.fileName ?: "photo_${msg.id}.jpg", msg.mimetype)
      },
      onDismiss = { previewImage = null },
    )
  }
  previewVideo?.let { (file, msg) ->
    WaVideoPlayerDialog(
      file = file,
      title = msg.fileName ?: "Video",
      onSave = {
        val rel = msg.mediaPath ?: return@WaVideoPlayerDialog
        viewModel.saveMediaToDownloads(rel, msg.fileName ?: "video_${msg.id}.mp4", msg.mimetype)
      },
      onDismiss = { previewVideo = null },
    )
  }
}

@Composable
private fun WaSharedStoragePickerDialog(
  viewModel: WhatsAppViewModel,
  onSelectFile: (File) -> Unit,
  onDismiss: () -> Unit,
) {
  val context = LocalContext.current
  val rootDir = remember(context) { ServerPreferences(context).getRootDirectory() }
  var filter by remember { mutableStateOf("") }
  var files by remember { mutableStateOf<List<File>>(emptyList()) }

  LaunchedEffect(filter, rootDir.absolutePath) {
    files =
      withContext(Dispatchers.IO) {
        viewModel.listSharedStorageCandidates(rootDir, filter)
      }
  }

  AlertDialog(
    onDismissRequest = onDismiss,
    modifier = Modifier.testTag("wa_shared_storage_dialog"),
    title = { Text(stringResource(R.string.wa_pick_shared_storage)) },
    text = {
      Column(
        modifier = Modifier.fillMaxWidth().heightIn(max = 380.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        OutlinedTextField(
          value = filter,
          onValueChange = { filter = it },
          placeholder = { Text("Filter shared files…") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        if (files.isEmpty()) {
          Text(
            text = "No matching files under ${rootDir.name} (20 MB max).",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        } else {
          LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(files, key = { it.absolutePath }) { f ->
              Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable {
                  onSelectFile(f)
                },
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 10.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                  Icon(Icons.Outlined.Description, contentDescription = null, modifier = Modifier.size(20.dp))
                  Column(modifier = Modifier.weight(1f)) {
                    Text(f.name, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                      "${DeviceStats.formatBytes(f.length())} • ${f.parentFile?.name.orEmpty()}",
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                  }
                }
              }
            }
          }
        }
      }
    },
    confirmButton = {},
    dismissButton = {
      TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
        Text(stringResource(R.string.action_close))
      }
    },
  )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun WaMessageBubble(
  msg: WaMessageItem,
  quotedTarget: WaMessageItem?,
  chatTitle: String,
  chatJid: String,
  viewModel: WhatsAppViewModel,
  onReply: () -> Unit,
  onJumpToMessage: (String) -> Unit,
  onPreviewImage: (File, String, String?) -> Unit,
  onPreviewVideo: (File, String, String?) -> Unit,
) {
  var showMenu by remember { mutableStateOf(false) }
  val alignment = if (msg.fromMe) Alignment.End else Alignment.Start
  val bubbleShape =
    if (msg.fromMe) RoundedCornerShape(topStart = 16.dp, topEnd = 4.dp, bottomStart = 16.dp, bottomEnd = 16.dp)
    else RoundedCornerShape(topStart = 4.dp, topEnd = 16.dp, bottomStart = 16.dp, bottomEnd = 16.dp)
  val bubbleColor =
    if (msg.fromMe) MaterialTheme.colorScheme.primaryContainer
    else MaterialTheme.colorScheme.surfaceContainerHigh

  Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = alignment) {
    Box {
      Surface(
        shape = bubbleShape,
        color = bubbleColor,
        tonalElevation = 1.dp,
        modifier =
          Modifier.widthIn(min = 92.dp, max = 300.dp).combinedClickable(
            onClick = {},
            onLongClick = { if (!msg.deleted) showMenu = true },
          ),
      ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
          val qId = msg.quotedId
          if (!qId.isNullOrBlank() && !msg.deleted) {
            val qSender =
              when {
                quotedTarget?.fromMe == true -> "You"
                !quotedTarget?.fromName.isNullOrBlank() -> quotedTarget.fromName
                !msg.quotedFrom.isNullOrBlank() -> msg.quotedFrom.substringBefore("@")
                else -> chatTitle
              }
            val qText = quotedTarget?.replyPreviewText() ?: "Original message"
            Surface(
              shape = RoundedCornerShape(8.dp),
              color = MaterialTheme.colorScheme.surface.copy(alpha = 0.65f),
              border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
              modifier = Modifier.fillMaxWidth().clickable { onJumpToMessage(qId) }.testTag("wa_quote_box"),
            ) {
              Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)) {
                Text(
                  text = qSender,
                  style = MaterialTheme.typography.labelSmall,
                  fontWeight = FontWeight.SemiBold,
                  color = MaterialTheme.colorScheme.primary,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                Text(
                  text = qText,
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  maxLines = 2,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }
          }
          if (msg.viewOnce && !msg.deleted) {
            Text(
              "View once",
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.SemiBold,
              color = MaterialTheme.colorScheme.primary,
            )
          }
          if (msg.deleted) {
            Text(
              "This message was deleted",
              style = MaterialTheme.typography.bodyMedium,
              fontStyle = FontStyle.Italic,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          } else {
            if (msg.hasMediaType || msg.type in setOf("location", "contact", "poll")) {
              WaMediaContent(
                msg = msg,
                chatJid = chatJid,
                viewModel = viewModel,
                onPreviewImage = onPreviewImage,
                onPreviewVideo = onPreviewVideo,
              )
            }
            if (msg.text.isNotBlank() && msg.type != "poll") {
              Text(msg.text, style = MaterialTheme.typography.bodyMedium)
            } else if (!msg.hasMediaType && msg.type !in setOf("location", "contact", "poll")) {
              Text(
                msg.text.ifBlank { "[${msg.type}]" },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
          Row(
            modifier = Modifier.align(Alignment.End),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            if (msg.edited && !msg.deleted) {
              Text("edited", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(
              formatWaTimestamp(msg.timestamp, includeDateForOlder = false),
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (msg.fromMe) {
              val readOrPlayed = msg.status == "read" || msg.status == "played"
              val delivered = msg.status == "delivered" || readOrPlayed
              Icon(
                if (delivered) Icons.Outlined.DoneAll else Icons.Outlined.Check,
                contentDescription = msg.status.ifBlank { "sent" },
                tint = if (readOrPlayed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(14.dp),
              )
            }
          }
        }
      }
      DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
        DropdownMenuItem(
          text = { Text("Reply") },
          leadingIcon = { Icon(Icons.AutoMirrored.Outlined.Reply, contentDescription = null) },
          onClick = {
            showMenu = false
            onReply()
          },
        )
        listOf("👍", "❤️", "😂", "😮", "🙏").forEach { emoji ->
          DropdownMenuItem(
            text = { Text("React $emoji") },
            onClick = {
              showMenu = false
              viewModel.reactToMessage(chatJid, msg.id, emoji)
            },
          )
        }
        if (msg.fromMe) {
          DropdownMenuItem(
            text = { Text("Delete for everyone", color = MaterialTheme.colorScheme.error) },
            onClick = {
              showMenu = false
              viewModel.deleteMessage(chatJid, msg.id)
            },
          )
        }
      }
    }
    if (msg.reactions.isNotEmpty()) {
      Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.padding(top = 2.dp),
      ) {
        Text(
          text = msg.reactions.joinToString(" ") { it.emoji },
          style = MaterialTheme.typography.labelMedium,
          modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
        )
      }
    }
  }
}
