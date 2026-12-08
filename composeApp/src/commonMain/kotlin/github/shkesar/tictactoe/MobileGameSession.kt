package github.shkesar.tictactoe

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

interface MobileGameObserver {
    fun onSnapshot(snapshot: MobileGameSnapshot)
}

data class MobileStatsRow(
    val variant: String,
    val category: String,
    val difficulty: String,
    val wins: Int,
    val losses: Int,
    val draws: Int,
    val streak: Int,
    val bestStreak: Int,
    val winPercent: Int,
)

data class MobileGameSnapshot(
    val mode: String,
    val variant: String,
    val difficulty: String,
    val currentPlayer: String,
    val cells: List<String?>,
    val legalMoves: List<Int>,
    val boardOwners: List<String?>,
    val activeBoard: Int,
    val lastCell: Int,
    val winningLine: List<Int>,
    val vanishingCell: Int,
    val scoreX: Int,
    val scoreO: Int,
    val draws: Int,
    val isOver: Boolean,
    val isAiTurn: Boolean,
    val status: String,
    val soundEnabled: Boolean,
    val hapticsEnabled: Boolean,
    val hapticsAvailable: Boolean,
    val statsRows: List<MobileStatsRow>,
    val roomCode: String,
    val onlinePlayer: String,
    val joiningCode: String,
    val onlineBusy: Boolean,
    val onlineError: String,
    val roomGuestConnected: Boolean,
    val onlineReady: Boolean,
    val firebaseConfigured: Boolean,
    val hapticSequence: Int,
    val hapticKind: String,
) {
    val statsRowCount: Int get() = statsRows.size

    fun cellAt(index: Int): String? = cells.getOrNull(index)

    fun boardOwnerAt(index: Int): String? = boardOwners.getOrNull(index)

    fun isLegalMove(index: Int): Boolean = index in legalMoves

    fun isWinningIndex(index: Int): Boolean = index in winningLine

    fun statsRowAt(index: Int): MobileStatsRow? = statsRows.getOrNull(index)
}

/** Shared app behavior exposed to native Android and SwiftUI screens. */
class MobileGameSession(val gameState: GameState) {
    constructor() : this(GameState())

    private val store = createKeyValueStore()
    private val prefs = Prefs(store)
    private val firebaseRooms = FirebaseRooms(createHttpClient(), store)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val observers = mutableMapOf<Long, MobileGameObserver>()
    private var nextObserverId = 0L
    private var roomObserver: Job? = null
    private var aiJob: Job? = null
    private var roomCode = ""
    private var joiningCode = ""
    private var onlinePlayer: Player? = null
    private var onlineRoom: FirebaseRoom? = null
    private var onlineError = ""
    private var onlineBusy = false
    private var sound: SoundPlayer? = null
    private var hapticSequence = 0
    private var hapticKind = ""

    init {
        scope.launch(Dispatchers.Default) {
            val player = createSoundPlayer(Synth.all())
            withContext(Dispatchers.Main) {
                sound = player
            }
        }
        warmInfiniteSolver()
        scheduleAi()
    }

    val snapshot: MobileGameSnapshot
        get() {
            val state = gameState
            val ultimate = state.game as? UltimatePosition
            val cells = ultimate?.cells ?: state.board.cells
            val owners = ultimate?.owners?.map { it?.name } ?: emptyList()
            val room = onlineRoom
            val winner = state.winner
            val status = when {
                state.mode == Mode.ONLINE && room?.guestUid == null -> "Waiting for a friend…"
                winner == Player.X -> if (state.mode == Mode.VS_AI || onlinePlayer == Player.X) "You win!" else "Player X wins!"
                winner == Player.O -> when {
                    state.mode == Mode.VS_AI -> "AI wins, try again!"
                    state.mode == Mode.ONLINE && onlinePlayer == Player.O -> "You win!"
                    state.mode == Mode.ONLINE -> "Friend wins!"
                    else -> "Player O wins!"
                }
                state.isDraw -> "It's a draw!"
                state.isAiTurn -> "AI is thinking…"
                state.mode == Mode.VS_AI -> "Your turn${ultimateHint(ultimate)}"
                state.mode == Mode.ONLINE && state.current == onlinePlayer -> "Your turn${ultimateHint(ultimate)}"
                state.mode == Mode.ONLINE -> "Friend's turn${ultimateHint(ultimate)}"
                else -> "Player ${state.current}'s turn${ultimateHint(ultimate)}"
            }
            return MobileGameSnapshot(
                mode = state.mode.name,
                variant = state.variant.name,
                difficulty = state.difficulty.name,
                currentPlayer = state.current.name,
                cells = cells.map { it?.name },
                legalMoves = state.game.legalMoves,
                boardOwners = owners,
                activeBoard = ultimate?.active ?: -1,
                lastCell = ultimate?.last ?: -1,
                winningLine = state.winningLine ?: emptyList(),
                vanishingCell = state.vanishingCell ?: -1,
                scoreX = state.scoreX,
                scoreO = state.scoreO,
                draws = state.draws,
                isOver = state.isOver,
                isAiTurn = state.isAiTurn,
                status = status,
                soundEnabled = prefs.sound,
                hapticsEnabled = prefs.haptics,
                hapticsAvailable = hasHaptics,
                statsRows = statsRows(prefs.stats),
                roomCode = roomCode,
                onlinePlayer = onlinePlayer?.name.orEmpty(),
                joiningCode = joiningCode,
                onlineBusy = onlineBusy,
                onlineError = onlineError,
                roomGuestConnected = room?.guestUid != null,
                onlineReady = state.onlineReady,
                firebaseConfigured = FirebaseConfig.isConfigured,
                hapticSequence = hapticSequence,
                hapticKind = hapticKind,
            )
        }

    fun addObserver(observer: MobileGameObserver): Long {
        val id = nextObserverId++
        observers[id] = observer
        observer.onSnapshot(snapshot)
        return id
    }

    fun removeObserver(id: Long) {
        observers.remove(id)
    }

    fun selectMode(name: String) {
        val mode = Mode.entries.firstOrNull { it.name == name }
            ?: throw IllegalArgumentException("Unknown game mode: $name")
        if (gameState.mode == Mode.ONLINE && mode != Mode.ONLINE) leaveRoom()
        gameState.selectMode(mode)
        publish()
        scheduleAi()
    }

    fun selectVariant(name: String) {
        val variant = Variant.entries.firstOrNull { it.name == name }
            ?: throw IllegalArgumentException("Unknown game variant: $name")
        gameState.selectVariant(variant)
        publish()
        warmInfiniteSolver()
    }

    fun selectDifficulty(name: String) {
        val difficulty = Difficulty.entries.firstOrNull { it.name == name }
            ?: throw IllegalArgumentException("Unknown AI difficulty: $name")
        gameState.selectDifficulty(difficulty)
        publish()
        scheduleAi()
    }

    fun play(index: Int) {
        if (!gameState.canPlay(index)) return
        playMove(index, aiMove = false)
    }

    fun newRound() {
        gameState.newRound()
        publishRoomState()
        publish()
        scheduleAi()
    }

    fun resetScores() {
        gameState.resetScores()
        publish()
    }

    fun setJoiningCode(value: String) {
        joiningCode = value.filter(Char::isLetterOrDigit).take(8).uppercase()
        publish()
    }

    fun createRoom() {
        if (onlineBusy) return
        onlineBusy = true
        onlineError = ""
        publish()
        scope.launch {
            try {
                val (code, room) = firebaseRooms.createRoom(gameState.variant)
                roomCode = code
                onlinePlayer = Player.X
                onlineRoom = room
                gameState.setOnlinePlayer(Player.X, ready = false)
                observeRoom(code)
            } catch (error: FirebaseRoomException) {
                onlineError = error.message ?: "Could not create a room."
            } finally {
                onlineBusy = false
                publish()
            }
        }
    }

    fun joinRoom() {
        if (onlineBusy) return
        onlineBusy = true
        onlineError = ""
        publish()
        scope.launch {
            try {
                val (code, room) = firebaseRooms.joinRoom(joiningCode)
                gameState.selectVariant(Variant.valueOf(room.variant))
                gameState.applyOnlineRoom(room)
                roomCode = code
                onlinePlayer = Player.O
                onlineRoom = room
                gameState.setOnlinePlayer(Player.O, ready = true)
                observeRoom(code)
            } catch (error: FirebaseRoomException) {
                onlineError = error.message ?: "Could not join that room."
            } finally {
                onlineBusy = false
                publish()
            }
        }
    }

    fun leaveRoom() {
        val code = roomCode
        val player = onlinePlayer
        roomObserver?.cancel()
        roomObserver = null
        roomCode = ""
        onlinePlayer = null
        onlineRoom = null
        onlineError = ""
        gameState.setOnlinePlayer(null)
        publish()
        if (code.isNotBlank() && player != null) {
            scope.launch {
                try {
                    firebaseRooms.leaveRoom(code, player)
                } catch (error: FirebaseRoomException) {
                    onlineError = error.message ?: "Could not leave the room cleanly."
                    publish()
                }
            }
        }
    }

    fun toggleSound() {
        prefs.toggleSound()
        publish()
    }

    fun toggleHaptics() {
        prefs.toggleHaptics()
        publish()
    }

    fun resetStats() {
        prefs.resetStats()
        publish()
    }

    fun close() {
        aiJob?.cancel()
        roomObserver?.cancel()
        scope.cancel()
        firebaseRooms.close()
        observers.clear()
    }

    private fun playMove(index: Int, aiMove: Boolean) {
        val mover = gameState.current
        val vanishes = gameState.vanishingCell != null
        val ended = if (aiMove) gameState.playAiMove(index) else gameState.play(index)
        if (!ended && gameState.game.isOver) return
        playSound(if (mover == Player.X) Sfx.PLACE_X else Sfx.PLACE_O)
        if (vanishes) playSound(Sfx.VANISH)
        if (prefs.haptics) fireHaptic(if (ended && gameState.winner != null) "win" else "move")
        if (ended) {
            val winner = gameState.winner
            if (gameState.mode != Mode.ONLINE) {
                prefs.recordRound(gameState.mode, gameState.variant, gameState.difficulty, winner)
            }
            scope.launch {
                delay(180)
                playSound(
                    when {
                        winner == null -> Sfx.DRAW
                        gameState.mode == Mode.VS_AI && winner == GameState.AI_PLAYER -> Sfx.LOSE
                        else -> Sfx.WIN
                    }
                )
            }
        }
        if (gameState.mode == Mode.ONLINE) publishRoomState()
        publish()
        scheduleAi()
    }

    private fun scheduleAi() {
        aiJob?.cancel()
        if (!gameState.isAiTurn) return
        val game = gameState.game
        val round = gameState.round
        val difficulty = gameState.difficulty
        aiJob = scope.launch {
            val nextMove = async(Dispatchers.Default) {
                AI.forDifficulty(difficulty).nextMove(game, GameState.AI_PLAYER)
            }
            delay(450)
            if (gameState.isAiTurn && gameState.game == game && gameState.round == round) {
                playMove(nextMove.await(), aiMove = true)
            }
        }
        publish()
    }

    private fun warmInfiniteSolver() {
        if (gameState.variant == Variant.INFINITE) {
            scope.launch(Dispatchers.Default) { InfiniteSolver.warmUp() }
        }
    }

    private fun observeRoom(code: String) {
        roomObserver?.cancel()
        roomObserver = scope.launch {
            try {
                firebaseRooms.observeRoom(code).collect { room ->
                    onlineRoom = room
                    gameState.applyOnlineRoom(room)
                    publish()
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: FirebaseRoomException) {
                onlineError = error.message ?: "Could not stay connected to the room."
                publish()
            }
        }
    }

    private fun publishRoomState() {
        val code = roomCode
        val player = onlinePlayer
        val room = onlineRoom
        if (code.isBlank() || player == null || room == null) return
        val updated = FirebaseRoom.from(gameState, room.hostUid, room.guestUid)
        scope.launch {
            try {
                firebaseRooms.updateRoom(code, player, updated)
                onlineRoom = updated
                publish()
            } catch (error: FirebaseRoomException) {
                onlineError = error.message ?: "Could not synchronize the move."
                gameState.applyOnlineRoom(room)
                publish()
            }
        }
    }

    private fun playSound(sfx: Sfx) {
        if (prefs.sound) sound?.play(sfx)
    }

    private fun fireHaptic(kind: String) {
        hapticKind = kind
        hapticSequence++
    }

    private fun publish() {
        val currentSnapshot = snapshot
        observers.values.toList().forEach { it.onSnapshot(currentSnapshot) }
    }

    private fun ultimateHint(game: UltimatePosition?): String =
        if (game?.active == null && game != null) " · any board" else ""

    private fun statsRows(stats: Stats): List<MobileStatsRow> =
        buildList {
            for (variant in Variant.entries) {
                for (difficulty in Difficulty.entries) {
                    val record = stats.vsAi(variant, difficulty)
                    add(
                        MobileStatsRow(
                            variant = variant.name,
                            category = "VS_AI",
                            difficulty = difficulty.name,
                            wins = record.wins,
                            losses = record.losses,
                            draws = record.draws,
                            streak = record.streak,
                            bestStreak = record.bestStreak,
                            winPercent = record.winPercent ?: -1,
                        )
                    )
                }
                val record = stats.twoPlayer(variant)
                add(
                    MobileStatsRow(
                        variant = variant.name,
                        category = "TWO_PLAYER",
                        difficulty = "",
                        wins = record.wins,
                        losses = record.losses,
                        draws = record.draws,
                        streak = record.streak,
                        bestStreak = record.bestStreak,
                        winPercent = record.winPercent ?: -1,
                    )
                )
            }
        }
}
