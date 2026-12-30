package com.example.ui.hub

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.lanfilebox.hub.LudoColor
import com.example.lanfilebox.hub.LudoEngine
import com.example.lanfilebox.hub.LudoGameState
import com.example.lanfilebox.hub.LudoGridCoord
import com.example.lanfilebox.hub.LudoPhase
import com.example.lanfilebox.hub.LudoPosition
import com.example.lanfilebox.hub.LudoToken
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

/**
 * Single shared coordinate model for drawing, hit-testing, token placement,
 * destination previews, and animation paths on the 15x15 Ludo board.
 */
data class LudoBoardGeometry(
  val canvasWidth: Float,
  val canvasHeight: Float,
) {
  val boardDim: Float = min(canvasWidth, canvasHeight)
  val cell: Float = boardDim / 15f
  val ox: Float = (canvasWidth - boardDim) / 2f
  val oy: Float = (canvasHeight - boardDim) / 2f

  fun cellTopLeft(coord: LudoGridCoord): Offset =
    Offset(ox + coord.col * cell, oy + coord.row * cell)

  fun cellCenter(coord: LudoGridCoord): Offset =
    Offset(ox + (coord.col + 0.5f) * cell, oy + (coord.row + 0.5f) * cell)

  fun gridPointCenter(gridOffset: Offset): Offset =
    Offset(ox + gridOffset.x * cell, oy + gridOffset.y * cell)

  fun hitRadius(): Float = cell * 1.35f
}

private data class RenderedTokenPos(
  val token: LudoToken,
  val center: Offset,
  val radius: Float,
  val isLegal: Boolean,
  val isPressed: Boolean,
  val isReturningHome: Boolean,
)

@Composable
fun LudoBoardCanvas(
  state: LudoGameState,
  animatingTokenId: String?,
  animatingCoord: Offset?, // grid coordinate (col + 0.5f, row + 0.5f)
  returningCaptureTokenId: String? = null,
  returningCaptureCoord: Offset? = null,
  interactive: Boolean,
  onTokenTap: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val tokens = LocalLudoTokens.current
  val reducedMotion = rememberLudoReducedMotion()
  val legalSet =
    if (interactive && state.phase == LudoPhase.AWAITING_TOKEN_SELECTION) state.legalTokenIds.toSet()
    else emptySet()
  val hasLegalHighlight = legalSet.isNotEmpty()

  val pulseAlpha =
    when {
      !hasLegalHighlight -> 0f
      reducedMotion -> 0.92f
      else -> {
        val transition = rememberInfiniteTransition(label = "ludo_legal_pulse")
        val animated by transition.animateFloat(
          initialValue = 0.45f,
          targetValue = 1.0f,
          animationSpec = infiniteRepeatable(tween(tokens.legalPulseMs, easing = FastOutSlowInEasing), RepeatMode.Reverse),
          label = "pulse_alpha",
        )
        animated
      }
    }

  var pressedTokenId by remember { mutableStateOf<String?>(null) }

  // Reusable Paint avoids per-frame allocations inside Canvas onDraw.
  val tokenLabelPaint = remember {
    android.graphics.Paint().apply {
      isAntiAlias = true
      textAlign = android.graphics.Paint.Align.CENTER
      typeface = android.graphics.Typeface.DEFAULT_BOLD
    }
  }
  val finishCountPaint = remember {
    android.graphics.Paint().apply {
      isAntiAlias = true
      textAlign = android.graphics.Paint.Align.CENTER
      typeface = android.graphics.Typeface.DEFAULT_BOLD
    }
  }

  val activePlayerDesc = "${state.activePlayer.name} (${state.activePlayer.color.displayName})"
  val legalTokens = remember(state.tokens, legalSet) { state.tokens.filter { it.id in legalSet } }
  val legalCountDesc =
    if (legalTokens.isNotEmpty()) "${legalTokens.size} movable token(s): ${legalTokens.joinToString { "#${it.slot + 1}" }}"
    else "no movable tokens"

  val a11yActions =
    remember(legalTokens, interactive) {
      if (!interactive) emptyList()
      else {
        legalTokens.map { t ->
          val locLabel =
            when (val pos = t.position) {
              LudoPosition.Yard -> "in yard"
              is LudoPosition.Track -> "track step ${pos.progress + 1}"
              is LudoPosition.HomeLane -> "home lane step ${pos.step + 1}"
              LudoPosition.Finished -> "finished"
            }
          CustomAccessibilityAction("Move ${t.owner.displayName} token ${t.slot + 1} ($locLabel)") {
            onTokenTap(t.id)
            true
          }
        }
      }
    }

  val blockades = remember(state.tokens) { LudoEngine.blockadesByColor(state) }

  Box(
    modifier =
      modifier
        .aspectRatio(1f)
        .clip(RoundedCornerShape(tokens.radiusLg))
        .background(tokens.elevatedPanel)
        .border(2.dp, tokens.border, RoundedCornerShape(tokens.radiusLg))
        .padding(5.dp)
        .testTag("ludo_board_canvas")
        .semantics {
          contentDescription = "Ludo board. Turn ${state.turnNumber}, $activePlayerDesc, $legalCountDesc."
          if (a11yActions.isNotEmpty()) {
            customActions = a11yActions
          }
        },
  ) {
    Canvas(
      modifier =
        Modifier.fillMaxSize()
          .pointerInput(
            state.tokens,
            legalSet,
            interactive,
            animatingTokenId,
            animatingCoord,
            returningCaptureTokenId,
            returningCaptureCoord,
          ) {
            if (!interactive || legalSet.isEmpty()) {
              pressedTokenId = null
              return@pointerInput
            }
            detectTapGestures(
              onPress = { tapOffset ->
                val geom = LudoBoardGeometry(size.width.toFloat(), size.height.toFloat())
                val rendered =
                  computeRenderedTokens(
                    state = state,
                    geom = geom,
                    legalSet = legalSet,
                    pressedTokenId = null,
                    animatingTokenId = animatingTokenId,
                    animatingCoord = animatingCoord,
                    returningCaptureTokenId = returningCaptureTokenId,
                    returningCaptureCoord = returningCaptureCoord,
                  )
                val hit =
                  rendered
                    .filter { it.isLegal }
                    .minByOrNull { hypot(it.center.x - tapOffset.x, it.center.y - tapOffset.y) }
                if (hit != null && hypot(hit.center.x - tapOffset.x, hit.center.y - tapOffset.y) <= geom.hitRadius()) {
                  pressedTokenId = hit.token.id
                  tryAwaitRelease()
                  pressedTokenId = null
                }
              },
              onTap = { tapOffset ->
                val geom = LudoBoardGeometry(size.width.toFloat(), size.height.toFloat())
                val rendered =
                  computeRenderedTokens(
                    state = state,
                    geom = geom,
                    legalSet = legalSet,
                    pressedTokenId = null,
                    animatingTokenId = animatingTokenId,
                    animatingCoord = animatingCoord,
                    returningCaptureTokenId = returningCaptureTokenId,
                    returningCaptureCoord = returningCaptureCoord,
                  )
                val hit =
                  rendered
                    .filter { it.isLegal }
                    .minByOrNull { hypot(it.center.x - tapOffset.x, it.center.y - tapOffset.y) }
                if (hit != null && hypot(hit.center.x - tapOffset.x, hit.center.y - tapOffset.y) <= geom.hitRadius()) {
                  onTokenTap(hit.token.id)
                }
              },
            )
          },
    ) {
      val geom = LudoBoardGeometry(size.width, size.height)
      val boardDim = geom.boardDim
      val cell = geom.cell
      val ox = geom.ox
      val oy = geom.oy

      // Premium tabletop construction: soft contact shadow, stone-colour rim,
      // fine lower-right bevel, then a warm ivory playing surface.
      drawRoundRect(
        color = tokens.boardRimShadow.copy(alpha = 0.72f),
        topLeft = Offset(ox + cell * 0.035f, oy + cell * 0.12f),
        size = Size(boardDim - cell * 0.01f, boardDim - cell * 0.01f),
        cornerRadius = CornerRadius(cell * 0.46f, cell * 0.46f),
      )
      drawRoundRect(
        brush = androidx.compose.ui.graphics.Brush.linearGradient(
          colors = listOf(Color.White, tokens.boardRim, tokens.boardRimShadow.copy(alpha = 0.72f)),
          start = Offset(ox, oy),
          end = Offset(ox + boardDim, oy + boardDim),
        ),
        topLeft = Offset(ox, oy),
        size = Size(boardDim, boardDim),
        cornerRadius = CornerRadius(cell * 0.46f, cell * 0.46f),
      )
      drawRoundRect(
        color = tokens.boardTrackEdge.copy(alpha = 0.9f),
        topLeft = Offset(ox + cell * 0.075f, oy + cell * 0.075f),
        size = Size(boardDim - cell * 0.15f, boardDim - cell * 0.15f),
        cornerRadius = CornerRadius(cell * 0.38f, cell * 0.38f),
      )
      drawRoundRect(
        brush = androidx.compose.ui.graphics.Brush.linearGradient(
          colors = listOf(Color(0xFFFFFDF7), tokens.boardSurface, Color(0xFFECE8DE)),
          start = Offset(ox + cell * 0.1f, oy + cell * 0.1f),
          end = Offset(ox + boardDim - cell * 0.1f, oy + boardDim - cell * 0.1f),
        ),
        topLeft = Offset(ox + cell * 0.11f, oy + cell * 0.11f),
        size = Size(boardDim - cell * 0.22f, boardDim - cell * 0.22f),
        cornerRadius = CornerRadius(cell * 0.34f, cell * 0.34f),
      )

      // Four 6x6 corner yards
      drawYard(LudoColor.RED, 0, 0, cell, ox, oy, state.players.any { it.color == LudoColor.RED }, state.activePlayer.color == LudoColor.RED && state.winner == null, tokens)
      drawYard(LudoColor.GREEN, 0, 9, cell, ox, oy, state.players.any { it.color == LudoColor.GREEN }, state.activePlayer.color == LudoColor.GREEN && state.winner == null, tokens)
      drawYard(LudoColor.YELLOW, 9, 9, cell, ox, oy, state.players.any { it.color == LudoColor.YELLOW }, state.activePlayer.color == LudoColor.YELLOW && state.winner == null, tokens)
      drawYard(LudoColor.BLUE, 9, 0, cell, ox, oy, state.players.any { it.color == LudoColor.BLUE }, state.activePlayer.color == LudoColor.BLUE && state.winner == null, tokens)

      // Shared 52-cell track
      LudoEngine.TRACK_COORDS.forEachIndexed { globalIdx, coord ->
        val startOwner = LudoColor.entries.firstOrNull { it.startIndex == globalIdx }
        val isStarSafe = globalIdx in LudoEngine.STAR_SAFE_CELLS
        val fill = if (isStarSafe) tokens.boardSafeCellTint else tokens.boardTrackTile
        val left = ox + coord.col * cell
        val top = oy + coord.row * cell
        // Every tile has a tiny lower-right side wall and a bright upper face.
        val tileInset = cell * 0.055f
        val tileSize = Size(cell - tileInset * 2f, cell - tileInset * 2f)
        val tileTopLeft = Offset(left + tileInset, top + tileInset)
        drawRoundRect(
          color = tokens.boardTrackShadow.copy(alpha = 0.55f),
          topLeft = Offset(tileTopLeft.x + cell * 0.025f, tileTopLeft.y + cell * 0.045f),
          size = tileSize,
          cornerRadius = CornerRadius(cell * 0.10f, cell * 0.10f),
        )
        drawRoundRect(
          color = tokens.boardTrackEdge,
          topLeft = tileTopLeft,
          size = tileSize,
          cornerRadius = CornerRadius(cell * 0.10f, cell * 0.10f),
        )
        drawRoundRect(
          brush = androidx.compose.ui.graphics.Brush.linearGradient(
            colors = listOf(Color.White, fill, Color(0xFFF0EDE5)),
            start = Offset(left, top),
            end = Offset(left + cell, top + cell),
          ),
          topLeft = Offset(tileTopLeft.x, tileTopLeft.y - cell * 0.018f),
          size = Size(tileSize.width - cell * 0.015f, tileSize.height - cell * 0.015f),
          cornerRadius = CornerRadius(cell * 0.095f, cell * 0.095f),
        )
        drawRoundRect(
          color = Color.White.copy(alpha = 0.82f),
          topLeft = Offset(tileTopLeft.x + cell * 0.035f, tileTopLeft.y + cell * 0.035f),
          size = Size(tileSize.width - cell * 0.07f, tileSize.height - cell * 0.07f),
          cornerRadius = CornerRadius(cell * 0.075f, cell * 0.075f),
          style = Stroke(width = (cell * 0.018f).coerceAtLeast(0.7f)),
        )
        if (startOwner != null) {
          val cx = left + cell / 2f
          val cy = top + cell / 2f
          drawCircle(
            color = tokens.playerColor(startOwner).copy(alpha = 0.25f),
            radius = cell * 0.34f,
            center = Offset(cx, cy),
          )
          drawStartDirectionChevron(Offset(cx, cy), cell * 0.22f, startOwner, tokens.playerColor(startOwner))
        } else if (isStarSafe) {
          drawStar(
            center = Offset(left + cell / 2f, top + cell / 2f),
            outerRadius = cell * 0.30f,
            innerRadius = cell * 0.135f,
            color = tokens.boardStarIcon,
          )
        }
      }

      // Colored private home lanes
      LudoColor.entries.forEach { color ->
        val laneColor = tokens.playerColor(color)
        for (step in 0 until LudoGameState.HOME_LANE_LENGTH) {
          val c = LudoEngine.homeLaneCoord(color, step)
          val left = ox + c.col * cell
          val top = oy + c.row * cell
          drawRoundRect(
            color = tokens.boardTrackShadow.copy(alpha = 0.42f),
            topLeft = Offset(left + cell * 0.045f, top + cell * 0.065f),
            size = Size(cell * 0.91f, cell * 0.91f),
            cornerRadius = CornerRadius(cell * 0.08f, cell * 0.08f),
          )
          drawRoundRect(
            color = laneColor.copy(alpha = 0.20f),
            topLeft = Offset(left + cell * 0.035f, top + cell * 0.035f),
            size = Size(cell * 0.93f, cell * 0.93f),
            cornerRadius = CornerRadius(cell * 0.08f, cell * 0.08f),
          )
          drawCircle(
            brush = androidx.compose.ui.graphics.Brush.radialGradient(
              colors = listOf(Color.White, laneColor, Color(color.darkHex)),
              center = Offset(left + cell * 0.43f, top + cell * 0.42f),
              radius = cell * 0.31f,
            ),
            radius = cell * 0.19f,
            center = Offset(left + cell / 2f, top + cell / 2f),
          )
        }
      }

      // Center 3x3 home finish triangles with per-color finished counter
      drawCenterFinish(
        left = ox + 6 * cell,
        top = oy + 6 * cell,
        size = cell * 3f,
        state = state,
        tokens = tokens,
        countPaint = finishCountPaint,
      )

      // Blockade shield indicators on shared track squares with 2+ same-color tokens
      blockades.forEach { (globalCell, ownerColor) ->
        val coord = LudoEngine.TRACK_COORDS[globalCell]
        val cx = ox + (coord.col + 0.5f) * cell
        val cy = oy + (coord.row + 0.5f) * cell
        drawCircle(
          color = tokens.playerColor(ownerColor).copy(alpha = 0.20f),
          radius = cell * 0.46f,
          center = Offset(cx, cy),
        )
        drawCircle(
          color = tokens.playerColor(ownerColor),
          radius = cell * 0.46f,
          center = Offset(cx, cy),
          style = Stroke(width = (cell * 0.07f).coerceAtLeast(2f)),
        )
      }

      // Legal destination preview when a movable token is pressed
      val previewId = pressedTokenId
      val curDie = state.currentDie
      if (previewId != null && curDie != null && previewId in legalSet) {
        val tok = state.tokens.firstOrNull { it.id == previewId }
        val dest = tok?.let { LudoEngine.computeDestination(it.owner, it.position, curDie) }
        if (tok != null && dest != null) {
          val destCenter =
            when (dest) {
              is LudoPosition.Track -> {
                val g = LudoEngine.globalTrackIndex(tok.owner, dest.progress)
                geom.cellCenter(LudoEngine.TRACK_COORDS[g])
              }
              is LudoPosition.HomeLane -> geom.cellCenter(LudoEngine.homeLaneCoord(tok.owner, dest.step))
              LudoPosition.Finished -> Offset(ox + 7.5f * cell, oy + 7.5f * cell)
              LudoPosition.Yard -> geom.cellCenter(LudoEngine.yardCoord(tok.owner, tok.slot))
            }
          drawCircle(
            color = tokens.highlightBlue.copy(alpha = 0.28f),
            radius = cell * 0.44f,
            center = destCenter,
          )
          drawCircle(
            color = tokens.highlightBlue,
            radius = cell * 0.44f,
            center = destCenter,
            style = Stroke(width = (cell * 0.08f).coerceAtLeast(2.5f)),
          )
        }
      }

      // Tokens (legal tokens and actively moving tokens rendered last so they stay on top)
      val rendered =
        computeRenderedTokens(
          state = state,
          geom = geom,
          legalSet = legalSet,
          pressedTokenId = pressedTokenId,
          animatingTokenId = animatingTokenId,
          animatingCoord = animatingCoord,
          returningCaptureTokenId = returningCaptureTokenId,
          returningCaptureCoord = returningCaptureCoord,
        )
      val sorted =
        rendered.sortedBy { item ->
          when {
            item.token.id == animatingTokenId || item.isReturningHome -> 2
            item.isLegal -> 1
            else -> 0
          }
        }
      sorted.forEach { item ->
        drawToken(item, pulseAlpha, tokens, tokenLabelPaint)
      }
    }
  }
}

private fun DrawScope.drawYard(
  color: LudoColor,
  startRow: Int,
  startCol: Int,
  cell: Float,
  ox: Float,
  oy: Float,
  activeSeat: Boolean,
  isCurrentTurn: Boolean,
  tokens: LudoThemeTokens,
) {
  val left = ox + startCol * cell
  val top = oy + startRow * cell
  val yardSize = cell * 6f
  val fill = if (activeSeat) tokens.playerColor(color) else tokens.boardInactiveYard
  val dark = Color(color.darkHex)

  // Raised coloured base with a restrained top-to-bottom material gradient.
  drawRoundRect(
    color = Color.Black.copy(alpha = 0.20f),
    topLeft = Offset(left + cell * 0.07f, top + cell * 0.12f),
    size = Size(yardSize - cell * 0.04f, yardSize - cell * 0.04f),
    cornerRadius = CornerRadius(cell * 0.48f, cell * 0.48f),
  )
  drawRoundRect(
    brush = androidx.compose.ui.graphics.Brush.linearGradient(
      colors = listOf(fill.copy(alpha = if (activeSeat) 1f else 0.78f), dark.copy(alpha = if (activeSeat) 0.88f else 0.52f)),
      start = Offset(left, top),
      end = Offset(left + yardSize, top + yardSize),
    ),
    topLeft = Offset(left, top),
    size = Size(yardSize, yardSize),
    cornerRadius = CornerRadius(cell * 0.42f, cell * 0.42f),
  )
  drawRoundRect(
    color = if (isCurrentTurn && activeSeat) Color.White.copy(alpha = 0.96f) else Color.White.copy(alpha = 0.20f),
    topLeft = Offset(left + cell * 0.10f, top + cell * 0.10f),
    size = Size(yardSize - cell * 0.20f, yardSize - cell * 0.20f),
    cornerRadius = CornerRadius(cell * 0.34f, cell * 0.34f),
    style = Stroke(width = if (isCurrentTurn && activeSeat) (cell * 0.13f).coerceAtLeast(3f) else 1.4f),
  )

  // Recessed four-token tray: bright inner surface, defined edge and four sockets.
  val innerPad = cell * 0.88f
  val trayLeft = left + innerPad
  val trayTop = top + innerPad
  val traySize = yardSize - innerPad * 2f
  val trayRadius = cell * 0.48f
  drawRoundRect(
    color = Color.Black.copy(alpha = 0.22f),
    topLeft = Offset(trayLeft, trayTop + cell * 0.10f),
    size = Size(traySize, traySize),
    cornerRadius = CornerRadius(trayRadius, trayRadius),
  )
  drawRoundRect(
    color = tokens.playerPale(color).copy(alpha = if (activeSeat) 1f else 0.88f),
    topLeft = Offset(trayLeft, trayTop),
    size = Size(traySize, traySize),
    cornerRadius = CornerRadius(trayRadius, trayRadius),
  )
  drawRoundRect(
    color = dark.copy(alpha = 0.40f),
    topLeft = Offset(trayLeft, trayTop),
    size = Size(traySize, traySize),
    cornerRadius = CornerRadius(trayRadius, trayRadius),
    style = Stroke(width = (cell * 0.055f).coerceAtLeast(1.2f)),
  )

  for (slot in 0..3) {
    val sc = LudoEngine.yardCoord(color, slot)
    val cx = ox + (sc.col + 0.5f) * cell
    val cy = oy + (sc.row + 0.5f) * cell
    val socketRadius = cell * 0.39f
    // Broad recessed socket ring (token footprint remains substantially smaller).
    drawCircle(color = dark.copy(alpha = 0.20f), radius = socketRadius, center = Offset(cx + cell * 0.025f, cy + cell * 0.055f))
    drawCircle(
      brush = androidx.compose.ui.graphics.Brush.radialGradient(
        colors = listOf(Color.White, Color(0xFFE8E4DA), fill.copy(alpha = 0.24f)),
        center = Offset(cx - cell * 0.20f, cy - cell * 0.22f),
        radius = socketRadius * 1.65f,
      ),
      radius = socketRadius,
      center = Offset(cx, cy),
    )
    drawCircle(
      color = dark.copy(alpha = 0.34f),
      radius = socketRadius * 0.91f,
      center = Offset(cx, cy),
      style = Stroke(width = (cell * 0.045f).coerceAtLeast(1.1f)),
    )
    drawCircle(
      color = Color.White.copy(alpha = 0.58f),
      radius = socketRadius * 0.78f,
      center = Offset(cx - cell * 0.045f, cy - cell * 0.045f),
      style = Stroke(width = (cell * 0.025f).coerceAtLeast(0.8f)),
    )
  }
}

private fun DrawScope.drawStartDirectionChevron(
  center: Offset,
  r: Float,
  owner: LudoColor,
  color: Color,
) {
  // Points along owner's clockwise departure direction from their start square.
  val angleRad =
    when (owner) {
      LudoColor.RED -> 0.0 // right
      LudoColor.GREEN -> PI / 2.0 // down
      LudoColor.YELLOW -> PI // left
      LudoColor.BLUE -> -PI / 2.0 // up
    }
  val tip = Offset(center.x + (cos(angleRad) * r).toFloat(), center.y + (sin(angleRad) * r).toFloat())
  val leftWing = Offset(center.x + (cos(angleRad + 2.35) * r * 0.9f).toFloat(), center.y + (sin(angleRad + 2.35) * r * 0.9f).toFloat())
  val rightWing = Offset(center.x + (cos(angleRad - 2.35) * r * 0.9f).toFloat(), center.y + (sin(angleRad - 2.35) * r * 0.9f).toFloat())
  val p = Path().apply {
    moveTo(leftWing.x, leftWing.y)
    lineTo(tip.x, tip.y)
    lineTo(rightWing.x, rightWing.y)
  }
  drawPath(
    path = p,
    color = color,
    style = Stroke(width = (r * 0.42f).coerceAtLeast(2.2f), cap = StrokeCap.Round, join = StrokeJoin.Round),
  )
}

private fun DrawScope.drawCenterFinish(
  left: Float,
  top: Float,
  size: Float,
  state: LudoGameState,
  tokens: LudoThemeTokens,
  countPaint: android.graphics.Paint,
) {
  val center = Offset(left + size / 2f, top + size / 2f)
  val tl = Offset(left, top)
  val tr = Offset(left + size, top)
  val br = Offset(left + size, top + size)
  val bl = Offset(left, top + size)

  fun tri(a: Offset, b: Offset, c: Offset, fill: Color) {
    val p = Path().apply {
      moveTo(a.x, a.y)
      lineTo(b.x, b.y)
      lineTo(c.x, c.y)
      close()
    }
    drawPath(p, color = fill)
    drawPath(p, color = Color.White, style = Stroke(width = 2f))
  }

  tri(tl, bl, center, tokens.redPlayer)
  tri(tl, tr, center, tokens.greenPlayer)
  tri(tr, br, center, tokens.yellowPlayer)
  tri(bl, br, center, tokens.bluePlayer)

  // Raised centre rosette visually joins the four coloured home lanes.
  drawCircle(color = Color.Black.copy(alpha = 0.20f), radius = size * 0.19f, center = Offset(center.x, center.y + size * 0.018f))
  drawCircle(color = tokens.mainBg, radius = size * 0.175f, center = center)
  drawCircle(color = Color.White, radius = size * 0.145f, center = center)
  drawCircle(color = tokens.primaryBlue, radius = size * 0.105f, center = center)
  drawCircle(color = Color.White.copy(alpha = 0.88f), radius = size * 0.072f, center = center, style = Stroke(width = (size * 0.018f).coerceAtLeast(1f)))
  drawStar(center, size * 0.060f, size * 0.027f, Color.White)

  // Show finished counts inside active players' finish triangles
  state.players.forEach { player ->
    val finished = state.finishedCount(player.color)
    if (finished > 0) {
      val labelPos =
        when (player.color) {
          LudoColor.RED -> Offset(left + size * 0.22f, center.y)
          LudoColor.GREEN -> Offset(center.x, top + size * 0.23f)
          LudoColor.YELLOW -> Offset(left + size * 0.78f, center.y)
          LudoColor.BLUE -> Offset(center.x, top + size * 0.79f)
        }
      drawCircle(color = tokens.mainBg.copy(alpha = 0.85f), radius = size * 0.095f, center = labelPos)
      countPaint.textSize = (size * 0.115f).coerceAtLeast(10f)
      countPaint.color = android.graphics.Color.WHITE
      val textY = labelPos.y - (countPaint.descent() + countPaint.ascent()) / 2f
      drawContext.canvas.nativeCanvas.drawText(finished.toString(), labelPos.x, textY, countPaint)
    }
  }
}

private fun DrawScope.drawStar(center: Offset, outerRadius: Float, innerRadius: Float, color: Color) {
  val path = Path()
  for (i in 0 until 10) {
    val angle = -PI / 2.0 + i * PI / 5.0
    val r = if (i % 2 == 0) outerRadius else innerRadius
    val x = center.x + (cos(angle) * r).toFloat()
    val y = center.y + (sin(angle) * r).toFloat()
    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
  }
  path.close()
  drawPath(path, color = color)
}

private fun DrawScope.drawToken(
  item: RenderedTokenPos,
  pulseAlpha: Float,
  tokens: LudoThemeTokens,
  labelPaint: android.graphics.Paint,
) {
  val fill = tokens.playerColor(item.token.owner)
  val rim = Color(item.token.owner.darkHex)
  val cx = item.center.x
  val cy = item.center.y
  val r = if (item.isPressed) item.radius * 1.12f else item.radius

  if (item.isReturningHome) {
    drawCircle(
      color = Color.White.copy(alpha = 0.85f),
      radius = r * 1.35f,
      center = item.center,
      style = Stroke(width = (r * 0.25f).coerceAtLeast(2.5f)),
    )
  }

  if (item.isLegal) {
    drawCircle(
      color = tokens.highlightBlue.copy(alpha = pulseAlpha * 0.36f),
      radius = r * 1.48f,
      center = item.center,
    )
    drawCircle(
      color = Color.White.copy(alpha = pulseAlpha),
      radius = r * 1.34f,
      center = item.center,
      style = Stroke(width = (r * 0.26f).coerceAtLeast(3f)),
    )
    drawCircle(
      color = tokens.mainBg.copy(alpha = pulseAlpha * 0.85f),
      radius = r * 1.48f,
      center = item.center,
      style = Stroke(width = 2.2f),
    )
  }

  // Contact shadow and dark moulded side wall, both offset to lower-right.
  drawCircle(
    color = Color.Black.copy(alpha = if (item.isPressed) 0.42f else 0.32f),
    radius = r * 1.03f,
    center = Offset(cx + r * 0.12f, cy + r * 0.23f),
  )
  drawCircle(color = rim, radius = r * 0.98f, center = Offset(cx + r * 0.035f, cy + r * 0.075f))
  drawCircle(color = Color.White.copy(alpha = 0.94f), radius = r * 0.94f, center = Offset(cx - r * 0.015f, cy - r * 0.025f))
  // Glossy moulded top face with upper-left key-light reflection.
  drawCircle(
    brush = androidx.compose.ui.graphics.Brush.radialGradient(
      colors = listOf(Color.White.copy(alpha = 0.50f), fill, rim),
      center = Offset(cx - r * 0.34f, cy - r * 0.38f),
      radius = r * 1.42f,
    ),
    radius = r * 0.86f,
    center = Offset(cx - r * 0.015f, cy - r * 0.035f),
  )
  drawCircle(
    color = Color.White.copy(alpha = 0.30f),
    radius = r * 0.23f,
    center = Offset(cx - r * 0.28f, cy - r * 0.36f),
  )
  // Small raised centre boss gives each piece a physical, recognisable mould.
  drawCircle(color = rim.copy(alpha = 0.62f), radius = r * 0.25f, center = Offset(cx + r * 0.015f, cy + r * 0.025f))
  drawCircle(
    brush = androidx.compose.ui.graphics.Brush.radialGradient(
      colors = listOf(Color.White.copy(alpha = 0.72f), fill, rim.copy(alpha = 0.72f)),
      center = Offset(cx - r * 0.08f, cy - r * 0.10f),
      radius = r * 0.34f,
    ),
    radius = r * 0.20f,
    center = Offset(cx - r * 0.005f, cy - r * 0.005f),
  )
  drawCircle(color = rim.copy(alpha = 0.72f), radius = r * 0.86f, center = item.center, style = Stroke(width = (r * 0.045f).coerceAtLeast(0.8f)))

  // Accessible numeric identity ("1".."4") so tokens never rely on color alone
  labelPaint.textSize = (r * 1.05f).coerceAtLeast(10f)
  labelPaint.color =
    if (item.token.owner == LudoColor.YELLOW) android.graphics.Color.rgb(17, 24, 39)
    else android.graphics.Color.WHITE
  val textY = cy - (labelPaint.descent() + labelPaint.ascent()) / 2f
  drawContext.canvas.nativeCanvas.drawText((item.token.slot + 1).toString(), cx, textY, labelPaint)
}

private fun computeRenderedTokens(
  state: LudoGameState,
  geom: LudoBoardGeometry,
  legalSet: Set<String>,
  pressedTokenId: String?,
  animatingTokenId: String?,
  animatingCoord: Offset?,
  returningCaptureTokenId: String?,
  returningCaptureCoord: Offset?,
): List<RenderedTokenPos> {
  val cell = geom.cell
  val grouped = mutableMapOf<LudoGridCoord, MutableList<LudoToken>>()
  val animating = mutableListOf<RenderedTokenPos>()

  state.tokens.forEach { t ->
    when {
      t.id == animatingTokenId && animatingCoord != null -> {
        animating +=
          RenderedTokenPos(
            token = t,
            center = geom.gridPointCenter(animatingCoord),
            radius = cell * 0.39f,
            isLegal = false,
            isPressed = false,
            isReturningHome = false,
          )
      }
      t.id == returningCaptureTokenId && returningCaptureCoord != null -> {
        animating +=
          RenderedTokenPos(
            token = t,
            center = geom.gridPointCenter(returningCaptureCoord),
            radius = cell * 0.35f,
            isLegal = false,
            isPressed = false,
            isReturningHome = true,
          )
      }
      t.position is LudoPosition.Finished -> {
        // Finished tokens are summarized inside the center triangles so they don't clutter track edges.
      }
      else -> {
        val coord = LudoEngine.boardCoordFor(t)
        grouped.getOrPut(coord) { mutableListOf() }.add(t)
      }
    }
  }

  val out = mutableListOf<RenderedTokenPos>()
  for ((coord, list) in grouped) {
    val baseCenter = geom.cellCenter(coord)
    val baseCx = baseCenter.x
    val baseCy = baseCenter.y
    val isYard = list.any { it.position is LudoPosition.Yard }
    if (list.size == 1 || isYard) {
      list.forEach { t ->
        out +=
          RenderedTokenPos(
            token = t,
            center = baseCenter,
            radius = cell * (if (isYard) 0.35f else 0.40f),
            isLegal = t.id in legalSet,
            isPressed = t.id == pressedTokenId,
            isReturningHome = false,
          )
      }
    } else {
      val r = cell * (if (list.size <= 2) 0.275f else 0.225f)
      val spread = cell * (if (list.size <= 2) 0.195f else 0.205f)
      list.forEachIndexed { idx, t ->
        val dx =
          when {
            list.size == 2 -> if (idx == 0) -spread else spread
            idx % 2 == 0 -> -spread
            else -> spread
          }
        val dy =
          when {
            list.size == 2 -> 0f
            idx < 2 -> -spread
            else -> spread
          }
        out +=
          RenderedTokenPos(
            token = t,
            center = Offset(baseCx + dx, baseCy + dy),
            radius = r,
            isLegal = t.id in legalSet,
            isPressed = t.id == pressedTokenId,
            isReturningHome = false,
          )
      }
    }
  }
  return out + animating
}
