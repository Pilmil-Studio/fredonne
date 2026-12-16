package fr.fredonne.app

import fr.fredonne.core.music.Durations
import fr.fredonne.core.music.Key
import fr.fredonne.core.music.Measure
import fr.fredonne.core.music.Melody
import fr.fredonne.core.music.Mode
import fr.fredonne.core.music.Note
import fr.fredonne.core.music.Pitch
import fr.fredonne.core.music.Step
import fr.fredonne.core.music.TimeSignature
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ClickTrackTest {

    private fun melody(time: TimeSignature = TimeSignature(4, 4)) = Melody(
        key = Key(Step.C, 0, Mode.MAJOR),
        time = time,
        measures = listOf(
            Measure(
                listOf(
                    Note(Pitch(Step.C, 4), Durations.HALF),
                    Note(Pitch(Step.E, 4), Durations.HALF),
                ),
            ),
        ),
    )

    @Test
    fun `quatre quatre a 120 bpm clique toutes les 500 ms avec accent sur le premier`() {
        val clicks = clickTimesMs(TimeSignature(4, 4), bpm = 120, bars = 1)
        assertEquals(listOf(0L, 500L, 1000L, 1500L), clicks.map { it.first })
        assertEquals(listOf(true, false, false, false), clicks.map { it.second })
    }

    @Test
    fun `trois quatre a 120 bpm donne trois clics par mesure`() {
        val clicks = clickTimesMs(TimeSignature(3, 4), bpm = 120, bars = 2)
        assertEquals(listOf(0L, 500L, 1000L, 1500L, 2000L, 2500L), clicks.map { it.first })
        assertEquals(listOf(true, false, false, true, false, false), clicks.map { it.second })
    }

    @Test
    fun `six huit clique a la noire pointee, le bpm etant a la noire`() {
        val clicks = clickTimesMs(TimeSignature(6, 8), bpm = 120, bars = 2)
        assertEquals(listOf(0L, 750L, 1500L, 2250L), clicks.map { it.first })
        assertEquals(listOf(true, false, true, false), clicks.map { it.second })
    }

    @Test
    fun `deux quatre et zero mesure`() {
        assertEquals(listOf(0L, 500L), clickTimesMs(TimeSignature(2, 4), 120, 1).map { it.first })
        assertTrue(clickTimesMs(TimeSignature(4, 4), 120, 0).isEmpty())
    }

    @Test
    fun `le decompte decale les timings d une mesure et allonge le pcm d autant`() {
        val base = ToneSynthesizer.synthesizeMelody(melody(), bpm = 120)
        val counted = ToneSynthesizer.synthesizeMelody(melody(), bpm = 120, click = ClickOptions(countInBars = 1))
        assertEquals(base.second.map { it.startMs + 2000L }, counted.second.map { it.startMs })
        assertEquals(base.first.size + 2 * ToneSynthesizer.SAMPLE_RATE, counted.first.size)
        assertTrue(counted.first.take(1000).any { it.toInt() != 0 })
    }

    @Test
    fun `le metronome ajoute des clics sans changer la duree ni les timings`() {
        val base = ToneSynthesizer.synthesizeMelody(melody(), bpm = 120)
        val metro = ToneSynthesizer.synthesizeMelody(melody(), bpm = 120, click = ClickOptions(metronome = true))
        assertEquals(base.second, metro.second)
        assertEquals(base.first.size, metro.first.size)
        assertFalse(base.first.contentEquals(metro.first))
    }

    @Test
    fun `options par defaut identiques a l appel sans parametre`() {
        val a = ToneSynthesizer.synthesizeMelody(melody(), bpm = 100)
        val b = ToneSynthesizer.synthesizeMelody(melody(), bpm = 100, click = ClickOptions())
        assertContentEquals(a.first, b.first)
        assertEquals(a.second, b.second)
    }

    @Test
    fun `reglages de lecture persistes avec retrocompatibilite`() {
        val base = EditorState(melody = melody())
        val on = base.toggleCountIn().toggleMetronomeDuringPlayback()
        val back = EditorSessionCodec.decode(EditorSessionCodec.encode(on))
        assertTrue(back.countInBeforePlayback)
        assertTrue(back.metronomeDuringPlayback)

        val off = EditorSessionCodec.decode(EditorSessionCodec.encode(base))
        assertFalse(off.countInBeforePlayback)
        assertFalse(off.metronomeDuringPlayback)

        val legacy = EditorSessionCodec.encode(on).lines().filterNot { it.startsWith("countin") || it.startsWith("metro") }
        val old = EditorSessionCodec.decode(legacy.joinToString("\n"))
        assertFalse(old.countInBeforePlayback)
        assertFalse(old.metronomeDuringPlayback)
    }
}
