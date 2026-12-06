package github.shkesar.tictactoe

import kotlin.random.Random
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TimeSource

/** Medium and Hard play for Ultimate, which is far too big to solve like Classic. */
internal object UltimateAI {

    /**
     * Looks one move ahead: wins the game or a small board if it can, blocks the
     * opponent's small-board wins, and avoids sending them somewhere they can win a
     * board (or the game), or giving them a free choice of board.
     */
    fun medium(p: UltimatePosition, me: Player): Int {
        val scored = p.legalMoves.map { it to mediumScore(p, it, me) }
        val best = scored.maxOf { it.second }
        return scored.filter { it.second == best }.random().first
    }

    private fun mediumScore(p: UltimatePosition, move: Int, me: Player): Int {
        val next = p.play(move, me)
        if (next.winner == me) return 100_000
        val b = move / 9
        var score = 0
        if (next.owners[b] == me && p.owners[b] == null) score += 100
        if (p.play(move, me.other).owners[b] == me.other) score += 60  // blocks their board win
        val replies = next.legalMoves
        when {
            replies.any { next.play(it, me.other).winner == me.other } -> score -= 50_000
            replies.any { r -> next.play(r, me.other).owners[r / 9] == me.other && next.owners[r / 9] == null } -> score -= 50
        }
        if (next.active == null && !next.isOver) score -= 20
        if (move % 9 == 4) score += 3
        if (b == 4) score += 2
        return score
    }

    /**
     * Negamax with alpha-beta pruning and iterative deepening: searches one move
     * deeper at a time until [budget] runs out, then plays the best move from the
     * deepest search it finished. Positions beyond the horizon are scored by [evaluate].
     */
    fun hard(p: UltimatePosition, me: Player, budget: Duration = 600.milliseconds): Int {
        val moves = p.legalMoves.shuffled(Random)
        moves.firstOrNull { p.play(it, me).winner == me }?.let { return it }
        return Search(TimeSource.Monotonic.markNow() + budget).root(p, me, moves)
    }

    private const val WIN = 1_000_000
    private const val INF = Int.MAX_VALUE
    private val BOARD_WEIGHT = intArrayOf(2, 1, 2, 1, 3, 1, 2, 1, 2)  // centre > corners > edges

    private object TimeUp : RuntimeException()

    private class Search(val deadline: TimeSource.Monotonic.ValueTimeMark) {
        fun root(p: UltimatePosition, me: Player, initial: List<Int>): Int {
            var order = initial
            var best = order.first()
            for (depth in 1..30) {
                val scores = HashMap<Int, Int>()
                var alpha = -INF
                try {
                    for (m in order) {
                        val s = -negamax(p.play(m, me), me.other, depth - 1, -INF, -alpha, 1)
                        scores[m] = s
                        if (s > alpha) alpha = s
                    }
                } catch (_: TimeUp) {
                    break
                }
                // Best first next time; that's what makes deepening pay off.
                order = order.sortedByDescending { scores[it] }
                best = order.first()
                if (alpha >= WIN - 100 || alpha <= -(WIN - 100)) break  // result is certain
            }
            return best
        }

        private fun negamax(p: UltimatePosition, toMove: Player, depth: Int, alpha: Int, beta: Int, ply: Int): Int {
            p.winner?.let { return if (it == toMove) WIN - ply else -(WIN - ply) }
            val moves = p.legalMoves
            if (moves.isEmpty()) return 0
            if (depth <= 0) return evaluate(p, toMove)
            if (deadline.hasPassedNow()) throw TimeUp

            var a = alpha
            var best = -INF
            for (m in moves) {
                val s = -negamax(p.play(m, toMove), toMove.other, depth - 1, -beta, -a, ply + 1)
                if (s > best) best = s
                if (best > a) a = best
                if (a >= beta) break
            }
            return best
        }
    }

    /** Heuristic score for [side]: their prospects minus the opponent's. */
    fun evaluate(p: UltimatePosition, side: Player): Int = prospects(p, side) - prospects(p, side.other)

    private fun prospects(p: UltimatePosition, pl: Player): Int {
        val opp = pl.other
        var s = 0
        // Big board: lines of small boards still winnable for pl.
        for (line in Board.LINES) {
            var mine = 0
            var blocked = false
            for (b in line) {
                when {
                    p.owners[b] == pl -> mine++
                    p.owners[b] == opp || !p.isOpen(b) -> blocked = true
                }
            }
            if (!blocked) s += when (mine) { 1 -> 30; 2 -> 120; else -> 0 }
        }
        // Small boards: boards won, and two-in-a-rows on the open ones.
        for (b in 0 until 9) {
            val w = BOARD_WEIGHT[b]
            if (p.owners[b] == pl) {
                s += 60 * w
                continue
            }
            if (!p.isOpen(b)) continue
            for (line in Board.LINES) {
                var mine = 0
                var theirs = 0
                for (c in line) {
                    when (p.cells[b * 9 + c]) {
                        pl -> mine++
                        null -> {}
                        else -> theirs++
                    }
                }
                if (theirs == 0) s += when (mine) { 1 -> w; 2 -> 6 * w; else -> 0 }
            }
        }
        return s
    }
}
