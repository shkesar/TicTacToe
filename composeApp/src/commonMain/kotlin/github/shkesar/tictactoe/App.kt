package github.shkesar.tictactoe

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun App() {
    val state = rememberSaveable(saver = GameState.Saver) { GameState() }
    val store = remember { createKeyValueStore() }
    val prefs = remember(store) { Prefs(store) }
    val firebaseRooms = remember(store) { FirebaseRooms(createHttpClient(), store) }
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    var showStats by rememberSaveable { mutableStateOf(false) }
    val uriHandler = LocalUriHandler.current
    var roomCode by remember { mutableStateOf("") }
    var joiningCode by rememberSaveable { mutableStateOf("") }
    var onlinePlayer by remember { mutableStateOf<Player?>(null) }
    var onlineRoom by remember { mutableStateOf<FirebaseRoom?>(null) }
    var onlineError by remember { mutableStateOf<String?>(null) }
    var onlineBusy by remember { mutableStateOf(false) }
    var roomObserver by remember { mutableStateOf<Job?>(null) }

    fun observeRoom(code: String) {
        roomObserver?.cancel()
        roomObserver = scope.launch {
            try {
                firebaseRooms.observeRoom(code).collect { room ->
                    onlineRoom = room
                    state.applyOnlineRoom(room)
                }
            } catch (error: FirebaseRoomException) {
                onlineError = error.message ?: "Could not stay connected to the room."
            }
        }
    }

    fun createRoom() {
        if (onlineBusy) return
        onlineBusy = true
        onlineError = null
        scope.launch {
            try {
                val (code, room) = firebaseRooms.createRoom(state.variant)
                roomCode = code
                onlinePlayer = Player.X
                onlineRoom = room
                state.setOnlinePlayer(Player.X, ready = false)
                observeRoom(code)
            } catch (error: FirebaseRoomException) {
                onlineError = error.message ?: "Could not create a room."
            } finally {
                onlineBusy = false
            }
        }
    }

    fun joinRoom() {
        if (onlineBusy) return
        onlineBusy = true
        onlineError = null
        scope.launch {
            try {
                val (code, room) = firebaseRooms.joinRoom(joiningCode)
                state.selectVariant(Variant.valueOf(room.variant))
                state.applyOnlineRoom(room)
                roomCode = code
                onlinePlayer = Player.O
                onlineRoom = room
                state.setOnlinePlayer(Player.O, ready = true)
                observeRoom(code)
            } catch (error: FirebaseRoomException) {
                onlineError = error.message ?: "Could not join that room."
            } finally {
                onlineBusy = false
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
        onlineError = null
        state.setOnlinePlayer(null)
        if (code.isNotBlank() && player != null) {
            scope.launch {
                try {
                    firebaseRooms.leaveRoom(code, player)
                } catch (error: FirebaseRoomException) {
                    onlineError = error.message ?: "Could not leave the room cleanly."
                }
            }
        }
    }

    fun publishRoomState() {
        val code = roomCode
        val player = onlinePlayer
        val room = onlineRoom
        if (code.isBlank() || player == null || room == null) return
        val updated = FirebaseRoom.from(state, room.hostUid, room.guestUid)
        scope.launch {
            try {
                firebaseRooms.updateRoom(code, player, updated)
                onlineRoom = updated
            } catch (error: FirebaseRoomException) {
                onlineError = error.message ?: "Could not synchronize the move."
                state.applyOnlineRoom(room)
            }
        }
    }

    DisposableEffect(firebaseRooms) {
        onDispose {
            roomObserver?.cancel()
            firebaseRooms.close()
        }
    }

    // Audio setup can be slow (opening the device), so load the sounds off the main thread.
    var sound by remember { mutableStateOf<SoundPlayer?>(null) }
    LaunchedEffect(Unit) {
        sound = withContext(Dispatchers.Default) { createSoundPlayer(Synth.all()) }
    }
    fun playSound(sfx: Sfx) {
        if (prefs.sound) sound?.play(sfx)
    }

    /** Every move, human or AI, goes through here: sounds, stats, then end-of-round feedback. */
    fun move(index: Int, aiMove: Boolean = false) {
        val mover = state.current
        val vanishes = state.vanishingCell != null
        val ended = if (aiMove) state.playAiMove(index) else state.play(index)
        playSound(if (mover == Player.X) Sfx.PLACE_X else Sfx.PLACE_O)
        if (vanishes) playSound(Sfx.VANISH)
        if (!ended) return

        val winner = state.winner
        if (state.mode != Mode.ONLINE) {
            prefs.recordRound(state.mode, state.variant, state.difficulty, winner)
        }
        if (winner != null && prefs.haptics) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        scope.launch {
            delay(180)
            playSound(
                when {
                    winner == null -> Sfx.DRAW
                    state.mode == Mode.VS_AI && winner == GameState.AI_PLAYER -> Sfx.LOSE
                    else -> Sfx.WIN
                }
            )
        }
    }

    // AI moves after a short "thinking" pause, worked out off the main thread. Any change
    // of board/round/mode restarts (and so cancels) a pending move — e.g. tapping New
    // Round while the AI thinks.
    LaunchedEffect(state.game, state.current, state.mode, state.difficulty, state.variant, state.round) {
        if (state.isAiTurn) coroutineScope {
            val game = state.game
            val ai = AI.forDifficulty(state.difficulty)
            val next = async(Dispatchers.Default) { ai.nextMove(game, GameState.AI_PLAYER) }
            delay(450)
            move(next.await(), aiMove = true)
        }
    }
    // Solve Infinite mode in the background as soon as it's picked, ready for Hard.
    LaunchedEffect(state.variant) {
        if (state.variant == Variant.INFINITE) withContext(Dispatchers.Default) { InfiniteSolver.warmUp() }
    }

    MaterialTheme(colorScheme = darkColorScheme()) {
        Box(Modifier.fillMaxSize().background(Neon.background), contentAlignment = Alignment.TopCenter) {
            AnimatedGameBackground(Modifier.fillMaxSize())
            Column(
                Modifier
                    .fillMaxSize()
                    .widthIn(max = 520.dp)
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Title()

                SegmentedControl(
                    options = availableModes.map { it.label },
                    selected = availableModes.indexOf(state.mode),
                    compact = true,
                    onSelect = {
                        val mode = availableModes[it]
                        if (state.mode == Mode.ONLINE && mode != Mode.ONLINE) leaveRoom()
                        state.selectMode(mode)
                    },
                )

                if (state.mode != Mode.ONLINE || roomCode.isBlank()) {
                    SegmentedControl(
                        options = Variant.entries.map { it.label },
                        selected = state.variant.ordinal,
                        onSelect = { state.selectVariant(Variant.entries[it]) },
                        compact = true,
                    )
                }

                if (state.mode == Mode.ONLINE) {
                    OnlineControls(
                        roomCode = roomCode,
                        room = onlineRoom,
                        player = onlinePlayer,
                        joiningCode = joiningCode,
                        busy = onlineBusy,
                        error = onlineError,
                        onJoiningCodeChange = { joiningCode = it },
                        onCreateRoom = ::createRoom,
                        onJoinRoom = ::joinRoom,
                        onLeaveRoom = ::leaveRoom,
                    )
                }

                AnimatedVisibility(state.mode == Mode.VS_AI) {
                    SegmentedControl(
                        options = Difficulty.entries.map { it.label },
                        selected = state.difficulty.ordinal,
                        onSelect = { state.selectDifficulty(Difficulty.entries[it]) },
                        compact = true,
                    )
                }

                ScoreRow(state)

                BoxWithConstraints(
                    Modifier.weight(1f).fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    val boardSize = min(maxWidth, maxHeight)
                    GameBoard(
                        state = state,
                        onTap = { i ->
                            if (state.canPlay(i)) {
                                if (prefs.haptics) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                move(i)
                                if (state.mode == Mode.ONLINE) publishRoomState()
                            }
                        },
                        modifier = Modifier.size(boardSize),
                    )
                }

                StatusText(state, onlineRoom)

                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (state.mode != Mode.ONLINE || (state.onlineReady && state.isOver)) {
                        PillButton(
                            "New Round",
                            onClick = {
                                state.newRound()
                                if (state.mode == Mode.ONLINE) publishRoomState()
                            },
                            primary = true,
                        )
                    }
                    if (state.mode != Mode.ONLINE) {
                        PillButton("Reset Score", onClick = state::resetScores)
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ToggleChip("Sound", prefs.sound, onClick = prefs::toggleSound)
                    if (hasHaptics) ToggleChip("Haptics", prefs.haptics, onClick = prefs::toggleHaptics)
                    ToggleChip("Stats", on = null, onClick = { showStats = true })
                    ToggleChip("Privacy", on = null, onClick = { uriHandler.openUri(PRIVACY_POLICY_URL) })
                }
            }

            AnimatedVisibility(showStats, enter = fadeIn(), exit = fadeOut()) {
                StatsPanel(
                    stats = prefs.stats,
                    initialVariant = state.variant,
                    onReset = prefs::resetStats,
                    onClose = { showStats = false },
                )
            }
        }
    }
}

@Composable
private fun Title() {
    Text(
        "TIC · TAC · TOE",
        style = TextStyle(
            brush = Neon.title,
            fontSize = 32.sp,
            fontWeight = FontWeight.Black,
            letterSpacing = 2.sp,
            shadow = Shadow(Neon.Cyan.copy(alpha = 0.55f), Offset.Zero, 28f),
        ),
    )
}

@Composable
private fun ScoreRow(state: GameState) {
    val vsAI = state.mode == Mode.VS_AI
    val online = state.mode == Mode.ONLINE
    val xLabel = when {
        vsAI -> "You (X)"
        online && state.onlinePlayer == Player.O -> "Friend (X)"
        online -> "You (X)"
        else -> "Player X"
    }
    val oLabel = when {
        vsAI -> "AI (O)"
        online && state.onlinePlayer == Player.X -> "Friend (O)"
        online -> "You (O)"
        else -> "Player O"
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        ScoreCard(
            label = xLabel,
            value = state.scoreX,
            accent = Neon.Cyan,
            active = !state.isOver && state.current == Player.X,
            modifier = Modifier.weight(1f),
        )
        ScoreCard(
            label = "Draws",
            value = state.draws,
            accent = Neon.Text,
            active = false,
            modifier = Modifier.weight(1f),
        )
        ScoreCard(
            label = oLabel,
            value = state.scoreO,
            accent = Neon.Magenta,
            active = !state.isOver && state.current == Player.O,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun StatusText(state: GameState, room: FirebaseRoom?) {
    val vsAI = state.mode == Mode.VS_AI
    val online = state.mode == Mode.ONLINE
    val winner = state.winner
    val status: Pair<String, Color> = when {
        online && room?.guestUid == null -> "Waiting for a friend…" to Neon.Muted
        winner == Player.X -> (if (vsAI || (online && state.onlinePlayer == Player.X)) "You win!" else "Player X wins!") to Neon.Cyan
        winner == Player.O -> (if (vsAI) "AI wins, try again!" else if (online && state.onlinePlayer == Player.O) "You win!" else if (online) "Friend wins!" else "Player O wins!") to Neon.Magenta
        state.isDraw -> "It's a draw!" to Neon.Text
        state.isAiTurn -> "AI is thinking…" to Neon.Muted
        vsAI -> "Your turn${anyBoard(state)}" to Neon.Text
        online && state.current == state.onlinePlayer -> "Your turn${anyBoard(state)}" to state.current.color
        online -> "Friend's turn${anyBoard(state)}" to state.current.color
        else -> "Player ${state.current}'s turn${anyBoard(state)}" to state.current.color
    }

    AnimatedContent(
        targetState = status,
        transitionSpec = { fadeIn() togetherWith fadeOut() },
        // Screen readers announce turn changes and results as they happen.
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        label = "status",
    ) { (text, color) ->
        Text(text, color = color, fontSize = 20.sp, fontWeight = FontWeight.Bold)
    }
}

/** Ultimate: a hint when the player to move may pick any open board. */
private fun anyBoard(state: GameState): String {
    val ultimate = state.game as? UltimatePosition ?: return ""
    return if (ultimate.active == null) " · any board" else ""
}
