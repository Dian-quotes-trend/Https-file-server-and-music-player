package com.example.ui.hub

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Backspace
import androidx.compose.material.icons.automirrored.outlined.CallMade
import androidx.compose.material.icons.automirrored.outlined.CallMissed
import androidx.compose.material.icons.automirrored.outlined.CallReceived
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Contacts
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Dialpad
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Sms
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.ServerPreferences
import com.example.lanfilebox.CallLogEntry
import com.example.lanfilebox.HostContactItem
import com.example.lanfilebox.HostPhoneManager
import com.example.lanfilebox.HostSmsManager
import com.example.lanfilebox.SmsMessageItem
import com.example.lanfilebox.cloud.ProEntitlementManager
import com.example.lanfilebox.cloud.ProFeature
import com.example.ui.ProLockBadge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

private enum class PhoneTab {
  KEYPAD,
  CONTACTS,
  HISTORY,
  SMS,
}

private data class DialKey(val main: String, val sub: String)

private val DIAL_KEYS =
  listOf(
    listOf(DialKey("1", ""), DialKey("2", "ABC"), DialKey("3", "DEF")),
    listOf(DialKey("4", "GHI"), DialKey("5", "JKL"), DialKey("6", "MNO")),
    listOf(DialKey("7", "PQRS"), DialKey("8", "TUV"), DialKey("9", "WXYZ")),
    listOf(DialKey("*", ""), DialKey("0", "+"), DialKey("#", "")),
  )

/**
 * Full native Server Hub Phone & Dialer screen matching all Web UI Phone tab capabilities:
 * Dial Pad (dual SIM, Call/SMS, paste, contact match), Contacts (saved + Android contacts search,
 * add/pick/delete), Call History (today's call log filters + recent app dialed), and SMS (inbox,
 * search, compose & send with SIM support).
 */
@Composable
fun ServerHubPhoneScreen(
  onBackToHub: () -> Unit,
  isPro: Boolean = true,
  onRequirePro: ((ProFeature) -> Unit)? = null,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val prefs = remember(context) { ServerPreferences(context) }
  val phoneStatus by HostPhoneManager.statusState.collectAsStateWithLifecycle()

  var freeCallsUsed by remember(context, isPro) { mutableIntStateOf(prefs.getFreeCallsUsedToday()) }
  var activeTab by remember { mutableStateOf(PhoneTab.KEYPAD) }
  var dialInput by remember { mutableStateOf("") }
  var noticeBanner by remember { mutableStateOf<String?>(null) }

  // Contacts state
  var contactSearch by remember { mutableStateOf("") }
  var deviceContacts by remember { mutableStateOf<List<HostContactItem>>(emptyList()) }
  var showAddContactDialog by remember { mutableStateOf(false) }
  var newContactName by remember { mutableStateOf("") }
  var newContactNumber by remember { mutableStateOf("") }

  // History state
  var historyFilter by remember { mutableStateOf("all") }
  var todayLogs by remember { mutableStateOf<List<CallLogEntry>>(emptyList()) }
  var historyRefreshTick by remember { mutableIntStateOf(0) }

  // SMS state
  var smsSearch by remember { mutableStateOf("") }
  var smsItems by remember { mutableStateOf<List<SmsMessageItem>>(emptyList()) }
  var smsLoading by remember { mutableStateOf(false) }
  var smsRefreshTick by remember { mutableIntStateOf(0) }
  var showComposeSms by remember { mutableStateOf(false) }
  var smsRecipient by remember { mutableStateOf("") }
  var smsBody by remember { mutableStateOf("") }

  BackHandler {
    when {
      showAddContactDialog -> showAddContactDialog = false
      showComposeSms -> showComposeSms = false
      activeTab != PhoneTab.KEYPAD -> activeTab = PhoneTab.KEYPAD
      else -> onBackToHub()
    }
  }

  val callPermLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      HostPhoneManager.refreshStatus(context)
      if (!ProEntitlementManager.canPlaceFreeCall(freeCallsUsed, isPro)) {
        noticeBanner = "Daily free call limit (${ProEntitlementManager.FREE_MAX_DAILY_CALLS}/${ProEntitlementManager.FREE_MAX_DAILY_CALLS}) reached."
        onRequirePro?.invoke(ProFeature.UNLIMITED_CALLS)
        return@rememberLauncherForActivityResult
      }
      if (granted && dialInput.isNotBlank()) {
        val (code, _) = HostPhoneManager.placeCall(context, dialInput, phoneStatus.selectedSimId)
        if (code == 200 && !isPro) {
          freeCallsUsed = prefs.incrementFreeCallUsedToday()
          val left = (ProEntitlementManager.FREE_MAX_DAILY_CALLS - freeCallsUsed).coerceAtLeast(0)
          noticeBanner = "Calling $dialInput… ($left free call(s) left today)"
        } else {
          noticeBanner = if (code == 200) "Calling $dialInput…" else "Could not start call."
        }
      } else if (!granted && dialInput.isNotBlank()) {
        if (!isPro) {
          freeCallsUsed = prefs.incrementFreeCallUsedToday()
        }
        runCatching {
          context.startActivity(Intent(Intent.ACTION_DIAL, HostPhoneManager.buildTelUri(dialInput)))
        }
      }
    }

  val contactsPermLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
      HostPhoneManager.refreshStatus(context)
    }

  val callLogPermLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
      HostPhoneManager.refreshStatus(context)
      historyRefreshTick++
    }

  val smsPermLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
      HostPhoneManager.refreshStatus(context)
      smsRefreshTick++
    }

  val pickContactLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.PickContact()) { uri ->
      if (uri != null) {
        val (ok, msg) = HostPhoneManager.importPickedPhoneContact(context, uri)
        noticeBanner = msg.ifBlank { if (ok) "Contact saved." else "Could not import contact." }
      }
    }

  fun initiateCall(number: String) {
    val clean = HostPhoneManager.sanitizeDialInput(number)
    if (clean.isEmpty()) {
      noticeBanner = "Enter a phone number first."
      return
    }
    if (!ProEntitlementManager.canPlaceFreeCall(freeCallsUsed, isPro)) {
      noticeBanner =
        "Daily free call limit (${ProEntitlementManager.FREE_MAX_DAILY_CALLS}/${ProEntitlementManager.FREE_MAX_DAILY_CALLS}) reached. Upgrade to Pro for unlimited calling."
      onRequirePro?.invoke(ProFeature.UNLIMITED_CALLS)
      return
    }
    if (HostPhoneManager.hasCallPermission(context)) {
      val (code, _) = HostPhoneManager.placeCall(context, clean, phoneStatus.selectedSimId)
      if (code == 200) {
        if (!isPro) {
          freeCallsUsed = prefs.incrementFreeCallUsedToday()
          val left = (ProEntitlementManager.FREE_MAX_DAILY_CALLS - freeCallsUsed).coerceAtLeast(0)
          noticeBanner = "Calling $clean… ($left free call(s) left today)"
        } else {
          noticeBanner = "Calling $clean…"
        }
      } else {
        noticeBanner = HostPhoneManager.statusState.value.lastError.ifBlank { "Unable to place call." }
      }
    } else {
      callPermLauncher.launch(Manifest.permission.CALL_PHONE)
    }
  }

  fun openSmsComposer(number: String = "") {
    smsRecipient = number
    smsBody = ""
    showComposeSms = true
  }

  LaunchedEffect(Unit) {
    HostPhoneManager.init(context)
  }

  LaunchedEffect(activeTab, contactSearch, phoneStatus.contactsPermissionGranted) {
    if (activeTab == PhoneTab.CONTACTS && HostPhoneManager.hasContactsPermission(context)) {
      deviceContacts =
        withContext(Dispatchers.IO) {
          parseDeviceContactsJson(HostPhoneManager.searchHostContactsJson(context, contactSearch, offset = 0, limit = 100))
        }
    }
  }

  LaunchedEffect(activeTab, historyFilter, historyRefreshTick, phoneStatus.callLogPermissionGranted) {
    if (activeTab == PhoneTab.HISTORY && HostPhoneManager.hasCallLogPermission(context)) {
      todayLogs =
        withContext(Dispatchers.IO) {
          parseCallLogsJson(HostPhoneManager.getTodayCallLogsJson(context, historyFilter))
        }
    }
  }

  LaunchedEffect(activeTab, smsSearch, smsRefreshTick) {
    if (activeTab == PhoneTab.SMS && HostSmsManager.hasReadSmsPermission(context)) {
      smsLoading = true
      smsItems =
        withContext(Dispatchers.IO) {
          parseSmsJson(HostSmsManager.getSmsInboxJson(context, smsSearch, offset = 0, limit = 60).second)
        }
      smsLoading = false
    }
  }

  LaunchedEffect(noticeBanner) {
    if (noticeBanner != null) {
      kotlinx.coroutines.delay(3_000L)
      noticeBanner = null
    }
  }

  Surface(
    modifier = Modifier.fillMaxSize().testTag("hub_phone_screen"),
    color = MaterialTheme.colorScheme.background,
  ) {
    Column(
      modifier =
        Modifier.fillMaxSize()
          .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
      // Header bar
      Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 2.dp,
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          IconButton(
            onClick = onBackToHub,
            modifier = Modifier.testTag("hub_phone_back"),
          ) {
            Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back to Hub")
          }
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = stringResource(R.string.fsi_hub_phone),
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.Bold,
            )
            val simSummary =
              phoneStatus.simSlots.firstOrNull { it.id == phoneStatus.selectedSimId }?.let {
                "${it.label} • ${it.carrierName}"
              } ?: phoneStatus.callState
            Text(
              text = simSummary,
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          if (activeTab == PhoneTab.CONTACTS) {
            IconButton(onClick = { pickContactLauncher.launch(null) }) {
              Icon(Icons.Outlined.PersonAdd, contentDescription = "Pick contact from phone")
            }
          } else if (activeTab == PhoneTab.SMS) {
            IconButton(onClick = { smsRefreshTick++ }) {
              Icon(Icons.Outlined.Refresh, contentDescription = "Refresh SMS")
            }
          } else if (activeTab == PhoneTab.HISTORY) {
            IconButton(onClick = { historyRefreshTick++ }) {
              Icon(Icons.Outlined.Refresh, contentDescription = "Refresh history")
            }
          }
        }
      }

      if (!isPro) {
        Surface(
          modifier = Modifier.fillMaxWidth().testTag("hub_phone_free_quota_banner"),
          color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text(
              text = "Free calls today: $freeCallsUsed / ${ProEntitlementManager.FREE_MAX_DAILY_CALLS}",
              style = MaterialTheme.typography.labelMedium,
              fontWeight = FontWeight.SemiBold,
              color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
            TextButton(
              onClick = { onRequirePro?.invoke(ProFeature.UNLIMITED_CALLS) },
              modifier = Modifier.heightIn(min = 48.dp).testTag("hub_phone_upgrade_btn"),
            ) {
              ProLockBadge(label = "UNLIMITED")
            }
          }
        }
      }

      AnimatedVisibility(visible = noticeBanner != null) {
        Surface(
          modifier = Modifier.fillMaxWidth(),
          color = MaterialTheme.colorScheme.primaryContainer,
        ) {
          Text(
            text = noticeBanner.orEmpty(),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
          )
        }
      }

      // Main Tab Content
      Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
        when (activeTab) {
          PhoneTab.KEYPAD ->
            DialPadContent(
              dialInput = dialInput,
              savedContacts = phoneStatus.contacts,
              simSlots = phoneStatus.simSlots.map { it.id to "${it.label}: ${it.carrierName}" },
              selectedSimId = phoneStatus.selectedSimId,
              onSelectSim = { HostPhoneManager.selectSim(context, it) },
              onDigit = { dialInput += it },
              onBackspace = { if (dialInput.isNotEmpty()) dialInput = dialInput.dropLast(1) },
              onClear = { dialInput = "" },
              onPaste = {
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                val clip = cm.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                val sanitized = HostPhoneManager.sanitizeDialInput(clip)
                if (sanitized.isNotEmpty()) dialInput = sanitized
              },
              onAddContact = {
                newContactName = ""
                newContactNumber = dialInput
                showAddContactDialog = true
              },
              onCall = { initiateCall(dialInput) },
              onSms = { openSmsComposer(dialInput) },
            )

          PhoneTab.CONTACTS -> {
            val savedFiltered =
              remember(phoneStatus.contacts, contactSearch) {
                val q = contactSearch.trim().lowercase()
                phoneStatus.contacts.filter {
                  q.isEmpty() || it.name.lowercase().contains(q) || it.phoneNumber.contains(q)
                }
              }
            Column(modifier = Modifier.fillMaxSize()) {
              OutlinedTextField(
                value = contactSearch,
                onValueChange = { contactSearch = it },
                placeholder = { Text("Search contacts…") },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null, modifier = Modifier.size(20.dp)) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().padding(12.dp),
              )
              if (!HostPhoneManager.hasContactsPermission(context)) {
                Surface(
                  modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                  shape = RoundedCornerShape(14.dp),
                  color = MaterialTheme.colorScheme.secondaryContainer,
                ) {
                  Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                  ) {
                    Text(
                      text = "Allow Contacts access to search all device contacts.",
                      style = MaterialTheme.typography.bodySmall,
                      modifier = Modifier.weight(1f),
                    )
                    Button(
                      onClick = { contactsPermLauncher.launch(Manifest.permission.READ_CONTACTS) },
                      modifier = Modifier.heightIn(min = 48.dp),
                    ) { Text("Allow") }
                  }
                }
              }
              LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 84.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                if (savedFiltered.isNotEmpty()) {
                  item {
                    Text(
                      text = "SAVED IN HUB",
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                      modifier = Modifier.padding(vertical = 4.dp),
                    )
                  }
                  items(savedFiltered, key = { "saved_${it.id}" }) { c ->
                    ContactRowCard(
                      name = c.name,
                      number = c.phoneNumber,
                      subtitle = "Saved contact",
                      onCall = { initiateCall(c.phoneNumber) },
                      onSms = { openSmsComposer(c.phoneNumber) },
                      onDelete = { HostPhoneManager.deleteContact(context, c.id) },
                    )
                  }
                }
                if (deviceContacts.isNotEmpty()) {
                  item {
                    Text(
                      text = "DEVICE CONTACTS",
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                      modifier = Modifier.padding(top = 8.dp, bottom = 4.dp),
                    )
                  }
                  items(deviceContacts, key = { "dev_${it.id}_${it.number}" }) { c ->
                    ContactRowCard(
                      name = c.name,
                      number = c.number,
                      subtitle = c.label.ifBlank { "Phone" },
                      onCall = { initiateCall(c.number) },
                      onSms = { openSmsComposer(c.number) },
                      onDelete = null,
                    )
                  }
                }
              }
            }
            FloatingActionButton(
              onClick = {
                newContactName = ""
                newContactNumber = ""
                showAddContactDialog = true
              },
              modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp).testTag("hub_phone_add_contact_fab"),
            ) {
              Icon(Icons.Outlined.Add, contentDescription = "Add contact")
            }
          }

          PhoneTab.HISTORY -> {
            Column(modifier = Modifier.fillMaxSize()) {
              Row(
                modifier =
                  Modifier.fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                listOf("all" to "All", "missed" to "Missed", "incoming" to "Incoming", "outgoing" to "Outgoing").forEach { (key, label) ->
                  FilterChip(
                    selected = historyFilter == key,
                    onClick = { historyFilter = key },
                    label = { Text(label) },
                    modifier = Modifier.heightIn(min = 48.dp),
                  )
                }
                if (phoneStatus.recentCalls.isNotEmpty()) {
                  OutlinedButton(
                    onClick = { HostPhoneManager.clearCallHistory(context) },
                    modifier = Modifier.heightIn(min = 48.dp),
                  ) { Text("Clear") }
                }
              }
              if (!HostPhoneManager.hasCallLogPermission(context)) {
                Surface(
                  modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                  shape = RoundedCornerShape(14.dp),
                  color = MaterialTheme.colorScheme.secondaryContainer,
                ) {
                  Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                  ) {
                    Text(
                      text = "Allow Call Log access to see today's full history.",
                      style = MaterialTheme.typography.bodySmall,
                      modifier = Modifier.weight(1f),
                    )
                    Button(
                      onClick = { callLogPermLauncher.launch(Manifest.permission.READ_CALL_LOG) },
                      modifier = Modifier.heightIn(min = 48.dp),
                    ) { Text("Allow") }
                  }
                }
              }
              LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                if (todayLogs.isNotEmpty()) {
                  item {
                    Text(
                      text = "TODAY'S CALL LOG",
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                  items(todayLogs, key = { "log_${it.id}" }) { log ->
                    CallLogRowCard(
                      title = log.name.ifBlank { log.number },
                      number = log.number,
                      meta = "${log.type.replaceFirstChar { it.uppercaseChar() }} • ${log.timeLabel} • ${log.durationLabel}",
                      callType = log.type,
                      onCall = { initiateCall(log.number) },
                      onSms = { openSmsComposer(log.number) },
                      onCopy = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("Number", log.number))
                        noticeBanner = "Copied ${log.number}"
                      },
                    )
                  }
                }
                if (phoneStatus.recentCalls.isNotEmpty()) {
                  item {
                    Text(
                      text = "RECENT DIALED IN HUB",
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                      modifier = Modifier.padding(top = 8.dp),
                    )
                  }
                  items(phoneStatus.recentCalls, key = { "rec_${it.id}" }) { rec ->
                    CallLogRowCard(
                      title = rec.contactName.ifBlank { rec.number },
                      number = rec.number,
                      meta = "${rec.simLabel} • ${rec.timestampLabel}",
                      callType = "outgoing",
                      onCall = { initiateCall(rec.number) },
                      onSms = { openSmsComposer(rec.number) },
                      onCopy = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("Number", rec.number))
                        noticeBanner = "Copied ${rec.number}"
                      },
                    )
                  }
                }
              }
            }
          }

          PhoneTab.SMS -> {
            Column(modifier = Modifier.fillMaxSize()) {
              OutlinedTextField(
                value = smsSearch,
                onValueChange = { smsSearch = it },
                placeholder = { Text("Search SMS messages…") },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null, modifier = Modifier.size(20.dp)) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().padding(12.dp),
              )
              if (!HostSmsManager.hasReadSmsPermission(context)) {
                Surface(
                  modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                  shape = RoundedCornerShape(14.dp),
                  color = MaterialTheme.colorScheme.secondaryContainer,
                ) {
                  Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                  ) {
                    Text(
                      text = "Grant SMS permission to read and send messages directly.",
                      style = MaterialTheme.typography.bodySmall,
                      modifier = Modifier.weight(1f),
                    )
                    Button(
                      onClick = {
                        smsPermLauncher.launch(arrayOf(Manifest.permission.READ_SMS, Manifest.permission.SEND_SMS))
                      },
                      modifier = Modifier.heightIn(min = 48.dp),
                    ) { Text("Allow") }
                  }
                }
              }
              if (smsLoading) {
                Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                  CircularProgressIndicator()
                }
              } else {
                LazyColumn(
                  modifier = Modifier.weight(1f).fillMaxWidth(),
                  contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 84.dp),
                  verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  items(smsItems, key = { "sms_${it.id}" }) { msg ->
                    Surface(
                      shape = RoundedCornerShape(14.dp),
                      color =
                        if (msg.type == "sent") MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                        else MaterialTheme.colorScheme.surfaceContainer,
                      modifier =
                        Modifier.fillMaxWidth()
                          .clip(RoundedCornerShape(14.dp))
                          .clickable { openSmsComposer(msg.address) },
                    ) {
                      Column(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                      ) {
                        Row(
                          modifier = Modifier.fillMaxWidth(),
                          horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                          Text(
                            text = msg.senderName.ifBlank { msg.address },
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                          )
                          Text(
                            text = "${if (msg.type == "sent") "Sent • " else ""}${msg.timeLabel}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                          )
                        }
                        Text(
                          text = msg.body,
                          style = MaterialTheme.typography.bodySmall,
                          color = MaterialTheme.colorScheme.onSurface,
                        )
                      }
                    }
                  }
                }
              }
            }
            FloatingActionButton(
              onClick = { openSmsComposer("") },
              modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp).testTag("hub_phone_compose_sms_fab"),
            ) {
              Icon(Icons.Outlined.Sms, contentDescription = stringResource(R.string.phone_send_sms))
            }
          }
        }
      }

      // Bottom Dialer NavigationBar
      NavigationBar(
        modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars),
      ) {
        NavigationBarItem(
          selected = activeTab == PhoneTab.KEYPAD,
          onClick = { activeTab = PhoneTab.KEYPAD },
          icon = { Icon(Icons.Outlined.Dialpad, contentDescription = null) },
          label = { Text(stringResource(R.string.phone_tab_keypad)) },
          modifier = Modifier.testTag("hub_phone_tab_keypad"),
        )
        NavigationBarItem(
          selected = activeTab == PhoneTab.CONTACTS,
          onClick = { activeTab = PhoneTab.CONTACTS },
          icon = { Icon(Icons.Outlined.Contacts, contentDescription = null) },
          label = { Text(stringResource(R.string.phone_tab_contacts)) },
          modifier = Modifier.testTag("hub_phone_tab_contacts"),
        )
        NavigationBarItem(
          selected = activeTab == PhoneTab.HISTORY,
          onClick = { activeTab = PhoneTab.HISTORY },
          icon = { Icon(Icons.Outlined.History, contentDescription = null) },
          label = { Text(stringResource(R.string.phone_tab_history)) },
          modifier = Modifier.testTag("hub_phone_tab_history"),
        )
        NavigationBarItem(
          selected = activeTab == PhoneTab.SMS,
          onClick = { activeTab = PhoneTab.SMS },
          icon = { Icon(Icons.Outlined.Sms, contentDescription = null) },
          label = { Text(stringResource(R.string.phone_tab_sms)) },
          modifier = Modifier.testTag("hub_phone_tab_sms"),
        )
      }
    }
  }

  if (showAddContactDialog) {
    AlertDialog(
      onDismissRequest = { showAddContactDialog = false },
      title = { Text("Add Contact") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(
            value = newContactName,
            onValueChange = { newContactName = it },
            label = { Text("Name") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
          OutlinedTextField(
            value = newContactNumber,
            onValueChange = { newContactNumber = it },
            label = { Text("Phone number") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
        }
      },
      confirmButton = {
        Button(
          onClick = {
            val (code, _) = HostPhoneManager.addContact(context, newContactName, newContactNumber)
            noticeBanner =
              if (code == 200) "Saved contact $newContactName."
              else HostPhoneManager.statusState.value.lastError.ifBlank { "Invalid contact." }
            showAddContactDialog = false
          },
          modifier = Modifier.heightIn(min = 48.dp),
        ) { Text("Save") }
      },
      dismissButton = {
        TextButton(onClick = { showAddContactDialog = false }, modifier = Modifier.heightIn(min = 48.dp)) {
          Text("Cancel")
        }
      },
    )
  }

  if (showComposeSms) {
    AlertDialog(
      onDismissRequest = { showComposeSms = false },
      title = { Text(stringResource(R.string.phone_send_sms)) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(
            value = smsRecipient,
            onValueChange = { smsRecipient = it },
            label = { Text("Recipient number") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
          OutlinedTextField(
            value = smsBody,
            onValueChange = { if (it.length <= 1000) smsBody = it },
            label = { Text("Message (${smsBody.length}/1000)") },
            minLines = 3,
            maxLines = 5,
            modifier = Modifier.fillMaxWidth(),
          )
        }
      },
      confirmButton = {
        Button(
          onClick = {
            val recipient = smsRecipient.trim()
            val body = smsBody.trim()
            if (recipient.isEmpty() || body.isEmpty()) {
              noticeBanner = "Enter recipient and message."
              return@Button
            }
            if (HostSmsManager.hasSendSmsPermission(context)) {
              scope.launch {
                val subId = HostSmsManager.resolveSubscriptionId(context, phoneStatus.selectedSimId)
                val (code, _) = withContext(Dispatchers.IO) {
                  HostSmsManager.sendSms(context, recipient, body, subId)
                }
                noticeBanner = if (code == 200) "SMS sent to $recipient." else "Failed to send SMS."
                showComposeSms = false
                smsRefreshTick++
              }
            } else {
              runCatching {
                val smsIntent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$recipient")).apply {
                  putExtra("sms_body", body)
                }
                context.startActivity(smsIntent)
              }
              showComposeSms = false
            }
          },
          modifier = Modifier.heightIn(min = 48.dp),
        ) {
          Icon(Icons.AutoMirrored.Outlined.Send, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text("Send")
        }
      },
      dismissButton = {
        TextButton(onClick = { showComposeSms = false }, modifier = Modifier.heightIn(min = 48.dp)) {
          Text("Cancel")
        }
      },
    )
  }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DialPadContent(
  dialInput: String,
  savedContacts: List<com.example.lanfilebox.HostContact>,
  simSlots: List<Pair<String, String>>,
  selectedSimId: String,
  onSelectSim: (String) -> Unit,
  onDigit: (String) -> Unit,
  onBackspace: () -> Unit,
  onClear: () -> Unit,
  onPaste: () -> Unit,
  onAddContact: () -> Unit,
  onCall: () -> Unit,
  onSms: () -> Unit,
) {
  val matchedContact =
    remember(dialInput, savedContacts) {
      val digits = dialInput.filter { it.isDigit() }
      if (digits.length < 2) null
      else savedContacts.firstOrNull { it.phoneNumber.filter { ch -> ch.isDigit() }.contains(digits) }
    }

  Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
    Column(
      modifier =
        Modifier.widthIn(max = 440.dp)
          .fillMaxWidth()
          .padding(horizontal = 20.dp, vertical = 12.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      // Optional Dual-SIM picker
      if (simSlots.size > 1) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          simSlots.forEach { (id, label) ->
            FilterChip(
              selected = id == selectedSimId,
              onClick = { onSelectSim(id) },
              label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
              modifier = Modifier.heightIn(min = 48.dp),
            )
          }
        }
      }

      // Live contact match
      if (matchedContact != null) {
        Text(
          text = "${matchedContact.name} • ${matchedContact.phoneNumber}",
          style = MaterialTheme.typography.labelLarge,
          color = MaterialTheme.colorScheme.primary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }

      // Number display row
      Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        IconButton(onClick = onPaste) {
          Icon(Icons.Outlined.ContentPaste, contentDescription = "Paste number")
        }
        Text(
          text = dialInput.ifEmpty { "Enter number" },
          style = MaterialTheme.typography.headlineMedium,
          fontWeight = FontWeight.SemiBold,
          color =
            if (dialInput.isEmpty()) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
            else MaterialTheme.colorScheme.onBackground,
          textAlign = TextAlign.Center,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f).testTag("hub_phone_display"),
        )
        Box(
          modifier =
            Modifier.size(48.dp)
              .clip(CircleShape)
              .combinedClickable(onClick = onBackspace, onLongClick = onClear),
          contentAlignment = Alignment.Center,
        ) {
          Icon(Icons.AutoMirrored.Outlined.Backspace, contentDescription = "Delete digit")
        }
      }

      // 3x4 Keypad
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        DIAL_KEYS.forEach { row ->
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
          ) {
            row.forEach { key ->
              Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier =
                  Modifier.size(72.dp)
                    .clip(CircleShape)
                    .combinedClickable(
                      onClick = { onDigit(key.main) },
                      onLongClick = { if (key.main == "0") onDigit("+") },
                    )
                    .testTag("hub_phone_key_${key.main}"),
              ) {
                Column(
                  horizontalAlignment = Alignment.CenterHorizontally,
                  verticalArrangement = Arrangement.Center,
                ) {
                  Text(
                    text = key.main,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                  )
                  if (key.sub.isNotEmpty()) {
                    Text(
                      text = key.sub,
                      fontSize = 10.sp,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                      letterSpacing = 1.sp,
                    )
                  }
                }
              }
            }
          }
        }
      }

      Spacer(modifier = Modifier.height(6.dp))

      // Call / SMS / Save actions
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        IconButton(
          onClick = onAddContact,
          enabled = dialInput.isNotBlank(),
        ) {
          Icon(Icons.Outlined.PersonAdd, contentDescription = "Save to contacts")
        }
        Button(
          onClick = onCall,
          shape = CircleShape,
          colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A), contentColor = Color.White),
          modifier = Modifier.size(68.dp).testTag("hub_phone_call_btn"),
          contentPadding = PaddingValues(0.dp),
        ) {
          Icon(Icons.Outlined.Call, contentDescription = stringResource(R.string.phone_call), modifier = Modifier.size(28.dp))
        }
        IconButton(
          onClick = onSms,
          enabled = dialInput.isNotBlank(),
        ) {
          Icon(Icons.Outlined.Sms, contentDescription = stringResource(R.string.phone_send_sms))
        }
      }
    }
  }
}

@Composable
private fun ContactRowCard(
  name: String,
  number: String,
  subtitle: String,
  onCall: () -> Unit,
  onSms: () -> Unit,
  onDelete: (() -> Unit)?,
) {
  Surface(
    shape = RoundedCornerShape(14.dp),
    color = MaterialTheme.colorScheme.surfaceContainer,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Box(
        modifier =
          Modifier.size(40.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primaryContainer),
        contentAlignment = Alignment.Center,
      ) {
        Text(
          text = name.firstOrNull()?.uppercaseChar()?.toString() ?: "?",
          fontWeight = FontWeight.Bold,
          color = MaterialTheme.colorScheme.onPrimaryContainer,
        )
      }
      Column(modifier = Modifier.weight(1f)) {
        Text(name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text("$number • $subtitle", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
      }
      IconButton(onClick = onSms) {
        Icon(Icons.Outlined.Sms, contentDescription = "SMS $name")
      }
      IconButton(onClick = onCall) {
        Icon(Icons.Outlined.Call, contentDescription = "Call $name", tint = Color(0xFF16A34A))
      }
      if (onDelete != null) {
        IconButton(onClick = onDelete) {
          Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete $name", tint = MaterialTheme.colorScheme.error)
        }
      }
    }
  }
}

@Composable
private fun CallLogRowCard(
  title: String,
  number: String,
  meta: String,
  callType: String,
  onCall: () -> Unit,
  onSms: () -> Unit,
  onCopy: () -> Unit,
) {
  Surface(
    shape = RoundedCornerShape(14.dp),
    color = MaterialTheme.colorScheme.surfaceContainer,
    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable { onCall() },
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      val (icon, tint) =
        when (callType.lowercase()) {
          "missed" -> Icons.AutoMirrored.Outlined.CallMissed to MaterialTheme.colorScheme.error
          "incoming" -> Icons.AutoMirrored.Outlined.CallReceived to Color(0xFF16A34A)
          else -> Icons.AutoMirrored.Outlined.CallMade to MaterialTheme.colorScheme.primary
        }
      Icon(icon, contentDescription = callType, tint = tint, modifier = Modifier.size(22.dp))
      Column(modifier = Modifier.weight(1f)) {
        Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text("$number • $meta", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
      }
      IconButton(onClick = onCopy) {
        Icon(Icons.Outlined.ContentCopy, contentDescription = "Copy number", modifier = Modifier.size(18.dp))
      }
      IconButton(onClick = onSms) {
        Icon(Icons.Outlined.Sms, contentDescription = "SMS", modifier = Modifier.size(18.dp))
      }
    }
  }
}

private fun parseDeviceContactsJson(raw: String): List<HostContactItem> {
  return runCatching {
    val arr = JSONObject(raw).optJSONArray("items") ?: return emptyList()
    buildList {
      for (i in 0 until arr.length()) {
        val o = arr.optJSONObject(i) ?: continue
        add(
          HostContactItem(
            id = o.optString("id"),
            name = o.optString("name"),
            number = o.optString("number"),
            label = o.optString("label"),
          )
        )
      }
    }
  }.getOrDefault(emptyList())
}

private fun parseCallLogsJson(raw: String): List<CallLogEntry> {
  return runCatching {
    val arr = JSONObject(raw).optJSONArray("items") ?: return emptyList()
    buildList {
      for (i in 0 until arr.length()) {
        val o = arr.optJSONObject(i) ?: continue
        add(
          CallLogEntry(
            id = o.optString("id"),
            name = o.optString("name"),
            number = o.optString("number"),
            type = o.optString("type"),
            dateMs = o.optLong("dateMs"),
            timeLabel = o.optString("timeLabel"),
            durationSec = o.optLong("durationSec"),
            durationLabel = o.optString("durationLabel"),
            simLabel = o.optString("simLabel"),
          )
        )
      }
    }
  }.getOrDefault(emptyList())
}

private fun parseSmsJson(raw: String): List<SmsMessageItem> {
  return runCatching {
    val arr = JSONObject(raw).optJSONArray("items") ?: return emptyList()
    buildList {
      for (i in 0 until arr.length()) {
        val o = arr.optJSONObject(i) ?: continue
        add(
          SmsMessageItem(
            id = o.optLong("id"),
            threadId = o.optLong("threadId"),
            address = o.optString("address"),
            senderName = o.optString("senderName"),
            body = o.optString("body"),
            dateMs = o.optLong("dateMs"),
            timeLabel = o.optString("timeLabel"),
            type = o.optString("type"),
            read = o.optBoolean("read", true),
            subId = o.optInt("subId", -1),
          )
        )
      }
    }
  }.getOrDefault(emptyList())
}
