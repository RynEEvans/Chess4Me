package com.chess4me.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.chess4me.app.R
import com.chess4me.app.data.EngineCandidate
import com.chess4me.app.data.GamePosition
import com.chess4me.app.data.MoveQuality
import com.chess4me.app.data.WhiteEval
import com.chess4me.app.data.uciToSquare
import com.chess4me.app.ui.theme.BestMoveHighlight
import com.chess4me.app.ui.theme.BoardDark
import com.chess4me.app.ui.theme.BoardLight
import com.chess4me.app.ui.theme.LastMoveHighlight
import com.chess4me.app.ui.theme.Accent
import com.chess4me.app.ui.theme.SurfaceElevated
import com.github.bhlangonijr.chesslib.Piece
import com.github.bhlangonijr.chesslib.Side
import com.github.bhlangonijr.chesslib.Square
import java.util.Locale

enum class BoardStyle(
    val label: String,
    val imageRes: Int? = null,
    val hasFrame: Boolean = false,
    val cropBottom: Boolean = false,
    val selectable: Boolean = true
) {
    CLASSIC("Classic"),
    COPPER("Copper", R.drawable.board_art_copper),
    GREEN("Green", R.drawable.board_art_green),
    COPPER_FRAME("Copper frame", R.drawable.board_art_copper_frame, hasFrame = true),
    GREEN_FRAME("Green frame", R.drawable.board_art_green_frame, hasFrame = true),
    GLASS_MARBLE("Glass", R.drawable.board_top_glass_marble, cropBottom = true),
    GLASS_STONE("Glass / Stone", R.drawable.board_top_glass_stone, cropBottom = true, selectable = false),
    GLASS_WOOD("Glass / Wood", R.drawable.board_top_glass_wood, cropBottom = true, selectable = false),
    MARBLE_MARBLE("Marble", R.drawable.board_top_marble_marble, cropBottom = true),
    MARBLE_STONE("Marble / Stone", R.drawable.board_top_marble_stone, cropBottom = true, selectable = false),
    MARBLE_WOOD("Marble / Wood", R.drawable.board_top_marble_wood, cropBottom = true, selectable = false),
    PLASTIC_MARBLE("Plastic", R.drawable.board_top_plastic_marble, cropBottom = true),
    PLASTIC_METAL("Plastic / Metal", R.drawable.board_top_plastic_metal, cropBottom = true, selectable = false),
    PLASTIC_WOOD("Plastic / Wood", R.drawable.board_top_plastic_wood, cropBottom = true, selectable = false),
    WOOD_MARBLE("Wood", R.drawable.board_top_wood_marble, cropBottom = true),
    WOOD_METAL("Wood / Metal", R.drawable.board_top_wood_metal, cropBottom = true, selectable = false),
    WOOD_WOOD("Wood / Wood", R.drawable.board_top_wood_wood, cropBottom = true, selectable = false);

    fun canonical(): BoardStyle = when (this) {
        GLASS_STONE, GLASS_WOOD -> GLASS_MARBLE
        MARBLE_STONE, MARBLE_WOOD -> MARBLE_MARBLE
        PLASTIC_METAL, PLASTIC_WOOD -> PLASTIC_MARBLE
        WOOD_METAL, WOOD_WOOD -> WOOD_MARBLE
        else -> this
    }
}

enum class PieceStyle(
    val label: String,
    private val whitePieces: IntArray,
    private val blackPieces: IntArray,
    val usesMountedCells: Boolean = false,
    private val pixelSpriteRowOffset: Int? = null
) {
    CLASSIC(
        "Classic",
        intArrayOf(
            R.drawable.piece_white_k, R.drawable.piece_white_q, R.drawable.piece_white_r,
            R.drawable.piece_white_b, R.drawable.piece_white_n, R.drawable.piece_white_p
        ),
        intArrayOf(
            R.drawable.piece_black_k, R.drawable.piece_black_q, R.drawable.piece_black_r,
            R.drawable.piece_black_b, R.drawable.piece_black_n, R.drawable.piece_black_p
        )
    ),
    MARBLE(
        "Marble",
        intArrayOf(
            R.drawable.piece_marble_white_k, R.drawable.piece_marble_white_q, R.drawable.piece_marble_white_r,
            R.drawable.piece_marble_white_b, R.drawable.piece_marble_white_n, R.drawable.piece_marble_white_p
        ),
        intArrayOf(
            R.drawable.piece_marble_black_k, R.drawable.piece_marble_black_q, R.drawable.piece_marble_black_r,
            R.drawable.piece_marble_black_b, R.drawable.piece_marble_black_n, R.drawable.piece_marble_black_p
        )
    ),
    PLASTIC(
        "Plastic",
        intArrayOf(
            R.drawable.piece_plastic_white_k, R.drawable.piece_plastic_white_q, R.drawable.piece_plastic_white_r,
            R.drawable.piece_plastic_white_b, R.drawable.piece_plastic_white_n, R.drawable.piece_plastic_white_p
        ),
        intArrayOf(
            R.drawable.piece_plastic_black_k, R.drawable.piece_plastic_black_q, R.drawable.piece_plastic_black_r,
            R.drawable.piece_plastic_black_b, R.drawable.piece_plastic_black_n, R.drawable.piece_plastic_black_p
        )
    ),
    RUST(
        "Rust",
        intArrayOf(
            R.drawable.piece_rust_white_k, R.drawable.piece_rust_white_q, R.drawable.piece_rust_white_r,
            R.drawable.piece_rust_white_b, R.drawable.piece_rust_white_n, R.drawable.piece_rust_white_p
        ),
        intArrayOf(
            R.drawable.piece_rust_black_k, R.drawable.piece_rust_black_q, R.drawable.piece_rust_black_r,
            R.drawable.piece_rust_black_b, R.drawable.piece_rust_black_n, R.drawable.piece_rust_black_p
        )
    ),
    WOOD(
        "Wood",
        intArrayOf(
            R.drawable.piece_wood_white_k, R.drawable.piece_wood_white_q, R.drawable.piece_wood_white_r,
            R.drawable.piece_wood_white_b, R.drawable.piece_wood_white_n, R.drawable.piece_wood_white_p
        ),
        intArrayOf(
            R.drawable.piece_wood_black_k, R.drawable.piece_wood_black_q, R.drawable.piece_wood_black_r,
            R.drawable.piece_wood_black_b, R.drawable.piece_wood_black_n, R.drawable.piece_wood_black_p
        )
    ),
    MOUNTED(
        "Mounted",
        intArrayOf(
            R.drawable.piece_white_mounted_k, R.drawable.piece_white_mounted_q, R.drawable.piece_white_mounted_r,
            R.drawable.piece_white_mounted_b, R.drawable.piece_white_mounted_n, R.drawable.piece_white_mounted_p
        ),
        intArrayOf(
            R.drawable.piece_dark_mounted_k, R.drawable.piece_dark_mounted_q, R.drawable.piece_dark_mounted_r,
            R.drawable.piece_dark_mounted_b, R.drawable.piece_dark_mounted_n, R.drawable.piece_dark_mounted_p
        ),
        usesMountedCells = true
    ),
    PIXEL(
        "Pixel",
        IntArray(6) { R.drawable.piece_pixel_sheet },
        IntArray(6) { R.drawable.piece_pixel_sheet },
        pixelSpriteRowOffset = 6
    ),
    PIXEL_BLUE_GREEN(
        "Pixel blue / green",
        IntArray(6) { R.drawable.piece_pixel_sheet },
        IntArray(6) { R.drawable.piece_pixel_sheet },
        pixelSpriteRowOffset = 0
    );

    companion object {
        fun fromSavedName(name: String?): PieceStyle =
            when (name) {
                "DARK_MOUNTED", "WHITE_MOUNTED" -> MOUNTED
                else -> entries.firstOrNull { it.name == name } ?: CLASSIC
            }
    }

    internal fun pixelSpriteOffset(piece: Piece): IntOffset? {
        val baseRow = pixelSpriteRowOffset ?: return null
        val (column, row) = when (piece) {
            Piece.WHITE_PAWN -> 2 to 0
            Piece.WHITE_ROOK -> 2 to 1
            Piece.WHITE_KNIGHT -> 2 to 2
            Piece.WHITE_BISHOP -> 2 to 3
            Piece.WHITE_KING -> 2 to 4
            Piece.WHITE_QUEEN -> 2 to 5
            Piece.BLACK_PAWN -> 7 to 0
            Piece.BLACK_ROOK -> 7 to 1
            Piece.BLACK_KNIGHT -> 7 to 2
            Piece.BLACK_BISHOP -> 7 to 3
            Piece.BLACK_KING -> 7 to 4
            Piece.BLACK_QUEEN -> 7 to 5
            else -> return null
        }
        return IntOffset(column * 16, (baseRow + row) * 16)
    }

    fun drawableFor(piece: Piece): Int? {
        val (index, resources) = when (piece) {
            Piece.WHITE_KING -> 0 to whitePieces
            Piece.WHITE_QUEEN -> 1 to whitePieces
            Piece.WHITE_ROOK -> 2 to whitePieces
            Piece.WHITE_BISHOP -> 3 to whitePieces
            Piece.WHITE_KNIGHT -> 4 to whitePieces
            Piece.WHITE_PAWN -> 5 to whitePieces
            Piece.BLACK_KING -> 0 to blackPieces
            Piece.BLACK_QUEEN -> 1 to blackPieces
            Piece.BLACK_ROOK -> 2 to blackPieces
            Piece.BLACK_BISHOP -> 3 to blackPieces
            Piece.BLACK_KNIGHT -> 4 to blackPieces
            Piece.BLACK_PAWN -> 5 to blackPieces
            else -> return null
        }
        return resources.getOrNull(index)
    }
}

@Composable
internal fun BoardSquarePreview(style: BoardStyle, light: Boolean, modifier: Modifier = Modifier) {
    val resourceId = style.imageRes
    if (resourceId == null) {
        Box(modifier.background(if (light) BoardLight else BoardDark))
    } else {
        val image = ImageBitmap.imageResource(resourceId)
        val (offset, squareSize) = boardSquareSource(image.width, style.hasFrame, light)
        Canvas(modifier = modifier) {
            drawImage(
                image = image,
                srcOffset = offset,
                srcSize = IntSize(squareSize, squareSize),
                dstSize = IntSize(size.width.toInt(), size.height.toInt()),
                filterQuality = FilterQuality.None
            )
        }
    }
}

internal fun boardSquareSource(imageWidth: Int, hasFrame: Boolean, light: Boolean): Pair<IntOffset, Int> {
    val inset = if (hasFrame) imageWidth * 8 / 176 else 0
    val squareSize = (imageWidth - 2 * inset) / 8
    return IntOffset(inset + if (light) 0 else squareSize, inset) to squareSize
}

@Composable
internal fun BoardPiece(
    piece: Piece,
    style: PieceStyle,
    flipped: Boolean,
    modifier: Modifier = Modifier
) {
    style.drawableFor(piece)?.let { res ->
        val pixelOffset = style.pixelSpriteOffset(piece)
        if (pixelOffset != null) {
            PixelSpritePiece(res, pixelOffset, modifier.padding(1.dp))
        } else if (style.usesMountedCells) {
            MountedSpritePiece(res, piece.pieceSide, flipped, modifier.padding(1.dp))
        } else {
            Image(
                painter = painterResource(res),
                contentDescription = null,
                modifier = modifier.padding(1.dp),
                contentScale = ContentScale.Fit
            )
        }
    }
}

@Composable
private fun PixelSpritePiece(
    resourceId: Int,
    sourceOffset: IntOffset,
    modifier: Modifier = Modifier
) {
    val spriteSheet = ImageBitmap.imageResource(resourceId)
    Canvas(modifier = modifier) {
        drawImage(
            image = spriteSheet,
            srcOffset = sourceOffset,
            srcSize = IntSize(16, 16),
            dstSize = IntSize(size.width.toInt(), size.height.toInt()),
            filterQuality = FilterQuality.None
        )
    }
}

@Composable
private fun MountedSpritePiece(
    resourceId: Int,
    side: Side,
    flipped: Boolean,
    modifier: Modifier = Modifier
) {
    val spriteSheet = ImageBitmap.imageResource(resourceId)
    val cellSize = spriteSheet.width / 4

    Canvas(modifier = modifier) {
        val (destinationOffset, destinationSize) = mountedSpriteDestination(
            IntSize(size.width.toInt(), size.height.toInt())
        )
        drawImage(
            image = spriteSheet,
            srcOffset = mountedSpriteOffset(side, flipped, cellSize),
            srcSize = IntSize(cellSize, cellSize),
            dstOffset = destinationOffset,
            dstSize = destinationSize,
            filterQuality = FilterQuality.None
        )
    }
}

internal fun mountedSpriteDestination(cellSize: IntSize): Pair<IntOffset, IntSize> =
    IntOffset(-cellSize.width / 2, -cellSize.height / 2) to
        IntSize(cellSize.width * 2, cellSize.height * 2)

internal fun mountedSpriteOffset(side: Side, flipped: Boolean, cellSize: Int): IntOffset =
    IntOffset(if ((side == Side.WHITE) != flipped) 2 * cellSize else 0, 0)

internal fun displayCoords(square: Square, flipped: Boolean): Pair<Int, Int> {
    val value = square.value().lowercase(Locale.ROOT)
    val file = value[0] - 'a'
    val rank = value[1] - '1'
    val col = if (flipped) 7 - file else file
    val row = if (flipped) rank else 7 - rank
    return col to row
}

/** Arrow colors in engine rank order: best, second, third. */
internal val MoveArrowColors = listOf(
    Color(0xD926C6DA),
    Color(0xAA66BB6A),
    Color(0xAAFFB74D)
)

/** Center of a square given as the (column, row) pair returned by [displayCoords]. */
internal fun squareCenter(coords: Pair<Int, Int>, cell: Float): Offset {
    val (col, row) = coords
    return Offset((col + 0.5f) * cell, (row + 0.5f) * cell)
}

@Composable
fun BoardPanel(
    position: GamePosition,
    flipped: Boolean,
    eval: WhiteEval?,
    bestMoveUci: String?,
    blunderSquare: Square? = null,
    suggestedMoves: List<EngineCandidate> = emptyList(),
    showMoveArrows: Boolean = true,
    boardStyle: BoardStyle = BoardStyle.CLASSIC,
    pieceStyle: PieceStyle = PieceStyle.CLASSIC,
    showBestMoveSquares: Boolean = true,
    showLastMoveSquares: Boolean = true,
    selectedSquare: Square? = null,
    legalDestinations: Set<Square> = emptySet(),
    onSquareClick: ((Square) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val barWidth = 20.dp
    BoxWithConstraints(
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        val availableWidth = maxWidth - barWidth - 6.dp
        val availableHeight = maxHeight
        val isLandscape = availableWidth > availableHeight * 1.1f
        val size: Dp = if (isLandscape) {
            minOf(availableWidth, availableHeight)
        } else {
            minOf(availableWidth, availableHeight)
        }
        Row(
            modifier = Modifier.height(size),
            verticalAlignment = Alignment.Top
        ) {
            EvalBar(eval = eval, modifier = Modifier.width(barWidth).fillMaxHeight())
            Spacer(modifier = Modifier.width(6.dp))
            ChessBoard(
                position = position,
                flipped = flipped,
                bestMoveUci = bestMoveUci,
                blunderSquare = blunderSquare,
                suggestedMoves = suggestedMoves,
                showMoveArrows = showMoveArrows,
                boardStyle = boardStyle,
                pieceStyle = pieceStyle,
                showBestMoveSquares = showBestMoveSquares,
                showLastMoveSquares = showLastMoveSquares,
                selectedSquare = selectedSquare,
                legalDestinations = legalDestinations,
                onSquareClick = onSquareClick,
                modifier = Modifier.size(size)
            )
        }
    }
}

@Composable
private fun EvalBar(eval: WhiteEval?, modifier: Modifier = Modifier) {
    val share = eval?.whiteShare() ?: 0.5
    androidx.compose.foundation.Canvas(
        modifier = modifier.clip(RoundedCornerShape(4.dp))
    ) {
        val h = size.height
        val w = size.width
        drawRect(color = Color(0xFF22252C))
        val whiteHeight = h * share.toFloat()
        drawRect(
            color = Color(0xFFF2F2EC),
            topLeft = Offset(0f, h - whiteHeight),
            size = androidx.compose.ui.geometry.Size(w, whiteHeight)
        )
        drawLine(
            color = Color(0xFF9E9E9E),
            start = Offset(0f, h / 2),
            end = Offset(w, h / 2),
            strokeWidth = 1.dp.toPx()
        )
    }
}

@Composable
private fun ChessBoard(
    position: GamePosition,
    flipped: Boolean,
    bestMoveUci: String?,
    blunderSquare: Square?,
    suggestedMoves: List<EngineCandidate>,
    showMoveArrows: Boolean,
    boardStyle: BoardStyle,
    pieceStyle: PieceStyle,
    showBestMoveSquares: Boolean,
    showLastMoveSquares: Boolean,
    selectedSquare: Square?,
    legalDestinations: Set<Square>,
    onSquareClick: ((Square) -> Unit)?,
    modifier: Modifier = Modifier
) {
    val ranks = if (flipped) (1..8) else (8 downTo 1)
    val files = if (flipped) ('h' downTo 'a') else ('a'..'h')

    // Note: position.from and position.to represent the move THAT LED TO this position
    // So they are correct for highlighting the last move played
    val lastFrom = position.from?.takeIf { showLastMoveSquares }?.let { displayCoords(it, flipped) }
    val lastTo = position.to?.takeIf { showLastMoveSquares }?.let { displayCoords(it, flipped) }
    val blunder = blunderSquare?.let { displayCoords(it, flipped) }
    val bestFrom = bestMoveUci?.takeIf { showBestMoveSquares }?.let { uciToSquare(it, 0) }?.let { displayCoords(it, flipped) }
    val bestTo = bestMoveUci?.takeIf { showBestMoveSquares }?.let { uciToSquare(it, 1) }?.let { displayCoords(it, flipped) }

    BoxWithConstraints(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(Color(0xFF33373F))
    ) {
        boardStyle.imageRes?.let { imageRes ->
            Image(
                painter = painterResource(imageRes),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = if (boardStyle.cropBottom) ContentScale.Crop else ContentScale.FillBounds,
                alignment = Alignment.TopCenter
            )
        }
        val inset = if (boardStyle.hasFrame) maxWidth * (8f / 176f) else 0.dp
        Box(modifier = Modifier.fillMaxSize().padding(inset)) {
            Column(modifier = Modifier.fillMaxSize()) {
                for ((row, rank) in ranks.withIndex()) {
                    Row(modifier = Modifier.weight(1f)) {
                        for ((col, file) in files.withIndex()) {
                            val square = Square.fromValue("$file$rank".uppercase(Locale.ROOT))
                            val light = (row + col) % 2 == 0
                            val base = if (light) BoardLight else BoardDark
                            val isLast = (col to row) == lastFrom || (col to row) == lastTo
                            val isBlunder = (col to row) == blunder
                            val isBest = (col to row) == bestFrom || (col to row) == bestTo
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .background(
                                        when {
                                            square == selectedSquare -> Accent.copy(alpha = 0.75f)
                                            isBlunder -> Color(MoveQuality.BLUNDER.color).copy(alpha = 0.72f)
                                            isBest -> BestMoveHighlight.copy(alpha = 0.55f)
                                            isLast -> LastMoveHighlight.copy(alpha = 0.72f)
                                            boardStyle.imageRes == null -> base
                                            else -> Color.Transparent
                                        }
                                    )
                                    .then(
                                        if (onSquareClick != null) {
                                            Modifier
                                                .semantics { contentDescription = "Square $file$rank" }
                                                .clickable { onSquareClick(square) }
                                        } else {
                                            Modifier
                                        }
                                    )
                            ) {
                                val piece = position.board[8 - rank][file - 'a']
                                BoardPiece(piece, pieceStyle, flipped, Modifier.fillMaxSize())
                                if (square in legalDestinations) {
                                    Box(
                                        Modifier.fillMaxSize(0.28f)
                                            .align(Alignment.Center)
                                            .background(Color.Black.copy(alpha = 0.45f), CircleShape)
                                    )
                                }
                                if (col == 0) {
                                    Text(
                                        text = "$rank",
                                        color = if (light) BoardDark else BoardLight,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(start = 2.dp, top = 1.dp)
                                    )
                                }
                                if (row == 7) {
                                    Text(
                                        text = "$file",
                                        color = if (light) BoardDark else BoardLight,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(start = 2.dp, bottom = 1.dp)
                                            .align(Alignment.BottomStart)
                                    )
                                }
                            }
                        }
                    }
                }
            }
            val arrowMoves = if (showMoveArrows) {
                (listOfNotNull(bestMoveUci) + suggestedMoves.map { it.moveUci })
                    .distinct()
                    .take(3)
            } else {
                emptyList()
            }
            if (arrowMoves.isNotEmpty()) {
                androidx.compose.foundation.Canvas(modifier = Modifier.matchParentSize()) {
                    val cell = size.width / 8f
                    arrowMoves.forEachIndexed { index, uci ->
                        val from = uciToSquare(uci, 0)?.let { displayCoords(it, flipped) } ?: return@forEachIndexed
                        val to = uciToSquare(uci, 1)?.let { displayCoords(it, flipped) } ?: return@forEachIndexed
                        val start = squareCenter(from, cell)
                        val end = squareCenter(to, cell)
                        val color = MoveArrowColors[index]
                        drawLine(
                            color = color,
                            start = start,
                            end = end,
                            strokeWidth = cell * if (index == 0) 0.12f else 0.085f,
                            cap = StrokeCap.Round
                        )
                        val angle = kotlin.math.atan2(end.y - start.y, end.x - start.x)
                        val headLen = cell * 0.3f
                        val wing = 0.52f
                        val p1 = Offset(
                            end.x - headLen * kotlin.math.cos(angle - wing),
                            end.y - headLen * kotlin.math.sin(angle - wing)
                        )
                        val p2 = Offset(
                            end.x - headLen * kotlin.math.cos(angle + wing),
                            end.y - headLen * kotlin.math.sin(angle + wing)
                        )
                        val path = Path().apply {
                            moveTo(end.x, end.y)
                            lineTo(p1.x, p1.y)
                            lineTo(p2.x, p2.y)
                            close()
                        }
                        drawPath(path, color = color)
                    }
                }
            }
        }
    }
}

@Composable
fun FullscreenBoardDialog(
    position: GamePosition,
    flipped: Boolean,
    eval: WhiteEval?,
    bestMoveUci: String?,
    blunderSquare: Square? = null,
    suggestedMoves: List<EngineCandidate>,
    showMoveArrows: Boolean,
    boardStyle: BoardStyle,
    pieceStyle: PieceStyle,
    ply: Int,
    totalPlies: Int,
    minPly: Int = 0,
    selectedSquare: Square? = null,
    legalDestinations: Set<Square> = emptySet(),
    onSquareClick: ((Square) -> Unit)? = null,
    onStep: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        BoxWithConstraints(
            modifier = Modifier.fillMaxSize().background(Color(0xFF111318))
        ) {
            val boardSize = minOf(maxWidth - 42.dp, maxHeight - 88.dp).coerceAtLeast(120.dp)
            Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    EvalBar(eval = eval, modifier = Modifier.width(20.dp).height(boardSize))
                    Spacer(Modifier.width(6.dp))
                    ChessBoard(
                        position = position,
                        flipped = flipped,
                        bestMoveUci = bestMoveUci,
                        blunderSquare = blunderSquare,
                        suggestedMoves = suggestedMoves,
                        showMoveArrows = showMoveArrows,
                        boardStyle = boardStyle,
                        pieceStyle = pieceStyle,
                        showBestMoveSquares = true,
                        showLastMoveSquares = true,
                        selectedSquare = selectedSquare,
                        legalDestinations = legalDestinations,
                        onSquareClick = onSquareClick,
                        modifier = Modifier.size(boardSize)
                    )
                }
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.width(boardSize),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { onStep(-1) },
                        enabled = ply > minPly,
                        modifier = Modifier
                            .size(48.dp)
                            .background(SurfaceElevated, RoundedCornerShape(50))
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Previous move",
                            tint = if (ply > minPly) Accent else Accent.copy(alpha = 0.35f)
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    IconButton(
                        onClick = { onStep(1) },
                        enabled = ply < totalPlies,
                        modifier = Modifier
                            .size(48.dp)
                            .background(SurfaceElevated, RoundedCornerShape(50))
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = "Next move",
                            tint = if (ply < totalPlies) Accent else Accent.copy(alpha = 0.35f)
                        )
                    }
                }
            }
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.align(Alignment.TopEnd).padding(8.dp)
            ) {
                Icon(Icons.Default.Close, contentDescription = "Close full-screen board", tint = Color.White)
            }
        }
    }
}
