package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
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
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.DoneAll
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.PermMedia
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.lanfilebox.whatsapp.WaChatSummary
import com.example.lanfilebox.whatsapp.WaMessageItem
import com.example.lanfilebox.whatsapp.WhatsAppUiState
import com.example.lanfilebox.whatsapp.WhatsAppViewModel
import java.io.File

@Composable
fun WaChatsListView(
  chats: List<WaChatSummary>,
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
  Column(modifier = modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      OutlinedTextField(
        value = search,
        onValueChange = { search = it },
        placeholder = { Text("Search chats…") },
        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
        singleLine = true,
        shape = RoundedCornerShape(24.dp),
        modifier = Modifier.weight(1f).testTag("wa_chat_search_input"),
      )
      IconButton(onClick = onRefresh, modifier = Modifier.testTag("wa_chats_refresh_btn")) {
        Icon(Icons.Outlined.Refresh, contentDescription = "Refresh chats")
      }
    }
    if (filtered.isEmpty()) {
      OutlinedCard(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(28.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Icon(Icons.AutoMirrored.Outlined.Chat, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(32.dp))
          Text(
            if (chats.isEmpty()) "No conversations yet. Link your WhatsApp account to load chats and receive live messages."
            else "No chats match \"$search\".",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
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

  val listState = rememberLazyListState()
  val scope = rememberCoroutineScope()
  var draft by remember { mutableStateOf("") }
  var showAttachMenu by remember { mutableStateOf(false) }
  var previewImage by remember { mutableStateOf<Pair<File, WaMessageItem>?>(null) }
  var previewVideo by remember { mutableStateOf<Pair<File, WaMessageItem>?>(null) }

  val msgById = remember(uiState.messages) { uiState.messages.associateBy { it.id } }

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
          Box(modifier = Modifier.fillMaxWidth().padding(28.dp), contentAlignment = Alignment.Center) {
            Text(
              "No messages in this conversation yet. Send a message below to start chatting.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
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

    // Composer bar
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
      FilledIconButton(
        onClick = {
          if (draft.isNotBlank()) {
            viewModel.sendTextMessage(activeJid, draft)
            draft = ""
          }
        },
        enabled = draft.isNotBlank(),
        modifier = Modifier.size(48.dp).testTag("wa_composer_send_btn"),
      ) {
        Icon(Icons.AutoMirrored.Outlined.Send, contentDescription = "Send message")
      }
    }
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
