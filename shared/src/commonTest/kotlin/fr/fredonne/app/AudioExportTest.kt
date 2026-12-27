package fr.fredonne.app

import fr.fredonne.core.music.Durations
import fr.fredonne.core.music.Measure
import fr.fredonne.core.music.Note
import fr.fredonne.core.music.Pitch
import fr.fredonne.core.music.Rest
import fr.fredonne.core.music.Step
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class AudioExportTest {

    private fun stateOf(vararg events: fr.fredonne.core.music.Event, bpm: Int = 60): EditorState {
        val base = EditorState(melody = EditorState.defaultMelody())
        return base.copy(
            melody = base.melody.copy(measures = listOf(Measure(events.toList()))),
            tempoBpm = bpm,
        )
    }

    private fun quarterNotes(count: Int) =
        Array(count) { Note(Pitch(Step.C, 4, 0), Durations.QUARTER) }

    private fun intLE(wav: ByteArray, pos: Int): Int =
        (wav[pos].toInt() and 0xFF) or
            ((wav[pos + 1].toInt() and 0xFF) shl 8) or
            ((wav[pos + 2].toInt() and 0xFF) shl 16) or
            ((wav[pos + 3].toInt() and 0xFF) shl 24)

    private fun shortLE(wav: ByteArray, pos: Int): Int =
        (wav[pos].toInt() and 0xFF) or (wav[pos + 1].toInt() shl 8)

    @Test
    fun `l'entete est un WAV PCM mono 16 bits 44,1 kHz coherent`() {
        val wav = renderMelodyWav(stateOf(*quarterNotes(4)))

        assertEquals("RIFF", wav.decodeToString(0, 4))
        assertEquals("WAVE", wav.decodeToString(8, 12))
        assertEquals("fmt ", wav.decodeToString(12, 16))
        assertEquals(1, shortLE(wav, 20))
        assertEquals(1, shortLE(wav, 22))
        assertEquals(44_100, intLE(wav, 24))
        assertEquals(16, shortLE(wav, 34))
        assertEquals("data", wav.decodeToString(36, 40))
        assertEquals(wav.size - 44, intLE(wav, 40))
        assertEquals(wav.size - 8, intLE(wav, 4))
    }

    @Test
    fun `la duree suit le tempo et ajoute la queue`() {
        val wav = renderMelodyWav(stateOf(*quarterNotes(4), bpm = 60))
        val seconds = (wav.size - 44) / 2 / 44_100.0

        // 4 noires à 60 bpm = 4 s, plus 1 s de queue et un court silence de fin.
        assertTrue(seconds in 5.0..5.6, "durée $seconds s")
    }

    @Test
    fun `un tempo plus rapide donne un fichier plus court`() {
        val lent = renderMelodyWav(stateOf(*quarterNotes(4), bpm = 60))
        val rapide = renderMelodyWav(stateOf(*quarterNotes(4), bpm = 120))
        assertTrue(rapide.size < lent.size)
    }

    @Test
    fun `la crete reste sous -1 dBFS et le fichier n'est pas muet`() {
        val wav = renderMelodyWav(stateOf(*quarterNotes(4)))
        var peak = 0
        var i = 44
        while (i < wav.size) {
            peak = maxOf(peak, abs(shortLE(wav, i).toShort().toInt()))
            i += 2
        }
        assertTrue(peak > 0, "silence complet")
        assertTrue(peak <= (0.891 * Short.MAX_VALUE).toInt() + 1, "crête $peak")
    }

    @Test
    fun `une melodie sans note est refusee`() {
        assertFailsWith<AudioExportException> {
            renderMelodyWav(stateOf(Rest(Durations.QUARTER)))
        }
        assertFailsWith<AudioExportException> {
            val base = EditorState(melody = EditorState.defaultMelody())
            renderMelodyWav(base.copy(melody = base.melody.copy(measures = emptyList())))
        }
    }

    @Test
    fun `une melodie trop longue est refusee`() {
        val state = stateOf(*quarterNotes(1), bpm = 30)
        val base = state.melody
        val longue = base.copy(measures = List(400) { Measure(quarterNotes(4).toList()) })
        assertFailsWith<AudioExportException> { renderMelodyWav(state.copy(melody = longue)) }
    }

    @Test
    fun `l export wav a deux voix inclut la voix 2 sans saturation`() {
        val base = stateOf(*quarterNotes(4), bpm = 120)
            .enableLowerVoice()
            .selectVoice(1)
            .setCursor(0, 0)
            .insertNote(Pitch(Step.E, 3, 0))
        val wav = renderMelodyWav(base)

        assertEquals("RIFF", wav.decodeToString(0, 4))
        assertEquals("WAVE", wav.decodeToString(8, 12))
        assertEquals(44_100, intLE(wav, 24))
        var peak = 0
        var i = 44
        while (i < wav.size) {
            peak = maxOf(peak, abs(shortLE(wav, i).toShort().toInt()))
            i += 2
        }
        assertTrue(peak > 0, "silence complet")
        assertTrue(peak <= (0.891 * Short.MAX_VALUE).toInt() + 1, "crête $peak")
    }
}
