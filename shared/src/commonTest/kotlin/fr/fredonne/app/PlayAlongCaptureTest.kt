package fr.fredonne.app

import fr.fredonne.core.music.Durations
import fr.fredonne.core.music.Key
import fr.fredonne.core.music.Measure
import fr.fredonne.core.music.Melody
import fr.fredonne.core.music.Mode
import fr.fredonne.core.music.Note
import fr.fredonne.core.music.NoteResult
import fr.fredonne.core.music.Pitch
import fr.fredonne.core.music.PlayAlongScorer
import fr.fredonne.core.music.PlayAlongVerdict
import fr.fredonne.core.music.Step
import fr.fredonne.core.music.TimeSignature
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PlayAlongCaptureTest {

    private fun sine(hz: Double, ms: Int, amplitude: Double = 0.5): FloatArray =
        FloatArray(HUM_SAMPLE_RATE * ms / 1000) { i ->
            (amplitude * sin(2.0 * PI * hz * i / HUM_SAMPLE_RATE)).toFloat()
        }

    // 2/4 à 120 BPM : deux noires, 1 s en tout.
    private val melody = Melody(
        key = Key(Step.C, 0, Mode.MAJOR),
        time = TimeSignature(2, 4),
        measures = listOf(
            Measure(listOf(Note(Pitch(Step.A, 4), Durations.QUARTER), Note(Pitch(Step.A, 4), Durations.QUARTER))),
            Measure(listOf(Note(Pitch(Step.A, 4), Durations.QUARTER), Note(Pitch(Step.A, 4), Durations.QUARTER))),
        ),
    )

    @Test
    fun `un sinus de 440 Hz donne des estimations La 4 horodatees au centre des fenetres`() {
        val estimates = estimatePlayAlong(sine(440.0, 1000))
        assertTrue(estimates.isNotEmpty())
        assertEquals(32L, estimates.first().timeMs)
        assertTrue(estimates.zipWithNext().all { (a, b) -> b.timeMs - a.timeMs == 20L })
        val voiced = estimates.filter { it.estimate.isVoiced }
        assertTrue(voiced.size > estimates.size * 9 / 10)
        assertTrue(voiced.all { abs(it.estimate.midiFloat!! - 69.0) < 0.3 })
    }

    @Test
    fun `le silence et les enregistrements trop courts ne donnent rien de voise`() {
        assertTrue(estimatePlayAlong(FloatArray(10)).isEmpty())
        assertTrue(estimatePlayAlong(FloatArray(HUM_SAMPLE_RATE)).none { it.estimate.isVoiced })
    }

    @Test
    fun `un sinus juste est note 100 pour cent par le moteur`() {
        val report = PlayAlongScorer(melody, bpm = 120).score(estimatePlayAlong(sine(440.0, 2000)))
        assertEquals(4, report.notes.size)
        assertTrue(report.notes.first().verdict == PlayAlongVerdict.JUSTE)
    }

    @Test
    fun `un sinus un demi-ton trop haut est faux`() {
        val report = PlayAlongScorer(melody, bpm = 120).score(estimatePlayAlong(sine(466.16, 2000)))
        assertEquals(PlayAlongVerdict.FAUSSE, report.notes.first().verdict)
    }

    @Test
    fun `duree et mesure courante suivent le tempo`() {
        assertEquals(2000L, playAlongDurationMs(melody, 120))
        assertEquals(0, playAlongMeasureAt(melody, 120, 0))
        assertEquals(0, playAlongMeasureAt(melody, 120, 999))
        assertEquals(1, playAlongMeasureAt(melody, 120, 1000))
        assertEquals(1, playAlongMeasureAt(melody, 120, 9000))
    }

    @Test
    fun `lignes de compte rendu`() {
        val wrong = NoteResult(0, 69, PlayAlongVerdict.FAUSSE, 42.0, 150L, false)
        assertEquals("La 4 : trop haut de 42 cents, en retard de 150 ms", playAlongNoteLine(wrong))
        val low = NoteResult(0, 69, PlayAlongVerdict.JUSTE, -10.0, -90L, false)
        assertEquals("La 4 : en avance de 90 ms", playAlongNoteLine(low))
        assertEquals("La 4 : manquée", playAlongNoteLine(NoteResult(0, 69, PlayAlongVerdict.MANQUEE, null, null, null)))
        assertNull(playAlongNoteLine(NoteResult(0, 69, PlayAlongVerdict.JUSTE, 3.0, 5L, true)))
    }
}
