package com.chess4me.app.data

import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChessComRetentionTest {

    @Test
    fun selectsGamesOlderThanThreeDaysForDeletion() {
        val directory = Files.createTempDirectory("chess-retention-age").toFile()
        val now = System.currentTimeMillis()
        val expired = gameFile(directory, "expired.pgn", now - ChessComPendingGames.MAX_AGE_MILLIS - 1)
        val recent = gameFile(directory, "recent.pgn", now - ChessComPendingGames.MAX_AGE_MILLIS + 1)

        try {
            val result = ChessComPendingGames.selectFilesToDelete(listOf(expired, recent), now)

            assertEquals(listOf(expired), result.expired)
            assertTrue(result.overLimit.isEmpty())
        } finally {
            expired.delete()
            recent.delete()
            directory.delete()
        }
    }

    @Test
    fun removesOldestGamesWhenSavedCountExceedsThirty() {
        val directory = Files.createTempDirectory("chess-retention-count").toFile()
        val now = System.currentTimeMillis()
        val files = (0..ChessComPendingGames.MAX_GAMES).map { index ->
            gameFile(directory, "$index.pgn", now - (ChessComPendingGames.MAX_GAMES - index) * 1000L)
        }

        try {
            val result = ChessComPendingGames.selectFilesToDelete(files, now)

            assertTrue(result.expired.isEmpty())
            assertEquals(listOf(files.first()), result.overLimit)
        } finally {
            files.forEach(File::delete)
            directory.delete()
        }
    }

    private fun gameFile(directory: File, name: String, lastModified: Long): File =
        File(directory, name).apply {
            writeText("PGN")
            assertTrue(setLastModified(lastModified))
        }
}
