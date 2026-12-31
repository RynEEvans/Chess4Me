package com.chess4me.app.data

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.chess4me.app.MainActivity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.text.DateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit

private data class ChessComGame(
    val url: String,
    val pgn: String,
    val endTime: Long,
    val white: String,
    val black: String,
    val rules: String
)

private data class ChessComAccountSyncResult(
    val readyCount: Int = 0,
    val expiredCount: Int = 0,
    val invalidCount: Int = 0,
    val cleanup: PendingGameCleanupResult = PendingGameCleanupResult()
)

data class SavedChessComGame(
    val gameId: String,
    val username: String,
    val white: String,
    val black: String,
    val completedAtMillis: Long
)

enum class ChessComScanFrequency(
    val label: String,
    val interval: Long,
    val unit: TimeUnit
) {
    DAILY("Daily", 24, TimeUnit.HOURS),
    FREQUENT("Every 15 min", 15, TimeUnit.MINUTES)
}

object ChessComSyncPrefs {
    const val PREFERENCES = "chess_com_sync"
    const val KEY_USERNAME = "username"
    const val KEY_USERNAME_2 = "username_2"
    const val KEY_USERNAME_3 = "username_3"
    const val KEY_ENABLED = "enabled"
    const val KEY_FREQUENCY = "scan_frequency"
    const val KEY_LAST_SEEN_END_TIME = "last_seen_end_time"
    const val KEY_LAST_SEEN_URLS = "last_seen_urls"
    const val KEY_STATUS = "status"

    fun preferences(context: Context) =
        context.applicationContext.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)

    fun usernames(context: Context): List<String> {
        val preferences = preferences(context)
        return listOf(
            preferences.getString(KEY_USERNAME, "").orEmpty(),
            preferences.getString(KEY_USERNAME_2, "").orEmpty(),
            preferences.getString(KEY_USERNAME_3, "").orEmpty()
        )
    }

    fun lastSeenEndTime(preferences: android.content.SharedPreferences, username: String): Long {
        val scopedKey = "$KEY_LAST_SEEN_END_TIME.${username.lowercase(Locale.ROOT)}"
        return preferences.getLong(scopedKey, 0L)
    }

    fun lastSeenUrls(preferences: android.content.SharedPreferences, username: String): Set<String> {
        val scopedKey = "$KEY_LAST_SEEN_URLS.${username.lowercase(Locale.ROOT)}"
        return preferences.getStringSet(scopedKey, emptySet()).orEmpty().toSet()
    }

    fun saveLastSeen(
        preferences: android.content.SharedPreferences,
        username: String,
        endTime: Long,
        urls: Set<String>
    ) {
        preferences.edit()
            .putLong("$KEY_LAST_SEEN_END_TIME.${username.lowercase(Locale.ROOT)}", endTime)
            .putStringSet("$KEY_LAST_SEEN_URLS.${username.lowercase(Locale.ROOT)}", urls)
            .apply()
    }

    fun migrateLegacyCursor(preferences: android.content.SharedPreferences) {
        val oldUsername = preferences.getString(KEY_USERNAME, "").orEmpty()
        if (oldUsername.isBlank()) return
        val endTimeKey = "$KEY_LAST_SEEN_END_TIME.${oldUsername.lowercase(Locale.ROOT)}"
        val urlsKey = "$KEY_LAST_SEEN_URLS.${oldUsername.lowercase(Locale.ROOT)}"
        val editor = preferences.edit()
        if (!preferences.contains(endTimeKey) && preferences.contains(KEY_LAST_SEEN_END_TIME)) {
            editor.putLong(endTimeKey, preferences.getLong(KEY_LAST_SEEN_END_TIME, 0L))
        }
        if (!preferences.contains(urlsKey) && preferences.contains(KEY_LAST_SEEN_URLS)) {
            editor.putStringSet(
                urlsKey,
                preferences.getStringSet(KEY_LAST_SEEN_URLS, emptySet()).orEmpty().toSet()
            )
        }
        editor.apply()
    }

    fun isEnabled(context: Context): Boolean =
        preferences(context).getBoolean(KEY_ENABLED, false)

    fun scanFrequency(context: Context): ChessComScanFrequency {
        val name = preferences(context).getString(KEY_FREQUENCY, null)
        return ChessComScanFrequency.entries.firstOrNull { it.name == name } ?: ChessComScanFrequency.DAILY
    }

    fun isValidUsername(username: String): Boolean =
        USERNAME_PATTERN.matches(username)

    private val USERNAME_PATTERN = Regex("[A-Za-z0-9_-]{1,30}")
}

object ChessComSyncScheduler {
    private const val PERIODIC_WORK = "chess_com_daily_sync"
    private const val IMMEDIATE_WORK = "chess_com_sync_now"
    private const val CLEANUP_WORK = "chess_com_game_cleanup"

    fun scheduleCleanup(context: Context) {
        val request = PeriodicWorkRequestBuilder<ChessComCleanupWorker>(24, TimeUnit.HOURS).build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            CLEANUP_WORK,
            ExistingPeriodicWorkPolicy.KEEP,
            request
        )
    }

    fun enable(context: Context, usernames: List<String>, frequency: ChessComScanFrequency) {
        val preferences = ChessComSyncPrefs.preferences(context)
        ChessComSyncPrefs.migrateLegacyCursor(preferences)
        preferences.edit()
            .putString(ChessComSyncPrefs.KEY_USERNAME, usernames.getOrElse(0) { "" })
            .putString(ChessComSyncPrefs.KEY_USERNAME_2, usernames.getOrElse(1) { "" })
            .putString(ChessComSyncPrefs.KEY_USERNAME_3, usernames.getOrElse(2) { "" })
            .putBoolean(ChessComSyncPrefs.KEY_ENABLED, true)
            .putString(ChessComSyncPrefs.KEY_FREQUENCY, frequency.name)
            .putString(ChessComSyncPrefs.KEY_STATUS, "Checking Chess.com for public games…")
            .apply()

        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val periodicRequest = PeriodicWorkRequestBuilder<ChessComSyncWorker>(frequency.interval, frequency.unit)
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.MINUTES)
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            PERIODIC_WORK,
            ExistingPeriodicWorkPolicy.UPDATE,
            periodicRequest
        )
        checkNow(context)
    }

    fun disable(context: Context) {
        ChessComSyncPrefs.preferences(context).edit()
            .putBoolean(ChessComSyncPrefs.KEY_ENABLED, false)
            .putString(ChessComSyncPrefs.KEY_STATUS, "Automatic Chess.com checks are off.")
            .apply()
        WorkManager.getInstance(context).cancelUniqueWork(PERIODIC_WORK)
        WorkManager.getInstance(context).cancelUniqueWork(IMMEDIATE_WORK)
    }

    fun checkNow(context: Context) {
        val request = OneTimeWorkRequestBuilder<ChessComSyncWorker>()
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()
            )
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.MINUTES)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            IMMEDIATE_WORK,
            ExistingWorkPolicy.KEEP,
            request
        )
    }
}

class ChessComSyncWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {
    private val preferences = ChessComSyncPrefs.preferences(context)

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        sync()
    }

    private fun sync(): Result {
        ChessComSyncPrefs.migrateLegacyCursor(preferences)
        var cleanupResult = try {
            ChessComPendingGames.prune(applicationContext)
        } catch (error: IOException) {
            return fail("Could not clean up saved game data: ${error.message}", retry = true)
        }
        if (!ChessComSyncPrefs.isEnabled(applicationContext)) return Result.success()
        val usernames = ChessComSyncPrefs.usernames(applicationContext)
            .map(String::trim)
            .filter(String::isNotBlank)
            .distinctBy { it.lowercase(Locale.ROOT) }
        if (usernames.isEmpty()) {
            return fail("Add at least one Chess.com username in Settings.", retry = false)
        }

        var readyCount = 0
        var expiredCount = 0
        var invalidCount = 0
        var shouldRetry = false
        val errors = mutableListOf<String>()
        for (username in usernames) {
            if (!ChessComSyncPrefs.isValidUsername(username)) {
                errors.add("@$username is not a valid Chess.com username.")
                continue
            }
            try {
                val result = syncAccount(username)
                readyCount += result.readyCount
                expiredCount += result.expiredCount
                invalidCount += result.invalidCount
                cleanupResult += result.cleanup
            } catch (error: CancellationException) {
                throw error
            } catch (error: NotificationPermissionException) {
                errors.add(error.message ?: "Notifications are disabled.")
                break
            } catch (error: ChessComApiException) {
                errors.add("@$username: ${error.message ?: "Chess.com request failed."}")
                if (error.statusCode == 429 || error.statusCode >= 500) {
                    shouldRetry = true
                    break
                }
            } catch (error: IOException) {
                errors.add("@$username: could not reach Chess.com (${error.message ?: "network error"}).")
                shouldRetry = true
                break
            } catch (error: Exception) {
                errors.add("@$username: sync failed (${error.message ?: error.javaClass.simpleName}).")
            }
        }

        val statusMessages = mutableListOf<String>()
        when {
            readyCount > 0 -> statusMessages.add("$readyCount new game(s) ready to analyze.")
            expiredCount > 0 -> statusMessages.add("Skipped $expiredCount game(s) completed more than 3 days ago.")
            invalidCount > 0 -> statusMessages.add("No valid new games were found; invalid PGNs were skipped.")
            else -> statusMessages.add("No new completed public games found.")
        }
        if (expiredCount > 0 && readyCount > 0) {
            statusMessages.add("Skipped $expiredCount game(s) completed more than 3 days ago.")
        }
        if (invalidCount > 0 && readyCount > 0) {
            statusMessages.add("Skipped $invalidCount invalid PGN(s).")
        }
        statusMessages.addAll(errors)
        cleanupResult.statusSuffix().trim().takeIf(String::isNotEmpty)?.let(statusMessages::add)
        preferences.edit().putString(ChessComSyncPrefs.KEY_STATUS, statusMessages.joinToString(" ")).apply()
        return if (shouldRetry) Result.retry() else Result.success()
    }

    private fun syncAccount(username: String): ChessComAccountSyncResult {
        val archives = ChessComApi.getArchives(username)
        if (archives.isEmpty()) return ChessComAccountSyncResult()

        val lastSeen = ChessComSyncPrefs.lastSeenEndTime(preferences, username)
        val seenAtLastTime = ChessComSyncPrefs.lastSeenUrls(preferences, username)
        val archiveUrls = archives.asReversed().let { newestFirst ->
            if (lastSeen == 0L) {
                newestFirst.take(1)
            } else {
                val lastSeenMonth = utcMonth(lastSeen)
                newestFirst.takeWhile { archiveMonth(it) >= lastSeenMonth }
            }
        }
        val archivedGames = archiveUrls.flatMap(ChessComApi::getGames)
        val supportedGames = archivedGames.filter {
            it.rules == "chess" && it.pgn.isNotBlank() && it.url.isNotBlank() && it.endTime > 0
        }
        val newGames = supportedGames.filter {
            it.endTime > lastSeen || (it.endTime == lastSeen && it.url !in seenAtLastTime)
        }.sortedBy { it.endTime }
        val cutoffTime = System.currentTimeMillis() - ChessComPendingGames.MAX_AGE_MILLIS
        val recentGames = newGames.filter { it.endTime * 1000L >= cutoffTime }
        val expiredNewGameCount = newGames.size - recentGames.size

        val gamesToNotify = if (lastSeen == 0L && recentGames.isNotEmpty()) {
            val newestTime = recentGames.maxOf { it.endTime }
            recentGames.filter { it.endTime == newestTime }
        } else {
            recentGames
        }
        var invalidCount = 0
        val readyGames = gamesToNotify.filter { game ->
            try {
                PgnLoader.parse(game.pgn)
                true
            } catch (_: Exception) {
                invalidCount++
                false
            }
        }

        if (readyGames.isNotEmpty() && !notificationsAllowed()) {
            throw NotificationPermissionException()
        }

        val (retainedGames, cleanup) = saveAndNotifyRetainedGames(
            games = readyGames,
            save = { game ->
                ChessComPendingGames.save(
                    applicationContext,
                    gameId(game.url),
                    game.pgn,
                    game.endTime,
                    username,
                    game.white,
                    game.black
                )
            },
            prune = { ChessComPendingGames.prune(applicationContext) },
            isRetained = { game -> ChessComPendingGames.file(applicationContext, gameId(game.url)).isFile },
            notify = { game -> ChessComNotifier.post(applicationContext, game, gameId(game.url)) }
        )

        val newestObserved = supportedGames.maxByOrNull { it.endTime }
        if (newestObserved != null && (lastSeen == 0L || newGames.isNotEmpty())) {
            val latestTime = maxOf(lastSeen, newestObserved.endTime)
            val urlsAtLatestTime = supportedGames
                .filter { it.endTime == latestTime }
                .map { it.url }
                .toSet()
            ChessComSyncPrefs.saveLastSeen(preferences, username, latestTime, urlsAtLatestTime)
        }

        return ChessComAccountSyncResult(
            readyCount = retainedGames.size,
            expiredCount = expiredNewGameCount,
            invalidCount = invalidCount,
            cleanup = cleanup
        )
    }

    private fun notificationsAllowed(): Boolean =
        NotificationManagerCompat.from(applicationContext).areNotificationsEnabled() &&
            (Build.VERSION.SDK_INT < 33 ||
                ContextCompat.checkSelfPermission(applicationContext, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED)

    private fun fail(message: String, retry: Boolean): Result {
        preferences.edit().putString(ChessComSyncPrefs.KEY_STATUS, message).apply()
        return if (retry) Result.retry() else Result.success()
    }

    private fun archiveMonth(url: String): Int {
        val match = ARCHIVE_PATTERN.find(url)
            ?: throw IOException("Chess.com returned an invalid game archive URL.")
        return match.groupValues[1].toInt() * 12 + match.groupValues[2].toInt() - 1
    }

    private fun utcMonth(epochSeconds: Long): Int {
        val calendar = Calendar.getInstance(TimeZone.getTimeZone("UTC"))
        calendar.timeInMillis = epochSeconds * 1000L
        return calendar.get(Calendar.YEAR) * 12 + calendar.get(Calendar.MONTH)
    }

    private fun gameId(url: String): String =
        MessageDigest.getInstance("SHA-256").digest(url.toByteArray())
            .joinToString("") { "%02x".format(it) }

    private class NotificationPermissionException :
        Exception("Game found, but notifications are disabled. Allow Chess4Me notifications in Android Settings.")

    private object ChessComApi {
        fun getArchives(username: String): List<String> {
            val encodedUsername = java.net.URLEncoder.encode(username, Charsets.UTF_8.name())
            val json = JSONObject(get("https://api.chess.com/pub/player/$encodedUsername/games/archives"))
            val archives = json.optJSONArray("archives") ?: return emptyList()
            return (0 until archives.length()).mapNotNull { index ->
                archives.optString(index).takeIf { it.isNotBlank() }?.also(::validateArchiveUrl)
            }
        }

        fun getGames(archiveUrl: String): List<ChessComGame> {
            validateArchiveUrl(archiveUrl)
            val games = JSONObject(get(archiveUrl)).optJSONArray("games") ?: return emptyList()
            return (0 until games.length()).mapNotNull { index ->
                val item = games.optJSONObject(index) ?: return@mapNotNull null
                val white = item.optJSONObject("white")
                val black = item.optJSONObject("black")
                ChessComGame(
                    url = item.optString("url"),
                    pgn = item.optString("pgn"),
                    endTime = item.optLong("end_time"),
                    white = white?.optString("username")?.takeIf { it.isNotBlank() } ?: "White",
                    black = black?.optString("username")?.takeIf { it.isNotBlank() } ?: "Black",
                    rules = item.optString("rules", "chess")
                )
            }
        }

        private fun validateArchiveUrl(url: String) {
            val uri = java.net.URI(url)
            if (uri.scheme != "https" || uri.host != "api.chess.com" ||
                !ARCHIVE_PATTERN.containsMatchIn(uri.path.orEmpty())
            ) {
                throw IOException("Chess.com returned an unexpected archive URL.")
            }
        }

        private fun get(address: String): String {
            val connection = URL(address).openConnection() as HttpURLConnection
            try {
                connection.requestMethod = "GET"
                connection.connectTimeout = 15_000
                connection.readTimeout = 20_000
                connection.setRequestProperty("Accept", "application/json")
                connection.setRequestProperty("User-Agent", "Chess4Me Android")
                val status = connection.responseCode
                val body = (if (status in 200..299) connection.inputStream else connection.errorStream)
                    ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                if (status !in 200..299) {
                    val message = when (status) {
                        404 -> "Chess.com username not found or no public archives are available."
                        429 -> "Chess.com is rate-limiting requests. The app will retry later."
                        else -> "Chess.com returned HTTP $status."
                    }
                    throw ChessComApiException(status, message)
                }
                return body
            } finally {
                connection.disconnect()
            }
        }
    }

    private class ChessComApiException(val statusCode: Int, message: String) : IOException(message)

    companion object {
        private val ARCHIVE_PATTERN = Regex("""/games/(\d{4})/(\d{2})$""")
    }
}

class ChessComCleanupWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        try {
            ChessComPendingGames.prune(applicationContext)
            Result.success()
        } catch (error: IOException) {
            ChessComSyncPrefs.preferences(applicationContext).edit()
                .putString(ChessComSyncPrefs.KEY_STATUS, "Could not clean up saved game data: ${error.message}")
                .apply()
            Result.retry()
        }
    }
}

internal data class PendingGameCleanupResult(
    val expiredCount: Int = 0,
    val overLimitCount: Int = 0
) {
    operator fun plus(other: PendingGameCleanupResult) = PendingGameCleanupResult(
        expiredCount + other.expiredCount,
        overLimitCount + other.overLimitCount
    )

    fun statusSuffix(): String = buildList {
        if (expiredCount > 0) add("Removed $expiredCount game(s) older than 3 days.")
        if (overLimitCount > 0) add("Removed $overLimitCount oldest game(s) to keep the 30-game limit.")
    }.takeIf { it.isNotEmpty() }?.joinToString(separator = " ", prefix = " ") ?: ""
}

internal data class PendingGameFilesToDelete(
    val expired: List<File>,
    val overLimit: List<File>
)

internal fun <T> saveAndNotifyRetainedGames(
    games: List<T>,
    save: (T) -> Unit,
    prune: () -> PendingGameCleanupResult,
    isRetained: (T) -> Boolean,
    notify: (T) -> Unit
): Pair<List<T>, PendingGameCleanupResult> {
    games.forEach(save)
    val cleanup = prune()
    val retained = games.filter(isRetained)
    retained.forEach(notify)
    return retained to cleanup
}

object ChessComPendingGames {
    const val MAX_GAMES = 30
    const val MAX_AGE_MILLIS = 3L * 24 * 60 * 60 * 1000

    fun file(context: Context, gameId: String) =
        File(context.applicationContext.filesDir, "chess_com_games/$gameId.pgn")

    private fun metadataFile(gameFile: File) =
        File(gameFile.parentFile, "${gameFile.nameWithoutExtension}.json")

    fun read(context: Context, gameId: String): String = readFile(file(context, gameId))

    internal fun readFile(gameFile: File): String = gameFile.readText()

    fun save(
        context: Context,
        gameId: String,
        pgn: String,
        endTime: Long,
        username: String,
        white: String,
        black: String
    ) {
        val gameFile = file(context, gameId)
        val metadata = metadataFile(gameFile)
        gameFile.parentFile?.mkdirs()
        gameFile.writeText(pgn)
        if (!gameFile.setLastModified(endTime * 1000L)) {
            gameFile.delete()
            throw IOException("Could not record the game's completion time.")
        }
        val metadataContents = JSONObject()
            .put("username", username)
            .put("white", white)
            .put("black", black)
            .toString()
        try {
            metadata.writeText(metadataContents)
        } catch (error: IOException) {
            gameFile.delete()
            metadata.delete()
            throw error
        }
    }

    fun list(context: Context): List<SavedChessComGame> {
        val directory = File(context.applicationContext.filesDir, "chess_com_games")
        return savedGameFiles(directory).asSequence()
            .map { gameFile ->
                val metadata = metadataFile(gameFile)
                if (metadata.exists()) {
                    try {
                        val values = JSONObject(metadata.readText())
                        SavedChessComGame(
                            gameId = gameFile.nameWithoutExtension,
                            username = values.getString("username"),
                            white = values.getString("white"),
                            black = values.getString("black"),
                            completedAtMillis = gameFile.lastModified()
                        )
                    } catch (error: org.json.JSONException) {
                        throw IOException("Could not read saved game details for ${gameFile.name}.", error)
                    }
                } else {
                    SavedChessComGame(
                        gameId = gameFile.nameWithoutExtension,
                        username = "Unknown username",
                        white = "Saved Chess.com game",
                        black = "",
                        completedAtMillis = gameFile.lastModified()
                    )
                }
            }
            .sortedByDescending { it.completedAtMillis }
            .toList()
    }

    fun delete(context: Context, gameId: String) {
        deleteFiles(file(context, gameId))
    }

    internal fun savedGameFiles(directory: File): List<File> {
        if (!directory.exists()) return emptyList()
        val files = directory.listFiles()
            ?: throw IOException("Could not list saved Chess.com games.")
        return files.filter { it.isFile && it.extension == "pgn" }
    }

    internal fun deleteFiles(gameFile: File) {
        val metadata = metadataFile(gameFile)
        if (!metadata.delete() && metadata.exists()) {
            throw IOException("Could not delete the saved Chess.com game details.")
        }
        if (!gameFile.delete() && gameFile.exists()) {
            throw IOException("Could not delete the saved Chess.com game.")
        }
    }

    internal fun prune(context: Context): PendingGameCleanupResult {
        val directory = File(context.applicationContext.filesDir, "chess_com_games")
        val toDelete = selectFilesToDelete(savedGameFiles(directory), System.currentTimeMillis())
        (toDelete.expired + toDelete.overLimit).forEach { gameFile ->
            deleteFiles(gameFile)
            cancelNotification(context, gameFile.nameWithoutExtension)
        }
        return PendingGameCleanupResult(toDelete.expired.size, toDelete.overLimit.size)
    }

    internal fun selectFilesToDelete(files: List<File>, nowMillis: Long): PendingGameFilesToDelete {
        val games = files.filter { it.isFile && it.extension == "pgn" }
        val expired = games.filter { nowMillis - it.lastModified() > MAX_AGE_MILLIS }
        val expiredPaths = expired.map { it.absolutePath }.toSet()
        val remaining = games.filterNot { it.absolutePath in expiredPaths }
        val excessCount = (remaining.size - MAX_GAMES).coerceAtLeast(0)
        val overLimit = remaining.sortedBy { it.lastModified() }.take(excessCount)
        return PendingGameFilesToDelete(expired, overLimit)
    }

    fun cancelNotification(context: Context, gameId: String) {
        NotificationManagerCompat.from(context).cancel(gameId.hashCode())
    }
}

private object ChessComNotifier {
    private const val CHANNEL_ID = "chess_com_games"

    fun post(context: Context, game: ChessComGame, gameId: String) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Chess.com games", NotificationManager.IMPORTANCE_DEFAULT)
            )
        }
        val intent = Intent(context, MainActivity::class.java).apply {
            putExtra(MainActivity.EXTRA_CHESS_COM_GAME_ID, gameId)
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            gameId.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val date = DateFormat.getDateInstance(DateFormat.MEDIUM, Locale.getDefault())
            .format(Date(game.endTime * 1000L))
        
        if (Build.VERSION.SDK_INT >= 33) {
            if (androidx.core.content.ContextCompat.checkSelfPermission(
                    context,
                    android.Manifest.permission.POST_NOTIFICATIONS
                ) == android.content.pm.PackageManager.PERMISSION_GRANTED
            ) {
                NotificationManagerCompat.from(context).notify(
                    gameId.hashCode(),
                    NotificationCompat.Builder(context, CHANNEL_ID)
                        .setSmallIcon(com.chess4me.app.R.drawable.ic_notification_king)
                        .setContentTitle("${game.white} vs ${game.black}")
                        .setContentText("$date · tap to open and analyze")
                        .setStyle(NotificationCompat.BigTextStyle().bigText("$date · tap to open this game in Chess4Me."))
                        .setContentIntent(pendingIntent)
                        .setAutoCancel(true)
                        .build()
                )
            }
        } else {
            NotificationManagerCompat.from(context).notify(
                gameId.hashCode(),
                NotificationCompat.Builder(context, CHANNEL_ID)
                    .setSmallIcon(com.chess4me.app.R.drawable.ic_notification_king)
                    .setContentTitle("${game.white} vs ${game.black}")
                    .setContentText("$date · tap to open and analyze")
                    .setStyle(NotificationCompat.BigTextStyle().bigText("$date · tap to open this game in Chess4Me."))
                    .setContentIntent(pendingIntent)
                    .setAutoCancel(true)
                    .build()
            )
        }
    }
}
