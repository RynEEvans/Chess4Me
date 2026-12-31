package com.chess4me.app.data

import com.github.bhlangonijr.chesslib.Piece
import com.github.bhlangonijr.chesslib.Side
import com.github.bhlangonijr.chesslib.Square

/** A position in a loaded game. ply 0 is the starting position. */
data class GamePosition(
    val ply: Int,
    val board: List<List<Piece>>, // board[rank 8..1][file a..h]
    val sideToMove: Side,
    val san: String? = null,      // SAN of the move that led here
    val uci: String? = null,      // UCI of the move that led here
    val from: Square? = null,
    val to: Square? = null,
    val playedBy: Side? = null
)

data class LoadedGame(
    val white: String,
    val black: String,
    val event: String?,
    val date: String?,
    val result: String?,
    val startFen: String?,
    val positions: List<GamePosition>,
    val uciMoves: List<String>
) {
    val plies: Int get() = uciMoves.size

    /** UCI moves leading up to [ply] (exclusive). */
    fun movesTo(ply: Int): List<String> = uciMoves.take(ply.coerceIn(0, plies))

    fun positionCommand(ply: Int): String =
        if (startFen == null) {
            "startpos" + movesTo(ply).joinToString(" ", prefix = " moves ")
        } else {
            "fen $startFen" + movesTo(ply).joinToString(" ", prefix = " moves ")
        }
}

data class EngineAnalysis(
    val bestMoveUci: String? = null,
    val scoreCp: Int? = null,   // centipawns from side-to-move perspective
    val mateIn: Int? = null,    // signed plies-to-mate from side-to-move perspective
    val depth: Int = 0,
    val pv: List<String> = emptyList(),
    val nodes: Long = 0L,
    val nps: Long = 0L,
    val candidates: List<EngineCandidate> = emptyList()
) {
    /** Converts a Stockfish score (side-to-move perspective) to White's perspective. */
    fun whiteScore(sideToMove: Side): WhiteEval {
        val sign = if (sideToMove == Side.WHITE) 1 else -1
        mateIn?.let { m ->
            return WhiteEval(sign * m * 10000, sign * m)
        }
        val cp = scoreCp ?: 0
        return WhiteEval(sign * cp, null)
    }
}

data class EngineCandidate(
    val moveUci: String,
    val scoreCp: Int?,
    val mateIn: Int?,
    val depth: Int
)

data class WhiteEval(val cp: Int, val mateIn: Int?) {
    val display: String
        get() {
            val m = mateIn
            if (m != null) {
                return "${if (m > 0) "+" else "-"}M${kotlin.math.abs(m)}"
            }
            val pawns = kotlin.math.abs(cp) / 100.0
            val sign = if (cp > 0) "+" else if (cp < 0) "-" else ""
            return "$sign${String.format(java.util.Locale.US, "%.1f", pawns)}"
        }

    /** 0..1 share of the board owned by White; useful for the eval bar and graph. */
    fun whiteShare(): Double {
        mateIn?.let { return if (it > 0) 0.98 else 0.02 }
        return (1.0 / (1.0 + kotlin.math.exp(-cp / 350.0))).coerceIn(0.02, 0.98)
    }
}

enum class MoveQuality(val label: String, val symbol: String, val color: Long) {
    BOOK("Book", "", 0xFF90A4AE),
    BRILLIANT("Brilliant", "!!", 0xFF26C6DA),
    BEST("Best", "★", 0xFF66BB6A),
    EXCELLENT("Excellent", "✓", 0xFF9CCC65),
    GOOD("Good", "", 0xFFC0CA33),
    INACCURACY("Inaccuracy", "?!", 0xFFFFCA28),
    MISTAKE("Mistake", "?", 0xFFFF9800),
    BLUNDER("Blunder", "??", 0xFFEF5350)
}

data class MoveReview(
    val ply: Int,
    val san: String,
    val uci: String,
    val side: Side,
    val quality: MoveQuality,
    val lossCp: Int,
    val evalBefore: WhiteEval,
    val evalAfter: WhiteEval,
    val bestMoveUci: String?,
    val bestMoveSan: String?
)

data class ReviewSummary(
    val whiteAccuracy: Double,
    val blackAccuracy: Double,
    val counts: Map<MoveQuality, Int>,
    val reviews: List<MoveReview>,
    val evals: List<WhiteEval>
) {
    fun moveCounts(side: Side?): Map<MoveQuality, Int> =
        if (side == null) counts else reviews.filter { it.side == side }.groupingBy { it.quality }.eachCount()
}

fun uciToSquare(uci: String, index: Int): Square? {
    if (uci.length < 4 || index !in 0..1) return null
    return try {
        Square.fromValue(uci.substring(index * 2, index * 2 + 2).uppercase())
    } catch (_: Exception) {
        null
    }
}
