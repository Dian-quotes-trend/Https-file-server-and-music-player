package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import com.example.lanfilebox.whatsapp.WhatsAppUiState
import com.example.lanfilebox.whatsapp.WhatsAppViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private enum class WaSubTab(val label: String, val tag: String) {
  DASHBOARD("Status", "wa_subtab_dashboard"),
  PAIR("Pair", "wa_subtab_pair"),
  CHATS("Chats", "wa_subtab_chats"),
  CONTACTS("Contacts", "wa_subtab_contacts"),
  STATUS("Stories", "wa_subtab_stories"),
}

@Composable
fun WhatsAppTabScreen(
  uiState: WhatsAppUiState,
  viewModel: WhatsAppViewModel,
  onOpenBackupSettings: () -> Unit = {},
) {
  var subTab by rememberSaveable { mutableStateOf(WaSubTab.DASHBOARD) }
  val totalUnread = remember(uiState.chats) { uiState.chats.sumOf { it.unread } }

  Column(
    modifier = Modifier.widthIn(max = 960.dp).fillMaxSize().padding(horizontal = 16.dp, vertical = 10.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    SegmentedSubTabBar(
      options =
        WaSubTab.entries.map { tab ->
          val lbl = if (tab == WaSubTab.CHATS && totalUnread > 0) "Chats ($totalUnread)" else tab.label
          SubTabOption(tab, lbl, tab.tag)
        },
      selected = subTab,
      onSelect = { subTab = it },
    )

    if (uiState.statusMessage.isNotBlank()) {
      Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Text(
          text = uiState.statusMessage,
          style = MaterialTheme.typography.bodySmall,
          modifier = Modifier.padding(10.dp),
        )
      }
    }

    if (subTab == WaSubTab.CHATS) {
      val activeJid = uiState.activeChatJid
      if (activeJid != null) {
        WaChatThreadView(
          uiState = uiState,
          activeJid = activeJid,
          viewModel = viewModel,
          modifier = Modifier.weight(1f).fillMaxWidth(),
        )
      } else {
        WaChatsListView(
          chats = uiState.chats,
          onOpenChat = { chat -> viewModel.openChat(chat.id, chat.displayName) },
          onRefresh = { viewModel.refreshAllData() },
          modifier = Modifier.weight(1f).fillMaxWidth(),
        )
      }
    } else {
      LazyColumn(
        modifier = Modifier.weight(1f).fillMaxWidth().testTag("wa_lazy_list"),
        contentPadding = PaddingValues(bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        when (subTab) {
          WaSubTab.DASHBOARD -> {
            item {
              WhatsAppEngineProvisionCard(
                engine = uiState.engine,
                bridge = uiState.bridge,
                loopbackPort = uiState.loopbackPort,
                onInstallAndStart = { viewModel.installAndStart() },
                onCancel = { viewModel.cancelInstall() },
                onRetry = { viewModel.retryInstall() },
                onStart = { viewModel.startEngine() },
                onStop = { viewModel.stopEngine() },
                onRestart = { viewModel.restartEngine() },
                onCheckHealth = { viewModel.checkHealth() },
                onRepair = { viewModel.repairInstallation() },
                onCheckUpdates = { viewModel.checkForUpdates() },
                onUpdateNow = { viewModel.updateNow() },
                onDismissUpdate = { viewModel.dismissUpdate() },
                onDismissCrashReport = { viewModel.dismissCrashReport() },
                onRefresh = {
                  viewModel.refreshRuntimeInfo()
                  viewModel.refreshAllData()
                },
              )
            }
            item {
              OutlinedCard(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
              ) {
                Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                  Text("Preserved Toolkit Defaults", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                  Text(
                    text = "• Full history sync: ON\n• Auto-download chat media: OFF (on-demand)\n• View-once auto-save: OFF\n• Auto-view & auto-download statuses: OFF\n• Offline message cache: ON (app-private, excluded from Auto Backup & LAN Files)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                  Spacer(Modifier.heightIn(min = 4.dp))
                  OutlinedButton(
                    onClick = onOpenBackupSettings,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("wa_open_backup_btn"),
                  ) {
                    Text("Backup / Restore Session & Settings")
                  }
                }
              }
            }
          }

          WaSubTab.PAIR -> {
            item {
              WaPairCard(uiState = uiState, viewModel = viewModel)
            }
          }

          WaSubTab.CONTACTS -> {
            item {
              var q by remember { mutableStateOf("") }
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                  value = q,
                  onValueChange = {
                    q = it
                    viewModel.searchContacts(it)
                  },
                  label = { Text("Search contacts") },
                  singleLine = true,
                  modifier = Modifier.weight(1f),
                )
                OutlinedButton(
                  onClick = { viewModel.syncContacts() },
                  modifier = Modifier.heightIn(min = 48.dp).testTag("wa_sync_contacts_btn"),
                ) {
                  Icon(Icons.Outlined.Sync, contentDescription = "Sync contacts", modifier = Modifier.size(16.dp))
                  Spacer(Modifier.width(4.dp))
                  Text("Sync")
                }
              }
            }
            if (uiState.contacts.isEmpty()) {
              item { EmptyWaCard(Icons.Outlined.Group, "No synchronized contacts yet.") }
            } else {
              items(uiState.contacts, key = { it.jid }) { c ->
                OutlinedCard(
                  shape = RoundedCornerShape(14.dp),
                  colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface),
                  border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                  modifier =
                    Modifier.fillMaxWidth().clickable {
                      viewModel.openChat(c.jid, c.name)
                      subTab = WaSubTab.CHATS
                    },
                ) {
                  Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                  ) {
                    WaAvatar(name = c.name, size = 40.dp)
                    Column(modifier = Modifier.weight(1f)) {
                      Text(c.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                      Text(
                        c.phone.ifBlank { c.jid },
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                      )
                    }
                    if (c.saved) {
                      Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                      ) {
                        Text("Saved", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
                      }
                    }
                  }
                }
              }
            }
          }

          WaSubTab.STATUS -> {
            item {
              var statusDraft by remember { mutableStateOf("") }
              OutlinedCard(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
              ) {
                Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                  Text("Publish Text Status", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                  OutlinedTextField(
                    value = statusDraft,
                    onValueChange = { statusDraft = it },
                    placeholder = { Text("Share a status update (saved contacts audience)…") },
                    modifier = Modifier.fillMaxWidth(),
                  )
                  Button(
                    onClick = {
                      viewModel.postTextStatus(statusDraft)
                      statusDraft = ""
                    },
                    enabled = statusDraft.isNotBlank(),
                    modifier = Modifier.heightIn(min = 48.dp),
                  ) {
                    Text("Post Status")
                  }
                }
              }
            }
            if (uiState.statuses.isEmpty()) {
              item { EmptyWaCard(Icons.AutoMirrored.Outlined.Chat, "No active statuses in the last 24 hours.") }
            } else {
              items(uiState.statuses, key = { it.id }) { s ->
                val relMedia = s.mediaPath ?: s.mediaUrl
                val statusLabel =
                  when {
                    s.text.isNotBlank() -> s.text
                    s.type == "image" -> "Photo status"
                    s.type == "video" -> "Video status"
                    s.type == "gif" -> "GIF status"
                    s.type == "audio" || s.type == "voice" -> "Audio status"
                    s.type == "sticker" -> "Sticker status"
                    s.type == "document" -> s.fileName ?: "Document status"
                    s.type == "video_note" -> "Video note status"
                    else -> s.type.replaceFirstChar { it.uppercase() }
                  }
                val sizeLabel =
                  if (s.mediaSizeBytes >= 1_048_576L) {
                    String.format(java.util.Locale.US, "%.1f MB", s.mediaSizeBytes / 1_048_576.0)
                  } else if (s.mediaSizeBytes > 0L) {
                    "${(s.mediaSizeBytes / 1024L).coerceAtLeast(1L)} KB"
                  } else {
                    ""
                  }
                var previewBmp by remember(relMedia) { mutableStateOf<ImageBitmap?>(null) }
                if (!relMedia.isNullOrBlank() && (s.type == "image" || s.type == "sticker")) {
                  LaunchedEffect(relMedia) {
                    val file = viewModel.fetchCachedMediaFile(relMedia)
                    if (file != null) {
                      previewBmp = withContext(Dispatchers.IO) {
                        runCatching { BitmapFactory.decodeFile(file.absolutePath)?.asImageBitmap() }.getOrNull()
                      }
                    }
                  }
                }
                OutlinedCard(
                  shape = RoundedCornerShape(14.dp),
                  colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface),
                  border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                  modifier = Modifier.fillMaxWidth().testTag("wa_status_card_${s.id}"),
                ) {
                  Column(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                  ) {
                    Row(
                      modifier = Modifier.fillMaxWidth(),
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                      WaAvatar(name = if (s.fromMe) "Me" else s.posterName, size = 40.dp)
                      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                          Text(
                            if (s.fromMe) "My Status" else s.posterName,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                          )
                          Text(
                            formatWaTimestamp(s.timestamp),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                          )
                        }
                        if (!s.fromMe && s.posterPhone.isNotBlank() && !s.posterName.contains(s.posterPhone)) {
                          Text(
                            "+${s.posterPhone}",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                          )
                        }
                      }
                      if (s.fromMe) {
                        IconButton(
                          onClick = { viewModel.deleteOwnStatus(s.id) },
                          modifier = Modifier.testTag("wa_status_delete_${s.id}"),
                        ) {
                          Icon(Icons.Outlined.Delete, contentDescription = "Delete status", tint = MaterialTheme.colorScheme.error)
                        }
                      }
                    }

                    if (previewBmp != null) {
                      Image(
                        bitmap = previewBmp!!,
                        contentDescription = "Status media from ${s.posterName}",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxWidth().height(180.dp).clip(RoundedCornerShape(10.dp)),
                      )
                    }

                    if (s.hasMediaType) {
                      val metaText = buildString {
                        append(s.type.replace('_', ' ').uppercase())
                        if (sizeLabel.isNotBlank()) append(" · $sizeLabel")
                        if (!relMedia.isNullOrBlank()) append(" · Saved")
                      }
                      Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHighest,
                      ) {
                        Text(
                          metaText,
                          style = MaterialTheme.typography.labelSmall,
                          color = MaterialTheme.colorScheme.onSurfaceVariant,
                          modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                      }
                    }

                    Text(statusLabel, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                      if (s.hasMediaType && relMedia.isNullOrBlank()) {
                        OutlinedButton(
                          onClick = { viewModel.downloadStatusMedia(s) },
                          enabled = !s.isDownloadingMedia,
                          modifier = Modifier.heightIn(min = 48.dp).testTag("wa_status_download_${s.id}"),
                        ) {
                          if (s.isDownloadingMedia) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(6.dp))
                            Text("Downloading…")
                          } else {
                            Icon(Icons.Outlined.Download, contentDescription = "Download status media", modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Download Media")
                          }
                        }
                      } else if (!relMedia.isNullOrBlank()) {
                        OutlinedButton(
                          onClick = {
                            viewModel.saveMediaToDownloads(
                              relMedia,
                              s.fileName ?: "status_${s.id}",
                              s.mimetype,
                            )
                          },
                          modifier = Modifier.heightIn(min = 48.dp).testTag("wa_status_save_${s.id}"),
                        ) {
                          Icon(Icons.Outlined.Download, contentDescription = "Save status media to Downloads", modifier = Modifier.size(16.dp))
                          Spacer(Modifier.width(6.dp))
                          Text("Save")
                        }
                      }
                      if (!s.fromMe) {
                        OutlinedButton(
                          onClick = { viewModel.markStatusViewed(s) },
                          modifier = Modifier.heightIn(min = 48.dp).testTag("wa_status_view_${s.id}"),
                        ) {
                          Icon(Icons.Outlined.Visibility, contentDescription = "Mark status viewed", modifier = Modifier.size(16.dp))
                          Spacer(Modifier.width(6.dp))
                          Text("Mark Viewed")
                        }
                      }
                    }
                  }
                }
              }
            }
          }

          WaSubTab.CHATS -> Unit
        }
      }
    }
  }
}

@Composable
private fun EmptyWaCard(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String) {
  OutlinedCard(
    shape = RoundedCornerShape(14.dp),
    colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(20.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(28.dp))
      Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
  }
}
