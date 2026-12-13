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
import kotlin.math.PI
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class EditorStateHumTest {

    @Test
    fun `annuler apres fredonnement restaure la melodie precedente`() {
        val initial = EditorState(melody = EditorState.defaultMelody())
            .insertNote(Pitch(Step.C, 4, 0))
        val hummed = initial.melody.copy(
            measures = listOf(Measure(listOf(Note(Pitch(Step.G, 4, 0), Durations.HALF)))),
        )

        val applied = initial.applyTranscribedMelody(hummed)
        assertEquals(hummed, applied.melody)
        assertTrue(applied.canUndo)

        val undone = applied.undo()
        assertEquals(initial.melody, undone.melody)
        assertEquals(initial.cursorMeasure, undone.cursorMeasure)
        assertEquals(initial.cursorEventIndex, undone.cursorEventIndex)
        assertTrue(undone.canRedo)
    }

    @Test
    fun `appliquer une transcription vide conserve la melodie et historique`() {
        val initial = EditorState(melody = EditorState.defaultMelody())
            .insertNote(Pitch(Step.D, 4, 0))
        val emptyTranscribed = Melody(
            key = initial.melody.key,
            time = initial.melody.time,
            measures = emptyList(),
        )

        val result = initial.applyTranscribedMelody(emptyTranscribed)
        assertEquals(initial, result)
    }

    @Test
    fun `appliquer une transcription uniquement de silences conserve la melodie`() {
        val initial = EditorState(melody = EditorState.defaultMelody())
            .insertNote(Pitch(Step.E, 4, 0))
        val restsOnly = initial.melody.copy(
            measures = listOf(Measure(listOf(Rest(Durations.WHOLE)))),
        )

        val result = initial.applyTranscribedMelody(restsOnly)
        assertEquals(initial, result)
    }

    @Test
    fun `appliquer une transcription borne la boucle de repetition aux nouvelles mesures`() {
        val initial = EditorState(
            melody = EditorState.sampleMelody(),
            loopEnabled = true,
            loopStartMeasure = 1,
            loopEndMeasure = 1,
        )
        val oneMeasure = Melody(
            key = initial.melody.key,
            time = initial.melody.time,
            measures = listOf(Measure(listOf(Note(Pitch(Step.A, 4, 0), Durations.WHOLE)))),
        )

        val applied = initial.applyTranscribedMelody(oneMeasure)
        assertEquals(0, applied.loopStartMeasure)
        assertEquals(0, applied.loopEndMeasure)
        assertEquals(0, applied.cursorMeasure)
        assertEquals(0, applied.cursorEventIndex)
    }

    @Test
    fun `transcribeHumSamples rejette un enregistrement trop court`() {
        val outcome = transcribeHumSamples(
            samples = FloatArray(MIN_HUM_SAMPLES - 1) { 0.2f },
            bpm = 96,
            time = TimeSignature(4, 4),
            key = Key(Step.C, 0, Mode.MAJOR),
        )
        assertEquals(HumTranscriptionOutcome.TooShort, outcome)
    }

    @Test
    fun `transcribeHumSamples rejette un enregistrement silencieux`() {
        val outcome = transcribeHumSamples(
            samples = FloatArray(8_000) { 0.001f },
            bpm = 96,
            time = TimeSignature(4, 4),
            key = Key(Step.C, 0, Mode.MAJOR),
        )
        assertEquals(HumTranscriptionOutcome.Silent, outcome)
    }

    @Test
    fun `transcribeHumSamples rejette un signal sans hauteur exploitable`() {
        val impulses = FloatArray(8_000) { i -> if (i % 4_000 == 0) 0.5f else 0f }
        val outcome = transcribeHumSamples(
            samples = impulses,
            bpm = 96,
            time = TimeSignature(4, 4),
            key = Key(Step.C, 0, Mode.MAJOR),
        )
        assertEquals(HumTranscriptionOutcome.Empty, outcome)
    }

    @Test
    fun `transcribeHumSamples transcrit une onde sinusoidale en succes`() {
        val sampleRate = HUM_SAMPLE_RATE
        val pcm = FloatArray(sampleRate / 2) { i ->
            (0.4 * sin(2.0 * PI * 440.0 * i / sampleRate)).toFloat()
        }
        val outcome = transcribeHumSamples(
            samples = pcm,
            bpm = 96,
            time = TimeSignature(4, 4),
            key = Key(Step.C, 0, Mode.MAJOR),
            sampleRate = sampleRate,
        )
        assertTrue(outcome is HumTranscriptionOutcome.Success)
        assertTrue(outcome.noteCount >= 1)
        assertTrue(outcome.measureCount >= 1)
        assertTrue(outcome.melody.hasTranscribedNotes())
        val firstNote = outcome.melody.measures.first().events.filterIsInstance<Note>().first()
        assertEquals(Pitch(Step.A, 4, 0), firstNote.pitch)
    }

    @Test
    fun `previewMelodyForDisplay transpose selon instrument selectionne`() {
        val concert = Melody(
            key = Key(Step.C, 0, Mode.MAJOR),
            time = TimeSignature(4, 4),
            measures = listOf(Measure(listOf(Note(Pitch(Step.C, 4, 0), Durations.QUARTER)))),
        )
        val displayedForClarinet = previewMelodyForDisplay(concert, Instruments.CLARINET_BB)
        val writtenNote = displayedForClarinet.measures.first().events.first() as Note
        assertEquals(Pitch(Step.D, 4, 0), writtenNote.pitch)
        assertFalse(displayedForClarinet.measures.isEmpty())
    }
}
