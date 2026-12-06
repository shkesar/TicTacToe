package github.shkesar.tictactoe

enum class Variant(val label: String, val maxMarks: Int?) {
    /** The usual rules. */
    CLASSIC("Classic", null),

    /** Each player keeps at most 3 marks; placing a 4th removes their oldest. */
    INFINITE("Infinite", 3),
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
) {
    /** The cell that [player]'s next move will clear, or null if it clears nothing. */
    fun nextToVanish(player: Player): Int? {
        val limit = variant.maxMarks ?: return null
        val mine = order.filter { board[it] == player }
        return if (mine.size >= limit) mine.first() else null
    }

    /** Returns the position after [player] marks the empty cell [index]. */
    fun play(index: Int, player: Player): Position {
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
    }
}
