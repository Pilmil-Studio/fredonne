package fr.fredonne.core.music

import kotlin.test.Test
import kotlin.test.assertEquals

class MidiInputParserTest {

    @Test
    fun `decode NoteOn NoteOff running status et vel 0`() {
        val parser = MidiInputParser()
        val packet = byteArrayOf(
            0x90.toByte(), 60, 100, // NoteOn C4
            64, 90,                  // running status NoteOn E4
            60, 0,                   // running status NoteOn vel=0 -> NoteOff C4
            0x80.toByte(), 64, 0,    // NoteOff E4
        )
        assertEquals(
            listOf(
                MidiInputEvent.NoteOn(0, 60, 100),
                MidiInputEvent.NoteOn(0, 64, 90),
                MidiInputEvent.NoteOff(0, 60),
                MidiInputEvent.NoteOff(0, 64),
            ),
            parser.parse(packet),
        )
    }

    @Test
    fun `ignore realtime intercale et SysEx sans casser le running status`() {
        val parser = MidiInputParser()
        val packet = byteArrayOf(
            0x92.toByte(),
            0xF8.toByte(), // Timing Clock
            67,
            0xFE.toByte(), // Active Sensing
            110,
            0xF0.toByte(), 0x7E, 0x00, 0x01, 0xF7.toByte(), // SysEx
            0xB1.toByte(), 64, 127, // Sustain pedal CC64
        )
        assertEquals(
            listOf(
                MidiInputEvent.NoteOn(2, 67, 110),
                MidiInputEvent.ControlChange(1, 64, 127),
            ),
            parser.parse(packet),
        )
    }
}
