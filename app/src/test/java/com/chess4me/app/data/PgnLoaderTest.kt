package com.chess4me.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import com.github.bhlangonijr.chesslib.Square

class PgnLoaderTest {

    @Test
    fun parsesPgnTextLoadedFromFile() {
        val pgn = checkNotNull(javaClass.classLoader?.getResourceAsStream("pgn/smoke-game.pgn"))
            .bufferedReader()
            .use { it.readText() }

        val game = PgnLoader.parse(pgn)

        assertEquals("Alice", game.white)
        assertEquals("Bob", game.black)
        assertEquals(listOf("e2e4", "e7e5", "g1f3", "b8c6"), game.uciMoves)
        assertEquals(game.plies + 1, game.positions.size)
        assertEquals(Square.E2, uciToSquare("e2e4", 0))
        assertNull(uciToSquare("e2e4", 2))
    }

    @Test
    fun rejectsIllegalMovesInPgnText() {
        assertThrows(PgnLoader.PgnParseException::class.java) {
            PgnLoader.parse("[White \"Alice\"]\n\n1. not-a-move")
        }
    }
}
