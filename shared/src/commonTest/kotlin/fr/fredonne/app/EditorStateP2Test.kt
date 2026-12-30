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

    @Test
    fun `modulation metrique synchronise les deux voix et les clics`() {
        val upper = fr.fredonne.core.music.Melody(
            fr.fredonne.core.music.Key(fr.fredonne.core.music.Step.C, 0, fr.fredonne.core.music.Mode.MAJOR),
            TimeSignature(4, 4),
            listOf(
                fr.fredonne.core.music.Measure(listOf(Note(Pitch(Step.C, 4), Durations.WHOLE))),
                fr.fredonne.core.music.Measure(
                    listOf(Note(Pitch(Step.E, 4), Durations.WHOLE)),
                    metricModulation = MetricModulation.DOTTED_QUARTER_TO_QUARTER,
                ),
            ),
        )
        val lower = fr.fredonne.core.music.Melody(
            upper.key,
            TimeSignature(4, 4),
            listOf(
                fr.fredonne.core.music.Measure(listOf(Note(Pitch(Step.C, 3), Durations.WHOLE))),
                fr.fredonne.core.music.Measure(listOf(Note(Pitch(Step.G, 3), Durations.WHOLE))),
            ),
        )
        val (soloUpper, timingsUpper) = ToneSynthesizer.synthesizeMelody(upper, bpm = 120)
        val (twoVoices, timingsBoth) = ToneSynthesizer.synthesizeTwoVoices(
            upper, lower, bpm = 120, click = ClickOptions(metronome = true),
        )
        // Mesure 1 : 2000 ms (120 BPM) ; mesure 2 modulée à 80 BPM : 3000 ms -> total 5000 ms.
        assertEquals(2000L, timingsUpper[1].startMs)
        assertEquals(2000L, timingsBoth[1].startMs)
        assertEquals(soloUpper.size, twoVoices.size)
    }

    @Test
    fun `synthese accord polyphonique et prolongation accord manuel`() {
        val chordPcm = ToneSynthesizer.synthesizeChord(listOf(60, 64, 67, 71), durationMs = 240, tailMs = 80)
        assertTrue(chordPcm.isNotEmpty())
        assertTrue(chordPcm.any { it != 0.toShort() })

        val manual = fr.fredonne.core.music.Melody(
            fr.fredonne.core.music.Key(fr.fredonne.core.music.Step.C, 0, fr.fredonne.core.music.Mode.MAJOR),
            TimeSignature(4, 4),
            listOf(
                fr.fredonne.core.music.Measure(listOf(Note(Pitch(Step.C, 4), Durations.WHOLE, chordSymbol = "Cmaj7"))),
                fr.fredonne.core.music.Measure(listOf(Note(Pitch(Step.E, 4), Durations.WHOLE))),
            ),
        )
        val (withManual, _) = ToneSynthesizer.synthesizeMelody(manual, bpm = 120, withAccompaniment = true)
        val (without, _) = ToneSynthesizer.synthesizeMelody(manual, bpm = 120, withAccompaniment = false)
        assertTrue(!withManual.contentEquals(without))
    }
}
