package github.shkesar.tictactoe

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Results for one kind of game. Streaks count wins in a row (for X, the human vs AI). */
data class Record(
    val wins: Int = 0,
    val losses: Int = 0,
    val draws: Int = 0,
    val streak: Int = 0,
    val bestStreak: Int = 0,
) {
    val games: Int get() = wins + losses + draws

    /** Win rate in whole percent, or null before the first game. */
    val winPercent: Int? get() = if (games == 0) null else wins * 100 / games

    fun add(xWon: Boolean?): Record = when (xWon) {
        true -> copy(wins = wins + 1, streak = streak + 1, bestStreak = maxOf(bestStreak, streak + 1))
        false -> copy(losses = losses + 1, streak = 0)
        null -> copy(draws = draws + 1, streak = 0)
    }
}

/**
 * All-time results, kept per rules variant and (vs AI) per difficulty. Results are
 * from X's side: the human vs AI, "Player X" in 2-player games.
 */
data class Stats(val records: Map<String, Record> = emptyMap()) {

    fun vsAi(variant: Variant, difficulty: Difficulty): Record = records[aiKey(variant, difficulty)] ?: Record()

    fun twoPlayer(variant: Variant): Record = records[twoPlayerKey(variant)] ?: Record()

    fun record(mode: Mode, variant: Variant, difficulty: Difficulty, winner: Player?): Stats {
        val key = if (mode == Mode.VS_AI) aiKey(variant, difficulty) else twoPlayerKey(variant)
        val xWon = winner?.let { it == Player.X }
        return Stats(records + (key to (records[key] ?: Record()).add(xWon)))
    }

    /** e.g. `ai.CLASSIC.HARD:3,1,2,0,2;2p.INFINITE:4,4,0,1,2` */
    fun encode(): String = records.entries.joinToString(";") { (k, r) ->
        "$k:${r.wins},${r.losses},${r.draws},${r.streak},${r.bestStreak}"
    }

    companion object {
        private fun aiKey(v: Variant, d: Difficulty) = "ai.${v.name}.${d.name}"
        private fun twoPlayerKey(v: Variant) = "2p.${v.name}"

        /** Reads [encode]'s output; skips anything malformed instead of failing. */
        fun decode(s: String): Stats = Stats(
            s.split(";").mapNotNull { entry ->
                val key = entry.substringBefore(":", "")
                val n = entry.substringAfter(":", "").split(",").map { it.toIntOrNull() ?: return@mapNotNull null }
                if (key.isEmpty() || n.size != 5) null else key to Record(n[0], n[1], n[2], n[3], n[4])
            }.toMap()
        )
    }
}

/** Settings and stats, saved to [store] whenever they change. */
class Prefs(private val store: KeyValueStore) {
    var sound by mutableStateOf(store.get("sound") != "0")
        private set
    var haptics by mutableStateOf(store.get("haptics") != "0")
        private set
    var stats by mutableStateOf(Stats.decode(store.get("stats") ?: ""))
        private set

    fun toggleSound() {
        sound = !sound
        store.put("sound", if (sound) "1" else "0")
    }

    fun toggleHaptics() {
        haptics = !haptics
        store.put("haptics", if (haptics) "1" else "0")
    }

    fun recordRound(mode: Mode, variant: Variant, difficulty: Difficulty, winner: Player?) {
        stats = stats.record(mode, variant, difficulty, winner)
        store.put("stats", stats.encode())
    }

    fun resetStats() {
        stats = Stats()
        store.put("stats", "")
    }
}
