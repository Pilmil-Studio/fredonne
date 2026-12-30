package fr.fredonne.core.music

import kotlin.math.abs
import kotlin.math.roundToInt

/** Statut de fiabilité d'une transcription mélodique à partir d'estimations de hauteur. */
enum class MelodyTranscriptionStatus {
    RELIABLE,
    EMPTY,
    UNRELIABLE,
}

/** Sensibilité de filtrage d'une dictée fredonnée (recalculable sans rechanter). */
enum class HumSensitivity(
    val minAverageConfidence: Double,
    val minVoicedRatio: Double,
    val minKeptActiveRatio: Double,
    val minKeptVoicedRatio: Double,
    val maxSmoothedJumpRatio: Double,
    val maxRawJumpRatio: Double,
) {
    STRICT(0.90, 0.65, 0.60, 0.72, 0.18, 0.35),
    NORMAL(0.86, 0.55, 0.50, 0.65, 0.25, 0.45),
    TOLERANT(0.76, 0.40, 0.35, 0.50, 0.38, 0.60),
}

/** Stratégie de découpage en notes distinctes (recalculable sans rechanter). */
enum class HumSegmentation(
    val pitchToleranceSemitones: Double,
    val splitRepeatedOnsets: Boolean,
    val bridgeSingleGap: Boolean,
) {
    PRECISE(0.30, splitRepeatedOnsets = true, bridgeSingleGap = false),
    STANDARD(0.42, splitRepeatedOnsets = false, bridgeSingleGap = false),
    LEGATO(0.60, splitRepeatedOnsets = false, bridgeSingleGap = true),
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
    /** Indices des notes (ordre linéaire dans [candidate]) dont la confiance acoustique reste fragile. */
    val uncertainNoteIndices: Set<Int> = emptySet(),
    /** Tonalité estimée automatiquement depuis les notes transcrites (null si vide). */
    val detectedKey: Key? = null,
    /** Tempo estimé à partir des attaques vocales (null si trop peu de notes). */
    val estimatedBpm: Int? = null,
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
        val avgConfidence: Double = 1.0,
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
        val count = if (pcm.size >= frameSize) ((pcm.size - frameSize) / hopSizeSamples) + 1 else 0
        val estimates = ArrayList<PitchEstimate>(count)
        val slice = FloatArray(frameSize)
        var offset = 0
        while (offset + frameSize <= pcm.size) {
            pcm.copyInto(slice, destinationOffset = 0, startIndex = offset, endIndex = offset + frameSize)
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
        sensitivity: HumSensitivity = HumSensitivity.NORMAL,
        minSegmentFrames: Int = MIN_SEGMENT_FRAMES,
        segmentation: HumSegmentation = HumSegmentation.STANDARD,
    ): MelodyTranscriptionResult {
        if (estimates.isEmpty()) {
            return MelodyTranscriptionResult(Melody(key, time, emptyList()), MelodyTranscriptionStatus.EMPTY)
        }
        val minFrames = minSegmentFrames.coerceIn(1, 12)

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
        if (segmentation.bridgeSingleGap && smoothedMidi.size >= 3) {
            for (i in 1 until smoothedMidi.lastIndex) {
                if (smoothedMidi[i] < 0 && smoothedMidi[i - 1] >= 0 && smoothedMidi[i - 1] == smoothedMidi[i + 1]) {
                    smoothedMidi[i] = smoothedMidi[i - 1]
                }
            }
        }

        // 2. Découpage en segments (notes / silences) avec tolérance au vibrato et détection d'attaques répétées
        val segments = mutableListOf<RawSegment>()
        var currentMidi: Int? = if (smoothedMidi[0] >= 0) smoothedMidi[0] else null
        var currentCount = 1
        var confSum = if (currentMidi != null) estimates[0].confidence else 0.0
        var segmentPeakRms = if (currentMidi != null) estimates[0].rms else 0.0
        var dippedBelowOnset = false

        for (i in 1 until smoothedMidi.size) {
            val m = if (smoothedMidi[i] >= 0) smoothedMidi[i] else null
            val rms = estimates[i].rms
            val reattack = segmentation.splitRepeatedOnsets &&
                currentMidi != null && m == currentMidi &&
                currentCount >= minFrames &&
                dippedBelowOnset && rms >= segmentPeakRms * 0.72
            val sameState = !reattack && when {
                currentMidi == null && m == null -> true
                currentMidi != null && m != null -> {
                    val est = estimates[i].midiFloat
                    m == currentMidi || (est != null && abs(est - currentMidi) < segmentation.pitchToleranceSemitones)
                }
                else -> false
            }
            if (sameState) {
                currentCount++
                if (m != null) {
                    confSum += estimates[i].confidence
                    if (rms > segmentPeakRms) segmentPeakRms = rms
                    if (rms < segmentPeakRms * 0.45) dippedBelowOnset = true
                }
            } else {
                segments += RawSegment(currentMidi, currentCount, if (currentMidi != null) confSum / currentCount else 1.0)
                currentMidi = m
                currentCount = 1
                confSum = if (m != null) estimates[i].confidence else 0.0
                segmentPeakRms = if (m != null) rms else 0.0
                dippedBelowOnset = false
            }
        }
        segments += RawSegment(currentMidi, currentCount, if (currentMidi != null) confSum / currentCount else 1.0)

        // Supprimer les micro-artefacts (< minFrames trames) et les silences de bord
        val cleaned = segments
            .filter { it.frameCount >= minFrames }
            .dropWhile { it.midi == null }
            .dropLastWhile { it.midi == null }

        val quality = assessQuality(estimates, smoothedMidi, cleaned, sensitivity)
        val empty = Melody(key, time, emptyList())
        val restored = if (cleaned.any { it.midi != null }) restoreOctaveGlitches(segments, minFrames) else emptyList()
        val (built, uncertain) = if (restored.isNotEmpty()) {
            buildMelodyWithConfidence(restored, bpm, time, key, grid)
        } else {
            empty to emptySet()
        }
        val detectedKey = if (built.measures.any { m -> m.events.any { it is Note } }) {
            MusicTheory.detectKey(built)
        } else {
            null
        }
        val estimatedBpm = estimateTempoFromSegments(restored)
        val reliable = quality.status == MelodyTranscriptionStatus.RELIABLE
        return MelodyTranscriptionResult(
            melody = if (reliable) built else empty,
            status = quality.status,
            voicedFrameCount = quality.voicedFrameCount,
            activeFrameCount = quality.activeFrameCount,
            averageConfidence = quality.averageConfidence,
            candidate = built,
            uncertainNoteIndices = uncertain,
            detectedKey = detectedKey,
            estimatedBpm = estimatedBpm,
        )
    }

    private fun estimateTempoFromSegments(segments: List<RawSegment>): Int? {
        val noteDurations = segments.filter { it.midi != null && it.frameCount >= MIN_SEGMENT_FRAMES }
            .map { it.frameCount * (hopSizeSamples.toDouble() / detector.sampleRate) }
            .filter { it in 0.18..1.8 }
        if (noteDurations.size < 3) return null
        val sorted = noteDurations.sorted()
        val medianSec = sorted[sorted.size / 2]
        var candidateBpm = 60.0 / medianSec
        while (candidateBpm < 65.0) candidateBpm *= 2.0
        while (candidateBpm > 160.0) candidateBpm /= 2.0
        return candidateBpm.roundToInt().coerceIn(40, 220)
    }

    private fun restoreOctaveGlitches(segments: List<RawSegment>, minFrames: Int = MIN_SEGMENT_FRAMES): List<RawSegment> =
        segments.mapIndexedNotNull { index, segment ->
            if (segment.frameCount >= minFrames) return@mapIndexedNotNull segment
            val midi = segment.midi ?: return@mapIndexedNotNull null
            val before = segments.getOrNull(index - 1) ?: return@mapIndexedNotNull null
            val after = segments.getOrNull(index + 1) ?: return@mapIndexedNotNull null
            val held = before.midi ?: return@mapIndexedNotNull null
            if (held == after.midi && before.frameCount >= minFrames && after.frameCount >= minFrames && abs(midi - held) == 12) {
                segment.copy(midi = held)
            } else null
        }.dropWhile { it.midi == null }.dropLastWhile { it.midi == null }

    private fun buildMelodyWithConfidence(
        cleaned: List<RawSegment>,
        bpm: Int,
        time: TimeSignature,
        key: Key,
        grid: Fraction,
    ): Pair<Melody, Set<Int>> {
        // Fusionner les segments consécutifs identiques après nettoyage
        val merged = mutableListOf<RawSegment>()
        for (seg in cleaned) {
            val prev = merged.lastOrNull()
            if (prev != null && prev.midi == seg.midi) {
                val total = prev.frameCount + seg.frameCount
                val weightedConf = (prev.avgConfidence * prev.frameCount + seg.avgConfidence * seg.frameCount) / total
                merged[merged.lastIndex] = prev.copy(frameCount = total, avgConfidence = weightedConf)
            } else {
                merged += seg
            }
        }

        val secondsPerFrame = hopSizeSamples.toDouble() / detector.sampleRate
        val secondsPerWholeNote = (60.0 / bpm.coerceIn(30, 240)) * 4.0
        val gridValue = grid.numerator.toDouble() / grid.denominator.toDouble()

        val events = mutableListOf<Event>()
        val uncertain = mutableSetOf<Int>()
        var noteIndex = 0
        for (seg in merged) {
            val wholeFraction = (seg.frameCount * secondsPerFrame) / secondsPerWholeNote
            val steps = (wholeFraction / gridValue).roundToInt().coerceAtLeast(1)
            val quantized = quantizeDuration(steps, grid)
            val event: Event = if (seg.midi != null) {
                if (seg.avgConfidence < UNCERTAIN_NOTE_CONFIDENCE) {
                    uncertain += noteIndex
                }
                noteIndex++
                Note(spellMidi(seg.midi, key), quantized)
            } else {
                Rest(quantized)
            }
            events += event
        }

        return packIntoMeasures(events, time, key) to uncertain
    }

    private fun assessQuality(
        estimates: List<PitchEstimate>,
        smoothedMidi: IntArray,
        cleaned: List<RawSegment>,
        sensitivity: HumSensitivity = HumSensitivity.NORMAL,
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

        val isReliable = averageConfidence >= sensitivity.minAverageConfidence &&
            voicedRatio >= sensitivity.minVoicedRatio &&
            keptActiveRatio >= sensitivity.minKeptActiveRatio &&
            keptVoicedRatio >= sensitivity.minKeptVoicedRatio &&
            smoothedJumpRatio <= sensitivity.maxSmoothedJumpRatio &&
            rawJumpRatio <= sensitivity.maxRawJumpRatio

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
        private const val UNCERTAIN_NOTE_CONFIDENCE = 0.90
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
