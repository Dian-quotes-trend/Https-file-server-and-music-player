package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntOffsetAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.automirrored.rounded.ArrowForwardIos
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.BatteryStd
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.Casino
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Mail
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Newspaper
import androidx.compose.material.icons.outlined.Phone
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SmartToy
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material.icons.outlined.Tag
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material.icons.outlined.ViewList
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.R
import com.example.lanfilebox.hub.AppsLayoutMode
import com.example.lanfilebox.hub.MobileAppCategory
import com.example.lanfilebox.hub.MobileAppIconKey
import com.example.lanfilebox.hub.MobileAppItem
import com.example.lanfilebox.hub.MobileAppsCatalog
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

/**
 * Prominent Overview tab entry card that launches the full-screen mobile Apps home screen.
 */
@Composable
fun AppsEntryCard(
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val primary = MaterialTheme.colorScheme.primary
  val secondary = MaterialTheme.colorScheme.secondary
  ElevatedCard(
    onClick = onClick,
    shape = RoundedCornerShape(22.dp),
    colors = CardDefaults.elevatedCardColors(
      containerColor = MaterialTheme.colorScheme.surface,
    ),
    elevation = CardDefaults.elevatedCardElevation(defaultElevation = 3.dp),
    modifier = modifier
      .fillMaxWidth()
      .heightIn(min = 76.dp)
      .testTag("overview_apps_card"),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .background(
          Brush.horizontalGradient(
            listOf(
              primary.copy(alpha = 0.08f),
              secondary.copy(alpha = 0.04f),
              Color.Transparent,
            )
          )
        )
        .padding(horizontal = 16.dp, vertical = 14.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Box(
        modifier = Modifier
          .size(50.dp)
          .clip(RoundedCornerShape(16.dp))
          .background(Brush.linearGradient(listOf(primary, secondary))),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.Outlined.Apps,
          contentDescription = stringResource(R.string.cd_open_apps_launcher),
          tint = MaterialTheme.colorScheme.onPrimary,
          modifier = Modifier.size(28.dp),
        )
      }

      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = stringResource(R.string.overview_apps_card_title),
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.Bold,
          color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
          text = stringResource(R.string.overview_apps_card_subtitle),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
          val previewItems = remember {
            listOf(
              MobileAppsCatalog.coreApps[0], // Phone
              MobileAppsCatalog.coreApps[1], // WhatsApp
              MobileAppsCatalog.coreApps[3], // Files
              MobileAppsCatalog.coreApps[4], // Music
              MobileAppsCatalog.webApps[0],  // Google
            )
          }
          previewItems.forEach { item ->
            RealAppIconBadge(
              item = item,
              iconSize = 24.dp,
              elevated = false,
            )
          }
        }
      }

      Icon(
        imageVector = Icons.AutoMirrored.Rounded.ArrowForwardIos,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(16.dp),
      )
    }
  }
}

/**
 * Full-screen mobile-OS-like launcher merging all 28 LAN FileBox and HTTPS web apps
 * into a single customizable grid/list (3×3, 4×4, or List) with drag-and-drop and up/down arrow reordering.
 */
@Composable
fun MobileAppsLauncherScreen(
  serverRunning: Boolean,
  batteryPercent: Int,
  isCharging: Boolean,
  layoutMode: AppsLayoutMode,
  orderedApps: List<MobileAppItem>,
  startInEditMode: Boolean = false,
  onOrderChange: (List<String>) -> Unit,
  onResetLayout: () -> Unit,
  onLaunchApp: (MobileAppItem) -> Unit,
  onSearchWeb: (String) -> Unit,
  onClose: () -> Unit,
  dockApps: List<MobileAppItem> = MobileAppsCatalog.dockApps,
  onAddCustomWebApp: ((label: String, url: String, colorStart: Long, colorEnd: Long) -> Unit)? = null,
  onRemoveCustomApp: ((String) -> Unit)? = null,
  onToggleDockPin: ((String) -> Unit)? = null,
) {
  var editMode by remember(startInEditMode) { mutableStateOf(startInEditMode) }
  var showAddCustomDialog by remember { mutableStateOf(false) }
  var searchQuery by remember { mutableStateOf("") }

  BackHandler {
    if (showAddCustomDialog) {
      showAddCustomDialog = false
    } else if (editMode) {
      editMode = false
    } else {
      onClose()
    }
  }

  var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
  LaunchedEffect(Unit) {
    while (true) {
      nowMillis = System.currentTimeMillis()
      delay(30_000L)
    }
  }

  val timeText = remember(nowMillis) {
    SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(nowMillis))
  }
  val dateText = remember(nowMillis) {
    SimpleDateFormat("EEE, MMM d", Locale.getDefault()).format(Date(nowMillis))
  }

  val trimmedQuery = searchQuery.trim()
  val displayedApps = remember(orderedApps, trimmedQuery) {
    MobileAppsCatalog.filterApps(orderedApps, trimmedQuery)
  }
  val dockIdSet = remember(dockApps) { dockApps.map { it.id }.toSet() }
  val reorderAllowed = trimmedQuery.isEmpty()

  // Live working order while dragging so tiles smoothly spring-reflow before persisting on drop
  var workingApps by remember { mutableStateOf(orderedApps) }
  var draggingId by remember { mutableStateOf<String?>(null) }
  LaunchedEffect(orderedApps, draggingId) {
    if (draggingId == null) {
      workingApps = orderedApps
    }
  }
  val activeApps = if (reorderAllowed) workingApps else displayedApps

  val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
  val primary = MaterialTheme.colorScheme.primary
  val secondary = MaterialTheme.colorScheme.secondary

  val wallpaperBrush = remember(isDark) {
    if (isDark) {
      Brush.verticalGradient(
        colors = listOf(
          Color(0xFF0B1120),
          Color(0xFF111B33),
          Color(0xFF0F172A),
          Color(0xFF090D16),
        )
      )
    } else {
      Brush.verticalGradient(
        colors = listOf(
          Color(0xFFE0ECFF),
          Color(0xFFF1F5FF),
          Color(0xFFF8FAFC),
          Color(0xFFE2E8F0),
        )
      )
    }
  }

  val contentColor = if (isDark) Color(0xFFF8FAFC) else Color(0xFF0F172A)
  val mutedColor = if (isDark) Color(0xFFCBD5E1) else Color(0xFF475569)
  val glassSurface = if (isDark) Color(0xCC1E293B) else Color(0xD8FFFFFF)
  val glassBorder = if (isDark) Color(0x33FFFFFF) else Color(0x66FFFFFF)

  val scrollState = rememberScrollState()
  val haptic = LocalHapticFeedback.current

  val latestWorkingApps by rememberUpdatedState(workingApps)
  val latestOnOrderChange by rememberUpdatedState(onOrderChange)

  fun moveAppByDelta(appId: String, delta: Int) {
    val currentIds = latestWorkingApps.map { it.id }
    val updatedIds = MobileAppsCatalog.moveItemByOffset(currentIds, appId, delta)
    if (updatedIds != currentIds) {
      haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
      val byId = latestWorkingApps.associateBy { it.id }
      workingApps = updatedIds.mapNotNull { byId[it] }
      latestOnOrderChange(updatedIds)
    }
  }

  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(wallpaperBrush)
      .testTag("mobile_apps_launcher_screen"),
  ) {
    Box(
      modifier = Modifier
        .size(320.dp)
        .align(Alignment.TopEnd)
        .background(
          Brush.radialGradient(
            listOf(
              primary.copy(alpha = if (isDark) 0.28f else 0.20f),
              Color.Transparent,
            )
          )
        )
    )
    Box(
      modifier = Modifier
        .size(280.dp)
        .align(Alignment.BottomStart)
        .background(
          Brush.radialGradient(
            listOf(
              secondary.copy(alpha = if (isDark) 0.22f else 0.16f),
              Color.Transparent,
            )
          )
        )
    )

    Column(
      modifier = Modifier
        .fillMaxSize()
        .statusBarsPadding()
        .navigationBarsPadding(),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      // Status bar + clock + battery + close
      Row(
        modifier = Modifier
          .widthIn(max = 900.dp)
          .fillMaxWidth()
          .padding(start = 20.dp, end = 8.dp, top = 8.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = timeText,
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = contentColor,
            modifier = Modifier.testTag("launcher_clock_text"),
          )
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Text(
              text = dateText,
              style = MaterialTheme.typography.labelMedium,
              color = mutedColor,
            )
            Surface(
              shape = CircleShape,
              color = if (serverRunning) Color(0x2622C55E) else Color(0x26F59E0B),
              border = BorderStroke(
                0.75.dp,
                if (serverRunning) Color(0x8822C55E) else Color(0x88F59E0B),
              ),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
              ) {
                Box(
                  modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(if (serverRunning) Color(0xFF22C55E) else Color(0xFFF59E0B))
                )
                Text(
                  text = if (serverRunning) stringResource(R.string.status_running_short)
                  else stringResource(R.string.status_stopped_short),
                  style = MaterialTheme.typography.labelSmall,
                  fontWeight = FontWeight.SemiBold,
                  color = contentColor,
                )
              }
            }
          }
        }

        if (batteryPercent >= 0) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier.padding(end = 2.dp),
          ) {
            Icon(
              imageVector = if (isCharging) Icons.Outlined.BatteryChargingFull
              else Icons.Outlined.BatteryStd,
              contentDescription = null,
              tint = contentColor,
              modifier = Modifier.size(18.dp),
            )
            Text(
              text = "$batteryPercent%",
              style = MaterialTheme.typography.labelMedium,
              fontWeight = FontWeight.SemiBold,
              color = contentColor,
            )
          }
        }

        IconButton(
          onClick = onClose,
          modifier = Modifier.testTag("launcher_close_button"),
        ) {
          Icon(
            imageVector = Icons.Outlined.Close,
            contentDescription = stringResource(R.string.cd_close_apps_launcher),
            tint = contentColor,
          )
        }
      }

      // Frosted toolbar row: + Add App & Arrange/Done
      Row(
        modifier = Modifier
          .widthIn(max = 900.dp)
          .fillMaxWidth()
          .padding(horizontal = 16.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
      ) {
        if (onAddCustomWebApp != null) {
          Surface(
            onClick = { showAddCustomDialog = true },
            shape = RoundedCornerShape(22.dp),
            color = glassSurface,
            border = BorderStroke(1.dp, glassBorder),
            modifier = Modifier
              .heightIn(min = 48.dp)
              .testTag("launcher_add_custom_button"),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Icon(
                imageVector = Icons.Outlined.Add,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(18.dp),
              )
              Text(
                text = stringResource(R.string.apps_add_custom_action),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = contentColor,
              )
            }
          }
        }
        Surface(
          onClick = { editMode = !editMode },
          shape = RoundedCornerShape(22.dp),
          color = if (editMode) primary else glassSurface,
          border = BorderStroke(1.dp, if (editMode) primary else glassBorder),
          modifier = Modifier
            .heightIn(min = 48.dp)
            .testTag("launcher_arrange_toggle"),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Icon(
              imageVector = if (editMode) Icons.Rounded.Check else Icons.Outlined.SwapVert,
              contentDescription = null,
              tint = if (editMode) MaterialTheme.colorScheme.onPrimary else contentColor,
              modifier = Modifier.size(18.dp),
            )
            Text(
              text = if (editMode) stringResource(R.string.apps_arrange_done)
              else stringResource(R.string.apps_arrange_action),
              style = MaterialTheme.typography.labelLarge,
              fontWeight = FontWeight.SemiBold,
              color = if (editMode) MaterialTheme.colorScheme.onPrimary else contentColor,
            )
          }
        }
      }

      // Frosted search pill
      LauncherSearchPill(
        query = searchQuery,
        onQueryChange = { searchQuery = it },
        onSubmitWebSearch = { q ->
          val trimmed = q.trim()
          if (trimmed.isNotEmpty()) {
            onSearchWeb(buildGoogleSearchUrl(trimmed))
          }
        },
        containerColor = glassSurface,
        borderColor = glassBorder,
        textColor = contentColor,
        hintColor = mutedColor,
        modifier = Modifier
          .widthIn(max = 900.dp)
          .fillMaxWidth()
          .padding(horizontal = 16.dp, vertical = 6.dp),
      )

      // Arrange mode banner with Reset action
      AnimatedVisibility(
        visible = editMode,
        enter = fadeIn(),
        exit = fadeOut(),
      ) {
        Surface(
          shape = RoundedCornerShape(16.dp),
          color = primary.copy(alpha = if (isDark) 0.20f else 0.12f),
          border = BorderStroke(1.dp, primary.copy(alpha = 0.40f)),
          modifier = Modifier
            .widthIn(max = 900.dp)
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .testTag("launcher_arrange_banner"),
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(start = 14.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Text(
              text = if (reorderAllowed) stringResource(R.string.apps_arrange_hint)
              else stringResource(R.string.apps_search_reorder_paused),
              style = MaterialTheme.typography.bodySmall,
              fontWeight = FontWeight.Medium,
              color = contentColor,
              modifier = Modifier.weight(1f),
            )
            TextButton(
              onClick = {
                onResetLayout()
                editMode = false
              },
              modifier = Modifier.heightIn(min = 48.dp).testTag("launcher_reset_button"),
            ) {
              Icon(
                imageVector = Icons.Outlined.RestartAlt,
                contentDescription = null,
                tint = primary,
                modifier = Modifier.size(16.dp),
              )
              Spacer(modifier = Modifier.width(4.dp))
              Text(
                text = stringResource(R.string.apps_arrange_reset),
                color = primary,
                fontWeight = FontWeight.SemiBold,
              )
            }
          }
        }
      }

      // Unified combined apps area (3x3, 4x4, or List) with drag-and-drop & up/down arrows
      BoxWithConstraints(
        modifier = Modifier
          .weight(1f)
          .widthIn(max = 900.dp)
          .fillMaxWidth(),
      ) {
        val containerMaxWidth = maxWidth
        Column(
          modifier = Modifier
            .fillMaxSize()
            .verticalScroll(state = scrollState, enabled = draggingId == null)
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .testTag("launcher_combined_container"),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          if (trimmedQuery.isNotEmpty() && activeApps.isEmpty()) {
            Column(
              modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 32.dp),
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              Text(
                text = stringResource(R.string.apps_launcher_no_matches),
                style = MaterialTheme.typography.bodyMedium,
                color = mutedColor,
              )
              Surface(
                onClick = { onSearchWeb(buildGoogleSearchUrl(trimmedQuery)) },
                shape = RoundedCornerShape(16.dp),
                color = primary,
                modifier = Modifier
                  .heightIn(min = 48.dp)
                  .testTag("launcher_search_google_button"),
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  Icon(
                    imageVector = Icons.Outlined.Search,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(18.dp),
                  )
                  Text(
                    text = stringResource(R.string.apps_launcher_search_web_action, trimmedQuery),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onPrimary,
                  )
                }
              }
            }
          } else if (layoutMode == AppsLayoutMode.LIST) {
            CombinedAppsListView(
              apps = activeApps,
              dockIds = dockIdSet,
              editMode = editMode && reorderAllowed,
              reorderAllowed = reorderAllowed,
              draggingId = draggingId,
              glassSurface = glassSurface,
              glassBorder = glassBorder,
              labelColor = contentColor,
              mutedColor = mutedColor,
              primary = primary,
              onLaunchApp = { item ->
                if (!editMode) onLaunchApp(item)
              },
              onMoveDelta = ::moveAppByDelta,
              onToggleDockPin = onToggleDockPin,
              onRemoveCustomApp = onRemoveCustomApp,
              onDragStart = { appId ->
                if (reorderAllowed) {
                  editMode = true
                  draggingId = appId
                  haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                }
              },
              onSwapIndices = { fromIdx, toIdx ->
                val currentIds = latestWorkingApps.map { it.id }
                val updatedIds = MobileAppsCatalog.moveItem(currentIds, fromIdx, toIdx)
                if (updatedIds != currentIds) {
                  haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                  val byId = latestWorkingApps.associateBy { it.id }
                  workingApps = updatedIds.mapNotNull { byId[it] }
                }
              },
              onDragEnd = {
                if (draggingId != null) {
                  latestOnOrderChange(latestWorkingApps.map { it.id })
                  draggingId = null
                }
              },
            )
          } else {
            val is3x3 = layoutMode == AppsLayoutMode.GRID_3X3
            val columns = if (is3x3) {
              if (containerMaxWidth >= 600.dp) 4 else 3
            } else {
              if (containerMaxWidth >= 600.dp) 6 else 4
            }
            CombinedAppsGridView(
              apps = activeApps,
              dockIds = dockIdSet,
              columns = columns,
              is3x3 = is3x3,
              editMode = editMode && reorderAllowed,
              reorderAllowed = reorderAllowed,
              draggingId = draggingId,
              glassSurface = glassSurface,
              glassBorder = glassBorder,
              labelColor = contentColor,
              primary = primary,
              onLaunchApp = { item ->
                if (!editMode) onLaunchApp(item)
              },
              onMoveDelta = ::moveAppByDelta,
              onToggleDockPin = onToggleDockPin,
              onRemoveCustomApp = onRemoveCustomApp,
              onDragStart = { appId ->
                if (reorderAllowed) {
                  editMode = true
                  draggingId = appId
                  haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                }
              },
              onSwapIndices = { fromIdx, toIdx ->
                val currentIds = latestWorkingApps.map { it.id }
                val updatedIds = MobileAppsCatalog.moveItem(currentIds, fromIdx, toIdx)
                if (updatedIds != currentIds) {
                  haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                  val byId = latestWorkingApps.associateBy { it.id }
                  workingApps = updatedIds.mapNotNull { byId[it] }
                }
              },
              onDragEnd = {
                if (draggingId != null) {
                  latestOnOrderChange(latestWorkingApps.map { it.id })
                  draggingId = null
                }
              },
            )
          }

          if (trimmedQuery.isNotEmpty() && activeApps.isNotEmpty()) {
            Surface(
              onClick = { onSearchWeb(buildGoogleSearchUrl(trimmedQuery)) },
              shape = RoundedCornerShape(16.dp),
              color = glassSurface,
              border = BorderStroke(0.75.dp, glassBorder),
              modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("launcher_search_google_inline"),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                Icon(
                  imageVector = Icons.Outlined.Public,
                  contentDescription = null,
                  tint = primary,
                  modifier = Modifier.size(20.dp),
                )
                Text(
                  text = stringResource(R.string.apps_launcher_search_web_action, trimmedQuery),
                  style = MaterialTheme.typography.bodyMedium,
                  fontWeight = FontWeight.Medium,
                  color = contentColor,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }
          }
          Spacer(modifier = Modifier.height(6.dp))
        }
      }

      // Floating glass bottom dock
      Surface(
        shape = RoundedCornerShape(28.dp),
        color = glassSurface,
        border = BorderStroke(1.dp, glassBorder),
        shadowElevation = 10.dp,
        modifier = Modifier
          .widthIn(max = 520.dp)
          .fillMaxWidth()
          .padding(horizontal = 16.dp, vertical = 10.dp)
          .testTag("launcher_bottom_dock"),
      ) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 10.dp),
          horizontalArrangement = Arrangement.SpaceEvenly,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          dockApps.forEach { item ->
            DockAppIcon(
              item = item,
              iconSize = 50.dp,
              onClick = { onLaunchApp(item) },
              modifier = Modifier.weight(1f),
              testTag = "launcher_dock_${item.id}",
            )
          }
        }
      }
    }

    if (showAddCustomDialog && onAddCustomWebApp != null) {
      AddCustomWebAppDialog(
        onConfirm = { label, url, cStart, cEnd ->
          onAddCustomWebApp(label, url, cStart, cEnd)
          showAddCustomDialog = false
        },
        onDismiss = { showAddCustomDialog = false },
      )
    }
  }
}

@Composable
private fun CombinedAppsGridView(
  apps: List<MobileAppItem>,
  dockIds: Set<String>,
  columns: Int,
  is3x3: Boolean,
  editMode: Boolean,
  reorderAllowed: Boolean,
  draggingId: String?,
  glassSurface: Color,
  glassBorder: Color,
  labelColor: Color,
  primary: Color,
  onLaunchApp: (MobileAppItem) -> Unit,
  onMoveDelta: (String, Int) -> Unit,
  onToggleDockPin: ((String) -> Unit)?,
  onRemoveCustomApp: ((String) -> Unit)?,
  onDragStart: (String) -> Unit,
  onSwapIndices: (Int, Int) -> Unit,
  onDragEnd: () -> Unit,
) {
  val density = LocalDensity.current
  val hGap = 6.dp
  val vGap = if (editMode) 12.dp else 10.dp
  val iconSize = if (is3x3) 70.dp else 56.dp
  val cellHeight = when {
    is3x3 && editMode -> 140.dp
    is3x3 -> 108.dp
    editMode -> 126.dp
    else -> 94.dp
  }
  val rowCount = (apps.size + columns - 1) / columns
  val totalHeight = cellHeight * rowCount + vGap * (rowCount - 1).coerceAtLeast(0)

  var dragPointerInGrid by remember { mutableStateOf(Offset.Zero) }
  val latestApps by rememberUpdatedState(apps)
  val latestDraggingId by rememberUpdatedState(draggingId)

  BoxWithConstraints(
    modifier = Modifier
      .fillMaxWidth()
      .height(totalHeight)
      .testTag("launcher_grid_area"),
  ) {
    val hGapPx = with(density) { hGap.toPx() }
    val vGapPx = with(density) { vGap.toPx() }
    val cellWidthDp = (maxWidth - hGap * (columns - 1)) / columns
    val cellWidthPx = with(density) { cellWidthDp.toPx() }
    val cellHeightPx = with(density) { cellHeight.toPx() }
    val stepXPx = cellWidthPx + hGapPx
    val stepYPx = cellHeightPx + vGapPx

    apps.forEachIndexed { index, item ->
      key(item.id) {
        val col = index % columns
        val row = index / columns
        val restingOffset = IntOffset(
          x = (col * stepXPx).roundToInt(),
          y = (row * stepYPx).roundToInt(),
        )
        val animatedOffset by animateIntOffsetAsState(
          targetValue = restingOffset,
          animationSpec = spring(
            dampingRatio = Spring.DampingRatioLowBouncy,
            stiffness = Spring.StiffnessMediumLow,
          ),
          label = "gridTileOffset_${item.id}",
        )
        val isDragging = draggingId == item.id
        val liftScale by animateFloatAsState(
          targetValue = if (isDragging) 1.08f else 1f,
          animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
          ),
          label = "gridLiftScale_${item.id}",
        )

        val displayOffset = if (isDragging) {
          IntOffset(
            x = (dragPointerInGrid.x - cellWidthPx / 2f).roundToInt(),
            y = (dragPointerInGrid.y - cellHeightPx / 2f).roundToInt(),
          )
        } else {
          animatedOffset
        }

        Box(
          modifier = Modifier
            .zIndex(if (isDragging) 10f else 0f)
            .offset { displayOffset }
            .size(width = cellWidthDp, height = cellHeight)
            .graphicsLayer {
              scaleX = liftScale
              scaleY = liftScale
            }
            .pointerInput(item.id, reorderAllowed, columns, cellWidthPx, cellHeightPx) {
              if (!reorderAllowed) return@pointerInput
              detectDragGesturesAfterLongPress(
                onDragStart = { localStart ->
                  val curIdx = latestApps.indexOfFirst { it.id == item.id }
                  if (curIdx >= 0) {
                    val curCol = curIdx % columns
                    val curRow = curIdx / columns
                    dragPointerInGrid = Offset(
                      x = curCol * stepXPx + localStart.x,
                      y = curRow * stepYPx + localStart.y,
                    )
                    onDragStart(item.id)
                  }
                },
                onDrag = { change, dragAmount ->
                  change.consume()
                  dragPointerInGrid += dragAmount
                  val activeId = latestDraggingId ?: return@detectDragGesturesAfterLongPress
                  val curList = latestApps
                  val fromIdx = curList.indexOfFirst { it.id == activeId }
                  if (fromIdx < 0) return@detectDragGesturesAfterLongPress
                  val hoverCol = (dragPointerInGrid.x / stepXPx).toInt().coerceIn(0, columns - 1)
                  val hoverRow = (dragPointerInGrid.y / stepYPx).toInt().coerceIn(0, (curList.size - 1) / columns)
                  val toIdx = (hoverRow * columns + hoverCol).coerceIn(0, curList.lastIndex)
                  if (toIdx != fromIdx) {
                    onSwapIndices(fromIdx, toIdx)
                  }
                },
                onDragEnd = onDragEnd,
                onDragCancel = onDragEnd,
              )
            },
        ) {
          Column(
            modifier = Modifier
              .fillMaxSize()
              .clip(RoundedCornerShape(18.dp))
              .background(
                when {
                  isDragging -> primary.copy(alpha = 0.16f)
                  editMode -> glassSurface.copy(alpha = 0.35f)
                  else -> Color.Transparent
                }
              )
              .then(
                if (isDragging) {
                  Modifier.border(1.5.dp, primary, RoundedCornerShape(18.dp))
                } else if (editMode) {
                  Modifier.border(0.75.dp, glassBorder, RoundedCornerShape(18.dp))
                } else {
                  Modifier
                }
              )
              .clickable(
                enabled = !editMode,
                indication = ripple(bounded = true),
                interactionSource = remember { MutableInteractionSource() },
                role = Role.Button,
                onClick = { onLaunchApp(item) },
              )
              .padding(top = 6.dp, bottom = 4.dp, start = 2.dp, end = 2.dp)
              .testTag("launcher_app_${item.id}"),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Box(contentAlignment = Alignment.TopEnd) {
              RealAppIconBadge(
                item = item,
                iconSize = iconSize,
                elevated = isDragging,
              )
              if (editMode && onToggleDockPin != null) {
                val isPinned = item.id in dockIds
                Surface(
                  onClick = { onToggleDockPin(item.id) },
                  shape = CircleShape,
                  color = if (isPinned) primary else glassSurface,
                  border = BorderStroke(0.75.dp, if (isPinned) primary else glassBorder),
                  modifier = Modifier
                    .align(Alignment.TopStart)
                    .minimumInteractiveComponentSize()
                    .size(22.dp)
                    .testTag("launcher_pin_dock_${item.id}"),
                ) {
                  Box(contentAlignment = Alignment.Center) {
                    Icon(
                      imageVector = Icons.Outlined.PushPin,
                      contentDescription = if (isPinned) "Unpin from dock" else "Pin to dock",
                      tint = if (isPinned) Color.White else labelColor,
                      modifier = Modifier.size(12.dp),
                    )
                  }
                }
              }
              if (editMode && item.isCustom && onRemoveCustomApp != null) {
                Surface(
                  onClick = { onRemoveCustomApp(item.id) },
                  shape = CircleShape,
                  color = Color(0xFFEF4444),
                  modifier = Modifier
                    .align(Alignment.TopEnd)
                    .minimumInteractiveComponentSize()
                    .size(22.dp)
                    .testTag("launcher_remove_custom_${item.id}"),
                ) {
                  Box(contentAlignment = Alignment.Center) {
                    Icon(
                      imageVector = Icons.Outlined.Close,
                      contentDescription = "Remove ${item.label}",
                      tint = Color.White,
                      modifier = Modifier.size(12.dp),
                    )
                  }
                }
              }
            }

            Text(
              text = item.label,
              style = MaterialTheme.typography.labelSmall.copy(
                fontSize = if (is3x3) 13.sp else 11.5.sp,
                fontWeight = FontWeight.Medium,
              ),
              color = labelColor,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              textAlign = TextAlign.Center,
            )

            if (editMode) {
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                val canMoveUp = index > 0
                val canMoveDown = index < apps.lastIndex
                Surface(
                  onClick = { onMoveDelta(item.id, -1) },
                  enabled = canMoveUp,
                  shape = RoundedCornerShape(10.dp),
                  color = if (canMoveUp) glassSurface else glassSurface.copy(alpha = 0.3f),
                  border = BorderStroke(0.5.dp, glassBorder),
                  modifier = Modifier
                    .weight(1f)
                    .height(30.dp)
                    .testTag("launcher_move_up_${item.id}"),
                ) {
                  Box(contentAlignment = Alignment.Center) {
                    Icon(
                      imageVector = Icons.Rounded.KeyboardArrowUp,
                      contentDescription = stringResource(R.string.cd_apps_move_up, item.label),
                      tint = if (canMoveUp) labelColor else labelColor.copy(alpha = 0.30f),
                      modifier = Modifier.size(18.dp),
                    )
                  }
                }
                Surface(
                  onClick = { onMoveDelta(item.id, 1) },
                  enabled = canMoveDown,
                  shape = RoundedCornerShape(10.dp),
                  color = if (canMoveDown) glassSurface else glassSurface.copy(alpha = 0.3f),
                  border = BorderStroke(0.5.dp, glassBorder),
                  modifier = Modifier
                    .weight(1f)
                    .height(30.dp)
                    .testTag("launcher_move_down_${item.id}"),
                ) {
                  Box(contentAlignment = Alignment.Center) {
                    Icon(
                      imageVector = Icons.Rounded.KeyboardArrowDown,
                      contentDescription = stringResource(R.string.cd_apps_move_down, item.label),
                      tint = if (canMoveDown) labelColor else labelColor.copy(alpha = 0.30f),
                      modifier = Modifier.size(18.dp),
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
}

@Composable
private fun CombinedAppsListView(
  apps: List<MobileAppItem>,
  dockIds: Set<String>,
  editMode: Boolean,
  reorderAllowed: Boolean,
  draggingId: String?,
  glassSurface: Color,
  glassBorder: Color,
  labelColor: Color,
  mutedColor: Color,
  primary: Color,
  onLaunchApp: (MobileAppItem) -> Unit,
  onMoveDelta: (String, Int) -> Unit,
  onToggleDockPin: ((String) -> Unit)?,
  onRemoveCustomApp: ((String) -> Unit)?,
  onDragStart: (String) -> Unit,
  onSwapIndices: (Int, Int) -> Unit,
  onDragEnd: () -> Unit,
) {
  val density = LocalDensity.current
  val rowHeight = 72.dp
  val rowGap = 8.dp
  val totalHeight = rowHeight * apps.size + rowGap * (apps.size - 1).coerceAtLeast(0)

  var dragPointerY by remember { mutableStateOf(0f) }
  val latestApps by rememberUpdatedState(apps)
  val latestDraggingId by rememberUpdatedState(draggingId)

  Box(
    modifier = Modifier
      .fillMaxWidth()
      .height(totalHeight)
      .testTag("launcher_list_area"),
  ) {
    val rowHeightPx = with(density) { rowHeight.toPx() }
    val stepYPx = with(density) { (rowHeight + rowGap).toPx() }

    apps.forEachIndexed { index, item ->
      key(item.id) {
        val restingOffset = IntOffset(x = 0, y = (index * stepYPx).roundToInt())
        val animatedOffset by animateIntOffsetAsState(
          targetValue = restingOffset,
          animationSpec = spring(
            dampingRatio = Spring.DampingRatioLowBouncy,
            stiffness = Spring.StiffnessMediumLow,
          ),
          label = "listRowOffset_${item.id}",
        )
        val isDragging = draggingId == item.id
        val liftScale by animateFloatAsState(
          targetValue = if (isDragging) 1.02f else 1f,
          animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
          ),
          label = "listLiftScale_${item.id}",
        )
        val displayOffset = if (isDragging) {
          IntOffset(x = 0, y = (dragPointerY - rowHeightPx / 2f).roundToInt())
        } else {
          animatedOffset
        }

        Surface(
          shape = RoundedCornerShape(18.dp),
          color = if (isDragging) primary.copy(alpha = 0.22f) else glassSurface,
          border = BorderStroke(
            width = if (isDragging) 1.5.dp else 1.dp,
            color = if (isDragging) primary else glassBorder,
          ),
          shadowElevation = if (isDragging) 12.dp else 2.dp,
          modifier = Modifier
            .zIndex(if (isDragging) 10f else 0f)
            .offset { displayOffset }
            .fillMaxWidth()
            .height(rowHeight)
            .graphicsLayer {
              scaleX = liftScale
              scaleY = liftScale
            }
            .pointerInput(item.id, reorderAllowed, stepYPx) {
              if (!reorderAllowed) return@pointerInput
              detectDragGesturesAfterLongPress(
                onDragStart = { localStart ->
                  val curIdx = latestApps.indexOfFirst { it.id == item.id }
                  if (curIdx >= 0) {
                    dragPointerY = curIdx * stepYPx + localStart.y
                    onDragStart(item.id)
                  }
                },
                onDrag = { change, dragAmount ->
                  change.consume()
                  dragPointerY += dragAmount.y
                  val activeId = latestDraggingId ?: return@detectDragGesturesAfterLongPress
                  val curList = latestApps
                  val fromIdx = curList.indexOfFirst { it.id == activeId }
                  if (fromIdx < 0) return@detectDragGesturesAfterLongPress
                  val toIdx = (dragPointerY / stepYPx).toInt().coerceIn(0, curList.lastIndex)
                  if (toIdx != fromIdx) {
                    onSwapIndices(fromIdx, toIdx)
                  }
                },
                onDragEnd = onDragEnd,
                onDragCancel = onDragEnd,
              )
            }
            .clickable(
              enabled = !editMode,
              indication = ripple(bounded = true),
              interactionSource = remember { MutableInteractionSource() },
              role = Role.Button,
              onClick = { onLaunchApp(item) },
            )
            .testTag("launcher_app_${item.id}"),
        ) {
          Row(
            modifier = Modifier
              .fillMaxSize()
              .padding(start = 12.dp, end = if (editMode) 4.dp else 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            RealAppIconBadge(
              item = item,
              iconSize = 46.dp,
              elevated = isDragging,
            )

            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = item.label,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = labelColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Text(
                text = item.subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = mutedColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }

            if (editMode) {
              Row(verticalAlignment = Alignment.CenterVertically) {
                if (onToggleDockPin != null) {
                  val isPinned = item.id in dockIds
                  IconButton(
                    onClick = { onToggleDockPin(item.id) },
                    modifier = Modifier.testTag("launcher_pin_dock_${item.id}"),
                  ) {
                    Icon(
                      imageVector = Icons.Outlined.PushPin,
                      contentDescription = if (isPinned) "Unpin from dock" else "Pin to dock",
                      tint = if (isPinned) primary else mutedColor,
                      modifier = Modifier.size(18.dp),
                    )
                  }
                }
                if (item.isCustom && onRemoveCustomApp != null) {
                  IconButton(
                    onClick = { onRemoveCustomApp(item.id) },
                    modifier = Modifier.testTag("launcher_remove_custom_${item.id}"),
                  ) {
                    Icon(
                      imageVector = Icons.Outlined.DeleteOutline,
                      contentDescription = "Remove ${item.label}",
                      tint = Color(0xFFEF4444),
                      modifier = Modifier.size(18.dp),
                    )
                  }
                }
                IconButton(
                  onClick = { onMoveDelta(item.id, -1) },
                  enabled = index > 0,
                  modifier = Modifier.testTag("launcher_move_up_${item.id}"),
                ) {
                  Icon(
                    imageVector = Icons.Rounded.KeyboardArrowUp,
                    contentDescription = stringResource(R.string.cd_apps_move_up, item.label),
                    tint = if (index > 0) labelColor else labelColor.copy(alpha = 0.30f),
                  )
                }
                IconButton(
                  onClick = { onMoveDelta(item.id, 1) },
                  enabled = index < apps.lastIndex,
                  modifier = Modifier.testTag("launcher_move_down_${item.id}"),
                ) {
                  Icon(
                    imageVector = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = stringResource(R.string.cd_apps_move_down, item.label),
                    tint = if (index < apps.lastIndex) labelColor else labelColor.copy(alpha = 0.30f),
                  )
                }
                Icon(
                  imageVector = Icons.Rounded.DragHandle,
                  contentDescription = stringResource(R.string.cd_apps_drag_handle, item.label),
                  tint = mutedColor,
                  modifier = Modifier.padding(end = 8.dp).size(20.dp),
                )
              }
            } else {
              Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowForwardIos,
                contentDescription = null,
                tint = mutedColor.copy(alpha = 0.7f),
                modifier = Modifier.size(14.dp),
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun DockAppIcon(
  item: MobileAppItem,
  iconSize: Dp,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  testTag: String,
) {
  val interactionSource = remember { MutableInteractionSource() }
  val pressed by interactionSource.collectIsPressedAsState()
  val scale by animateFloatAsState(
    targetValue = if (pressed) 0.89f else 1f,
    animationSpec = spring(
      dampingRatio = Spring.DampingRatioMediumBouncy,
      stiffness = Spring.StiffnessMedium,
    ),
    label = "dockIconScale",
  )
  Box(
    modifier = modifier
      .scale(scale)
      .clip(RoundedCornerShape(16.dp))
      .clickable(
        interactionSource = interactionSource,
        indication = ripple(bounded = false, radius = iconSize * 0.72f),
        role = Role.Button,
        onClick = onClick,
      )
      .padding(vertical = 2.dp)
      .testTag(testTag),
    contentAlignment = Alignment.Center,
  ) {
    RealAppIconBadge(item = item, iconSize = iconSize, elevated = false)
  }
}

@Composable
private fun LauncherSearchPill(
  query: String,
  onQueryChange: (String) -> Unit,
  onSubmitWebSearch: (String) -> Unit,
  containerColor: Color,
  borderColor: Color,
  textColor: Color,
  hintColor: Color,
  modifier: Modifier = Modifier,
) {
  Surface(
    shape = RoundedCornerShape(26.dp),
    color = containerColor,
    border = BorderStroke(1.dp, borderColor),
    shadowElevation = 4.dp,
    modifier = modifier.heightIn(min = 50.dp),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(start = 16.dp, end = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Icon(
        imageVector = Icons.Outlined.Search,
        contentDescription = null,
        tint = hintColor,
        modifier = Modifier.size(20.dp),
      )
      Box(modifier = Modifier.weight(1f)) {
        if (query.isEmpty()) {
          Text(
            text = stringResource(R.string.apps_launcher_search_hint),
            style = MaterialTheme.typography.bodyMedium,
            color = hintColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
        BasicTextField(
          value = query,
          onValueChange = onQueryChange,
          singleLine = true,
          textStyle = TextStyle(
            color = textColor,
            fontSize = 15.sp,
            fontWeight = FontWeight.Normal,
          ),
          cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
          keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
          keyboardActions = KeyboardActions(onSearch = { onSubmitWebSearch(query) }),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("launcher_search_input"),
        )
      }
      if (query.isNotEmpty()) {
        IconButton(
          onClick = { onQueryChange("") },
          modifier = Modifier.testTag("launcher_search_clear"),
        ) {
          Icon(
            imageVector = Icons.Outlined.Close,
            contentDescription = "Clear search",
            tint = hintColor,
            modifier = Modifier.size(18.dp),
          )
        }
      } else {
        Spacer(modifier = Modifier.width(12.dp))
      }
    }
  }
}

private fun buildGoogleSearchUrl(query: String): String {
  val encoded = runCatching { URLEncoder.encode(query, "UTF-8") }.getOrDefault(query)
  return "https://www.google.com/search?q=$encoded"
}

internal fun iconForKey(key: MobileAppIconKey): ImageVector = when (key) {
  MobileAppIconKey.PHONE -> Icons.Outlined.Phone
  MobileAppIconKey.WHATSAPP -> Icons.Outlined.Forum
  MobileAppIconKey.MESSAGES -> Icons.AutoMirrored.Outlined.Chat
  MobileAppIconKey.FILES -> Icons.Outlined.Folder
  MobileAppIconKey.MUSIC -> Icons.Outlined.MusicNote
  MobileAppIconKey.BROWSER -> Icons.Outlined.Public
  MobileAppIconKey.HUB -> Icons.Outlined.Dns
  MobileAppIconKey.WEB_UI -> Icons.Outlined.Language
  MobileAppIconKey.CHESS -> Icons.Outlined.SportsEsports
  MobileAppIconKey.LUDO -> Icons.Outlined.Casino
  MobileAppIconKey.TOUCH -> Icons.Outlined.TouchApp
  MobileAppIconKey.SETTINGS -> Icons.Outlined.Settings
  MobileAppIconKey.GOOGLE -> Icons.Outlined.Search
  MobileAppIconKey.DRIVE -> Icons.Outlined.Cloud
  MobileAppIconKey.YOUTUBE -> Icons.Outlined.PlayArrow
  MobileAppIconKey.CHATGPT -> Icons.Outlined.SmartToy
  MobileAppIconKey.GMAIL -> Icons.Outlined.Mail
  MobileAppIconKey.MAPS -> Icons.Outlined.Map
  MobileAppIconKey.DOCS -> Icons.Outlined.Description
  MobileAppIconKey.PHOTOS -> Icons.Outlined.PhotoLibrary
  MobileAppIconKey.TRANSLATE -> Icons.Outlined.Translate
  MobileAppIconKey.WIKIPEDIA -> Icons.AutoMirrored.Outlined.MenuBook
  MobileAppIconKey.GITHUB -> Icons.Outlined.Code
  MobileAppIconKey.CALENDAR -> Icons.Outlined.CalendarToday
  MobileAppIconKey.X_SOCIAL -> Icons.Outlined.Tag
  MobileAppIconKey.NEWS -> Icons.Outlined.Newspaper
  MobileAppIconKey.SPOTIFY -> Icons.Outlined.GraphicEq
  MobileAppIconKey.GEMINI -> Icons.Outlined.AutoAwesome
  MobileAppIconKey.CUSTOM_WEB -> Icons.Outlined.Language
}

@Composable
private fun AddCustomWebAppDialog(
  onConfirm: (label: String, url: String, colorStart: Long, colorEnd: Long) -> Unit,
  onDismiss: () -> Unit,
) {
  var nameInput by remember { mutableStateOf("") }
  var urlInput by remember { mutableStateOf("") }
  var selectedSwatchIndex by remember { mutableStateOf(0) }
  val normalizedPreview = remember(urlInput) { MobileAppsCatalog.normalizeUserHttpsUrl(urlInput) }
  val swatches = MobileAppsCatalog.CUSTOM_ACCENT_SWATCHES
  val chosenSwatch = swatches[selectedSwatchIndex.coerceIn(swatches.indices)]

  AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Text(
        text = stringResource(R.string.apps_add_custom_title),
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold,
      )
    },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedTextField(
          value = nameInput,
          onValueChange = { nameInput = it.take(28) },
          label = { Text("App Name") },
          placeholder = { Text("Notion, Reddit, Docs…") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("custom_webapp_name_input"),
        )
        OutlinedTextField(
          value = urlInput,
          onValueChange = { urlInput = it.take(240) },
          label = { Text("HTTPS URL") },
          placeholder = { Text("https://notion.so") },
          singleLine = true,
          isError = urlInput.isNotBlank() && normalizedPreview == null,
          supportingText = {
            if (urlInput.isNotBlank() && normalizedPreview == null) {
              Text("Enter a valid HTTPS website address")
            } else if (normalizedPreview != null) {
              Text(normalizedPreview, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
          },
          modifier = Modifier.fillMaxWidth().testTag("custom_webapp_url_input"),
        )
        Text(
          text = "Icon Color",
          style = MaterialTheme.typography.labelMedium,
          fontWeight = FontWeight.SemiBold,
        )
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          swatches.forEachIndexed { idx, pair ->
            val selected = idx == selectedSwatchIndex
            Box(
              modifier = Modifier
                .minimumInteractiveComponentSize()
                .size(34.dp)
                .clip(CircleShape)
                .background(Brush.linearGradient(listOf(Color(pair.first), Color(pair.second))))
                .border(
                  width = if (selected) 2.5.dp else 1.dp,
                  color = if (selected) MaterialTheme.colorScheme.onSurface else Color.White.copy(alpha = 0.4f),
                  shape = CircleShape,
                )
                .clickable { selectedSwatchIndex = idx }
                .testTag("custom_webapp_swatch_$idx"),
              contentAlignment = Alignment.Center,
            ) {
              if (selected) {
                Icon(
                  imageVector = Icons.Rounded.Check,
                  contentDescription = "Selected color",
                  tint = Color.White,
                  modifier = Modifier.size(18.dp),
                )
              }
            }
          }
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          if (normalizedPreview != null) {
            onConfirm(nameInput, normalizedPreview, chosenSwatch.first, chosenSwatch.second)
          }
        },
        enabled = normalizedPreview != null,
        modifier = Modifier.heightIn(min = 48.dp).testTag("custom_webapp_save_btn"),
      ) {
        Text("Add to Apps")
      }
    },
    dismissButton = {
      TextButton(
        onClick = onDismiss,
        modifier = Modifier.heightIn(min = 48.dp),
      ) {
        Text("Cancel")
      }
    },
  )
}
