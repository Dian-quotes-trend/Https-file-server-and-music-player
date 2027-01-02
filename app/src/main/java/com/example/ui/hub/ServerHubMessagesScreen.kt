package com.example.ui.hub

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Contacts
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.MarkChatUnread
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.lanfilebox.HostPhoneManager
import com.example.lanfilebox.HostSmsManager
import com.example.lanfilebox.SimSlotInfo
import com.example.lanfilebox.SmsMessageItem
import com.example.ui.mouseDragToScrollLazy
import com.example.ui.theme.EmeraldOnline
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

private data class MessageConversationSummary(
  val key: String,
  val address: String,
  val displayName: String,
  val latestSnippet: String,
  val latestTimeLabel: String,
  val latestDateMs: Long,
  val hasUnread: Boolean,
  val messages: List<SmsMessageItem>,
)

private data class MessageContactOption(
  val name: String,
  val number: String,
  val label: String = "",
)

@Composable
fun ServerHubMessagesScreen(
  onBackToHub: () -> Unit,
  onOpenAlerts: (() -> Unit)? = null,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()

  var hasReadSms by remember { mutableStateOf(HostSmsManager.hasReadSmsPermission(context)) }
  var hasSendSms by remember { mutableStateOf(HostSmsManager.hasSendSmsPermission(context)) }
  var hasContacts by remember {
    mutableStateOf(
      ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) ==
        PackageManager.PERMISSION_GRANTED,
    )
  }

  var searchQuery by remember { mutableStateOf("") }
  var showSearchBar by remember { mutableStateOf(false) }
  var loading by remember { mutableStateOf(false) }
  var statusBanner by remember { mutableStateOf<String?>(null) }
  var allMessages by remember { mutableStateOf<List<SmsMessageItem>>(emptyList()) }
  var simCards by remember { mutableStateOf<List<SimSlotInfo>>(emptyList()) }
  var selectedSimId by remember { mutableStateOf<Int?>(null) }

  var activeConversationKey by remember { mutableStateOf<String?>(null) }
  var activeRecipientAddress by remember { mutableStateOf("") }
  var activeRecipientTitle by remember { mutableStateOf("") }
  var replyDraft by remember { mutableStateOf("") }
  var sending by remember { mutableStateOf(false) }

  var showComposeDialog by remember { mutableStateOf(false) }
  var composeRecipient by remember { mutableStateOf("") }
  var composeBody by remember { mutableStateOf("") }
  var showContactPicker by remember { mutableStateOf(false) }
  var contactQuery by remember { mutableStateOf("") }
  var savedContacts by remember { mutableStateOf<List<MessageContactOption>>(emptyList()) }
  val copiedLabel = stringResource(R.string.messages_copied_toast)

  fun parseSubscriptionId(slot: SimSlotInfo): Int? {
    return slot.id.removePrefix("sub_").toIntOrNull()
  }

  fun quickCall(rawNumber: String) {
    val clean = HostPhoneManager.sanitizeDialInput(rawNumber)
    if (clean.isEmpty()) {
      statusBanner = "No phone number available to call."
      return
    }
    if (HostPhoneManager.hasCallPermission(context)) {
      val (code, rawResp) = HostPhoneManager.placeCall(context, clean)
      if (code !in 200..299) {
        val err = runCatching { JSONObject(rawResp).optString("error") }.getOrNull()
        statusBanner = err?.takeIf { it.isNotBlank() } ?: "Could not place call to $clean"
      } else {
        statusBanner = "Calling $clean…"
      }
    } else {
      runCatching {
        val dialIntent = Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", clean, null)).apply {
          addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(dialIntent)
      }.onFailure {
        statusBanner = "Phone dialer is unavailable on this device."
      }
    }
  }

  fun copyBubbleText(text: String) {
    if (text.isBlank()) return
    runCatching {
      val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
      cm?.setPrimaryClip(ClipData.newPlainText("Message", text))
      statusBanner = copiedLabel
    }
  }

  fun loadContacts(query: String = "") {
    scope.launch {
      val list = withContext(Dispatchers.IO) {
        val merged = LinkedHashMap<String, MessageContactOption>()
        runCatching {
          HostPhoneManager.refreshStatus(context).contacts.forEach { c ->
            val key = normalizeAddress(c.phoneNumber).ifBlank { c.phoneNumber }
            if (key.isNotBlank()) {
              merged[key] = MessageContactOption(name = c.name, number = c.phoneNumber, label = "Hub")
            }
          }
        }
        if (HostPhoneManager.hasContactsPermission(context)) {
          val raw = runCatching {
            HostPhoneManager.searchHostContactsJson(context, query = query, offset = 0, limit = 60)
          }.getOrNull()
          val arr = raw?.let { runCatching { JSONObject(it).optJSONArray("items") }.getOrNull() }
          if (arr != null) {
            for (i in 0 until arr.length()) {
              val obj = arr.optJSONObject(i) ?: continue
              val num = obj.optString("number").trim()
              val name = obj.optString("name").trim().ifBlank { num }
              val lbl = obj.optString("label").trim()
              val key = normalizeAddress(num).ifBlank { num }
              if (key.isNotBlank() && !merged.containsKey(key)) {
                merged[key] = MessageContactOption(name = name, number = num, label = lbl)
              }
            }
          }
        }
        val q = query.trim().lowercase(Locale.US)
        merged.values
          .filter { q.isEmpty() || it.name.lowercase(Locale.US).contains(q) || it.number.lowercase(Locale.US).contains(q) }
          .sortedBy { it.name.lowercase(Locale.US) }
      }
      savedContacts = list
    }
  }

  fun refreshMessages() {
    hasReadSms = HostSmsManager.hasReadSmsPermission(context)
    hasSendSms = HostSmsManager.hasSendSmsPermission(context)
    hasContacts =
      ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) ==
        PackageManager.PERMISSION_GRANTED
    loading = true
    scope.launch {
      val (msgs, sims, err) =
        withContext(Dispatchers.IO) {
          val (_, rawJson) = HostSmsManager.getSmsInboxJson(context, query = "", offset = 0, limit = 100)
          val parsed = parseSmsItems(rawJson)
          val simList = runCatching { HostPhoneManager.refreshStatus(context).simSlots }.getOrDefault(emptyList())
          Triple(parsed.first, simList, parsed.second)
        }
      allMessages = msgs
      simCards = sims
      if (selectedSimId == null && sims.isNotEmpty()) {
        selectedSimId = parseSubscriptionId(sims.first())
      }
      if (!err.isNullOrBlank() && hasReadSms) {
        statusBanner = err
      }
      loading = false
    }
  }

  val permissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
      refreshMessages()
      if (showContactPicker) loadContacts(contactQuery)
    }

  LaunchedEffect(Unit) {
    refreshMessages()
  }

  val conversations =
    remember(allMessages, searchQuery) {
      buildConversations(allMessages, searchQuery)
    }

  val activeThreadMessages =
    remember(allMessages, activeConversationKey, activeRecipientAddress) {
      val targetKey = activeConversationKey ?: return@remember emptyList()
      allMessages
        .filter { msg ->
          val key = normalizeThreadKey(msg)
          key == targetKey ||
            (activeRecipientAddress.isNotBlank() &&
              normalizeAddress(msg.address) == normalizeAddress(activeRecipientAddress))
        }
        .sortedBy { it.dateMs }
    }

  BackHandler {
    when {
      showContactPicker -> showContactPicker = false
      showComposeDialog -> showComposeDialog = false
      activeConversationKey != null -> {
        activeConversationKey = null
        activeRecipientAddress = ""
        activeRecipientTitle = ""
      }
      showSearchBar -> {
        showSearchBar = false
        searchQuery = ""
      }
      else -> onBackToHub()
    }
  }

  fun dispatchSend(targetNumber: String, text: String, onDone: () -> Unit) {
    val cleanNumber = targetNumber.trim()
    val cleanBody = text.trim()
    if (cleanNumber.length < 2 || cleanBody.isEmpty()) {
      statusBanner = "Enter a valid number and message."
      return
    }
    if (!HostSmsManager.hasSendSmsPermission(context)) {
      permissionLauncher.launch(
        arrayOf(
          Manifest.permission.READ_SMS,
          Manifest.permission.SEND_SMS,
          Manifest.permission.READ_CONTACTS,
        ),
      )
      return
    }
    sending = true
    scope.launch {
      val (code, rawResp) =
        withContext(Dispatchers.IO) {
          HostSmsManager.sendSms(
            context = context,
            rawNumber = cleanNumber,
            messageBody = cleanBody,
            simId = selectedSimId,
          )
        }
      sending = false
      val respObj = runCatching { JSONObject(rawResp) }.getOrNull()
      if (code in 200..299 && respObj?.optBoolean("ok", true) == true) {
        val nowMs = System.currentTimeMillis()
        val timeLabel = SimpleDateFormat("MMM dd, HH:mm", Locale.US).format(Date(nowMs))
        val optimistic =
          SmsMessageItem(
            id = nowMs,
            threadId = 0L,
            address = cleanNumber,
            senderName = activeRecipientTitle.takeIf { it != cleanNumber }.orEmpty(),
            body = cleanBody,
            dateMs = nowMs,
            timeLabel = timeLabel,
            type = "sent",
            read = true,
            subId = selectedSimId ?: -1,
          )
        allMessages = listOf(optimistic) + allMessages
        statusBanner = "Message sent to $cleanNumber"
        onDone()
      } else {
        statusBanner = respObj?.optString("error").orEmpty().ifBlank { "Failed to send SMS." }
      }
    }
  }

  Surface(
    modifier = Modifier.fillMaxSize().testTag("hub_messages_screen"),
    color = MaterialTheme.colorScheme.background,
  ) {
    Scaffold(
      modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
      containerColor = MaterialTheme.colorScheme.background,
      floatingActionButton = {
        if (activeConversationKey == null) {
          FloatingActionButton(
            onClick = { showComposeDialog = true },
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier.size(56.dp).testTag("messages_compose_fab"),
          ) {
            Icon(
              imageVector = Icons.Outlined.Edit,
              contentDescription = stringResource(R.string.messages_compose_action),
            )
          }
        }
      },
    ) { innerPadding ->
      BoxWithConstraints(
        modifier = Modifier.fillMaxSize().padding(innerPadding),
        contentAlignment = Alignment.TopCenter,
      ) {
        val isWideScreen = maxWidth >= 720.dp
        val maxContentWidth = if (isWideScreen) 1120.dp else 720.dp

        Column(
          modifier =
            Modifier
              .fillMaxSize()
              .widthIn(max = maxContentWidth)
              .padding(horizontal = 16.dp, vertical = 10.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          // Top Header
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            IconButton(
              onClick = {
                if (!isWideScreen && activeConversationKey != null) {
                  activeConversationKey = null
                  activeRecipientAddress = ""
                  activeRecipientTitle = ""
                } else {
                  onBackToHub()
                }
              },
              modifier = Modifier.testTag("messages_back_btn"),
            ) {
              Icon(
                imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                contentDescription = stringResource(R.string.cd_hub_back_to_hub),
              )
            }
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text =
                  if (!isWideScreen && activeConversationKey != null) {
                    activeRecipientTitle.ifBlank { activeRecipientAddress.ifBlank { stringResource(R.string.messages_title) } }
                  } else {
                    stringResource(R.string.messages_title)
                  },
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              if (!isWideScreen && activeConversationKey != null && activeRecipientAddress.isNotBlank() && activeRecipientTitle != activeRecipientAddress) {
                Text(
                  text = activeRecipientAddress,
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              } else if (isWideScreen || activeConversationKey == null) {
                Text(
                  text = "${conversations.size} conversation${if (conversations.size == 1) "" else "s"}",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
            if (activeConversationKey != null && activeRecipientAddress.isNotBlank() && !isWideScreen) {
              IconButton(
                onClick = { quickCall(activeRecipientAddress) },
                modifier = Modifier.testTag("messages_call_btn"),
              ) {
                Icon(
                  imageVector = Icons.Outlined.Call,
                  contentDescription = stringResource(R.string.messages_call_action),
                  tint = MaterialTheme.colorScheme.primary,
                )
              }
            }
            if (isWideScreen || activeConversationKey == null) {
              IconButton(
                onClick = { showSearchBar = !showSearchBar },
                modifier = Modifier.testTag("messages_search_toggle_btn"),
              ) {
                Icon(
                  imageVector = if (showSearchBar) Icons.Outlined.Close else Icons.Outlined.Search,
                  contentDescription = "Search messages",
                )
              }
              IconButton(
                onClick = {
                  contactQuery = ""
                  loadContacts("")
                  showContactPicker = true
                },
                modifier = Modifier.testTag("messages_contacts_btn"),
              ) {
                Icon(
                  imageVector = Icons.Outlined.Contacts,
                  contentDescription = stringResource(R.string.messages_pick_contact),
                )
              }
              if (onOpenAlerts != null) {
                IconButton(
                  onClick = onOpenAlerts,
                  modifier = Modifier.testTag("messages_alerts_btn"),
                ) {
                  Icon(
                    imageVector = Icons.Outlined.NotificationsActive,
                    contentDescription = stringResource(R.string.messages_open_alerts),
                  )
                }
              }
            }
            IconButton(
              onClick = { refreshMessages() },
              modifier = Modifier.testTag("messages_refresh_btn"),
            ) {
              Icon(
                imageVector = Icons.Outlined.Refresh,
                contentDescription = "Refresh messages",
              )
            }
          }

          if (loading || sending) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth().height(3.dp))
          }

          statusBanner?.let { msg ->
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = MaterialTheme.colorScheme.secondaryContainer,
              modifier = Modifier.fillMaxWidth(),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Text(
                  text = msg,
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSecondaryContainer,
                  modifier = Modifier.weight(1f),
                )
                TextButton(
                  onClick = { statusBanner = null },
                  modifier = Modifier.heightIn(min = 48.dp),
                ) {
                  Text("OK")
                }
              }
            }
          }

          if (!hasReadSms || !hasSendSms) {
            Surface(
              shape = RoundedCornerShape(16.dp),
              color = MaterialTheme.colorScheme.surfaceContainerHigh,
              border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
              modifier = Modifier.fillMaxWidth().testTag("messages_permission_card"),
            ) {
              Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Text(
                  text = stringResource(R.string.messages_permission_title),
                  style = MaterialTheme.typography.titleSmall,
                  fontWeight = FontWeight.Bold,
                )
                Text(
                  text = stringResource(R.string.messages_permission_desc),
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                  Button(
                    onClick = {
                      permissionLauncher.launch(
                        arrayOf(
                          Manifest.permission.READ_SMS,
                          Manifest.permission.SEND_SMS,
                          Manifest.permission.READ_CONTACTS,
                        ),
                      )
                    },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("messages_grant_permission_btn"),
                  ) {
                    Text(stringResource(R.string.messages_grant_permission))
                  }
                  if (onOpenAlerts != null) {
                    OutlinedButton(
                      onClick = onOpenAlerts,
                      modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                      Text(stringResource(R.string.messages_open_alerts))
                    }
                  }
                }
              }
            }
          }

          @Composable
          fun ConversationsListPane(paneModifier: Modifier) {
            Column(modifier = paneModifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
              if (showSearchBar) {
                OutlinedTextField(
                  value = searchQuery,
                  onValueChange = { searchQuery = it },
                  placeholder = { Text(stringResource(R.string.messages_search_hint)) },
                  leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                  trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                      IconButton(onClick = { searchQuery = "" }) {
                        Icon(Icons.Outlined.Close, contentDescription = "Clear search")
                      }
                    }
                  },
                  singleLine = true,
                  shape = RoundedCornerShape(16.dp),
                  modifier = Modifier.fillMaxWidth().testTag("messages_search_input"),
                )
              }

              if (conversations.isEmpty() && !loading) {
                Box(
                  modifier = Modifier.weight(1f).fillMaxWidth(),
                  contentAlignment = Alignment.Center,
                ) {
                  Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                  ) {
                    Icon(
                      imageVector = Icons.Outlined.MarkChatUnread,
                      contentDescription = null,
                      tint = MaterialTheme.colorScheme.primary,
                      modifier = Modifier.size(44.dp),
                    )
                    Text(
                      text = stringResource(R.string.messages_empty),
                      style = MaterialTheme.typography.bodyMedium,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Button(
                      onClick = { showComposeDialog = true },
                      modifier = Modifier.heightIn(min = 48.dp).testTag("messages_empty_compose_btn"),
                    ) {
                      Text(stringResource(R.string.messages_compose_action))
                    }
                  }
                }
              } else {
                val listState = rememberLazyListState()
                LazyColumn(
                  state = listState,
                  modifier = Modifier.weight(1f).fillMaxWidth().mouseDragToScrollLazy(listState),
                  contentPadding = PaddingValues(bottom = 84.dp),
                  verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  items(conversations, key = { it.key }) { conv ->
                    ConversationRow(
                      conv = conv,
                      selected = isWideScreen && activeConversationKey == conv.key,
                      onClick = {
                        activeConversationKey = conv.key
                        activeRecipientAddress = conv.address
                        activeRecipientTitle = conv.displayName
                      },
                    )
                  }
                }
              }
            }
          }

          @Composable
          fun ActiveThreadPane(paneModifier: Modifier) {
            if (activeConversationKey == null) {
              Box(
                modifier = paneModifier,
                contentAlignment = Alignment.Center,
              ) {
                Column(
                  horizontalAlignment = Alignment.CenterHorizontally,
                  verticalArrangement = Arrangement.spacedBy(10.dp),
                  modifier = Modifier.padding(24.dp),
                ) {
                  Icon(
                    imageVector = Icons.Outlined.MarkChatUnread,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(48.dp),
                  )
                  Text(
                    text = stringResource(R.string.messages_select_conversation),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }
              return
            }

            Column(modifier = paneModifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
              if (isWideScreen) {
                Surface(
                  shape = RoundedCornerShape(14.dp),
                  color = MaterialTheme.colorScheme.surfaceContainerLow,
                  border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                  modifier = Modifier.fillMaxWidth(),
                ) {
                  Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                  ) {
                    Column(modifier = Modifier.weight(1f)) {
                      Text(
                        text = activeRecipientTitle.ifBlank { activeRecipientAddress },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                      )
                      if (activeRecipientAddress.isNotBlank() && activeRecipientTitle != activeRecipientAddress) {
                        Text(
                          text = activeRecipientAddress,
                          style = MaterialTheme.typography.labelSmall,
                          color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                      }
                    }
                    if (activeRecipientAddress.isNotBlank()) {
                      IconButton(
                        onClick = { quickCall(activeRecipientAddress) },
                        modifier = Modifier.testTag("messages_call_btn"),
                      ) {
                        Icon(
                          imageVector = Icons.Outlined.Call,
                          contentDescription = stringResource(R.string.messages_call_action),
                          tint = MaterialTheme.colorScheme.primary,
                        )
                      }
                    }
                  }
                }
              }

              if (simCards.size > 1) {
                Row(
                  modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  simCards.forEach { sim ->
                    val subId = parseSubscriptionId(sim)
                    FilterChip(
                      selected = selectedSimId != null && selectedSimId == subId,
                      onClick = { selectedSimId = subId },
                      label = { Text("${sim.label} • ${sim.carrierName.ifBlank { "Carrier" }}") },
                      modifier = Modifier.heightIn(min = 48.dp),
                    )
                  }
                }
              }

              val threadListState = rememberLazyListState()
              LazyColumn(
                state = threadListState,
                modifier = Modifier.weight(1f).fillMaxWidth().mouseDragToScrollLazy(threadListState),
                contentPadding = PaddingValues(vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                items(activeThreadMessages, key = { "${it.id}_${it.dateMs}_${it.type}" }) { item ->
                  val isSent = item.type == "sent"
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = if (isSent) Arrangement.End else Arrangement.Start,
                  ) {
                    Surface(
                      onClick = { copyBubbleText(item.body) },
                      shape =
                        RoundedCornerShape(
                          topStart = 18.dp,
                          topEnd = 18.dp,
                          bottomStart = if (isSent) 18.dp else 4.dp,
                          bottomEnd = if (isSent) 4.dp else 18.dp,
                        ),
                      color =
                        if (isSent) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surfaceContainerHigh,
                      modifier = Modifier.widthIn(max = 360.dp),
                    ) {
                      Column(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                      ) {
                        Text(
                          text = item.body,
                          style = MaterialTheme.typography.bodyMedium,
                          color =
                            if (isSent) MaterialTheme.colorScheme.onPrimaryContainer
                            else MaterialTheme.colorScheme.onSurface,
                        )
                        if (item.timeLabel.isNotBlank()) {
                          Text(
                            text = item.timeLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                          )
                        }
                      }
                    }
                  }
                }
              }

              // Bottom Reply Bar
              Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                OutlinedTextField(
                  value = replyDraft,
                  onValueChange = { replyDraft = it },
                  placeholder = { Text(stringResource(R.string.messages_reply_hint)) },
                  maxLines = 4,
                  shape = RoundedCornerShape(24.dp),
                  modifier = Modifier.weight(1f).testTag("messages_reply_input"),
                )
                Surface(
                  onClick = {
                    val target = activeRecipientAddress.ifBlank { activeRecipientTitle }
                    dispatchSend(target, replyDraft) { replyDraft = "" }
                  },
                  enabled = !sending && replyDraft.isNotBlank(),
                  shape = CircleShape,
                  color =
                    if (!sending && replyDraft.isNotBlank()) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.surfaceContainerHighest,
                  modifier = Modifier.size(48.dp).testTag("messages_send_btn"),
                ) {
                  Box(contentAlignment = Alignment.Center) {
                    Icon(
                      imageVector = Icons.AutoMirrored.Outlined.Send,
                      contentDescription = stringResource(R.string.messages_send_action),
                      tint =
                        if (!sending && replyDraft.isNotBlank()) MaterialTheme.colorScheme.onPrimary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                }
              }
            }
          }

          if (isWideScreen) {
            Row(
              modifier = Modifier.weight(1f).fillMaxWidth().testTag("messages_split_pane"),
              horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
              ConversationsListPane(Modifier.weight(0.4f).fillMaxSize())
              ActiveThreadPane(Modifier.weight(0.6f).fillMaxSize())
            }
          } else {
            if (activeConversationKey == null) {
              ConversationsListPane(Modifier.weight(1f).fillMaxWidth())
            } else {
              ActiveThreadPane(Modifier.weight(1f).fillMaxWidth())
            }
          }
        }
      }
    }
  }

  if (showComposeDialog) {
    AlertDialog(
      onDismissRequest = { showComposeDialog = false },
      title = { Text(stringResource(R.string.messages_compose_action), fontWeight = FontWeight.Bold) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            OutlinedTextField(
              value = composeRecipient,
              onValueChange = { composeRecipient = it },
              label = { Text("Recipient phone number") },
              leadingIcon = { Icon(Icons.Outlined.Person, contentDescription = null) },
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
              singleLine = true,
              modifier = Modifier.weight(1f).testTag("messages_compose_recipient_input"),
            )
            IconButton(
              onClick = {
                contactQuery = ""
                loadContacts("")
                showContactPicker = true
              },
              modifier = Modifier.testTag("messages_compose_pick_contact_btn"),
            ) {
              Icon(
                imageVector = Icons.Outlined.Contacts,
                contentDescription = stringResource(R.string.messages_pick_contact),
                tint = MaterialTheme.colorScheme.primary,
              )
            }
          }
          OutlinedTextField(
            value = composeBody,
            onValueChange = { composeBody = it },
            label = { Text("Message") },
            minLines = 3,
            maxLines = 5,
            modifier = Modifier.fillMaxWidth().testTag("messages_compose_body_input"),
          )
        }
      },
      confirmButton = {
        Button(
          onClick = {
            dispatchSend(composeRecipient, composeBody) {
              val dest = composeRecipient.trim()
              showComposeDialog = false
              activeRecipientAddress = dest
              activeRecipientTitle = dest
              activeConversationKey = "addr:${normalizeAddress(dest).ifBlank { dest }}"
              composeRecipient = ""
              composeBody = ""
            }
          },
          enabled = !sending && composeRecipient.trim().length >= 2 && composeBody.isNotBlank(),
          modifier = Modifier.heightIn(min = 48.dp).testTag("messages_compose_send_btn"),
        ) {
          Text(stringResource(R.string.messages_send_action))
        }
      },
      dismissButton = {
        TextButton(
          onClick = { showComposeDialog = false },
          modifier = Modifier.heightIn(min = 48.dp),
        ) {
          Text(stringResource(R.string.action_cancel))
        }
      },
    )
  }

  if (showContactPicker) {
    AlertDialog(
      onDismissRequest = { showContactPicker = false },
      title = { Text(stringResource(R.string.messages_pick_contact), fontWeight = FontWeight.Bold) },
      text = {
        Column(
          modifier = Modifier.fillMaxWidth(),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          OutlinedTextField(
            value = contactQuery,
            onValueChange = {
              contactQuery = it
              loadContacts(it)
            },
            placeholder = { Text(stringResource(R.string.messages_search_contacts_hint)) },
            leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().testTag("messages_contact_search_input"),
          )
          if (!hasContacts) {
            TextButton(
              onClick = {
                permissionLauncher.launch(arrayOf(Manifest.permission.READ_CONTACTS))
              },
              modifier = Modifier.heightIn(min = 48.dp),
            ) {
              Text("Allow Contacts permission to see phone contacts")
            }
          }
          if (savedContacts.isEmpty()) {
            Text(
              text = stringResource(R.string.messages_no_contacts),
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.padding(vertical = 8.dp),
            )
          } else {
            LazyColumn(
              modifier = Modifier.fillMaxWidth().height(260.dp),
              verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              items(savedContacts, key = { "${it.name}_${it.number}" }) { contact ->
                Surface(
                  onClick = {
                    if (showComposeDialog) {
                      composeRecipient = contact.number
                    } else {
                      activeRecipientAddress = contact.number
                      activeRecipientTitle = contact.name
                      activeConversationKey = "addr:${normalizeAddress(contact.number).ifBlank { contact.number }}"
                    }
                    showContactPicker = false
                  },
                  shape = RoundedCornerShape(12.dp),
                  color = MaterialTheme.colorScheme.surfaceContainerLow,
                  modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp),
                ) {
                  Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                  ) {
                    Icon(
                      imageVector = Icons.Outlined.Person,
                      contentDescription = null,
                      tint = MaterialTheme.colorScheme.primary,
                      modifier = Modifier.size(20.dp),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                      Text(
                        text = contact.name,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                      )
                      Text(
                        text = if (contact.label.isNotBlank()) "${contact.number} • ${contact.label}" else contact.number,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                      )
                    }
                    IconButton(
                      onClick = {
                        showContactPicker = false
                        quickCall(contact.number)
                      },
                    ) {
                      Icon(
                        imageVector = Icons.Outlined.Call,
                        contentDescription = "Call ${contact.name}",
                        tint = MaterialTheme.colorScheme.primary,
                      )
                    }
                  }
                }
              }
            }
          }
        }
      },
      confirmButton = {
        TextButton(
          onClick = { showContactPicker = false },
          modifier = Modifier.heightIn(min = 48.dp),
        ) {
          Text(stringResource(R.string.action_cancel))
        }
      },
    )
  }
}

@Composable
private fun ConversationRow(
  conv: MessageConversationSummary,
  selected: Boolean = false,
  onClick: () -> Unit,
) {
  val palette = listOf(
    Color(0xFF2563EB),
    Color(0xFF0D9488),
    Color(0xFF7C3AED),
    Color(0xFFD97706),
    Color(0xFF059669),
    Color(0xFFDB2777),
  )
  val avatarColor = palette[abs(conv.key.hashCode()) % palette.size]
  val initial =
    conv.displayName.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "#"

  Surface(
    onClick = onClick,
    shape = RoundedCornerShape(16.dp),
    color =
      if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
      else MaterialTheme.colorScheme.surfaceContainerLow,
    border =
      BorderStroke(
        width = 1.dp,
        color =
          if (selected || conv.hasUnread) MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
          else MaterialTheme.colorScheme.outlineVariant,
      ),
    modifier = Modifier.fillMaxWidth().heightIn(min = 68.dp).testTag("messages_conv_${conv.key}"),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Box(
        modifier = Modifier.size(44.dp).clip(CircleShape).background(avatarColor),
        contentAlignment = Alignment.Center,
      ) {
        Text(
          text = initial,
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.Bold,
          color = Color.White,
        )
      }
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = conv.displayName,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = if (conv.hasUnread) FontWeight.Bold else FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
          )
          Spacer(Modifier.width(8.dp))
          Text(
            text = conv.latestTimeLabel,
            style = MaterialTheme.typography.labelSmall,
            color = if (conv.hasUnread) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text(
            text = conv.latestSnippet,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = if (conv.hasUnread) FontWeight.SemiBold else FontWeight.Normal,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
          )
          if (conv.hasUnread) {
            Box(
              modifier = Modifier.size(8.dp).clip(CircleShape).background(EmeraldOnline),
            )
          }
        }
      }
    }
  }
}

private fun parseSmsItems(rawJson: String): Pair<List<SmsMessageItem>, String?> {
  val root = runCatching { JSONObject(rawJson) }.getOrNull() ?: return emptyList<SmsMessageItem>() to null
  val err = root.optString("error", "").takeIf { it.isNotBlank() }
  val arr = root.optJSONArray("items") ?: return emptyList<SmsMessageItem>() to err
  val list = ArrayList<SmsMessageItem>(arr.length())
  for (i in 0 until arr.length()) {
    val obj = arr.optJSONObject(i) ?: continue
    list.add(
      SmsMessageItem(
        id = obj.optLong("id"),
        threadId = obj.optLong("threadId"),
        address = obj.optString("address"),
        senderName = obj.optString("senderName"),
        body = obj.optString("body"),
        dateMs = obj.optLong("dateMs"),
        timeLabel = obj.optString("timeLabel"),
        type = obj.optString("type", "inbox"),
        read = obj.optBoolean("read", true),
        subId = obj.optInt("subId", -1),
      ),
    )
  }
  return list to err
}

private fun normalizeAddress(raw: String): String =
  raw.trim().filter { it.isDigit() || it == '+' }

private fun normalizeThreadKey(msg: SmsMessageItem): String {
  val addr = normalizeAddress(msg.address)
  return if (addr.isNotEmpty()) "addr:$addr" else "thread:${msg.threadId}"
}

private fun buildConversations(
  items: List<SmsMessageItem>,
  query: String,
): List<MessageConversationSummary> {
  val q = query.trim().lowercase(Locale.US)
  val grouped = items.groupBy { normalizeThreadKey(it) }
  return grouped.mapNotNull { (key, list) ->
    val sorted = list.sortedByDescending { it.dateMs }
    val latest = sorted.firstOrNull() ?: return@mapNotNull null
    val displayName =
      sorted.firstNotNullOfOrNull { it.senderName.takeIf(String::isNotBlank) }
        ?: latest.address.ifBlank { "Unknown" }
    val matches =
      q.isEmpty() ||
        displayName.lowercase(Locale.US).contains(q) ||
        latest.address.lowercase(Locale.US).contains(q) ||
        sorted.any { it.body.lowercase(Locale.US).contains(q) }
    if (!matches) return@mapNotNull null
    val prefix = if (latest.type == "sent") "You: " else ""
    MessageConversationSummary(
      key = key,
      address = latest.address,
      displayName = displayName,
      latestSnippet = "$prefix${latest.body}",
      latestTimeLabel = latest.timeLabel,
      latestDateMs = latest.dateMs,
      hasUnread = sorted.any { !it.read && it.type != "sent" },
      messages = sorted,
    )
  }.sortedByDescending { it.latestDateMs }
}
