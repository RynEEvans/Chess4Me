package com.chess4me.app.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chess4me.app.R
import com.chess4me.app.data.GamePosition
import com.chess4me.app.data.WhiteEval
import com.chess4me.app.data.uciToSquare
import com.chess4me.app.ui.theme.BestMoveHighlight
import com.chess4me.app.ui.theme.BoardDark
import com.chess4me.app.ui.theme.BoardLight
import com.chess4me.app.ui.theme.LastMoveHighlight
import com.github.bhlangonijr.chesslib.Piece
import com.github.bhlangonijr.chesslib.Square

enum class BoardStyle(val label: String, val imageRes: Int? = null, val hasFrame: Boolean = false) {
    CLASSIC("Classic"),
    COPPER("Copper", R.drawable.board_art_copper),
    GREEN("Green", R.drawable.board_art_green),
    COPPER_FRAME("Copper frame", R.drawable.board_art_copper_frame, hasFrame = true),
    GREEN_FRAME("Green frame", R.drawable.board_art_green_frame, hasFrame = true)
}

enum class PieceStyle(val label: String) {
    CLASSIC("Classic"),
    PIXEL("Pixel")
}

private fun pieceDrawable(piece: Piece, style: PieceStyle): Int? {
    return when (style) {
        PieceStyle.CLASSIC -> when (piece) {
            Piece.WHITE_KING -> R.drawable.piece_white_k
            Piece.WHITE_QUEEN -> R.drawable.piece_white_q
            Piece.WHITE_ROOK -> R.drawable.piece_white_r
            Piece.WHITE_BISHOP -> R.drawable.piece_white_b
            Piece.WHITE_KNIGHT -> R.drawable.piece_white_n
            Piece.WHITE_PAWN -> R.drawable.piece_white_p
            Piece.BLACK_KING -> R.drawable.piece_black_k
            Piece.BLACK_QUEEN -> R.drawable.piece_black_q
            Piece.BLACK_ROOK -> R.drawable.piece_black_r
            Piece.BLACK_BISHOP -> R.drawable.piece_black_b
            Piece.BLACK_KNIGHT -> R.drawable.piece_black_n
            Piece.BLACK_PAWN -> R.drawable.piece_black_p
            else -> null
        }
        PieceStyle.PIXEL -> when (piece) {
            Piece.WHITE_KING -> R.drawable.piece_pixel_white_k
            Piece.WHITE_QUEEN -> R.drawable.piece_pixel_white_q
            Piece.WHITE_ROOK -> R.drawable.piece_pixel_white_r
            Piece.WHITE_BISHOP -> R.drawable.piece_pixel_white_b
            Piece.WHITE_KNIGHT -> R.drawable.piece_pixel_white_n
            Piece.WHITE_PAWN -> R.drawable.piece_pixel_white_p
            Piece.BLACK_KING -> R.drawable.piece_pixel_black_k
            Piece.BLACK_QUEEN -> R.drawable.piece_pixel_black_q
            Piece.BLACK_ROOK -> R.drawable.piece_pixel_black_r
            Piece.BLACK_BISHOP -> R.drawable.piece_pixel_black_b
            Piece.BLACK_KNIGHT -> R.drawable.piece_pixel_black_n
            Piece.BLACK_PAWN -> R.drawable.piece_pixel_black_p
            else -> null
        }
    }
}

private fun displayCoords(square: Square, flipped: Boolean): Pair<Int, Int> {
    val file = square.value()[0] - 'a'   // 0..7
    val rank = square.value()[1] - '1'   // 0..7 (rank 1 = 0)
    val col = if (flipped) 7 - file else file
    val row = if (flipped) rank else 7 - rank
    return col to row
}

@Composable
fun BoardPanel(
    position: GamePosition,
    flipped: Boolean,
    eval: WhiteEval?,
    bestMoveUci: String?,
    boardStyle: BoardStyle = BoardStyle.CLASSIC,
    pieceStyle: PieceStyle = PieceStyle.CLASSIC,
    modifier: Modifier = Modifier
) {
    val barWidth = 20.dp
    BoxWithConstraints(modifier = modifier) {
        val availableWidth = maxWidth - barWidth - 6.dp
        val size: Dp = minOf(availableWidth, maxHeight)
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
                boardStyle = boardStyle,
                pieceStyle = pieceStyle,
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
    boardStyle: BoardStyle,
    pieceStyle: PieceStyle,
    modifier: Modifier = Modifier
) {
    val ranks = if (flipped) (1..8) else (8 downTo 1)
    val files = if (flipped) ('h' downTo 'a') else ('a'..'h')

    val lastFrom = position.from?.let { displayCoords(it, flipped) }
    val lastTo = position.to?.let { displayCoords(it, flipped) }
    val bestFrom = bestMoveUci?.let { uciToSquare(it, 0) }?.let { displayCoords(it, flipped) }
    val bestTo = bestMoveUci?.let { uciToSquare(it, 1) }?.let { displayCoords(it, flipped) }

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
                contentScale = ContentScale.FillBounds
            )
        }
        val inset = if (boardStyle.hasFrame) maxWidth * (8f / 176f) else 0.dp
        Box(modifier = Modifier.fillMaxSize().padding(inset)) {
            Column(modifier = Modifier.fillMaxSize()) {
                for ((row, rank) in ranks.withIndex()) {
                    Row(modifier = Modifier.weight(1f)) {
                        for ((col, file) in files.withIndex()) {
                            val light = (row + col) % 2 == 0
                            val base = if (light) BoardLight else BoardDark
                            val isLast = (row to col) == lastFrom || (row to col) == lastTo
                            val isBest = (row to col) == bestFrom || (row to col) == bestTo
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .background(
                                        when {
                                            isLast -> LastMoveHighlight.copy(alpha = 0.72f)
                                            isBest -> BestMoveHighlight.copy(alpha = 0.55f)
                                            boardStyle.imageRes == null -> base
                                            else -> Color.Transparent
                                        }
                                    )
                            ) {
                                val piece = position.board[8 - rank][file - 'a']
                                pieceDrawable(piece, pieceStyle)?.let { res ->
                                    Image(
                                        painter = painterResource(res),
                                        contentDescription = null,
                                        modifier = Modifier.fillMaxSize().padding(1.dp),
                                        contentScale = ContentScale.Fit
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
            if (bestFrom != null && bestTo != null) {
                androidx.compose.foundation.Canvas(modifier = Modifier.matchParentSize()) {
                    val cell = size.width / 8f
                    val start = Offset((bestFrom.second + 0.5f) * cell, (bestFrom.first + 0.5f) * cell)
                    val end = Offset((bestTo.second + 0.5f) * cell, (bestTo.first + 0.5f) * cell)
                    val color = Color(0xAA26C6DA)
                    drawLine(
                        color = color,
                        start = start,
                        end = end,
                        strokeWidth = cell * 0.12f
                    )
                    val angle = kotlin.math.atan2(end.y - start.y, end.x - start.x)
                    val headLen = cell * 0.32f
                    val wing = 0.5f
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
