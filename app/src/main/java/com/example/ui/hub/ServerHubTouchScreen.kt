package com.example.ui.hub

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.BrightnessHigh
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.FlashlightOff
import androidx.compose.material.icons.outlined.FlashlightOn
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material.icons.outlined.KeyboardReturn
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.ScreenLockPortrait
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Vibration
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.lanfilebox.HostAccessibilityManager
import com.example.lanfilebox.HostDisplayManager
import com.example.lanfilebox.HostUtilitiesManager
import com.example.ui.mouseDragToScroll
import com.example.ui.theme.AmberAccent
import com.example.ui.theme.EmeraldOnline
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

@Composable
fun ServerHubTouchScreen(
  onBackToHub: () -> Unit,
  onOpenQuickControls: () -> Unit = {},
) {
  val context = LocalContext.current
  val view = LocalView.current
  val haptics = LocalHapticFeedback.current
  val scope = rememberCoroutineScope()
  val utilityState by HostUtilitiesManager.statusState.collectAsStateWithLifecycle()

  var bridgeReady by remember { mutableStateOf(HostAccessibilityManager.isBridgeReady(context)) }
  var displayStatus by remember { mutableStateOf(HostDisplayManager.getStatus(context)) }
  var keepScreenOn by remember { mutableStateOf(false) }
  var lastGestureLabel by remember { mutableStateOf("Ready for touch or swipe gestures") }
  var actionStatus by remember { mutableStateOf<String?>(null) }
  var targetClickText by remember { mutableStateOf("") }
  var remoteKeyboardText by remember { mutableStateOf("") }
  var remoteMode by remember { mutableStateOf(false) }
  var sensitivity by remember { mutableFloatStateOf(1.0f) }

  var padWidthPx by remember { mutableFloatStateOf(1f) }
  var padHeightPx by remember { mutableFloatStateOf(1f) }
  var activeTouchPoint by remember { mutableStateOf<Offset?>(null) }
  val trailPoints = remember { mutableStateListOf<Offset>() }

  fun copyRemoteText() {
    if (remoteKeyboardText.isBlank()) return
    runCatching {
      val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
      cm?.setPrimaryClip(ClipData.newPlainText("Remote Text", remoteKeyboardText))
      actionStatus = "Copied text to clipboard"
    }
  }

  DisposableEffect(view, keepScreenOn) {
    view.keepScreenOn = keepScreenOn
    onDispose {
      view.keepScreenOn = false
    }
  }

  LaunchedEffect(Unit) {
    HostUtilitiesManager.refreshStatus(context)
    bridgeReady = HostAccessibilityManager.isBridgeReady(context)
    displayStatus = HostDisplayManager.getStatus(context)
  }

  BackHandler { onBackToHub() }

  fun dispatchAccessibility(action: String, text: String = "") {
    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
    scope.launch {
      val (code, raw) =
        withContext(Dispatchers.IO) {
          HostAccessibilityManager.performAction(context, action, text)
        }
      bridgeReady = HostAccessibilityManager.isBridgeReady(context)
      val json = runCatching { JSONObject(raw) }.getOrNull()
      val msg =
        if (code in 200..299) {
          json?.optString("message").orEmpty().ifBlank { "Executed $action" }
        } else {
          json?.optString("error").orEmpty().ifBlank { "Enable Accessibility bridge first." }
        }
      actionStatus = msg
    }
  }

  Surface(
    modifier = Modifier.fillMaxSize().testTag("hub_touch_screen"),
    color = MaterialTheme.colorScheme.background,
  ) {
    BoxWithConstraints(
      modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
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
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
      // Top bar
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        IconButton(
          onClick = onBackToHub,
          modifier = Modifier.testTag("touch_back_btn"),
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
            contentDescription = stringResource(R.string.cd_hub_back_to_hub),
          )
        }
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = stringResource(R.string.touch_title),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
          )
          Text(
            text = lastGestureLabel,
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
        Surface(
          onClick = {
            if (!bridgeReady) {
              runCatching {
                context.startActivity(
                  Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                  },
                )
              }
            } else {
              bridgeReady = HostAccessibilityManager.isBridgeReady(context)
              actionStatus = "Remote Accessibility bridge is connected."
            }
          },
          shape = RoundedCornerShape(999.dp),
          color = (if (bridgeReady) EmeraldOnline else AmberAccent).copy(alpha = 0.16f),
          border = BorderStroke(1.dp, (if (bridgeReady) EmeraldOnline else AmberAccent).copy(alpha = 0.45f)),
          modifier = Modifier.heightIn(min = 48.dp).testTag("touch_bridge_pill"),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Icon(
              imageVector = Icons.Outlined.TouchApp,
              contentDescription = null,
              tint = if (bridgeReady) EmeraldOnline else AmberAccent,
              modifier = Modifier.size(16.dp),
            )
            Text(
              text = if (bridgeReady) stringResource(R.string.touch_bridge_ready) else stringResource(R.string.touch_bridge_setup),
              style = MaterialTheme.typography.labelMedium,
              fontWeight = FontWeight.Bold,
              color = if (bridgeReady) EmeraldOnline else AmberAccent,
            )
          }
        }
        IconButton(
          onClick = {
            bridgeReady = HostAccessibilityManager.isBridgeReady(context)
            HostUtilitiesManager.refreshStatus(context)
            displayStatus = HostDisplayManager.getStatus(context)
          },
          modifier = Modifier.testTag("touch_refresh_btn"),
        ) {
          Icon(Icons.Outlined.Refresh, contentDescription = "Refresh touch bridge status")
        }
      }

      val scrollState = rememberScrollState()
      val padPrimary = MaterialTheme.colorScheme.primary
      val padGrid = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)

      @Composable
      fun TouchPadPane(paneModifier: Modifier) {
        Column(modifier = paneModifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            FilterChip(
              selected = !remoteMode,
              onClick = { remoteMode = false },
              label = { Text(stringResource(R.string.touch_mode_local)) },
              modifier = Modifier.heightIn(min = 48.dp).testTag("touch_mode_local_chip"),
            )
            FilterChip(
              selected = remoteMode,
              onClick = {
                remoteMode = true
                if (!bridgeReady) {
                  actionStatus = "Enable Accessibility Bridge to dispatch live touch & swipe gestures."
                }
              },
              label = { Text(stringResource(R.string.touch_mode_remote)) },
              modifier = Modifier.heightIn(min = 48.dp).testTag("touch_mode_remote_chip"),
            )
          }

          Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            border = BorderStroke(
              1.5.dp,
              if (remoteMode) EmeraldOnline.copy(alpha = 0.65f)
              else MaterialTheme.colorScheme.primary.copy(alpha = 0.4f),
            ),
            modifier =
              Modifier
                .fillMaxWidth()
                .height(if (isWideScreen) 310.dp else 240.dp)
                .clip(RoundedCornerShape(24.dp))
                .testTag("touch_pad_surface"),
          ) {
            Box(
              modifier =
                Modifier
                  .fillMaxSize()
                  .pointerInput(remoteMode, sensitivity) {
                    detectTapGestures(
                      onTap = { pos ->
                        activeTouchPoint = pos
                        val pctX = ((pos.x / padWidthPx.coerceAtLeast(1f)) * 100f).toInt().coerceIn(0, 100)
                        val pctY = ((pos.y / padHeightPx.coerceAtLeast(1f)) * 100f).toInt().coerceIn(0, 100)
                        if (remoteMode) {
                          lastGestureLabel = "Remote Tap ($pctX%, $pctY%)"
                          dispatchAccessibility("tap", "$pctX,$pctY")
                        } else {
                          lastGestureLabel = "Tap ($pctX%, $pctY%)"
                          haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                      },
                      onDoubleTap = { pos ->
                        activeTouchPoint = pos
                        lastGestureLabel = "Double tap -> Back gesture"
                        dispatchAccessibility("back")
                      },
                      onLongPress = { pos ->
                        activeTouchPoint = pos
                        lastGestureLabel = "Long press -> Vibrate ping"
                        HostUtilitiesManager.vibrate(context)
                      },
                    )
                  }
                  .pointerInput(remoteMode, sensitivity) {
                    var totalDx = 0f
                    var totalDy = 0f
                    detectDragGestures(
                      onDragStart = { start ->
                        totalDx = 0f
                        totalDy = 0f
                        activeTouchPoint = start
                        trailPoints.clear()
                        trailPoints.add(start)
                      },
                      onDrag = { change, dragAmount ->
                        change.consume()
                        totalDx += dragAmount.x
                        totalDy += dragAmount.y
                        activeTouchPoint = change.position
                        if (trailPoints.size > 40) trailPoints.removeAt(0)
                        trailPoints.add(change.position)
                        lastGestureLabel = "Track Δ(${(totalDx * sensitivity).toInt()}, ${(totalDy * sensitivity).toInt()})"
                      },
                      onDragEnd = {
                        val threshold = (90f / sensitivity.coerceAtLeast(0.5f)).coerceIn(36f, 150f)
                        if (remoteMode) {
                          val normX = ((totalDx / padWidthPx.coerceAtLeast(1f)) * sensitivity).coerceIn(-1f, 1f)
                          val normY = ((totalDy / padHeightPx.coerceAtLeast(1f)) * sensitivity).coerceIn(-1f, 1f)
                          if (abs(totalDx) > threshold || abs(totalDy) > threshold) {
                            lastGestureLabel = "Remote Swipe"
                            dispatchAccessibility("swipe", "${String.format("%.2f", normX)},${String.format("%.2f", normY)}")
                          }
                        } else {
                          if (abs(totalDx) > abs(totalDy) && abs(totalDx) > threshold) {
                            if (totalDx > 0) {
                              lastGestureLabel = "Swipe Right -> Back"
                              dispatchAccessibility("back")
                            } else {
                              lastGestureLabel = "Swipe Left -> Recents"
                              dispatchAccessibility("recents")
                            }
                          } else if (abs(totalDy) > threshold) {
                            if (totalDy < 0) {
                              lastGestureLabel = "Swipe Up -> Home"
                              dispatchAccessibility("home")
                            } else {
                              lastGestureLabel = "Swipe Down -> Notifications"
                              dispatchAccessibility("notifications")
                            }
                          }
                        }
                        activeTouchPoint = null
                      },
                      onDragCancel = {
                        activeTouchPoint = null
                      },
                    )
                  },
            ) {
              Canvas(modifier = Modifier.fillMaxSize()) {
                padWidthPx = size.width
                padHeightPx = size.height
                val step = 28.dp.toPx()
                var x = step
                while (x < size.width) {
                  var y = step
                  while (y < size.height) {
                    drawCircle(color = padGrid, radius = 1.6.dp.toPx(), center = Offset(x, y))
                    y += step
                  }
                  x += step
                }
                if (trailPoints.size > 1) {
                  val path = Path().apply {
                    moveTo(trailPoints.first().x, trailPoints.first().y)
                    for (i in 1 until trailPoints.size) {
                      lineTo(trailPoints[i].x, trailPoints[i].y)
                    }
                  }
                  drawPath(
                    path = path,
                    color = (if (remoteMode) EmeraldOnline else padPrimary).copy(alpha = 0.7f),
                    style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                  )
                }
                activeTouchPoint?.let { pt ->
                  val tint = if (remoteMode) EmeraldOnline else padPrimary
                  drawCircle(color = tint.copy(alpha = 0.25f), radius = 26.dp.toPx(), center = pt)
                  drawCircle(color = tint, radius = 10.dp.toPx(), center = pt)
                }
              }
              Text(
                text =
                  if (remoteMode) "Remote Mode • Tap or drag to dispatch real gestures"
                  else stringResource(R.string.touch_pad_hint),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.align(Alignment.BottomCenter).padding(12.dp),
              )
            }
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            OutlinedButton(
              onClick = { dispatchAccessibility("scroll_up") },
              modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("touch_scroll_up_btn"),
            ) {
              Icon(Icons.Outlined.ArrowUpward, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(Modifier.width(6.dp))
              Text(stringResource(R.string.touch_scroll_up), maxLines = 1)
            }
            OutlinedButton(
              onClick = { dispatchAccessibility("scroll_down") },
              modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("touch_scroll_down_btn"),
            ) {
              Icon(Icons.Outlined.ArrowDownward, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(Modifier.width(6.dp))
              Text(stringResource(R.string.touch_scroll_down), maxLines = 1)
            }
          }

          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Text(
              text = "${stringResource(R.string.touch_sensitivity_label)}: ${String.format("%.1fx", sensitivity)}",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Slider(
              value = sensitivity,
              onValueChange = { sensitivity = it },
              valueRange = 0.5f..2.0f,
              modifier = Modifier.weight(1f).testTag("touch_sensitivity_slider"),
            )
          }
        }
      }

      @Composable
      fun ControlsPane(paneModifier: Modifier) {
        Column(modifier = paneModifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
          actionStatus?.let { msg ->
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = MaterialTheme.colorScheme.secondaryContainer,
              modifier = Modifier.fillMaxWidth().testTag("touch_status_banner"),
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
                  onClick = { actionStatus = null },
                  modifier = Modifier.heightIn(min = 48.dp),
                ) {
                  Text("OK")
                }
              }
            }
          }

          // Remote Keyboard & Text Bar
          Text(
            text = stringResource(R.string.touch_keyboard_section),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
          )
          Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier = Modifier.fillMaxWidth().padding(12.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              OutlinedTextField(
                value = remoteKeyboardText,
                onValueChange = { remoteKeyboardText = it },
                placeholder = { Text(stringResource(R.string.touch_keyboard_hint)) },
                leadingIcon = { Icon(Icons.Outlined.Keyboard, contentDescription = null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("touch_keyboard_input"),
              )
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Button(
                  onClick = { dispatchAccessibility("type", remoteKeyboardText) },
                  enabled = remoteKeyboardText.isNotEmpty(),
                  modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("touch_send_text_btn"),
                ) {
                  Text(stringResource(R.string.touch_send_text_action))
                }
                OutlinedButton(
                  onClick = { copyRemoteText() },
                  enabled = remoteKeyboardText.isNotEmpty(),
                  modifier = Modifier.heightIn(min = 48.dp).testTag("touch_copy_text_btn"),
                ) {
                  Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                  Spacer(Modifier.width(4.dp))
                  Text(stringResource(R.string.touch_paste_clipboard_action))
                }
                IconButton(
                  onClick = { dispatchAccessibility("enter") },
                  modifier = Modifier.testTag("touch_enter_btn"),
                ) {
                  Icon(Icons.Outlined.KeyboardReturn, contentDescription = "Press Enter", tint = MaterialTheme.colorScheme.primary)
                }
              }
            }
          }

          // System Navigation Actions (2x2 grid)
          Text(
            text = "NAVIGATION GESTURES",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
          )
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            TouchNavButton(
              label = "Back",
              icon = Icons.AutoMirrored.Outlined.ArrowBack,
              onClick = { dispatchAccessibility("back") },
              modifier = Modifier.weight(1f).testTag("touch_nav_back"),
            )
            TouchNavButton(
              label = "Home",
              icon = Icons.Outlined.Home,
              onClick = { dispatchAccessibility("home") },
              modifier = Modifier.weight(1f).testTag("touch_nav_home"),
            )
          }
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            TouchNavButton(
              label = "Recents",
              icon = Icons.Outlined.Apps,
              onClick = { dispatchAccessibility("recents") },
              modifier = Modifier.weight(1f).testTag("touch_nav_recents"),
            )
            TouchNavButton(
              label = "Notifications",
              icon = Icons.Outlined.Notifications,
              onClick = { dispatchAccessibility("notifications") },
              modifier = Modifier.weight(1f).testTag("touch_nav_notifications"),
            )
          }

          // Target Node Click
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            OutlinedTextField(
              value = targetClickText,
              onValueChange = { targetClickText = it },
              placeholder = { Text("Tap visible text on screen…") },
              singleLine = true,
              modifier = Modifier.weight(1f).testTag("touch_target_click_input"),
            )
            Button(
              onClick = { dispatchAccessibility("click", targetClickText) },
              enabled = targetClickText.isNotBlank(),
              modifier = Modifier.heightIn(min = 52.dp).testTag("touch_target_click_btn"),
            ) {
              Text("Tap")
            }
          }

          // Quick Touch Hardware Actions
          Text(
            text = "TOUCH HARDWARE & SCREEN",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
          )
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
          TouchHardwareButton(
            label = if (utilityState.torchOn) "Torch ON" else "Torch OFF",
            active = utilityState.torchOn,
            icon = if (utilityState.torchOn) Icons.Outlined.FlashlightOn else Icons.Outlined.FlashlightOff,
            onClick = {
              val (code, _) = HostUtilitiesManager.toggleTorch(context)
              actionStatus =
                if (code == 200) {
                  if (HostUtilitiesManager.statusState.value.torchOn) "Flashlight turned ON" else "Flashlight turned OFF"
                } else {
                  HostUtilitiesManager.statusState.value.lastError.ifBlank { "Flashlight unavailable." }
                }
            },
            modifier = Modifier.weight(1f).testTag("touch_torch_btn"),
          )
          TouchHardwareButton(
            label = "Vibrate Ping",
            active = false,
            icon = Icons.Outlined.Vibration,
            onClick = {
              HostUtilitiesManager.vibrate(context)
              actionStatus = "Triggered haptic pulse"
            },
            modifier = Modifier.weight(1f).testTag("touch_vibrate_btn"),
          )
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
          TouchHardwareButton(
            label = if (keepScreenOn) "Screen Awake" else "Wake Off",
            active = keepScreenOn,
            icon = Icons.Outlined.ScreenLockPortrait,
            onClick = {
              keepScreenOn = !keepScreenOn
              actionStatus = if (keepScreenOn) "Touch pad will keep screen awake" else "Screen awake timer restored"
            },
            modifier = Modifier.weight(1f).testTag("touch_awake_btn"),
          )
          TouchHardwareButton(
            label = "Brightness ${displayStatus.brightnessPercent}%",
            active = displayStatus.brightnessPercent >= 70,
            icon = Icons.Outlined.BrightnessHigh,
            onClick = {
              val nextPct = when {
                displayStatus.brightnessPercent < 40 -> 50
                displayStatus.brightnessPercent < 80 -> 85
                else -> 25
              }
              val (code, _) = HostDisplayManager.setBrightness(context, nextPct, auto = false)
              displayStatus = HostDisplayManager.getStatus(context)
              if (code != 200) {
                actionStatus = "Allow Modify System Settings in Quick Controls to adjust brightness."
              }
            },
            modifier = Modifier.weight(1f).testTag("touch_brightness_btn"),
          )
        }

          OutlinedButton(
            onClick = onOpenQuickControls,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("touch_open_quick_controls_btn"),
          ) {
            Icon(Icons.Outlined.Tune, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.touch_quick_controls_action))
          }
        }
      }

      if (isWideScreen) {
        Row(
          modifier = Modifier.weight(1f).fillMaxWidth().testTag("touch_split_layout"),
          horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
          TouchPadPane(Modifier.weight(1.05f).fillMaxSize())
          ControlsPane(Modifier.weight(0.95f).fillMaxSize().mouseDragToScroll(scrollState).verticalScroll(scrollState))
        }
      } else {
        Column(
          modifier = Modifier.weight(1f).fillMaxWidth().mouseDragToScroll(scrollState).verticalScroll(scrollState),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          TouchPadPane(Modifier.fillMaxWidth())
          ControlsPane(Modifier.fillMaxWidth())
        }
      }
      }
    }
  }
}

@Composable
private fun TouchNavButton(
  label: String,
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    onClick = onClick,
    shape = RoundedCornerShape(16.dp),
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = modifier.heightIn(min = 56.dp),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Icon(icon, contentDescription = label, tint = MaterialTheme.colorScheme.primary)
      Text(label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
    }
  }
}

@Composable
private fun TouchHardwareButton(
  label: String,
  active: Boolean,
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    onClick = onClick,
    shape = RoundedCornerShape(16.dp),
    color =
      if (active) MaterialTheme.colorScheme.primaryContainer
      else MaterialTheme.colorScheme.surfaceContainerLow,
    border =
      BorderStroke(
        1.dp,
        if (active) MaterialTheme.colorScheme.primary
        else MaterialTheme.colorScheme.outlineVariant,
      ),
    modifier = modifier.heightIn(min = 56.dp),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Icon(
        icon,
        contentDescription = label,
        tint = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Text(
        text = label,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}
