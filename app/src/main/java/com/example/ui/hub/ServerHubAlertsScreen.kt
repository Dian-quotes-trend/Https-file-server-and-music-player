package com.example.ui.hub

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Reply
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.ClearAll
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.lanfilebox.DeviceNotificationRecord
import com.example.lanfilebox.HostNotificationManager
import com.example.lanfilebox.HostUtilitiesManager
import com.example.lanfilebox.hub.ClipboardHistoryStore
import com.example.lanfilebox.hub.ClipboardSnippet
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.delay

/**
 * Native Server Hub screen for live phone notifications (filter, dismiss, inline RemoteInput quick reply)
 * plus host clipboard viewer/editor/history and quick host alert/TTS controls.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ServerHubAlertsScreen(
  onBackToHub: () -> Unit,
) {
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current
  val notifSnapshot by HostNotificationManager.state.collectAsStateWithLifecycle()
  val utilityState by HostUtilitiesManager.statusState.collectAsStateWithLifecycle()

  var selectedTab by remember { mutableIntStateOf(0) }
  var searchQuery by remember { mutableStateOf("") }
  var selectedPackage by remember { mutableStateOf<String?>(null) }
  var clearableOnly by remember { mutableStateOf(false) }
  var replyTargetKey by remember { mutableStateOf<String?>(null) }
  var replyActionIndex by remember { mutableIntStateOf(-1) }
  var replyDraft by remember { mutableStateOf("") }

  var clipboardDraft by remember { mutableStateOf(utilityState.clipboardText) }
  var clipboardHistory by remember { mutableStateOf(ClipboardHistoryStore.getHistory(context)) }
  var alertTitleDraft by remember { mutableStateOf("") }
  var alertMessageDraft by remember { mutableStateOf("") }
  var speakDraft by remember { mutableStateOf("") }
  var statusBanner by remember { mutableStateOf<String?>(null) }

  fun refreshAll() {
    HostNotificationManager.refreshSnapshot(context)
    HostUtilitiesManager.syncClipboardFromForeground(context)
    HostUtilitiesManager.refreshStatus(context)
    clipboardHistory = ClipboardHistoryStore.getHistory(context)
  }

  DisposableEffect(lifecycleOwner) {
    refreshAll()
    val observer = LifecycleEventObserver { _, event ->
      if (event == Lifecycle.Event.ON_RESUME) {
        refreshAll()
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
  }

  LaunchedEffect(utilityState.clipboardText) {
    val live = utilityState.clipboardText
    if (live.isNotBlank()) {
      clipboardHistory = ClipboardHistoryStore.record(context, live)
      if (clipboardDraft.isEmpty()) {
        clipboardDraft = live
      }
    }
  }

  LaunchedEffect(statusBanner) {
    if (statusBanner != null) {
      delay(3_000L)
      statusBanner = null
    }
  }

  BackHandler { onBackToHub() }

  val appFilters =
    remember(notifSnapshot.items) {
      notifSnapshot.items
        .filter { it.packageName.isNotBlank() }
        .groupBy { it.packageName }
        .map { (pkg, list) -> Triple(pkg, list.first().appLabel, list.size) }
        .sortedByDescending { it.third }
    }

  val filteredNotifications =
    remember(notifSnapshot.items, searchQuery, selectedPackage, clearableOnly) {
      val q = searchQuery.trim().lowercase(Locale.US)
      notifSnapshot.items.filter { rec ->
        if (clearableOnly && !rec.isClearable) return@filter false
        if (selectedPackage != null && rec.packageName != selectedPackage) return@filter false
        if (q.isNotEmpty()) {
          val hay = "${rec.appLabel} ${rec.title} ${rec.text} ${rec.bigText} ${rec.subText}".lowercase(Locale.US)
          if (!hay.contains(q)) return@filter false
        }
        true
      }
    }

  Surface(
    modifier = Modifier.fillMaxSize().testTag("hub_alerts_screen"),
    color = MaterialTheme.colorScheme.background,
  ) {
    Box(
      modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
      contentAlignment = Alignment.TopCenter,
    ) {
      Column(modifier = Modifier.widthIn(max = 600.dp).fillMaxSize()) {
        // Top Bar
        Surface(
          color = MaterialTheme.colorScheme.surfaceContainerLow,
          tonalElevation = 2.dp,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.fillMaxWidth()) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              IconButton(
                onClick = onBackToHub,
                modifier = Modifier.testTag("hub_alerts_back"),
              ) {
                Icon(
                  imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                  contentDescription = stringResource(R.string.action_close),
                )
              }
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = stringResource(R.string.fsi_hub_alerts),
                  style = MaterialTheme.typography.titleMedium,
                  fontWeight = FontWeight.Bold,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                Text(
                  text = "${notifSnapshot.items.size} notifications • ${clipboardHistory.size} saved clips",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  maxLines = 1,
                )
              }
              if (selectedTab == 0 && notifSnapshot.items.any { it.isClearable }) {
                IconButton(
                  onClick = {
                    val (code, _) = HostNotificationManager.clearDismissible(context)
                    statusBanner = if (code == 200) "Cleared dismissible notifications." else "Could not clear notifications."
                  },
                  modifier = Modifier.testTag("hub_alerts_clear_all"),
                ) {
                  Icon(
                    imageVector = Icons.Outlined.ClearAll,
                    contentDescription = stringResource(R.string.alerts_clear_all),
                  )
                }
              }
              IconButton(
                onClick = { refreshAll() },
                modifier = Modifier.testTag("hub_alerts_refresh"),
              ) {
                Icon(
                  imageVector = Icons.Outlined.Refresh,
                  contentDescription = "Refresh",
                )
              }
            }

            SecondaryTabRow(selectedTabIndex = selectedTab) {
              Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                modifier = Modifier.heightIn(min = 48.dp).testTag("hub_alerts_tab_notifications"),
                text = {
                  Text(
                    "${stringResource(R.string.alerts_tab_notifications)} (${notifSnapshot.items.size})",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                },
              )
              Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                modifier = Modifier.heightIn(min = 48.dp).testTag("hub_alerts_tab_clipboard"),
                text = {
                  Text(
                    stringResource(R.string.alerts_tab_clipboard),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                },
              )
            }
          }
        }

        AnimatedVisibility(visible = !statusBanner.isNullOrBlank()) {
          Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.primaryContainer,
          ) {
            Text(
              text = statusBanner.orEmpty(),
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onPrimaryContainer,
              modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            )
          }
        }

        if (selectedTab == 0) {
          NotificationsTabContent(
            accessGranted = notifSnapshot.accessGranted,
            items = filteredNotifications,
            appFilters = appFilters,
            selectedPackage = selectedPackage,
            onSelectPackage = { selectedPackage = it },
            clearableOnly = clearableOnly,
            onToggleClearableOnly = { clearableOnly = !clearableOnly },
            searchQuery = searchQuery,
            onSearchChange = { searchQuery = it },
            replyTargetKey = replyTargetKey,
            replyActionIndex = replyActionIndex,
            replyDraft = replyDraft,
            onReplyDraftChange = { replyDraft = it },
            onOpenReply = { key, idx ->
              replyTargetKey = key
              replyActionIndex = idx
              replyDraft = ""
            },
            onCancelReply = {
              replyTargetKey = null
              replyActionIndex = -1
              replyDraft = ""
            },
            onSendReply = { key, idx, text ->
              val (code, _) = HostNotificationManager.triggerAction(context, key, idx, text)
              if (code == 200) {
                statusBanner = "Reply sent."
                replyTargetKey = null
                replyActionIndex = -1
                replyDraft = ""
              } else {
                statusBanner = "Failed to send reply."
              }
            },
            onTriggerAction = { key, idx, label ->
              val (code, _) = HostNotificationManager.triggerAction(context, key, idx, null)
              statusBanner = if (code == 200) "Ran \"$label\"." else "Action unavailable."
            },
            onDismiss = { key ->
              val (code, _) = HostNotificationManager.dismissByKey(context, key)
              statusBanner = if (code == 200) "Dismissed." else "Could not dismiss notification."
            },
            onOpenAccessSettings = {
              runCatching {
                context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
              }.onFailure {
                runCatching { context.startActivity(Intent(Settings.ACTION_SETTINGS)) }
              }
            },
          )
        } else {
          ClipboardAndAlertsTabContent(
            liveClipboard = utilityState.clipboardText,
            clipboardNote = utilityState.clipboardNote,
            clipboardDraft = clipboardDraft,
            onClipboardDraftChange = { clipboardDraft = it },
            history = clipboardHistory,
            onRefreshClipboard = {
              HostUtilitiesManager.syncClipboardFromForeground(context)
              HostUtilitiesManager.getClipboardJson(context)
              val latest = HostUtilitiesManager.statusState.value.clipboardText
              clipboardDraft = latest
              if (latest.isNotBlank()) {
                clipboardHistory = ClipboardHistoryStore.record(context, latest)
              }
              statusBanner = "Clipboard refreshed."
            },
            onPushClipboard = { text ->
              HostUtilitiesManager.setClipboard(context, text)
              if (text.isNotBlank()) {
                clipboardHistory = ClipboardHistoryStore.record(context, text)
              }
              statusBanner = "Updated host clipboard."
            },
            onCopyText = { text ->
              val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
              cm.setPrimaryClip(ClipData.newPlainText("LAN FileBox", text))
              clipboardHistory = ClipboardHistoryStore.record(context, text)
              statusBanner = "Copied to clipboard."
            },
            onRemoveSnippet = { text ->
              clipboardHistory = ClipboardHistoryStore.remove(context, text)
            },
            onClearHistory = {
              ClipboardHistoryStore.clear(context)
              clipboardHistory = emptyList()
              statusBanner = "Clipboard history cleared."
            },
            alertTitleDraft = alertTitleDraft,
            onAlertTitleChange = { alertTitleDraft = it },
            alertMessageDraft = alertMessageDraft,
            onAlertMessageChange = { alertMessageDraft = it },
            onSendAlert = {
              val (code, _) = HostUtilitiesManager.sendHostAlert(context, alertTitleDraft, alertMessageDraft)
              statusBanner = if (code == 200) "Host alert posted." else "Enter an alert message."
              if (code == 200) {
                alertMessageDraft = ""
              }
            },
            speakDraft = speakDraft,
            onSpeakDraftChange = { speakDraft = it },
            ttsSpeaking = utilityState.ttsSpeaking,
            onSpeak = {
              val (code, _) = HostUtilitiesManager.speakText(context, speakDraft)
              statusBanner = if (code == 200) "Speaking on device…" else "Enter text to speak."
            },
            onStopSpeak = {
              HostUtilitiesManager.speakText(context, "", stopOnly = true)
              statusBanner = "Speech stopped."
            },
          )
        }
      }
    }
  }
}

@Composable
private fun NotificationsTabContent(
  accessGranted: Boolean,
  items: List<DeviceNotificationRecord>,
  appFilters: List<Triple<String, String, Int>>,
  selectedPackage: String?,
  onSelectPackage: (String?) -> Unit,
  clearableOnly: Boolean,
  onToggleClearableOnly: () -> Unit,
  searchQuery: String,
  onSearchChange: (String) -> Unit,
  replyTargetKey: String?,
  replyActionIndex: Int,
  replyDraft: String,
  onReplyDraftChange: (String) -> Unit,
  onOpenReply: (String, Int) -> Unit,
  onCancelReply: () -> Unit,
  onSendReply: (String, Int, String) -> Unit,
  onTriggerAction: (String, Int, String) -> Unit,
  onDismiss: (String) -> Unit,
  onOpenAccessSettings: () -> Unit,
) {
  LazyColumn(
    modifier = Modifier.fillMaxSize().testTag("hub_alerts_notifications_list"),
    contentPadding = PaddingValues(12.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    if (!accessGranted) {
      item {
        Surface(
          shape = RoundedCornerShape(16.dp),
          color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f),
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f)),
          modifier = Modifier.fillMaxWidth().testTag("hub_alerts_access_banner"),
        ) {
          Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              Icon(Icons.Outlined.NotificationsOff, contentDescription = null, tint = MaterialTheme.colorScheme.error)
              Text(
                text = stringResource(R.string.alerts_access_needed),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
              )
            }
            Button(
              onClick = onOpenAccessSettings,
              modifier = Modifier.heightIn(min = 48.dp).testTag("hub_alerts_grant_access_button"),
            ) {
              Text(stringResource(R.string.alerts_grant_access))
            }
          }
        }
      }
    }

    item {
      OutlinedTextField(
        value = searchQuery,
        onValueChange = onSearchChange,
        placeholder = { Text(stringResource(R.string.alerts_search_placeholder)) },
        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
        trailingIcon =
          if (searchQuery.isNotEmpty()) {
            {
              IconButton(onClick = { onSearchChange("") }) {
                Icon(Icons.Outlined.Close, contentDescription = "Clear filter", modifier = Modifier.size(18.dp))
              }
            }
          } else null,
        singleLine = true,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth().testTag("hub_alerts_search_input"),
      )
    }

    item {
      Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        FilterChip(
          selected = clearableOnly,
          onClick = onToggleClearableOnly,
          label = { Text("Clearable") },
          modifier = Modifier.heightIn(min = 48.dp),
        )
        FilterChip(
          selected = selectedPackage == null,
          onClick = { onSelectPackage(null) },
          label = { Text("All Apps") },
          modifier = Modifier.heightIn(min = 48.dp),
        )
        appFilters.forEach { (pkg, label, count) ->
          FilterChip(
            selected = selectedPackage == pkg,
            onClick = { onSelectPackage(if (selectedPackage == pkg) null else pkg) },
            label = { Text("$label ($count)", maxLines = 1) },
            modifier = Modifier.heightIn(min = 48.dp),
          )
        }
      }
    }

    if (items.isEmpty()) {
      item {
        Column(
          modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp, horizontal = 24.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Icon(
            imageVector = Icons.Outlined.NotificationsNone,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(48.dp),
          )
          Text(
            text = stringResource(R.string.alerts_empty_notifications),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    } else {
      items(items, key = { it.key }) { rec ->
        NotificationRecordCard(
          record = rec,
          isReplying = replyTargetKey == rec.key,
          replyActionIndex = replyActionIndex,
          replyDraft = replyDraft,
          onReplyDraftChange = onReplyDraftChange,
          onOpenReply = { idx -> onOpenReply(rec.key, idx) },
          onCancelReply = onCancelReply,
          onSendReply = { idx, text -> onSendReply(rec.key, idx, text) },
          onTriggerAction = { idx, label -> onTriggerAction(rec.key, idx, label) },
          onDismiss = { onDismiss(rec.key) },
        )
      }
    }
  }
}

@Composable
private fun NotificationRecordCard(
  record: DeviceNotificationRecord,
  isReplying: Boolean,
  replyActionIndex: Int,
  replyDraft: String,
  onReplyDraftChange: (String) -> Unit,
  onOpenReply: (Int) -> Unit,
  onCancelReply: () -> Unit,
  onSendReply: (Int, String) -> Unit,
  onTriggerAction: (Int, String) -> Unit,
  onDismiss: () -> Unit,
) {
  Surface(
    shape = RoundedCornerShape(16.dp),
    color = MaterialTheme.colorScheme.surfaceContainer,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
    modifier = Modifier.fillMaxWidth().testTag("hub_alert_card"),
  ) {
    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text(
          text = "${record.appLabel} • ${record.timeLabel}",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.primary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f),
        )
        if (record.isClearable) {
          IconButton(onClick = onDismiss) {
            Icon(
              imageVector = Icons.Outlined.Close,
              contentDescription = "Dismiss notification",
              modifier = Modifier.size(18.dp),
            )
          }
        } else {
          Surface(
            shape = RoundedCornerShape(6.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHighest,
          ) {
            Text(
              text = "Ongoing",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            )
          }
        }
      }
      if (record.title.isNotBlank()) {
        Text(
          text = record.title,
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.Bold,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
      }
      val body = record.bigText.ifBlank { record.text }
      if (body.isNotBlank()) {
        Text(
          text = body,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 6,
          overflow = TextOverflow.Ellipsis,
        )
      }
      if (record.actions.isNotEmpty()) {
        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          record.actions.forEach { act ->
            OutlinedButton(
              onClick = {
                if (act.supportsReply) onOpenReply(act.index)
                else onTriggerAction(act.index, act.title)
              },
              modifier = Modifier.heightIn(min = 48.dp),
            ) {
              if (act.supportsReply) {
                Icon(Icons.AutoMirrored.Outlined.Reply, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
              }
              Text(act.title, maxLines = 1)
            }
          }
        }
      }
      AnimatedVisibility(visible = isReplying) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          OutlinedTextField(
            value = replyDraft,
            onValueChange = onReplyDraftChange,
            placeholder = { Text(stringResource(R.string.wa_notif_reply_hint)) },
            singleLine = true,
            modifier = Modifier.weight(1f),
          )
          IconButton(
            onClick = { if (replyDraft.isNotBlank()) onSendReply(replyActionIndex, replyDraft) },
          ) {
            Icon(Icons.AutoMirrored.Outlined.Send, contentDescription = "Send reply", tint = MaterialTheme.colorScheme.primary)
          }
          IconButton(onClick = onCancelReply) {
            Icon(Icons.Outlined.Close, contentDescription = "Cancel reply")
          }
        }
      }
    }
  }
}

@Composable
private fun ClipboardAndAlertsTabContent(
  liveClipboard: String,
  clipboardNote: String,
  clipboardDraft: String,
  onClipboardDraftChange: (String) -> Unit,
  history: List<ClipboardSnippet>,
  onRefreshClipboard: () -> Unit,
  onPushClipboard: (String) -> Unit,
  onCopyText: (String) -> Unit,
  onRemoveSnippet: (String) -> Unit,
  onClearHistory: () -> Unit,
  alertTitleDraft: String,
  onAlertTitleChange: (String) -> Unit,
  alertMessageDraft: String,
  onAlertMessageChange: (String) -> Unit,
  onSendAlert: () -> Unit,
  speakDraft: String,
  onSpeakDraftChange: (String) -> Unit,
  ttsSpeaking: Boolean,
  onSpeak: () -> Unit,
  onStopSpeak: () -> Unit,
) {
  val fmt = remember { SimpleDateFormat("MMM d • HH:mm", Locale.US) }

  LazyColumn(
    modifier = Modifier.fillMaxSize().testTag("hub_alerts_clipboard_list"),
    contentPadding = PaddingValues(12.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    // Live Clipboard Editor
    item {
      Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text(
              text = "LIVE CLIPBOARD",
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.primary,
            )
            TextButton(onClick = onRefreshClipboard, modifier = Modifier.heightIn(min = 48.dp)) {
              Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(4.dp))
              Text("Refresh")
            }
          }
          if (clipboardNote.isNotBlank()) {
            Text(clipboardNote, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
          }
          OutlinedTextField(
            value = clipboardDraft,
            onValueChange = onClipboardDraftChange,
            placeholder = { Text(stringResource(R.string.alerts_clipboard_empty)) },
            minLines = 2,
            maxLines = 5,
            modifier = Modifier.fillMaxWidth().testTag("hub_alerts_clipboard_input"),
          )
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
              onClick = { onPushClipboard(clipboardDraft) },
              modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("hub_alerts_push_clipboard"),
            ) {
              Icon(Icons.Outlined.ContentPaste, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Set Clipboard")
            }
            OutlinedButton(
              onClick = { onCopyText(liveClipboard.ifBlank { clipboardDraft }) },
              modifier = Modifier.heightIn(min = 48.dp),
            ) {
              Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(4.dp))
              Text("Copy")
            }
          }
        }
      }
    }

    // Host Alert & Speak Shortcuts
    item {
      Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text(
            text = "HOST ALERT & SPEECH",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
          )
          OutlinedTextField(
            value = alertTitleDraft,
            onValueChange = onAlertTitleChange,
            placeholder = { Text("Alert title (optional)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
          OutlinedTextField(
            value = alertMessageDraft,
            onValueChange = onAlertMessageChange,
            placeholder = { Text("Message to display as notification…") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
          OutlinedButton(
            onClick = onSendAlert,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
          ) {
            Icon(Icons.Outlined.NotificationsActive, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Post Host Alert")
          }
          HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
          OutlinedTextField(
            value = speakDraft,
            onValueChange = onSpeakDraftChange,
            placeholder = { Text("Text to speak aloud on phone…") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
              onClick = onSpeak,
              modifier = Modifier.weight(1f).heightIn(min = 48.dp),
            ) {
              Icon(Icons.AutoMirrored.Outlined.VolumeUp, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Speak Aloud")
            }
            if (ttsSpeaking) {
              OutlinedButton(onClick = onStopSpeak, modifier = Modifier.heightIn(min = 48.dp)) {
                Icon(Icons.Outlined.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Stop")
              }
            }
          }
        }
      }
    }

    // Recent Snippets History
    item {
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text(
          text = "CLIPBOARD HISTORY (${history.size})",
          style = MaterialTheme.typography.labelSmall,
          fontWeight = FontWeight.Bold,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (history.isNotEmpty()) {
          TextButton(onClick = onClearHistory, modifier = Modifier.heightIn(min = 48.dp)) {
            Text("Clear")
          }
        }
      }
    }

    if (history.isEmpty()) {
      item {
        Text(
          text = "Saved clipboard snippets will appear here.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.padding(horizontal = 8.dp, vertical = 12.dp),
        )
      }
    } else {
      items(history, key = { "${it.savedAtMs}_${it.text.hashCode()}" }) { snippet ->
        Surface(
          shape = RoundedCornerShape(14.dp),
          color = MaterialTheme.colorScheme.surfaceContainerLow,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = snippet.text,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
              )
              if (snippet.savedAtMs > 0L) {
                Text(
                  text = fmt.format(Date(snippet.savedAtMs)),
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
            IconButton(onClick = { onCopyText(snippet.text) }) {
              Icon(Icons.Outlined.ContentCopy, contentDescription = "Copy snippet", modifier = Modifier.size(18.dp))
            }
            IconButton(onClick = { onRemoveSnippet(snippet.text) }) {
              Icon(Icons.Outlined.DeleteOutline, contentDescription = "Remove snippet", modifier = Modifier.size(18.dp))
            }
          }
        }
      }
    }
    item { Spacer(modifier = Modifier.height(16.dp)) }
  }
}
