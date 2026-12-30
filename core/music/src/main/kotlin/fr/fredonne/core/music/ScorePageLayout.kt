package fr.fredonne.core.music

/** Modèle public léger d'une mesure mise en page pour l'aperçu d'impression multiplateforme. */
data class PdfPreviewMeasure(
    val index: Int,
    val startX: Float,
    val endX: Float,
    val measure: Measure,
    val eventXs: List<Float>,
    val lowerMeasure: Measure? = null,
    val lowerEventXs: List<Float> = emptyList(),
)

/** Modèle public léger d'un système mis en page pour l'aperçu d'impression. */
data class PdfPreviewSystem(
    val topY: Float,
    val bottomLineY: Float,
    val lowerTopY: Float?,
    val lowerBottomLineY: Float?,
    val numberY: Float,
    val chordY: Float,
    val labelY: Float,
    val dynamicY: Float,
    val clefX: Float,
    val timeX: Float,
    val hasTimeSignature: Boolean,
    val measures: List<PdfPreviewMeasure>,
)

/** Page complète d'aperçu PDF partageant exactement la géométrie de [ScorePdfGenerator]. */
data class PdfPreviewPage(
    val pageIndex: Int,
    val widthPt: Float,
    val heightPt: Float,
    val marginX: Float,
    val headerBottomY: Float,
    val lineSpacingPt: Float,
    val clef: Clef,
    val lowerClef: Clef?,
    val writtenKey: Key,
    val writtenTime: TimeSignature,
    val systems: List<PdfPreviewSystem>,
    val showFooterQrZone: Boolean,
)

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
    val chordY: Float = numberY - 3f,
    val breathY: Float = numberY - 3f,
    val dynamicY: Float = labelY - 20f,
    val hasChords: Boolean = false,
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

/** Largeur Helvetica-Bold des chiffrages d'accords (taille 8,5 pt) pour éviter les collisions horizontales. */
internal fun chordWidth(text: String): Float = text.fold(0f) { width, c ->
    width + when (c) {
        in "il./" -> 0.35f
        in "mMW" -> 0.88f
        in 'A'..'Z' -> 0.72f
        in '0'..'9' -> 0.58f
        in "#b♯♭°ø+-" -> 0.60f
        else -> 0.58f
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
    capoFret: Int = 0,
): List<PrintedSystem> {
    fun slotsOf(measure: Measure, lyrics: Boolean) = measure.events.map { event ->
        val note = event as? Note
        val lyric = if (lyrics) note?.lyric?.trim().orEmpty() else ""
        val displayedChord = if (lyrics) {
            note?.chordSymbol?.trim()?.takeIf { it.isNotEmpty() }?.let { applyCapoToChordSymbol(it, capoFret) }.orEmpty()
        } else ""
        val minimum = if (note != null && kotlin.math.abs(note.pitch.alter) == 2) 32f else 23f
        maxOf(
            minimum,
            lyricWidth(lyric) + 5f,
            if (displayedChord.isNotEmpty()) chordWidth(displayedChord) + 6f else 0f,
            24f * MusicTheory.gourlaySpacingFactor(event.length),
        )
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
        val hasChords = notes.any { !it.chordSymbol.isNullOrBlank() } ||
            row.any { it.measure.metricModulation != null }
        val hasVoltaOrRehearsal = row.any { it.measure.voltaEnding != null || !it.measure.rehearsalMark.isNullOrBlank() }
        val above = maxOf(24f, high + 19f) + when {
            hasChords -> 24f
            hasVoltaOrRehearsal -> 12f
            else -> 0f
        }
        val labels = 4f * spacing + maxOf(16f, low + 14f)
        val hasLyrics = notes.any { !it.lyric.isNullOrBlank() }
        val hasDynamics = notes.any { it.dynamic != null }
        val below = labels + (if (hasLyrics) 20f else 9f) + (if (hasDynamics) 12f else 0f)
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
        val numberY = top + above - 13f
        val chordY = if (hasChords) numberY - 12f else numberY - 3f
        val breathY = if (hasChords) chordY - 11f else numberY - 3f
        val labelY = top - labels
        val dynamicY = if (hasLyrics) labelY - 22f else labelY - 11f
        if (lowerMeasures == null) {
            systems += PrintedSystem(row, top, labelY, numberY, startsPage, null, chordY, breathY, dynamicY, hasChords)
            ceiling = top - below - 4f
        } else {
            val lowerTop = top - below - lowerAbove
            systems += PrintedSystem(row, top, labelY, numberY, startsPage, lowerTop, chordY, breathY, dynamicY, hasChords)
            ceiling = lowerTop - lowerBelow - 4f
        }
        start = end
    }
    return systems
}

/** Calcule les pages d'aperçu PDF en partageant exactement la mise en page de [ScorePdfGenerator]. */
fun computePdfPreview(
    melody: Melody,
    instrument: Instrument? = null,
    lowerVoice: Melody? = null,
    options: PdfOptions = PdfOptions(),
    capoFret: Int = 0,
): List<PdfPreviewPage> {
    val marginX = 44f
    val pageW = options.paperSize.widthPt
    val pageH = options.paperSize.heightPt
    val headerBottomY = pageH - 114f
    fun toWritten(voice: Melody) = if (instrument != null && instrument.transposition != Interval.UNISON) {
        voice.transposed(-instrument.transposition).respellPractical()
    } else {
        voice.respellPractical()
    }
    val written = toWritten(melody)
    val lowerWritten = lowerVoice?.let(::toWritten)
    val measures = written.measures.ifEmpty { listOf(Measure(emptyList())) }.let { upper ->
        val lowerCount = lowerWritten?.measures?.size ?: 0
        if (lowerCount > upper.size) upper + List(lowerCount - upper.size) { Measure(emptyList()) } else upper
    }
    val spacing = options.staffScale.lineSpacingPt
    val clef = Clef.resolveFor(written, instrument)
    val staffHeader = StaffHeader(clef, written.key.fifths)
    val lowerClef = lowerWritten?.let { Clef.resolveForLowerVoice(it, instrument) }
    val usableWidth = pageW - 2 * marginX
    val clefX = marginX + 4f
    val timeX = clefX + staffHeader.width * spacing
    val systems = layoutPrintedSystems(
        measures = measures,
        clef = clef,
        spacing = spacing,
        usableWidth = usableWidth - (timeX - marginX) - 20f,
        headerBottom = headerBottomY,
        lowerMeasures = lowerWritten?.measures,
        lowerClef = lowerClef ?: clef,
        capoFret = capoFret,
    )

    val pages = mutableListOf<MutableList<PdfPreviewSystem>>()
    var current = mutableListOf<PdfPreviewSystem>()
    systems.forEachIndexed { sysIdx, sys ->
        if (sys.startsPage) {
            pages += current
            current = mutableListOf()
        }
        val headerOffset = timeX - marginX + if (sysIdx == 0) 20f else 3f
        val availableMeasuresWidth = usableWidth - headerOffset
        val naturalWidth = sys.measures.sumOf { it.width.toDouble() }.toFloat().coerceAtLeast(1f)
        val stretch = maxOf(1f, availableMeasuresWidth / naturalWidth)
        val scaleDown = if (naturalWidth > availableMeasuresWidth) availableMeasuresWidth / naturalWidth else 1f
        var measureStartX = marginX + headerOffset
        val previewMeasures = sys.measures.map { spec ->
            val mWidth = spec.width * stretch * scaleDown
            val endX = measureStartX + mWidth
            val padX = 6f * stretch * scaleDown
            var ux = measureStartX + padX
            val uScale = stretch * spec.fill * scaleDown
            val uXs = spec.slots.map { slot ->
                val w = slot * uScale
                val cx = ux + w * 0.5f
                ux += w
                cx
            }
            var lx = measureStartX + padX
            val lScale = stretch * spec.lowerFill * scaleDown
            val lXs = spec.lowerSlots.map { slot ->
                val w = slot * lScale
                val cx = lx + w * 0.5f
                lx += w
                cx
            }
            val pm = PdfPreviewMeasure(spec.index, measureStartX, endX, spec.measure, uXs, spec.lowerMeasure, lXs)
            measureStartX = endX
            pm
        }
        current += PdfPreviewSystem(
            topY = sys.top,
            bottomLineY = sys.top - 4f * spacing,
            lowerTopY = sys.lowerTop,
            lowerBottomLineY = sys.lowerTop?.let { it - 4f * spacing },
            numberY = sys.numberY,
            chordY = sys.chordY,
            labelY = sys.labelY,
            dynamicY = sys.dynamicY,
            clefX = clefX,
            timeX = timeX,
            hasTimeSignature = sysIdx == 0,
            measures = previewMeasures,
        )
    }
    pages += current
    return pages.mapIndexed { idx, list ->
        PdfPreviewPage(
            pageIndex = idx,
            widthPt = pageW,
            heightPt = pageH,
            marginX = marginX,
            headerBottomY = headerBottomY,
            lineSpacingPt = spacing,
            clef = clef,
            lowerClef = lowerClef,
            writtenKey = written.key,
            writtenTime = written.time,
            systems = list,
            showFooterQrZone = idx == pages.lastIndex,
        )
    }
}
