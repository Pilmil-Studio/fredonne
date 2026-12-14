package fr.fredonne.app

import fr.fredonne.core.music.Instruments
import fr.fredonne.core.music.Key
import fr.fredonne.core.music.Measure
import fr.fredonne.core.music.Melody
import fr.fredonne.core.music.Mode
import fr.fredonne.core.music.Note
import fr.fredonne.core.music.Pitch
import fr.fredonne.core.music.Step
import fr.fredonne.core.music.TimeSignature
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ConcertPitchViewTest {

    private fun emptyState(instrument: fr.fredonne.core.music.Instrument?, concert: Boolean = false) = EditorState(
        melody = Melody(Key(Step.C, 0, Mode.MAJOR), TimeSignature(4, 4), listOf(Measure(emptyList()))),
        instrument = instrument,
        concertPitchView = concert,
    )

    private fun EditorState.firstNote(m: Melody = melody): Note = m.measures.first().events.first() as Note

    @Test
    fun clarinetteVueEcrite_do4DevientSiBemol3Reel() {
        val s = emptyState(Instruments.CLARINET_BB).insertDisplayedNote(Pitch(Step.C, 4))
        assertEquals(Pitch(Step.B, 3, -1), s.firstNote().pitch)
        assertEquals(58, s.firstNote().pitch.midi)
        assertEquals(60, s.firstNote(s.displayedMelody).pitch.midi)
        assertEquals(Step.C, s.firstNote(s.displayedMelody).pitch.step)
    }

    @Test
    fun clarinetteVueEcrite_sonJoueEstLeSonReel() {
        val s = emptyState(Instruments.CLARINET_BB)
        assertEquals(Pitch(Step.B, 3, -1), s.soundingPitchFor(Pitch(Step.C, 4)))
        assertEquals(Pitch(Step.B, 3), s.soundingPitchFor(Pitch(Step.C, 4, 1)))
    }

    @Test
    fun clarinetteVueEcrite_toucheNoireEnTonaliteBemolisee() {
        // La bémol majeur réel = si bémol majeur écrit : la touche ré♯ écrite se lit mi♭, soit ré♭ réel.
        val s = emptyState(Instruments.CLARINET_BB).let {
            it.copy(melody = it.melody.copy(key = Key(Step.A, -1, Mode.MAJOR)))
        }
        assertEquals(Pitch(Step.D, 4, -1), s.soundingPitchFor(Pitch(Step.D, 4, 1)))
    }

    @Test
    fun clarinetteVueSonsReels_do4RestedO4() {
        val s = emptyState(Instruments.CLARINET_BB, concert = true).insertDisplayedNote(Pitch(Step.C, 4))
        assertEquals(Pitch(Step.C, 4), s.firstNote().pitch)
        assertEquals(Pitch(Step.C, 4), s.firstNote(s.displayedMelody).pitch)
    }

    @Test
    fun saxAltoVueEcrite_do4DevientMiBemol3() {
        val s = emptyState(Instruments.SAX_ALTO).insertDisplayedNote(Pitch(Step.C, 4))
        assertEquals(Pitch(Step.E, 3, -1), s.firstNote().pitch)
        assertEquals(60, s.firstNote(s.displayedMelody).pitch.midi)
    }

    @Test
    fun corEnFaVueEcrite_do4DevientFa3() {
        val s = emptyState(Instruments.HORN_F).insertDisplayedNote(Pitch(Step.C, 4))
        assertEquals(Pitch(Step.F, 3), s.firstNote().pitch)
        assertEquals(60, s.firstNote(s.displayedMelody).pitch.midi)
    }

    @Test
    fun sansInstrument_saisieInchangee() {
        val s = emptyState(null).insertDisplayedNote(Pitch(Step.C, 4))
        assertEquals(Pitch(Step.C, 4), s.firstNote().pitch)
        assertFalse(s.isTransposingInstrument)
    }

    @Test
    fun instrumentNonTranspositeur_saisieInchangee() {
        val s = emptyState(Instruments.FLUTE).insertDisplayedNote(Pitch(Step.C, 4))
        assertEquals(Pitch(Step.C, 4), s.firstNote().pitch)
    }

    @Test
    fun bascule_inverseLaVueSansToucherLaMelodie() {
        val s = emptyState(Instruments.CLARINET_BB).insertDisplayedNote(Pitch(Step.C, 4))
        val t = s.toggleConcertPitchView()
        assertTrue(t.concertPitchView)
        assertEquals(s.melody, t.melody)
        assertEquals(Pitch(Step.B, 3, -1), t.firstNote(t.displayedMelody).pitch)
        assertFalse(t.toggleConcertPitchView().concertPitchView)
    }

    @Test
    fun codec_aller_retour_de_la_vue() {
        val s = emptyState(Instruments.CLARINET_BB, concert = true)
        assertTrue(EditorSessionCodec.decode(EditorSessionCodec.encode(s)).concertPitchView)
        val w = emptyState(Instruments.CLARINET_BB)
        assertFalse(EditorSessionCodec.decode(EditorSessionCodec.encode(w)).concertPitchView)
    }

    @Test
    fun codec_ancien_document_sans_champ_donne_vue_ecrite() {
        val text = EditorSessionCodec.encode(emptyState(Instruments.CLARINET_BB, concert = true))
            .split('\n').filterNot { it.startsWith("view\t") }.joinToString("\n")
        assertFalse(EditorSessionCodec.decode(text).concertPitchView)
    }
}
