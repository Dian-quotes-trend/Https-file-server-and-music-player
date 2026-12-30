package com.example.ui.hub

import android.os.SystemClock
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
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Handshake
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SmartToy
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.lanfilebox.hub.ChessAppSettings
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
import com.example.lanfilebox.hub.ChessThinkingPacer
import com.example.lanfilebox.hub.OpeningBook
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.random.Random
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun ServerHubChessScreen(
  onBackToHub: () -> Unit,
) {
  val context = LocalContext.current
  val view = LocalView.current
  val lifecycleOwner = LocalLifecycleOwner.current
  val coroutineScope = rememberCoroutineScope()
  val chessPrefs = remember(context) { ChessPreferences(context) }

  var settings by remember { mutableStateOf(chessPrefs.load()) }
  var mode by remember { mutableStateOf(ChessGameMode.VS_AI) }
  var humanColor by remember { mutableStateOf(resolveHumanColor(settings.colorChoice)) }
  var isFlipped by remember {
    mutableStateOf(settings.autoFlipBlack && humanColor == ChessColor.BLACK)
  }
  var gameState by remember { mutableStateOf(ChessEngine.initialState()) }
  var history by remember { mutableStateOf(listOf<ChessState>()) }
  var reviewIndex by remember { mutableStateOf<Int?>(null) }
  var selectedSquare by remember { mutableStateOf<ChessSquare?>(null) }
  var legalTargets by remember { mutableStateOf(emptyList<ChessMove>()) }
  var pendingPromotion by remember { mutableStateOf<Pair<ChessSquare, ChessSquare>?>(null) }
  var isAiThinking by remember { mutableStateOf(false) }
  var activeHint by remember { mutableStateOf<ChessSearchResult?>(null) }
  var lastAiSummary by remember { mutableStateOf<String?>(null) }
  var engineError by remember { mutableStateOf<String?>(null) }
  var showSettingsSheet by remember { mutableStateOf(false) }
  var pendingResetMode by remember { mutableStateOf<ChessGameMode?>(null) }
  var showResignDialog by remember { mutableStateOf(false) }

  // Generation counter + active coroutine jobs ensure stale AI/hint work never commits after reset/undo
  var gameGeneration by remember { mutableIntStateOf(0) }
  var activeAiJob by remember { mutableStateOf<Job?>(null) }
  var activeHintJob by remember { mutableStateOf<Job?>(null) }

  // Lifecycle-safe monotonic clocks in milliseconds
  var whiteClockMs by remember { mutableLongStateOf(settings.timeControl.initialSeconds * 1000L) }
  var blackClockMs by remember { mutableLongStateOf(settings.timeControl.initialSeconds * 1000L) }
  var isAppForeground by remember { mutableStateOf(true) }
  var flaggedWinner by remember { mutableStateOf<ChessColor?>(null) }
  var timeoutDrawn by remember { mutableStateOf(false) }
  var resignedSide by remember { mutableStateOf<ChessColor?>(null) }
  var drawAgreed by remember { mutableStateOf(false) }

  var wins by remember { mutableIntStateOf(chessPrefs.getWins()) }
  var losses by remember { mutableIntStateOf(chessPrefs.getLosses()) }
  var draws by remember { mutableIntStateOf(chessPrefs.getDraws()) }
  var resultRecorded by remember { mutableStateOf(false) }
  var showEndGameDialog by remember { mutableStateOf(false) }

  DisposableEffect(lifecycleOwner) {
    val observer = LifecycleEventObserver { _, event ->
      when (event) {
        Lifecycle.Event.ON_START, Lifecycle.Event.ON_RESUME -> isAppForeground = true
        Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> isAppForeground = false
        else -> Unit
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose {
      lifecycleOwner.lifecycle.removeObserver(observer)
      activeAiJob?.cancel()
      activeHintJob?.cancel()
    }
  }

  val isGameEnded =
    flaggedWinner != null ||
      timeoutDrawn ||
      resignedSide != null ||
      drawAgreed ||
      gameState.status == ChessGameStatus.CHECKMATE ||
      gameState.status == ChessGameStatus.STALEMATE ||
      gameState.status == ChessGameStatus.DRAW

  val displayedState =
    remember(gameState, history, reviewIndex) {
      val idx = reviewIndex
      if (idx != null && idx in history.indices) history[idx] else gameState
    }
  val isReviewingPast = reviewIndex != null

  BackHandler {
    when {
      pendingResetMode != null -> pendingResetMode = null
      showResignDialog -> showResignDialog = false
      showSettingsSheet -> showSettingsSheet = false
      showEndGameDialog -> showEndGameDialog = false
      isReviewingPast -> reviewIndex = null
      else -> onBackToHub()
    }
  }

  fun performMoveHaptic() {
    if (settings.moveHaptics) {
      runCatching { view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP) }
    }
  }

  fun cancelInFlightWork() {
    gameGeneration += 1
    activeAiJob?.cancel()
    activeAiJob = null
    activeHintJob?.cancel()
    activeHintJob = null
    isAiThinking = false
  }

  LaunchedEffect(isGameEnded, mode) {
    if (isGameEnded && !resultRecorded) {
      resultRecorded = true
      if (mode == ChessGameMode.VS_AI) {
        val outcome =
          when {
            timeoutDrawn || drawAgreed -> "draw"
            resignedSide != null -> if (resignedSide == humanColor) "loss" else "win"
            flaggedWinner != null -> if (flaggedWinner == humanColor) "win" else "loss"
            gameState.status == ChessGameStatus.CHECKMATE -> if (gameState.winner == humanColor) "win" else "loss"
            else -> "draw"
          }
        chessPrefs.recordResult(outcome)
        wins = chessPrefs.getWins()
        losses = chessPrefs.getLosses()
        draws = chessPrefs.getDraws()
      }
      showEndGameDialog = true
    }
  }

  fun resetGame(
    newMode: ChessGameMode = mode,
    overrideSettings: ChessAppSettings = settings,
  ) {
    cancelInFlightWork()
    mode = newMode
    val resolvedColor =
      if (newMode == ChessGameMode.VS_AI) resolveHumanColor(overrideSettings.colorChoice)
      else ChessColor.WHITE
    humanColor = resolvedColor
    isFlipped = newMode == ChessGameMode.VS_AI && overrideSettings.autoFlipBlack && resolvedColor == ChessColor.BLACK
    gameState = ChessEngine.initialState()
    history = emptyList()
    reviewIndex = null
    selectedSquare = null
    legalTargets = emptyList()
    pendingPromotion = null
    activeHint = null
    lastAiSummary = null
    engineError = null
    whiteClockMs = overrideSettings.timeControl.initialSeconds * 1000L
    blackClockMs = overrideSettings.timeControl.initialSeconds * 1000L
    flaggedWinner = null
    timeoutDrawn = false
    resignedSide = null
    drawAgreed = false
    resultRecorded = false
    showEndGameDialog = false
    pendingResetMode = null
    showResignDialog = false
    wins = chessPrefs.getWins()
    losses = chessPrefs.getLosses()
    draws = chessPrefs.getDraws()
  }

  fun requestResetGame(targetMode: ChessGameMode = mode) {
    if (gameState.uciHistory.isNotEmpty() && !isGameEnded) {
      pendingResetMode = targetMode
    } else {
      resetGame(targetMode)
    }
  }

  fun commitMove(move: ChessMove, aiSummary: String? = null) {
    val mover = gameState.turn
    history = history + gameState
    val nextRaw = ChessEngine.applyMove(gameState, move)
    val opening = OpeningBook.detectOpeningName(nextRaw)
    gameState = nextRaw.copy(openingName = opening)
    reviewIndex = null
    selectedSquare = null
    legalTargets = emptyList()
    activeHint = null
    engineError = null
    if (aiSummary != null) {
      lastAiSummary = aiSummary
    }
    if (settings.timeControl.initialSeconds > 0 && settings.timeControl.incrementSeconds > 0) {
      val incMs = settings.timeControl.incrementSeconds * 1000L
      if (mover == ChessColor.WHITE) {
        whiteClockMs += incMs
      } else {
        blackClockMs += incMs
      }
    }
    performMoveHaptic()
  }

  fun undoMove() {
    if (history.isEmpty()) return
    cancelInFlightWork()
    val stepsBack = if (mode == ChessGameMode.VS_AI && gameState.turn == humanColor && history.size >= 2) 2 else 1
    val targetIdx = (history.size - stepsBack).coerceAtLeast(0)
    gameState = history[targetIdx]
    history = history.take(targetIdx)
    reviewIndex = null
    selectedSquare = null
    legalTargets = emptyList()
    activeHint = null
    engineError = null
    flaggedWinner = null
    timeoutDrawn = false
    resignedSide = null
    drawAgreed = false
    resultRecorded = false
    showEndGameDialog = false
  }

  // Lifecycle-safe monotonic clock countdown
  LaunchedEffect(gameState.turn, gameState.uciHistory.size, settings.timeControl, isGameEnded, isAppForeground, gameGeneration) {
    val tc = settings.timeControl
    if (tc.initialSeconds <= 0 || isGameEnded || !isAppForeground) return@LaunchedEffect
    if (gameState.uciHistory.isEmpty() && !(mode == ChessGameMode.VS_AI && humanColor == ChessColor.BLACK)) {
      return@LaunchedEffect
    }
    var lastTickMs = SystemClock.elapsedRealtime()
    while (!isGameEnded && isAppForeground) {
      delay(200L)
      val nowMs = SystemClock.elapsedRealtime()
      val elapsed = (nowMs - lastTickMs).coerceIn(0L, 1_500L)
      lastTickMs = nowMs
      if (gameState.turn == ChessColor.WHITE) {
        whiteClockMs = (whiteClockMs - elapsed).coerceAtLeast(0L)
        if (whiteClockMs <= 0L) {
          if (ChessEngine.hasSufficientMatingMaterial(gameState.board, ChessColor.BLACK)) {
            flaggedWinner = ChessColor.BLACK
          } else {
            timeoutDrawn = true
          }
          break
        }
      } else {
        blackClockMs = (blackClockMs - elapsed).coerceAtLeast(0L)
        if (blackClockMs <= 0L) {
          if (ChessEngine.hasSufficientMatingMaterial(gameState.board, ChessColor.WHITE)) {
            flaggedWinner = ChessColor.WHITE
          } else {
            timeoutDrawn = true
          }
          break
        }
      }
    }
  }

  // Trigger offline human-like AI reply off the UI thread with explicit generation & FEN stale guards
  LaunchedEffect(
    gameState,
    mode,
    humanColor,
    settings.difficulty,
    settings.aiElo,
    settings.useOpeningBook,
    settings.humanLikeStyle,
    settings.thinkingPaceEnabled,
    isGameEnded,
    gameGeneration,
  ) {
    val aiColor = humanColor.opposite()
    if (
      mode == ChessGameMode.VS_AI &&
        !isGameEnded &&
        gameState.turn == aiColor &&
        (gameState.status == ChessGameStatus.PLAYING || gameState.status == ChessGameStatus.CHECK)
    ) {
      activeAiJob?.cancel()
      val snapshot = gameState
      val snapshotFen = ChessEngine.toFen(snapshot)
      val activeSettings = settings
      val expectedGen = gameGeneration
      val cancelledFlag = AtomicBoolean(false)
      isAiThinking = true
      engineError = null
      val job =
        coroutineScope.launch {
          try {
            val startedNs = System.nanoTime()
            val result =
              withContext(Dispatchers.Default) {
                ChessEngine.searchBestMove(
                  state = snapshot,
                  targetElo = activeSettings.aiElo,
                  allowBook = activeSettings.useOpeningBook,
                  humanStyle = activeSettings.humanLikeStyle,
                  isCancelled = { cancelledFlag.get() },
                )
              }
            if (cancelledFlag.get()) return@launch
            val searchElapsedMs = ((System.nanoTime() - startedNs) / 1_000_000L).coerceAtLeast(0L)
            val remainingPause =
              if (activeSettings.thinkingPaceEnabled) {
                val complexity = ChessThinkingPacer.classifyComplexity(snapshot, result)
                val targetThinkMs = ChessThinkingPacer.sampleTargetDurationMs(complexity)
                ChessThinkingPacer.remainingDelayMs(targetThinkMs, searchElapsedMs)
              } else {
                0L
              }
            if (remainingPause > 20L) {
              delay(remainingPause)
            }
            if (
              !cancelledFlag.get() &&
                gameGeneration == expectedGen &&
                !isGameEnded &&
                gameState.turn == aiColor &&
                ChessEngine.toFen(gameState) == snapshotFen
            ) {
              if (result != null) {
                commitMove(result.move, aiSummary = "${result.san} \u2022 ${result.reason}")
              } else {
                engineError = "AI could not find a legal move for this position."
              }
            }
          } catch (ce: CancellationException) {
            cancelledFlag.set(true)
            throw ce
          } catch (e: Exception) {
            if (gameGeneration == expectedGen) {
              engineError = e.localizedMessage ?: "Chess engine error while searching."
            }
          } finally {
            cancelledFlag.set(true)
            if (gameGeneration == expectedGen) {
              isAiThinking = false
              activeAiJob = null
            }
          }
        }
      job.invokeOnCompletion { cause ->
        if (cause != null) cancelledFlag.set(true)
      }
      activeAiJob = job
    } else if (activeAiJob == null) {
      isAiThinking = false
    }
  }

  fun handleSquareTap(square: ChessSquare) {
    if (isReviewingPast || isAiThinking || pendingPromotion != null || isGameEnded) return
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
    remember(displayedState) {
      if (displayedState.status == ChessGameStatus.CHECK || displayedState.status == ChessGameStatus.CHECKMATE) {
        ChessEngine.findKing(displayedState.board, displayedState.turn)
      } else {
        null
      }
    }
  val isTrueCheckmate =
    !isReviewingPast &&
      resignedSide == null &&
      flaggedWinner == null &&
      !timeoutDrawn &&
      !drawAgreed &&
      gameState.status == ChessGameStatus.CHECKMATE
  val winningKingSquare =
    remember(displayedState, isTrueCheckmate) {
      val winColor = displayedState.winner
      if (isTrueCheckmate && winColor != null) {
        ChessEngine.findKing(displayedState.board, winColor)
      } else {
        null
      }
    }

  val statusText =
    when {
      isReviewingPast -> "Reviewing move ${(reviewIndex ?: 0) + 1} (live game paused)"
      timeoutDrawn -> "Time Out \u2022 Draw (insufficient material)"
      drawAgreed -> "Draw by agreement"
      resignedSide != null ->
        "${if (resignedSide == ChessColor.WHITE) "White" else "Black"} resigned \u2022 ${if (resignedSide == ChessColor.WHITE) "Black" else "White"} wins!"
      flaggedWinner != null ->
        "Time Out \u2022 ${if (flaggedWinner == ChessColor.WHITE) "White" else "Black"} wins!"
      gameState.status == ChessGameStatus.CHECKMATE ->
        "Checkmate \u2022 ${if (gameState.winner == ChessColor.WHITE) "White" else "Black"} wins!"
      gameState.status == ChessGameStatus.STALEMATE -> "Stalemate \u2022 Draw"
      gameState.status == ChessGameStatus.DRAW ->
        "Draw \u2022 ${gameState.drawReason ?: "Game drawn"}"
      isAiThinking -> "Computer thinking\u2026 (${settings.difficulty.label} ~${settings.aiElo})"
      gameState.status == ChessGameStatus.CHECK ->
        "Check! ${if (gameState.turn == ChessColor.WHITE) "White" else "Black"} to move"
      gameState.turn == ChessColor.WHITE -> "White to move"
      else -> if (mode == ChessGameMode.VS_AI && humanColor != ChessColor.BLACK) "Black (AI) to move" else "Black to move"
    }

  val statusColor =
    when {
      isReviewingPast -> MaterialTheme.colorScheme.secondary
      timeoutDrawn || drawAgreed || gameState.status == ChessGameStatus.STALEMATE || gameState.status == ChessGameStatus.DRAW ->
        MaterialTheme.colorScheme.secondary
      resignedSide != null || flaggedWinner != null || gameState.status == ChessGameStatus.CHECKMATE ->
        MaterialTheme.colorScheme.tertiary
      gameState.status == ChessGameStatus.CHECK -> MaterialTheme.colorScheme.error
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
  val checkTint = MaterialTheme.colorScheme.error.copy(alpha = 0.65f)
  val winnerTint = Color(0xFF22C55E).copy(alpha = 0.42f)
  val targetDotColor =
    if (boardTheme.usesAppThemeColors) MaterialTheme.colorScheme.primary.copy(alpha = 0.78f)
    else Color(0xCC0284C7)
  val hintHighlightColor = Color(0xFF22C55E)
  val targetSquares = remember(legalTargets) { legalTargets.map { it.to }.toSet() }

  val matBalancePoints = remember(displayedState) { computeMaterialPointsBalance(displayedState) }
  val topSideIsWhite = isFlipped
  val topIsAi = mode == ChessGameMode.VS_AI && (if (topSideIsWhite) humanColor != ChessColor.WHITE else humanColor != ChessColor.BLACK)
  val botIsAi = mode == ChessGameMode.VS_AI && !topIsAi
  val topName =
    when {
      topIsAi -> "Bot \u2022 ${settings.difficulty.label} (~${settings.aiElo} est.)"
      mode == ChessGameMode.VS_AI -> "You (${if (topSideIsWhite) "White" else "Black"})"
      topSideIsWhite -> "White"
      else -> "Black"
    }
  val botName =
    when {
      botIsAi -> "Bot \u2022 ${settings.difficulty.label} (~${settings.aiElo} est.)"
      mode == ChessGameMode.VS_AI -> "You (${if (topSideIsWhite) "Black" else "White"})"
      topSideIsWhite -> "Black"
      else -> "White"
    }
  val topCaptured = if (topSideIsWhite) displayedState.capturedByWhite else displayedState.capturedByBlack
  val botCaptured = if (topSideIsWhite) displayedState.capturedByBlack else displayedState.capturedByWhite
  val topAdv = if (topSideIsWhite) matBalancePoints else -matBalancePoints
  val botAdv = -topAdv
  val topClockSec = ((if (topSideIsWhite) whiteClockMs else blackClockMs) / 1000L).toInt()
  val botClockSec = ((if (topSideIsWhite) blackClockMs else whiteClockMs) / 1000L).toInt()
  val topClockActive =
    !isReviewingPast && !isGameEnded &&
      ((topSideIsWhite && gameState.turn == ChessColor.WHITE) || (!topSideIsWhite && gameState.turn == ChessColor.BLACK))
  val botClockActive =
    !isReviewingPast && !isGameEnded &&
      ((topSideIsWhite && gameState.turn == ChessColor.BLACK) || (!topSideIsWhite && gameState.turn == ChessColor.WHITE))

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
                if (isReviewingPast || isGameEnded || isAiThinking) return@IconButton
                activeHintJob?.cancel()
                val snap = gameState
                val expectedGen = gameGeneration
                activeHintJob =
                  coroutineScope.launch {
                    try {
                      val hint = withContext(Dispatchers.Default) { ChessEngine.computeHint(snap) }
                      if (gameGeneration == expectedGen && gameState === snap && !isGameEnded) {
                        activeHint = hint
                      }
                    } catch (ce: CancellationException) {
                      throw ce
                    } catch (e: Exception) {
                      if (gameGeneration == expectedGen) {
                        engineError = e.localizedMessage ?: "Hint calculation failed."
                      }
                    } finally {
                      activeHintJob = null
                    }
                  }
              },
              enabled = !isReviewingPast && !isGameEnded && !isAiThinking,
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
              enabled = history.isNotEmpty(),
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

        // Mode switcher + Quick Elo/Theme Pill
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          FilterChip(
            selected = mode == ChessGameMode.VS_AI,
            onClick = { if (mode != ChessGameMode.VS_AI) requestResetGame(ChessGameMode.VS_AI) },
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
            onClick = {
              if (mode != ChessGameMode.PASS_AND_PLAY) requestResetGame(ChessGameMode.PASS_AND_PLAY)
            },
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
                  if (mode == ChessGameMode.VS_AI) "~${settings.aiElo} est."
                  else boardTheme.label.substringBefore(" ("),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
              )
            }
          }
        }

        // Opening Name / AI summary strip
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
                text = displayedState.openingName.ifBlank { "Starting Position" },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
              )
            }
            if (lastAiSummary != null && !isReviewingPast) {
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

        AnimatedVisibility(visible = isReviewingPast) {
          Surface(
            modifier = Modifier.fillMaxWidth().testTag("chess_review_banner"),
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.secondaryContainer,
          ) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Text(
                text = "Viewing move ${(reviewIndex ?: 0) + 1} of ${history.size}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
              )
              TextButton(
                onClick = { reviewIndex = null },
                modifier = Modifier.heightIn(min = 48.dp).testTag("chess_return_live_button"),
              ) {
                Text("Return to Live", fontWeight = FontWeight.Bold)
              }
            }
          }
        }

        AnimatedVisibility(visible = engineError != null) {
          engineError?.let { err ->
            Surface(
              modifier = Modifier.fillMaxWidth().testTag("chess_error_banner"),
              shape = RoundedCornerShape(10.dp),
              color = MaterialTheme.colorScheme.errorContainer,
            ) {
              Text(
                text = err,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
              )
            }
          }
        }

        AnimatedVisibility(visible = activeHint != null && !isReviewingPast) {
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

        // Top player bar (avatar, name, captured pieces, material estimate, clock)
        PlayerBarStrip(
          name = topName,
          isBot = topIsAi,
          symbols = topCaptured.joinToString("") { it.symbol },
          materialAdvantage = topAdv,
          clockSeconds = if (settings.timeControl.initialSeconds > 0) topClockSec else null,
          clockActive = topClockActive,
          clockTag = "chess_top_clock",
        )

        // 8x8 Chess Board with Coordinates (1–8 & a–h) and Checkmate/Winner overlays
        Surface(
          shape = RoundedCornerShape(12.dp),
          border = BorderStroke(2.dp, frameBorderColor),
          color =
            if (boardTheme.usesAppThemeColors) MaterialTheme.colorScheme.surface
            else Color(boardTheme.frameBorderHex).copy(alpha = 0.25f),
          modifier = Modifier.fillMaxWidth().testTag("chess_board"),
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(if (settings.showCoordinates) 5.dp else 0.dp),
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
                    modifier = Modifier.width(16.dp).testTag("chess_rank_$rankLabel"),
                  )
                }
                for (dc in 0..7) {
                  val c = if (isFlipped) 7 - dc else dc
                  val sq = ChessSquare(r, c)
                  val piece = displayedState.board[r][c]
                  val isLight = (r + c) % 2 == 0
                  val isSelected = !isReviewingPast && selectedSquare == sq
                  val isTarget = !isReviewingPast && settings.showLegalMoves && (sq in targetSquares)
                  val isLastMove =
                    settings.highlightLastMove &&
                      displayedState.lastMove?.let { it.from == sq || it.to == sq } == true
                  val isCheckedKing = settings.highlightCheck && (kingInCheckSquare == sq)
                  val isWinningKing = winningKingSquare == sq
                  val isHintSquare =
                    !isReviewingPast && activeHint?.move?.let { it.from == sq || it.to == sq } == true

                  val bgColor =
                    when {
                      isCheckedKing -> checkTint
                      isWinningKing -> winnerTint
                      isSelected -> selectedBorder.copy(alpha = 0.48f)
                      isLastMove -> if (isLight) lastLightSq else lastDarkSq
                      isLight -> lightSq
                      else -> darkSq
                    }

                  val a11yDesc = buildString {
                    append(sq.toAlgebraic())
                    if (piece != null) {
                      append(", ${if (piece.color == ChessColor.WHITE) "White" else "Black"} ${piece.type.name.lowercase()}")
                    } else {
                      append(", empty")
                    }
                    if (isSelected) append(", selected")
                    if (isTarget) append(if (piece != null) ", legal capture" else ", legal move")
                    if (isCheckedKing) append(if (isTrueCheckmate) ", checkmate" else ", in check")
                    if (isWinningKing) append(", winner")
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
                        .semantics { contentDescription = a11yDesc }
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
                    if (isWinningKing) {
                      KingOutcomePill(
                        label = "Winner",
                        accent = Color(0xFF15803D),
                        modifier = Modifier.align(Alignment.TopCenter).padding(top = 1.dp),
                      )
                    } else if (isTrueCheckmate && isCheckedKing) {
                      KingOutcomePill(
                        label = "Mate",
                        accent = Color(0xFFB91C1C),
                        modifier = Modifier.align(Alignment.TopCenter).padding(top = 1.dp),
                      )
                    }
                  }
                }
              }
            }

            if (settings.showCoordinates) {
              Row(
                modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Spacer(modifier = Modifier.width(16.dp))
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

        // Bottom player bar
        PlayerBarStrip(
          name = botName,
          isBot = botIsAi,
          symbols = botCaptured.joinToString("") { it.symbol },
          materialAdvantage = botAdv,
          clockSeconds = if (settings.timeControl.initialSeconds > 0) botClockSec else null,
          clockActive = botClockActive,
          clockTag = "chess_bottom_clock",
        )

        // Move History strip (SAN) — tap any move to review position without mutating live game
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
                  .padding(horizontal = 8.dp, vertical = 2.dp),
              horizontalArrangement = Arrangement.spacedBy(6.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              val hist = gameState.moveHistorySan
              for (i in hist.indices step 2) {
                val moveNum = i / 2 + 1
                val wSan = hist[i]
                val bSan = hist.getOrNull(i + 1)
                val pairText = if (bSan != null) "$moveNum. $wSan $bSan" else "$moveNum. $wSan"
                val isSelectedPair =
                  reviewIndex?.let { it == i || it == i + 1 }
                    ?: (i + 1 >= hist.lastIndex)
                Text(
                  text = pairText,
                  style = MaterialTheme.typography.labelSmall,
                  fontFamily = FontFamily.Monospace,
                  color =
                    if (isSelectedPair) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                  fontWeight = if (isSelectedPair) FontWeight.Bold else FontWeight.Normal,
                  modifier =
                    Modifier.heightIn(min = 48.dp)
                      .clip(RoundedCornerShape(6.dp))
                      .clickable {
                        reviewIndex = if (i + 1 < history.size) i + 1 else if (i < history.size) i else null
                      }
                      .padding(horizontal = 6.dp, vertical = 14.dp),
                )
              }
            }
          }
        }

        // Primary action controls
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          OutlinedButton(
            onClick = { requestResetGame() },
            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("chess_new_game_button"),
            shape = RoundedCornerShape(12.dp),
          ) {
            Icon(imageVector = Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("New Game")
          }
          if (!isGameEnded && gameState.uciHistory.isNotEmpty()) {
            OutlinedButton(
              onClick = { showResignDialog = true },
              modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("chess_resign_button"),
              shape = RoundedCornerShape(12.dp),
            ) {
              Icon(imageVector = Icons.Outlined.Flag, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Resign")
            }
          }
          if (!isGameEnded && mode == ChessGameMode.PASS_AND_PLAY && gameState.uciHistory.isNotEmpty()) {
            OutlinedButton(
              onClick = {
                cancelInFlightWork()
                drawAgreed = true
              },
              modifier = Modifier.heightIn(min = 48.dp).testTag("chess_draw_button"),
              shape = RoundedCornerShape(12.dp),
            ) {
              Icon(imageVector = Icons.Outlined.Handshake, contentDescription = "Agree draw", modifier = Modifier.size(18.dp))
            }
          }
          OutlinedButton(
            onClick = { showSettingsSheet = true },
            modifier = Modifier.heightIn(min = 48.dp).testTag("chess_open_settings_button"),
            shape = RoundedCornerShape(12.dp),
          ) {
            Icon(imageVector = Icons.Outlined.Settings, contentDescription = "Settings", modifier = Modifier.size(18.dp))
          }
        }
      }
    }
  }

  pendingResetMode?.let { targetMode ->
    AlertDialog(
      onDismissRequest = { pendingResetMode = null },
      title = { Text("Discard active game?") },
      text = { Text("Starting a new game or switching modes will end your current match.") },
      confirmButton = {
        TextButton(
          onClick = { resetGame(targetMode) },
          modifier = Modifier.heightIn(min = 48.dp).testTag("chess_discard_confirm_btn"),
        ) {
          Text("New Game", fontWeight = FontWeight.Bold)
        }
      },
      dismissButton = {
        TextButton(
          onClick = { pendingResetMode = null },
          modifier = Modifier.heightIn(min = 48.dp).testTag("chess_discard_cancel_btn"),
        ) {
          Text("Keep Playing")
        }
      },
    )
  }

  if (showResignDialog) {
    val resignLabel =
      if (mode == ChessGameMode.VS_AI) "Resign this match against the AI?"
      else "Resign for ${if (gameState.turn == ChessColor.WHITE) "White" else "Black"}?"
    AlertDialog(
      onDismissRequest = { showResignDialog = false },
      title = { Text("Resign Game") },
      text = { Text(resignLabel) },
      confirmButton = {
        TextButton(
          onClick = {
            showResignDialog = false
            cancelInFlightWork()
            resignedSide = if (mode == ChessGameMode.VS_AI) humanColor else gameState.turn
          },
          modifier = Modifier.heightIn(min = 48.dp).testTag("chess_resign_confirm_btn"),
        ) {
          Text("Resign", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.error)
        }
      },
      dismissButton = {
        TextButton(
          onClick = { showResignDialog = false },
          modifier = Modifier.heightIn(min = 48.dp).testTag("chess_resign_cancel_btn"),
        ) {
          Text("Cancel")
        }
      },
    )
  }

  if (showSettingsSheet) {
    ServerHubChessSettingsSheet(
      settings = settings,
      onUpdateSettings = { updated, restartNeeded ->
        settings = updated
        chessPrefs.save(updated)
        if (restartNeeded) {
          resetGame(mode, updated)
        } else if (mode == ChessGameMode.VS_AI && humanColor == ChessColor.BLACK) {
          isFlipped = updated.autoFlipBlack
        }
      },
      onDismiss = { showSettingsSheet = false },
    )
  }

  if (showEndGameDialog) {
    val totalGames = wins + losses + draws
    val winRate = if (totalGames > 0) (wins * 100) / totalGames else 0
    val outcomeTitle =
      when {
        timeoutDrawn -> "Draw (Insufficient Material)"
        drawAgreed -> "Draw by Agreement"
        resignedSide != null ->
          if (mode == ChessGameMode.VS_AI) {
            if (resignedSide == humanColor) "You Resigned" else "Opponent Resigned"
          } else {
            "${if (resignedSide == ChessColor.WHITE) "Black" else "White"} Wins by Resignation"
          }
        flaggedWinner != null ->
          if (mode == ChessGameMode.VS_AI) {
            if (flaggedWinner == humanColor) "Victory by Time Out!" else "Time Out Defeat"
          } else {
            "${if (flaggedWinner == ChessColor.WHITE) "White" else "Black"} Wins on Time"
          }
        gameState.status == ChessGameStatus.CHECKMATE ->
          if (mode == ChessGameMode.VS_AI) {
            if (gameState.winner == humanColor) "Checkmate Victory!" else "Checkmate Defeat"
          } else {
            "${if (gameState.winner == ChessColor.WHITE) "White" else "Black"} Wins by Checkmate"
          }
        else -> "Game Drawn"
      }
    AlertDialog(
      onDismissRequest = { showEndGameDialog = false },
      title = { Text(outcomeTitle, fontWeight = FontWeight.Bold) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text("Opening: ${gameState.openingName}")
          Text("Total Moves: ${gameState.fullmoveNumber}")
          if (mode == ChessGameMode.VS_AI) {
            HorizontalDivider()
            Text(
              "vs AI Record: $wins Wins \u2022 $losses Losses \u2022 $draws Draws ($winRate% Win Rate)",
              fontWeight = FontWeight.SemiBold,
            )
          }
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
        TextButton(
          onClick = { pendingPromotion = null },
          modifier = Modifier.heightIn(min = 48.dp),
        ) {
          Text("Cancel")
        }
      },
    )
  }
}

@Composable
private fun KingOutcomePill(
  label: String,
  accent: Color,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(999.dp),
    color = Color.White,
    shadowElevation = 2.dp,
  ) {
    Text(
      text = label,
      color = accent,
      fontSize = 8.sp,
      fontWeight = FontWeight.ExtraBold,
      maxLines = 1,
      modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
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
private fun PlayerBarStrip(
  name: String,
  isBot: Boolean,
  symbols: String,
  materialAdvantage: Int,
  clockSeconds: Int? = null,
  clockActive: Boolean = false,
  clockTag: String = "",
) {
  val lowTime = clockSeconds != null && clockSeconds <= 20
  Surface(
    modifier = Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(10.dp),
    color = MaterialTheme.colorScheme.surface,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 7.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        modifier = Modifier.size(30.dp),
      ) {
        Box(contentAlignment = Alignment.Center) {
          Icon(
            imageVector = if (isBot) Icons.Outlined.SmartToy else Icons.Outlined.Person,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp),
          )
        }
      }
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
        Text(
          text = name,
          style = MaterialTheme.typography.labelMedium,
          fontWeight = FontWeight.Bold,
          color = MaterialTheme.colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Text(
            text = symbols.ifBlank { "\u2014" },
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          if (materialAdvantage > 0) {
            Text(
              text = "+$materialAdvantage (est.)",
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.primary,
            )
          }
        }
      }
      if (clockSeconds != null) {
        val clockBg =
          when {
            lowTime && clockActive -> MaterialTheme.colorScheme.errorContainer
            clockActive -> MaterialTheme.colorScheme.primaryContainer
            else -> MaterialTheme.colorScheme.surfaceContainerHigh
          }
        val clockFg =
          when {
            lowTime && clockActive -> MaterialTheme.colorScheme.error
            clockActive -> MaterialTheme.colorScheme.primary
            else -> MaterialTheme.colorScheme.onSurface
          }
        Surface(
          shape = RoundedCornerShape(8.dp),
          color = clockBg,
          border = BorderStroke(1.dp, if (clockActive) clockFg else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
          modifier = if (clockTag.isNotBlank()) Modifier.testTag(clockTag) else Modifier,
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Icon(
              imageVector = Icons.Outlined.Timer,
              contentDescription = null,
              tint = clockFg,
              modifier = Modifier.size(13.dp),
            )
            Text(
              text = formatClock(clockSeconds),
              style = MaterialTheme.typography.labelMedium,
              fontFamily = FontFamily.Monospace,
              fontWeight = FontWeight.Bold,
              color = clockFg,
            )
          }
        }
      }
    }
  }
}

private fun computeMaterialPointsBalance(state: ChessState): Int {
  var white = 0
  var black = 0
  for (r in 0..7) {
    for (c in 0..7) {
      val p = state.board[r][c] ?: continue
      val pts =
        when (p.type) {
          ChessPieceType.PAWN -> 1
          ChessPieceType.KNIGHT, ChessPieceType.BISHOP -> 3
          ChessPieceType.ROOK -> 5
          ChessPieceType.QUEEN -> 9
          ChessPieceType.KING -> 0
        }
      if (p.color == ChessColor.WHITE) white += pts else black += pts
    }
  }
  return white - black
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
