package github.shkesar.tictactoe

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.setValue

enum class Mode(val label: String) {
    VS_AI("vs AI"), TWO_PLAYER("2 Players")
}

/**
 * All game state, observable by Compose. The AI's move is triggered from the UI
 * (see App.kt) whenever [isAiTurn] becomes true, after a short "thinking" delay.
 */
class GameState(
    mode: Mode = Mode.VS_AI,
    difficulty: Difficulty = Difficulty.MEDIUM,
    variant: Variant = Variant.CLASSIC,
    position: Position = Position(variant),
    current: Player = Player.X,
    scoreX: Int = 0,
    scoreO: Int = 0,
    draws: Int = 0,
    round: Int = 0,
) {
    var mode by mutableStateOf(mode)
        private set
    var difficulty by mutableStateOf(difficulty)
        private set
    var variant by mutableStateOf(variant)
        private set

    /** The board plus the order marks were placed in (Infinite mode needs it). */
    var position by mutableStateOf(position)
        private set
    val board: Board get() = position.board
    var current by mutableStateOf(current)
        private set
    var scoreX by mutableIntStateOf(scoreX)
        private set
    var scoreO by mutableIntStateOf(scoreO)
        private set
    var draws by mutableIntStateOf(draws)
        private set

    /** Increments on every new round; used to restart per-round effects. */
    var round by mutableIntStateOf(round)
        private set

    val winner: Player? get() = board.winner()
    val winningLine: List<Int>? get() = winner?.let { board.winningLine(it) }
    val isDraw: Boolean get() = winner == null && board.isFull
    val isOver: Boolean get() = winner != null || board.isFull
    val isAiTurn: Boolean get() = mode == Mode.VS_AI && current == AI_PLAYER && !isOver

    /** Infinite mode: the mark that disappears when the player to move places theirs. */
    val vanishingCell: Int? get() = if (isOver) null else position.nextToVanish(current)

    fun canPlay(index: Int): Boolean = !isOver && !isAiTurn && board[index] == null

    /** Places the current player's mark. Returns true if this move ended the round. */
    fun play(index: Int): Boolean {
        if (isOver || board[index] != null) return false
        position = position.play(index, current)
        when (board.winner()) {
            Player.X -> scoreX++
            Player.O -> scoreO++
            null -> if (board.isFull) draws++ else current = current.other
        }
        return isOver
    }

    fun newRound() {
        position = Position(variant)
        current = Player.X
        round++
    }

    fun resetScores() {
        scoreX = 0
        scoreO = 0
        draws = 0
        newRound()
    }

    fun selectMode(m: Mode) {
        if (m == mode) return
        mode = m
        resetScores()
    }

    /** Switching rules resets the scores, since Infinite games have no draws. */
    fun selectVariant(v: Variant) {
        if (v == variant) return
        variant = v
        resetScores()
    }

    fun selectDifficulty(d: Difficulty) {
        if (d == difficulty) return
        difficulty = d
        newRound()
    }

    companion object {
        val HUMAN_PLAYER = Player.X
        val AI_PLAYER = Player.O

        val Saver: Saver<GameState, Any> = listSaver(
            save = {
                listOf(
                    it.mode.ordinal, it.difficulty.ordinal, it.board.encode(), it.current.ordinal,
                    it.scoreX, it.scoreO, it.draws, it.round,
                    it.variant.ordinal, it.position.encodeOrder(),
                )
            },
            restore = {
                val variant = Variant.entries[it[8] as Int]
                GameState(
                    mode = Mode.entries[it[0] as Int],
                    difficulty = Difficulty.entries[it[1] as Int],
                    variant = variant,
                    position = Position(
                        variant = variant,
                        board = Board.decode(it[2] as String),
                        order = Position.decodeOrder(it[9] as String),
                    ),
                    current = Player.entries[it[3] as Int],
                    scoreX = it[4] as Int,
                    scoreO = it[5] as Int,
                    draws = it[6] as Int,
                    round = it[7] as Int,
                )
            },
        )
    }
}
