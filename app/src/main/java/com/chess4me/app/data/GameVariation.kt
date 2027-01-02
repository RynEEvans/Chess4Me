package com.chess4me.app.data

import com.github.bhlangonijr.chesslib.Board
import com.github.bhlangonijr.chesslib.move.Move

enum class PracticeGameStatus { ACTIVE, CHECKMATE, STALEMATE, DRAW }

@ConsistentCopyVisibility
data class GameVariation private constructor(
    val game: LoadedGame,
    val anchorPly: Int
) {
    val moveCount: Int get() = game.plies - anchorPly

    fun legalMoves(): List<Move> = board().legalMoves()

    fun practiceStatus(): PracticeGameStatus {
        val board = board()
        return when {
            board.isMated -> PracticeGameStatus.CHECKMATE
            board.isStaleMate -> PracticeGameStatus.STALEMATE
            board.isInsufficientMaterial || board.isRepetition(5) || board.halfMoveCounter >= 150 ->
                PracticeGameStatus.DRAW
            else -> PracticeGameStatus.ACTIVE
        }
    }

    fun play(move: Move): GameVariation {
        val board = board()
        require(move in board.legalMoves()) { "That move is not legal in this position." }
        val san = checkNotNull(ReviewEngine.bestMoveSan(game, game.plies, move.toString(), board.sideToMove)) {
            "Could not describe the variation move."
        }
        val side = board.sideToMove
        check(board.doMove(move)) { "Could not play the variation move." }
        val uci = move.toString()
        val position = GamePosition(
            ply = game.plies + 1,
            board = PgnLoader.snapshot(board),
            sideToMove = board.sideToMove,
            san = san,
            uci = uci,
            from = move.from,
            to = move.to,
            playedBy = side
        )
        return copy(game = game.copy(
            positions = game.positions + position,
            uciMoves = game.uciMoves + uci
        ))
    }

    fun undo(): GameVariation {
        if (moveCount == 0) return this
        return copy(game = game.copy(
            positions = game.positions.dropLast(1),
            uciMoves = game.uciMoves.dropLast(1)
        ))
    }

    private fun board(): Board {
        val board = Board()
        game.startFen?.let(board::loadFromFen)
        for (uci in game.uciMoves) {
            val move = Move(uci, board.sideToMove)
            check(move in board.legalMoves() && board.doMove(move)) {
                "Could not restore the variation position."
            }
        }
        return board
    }

    companion object {
        fun newGame(): GameVariation {
            val board = Board()
            return start(
                LoadedGame(
                    white = "White",
                    black = "Black",
                    event = null,
                    date = null,
                    result = null,
                    startFen = null,
                    positions = listOf(GamePosition(0, PgnLoader.snapshot(board), board.sideToMove)),
                    uciMoves = emptyList()
                ),
                0
            )
        }

        fun start(game: LoadedGame, ply: Int): GameVariation {
            require(ply in 0..game.plies) { "Invalid variation starting position." }
            return GameVariation(
                game.copy(positions = game.positions.take(ply + 1), uciMoves = game.uciMoves.take(ply)),
                ply
            )
        }
    }
}
