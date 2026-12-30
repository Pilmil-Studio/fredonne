package fr.fredonne.core.music

/** Chiffrage de mesure : [beats] temps de valeur 1/[unit] de ronde (3/4, 6/8, 5/8, 7/8, 5/4...). */
data class TimeSignature(
    val beats: Int,
    val unit: Int,
    val grouping: List<Int> = emptyList(),
) {
    init {
        require(beats > 0) { "Nombre de temps invalide : $beats" }
        require(unit in setOf(1, 2, 4, 8, 16, 32, 64)) { "Unité de temps invalide : $unit" }
        if (grouping.isNotEmpty()) {
            require(grouping.all { it > 0 } && grouping.sum() == beats) {
                "Groupement rythmique invalide $grouping pour $beats/$unit"
            }
        }
    }

    /** Durée d'une mesure complète, en fraction de ronde. */
    val measureLength: Fraction get() = Fraction.of(beats, unit)

    /** Découpage effectif en sous-groupes de temps (ligatures et accents secondaires). */
    val effectiveGrouping: List<Int>
        get() = when {
            grouping.isNotEmpty() -> grouping
            beats == 5 && unit == 8 -> listOf(2, 3)
            beats == 7 && unit == 8 -> listOf(2, 2, 3)
            beats == 11 && unit == 8 -> listOf(3, 3, 3, 2)
            beats == 5 && unit == 4 -> listOf(3, 2)
            beats == 7 && unit == 4 -> listOf(4, 3)
            unit >= 8 && beats % 3 == 0 -> List(beats / 3) { 3 }
            unit >= 8 && beats % 2 == 0 -> List(beats / 2) { 2 }
            unit >= 8 && beats > 1 -> List(beats / 2 - 1) { 2 } + listOf(3)
            else -> List(beats) { 1 }
        }
}

/** Division irrégulière éventuellement imbriquée : [actual] notes jouées à la place de [normal] (triolet = 3 pour 2). */
data class Tuplet(
    val actual: Int,
    val normal: Int,
    val parent: Tuplet? = null,
) {
    init {
        require(actual > 0 && normal > 0) { "Tuplet invalide : $actual pour $normal" }
        require(depth <= MAX_NESTING_DEPTH) { "Imbrication de tuplets trop profonde ($depth > $MAX_NESTING_DEPTH)" }
    }

    val depth: Int get() = 1 + (parent?.depth ?: 0)

    val ownFactor: Fraction get() = Fraction.of(normal, actual)

    val factor: Fraction get() = parent?.let { ownFactor * it.factor } ?: ownFactor

    /** Libellé compact de la chaîne d'imbrication (ex. `3`, `5:3`). */
    val displayLabel: String get() = if (parent == null) "$actual" else "${parent.displayLabel}:$actual"

    /** Retourne la chaîne de tuplets de l'englobant vers le plus interne. */
    fun chainOuterToInner(): List<Tuplet> {
        val result = mutableListOf<Tuplet>()
        var cur: Tuplet? = this
        while (cur != null) {
            result += cur
            cur = cur.parent
        }
        return result.asReversed()
    }

    companion object {
        const val MAX_NESTING_DEPTH = 4

        /** Crée un tuplet [inner] imbriqué à l'intérieur de [outer]. */
        fun nested(outer: Tuplet, inner: Tuplet): Tuplet = inner.copy(parent = outer)
    }
}

enum class Articulation(val symbol: String) {
    NONE(""),
    STACCATO("."),
    TENUTO("—"),
    ACCENT(">"),
}

enum class DynamicMark(val label: String, val velocity: Int, val gain: Double) {
    PP("pp", 42, 0.52),
    P("p", 58, 0.68),
    MP("mp", 74, 0.84),
    MF("mf", 88, 1.00),
    F("f", 104, 1.18),
    FF("ff", 118, 1.32),
    ;

    companion object {
        fun fromLabel(label: String?): DynamicMark? =
            entries.firstOrNull { it.label.equals(label?.trim(), ignoreCase = true) }
    }
}

sealed interface Event {
    /** Valeur écrite, en fraction de ronde, sans tenir compte du tuplet. */
    val written: Fraction
    val tuplet: Tuplet?

    /** Durée réelle dans la mesure. */
    val length: Fraction get() = tuplet?.let { written * it.factor } ?: written
}

data class Note(
    val pitch: Pitch,
    override val written: Fraction,
    override val tuplet: Tuplet? = null,
    val lyric: String? = null,
    val breathMark: Boolean = false,
    val keepAccidental: Boolean = false,
    val tieStart: Boolean = false,
    val slurStart: Boolean = false,
    val slurEnd: Boolean = false,
    val articulation: Articulation = Articulation.NONE,
    val dynamic: DynamicMark? = null,
    val chordSymbol: String? = null,
) : Event

data class Rest(
    override val written: Fraction,
    override val tuplet: Tuplet? = null,
) : Event

data class Measure(
    val events: List<Event>,
    val repeatStart: Boolean = false,
    val repeatEnd: Boolean = false,
    val voltaEnding: Int? = null,
    val rehearsalMark: String? = null,
    val metricModulation: MetricModulation? = null,
    val timeSignatureOverride: TimeSignature? = null,
)

/**
 * Mélodie à une voix. Les hauteurs sont en sons réels (ton de concert) ; la transposition
 * propre à un instrument ne s'applique qu'à l'affichage et à l'export.
 */
data class Melody(val key: Key, val time: TimeSignature, val measures: List<Measure>) {

    /** Chiffrage actif à la mesure [measureIndex] en tenant compte des changements métriques. */
    fun effectiveTimeAt(measureIndex: Int): TimeSignature {
        var current = time
        val limit = measureIndex.coerceAtMost(measures.lastIndex)
        for (i in 0..limit) {
            val m = measures[i]
            val override = m.metricModulation?.newTimeSignature ?: m.timeSignatureOverride
            if (override != null) current = override
        }
        return current
    }

    /** Tempo exact (en [Fraction]) actif à la mesure [measureIndex] depuis [baseBpm]. */
    fun effectiveTempoAt(measureIndex: Int, baseBpm: Int): Fraction {
        var current = Fraction.of(baseBpm.coerceIn(20, 400))
        val limit = measureIndex.coerceAtMost(measures.lastIndex)
        for (i in 0..limit) {
            val mod = measures[i].metricModulation ?: continue
            current = mod.modulatedBpm(current)
        }
        return current
    }
}

/** Transpose toute la mélodie : notes, accords et armure. */
fun Melody.transposed(interval: Interval): Melody = copy(
    key = key.transposed(interval),
    measures = measures.map { measure ->
        measure.copy(
            events = measure.events.map { event ->
                if (event is Note) {
                    event.copy(
                        pitch = event.pitch.transpose(interval),
                        chordSymbol = event.chordSymbol?.let { transposeChordSymbol(it, interval) },
                    )
                } else {
                    event
                }
            },
        )
    },
)
