package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForwardIos
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Router
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.lanfilebox.hub.AndroidSettingsCategory
import com.example.lanfilebox.hub.MobileAppsCatalog

/**
 * Full-screen Android-Settings-style experience with searchable full-width category cards.
 * Tapping any category opens the live LAN FileBox settings cards supplied via [categoryItems].
 */
@Composable
fun AndroidStyleSettingsScreen(
  appVersionLabel: String,
  serverRunning: Boolean,
  onClose: () -> Unit,
  categoryItems: LazyListScope.(AndroidSettingsCategory) -> Unit,
) {
  var selectedCategoryId by rememberSaveable { mutableStateOf<String?>(null) }
  var searchQuery by rememberSaveable { mutableStateOf("") }

  val selectedCategory = remember(selectedCategoryId) {
    AndroidSettingsCategory.entries.firstOrNull { it.id == selectedCategoryId }
  }
  val filteredCategories = remember(searchQuery) {
    MobileAppsCatalog.filterSettingsCategories(searchQuery)
  }

  BackHandler {
    if (selectedCategory != null) {
      selectedCategoryId = null
    } else {
      onClose()
    }
  }

  Surface(
    color = MaterialTheme.colorScheme.background,
    modifier = Modifier
      .fillMaxSize()
      .testTag("android_style_settings_screen"),
  ) {
    Column(
      modifier = Modifier
        .fillMaxSize()
        .statusBarsPadding()
        .navigationBarsPadding(),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      // Top navigation bar
      Row(
        modifier = Modifier
          .widthIn(max = 900.dp)
          .fillMaxWidth()
          .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        IconButton(
          onClick = {
            if (selectedCategory != null) {
              selectedCategoryId = null
            } else {
              onClose()
            }
          },
          modifier = Modifier.testTag("android_settings_back_button"),
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
            contentDescription = stringResource(R.string.cd_android_settings_back),
            tint = MaterialTheme.colorScheme.onBackground,
          )
        }
        Column(modifier = Modifier.weight(1f).padding(start = 4.dp, end = 12.dp)) {
          Text(
            text = selectedCategory?.title ?: stringResource(R.string.android_settings_title),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            text = selectedCategory?.subtitle
              ?: "${stringResource(R.string.app_name)} $appVersionLabel • ${
                if (serverRunning) stringResource(R.string.status_running_short)
                else stringResource(R.string.status_stopped_short)
              }",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }

      AnimatedContent(
        targetState = selectedCategory,
        transitionSpec = {
          if (targetState != null) {
            (slideInHorizontally(tween(220)) { it / 4 } + fadeIn(tween(200))) togetherWith
              (slideOutHorizontally(tween(180)) { -it / 6 } + fadeOut(tween(140)))
          } else {
            (slideInHorizontally(tween(220)) { -it / 6 } + fadeIn(tween(200))) togetherWith
              (slideOutHorizontally(tween(180)) { it / 4 } + fadeOut(tween(140)))
          }
        },
        label = "androidSettingsNav",
        modifier = Modifier
          .weight(1f)
          .widthIn(max = 900.dp)
          .fillMaxWidth(),
      ) { category ->
        if (category == null) {
          Column(modifier = Modifier.fillMaxSize()) {
            // Android-style search bar pill
            Surface(
              shape = RoundedCornerShape(28.dp),
              color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
              border = BorderStroke(
                1.dp,
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
              ),
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .heightIn(min = 50.dp),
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
                  tint = MaterialTheme.colorScheme.onSurfaceVariant,
                  modifier = Modifier.size(20.dp),
                )
                Box(modifier = Modifier.weight(1f)) {
                  if (searchQuery.isEmpty()) {
                    Text(
                      text = stringResource(R.string.android_settings_search_hint),
                      style = MaterialTheme.typography.bodyMedium,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                  BasicTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    singleLine = true,
                    textStyle = TextStyle(
                      color = MaterialTheme.colorScheme.onSurface,
                      fontSize = 15.sp,
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    modifier = Modifier
                      .fillMaxWidth()
                      .testTag("android_settings_search_input"),
                  )
                }
                if (searchQuery.isNotEmpty()) {
                  IconButton(
                    onClick = { searchQuery = "" },
                    modifier = Modifier.testTag("android_settings_search_clear"),
                  ) {
                    Icon(
                      imageVector = Icons.Outlined.Close,
                      contentDescription = "Clear search",
                      tint = MaterialTheme.colorScheme.onSurfaceVariant,
                      modifier = Modifier.size(18.dp),
                    )
                  }
                }
              }
            }

            LazyColumn(
              modifier = Modifier
                .fillMaxSize()
                .testTag("android_settings_categories_list"),
              contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
              verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              if (filteredCategories.isEmpty()) {
                item {
                  Text(
                    text = stringResource(R.string.android_settings_no_matches),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 24.dp, horizontal = 8.dp),
                  )
                }
              } else {
                items(filteredCategories, key = { it.id }) { cat ->
                  AndroidSettingsCategoryCard(
                    category = cat,
                    onClick = { selectedCategoryId = cat.id },
                  )
                }
              }
              item {
                BrandFooter()
              }
            }
          }
        } else {
          LazyColumn(
            modifier = Modifier
              .fillMaxSize()
              .testTag("android_settings_detail_list_${category.id}"),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
          ) {
            categoryItems(category)
            item {
              BrandFooter()
            }
          }
        }
      }
    }
  }
}

@Composable
private fun AndroidSettingsCategoryCard(
  category: AndroidSettingsCategory,
  onClick: () -> Unit,
) {
  ElevatedCard(
    onClick = onClick,
    shape = RoundedCornerShape(20.dp),
    colors = CardDefaults.elevatedCardColors(
      containerColor = MaterialTheme.colorScheme.surface,
    ),
    elevation = CardDefaults.elevatedCardElevation(defaultElevation = 2.dp),
    modifier = Modifier
      .fillMaxWidth()
      .heightIn(min = 72.dp)
      .testTag("android_settings_cat_${category.id}"),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp, vertical = 14.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Box(
        modifier = Modifier
          .size(44.dp)
          .clip(CircleShape)
          .background(Color(category.iconBgColor)),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = settingsCategoryIcon(category),
          contentDescription = null,
          tint = Color.White,
          modifier = Modifier.size(22.dp),
        )
      }

      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = category.title,
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.SemiBold,
          color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
          text = category.subtitle,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
      }

      Icon(
        imageVector = Icons.AutoMirrored.Rounded.ArrowForwardIos,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
        modifier = Modifier.size(15.dp),
      )
    }
  }
}

private fun settingsCategoryIcon(category: AndroidSettingsCategory): ImageVector = when (category) {
  AndroidSettingsCategory.NETWORK_SERVER -> Icons.Outlined.Router
  AndroidSettingsCategory.CONNECTED_DEVICES -> Icons.Outlined.Devices
  AndroidSettingsCategory.AUDIO_SOUND -> Icons.Outlined.GraphicEq
  AndroidSettingsCategory.DISPLAY_THEME -> Icons.Outlined.Palette
  AndroidSettingsCategory.APPS_SHORTCUTS -> Icons.Outlined.Apps
  AndroidSettingsCategory.SECURITY_PRIVACY -> Icons.Outlined.Shield
  AndroidSettingsCategory.SYSTEM_POWER -> Icons.Outlined.BatteryChargingFull
  AndroidSettingsCategory.ACCOUNT_PRO -> Icons.Outlined.AccountCircle
  AndroidSettingsCategory.ABOUT_UPDATES -> Icons.Outlined.Info
}

/**
 * Compact full-width card inside the "Apps & shortcuts" settings category
 * for jumping straight into core LAN FileBox mini-apps.
 */
@Composable
fun SettingsQuickLaunchCard(
  onOpenApp: (com.example.lanfilebox.hub.MobileAppItem) -> Unit,
  onOpenLauncher: () -> Unit,
) {
  val items = remember {
    listOf("hub", "files", "music", "whatsapp", "browser", "chess", "ludo", "touch").mapNotNull { id ->
      MobileAppsCatalog.coreApps.firstOrNull { it.id == id }
    }
  }
  ElevatedCard(
    shape = RoundedCornerShape(20.dp),
    colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
    elevation = CardDefaults.elevatedCardElevation(defaultElevation = 2.dp),
    modifier = Modifier.fillMaxWidth().testTag("settings_quick_launch_card"),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "Built-in App Shortcuts",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
          )
          Text(
            text = "Launch any LAN FileBox tool directly or open the full Apps grid",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        androidx.compose.material3.TextButton(
          onClick = onOpenLauncher,
          modifier = Modifier.heightIn(min = 48.dp).testTag("settings_open_apps_grid_btn"),
        ) {
          Text("All Apps")
        }
      }
      items.chunked(2).forEach { pair ->
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          pair.forEach { app ->
            Surface(
              onClick = { onOpenApp(app) },
              shape = RoundedCornerShape(14.dp),
              color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
              modifier = Modifier
                .weight(1f)
                .heightIn(min = 52.dp)
                .testTag("settings_shortcut_${app.id}"),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                Box(
                  modifier = Modifier
                    .size(30.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(Color(app.badgeColorStart)),
                  contentAlignment = Alignment.Center,
                ) {
                  Icon(
                    imageVector = iconForKey(app.iconKey),
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(16.dp),
                  )
                }
                Text(
                  text = app.label,
                  style = MaterialTheme.typography.labelLarge,
                  color = MaterialTheme.colorScheme.onSurface,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }
          }
          if (pair.size == 1) {
            Box(modifier = Modifier.weight(1f))
          }
        }
      }
    }
  }
}

/**
 * Synced settings card allowing users to switch Apps launcher layout (3x3, 4x4, or List),
 * jump straight into Arrange mode, or reset layout and custom order back to defaults.
 */
@Composable
fun AppsLauncherLayoutCard(
  currentMode: com.example.lanfilebox.hub.AppsLayoutMode,
  onSelectMode: (com.example.lanfilebox.hub.AppsLayoutMode) -> Unit,
  onOpenArrangeMode: () -> Unit,
  onResetDefaults: () -> Unit,
) {
  ElevatedCard(
    shape = RoundedCornerShape(20.dp),
    colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
    elevation = CardDefaults.elevatedCardElevation(defaultElevation = 2.dp),
    modifier = Modifier.fillMaxWidth().testTag("settings_apps_layout_card"),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text = stringResource(R.string.apps_layout_card_title),
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.SemiBold,
        )
        Text(
          text = stringResource(R.string.apps_layout_card_subtitle),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        com.example.lanfilebox.hub.AppsLayoutMode.entries.forEach { mode ->
          val selected = currentMode == mode
          Surface(
            onClick = { onSelectMode(mode) },
            shape = RoundedCornerShape(14.dp),
            color = if (selected) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
            border = BorderStroke(
              1.dp,
              if (selected) MaterialTheme.colorScheme.primary
              else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
            ),
            modifier = Modifier
              .weight(1f)
              .heightIn(min = 48.dp)
              .testTag("settings_apps_layout_${mode.storageKey}"),
          ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp)) {
              Text(
                text = mode.shortLabel,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) MaterialTheme.colorScheme.onPrimary
                else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
              )
            }
          }
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        androidx.compose.material3.Button(
          onClick = onOpenArrangeMode,
          modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("settings_apps_arrange_btn"),
        ) {
          Text(stringResource(R.string.apps_layout_open_arrange))
        }
        androidx.compose.material3.OutlinedButton(
          onClick = onResetDefaults,
          modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("settings_apps_reset_btn"),
        ) {
          Text(stringResource(R.string.apps_layout_reset_default))
        }
      }
    }
  }
}


