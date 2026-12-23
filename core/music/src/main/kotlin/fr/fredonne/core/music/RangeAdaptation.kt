package fr.fredonne.core.music

import kotlin.math.abs

/**
 * Proposition d'adaptation d'octave pour ramener une mélodie (en sons réels) dans la tessiture
 * d'un [Instrument]. Pure et réversible : ne modifie jamais la mélodie source.
 */
data class RangeAdaptation(
    val tooLowCount: Int,
    val tooHighCount: Int,
    val octaveShift: Int,
    val remainingOutOfRange: Int,
    val adaptedMelody: Melody,
) {
    val outOfRangeCount: Int get() = tooLowCount + tooHighCount
}

private const val MAX_RANGE_OCTAVE_SHIFT = 4

/**
 * Analyse la mélodie (en sons réels) vis-à-vis de la tessiture de [instrument] et propose le
 * décalage d'un nombre entier d'octaves qui minimise le nombre de notes hors tessiture, puis
 * l'excès total en demi-tons, puis l'amplitude du décalage (0 privilégié à égalité), puis le
 * registre le plus grave. Retourne `null` si toutes les notes sont déjà dans la tessiture.
 */
fun Melody.suggestRangeAdaptation(instrument: Instrument): RangeAdaptation? {
    val low = instrument.soundingLow.midi
    val high = instrument.soundingHigh.midi
    val midis = measures.flatMap { it.events }.filterIsInstance<Note>().map { it.pitch.midi }
    val tooLow = midis.count { it < low }
    val tooHigh = midis.count { it > high }
    if (tooLow + tooHigh == 0) return null

    fun outCount(shift: Int): Int {
        val offset = shift * 12
        return midis.count { m ->
            val shifted = m + offset
            shifted < low || shifted > high
        }
    }

    fun excessSemitones(shift: Int): Int {
        val offset = shift * 12
        return midis.sumOf { m ->
            val shifted = m + offset
            when {
                shifted < low -> low - shifted
                shifted > high -> shifted - high
                else -> 0
            }
        }
    }

    val bestShift = (-MAX_RANGE_OCTAVE_SHIFT..MAX_RANGE_OCTAVE_SHIFT).minWithOrNull(
        compareBy<Int> { outCount(it) }
            .thenBy { excessSemitones(it) }
            .thenBy { abs(it) }
            .thenBy { it },
    ) ?: 0

    val adapted = if (bestShift == 0) {
        this
    } else {
        transposed(Interval(7 * bestShift, 12 * bestShift))
    }
    return RangeAdaptation(
        tooLowCount = tooLow,
        tooHighCount = tooHigh,
        octaveShift = bestShift,
        remainingOutOfRange = outCount(bestShift),
        adaptedMelody = adapted,
    )
}
