package com.chess4me.app.ui

import com.github.bhlangonijr.chesslib.Square
import org.junit.Assert.assertEquals
import org.junit.Test

class BoardViewTest {
    @Test
    fun displayCoordsConvertsUppercaseSquaresForBothOrientations() {
        assertEquals(4 to 4, displayCoords(Square.E4, flipped = false))
        assertEquals(3 to 3, displayCoords(Square.E4, flipped = true))
        assertEquals(0 to 7, displayCoords(Square.A1, flipped = false))
        assertEquals(0 to 7, displayCoords(Square.H8, flipped = true))
    }
}
