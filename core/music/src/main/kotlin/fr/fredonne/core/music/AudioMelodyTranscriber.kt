package fr.fredonne.core.music

import kotlin.math.abs
import kotlin.math.roundToInt

/** Statut de fiabilité d'une transcription mélodique à partir d'estimations de hauteur. */
enum class MelodyTranscriptionStatus {
    RELIABLE,
    EMPTY,
    UNRELIABLE,
}

/** Résultat détaillé d'une transcription mélodique réutilisant les [PitchEstimate] calculées. */
data class MelodyTranscriptionResult(
    val melody: Melody,
    val status: MelodyTranscriptionStatus,
    val voicedFrameCount: Int = 0,
    val activeFrameCount: Int = 0,
    val averageConfidence: Double = 0.0,
    /** Meilleure transcription possible, même peu fiable : à ne montrer qu'avec un avertissement. */
    val candidate: Melody = melody,
) {
    val isReliable: Boolean get() = status == MelodyTranscriptionStatus.RELIABLE
}

/**
 * Transcrit une suite de trames audio PCM (ou d'estimations [PitchEstimate]) en une [Melody]
 * quantifiée rythmiquement et orthographiée selon l'armure [key].
 *
 * Les hauteurs produites sont en sons réels (ton de concert), prêtes à être affichées ou
 * transposées automatiquement pour l'instrument choisi dans Fredonne.
 */
class AudioMelodyTranscriber(
    private val detector: AudioPitchDetector = AudioPitchDetector(),
    private val hopSizeSamples: Int = 320, // 20 ms à 16 kHz
) {
    private data class RawSegment(
        val midi: Int?, // null = silence
        val frameCount: Int,
    )

    private data class QualityReport(
        val status: MelodyTranscriptionStatus,
        val voicedFrameCount: Int,
        val activeFrameCount: Int,
        val averageConfidence: Double,
    )

    fun transcribePcm(
        pcm: FloatArray,
        frameSize: Int = 1024,
        bpm: Int = 100,
        time: TimeSignature = TimeSignature(4, 4),
        key: Key = Key(Step.C, 0, Mode.MAJOR),
        grid: Fraction = Fraction.of(1, 8),
    ): Melody = transcribePcmWithStatus(pcm, frameSize, bpm, time, key, grid).melody

    /**
     * Analyse les trames PCM une seule fois puis évalue la fiabilité et transcrit la mélodie
     * à partir des mêmes [PitchEstimate].
     */
    fun transcribePcmWithStatus(
        pcm: FloatArray,
        frameSize: Int = 1024,
        bpm: Int = 100,
        time: TimeSignature = TimeSignature(4, 4),
        key: Key = Key(Step.C, 0, Mode.MAJOR),
        grid: Fraction = Fraction.of(1, 8),
    ): MelodyTranscriptionResult =
        transcribeEstimatesWithStatus(estimatePcm(pcm, frameSize), bpm, time, key, grid)

    fun estimatePcm(pcm: FloatArray, frameSize: Int = 1024): List<PitchEstimate> {
        require(frameSize > 0 && hopSizeSamples > 0)
        val estimates = mutableListOf<PitchEstimate>()
        var offset = 0
        while (offset + frameSize <= pcm.size) {
            val slice = pcm.copyOfRange(offset, offset + frameSize)
            estimates += detector.estimate(slice)
            offset += hopSizeSamples
        }
        return estimates
    }

    fun transcribeEstimates(
        estimates: List<PitchEstimate>,
        bpm: Int = 100,
        time: TimeSignature = TimeSignature(4, 4),
        key: Key = Key(Step.C, 0, Mode.MAJOR),
        grid: Fraction = Fraction.of(1, 8),
    ): Melody = transcribeEstimatesWithStatus(estimates, bpm, time, key, grid).melody

    /**
     * Évalue la fiabilité d'une suite de [PitchEstimate] et la transcrit en [Melody] si elle est
     * exploitable, sans pénaliser les voix douces ni les phrases entrecoupées de silences.
     */
    fun transcribeEstimatesWithStatus(
        estimates: List<PitchEstimate>,
        bpm: Int = 100,
        time: TimeSignature = TimeSignature(4, 4),
        key: Key = Key(Step.C, 0, Mode.MAJOR),
        grid: Fraction = Fraction.of(1, 8),
    ): MelodyTranscriptionResult {
        if (estimates.isEmpty()) {
            return MelodyTranscriptionResult(Melody(key, time, emptyList()), MelodyTranscriptionStatus.EMPTY)
        }

        // 1. Lissage médian sur 3 trames pour supprimer les sauts d'octave isolés
        val smoothedMidi = IntArray(estimates.size) { i ->
            val window = (-1..1)
                .mapNotNull { d -> estimates.getOrNull(i + d)?.nearestMidi }
            if (window.size >= 2) {
                val sorted = window.sorted()
                sorted[sorted.size / 2]
            } else {
                -1
            }
        }

        // 2. Découpage en segments (notes / silences) avec tolérance au vibrato
        val segments = mutableListOf<RawSegment>()
        var currentMidi: Int? = if (smoothedMidi[0] >= 0) smoothedMidi[0] else null
        var currentCount = 1

        for (i in 1 until smoothedMidi.size) {
            val m = if (smoothedMidi[i] >= 0) smoothedMidi[i] else null
            val sameState = when {
                currentMidi == null && m == null -> true
                currentMidi != null && m != null -> {
                    val est = estimates[i].midiFloat
                    m == currentMidi || (est != null && abs(est - currentMidi) < 0.42)
                }
                else -> false
            }
            if (sameState) {
                currentCount++
            } else {
                segments += RawSegment(currentMidi, currentCount)
                currentMidi = m
                currentCount = 1
            }
        }
        segments += RawSegment(currentMidi, currentCount)

        // Supprimer les micro-artefacts (< 3 trames = 60 ms) et les silences de bord
        val cleaned = segments
            .filter { it.frameCount >= MIN_SEGMENT_FRAMES }
            .dropWhile { it.midi == null }
            .dropLastWhile { it.midi == null }

        val quality = assessQuality(estimates, smoothedMidi, cleaned)
        val empty = Melody(key, time, emptyList())
        // Les trames rejetées ne doivent pas augmenter le score de confiance.
        val built = if (cleaned.any { it.midi != null }) {
            buildMelody(restoreOctaveGlitches(segments), bpm, time, key, grid)
        } else empty
        val reliable = quality.status == MelodyTranscriptionStatus.RELIABLE
        return MelodyTranscriptionResult(
            melody = if (reliable) built else empty,
            status = quality.status,
            voicedFrameCount = quality.voicedFrameCount,
            activeFrameCount = quality.activeFrameCount,
            averageConfidence = quality.averageConfidence,
            candidate = built,
        )
    }

    private fun restoreOctaveGlitches(segments: List<RawSegment>): List<RawSegment> =
        segments.mapIndexedNotNull { index, segment ->
            if (segment.frameCount >= MIN_SEGMENT_FRAMES) return@mapIndexedNotNull segment
            val midi = segment.midi ?: return@mapIndexedNotNull null
            val before = segments.getOrNull(index - 1) ?: return@mapIndexedNotNull null
            val after = segments.getOrNull(index + 1) ?: return@mapIndexedNotNull null
            val held = before.midi ?: return@mapIndexedNotNull null
            if (held == after.midi && before.frameCount >= MIN_SEGMENT_FRAMES && after.frameCount >= MIN_SEGMENT_FRAMES && abs(midi - held) == 12) {
                segment.copy(midi = held)
            } else null
        }.dropWhile { it.midi == null }.dropLastWhile { it.midi == null }

    private fun buildMelody(
        cleaned: List<RawSegment>,
        bpm: Int,
        time: TimeSignature,
        key: Key,
        grid: Fraction,
    ): Melody {
        // Fusionner les segments consécutifs identiques après nettoyage
        val merged = mutableListOf<RawSegment>()
        for (seg in cleaned) {
            val prev = merged.lastOrNull()
            if (prev != null && prev.midi == seg.midi) {
                merged[merged.lastIndex] = prev.copy(frameCount = prev.frameCount + seg.frameCount)
            } else {
                merged += seg
            }
        }

        // 3. Conversion durées -> fractions musicales quantifiées sur la grille
        val secondsPerFrame = hopSizeSamples.toDouble() / detector.sampleRate
        val secondsPerWholeNote = (60.0 / bpm.coerceIn(30, 240)) * 4.0
        val gridValue = grid.numerator.toDouble() / grid.denominator.toDouble()

        val events = mutableListOf<Event>()
        for (seg in merged) {
            val wholeFraction = (seg.frameCount * secondsPerFrame) / secondsPerWholeNote
            val steps = (wholeFraction / gridValue).roundToInt().coerceAtLeast(1)
            val quantized = quantizeDuration(steps, grid)
            val event: Event = if (seg.midi != null) {
                Note(spellMidi(seg.midi, key), quantized)
            } else {
                Rest(quantized)
            }
            events += event
        }

        // 4. Découpage propre en mesures selon time.measureLength
        return packIntoMeasures(events, time, key)
    }

    private fun assessQuality(
        estimates: List<PitchEstimate>,
        smoothedMidi: IntArray,
        cleaned: List<RawSegment>,
    ): QualityReport {
        val voicedEstimates = estimates.filter { it.isVoiced }
        val voicedCount = voicedEstimates.size
        val voicedMedianRms = if (voicedCount > 0) {
            voicedEstimates.map { it.rms }.sorted()[voicedCount / 2]
        } else {
            0.0
        }
        // Exclure le silence et le léger bruit de fond entre phrases pour ne pas écarter une phrase avec pauses ni une voix douce.
        val activeRmsThreshold = maxOf(
            detector.minRms,
            minOf(voicedMedianRms * 0.15, detector.minRms * 1.5),
        )
        val activeCount = estimates.count { it.isVoiced || it.rms >= activeRmsThreshold }
        val averageConfidence = if (voicedCount > 0) {
            voicedEstimates.sumOf { it.confidence } / voicedCount
        } else {
            0.0
        }
        val keptNoteFrames = cleaned.sumOf { if (it.midi != null) it.frameCount else 0 }

        if (keptNoteFrames == 0 || voicedCount == 0 || activeCount == 0) {
            val sustainedNoise = activeCount >= MIN_NOISY_ACTIVE_FRAMES ||
                (activeCount >= MIN_NOISY_ACTIVE_FLOOR_FRAMES &&
                    activeCount.toDouble() / estimates.size >= MIN_NOISY_ACTIVE_SHARE)
            val status = if (sustainedNoise) {
                MelodyTranscriptionStatus.UNRELIABLE
            } else {
                MelodyTranscriptionStatus.EMPTY
            }
            return QualityReport(status, voicedCount, activeCount, averageConfidence)
        }

        val voicedRatio = voicedCount.toDouble() / activeCount
        val keptActiveRatio = keptNoteFrames.toDouble() / activeCount
        val keptVoicedRatio = keptNoteFrames.toDouble() / voicedCount
        val rawJumpRatio = adjacentJumpRatio(estimates.size) { i -> estimates[i].nearestMidi }
        val smoothedJumpRatio = adjacentJumpRatio(smoothedMidi.size) { i ->
            smoothedMidi[i].takeIf { it >= 0 }
        }

        val isReliable = averageConfidence >= MIN_AVERAGE_CONFIDENCE &&
            voicedRatio >= MIN_VOICED_TO_ACTIVE_RATIO &&
            keptActiveRatio >= MIN_KEPT_TO_ACTIVE_RATIO &&
            keptVoicedRatio >= MIN_KEPT_TO_VOICED_RATIO &&
            smoothedJumpRatio <= MAX_SMOOTHED_JUMP_RATIO &&
            rawJumpRatio <= MAX_RAW_JUMP_RATIO

        return QualityReport(
            status = if (isReliable) MelodyTranscriptionStatus.RELIABLE else MelodyTranscriptionStatus.UNRELIABLE,
            voicedFrameCount = voicedCount,
            activeFrameCount = activeCount,
            averageConfidence = averageConfidence,
        )
    }

    private fun adjacentJumpRatio(
        size: Int,
        midiAt: (Int) -> Int?,
    ): Double {
        var transitions = 0
        var jumps = 0
        for (i in 0 until size - 1) {
            val a = midiAt(i)
            val b = midiAt(i + 1)
            if (a != null && b != null) {
                transitions++
                if (abs(b - a) > MAX_CONSECUTIVE_SEMITONE_STEP) {
                    jumps++
                }
            }
        }
        return if (transitions >= MIN_JUMP_TRANSITIONS) jumps.toDouble() / transitions else 0.0
    }

    private fun quantizeDuration(steps: Int, grid: Fraction): Fraction {
        val raw = Fraction.of(steps * grid.numerator, grid.denominator)
        val standard = listOf(
            Fraction.of(1, 1),
            Fraction.of(3, 4),
            Fraction.of(1, 2),
            Fraction.of(3, 8),
            Fraction.of(1, 4),
            Fraction.of(3, 16),
            Fraction.of(1, 8),
            Fraction.of(1, 16),
        )
        return standard.minByOrNull { s ->
            abs((s.numerator.toDouble() / s.denominator) - (raw.numerator.toDouble() / raw.denominator))
        } ?: raw
    }

    private fun packIntoMeasures(events: List<Event>, time: TimeSignature, key: Key): Melody {
        val measureLen = time.measureLength
        val measures = mutableListOf<Measure>()
        var currentEvents = mutableListOf<Event>()
        var remaining = measureLen

        for (ev in events) {
            var left = ev.length
            while (left > Fraction.ZERO) {
                val take = if (left <= remaining) left else remaining
                val piece = when (ev) {
                    is Note -> Note(ev.pitch, take)
                    is Rest -> Rest(take)
                }
                currentEvents += piece
                remaining -= take
                left -= take
                if (remaining == Fraction.ZERO) {
                    measures += Measure(currentEvents)
                    currentEvents = mutableListOf()
                    remaining = measureLen
                }
            }
        }
        if (currentEvents.isNotEmpty()) {
            if (remaining > Fraction.ZERO) {
                currentEvents += Rest(remaining)
            }
            measures += Measure(currentEvents)
        }
        return Melody(key, time, measures)
    }

    companion object {
        private const val MIN_SEGMENT_FRAMES = 3
        private const val MIN_AVERAGE_CONFIDENCE = 0.86
        private const val MIN_VOICED_TO_ACTIVE_RATIO = 0.55
        private const val MIN_KEPT_TO_ACTIVE_RATIO = 0.50
        private const val MIN_KEPT_TO_VOICED_RATIO = 0.65
        private const val MAX_SMOOTHED_JUMP_RATIO = 0.25
        private const val MAX_RAW_JUMP_RATIO = 0.45
        private const val MAX_CONSECUTIVE_SEMITONE_STEP = 2
        private const val MIN_JUMP_TRANSITIONS = 4
        private const val MIN_NOISY_ACTIVE_FRAMES = 8
        private const val MIN_NOISY_ACTIVE_SHARE = 0.35
        private const val MIN_NOISY_ACTIVE_FLOOR_FRAMES = 4

        /** Orthographie une hauteur MIDI selon l'armure [key] (bémols vs dièses). */
        fun spellMidi(midi: Int, key: Key): Pitch {
            val octave = (midi / 12) - 1
            val pc = midi.mod(12)
            val preferFlats = key.fifths < 0
            return when (pc) {
                0 -> Pitch(Step.C, octave, 0)
                1 -> if (preferFlats) Pitch(Step.D, octave, -1) else Pitch(Step.C, octave, 1)
                2 -> Pitch(Step.D, octave, 0)
                3 -> if (preferFlats) Pitch(Step.E, octave, -1) else Pitch(Step.D, octave, 1)
                4 -> Pitch(Step.E, octave, 0)
                5 -> Pitch(Step.F, octave, 0)
                6 -> if (preferFlats) Pitch(Step.G, octave, -1) else Pitch(Step.F, octave, 1)
                7 -> Pitch(Step.G, octave, 0)
                8 -> if (preferFlats) Pitch(Step.A, octave, -1) else Pitch(Step.G, octave, 1)
                9 -> Pitch(Step.A, octave, 0)
                10 -> if (preferFlats) Pitch(Step.B, octave, -1) else Pitch(Step.A, octave, 1)
                else -> Pitch(Step.B, octave, 0)
            }
        }
    }
}
