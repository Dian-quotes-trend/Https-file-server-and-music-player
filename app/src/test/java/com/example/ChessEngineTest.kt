package com.example

import com.example.lanfilebox.hub.ChessColor
import com.example.lanfilebox.hub.ChessEngine
import com.example.lanfilebox.hub.ChessGameStatus
import com.example.lanfilebox.hub.ChessMove
import com.example.lanfilebox.hub.ChessPiece
import com.example.lanfilebox.hub.ChessPieceType
import com.example.lanfilebox.hub.ChessSquare
import com.example.lanfilebox.hub.ChessState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChessEngineTest {

  private fun emptyBoard(): MutableList<MutableList<ChessPiece?>> =
    MutableList(8) { MutableList(8) { null } }

  private fun move(
    state: ChessState,
    fromRow: Int,
    fromCol: Int,
    toRow: Int,
    toCol: Int,
    promotion: ChessPieceType? = null,
  ): ChessState {
    val from = ChessSquare(fromRow, fromCol)
    val to = ChessSquare(toRow, toCol)
    val legal = ChessEngine.legalMovesForSquare(state, from)
    val chosen =
      legal.firstOrNull { it.to == to && (promotion == null || it.promotion == promotion) }
    assertNotNull("Expected legal move from ($fromRow,$fromCol) to ($toRow,$toCol)", chosen)
    return ChessEngine.applyMove(state, chosen!!)
  }

  @Test
  fun initialPosition_has20LegalMoves() {
    val state = ChessEngine.initialState()
    assertEquals(ChessColor.WHITE, state.turn)
    assertEquals(ChessGameStatus.PLAYING, state.status)
    assertEquals(20, ChessEngine.legalMoves(state).size)
  }

  @Test
  fun pawnDoubleStep_andEnPassantCapture_workCorrectly() {
    var state = ChessEngine.initialState()
    // 1. e2-e4
    state = move(state, 6, 4, 4, 4)
    assertEquals(ChessSquare(5, 4), state.enPassantTarget)
    // 1... a7-a6
    state = move(state, 1, 0, 2, 0)
    // 2. e4-e5
    state = move(state, 4, 4, 3, 4)
    // 2... d7-d5 (double step next to white e5 pawn)
    state = move(state, 1, 3, 3, 3)
    assertEquals(ChessSquare(2, 3), state.enPassantTarget)

    val epMoves = ChessEngine.legalMovesForSquare(state, ChessSquare(3, 4))
    val epMove = epMoves.firstOrNull { it.isEnPassant && it.to == ChessSquare(2, 3) }
    assertNotNull("Expected en passant capture on d6", epMove)

    state = ChessEngine.applyMove(state, epMove!!)
    assertEquals(ChessPiece(ChessPieceType.PAWN, ChessColor.WHITE), state.pieceAt(2, 3))
    assertNull("Captured pawn must be removed on d5", state.pieceAt(3, 3))
    assertEquals(1, state.capturedByWhite.size)
  }

  @Test
  fun castling_allowedWhenClear_andBlockedThroughCheck() {
    val b = emptyBoard()
    b[7][4] = ChessPiece(ChessPieceType.KING, ChessColor.WHITE)
    b[7][7] = ChessPiece(ChessPieceType.ROOK, ChessColor.WHITE)
    b[7][0] = ChessPiece(ChessPieceType.ROOK, ChessColor.WHITE)
    b[0][4] = ChessPiece(ChessPieceType.KING, ChessColor.BLACK)

    val clearState = ChessState(board = b, turn = ChessColor.WHITE)
    val kingMoves = ChessEngine.legalMovesForSquare(clearState, ChessSquare(7, 4))
    assertTrue(kingMoves.any { it.isCastleKingSide && it.to == ChessSquare(7, 6) })
    assertTrue(kingMoves.any { it.isCastleQueenSide && it.to == ChessSquare(7, 2) })

    val afterCastle =
      ChessEngine.applyMove(clearState, kingMoves.first { it.isCastleKingSide })
    assertEquals(ChessPiece(ChessPieceType.KING, ChessColor.WHITE), afterCastle.pieceAt(7, 6))
    assertEquals(ChessPiece(ChessPieceType.ROOK, ChessColor.WHITE), afterCastle.pieceAt(7, 5))
    assertFalse(afterCastle.whiteCastleKing)
    assertFalse(afterCastle.whiteCastleQueen)

    // Place black rook attacking f1 (7,5) -> kingside castling must be illegal
    val bBlocked = emptyBoard()
    bBlocked[7][4] = ChessPiece(ChessPieceType.KING, ChessColor.WHITE)
    bBlocked[7][7] = ChessPiece(ChessPieceType.ROOK, ChessColor.WHITE)
    bBlocked[0][5] = ChessPiece(ChessPieceType.ROOK, ChessColor.BLACK)
    bBlocked[0][4] = ChessPiece(ChessPieceType.KING, ChessColor.BLACK)
    val blockedState = ChessState(board = bBlocked, turn = ChessColor.WHITE)
    val blockedMoves = ChessEngine.legalMovesForSquare(blockedState, ChessSquare(7, 4))
    assertFalse(
      "Must not castle through attacked square f1",
      blockedMoves.any { it.isCastleKingSide },
    )
  }

  @Test
  fun pawnPromotion_detectsAndPromotesToQueen() {
    val b = emptyBoard()
    b[1][0] = ChessPiece(ChessPieceType.PAWN, ChessColor.WHITE)
    b[7][4] = ChessPiece(ChessPieceType.KING, ChessColor.WHITE)
    b[0][7] = ChessPiece(ChessPieceType.KING, ChessColor.BLACK)

    val state = ChessState(board = b, turn = ChessColor.WHITE)
    assertTrue(ChessEngine.isPromotionMove(state, ChessSquare(1, 0), ChessSquare(0, 0)))

    val promoted = move(state, 1, 0, 0, 0, promotion = ChessPieceType.QUEEN)
    assertEquals(ChessPiece(ChessPieceType.QUEEN, ChessColor.WHITE), promoted.pieceAt(0, 0))
  }

  @Test
  fun scholarsMate_detectsCheckmateAndWinner() {
    var state = ChessEngine.initialState()
    state = move(state, 6, 4, 4, 4) // e4
    state = move(state, 1, 4, 3, 4) // e5
    state = move(state, 7, 5, 4, 2) // Bc4
    state = move(state, 0, 1, 2, 2) // Nc6
    state = move(state, 7, 3, 3, 7) // Qh5
    state = move(state, 0, 6, 2, 5) // Nf6??
    state = move(state, 3, 7, 1, 5) // Qxf7#

    assertEquals(ChessGameStatus.CHECKMATE, state.status)
    assertEquals(ChessColor.WHITE, state.winner)
    assertTrue(ChessEngine.legalMoves(state).isEmpty())
  }

  @Test
  fun stalemate_detectedWhenNoLegalMovesAndNotInCheck() {
    val b = emptyBoard()
    b[0][0] = ChessPiece(ChessPieceType.KING, ChessColor.BLACK)
    b[1][2] = ChessPiece(ChessPieceType.QUEEN, ChessColor.WHITE)
    b[2][2] = ChessPiece(ChessPieceType.KING, ChessColor.WHITE)
    val state = ChessState(board = b, turn = ChessColor.BLACK)
    assertFalse(ChessEngine.isKingInCheck(state.board, ChessColor.BLACK))

    // Evaluate status via a harmless wait move or by checking legalMoves
    val whiteToMove = ChessState(board = b, turn = ChessColor.WHITE)
    // Play Ke2->Ke3? Instead verify direct wait using Kb3 -> Qa2? Let's place Q on b3 and move Q->c2
    val b2 = emptyBoard()
    b2[0][0] = ChessPiece(ChessPieceType.KING, ChessColor.BLACK)
    b2[2][1] = ChessPiece(ChessPieceType.KING, ChessColor.WHITE)
    b2[3][2] = ChessPiece(ChessPieceType.QUEEN, ChessColor.WHITE)
    val preStalemate = ChessState(board = b2, turn = ChessColor.WHITE)
    val stalemated = move(preStalemate, 3, 2, 1, 2) // Qc7 creates stalemate against Ka8 + Kb6
    assertEquals(ChessGameStatus.STALEMATE, stalemated.status)
    assertNull(stalemated.winner)
    assertEquals(0, ChessEngine.legalMoves(stalemated).size)
    assertTrue(whiteToMove.pieceAt(0, 0)?.type == ChessPieceType.KING)
  }

  @Test
  fun pickBestMove_returnsLegalMoveAndCapturesFreeQueen() {
    val b = emptyBoard()
    b[7][4] = ChessPiece(ChessPieceType.KING, ChessColor.WHITE)
    b[0][4] = ChessPiece(ChessPieceType.KING, ChessColor.BLACK)
    b[3][3] = ChessPiece(ChessPieceType.ROOK, ChessColor.BLACK)
    b[3][7] = ChessPiece(ChessPieceType.QUEEN, ChessColor.WHITE)

    val state = ChessState(board = b, turn = ChessColor.BLACK)
    val best = ChessEngine.pickBestMove(state, depth = 2)
    assertNotNull(best)
    assertEquals(ChessMove(ChessSquare(3, 3), ChessSquare(3, 7)), best)
    assertTrue(ChessEngine.legalMoves(state).contains(best))
  }
}
