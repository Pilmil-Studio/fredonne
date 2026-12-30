package fr.fredonne.core.music

/**
 * Modulation métrique exacte : la figure [previousValue] de la métrique précédente
 * devient égale à la figure [nextValue] dans la nouvelle métrique.
 *
 * Exemple : noire pointée (`3/8`) = noire (`1/4`) -> rapport exact `2/3` (`120 BPM` -> `80 BPM`).
 */
data class MetricModulation(
    val previousValue: Fraction,
    val nextValue: Fraction,
    val newTimeSignature: TimeSignature? = null,
) {
    init {
        require(previousValue > Fraction.ZERO) { "La valeur précédente doit être > 0 : $previousValue" }
        require(nextValue > Fraction.ZERO) { "La valeur suivante doit être > 0 : $nextValue" }
    }

    /** Multiplicateur exact appliqué au tempo (en noires par minute) lors de la modulation. */
    val tempoRatio: Fraction get() = nextValue / previousValue

    /** Calcule le nouveau tempo exact en fraction à partir du tempo précédent. */
    fun modulatedBpm(previousBpm: Fraction): Fraction = previousBpm * tempoRatio

    /** Libellé lisible pour l'interface (symboles musicaux Unicode). */
    fun label(): String = "${formatBeatSymbol(previousValue)} = ${formatBeatSymbol(nextValue)}"

    /** Libellé ASCII sûr pour l'encodage WinAnsi des polices standard PDF. */
    fun asciiLabel(): String = "${formatAsciiValue(previousValue)} = ${formatAsciiValue(nextValue)}"

    companion object {
        val DOTTED_QUARTER_TO_QUARTER = MetricModulation(Fraction.of(3, 8), Fraction.of(1, 4))
        val QUARTER_TO_DOTTED_QUARTER = MetricModulation(Fraction.of(1, 4), Fraction.of(3, 8))
        val TRIPLET_EIGHTH_TO_EIGHTH = MetricModulation(Fraction.of(1, 12), Fraction.of(1, 8))
        val EIGHTH_TO_TRIPLET_EIGHTH = MetricModulation(Fraction.of(1, 8), Fraction.of(1, 12))
        val HALF_TO_QUARTER = MetricModulation(Fraction.of(1, 2), Fraction.of(1, 4))
        val QUARTER_TO_HALF = MetricModulation(Fraction.of(1, 4), Fraction.of(1, 2))

        fun formatBeatSymbol(value: Fraction): String = when (value) {
            Fraction.of(1, 1) -> "𝅝"
            Fraction.of(3, 4) -> "𝅗𝅥."
            Fraction.of(1, 2) -> "𝅗𝅥"
            Fraction.of(3, 8) -> "♩."
            Fraction.of(1, 4) -> "♩"
            Fraction.of(3, 16) -> "♪."
            Fraction.of(1, 8) -> "♪"
            Fraction.of(1, 12) -> "♪₃"
            Fraction.of(1, 6) -> "♩₃"
            Fraction.of(1, 16) -> "𝅘𝅥𝅯"
            else -> "$value"
        }

        fun formatAsciiValue(value: Fraction): String = when (value) {
            Fraction.of(1, 1) -> "1/1"
            Fraction.of(3, 4) -> "1/2."
            Fraction.of(1, 2) -> "1/2"
            Fraction.of(3, 8) -> "1/4."
            Fraction.of(1, 4) -> "1/4"
            Fraction.of(3, 16) -> "1/8."
            Fraction.of(1, 8) -> "1/8"
            Fraction.of(1, 12) -> "1/8(3)"
            Fraction.of(1, 6) -> "1/4(3)"
            Fraction.of(1, 16) -> "1/16"
            else -> "$value"
        }
    }
}
