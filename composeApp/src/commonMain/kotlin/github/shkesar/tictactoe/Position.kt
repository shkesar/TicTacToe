package github.shkesar.tictactoe

enum class Variant(val label: String, val maxMarks: Int?) {
    /** The usual rules. */
    CLASSIC("Classic", null),

    /** Each player keeps at most 3 marks; placing a 4th removes their oldest. */
    INFINITE("Infinite", 3),

    /** Nine small boards; where you play picks the board your opponent plays in next. */
    ULTIMATE("Ultimate", null),
}

/**
 * A board plus the order its marks were placed in (oldest first).
 *
 * Infinite mode needs that order: once a player has [Variant.maxMarks] marks, their
 * next move removes their oldest one. The board then never fills up, so Infinite
 * games can't end in a draw.
 */
data class Position(
    val variant: Variant = Variant.CLASSIC,
    val board: Board = Board(),
    val order: List<Int> = emptyList(),
) : Game {
    override val winner: Player? get() = board.winner()
    override val winningLine: List<Int>? get() = winner?.let { board.winningLine(it) }
    override val isOver: Boolean get() = winner != null || board.isFull
    override val legalMoves: List<Int> get() = if (isOver) emptyList() else board.emptyCells
    override fun isLegal(index: Int): Boolean = index in 0..8 && !isOver && board[index] == null
    override fun encode(): String = "${board.encode()}|${encodeOrder()}"

    /** The cell that [player]'s next move will clear, or null if it clears nothing. */
    fun nextToVanish(player: Player): Int? {
        val limit = variant.maxMarks ?: return null
        val mine = order.filter { board[it] == player }
        return if (mine.size >= limit) mine.first() else null
    }

    /** Returns the position after [player] marks the empty cell [index]. */
    override fun play(index: Int, player: Player): Position {
        val gone = nextToVanish(player)
        val cleared = if (gone == null) board else board.clear(gone)
        return copy(
            board = cleared.place(index, player),
            order = order.filter { it != gone } + index,
        )
    }

    fun encodeOrder(): String = order.joinToString("")

    companion object {
        fun decodeOrder(s: String): List<Int> = s.map { it.digitToInt() }

        fun decode(variant: Variant, s: String): Position =
            Position(variant, Board.decode(s.substringBefore("|")), decodeOrder(s.substringAfter("|", "")))
    }
}
