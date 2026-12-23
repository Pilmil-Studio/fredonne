package fr.fredonne.app

import fr.fredonne.core.music.Melody
import fr.fredonne.core.music.Note
import kotlin.math.abs
import kotlin.math.roundToInt

internal const val MAX_AUDIO_EXPORT_MS = 10 * 60_000L
private const val AUDIO_TAIL_MS = 1_000
private const val AUDIO_PEAK_LIMIT = 0.891 // -1 dBFS

/** Erreur d'export audio dont le message est affichable tel quel. */
internal class AudioExportException(message: String) : Exception(message)

/** Rend la mélodie en sons réels, avec le timbre, le tempo et le diapason de l'éditeur. */
internal fun renderMelodyWav(state: EditorState): ByteArray = renderMelodyWav(
    melody = state.melody,
    bpm = state.tempoBpm,
    timbre = ToneSynthesizer.timbreForInstrument(state.instrument),
    referenceA4Hz = state.tunerReferenceA4Hz,
)

/**
 * WAV mono 16 bits, 44,1 kHz, avec 1 s de silence final pour la réverbération.
 * @throws AudioExportException si la mélodie n'a aucune note ou dépasse 10 minutes.
 */
internal fun renderMelodyWav(
    melody: Melody,
    bpm: Int,
    timbre: InstrumentTimbre,
    referenceA4Hz: Double,
): ByteArray {
    val events = melody.measures.flatMap { it.events }
    if (events.none { it is Note }) {
        throw AudioExportException("La mélodie ne contient aucune note à enregistrer")
    }
    val wholeMs = (4.0 * 60_000.0) / bpm.coerceAtLeast(30)
    val totalMs = events.sumOf { (it.length.toDouble() * wholeMs).toLong().coerceAtLeast(60) }
    if (totalMs > MAX_AUDIO_EXPORT_MS) {
        throw AudioExportException("Mélodie trop longue pour l'export audio (10 minutes au maximum)")
    }

    val (pcm, _) = ToneSynthesizer.synthesizeMelody(melody, bpm, timbre, referenceA4Hz)
    val limit = (AUDIO_PEAK_LIMIT * Short.MAX_VALUE).toInt()
    val peak = pcm.maxOfOrNull { abs(it.toInt()) } ?: 0
    val gain = if (peak > limit) limit.toDouble() / peak else 1.0

    val tail = (ToneSynthesizer.SAMPLE_RATE.toLong() * AUDIO_TAIL_MS / 1000).toInt()
    val out = ShortArray(pcm.size + tail)
    for (i in pcm.indices) out[i] = (pcm[i] * gain).roundToInt().toShort()
    return ToneSynthesizer.pcm16ToWav(out)
}
