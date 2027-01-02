package com.chess4me.app.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.chess4me.app.data.EngineAnalysis
import com.chess4me.app.data.GamePosition
import com.chess4me.app.data.GameVariation
import com.chess4me.app.data.MoveQuality
import com.chess4me.app.data.PracticeGameStatus
import com.chess4me.app.data.ReviewEngine
import com.chess4me.app.data.StockfishEngine
import com.github.bhlangonijr.chesslib.Side
import com.github.bhlangonijr.chesslib.Square
import com.github.bhlangonijr.chesslib.move.Move
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

data class PracticeSettings(
    val showSuggestedSquares: Boolean = true,
    val showBlunderSquares: Boolean = true,
    val showMoveSquares: Boolean = true,
    val showArrows: Boolean = true,
    val showLegalMoves: Boolean = true,
    val playStockfish: Boolean = false,
    val playerSide: Side = Side.WHITE
)

data class PracticeUiState(
    val variation: GameVariation = GameVariation.newGame(),
    val settings: PracticeSettings = PracticeSettings(),
    val status: PracticeGameStatus = PracticeGameStatus.ACTIVE,
    val selectedSquare: Square? = null,
    val legalDestinations: Set<Square> = emptySet(),
    val promotionMoves: List<Move> = emptyList(),
    val analysis: EngineAnalysis? = null,
    val blunderSquare: Square? = null,
    val isAnalyzing: Boolean = false,
    val flipped: Boolean = false,
    val error: String? = null
)

internal fun PracticeUiState.canPlayerMove(): Boolean =
    status == PracticeGameStatus.ACTIVE && !isAnalyzing && analysis != null &&
        (!settings.playStockfish || variation.game.positions.last().sideToMove == settings.playerSide)

internal fun PracticeUiState.canEngineMove(): Boolean =
    status == PracticeGameStatus.ACTIVE && !isAnalyzing && analysis != null &&
        settings.playStockfish && variation.game.positions.last().sideToMove != settings.playerSide

class PracticeViewModel(
    context: Context,
    private val onMove: (GamePosition) -> Unit
) : ViewModel() {
    private val appContext = context.applicationContext
    private val preferences = appContext.getSharedPreferences("practice", Context.MODE_PRIVATE)
    private val _ui = MutableStateFlow(
        PracticeUiState(
            settings = PracticeSettings(
                showSuggestedSquares = preferences.getBoolean("suggested_squares", true),
                showBlunderSquares = preferences.getBoolean("blunder_squares", true),
                showMoveSquares = preferences.getBoolean("move_squares", true),
                showArrows = preferences.getBoolean("arrows", true),
                showLegalMoves = preferences.getBoolean("legal_moves", true),
                playStockfish = preferences.getBoolean("play_stockfish", false),
                playerSide = if (preferences.getBoolean("play_as_black", false)) Side.BLACK else Side.WHITE
            ),
            flipped = preferences.getBoolean("play_as_black", false)
        )
    )
    val ui = _ui.asStateFlow()
    private var engine: StockfishEngine? = null
    private var analysisJob: Job? = null
    private var active = false
    private var previousAnalysis: EngineAnalysis? = null
    private var markLastMove = false

    fun resume() {
        active = true
        if (_ui.value.status != PracticeGameStatus.ACTIVE) return
        if (_ui.value.analysis == null) analyzePosition() else maybePlayEngine()
    }

    fun pause() {
        active = false
        analysisJob?.cancel()
        analysisJob = null
        engine?.stop()
        engine = null
        _ui.update { it.copy(isAnalyzing = false) }
    }

    fun newGame() {
        analysisJob?.cancel()
        previousAnalysis = null
        markLastMove = false
        _ui.update {
            it.copy(
                variation = GameVariation.newGame(),
                status = PracticeGameStatus.ACTIVE,
                selectedSquare = null,
                legalDestinations = emptySet(),
                promotionMoves = emptyList(),
                analysis = null,
                blunderSquare = null,
                isAnalyzing = false,
                error = null
            )
        }
        if (active) analyzePosition()
    }

    fun updateSettings(settings: PracticeSettings) {
        val old = _ui.value.settings
        preferences.edit()
            .putBoolean("suggested_squares", settings.showSuggestedSquares)
            .putBoolean("blunder_squares", settings.showBlunderSquares)
            .putBoolean("move_squares", settings.showMoveSquares)
            .putBoolean("arrows", settings.showArrows)
            .putBoolean("legal_moves", settings.showLegalMoves)
            .putBoolean("play_stockfish", settings.playStockfish)
            .putBoolean("play_as_black", settings.playerSide == Side.BLACK)
            .apply()
        _ui.update {
            it.copy(
                settings = settings,
                flipped = if (old.playerSide != settings.playerSide) settings.playerSide == Side.BLACK else it.flipped,
                selectedSquare = null,
                legalDestinations = emptySet(),
                promotionMoves = emptyList()
            )
        }
        maybePlayEngine()
    }

    fun flipBoard() = _ui.update { it.copy(flipped = !it.flipped) }

    fun selectSquare(square: Square) {
        val state = _ui.value
        if (!active || !state.canPlayerMove() || state.promotionMoves.isNotEmpty()) return
        try {
            val legalMoves = state.variation.legalMoves()
            val choices = legalMoves.filter { it.from == state.selectedSquare && it.to == square }
            when {
                choices.size > 1 -> _ui.update { it.copy(promotionMoves = choices) }
                choices.size == 1 -> play(choices.single())
                else -> {
                    val moves = if (square == state.selectedSquare) emptyList() else legalMoves.filter { it.from == square }
                    _ui.update {
                        it.copy(
                            selectedSquare = square.takeIf { moves.isNotEmpty() },
                            legalDestinations = moves.mapTo(mutableSetOf()) { move -> move.to }
                        )
                    }
                }
            }
        } catch (error: IllegalStateException) {
            _ui.update { it.copy(error = error.message ?: "Could not load legal moves.") }
        }
    }

    fun choosePromotion(move: Move) {
        if (active && move in _ui.value.promotionMoves && _ui.value.canPlayerMove()) play(move)
    }

    fun cancelPromotion() = _ui.update { it.copy(promotionMoves = emptyList()) }
    fun clearError() = _ui.update { it.copy(error = null) }
    fun retryAnalysis() {
        if (active && _ui.value.status == PracticeGameStatus.ACTIVE && !_ui.value.isAnalyzing) analyzePosition()
    }

    private fun play(move: Move) {
        val state = _ui.value
        val before = state.analysis ?: return
        try {
            val next = state.variation.play(move)
            val status = next.practiceStatus()
            val position = next.game.positions.last()
            previousAnalysis = before
            markLastMove = !state.settings.playStockfish || position.playedBy == state.settings.playerSide
            onMove(position)
            _ui.update {
                it.copy(
                    variation = next,
                    status = status,
                    selectedSquare = null,
                    legalDestinations = emptySet(),
                    promotionMoves = emptyList(),
                    analysis = null,
                    blunderSquare = if (markLastMove) null else it.blunderSquare,
                    error = null
                )
            }
            if (status == PracticeGameStatus.ACTIVE) {
                analyzePosition()
            } else {
                val finalAnalysis = when (status) {
                    PracticeGameStatus.CHECKMATE -> EngineAnalysis(mateIn = 0)
                    else -> EngineAnalysis(scoreCp = 0)
                }
                finishAnalysis(next, finalAnalysis)
            }
        } catch (error: IllegalArgumentException) {
            _ui.update { it.copy(promotionMoves = emptyList(), error = error.message ?: "Illegal move.") }
        } catch (error: IllegalStateException) {
            _ui.update { it.copy(promotionMoves = emptyList(), error = error.message ?: "Could not play the move.") }
        }
    }

    private fun analyzePosition() {
        if (!active || _ui.value.status != PracticeGameStatus.ACTIVE) return
        analysisJob?.cancel()
        val variation = _ui.value.variation
        _ui.update { it.copy(isAnalyzing = true, error = null) }
        analysisJob = viewModelScope.launch {
            try {
                val eng = engine ?: createEngine().also { engine = it }
                eng.start(Runtime.getRuntime().availableProcessors().coerceIn(1, 4), 64)
                val result = eng.analyze(variation.game.positionCommand(variation.game.plies), PRACTICE_DEPTH)
                if (active && _ui.value.variation === variation) {
                    check(result.scoreCp != null || result.mateIn != null) {
                        "Stockfish did not return an evaluation."
                    }
                    check(result.bestMoveUci != null) { "Stockfish did not return a move." }
                    finishAnalysis(variation, result)
                    maybePlayEngine()
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                if (active && _ui.value.variation === variation) {
                    engine?.stop()
                    engine = null
                    _ui.update {
                        it.copy(isAnalyzing = false, error = "Practice analysis failed: ${error.message ?: "unknown error"}")
                    }
                }
            }
        }
    }

    private fun finishAnalysis(variation: GameVariation, result: EngineAnalysis) {
        val position = variation.game.positions.last()
        val quality = previousAnalysis?.let { before ->
            val side = position.playedBy
            val uci = position.uci
            if (side != null && uci != null) {
                ReviewEngine.classifyMove(position.ply, uci, side, before, result)
            } else null
        }
        previousAnalysis = null
        _ui.update {
            it.copy(
                analysis = result,
                isAnalyzing = false,
                blunderSquare = if (markLastMove) position.to.takeIf { quality == MoveQuality.BLUNDER } else it.blunderSquare
            )
        }
    }

    private fun maybePlayEngine() {
        val state = _ui.value
        val position = state.variation.game.positions.last()
        if (!active || !state.canEngineMove()) return
        val uci = state.analysis?.bestMoveUci
        if (uci == null) {
            _ui.update { it.copy(error = "Stockfish did not return a move. Retry analysis.") }
            return
        }
        try {
            val move = Move(uci, position.sideToMove)
            if (move !in state.variation.legalMoves()) {
                _ui.update { it.copy(error = "Stockfish returned an illegal move. Retry analysis.") }
                return
            }
            play(move)
        } catch (error: IllegalArgumentException) {
            _ui.update { it.copy(error = "Stockfish returned an invalid move: $uci") }
        } catch (error: IllegalStateException) {
            _ui.update { it.copy(error = error.message ?: "Could not play Stockfish's move.") }
        }
    }

    private fun createEngine(): StockfishEngine {
        val binary = File(appContext.applicationInfo.nativeLibraryDir, "libstockfish.so")
        check(binary.exists()) { "Stockfish 19 binary is missing from the APK." }
        binary.setExecutable(true)
        return StockfishEngine(binary.absolutePath)
    }

    override fun onCleared() {
        pause()
        super.onCleared()
    }

    class Factory(
        private val context: Context,
        private val onMove: (GamePosition) -> Unit
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            PracticeViewModel(context.applicationContext, onMove) as T
    }

    private companion object {
        const val PRACTICE_DEPTH = 10
    }
}
