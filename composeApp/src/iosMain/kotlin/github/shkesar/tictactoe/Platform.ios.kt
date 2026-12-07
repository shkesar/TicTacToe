package github.shkesar.tictactoe

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import io.ktor.client.HttpClient
import io.ktor.client.engine.darwin.Darwin
import io.ktor.client.plugins.HttpTimeout
import platform.AVFAudio.AVAudioPlayer
import platform.AVFAudio.AVAudioSession
import platform.AVFAudio.AVAudioSessionCategoryAmbient
import platform.Foundation.NSData
import platform.Foundation.NSUserDefaults
import platform.Foundation.create

actual fun createHttpClient(): HttpClient = HttpClient(Darwin) {
    install(HttpTimeout) {
        requestTimeoutMillis = 20_000
        connectTimeoutMillis = 10_000
    }
}

actual fun createKeyValueStore(): KeyValueStore {
    val defaults = NSUserDefaults.standardUserDefaults
    return object : KeyValueStore {
        override fun get(key: String): String? = defaults.stringForKey(key)
        override fun put(key: String, value: String) = defaults.setObject(value, forKey = key)
    }
}

actual val persistFirebaseAuth: Boolean = true

actual val hasHaptics: Boolean = true

@OptIn(ExperimentalForeignApi::class)
actual fun createSoundPlayer(clips: Map<Sfx, ShortArray>): SoundPlayer {
    // Ambient: mixes with the user's music and respects the silent switch.
    AVAudioSession.sharedInstance().setCategory(AVAudioSessionCategoryAmbient, null)
    val players = clips.mapNotNull { (sfx, pcm) ->
        val wav = wavFile(pcm)
        val data = wav.usePinned { NSData.create(bytes = it.addressOf(0), length = wav.size.toULong()) }
        AVAudioPlayer(data = data, error = null).takeIf { it.prepareToPlay() }?.let { sfx to it }
    }.toMap()
    return SoundPlayer { sfx ->
        players[sfx]?.run {
            currentTime = 0.0
            play()
        }
    }
}
