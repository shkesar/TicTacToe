package github.shkesar.tictactoe

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@Composable
fun OnlineControls(
    roomCode: String,
    room: FirebaseRoom?,
    player: Player?,
    joiningCode: String,
    busy: Boolean,
    error: String?,
    onJoiningCodeChange: (String) -> Unit,
    onCreateRoom: () -> Unit,
    onJoinRoom: () -> Unit,
    onLeaveRoom: () -> Unit,
) {
    val clipboard = LocalClipboardManager.current
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (!FirebaseConfig.isConfigured) {
            Text(
                "Online play needs FirebaseConfig.API_KEY and DATABASE_URL. See README setup.",
                color = Neon.Muted,
                fontWeight = FontWeight.Medium,
            )
        } else if (roomCode.isBlank()) {
            if (busy) {
                Text("Connecting to Firebase…", color = Neon.Muted)
            } else {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PillButton("Create room", onClick = onCreateRoom, primary = true)
                    OutlinedTextField(
                        value = joiningCode,
                        onValueChange = { onJoiningCodeChange(it.filter(Char::isLetterOrDigit).take(8).uppercase()) },
                        modifier = Modifier.weight(1f),
                        label = { Text("8-character code") },
                        singleLine = true,
                    )
                    PillButton("Join", onClick = onJoinRoom)
                }
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Room $roomCode", color = Neon.Cyan, fontWeight = FontWeight.Bold)
                Text("You are ${player ?: "?"}", color = Neon.Text)
            }
            // On their own row: beside the room code they don't fit on a phone-width screen.
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PillButton("Copy code", onClick = { clipboard.setText(AnnotatedString(roomCode)) })
                PillButton("Leave", onClick = onLeaveRoom)
            }
            Text(
                if (room?.guestUid == null) "Waiting for a friend to join…"
                else "Friend connected. Play when it’s your turn.",
                color = Neon.Muted,
            )
        }
        if (error != null) Text(error, color = Neon.Magenta)
    }
}
