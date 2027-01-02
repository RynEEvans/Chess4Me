package com.chess4me.app.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.FirstPage
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.automirrored.filled.LastPage
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.chess4me.app.R
import com.chess4me.app.data.MoveQuality
import com.chess4me.app.data.MoveIdeas
import com.chess4me.app.data.MoveIdeasResult
import com.chess4me.app.data.ChessComScanFrequency
import com.chess4me.app.data.PgnLoader
import com.chess4me.app.data.RecentGame
import com.chess4me.app.data.ReviewEngine
import com.chess4me.app.data.SavedChessComGame
import com.chess4me.app.ui.theme.Accent
import com.chess4me.app.ui.theme.Surface
import com.chess4me.app.ui.theme.SurfaceElevated
import com.github.bhlangonijr.chesslib.Side
import com.github.bhlangonijr.chesslib.Piece
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date
import kotlin.math.ceil

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReviewScreen(viewModel: ReviewViewModel) {
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var showPractice by rememberSaveable { mutableStateOf(false) }
    if (showPractice) {
        val factory = remember(context, viewModel) {
            PracticeViewModel.Factory(context.applicationContext, viewModel::playMoveSound)
        }
        val practiceViewModel: PracticeViewModel = androidx.lifecycle.viewmodel.compose.viewModel(factory = factory)
        PracticeScreen(
            viewModel = practiceViewModel,
            boardStyle = ui.boardStyle,
            pieceStyle = ui.pieceStyle,
            onExit = { showPractice = false }
        )
        return
    }
    var pgnText by remember { mutableStateOf("") }
    var showFullscreenBoard by remember { mutableStateOf(false) }
    var showChessComImport by remember { mutableStateOf(false) }
    var syncRequestAwaitingNotificationPermission by remember {
        mutableStateOf<Pair<List<String>, ChessComScanFrequency>?>(null)
    }
    var reviewRequestAwaitingNotificationPermission by remember { mutableStateOf(false) }
    BackHandler(enabled = !ui.showHome && !showChessComImport && !showFullscreenBoard) {
        viewModel.showHome()
    }
    BackHandler(enabled = showChessComImport) { showChessComImport = false }
    LaunchedEffect(ui.gameOpenVersion) {
        if (ui.gameOpenVersion > 0) {
            showChessComImport = false
            showFullscreenBoard = false
        }
    }
    LaunchedEffect(showChessComImport) {
        if (showChessComImport) viewModel.refreshChessComSavedGames()
    }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        val syncRequest = syncRequestAwaitingNotificationPermission
        syncRequestAwaitingNotificationPermission = null
        if (syncRequest != null) {
            if (granted) {
                viewModel.enableChessComSync(syncRequest.first, syncRequest.second)
            } else {
                viewModel.setChessComSyncMessage(
                    "Allow notifications for Chess4Me in Android Settings to receive game alerts."
                )
            }
        }
        if (reviewRequestAwaitingNotificationPermission) {
            reviewRequestAwaitingNotificationPermission = false
            viewModel.startReview()
            if (!granted) {
                viewModel.setInfoMessage(
                    "The review will continue, but Android notifications are disabled. Allow notifications for Chess4Me to receive completion alerts."
                )
            }
        }
    }
    val startReview = {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            reviewRequestAwaitingNotificationPermission = true
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            viewModel.startReview()
        }
    }

    val openPgnLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            }.onSuccess { text ->
                if (text != null) {
                    pgnText = text
                    viewModel.loadPgn(text)
                }
            }.onFailure { e ->
                viewModel.setShowPgnDialog(true)
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .safeDrawingPadding()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            TopAppBar(
                title = {
                    Column {
                        Text("Chess4Me", fontWeight = FontWeight.Bold)
                        Text(if (ui.showHome) "Home" else "Game Review · Stockfish 19", fontSize = 11.sp, color = Accent)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Surface,
                    titleContentColor = Color.White
                ),
                actions = {
                    if (!ui.showHome) {
                        IconButton(onClick = viewModel::showHome) {
                            Icon(Icons.Default.Home, contentDescription = "Home")
                        }
                    }
                    IconButton(onClick = { viewModel.setShowPgnDialog(true) }) {
                        Icon(Icons.Default.UploadFile, contentDescription = "Import PGN")
                    }
                    IconButton(onClick = { viewModel.setShowSettings(true) }) {
                        Icon(Icons.Default.Settings, contentDescription = "Engine settings")
                    }
                }
            )

            val game = ui.game
            if (ui.showHome || game == null) {
                HomeScreen(
                    recentGames = ui.recentGames,
                    canResume = game != null,
                    onPractice = {
                        viewModel.pauseForPractice()
                        showPractice = true
                    },
                    onResume = viewModel::resumeGame,
                    onImport = { viewModel.setShowPgnDialog(true) },
                    onChessCom = { showChessComImport = true },
                    onSettings = { viewModel.setShowSettings(true) },
                    onLicense = { viewModel.setShowLicense(true) },
                    onRecent = { viewModel.loadPgn(it.pgn) },
                    onSample = { viewModel.loadPgn(it.pgn) }
                )
            } else {
                BoxWithConstraints(modifier = Modifier.fillMaxSize().weight(1f)) {
                    val landscape = maxWidth > maxHeight * 1.1f
                    if (landscape) {
                        Row(modifier = Modifier.fillMaxSize()) {
                            BoardColumn(
                                viewModel,
                                ui,
                                onFullscreenBoard = { showFullscreenBoard = true },
                                onFlipBoard = viewModel::toggleFlip,
                                landscape = true,
                                modifier = Modifier.weight(1.4f)
                            )
                            SidePanel(viewModel, ui, onStartReview = startReview, modifier = Modifier.weight(0.6f))
                        }
                    } else {
                        Column(modifier = Modifier.fillMaxSize()) {
                            BoardColumn(
                                viewModel,
                                ui,
                                onFullscreenBoard = { showFullscreenBoard = true },
                                onFlipBoard = viewModel::toggleFlip,
                                landscape = false,
                                modifier = Modifier.weight(1.12f)
                            )
                            SidePanel(viewModel, ui, onStartReview = startReview, modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }

        if (ui.showPgnDialog) {
            PgnDialog(
                text = pgnText,
                onTextChange = { pgnText = it },
                onDismiss = { viewModel.setShowPgnDialog(false) },
                onLoad = { viewModel.loadPgn(pgnText) },
                onPickFile = { openPgnLauncher.launch(arrayOf("*/*", "text/plain", "application/x-chess-pgn")) },
                onSample = {
                    pgnText = it.pgn
                    viewModel.loadPgn(it.pgn)
                }
            )
        }

        if (ui.showSettings) {
            SettingsDialog(
                depth = ui.depth,
                threads = ui.threads,
                boardStyle = ui.boardStyle,
                pieceStyle = ui.pieceStyle,
                flipped = ui.flipBoard,
                showMoveArrows = ui.showMoveArrows,
                onDepth = { viewModel.setDepth(it) },
                onThreads = { viewModel.setThreads(it) },
                onBoardStyle = viewModel::setBoardStyle,
                onPieceStyle = viewModel::setPieceStyle,
                onShowMoveArrows = viewModel::setShowMoveArrows,
                onOpenChessComImport = {
                    viewModel.setShowSettings(false)
                    showChessComImport = true
                },
                onDismiss = { viewModel.setShowSettings(false) }
            )
        }

        if (ui.showLicense) {
            LicenseDialog(onDismiss = { viewModel.setShowLicense(false) })
        }

        if (showFullscreenBoard) {
            val variation = ui.variation
            val game = variation?.game ?: ui.game
            val ply = if (variation != null) game?.plies ?: 0 else ui.ply
            val position = game?.positions?.getOrNull(ply)
            if (position != null) {
                val analysis = ui.liveAnalysis ?: if (variation == null) ui.analyses.getOrNull(ply) else null
                val blunderSquare = if (
                    variation == null && ui.reviews.firstOrNull { it.ply == ply }?.quality == MoveQuality.BLUNDER
                ) {
                    position.to
                } else {
                    null
                }
                FullscreenBoardDialog(
                    position = position,
                    flipped = ui.flipBoard,
                    eval = analysis?.whiteScore(position.sideToMove),
                    bestMoveUci = analysis?.bestMoveUci,
                    blunderSquare = blunderSquare,
                    suggestedMoves = analysis?.candidates.orEmpty(),
                    showMoveArrows = ui.showMoveArrows,
                    boardStyle = ui.boardStyle,
                    pieceStyle = ui.pieceStyle,
                    ply = ply,
                    totalPlies = game.plies,
                    minPly = variation?.anchorPly ?: 0,
                    selectedSquare = ui.selectedSquare,
                    legalDestinations = ui.legalDestinations,
                    onSquareClick = if (variation != null) viewModel::selectVariationSquare else null,
                    onStep = viewModel::step,
                    onDismiss = { showFullscreenBoard = false }
                )
            }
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
                title = { Text("Error") },
                text = { Text(message) },
                confirmButton = { TextButton(onClick = viewModel::clearError) { Text("OK") } }
            )
        }

        ui.infoMessage?.let { message ->
            AlertDialog(
                onDismissRequest = viewModel::clearInfo,
                text = { Text(message) },
                confirmButton = { TextButton(onClick = viewModel::clearInfo) { Text("OK") } }
            )
        }

        if (showChessComImport) {
            ChessComImportScreen(
                chessComUsernames = ui.chessComUsernames,
                chessComSyncEnabled = ui.chessComSyncEnabled,
                chessComScanFrequency = ui.chessComScanFrequency,
                chessComSyncMessage = ui.chessComSyncMessage,
                chessComSavedGames = ui.chessComSavedGames,
                onEnableChessComSync = { usernames, frequency ->
                    if (Build.VERSION.SDK_INT >= 33 &&
                        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
                        PackageManager.PERMISSION_GRANTED
                    ) {
                        syncRequestAwaitingNotificationPermission = usernames.toList() to frequency
                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        viewModel.enableChessComSync(usernames, frequency)
                    }
                },
                onDisableChessComSync = viewModel::disableChessComSync,
                onCheckChessComNow = viewModel::checkChessComNow,
                onOpenGame = { gameId ->
                    if (viewModel.loadChessComGame(gameId)) {
                        showChessComImport = false
                    }
                },
                onDeleteGame = viewModel::deleteChessComGame,
                onBack = { showChessComImport = false }
            )
        }
    }
}

@Composable
private fun HomeScreen(
    recentGames: List<RecentGame>,
    canResume: Boolean,
    onPractice: () -> Unit,
    onResume: () -> Unit,
    onImport: () -> Unit,
    onChessCom: () -> Unit,
    onSettings: () -> Unit,
    onLicense: () -> Unit,
    onRecent: (RecentGame) -> Unit,
    onSample: (PgnLoader.SampleGame) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(Modifier.size(72.dp).clip(RoundedCornerShape(16.dp))) {
            Image(
                painter = painterResource(R.drawable.ic_launcher_background),
                contentDescription = null,
                modifier = Modifier.fillMaxSize()
            )
            Image(
                painter = painterResource(R.drawable.ic_launcher_foreground),
                contentDescription = "Chess4Me king icon",
                modifier = Modifier.fillMaxSize()
            )
        }
        Spacer(Modifier.height(8.dp))
        Text("Chess4Me", fontSize = 30.sp, fontWeight = FontWeight.Bold, color = Color.White)
        Text(
            "Game review powered by Stockfish 19",
            fontSize = 15.sp,
            color = Color(0xFFB4BAC6)
        )
        Spacer(Modifier.height(20.dp))
        Button(onClick = onPractice, modifier = Modifier.fillMaxWidth()) {
            Text("Practice")
        }
        Spacer(Modifier.height(6.dp))
        if (canResume) {
            OutlinedButton(onClick = onResume, modifier = Modifier.fillMaxWidth()) {
                Text("Continue current review")
            }
            Spacer(Modifier.height(6.dp))
        }
        Button(
            onClick = onImport,
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = MaterialTheme.colorScheme.onPrimary)
        ) {
            Icon(Icons.Default.UploadFile, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Import PGN or open .pgn file")
        }
        Spacer(Modifier.height(6.dp))
        OutlinedButton(onClick = onChessCom, modifier = Modifier.fillMaxWidth()) {
            Text("Chess.com games")
        }
        Spacer(Modifier.height(6.dp))
        OutlinedButton(onClick = onSettings, modifier = Modifier.fillMaxWidth()) {
            Text("Settings")
        }
        Spacer(Modifier.height(6.dp))
        OutlinedButton(onClick = onLicense, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Default.Description, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("About & License")
        }
        Spacer(Modifier.height(20.dp))
        Text(
            "Recent games",
            modifier = Modifier.fillMaxWidth(),
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White
        )
        Spacer(Modifier.height(8.dp))
        if (recentGames.isEmpty()) {
            Text(
                "Games you view will appear here.",
                modifier = Modifier.fillMaxWidth(),
                fontSize = 12.sp,
                color = Color(0xFFB4BAC6)
            )
        }
        recentGames.forEach { game ->
            Card(
                onClick = { onRecent(game) },
                modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                colors = CardDefaults.cardColors(containerColor = SurfaceElevated)
            ) {
                Column(Modifier.padding(12.dp)) {
                    Text("${game.white} vs ${game.black}", color = Color.White, fontWeight = FontWeight.Bold)
                    val details = listOfNotNull(game.event, game.result).joinToString(" · ")
                    if (details.isNotBlank()) {
                        Text(details, fontSize = 12.sp, color = Color(0xFFB4BAC6))
                    }
                }
            }
        }
        Spacer(Modifier.height(20.dp))
        Text("Try a classic game", fontSize = 13.sp, color = Color(0xFFB4BAC6))
        Spacer(Modifier.height(8.dp))
        PgnLoader.SAMPLE_GAMES.forEach { sample ->
            OutlinedButton(
                onClick = { onSample(sample) },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(sample.title, fontSize = 12.sp, textAlign = TextAlign.Start)
            }
            Spacer(Modifier.height(6.dp))
        }
        Spacer(Modifier.height(20.dp))
        Text(
            "Practice from the starting position or step through a game and try legal variations. Analyze positions with the bundled Stockfish 19 UCI engine and get accuracy, best moves, and mistake classifications. Works fully offline.",
            fontSize = 12.sp,
            color = Color(0xFF8E96A5),
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun BoardColumn(
    viewModel: ReviewViewModel,
    ui: UiState,
    onFullscreenBoard: () -> Unit,
    onFlipBoard: () -> Unit,
    landscape: Boolean = false,
    modifier: Modifier = Modifier
) {
    val variation = ui.variation
    val game = variation?.game ?: ui.game ?: return
    val ply = if (variation != null) game.plies else ui.ply
    val pos = game.positions[ply]
    val analysis = ui.liveAnalysis ?: if (variation == null) ui.analyses.getOrNull(ply) else null
    val eval = analysis?.whiteScore(pos.sideToMove)
    val bestMove = analysis?.bestMoveUci
    val lastReview = if (variation == null) ui.reviews.firstOrNull { it.ply == ply } else null
    val blunderSquare = if (lastReview?.quality == MoveQuality.BLUNDER) pos.to else null
    val material = ReviewEngine.materialAdvantage(game, ply)
    val whiteMat = if (material > 0) " (+$material)" else ""
    val blackMat = if (material < 0) " (+${-material})" else ""

    val hPadding = if (landscape) 6.dp else 10.dp
    val vPadding = if (landscape) 4.dp else 6.dp

    Column(modifier = modifier.fillMaxWidth().padding(horizontal = hPadding, vertical = vPadding)) {
        // Player strips
        val stripPairs = if (ui.flipBoard) {
            listOf(Side.BLACK to (game.black to blackMat), Side.WHITE to (game.white to whiteMat))
        } else {
            listOf(Side.WHITE to (game.white to whiteMat), Side.BLACK to (game.black to blackMat))
        }
        stripPairs.forEach { (side, info) ->
            val (name, mat) = info
            val isActive = pos.sideToMove == side
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(if (isActive) SurfaceElevated else Color.Transparent, RoundedCornerShape(6.dp))
                    .padding(horizontal = 8.dp, vertical = if (landscape) 2.dp else 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .background(if (side == Side.WHITE) Color.White else Color(0xFF22252C), RoundedCornerShape(2.dp))
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = name,
                    color = Color.White,
                    fontSize = if (landscape) 11.sp else 13.sp,
                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                    modifier = Modifier.weight(1f)
                )
                if (mat.isNotBlank()) {
                    Text(mat, color = Color(0xFF9AA3B2), fontSize = 10.sp)
                }
            }
        }

        Spacer(Modifier.height(if (landscape) 2.dp else 4.dp))

        Row(
            modifier = Modifier.fillMaxWidth().weight(1f),
            verticalAlignment = Alignment.Bottom
        ) {
            BoardPanel(
                position = pos,
                flipped = ui.flipBoard,
                eval = eval,
                bestMoveUci = bestMove,
                blunderSquare = blunderSquare,
                suggestedMoves = analysis?.candidates.orEmpty(),
                showMoveArrows = ui.showMoveArrows,
                boardStyle = ui.boardStyle,
                pieceStyle = ui.pieceStyle,
                selectedSquare = ui.selectedSquare,
                legalDestinations = ui.legalDestinations,
                onSquareClick = if (variation != null) viewModel::selectVariationSquare else null,
                modifier = Modifier.weight(1f).fillMaxHeight()
            )
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                IconButton(
                    onClick = onFlipBoard,
                    modifier = Modifier
                        .size(48.dp)
                        .background(SurfaceElevated, RoundedCornerShape(50))
                ) {
                    Icon(Icons.Default.Flip, contentDescription = "Flip board", tint = Accent)
                }
                IconButton(
                    onClick = onFullscreenBoard,
                    modifier = Modifier
                        .size(48.dp)
                        .background(SurfaceElevated, RoundedCornerShape(50))
                ) {
                    Icon(Icons.Default.Fullscreen, contentDescription = "Full-screen board", tint = Accent)
                }
            }
        }

        Spacer(Modifier.height(if (landscape) 3.dp else 6.dp))

        // Engine line
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val evalText = eval?.display ?: "…"
            Text(
                text = evalText,
                color = if ((eval?.cp ?: 0) >= 0) Color(0xFFECEEF2) else Color(0xFFC4C9D4),
                fontSize = if (landscape) 12.sp else 14.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.width(if (landscape) 48.dp else 54.dp)
            )
            if (ui.isAnalyzing || ui.isReviewing) {
                CircularProgressIndicator(
                    modifier = Modifier.size(12.dp),
                    strokeWidth = 2.dp,
                    color = Accent
                )
                Spacer(Modifier.width(4.dp))
            }
            val bestSan = bestMove?.let { ReviewEngine.bestMoveSan(game, ply, it, pos.sideToMove) }
            val text = buildString {
                if (bestSan != null) append("Best: $bestSan")
                ui.liveAnalysis?.depth?.let { if (it > 0) append("  ·  d$it") }
                if (lastReview != null && lastReview.quality != MoveQuality.BOOK) {
                    append("  ·  ${lastReview.quality.label}")
                }
            }
            Text(
                text = text.ifBlank { "Stockfish 19" },
                color = Color(0xFFB4BAC6),
                fontSize = 10.sp,
                maxLines = 1,
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(Modifier.height(if (landscape) 2.dp else 4.dp))

        if (variation != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Variation · ${variation.moveCount} moves", color = Accent, fontSize = 12.sp)
                TextButton(onClick = viewModel::undoVariation, enabled = variation.moveCount > 0) {
                    Text("Undo")
                }
                TextButton(onClick = viewModel::exitVariation) { Text("Exit") }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = { viewModel.setPly(0) },
                    enabled = ui.ply > 0,
                    modifier = Modifier
                        .size(if (landscape) 32.dp else 48.dp)
                        .background(SurfaceElevated, RoundedCornerShape(50))
                ) {
                    Icon(
                        Icons.Default.FirstPage,
                        contentDescription = "Start",
                        tint = if (ui.ply > 0) Accent else Accent.copy(alpha = 0.35f)
                    )
                }
                IconButton(
                    onClick = { viewModel.step(-1) },
                    enabled = ui.ply > 0,
                    modifier = Modifier
                        .size(if (landscape) 32.dp else 48.dp)
                        .background(SurfaceElevated, RoundedCornerShape(50))
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Previous",
                        tint = if (ui.ply > 0) Accent else Accent.copy(alpha = 0.35f)
                    )
                }
                Text(
                    text = "${ui.ply} / ${game.plies}",
                    fontSize = 11.sp,
                    color = Color(0xFFB4BAC6),
                    modifier = Modifier.width(if (landscape) 48.dp else 56.dp),
                    textAlign = TextAlign.Center
                )
                IconButton(
                    onClick = { viewModel.step(1) },
                    enabled = ui.ply < game.plies,
                    modifier = Modifier
                        .size(if (landscape) 32.dp else 48.dp)
                        .background(SurfaceElevated, RoundedCornerShape(50))
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = "Next",
                        tint = if (ui.ply < game.plies) Accent else Accent.copy(alpha = 0.35f)
                    )
                }
                IconButton(
                    onClick = { viewModel.setPly(game.plies) },
                    enabled = ui.ply < game.plies,
                    modifier = Modifier
                        .size(if (landscape) 32.dp else 48.dp)
                        .background(SurfaceElevated, RoundedCornerShape(50))
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.LastPage,
                        contentDescription = "End",
                        tint = if (ui.ply < game.plies) Accent else Accent.copy(alpha = 0.35f)
                    )
                }
            }
        }
    }
}

@Composable
private fun SidePanel(
    viewModel: ReviewViewModel,
    ui: UiState,
    onStartReview: () -> Unit,
    modifier: Modifier = Modifier
) {
    val game = ui.game ?: return
    Column(modifier = modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp)) {
        val variation = ui.variation
        if (variation != null) {
            Text("Variation from ply ${variation.anchorPly}", color = Accent, fontWeight = FontWeight.Bold)
            Text(
                "Tap a piece, then a highlighted square. Exit to return to the original game.",
                color = Color(0xFFB4BAC6),
                fontSize = 12.sp,
                modifier = Modifier.padding(vertical = 8.dp)
            )
            Column(Modifier.verticalScroll(rememberScrollState())) {
                variation.game.positions.drop(variation.anchorPly + 1).forEach { position ->
                    val side = if (position.playedBy == Side.WHITE) "White" else "Black"
                    Text("$side: ${position.san}", color = Color.White, modifier = Modifier.padding(vertical = 3.dp))
                }
            }
            return@Column
        }
        TextButton(onClick = viewModel::startVariation, enabled = !ui.isReviewing) {
            Text("Try a variation")
        }
        Row(Modifier.fillMaxWidth()) {
            ReviewTab.entries.forEach { tab ->
                Tab(
                    selected = ui.tab == tab,
                    onClick = { viewModel.setTab(tab) },
                    modifier = Modifier
                        .weight(1f)
                        .background(
                            if (ui.tab == tab) Accent.copy(alpha = 0.16f) else SurfaceElevated,
                            RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp)
                        ),
                    selectedContentColor = Accent,
                    unselectedContentColor = Color(0xFFB4BAC6),
                    text = {
                        Text(
                            when (tab) {
                                ReviewTab.MOVES -> "Moves"
                                ReviewTab.IDEAS -> "Ideas"
                                ReviewTab.REVIEW -> "Review"
                                ReviewTab.GRAPH -> "Graph"
                            },
                            fontSize = 12.sp,
                            fontWeight = if (ui.tab == tab) FontWeight.Bold else FontWeight.Normal
                        )
                    }
                )
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .background(Surface, RoundedCornerShape(bottomStart = 10.dp, bottomEnd = 10.dp))
        ) {
            when (ui.tab) {
                ReviewTab.MOVES -> MoveListTab(game, ui, viewModel::setPly)
                ReviewTab.IDEAS -> MoveIdeasTab(game, ui)
                ReviewTab.REVIEW ->                 ReviewTabContent(ui, viewModel, onStartReview)
                ReviewTab.GRAPH -> GraphTabContent(ui, viewModel::setPly)
            }
        }
    }
}

@Composable
private fun MoveIdeasTab(game: com.chess4me.app.data.LoadedGame, ui: UiState) {
    val analysis = ui.liveAnalysis ?: ui.analyses.getOrNull(ui.ply)
    val move = analysis?.bestMoveUci
    val details = remember(game, ui.ply, move) {
        mutableStateOf<Pair<MoveIdeasResult, String?>?>(null)
    }
    LaunchedEffect(game, ui.ply, move) {
        if (move != null) {
            details.value = withContext(Dispatchers.Default) {
                MoveIdeas.describe(game, ui.ply, move) to
                    ReviewEngine.bestMoveSan(game, ui.ply, move, game.positions[ui.ply].sideToMove)
            }
        }
    }
    val ideas = details.value?.first
    val san = details.value?.second
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp)
    ) {
        Text("Suggested move ideas", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
        Spacer(Modifier.height(6.dp))
        Text(
            "These are board features detected by the app, not Stockfish's reasoning. Attacks and protection may not be playable, for example when a piece is pinned.",
            color = Color(0xFFB4BAC6), fontSize = 11.sp, lineHeight = 16.sp
        )
        Spacer(Modifier.height(10.dp))
        when (ideas) {
            null -> Text(
                if (move != null) "Examining the suggested move."
                else if (ui.isAnalyzing || ui.isReviewing) "Waiting for analysis of this position."
                else "No suggested move is available for this position.",
                color = Color(0xFFB4BAC6), fontSize = 12.sp
            )
            MoveIdeasResult.Unavailable -> Text(
                "Could not examine the suggested move for this position.",
                color = Color(0xFFB4BAC6), fontSize = 12.sp
            )
            is MoveIdeasResult.Available -> {
                Text("Stockfish suggests ${san ?: move}", color = Accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                if (ideas.observations.isEmpty()) {
                    Text(
                        "No supported move features were detected. The move may have a subtler idea.",
                        color = Color(0xFFB4BAC6), fontSize = 12.sp
                    )
                } else {
                    ideas.observations.forEach {
                        Text("• $it", color = Color(0xFFD7DBE3), fontSize = 12.sp, lineHeight = 18.sp)
                        Spacer(Modifier.height(4.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun MoveListTab(game: com.chess4me.app.data.LoadedGame, ui: UiState, onSelectPly: (Int) -> Unit) {
    val movePairs = remember(game) { (0 until ceil(game.plies / 2.0).toInt()).toList() }
    val listState = rememberLazyListState()
    LaunchedEffect(ui.ply) {
        if (movePairs.isNotEmpty()) {
            listState.animateScrollToItem((ui.ply / 2).coerceIn(0, movePairs.lastIndex))
        }
    }
    val reviewByPly = ui.reviews.associateBy { it.ply }
    LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
        items(movePairs) { index ->
            val whitePly = index * 2 + 1
            val blackPly = index * 2 + 2
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(if (ui.ply == whitePly || ui.ply == blackPly) SurfaceElevated else Color.Transparent)
                    .padding(horizontal = 6.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${index + 1}.",
                    color = Color(0xFF8E96A5),
                    fontSize = 12.sp,
                    modifier = Modifier.width(30.dp)
                )
                MoveCell(
                    ply = whitePly,
                    san = game.positions.getOrNull(whitePly)?.san,
                    review = reviewByPly[whitePly],
                    selected = ui.ply == whitePly,
                    onClick = { onSelectPly(whitePly) },
                    modifier = Modifier.weight(1f)
                )
                MoveCell(
                    ply = blackPly,
                    san = game.positions.getOrNull(blackPly)?.san,
                    review = reviewByPly[blackPly],
                    selected = ui.ply == blackPly,
                    onClick = { onSelectPly(blackPly) },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun MoveCell(
    ply: Int,
    san: String?,
    review: com.chess4me.app.data.MoveReview?,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clickable { onClick() }
            .background(if (selected) Accent.copy(alpha = 0.22f) else Color.Transparent, RoundedCornerShape(4.dp))
            .padding(horizontal = 6.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = san ?: "",
            color = if (selected) Color.White else Color(0xFFD7DBE3),
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
        )
        if (review != null && review.quality.symbol.isNotEmpty()) {
            Spacer(Modifier.width(4.dp))
            Text(
                text = review.quality.symbol,
                color = Color(review.quality.color),
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun ReviewTabContent(ui: UiState, viewModel: ReviewViewModel, onStartReview: () -> Unit) {
    val summary = ui.summary
    var selectedSide by remember(ui.game) { mutableStateOf<Side?>(null) }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(12.dp)
    ) {
        if (ui.isReviewing) {
            Text(
                "Analyzing with Stockfish 19 · depth ${ui.depth}",
                fontSize = 13.sp,
                color = Color.White
            )
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                PawnLoadingAnimation()
            }
            Spacer(Modifier.height(6.dp))
            LinearProgressIndicator(
                progress = { ui.reviewProgress },
                modifier = Modifier.fillMaxWidth(),
                color = Accent
            )
            Spacer(Modifier.height(6.dp))
            Text(
                "${(ui.reviewProgress * 100).toInt()}% complete",
                fontSize = 11.sp,
                color = Color(0xFFB4BAC6)
            )
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = { viewModel.stopReview() }) {
                Icon(Icons.Default.Stop, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Stop")
            }
            Spacer(Modifier.height(10.dp))
        } else {
            Button(
                onClick = onStartReview,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = MaterialTheme.colorScheme.onPrimary)
            ) {
                Icon(Icons.Default.PlayArrow, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text(if (summary == null) "Analyze Game" else "Re-analyze Game")
            }
            Spacer(Modifier.height(10.dp))
        }

        if (summary == null) {
            Text(
                "Analyze the whole game to get accuracy for both players, move classifications, an evaluation graph, and best-move suggestions at every position.",
                fontSize = 12.sp,
                color = Color(0xFFB4BAC6),
                lineHeight = 18.sp
            )
            return@Column
        }

        val counts = remember(summary, selectedSide) { summary.moveCounts(selectedSide) }
        Row(Modifier.fillMaxWidth()) {
            AccuracyCard("White", summary.whiteAccuracy, selectedSide == Side.WHITE, {
                selectedSide = if (selectedSide == Side.WHITE) null else Side.WHITE
            }, Modifier.weight(1f))
            Spacer(Modifier.width(8.dp))
            AccuracyCard("Black", summary.blackAccuracy, selectedSide == Side.BLACK, {
                selectedSide = if (selectedSide == Side.BLACK) null else Side.BLACK
            }, Modifier.weight(1f))
        }
        Spacer(Modifier.height(10.dp))
        Text(
            when (selectedSide) {
                Side.WHITE -> "White move counts"
                Side.BLACK -> "Black move counts"
                else -> "Move counts (both players)"
            },
            fontSize = 12.sp, color = Color(0xFFB4BAC6), fontWeight = FontWeight.Bold
        )
        Text(
            "Tap an accuracy card to filter move counts.",
            fontSize = 11.sp, color = Color(0xFF8E96A5)
        )
        Spacer(Modifier.height(6.dp))
        MoveQuality.entries.forEach { q ->
            val count = counts[q] ?: 0
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(q.label, color = Color(q.color), fontSize = 12.sp, modifier = Modifier.weight(1f))
                Text("$count", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }

        val notable = summary.reviews.filter {
            it.quality == MoveQuality.BLUNDER || it.quality == MoveQuality.MISTAKE || it.quality == MoveQuality.INACCURACY
        }
        if (notable.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            Text("Key moments", fontSize = 12.sp, color = Color(0xFFB4BAC6), fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            notable.forEach { r ->
                val moveNum = (r.ply + 1) / 2
                val prefix = if (r.side == Side.WHITE) "$moveNum." else "$moveNum..."
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 3.dp)
                        .clickable { viewModel.setPly(r.ply) },
                    colors = CardDefaults.cardColors(containerColor = SurfaceElevated)
                ) {
                    Column(Modifier.padding(8.dp)) {
                        Text(
                            "$prefix ${r.san}  ·  ${r.quality.label} ${r.quality.symbol}",
                            color = Color(r.quality.color),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            "Eval ${r.evalBefore.display} → ${r.evalAfter.display}  ·  ${ReviewEngine.formatLoss(r.lossCp)}",
                            color = Color(0xFFC4C9D4),
                            fontSize = 11.sp
                        )
                        if (r.bestMoveSan != null) {
                            Text("Best was ${r.bestMoveSan}", color = Accent, fontSize = 11.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ArrowLegendDialog(onDismiss: () -> Unit) {
    val meanings = listOf(
        "Cyan" to "Best move (thickest arrow)",
        "Green" to "Second choice",
        "Orange" to "Third choice"
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Arrow colors") },
        text = {
            Column {
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                    Text("Arrow", fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(96.dp))
                    Text("Meaning", fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                }
                meanings.forEachIndexed { index, (name, meaning) ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(Modifier.width(96.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(12.dp).background(MoveArrowColors[index], RoundedCornerShape(3.dp)))
                            Spacer(Modifier.width(6.dp))
                            Text(name, fontSize = 13.sp)
                        }
                        Text(meaning, fontSize = 13.sp, modifier = Modifier.weight(1f))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}

@Composable
private fun PawnLoadingAnimation() {
    val frameSize = 192
    val frameCount = 57
    val columns = 8
    val spriteSheet = ImageBitmap.imageResource(id = R.drawable.pawn_load_sprite)
    var frame by remember { mutableIntStateOf(0) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(30L)
            frame = (frame + 1) % frameCount
        }
    }

    Canvas(Modifier.size(128.dp)) {
        drawImage(
            image = spriteSheet,
            srcOffset = IntOffset((frame % columns) * frameSize, (frame / columns) * frameSize),
            srcSize = IntSize(frameSize, frameSize),
            dstSize = IntSize(size.width.toInt(), size.height.toInt()),
            filterQuality = FilterQuality.High
        )
    }
}

@Composable
private fun AccuracyCard(
    label: String,
    accuracy: Double,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.toggleable(value = selected, role = Role.Checkbox, onValueChange = { onClick() }),
        border = if (selected) BorderStroke(1.dp, Accent) else null,
        colors = CardDefaults.cardColors(containerColor = SurfaceElevated)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(label, fontSize = 11.sp, color = Color(0xFFB4BAC6))
            Text(
                text = "${String.format(java.util.Locale.US, "%.1f", accuracy)}%",
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
            Text("accuracy", fontSize = 10.sp, color = Color(0xFF8E96A5))
        }
    }
}

@Composable
private fun GraphTabContent(ui: UiState, onSelectPly: (Int) -> Unit) {
    val summary = ui.summary
    val evals = summary?.evals ?: emptyList()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(12.dp)
    ) {
        Text("Evaluation (White's perspective)", fontSize = 13.sp, color = Color.White, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        EvalGraph(evals = evals, currentPly = ui.ply, onSelectPly = onSelectPly)
        Spacer(Modifier.height(10.dp))
        Text(
            "Above the center line favors White; below favors Black. Tap the graph to jump to that move. Run Analyze Game to build the full evaluation curve.",
            fontSize = 11.sp,
            color = Color(0xFFB4BAC6),
            lineHeight = 16.sp
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PgnDialog(
    text: String,
    onTextChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onLoad: () -> Unit,
    onPickFile: () -> Unit,
    onSample: (PgnLoader.SampleGame) -> Unit
) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Import PGN") },
        text = {
            Column {
                OutlinedTextField(
                    value = text,
                    onValueChange = onTextChange,
                    label = { Text("Paste PGN moves and headers") },
                    modifier = Modifier.fillMaxWidth().height(180.dp),
                    maxLines = 12
                )
                Spacer(Modifier.height(8.dp))
                Row {
                    OutlinedButton(onClick = {
                        val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE)
                            as? android.content.ClipboardManager
                        val clip = cm?.primaryClip?.getItemAt(0)?.text?.toString()
                        if (clip != null) onTextChange(clip)
                    }) { Text("Paste", fontSize = 12.sp) }
                    Spacer(Modifier.width(8.dp))
                    OutlinedButton(onClick = onPickFile) { Text("Open .pgn file", fontSize = 12.sp) }
                }
                Spacer(Modifier.height(8.dp))
                Text("Sample games", fontSize = 11.sp, color = Color(0xFFB4BAC6))
                PgnLoader.SAMPLE_GAMES.forEach { sample ->
                    Text(
                        text = "• ${sample.title}",
                        color = Accent,
                        fontSize = 11.sp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSample(sample) }
                            .padding(vertical = 3.dp)
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = onLoad, enabled = text.isNotBlank()) { Text("Load Game") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun StylePreview(label: String, content: @Composable () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier.size(56.dp).clip(RoundedCornerShape(4.dp)),
            contentAlignment = Alignment.Center
        ) {
            content()
        }
        Text(label, fontSize = 11.sp)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsDialog(
    depth: Int,
    threads: Int,
    boardStyle: BoardStyle,
    pieceStyle: PieceStyle,
    flipped: Boolean,
    showMoveArrows: Boolean,
    onDepth: (Int) -> Unit,
    onThreads: (Int) -> Unit,
    onBoardStyle: (BoardStyle) -> Unit,
    onPieceStyle: (PieceStyle) -> Unit,
    onShowMoveArrows: (Boolean) -> Unit,
    onOpenChessComImport: () -> Unit,
    onDismiss: () -> Unit
) {
    var showArrowLegend by remember { mutableStateOf(false) }
    if (showArrowLegend) {
        ArrowLegendDialog(onDismiss = { showArrowLegend = false })
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Display & Engine Settings") },
        text = {
            Column(Modifier.heightIn(max = 560.dp).verticalScroll(rememberScrollState())) {
                Text("Board style", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    BoardStyle.entries.filter { it.selectable }.forEach { style ->
                        FilterChip(
                            selected = boardStyle == style,
                            onClick = { onBoardStyle(style) },
                            label = { Text(style.label, fontSize = 12.sp) }
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    StylePreview("Black square") {
                        BoardSquarePreview(boardStyle, light = false, modifier = Modifier.fillMaxSize())
                    }
                    StylePreview("White square") {
                        BoardSquarePreview(boardStyle, light = true, modifier = Modifier.fillMaxSize())
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text("Piece style", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    PieceStyle.entries.forEach { style ->
                        FilterChip(
                            selected = pieceStyle == style,
                            onClick = { onPieceStyle(style) },
                            label = { Text(style.label, fontSize = 12.sp) }
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    StylePreview("Black pawn") {
                        BoardSquarePreview(boardStyle, light = true, modifier = Modifier.fillMaxSize())
                        BoardPiece(Piece.BLACK_PAWN, pieceStyle, flipped, Modifier.fillMaxSize())
                    }
                    StylePreview("White pawn") {
                        BoardSquarePreview(boardStyle, light = false, modifier = Modifier.fillMaxSize())
                        BoardPiece(Piece.WHITE_PAWN, pieceStyle, flipped, Modifier.fillMaxSize())
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Show best-move arrows", fontSize = 13.sp, modifier = Modifier.weight(1f, fill = false))
                    IconButton(onClick = { showArrowLegend = true }) {
                        Icon(
                            Icons.Default.Info,
                            contentDescription = "What the arrow colors mean",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    Switch(
                        checked = showMoveArrows,
                        onCheckedChange = onShowMoveArrows
                    )
                }
                Spacer(Modifier.height(12.dp))
                Text("Analysis depth", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(10, 12, 14, 16, 18, 20).forEach { d ->
                        FilterChip(
                            selected = depth == d,
                            onClick = { onDepth(d) },
                            label = { Text("$d", fontSize = 12.sp) }
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text("Threads: $threads", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                Text(
                    "Higher depth and more threads give stronger analysis but use more battery and take longer.",
                    fontSize = 11.sp,
                    color = Color(0xFFB4BAC6)
                )
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    (1..4).forEach { t ->
                        FilterChip(
                            selected = threads == t,
                            onClick = { onThreads(t) },
                            label = { Text("$t", fontSize = 12.sp) }
                        )
                    }
                }
                Spacer(Modifier.height(18.dp))
                OutlinedButton(onClick = onOpenChessComImport, modifier = Modifier.fillMaxWidth()) {
                    Text("Chess.com auto-import")
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChessComImportScreen(
    chessComUsernames: List<String>,
    chessComSyncEnabled: Boolean,
    chessComScanFrequency: ChessComScanFrequency,
    chessComSyncMessage: String?,
    chessComSavedGames: List<SavedChessComGame>,
    onEnableChessComSync: (List<String>, ChessComScanFrequency) -> Unit,
    onDisableChessComSync: () -> Unit,
    onCheckChessComNow: () -> Unit,
    onOpenGame: (String) -> Unit,
    onDeleteGame: (String) -> Unit,
    onBack: () -> Unit
) {
    var usernameFields by remember(chessComUsernames) {
        val initialUsernames = chessComUsernames.take(3)
        mutableStateOf(initialUsernames + List(3 - initialUsernames.size) { "" })
    }
    var scanFrequency by remember(chessComScanFrequency) { mutableStateOf(chessComScanFrequency) }
    var gameToDelete by remember { mutableStateOf<SavedChessComGame?>(null) }
    gameToDelete?.let { game ->
        AlertDialog(
            onDismissRequest = { gameToDelete = null },
            title = { Text("Delete saved game?") },
            text = {
                Text(if (game.black.isBlank()) game.white else "${game.white} vs ${game.black}")
            },
            confirmButton = {
                TextButton(onClick = {
                    onDeleteGame(game.gameId)
                    gameToDelete = null
                }) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { gameToDelete = null }) { Text("Cancel") }
            }
        )
    }
    Column(
        modifier = Modifier.fillMaxSize().background(Surface)
    ) {
        TopAppBar(
            title = { Text("Chess.com auto-import") },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = Surface,
                titleContentColor = Color.White
            )
        )
        Column(
            modifier = Modifier.fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                "Monitors up to three public Chess.com usernames on your selected schedule. The first username is required; no password is used. The first check alerts only for the newest existing game per username. Later completed games trigger notifications. Saved games are kept for up to 3 days, with at most 30 kept (oldest removed first). You can also delete a game using the trash button. Tap a notification to load its PGN, then choose Analyze Game.",
                fontSize = 13.sp,
                color = Color(0xFFB4BAC6),
                lineHeight = 19.sp
            )
            Text("Scan frequency", fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ChessComScanFrequency.entries.forEach { frequency ->
                    FilterChip(
                        selected = scanFrequency == frequency,
                        onClick = { scanFrequency = frequency },
                        label = { Text(frequency.label) }
                    )
                }
            }
            Text(
                "Frequent checks are best-effort; Android may defer them, and Chess.com may cache archive data for up to a day.",
                fontSize = 12.sp,
                color = Color(0xFFB4BAC6),
                lineHeight = 17.sp
            )
            usernameFields.forEachIndexed { index, username ->
                OutlinedTextField(
                    value = username,
                    onValueChange = { updatedUsername ->
                        usernameFields = usernameFields.toMutableList().also { it[index] = updatedUsername }
                    },
                    label = {
                        Text(if (index == 0) "Chess.com username 1 (required)" else "Chess.com username ${index + 1} (optional)")
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Button(
                onClick = { onEnableChessComSync(usernameFields, scanFrequency) },
                enabled = usernameFields.first().isNotBlank(),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Save & Enable")
            }
            if (chessComSyncEnabled) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(onClick = onCheckChessComNow, modifier = Modifier.weight(1f)) {
                        Text("Check now")
                    }
                    OutlinedButton(onClick = onDisableChessComSync, modifier = Modifier.weight(1f)) {
                        Text("Turn off")
                    }
                }
            }
            val configuredUsernames = chessComUsernames.filter(String::isNotBlank)
            Text(
                if (chessComSyncEnabled) {
                    "Monitoring ${configuredUsernames.joinToString { "@$it" }}"
                } else {
                    "Automatic checks are off."
                },
                fontSize = 13.sp,
                color = if (chessComSyncEnabled) Accent else Color(0xFFB4BAC6)
            )
            if (!chessComSyncMessage.isNullOrBlank()) {
                Text(chessComSyncMessage, fontSize = 13.sp, color = Color(0xFFB4BAC6))
            }
            Text(
                "Saved games (${chessComSavedGames.size})",
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold
            )
            if (chessComSavedGames.isEmpty()) {
                Text("No saved games yet.", fontSize = 13.sp, color = Color(0xFFB4BAC6))
            } else {
                chessComSavedGames.groupBy { it.username }.forEach { (username, games) ->
                    Text(
                        if (username == "Unknown username") username else "@$username",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = Accent
                    )
                    games.forEach { game ->
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = SurfaceElevated)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(
                                    Modifier.weight(1f)
                                        .clickable { onOpenGame(game.gameId) }
                                        .padding(12.dp)
                                ) {
                                    Text(
                                        if (game.black.isBlank()) game.white else "${game.white} vs ${game.black}",
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
                                            .format(Date(game.completedAtMillis)),
                                        fontSize = 12.sp,
                                        color = Color(0xFFB4BAC6)
                                    )
                                    Text("Tap to open and analyze", fontSize = 11.sp, color = Accent)
                                }
                                IconButton(onClick = { gameToDelete = game }) {
                                    Icon(
                                        Icons.Filled.Delete,
                                        contentDescription = "Delete saved game ${game.white} vs ${game.black}",
                                        tint = Color(0xFFB4BAC6)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LicenseDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("About & License") },
        text = {
            Column {
                Text(
                    "Chess4Me bundles the official Stockfish 19 Android binaries (arm64-v8a and armeabi-v7a), released September 5, 2026.",
                    fontSize = 13.sp
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "Stockfish is free software licensed under the GNU General Public License v3. The full license text is included in the app as STOCKFISH-LICENSE.txt. Source code: github.com/official-stockfish/Stockfish (tag sf_19).",
                    fontSize = 12.sp,
                    color = Color(0xFFC4C9D4)
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "Chess logic and PGN parsing: chesslib (Apache-2.0). Classic piece art: Cburnett (CC BY-SA 3.0). Pixel pieces and board skins use artwork supplied with this project. Top-down material boards and pieces: Screaming Brain Studios, CC0 1.0.",
                    fontSize = 11.sp,
                    color = Color(0xFF8E96A5)
                )
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("OK") } }
    )
}
