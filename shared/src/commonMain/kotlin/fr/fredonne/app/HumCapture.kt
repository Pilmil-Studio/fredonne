package fr.fredonne.app

import fr.fredonne.core.music.AudioMelodyTranscriber
import fr.fredonne.core.music.AudioPitchDetector
import fr.fredonne.core.music.Instrument
import fr.fredonne.core.music.Interval
import fr.fredonne.core.music.Key
import fr.fredonne.core.music.Melody
import fr.fredonne.core.music.MelodyTranscriptionStatus
import fr.fredonne.core.music.Note
import fr.fredonne.core.music.TimeSignature
import fr.fredonne.core.music.respellPractical
import fr.fredonne.core.music.transposed
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlin.concurrent.Volatile
import kotlin.math.abs

internal const val HUM_SAMPLE_RATE = 16_000
internal const val MIN_HUM_SAMPLES = 4_000
internal const val MIN_HUM_PEAK = 0.008f

internal sealed interface HumTranscriptionOutcome {
    data object TooShort : HumTranscriptionOutcome
    data object Silent : HumTranscriptionOutcome
    data object Empty : HumTranscriptionOutcome
    /** [candidate] : transcription douteuse, montrée seulement si le musicien le demande. */
    data class Unreliable(val candidate: Melody? = null) : HumTranscriptionOutcome
    data class Success(
        val melody: Melody,
        val noteCount: Int,
        val measureCount: Int,
    ) : HumTranscriptionOutcome
}

internal fun humOutcomeMessage(outcome: HumTranscriptionOutcome): String = when (outcome) {
    HumTranscriptionOutcome.TooShort ->
        "Enregistrement trop court, réessayez."
    HumTranscriptionOutcome.Silent ->
        "Aucun son détecté (silence). Approchez-vous du micro et réessayez."
    HumTranscriptionOutcome.Empty ->
        "Aucune note distincte détectée. Fredonnez plus nettement et réessayez."
    is HumTranscriptionOutcome.Unreliable ->
        "Prise trop bruitée ou peu fiable. Rapprochez-vous du micro dans un endroit calme et réessayez."
    is HumTranscriptionOutcome.Success ->
        "Écoutez la transcription avant de remplacer la portée."
}

internal fun Melody.hasTranscribedNotes(): Boolean =
    measures.any { measure -> measure.events.any { it is Note } }

internal fun Melody.transcribedNoteCount(): Int =
    measures.sumOf { measure -> measure.events.count { it is Note } }

internal fun isHumAudioSilent(samples: FloatArray, minPeak: Float = MIN_HUM_PEAK): Boolean {
    if (samples.isEmpty()) return true
    for (sample in samples) {
        if (sample.isFinite() && abs(sample) >= minPeak) return false
    }
    return true
}

internal fun previewMelodyForDisplay(melody: Melody, instrument: Instrument?): Melody =
    if (instrument == null || instrument.transposition == Interval.UNISON) {
        melody.respellPractical()
    } else {
        melody.transposed(-instrument.transposition).respellPractical()
    }

internal fun transcribeHumSamples(
    samples: FloatArray,
    bpm: Int,
    time: TimeSignature,
    key: Key,
    sampleRate: Int = HUM_SAMPLE_RATE,
): HumTranscriptionOutcome {
    if (samples.size < MIN_HUM_SAMPLES) return HumTranscriptionOutcome.TooShort
    if (isHumAudioSilent(samples)) return HumTranscriptionOutcome.Silent
    val result = AudioMelodyTranscriber(
        AudioPitchDetector(sampleRate = sampleRate),
    ).transcribePcmWithStatus(
        pcm = samples,
        bpm = bpm,
        time = time,
        key = key,
    )
    return when (result.status) {
        MelodyTranscriptionStatus.UNRELIABLE -> HumTranscriptionOutcome.Unreliable(
            result.candidate.takeIf { it.transcribedNoteCount() > 0 },
        )
        MelodyTranscriptionStatus.EMPTY -> HumTranscriptionOutcome.Empty
        MelodyTranscriptionStatus.RELIABLE -> {
            val noteCount = result.melody.transcribedNoteCount()
            if (noteCount == 0) {
                HumTranscriptionOutcome.Empty
            } else {
                HumTranscriptionOutcome.Success(
                    melody = result.melody,
                    noteCount = noteCount,
                    measureCount = result.melody.measures.size,
                )
            }
        }
    }
}

/**
 * Collecte les échantillons du micro sans tampon partagé : le fil audio dépose une copie de chaque
 * bloc dans un canal, et un seul coroutine (hors fil principal) est propriétaire du tampon.
 */
internal class HumCapture(scope: CoroutineScope, maxSamples: Int = HUM_SAMPLE_RATE * 20) {
    private val limit = maxSamples.coerceAtLeast(0)
    private val chunks = Channel<FloatArray>(Channel.UNLIMITED)

    @Volatile
    private var closed = false

    private val result = scope.async(Dispatchers.Default) {
        val buffer = FloatArray(limit)
        var size = 0
        for (chunk in chunks) {
            if (size >= limit) continue
            val n = minOf(chunk.size, limit - size)
            if (n > 0) {
                chunk.copyInto(buffer, destinationOffset = size, endIndex = n)
                size += n
            }
        }
        buffer.copyOf(size)
    }

    /** Appelable depuis n'importe quel fil. La copie évite que le fil audio réutilise le bloc. */
    fun offer(chunk: FloatArray) {
        if (closed || chunk.isEmpty()) return
        chunks.trySend(chunk.copyOf())
    }

    suspend fun finish(): FloatArray {
        closed = true
        chunks.close()
        return result.await()
    }

    fun cancel() {
        closed = true
        chunks.close()
        result.cancel()
    }
}
