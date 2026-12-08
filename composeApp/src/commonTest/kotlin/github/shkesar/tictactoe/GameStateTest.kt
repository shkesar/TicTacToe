package github.shkesar.tictactoe

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class GameStateTest {
    @Test
    fun aiMoveIsAcceptedOnlyOnAiTurn() {
        val state = GameState()
        state.play(0)

        assertTrue(state.isAiTurn)
        assertFalse(state.play(4))
        assertFalse(state.playAiMove(4))
        assertEquals(Player.O, state.board[4])
        assertFalse(state.isAiTurn)
    }
}
