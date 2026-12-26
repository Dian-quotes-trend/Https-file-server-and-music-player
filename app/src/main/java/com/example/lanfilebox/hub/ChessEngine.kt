package com.example.lanfilebox.hub

import kotlin.math.abs

enum class ChessColor {
  WHITE,
  BLACK;

  fun opposite(): ChessColor = if (this == WHITE) BLACK else WHITE
}

enum class ChessPieceType(val materialValue: Int) {
  PAWN(100),
  KNIGHT(320),
  BISHOP(330),
  ROOK(500),
  QUEEN(900),
  KING(20_000),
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
}

data class ChessMove(
  val from: ChessSquare,
  val to: ChessSquare,
  val promotion: ChessPieceType? = null,
  val isCastleKingSide: Boolean = false,
  val isCastleQueenSide: Boolean = false,
  val isEnPassant: Boolean = false,
)

enum class ChessGameStatus {
  PLAYING,
  CHECK,
  CHECKMATE,
  STALEMATE,
}

enum class ChessGameMode {
  PASS_AND_PLAY,
  VS_AI,
}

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
) {
  fun pieceAt(sq: ChessSquare): ChessPiece? =
    if (sq.inBounds()) board[sq.row][sq.col] else null

  fun pieceAt(row: Int, col: Int): ChessPiece? =
    if (row in 0..7 && col in 0..7) board[row][col] else null
}

/**
 * Pure-Kotlin offline chess engine supporting complete legal move generation, check,
 * checkmate, stalemate, castling, en passant, pawn promotion, and a fast 2-ply AI opponent.
 */
object ChessEngine {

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
    return ChessState(board = board)
  }

  fun legalMovesForSquare(state: ChessState, from: ChessSquare): List<ChessMove> {
    val piece = state.pieceAt(from) ?: return emptyList()
    if (piece.color != state.turn) return emptyList()
    return legalMoves(state).filter { it.from == from }
  }

  fun legalMoves(state: ChessState): List<ChessMove> {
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
      val next = applyMoveUnchecked(state, move)
      !isKingInCheck(next.board, color)
    }
  }

  fun applyMove(state: ChessState, move: ChessMove): ChessState {
    val next = applyMoveUnchecked(state, move)
    return withEvaluatedStatus(next)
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
    // Pawn attacks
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

    // Knight attacks
    for ((dr, dc) in KNIGHT_OFFSETS) {
      val r = target.row + dr
      val c = target.col + dc
      if (r in 0..7 && c in 0..7) {
        val p = board[r][c]
        if (p != null && p.color == byColor && p.type == ChessPieceType.KNIGHT) return true
      }
    }

    // King attacks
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

    // Orthogonal sliding (Rook / Queen)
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

    // Diagonal sliding (Bishop / Queen)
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

  /**
   * Fast deterministic 2-ply alpha-beta search tuned for mobile responsiveness.
   */
  fun pickBestMove(state: ChessState, depth: Int = 2): ChessMove? {
    val moves = legalMoves(state)
    if (moves.isEmpty()) return null
    val maximizingColor = state.turn
    val ordered =
      moves.sortedByDescending { m ->
        val cap = state.pieceAt(m.to)?.type?.materialValue ?: 0
        val promo = m.promotion?.materialValue ?: 0
        cap * 2 + promo
      }
    var bestMove = ordered.first()
    var bestScore = Int.MIN_VALUE
    var alpha = Int.MIN_VALUE / 2
    val beta = Int.MAX_VALUE / 2

    for (move in ordered) {
      val next = applyMove(state, move)
      val score = minimax(next, depth - 1, alpha, beta, maximizingColor)
      if (score > bestScore) {
        bestScore = score
        bestMove = move
      }
      if (score > alpha) alpha = score
    }
    return bestMove
  }

  private fun minimax(
    state: ChessState,
    depth: Int,
    alphaInit: Int,
    betaInit: Int,
    maximizingColor: ChessColor,
  ): Int {
    if (state.status == ChessGameStatus.CHECKMATE) {
      return if (state.winner == maximizingColor) 100_000 + depth else -100_000 - depth
    }
    if (state.status == ChessGameStatus.STALEMATE) return 0
    if (depth <= 0) return evaluateBoard(state, maximizingColor)

    val moves = legalMoves(state)
    if (moves.isEmpty()) return 0

    var alpha = alphaInit
    var beta = betaInit
    val isMax = state.turn == maximizingColor

    return if (isMax) {
      var best = Int.MIN_VALUE / 2
      for (m in moves) {
        val score = minimax(applyMove(state, m), depth - 1, alpha, beta, maximizingColor)
        if (score > best) best = score
        if (best > alpha) alpha = best
        if (beta <= alpha) break
      }
      best
    } else {
      var best = Int.MAX_VALUE / 2
      for (m in moves) {
        val score = minimax(applyMove(state, m), depth - 1, alpha, beta, maximizingColor)
        if (score < best) best = score
        if (best < beta) beta = best
        if (beta <= alpha) break
      }
      best
    }
  }

  private fun evaluateBoard(state: ChessState, perspective: ChessColor): Int {
    var score = 0
    for (r in 0..7) {
      for (c in 0..7) {
        val p = state.board[r][c] ?: continue
        val centerBonus = (3.5 - abs(r - 3.5)).toInt() + (3.5 - abs(c - 3.5)).toInt()
        val posBonus =
          when (p.type) {
            ChessPieceType.PAWN -> {
              val advance = if (p.color == ChessColor.WHITE) 6 - r else r - 1
              advance * 8 + centerBonus * 4
            }
            ChessPieceType.KNIGHT, ChessPieceType.BISHOP -> centerBonus * 8
            ChessPieceType.KING -> -centerBonus * 3
            else -> centerBonus * 2
          }
        val value = p.type.materialValue + posBonus
        score += if (p.color == perspective) value else -value
      }
    }
    return score
  }

  private fun withEvaluatedStatus(state: ChessState): ChessState {
    val inCheck = isKingInCheck(state.board, state.turn)
    val hasLegalMove = legalMoves(state).isNotEmpty()
    val status =
      when {
        inCheck && !hasLegalMove -> ChessGameStatus.CHECKMATE
        !inCheck && !hasLegalMove -> ChessGameStatus.STALEMATE
        inCheck -> ChessGameStatus.CHECK
        else -> ChessGameStatus.PLAYING
      }
    val winner = if (status == ChessGameStatus.CHECKMATE) state.turn.opposite() else null
    return state.copy(status = status, winner = winner)
  }

  private fun applyMoveUnchecked(state: ChessState, move: ChessMove): ChessState {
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

    return ChessState(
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
    )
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

    // Castling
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
}
