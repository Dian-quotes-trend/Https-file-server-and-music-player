package com.example.lanfilebox.hub

import java.util.UUID
import kotlin.random.Random

/**
 * Pure, deterministic Ludo rules engine implementing the canonical specification in ludo.md:
 * - 2, 3, or 4 players (2P = Red vs Yellow opposite corners; 3P = Red, Green, Yellow; 4P = all 4)
 * - Roll 6 to leave yard (consumes the 6; lands on owner's start cell)
 * - 6 grants an extra roll (even when no token can legally move)
 * - 3rd consecutive 6 forfeits the roll and ends the turn immediately
 * - Safe cells (starts + 4 star cells) protect from capture
 * - 2+ same-color tokens on one shared-track cell form a blockade (cannot land on or pass through)
 * - Captures return an unprotected single opponent token to yard (no extra roll for capture)
 * - Exact roll required to enter the center home position
 */
object LudoEngine {

  val STAR_SAFE_CELLS: Set<Int> = setOf(8, 21, 34, 47)
  val START_CELLS: Set<Int> = LudoColor.entries.map { it.startIndex }.toSet()
  val ALL_SAFE_CELLS: Set<Int> = START_CELLS + STAR_SAFE_CELLS

  /** Standard 52-cell clockwise outer circuit mapped to a 15x15 grid. */
  val TRACK_COORDS: List<LudoGridCoord> =
    listOf(
      // 0..4 (Red start at 0)
      LudoGridCoord(6, 1), LudoGridCoord(6, 2), LudoGridCoord(6, 3), LudoGridCoord(6, 4), LudoGridCoord(6, 5),
      // 5..10 (up left side of top arm; star at 8)
      LudoGridCoord(5, 6), LudoGridCoord(4, 6), LudoGridCoord(3, 6), LudoGridCoord(2, 6), LudoGridCoord(1, 6), LudoGridCoord(0, 6),
      // 11 (top cap, Green home entry)
      LudoGridCoord(0, 7),
      // 12..17 (down right side of top arm; Green start at 13)
      LudoGridCoord(0, 8), LudoGridCoord(1, 8), LudoGridCoord(2, 8), LudoGridCoord(3, 8), LudoGridCoord(4, 8), LudoGridCoord(5, 8),
      // 18..23 (right top row; star at 21)
      LudoGridCoord(6, 9), LudoGridCoord(6, 10), LudoGridCoord(6, 11), LudoGridCoord(6, 12), LudoGridCoord(6, 13), LudoGridCoord(6, 14),
      // 24 (right cap, Yellow home entry)
      LudoGridCoord(7, 14),
      // 25..30 (right bottom row; Yellow start at 26)
      LudoGridCoord(8, 14), LudoGridCoord(8, 13), LudoGridCoord(8, 12), LudoGridCoord(8, 11), LudoGridCoord(8, 10), LudoGridCoord(8, 9),
      // 31..36 (down right side of bottom arm; star at 34)
      LudoGridCoord(9, 8), LudoGridCoord(10, 8), LudoGridCoord(11, 8), LudoGridCoord(12, 8), LudoGridCoord(13, 8), LudoGridCoord(14, 8),
      // 37 (bottom cap, Blue home entry)
      LudoGridCoord(14, 7),
      // 38..43 (up left side of bottom arm; Blue start at 39)
      LudoGridCoord(14, 6), LudoGridCoord(13, 6), LudoGridCoord(12, 6), LudoGridCoord(11, 6), LudoGridCoord(10, 6), LudoGridCoord(9, 6),
      // 44..49 (left bottom row; star at 47)
      LudoGridCoord(8, 5), LudoGridCoord(8, 4), LudoGridCoord(8, 3), LudoGridCoord(8, 2), LudoGridCoord(8, 1), LudoGridCoord(8, 0),
      // 50 (left cap, Red home entry)
      LudoGridCoord(7, 0),
      // 51 (top-left corner wrapping back to 0)
      LudoGridCoord(6, 0),
    )

  fun colorsForPlayerCount(playerCount: Int): List<LudoColor> =
    when (playerCount) {
      2 -> listOf(LudoColor.RED, LudoColor.YELLOW)
      3 -> listOf(LudoColor.RED, LudoColor.GREEN, LudoColor.YELLOW)
      4 -> listOf(LudoColor.RED, LudoColor.GREEN, LudoColor.YELLOW, LudoColor.BLUE)
      else -> throw IllegalArgumentException("Ludo supports 2, 3, or 4 players (got $playerCount)")
    }

  fun globalTrackIndex(color: LudoColor, progress: Int): Int {
    val safeProg = ((progress % LudoGameState.TRACK_SIZE) + LudoGameState.TRACK_SIZE) % LudoGameState.TRACK_SIZE
    return (color.startIndex + safeProg) % LudoGameState.TRACK_SIZE
  }

  fun isSafeGlobalCell(globalIndex: Int): Boolean =
    globalIndex in ALL_SAFE_CELLS

  fun homeLaneCoord(color: LudoColor, step: Int): LudoGridCoord {
    val s = step.coerceIn(0, LudoGameState.HOME_LANE_LENGTH - 1)
    return when (color) {
      LudoColor.RED -> LudoGridCoord(7, 1 + s)
      LudoColor.GREEN -> LudoGridCoord(1 + s, 7)
      LudoColor.YELLOW -> LudoGridCoord(7, 13 - s)
      LudoColor.BLUE -> LudoGridCoord(13 - s, 7)
    }
  }

  fun finishCoord(color: LudoColor): LudoGridCoord =
    when (color) {
      LudoColor.RED -> LudoGridCoord(7, 6)
      LudoColor.GREEN -> LudoGridCoord(6, 7)
      LudoColor.YELLOW -> LudoGridCoord(7, 8)
      LudoColor.BLUE -> LudoGridCoord(8, 7)
    }

  fun yardCoord(color: LudoColor, slot: Int): LudoGridCoord {
    val (baseRow, baseCol) =
      when (color) {
        LudoColor.RED -> 0 to 0
        LudoColor.GREEN -> 0 to 9
        LudoColor.YELLOW -> 9 to 9
        LudoColor.BLUE -> 9 to 0
      }
    return when (slot.coerceIn(0, 3)) {
      0 -> LudoGridCoord(baseRow + 2, baseCol + 2)
      1 -> LudoGridCoord(baseRow + 2, baseCol + 3)
      2 -> LudoGridCoord(baseRow + 3, baseCol + 2)
      else -> LudoGridCoord(baseRow + 3, baseCol + 3)
    }
  }

  fun boardCoordFor(token: LudoToken): LudoGridCoord =
    when (val p = token.position) {
      LudoPosition.Yard -> yardCoord(token.owner, token.slot)
      is LudoPosition.Track -> TRACK_COORDS[globalTrackIndex(token.owner, p.progress)]
      is LudoPosition.HomeLane -> homeLaneCoord(token.owner, p.step)
      LudoPosition.Finished -> finishCoord(token.owner)
    }

  fun createGame(
    playerCount: Int,
    setups: List<LudoPlayerSetup>,
    difficulty: LudoDifficulty = LudoDifficulty.NORMAL,
    soundEnabled: Boolean = true,
    nowMs: Long = System.currentTimeMillis(),
    gameId: String = UUID.randomUUID().toString(),
  ): LudoGameState {
    require(playerCount in 2..4) { "Player count must be 2, 3, or 4." }
    require(setups.size == playerCount) { "Expected $playerCount player setup entries." }
    require(setups.any { it.controller == LudoControllerType.HUMAN }) {
      "At least one human player is required."
    }
    val colors = colorsForPlayerCount(playerCount)
    val players =
      colors.mapIndexed { idx, color ->
        val setup = setups[idx]
        val trimmed = setup.name.trim().take(18).ifBlank { "Player ${idx + 1}" }
        LudoPlayer(color = color, seatIndex = idx, name = trimmed, controller = setup.controller)
      }
    val tokens =
      players.flatMap { p ->
        (0..3).map { slot ->
          LudoToken(
            id = "${p.color.id}_$slot",
            owner = p.color,
            slot = slot,
            position = LudoPosition.Yard,
          )
        }
      }
    val first = players.first()
    val startMsg =
      if (first.controller == LudoControllerType.COMPUTER) "Computer thinking…"
      else "Roll a 6 to enter"
    return LudoGameState(
      gameId = gameId,
      rulesVersion = LudoGameState.RULES_VERSION,
      playerCount = playerCount,
      players = players,
      activePlayerIndex = 0,
      tokens = tokens,
      phase = LudoPhase.WAITING_FOR_ROLL,
      resumePhase = LudoPhase.WAITING_FOR_ROLL,
      aiDifficulty = difficulty,
      lastMessage = startMsg,
      soundEnabled = soundEnabled,
      updatedAtMs = nowMs,
    )
  }

  /** Returns global cell indices where `color` has 2 or more tokens (forming a blockade). */
  fun blockadesByColor(state: LudoGameState): Map<Int, LudoColor> {
    val grouped =
      state.tokens
        .mapNotNull { t ->
          val p = t.position as? LudoPosition.Track ?: return@mapNotNull null
          globalTrackIndex(t.owner, p.progress) to t.owner
        }
        .groupBy({ it.first }, { it.second })
    val result = mutableMapOf<Int, LudoColor>()
    for ((cell, owners) in grouped) {
      val counts = owners.groupingBy { it }.eachCount()
      val blocker = counts.entries.firstOrNull { it.value >= 2 }?.key
      if (blocker != null) {
        result[cell] = blocker
      }
    }
    return result
  }

  fun computeDestination(color: LudoColor, from: LudoPosition, die: Int): LudoPosition? {
    if (die !in 1..6) return null
    return when (from) {
      LudoPosition.Yard -> if (die == 6) LudoPosition.Track(0) else null
      is LudoPosition.Track -> {
        val next = from.progress + die
        when {
          next <= LudoGameState.MAX_TRACK_PROGRESS -> LudoPosition.Track(next)
          next <= LudoGameState.MAX_TRACK_PROGRESS + LudoGameState.HOME_LANE_LENGTH ->
            LudoPosition.HomeLane(next - (LudoGameState.MAX_TRACK_PROGRESS + 1))
          next == LudoGameState.FINISH_PROGRESS -> LudoPosition.Finished
          else -> null
        }
      }
      is LudoPosition.HomeLane -> {
        val next = from.step + die
        when {
          next < LudoGameState.HOME_LANE_LENGTH -> LudoPosition.HomeLane(next)
          next == LudoGameState.HOME_LANE_LENGTH -> LudoPosition.Finished
          else -> null
        }
      }
      LudoPosition.Finished -> null
    }
  }

  private fun isBlockedPath(state: LudoGameState, color: LudoColor, from: LudoPosition, die: Int): Boolean {
    val blockades = blockadesByColor(state)
    if (blockades.isEmpty()) return false
    return when (from) {
      LudoPosition.Yard -> {
        val startBlocker = blockades[color.startIndex]
        startBlocker != null && startBlocker != color
      }
      is LudoPosition.Track -> {
        val maxShared = minOf(from.progress + die, LudoGameState.MAX_TRACK_PROGRESS)
        for (prog in (from.progress + 1)..maxShared) {
          val gIdx = globalTrackIndex(color, prog)
          val blocker = blockades[gIdx]
          if (blocker != null && blocker != color) return true
        }
        false
      }
      is LudoPosition.HomeLane, LudoPosition.Finished -> false
    }
  }

  fun legalMoves(state: LudoGameState, die: Int): List<String> {
    if (state.winner != null || die !in 1..6) return emptyList()
    val activeColor = state.activePlayer.color
    return state.tokens
      .filter { it.owner == activeColor }
      .filter { token ->
        val dest = computeDestination(activeColor, token.position, die) ?: return@filter false
        // Must not land on or pass through any opponent blockade.
        if (isBlockedPath(state, activeColor, token.position, die)) return@filter false
        // Extra safety check: destination cannot hold >=2 opponent tokens.
        if (dest is LudoPosition.Track) {
          val destGlobal = globalTrackIndex(activeColor, dest.progress)
          val oppCount =
            state.tokens.count {
              it.owner != activeColor &&
                it.position is LudoPosition.Track &&
                globalTrackIndex(it.owner, it.position.progress) == destGlobal
            }
          if (oppCount >= 2) return@filter false
        }
        true
      }
      .map { it.id }
  }

  fun computeAnimationPath(token: LudoToken, dest: LudoPosition): List<LudoGridCoord> {
    val startPos = token.position
    val color = token.owner
    if (startPos is LudoPosition.Yard && dest is LudoPosition.Track) {
      return listOf(yardCoord(color, token.slot), TRACK_COORDS[globalTrackIndex(color, dest.progress)])
    }
    val path = mutableListOf<LudoGridCoord>()
    when (startPos) {
      is LudoPosition.Track -> {
        val endProg =
          when (dest) {
            is LudoPosition.Track -> dest.progress
            is LudoPosition.HomeLane -> LudoGameState.MAX_TRACK_PROGRESS + 1 + dest.step
            LudoPosition.Finished -> LudoGameState.FINISH_PROGRESS
            LudoPosition.Yard -> return emptyList()
          }
        for (p in startPos.progress..endProg) {
          path +=
            when {
              p <= LudoGameState.MAX_TRACK_PROGRESS -> TRACK_COORDS[globalTrackIndex(color, p)]
              p < LudoGameState.FINISH_PROGRESS -> homeLaneCoord(color, p - (LudoGameState.MAX_TRACK_PROGRESS + 1))
              else -> finishCoord(color)
            }
        }
      }
      is LudoPosition.HomeLane -> {
        val endStep =
          when (dest) {
            is LudoPosition.HomeLane -> dest.step
            LudoPosition.Finished -> LudoGameState.HOME_LANE_LENGTH
            else -> return emptyList()
          }
        for (s in startPos.step..endStep) {
          path += if (s < LudoGameState.HOME_LANE_LENGTH) homeLaneCoord(color, s) else finishCoord(color)
        }
      }
      else -> Unit
    }
    return path
  }

  fun rollDie(
    state: LudoGameState,
    diceRoller: () -> Int = { Random.nextInt(1, 7) },
    nowMs: Long = System.currentTimeMillis(),
  ): LudoStepResult {
    if (state.winner != null || state.phase != LudoPhase.WAITING_FOR_ROLL) {
      return LudoStepResult(
        state = state,
        accepted = false,
        message = "Cannot roll right now.",
        soundEvents = listOf(LudoSoundEvent.INVALID),
      )
    }
    val die = diceRoller().coerceIn(1, 6)
    val player = state.activePlayer
    val nextSixCount = if (die == 6) state.consecutiveSixes + 1 else 0

    // Third consecutive six forfeits the roll and ends the turn immediately.
    if (nextSixCount >= 3) {
      val record =
        LudoMoveRecord(
          turnNumber = state.turnNumber,
          color = player.color,
          playerName = player.name,
          dieValue = die,
          tokenId = null,
          description = "${player.name} rolled a 3rd 6 — turn forfeited!",
          forfeitedThreeSixes = true,
        )
      val advanced =
        advanceTurn(
          state.copy(
            currentDie = die,
            consecutiveSixes = 0,
            legalTokenIds = emptyList(),
            lastMove = record,
            moveHistory = (state.moveHistory + record).takeLast(60),
            updatedAtMs = nowMs,
          ),
          messagePrefix = "3rd consecutive 6 forfeited! ",
        )
      return LudoStepResult(
        state = advanced,
        accepted = true,
        message = advanced.lastMessage,
        soundEvents = listOf(LudoSoundEvent.DICE_SETTLE, LudoSoundEvent.INVALID, LudoSoundEvent.TURN_CHANGE),
      )
    }

    val legal = legalMoves(state, die)
    if (legal.isNotEmpty()) {
      val updated =
        state.copy(
          phase = LudoPhase.AWAITING_TOKEN_SELECTION,
          currentDie = die,
          consecutiveSixes = nextSixCount,
          legalTokenIds = legal,
          lastMessage =
            if (die == 6) "Rolled 6! Choose a token (extra roll)"
            else "Rolled $die — Choose a token",
          handoverPendingFor = null,
          updatedAtMs = nowMs,
        )
      return LudoStepResult(
        state = updated,
        accepted = true,
        message = updated.lastMessage,
        soundEvents = listOf(LudoSoundEvent.DICE_SETTLE),
      )
    }

    // No legal move exists for this roll.
    val record =
      LudoMoveRecord(
        turnNumber = state.turnNumber,
        color = player.color,
        playerName = player.name,
        dieValue = die,
        tokenId = null,
        description =
          if (die == 6) "${player.name} rolled 6 — No valid moves, extra roll!"
          else "${player.name} rolled $die — No valid moves.",
      )
    if (die == 6) {
      // Spec §5.5: rolling a 6 with no legal move still grants an extra roll while preventing illegal moves.
      val extraRollState =
        state.copy(
          phase = LudoPhase.WAITING_FOR_ROLL,
          currentDie = die,
          consecutiveSixes = nextSixCount,
          legalTokenIds = emptyList(),
          lastMessage = "No valid moves — Extra roll!",
          lastMove = record,
          moveHistory = (state.moveHistory + record).takeLast(60),
          handoverPendingFor = null,
          updatedAtMs = nowMs,
        )
      return LudoStepResult(
        state = extraRollState,
        accepted = true,
        message = extraRollState.lastMessage,
        soundEvents = listOf(LudoSoundEvent.DICE_SETTLE),
      )
    }

    val advanced =
      advanceTurn(
        state.copy(
          currentDie = die,
          consecutiveSixes = 0,
          legalTokenIds = emptyList(),
          lastMove = record,
          moveHistory = (state.moveHistory + record).takeLast(60),
          updatedAtMs = nowMs,
        ),
        messagePrefix = "No valid moves ($die) · ",
      )
    return LudoStepResult(
      state = advanced,
      accepted = true,
      message = advanced.lastMessage,
      soundEvents = listOf(LudoSoundEvent.DICE_SETTLE, LudoSoundEvent.TURN_CHANGE),
    )
  }

  fun applyMove(
    state: LudoGameState,
    tokenId: String,
    nowMs: Long = System.currentTimeMillis(),
  ): LudoStepResult {
    val die = state.currentDie
    if (state.winner != null || state.phase != LudoPhase.AWAITING_TOKEN_SELECTION || die == null) {
      return LudoStepResult(
        state = state,
        accepted = false,
        message = "Cannot move a token right now.",
        soundEvents = listOf(LudoSoundEvent.INVALID),
      )
    }
    if (tokenId !in state.legalTokenIds) {
      return LudoStepResult(
        state = state,
        accepted = false,
        message = "That token cannot move with a roll of $die.",
        soundEvents = listOf(LudoSoundEvent.INVALID),
      )
    }
    val player = state.activePlayer
    val token = state.tokens.firstOrNull { it.id == tokenId }
    if (token == null || token.owner != player.color) {
      return LudoStepResult(
        state = state,
        accepted = false,
        message = "You can only move your own tokens.",
        soundEvents = listOf(LudoSoundEvent.INVALID),
      )
    }
    // Re-validate destination and blockade rules atomically before committing.
    val dest = computeDestination(player.color, token.position, die)
    if (dest == null || isBlockedPath(state, player.color, token.position, die)) {
      return LudoStepResult(
        state = state,
        accepted = false,
        message = "Illegal move rejected.",
        soundEvents = listOf(LudoSoundEvent.INVALID),
      )
    }

    val enteredFromYard = token.position is LudoPosition.Yard
    val reachedHome = dest is LudoPosition.Finished
    val animPath = computeAnimationPath(token, dest)
    var capturedTokenId: String? = null
    val updatedTokens = state.tokens.toMutableList()
    val movingIdx = updatedTokens.indexOfFirst { it.id == tokenId }
    updatedTokens[movingIdx] = token.copy(position = dest)

    // Capture check on unprotected shared-track cells.
    if (dest is LudoPosition.Track) {
      val destGlobal = globalTrackIndex(player.color, dest.progress)
      if (!isSafeGlobalCell(destGlobal)) {
        val opponentsHere =
          updatedTokens.withIndex().filter { (_, t) ->
            t.owner != player.color &&
              t.position is LudoPosition.Track &&
              globalTrackIndex(t.owner, t.position.progress) == destGlobal
          }
        if (opponentsHere.size == 1) {
          val target = opponentsHere.first()
          capturedTokenId = target.value.id
          updatedTokens[target.index] = target.value.copy(position = LudoPosition.Yard)
        }
      }
    }

    val soundEvents = mutableListOf<LudoSoundEvent>()
    when {
      reachedHome -> soundEvents += LudoSoundEvent.TOKEN_HOME
      enteredFromYard -> soundEvents += LudoSoundEvent.TOKEN_ENTER
      else -> soundEvents += LudoSoundEvent.TOKEN_STEP
    }
    if (capturedTokenId != null) {
      soundEvents += LudoSoundEvent.CAPTURE
    }

    val desc =
      when {
        reachedHome && capturedTokenId != null -> "${player.name} finished token #${token.slot + 1}!"
        reachedHome -> "${player.name} brought token #${token.slot + 1} home!"
        capturedTokenId != null -> "${player.name} captured an opponent token!"
        enteredFromYard -> "${player.name} entered token #${token.slot + 1} onto the track."
        else -> "${player.name} moved token #${token.slot + 1} by $die."
      }
    val record =
      LudoMoveRecord(
        turnNumber = state.turnNumber,
        color = player.color,
        playerName = player.name,
        dieValue = die,
        tokenId = token.id,
        description = desc,
        capturedTokenId = capturedTokenId,
        reachedHome = reachedHome,
        enteredFromYard = enteredFromYard,
      )

    val allFinished = updatedTokens.count { it.owner == player.color && it.position is LudoPosition.Finished } == 4
    val baseNext =
      state.copy(
        tokens = updatedTokens,
        legalTokenIds = emptyList(),
        lastMove = record,
        moveHistory = (state.moveHistory + record).takeLast(60),
        updatedAtMs = nowMs,
      )

    if (allFinished) {
      val rankings =
        listOf(player.color) +
          state.players
            .map { it.color }
            .filter { it != player.color }
            .sortedByDescending { c ->
              updatedTokens.count { it.owner == c && it.position is LudoPosition.Finished } * 100 +
                updatedTokens.filter { it.owner == c }.sumOf { t -> progressScore(t.position) }
            }
      soundEvents += LudoSoundEvent.VICTORY
      val winLabel =
        if (player.controller == LudoControllerType.HUMAN && state.players.count { it.controller == LudoControllerType.HUMAN } == 1) {
          "You won! (${player.name})"
        } else {
          "${player.name} (${player.color.displayName}) won!"
        }
      val won =
        baseNext.copy(
          phase = LudoPhase.GAME_OVER,
          winner = player.color,
          rankings = rankings,
          currentDie = die,
          consecutiveSixes = 0,
          handoverPendingFor = null,
          lastMessage = winLabel,
        )
      return LudoStepResult(
        state = won,
        accepted = true,
        message = won.lastMessage,
        soundEvents = soundEvents,
        animatedTokenId = tokenId,
        animationPath = animPath,
        capturedTokenId = capturedTokenId,
      )
    }

    // Spec §5.3 & §5.5: ONLY a rolled 6 grants an extra roll (captures do not).
    val nextState =
      if (die == 6) {
        val statusPrefix =
          when {
            reachedHome -> "Token home! "
            capturedTokenId != null -> "Captured! "
            else -> ""
          }
        baseNext.copy(
          phase = LudoPhase.WAITING_FOR_ROLL,
          handoverPendingFor = null,
          lastMessage = "${statusPrefix}Extra roll for ${player.name}!",
        )
      } else {
        soundEvents += LudoSoundEvent.TURN_CHANGE
        val prefix =
          when {
            reachedHome -> "Token home! "
            capturedTokenId != null -> "Captured! "
            else -> ""
          }
        advanceTurn(baseNext.copy(consecutiveSixes = 0), messagePrefix = prefix)
      }

    return LudoStepResult(
      state = nextState,
      accepted = true,
      message = nextState.lastMessage,
      soundEvents = soundEvents,
      animatedTokenId = tokenId,
      animationPath = animPath,
      capturedTokenId = capturedTokenId,
    )
  }

  private fun progressScore(pos: LudoPosition): Int =
    when (pos) {
      LudoPosition.Yard -> 0
      is LudoPosition.Track -> pos.progress + 1
      is LudoPosition.HomeLane -> LudoGameState.MAX_TRACK_PROGRESS + 2 + pos.step
      LudoPosition.Finished -> LudoGameState.FINISH_PROGRESS + 10
    }

  private fun advanceTurn(state: LudoGameState, messagePrefix: String = ""): LudoGameState {
    val prevPlayer = state.activePlayer
    val nextIndex = (state.activePlayerIndex + 1) % state.players.size
    val nextPlayer = state.players[nextIndex]
    val needsHandover =
      prevPlayer.controller == LudoControllerType.HUMAN &&
        nextPlayer.controller == LudoControllerType.HUMAN &&
        state.playerCount >= 2
    val actionHint =
      if (nextPlayer.controller == LudoControllerType.COMPUTER) {
        "Computer thinking…"
      } else if (state.tokens.none {
          it.owner == nextPlayer.color && (it.position is LudoPosition.Track || it.position is LudoPosition.HomeLane)
        }
      ) {
        "Roll a 6 to enter"
      } else {
        "Roll dice"
      }
    return state.copy(
      activePlayerIndex = nextIndex,
      phase = LudoPhase.WAITING_FOR_ROLL,
      currentDie = null,
      consecutiveSixes = 0,
      turnNumber = state.turnNumber + 1,
      legalTokenIds = emptyList(),
      handoverPendingFor = if (needsHandover) nextPlayer.color else null,
      lastMessage = if (messagePrefix.isNotEmpty()) "$messagePrefix$actionHint" else "${nextPlayer.name}: $actionHint",
    )
  }

  fun pauseGame(state: LudoGameState): LudoGameState =
    if (state.phase == LudoPhase.PAUSED || state.phase == LudoPhase.GAME_OVER || state.phase == LudoPhase.SETUP) state
    else state.copy(phase = LudoPhase.PAUSED, resumePhase = state.phase)

  fun resumeGame(state: LudoGameState): LudoGameState =
    if (state.phase != LudoPhase.PAUSED) state
    else state.copy(phase = if (state.resumePhase == LudoPhase.PAUSED) LudoPhase.WAITING_FOR_ROLL else state.resumePhase)

  fun dismissHandover(state: LudoGameState): LudoGameState =
    if (state.handoverPendingFor == null) state else state.copy(handoverPendingFor = null)

  /** Validate invariants of a restored game state before exposing it to the UI. */
  fun isValidRestoredState(state: LudoGameState): Boolean {
    if (state.rulesVersion != LudoGameState.RULES_VERSION) return false
    if (state.playerCount !in 2..4) return false
    if (state.players.size != state.playerCount) return false
    if (state.players.none { it.controller == LudoControllerType.HUMAN }) return false
    if (state.players.map { it.color }.distinct().size != state.playerCount) return false
    if (state.activePlayerIndex !in state.players.indices) return false
    if (state.tokens.size != state.playerCount * 4) return false
    val validColors = state.players.map { it.color }.toSet()
    if (state.tokens.any { it.owner !in validColors || it.slot !in 0..3 }) return false
    if (state.tokens.map { it.id }.distinct().size != state.tokens.size) return false
    for (color in validColors) {
      val slots = state.tokens.filter { it.owner == color }.map { it.slot }.toSet()
      if (slots != setOf(0, 1, 2, 3)) return false
    }
    for (t in state.tokens) {
      when (val p = t.position) {
        LudoPosition.Yard, LudoPosition.Finished -> Unit
        is LudoPosition.Track -> if (p.progress !in 0..LudoGameState.MAX_TRACK_PROGRESS) return false
        is LudoPosition.HomeLane -> if (p.step !in 0 until LudoGameState.HOME_LANE_LENGTH) return false
      }
    }
    if (state.phase == LudoPhase.GAME_OVER && state.winner !in validColors) return false
    if (state.winner != null && state.winner !in validColors) return false
    if (state.currentDie != null && state.currentDie !in 1..6) return false
    if (state.phase == LudoPhase.AWAITING_TOKEN_SELECTION) {
      val die = state.currentDie ?: return false
      val legal = legalMoves(state, die)
      if (legal.isEmpty() || state.legalTokenIds.any { it !in legal }) return false
    }
    return true
  }
}
