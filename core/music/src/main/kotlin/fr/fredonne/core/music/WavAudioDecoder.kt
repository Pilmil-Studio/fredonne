package fr.fredonne.core.music

import kotlin.math.roundToInt

/** Résultat du décodage d'un fichier WAV RIFF en PCM mono flottant rééchantillonné (16 kHz par défaut). */
data class DecodedWav(
    val samples: FloatArray,
    val originalSampleRate: Int,
    val originalDurationSeconds: Double,
    val truncated: Boolean,
)

/**
 * Décodeur WAV RIFF autonome en Kotlin pur multiplateforme (zéro API JVM).
 * Prend en charge PCM 8/16/24 bits et IEEE Float 32 bits, mono ou multi-canaux.
 */
object WavAudioDecoder {
    private const val FORMAT_PCM = 1
    private const val FORMAT_IEEE_FLOAT = 3
    private const val FORMAT_EXTENSIBLE = 0xFFFE

    fun decodeToMono16k(
        bytes: ByteArray,
        targetSampleRate: Int = 16_000,
        maxSeconds: Int = 60,
    ): DecodedWav {
        require(bytes.size >= 44) { "Fichier WAV trop court ou invalide." }
        require(readAscii(bytes, 0, 4) == "RIFF" && readAscii(bytes, 8, 4) == "WAVE") {
            "En-tête RIFF/WAVE invalide."
        }
        require(targetSampleRate > 0 && maxSeconds > 0) { "Paramètres de décodage invalides." }

        var audioFormat = -1
        var channels = 0
        var sampleRate = 0
        var bitsPerSample = 0
        var blockAlign = 0
        var dataOffset = -1
        var dataSize = 0

        var offset = 12
        while (offset + 8 <= bytes.size) {
            val chunkId = readAscii(bytes, offset, 4)
            val rawSize = readUInt32LE(bytes, offset + 4)
            val bodyStart = offset + 8
            val available = (bytes.size - bodyStart).toLong().coerceAtLeast(0L)
            val chunkSize = minOf(rawSize, available).toInt()
            when (chunkId) {
                "fmt " -> {
                    require(chunkSize >= 16) { "Bloc fmt WAV invalide." }
                    audioFormat = readUInt16LE(bytes, bodyStart)
                    channels = readUInt16LE(bytes, bodyStart + 2)
                    sampleRate = readUInt32LE(bytes, bodyStart + 4).toInt()
                    blockAlign = readUInt16LE(bytes, bodyStart + 12)
                    bitsPerSample = readUInt16LE(bytes, bodyStart + 14)
                    if (audioFormat == FORMAT_EXTENSIBLE && chunkSize >= 40) {
                        audioFormat = readUInt16LE(bytes, bodyStart + 24)
                    }
                    if (dataOffset >= 0) break
                }
                "data" -> {
                    dataOffset = bodyStart
                    dataSize = chunkSize
                    if (audioFormat >= 0) break
                }
            }
            val padded = rawSize + (rawSize and 1L)
            val nextOffset = bodyStart.toLong() + padded
            if (nextOffset <= offset || nextOffset > Int.MAX_VALUE) break
            offset = nextOffset.toInt()
        }

        require(audioFormat == FORMAT_PCM || audioFormat == FORMAT_IEEE_FLOAT) {
            "Format WAV non pris en charge ($audioFormat)."
        }
        require(channels in 1..8) { "Nombre de canaux WAV invalide ($channels)." }
        require(sampleRate in 4_000..192_000) { "Fréquence WAV non prise en charge ($sampleRate Hz)." }
        require(dataOffset >= 0) { "Bloc audio WAV (data) introuvable." }

        val bytesPerSample = bitsPerSample / 8
        val validBits = (audioFormat == FORMAT_PCM && bitsPerSample in setOf(8, 16, 24)) ||
            (audioFormat == FORMAT_IEEE_FLOAT && bitsPerSample == 32)
        require(validBits) { "Résolution WAV non prise en charge ($bitsPerSample bits)." }

        val frameSize = maxOf(blockAlign, channels * bytesPerSample)
        require(frameSize >= channels * bytesPerSample) { "Alignement de trame WAV invalide." }

        val totalFrames = dataSize / frameSize
        val originalDurationSeconds = totalFrames.toDouble() / sampleRate.toDouble()
        val maxSourceFrames = (sampleRate.toLong() * maxSeconds.toLong()).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        val framesToRead = minOf(totalFrames, maxSourceFrames)
        val truncated = totalFrames > maxSourceFrames

        val mono = FloatArray(framesToRead)
        val invChannels = 1f / channels.toFloat()
        for (frame in 0 until framesToRead) {
            val framePos = dataOffset + frame * frameSize
            var sum = 0f
            for (ch in 0 until channels) {
                val p = framePos + ch * bytesPerSample
                val sample = when {
                    audioFormat == FORMAT_PCM && bitsPerSample == 8 ->
                        ((bytes[p].toInt() and 0xFF) - 128) / 128f
                    audioFormat == FORMAT_PCM && bitsPerSample == 16 -> {
                        val lo = bytes[p].toInt() and 0xFF
                        val hi = bytes[p + 1].toInt()
                        ((hi shl 8) or lo).toShort().toFloat() / 32768f
                    }
                    audioFormat == FORMAT_PCM && bitsPerSample == 24 -> {
                        val b0 = bytes[p].toInt() and 0xFF
                        val b1 = bytes[p + 1].toInt() and 0xFF
                        val b2 = bytes[p + 2].toInt()
                        val value = (b2 shl 16) or (b1 shl 8) or b0
                        value.toFloat() / 8_388_608f
                    }
                    else -> {
                        val bits = readUInt32LE(bytes, p).toInt()
                        Float.fromBits(bits).let { if (it.isFinite()) it.coerceIn(-1f, 1f) else 0f }
                    }
                }
                sum += sample
            }
            mono[frame] = (sum * invChannels).coerceIn(-1f, 1f)
        }

        val resampled = resampleLinear(mono, sampleRate, targetSampleRate)
        return DecodedWav(
            samples = resampled,
            originalSampleRate = sampleRate,
            originalDurationSeconds = originalDurationSeconds,
            truncated = truncated,
        )
    }

    private fun resampleLinear(input: FloatArray, sourceRate: Int, targetRate: Int): FloatArray {
        if (input.isEmpty() || sourceRate == targetRate) return input
        val ratio = sourceRate.toDouble() / targetRate.toDouble()
        val outLen = (input.size / ratio).roundToInt().coerceAtLeast(1)
        return FloatArray(outLen) { i ->
            val srcPos = i * ratio
            val idx0 = srcPos.toInt().coerceIn(0, input.lastIndex)
            val idx1 = (idx0 + 1).coerceIn(0, input.lastIndex)
            val frac = (srcPos - idx0).toFloat()
            input[idx0] * (1f - frac) + input[idx1] * frac
        }
    }

    private fun readAscii(bytes: ByteArray, offset: Int, len: Int): String =
        buildString(len) {
            for (i in 0 until len) append((bytes[offset + i].toInt() and 0xFF).toChar())
        }

    private fun readUInt16LE(bytes: ByteArray, offset: Int): Int =
        (bytes[offset].toInt() and 0xFF) or ((bytes[offset + 1].toInt() and 0xFF) shl 8)

    private fun readUInt32LE(bytes: ByteArray, offset: Int): Long =
        (bytes[offset].toLong() and 0xFFL) or
            ((bytes[offset + 1].toLong() and 0xFFL) shl 8) or
            ((bytes[offset + 2].toLong() and 0xFFL) shl 16) or
            ((bytes[offset + 3].toLong() and 0xFFL) shl 24)
}
