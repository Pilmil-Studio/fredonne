package fr.fredonne.core.music

import kotlin.math.abs
import kotlin.math.roundToLong

/** Estimation de hauteur horodatée : [timeMs] est l'instant de la fenêtre, depuis le départ du premier temps. */
data class TimedEstimate(val timeMs: Long, val estimate: PitchEstimate)

enum class PlayAlongVerdict { JUSTE, FAUSSE, MANQUEE }

/**
 * Résultat pour une note attendue.
 *
 * @property centsError Écart de hauteur en cents (positif = trop haut), `null` si [verdict] est [PlayAlongVerdict.MANQUEE].
 * @property onsetErrorMs Début détecté moins début attendu en ms (positif = en retard), `null` si manquée.
 * @property onTime Vrai si [onsetErrorMs] est dans la tolérance rythmique, `null` si manquée.
 */
data class NoteResult(
    val measureIndex: Int,
    val expectedMidi: Int,
    val verdict: PlayAlongVerdict,
    val centsError: Double?,
    val onsetErrorMs: Long?,
    val onTime: Boolean?,
) {
    /** Note sans défaut de hauteur ni de rythme. */
    val isClean: Boolean get() = verdict == PlayAlongVerdict.JUSTE && onTime == true
}

data class PlayAlongReport(
    val notes: List<NoteResult>,
    val measureCount: Int,
    val pitchToleranceCents: Double = 35.0,
) {
    val justCount: Int get() = notes.count { it.verdict == PlayAlongVerdict.JUSTE }
    val wrongCount: Int get() = notes.count { it.verdict == PlayAlongVerdict.FAUSSE }
    val missedCount: Int get() = notes.count { it.verdict == PlayAlongVerdict.MANQUEE }

    /** Nombre de notes effectivement jouées (non manquées) avec écart de hauteur mesuré. */
    val voicedCount: Int get() = notes.count { it.centsError != null }

    /**
     * Écart médian global en cents sur les notes jouées (null s'il y a moins de 3 notes),
     * utile pour distinguer un décalage d'accordage ou de tonique d'erreurs d'intervalles.
     */
    val medianCentsOffset: Double?
        get() {
            val values = notes.mapNotNull { it.centsError }.sorted()
            if (values.size < 3) return null
            return if (values.size % 2 == 1) {
                values[values.size / 2]
            } else {
                (values[values.size / 2 - 1] + values[values.size / 2]) / 2.0
            }
        }

    /** Nombre de notes qui seraient justes une fois [medianCentsOffset] soustrait (diagnostic seul). */
    val driftCorrectedJustCount: Int
        get() {
            val offset = medianCentsOffset ?: return justCount
            return notes.count { it.centsError != null && abs(it.centsError - offset) <= pitchToleranceCents }
        }

    /**
     * Vrai si au moins 3 notes sont jouées, que l'écart médian global est entre [pitchToleranceCents]
     * et [MAX_TUNING_DRIFT_CENTS] (borne haute évitant de confondre une erreur d'un demi-ton à 100 cents
     * avec une dérive d'accordage), que le recentrage améliore réellement le nombre de notes justes,
     * et qu'au moins 75 % des notes jouées ont un écart résiduel cohérent (<= [pitchToleranceCents]).
     */
    val hasSystematicTuningDrift: Boolean
        get() {
            val offset = medianCentsOffset ?: return false
            val voiced = voicedCount
            if (voiced < 3) return false
            val coherentIntervals = 4 * driftCorrectedJustCount >= 3 * voiced
            return abs(offset) in pitchToleranceCents..MAX_TUNING_DRIFT_CENTS &&
                driftCorrectedJustCount > justCount &&
                coherentIntervals
        }

    /** Pourcentage de notes justes en hauteur (0.0 s'il n'y a aucune note). */
    val justPercent: Double
        get() = if (notes.isEmpty()) 0.0 else 100.0 * justCount / notes.size

    /** Indices de mesures ayant au moins une erreur (hauteur, note manquée ou rythme), les plus difficiles d'abord. */
    val hardestMeasures: List<Int>
        get() {
            if (measureCount <= 0) return emptyList()
            val errors = IntArray(measureCount)
            for (n in notes) {
                if (!n.isClean && n.measureIndex in 0 until measureCount) {
                    errors[n.measureIndex]++
                }
            }
            return errors.indices.filter { errors[it] > 0 }
                .sortedWith(compareByDescending<Int> { errors[it] }.thenBy { it })
        }

    /** Boucle de travail sur la mesure la plus difficile, ou `null` si tout est propre. */
    fun suggestedLoop(speedFactor: Double = 0.8): PracticeLoop? =
        hardestMeasures.firstOrNull()?.let { PracticeLoop(it, it, speedFactor) }

    companion object {
        const val MAX_TUNING_DRIFT_CENTS = 80.0
    }
}

/**
 * Compare une mélodie attendue à un flux d'estimations de hauteur.
 *
 * Les hauteurs attendues sont celles de [expected] (sons réels) : le flux doit contenir ce que le micro entend,
 * quel que soit l'instrument. Le temps est la noire ; [bpm] est son tempo.
 *
 * @param pitchToleranceCents Écart maximal pour une note juste.
 * @param rhythmToleranceBeats Écart de début maximal, en temps, pour une note en place.
 * @param startOffsetMs Instant du premier temps dans le flux.
 * @param minConfidence Confiance minimale d'une estimation pour être prise en compte.
 * @param maxGapMs Silence maximal qui ne coupe pas une note jouée.
 * @param splitCents Saut de hauteur qui coupe une note jouée en deux.
 */
class PlayAlongScorer(
    val expected: Melody,
    val bpm: Int,
    val pitchToleranceCents: Double = 35.0,
    val rhythmToleranceBeats: Double = 0.125,
    val startOffsetMs: Long = 0L,
    val minConfidence: Double = 0.5,
    val maxGapMs: Long = 60L,
    val splitCents: Double = 60.0,
) {
    init {
        require(bpm > 0) { "Tempo invalide : $bpm" }
        require(pitchToleranceCents > 0.0) { "Tolérance de justesse invalide : $pitchToleranceCents" }
        require(rhythmToleranceBeats > 0.0) { "Tolérance rythmique invalide : $rhythmToleranceBeats" }
    }

    private class Segment(val startMs: Long) {
        var endMs: Long = startMs
        val midis = ArrayList<Double>()
        var sum = 0.0
        var claimed = false

        val mean: Double get() = sum / midis.size

        val median: Double
            get() {
                val s = midis.sorted()
                return if (s.size % 2 == 1) s[s.size / 2] else (s[s.size / 2 - 1] + s[s.size / 2]) / 2.0
            }

        fun add(timeMs: Long, midi: Double) {
            endMs = timeMs
            midis.add(midi)
            sum += midi
        }
    }

    private fun msOf(length: Fraction): Double = length.toDouble() * 4.0 * 60_000.0 / bpm

    private fun segments(estimates: List<TimedEstimate>): List<Segment> {
        val result = ArrayList<Segment>()
        var current: Segment? = null
        for (t in estimates.sortedBy { it.timeMs }) {
            val e = t.estimate
            val midi = e.midiFloat ?: continue
            if (!e.isVoiced || e.confidence < minConfidence) continue
            val cur = current
            if (cur != null && t.timeMs - cur.endMs <= maxGapMs && abs(midi - cur.mean) * 100.0 <= splitCents) {
                cur.add(t.timeMs, midi)
            } else {
                val next = Segment(t.timeMs)
                next.add(t.timeMs, midi)
                result.add(next)
                current = next
            }
        }
        return result
    }

    fun score(estimates: List<TimedEstimate>): PlayAlongReport {
        val played = segments(estimates)
        val beatMs = msOf(Durations.QUARTER)
        val results = ArrayList<NoteResult>()
        var position = Fraction.of(0)

        expected.measures.forEachIndexed { measureIndex, measure ->
            for (event in measure.events) {
                if (event is Note) {
                    val onset = startOffsetMs + msOf(position)
                    val duration = msOf(event.length)
                    val from = onset - 0.5 * duration
                    val to = onset + 0.75 * duration
                    val match = played
                        .filter { !it.claimed && it.startMs >= from && it.startMs < to }
                        .minByOrNull { abs(it.startMs - onset) }
                    val midi = event.pitch.midi
                    if (match == null) {
                        results.add(NoteResult(measureIndex, midi, PlayAlongVerdict.MANQUEE, null, null, null))
                    } else {
                        match.claimed = true
                        val cents = (match.median - midi) * 100.0
                        val onsetError = (match.startMs - onset).roundToLong()
                        val verdict = if (abs(cents) <= pitchToleranceCents) PlayAlongVerdict.JUSTE else PlayAlongVerdict.FAUSSE
                        val onTime = abs(onsetError) <= rhythmToleranceBeats * beatMs
                        results.add(NoteResult(measureIndex, midi, verdict, cents, onsetError, onTime))
                    }
                }
                position += event.length
            }
        }
        return PlayAlongReport(results, expected.measures.size, pitchToleranceCents)
    }
}
