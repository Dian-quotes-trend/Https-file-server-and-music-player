package com.example.lanfilebox.hub

import android.content.Context

enum class ChessBoardTheme(
  val id: String,
  val label: String,
  val lightSquareHex: Long,
  val darkSquareHex: Long,
  val lastLightHex: Long,
  val lastDarkHex: Long,
  val frameBorderHex: Long,
  val usesAppThemeColors: Boolean = false,
) {
  MIDNIGHT_SLATE(
    id = "slate",
    label = "Midnight Slate (Default)",
    lightSquareHex = 0xFF3B4B63,
    darkSquareHex = 0xFF1E293B,
    lastLightHex = 0xFF5B633C,
    lastDarkHex = 0xFF464E2B,
    frameBorderHex = 0xFF2B3B50,
    usesAppThemeColors = true,
  ),
  CLASSIC_WOOD(
    id = "wood",
    label = "Classic Wood",
    lightSquareHex = 0xFFF0D9B5,
    darkSquareHex = 0xFFB58863,
    lastLightHex = 0xFFCDD26A,
    lastDarkHex = 0xFFAAA23A,
    frameBorderHex = 0xFF6B4423,
  ),
  TOURNAMENT_GREEN(
    id = "green",
    label = "Tournament Green",
    lightSquareHex = 0xFFEEEED2,
    darkSquareHex = 0xFF769656,
    lastLightHex = 0xFFBACA44,
    lastDarkHex = 0xFF8AA836,
    frameBorderHex = 0xFF3E5629,
  ),
  WALNUT_BROWN(
    id = "walnut",
    label = "Walnut Brown",
    lightSquareHex = 0xFFE8D0AA,
    darkSquareHex = 0xFF8B5A2B,
    lastLightHex = 0xFFC7C85A,
    lastDarkHex = 0xFF968F2D,
    frameBorderHex = 0xFF472A12,
  ),
  OCEAN_BLUE(
    id = "ocean",
    label = "Ocean Blue",
    lightSquareHex = 0xFFDEE3E6,
    darkSquareHex = 0xFF8CA2AD,
    lastLightHex = 0xFFB6D0E2,
    lastDarkHex = 0xFF6B93AD,
    frameBorderHex = 0xFF355061,
  );

  companion object {
    fun fromId(raw: String?): ChessBoardTheme =
      entries.firstOrNull { it.id.equals(raw?.trim(), ignoreCase = true) } ?: MIDNIGHT_SLATE
  }
}

enum class ChessColorChoice(val id: String, val label: String) {
  WHITE("w", "White"),
  BLACK("b", "Black"),
  RANDOM("random", "Random");

  companion object {
    fun fromId(raw: String?): ChessColorChoice =
      entries.firstOrNull { it.id.equals(raw?.trim(), ignoreCase = true) } ?: WHITE
  }
}

enum class ChessTimeControl(
  val id: String,
  val label: String,
  val initialSeconds: Int,
  val incrementSeconds: Int,
) {
  UNTIMED("untimed", "Untimed", 0, 0),
  BULLET_1("1+0", "1+0", 60, 0),
  BLITZ_3("3+0", "3+0", 180, 0),
  BLITZ_3_2("3+2", "3+2", 180, 2),
  BLITZ_5("5+0", "5+0", 300, 0),
  BLITZ_5_3("5+3", "5+3", 300, 3),
  RAPID_10("10+0", "10+0", 600, 0),
  RAPID_10_5("10+5", "10+5", 600, 5),
  RAPID_15_10("15+10", "15+10", 900, 10);

  companion object {
    fun fromId(raw: String?): ChessTimeControl =
      entries.firstOrNull { it.id.equals(raw?.trim(), ignoreCase = true) } ?: UNTIMED
  }
}

data class ChessAppSettings(
  val difficulty: ChessDifficulty = ChessDifficulty.EASY,
  val aiElo: Int = 700,
  val colorChoice: ChessColorChoice = ChessColorChoice.WHITE,
  val boardTheme: ChessBoardTheme = ChessBoardTheme.MIDNIGHT_SLATE,
  val showCoordinates: Boolean = true,
  val showLegalMoves: Boolean = true,
  val highlightLastMove: Boolean = true,
  val highlightCheck: Boolean = true,
  val useOpeningBook: Boolean = true,
  val humanLikeStyle: Boolean = true,
  val thinkingPaceEnabled: Boolean = true,
  val autoQueen: Boolean = false,
  val moveHaptics: Boolean = true,
  val showOpeningAndEval: Boolean = true,
  val autoFlipBlack: Boolean = true,
  val timeControl: ChessTimeControl = ChessTimeControl.UNTIMED,
)

class ChessPreferences(context: Context) {
  private val prefs =
    context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

  fun load(): ChessAppSettings {
    val diff = ChessDifficulty.fromId(prefs.getString(KEY_DIFFICULTY, ChessDifficulty.EASY.id))
    val defaultElo = diff.approxElo.coerceIn(ChessStrengthProfile.MIN_ELO, ChessStrengthProfile.MAX_ELO)
    val elo =
      if (prefs.contains(KEY_AI_ELO)) {
        prefs.getInt(KEY_AI_ELO, defaultElo).coerceIn(ChessStrengthProfile.MIN_ELO, ChessStrengthProfile.MAX_ELO)
      } else {
        defaultElo
      }
    return ChessAppSettings(
      difficulty = ChessDifficulty.fromTargetElo(elo),
      aiElo = elo,
      colorChoice = ChessColorChoice.fromId(prefs.getString(KEY_COLOR_CHOICE, ChessColorChoice.WHITE.id)),
      boardTheme = ChessBoardTheme.fromId(prefs.getString(KEY_BOARD_THEME, ChessBoardTheme.MIDNIGHT_SLATE.id)),
      showCoordinates = prefs.getBoolean(KEY_SHOW_COORDS, true),
      showLegalMoves = prefs.getBoolean(KEY_SHOW_LEGAL, true),
      highlightLastMove = prefs.getBoolean(KEY_HIGHLIGHT_LAST, true),
      highlightCheck = prefs.getBoolean(KEY_HIGHLIGHT_CHECK, true),
      useOpeningBook = prefs.getBoolean(KEY_USE_BOOK, true),
      humanLikeStyle = prefs.getBoolean(KEY_HUMAN_STYLE, true),
      thinkingPaceEnabled = prefs.getBoolean(KEY_THINKING_PACE, true),
      autoQueen = prefs.getBoolean(KEY_AUTO_QUEEN, false),
      moveHaptics = prefs.getBoolean(KEY_MOVE_HAPTICS, true),
      showOpeningAndEval = prefs.getBoolean(KEY_SHOW_OPENING_EVAL, true),
      autoFlipBlack = prefs.getBoolean(KEY_AUTO_FLIP_BLACK, true),
      timeControl = ChessTimeControl.fromId(prefs.getString(KEY_TIME_CONTROL, ChessTimeControl.UNTIMED.id)),
    )
  }

  fun save(settings: ChessAppSettings) {
    val clampedElo = settings.aiElo.coerceIn(ChessStrengthProfile.MIN_ELO, ChessStrengthProfile.MAX_ELO)
    val syncedDiff = ChessDifficulty.fromTargetElo(clampedElo)
    prefs
      .edit()
      .putString(KEY_DIFFICULTY, syncedDiff.id)
      .putInt(KEY_AI_ELO, clampedElo)
      .putString(KEY_COLOR_CHOICE, settings.colorChoice.id)
      .putString(KEY_BOARD_THEME, settings.boardTheme.id)
      .putBoolean(KEY_SHOW_COORDS, settings.showCoordinates)
      .putBoolean(KEY_SHOW_LEGAL, settings.showLegalMoves)
      .putBoolean(KEY_HIGHLIGHT_LAST, settings.highlightLastMove)
      .putBoolean(KEY_HIGHLIGHT_CHECK, settings.highlightCheck)
      .putBoolean(KEY_USE_BOOK, settings.useOpeningBook)
      .putBoolean(KEY_HUMAN_STYLE, settings.humanLikeStyle)
      .putBoolean(KEY_THINKING_PACE, settings.thinkingPaceEnabled)
      .putBoolean(KEY_AUTO_QUEEN, settings.autoQueen)
      .putBoolean(KEY_MOVE_HAPTICS, settings.moveHaptics)
      .putBoolean(KEY_SHOW_OPENING_EVAL, settings.showOpeningAndEval)
      .putBoolean(KEY_AUTO_FLIP_BLACK, settings.autoFlipBlack)
      .putString(KEY_TIME_CONTROL, settings.timeControl.id)
      .apply()
  }

  fun getWins(): Int = prefs.getInt(KEY_WINS, 0)
  fun getLosses(): Int = prefs.getInt(KEY_LOSSES, 0)
  fun getDraws(): Int = prefs.getInt(KEY_DRAWS, 0)

  fun recordResult(result: String) {
    val clean = result.trim().lowercase()
    val edit = prefs.edit()
    when (clean) {
      "win", "w" -> edit.putInt(KEY_WINS, getWins() + 1)
      "loss", "l" -> edit.putInt(KEY_LOSSES, getLosses() + 1)
      "draw", "d" -> edit.putInt(KEY_DRAWS, getDraws() + 1)
    }
    edit.apply()
  }

  fun resetStats() {
    prefs.edit().putInt(KEY_WINS, 0).putInt(KEY_LOSSES, 0).putInt(KEY_DRAWS, 0).apply()
  }

  companion object {
    private const val PREFS_NAME = "lan_filebox_prefs"
    private const val KEY_DIFFICULTY = "chess_difficulty"
    private const val KEY_AI_ELO = "chess_ai_elo"
    private const val KEY_COLOR_CHOICE = "chess_color_choice"
    private const val KEY_BOARD_THEME = "chess_board_theme"
    private const val KEY_SHOW_COORDS = "chess_show_coords"
    private const val KEY_SHOW_LEGAL = "chess_show_legal"
    private const val KEY_HIGHLIGHT_LAST = "chess_highlight_last"
    private const val KEY_HIGHLIGHT_CHECK = "chess_highlight_check"
    private const val KEY_USE_BOOK = "chess_use_book"
    private const val KEY_HUMAN_STYLE = "chess_human_style"
    private const val KEY_THINKING_PACE = "chess_thinking_pace"
    private const val KEY_AUTO_QUEEN = "chess_auto_queen"
    private const val KEY_MOVE_HAPTICS = "chess_move_haptics"
    private const val KEY_SHOW_OPENING_EVAL = "chess_show_opening_eval"
    private const val KEY_AUTO_FLIP_BLACK = "chess_auto_flip_black"
    private const val KEY_TIME_CONTROL = "chess_time_control"
    private const val KEY_WINS = "chess_stat_wins"
    private const val KEY_LOSSES = "chess_stat_losses"
    private const val KEY_DRAWS = "chess_stat_draws"
  }
}
