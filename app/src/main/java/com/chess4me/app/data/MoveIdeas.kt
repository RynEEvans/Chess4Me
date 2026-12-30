package com.chess4me.app.data

import com.github.bhlangonijr.chesslib.Board
import com.github.bhlangonijr.chesslib.Piece
import com.github.bhlangonijr.chesslib.PieceType
import com.github.bhlangonijr.chesslib.Side
import com.github.bhlangonijr.chesslib.Square
import com.github.bhlangonijr.chesslib.move.Move
import java.util.Locale

sealed interface MoveIdeasResult {
    data class Available(val observations: List<String>) : MoveIdeasResult
    data object Unavailable : MoveIdeasResult
}

/** Describes observable features, not Stockfish's reasons for choosing a move. */
object MoveIdeas {
    private val uciPattern = Regex("[a-h][1-8][a-h][1-8][qrbn]?")
    private val center = setOf(Square.D4, Square.E4, Square.D5, Square.E5)

    fun describe(game: LoadedGame, ply: Int, moveUci: String): MoveIdeasResult {
        if (ply !in 0..game.plies || !uciPattern.matches(moveUci)) {
            return MoveIdeasResult.Unavailable
        }

        val board = Board()
        game.startFen?.let(board::loadFromFen)
        for (uci in game.movesTo(ply)) {
            if (!uciPattern.matches(uci)) return MoveIdeasResult.Unavailable
            val move = Move(uci, board.sideToMove)
            if (move !in board.legalMoves() || !board.doMove(move)) {
                return MoveIdeasResult.Unavailable
            }
        }
        val move = Move(moveUci, board.sideToMove)
        if (move !in board.legalMoves()) return MoveIdeasResult.Unavailable

        val side = board.sideToMove
        val opponent = if (side == Side.WHITE) Side.BLACK else Side.WHITE
        val piece = board.getPiece(move.from)
        val captured = board.getPiece(move.to)
        val enPassant = piece.pieceType == PieceType.PAWN &&
            captured == Piece.NONE && move.from.file != move.to.file
        val beforeAttacks = attacksBy(board, move.from, side)
        val observations = mutableListOf<String>()

        if (captured != Piece.NONE || enPassant) {
            val name = if (enPassant) "pawn en passant" else captured.pieceType.label()
            observations += "Captures the opponent's $name."
        }
        if (piece.pieceType == PieceType.KING &&
            kotlin.math.abs(move.from.ordinal - move.to.ordinal) == 2
        ) {
            observations += "Castles, moving the king and rook at the same time."
        }
        if (move.promotion != Piece.NONE) {
            observations += "Promotes the pawn to a ${move.promotion.pieceType.label()}."
        }
        if (move.to in center && move.from !in center) {
            observations += "Occupies a central square (${move.to.label()})."
        }
        val homeSquares = when (piece.pieceType) {
            PieceType.KNIGHT -> if (side == Side.WHITE) setOf(Square.B1, Square.G1) else setOf(Square.B8, Square.G8)
            PieceType.BISHOP -> if (side == Side.WHITE) setOf(Square.C1, Square.F1) else setOf(Square.C8, Square.F8)
            else -> emptySet()
        }
        if (move.from in homeSquares) {
            observations += "Moves the ${piece.pieceType.label()} off its original square."
        }

        if (!board.doMove(move)) return MoveIdeasResult.Unavailable
        if (board.isMated) {
            observations += "Delivers checkmate."
        } else if (board.isKingAttacked) {
            observations += "Gives check."
        }

        val afterAttacks = attacksBy(board, move.to, side)
        val newAttacks = afterAttacks - beforeAttacks
        val attackedPieces = newAttacks.filter {
            val target = board.getPiece(it)
            target != Piece.NONE && target.pieceSide == opponent && target.pieceType != PieceType.KING
        }
        if (attackedPieces.isNotEmpty()) {
            val targets = attackedPieces.joinToString(" and ") {
                "${board.getPiece(it).pieceType.label()} on ${it.label()}"
            }
            observations += "Attacks the opponent's $targets."
        }
        val defendedPieces = newAttacks.filter {
            val target = board.getPiece(it)
            target != Piece.NONE && target.pieceSide == side &&
                target.pieceType != PieceType.KING && board.squareAttackedBy(it, opponent) != 0L
        }
        if (defendedPieces.isNotEmpty()) {
            val targets = defendedPieces.joinToString(" and ") {
                "${board.getPiece(it).pieceType.label()} on ${it.label()}"
            }
            observations += "Adds apparent protection to the attacked $targets."
        }
        return MoveIdeasResult.Available(observations)
    }

    private fun attacksBy(board: Board, from: Square, side: Side): Set<Square> =
        Square.entries.filterTo(mutableSetOf()) {
            it != Square.NONE && board.squareAttackedBy(it, side) and from.bitboard != 0L
        }

    private fun PieceType.label(): String = name.lowercase(Locale.ROOT)
    private fun Square.label(): String = name.lowercase(Locale.ROOT)
}
