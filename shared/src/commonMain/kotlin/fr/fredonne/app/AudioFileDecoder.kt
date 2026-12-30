package fr.fredonne.app

import fr.fredonne.core.music.WavAudioDecoder

/** Audio local décodé en PCM mono 16 kHz prêt pour l'analyse de hauteur. */
class DecodedAudio(
    val samples: FloatArray,
    val originalDurationSeconds: Double,
    val truncatedAtLimit: Boolean,
)

internal fun isAudioFileName(fileName: String): Boolean {
    val lower = fileName.lowercase()
    return lower.endsWith(".wav") ||
        lower.endsWith(".m4a") ||
        lower.endsWith(".aac") ||
        lower.endsWith(".mp4") ||
        lower.endsWith(".caf")
}

internal fun decodeWavBytesOrNull(bytes: ByteArray, maxSeconds: Int = HUM_MAX_SECONDS): DecodedAudio? {
    val isRiff = bytes.size >= 12 &&
        bytes[0] == 'R'.code.toByte() &&
        bytes[1] == 'I'.code.toByte() &&
        bytes[2] == 'F'.code.toByte() &&
        bytes[3] == 'F'.code.toByte()
    if (!isRiff) return null
    val decoded = runCatching {
        WavAudioDecoder.decodeToMono16k(bytes, targetSampleRate = HUM_SAMPLE_RATE, maxSeconds = maxSeconds)
    }.getOrNull() ?: return null
    return DecodedAudio(
        samples = decoded.samples,
        originalDurationSeconds = decoded.originalDurationSeconds,
        truncatedAtLimit = decoded.truncated,
    )
}

/** Décode un fichier audio local (`.wav`, `.m4a`, `.aac`) en mono 16 kHz hors fil principal. */
expect suspend fun decodeAudioFileToMono16k(
    file: ImportedFile,
    maxSeconds: Int = HUM_MAX_SECONDS,
): DecodedAudio?
