package com.example.ui.hub

import android.app.Application
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Settings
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
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.DeviceStats
import com.example.R
import com.example.lanfilebox.whatsapp.WhatsAppJsonParser
import com.example.lanfilebox.whatsapp.WhatsAppViewModel
import com.example.ui.SegmentedSubTabBar
import com.example.ui.SubTabOption
import com.example.ui.WaAvatar
import com.example.ui.WaChatThreadView
import com.example.ui.WaChatsListView
import com.example.ui.WaPairCard
import com.example.ui.WhatsAppCacheManagementCard
import com.example.ui.WhatsAppEngineProvisionCard
import com.example.ui.WhatsAppLiveDiagnosticsCard
import com.example.ui.WhatsAppStoryGroupCard

private enum class HubWaTab(val label: String, val tag: String) {
  CHATS("Chats", "hub_wa_tab_chats"),
  CONTACTS("Contacts", "hub_wa_tab_contacts"),
  STORIES("Stories", "hub_wa_tab_stories"),
  STATUS("Engine", "hub_wa_tab_status"),
  PAIR("Pair", "hub_wa_tab_pair"),
}

/**
 * Native Jetpack Compose WhatsApp screen hosted directly inside ServerHubActivity.
 * Starts on Chats with instant offline cached message search (zero WebView allocation).
 */
@Composable
fun ServerHubWhatsAppScreen(
  onBackToHub: () -> Unit,
  onOpenSettingsBackup: () -> Unit = {},
) {
  val context = LocalContext.current
  val vmStore = remember(context) { androidx.lifecycle.ViewModelStore() }
  val viewModel =
    remember(vmStore, context) {
      val app = context.applicationContext as Application
      androidx.lifecycle.ViewModelProvider(
        vmStore,
        androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.getInstance(app),
      )[WhatsAppViewModel::class.java]
    }
  androidx.compose.runtime.DisposableEffect(vmStore) {
    onDispose { vmStore.clear() }
  }
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  var selectedTab by rememberSaveable { mutableStateOf(HubWaTab.CHATS) }

  val totalUnread = remember(uiState.chats) { uiState.chats.sumOf { it.unread } }
  val storyGroups =
    remember(uiState.statuses, uiState.viewedStatusIds) {
      WhatsAppJsonParser.groupStatusesBySender(uiState.statuses, uiState.viewedStatusIds)
    }
  val unviewedStories = remember(storyGroups) { storyGroups.sumOf { it.unviewedCount } }

  LaunchedEffect(selectedTab) {
    if (selectedTab == HubWaTab.STORIES) {
      viewModel.refreshStatuses()
    }
  }

  BackHandler {
    if (uiState.activeChatJid != null && selectedTab == HubWaTab.CHATS) {
      viewModel.closeChat()
    } else {
      onBackToHub()
    }
  }

  Surface(
    modifier = Modifier.fillMaxSize().testTag("hub_whatsapp_screen"),
    color = MaterialTheme.colorScheme.background,
  ) {
    Box(
      modifier =
        Modifier.fillMaxSize()
          .windowInsetsPadding(WindowInsets.safeDrawing)
          .imePadding(),
      contentAlignment = Alignment.TopCenter,
    ) {
      Column(
        modifier = Modifier.widthIn(max = 720.dp).fillMaxSize(),
      ) {
        // Hub WhatsApp top bar
        Surface(
          color = MaterialTheme.colorScheme.surfaceContainerLow,
          tonalElevation = 2.dp,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            IconButton(
              onClick = {
                if (uiState.activeChatJid != null && selectedTab == HubWaTab.CHATS) {
                  viewModel.closeChat()
                } else {
                  onBackToHub()
                }
              },
              modifier = Modifier.testTag("hub_whatsapp_back"),
            ) {
              Icon(
                imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                contentDescription = stringResource(R.string.cd_hub_wa_back),
              )
            }
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text =
                  if (uiState.activeChatJid != null && selectedTab == HubWaTab.CHATS) {
                    uiState.activeChatTitle.ifBlank { stringResource(R.string.hub_wa_title) }
                  } else {
                    stringResource(R.string.hub_wa_title)
                  },
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              val statusSummary =
                when {
                  uiState.bridge.connectionState == "open" ->
                    "Live • ${uiState.chats.size} chats • Cache ${DeviceStats.formatBytes(uiState.offlineCacheBytes)}"
                  uiState.bridge.connectionState == "qr" ->
                    "Awaiting link • Offline search active"
                  uiState.offlineCacheBytes > 0L ->
                    "Offline Cache (${DeviceStats.formatBytes(uiState.offlineCacheBytes)})"
                  else -> stringResource(R.string.hub_wa_offline_badge)
                }
              Text(
                text = statusSummary,
                style = MaterialTheme.typography.labelSmall,
                color =
                  if (uiState.bridge.connectionState == "open") MaterialTheme.colorScheme.tertiary
                  else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
            if (uiState.bridge.connectionState != "open" && selectedTab != HubWaTab.PAIR) {
              TextButton(
                onClick = { selectedTab = HubWaTab.PAIR },
                modifier = Modifier.heightIn(min = 48.dp).testTag("hub_wa_quick_pair_btn"),
              ) {
                Icon(
                  imageVector = Icons.Outlined.QrCode2,
                  contentDescription = null,
                  modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(4.dp))
                Text(stringResource(R.string.hub_wa_open_pair), maxLines = 1)
              }
            }
            IconButton(
              onClick = {
                viewModel.refreshRuntimeInfo()
                viewModel.refreshAllData()
              },
              modifier = Modifier.testTag("hub_whatsapp_refresh"),
            ) {
              Icon(
                imageVector = Icons.Outlined.Refresh,
                contentDescription = stringResource(R.string.cd_hub_wa_refresh),
              )
            }
          }
        }

        Column(
          modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          if (uiState.activeChatJid == null || selectedTab != HubWaTab.CHATS) {
            SegmentedSubTabBar(
              options =
                HubWaTab.entries.map { tab ->
                  val lbl =
                    when {
                      tab == HubWaTab.CHATS && totalUnread > 0 -> "Chats ($totalUnread)"
                      tab == HubWaTab.STORIES && unviewedStories > 0 -> "Stories ($unviewedStories)"
                      else -> tab.label
                    }
                  SubTabOption(tab, lbl, tab.tag)
                },
              selected = selectedTab,
              onSelect = { selectedTab = it },
            )
          }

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

          when (selectedTab) {
            HubWaTab.CHATS -> {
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
            }

            HubWaTab.CONTACTS -> {
              LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth().testTag("hub_wa_contacts_list"),
                contentPadding = PaddingValues(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                item {
                  var q by remember { mutableStateOf("") }
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                  ) {
                    OutlinedTextField(
                      value = q,
                      onValueChange = {
                        q = it
                        viewModel.searchContacts(it)
                      },
                      label = { Text("Search contacts") },
                      singleLine = true,
                      modifier = Modifier.weight(1f).testTag("hub_wa_contact_search"),
                    )
                    OutlinedButton(
                      onClick = { viewModel.syncContacts() },
                      modifier = Modifier.heightIn(min = 48.dp).testTag("hub_wa_sync_contacts_btn"),
                    ) {
                      Icon(Icons.Outlined.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                      Spacer(Modifier.width(4.dp))
                      Text("Sync")
                    }
                  }
                }
                if (uiState.contacts.isEmpty()) {
                  item {
                    HubEmptyWaCard(Icons.Outlined.Group, "No synchronized contacts yet.")
                  }
                } else {
                  items(uiState.contacts, key = { it.jid }) { c ->
                    OutlinedCard(
                      shape = RoundedCornerShape(14.dp),
                      colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface),
                      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                      modifier =
                        Modifier.fillMaxWidth().clickable {
                          viewModel.openChat(c.jid, c.name)
                          selectedTab = HubWaTab.CHATS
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
                      }
                    }
                  }
                }
              }
            }

            HubWaTab.STORIES -> {
              LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth().testTag("hub_wa_stories_list"),
                contentPadding = PaddingValues(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
              ) {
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
                        placeholder = { Text("Share a status update…") },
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
                  item {
                    HubEmptyWaCard(Icons.AutoMirrored.Outlined.Chat, "No active statuses in the last 24 hours.")
                  }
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
            }

            HubWaTab.STATUS -> {
              LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth().testTag("hub_wa_status_list"),
                contentPadding = PaddingValues(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
              ) {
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
                  WhatsAppCacheManagementCard(
                    cacheBytes = uiState.offlineCacheBytes,
                    retentionDays = uiState.cacheRetentionDays,
                    onSelectRetentionDays = { viewModel.updateCacheRetentionDays(it) },
                    onClearCacheNow = { viewModel.clearMediaCacheNow() },
                  )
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
                  OutlinedButton(
                    onClick = onOpenSettingsBackup,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("hub_wa_open_settings_backup"),
                  ) {
                    Icon(Icons.Outlined.Settings, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Backup & Session Settings")
                  }
                }
              }
            }

            HubWaTab.PAIR -> {
              LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth().testTag("hub_wa_pair_list"),
                contentPadding = PaddingValues(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
              ) {
                item {
                  WaPairCard(uiState = uiState, viewModel = viewModel)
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
private fun HubEmptyWaCard(
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  text: String,
) {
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
