package github.shkesar.tictactoe

import java.util.prefs.Preferences
import io.ktor.client.HttpClient
import io.ktor.client.engine.cio.CIO
import io.ktor.client.plugins.HttpTimeout
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.Clip

actual fun createHttpClient(): HttpClient = HttpClient(CIO) {
    install(HttpTimeout) {
        requestTimeoutMillis = 20_000
        connectTimeoutMillis = 10_000
    }
}

actual fun createKeyValueStore(): KeyValueStore {
    val prefs = Preferences.userRoot().node("github/shkesar/tictactoe")
    return object : KeyValueStore {
        override fun get(key: String): String? = prefs.get(key, null)
        override fun put(key: String, value: String) {
            prefs.put(key, value)
            prefs.flush()
        }
    }
}

actual val persistFirebaseAuth: Boolean = false

actual val hasHaptics: Boolean = false

actual fun createSoundPlayer(clips: Map<Sfx, ShortArray>): SoundPlayer {
    val format = AudioFormat(SAMPLE_RATE.toFloat(), 16, 1, true, false)
    // No audio device (e.g. headless CI) → no clips → silent, not a crash.
    val loaded: Map<Sfx, Clip> = clips.mapNotNull { (sfx, pcm) ->
        runCatching {
            val bytes = pcm.toLittleEndianBytes()
            AudioSystem.getClip().apply { open(format, bytes, 0, bytes.size) }
        }.getOrNull()?.let { sfx to it }
    }.toMap()
    return SoundPlayer { sfx ->
        loaded[sfx]?.run {
            stop()
            framePosition = 0
            start()
        }
    }
}
