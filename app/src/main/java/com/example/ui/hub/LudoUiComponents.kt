package com.example.ui.hub

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.Casino
import androidx.compose.material.icons.outlined.Computer
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.lanfilebox.hub.LudoColor
import com.example.lanfilebox.hub.LudoControllerType
import com.example.lanfilebox.hub.LudoDifficulty
import com.example.lanfilebox.hub.LudoEngine
import com.example.lanfilebox.hub.LudoGameState
import com.example.lanfilebox.hub.LudoPhase
import com.example.lanfilebox.hub.LudoPlayer
import com.example.lanfilebox.hub.LudoPlayerSetup

@Composable
fun LudoDieFace(
  value: Int?,
  isRolling: Boolean,
  accentColor: Color,
  size: Dp = 54.dp,
  rollSequence: Int = 0,
  isActiveHighlight: Boolean = false,
  testTag: String = "ludo_die_face",
  contentDescOverride: String? = null,
  modifier: Modifier = Modifier,
) {
  val reducedMotion = rememberLudoReducedMotion()
  val committed = value?.coerceIn(1, 6)
  val desc =
    when {
      isRolling -> "Die rolling"
      committed != null -> "Die shows $committed"
      else -> "Die ready to roll"
    }

  val tumbleProgress = remember { androidx.compose.animation.core.Animatable(1f) }
  androidx.compose.runtime.LaunchedEffect(isRolling, rollSequence, reducedMotion) {
    if (isRolling) {
      val duration =
        if (reducedMotion) com.example.lanfilebox.hub.LudoDiceSpec.REDUCED_MOTION_DURATION_MS.toInt()
        else com.example.lanfilebox.hub.LudoDiceSpec.ROLL_DURATION_MS.toInt()
      tumbleProgress.snapTo(0f)
      tumbleProgress.animateTo(
        targetValue = 1f,
        animationSpec =
          tween(
            durationMillis = duration,
            easing = androidx.compose.animation.core.CubicBezierEasing(0.22f, 0.85f, 0.35f, 1.0f),
          ),
      )
    } else {
      tumbleProgress.snapTo(1f)
    }
  }

  val p = if (isRolling) tumbleProgress.value else 1f
  val bounce = com.example.lanfilebox.hub.LudoDiceSpec.bounceHeight(p, reducedMotion = reducedMotion)
  val activeTumble = isRolling && p < 1f
  val settleFade = if (activeTumble) (1f - ((p - 0.72f) / 0.28f).coerceIn(0f, 1f)) else 0f

  val rotX =
    when {
      !activeTumble || reducedMotion -> 0f
      else -> kotlin.math.sin(p * kotlin.math.PI * 2.5).toFloat() * 34f * settleFade
    }
  val rotY =
    when {
      !activeTumble -> 0f
      reducedMotion -> kotlin.math.sin(p * kotlin.math.PI).toFloat() * 10f
      else -> kotlin.math.sin(p * kotlin.math.PI * 3.0 + 0.55).toFloat() * 38f * settleFade
    }
  val rotZ =
    when {
      !activeTumble || reducedMotion -> 0f
      else -> kotlin.math.sin(p * kotlin.math.PI * 4.0).toFloat() * 14f * settleFade
    }
  val scale =
    when {
      !activeTumble || reducedMotion -> 1f
      else -> 1f + bounce * 0.13f
    }
  val alphaVal =
    when {
      !activeTumble || !reducedMotion -> 1f
      else -> 0.72f + 0.28f * p
    }

  val shownFace =
    com.example.lanfilebox.hub.LudoDiceSpec.displayedFace(
      finalValue = committed,
      isRolling = isRolling && p < 1f,
      progress = p,
      reducedMotion = reducedMotion,
    )
  val pipCoords = com.example.lanfilebox.hub.LudoDiceSpec.pipPositions(shownFace)

  val density = androidx.compose.ui.platform.LocalDensity.current
  val liftPx = with(density) { (size * 0.18f).toPx() } * bounce

  Box(
    modifier =
      modifier
        .size(size)
        .testTag(testTag)
        .semantics { contentDescription = contentDescOverride ?: desc },
    contentAlignment = Alignment.Center,
  ) {
    // Contact shadow stays grounded while the die bounces above it
    Canvas(modifier = Modifier.matchParentSize()) {
      val shadowScale = (1f - bounce * 0.24f).coerceIn(0.68f, 1f)
      val shadowAlpha = (0.36f - bounce * 0.15f).coerceIn(0.14f, 0.36f)
      val shadowW = this.size.width * 0.80f * shadowScale
      val shadowH = this.size.height * 0.20f * shadowScale
      drawOval(
        color = Color.Black.copy(alpha = shadowAlpha),
        topLeft =
          Offset(
            x = (this.size.width - shadowW) * 0.5f + this.size.width * 0.03f,
            y = this.size.height - shadowH * 0.82f,
          ),
        size = androidx.compose.ui.geometry.Size(shadowW, shadowH),
      )
    }

    // 2.5D rounded ivory cube with right + bottom thickness faces and inset pips
    Canvas(
      modifier =
        Modifier.matchParentSize()
          .padding(horizontal = 2.dp, vertical = 2.dp)
          .graphicsLayer {
            cameraDistance = 12f * this.density
            rotationX = rotX
            rotationY = rotY
            rotationZ = rotZ
            translationY = -liftPx
            scaleX = scale
            scaleY = scale
            alpha = alphaVal
          },
    ) {
      val w = this.size.width
      val h = this.size.height
      // Perspective thickness offsets for believable physical cube depth
      val depthX = w * 0.13f
      val depthY = h * 0.15f
      val faceW = w - depthX
      val faceH = h - depthY
      val corner = faceW * 0.24f
      val cr = androidx.compose.ui.geometry.CornerRadius(corner, corner)

      // Subtle active accent halo ring underneath the cube
      if (isActiveHighlight) {
        drawRoundRect(
          color = accentColor.copy(alpha = 0.24f),
          topLeft = Offset(-w * 0.03f, -h * 0.03f),
          size = androidx.compose.ui.geometry.Size(w * 1.06f, h * 1.06f),
          cornerRadius = androidx.compose.ui.geometry.CornerRadius(corner * 1.18f, corner * 1.18f),
        )
      }

      // 3D base body representing extruded right + bottom bevel thickness
      val bodyPath =
        androidx.compose.ui.graphics.Path().apply {
          val sideOffset = depthX * 0.92f
          val bottomOffset = depthY * 0.92f
          moveTo(corner, bottomOffset)
          lineTo(faceW - corner, bottomOffset)
          // Connect smoothly around the front-top-right to the back-bottom-right
          lineTo(faceW + sideOffset, corner + bottomOffset)
          lineTo(faceW + sideOffset, faceH + bottomOffset - corner)
          quadraticTo(
            faceW + sideOffset,
            faceH + bottomOffset,
            faceW + sideOffset - corner,
            faceH + bottomOffset,
          )
          lineTo(sideOffset + corner * 0.6f, faceH + bottomOffset)
          quadraticTo(sideOffset, faceH + bottomOffset, 0f, faceH - corner * 0.4f)
          close()
        }
      drawPath(
        path = bodyPath,
        brush =
          androidx.compose.ui.graphics.Brush.linearGradient(
            colors = listOf(Color(0xFFDAD3C6), Color(0xFFB7AEA0), Color(0xFF9F9687)),
            start = Offset(faceW * 0.6f, depthY),
            end = Offset(w, h),
          ),
      )

      // Lower shadow bevel lip for crisp side separation
      drawRoundRect(
        color = Color(0xFF8C8274).copy(alpha = 0.35f),
        topLeft = Offset(depthX * 0.7f, depthY * 0.9f),
        size = androidx.compose.ui.geometry.Size(faceW, faceH),
        cornerRadius = cr,
        style = androidx.compose.ui.graphics.drawscope.Stroke(width = (w * 0.025f).coerceAtLeast(1f)),
      )

      // Right-bottom shaded block giving clean ivory edge thickness
      drawRoundRect(
        brush =
          androidx.compose.ui.graphics.Brush.linearGradient(
            colors = listOf(Color(0xFFDED7CB), Color(0xFFBEB5A6)),
            start = Offset(0f, 0f),
            end = Offset(w, h),
          ),
        topLeft = Offset(depthX * 0.85f, depthY * 0.95f),
        size = androidx.compose.ui.geometry.Size(faceW, faceH),
        cornerRadius = cr,
      )

      // Subtle bevel rim between front and side faces
      drawRoundRect(
        color = Color(0xFFC7BFB0),
        topLeft = Offset(depthX * 0.42f, depthY * 0.46f),
        size = androidx.compose.ui.geometry.Size(faceW, faceH),
        cornerRadius = cr,
      )

      // Front ivory face with natural top-left directional lighting gradient
      drawRoundRect(
        brush =
          androidx.compose.ui.graphics.Brush.linearGradient(
            colors = listOf(Color(0xFFFFFEFB), Color(0xFFF6F2E9), Color(0xFFE7E0D3)),
            start = Offset(0f, 0f),
            end = Offset(faceW, faceH),
          ),
        topLeft = Offset(0f, 0f),
        size = androidx.compose.ui.geometry.Size(faceW, faceH),
        cornerRadius = cr,
      )

      // Top-left specular inner highlight bevel
      drawRoundRect(
        color = Color.White.copy(alpha = 0.88f),
        topLeft = Offset(1.2f, 1.2f),
        size = androidx.compose.ui.geometry.Size(faceW - 2.4f, faceH - 2.4f),
        cornerRadius = androidx.compose.ui.geometry.CornerRadius(corner * 0.92f, corner * 0.92f),
        style = androidx.compose.ui.graphics.drawscope.Stroke(width = (w * 0.035f).coerceAtLeast(1.2f)),
      )

      // Outer rim border tinted gently with player accent when active
      drawRoundRect(
        color = if (isActiveHighlight) accentColor else Color(0xFFADA495).copy(alpha = 0.72f),
        topLeft = Offset(0f, 0f),
        size = androidx.compose.ui.geometry.Size(faceW, faceH),
        cornerRadius = cr,
        style =
          androidx.compose.ui.graphics.drawscope.Stroke(
            width = (if (isActiveHighlight) w * 0.052f else w * 0.028f).coerceAtLeast(1.2f),
          ),
      )

      // Draw inset circular pips for values 1..6
      val inset = faceW * 0.08f
      val innerW = faceW - inset * 2f
      val innerH = faceH - inset * 2f
      val pipRadius = minOf(faceW, faceH) * 0.105f
      val pipColor = Color(0xFF14213D)

      if (pipCoords.isEmpty()) {
        val cx = faceW * 0.5f
        val cy = faceH * 0.5f
        drawCircle(color = accentColor.copy(alpha = 0.18f), radius = pipRadius * 1.65f, center = Offset(cx, cy))
        drawCircle(
          color = accentColor.copy(alpha = 0.85f),
          radius = pipRadius * 0.85f,
          center = Offset(cx, cy),
        )
        drawCircle(
          color = Color.White.copy(alpha = 0.45f),
          radius = pipRadius * 0.3f,
          center = Offset(cx - pipRadius * 0.25f, cy - pipRadius * 0.25f),
        )
      } else {
        pipCoords.forEach { pt ->
          val px = inset + pt.x * innerW
          val py = inset + pt.y * innerH
          // Recessed cavity rim highlight on bottom-right
          drawCircle(
            color = Color.White.copy(alpha = 0.55f),
            radius = pipRadius * 1.06f,
            center = Offset(px + pipRadius * 0.10f, py + pipRadius * 0.14f),
          )
          // Recessed top-left inner shadow
          drawCircle(
            color = Color(0xFF0A1020).copy(alpha = 0.55f),
            radius = pipRadius * 1.05f,
            center = Offset(px - pipRadius * 0.08f, py - pipRadius * 0.10f),
          )
          // Crisp high-contrast inset pip core
          drawCircle(
            brush =
              androidx.compose.ui.graphics.Brush.radialGradient(
                colors = listOf(Color(0xFF283754), pipColor, Color(0xFF0B1325)),
                center = Offset(px + pipRadius * 0.18f, py + pipRadius * 0.22f),
                radius = pipRadius * 1.2f,
              ),
            radius = pipRadius,
            center = Offset(px, py),
          )
        }
      }
    }
  }
}

/**
 * Player-adjacent corner panel pairing ownership metadata (color, avatar, human/computer,
 * remaining/finished counts, turn state) with that player's own turn-gated tappable die control.
 */
@Composable
fun LudoPlayerCornerPanel(
  cornerColor: LudoColor,
  player: LudoPlayer?,
  isActive: Boolean,
  isThinking: Boolean,
  isRollingThisPlayer: Boolean,
  dieValue: Int?,
  finishedCount: Int,
  consecutiveSixes: Int,
  phase: LudoPhase,
  canRoll: Boolean,
  alignEnd: Boolean,
  compact: Boolean = false,
  rollSequence: Int = 0,
  onRoll: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val tokens = LocalLudoTokens.current
  val pColor = tokens.playerColor(cornerColor)
  val isOccupied = player != null
  val isComputer = player?.controller == LudoControllerType.COMPUTER
  val rollEnabled = isOccupied && isActive && canRoll && phase == LudoPhase.WAITING_FOR_ROLL
  val remainingCount = (4 - finishedCount).coerceAtLeast(0)
  val controllerLabel =
    when {
      !isOccupied -> "Open"
      isComputer -> "Computer"
      else -> "Human"
    }
  val stateWord =
    when {
      !isOccupied -> "unused"
      phase == LudoPhase.GAME_OVER && finishedCount >= 4 -> "won"
      phase == LudoPhase.GAME_OVER -> "finished"
      phase == LudoPhase.PAUSED -> "paused"
      isRollingThisPlayer -> "rolling"
      isActive && isThinking && isComputer -> "thinking"
      isActive && phase == LudoPhase.AWAITING_TOKEN_SELECTION && !isComputer -> "choose token"
      rollEnabled -> "roll"
      isActive && isComputer -> "turn"
      else -> "waiting"
    }
  val badgeLabel =
    when {
      !isOccupied -> "OPEN"
      phase == LudoPhase.GAME_OVER && finishedCount >= 4 -> "WON"
      isRollingThisPlayer -> "ROLL…"
      isActive && isThinking && isComputer -> "THINK…"
      isActive && phase == LudoPhase.AWAITING_TOKEN_SELECTION && !isComputer -> "MOVE"
      rollEnabled && consecutiveSixes > 0 -> "6×$consecutiveSixes ROLL"
      rollEnabled -> "ROLL"
      isActive && isComputer -> "AI"
      else -> "WAIT"
    }

  val panelAlpha =
    when {
      !isOccupied -> 0.42f
      isActive -> 1f
      else -> 0.68f
    }
  val borderColor =
    when {
      rollEnabled -> tokens.highlightBlue
      isActive && isOccupied -> pColor
      else -> tokens.border
    }
  val dieA11yLabel =
    when {
      !isOccupied -> "${cornerColor.displayName} seat unused"
      rollEnabled -> "Roll ${cornerColor.displayName.lowercase()} player's dice"
      else -> "${cornerColor.displayName}, ${controllerLabel.lowercase()}, $stateWord"
    }

  Surface(
    shape = RoundedCornerShape(tokens.radiusMd),
    color = if (isActive && isOccupied) tokens.cardBg else tokens.elevatedPanel,
    border = BorderStroke(if (isActive && isOccupied) 2.dp else 1.dp, borderColor),
    tonalElevation = if (isActive && isOccupied) tokens.panelElevation else 0.dp,
    modifier =
      modifier
        .alpha(panelAlpha)
        .testTag("ludo_player_panel_${cornerColor.id}")
        .semantics {
          contentDescription =
            if (player != null) {
              "${player.name}, ${cornerColor.displayName}, $controllerLabel, $stateWord, $remainingCount remaining, $finishedCount finished"
            } else {
              "${cornerColor.displayName}, open seat"
            }
        },
  ) {
    Row(
      modifier =
        Modifier.fillMaxWidth()
          .padding(horizontal = if (compact) 6.dp else 8.dp, vertical = if (compact) 4.dp else 6.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 8.dp),
    ) {
      val infoBlock: @Composable (Modifier) -> Unit = { m ->
        Column(
          modifier = m,
          horizontalAlignment = if (alignEnd) Alignment.End else Alignment.Start,
          verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            if (!alignEnd) {
              Box(
                modifier =
                  Modifier.size(18.dp)
                    .clip(CircleShape)
                    .background(if (isOccupied) pColor else tokens.border)
                    .border(1.dp, Color.White.copy(alpha = 0.9f), CircleShape),
                contentAlignment = Alignment.Center,
              ) {
                if (player != null) {
                  Icon(
                    imageVector = if (isComputer) Icons.Outlined.Computer else Icons.Outlined.Person,
                    contentDescription = null,
                    tint = tokens.onPlayerColor(cornerColor),
                    modifier = Modifier.size(11.dp),
                  )
                }
              }
            }
            Text(
              text = player?.name ?: cornerColor.displayName,
              style = MaterialTheme.typography.labelMedium,
              fontWeight = FontWeight.Bold,
              color = tokens.mainText,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            if (alignEnd) {
              Box(
                modifier =
                  Modifier.size(18.dp)
                    .clip(CircleShape)
                    .background(if (isOccupied) pColor else tokens.border)
                    .border(1.dp, Color.White.copy(alpha = 0.9f), CircleShape),
                contentAlignment = Alignment.Center,
              ) {
                if (player != null) {
                  Icon(
                    imageVector = if (isComputer) Icons.Outlined.Computer else Icons.Outlined.Person,
                    contentDescription = null,
                    tint = tokens.onPlayerColor(cornerColor),
                    modifier = Modifier.size(11.dp),
                  )
                }
              }
            }
          }
          Text(
            text =
              if (player != null) "$controllerLabel · $finishedCount/4 home · $remainingCount left"
              else "Inactive seat",
            style = MaterialTheme.typography.labelSmall,
            color = tokens.secondaryText,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Surface(
            shape = RoundedCornerShape(6.dp),
            color =
              when {
                rollEnabled -> tokens.primaryBlue
                isActive && isOccupied -> pColor
                else -> tokens.secondaryBg
              },
          ) {
            Text(
              text = badgeLabel,
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.Bold,
              color =
                when {
                  rollEnabled -> Color.White
                  isActive && isOccupied -> tokens.onPlayerColor(cornerColor)
                  else -> tokens.secondaryText
                },
              maxLines = 1,
              modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
            )
          }
        }
      }

      val diceControl: @Composable () -> Unit = {
        // Keep the die and its action together as one generous, accessible hit target.
        // The explicit ROLL label removes the ambiguity of a die that only works when tapped.
        Column(
          modifier =
            Modifier.width(if (compact) 54.dp else 60.dp)
              .height(if (compact) 62.dp else 68.dp)
              .testTag("ludo_roll_btn_${cornerColor.id}")
              .semantics {
                contentDescription = dieA11yLabel
                if (!rollEnabled) disabled()
              }
              .clickable(
                enabled = rollEnabled,
                role = Role.Button,
                onClickLabel = "Roll ${cornerColor.displayName.lowercase()} player's dice",
                onClick = onRoll,
              ),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.Center,
        ) {
          LudoDieFace(
            value = dieValue,
            isRolling = isRollingThisPlayer,
            accentColor =
              when {
                rollEnabled -> tokens.highlightBlue
                isActive && isOccupied -> pColor
                else -> tokens.border
              },
            size = if (compact) 40.dp else 44.dp,
            rollSequence = rollSequence,
            isActiveHighlight = rollEnabled || (isActive && isOccupied && isRollingThisPlayer),
            testTag = "ludo_die_face_${cornerColor.id}",
            contentDescOverride = dieA11yLabel,
          )
          Surface(
            shape = RoundedCornerShape(6.dp),
            color = if (rollEnabled) tokens.primaryBlue else tokens.secondaryBg,
            border = if (rollEnabled) null else BorderStroke(1.dp, tokens.border),
          ) {
            Text(
              text =
                when {
                  isRollingThisPlayer -> "ROLLING"
                  rollEnabled -> "ROLL"
                  isActive && phase == LudoPhase.AWAITING_TOKEN_SELECTION -> "MOVE"
                  else -> "DICE"
                },
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.ExtraBold,
              color = if (rollEnabled) Color.White else tokens.secondaryText,
              maxLines = 1,
              modifier = Modifier.padding(horizontal = 7.dp, vertical = 1.dp)
                .testTag("ludo_roll_label_${cornerColor.id}"),
            )
          }
        }
      }

      if (alignEnd) {
        diceControl()
        infoBlock(Modifier.weight(1f))
      } else {
        infoBlock(Modifier.weight(1f))
        diceControl()
      }
    }
  }
}

@Composable
fun LudoDiceActionPanel(
  state: LudoGameState,
  displayDieValue: Int?,
  isRollingAnim: Boolean,
  isAiThinking: Boolean,
  canRoll: Boolean,
  onRoll: () -> Unit,
  compact: Boolean = false,
  modifier: Modifier = Modifier,
) {
  val tokens = LocalLudoTokens.current
  val activeColor = tokens.playerColor(state.activePlayer.color)
  val isHumanTurn = state.activePlayer.controller == LudoControllerType.HUMAN
  val statusMessage =
    when {
      state.phase == LudoPhase.PAUSED -> "Game paused"
      isAiThinking && !isHumanTurn -> "Computer thinking…"
      else -> state.lastMessage
    }
  val rollButtonLabel =
    when {
      state.phase == LudoPhase.GAME_OVER -> "MATCH OVER"
      state.phase == LudoPhase.PAUSED -> "PAUSED"
      isRollingAnim -> "ROLLING…"
      !isHumanTurn -> "COMPUTER TURN"
      state.phase == LudoPhase.AWAITING_TOKEN_SELECTION -> "CHOOSE A TOKEN"
      state.consecutiveSixes > 0 -> "ROLL DICE · EXTRA"
      else -> "ROLL DICE"
    }

  Surface(
    shape = RoundedCornerShape(tokens.radiusLg),
    color = tokens.elevatedPanel,
    border = BorderStroke(1.5.dp, if (canRoll) tokens.highlightBlue else tokens.border),
    tonalElevation = tokens.panelElevation,
    modifier = modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = if (compact) 10.dp else 14.dp, vertical = if (compact) 8.dp else 12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(if (compact) 10.dp else 14.dp),
    ) {
      LudoDieFace(
        value = displayDieValue ?: state.currentDie,
        isRolling = isRollingAnim,
        accentColor = activeColor,
        size = if (compact) 52.dp else 58.dp,
      )
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Box(
              modifier =
                Modifier.size(10.dp)
                  .clip(CircleShape)
                  .background(activeColor)
                  .border(1.dp, Color.White, CircleShape),
            )
            Text(
              text = "${state.activePlayer.name} (${state.activePlayer.color.displayName})",
              style = MaterialTheme.typography.labelLarge,
              fontWeight = FontWeight.Bold,
              color = tokens.mainText,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
          if (state.consecutiveSixes > 0 && state.phase != LudoPhase.GAME_OVER) {
            Surface(
              shape = RoundedCornerShape(8.dp),
              color = tokens.cardBg,
              border = BorderStroke(1.dp, tokens.highlightBlue),
            ) {
              Text(
                text = "6×${state.consecutiveSixes}/3",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = tokens.highlightBlue,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
              )
            }
          }
        }

        Button(
          onClick = onRoll,
          enabled = canRoll,
          shape = RoundedCornerShape(tokens.radiusMd),
          colors =
            ButtonDefaults.buttonColors(
              containerColor = tokens.primaryBlue,
              contentColor = Color.White,
              disabledContainerColor = tokens.cardBg.copy(alpha = 0.72f),
              disabledContentColor = tokens.secondaryText,
            ),
          modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("ludo_roll_btn"),
        ) {
          Icon(Icons.Outlined.Casino, contentDescription = null, modifier = Modifier.size(20.dp))
          Spacer(Modifier.width(8.dp))
          Text(
            text = rollButtonLabel,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }

        Text(
          text = statusMessage,
          style = MaterialTheme.typography.bodySmall,
          fontWeight = FontWeight.Medium,
          color = tokens.secondaryText,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
          modifier =
            Modifier.testTag("ludo_dice_context_message").semantics {
              liveRegion = LiveRegionMode.Polite
            },
        )
      }
    }
  }
}

@Composable
fun LudoPlayerStrip(
  state: LudoGameState,
  isAiThinking: Boolean = false,
  verticalList: Boolean = false,
  compact: Boolean = false,
  modifier: Modifier = Modifier,
) {
  if (verticalList) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
      state.players.forEachIndexed { idx, p ->
        LudoPlayerCard(
          player = p,
          isActive = idx == state.activePlayerIndex && state.winner == null,
          isThinking = isAiThinking && idx == state.activePlayerIndex && p.controller == LudoControllerType.COMPUTER && state.winner == null,
          finishedCount = state.finishedCount(p.color),
          compact = compact,
          modifier = Modifier.fillMaxWidth(),
        )
      }
    }
    return
  }

  val rows = if (state.players.size <= 2) listOf(state.players) else state.players.chunked(2)
  Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
    rows.forEach { rowPlayers ->
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        rowPlayers.forEach { p ->
          val idx = state.players.indexOf(p)
          LudoPlayerCard(
            player = p,
            isActive = idx == state.activePlayerIndex && state.winner == null,
            isThinking = isAiThinking && idx == state.activePlayerIndex && p.controller == LudoControllerType.COMPUTER && state.winner == null,
            finishedCount = state.finishedCount(p.color),
            compact = compact,
            modifier = Modifier.weight(1f),
          )
        }
        if (rowPlayers.size == 1) {
          Spacer(modifier = Modifier.weight(1f))
        }
      }
    }
  }
}

@Composable
private fun LudoPlayerCard(
  player: LudoPlayer,
  isActive: Boolean,
  isThinking: Boolean,
  finishedCount: Int,
  compact: Boolean,
  modifier: Modifier = Modifier,
) {
  val tokens = LocalLudoTokens.current
  val pColor = tokens.playerColor(player.color)
  val remainingCount = 4 - finishedCount
  val controllerLabel = if (player.controller == LudoControllerType.COMPUTER) "Computer" else "Human"
  val turnBadge =
    when {
      !isActive -> null
      isThinking -> "THINKING"
      player.controller == LudoControllerType.COMPUTER -> "AI TURN"
      else -> "YOUR TURN"
    }

  Surface(
    shape = RoundedCornerShape(tokens.radiusMd),
    color = if (isActive) tokens.cardBg else tokens.elevatedPanel,
    border = BorderStroke(if (isActive) 2.dp else 1.dp, if (isActive) pColor else tokens.border),
    tonalElevation = if (isActive) tokens.panelElevation else 0.dp,
    modifier =
      modifier
        .testTag("ludo_player_card_${player.color.id}")
        .semantics {
          contentDescription =
            "${player.name}, ${player.color.displayName}, $controllerLabel, $remainingCount remaining, $finishedCount finished" +
              if (isActive) ", active turn" else ""
        },
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = if (compact) 8.dp else 10.dp, vertical = if (compact) 6.dp else 8.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Box(
        modifier =
          Modifier.size(if (compact) 26.dp else 30.dp)
            .clip(CircleShape)
            .background(pColor)
            .border(1.5.dp, Color.White, CircleShape),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = if (player.controller == LudoControllerType.COMPUTER) Icons.Outlined.Computer else Icons.Outlined.Person,
          contentDescription = null,
          tint = tokens.onPlayerColor(player.color),
          modifier = Modifier.size(if (compact) 15.dp else 17.dp),
        )
      }

      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text(
            text = player.name,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (isActive) FontWeight.Bold else FontWeight.SemiBold,
            color = tokens.mainText,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
          )
          if (turnBadge != null) {
            Spacer(Modifier.width(4.dp))
            Surface(
              shape = RoundedCornerShape(6.dp),
              color = pColor,
            ) {
              Text(
                text = turnBadge,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = tokens.onPlayerColor(player.color),
                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
              )
            }
          }
        }
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text(
            text = "$controllerLabel · $remainingCount left · $finishedCount/4 home",
            style = MaterialTheme.typography.labelSmall,
            color = tokens.secondaryText,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
          )
        }
      }
    }
  }
}

@Composable
fun LudoSetupPanel(
  soundEnabled: Boolean,
  gamePace: com.example.lanfilebox.hub.LudoPace = com.example.lanfilebox.hub.LudoPace.NORMAL,
  onSelectPace: (com.example.lanfilebox.hub.LudoPace) -> Unit = {},
  onToggleSound: (Boolean) -> Unit,
  onStartGame: (Int, List<LudoPlayerSetup>, LudoDifficulty) -> Unit,
  onBackToGames: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val tokens = LocalLudoTokens.current
  var playerCount by remember { mutableStateOf(2) }
  var difficulty by remember { mutableStateOf(LudoDifficulty.NORMAL) }
  var showRules by remember { mutableStateOf(false) }
  var names by remember {
    mutableStateOf(listOf("Player 1", "Computer", "Player 3", "Player 4"))
  }
  var controllers by remember {
    mutableStateOf(
      listOf(
        LudoControllerType.HUMAN,
        LudoControllerType.COMPUTER,
        LudoControllerType.COMPUTER,
        LudoControllerType.COMPUTER,
      )
    )
  }

  val activeColors = LudoEngine.colorsForPlayerCount(playerCount)
  val activeControllers = controllers.take(playerCount)
  val hasHuman = activeControllers.any { it == LudoControllerType.HUMAN }
  val hasComputer = activeControllers.any { it == LudoControllerType.COMPUTER }

  val chipColors =
    FilterChipDefaults.filterChipColors(
      containerColor = tokens.elevatedPanel,
      labelColor = tokens.secondaryText,
      iconColor = tokens.secondaryText,
      selectedContainerColor = tokens.primaryBlue,
      selectedLabelColor = Color.White,
      selectedLeadingIconColor = Color.White,
    )

  Column(
    modifier = modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    Surface(
      shape = RoundedCornerShape(tokens.radiusLg),
      color = tokens.elevatedPanel,
      border = BorderStroke(1.dp, tokens.border),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
          text = "Ludo",
          style = MaterialTheme.typography.headlineSmall,
          fontWeight = FontWeight.Bold,
          color = tokens.mainText,
        )
        Text(
          text = "Offline tabletop Ludo for 2–4 players. Roll a 6 to enter the track, protect tokens on safe squares, and bring all 4 tokens home first.",
          style = MaterialTheme.typography.bodySmall,
          color = tokens.secondaryText,
        )
      }
    }

    OutlinedButton(
      onClick = {
        onStartGame(
          2,
          listOf(
            LudoPlayerSetup(names[0].trim().ifBlank { "Player 1" }, LudoControllerType.HUMAN),
            LudoPlayerSetup("Computer", LudoControllerType.COMPUTER),
          ),
          difficulty,
        )
      },
      shape = RoundedCornerShape(tokens.radiusMd),
      border = BorderStroke(1.5.dp, tokens.highlightBlue),
      colors = ButtonDefaults.outlinedButtonColors(containerColor = tokens.cardBg, contentColor = tokens.mainText),
      modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("ludo_quick_vs_computer_btn"),
    ) {
      Icon(Icons.Outlined.Computer, contentDescription = null, modifier = Modifier.size(18.dp), tint = tokens.highlightBlue)
      Spacer(Modifier.width(8.dp))
      Text("Play vs Computer", fontWeight = FontWeight.SemiBold)
    }

    Text(
      text = "PLAYERS",
      style = MaterialTheme.typography.labelSmall,
      fontWeight = FontWeight.Bold,
      color = tokens.highlightBlue,
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      listOf(2, 3, 4).forEach { count ->
        FilterChip(
          selected = playerCount == count,
          onClick = {
            playerCount = count
            // Ensure reducing player count never strands 0 Human seats.
            if (controllers.take(count).none { it == LudoControllerType.HUMAN }) {
              controllers = controllers.toMutableList().apply { set(0, LudoControllerType.HUMAN) }
            }
          },
          colors = chipColors,
          border = FilterChipDefaults.filterChipBorder(enabled = true, selected = playerCount == count, borderColor = tokens.border, selectedBorderColor = tokens.highlightBlue),
          label = { Text("$count Players") },
          modifier = Modifier.heightIn(min = 48.dp).testTag("ludo_player_count_$count"),
        )
      }
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
      activeColors.forEachIndexed { idx, color ->
        val ctrl = controllers[idx]
        val isLastHuman = ctrl == LudoControllerType.HUMAN && activeControllers.count { it == LudoControllerType.HUMAN } <= 1
        val pColor = tokens.playerColor(color)
        Surface(
          shape = RoundedCornerShape(tokens.radiusMd),
          color = tokens.elevatedPanel,
          border = BorderStroke(1.dp, tokens.border),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                  modifier =
                    Modifier.size(16.dp)
                      .clip(CircleShape)
                      .background(pColor)
                      .border(1.5.dp, Color.White, CircleShape),
                )
                Text(
                  text = "Seat ${idx + 1} · ${color.displayName}",
                  style = MaterialTheme.typography.titleSmall,
                  fontWeight = FontWeight.SemiBold,
                  color = tokens.mainText,
                )
              }
              Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(
                  selected = ctrl == LudoControllerType.HUMAN,
                  onClick = {
                    controllers = controllers.toMutableList().apply { set(idx, LudoControllerType.HUMAN) }
                  },
                  colors = chipColors,
                  label = { Text("Human") },
                  leadingIcon = { Icon(Icons.Outlined.Person, contentDescription = null, modifier = Modifier.size(16.dp)) },
                  modifier = Modifier.heightIn(min = 48.dp).testTag("ludo_seat_${idx}_human"),
                )
                FilterChip(
                  selected = ctrl == LudoControllerType.COMPUTER,
                  onClick = {
                    if (!isLastHuman) {
                      controllers = controllers.toMutableList().apply { set(idx, LudoControllerType.COMPUTER) }
                      if (names[idx].startsWith("Player ")) {
                        names = names.toMutableList().apply { set(idx, if (idx == 1) "Computer" else "Computer ${idx + 1}") }
                      }
                    }
                  },
                  enabled = !isLastHuman,
                  colors = chipColors,
                  label = { Text("Computer") },
                  leadingIcon = { Icon(Icons.Outlined.Computer, contentDescription = null, modifier = Modifier.size(16.dp)) },
                  modifier = Modifier.heightIn(min = 48.dp).testTag("ludo_seat_${idx}_ai"),
                )
              }
            }
            OutlinedTextField(
              value = names[idx],
              onValueChange = { next ->
                names = names.toMutableList().apply { set(idx, next.take(18)) }
              },
              label = { Text(if (ctrl == LudoControllerType.COMPUTER) "Computer name" else "Player name") },
              singleLine = true,
              colors =
                OutlinedTextFieldDefaults.colors(
                  focusedTextColor = tokens.mainText,
                  unfocusedTextColor = tokens.mainText,
                  focusedBorderColor = tokens.highlightBlue,
                  unfocusedBorderColor = tokens.border,
                  focusedLabelColor = tokens.highlightBlue,
                  unfocusedLabelColor = tokens.secondaryText,
                  focusedContainerColor = tokens.secondaryBg,
                  unfocusedContainerColor = tokens.secondaryBg,
                ),
              modifier = Modifier.fillMaxWidth().testTag("ludo_seat_${idx}_name"),
            )
          }
        }
      }
    }

    if (!hasHuman) {
      Text(
        text = "At least one Human player is required.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.error,
      )
    }

    // Hidden completely when all active seats are Human
    AnimatedVisibility(visible = hasComputer) {
      Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.testTag("ludo_ai_difficulty_section")) {
        Text(
          text = "COMPUTER DIFFICULTY",
          style = MaterialTheme.typography.labelSmall,
          fontWeight = FontWeight.Bold,
          color = tokens.highlightBlue,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          LudoDifficulty.entries.forEach { d ->
            FilterChip(
              selected = difficulty == d,
              onClick = { difficulty = d },
              colors = chipColors,
              label = { Text(d.label) },
              modifier = Modifier.heightIn(min = 48.dp).testTag("ludo_diff_${d.id}"),
            )
          }
        }
        Text(
          text = difficulty.description,
          style = MaterialTheme.typography.bodySmall,
          color = tokens.secondaryText,
        )
      }
    }

    LudoPaceSelectorCard(
      selectedPace = gamePace,
      onSelectPace = onSelectPace,
      testTagPrefix = "ludo_setup_pace",
    )

    Surface(
      shape = RoundedCornerShape(tokens.radiusMd),
      color = tokens.elevatedPanel,
      border = BorderStroke(1.dp, tokens.border),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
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
              uncheckedThumbColor = tokens.secondaryText,
              uncheckedTrackColor = tokens.secondaryBg,
            ),
          modifier = Modifier.testTag("ludo_setup_sound_switch"),
        )
      }
    }

    Surface(
      shape = RoundedCornerShape(tokens.radiusMd),
      color = tokens.elevatedPanel,
      border = BorderStroke(1.dp, tokens.border),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(modifier = Modifier.padding(12.dp)) {
        TextButton(
          onClick = { showRules = !showRules },
          modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("ludo_setup_rules_toggle"),
        ) {
          Text(if (showRules) "Hide Rules" else "Rules & How to Play", color = tokens.mainText, modifier = Modifier.weight(1f))
          Icon(
            if (showRules) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
            contentDescription = null,
            tint = tokens.highlightBlue,
          )
        }
        AnimatedVisibility(visible = showRules) {
          LudoRulesText()
        }
      }
    }

    Button(
      onClick = {
        val setups =
          (0 until playerCount).map { idx ->
            val defaultLabel = if (controllers[idx] == LudoControllerType.COMPUTER) "Computer ${idx + 1}" else "Player ${idx + 1}"
            LudoPlayerSetup(name = names[idx].trim().ifBlank { defaultLabel }, controller = controllers[idx])
          }
        onStartGame(playerCount, setups, difficulty)
      },
      enabled = hasHuman,
      shape = RoundedCornerShape(tokens.radiusMd),
      colors = ButtonDefaults.buttonColors(containerColor = tokens.primaryBlue, contentColor = Color.White),
      modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("ludo_start_game_btn"),
    ) {
      Icon(Icons.Outlined.PlayArrow, contentDescription = null)
      Spacer(Modifier.width(8.dp))
      Text("START GAME", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
    }

    OutlinedButton(
      onClick = onBackToGames,
      shape = RoundedCornerShape(tokens.radiusMd),
      border = BorderStroke(1.dp, tokens.border),
      colors = ButtonDefaults.outlinedButtonColors(contentColor = tokens.secondaryText),
      modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("ludo_setup_back_btn"),
    ) {
      Text("Back to Games")
    }
    Spacer(Modifier.height(8.dp))
  }
}

@Composable
fun LudoRulesText() {
  val tokens = LocalLudoTokens.current
  Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 6.dp)) {
    val lines =
      listOf(
        "• Roll a 6 to move a token out of your home base onto your start square (the 6 is consumed on entry).",
        "• Rolling a 6 grants an extra roll. A third consecutive 6 forfeits that turn.",
        "• Land on an opponent's single unprotected token to send it back to their base. Captures do not grant an extra roll.",
        "• Start squares and star squares are safe from capture. Colored home lanes are always safe.",
        "• Two or more same-color tokens on a shared square form a blockade that opponents cannot land on or cross.",
        "• You must roll the exact number to enter the center home. First player with all 4 tokens home wins.",
      )
    lines.forEach { line ->
      Text(line, style = MaterialTheme.typography.bodySmall, color = tokens.secondaryText)
    }
  }
}
