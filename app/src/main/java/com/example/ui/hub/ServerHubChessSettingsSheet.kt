package com.example.ui.hub

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.lanfilebox.hub.ChessAppSettings
import com.example.lanfilebox.hub.ChessBoardTheme
import com.example.lanfilebox.hub.ChessColorChoice
import com.example.lanfilebox.hub.ChessDifficulty
import com.example.lanfilebox.hub.ChessTimeControl

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ServerHubChessSettingsSheet(
  settings: ChessAppSettings,
  onUpdateSettings: (ChessAppSettings, restartNeeded: Boolean) -> Unit,
  onDismiss: () -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = MaterialTheme.colorScheme.surface,
    contentColor = MaterialTheme.colorScheme.onSurface,
    modifier = Modifier.testTag("chess_settings_sheet"),
  ) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 18.dp)
          .padding(bottom = 26.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = stringResource(R.string.chess_settings_title),
          style = MaterialTheme.typography.titleLarge,
          fontWeight = FontWeight.Bold,
        )
        TextButton(
          onClick = onDismiss,
          modifier = Modifier.heightIn(min = 48.dp).testTag("chess_settings_done_button"),
        ) {
          Text(stringResource(R.string.chess_settings_done))
        }
      }

      // Difficulty & Target Strength Slider (unverified target estimate until benchmark-calibrated)
      SettingsSectionLabel(
        "AI Target Strength — ${settings.aiElo} est. (${settings.difficulty.label})",
      )
      Text(
        text = "Estimated target band only — not a verified or measured Elo rating.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        ChessDifficulty.entries.forEach { diff ->
          FilterChip(
            selected = settings.difficulty == diff,
            onClick = {
              onUpdateSettings(settings.copy(difficulty = diff, aiElo = diff.approxElo), false)
            },
            label = { Text("${diff.label} (~${diff.approxElo})") },
            modifier = Modifier.heightIn(min = 48.dp).testTag("chess_setting_diff_${diff.id}"),
            colors =
              FilterChipDefaults.filterChipColors(
                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                selectedLabelColor = MaterialTheme.colorScheme.primary,
              ),
          )
        }
      }
      androidx.compose.material3.Slider(
        value = settings.aiElo.toFloat().coerceIn(300f, 2400f),
        onValueChange = { newElo ->
          val snapped = (Math.round(newElo / 50f) * 50).coerceIn(300, 2400)
          val matchedDiff = ChessDifficulty.fromTargetElo(snapped)
          onUpdateSettings(settings.copy(aiElo = snapped, difficulty = matchedDiff), false)
        },
        valueRange = 300f..2400f,
        steps = 41,
        modifier = Modifier.fillMaxWidth().testTag("chess_elo_slider"),
      )

      // Play As (White / Black / Random)
      SettingsSectionLabel(stringResource(R.string.chess_play_as_label))
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        ChessColorChoice.entries.forEach { choice ->
          FilterChip(
            selected = settings.colorChoice == choice,
            onClick = { onUpdateSettings(settings.copy(colorChoice = choice), true) },
            label = { Text(choice.label) },
            modifier = Modifier.heightIn(min = 48.dp).testTag("chess_setting_color_${choice.id}"),
            colors =
              FilterChipDefaults.filterChipColors(
                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                selectedLabelColor = MaterialTheme.colorScheme.primary,
              ),
          )
        }
      }

      // Board Theme (with swatch previews; Midnight Slate stays default)
      SettingsSectionLabel(stringResource(R.string.chess_board_theme_label))
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        ChessBoardTheme.entries.forEach { theme ->
          val selected = settings.boardTheme == theme
          val lightColor =
            if (theme.usesAppThemeColors) MaterialTheme.colorScheme.surfaceVariant
            else Color(theme.lightSquareHex)
          val darkColor =
            if (theme.usesAppThemeColors) MaterialTheme.colorScheme.surface
            else Color(theme.darkSquareHex)
          Surface(
            modifier =
              Modifier.heightIn(min = 48.dp)
                .clip(RoundedCornerShape(12.dp))
                .clickable { onUpdateSettings(settings.copy(boardTheme = theme), false) }
                .testTag("chess_theme_${theme.id}"),
            shape = RoundedCornerShape(12.dp),
            color =
              if (selected) MaterialTheme.colorScheme.primaryContainer
              else MaterialTheme.colorScheme.surfaceContainerHigh,
            border =
              BorderStroke(
                width = if (selected) 1.5.dp else 1.dp,
                color =
                  if (selected) MaterialTheme.colorScheme.primary
                  else MaterialTheme.colorScheme.outline.copy(alpha = 0.65f),
              ),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Row(
                modifier =
                  Modifier.size(28.dp, 16.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f), RoundedCornerShape(4.dp)),
              ) {
                Box(modifier = Modifier.weight(1f).height(16.dp).background(lightColor))
                Box(modifier = Modifier.weight(1f).height(16.dp).background(darkColor))
              }
              Text(
                text = theme.label,
                style = MaterialTheme.typography.labelLarge,
                color =
                  if (selected) MaterialTheme.colorScheme.primary
                  else MaterialTheme.colorScheme.onSurface,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
              )
            }
          }
        }
      }

      // Time Control
      SettingsSectionLabel(stringResource(R.string.chess_time_control_label))
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        ChessTimeControl.entries.forEach { tc ->
          FilterChip(
            selected = settings.timeControl == tc,
            onClick = { onUpdateSettings(settings.copy(timeControl = tc), true) },
            label = { Text(tc.label) },
            modifier = Modifier.heightIn(min = 48.dp).testTag("chess_time_${tc.id}"),
            colors =
              FilterChipDefaults.filterChipColors(
                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                selectedLabelColor = MaterialTheme.colorScheme.primary,
              ),
          )
        }
      }

      HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))

      // AI Style & Engine Behavior
      SettingsSectionLabel("Engine & Human Feel")
      ChessToggleRow(
        label = stringResource(R.string.chess_opening_book),
        checked = settings.useOpeningBook,
        testTag = "chess_toggle_opening_book",
        onCheckedChange = { onUpdateSettings(settings.copy(useOpeningBook = it), false) },
      )
      ChessToggleRow(
        label = stringResource(R.string.chess_human_style),
        checked = settings.humanLikeStyle,
        testTag = "chess_toggle_human_style",
        onCheckedChange = { onUpdateSettings(settings.copy(humanLikeStyle = it), false) },
      )
      ChessToggleRow(
        label = stringResource(R.string.chess_thinking_pace),
        checked = settings.thinkingPaceEnabled,
        testTag = "chess_toggle_thinking_pace",
        onCheckedChange = { onUpdateSettings(settings.copy(thinkingPaceEnabled = it), false) },
      )

      HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))

      // Board & Gameplay Assistance
      SettingsSectionLabel("Board & Assistance")
      ChessToggleRow(
        label = stringResource(R.string.chess_show_coordinates),
        checked = settings.showCoordinates,
        testTag = "chess_toggle_coordinates",
        onCheckedChange = { onUpdateSettings(settings.copy(showCoordinates = it), false) },
      )
      ChessToggleRow(
        label = stringResource(R.string.chess_show_legal_moves),
        checked = settings.showLegalMoves,
        testTag = "chess_toggle_legal_moves",
        onCheckedChange = { onUpdateSettings(settings.copy(showLegalMoves = it), false) },
      )
      ChessToggleRow(
        label = stringResource(R.string.chess_highlight_last_move),
        checked = settings.highlightLastMove,
        testTag = "chess_toggle_last_move",
        onCheckedChange = { onUpdateSettings(settings.copy(highlightLastMove = it, highlightCheck = it), false) },
      )
      ChessToggleRow(
        label = stringResource(R.string.chess_show_opening_eval),
        checked = settings.showOpeningAndEval,
        testTag = "chess_toggle_opening_eval",
        onCheckedChange = { onUpdateSettings(settings.copy(showOpeningAndEval = it), false) },
      )
      ChessToggleRow(
        label = stringResource(R.string.chess_auto_flip_black),
        checked = settings.autoFlipBlack,
        testTag = "chess_toggle_auto_flip",
        onCheckedChange = { onUpdateSettings(settings.copy(autoFlipBlack = it), false) },
      )
      ChessToggleRow(
        label = stringResource(R.string.chess_auto_queen),
        checked = settings.autoQueen,
        testTag = "chess_toggle_auto_queen",
        onCheckedChange = { onUpdateSettings(settings.copy(autoQueen = it), false) },
      )
      ChessToggleRow(
        label = stringResource(R.string.chess_move_haptics),
        checked = settings.moveHaptics,
        testTag = "chess_toggle_haptics",
        onCheckedChange = { onUpdateSettings(settings.copy(moveHaptics = it), false) },
      )
    }
  }
}

@Composable
private fun SettingsSectionLabel(text: String) {
  Text(
    text = text.uppercase(),
    style = MaterialTheme.typography.labelSmall,
    fontWeight = FontWeight.Bold,
    color = MaterialTheme.colorScheme.primary,
  )
}

@Composable
private fun ChessToggleRow(
  label: String,
  checked: Boolean,
  testTag: String,
  onCheckedChange: (Boolean) -> Unit,
) {
  Row(
    modifier =
      Modifier.fillMaxWidth()
        .heightIn(min = 48.dp)
        .clip(RoundedCornerShape(10.dp))
        .clickable { onCheckedChange(!checked) }
        .padding(vertical = 4.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurface,
      maxLines = 2,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.weight(1f).padding(end = 12.dp),
    )
    Switch(
      checked = checked,
      onCheckedChange = onCheckedChange,
      modifier = Modifier.testTag(testTag),
    )
  }
}
