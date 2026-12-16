package fr.fredonne.core.music

import kotlin.math.abs

/**
 * Partie d'un ensemble : [melody] est en sons réels, déjà décalée de [octaveShift] octaves
 * pour tenir dans la tessiture de [instrument]. La transposition écrite reste celle de
 * l'instrument (appliquée à l'export). [instrument] nul : partition de référence, inchangée.
 */
data class EnsemblePart(val instrument: Instrument?, val octaveShift: Int, val melody: Melody)

private const val MAX_OCTAVE_SHIFT = 4

/**
 * Référence en sons réels, puis une partie par instrument. Chaque partie est décalée d'un nombre
 * entier d'octaves (la hauteur relative ne change pas) : celui qui laisse le moins de notes hors
 * tessiture, à égalité le plus proche de zéro, puis le plus grave.
 */
fun ensembleParts(melody: Melody, instruments: List<Instrument>): List<EnsemblePart> {
    val midis = melody.measures.flatMap { it.events }.filterIsInstance<Note>().map { it.pitch.midi }
    val reference = EnsemblePart(null, 0, melody)
    val parts = instruments.map { instrument ->
        val shift = (-MAX_OCTAVE_SHIFT..MAX_OCTAVE_SHIFT).minWithOrNull(
            compareBy<Int> { k -> excess(midis, k * 12, instrument) }.thenBy { abs(it) }.thenBy { it },
        ) ?: 0
        val shifted = if (shift == 0) melody else melody.transposed(Interval(7 * shift, 12 * shift))
        EnsemblePart(instrument, shift, shifted)
    }
    return listOf(reference) + parts
}

/** Somme des dépassements de tessiture, en demi-tons, une fois décalé de [offset] demi-tons. */
private fun excess(midis: List<Int>, offset: Int, instrument: Instrument): Int {
    val low = instrument.soundingLow.midi
    val high = instrument.soundingHigh.midi
    return midis.sumOf { m ->
        val s = m + offset
        when {
            s < low -> low - s
            s > high -> s - high
            else -> 0
        }
    }
}
