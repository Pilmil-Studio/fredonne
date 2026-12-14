package fr.fredonne.app

import fr.fredonne.core.music.Durations
import fr.fredonne.core.music.Key
import fr.fredonne.core.music.Measure
import fr.fredonne.core.music.Melody
import fr.fredonne.core.music.Mode
import fr.fredonne.core.music.Note
import fr.fredonne.core.music.Pitch
import fr.fredonne.core.music.Rest
import fr.fredonne.core.music.Step
import fr.fredonne.core.music.TimeSignature
import fr.fredonne.core.music.VoiceCrossing
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class EditorStateTwoVoicesTest {
    private val c4 = Pitch(Step.C, 4, 0)
    private val e4 = Pitch(Step.E, 4, 0)
    private val g3 = Pitch(Step.G, 3, 0)

    private fun twoMeasures() = EditorState(
        melody = Melody(
            Key(Step.C, 0, Mode.MAJOR),
            TimeSignature(4, 4),
            listOf(Measure(List(4) { Note(c4, Durations.QUARTER) }), Measure(emptyList())),
        ),
    )

    @Test
    fun `activer la voix 2 crée des mesures de silences alignées et reste annulable`() {
        val on = twoMeasures().enableLowerVoice()
        val lower = assertNotNull(on.lowerVoice)
        assertEquals(2, lower.measures.size)
        assertEquals(listOf(Rest(Durations.WHOLE)), lower.measures[0].events)
        assertEquals(0, on.activeVoice)
        assertTrue(on.lowerVoiceIssues.isEmpty())
        assertNull(on.undo().lowerVoice)
        assertEquals(lower, on.undo().redo().lowerVoice)
        assertSame(on, on.enableLowerVoice())
    }

    @Test
    fun `retirer la voix 2 est annulable`() {
        val on = twoMeasures().enableLowerVoice().selectVoice(1)
        val off = on.disableLowerVoice()
        assertNull(off.lowerVoice)
        assertEquals(0, off.activeVoice)
        assertEquals(on.lowerVoice, off.undo().lowerVoice)
    }

    @Test
    fun `éditer la voix 2 ne touche pas la voix 1 et inversement`() {
        val start = twoMeasures().enableLowerVoice()
        val upperBefore = start.melody
        val lowerBefore = start.lowerVoice!!

        val onLower = start.selectVoice(1).setCursor(1, 0).insertNote(g3)
        assertEquals(upperBefore, onLower.melody)
        assertEquals(listOf(Note(g3, Durations.QUARTER), Rest(Durations.dotted(Durations.HALF))), onLower.lowerVoice!!.measures[1].events)
        assertEquals(lowerBefore.measures[0], onLower.lowerVoice!!.measures[0])
        assertEquals(1, onLower.activeVoice)
        assertEquals(1, onLower.cursorMeasure)
        assertEquals(1, onLower.cursorEventIndex)

        val onUpper = onLower.selectVoice(0).setCursor(1, 0).insertNote(e4)
        assertEquals(onLower.lowerVoice, onUpper.lowerVoice)
        assertEquals(listOf(Note(e4, Durations.QUARTER)), onUpper.melody.measures[1].events)
    }

    @Test
    fun `annuler et rétablir une saisie de la voix 2 restaurent les deux voix`() {
        val start = twoMeasures().enableLowerVoice().selectVoice(1).setCursor(1, 0)
        val edited = start.insertNote(g3)
        val undone = edited.undo()
        assertEquals(start.melody, undone.melody)
        assertEquals(start.lowerVoice, undone.lowerVoice)
        val redone = undone.redo()
        assertEquals(edited.melody, redone.melody)
        assertEquals(edited.lowerVoice, redone.lowerVoice)
    }

    @Test
    fun `annuler une saisie de la voix 1 garde la voix 2`() {
        val start = twoMeasures().enableLowerVoice().setCursor(1, 0)
        val lower = start.selectVoice(1).setCursor(1, 0).insertNote(g3).selectVoice(0).setCursor(1, 0)
        val undone = lower.insertNote(e4).undo()
        assertEquals(lower.lowerVoice, undone.lowerVoice)
        assertEquals(lower.melody, undone.melody)
    }

    @Test
    fun `ajouter une mesure dans une voix ajoute des silences dans l autre`() {
        val s = twoMeasures().enableLowerVoice()
        val fromLower = s.selectVoice(1).addMeasure()
        assertEquals(3, fromLower.lowerVoice!!.measures.size)
        assertEquals(3, fromLower.melody.measures.size)
        val fromUpper = s.addMeasure()
        assertEquals(3, fromUpper.lowerVoice!!.measures.size)
        assertEquals(listOf(Rest(Durations.WHOLE)), fromUpper.lowerVoice!!.measures[2].events)
    }

    @Test
    fun `la tonalité et le chiffrage s appliquent aux deux voix`() {
        val s = twoMeasures().enableLowerVoice().setKey(Key(Step.G, 0, Mode.MAJOR))
        assertEquals(s.melody.key, s.lowerVoice!!.key)
        val t = s.setTimeSignature(3, 4)
        assertEquals(TimeSignature(3, 4), t.lowerVoice!!.time)
    }

    @Test
    fun `les problèmes verticaux apparaissent avec la voix 2 et pas les siens`() {
        val s = twoMeasures().enableLowerVoice()
        val above = Pitch(Step.A, 4, 0)
        val crossing = s.copy(
            lowerVoice = s.lowerVoice!!.copy(
                measures = listOf(Measure(List(4) { Note(above, Durations.QUARTER) }), s.lowerVoice!!.measures[1]),
            ),
        )
        assertTrue(crossing.issues.any { it is VoiceCrossing })
        assertTrue(s.issues.none { it is VoiceCrossing })
        // Mesure 2 de la voix 1 : vide donc trop courte, une seule fois comme avec une voix.
        assertEquals(twoMeasures().issues, s.issues)
    }

    @Test
    fun `une voix incomplète est signalée à part`() {
        val s = twoMeasures().enableLowerVoice().selectVoice(1)
        assertTrue(s.lowerVoiceIssues.isEmpty())
        val shorter = s.setCursor(0, 1).deleteAtCursor()
        assertEquals(1, shorter.lowerVoiceIssues.size)
        assertEquals(twoMeasures().issues, shorter.issues)
    }

    @Test
    fun `une mesure vide n est retirée que si l autre voix n y a pas de note`() {
        val s = twoMeasures().enableLowerVoice()
        val kept = s.copy(
            lowerVoice = s.lowerVoice!!.copy(
                measures = listOf(s.lowerVoice!!.measures[0], Measure(listOf(Note(g3, Durations.QUARTER)))),
            ),
        )
        // Voix 1 : mesure 2 vide, mais la voix 2 y porte une note.
        val onUpper = kept.setCursor(1, 0).deleteAtCursor()
        assertEquals(2, onUpper.melody.measures.size)
        assertEquals(2, onUpper.lowerVoice!!.measures.size)
        // Sans note de l'autre côté, la mesure disparaît des deux voix.
        val removed = s.setCursor(1, 0).deleteAtCursor()
        assertEquals(1, removed.melody.measures.size)
        assertEquals(1, removed.lowerVoice!!.measures.size)
    }

    @Test
    fun `remplacer la mélodie retire la voix 2 et l annulation la rend`() {
        val s = twoMeasures().enableLowerVoice().selectVoice(1)
        val sample = s.loadSampleMelody()
        assertNull(sample.lowerVoice)
        assertEquals(0, sample.activeVoice)
        assertEquals(s.lowerVoice, sample.undo().lowerVoice)
        assertNull(s.clearAll().lowerVoice)
    }

    @Test
    fun `sans voix 2 le comportement reste celui d une voix`() {
        val s = twoMeasures()
        assertSame(s, s.selectVoice(1))
        assertSame(s, s.disableLowerVoice())
        assertNull(s.insertNote(g3).lowerVoice)
        assertNull(s.insertNote(g3).undo().lowerVoice)
        assertTrue(s.playbackLowerVoice == null)
    }

    @Test
    fun `le contenu compare tient compte de la voix 2`() {
        val s = twoMeasures()
        assertTrue(s.hasSameContentAs(s.copy(cursorMeasure = 1)))
        assertTrue(!s.hasSameContentAs(s.enableLowerVoice()))
    }

    @Test
    fun `le mélange de deux voix garde les timings de la voix 1 et ne dépasse pas la plage`() {
        val upper = twoMeasures().melody
        val lower = twoMeasures().enableLowerVoice().lowerVoice!!
        val solo = ToneSynthesizer.synthesizeMelody(upper, 120)
        val both = ToneSynthesizer.synthesizeTwoVoices(upper, lower, 120)
        assertEquals(solo.second, both.second)
        assertTrue(both.first.size >= solo.first.size)
    }

    private fun lowerAt(s: EditorState, measure: Int, event: Int) =
        s.enableLowerVoice().selectVoice(1).setCursor(measure, event)

    @Test
    fun `une note de la voix 2 remplace le silence sous le curseur et découpe le reste`() {
        val s = lowerAt(twoMeasures(), 0, 0).insertNote(g3)
        assertEquals(
            listOf(Note(g3, Durations.QUARTER), Rest(Durations.dotted(Durations.HALF))),
            s.lowerVoice!!.measures[0].events,
        )
        assertEquals(1, s.cursorEventIndex)
        assertTrue(s.lowerVoiceIssues.isEmpty())
        // La note suivante consomme le silence restant et découpe encore.
        val t = s.insertNote(g3)
        assertEquals(
            listOf(Note(g3, Durations.QUARTER), Note(g3, Durations.QUARTER), Rest(Durations.HALF)),
            t.lowerVoice!!.measures[0].events,
        )
        assertTrue(t.lowerVoiceIssues.isEmpty())
    }

    @Test
    fun `une note plus longue que le silence consomme les silences suivants`() {
        val base = lowerAt(twoMeasures(), 0, 0)
        val split = base.copy(
            lowerVoice = base.lowerVoice!!.copy(
                measures = listOf(
                    Measure(List(4) { Rest(Durations.QUARTER) }),
                    base.lowerVoice!!.measures[1],
                ),
            ),
        )
        val s = split.setDuration(Durations.HALF).insertNote(g3)
        assertEquals(
            listOf(Note(g3, Durations.HALF), Rest(Durations.QUARTER), Rest(Durations.QUARTER)),
            s.lowerVoice!!.measures[0].events,
        )
        assertEquals(base.melody, s.melody)
    }

    @Test
    fun `la voix 1 continue d insérer sans consommer de silence`() {
        val s = EditorState().insertRest().setCursor(0, 0).insertNote(c4)
        assertEquals(listOf(Note(c4, Durations.QUARTER), Rest(Durations.QUARTER)), s.melody.measures[0].events)
    }

    @Test
    fun `le MusicXML à deux voix fait l aller-retour`() {
        val s = lowerAt(twoMeasures(), 0, 0).insertNote(g3)
        val back = EditorState().importMusicXml(s.exportMusicXml())
        assertEquals(s.melody.measures, back.melody.measures)
        assertEquals(s.lowerVoice!!.measures, back.lowerVoice!!.measures)
        assertEquals(s.melody.key, back.lowerVoice!!.key)
    }

    @Test
    fun `le MusicXML sans voix 2 reste à une partie`() {
        val xml = twoMeasures().exportMusicXml()
        assertTrue(!xml.contains("""<part id="P2">"""))
        assertNull(EditorState().importMusicXml(xml).lowerVoice)
    }

    @Test
    fun `le MIDI à deux voix est en format 1 avec deux pistes`() {
        val bytes = lowerAt(twoMeasures(), 0, 0).insertNote(g3).exportMidi()
        assertEquals(1, bytes[9].toInt())
        assertEquals(2, bytes[11].toInt())
        val single = twoMeasures().exportMidi()
        assertEquals(0, single[9].toInt())
        assertEquals(1, single[11].toInt())
    }
}
