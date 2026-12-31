package com.chess4me.app.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException

data class RecentGame(
    val pgn: String,
    val white: String,
    val black: String,
    val result: String?,
    val event: String?
)

internal fun updateRecentGames(games: List<RecentGame>, game: RecentGame): List<RecentGame> =
    (listOf(game) + games.filterNot { it.pgn.trim() == game.pgn.trim() }).take(3)

class RecentGamesStore(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences("recent_games", Context.MODE_PRIVATE)

    @Throws(IOException::class)
    fun read(): List<RecentGame> {
        val saved = preferences.getString("games", null) ?: return emptyList()
        try {
            val array = JSONArray(saved)
            return (0 until array.length()).map { index ->
                val value = array.getJSONObject(index)
                RecentGame(
                    pgn = value.getString("pgn"),
                    white = value.getString("white"),
                    black = value.getString("black"),
                    result = value.optString("result").takeIf { it.isNotEmpty() },
                    event = value.optString("event").takeIf { it.isNotEmpty() }
                )
            }.take(3)
        } catch (error: JSONException) {
            throw IOException("Could not read recent games.", error)
        }
    }

    @Throws(IOException::class)
    fun write(games: List<RecentGame>) {
        val array = JSONArray()
        games.forEach { game ->
            array.put(
                JSONObject()
                    .put("pgn", game.pgn)
                    .put("white", game.white)
                    .put("black", game.black)
                    .put("result", game.result ?: "")
                    .put("event", game.event ?: "")
            )
        }
        if (!preferences.edit().putString("games", array.toString()).commit()) {
            throw IOException("Could not save recent games.")
        }
    }
}
