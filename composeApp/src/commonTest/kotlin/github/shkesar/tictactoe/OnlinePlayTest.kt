package github.shkesar.tictactoe

import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class OnlinePlayTest {
    @Test
    fun onlineMovesRequireTheConnectedPlayerAndTheirTurn() {
        val state = GameState(mode = Mode.ONLINE)
        state.setOnlinePlayer(Player.O, ready = true)

        assertFalse(state.canPlay(0))

        state.applyOnlineRoom(
            FirebaseRoom(
                hostUid = "host",
                guestUid = "guest",
                variant = Variant.CLASSIC.name,
                game = Game.new(Variant.CLASSIC).encode(),
                current = Player.O.name,
            )
        )

        assertTrue(state.canPlay(0))
        assertFalse(state.canPlay(1_000))
        state.play(0)
        assertEquals(Player.X, state.current)
        assertFalse(state.canPlay(1))
    }

    @Test
    fun firebaseRoomSerializationAndRestorePreserveEveryVariant() {
        for (variant in Variant.entries) {
            val room = FirebaseRoom(
                hostUid = "host",
                guestUid = "guest",
                variant = variant.name,
                game = Game.new(variant).encode(),
                current = Player.O.name,
                scoreX = 2,
                scoreO = 1,
                draws = 3,
                round = 6,
                over = false,
            )

            val restored = Json.decodeFromString<FirebaseRoom>(Json.encodeToString(room))
            val state = restored.toGameState()

            assertEquals(room, restored)
            assertEquals(variant, state.variant)
            assertEquals(room.game, state.game.encode())
            assertEquals(Player.O, state.current)
            assertEquals(2, state.scoreX)
            assertEquals(1, state.scoreO)
            assertEquals(3, state.draws)
        }
    }
}
