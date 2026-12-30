package fr.fredonne.core.music

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.TimeSource

/**
 * Suite de benchmarks automatisés reproductibles :
 * - Précision hauteurs (>95 %) et rythme sur voix synthétiques multi-registres
 * - Latence de transcription 20 s (<3 s) et prise 60 s (<8 s)
 * - Régularité du métronome sur 100 mesures (30..240 BPM, métriques simples/composées/irrégulières)
 * - Fidélité des allers-retours MusicXML 4.0 / .mxl (20 instruments, 2 voix, accords, métriques irrégulières, modulations, tuplets imbriqués).
 */
class BenchmarkSuiteTest {

    private data class VoiceSpec(val name: String, val midis: List<Int>, val vibratoCents: Double = 0.0, val noise: Double = 0.0)

    @Test
    fun benchmarkDicteeMultiRegistresEtDuree() {
        val voices = listOf(
            VoiceSpec("soprano", listOf(72, 74, 76, 77, 79, 77, 76, 72)),
            VoiceSpec("alto", listOf(60, 62, 64, 65, 67, 65, 64, 60)),
            VoiceSpec("tenor", listOf(55, 57, 59, 60, 62, 60, 59, 55)),
            VoiceSpec("basse", listOf(45, 47, 48, 50, 52, 50, 48, 45)),
            VoiceSpec("vibrato", listOf(62, 64, 66, 67, 69, 67, 66, 62), vibratoCents = 25.0),
            VoiceSpec("bruit", listOf(60, 64, 67, 64, 62, 65, 67, 72), noise = 0.05),
        )
        val transcriber = AudioMelodyTranscriber()
        var matchedNotes = 0
        var totalNotes = 0
        var matchedRhythm = 0
        var totalEvents = 0

        for (spec in voices) {
            val pcm = synthesizeNotes(spec.midis, quartersPerNote = 1, bpm = 120, vibratoCents = spec.vibratoCents, noise = spec.noise)
            val result = transcriber.transcribePcmWithStatus(pcm, bpm = 120, grid = Fraction.of(1, 8))
            assertEquals(MelodyTranscriptionStatus.RELIABLE, result.status, "Cas ${spec.name} doit être fiable")
            val events = result.melody.measures.flatMap { it.events }
            val gotMidis = events.filterIsInstance<Note>().map { it.pitch.midi }
            totalNotes += maxOf(spec.midis.size, gotMidis.size)
            matchedNotes += spec.midis.zip(gotMidis).count { (a, b) -> a == b }
            val expectedDurs = List(spec.midis.size) { Durations.QUARTER }
            val gotDurs = events.map { it.length }
            totalEvents += maxOf(expectedDurs.size, gotDurs.size)
            matchedRhythm += expectedDurs.zip(gotDurs).count { (a, b) -> a == b }
        }

        val pitchAcc = matchedNotes.toDouble() / totalNotes
        val rhythmAcc = matchedRhythm.toDouble() / totalEvents
        println("BENCHMARK_METRIC suite=dictee_voix hauteurs_pct=${formatFixed(pitchAcc * 100, 2)} rythme_pct=${formatFixed(rhythmAcc * 100, 2)} notes=$matchedNotes/$totalNotes")
        assertTrue(pitchAcc > 0.95, "Précision hauteurs trop basse : $pitchAcc")
        assertTrue(rhythmAcc >= 0.90, "Précision rythme trop basse : $rhythmAcc")

        // Prise synthétique de 20 s (40 noires à 120 BPM) : < 3 000 ms
        val scale20s = List(40) { i -> 60 + listOf(0, 2, 4, 5, 7, 5, 4, 2)[i % 8] }
        val pcm20s = synthesizeNotes(scale20s, quartersPerNote = 1, bpm = 120)
        val mark20 = TimeSource.Monotonic.markNow()
        val res20 = transcriber.transcribePcmWithStatus(pcm20s, bpm = 120, grid = Fraction.of(1, 8))
        val elapsed20Ms = mark20.elapsedNow().inWholeMilliseconds
        println("BENCHMARK_METRIC suite=dictee_20s ms=$elapsed20Ms statut=${res20.status} notes=${res20.melody.measures.sumOf { m -> m.events.count { it is Note } }}")
        assertEquals(MelodyTranscriptionStatus.RELIABLE, res20.status)
        assertTrue(elapsed20Ms < 3_000L, "Transcription 20 s trop lente : ${elapsed20Ms} ms")

        // Prise synthétique de 60 s (120 noires à 120 BPM) : < 8 000 ms
        val scale60s = List(120) { i -> 60 + listOf(0, 2, 4, 5, 7, 5, 4, 2)[i % 8] }
        val pcm60s = synthesizeNotes(scale60s, quartersPerNote = 1, bpm = 120)
        val mark60 = TimeSource.Monotonic.markNow()
        val res60 = transcriber.transcribePcmWithStatus(pcm60s, bpm = 120, grid = Fraction.of(1, 8))
        val elapsed60Ms = mark60.elapsedNow().inWholeMilliseconds
        println("BENCHMARK_METRIC suite=dictee_60s ms=$elapsed60Ms statut=${res60.status} notes=${res60.melody.measures.sumOf { m -> m.events.count { it is Note } }}")
        assertEquals(MelodyTranscriptionStatus.RELIABLE, res60.status)
        assertTrue(elapsed60Ms < 8_000L, "Transcription 60 s trop lente : ${elapsed60Ms} ms")
    }

    @Test
    fun benchmarkRegulariteMetronome100Mesures() {
        val signatures = listOf(
            TimeSignature(4, 4),
            TimeSignature(3, 4),
            TimeSignature(6, 8),
            TimeSignature(5, 4),
            TimeSignature(7, 8),
            TimeSignature(11, 8),
        )
        val tempos = listOf(30, 60, 96, 120, 180, 240)
        var maxJitterMs = 0.0
        for (sig in signatures) {
            for (bpm in tempos) {
                val beats = MetronomeEngine.generateBeats(sig, bpm, 100)
                val expectedInterval = MetronomeEngine.beatIntervalMs(bpm)
                for (i in beats.indices) {
                    val jitter = abs(beats[i].timestampMs - i * expectedInterval)
                    if (jitter > maxJitterMs) maxJitterMs = jitter
                }
            }
        }
        println("BENCHMARK_METRIC suite=metronome_100m max_jitter_ms=${formatFixed(maxJitterMs, 3)} cas=${signatures.size * tempos.size}")
        assertTrue(maxJitterMs <= 1.0, "Gigue métronome trop élevée : $maxJitterMs ms")
    }

    @Test
    fun benchmarkAllerRetourMusicXml40Complet() {
        val outer = Tuplet(5, 4)
        val nested = Tuplet.nested(outer, Tuplet(3, 2))
        val baseMelody = Melody(
            Key(Step.D, 0, Mode.MAJOR),
            TimeSignature(5, 8, listOf(3, 2)),
            listOf(
                Measure(
                    listOf(
                        Note(Pitch(Step.D, 4), Durations.QUARTER, chordSymbol = "Dmaj7"),
                        Note(Pitch(Step.F, 4, 1), Durations.EIGHTH, chordSymbol = "F#m7"),
                        Note(Pitch(Step.A, 4), Durations.QUARTER),
                    ),
                ),
                Measure(
                    List(3) { Note(Pitch(Step.G, 4), Durations.QUARTER, nested) } +
                        List(3) { Note(Pitch(Step.A, 4), Durations.QUARTER, outer) },
                    metricModulation = MetricModulation.DOTTED_QUARTER_TO_QUARTER.copy(newTimeSignature = TimeSignature(4, 4)),
                ),
            ),
        )
        val lower = Melody(
            Key(Step.D, 0, Mode.MAJOR),
            TimeSignature(5, 8, listOf(3, 2)),
            listOf(
                Measure(listOf(Note(Pitch(Step.D, 3), Durations.HALF), Note(Pitch(Step.A, 2), Durations.EIGHTH))),
                Measure(listOf(Note(Pitch(Step.G, 2), Durations.WHOLE)), timeSignatureOverride = TimeSignature(4, 4)),
            ),
        )

        var passed = 0
        val total = Instruments.ALL.size
        for (inst in Instruments.ALL) {
            val xml = MusicXmlCodec.export(baseMelody, inst, title = "Corpus ${inst.id}", lowerVoice = lower)
            val mxl = MxlArchive.packMusicXml(xml)
            val extracted = MxlArchive.extractScoreXml(mxl)
            val imported = MusicXmlCodec.importScore(extracted)
            val okNotes = imported.melody.measures.flatMap { it.events }.filterIsInstance<Note>().map { it.pitch.midi } ==
                baseMelody.measures.flatMap { it.events }.filterIsInstance<Note>().map { it.pitch.midi }
            val okDurs = imported.melody.measures.flatMap { it.events }.map { it.length } ==
                baseMelody.measures.flatMap { it.events }.map { it.length }
            val okChords = imported.melody.measures[0].events.filterIsInstance<Note>().map { it.chordSymbol } ==
                baseMelody.measures[0].events.filterIsInstance<Note>().map { it.chordSymbol }
            val okLower = imported.lowerVoice != null
            val okTime = imported.melody.time == baseMelody.time && imported.melody.effectiveTimeAt(1) == TimeSignature(4, 4)
            val okMod = imported.melody.measures[1].metricModulation?.tempoRatio == Fraction.of(2, 3)
            val okTuplet = imported.melody.measures[1].events.first().tuplet == nested
            if (okNotes && okDurs && okChords && okLower && okTime && okMod && okTuplet) passed++
        }
        val pct = passed.toDouble() / total
        println("BENCHMARK_METRIC suite=musicxml_mxl_roundtrip ok=$passed/$total pct=${formatFixed(pct * 100, 2)}")
        assertTrue(pct > 0.99, "Fidélité aller-retour MusicXML/MXL insuffisante : $passed/$total")
    }

    private fun synthesizeNotes(
        midis: List<Int>,
        quartersPerNote: Int,
        bpm: Int,
        vibratoCents: Double = 0.0,
        noise: Double = 0.0,
    ): FloatArray {
        val sr = 16_000
        val samplesPerNote = (sr * quartersPerNote * 60.0 / bpm).toInt()
        val out = FloatArray(midis.size * samplesPerNote)
        var seed = 424242
        var pos = 0
        for (midi in midis) {
            val hz = 440.0 * 2.0.pow((midi - 69) / 12.0)
            var phase = 0.0
            for (i in 0 until samplesPerNote) {
                val cents = vibratoCents * sin(2.0 * PI * 5.0 * i / sr)
                val voice = 0.55 * sin(phase) + 0.15 * sin(2.0 * phase)
                phase += 2.0 * PI * hz * 2.0.pow(cents / 1200.0) / sr
                seed = (seed * 1103515245 + 12345) and 0x7fffffff
                out[pos++] = (voice + noise * (2.0 * seed / Int.MAX_VALUE - 1.0)).toFloat()
            }
        }
        return out
    }

    private fun formatFixed(value: Double, decimals: Int): String {
        var factor = 1L
        repeat(decimals) { factor *= 10L }
        val scaled = kotlin.math.round(value * factor).toLong()
        val absScaled = kotlin.math.abs(scaled)
        val whole = absScaled / factor
        val frac = (absScaled % factor).toString().padStart(decimals, '0')
        val sign = if (scaled < 0L) "-" else ""
        return "$sign$whole.$frac"
    }
}
