package fr.fredonne.core.music

import kotlin.math.roundToInt

/**
 * Générateur de partition PDF 1.4 vectoriel autonome (A4 portrait, sans filigrane intrusif,
 * 100 % hors-ligne, écrit en Kotlin pur multiplateforme pour Android et iOS).
 *
 * Direction artistique « Édition de poche Pilmil Studio » :
 * - Bandeau d'en-tête ivoire chaud, double filet vert sauge (#285D4D) et ocre ambré (#D97706)
 * - Logo vectoriel de Fredonne (carré arrondi ambré et double croche ligaturée)
 * - Typographie d'édition musicale (Times-Bold pour le titre et les chiffrages, Helvetica pour les métadonnées)
 * - Gravure avec espacement logarithmique de Gourlay (1987) et règles de hampes d'Elaine Gould (2011)
 * - QR de reprise sur la dernière page.
 */
enum class PdfPaperSize(val widthPt: Float, val heightPt: Float) {
    A4(595f, 842f),
    LETTER(612f, 792f),
}

enum class PdfStaffScale(val lineSpacingPt: Float) {
    COMPACT(6.8f),
    NORMAL(7.8f),
    LARGE(9.0f),
}

data class PdfOptions(
    val paperSize: PdfPaperSize = PdfPaperSize.A4,
    val staffScale: PdfStaffScale = PdfStaffScale.NORMAL,
)

object ScorePdfGenerator {

    private const val MARGIN_X = 44f

    fun generate(
        melody: Melody,
        instrument: Instrument? = null,
        tempoBpm: Int = 96,
        title: String = "Partition Fredonne",
        lowerVoice: Melody? = null,
        options: PdfOptions = PdfOptions(),
        languageCode: String = "fr",
        capoFret: Int = 0,
    ): ByteArray {
        val pages = renderPartPages(melody, instrument, tempoBpm, title, lowerVoice, options, languageCode, capoFret)
        return buildPdf(pages, options.paperSize)
    }

    /**
     * Regroupe plusieurs parties transposées dans un seul PDF paginé (format livre d'ensemble).
     */
    fun generateEnsembleBook(
        title: String,
        parts: List<Pair<EnsemblePart, Melody>>,
        tempoBpm: Int = 96,
        lowerVoice: Melody? = null,
        options: PdfOptions = PdfOptions(),
        languageCode: String = "fr",
        capoFret: Int = 0,
    ): ByteArray {
        val allPages = mutableListOf<String>()
        for ((part, partMelody) in parts) {
            val shiftedLower = if (lowerVoice != null && part.octaveShift != 0) {
                lowerVoice.transposed(Interval(part.octaveShift * 7, part.octaveShift * 12))
            } else {
                lowerVoice
            }
            allPages += renderPartPages(
                melody = partMelody,
                instrument = part.instrument,
                tempoBpm = tempoBpm,
                title = title,
                lowerVoice = shiftedLower,
                options = options,
                languageCode = languageCode,
                capoFret = capoFret,
            )
        }
        return buildPdf(
            allPages.ifEmpty {
                renderPartPages(
                    Melody(Key(Step.C, 0, Mode.MAJOR), TimeSignature(4, 4), listOf(Measure(emptyList()))),
                    null,
                    tempoBpm,
                    title,
                    null,
                    options,
                    languageCode,
                    capoFret,
                )
            },
            options.paperSize,
        )
    }

    private fun renderPartPages(
        melody: Melody,
        instrument: Instrument?,
        tempoBpm: Int,
        title: String,
        lowerVoice: Melody?,
        options: PdfOptions,
        languageCode: String = "fr",
        capoFret: Int = 0,
    ): List<String> {
        val isEnglish = !languageCode.lowercase().startsWith("fr")
        val PAGE_WIDTH = options.paperSize.widthPt
        val PAGE_HEIGHT = options.paperSize.heightPt
        fun toWritten(voice: Melody) = if (instrument != null && instrument.transposition != Interval.UNISON) {
            voice.transposed(-instrument.transposition).respellPractical()
        } else {
            voice.respellPractical()
        }
        val written = toWritten(melody)
        val lowerWritten = lowerVoice?.let(::toWritten)

        val content = StringBuilder()

        // 1. Fond papier crème très subtil et cadre d'édition musicale
        drawRect(content, 0f, 0f, PAGE_WIDTH, PAGE_HEIGHT, 0.992f, 0.986f, 0.973f) // #FDFBF8
        drawStrokedRect(content, 24f, 24f, PAGE_WIDTH - 48f, PAGE_HEIGHT - 48f, 0.6f, 0.86f, 0.84f, 0.79f)

        // 2. Cartouche d'en-tête (bandeau ivoire + double filet sauge/ambre)
        val headerBottomY = PAGE_HEIGHT - 114f
        drawRoundedRect(
            sb = content,
            x = MARGIN_X,
            y = headerBottomY,
            w = PAGE_WIDTH - 2 * MARGIN_X,
            h = 72f,
            r = 8f,
            fillR = 0.965f,
            fillG = 0.953f,
            fillB = 0.925f, // #F6F3EC
            strokeR = 0.88f,
            strokeG = 0.85f,
            strokeB = 0.79f,
        )

        // Filet d'accentuation supérieur vert sauge (#285D4D) et ocre (#D97706)
        drawLine(content, MARGIN_X + 8f, PAGE_HEIGHT - 42f, PAGE_WIDTH - MARGIN_X - 8f, PAGE_HEIGHT - 42f, 1.8f, 0.157f, 0.365f, 0.302f)
        drawLine(content, MARGIN_X + 8f, PAGE_HEIGHT - 44.5f, MARGIN_X + 96f, PAGE_HEIGHT - 44.5f, 1.2f, 0.851f, 0.467f, 0.024f)

        // Logo vectoriel Fredonne à gauche du cartouche (36x36 pt)
        val logoX = MARGIN_X + 14f
        val logoY = headerBottomY + 18f
        drawFredonneLogo(content, logoX, logoY, size = 36f)

        // Kicker & Titre de la partition
        val textStartX = logoX + 48f
        val instLabel = instrumentDisplayName(instrument, isEnglish)
        val badgeW = (instLabel.length * 5.2f + 22f).coerceIn(88f, 165f)
        val badgeX = PAGE_WIDTH - MARGIN_X - badgeW - 14f
        val titleWidth = badgeX - textStartX - 8f
        val cleanTitle = title.replace(Regex("\\s+"), " ").trim()
        val titleSize = (titleWidth / titleUnits(cleanTitle).coerceAtLeast(1f)).coerceIn(12f, 19f)
        drawText(
            sb = content,
            x = textStartX,
            y = headerBottomY + 46f,
            size = 8.5f,
            text = if (isEnglish) "FREDONNE  ·  OFFLINE MELODY NOTEBOOK" else "FREDONNE  ·  CARNET MÉLODIQUE HORS-LIGNE",
            font = Font.HELVETICA_BOLD,
            r = 0.706f,
            g = 0.325f,
            b = 0.035f, // #B45309
        )
        drawText(
            sb = content,
            x = textStartX,
            y = headerBottomY + 27f,
            size = titleSize,
            text = fitTitle(cleanTitle, titleWidth / titleSize),
            font = Font.TIMES_BOLD,
            r = 0.118f,
            g = 0.114f,
            b = 0.102f, // #1E1D1A
        )

        val keyLabel = formatKey(written.key, isEnglish)
        val pedalSuffix = if (instrument?.pedalHarp == true) {
            (if (isEnglish) "   ·   Pedals: " else "   ·   Pédales : ") + HarpPedals.initialDiagram(written.key).replace("♮", "")
        } else {
            ""
        }
        val capoSuffix = if (capoFret > 0) {
            if (isEnglish) "   ·   Capo: fret $capoFret" else "   ·   Capo : case $capoFret"
        } else {
            ""
        }
        val metaLine = if (isEnglish) {
            "Written key: $keyLabel   ·   Time: ${written.time.beats}/${written.time.unit}   ·   Tempo: $tempoBpm BPM$capoSuffix$pedalSuffix"
        } else {
            "Tonalité écrite : $keyLabel   ·   Mesure : ${written.time.beats}/${written.time.unit}   ·   Tempo : $tempoBpm BPM$capoSuffix$pedalSuffix"
        }
        drawText(
            sb = content,
            x = textStartX,
            y = headerBottomY + 12f,
            size = 9.5f,
            text = metaLine,
            font = Font.HELVETICA,
            r = 0.38f,
            g = 0.36f,
            b = 0.33f,
        )

        // Pastille d'instrument en haut à droite du cartouche
        val badgeY = headerBottomY + 26f
        drawRoundedRect(
            sb = content,
            x = badgeX,
            y = badgeY,
            w = badgeW,
            h = 22f,
            r = 6f,
            fillR = 0.898f,
            fillG = 0.941f,
            fillB = 0.925f, // #E5F0EC
            strokeR = 0.157f,
            strokeG = 0.365f,
            strokeB = 0.302f,
        )
        drawText(
            sb = content,
            x = badgeX + 10f,
            y = badgeY + 7.5f,
            size = 9f,
            text = instLabel,
            font = Font.HELVETICA_BOLD,
            r = 0.157f,
            g = 0.365f,
            b = 0.302f,
        )

        // 3. Systèmes de portées (2 à 4 mesures par système selon la longueur de la pièce)
        val measures = written.measures.ifEmpty { listOf(Measure(emptyList())) }.let { upper ->
            val lowerCount = lowerWritten?.measures?.size ?: 0
            if (lowerCount > upper.size) upper + List(lowerCount - upper.size) { Measure(emptyList()) } else upper
        }
        val lineSpacing = options.staffScale.lineSpacingPt
        val clef = Clef.resolveFor(written, instrument)
        val staffHeader = StaffHeader(clef, written.key.fifths)
        val lowerClef = lowerWritten?.let { Clef.resolveForLowerVoice(it, instrument) }
        val lowerStaffHeader = lowerClef?.let { StaffHeader(it, written.key.fifths) }
        val lowerBottomLineDiatonic = lowerClef?.bottomLinePitch?.diatonic ?: 0
        val bottomLineDiatonic = clef.bottomLinePitch.diatonic
        val staffUsableWidth = PAGE_WIDTH - 2 * MARGIN_X

        val header = content.toString()
        val pages = mutableListOf<String>()
        val clefX = MARGIN_X + 4f
        val timeX = clefX + staffHeader.width * lineSpacing
        val systems = layoutPrintedSystems(
            measures, clef, lineSpacing, staffUsableWidth - (timeX - MARGIN_X) - 20f, headerBottomY,
            lowerMeasures = lowerWritten?.measures, lowerClef = lowerClef ?: clef,
            capoFret = capoFret,
        )
        systems.forEachIndexed { sysIdx, system ->
            if (system.startsPage) {
                pages.add(content.toString())
                content.clear()
                content.append(header)
            }
            val systemTopY = system.top
            val bottomLineY = systemTopY - 4f * lineSpacing

            // 5 lignes de la portée
            for (line in 0..4) {
                val y = systemTopY - line * lineSpacing
                drawLine(content, MARGIN_X, y, PAGE_WIDTH - MARGIN_X, y, 0.72f, 0.20f, 0.19f, 0.17f)
            }

            // Barre de début de système renforcée (vert sauge sombre)
            drawLine(content, MARGIN_X, systemTopY + 1f, MARGIN_X, bottomLineY - 1f, 1.8f, 0.157f, 0.365f, 0.302f)

            for (mark in staffHeader.symbols) {
                val x = clefX + mark.x * lineSpacing
                val y = bottomLineY + mark.y * lineSpacing
                drawSymbol(content, mark.symbol, x, y, lineSpacing)
            }

            if (sysIdx == 0) drawTimeSignature(content, written.time, timeX, systemTopY, lineSpacing)

            val lowerTopY = system.lowerTop
            val lowerBottomLineY = lowerTopY?.let { it - 4f * lineSpacing }
            if (lowerTopY != null && lowerBottomLineY != null && lowerStaffHeader != null) {
                for (line in 0..4) {
                    val y = lowerTopY - line * lineSpacing
                    drawLine(content, MARGIN_X, y, PAGE_WIDTH - MARGIN_X, y, 0.72f, 0.20f, 0.19f, 0.17f)
                }
                // Ligne verticale de début de système et accolade piano reliant les deux portées
                drawLine(content, MARGIN_X, systemTopY + 1f, MARGIN_X, lowerBottomLineY - 1f, 1.8f, 0.157f, 0.365f, 0.302f)
                val midBraceY = (systemTopY + lowerBottomLineY) / 2f
                val bx = MARGIN_X - 5f
                content.appendLine("0.157 0.365 0.302 RG 1.2 w")
                content.appendLine("${fmt(MARGIN_X - 1f)} ${fmt(systemTopY)} m ${fmt(bx - 4f)} ${fmt(systemTopY - 12f)} ${fmt(bx + 1f)} ${fmt(midBraceY + 10f)} ${fmt(bx - 4f)} ${fmt(midBraceY)} c S")
                content.appendLine("${fmt(bx - 4f)} ${fmt(midBraceY)} m ${fmt(bx + 1f)} ${fmt(midBraceY - 10f)} ${fmt(bx - 4f)} ${fmt(lowerBottomLineY + 12f)} ${fmt(MARGIN_X - 1f)} ${fmt(lowerBottomLineY)} c S")
                for (mark in lowerStaffHeader.symbols) {
                    drawSymbol(content, mark.symbol, clefX + mark.x * lineSpacing, lowerBottomLineY + mark.y * lineSpacing, lineSpacing)
                }
                if (sysIdx == 0) drawTimeSignature(content, written.time, timeX, lowerTopY, lineSpacing)
            }

            val headerOffset = timeX - MARGIN_X + if (sysIdx == 0) 20f else 3f
            val availableMeasuresWidth = staffUsableWidth - headerOffset

            val naturalWidth = system.measures.sumOf { it.width.toDouble() }.toFloat()
            val stretch = maxOf(1f, availableMeasuresWidth / naturalWidth)
            var measureStartX = MARGIN_X + headerOffset
            // Une mesure isolée très dense garde les proportions entre symboles et espacements.
            if (naturalWidth > availableMeasuresWidth) {
                val ratio = (availableMeasuresWidth / naturalWidth).coerceAtLeast(0.001f)
                content.appendLine("q $ratio 0 0 1 ${fmt(measureStartX * (1f - ratio))} 0 cm")
            }
            system.measures.forEach { spec ->
                val globalMeasureIdx = spec.index
                val measure = spec.measure
                val mWidth = spec.width * stretch
                val measureEndX = measureStartX + mWidth

                // Petit numéro de mesure en italique au-dessus de la portée
                drawText(
                    sb = content,
                    x = measureStartX + 3f,
                    y = system.numberY,
                    size = 8f,
                    text = "${globalMeasureIdx + 1}",
                    font = Font.TIMES_ITALIC,
                    r = 0.45f,
                    g = 0.43f,
                    b = 0.39f,
                )

                val upperScale = stretch * spec.fill
                drawVoiceMeasure(
                    content, written, globalMeasureIdx, measure, bottomLineDiatonic, bottomLineY, lineSpacing,
                    measureStartX, 6f * stretch, upperScale, spec.slots, system.breathY, system.labelY,
                    chordY = system.chordY, dynamicY = system.dynamicY, capoFret = capoFret,
                    isEnglish = isEnglish,
                )

                measure.metricModulation?.let { mod ->
                    drawText(
                        content,
                        measureStartX + 22f,
                        system.numberY,
                        7.5f,
                        mod.asciiLabel(),
                        Font.HELVETICA_BOLD,
                        0.157f,
                        0.365f,
                        0.302f,
                    )
                }
                val changeTime = if (globalMeasureIdx > 0) {
                    measure.metricModulation?.newTimeSignature ?: measure.timeSignatureOverride
                } else null
                if (changeTime != null) {
                    drawTimeSignature(content, changeTime, measureStartX + 4f, systemTopY, lineSpacing)
                }

                if (lowerWritten != null && lowerBottomLineY != null) {
                    drawVoiceMeasure(
                        content, lowerWritten, globalMeasureIdx, spec.lowerMeasure ?: Measure(emptyList()),
                        lowerBottomLineDiatonic, lowerBottomLineY, lineSpacing,
                        measureStartX, 6f * stretch, stretch * spec.lowerFill, spec.lowerSlots,
                        lowerBottomLineY + 4f * lineSpacing + 8f, null,
                        chordY = lowerBottomLineY + 4f * lineSpacing + 12f,
                        dynamicY = lowerBottomLineY - 12f,
                        capoFret = 0,
                        isEnglish = isEnglish,
                    )
                }

                // Barre de mesure reliant les deux portées (reprise, double barre finale ou barre simple)
                val isVeryLast = globalMeasureIdx == measures.lastIndex
                val staves = listOfNotNull(systemTopY to bottomLineY, lowerBottomLineY?.let { (it + 4f * lineSpacing) to it })
                if (lowerBottomLineY != null && !isVeryLast && !measure.repeatEnd) {
                    drawLine(content, measureEndX, systemTopY, measureEndX, lowerBottomLineY, 0.9f, 0.12f, 0.11f, 0.10f)
                }
                for ((staffTopY, staffBottomY) in staves) {
                    if (measure.repeatStart) {
                        drawLine(content, measureStartX + 1f, staffTopY, measureStartX + 1f, staffBottomY, 2.0f, 0.12f, 0.11f, 0.10f)
                        drawLine(content, measureStartX + 4.2f, staffTopY, measureStartX + 4.2f, staffBottomY, 0.8f, 0.12f, 0.11f, 0.10f)
                        drawOval(content, measureStartX + 7.5f, staffTopY - lineSpacing * 1.5f, 1.3f, 1.3f, true, 0.12f, 0.11f, 0.10f)
                        drawOval(content, measureStartX + 7.5f, staffTopY - lineSpacing * 2.5f, 1.3f, 1.3f, true, 0.12f, 0.11f, 0.10f)
                    }
                    if (measure.repeatEnd) {
                        drawOval(content, measureEndX - 7.5f, staffTopY - lineSpacing * 1.5f, 1.3f, 1.3f, true, 0.12f, 0.11f, 0.10f)
                        drawOval(content, measureEndX - 7.5f, staffTopY - lineSpacing * 2.5f, 1.3f, 1.3f, true, 0.12f, 0.11f, 0.10f)
                        drawLine(content, measureEndX - 3.6f, staffTopY, measureEndX - 3.6f, staffBottomY, 0.8f, 0.12f, 0.11f, 0.10f)
                        drawLine(content, measureEndX, staffTopY, measureEndX, staffBottomY, 2.2f, 0.12f, 0.11f, 0.10f)
                    } else if (isVeryLast) {
                        drawLine(content, measureEndX - 3.2f, staffTopY, measureEndX - 3.2f, staffBottomY, 0.8f, 0.12f, 0.11f, 0.10f)
                        drawLine(content, measureEndX, staffTopY, measureEndX, staffBottomY, 2.2f, 0.12f, 0.11f, 0.10f)
                    } else if (lowerBottomLineY == null) {
                        drawLine(content, measureEndX, staffTopY, measureEndX, staffBottomY, 0.9f, 0.12f, 0.11f, 0.10f)
                    }
                }
                measure.voltaEnding?.let { volta ->
                    val vy = system.numberY + 1f
                    drawLine(content, measureStartX + 1f, vy, measureStartX + 1f, vy - 8f, 0.9f, 0.157f, 0.365f, 0.302f)
                    drawLine(content, measureStartX + 1f, vy, measureEndX - 1f, vy, 0.9f, 0.157f, 0.365f, 0.302f)
                    drawText(content, measureStartX + 4f, vy - 7f, 7.5f, "$volta.", Font.HELVETICA_BOLD, 0.157f, 0.365f, 0.302f)
                }
                measure.rehearsalMark?.takeIf { it.isNotBlank() }?.let { mark ->
                    drawRoundedRect(content, measureStartX + 14f, system.numberY - 2f, 16f, 12f, 2f, 0.96f, 0.95f, 0.92f, 0.157f, 0.365f, 0.302f)
                    drawText(content, measureStartX + 18f, system.numberY + 1f, 8f, mark.take(3), Font.HELVETICA_BOLD, 0.157f, 0.365f, 0.302f)
                }

                measureStartX = measureEndX
            }
            if (naturalWidth > availableMeasuresWidth) content.appendLine("Q")
        }

        // 4. QR de reprise sur la dernière page
        val sharePayload = AbcCodec.encode(
            melody = melody,
            instrument = instrument,
            tempoBpm = tempoBpm,
            title = title,
        )
        val qrChunks = QrChunker.split(sharePayload)
        val qrMatrices = if (qrChunks.size <= 3) {
            qrChunks.mapNotNull { chunk -> QrCodeEncoder.encodeOrNull(chunk) }
        } else {
            emptyList()
        }

        val footerY = 36f
        val hasQr = qrMatrices.isNotEmpty() && qrMatrices.size == qrChunks.size
        val qrBoxSize = 74f
        val qrGap = 8f
        val totalQrWidth = if (hasQr) {
            qrMatrices.size * qrBoxSize + (qrMatrices.size - 1) * qrGap
        } else {
            0f
        }
        val firstQrX = PAGE_WIDTH - MARGIN_X - totalQrWidth
        val qrBoxY = footerY - 2f
        val lineEndX = if (hasQr) firstQrX - 12f else PAGE_WIDTH - MARGIN_X

        drawLine(content, MARGIN_X, footerY + 34f, lineEndX, footerY + 34f, 0.6f, 0.86f, 0.84f, 0.79f)
        val footerSubtext = if (isEnglish) {
            when {
                !hasQr -> "Long score: export to ABC or MusicXML to reopen it in Fredonne"
                qrMatrices.size == 1 -> "Open ABC format  ·  Scan the QR code to edit"
                else -> "Open ABC format in ${qrMatrices.size} QR codes  ·  Scan codes in order"
            }
        } else {
            when {
                !hasQr -> "Partition longue : exportez en ABC ou MusicXML pour la réimporter dans Fredonne"
                qrMatrices.size == 1 -> "Format ouvert ABC  ·  Scannez le QR code pour modifier"
                else -> "Format ouvert ABC en ${qrMatrices.size} QR codes  ·  Scannez les codes dans l’ordre"
            }
        }
        drawText(
            sb = content,
            x = MARGIN_X,
            y = footerY + 14f,
            size = 7.5f,
            text = footerSubtext,
            font = Font.HELVETICA,
            r = 0.45f,
            g = 0.43f,
            b = 0.39f,
        )

        if (hasQr) {
            qrMatrices.forEachIndexed { idx, qrMatrix ->
                val boxX = firstQrX + idx * (qrBoxSize + qrGap)
                drawRoundedRect(
                    sb = content,
                    x = boxX,
                    y = qrBoxY,
                    w = qrBoxSize,
                    h = qrBoxSize,
                    r = 6f,
                    fillR = 1.0f,
                    fillG = 1.0f,
                    fillB = 1.0f,
                    strokeR = 0.82f,
                    strokeG = 0.80f,
                    strokeB = 0.75f,
                )
                drawQrMatrix(
                    sb = content,
                    qr = qrMatrix,
                    x = boxX + 1f,
                    y = qrBoxY + 1f,
                    boxSize = qrBoxSize - 2f,
                )
                if (qrMatrices.size > 1) {
                    drawText(
                        sb = content,
                        x = boxX + qrBoxSize / 2f - 6f,
                        y = qrBoxY - 8f,
                        size = 6.5f,
                        text = "${idx + 1}/${qrMatrices.size}",
                        font = Font.HELVETICA_BOLD,
                        r = 0.45f,
                        g = 0.43f,
                        b = 0.39f,
                    )
                }
            }
        }

        pages.add(content.toString())
        if (pages.size > 1) {
            return pages.mapIndexed { idx, pageStream ->
                val numSb = StringBuilder(pageStream)
                drawText(
                    sb = numSb,
                    x = PAGE_WIDTH - MARGIN_X - 48f,
                    y = 28f,
                    size = 7.5f,
                    text = "Page ${idx + 1} / ${pages.size}",
                    font = Font.HELVETICA,
                    r = 0.45f,
                    g = 0.43f,
                    b = 0.39f,
                )
                numSb.toString()
            }
        }
        return pages
    }

    /** Dessine une mesure d'une voix sur sa portée ; [labelY] nul : ni noms de notes ni paroles. */
    private fun drawVoiceMeasure(
        content: StringBuilder,
        voice: Melody,
        measureIndex: Int,
        measure: Measure,
        bottomLineDiatonic: Int,
        bottomLineY: Float,
        lineSpacing: Float,
        measureStartX: Float,
        padX: Float,
        slotScale: Float,
        slots: List<Float>,
        breathY: Float,
        labelY: Float?,
        chordY: Float = breathY + 2f,
        dynamicY: Float = (labelY ?: (bottomLineY - 12f)) - (if (labelY != null) 20f else 0f),
        capoFret: Int = 0,
        isEnglish: Boolean = false,
    ) {
        val stepHalf = lineSpacing / 2f
        val accidentals = MeasureAccidentals(voice.key)
        var eventCursorX = measureStartX + padX
        val eventCxs = slots.map { slot ->
            val slotW = slot * slotScale
            val cx = eventCursorX + slotW * 0.5f
            eventCursorX += slotW
            cx
        }

        // Ligatures : sens et extrémité des hampes communs à chaque groupe.
        val beamedStems = mutableMapOf<Int, Pair<Boolean, Float>>()
        val beamLayouts = voice.beamGroups(measureIndex).map { group ->
            val positions = group.map { (measure.events[it.eventIndex] as Note).pitch.diatonic - bottomLineDiatonic }
            val stemUp = beamStemUp(positions.map { it - 4 })
            val layout = layoutBeam(
                notes = group,
                stemXs = group.map { eventCxs[it.eventIndex] + if (stemUp) 4f else -4f },
                headYs = positions.map { bottomLineY + it * stepHalf },
                stemUp = stemUp,
                spacing = lineSpacing,
                stemLength = lineSpacing * 2.85f,
                stemWidth = 1.15f,
            )
            group.forEachIndexed { i, note -> beamedStems[note.eventIndex] = stemUp to layout.stemEndYs[i] }
            layout
        }

        measure.events.forEachIndexed { eIdx, event ->
            val cx = eventCxs[eIdx]

            when (event) {
                is Note -> {
                    val d = event.pitch.diatonic
                    val cy = bottomLineY + (d - bottomLineDiatonic) * stepHalf

                    // Lignes supplémentaires (sous Mi4 ou au-dessus de Fa5)
                    val lowLineD = bottomLineDiatonic
                    val highLineD = bottomLineDiatonic + 8
                    if (d <= lowLineD - 2) {
                        var ld = lowLineD - 2
                        while (ld >= d) {
                            val ly = bottomLineY + (ld - bottomLineDiatonic) * stepHalf
                            drawLine(content, cx - 7.5f, ly, cx + 7.5f, ly, 0.85f, 0.12f, 0.11f, 0.10f)
                            ld -= 2
                        }
                    } else if (d >= highLineD + 2) {
                        var ld = highLineD + 2
                        while (ld <= d) {
                            val ly = bottomLineY + (ld - bottomLineDiatonic) * stepHalf
                            drawLine(content, cx - 7.5f, ly, cx + 7.5f, ly, 0.85f, 0.12f, 0.11f, 0.10f)
                            ld += 2
                        }
                    }

                    accidentals.next(event.pitch)?.let { symbol ->
                        val offset = if (symbol == StaffSymbol.DOUBLE_FLAT) 2.45f else 1.8f
                        drawSymbol(content, symbol, cx - lineSpacing * offset, cy, lineSpacing)
                    }

                    val isWhole = event.written >= Durations.WHOLE
                    val isHalf = event.written >= Durations.HALF && event.written < Durations.WHOLE
                    val rx = 4.5f
                    val ry = 3.2f
                    drawOval(content, cx, cy, rx, ry, filled = !(isWhole || isHalf), r = 0.12f, g = 0.11f, b = 0.10f)

                    // Hampe selon la règle d'Elaine Gould
                    if (!isWhole) {
                        val beamed = beamedStems[eIdx]
                        val stemUp = beamed?.first ?: (d < bottomLineDiatonic + 4)
                        val stemX = if (stemUp) cx + rx - 0.5f else cx - rx + 0.5f
                        val stemEndY = beamed?.second
                            ?: if (stemUp) cy + lineSpacing * 2.85f else cy - lineSpacing * 2.85f
                        drawLine(content, stemX, cy, stemX, stemEndY, 1.15f, 0.12f, 0.11f, 0.10f)

                        val flags = if (beamed == null) flagCount(event.written) else 0
                        repeat(flags) { f ->
                            val fy = if (stemUp) stemEndY - f * 4.5f else stemEndY + f * 4.5f
                            val tipY = if (stemUp) fy - 7f else fy + 7f
                            drawLine(content, stemX, fy, stemX + 6f, tipY, 1.25f, 0.12f, 0.11f, 0.10f)
                        }
                    }

                    // Point de prolongation (inclut la ronde pointée 3/2)
                    if (event.written.numerator == 3L && event.written.denominator >= 2L) {
                        drawOval(content, cx + rx + 4f, cy + 1f, 1.4f, 1.4f, filled = true, r = 0.12f, g = 0.11f, b = 0.10f)
                    }

                    // Articulation (point staccato, trait tenuto, accent >)
                    when (event.articulation) {
                        Articulation.STACCATO -> drawOval(content, cx, cy - 8f, 1.25f, 1.25f, filled = true, r = 0.12f, g = 0.11f, b = 0.10f)
                        Articulation.TENUTO -> drawLine(content, cx - 4.2f, cy - 8f, cx + 4.2f, cy - 8f, 1.1f, 0.12f, 0.11f, 0.10f)
                        Articulation.ACCENT -> {
                            drawLine(content, cx - 4.5f, cy - 6.5f, cx + 4.5f, cy - 9f, 1.0f, 0.12f, 0.11f, 0.10f)
                            drawLine(content, cx - 4.5f, cy - 11.5f, cx + 4.5f, cy - 9f, 1.0f, 0.12f, 0.11f, 0.10f)
                        }
                        Articulation.NONE -> Unit
                    }

                    // Liaison de prolongation vers l'événement suivant dans la même mesure
                    if (event.tieStart && eIdx + 1 < eventCxs.size) {
                        val nextCx = eventCxs[eIdx + 1]
                        val midX = (cx + nextCx) / 2f
                        val arcY = cy - 7f
                        content.appendLine("0.12 0.11 0.10 RG 0.9 w")
                        content.appendLine("${fmt(cx + 2f)} ${fmt(cy - 3.5f)} m ${fmt(midX)} ${fmt(arcY - 5f)} ${fmt(midX)} ${fmt(arcY - 5f)} ${fmt(nextCx - 2f)} ${fmt(cy - 3.5f)} c S")
                    }

                    // Liaison d'expression (arc plus large jusqu'au prochain slurEnd)
                    if (event.slurStart) {
                        val endIdx = ((eIdx + 1) until measure.events.size).firstOrNull {
                            (measure.events[it] as? Note)?.slurEnd == true
                        }
                        if (endIdx != null) {
                            val nextCx = eventCxs[endIdx]
                            val midX = (cx + nextCx) / 2f
                            val topArc = bottomLineY + 4f * lineSpacing + 14f
                            content.appendLine("0.157 0.365 0.302 RG 0.9 w")
                            content.appendLine("${fmt(cx)} ${fmt(cy + 6f)} m ${fmt(midX)} ${fmt(topArc)} ${fmt(midX)} ${fmt(topArc)} ${fmt(nextCx)} ${fmt(cy + 6f)} c S")
                        }
                    }

                    // Chiffrage d'accord au-dessus de la portée (couloir dédié sans collision)
                    event.chordSymbol?.takeIf { it.isNotBlank() }?.let { rawChord ->
                        val chord = applyCapoToChordSymbol(rawChord, capoFret)
                        val w = chordWidth(chord)
                        drawText(content, (cx - w / 2f).coerceAtLeast(measureStartX + 2f), chordY, 8.5f, chord, Font.HELVETICA_BOLD, 0.157f, 0.365f, 0.302f)
                    }

                    // Nuance (pp..ff) sous les paroles ou la portée
                    event.dynamic?.let { dyn ->
                        drawText(content, cx - 5f, dynamicY, 8.5f, dyn.label, Font.TIMES_ITALIC, 0.12f, 0.11f, 0.10f)
                    }

                    // Marque de triolet / tuplet imbriqué
                    event.tuplet?.let { tup ->
                        drawText(content, cx - 2f, bottomLineY + 4f * lineSpacing + 10f, 7.5f, tup.displayLabel, Font.TIMES_ITALIC, 0.12f, 0.11f, 0.10f)
                    }

                    // Repère de respiration (') au-dessus de la ligne supérieure à droite de la note
                    if (event.breathMark) {
                        drawText(
                            sb = content,
                            x = cx + rx + 5f,
                            y = breathY,
                            size = 13f,
                            text = "'",
                            font = Font.TIMES_BOLD,
                            r = 0.157f,
                            g = 0.365f,
                            b = 0.302f,
                        )
                    }

                    if (labelY != null) {
                        // Nom de note discret sous la portée (décalé sous la tête si note grave sur ligne supplémentaire)
                        val noteLabel = stepLabel(event.pitch.step, isEnglish) +
                            (if (event.pitch.alter > 0) "#" else if (event.pitch.alter < 0) "b" else "")
                        drawText(
                            sb = content,
                            x = cx - 5f,
                            y = labelY,
                            size = 7.5f,
                            text = noteLabel,
                            font = Font.HELVETICA,
                            r = 0.42f,
                            g = 0.40f,
                            b = 0.36f,
                        )

                        // Paroles syllabiques centrées sous la portée
                        val lyricText = event.lyric?.trim()
                        if (!lyricText.isNullOrEmpty()) {
                            val fullWidth = lyricWidth(lyricText)
                            drawText(
                                sb = content,
                                x = cx - fullWidth / 2f,
                                y = labelY - 11f,
                                size = 8.5f,
                                text = lyricText,
                                font = Font.HELVETICA,
                                r = 0.12f,
                                g = 0.11f,
                                b = 0.10f,
                            )
                        }
                    }
                }
                is Rest -> {
                    val rest = event.staffMark()
                    drawSymbol(content, rest.symbol, cx + rest.x * lineSpacing, bottomLineY + rest.y * lineSpacing, lineSpacing)
                }
            }
        }

        for (layout in beamLayouts) {
            val half = layout.thickness / 2f
            for (beam in layout.segments) {
                content.appendLine("0.12 0.11 0.10 rg")
                content.appendLine("${fmt(beam.startX)} ${fmt(beam.startY + half)} m")
                content.appendLine("${fmt(beam.endX)} ${fmt(beam.endY + half)} l")
                content.appendLine("${fmt(beam.endX)} ${fmt(beam.endY - half)} l")
                content.appendLine("${fmt(beam.startX)} ${fmt(beam.startY - half)} l h f")
            }
        }
    }

    private fun drawTimeSignature(content: StringBuilder, time: TimeSignature, x: Float, topY: Float, lineSpacing: Float) {
        drawText(
            sb = content,
            x = x,
            y = topY - lineSpacing * 1.75f,
            size = 12f,
            text = "${time.beats}",
            font = Font.TIMES_BOLD,
            r = 0.12f,
            g = 0.11f,
            b = 0.10f,
        )
        drawText(
            sb = content,
            x = x,
            y = topY - lineSpacing * 3.75f,
            size = 12f,
            text = "${time.unit}",
            font = Font.TIMES_BOLD,
            r = 0.12f,
            g = 0.11f,
            b = 0.10f,
        )
    }

    private fun drawSymbol(content: StringBuilder, symbol: StaffSymbol, x: Float, y: Float, spacing: Float) {
        val scale = spacing / 250f
        content.appendLine("q $scale 0 0 $scale ${fmt(x)} ${fmt(y)} cm")
        content.appendLine("0.12 0.11 0.10 rg")
        symbol.draw(PdfOutline(content))
        content.appendLine("f Q")
    }

    private class PdfOutline(val stream: StringBuilder) : StaffOutline {
        override fun moveTo(x: Int, y: Int) { stream.appendLine("$x $y m") }
        override fun lineTo(x: Int, y: Int) { stream.appendLine("$x $y l") }
        override fun curveTo(a: Int, b: Int, c: Int, d: Int, x: Int, y: Int) {
            stream.appendLine("$a $b $c $d $x $y c")
        }
        override fun closePath() { stream.appendLine("h") }
    }

    private fun drawQrMatrix(
        sb: StringBuilder,
        qr: QrCodeEncoder.QrMatrix,
        x: Float,
        y: Float,
        boxSize: Float,
    ) {
        val cell = boxSize / (qr.size + 8)
        sb.appendLine("0.118 0.114 0.102 rg") // Encre #1E1D1A
        for (row in 0 until qr.size) {
            // Regroupe les modules sombres adjacents sur une même ligne pour alléger le flux PDF
            var col = 0
            while (col < qr.size) {
                if (qr[col, row]) {
                    val startCol = col
                    while (col < qr.size && qr[col, row]) col++
                    val runLen = col - startCol
                    val rx = x + (4 + startCol) * cell
                    val ry = y + (4 + qr.size - 1 - row) * cell
                    sb.appendLine("${fmt(rx)} ${fmt(ry)} ${fmt(runLen * cell + 0.04f)} ${fmt(cell + 0.04f)} re")
                } else {
                    col++
                }
            }
        }
        sb.appendLine("f")
    }

    /**
     * Dessine le logo officiel de Fredonne en vectoriel PDF :
     * fond carré arrondi ocre ambré (#D97706) + double croche ligaturée sombre (#111318).
     */
    private fun drawFredonneLogo(sb: StringBuilder, x: Float, y: Float, size: Float) {
        val scale = size / 36f
        val corner = 9f * scale
        drawRoundedRect(
            sb = sb,
            x = x,
            y = y,
            w = size,
            h = size,
            r = corner,
            fillR = 0.851f,
            fillG = 0.467f,
            fillB = 0.024f, // #D97706
            strokeR = 0.706f,
            strokeG = 0.325f,
            strokeB = 0.035f,
        )

        // Coordonnées internes basées sur le SVG 36x36 (origine en haut dans le SVG -> inversée en Y pour PDF)
        fun lx(svgX: Float): Float = x + svgX * scale
        fun ly(svgY: Float): Float = y + (36f - svgY) * scale

        // Deux têtes de notes : (12.5, 24.5) et (23.5, 22.0) de rayon 3.0
        val rHead = 3.0f * scale
        drawOval(sb, lx(12.5f), ly(24.5f), rHead, rHead * 0.88f, filled = true, r = 0.067f, g = 0.075f, b = 0.094f)
        drawOval(sb, lx(23.5f), ly(22.0f), rHead, rHead * 0.88f, filled = true, r = 0.067f, g = 0.075f, b = 0.094f)

        // Hampes et ligature oblique : M15 24 V11 L26 8.5 V21.5
        val stemW = (2.4f * scale).coerceAtLeast(1.1f)
        drawLine(sb, lx(15f), ly(24f), lx(15f), ly(11f), stemW, 0.067f, 0.075f, 0.094f)
        drawLine(sb, lx(15f), ly(11f), lx(26f), ly(8.5f), stemW * 1.15f, 0.067f, 0.075f, 0.094f)
        drawLine(sb, lx(26f), ly(8.5f), lx(26f), ly(21.5f), stemW, 0.067f, 0.075f, 0.094f)
    }

    private enum class Font(val pdfName: String) {
        HELVETICA("/F1"),
        HELVETICA_BOLD("/F2"),
        TIMES_BOLD("/F3"),
        TIMES_ITALIC("/F4"),
    }

    private fun fmt(v: Float): String {
        val scaled = (v * 100f).roundToInt()
        val intPart = scaled / 100
        val fracPart = kotlin.math.abs(scaled % 100)
        return if (fracPart == 0) "$intPart" else "$intPart.${fracPart.toString().padStart(2, '0')}"
    }

    private fun drawLine(
        sb: StringBuilder,
        x1: Float,
        y1: Float,
        x2: Float,
        y2: Float,
        width: Float,
        r: Float,
        g: Float,
        b: Float,
    ) {
        sb.appendLine("${fmt(r)} ${fmt(g)} ${fmt(b)} RG")
        sb.appendLine("1 J 1 j") // Extrémités et jointures arrondies
        sb.appendLine("${fmt(width)} w")
        sb.appendLine("${fmt(x1)} ${fmt(y1)} m ${fmt(x2)} ${fmt(y2)} l S")
    }

    private fun drawRect(
        sb: StringBuilder,
        x: Float,
        y: Float,
        w: Float,
        h: Float,
        r: Float,
        g: Float,
        b: Float,
    ) {
        sb.appendLine("${fmt(r)} ${fmt(g)} ${fmt(b)} rg")
        sb.appendLine("${fmt(x)} ${fmt(y)} ${fmt(w)} ${fmt(h)} re f")
    }

    private fun drawStrokedRect(
        sb: StringBuilder,
        x: Float,
        y: Float,
        w: Float,
        h: Float,
        width: Float,
        r: Float,
        g: Float,
        b: Float,
    ) {
        sb.appendLine("${fmt(r)} ${fmt(g)} ${fmt(b)} RG")
        sb.appendLine("${fmt(width)} w")
        sb.appendLine("${fmt(x)} ${fmt(y)} ${fmt(w)} ${fmt(h)} re S")
    }

    private fun drawRoundedRect(
        sb: StringBuilder,
        x: Float,
        y: Float,
        w: Float,
        h: Float,
        r: Float,
        fillR: Float,
        fillG: Float,
        fillB: Float,
        strokeR: Float,
        strokeG: Float,
        strokeB: Float,
    ) {
        val k = 0.5522847f * r
        sb.appendLine("${fmt(fillR)} ${fmt(fillG)} ${fmt(fillB)} rg")
        sb.appendLine("${fmt(strokeR)} ${fmt(strokeG)} ${fmt(strokeB)} RG")
        sb.appendLine("0.8 w")
        sb.appendLine("${fmt(x + r)} ${fmt(y)} m")
        sb.appendLine("${fmt(x + w - r)} ${fmt(y)} l")
        sb.appendLine("${fmt(x + w - r + k)} ${fmt(y)} ${fmt(x + w)} ${fmt(y + r - k)} ${fmt(x + w)} ${fmt(y + r)} c")
        sb.appendLine("${fmt(x + w)} ${fmt(y + h - r)} l")
        sb.appendLine("${fmt(x + w)} ${fmt(y + h - r + k)} ${fmt(x + w - r + k)} ${fmt(y + h)} ${fmt(x + w - r)} ${fmt(y + h)} c")
        sb.appendLine("${fmt(x + r)} ${fmt(y + h)} l")
        sb.appendLine("${fmt(x + r - k)} ${fmt(y + h)} ${fmt(x)} ${fmt(y + h - r + k)} ${fmt(x)} ${fmt(y + h - r)} c")
        sb.appendLine("${fmt(x)} ${fmt(y + r)} l")
        sb.appendLine("${fmt(x)} ${fmt(y + r - k)} ${fmt(x + r - k)} ${fmt(y)} ${fmt(x + r)} ${fmt(y)} c")
        sb.appendLine("B")
    }

    private fun drawOval(
        sb: StringBuilder,
        cx: Float,
        cy: Float,
        rx: Float,
        ry: Float,
        filled: Boolean,
        r: Float,
        g: Float,
        b: Float,
    ) {
        val k = 0.5522847f
        val ox = rx * k
        val oy = ry * k
        if (filled) {
            sb.appendLine("${fmt(r)} ${fmt(g)} ${fmt(b)} rg")
        } else {
            sb.appendLine("${fmt(r)} ${fmt(g)} ${fmt(b)} RG")
            sb.appendLine("1.3 w")
        }
        sb.appendLine("${fmt(cx - rx)} ${fmt(cy)} m")
        sb.appendLine("${fmt(cx - rx)} ${fmt(cy + oy)} ${fmt(cx - ox)} ${fmt(cy + ry)} ${fmt(cx)} ${fmt(cy + ry)} c")
        sb.appendLine("${fmt(cx + ox)} ${fmt(cy + ry)} ${fmt(cx + rx)} ${fmt(cy + oy)} ${fmt(cx + rx)} ${fmt(cy)} c")
        sb.appendLine("${fmt(cx + rx)} ${fmt(cy - oy)} ${fmt(cx + ox)} ${fmt(cy - ry)} ${fmt(cx)} ${fmt(cy - ry)} c")
        sb.appendLine("${fmt(cx - ox)} ${fmt(cy - ry)} ${fmt(cx - rx)} ${fmt(cy - oy)} ${fmt(cx - rx)} ${fmt(cy)} c")
        sb.appendLine(if (filled) "f" else "S")
    }

    private fun drawText(
        sb: StringBuilder,
        x: Float,
        y: Float,
        size: Float,
        text: String,
        font: Font,
        r: Float,
        g: Float,
        b: Float,
    ) {
        val safe = escapePdfText(text)
        sb.appendLine("BT")
        sb.appendLine("${fmt(r)} ${fmt(g)} ${fmt(b)} rg")
        sb.appendLine("${font.pdfName} ${fmt(size)} Tf")
        sb.appendLine("${fmt(x)} ${fmt(y)} Td")
        sb.appendLine("($safe) Tj")
        sb.appendLine("ET")
    }

    // Majorants de largeur en cadratins pour Times-Bold.
    private fun titleUnits(title: String): Float = title.fold(0f) { width, c ->
        width + when (c) {
            ' ' -> 0.25f
            in "il.,:;!'" -> 0.34f
            in "mwMWŒœ" -> 1.05f
            in 'a'..'z', in '0'..'9' -> 0.56f
            in 'A'..'Z' -> 0.8f
            else -> 1.05f
        }
    }

    private fun fitTitle(title: String, units: Float): String {
        if (titleUnits(title) <= units + 0.001f) return title
        var available = units - 1.05f
        return title.takeWhile { c ->
            available -= titleUnits(c.toString())
            available >= 0f
        }.trimEnd() + "…"
    }

    private fun escapePdfText(s: String): String = buildString {
        for (c in s) {
            when (c) {
                '\\', '(', ')' -> append('\\').append(c)
                in ' '..'~' -> append(c)
                '♭' -> append('b')
                '♯' -> append('#')
                else -> {
                    // Les polices standard du PDF utilisent WinAnsi (Windows-1252).
                    val code = when (c) {
                        in '\u00a0'..'\u00ff' -> c.code
                        'Œ' -> 140
                        'œ' -> 156
                        '…' -> 133
                        '‘' -> 145
                        '’' -> 146
                        '“' -> 147
                        '”' -> 148
                        '–' -> 150
                        '—' -> 151
                        'Ÿ' -> 159
                        '€' -> 128
                        else -> 63
                    }
                    append('\\').append(code.toString(8).padStart(3, '0'))
                }
            }
        }
    }

    private fun buildPdf(pages: List<String>, paperSize: PdfPaperSize = PdfPaperSize.A4): ByteArray {
        val objects = mutableListOf<String>()
        fun addObject(body: String) {
            objects.add("${objects.size + 1} 0 obj\n$body\nendobj\n")
        }
        val kids = pages.indices.joinToString(" ") { "${7 + 2 * it} 0 R" }
        addObject("<< /Type /Catalog /Pages 2 0 R >>")
        addObject("<< /Type /Pages /Kids [$kids] /Count ${pages.size} >>")
        val fonts = listOf("Helvetica", "Helvetica-Bold", "Times-Bold", "Times-Italic")
        for (font in fonts) {
            addObject("<< /Type /Font /Subtype /Type1 /BaseFont /$font /Encoding /WinAnsiEncoding >>")
        }
        val resources = "<< /Font << /F1 3 0 R /F2 4 0 R /F3 5 0 R /F4 6 0 R >> >>"
        val w = paperSize.widthPt.roundToInt()
        val h = paperSize.heightPt.roundToInt()
        for (page in pages) {
            val streamId = objects.size + 2
            addObject("<< /Type /Page /Parent 2 0 R /MediaBox [0 0 $w $h] /Resources $resources /Contents $streamId 0 R >>")
            addObject("<< /Length ${page.encodeToByteArray().size} >>\nstream\n$page\nendstream")
        }

        val sb = StringBuilder("%PDF-1.4\n")
        val offsets = IntArray(objects.size)
        var xrefOffset = sb.length
        for (i in objects.indices) {
            offsets[i] = xrefOffset
            sb.append(objects[i])
            xrefOffset += objects[i].encodeToByteArray().size
        }
        sb.append("xref\n")
        sb.append("0 ${objects.size + 1}\n")
        sb.append("0000000000 65535 f \n")
        for (off in offsets) {
            sb.append(off.toString().padStart(10, '0')).append(" 00000 n \n")
        }
        sb.append("trailer\n<< /Size ${objects.size + 1} /Root 1 0 R >>\n")
        sb.append("startxref\n$xrefOffset\n%%EOF\n")
        return sb.toString().encodeToByteArray()
    }

    private fun stepLabel(step: Step, isEnglish: Boolean): String = if (isEnglish) {
        when (step) {
            Step.C -> "C"
            Step.D -> "D"
            Step.E -> "E"
            Step.F -> "F"
            Step.G -> "G"
            Step.A -> "A"
            Step.B -> "B"
        }
    } else {
        when (step) {
            Step.C -> "Do"
            Step.D -> "Ré"
            Step.E -> "Mi"
            Step.F -> "Fa"
            Step.G -> "Sol"
            Step.A -> "La"
            Step.B -> "Si"
        }
    }

    private fun formatKey(key: Key, isEnglish: Boolean): String {
        val acc = when {
            key.tonicAlter > 0 -> "#"
            key.tonicAlter < 0 -> "b"
            else -> ""
        }
        val mode = if (isEnglish) {
            if (key.mode == Mode.MAJOR) "major" else "minor"
        } else {
            if (key.mode == Mode.MAJOR) "majeur" else "mineur"
        }
        return "${stepLabel(key.tonicStep, isEnglish)}$acc $mode"
    }

    private fun instrumentDisplayName(instrument: Instrument?, isEnglish: Boolean): String = if (isEnglish) {
        when (instrument?.id) {
            null -> "Concert pitch (C)"
            "flute" -> "Flute (C)"
            "oboe" -> "Oboe (C)"
            "clarinet_bb" -> "Clarinet (Bb)"
            "sax_soprano" -> "Soprano sax (Bb)"
            "sax_alto" -> "Alto sax (Eb)"
            "sax_tenor" -> "Tenor sax (Bb)"
            "sax_baritone" -> "Baritone sax (Eb)"
            "trumpet_bb" -> "Trumpet (Bb)"
            "horn_f" -> "French horn (F)"
            "trombone" -> "Trombone (C, bass clef)"
            "violin" -> "Violin (C)"
            "harp_celtic" -> "Celtic harp (C)"
            "harp_pedal" -> "Pedal harp (C)"
            "guitar" -> "Guitar (C, 8va)"
            "bass_electric" -> "Bass (C, bass clef)"
            "contrabass" -> "Double bass (bass clef)"
            "voice_soprano" -> "Soprano voice"
            "voice_alto" -> "Alto voice"
            "voice_tenor" -> "Tenor voice (8vb)"
            "voice_bass" -> "Bass voice (bass clef)"
            else -> instrument.id
        }
    } else {
        when (instrument?.id) {
            null -> "Sons réels (Ut)"
            "flute" -> "Flûte (Ut)"
            "oboe" -> "Hautbois (Ut)"
            "clarinet_bb" -> "Clarinette (Sib)"
            "sax_soprano" -> "Saxophone soprano (Sib)"
            "sax_alto" -> "Saxophone alto (Mib)"
            "sax_tenor" -> "Saxophone ténor (Sib)"
            "sax_baritone" -> "Saxophone baryton (Mib)"
            "trumpet_bb" -> "Trompette (Sib)"
            "horn_f" -> "Cor (Fa)"
            "trombone" -> "Trombone (Ut, clé de Fa)"
            "violin" -> "Violon (Ut)"
            "harp_celtic" -> "Harpe celtique (Ut)"
            "harp_pedal" -> "Harpe à pédales (Ut)"
            "guitar" -> "Guitare (Ut, 8va)"
            "bass_electric" -> "Basse (Ut, clé de Fa)"
            "contrabass" -> "Contrebasse (clé de Fa)"
            "voice_soprano" -> "Voix Soprano"
            "voice_alto" -> "Voix Alto"
            "voice_tenor" -> "Voix Ténor (Sol 8vb)"
            "voice_bass" -> "Voix Basse (clé de Fa)"
            else -> instrument.id
        }
    }
}
