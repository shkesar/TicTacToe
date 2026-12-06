package github.shkesar.tictactoe

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class InfiniteModeTest {
    private fun Position.playAll(vararg moves: Int): Position {
        var pos = this
        moves.forEachIndexed { n, cell -> pos = pos.play(cell, if (n % 2 == 0) Player.X else Player.O) }
        return pos
    }

    @Test
    fun fourthMarkRemovesTheOldest() {
        // X: 0, 2, 7  O: 3, 4, 8 — no line yet. X's 4th mark (at 6) clears X's oldest (0).
        val pos = Position(Variant.INFINITE).playAll(0, 3, 2, 4, 7, 8)
        assertEquals(0, pos.nextToVanish(Player.X))
        val after = pos.play(6, Player.X)
        assertNull(after.board[0])
        assertEquals(Player.X, after.board[6])
        assertEquals(listOf(3, 2, 4, 7, 8, 6), after.order)
        assertEquals(3, after.board.cells.count { it == Player.X })
    }

    @Test
    fun classicNeverRemovesMarks() {
        val pos = Position(Variant.CLASSIC).playAll(0, 3, 2, 4, 7, 8)
        assertNull(pos.nextToVanish(Player.X))
        assertEquals(Player.X, pos.play(6, Player.X).board[0])
    }

    @Test
    fun noDrawsInInfinite() {
        // A sequence that fills the board (a draw) in Classic keeps going in Infinite.
        val moves = intArrayOf(0, 1, 2, 4, 3, 5, 7, 6, 8)
        val classic = GameState(variant = Variant.CLASSIC)
        val infinite = GameState(variant = Variant.INFINITE, mode = Mode.TWO_PLAYER)
        val classic2p = GameState(variant = Variant.CLASSIC, mode = Mode.TWO_PLAYER)
        moves.forEach { classic2p.play(it); infinite.play(it) }
        assertTrue(classic2p.isDraw)
        assertFalse(infinite.isDraw)
        assertFalse(infinite.isOver)
        assertTrue(infinite.board.cells.count { it != null } <= 6)
        assertEquals(Variant.CLASSIC, classic.variant)
    }

    @Test
    fun vanishingCellIsTheMovingPlayersOldest() {
        val state = GameState(variant = Variant.INFINITE, mode = Mode.TWO_PLAYER)
        listOf(0, 3, 2, 4, 7).forEach { state.play(it) }
        assertNull(state.vanishingCell)  // O, to move, has only 2 marks
        state.play(8)
        assertEquals(Player.X, state.current)
        assertEquals(0, state.vanishingCell)  // X has 3 marks; its oldest is at 0
    }

    @Test
    fun mediumSeesWinsThatClearItsOwnMark() {
        // X placed 5, 0, 1 (oldest first). Playing 2 clears 5 and completes 0-1-2.
        val pos = Position(Variant.INFINITE).playAll(5, 3, 0, 4, 1, 8)
        assertEquals(2, MediumAI.nextMove(pos, Player.X))
    }

    @Test
    fun mediumBlocksAfterItsOwnMarkVanishes() {
        // Medium (X) must never hand Easy (O) an immediate win when a safe move exists,
        // including wins that only open up because X's own oldest mark disappears.
        repeat(200) game@{
            var pos = Position(Variant.INFINITE)
            var p = Player.X
            repeat(30) {
                val move = (if (p == Player.X) MediumAI else EasyAI).nextMove(pos, p)
                val next = pos.play(move, p)
                if (p == Player.X && next.board.winner() == null) {
                    val anySafe = pos.board.emptyCells.any { c ->
                        val q = pos.play(c, p)
                        q.board.emptyCells.none { q.play(it, p.other).board.winningLine(p.other) != null }
                    }
                    val opponentWins = next.board.emptyCells.any { next.play(it, p.other).board.winningLine(p.other) != null }
                    if (anySafe) assertFalse(opponentWins, "Medium left O a win in $pos")
                }
                pos = next
                if (pos.board.winner() != null) return@game
                p = p.other
            }
        }
    }

    @Test
    fun firstPlayerCanForceAWin() {
        // A known property of Infinite mode: with perfect play the first player wins.
        repeat(10) {
            assertEquals(Player.X, game(HardAI, HardAI), "Hard X should beat Hard O")
            assertEquals(Player.X, game(HardAI, MediumAI), "Hard X should beat Medium")
            assertEquals(Player.X, game(HardAI, EasyAI), "Hard X should beat Easy")
        }
    }

    @Test
    fun hardTakesAnImmediateWin() {
        val pos = Position(Variant.INFINITE).playAll(5, 3, 0, 4, 1, 8)
        assertEquals(2, HardAI.nextMove(pos, Player.X))
    }

    /** Plays an Infinite game; null if nobody wins within [maxMoves]. */
    private fun game(x: AI, o: AI, maxMoves: Int = 60): Player? {
        var pos = Position(Variant.INFINITE)
        var p = Player.X
        repeat(maxMoves) {
            pos = pos.play((if (p == Player.X) x else o).nextMove(pos, p), p)
            pos.board.winner()?.let { return it }
            p = p.other
        }
        return null
    }

    @Test
    fun saverRoundTripKeepsVariantAndOrder() {
        val pos = Position(Variant.INFINITE).playAll(0, 3, 2, 4, 7, 8, 6)
        val restored = Position(Variant.INFINITE, Board.decode(pos.board.encode()), Position.decodeOrder(pos.encodeOrder()))
        assertEquals(pos, restored)
    }
}
