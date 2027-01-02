package com.chess4me.app.data

import com.github.bhlangonijr.chesslib.Board
import com.github.bhlangonijr.chesslib.Side
import com.github.bhlangonijr.chesslib.move.Move
import com.github.bhlangonijr.chesslib.move.MoveList
import kotlin.math.abs
import kotlin.math.exp

object ReviewEngine {

    private const val MATE_CAP = 1000

    internal fun classifyMove(
        ply: Int,
        playedUci: String,
        side: Side,
        before: EngineAnalysis,
        after: EngineAnalysis
    ): MoveQuality? {
        if (before.scoreCp == null && before.mateIn == null) return null
        if (after.scoreCp == null && after.mateIn == null) return null
        if (after.mateIn == 0) return MoveQuality.BEST
        val beforeEval = before.whiteScore(side)
        val nextSide = if (side == Side.WHITE) Side.BLACK else Side.WHITE
        val afterEval = after.whiteScore(nextSide)
        val sign = if (side == Side.WHITE) 1 else -1
        return classify(
            ply, mateAwareLoss(beforeEval, afterEval, sign), playedUci,
            before.bestMoveUci, beforeEval, afterEval, sign
        )
    }

    /** Builds classifications and accuracy from one Stockfish analysis per position. */
    fun buildSummary(game: LoadedGame, analyses: List<EngineAnalysis>): ReviewSummary {
        val evals = mutableListOf<WhiteEval>()
        for (ply in 0..game.plies) {
            val a = analyses.getOrNull(ply)
            val side = game.positions[ply].sideToMove
            evals.add(a?.whiteScore(side) ?: WhiteEval(0, null))
        }

        val reviews = mutableListOf<MoveReview>()
        val counts = mutableMapOf<MoveQuality, Int>()
        val whiteLosses = mutableListOf<Int>()
        val blackLosses = mutableListOf<Int>()

        for (ply in 1..game.plies) {
            val pos = game.positions[ply]
            val played = pos.uci ?: continue
            val side = pos.playedBy ?: Side.WHITE
            val sign = if (side == Side.WHITE) 1 else -1
            val before = evals[ply - 1]
            val after = evals[ply]
            val bestUci = analyses.getOrNull(ply - 1)?.bestMoveUci

            // Skip moves where we don't have valid analysis (scoreCp or mateIn is null)
            val beforeAnalysis = analyses.getOrNull(ply - 1)
            val afterAnalysis = analyses.getOrNull(ply)
            if (beforeAnalysis?.scoreCp == null && beforeAnalysis?.mateIn == null) continue
            if (afterAnalysis?.scoreCp == null && afterAnalysis?.mateIn == null) continue

            val lossCp = mateAwareLoss(before, after, sign)

            val bestSan = bestUci?.let { bestMoveSan(game, ply - 1, it, pos.sideToMove) }
            val quality = classify(
                ply = ply,
                lossCp = lossCp,
                playedUci = played,
                bestUci = bestUci,
                before = before,
                after = after,
                sign = sign
            )
            counts[quality] = (counts[quality] ?: 0) + 1
            if (side == Side.WHITE) whiteLosses.add(lossCp) else blackLosses.add(lossCp)

            reviews.add(
                MoveReview(
                    ply = ply,
                    san = pos.san ?: played,
                    uci = played,
                    side = side,
                    quality = quality,
                    lossCp = lossCp,
                    evalBefore = before,
                    evalAfter = after,
                    bestMoveUci = bestUci,
                    bestMoveSan = bestSan
                )
            )
        }

        return ReviewSummary(
            whiteAccuracy = accuracy(whiteLosses),
            blackAccuracy = accuracy(blackLosses),
            counts = counts,
            reviews = reviews,
            evals = evals
        )
    }

    private fun mateAwareLoss(before: WhiteEval, after: WhiteEval, sign: Int): Int {
        val beforeMate = before.mateIn
        val afterMate = after.mateIn

        if (afterMate != null) {
            if (afterMate == 0) {
                return if (before.cp * sign > 0) 0 else MATE_CAP
            }
            val afterForPlayer = afterMate * sign
            if (afterForPlayer > 0) {
                val beforeForPlayer = beforeMate?.times(sign) ?: 0
                if (beforeForPlayer > 0) {
                    val distanceLoss = kotlin.math.abs(afterMate) - kotlin.math.abs(beforeMate ?: afterMate)
                    return distanceLoss.coerceAtLeast(0).coerceAtMost(MATE_CAP)
                }
                return 0
            }
            if (afterForPlayer <= 0) return MATE_CAP
        }

        if (beforeMate != null && beforeMate * sign > 0) return MATE_CAP

        val rawLoss = (before.cp - after.cp) * sign
        return rawLoss.coerceIn(0, MATE_CAP)
    }

    private fun classify(
        ply: Int,
        lossCp: Int,
        playedUci: String,
        bestUci: String?,
        before: WhiteEval,
        after: WhiteEval,
        sign: Int
    ): MoveQuality {
        // Allowed a mate when previously winning, or walking into a forced mate
        val hadWinningMate = before.mateIn != null && before.mateIn * sign > 0
        val lostToMate = after.mateIn != null && after.mateIn * sign < 0
        if (after.mateIn == 0 && hadWinningMate) return MoveQuality.BEST
        if (lostToMate && before.mateIn == null) return MoveQuality.BLUNDER
        if (hadWinningMate && (after.mateIn == null || after.mateIn * sign <= 0)) return MoveQuality.BLUNDER
        if (hadWinningMate && bestUci == playedUci) return MoveQuality.BEST

        if (bestUci != null && playedUci == bestUci) {
            return if (ply <= 10) MoveQuality.BOOK else MoveQuality.BEST
        }
        return when {
            ply <= 10 && lossCp <= 30 -> MoveQuality.BOOK
            lossCp <= 20 -> MoveQuality.EXCELLENT
            lossCp <= 50 -> MoveQuality.GOOD
            lossCp <= 120 -> MoveQuality.INACCURACY
            lossCp <= 300 -> MoveQuality.MISTAKE
            else -> MoveQuality.BLUNDER
        }
    }

    /** Accuracy curve derived from average centipawn loss. */
    private fun accuracy(losses: List<Int>): Double {
        if (losses.isEmpty()) return 0.0
        val avg = losses.sum().toDouble() / losses.size
        val value = 100.0 * exp(-avg / 250.0)
        return value.coerceIn(0.0, 100.0)
    }

    /** Converts a UCI move from Stockfish into SAN for display in the UI. */
    fun bestMoveSan(game: LoadedGame, ply: Int, uci: String, sideToMove: Side): String? {
        return runCatching {
            val board = Board()
            game.startFen?.let(board::loadFromFen)
            for (uciMove in game.movesTo(ply)) {
                if (!board.doMove(Move(uciMove, board.sideToMove))) return@runCatching null
            }
            val ml = MoveList(board.fen)
            val from = uciToSquare(uci, 0)
            val to = uciToSquare(uci, 1)
            if (from == null || to == null || uci.length < 4) return@runCatching null
            val white = sideToMove == Side.WHITE
            val promo = when (uci.getOrNull(4)?.lowercaseChar()) {
                'q' -> if (white) com.github.bhlangonijr.chesslib.Piece.WHITE_QUEEN else com.github.bhlangonijr.chesslib.Piece.BLACK_QUEEN
                'r' -> if (white) com.github.bhlangonijr.chesslib.Piece.WHITE_ROOK else com.github.bhlangonijr.chesslib.Piece.BLACK_ROOK
                'b' -> if (white) com.github.bhlangonijr.chesslib.Piece.WHITE_BISHOP else com.github.bhlangonijr.chesslib.Piece.BLACK_BISHOP
                'n' -> if (white) com.github.bhlangonijr.chesslib.Piece.WHITE_KNIGHT else com.github.bhlangonijr.chesslib.Piece.BLACK_KNIGHT
                else -> com.github.bhlangonijr.chesslib.Piece.NONE
            }
            ml.add(Move(from, to, promo))
            ml.toSanArray().lastOrNull()
        }.getOrNull()
    }

    fun materialAdvantage(game: LoadedGame, ply: Int): Int {
        val values = mapOf(
            com.github.bhlangonijr.chesslib.Piece.WHITE_PAWN to 1,
            com.github.bhlangonijr.chesslib.Piece.WHITE_KNIGHT to 3,
            com.github.bhlangonijr.chesslib.Piece.WHITE_BISHOP to 3,
            com.github.bhlangonijr.chesslib.Piece.WHITE_ROOK to 5,
            com.github.bhlangonijr.chesslib.Piece.WHITE_QUEEN to 9,
            com.github.bhlangonijr.chesslib.Piece.BLACK_PAWN to -1,
            com.github.bhlangonijr.chesslib.Piece.BLACK_KNIGHT to -3,
            com.github.bhlangonijr.chesslib.Piece.BLACK_BISHOP to -3,
            com.github.bhlangonijr.chesslib.Piece.BLACK_ROOK to -5,
            com.github.bhlangonijr.chesslib.Piece.BLACK_QUEEN to -9
        )
        var score = 0
        game.positions[ply].board.flatten().forEach { score += values[it] ?: 0 }
        return score
    }

    fun formatLoss(loss: Int): String = if (loss == 0) "" else "-$loss cp"
}
