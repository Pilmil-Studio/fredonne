package fr.fredonne.core.music

/** Un interligne vaut 250 unités. L’axe vertical monte depuis la ligne du bas. */
interface StaffOutline {
    fun moveTo(x: Int, y: Int)
    fun lineTo(x: Int, y: Int)
    fun curveTo(a: Int, b: Int, c: Int, d: Int, x: Int, y: Int)
    fun closePath()
}

enum class StaffSymbol {
    TREBLE, TREBLE_8VB, ALTO, BASS, FLAT, SHARP, NATURAL, DOUBLE_FLAT, DOUBLE_SHARP,
    WHOLE_REST, HALF_REST, QUARTER_REST, EIGHTH_REST, SIXTEENTH_REST, THIRTY_SECOND_REST;

    fun draw(outline: StaffOutline) = outline.trace(this)
}

data class PlacedSymbol(val symbol: StaffSymbol, val x: Float, val y: Float)

/** Positions et largeur en interlignes, communes à la portée interactive et au PDF. */
class StaffHeader(clef: Clef, fifths: Int) {
    private val sharp = fifths > 0
    private val positions = when (clef) {
        Clef.TREBLE, Clef.TREBLE_8VB ->
            if (sharp) listOf(8, 5, 9, 6, 3, 7, 4) else listOf(4, 7, 3, 6, 2, 5, 1)
        Clef.BASS ->
            if (sharp) listOf(6, 3, 7, 4, 1, 5, 2) else listOf(2, 5, 1, 4, 0, 3, -1)
        Clef.ALTO ->
            if (sharp) listOf(7, 4, 8, 5, 2, 6, 3) else listOf(3, 6, 2, 5, 1, 4, 0)
        Clef.TENOR ->
            if (sharp) listOf(2, 6, 3, 7, 4, 8, 5) else listOf(5, 8, 4, 7, 3, 6, 2)
    }.take(kotlin.math.abs(fifths.coerceIn(-7, 7)))

    val symbols = buildList {
        val sign = when (clef) {
            Clef.TREBLE -> StaffSymbol.TREBLE
            Clef.TREBLE_8VB -> StaffSymbol.TREBLE_8VB
            Clef.BASS -> StaffSymbol.BASS
            Clef.ALTO, Clef.TENOR -> StaffSymbol.ALTO
        }
        add(PlacedSymbol(sign, 0f, clef.line - 1f))
        positions.forEachIndexed { index, step ->
            add(PlacedSymbol(if (sharp) StaffSymbol.SHARP else StaffSymbol.FLAT, 3.25f + index * 1.1f, step / 2f))
        }
    }
    val width = 3.6f + positions.size * 1.1f
}

/** Les altérations accidentelles valent jusqu’à la barre de mesure, à la même octave. */
class MeasureAccidentals(private val key: Key) {
    private val played = mutableMapOf<Int, Int>()

    fun next(pitch: Pitch): StaffSymbol? {
        val previous = played.put(pitch.diatonic, pitch.alter) ?: key.diatonicAlter(pitch.step)
        if (previous == pitch.alter) return null
        return when (pitch.alter) {
            -1 -> StaffSymbol.FLAT
            0 -> StaffSymbol.NATURAL
            1 -> StaffSymbol.SHARP
            else -> if (pitch.alter > 0) StaffSymbol.DOUBLE_SHARP else StaffSymbol.DOUBLE_FLAT
        }
    }
}

fun Rest.staffMark(): PlacedSymbol = when {
    written >= Durations.WHOLE -> PlacedSymbol(StaffSymbol.WHOLE_REST, -0.56f, 3f)
    written >= Durations.HALF -> PlacedSymbol(StaffSymbol.HALF_REST, -0.56f, 2f)
    written >= Durations.QUARTER -> PlacedSymbol(StaffSymbol.QUARTER_REST, -0.54f, 2f)
    written >= Durations.EIGHTH -> PlacedSymbol(StaffSymbol.EIGHTH_REST, -0.5f, 2f)
    written >= Durations.SIXTEENTH -> PlacedSymbol(StaffSymbol.SIXTEENTH_REST, -0.64f, 2f)
    else -> PlacedSymbol(StaffSymbol.THIRTY_SECOND_REST, -0.73f, 2f)
}
