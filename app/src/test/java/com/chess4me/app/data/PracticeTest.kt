package com.chess4me.app.data

import com.github.bhlangonijr.chesslib.Side
import com.github.bhlangonijr.chesslib.move.Move
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PracticeTest {
    @Test
    fun practiceStartsNormallyAndRecognizesCheckmate() {
        var practice = GameVariation.newGame()
        assertEquals(PracticeGameStatus.ACTIVE, practice.practiceStatus())
        assertEquals(20, practice.legalMoves().size)
        listOf("f2f3", "e7e5", "g2g4", "d8h4").forEach { uci ->
            practice = practice.play(Move(uci, practice.game.positions.last().sideToMove))
        }
        assertEquals(PracticeGameStatus.CHECKMATE, practice.practiceStatus())
        assertEquals(Side.WHITE, practice.game.positions.last().sideToMove)
    }

    @Test
    fun blundersAreClassifiedFromTheMovingSidesPerspective() {
        val before = EngineAnalysis(bestMoveUci = "a2a3", scoreCp = 100)
        val after = EngineAnalysis(scoreCp = 250)
        assertEquals(MoveQuality.BLUNDER, ReviewEngine.classifyMove(12, "b2b3", Side.WHITE, before, after))
        assertEquals(MoveQuality.BLUNDER, ReviewEngine.classifyMove(12, "b7b6", Side.BLACK, before, after))
        assertEquals(
            MoveQuality.BLUNDER,
            ReviewEngine.classifyMove(12, "b2b3", Side.WHITE, before, EngineAnalysis(mateIn = 3))
        )
    }

    @Test
    fun checkmateIsNotMarkedAsABlunderAndMissingScoresAreNotGuessed() {
        val losing = EngineAnalysis(scoreCp = -500)
        assertEquals(
            MoveQuality.BEST,
            ReviewEngine.classifyMove(5, "d8h4", Side.BLACK, losing, EngineAnalysis(mateIn = 0))
        )
        assertNull(ReviewEngine.classifyMove(5, "d8h4", Side.BLACK, EngineAnalysis(), losing))
    }

    @Test
    fun automaticDrawsRequireFivefoldRepetitionOrSeventyFiveMoves() {
        var practice = GameVariation.newGame()
        repeat(4) { cycle ->
            listOf("g1f3", "g8f6", "f3g1", "f6g8").forEach { uci ->
                practice = practice.play(Move(uci, practice.game.positions.last().sideToMove))
            }
            assertEquals(
                if (cycle == 3) PracticeGameStatus.DRAW else PracticeGameStatus.ACTIVE,
                practice.practiceStatus()
            )
        }

        val game = PgnLoader.parse("[FEN \"4k3/8/8/8/8/8/8/R3K3 w - - 149 1\"]\n\n1. Ra2")
        val before = GameVariation.start(game, 0)
        assertEquals(PracticeGameStatus.ACTIVE, before.practiceStatus())
        val after = before.play(Move("a1a2", Side.WHITE))
        assertTrue(after.legalMoves().isNotEmpty())
        assertEquals(PracticeGameStatus.DRAW, after.practiceStatus())
    }
}
