package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Bluetooth
import androidx.compose.material.icons.outlined.BluetoothConnected
import androidx.compose.material.icons.outlined.BluetoothSearching
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.Computer
import androidx.compose.material.icons.outlined.Contacts
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SimCard
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.lanfilebox.BtDeviceInfo
import com.example.lanfilebox.CallLogEntry
import com.example.lanfilebox.HostBluetoothStatus
import com.example.lanfilebox.HostContact
import com.example.lanfilebox.HostPhoneStatus
import com.example.lanfilebox.RecentCallEntry
import com.example.ui.theme.AmberAccent
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.RoseError

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HostPhoneDialerCard(
  phone: HostPhoneStatus,
  onRequestPhonePermissions: () -> Unit,
  onSelectSim: (String) -> Unit,
  onDialNumber: (String, String) -> Unit,
) {
  var dialInput by rememberSaveable { mutableStateOf("") }

  ElevatedCard(
    modifier = Modifier.fillMaxWidth().testTag("host_phone_card"),
    shape = RoundedCornerShape(20.dp),
    colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Icon(
            imageVector = Icons.Outlined.Call,
            contentDescription = stringResource(R.string.section_host_phone),
            tint = MaterialTheme.colorScheme.primary,
          )
          Text(
            text = stringResource(R.string.section_host_phone),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
          )
        }
        Surface(
          shape = RoundedCornerShape(999.dp),
          color =
            if (phone.callState.contains("Call", ignoreCase = true) || phone.callState == "Ringing") {
              EmeraldOnline.copy(alpha = 0.18f)
            } else {
              MaterialTheme.colorScheme.surfaceVariant
            },
        ) {
          Text(
            text = phone.callState.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color =
              if (phone.callState.contains("Call", ignoreCase = true) || phone.callState == "Ringing") {
                EmeraldOnline
              } else {
                MaterialTheme.colorScheme.onSurfaceVariant
              },
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
          )
        }
      }

      Surface(
        shape = RoundedCornerShape(12.dp),
        color = EmeraldOnline.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, EmeraldOnline.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Text(
          text = stringResource(R.string.desc_phone_audio_host),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurface,
          modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
        )
      }

      if (!phone.callPermissionGranted || !phone.readPhoneStateGranted) {
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = AmberAccent.copy(alpha = 0.14f),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = "Allow Phone access to place calls and detect SIM 1 / SIM 2.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurface,
              modifier = Modifier.weight(1f),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Button(
              onClick = onRequestPhonePermissions,
              modifier = Modifier.testTag("grant_phone_permissions_button"),
            ) {
              Text("Grant")
            }
          }
        }
      }

      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
          text = "ACTIVE SIM CARD",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          fontWeight = FontWeight.SemiBold,
        )
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
          modifier = Modifier.testTag("sim_selector_row"),
        ) {
          if (phone.simSlots.isNotEmpty()) {
            phone.simSlots.forEach { slot ->
              val selected = phone.selectedSimId == slot.id || (phone.selectedSimId.isEmpty() && slot.slotNumber == 1)
              FilterChip(
                selected = selected,
                onClick = { onSelectSim(slot.id) },
                leadingIcon = {
                  Icon(
                    imageVector = Icons.Outlined.SimCard,
                    contentDescription = slot.label,
                    modifier = Modifier.size(16.dp),
                  )
                },
                label = {
                  Text("${slot.label} (${slot.carrierName})", maxLines = 1, overflow = TextOverflow.Ellipsis)
                },
                modifier = Modifier.testTag("sim_chip_${slot.slotNumber}"),
              )
            }
          } else {
            listOf("sim_1" to "SIM 1", "sim_2" to "SIM 2").forEachIndexed { index, (simKey, label) ->
              val selected = phone.selectedSimId == simKey || (phone.selectedSimId.isEmpty() && index == 0)
              FilterChip(
                selected = selected,
                onClick = { onSelectSim(simKey) },
                leadingIcon = {
                  Icon(
                    imageVector = Icons.Outlined.SimCard,
                    contentDescription = label,
                    modifier = Modifier.size(16.dp),
                  )
                },
                label = { Text(label) },
                modifier = Modifier.testTag("sim_chip_${index + 1}"),
              )
            }
          }
        }
      }

      OutlinedTextField(
        value = dialInput,
        onValueChange = { dialInput = it },
        singleLine = true,
        label = { Text("Phone number or USSD code (*100#)") },
        placeholder = { Text("*100# or +256...") },
        keyboardOptions = KeyboardOptions(
          keyboardType = KeyboardType.Phone,
          imeAction = ImeAction.Done,
        ),
        keyboardActions = KeyboardActions(
          onDone = { onDialNumber(dialInput, phone.selectedSimId) },
        ),
        modifier = Modifier.fillMaxWidth().testTag("phone_dial_input"),
      )

      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Button(
          onClick = { onDialNumber(dialInput, phone.selectedSimId) },
          colors = ButtonDefaults.buttonColors(containerColor = EmeraldOnline),
          modifier = Modifier.testTag("phone_dial_button"),
        ) {
          Icon(
            imageVector = Icons.Outlined.Call,
            contentDescription = stringResource(R.string.action_call_now),
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(stringResource(R.string.action_call_now))
        }
        OutlinedButton(
          onClick = { dialInput = "*100#" },
          modifier = Modifier.testTag("phone_ussd_preset_button"),
        ) {
          Text("*100#")
        }
        if (dialInput.isNotEmpty()) {
          OutlinedButton(onClick = { dialInput = "" }) {
            Text("Clear")
          }
        }
      }

      val statusBannerText =
        when {
          phone.lastError.isNotBlank() -> phone.lastError
          phone.lastMessage.isNotBlank() -> phone.lastMessage
          phone.lastDialed.isNotBlank() ->
            "Last dialed: ${phone.lastDialed}" +
              if (phone.lastDialedSimLabel.isNotBlank()) " (${phone.lastDialedSimLabel})" else ""
          else -> "Ready. Numbers and USSD codes dialed here or from Web UI ring on this phone."
        }
      Text(
        text = statusBannerText,
        style = MaterialTheme.typography.bodySmall,
        color = if (phone.lastError.isNotBlank()) RoseError else MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Composable
fun HostRecentCallsCard(
  recentCalls: List<RecentCallEntry>,
  selectedSimId: String,
  onDialNumber: (String, String) -> Unit,
  onClearHistory: () -> Unit,
) {
  ElevatedCard(
    modifier = Modifier.fillMaxWidth().testTag("host_recent_calls_card"),
    shape = RoundedCornerShape(20.dp),
    colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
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
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Icon(
            imageVector = Icons.Outlined.History,
            contentDescription = stringResource(R.string.section_recent_calls),
            tint = MaterialTheme.colorScheme.primary,
          )
          Text(
            text = "${stringResource(R.string.section_recent_calls)} (${recentCalls.size})",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
          )
        }
        if (recentCalls.isNotEmpty()) {
          OutlinedButton(
            onClick = onClearHistory,
            modifier = Modifier.testTag("clear_call_history_button"),
          ) {
            Text("Clear")
          }
        }
      }

      if (recentCalls.isEmpty()) {
        Text(
          text = "No recent calls placed yet. Calls dialed here or from Web UI appear for one-tap redial.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      } else {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          recentCalls.forEachIndexed { idx, entry ->
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = entry.contactName.ifBlank { entry.number },
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                  val subtitle = buildString {
                    if (entry.contactName.isNotBlank()) {
                      append(entry.number).append(" • ")
                    }
                    append(entry.simLabel.ifBlank { "Default SIM" })
                    if (entry.timestampLabel.isNotBlank()) {
                      append(" • ").append(entry.timestampLabel)
                    }
                  }
                  Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
                IconButton(
                  onClick = { onDialNumber(entry.number, selectedSimId) },
                  modifier = Modifier.testTag("redial_button_$idx"),
                ) {
                  Icon(
                    imageVector = Icons.Outlined.Call,
                    contentDescription = "Redial ${entry.number}",
                    tint = EmeraldOnline,
                  )
                }
              }
            }
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HostTodayCallsCard(
  callLogPermissionGranted: Boolean,
  todayCallLogs: List<CallLogEntry>,
  selectedSimId: String,
  onRequestCallLogPermission: () -> Unit,
  onDialNumber: (String, String) -> Unit,
) {
  var activeFilter by rememberSaveable { mutableStateOf("all") }
  val filtered =
    if (activeFilter == "all") {
      todayCallLogs
    } else {
      todayCallLogs.filter { it.type.equals(activeFilter, ignoreCase = true) }
    }
  val missedCount = todayCallLogs.count { it.type == "missed" }
  val incomingCount = todayCallLogs.count { it.type == "incoming" }
  val outgoingCount = todayCallLogs.count { it.type == "outgoing" }

  ElevatedCard(
    modifier = Modifier.fillMaxWidth().testTag("host_today_calls_card"),
    shape = RoundedCornerShape(20.dp),
    colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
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
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Icon(
            imageVector = Icons.Outlined.History,
            contentDescription = stringResource(R.string.section_today_calls),
            tint = MaterialTheme.colorScheme.primary,
          )
          Text(
            text = "${stringResource(R.string.section_today_calls)} (${todayCallLogs.size})",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
          )
        }
      }

      if (!callLogPermissionGranted) {
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = AmberAccent.copy(alpha = 0.14f),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = "Allow Call Log access to show all of today's missed, incoming, and outgoing calls (no limit).",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurface,
              modifier = Modifier.weight(1f),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Button(
              onClick = onRequestCallLogPermission,
              modifier = Modifier.testTag("grant_call_log_button"),
            ) {
              Text("Grant")
            }
          }
        }
      } else {
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          listOf(
            "all" to "All (${todayCallLogs.size})",
            "missed" to "Missed ($missedCount)",
            "incoming" to "Incoming ($incomingCount)",
            "outgoing" to "Outgoing ($outgoingCount)",
          ).forEach { (key, label) ->
            FilterChip(
              selected = activeFilter == key,
              onClick = { activeFilter = key },
              label = { Text(label) },
              modifier = Modifier.testTag("today_call_filter_$key"),
            )
          }
        }

        if (filtered.isEmpty()) {
          Text(
            text = "No matching calls recorded today.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        } else {
          val previewItems = filtered.take(50)
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            previewItems.forEachIndexed { idx, entry ->
              val badgeColor =
                when (entry.type) {
                  "missed", "rejected", "blocked" -> RoseError
                  "incoming" -> EmeraldOnline
                  else -> MaterialTheme.colorScheme.primary
                }
              Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                modifier = Modifier.fillMaxWidth(),
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      text = entry.name.ifBlank { entry.number.ifBlank { "Unknown" } },
                      style = MaterialTheme.typography.bodyMedium,
                      fontWeight = FontWeight.SemiBold,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                      text =
                        buildString {
                          append(entry.type.uppercase())
                          if (entry.name.isNotBlank() && entry.number.isNotBlank()) {
                            append(" • ").append(entry.number)
                          }
                          if (entry.timeLabel.isNotBlank()) {
                            append(" • ").append(entry.timeLabel)
                          }
                          if (entry.durationSec > 0L) {
                            append(" • ").append(entry.durationLabel)
                          }
                        },
                      style = MaterialTheme.typography.bodySmall,
                      color = badgeColor,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                  }
                  if (entry.number.isNotBlank()) {
                    IconButton(
                      onClick = { onDialNumber(entry.number, selectedSimId) },
                      modifier = Modifier.testTag("today_call_redial_$idx"),
                    ) {
                      Icon(
                        imageVector = Icons.Outlined.Call,
                        contentDescription = "Call ${entry.number}",
                        tint = EmeraldOnline,
                      )
                    }
                  }
                }
              }
            }
            if (filtered.size > previewItems.size) {
              Text(
                text = "Showing latest ${previewItems.size} of ${filtered.size} calls on phone. Full list is available in the Web UI Phone tab.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HostContactsCard(
  contacts: List<HostContact>,
  selectedSimId: String,
  contactsPermissionGranted: Boolean = true,
  onRequestContactsPermission: () -> Unit = {},
  onAddContact: (String, String) -> Unit,
  onDeleteContact: (String) -> Unit,
  onPickSystemContact: () -> Unit,
  onDialNumber: (String, String) -> Unit,
) {
  var showAddForm by rememberSaveable { mutableStateOf(false) }
  var nameInput by rememberSaveable { mutableStateOf("") }
  var numberInput by rememberSaveable { mutableStateOf("") }

  ElevatedCard(
    modifier = Modifier.fillMaxWidth().testTag("host_contacts_card"),
    shape = RoundedCornerShape(20.dp),
    colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Icon(
            imageVector = Icons.Outlined.Contacts,
            contentDescription = "Saved Contacts",
            tint = MaterialTheme.colorScheme.primary,
          )
          Text(
            text = "Calling Contacts (${contacts.size})",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
          )
        }
      }

      if (!contactsPermissionGranted) {
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = AmberAccent.copy(alpha = 0.14f),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = "Allow Contacts access so Web UI can search your full phone directory (100 per page).",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurface,
              modifier = Modifier.weight(1f),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Button(
              onClick = onRequestContactsPermission,
              modifier = Modifier.testTag("grant_contacts_button"),
            ) {
              Text("Grant")
            }
          }
        }
      }

      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Button(
          onClick = { showAddForm = !showAddForm },
          modifier = Modifier.testTag("add_contact_toggle_button"),
        ) {
          Icon(
            imageVector = Icons.Outlined.PersonAdd,
            contentDescription = stringResource(R.string.action_add_contact),
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(stringResource(R.string.action_add_contact))
        }
        OutlinedButton(
          onClick = onPickSystemContact,
          modifier = Modifier.testTag("import_contact_button"),
        ) {
          Icon(
            imageVector = Icons.Outlined.Add,
            contentDescription = stringResource(R.string.action_import_contact),
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(4.dp))
          Text(stringResource(R.string.action_import_contact))
        }
      }

      if (showAddForm) {
        Surface(
          shape = RoundedCornerShape(14.dp),
          color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            OutlinedTextField(
              value = nameInput,
              onValueChange = { nameInput = it },
              singleLine = true,
              label = { Text("Contact Name") },
              modifier = Modifier.fillMaxWidth().testTag("contact_name_input"),
            )
            OutlinedTextField(
              value = numberInput,
              onValueChange = { numberInput = it },
              singleLine = true,
              label = { Text("Phone Number or Code") },
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
              modifier = Modifier.fillMaxWidth().testTag("contact_number_input"),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              Button(
                onClick = {
                  if (nameInput.isNotBlank() && numberInput.isNotBlank()) {
                    onAddContact(nameInput, numberInput)
                    nameInput = ""
                    numberInput = ""
                    showAddForm = false
                  }
                },
                modifier = Modifier.testTag("save_contact_button"),
              ) {
                Text("Save")
              }
              OutlinedButton(onClick = { showAddForm = false }) {
                Text("Cancel")
              }
            }
          }
        }
      }

      if (contacts.isEmpty()) {
        Text(
          text = "No contacts saved yet. Add contacts here or from your iPad Web UI.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      } else {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          contacts.forEach { contact ->
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                Box(
                  modifier =
                    Modifier.size(36.dp)
                      .clip(CircleShape)
                      .background(MaterialTheme.colorScheme.primaryContainer),
                  contentAlignment = Alignment.Center,
                ) {
                  Text(
                    text = contact.name.take(1).uppercase(),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    fontWeight = FontWeight.Bold,
                  )
                }
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = contact.name,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                  Text(
                    text = contact.phoneNumber,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
                IconButton(
                  onClick = { onDialNumber(contact.phoneNumber, selectedSimId) },
                  modifier = Modifier.testTag("dial_contact_${contact.id}"),
                ) {
                  Icon(
                    imageVector = Icons.Outlined.Call,
                    contentDescription = "Call ${contact.name}",
                    tint = EmeraldOnline,
                  )
                }
                IconButton(
                  onClick = { onDeleteContact(contact.id) },
                  modifier = Modifier.testTag("delete_contact_${contact.id}"),
                ) {
                  Icon(
                    imageVector = Icons.Outlined.Delete,
                    contentDescription = "Delete ${contact.name}",
                    tint = RoseError,
                  )
                }
              }
            }
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HostBluetoothCard(
  bt: HostBluetoothStatus,
  onRequestBtPermissions: () -> Unit,
  onEnableBt: () -> Unit,
  onToggleScan: (Boolean) -> Unit,
  onConnectDevice: (String) -> Unit,
  onOpenBtSettings: () -> Unit,
) {
  ElevatedCard(
    modifier = Modifier.fillMaxWidth().testTag("host_bluetooth_card"),
    shape = RoundedCornerShape(20.dp),
    colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Icon(
            imageVector =
              when {
                bt.scanning -> Icons.Outlined.BluetoothSearching
                bt.enabled -> Icons.Outlined.BluetoothConnected
                else -> Icons.Outlined.Bluetooth
              },
            contentDescription = stringResource(R.string.section_host_bluetooth),
            tint = MaterialTheme.colorScheme.primary,
          )
          Text(
            text = stringResource(R.string.section_host_bluetooth),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
          )
        }
        val stateLabel =
          when {
            !bt.supported -> "UNSUPPORTED"
            bt.scanning -> "SCANNING"
            bt.enabled -> "ON"
            else -> "OFF"
          }
        val stateColor =
          when {
            !bt.supported -> RoseError
            bt.scanning -> AmberAccent
            bt.enabled -> EmeraldOnline
            else -> MaterialTheme.colorScheme.onSurfaceVariant
          }
        Surface(
          shape = RoundedCornerShape(999.dp),
          color = stateColor.copy(alpha = 0.16f),
        ) {
          Text(
            text = stateLabel,
            style = MaterialTheme.typography.labelSmall,
            color = stateColor,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
          )
        }
      }

      if (!bt.permissionsGranted) {
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = AmberAccent.copy(alpha = 0.14f),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = "Grant Nearby Devices / Bluetooth access to list paired devices and scan.",
              style = MaterialTheme.typography.bodySmall,
              modifier = Modifier.weight(1f),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Button(
              onClick = onRequestBtPermissions,
              modifier = Modifier.testTag("grant_bt_permissions_button"),
            ) {
              Text("Grant")
            }
          }
        }
      }

      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Button(
          onClick = onEnableBt,
          colors =
            ButtonDefaults.buttonColors(
              containerColor =
                if (bt.enabled) MaterialTheme.colorScheme.primary else EmeraldOnline,
            ),
          modifier = Modifier.testTag("bt_enable_button"),
        ) {
          Text(if (bt.enabled) "Bluetooth ON" else stringResource(R.string.action_enable_bt))
        }
        Button(
          onClick = { onToggleScan(!bt.scanning) },
          colors =
            ButtonDefaults.buttonColors(
              containerColor = if (bt.scanning) AmberAccent else MaterialTheme.colorScheme.secondary,
            ),
          modifier = Modifier.testTag("bt_scan_button"),
        ) {
          Text(
            stringResource(
              if (bt.scanning) R.string.action_stop_scan_bt else R.string.action_scan_bt,
            )
          )
        }
        OutlinedButton(
          onClick = onOpenBtSettings,
          modifier = Modifier.testTag("bt_settings_button"),
        ) {
          Icon(
            imageVector = Icons.Outlined.Settings,
            contentDescription = stringResource(R.string.action_open_bt_settings),
            modifier = Modifier.size(16.dp),
          )
          Spacer(modifier = Modifier.width(4.dp))
          Text(stringResource(R.string.action_open_bt_settings))
        }
      }

      val noteText =
        when {
          bt.lastError.isNotBlank() -> bt.lastError
          bt.lastMessage.isNotBlank() -> bt.lastMessage
          else -> "Paired devices & nearby discovery sync automatically with the Web UI."
        }
      Text(
        text = noteText,
        style = MaterialTheme.typography.bodySmall,
        color = if (bt.lastError.isNotBlank()) RoseError else MaterialTheme.colorScheme.onSurfaceVariant,
      )

      HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)

      Text(
        text = "PAIRED DEVICES (${bt.pairedDevices.size})",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        fontWeight = FontWeight.SemiBold,
      )
      if (bt.pairedDevices.isEmpty()) {
        Text(
          text = if (bt.enabled) "No paired devices found." else "Turn Bluetooth ON to view paired devices.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      } else {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          bt.pairedDevices.forEach { dev ->
            BtDeviceRowItem(dev = dev, onConnectDevice = onConnectDevice)
          }
        }
      }

      HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)

      Text(
        text = "NEARBY AVAILABLE DEVICES (${bt.discoveredDevices.size})",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        fontWeight = FontWeight.SemiBold,
      )
      if (bt.discoveredDevices.isEmpty()) {
        Text(
          text = "Tap Scan Nearby to search surrounding Bluetooth hardware.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      } else {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          bt.discoveredDevices.forEach { dev ->
            BtDeviceRowItem(dev = dev, onConnectDevice = onConnectDevice)
          }
        }
      }
    }
  }
}

@Composable
private fun BtDeviceRowItem(
  dev: BtDeviceInfo,
  onConnectDevice: (String) -> Unit,
) {
  Surface(
    shape = RoundedCornerShape(12.dp),
    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Icon(
        imageVector = btDeviceIcon(dev.category),
        contentDescription = dev.category,
        tint = if (dev.connected) EmeraldOnline else MaterialTheme.colorScheme.primary,
      )
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = dev.name,
          style = MaterialTheme.typography.bodyMedium,
          fontWeight = FontWeight.SemiBold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        val meta = buildString {
          append(dev.address)
          if (dev.connected) append(" • Connected")
          if (dev.rssi != null) append(" • ${dev.rssi} dBm")
        }
        Text(
          text = meta,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      OutlinedButton(
        onClick = { onConnectDevice(dev.address) },
        modifier = Modifier.testTag("bt_connect_${dev.address}"),
      ) {
        Text(if (dev.connected) "Reconnect" else if (dev.paired) "Connect" else "Pair")
      }
    }
  }
}

private fun btDeviceIcon(category: String): ImageVector {
  return when (category) {
    "audio" -> Icons.Outlined.Headphones
    "phone" -> Icons.Outlined.PhoneAndroid
    "computer" -> Icons.Outlined.Computer
    else -> Icons.Outlined.Bluetooth
  }
}
