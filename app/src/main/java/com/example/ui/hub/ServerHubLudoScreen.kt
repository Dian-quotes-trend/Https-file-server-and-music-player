package com.example.ui.hub

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.lanfilebox.hub.LudoAi
import com.example.lanfilebox.hub.LudoColor
import com.example.lanfilebox.hub.LudoControllerType
import com.example.lanfilebox.hub.LudoDifficulty
import com.example.lanfilebox.hub.LudoEngine
import com.example.lanfilebox.hub.LudoGameState
import com.example.lanfilebox.hub.LudoPace
import com.example.lanfilebox.hub.LudoPersistence
import com.example.lanfilebox.hub.LudoPhase
import com.example.lanfilebox.hub.LudoPlayerSetup
import com.example.lanfilebox.hub.LudoPosition
import com.example.lanfilebox.hub.LudoRestoreResult
import com.example.lanfilebox.hub.LudoSoundEngine
import com.example.lanfilebox.hub.LudoSoundEvent
import com.example.lanfilebox.hub.LudoStepResult
import com.example.lanfilebox.hub.LudoTurnPacer
import kotlin.random.Random
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun ServerHubLudoScreen(
  onBackToHub: () -> Unit,
  soundEngineOverride: LudoSoundEngine? = null,
  turnPacerRandom: Random = Random.Default,
) {
  LudoDesignTheme {
    ServerHubLudoScreenContent(
      onBackToHub = onBackToHub,
      soundEngineOverride = soundEngineOverride,
      turnPacerRandom = turnPacerRandom,
    )
  }
}

@Composable
private fun ServerHubLudoScreenContent(
  onBackToHub: () -> Unit,
  soundEngineOverride: LudoSoundEngine?,
  turnPacerRandom: Random,
) {
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current
  val scope = rememberCoroutineScope()
  val tokens = LocalLudoTokens.current
  val reducedMotion = rememberLudoReducedMotion()

  val soundEngine =
    remember(context, soundEngineOverride) {
      soundEngineOverride ?: LudoSoundEngine(enabled = LudoPersistence.isSoundEnabled(context), context = context).also { it.preload() }
    }
  var soundEnabled by remember { mutableStateOf(LudoPersistence.isSoundEnabled(context)) }
  var gamePace by remember { mutableStateOf(LudoPersistence.getPace(context)) }
  LaunchedEffect(soundEnabled) {
    soundEngine.enabled = soundEnabled
  }

  var isInitializing by remember { mutableStateOf(true) }
  var gameState by remember { mutableStateOf<LudoGameState?>(null) }
  var corruptRestoreReason by remember { mutableStateOf<String?>(null) }

  var isRollingAnim by remember { mutableStateOf(false) }
  var rollingPlayerColor by remember { mutableStateOf<LudoColor?>(null) }
  var rollSequence by remember { mutableIntStateOf(0) }
  var displayDieValue by remember { mutableStateOf<Int?>(null) }
  var lastDiceByColor by remember { mutableStateOf<Map<LudoColor, Int>>(emptyMap()) }
  var animatingTokenId by remember { mutableStateOf<String?>(null) }
  var animatingCoord by remember { mutableStateOf<Offset?>(null) }
  var returningCaptureTokenId by remember { mutableStateOf<String?>(null) }
  var returningCaptureCoord by remember { mutableStateOf<Offset?>(null) }
  var pendingResult by remember { mutableStateOf<LudoStepResult?>(null) }
  var postMovePausePendingMs by remember { mutableStateOf(0L) }

  var isAiThinking by remember { mutableStateOf(false) }
  var actionGeneration by remember { mutableIntStateOf(0) }
  var showMenu by remember { mutableStateOf(false) }
  var showRulesDialog by remember { mutableStateOf(false) }
  var showRestartConfirm by remember { mutableStateOf(false) }

  fun commitAndSave(next: LudoGameState) {
    gameState = next
    LudoPersistence.saveState(context, next)
  }

  /**
   * Atomically finalizes any in-flight roll or move animation so backgrounding,
   * pausing, or leaving Ludo never loses an already-executed engine step or double-commits it.
   */
  fun flushPendingAnimationsAndClear(): LudoGameState? {
    actionGeneration++
    val flushRollerColor = rollingPlayerColor
    isRollingAnim = false
    rollingPlayerColor = null
    isAiThinking = false
    postMovePausePendingMs = 0L
    animatingTokenId = null
    animatingCoord = null
    returningCaptureTokenId = null
    returningCaptureCoord = null
    val pending = pendingResult
    pendingResult = null
    if (pending != null) {
      val finalDie = pending.state.currentDie ?: pending.state.lastMove?.dieValue
      displayDieValue = finalDie
      if (flushRollerColor != null && finalDie != null) {
        lastDiceByColor = lastDiceByColor + (flushRollerColor to finalDie)
      }
      commitAndSave(pending.state)
      return pending.state
    }
    return gameState
  }

  // Restore saved match on IO dispatcher once on screen entry.
  LaunchedEffect(context) {
    isInitializing = true
    val restored = withContext(Dispatchers.IO) { LudoPersistence.restoreState(context) }
    when (restored) {
      is LudoRestoreResult.Restored -> {
        val loaded = restored.state.copy(soundEnabled = soundEnabled)
        gameState = loaded
        displayDieValue = loaded.currentDie
        val seeded = mutableMapOf<LudoColor, Int>()
        loaded.lastMove?.let { seeded[it.color] = it.dieValue }
        loaded.currentDie?.let { seeded[loaded.activePlayer.color] = it }
        lastDiceByColor = seeded
      }
      is LudoRestoreResult.Corrupted -> {
        corruptRestoreReason = restored.reason
      }
      LudoRestoreResult.Empty -> Unit
    }
    isInitializing = false
  }

  // FSI immersive system-bar management during active Ludo play; always restores bars on leave.
  val isImmersiveActive = gameState != null && !showMenu && !showRulesDialog && !showRestartConfirm
  LaunchedEffect(isImmersiveActive) {
    val window = (context as? Activity)?.window ?: return@LaunchedEffect
    runCatching {
      val controller = WindowCompat.getInsetsController(window, window.decorView)
      if (isImmersiveActive) {
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
      } else {
        controller.show(WindowInsetsCompat.Type.systemBars())
      }
    }
  }

  // Lifecycle persistence, audio focus cleanup, and system UI restoration.
  DisposableEffect(lifecycleOwner, soundEngine) {
    val obs = LifecycleEventObserver { _, event ->
      if (event == Lifecycle.Event.ON_STOP) {
        val latest = flushPendingAnimationsAndClear()
        latest?.let { LudoPersistence.saveState(context, it) }
        soundEngine.stopActivePlayback()
      }
    }
    lifecycleOwner.lifecycle.addObserver(obs)
    onDispose {
      lifecycleOwner.lifecycle.removeObserver(obs)
      val latest = flushPendingAnimationsAndClear()
      latest?.let { LudoPersistence.saveState(context, it) }
      (context as? Activity)?.window?.let { window ->
        runCatching {
          WindowCompat.getInsetsController(window, window.decorView).show(WindowInsetsCompat.Type.systemBars())
        }
      }
      if (soundEngineOverride == null) {
        soundEngine.release()
      }
    }
  }

  fun startNewMatch(playerCount: Int, setups: List<LudoPlayerSetup>, difficulty: LudoDifficulty) {
    flushPendingAnimationsAndClear()
    showMenu = false
    displayDieValue = null
    lastDiceByColor = emptyMap()
    val created = LudoEngine.createGame(playerCount, setups, difficulty, soundEnabled = soundEnabled)
    commitAndSave(created)
  }

  fun toggleSound(next: Boolean) {
    soundEnabled = next
    LudoPersistence.setSoundEnabled(context, next)
    gameState = gameState?.copy(soundEnabled = next)
  }

  fun selectPace(next: LudoPace) {
    gamePace = next
    LudoPersistence.setPace(context, next)
  }

  fun handlePauseOrOpenMenu(openMenu: Boolean) {
    val latest = flushPendingAnimationsAndClear() ?: return
    if (latest.phase != LudoPhase.PAUSED && latest.phase != LudoPhase.GAME_OVER) {
      commitAndSave(LudoEngine.pauseGame(latest))
    }
    showMenu = openMenu
  }

  fun handleResumeFromMenu() {
    showMenu = false
    val current = gameState ?: return
    if (current.phase == LudoPhase.PAUSED) {
      commitAndSave(LudoEngine.resumeGame(current))
    }
  }

  fun handleExitToGames() {
    showMenu = false
    val latest = flushPendingAnimationsAndClear()
    latest?.let { LudoPersistence.saveState(context, it) }
    onBackToHub()
  }

  fun handleRoll(expectedGameId: String) {
    val current = gameState ?: return
    if (current.gameId != expectedGameId || current.phase != LudoPhase.WAITING_FOR_ROLL || isRollingAnim || animatingTokenId != null) return
    val rollerColor = current.activePlayer.color
    val result = LudoEngine.rollDie(current)
    if (!result.accepted) {
      soundEngine.playAll(result.soundEvents)
      return
    }
    val finalDie = result.state.currentDie ?: result.state.lastMove?.dieValue ?: 1
    val gen = ++actionGeneration
    rollSequence++
    isRollingAnim = true
    rollingPlayerColor = rollerColor
    displayDieValue = finalDie
    lastDiceByColor = lastDiceByColor + (rollerColor to finalDie)
    pendingResult = result
    soundEngine.play(LudoSoundEvent.DICE_ROLL)

    val rollDuration =
      if (reducedMotion) tokens.diceReducedMotionDurationMs
      else tokens.diceRollDurationMs

    scope.launch {
      delay(rollDuration)
      if (actionGeneration != gen) return@launch
      pendingResult = null
      displayDieValue = finalDie
      lastDiceByColor = lastDiceByColor + (rollerColor to finalDie)
      isRollingAnim = false
      rollingPlayerColor = null
      soundEngine.playAll(result.soundEvents)
      commitAndSave(result.state)
    }
  }

  fun handleSelectToken(tokenId: String, expectedGameId: String) {
    val current = gameState ?: return
    if (current.gameId != expectedGameId || current.phase != LudoPhase.AWAITING_TOKEN_SELECTION || isRollingAnim || animatingTokenId != null) return
    val prevPos = current.tokens.firstOrNull { it.id == tokenId }?.position
    val result = LudoEngine.applyMove(current, tokenId)
    if (!result.accepted) {
      soundEngine.playAll(result.soundEvents)
      gameState = current.copy(lastMessage = result.message)
      return
    }
    val nextPos = result.state.tokens.firstOrNull { it.id == tokenId }?.position
    val enteredHomeLane = prevPos !is LudoPosition.HomeLane && nextPos is LudoPosition.HomeLane
    val finishedToken = prevPos !is LudoPosition.Finished && nextPos is LudoPosition.Finished
    val wasCapture = result.capturedTokenId != null
    val pauseAfterMove =
      LudoTurnPacer.postMovePauseMs(
        wasCapture = wasCapture,
        enteredHomeLane = enteredHomeLane,
        finishedToken = finishedToken,
        reducedMotion = reducedMotion,
        random = turnPacerRandom,
        pace = gamePace,
      )
    val path = result.animationPath
    if (reducedMotion || path.size < 2) {
      postMovePausePendingMs = pauseAfterMove
      soundEngine.playAll(result.soundEvents)
      commitAndSave(result.state)
      return
    }

    val gen = ++actionGeneration
    animatingTokenId = tokenId
    pendingResult = result
    val capturedId = result.capturedTokenId
    val capturedStartCoord =
      capturedId?.let { id ->
        current.tokens.firstOrNull { it.id == id }?.let { tok -> LudoEngine.boardCoordFor(tok) }
      }
    val capturedYardCoord =
      capturedId?.let { id ->
        current.tokens.firstOrNull { it.id == id }?.let { tok -> LudoEngine.yardCoord(tok.owner, tok.slot) }
      }

    scope.launch {
      // Frame-rate independent interpolation driven by display vsync timestamps and the
      // user's selected game pace (Slow 190ms / Normal 120ms / Fast 75ms per square).
      val activePace = gamePace
      val stepDurationNs = activePace.tokenStepMs.coerceAtLeast(60L) * 1_000_000L
      val segmentCount = path.size - 1
      val totalDurationNs = stepDurationNs * segmentCount
      val first = path.first()
      animatingCoord = Offset(first.col + 0.5f, first.row + 0.5f)
      var lastSoundSegment = -1
      val startNanos = withFrameNanos { it }
      while (true) {
        if (actionGeneration != gen) return@launch
        val nowNanos = withFrameNanos { it }
        val elapsedNs = (nowNanos - startNanos).coerceAtLeast(0L)
        if (elapsedNs >= totalDurationNs) break
        val segIndex = (elapsedNs / stepDurationNs).toInt().coerceIn(0, segmentCount - 1)
        if (segIndex != lastSoundSegment) {
          lastSoundSegment = segIndex
          soundEngine.play(LudoSoundEvent.TOKEN_STEP)
        }
        val localFraction = ((elapsedNs % stepDurationNs).toFloat() / stepDurationNs.toFloat()).coerceIn(0f, 1f)
        // Soft blend keeps momentum through consecutive squares while preserving a subtle hop rhythm.
        val smooth = localFraction * localFraction * (3f - 2f * localFraction)
        val eased = localFraction * 0.65f + smooth * 0.35f
        val fromCell = path[segIndex]
        val toCell = path[segIndex + 1]
        animatingCoord =
          Offset(
            fromCell.col + (toCell.col - fromCell.col) * eased + 0.5f,
            fromCell.row + (toCell.row - fromCell.row) * eased + 0.5f,
          )
      }
      if (actionGeneration != gen) return@launch
      val last = path.last()
      animatingCoord = Offset(last.col + 0.5f, last.row + 0.5f)
      animatingTokenId = null
      animatingCoord = null
      pendingResult = null
      postMovePausePendingMs = pauseAfterMove
      soundEngine.playAll(result.soundEvents.filter { it != LudoSoundEvent.TOKEN_STEP })
      commitAndSave(result.state)

      // Brief, non-blocking capture return-to-yard visual glide after state commits.
      if (capturedId != null && capturedStartCoord != null && capturedYardCoord != null) {
        returningCaptureTokenId = capturedId
        val returnDurationNs = activePace.captureReturnMs * 1_000_000L
        val returnStartNs = withFrameNanos { it }
        while (true) {
          if (actionGeneration != gen) return@launch
          val nowNs = withFrameNanos { it }
          val fraction = ((nowNs - returnStartNs).coerceAtLeast(0L).toFloat() / returnDurationNs.toFloat()).coerceIn(0f, 1f)
          if (fraction >= 1f) break
          val eased = fraction * fraction * (3f - 2f * fraction)
          returningCaptureCoord =
            Offset(
              capturedStartCoord.col + (capturedYardCoord.col - capturedStartCoord.col) * eased + 0.5f,
              capturedStartCoord.row + (capturedYardCoord.row - capturedStartCoord.row) * eased + 0.5f,
            )
        }
        if (actionGeneration == gen) {
          returningCaptureTokenId = null
          returningCaptureCoord = null
        }
      }
    }
  }

  // Generation-guarded Computer turn runner with bounded human-like randomized pacing.
  val currentState = gameState
  LaunchedEffect(
    currentState?.gameId,
    currentState?.phase,
    currentState?.activePlayerIndex,
    currentState?.currentDie,
    currentState?.turnNumber,
    isRollingAnim,
    animatingTokenId,
    showMenu,
  ) {
    val s = gameState ?: return@LaunchedEffect
    if (showMenu || s.winner != null || s.phase == LudoPhase.PAUSED || s.phase == LudoPhase.SETUP) {
      isAiThinking = false
      return@LaunchedEffect
    }
    if (s.activePlayer.controller != LudoControllerType.COMPUTER) {
      isAiThinking = false
      postMovePausePendingMs = 0L
      return@LaunchedEffect
    }
    if (isRollingAnim || animatingTokenId != null) return@LaunchedEffect

    val genAtStart = actionGeneration
    val gameId = s.gameId
    val turn = s.turnNumber
    val playerIdx = s.activePlayerIndex

    when (s.phase) {
      LudoPhase.WAITING_FOR_ROLL -> {
        isAiThinking = true
        val carryPause = postMovePausePendingMs
        postMovePausePendingMs = 0L
        if (carryPause > 0L) {
          delay(carryPause)
          if (actionGeneration != genAtStart) return@LaunchedEffect
        }
        val thinkMs = LudoTurnPacer.rollDecisionDelayMs(reducedMotion = reducedMotion, random = turnPacerRandom, pace = gamePace)
        delay(thinkMs)
        if (actionGeneration != genAtStart) return@LaunchedEffect
        val latest = gameState ?: return@LaunchedEffect
        if (
          showMenu ||
            latest.gameId != gameId ||
            latest.turnNumber != turn ||
            latest.activePlayerIndex != playerIdx ||
            latest.phase != LudoPhase.WAITING_FOR_ROLL ||
            latest.activePlayer.controller != LudoControllerType.COMPUTER
        ) {
          isAiThinking = false
          return@LaunchedEffect
        }
        isAiThinking = false
        handleRoll(gameId)
      }
      LudoPhase.AWAITING_TOKEN_SELECTION -> {
        isAiThinking = true
        val startNs = System.nanoTime()
        val chosen =
          withContext(Dispatchers.Default) {
            LudoAi.chooseMoveSafe(s, s.aiDifficulty, turnPacerRandom)
          }
        val targetThinkMs = LudoTurnPacer.tokenSelectionDelayMs(reducedMotion = reducedMotion, random = turnPacerRandom, pace = gamePace)
        val elapsedMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(0L)
        val remainMs = (targetThinkMs - elapsedMs).coerceAtLeast(0L)
        if (remainMs > 0L) {
          delay(remainMs)
        }
        if (actionGeneration != genAtStart) return@LaunchedEffect
        val latest = gameState ?: return@LaunchedEffect
        if (
          showMenu ||
            latest.gameId != gameId ||
            latest.turnNumber != turn ||
            latest.activePlayerIndex != playerIdx ||
            latest.phase != LudoPhase.AWAITING_TOKEN_SELECTION ||
            latest.activePlayer.controller != LudoControllerType.COMPUTER
        ) {
          isAiThinking = false
          return@LaunchedEffect
        }
        isAiThinking = false
        val safeChoice = chosen?.takeIf { it in latest.legalTokenIds } ?: latest.legalTokenIds.firstOrNull()
        if (safeChoice != null) {
          handleSelectToken(safeChoice, gameId)
        }
      }
      else -> isAiThinking = false
    }
  }

  BackHandler {
    when {
      showRestartConfirm -> showRestartConfirm = false
      showRulesDialog -> showRulesDialog = false
      showMenu -> handleResumeFromMenu()
      else -> handleExitToGames()
    }
  }

  Scaffold(
    containerColor = tokens.mainBg,
    modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
    topBar = {
      LudoTopHeader(
        activeState = gameState,
        soundEnabled = soundEnabled,
        onBack = { handleExitToGames() },
        onToggleSound = { toggleSound(!soundEnabled) },
        onTogglePause = {
          val s = gameState ?: return@LudoTopHeader
          if (s.phase == LudoPhase.PAUSED) {
            handleResumeFromMenu()
          } else {
            handlePauseOrOpenMenu(openMenu = true)
          }
        },
        onOpenMenu = { handlePauseOrOpenMenu(openMenu = true) },
        onOpenRules = { showRulesDialog = true },
      )
    },
  ) { innerPadding ->
    val active = gameState
    when {
      isInitializing -> {
        LudoLoadingView(modifier = Modifier.padding(innerPadding))
      }
      corruptRestoreReason != null && active == null -> {
        LudoCorruptSaveView(
          reason = corruptRestoreReason.orEmpty(),
          onStartFresh = {
            LudoPersistence.clearSavedState(context)
            corruptRestoreReason = null
          },
          onBackToGames = { handleExitToGames() },
          modifier = Modifier.padding(innerPadding),
        )
      }
      active == null -> {
        Box(
          modifier = Modifier.fillMaxSize().padding(innerPadding),
          contentAlignment = Alignment.TopCenter,
        ) {
          LudoSetupPanel(
            soundEnabled = soundEnabled,
            gamePace = gamePace,
            onSelectPace = { next -> selectPace(next) },
            onToggleSound = { next -> toggleSound(next) },
            onStartGame = { count, setups, diff -> startNewMatch(count, setups, diff) },
            onBackToGames = { handleExitToGames() },
            modifier = Modifier.fillMaxSize().widthIn(max = 600.dp),
          )
        }
      }
      else -> {
        val isHumanTurn = active.activePlayer.controller == LudoControllerType.HUMAN
        val canRoll =
          isHumanTurn &&
            active.phase == LudoPhase.WAITING_FOR_ROLL &&
            !isRollingAnim &&
            animatingTokenId == null &&
            active.handoverPendingFor == null &&
            !showMenu
        val canSelectToken =
          isHumanTurn &&
            active.phase == LudoPhase.AWAITING_TOKEN_SELECTION &&
            !isRollingAnim &&
            animatingTokenId == null &&
            !showMenu

        @Composable
        fun cornerPanel(
          color: LudoColor,
          alignEnd: Boolean,
          compact: Boolean,
          modifier: Modifier = Modifier,
        ) {
          val player = active.players.firstOrNull { it.color == color }
          val isActiveSeat = player != null && active.activePlayer.color == color && active.winner == null
          val dieForPlayer =
            when {
              isRollingAnim && rollingPlayerColor == color -> displayDieValue
              else -> lastDiceByColor[color] ?: (if (isActiveSeat) active.currentDie else null)
            }
          LudoPlayerCornerPanel(
            cornerColor = color,
            player = player,
            isActive = isActiveSeat,
            isThinking = isActiveSeat && isAiThinking,
            isRollingThisPlayer = isRollingAnim && rollingPlayerColor == color,
            dieValue = dieForPlayer,
            finishedCount = if (player != null) active.finishedCount(color) else 0,
            consecutiveSixes = if (isActiveSeat) active.consecutiveSixes else 0,
            phase = active.phase,
            canRoll = canRoll,
            alignEnd = alignEnd,
            compact = compact,
            rollSequence = if (rollingPlayerColor == color) rollSequence else 0,
            onRoll = { handleRoll(active.gameId) },
            modifier = modifier,
          )
        }

        Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
          BoxWithConstraints(
            modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 4.dp),
          ) {
            val isLandscape = maxWidth > maxHeight && maxWidth >= 500.dp
            if (isLandscape) {
              // Balanced board-centered landscape/tablet layout:
              // Left rail matches left yards (RED top, BLUE bottom);
              // Right rail matches right yards (GREEN top, YELLOW bottom).
              val railMinWidth = if (maxWidth >= 820.dp) 200.dp else 156.dp
              val boardSide =
                minOf(
                  maxHeight - 40.dp,
                  (maxWidth - railMinWidth * 2 - 24.dp).coerceAtLeast(180.dp),
                ).coerceAtLeast(180.dp)
              val compactCorners = maxHeight < 460.dp || maxWidth < 760.dp

              Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
              ) {
                LudoTurnStatusBanner(
                  state = active,
                  isAiThinking = isAiThinking,
                  onDismissHandover = { commitAndSave(LudoEngine.dismissHandover(active)) },
                  modifier = Modifier.fillMaxWidth(),
                )
                Row(
                  modifier = Modifier.weight(1f).fillMaxWidth(),
                  horizontalArrangement = Arrangement.spacedBy(10.dp),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Column(
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    verticalArrangement = Arrangement.SpaceBetween,
                  ) {
                    cornerPanel(LudoColor.RED, alignEnd = false, compact = compactCorners, modifier = Modifier.fillMaxWidth())
                    cornerPanel(LudoColor.BLUE, alignEnd = false, compact = compactCorners, modifier = Modifier.fillMaxWidth())
                  }
                  Box(
                    modifier = Modifier.size(boardSide).aspectRatio(1f),
                    contentAlignment = Alignment.Center,
                  ) {
                    LudoBoardCanvas(
                      state = active,
                      animatingTokenId = animatingTokenId,
                      animatingCoord = animatingCoord,
                      returningCaptureTokenId = returningCaptureTokenId,
                      returningCaptureCoord = returningCaptureCoord,
                      interactive = canSelectToken,
                      onTokenTap = { id -> handleSelectToken(id, active.gameId) },
                      modifier = Modifier.fillMaxSize(),
                    )
                  }
                  Column(
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    verticalArrangement = Arrangement.SpaceBetween,
                  ) {
                    cornerPanel(LudoColor.GREEN, alignEnd = true, compact = compactCorners, modifier = Modifier.fillMaxWidth())
                    cornerPanel(LudoColor.YELLOW, alignEnd = true, compact = compactCorners, modifier = Modifier.fillMaxWidth())
                  }
                }
              }
            } else {
              // Portrait: maximize the square board directly between the two corner player rows:
              // [RED top-left]   [GREEN top-right]
              //          [1:1 Ludo Board]
              // [BLUE bot-left]  [YELLOW bot-right]
              // Fits cleanly in one viewport without vertical scrolling on normal phones.
              val compactCorners = maxHeight < 700.dp || maxWidth < 380.dp
              val statusHeight = 40.dp
              val cornerRowHeight = if (compactCorners) 72.dp else 82.dp
              val verticalReserve = statusHeight + cornerRowHeight * 2 + 22.dp
              val boardSide =
                minOf(maxWidth, (maxHeight - verticalReserve).coerceAtLeast(220.dp))
              val needsScroll = maxHeight < 560.dp
              val colModifier =
                if (needsScroll) Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                else Modifier.fillMaxSize()

              Column(
                modifier = colModifier,
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween,
              ) {
                Column(
                  modifier = Modifier.fillMaxWidth(),
                  verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                  LudoTurnStatusBanner(
                    state = active,
                    isAiThinking = isAiThinking,
                    onDismissHandover = { commitAndSave(LudoEngine.dismissHandover(active)) },
                    modifier = Modifier.fillMaxWidth(),
                  )
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                  ) {
                    cornerPanel(LudoColor.RED, alignEnd = false, compact = compactCorners, modifier = Modifier.weight(1f))
                    cornerPanel(LudoColor.GREEN, alignEnd = true, compact = compactCorners, modifier = Modifier.weight(1f))
                  }
                }

                Box(
                  modifier = Modifier.size(boardSide).aspectRatio(1f),
                  contentAlignment = Alignment.Center,
                ) {
                  LudoBoardCanvas(
                    state = active,
                    animatingTokenId = animatingTokenId,
                    animatingCoord = animatingCoord,
                    returningCaptureTokenId = returningCaptureTokenId,
                    returningCaptureCoord = returningCaptureCoord,
                    interactive = canSelectToken,
                    onTokenTap = { id -> handleSelectToken(id, active.gameId) },
                    modifier = Modifier.fillMaxSize(),
                  )
                }

                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                  cornerPanel(LudoColor.BLUE, alignEnd = false, compact = compactCorners, modifier = Modifier.weight(1f))
                  cornerPanel(LudoColor.YELLOW, alignEnd = true, compact = compactCorners, modifier = Modifier.weight(1f))
                }
              }
            }
          }

          if (showMenu || (active.phase == LudoPhase.PAUSED && active.winner == null)) {
            LudoPauseMenuOverlay(
              state = active,
              soundEnabled = soundEnabled,
              gamePace = gamePace,
              onSelectPace = { next -> selectPace(next) },
              onResume = { handleResumeFromMenu() },
              onRestart = { showRestartConfirm = true },
              onOpenRules = { showRulesDialog = true },
              onToggleSound = { next -> toggleSound(next) },
              onExitToGames = { handleExitToGames() },
            )
          }

          if (active.phase == LudoPhase.GAME_OVER) {
            LudoVictoryOverlay(
              state = active,
              onPlayAgain = {
                val setups = active.players.map { LudoPlayerSetup(it.name, it.controller) }
                startNewMatch(active.playerCount, setups, active.aiDifficulty)
              },
              onBackToGames = { handleExitToGames() },
            )
          }
        }
      }
    }
  }

  if (showRulesDialog) {
    LudoRulesDialog(onDismiss = { showRulesDialog = false })
  }

  if (showRestartConfirm) {
    LudoRestartConfirmDialog(
      onCancel = { showRestartConfirm = false },
      onConfirmRestart = {
        showRestartConfirm = false
        showMenu = false
        flushPendingAnimationsAndClear()
        displayDieValue = null
        lastDiceByColor = emptyMap()
        LudoPersistence.clearSavedState(context)
        gameState = null
      },
    )
  }
}
