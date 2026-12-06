package github.shkesar.tictactoe

import kotlin.random.Random

enum class Difficulty(val label: String) {
    EASY("Easy"), MEDIUM("Medium"), HARD("Hard")
}

/** A computer opponent. Returns the legal cell index to play (see [Game]). */
fun interface AI {
    fun nextMove(game: Game, me: Player): Int

    companion object {
        fun forDifficulty(d: Difficulty): AI = when (d) {
            Difficulty.EASY -> EasyAI
            Difficulty.MEDIUM -> MediumAI
            Difficulty.HARD -> HardAI
        }
    }
}

/** Plays a random legal move. */
object EasyAI : AI {
    override fun nextMove(game: Game, me: Player): Int = game.legalMoves.random()
}

/** Wins if it can, blocks if it must, prefers the centre, otherwise random. */
object MediumAI : AI {
    override fun nextMove(game: Game, me: Player): Int = when (game) {
        is Position -> nextMove(game, me)
        is UltimatePosition -> UltimateAI.medium(game, me)
    }

    private fun nextMove(position: Position, me: Player): Int {
        val empty = position.board.emptyCells
        winningCell(position, me)?.let { return it }
        // Moves after which the opponent can't win at once. Looking at the board *after*
        // our move also catches Infinite mode's trap: our vanishing mark may free a cell.
        val safe = empty.filter { winningCell(position.play(it, me), me.other) == null }
        val choices = safe.ifEmpty { listOfNotNull(winningCell(position, me.other)).ifEmpty { empty } }
        return 4.takeIf { it in choices } ?: choices.random()
    }

    /** The empty cell where [player] would win right away, or null. */
    private fun winningCell(position: Position, player: Player): Int? =
        position.board.emptyCells.firstOrNull { position.play(it, player).board.winningLine(player) != null }
}

/**
 * The strongest player. Classic: minimax, so it never loses. Infinite: the game is
 * solved exactly (see [InfiniteSolver]); the first player can force a win there, so
 * Hard wins as fast as it can, draws if it can't win, and otherwise loses as slowly
 * as it can. Ultimate: a time-limited search (see [UltimateAI.hard]), strong but
 * beatable. Picks randomly among equally good moves for variety.
 */
object HardAI : AI {
    override fun nextMove(game: Game, me: Player): Int = when (game) {
        is Position -> nextMove(game, me)
        is UltimatePosition -> UltimateAI.hard(game, me)
    }

    private fun nextMove(position: Position, me: Player): Int {
        if (position.variant == Variant.INFINITE) {
            return InfiniteSolver.bestMoves(position, me)?.random(Random) ?: MediumAI.nextMove(position, me)
        }
        val board = position.board
        val scored = board.emptyCells.map { i -> i to minimax(board.place(i, me), me.other, me, 1) }
        val best = scored.maxOf { it.second }
        return scored.filter { it.second == best }.random(Random).first
    }

    private fun minimax(b: Board, toMove: Player, me: Player, depth: Int): Int {
        if (b.winningLine(me) != null) return 10 - depth
        if (b.winningLine(me.other) != null) return depth - 10
        if (b.isFull) return 0

        val scores = b.emptyCells.map { minimax(b.place(it, toMove), toMove.other, me, depth + 1) }
        return if (toMove == me) scores.max() else scores.min()
    }
}
