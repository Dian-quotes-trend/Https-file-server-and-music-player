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
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.Chat
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.lanfilebox.whatsapp.WhatsAppUiState
import com.example.lanfilebox.whatsapp.WhatsAppViewModel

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
) {
  var subTab by rememberSaveable { mutableStateOf(WaSubTab.DASHBOARD) }

  Column(
    modifier = Modifier.widthIn(max = 960.dp).fillMaxSize().padding(horizontal = 16.dp, vertical = 10.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    SegmentedSubTabBar(
      options = WaSubTab.entries.map { SubTabOption(it, it.label, it.tag) },
      selected = subTab,
      onSelect = { subTab = it },
    )

    if (!uiState.bridge.runtimeAvailable) {
      OutlinedCard(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.outlinedCardColors(
          containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.25f)
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth().testTag("wa_runtime_missing_banner"),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(14.dp),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          verticalAlignment = Alignment.Top,
        ) {
          Icon(
            imageVector = Icons.Outlined.WarningAmber,
            contentDescription = "Runtime not bundled",
            tint = MaterialTheme.colorScheme.tertiary,
            modifier = Modifier.size(22.dp),
          )
          Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
              text = "Embedded Node.js Runtime Not Bundled",
              style = MaterialTheme.typography.titleSmall,
              fontWeight = FontWeight.SemiBold,
            )
            Text(
              text = uiState.bridge.runtimeMessage.ifBlank {
                "Place a 16 KB aligned arm64-v8a Node.js 20+/24+ libnode.so and compile the JNI bridge via NDK r27+. See docs/WHATSAPP_RUNTIME_SETUP.md."
              },
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }
    }

    if (uiState.statusMessage.isNotBlank() && uiState.bridge.runtimeAvailable) {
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

    LazyColumn(
      modifier = Modifier.weight(1f).fillMaxWidth().testTag("wa_lazy_list"),
      contentPadding = PaddingValues(bottom = 16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      when (subTab) {
        WaSubTab.DASHBOARD -> {
          item {
            OutlinedCard(
              shape = RoundedCornerShape(18.dp),
              colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface),
              border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
              modifier = Modifier.fillMaxWidth().testTag("wa_dashboard_card"),
            ) {
              Column(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Text("Local WhatsApp Engine", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                  Text(
                    text = uiState.bridge.engineState.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.primary,
                  )
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                WaMetaRow("Loopback API", "127.0.0.1:${uiState.loopbackPort}")
                WaMetaRow("Connection", uiState.bridge.connectionState)
                WaMetaRow("Phone", uiState.bridge.phoneNumber.ifBlank { "Not linked" })
                WaMetaRow("Contacts", "${uiState.bridge.contactsSaved} saved / ${uiState.bridge.contactsTotal} total")
                WaMetaRow("Active Chats", "${uiState.bridge.chatsTotal}")
                WaMetaRow("Statuses (24h)", "${uiState.bridge.statusesTotal}")
                WaMetaRow("Scope", "Personal chats only (no groups/channels)")
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  Button(
                    onClick = { viewModel.startEngine() },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("wa_start_engine_btn"),
                  ) {
                    Icon(Icons.Outlined.PlayArrow, contentDescription = "Start engine", modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Start")
                  }
                  OutlinedButton(
                    onClick = { viewModel.stopEngine() },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("wa_stop_engine_btn"),
                  ) {
                    Icon(Icons.Outlined.Stop, contentDescription = "Stop engine", modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Stop")
                  }
                  IconButton(
                    onClick = { viewModel.refreshAllData() },
                    modifier = Modifier.testTag("wa_refresh_btn"),
                  ) {
                    Icon(Icons.Outlined.Refresh, contentDescription = "Refresh WhatsApp status")
                  }
                }
              }
            }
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
                  text = "• Full history sync: ON\n• Auto-download chat media: ON\n• View-once auto-save: OFF\n• Auto-view & auto-download statuses: OFF\n• Storage: App-private, excluded from Auto Backup & LAN Files",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
          }
        }

        WaSubTab.PAIR -> {
          item {
            var cc by remember { mutableStateOf("256") }
            var phone by remember { mutableStateOf("") }
            OutlinedCard(
              shape = RoundedCornerShape(18.dp),
              colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface),
              border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
              modifier = Modifier.fillMaxWidth().testTag("wa_pair_card"),
            ) {
              Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                  Icon(Icons.Outlined.QrCode2, contentDescription = "Pair device", tint = MaterialTheme.colorScheme.primary)
                  Text("Link WhatsApp Account", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                }
                OutlinedButton(
                  onClick = { viewModel.fetchQr() },
                  modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("wa_fetch_qr_btn"),
                ) {
                  Text("Fetch Live QR Payload")
                }
                if (uiState.qrText.isNotBlank()) {
                  Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                  ) {
                    Text(
                      text = "QR payload ready (scan from linked device screen): ${uiState.qrText.take(42)}…",
                      style = MaterialTheme.typography.bodySmall,
                      fontFamily = FontFamily.Monospace,
                      modifier = Modifier.padding(10.dp),
                    )
                  }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                  OutlinedTextField(
                    value = cc,
                    onValueChange = { if (it.length <= 4) cc = it.filter(Char::isDigit) },
                    label = { Text("Code") },
                    singleLine = true,
                    modifier = Modifier.width(92.dp),
                  )
                  OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it.filter(Char::isDigit) },
                    label = { Text("Phone number") },
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("wa_pair_phone_input"),
                  )
                }
                Button(
                  onClick = { viewModel.requestPairingCode(cc, phone) },
                  modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("wa_request_pair_btn"),
                ) {
                  Text("Request 8-Char Pairing Code")
                }
                if (uiState.pairingCode.isNotBlank()) {
                  Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth(),
                  ) {
                    Text(
                      text = uiState.pairingCode,
                      style = MaterialTheme.typography.headlineSmall,
                      fontFamily = FontFamily.Monospace,
                      fontWeight = FontWeight.Bold,
                      modifier = Modifier.padding(14.dp),
                    )
                  }
                }
                TextButton(
                  onClick = { viewModel.logout() },
                  modifier = Modifier.heightIn(min = 48.dp).testTag("wa_logout_btn"),
                ) {
                  Text("Log Out & Wipe Session", color = MaterialTheme.colorScheme.error)
                }
              }
            }
          }
        }

        WaSubTab.CHATS -> {
          val activeJid = uiState.activeChatJid
          if (activeJid != null) {
            item {
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                IconButton(onClick = { viewModel.closeChat() }) {
                  Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back to chats")
                }
                Text(uiState.activeChatTitle.ifBlank { activeJid }, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
              }
            }
            if (uiState.messages.isEmpty()) {
              item { Text("No messages returned yet for this conversation.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            } else {
              items(uiState.messages, key = { it.id }) { msg ->
                Surface(
                  shape = RoundedCornerShape(14.dp),
                  color = if (msg.fromMe) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f) else MaterialTheme.colorScheme.surfaceContainerHigh,
                  modifier = Modifier.fillMaxWidth(),
                ) {
                  Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                      text = if (msg.viewOnce) "[View once ${msg.type}] ${msg.text}" else msg.text.ifBlank { "[${msg.type}]" },
                      style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                      text = "${if (msg.fromMe) "You" else "Contact"} • ${msg.status}",
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                }
              }
            }
            item {
              var draft by remember { mutableStateOf("") }
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                  value = draft,
                  onValueChange = { draft = it },
                  placeholder = { Text("Type a message…") },
                  modifier = Modifier.weight(1f),
                  singleLine = true,
                )
                IconButton(
                  onClick = {
                    viewModel.sendTextMessage(activeJid, draft)
                    draft = ""
                  },
                ) {
                  Icon(Icons.AutoMirrored.Outlined.Send, contentDescription = "Send message")
                }
              }
            }
          } else if (uiState.chats.isEmpty()) {
            item {
              EmptyWaCard(Icons.Outlined.Chat, "No conversations yet. Start the engine and link your WhatsApp account to load real chats.")
            }
          } else {
            items(uiState.chats, key = { it.id }) { chat ->
              OutlinedCard(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth().clickable { viewModel.openChat(chat.id, chat.displayName) },
              ) {
                Row(modifier = Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text(chat.displayName, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(chat.lastText.ifBlank { chat.phone }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                  }
                  if (chat.unread > 0) {
                    Text("${chat.unread}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                  }
                }
              }
            }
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
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth().clickable {
                  viewModel.openChat(c.jid, c.name)
                  subTab = WaSubTab.CHATS
                },
              ) {
                Column(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
                  Text(c.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                  Text(c.phone.ifBlank { c.jid }, style = MaterialTheme.typography.labelSmall, fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
            item { EmptyWaCard(Icons.Outlined.Chat, "No active statuses in the last 24 hours.") }
          } else {
            items(uiState.statuses, key = { it.id }) { s ->
              OutlinedCard(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
              ) {
                Row(modifier = Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text(if (s.fromMe) "My Status" else s.posterName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                    Text(s.text.ifBlank { "[${s.type}]" }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                  }
                  if (s.fromMe) {
                    IconButton(onClick = { viewModel.deleteOwnStatus(s.id) }) {
                      Icon(Icons.Outlined.Delete, contentDescription = "Delete status", tint = MaterialTheme.colorScheme.error)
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

@Composable
private fun WaMetaRow(label: String, value: String) {
  Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
    Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Text(value, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Medium)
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
