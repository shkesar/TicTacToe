package github.shkesar.tictactoe

import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

const val SAMPLE_RATE = 44_100

enum class Sfx { PLACE_X, PLACE_O, VANISH, WIN, LOSE, DRAW }

/** Synthesises the sound effects, so the app ships no audio files. */
object Synth {
    fun all(): Map<Sfx, ShortArray> = Sfx.entries.associateWith(::render)

    fun render(sfx: Sfx): ShortArray = when (sfx) {
        Sfx.PLACE_X -> tone(660.0, 990.0, 70)
        Sfx.PLACE_O -> tone(520.0, 390.0, 80)
        Sfx.VANISH -> tone(420.0, 210.0, 150, volume = 0.18)
        Sfx.WIN -> notes(listOf(523.25, 659.25, 783.99, 1046.5), 95)
        Sfx.LOSE -> notes(listOf(392.0, 329.63, 261.63), 140, volume = 0.25)
        Sfx.DRAW -> notes(listOf(440.0, 440.0), 110, volume = 0.25)
    }

    /** A plucked note gliding from [from] to [to] Hz, with a soft overtone for sparkle. */
    private fun tone(from: Double, to: Double, ms: Int, volume: Double = 0.32): ShortArray {
        val n = SAMPLE_RATE * ms / 1000
        val attack = SAMPLE_RATE * 4 / 1000
        var phase = 0.0
        return ShortArray(n) { i ->
            val t = i.toDouble() / n
            phase += 2 * PI * (from + (to - from) * t) / SAMPLE_RATE
            val wave = sin(phase) + 0.25 * sin(2 * phase)
            val envelope = (if (i < attack) i.toDouble() / attack else 1.0) * exp(-4.0 * t)
            (wave / 1.25 * envelope * volume * Short.MAX_VALUE).toInt().toShort()
        }
    }

    /** A short tune; the last note rings twice as long. */
    private fun notes(freqs: List<Double>, ms: Int, volume: Double = 0.32): ShortArray =
        freqs.mapIndexed { i, f -> tone(f, f, if (i == freqs.lastIndex) ms * 2 else ms, volume) }
            .reduce { a, b -> a + b }
}

/** 16-bit PCM samples as little-endian bytes. */
fun ShortArray.toLittleEndianBytes(): ByteArray {
    val out = ByteArray(size * 2)
    forEachIndexed { i, s ->
        out[2 * i] = (s.toInt() and 0xFF).toByte()
        out[2 * i + 1] = (s.toInt() shr 8 and 0xFF).toByte()
    }
    return out
}

/** A complete mono 16-bit WAV file holding [pcm]. */
fun wavFile(pcm: ShortArray): ByteArray {
    val data = pcm.toLittleEndianBytes()
    val header = ByteArray(44)
    fun putInt(at: Int, v: Int) { for (b in 0 until 4) header[at + b] = (v shr (8 * b) and 0xFF).toByte() }
    fun putShort(at: Int, v: Int) { for (b in 0 until 2) header[at + b] = (v shr (8 * b) and 0xFF).toByte() }
    "RIFF".encodeToByteArray().copyInto(header, 0)
    putInt(4, 36 + data.size)
    "WAVEfmt ".encodeToByteArray().copyInto(header, 8)
    putInt(16, 16)                 // fmt chunk size
    putShort(20, 1)                // PCM
    putShort(22, 1)                // mono
    putInt(24, SAMPLE_RATE)
    putInt(28, SAMPLE_RATE * 2)    // byte rate
    putShort(32, 2)                // block align
    putShort(34, 16)               // bits per sample
    "data".encodeToByteArray().copyInto(header, 36)
    putInt(40, data.size)
    return header + data
}
