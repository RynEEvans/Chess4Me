package com.chess4me.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StockfishInfoParserTest {

    @Test
    fun parsesMultiPvCandidateAndPrincipalVariation() {
        val parsed = UciInfoParser.parse(
            "info depth 18 seldepth 24 multipv 2 score cp -35 nodes 1200 nps 400 pv e7e5 g1f3"
        )

        assertEquals(2, parsed?.multiPv)
        assertEquals(-35, parsed?.analysis?.scoreCp)
        assertEquals(listOf("e7e5", "g1f3"), parsed?.analysis?.pv)
    }

    @Test
    fun parsesMateScoresForCandidateLines() {
        val parsed = UciInfoParser.parse(
            "info depth 12 multipv 1 score mate -3 nodes 800 pv f7g7"
        )

        assertEquals(-3, parsed?.analysis?.mateIn)
        assertEquals("f7g7", parsed?.analysis?.pv?.first())
    }

    @Test
    fun ignoresInfoLinesWithoutDepthOrScore() {
        assertNull(UciInfoParser.parse("info string searching"))
        assertNull(UciInfoParser.parse("info depth 12 multipv 1 pv e2e4"))
    }
}
