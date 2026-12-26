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
    error = RoseError,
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

private val HubColorScheme =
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
    background = HubBackground,
    onBackground = HubOnSurface,
    surface = HubSurface,
    onSurface = HubOnSurface,
    surfaceVariant = HubSurfaceVariant,
    onSurfaceVariant = HubOnSurfaceVariant,
    outline = HubOutline,
    outlineVariant = HubOutline.copy(alpha = 0.7f),
    surfaceContainerLowest = HubBackground,
    surfaceContainerLow = HubSurface,
    surfaceContainer = HubSurface,
    surfaceContainerHigh = HubSurfaceElevated,
    surfaceContainerHighest = HubSurfaceVariant,
    error = RoseError,
    onError = Color(0xFF330612),
  )

@Composable
fun ServerHubTheme(content: @Composable () -> Unit) {
  MaterialTheme(colorScheme = HubColorScheme, typography = AppTypography, content = content)
}

