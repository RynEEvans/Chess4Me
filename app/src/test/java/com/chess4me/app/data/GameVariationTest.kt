package com.chess4me.app.data

import com.github.bhlangonijr.chesslib.Piece
import com.github.bhlangonijr.chesslib.Side
import com.github.bhlangonijr.chesslib.Square
import com.github.bhlangonijr.chesslib.move.Move
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class GameVariationTest {
    @Test
    fun branchesAndUndoesWithoutChangingOriginalGame() {
        val original = PgnLoader.parse("1. e4 e5 2. Nf3 Nc6")
        val variation = GameVariation.start(original, 2)
        val next = variation.play(Move("f1c4", Side.WHITE))

        assertEquals("Bc4", next.game.positions.last().san)
        assertEquals("startpos moves e2e4 e7e5 f1c4", next.game.positionCommand(next.game.plies))
        assertEquals("g1f3", original.uciMoves[2])
        assertEquals(variation, next.undo())
        assertEquals(variation, variation.undo())
        val differentLine = next.undo().play(Move("b1c3", Side.WHITE))
        assertEquals("Nc3", differentLine.game.positions.last().san)
        assertEquals("g1f3", original.uciMoves[2])
        assertThrows(IllegalArgumentException::class.java) {
            variation.play(Move("e2e4", Side.WHITE))
        }
    }

    @Test
    fun preservesEnPassantRightsFromOriginalHistory() {
        val original = PgnLoader.parse("1. e4 a6 2. e5 d5 3. exd6")
        val variation = GameVariation.start(original, 4)
        val next = variation.play(Move("e5d6", Side.WHITE))

        assertEquals("exd6", next.game.positions.last().san)
        assertEquals(Piece.WHITE_PAWN, next.game.positions.last().board[2][3])
        assertEquals(Piece.NONE, next.game.positions.last().board[3][3])
    }

    @Test
    fun supportsCastlingAndPromotionChoicesFromFen() {
        val castleGame = PgnLoader.parse(
            "[FEN \"r3k2r/8/8/8/8/8/8/R3K2R w KQkq - 0 1\"]\n\n1. O-O"
        )
        val castled = GameVariation.start(castleGame, 0).play(Move("e1c1", Side.WHITE))
        assertEquals(Piece.WHITE_KING, castled.game.positions.last().board[7][2])
        assertEquals(Piece.WHITE_ROOK, castled.game.positions.last().board[7][3])

        val promotionGame = PgnLoader.parse(
            "[FEN \"4k3/P7/8/8/8/8/8/4K3 w - - 0 1\"]\n\n1. a8=Q+"
        )
        val variation = GameVariation.start(promotionGame, 0)
        assertEquals(4, variation.legalMoves().count { it.from == Square.A7 && it.to == Square.A8 })
        val promoted = variation.play(Move("a7a8n", Side.WHITE))
        assertEquals(Piece.WHITE_KNIGHT, promoted.game.positions.last().board[0][0])
        assertEquals("a8=N", promoted.game.positions.last().san)
    }

    @Test
    fun excludesMovesThatExposeTheKing() {
        val game = PgnLoader.parse(
            "[FEN \"k3r3/8/8/8/8/8/4R3/4K3 w - - 0 1\"]\n\n1. Kd2"
        )
        val variation = GameVariation.start(game, 0)
        val illegal = Move("e2d2", Side.WHITE)
        assertFalse(illegal in variation.legalMoves())
        assertTrue(Move("e2e8", Side.WHITE) in variation.legalMoves())
        assertThrows(IllegalArgumentException::class.java) { variation.play(illegal) }
    }

    @Test
    fun preservesLostCastlingRightsAndBlackToMove() {
        val game = PgnLoader.parse(
            "1. h4 h5 2. Rh3 Rh6 3. Rh1 Rh8 4. e4 e5 5. Nf3 Nc6 6. Be2 Nf6"
        )
        val variation = GameVariation.start(game, game.plies)
        assertFalse(Move("e1g1", Side.WHITE) in variation.legalMoves())

        val blackGame = PgnLoader.parse(
            "[FEN \"4k3/8/8/8/8/8/8/4K2R b K - 0 42\"]\n\n42... Kd7"
        )
        val blackVariation = GameVariation.start(blackGame, 0)
        assertEquals("Kf7", blackVariation.play(Move("e8f7", Side.BLACK)).game.positions.last().san)
    }
}
