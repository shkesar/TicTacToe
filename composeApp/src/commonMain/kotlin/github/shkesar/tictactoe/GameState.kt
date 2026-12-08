package github.shkesar.tictactoe

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.setValue

enum class Mode(val label: String) {
    VS_AI("vs AI"), TWO_PLAYER("2 Players"), ONLINE("Online")
}

/**
 * All game state, observable by Compose. The AI's move is triggered from the UI
 * (see App.kt) whenever [isAiTurn] becomes true, after a short "thinking" delay.
 */
class GameState(
    mode: Mode = Mode.VS_AI,
    difficulty: Difficulty = Difficulty.MEDIUM,
    variant: Variant = Variant.CLASSIC,
    game: Game = Game.new(variant),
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
    var onlinePlayer by mutableStateOf<Player?>(null)
        private set
    var onlineReady by mutableStateOf(false)
        private set

    /** The game in progress, under the current [variant]'s rules. */
    var game by mutableStateOf(game)
        private set

    /** The single-board game (Classic/Infinite), or null in Ultimate. */
    val position: Position? get() = game as? Position

    /** The single 3x3 board; empty in Ultimate. */
    val board: Board get() = position?.board ?: Board()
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

    val winner: Player? get() = game.winner
    val winningLine: List<Int>? get() = game.winningLine
    val isDraw: Boolean get() = game.isDraw
    val isOver: Boolean get() = game.isOver
    val isAiTurn: Boolean get() = mode == Mode.VS_AI && current == AI_PLAYER && !isOver

    /** Infinite mode: the mark that disappears when the player to move places theirs. */
    val vanishingCell: Int? get() = if (isOver) null else position?.nextToVanish(current)

    fun canPlay(index: Int): Boolean =
        !isAiTurn && (mode != Mode.ONLINE || (onlineReady && onlinePlayer == current)) && game.isLegal(index)

    /** Places the current player's mark. Returns true if this move ended the round. */
    fun play(index: Int): Boolean = play(index, aiMove = false)

    /** Places the AI's move after its background search completes. */
    fun playAiMove(index: Int): Boolean = play(index, aiMove = true)

    private fun play(index: Int, aiMove: Boolean): Boolean {
        if (aiMove) {
            if (!isAiTurn || !game.isLegal(index)) return false
        } else if (!canPlay(index)) {
            return false
        }
        game = game.play(index, current)
        when (game.winner) {
            Player.X -> scoreX++
            Player.O -> scoreO++
            null -> if (game.isOver) draws++ else current = current.other
        }
        return isOver
    }

    fun newRound() {
        game = Game.new(variant)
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
        onlinePlayer = null
        onlineReady = false
        resetScores()
    }

    fun setOnlinePlayer(player: Player?, ready: Boolean = false) {
        onlinePlayer = player
        onlineReady = ready
    }

    fun applyOnlineRoom(room: FirebaseRoom) {
        val roomVariant = Variant.valueOf(room.variant)
        variant = roomVariant
        game = Game.decode(roomVariant, room.game)
        current = Player.valueOf(room.current)
        scoreX = room.scoreX
        scoreO = room.scoreO
        draws = room.draws
        round = room.round
        onlineReady = room.guestUid != null
    }

    /** Switching rules resets the scores: they mean different things in each variant. */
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
                    it.mode.ordinal, it.difficulty.ordinal, it.game.encode(), it.current.ordinal,
                    it.scoreX, it.scoreO, it.draws, it.round,
                    it.variant.ordinal,
                )
            },
            restore = {
                val variant = Variant.entries[it[8] as Int]
                GameState(
                    mode = Mode.entries[it[0] as Int].let { savedMode ->
                        if (savedMode == Mode.ONLINE) Mode.TWO_PLAYER else savedMode
                    },
                    difficulty = Difficulty.entries[it[1] as Int],
                    variant = variant,
                    game = Game.decode(variant, it[2] as String),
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
