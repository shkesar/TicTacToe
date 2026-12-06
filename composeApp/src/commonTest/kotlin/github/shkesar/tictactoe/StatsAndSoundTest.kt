package github.shkesar.tictactoe

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class StatsAndSoundTest {
    private class MemoryStore : KeyValueStore {
        val map = mutableMapOf<String, String>()
        override fun get(key: String) = map[key]
        override fun put(key: String, value: String) { map[key] = value }
    }

    @Test
    fun streaksCountWinsInARow() {
        var r = Record()
        listOf(true, true, true, null, true, false, true, true).forEach { r = r.add(it) }
        assertEquals(6, r.wins)
        assertEquals(1, r.losses)
        assertEquals(1, r.draws)
        assertEquals(2, r.streak)
        assertEquals(3, r.bestStreak)
        assertEquals(75, r.winPercent)
        assertNull(Record().winPercent)
    }

    @Test
    fun resultsAreKeptPerVariantAndDifficulty() {
        val s = Stats()
            .record(Mode.VS_AI, Variant.CLASSIC, Difficulty.HARD, Player.O)
            .record(Mode.VS_AI, Variant.CLASSIC, Difficulty.EASY, Player.X)
            .record(Mode.VS_AI, Variant.INFINITE, Difficulty.EASY, null)
            .record(Mode.TWO_PLAYER, Variant.CLASSIC, Difficulty.HARD, Player.O)
        assertEquals(1, s.vsAi(Variant.CLASSIC, Difficulty.HARD).losses)
        assertEquals(1, s.vsAi(Variant.CLASSIC, Difficulty.EASY).wins)
        assertEquals(1, s.vsAi(Variant.INFINITE, Difficulty.EASY).draws)
        assertEquals(0, s.vsAi(Variant.INFINITE, Difficulty.HARD).games)
        assertEquals(1, s.twoPlayer(Variant.CLASSIC).losses)  // O won
    }

    @Test
    fun statsSurviveEncodeAndIgnoreJunk() {
        val s = Stats()
            .record(Mode.VS_AI, Variant.CLASSIC, Difficulty.MEDIUM, Player.X)
            .record(Mode.TWO_PLAYER, Variant.INFINITE, Difficulty.MEDIUM, Player.O)
        assertEquals(s, Stats.decode(s.encode()))
        assertEquals(Stats(), Stats.decode(""))
        assertEquals(s, Stats.decode(s.encode() + ";garbage;ai.X:1,2"))
    }

    @Test
    fun prefsPersistAcrossInstances() {
        val store = MemoryStore()
        Prefs(store).apply {
            assertTrue(sound)
            toggleSound()
            recordRound(Mode.VS_AI, Variant.CLASSIC, Difficulty.HARD, Player.X)
        }
        val reopened = Prefs(store)
        assertFalse(reopened.sound)
        assertTrue(reopened.haptics)
        assertEquals(1, reopened.stats.vsAi(Variant.CLASSIC, Difficulty.HARD).wins)
        reopened.resetStats()
        assertEquals(Stats(), Prefs(store).stats)
    }

    @Test
    fun playReportsTheMoveThatEndsTheRound() {
        val state = GameState(mode = Mode.TWO_PLAYER)
        listOf(0, 3, 1, 4).forEach { assertFalse(state.play(it)) }
        assertTrue(state.play(2))     // X completes the top row
        assertFalse(state.play(5))    // round is over: nothing happens
    }

    @Test
    fun soundsAreNonEmptyAndDoNotClip() {
        Synth.all().forEach { (sfx, pcm) ->
            assertTrue(pcm.size in SAMPLE_RATE / 50..SAMPLE_RATE, "$sfx length ${pcm.size}")
            assertTrue(pcm.maxOf { kotlin.math.abs(it.toInt()) } < Short.MAX_VALUE * 0.5, "$sfx too loud")
        }
    }

    @Test
    fun wavHeaderIsValid() {
        val pcm = ShortArray(10) { (it * 100).toShort() }
        val wav = wavFile(pcm)
        assertEquals(44 + 20, wav.size)
        assertEquals("RIFF", wav.copyOfRange(0, 4).decodeToString())
        assertEquals("WAVE", wav.copyOfRange(8, 12).decodeToString())
        assertEquals("data", wav.copyOfRange(36, 40).decodeToString())
        assertEquals(100, (wav[46].toInt() and 0xFF) or (wav[47].toInt() shl 8))  // second sample
    }
}
