package fr.fredonne.core.music

/** Toutes les distances sont en points PDF, depuis le bas de la page. */
internal data class PrintedMeasure(
    val index: Int,
    val measure: Measure,
    val slots: List<Float>,
) {
    val width = maxOf(44f, slots.sum() + 12f)
}

internal data class PrintedSystem(
    val measures: List<PrintedMeasure>,
    val top: Float,
    val labelY: Float,
    val numberY: Float,
    val startsPage: Boolean,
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
): List<PrintedSystem> {
    val specs = measures.mapIndexed { index, measure ->
        PrintedMeasure(index, measure, measure.events.map { event ->
            val lyric = (event as? Note)?.lyric?.trim().orEmpty()
            val minimum = if (event is Note && kotlin.math.abs(event.pitch.alter) == 2) 32f else 23f
            maxOf(minimum, lyricWidth(lyric) + 5f, 24f * MusicTheory.gourlaySpacingFactor(event.length))
        })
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
        val above = maxOf(24f, high + 19f)
        val labels = 4f * spacing + maxOf(16f, low + 14f)
        val below = labels + if (notes.any { !it.lyric.isNullOrBlank() }) 20f else 9f
        // Le QR et sa zone blanche occupent le bas de la dernière page.
        val startsPage = start > 0 && ceiling - above - below < 116f
        if (startsPage) ceiling = headerBottom - 14f
        val top = ceiling - above
        systems += PrintedSystem(row, top, top - labels, top + above - 13f, startsPage)
        ceiling = top - below - 4f
        start = end
    }
    return systems
}
