package fr.fredonne.core.music

/** Chiffrage de mesure : [beats] temps de valeur 1/[unit] de ronde (3/4, 6/8, 5/16...). */
data class TimeSignature(val beats: Int, val unit: Int) {
    init {
        require(beats > 0) { "Nombre de temps invalide : $beats" }
        require(unit in setOf(1, 2, 4, 8, 16, 32, 64)) { "Unité de temps invalide : $unit" }
    }

    /** Durée d'une mesure complète, en fraction de ronde. */
    val measureLength: Fraction get() = Fraction.of(beats, unit)
}

/** Division irrégulière : [actual] notes jouées à la place de [normal] (triolet = 3 pour 2). */
data class Tuplet(val actual: Int, val normal: Int) {
    init {
        require(actual > 0 && normal > 0) { "Tuplet invalide : $actual pour $normal" }
    }

    val factor: Fraction get() = Fraction.of(normal, actual)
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
)

/**
 * Mélodie à une voix. Les hauteurs sont en sons réels (ton de concert) ; la transposition
 * propre à un instrument ne s'applique qu'à l'affichage et à l'export.
 */
data class Melody(val key: Key, val time: TimeSignature, val measures: List<Measure>)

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
