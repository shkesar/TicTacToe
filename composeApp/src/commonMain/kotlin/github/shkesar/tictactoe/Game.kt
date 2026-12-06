package github.shkesar.tictactoe

/**
 * What GameState, the AI and the UI need from any rules variant. Cell indices are
 * 0..8 for the single-board variants and 0..80 (`board * 9 + cell`) for Ultimate.
 */
sealed interface Game {
    val winner: Player?

    /** The winning three cells (Classic/Infinite) or small boards (Ultimate), or null. */
    val winningLine: List<Int>?

    /** Every move the player to move may make; empty once the game is over. */
    val legalMoves: List<Int>

    val isOver: Boolean
    val isDraw: Boolean get() = isOver && winner == null

    fun isLegal(index: Int): Boolean

    /** The game after [player] plays [index]; assumes the move is legal. */
    fun play(index: Int, player: Player): Game

    fun encode(): String

    companion object {
        fun new(variant: Variant): Game =
            if (variant == Variant.ULTIMATE) UltimatePosition() else Position(variant)

        fun decode(variant: Variant, s: String): Game =
            if (variant == Variant.ULTIMATE) UltimatePosition.decode(s) else Position.decode(variant, s)
    }
}
