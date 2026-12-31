package com.example.lanfilebox.hub

import kotlin.random.Random

/**
 * User-selectable Ludo token movement and turn pacing preset.
 */
enum class LudoPace(
  val id: String,
  val label: String,
  val description: String,
  val tokenStepMs: Long,
  val captureReturnMs: Long,
  val aiDelayScale: Float,
) {
  SLOW(
    id = "slow",
    label = "Slow",
    description = "Relaxed movement with calm computer turns.",
    tokenStepMs = 190L,
    captureReturnMs = 340L,
    aiDelayScale = 1.3f,
  ),
  NORMAL(
    id = "normal",
    label = "Normal",
    description = "Balanced pace for smooth everyday play.",
    tokenStepMs = 120L,
    captureReturnMs = 220L,
    aiDelayScale = 1.0f,
  ),
  FAST(
    id = "fast",
    label = "Fast",
    description = "Brisk hops and quicker computer turns.",
    tokenStepMs = 75L,
    captureReturnMs = 140L,
    aiDelayScale = 0.55f,
  );

  companion object {
    fun fromId(id: String?): LudoPace =
      entries.firstOrNull { it.id.equals(id?.trim(), ignoreCase = true) } ?: NORMAL
  }
}

/**
 * Human-like bounded randomized decision-pacing policy for computer Ludo turns.
 * Accepts an injectable [Random] source so tests can verify determinism and bounds.
 */
object LudoTurnPacer {
  const val ROLL_MIN_MS = 800L
  const val ROLL_MAX_MS = 1500L
  const val SELECT_MIN_MS = 600L
  const val SELECT_MAX_MS = 1400L
  const val CAPTURE_OR_HOME_MIN_MS = 350L
  const val CAPTURE_OR_HOME_MAX_MS = 700L
  const val FINISH_MIN_MS = 450L
  const val FINISH_MAX_MS = 850L
  const val REDUCED_MOTION_MIN_MS = 450L
  const val REDUCED_MOTION_MAX_MS = 900L

  fun sampleRange(minMs: Long, maxMs: Long, random: Random = Random.Default): Long {
    if (maxMs <= minMs) return minMs
    return random.nextLong(minMs, maxMs + 1L)
  }

  private fun scaleMs(rawMs: Long, pace: LudoPace): Long =
    (rawMs * pace.aiDelayScale).toLong().coerceAtLeast(180L)

  fun rollDecisionDelayMs(
    reducedMotion: Boolean = false,
    random: Random = Random.Default,
    pace: LudoPace = LudoPace.NORMAL,
  ): Long {
    val base =
      if (reducedMotion) sampleRange(REDUCED_MOTION_MIN_MS, REDUCED_MOTION_MAX_MS, random)
      else sampleRange(ROLL_MIN_MS, ROLL_MAX_MS, random)
    return if (pace == LudoPace.NORMAL) base else scaleMs(base, pace)
  }

  fun tokenSelectionDelayMs(
    reducedMotion: Boolean = false,
    random: Random = Random.Default,
    pace: LudoPace = LudoPace.NORMAL,
  ): Long {
    val base =
      if (reducedMotion) sampleRange(REDUCED_MOTION_MIN_MS, REDUCED_MOTION_MAX_MS, random)
      else sampleRange(SELECT_MIN_MS, SELECT_MAX_MS, random)
    return if (pace == LudoPace.NORMAL) base else scaleMs(base, pace)
  }

  fun postMovePauseMs(
    wasCapture: Boolean,
    enteredHomeLane: Boolean,
    finishedToken: Boolean,
    reducedMotion: Boolean = false,
    random: Random = Random.Default,
    pace: LudoPace = LudoPace.NORMAL,
  ): Long {
    val base =
      when {
        finishedToken ->
          if (reducedMotion) sampleRange(250L, 450L, random)
          else sampleRange(FINISH_MIN_MS, FINISH_MAX_MS, random)
        wasCapture || enteredHomeLane ->
          if (reducedMotion) sampleRange(200L, 380L, random)
          else sampleRange(CAPTURE_OR_HOME_MIN_MS, CAPTURE_OR_HOME_MAX_MS, random)
        else -> 0L
      }
    return if (base == 0L || pace == LudoPace.NORMAL) base else scaleMs(base, pace)
  }
}

/**
 * Pure, bounded Ludo AI move selector.
 * Uses only public game state and the rules engine's legal moves;
 * never alters dice odds or bypasses move validation.
 */
object LudoAi {

  fun chooseMoveSafe(
    state: LudoGameState,
    difficulty: LudoDifficulty = state.aiDifficulty,
    random: Random = Random.Default,
  ): String? {
    val die = state.currentDie ?: return null
    val legal = LudoEngine.legalMoves(state, die)
    if (legal.isEmpty()) return null
    if (legal.size == 1) return legal.first()
    return runCatching { chooseMove(state, die, legal, difficulty, random) }
      .getOrElse { legal[random.nextInt(legal.size)] }
  }

  internal fun chooseMove(
    state: LudoGameState,
    die: Int,
    legal: List<String>,
    difficulty: LudoDifficulty,
    random: Random,
  ): String {
    val color = state.activePlayer.color
    val tokenMap = state.tokens.associateBy { it.id }

    return when (difficulty) {
      LudoDifficulty.EASY -> {
        // Light preference for finishing, but randomize across every legal finisher.
        // Never let list order permanently privilege the first token ID.
        val finishers =
          legal.filter { id ->
            val t = tokenMap[id] ?: return@filter false
            LudoEngine.computeDestination(color, t.position, die) is LudoPosition.Finished
          }
        if (finishers.isNotEmpty() && random.nextFloat() < 0.7f) {
          finishers[random.nextInt(finishers.size)]
        } else {
          legal[random.nextInt(legal.size)]
        }
      }

      LudoDifficulty.NORMAL -> {
        // Score every legal token, then randomize only among equal best moves.
        // maxByOrNull alone always returns the first token on a tie, which
        // makes stacked/start-square tokens appear to be ignored by the AI.
        chooseBestWithRandomTieBreak(legal, random) { id ->
          val token = tokenMap[id] ?: return@chooseBestWithRandomTieBreak Int.MIN_VALUE
          scoreMoveNormal(state, token, die)
        }
      }

      LudoDifficulty.HARD -> {
        chooseBestWithRandomTieBreak(legal, random) { id ->
          val token = tokenMap[id] ?: return@chooseBestWithRandomTieBreak Int.MIN_VALUE
          scoreMoveHard(state, token, die)
        }
      }
    }
  }

  /**
   * Selects randomly from all equally highest-scoring legal tokens.
   * This prevents stable token ordering from making the computer reuse slot 1
   * whenever several tokens occupy equivalent positions (especially at start).
   */
  private fun chooseBestWithRandomTieBreak(
    legal: List<String>,
    random: Random,
    score: (String) -> Int,
  ): String {
    val scored = legal.map { id -> id to score(id) }
    val bestScore = scored.maxOfOrNull { it.second } ?: return legal.first()
    val bestMoves = scored.filter { it.second == bestScore }.map { it.first }
    return bestMoves[random.nextInt(bestMoves.size)]
  }

  private fun scoreMoveNormal(state: LudoGameState, token: LudoToken, die: Int): Int {
    val color = token.owner
    val dest = LudoEngine.computeDestination(color, token.position, die) ?: return -1000
    var score = 0
    if (dest is LudoPosition.Finished) score += 120
    if (token.position is LudoPosition.Yard && dest is LudoPosition.Track) score += 55
    if (dest is LudoPosition.HomeLane) score += 45 + dest.step * 6
    if (dest is LudoPosition.Track) {
      val globalDest = LudoEngine.globalTrackIndex(color, dest.progress)
      if (isCaptureAt(state, color, globalDest)) score += 90
      if (LudoEngine.isSafeGlobalCell(globalDest)) score += 35
      score += dest.progress / 2
    }
    return score
  }

  private fun scoreMoveHard(state: LudoGameState, token: LudoToken, die: Int): Int {
    val color = token.owner
    val dest = LudoEngine.computeDestination(color, token.position, die) ?: return -1000
    var score = scoreMoveNormal(state, token, die)

    val fromDanger =
      (token.position as? LudoPosition.Track)?.let { p ->
        val g = LudoEngine.globalTrackIndex(color, p.progress)
        !LudoEngine.isSafeGlobalCell(g) && opponentThreatCount(state, color, g) > 0
      } ?: false
    if (fromDanger) score += 40 // Reward escaping immediate capture threat.

    if (dest is LudoPosition.Track) {
      val globalDest = LudoEngine.globalTrackIndex(color, dest.progress)
      val alliesAlreadyHere =
        state.tokens.count {
          it.id != token.id &&
            it.owner == color &&
            it.position is LudoPosition.Track &&
            LudoEngine.globalTrackIndex(color, it.position.progress) == globalDest
        }
      if (alliesAlreadyHere >= 1) {
        score += 32 // Forming a blockade protects both tokens and slows opponents.
      }
      if (!LudoEngine.isSafeGlobalCell(globalDest) && alliesAlreadyHere == 0) {
        val threats = opponentThreatCount(state, color, globalDest)
        score -= threats * 28 // Penalize exposing a single token within 1..6 of opponents.
      }
      // Bonus for staying in front of opponent entry cells less often when alone.
      if (alliesAlreadyHere == 0 && LudoEngine.START_CELLS.any { it != color.startIndex && it == globalDest }) {
        score += 10
      }
    }

    // Avoid breaking an existing blockade unnecessarily if exposed.
    if (token.position is LudoPosition.Track) {
      val fromGlobal = LudoEngine.globalTrackIndex(color, token.position.progress)
      val alliesLeftBehind =
        state.tokens.count {
          it.id != token.id &&
            it.owner == color &&
            it.position is LudoPosition.Track &&
            LudoEngine.globalTrackIndex(color, it.position.progress) == fromGlobal
        }
      if (alliesLeftBehind == 1 && !LudoEngine.isSafeGlobalCell(fromGlobal) && opponentThreatCount(state, color, fromGlobal) > 0) {
        score -= 22
      }
    }

    return score
  }

  private fun isCaptureAt(state: LudoGameState, color: LudoColor, globalCell: Int): Boolean {
    if (LudoEngine.isSafeGlobalCell(globalCell)) return false
    val opponents =
      state.tokens.count {
        it.owner != color &&
          it.position is LudoPosition.Track &&
          LudoEngine.globalTrackIndex(it.owner, it.position.progress) == globalCell
      }
    return opponents == 1
  }

  private fun opponentThreatCount(state: LudoGameState, color: LudoColor, globalCell: Int): Int {
    return state.tokens.count { opp ->
      if (opp.owner == color) return@count false
      val p = opp.position as? LudoPosition.Track ?: return@count false
      val oppGlobal = LudoEngine.globalTrackIndex(opp.owner, p.progress)
      val dist = ((globalCell - oppGlobal) + LudoGameState.TRACK_SIZE) % LudoGameState.TRACK_SIZE
      dist in 1..6 && p.progress + dist <= LudoGameState.MAX_TRACK_PROGRESS
    }
  }
}
