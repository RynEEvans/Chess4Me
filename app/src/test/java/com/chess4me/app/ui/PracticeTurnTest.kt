package com.chess4me.app.ui

import com.chess4me.app.data.EngineAnalysis
import com.github.bhlangonijr.chesslib.Side
import com.github.bhlangonijr.chesslib.move.Move
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PracticeTurnTest {
    @Test
    fun manualPlayAllowsBothSidesAndEngineModeRespectsPlayerSide() {
        val ready = PracticeUiState(analysis = EngineAnalysis(scoreCp = 0, bestMoveUci = "e2e4"))
        assertTrue(ready.canPlayerMove())
        assertFalse(ready.canEngineMove())

        val blackPlayer = ready.copy(settings = ready.settings.copy(playStockfish = true, playerSide = Side.BLACK))
        assertFalse(blackPlayer.canPlayerMove())
        assertTrue(blackPlayer.canEngineMove())

        val afterWhite = blackPlayer.copy(variation = blackPlayer.variation.play(Move("e2e4", Side.WHITE)))
        assertTrue(afterWhite.canPlayerMove())
        assertFalse(afterWhite.canEngineMove())

        val manual = afterWhite.copy(settings = afterWhite.settings.copy(playStockfish = false))
        assertTrue(manual.canPlayerMove())
        assertFalse(manual.canEngineMove())
    }

    @Test
    fun neitherSideMovesUntilAnalysisIsReady() {
        val state = PracticeUiState(settings = PracticeSettings(playStockfish = true, playerSide = Side.BLACK))
        assertFalse(state.canPlayerMove())
        assertFalse(state.canEngineMove())
        val analyzing = state.copy(isAnalyzing = true, analysis = EngineAnalysis(scoreCp = 0))
        assertFalse(analyzing.canPlayerMove())
        assertFalse(analyzing.canEngineMove())
    }
}
