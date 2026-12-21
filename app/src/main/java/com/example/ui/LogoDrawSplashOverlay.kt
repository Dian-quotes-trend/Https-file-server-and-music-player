package com.example.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import kotlinx.coroutines.delay

/**
 * Full-screen "Logo draw" launch overlay:
 * 1) Traces the rounded-square frame and inner server-browser strokes with PathMeasure.
 * 2) Cross-fades the frame into a solid brand fill while inverting inner glyph strokes.
 * 3) Reveals the LAN FileBox wordmark and creator credit.
 * 4) Holds briefly and fades cleanly into the walkthrough or main console.
 */
@Composable
fun LogoDrawSplashOverlay(
  onFinished: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val strokeProgress = remember { Animatable(0f) }
  val fillProgress = remember { Animatable(0f) }
  val wordmarkProgress = remember { Animatable(0f) }
  val exitProgress = remember { Animatable(0f) }
  var completed by remember { mutableStateOf(false) }

  fun finishOnce() {
    if (!completed) {
      completed = true
      onFinished()
    }
  }

  LaunchedEffect(Unit) {
    strokeProgress.animateTo(
      targetValue = 1f,
      animationSpec = tween(durationMillis = 650, easing = FastOutSlowInEasing),
    )
    fillProgress.animateTo(
      targetValue = 1f,
      animationSpec = tween(durationMillis = 300, easing = FastOutSlowInEasing),
    )
    wordmarkProgress.animateTo(
      targetValue = 1f,
      animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing),
    )
    delay(240L)
    exitProgress.animateTo(
      targetValue = 1f,
      animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing),
    )
    finishOnce()
  }

  val bgColor = MaterialTheme.colorScheme.background
  val glowColor = MaterialTheme.colorScheme.primaryContainer
  val primaryColor = MaterialTheme.colorScheme.primary
  val secondaryColor = MaterialTheme.colorScheme.secondary
  val onSurfaceColor = MaterialTheme.colorScheme.onBackground
  val mutedColor = MaterialTheme.colorScheme.onSurfaceVariant
  val onPrimaryContrast = MaterialTheme.colorScheme.background
  val logoContentDesc = stringResource(R.string.cd_launch_logo)

  val outerAlpha = 1f - exitProgress.value
  val contentScale = 1f + (exitProgress.value * 0.04f)
  val wordmarkOffsetY = (1f - wordmarkProgress.value) * 14f

  Box(
    modifier =
      modifier
        .fillMaxSize()
        .graphicsLayer { alpha = outerAlpha }
        .background(bgColor)
        .clickable(
          interactionSource = remember { MutableInteractionSource() },
          indication = null,
          onClick = ::finishOnce,
        )
        .windowInsetsPadding(WindowInsets.safeDrawing)
        .testTag("launch_splash_overlay"),
    contentAlignment = Alignment.Center,
  ) {
    // Subtle blueprint ambient radial glow behind the mark
    Canvas(modifier = Modifier.fillMaxSize()) {
      val radius = size.minDimension * 0.62f
      drawCircle(
        brush =
          Brush.radialGradient(
            colors = listOf(glowColor.copy(alpha = 0.48f), Color.Transparent),
            center = center,
            radius = radius,
          ),
        radius = radius,
        center = center,
      )
      // Faint outer technical guide ring
      drawCircle(
        color = primaryColor.copy(alpha = 0.07f * (0.4f + 0.6f * strokeProgress.value)),
        radius = size.minDimension * 0.34f,
        center = center,
        style = Stroke(width = 1.dp.toPx()),
      )
    }

    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.Center,
      modifier =
        Modifier.graphicsLayer {
          scaleX = contentScale
          scaleY = contentScale
        },
    ) {
      Canvas(
        modifier =
          Modifier.size(116.dp).semantics {
            contentDescription = logoContentDesc
          },
      ) {
        val w = size.width
        val h = size.height
        val pad = w * 0.09f
        val rectSize = w - pad * 2f
        val corner = w * 0.22f
        val strokeWidth = w * 0.048f

        // Build outer rounded-square path starting near top-center
        val outerPath =
          Path().apply {
            addRoundRect(
              RoundRect(
                rect = Rect(Offset(pad, pad), Size(rectSize, rectSize)),
                cornerRadius = CornerRadius(corner, corner),
              )
            )
          }

        // Inner server/browser window frame path
        val winLeft = w * 0.27f
        val winRight = w * 0.73f
        val winTop = h * 0.31f
        val winBottom = h * 0.69f
        val winPath =
          Path().apply {
            addRoundRect(
              RoundRect(
                rect = Rect(Offset(winLeft, winTop), Size(winRight - winLeft, winBottom - winTop)),
                cornerRadius = CornerRadius(w * 0.06f, w * 0.06f),
              )
            )
          }

        // Divider line inside browser window
        val dividerY = h * 0.43f
        val dividerPath =
          Path().apply {
            moveTo(winLeft, dividerY)
            lineTo(winRight, dividerY)
          }

        // File tray accent bar inside lower window
        val barY = h * 0.54f
        val barPath =
          Path().apply {
            moveTo(w * 0.36f, barY)
            lineTo(w * 0.64f, barY)
          }

        val bar2Y = h * 0.61f
        val bar2Path =
          Path().apply {
            moveTo(w * 0.36f, bar2Y)
            lineTo(w * 0.54f, bar2Y)
          }

        val pStroke = strokeProgress.value
        val pFill = fillProgress.value

        // Phase 2: Solid brand fill morphs in smoothly
        if (pFill > 0f) {
          drawRoundRect(
            brush =
              Brush.linearGradient(
                colors =
                  listOf(
                    primaryColor.copy(alpha = pFill),
                    lerp(primaryColor, secondaryColor, 0.35f).copy(alpha = pFill),
                  ),
                start = Offset(pad, pad),
                end = Offset(pad + rectSize, pad + rectSize),
              ),
            topLeft = Offset(pad, pad),
            size = Size(rectSize, rectSize),
            cornerRadius = CornerRadius(corner, corner),
          )
        }

        // Phase 1: Outer rounded-square stroke draw
        val outerSegment = Path()
        PathMeasure().apply {
          setPath(outerPath, forceClosed = false)
          getSegment(0f, length * pStroke.coerceIn(0f, 1f), outerSegment, true)
        }
        drawPath(
          path = outerSegment,
          color = primaryColor.copy(alpha = (1f - pFill * 0.65f).coerceAtLeast(0.35f)),
          style = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )

        // Inner glyph strokes draw slightly staggered behind the outer border
        val innerT = ((pStroke - 0.18f) / 0.82f).coerceIn(0f, 1f)
        val glyphColor = lerp(primaryColor, onPrimaryContrast, pFill)
        val innerStrokeWidth = w * 0.040f

        if (innerT > 0f) {
          val pm = PathMeasure()
          val seg = Path()

          pm.setPath(winPath, false)
          pm.getSegment(0f, pm.length * innerT, seg, true)
          drawPath(
            path = seg,
            color = glyphColor,
            style =
              Stroke(width = innerStrokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round),
          )

          val barT = ((innerT - 0.25f) / 0.75f).coerceIn(0f, 1f)
          if (barT > 0f) {
            listOf(dividerPath, barPath, bar2Path).forEach { linePath ->
              val lineSeg = Path()
              pm.setPath(linePath, false)
              pm.getSegment(0f, pm.length * barT, lineSeg, true)
              drawPath(
                path = lineSeg,
                color =
                  if (linePath === bar2Path) {
                    lerp(secondaryColor, onPrimaryContrast, pFill * 0.85f)
                  } else {
                    glyphColor
                  },
                style =
                  Stroke(
                    width = innerStrokeWidth * 0.85f,
                    cap = StrokeCap.Round,
                  ),
              )
            }
          }
        }
      }

      Spacer(modifier = Modifier.height(22.dp))

      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier =
          Modifier.offset(y = wordmarkOffsetY.dp).graphicsLayer {
            alpha = wordmarkProgress.value
          },
      ) {
        Text(
          text = stringResource(R.string.app_name),
          style =
            MaterialTheme.typography.headlineMedium.copy(
              fontWeight = FontWeight.Bold,
              letterSpacing = (-0.5).sp,
            ),
          color = onSurfaceColor,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
          text = stringResource(R.string.brand_credit),
          style = MaterialTheme.typography.bodyMedium,
          color = mutedColor,
        )
      }
    }
  }
}
