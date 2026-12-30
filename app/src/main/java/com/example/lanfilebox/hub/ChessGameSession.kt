package com.example.lanfilebox.hub

import java.util.concurrent.atomic.AtomicBoolean
import org.json.JSONArray
import org.json.JSONObject

enum class WebChessMode(val id: String) {
  AI("ai"),
  PASS("pass"),
  LAN("lan");

  companion object {
    fun fromId(raw: String?): WebChessMode =
      when (raw?.trim()?.lowercase()) {
        "pass", "pvp", "pass_and_play" -> PASS
        "lan", "multiplayer", "network" -> LAN
        else -> AI
      }
  }
}

data class ChessHintSnapshot(
  val from: String,
  val to: String,
  val promotion: String?,
  val san: String,
  val scoreCp: Int,
  val isBook: Boolean,
  val reason: String,
)

/**
 * Thread-safe chess game session manager backing the LAN HTTP `/api/games/chess` routes.
 * Holds authoritative state in Kotlin, supports Pass & Play, vs AI, and LAN shared board mode,
 * and ensures AI search runs outside the state lock without blocking polling.
 */
open class ChessGameManager {

  private val lock = Any()
  private val aiThinking = AtomicBoolean(false)

  private var mode: WebChessMode = WebChessMode.AI
  private var playerColor: ChessColor = ChessColor.WHITE
  private var difficulty: ChessDifficulty = ChessDifficulty.MEDIUM
  private var targetElo: Int = ChessDifficulty.MEDIUM.approxElo
  private var useOpeningBook: Boolean = true
  private var humanStyle: Boolean = true
  private var state: ChessState = ChessEngine.initialState()
  private val undoStack = ArrayDeque<ChessState>()
  private var openingName: String = "Starting Position"
  private var lastHint: ChessHintSnapshot? = null
  private var lastAiInfo: String? = null
  private var version: Long = 1L

  fun handleApi(
    method: String,
    path: String,
    queryParams: Map<String, String>,
    bodyParams: Map<String, String>,
  ): Pair<Int, String> {
    val cleanPath = path.trimEnd('/')
    return when {
      method == "GET" && cleanPath == "/api/games/chess" -> 200 to getStateJson()
      method == "POST" && cleanPath == "/api/games/chess/new" -> newGame(queryParams, bodyParams)
      method == "POST" && cleanPath == "/api/games/chess/move" -> applyPlayerMove(queryParams, bodyParams)
      method == "POST" && cleanPath == "/api/games/chess/ai-move" -> triggerAiMove(queryParams, bodyParams)
      method == "POST" && cleanPath == "/api/games/chess/undo" -> undoMove()
      method == "POST" && cleanPath == "/api/games/chess/hint" -> requestHint()
      method == "POST" && cleanPath == "/api/games/chess/resign" -> resignGame(queryParams, bodyParams)
      method == "POST" && cleanPath == "/api/games/chess/draw" -> drawGame()
      method == "POST" && cleanPath == "/api/games/chess/settings" -> updateSettings(queryParams, bodyParams)
      else -> 404 to """{"ok":false,"error":"Unknown chess endpoint"}"""
    }
  }

  fun getStateJson(): String {
    synchronized(lock) {
      return buildStateJsonLocked().toString()
    }
  }

  fun newGame(
    queryParams: Map<String, String> = emptyMap(),
    bodyParams: Map<String, String> = emptyMap(),
  ): Pair<Int, String> {
    val modeRaw = bodyParams["mode"] ?: queryParams["mode"]
    val colorRaw = bodyParams["playerColor"] ?: bodyParams["color"] ?: queryParams["playerColor"]
    val diffRaw = bodyParams["difficulty"] ?: queryParams["difficulty"]
    val eloRaw =
      bodyParams["targetElo"]
        ?: bodyParams["aiElo"]
        ?: bodyParams["elo"]
        ?: queryParams["targetElo"]
        ?: queryParams["aiElo"]
        ?: queryParams["elo"]
    val bookRaw = bodyParams["useBook"] ?: queryParams["useBook"]
    val humanRaw = bodyParams["humanStyle"] ?: queryParams["humanStyle"]
    val customFen = bodyParams["fen"] ?: queryParams["fen"]

    val nextState =
      if (!customFen.isNullOrBlank()) {
        try {
          ChessEngine.fromFen(customFen)
        } catch (e: IllegalArgumentException) {
          return 400 to JSONObject().put("ok", false).put("error", e.message ?: "Invalid FEN string").toString()
        }
      } else {
        ChessEngine.initialState()
      }

    synchronized(lock) {
      if (!modeRaw.isNullOrBlank()) mode = WebChessMode.fromId(modeRaw)
      if (!colorRaw.isNullOrBlank()) {
        val cNorm = colorRaw.trim().lowercase()
        playerColor =
          when {
            cNorm == "random" -> if (kotlin.random.Random.nextBoolean()) ChessColor.WHITE else ChessColor.BLACK
            cNorm.startsWith("b") -> ChessColor.BLACK
            else -> ChessColor.WHITE
          }
      }
      val parsedElo = eloRaw?.trim()?.toIntOrNull()
      if (parsedElo != null) {
        targetElo = parsedElo.coerceIn(ChessStrengthProfile.MIN_ELO, ChessStrengthProfile.MAX_ELO)
        difficulty = ChessDifficulty.fromTargetElo(targetElo)
      } else if (!diffRaw.isNullOrBlank()) {
        difficulty = ChessDifficulty.fromId(diffRaw)
        targetElo = difficulty.approxElo
      }
      if (!bookRaw.isNullOrBlank()) useOpeningBook = bookRaw != "0" && bookRaw != "false"
      if (!humanRaw.isNullOrBlank()) humanStyle = humanRaw != "0" && humanRaw != "false"

      state = nextState
      undoStack.clear()
      openingName = OpeningBook.detectOpeningName(state)
      lastHint = null
      lastAiInfo = null
      version++
      aiThinking.set(false)
      return 200 to buildStateJsonLocked().toString()
    }
  }

  fun updateSettings(
    queryParams: Map<String, String> = emptyMap(),
    bodyParams: Map<String, String> = emptyMap(),
  ): Pair<Int, String> {
    val diffRaw = bodyParams["difficulty"] ?: queryParams["difficulty"]
    val eloRaw =
      bodyParams["targetElo"]
        ?: bodyParams["aiElo"]
        ?: bodyParams["elo"]
        ?: queryParams["targetElo"]
        ?: queryParams["aiElo"]
        ?: queryParams["elo"]
    val bookRaw = bodyParams["useBook"] ?: queryParams["useBook"]
    val humanRaw = bodyParams["humanStyle"] ?: queryParams["humanStyle"]
    synchronized(lock) {
      val parsedElo = eloRaw?.trim()?.toIntOrNull()
      if (parsedElo != null) {
        targetElo = parsedElo.coerceIn(ChessStrengthProfile.MIN_ELO, ChessStrengthProfile.MAX_ELO)
        difficulty = ChessDifficulty.fromTargetElo(targetElo)
      } else if (!diffRaw.isNullOrBlank()) {
        difficulty = ChessDifficulty.fromId(diffRaw)
        targetElo = difficulty.approxElo
      }
      if (!bookRaw.isNullOrBlank()) useOpeningBook = bookRaw != "0" && bookRaw != "false"
      if (!humanRaw.isNullOrBlank()) humanStyle = humanRaw != "0" && humanRaw != "false"
      version++
      return 200 to buildStateJsonLocked().toString()
    }
  }

  fun applyPlayerMove(
    queryParams: Map<String, String> = emptyMap(),
    bodyParams: Map<String, String> = emptyMap(),
  ): Pair<Int, String> {
    val fromAlg = (bodyParams["from"] ?: queryParams["from"])?.trim().orEmpty()
    val toAlg = (bodyParams["to"] ?: queryParams["to"])?.trim().orEmpty()
    val promoRaw = (bodyParams["promotion"] ?: queryParams["promotion"])?.trim()

    if (ChessEngine.algebraicToSquare(fromAlg) == null || ChessEngine.algebraicToSquare(toAlg) == null) {
      return 400 to """{"ok":false,"error":"Invalid 'from' or 'to' square notation"}"""
    }
    if (!promoRaw.isNullOrEmpty() && ChessEngine.parsePromotion(promoRaw) == null) {
      return 400 to """{"ok":false,"error":"Invalid promotion piece (use q, r, b, or n)"}"""
    }

    synchronized(lock) {
      if (isTerminal(state.status)) {
        return 400 to """{"ok":false,"error":"Game has already ended"}"""
      }
      if (mode == WebChessMode.AI && state.turn != playerColor) {
        return 409 to """{"ok":false,"error":"Wait for AI turn to finish"}"""
      }
      val move = ChessEngine.findLegalMoveBySquares(state, fromAlg, toAlg, promoRaw)
        ?: return 400 to """{"ok":false,"error":"Illegal chess move: $fromAlg to $toAlg"}"""

      val prevState = state
      val nextRaw = ChessEngine.applyMove(prevState, move)
      val detectedOpening = OpeningBook.detectOpeningName(nextRaw)
      val nextState = nextRaw.copy(openingName = detectedOpening)

      undoStack.addLast(prevState)
      if (undoStack.size > 400) undoStack.removeFirst()
      state = nextState
      openingName = detectedOpening
      lastHint = null
      lastAiInfo = null
      version++
      return 200 to buildStateJsonLocked().toString()
    }
  }

  fun triggerAiMove(
    queryParams: Map<String, String> = emptyMap(),
    bodyParams: Map<String, String> = emptyMap(),
  ): Pair<Int, String> {
    val snapshot: ChessState
    val snapshotFen: String
    val snapshotVersion: Long
    val snapshotTargetElo: Int
    val snapshotMode: WebChessMode
    val snapshotUseBook: Boolean
    val snapshotHumanStyle: Boolean

    val bookOverride = bodyParams["useBook"] ?: queryParams["useBook"]
    val humanOverride = bodyParams["humanStyle"] ?: queryParams["humanStyle"]
    val eloOverride =
      (bodyParams["targetElo"]
        ?: bodyParams["aiElo"]
        ?: bodyParams["elo"]
        ?: queryParams["targetElo"]
        ?: queryParams["aiElo"]
        ?: queryParams["elo"])?.trim()?.toIntOrNull()
    val expectedReqVersion = (bodyParams["version"] ?: queryParams["version"])?.trim()?.toLongOrNull()

    synchronized(lock) {
      if (expectedReqVersion != null && expectedReqVersion != version) {
        val obj = buildStateJsonLocked()
        obj.put("stale", true)
        return 200 to obj.toString()
      }
      if (isTerminal(state.status)) {
        return 400 to """{"ok":false,"error":"Game has already ended"}"""
      }
      if (mode != WebChessMode.AI) {
        return 400 to """{"ok":false,"error":"AI move is only available in AI mode"}"""
      }
      if (!bookOverride.isNullOrBlank()) useOpeningBook = bookOverride != "0" && bookOverride != "false"
      if (!humanOverride.isNullOrBlank()) humanStyle = humanOverride != "0" && humanOverride != "false"
      if (eloOverride != null) {
        targetElo = eloOverride.coerceIn(ChessStrengthProfile.MIN_ELO, ChessStrengthProfile.MAX_ELO)
        difficulty = ChessDifficulty.fromTargetElo(targetElo)
      }
      snapshot = state
      snapshotFen = ChessEngine.toFen(snapshot)
      snapshotVersion = version
      snapshotTargetElo = targetElo
      snapshotMode = mode
      snapshotUseBook = useOpeningBook
      snapshotHumanStyle = humanStyle
    }

    if (!aiThinking.compareAndSet(false, true)) {
      synchronized(lock) {
        val obj = buildStateJsonLocked()
        obj.put("ok", false)
        obj.put("error", "AI is already thinking")
        return 409 to obj.toString()
      }
    }

    try {
      val searchStartMs = System.currentTimeMillis()
      val result =
        ChessEngine.searchBestMove(
          state = snapshot,
          targetElo = snapshotTargetElo,
          allowBook = snapshotUseBook,
          humanStyle = snapshotHumanStyle,
          isCancelled = {
            synchronized(lock) {
              version != snapshotVersion || mode != snapshotMode
            }
          },
        )
      val searchElapsedMs = (System.currentTimeMillis() - searchStartMs).coerceAtLeast(0L)
      val complexity = ChessThinkingPacer.classifyComplexity(snapshot, result)
      val targetThinkMs = ChessThinkingPacer.sampleTargetDurationMs(complexity)
      val pacingHintMs = ChessThinkingPacer.remainingDelayMs(targetThinkMs, searchElapsedMs)
      synchronized(lock) {
        if (version != snapshotVersion || mode != snapshotMode || ChessEngine.toFen(state) != snapshotFen) {
          val obj = buildStateJsonLocked()
          obj.put("stale", true)
          return 200 to obj.toString()
        }
        if (result == null) {
          return 400 to """{"ok":false,"error":"No legal moves available"}"""
        }
        val nextRaw = ChessEngine.applyMove(snapshot, result.move)
        val detectedOpening = OpeningBook.detectOpeningName(nextRaw)
        val nextState = nextRaw.copy(openingName = detectedOpening)
        undoStack.addLast(snapshot)
        if (undoStack.size > 400) undoStack.removeFirst()
        state = nextState
        openingName = detectedOpening
        lastHint = null
        lastAiInfo = "${result.san} (${result.reason})"
        version++
        aiThinking.set(false)
        val obj = buildStateJsonLocked()
        obj.put("aiMoveSan", result.san)
        obj.put("aiReason", result.reason)
        obj.put("aiDepth", result.depthReached)
        obj.put("isBook", result.isBook)
        obj.put("aiComplexity", complexity.name.lowercase())
        obj.put("aiTargetThinkMs", targetThinkMs)
        obj.put("aiPacingHintMs", pacingHintMs)
        result.diagnostics?.let { diag ->
          val dObj = JSONObject()
          dObj.put("targetElo", diag.targetElo)
          dObj.put("depthReached", diag.depthReached)
          dObj.put("nodesSearched", diag.nodesSearched)
          dObj.put("elapsedMs", diag.elapsedMs)
          dObj.put("cutoffReason", diag.cutoffReason)
          obj.put("aiDiagnostics", dObj)
        }
        return 200 to obj.toString()
      }
    } finally {
      aiThinking.set(false)
    }
  }

  fun undoMove(): Pair<Int, String> {
    synchronized(lock) {
      if (undoStack.isEmpty()) {
        return 400 to """{"ok":false,"error":"No moves to undo"}"""
      }
      val steps =
        if (mode == WebChessMode.AI && state.turn == playerColor && undoStack.size >= 2) 2 else 1
      var restored = state
      repeat(steps) {
        if (undoStack.isNotEmpty()) {
          restored = undoStack.removeLast()
        }
      }
      val detectedOpening = OpeningBook.detectOpeningName(restored)
      state = restored.copy(openingName = detectedOpening)
      openingName = detectedOpening
      lastHint = null
      lastAiInfo = null
      version++
      aiThinking.set(false)
      return 200 to buildStateJsonLocked().toString()
    }
  }

  fun requestHint(): Pair<Int, String> {
    val snapshot: ChessState
    val snapshotVersion: Long
    synchronized(lock) {
      if (isTerminal(state.status)) {
        return 400 to """{"ok":false,"error":"Game has already ended"}"""
      }
      snapshot = state
      snapshotVersion = version
    }

    val hintResult = ChessEngine.computeHint(snapshot)
      ?: return 400 to """{"ok":false,"error":"No legal moves available"}"""

    val hintObj =
      ChessHintSnapshot(
        from = hintResult.move.from.toAlgebraic(),
        to = hintResult.move.to.toAlgebraic(),
        promotion = hintResult.move.promotion?.name?.lowercase(),
        san = hintResult.san,
        scoreCp = hintResult.scoreCp,
        isBook = hintResult.isBook,
        reason = hintResult.reason,
      )

    synchronized(lock) {
      val json = buildStateJsonLocked()
      if (version == snapshotVersion) {
        lastHint = hintObj
        json.put("hint", hintToJson(hintObj))
      } else {
        json.put("stale", true)
      }
      return 200 to json.toString()
    }
  }

  fun resignGame(
    queryParams: Map<String, String> = emptyMap(),
    bodyParams: Map<String, String> = emptyMap(),
  ): Pair<Int, String> {
    synchronized(lock) {
      if (isTerminal(state.status)) {
        return 400 to """{"ok":false,"error":"Game has already ended"}"""
      }
      val sideRaw = (bodyParams["side"] ?: queryParams["side"])?.trim()?.lowercase()
      val resigning =
        when {
          sideRaw == "b" || sideRaw == "black" -> ChessColor.BLACK
          sideRaw == "w" || sideRaw == "white" -> ChessColor.WHITE
          mode == WebChessMode.AI -> playerColor
          else -> state.turn
        }
      val winner = resigning.opposite()
      state = state.copy(
        status = ChessGameStatus.CHECKMATE,
        winner = winner,
        drawReason = "${if (resigning == ChessColor.WHITE) "White" else "Black"} resigned",
      )
      lastHint = null
      lastAiInfo = "${if (resigning == ChessColor.WHITE) "White" else "Black"} resigned"
      version++
      aiThinking.set(false)
      val obj = buildStateJsonLocked()
      obj.put("resigned", true)
      return 200 to obj.toString()
    }
  }

  fun drawGame(): Pair<Int, String> {
    synchronized(lock) {
      if (isTerminal(state.status)) {
        return 400 to """{"ok":false,"error":"Game has already ended"}"""
      }
      if (mode == WebChessMode.AI) {
        return 400 to """{"ok":false,"error":"Agreed draw is only available in Pass & Play or LAN mode"}"""
      }
      state = state.copy(
        status = ChessGameStatus.DRAW,
        winner = null,
        drawReason = "Draw by agreement",
      )
      lastHint = null
      lastAiInfo = "Draw agreed"
      version++
      aiThinking.set(false)
      return 200 to buildStateJsonLocked().toString()
    }
  }

  private fun isTerminal(status: ChessGameStatus): Boolean =
    status == ChessGameStatus.CHECKMATE ||
      status == ChessGameStatus.STALEMATE ||
      status == ChessGameStatus.DRAW

  private fun buildStateJsonLocked(): JSONObject {
    val cur = state
    val obj = JSONObject()
    obj.put("ok", true)
    obj.put("version", version)
    obj.put("mode", mode.id)
    obj.put("playerColor", if (playerColor == ChessColor.WHITE) "w" else "b")
    obj.put("difficulty", difficulty.id)
    obj.put("targetElo", targetElo)
    obj.put("targetEloBand", difficulty.label)
    obj.put("targetEloIsEstimate", true)
    obj.put("useBook", useOpeningBook)
    obj.put("humanStyle", humanStyle)
    obj.put("fen", ChessEngine.toFen(cur))
    obj.put("turn", cur.turn.fenChar().toString())
    obj.put(
      "status",
      when (cur.status) {
        ChessGameStatus.PLAYING -> "playing"
        ChessGameStatus.CHECK -> "check"
        ChessGameStatus.CHECKMATE -> "checkmate"
        ChessGameStatus.STALEMATE -> "stalemate"
        ChessGameStatus.DRAW -> "draw"
      },
    )
    obj.put("drawReason", cur.drawReason ?: JSONObject.NULL)
    obj.put("winner", cur.winner?.fenChar()?.toString() ?: JSONObject.NULL)
    obj.put("inCheck", cur.status == ChessGameStatus.CHECK || cur.status == ChessGameStatus.CHECKMATE)
    val checkSq =
      if (cur.status == ChessGameStatus.CHECK || cur.status == ChessGameStatus.CHECKMATE) {
        ChessEngine.findKing(cur.board, cur.turn)?.toAlgebraic()
      } else {
        null
      }
    obj.put("checkSquare", checkSq ?: JSONObject.NULL)
    obj.put("openingName", openingName)
    obj.put("thinking", aiThinking.get())
    obj.put("canUndo", undoStack.isNotEmpty())
    obj.put("fullmoveNumber", cur.fullmoveNumber)
    obj.put("halfmoveClock", cur.halfmoveClock)
    obj.put("lastAiInfo", lastAiInfo ?: JSONObject.NULL)

    // Board rows (8 strings of 8 chars for fast ES5 DOM rendering without FEN parsing edge cases)
    val rowsArr = JSONArray()
    for (r in 0..7) {
      val sb = StringBuilder(8)
      for (c in 0..7) {
        val p = cur.board[r][c]
        sb.append(p?.type?.fenChar(p.color) ?: '.')
      }
      rowsArr.put(sb.toString())
    }
    obj.put("rows", rowsArr)

    // Material balance in standard points (P=1, N=3, B=3, R=5, Q=9)
    val whitePts = sumPoints(cur, ChessColor.WHITE)
    val blackPts = sumPoints(cur, ChessColor.BLACK)
    obj.put("materialBalance", whitePts - blackPts)
    obj.put("materialBalanceCp", ChessEngine.materialBalanceCp(cur))

    val capWhiteArr = JSONArray()
    for (p in cur.capturedByWhite.sortedByDescending { it.type.materialValue }) {
      capWhiteArr.put(p.type.fenChar(p.color).toString())
    }
    obj.put("capturedByWhite", capWhiteArr)

    val capBlackArr = JSONArray()
    for (p in cur.capturedByBlack.sortedByDescending { it.type.materialValue }) {
      capBlackArr.put(p.type.fenChar(p.color).toString())
    }
    obj.put("capturedByBlack", capBlackArr)

    val lm = cur.lastMove
    if (lm != null) {
      val lmObj = JSONObject()
      lmObj.put("from", lm.from.toAlgebraic())
      lmObj.put("to", lm.to.toAlgebraic())
      lmObj.put("uci", lm.toUci())
      lmObj.put("san", cur.moveHistorySan.lastOrNull() ?: lm.toUci())
      obj.put("lastMove", lmObj)
    } else {
      obj.put("lastMove", JSONObject.NULL)
    }

    // Group legal moves by origin square AND list SAN history
    val legalBySquare = JSONObject()
    val legalMoves = ChessEngine.legalMoves(cur)
    val grouped = HashMap<String, JSONArray>()
    for (m in legalMoves) {
      val fromAlg = m.from.toAlgebraic()
      val arr = grouped.getOrPut(fromAlg) { JSONArray() }
      val mObj = JSONObject()
      mObj.put("to", m.to.toAlgebraic())
      mObj.put("promo", m.promotion?.fenUpperChar?.lowercase() ?: JSONObject.NULL)
      mObj.put("uci", m.toUci())
      arr.put(mObj)
    }
    for ((k, arr) in grouped) {
      legalBySquare.put(k, arr)
    }
    obj.put("legalMoves", legalBySquare)

    val sanArr = JSONArray()
    for (san in cur.moveHistorySan) {
      sanArr.put(san)
    }
    obj.put("moveHistorySan", sanArr)

    val hint = lastHint
    if (hint != null) {
      obj.put("hint", hintToJson(hint))
    } else {
      obj.put("hint", JSONObject.NULL)
    }
    return obj
  }

  private fun hintToJson(hint: ChessHintSnapshot): JSONObject =
    JSONObject().apply {
      put("from", hint.from)
      put("to", hint.to)
      put("promotion", hint.promotion ?: JSONObject.NULL)
      put("san", hint.san)
      put("scoreCp", hint.scoreCp)
      put("isBook", hint.isBook)
      put("reason", hint.reason)
    }

  private fun sumPoints(state: ChessState, color: ChessColor): Int {
    var total = 0
    for (r in 0..7) {
      for (c in 0..7) {
        val p = state.board[r][c] ?: continue
        if (p.color != color) continue
        total +=
          when (p.type) {
            ChessPieceType.PAWN -> 1
            ChessPieceType.KNIGHT, ChessPieceType.BISHOP -> 3
            ChessPieceType.ROOK -> 5
            ChessPieceType.QUEEN -> 9
            ChessPieceType.KING -> 0
          }
      }
    }
    return total
  }
}

object ChessGameSession : ChessGameManager()
