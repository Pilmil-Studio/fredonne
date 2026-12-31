package fr.fredonne.app

import fr.fredonne.core.music.AudioPitchDetector
import fr.fredonne.core.music.Melody
import fr.fredonne.core.music.NoteResult
import fr.fredonne.core.music.PlayAlongVerdict
import fr.fredonne.core.music.TimedEstimate
import kotlin.math.abs
import kotlin.math.roundToInt

private const val PLAY_ALONG_WINDOW = 1024
private const val PLAY_ALONG_STEP = HUM_SAMPLE_RATE * 20 / 1000

/**
 * Découpe [samples] en fenêtres de 64 ms tous les 20 ms et estime la hauteur de chacune.
 * Le premier échantillon est le premier temps ; l'instant d'une estimation est le centre de sa fenêtre.
 */
internal fun estimatePlayAlong(
    samples: FloatArray,
    sampleRate: Int = HUM_SAMPLE_RATE,
    windowSize: Int = PLAY_ALONG_WINDOW,
    stepSize: Int = PLAY_ALONG_STEP,
): List<TimedEstimate> {
    if (samples.size < windowSize || windowSize <= 0 || stepSize <= 0) return emptyList()
    val detector = AudioPitchDetector(sampleRate = sampleRate)
    val result = ArrayList<TimedEstimate>()
    var start = 0
    while (start + windowSize <= samples.size) {
        val window = samples.copyOfRange(start, start + windowSize)
        val centerMs = (start + windowSize / 2) * 1000L / sampleRate
        result.add(TimedEstimate(centerMs, detector.estimate(window)))
        start += stepSize
    }
    return result
}

private fun beatMsOf(bpm: Int): Double = 60_000.0 / bpm.coerceAtLeast(1)

/** Durée de la mélodie au tempo [bpm], en ms (le temps est la noire). */
internal fun playAlongDurationMs(melody: Melody, bpm: Int): Long =
    (melody.measures.sumOf { m -> m.events.sumOf { it.length.toDouble() } } * 4.0 * beatMsOf(bpm)).roundToInt().toLong()

/** Indice de la mesure en cours à l'instant [elapsedMs] (borné à la dernière mesure), -1 s'il n'y a pas de mesure. */
internal fun playAlongMeasureAt(melody: Melody, bpm: Int, elapsedMs: Long): Int {
    if (melody.measures.isEmpty()) return -1
    var end = 0.0
    melody.measures.forEachIndexed { index, m ->
        end += m.events.sumOf { it.length.toDouble() } * 4.0 * beatMsOf(bpm)
        if (elapsedMs < end) return index
    }
    return melody.measures.lastIndex
}

/** Ligne de compte rendu d'une note ; `null` si elle est juste et en place. */
internal fun playAlongNoteLine(note: NoteResult): String? {
    if (note.isClean) return null
    val name = humLiveNoteLabel(note.expectedMidi)
    val pitch = when (note.verdict) {
        PlayAlongVerdict.MANQUEE -> return trf("{0} : manquée", "{0}: missed", name)
        PlayAlongVerdict.FAUSSE -> {
            val cents = note.centsError ?: 0.0
            val rounded = abs(cents).roundToInt()
            if (cents >= 0) {
                trf("trop haut de {0} cents", "{0} cents too high", rounded)
            } else {
                trf("trop bas de {0} cents", "{0} cents too low", rounded)
            }
        }
        PlayAlongVerdict.JUSTE -> null
    }
    val onset = note.onsetErrorMs
    val timing = if (note.onTime == false && onset != null) {
        if (onset > 0) {
            trf("en retard de {0} ms", "{0} ms late", onset)
        } else {
            trf("en avance de {0} ms", "{0} ms early", -onset)
        }
    } else {
        null
    }
    return "$name : " + listOfNotNull(pitch, timing).joinToString(", ")
}
