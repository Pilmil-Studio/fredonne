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

/** Rend la mélodie (et la voix 2 si présente) en sons réels, avec timbre, tempo et diapason de l'éditeur. */
internal fun renderMelodyWav(state: EditorState): ByteArray = renderMelodyWav(
    melody = state.melody,
    bpm = state.tempoBpm,
    timbre = ToneSynthesizer.timbreForInstrument(state.instrument),
    referenceA4Hz = state.tunerReferenceA4Hz,
    lowerVoice = state.lowerVoice,
    reverbLevel = state.reverbLevel,
    humanize = state.humanizePlayback,
    withAccompaniment = state.accompanimentEnabled,
)

/**
 * WAV mono 16 bits, 44,1 kHz, avec 1 s de silence final pour la réverbération.
 * @throws AudioExportException si aucune voix ne contient de note ou si la durée dépasse 10 minutes.
 */
internal fun renderMelodyWav(
    melody: Melody,
    bpm: Int,
    timbre: InstrumentTimbre,
    referenceA4Hz: Double,
    lowerVoice: Melody? = null,
    reverbLevel: Float = ToneSynthesizer.DEFAULT_REVERB_MIX,
    humanize: Boolean = false,
    withAccompaniment: Boolean = false,
): ByteArray {
    val upperEvents = melody.measures.flatMap { it.events }
    val lowerEvents = lowerVoice?.measures?.flatMap { it.events }.orEmpty()
    if (upperEvents.none { it is Note } && lowerEvents.none { it is Note }) {
        throw AudioExportException(
            tr("La mélodie ne contient aucune note à exporter", "The melody contains no notes to export"),
        )
    }
    val wholeMs = (4.0 * 60_000.0) / bpm.coerceAtLeast(30)
    val upperMs = upperEvents.sumOf { (it.length.toDouble() * wholeMs).toLong().coerceAtLeast(60) }
    val lowerMs = lowerEvents.sumOf { (it.length.toDouble() * wholeMs).toLong().coerceAtLeast(60) }
    if (maxOf(upperMs, lowerMs) > MAX_AUDIO_EXPORT_MS) {
        throw AudioExportException(
            tr("Mélodie trop longue pour l'export audio (10 minutes au maximum)", "Melody too long for audio export (10 minutes maximum)"),
        )
    }

    val (pcm, _) = if (lowerVoice != null) {
        ToneSynthesizer.synthesizeTwoVoices(
            upper = melody,
            lower = lowerVoice,
            bpm = bpm,
            timbre = timbre,
            referenceA4Hz = referenceA4Hz,
            reverbMix = reverbLevel,
            humanize = humanize,
            withAccompaniment = withAccompaniment,
        )
    } else {
        ToneSynthesizer.synthesizeMelody(
            melody = melody,
            bpm = bpm,
            timbre = timbre,
            referenceA4Hz = referenceA4Hz,
            reverbMix = reverbLevel,
            humanize = humanize,
            withAccompaniment = withAccompaniment,
        )
    }
    val limit = (AUDIO_PEAK_LIMIT * Short.MAX_VALUE).toInt()
    val peak = pcm.maxOfOrNull { abs(it.toInt()) } ?: 0
    val gain = if (peak > limit) limit.toDouble() / peak else 1.0

    val tail = (ToneSynthesizer.SAMPLE_RATE.toLong() * AUDIO_TAIL_MS / 1000).toInt()
    val out = ShortArray(pcm.size + tail)
    for (i in pcm.indices) out[i] = (pcm[i] * gain).roundToInt().toShort()
    return ToneSynthesizer.pcm16ToWav(out)
}
