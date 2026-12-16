package fr.fredonne.app

import fr.fredonne.core.music.Durations
import fr.fredonne.core.music.Key
import fr.fredonne.core.music.Measure
import fr.fredonne.core.music.MeasureTooShort
import fr.fredonne.core.music.Melody
import fr.fredonne.core.music.Mode
import fr.fredonne.core.music.Note
import fr.fredonne.core.music.Pitch
import fr.fredonne.core.music.Rest
import fr.fredonne.core.music.Step
import fr.fredonne.core.music.TimeSignature
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame
import kotlin.test.assertTrue

class EditorStateMeasureCompletionTest {
    private val note = Note(Pitch(Step.C, 4, 0), Durations.QUARTER)

    private fun state(vararg measures: Measure, time: TimeSignature = TimeSignature(4, 4)) =
        EditorState(melody = Melody(Key(Step.C, 0, Mode.MAJOR), time, measures.toList()))

    @Test
    fun `les silences sont ajoutés en une opération sans déplacer un curseur dans une autre mesure`() {
        val before = state(Measure(List(4) { note }), Measure(listOf(note))).setCursor(0, 2)
        val issue = before.issues.filterIsInstance<MeasureTooShort>().single()
        val after = before.completeMeasure(issue, extendLastNote = false)
        assertEquals(listOf(note, Rest(Durations.HALF), Rest(Durations.QUARTER)), after.melody.measures[1].events)
        assertEquals(0, after.cursorMeasure)
        assertEquals(2, after.cursorEventIndex)
        assertEquals(1, after.undoStack.size)
        assertEquals(before.melody, after.undo().melody)
        assertEquals(before.cursorEventIndex, after.undo().cursorEventIndex)
        assertEquals(after.melody, after.undo().redo().melody)
        assertTrue(after.issues.isEmpty())
        assertSame(after, after.completeMeasure(issue, extendLastNote = false))
    }

    @Test
    fun `les réglages de saisie restent actifs après prolongation`() {
        val before = state(Measure(listOf(note)), time = TimeSignature(3, 8))
            .setCursor(0, 1)
            .copy(selectedDuration = Durations.SIXTEENTH, dotted = true)
        val issue = before.issues.filterIsInstance<MeasureTooShort>().single()
        val after = before.completeMeasure(issue, extendLastNote = true)
        assertEquals(note.copy(written = Durations.dotted(note.written)), after.noteBeforeCursor)
        assertEquals(before.selectedDuration, after.selectedDuration)
        assertEquals(before.dotted, after.dotted)
        assertEquals(1, after.undoStack.size)
        assertEquals(before.melody, after.undo().melody)
    }

    @Test
    fun `une levée possible reste modifiable sur demande`() {
        val before = state(Measure(listOf(note)), Measure(emptyList()))
        val issue = before.issues.filterIsInstance<MeasureTooShort>().first()
        val after = before.setCursor(1, 0).insertNote(note.pitch)
        assertTrue(issue in after.issues)
        assertEquals(before.melody.measures.first(), after.melody.measures.first())
        val completed = after.completeMeasure(issue, extendLastNote = false)
        assertTrue(completed.issues.none { it.measure == 0 })
        assertEquals(after.melody, completed.undo().melody)
    }
}
