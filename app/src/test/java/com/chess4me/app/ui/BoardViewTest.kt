package com.chess4me.app.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.chess4me.app.data.PgnLoader
import com.chess4me.app.data.uciToSquare
import com.github.bhlangonijr.chesslib.Piece
import com.github.bhlangonijr.chesslib.Side
import com.github.bhlangonijr.chesslib.Square
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BoardViewTest {
    @Test
    fun squarePreviewsCropCorrectCellsFromBoardImages() {
        assertEquals(IntOffset(0, 0) to 20, boardSquareSource(160, hasFrame = false, light = true))
        assertEquals(IntOffset(20, 0) to 20, boardSquareSource(160, hasFrame = false, light = false))
        assertEquals(IntOffset(8, 8) to 20, boardSquareSource(176, hasFrame = true, light = true))
        assertEquals(IntOffset(28, 8) to 20, boardSquareSource(176, hasFrame = true, light = false))
        assertEquals(IntOffset(0, 0) to 64, boardSquareSource(512, hasFrame = false, light = true))
        assertEquals(IntOffset(64, 0) to 64, boardSquareSource(512, hasFrame = false, light = false))
    }

    @Test
    fun mountedSpritesDrawAtTwiceTheCellSizeCenteredOnTheSquare() {
        assertEquals(
            IntOffset(-24, -24) to IntSize(96, 96),
            mountedSpriteDestination(IntSize(48, 48))
        )
        assertEquals(
            IntOffset(-15, -20) to IntSize(60, 80),
            mountedSpriteDestination(IntSize(30, 40))
        )
    }

    @Test
    fun duplicateBoardStylesRestoreToTheirVisibleEquivalent() {
        assertEquals(
            listOf("Classic", "Copper", "Green", "Copper frame", "Green frame", "Glass", "Marble", "Plastic", "Wood"),
            BoardStyle.entries.filter { it.selectable }.map { it.label }
        )
        for (style in BoardStyle.entries) {
            assertEquals(true, style.canonical().selectable)
            if (style.selectable) assertEquals(style, style.canonical())
        }
        assertEquals(BoardStyle.GLASS_MARBLE, BoardStyle.GLASS_STONE.canonical())
        assertEquals(BoardStyle.GLASS_MARBLE, BoardStyle.GLASS_WOOD.canonical())
        assertEquals(BoardStyle.MARBLE_MARBLE, BoardStyle.MARBLE_STONE.canonical())
        assertEquals(BoardStyle.MARBLE_MARBLE, BoardStyle.MARBLE_WOOD.canonical())
        assertEquals(BoardStyle.PLASTIC_MARBLE, BoardStyle.PLASTIC_METAL.canonical())
        assertEquals(BoardStyle.PLASTIC_MARBLE, BoardStyle.PLASTIC_WOOD.canonical())
        assertEquals(BoardStyle.WOOD_MARBLE, BoardStyle.WOOD_METAL.canonical())
        assertEquals(BoardStyle.WOOD_MARBLE, BoardStyle.WOOD_WOOD.canonical())
    }

    @Test
    fun mountedSpritesUseSideAndBoardOrientationForFacing() {
        assertEquals(IntOffset(0, 0), mountedSpriteOffset(Side.BLACK, false, 48))
        assertEquals(IntOffset(96, 0), mountedSpriteOffset(Side.WHITE, false, 48))
        assertEquals(IntOffset(96, 0), mountedSpriteOffset(Side.BLACK, true, 48))
        assertEquals(IntOffset(0, 0), mountedSpriteOffset(Side.WHITE, true, 48))
    }

    @Test
    fun mountedStyleUsesBothColorsAndRestoresPreviousSelections() {
        val white = listOf(Piece.WHITE_KING, Piece.WHITE_QUEEN, Piece.WHITE_ROOK, Piece.WHITE_BISHOP, Piece.WHITE_KNIGHT, Piece.WHITE_PAWN)
        val black = listOf(Piece.BLACK_KING, Piece.BLACK_QUEEN, Piece.BLACK_ROOK, Piece.BLACK_BISHOP, Piece.BLACK_KNIGHT, Piece.BLACK_PAWN)
        val whiteResources = listOf(
            com.chess4me.app.R.drawable.piece_white_mounted_k, com.chess4me.app.R.drawable.piece_white_mounted_q,
            com.chess4me.app.R.drawable.piece_white_mounted_r, com.chess4me.app.R.drawable.piece_white_mounted_b,
            com.chess4me.app.R.drawable.piece_white_mounted_n, com.chess4me.app.R.drawable.piece_white_mounted_p
        )
        val blackResources = listOf(
            com.chess4me.app.R.drawable.piece_dark_mounted_k, com.chess4me.app.R.drawable.piece_dark_mounted_q,
            com.chess4me.app.R.drawable.piece_dark_mounted_r, com.chess4me.app.R.drawable.piece_dark_mounted_b,
            com.chess4me.app.R.drawable.piece_dark_mounted_n, com.chess4me.app.R.drawable.piece_dark_mounted_p
        )
        white.forEachIndexed { index, piece -> assertEquals(whiteResources[index], PieceStyle.MOUNTED.drawableFor(piece)) }
        black.forEachIndexed { index, piece -> assertEquals(blackResources[index], PieceStyle.MOUNTED.drawableFor(piece)) }
        assertEquals(PieceStyle.MOUNTED, PieceStyle.fromSavedName("WHITE_MOUNTED"))
        assertEquals(PieceStyle.MOUNTED, PieceStyle.fromSavedName("DARK_MOUNTED"))
        assertEquals(PieceStyle.MOUNTED, PieceStyle.fromSavedName("MOUNTED"))
        assertEquals(PieceStyle.CLASSIC, PieceStyle.fromSavedName(null))
    }

    @Test
    fun pixelStylesMapEveryPieceToTheCorrectSpriteCell() {
        val whitePieces = listOf(
            Piece.WHITE_PAWN, Piece.WHITE_ROOK, Piece.WHITE_KNIGHT,
            Piece.WHITE_BISHOP, Piece.WHITE_KING, Piece.WHITE_QUEEN
        )
        val blackPieces = listOf(
            Piece.BLACK_PAWN, Piece.BLACK_ROOK, Piece.BLACK_KNIGHT,
            Piece.BLACK_BISHOP, Piece.BLACK_KING, Piece.BLACK_QUEEN
        )
        for ((style, baseRow) in listOf(PieceStyle.PIXEL to 6, PieceStyle.PIXEL_BLUE_GREEN to 0)) {
            whitePieces.forEachIndexed { row, piece ->
                assertEquals(IntOffset(32, (baseRow + row) * 16), style.pixelSpriteOffset(piece))
                assertEquals(com.chess4me.app.R.drawable.piece_pixel_sheet, style.drawableFor(piece))
            }
            blackPieces.forEachIndexed { row, piece ->
                assertEquals(IntOffset(112, (baseRow + row) * 16), style.pixelSpriteOffset(piece))
                assertEquals(com.chess4me.app.R.drawable.piece_pixel_sheet, style.drawableFor(piece))
            }
            assertNull(style.pixelSpriteOffset(Piece.NONE))
        }
        assertNull(PieceStyle.CLASSIC.pixelSpriteOffset(Piece.WHITE_KING))
    }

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
