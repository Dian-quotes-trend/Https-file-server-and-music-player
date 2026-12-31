package com.example.ui

import android.app.role.RoleManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccessibilityNew
import androidx.compose.material.icons.outlined.BubbleChart
import androidx.compose.material.icons.outlined.Dialpad
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Phone
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.FsiScheduler
import com.example.R
import com.example.ServerPreferences
import com.example.lanfilebox.hub.DialerPasscodeUtils
import com.example.lanfilebox.hub.FloatingHubBubbleManager

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FloatingHubAndDialerCard(
  onOpenOverlaySettings: () -> Unit,
  onOpenAccessibilitySettings: () -> Unit,
  onShowMessage: (String) -> Unit,
) {
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current
  val prefs = remember(context) { ServerPreferences(context) }

  var floaterEnabled by remember { mutableStateOf(prefs.isFloatingHubEnabled()) }
  var layerLabel by remember { mutableStateOf(FloatingHubBubbleManager.currentLayerLabel(context)) }
  var overlayGranted by remember { mutableStateOf(FsiScheduler.canDrawOverlays(context)) }
  var canShowBubble by remember { mutableStateOf(FloatingHubBubbleManager.canShowBubble(context)) }

  var passcodeConfigured by remember { mutableStateOf(prefs.isDialerPasscodeConfigured()) }
  var passcodeInput by remember { mutableStateOf("") }
  var passcodeError by remember { mutableStateOf<String?>(null) }

  var triggerNumberDisplay by remember { mutableStateOf(prefs.getDialerTriggerNumberDisplay()) }
  var triggerNumberInput by remember { mutableStateOf(prefs.getDialerTriggerNumberDisplay()) }
  var triggerNumberError by remember { mutableStateOf<String?>(null) }

  var alarmEnabled by remember { mutableStateOf(FsiScheduler.isAlarmEnabled(context)) }
  var snoozeEnabled by remember { mutableStateOf(FsiScheduler.isSnoozeEnabled(context)) }

  val callRedirectionSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q

  fun readCallRedirectionHeld(): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return false
    val roleManager = context.getSystemService(RoleManager::class.java) ?: return false
    return runCatching { roleManager.isRoleHeld(RoleManager.ROLE_CALL_REDIRECTION) }
      .getOrDefault(false)
  }

  var callRedirectionHeld by remember { mutableStateOf(readCallRedirectionHeld()) }

  fun refreshSystemStatus() {
    floaterEnabled = prefs.isFloatingHubEnabled()
    layerLabel = FloatingHubBubbleManager.currentLayerLabel(context)
    overlayGranted = FsiScheduler.canDrawOverlays(context)
    canShowBubble = FloatingHubBubbleManager.canShowBubble(context)
    passcodeConfigured = prefs.isDialerPasscodeConfigured()
    triggerNumberDisplay = prefs.getDialerTriggerNumberDisplay()
    alarmEnabled = FsiScheduler.isAlarmEnabled(context)
    snoozeEnabled = FsiScheduler.isSnoozeEnabled(context)
    callRedirectionHeld = readCallRedirectionHeld()
  }

  val roleLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
      refreshSystemStatus()
      if (callRedirectionHeld) {
        onShowMessage("Call Redirection enabled for dialed Hub passcodes")
      }
    }

  DisposableEffect(lifecycleOwner) {
    val observer = LifecycleEventObserver { _, event ->
      if (event == Lifecycle.Event.ON_RESUME) {
        refreshSystemStatus()
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
  }

  val invalidPasscodeMsg = stringResource(R.string.error_dialer_passcode_invalid)
  val invalidTriggerNumberMsg = stringResource(R.string.error_dialer_trigger_number_invalid)

  ElevatedCard(
    modifier = Modifier.fillMaxWidth().testTag("floating_hub_dialer_card"),
    shape = RoundedCornerShape(18.dp),
    colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Text(
        text = stringResource(R.string.section_floating_hub_dialer),
        style = MaterialTheme.typography.titleMedium,
      )

      // Floating Hub Bubble toggle row
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Icon(
          imageVector = Icons.Outlined.BubbleChart,
          contentDescription = stringResource(R.string.cd_floating_hub_icon),
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(24.dp),
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Text(
            text = stringResource(R.string.label_floating_hub_enable),
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Medium,
          )
          Text(
            text = stringResource(R.string.desc_floating_hub_enable),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        val toggleCd = stringResource(R.string.label_floating_hub_enable)
        Switch(
          checked = floaterEnabled,
          onCheckedChange = { enabled ->
            prefs.setFloatingHubEnabled(enabled)
            floaterEnabled = enabled
            FloatingHubBubbleManager.sync(context)
            refreshSystemStatus()
            onShowMessage(
              when {
                !enabled -> "Floating Hub bubble hidden"
                canShowBubble -> "Floating Hub bubble enabled"
                else -> "Grant Overlay or Accessibility Layer to show the bubble"
              },
            )
          },
          modifier =
            Modifier.testTag("floating_hub_toggle_switch").semantics { contentDescription = toggleCd },
        )
      }

      // Active overlay layer status chip
      Surface(
        shape = RoundedCornerShape(10.dp),
        color =
          if (canShowBubble) MaterialTheme.colorScheme.primaryContainer
          else MaterialTheme.colorScheme.errorContainer,
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Icon(
            imageVector = Icons.Outlined.Layers,
            contentDescription = null,
            tint =
              if (canShowBubble) MaterialTheme.colorScheme.onPrimaryContainer
              else MaterialTheme.colorScheme.onErrorContainer,
            modifier = Modifier.size(16.dp),
          )
          Text(
            text = layerLabel,
            style = MaterialTheme.typography.labelMedium,
            color =
              if (canShowBubble) MaterialTheme.colorScheme.onPrimaryContainer
              else MaterialTheme.colorScheme.onErrorContainer,
          )
        }
      }

      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        if (overlayGranted) {
          OutlinedButton(
            onClick = onOpenOverlaySettings,
            modifier = Modifier.heightIn(min = 48.dp).testTag("floating_hub_overlay_btn"),
          ) {
            Text(stringResource(R.string.action_grant_overlay))
          }
        } else {
          FilledTonalButton(
            onClick = onOpenOverlaySettings,
            modifier = Modifier.heightIn(min = 48.dp).testTag("floating_hub_overlay_btn"),
          ) {
            Text(stringResource(R.string.action_grant_overlay))
          }
        }
        OutlinedButton(
          onClick = onOpenAccessibilitySettings,
          modifier = Modifier.heightIn(min = 48.dp).testTag("floating_hub_a11y_btn"),
        ) {
          Icon(
            imageVector = Icons.Outlined.AccessibilityNew,
            contentDescription = null,
            modifier = Modifier.size(18.dp).padding(end = 2.dp),
          )
          Text(stringResource(R.string.action_a11y_layer))
        }
      }

      HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)

      // Built-in secret code readout
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Icon(
          imageVector = Icons.Outlined.Dialpad,
          contentDescription = stringResource(R.string.cd_dialer_passcode_icon),
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(24.dp).padding(top = 2.dp),
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
          Text(
            text = stringResource(R.string.label_secret_code_heading),
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Medium,
          )
          Surface(
            shape = RoundedCornerShape(8.dp),
            color = MaterialTheme.colorScheme.secondaryContainer,
          ) {
            Text(
              text = "*#*#${DialerPasscodeUtils.DEFAULT_SECRET_CODE}#*#*",
              style = MaterialTheme.typography.titleSmall.copy(fontFamily = FontFamily.Monospace),
              color = MaterialTheme.colorScheme.onSecondaryContainer,
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            )
          }
          Text(
            text = stringResource(R.string.desc_secret_code_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)

      // Configured Outgoing Call Trigger Number
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f),
          ) {
            Icon(
              imageVector = Icons.Outlined.Phone,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(20.dp),
            )
            Text(
              text = stringResource(R.string.label_dialer_trigger_number),
              style = MaterialTheme.typography.bodyMedium,
              fontWeight = FontWeight.Medium,
            )
          }
          Surface(
            shape = RoundedCornerShape(8.dp),
            color =
              if (triggerNumberDisplay.isNotBlank()) MaterialTheme.colorScheme.primaryContainer
              else MaterialTheme.colorScheme.surfaceVariant,
          ) {
            Text(
              text =
                if (triggerNumberDisplay.isNotBlank()) {
                  stringResource(R.string.status_trigger_number_set, triggerNumberDisplay)
                } else {
                  stringResource(R.string.status_trigger_number_unset)
                },
              style = MaterialTheme.typography.labelSmall,
              color =
                if (triggerNumberDisplay.isNotBlank()) MaterialTheme.colorScheme.onPrimaryContainer
                else MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            )
          }
        }

        Text(
          text = stringResource(R.string.desc_dialer_trigger_number),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        OutlinedTextField(
          value = triggerNumberInput,
          onValueChange = { raw ->
            triggerNumberInput =
              raw.filter { it.isDigit() || it == '+' || it == ' ' || it == '-' || it == '(' || it == ')' }
                .take(20)
            triggerNumberError = null
          },
          label = { Text(stringResource(R.string.hint_dialer_trigger_number)) },
          singleLine = true,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
          isError = triggerNumberError != null,
          supportingText = triggerNumberError?.let { err -> { Text(err) } },
          modifier = Modifier.fillMaxWidth().testTag("dialer_trigger_number_input"),
        )

        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Button(
            onClick = {
              if (DialerPasscodeUtils.isValidTriggerNumber(triggerNumberInput)) {
                val saved = prefs.setDialerTriggerNumber(triggerNumberInput)
                if (saved) {
                  triggerNumberDisplay = prefs.getDialerTriggerNumberDisplay()
                  triggerNumberInput = triggerNumberDisplay
                  triggerNumberError = null
                  onShowMessage("Outgoing call trigger number saved")
                } else {
                  triggerNumberError = invalidTriggerNumberMsg
                }
              } else {
                triggerNumberError = invalidTriggerNumberMsg
              }
            },
            modifier = Modifier.heightIn(min = 48.dp).testTag("dialer_trigger_number_save_btn"),
          ) {
            Text(stringResource(R.string.action_save_trigger_number))
          }

          if (triggerNumberDisplay.isNotBlank()) {
            OutlinedButton(
              onClick = {
                prefs.clearDialerTriggerNumber()
                triggerNumberDisplay = ""
                triggerNumberInput = ""
                triggerNumberError = null
                onShowMessage("Outgoing call trigger number cleared")
              },
              modifier = Modifier.heightIn(min = 48.dp).testTag("dialer_trigger_number_clear_btn"),
            ) {
              Text(stringResource(R.string.action_clear_passcode))
            }
          }
        }
      }

      HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)

      // Custom Call-Redirection Passcode
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text(
            text = stringResource(R.string.label_dialer_passcode),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
          )
          Surface(
            shape = RoundedCornerShape(8.dp),
            color =
              if (passcodeConfigured) MaterialTheme.colorScheme.primaryContainer
              else MaterialTheme.colorScheme.surfaceVariant,
          ) {
            Text(
              text =
                stringResource(
                  if (passcodeConfigured) R.string.status_passcode_set
                  else R.string.status_passcode_unset,
                ),
              style = MaterialTheme.typography.labelSmall,
              color =
                if (passcodeConfigured) MaterialTheme.colorScheme.onPrimaryContainer
                else MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            )
          }
        }

        OutlinedTextField(
          value = passcodeInput,
          onValueChange = { raw ->
            passcodeInput = raw.filter { it.isDigit() || it == ' ' || it == '-' }.take(16)
            passcodeError = null
          },
          label = { Text(stringResource(R.string.hint_dialer_passcode)) },
          singleLine = true,
          visualTransformation = PasswordVisualTransformation(),
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
          isError = passcodeError != null,
          supportingText =
            passcodeError?.let { err -> { Text(err) } },
          modifier = Modifier.fillMaxWidth().testTag("dialer_passcode_input"),
        )

        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Button(
            onClick = {
              if (DialerPasscodeUtils.isValidPasscode(passcodeInput)) {
                val saved = prefs.setDialerPasscode(passcodeInput)
                if (saved) {
                  passcodeInput = ""
                  passcodeError = null
                  passcodeConfigured = true
                  onShowMessage("Custom dialer passcode saved securely")
                } else {
                  passcodeError = invalidPasscodeMsg
                }
              } else {
                passcodeError = invalidPasscodeMsg
              }
            },
            modifier = Modifier.heightIn(min = 48.dp).testTag("dialer_passcode_save_btn"),
          ) {
            Text(stringResource(R.string.action_save_passcode))
          }

          if (passcodeConfigured) {
            OutlinedButton(
              onClick = {
                prefs.clearDialerPasscode()
                passcodeInput = ""
                passcodeError = null
                passcodeConfigured = false
                onShowMessage("Custom dialer passcode cleared")
              },
              modifier = Modifier.heightIn(min = 48.dp).testTag("dialer_passcode_clear_btn"),
            ) {
              Text(stringResource(R.string.action_clear_passcode))
            }
          }
        }
      }

      // Android 10+ Call Redirection Role
      if (callRedirectionSupported) {
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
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
                  imageVector = Icons.Outlined.Security,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.size(18.dp),
                )
                Text(
                  text = stringResource(R.string.label_call_redirection_role),
                  style = MaterialTheme.typography.bodyMedium,
                  fontWeight = FontWeight.Medium,
                )
              }
              Text(
                text =
                  stringResource(
                    if (callRedirectionHeld) R.string.status_role_granted
                    else R.string.status_role_missing,
                  ),
                style = MaterialTheme.typography.labelMedium,
                color =
                  if (callRedirectionHeld) MaterialTheme.colorScheme.primary
                  else MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            if (!callRedirectionHeld) {
              FilledTonalButton(
                onClick = {
                  if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val roleManager = context.getSystemService(RoleManager::class.java)
                    if (roleManager != null && roleManager.isRoleAvailable(RoleManager.ROLE_CALL_REDIRECTION)) {
                      runCatching {
                        val intent = roleManager.createRequestRoleIntent(RoleManager.ROLE_CALL_REDIRECTION)
                        roleLauncher.launch(intent)
                      }.onFailure {
                        onShowMessage("Call Redirection role prompt unavailable on this device")
                      }
                    } else {
                      onShowMessage("Call Redirection role is unavailable on this device")
                    }
                  }
                },
                modifier = Modifier.heightIn(min = 48.dp).testTag("call_redirection_role_btn"),
              ) {
                Text(stringResource(R.string.action_enable_call_redirection))
              }
            }
          }
        }
      } else {
        Text(
          text = stringResource(R.string.desc_call_redirection_unavailable),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }

      HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)

      // Quick Alarm & Snooze Off mode summary for Calls / Code / Floating Bar launch
      if (alarmEnabled || snoozeEnabled) {
        OutlinedButton(
          onClick = {
            FsiScheduler.disableAlarmAndSnooze(context)
            alarmEnabled = false
            snoozeEnabled = false
            onShowMessage("Alarm & Snooze turned off — launch Hub via Call, Code, or Floating Bar")
          },
          modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("manual_launch_only_btn"),
        ) {
          Text(stringResource(R.string.action_manual_launch_only))
        }
      } else {
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
          modifier = Modifier.fillMaxWidth().testTag("manual_launch_only_status"),
        ) {
          Text(
            text = stringResource(R.string.status_manual_launch_only),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
          )
        }
      }

      // Emergency safety & behavior note
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(
          imageVector = Icons.Outlined.Info,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.size(16.dp).padding(top = 2.dp),
        )
        Text(
          text = stringResource(R.string.note_emergency_dialer_limit),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
  }
}
