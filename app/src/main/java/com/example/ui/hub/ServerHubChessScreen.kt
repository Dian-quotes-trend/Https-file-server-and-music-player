package com.example.ui.hub

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.outlined.Refresh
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.lanfilebox.hub.ChessColor
import com.example.lanfilebox.hub.ChessEngine
import com.example.lanfilebox.hub.ChessGameMode
import com.example.lanfilebox.hub.ChessGameStatus
import com.example.lanfilebox.hub.ChessMove
import com.example.lanfilebox.hub.ChessPieceType
import com.example.lanfilebox.hub.ChessSquare
import com.example.lanfilebox.hub.ChessState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun ServerHubChessScreen(
  onBackToHub: () -> Unit,
) {
  var mode by remember { mutableStateOf(ChessGameMode.VS_AI) }
  var gameState by remember { mutableStateOf(ChessEngine.initialState()) }
  var history by remember { mutableStateOf(listOf<ChessState>()) }
  var selectedSquare by remember { mutableStateOf<ChessSquare?>(null) }
  var legalTargets by remember { mutableStateOf(emptyList<ChessMove>()) }
  var pendingPromotion by remember { mutableStateOf<Pair<ChessSquare, ChessSquare>?>(null) }
  var isAiThinking by remember { mutableStateOf(false) }

  BackHandler(onBack = onBackToHub)

  fun resetGame(newMode: ChessGameMode = mode) {
    mode = newMode
    gameState = ChessEngine.initialState()
    history = emptyList()
    selectedSquare = null
    legalTargets = emptyList()
    pendingPromotion = null
    isAiThinking = false
  }

  fun commitMove(move: ChessMove) {
    history = history + gameState
    gameState = ChessEngine.applyMove(gameState, move)
    selectedSquare = null
    legalTargets = emptyList()
  }

  fun undoMove() {
    if (history.isEmpty() || isAiThinking) return
    val stepsBack = if (mode == ChessGameMode.VS_AI && gameState.turn == ChessColor.WHITE && history.size >= 2) 2 else 1
    val targetIdx = (history.size - stepsBack).coerceAtLeast(0)
    gameState = history[targetIdx]
    history = history.take(targetIdx)
    selectedSquare = null
    legalTargets = emptyList()
  }

  // Trigger offline AI reply when playing vs AI and it is Black's turn
  LaunchedEffect(gameState, mode) {
    if (
      mode == ChessGameMode.VS_AI &&
        gameState.turn == ChessColor.BLACK &&
        (gameState.status == ChessGameStatus.PLAYING || gameState.status == ChessGameStatus.CHECK)
    ) {
      isAiThinking = true
      val snapshot = gameState
      try {
        val best = withContext(Dispatchers.Default) { ChessEngine.pickBestMove(snapshot, depth = 2) }
        if (best != null && gameState === snapshot) {
          commitMove(best)
        }
      } finally {
        if (gameState === snapshot) {
          isAiThinking = false
        }
      }
    }
  }

  fun handleSquareTap(square: ChessSquare) {
    if (isAiThinking || pendingPromotion != null) return
    if (gameState.status == ChessGameStatus.CHECKMATE || gameState.status == ChessGameStatus.STALEMATE) return
    if (mode == ChessGameMode.VS_AI && gameState.turn == ChessColor.BLACK) return

    val currentSelected = selectedSquare
    val matchingMoves = legalTargets.filter { it.to == square }
    if (currentSelected != null && matchingMoves.isNotEmpty()) {
      if (ChessEngine.isPromotionMove(gameState, currentSelected, square)) {
        pendingPromotion = currentSelected to square
      } else {
        commitMove(matchingMoves.first())
      }
      return
    }

    val tappedPiece = gameState.pieceAt(square)
    if (tappedPiece != null && tappedPiece.color == gameState.turn) {
      selectedSquare = square
      legalTargets = ChessEngine.legalMovesForSquare(gameState, square)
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
      gameState.status == ChessGameStatus.CHECKMATE ->
        "Checkmate \u2022 ${if (gameState.winner == ChessColor.WHITE) "White" else "Black"} wins!"
      gameState.status == ChessGameStatus.STALEMATE -> "Stalemate \u2022 Draw"
      isAiThinking -> "Black (AI) is thinking\u2026"
      gameState.status == ChessGameStatus.CHECK ->
        "Check! ${if (gameState.turn == ChessColor.WHITE) "White" else "Black"} to move"
      gameState.turn == ChessColor.WHITE -> "White to move"
      else -> if (mode == ChessGameMode.VS_AI) "Black (AI) to move" else "Black to move"
    }

  val statusColor =
    when (gameState.status) {
      ChessGameStatus.CHECKMATE -> MaterialTheme.colorScheme.tertiary
      ChessGameStatus.CHECK -> MaterialTheme.colorScheme.error
      ChessGameStatus.STALEMATE -> MaterialTheme.colorScheme.secondary
      ChessGameStatus.PLAYING ->
        if (isAiThinking) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary
    }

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
          Modifier.widthIn(max = 560.dp)
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        // Header
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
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
            Column {
              Text(
                text = "Offline Chess",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
              )
              Text(
                text = statusText,
                style = MaterialTheme.typography.labelSmall,
                color = statusColor,
                modifier = Modifier.testTag("chess_status_text"),
              )
            }
          }
          Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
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
              onClick = { resetGame() },
              modifier = Modifier.testTag("chess_reset_button"),
            ) {
              Icon(
                imageVector = Icons.Outlined.Refresh,
                contentDescription = "New chess game",
              )
            }
          }
        }

        // Mode switcher
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          FilterChip(
            selected = mode == ChessGameMode.VS_AI,
            onClick = { resetGame(ChessGameMode.VS_AI) },
            label = { Text("vs Local AI") },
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
        }

        // Black captured pieces (taken by Black = White pieces lost)
        CapturedPiecesStrip(
          label = "Captured by Black",
          symbols = gameState.capturedByBlack.joinToString(" ") { it.symbol },
        )

        // 8x8 Chess Board
        val lightSq = MaterialTheme.colorScheme.surfaceVariant
        val darkSq = MaterialTheme.colorScheme.surface
        val selectedBorder = MaterialTheme.colorScheme.primary
        val lastMoveTint = MaterialTheme.colorScheme.primary.copy(alpha = 0.24f)
        val checkTint = MaterialTheme.colorScheme.error.copy(alpha = 0.45f)
        val targetDotColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.72f)
        val targetSquares = remember(legalTargets) { legalTargets.map { it.to }.toSet() }

        Surface(
          shape = RoundedCornerShape(14.dp),
          border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline),
          color = MaterialTheme.colorScheme.surface,
          modifier = Modifier.fillMaxWidth().aspectRatio(1f).testTag("chess_board"),
        ) {
          Column(modifier = Modifier.fillMaxSize()) {
            for (r in 0..7) {
              Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                for (c in 0..7) {
                  val sq = ChessSquare(r, c)
                  val piece = gameState.board[r][c]
                  val isLight = (r + c) % 2 == 0
                  val isSelected = selectedSquare == sq
                  val isTarget = sq in targetSquares
                  val isLastMove =
                    gameState.lastMove?.let { it.from == sq || it.to == sq } == true
                  val isCheckedKing = kingInCheckSquare == sq

                  val bgColor =
                    when {
                      isCheckedKing -> checkTint
                      isSelected -> selectedBorder.copy(alpha = 0.36f)
                      isLastMove -> lastMoveTint
                      isLight -> lightSq
                      else -> darkSq
                    }

                  Box(
                    modifier =
                      Modifier.weight(1f)
                        .fillMaxSize()
                        .background(bgColor)
                        .then(
                          if (isSelected) Modifier.border(2.dp, selectedBorder)
                          else Modifier
                        )
                        .clickable { handleSquareTap(sq) }
                        .testTag("chess_sq_${r}_${c}"),
                    contentAlignment = Alignment.Center,
                  ) {
                    if (piece != null) {
                      Text(
                        text = piece.symbol,
                        fontSize = 26.sp,
                        textAlign = TextAlign.Center,
                        color =
                          if (piece.color == ChessColor.WHITE) MaterialTheme.colorScheme.onBackground
                          else MaterialTheme.colorScheme.secondary,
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
                            Modifier.size(12.dp)
                              .clip(CircleShape)
                              .background(targetDotColor),
                        )
                      }
                    }
                  }
                }
              }
            }
          }
        }

        // White captured pieces
        CapturedPiecesStrip(
          label = "Captured by White",
          symbols = gameState.capturedByWhite.joinToString(" ") { it.symbol },
        )

        OutlinedButton(
          onClick = { resetGame() },
          modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("chess_new_game_button"),
          shape = RoundedCornerShape(12.dp),
        ) {
          Icon(imageVector = Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text("New Game")
        }
      }
    }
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
private fun CapturedPiecesStrip(label: String, symbols: String) {
  Surface(
    modifier = Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(10.dp),
    color = MaterialTheme.colorScheme.surface,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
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
    }
  }
}
