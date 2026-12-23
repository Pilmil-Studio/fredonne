package fr.fredonne.core.music

import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PlayAlongTest {

    // 2/4 à 120 BPM : une noire = 500 ms. Do-Ré | Mi-Fa.
    private val melody = Melody(
        key = Key(Step.C, 0, Mode.MAJOR),
        time = TimeSignature(2, 4),
        measures = listOf(
            Measure(listOf(Note(Pitch(Step.C, 4), Durations.QUARTER), Note(Pitch(Step.D, 4), Durations.QUARTER))),
            Measure(listOf(Note(Pitch(Step.E, 4), Durations.QUARTER), Note(Pitch(Step.F, 4), Durations.QUARTER))),
        ),
    )
    private val scorer = PlayAlongScorer(melody, bpm = 120)

    /** Une note jouée de [startMs] avec une fenêtre toutes les 20 ms, arrêtée 80 ms avant la fin. */
    private fun played(midi: Double, startMs: Long, durationMs: Long = 500L): List<TimedEstimate> =
        (startMs..(startMs + durationMs - 80) step 20).map { t ->
            val nearest = midi.roundToInt()
            TimedEstimate(
                t,
                PitchEstimate(
                    frequencyHz = 440.0 * 2.0.pow((midi - 69.0) / 12.0),
                    midiFloat = midi,
                    nearestMidi = nearest,
                    centsOffset = ((midi - nearest) * 100.0).roundToInt(),
                    confidence = 0.9,
                    rms = 0.1,
                ),
            )
        }

    private fun perfect(): List<TimedEstimate> =
        played(60.0, 0) + played(62.0, 500) + played(64.0, 1000) + played(65.0, 1500)

    @Test
    fun `jeu juste donne 100 pour cent et aucune mesure difficile`() {
        val report = scorer.score(perfect())
        assertEquals(4, report.notes.size)
        assertTrue(report.notes.all { it.verdict == PlayAlongVerdict.JUSTE && it.onTime == true })
        assertEquals(100.0, report.justPercent, 1e-9)
        assertTrue(report.hardestMeasures.isEmpty())
        assertNull(report.suggestedLoop())
    }

    @Test
    fun `une note a plus 50 cents est fausse avec son ecart`() {
        val report = scorer.score(
            played(60.0, 0) + played(62.5, 500) + played(64.0, 1000) + played(65.0, 1500),
        )
        val note = report.notes[1]
        assertEquals(PlayAlongVerdict.FAUSSE, note.verdict)
        assertTrue(abs(assertNotNull(note.centsError) - 50.0) < 1e-6)
        assertEquals(75.0, report.justPercent, 1e-9)
        assertEquals(listOf(0), report.hardestMeasures)
    }

    @Test
    fun `une note a plus 20 cents reste juste`() {
        val report = scorer.score(played(60.2, 0) + played(62.0, 500) + played(64.0, 1000) + played(65.0, 1500))
        assertEquals(PlayAlongVerdict.JUSTE, report.notes[0].verdict)
    }

    @Test
    fun `une note non jouee est manquee`() {
        val report = scorer.score(played(60.0, 0) + played(62.0, 500) + played(65.0, 1500))
        val missed = report.notes[2]
        assertEquals(PlayAlongVerdict.MANQUEE, missed.verdict)
        assertNull(missed.centsError)
        assertNull(missed.onsetErrorMs)
        assertEquals(1, report.missedCount)
        assertEquals(PlayAlongVerdict.JUSTE, report.notes[3].verdict)
        assertEquals(listOf(1), report.hardestMeasures)
        assertEquals(PracticeLoop(1, 1, 0.8), report.suggestedLoop())
    }

    @Test
    fun `un retard de 200 ms est mesure et hors tolerance rythmique`() {
        val report = scorer.score(
            played(60.0, 0) + played(62.0, 500) + played(64.0, 1200, 280) + played(65.0, 1500),
        )
        val late = report.notes[2]
        assertEquals(PlayAlongVerdict.JUSTE, late.verdict)
        assertEquals(200L, late.onsetErrorMs)
        assertEquals(false, late.onTime)
        assertEquals(listOf(1), report.hardestMeasures)
    }

    @Test
    fun `une octave erronee est fausse`() {
        val report = scorer.score(played(72.0, 0) + played(62.0, 500) + played(64.0, 1000) + played(65.0, 1500))
        val note = report.notes[0]
        assertEquals(PlayAlongVerdict.FAUSSE, note.verdict)
        assertTrue(abs(assertNotNull(note.centsError) - 1200.0) < 1e-6)
    }

    @Test
    fun `les mesures difficiles sont triees par nombre d erreurs`() {
        val report = scorer.score(played(61.0, 0) + played(62.0, 500) + played(66.0, 1000) + played(67.0, 1500))
        assertEquals(listOf(1, 0), report.hardestMeasures)
    }
}
