package com.example.lanfilebox.hub

import java.util.Random
import kotlin.math.abs

enum class ChessColor {
  WHITE,
  BLACK;

  fun opposite(): ChessColor = if (this == WHITE) BLACK else WHITE

  fun fenChar(): Char = if (this == WHITE) 'w' else 'b'
}

enum class ChessPieceType(
  val materialValue: Int,
  val sanLetter: String,
  val fenUpperChar: Char,
) {
  PAWN(100, "", 'P'),
  KNIGHT(320, "N", 'N'),
  BISHOP(330, "B", 'B'),
  ROOK(500, "R", 'R'),
  QUEEN(900, "Q", 'Q'),
  KING(20_000, "K", 'K');

  fun fenChar(color: ChessColor): Char =
    if (color == ChessColor.WHITE) fenUpperChar else fenUpperChar.lowercaseChar()
}

data class ChessPiece(
  val type: ChessPieceType,
  val color: ChessColor,
) {
  val symbol: String
    get() =
      when (color) {
        ChessColor.WHITE ->
          when (type) {
            ChessPieceType.KING -> "\u2654"
            ChessPieceType.QUEEN -> "\u2655"
            ChessPieceType.ROOK -> "\u2656"
            ChessPieceType.BISHOP -> "\u2657"
            ChessPieceType.KNIGHT -> "\u2658"
            ChessPieceType.PAWN -> "\u2659"
          }
        ChessColor.BLACK ->
          when (type) {
            ChessPieceType.KING -> "\u265A"
            ChessPieceType.QUEEN -> "\u265B"
            ChessPieceType.ROOK -> "\u265C"
            ChessPieceType.BISHOP -> "\u265D"
            ChessPieceType.KNIGHT -> "\u265E"
            ChessPieceType.PAWN -> "\u265F"
          }
      }
}

data class ChessSquare(val row: Int, val col: Int) {
  fun inBounds(): Boolean = row in 0..7 && col in 0..7

  fun toAlgebraic(): String = "${('a'.code + col).toChar()}${'8' - row}"
}

data class ChessMove(
  val from: ChessSquare,
  val to: ChessSquare,
  val promotion: ChessPieceType? = null,
  val isCastleKingSide: Boolean = false,
  val isCastleQueenSide: Boolean = false,
  val isEnPassant: Boolean = false,
) {
  fun toUci(): String {
    val promo =
      when (promotion) {
        ChessPieceType.QUEEN -> "q"
        ChessPieceType.ROOK -> "r"
        ChessPieceType.BISHOP -> "b"
        ChessPieceType.KNIGHT -> "n"
        else -> ""
      }
    return "${from.toAlgebraic()}${to.toAlgebraic()}$promo"
  }
}

enum class ChessGameStatus {
  PLAYING,
  CHECK,
  CHECKMATE,
  STALEMATE,
  DRAW,
}

enum class ChessGameMode {
  PASS_AND_PLAY,
  VS_AI,
}

enum class ChessDifficulty(
  val id: String,
  val label: String,
  val approxElo: Int,
) {
  BEGINNER("beginner", "Beginner", 400),
  EASY("easy", "Easy", 700),
  MEDIUM("medium", "Medium", 1200),
  HARD("hard", "Hard", 1700),
  GRANDMASTER("grandmaster", "Grandmaster", 2300);

  companion object {
    fun fromId(raw: String?): ChessDifficulty =
      when (raw?.trim()?.lowercase()) {
        "beginner", "beg", "300", "400", "500" -> BEGINNER
        "easy", "simple", "casual" -> EASY
        "medium", "med" -> MEDIUM
        "hard", "club", "strong" -> HARD
        "master", "expert", "gm", "grandmaster" -> GRANDMASTER
        else -> EASY
      }

    fun fromTargetElo(targetElo: Int): ChessDifficulty {
      val clamped = targetElo.coerceIn(ChessStrengthProfile.MIN_ELO, ChessStrengthProfile.MAX_ELO)
      return when {
        clamped <= 550 -> BEGINNER
        clamped <= 950 -> EASY
        clamped <= 1450 -> MEDIUM
        clamped <= 1950 -> HARD
        else -> GRANDMASTER
      }
    }
  }
}

/**
 * Search budget and human-like selection profile derived continuously from an exact numeric
 * target Elo (300..2400). Values are unverified target estimates until match calibration completes.
 */
data class ChessStrengthProfile(
  val targetElo: Int,
  val band: ChessDifficulty,
  val maxDepth: Int,
  val timeBudgetMs: Long,
  val nodeBudget: Int,
  val useQuiescence: Boolean,
  val bookMaxPlies: Int,
  val candidateWindowCp: Int,
  val temperatureCp: Double,
  val maxPoolSize: Int,
  val evalNoiseCp: Int,
  val blunderProbability: Double,
  val maxInaccuracyCp: Int,
) {
  companion object {
    const val MIN_ELO = 300
    const val MAX_ELO = 2400

    fun fromTargetElo(rawTargetElo: Int): ChessStrengthProfile {
      val elo = rawTargetElo.coerceIn(MIN_ELO, MAX_ELO)
      val t = (elo - MIN_ELO).toDouble() / (MAX_ELO - MIN_ELO).toDouble()
      val band = ChessDifficulty.fromTargetElo(elo)
      val maxDepth =
        when {
          elo < 550 -> 1
          elo < 950 -> 2
          elo < 1350 -> 3
          elo < 1700 -> 4
          elo < 2050 -> 5
          else -> 6
        }
      val timeBudgetMs = (140.0 + t * t * 2260.0).toLong().coerceIn(140L, 2400L)
      val nodeBudget = (3_500.0 + Math.pow(t, 2.3) * 346_500.0).toInt().coerceIn(3_500, 350_000)
      val useQuiescence = elo >= 800
      val bookMaxPlies = (2 + (t * 12.0).toInt()).coerceIn(2, 14)
      val candidateWindowCp =
        when {
          elo <= 550 -> (340 - ((elo - 300) * 80) / 250).coerceIn(240, 340)
          elo <= 950 -> (240 - ((elo - 550) * 140) / 400).coerceIn(100, 240)
          elo <= 1450 -> (100 - ((elo - 950) * 68) / 500).coerceIn(32, 100)
          elo <= 1950 -> (32 - ((elo - 1450) * 18) / 500).coerceIn(14, 32)
          else -> (14 - ((elo - 1950) * 8) / 450).coerceIn(6, 14)
        }
      val temperatureCp =
        when {
          elo <= 550 -> 115.0 - ((elo - 300) / 250.0) * 35.0
          elo <= 950 -> 80.0 - ((elo - 550) / 400.0) * 42.0
          elo <= 1450 -> 38.0 - ((elo - 950) / 500.0) * 22.0
          elo <= 1950 -> 16.0 - ((elo - 1450) / 500.0) * 9.0
          else -> 7.0 - ((elo - 1950) / 450.0) * 3.5
        }.coerceAtLeast(3.0)
      val maxPoolSize =
        when {
          elo <= 550 -> 8
          elo <= 950 -> 6
          elo <= 1450 -> 4
          elo <= 1950 -> 3
          else -> 2
        }
      val evalNoiseCp =
        if (elo >= 1800) 0
        else (((1800 - elo).toDouble() / 1500.0) * 60.0).toInt().coerceIn(0, 60)
      val blunderProbability =
        when {
          elo <= 550 -> 0.24 - ((elo - 300) / 250.0) * 0.08
          elo <= 950 -> 0.16 - ((elo - 550) / 400.0) * 0.10
          elo <= 1450 -> 0.06 - ((elo - 950) / 500.0) * 0.045
          else -> 0.0
        }.coerceIn(0.0, 0.24)
      val maxInaccuracyCp =
        when {
          elo <= 550 -> 320
          elo <= 950 -> 210
          elo <= 1450 -> 110
          else -> 0
        }
      return ChessStrengthProfile(
        targetElo = elo,
        band = band,
        maxDepth = maxDepth,
        timeBudgetMs = timeBudgetMs,
        nodeBudget = nodeBudget,
        useQuiescence = useQuiescence,
        bookMaxPlies = bookMaxPlies,
        candidateWindowCp = candidateWindowCp,
        temperatureCp = temperatureCp,
        maxPoolSize = maxPoolSize,
        evalNoiseCp = evalNoiseCp,
        blunderProbability = blunderProbability,
        maxInaccuracyCp = maxInaccuracyCp,
      )
    }
  }
}

data class ChessSearchDiagnostics(
  val targetElo: Int,
  val depthReached: Int,
  val nodesSearched: Int,
  val elapsedMs: Long,
  val cutoffReason: String,
)

enum class ChessPositionComplexity(
  val minDelayMs: Long,
  val maxDelayMs: Long,
) {
  FORCED_OR_ONLY_MOVE(500L, 1000L),
  OPENING_BOOK(800L, 1400L),
  ORDINARY(1000L, 2000L),
  COMPLEX(1500L, 3000L),
}

/**
 * Shared human-like thinking-time policy for native and browser/API chess.
 * Search elapsed time is always subtracted from the target duration.
 */
object ChessThinkingPacer {
  fun classifyComplexity(
    state: ChessState,
    result: ChessSearchResult?,
    legalMoveCount: Int = ChessEngine.legalMoves(state).size,
  ): ChessPositionComplexity {
    if (legalMoveCount <= 1) return ChessPositionComplexity.FORCED_OR_ONLY_MOVE
    if (result?.isBook == true) return ChessPositionComplexity.OPENING_BOOK
    val lastMove = state.lastMove
    val isRecapture =
      lastMove != null &&
        result != null &&
        result.move.to == lastMove.to &&
        (state.pieceAt(lastMove.to) != null)
    if (isRecapture && state.status != ChessGameStatus.CHECK && legalMoveCount <= 12) {
      return ChessPositionComplexity.FORCED_OR_ONLY_MOVE
    }
    val nodes = result?.diagnostics?.nodesSearched ?: 0
    val inCheck = state.status == ChessGameStatus.CHECK
    val sharpEval = result != null && abs(result.scoreCp) in 120..800
    val deepOrBusy = nodes >= 25_000 || (result?.depthReached ?: 0) >= 5
    return if (inCheck || sharpEval || (deepOrBusy && legalMoveCount >= 18)) {
      ChessPositionComplexity.COMPLEX
    } else {
      ChessPositionComplexity.ORDINARY
    }
  }

  fun sampleTargetDurationMs(
    complexity: ChessPositionComplexity,
    random: Random = Random(),
  ): Long {
    val span = (complexity.maxDelayMs - complexity.minDelayMs).toInt()
    return if (span <= 0) complexity.minDelayMs
    else complexity.minDelayMs + random.nextInt(span + 1).toLong()
  }

  fun remainingDelayMs(targetDurationMs: Long, elapsedSearchMs: Long): Long =
    (targetDurationMs - elapsedSearchMs.coerceAtLeast(0L)).coerceAtLeast(0L)
}

data class ChessSearchResult(
  val move: ChessMove,
  val san: String,
  val scoreCp: Int,
  val depthReached: Int,
  val isBook: Boolean,
  val reason: String,
  val diagnostics: ChessSearchDiagnostics? = null,
)

data class ChessState(
  val board: List<List<ChessPiece?>>,
  val turn: ChessColor = ChessColor.WHITE,
  val whiteCastleKing: Boolean = true,
  val whiteCastleQueen: Boolean = true,
  val blackCastleKing: Boolean = true,
  val blackCastleQueen: Boolean = true,
  val enPassantTarget: ChessSquare? = null,
  val lastMove: ChessMove? = null,
  val capturedByWhite: List<ChessPiece> = emptyList(),
  val capturedByBlack: List<ChessPiece> = emptyList(),
  val status: ChessGameStatus = ChessGameStatus.PLAYING,
  val winner: ChessColor? = null,
  val halfmoveClock: Int = 0,
  val fullmoveNumber: Int = 1,
  val positionCounts: Map<String, Int> = emptyMap(),
  val moveHistorySan: List<String> = emptyList(),
  val uciHistory: List<String> = emptyList(),
  val drawReason: String? = null,
  val openingName: String = "Starting Position",
) {
  fun pieceAt(sq: ChessSquare): ChessPiece? =
    if (sq.inBounds()) board[sq.row][sq.col] else null

  fun pieceAt(row: Int, col: Int): ChessPiece? =
    if (row in 0..7 && col in 0..7) board[row][col] else null
}

/**
 * Pure-Kotlin authoritative chess engine supporting full FIDE rules (castling, en passant,
 * promotion, 50-move rule, threefold repetition, insufficient material), FEN/SAN,
 * tapered middlegame/endgame evaluation, tactical pattern awareness, and an iterative-deepening
 * Negamax + Alpha-Beta + Quiescence + Transposition Table search with difficulty levels.
 */
object ChessEngine {

  private const val MATE_SCORE = 100_000
  private const val TT_SIZE = 1 shl 16
  private const val TT_MASK = TT_SIZE - 1
  private const val TT_EXACT: Byte = 0
  private const val TT_LOWER: Byte = 1
  private const val TT_UPPER: Byte = 2
  private const val MAX_PLY = 64

  fun initialState(): ChessState {
    val backRank =
      listOf(
        ChessPieceType.ROOK,
        ChessPieceType.KNIGHT,
        ChessPieceType.BISHOP,
        ChessPieceType.QUEEN,
        ChessPieceType.KING,
        ChessPieceType.BISHOP,
        ChessPieceType.KNIGHT,
        ChessPieceType.ROOK,
      )
    val board =
      List(8) { row ->
        when (row) {
          0 -> backRank.map { ChessPiece(it, ChessColor.BLACK) }
          1 -> List(8) { ChessPiece(ChessPieceType.PAWN, ChessColor.BLACK) }
          6 -> List(8) { ChessPiece(ChessPieceType.PAWN, ChessColor.WHITE) }
          7 -> backRank.map { ChessPiece(it, ChessColor.WHITE) }
          else -> List(8) { null }
        }
      }
    val base = ChessState(board = board)
    val key = toPositionKey(base)
    return base.copy(positionCounts = mapOf(key to 1), openingName = "Starting Position")
  }

  fun squareToAlgebraic(sq: ChessSquare): String = sq.toAlgebraic()

  fun algebraicToSquare(alg: String?): ChessSquare? {
    val s = alg?.trim()?.lowercase().orEmpty()
    if (s.length != 2) return null
    val col = s[0] - 'a'
    val rank = s[1] - '0'
    val row = 8 - rank
    if (col !in 0..7 || row !in 0..7) return null
    return ChessSquare(row, col)
  }

  fun parsePromotion(raw: String?): ChessPieceType? =
    when (raw?.trim()?.lowercase()) {
      "q", "queen" -> ChessPieceType.QUEEN
      "r", "rook" -> ChessPieceType.ROOK
      "b", "bishop" -> ChessPieceType.BISHOP
      "n", "knight" -> ChessPieceType.KNIGHT
      else -> null
    }

  fun findLegalMoveBySquares(
    state: ChessState,
    fromAlg: String?,
    toAlg: String?,
    promotionRaw: String? = null,
  ): ChessMove? {
    val from = algebraicToSquare(fromAlg) ?: return null
    val to = algebraicToSquare(toAlg) ?: return null
    val requestedPromo = parsePromotion(promotionRaw)
    val candidates = legalMovesForSquare(state, from).filter { it.to == to }
    if (candidates.isEmpty()) return null
    return if (requestedPromo != null) {
      candidates.firstOrNull { it.promotion == requestedPromo }
    } else {
      // If promotion is not explicitly passed, keep matching non-promo move or default to Queen
      candidates.firstOrNull { it.promotion == null }
        ?: candidates.firstOrNull { it.promotion == ChessPieceType.QUEEN }
        ?: candidates.first()
    }
  }

  fun findLegalMoveByUci(state: ChessState, uci: String?): ChessMove? {
    val clean = uci?.trim()?.lowercase().orEmpty()
    if (clean.length < 4) return null
    val fromAlg = clean.substring(0, 2)
    val toAlg = clean.substring(2, 4)
    val promo = if (clean.length >= 5) clean.substring(4, 5) else null
    return findLegalMoveBySquares(state, fromAlg, toAlg, promo)
  }

  fun legalMovesForSquare(state: ChessState, from: ChessSquare): List<ChessMove> {
    if (isTerminalStatus(state.status)) return emptyList()
    val piece = state.pieceAt(from) ?: return emptyList()
    if (piece.color != state.turn) return emptyList()
    return legalMoves(state).filter { it.from == from }
  }

  fun legalMoves(state: ChessState): List<ChessMove> {
    if (isTerminalStatus(state.status)) return emptyList()
    val color = state.turn
    val candidates = ArrayList<ChessMove>(36)
    for (r in 0..7) {
      for (c in 0..7) {
        val piece = state.board[r][c] ?: continue
        if (piece.color != color) continue
        generatePseudoMoves(state, ChessSquare(r, c), piece, candidates)
      }
    }
    return candidates.filter { move ->
      val next = applyMoveUnchecked(state, move, trackRepetitions = false)
      !isKingInCheck(next.board, color)
    }
  }

  fun applyMove(state: ChessState, move: ChessMove): ChessState {
    val sanBase = computeSanWithoutCheckSuffix(state, move)
    val nextRaw = applyMoveUnchecked(state, move)
    val evaluated = withEvaluatedStatus(nextRaw)
    val sanSuffix =
      when (evaluated.status) {
        ChessGameStatus.CHECKMATE -> "#"
        ChessGameStatus.CHECK -> "+"
        else -> ""
      }
    val finalSan = if (sanBase.isNotEmpty()) "$sanBase$sanSuffix" else move.toUci()
    return evaluated.copy(
      moveHistorySan = state.moveHistorySan + finalSan,
      uciHistory = state.uciHistory + move.toUci(),
    )
  }

  fun toSan(before: ChessState, move: ChessMove, after: ChessState): String {
    val sanBase = computeSanWithoutCheckSuffix(before, move)
    val suffix =
      when (after.status) {
        ChessGameStatus.CHECKMATE -> "#"
        ChessGameStatus.CHECK -> "+"
        else -> ""
      }
    return "$sanBase$suffix"
  }

  private fun computeSanWithoutCheckSuffix(state: ChessState, move: ChessMove): String {
    if (move.isCastleKingSide) return "O-O"
    if (move.isCastleQueenSide) return "O-O-O"
    val piece = state.pieceAt(move.from) ?: return move.toUci()
    val isCapture = move.isEnPassant || state.pieceAt(move.to) != null
    val destAlg = move.to.toAlgebraic()

    if (piece.type == ChessPieceType.PAWN) {
      val prefix =
        if (isCapture) "${('a'.code + move.from.col).toChar()}x" else ""
      val promo =
        if (move.promotion != null) "=${move.promotion.sanLetter}" else ""
      return "$prefix$destAlg$promo"
    }

    // Disambiguation among legal moves of the same piece type & color to the same destination
    val peers =
      legalMoves(state).filter { other ->
        other.from != move.from &&
          other.to == move.to &&
          state.pieceAt(other.from)?.let { it.color == piece.color && it.type == piece.type } == true
      }
    val disambig =
      if (peers.isEmpty()) {
        ""
      } else {
        val sameFile = peers.any { it.from.col == move.from.col }
        val sameRank = peers.any { it.from.row == move.from.row }
        val fileChar = ('a'.code + move.from.col).toChar().toString()
        val rankChar = ('8' - move.from.row).toString()
        when {
          !sameFile -> fileChar
          !sameRank -> rankChar
          else -> "$fileChar$rankChar"
        }
      }
    val capStr = if (isCapture) "x" else ""
    return "${piece.type.sanLetter}$disambig$capStr$destAlg"
  }

  fun isPromotionMove(state: ChessState, from: ChessSquare, to: ChessSquare): Boolean {
    val piece = state.pieceAt(from) ?: return false
    if (piece.type != ChessPieceType.PAWN) return false
    return (piece.color == ChessColor.WHITE && to.row == 0) ||
      (piece.color == ChessColor.BLACK && to.row == 7)
  }

  fun findKing(board: List<List<ChessPiece?>>, color: ChessColor): ChessSquare? {
    for (r in 0..7) {
      for (c in 0..7) {
        val p = board[r][c]
        if (p != null && p.type == ChessPieceType.KING && p.color == color) {
          return ChessSquare(r, c)
        }
      }
    }
    return null
  }

  fun isKingInCheck(board: List<List<ChessPiece?>>, color: ChessColor): Boolean {
    val kingSq = findKing(board, color) ?: return false
    return isSquareAttacked(board, kingSq, byColor = color.opposite())
  }

  fun isSquareAttacked(
    board: List<List<ChessPiece?>>,
    target: ChessSquare,
    byColor: ChessColor,
  ): Boolean {
    val pawnSourceRow = if (byColor == ChessColor.WHITE) target.row + 1 else target.row - 1
    if (pawnSourceRow in 0..7) {
      for (dc in intArrayOf(-1, 1)) {
        val sc = target.col + dc
        if (sc in 0..7) {
          val p = board[pawnSourceRow][sc]
          if (p != null && p.color == byColor && p.type == ChessPieceType.PAWN) return true
        }
      }
    }

    for ((dr, dc) in KNIGHT_OFFSETS) {
      val r = target.row + dr
      val c = target.col + dc
      if (r in 0..7 && c in 0..7) {
        val p = board[r][c]
        if (p != null && p.color == byColor && p.type == ChessPieceType.KNIGHT) return true
      }
    }

    for (dr in -1..1) {
      for (dc in -1..1) {
        if (dr == 0 && dc == 0) continue
        val r = target.row + dr
        val c = target.col + dc
        if (r in 0..7 && c in 0..7) {
          val p = board[r][c]
          if (p != null && p.color == byColor && p.type == ChessPieceType.KING) return true
        }
      }
    }

    for ((dr, dc) in ORTHO_DIRS) {
      var r = target.row + dr
      var c = target.col + dc
      while (r in 0..7 && c in 0..7) {
        val p = board[r][c]
        if (p != null) {
          if (p.color == byColor && (p.type == ChessPieceType.ROOK || p.type == ChessPieceType.QUEEN)) {
            return true
          }
          break
        }
        r += dr
        c += dc
      }
    }

    for ((dr, dc) in DIAG_DIRS) {
      var r = target.row + dr
      var c = target.col + dc
      while (r in 0..7 && c in 0..7) {
        val p = board[r][c]
        if (p != null) {
          if (p.color == byColor && (p.type == ChessPieceType.BISHOP || p.type == ChessPieceType.QUEEN)) {
            return true
          }
          break
        }
        r += dr
        c += dc
      }
    }

    return false
  }

  fun isInsufficientMaterial(board: List<List<ChessPiece?>>): Boolean {
    var whiteBishopsSameLight = 0
    var whiteBishopsSameDark = 0
    var blackBishopsSameLight = 0
    var blackBishopsSameDark = 0
    var whiteKnights = 0
    var blackKnights = 0

    for (r in 0..7) {
      for (c in 0..7) {
        val p = board[r][c] ?: continue
        when (p.type) {
          ChessPieceType.PAWN, ChessPieceType.ROOK, ChessPieceType.QUEEN -> return false
          ChessPieceType.KNIGHT ->
            if (p.color == ChessColor.WHITE) whiteKnights++ else blackKnights++
          ChessPieceType.BISHOP -> {
            val isLight = (r + c) % 2 == 0
            if (p.color == ChessColor.WHITE) {
              if (isLight) whiteBishopsSameLight++ else whiteBishopsSameDark++
            } else {
              if (isLight) blackBishopsSameLight++ else blackBishopsSameDark++
            }
          }
          ChessPieceType.KING -> Unit
        }
      }
    }

    val whiteBishops = whiteBishopsSameLight + whiteBishopsSameDark
    val blackBishops = blackBishopsSameLight + blackBishopsSameDark
    val whiteMinors = whiteKnights + whiteBishops
    val blackMinors = blackKnights + blackBishops

    // K vs K, K+N vs K, K+B vs K
    if (whiteMinors == 0 && blackMinors == 0) return true
    if ((whiteMinors == 1 && blackMinors == 0) || (blackMinors == 1 && whiteMinors == 0)) return true

    // K+B vs K+B with bishops on same color squares
    if (
      whiteKnights == 0 &&
        blackKnights == 0 &&
        whiteBishops == 1 &&
        blackBishops == 1 &&
        ((whiteBishopsSameLight == 1 && blackBishopsSameLight == 1) ||
          (whiteBishopsSameDark == 1 && blackBishopsSameDark == 1))
    ) {
      return true
    }
    return false
  }

  /**
   * Returns true if the given side has enough material on the board to theoretically deliver
   * checkmate (pawn, rook, queen, 2+ bishops on opposite colors, bishop+knight, or 2+ knights
   * against non-lone king; conservative FIDE-friendly check used for clock timeouts).
   */
  fun hasSufficientMatingMaterial(board: List<List<ChessPiece?>>, color: ChessColor): Boolean {
    var bishops = 0
    var knights = 0
    var lightBishop = false
    var darkBishop = false
    for (r in 0..7) {
      for (c in 0..7) {
        val p = board[r][c] ?: continue
        if (p.color != color) continue
        when (p.type) {
          ChessPieceType.PAWN, ChessPieceType.ROOK, ChessPieceType.QUEEN -> return true
          ChessPieceType.BISHOP -> {
            bishops++
            if ((r + c) % 2 == 0) lightBishop = true else darkBishop = true
          }
          ChessPieceType.KNIGHT -> knights++
          ChessPieceType.KING -> Unit
        }
      }
    }
    if (bishops >= 1 && knights >= 1) return true
    if (lightBishop && darkBishop) return true
    if (knights >= 2) return true
    return false
  }

  fun toPositionKey(state: ChessState): String {
    val sb = StringBuilder(64)
    for (r in 0..7) {
      var emptyRun = 0
      for (c in 0..7) {
        val p = state.board[r][c]
        if (p == null) {
          emptyRun++
        } else {
          if (emptyRun > 0) {
            sb.append(emptyRun)
            emptyRun = 0
          }
          sb.append(p.type.fenChar(p.color))
        }
      }
      if (emptyRun > 0) sb.append(emptyRun)
      if (r < 7) sb.append('/')
    }
    sb.append(' ').append(state.turn.fenChar()).append(' ')
    val castling = StringBuilder(4)
    if (state.whiteCastleKing) castling.append('K')
    if (state.whiteCastleQueen) castling.append('Q')
    if (state.blackCastleKing) castling.append('k')
    if (state.blackCastleQueen) castling.append('q')
    if (castling.isEmpty()) castling.append('-')
    sb.append(castling).append(' ')
    sb.append(state.enPassantTarget?.toAlgebraic() ?: "-")
    return sb.toString()
  }

  fun toFen(state: ChessState): String =
    "${toPositionKey(state)} ${state.halfmoveClock} ${state.fullmoveNumber}"

  fun fromFen(fen: String): ChessState {
    val parts = fen.trim().split(Regex("\\s+"))
    require(parts.size >= 4) { "Invalid FEN string: $fen" }
    val rows = parts[0].split('/')
    require(rows.size == 8) { "Invalid FEN board rows: $fen" }

    val grid = MutableList(8) { MutableList<ChessPiece?>(8) { null } }
    for (r in 0..7) {
      var c = 0
      for (ch in rows[r]) {
        if (ch in '1'..'8') {
          c += ch - '0'
        } else {
          require(c in 0..7) { "FEN column overflow at row $r" }
          val color = if (ch.isUpperCase()) ChessColor.WHITE else ChessColor.BLACK
          val type =
            when (ch.uppercaseChar()) {
              'P' -> ChessPieceType.PAWN
              'N' -> ChessPieceType.KNIGHT
              'B' -> ChessPieceType.BISHOP
              'R' -> ChessPieceType.ROOK
              'Q' -> ChessPieceType.QUEEN
              'K' -> ChessPieceType.KING
              else -> throw IllegalArgumentException("Unknown FEN piece '$ch'")
            }
          grid[r][c] = ChessPiece(type, color)
          c++
        }
      }
      require(c == 8) { "Invalid FEN row length at row $r" }
    }

    val whiteKings = grid.sumOf { row -> row.count { it?.type == ChessPieceType.KING && it.color == ChessColor.WHITE } }
    val blackKings = grid.sumOf { row -> row.count { it?.type == ChessPieceType.KING && it.color == ChessColor.BLACK } }
    require(whiteKings == 1 && blackKings == 1) { "Invalid FEN: must contain exactly one king per side" }

    val turn = if (parts[1].lowercase() == "b") ChessColor.BLACK else ChessColor.WHITE
    val castling = parts[2]
    val ep = if (parts[3] == "-") null else algebraicToSquare(parts[3])
    val halfmove = parts.getOrNull(4)?.toIntOrNull()?.coerceAtLeast(0) ?: 0
    val fullmove = parts.getOrNull(5)?.toIntOrNull()?.coerceAtLeast(1) ?: 1

    val raw =
      ChessState(
        board = grid.map { it.toList() },
        turn = turn,
        whiteCastleKing = 'K' in castling,
        whiteCastleQueen = 'Q' in castling,
        blackCastleKing = 'k' in castling,
        blackCastleQueen = 'q' in castling,
        enPassantTarget = ep,
        halfmoveClock = halfmove,
        fullmoveNumber = fullmove,
      )
    val key = toPositionKey(raw)
    return withEvaluatedStatus(raw.copy(positionCounts = mapOf(key to 1)))
  }

  fun materialBalanceCp(state: ChessState): Int {
    var whiteMat = 0
    var blackMat = 0
    for (r in 0..7) {
      for (c in 0..7) {
        val p = state.board[r][c] ?: continue
        if (p.type == ChessPieceType.KING) continue
        if (p.color == ChessColor.WHITE) whiteMat += p.type.materialValue
        else blackMat += p.type.materialValue
      }
    }
    return whiteMat - blackMat
  }

  /**
   * Backward-compatible deterministic search helper (kept for ServerHubChessScreen & existing tests).
   */
  fun pickBestMove(state: ChessState, depth: Int = 2): ChessMove? {
    val legal = legalMoves(state)
    if (legal.isEmpty()) return null
    val clampedDepth = depth.coerceIn(1, 5)
    val fb = FastBoard.fromState(state)
    val searcher = AlphaBetaSearcher(deadlineNs = System.nanoTime() + 1_200_000_000L, useQuiescence = true)
    val rootResult = searcher.searchToDepth(fb, clampedDepth) ?: return legal.first()
    return decodeFastMove(legal, rootResult.moveInt) ?: legal.first()
  }

  /**
   * Difficulty-aware time-bounded engine search delegating to the exact numeric Elo profile.
   */
  fun searchBestMove(
    state: ChessState,
    difficulty: ChessDifficulty = ChessDifficulty.MEDIUM,
    allowBook: Boolean = true,
    humanStyle: Boolean = true,
    random: Random = Random(),
    isCancelled: () -> Boolean = { false },
  ): ChessSearchResult? =
    searchBestMove(
      state = state,
      targetElo = difficulty.approxElo,
      allowBook = allowBook,
      humanStyle = humanStyle,
      random = random,
      isCancelled = isCancelled,
    )

  /**
   * Continuous target-Elo engine search with Opening Book integration, bounded candidate
   * sampling, calibrated blunder/inaccuracy budget, node/time cutoffs, and cancellation.
   */
  fun searchBestMove(
    state: ChessState,
    targetElo: Int,
    allowBook: Boolean = true,
    humanStyle: Boolean = true,
    random: Random = Random(),
    isCancelled: () -> Boolean = { false },
  ): ChessSearchResult? {
    val startNs = System.nanoTime()
    val profile = ChessStrengthProfile.fromTargetElo(targetElo)
    val legal = legalMoves(state)
    if (legal.isEmpty() || isCancelled()) return null

    if (legal.size == 1) {
      val onlyMove = legal.first()
      val after = applyMove(state, onlyMove)
      val san = after.moveHistorySan.lastOrNull() ?: onlyMove.toUci()
      val elapsedMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(0L)
      return ChessSearchResult(
        move = onlyMove,
        san = san,
        scoreCp = 0,
        depthReached = 0,
        isBook = false,
        reason = "Only legal move",
        diagnostics = ChessSearchDiagnostics(profile.targetElo, 0, 1, elapsedMs, "only_move"),
      )
    }

    if (allowBook && state.uciHistory.size < profile.bookMaxPlies) {
      val bookPick =
        if (humanStyle) {
          OpeningBook.pickBookMove(state, random)
        } else {
          OpeningBook.pickTopBookMove(state)
        }
      if (bookPick != null) {
        val after = applyMove(state, bookPick.move)
        val san = after.moveHistorySan.lastOrNull() ?: bookPick.move.toUci()
        val elapsedMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(0L)
        return ChessSearchResult(
          move = bookPick.move,
          san = san,
          scoreCp = 0,
          depthReached = 0,
          isBook = true,
          reason = "Opening book: ${bookPick.openingName}",
          diagnostics = ChessSearchDiagnostics(profile.targetElo, 0, 0, elapsedMs, "book"),
        )
      }
    }

    val fb = FastBoard.fromState(state)
    val deadlineNs = startNs + profile.timeBudgetMs * 1_000_000L
    val noiseSeed = if (profile.evalNoiseCp > 0) random.nextLong() else 0L
    val searcher =
      AlphaBetaSearcher(
        deadlineNs = deadlineNs,
        useQuiescence = profile.useQuiescence,
        nodeBudget = profile.nodeBudget,
        evalNoiseCp = if (humanStyle) profile.evalNoiseCp else 0,
        evalNoiseRandom = if (humanStyle && profile.evalNoiseCp > 0) Random(noiseSeed) else null,
        isCancelled = isCancelled,
      )

    val rootWindow =
      if (humanStyle) {
        maxOf(profile.candidateWindowCp, profile.maxInaccuracyCp)
      } else {
        0
      }

    val res =
      if (profile.maxDepth <= 2) {
        val scored = searcher.scoreRootMoves(fb, depth = profile.maxDepth)
        if (scored.isEmpty()) null
        else RootMoveScore(scored.first().first, scored.first().second, profile.maxDepth, scored)
      } else {
        searcher.iterativeDeepening(fb, maxDepth = profile.maxDepth, candidateWindowCp = rootWindow)
      }

    if (isCancelled()) return null

    val picked =
      if (res != null && humanStyle && res.candidates.size > 1) {
        pickHumanCandidate(
          candidates = res.candidates,
          maxWindowCp = profile.candidateWindowCp,
          temperatureCp = profile.temperatureCp,
          maxPoolSize = profile.maxPoolSize,
          blunderProbability = profile.blunderProbability,
          maxInaccuracyCp = profile.maxInaccuracyCp,
          random = random,
        )
      } else {
        res?.let { it.moveInt to it.score }
      }

    val bestMove = picked?.let { decodeFastMove(legal, it.first) } ?: legal.first()
    val scoreCp = picked?.second ?: 0
    val depthReached = res?.depth ?: 1
    val after = applyMove(state, bestMove)
    val san = after.moveHistorySan.lastOrNull() ?: bestMove.toUci()
    val reason = describeMoveReason(state, bestMove, after, scoreCp)
    val elapsedMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(0L)
    val cutoff =
      when {
        isCancelled() -> "cancelled"
        abs(scoreCp) >= MATE_SCORE - 50 -> "mate"
        else -> searcher.cutoffReason
      }
    return ChessSearchResult(
      move = bestMove,
      san = san,
      scoreCp = scoreCp,
      depthReached = depthReached,
      isBook = false,
      reason = reason,
      diagnostics =
        ChessSearchDiagnostics(
          targetElo = profile.targetElo,
          depthReached = depthReached,
          nodesSearched = searcher.nodesSearched(),
          elapsedMs = elapsedMs,
          cutoffReason = cutoff,
        ),
    )
  }

  internal fun quiescenceScoreForTest(
    state: ChessState,
    alpha: Int = -MATE_SCORE * 2,
    beta: Int = MATE_SCORE * 2,
  ): Int {
    val fb = FastBoard.fromState(state)
    val searcher = AlphaBetaSearcher(deadlineNs = System.nanoTime() + 2_000_000_000L, useQuiescence = true)
    return searcher.quiescenceForTest(fb, alpha, beta)
  }

  private fun pickHumanCandidate(
    candidates: List<Pair<Int, Int>>,
    maxWindowCp: Int,
    temperatureCp: Double,
    maxPoolSize: Int,
    blunderProbability: Double = 0.0,
    maxInaccuracyCp: Int = 0,
    random: Random,
  ): Pair<Int, Int> {
    val sorted = candidates.sortedByDescending { it.second }
    val best = sorted.first()
    // Always honor forced mates and avoid throwing away a mate-in-N unless no forced mate exists.
    if (abs(best.second) >= MATE_SCORE - 120) return best

    // Controlled human-like inaccuracy/blunder model: never picks mate-giving moves unless forced.
    if (blunderProbability > 0.0 && maxInaccuracyCp > 0 && sorted.size > 1) {
      if (random.nextDouble() < blunderProbability) {
        val blunderPool =
          sorted.drop(1).filter { (_, sc) ->
            val drop = best.second - sc
            drop in (maxWindowCp / 2)..maxInaccuracyCp && sc > -(MATE_SCORE - 120)
          }
        if (blunderPool.isNotEmpty()) {
          return blunderPool[random.nextInt(blunderPool.size)]
        }
      }
    }

    val pool =
      sorted
        .filter { (best.second - it.second) <= maxWindowCp && it.second > -(MATE_SCORE - 120) }
        .take(maxPoolSize)
    if (pool.size <= 1) return best

    val weights =
      pool.map { (_, sc) ->
        val delta = (best.second - sc).coerceAtLeast(0).toDouble()
        kotlin.math.exp(-delta / temperatureCp.coerceAtLeast(1.0))
      }
    val total = weights.sum()
    if (total <= 0.0) return best
    var r = random.nextDouble() * total
    for (i in pool.indices) {
      r -= weights[i]
      if (r <= 0.0) return pool[i]
    }
    return best
  }

  /**
   * Computes a recommended move and concise tactical/positional explanation for the Hint button.
   */
  fun computeHint(state: ChessState): ChessSearchResult? {
    val legal = legalMoves(state)
    if (legal.isEmpty()) return null

    if (state.uciHistory.size < 12) {
      val bookPick = OpeningBook.pickTopBookMove(state)
      if (bookPick != null) {
        val after = applyMove(state, bookPick.move)
        val san = after.moveHistorySan.lastOrNull() ?: bookPick.move.toUci()
        return ChessSearchResult(
          move = bookPick.move,
          san = san,
          scoreCp = 15,
          depthReached = 0,
          isBook = true,
          reason = "Book theory (${bookPick.openingName})",
        )
      }
    }

    val fb = FastBoard.fromState(state)
    val searcher = AlphaBetaSearcher(deadlineNs = System.nanoTime() + 900_000_000L, useQuiescence = true)
    val res = searcher.iterativeDeepening(fb, maxDepth = 4)
    val bestMove = res?.let { decodeFastMove(legal, it.moveInt) } ?: legal.first()
    val after = applyMove(state, bestMove)
    val san = after.moveHistorySan.lastOrNull() ?: bestMove.toUci()
    val scoreCp = res?.score ?: 0
    val reason = describeMoveReason(state, bestMove, after, scoreCp)
    return ChessSearchResult(
      move = bestMove,
      san = san,
      scoreCp = scoreCp,
      depthReached = res?.depth ?: 1,
      isBook = false,
      reason = reason,
    )
  }

  private fun describeMoveReason(
    before: ChessState,
    move: ChessMove,
    after: ChessState,
    scoreCp: Int,
  ): String {
    if (after.status == ChessGameStatus.CHECKMATE) return "Forces checkmate"
    val movingPiece = before.pieceAt(move.from)
    val captured =
      if (move.isEnPassant) ChessPiece(ChessPieceType.PAWN, before.turn.opposite())
      else before.pieceAt(move.to)

    if (move.isCastleKingSide || move.isCastleQueenSide) {
      return "Castles king to safety and activates rook"
    }
    if (move.promotion != null) {
      return "Promotes pawn to ${move.promotion.name.lowercase()}"
    }

    // Check if the moved piece attacks 2+ valuable enemy pieces (fork / double attack)
    val oppColor = before.turn.opposite()
    val attackedHighValueCount = countAttackedTargets(after, move.to, oppColor)
    if (attackedHighValueCount >= 2) {
      return "Creates a double attack (fork)"
    }

    if (captured != null) {
      val targetDefended = isSquareAttacked(after.board, move.to, oppColor)
      return when {
        !targetDefended && captured.type.materialValue >= 300 ->
          "Captures undefended ${captured.type.name.lowercase()}"
        movingPiece != null && captured.type.materialValue > movingPiece.type.materialValue ->
          "Wins favorable material trade"
        after.status == ChessGameStatus.CHECK ->
          "Captures with check"
        else ->
          "Captures ${captured.type.name.lowercase()} to gain advantage"
      }
    }

    if (after.status == ChessGameStatus.CHECK) {
      return "Delivers check to seize initiative"
    }
    if (scoreCp >= MATE_SCORE - 50) {
      return "Forces a winning mating attack"
    }
    if (movingPiece != null &&
      (movingPiece.type == ChessPieceType.KNIGHT || movingPiece.type == ChessPieceType.BISHOP) &&
      (move.from.row == 0 || move.from.row == 7)
    ) {
      return "Develops minor piece toward central squares"
    }
    if (move.to.row in 3..4 && move.to.col in 2..5) {
      return "Fights for central space and piece activity"
    }
    return "Improves piece coordination and board control"
  }

  private fun countAttackedTargets(
    state: ChessState,
    attackerSq: ChessSquare,
    victimColor: ChessColor,
  ): Int {
    val attacker = state.pieceAt(attackerSq) ?: return 0
    val pseudo = ArrayList<ChessMove>(16)
    val probeState = state.copy(turn = attacker.color)
    generatePseudoMoves(probeState, attackerSq, attacker, pseudo)
    var targets = 0
    for (m in pseudo) {
      val target = state.pieceAt(m.to) ?: continue
      if (target.color == victimColor && target.type.materialValue >= ChessPieceType.KNIGHT.materialValue) {
        targets++
      }
    }
    return targets
  }

  private fun decodeFastMove(legalMoves: List<ChessMove>, packed: Int): ChessMove? {
    val fromIdx = packed and 0x3F
    val toIdx = (packed ushr 6) and 0x3F
    val promoCode = (packed ushr 12) and 0x7
    val from = ChessSquare(fromIdx / 8, fromIdx % 8)
    val to = ChessSquare(toIdx / 8, toIdx % 8)
    val promo =
      when (promoCode) {
        2 -> ChessPieceType.KNIGHT
        3 -> ChessPieceType.BISHOP
        4 -> ChessPieceType.ROOK
        5 -> ChessPieceType.QUEEN
        else -> null
      }
    return legalMoves.firstOrNull { it.from == from && it.to == to && it.promotion == promo }
  }

  private fun isTerminalStatus(status: ChessGameStatus): Boolean =
    status == ChessGameStatus.CHECKMATE ||
      status == ChessGameStatus.STALEMATE ||
      status == ChessGameStatus.DRAW

  private fun withEvaluatedStatus(state: ChessState): ChessState {
    val inCheck = isKingInCheck(state.board, state.turn)
    val hasLegalMove = hasAnyLegalMove(state)
    if (inCheck && !hasLegalMove) {
      return state.copy(
        status = ChessGameStatus.CHECKMATE,
        winner = state.turn.opposite(),
        drawReason = null,
      )
    }
    if (!inCheck && !hasLegalMove) {
      return state.copy(
        status = ChessGameStatus.STALEMATE,
        winner = null,
        drawReason = "Stalemate",
      )
    }
    val key = toPositionKey(state)
    val reps = state.positionCounts[key] ?: 1
    if (reps >= 3) {
      return state.copy(
        status = ChessGameStatus.DRAW,
        winner = null,
        drawReason = "Threefold repetition",
      )
    }
    if (state.halfmoveClock >= 100) {
      return state.copy(
        status = ChessGameStatus.DRAW,
        winner = null,
        drawReason = "50-move rule",
      )
    }
    if (isInsufficientMaterial(state.board)) {
      return state.copy(
        status = ChessGameStatus.DRAW,
        winner = null,
        drawReason = "Insufficient material",
      )
    }
    return state.copy(
      status = if (inCheck) ChessGameStatus.CHECK else ChessGameStatus.PLAYING,
      winner = null,
      drawReason = null,
    )
  }

  private fun hasAnyLegalMove(state: ChessState): Boolean {
    val color = state.turn
    val candidates = ArrayList<ChessMove>(16)
    for (r in 0..7) {
      for (c in 0..7) {
        val piece = state.board[r][c] ?: continue
        if (piece.color != color) continue
        candidates.clear()
        generatePseudoMoves(state, ChessSquare(r, c), piece, candidates)
        for (m in candidates) {
          val next = applyMoveUnchecked(state, m, trackRepetitions = false)
          if (!isKingInCheck(next.board, color)) return true
        }
      }
    }
    return false
  }

  private fun applyMoveUnchecked(
    state: ChessState,
    move: ChessMove,
    trackRepetitions: Boolean = true,
  ): ChessState {
    val grid = Array(8) { r -> state.board[r].toTypedArray() }
    val movingPiece = grid[move.from.row][move.from.col] ?: return state
    var captured: ChessPiece? = grid[move.to.row][move.to.col]

    grid[move.from.row][move.from.col] = null

    if (move.isEnPassant) {
      val captureRow = move.from.row
      captured = grid[captureRow][move.to.col]
      grid[captureRow][move.to.col] = null
    }

    val placedPiece =
      if (move.promotion != null) movingPiece.copy(type = move.promotion)
      else movingPiece
    grid[move.to.row][move.to.col] = placedPiece

    if (move.isCastleKingSide) {
      val row = move.from.row
      grid[row][5] = grid[row][7]
      grid[row][7] = null
    } else if (move.isCastleQueenSide) {
      val row = move.from.row
      grid[row][3] = grid[row][0]
      grid[row][0] = null
    }

    var wCastleK = state.whiteCastleKing
    var wCastleQ = state.whiteCastleQueen
    var bCastleK = state.blackCastleKing
    var bCastleQ = state.blackCastleQueen

    if (movingPiece.type == ChessPieceType.KING) {
      if (movingPiece.color == ChessColor.WHITE) {
        wCastleK = false
        wCastleQ = false
      } else {
        bCastleK = false
        bCastleQ = false
      }
    }
    if (move.from == ChessSquare(7, 0) || move.to == ChessSquare(7, 0)) wCastleQ = false
    if (move.from == ChessSquare(7, 7) || move.to == ChessSquare(7, 7)) wCastleK = false
    if (move.from == ChessSquare(0, 0) || move.to == ChessSquare(0, 0)) bCastleQ = false
    if (move.from == ChessSquare(0, 7) || move.to == ChessSquare(0, 7)) bCastleK = false

    val nextEnPassant =
      if (movingPiece.type == ChessPieceType.PAWN && abs(move.to.row - move.from.row) == 2) {
        ChessSquare((move.from.row + move.to.row) / 2, move.from.col)
      } else {
        null
      }

    val nextCapWhite =
      if (captured != null && movingPiece.color == ChessColor.WHITE) state.capturedByWhite + captured
      else state.capturedByWhite
    val nextCapBlack =
      if (captured != null && movingPiece.color == ChessColor.BLACK) state.capturedByBlack + captured
      else state.capturedByBlack

    val nextHalfmove =
      if (movingPiece.type == ChessPieceType.PAWN || captured != null) 0
      else state.halfmoveClock + 1
    val nextFullmove =
      if (state.turn == ChessColor.BLACK) state.fullmoveNumber + 1
      else state.fullmoveNumber

    val baseNext =
      ChessState(
        board = List(8) { r -> grid[r].toList() },
        turn = state.turn.opposite(),
        whiteCastleKing = wCastleK,
        whiteCastleQueen = wCastleQ,
        blackCastleKing = bCastleK,
        blackCastleQueen = bCastleQ,
        enPassantTarget = nextEnPassant,
        lastMove = move,
        capturedByWhite = nextCapWhite,
        capturedByBlack = nextCapBlack,
        halfmoveClock = nextHalfmove,
        fullmoveNumber = nextFullmove,
        moveHistorySan = state.moveHistorySan,
        uciHistory = state.uciHistory,
        openingName = state.openingName,
      )

    if (!trackRepetitions) return baseNext

    // Only track repetitions when advancing real game or search states
    val nextKey = toPositionKey(baseNext)
    val updatedCounts = state.positionCounts.toMutableMap()
    updatedCounts[nextKey] = (updatedCounts[nextKey] ?: 0) + 1

    return baseNext.copy(positionCounts = updatedCounts)
  }

  private fun generatePseudoMoves(
    state: ChessState,
    from: ChessSquare,
    piece: ChessPiece,
    out: MutableList<ChessMove>,
  ) {
    when (piece.type) {
      ChessPieceType.PAWN -> generatePawnMoves(state, from, piece.color, out)
      ChessPieceType.KNIGHT -> {
        for ((dr, dc) in KNIGHT_OFFSETS) {
          val to = ChessSquare(from.row + dr, from.col + dc)
          if (!to.inBounds()) continue
          val target = state.pieceAt(to)
          if (target == null || target.color != piece.color) {
            out.add(ChessMove(from, to))
          }
        }
      }
      ChessPieceType.BISHOP -> generateSlidingMoves(state, from, piece.color, DIAG_DIRS, out)
      ChessPieceType.ROOK -> generateSlidingMoves(state, from, piece.color, ORTHO_DIRS, out)
      ChessPieceType.QUEEN -> {
        generateSlidingMoves(state, from, piece.color, ORTHO_DIRS, out)
        generateSlidingMoves(state, from, piece.color, DIAG_DIRS, out)
      }
      ChessPieceType.KING -> generateKingMoves(state, from, piece.color, out)
    }
  }

  private fun generatePawnMoves(
    state: ChessState,
    from: ChessSquare,
    color: ChessColor,
    out: MutableList<ChessMove>,
  ) {
    val dir = if (color == ChessColor.WHITE) -1 else 1
    val startRow = if (color == ChessColor.WHITE) 6 else 1
    val promoRow = if (color == ChessColor.WHITE) 0 else 7

    fun addPawnMove(to: ChessSquare, isEp: Boolean = false) {
      if (to.row == promoRow) {
        out.add(ChessMove(from, to, promotion = ChessPieceType.QUEEN))
        out.add(ChessMove(from, to, promotion = ChessPieceType.ROOK))
        out.add(ChessMove(from, to, promotion = ChessPieceType.BISHOP))
        out.add(ChessMove(from, to, promotion = ChessPieceType.KNIGHT))
      } else {
        out.add(ChessMove(from, to, isEnPassant = isEp))
      }
    }

    val oneStep = ChessSquare(from.row + dir, from.col)
    if (oneStep.inBounds() && state.pieceAt(oneStep) == null) {
      addPawnMove(oneStep)
      val twoStep = ChessSquare(from.row + dir * 2, from.col)
      if (from.row == startRow && twoStep.inBounds() && state.pieceAt(twoStep) == null) {
        out.add(ChessMove(from, twoStep))
      }
    }

    for (dc in intArrayOf(-1, 1)) {
      val diag = ChessSquare(from.row + dir, from.col + dc)
      if (!diag.inBounds()) continue
      val target = state.pieceAt(diag)
      if (target != null && target.color != color) {
        addPawnMove(diag)
      } else if (state.enPassantTarget == diag) {
        addPawnMove(diag, isEp = true)
      }
    }
  }

  private fun generateSlidingMoves(
    state: ChessState,
    from: ChessSquare,
    color: ChessColor,
    dirs: Array<Pair<Int, Int>>,
    out: MutableList<ChessMove>,
  ) {
    for ((dr, dc) in dirs) {
      var r = from.row + dr
      var c = from.col + dc
      while (r in 0..7 && c in 0..7) {
        val target = state.board[r][c]
        if (target == null) {
          out.add(ChessMove(from, ChessSquare(r, c)))
        } else {
          if (target.color != color) {
            out.add(ChessMove(from, ChessSquare(r, c)))
          }
          break
        }
        r += dr
        c += dc
      }
    }
  }

  private fun generateKingMoves(
    state: ChessState,
    from: ChessSquare,
    color: ChessColor,
    out: MutableList<ChessMove>,
  ) {
    for (dr in -1..1) {
      for (dc in -1..1) {
        if (dr == 0 && dc == 0) continue
        val to = ChessSquare(from.row + dr, from.col + dc)
        if (!to.inBounds()) continue
        val target = state.pieceAt(to)
        if (target == null || target.color != color) {
          out.add(ChessMove(from, to))
        }
      }
    }

    val row = if (color == ChessColor.WHITE) 7 else 0
    if (from == ChessSquare(row, 4) && !isKingInCheck(state.board, color)) {
      val opp = color.opposite()
      val canK = if (color == ChessColor.WHITE) state.whiteCastleKing else state.blackCastleKing
      val canQ = if (color == ChessColor.WHITE) state.whiteCastleQueen else state.blackCastleQueen
      if (
        canK &&
          state.pieceAt(row, 5) == null &&
          state.pieceAt(row, 6) == null &&
          state.pieceAt(row, 7)?.let { it.type == ChessPieceType.ROOK && it.color == color } == true &&
          !isSquareAttacked(state.board, ChessSquare(row, 5), opp) &&
          !isSquareAttacked(state.board, ChessSquare(row, 6), opp)
      ) {
        out.add(ChessMove(from, ChessSquare(row, 6), isCastleKingSide = true))
      }
      if (
        canQ &&
          state.pieceAt(row, 3) == null &&
          state.pieceAt(row, 2) == null &&
          state.pieceAt(row, 1) == null &&
          state.pieceAt(row, 0)?.let { it.type == ChessPieceType.ROOK && it.color == color } == true &&
          !isSquareAttacked(state.board, ChessSquare(row, 3), opp) &&
          !isSquareAttacked(state.board, ChessSquare(row, 2), opp)
      ) {
        out.add(ChessMove(from, ChessSquare(row, 2), isCastleQueenSide = true))
      }
    }
  }

  private val KNIGHT_OFFSETS =
    arrayOf(-2 to -1, -2 to 1, -1 to -2, -1 to 2, 1 to -2, 1 to 2, 2 to -1, 2 to 1)
  private val ORTHO_DIRS = arrayOf(-1 to 0, 1 to 0, 0 to -1, 0 to 1)
  private val DIAG_DIRS = arrayOf(-1 to -1, -1 to 1, 1 to -1, 1 to 1)

  // ============================================================================================
  // Fast Search Engine (64-element IntArray, Zobrist Hashing, TT, Tapered Eval, AlphaBeta + QS)
  // ============================================================================================

  private const val EMPTY = 0
  private const val WP = 1
  private const val WN = 2
  private const val WB = 3
  private const val WR = 4
  private const val WQ = 5
  private const val WK = 6
  private const val BP = -1
  private const val BN = -2
  private const val BB = -3
  private const val BR = -4
  private const val BQ = -5
  private const val BK = -6

  private val PIECE_VAL_MG = intArrayOf(0, 100, 320, 330, 500, 900, 20000)
  private val PIECE_VAL_EG = intArrayOf(0, 115, 310, 335, 515, 920, 20000)

  // Row 0 = rank 8 (Black back rank), Row 7 = rank 1 (White back rank), from White perspective.
  private val PST_PAWN_MG =
    intArrayOf(
      0, 0, 0, 0, 0, 0, 0, 0,
      50, 50, 50, 55, 55, 50, 50, 50,
      14, 16, 24, 34, 34, 24, 16, 14,
      6, 8, 16, 28, 28, 14, 8, 6,
      2, 4, 12, 24, 24, 8, 4, 2,
      4, -4, -8, 4, 4, -8, -4, 4,
      6, 10, 10, -20, -20, 12, 12, 6,
      0, 0, 0, 0, 0, 0, 0, 0,
    )

  private val PST_PAWN_EG =
    intArrayOf(
      0, 0, 0, 0, 0, 0, 0, 0,
      85, 85, 85, 85, 85, 85, 85, 85,
      52, 52, 52, 52, 52, 52, 52, 52,
      30, 30, 30, 30, 30, 30, 30, 30,
      14, 14, 14, 16, 16, 14, 14, 14,
      4, 4, 4, 4, 4, 4, 4, 4,
      0, 0, 0, 0, 0, 0, 0, 0,
      0, 0, 0, 0, 0, 0, 0, 0,
    )

  private val PST_KNIGHT =
    intArrayOf(
      -50, -38, -28, -28, -28, -28, -38, -50,
      -38, -18, 0, 4, 4, 0, -18, -38,
      -28, 4, 14, 18, 18, 14, 4, -28,
      -28, 8, 18, 24, 24, 18, 8, -28,
      -28, 6, 18, 24, 24, 18, 6, -28,
      -28, 8, 14, 18, 18, 14, 8, -28,
      -38, -18, 0, 6, 6, 0, -18, -38,
      -50, -36, -28, -28, -28, -28, -36, -50,
    )

  private val PST_BISHOP =
    intArrayOf(
      -20, -10, -10, -10, -10, -10, -10, -20,
      -10, 4, 0, 2, 2, 0, 4, -10,
      -10, 6, 10, 14, 14, 10, 6, -10,
      -10, 2, 14, 16, 16, 14, 2, -10,
      -10, 6, 12, 16, 16, 12, 6, -10,
      -10, 12, 10, 10, 10, 10, 12, -10,
      -10, 10, 2, 2, 2, 2, 10, -10,
      -20, -10, -12, -10, -10, -12, -10, -20,
    )

  private val PST_ROOK =
    intArrayOf(
      0, 0, 2, 6, 6, 2, 0, 0,
      10, 16, 16, 18, 18, 16, 16, 10,
      -4, 0, 0, 2, 2, 0, 0, -4,
      -4, 0, 0, 2, 2, 0, 0, -4,
      -4, 0, 0, 2, 2, 0, 0, -4,
      -4, 0, 0, 2, 2, 0, 0, -4,
      -4, 0, 0, 2, 2, 0, 0, -4,
      0, 2, 6, 10, 10, 6, 2, 0,
    )

  private val PST_QUEEN =
    intArrayOf(
      -20, -10, -10, -4, -4, -10, -10, -20,
      -10, 0, 2, 2, 2, 2, 0, -10,
      -10, 2, 8, 8, 8, 8, 2, -10,
      -4, 2, 8, 10, 10, 8, 2, -4,
      0, 2, 8, 10, 10, 8, 2, -4,
      -10, 6, 8, 8, 8, 8, 2, -10,
      -10, 0, 6, 2, 2, 0, 0, -10,
      -20, -10, -10, -4, -4, -10, -10, -20,
    )

  private val PST_KING_MG =
    intArrayOf(
      -34, -42, -42, -52, -52, -42, -42, -34,
      -34, -42, -42, -52, -52, -42, -42, -34,
      -30, -38, -38, -48, -48, -38, -38, -30,
      -24, -32, -34, -42, -42, -34, -32, -24,
      -16, -24, -24, -30, -30, -24, -24, -16,
      -8, -14, -16, -20, -20, -16, -14, -8,
      16, 16, 2, -6, -6, 2, 16, 16,
      24, 34, 14, -4, 0, 8, 34, 24,
    )

  private val PST_KING_EG =
    intArrayOf(
      -44, -32, -24, -18, -18, -24, -32, -44,
      -28, -14, -6, 2, 2, -6, -14, -28,
      -20, -4, 14, 24, 24, 14, -4, -20,
      -18, 2, 22, 34, 34, 22, 2, -18,
      -18, 2, 22, 34, 34, 22, 2, -18,
      -20, -2, 14, 24, 24, 14, -2, -20,
      -28, -14, -4, 4, 4, -4, -14, -28,
      -44, -32, -24, -18, -18, -24, -32, -44,
    )

  private object Zobrist {
    // indices: [0..12][0..63] where pieceIndex = piece + 6 (so -6..+6 maps to 0..12)
    val pieces = Array(13) { LongArray(64) }
    val castling = LongArray(16)
    val epFile = LongArray(9) // 0..7 for file a..h, 8 for none
    val sideBlack: Long

    init {
      val rng = Random(20260405L)
      for (p in 0 until 13) {
        for (sq in 0 until 64) {
          pieces[p][sq] = rng.nextLong()
        }
      }
      for (i in 0 until 16) castling[i] = rng.nextLong()
      for (i in 0 until 9) epFile[i] = rng.nextLong()
      sideBlack = rng.nextLong()
    }
  }

  private class UndoInfo {
    var captured: Int = 0
    var castling: Int = 0
    var epSq: Int = -1
    var halfmove: Int = 0
    var hash: Long = 0L
  }

  private class FastBoard(
    val squares: IntArray,
    var side: Int, // 1 = White, -1 = Black
    var castling: Int, // bit 1:WK, 2:WQ, 4:BK, 8:BQ
    var epSq: Int, // -1 or 0..63
    var halfmove: Int,
    var hash: Long,
    val historyHashes: LongArray,
    var historyLen: Int,
  ) {
    fun recomputeHash(): Long {
      var h = 0L
      for (sq in 0 until 64) {
        val p = squares[sq]
        if (p != EMPTY) {
          h = h xor Zobrist.pieces[p + 6][sq]
        }
      }
      h = h xor Zobrist.castling[castling]
      h = h xor Zobrist.epFile[if (epSq >= 0) epSq % 8 else 8]
      if (side == -1) h = h xor Zobrist.sideBlack
      hash = h
      return h
    }

    fun makeMove(move: Int, undo: UndoInfo) {
      val from = move and 0x3F
      val to = (move ushr 6) and 0x3F
      val promo = (move ushr 12) and 0x7
      val flags = (move ushr 15) and 0x7

      undo.castling = castling
      undo.epSq = epSq
      undo.halfmove = halfmove
      undo.hash = hash

      val moving = squares[from]
      var cap = squares[to]

      if (historyLen < historyHashes.size) {
        historyHashes[historyLen] = hash
      }
      historyLen++

      var h = hash
      // XOR out previous EP & castling & side
      h = h xor Zobrist.castling[castling]
      h = h xor Zobrist.epFile[if (epSq >= 0) epSq % 8 else 8]
      h = h xor Zobrist.sideBlack

      // Remove moving piece from origin
      h = h xor Zobrist.pieces[moving + 6][from]
      squares[from] = EMPTY

      if ((flags and 1) != 0) {
        // En passant capture
        val capSq = (from / 8) * 8 + (to % 8)
        cap = squares[capSq]
        h = h xor Zobrist.pieces[cap + 6][capSq]
        squares[capSq] = EMPTY
      } else if (cap != EMPTY) {
        h = h xor Zobrist.pieces[cap + 6][to]
      }
      undo.captured = cap

      val placed = if (promo != 0) side * promo else moving
      squares[to] = placed
      h = h xor Zobrist.pieces[placed + 6][to]

      if ((flags and 2) != 0) {
        // Castle kingside
        val rowBase = (from / 8) * 8
        val rook = squares[rowBase + 7]
        h = h xor Zobrist.pieces[rook + 6][rowBase + 7]
        h = h xor Zobrist.pieces[rook + 6][rowBase + 5]
        squares[rowBase + 7] = EMPTY
        squares[rowBase + 5] = rook
      } else if ((flags and 4) != 0) {
        // Castle queenside
        val rowBase = (from / 8) * 8
        val rook = squares[rowBase]
        h = h xor Zobrist.pieces[rook + 6][rowBase]
        h = h xor Zobrist.pieces[rook + 6][rowBase + 3]
        squares[rowBase] = EMPTY
        squares[rowBase + 3] = rook
      }

      var nc = castling
      if (moving == WK) nc = nc and 3.inv()
      else if (moving == BK) nc = nc and 12.inv()
      if (from == 56 || to == 56) nc = nc and 2.inv()
      if (from == 63 || to == 63) nc = nc and 1.inv()
      if (from == 0 || to == 0) nc = nc and 8.inv()
      if (from == 7 || to == 7) nc = nc and 4.inv()
      castling = nc

      val nextEp =
        if (abs(moving) == 1 && abs(to - from) == 16) (from + to) ushr 1 else -1
      epSq = nextEp

      halfmove = if (abs(moving) == 1 || cap != EMPTY) 0 else halfmove + 1
      side = -side

      h = h xor Zobrist.castling[castling]
      h = h xor Zobrist.epFile[if (epSq >= 0) epSq % 8 else 8]
      hash = h
    }

    fun unmakeMove(move: Int, undo: UndoInfo) {
      val from = move and 0x3F
      val to = (move ushr 6) and 0x3F
      val promo = (move ushr 12) and 0x7
      val flags = (move ushr 15) and 0x7

      side = -side
      castling = undo.castling
      epSq = undo.epSq
      halfmove = undo.halfmove
      hash = undo.hash
      historyLen--

      val placed = squares[to]
      val origPiece = if (promo != 0) side * 1 else placed
      squares[from] = origPiece

      if ((flags and 1) != 0) {
        squares[to] = EMPTY
        val capSq = (from / 8) * 8 + (to % 8)
        squares[capSq] = undo.captured
      } else {
        squares[to] = undo.captured
      }

      if ((flags and 2) != 0) {
        val rowBase = (from / 8) * 8
        squares[rowBase + 7] = squares[rowBase + 5]
        squares[rowBase + 5] = EMPTY
      } else if ((flags and 4) != 0) {
        val rowBase = (from / 8) * 8
        squares[rowBase] = squares[rowBase + 3]
        squares[rowBase + 3] = EMPTY
      }
    }

    fun isRepetition(): Boolean {
      if (halfmove < 4) return false
      val limit = (historyLen - halfmove).coerceAtLeast(0)
      var idx = historyLen - 2
      while (idx >= limit) {
        if (idx < historyHashes.size && historyHashes[idx] == hash) {
          return true
        }
        idx -= 2
      }
      return false
    }

    fun findKingSq(color: Int): Int {
      val k = color * 6
      for (i in 0 until 64) {
        if (squares[i] == k) return i
      }
      return -1
    }

    fun isSquareAttacked(sq: Int, byColor: Int): Boolean {
      val r = sq / 8
      val c = sq % 8

      // Pawn attacks
      val pawn = byColor
      val pRow = if (byColor == 1) r + 1 else r - 1
      if (pRow in 0..7) {
        if (c > 0 && squares[pRow * 8 + c - 1] == pawn) return true
        if (c < 7 && squares[pRow * 8 + c + 1] == pawn) return true
      }

      // Knight attacks
      val knight = byColor * 2
      for ((dr, dc) in KNIGHT_OFFSETS) {
        val nr = r + dr
        val nc = c + dc
        if (nr in 0..7 && nc in 0..7 && squares[nr * 8 + nc] == knight) return true
      }

      // King attacks
      val king = byColor * 6
      for (dr in -1..1) {
        for (dc in -1..1) {
          if (dr == 0 && dc == 0) continue
          val nr = r + dr
          val nc = c + dc
          if (nr in 0..7 && nc in 0..7 && squares[nr * 8 + nc] == king) return true
        }
      }

      // Orthogonal sliding (Rook / Queen)
      val rook = byColor * 4
      val queen = byColor * 5
      for ((dr, dc) in ORTHO_DIRS) {
        var nr = r + dr
        var nc = c + dc
        while (nr in 0..7 && nc in 0..7) {
          val p = squares[nr * 8 + nc]
          if (p != EMPTY) {
            if (p == rook || p == queen) return true
            break
          }
          nr += dr
          nc += dc
        }
      }

      // Diagonal sliding (Bishop / Queen)
      val bishop = byColor * 3
      for ((dr, dc) in DIAG_DIRS) {
        var nr = r + dr
        var nc = c + dc
        while (nr in 0..7 && nc in 0..7) {
          val p = squares[nr * 8 + nc]
          if (p != EMPTY) {
            if (p == bishop || p == queen) return true
            break
          }
          nr += dr
          nc += dc
        }
      }

      return false
    }

    fun isInCheck(color: Int): Boolean {
      val kingSq = findKingSq(color)
      if (kingSq < 0) return false
      return isSquareAttacked(kingSq, -color)
    }

    companion object {
      fun fromState(state: ChessState): FastBoard {
        val arr = IntArray(64)
        for (r in 0..7) {
          for (c in 0..7) {
            val p = state.board[r][c] ?: continue
            val code =
              when (p.type) {
                ChessPieceType.PAWN -> 1
                ChessPieceType.KNIGHT -> 2
                ChessPieceType.BISHOP -> 3
                ChessPieceType.ROOK -> 4
                ChessPieceType.QUEEN -> 5
                ChessPieceType.KING -> 6
              }
            arr[r * 8 + c] = if (p.color == ChessColor.WHITE) code else -code
          }
        }
        var castling = 0
        if (state.whiteCastleKing) castling = castling or 1
        if (state.whiteCastleQueen) castling = castling or 2
        if (state.blackCastleKing) castling = castling or 4
        if (state.blackCastleQueen) castling = castling or 8
        val ep = state.enPassantTarget?.let { it.row * 8 + it.col } ?: -1
        val side = if (state.turn == ChessColor.WHITE) 1 else -1
        val fb =
          FastBoard(
            squares = arr,
            side = side,
            castling = castling,
            epSq = ep,
            halfmove = state.halfmoveClock,
            hash = 0L,
            historyHashes = LongArray(256),
            historyLen = 0,
          )
        fb.recomputeHash()
        return fb
      }
    }
  }

  private data class RootMoveScore(
    val moveInt: Int,
    val score: Int,
    val depth: Int,
    val candidates: List<Pair<Int, Int>> = emptyList(),
  )

  private class AlphaBetaSearcher(
    private val deadlineNs: Long,
    private val useQuiescence: Boolean,
    private val nodeBudget: Int = Int.MAX_VALUE,
    private val evalNoiseCp: Int = 0,
    private val evalNoiseRandom: Random? = null,
    private val isCancelled: () -> Boolean = { false },
  ) {
    private val ttKeys = LongArray(TT_SIZE)
    private val ttDepth = IntArray(TT_SIZE) { -1 }
    private val ttScore = IntArray(TT_SIZE)
    private val ttFlag = ByteArray(TT_SIZE)
    private val ttMove = IntArray(TT_SIZE)

    private val killer0 = IntArray(MAX_PLY)
    private val killer1 = IntArray(MAX_PLY)
    private val moveBufs = Array(MAX_PLY) { IntArray(256) }
    private val scoreBufs = Array(MAX_PLY) { IntArray(256) }
    private val undos = Array(MAX_PLY) { UndoInfo() }

    private var nodes = 0
    private var aborted = false
    var cutoffReason: String = "depth"

    fun nodesSearched(): Int = nodes

    fun quiescenceForTest(fb: FastBoard, alpha: Int, beta: Int): Int =
      quiescence(fb, alpha, beta, ply = 0, qDepth = 0)

    private fun checkLimits() {
      if (isCancelled()) {
        aborted = true
        cutoffReason = "cancelled"
        return
      }
      if (nodes >= nodeBudget) {
        aborted = true
        cutoffReason = "nodes"
        return
      }
      if (System.nanoTime() >= deadlineNs) {
        aborted = true
        cutoffReason = "time"
      }
    }

    private fun toTtScore(score: Int, ply: Int): Int =
      when {
        score >= MATE_SCORE - MAX_PLY -> score + ply
        score <= -(MATE_SCORE - MAX_PLY) -> score - ply
        else -> score
      }

    private fun fromTtScore(score: Int, ply: Int): Int =
      when {
        score >= MATE_SCORE - MAX_PLY -> score - ply
        score <= -(MATE_SCORE - MAX_PLY) -> score + ply
        else -> score
      }

    fun iterativeDeepening(
      fb: FastBoard,
      maxDepth: Int,
      candidateWindowCp: Int = 0,
    ): RootMoveScore? {
      var bestResult: RootMoveScore? = null
      for (depth in 1..maxDepth) {
        val candidate = searchToDepth(fb, depth, rootWindowCp = candidateWindowCp)
        if (aborted) break
        if (candidate != null) {
          bestResult = candidate
          if (abs(candidate.score) >= MATE_SCORE - 50) {
            cutoffReason = "mate"
            break
          }
        }
        checkLimits()
        if (aborted) break
      }
      return bestResult
    }

    fun scoreRootMoves(fb: FastBoard, depth: Int): List<Pair<Int, Int>> {
      val count = generatePseudoMovesFast(fb, moveBufs[0], capturesOnly = false)
      val list = ArrayList<Pair<Int, Int>>(count)
      val undo = undos[0]
      val moverSide = fb.side
      for (i in 0 until count) {
        if (isCancelled()) {
          aborted = true
          cutoffReason = "cancelled"
          break
        }
        val m = moveBufs[0][i]
        fb.makeMove(m, undo)
        if (!fb.isInCheck(moverSide)) {
          val raw = -negamax(fb, depth - 1, -MATE_SCORE * 2, MATE_SCORE * 2, 1)
          val sc =
            if (evalNoiseCp > 0 && evalNoiseRandom != null && abs(raw) < MATE_SCORE - 120) {
              raw + (evalNoiseRandom.nextInt(evalNoiseCp * 2 + 1) - evalNoiseCp)
            } else {
              raw
            }
          if (!aborted || list.isEmpty()) {
            list.add(m to sc)
          }
        }
        fb.unmakeMove(m, undo)
        if (aborted && list.isNotEmpty()) break
      }
      list.sortByDescending { it.second }
      return list
    }

    fun searchToDepth(
      fb: FastBoard,
      depth: Int,
      rootWindowCp: Int = 0,
    ): RootMoveScore? {
      val count = generatePseudoMovesFast(fb, moveBufs[0], capturesOnly = false)
      if (count == 0) return null
      val slot = (fb.hash and TT_MASK.toLong()).toInt()
      val ttBest = if (ttKeys[slot] == fb.hash && ttDepth[slot] >= 0) ttMove[slot] else 0
      scoreMoves(fb, moveBufs[0], scoreBufs[0], count, ttBest, ply = 0)

      var alpha = -MATE_SCORE * 2
      val beta = MATE_SCORE * 2
      var bestMove = 0
      var bestScore = -MATE_SCORE * 2
      val moverSide = fb.side
      val undo = undos[0]
      val scoredRoot = ArrayList<Pair<Int, Int>>(16)

      for (i in 0 until count) {
        pickNextMove(moveBufs[0], scoreBufs[0], i, count)
        val m = moveBufs[0][i]
        fb.makeMove(m, undo)
        if (fb.isInCheck(moverSide)) {
          fb.unmakeMove(m, undo)
          continue
        }
        val searchFloor =
          if (rootWindowCp > 0 && bestMove != 0) {
            (alpha - rootWindowCp).coerceAtLeast(-MATE_SCORE * 2)
          } else {
            alpha
          }
        val score = -negamax(fb, depth - 1, -beta, -searchFloor, 1)
        fb.unmakeMove(m, undo)
        if (aborted) break

        scoredRoot.add(m to score)
        if (bestMove == 0 || score > bestScore) {
          bestScore = score
          bestMove = m
        }
        if (score > alpha) {
          alpha = score
        }
      }
      if (bestMove == 0) return null
      val filtered =
        if (rootWindowCp > 0) {
          scoredRoot.filter { (bestScore - it.second) <= rootWindowCp }.sortedByDescending { it.second }
        } else {
          listOf(bestMove to bestScore)
        }
      return RootMoveScore(bestMove, bestScore, depth, filtered)
    }

    private fun negamax(fb: FastBoard, depth: Int, alphaInit: Int, beta: Int, ply: Int): Int {
      if ((++nodes and 511) == 0) checkLimits()
      if (aborted) return 0

      if (ply > 0 && (fb.halfmove >= 100 || fb.isRepetition())) {
        return 0
      }

      if (ply >= MAX_PLY - 1 || depth <= 0) {
        return if (useQuiescence) quiescence(fb, alphaInit, beta, ply, qDepth = 0)
        else evaluateFast(fb)
      }

      val alphaOrig = alphaInit
      var alpha = alphaInit
      val slot = (fb.hash and TT_MASK.toLong()).toInt()
      var ttBest = 0
      if (ttKeys[slot] == fb.hash && ttDepth[slot] >= 0) {
        ttBest = ttMove[slot]
        if (ttDepth[slot] >= depth) {
          val cached = fromTtScore(ttScore[slot], ply)
          val flag = ttFlag[slot]
          if (flag == TT_EXACT) return cached
          if (flag == TT_LOWER && cached >= beta) return cached
          if (flag == TT_UPPER && cached <= alpha) return cached
        }
      }

      val moves = moveBufs[ply]
      val scores = scoreBufs[ply]
      val count = generatePseudoMovesFast(fb, moves, capturesOnly = false)
      scoreMoves(fb, moves, scores, count, ttBest, ply)

      var legalCount = 0
      var bestMove = 0
      var bestScore = -MATE_SCORE * 2
      val moverSide = fb.side
      val undo = undos[ply]

      for (i in 0 until count) {
        pickNextMove(moves, scores, i, count)
        val m = moves[i]
        fb.makeMove(m, undo)
        if (fb.isInCheck(moverSide)) {
          fb.unmakeMove(m, undo)
          continue
        }
        legalCount++
        val score = -negamax(fb, depth - 1, -beta, -alpha, ply + 1)
        fb.unmakeMove(m, undo)
        if (aborted) return 0

        if (score > bestScore) {
          bestScore = score
          bestMove = m
        }
        if (score > alpha) {
          alpha = score
          if (alpha >= beta) {
            // Killer heuristic for quiet moves
            val to = (m ushr 6) and 0x3F
            val isCapture = fb.squares[to] != EMPTY || (((m ushr 15) and 1) != 0)
            if (!isCapture && m != killer0[ply]) {
              killer1[ply] = killer0[ply]
              killer0[ply] = m
            }
            break
          }
        }
      }

      if (legalCount == 0) {
        return if (fb.isInCheck(moverSide)) -(MATE_SCORE - ply) else 0
      }

      // Store in transposition table with ply-normalized mate scores
      ttKeys[slot] = fb.hash
      ttDepth[slot] = depth
      ttScore[slot] = toTtScore(bestScore, ply)
      ttMove[slot] = bestMove
      ttFlag[slot] =
        when {
          bestScore <= alphaOrig -> TT_UPPER
          bestScore >= beta -> TT_LOWER
          else -> TT_EXACT
        }

      return bestScore
    }

    private fun quiescence(fb: FastBoard, alphaInit: Int, beta: Int, ply: Int, qDepth: Int): Int {
      if ((++nodes and 511) == 0) checkLimits()
      if (aborted) return 0

      if (ply > 0 && (fb.halfmove >= 100 || fb.isRepetition())) {
        return 0
      }

      val moverSide = fb.side
      val inCheck = fb.isInCheck(moverSide)
      var alpha = alphaInit

      if (inCheck) {
        // Stand-pat is forbidden while in check: must search all legal evasions
        // (quiet king moves, blocks/interpositions, and captures) to avoid horizon blunders.
        if (ply >= MAX_PLY - 1 || qDepth >= 10) {
          return evaluateFast(fb)
        }
        val moves = moveBufs[ply]
        val scores = scoreBufs[ply]
        val count = generatePseudoMovesFast(fb, moves, capturesOnly = false)
        scoreMoves(fb, moves, scores, count, ttBest = 0, ply = ply)

        var legalCount = 0
        val undo = undos[ply]
        for (i in 0 until count) {
          pickNextMove(moves, scores, i, count)
          val m = moves[i]
          fb.makeMove(m, undo)
          if (fb.isInCheck(moverSide)) {
            fb.unmakeMove(m, undo)
            continue
          }
          legalCount++
          val score = -quiescence(fb, -beta, -alpha, ply + 1, qDepth + 1)
          fb.unmakeMove(m, undo)
          if (aborted) return 0
          if (score >= beta) return beta
          if (score > alpha) alpha = score
        }
        if (legalCount == 0) {
          return -(MATE_SCORE - ply)
        }
        return alpha
      }

      val standPat = evaluateFast(fb)
      if (qDepth >= 6 || ply >= MAX_PLY - 1) return standPat
      if (standPat >= beta) return beta
      if (standPat > alpha) alpha = standPat

      val moves = moveBufs[ply]
      val scores = scoreBufs[ply]
      val count = generatePseudoMovesFast(fb, moves, capturesOnly = true)
      if (count == 0) return alpha
      scoreMoves(fb, moves, scores, count, ttBest = 0, ply = ply)

      val undo = undos[ply]
      for (i in 0 until count) {
        pickNextMove(moves, scores, i, count)
        val m = moves[i]
        val to = (m ushr 6) and 0x3F
        val promo = (m ushr 12) and 0x7
        val capAbs = abs(fb.squares[to])
        // Delta pruning (only when not in check)
        if (promo == 0 && capAbs in 1..6 && standPat + PIECE_VAL_MG[capAbs] + 180 < alpha) {
          continue
        }
        fb.makeMove(m, undo)
        if (fb.isInCheck(moverSide)) {
          fb.unmakeMove(m, undo)
          continue
        }
        val score = -quiescence(fb, -beta, -alpha, ply + 1, qDepth + 1)
        fb.unmakeMove(m, undo)
        if (aborted) return 0
        if (score >= beta) return beta
        if (score > alpha) alpha = score
      }
      return alpha
    }

    private fun scoreMoves(
      fb: FastBoard,
      moves: IntArray,
      scores: IntArray,
      count: Int,
      ttBest: Int,
      ply: Int,
    ) {
      val k0 = if (ply < MAX_PLY) killer0[ply] else 0
      val k1 = if (ply < MAX_PLY) killer1[ply] else 0
      for (i in 0 until count) {
        val m = moves[i]
        if (m == ttBest && ttBest != 0) {
          scores[i] = 1_000_000
          continue
        }
        val from = m and 0x3F
        val to = (m ushr 6) and 0x3F
        val promo = (m ushr 12) and 0x7
        val flags = (m ushr 15) and 0x7
        val victim = if ((flags and 1) != 0) 1 else abs(fb.squares[to])
        val attacker = abs(fb.squares[from])
        scores[i] =
          when {
            victim > 0 -> 100_000 + victim * 16 - attacker
            promo > 0 -> 90_000 + promo * 10
            m == k0 -> 80_000
            m == k1 -> 79_000
            else -> {
              // Mild center-control bias for quiet moves
              val tr = to / 8
              val tc = to % 8
              val center = (7 - abs(tr * 2 - 7) - abs(tc * 2 - 7)) * 4
              center + ((flags and 6) * 20)
            }
          }
      }
    }

    private fun pickNextMove(moves: IntArray, scores: IntArray, startIdx: Int, count: Int) {
      var bestIdx = startIdx
      var bestScore = scores[startIdx]
      for (j in startIdx + 1 until count) {
        if (scores[j] > bestScore) {
          bestScore = scores[j]
          bestIdx = j
        }
      }
      if (bestIdx != startIdx) {
        val tmpM = moves[startIdx]
        moves[startIdx] = moves[bestIdx]
        moves[bestIdx] = tmpM
        val tmpS = scores[startIdx]
        scores[startIdx] = scores[bestIdx]
        scores[bestIdx] = tmpS
      }
    }

    private fun generatePseudoMovesFast(
      fb: FastBoard,
      out: IntArray,
      capturesOnly: Boolean,
    ): Int {
      var idx = 0
      val side = fb.side
      val squares = fb.squares
      val promoCodeQ = 5
      val promoCodeR = 4
      val promoCodeB = 3
      val promoCodeN = 2

      for (sq in 0 until 64) {
        val p = squares[sq]
        if (p == EMPTY || (if (side == 1) p < 0 else p > 0)) continue
        val r = sq / 8
        val c = sq % 8
        when (abs(p)) {
          1 -> {
            val dir = if (side == 1) -1 else 1
            val startRow = if (side == 1) 6 else 1
            val promoRow = if (side == 1) 0 else 7
            val nr = r + dir
            if (nr in 0..7) {
              if (!capturesOnly) {
                val oneSq = nr * 8 + c
                if (squares[oneSq] == EMPTY) {
                  if (nr == promoRow) {
                    out[idx++] = sq or (oneSq shl 6) or (promoCodeQ shl 12)
                    out[idx++] = sq or (oneSq shl 6) or (promoCodeR shl 12)
                    out[idx++] = sq or (oneSq shl 6) or (promoCodeB shl 12)
                    out[idx++] = sq or (oneSq shl 6) or (promoCodeN shl 12)
                  } else {
                    out[idx++] = sq or (oneSq shl 6)
                    if (r == startRow) {
                      val twoSq = (r + dir * 2) * 8 + c
                      if (squares[twoSq] == EMPTY) {
                        out[idx++] = sq or (twoSq shl 6)
                      }
                    }
                  }
                }
              } else if (nr == promoRow) {
                // Include quiet Queen promotion in quiescence
                val oneSq = nr * 8 + c
                if (squares[oneSq] == EMPTY) {
                  out[idx++] = sq or (oneSq shl 6) or (promoCodeQ shl 12)
                }
              }
              for (dc in intArrayOf(-1, 1)) {
                val nc = c + dc
                if (nc !in 0..7) continue
                val capSq = nr * 8 + nc
                val target = squares[capSq]
                if (target != EMPTY && (if (side == 1) target < 0 else target > 0)) {
                  if (nr == promoRow) {
                    out[idx++] = sq or (capSq shl 6) or (promoCodeQ shl 12)
                    out[idx++] = sq or (capSq shl 6) or (promoCodeR shl 12)
                    out[idx++] = sq or (capSq shl 6) or (promoCodeB shl 12)
                    out[idx++] = sq or (capSq shl 6) or (promoCodeN shl 12)
                  } else {
                    out[idx++] = sq or (capSq shl 6)
                  }
                } else if (capSq == fb.epSq) {
                  out[idx++] = sq or (capSq shl 6) or (1 shl 15)
                }
              }
            }
          }
          2 -> {
            for ((dr, dc) in KNIGHT_OFFSETS) {
              val nr = r + dr
              val nc = c + dc
              if (nr !in 0..7 || nc !in 0..7) continue
              val toSq = nr * 8 + nc
              val target = squares[toSq]
              if (target == EMPTY) {
                if (!capturesOnly) out[idx++] = sq or (toSq shl 6)
              } else if (if (side == 1) target < 0 else target > 0) {
                out[idx++] = sq or (toSq shl 6)
              }
            }
          }
          3 -> {
            for ((dr, dc) in DIAG_DIRS) {
              var nr = r + dr
              var nc = c + dc
              while (nr in 0..7 && nc in 0..7) {
                val toSq = nr * 8 + nc
                val target = squares[toSq]
                if (target == EMPTY) {
                  if (!capturesOnly) out[idx++] = sq or (toSq shl 6)
                } else {
                  if (if (side == 1) target < 0 else target > 0) {
                    out[idx++] = sq or (toSq shl 6)
                  }
                  break
                }
                nr += dr
                nc += dc
              }
            }
          }
          4 -> {
            for ((dr, dc) in ORTHO_DIRS) {
              var nr = r + dr
              var nc = c + dc
              while (nr in 0..7 && nc in 0..7) {
                val toSq = nr * 8 + nc
                val target = squares[toSq]
                if (target == EMPTY) {
                  if (!capturesOnly) out[idx++] = sq or (toSq shl 6)
                } else {
                  if (if (side == 1) target < 0 else target > 0) {
                    out[idx++] = sq or (toSq shl 6)
                  }
                  break
                }
                nr += dr
                nc += dc
              }
            }
          }
          5 -> {
            for ((dr, dc) in ORTHO_DIRS) {
              var nr = r + dr
              var nc = c + dc
              while (nr in 0..7 && nc in 0..7) {
                val toSq = nr * 8 + nc
                val target = squares[toSq]
                if (target == EMPTY) {
                  if (!capturesOnly) out[idx++] = sq or (toSq shl 6)
                } else {
                  if (if (side == 1) target < 0 else target > 0) {
                    out[idx++] = sq or (toSq shl 6)
                  }
                  break
                }
                nr += dr
                nc += dc
              }
            }
            for ((dr, dc) in DIAG_DIRS) {
              var nr = r + dr
              var nc = c + dc
              while (nr in 0..7 && nc in 0..7) {
                val toSq = nr * 8 + nc
                val target = squares[toSq]
                if (target == EMPTY) {
                  if (!capturesOnly) out[idx++] = sq or (toSq shl 6)
                } else {
                  if (if (side == 1) target < 0 else target > 0) {
                    out[idx++] = sq or (toSq shl 6)
                  }
                  break
                }
                nr += dr
                nc += dc
              }
            }
          }
          6 -> {
            for (dr in -1..1) {
              for (dc in -1..1) {
                if (dr == 0 && dc == 0) continue
                val nr = r + dr
                val nc = c + dc
                if (nr !in 0..7 || nc !in 0..7) continue
                val toSq = nr * 8 + nc
                val target = squares[toSq]
                if (target == EMPTY) {
                  if (!capturesOnly) out[idx++] = sq or (toSq shl 6)
                } else if (if (side == 1) target < 0 else target > 0) {
                  out[idx++] = sq or (toSq shl 6)
                }
              }
            }
            if (!capturesOnly) {
              val homeRow = if (side == 1) 7 else 0
              val homeBase = homeRow * 8
              if (sq == homeBase + 4 && !fb.isInCheck(side)) {
                val canK = if (side == 1) (fb.castling and 1) != 0 else (fb.castling and 4) != 0
                val canQ = if (side == 1) (fb.castling and 2) != 0 else (fb.castling and 8) != 0
                val expectedRook = side * 4
                if (
                  canK &&
                    squares[homeBase + 5] == EMPTY &&
                    squares[homeBase + 6] == EMPTY &&
                    squares[homeBase + 7] == expectedRook &&
                    !fb.isSquareAttacked(homeBase + 5, -side) &&
                    !fb.isSquareAttacked(homeBase + 6, -side)
                ) {
                  out[idx++] = sq or ((homeBase + 6) shl 6) or (2 shl 15)
                }
                if (
                  canQ &&
                    squares[homeBase + 3] == EMPTY &&
                    squares[homeBase + 2] == EMPTY &&
                    squares[homeBase + 1] == EMPTY &&
                    squares[homeBase] == expectedRook &&
                    !fb.isSquareAttacked(homeBase + 3, -side) &&
                    !fb.isSquareAttacked(homeBase + 2, -side)
                ) {
                  out[idx++] = sq or ((homeBase + 2) shl 6) or (4 shl 15)
                }
              }
            }
          }
        }
      }
      return idx
    }

    /**
     * Tapered middlegame/endgame evaluation from the side-to-move's perspective.
     */
    private fun evaluateFast(fb: FastBoard): Int {
      val squares = fb.squares
      var mgScore = 0
      var egScore = 0
      var phase = 0
      var whiteBishops = 0
      var blackBishops = 0
      var whiteKingSq = -1
      var blackKingSq = -1

      // Pawn counts by file (for open/semi-open rook files, doubled/isolated/passed pawns)
      var whitePawnFileMask = 0
      var blackPawnFileMask = 0
      val whitePawnCounts = IntArray(8)
      val blackPawnCounts = IntArray(8)
      val whiteMostBackRow = IntArray(8) { -1 }
      val whiteMostAdvRow = IntArray(8) { 8 }
      val blackMostBackRow = IntArray(8) { 8 }
      val blackMostAdvRow = IntArray(8) { -1 }

      for (sq in 0 until 64) {
        val p = squares[sq]
        if (p == EMPTY) continue
        val r = sq / 8
        val c = sq % 8
        val absP = abs(p)
        val pstSq = if (p > 0) sq else ((7 - r) * 8 + c)
        val sign = if (p > 0) 1 else -1

        mgScore += sign * PIECE_VAL_MG[absP]
        egScore += sign * PIECE_VAL_EG[absP]

        when (absP) {
          1 -> {
            mgScore += sign * PST_PAWN_MG[pstSq]
            egScore += sign * PST_PAWN_EG[pstSq]
            if (p > 0) {
              whitePawnFileMask = whitePawnFileMask or (1 shl c)
              whitePawnCounts[c]++
              if (r > whiteMostBackRow[c]) whiteMostBackRow[c] = r
              if (r < whiteMostAdvRow[c]) whiteMostAdvRow[c] = r
            } else {
              blackPawnFileMask = blackPawnFileMask or (1 shl c)
              blackPawnCounts[c]++
              if (r < blackMostBackRow[c]) blackMostBackRow[c] = r
              if (r > blackMostAdvRow[c]) blackMostAdvRow[c] = r
            }
          }
          2 -> {
            phase += 1
            mgScore += sign * PST_KNIGHT[pstSq]
            egScore += sign * PST_KNIGHT[pstSq]
          }
          3 -> {
            phase += 1
            mgScore += sign * PST_BISHOP[pstSq]
            egScore += sign * PST_BISHOP[pstSq]
            if (p > 0) whiteBishops++ else blackBishops++
          }
          4 -> {
            phase += 2
            mgScore += sign * PST_ROOK[pstSq]
            egScore += sign * PST_ROOK[pstSq]
          }
          5 -> {
            phase += 4
            mgScore += sign * PST_QUEEN[pstSq]
            egScore += sign * PST_QUEEN[pstSq]
          }
          6 -> {
            mgScore += sign * PST_KING_MG[pstSq]
            egScore += sign * PST_KING_EG[pstSq]
            if (p > 0) whiteKingSq = sq else blackKingSq = sq
          }
        }
      }

      // Bishop pair bonus
      if (whiteBishops >= 2) {
        mgScore += 35
        egScore += 48
      }
      if (blackBishops >= 2) {
        mgScore -= 35
        egScore -= 48
      }

      // Pawn structure: doubled, isolated, passed pawns + rook open/semi-open files
      for (c in 0 until 8) {
        if (whitePawnCounts[c] > 1) {
          val pen = (whitePawnCounts[c] - 1) * 14
          mgScore -= pen
          egScore -= pen
        }
        if (blackPawnCounts[c] > 1) {
          val pen = (blackPawnCounts[c] - 1) * 14
          mgScore += pen
          egScore += pen
        }
        val adjMask =
          (if (c > 0) 1 shl (c - 1) else 0) or (if (c < 7) 1 shl (c + 1) else 0)
        if (whitePawnCounts[c] > 0 && (whitePawnFileMask and adjMask) == 0) {
          mgScore -= 15
          egScore -= 12
        }
        if (blackPawnCounts[c] > 0 && (blackPawnFileMask and adjMask) == 0) {
          mgScore += 15
          egScore += 12
        }

        // Passed pawn check
        if (whiteMostAdvRow[c] < 8) {
          val r = whiteMostAdvRow[c]
          var blockedByEnemy = false
          for (ec in (c - 1).coerceAtLeast(0)..(c + 1).coerceAtMost(7)) {
            if (blackMostAdvRow[ec] in 0 until r) {
              // Enemy pawn on or behind? Actually black pawn is ahead of white pawn if its row < r!
            }
            if (blackMostBackRow[ec] in 0 until r) {
              blockedByEnemy = true
              break
            }
          }
          if (!blockedByEnemy) {
            val adv = 6 - r
            mgScore += 14 + adv * 12
            egScore += 24 + adv * 22
          }
        }
        if (blackMostAdvRow[c] >= 0) {
          val r = blackMostAdvRow[c]
          var blockedByEnemy = false
          for (ec in (c - 1).coerceAtLeast(0)..(c + 1).coerceAtMost(7)) {
            if (whiteMostBackRow[ec] in (r + 1)..7) {
              blockedByEnemy = true
              break
            }
          }
          if (!blockedByEnemy) {
            val adv = r - 1
            mgScore -= 14 + adv * 12
            egScore -= 24 + adv * 22
          }
        }
      }

      // Rook files & 7th rank + tactical hanging / pin checks
      for (sq in 0 until 64) {
        val p = squares[sq]
        if (p == EMPTY) continue
        val r = sq / 8
        val c = sq % 8
        val bit = 1 shl c
        if (p == WR) {
          if ((whitePawnFileMask and bit) == 0) {
            val bonus = if ((blackPawnFileMask and bit) == 0) 24 else 14
            mgScore += bonus
            egScore += bonus
          }
          if (r == 1) {
            mgScore += 18
            egScore += 24
          }
        } else if (p == BR) {
          if ((blackPawnFileMask and bit) == 0) {
            val bonus = if ((whitePawnFileMask and bit) == 0) 24 else 14
            mgScore -= bonus
            egScore -= bonus
          }
          if (r == 6) {
            mgScore -= 18
            egScore -= 24
          }
        }

        // Hanging piece / pawn-attack awareness on non-pawn, non-king pieces
        val absP = abs(p)
        if (absP in 2..5) {
          val color = if (p > 0) 1 else -1
          val attackedByEnemy = fb.isSquareAttacked(sq, -color)
          if (attackedByEnemy) {
            val defended = fb.isSquareAttacked(sq, color)
            if (!defended) {
              val penalty = (PIECE_VAL_MG[absP] / 5).coerceAtLeast(35)
              val adjust = if (fb.side == color) penalty / 2 else penalty
              mgScore -= color * adjust
              egScore -= color * adjust
            } else if (isAttackedByLowerPiece(squares, r, c, -color, absP)) {
              val penalty = 45
              mgScore -= color * penalty
              egScore -= color * penalty
            }
          }
        }
      }

      // King safety in middlegame (pawn shield around castled king)
      if (phase > 4) {
        if (whiteKingSq >= 0) {
          val kr = whiteKingSq / 8
          val kc = whiteKingSq % 8
          if (kr >= 6) {
            var shield = 0
            for (sc in (kc - 1).coerceAtLeast(0)..(kc + 1).coerceAtMost(7)) {
              if (squares[6 * 8 + sc] == WP) shield += 12
              else if (squares[5 * 8 + sc] == WP) shield += 6
            }
            mgScore += shield
          }
        }
        if (blackKingSq >= 0) {
          val kr = blackKingSq / 8
          val kc = blackKingSq % 8
          if (kr <= 1) {
            var shield = 0
            for (sc in (kc - 1).coerceAtLeast(0)..(kc + 1).coerceAtMost(7)) {
              if (squares[1 * 8 + sc] == BP) shield += 12
              else if (squares[2 * 8 + sc] == BP) shield += 6
            }
            mgScore -= shield
          }
        }
      }

      // Tempo bonus
      mgScore += fb.side * 10
      egScore += fb.side * 8

      val mgWeight = phase.coerceIn(0, 24)
      val egWeight = 24 - mgWeight
      val blended = (mgScore * mgWeight + egScore * egWeight) / 24
      return blended * fb.side
    }

    private fun isAttackedByLowerPiece(
      squares: IntArray,
      r: Int,
      c: Int,
      byColor: Int,
      targetType: Int,
    ): Boolean {
      if (targetType <= 1) return false
      val pRow = if (byColor == 1) r + 1 else r - 1
      if (pRow in 0..7) {
        if (c > 0 && squares[pRow * 8 + c - 1] == byColor) return true
        if (c < 7 && squares[pRow * 8 + c + 1] == byColor) return true
      }
      if (targetType >= 4) {
        val knight = byColor * 2
        for ((dr, dc) in KNIGHT_OFFSETS) {
          val nr = r + dr
          val nc = c + dc
          if (nr in 0..7 && nc in 0..7 && squares[nr * 8 + nc] == knight) return true
        }
        val bishop = byColor * 3
        for ((dr, dc) in DIAG_DIRS) {
          var nr = r + dr
          var nc = c + dc
          while (nr in 0..7 && nc in 0..7) {
            val p = squares[nr * 8 + nc]
            if (p != EMPTY) {
              if (p == bishop) return true
              break
            }
            nr += dr
            nc += dc
          }
        }
      }
      return false
    }
  }
}
