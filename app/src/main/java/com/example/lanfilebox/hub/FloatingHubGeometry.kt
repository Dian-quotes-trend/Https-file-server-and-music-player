package com.example.lanfilebox.hub

/**
 * Pure math and normalization helpers for the Shazam-style floating Hub bubble
 * and dialed-passcode quick-launch trigger. Kept free of Android framework calls
 * so unit tests execute fast on the JVM.
 */
object FloatingHubGeometry {
  const val EDGE_LEFT = "LEFT"
  const val EDGE_RIGHT = "RIGHT"
  const val MIN_Y_FRACTION = 0.10f
  const val MAX_Y_FRACTION = 0.88f
  const val DEFAULT_Y_FRACTION = 0.42f
  const val IDLE_DIM_ALPHA = 0.48f
  const val ACTIVE_ALPHA = 1.0f
  const val IDLE_DIM_DELAY_MS = 2_500L

  // Spring physics & scale transition constants for expand/collapse motion
  const val EXPANDED_SCALE = 1.0f
  const val PRESSED_SCALE = 1.07f
  const val TAP_DIP_SCALE = 0.90f
  const val COLLAPSED_SCALE = 0.80f
  const val HIDDEN_SCALE = 0.0f
  const val EDGE_TUCK_FRACTION = 0.18f

  const val ENTER_DURATION_MS = 380L
  const val EXIT_DURATION_MS = 220L
  const val IDLE_COLLAPSE_DURATION_MS = 340L
  const val EXPAND_DURATION_MS = 280L
  const val PRESS_DURATION_MS = 160L
  const val TAP_PULSE_DURATION_MS = 260L
  const val SNAP_SPRING_DURATION_MS = 380L

  const val EXPAND_DAMPING_RATIO = 0.66f
  const val COLLAPSE_DAMPING_RATIO = 0.88f
  const val SNAP_DAMPING_RATIO = 0.72f
  const val DEFAULT_ANGULAR_FREQ = 16.0f

  data class SnapResult(
    val edge: String,
    val targetX: Int,
    val clampedY: Int,
    val yFraction: Float,
  )

  /**
   * Computes which screen edge the bubble snaps to, its target X coordinate,
   * and its safely clamped vertical position inside [minY]..[maxY].
   */
  fun computeSnap(
    currentX: Int,
    currentY: Int,
    bubbleSizePx: Int,
    screenWidthPx: Int,
    screenHeightPx: Int,
    edgeMarginPx: Int,
    minY: Int,
    maxY: Int,
  ): SnapResult {
    val safeMaxY = maxOf(minY, maxY)
    val clampedY = currentY.coerceIn(minY, safeMaxY)
    val centerX = currentX + bubbleSizePx / 2f
    val snapLeft = centerX < screenWidthPx / 2f
    val edge = if (snapLeft) EDGE_LEFT else EDGE_RIGHT
    val targetX =
      if (snapLeft) edgeMarginPx
      else (screenWidthPx - bubbleSizePx - edgeMarginPx).coerceAtLeast(edgeMarginPx)
    val yFraction =
      if (screenHeightPx > 0) {
        (clampedY.toFloat() / screenHeightPx.toFloat()).coerceIn(MIN_Y_FRACTION, MAX_Y_FRACTION)
      } else {
        DEFAULT_Y_FRACTION
      }
    return SnapResult(
      edge = edge,
      targetX = targetX,
      clampedY = clampedY,
      yFraction = yFraction,
    )
  }

  /**
   * Restores a persisted Y fraction into a clamped pixel Y offset for the active viewport.
   */
  fun resolveRestoredY(
    yFraction: Float,
    screenHeightPx: Int,
    minY: Int,
    maxY: Int,
  ): Int {
    val safeFraction = yFraction.coerceIn(MIN_Y_FRACTION, MAX_Y_FRACTION)
    val rawY = (safeFraction * screenHeightPx).toInt()
    return rawY.coerceIn(minY, maxOf(minY, maxY))
  }

  fun normalizeEdge(rawEdge: String?): String =
    if (EDGE_LEFT.equals(rawEdge?.trim(), ignoreCase = true)) EDGE_LEFT else EDGE_RIGHT

  fun isTapGesture(dx: Float, dy: Float, touchSlopPx: Float): Boolean {
    return (dx * dx + dy * dy) <= (touchSlopPx * touchSlopPx)
  }

  fun lerp(start: Float, end: Float, fraction: Float): Float =
    start + (end - start) * fraction

  /**
   * Horizontal tuck offset so the collapsed or exiting bubble gently retracts toward its snapped edge.
   * Negative on the left edge, positive on the right edge.
   */
  fun computeEdgeTuckPx(
    edge: String?,
    bubbleSizePx: Int,
    tuckFraction: Float = EDGE_TUCK_FRACTION,
  ): Float {
    if (bubbleSizePx <= 0 || tuckFraction <= 0f) return 0f
    val distance = bubbleSizePx * tuckFraction
    return if (normalizeEdge(edge) == EDGE_LEFT) -distance else distance
  }

  /**
   * Evaluates a normalized damped harmonic oscillator step response from 0f to 1f.
   * Underdamped values ([dampingRatio] < 1f) produce natural spring overshoot before settling.
   */
  fun evaluateSpring(
    progress: Float,
    dampingRatio: Float = EXPAND_DAMPING_RATIO,
    angularFrequency: Float = DEFAULT_ANGULAR_FREQ,
  ): Float {
    if (progress <= 0f) return 0f
    if (progress >= 1f) return 1f
    val zeta = dampingRatio.coerceAtLeast(0.05f).toDouble()
    val omega = angularFrequency.coerceAtLeast(1f).toDouble()
    val t = progress.toDouble()
    val displacement =
      when {
        zeta < 0.9999 -> {
          val dampedOmega = omega * kotlin.math.sqrt(1.0 - zeta * zeta)
          val decay = kotlin.math.exp(-zeta * omega * t)
          decay * (
            kotlin.math.cos(dampedOmega * t) +
              (zeta * omega / dampedOmega) * kotlin.math.sin(dampedOmega * t)
          )
        }
        zeta <= 1.0001 -> {
          val decay = kotlin.math.exp(-omega * t)
          decay * (1.0 + omega * t)
        }
        else -> {
          val root = kotlin.math.sqrt(zeta * zeta - 1.0)
          val r1 = -omega * (zeta - root)
          val r2 = -omega * (zeta + root)
          val c1 = r2 / (r2 - r1)
          val c2 = -r1 / (r2 - r1)
          c1 * kotlin.math.exp(r1 * t) + c2 * kotlin.math.exp(r2 * t)
        }
      }
    return (1.0 - displacement).toFloat()
  }

  /**
   * Computes a brief springy dip-and-rebound scale curve for tap confirmation.
   */
  fun evaluateTapPulseScale(
    progress: Float,
    baseScale: Float = EXPANDED_SCALE,
    dipScale: Float = TAP_DIP_SCALE,
  ): Float {
    if (progress <= 0f) return baseScale
    if (progress >= 1f) return baseScale
    val dipPortion = 0.25f
    return if (progress < dipPortion) {
      val t = progress / dipPortion
      lerp(baseScale, dipScale, t * t)
    } else {
      val t = (progress - dipPortion) / (1f - dipPortion)
      lerp(dipScale, baseScale, evaluateSpring(t, EXPAND_DAMPING_RATIO, 18.0f))
    }
  }
}

object DialerPasscodeUtils {
  const val DEFAULT_SECRET_CODE = "5263" // LANF
  const val MIN_LENGTH = 4
  const val MAX_LENGTH = 12
  const val TRIGGER_MIN_LENGTH = 3
  const val TRIGGER_MAX_LENGTH = 15

  private val STANDARD_EMERGENCY_NUMBERS =
    setOf(
      "911", "112", "999", "000", "110", "118", "119",
      "100", "101", "102", "108", "998", "997", "995",
    )

  /**
   * Strips formatting characters (spaces, hyphens, parentheses, plus) and returns
   * strictly digits if present, otherwise empty string.
   */
  fun normalizeDigits(raw: String?): String {
    if (raw.isNullOrBlank()) return ""
    return raw.filter { it.isDigit() }
  }

  /**
   * Never allow intercepting standard emergency service numbers.
   */
  fun isEmergencyNumber(digits: String): Boolean {
    return digits in STANDARD_EMERGENCY_NUMBERS
  }

  /**
   * Validates that a raw user-entered passcode contains only digits/separators
   * and resolves to between [MIN_LENGTH] and [MAX_LENGTH] digits, excluding emergency numbers.
   */
  fun isValidPasscode(raw: String?): Boolean {
    if (raw.isNullOrBlank()) return false
    val allowedChars = raw.trim().all { it.isDigit() || it == ' ' || it == '-' }
    if (!allowedChars) return false
    val digits = normalizeDigits(raw)
    if (isEmergencyNumber(digits)) return false
    return digits.length in MIN_LENGTH..MAX_LENGTH
  }

  /**
   * Validates a configured outgoing call trigger phone number (allows optional leading '+',
   * spaces, hyphens, parentheses) while blocking standard emergency numbers.
   */
  fun isValidTriggerNumber(raw: String?): Boolean {
    if (raw.isNullOrBlank()) return false
    val trimmed = raw.trim()
    val allowedChars =
      trimmed.withIndex().all { (idx, ch) ->
        ch.isDigit() || ch == ' ' || ch == '-' || ch == '(' || ch == ')' || (ch == '+' && idx == 0)
      }
    if (!allowedChars) return false
    val digits = normalizeDigits(trimmed)
    if (isEmergencyNumber(digits)) return false
    return digits.length in TRIGGER_MIN_LENGTH..TRIGGER_MAX_LENGTH
  }

  /**
   * Matches a dialed outgoing number against the user's configured trigger number.
   * Supports exact match, leading-zero local normalization, and country-code prefix
   * differences on 9+ digit phone numbers without accidentally matching unrelated numbers.
   */
  fun matchesTriggerNumber(dialedDigits: String, configuredDigits: String): Boolean {
    val dialed = normalizeDigits(dialedDigits)
    val configured = normalizeDigits(configuredDigits)
    if (dialed.isEmpty() || configured.isEmpty()) return false
    if (isEmergencyNumber(dialed)) return false
    if (dialed == configured) return true

    val dialedNoZero = dialed.trimStart('0')
    val configuredNoZero = configured.trimStart('0')
    if (dialedNoZero.isNotEmpty() && dialedNoZero == configuredNoZero) return true

    if (dialedNoZero.length >= 9 && configuredNoZero.length >= 9) {
      val lenDiff = kotlin.math.abs(dialedNoZero.length - configuredNoZero.length)
      if (lenDiff in 1..4) {
        val tail = dialedNoZero.takeLast(9)
        if (tail == configuredNoZero.takeLast(9)) return true
      }
    }
    return false
  }

  /**
   * Checks whether an outgoing dial string matches a configured secret code
   * (either plain digits for Call Redirection or `*#*#<code>#*#*`).
   */
  fun extractPlainDigitsFromHandle(schemeSpecificPart: String?): String {
    if (schemeSpecificPart.isNullOrBlank()) return ""
    val trimmed = schemeSpecificPart.trim()
    if (trimmed.contains('#') || trimmed.contains('*')) return ""
    return normalizeDigits(trimmed)
  }
}
