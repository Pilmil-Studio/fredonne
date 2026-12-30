package fr.fredonne.app

import kotlin.test.Test
import kotlin.test.assertTrue
import kotlin.time.TimeSource

/** Benchmark synthétique JVM de la latence de génération audio d'une touche clavier (< 30 ms). */
class KeyboardLatencyBenchmarkTest {

    @Test
    fun benchmarkLatenceSyntheseTouche() {
        // Warmup JIT
        repeat(3) {
            ToneSynthesizer.synthesizeTone(440.0, durationMs = 200, tailMs = 80, timbre = InstrumentTimbre.WARM_KEYS)
        }
        val runs = 15
        val timingsMs = mutableListOf<Double>()
        repeat(runs) {
            val mark = TimeSource.Monotonic.markNow()
            val pcm = ToneSynthesizer.synthesizeTone(440.0, durationMs = 260, tailMs = 120, timbre = InstrumentTimbre.WARM_KEYS)
            val elapsedMs = mark.elapsedNow().inWholeMicroseconds / 1000.0
            assertTrue(pcm.isNotEmpty())
            timingsMs += elapsedMs
        }
        val sorted = timingsMs.sorted()
        val medianMs = sorted[sorted.size / 2]
        val p95Ms = sorted[((sorted.size - 1) * 0.95).toInt()]
        println("BENCHMARK_METRIC suite=clavier_synthese median_ms=${formatFixed(medianMs, 2)} p95_ms=${formatFixed(p95Ms, 2)} runs=$runs")
        assertTrue(medianMs < 30.0, "Latence médiane de synthèse trop élevée : $medianMs ms")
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
