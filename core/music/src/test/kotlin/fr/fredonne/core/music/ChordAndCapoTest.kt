package fr.fredonne.core.music

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class ChordAndCapoTest {

    @Test
    fun `parse et validation de chiffrages etendus`() {
        assertTrue(isValidChordSymbol("C"))
        assertTrue(isValidChordSymbol("F#m7b5"))
        assertTrue(isValidChordSymbol("BbMaj7/D"))
        assertTrue(isValidChordSymbol("G7sus4"))
        assertFalse(isValidChordSymbol("H#?"))
        assertFalse(isValidChordSymbol(""))

        val parsed = assertNotNull(parseChordSymbol("G7/B"))
        assertEquals(Step.G, parsed.rootStep)
        assertEquals("7", parsed.quality)
        assertEquals(Step.B, parsed.bassStep)
    }

    @Test
    fun `voicing MIDI et accords diatoniques`() {
        val cmaj7 = assertNotNull(chordSymbolToMidiVoicing("Cmaj7", rootOctave = 4))
        assertEquals(listOf(60, 64, 67, 71), cmaj7)

        val g7OverB = assertNotNull(chordSymbolToMidiVoicing("G7/B", rootOctave = 4))
        assertTrue(g7OverB.first() == 59) // B3 sous G4

        val cMajChords = diatonicChordsForKey(Key(Step.C, 0, Mode.MAJOR))
        assertTrue(cMajChords.containsAll(listOf("C", "Dm", "Em", "F", "G", "G7", "Am")))
    }

    @Test
    fun `capodastre transpose les accords et la tonalite ecrite`() {
        assertEquals("C", applyCapoToChordSymbol("D", capoFret = 2))
        assertEquals("Am7/E", applyCapoToChordSymbol("Bm7/F#", capoFret = 2))
        assertEquals("D", applyCapoToChordSymbol("D", capoFret = 0))
        assertEquals(Key(Step.C, 0, Mode.MAJOR), capoWrittenKey(Key(Step.D, 0, Mode.MAJOR), capoFret = 2))
    }

    @Test
    fun `harmonisation automatique choisit I IV V I cohérents`() {
        val melody = Melody(
            Key(Step.C, 0, Mode.MAJOR),
            TimeSignature(4, 4),
            listOf(
                Measure(listOf(Note(Pitch(Step.C, 4), Durations.HALF), Note(Pitch(Step.E, 4), Durations.HALF))),
                Measure(listOf(Note(Pitch(Step.F, 4), Durations.HALF), Note(Pitch(Step.A, 4), Durations.HALF))),
                Measure(listOf(Note(Pitch(Step.G, 4), Durations.HALF), Note(Pitch(Step.B, 4), Durations.HALF))),
                Measure(listOf(Note(Pitch(Step.C, 5), Durations.WHOLE))),
            ),
        )
        val suggestion = suggestAutoHarmonization(melody)
        assertEquals(4, suggestion.size)
        assertEquals("C", suggestion[0].second)
        assertEquals("F", suggestion[1].second)
        assertTrue(suggestion[2].second in setOf("G", "G7"))
        assertEquals("C", suggestion[3].second)
    }

    @Test
    fun `cle de la voix 2 bascule en cle de Fa sous Do4`() {
        val empty = Melody(Key(Step.C, 0, Mode.MAJOR), TimeSignature(4, 4), emptyList())
        assertEquals(Clef.BASS, Clef.resolveForLowerVoice(empty, null))
        val high = Melody(Key(Step.C, 0, Mode.MAJOR), TimeSignature(4, 4), listOf(Measure(listOf(Note(Pitch(Step.E, 4), Durations.WHOLE)))))
        assertEquals(Clef.TREBLE, Clef.resolveForLowerVoice(high, null))
        val low = Melody(Key(Step.C, 0, Mode.MAJOR), TimeSignature(4, 4), listOf(Measure(listOf(Note(Pitch(Step.G, 2), Durations.WHOLE)))))
        assertEquals(Clef.BASS, Clef.resolveForLowerVoice(low, null))
    }

    @Test
    fun `ABC exporte et reimporte les chiffrages d accords`() {
        val melody = Melody(
            Key(Step.C, 0, Mode.MAJOR),
            TimeSignature(4, 4),
            listOf(
                Measure(
                    listOf(
                        Note(Pitch(Step.C, 4), Durations.HALF, chordSymbol = "C"),
                        Note(Pitch(Step.D, 4), Durations.HALF, chordSymbol = "G7/B"),
                    ),
                ),
            ),
        )
        val abc = AbcCodec.encode(melody)
        assertTrue(abc.contains("\"C\"") && abc.contains("\"G7/B\""))
        val decoded = AbcCodec.decode(abc)
        val notes = decoded.melody.measures.first().events.filterIsInstance<Note>()
        assertEquals("C", notes[0].chordSymbol)
        assertEquals("G7/B", notes[1].chordSymbol)
    }
}
