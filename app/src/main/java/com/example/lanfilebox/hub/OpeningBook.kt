package com.example.lanfilebox.hub

import java.util.Random

data class OpeningBookPick(
  val move: ChessMove,
  val openingName: String,
)

private data class WeightedBookLine(
  val name: String,
  val weight: Int,
  val uciMoves: List<String>,
)

private class BookNode(
  var openingName: String? = null,
  val moves: LinkedHashMap<String, Int> = linkedMapOf(),
)

/**
 * Curated chess opening book indexed by 4-field FEN position keys (placement, side, castling, EP).
 * Supports randomized move selection among top weighted theory lines in the opening phase as
 * well as live Opening Name identification across transpositions.
 */
object OpeningBook {

  private val positionNodes = HashMap<String, BookNode>(512)
  private val exactNameByPosition = HashMap<String, String>(512)

  var invalidBookLinesCount: Int = 0
    private set

  private val lines: List<WeightedBookLine> =
    listOf(
      // Base / Generic First Moves
      line("King's Pawn Opening", 30, "e2e4"),
      line("Queen's Pawn Opening", 28, "d2d4"),
      line("English Opening", 14, "c2c4"),
      line("Réti Opening", 12, "g1f3"),
      line("Open Game", 24, "e2e4 e7e5"),
      line("King's Knight Opening", 22, "e2e4 e7e5 g1f3 b8c6"),

      // =========================================================================
      // OPEN GAMES (1.e4 e5)
      // =========================================================================
      // Italian Game: Giuoco Piano & Two Knights Defense
      line("Italian Game", 20, "e2e4 e7e5 g1f3 b8c6 f1c4"),
      line("Italian Game: Giuoco Piano", 18, "e2e4 e7e5 g1f3 b8c6 f1c4 f8c5 c2c3 g8f6 d2d3 e8g8"),
      line("Italian Game: Giuoco Pianissimo", 16, "e2e4 e7e5 g1f3 b8c6 f1c4 f8c5 d2d3 g8f6 e1g1 d7d6"),
      line("Italian Game: Evans Gambit", 8, "e2e4 e7e5 g1f3 b8c6 f1c4 f8c5 b2b4 c5b4 c2c3"),
      line("Italian Game: Two Knights Defense", 16, "e2e4 e7e5 g1f3 b8c6 f1c4 g8f6 d2d3 f8e7 e1g1 e8g8"),
      line("Italian Game: Two Knights (Fried Liver Line)", 12, "e2e4 e7e5 g1f3 b8c6 f1c4 g8f6 f3g5 d7d5 e4d5 c6a5 c4b5 c7c6 d5c6 b7c6"),
      line("Italian Game: Two Knights (4.d4)", 10, "e2e4 e7e5 g1f3 b8c6 f1c4 g8f6 d2d4 e5d4 e1g1 f8c5"),

      // Ruy Lopez: Morphy Defense & Berlin Defense
      line("Ruy Lopez", 22, "e2e4 e7e5 g1f3 b8c6 f1b5"),
      line("Ruy Lopez: Morphy Defense", 20, "e2e4 e7e5 g1f3 b8c6 f1b5 a7a6 b5a4 g8f6 e1g1 f8e7 f1e1 b7b5 a4b3 d7d6"),
      line("Ruy Lopez: Open Variation", 10, "e2e4 e7e5 g1f3 b8c6 f1b5 a7a6 b5a4 g8f6 e1g1 f6e4 d2d4 b7b5 a4b3"),
      line("Ruy Lopez: Exchange Variation", 10, "e2e4 e7e5 g1f3 b8c6 f1b5 a7a6 b5c6 d7c6 e1g1 f7f6"),
      line("Ruy Lopez: Berlin Defense", 16, "e2e4 e7e5 g1f3 b8c6 f1b5 g8f6 e1g1 f6e4 d2d4 e4d6 b5c6 d7c6 d4e5 d6f5"),
      line("Ruy Lopez: Berlin (4.d3)", 12, "e2e4 e7e5 g1f3 b8c6 f1b5 g8f6 d2d3 f8c5 c2c3 e8g8"),

      // Scotch Game, Petrov, King's Gambit
      line("Scotch Game", 14, "e2e4 e7e5 g1f3 b8c6 d2d4 e5d4 f3d4 g8f6 d4c6 b7c6 f1d3"),
      line("Scotch Game: Classical", 12, "e2e4 e7e5 g1f3 b8c6 d2d4 e5d4 f3d4 f8c5 c1e3 d8f6"),
      line("Petrov's Defense", 14, "e2e4 e7e5 g1f3 g8f6 f3e5 d7d6 e5f3 f6e4 d2d4 d6d5 f1d3"),
      line("Petrov's Defense: Three Knights / Stafford Line", 10, "e2e4 e7e5 g1f3 g8f6 d2d4 f6e4 f1d3 d7d5 f3e5"),
      line("King's Gambit", 10, "e2e4 e7e5 f2f4"),
      line("King's Gambit Accepted", 9, "e2e4 e7e5 f2f4 e5f4 g1f3 g7g5 h2h4 g5g4"),
      line("King's Gambit Declined: Classical", 8, "e2e4 e7e5 f2f4 f8c5 g1f3 d7d6"),
      line("King's Gambit: Falkbeer Countergambit", 7, "e2e4 e7e5 f2f4 d7d5 e4d5 e5e4"),

      // =========================================================================
      // SEMI-OPEN GAMES (1.e4 ...)
      // =========================================================================
      // Sicilian Defense: Najdorf, Dragon, Classical, Kan, Taimanov, Alapin, Closed
      line("Sicilian Defense", 24, "e2e4 c7c5"),
      line("Sicilian Defense: Open Sicilian", 22, "e2e4 c7c5 g1f3 d7d6 d2d4 c5d4 f3d4 g8f6 b1c3"),
      line("Sicilian Defense: Najdorf Variation", 18, "e2e4 c7c5 g1f3 d7d6 d2d4 c5d4 f3d4 g8f6 b1c3 a7a6 c1e3 e7e5 d4b3 c8e6"),
      line("Sicilian Defense: Najdorf (6.Bg5)", 14, "e2e4 c7c5 g1f3 d7d6 d2d4 c5d4 f3d4 g8f6 b1c3 a7a6 c1g5 e7e6 f2f4"),
      line("Sicilian Defense: Dragon Variation", 16, "e2e4 c7c5 g1f3 d7d6 d2d4 c5d4 f3d4 g8f6 b1c3 g7g6 c1e3 f8g7 f2f3 e8g8"),
      line("Sicilian Defense: Classical (Richter-Rauzer)", 14, "e2e4 c7c5 g1f3 d7d6 d2d4 c5d4 f3d4 g8f6 b1c3 b8c6 c1g5 e7e6 d1d2"),
      line("Sicilian Defense: Kan Variation", 12, "e2e4 c7c5 g1f3 e7e6 d2d4 c5d4 f3d4 a7a6 f1d3 g8f6 e1g1 d8c7"),
      line("Sicilian Defense: Taimanov Variation", 14, "e2e4 c7c5 g1f3 e7e6 d2d4 c5d4 f3d4 b8c6 b1c3 d8c7 c1e3 a7a6"),
      line("Sicilian Defense: Alapin Variation", 12, "e2e4 c7c5 c2c3 g8f6 e4e5 f6d5 d2d4 c5d4"),
      line("Sicilian Defense: Closed Sicilian", 10, "e2e4 c7c5 b1c3 b8c6 g2g3 g7g6 f1g2 f8g7"),

      // French Defense: Advance, Winawer, Classical, Tarrasch
      line("French Defense", 18, "e2e4 e7e6 d2d4 d7d5"),
      line("French Defense: Advance Variation", 14, "e2e4 e7e6 d2d4 d7d5 e4e5 c7c5 c2c3 b8c6 g1f3 d8b6"),
      line("French Defense: Winawer Variation", 16, "e2e4 e7e6 d2d4 d7d5 b1c3 f8b4 e4e5 c7c5 a2a3 b4c3 b2c3"),
      line("French Defense: Classical Variation", 14, "e2e4 e7e6 d2d4 d7d5 b1c3 g8f6 c1g5 f8e7 e4e5 f6d7"),
      line("French Defense: Tarrasch Variation", 12, "e2e4 e7e6 d2d4 d7d5 b1d2 c7c5 g1f3 g8f6"),

      // Caro-Kann Defense
      line("Caro-Kann Defense", 18, "e2e4 c7c6 d2d4 d7d5"),
      line("Caro-Kann Defense: Classical", 16, "e2e4 c7c6 d2d4 d7d5 b1c3 d5e4 c3e4 c8f5 e4g3 f5g6"),
      line("Caro-Kann Defense: Advance Variation", 14, "e2e4 c7c6 d2d4 d7d5 e4e5 c8f5 g1f3 e7e6"),
      line("Caro-Kann Defense: Exchange Variation", 10, "e2e4 c7c6 d2d4 d7d5 e4d5 c6d5 f1d3 b8c6 c2c3"),

      // Scandinavian Defense
      line("Scandinavian Defense", 12, "e2e4 d7d5 e4d5 d8d5 b1c3 d5a5 d2d4 g8f6 g1f3"),
      line("Scandinavian Defense: Modern Variation", 10, "e2e4 d7d5 e4d5 g8f6 d2d4 f6d5 g1f3 c8g4"),

      // Pirc, Modern & Alekhine
      line("Pirc Defense", 12, "e2e4 d7d6 d2d4 g8f6 b1c3 g7g6 g1f3 f8g7 f1e2 e8g8"),
      line("Pirc Defense: Austrian Attack", 10, "e2e4 d7d6 d2d4 g8f6 b1c3 g7g6 f2f4 f8g7"),
      line("Modern Defense", 10, "e2e4 g7g6 d2d4 f8g7 b1c3 d7d6"),
      line("Alekhine's Defense", 10, "e2e4 g8f6 e4e5 f6d5 d2d4 d7d6 g1f3"),

      // =========================================================================
      // CLOSED & INDIAN GAMES (1.d4, 1.c4, 1.Nf3)
      // =========================================================================
      // Queen's Gambit: Declined, Accepted, Slav
      line("Queen's Gambit", 22, "d2d4 d7d5 c2c4"),
      line("Queen's Gambit Declined", 20, "d2d4 d7d5 c2c4 e7e6 b1c3 g8f6 c1g5 f8e7 e2e3 e8g8"),
      line("Queen's Gambit Declined: Orthodox", 14, "d2d4 d7d5 c2c4 e7e6 b1c3 g8f6 g1f3 b8d7 c1g5"),
      line("Queen's Gambit Accepted", 14, "d2d4 d7d5 c2c4 d5c4 g1f3 g8f6 e2e3 e7e6 f1c4 c7c5"),
      line("Slav Defense", 16, "d2d4 d7d5 c2c4 c7c6 g1f3 g8f6 b1c3 d5c4 a2a4 c8f5"),
      line("Semi-Slav Defense", 14, "d2d4 d7d5 c2c4 c7c6 g1f3 g8f6 b1c3 e7e6 e2e3"),

      // London System & Dutch / Benoni
      line("London System", 16, "d2d4 d7d5 c1f4 g8f6 e2e3 e7e6 g1f3 f8d6 f4g3"),
      line("London System vs King's Indian Setup", 12, "d2d4 g8f6 c1f4 g7g6 e2e3 f8g7 g1f3 e8g8"),
      line("Dutch Defense: Leningrad", 10, "d2d4 f7f5 g2g3 g8f6 f1g2 g7g6 g1f3 f8g7"),
      line("Benoni Defense: Modern", 10, "d2d4 g8f6 c2c4 c7c5 d4d5 e7e6 b1c3 e6d5 c4d5 d7d6"),

      // King's Indian Defense
      line("Indian Game", 20, "d2d4 g8f6 c2c4"),
      line("King's Indian Defense", 18, "d2d4 g8f6 c2c4 g7g6 b1c3 f8g7 e2e4 d7d6 g1f3 e8g8 f1e2 e7e5"),
      line("King's Indian Defense: Sämisch Variation", 10, "d2d4 g8f6 c2c4 g7g6 b1c3 f8g7 e2e4 d7d6 f2f3 e8g8"),

      // Nimzo-Indian Defense
      line("Nimzo-Indian Defense", 18, "d2d4 g8f6 c2c4 e7e6 b1c3 f8b4"),
      line("Nimzo-Indian Defense: Rubinstein System", 14, "d2d4 g8f6 c2c4 e7e6 b1c3 f8b4 e2e3 e8g8 f1d3 d7d5"),
      line("Nimzo-Indian Defense: Classical", 12, "d2d4 g8f6 c2c4 e7e6 b1c3 f8b4 d1c2 e8g8 a2a3 b4c3"),

      // Grünfeld Defense
      line("Grünfeld Defense", 16, "d2d4 g8f6 c2c4 g7g6 b1c3 d7d5 c4d5 f6d5 e2e4 d5c3 b2c3 f8g7"),
      line("Grünfeld Defense: Russian System", 10, "d2d4 g8f6 c2c4 g7g6 b1c3 d7d5 g1f3 f8g7 d1b3"),

      // Queen's Indian Defense
      line("Queen's Indian Defense", 16, "d2d4 g8f6 c2c4 e7e6 g1f3 b7b6 g2g3 c8b7 f1g2 f8e7"),
      line("Queen's Indian Defense: 4.a3", 10, "d2d4 g8f6 c2c4 e7e6 g1f3 b7b6 a2a3 c8b7 b1c3"),

      // English Opening
      line("English Opening: Reversed Sicilian", 14, "c2c4 e7e5 b1c3 g8f6 g2g3 f8b4 f1g2 e8g8"),
      line("English Opening: Symmetrical", 12, "c2c4 c7c5 b1c3 b8c6 g2g3 g7g6 f1g2 f8g7"),
      line("English Opening: Anglo-Indian", 12, "c2c4 g8f6 b1c3 e7e6 g1f3 f8b4"),

      // Réti Opening
      line("Réti Opening: King's Indian Attack", 12, "g1f3 d7d5 g2g3 g8f6 f1g2 e7e6 e1g1 f8e7"),
      line("Réti Opening: Réti Gambit / Advance", 12, "g1f3 d7d5 c2c4 d5d4 b2b4 c7c5"),
    )

  init {
    buildBookIndex()
  }

  private fun line(name: String, weight: Int, movesText: String): WeightedBookLine =
    WeightedBookLine(
      name = name,
      weight = weight,
      uciMoves = movesText.trim().split(Regex("\\s+")).filter { it.isNotEmpty() },
    )

  private fun buildBookIndex() {
    var invalidCount = 0
    val startState = ChessEngine.initialState()
    exactNameByPosition[ChessEngine.toPositionKey(startState)] = "Starting Position"

    for (entry in lines) {
      var cur = startState
      var ok = true
      for ((plyIdx, uci) in entry.uciMoves.withIndex()) {
        val legalMove = ChessEngine.findLegalMoveByUci(cur, uci)
        if (legalMove == null) {
          ok = false
          break
        }
        val key = ChessEngine.toPositionKey(cur)
        val node = positionNodes.getOrPut(key) { BookNode() }
        // Only record move weight & keep deeper/more-specific name at terminal/late plies
        val normalizedUci = legalMove.toUci()
        node.moves[normalizedUci] = (node.moves[normalizedUci] ?: 0) + entry.weight
        if (plyIdx == 0 && node.openingName == null) {
          node.openingName = "Starting Position"
        }

        cur = ChessEngine.applyMove(cur, legalMove)
        val nextKey = ChessEngine.toPositionKey(cur)
        val nextNode = positionNodes.getOrPut(nextKey) { BookNode() }
        // Prefer more specific opening names later in the line or explicitly matching depth
        if (plyIdx == entry.uciMoves.lastIndex || nextNode.openingName == null) {
          nextNode.openingName = entry.name
          exactNameByPosition[nextKey] = entry.name
        }
      }
      if (!ok) invalidCount++
    }
    invalidBookLinesCount = invalidCount
  }

  fun knownPositionCount(): Int = positionNodes.size

  fun pickBookMove(state: ChessState, random: Random = Random()): OpeningBookPick? {
    val key = ChessEngine.toPositionKey(state)
    val node = positionNodes[key] ?: return null
    if (node.moves.isEmpty()) return null

    // Pick randomly across up to 6 sound theory lines using square-root compressed weights
    // so mainlines stay common while sidelines (French, Caro-Kann, Dutch, etc.) still appear.
    val topCandidates =
      node.moves.entries
        .sortedByDescending { it.value }
        .take(6)
    val weighted =
      topCandidates.map { (uci, rawW) ->
        uci to kotlin.math.sqrt(rawW.coerceAtLeast(1).toDouble()).toInt().coerceAtLeast(2)
      }
    val totalWeight = weighted.sumOf { it.second }
    if (totalWeight <= 0) return null

    var roll = random.nextInt(totalWeight)
    var selectedUci = weighted.first().first
    for ((uci, weight) in weighted) {
      roll -= weight
      if (roll < 0) {
        selectedUci = uci
        break
      }
    }

    val move = ChessEngine.findLegalMoveByUci(state, selectedUci) ?: return null
    val nextState = ChessEngine.applyMove(state, move)
    val opening =
      exactNameByPosition[ChessEngine.toPositionKey(nextState)]
        ?: node.openingName
        ?: detectOpeningName(nextState)
    return OpeningBookPick(move = move, openingName = opening)
  }

  fun pickTopBookMove(state: ChessState): OpeningBookPick? {
    val key = ChessEngine.toPositionKey(state)
    val node = positionNodes[key] ?: return null
    val topUci = node.moves.maxByOrNull { it.value }?.key ?: return null
    val move = ChessEngine.findLegalMoveByUci(state, topUci) ?: return null
    val nextState = ChessEngine.applyMove(state, move)
    val opening =
      exactNameByPosition[ChessEngine.toPositionKey(nextState)]
        ?: node.openingName
        ?: detectOpeningName(nextState)
    return OpeningBookPick(move = move, openingName = opening)
  }

  /**
   * Walks the current game's UCI move history to return the deepest recognized Opening Name.
   */
  fun detectOpeningName(state: ChessState): String {
    val direct = exactNameByPosition[ChessEngine.toPositionKey(state)]
    if (!direct.isNullOrBlank()) return direct

    if (state.uciHistory.isEmpty()) return "Starting Position"
    var cur = ChessEngine.initialState()
    var bestName = "Starting Position"
    for ((idx, uci) in state.uciHistory.withIndex()) {
      if (idx > 20) break
      val m = ChessEngine.findLegalMoveByUci(cur, uci) ?: break
      cur = ChessEngine.applyMove(cur, m)
      val matched = exactNameByPosition[ChessEngine.toPositionKey(cur)]
      if (!matched.isNullOrBlank() && matched != "Starting Position") {
        bestName = matched
      }
    }
    return if (bestName != "Starting Position") bestName else state.openingName
  }
}
