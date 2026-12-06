package github.shkesar.tictactoe

/**
 * Exact solution of Infinite mode. The game has only about 128k reachable positions
 * (each player has at most 3 marks), so it is solved once, by working backwards from
 * every finished game, and kept in memory. Takes well under a second; call [warmUp]
 * off the main thread to do it ahead of time.
 */
internal object InfiniteSolver {
    private class Solution(val index: Map<Int, Int>, val outcome: IntArray)

    private val solution: Solution by lazy { solve() }

    fun warmUp() {
        solution
    }

    /**
     * The best moves for [me] (to move) in [position], or null if the position is not
     * a normal Infinite game. Best means: fastest win, else a draw, else slowest loss.
     */
    fun bestMoves(position: Position, me: Player): List<Int>? {
        val s = solution
        val scored = position.board.emptyCells.map { cell ->
            val i = s.index[key(position.play(cell, me), me.other)] ?: return null
            cell to scoreForPreviousMover(s.outcome[i])
        }
        val best = scored.maxOfOrNull { it.second } ?: return null
        return scored.filter { it.second == best }.map { it.first }
    }

    // Outcome codes, from the view of the player to move: 0 = draw,
    // +d = they win in d moves, -(d + 1) = they lose in d moves (-1: already lost).
    private fun scoreForPreviousMover(outcome: Int): Int = when {
        outcome > 0 -> -(1000 - outcome)  // opponent wins: the later the better
        outcome < 0 -> 1000 - (-outcome)  // opponent loses in d: we win in d + 1
        else -> 0
    }

    /** A number unique to each player's marks (oldest first) and the player to move. */
    private fun key(p: Position, toMove: Player): Int {
        fun side(player: Player): Int {
            val cells = p.order.filter { p.board[it] == player }
            var v = cells.size
            for (c in cells) v = v * 10 + c
            return v  // at most 3 cells, so < 4000
        }
        return (side(Player.X) * 4000 + side(Player.O)) * 2 + toMove.ordinal
    }

    private fun solve(): Solution {
        // 1. Find every reachable position, recording each one's successors.
        val index = HashMap<Int, Int>()
        val positions = ArrayList<Position>()
        val movers = ArrayList<Player>()
        val succStart = ArrayList<Int>()
        var succ = IntArray(1 shl 20)
        var succCount = 0
        val lost = ArrayList<Boolean>()  // the player to move has already lost

        fun add(p: Position, toMove: Player): Int {
            val k = key(p, toMove)
            return index.getOrPut(k) {
                positions += p
                movers += toMove
                positions.size - 1
            }
        }
        add(Position(Variant.INFINITE), Player.X)
        var n = 0
        while (n < positions.size) {
            val p = positions[n]
            val toMove = movers[n]
            succStart += succCount
            val over = p.board.winningLine(toMove.other) != null
            lost += over
            if (!over) {
                for (cell in p.board.emptyCells) {
                    val next = add(p.play(cell, toMove), toMove.other)
                    if (succCount == succ.size) succ = succ.copyOf(succ.size * 2)
                    succ[succCount++] = next
                }
            }
            n++
        }
        succStart += succCount
        val count = positions.size

        // 2. Work backwards in rounds: round r settles every position decided in r moves.
        val outcome = IntArray(count) { if (lost[it]) -1 else 0 }
        var round = 1
        while (true) {
            val settled = ArrayList<Pair<Int, Int>>()
            for (i in 0 until count) {
                if (outcome[i] != 0) continue
                val from = succStart[i]
                val to = succStart[i + 1]
                if (from == to) continue
                var canWin = false
                var allLose = true
                for (j in from until to) {
                    val o = outcome[succ[j]]
                    if (o < 0) canWin = true
                    if (o <= 0) allLose = false
                }
                when {
                    canWin -> settled += i to round
                    allLose -> settled += i to -(round + 1)
                }
            }
            if (settled.isEmpty()) break
            for ((i, o) in settled) outcome[i] = o
            round++
        }
        return Solution(index, outcome)
    }
}
