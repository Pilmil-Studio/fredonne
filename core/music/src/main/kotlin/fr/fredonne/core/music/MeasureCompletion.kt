package fr.fredonne.core.music

data class MeasureCompletion(
    val missing: Fraction,
    val appendedRests: List<Rest>?,
    val extendedLastNote: Note?,
)

private val restValues = listOf(
    Durations.WHOLE,
    Durations.HALF,
    Durations.QUARTER,
    Durations.EIGHTH,
    Durations.SIXTEENTH,
    Durations.THIRTY_SECOND,
)

private val writtenNoteValues = restValues + restValues.drop(1).map(Durations::dotted)

/** Même convention que la gravure des ligatures pour une première mesure courte. */
fun Melody.hasPossiblePickup(): Boolean {
    val first = measures.firstOrNull() ?: return false
    return first.events.isNotEmpty() &&
        measures.getOrNull(1)?.events?.isNotEmpty() == true &&
        first.events.fold(Fraction.ZERO) { sum, event -> sum + event.length } < time.measureLength
}

fun Melody.measureCompletion(measureIndex: Int): MeasureCompletion? {
    val measure = measures.getOrNull(measureIndex) ?: return null

    val total = measure.events.fold(Fraction.ZERO) { sum, event -> sum + event.length }
    val missing = time.measureLength - total
    if (missing <= Fraction.ZERO) return null

    val lastNote = measure.events.lastOrNull() as? Note
    val extendedNote = lastNote?.takeIf { it.tuplet == null }?.let {
        val written = it.written + missing
        if (written in writtenNoteValues) it.copy(written = written) else null
    }
    return MeasureCompletion(missing, splitRests(missing), extendedNote)
}

private fun splitRests(missing: Fraction): List<Rest>? {
    // Un chiffrage importé peut être arbitrairement grand.
    if (missing > Fraction.of(32, 1)) return null
    val units = missing / Durations.THIRTY_SECOND
    if (units.denominator != 1L) return null

    val rests = mutableListOf<Rest>()
    var remaining = missing
    for (duration in restValues) {
        while (remaining >= duration) {
            rests += Rest(duration)
            remaining -= duration
        }
    }
    return rests
}
