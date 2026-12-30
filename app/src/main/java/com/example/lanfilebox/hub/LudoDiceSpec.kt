package com.example.lanfilebox.hub

/**
 * Pure visual & timing specification for the 2.5D/3D physical Ludo die.
 * Keeps pip geometry, roll duration bounds, and intermediate tumble face selection
 * deterministic and unit-testable without altering rules-engine outcomes.
 */
object LudoDiceSpec {
  const val MIN_ROLL_DURATION_MS = 650L
  const val MAX_ROLL_DURATION_MS = 950L
  const val ROLL_DURATION_MS = 800L
  const val REDUCED_MOTION_DURATION_MS = 160L
  const val TUMBLE_FRAMES = 8
  const val SETTLE_PROGRESS = 0.88f

  data class PipPosition(val x: Float, val y: Float)

  private const val LOW = 0.24f
  private const val MID = 0.50f
  private const val HIGH = 0.76f
  private const val SIX_TOP = 0.22f
  private const val SIX_BOTTOM = 0.78f

  /**
   * Standard normalized (0..1) pip layout coordinates for a physical six-sided die.
   * Returns an empty list when no face value is committed yet.
   */
  fun pipPositions(value: Int?): List<PipPosition> =
    when (value) {
      1 -> listOf(PipPosition(MID, MID))
      2 -> listOf(PipPosition(LOW, LOW), PipPosition(HIGH, HIGH))
      3 -> listOf(PipPosition(LOW, LOW), PipPosition(MID, MID), PipPosition(HIGH, HIGH))
      4 ->
        listOf(
          PipPosition(LOW, LOW),
          PipPosition(HIGH, LOW),
          PipPosition(LOW, HIGH),
          PipPosition(HIGH, HIGH),
        )
      5 ->
        listOf(
          PipPosition(LOW, LOW),
          PipPosition(HIGH, LOW),
          PipPosition(MID, MID),
          PipPosition(LOW, HIGH),
          PipPosition(HIGH, HIGH),
        )
      6 ->
        listOf(
          PipPosition(LOW, SIX_TOP),
          PipPosition(HIGH, SIX_TOP),
          PipPosition(LOW, MID),
          PipPosition(HIGH, MID),
          PipPosition(LOW, SIX_BOTTOM),
          PipPosition(HIGH, SIX_BOTTOM),
        )
      else -> emptyList()
    }

  /**
   * Returns the die face to render at animation [progress] (0f..1f).
   * Intermediate faces are purely visual; once settling begins ([SETTLE_PROGRESS]),
   * when not rolling, or under [reducedMotion], this always returns [finalValue].
   */
  fun displayedFace(
    finalValue: Int?,
    isRolling: Boolean,
    progress: Float,
    reducedMotion: Boolean = false,
  ): Int? {
    val safeFinal = finalValue?.coerceIn(1, 6) ?: return null
    if (!isRolling || reducedMotion || progress >= SETTLE_PROGRESS) return safeFinal
    val clamped = progress.coerceIn(0f, SETTLE_PROGRESS)
    val step = ((clamped / SETTLE_PROGRESS) * TUMBLE_FRAMES).toInt().coerceIn(0, TUMBLE_FRAMES - 1)
    // Deterministic permutation cycling through distinct adjacent faces before settling.
    val offsets = intArrayOf(2, 5, 1, 4, 3, 2, 5, 1)
    return ((safeFinal - 1 + offsets[step]) % 6) + 1
  }

  /**
   * Computes a smooth normalized tumble bounce height (0f resting .. 1f peak)
   * with a quick lift, slight secondary hop, and clean settle.
   */
  fun bounceHeight(progress: Float, reducedMotion: Boolean = false): Float {
    if (reducedMotion) return 0f
    val t = progress.coerceIn(0f, 1f)
    return when {
      t < 0.58f -> {
        val u = t / 0.58f
        kotlin.math.sin(u * kotlin.math.PI).toFloat()
      }
      t < 0.88f -> {
        val u = (t - 0.58f) / 0.30f
        kotlin.math.sin(u * kotlin.math.PI).toFloat() * 0.28f
      }
      else -> 0f
    }
  }
}
