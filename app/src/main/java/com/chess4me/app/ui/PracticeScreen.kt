package com.chess4me.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.chess4me.app.data.PracticeGameStatus
import com.chess4me.app.data.ReviewEngine
import com.chess4me.app.data.WhiteEval
import com.chess4me.app.ui.theme.Accent
import com.chess4me.app.ui.theme.Surface
import com.github.bhlangonijr.chesslib.Side

@Composable
fun PracticeScreen(
    viewModel: PracticeViewModel,
    boardStyle: BoardStyle,
    pieceStyle: PieceStyle,
    onExit: () -> Unit
) {
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    var showSettings by remember { mutableStateOf(false) }
    var confirmNewGame by remember { mutableStateOf(false) }
    BackHandler(onBack = onExit)
    DisposableEffect(viewModel) {
        viewModel.resume()
        onDispose { viewModel.pause() }
    }

    val game = ui.variation.game
    val position = game.positions.last()
    val analysis = ui.analysis
    val bestSan = remember(game, analysis) {
        analysis?.bestMoveUci?.let { ReviewEngine.bestMoveSan(game, game.plies, it, position.sideToMove) }
    }
    val statusText = when (ui.status) {
        PracticeGameStatus.CHECKMATE ->
            "Checkmate · ${if (position.sideToMove == Side.WHITE) "Black" else "White"} wins"
        PracticeGameStatus.STALEMATE -> "Draw · stalemate"
        PracticeGameStatus.DRAW -> "Draw"
        PracticeGameStatus.ACTIVE -> {
            val side = if (position.sideToMove == Side.WHITE) "White" else "Black"
            if (ui.isAnalyzing) "$side to move · analyzing…" else "$side to move"
        }
    }

    Column(
        Modifier.fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .safeDrawingPadding()
    ) {
        Row(
            Modifier.fillMaxWidth().background(Surface),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onExit) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to home")
            }
            Text("Practice", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            IconButton(onClick = viewModel::flipBoard) {
                Icon(Icons.Default.Flip, contentDescription = "Flip board", tint = Accent)
            }
            IconButton(onClick = { confirmNewGame = true }) {
                Icon(Icons.Default.Refresh, contentDescription = "New practice game", tint = Accent)
            }
            IconButton(onClick = { showSettings = true }) {
                Icon(Icons.Default.Settings, contentDescription = "Practice settings", tint = Accent)
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(statusText, color = Color.White, fontSize = 13.sp, modifier = Modifier.weight(1f))
            if (ui.isAnalyzing) {
                CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp, color = Accent)
            } else if (ui.status == PracticeGameStatus.ACTIVE && ui.analysis == null) {
                TextButton(onClick = viewModel::retryAnalysis) { Text("Retry analysis") }
            }
        }
        BoardPanel(
            position = position,
            flipped = ui.flipped,
            eval = if (ui.status == PracticeGameStatus.CHECKMATE) {
                WhiteEval(if (position.sideToMove == Side.BLACK) 10000 else -10000, null)
            } else {
                analysis?.whiteScore(position.sideToMove)
            },
            bestMoveUci = analysis?.bestMoveUci,
            blunderSquare = ui.blunderSquare.takeIf { ui.settings.showBlunderSquares },
            suggestedMoves = analysis?.candidates.orEmpty(),
            showMoveArrows = ui.settings.showArrows,
            boardStyle = boardStyle,
            pieceStyle = pieceStyle,
            showBestMoveSquares = ui.settings.showSuggestedSquares,
            showLastMoveSquares = ui.settings.showMoveSquares,
            selectedSquare = ui.selectedSquare,
            legalDestinations = if (ui.settings.showLegalMoves) ui.legalDestinations else emptySet(),
            onSquareClick = viewModel::selectSquare,
            modifier = Modifier.weight(1f).fillMaxWidth()
        )
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val mode = if (ui.settings.playStockfish) "vs Stockfish" else "Manual · both sides"
            Text(mode, color = Color(0xFFB4BAC6), fontSize = 12.sp)
            Spacer(Modifier.width(12.dp))
            Text(
                if (bestSan != null && (ui.settings.showSuggestedSquares || ui.settings.showArrows)) {
                    "Best: $bestSan"
                } else {
                    "Stockfish depth 10"
                },
                color = Accent,
                fontSize = 12.sp
            )
        }
    }

    if (showSettings) {
        PracticeSettingsDialog(
            settings = ui.settings,
            onChange = viewModel::updateSettings,
            onDismiss = { showSettings = false }
        )
    }
    if (confirmNewGame) {
        AlertDialog(
            onDismissRequest = { confirmNewGame = false },
            title = { Text("Start a new practice game?") },
            text = { Text("The current practice game will be discarded.") },
            confirmButton = {
                TextButton(onClick = { viewModel.newGame(); confirmNewGame = false }) { Text("New game") }
            },
            dismissButton = { TextButton(onClick = { confirmNewGame = false }) { Text("Cancel") } }
        )
    }
    if (ui.promotionMoves.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = viewModel::cancelPromotion,
            title = { Text("Choose promotion") },
            text = {
                Column {
                    ui.promotionMoves.forEach { move ->
                        TextButton(onClick = { viewModel.choosePromotion(move) }) {
                            Text(move.promotion.pieceType.name.lowercase().replaceFirstChar { it.uppercase() })
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = viewModel::cancelPromotion) { Text("Cancel") } }
        )
    }
    ui.error?.let { message ->
        AlertDialog(
            onDismissRequest = viewModel::clearError,
            title = { Text("Practice") },
            text = { Text(message) },
            confirmButton = {
                TextButton(onClick = { viewModel.clearError(); viewModel.retryAnalysis() }) { Text("Retry") }
            },
            dismissButton = { TextButton(onClick = viewModel::clearError) { Text("Close") } }
        )
    }
}

@Composable
private fun PracticeSettingsDialog(
    settings: PracticeSettings,
    onChange: (PracticeSettings) -> Unit,
    onDismiss: () -> Unit
) {
    var draft by remember(settings) { mutableStateOf(settings) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Practice settings") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("Opponent", fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !draft.playStockfish,
                        onClick = { draft = draft.copy(playStockfish = false) },
                        label = { Text("Manual") }
                    )
                    FilterChip(
                        selected = draft.playStockfish,
                        onClick = { draft = draft.copy(playStockfish = true) },
                        label = { Text("Stockfish") }
                    )
                }
                if (draft.playStockfish) {
                    Text("Play as", fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = draft.playerSide == Side.WHITE,
                            onClick = { draft = draft.copy(playerSide = Side.WHITE) },
                            label = { Text("White") }
                        )
                        FilterChip(
                            selected = draft.playerSide == Side.BLACK,
                            onClick = { draft = draft.copy(playerSide = Side.BLACK) },
                            label = { Text("Black") }
                        )
                    }
                }
                Text("Board highlights", fontWeight = FontWeight.Bold)
                PracticeSwitch("Suggested squares", draft.showSuggestedSquares) {
                    draft = draft.copy(showSuggestedSquares = it)
                }
                PracticeSwitch("Blunder squares", draft.showBlunderSquares) {
                    draft = draft.copy(showBlunderSquares = it)
                }
                PracticeSwitch("Last-move squares", draft.showMoveSquares) {
                    draft = draft.copy(showMoveSquares = it)
                }
                PracticeSwitch("Suggested arrows", draft.showArrows) {
                    draft = draft.copy(showArrows = it)
                }
                PracticeSwitch("Legal move dots", draft.showLegalMoves) {
                    draft = draft.copy(showLegalMoves = it)
                }
            }
        },
        confirmButton = { TextButton(onClick = { onChange(draft); onDismiss() }) { Text("Done") } }
    )
}

@Composable
private fun PracticeSwitch(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, modifier = Modifier.weight(1f), fontSize = 13.sp)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
