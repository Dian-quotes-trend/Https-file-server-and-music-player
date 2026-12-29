package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

private val DarkColorScheme =
  darkColorScheme(
    primary = SlateBluePrimaryDark,
    onPrimary = Color(0xFF062033),
    primaryContainer = Color(0xFF0C4A6E),
    onPrimaryContainer = Color(0xFFE0F2FE),
    secondary = SlateTealSecondaryDark,
    onSecondary = Color(0xFF042F2E),
    secondaryContainer = Color(0xFF134E4A),
    onSecondaryContainer = Color(0xFFCCFBF1),
    tertiary = AmberAccentDark,
    background = DarkBackground,
    onBackground = DarkOnSurface,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceVariant,
    outline = DarkOutline,
    outlineVariant = DarkOutline.copy(alpha = 0.65f),
    surfaceContainerLowest = DarkBackground,
    surfaceContainerLow = DarkSurface,
    surfaceContainer = DarkSurface,
    surfaceContainerHigh = DarkSurfaceElevated,
    surfaceContainerHighest = DarkSurfaceVariant,
    tertiaryContainer = Color(0xFF451A03),
    onTertiaryContainer = Color(0xFFFEF3C7),
    error = RoseError,
    onError = Color(0xFF330612),
    errorContainer = Color(0xFF4C0519),
    onErrorContainer = Color(0xFFFFE4E6),
  )

private val LightColorScheme =
  lightColorScheme(
    primary = SlateBluePrimary,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE0F2FE),
    onPrimaryContainer = Color(0xFF0C4A6E),
    secondary = SlateTealSecondary,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFCCFBF1),
    onSecondaryContainer = Color(0xFF134E4A),
    tertiary = AmberAccent,
    background = LightBackground,
    onBackground = LightOnSurface,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightOnSurfaceVariant,
    outline = LightOutline,
    outlineVariant = LightOutline.copy(alpha = 0.7f),
    error = RoseError,
  )

@Composable
fun LanFileBoxTheme(
  darkTheme: Boolean = true,
  dynamicColor: Boolean = false,
  content: @Composable () -> Unit,
) {
  val colorScheme =
    when {
      dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
        val context = LocalContext.current
        if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
      }
      darkTheme -> DarkColorScheme
      else -> LightColorScheme
    }

  MaterialTheme(colorScheme = colorScheme, typography = AppTypography, content = content)
}

private val HighContrastDarkHubColorScheme =
  darkColorScheme(
    primary = Color(0xFFFFD700),
    onPrimary = Color(0xFF000000),
    primaryContainer = Color(0xFF332B00),
    onPrimaryContainer = Color(0xFFFFFAED),
    secondary = Color(0xFF60A5FA),
    onSecondary = Color(0xFF000000),
    secondaryContainer = Color(0xFF1E3A8A),
    onSecondaryContainer = Color(0xFFEFF6FF),
    tertiary = Color(0xFF34D399),
    onTertiary = Color(0xFF000000),
    tertiaryContainer = Color(0xFF064E3B),
    onTertiaryContainer = Color(0xFFD1FAE5),
    background = Color(0xFF000000),
    onBackground = Color(0xFFFFFFFF),
    surface = Color(0xFF0D0D0D),
    onSurface = Color(0xFFFFFFFF),
    surfaceVariant = Color(0xFF1F1F1F),
    onSurfaceVariant = Color(0xFFEDEDED),
    outline = Color(0xFF8A8A8A),
    outlineVariant = Color(0xFF5C5C5C),
    surfaceContainerLowest = Color(0xFF000000),
    surfaceContainerLow = Color(0xFF0D0D0D),
    surfaceContainer = Color(0xFF141414),
    surfaceContainerHigh = Color(0xFF1F1F1F),
    surfaceContainerHighest = Color(0xFF2B2B2B),
    error = Color(0xFFFF6B6B),
    onError = Color(0xFF000000),
    errorContainer = Color(0xFF450A0A),
    onErrorContainer = Color(0xFFFEE2E2),
  )

private val RetroGreenHubColorScheme =
  darkColorScheme(
    primary = Color(0xFF22C55E),
    onPrimary = Color(0xFF022C0A),
    primaryContainer = Color(0xFF064E1A),
    onPrimaryContainer = Color(0xFFDCFCE7),
    secondary = Color(0xFF10B981),
    onSecondary = Color(0xFF022C0A),
    secondaryContainer = Color(0xFF042F1E),
    onSecondaryContainer = Color(0xFFE6FFFA),
    tertiary = Color(0xFF4ADE80),
    onTertiary = Color(0xFF022C0A),
    tertiaryContainer = Color(0xFF064E1A),
    onTertiaryContainer = Color(0xFFDCFCE7),
    background = Color(0xFF020A02),
    onBackground = Color(0xFF4ADE80),
    surface = Color(0xFF061A06),
    onSurface = Color(0xFF4ADE80),
    surfaceVariant = Color(0xFF0B290B),
    onSurfaceVariant = Color(0xFF9DF5BB),
    outline = Color(0xFF16A34A),
    outlineVariant = Color(0xFF15803D),
    surfaceContainerLowest = Color(0xFF020A02),
    surfaceContainerLow = Color(0xFF061A06),
    surfaceContainer = Color(0xFF082008),
    surfaceContainerHigh = Color(0xFF0B290B),
    surfaceContainerHighest = Color(0xFF0F380F),
    error = Color(0xFFF87171),
    onError = Color(0xFF330606),
    errorContainer = Color(0xFF3A1010),
    onErrorContainer = Color(0xFFFECACA),
  )

private val ModernSlateHubColorScheme =
  darkColorScheme(
    primary = HubCyan,
    onPrimary = HubOnCyan,
    primaryContainer = HubCyanContainer,
    onPrimaryContainer = HubOnCyanContainer,
    secondary = HubMagenta,
    onSecondary = HubOnMagenta,
    secondaryContainer = HubMagentaContainer,
    onSecondaryContainer = HubOnMagentaContainer,
    tertiary = EmeraldOnline,
    onTertiary = Color(0xFF042F1E),
    tertiaryContainer = Color(0xFF064E3B),
    onTertiaryContainer = Color(0xFFD1FAE5),
    background = HubBackground,
    onBackground = HubOnSurface,
    surface = HubSurface,
    onSurface = HubOnSurface,
    surfaceVariant = HubSurfaceVariant,
    onSurfaceVariant = HubOnSurfaceVariant,
    outline = HubOutline,
    outlineVariant = HubOutline.copy(alpha = 0.78f),
    surfaceContainerLowest = HubBackground,
    surfaceContainerLow = HubSurface,
    surfaceContainer = HubSurface,
    surfaceContainerHigh = HubSurfaceElevated,
    surfaceContainerHighest = HubSurfaceVariant,
    error = RoseError,
    onError = Color(0xFF330612),
    errorContainer = Color(0xFF4C0519),
    onErrorContainer = Color(0xFFFFE4E6),
  )

@Composable
fun ServerHubTheme(preset: String = "modern_slate", content: @Composable () -> Unit) {
  val colorScheme =
    when (preset) {
      "high_contrast_dark" -> HighContrastDarkHubColorScheme
      "retro_green" -> RetroGreenHubColorScheme
      else -> ModernSlateHubColorScheme
    }
  MaterialTheme(colorScheme = colorScheme, typography = AppTypography, content = content)
}

