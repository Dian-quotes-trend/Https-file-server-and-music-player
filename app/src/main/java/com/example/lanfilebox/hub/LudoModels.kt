package com.example.lanfilebox.hub

/**
 * Canonical Ludo domain models.
 *
 * Board geometry (standard 15x15 cross grid):
 * - Shared outer circuit has 52 cells indexed 0..51 clockwise.
 * - Red starts at 0 (row 6, col 1), Green at 13 (row 1, col 8),
 *   Yellow at 26 (row 8, col 13), Blue at 39 (row 13, col 6).
 * - Safe cells: start cells (0, 13, 26, 39) and star cells (8, 21, 34, 47).
 * - A token traverses track progress 0..50 (51 shared cells from its start to
 *   its home-column entry cell), then enters private home lane steps 0..4,
 *   and finally reaches Finished (step 5 / center triangle).
 */
enum class LudoColor(
  val id: String,
  val displayName: String,
  val startIndex: Int,
  val colorHex: Long,
  val darkHex: Long,
  val tintHex: Long,
) {
  RED("red", "Red", 0, 0xFFF04452, 0xFFB4232F, 0xFFFDE8EA),
  GREEN("green", "Green", 13, 0xFF18B95A, 0xFF117A3B, 0xFFE2F7EB),
  YELLOW("yellow", "Yellow", 26, 0xFFF6C644, 0xFFA16207, 0xFFFEF6DC),
  BLUE("blue", "Blue", 39, 0xFF2685F5, 0xFF1558AC, 0xFFE5F0FE);

  companion object {
    fun fromId(raw: String?): LudoColor? =
      entries.firstOrNull { it.id.equals(raw?.trim(), ignoreCase = true) }
  }
}

enum class LudoControllerType(val id: String, val label: String) {
  HUMAN("human", "Human"),
  COMPUTER("computer", "Computer");

  companion object {
    fun fromId(raw: String?): LudoControllerType? =
      entries.firstOrNull { it.id.equals(raw?.trim(), ignoreCase = true) }
  }
}

enum class LudoDifficulty(val id: String, val label: String, val description: String) {
  EASY("easy", "Easy", "Relaxed play with light, randomized valid moves."),
  NORMAL("normal", "Normal", "Prioritizes captures, safe cells, yard entry, and finishing."),
  HARD("hard", "Hard", "Weighs threats, blockades, captures, and safe progression.");

  companion object {
    fun fromId(raw: String?): LudoDifficulty? =
      entries.firstOrNull { it.id.equals(raw?.trim(), ignoreCase = true) }
  }
}

enum class LudoPhase(val id: String) {
  SETUP("setup"),
  WAITING_FOR_ROLL("waitingForRoll"),
  ROLLING("rolling"),
  AWAITING_TOKEN_SELECTION("awaitingTokenSelection"),
  MOVING_TOKEN("movingToken"),
  TURN_TRANSITION("turnTransition"),
  GAME_OVER("gameOver"),
  PAUSED("paused");

  companion object {
    fun fromId(raw: String?): LudoPhase? =
      entries.firstOrNull { it.id.equals(raw?.trim(), ignoreCase = true) }
  }
}

enum class LudoSoundEvent {
  DICE_ROLL,
  DICE_SETTLE,
  TOKEN_STEP,
  TOKEN_ENTER,
  CAPTURE,
  TOKEN_HOME,
  TURN_CHANGE,
  VICTORY,
  INVALID,
}

sealed interface LudoPosition {
  data object Yard : LudoPosition
  /** Relative progress from owner's start cell (0..50 on shared outer track). */
  data class Track(val progress: Int) : LudoPosition
  /** Private home-lane step (0..4; 5 becomes Finished). */
  data class HomeLane(val step: Int) : LudoPosition
  data object Finished : LudoPosition
}

data class LudoToken(
  val id: String,
  val owner: LudoColor,
  val slot: Int, // 0..3
  val position: LudoPosition = LudoPosition.Yard,
)

data class LudoPlayerSetup(
  val name: String,
  val controller: LudoControllerType = LudoControllerType.HUMAN,
)

data class LudoPlayer(
  val color: LudoColor,
  val seatIndex: Int,
  val name: String,
  val controller: LudoControllerType,
)

data class LudoMoveRecord(
  val turnNumber: Int,
  val color: LudoColor,
  val playerName: String,
  val dieValue: Int,
  val tokenId: String?,
  val description: String,
  val capturedTokenId: String? = null,
  val reachedHome: Boolean = false,
  val enteredFromYard: Boolean = false,
  val forfeitedThreeSixes: Boolean = false,
)

data class LudoGridCoord(val row: Int, val col: Int)

data class LudoStepResult(
  val state: LudoGameState,
  val accepted: Boolean,
  val message: String = "",
  val soundEvents: List<LudoSoundEvent> = emptyList(),
  val animatedTokenId: String? = null,
  val animationPath: List<LudoGridCoord> = emptyList(),
  val capturedTokenId: String? = null,
)

data class LudoGameState(
  val gameId: String,
  val rulesVersion: Int = RULES_VERSION,
  val playerCount: Int,
  val players: List<LudoPlayer>,
  val activePlayerIndex: Int = 0,
  val tokens: List<LudoToken>,
  val phase: LudoPhase = LudoPhase.WAITING_FOR_ROLL,
  val resumePhase: LudoPhase = LudoPhase.WAITING_FOR_ROLL,
  val currentDie: Int? = null,
  val consecutiveSixes: Int = 0,
  val turnNumber: Int = 1,
  val legalTokenIds: List<String> = emptyList(),
  val lastMessage: String = "Roll a 6 to enter a token.",
  val lastMove: LudoMoveRecord? = null,
  val moveHistory: List<LudoMoveRecord> = emptyList(),
  val winner: LudoColor? = null,
  val rankings: List<LudoColor> = emptyList(),
  val aiDifficulty: LudoDifficulty = LudoDifficulty.NORMAL,
  val handoverPendingFor: LudoColor? = null,
  val soundEnabled: Boolean = true,
  val updatedAtMs: Long = 0L,
) {
  val activePlayer: LudoPlayer
    get() = players[activePlayerIndex.coerceIn(0, (players.size - 1).coerceAtLeast(0))]

  fun tokensFor(color: LudoColor): List<LudoToken> = tokens.filter { it.owner == color }

  fun finishedCount(color: LudoColor): Int =
    tokens.count { it.owner == color && it.position is LudoPosition.Finished }

  fun yardCount(color: LudoColor): Int =
    tokens.count { it.owner == color && it.position is LudoPosition.Yard }

  fun activeOnBoardCount(color: LudoColor): Int =
    tokens.count {
      it.owner == color && (it.position is LudoPosition.Track || it.position is LudoPosition.HomeLane)
    }

  companion object {
    const val RULES_VERSION = 1
    const val TRACK_SIZE = 52
    const val MAX_TRACK_PROGRESS = 50
    const val HOME_LANE_LENGTH = 5 // indices 0..4, step 5 = Finished
    const val FINISH_PROGRESS = MAX_TRACK_PROGRESS + HOME_LANE_LENGTH + 1 // 56
  }
}
