package com.chess4me.app.data

import com.github.bhlangonijr.chesslib.Board
import com.github.bhlangonijr.chesslib.Piece
import com.github.bhlangonijr.chesslib.Square
import com.github.bhlangonijr.chesslib.move.Move

object PgnLoader {

    val SAMPLE_GAMES = listOf(
        SampleGame(
            title = "Opera Game · Morphy vs Brunswick & Isouard (1858)",
            pgn = """[Event "Paris Opera"]
[Site "Paris FRA"]
[Date "1858.10.??"]
[White "Paul Morphy"]
[Black "Duke of Brunswick & Count Isouard"]
[Result "1-0"]

1. e4 e5 2. Nf3 d6 3. d4 Bg4 4. dxe5 Bxf3 5. Qxf3 dxe5 6. Bc4 Nf6
7. Qb3 Qe7 8. Nc3 c6 9. Bg5 b5 10. Nxb5 cxb5 11. Bxb5+ Nbd7
12. O-O-O Rd8 13. Rxd7 Rxd7 14. Rd1 Qe6 15. Bxd7+ Nxd7 16. Qb8+ Nxb8
17. Rd8# 1-0"""
        ),
        SampleGame(
            title = "Immortal Game · Anderssen vs Kieseritzky (1851)",
            pgn = """[Event "London"]
[Site "London ENG"]
[Date "1851.06.21"]
[White "Adolf Anderssen"]
[Black "Lionel Kieseritzky"]
[Result "1-0"]

1. e4 e5 2. f4 exf4 3. Bc4 Qh4+ 4. Kf1 b5 5. Bxb5 Nf6 6. Nf3 Qh6
7. d3 Nh5 8. Nh4 Qg5 9. Nf5 c6 10. g4 Nf6 11. Rg1 cxb5 12. h4 Qg6
13. h5 Qg5 14. Qf3 Ng8 15. Bxf4 Qf6 16. Nc3 Bc5 17. Nd5 Qxb2
18. Bd6 Bxg1 19. e5 Qxa1+ 20. Ke2 Na6 21. Nxg7+ Kd8 22. Qf6+ Nxf6
23. Be7# 1-0"""
        )
    )

    data class SampleGame(val title: String, val pgn: String)

    class PgnParseException(message: String) : Exception(message)

    fun parse(input: String): LoadedGame {
        val tags = mutableMapOf<String, String>()
        val moveText = StringBuilder()
        var inTags = true

        input.lineSequence().forEach { raw ->
            val line = raw.trim()
            if (inTags) {
                val m = Regex("""^\[(\w+)\s+"([^"]*)"\]\s*$""").find(line)
                if (m != null) {
                    tags[m.groupValues[1]] = m.groupValues[2]
                    return@forEach
                }
                if (line.isEmpty()) return@forEach
                inTags = false
            }
            moveText.append(line).append(' ')
        }

        var clean = moveText.toString()
        // Remove comments, line comments, variations, NAGs, move numbers and results
        clean = clean.replace(Regex("""\{[^}]*\}"""), " ")
        clean = clean.replace(Regex(""";[^\n]*"""), " ")
        var prev: String
        do {
            prev = clean
            clean = clean.replace(Regex("""\([^()]*\)"""), " ")
        } while (clean != prev)
        clean = clean.replace(Regex("""\$\d+"""), " ")
        clean = clean.replace(Regex("""\d+\.(?:\.\.)?"""), " ")
        clean = clean.replace(Regex("""(1-0|0-1|1/2-1/2|\*)"""), " ")
        clean = clean.replace("e.p.", "")

        val sanTokens = clean.split(Regex("""\s+""")).filter { it.isNotBlank() }
        if (sanTokens.isEmpty()) throw PgnParseException("No moves found. Paste a PGN with moves such as 1. e4 e5.")

        val startFen = tags["FEN"]?.takeIf { it.isNotBlank() }
        val board = Board()
        if (startFen != null) {
            runCatching { board.loadFromFen(startFen) }
                .onFailure { throw PgnParseException("Invalid FEN tag: ${it.message}") }
        }

        val positions = mutableListOf(
            GamePosition(ply = 0, board = snapshot(board), sideToMove = board.sideToMove)
        )
        val uciMoves = mutableListOf<String>()

        sanTokens.forEachIndexed { index, san ->
            val applied = runCatching { board.doMove(san) }.getOrElse {
                throw PgnParseException("Could not parse move ${index + 1} (\"$san\"). Check that the PGN is valid.")
            }
            if (!applied) {
                throw PgnParseException("Illegal move ${index + 1} (\"$san\"). Check that the PGN is valid.")
            }
            val backup = board.backup.last()
            val move: Move = backup.move
            val uci = move.toString()
            val side = backup.sideToMove
            uciMoves.add(uci)
            if (index < 5) {
                println("DEBUG: index=$index SAN=$san UCI=$uci from=${move.from} to=${move.to} backup_size=${board.backup.size}")
            }
            positions.add(
                GamePosition(
                    ply = positions.size,
                    board = snapshot(board),
                    sideToMove = board.sideToMove,
                    san = san,
                    uci = uci,
                    from = move.from,
                    to = move.to,
                    playedBy = side
                )
            )
        }

        return LoadedGame(
            white = tags["White"] ?: "White",
            black = tags["Black"] ?: "Black",
            event = tags["Event"],
            date = tags["Date"],
            result = tags["Result"],
            startFen = startFen,
            positions = positions,
            uciMoves = uciMoves
        )
    }

    private fun snapshot(board: Board): List<List<Piece>> =
        (8 downTo 1).map { rank ->
            ('a'..'h').map { file ->
                board.getPiece(Square.fromValue("$file$rank".uppercase()))
            }
        }
}
