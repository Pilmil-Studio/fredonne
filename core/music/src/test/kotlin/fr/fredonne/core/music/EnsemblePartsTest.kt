package fr.fredonne.core.music

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class EnsemblePartsTest {

    private val q = Durations.QUARTER

    private fun melodyOf(vararg pitches: Pitch) = Melody(
        Key(Step.C, 0, Mode.MAJOR),
        TimeSignature(4, 4),
        listOf(Measure(pitches.map { Note(it, q) })),
    )

    private fun midis(m: Melody) = m.measures.flatMap { it.events }.filterIsInstance<Note>().map { it.pitch.midi }

    @Test
    fun `la reference en sons reels vient en premier et reste inchangee`() {
        val melody = melodyOf(Pitch(Step.C, 5), Pitch(Step.E, 5), Pitch(Step.G, 5), Pitch(Step.C, 5))
        val parts = ensembleParts(melody, listOf(Instruments.FLUTE))
        assertNull(parts[0].instrument)
        assertEquals(0, parts[0].octaveShift)
        assertEquals(melody, parts[0].melody)
        assertEquals(2, parts.size)
    }

    @Test
    fun `une melodie dans le registre n est pas decalee`() {
        val melody = melodyOf(Pitch(Step.C, 5), Pitch(Step.E, 5), Pitch(Step.G, 5), Pitch(Step.C, 5))
        val instruments = listOf(Instruments.FLUTE, Instruments.CLARINET_BB, Instruments.SAX_ALTO)
        val parts = ensembleParts(melody, instruments).drop(1)
        assertEquals(instruments, parts.map { it.instrument })
        assertTrue(parts.all { it.octaveShift == 0 && it.melody == melody })
    }

    @Test
    fun `une melodie trop grave est montee de la plus petite octave utile`() {
        val melody = melodyOf(Pitch(Step.C, 3), Pitch(Step.E, 3), Pitch(Step.G, 3), Pitch(Step.C, 3))
        val part = ensembleParts(melody, listOf(Instruments.FLUTE))[1]
        assertEquals(1, part.octaveShift)
        assertEquals(midis(melody).map { it + 12 }, midis(part.melody))
        assertTrue(midis(part.melody).min() >= Instruments.FLUTE.soundingLow.midi)
    }

    @Test
    fun `une melodie trop aigue est descendue et garde sa hauteur relative`() {
        val melody = melodyOf(Pitch(Step.C, 7), Pitch(Step.E, 7), Pitch(Step.D, 7), Pitch(Step.G, 6))
        val part = ensembleParts(melody, listOf(Instruments.TRUMPET_BB))[1]
        assertEquals(-2, part.octaveShift)
        val before = midis(melody)
        val after = midis(part.melody)
        assertEquals(before.map { it - 24 }, after)
        assertTrue(after.max() <= Instruments.TRUMPET_BB.soundingHigh.midi)
        assertTrue(after.min() >= Instruments.TRUMPET_BB.soundingLow.midi)
    }

    @Test
    fun `la transposition ecrite reste celle de l instrument`() {
        val melody = melodyOf(Pitch(Step.C, 3), Pitch(Step.D, 3))
        val part = ensembleParts(melody, listOf(Instruments.CLARINET_BB))[1]
        assertEquals(Interval(-1, -2), part.instrument?.transposition)
        val written = part.melody.transposed(-part.instrument!!.transposition)
        assertEquals(midis(part.melody).map { it + 2 }, midis(written))
    }
}
