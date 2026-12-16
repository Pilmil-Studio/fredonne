package fr.fredonne.app

import fr.fredonne.core.music.TimeSignature
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.roundToLong
import kotlin.math.sin

/** Clics ajoutés à la lecture : [countInBars] mesures de décompte avant la mélodie, puis métronome optionnel. */
data class ClickOptions(
    val countInBars: Int = 0,
    val metronome: Boolean = false,
) {
    val isActive: Boolean get() = countInBars > 0 || metronome
}

/** Mesure composée (6/8, 9/8, 12/8…) : une pulsation par noire pointée. */
internal fun TimeSignature.isCompound(): Boolean = unit == 8 && beats > 3 && beats % 3 == 0

/** Durée d'une mesure en millisecondes ; [bpm] est à la noire, comme dans `synthesizeMelody`. */
internal fun measureDurationMs(time: TimeSignature, bpm: Int): Double =
    time.beats * (240_000.0 / bpm.coerceAtLeast(30)) / time.unit

/**
 * Instants des clics sur [bars] mesures à partir de 0, avec leur accentuation (premier temps).
 * Un clic par unité de la mesure, ou par noire pointée en mesure composée.
 */
fun clickTimesMs(time: TimeSignature, bpm: Int, bars: Int): List<Pair<Long, Boolean>> {
    if (bars <= 0) return emptyList()
    val pulsesPerBar = if (time.isCompound()) time.beats / 3 else time.beats
    val intervalMs = measureDurationMs(time, bpm) / pulsesPerBar
    return List(bars * pulsesPerBar) { index ->
        (index * intervalMs).roundToLong() to (index % pulsesPerBar == 0)
    }
}

internal object ClickSound {
    private const val DURATION_MS = 35
    private const val ACCENT_HZ = 2_500.0
    private const val NORMAL_HZ = 1_700.0
    private const val ACCENT_GAIN = 0.45
    private const val NORMAL_GAIN = 0.30

    fun render(accent: Boolean): FloatArray {
        val count = (ToneSynthesizer.SAMPLE_RATE * DURATION_MS) / 1000
        val freq = if (accent) ACCENT_HZ else NORMAL_HZ
        val gain = if (accent) ACCENT_GAIN else NORMAL_GAIN
        val attack = (ToneSynthesizer.SAMPLE_RATE / 1000).coerceAtLeast(1)
        return FloatArray(count) { i ->
            val t = i.toDouble() / ToneSynthesizer.SAMPLE_RATE
            val env = exp(-t / 0.007) * if (i < attack) i.toDouble() / attack else 1.0
            (sin(2.0 * PI * freq * t) * env * gain).toFloat()
        }
    }
}
