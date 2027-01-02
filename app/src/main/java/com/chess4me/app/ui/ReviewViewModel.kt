package com.chess4me.app.ui

import android.content.Context
import android.content.SharedPreferences
import android.media.AudioAttributes
import android.media.SoundPool
import androidx.lifecycle.Observer
import androidx.lifecycle.LiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.chess4me.app.R
import androidx.work.Data
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.chess4me.app.data.ChessComPendingGames
import com.chess4me.app.data.ChessComScanFrequency
import com.chess4me.app.data.ChessComSyncPrefs
import com.chess4me.app.data.ChessComSyncScheduler
import com.chess4me.app.data.EngineAnalysis
import com.chess4me.app.data.GameReviewWorker
import com.chess4me.app.data.GamePosition
import com.chess4me.app.data.GameVariation
import com.chess4me.app.data.LoadedGame
import com.chess4me.app.data.MoveReview
import com.chess4me.app.data.PgnLoader
import com.chess4me.app.data.RecentGame
import com.chess4me.app.data.RecentGamesStore
import com.chess4me.app.data.ReviewEngine
import com.chess4me.app.data.ReviewResultStore
import com.chess4me.app.data.ReviewSummary
import com.chess4me.app.data.SavedChessComGame
import com.chess4me.app.data.StockfishEngine
import com.chess4me.app.data.updateRecentGames
import com.github.bhlangonijr.chesslib.Square
import com.github.bhlangonijr.chesslib.move.Move
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.Locale
import java.util.UUID

enum class ReviewTab { MOVES, IDEAS, REVIEW, GRAPH }

data class UiState(
    val game: LoadedGame? = null,
    val showHome: Boolean = true,
    val recentGames: List<RecentGame> = emptyList(),
    val gameOpenVersion: Long = 0,
    val ply: Int = 0,
    val variation: GameVariation? = null,
    val selectedSquare: Square? = null,
    val legalDestinations: Set<Square> = emptySet(),
    val promotionMoves: List<Move> = emptyList(),
    val depth: Int = 14,
    val threads: Int = 2,
    val hashMb: Int = 64,
    val flipBoard: Boolean = false,
    val boardStyle: BoardStyle = BoardStyle.CLASSIC,
    val pieceStyle: PieceStyle = PieceStyle.CLASSIC,
    val showMoveArrows: Boolean = true,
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
    val chessComSyncMessage: String? = null,
    val chessComSavedGames: List<SavedChessComGame> = emptyList()
)

class ReviewViewModel(private val context: Context) : ViewModel() {

    private val appContext = context.applicationContext
    private val appearancePreferences =
        appContext.getSharedPreferences("appearance", Context.MODE_PRIVATE)
    private val chessComPreferences = ChessComSyncPrefs.preferences(appContext)
    private val recentGamesStore = RecentGamesStore(appContext)
    private var recentGamesReadable = true
    private val _ui = MutableStateFlow(UiState())
    val ui: StateFlow<UiState> = _ui.asStateFlow()

    private var engine: StockfishEngine? = null
    private var liveJob: Job? = null
    private var activeReviewWorkId: UUID? = null
    private var activeReviewObserver: Observer<WorkInfo?>? = null
    private var activeReviewWorkInfo: LiveData<WorkInfo?>? = null
    private var activeReviewPgnFile: File? = null
    private var currentPgn: String? = null
    private var savedGamesJob: Job? = null
    private var moveSoundId: Int = 0
    private var takenSoundId: Int = 0
    private var moveSoundLoaded = false
    private var takenSoundLoaded = false
    private val soundPool: SoundPool = SoundPool.Builder()
        .setMaxStreams(2)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
        )
        .build()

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
        moveSoundId = soundPool.load(appContext, R.raw.piece_move, 1)
        takenSoundId = soundPool.load(appContext, R.raw.piece_taken, 1)
        soundPool.setOnLoadCompleteListener { _, sampleId, status ->
            if (status == 0) {
                when (sampleId) {
                    moveSoundId -> moveSoundLoaded = true
                    takenSoundId -> takenSoundLoaded = true
                }
            }
        }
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
        }?.canonical() ?: BoardStyle.CLASSIC
        val pieceStyle = PieceStyle.fromSavedName(appearancePreferences.getString(KEY_PIECE_STYLE, null))
        _ui.update {
            it.copy(
                threads = cpus,
                boardStyle = boardStyle,
                pieceStyle = pieceStyle,
                showMoveArrows = appearancePreferences.getBoolean(KEY_SHOW_MOVE_ARROWS, true),
                chessComUsernames = ChessComSyncPrefs.usernames(appContext),
                chessComSyncEnabled = ChessComSyncPrefs.isEnabled(appContext),
                chessComScanFrequency = ChessComSyncPrefs.scanFrequency(appContext),
                chessComSyncMessage = chessComPreferences.getString(ChessComSyncPrefs.KEY_STATUS, null)
            )
        }
        try {
            val recentGames = recentGamesStore.read()
            _ui.update { it.copy(recentGames = recentGames) }
        } catch (error: IOException) {
            recentGamesReadable = false
            _ui.update { it.copy(error = error.message) }
        }
        refreshChessComSavedGames()
    }

    fun loadPgn(text: String): Boolean {
        try {
            val game = PgnLoader.parse(text)
            if (text == currentPgn && _ui.value.game != null) {
                _ui.update {
                    it.copy(showHome = false, showPgnDialog = false, gameOpenVersion = it.gameOpenVersion + 1)
                }
                if (_ui.value.liveAnalysis == null && !_ui.value.isReviewing) analyzeCurrent()
                recordRecentGame(text, game)
                return true
            }
            cancelActiveReview(showStoppedMessage = false)
            liveJob?.cancel()
            currentPgn = text
            _ui.value = UiState(
                game = game,
                showHome = false,
                recentGames = _ui.value.recentGames,
                gameOpenVersion = _ui.value.gameOpenVersion + 1,
                ply = 0,
                depth = _ui.value.depth,
                threads = _ui.value.threads,
                hashMb = _ui.value.hashMb,
                boardStyle = _ui.value.boardStyle,
                pieceStyle = _ui.value.pieceStyle,
                showMoveArrows = _ui.value.showMoveArrows,
                chessComUsernames = _ui.value.chessComUsernames,
                chessComSyncEnabled = _ui.value.chessComSyncEnabled,
                chessComScanFrequency = _ui.value.chessComScanFrequency,
                chessComSyncMessage = _ui.value.chessComSyncMessage,
                chessComSavedGames = _ui.value.chessComSavedGames,
                showPgnDialog = false
            )
            analyzeCurrent()
            recordRecentGame(text, game)
            return true
        } catch (e: PgnLoader.PgnParseException) {
            _ui.update { it.copy(error = e.message) }
        } catch (e: Exception) {
            _ui.update { it.copy(error = "Could not read PGN: ${e.message}") }
        }
        return false
    }

    private fun recordRecentGame(pgn: String, game: LoadedGame) {
        val recent = updateRecentGames(
            _ui.value.recentGames,
            RecentGame(pgn, game.white, game.black, game.result, game.event)
        )
        _ui.update { it.copy(recentGames = recent) }
        if (!recentGamesReadable) {
            _ui.update { it.copy(error = "Recent games could not be saved because the existing history could not be read.") }
            return
        }
        try {
            recentGamesStore.write(recent)
        } catch (error: IOException) {
            _ui.update { it.copy(error = error.message) }
        }
    }

    fun showHome() = _ui.update { it.copy(showHome = true) }

    fun pauseForPractice() {
        liveJob?.cancel()
        engine?.stop()
        engine = null
        _ui.update { it.copy(isAnalyzing = false) }
    }

    fun resumeGame() {
        if (_ui.value.game != null) {
            _ui.update { it.copy(showHome = false) }
            if (_ui.value.liveAnalysis == null && !_ui.value.isReviewing) analyzeCurrent()
        }
    }

    fun loadChessComGame(gameId: String): Boolean {
        val pgn = try {
            ChessComPendingGames.read(appContext, gameId)
        } catch (error: IOException) {
            _ui.update { it.copy(error = "Could not open the Chess.com game: ${error.message}") }
            return false
        }
        if (!loadPgn(pgn)) return false
        ChessComPendingGames.cancelNotification(appContext, gameId)
        refreshChessComSettings()
        return true
    }

    fun deleteChessComGame(gameId: String) {
        savedGamesJob?.cancel()
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    ChessComPendingGames.delete(appContext, gameId)
                }
                ChessComPendingGames.cancelNotification(appContext, gameId)
            } catch (error: IOException) {
                _ui.update {
                    it.copy(error = "Could not delete the saved Chess.com game: ${error.message}")
                }
            }
            refreshChessComSavedGames()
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
        refreshChessComSavedGames()
    }

    fun refreshChessComSavedGames() {
        savedGamesJob?.cancel()
        savedGamesJob = viewModelScope.launch {
            try {
                val games = withContext(Dispatchers.IO) {
                    ChessComPendingGames.list(appContext)
                }
                _ui.update { it.copy(chessComSavedGames = games) }
            } catch (error: IOException) {
                _ui.update {
                    it.copy(
                        chessComSavedGames = emptyList(),
                        chessComSyncMessage = "Could not list saved Chess.com games: ${error.message}"
                    )
                }
            }
        }
    }

    fun setPly(ply: Int) {
        if (_ui.value.variation != null) return
        val game = _ui.value.game ?: return
        val clamped = ply.coerceIn(0, game.plies)
        if (clamped == _ui.value.ply) return
        if (clamped > 0) {
            playMoveSound(game.positions.getOrNull(clamped))
        }
        liveJob?.cancel()
        val known = _ui.value.analyses.getOrNull(clamped)
        _ui.update { it.copy(ply = clamped, liveAnalysis = known, isAnalyzing = false) }
        if (known == null) analyzeCurrent()
    }

    fun startVariation() {
        val state = _ui.value
        val game = state.game ?: return
        if (state.variation != null || state.isReviewing) return
        liveJob?.cancel()
        _ui.update {
            it.copy(
                variation = GameVariation.start(game, state.ply),
                selectedSquare = null,
                legalDestinations = emptySet(),
                promotionMoves = emptyList(),
                liveAnalysis = state.liveAnalysis ?: state.analyses.getOrNull(state.ply),
                isAnalyzing = false
            )
        }
        if (_ui.value.liveAnalysis == null) analyzeCurrent()
    }

    fun exitVariation() {
        if (_ui.value.variation == null) return
        liveJob?.cancel()
        val known = _ui.value.analyses.getOrNull(_ui.value.ply)
        _ui.update {
            it.copy(
                variation = null,
                selectedSquare = null,
                legalDestinations = emptySet(),
                promotionMoves = emptyList(),
                liveAnalysis = known,
                isAnalyzing = false
            )
        }
        if (known == null) analyzeCurrent()
    }

    fun selectVariationSquare(square: Square) {
        val state = _ui.value
        val variation = state.variation ?: return
        if (state.promotionMoves.isNotEmpty()) return
        try {
            val legalMoves = variation.legalMoves()
            val choices = legalMoves.filter { it.from == state.selectedSquare && it.to == square }
            if (choices.size > 1) {
                _ui.update { it.copy(promotionMoves = choices) }
            } else if (choices.size == 1) {
                playVariationMove(choices.single())
            } else {
                val moves = if (square == state.selectedSquare) emptyList() else legalMoves.filter { it.from == square }
                _ui.update {
                    it.copy(
                        selectedSquare = square.takeIf { moves.isNotEmpty() },
                        legalDestinations = moves.mapTo(mutableSetOf()) { move -> move.to }
                    )
                }
            }
        } catch (error: IllegalStateException) {
            _ui.update { it.copy(error = error.message) }
        }
    }

    fun choosePromotion(move: Move) {
        if (move in _ui.value.promotionMoves) playVariationMove(move)
    }

    fun cancelPromotion() {
        _ui.update { it.copy(promotionMoves = emptyList()) }
    }

    private fun playVariationMove(move: Move) {
        val variation = _ui.value.variation ?: return
        try {
            val next = variation.play(move)
            liveJob?.cancel()
            playMoveSound(next.game.positions.last())
            _ui.update {
                it.copy(
                    variation = next,
                    selectedSquare = null,
                    legalDestinations = emptySet(),
                    promotionMoves = emptyList(),
                    liveAnalysis = null,
                    isAnalyzing = false
                )
            }
            analyzeCurrent()
        } catch (error: IllegalArgumentException) {
            _ui.update { it.copy(promotionMoves = emptyList(), error = error.message) }
        } catch (error: IllegalStateException) {
            _ui.update { it.copy(promotionMoves = emptyList(), error = error.message) }
        }
    }

    fun undoVariation() {
        val variation = _ui.value.variation ?: return
        if (variation.moveCount == 0) return
        liveJob?.cancel()
        _ui.update {
            it.copy(
                variation = variation.undo(),
                selectedSquare = null,
                legalDestinations = emptySet(),
                promotionMoves = emptyList(),
                liveAnalysis = null,
                isAnalyzing = false
            )
        }
        analyzeCurrent()
    }

    internal fun playMoveSound(position: GamePosition?) {
        val positionSan = position?.san
        val isCapture = positionSan?.contains('x') == true
        val soundId = if (isCapture) takenSoundId else moveSoundId
        val isLoaded = if (isCapture) takenSoundLoaded else moveSoundLoaded
        if (isLoaded && soundId != 0) {
            soundPool.play(soundId, 1f, 1f, 1, 0, 1f)
        }
    }

    fun step(delta: Int) {
        if (_ui.value.variation != null) {
            if (delta < 0) undoVariation()
        } else {
            setPly(_ui.value.ply + delta)
        }
    }

    fun toggleFlip() = _ui.update { it.copy(flipBoard = !it.flipBoard) }

    fun setBoardStyle(style: BoardStyle) {
        appearancePreferences.edit().putString(KEY_BOARD_STYLE, style.name).apply()
        _ui.update { it.copy(boardStyle = style) }
    }

    fun setPieceStyle(style: PieceStyle) {
        appearancePreferences.edit().putString(KEY_PIECE_STYLE, style.name).apply()
        _ui.update { it.copy(pieceStyle = style) }
    }

    fun setShowMoveArrows(show: Boolean) {
        appearancePreferences.edit().putBoolean(KEY_SHOW_MOVE_ARROWS, show).apply()
        _ui.update { it.copy(showMoveArrows = show) }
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
    fun setInfoMessage(message: String) = _ui.update { it.copy(infoMessage = message) }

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
        val state = _ui.value
        val variation = state.variation
        val game = variation?.game ?: state.game ?: return
        if (state.isReviewing) return
        liveJob?.cancel()
        val ply = if (variation != null) game.plies else state.ply
        val depth = state.depth
        liveJob = viewModelScope.launch {
            try {
                val eng = ensureEngine()
                _ui.update { it.copy(isAnalyzing = true, error = null) }
                eng.start(_ui.value.threads, _ui.value.hashMb)
                val result = eng.analyze(game.positionCommand(ply), depth)
                if (_ui.value.game === state.game && _ui.value.variation === variation &&
                    (variation != null || _ui.value.ply == ply) && !_ui.value.isReviewing
                ) {
                    _ui.update { it.copy(liveAnalysis = result, isAnalyzing = false) }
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
        if (_ui.value.isReviewing || _ui.value.variation != null) return
        liveJob?.cancel()
        val pgn = currentPgn
        if (pgn == null) {
            _ui.update { it.copy(error = "Could not start the review because the PGN is unavailable.") }
            return
        }
        val jobKey = UUID.randomUUID().toString()
        val pgnFile = try {
            val directory = File(appContext.filesDir, "game_reviews")
            if (!directory.exists() && !directory.mkdirs()) {
                throw IOException("Could not create the game review directory.")
            }
            File(directory, "$jobKey.pgn").also { it.writeText(pgn) }
        } catch (error: Exception) {
            _ui.update { it.copy(error = "Could not save the game for review: ${error.message}") }
            return
        }
        val request = OneTimeWorkRequestBuilder<GameReviewWorker>()
            .setInputData(
                Data.Builder()
                    .putString(GameReviewWorker.KEY_JOB_ID, jobKey)
                    .putString(GameReviewWorker.KEY_PGN_FILE, pgnFile.absolutePath)
                    .putInt(GameReviewWorker.KEY_DEPTH, _ui.value.depth)
                    .putInt(GameReviewWorker.KEY_THREADS, _ui.value.threads)
                    .putInt(GameReviewWorker.KEY_HASH_MB, _ui.value.hashMb)
                    .build()
            )
            .build()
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
        activeReviewWorkId = request.id
        activeReviewPgnFile = pgnFile
        observeReviewWork(request.id, game)
        try {
            WorkManager.getInstance(appContext).enqueue(request)
        } catch (error: Exception) {
            clearReviewObserver()
            activeReviewPgnFile = null
            pgnFile.delete()
            _ui.update {
                it.copy(isReviewing = false, error = "Could not schedule the game review: ${error.message}")
            }
        }
    }

    private fun observeReviewWork(workId: UUID, game: LoadedGame) {
        val workInfo = WorkManager.getInstance(appContext).getWorkInfoByIdLiveData(workId)
        val observer = Observer<WorkInfo?> { info ->
            when (info?.state) {
                WorkInfo.State.ENQUEUED, WorkInfo.State.RUNNING, WorkInfo.State.BLOCKED -> {
                    val completed = info.progress.getInt(GameReviewWorker.KEY_COMPLETED, 0)
                    val total = info.progress.getInt(GameReviewWorker.KEY_TOTAL, game.plies + 1)
                    _ui.update {
                        it.copy(
                            isReviewing = true,
                            reviewProgress = (completed.toFloat() / total.coerceAtLeast(1)).coerceIn(0f, 1f)
                        )
                    }
                }
                WorkInfo.State.SUCCEEDED -> {
                    try {
                        val resultPath = info.outputData.getString(GameReviewWorker.KEY_RESULT_FILE)
                            ?: throw IOException("The completed review has no saved results.")
                        val resultFile = File(resultPath)
                        val analyses = ReviewResultStore.read(resultFile)
                        if (analyses.size != game.plies + 1) {
                            throw IOException("The saved review is incomplete.")
                        }
                        val summary = ReviewEngine.buildSummary(game, analyses)
                        resultFile.delete()
                        _ui.update { state ->
                            state.copy(
                                isReviewing = false,
                                reviewProgress = 1f,
                                analyses = analyses,
                                reviews = summary.reviews,
                                summary = summary,
                                liveAnalysis = analyses.getOrNull(state.ply)
                            )
                        }
                    } catch (error: Exception) {
                        _ui.update {
                            it.copy(
                                isReviewing = false,
                                error = "Could not load the completed review: ${error.message}"
                            )
                        }
                    }
                    activeReviewPgnFile = null
                    clearReviewObserver()
                }
                WorkInfo.State.FAILED -> {
                    _ui.update {
                        it.copy(
                            isReviewing = false,
                            error = info.outputData.getString(GameReviewWorker.KEY_ERROR)
                                ?: "The game review failed."
                        )
                    }
                    activeReviewPgnFile = null
                    clearReviewObserver()
                }
                WorkInfo.State.CANCELLED -> {
                    activeReviewPgnFile?.delete()
                    activeReviewPgnFile = null
                    _ui.update { it.copy(isReviewing = false) }
                    clearReviewObserver()
                }
                null -> Unit
            }
        }
        activeReviewWorkInfo = workInfo
        activeReviewObserver = observer
        workInfo.observeForever(observer)
    }

    private fun clearReviewObserver() {
        val observer = activeReviewObserver
        if (observer != null) activeReviewWorkInfo?.removeObserver(observer)
        activeReviewObserver = null
        activeReviewWorkInfo = null
        activeReviewWorkId = null
    }

    private fun cancelActiveReview(showStoppedMessage: Boolean) {
        val workId = activeReviewWorkId
        val pgnFile = activeReviewPgnFile
        activeReviewPgnFile = null
        clearReviewObserver()
        if (workId != null) {
            WorkManager.getInstance(appContext).cancelWorkById(workId)
        }
        pgnFile?.delete()
        if (showStoppedMessage) {
            _ui.update { it.copy(isReviewing = false, infoMessage = "Review stopped") }
        }
    }

    fun stopReview() = cancelActiveReview(showStoppedMessage = true)

    override fun onCleared() {
        chessComPreferences.unregisterOnSharedPreferenceChangeListener(chessComPreferenceListener)
        liveJob?.cancel()
        clearReviewObserver()
        engine?.stop()
        soundPool.release()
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
        const val KEY_SHOW_MOVE_ARROWS = "show_move_arrows"
    }
}
