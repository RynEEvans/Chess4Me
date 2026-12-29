package com.chess4me.app.data

import com.github.bhlangonijr.chesslib.Side
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReviewEngineTest {

    @Test
    fun skipsMovesWithMissingAnalysis() {
        val game = LoadedGame(
            white = "White",
            black = "Black",
            event = null,
            date = null,
            result = null,
            startFen = null,
            positions = listOf(
                GamePosition(0, emptyList(), Side.WHITE),
                GamePosition(1, emptyList(), Side.BLACK, san = "e4", uci = "e2e4", playedBy = Side.WHITE),
                GamePosition(2, emptyList(), Side.WHITE, san = "e5", uci = "e7e5", playedBy = Side.BLACK)
            ),
            uciMoves = listOf("e2e4", "e7e5")
        )

        val analyses = listOf(
            EngineAnalysis(scoreCp = 25),  // Starting position analysis
            EngineAnalysis(scoreCp = null, mateIn = null),  // Missing analysis for position after e4
            EngineAnalysis(scoreCp = 20)   // Analysis for position after e5
        )

        val summary = ReviewEngine.buildSummary(game, analyses)

        // Missing data must not be presented as a perfect 100% review.
        assertEquals(0.0, summary.whiteAccuracy, 0.01)
        assertEquals(0.0, summary.blackAccuracy, 0.01)
        assertEquals(0, summary.reviews.size)
    }

    @Test
    fun calculatesAccuracyWithValidAnalyses() {
        val game = LoadedGame(
            white = "White",
            black = "Black",
            event = null,
            date = null,
            result = null,
            startFen = null,
            positions = listOf(
                GamePosition(0, emptyList(), Side.WHITE),
                GamePosition(1, emptyList(), Side.BLACK, san = "e4", uci = "e2e4", playedBy = Side.WHITE),
                GamePosition(2, emptyList(), Side.WHITE, san = "e5", uci = "e7e5", playedBy = Side.BLACK)
            ),
            uciMoves = listOf("e2e4", "e7e5")
        )

        val analyses = listOf(
            EngineAnalysis(scoreCp = 25),  // Starting position
            EngineAnalysis(scoreCp = -20), // After e4 (white lost 5 cp)
            EngineAnalysis(scoreCp = -25)  // After e5 (black lost 5 cp relative)
        )

        val summary = ReviewEngine.buildSummary(game, analyses)

        // Both players should have moves evaluated
        assertEquals(1, summary.reviews.count { it.side == Side.WHITE })
        assertEquals(1, summary.reviews.count { it.side == Side.BLACK })
        // With low centipawn losses, accuracy should be very high
        assertTrue(summary.whiteAccuracy > 75.0)
        assertTrue(summary.blackAccuracy > 75.0)
    }

    @Test
    fun returnsHundredPercentAccuracyWhenNoMovesCanBeEvaluated() {
        val game = LoadedGame(
            white = "White",
            black = "Black",
            event = null,
            date = null,
            result = null,
            startFen = null,
            positions = listOf(
                GamePosition(0, emptyList(), Side.WHITE),
                GamePosition(1, emptyList(), Side.BLACK, san = "e4", uci = "e2e4", playedBy = Side.WHITE)
            ),
            uciMoves = listOf("e2e4")
        )

        val analyses = listOf(
            EngineAnalysis(scoreCp = 25),
            EngineAnalysis(scoreCp = null, mateIn = null)  // No analysis
        )

        val summary = ReviewEngine.buildSummary(game, analyses)

        // No moves can be evaluated
        assertEquals(0, summary.reviews.size)
        // Accuracy returns 100% for empty loss lists
        assertEquals(0.0, summary.whiteAccuracy, 0.01)
        assertEquals(0.0, summary.blackAccuracy, 0.01)
    }

    @Test
    fun acceptsMateInAnalysisAsValid() {
        val game = LoadedGame(
            white = "White",
            black = "Black",
            event = null,
            date = null,
            result = null,
            startFen = null,
            positions = listOf(
                GamePosition(0, emptyList(), Side.WHITE),
                GamePosition(1, emptyList(), Side.BLACK, san = "mate", uci = "g1h2", playedBy = Side.WHITE)
            ),
            uciMoves = listOf("g1h2")
        )

        val analyses = listOf(
            EngineAnalysis(scoreCp = 100),
            EngineAnalysis(mateIn = 1)  // Mate in 1 move - valid analysis even though scoreCp is null
        )

        val summary = ReviewEngine.buildSummary(game, analyses)

        // Move should be evaluated because mateIn is not null
        assertEquals(1, summary.reviews.size)
        assertEquals(Side.WHITE, summary.reviews[0].side)
    }

    @Test
    fun checkmateMoveDoesNotCountAsAThousandCentipawnLoss() {
        val game = LoadedGame(
            white = "White",
            black = "Black",
            event = null,
            date = null,
            result = null,
            startFen = null,
            positions = listOf(
                GamePosition(0, emptyList(), Side.WHITE),
                GamePosition(
                    1,
                    emptyList(),
                    Side.BLACK,
                    san = "Qf6#",
                    uci = "f3f6",
                    playedBy = Side.WHITE
                )
            ),
            uciMoves = listOf("f3f6")
        )

        val analyses = listOf(
            EngineAnalysis(mateIn = 1),
            EngineAnalysis(mateIn = 0)
        )

        val summary = ReviewEngine.buildSummary(game, analyses)

        assertEquals(1, summary.reviews.size)
        assertEquals(0, summary.reviews[0].lossCp)
        assertEquals(MoveQuality.BEST, summary.reviews[0].quality)
        assertTrue(summary.whiteAccuracy > 99.0)
    }

    @Test
    fun ordinaryLargeLossDoesNotClampAccuracyToZero() {
        val game = LoadedGame(
            white = "White",
            black = "Black",
            event = null,
            date = null,
            result = null,
            startFen = null,
            positions = listOf(
                GamePosition(0, emptyList(), Side.WHITE),
                GamePosition(
                    1,
                    emptyList(),
                    Side.BLACK,
                    san = "e4",
                    uci = "e2e4",
                    playedBy = Side.WHITE
                )
            ),
            uciMoves = listOf("e2e4")
        )

        val analyses = listOf(
            EngineAnalysis(scoreCp = 100),
            EngineAnalysis(scoreCp = 150) // Side-to-move perspective: Black is 150 cp ahead
        )

        val summary = ReviewEngine.buildSummary(game, analyses)

        assertEquals(250, summary.reviews[0].lossCp)
        assertTrue(summary.whiteAccuracy > 0.0)
        assertTrue(summary.whiteAccuracy < 50.0)
    }
}
