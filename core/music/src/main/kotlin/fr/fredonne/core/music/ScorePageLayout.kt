package fr.fredonne.core.music

/** Toutes les distances sont en points PDF, depuis le bas de la page. */
internal data class PrintedMeasure(
    val index: Int,
    val measure: Measure,
    val slots: List<Float>,
    val lowerMeasure: Measure? = null,
    val lowerSlots: List<Float> = emptyList(),
) {
    // Avec deux voix, la mesure prend la largeur de la plus large ; l'autre voix s'étire pour la remplir.
    private val body = if (lowerMeasure == null) slots.sum() else maxOf(slots.sum(), lowerSlots.sum())
    val width = maxOf(44f, body + 12f)
    val fill = if (lowerMeasure != null && slots.isNotEmpty()) body / slots.sum() else 1f
    val lowerFill = if (lowerMeasure != null && lowerSlots.isNotEmpty()) body / lowerSlots.sum() else 1f
}

internal data class PrintedSystem(
    val measures: List<PrintedMeasure>,
    val top: Float,
    val labelY: Float,
    val numberY: Float,
    val startsPage: Boolean,
    /** Ligne du haut de la portée de la voix 2, nul sans deuxième voix. */
    val lowerTop: Float? = null,
)

/** Largeurs Helvetica des caractères courants, avec marge pour les caractères rares. */
internal fun lyricWidth(text: String): Float = text.fold(0f) { width, c ->
    width + when (c) {
        in "ilïî" -> 0.222f
        in " .,;:tf!()" -> 0.333f
        in "rj'" -> 0.333f
        in "mM" -> 0.833f
        'w' -> 0.722f
        in "WŒœ…" -> 1f
        in "csxzvky" -> 0.5f
        in 'a'..'z', in '0'..'9', in "àâäçéèêëôöùûü" -> 0.556f
        else -> 0.8f
    } * 8.5f
}

internal fun layoutPrintedSystems(
    measures: List<Measure>,
    clef: Clef,
    spacing: Float,
    usableWidth: Float,
    headerBottom: Float,
    lowerMeasures: List<Measure>? = null,
    lowerClef: Clef = clef,
): List<PrintedSystem> {
    fun slotsOf(measure: Measure, lyrics: Boolean) = measure.events.map { event ->
        val lyric = if (lyrics) (event as? Note)?.lyric?.trim().orEmpty() else ""
        val minimum = if (event is Note && kotlin.math.abs(event.pitch.alter) == 2) 32f else 23f
        maxOf(minimum, lyricWidth(lyric) + 5f, 24f * MusicTheory.gourlaySpacingFactor(event.length))
    }
    val specs = measures.mapIndexed { index, measure ->
        if (lowerMeasures == null) {
            PrintedMeasure(index, measure, slotsOf(measure, lyrics = true))
        } else {
            val lower = lowerMeasures.getOrNull(index) ?: Measure(emptyList())
            PrintedMeasure(index, measure, slotsOf(measure, lyrics = true), lower, slotsOf(lower, lyrics = false))
        }
    }
    val systems = mutableListOf<PrintedSystem>()
    var start = 0
    var ceiling = headerBottom - 14f
    while (start < specs.size) {
        var end = start
        var width = 0f
        while (end < specs.size && end - start < 4) {
            val next = width + specs[end].width
            if (next > usableWidth && end > start) break
            width = next
            end++
        }
        val row = specs.subList(start, end)
        val notes = row.flatMap { it.measure.events }.filterIsInstance<Note>()
        val steps = notes.map { it.pitch.diatonic - clef.bottomLinePitch.diatonic }
        val high = ((steps.maxOrNull() ?: 8) - 8).coerceAtLeast(0) * spacing / 2f
        val low = (-(steps.minOrNull() ?: 0)).coerceAtLeast(0) * spacing / 2f
        val hasAboveAnnotations = notes.any { !it.chordSymbol.isNullOrBlank() } ||
            row.any { it.measure.voltaEnding != null || !it.measure.rehearsalMark.isNullOrBlank() }
        val above = maxOf(24f, high + 19f) + if (hasAboveAnnotations) 12f else 0f
        val labels = 4f * spacing + maxOf(16f, low + 14f)
        val hasDynamics = notes.any { it.dynamic != null }
        val below = labels + (if (notes.any { !it.lyric.isNullOrBlank() }) 20f else 9f) + if (hasDynamics) 8f else 0f
        // Portée de la voix 2 sous les paroles de la voix 1, sans nom de note ni paroles.
        val lowerSteps = if (lowerMeasures == null) emptyList() else row.flatMap { spec ->
            spec.lowerMeasure?.events.orEmpty().filterIsInstance<Note>()
        }.map { it.pitch.diatonic - lowerClef.bottomLinePitch.diatonic }
        val lowerHigh = ((lowerSteps.maxOrNull() ?: 8) - 8).coerceAtLeast(0) * spacing / 2f
        val lowerLow = (-(lowerSteps.minOrNull() ?: 0)).coerceAtLeast(0) * spacing / 2f
        val lowerAbove = maxOf(20f, lowerHigh + 19f)
        val lowerBelow = 4f * spacing + maxOf(10f, lowerLow + 10f) + 9f
        // Le QR et sa zone blanche occupent le bas de la dernière page.
        val reach = if (lowerMeasures == null) {
            ceiling - above - below
        } else {
            ceiling - above - below - lowerAbove - lowerBelow
        }
        val startsPage = start > 0 && reach < 116f
        if (startsPage) ceiling = headerBottom - 14f
        val top = ceiling - above
        if (lowerMeasures == null) {
            systems += PrintedSystem(row, top, top - labels, top + above - 13f, startsPage)
            ceiling = top - below - 4f
        } else {
            val lowerTop = top - below - lowerAbove
            systems += PrintedSystem(row, top, top - labels, top + above - 13f, startsPage, lowerTop)
            ceiling = lowerTop - lowerBelow - 4f
        }
        start = end
    }
    return systems
}
