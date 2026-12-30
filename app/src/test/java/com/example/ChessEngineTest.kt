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

  @Test
  fun fenRoundTrip_preservesPositionCastlingEnPassantAndClocks() {
    val fen = "r1bqkbnr/pppp1ppp/2n5/4p3/4P3/5N2/PPPP1PPP/RNBQKB1R w KQkq - 2 3"
    val parsed = ChessEngine.fromFen(fen)
    assertEquals(fen, ChessEngine.toFen(parsed))
    assertEquals(ChessColor.WHITE, parsed.turn)
    assertEquals(2, parsed.halfmoveClock)
    assertEquals(3, parsed.fullmoveNumber)
    assertTrue(parsed.whiteCastleKing)
    assertTrue(parsed.blackCastleQueen)
  }

  @Test
  fun sanNotation_includesCastlesDisambiguationAndMateSuffix() {
    // 1. e4 e5 2. Bc4 Nc6 3. Qh5 Nf6 4. Qxf7#
    var state = ChessEngine.initialState()
    listOf("e2e4", "e7e5", "f1c4", "b8c6", "d1h5", "g8f6", "h5f7").forEach { uci ->
      val m = ChessEngine.findLegalMoveByUci(state, uci)!!
      state = ChessEngine.applyMove(state, m)
    }
    assertEquals(
      listOf("e4", "e5", "Bc4", "Nc6", "Qh5", "Nf6", "Qxf7#"),
      state.moveHistorySan,
    )

    // Rook file disambiguation: White Rooks on a1 and f1 with King on g1, move a1 -> d1 => Rad1
    val rookFen = "4k3/8/8/8/8/8/8/R4RK1 w - - 0 1"
    val rookState = ChessEngine.fromFen(rookFen)
    val rookMove = ChessEngine.findLegalMoveBySquares(rookState, "a1", "d1")!!
    val afterRook = ChessEngine.applyMove(rookState, rookMove)
    assertEquals("Rad1", afterRook.moveHistorySan.last())

    // Kingside castling SAN: O-O
    val castleFen = "4k3/8/8/8/8/8/8/4K2R w K - 0 1"
    val castleState = ChessEngine.fromFen(castleFen)
    val castleMove = ChessEngine.findLegalMoveBySquares(castleState, "e1", "g1")!!
    val afterCastle = ChessEngine.applyMove(castleState, castleMove)
    assertEquals("O-O", afterCastle.moveHistorySan.last())
  }

  @Test
  fun drawRules_detectInsufficientMaterialFiftyMoveAndThreefoldRepetition() {
    // Insufficient material: K+B vs K+B on same square color
    val sameColorBishops =
      ChessEngine.fromFen("4k3/8/8/8/8/2b5/8/4K1B1 w - - 0 1")
    assertEquals(ChessGameStatus.DRAW, sameColorBishops.status)
    assertEquals("Insufficient material", sameColorBishops.drawReason)

    // 50-move rule: halfmoveClock == 100
    val fiftyMove =
      ChessEngine.fromFen("4k3/8/8/8/8/8/4R3/4K3 w - - 100 60")
    assertEquals(ChessGameStatus.DRAW, fiftyMove.status)
    assertEquals("50-move rule", fiftyMove.drawReason)

    // Threefold repetition via Nf3 Nf6 Ng1 Ng8 twice
    var repState = ChessEngine.initialState()
    val cycle = listOf("g1f3", "g8f6", "f3g1", "f6g8")
    for (i in 0 until 2) {
      for (uci in cycle) {
        repState = ChessEngine.applyMove(repState, ChessEngine.findLegalMoveByUci(repState, uci)!!)
      }
    }
    assertEquals(ChessGameStatus.DRAW, repState.status)
    assertEquals("Threefold repetition", repState.drawReason)
  }

  @Test
  fun openingBook_hasZeroInvalidLinesAndIdentifiesMajorOpenings() {
    assertEquals(0, com.example.lanfilebox.hub.OpeningBook.invalidBookLinesCount)
    assertTrue(com.example.lanfilebox.hub.OpeningBook.knownPositionCount() >= 80)

    var giuoco = ChessEngine.initialState()
    listOf("e2e4", "e7e5", "g1f3", "b8c6", "f1c4", "f8c5").forEach { uci ->
      giuoco = ChessEngine.applyMove(giuoco, ChessEngine.findLegalMoveByUci(giuoco, uci)!!)
    }
    assertTrue(
      com.example.lanfilebox.hub.OpeningBook.detectOpeningName(giuoco).contains("Giuoco Piano"),
    )

    var najdorf = ChessEngine.initialState()
    listOf("e2e4", "c7c5", "g1f3", "d7d6", "d2d4", "c5d4", "f3d4", "g8f6", "b1c3", "a7a6").forEach { uci ->
      najdorf = ChessEngine.applyMove(najdorf, ChessEngine.findLegalMoveByUci(najdorf, uci)!!)
    }
    assertTrue(
      com.example.lanfilebox.hub.OpeningBook.detectOpeningName(najdorf).contains("Najdorf"),
    )

    val bookPick = com.example.lanfilebox.hub.OpeningBook.pickBookMove(ChessEngine.initialState())
    assertNotNull(bookPick)
  }

  @Test
  fun tacticalSearchAndHint_workAcrossDifficultyLevels() {
    // Forced back-rank mate in 1: Ra1->a8#
    val mateIn1 = ChessEngine.fromFen("6k1/5ppp/8/8/8/8/8/R5K1 w - - 0 1")
    val hardRes =
      ChessEngine.searchBestMove(
        mateIn1,
        difficulty = com.example.lanfilebox.hub.ChessDifficulty.HARD,
        allowBook = false,
      )
    assertNotNull(hardRes)
    assertEquals("a1a8", hardRes!!.move.toUci())
    assertEquals("Ra8#", hardRes.san)

    val easyRes =
      ChessEngine.searchBestMove(
        ChessEngine.initialState(),
        difficulty = com.example.lanfilebox.hub.ChessDifficulty.EASY,
        allowBook = false,
      )
    assertNotNull(easyRes)
    assertTrue(ChessEngine.legalMoves(ChessEngine.initialState()).contains(easyRes!!.move))

    val hint = ChessEngine.computeHint(mateIn1)
    assertNotNull(hint)
    assertEquals("a1a8", hint!!.move.toUci())
    assertTrue(hint.reason.isNotBlank())
  }

  @Test
  fun grandmasterDifficultyAndHumanStyle_findForcedMateAndVaryOpeningsNaturally() {
    val mateIn1 = ChessEngine.fromFen("6k1/5ppp/8/8/8/8/8/R5K1 w - - 0 1")
    repeat(6) {
      val gmMate =
        ChessEngine.searchBestMove(
          mateIn1,
          difficulty = com.example.lanfilebox.hub.ChessDifficulty.GRANDMASTER,
          allowBook = false,
          humanStyle = true,
        )
      assertNotNull(gmMate)
      assertEquals("a1a8", gmMate!!.move.toUci())
      assertEquals("Ra8#", gmMate.san)
    }

    // Human-style opening book + candidate variety should produce varied opening replies across games
    val openingMoves = mutableSetOf<String>()
    repeat(18) {
      val res =
        ChessEngine.searchBestMove(
          ChessEngine.initialState(),
          difficulty = com.example.lanfilebox.hub.ChessDifficulty.MEDIUM,
          allowBook = true,
          humanStyle = true,
        )
      assertNotNull(res)
      openingMoves.add(res!!.move.toUci())
    }
    assertTrue(
      "Expected human-style AI to vary initial openings instead of repeating one move (got $openingMoves)",
      openingMoves.size >= 2,
    )
  }

  @Test
  fun hasSufficientMatingMaterial_andFromFenKingValidation() {
    val loneKing = ChessEngine.fromFen("4k3/8/8/8/8/8/8/4K3 w - - 0 1")
    assertFalse(ChessEngine.hasSufficientMatingMaterial(loneKing.board, ChessColor.WHITE))
    assertFalse(ChessEngine.hasSufficientMatingMaterial(loneKing.board, ChessColor.BLACK))

    val minorOnly = ChessEngine.fromFen("4k1b1/8/8/8/8/8/8/4K1N1 w - - 0 1")
    assertFalse(ChessEngine.hasSufficientMatingMaterial(minorOnly.board, ChessColor.WHITE))
    assertFalse(ChessEngine.hasSufficientMatingMaterial(minorOnly.board, ChessColor.BLACK))

    val pawnOrRook = ChessEngine.fromFen("4k2r/8/8/8/8/8/4P3/4K3 w - - 0 1")
    assertTrue(ChessEngine.hasSufficientMatingMaterial(pawnOrRook.board, ChessColor.WHITE))
    assertTrue(ChessEngine.hasSufficientMatingMaterial(pawnOrRook.board, ChessColor.BLACK))

    val bishopAndKnight = ChessEngine.fromFen("4k3/8/8/8/8/8/8/4KBN1 w - - 0 1")
    assertTrue(ChessEngine.hasSufficientMatingMaterial(bishopAndKnight.board, ChessColor.WHITE))

    val twoOppositeBishops = ChessEngine.fromFen("4k3/8/8/8/8/8/8/4KBB1 w - - 0 1")
    assertTrue(ChessEngine.hasSufficientMatingMaterial(twoOppositeBishops.board, ChessColor.WHITE))

    var threw = false
    try {
      ChessEngine.fromFen("8/8/8/8/8/8/8/4K3 w - - 0 1")
    } catch (_: IllegalArgumentException) {
      threw = true
    }
    assertTrue("fromFen must reject positions missing a king", threw)
  }

  @Test
  fun quiescenceInCheck_searchesQuietEvasionsAndDetectsCheckmate() {
    // Checkmated position: White King h1 mated by Black Rook a1 + Black Rook b2
    val checkmated = ChessEngine.fromFen("6k1/8/8/8/8/8/1r6/r6K w - - 0 1")
    assertEquals(ChessGameStatus.CHECKMATE, checkmated.status)
    val qMateScore = ChessEngine.quiescenceScoreForTest(checkmated)
    assertTrue("Quiescence in checkmate must return negative mate score, got $qMateScore", qMateScore < -20_000)

    // Quiet evasion only: White King h1 attacked by Black Rook h8, no captures/blocks available; only Kg2/Kg1 quiet moves escape.
    val quietEvasion = ChessEngine.fromFen("6kr/8/8/8/8/8/8/7K w - - 0 1")
    assertEquals(ChessGameStatus.CHECK, quietEvasion.status)
    val qEvasionScore = ChessEngine.quiescenceScoreForTest(quietEvasion)
    // Must not falsely return mate score because quiet Kg1 escapes check!
    assertTrue("Quiescence must find quiet evasion Kg1 instead of mating or standing pat, got $qEvasionScore", qEvasionScore > -20_000)

    // Block/capture evasion: White King e1 in check from Black Rook e8, White Queen c3 can block on e3.
    val blockEvasion = ChessEngine.fromFen("4r1k1/8/8/8/8/2Q5/8/4K3 w - - 0 1")
    assertEquals(ChessGameStatus.CHECK, blockEvasion.status)
    val bestBlock = ChessEngine.searchBestMove(blockEvasion, targetElo = 1700, allowBook = false, humanStyle = false)
    assertNotNull(bestBlock)
    assertTrue(ChessEngine.legalMoves(blockEvasion).contains(bestBlock!!.move))
    assertFalse("Must not return checkmate score when legal evasion exists", bestBlock.scoreCp < -20_000)
  }

  @Test
  fun targetElo_differentiatesProfilesWithinSameBandAndSupportsCancellation() {
    val p750 = com.example.lanfilebox.hub.ChessStrengthProfile.fromTargetElo(750)
    val p850 = com.example.lanfilebox.hub.ChessStrengthProfile.fromTargetElo(850)
    assertEquals(com.example.lanfilebox.hub.ChessDifficulty.EASY, p750.band)
    assertEquals(com.example.lanfilebox.hub.ChessDifficulty.EASY, p850.band)
    assertTrue("850 must get larger node budget than 750", p850.nodeBudget > p750.nodeBudget)
    assertTrue("850 must get larger time budget than 750", p850.timeBudgetMs > p750.timeBudgetMs)
    assertTrue("850 must get tighter candidate window than 750", p850.candidateWindowCp < p750.candidateWindowCp)
    assertTrue("850 must enable quiescence while 750 disables it", p850.useQuiescence && !p750.useQuiescence)

    // Clamp bounds
    assertEquals(300, com.example.lanfilebox.hub.ChessStrengthProfile.fromTargetElo(50).targetElo)
    assertEquals(2400, com.example.lanfilebox.hub.ChessStrengthProfile.fromTargetElo(9999).targetElo)

    // Diagnostics populated and exact targetElo preserved
    val start = ChessEngine.initialState()
    val res1 = ChessEngine.searchBestMove(start, targetElo = 850, allowBook = false, humanStyle = true, random = java.util.Random(123L))
    val res2 = ChessEngine.searchBestMove(start, targetElo = 850, allowBook = false, humanStyle = true, random = java.util.Random(123L))
    assertNotNull(res1)
    assertNotNull(res1!!.diagnostics)
    assertEquals(850, res1.diagnostics!!.targetElo)
    assertEquals("Fixed seed must yield deterministic move", res1.move, res2!!.move)

    // Immediate cancellation stops search and returns null
    val cancelled = ChessEngine.searchBestMove(start, targetElo = 1700, allowBook = false, isCancelled = { true })
    assertNull(cancelled)
  }

  @Test
  fun thinkingPacer_samplesWithinConfiguredBoundsAndSubtractsSearchTime() {
    val rng = java.util.Random(77L)
    com.example.lanfilebox.hub.ChessPositionComplexity.entries.forEach { cat ->
      repeat(50) {
        val d = com.example.lanfilebox.hub.ChessThinkingPacer.sampleTargetDurationMs(cat, rng)
        assertTrue(
          "Expected $cat duration in ${cat.minDelayMs}..${cat.maxDelayMs}, got $d",
          d in cat.minDelayMs..cat.maxDelayMs,
        )
      }
    }
    assertEquals(650L, com.example.lanfilebox.hub.ChessThinkingPacer.remainingDelayMs(1200L, 550L))
    assertEquals(0L, com.example.lanfilebox.hub.ChessThinkingPacer.remainingDelayMs(1200L, 1600L))

    // Only legal move (h8h7) classifies as FORCED_OR_ONLY_MOVE
    val onlyOne = ChessEngine.fromFen("R6k/8/5K2/8/8/8/8/8 b - - 0 1")
    assertEquals(1, ChessEngine.legalMoves(onlyOne).size)
    val complexity = com.example.lanfilebox.hub.ChessThinkingPacer.classifyComplexity(onlyOne, null)
    assertEquals(com.example.lanfilebox.hub.ChessPositionComplexity.FORCED_OR_ONLY_MOVE, complexity)
  }

  @Test
  fun eloExpectedScoreFormula_andMultiProfileLegalPlayCheck() {
    fun expectedScore(diff: Double): Double = 1.0 / (1.0 + Math.pow(10.0, -diff / 400.0))
    assertEquals(0.5, expectedScore(0.0), 1e-6)
    assertTrue(expectedScore(400.0) in 0.90..0.92)
    assertTrue(expectedScore(-400.0) in 0.08..0.10)

    // Verify mate-in-1 is still found by Medium, Hard, and Grandmaster with humanStyle enabled.
    val mateIn1 = ChessEngine.fromFen("6k1/5ppp/8/8/8/8/8/R5K1 w - - 0 1")
    listOf(1200, 1700, 2300).forEach { elo ->
      val res = ChessEngine.searchBestMove(mateIn1, targetElo = elo, allowBook = false, humanStyle = true, random = java.util.Random(42L))
      assertNotNull(res)
      assertEquals("Target Elo $elo must find forced mate Ra8#", "a1a8", res!!.move.toUci())
    }
  }
}
