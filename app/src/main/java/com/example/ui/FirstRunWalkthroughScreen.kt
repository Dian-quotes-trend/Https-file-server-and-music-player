package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccessibilityNew
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.Sms
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.MainUiState
import com.example.R
import com.example.ServerStatus
import com.example.ui.theme.AmberAccentDark
import com.example.ui.theme.EmeraldOnline
import kotlinx.coroutines.launch

private const val WALKTHROUGH_PAGE_COUNT = 4

@Composable
fun FirstRunWalkthroughScreen(
  uiState: MainUiState,
  isReplay: Boolean,
  onRequestStorage: () -> Unit,
  onRequestNotifications: () -> Unit,
  onOpenBatterySettings: () -> Unit,
  onOpenNotificationListenerSettings: () -> Unit,
  onOpenAccessibilitySettings: () -> Unit,
  onRequestCamera: () -> Unit,
  onRequestSms: () -> Unit,
  onRequestLocation: () -> Unit,
  onCopyUrl: (String) -> Unit,
  onFinish: () -> Unit,
  onDismiss: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val pagerState = rememberPagerState(initialPage = 0, pageCount = { WALKTHROUGH_PAGE_COUNT })
  val scope = rememberCoroutineScope()
  val isLastPage = pagerState.currentPage == WALKTHROUGH_PAGE_COUNT - 1

  BackHandler {
    if (pagerState.currentPage > 0) {
      scope.launch { pagerState.animateScrollToPage(pagerState.currentPage - 1) }
    } else {
      onDismiss()
    }
  }

  Surface(
    modifier = modifier.fillMaxSize().testTag("walkthrough_screen"),
    color = MaterialTheme.colorScheme.background,
  ) {
    Box(
      modifier =
        Modifier.fillMaxSize()
          .background(
            Brush.verticalGradient(
              colors =
                listOf(
                  MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f),
                  MaterialTheme.colorScheme.background,
                  MaterialTheme.colorScheme.background,
                )
            )
          )
          .windowInsetsPadding(WindowInsets.safeDrawing),
      contentAlignment = Alignment.TopCenter,
    ) {
      Column(
        modifier = Modifier.fillMaxSize().widthIn(max = 560.dp),
      ) {
        // Header row: step counter pill + Skip
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Surface(
            shape = RoundedCornerShape(999.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
          ) {
            Text(
              text =
                stringResource(
                  R.string.walkthrough_step_format,
                  pagerState.currentPage + 1,
                  WALKTHROUGH_PAGE_COUNT,
                ),
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.primary,
              fontWeight = FontWeight.SemiBold,
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            )
          }

          TextButton(
            onClick = { if (isReplay) onDismiss() else onFinish() },
            modifier = Modifier.heightIn(min = 48.dp).testTag("walkthrough_skip_button"),
          ) {
            Text(
              text = stringResource(R.string.walkthrough_skip),
              fontWeight = FontWeight.SemiBold,
            )
          }
        }

        // Swipeable pages
        HorizontalPager(
          state = pagerState,
          modifier = Modifier.weight(1f).fillMaxWidth(),
        ) { page ->
          Column(
            modifier =
              Modifier.fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
          ) {
            when (page) {
              0 -> WalkthroughOverviewPage()
              1 ->
                WalkthroughEssentialSetupPage(
                  uiState = uiState,
                  onRequestStorage = onRequestStorage,
                  onRequestNotifications = onRequestNotifications,
                  onOpenBatterySettings = onOpenBatterySettings,
                )
              2 ->
                WalkthroughOptionalBridgesPage(
                  uiState = uiState,
                  onOpenNotificationListenerSettings = onOpenNotificationListenerSettings,
                  onOpenAccessibilitySettings = onOpenAccessibilitySettings,
                  onRequestCamera = onRequestCamera,
                  onRequestSms = onRequestSms,
                  onRequestLocation = onRequestLocation,
                )
              else ->
                WalkthroughConnectPage(
                  uiState = uiState,
                  onCopyUrl = onCopyUrl,
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
          }
        }

        // Bottom controls bar
        Surface(
          color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
          tonalElevation = 2.dp,
          modifier = Modifier.fillMaxWidth().navigationBarsPadding(),
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            // Animated pill/dot indicators
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.Center,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              repeat(WALKTHROUGH_PAGE_COUNT) { idx ->
                val selected = pagerState.currentPage == idx
                val pillWidth by
                  animateDpAsState(
                    targetValue = if (selected) 26.dp else 8.dp,
                    animationSpec = tween(220),
                    label = "indicatorWidth",
                  )
                Box(
                  modifier =
                    Modifier.padding(horizontal = 4.dp)
                      .height(8.dp)
                      .width(pillWidth)
                      .clip(CircleShape)
                      .background(
                        if (selected) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.outline
                      )
                )
              }
            }

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(12.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              if (pagerState.currentPage > 0) {
                OutlinedButton(
                  onClick = {
                    scope.launch {
                      pagerState.animateScrollToPage(pagerState.currentPage - 1)
                    }
                  },
                  modifier =
                    Modifier.weight(1f).heightIn(min = 48.dp).testTag("walkthrough_back_button"),
                ) {
                  Text(text = stringResource(R.string.walkthrough_back))
                }
              }

              Button(
                onClick = {
                  if (isLastPage) {
                    if (isReplay) onDismiss() else onFinish()
                  } else {
                    scope.launch {
                      pagerState.animateScrollToPage(pagerState.currentPage + 1)
                    }
                  }
                },
                modifier =
                  Modifier.weight(if (pagerState.currentPage > 0) 1.6f else 1f)
                    .heightIn(min = 48.dp)
                    .testTag(
                      if (isLastPage) "walkthrough_finish_button" else "walkthrough_next_button"
                    ),
              ) {
                val label =
                  when {
                    isLastPage && isReplay -> stringResource(R.string.walkthrough_done)
                    isLastPage -> stringResource(R.string.walkthrough_finish)
                    else -> stringResource(R.string.walkthrough_next)
                  }
                Text(text = label, fontWeight = FontWeight.SemiBold)
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun WalkthroughOverviewPage() {
  Spacer(modifier = Modifier.height(6.dp))
  Box(
    modifier =
      Modifier.size(64.dp)
        .clip(RoundedCornerShape(18.dp))
        .background(MaterialTheme.colorScheme.primaryContainer),
    contentAlignment = Alignment.Center,
  ) {
    Icon(
      imageVector = Icons.Outlined.Wifi,
      contentDescription = stringResource(R.string.cd_server_icon),
      tint = MaterialTheme.colorScheme.primary,
      modifier = Modifier.size(34.dp),
    )
  }

  Text(
    text = stringResource(R.string.walkthrough_page1_title),
    style = MaterialTheme.typography.headlineSmall,
    fontWeight = FontWeight.Bold,
    color = MaterialTheme.colorScheme.onBackground,
  )
  Text(
    text = stringResource(R.string.walkthrough_page1_body),
    style = MaterialTheme.typography.bodyMedium,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
  )

  Spacer(modifier = Modifier.height(4.dp))

  WalkthroughFeatureTile(
    icon = Icons.Outlined.FolderOpen,
    title = "Browse, Copy & Move Drives",
    subtitle = "Access internal folders, SD cards, and USB OTG flash drives from any browser without losing originals.",
  )
  WalkthroughFeatureTile(
    icon = Icons.Outlined.PlayCircle,
    title = "Smooth Video & Audio Streaming",
    subtitle = "HTTP Range streaming lets you seek videos and play music smoothly on modern and legacy browsers alike.",
  )
  WalkthroughFeatureTile(
    icon = Icons.Outlined.Lock,
    title = "Optional PIN Lock & Remote Hub",
    subtitle = "Protect shared Wi-Fi with a 4–12 character PIN, host audio controls, phone dialer, alerts, and camera snapshots.",
  )
}

@Composable
private fun WalkthroughEssentialSetupPage(
  uiState: MainUiState,
  onRequestStorage: () -> Unit,
  onRequestNotifications: () -> Unit,
  onOpenBatterySettings: () -> Unit,
) {
  Text(
    text = stringResource(R.string.walkthrough_page2_title),
    style = MaterialTheme.typography.headlineSmall,
    fontWeight = FontWeight.Bold,
    color = MaterialTheme.colorScheme.onBackground,
  )
  Text(
    text = stringResource(R.string.walkthrough_page2_body),
    style = MaterialTheme.typography.bodyMedium,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
  )

  WalkthroughPermissionRow(
    icon = Icons.Outlined.Storage,
    title = "All Files Access",
    subtitle = "Required to browse, copy, and move files across internal storage, SD cards, and USB OTG drives.",
    granted = uiState.storagePermissionGranted,
    isOptional = false,
    onClick = onRequestStorage,
    testTag = "walkthrough_perm_storage_btn",
  )

  WalkthroughPermissionRow(
    icon = Icons.Outlined.Notifications,
    title = "Notifications",
    subtitle = "Keeps the foreground server status banner visible with one-tap stop controls.",
    granted = uiState.notificationPermissionGranted,
    isOptional = false,
    onClick = onRequestNotifications,
    testTag = "walkthrough_perm_notifications_btn",
  )

  WalkthroughPermissionRow(
    icon = Icons.Outlined.BatteryChargingFull,
    title = "Unrestricted Battery",
    subtitle = "Prevents Android power saving from closing the server while the screen is locked.",
    granted = uiState.batteryOptimizationIgnored,
    isOptional = false,
    onClick = onOpenBatterySettings,
    testTag = "walkthrough_perm_battery_btn",
  )
}

@Composable
private fun WalkthroughOptionalBridgesPage(
  uiState: MainUiState,
  onOpenNotificationListenerSettings: () -> Unit,
  onOpenAccessibilitySettings: () -> Unit,
  onRequestCamera: () -> Unit,
  onRequestSms: () -> Unit,
  onRequestLocation: () -> Unit,
) {
  Text(
    text = stringResource(R.string.walkthrough_page3_title),
    style = MaterialTheme.typography.headlineSmall,
    fontWeight = FontWeight.Bold,
    color = MaterialTheme.colorScheme.onBackground,
  )
  Text(
    text = stringResource(R.string.walkthrough_page3_body),
    style = MaterialTheme.typography.bodyMedium,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
  )

  WalkthroughPermissionRow(
    icon = Icons.Outlined.NotificationsActive,
    title = "Notification Listener",
    subtitle = "Mirror phone alerts and quick replies in the Alerts tab.",
    granted = uiState.notificationListenerGranted,
    isOptional = true,
    onClick = onOpenNotificationListenerSettings,
    testTag = "walkthrough_perm_listener_btn",
  )

  WalkthroughPermissionRow(
    icon = Icons.Outlined.AccessibilityNew,
    title = "Accessibility Remote",
    subtitle = "Trigger Back, Home, Recents, and remote clicks from the browser.",
    granted = uiState.accessibilityEnabled,
    isOptional = true,
    onClick = onOpenAccessibilitySettings,
    testTag = "walkthrough_perm_accessibility_btn",
  )

  WalkthroughPermissionRow(
    icon = Icons.Outlined.CameraAlt,
    title = "Camera Snapshots",
    subtitle = "Enable remote camera snapshots and flashlight controls.",
    granted = uiState.cameraPermissionGranted,
    isOptional = true,
    onClick = onRequestCamera,
    testTag = "walkthrough_perm_camera_btn",
  )

  WalkthroughPermissionRow(
    icon = Icons.Outlined.Sms,
    title = "SMS Inbox & Send",
    subtitle = "Read and reply to text messages from your LAN browser.",
    granted = uiState.smsPermissionGranted,
    isOptional = true,
    onClick = onRequestSms,
    testTag = "walkthrough_perm_sms_btn",
  )

  WalkthroughPermissionRow(
    icon = Icons.Outlined.LocationOn,
    title = "GPS Location",
    subtitle = "Check host device coordinates from Diagnostics.",
    granted = uiState.locationPermissionGranted,
    isOptional = true,
    onClick = onRequestLocation,
    testTag = "walkthrough_perm_location_btn",
  )

  Surface(
    shape = RoundedCornerShape(14.dp),
    color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.6f),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(12.dp),
      horizontalArrangement = Arrangement.spacedBy(10.dp),
      verticalAlignment = Alignment.Top,
    ) {
      Icon(
        imageVector = Icons.Outlined.AutoAwesome,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
        modifier = Modifier.size(20.dp),
      )
      Text(
        text = stringResource(R.string.walkthrough_page3_ai_note),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Composable
private fun WalkthroughConnectPage(
  uiState: MainUiState,
  onCopyUrl: (String) -> Unit,
) {
  val isRunning = uiState.runtime.status == ServerStatus.RUNNING
  val url = uiState.activeDisplayUrl
  val isLoopbackOnly = url.contains("127.0.0.1") || url.contains("0.0.0.0")

  Text(
    text = stringResource(R.string.walkthrough_page4_title),
    style = MaterialTheme.typography.headlineSmall,
    fontWeight = FontWeight.Bold,
    color = MaterialTheme.colorScheme.onBackground,
  )
  Text(
    text = stringResource(R.string.walkthrough_page4_body),
    style = MaterialTheme.typography.bodyMedium,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
  )

  OutlinedCard(
    modifier = Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(18.dp),
    colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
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
        Text(
          text = "Your Server Address",
          style = MaterialTheme.typography.labelLarge,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        WalkthroughStatusBadge(
          label =
            if (isRunning) stringResource(R.string.status_running_short)
            else stringResource(R.string.status_stopped_short),
          color = if (isRunning) EmeraldOnline else AmberAccentDark,
        )
      }

      Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.background,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Text(
          text = url,
          style = MaterialTheme.typography.titleMedium.copy(fontFamily = FontFamily.Monospace),
          fontWeight = FontWeight.Bold,
          color = MaterialTheme.colorScheme.primary,
          modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
        )
      }

      FilledTonalButton(
        onClick = { onCopyUrl(url) },
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("walkthrough_copy_url_button"),
      ) {
        Icon(
          imageVector = Icons.Outlined.ContentCopy,
          contentDescription = stringResource(R.string.cd_copy_url),
          modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(text = stringResource(R.string.action_copy_url), fontWeight = FontWeight.SemiBold)
      }

      if (isLoopbackOnly) {
        Text(
          text = stringResource(R.string.walkthrough_no_lan_ip_hint),
          style = MaterialTheme.typography.bodySmall,
          color = AmberAccentDark,
        )
      }
    }
  }

  WalkthroughStepCard(
    step = "1",
    title = "Join the same Wi-Fi or Hotspot",
    subtitle = "Connect your laptop, smart TV, tablet, or second phone to the same network as this device.",
  )
  WalkthroughStepCard(
    step = "2",
    title = "Open Safari or any browser",
    subtitle = "Type the address above directly into the browser bar—no app install needed on the other device.",
  )
  WalkthroughStepCard(
    step = "3",
    title = "Lock it down on shared Wi-Fi",
    subtitle = "Visit Settings → Security anytime to require a PIN before anyone can browse or control this phone.",
  )
}

@Composable
private fun WalkthroughFeatureTile(
  icon: ImageVector,
  title: String,
  subtitle: String,
) {
  OutlinedCard(
    modifier = Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(16.dp),
    colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(14.dp),
      horizontalArrangement = Arrangement.spacedBy(12.dp),
      verticalAlignment = Alignment.Top,
    ) {
      Box(
        modifier =
          Modifier.size(40.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = icon,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(22.dp),
        )
      }
      Column(verticalArrangement = Arrangement.spacedBy(3.dp), modifier = Modifier.weight(1f)) {
        Text(
          text = title,
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.SemiBold,
          color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
          text = subtitle,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
  }
}

@Composable
private fun WalkthroughPermissionRow(
  icon: ImageVector,
  title: String,
  subtitle: String,
  granted: Boolean,
  isOptional: Boolean,
  onClick: () -> Unit,
  testTag: String,
) {
  OutlinedCard(
    modifier = Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(16.dp),
    colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface),
    border =
      BorderStroke(
        1.dp,
        if (granted) EmeraldOnline.copy(alpha = 0.45f)
        else MaterialTheme.colorScheme.outlineVariant,
      ),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier.weight(1f),
        ) {
          Icon(
            imageVector = if (granted) Icons.Outlined.CheckCircle else icon,
            contentDescription = null,
            tint = if (granted) EmeraldOnline else MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(22.dp),
          )
          Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
          )
        }
        AnimatedContent(
          targetState = granted,
          transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(140)) },
          label = "walkthroughPermBadge",
        ) { isGranted ->
          val badgeLabel =
            when {
              isGranted -> stringResource(R.string.walkthrough_status_granted)
              isOptional -> stringResource(R.string.walkthrough_status_optional)
              else -> stringResource(R.string.walkthrough_status_pending)
            }
          val badgeColor =
            when {
              isGranted -> EmeraldOnline
              isOptional -> MaterialTheme.colorScheme.onSurfaceVariant
              else -> AmberAccentDark
            }
          WalkthroughStatusBadge(label = badgeLabel, color = badgeColor)
        }
      }

      Text(
        text = subtitle,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )

      FilledTonalButton(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag(testTag),
      ) {
        Text(
          text =
            if (granted) stringResource(R.string.walkthrough_action_manage)
            else stringResource(R.string.walkthrough_action_enable),
          fontWeight = FontWeight.SemiBold,
        )
      }
    }
  }
}

@Composable
private fun WalkthroughStepCard(
  step: String,
  title: String,
  subtitle: String,
) {
  Row(
    modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
    horizontalArrangement = Arrangement.spacedBy(12.dp),
    verticalAlignment = Alignment.Top,
  ) {
    Surface(
      shape = CircleShape,
      color = MaterialTheme.colorScheme.primaryContainer,
      modifier = Modifier.size(28.dp),
    ) {
      Box(contentAlignment = Alignment.Center) {
        Text(
          text = step,
          style = MaterialTheme.typography.labelLarge,
          fontWeight = FontWeight.Bold,
          color = MaterialTheme.colorScheme.primary,
        )
      }
    }
    Column(verticalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.weight(1f)) {
      Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurface,
      )
      Text(
        text = subtitle,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Composable
private fun WalkthroughStatusBadge(
  label: String,
  color: Color,
) {
  Surface(
    shape = RoundedCornerShape(999.dp),
    color = color.copy(alpha = 0.14f),
    border = BorderStroke(1.dp, color.copy(alpha = 0.42f)),
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall,
      fontWeight = FontWeight.SemiBold,
      color = color,
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
    )
  }
}
