package fr.fredonne.app

import fr.fredonne.core.music.Durations
import fr.fredonne.core.music.Instruments
import fr.fredonne.core.music.Key
import fr.fredonne.core.music.Measure
import fr.fredonne.core.music.Melody
import fr.fredonne.core.music.Mode
import fr.fredonne.core.music.Note
import fr.fredonne.core.music.OutOfRange
import fr.fredonne.core.music.Pitch
import fr.fredonne.core.music.Step
import fr.fredonne.core.music.TimeSignature
import fr.fredonne.core.music.suggestRangeAdaptation
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class EditorStateRangeAdaptationTest {
    @Test
    fun `le decalage d octave corrige la tessiture en une action annulable sans deplacer le curseur`() {
        val flute = Instruments.byId("flute")!!
        val original = Melody(
            Key(Step.G, 0, Mode.MAJOR),
            TimeSignature(4, 4),
            listOf(
                Measure(
                    listOf(
                        Note(Pitch(Step.G, 3), Durations.HALF),
                        Note(Pitch(Step.B, 3), Durations.HALF),
                    ),
                ),
            ),
        )
        val before = EditorState(
            melody = original,
            instrument = flute,
            tempoBpm = 108,
            selectedDuration = Durations.EIGHTH,
            dotted = true,
            cursorMeasure = 0,
            cursorEventIndex = 1,
        )
        assertTrue(before.issues.any { it is OutOfRange })

        val suggestion = assertNotNull(before.melody.suggestRangeAdaptation(flute))
        assertEquals(1, suggestion.octaveShift)

        val after = before.adaptRangeOctave(suggestion.octaveShift)
        assertEquals(suggestion.adaptedMelody, after.melody)
        assertTrue(after.issues.none { it is OutOfRange })
        assertEquals(1, after.undoStack.size)
        assertEquals(before.cursorMeasure, after.cursorMeasure)
        assertEquals(before.cursorEventIndex, after.cursorEventIndex)
        assertEquals(before.tempoBpm, after.tempoBpm)
        assertEquals(before.selectedDuration, after.selectedDuration)
        assertEquals(before.dotted, after.dotted)
        assertEquals(before.instrument, after.instrument)

        val undone = after.undo()
        assertEquals(before.melody, undone.melody)
        assertEquals(before.cursorEventIndex, undone.cursorEventIndex)
        assertEquals(after.melody, undone.redo().melody)
    }

    @Test
    fun `un decalage nul est sans effet et la voix 2 reste intacte lors de l adaptation de la voix 1`() {
        val flute = Instruments.byId("flute")!!
        val voice1 = Melody(
            Key(Step.C, 0, Mode.MAJOR),
            TimeSignature(4, 4),
            listOf(Measure(listOf(Note(Pitch(Step.C, 3), Durations.WHOLE)))),
        )
        val voice2 = Melody(
            Key(Step.C, 0, Mode.MAJOR),
            TimeSignature(4, 4),
            listOf(Measure(listOf(Note(Pitch(Step.C, 4), Durations.WHOLE)))),
        )
        val before = EditorState(
            melody = voice1,
            lowerVoice = voice2,
            activeVoice = 1,
            instrument = flute,
        )
        assertSame(before, before.adaptRangeOctave(0))

        val after = before.adaptRangeOctave(1)
        assertEquals(Pitch(Step.C, 4), (after.melody.measures.single().events.single() as Note).pitch)
        assertEquals(voice2, after.lowerVoice)
        assertEquals(before.melody, after.undo().melody)
        assertEquals(voice2, after.undo().lowerVoice)
    }
}
