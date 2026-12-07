package github.shkesar.tictactoe

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.engine.android.Android

/** Set by [MainActivity] before the UI starts. */
internal lateinit var appContext: Context

actual fun createHttpClient(): HttpClient = HttpClient(Android) {
    install(HttpTimeout) {
        requestTimeoutMillis = 20_000
        connectTimeoutMillis = 10_000
    }
}

actual fun createKeyValueStore(): KeyValueStore {
    val prefs = appContext.getSharedPreferences("tictactoe", Context.MODE_PRIVATE)
    return object : KeyValueStore {
        override fun get(key: String): String? = prefs.getString(key, null)
        override fun put(key: String, value: String) = prefs.edit().putString(key, value).apply()
    }
}

actual val persistFirebaseAuth: Boolean = true

actual val hasHaptics: Boolean = true

actual fun createSoundPlayer(clips: Map<Sfx, ShortArray>): SoundPlayer {
    val attributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_GAME)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()
    val format = AudioFormat.Builder()
        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
        .setSampleRate(SAMPLE_RATE)
        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
        .build()
    val tracks = clips.mapNotNull { (sfx, pcm) ->
        runCatching {
            AudioTrack.Builder()
                .setAudioAttributes(attributes)
                .setAudioFormat(format)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .setBufferSizeInBytes(pcm.size * 2)
                .build()
                .apply { write(pcm, 0, pcm.size) }
        }.getOrNull()?.let { sfx to it }
    }.toMap()
    return SoundPlayer { sfx ->
        tracks[sfx]?.runCatching {
            stop()
            reloadStaticData()
            play()
        }
    }
}
