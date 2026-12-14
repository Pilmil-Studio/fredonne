package fr.fredonne.app

import fr.fredonne.core.music.AudioMelodyTranscriber
import fr.fredonne.core.music.AudioPitchDetector
import fr.fredonne.core.music.Fraction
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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlin.concurrent.Volatile
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.sqrt

internal const val HUM_SAMPLE_RATE = 16_000
internal const val MIN_HUM_SAMPLES = 4_000
internal const val MIN_HUM_PEAK = 0.008f
private const val LIVE_WINDOW = 2048
private const val LIVE_MIN_WINDOW = 1024
private const val LIVE_STEP = HUM_SAMPLE_RATE * 80 / 1000

/** [midi] est null quand la fenêtre n'est pas voisée ; [level] va de 0 à 1 (échelle en dB). */
internal data class HumLiveReading(val midi: Int?, val level: Float)

private val LIVE_NOTE_NAMES =
    arrayOf("Do", "Do♯", "Ré", "Ré♯", "Mi", "Fa", "Fa♯", "Sol", "Sol♯", "La", "La♯", "Si")

private val LIVE_NOTE_NAMES_EN =
    arrayOf("C", "C♯", "D", "D♯", "E", "F", "F♯", "G", "G♯", "A", "A♯", "B")

private val LIVE_NOTE_NAMES_DE =
    arrayOf("C", "C♯", "D", "D♯", "E", "F", "F♯", "G", "G♯", "A", "A♯", "H")

internal fun humLiveNoteLabel(midi: Int): String {
    val names = when (Strings.language) {
        AppLanguage.EN -> LIVE_NOTE_NAMES_EN
        AppLanguage.DE -> LIVE_NOTE_NAMES_DE
        else -> LIVE_NOTE_NAMES
    }
    return "${names[midi.mod(12)]} ${midi.floorDiv(12) - 1}"
}

internal fun humLevelFromRms(rms: Double): Float =
    ((20 * log10(maxOf(rms, 1e-6)) + 60) / 60).coerceIn(0.0, 1.0).toFloat()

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
        tr("Enregistrement trop court, réessayez.", "Recording too short, try again.")
    HumTranscriptionOutcome.Silent ->
        tr("Aucun son détecté (silence). Approchez-vous du micro et réessayez.", "No sound detected (silence). Move closer to the microphone and try again.")
    HumTranscriptionOutcome.Empty ->
        tr("Aucune note distincte détectée. Fredonnez plus nettement et réessayez.", "No distinct note detected. Hum more clearly and try again.")
    is HumTranscriptionOutcome.Unreliable ->
        tr("Prise trop bruitée ou peu fiable. Rapprochez-vous du micro dans un endroit calme et réessayez.", "Recording too noisy or unreliable. Move closer to the microphone in a quiet place and try again.")
    is HumTranscriptionOutcome.Success ->
        tr("Écoutez la transcription avant de remplacer la portée.", "Listen to the transcription before replacing the staff.")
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

internal enum class HumGrid(private val labelFr: String, private val labelEn: String, val duration: Fraction) {
    QUARTER("Noire", "Quarter", Fraction.of(1, 4)),
    EIGHTH("Croche", "Eighth", Fraction.of(1, 8)),
    SIXTEENTH("Double croche", "Sixteenth", Fraction.of(1, 16)),
    ;

    val label: String get() = tr(labelFr, labelEn)
}

internal class HumAnalysis(
    private val initialBpm: Int,
    private val quantize: (HumGrid, Int) -> HumTranscriptionOutcome,
) {
    fun transcribe(grid: HumGrid, bpm: Int = initialBpm): HumTranscriptionOutcome = quantize(grid, bpm)
}

internal fun transcribeHumSamples(
    samples: FloatArray,
    bpm: Int,
    time: TimeSignature,
    key: Key,
    sampleRate: Int = HUM_SAMPLE_RATE,
): HumTranscriptionOutcome =
    analyzeHumSamples(samples, bpm, time, key, sampleRate).transcribe(HumGrid.EIGHTH)

internal fun analyzeHumSamples(
    samples: FloatArray,
    bpm: Int,
    time: TimeSignature,
    key: Key,
    sampleRate: Int = HUM_SAMPLE_RATE,
): HumAnalysis {
    if (samples.size < MIN_HUM_SAMPLES) return HumAnalysis(bpm) { _, _ -> HumTranscriptionOutcome.TooShort }
    if (isHumAudioSilent(samples)) return HumAnalysis(bpm) { _, _ -> HumTranscriptionOutcome.Silent }

    val transcriber = AudioMelodyTranscriber(AudioPitchDetector(sampleRate = sampleRate))
    val estimates = transcriber.estimatePcm(samples)
    return HumAnalysis(bpm) { grid, selectedBpm ->
        val result = transcriber.transcribeEstimatesWithStatus(estimates, selectedBpm, time, key, grid.duration)
        when (result.status) {
            MelodyTranscriptionStatus.UNRELIABLE -> HumTranscriptionOutcome.Unreliable(
                result.candidate.takeIf { it.hasTranscribedNotes() },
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

    private val liveState = MutableStateFlow<HumLiveReading?>(null)

    /** Dernière lecture, calculée dans la coroutine de collecte : `offer` n'attend jamais l'analyse. */
    val live: StateFlow<HumLiveReading?> get() = liveState

    private val result = scope.async(Dispatchers.Default) {
        val buffer = FloatArray(limit)
        var size = 0
        val detector = AudioPitchDetector(sampleRate = HUM_SAMPLE_RATE)
        val ring = FloatArray(LIVE_WINDOW)
        var ringPos = 0
        var ringFilled = 0
        var sinceAnalysis = 0
        for (chunk in chunks) {
            for (sample in chunk) {
                ring[ringPos] = if (sample.isFinite()) sample else 0f
                ringPos = (ringPos + 1) % LIVE_WINDOW
                if (ringFilled < LIVE_WINDOW) ringFilled++
            }
            sinceAnalysis += chunk.size
            if (sinceAnalysis >= LIVE_STEP && ringFilled >= LIVE_MIN_WINDOW) {
                sinceAnalysis = 0
                val start = if (ringFilled < LIVE_WINDOW) 0 else ringPos
                val window = FloatArray(ringFilled) { ring[(start + it) % LIVE_WINDOW] }
                var sumSq = 0.0
                for (v in window) sumSq += v * v
                val estimate = detector.estimate(window)
                liveState.value = HumLiveReading(
                    midi = if (estimate.isVoiced) estimate.nearestMidi else null,
                    level = humLevelFromRms(sqrt(sumSq / window.size)),
                )
            }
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
