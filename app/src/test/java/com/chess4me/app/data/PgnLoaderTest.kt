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

    @Test
    fun parsesChessComLivePgnWithLongMoveText() {
        val pgn = """[Event "Live Chess"]
[Site "Chess.com"]
[Date "2026.12.28"]
[Round "?"]
[White "ThCreepyCrawler"]
[Black "HybridPG"]
[Result "1-0"]
[ECO "B10"]

1. e4 c6 2. Nf3 d5 3. exd5 cxd5 4. d3 Nf6 5. Nc3 Nc6 6. d4 e6 7. Bb5 Bb4 8. a3
a6 9. Ba4 Bxc3+ 10. bxc3 e5 11. dxe5 Ng4 12. O-O O-O 13. Nd4 Ncxe5 14. Re1 f6
15. Rb1 Qd6 16. Bf4 Bd7 17. h3 Nh6 18. Re3 Bxa4 19. Rg3 g6 20. Bc1 Nf5 21. Rg4
Nxd4 22. cxd4 Nxg4 23. h4 Bb5 24. Qxg4 f5 25. Qd1 Qe7 26. c3 Qxh4 27. Bd2 Rae8
28. a4 Bc4 29. Rxb7 Re3 30. Bxe3 f4 31. Bd2 g5 32. f3 g4 33. Be1 h5 34. Bxh4
gxf3 35. gxf3 Rc8 36. a5 Ba2 37. c4 Rxc4 38. Rb8+ Kf7 39. Rb7+ Ke6 40. Qe1+ Kf5
41. Rf7+ Kg6 42. Rxf4 Ra4 43. Rf6+ Kg7 44. Rxa6 Rxd4 45. Ra8 Rf4 46. Bg3 Rxf3
47. Be5+ Kf7 48. Qd1 h4 49. Qxf3+ Ke7 50. Ra7+ Ke6 51. Qf6# 1-0"""

        val game = PgnLoader.parse(pgn)

        assertEquals("ThCreepyCrawler", game.white)
        assertEquals("HybridPG", game.black)
        assertEquals(101, game.plies)
    }
}
