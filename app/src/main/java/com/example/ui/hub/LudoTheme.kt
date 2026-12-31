package com.example.ui.hub

import android.content.Context
import android.provider.Settings
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.RoundedCornerShape
import com.example.lanfilebox.hub.LudoColor

/**
 * Centralized Design 1 ("Modern & Clean") theme tokens for LAN FileBox Ludo.
 * Keeps colors, spacing, radii, elevation, and animation timings consistent across
 * setup, gameplay, pause, rules, recovery, and victory screens.
 */
@Immutable
data class LudoThemeTokens(
  val mainBg: Color = Color(0xFF071A3D),
  val secondaryBg: Color = Color(0xFF0B2450),
  val elevatedPanel: Color = Color(0xFF102F63),
  val cardBg: Color = Color(0xFF153B75),
  val primaryBlue: Color = Color(0xFF1677FF),
  val highlightBlue: Color = Color(0xFF35A0FF),
  val mainText: Color = Color(0xFFFFFFFF),
  val secondaryText: Color = Color(0xFFB9C9E5),
  val border: Color = Color(0xFF294D80),
  val redPlayer: Color = Color(0xFFF04452),
  val greenPlayer: Color = Color(0xFF18B95A),
  val yellowPlayer: Color = Color(0xFFF6C644),
  val bluePlayer: Color = Color(0xFF2685F5),
  val boardRim: Color = Color(0xFFD8D5CE),
  val boardRimShadow: Color = Color(0xFF77736B),
  val boardSurface: Color = Color(0xFFF4F1E9),
  val boardTrackTile: Color = Color(0xFFFFFEFA),
  val boardTrackEdge: Color = Color(0xFFD5D0C6),
  val boardTrackShadow: Color = Color(0xFFB8B1A5),
  val boardGridLine: Color = Color(0xFFD5D0C6),
  val boardSafeCellTint: Color = Color(0xFFF4F1E9),
  val boardStarIcon: Color = Color(0xFF3E5B88),
  val boardInactiveYard: Color = Color(0xFF476086),
  val scrim: Color = Color(0xB8041028),
  val spaceXs: Dp = 4.dp,
  val spaceSm: Dp = 8.dp,
  val spaceMd: Dp = 12.dp,
  val spaceLg: Dp = 16.dp,
  val radiusSm: Dp = 10.dp,
  val radiusMd: Dp = 14.dp,
  val radiusLg: Dp = 18.dp,
  val panelElevation: Dp = 4.dp,
  val diceRollDurationMs: Long = com.example.lanfilebox.hub.LudoDiceSpec.ROLL_DURATION_MS,
  val diceReducedMotionDurationMs: Long = com.example.lanfilebox.hub.LudoDiceSpec.REDUCED_MOTION_DURATION_MS,
  val diceRollStepMs: Long = 100L,
  val diceRollSteps: Int = com.example.lanfilebox.hub.LudoDiceSpec.TUMBLE_FRAMES,
  val tokenStepBaseMs: Long = 120L,
  val legalPulseMs: Int = 700,
) {
  fun playerColor(color: LudoColor): Color =
    when (color) {
      LudoColor.RED -> redPlayer
      LudoColor.GREEN -> greenPlayer
      LudoColor.YELLOW -> yellowPlayer
      LudoColor.BLUE -> bluePlayer
    }

  fun playerPale(color: LudoColor): Color =
    when (color) {
      LudoColor.RED -> Color(0xFFFDE8EA)
      LudoColor.GREEN -> Color(0xFFE2F7EB)
      LudoColor.YELLOW -> Color(0xFFFEF6DC)
      LudoColor.BLUE -> Color(0xFFE5F0FE)
    }

  fun onPlayerColor(color: LudoColor): Color =
    if (color == LudoColor.YELLOW) Color(0xFF111827) else Color.White
}

val DefaultLudoTokens = LudoThemeTokens()

val LocalLudoTokens = staticCompositionLocalOf { DefaultLudoTokens }

private val LudoDesign1ColorScheme =
  darkColorScheme(
    primary = DefaultLudoTokens.primaryBlue,
    onPrimary = Color.White,
    primaryContainer = DefaultLudoTokens.cardBg,
    onPrimaryContainer = DefaultLudoTokens.mainText,
    secondary = DefaultLudoTokens.highlightBlue,
    onSecondary = Color(0xFF061630),
    secondaryContainer = DefaultLudoTokens.elevatedPanel,
    onSecondaryContainer = DefaultLudoTokens.mainText,
    tertiary = DefaultLudoTokens.greenPlayer,
    onTertiary = Color.White,
    background = DefaultLudoTokens.mainBg,
    onBackground = DefaultLudoTokens.mainText,
    surface = DefaultLudoTokens.secondaryBg,
    onSurface = DefaultLudoTokens.mainText,
    surfaceVariant = DefaultLudoTokens.cardBg,
    onSurfaceVariant = DefaultLudoTokens.secondaryText,
    surfaceContainerLowest = DefaultLudoTokens.mainBg,
    surfaceContainerLow = DefaultLudoTokens.secondaryBg,
    surfaceContainer = DefaultLudoTokens.elevatedPanel,
    surfaceContainerHigh = DefaultLudoTokens.cardBg,
    surfaceContainerHighest = Color(0xFF1B478A),
    outline = DefaultLudoTokens.border,
    outlineVariant = DefaultLudoTokens.border,
    error = Color(0xFFFF6B76),
    onError = Color(0xFF2B070C),
  )

private val LudoShapes =
  Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
  )

@Composable
fun LudoDesignTheme(
  tokens: LudoThemeTokens = DefaultLudoTokens,
  content: @Composable () -> Unit,
) {
  CompositionLocalProvider(LocalLudoTokens provides tokens) {
    MaterialTheme(
      colorScheme = LudoDesign1ColorScheme,
      shapes = LudoShapes,
      content = content,
    )
  }
}

@Composable
fun rememberLudoReducedMotion(): Boolean {
  val context = LocalContext.current
  return remember(context) { isLudoReducedMotion(context) }
}

fun isLudoReducedMotion(context: Context): Boolean =
  runCatching {
    Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
  }.getOrDefault(false)
