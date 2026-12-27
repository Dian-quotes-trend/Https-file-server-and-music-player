package com.example.ui.hub

import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.lanfilebox.hub.ChessColor
import com.example.lanfilebox.hub.ChessColorChoice
import com.example.lanfilebox.hub.ChessEngine
import com.example.lanfilebox.hub.ChessGameMode
import com.example.lanfilebox.hub.ChessGameStatus
import com.example.lanfilebox.hub.ChessMove
import com.example.lanfilebox.hub.ChessPiece
import com.example.lanfilebox.hub.ChessPieceType
import com.example.lanfilebox.hub.ChessPreferences
import com.example.lanfilebox.hub.ChessSearchResult
import com.example.lanfilebox.hub.ChessSquare
import com.example.lanfilebox.hub.ChessState
import com.example.lanfilebox.hub.OpeningBook
import java.util.Locale
import kotlin.random.Random
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun ServerHubChessScreen(
  onBackToHub: () -> Unit,
) {
  val context = LocalContext.current
  val view = LocalView.current
  val coroutineScope = rememberCoroutineScope()
  val chessPrefs = remember(context) { ChessPreferences(context) }

  var settings by remember { mutableStateOf(chessPrefs.load()) }
  var mode by remember { mutableStateOf(ChessGameMode.VS_AI) }
  var humanColor by remember {
    mutableStateOf(resolveHumanColor(settings.colorChoice))
  }
  var isFlipped by remember {
    mutableStateOf(settings.autoFlipBlack && humanColor == ChessColor.BLACK)
  }
  var gameState by remember { mutableStateOf(ChessEngine.initialState()) }
  var history by remember { mutableStateOf(listOf<ChessState>()) }
  var selectedSquare by remember { mutableStateOf<ChessSquare?>(null) }
  var legalTargets by remember { mutableStateOf(emptyList<ChessMove>()) }
  var pendingPromotion by remember { mutableStateOf<Pair<ChessSquare, ChessSquare>?>(null) }
  var isAiThinking by remember { mutableStateOf(false) }
  var activeHint by remember { mutableStateOf<ChessSearchResult?>(null) }
  var lastAiSummary by remember { mutableStateOf<String?>(null) }
  var showSettingsSheet by remember { mutableStateOf(false) }

  var whiteClockSec by remember { mutableIntStateOf(settings.timeControl.initialSeconds) }
  var blackClockSec by remember { mutableIntStateOf(settings.timeControl.initialSeconds) }
  var flaggedWinner by remember { mutableStateOf<ChessColor?>(null) }

  var wins by remember { mutableIntStateOf(chessPrefs.getWins()) }
  var losses by remember { mutableIntStateOf(chessPrefs.getLosses()) }
  var draws by remember { mutableIntStateOf(chessPrefs.getDraws()) }
  var resultRecorded by remember { mutableStateOf(false) }
  var showEndGameDialog by remember { mutableStateOf(false) }

  BackHandler {
    if (showSettingsSheet) {
      showSettingsSheet = false
    } else if (showEndGameDialog) {
      showEndGameDialog = false
    } else {
      onBackToHub()
    }
  }

  fun performMoveHaptic() {
    if (settings.moveHaptics) {
      runCatching { view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP) }
    }
  }

  val isGameEnded =
    flaggedWinner != null ||
      gameState.status == ChessGameStatus.CHECKMATE ||
      gameState.status == ChessGameStatus.STALEMATE ||
      gameState.status == ChessGameStatus.DRAW

  LaunchedEffect(isGameEnded) {
    if (isGameEnded && !resultRecorded) {
      resultRecorded = true
      val outcome = when {
        flaggedWinner != null -> if (flaggedWinner == humanColor) "win" else "loss"
        gameState.status == ChessGameStatus.CHECKMATE -> if (gameState.winner == humanColor) "win" else "loss"
        else -> "draw"
      }
      chessPrefs.recordResult(outcome)
      wins = chessPrefs.getWins()
      losses = chessPrefs.getLosses()
      draws = chessPrefs.getDraws()
      showEndGameDialog = true
    }
  }

  fun resetGame(
    newMode: ChessGameMode = mode,
    overrideSettings: com.example.lanfilebox.hub.ChessAppSettings = settings,
  ) {
    mode = newMode
    val resolvedColor =
      if (newMode == ChessGameMode.VS_AI) resolveHumanColor(overrideSettings.colorChoice)
      else ChessColor.WHITE
    humanColor = resolvedColor
    isFlipped = newMode == ChessGameMode.VS_AI && overrideSettings.autoFlipBlack && resolvedColor == ChessColor.BLACK
    gameState = ChessEngine.initialState()
    history = emptyList()
    selectedSquare = null
    legalTargets = emptyList()
    pendingPromotion = null
    isAiThinking = false
    activeHint = null
    lastAiSummary = null
    whiteClockSec = overrideSettings.timeControl.initialSeconds
    blackClockSec = overrideSettings.timeControl.initialSeconds
    flaggedWinner = null
    resultRecorded = false
    showEndGameDialog = false
    wins = chessPrefs.getWins()
    losses = chessPrefs.getLosses()
    draws = chessPrefs.getDraws()
  }

  fun commitMove(move: ChessMove, aiSummary: String? = null) {
    val mover = gameState.turn
    history = history + gameState
    val nextRaw = ChessEngine.applyMove(gameState, move)
    val opening = OpeningBook.detectOpeningName(nextRaw)
    gameState = nextRaw.copy(openingName = opening)
    selectedSquare = null
    legalTargets = emptyList()
    activeHint = null
    if (aiSummary != null) {
      lastAiSummary = aiSummary
    }
    if (settings.timeControl.initialSeconds > 0 && settings.timeControl.incrementSeconds > 0) {
      if (mover == ChessColor.WHITE) {
        whiteClockSec += settings.timeControl.incrementSeconds
      } else {
        blackClockSec += settings.timeControl.incrementSeconds
      }
    }
    performMoveHaptic()
  }

  fun undoMove() {
    if (history.isEmpty() || isAiThinking) return
    val stepsBack = if (mode == ChessGameMode.VS_AI && gameState.turn == humanColor && history.size >= 2) 2 else 1
    val targetIdx = (history.size - stepsBack).coerceAtLeast(0)
    gameState = history[targetIdx]
    history = history.take(targetIdx)
    selectedSquare = null
    legalTargets = emptyList()
    activeHint = null
    flaggedWinner = null
  }



  // Live chess clock countdown when a timed game is active and at least 1 move has been made (or AI turn)
  LaunchedEffect(gameState.turn, gameState.uciHistory.size, settings.timeControl, isGameEnded) {
    val tc = settings.timeControl
    if (tc.initialSeconds <= 0 || isGameEnded) return@LaunchedEffect
    if (gameState.uciHistory.isEmpty() && !(mode == ChessGameMode.VS_AI && humanColor == ChessColor.BLACK)) {
      return@LaunchedEffect
    }
    while (!isGameEnded) {
      delay(1000L)
      if (gameState.turn == ChessColor.WHITE) {
        if (whiteClockSec > 0) whiteClockSec -= 1
        if (whiteClockSec <= 0) {
          flaggedWinner = ChessColor.BLACK
          break
        }
      } else {
        if (blackClockSec > 0) blackClockSec -= 1
        if (blackClockSec <= 0) {
          flaggedWinner = ChessColor.WHITE
          break
        }
      }
    }
  }

  // Trigger offline human-like AI reply whenever it is AI's turn
  LaunchedEffect(
    gameState,
    mode,
    humanColor,
    settings.difficulty,
    settings.useOpeningBook,
    settings.humanLikeStyle,
    settings.thinkingPaceEnabled,
    flaggedWinner,
  ) {
    val aiColor = humanColor.opposite()
    if (
      mode == ChessGameMode.VS_AI &&
        flaggedWinner == null &&
        gameState.turn == aiColor &&
        (gameState.status == ChessGameStatus.PLAYING || gameState.status == ChessGameStatus.CHECK)
    ) {
      isAiThinking = true
      val snapshot = gameState
      val activeSettings = settings
      try {
        val startedNs = System.nanoTime()
        val result =
          withContext(Dispatchers.Default) {
            ChessEngine.searchBestMove(
              state = snapshot,
              difficulty = activeSettings.difficulty,
              allowBook = activeSettings.useOpeningBook,
              humanStyle = activeSettings.humanLikeStyle,
            )
          }
        if (activeSettings.thinkingPaceEnabled) {
          val elapsedMs = (System.nanoTime() - startedNs) / 1_000_000L
          val minPauseMs =
            if (result?.isBook == true) 360L
            else if (snapshot.uciHistory.size < 8) 480L
            else 580L
          val remainingPause = minPauseMs - elapsedMs
          if (remainingPause > 30L) {
            delay(remainingPause)
          }
        }
        if (result != null && gameState === snapshot && flaggedWinner == null) {
          commitMove(result.move, aiSummary = "${result.san} \u2022 ${result.reason}")
        }
      } finally {
        isAiThinking = false
      }
    } else {
      isAiThinking = false
    }
  }

  fun handleSquareTap(square: ChessSquare) {
    if (isAiThinking || pendingPromotion != null || isGameEnded) return
    if (mode == ChessGameMode.VS_AI && gameState.turn != humanColor) return

    val currentSelected = selectedSquare
    val matchingMoves = legalTargets.filter { it.to == square }
    if (currentSelected != null && matchingMoves.isNotEmpty()) {
      if (ChessEngine.isPromotionMove(gameState, currentSelected, square)) {
        if (settings.autoQueen) {
          val queenMove =
            matchingMoves.firstOrNull { it.promotion == ChessPieceType.QUEEN } ?: matchingMoves.first()
          commitMove(queenMove)
        } else {
          pendingPromotion = currentSelected to square
        }
      } else {
        commitMove(matchingMoves.first())
      }
      return
    }

    val tappedPiece = gameState.pieceAt(square)
    if (tappedPiece != null && tappedPiece.color == gameState.turn) {
      if (selectedSquare == square) {
        selectedSquare = null
        legalTargets = emptyList()
      } else {
        selectedSquare = square
        legalTargets = ChessEngine.legalMovesForSquare(gameState, square)
      }
    } else {
      selectedSquare = null
      legalTargets = emptyList()
    }
  }

  val kingInCheckSquare =
    remember(gameState) {
      if (gameState.status == ChessGameStatus.CHECK || gameState.status == ChessGameStatus.CHECKMATE) {
        ChessEngine.findKing(gameState.board, gameState.turn)
      } else {
        null
      }
    }

  val statusText =
    when {
      flaggedWinner != null ->
        "Time Out \u2022 ${if (flaggedWinner == ChessColor.WHITE) "White" else "Black"} wins!"
      gameState.status == ChessGameStatus.CHECKMATE ->
        "Checkmate \u2022 ${if (gameState.winner == ChessColor.WHITE) "White" else "Black"} wins!"
      gameState.status == ChessGameStatus.STALEMATE -> "Stalemate \u2022 Draw"
      gameState.status == ChessGameStatus.DRAW ->
        "Draw \u2022 ${gameState.drawReason ?: "Game drawn"}"
      isAiThinking -> "${settings.difficulty.label} AI (${settings.difficulty.approxElo}) thinking\u2026"
      gameState.status == ChessGameStatus.CHECK ->
        "Check! ${if (gameState.turn == ChessColor.WHITE) "White" else "Black"} to move"
      gameState.turn == ChessColor.WHITE -> "White to move"
      else -> if (mode == ChessGameMode.VS_AI && humanColor != ChessColor.BLACK) "Black (AI) to move" else "Black to move"
    }

  val statusColor =
    when {
      flaggedWinner != null || gameState.status == ChessGameStatus.CHECKMATE -> MaterialTheme.colorScheme.tertiary
      gameState.status == ChessGameStatus.CHECK -> MaterialTheme.colorScheme.error
      gameState.status == ChessGameStatus.STALEMATE || gameState.status == ChessGameStatus.DRAW ->
        MaterialTheme.colorScheme.secondary
      isAiThinking -> MaterialTheme.colorScheme.secondary
      else -> MaterialTheme.colorScheme.primary
    }

  val boardTheme = settings.boardTheme
  val lightSq =
    if (boardTheme.usesAppThemeColors) MaterialTheme.colorScheme.surfaceVariant
    else Color(boardTheme.lightSquareHex)
  val darkSq =
    if (boardTheme.usesAppThemeColors) MaterialTheme.colorScheme.surface
    else Color(boardTheme.darkSquareHex)
  val lastLightSq = Color(boardTheme.lastLightHex)
  val lastDarkSq = Color(boardTheme.lastDarkHex)
  val frameBorderColor =
    if (boardTheme.usesAppThemeColors) MaterialTheme.colorScheme.outline
    else Color(boardTheme.frameBorderHex)

  val selectedBorder = MaterialTheme.colorScheme.primary
  val checkTint = MaterialTheme.colorScheme.error.copy(alpha = 0.62f)
  val targetDotColor =
    if (boardTheme.usesAppThemeColors) MaterialTheme.colorScheme.primary.copy(alpha = 0.78f)
    else Color(0xCC0284C7)
  val hintHighlightColor = Color(0xFF22C55E)
  val targetSquares = remember(legalTargets) { legalTargets.map { it.to }.toSet() }

  val topSideIsWhite = isFlipped
  val topCaptured = if (topSideIsWhite) gameState.capturedByWhite else gameState.capturedByBlack
  val botCaptured = if (topSideIsWhite) gameState.capturedByBlack else gameState.capturedByWhite
  val topLabel = if (topSideIsWhite) "White" else "Black"
  val botLabel = if (topSideIsWhite) "Black" else "White"
  val topClock = if (topSideIsWhite) whiteClockSec else blackClockSec
  val botClock = if (topSideIsWhite) blackClockSec else whiteClockSec
  val topClockActive = !isGameEnded && ((topSideIsWhite && gameState.turn == ChessColor.WHITE) || (!topSideIsWhite && gameState.turn == ChessColor.BLACK))
  val botClockActive = !isGameEnded && ((topSideIsWhite && gameState.turn == ChessColor.BLACK) || (!topSideIsWhite && gameState.turn == ChessColor.WHITE))

  Surface(
    modifier = Modifier.fillMaxSize().testTag("hub_chess_screen"),
    color = MaterialTheme.colorScheme.background,
  ) {
    Box(
      modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
      contentAlignment = Alignment.TopCenter,
    ) {
      Column(
        modifier =
          Modifier.widthIn(max = 580.dp)
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        // Header with Hint, Flip, Undo, Settings
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            IconButton(
              onClick = onBackToHub,
              modifier = Modifier.testTag("chess_back_button"),
            ) {
              Icon(
                imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                contentDescription = "Back to Server Hub",
                tint = MaterialTheme.colorScheme.onBackground,
              )
            }
            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
              Text(
                text = stringResource(R.string.chess_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Text(
                text = statusText,
                style = MaterialTheme.typography.labelSmall,
                color = statusColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag("chess_status_text"),
              )
            }
          }
          Row(horizontalArrangement = Arrangement.spacedBy(0.dp)) {
            IconButton(
              onClick = {
                if (isGameEnded || isAiThinking) return@IconButton
                val snap = gameState
                coroutineScope.launch {
                  val hint = withContext(Dispatchers.Default) { ChessEngine.computeHint(snap) }
                  if (gameState === snap) {
                    activeHint = hint
                  }
                }
              },
              enabled = !isGameEnded && !isAiThinking,
              modifier = Modifier.testTag("chess_hint_button"),
            ) {
              Icon(
                imageVector = Icons.Outlined.Lightbulb,
                contentDescription = stringResource(R.string.cd_chess_hint),
                tint = if (activeHint != null) hintHighlightColor else MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            IconButton(
              onClick = { isFlipped = !isFlipped },
              modifier = Modifier.testTag("chess_flip_button"),
            ) {
              Icon(
                imageVector = Icons.Outlined.SwapVert,
                contentDescription = stringResource(R.string.cd_chess_flip),
              )
            }
            IconButton(
              onClick = ::undoMove,
              enabled = history.isNotEmpty() && !isAiThinking,
              modifier = Modifier.testTag("chess_undo_button"),
            ) {
              Icon(
                imageVector = Icons.AutoMirrored.Outlined.Undo,
                contentDescription = "Undo move",
              )
            }
            IconButton(
              onClick = { showSettingsSheet = true },
              modifier = Modifier.testTag("chess_settings_button"),
            ) {
              Icon(
                imageVector = Icons.Outlined.Settings,
                contentDescription = stringResource(R.string.cd_chess_settings),
                tint = MaterialTheme.colorScheme.primary,
              )
            }
          }
        }

        // Mode switcher + Quick Settings Summary Chip
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          FilterChip(
            selected = mode == ChessGameMode.VS_AI,
            onClick = { resetGame(ChessGameMode.VS_AI) },
            label = { Text("vs ${settings.difficulty.label}") },
            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("chess_mode_ai"),
            colors =
              FilterChipDefaults.filterChipColors(
                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                selectedLabelColor = MaterialTheme.colorScheme.primary,
              ),
          )
          FilterChip(
            selected = mode == ChessGameMode.PASS_AND_PLAY,
            onClick = { resetGame(ChessGameMode.PASS_AND_PLAY) },
            label = { Text("Pass & Play") },
            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("chess_mode_pvp"),
            colors =
              FilterChipDefaults.filterChipColors(
                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                selectedLabelColor = MaterialTheme.colorScheme.primary,
              ),
          )
          Surface(
            modifier =
              Modifier.heightIn(min = 48.dp)
                .clip(RoundedCornerShape(10.dp))
                .clickable { showSettingsSheet = true }
                .testTag("chess_quick_settings_pill"),
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
          ) {
            Box(
              modifier = Modifier.padding(horizontal = 10.dp),
              contentAlignment = Alignment.Center,
            ) {
              Text(
                text =
                  if (mode == ChessGameMode.VS_AI) "${settings.difficulty.approxElo}"
                  else boardTheme.label.substringBefore(" ("),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
              )
            }
          }
        }

        // Opening Name / Hint / AI explanation strip
        if (settings.showOpeningAndEval) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Surface(
              shape = RoundedCornerShape(999.dp),
              color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
              border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
              modifier = Modifier.weight(1f).testTag("chess_opening_pill"),
            ) {
              Text(
                text = gameState.openingName.ifBlank { "Starting Position" },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
              )
            }
            if (lastAiSummary != null) {
              Spacer(modifier = Modifier.width(8.dp))
              Text(
                text = lastAiSummary.orEmpty(),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
              )
            }
          }
        }

        AnimatedVisibility(visible = activeHint != null) {
          activeHint?.let { hint ->
            Surface(
              modifier = Modifier.fillMaxWidth().testTag("chess_hint_banner"),
              shape = RoundedCornerShape(10.dp),
              color = Color(0xFF0F291E),
              border = BorderStroke(1.dp, hintHighlightColor.copy(alpha = 0.65f)),
            ) {
              Text(
                text = "Hint: ${hint.san} (${hint.move.from.toAlgebraic()}\u2192${hint.move.to.toAlgebraic()}) \u2014 ${hint.reason}",
                style = MaterialTheme.typography.labelMedium,
                color = Color(0xFFDCFCE7),
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
              )
            }
          }
        }

        // Top captured pieces + optional clock
        CapturedPiecesStrip(
          label = topLabel,
          symbols = topCaptured.joinToString(" ") { it.symbol },
          clockSeconds = if (settings.timeControl.initialSeconds > 0) topClock else null,
          clockActive = topClockActive,
          clockTag = "chess_top_clock",
        )

        // 8x8 Chess Board with optional Coordinate References (1–8 & a–h)
        Surface(
          shape = RoundedCornerShape(14.dp),
          border = BorderStroke(2.dp, frameBorderColor),
          color =
            if (boardTheme.usesAppThemeColors) MaterialTheme.colorScheme.surface
            else Color(boardTheme.frameBorderHex).copy(alpha = 0.25f),
          modifier = Modifier.fillMaxWidth().testTag("chess_board"),
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(if (settings.showCoordinates) 6.dp else 0.dp),
          ) {
            for (dr in 0..7) {
              val r = if (isFlipped) 7 - dr else dr
              val rankLabel = (8 - r).toString()
              Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                if (settings.showCoordinates) {
                  Text(
                    text = rankLabel,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.width(18.dp).testTag("chess_rank_$rankLabel"),
                  )
                }
                for (dc in 0..7) {
                  val c = if (isFlipped) 7 - dc else dc
                  val sq = ChessSquare(r, c)
                  val piece = gameState.board[r][c]
                  val isLight = (r + c) % 2 == 0
                  val isSelected = selectedSquare == sq
                  val isTarget = settings.showLegalMoves && (sq in targetSquares)
                  val isLastMove =
                    settings.highlightLastMove &&
                      gameState.lastMove?.let { it.from == sq || it.to == sq } == true
                  val isCheckedKing = settings.highlightCheck && (kingInCheckSquare == sq)
                  val isHintSquare =
                    activeHint?.move?.let { it.from == sq || it.to == sq } == true

                  val bgColor =
                    when {
                      isCheckedKing -> checkTint
                      isSelected -> selectedBorder.copy(alpha = 0.48f)
                      isLastMove -> if (isLight) lastLightSq else lastDarkSq
                      isLight -> lightSq
                      else -> darkSq
                    }

                  Box(
                    modifier =
                      Modifier.weight(1f)
                        .aspectRatio(1f)
                        .background(bgColor)
                        .then(
                          when {
                            isSelected -> Modifier.border(2.dp, selectedBorder)
                            isHintSquare -> Modifier.border(2.dp, hintHighlightColor)
                            else -> Modifier
                          }
                        )
                        .clickable { handleSquareTap(sq) }
                        .testTag("chess_sq_${r}_${c}"),
                    contentAlignment = Alignment.Center,
                  ) {
                    if (piece != null) {
                      ChessBoardPieceGlyph(
                        piece = piece,
                        useThemeAdaptiveStyle = boardTheme.usesAppThemeColors,
                      )
                    }
                    if (isTarget) {
                      if (piece != null) {
                        Box(
                          modifier =
                            Modifier.fillMaxSize()
                              .padding(3.dp)
                              .border(2.5.dp, targetDotColor, CircleShape),
                        )
                      } else {
                        Box(
                          modifier =
                            Modifier.size(11.dp)
                              .clip(CircleShape)
                              .background(targetDotColor),
                        )
                      }
                    }
                  }
                }
              }
            }

            if (settings.showCoordinates) {
              Row(
                modifier = Modifier.fillMaxWidth().padding(top = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Spacer(modifier = Modifier.width(18.dp))
                for (dc in 0..7) {
                  val c = if (isFlipped) 7 - dc else dc
                  val fileLabel = ('a'.code + c).toChar().toString()
                  Text(
                    text = fileLabel,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f).testTag("chess_file_$fileLabel"),
                  )
                }
              }
            }
          }
        }

        // Bottom captured pieces + optional clock
        CapturedPiecesStrip(
          label = botLabel,
          symbols = botCaptured.joinToString(" ") { it.symbol },
          clockSeconds = if (settings.timeControl.initialSeconds > 0) botClock else null,
          clockActive = botClockActive,
          clockTag = "chess_bottom_clock",
        )

        // Move History strip (SAN)
        if (gameState.moveHistorySan.isNotEmpty()) {
          Surface(
            modifier = Modifier.fillMaxWidth().testTag("chess_move_history"),
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
          ) {
            Row(
              modifier =
                Modifier.fillMaxWidth()
                  .horizontalScroll(rememberScrollState())
                  .padding(horizontal = 10.dp, vertical = 7.dp),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              val hist = gameState.moveHistorySan
              for (i in hist.indices step 2) {
                val moveNum = i / 2 + 1
                val wSan = hist[i]
                val bSan = hist.getOrNull(i + 1)
                val pairText = if (bSan != null) "$moveNum. $wSan $bSan" else "$moveNum. $wSan"
                Text(
                  text = pairText,
                  style = MaterialTheme.typography.labelSmall,
                  fontFamily = FontFamily.Monospace,
                  color =
                    if (i + 1 >= hist.lastIndex) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                  fontWeight = if (i + 1 >= hist.lastIndex) FontWeight.Bold else FontWeight.Normal,
                )
              }
            }
          }
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          OutlinedButton(
            onClick = { resetGame() },
            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("chess_new_game_button"),
            shape = RoundedCornerShape(12.dp),
          ) {
            Icon(imageVector = Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("New Game")
          }
          OutlinedButton(
            onClick = { showSettingsSheet = true },
            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("chess_open_settings_button"),
            shape = RoundedCornerShape(12.dp),
          ) {
            Icon(imageVector = Icons.Outlined.Settings, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Settings")
          }
        }
      }
    }
  }

  if (showSettingsSheet) {
    ServerHubChessSettingsSheet(
      settings = settings,
      onUpdateSettings = { updated, restartNeeded ->
        settings = updated
        chessPrefs.save(updated)
        if (restartNeeded) {
          resetGame(mode, updated)
        } else {
          // Live orientation update when toggling auto-flip
          if (mode == ChessGameMode.VS_AI && humanColor == ChessColor.BLACK) {
            isFlipped = updated.autoFlipBlack
          }
        }
      },
      onDismiss = { showSettingsSheet = false },
    )
  }

  if (showEndGameDialog) {
    val totalGames = wins + losses + draws
    val winRate = if (totalGames > 0) (wins * 100) / totalGames else 0
    val outcomeTitle = when {
      flaggedWinner != null -> if (flaggedWinner == humanColor) "Victory by Time Out!" else "Time Out Defeat"
      gameState.status == ChessGameStatus.CHECKMATE -> if (gameState.winner == humanColor) "Checkmate Victory!" else "Checkmate Defeat"
      else -> "Game Drawn"
    }
    AlertDialog(
      onDismissRequest = { showEndGameDialog = false },
      title = { Text(outcomeTitle, fontWeight = FontWeight.Bold) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text("Opening: ${gameState.openingName}")
          Text("Total Moves: ${gameState.fullmoveNumber}")
          androidx.compose.material3.HorizontalDivider()
          Text("Match Record: ${wins} Wins \u2022 ${losses} Losses \u2022 ${draws} Draws ($winRate% Win Rate)", fontWeight = FontWeight.SemiBold)
        }
      },
      confirmButton = {
        TextButton(
          onClick = {
            showEndGameDialog = false
            resetGame()
          },
          modifier = Modifier.heightIn(min = 48.dp).testTag("chess_endgame_new_game"),
        ) {
          Text("New Game")
        }
      },
      dismissButton = {
        TextButton(
          onClick = { showEndGameDialog = false },
          modifier = Modifier.heightIn(min = 48.dp).testTag("chess_endgame_review"),
        ) {
          Text("Review Board")
        }
      },
    )
  }

  val promo = pendingPromotion
  if (promo != null) {
    AlertDialog(
      onDismissRequest = { pendingPromotion = null },
      title = { Text("Promote Pawn") },
      text = {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
          listOf(
            ChessPieceType.QUEEN to "Queen",
            ChessPieceType.ROOK to "Rook",
            ChessPieceType.BISHOP to "Bishop",
            ChessPieceType.KNIGHT to "Knight",
          ).forEach { (type, label) ->
            TextButton(
              onClick = {
                pendingPromotion = null
                commitMove(ChessMove(promo.first, promo.second, promotion = type))
              },
              modifier = Modifier.heightIn(min = 48.dp).testTag("chess_promo_${label.lowercase()}"),
            ) {
              Text(label, fontWeight = FontWeight.Bold)
            }
          }
        }
      },
      confirmButton = {},
      dismissButton = {
        TextButton(onClick = { pendingPromotion = null }) {
          Text("Cancel")
        }
      },
    )
  }
}

@Composable
private fun ChessBoardPieceGlyph(
  piece: ChessPiece,
  useThemeAdaptiveStyle: Boolean,
) {
  if (useThemeAdaptiveStyle) {
    Text(
      text = piece.symbol,
      fontSize = 25.sp,
      textAlign = TextAlign.Center,
      color =
        if (piece.color == ChessColor.WHITE) MaterialTheme.colorScheme.onBackground
        else MaterialTheme.colorScheme.secondary,
    )
  } else {
    // Solid crisp piece silhouettes with contrast shadows for wood/green/blue chessboards
    val solidGlyph = ChessPiece(piece.type, ChessColor.BLACK).symbol + "\uFE0E"
    val pieceColor = if (piece.color == ChessColor.WHITE) Color(0xFFFFFDF5) else Color(0xFF151821)
    val shadowColor = if (piece.color == ChessColor.WHITE) Color(0xCC000000) else Color(0x55FFFFFF)
    Text(
      text = solidGlyph,
      fontSize = 26.sp,
      textAlign = TextAlign.Center,
      style =
        TextStyle(
          color = pieceColor,
          shadow = Shadow(color = shadowColor, offset = Offset(0f, 1.5f), blurRadius = 3f),
        ),
    )
  }
}

@Composable
private fun CapturedPiecesStrip(
  label: String,
  symbols: String,
  clockSeconds: Int? = null,
  clockActive: Boolean = false,
  clockTag: String = "",
) {
  Surface(
    modifier = Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(10.dp),
    color = MaterialTheme.colorScheme.surface,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 7.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Text(
        text = symbols.ifBlank { "\u2014" },
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f),
      )
      if (clockSeconds != null) {
        Surface(
          shape = RoundedCornerShape(8.dp),
          color =
            if (clockActive) MaterialTheme.colorScheme.primaryContainer
            else MaterialTheme.colorScheme.surfaceContainerHigh,
          border =
            BorderStroke(
              1.dp,
              if (clockActive) MaterialTheme.colorScheme.primary
              else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
            ),
          modifier = if (clockTag.isNotBlank()) Modifier.testTag(clockTag) else Modifier,
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Icon(
              imageVector = Icons.Outlined.Timer,
              contentDescription = null,
              tint = if (clockActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.size(13.dp),
            )
            Text(
              text = formatClock(clockSeconds),
              style = MaterialTheme.typography.labelMedium,
              fontFamily = FontFamily.Monospace,
              fontWeight = FontWeight.Bold,
              color = if (clockActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            )
          }
        }
      }
    }
  }
}

private fun resolveHumanColor(choice: ChessColorChoice): ChessColor =
  when (choice) {
    ChessColorChoice.WHITE -> ChessColor.WHITE
    ChessColorChoice.BLACK -> ChessColor.BLACK
    ChessColorChoice.RANDOM -> if (Random.nextBoolean()) ChessColor.WHITE else ChessColor.BLACK
  }

private fun formatClock(totalSeconds: Int): String {
  val safe = totalSeconds.coerceAtLeast(0)
  val mins = safe / 60
  val secs = safe % 60
  return String.format(Locale.US, "%02d:%02d", mins, secs)
}
