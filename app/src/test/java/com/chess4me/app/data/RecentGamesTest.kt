package com.chess4me.app.data

import org.junit.Assert.assertEquals
import org.junit.Test

class RecentGamesTest {
    private fun game(pgn: String) = RecentGame(pgn, "White", "Black", null, null)

    @Test
    fun keepsOnlyThreeGamesInMostRecentlyViewedOrder() {
        var recent = emptyList<RecentGame>()
        listOf("first", "second", "third", "fourth").forEach {
            recent = updateRecentGames(recent, game(it))
        }

        assertEquals(listOf("fourth", "third", "second"), recent.map { it.pgn })
    }

    @Test
    fun reopeningGameMovesItToFrontWithoutDuplicatingIt() {
        val recent = listOf(game("third"), game("second"), game("first"))

        val updated = updateRecentGames(recent, game(" second\n"))

        assertEquals(listOf(" second\n", "third", "first"), updated.map { it.pgn })
    }

    @Test
    fun keepsGamesWithTheSamePlayersDistinct() {
        val updated = updateRecentGames(listOf(game("1. e4 e5")), game("1. d4 d5"))

        assertEquals(2, updated.size)
        assertEquals("1. d4 d5", updated.first().pgn)
    }
}
