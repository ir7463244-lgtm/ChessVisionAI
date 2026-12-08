package com.chessvision.ai

enum class Side { WHITE, BLACK }

data class Piece(val type: Char, val white: Boolean)

data class Move(
    val fromRow: Int,
    val fromCol: Int,
    val toRow: Int,
    val toCol: Int,
    val promotion: Char = 'q'
) {
    fun notation(): String {
        val files = "abcdefgh"
        val capture = ""
        return "${files[fromCol]}${8 - fromRow}${capture}${files[toCol]}${8 - toRow}"
    }
}

class ChessEngine {
    var board: Array<Array<Piece?>> = initialBoard()
    var whiteToMove = true
    private val value = mapOf('p' to 100, 'n' to 320, 'b' to 330, 'r' to 500, 'q' to 900, 'k' to 20000)

    companion object {
        fun initialBoard(): Array<Array<Piece?>> {
            val b = Array(8) { arrayOfNulls<Piece>(8) }
            val order = charArrayOf('r', 'n', 'b', 'q', 'k', 'b', 'n', 'r')
            for (c in 0 until 8) {
                b[0][c] = Piece(order[c], false)
                b[1][c] = Piece('p', false)
                b[6][c] = Piece('p', true)
                b[7][c] = Piece(order[c], true)
            }
            return b
        }
    }

    fun reset() {
        board = initialBoard()
        whiteToMove = true
    }

    fun legalMoves(): List<Move> {
        val pseudo = mutableListOf<Move>()
        for (r in 0 until 8) for (c in 0 until 8) {
            val p = board[r][c] ?: continue
            if (p.white != whiteToMove) continue
            pseudo.addAll(pieceMoves(r, c, p))
        }
        return pseudo.filter { move ->
            val snapshot = copyBoard()
            makeMoveUnchecked(move)
            val safe = !isKingInCheck(snapshotWhiteToMove = whiteToMove, snapshot = snapshot)
            board = snapshot
            safe
        }
    }

    private fun copyBoard(): Array<Array<Piece?>> =
        Array(8) { r -> Array(8) { c -> board[r][c]?.copy() } }

    private fun pieceMoves(r: Int, c: Int, p: Piece): List<Move> {
        val moves = mutableListOf<Move>()
        fun add(r2: Int, c2: Int) {
            if (r2 in 0 until 8 && c2 in 0 until 8) {
                val target = board[r2][c2]
                if (target == null || target.white != p.white) moves += Move(r, c, r2, c2)
            }
        }
        when (p.type) {
            'p' -> {
                val direction = if (p.white) -1 else 1
                val start = if (p.white) 6 else 1
                val r1 = r + direction
                if (r1 in 0 until 8 && board[r1][c] == null) {
                    if (r1 == 0 || r1 == 7) {
                        listOf('q', 'r', 'b', 'n').forEach { moves += Move(r, c, r1, c, it) }
                    } else {
                        moves += Move(r, c, r1, c)
                        val r2 = r + 2 * direction
                        if (r == start && board[r2][c] == null) moves += Move(r, c, r2, c)
                    }
                }
                for (dc in listOf(-1, 1)) {
                    val c1 = c + dc
                    if (r1 in 0 until 8 && c1 in 0 until 8) {
                        val target = board[r1][c1]
                        if (target != null && target.white != p.white) {
                            if (r1 == 0 || r1 == 7) {
                                listOf('q', 'r', 'b', 'n').forEach { moves += Move(r, c, r1, c1, it) }
                            } else moves += Move(r, c, r1, c1)
                        }
                    }
                }
            }
            'n' -> for ((dr, dc) in listOf(
                -2 to -1, -2 to 1, -1 to -2, -1 to 2,
                1 to -2, 1 to 2, 2 to -1, 2 to 1
            )) add(r + dr, c + dc)
            'b', 'r', 'q' -> {
                val dirs = if (p.type == 'b') listOf(-1 to -1, -1 to 1, 1 to -1, 1 to 1)
                else if (p.type == 'r') listOf(-1 to 0, 1 to 0, 0 to -1, 0 to 1)
                else listOf(-1 to -1, -1 to 1, 1 to -1, 1 to 1, -1 to 0, 1 to 0, 0 to -1, 0 to 1)
                for ((dr, dc) in dirs) {
                    var rr = r + dr
                    var cc = c + dc
                    while (rr in 0 until 8 && cc in 0 until 8) {
                        val target = board[rr][cc]
                        if (target == null) moves += Move(r, c, rr, cc)
                        else {
                            if (target.white != p.white) moves += Move(r, c, rr, cc)
                            break
                        }
                        rr += dr
                        cc += dc
                    }
                }
            }
            'k' -> for (dr in -1..1) for (dc in -1..1) if (dr != 0 || dc != 0) add(r + dr, c + dc)
        }
        return moves
    }

    fun applyMove(move: Move) {
        makeMoveUnchecked(move)
        whiteToMove = !whiteToMove
    }

    private fun makeMoveUnchecked(move: Move) {
        val piece = board[move.fromRow][move.fromCol] ?: return
        board[move.toRow][move.toCol] = if (piece.type == 'p' && (move.toRow == 0 || move.toRow == 7)) {
            Piece(move.promotion, piece.white)
        } else piece
        board[move.fromRow][move.fromCol] = null
    }

    private fun isKingInCheck(snapshotWhiteToMove: Boolean, snapshot: Array<Array<Piece?>>): Boolean {
        board = snapshot
        val king = board.indices.asSequence()
            .flatMap { r -> board[r].indices.map { c -> r to c } }
            .firstOrNull { (r, c) -> board[r][c]?.type == 'k' && board[r][c]?.white == snapshotWhiteToMove }
            ?: return true
        val (kr, kc) = king
        val enemy = !snapshotWhiteToMove
        for (r in 0 until 8) for (c in 0 until 8) {
            val p = board[r][c] ?: continue
            if (p.white == enemy) {
                if (attacks(r, c, p, kr, kc)) return true
            }
        }
        return false
    }

    private fun attacks(r: Int, c: Int, p: Piece, kr: Int, kc: Int): Boolean {
        return when (p.type) {
            'p' -> ((kr - r) == (if (p.white) -1 else 1) && kotlin.math.abs(kc - c) == 1)
            'n' -> (kotlin.math.abs(kr - r) * kotlin.math.abs(kc - c) == 2)
            'k' -> kotlin.math.abs(kr - r) <= 1 && kotlin.math.abs(kc - c) <= 1
            'b', 'r', 'q' -> {
                val dr = kr - r
                val dc = kc - c
                val aligned = if (p.type == 'r') (dr == 0 || dc == 0)
                else if (p.type == 'b') kotlin.math.abs(dr) == kotlin.math.abs(dc)
                else (dr == 0 || dc == 0 || kotlin.math.abs(dr) == kotlin.math.abs(dc))
                if (!aligned) false else {
                    val sr = if (dr == 0) 0 else if (dr > 0) 1 else -1
                    val sc = if (dc == 0) 0 else if (dc > 0) 1 else -1
                    var rr = r + sr
                    var cc = c + sc
                    var clear = true
                    while (rr != kr || cc != kc) {
                        if (board[rr][cc] != null) clear = false
                        rr += sr
                        cc += sc
                    }
                    clear
                }
            }
            else -> false
        }
    }

    fun bestMove(depth: Int = 3): Move? {
        val moves = legalMoves()
        if (moves.isEmpty()) return null
        var best: Move? = null
        var bestScore = Int.MIN_VALUE
        val maximizing = whiteToMove
        for (move in moves) {
            val snapshot = copyBoard()
            val side = whiteToMove
            applyMove(move)
            val score = minimax(depth - 1, Int.MIN_VALUE, Int.MAX_VALUE)
            board = snapshot
            whiteToMove = side
            val ordered = if (maximizing) score else -score
            if (ordered > bestScore) {
                bestScore = ordered
                best = move
            }
        }
        return best
    }

    private fun minimax(depth: Int, alphaIn: Int, betaIn: Int): Int {
        if (depth <= 0) return evaluate()
        var alpha = alphaIn
        var beta = betaIn
        val moves = legalMoves()
        if (moves.isEmpty()) {
            return if (isKingInCheck(whiteToMove, copyBoard())) (if (whiteToMove) -1 else 1) * -100000 else 0
        }
        if (whiteToMove) {
            var max = Int.MIN_VALUE
            for (move in moves) {
                val snapshot = copyBoard()
                val side = whiteToMove
                applyMove(move)
                max = maxOf(max, minimax(depth - 1, alpha, beta))
                board = snapshot
                whiteToMove = side
                alpha = maxOf(alpha, max)
                if (beta <= alpha) break
            }
            return max
        } else {
            var min = Int.MAX_VALUE
            for (move in moves) {
                val snapshot = copyBoard()
                val side = whiteToMove
                applyMove(move)
                min = minOf(min, minimax(depth - 1, alpha, beta))
                board = snapshot
                whiteToMove = side
                beta = minOf(beta, min)
                if (beta <= alpha) break
            }
            return min
        }
    }

    private fun evaluate(): Int {
        var score = 0
        for (row in board) for (p in row) {
            if (p != null) score += value[p.type]!! * (if (p.white) 1 else -1)
        }
        return score
    }
}
