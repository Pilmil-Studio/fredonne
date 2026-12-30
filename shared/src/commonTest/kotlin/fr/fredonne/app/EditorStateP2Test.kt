package fr.fredonne.app

import fr.fredonne.core.music.Durations
import fr.fredonne.core.music.Fraction
import fr.fredonne.core.music.MetricModulation
import fr.fredonne.core.music.Note
import fr.fredonne.core.music.Pitch
import fr.fredonne.core.music.Step
import fr.fredonne.core.music.TimeSignature
import fr.fredonne.core.music.Tuplet
import fr.fredonne.core.music.VoiceCrossing
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class EditorStateP2Test {

    @Test
    fun `accompagnement capodastre et harmonisation automatique sont persistes et annulables`() {
        val base = EditorState(melody = EditorState.sampleMelody())
        val harmonized = base.applyAutoHarmonization()
        assertTrue(harmonized.melody.measures.all { m -> m.events.any { it is Note && !it.chordSymbol.isNullOrBlank() } })
        assertTrue(harmonized.undo().melody.measures.all { m -> m.events.none { it is Note && it.chordSymbol != null } })

        val toggled = harmonized.toggleAccompaniment().setCapoFret(2)
        assertTrue(toggled.accompanimentEnabled)
        assertEquals(2, toggled.capoFret)

        val encoded = EditorSessionCodec.encode(toggled, "score_p2")
        val decoded = EditorSessionCodec.decode(encoded)
        assertTrue(decoded.accompanimentEnabled)
        assertEquals(2, decoded.capoFret)
        assertEquals(harmonized.melody.measures[0].events[0], decoded.melody.measures[0].events[0])
    }

    @Test
    fun `metriques irregulieres modulation et tuplets imbriques survivent a la session`() {
        val nested = Tuplet.nested(Tuplet(5, 4), Tuplet(3, 2))
        val mod = MetricModulation.DOTTED_QUARTER_TO_QUARTER.copy(newTimeSignature = TimeSignature(5, 8, listOf(3, 2)))
        val s = EditorState(melody = EditorState.sampleMelody())
            .setTimeSignature(7, 8, listOf(2, 3, 2))
            .setCursor(0, 1)
            .setTupletAtCursor(nested)
            .setMeasureMetricModulation(1, mod)
            .insertMidiNote(67)

        val encoded = EditorSessionCodec.encode(s, "score_metrics")
        val decoded = EditorSessionCodec.decode(encoded)
        assertEquals(listOf(2, 3, 2), decoded.melody.time.grouping)
        assertEquals(nested, decoded.melody.measures[0].events[0].tuplet)
        assertEquals(mod, decoded.melody.measures[1].metricModulation)
        assertTrue(decoded.melody.measures.flatMap { it.events }.any { it is Note && it.pitch.midi == 67 })
    }

    @Test
    fun `resolution de croisement de voix est annulable`() {
        val base = EditorState(melody = EditorState.sampleMelody()).enableLowerVoice()
        val crossing = base.selectVoice(1).setCursor(0, 0).insertNote(Pitch(Step.C, 5))
        assertTrue(crossing.issues.any { it is VoiceCrossing })
        val resolved = crossing.resolveVoiceCrossing(0)
        assertFalse(resolved.issues.any { it is VoiceCrossing })
        val undone = resolved.undo()
        assertTrue(undone.issues.any { it is VoiceCrossing })
    }

    @Test
    fun `export WAV inclut accompagnement quand active`() {
        val solo = EditorState(melody = EditorState.sampleMelody(), accompanimentEnabled = false)
        val accomp = solo.toggleAccompaniment()
        val wavSolo = renderMelodyWav(solo)
        val wavAccomp = renderMelodyWav(accomp)
        assertTrue(wavSolo.size > 44 && wavAccomp.size > 44)
        assertNotNull(wavAccomp)
        assertTrue(!wavSolo.contentEquals(wavAccomp))
    }

    @Test
    fun `toggleAccompaniment et nested tuplet via curseur`() {
        val s = EditorState(melody = EditorState.sampleMelody())
            .setCursor(0, 1)
            .setTupletAtCursor(Tuplet(3, 2))
            .nestTupletAtCursor(Tuplet(5, 4))
        assertEquals(Fraction.of(8, 15), s.noteBeforeCursor?.tuplet?.factor)
        assertEquals(Durations.QUARTER, s.noteBeforeCursor?.written)
    }
}
