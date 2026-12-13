package fr.fredonne.core.music

/** Un interligne vaut 250 unités. L’axe vertical monte depuis la ligne du bas. */
interface StaffOutline {
    fun moveTo(x: Int, y: Int)
    fun lineTo(x: Int, y: Int)
    fun curveTo(a: Int, b: Int, c: Int, d: Int, x: Int, y: Int)
    fun closePath()
}

enum class StaffSymbol {
    TREBLE, TREBLE_8VB, ALTO, BASS, FLAT, SHARP;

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
