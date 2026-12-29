package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.LaunchedEffect
import com.example.DeviceStats
import com.example.R
import com.example.lanfilebox.whatsapp.WhatsAppJsonParser
import com.example.lanfilebox.whatsapp.WhatsAppOfflineStore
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
  onOpenBackupSettings: () -> Unit = {},
) {
  var subTab by rememberSaveable { mutableStateOf(WaSubTab.DASHBOARD) }
  val totalUnread = remember(uiState.chats) { uiState.chats.sumOf { it.unread } }
  val storyGroups =
    remember(uiState.statuses, uiState.viewedStatusIds) {
      WhatsAppJsonParser.groupStatusesBySender(uiState.statuses, uiState.viewedStatusIds)
    }
  val unviewedStories = remember(storyGroups) { storyGroups.sumOf { it.unviewedCount } }

  LaunchedEffect(subTab) {
    if (subTab == WaSubTab.STATUS) {
      viewModel.refreshStatuses()
    }
  }

  Column(
    modifier = Modifier.widthIn(max = 960.dp).fillMaxSize().padding(horizontal = 16.dp, vertical = 10.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    SegmentedSubTabBar(
      options =
        WaSubTab.entries.map { tab ->
          val lbl =
            when {
              tab == WaSubTab.CHATS && totalUnread > 0 -> "Chats ($totalUnread)"
              tab == WaSubTab.STATUS && unviewedStories > 0 -> "Stories ($unviewedStories)"
              else -> tab.label
            }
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
          cachedSearchResults = uiState.cachedSearchResults,
          onSearchMessages = { viewModel.searchCachedMessages(it) },
          onOpenSearchHit = { hit -> viewModel.openChat(hit.chatJid, hit.chatName) },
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
            item {
              WhatsAppLiveDiagnosticsCard(
                bridge = uiState.bridge,
                onForceSync = { viewModel.refreshAllData() },
                onReconnectStream = { viewModel.reconnectLiveStream() },
                onRecoverEngine = { viewModel.recoverEngine() },
                onBuildCopyText = { viewModel.buildDiagnosticsText() },
                onCopied = { viewModel.refreshRuntimeInfo() },
              )
            }
            item {
              WhatsAppCacheManagementCard(
                cacheBytes = uiState.offlineCacheBytes,
                retentionDays = uiState.cacheRetentionDays,
                onSelectRetentionDays = { viewModel.updateCacheRetentionDays(it) },
                onClearCacheNow = { viewModel.clearMediaCacheNow() },
              )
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
            if (storyGroups.isEmpty()) {
              item { EmptyWaCard(Icons.AutoMirrored.Outlined.Chat, "No active statuses in the last 24 hours.") }
            } else {
              items(storyGroups, key = { it.groupKey }) { group ->
                WhatsAppStoryGroupCard(
                  group = group,
                  viewedIds = uiState.viewedStatusIds,
                  viewModel = viewModel,
                )
              }
            }
          }

          WaSubTab.CHATS -> Unit
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun WhatsAppCacheManagementCard(
  cacheBytes: Long,
  retentionDays: Int,
  onSelectRetentionDays: (Int) -> Unit,
  onClearCacheNow: () -> Unit,
) {
  OutlinedCard(
    shape = RoundedCornerShape(18.dp),
    colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier.fillMaxWidth().testTag("wa_cache_management_card"),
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
        Text(
          text = stringResource(R.string.wa_cache_retention_label),
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.SemiBold,
        )
        Text(
          text = DeviceStats.formatBytes(cacheBytes),
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.primary,
          fontWeight = FontWeight.Bold,
        )
      }
      Text(
        text = "Automatically prune cached offline messages and downloaded media older than your selected retention window (session login stays intact).",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        WhatsAppOfflineStore.VALID_RETENTION_DAYS.forEach { days ->
          val label = if (days == 0) "Off" else "${days}d"
          FilterChip(
            selected = retentionDays == days,
            onClick = { onSelectRetentionDays(days) },
            label = { Text(label) },
            modifier = Modifier.heightIn(min = 48.dp).testTag("wa_retention_chip_$days"),
          )
        }
      }
      OutlinedButton(
        onClick = onClearCacheNow,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("wa_clear_cache_btn"),
      ) {
        Icon(Icons.Outlined.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text("Clean Up Offline & Media Cache Now")
      }
    }
  }
}

@Composable
private fun EmptyWaCard(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String) {
  OutlinedCard(
    shape = RoundedCornerShape(16.dp),
    colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(24.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Surface(
        shape = androidx.compose.foundation.shape.CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.size(48.dp),
      ) {
        Box(contentAlignment = Alignment.Center) {
          Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
        }
      }
      Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
      )
    }
  }
}
