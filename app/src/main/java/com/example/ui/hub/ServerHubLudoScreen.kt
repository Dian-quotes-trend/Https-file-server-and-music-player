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
import com.example.lanfilebox.hub.LudoControllerType
import com.example.lanfilebox.hub.LudoDifficulty
import com.example.lanfilebox.hub.LudoEngine
import com.example.lanfilebox.hub.LudoGameState
import com.example.lanfilebox.hub.LudoPersistence
import com.example.lanfilebox.hub.LudoPhase
import com.example.lanfilebox.hub.LudoPlayerSetup
import com.example.lanfilebox.hub.LudoRestoreResult
import com.example.lanfilebox.hub.LudoSoundEngine
import com.example.lanfilebox.hub.LudoSoundEvent
import com.example.lanfilebox.hub.LudoStepResult
import kotlin.random.Random
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun ServerHubLudoScreen(
  onBackToHub: () -> Unit,
  soundEngineOverride: LudoSoundEngine? = null,
) {
  LudoDesignTheme {
    ServerHubLudoScreenContent(
      onBackToHub = onBackToHub,
      soundEngineOverride = soundEngineOverride,
    )
  }
}

@Composable
private fun ServerHubLudoScreenContent(
  onBackToHub: () -> Unit,
  soundEngineOverride: LudoSoundEngine?,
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
  LaunchedEffect(soundEnabled) {
    soundEngine.enabled = soundEnabled
  }

  var isInitializing by remember { mutableStateOf(true) }
  var gameState by remember { mutableStateOf<LudoGameState?>(null) }
  var corruptRestoreReason by remember { mutableStateOf<String?>(null) }

  var isRollingAnim by remember { mutableStateOf(false) }
  var displayDieValue by remember { mutableStateOf<Int?>(null) }
  var animatingTokenId by remember { mutableStateOf<String?>(null) }
  var animatingCoord by remember { mutableStateOf<Offset?>(null) }
  var returningCaptureTokenId by remember { mutableStateOf<String?>(null) }
  var returningCaptureCoord by remember { mutableStateOf<Offset?>(null) }
  var pendingResult by remember { mutableStateOf<LudoStepResult?>(null) }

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
    isRollingAnim = false
    isAiThinking = false
    animatingTokenId = null
    animatingCoord = null
    returningCaptureTokenId = null
    returningCaptureCoord = null
    val pending = pendingResult
    pendingResult = null
    if (pending != null) {
      displayDieValue = pending.state.currentDie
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
    val created = LudoEngine.createGame(playerCount, setups, difficulty, soundEnabled = soundEnabled)
    commitAndSave(created)
  }

  fun toggleSound(next: Boolean) {
    soundEnabled = next
    LudoPersistence.setSoundEnabled(context, next)
    gameState = gameState?.copy(soundEnabled = next)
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
    val result = LudoEngine.rollDie(current)
    if (!result.accepted) {
      soundEngine.playAll(result.soundEvents)
      return
    }
    val finalDie = result.state.currentDie ?: 1
    if (reducedMotion) {
      displayDieValue = finalDie
      soundEngine.play(LudoSoundEvent.DICE_ROLL)
      soundEngine.playAll(result.soundEvents)
      commitAndSave(result.state)
      return
    }

    val gen = ++actionGeneration
    isRollingAnim = true
    pendingResult = result
    soundEngine.play(LudoSoundEvent.DICE_ROLL)

    scope.launch {
      repeat(tokens.diceRollSteps) { idx ->
        if (actionGeneration != gen) return@launch
        displayDieValue = ((finalDie + idx * 2) % 6) + 1
        delay(tokens.diceRollStepMs)
      }
      if (actionGeneration != gen) return@launch
      pendingResult = null
      displayDieValue = finalDie
      isRollingAnim = false
      soundEngine.playAll(result.soundEvents)
      commitAndSave(result.state)
    }
  }

  fun handleSelectToken(tokenId: String, expectedGameId: String) {
    val current = gameState ?: return
    if (current.gameId != expectedGameId || current.phase != LudoPhase.AWAITING_TOKEN_SELECTION || isRollingAnim || animatingTokenId != null) return
    val result = LudoEngine.applyMove(current, tokenId)
    if (!result.accepted) {
      soundEngine.playAll(result.soundEvents)
      gameState = current.copy(lastMessage = result.message)
      return
    }
    val path = result.animationPath
    if (reducedMotion || path.size < 2) {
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
      val stepDelay = (tokens.tokenStepBaseMs / path.size.coerceAtLeast(1)).coerceIn(38L, 85L)
      path.drop(1).forEach { coord ->
        if (actionGeneration != gen) return@launch
        animatingCoord = Offset(coord.col + 0.5f, coord.row + 0.5f)
        soundEngine.play(LudoSoundEvent.TOKEN_STEP)
        delay(stepDelay)
      }
      if (actionGeneration != gen) return@launch
      animatingTokenId = null
      animatingCoord = null
      pendingResult = null
      soundEngine.playAll(result.soundEvents.filter { it != LudoSoundEvent.TOKEN_STEP })
      commitAndSave(result.state)

      // Brief, non-blocking capture return-to-yard visual glide after state commits.
      if (capturedId != null && capturedStartCoord != null && capturedYardCoord != null) {
        returningCaptureTokenId = capturedId
        val steps = 3
        for (s in 1..steps) {
          if (actionGeneration != gen) return@launch
          val f = s / steps.toFloat()
          returningCaptureCoord =
            Offset(
              capturedStartCoord.col + (capturedYardCoord.col - capturedStartCoord.col) * f + 0.5f,
              capturedStartCoord.row + (capturedYardCoord.row - capturedStartCoord.row) * f + 0.5f,
            )
          delay(36L)
        }
        if (actionGeneration == gen) {
          returningCaptureTokenId = null
          returningCaptureCoord = null
        }
      }
    }
  }

  // Generation-guarded Computer turn runner (only on active AI turns, never when paused/over).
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
      return@LaunchedEffect
    }
    if (isRollingAnim || animatingTokenId != null) return@LaunchedEffect

    val genAtStart = actionGeneration
    val gameId = s.gameId
    val turn = s.turnNumber

    when (s.phase) {
      LudoPhase.WAITING_FOR_ROLL -> {
        isAiThinking = true
        delay(if (reducedMotion) 220L else 480L)
        if (actionGeneration != genAtStart) return@LaunchedEffect
        val latest = gameState ?: return@LaunchedEffect
        if (showMenu || latest.gameId != gameId || latest.turnNumber != turn || latest.phase != LudoPhase.WAITING_FOR_ROLL || latest.activePlayer.controller != LudoControllerType.COMPUTER) {
          isAiThinking = false
          return@LaunchedEffect
        }
        isAiThinking = false
        handleRoll(gameId)
      }
      LudoPhase.AWAITING_TOKEN_SELECTION -> {
        isAiThinking = true
        val chosen =
          withContext(Dispatchers.Default) {
            LudoAi.chooseMoveSafe(s, s.aiDifficulty, Random.Default)
          }
        delay(if (reducedMotion) 180L else 380L)
        if (actionGeneration != genAtStart) return@LaunchedEffect
        val latest = gameState ?: return@LaunchedEffect
        if (showMenu || latest.gameId != gameId || latest.turnNumber != turn || latest.phase != LudoPhase.AWAITING_TOKEN_SELECTION || latest.activePlayer.controller != LudoControllerType.COMPUTER) {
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

        Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
          BoxWithConstraints(
            modifier = Modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 6.dp),
          ) {
            val isLandscape = maxWidth > maxHeight && maxWidth >= 500.dp
            if (isLandscape) {
              val wideThreePane = maxWidth >= 820.dp
              if (wideThreePane) {
                // 3-pane landscape: [Players & Status] - [Square Centered Board] - [Dice & Roll]
                val boardSide = minOf(maxHeight, (maxWidth - 440.dp).coerceAtLeast(220.dp))
                Row(
                  modifier = Modifier.fillMaxSize(),
                  horizontalArrangement = Arrangement.spacedBy(14.dp),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Column(
                    modifier = Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
                  ) {
                    LudoTurnStatusBanner(
                      state = active,
                      isAiThinking = isAiThinking,
                      onDismissHandover = { commitAndSave(LudoEngine.dismissHandover(active)) },
                    )
                    LudoPlayerStrip(state = active, isAiThinking = isAiThinking, verticalList = true, compact = true)
                  }
                  Box(modifier = Modifier.size(boardSide), contentAlignment = Alignment.Center) {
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
                    modifier = Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.Center,
                  ) {
                    LudoDiceActionPanel(
                      state = active,
                      displayDieValue = displayDieValue,
                      isRollingAnim = isRollingAnim,
                      isAiThinking = isAiThinking,
                      canRoll = canRoll,
                      onRoll = { handleRoll(active.gameId) },
                    )
                  }
                }
              } else {
                // Compact 2-pane landscape for phones
                val boardSide = minOf(maxHeight, (maxWidth * 0.56f).coerceAtLeast(210.dp))
                Row(
                  modifier = Modifier.fillMaxSize(),
                  horizontalArrangement = Arrangement.spacedBy(12.dp),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Box(modifier = Modifier.size(boardSide), contentAlignment = Alignment.Center) {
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
                    modifier = Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
                  ) {
                    LudoTurnStatusBanner(
                      state = active,
                      isAiThinking = isAiThinking,
                      onDismissHandover = { commitAndSave(LudoEngine.dismissHandover(active)) },
                    )
                    LudoPlayerStrip(state = active, isAiThinking = isAiThinking, verticalList = false, compact = true)
                    LudoDiceActionPanel(
                      state = active,
                      displayDieValue = displayDieValue,
                      isRollingAnim = isRollingAnim,
                      isAiThinking = isAiThinking,
                      canRoll = canRoll,
                      onRoll = { handleRoll(active.gameId) },
                      compact = true,
                    )
                  }
                }
              }
            } else {
              // Portrait: Order = Turn Indicator -> Large 1:1 Board -> Player Strip -> Dice & Roll Panel.
              // Sizes the board cleanly so normal phones fit everything simultaneously without scrolling,
              // while keeping verticalScroll fallback for tiny viewports / huge font scales.
              val playerRowsHeight = if (active.players.size <= 2) 60.dp else 114.dp
              val turnBannerHeight = 46.dp
              val dicePanelHeight = 112.dp
              val spacingReserve = 30.dp
              val availableForBoard = maxHeight - turnBannerHeight - playerRowsHeight - dicePanelHeight - spacingReserve
              val widthCap = minOf(maxWidth, 500.dp)
              val boardSide =
                if (availableForBoard >= 220.dp) minOf(widthCap, availableForBoard)
                else minOf(widthCap, maxOf(220.dp, maxHeight * 0.48f))
              val compactControls = maxHeight < 640.dp

              Column(
                modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(if (compactControls) 6.dp else 8.dp),
              ) {
                LudoTurnStatusBanner(
                  state = active,
                  isAiThinking = isAiThinking,
                  onDismissHandover = { commitAndSave(LudoEngine.dismissHandover(active)) },
                  modifier = Modifier.widthIn(max = 540.dp),
                )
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
                LudoPlayerStrip(
                  state = active,
                  isAiThinking = isAiThinking,
                  compact = compactControls,
                  modifier = Modifier.widthIn(max = 540.dp),
                )
                LudoDiceActionPanel(
                  state = active,
                  displayDieValue = displayDieValue,
                  isRollingAnim = isRollingAnim,
                  isAiThinking = isAiThinking,
                  canRoll = canRoll,
                  onRoll = { handleRoll(active.gameId) },
                  compact = compactControls,
                  modifier = Modifier.widthIn(max = 540.dp),
                )
              }
            }
          }

          if (showMenu || (active.phase == LudoPhase.PAUSED && active.winner == null)) {
            LudoPauseMenuOverlay(
              state = active,
              soundEnabled = soundEnabled,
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
        LudoPersistence.clearSavedState(context)
        gameState = null
      },
    )
  }
}
