package fr.fredonne.core.music

/** Note d'un groupe ligaturé ; [hookForward] oriente une ligature partielle isolée. */
data class BeamedNote(val eventIndex: Int, val beams: Int, val hookForward: Boolean)

/** Axe médian d'une barre de ligature, dans un repère dont l'axe vertical monte. */
data class BeamSegment(val startX: Float, val startY: Float, val endX: Float, val endY: Float)

data class BeamLayout(val stemEndYs: List<Float>, val segments: List<BeamSegment>, val thickness: Float)

/** Nombre de crochets ou de ligatures d'une valeur écrite (pointée ou non). */
fun flagCount(written: Fraction): Int = when {
    written >= Durations.QUARTER -> 0
    written >= Durations.EIGHTH -> 1
    written >= Durations.SIXTEENTH -> 2
    written >= Durations.THIRTY_SECOND -> 3
    else -> 4
}

/**
 * Groupes d'au moins deux notes consécutives à ligaturer dans une mesure. Un silence, une valeur
 * longue ou un changement de temps coupe le groupe ; les autres croches gardent leur crochet.
 */
fun Melody.beamGroups(measureIndex: Int): List<List<BeamedNote>> {
    val events = measures.getOrNull(measureIndex)?.events ?: return emptyList()
    val total = events.fold(Fraction.ZERO) { sum, event -> sum + event.length }
    // Une levée se cale sur la fin de la mesure.
    val isPickup = measureIndex == 0 && total < time.measureLength &&
        measures.getOrNull(1)?.events?.isNotEmpty() == true
    var onset = if (isPickup) time.measureLength - total else Fraction.ZERO

    val groups = mutableListOf<List<BeamedNote>>()
    var current = mutableListOf<BeamedNote>()
    var currentBeat = -1L
    fun flush() {
        if (current.size > 1) groups += current
        current = mutableListOf()
    }

    events.forEachIndexed { index, event ->
        val start = onset
        val end = start + event.length
        onset = end
        val beams = flagCount(event.written)
        val beat = time.beamBeat(start)
        if (event !is Note || beams == 0 || end > time.beamBeatEnd(beat)) {
            flush()
        } else {
            if (beat != currentBeat) flush()
            currentBeat = beat
            // Sur un temps fort de la valeur supérieure, la barre partielle regarde vers la suite.
            val position = start / (event.length * Fraction.of(2))
            current.add(BeamedNote(index, beams, hookForward = position.denominator == 1L))
        }
    }
    flush()
    return groups
}

/** La note la plus éloignée de la ligne médiane (position 0) impose le sens ; à égalité, vers le bas. */
fun beamStemUp(positionsFromMiddle: List<Int>): Boolean =
    -(positionsFromMiddle.minOrNull() ?: 0) > (positionsFromMiddle.maxOrNull() ?: 0)

/**
 * Hampes et barres d'un groupe, à partir des abscisses réelles des hampes et des ordonnées des têtes.
 * Toutes les cotes sont dans la même unité, l'axe vertical montant.
 */
fun layoutBeam(
    notes: List<BeamedNote>,
    stemXs: List<Float>,
    headYs: List<Float>,
    stemUp: Boolean,
    spacing: Float,
    stemLength: Float,
    stemWidth: Float,
): BeamLayout {
    require(notes.size > 1 && notes.size == stemXs.size && notes.size == headYs.size)
    val direction = if (stemUp) 1f else -1f
    val thickness = spacing * 0.5f
    val levelGap = spacing * 0.75f

    // Pente limitée à un interligne ; horizontale si une note intérieure dépasse les extrémités.
    val outerEnd = maxOf(headYs.first() * direction, headYs.last() * direction)
    val concave = headYs.subList(1, headYs.lastIndex).any { it * direction > outerEnd }
    val span = stemXs.last() - stemXs.first()
    val slope = if (concave || span <= 0f) {
        0f
    } else {
        (headYs.last() - headYs.first()).coerceIn(-spacing, spacing) / span
    }
    val origin = stemXs.first()
    val intercept = direction * notes.indices.maxOf { i ->
        val length = stemLength + maxOf(0, notes[i].beams - 2) * levelGap
        direction * (headYs[i] - slope * (stemXs[i] - origin)) + length
    }
    fun edgeY(x: Float) = intercept + slope * (x - origin)

    val segments = mutableListOf<BeamSegment>()
    for (level in 1..notes.maxOf { it.beams }) {
        val inset = direction * (thickness / 2f + (level - 1) * levelGap)
        fun add(fromX: Float, toX: Float) {
            segments += BeamSegment(fromX, edgeY(fromX) - inset, toX, edgeY(toX) - inset)
        }
        var first = 0
        while (first < notes.size) {
            if (notes[first].beams < level) {
                first++
                continue
            }
            var last = first
            while (last < notes.lastIndex && notes[last + 1].beams >= level) last++
            val x = stemXs[first]
            if (last > first) {
                add(x - stemWidth / 2f, stemXs[last] + stemWidth / 2f)
            } else {
                val forward = first == 0 || (first < notes.lastIndex && notes[first].hookForward)
                val neighbour = stemXs[if (forward) first + 1 else first - 1]
                val hook = minOf(spacing, kotlin.math.abs(neighbour - x) / 2f)
                if (forward) add(x - stemWidth / 2f, x + hook) else add(x - hook, x + stemWidth / 2f)
            }
            first = last + 1
        }
    }
    return BeamLayout(stemXs.map(::edgeY), segments, thickness)
}

/** Longueur d'un temps de ligature : ternaire, par deux en mètre irrégulier, sinon l'unité. */
private val TimeSignature.beamSpan: Fraction
    get() = when {
        unit >= 8 -> Fraction.of(if (beats % 3 == 0) 3 else 2, unit)
        else -> Fraction.of(1, maxOf(unit, 2))
    }

/** En 5/8 ou 7/8, l'unité restante rejoint le dernier groupe de deux. */
private val TimeSignature.mergesLastUnit: Boolean
    get() = unit >= 8 && beats % 3 != 0 && beats % 2 == 1 && beats > 1

private fun TimeSignature.beamBeat(onset: Fraction): Long {
    val ratio = onset / beamSpan
    val beat = ratio.numerator / ratio.denominator
    return if (mergesLastUnit && onset < measureLength && beat == (beats / 2).toLong()) beat - 1 else beat
}

private fun TimeSignature.beamBeatEnd(beat: Long): Fraction =
    if (mergesLastUnit && beat == (beats / 2 - 1).toLong()) {
        measureLength
    } else {
        beamSpan * Fraction.of(beat + 1, 1L)
    }
