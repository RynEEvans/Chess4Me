package com.chess4me.app.ui

import androidx.compose.ui.geometry.Offset
import com.chess4me.app.data.PgnLoader
import com.chess4me.app.data.uciToSquare
import com.github.bhlangonijr.chesslib.Square
import org.junit.Assert.assertEquals
import org.junit.Test

class BoardViewTest {
    @Test
    fun bestMoveEndpointsConvertToBoardSquares() {
        val from = uciToSquare("e2e4", 0)
        val to = uciToSquare("e2e4", 1)

        assertEquals(Square.E2, from)
        assertEquals(Square.E4, to)
        assertEquals(4 to 6, from?.let { displayCoords(it, flipped = false) })
        assertEquals(4 to 4, to?.let { displayCoords(it, flipped = false) })
    }

    @Test
    fun displayCoordsConvertsUppercaseSquaresForBothOrientations() {
        assertEquals(4 to 4, displayCoords(Square.E4, flipped = false))
        assertEquals(3 to 3, displayCoords(Square.E4, flipped = true))
        assertEquals(0 to 7, displayCoords(Square.A1, flipped = false))
        assertEquals(0 to 7, displayCoords(Square.H8, flipped = true))
    }

    @Test
    fun arrowEndpointsUseColumnForXAndRowForY() {
        assertEquals(Offset(65f, 75f), squareCenter(displayCoords(Square.G1, flipped = false), 10f))
        assertEquals(Offset(55f, 55f), squareCenter(displayCoords(Square.F3, flipped = false), 10f))
        assertEquals(Offset(15f, 5f), squareCenter(displayCoords(Square.G1, flipped = true), 10f))
    }

    @Test
    fun pgnLoaderSetsCorrectFromToSquares() {
        val pgn = """[White "White"]
[Black "Black"]

1. e4 c6 2. Nf3"""
        val game = PgnLoader.parse(pgn)
        
        // Print actual values for debugging
        println("Ply 1: from=${game.positions[1].from}, to=${game.positions[1].to}, uci=${game.positions[1].uci}")
        println("Ply 2: from=${game.positions[2].from}, to=${game.positions[2].to}, uci=${game.positions[2].uci}")
        println("Ply 3: from=${game.positions[3].from}, to=${game.positions[3].to}, uci=${game.positions[3].uci}")
        
        // Ply 1: after 1. e4
        assertEquals("Ply 1 from", Square.E2, game.positions[1].from)
        assertEquals("Ply 1 to", Square.E4, game.positions[1].to)
        
        // Ply 2: after 1...c6
        assertEquals("Ply 2 from", Square.C7, game.positions[2].from)
        assertEquals("Ply 2 to", Square.C6, game.positions[2].to)
        
        // Ply 3: after 2. Nf3
        assertEquals("Ply 3 from", Square.G1, game.positions[3].from)
        assertEquals("Ply 3 to", Square.F3, game.positions[3].to)
    }
}


