package github.shkesar.tictactoe

/**
 * Ultimate Tic-Tac-Toe: nine small boards in a 3x3 grid, 81 cells indexed
 * `board * 9 + cell` (both row by row). Playing cell c sends the opponent to small
 * board c; if that board is already won or full, they may play on any open board.
 * Three in a row on a small board wins it; three won boards in a row wins the game.
 * A drawn (full, unwon) small board counts for nobody.
 */
data class UltimatePosition(
    val cells: List<Player?> = List(81) { null },
    /** Winner of each small board, or null. */
    val owners: List<Player?> = List(9) { null },
    /** The small board the next move must be in, or null for any open board. */
    val active: Int? = null,
    /** The last cell played, for highlighting. */
    val last: Int? = null,
) : Game {

    /** True if small board [b] can still be played in. */
    fun isOpen(b: Int): Boolean = owners[b] == null && (0..8).any { cells[b * 9 + it] == null }

    override val winner: Player?
        get() = Player.entries.firstOrNull { p -> Board.LINES.any { line -> line.all { owners[it] == p } } }

    override val winningLine: List<Int>?
        get() = winner?.let { p -> Board.LINES.first { line -> line.all { owners[it] == p } } }

    override val legalMoves: List<Int>
        get() {
            if (winner != null) return emptyList()
            val boards = active?.let { listOf(it) } ?: (0..8).filter(::isOpen)
            return boards.flatMap { b -> (0..8).map { b * 9 + it }.filter { cells[it] == null } }
        }

    override val isOver: Boolean get() = winner != null || legalMoves.isEmpty()

    override fun isLegal(index: Int): Boolean = index in legalMoves

    override fun play(index: Int, player: Player): UltimatePosition {
        val b = index / 9
        val newCells = cells.toMutableList().also { it[index] = player }
        val won = Board.LINES.any { line -> line.all { newCells[b * 9 + it] == player } }
        val newOwners = if (won && owners[b] == null) owners.toMutableList().also { it[b] = player } else owners
        val next = copy(cells = newCells, owners = newOwners, active = null, last = index)
        val target = index % 9
        return if (next.isOpen(target)) next.copy(active = target) else next
    }

    /** 81 cells as X/O/-, then the active board and last move (-1 for none). */
    override fun encode(): String =
        cells.joinToString("") { it?.name ?: "-" } + "|${active ?: -1}|${last ?: -1}"

    companion object {
        fun decode(s: String): UltimatePosition {
            val parts = s.split("|")
            val cells = Board.decode(parts[0]).cells
            val owners = (0..8).map { b ->
                Player.entries.firstOrNull { p -> Board.LINES.any { line -> line.all { cells[b * 9 + it] == p } } }
            }
            return UltimatePosition(
                cells = cells,
                owners = owners,
                active = parts.getOrNull(1)?.toIntOrNull()?.takeIf { it >= 0 },
                last = parts.getOrNull(2)?.toIntOrNull()?.takeIf { it >= 0 },
            )
        }
    }
}
