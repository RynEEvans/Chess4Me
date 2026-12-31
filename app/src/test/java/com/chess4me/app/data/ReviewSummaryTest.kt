package com.chess4me.app.data

import com.github.bhlangonijr.chesslib.Side
import org.junit.Assert.assertEquals
import org.junit.Test

class ReviewSummaryTest {
    @Test
    fun moveCountsFilterByActualSideAndKeepQualitiesSeparate() {
        fun review(side: Side, quality: MoveQuality) = MoveReview(
            ply = 1,
            san = "e4",
            uci = "e2e4",
            side = side,
            quality = quality,
            lossCp = 0,
            evalBefore = WhiteEval(0, null),
            evalAfter = WhiteEval(0, null),
            bestMoveUci = null,
            bestMoveSan = null
        )

        val reviews = listOf(
            review(Side.BLACK, MoveQuality.BOOK),
            review(Side.WHITE, MoveQuality.BEST),
            review(Side.BLACK, MoveQuality.BEST),
            review(Side.WHITE, MoveQuality.EXCELLENT),
            review(Side.WHITE, MoveQuality.BLUNDER),
            review(Side.BLACK, MoveQuality.MISTAKE),
            review(Side.BLACK, MoveQuality.MISTAKE)
        )
        val summary = ReviewSummary(
            whiteAccuracy = 0.0,
            blackAccuracy = 0.0,
            counts = reviews.groupingBy { it.quality }.eachCount(),
            reviews = reviews,
            evals = emptyList()
        )

        assertEquals(
            mapOf(MoveQuality.BEST to 1, MoveQuality.EXCELLENT to 1, MoveQuality.BLUNDER to 1),
            summary.moveCounts(Side.WHITE)
        )
        assertEquals(
            mapOf(MoveQuality.BOOK to 1, MoveQuality.BEST to 1, MoveQuality.MISTAKE to 2),
            summary.moveCounts(Side.BLACK)
        )
        assertEquals(summary.counts, summary.moveCounts(null))
        assertEquals(emptyMap<MoveQuality, Int>(), summary.copy(reviews = emptyList()).moveCounts(Side.WHITE))
    }
}
