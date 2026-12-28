package com.example.ui.hub

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.CheckCircleOutline
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.FlashlightOff
import androidx.compose.material.icons.outlined.FlashlightOn
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.PowerSettingsNew
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.DeviceStatsProvider
import com.example.R
import com.example.ServerPreferences
import com.example.lanfilebox.GeminiAssistantManager
import com.example.lanfilebox.StorageVolumeRegistry
import java.io.File
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

enum class AssistantMode(val label: String) {
  ACTIONS("Smart Actions"),
  CHAT("Chat"),
}

data class AssistantMessageItem(
  val id: String = UUID.randomUUID().toString(),
  val fromUser: Boolean,
  val text: String,
  val tool: String? = null,
  val isError: Boolean = false,
  val confirmationToken: String? = null,
  val confirmationSummary: String? = null,
  val confirmationResolvedLabel: String? = null,
)

private val QUICK_SMART_PROMPTS =
  listOf(
    "Host Status" to "Check phone storage, battery, Wi-Fi, and server stats",
    "List USB Drives" to "List all mounted storage drives and available space",
    "Search Downloads" to "List files in /Downloads",
    "Active Notifications" to "Show active notifications on the phone",
    "Toggle Flashlight" to "Toggle flashlight torch",
    "Vibrate Phone" to "Vibrate the phone briefly",
  )

@Composable
fun ServerHubAssistantScreen(
  isGeminiEnabled: Boolean,
  activeRootDir: File,
  activeDriveId: String = StorageVolumeRegistry.INTERNAL_ID,
  currentPath: String = "/",
  onOpenSettings: () -> Unit,
  onOpenFiles: () -> Unit,
  onBackToHub: () -> Unit,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val prefs = remember(context) { ServerPreferences(context) }
  val statsProvider = remember(context) { DeviceStatsProvider(context) }

  var mode by rememberSaveable { mutableStateOf(AssistantMode.ACTIONS) }
  var inputText by rememberSaveable { mutableStateOf("") }
  var isBusy by remember { mutableStateOf(false) }
  val messages = remember { mutableStateListOf<AssistantMessageItem>() }
  val listState = rememberLazyListState()

  BackHandler { onBackToHub() }

  LaunchedEffect(messages.size) {
    if (messages.isNotEmpty()) {
      listState.animateScrollToItem(messages.lastIndex)
    }
  }

  fun resolveSafe(relPath: String): File? {
    val clean = relPath.trim().ifBlank { "/" }.removePrefix("/").replace('\\', '/')
    val canonRoot = runCatching { activeRootDir.canonicalFile }.getOrNull() ?: return null
    val candidate = if (clean.isEmpty()) canonRoot else File(canonRoot, clean)
    val canonTarget = runCatching { candidate.canonicalFile }.getOrNull() ?: return null
    return if (canonTarget.path == canonRoot.path || canonTarget.path.startsWith(canonRoot.path + File.separator)) {
      canonTarget
    } else {
      null
    }
  }

  fun buildChatHistoryJson(): String {
    val arr = JSONArray()
    messages.takeLast(16).forEach { msg ->
      arr.put(
        JSONObject().apply {
          put("role", if (msg.fromUser) "user" else "model")
          put("text", msg.text)
        }
      )
    }
    return arr.toString()
  }

  fun submitPrompt(rawPrompt: String, forceActionsMode: Boolean = false) {
    val clean = rawPrompt.trim()
    if (clean.isEmpty() || isBusy) return
    if (forceActionsMode) mode = AssistantMode.ACTIONS
    val activeMode = if (forceActionsMode) AssistantMode.ACTIONS else mode

    messages.add(AssistantMessageItem(fromUser = true, text = clean))
    inputText = ""

    if (!isGeminiEnabled || !prefs.isGeminiEnabled()) {
      messages.add(
        AssistantMessageItem(
          fromUser = false,
          text = "Gemini AI Assistant is currently turned off in App Settings. Enable it to run AI chat or smart device actions.",
          isError = true,
        )
      )
      return
    }

    isBusy = true
    val historyJson = buildChatHistoryJson()
    scope.launch {
      val (code, rawJson) =
        withContext(Dispatchers.IO) {
          if (activeMode == AssistantMode.CHAT) {
            GeminiAssistantManager.handleChat(
              prefs = prefs,
              message = clean,
              historyJson = historyJson,
              context = context,
            )
          } else {
            GeminiAssistantManager.handleCommand(
              context = context,
              rootDir = prefs.getRootDirectory(),
              statsProvider = statsProvider,
              prefs = prefs,
              resolveSafe = ::resolveSafe,
              prompt = clean,
              currentPath = currentPath,
              sourceDriveId = activeDriveId,
              activeRootDir = activeRootDir,
            )
          }
        }
      val parsed = parseAssistantResponse(code, rawJson)
      messages.add(parsed)
      isBusy = false
    }
  }

  fun respondToConfirmation(messageId: String, token: String, approve: Boolean) {
    if (isBusy) return
    isBusy = true
    scope.launch {
      val (code, rawJson) =
        withContext(Dispatchers.IO) {
          GeminiAssistantManager.confirmPendingAction(
            context = context,
            rootDir = prefs.getRootDirectory(),
            prefs = prefs,
            resolveSafe = ::resolveSafe,
            token = token,
            approve = approve,
          )
        }
      val idx = messages.indexOfFirst { it.id == messageId }
      if (idx >= 0) {
        messages[idx] =
          messages[idx].copy(
            confirmationResolvedLabel = if (approve) "Approved" else "Cancelled",
          )
      }
      val parsed = parseAssistantResponse(code, rawJson)
      messages.add(parsed)
      isBusy = false
    }
  }

  Surface(
    modifier = Modifier.fillMaxSize().testTag("hub_assistant_screen"),
    color = MaterialTheme.colorScheme.background,
  ) {
    Column(
      modifier =
        Modifier.fillMaxSize()
          .windowInsetsPadding(WindowInsets.safeDrawing)
          .imePadding(),
    ) {
      // Top App Bar + Mode Toggle
      Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 2.dp,
      ) {
        Column(modifier = Modifier.fillMaxWidth()) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            IconButton(
              onClick = onBackToHub,
              modifier = Modifier.testTag("hub_assistant_back"),
            ) {
              Icon(
                imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                contentDescription = "Back to Server Hub",
              )
            }
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = stringResource(R.string.fsi_hub_assistant),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Text(
                text =
                  if (isGeminiEnabled) "Drive: $activeDriveId • Path: $currentPath"
                  else "Disabled in App Settings",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
            if (messages.isNotEmpty()) {
              IconButton(
                onClick = { messages.clear() },
                modifier = Modifier.testTag("hub_assistant_clear"),
              ) {
                Icon(
                  imageVector = Icons.Outlined.DeleteSweep,
                  contentDescription = "Clear conversation",
                )
              }
            }
          }

          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            FilterChip(
              selected = mode == AssistantMode.ACTIONS,
              onClick = { mode = AssistantMode.ACTIONS },
              leadingIcon = { Icon(Icons.Outlined.Bolt, contentDescription = null, modifier = Modifier.size(16.dp)) },
              label = { Text(stringResource(R.string.assistant_mode_actions)) },
              modifier = Modifier.heightIn(min = 48.dp).testTag("hub_assistant_mode_actions"),
            )
            FilterChip(
              selected = mode == AssistantMode.CHAT,
              onClick = { mode = AssistantMode.CHAT },
              leadingIcon = { Icon(Icons.Outlined.ChatBubbleOutline, contentDescription = null, modifier = Modifier.size(16.dp)) },
              label = { Text(stringResource(R.string.assistant_mode_chat)) },
              modifier = Modifier.heightIn(min = 48.dp).testTag("hub_assistant_mode_chat"),
            )
            Spacer(modifier = Modifier.weight(1f))
            OutlinedButton(
              onClick = onOpenFiles,
              modifier = Modifier.heightIn(min = 48.dp).testTag("hub_assistant_open_files"),
            ) {
              Icon(Icons.Outlined.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Files", maxLines = 1)
            }
          }

          if (mode == AssistantMode.ACTIONS) {
            Row(
              modifier =
                Modifier.fillMaxWidth()
                  .horizontalScroll(rememberScrollState())
                  .padding(horizontal = 12.dp, vertical = 4.dp),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              QUICK_SMART_PROMPTS.forEachIndexed { idx, (label, prompt) ->
                FilterChip(
                  selected = false,
                  enabled = !isBusy,
                  onClick = { submitPrompt(prompt, forceActionsMode = true) },
                  label = { Text(label, maxLines = 1) },
                  modifier = Modifier.heightIn(min = 48.dp).testTag("hub_assistant_chip_$idx"),
                )
              }
            }
          }
          HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
        }
      }

      // Disabled warning banner
      AnimatedVisibility(visible = !isGeminiEnabled) {
        Surface(
          modifier = Modifier.fillMaxWidth().padding(12.dp).testTag("hub_assistant_disabled_card"),
          shape = RoundedCornerShape(16.dp),
          color = MaterialTheme.colorScheme.secondaryContainer,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.4f)),
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(
                imageVector = Icons.Outlined.WarningAmber,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
              )
              Text(
                text = stringResource(R.string.assistant_disabled_title),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
              )
            }
            Text(
              text = stringResource(R.string.assistant_disabled_desc),
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
            OutlinedButton(
              onClick = onOpenSettings,
              modifier = Modifier.heightIn(min = 48.dp).testTag("hub_assistant_enable_settings"),
            ) {
              Icon(Icons.Outlined.Settings, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text(stringResource(R.string.assistant_open_settings))
            }
          }
        }
      }

      // Messages feed
      LazyColumn(
        state = listState,
        modifier = Modifier.weight(1f).fillMaxWidth().testTag("hub_assistant_messages"),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        if (messages.isEmpty()) {
          item {
            ElevatedCard(
              modifier = Modifier.fillMaxWidth(),
              shape = RoundedCornerShape(16.dp),
            ) {
              Column(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  Icon(
                    imageVector = Icons.Outlined.AutoAwesome,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                  )
                  Text(
                    text = "Hub Smart Actions & Chat",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                  )
                }
                Text(
                  text =
                    "Use Smart Actions to search files across internal or USB drives, inspect battery/storage stats, control flashlight or volume, or reply to active notifications with confirmation.",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
          }
        }

        items(messages, key = { it.id }) { item ->
          AssistantMessageBubble(
            item = item,
            busy = isBusy,
            onApprove = { token -> respondToConfirmation(item.id, token, approve = true) },
            onCancel = { token -> respondToConfirmation(item.id, token, approve = false) },
          )
        }

        if (isBusy) {
          item {
            Row(
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
              Text(
                text = "Thinking…",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
      }

      // Composer
      Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 3.dp,
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          OutlinedTextField(
            value = inputText,
            onValueChange = { inputText = it },
            placeholder = { Text(stringResource(R.string.assistant_input_hint), maxLines = 1, overflow = TextOverflow.Ellipsis) },
            singleLine = false,
            maxLines = 3,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
            keyboardActions = KeyboardActions(onSend = { submitPrompt(inputText) }),
            modifier = Modifier.weight(1f).testTag("hub_assistant_input"),
          )
          Button(
            onClick = { submitPrompt(inputText) },
            enabled = inputText.isNotBlank() && !isBusy,
            modifier = Modifier.heightIn(min = 52.dp).testTag("hub_assistant_send"),
            shape = RoundedCornerShape(14.dp),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Outlined.Send,
              contentDescription = "Send prompt",
            )
          }
        }
      }
    }
  }
}

@Composable
private fun AssistantMessageBubble(
  item: AssistantMessageItem,
  busy: Boolean,
  onApprove: (String) -> Unit,
  onCancel: (String) -> Unit,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = if (item.fromUser) Arrangement.End else Arrangement.Start,
  ) {
    val bgColor =
      when {
        item.fromUser -> MaterialTheme.colorScheme.primaryContainer
        item.isError -> MaterialTheme.colorScheme.errorContainer
        else -> MaterialTheme.colorScheme.surfaceContainer
      }
    val fgColor =
      when {
        item.fromUser -> MaterialTheme.colorScheme.onPrimaryContainer
        item.isError -> MaterialTheme.colorScheme.onErrorContainer
        else -> MaterialTheme.colorScheme.onSurface
      }
    Surface(
      shape = RoundedCornerShape(16.dp),
      color = bgColor,
      border =
        if (!item.fromUser) BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
        else null,
      modifier = Modifier.widthIn(max = 520.dp),
    ) {
      Column(
        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        if (!item.fromUser && !item.tool.isNullOrBlank() && item.tool != "none") {
          Surface(
            shape = RoundedCornerShape(6.dp),
            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
          ) {
            Text(
              text = "ACTION • ${item.tool}",
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.primary,
              letterSpacing = 0.6.sp,
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
            )
          }
        }
        Text(
          text = item.text,
          style = MaterialTheme.typography.bodyMedium,
          color = fgColor,
        )
        val token = item.confirmationToken
        if (!token.isNullOrBlank()) {
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
            modifier = Modifier.fillMaxWidth().testTag("hub_assistant_confirm_card"),
          ) {
            Column(
              modifier = Modifier.padding(10.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Text(
                text = stringResource(R.string.assistant_confirm_action),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
              )
              if (!item.confirmationSummary.isNullOrBlank()) {
                Text(
                  text = item.confirmationSummary,
                  style = MaterialTheme.typography.bodySmall,
                )
              }
              if (item.confirmationResolvedLabel != null) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                  Icon(
                    imageVector = Icons.Outlined.CheckCircleOutline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp),
                  )
                  Text(
                    text = item.confirmationResolvedLabel,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                  )
                }
              } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                  Button(
                    onClick = { onApprove(token) },
                    enabled = !busy,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("hub_assistant_confirm_yes"),
                  ) {
                    Text(stringResource(R.string.assistant_approve))
                  }
                  OutlinedButton(
                    onClick = { onCancel(token) },
                    enabled = !busy,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("hub_assistant_confirm_no"),
                  ) {
                    Text(stringResource(R.string.action_cancel))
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

/**
 * Compact floating assistant pill & expandable quick-action drawer hosted inside Server Hub.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HubFloatingAssistantOverlay(
  isServerRunning: Boolean,
  torchOn: Boolean,
  isGeminiEnabled: Boolean,
  activeRootDir: File,
  onToggleServer: () -> Unit,
  onToggleTorch: () -> Unit,
  onRingDevice: () -> Unit,
  onOpenFiles: () -> Unit,
  onOpenFullAssistant: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val prefs = remember(context) { ServerPreferences(context) }
  val statsProvider = remember(context) { DeviceStatsProvider(context) }

  var expanded by rememberSaveable { mutableStateOf(false) }
  var quickInput by rememberSaveable { mutableStateOf("") }
  var quickReply by remember { mutableStateOf<String?>(null) }
  var quickBusy by remember { mutableStateOf(false) }

  BackHandler(enabled = expanded) { expanded = false }

  fun resolveSafe(relPath: String): File? {
    val clean = relPath.trim().ifBlank { "/" }.removePrefix("/").replace('\\', '/')
    val canonRoot = runCatching { activeRootDir.canonicalFile }.getOrNull() ?: return null
    val candidate = if (clean.isEmpty()) canonRoot else File(canonRoot, clean)
    val canonTarget = runCatching { candidate.canonicalFile }.getOrNull() ?: return null
    return if (canonTarget.path == canonRoot.path || canonTarget.path.startsWith(canonRoot.path + File.separator)) {
      canonTarget
    } else {
      null
    }
  }

  fun runQuickCommand() {
    val clean = quickInput.trim()
    if (clean.isEmpty() || quickBusy) return
    if (!isGeminiEnabled || !prefs.isGeminiEnabled()) {
      quickReply = "Enable Gemini AI Assistant in App Settings to run smart commands."
      return
    }
    quickBusy = true
    quickReply = null
    scope.launch {
      val (code, rawJson) =
        withContext(Dispatchers.IO) {
          GeminiAssistantManager.handleCommand(
            context = context,
            rootDir = activeRootDir,
            statsProvider = statsProvider,
            prefs = prefs,
            resolveSafe = ::resolveSafe,
            prompt = clean,
          )
        }
      val parsed = parseAssistantResponse(code, rawJson)
      quickReply =
        if (!parsed.confirmationToken.isNullOrBlank()) {
          "${parsed.text} Open AI Assistant to confirm."
        } else {
          parsed.text
        }
      quickInput = ""
      quickBusy = false
    }
  }

  Box(modifier = modifier.fillMaxSize()) {
    AnimatedVisibility(
      visible = expanded,
      enter = fadeIn(),
      exit = fadeOut(),
      modifier = Modifier.fillMaxSize(),
    ) {
      Box(
        modifier =
          Modifier.fillMaxSize()
            .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.42f))
            .clickable(
              interactionSource = remember { MutableInteractionSource() },
              indication = null,
              onClick = { expanded = false },
            ),
      )
    }

    AnimatedVisibility(
      visible = expanded,
      enter = fadeIn(),
      exit = fadeOut(),
      modifier =
        Modifier.align(Alignment.BottomEnd)
          .padding(start = 16.dp, end = 16.dp, bottom = 76.dp)
          .widthIn(max = 420.dp),
    ) {
      ElevatedCard(
        modifier = Modifier.fillMaxWidth().testTag("hub_floating_assistant_drawer"),
        shape = RoundedCornerShape(20.dp),
      ) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(14.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(
                imageVector = Icons.Outlined.AutoAwesome,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
              )
              Text(
                text = stringResource(R.string.assistant_quick_drawer_title),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
              )
            }
            IconButton(
              onClick = { expanded = false },
              modifier = Modifier.testTag("hub_overlay_close"),
            ) {
              Icon(Icons.Outlined.Close, contentDescription = "Close quick drawer")
            }
          }

          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            OutlinedButton(
              onClick = {
                expanded = false
                onOpenFiles()
              },
              modifier = Modifier.heightIn(min = 48.dp).testTag("hub_overlay_open_files"),
            ) {
              Icon(Icons.Outlined.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Files")
            }
            OutlinedButton(
              onClick = onToggleTorch,
              modifier = Modifier.heightIn(min = 48.dp).testTag("hub_overlay_toggle_torch"),
            ) {
              Icon(
                imageVector = if (torchOn) Icons.Outlined.FlashlightOn else Icons.Outlined.FlashlightOff,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
              )
              Spacer(modifier = Modifier.width(6.dp))
              Text(if (torchOn) "Torch On" else "Torch")
            }
            OutlinedButton(
              onClick = onRingDevice,
              modifier = Modifier.heightIn(min = 48.dp).testTag("hub_overlay_ring_device"),
            ) {
              Icon(Icons.Outlined.NotificationsActive, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Ring")
            }
            OutlinedButton(
              onClick = onToggleServer,
              modifier = Modifier.heightIn(min = 48.dp).testTag("hub_overlay_toggle_server"),
            ) {
              Icon(Icons.Outlined.PowerSettingsNew, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text(if (isServerRunning) "Stop Server" else "Start Server")
            }
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            OutlinedTextField(
              value = quickInput,
              onValueChange = { quickInput = it },
              placeholder = { Text("Run quick command…", maxLines = 1) },
              singleLine = true,
              keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
              keyboardActions = KeyboardActions(onSend = { runQuickCommand() }),
              modifier = Modifier.weight(1f).testTag("hub_overlay_command_input"),
            )
            Button(
              onClick = { runQuickCommand() },
              enabled = quickInput.isNotBlank() && !quickBusy,
              modifier = Modifier.heightIn(min = 48.dp).testTag("hub_overlay_command_send"),
            ) {
              if (quickBusy) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
              } else {
                Icon(Icons.AutoMirrored.Outlined.Send, contentDescription = "Run quick command", modifier = Modifier.size(18.dp))
              }
            }
          }

          if (!quickReply.isNullOrBlank()) {
            Surface(
              shape = RoundedCornerShape(10.dp),
              color = MaterialTheme.colorScheme.surfaceContainerHigh,
              modifier = Modifier.fillMaxWidth(),
            ) {
              Text(
                text = quickReply.orEmpty(),
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(10.dp),
              )
            }
          }

          Button(
            onClick = {
              expanded = false
              onOpenFullAssistant()
            },
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("hub_overlay_open_assistant"),
          ) {
            Icon(Icons.Outlined.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("Open Full AI Assistant")
          }
        }
      }
    }

    // Floating quick launcher pill
    Surface(
      onClick = { expanded = !expanded },
      modifier =
        Modifier.align(Alignment.BottomEnd)
          .padding(end = 16.dp, bottom = 14.dp)
          .heightIn(min = 48.dp)
          .clip(RoundedCornerShape(999.dp))
          .testTag("hub_floating_assistant_button"),
      shape = RoundedCornerShape(999.dp),
      color = MaterialTheme.colorScheme.primary,
      contentColor = MaterialTheme.colorScheme.onPrimary,
      shadowElevation = 6.dp,
    ) {
      Row(
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(
          imageVector = if (expanded) Icons.Outlined.Close else Icons.Outlined.AutoAwesome,
          contentDescription = stringResource(R.string.cd_hub_floating_assistant),
          modifier = Modifier.size(20.dp),
        )
        Text(
          text = if (expanded) "Close" else "Quick AI",
          style = MaterialTheme.typography.labelLarge,
          fontWeight = FontWeight.Bold,
        )
      }
    }
  }
}

private fun parseAssistantResponse(code: Int, rawJson: String): AssistantMessageItem {
  val obj = runCatching { JSONObject(rawJson) }.getOrNull()
  if (obj == null) {
    return AssistantMessageItem(
      fromUser = false,
      text = rawJson.ifBlank { "Assistant error ($code)" },
      isError = code !in 200..299,
    )
  }
  val ok = obj.optBoolean("ok", code in 200..299)
  val tool = obj.optString("tool", "").takeIf { it.isNotBlank() }
  val requiresConfirm = obj.optBoolean("requiresConfirmation", false)
  val token = obj.optString("confirmationToken", "").takeIf { it.isNotBlank() }
  val summary = obj.optString("confirmationSummary", "").takeIf { it.isNotBlank() }
  val reply =
    obj.optString("reply", "").ifBlank {
      obj.optString("error", "").ifBlank {
        obj.optString("reason", "Completed.")
      }
    }
  return AssistantMessageItem(
    fromUser = false,
    text = reply,
    tool = tool,
    isError = !ok,
    confirmationToken = if (requiresConfirm) token else null,
    confirmationSummary = if (requiresConfirm) summary else null,
  )
}
