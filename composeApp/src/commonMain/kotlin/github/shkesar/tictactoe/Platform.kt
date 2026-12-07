package github.shkesar.tictactoe

import io.ktor.client.HttpClient

/** A tiny key-value store that survives app restarts (settings and stats). */
interface KeyValueStore {
    fun get(key: String): String?
    fun put(key: String, value: String)
}

/** The platform's own store: SharedPreferences, NSUserDefaults or Java Preferences. */
expect fun createKeyValueStore(): KeyValueStore

expect val persistFirebaseAuth: Boolean

expect fun createHttpClient(): HttpClient

/** False where there's nothing to vibrate (desktop), so the toggle is hidden. */
expect val hasHaptics: Boolean

/** Plays the generated sound effects; does nothing if audio isn't available. */
fun interface SoundPlayer {
    fun play(sfx: Sfx)
}

/** Loads [clips] (16-bit mono PCM at [SAMPLE_RATE]) into the platform's audio player. */
expect fun createSoundPlayer(clips: Map<Sfx, ShortArray>): SoundPlayer
