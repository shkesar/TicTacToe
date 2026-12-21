package github.shkesar.tictactoe

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AndroidApp() {
    val gameState = rememberSaveable(saver = GameState.Saver) { GameState() }
    val session = remember(gameState) { MobileGameSession(gameState) }
    val stateHolder = remember(session) { mutableStateOf(session.snapshot) }
    val listener = remember(session) {
        object : MobileGameObserver {
            override fun onSnapshot(snapshot: MobileGameSnapshot) {
                stateHolder.value = snapshot
            }
        }
    }
    val snapshot by stateHolder
    var setupExpanded by rememberSaveable { mutableStateOf(false) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var showStats by rememberSaveable { mutableStateOf(false) }
    var statsVariant by rememberSaveable { mutableStateOf(Variant.CLASSIC.name) }
    var confirmReset by rememberSaveable { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current
    val uriHandler = LocalUriHandler.current
    val haptics = LocalHapticFeedback.current

    DisposableEffect(session, listener) {
        val observerId = session.addObserver(listener)
        onDispose {
            session.removeObserver(observerId)
            session.close()
        }
    }
    LaunchedEffect(snapshot.hapticSequence) {
        if (snapshot.hapticSequence > 0) {
            haptics.performHapticFeedback(
                if (snapshot.hapticKind == "win") HapticFeedbackType.LongPress else HapticFeedbackType.TextHandleMove
            )
        }
    }

    MaterialTheme(colorScheme = darkColorScheme()) {
        Box(Modifier.fillMaxSize().background(Neon.background)) {
            AnimatedGameBackground(Modifier.fillMaxSize())
            Scaffold(
                topBar = {
                    TopAppBar(
                        colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                        title = { Text("Tic-Tac-Toe", fontWeight = FontWeight.Bold) },
                        actions = {
                            TextButton(onClick = { showStats = true }) { Text("Stats") }
                            TextButton(onClick = { showSettings = true }) { Text("Settings") }
                        },
                    )
                },
                containerColor = Color.Transparent,
            ) { insets ->
                Column(
                    Modifier
                        .fillMaxSize()
                        .padding(insets)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    ChoiceRow(
                        labels = availableModes.map { it.label },
                        selected = availableModes.indexOfFirst { it.name == snapshot.mode },
                        onSelect = { session.selectMode(availableModes[it].name) },
                    )

                    TextButton(onClick = { setupExpanded = !setupExpanded }) {
                        Text(if (setupExpanded) "Hide game setup" else "Game setup · ${Variant.valueOf(snapshot.variant).label}")
                    }
                    if (setupExpanded) {
                        ChoiceRow(
                            labels = Variant.entries.map { it.label },
                            selected = Variant.entries.indexOfFirst { it.name == snapshot.variant },
                            onSelect = { session.selectVariant(Variant.entries[it].name) },
                        )
                        if (snapshot.mode == Mode.VS_AI.name) {
                            ChoiceRow(
                                labels = Difficulty.entries.map { it.label },
                                selected = Difficulty.entries.indexOfFirst { it.name == snapshot.difficulty },
                                onSelect = { session.selectDifficulty(Difficulty.entries[it].name) },
                            )
                        }
                    }

                    if (snapshot.mode == Mode.ONLINE.name) {
                        OnlinePanel(
                            snapshot = snapshot,
                            onCodeChange = session::setJoiningCode,
                            onCreate = session::createRoom,
                            onJoin = session::joinRoom,
                            onLeave = session::leaveRoom,
                            onCopy = { clipboard.setText(AnnotatedString(snapshot.roomCode)) },
                        )
                    }

                    ScoreRow(snapshot)
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .widthIn(max = 440.dp)
                            .aspectRatio(1f),
                        contentAlignment = Alignment.Center,
                    ) {
                        GameBoard(
                            state = session.gameState,
                            onTap = session::play,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    Text(
                        snapshot.status,
                        Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                        color = Neon.Text,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (snapshot.mode != Mode.ONLINE.name || (snapshot.onlineReady && snapshot.isOver)) {
                            Button(onClick = session::newRound) { Text("New round") }
                        }
                        if (snapshot.mode != Mode.ONLINE.name) {
                            OutlinedButton(onClick = session::resetScores) { Text("Reset score") }
                        }
                    }
                }
            }
        }
    }

    if (showSettings) {
        ModalBottomSheet(onDismissRequest = { showSettings = false }) {
            Column(
                Modifier.fillMaxWidth().padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Settings", style = MaterialTheme.typography.titleLarge)
                FilterChip(
                    selected = snapshot.soundEnabled,
                    onClick = session::toggleSound,
                    label = { Text("Sound ${if (snapshot.soundEnabled) "on" else "off"}") },
                )
                if (snapshot.hapticsAvailable) {
                    FilterChip(
                        selected = snapshot.hapticsEnabled,
                        onClick = session::toggleHaptics,
                        label = { Text("Haptics ${if (snapshot.hapticsEnabled) "on" else "off"}") },
                    )
                }
                TextButton(onClick = { uriHandler.openUri(PRIVACY_POLICY_URL) }) { Text("Privacy policy") }
                TextButton(onClick = { showSettings = false }) { Text("Done") }
            }
        }
    }

    if (showStats) {
        ModalBottomSheet(onDismissRequest = { showStats = false }) {
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Statistics", style = MaterialTheme.typography.titleLarge)
                ChoiceRow(
                    labels = Variant.entries.map { it.label },
                    selected = Variant.entries.indexOfFirst { it.name == statsVariant },
                    onSelect = { statsVariant = Variant.entries[it].name },
                )
                snapshot.statsRows.filter { it.variant == statsVariant && it.category == "VS_AI" }.forEach { row ->
                    Text(
                        "${Difficulty.valueOf(row.difficulty).label}: ${row.wins} wins · ${row.losses} losses · ${row.draws} draws · ${row.streak}/${row.bestStreak} streak",
                        color = Neon.Text,
                    )
                }
                snapshot.statsRows.first { it.variant == statsVariant && it.category == "TWO_PLAYER" }.let { row ->
                    Text("2 Players: ${row.wins} X wins · ${row.draws} draws · ${row.losses} O wins", color = Neon.Text)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { confirmReset = true }) { Text("Reset statistics") }
                    TextButton(onClick = { showStats = false }) { Text("Close") }
                }
            }
        }
    }
    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text("Reset statistics?") },
            text = { Text("All-time results and streaks will be cleared.") },
            confirmButton = {
                TextButton(onClick = {
                    session.resetStats()
                    confirmReset = false
                }) { Text("Reset") }
            },
            dismissButton = { TextButton(onClick = { confirmReset = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun ChoiceRow(labels: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        labels.forEachIndexed { index, label ->
            FilterChip(
                selected = selected == index,
                onClick = { onSelect(index) },
                label = { Text(label, maxLines = 1) },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun ScoreRow(snapshot: MobileGameSnapshot) {
    val xLabel = when {
        snapshot.mode == Mode.VS_AI.name -> "You (X)"
        snapshot.mode == Mode.ONLINE.name && snapshot.onlinePlayer == Player.O.name -> "Friend (X)"
        snapshot.mode == Mode.ONLINE.name -> "You (X)"
        else -> "Player X"
    }
    val oLabel = when {
        snapshot.mode == Mode.VS_AI.name -> "AI (O)"
        snapshot.mode == Mode.ONLINE.name && snapshot.onlinePlayer == Player.X.name -> "Friend (O)"
        snapshot.mode == Mode.ONLINE.name -> "You (O)"
        else -> "Player O"
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ScoreCard("$xLabel  ${snapshot.scoreX}", Modifier.weight(1f))
        ScoreCard("Draws  ${snapshot.draws}", Modifier.weight(1f))
        ScoreCard("$oLabel  ${snapshot.scoreO}", Modifier.weight(1f))
    }
}

@Composable
private fun ScoreCard(text: String, modifier: Modifier = Modifier) {
    Card(modifier, colors = CardDefaults.cardColors(containerColor = Neon.Card)) {
        Text(
            text,
            Modifier.fillMaxWidth().padding(vertical = 12.dp, horizontal = 4.dp),
            color = Neon.Text,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
    }
}

@Composable
private fun OnlinePanel(
    snapshot: MobileGameSnapshot,
    onCodeChange: (String) -> Unit,
    onCreate: () -> Unit,
    onJoin: () -> Unit,
    onLeave: () -> Unit,
    onCopy: () -> Unit,
) {
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Neon.Card)) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            when {
                !snapshot.firebaseConfigured -> Text("Online play isn't available.", color = Neon.Muted)
                snapshot.roomCode.isBlank() -> {
                    Button(
                        onClick = onCreate,
                        enabled = !snapshot.onlineBusy,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Create room")
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = snapshot.joiningCode,
                            onValueChange = onCodeChange,
                            label = { Text("Room code") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                            modifier = Modifier.weight(1f),
                        )
                        Button(
                            onClick = onJoin,
                            enabled = !snapshot.onlineBusy && snapshot.joiningCode.length == 8,
                        ) {
                            Text("Join")
                        }
                    }
                }
                else -> {
                    Text("Room ${snapshot.roomCode} · You are ${snapshot.onlinePlayer}", color = Neon.Cyan)
                    Text(if (snapshot.roomGuestConnected) "Friend connected" else "Waiting for a friend…", color = Neon.Muted)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = onCopy) { Text("Copy code") }
                        TextButton(onClick = onLeave) { Text("Leave room") }
                    }
                }
            }
            if (snapshot.onlineError.isNotBlank()) Text(snapshot.onlineError, color = Neon.Magenta)
        }
    }
}
