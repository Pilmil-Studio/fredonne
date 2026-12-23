package fr.fredonne.app

import fr.fredonne.core.music.Durations
import fr.fredonne.core.music.Instruments
import fr.fredonne.core.music.Key
import fr.fredonne.core.music.Measure
import fr.fredonne.core.music.Melody
import fr.fredonne.core.music.Mode
import fr.fredonne.core.music.Note
import fr.fredonne.core.music.Pitch
import fr.fredonne.core.music.Rest
import fr.fredonne.core.music.Step
import fr.fredonne.core.music.TimeSignature
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame
import kotlin.test.assertTrue

class MovePitchByDegreesTest {

    private fun stateWith(
        pitch: Pitch,
        key: Key = Key(Step.C, 0, Mode.MAJOR),
        instrument: fr.fredonne.core.music.Instrument? = null,
        concert: Boolean = false,
    ) = EditorState(
        melody = Melody(
            key,
            TimeSignature(4, 4),
            listOf(Measure(listOf(Note(pitch, Durations.QUARTER), Rest(Durations.QUARTER)))),
        ),
        instrument = instrument,
        concertPitchView = concert,
    )

    private fun EditorState.pitch(): Pitch = (melody.measures[0].events[0] as Note).pitch

    @Test
    fun monteEtDescendDeDegres() {
        val s = stateWith(Pitch(Step.C, 4))
        assertEquals(Pitch(Step.D, 4), s.movePitchByDegrees(0, 0, 1).pitch())
        assertEquals(Pitch(Step.B, 3), s.movePitchByDegrees(0, 0, -1).pitch())
        assertEquals(Pitch(Step.C, 5), s.movePitchByDegrees(0, 0, 7).pitch())
    }

    @Test
    fun alterationVientDeLArmure() {
        val sol = Key(Step.G, 0, Mode.MAJOR)
        assertEquals(Pitch(Step.F, 4, 1), stateWith(Pitch(Step.E, 4), sol).movePitchByDegrees(0, 0, 1).pitch())
        val fa = Key(Step.F, 0, Mode.MAJOR)
        assertEquals(Pitch(Step.B, 3, -1), stateWith(Pitch(Step.C, 4), fa).movePitchByDegrees(0, 0, -1).pitch())
    }

    @Test
    fun unSeulPasDAnnulation() {
        val s = stateWith(Pitch(Step.C, 4))
        val moved = s.movePitchByDegrees(0, 0, 3)
        assertEquals(1, moved.undoStack.size)
        assertEquals(Pitch(Step.C, 4), moved.undo().pitch())
    }

    @Test
    fun sansEffetSurSilenceOuIndexInvalide() {
        val s = stateWith(Pitch(Step.C, 4))
        assertSame(s, s.movePitchByDegrees(0, 1, 1))
        assertSame(s, s.movePitchByDegrees(0, 5, 1))
        assertSame(s, s.movePitchByDegrees(3, 0, 1))
        assertSame(s, s.movePitchByDegrees(0, 0, 0))
    }

    @Test
    fun clarinetteVueEcrite_ledegreSuitLaPortee() {
        // Si bémol réel = do écrit ; un degré plus haut = ré écrit = do réel.
        val s = stateWith(Pitch(Step.B, 3, -1), instrument = Instruments.CLARINET_BB)
        val moved = s.movePitchByDegrees(0, 0, 1)
        assertEquals(Step.D, moved.displayedMelody.measures[0].events[0].let { (it as Note).pitch.step })
        assertEquals(60, moved.pitch().midi)
        assertTrue(moved.canUndo)
    }

    @Test
    fun clarinetteVueSonsReels_ledegreSuitLesSonsReels() {
        val s = stateWith(Pitch(Step.B, 3, -1), instrument = Instruments.CLARINET_BB, concert = true)
        assertEquals(Pitch(Step.C, 4), s.movePitchByDegrees(0, 0, 1).pitch())
    }
}
