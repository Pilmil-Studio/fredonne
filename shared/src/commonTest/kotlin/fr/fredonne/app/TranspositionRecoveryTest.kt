package fr.fredonne.app

import fr.fredonne.core.music.Durations
import fr.fredonne.core.music.Instruments
import fr.fredonne.core.music.Key
import fr.fredonne.core.music.Mode
import fr.fredonne.core.music.MusicXmlCodec
import fr.fredonne.core.music.Note
import fr.fredonne.core.music.Pitch
import fr.fredonne.core.music.Step
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class TranspositionRecoveryTest {
    private val session = object : SessionStore {
        var content: String? = null
        override fun read() = content
        override fun write(text: String) { content = text }
        override fun setAsideCorrupt() { error("Session illisible") }
    }
    private val files = mutableMapOf<String, String>()
    private val library = object : ScoreLibraryStore {
        override fun list() = files.map { SavedScoreRecord(it.key, 0L, it.value) }
        override fun read(id: String) = files[id]
        override fun write(id: String, text: String) { files[id] = text }
        override fun delete(id: String) = files.remove(id) != null
        override fun newId() = "essai-${files.size}"
    }

    private fun autosaver() = ScoreAutosaver(SessionRepository(session), ScoreLibraryRepository(library))

    @Test
    fun `revenir au point de depart garde le retablissement et les deux voix`() {
        val original = EditorState().insertNote(Pitch(Step.C, 4)).enableLowerVoice()
            .transposeOctave(up = true).undo()
        assertTrue(original.canRedo)
        val trial = TranspositionTrial(original).update { transposeOctave(up = true) }
        assertEquals(original.lowerVoice, trial.preview.undo().lowerVoice)
        assertEquals(original, trial.update { transposeOctave(up = false) }.preview)
    }

    @Test
    fun `seule la transposition appliquee survit a la reprise et a une dictee vide`() {
        val original = EditorState()
            .insertNote(Pitch(Step.C, 4))
            .insertNote(Pitch(Step.D, 4))
            .setCursor(0, 1)
            .setInstrument(assertNotNull(Instruments.byId("clarinet_bb")))
        val trial = TranspositionTrial(original)
            .update { transposeSemitones(1) }
            .update { transposeSemitones(1) }

        // L'arrière-plan ne reçoit que l'éditeur, jamais l'essai en cours.
        val before = autosaver().save(CurrentScore(null, original))
        assertTrue(before.saved)
        val id = assertNotNull(before.score.id)
        assertEquals(original.melody, assertNotNull(autosaver().restore()).state.melody)

        val applied = trial.preview
        assertEquals(original.melody, applied.undo().melody)
        assertEquals(original.undoStack, applied.undo().undoStack)
        val empty = applied.melody.copy(measures = emptyList())
        val after = applied.applyTranscribedMelody(empty, bpm = 140)
        assertEquals(applied, after)
        assertTrue(autosaver().save(CurrentScore(id, after)).saved)

        val reopened = assertNotNull(autosaver().restore())
        assertEquals(id, reopened.id)
        assertEquals(setOf(id), files.keys)
        val state = reopened.state
        assertEquals(state, ScoreLibraryRepository(library).load(id))
        assertEquals(original.tempoBpm, state.tempoBpm)
        assertEquals(0 to 1, state.cursorMeasure to state.cursorEventIndex)
        assertEquals("clarinet_bb", state.instrument?.id)
        assertEquals(Key(Step.D, 0, Mode.MAJOR), state.melody.key)
        assertEquals(
            listOf(Note(Pitch(Step.D, 4), Durations.QUARTER), Note(Pitch(Step.E, 4), Durations.QUARTER)),
            state.melody.measures.single().events,
        )
        assertEquals(Key(Step.E, 0, Mode.MAJOR), state.displayedMelody.key)
        assertEquals(
            listOf(Note(Pitch(Step.E, 4), Durations.QUARTER), Note(Pitch(Step.F, 4, 1), Durations.QUARTER)),
            state.displayedMelody.measures.single().events,
        )
        val xml = MusicXmlCodec.export(state.melody, state.instrument)
        assertEquals(state.melody, MusicXmlCodec.importScore(xml).melody)
    }
}
