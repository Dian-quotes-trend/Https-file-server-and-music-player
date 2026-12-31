package com.example.lanfilebox

import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class AccentPreset(
  val id: String,
  val name: String,
  val hex: String,
)

data class RgbColor(val r: Int, val g: Int, val b: Int)

data class HsvColor(val h: Float, val s: Float, val v: Float)

data class DerivedAccentTokens(
  val primaryHex: String,
  val onPrimaryHex: String,
  val strongHex: String,
  val containerDarkHex: String,
  val onContainerDarkHex: String,
  val containerLightHex: String,
  val onContainerLightHex: String,
  val secondaryHex: String,
  val softRgba: String,
  val borderRgba: String,
)

object AccentColorBus {
  private val _accentHex = MutableStateFlow<String?>(null)
  val accentHex: StateFlow<String?> = _accentHex.asStateFlow()

  fun update(rawHex: String?) {
    _accentHex.value = AccentColorEngine.normalizeHex(rawHex)
  }
}

/**
 * Validates user-supplied accent colors strictly as #RRGGBB before applying them to
 * Android Material 3 schemes or injecting them into embedded LAN Web UI CSS tokens.
 */
object AccentColorEngine {
  private val HEX_6_REGEX = Regex("^#?([0-9A-Fa-f]{6})$")

  const val DEFAULT_ACCENT_HEX = "#22D3EE"

  val PRESETS: List<AccentPreset> = listOf(
    AccentPreset("ocean_cyan", "Ocean Cyan", "#22D3EE"),
    AccentPreset("emerald_pulse", "Emerald Pulse", "#10B981"),
    AccentPreset("sunset_amber", "Sunset Amber", "#F59E0B"),
    AccentPreset("royal_violet", "Royal Violet", "#8B5CF6"),
    AccentPreset("crimson_spark", "Crimson Spark", "#F43F5E"),
    AccentPreset("slate_blue", "Slate Blue", "#3B82F6"),
    AccentPreset("gold_brass", "Gold Brass", "#EAB308"),
    AccentPreset("rose_coral", "Rose Coral", "#FB7185"),
  )

  fun normalizeHex(raw: String?): String? {
    val trimmed = raw?.trim().orEmpty()
    if (trimmed.isEmpty()) return null
    val match = HEX_6_REGEX.matchEntire(trimmed) ?: return null
    return "#${match.groupValues[1].uppercase(Locale.US)}"
  }

  fun parseRgb(hex: String): RgbColor? {
    val normalized = normalizeHex(hex) ?: return null
    val r = normalized.substring(1, 3).toInt(16)
    val g = normalized.substring(3, 5).toInt(16)
    val b = normalized.substring(5, 7).toInt(16)
    return RgbColor(r, g, b)
  }

  fun formatHex(rgb: RgbColor): String {
    val r = rgb.r.coerceIn(0, 255)
    val g = rgb.g.coerceIn(0, 255)
    val b = rgb.b.coerceIn(0, 255)
    return String.format(Locale.US, "#%02X%02X%02X", r, g, b)
  }

  fun toArgb(hex: String): Int {
    val rgb = parseRgb(hex) ?: parseRgb(DEFAULT_ACCENT_HEX)!!
    return (0xFF shl 24) or (rgb.r shl 16) or (rgb.g shl 8) or rgb.b
  }

  fun rgbToHsv(rgb: RgbColor): HsvColor {
    val r = rgb.r / 255f
    val g = rgb.g / 255f
    val b = rgb.b / 255f
    val maxVal = max(r, max(g, b))
    val minVal = min(r, min(g, b))
    val delta = maxVal - minVal

    val h = when {
      delta == 0f -> 0f
      maxVal == r -> 60f * (((g - b) / delta) % 6f)
      maxVal == g -> 60f * (((b - r) / delta) + 2f)
      else -> 60f * (((r - g) / delta) + 4f)
    }.let { if (it < 0f) it + 360f else it }

    val s = if (maxVal == 0f) 0f else delta / maxVal
    return HsvColor(h = h, s = s, v = maxVal)
  }

  fun hsvToRgb(h: Float, s: Float, v: Float): RgbColor {
    val hue = ((h % 360f) + 360f) % 360f
    val sat = s.coerceIn(0f, 1f)
    val valC = v.coerceIn(0f, 1f)
    val c = valC * sat
    val x = c * (1f - abs((hue / 60f) % 2f - 1f))
    val m = valC - c
    val (rp, gp, bp) = when {
      hue < 60f -> Triple(c, x, 0f)
      hue < 120f -> Triple(x, c, 0f)
      hue < 180f -> Triple(0f, c, x)
      hue < 240f -> Triple(0f, x, c)
      hue < 300f -> Triple(x, 0f, c)
      else -> Triple(c, 0f, x)
    }
    return RgbColor(
      r = ((rp + m) * 255f).roundToInt().coerceIn(0, 255),
      g = ((gp + m) * 255f).roundToInt().coerceIn(0, 255),
      b = ((bp + m) * 255f).roundToInt().coerceIn(0, 255),
    )
  }

  fun hsvToHex(h: Float, s: Float, v: Float): String = formatHex(hsvToRgb(h, s, v))

  fun relativeLuminance(rgb: RgbColor): Double {
    fun channel(c: Int): Double {
      val s = c / 255.0
      return if (s <= 0.03928) s / 12.92 else ((s + 0.055) / 1.055).pow(2.4)
    }
    return 0.2126 * channel(rgb.r) + 0.7152 * channel(rgb.g) + 0.0722 * channel(rgb.b)
  }

  fun contrastRatio(a: RgbColor, b: RgbColor): Double {
    val la = relativeLuminance(a)
    val lb = relativeLuminance(b)
    val lighter = max(la, lb)
    val darker = min(la, lb)
    return (lighter + 0.05) / (darker + 0.05)
  }

  fun mix(base: RgbColor, target: RgbColor, targetWeight: Float): RgbColor {
    val w = targetWeight.coerceIn(0f, 1f)
    val inv = 1f - w
    return RgbColor(
      r = (base.r * inv + target.r * w).roundToInt().coerceIn(0, 255),
      g = (base.g * inv + target.g * w).roundToInt().coerceIn(0, 255),
      b = (base.b * inv + target.b * w).roundToInt().coerceIn(0, 255),
    )
  }

  fun deriveTokens(rawHex: String?): DerivedAccentTokens {
    val primaryHex = normalizeHex(rawHex) ?: DEFAULT_ACCENT_HEX
    val rgb = parseRgb(primaryHex)!!
    val darkText = RgbColor(6, 18, 28)
    val white = RgbColor(255, 255, 255)
    val onPrimary =
      if (contrastRatio(rgb, darkText) >= contrastRatio(rgb, white)) darkText else white

    val strong = mix(rgb, RgbColor(0, 0, 0), 0.22f)
    val containerDark = mix(rgb, RgbColor(11, 17, 32), 0.74f)
    val onContainerDark = mix(rgb, white, 0.78f)
    val containerLight = mix(rgb, white, 0.84f)
    val onContainerLight = mix(rgb, RgbColor(10, 18, 30), 0.62f)

    val hsv = rgbToHsv(rgb)
    val secondaryRgb = hsvToRgb(
      h = (hsv.h + 28f) % 360f,
      s = hsv.s.coerceIn(0.35f, 0.9f),
      v = hsv.v.coerceIn(0.60f, 0.95f),
    )

    return DerivedAccentTokens(
      primaryHex = primaryHex,
      onPrimaryHex = formatHex(onPrimary),
      strongHex = formatHex(strong),
      containerDarkHex = formatHex(containerDark),
      onContainerDarkHex = formatHex(onContainerDark),
      containerLightHex = formatHex(containerLight),
      onContainerLightHex = formatHex(onContainerLight),
      secondaryHex = formatHex(secondaryRgb),
      softRgba = "rgba(${rgb.r}, ${rgb.g}, ${rgb.b}, 0.16)",
      borderRgba = "rgba(${rgb.r}, ${rgb.g}, ${rgb.b}, 0.45)",
    )
  }

  /**
   * Builds a strictly validated CSS custom-property block for injection into embedded Web UI
   * HTML templates. Returns empty string if [rawHex] is null or invalid.
   */
  fun buildWebUiAccentStyleBlock(rawHex: String?): String {
    val safeHex = normalizeHex(rawHex) ?: return ""
    val t = deriveTokens(safeHex)
    return """
<style id="lanbox-accent-theme">
  :root {
    --accent: ${t.primaryHex};
    --accent-strong: ${t.strongHex};
    --accent-soft: ${t.softRgba};
    --accent-border: ${t.borderRgba};
    --on-accent: ${t.onPrimaryHex};
  }
  .btn-primary, .unlock-btn, .nav-btn.active, .ai-subtab-btn.active, .btn-green {
    background-color: var(--accent) !important;
    border-color: var(--accent) !important;
    color: var(--on-accent) !important;
  }
  .btn-primary:hover, .unlock-btn:hover {
    background-color: var(--accent-strong) !important;
    border-color: var(--accent-strong) !important;
  }
  .badge, .player-badge, .tier-std {
    background-color: var(--accent-soft) !important;
    border-color: var(--accent-border) !important;
    color: var(--accent) !important;
  }
  a.item-link:hover, .brand-accent, .accent-text {
    color: var(--accent) !important;
  }
  .nav-btn.active .nav-ico svg {
    stroke: var(--on-accent) !important;
  }
</style>""".trimIndent()
  }
}
