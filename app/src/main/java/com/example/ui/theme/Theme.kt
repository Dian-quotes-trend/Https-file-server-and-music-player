package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.example.lanfilebox.AccentColorEngine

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

fun applyAccentOverride(
  base: ColorScheme,
  accentHex: String?,
  isDark: Boolean,
): ColorScheme {
  val normalized = AccentColorEngine.normalizeHex(accentHex) ?: return base
  val t = AccentColorEngine.deriveTokens(normalized)
  val primary = Color(AccentColorEngine.toArgb(t.primaryHex))
  val onPrimary = Color(AccentColorEngine.toArgb(t.onPrimaryHex))
  val secondary = Color(AccentColorEngine.toArgb(t.secondaryHex))
  val container =
    Color(
      AccentColorEngine.toArgb(if (isDark) t.containerDarkHex else t.containerLightHex),
    )
  val onContainer =
    Color(
      AccentColorEngine.toArgb(if (isDark) t.onContainerDarkHex else t.onContainerLightHex),
    )
  return base.copy(
    primary = primary,
    onPrimary = onPrimary,
    primaryContainer = container,
    onPrimaryContainer = onContainer,
    secondary = secondary,
    onSecondary = onPrimary,
  )
}

@Composable
fun LanFileBoxTheme(
  darkTheme: Boolean = true,
  dynamicColor: Boolean = false,
  accentHex: String? = null,
  content: @Composable () -> Unit,
) {
  val baseScheme =
    when {
      dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
        val context = LocalContext.current
        if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
      }
      darkTheme -> DarkColorScheme
      else -> LightColorScheme
    }
  val colorScheme =
    remember(baseScheme, accentHex, darkTheme) {
      applyAccentOverride(baseScheme, accentHex, isDark = darkTheme)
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

data class ServerHubThemeOption(
  val id: String,
  val label: String,
  val primarySwatch: Color,
  val secondarySwatch: Color,
  val backgroundSwatch: Color,
)

private val OceanDeepHubColorScheme =
  darkColorScheme(
    primary = Color(0xFF22D3EE),
    onPrimary = Color(0xFF002A33),
    primaryContainer = Color(0xFF084C5E),
    onPrimaryContainer = Color(0xFFCFFAFE),
    secondary = Color(0xFF2DD4BF),
    onSecondary = Color(0xFF042F2E),
    secondaryContainer = Color(0xFF0F4C46),
    onSecondaryContainer = Color(0xFFCCFBF1),
    tertiary = Color(0xFF60A5FA),
    onTertiary = Color(0xFF0B2242),
    tertiaryContainer = Color(0xFF173A6B),
    onTertiaryContainer = Color(0xFFDBEAFE),
    background = Color(0xFF04111D),
    onBackground = Color(0xFFE6F4FA),
    surface = Color(0xFF081B2C),
    onSurface = Color(0xFFE6F4FA),
    surfaceVariant = Color(0xFF102A43),
    onSurfaceVariant = Color(0xFFA7C6D9),
    outline = Color(0xFF1E4A6E),
    outlineVariant = Color(0xFF163A57),
    surfaceContainerLowest = Color(0xFF04111D),
    surfaceContainerLow = Color(0xFF081B2C),
    surfaceContainer = Color(0xFF0B2136),
    surfaceContainerHigh = Color(0xFF102A43),
    surfaceContainerHighest = Color(0xFF163552),
    error = Color(0xFFFB7185),
    onError = Color(0xFF3A0614),
    errorContainer = Color(0xFF4C0519),
    onErrorContainer = Color(0xFFFFE4E6),
  )

private val SunsetAmberHubColorScheme =
  darkColorScheme(
    primary = Color(0xFFF59E0B),
    onPrimary = Color(0xFF2E1700),
    primaryContainer = Color(0xFF5C3100),
    onPrimaryContainer = Color(0xFFFEF3C7),
    secondary = Color(0xFFFB7185),
    onSecondary = Color(0xFF3B0613),
    secondaryContainer = Color(0xFF5A1626),
    onSecondaryContainer = Color(0xFFFFE4E6),
    tertiary = Color(0xFFFBBF24),
    onTertiary = Color(0xFF2E1C00),
    tertiaryContainer = Color(0xFF523500),
    onTertiaryContainer = Color(0xFFFEF9C3),
    background = Color(0xFF160E0A),
    onBackground = Color(0xFFFAF0E6),
    surface = Color(0xFF21150F),
    onSurface = Color(0xFFFAF0E6),
    surfaceVariant = Color(0xFF302018),
    onSurfaceVariant = Color(0xFFD6BCA9),
    outline = Color(0xFF593D2D),
    outlineVariant = Color(0xFF452E22),
    surfaceContainerLowest = Color(0xFF160E0A),
    surfaceContainerLow = Color(0xFF21150F),
    surfaceContainer = Color(0xFF271A13),
    surfaceContainerHigh = Color(0xFF302018),
    surfaceContainerHighest = Color(0xFF3C281E),
    error = Color(0xFFFF6B6B),
    onError = Color(0xFF380505),
    errorContainer = Color(0xFF4D0A0A),
    onErrorContainer = Color(0xFFFEE2E2),
  )

private val AmethystDuskHubColorScheme =
  darkColorScheme(
    primary = Color(0xFFA78BFA),
    onPrimary = Color(0xFF210E59),
    primaryContainer = Color(0xFF3B1E8A),
    onPrimaryContainer = Color(0xFFEDE9FE),
    secondary = Color(0xFFF472B6),
    onSecondary = Color(0xFF3E0824),
    secondaryContainer = Color(0xFF61163D),
    onSecondaryContainer = Color(0xFFFCE7F3),
    tertiary = Color(0xFF38BDF8),
    onTertiary = Color(0xFF042238),
    tertiaryContainer = Color(0xFF0C4A6E),
    onTertiaryContainer = Color(0xFFE0F2FE),
    background = Color(0xFF0F0B1A),
    onBackground = Color(0xFFF3EEFF),
    surface = Color(0xFF18122B),
    onSurface = Color(0xFFF3EEFF),
    surfaceVariant = Color(0xFF261D42),
    onSurfaceVariant = Color(0xFFC4B5DF),
    outline = Color(0xFF463673),
    outlineVariant = Color(0xFF35285A),
    surfaceContainerLowest = Color(0xFF0F0B1A),
    surfaceContainerLow = Color(0xFF18122B),
    surfaceContainer = Color(0xFF1E1735),
    surfaceContainerHigh = Color(0xFF261D42),
    surfaceContainerHighest = Color(0xFF312554),
    error = Color(0xFFFB7185),
    onError = Color(0xFF3A0614),
    errorContainer = Color(0xFF4C0519),
    onErrorContainer = Color(0xFFFFE4E6),
  )

private val CrimsonNoirHubColorScheme =
  darkColorScheme(
    primary = Color(0xFFF43F5E),
    onPrimary = Color(0xFF34050F),
    primaryContainer = Color(0xFF641122),
    onPrimaryContainer = Color(0xFFFFE4E6),
    secondary = Color(0xFFFB923C),
    onSecondary = Color(0xFF331400),
    secondaryContainer = Color(0xFF5A2506),
    onSecondaryContainer = Color(0xFFFFEDD5),
    tertiary = Color(0xFFE2E8F0),
    onTertiary = Color(0xFF111827),
    tertiaryContainer = Color(0xFF334155),
    onTertiaryContainer = Color(0xFFF8FAFC),
    background = Color(0xFF0E0A0C),
    onBackground = Color(0xFFF8ECEE),
    surface = Color(0xFF181115),
    onSurface = Color(0xFFF8ECEE),
    surfaceVariant = Color(0xFF261B21),
    onSurfaceVariant = Color(0xFFD2B8BE),
    outline = Color(0xFF4E343F),
    outlineVariant = Color(0xFF3B262F),
    surfaceContainerLowest = Color(0xFF0E0A0C),
    surfaceContainerLow = Color(0xFF181115),
    surfaceContainer = Color(0xFF1E151A),
    surfaceContainerHigh = Color(0xFF261B21),
    surfaceContainerHighest = Color(0xFF32232B),
    error = Color(0xFFFF8A8A),
    onError = Color(0xFF3B0505),
    errorContainer = Color(0xFF520A0A),
    onErrorContainer = Color(0xFFFEE2E2),
  )

private val NordFrostHubColorScheme =
  darkColorScheme(
    primary = Color(0xFF88C0D0),
    onPrimary = Color(0xFF12262E),
    primaryContainer = Color(0xFF264957),
    onPrimaryContainer = Color(0xFFE5F4F8),
    secondary = Color(0xFFA3BE8C),
    onSecondary = Color(0xFF1B2913),
    secondaryContainer = Color(0xFF344726),
    onSecondaryContainer = Color(0xFFEAF3E2),
    tertiary = Color(0xFF81A1C1),
    onTertiary = Color(0xFF112130),
    tertiaryContainer = Color(0xFF2A3F55),
    onTertiaryContainer = Color(0xFFE3ECF5),
    background = Color(0xFF242933),
    onBackground = Color(0xFFECEFF4),
    surface = Color(0xFF2E3440),
    onSurface = Color(0xFFECEFF4),
    surfaceVariant = Color(0xFF3B4252),
    onSurfaceVariant = Color(0xFFC8D0DF),
    outline = Color(0xFF4C566A),
    outlineVariant = Color(0xFF434C5E),
    surfaceContainerLowest = Color(0xFF242933),
    surfaceContainerLow = Color(0xFF2E3440),
    surfaceContainer = Color(0xFF343B48),
    surfaceContainerHigh = Color(0xFF3B4252),
    surfaceContainerHighest = Color(0xFF434C5E),
    error = Color(0xFFBF616A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFF4D2327),
    onErrorContainer = Color(0xFFFDE4E7),
  )

private val PaperLightHubColorScheme =
  lightColorScheme(
    primary = Color(0xFF3730A3),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE0E7FF),
    onPrimaryContainer = Color(0xFF1E1B4B),
    secondary = Color(0xFF0F766E),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFCCFBF1),
    onSecondaryContainer = Color(0xFF134E4A),
    tertiary = Color(0xFFB45309),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFEF3C7),
    onTertiaryContainer = Color(0xFF451A03),
    background = Color(0xFFF7F5F0),
    onBackground = Color(0xFF1C1917),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF1C1917),
    surfaceVariant = Color(0xFFECE7DF),
    onSurfaceVariant = Color(0xFF57534E),
    outline = Color(0xFFC9C1B5),
    outlineVariant = Color(0xFFDDD6CC),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFBF9F5),
    surfaceContainer = Color(0xFFF4F0E8),
    surfaceContainerHigh = Color(0xFFECE7DF),
    surfaceContainerHighest = Color(0xFFE3DDD3),
    error = Color(0xFFBE123C),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFE4E6),
    onErrorContainer = Color(0xFF4C0519),
  )

val ServerHubThemeOptions: List<ServerHubThemeOption> =
  listOf(
    ServerHubThemeOption("modern_slate", "Modern Slate", HubCyan, HubMagenta, HubBackground),
    ServerHubThemeOption("high_contrast_dark", "High Contrast", Color(0xFFFFD700), Color(0xFF60A5FA), Color(0xFF000000)),
    ServerHubThemeOption("retro_green", "Retro Green", Color(0xFF22C55E), Color(0xFF4ADE80), Color(0xFF020A02)),
    ServerHubThemeOption("ocean_deep", "Ocean Deep", Color(0xFF22D3EE), Color(0xFF2DD4BF), Color(0xFF04111D)),
    ServerHubThemeOption("sunset_amber", "Sunset Amber", Color(0xFFF59E0B), Color(0xFFFB7185), Color(0xFF160E0A)),
    ServerHubThemeOption("amethyst_dusk", "Amethyst Dusk", Color(0xFFA78BFA), Color(0xFFF472B6), Color(0xFF0F0B1A)),
    ServerHubThemeOption("crimson_noir", "Crimson Noir", Color(0xFFF43F5E), Color(0xFFFB923C), Color(0xFF0E0A0C)),
    ServerHubThemeOption("nord_frost", "Nord Frost", Color(0xFF88C0D0), Color(0xFFA3BE8C), Color(0xFF242933)),
    ServerHubThemeOption("paper_light", "Paper Light", Color(0xFF3730A3), Color(0xFF0F766E), Color(0xFFF7F5F0)),
  )

@Composable
fun ServerHubTheme(
  preset: String = "modern_slate",
  accentHex: String? = null,
  content: @Composable () -> Unit,
) {
  val baseScheme =
    when (preset) {
      "high_contrast_dark" -> HighContrastDarkHubColorScheme
      "retro_green" -> RetroGreenHubColorScheme
      "ocean_deep" -> OceanDeepHubColorScheme
      "sunset_amber" -> SunsetAmberHubColorScheme
      "amethyst_dusk" -> AmethystDuskHubColorScheme
      "crimson_noir" -> CrimsonNoirHubColorScheme
      "nord_frost" -> NordFrostHubColorScheme
      "paper_light" -> PaperLightHubColorScheme
      else -> ModernSlateHubColorScheme
    }
  val isDark = preset != "paper_light"
  val colorScheme =
    remember(baseScheme, accentHex, isDark) {
      applyAccentOverride(baseScheme, accentHex, isDark = isDark)
    }
  MaterialTheme(colorScheme = colorScheme, typography = AppTypography, content = content)
}

