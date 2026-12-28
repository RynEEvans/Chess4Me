package com.chess4me.app.data

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import com.chess4me.app.MainActivity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

class GameReviewWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val jobId = inputData.getString(KEY_JOB_ID) ?: id.toString()
        val pgnFile = inputData.getString(KEY_PGN_FILE)?.let(::File)
            ?: return@withContext failure("The game file is missing.")
        val pgn = try {
            pgnFile.readText()
        } catch (error: Exception) {
            pgnFile.delete()
            return@withContext failure("Could not read the game: ${error.message ?: "unknown error"}")
        }
        val game = try {
            PgnLoader.parse(pgn)
        } catch (error: Exception) {
            pgnFile.delete()
            return@withContext failure("Could not read the game: ${error.message ?: "unknown error"}")
        }
        val enginePath = File(applicationContext.applicationInfo.nativeLibraryDir, "libstockfish.so")
        if (!enginePath.exists()) {
            pgnFile.delete()
            return@withContext failure("Stockfish 19 binary is missing from the APK.")
        }

        val depth = inputData.getInt(KEY_DEPTH, 14)
        val threads = inputData.getInt(KEY_THREADS, 2)
        val hashMb = inputData.getInt(KEY_HASH_MB, 64)
        val engine = StockfishEngine(enginePath.absolutePath)
        try {
            enginePath.setExecutable(true)
            setForeground(foregroundInfo(jobId, game, 0, game.plies + 1))
            engine.start(threads, hashMb)
            val analyses = mutableListOf<EngineAnalysis>()
            for (ply in 0..game.plies) {
                analyses.add(engine.analyze(game.positionCommand(ply), depth))
                val completed = ply + 1
                setProgress(
                    Data.Builder()
                        .putInt(KEY_COMPLETED, completed)
                        .putInt(KEY_TOTAL, game.plies + 1)
                        .build()
                )
                setForeground(foregroundInfo(jobId, game, completed, game.plies + 1))
            }

            val resultFile = ReviewResultStore.write(applicationContext, jobId, analyses)
            GameReviewNotifications.postCompleted(applicationContext, jobId, game)
            pgnFile.delete()
            Result.success(
                Data.Builder()
                    .putString(KEY_RESULT_FILE, resultFile.absolutePath)
                    .build()
            )
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            pgnFile.delete()
            failure("Stockfish 19 error: ${error.message ?: "unknown error"}")
        } finally {
            engine.stop()
        }
    }

    private fun foregroundInfo(jobId: String, game: LoadedGame, completed: Int, total: Int): ForegroundInfo {
        val notificationId = jobId.hashCode()
        val notification = GameReviewNotifications.progress(
            applicationContext,
            notificationId,
            game,
            completed,
            total
        )
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(
                notificationId,
                notification,
                android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            ForegroundInfo(notificationId, notification)
        }
    }

    private fun failure(message: String): Result =
        Result.failure(Data.Builder().putString(KEY_ERROR, message).build())

    companion object {
        const val KEY_JOB_ID = "job_id"
        const val KEY_PGN_FILE = "pgn_file"
        const val KEY_DEPTH = "depth"
        const val KEY_THREADS = "threads"
        const val KEY_HASH_MB = "hash_mb"
        const val KEY_COMPLETED = "completed"
        const val KEY_TOTAL = "total"
        const val KEY_RESULT_FILE = "result_file"
        const val KEY_ERROR = "error"
    }
}

object ReviewResultStore {
    fun write(context: Context, jobId: String, analyses: List<EngineAnalysis>): File {
        val directory = File(context.cacheDir, "game_reviews")
        if (!directory.exists() && !directory.mkdirs()) {
            throw IllegalStateException("Could not create the review results directory.")
        }
        val file = File(directory, "$jobId.json")
        val values = JSONArray()
        analyses.forEach { analysis ->
            values.put(
                JSONObject()
                    .put("bestMoveUci", analysis.bestMoveUci)
                    .put("scoreCp", analysis.scoreCp)
                    .put("mateIn", analysis.mateIn)
                    .put("depth", analysis.depth)
                    .put("pv", JSONArray(analysis.pv))
                    .put("nodes", analysis.nodes)
                    .put("nps", analysis.nps)
                    .put(
                        "candidates",
                        JSONArray().apply {
                            analysis.candidates.forEach { candidate ->
                                put(
                                    JSONObject()
                                        .put("moveUci", candidate.moveUci)
                                        .put("scoreCp", candidate.scoreCp)
                                        .put("mateIn", candidate.mateIn)
                                        .put("depth", candidate.depth)
                                )
                            }
                        }
                )
            )
        }
        file.writeText(values.toString())
        return file
    }

    fun read(file: File): List<EngineAnalysis> {
        val values = JSONArray(file.readText())
        return (0 until values.length()).map { index ->
            val value = values.getJSONObject(index)
            val candidates = value.getJSONArray("candidates")
            EngineAnalysis(
                bestMoveUci = value.nullableString("bestMoveUci"),
                scoreCp = value.nullableInt("scoreCp"),
                mateIn = value.nullableInt("mateIn"),
                depth = value.getInt("depth"),
                pv = value.getJSONArray("pv").let { pv ->
                    (0 until pv.length()).map(pv::getString)
                },
                nodes = value.getLong("nodes"),
                nps = value.getLong("nps"),
                candidates = (0 until candidates.length()).map { candidateIndex ->
                    val candidate = candidates.getJSONObject(candidateIndex)
                    EngineCandidate(
                        moveUci = candidate.getString("moveUci"),
                        scoreCp = candidate.nullableInt("scoreCp"),
                        mateIn = candidate.nullableInt("mateIn"),
                        depth = candidate.getInt("depth")
                    )
                }
            )
        }
    }

    private fun JSONObject.nullableString(name: String): String? =
        if (isNull(name)) null else getString(name)

    private fun JSONObject.nullableInt(name: String): Int? =
        if (isNull(name)) null else getInt(name)
}

private object GameReviewNotifications {
    private const val CHANNEL_ID = "game_review"
    private const val COMPLETED_NOTIFICATION_OFFSET = 0x40000000

    fun progress(
        context: Context,
        notificationId: Int,
        game: LoadedGame,
        completed: Int,
        total: Int
    ): android.app.Notification {
        ensureChannel(context)
        return NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(com.chess4me.app.R.drawable.ic_notification_king)
            .setContentTitle("Analyzing ${game.white} vs ${game.black}")
            .setContentText("$completed of $total positions analyzed")
            .setProgress(total, completed, false)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openAppIntent(context, notificationId))
            .build()
    }

    fun postCompleted(context: Context, jobId: String, game: LoadedGame) {
        val notificationManager = NotificationManagerCompat.from(context)
        if (!notificationManager.areNotificationsEnabled() ||
            (Build.VERSION.SDK_INT >= 33 &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
                PackageManager.PERMISSION_GRANTED)
        ) {
            return
        }

        ensureChannel(context)
        val notificationId = jobId.hashCode() xor COMPLETED_NOTIFICATION_OFFSET
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(com.chess4me.app.R.drawable.ic_notification_king)
            .setContentTitle("${game.white} vs ${game.black}")
            .setContentText("Game review complete · tap to open Chess4Me")
            .setAutoCancel(true)
            .setContentIntent(openAppIntent(context, notificationId))
            .build()
        try {
            notificationManager.notify(notificationId, notification)
        } catch (error: SecurityException) {
            Log.w(TAG, "Could not post game review notification", error)
        }
    }

    private fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= 26) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Game reviews", NotificationManager.IMPORTANCE_DEFAULT)
            )
        }
    }

    private fun openAppIntent(context: Context, requestCode: Int): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private const val TAG = "GameReviewWorker"
}
