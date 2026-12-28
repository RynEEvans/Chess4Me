package com.chess4me.app.ui

import android.content.Context
import android.content.SharedPreferences
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.chess4me.app.data.ChessComPendingGames
import com.chess4me.app.data.ChessComScanFrequency
import com.chess4me.app.data.ChessComSyncPrefs
import com.chess4me.app.data.ChessComSyncScheduler
import com.chess4me.app.data.EngineAnalysis
import com.chess4me.app.data.LoadedGame
import com.chess4me.app.data.MoveReview
import com.chess4me.app.data.PgnLoader
import com.chess4me.app.data.ReviewEngine
import com.chess4me.app.data.ReviewSummary
import com.chess4me.app.data.StockfishEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.io.IOException
import java.util.Locale

enum class ReviewTab { MOVES, REVIEW, GRAPH }

data class UiState(
    val game: LoadedGame? = null,
    val ply: Int = 0,
    val depth: Int = 14,
    val threads: Int = 2,
    val hashMb: Int = 64,
    val flipBoard: Boolean = false,
    val boardStyle: BoardStyle = BoardStyle.CLASSIC,
    val pieceStyle: PieceStyle = PieceStyle.CLASSIC,
    val tab: ReviewTab = ReviewTab.MOVES,
    val liveAnalysis: EngineAnalysis? = null,
    val isAnalyzing: Boolean = false,
    val isReviewing: Boolean = false,
    val reviewProgress: Float = 0f,
    val analyses: List<EngineAnalysis> = emptyList(),
    val reviews: List<MoveReview> = emptyList(),
    val summary: ReviewSummary? = null,
    val error: String? = null,
    val infoMessage: String? = null,
    val showPgnDialog: Boolean = false,
    val showSettings: Boolean = false,
    val showLicense: Boolean = false,
    val chessComUsernames: List<String> = listOf("", "", ""),
    val chessComSyncEnabled: Boolean = false,
    val chessComScanFrequency: ChessComScanFrequency = ChessComScanFrequency.DAILY,
    val chessComSyncMessage: String? = null
)

class ReviewViewModel(private val context: Context) : ViewModel() {

    private val appContext = context.applicationContext
    private val appearancePreferences =
        appContext.getSharedPreferences("appearance", Context.MODE_PRIVATE)
    private val chessComPreferences = ChessComSyncPrefs.preferences(appContext)
    private val _ui = MutableStateFlow(UiState())
    val ui: StateFlow<UiState> = _ui.asStateFlow()

    private var engine: StockfishEngine? = null
    private var liveJob: Job? = null
    private var reviewJob: Job? = null

    private val chessComPreferenceListener =
        SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == ChessComSyncPrefs.KEY_USERNAME ||
                key == ChessComSyncPrefs.KEY_USERNAME_2 ||
                key == ChessComSyncPrefs.KEY_USERNAME_3 ||
                key == ChessComSyncPrefs.KEY_ENABLED ||
                key == ChessComSyncPrefs.KEY_FREQUENCY ||
                key == ChessComSyncPrefs.KEY_STATUS
            ) {
                refreshChessComSettings()
            }
        }

    init {
        chessComPreferences.registerOnSharedPreferenceChangeListener(chessComPreferenceListener)
        ChessComSyncScheduler.scheduleCleanup(appContext)
        try {
            ChessComPendingGames.prune(appContext)
        } catch (error: IOException) {
            chessComPreferences.edit()
                .putString(ChessComSyncPrefs.KEY_STATUS, "Could not clean up saved game data: ${error.message}")
                .apply()
        }
        val cpus = Runtime.getRuntime().availableProcessors().coerceIn(1, 4)
        val boardStyle = BoardStyle.entries.firstOrNull {
            it.name == appearancePreferences.getString(KEY_BOARD_STYLE, null)
        } ?: BoardStyle.CLASSIC
        val pieceStyle = PieceStyle.entries.firstOrNull {
            it.name == appearancePreferences.getString(KEY_PIECE_STYLE, null)
        } ?: PieceStyle.CLASSIC
        _ui.update {
            it.copy(
                threads = cpus,
                boardStyle = boardStyle,
                pieceStyle = pieceStyle,
                chessComUsernames = ChessComSyncPrefs.usernames(appContext),
                chessComSyncEnabled = ChessComSyncPrefs.isEnabled(appContext),
                chessComScanFrequency = ChessComSyncPrefs.scanFrequency(appContext),
                chessComSyncMessage = chessComPreferences.getString(ChessComSyncPrefs.KEY_STATUS, null)
            )
        }
    }

    fun loadPgn(text: String): Boolean {
        try {
            val game = PgnLoader.parse(text)
            liveJob?.cancel()
            reviewJob?.cancel()
            _ui.value = UiState(
                game = game,
                ply = 0,
                depth = _ui.value.depth,
                threads = _ui.value.threads,
                hashMb = _ui.value.hashMb,
                boardStyle = _ui.value.boardStyle,
                pieceStyle = _ui.value.pieceStyle,
                showPgnDialog = false
            )
            analyzeCurrent()
            return true
        } catch (e: PgnLoader.PgnParseException) {
            _ui.update { it.copy(error = e.message) }
        } catch (e: Exception) {
            _ui.update { it.copy(error = "Could not read PGN: ${e.message}") }
        }
        return false
    }

    fun loadChessComGame(gameId: String) {
        val gameFile = ChessComPendingGames.file(appContext, gameId)
        val pgn = try {
            gameFile.readText()
        } catch (error: IOException) {
            _ui.update { it.copy(error = "Could not open the Chess.com game: ${error.message}") }
            return
        }
        if (loadPgn(pgn)) {
            gameFile.delete()
            ChessComPendingGames.cancelNotification(appContext, gameId)
        }
    }

    fun enableChessComSync(usernames: List<String>, frequency: ChessComScanFrequency) {
        val normalized = usernames.take(3).map(String::trim)
        val slots = normalized + List(3 - normalized.size) { "" }
        val configuredUsers = slots.filter(String::isNotBlank)
        val duplicateUsernames = configuredUsers.groupBy { it.lowercase(Locale.ROOT) }.any { it.value.size > 1 }
        if (slots.first().isBlank()) {
            _ui.update {
                it.copy(chessComSyncMessage = "Enter a username in the first slot.")
            }
            return
        }
        if (configuredUsers.any { !ChessComSyncPrefs.isValidUsername(it) }) {
            _ui.update {
                it.copy(chessComSyncMessage = "Usernames may contain letters, numbers, _ or -, up to 30 characters.")
            }
            return
        }
        if (duplicateUsernames) {
            _ui.update {
                it.copy(chessComSyncMessage = "Each Chess.com username must be unique.")
            }
            return
        }
        ChessComSyncScheduler.enable(appContext, slots, frequency)
        refreshChessComSettings()
    }

    fun disableChessComSync() {
        ChessComSyncScheduler.disable(appContext)
        refreshChessComSettings()
    }

    fun checkChessComNow() {
        if (!ChessComSyncPrefs.isEnabled(appContext)) return
        chessComPreferences.edit()
            .putString(ChessComSyncPrefs.KEY_STATUS, "Checking Chess.com for public games…")
            .apply()
        ChessComSyncScheduler.checkNow(appContext)
    }

    fun setChessComSyncMessage(message: String) {
        _ui.update { it.copy(chessComSyncMessage = message) }
    }

    private fun refreshChessComSettings() {
        _ui.update {
            it.copy(
                chessComUsernames = ChessComSyncPrefs.usernames(appContext),
                chessComSyncEnabled = ChessComSyncPrefs.isEnabled(appContext),
                chessComScanFrequency = ChessComSyncPrefs.scanFrequency(appContext),
                chessComSyncMessage = chessComPreferences.getString(ChessComSyncPrefs.KEY_STATUS, null)
            )
        }
    }

    fun setPly(ply: Int) {
        val game = _ui.value.game ?: return
        val clamped = ply.coerceIn(0, game.plies)
        if (clamped == _ui.value.ply) return
        val known = _ui.value.analyses.getOrNull(clamped)
        _ui.update { it.copy(ply = clamped, liveAnalysis = known) }
        if (known == null) analyzeCurrent()
    }

    fun step(delta: Int) = setPly(_ui.value.ply + delta)

    fun toggleFlip() = _ui.update { it.copy(flipBoard = !it.flipBoard) }

    fun setBoardStyle(style: BoardStyle) {
        appearancePreferences.edit().putString(KEY_BOARD_STYLE, style.name).apply()
        _ui.update { it.copy(boardStyle = style) }
    }

    fun setPieceStyle(style: PieceStyle) {
        appearancePreferences.edit().putString(KEY_PIECE_STYLE, style.name).apply()
        _ui.update { it.copy(pieceStyle = style) }
    }

    fun setTab(tab: ReviewTab) = _ui.update { it.copy(tab = tab) }

    fun setDepth(depth: Int) {
        _ui.update { it.copy(depth = depth) }
        if (_ui.value.game != null && !_ui.value.isReviewing) analyzeCurrent()
    }

    fun setThreads(threads: Int) {
        _ui.update { it.copy(threads = threads) }
        engine?.let { eng ->
            viewModelScope.launch {
                runCatching { eng.setLimits(threads, _ui.value.hashMb) }
            }
        }
    }

    fun setShowPgnDialog(show: Boolean) = _ui.update { it.copy(showPgnDialog = show) }
    fun setShowSettings(show: Boolean) = _ui.update { it.copy(showSettings = show) }
    fun setShowLicense(show: Boolean) = _ui.update { it.copy(showLicense = show) }
    fun clearError() = _ui.update { it.copy(error = null) }
    fun clearInfo() = _ui.update { it.copy(infoMessage = null) }

    private fun ensureEngine(): StockfishEngine {
        engine?.let { if (it.isRunning) return it }
        val path = File(appContext.applicationInfo.nativeLibraryDir, "libstockfish.so")
        if (!path.exists()) {
            throw IllegalStateException("Stockfish 19 binary is missing from the APK.")
        }
        path.setExecutable(true)
        return StockfishEngine(path.absolutePath).also { engine = it }
    }

    private fun analyzeCurrent() {
        val game = _ui.value.game ?: return
        if (_ui.value.isReviewing) return
        liveJob?.cancel()
        val ply = _ui.value.ply
        val depth = _ui.value.depth
        liveJob = viewModelScope.launch {
            try {
                val eng = ensureEngine()
                _ui.update { it.copy(isAnalyzing = true, error = null) }
                eng.start(_ui.value.threads, _ui.value.hashMb)
                val result = eng.analyze(game.positionCommand(ply), depth)
                if (_ui.value.ply == ply && !_ui.value.isReviewing) {
                    _ui.update { it.copy(liveAnalysis = result, isAnalyzing = false) }
                } else {
                    _ui.update { it.copy(isAnalyzing = false) }
                }
            } catch (e: CancellationException) {
                // Ignore cancelled live analysis
            } catch (e: Exception) {
                _ui.update {
                    it.copy(
                        isAnalyzing = false,
                        error = "Stockfish 19 error: ${e.message ?: "unknown error"}"
                    )
                }
            }
        }
    }

    fun startReview() {
        val game = _ui.value.game ?: return
        if (_ui.value.isReviewing) return
        liveJob?.cancel()
        reviewJob?.cancel()
        reviewJob = viewModelScope.launch {
            val analyses = mutableListOf<EngineAnalysis>()
            try {
                val eng = ensureEngine()
                eng.start(_ui.value.threads, _ui.value.hashMb)
                _ui.update {
                    it.copy(
                        isReviewing = true,
                        reviewProgress = 0f,
                        analyses = emptyList(),
                        reviews = emptyList(),
                        summary = null,
                        error = null,
                        tab = ReviewTab.REVIEW
                    )
                }
                val depth = _ui.value.depth
                for (ply in 0..game.plies) {
                    val result = eng.analyze(game.positionCommand(ply), depth)
                    analyses.add(result)
                    val partial = ReviewEngine.buildSummary(game, analyses)
                    _ui.update { state ->
                        state.copy(
                            analyses = analyses.toList(),
                            reviews = partial.reviews,
                            summary = if (ply == game.plies) partial else state.summary,
                            reviewProgress = (ply + 1).toFloat() / (game.plies + 1),
                            liveAnalysis = if (state.ply == ply) result else state.liveAnalysis
                        )
                    }
                }
                _ui.update { it.copy(isReviewing = false, reviewProgress = 1f) }
            } catch (e: CancellationException) {
                _ui.update { it.copy(isReviewing = false, infoMessage = "Review stopped") }
            } catch (e: Exception) {
                _ui.update {
                    it.copy(
                        isReviewing = false,
                        error = "Stockfish 19 error: ${e.message ?: "unknown error"}"
                    )
                }
            }
        }
    }

    fun stopReview() = reviewJob?.cancel()

    override fun onCleared() {
        chessComPreferences.unregisterOnSharedPreferenceChangeListener(chessComPreferenceListener)
        liveJob?.cancel()
        reviewJob?.cancel()
        engine?.stop()
        super.onCleared()
    }

    @Suppress("UNCHECKED_CAST")
    class Factory(private val context: Context) : ViewModelProvider.Factory {
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ReviewViewModel(context.applicationContext) as T
        }
    }

    private companion object {
        const val KEY_BOARD_STYLE = "board_style"
        const val KEY_PIECE_STYLE = "piece_style"
    }
}
