package com.chess4me.app.data

import com.github.bhlangonijr.chesslib.Side
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MoveIdeasTest {
    private fun game(fen: String? = null): LoadedGame = LoadedGame(
        white = "White",
        black = "Black",
        event = null,
        date = null,
        result = null,
        startFen = fen,
        positions = listOf(GamePosition(0, emptyList(), Side.WHITE)),
        uciMoves = emptyList()
    )

    private fun ideas(game: LoadedGame, ply: Int, move: String): List<String> =
        (MoveIdeas.describe(game, ply, move) as MoveIdeasResult.Available).observations

    @Test
    fun identifiesCenterAndDevelopment() {
        assertTrue(ideas(game(), 0, "e2e4").contains("Occupies a central square (e4)."))
        assertTrue(ideas(game(), 0, "g1f3").contains("Moves the knight off its original square."))
    }

    @Test
    fun recognizesCapturesAndEnPassant() {
        val capture = game("4k3/8/8/3p4/4P3/8/8/4K3 w - - 0 1")
        val enPassant = game("4k3/8/8/3pP3/8/8/8/4K3 w - d6 0 1")
        assertTrue(ideas(capture, 0, "e4d5").contains("Captures the opponent's pawn."))
        assertTrue(ideas(enPassant, 0, "e5d6").contains("Captures the opponent's pawn en passant."))
    }

    @Test
    fun recognizesCastlingPromotionAndMate() {
        val castle = game("4k3/8/8/8/8/8/8/4K2R w K - 0 1")
        val promotion = game("4k3/P7/8/8/8/8/8/4K3 w - - 0 1")
        val mate = game("7k/8/5KQ1/8/8/8/8/8 w - - 0 1")
        assertTrue(ideas(castle, 0, "e1g1").contains("Castles, moving the king and rook at the same time."))
        assertTrue(ideas(promotion, 0, "a7a8q").contains("Promotes the pawn to a queen."))
        assertTrue(ideas(promotion, 0, "a7a8q").contains("Gives check."))
        assertTrue(ideas(mate, 0, "g6g7").contains("Delivers checkmate."))
    }

    @Test
    fun identifiesNewAttacksAndProtectionWithoutClaimingTheyWinMaterial() {
        val fork = game("4k3/8/8/8/3q3r/8/8/4K1N1 w - - 0 1")
        val defense = game("r3k3/8/8/8/8/8/P7/1N2K3 w - - 0 1")
        val attacks = ideas(fork, 0, "g1f3")
        assertTrue(attacks.contains("Attacks the opponent's queen on d4 and rook on h4."))
        assertTrue(ideas(defense, 0, "b1c3").contains("Adds apparent protection to the attacked pawn on a2."))
    }

    @Test
    fun reconstructsPositionFromGameMovesAndHandlesBlack() {
        val loaded = PgnLoader.parse("1. e4 e5 2. Nf3")
        assertTrue(ideas(loaded, 1, "g8f6").contains("Moves the knight off its original square."))
        assertTrue(ideas(loaded, 2, "g1f3").contains("Moves the knight off its original square."))
        val blackCastle = game("r3k3/8/8/8/8/8/8/4K3 b q - 0 1")
        val blackPromotion = game("4k3/8/8/8/8/8/p7/4K3 b - - 0 1")
        assertTrue(ideas(blackCastle, 0, "e8c8").contains("Castles, moving the king and rook at the same time."))
        assertTrue(ideas(blackPromotion, 0, "a2a1n").contains("Promotes the pawn to a knight."))
    }

    @Test
    fun rejectsInvalidOrIllegalMovesAndOutOfRangePly() {
        assertEquals(MoveIdeasResult.Unavailable, MoveIdeas.describe(game(), 0, "e2e5"))
        assertEquals(MoveIdeasResult.Unavailable, MoveIdeas.describe(game(), 0, "bad"))
        assertEquals(MoveIdeasResult.Unavailable, MoveIdeas.describe(game(), 1, "e2e4"))
    }

    @Test
    fun quietMoveDoesNotInventAnExplanation() {
        val position = game("4k3/8/8/8/8/8/8/R3K3 w - - 0 1")
        assertTrue(ideas(position, 0, "a1a2").isEmpty())
    }

    @Test
    fun bishopOnKnightHomeSquareIsNotReportedAsLeavingItsOriginalSquare() {
        val position = game("4k3/8/8/8/8/8/8/1B2K3 w - - 0 1")
        assertTrue(ideas(position, 0, "b1c2").none { it.contains("original square") })
    }
}
