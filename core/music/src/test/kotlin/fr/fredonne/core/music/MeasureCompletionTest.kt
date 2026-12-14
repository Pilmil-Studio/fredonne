package fr.fredonne.core.music

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class MeasureCompletionTest {
    private val note = Note(Pitch(Step.C, 4, 0), Durations.QUARTER, lyric = "la", breathMark = true)

    private fun melody(vararg measures: Measure, time: TimeSignature = TimeSignature(4, 4)) =
        Melody(Key(Step.C, 0, Mode.MAJOR), time, measures.toList())

    @Test
    fun `les silences comblent exactement la mesure`() {
        val completion = assertNotNull(melody(Measure(listOf(note))).measureCompletion(0))
        assertEquals(Fraction.of(3, 4), completion.missing)
        assertEquals(listOf(Rest(Durations.HALF), Rest(Durations.QUARTER)), completion.appendedRests)
    }

    @Test
    fun `la dernière note peut être pointée en conservant ses propriétés`() {
        val score = melody(Measure(listOf(note)), time = TimeSignature(3, 8))
        val completion = assertNotNull(score.measureCompletion(0))
        assertEquals(note.copy(written = Durations.dotted(note.written)), completion.extendedLastNote)
    }

    @Test
    fun `une durée non représentable ou un silence final empêche la prolongation`() {
        val score = melody(Measure(listOf(note, note, note)), time = TimeSignature(15, 16))
        assertNull(assertNotNull(score.measureCompletion(0)).extendedLastNote)
        val scoreWithRest = melody(Measure(listOf(note, Rest(note.written))))
        assertNull(assertNotNull(scoreWithRest.measureCompletion(0)).extendedLastNote)
    }

    @Test
    fun `la levée est préservée et une mesure pleine ou trop longue reste inchangée`() {
        val score = melody(Measure(listOf(note)), Measure(List(4) { note }), Measure(List(5) { note }))
        assertEquals(Fraction.of(3, 4), score.measureCompletion(0)?.missing)
        for (index in listOf(-1, 1, 2, 3)) assertNull(score.measureCompletion(index))
    }

    @Test
    fun `un chiffrage démesuré ne déclenche pas la création de silences`() {
        val score = melody(Measure(emptyList()), time = TimeSignature(1_000_000, 4))
        assertNull(assertNotNull(score.measureCompletion(0)).appendedRests)
    }

    @Test
    fun `les silences comptent la durée réelle du triolet sans prolonger sa dernière note`() {
        val tripletNote = note.copy(written = Durations.EIGHTH, tuplet = Tuplet(3, 2))
        val score = melody(Measure(List(3) { tripletNote }))
        val completion = assertNotNull(score.measureCompletion(0))
        assertEquals(Fraction.of(3, 4), completion.missing)
        assertEquals(completion.missing, completion.appendedRests?.fold(Fraction.ZERO) { sum, rest ->
            sum + rest.length
        })
        assertNull(completion.extendedLastNote)

        val partialTriplet = assertNotNull(melody(Measure(listOf(tripletNote))).measureCompletion(0))
        assertEquals(Fraction.of(11, 12), partialTriplet.missing)
        assertNull(partialTriplet.appendedRests)
        assertNull(partialTriplet.extendedLastNote)
    }
}
