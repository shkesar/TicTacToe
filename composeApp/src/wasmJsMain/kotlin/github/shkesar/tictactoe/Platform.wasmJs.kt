package github.shkesar.tictactoe

import io.ktor.client.HttpClient
import io.ktor.client.engine.js.Js
import io.ktor.client.plugins.HttpResponseValidator
import io.ktor.client.plugins.HttpTimeout
import kotlinx.browser.localStorage
import kotlinx.io.IOException
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

// The browser engine has no separate connect timeout, only a whole-request one.
actual fun createHttpClient(): HttpClient = HttpClient(Js) {
    install(HttpTimeout) {
        requestTimeoutMillis = 20_000
    }
    // A failed fetch (offline, blocked) surfaces as a plain Error here; turn it into the
    // IOException that shared code handles, or it would escape and freeze the UI.
    HttpResponseValidator {
        handleResponseExceptionWithRequest { cause, _ ->
            if (cause is Error) throw IOException(cause.message ?: "Network request failed", cause)
        }
    }
}

// Browsers can refuse storage (blocked cookies, full quota). The game then still
// works; settings and stats just last until the page is closed.
actual fun createKeyValueStore(): KeyValueStore = object : KeyValueStore {
    private val memory = mutableMapOf<String, String>()

    override fun get(key: String): String? =
        memory[key] ?: runCatching { localStorage.getItem(PREFIX + key) }.getOrNull()

    override fun put(key: String, value: String) {
        memory[key] = value
        runCatching { localStorage.setItem(PREFIX + key, value) }
    }
}

private const val PREFIX = "tictactoe."

// Tabs share localStorage, so like desktop each tab gets its own identity. Otherwise
// two tabs could not play each other.
actual val persistFirebaseAuth: Boolean = false

actual val hasHaptics: Boolean = false

private external class Audio(src: String) : JsAny {
    var currentTime: Double
}

// play() returns a promise that is rejected when the browser blocks audio; ignore that.
private fun playQuietly(audio: Audio): Unit = js("{ audio.play().catch(() => {}); }")

@OptIn(ExperimentalEncodingApi::class)
actual fun createSoundPlayer(clips: Map<Sfx, ShortArray>): SoundPlayer {
    val players = clips.mapValues { (_, pcm) -> Audio("data:audio/wav;base64," + Base64.encode(wavFile(pcm))) }
    return SoundPlayer { sfx ->
        players[sfx]?.let {
            it.currentTime = 0.0
            playQuietly(it)
        }
    }
}
