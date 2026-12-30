package fr.fredonne.core.music

import kotlin.math.PI
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class WavAudioDecoderTest {

    private fun buildWav(sampleRate: Int, channels: Int, bitsPerSample: Int, audioFormat: Int, frames: Int): ByteArray {
        val bytesPerSample = bitsPerSample / 8
        val blockAlign = channels * bytesPerSample
        val dataSize = frames * blockAlign
        val out = ByteArray(44 + dataSize)
        fun putAscii(off: Int, s: String) = s.forEachIndexed { i, c -> out[off + i] = c.code.toByte() }
        fun putU16(off: Int, v: Int) {
            out[off] = (v and 0xFF).toByte()
            out[off + 1] = ((v ushr 8) and 0xFF).toByte()
        }
        fun putU32(off: Int, v: Int) {
            out[off] = (v and 0xFF).toByte()
            out[off + 1] = ((v ushr 8) and 0xFF).toByte()
            out[off + 2] = ((v ushr 16) and 0xFF).toByte()
            out[off + 3] = ((v ushr 24) and 0xFF).toByte()
        }
        putAscii(0, "RIFF")
        putU32(4, 36 + dataSize)
        putAscii(8, "WAVE")
        putAscii(12, "fmt ")
        putU32(16, 16)
        putU16(20, audioFormat)
        putU16(22, channels)
        putU32(24, sampleRate)
        putU32(28, sampleRate * blockAlign)
        putU16(32, blockAlign)
        putU16(34, bitsPerSample)
        putAscii(36, "data")
        putU32(40, dataSize)

        var pos = 44
        for (i in 0 until frames) {
            val v = (0.5 * sin(2.0 * PI * 440.0 * i / sampleRate)).toFloat()
            repeat(channels) {
                when {
                    audioFormat == 1 && bitsPerSample == 8 -> {
                        out[pos++] = ((v * 127f).toInt() + 128).toByte()
                    }
                    audioFormat == 1 && bitsPerSample == 16 -> {
                        val s = (v * 32767f).toInt().toShort().toInt()
                        out[pos++] = (s and 0xFF).toByte()
                        out[pos++] = ((s ushr 8) and 0xFF).toByte()
                    }
                    audioFormat == 1 && bitsPerSample == 24 -> {
                        val s = (v * 8_388_607f).toInt()
                        out[pos++] = (s and 0xFF).toByte()
                        out[pos++] = ((s ushr 8) and 0xFF).toByte()
                        out[pos++] = ((s ushr 16) and 0xFF).toByte()
                    }
                    audioFormat == 3 && bitsPerSample == 32 -> {
                        putU32(pos, v.toRawBits())
                        pos += 4
                    }
                }
            }
        }
        return out
    }

    @Test
    fun `decode PCM 8 16 24 bits et float32 vers mono 16kHz`() {
        val formats = listOf(
            Triple(1, 8, 1),
            Triple(1, 16, 2),
            Triple(1, 24, 1),
            Triple(3, 32, 2),
        )
        for ((fmt, bits, ch) in formats) {
            val wav = buildWav(sampleRate = 48_000, channels = ch, bitsPerSample = bits, audioFormat = fmt, frames = 24_000)
            val decoded = WavAudioDecoder.decodeToMono16k(wav, targetSampleRate = 16_000, maxSeconds = 60)
            assertEquals(48_000, decoded.originalSampleRate)
            assertEquals(8_000, decoded.samples.size)
            assertTrue(!decoded.truncated)
            val estimate = AudioPitchDetector(sampleRate = 16_000).estimate(decoded.samples.copyOfRange(1000, 3048))
            assertTrue(estimate.isVoiced, "Format $fmt/$bits bits devrait être voisé")
            assertEquals(69, estimate.nearestMidi, "La 440 Hz attendu pour $fmt/$bits bits")
        }
    }

    @Test
    fun `plafonne proprement a maxSeconds et rejette les fichiers invalides`() {
        val wav = buildWav(16_000, 1, 16, 1, frames = 16_000 * 3)
        val decoded = WavAudioDecoder.decodeToMono16k(wav, targetSampleRate = 16_000, maxSeconds = 2)
        assertTrue(decoded.truncated)
        assertEquals(32_000, decoded.samples.size)
        assertFailsWith<IllegalArgumentException> { WavAudioDecoder.decodeToMono16k(ByteArray(12)) }
    }

    @Test
    fun `decode WAV avec bloc data avant fmt`() {
        val sampleRate = 16_000
        val frames = 8_000
        val dataSize = frames * 2
        val out = ByteArray(44 + dataSize)
        fun putAscii(off: Int, s: String) = s.forEachIndexed { i, c -> out[off + i] = c.code.toByte() }
        fun putU16(off: Int, v: Int) {
            out[off] = (v and 0xFF).toByte()
            out[off + 1] = ((v ushr 8) and 0xFF).toByte()
        }
        fun putU32(off: Int, v: Int) {
            out[off] = (v and 0xFF).toByte()
            out[off + 1] = ((v ushr 8) and 0xFF).toByte()
            out[off + 2] = ((v ushr 16) and 0xFF).toByte()
            out[off + 3] = ((v ushr 24) and 0xFF).toByte()
        }
        putAscii(0, "RIFF")
        putU32(4, 36 + dataSize)
        putAscii(8, "WAVE")
        putAscii(12, "data")
        putU32(16, dataSize)
        var pos = 20
        for (i in 0 until frames) {
            val s = (0.5 * sin(2.0 * PI * 440.0 * i / sampleRate) * 32767.0).toInt().toShort().toInt()
            out[pos++] = (s and 0xFF).toByte()
            out[pos++] = ((s ushr 8) and 0xFF).toByte()
        }
        putAscii(pos, "fmt ")
        putU32(pos + 4, 16)
        putU16(pos + 8, 1)
        putU16(pos + 10, 1)
        putU32(pos + 12, sampleRate)
        putU32(pos + 16, sampleRate * 2)
        putU16(pos + 20, 2)
        putU16(pos + 22, 16)

        val decoded = WavAudioDecoder.decodeToMono16k(out, targetSampleRate = 16_000, maxSeconds = 60)
        assertEquals(frames, decoded.samples.size)
        val estimate = AudioPitchDetector(sampleRate = 16_000).estimate(decoded.samples.copyOfRange(1000, 3048))
        assertTrue(estimate.isVoiced)
        assertEquals(69, estimate.nearestMidi)
    }
}
