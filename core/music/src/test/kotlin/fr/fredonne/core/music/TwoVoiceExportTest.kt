package fr.fredonne.core.music

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TwoVoiceExportTest {

    private val q = Durations.QUARTER

    private fun voice(step: Step, octave: Int, measures: Int = 2) = Melody(
        key = Key(Step.G, 0, Mode.MAJOR),
        time = TimeSignature(4, 4),
        measures = List(measures) { Measure(List(4) { Note(Pitch(step, octave), q) }) },
    )

    @Test
    fun `MusicXML a deux voix ecrit deux parties et les relit comme voix 1 et 2`() {
        val upper = voice(Step.D, 5)
        val lower = voice(Step.G, 3)
        val xml = MusicXmlCodec.export(upper, lowerVoice = lower)
        assertTrue(xml.contains("""<part id="P1">""") && xml.contains("""<part id="P2">"""))
        val back = MusicXmlCodec.importScore(xml)
        assertEquals(upper.measures, back.melody.measures)
        assertEquals(lower.measures, back.lowerVoice?.measures)
        assertEquals(upper.key, back.lowerVoice?.key)
    }

    @Test
    fun `MusicXML a deux voix avec instrument transpositeur relit les sons reels`() {
        val upper = voice(Step.D, 5)
        val lower = voice(Step.G, 3)
        val xml = MusicXmlCodec.export(upper, Instruments.CLARINET_BB, lowerVoice = lower)
        val back = MusicXmlCodec.importScore(xml)
        assertEquals(Instruments.CLARINET_BB, back.instrument)
        assertEquals(upper.measures, back.melody.measures)
        assertEquals(lower.measures, back.lowerVoice?.measures)
    }

    @Test
    fun `MusicXML sans voix 2 est identique et import reste a une voix`() {
        val upper = voice(Step.D, 5)
        val xml = MusicXmlCodec.export(upper)
        assertEquals(xml, MusicXmlCodec.export(upper, lowerVoice = null))
        assertNull(MusicXmlCodec.importScore(xml).lowerVoice)
        assertEquals(upper.measures, MusicXmlCodec.import(xml).first.measures)
    }

    @Test
    fun `deux parties de longueurs differentes restent lues comme avant`() {
        val xml = MusicXmlCodec.export(voice(Step.D, 5, 2), lowerVoice = voice(Step.G, 3, 1))
        assertNull(MusicXmlCodec.importScore(xml).lowerVoice)
    }

    @Test
    fun `MIDI a deux voix est en format 1 et celui a une voix reste en format 0`() {
        val single = MidiCodec.export(voice(Step.D, 5))
        assertEquals(0, single[9].toInt())
        assertEquals(1, single[11].toInt())
        val both = MidiCodec.export(voice(Step.D, 5), lowerVoice = voice(Step.G, 3))
        assertEquals(1, both[9].toInt())
        assertEquals(2, both[11].toInt())
        // La premiere piste est identique a celle du fichier a une voix.
        assertEquals(single.drop(14), both.drop(14).take(single.size - 14))
        assertTrue(both.size > single.size)
    }
}
