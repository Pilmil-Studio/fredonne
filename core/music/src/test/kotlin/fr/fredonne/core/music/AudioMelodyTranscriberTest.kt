package fr.fredonne.core.music

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AudioMelodyTranscriberTest {

    private fun synthTone(
        freqHz: Double,
        durationSec: Double,
        sampleRate: Int = 16_000,
        amplitude: Double = 1.0,
    ): FloatArray {
        val count = (durationSec * sampleRate).toInt()
        return FloatArray(count) { i ->
            val t = i.toDouble() / sampleRate
            // Fondamentale + 2e harmonique pour simuler une voix / instrument à vent
            (amplitude * (0.6 * sin(2.0 * PI * freqHz * t) + 0.25 * sin(2.0 * PI * 2.0 * freqHz * t))).toFloat()
        }
    }

    private fun synthNoise(
        durationSec: Double,
        amplitude: Double,
        sampleRate: Int = 16_000,
        seedStart: Int = 1234567,
    ): FloatArray {
        val count = (durationSec * sampleRate).toInt()
        var seed = seedStart
        return FloatArray(count) {
            seed = (seed * 1103515245 + 12345) and 0x7fffffff
            (((seed / 2147483647.0) * 2.0 - 1.0) * amplitude).toFloat()
        }
    }

    @Test
    fun `une erreur octave de deux trames ne raccourcit pas une tenue près du seuil de quantification`() {
        val low = PitchEstimate(440.0, 69.0, 69, 0, 0.99, 0.3)
        val high = PitchEstimate(880.0, 81.0, 81, 0, 0.99, 0.3)
        fun notes(frames: List<PitchEstimate>) = AudioMelodyTranscriber()
            .transcribeEstimatesWithStatus(frames, bpm = 120)
            .melody.measures.flatMap { it.events }.filterIsInstance<Note>()
        for ((held, glitch) in listOf(low to high, high to low)) {
            val reference = notes(List(20) { held })
            assertEquals(Durations.QUARTER, reference.single().written)
            assertEquals(reference, notes(List(20) { if (it in 9..10) glitch else held }))
            val leap = notes(List(30) { if (it in 10..19) glitch else held })
            assertEquals(listOf(held.nearestMidi, glitch.nearestMidi, held.nearestMidi), leap.map { it.pitch.midi })
        }
    }

    @Test
    fun `les estimations PCM sont reutilisables avec une autre grille`() {
        val transcriber = AudioMelodyTranscriber()
        val pcm = synthTone(440.0, 0.4)
        val estimates = transcriber.estimatePcm(pcm)

        for (denominator in listOf(4, 8, 16)) {
            val grid = Fraction.of(1, denominator)
            val direct = transcriber.transcribePcmWithStatus(pcm, bpm = 120, grid = grid)
            val reused = transcriber.transcribeEstimatesWithStatus(estimates, bpm = 120, grid = grid)
            assertEquals(MelodyTranscriptionStatus.RELIABLE, reused.status)
            assertEquals(direct, reused)
        }
    }

    @Test
    fun `detecte la hauteur exacte du La 440 Hz`() {
        val detector = AudioPitchDetector(sampleRate = 16_000)
        val frame = synthTone(440.0, 0.08)
        val est = detector.estimate(frame.copyOfRange(0, 1024))

        assertTrue(est.isVoiced)
        assertEquals(69, est.nearestMidi)
        assertTrue(abs(est.centsOffset) <= 3, "écart attendu <= 3 cents, obtenu ${est.centsOffset}")
    }

    @Test
    fun `transcrit une melodie do re mi sol avec silence et transposition clarinette`() {
        // 120 BPM : 1 noire = 0.5 s ; Do4 (261.63), Ré4 (293.66), silence, Mi4 (329.63), Sol4 (392.00)
        val silence = FloatArray(8000) // 0.5 s
        val pcm = synthTone(261.63, 0.5) +
            synthTone(293.66, 0.5) +
            silence +
            synthTone(329.63, 0.5) +
            synthTone(392.00, 0.5)

        val keyBb = Key(Step.B, -1, Mode.MAJOR)
        val melody = AudioMelodyTranscriber().transcribePcm(
            pcm = pcm,
            bpm = 120,
            key = keyBb,
            grid = Fraction.of(1, 4),
        )

        val notes = melody.measures.flatMap { it.events }.filterIsInstance<Note>()
        val midis = notes.map { it.pitch.midi }
        assertEquals(listOf(60, 62, 64, 67), midis)

        // En clarinette Si♭ (+2 demi-tons écrits), Do4 réel s'écrit Ré4 (MIDI 62)
        val clarinet = Instruments.ALL.first { it.id == "clarinet_bb" }
        val writtenFirst = clarinet.toWritten(notes.first().pitch)
        assertEquals(62, writtenFirst.midi)
    }

    @Test
    fun `orthographie les bemols en tonalite a bemols`() {
        val pitch = AudioMelodyTranscriber.spellMidi(70, Key(Step.F, 0, Mode.MAJOR))
        assertEquals(Pitch(Step.B, 4, -1), pitch)
    }

    @Test
    fun `detector rejette trame trop courte silence et bruit aperiodique`() {
        val detector = AudioPitchDetector(sampleRate = 16_000)

        val shortFrame = detector.estimate(FloatArray(32) { 0.5f })
        assertFalse(shortFrame.isVoiced)
        assertNull(shortFrame.frequencyHz)

        val silence = detector.estimate(FloatArray(1024))
        assertFalse(silence.isVoiced)
        assertEquals(0.0, silence.rms)

        // Signal pseudo-aléatoire déterministe (sans périodicité)
        var seed = 1234567
        val noise = FloatArray(1024) {
            seed = (seed * 1103515245 + 12345) and 0x7fffffff
            ((seed / 2147483647.0) * 2.0 - 1.0).toFloat() * 0.4f
        }
        val noiseEst = detector.estimate(noise)
        assertFalse(noiseEst.isVoiced)
    }

    @Test
    fun `transcribeEstimates gere liste vide micro-artefacts et lissage median d un saut d octave`() {
        val transcriber = AudioMelodyTranscriber()

        val empty = transcriber.transcribeEstimates(emptyList())
        assertTrue(empty.measures.isEmpty())

        val voiced60 = PitchEstimate(261.63, 60.0, 60, 0, 0.95, 0.2)
        val jump72 = PitchEstimate(523.25, 72.0, 72, 0, 0.95, 0.2)
        val unvoiced = PitchEstimate(null, null, null, 0, 0.0, 0.001)

        // Uniquement des silences ou artefacts < 3 trames
        val artifactsOnly = transcriber.transcribeEstimates(listOf(unvoiced, voiced60, voiced60, unvoiced))
        assertTrue(artifactsOnly.measures.isEmpty())

        // Saut d'octave isolé au milieu de 10 trames de Do4 -> lissé par la médiane sur 3 trames
        val withSpike = List(5) { voiced60 } + listOf(jump72) + List(5) { voiced60 }
        val smoothed = transcriber.transcribeEstimates(
            estimates = withSpike,
            bpm = 120,
            grid = Fraction.of(1, 4),
        )
        val notes = smoothed.measures.flatMap { it.events }.filterIsInstance<Note>()
        assertEquals(1, notes.size)
        assertEquals(60, notes.first().pitch.midi)
    }

    @Test
    fun `transcribeEstimates decoupe les notes a cheval sur la barre de mesure et complete par silence`() {
        val transcriber = AudioMelodyTranscriber()
        // 120 BPM : 25 trames de 20ms = 0.5s = 1 noire. 5 noires en 4/4 -> 1 mesure pleine + 1 mesure (1 noire + 3 soupirs/demi-pause)
        val voiced60 = PitchEstimate(261.63, 60.0, 60, 0, 0.95, 0.2)
        val voiced64 = PitchEstimate(329.63, 64.0, 64, 0, 0.95, 0.2)
        val estimates = List(100) { voiced60 } + List(25) { voiced64 }

        val melody = transcriber.transcribeEstimates(
            estimates = estimates,
            bpm = 120,
            time = TimeSignature(4, 4),
            grid = Fraction.of(1, 4),
        )
        assertEquals(2, melody.measures.size)
        assertEquals(Fraction.of(1, 1), melody.measures[0].events.fold(Fraction.ZERO) { a, e -> a + e.length })
        assertEquals(Fraction.of(1, 1), melody.measures[1].events.fold(Fraction.ZERO) { a, e -> a + e.length })
        assertTrue(melody.measures[1].events.last() is Rest)
    }

    @Test
    fun `transcribePcmWithStatus rejette le bruit pur aperiodique`() {
        val noise = synthNoise(durationSec = 1.0, amplitude = 0.35)
        val result = AudioMelodyTranscriber().transcribePcmWithStatus(noise)

        assertEquals(MelodyTranscriptionStatus.UNRELIABLE, result.status)
        assertFalse(result.isReliable)
        assertTrue(result.melody.measures.isEmpty())
        assertTrue(result.activeFrameCount > 0)
    }

    @Test
    fun `transcribePcmWithStatus accepte une voix douce sans ecarter les faibles amplitudes`() {
        val softVoice = synthTone(261.63, 0.5, amplitude = 0.03) +
            synthTone(329.63, 0.5, amplitude = 0.03)
        val result = AudioMelodyTranscriber().transcribePcmWithStatus(
            pcm = softVoice,
            bpm = 120,
            grid = Fraction.of(1, 4),
        )

        assertEquals(MelodyTranscriptionStatus.RELIABLE, result.status)
        assertTrue(result.isReliable)
        val midis = result.melody.measures.flatMap { it.events }.filterIsInstance<Note>().map { it.pitch.midi }
        assertEquals(listOf(60, 64), midis)
    }

    @Test
    fun `transcribePcmWithStatus accepte une phrase avec silences longs`() {
        val longPause = FloatArray(20_000) { 0.002f }
        val pcm = FloatArray(16_000) +
            synthTone(261.63, 0.4, amplitude = 0.15) +
            longPause +
            synthTone(293.66, 0.4, amplitude = 0.15) +
            FloatArray(16_000)

        val result = AudioMelodyTranscriber().transcribePcmWithStatus(
            pcm = pcm,
            bpm = 120,
            grid = Fraction.of(1, 4),
        )

        assertEquals(MelodyTranscriptionStatus.RELIABLE, result.status)
        val events = result.melody.measures.flatMap { it.events }
        assertEquals(listOf(60, 62), events.filterIsInstance<Note>().map { it.pitch.midi })
        assertTrue(events.any { it is Rest })
    }

    @Test
    fun `transcribePcmWithStatus rejette un signal mele de bruit fort`() {
        val tone = synthTone(261.63, 1.0, amplitude = 0.30)
        val noise = synthNoise(durationSec = 1.0, amplitude = 0.15)
        val simultaneousMix = FloatArray(tone.size) { i -> tone[i] + noise[i] }

        val simultaneousResult = AudioMelodyTranscriber().transcribePcmWithStatus(simultaneousMix)
        assertEquals(MelodyTranscriptionStatus.UNRELIABLE, simultaneousResult.status)
        assertTrue(simultaneousResult.melody.measures.isEmpty())

        val alternatingMix = synthNoise(durationSec = 1.0, amplitude = 0.25) +
            synthTone(329.63, 0.3, amplitude = 0.25) +
            synthNoise(durationSec = 1.0, amplitude = 0.25)
        val alternatingResult = AudioMelodyTranscriber().transcribePcmWithStatus(alternatingMix)
        assertEquals(MelodyTranscriptionStatus.UNRELIABLE, alternatingResult.status)
        assertTrue(alternatingResult.melody.measures.isEmpty())
    }

    @Test
    fun `transcribeEstimatesWithStatus rejette faible confiance et instabilite de hauteur`() {
        val transcriber = AudioMelodyTranscriber()

        val lowConfidence = List(15) { PitchEstimate(261.63, 60.0, 60, 0, 0.65, 0.15) }
        val lowConfResult = transcriber.transcribeEstimatesWithStatus(lowConfidence)
        assertEquals(MelodyTranscriptionStatus.UNRELIABLE, lowConfResult.status)
        assertTrue(lowConfResult.melody.measures.isEmpty())

        val erratic = listOf(60, 72, 55, 67, 50).flatMap { midi ->
            List(3) { PitchEstimate(261.63, midi.toDouble(), midi, 0, 0.95, 0.15) }
        }
        val erraticResult = transcriber.transcribeEstimatesWithStatus(erratic)
        assertEquals(MelodyTranscriptionStatus.UNRELIABLE, erraticResult.status)
        assertTrue(erraticResult.melody.measures.isEmpty())
    }
}
