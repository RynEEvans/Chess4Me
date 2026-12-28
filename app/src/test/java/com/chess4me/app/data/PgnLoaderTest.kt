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

    @Test
    fun parsesChessComArchivePgn() {
        val pgn = """[Event ""]
[Site "Chess.com"]
[Date "2009.10.01"]
[CurrentPosition "r2q1rk1/3nppbp/2pp1np1/pp4Nb/3PP1P1/PBN1B2P/1PPQ1P2/R3K2R b KQ g3 1 12"]
[White "Mainline_Novelty"]
[Black "erik"]
[Result "1-0"]

1. e4 d6 2. d4 Nf6 3. Nc3 g6 4. Be3 Bg7 5. Qd2 c6 6. Nf3 Bg4
7. Bc4 b5 8. Bb3 a5 9. a3 Nbd7 10. Ng5 O-O 11. h3 Bh5 12. g4 1-0"""

        val game = PgnLoader.parse(pgn)

        assertEquals("Mainline_Novelty", game.white)
        assertEquals("erik", game.black)
        assertEquals(23, game.plies)
    }
}
