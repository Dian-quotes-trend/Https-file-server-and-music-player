package com.example.ui.hub

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ExitToApp
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.Casino
import androidx.compose.material.icons.outlined.Computer
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.lanfilebox.hub.LudoControllerType
import com.example.lanfilebox.hub.LudoGameState
import com.example.lanfilebox.hub.LudoPace
import com.example.lanfilebox.hub.LudoPhase

@Composable
fun LudoTopHeader(
  activeState: LudoGameState?,
  soundEnabled: Boolean,
  onBack: () -> Unit,
  onToggleSound: () -> Unit,
  onTogglePause: () -> Unit,
  onOpenMenu: () -> Unit,
  onOpenRules: () -> Unit,
) {
  val tokens = LocalLudoTokens.current
  Surface(
    color = tokens.secondaryBg,
    border = BorderStroke(1.dp, tokens.border),
    modifier = Modifier.fillMaxWidth().testTag("ludo_top_header"),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      IconButton(onClick = onBack, modifier = Modifier.testTag("ludo_back_btn")) {
        Icon(
          Icons.AutoMirrored.Outlined.ArrowBack,
          contentDescription = "Back to Games",
          tint = tokens.mainText,
        )
      }
      Row(
        modifier = Modifier.weight(1f),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(Icons.Outlined.Casino, contentDescription = null, tint = tokens.highlightBlue, modifier = Modifier.size(18.dp))
        Text(
          text = "Ludo",
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.Bold,
          color = tokens.mainText,
        )
        if (activeState != null) {
          val activeColor = tokens.playerColor(activeState.activePlayer.color)
          Surface(
            shape = RoundedCornerShape(999.dp),
            color = tokens.cardBg,
            border = BorderStroke(1.dp, activeColor),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
              Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(activeColor))
              Text(
                text = "${activeState.activePlayer.name} · T${activeState.turnNumber}",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = tokens.mainText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
        } else {
          Text(
            text = "Setup",
            style = MaterialTheme.typography.labelMedium,
            color = tokens.secondaryText,
          )
        }
      }

      IconButton(onClick = onToggleSound, modifier = Modifier.testTag("ludo_sound_toggle_btn")) {
        Icon(
          imageVector = if (soundEnabled) Icons.AutoMirrored.Outlined.VolumeUp else Icons.AutoMirrored.Outlined.VolumeOff,
          contentDescription = if (soundEnabled) "Mute Ludo sounds" else "Enable Ludo sounds",
          tint = if (soundEnabled) tokens.highlightBlue else tokens.secondaryText,
        )
      }

      if (activeState != null) {
        if (activeState.phase != LudoPhase.GAME_OVER) {
          IconButton(onClick = onTogglePause, modifier = Modifier.testTag("ludo_pause_btn")) {
            Icon(
              imageVector = if (activeState.phase == LudoPhase.PAUSED) Icons.Outlined.PlayArrow else Icons.Outlined.Pause,
              contentDescription = if (activeState.phase == LudoPhase.PAUSED) "Resume game" else "Pause game",
              tint = tokens.mainText,
            )
          }
        }
        IconButton(onClick = onOpenMenu, modifier = Modifier.testTag("ludo_menu_btn")) {
          Icon(Icons.Outlined.Menu, contentDescription = "Open Ludo game menu", tint = tokens.mainText)
        }
      } else {
        IconButton(onClick = onOpenRules, modifier = Modifier.testTag("ludo_setup_rules_btn")) {
          Icon(Icons.AutoMirrored.Outlined.HelpOutline, contentDescription = "Ludo rules", tint = tokens.mainText)
        }
      }
    }
  }
}

@Composable
fun LudoTurnStatusBanner(
  state: LudoGameState,
  isAiThinking: Boolean,
  onDismissHandover: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val tokens = LocalLudoTokens.current
  val activePlayer = state.activePlayer
  val pColor = tokens.playerColor(activePlayer.color)
  val isComputer = activePlayer.controller == LudoControllerType.COMPUTER
  val handoverColor = state.handoverPendingFor

  if (handoverColor != null && state.phase == LudoPhase.WAITING_FOR_ROLL) {
    Surface(
      shape = RoundedCornerShape(tokens.radiusMd),
      color = tokens.cardBg,
      border = BorderStroke(1.5.dp, tokens.playerColor(handoverColor)),
      modifier = modifier.fillMaxWidth().testTag("ludo_handover_banner"),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text(
          text = "Pass device to ${activePlayer.name} (${handoverColor.displayName})",
          style = MaterialTheme.typography.bodySmall,
          fontWeight = FontWeight.SemiBold,
          color = tokens.mainText,
          modifier = Modifier.weight(1f),
        )
        Button(
          onClick = onDismissHandover,
          colors = ButtonDefaults.buttonColors(containerColor = tokens.primaryBlue, contentColor = Color.White),
          modifier = Modifier.heightIn(min = 48.dp).testTag("ludo_handover_ready_btn"),
        ) {
          Text("Ready")
        }
      }
    }
    return
  }

  Surface(
    shape = RoundedCornerShape(tokens.radiusMd),
    color = tokens.elevatedPanel,
    border = BorderStroke(1.dp, if (isAiThinking && isComputer) tokens.highlightBlue else tokens.border),
    modifier = modifier.fillMaxWidth().testTag("ludo_status_banner"),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 7.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      if (isAiThinking && isComputer && state.phase != LudoPhase.PAUSED && state.winner == null) {
        CircularProgressIndicator(
          modifier = Modifier.size(16.dp).testTag("ludo_ai_thinking_banner"),
          strokeWidth = 2.dp,
          color = tokens.highlightBlue,
        )
        Icon(Icons.Outlined.Computer, contentDescription = null, modifier = Modifier.size(16.dp), tint = tokens.highlightBlue)
      } else {
        Box(
          modifier = Modifier.size(11.dp).clip(CircleShape).background(pColor).border(1.dp, Color.White, CircleShape),
        )
      }
      val bannerText =
        when {
          state.phase == LudoPhase.PAUSED -> "Paused — Resume to continue"
          isAiThinking && isComputer -> "Computer thinking… (${activePlayer.name})"
          else -> "${activePlayer.name} (${activePlayer.color.displayName}) · ${state.lastMessage}"
        }
      Text(
        text = bannerText,
        style = MaterialTheme.typography.bodySmall,
        fontWeight = FontWeight.SemiBold,
        color = tokens.mainText,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f),
      )
      if (state.winner == null && state.phase != LudoPhase.PAUSED && !isComputer) {
        Surface(shape = RoundedCornerShape(6.dp), color = pColor) {
          Text(
            text = "YOUR TURN",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = tokens.onPlayerColor(activePlayer.color),
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
          )
        }
      }
    }
  }
}

@Composable
fun LudoPauseMenuOverlay(
  state: LudoGameState,
  soundEnabled: Boolean,
  gamePace: LudoPace = LudoPace.NORMAL,
  onSelectPace: (LudoPace) -> Unit = {},
  onResume: () -> Unit,
  onRestart: () -> Unit,
  onOpenRules: () -> Unit,
  onToggleSound: (Boolean) -> Unit,
  onExitToGames: () -> Unit,
) {
  val tokens = LocalLudoTokens.current
  Box(
    modifier =
      Modifier.fillMaxSize()
        .background(tokens.scrim)
        .clickable(
          interactionSource = remember { MutableInteractionSource() },
          indication = null,
          onClick = {},
        )
        .padding(20.dp)
        .testTag("ludo_pause_menu_overlay"),
    contentAlignment = Alignment.Center,
  ) {
    Surface(
      shape = RoundedCornerShape(tokens.radiusLg),
      color = tokens.elevatedPanel,
      border = BorderStroke(1.5.dp, tokens.border),
      tonalElevation = 8.dp,
      modifier = Modifier.fillMaxWidth().widthIn(max = 400.dp),
    ) {
      Column(
        modifier = Modifier.padding(20.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Text(
          text = if (state.phase == LudoPhase.PAUSED) "Game Paused" else "Game Menu",
          style = MaterialTheme.typography.headlineSmall,
          fontWeight = FontWeight.Bold,
          color = tokens.mainText,
        )
        Text(
          text = "Turn ${state.turnNumber} · ${state.activePlayer.name} (${state.activePlayer.color.displayName})",
          style = MaterialTheme.typography.bodySmall,
          color = tokens.secondaryText,
        )
        HorizontalDivider(color = tokens.border)

        Button(
          onClick = onResume,
          shape = RoundedCornerShape(tokens.radiusMd),
          colors = ButtonDefaults.buttonColors(containerColor = tokens.primaryBlue, contentColor = Color.White),
          modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("ludo_resume_btn"),
        ) {
          Icon(Icons.Outlined.PlayArrow, contentDescription = null)
          Spacer(Modifier.width(8.dp))
          Text("Resume Game", fontWeight = FontWeight.Bold)
        }

        OutlinedButton(
          onClick = onRestart,
          shape = RoundedCornerShape(tokens.radiusMd),
          border = BorderStroke(1.dp, tokens.border),
          colors = ButtonDefaults.outlinedButtonColors(containerColor = tokens.cardBg, contentColor = tokens.mainText),
          modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("ludo_restart_menu_btn"),
        ) {
          Icon(Icons.Outlined.Refresh, contentDescription = null)
          Spacer(Modifier.width(8.dp))
          Text("Restart Game")
        }

        OutlinedButton(
          onClick = onOpenRules,
          shape = RoundedCornerShape(tokens.radiusMd),
          border = BorderStroke(1.dp, tokens.border),
          colors = ButtonDefaults.outlinedButtonColors(containerColor = tokens.cardBg, contentColor = tokens.mainText),
          modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("ludo_rules_menu_btn"),
        ) {
          Icon(Icons.AutoMirrored.Outlined.HelpOutline, contentDescription = null)
          Spacer(Modifier.width(8.dp))
          Text("Rules & How to Play")
        }

        Surface(
          shape = RoundedCornerShape(tokens.radiusMd),
          color = tokens.secondaryBg,
          border = BorderStroke(1.dp, tokens.border),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              Icon(
                imageVector = if (soundEnabled) Icons.AutoMirrored.Outlined.VolumeUp else Icons.AutoMirrored.Outlined.VolumeOff,
                contentDescription = null,
                tint = tokens.highlightBlue,
              )
              Text("Sound effects", style = MaterialTheme.typography.bodyMedium, color = tokens.mainText)
            }
            Switch(
              checked = soundEnabled,
              onCheckedChange = onToggleSound,
              colors =
                SwitchDefaults.colors(
                  checkedThumbColor = Color.White,
                  checkedTrackColor = tokens.primaryBlue,
                ),
              modifier = Modifier.testTag("ludo_menu_sound_switch"),
            )
          }
        }

        LudoPaceSelectorCard(
          selectedPace = gamePace,
          onSelectPace = onSelectPace,
          testTagPrefix = "ludo_menu_pace",
        )

        OutlinedButton(
          onClick = onExitToGames,
          shape = RoundedCornerShape(tokens.radiusMd),
          border = BorderStroke(1.dp, tokens.border),
          colors = ButtonDefaults.outlinedButtonColors(contentColor = tokens.secondaryText),
          modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("ludo_exit_games_btn"),
        ) {
          Icon(Icons.AutoMirrored.Outlined.ExitToApp, contentDescription = null)
          Spacer(Modifier.width(8.dp))
          Text("Exit to Games")
        }
      }
    }
  }
}

@Composable
fun LudoVictoryOverlay(
  state: LudoGameState,
  onPlayAgain: () -> Unit,
  onBackToGames: () -> Unit,
) {
  val winnerColor = state.winner ?: return
  val tokens = LocalLudoTokens.current
  val pColor = tokens.playerColor(winnerColor)
  val winnerPlayer = state.players.firstOrNull { it.color == winnerColor }
  val isSoloWin =
    winnerPlayer?.controller == LudoControllerType.HUMAN &&
      state.players.count { it.controller == LudoControllerType.HUMAN } == 1

  Box(
    modifier =
      Modifier.fillMaxSize()
        .background(tokens.scrim)
        .padding(20.dp),
    contentAlignment = Alignment.Center,
  ) {
    Surface(
      shape = RoundedCornerShape(tokens.radiusLg),
      color = tokens.elevatedPanel,
      border = BorderStroke(2.dp, pColor),
      tonalElevation = 8.dp,
      modifier = Modifier.fillMaxWidth().widthIn(max = 420.dp).testTag("ludo_game_over_card"),
    ) {
      Column(
        modifier = Modifier.padding(22.dp).verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Box(
          modifier =
            Modifier.size(64.dp)
              .clip(CircleShape)
              .background(pColor)
              .border(2.5.dp, Color.White, CircleShape),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            Icons.Outlined.EmojiEvents,
            contentDescription = null,
            tint = tokens.onPlayerColor(winnerColor),
            modifier = Modifier.size(34.dp),
          )
        }
        Text(
          text = if (isSoloWin) "You Won!" else "${winnerPlayer?.name ?: winnerColor.displayName} Wins!",
          style = MaterialTheme.typography.headlineSmall,
          fontWeight = FontWeight.Bold,
          color = tokens.mainText,
          textAlign = TextAlign.Center,
        )
        Text(
          text = "${winnerPlayer?.name ?: winnerColor.displayName} (${winnerColor.displayName}) finished all 4 tokens in ${state.turnNumber} turns.",
          style = MaterialTheme.typography.bodySmall,
          color = tokens.secondaryText,
          textAlign = TextAlign.Center,
        )
        HorizontalDivider(color = tokens.border)

        Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
          state.rankings.forEachIndexed { rankIdx, c ->
            val p = state.players.firstOrNull { it.color == c }
            val cAccent = tokens.playerColor(c)
            Surface(
              shape = RoundedCornerShape(tokens.radiusSm),
              color = tokens.secondaryBg,
              border = BorderStroke(1.dp, if (rankIdx == 0) cAccent else tokens.border),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                  Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(cAccent))
                  Text(
                    text = "#${rankIdx + 1}  ${p?.name ?: c.displayName}",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (rankIdx == 0) FontWeight.Bold else FontWeight.Normal,
                    color = tokens.mainText,
                  )
                }
                Text(
                  text = "${state.finishedCount(c)}/4 home",
                  style = MaterialTheme.typography.labelMedium,
                  color = tokens.secondaryText,
                )
              }
            }
          }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
          OutlinedButton(
            onClick = onBackToGames,
            shape = RoundedCornerShape(tokens.radiusMd),
            border = BorderStroke(1.dp, tokens.border),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = tokens.secondaryText),
            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("ludo_gameover_back_btn"),
          ) {
            Text("BACK TO GAMES", maxLines = 1, overflow = TextOverflow.Ellipsis)
          }
          Button(
            onClick = onPlayAgain,
            shape = RoundedCornerShape(tokens.radiusMd),
            colors = ButtonDefaults.buttonColors(containerColor = tokens.primaryBlue, contentColor = Color.White),
            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("ludo_play_again_btn"),
          ) {
            Text("PLAY AGAIN", fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
          }
        }
      }
    }
  }
}

@Composable
fun LudoLoadingView(modifier: Modifier = Modifier) {
  val tokens = LocalLudoTokens.current
  Box(modifier = modifier.fillMaxSize().testTag("ludo_loading_view"), contentAlignment = Alignment.Center) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
      CircularProgressIndicator(color = tokens.highlightBlue)
      Text("Loading Ludo…", style = MaterialTheme.typography.bodyMedium, color = tokens.secondaryText)
    }
  }
}

@Composable
fun LudoCorruptSaveView(
  reason: String,
  onStartFresh: () -> Unit,
  onBackToGames: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val tokens = LocalLudoTokens.current
  Box(
    modifier = modifier.fillMaxSize().padding(20.dp).testTag("ludo_corrupt_save_view"),
    contentAlignment = Alignment.Center,
  ) {
    Surface(
      shape = RoundedCornerShape(tokens.radiusLg),
      color = tokens.elevatedPanel,
      border = BorderStroke(1.5.dp, tokens.border),
      modifier = Modifier.fillMaxWidth().widthIn(max = 420.dp),
    ) {
      Column(
        modifier = Modifier.padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Icon(Icons.Outlined.ErrorOutline, contentDescription = null, tint = tokens.yellowPlayer, modifier = Modifier.size(38.dp))
        Text(
          text = "Saved Match Unavailable",
          style = MaterialTheme.typography.titleLarge,
          fontWeight = FontWeight.Bold,
          color = tokens.mainText,
        )
        Text(
          text = "The previously saved Ludo match could not be restored safely ($reason). Start a new match or return to Games.",
          style = MaterialTheme.typography.bodySmall,
          color = tokens.secondaryText,
          textAlign = TextAlign.Center,
        )
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
          OutlinedButton(
            onClick = onBackToGames,
            border = BorderStroke(1.dp, tokens.border),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = tokens.secondaryText),
            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("ludo_corrupt_back_btn"),
          ) {
            Text("Back to Games")
          }
          Button(
            onClick = onStartFresh,
            colors = ButtonDefaults.buttonColors(containerColor = tokens.primaryBlue, contentColor = Color.White),
            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("ludo_corrupt_reset_btn"),
          ) {
            Text("Start Fresh")
          }
        }
      }
    }
  }
}

@Composable
fun LudoRulesDialog(onDismiss: () -> Unit) {
  val tokens = LocalLudoTokens.current
  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = tokens.elevatedPanel,
    titleContentColor = tokens.mainText,
    textContentColor = tokens.secondaryText,
    title = { Text("Ludo Rules & How to Play", fontWeight = FontWeight.Bold) },
    text = {
      Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
        LudoRulesText()
      }
    },
    confirmButton = {
      Button(
        onClick = onDismiss,
        colors = ButtonDefaults.buttonColors(containerColor = tokens.primaryBlue, contentColor = Color.White),
        modifier = Modifier.heightIn(min = 48.dp).testTag("ludo_rules_close_btn"),
      ) {
        Text("Got it")
      }
    },
  )
}

@Composable
fun LudoRestartConfirmDialog(
  onCancel: () -> Unit,
  onConfirmRestart: () -> Unit,
) {
  val tokens = LocalLudoTokens.current
  AlertDialog(
    onDismissRequest = onCancel,
    containerColor = tokens.elevatedPanel,
    titleContentColor = tokens.mainText,
    textContentColor = tokens.secondaryText,
    title = { Text("Restart Match?", fontWeight = FontWeight.Bold) },
    text = { Text("Your current in-progress Ludo match will be cleared and return to Setup.") },
    dismissButton = {
      TextButton(onClick = onCancel, modifier = Modifier.heightIn(min = 48.dp)) {
        Text("Cancel", color = tokens.secondaryText)
      }
    },
    confirmButton = {
      Button(
        onClick = onConfirmRestart,
        colors = ButtonDefaults.buttonColors(containerColor = tokens.redPlayer, contentColor = Color.White),
        modifier = Modifier.heightIn(min = 48.dp).testTag("ludo_confirm_restart_btn"),
      ) {
        Text("Restart")
      }
    },
  )
}

@Composable
fun LudoPaceSelectorCard(
  selectedPace: LudoPace,
  onSelectPace: (LudoPace) -> Unit,
  testTagPrefix: String = "ludo_pace",
  modifier: Modifier = Modifier,
) {
  val tokens = LocalLudoTokens.current
  Surface(
    shape = RoundedCornerShape(tokens.radiusMd),
    color = tokens.secondaryBg,
    border = BorderStroke(1.dp, tokens.border),
    modifier = modifier.fillMaxWidth().testTag("${testTagPrefix}_card"),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(
          imageVector = Icons.Outlined.Speed,
          contentDescription = null,
          tint = tokens.highlightBlue,
          modifier = Modifier.size(18.dp),
        )
        Text("Game Pace", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = tokens.mainText)
      }
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        LudoPace.entries.forEach { pace ->
          val isSelected = pace == selectedPace
          FilterChip(
            selected = isSelected,
            onClick = { onSelectPace(pace) },
            colors =
              FilterChipDefaults.filterChipColors(
                containerColor = tokens.elevatedPanel,
                labelColor = tokens.secondaryText,
                selectedContainerColor = tokens.primaryBlue,
                selectedLabelColor = Color.White,
              ),
            border =
              FilterChipDefaults.filterChipBorder(
                enabled = true,
                selected = isSelected,
                borderColor = tokens.border,
                selectedBorderColor = tokens.highlightBlue,
              ),
            label = {
              Text(
                pace.label,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            },
            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("${testTagPrefix}_${pace.id}"),
          )
        }
      }
      Text(
        text = selectedPace.description,
        style = MaterialTheme.typography.bodySmall,
        color = tokens.secondaryText,
      )
    }
  }
}
