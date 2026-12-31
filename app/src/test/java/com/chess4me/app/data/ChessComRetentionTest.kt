package com.chess4me.app.data

import java.io.File
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ChessComRetentionTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    @Test
    fun readingGameDoesNotDeleteIt() {
        val directory = temporaryFolder.newFolder()
        val game = File(directory, "game.pgn").apply { writeText("Game") }

        assertEquals("Game", ChessComPendingGames.readFile(game))
        assertEquals("Game", ChessComPendingGames.readFile(game))
        assertEquals(listOf(game), ChessComPendingGames.savedGameFiles(directory))
        assertTrue(game.exists())
    }

    @Test
    fun selectsOnlyGamesOlderThanThreeDays() {
        val directory = temporaryFolder.newFolder()
        val now = System.currentTimeMillis()
        val expired = File(directory, "expired.pgn").apply {
            writeText("Game")
            assertTrue(setLastModified(now - ChessComPendingGames.MAX_AGE_MILLIS - 1000))
        }
        val recent = File(directory, "recent.pgn").apply {
            writeText("Game")
            assertTrue(setLastModified(now - ChessComPendingGames.MAX_AGE_MILLIS + 1000))
        }

        val result = ChessComPendingGames.selectFilesToDelete(listOf(expired, recent), now)

        assertEquals(listOf(expired), result.expired)
        assertTrue(result.overLimit.isEmpty())
    }

    @Test
    fun selectsOldestGamesOverThirtyAfterRemovingExpired() {
        val directory = temporaryFolder.newFolder()
        val now = System.currentTimeMillis()
        val expired = File(directory, "expired.pgn").apply {
            writeText("Game")
            assertTrue(setLastModified(now - ChessComPendingGames.MAX_AGE_MILLIS - 1000))
        }
        val games = (0..ChessComPendingGames.MAX_GAMES).map { index ->
            File(directory, "$index.pgn").apply {
                writeText("Game $index")
                assertTrue(setLastModified(now - (ChessComPendingGames.MAX_GAMES - index) * 1000L))
            }
        }

        val result = ChessComPendingGames.selectFilesToDelete(games + expired, now)

        assertEquals(listOf(expired), result.expired)
        assertEquals(listOf(games.first()), result.overLimit)
    }

    @Test
    fun savesNewGamesBeforePruningAndOnlyNotifiesRetainedGames() {
        val directory = temporaryFolder.newFolder()
        val now = System.currentTimeMillis()
        val games = (0..ChessComPendingGames.MAX_GAMES).toList()
        val notifications = mutableListOf<Int>()

        val (retained, cleanup) = saveAndNotifyRetainedGames(
            games = games,
            save = { game ->
                File(directory, "$game.pgn").apply {
                    writeText("Game $game")
                    assertTrue(setLastModified(now - (ChessComPendingGames.MAX_GAMES - game) * 1000L))
                }
            },
            prune = {
                val selection = ChessComPendingGames.selectFilesToDelete(
                    ChessComPendingGames.savedGameFiles(directory),
                    now
                )
                (selection.expired + selection.overLimit).forEach(ChessComPendingGames::deleteFiles)
                PendingGameCleanupResult(selection.expired.size, selection.overLimit.size)
            },
            isRetained = { File(directory, "$it.pgn").isFile },
            notify = { game ->
                assertEquals("Game $game", ChessComPendingGames.readFile(File(directory, "$game.pgn")))
                notifications.add(game)
            }
        )

        assertEquals(games.drop(1), retained)
        assertEquals(retained, notifications)
        assertEquals(1, cleanup.overLimitCount)
        assertEquals(ChessComPendingGames.MAX_GAMES, ChessComPendingGames.savedGameFiles(directory).size)
    }

    @Test
    fun saveFailureDoesNotPostNotifications() {
        val notifications = mutableListOf<Int>()
        try {
            saveAndNotifyRetainedGames(
                games = listOf(1),
                save = { throw IOException("Could not save game") },
                prune = { PendingGameCleanupResult() },
                isRetained = { true },
                notify = { notifications.add(it) }
            )
            fail("Expected save to fail")
        } catch (_: IOException) {
            assertTrue(notifications.isEmpty())
        }
    }

    @Test
    fun deletingGameRemovesOnlyItsPgnAndMetadata() {
        val directory = temporaryFolder.newFolder()
        val game = File(directory, "one.pgn").apply { writeText("Game one") }
        val metadata = File(directory, "one.json").apply { writeText("{}") }
        val otherGame = File(directory, "two.pgn").apply { writeText("Game two") }
        val otherMetadata = File(directory, "two.json").apply { writeText("{}") }

        ChessComPendingGames.deleteFiles(game)

        assertFalse(game.exists())
        assertFalse(metadata.exists())
        assertTrue(otherGame.exists())
        assertTrue(otherMetadata.exists())
        assertEquals(listOf(otherGame), ChessComPendingGames.savedGameFiles(directory))
    }

    @Test(expected = IOException::class)
    fun deletingGameReportsFileDeletionFailure() {
        val directory = temporaryFolder.newFolder()
        val game = File(directory, "game.pgn").apply {
            assertTrue(mkdir())
            File(this, "child").writeText("blocks deletion")
        }

        ChessComPendingGames.deleteFiles(game)
    }

    @Test
    fun metadataDeletionFailureLeavesGameAvailableToRetry() {
        val directory = temporaryFolder.newFolder()
        val game = File(directory, "game.pgn").apply { writeText("Game") }
        File(directory, "game.json").apply {
            assertTrue(mkdir())
            File(this, "child").writeText("blocks deletion")
        }

        try {
            ChessComPendingGames.deleteFiles(game)
            fail("Expected metadata deletion to fail")
        } catch (_: IOException) {
            assertTrue(game.exists())
            assertEquals("Game", ChessComPendingGames.readFile(game))
        }
    }
}
