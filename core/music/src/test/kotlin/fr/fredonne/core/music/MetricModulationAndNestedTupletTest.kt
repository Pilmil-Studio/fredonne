package fr.fredonne.core.music

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class MetricModulationAndNestedTupletTest {

    @Test
    fun `chiffrages irreguliers et groupements personnalises`() {
        val t58 = TimeSignature(5, 8)
        assertEquals(listOf(2, 3), t58.effectiveGrouping)
        val t58Alt = TimeSignature(5, 8, listOf(3, 2))
        assertEquals(listOf(3, 2), t58Alt.effectiveGrouping)
        assertEquals(listOf(2, 2, 3), TimeSignature(7, 8).effectiveGrouping)
        assertEquals(listOf(3, 3, 3, 2), TimeSignature(11, 8).effectiveGrouping)
        assertEquals(listOf(3, 2), TimeSignature(5, 4).effectiveGrouping)
        assertEquals(listOf(4, 3), TimeSignature(7, 4).effectiveGrouping)
        assertFailsWith<IllegalArgumentException> { TimeSignature(7, 8, listOf(3, 3)) }

        val mAlt = Melody(
            Key(Step.C, 0, Mode.MAJOR),
            t58Alt,
            listOf(Measure(List(5) { Note(Pitch(Step.G, 4), Durations.EIGHTH) })),
        )
        assertEquals(listOf(listOf(0, 1, 2), listOf(3, 4)), mAlt.beamGroups(0).map { g -> g.map { it.eventIndex } })

        val beats78 = MetronomeEngine.generateBeats(TimeSignature(7, 8), 140, 1)
        assertEquals(listOf(3, 5), beats78.filter { it.isSubAccent }.map { it.measureBeat })
    }

    @Test
    fun `modulations metriques exactes en Fraction`() {
        val bpm120 = Fraction.of(120)
        assertEquals(Fraction.of(80), MetricModulation.DOTTED_QUARTER_TO_QUARTER.modulatedBpm(bpm120))
        assertEquals(Fraction.of(180), MetricModulation.QUARTER_TO_DOTTED_QUARTER.modulatedBpm(bpm120))
        assertEquals(Fraction.of(150), MetricModulation.TRIPLET_EIGHTH_TO_EIGHTH.modulatedBpm(Fraction.of(100)))
        assertEquals(Fraction.of(60), MetricModulation.HALF_TO_QUARTER.modulatedBpm(bpm120))

        val melody = Melody(
            Key(Step.C, 0, Mode.MAJOR),
            TimeSignature(4, 4),
            listOf(
                Measure(listOf(Note(Pitch(Step.C, 4), Durations.WHOLE))),
                Measure(
                    List(5) { Note(Pitch(Step.D, 4), Durations.QUARTER) },
                    metricModulation = MetricModulation.DOTTED_QUARTER_TO_QUARTER.copy(newTimeSignature = TimeSignature(5, 4)),
                ),
            ),
        )
        assertEquals(TimeSignature(4, 4), melody.effectiveTimeAt(0))
        assertEquals(TimeSignature(5, 4), melody.effectiveTimeAt(1))
        assertEquals(Fraction.of(120), melody.effectiveTempoAt(0, 120))
        assertEquals(Fraction.of(80), melody.effectiveTempoAt(1, 120))
        assertTrue(Verifier.check(melody).isEmpty())
    }

    @Test
    fun `tuplets imbriques calculent la duree exacte et font l aller-retour MusicXML`() {
        val outer = Tuplet(5, 4)
        val inner = Tuplet.nested(outer, Tuplet(3, 2))
        assertEquals(2, inner.depth)
        assertEquals("5:3", inner.displayLabel)
        assertEquals(Fraction.of(8, 15), inner.factor)
        assertEquals(listOf(outer, Tuplet(3, 2, parent = outer)), inner.chainOuterToInner())

        val nestedNote = Note(Pitch(Step.E, 4), Durations.QUARTER, inner)
        assertEquals(Fraction.of(2, 15), nestedNote.length)

        val melody = Melody(
            Key(Step.C, 0, Mode.MAJOR),
            TimeSignature(4, 4),
            listOf(
                Measure(
                    List(3) { nestedNote } +
                        List(3) { Note(Pitch(Step.G, 4), Durations.QUARTER, outer) },
                ),
            ),
        )
        assertTrue(Verifier.check(melody).isEmpty())

        val xml = MusicXmlCodec.export(melody, title = "Tuplets")
        val (reimported, _) = MusicXmlCodec.import(xml)
        val importedFirst = reimported.measures.first().events.first()
        assertEquals(inner, importedFirst.tuplet)
        assertEquals(Fraction.of(2, 15), importedFirst.length)
    }

    @Test
    fun `profondeur maximale de tuplet est bornee`() {
        val t1 = Tuplet(3, 2)
        val t2 = Tuplet.nested(t1, Tuplet(3, 2))
        val t3 = Tuplet.nested(t2, Tuplet(3, 2))
        val t4 = Tuplet.nested(t3, Tuplet(3, 2))
        assertEquals(4, t4.depth)
        assertFailsWith<IllegalArgumentException> { Tuplet.nested(t4, Tuplet(3, 2)) }
    }

    @Test
    fun `export MusicXML ferme chaque tuplet start avec un stop par niveau`() {
        val triplet = Tuplet(3, 2)
        val simple = Melody(
            Key(Step.C, 0, Mode.MAJOR),
            TimeSignature(4, 4),
            listOf(
                Measure(
                    List(3) { Note(Pitch(Step.C, 4), Durations.EIGHTH, triplet) } +
                        List(3) { Note(Pitch(Step.D, 4), Durations.EIGHTH, triplet) },
                ),
            ),
        )
        val xmlSimple = MusicXmlCodec.export(simple, title = "Triolets")
        val notes = Regex("""<note>[\s\S]*?</note>""").findAll(xmlSimple).map { it.value }.toList()
        assertEquals(6, notes.size)
        assertTrue(notes[0].contains("""<tuplet type="start" number="1">"""))
        assertTrue(!notes[1].contains("<tuplet "))
        assertTrue(notes[2].contains("""<tuplet type="stop" number="1"/>"""))
        assertTrue(notes[3].contains("""<tuplet type="start" number="1">"""))
        assertTrue(!notes[4].contains("<tuplet "))
        assertTrue(notes[5].contains("""<tuplet type="stop" number="1"/>"""))

        val outer = Tuplet(5, 4)
        val nested = Tuplet.nested(outer, Tuplet(3, 2))
        val nestedMelody = Melody(
            Key(Step.C, 0, Mode.MAJOR),
            TimeSignature(4, 4),
            listOf(Measure(List(3) { Note(Pitch(Step.E, 4), Durations.QUARTER, nested) } + List(3) { Note(Pitch(Step.G, 4), Durations.QUARTER, outer) })),
        )
        val xmlNested = MusicXmlCodec.export(nestedMelody, title = "Imbrique")
        assertEquals(1, Regex("""<tuplet type="start" number="1">""").findAll(xmlNested).count())
        assertEquals(1, Regex("""<tuplet type="stop" number="1"/>""").findAll(xmlNested).count())
        assertEquals(1, Regex("""<tuplet type="start" number="2">""").findAll(xmlNested).count())
        assertEquals(1, Regex("""<tuplet type="stop" number="2"/>""").findAll(xmlNested).count())
    }

    @Test
    fun `export MIDI emet la modulation metrique meme apres une mesure vide`() {
        val melody = Melody(
            Key(Step.C, 0, Mode.MAJOR),
            TimeSignature(4, 4),
            listOf(
                Measure(listOf(Note(Pitch(Step.C, 4), Durations.WHOLE))),
                Measure(emptyList(), metricModulation = MetricModulation.DOTTED_QUARTER_TO_QUARTER.copy(newTimeSignature = TimeSignature(3, 4))),
                Measure(listOf(Note(Pitch(Step.D, 4), Durations.HALF))),
            ),
        )
        val midi = MidiCodec.export(melody, bpm = 120)
        val tempoMeta = byteArrayOf(0xFF.toByte(), 0x51.toByte(), 0x03.toByte())
        val timeMeta = byteArrayOf(0xFF.toByte(), 0x58.toByte(), 0x04.toByte())
        fun countPattern(hay: ByteArray, needle: ByteArray): Int =
            (0..hay.size - needle.size).count { i -> needle.indices.all { j -> hay[i + j] == needle[j] } }
        assertTrue(countPattern(midi, tempoMeta) >= 2, "Deux événements tempo attendus")
        assertTrue(countPattern(midi, timeMeta) >= 2, "Deux événements chiffrage attendus")
    }
}
