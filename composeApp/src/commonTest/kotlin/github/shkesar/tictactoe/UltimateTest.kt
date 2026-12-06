package github.shkesar.tictactoe

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds

class UltimateTest {
    private fun cell(board: Int, c: Int) = board * 9 + c

    /** Plays [moves] alternately from X, checking each is legal. */
    private fun UltimatePosition.playAll(vararg moves: Int): UltimatePosition {
        var p = this
        moves.forEachIndexed { n, m ->
            assertTrue(p.isLegal(m), "move $m not legal (active ${p.active})")
            p = p.play(m, if (n % 2 == 0) Player.X else Player.O)
        }
        return p
    }

    @Test
    fun firstMoveIsFreeThenSendsOpponent() {
        val start = UltimatePosition()
        assertEquals(81, start.legalMoves.size)
        val p = start.play(cell(0, 4), Player.X)
        assertEquals(4, p.active)
        assertEquals((36..44).toList(), p.legalMoves)  // all of board 4
        assertFalse(p.isLegal(cell(0, 0)))
    }

    @Test
    fun winningASmallBoardClaimsIt() {
        // X takes board 0's top row (cells 0,1,2); O's replies are sent back to board 0.
        val p = UltimatePosition().playAll(
            cell(0, 0), cell(0, 3),
            cell(3, 0), cell(0, 4),  // X sent to 3, plays 0 → O must play board 0
            cell(4, 0), cell(0, 5)
        )
        assertEquals(Player.O, p.owners[0])  // O made 3-4-5 in board 0
        assertNull(p.winner)
    }

    @Test
    fun sentToAClosedBoardMeansFreeChoice() {
        // O wins board 0 (as above); the next move that targets board 0 is a free choice.
        var p = UltimatePosition().playAll(
            cell(0, 0), cell(0, 3),
            cell(3, 0), cell(0, 4),
            cell(4, 0), cell(0, 5)
        )
        // O's last move was cell 5 of board 0 → X goes to board 5, plays its cell 0 → O to board 0, which is won.
        p = p.play(cell(5, 0), Player.X)
        assertNull(p.active)
        assertTrue(p.legalMoves.none { it / 9 == 0 })   // nothing in the closed board
        assertTrue(p.legalMoves.size > 9)
    }

    @Test
    fun threeBoardsInARowWinTheGame() {
        // Build owners directly: X owns boards 0 and 1; X wins board 2 to finish the top row.
        val cells = MutableList<Player?>(81) { null }
        for (c in listOf(0, 1, 2)) { cells[cell(0, c)] = Player.X; cells[cell(1, c)] = Player.X }
        cells[cell(2, 0)] = Player.X
        cells[cell(2, 1)] = Player.X
        val p = UltimatePosition.decode(cells.joinToString("") { it?.name ?: "-" } + "|2|-1")
        assertEquals(listOf(Player.X, Player.X, null), p.owners.take(3))
        val won = p.play(cell(2, 2), Player.X)
        assertEquals(Player.X, won.winner)
        assertEquals(listOf(0, 1, 2), won.winningLine)
        assertTrue(won.isOver)
        assertTrue(won.legalMoves.isEmpty())
    }

    @Test
    fun encodeRoundTrip() {
        val p = UltimatePosition().playAll(cell(0, 0), cell(0, 3), cell(3, 0), cell(0, 4), cell(4, 0), cell(0, 5))
        assertEquals(p, UltimatePosition.decode(p.encode()))
        assertEquals(p, Game.decode(Variant.ULTIMATE, p.encode()))
    }

    @Test
    fun gameStateEnforcesTheActiveBoard() {
        val state = GameState(mode = Mode.TWO_PLAYER, variant = Variant.ULTIMATE)
        assertTrue(state.game is UltimatePosition)
        assertTrue(state.canPlay(cell(2, 7)))
        assertFalse(state.play(81))
        state.play(cell(2, 7))
        assertFalse(state.canPlay(cell(0, 0)))   // must play in board 7
        assertTrue(state.canPlay(cell(7, 0)))
    }

    /** Plays a full Ultimate game; returns the winner or null for a draw. */
    private fun game(x: (UltimatePosition) -> Int, o: (UltimatePosition) -> Int): Player? {
        var p = UltimatePosition()
        var turn = Player.X
        while (!p.isOver) {
            val m = (if (turn == Player.X) x else o)(p)
            assertTrue(p.isLegal(m), "AI played illegal move $m")
            p = p.play(m, turn)
            turn = turn.other
        }
        return p.winner
    }

    @Test
    fun aisOnlyPlayLegalMovesAndGamesEnd() {
        repeat(20) {
            game({ EasyAI.nextMove(it, Player.X) }, { MediumAI.nextMove(it, Player.O) })
        }
    }

    @Test
    fun mediumBeatsEasyMostOfTheTime() {
        val wins = (1..40).count {
            game({ MediumAI.nextMove(it, Player.X) }, { EasyAI.nextMove(it, Player.O) }) == Player.X
        }
        assertTrue(wins >= 30, "Medium won only $wins/40 against Easy")
    }

    @Test
    fun hardBeatsMediumMostOfTheTime() {
        val hard = { p: UltimatePosition, me: Player -> UltimateAI.hard(p, me, 25.milliseconds) }
        var wins = 0
        repeat(5) {
            if (game({ hard(it, Player.X) }, { MediumAI.nextMove(it, Player.O) }) == Player.X) wins++
            if (game({ MediumAI.nextMove(it, Player.X) }, { hard(it, Player.O) }) == Player.O) wins++
        }
        assertTrue(wins >= 7, "Hard won only $wins/10 against Medium")
    }

    @Test
    fun hardTakesTheWinningMove() {
        val cells = MutableList<Player?>(81) { null }
        for (c in listOf(0, 1, 2)) { cells[cell(0, c)] = Player.O; cells[cell(1, c)] = Player.O }
        cells[cell(2, 0)] = Player.O
        cells[cell(2, 1)] = Player.O
        val p = UltimatePosition.decode(cells.joinToString("") { it?.name ?: "-" } + "|2|-1")
        assertEquals(cell(2, 2), UltimateAI.hard(p, Player.O, 50.milliseconds))
    }
}
