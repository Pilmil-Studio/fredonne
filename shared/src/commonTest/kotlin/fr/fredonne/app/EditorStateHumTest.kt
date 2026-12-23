package fr.fredonne.app

import fr.fredonne.core.music.Durations
import fr.fredonne.core.music.Fraction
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
import kotlin.test.assertIs
import kotlin.test.assertNotNull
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

        val result = initial.applyTranscribedMelody(emptyTranscribed, 140)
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
    fun `le tempo modifie le rythme de la meme prise et suit annuler et retablir`() {
        val initial = EditorState(melody = EditorState.defaultMelody())
        val pcm = sineSamples(440.0, 8_000, amplitude = 0.4f)
        val analysis = analyzeHumSamples(pcm, 120, initial.melody.time, initial.melody.key)
        pcm.fill(0f)

        fun at(bpm: Int) = assertIs<HumTranscriptionOutcome.Success>(
            analysis.transcribe(HumGrid.EIGHTH, bpm),
        ).melody
        fun Melody.note() = measures.flatMap { it.events }.filterIsInstance<Note>().single()

        val slow = at(60)
        val fast = at(120)
        assertEquals(slow.note().pitch, fast.note().pitch)
        assertEquals(Durations.EIGHTH, slow.note().written)
        assertEquals(Durations.QUARTER, fast.note().written)
        val applied = initial.applyTranscribedMelody(slow, 60)
        assertEquals(60, applied.tempoBpm)
        val undone = applied.undo()
        assertEquals(initial.tempoBpm, undone.tempoBpm)
        assertEquals(applied, undone.redo())
    }

    @Test
    fun `une prise donne trois rythmes sans relire le PCM`() {
        val pcm = sineSamples(440.0, 6_400, amplitude = 0.4f)
        val analysis = analyzeHumSamples(pcm, 120, TimeSignature(4, 4), Key(Step.C, 0, Mode.MAJOR))
        pcm.fill(0f)

        val notes = HumGrid.entries.map { grid ->
            val outcome = assertIs<HumTranscriptionOutcome.Success>(analysis.transcribe(grid))
            outcome.melody.measures.flatMap { it.events }.filterIsInstance<Note>().single()
        }
        assertEquals(List(3) { Pitch(Step.A, 4, 0) }, notes.map { it.pitch })
        assertEquals(listOf(Durations.QUARTER, Durations.EIGHTH, Fraction.of(3, 16)), notes.map { it.written })
    }

    @Test
    fun `changer de grille ne rend pas une prise douteuse fiable ou un silence transcrivable`() {
        val key = Key(Step.C, 0, Mode.MAJOR)
        val time = TimeSignature(4, 4)
        val mixed = deterministicNoise(16_000, amplitude = 0.25f) +
            sineSamples(329.63, 4_800, amplitude = 0.25f) +
            deterministicNoise(16_000, amplitude = 0.25f)
        val doubtful = analyzeHumSamples(mixed, 120, time, key)
        val silent = analyzeHumSamples(FloatArray(HUM_SAMPLE_RATE), 120, time, key)
        val impulses = FloatArray(8_000) { i -> if (i % 4_000 == 0) 0.5f else 0f }
        val empty = analyzeHumSamples(impulses, 120, time, key)

        for (grid in HumGrid.entries) {
            val outcome = assertIs<HumTranscriptionOutcome.Unreliable>(doubtful.transcribe(grid))
            assertTrue(assertNotNull(outcome.candidate).hasTranscribedNotes())
            assertEquals(HumTranscriptionOutcome.Silent, silent.transcribe(grid))
            assertEquals(HumTranscriptionOutcome.Empty, empty.transcribe(grid))
        }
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

    private fun deterministicNoise(size: Int, amplitude: Float, seedStart: Int = 1234567): FloatArray {
        var seed = seedStart
        return FloatArray(size) {
            seed = (seed * 1103515245 + 12345) and 0x7fffffff
            (((seed / 2147483647.0) * 2.0 - 1.0) * amplitude).toFloat()
        }
    }

    private fun sineSamples(freqHz: Double, size: Int, amplitude: Float): FloatArray =
        FloatArray(size) { i ->
            (amplitude * sin(2.0 * PI * freqHz * i / HUM_SAMPLE_RATE)).toFloat()
        }

    @Test
    fun `transcribeHumSamples rejette un bruit pur et propose un message de reessai`() {
        val noise = deterministicNoise(HUM_SAMPLE_RATE, amplitude = 0.35f)
        val outcome = transcribeHumSamples(
            samples = noise,
            bpm = 96,
            time = TimeSignature(4, 4),
            key = Key(Step.C, 0, Mode.MAJOR),
        )
        assertTrue(outcome is HumTranscriptionOutcome.Unreliable)
        val message = humOutcomeMessage(outcome)
        assertTrue(message.contains("bruit", ignoreCase = true))
        assertTrue(message.contains("réessayez", ignoreCase = true))
    }

    @Test
    fun `transcribeHumSamples accepte une voix douce sans ecarter un signal faible`() {
        val softVoice = sineSamples(261.63, (HUM_SAMPLE_RATE * 0.6).toInt(), amplitude = 0.025f)
        val outcome = transcribeHumSamples(
            samples = softVoice,
            bpm = 120,
            time = TimeSignature(4, 4),
            key = Key(Step.C, 0, Mode.MAJOR),
        )
        assertTrue(outcome is HumTranscriptionOutcome.Success)
        val notes = outcome.melody.measures.flatMap { it.events }.filterIsInstance<Note>()
        assertTrue(notes.isNotEmpty())
        assertEquals(Pitch(Step.C, 4, 0), notes.first().pitch)
    }

    @Test
    fun `transcribeHumSamples accepte une phrase entrecoupee de silences`() {
        val phrase = FloatArray(12_800) +
            sineSamples(261.63, 6_400, amplitude = 0.2f) +
            FloatArray(16_000) +
            sineSamples(329.63, 6_400, amplitude = 0.2f) +
            FloatArray(12_800)
        val outcome = transcribeHumSamples(
            samples = phrase,
            bpm = 120,
            time = TimeSignature(4, 4),
            key = Key(Step.C, 0, Mode.MAJOR),
        )
        assertTrue(outcome is HumTranscriptionOutcome.Success)
        val events = outcome.melody.measures.flatMap { it.events }
        val pitches = events.filterIsInstance<Note>().map { it.pitch }
        assertEquals(listOf(Pitch(Step.C, 4, 0), Pitch(Step.E, 4, 0)), pitches)
        assertTrue(events.any { it is Rest })
    }

    @Test
    fun `transcribeHumSamples rejette un signal mele de bruit et de ton`() {
        val tone = sineSamples(261.63, HUM_SAMPLE_RATE, amplitude = 0.25f)
        val noise = deterministicNoise(HUM_SAMPLE_RATE, amplitude = 0.20f)
        val mixedSimultaneous = FloatArray(HUM_SAMPLE_RATE) { i -> tone[i] + noise[i] }

        assertTrue(
            transcribeHumSamples(
                samples = mixedSimultaneous,
                bpm = 96,
                time = TimeSignature(4, 4),
                key = Key(Step.C, 0, Mode.MAJOR),
            ) is HumTranscriptionOutcome.Unreliable,
        )

        val mixedSequential = deterministicNoise(16_000, amplitude = 0.25f) +
            sineSamples(329.63, 4_800, amplitude = 0.25f) +
            deterministicNoise(16_000, amplitude = 0.25f)
        assertTrue(
            transcribeHumSamples(
                samples = mixedSequential,
                bpm = 96,
                time = TimeSignature(4, 4),
                key = Key(Step.C, 0, Mode.MAJOR),
            ) is HumTranscriptionOutcome.Unreliable,
        )
    }

    @Test
    fun `humOutcomeMessage distingue chaque motif de rejet avec consigne de reessai`() {
        val rejectionMessages = listOf(
            HumTranscriptionOutcome.TooShort,
            HumTranscriptionOutcome.Silent,
            HumTranscriptionOutcome.Empty,
            HumTranscriptionOutcome.Unreliable(),
        ).map { humOutcomeMessage(it) }

        assertTrue(rejectionMessages.all { it.isNotBlank() && it.contains("réessayez", ignoreCase = true) })
        assertEquals(rejectionMessages.size, rejectionMessages.toSet().size)
    }
}
