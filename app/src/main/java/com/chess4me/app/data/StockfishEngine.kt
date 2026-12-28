package com.chess4me.app.data

import android.annotation.TargetApi
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.InputStreamReader
import java.io.OutputStreamWriter

/**
 * Drives the bundled Stockfish 19 Android binary over the UCI protocol.
 * All commands are serialized so only one `go` runs at a time.
 */
@TargetApi(26)
class StockfishEngine(private val binaryPath: String) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()

    private var process: Process? = null
    private var stdin: BufferedWriter? = null
    private var readerJob: Job? = null
    private var stderrJob: Job? = null

    @Volatile private var uciOk = CompletableDeferred<Unit>()
    @Volatile private var readyOk = CompletableDeferred<Unit>()
    @Volatile private var pending: Pending? = null

    private class Pending(val deferred: CompletableDeferred<EngineAnalysis>) {
        var maxDepth = -1
        val variations = mutableMapOf<Int, EngineAnalysis>()
    }

    val isRunning: Boolean get() = process?.isAlive == true

    suspend fun start(threads: Int, hashMb: Int) = mutex.withLock {
        if (process?.isAlive == true) return@withLock
        val p = ProcessBuilder(binaryPath)
            .redirectErrorStream(false)
            .start()
        process = p
        stdin = BufferedWriter(OutputStreamWriter(p.outputStream, Charsets.US_ASCII))
        uciOk = CompletableDeferred()
        readyOk = CompletableDeferred()

        stderrJob = scope.launch {
            try {
                BufferedReader(InputStreamReader(p.errorStream, Charsets.UTF_8)).use { r ->
                    while (true) {
                        val line = r.readLine() ?: break
                        Log.w(TAG, "stderr: $line")
                    }
                }
            } catch (_: Exception) {}
        }

        readerJob = scope.launch {
            try {
                BufferedReader(InputStreamReader(p.inputStream, Charsets.UTF_8)).use { reader ->
                    while (true) {
                        val line = reader.readLine() ?: break
                        handleLine(line)
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "reader ended", e)
            } finally {
                pending?.deferred?.completeExceptionally(
                    IllegalStateException("Stockfish stopped unexpectedly")
                )
                pending = null
            }
        }

        send("uci")
        withTimeout(15_000) { uciOk.await() }
        send("setoption name Threads value $threads")
        send("setoption name Hash value $hashMb")
        send("setoption name MultiPV value $CANDIDATE_MOVE_COUNT")
        send("isready")
        withTimeout(15_000) { readyOk.await() }
        Log.i(TAG, "Stockfish 19 started")
    }

    suspend fun setLimits(threads: Int, hashMb: Int) = mutex.withLock {
        if (process?.isAlive != true) return@withLock
        send("setoption name Threads value $threads")
        send("setoption name Hash value $hashMb")
        send("isready")
        withTimeout(15_000) { readyOk.await() }
    }

    /** Analyzes the position reached by [positionCommand] (e.g. "startpos moves e2e4 e7e5"). */
    suspend fun analyze(positionCommand: String, depth: Int): EngineAnalysis = mutex.withLock {
        val proc = process
        if (proc == null || !proc.isAlive) throw IllegalStateException("Stockfish is not running")
        stopPendingLocked()

        val req = Pending(CompletableDeferred())
        pending = req
        try {
            send("position $positionCommand")
            waitReadyLocked()
            send("go depth ${depth.coerceIn(1, 30)}")
            withTimeout(180_000) { req.deferred.await() }
        } catch (e: CancellationException) {
            runCatching { send("stop") }
            withContext(NonCancellable) {
                runCatching { withTimeout(5_000) { req.deferred.await() } }
            }
            throw e
        } finally {
            if (pending === req) pending = null
        }
    }

    fun stop() {
        pending?.deferred?.cancel()
        pending = null
        runCatching { stdin?.write("stop\n"); stdin?.flush() }
        readerJob?.cancel()
        stderrJob?.cancel()
        runCatching { process?.destroy() }
        process = null
        stdin = null
    }

    private suspend fun stopPendingLocked() {
        val current = pending ?: return
        runCatching { send("stop") }
        withContext(NonCancellable) {
            runCatching { withTimeout(8_000) { current.deferred.await() } }
        }
        pending = null
    }

    private suspend fun waitReadyLocked() {
        readyOk = CompletableDeferred()
        send("isready")
        withTimeout(15_000) { readyOk.await() }
    }

    private fun send(command: String) {
        val w = stdin ?: throw IllegalStateException("Stockfish is not running")
        w.write(command)
        w.write("\n")
        w.flush()
    }

    private fun handleLine(line: String) {
        when {
            line == "uciok" -> uciOk.complete(Unit)
            line == "readyok" -> readyOk.complete(Unit)
            line.startsWith("info ") -> {
                val p = pending ?: return
                val parsed = UciInfoParser.parse(line) ?: return
                if (parsed.analysis.depth > p.maxDepth) {
                    p.maxDepth = parsed.analysis.depth
                    p.variations.entries.removeIf { it.value.depth < p.maxDepth }
                }
                if (parsed.analysis.depth == p.maxDepth) {
                    p.variations[parsed.multiPv] = parsed.analysis
                }
            }
            line.startsWith("bestmove ") -> {
                val p = pending ?: return
                val move = line.substringAfter("bestmove ").substringBefore(' ').trim()
                val candidates = p.variations.toSortedMap().values.mapNotNull { variation ->
                    variation.pv.firstOrNull()?.let { firstMove ->
                        EngineCandidate(
                            moveUci = firstMove,
                            scoreCp = variation.scoreCp,
                            mateIn = variation.mateIn,
                            depth = variation.depth
                        )
                    }
                }.distinctBy { it.moveUci }
                val best = (p.variations[1] ?: EngineAnalysis()).copy(
                    bestMoveUci = move.takeIf { it != "(none)" && it.isNotEmpty() },
                    candidates = candidates
                )
                pending = null
                p.deferred.complete(best)
            }
        }
    }

    companion object {
        private const val TAG = "StockfishEngine"
        private const val CANDIDATE_MOVE_COUNT = 3
    }
}

internal data class ParsedEngineInfo(val multiPv: Int, val analysis: EngineAnalysis)

internal object UciInfoParser {
    fun parse(line: String): ParsedEngineInfo? {
        val tokens = line.trim().split(Regex("\\s+"))
        if (tokens.firstOrNull() != "info") return null

        var depth = -1
        var scoreCp: Int? = null
        var mateIn: Int? = null
        var nodes = 0L
        var nps = 0L
        var pv = emptyList<String>()
        var multiPv = 1

        var i = 1
        while (i < tokens.size) {
            when (tokens[i]) {
                "depth" -> { i++; depth = tokens.getOrNull(i)?.toIntOrNull() ?: -1 }
                "multipv" -> { i++; multiPv = tokens.getOrNull(i)?.toIntOrNull() ?: 1 }
                "score" -> {
                    i++
                    when (tokens.getOrNull(i)) {
                        "cp" -> { i++; scoreCp = tokens.getOrNull(i)?.toIntOrNull() }
                        "mate" -> { i++; mateIn = tokens.getOrNull(i)?.toIntOrNull() }
                    }
                }
                "nodes" -> { i++; nodes = tokens.getOrNull(i)?.toLongOrNull() ?: 0L }
                "nps" -> { i++; nps = tokens.getOrNull(i)?.toLongOrNull() ?: 0L }
                "pv" -> {
                    pv = tokens.drop(i + 1)
                    break
                }
            }
            i++
        }
        if (depth < 1 || multiPv < 1 || (scoreCp == null && mateIn == null)) return null
        return ParsedEngineInfo(
            multiPv = multiPv,
            analysis = EngineAnalysis(
                scoreCp = scoreCp,
                mateIn = mateIn,
                depth = depth,
                pv = pv,
                nodes = nodes,
                nps = nps
            )
        )
    }
}
