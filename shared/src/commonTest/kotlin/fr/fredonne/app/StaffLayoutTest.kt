package fr.fredonne.app

import fr.fredonne.core.music.Durations
import fr.fredonne.core.music.Instruments
import fr.fredonne.core.music.Key
import fr.fredonne.core.music.Measure
import fr.fredonne.core.music.Melody
import fr.fredonne.core.music.Mode
import fr.fredonne.core.music.Note
import fr.fredonne.core.music.Pitch
import fr.fredonne.core.music.Step
import fr.fredonne.core.music.TimeSignature
import fr.fredonne.core.music.respellPractical
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class StaffLayoutTest {
    @Test
    fun `la largeur commune est celle de la voix la plus large`() {
        assertEquals(120f, commonMeasureWidth(120f, null))
        assertEquals(150f, commonMeasureWidth(120f, 150f))
        assertEquals(120f, commonMeasureWidth(120f, 90f))
    }

    @Test
    fun `la hauteur de systeme ne grandit qu avec la voix 2`() {
        val upper = StaffBand(above = 30f, below = 40f)
        val lower = StaffBand(above = 20f, below = 35f)
        assertEquals(30f + 40f + 40f, systemHeight(10f, upper, null))
        assertEquals(110f + 20f + 40f + 35f, systemHeight(10f, upper, lower))
        assertEquals(110f, lowerBlockOffset(10f, upper))
    }

    @Test
    fun `la voix 2 affichee suit la transposition de la voix 1`() {
        val melody = Melody(
            Key(Step.C, 0, Mode.MAJOR),
            TimeSignature(4, 4),
            listOf(Measure(listOf(Note(Pitch(Step.C, 4), Durations.WHOLE)))),
        )
        val plain = EditorState(melody = melody)
        assertNull(plain.displayedLowerVoice)

        val state = EditorState(melody = melody, instrument = Instruments.CLARINET_BB).enableLowerVoice()
        val low = state.lowerVoice!!
        assertEquals(state.displayedMelody.key, state.displayedLowerVoice!!.key)

        val concert = state.copy(concertPitchView = true)
        assertEquals(low.respellPractical(), concert.displayedLowerVoice)
    }
}
