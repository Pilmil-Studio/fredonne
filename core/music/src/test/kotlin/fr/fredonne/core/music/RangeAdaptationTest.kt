package fr.fredonne.core.music

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RangeAdaptationTest {
    private fun melody(vararg events: Event, key: Key = Key(Step.C, 0, Mode.MAJOR)): Melody =
        Melody(key, TimeSignature(4, 4), listOf(Measure(events.toList())))

    @Test
    fun `aucune proposition quand toutes les notes sont dans la tessiture ou la partition est vide`() {
        val flute = Instruments.byId("flute")!!
        val inRange = melody(
            Note(Pitch(Step.C, 5), Durations.QUARTER),
            Rest(Durations.QUARTER),
            Note(Pitch(Step.G, 5), Durations.HALF),
        )
        assertNull(inRange.suggestRangeAdaptation(flute))
        assertNull(melody().suggestRangeAdaptation(flute))
    }

    @Test
    fun `une phrase trop grave pour la flute est remontee d une octave en conservant ses proprietes`() {
        val flute = Instruments.byId("flute")!! // C4..C7
        val original = melody(
            Note(Pitch(Step.C, 3), Durations.QUARTER, lyric = "do", breathMark = true),
            Note(Pitch(Step.E, 3, -1), Durations.QUARTER),
            Rest(Durations.HALF),
            key = Key(Step.E, -1, Mode.MAJOR),
        )
        val adaptation = assertNotNull(original.suggestRangeAdaptation(flute))
        assertEquals(2, adaptation.tooLowCount)
        assertEquals(0, adaptation.tooHighCount)
        assertEquals(2, adaptation.outOfRangeCount)
        assertEquals(1, adaptation.octaveShift)
        assertEquals(0, adaptation.remainingOutOfRange)
        assertEquals(original.key, adaptation.adaptedMelody.key)
        assertEquals(original.time, adaptation.adaptedMelody.time)

        val adaptedEvents = adaptation.adaptedMelody.measures.single().events
        val firstNote = adaptedEvents[0] as Note
        val secondNote = adaptedEvents[1] as Note
        assertEquals(Pitch(Step.C, 4), firstNote.pitch)
        assertEquals("do", firstNote.lyric)
        assertTrue(firstNote.breathMark)
        assertEquals(Pitch(Step.E, 4, -1), secondNote.pitch)
        assertEquals(Rest(Durations.HALF), adaptedEvents[2])
        assertTrue(Verifier.check(adaptation.adaptedMelody, flute).filterIsInstance<OutOfRange>().isEmpty())
    }

    @Test
    fun `une phrase tres aigue pour un trombone descend de deux octaves`() {
        val trombone = Instruments.byId("trombone")!! // E2..Bb4
        val original = melody(
            Note(Pitch(Step.C, 6), Durations.HALF),
            Note(Pitch(Step.D, 6), Durations.HALF),
        )
        val adaptation = assertNotNull(original.suggestRangeAdaptation(trombone))
        assertEquals(0, adaptation.tooLowCount)
        assertEquals(2, adaptation.tooHighCount)
        assertEquals(-2, adaptation.octaveShift)
        assertEquals(0, adaptation.remainingOutOfRange)
        assertTrue(Verifier.check(adaptation.adaptedMelody, trombone).filterIsInstance<OutOfRange>().isEmpty())
    }

    @Test
    fun `un ambitus plus large que la tessiture et deja centre ne propose aucun decalage inutile`() {
        val soprano = Instruments.byId("voice_soprano")!! // C4..C6 (midi 60..84)
        val original = melody(
            Note(Pitch(Step.C, 3), Durations.EIGHTH), // midi 48 (-12)
            Note(Pitch(Step.C, 4), Durations.EIGHTH), // midi 60 (dans la tessiture)
            Note(Pitch(Step.C, 5), Durations.QUARTER), // midi 72 (dans la tessiture)
            Note(Pitch(Step.C, 6), Durations.QUARTER), // midi 84 (dans la tessiture)
            Note(Pitch(Step.C, 7), Durations.QUARTER), // midi 96 (+12)
        )
        val adaptation = assertNotNull(original.suggestRangeAdaptation(soprano))
        assertEquals(1, adaptation.tooLowCount)
        assertEquals(1, adaptation.tooHighCount)
        assertEquals(0, adaptation.octaveShift)
        assertEquals(2, adaptation.remainingOutOfRange)
        assertEquals(original, adaptation.adaptedMelody)
    }

    @Test
    fun `un ambitus large mais decale propose le decalage qui reduit le nombre de notes hors tessiture`() {
        val trumpet = Instruments.byId("trumpet_bb")!! // E3..Bb5 (midi 52..82)
        val original = melody(
            Note(Pitch(Step.C, 3), Durations.QUARTER), // trop grave (48)
            Note(Pitch(Step.D, 3), Durations.QUARTER), // trop grave (50)
            Note(Pitch(Step.C, 4), Durations.QUARTER), // dans la tessiture (60)
            Note(Pitch(Step.A, 5), Durations.QUARTER), // dans la tessiture (81) -> passerait a 93 a +1 oct
        )
        val adaptation = assertNotNull(original.suggestRangeAdaptation(trumpet))
        assertEquals(2, adaptation.tooLowCount)
        assertEquals(0, adaptation.tooHighCount)
        assertEquals(1, adaptation.octaveShift)
        assertEquals(1, adaptation.remainingOutOfRange)
    }
}
