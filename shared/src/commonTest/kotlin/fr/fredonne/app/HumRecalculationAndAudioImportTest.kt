package fr.fredonne.app

import fr.fredonne.core.music.HumSegmentation
import fr.fredonne.core.music.HumSensitivity
import fr.fredonne.core.music.Key
import fr.fredonne.core.music.Mode
import fr.fredonne.core.music.Note
import fr.fredonne.core.music.Step
import fr.fredonne.core.music.TimeSignature
import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class HumRecalculationAndAudioImportTest {

    private fun synthPhrase(midis: List<Int>, bpm: Int = 120): FloatArray {
        val sr = HUM_SAMPLE_RATE
        val perNote = (sr * 60.0 / bpm).toInt()
        val pcm = FloatArray(midis.size * perNote)
        var pos = 0
        for (midi in midis) {
            val hz = 440.0 * 2.0.pow((midi - 69) / 12.0)
            var phase = 0.0
            repeat(perNote) {
                pcm[pos++] = (0.55 * sin(phase) + 0.12 * sin(2.0 * phase)).toFloat()
                phase += 2.0 * PI * hz / sr
            }
        }
        return pcm
    }

    @Test
    fun `recalcul non destructif supporte grille sensibilite decoupage et tonalite`() {
        val samples = synthPhrase(listOf(60, 62, 64, 65, 67))
        val analysis = analyzeHumSamples(samples, bpm = 120, TimeSignature(4, 4), Key(Step.C, 0, Mode.MAJOR))

        val normal = analysis.transcribe(HumGrid.EIGHTH, 120, HumSensitivity.NORMAL, 3, Key(Step.C, 0, Mode.MAJOR), HumSegmentation.STANDARD)
        val precise = analysis.transcribe(HumGrid.SIXTEENTH, 120, HumSensitivity.TOLERANT, 2, Key(Step.D, 0, Mode.MAJOR), HumSegmentation.PRECISE)
        val legato = analysis.transcribe(HumGrid.QUARTER, 120, HumSensitivity.TOLERANT, 3, Key(Step.F, 0, Mode.MAJOR), HumSegmentation.LEGATO)

        assertTrue(normal is HumTranscriptionOutcome.Success)
        assertTrue(precise is HumTranscriptionOutcome.Success)
        assertTrue(legato is HumTranscriptionOutcome.Success)
        assertEquals(Key(Step.D, 0, Mode.MAJOR), precise.melody.key)
        assertEquals(Key(Step.F, 0, Mode.MAJOR), legato.melody.key)
    }

    @Test
    fun `decodage WAV local et detection extension audio`() {
        assertTrue(isAudioFileName("memo.wav"))
        assertTrue(isAudioFileName("dictee.M4A"))
        assertTrue(isAudioFileName("voix.aac"))

        val samples = synthPhrase(listOf(60, 64, 67))
        val wav = rawHumSamplesToWav(samples, HUM_SAMPLE_RATE)
        val decoded = assertNotNull(decodeWavBytesOrNull(wav, maxSeconds = 60))
        assertEquals(samples.size, decoded.samples.size)
        assertTrue(!decoded.truncatedAtLimit)

        val analysis = analyzeHumSamples(decoded.samples, 120, TimeSignature(4, 4), Key(Step.C, 0, Mode.MAJOR))
        val res = analysis.transcribe(HumGrid.EIGHTH)
        assertTrue(res is HumTranscriptionOutcome.Success)
        assertEquals(listOf(60, 64, 67), res.melody.measures.flatMap { it.events }.filterIsInstance<Note>().map { it.pitch.midi })
    }
}
