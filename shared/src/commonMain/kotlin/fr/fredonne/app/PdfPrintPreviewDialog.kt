package fr.fredonne.app

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import fr.fredonne.core.music.AbcCodec
import fr.fredonne.core.music.Clef
import fr.fredonne.core.music.Durations
import fr.fredonne.core.music.Measure
import fr.fredonne.core.music.MeasureAccidentals
import fr.fredonne.core.music.Melody
import fr.fredonne.core.music.Note
import fr.fredonne.core.music.PdfOptions
import fr.fredonne.core.music.PdfPaperSize
import fr.fredonne.core.music.PdfPreviewPage
import fr.fredonne.core.music.PdfStaffScale
import fr.fredonne.core.music.QrChunker
import fr.fredonne.core.music.QrCodeEncoder
import fr.fredonne.core.music.Rest
import fr.fredonne.core.music.StaffHeader
import fr.fredonne.core.music.StaffOutline
import fr.fredonne.core.music.StaffSymbol
import fr.fredonne.core.music.applyCapoToChordSymbol
import fr.fredonne.core.music.beamGroups
import fr.fredonne.core.music.beamStemUp
import fr.fredonne.core.music.computePdfPreview
import fr.fredonne.core.music.flagCount
import fr.fredonne.core.music.layoutBeam
import fr.fredonne.core.music.staffMark

/**
 * Aperçu d'impression vectoriel multiplateforme partageant exactement la mise en page de `ScorePdfGenerator`.
 * Esthétique Pilmil : surface plane sans ombre, rayons <= 4 dp, accent unique, labels mono MAJUSCULES.
 */
@Composable
internal fun PdfPrintPreviewDialog(
    state: EditorState,
    initialOptions: PdfOptions = PdfOptions(),
    onOptionsChange: (PdfOptions) -> Unit = {},
    onPrint: (PdfOptions) -> Unit,
    onSave: (PdfOptions) -> Unit,
    onShare: (PdfOptions) -> Unit,
    onDismiss: () -> Unit,
) {
    var options by remember(initialOptions) { mutableStateOf(initialOptions) }
    var pageIndex by remember { mutableIntStateOf(0) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        PdfPrintPreviewContent(
            state = state,
            options = options,
            pageIndex = pageIndex,
            onOptionsChange = { next ->
                options = next
                pageIndex = 0
                onOptionsChange(next)
            },
            onPageIndexChange = { pageIndex = it },
            onPrint = { onPrint(options) },
            onSave = { onSave(options) },
            onShare = { onShare(options) },
            onDismiss = onDismiss,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PdfPrintPreviewContent(
    state: EditorState,
    options: PdfOptions,
    pageIndex: Int,
    onOptionsChange: (PdfOptions) -> Unit,
    onPageIndexChange: (Int) -> Unit,
    onPrint: () -> Unit,
    onSave: () -> Unit,
    onShare: () -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = LocalFredonnePalette.current
    val pages = remember(state.melody, state.lowerVoice, state.instrument, options, state.capoFret) {
        computePdfPreview(
            melody = state.melody,
            instrument = state.instrument,
            lowerVoice = state.lowerVoice,
            options = options,
            capoFret = state.capoFret,
        )
    }
    val safeIdx = pageIndex.coerceIn(0, (pages.size - 1).coerceAtLeast(0))
    val activePage = pages[safeIdx]
    val displayTitle = state.title.trim().ifBlank { tr("Partition Fredonne", "Fredonne Score") }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = palette.paper,
        shadowElevation = 0.dp,
        tonalElevation = 0.dp,
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // En-tête sobre
            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = tr("Aperçu d’impression", "Print preview"),
                    fontFamily = FontFamily.Serif,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.ink,
                    modifier = Modifier.align(Alignment.CenterVertically).semantics { heading() },
                )
                OutlinedButton(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(4.dp),
                    border = BorderStroke(1.dp, palette.borderStrong),
                    modifier = Modifier.align(Alignment.CenterVertically).heightIn(min = 48.dp),
                ) {
                    Text(tr("Fermer", "Close"), color = palette.ink, maxLines = 1)
                }
            }
            HorizontalDivider(thickness = 1.dp, color = palette.border)

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // Paramètres papier & échelle
                Text(
                    text = tr("FORMAT PAPIER", "PAPER SIZE"),
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    letterSpacing = 0.08.em,
                    color = palette.muted,
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    PdfPaperSize.entries.forEach { size ->
                        PreviewChoiceButton(
                            label = if (size == PdfPaperSize.A4) "A4" else "Letter",
                            selected = options.paperSize == size,
                            onClick = { onOptionsChange(options.copy(paperSize = size)) },
                        )
                    }
                    PdfStaffScale.entries.forEach { scale ->
                        val lbl = when (scale) {
                            PdfStaffScale.COMPACT -> tr("Petit", "Small")
                            PdfStaffScale.NORMAL -> tr("Normal", "Normal")
                            PdfStaffScale.LARGE -> tr("Grand", "Large")
                        }
                        PreviewChoiceButton(
                            label = lbl,
                            selected = options.staffScale == scale,
                            onClick = { onOptionsChange(options.copy(staffScale = scale)) },
                        )
                    }
                }

                // Pagination
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    OutlinedButton(
                        onClick = { onPageIndexChange((safeIdx - 1).coerceAtLeast(0)) },
                        enabled = safeIdx > 0,
                        shape = RoundedCornerShape(4.dp),
                        border = BorderStroke(1.dp, if (safeIdx > 0) palette.borderStrong else palette.border),
                        modifier = Modifier.heightIn(min = 48.dp).widthIn(min = 48.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp),
                    ) {
                        Icon(
                            Icons.Default.ChevronLeft,
                            contentDescription = tr("Page précédente", "Previous page"),
                            tint = if (safeIdx > 0) palette.ink else palette.muted,
                        )
                    }
                    Text(
                        text = trf("PAGE {0} / {1}", "PAGE {0} / {1}", safeIdx + 1, pages.size),
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        letterSpacing = 0.08.em,
                        color = palette.ink,
                    )
                    OutlinedButton(
                        onClick = { onPageIndexChange((safeIdx + 1).coerceAtMost(pages.lastIndex)) },
                        enabled = safeIdx < pages.lastIndex,
                        shape = RoundedCornerShape(4.dp),
                        border = BorderStroke(1.dp, if (safeIdx < pages.lastIndex) palette.borderStrong else palette.border),
                        modifier = Modifier.heightIn(min = 48.dp).widthIn(min = 48.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp),
                    ) {
                        Icon(
                            Icons.Default.ChevronRight,
                            contentDescription = tr("Page suivante", "Next page"),
                            tint = if (safeIdx < pages.lastIndex) palette.ink else palette.muted,
                        )
                    }
                }

                // Feuille vectorielle
                BoxWithConstraints(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    val sheetRatio = activePage.widthPt / activePage.heightPt
                    val paperBg = Color(0xFFFDFBF8)
                    val paperInk = Color(0xFF141413)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 520.dp)
                            .aspectRatio(sheetRatio)
                            .background(paperBg)
                            .border(1.dp, palette.borderStrong, RoundedCornerShape(0.dp)),
                    ) {
                        PdfPagePreviewCanvas(
                            page = activePage,
                            title = displayTitle,
                            state = state,
                            tempoBpm = state.tempoBpm,
                            capoFret = state.capoFret,
                            paperInk = paperInk,
                            accentColor = Color(0xFF285D4D),
                            totalMeasures = state.melody.measures.size,
                            modifier = Modifier
                                .fillMaxSize()
                                .semantics {
                                    contentDescription = trf(
                                        "Aperçu page {0} sur {1}, {2} système(s)",
                                        "Preview page {0} of {1}, {2} system(s)",
                                        safeIdx + 1,
                                        pages.size,
                                        activePage.systems.size,
                                    )
                                },
                        )
                    }
                }
            }

            HorizontalDivider(thickness = 1.dp, color = palette.border)
            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = onPrint,
                    shape = RoundedCornerShape(4.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.sage,
                        contentColor = palette.onSage,
                    ),
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(tr("Imprimer", "Print"), maxLines = 1)
                }
                OutlinedButton(
                    onClick = onSave,
                    shape = RoundedCornerShape(4.dp),
                    border = BorderStroke(1.dp, palette.borderStrong),
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(tr("Enregistrer", "Save"), color = palette.ink, maxLines = 1)
                }
                OutlinedButton(
                    onClick = onShare,
                    shape = RoundedCornerShape(4.dp),
                    border = BorderStroke(1.dp, palette.borderStrong),
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(tr("Partager", "Share"), color = palette.ink, maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun PreviewChoiceButton(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val palette = LocalFredonnePalette.current
    if (selected) {
        Button(
            onClick = onClick,
            shape = RoundedCornerShape(4.dp),
            colors = ButtonDefaults.buttonColors(containerColor = palette.sage, contentColor = palette.onSage),
            contentPadding = PaddingValues(horizontal = 12.dp),
            modifier = Modifier.heightIn(min = 48.dp),
        ) { Text(label, maxLines = 1) }
    } else {
        OutlinedButton(
            onClick = onClick,
            shape = RoundedCornerShape(4.dp),
            border = BorderStroke(1.dp, palette.borderStrong),
            contentPadding = PaddingValues(horizontal = 12.dp),
            modifier = Modifier.heightIn(min = 48.dp),
        ) { Text(label, color = palette.ink, maxLines = 1) }
    }
}

@Composable
private fun PdfPagePreviewCanvas(
    page: PdfPreviewPage,
    title: String,
    state: EditorState,
    tempoBpm: Int,
    capoFret: Int,
    paperInk: Color,
    accentColor: Color,
    totalMeasures: Int,
    modifier: Modifier = Modifier,
) {
    val textMeasurer = rememberTextMeasurer()
    val qrMatrices = remember(page.showFooterQrZone, state.melody, state.instrument, tempoBpm, title) {
        if (!page.showFooterQrZone) {
            emptyList()
        } else {
            val payload = AbcCodec.encode(
                melody = state.melody,
                instrument = state.instrument,
                tempoBpm = tempoBpm,
                title = title,
            )
            val chunks = QrChunker.split(payload)
            if (chunks.size <= 3) chunks.mapNotNull { QrCodeEncoder.encodeOrNull(it) }.takeIf { it.size == chunks.size }.orEmpty()
            else emptyList()
        }
    }

    Canvas(modifier = modifier) {
        val sx = size.width / page.widthPt
        val sy = size.height / page.heightPt
        fun px(x: Float) = x * sx
        fun py(pdfY: Float) = (page.heightPt - pdfY) * sy

        val lineStep = page.lineSpacingPt
        val spx = lineStep * sx
        val thinStroke = (0.75f * sx).coerceAtLeast(0.7f)
        val symScale = spx / 250f
        val paths = StaffSymbol.entries.associateWith { symbol ->
            val path = Path()
            symbol.draw(object : StaffOutline {
                override fun moveTo(x: Int, y: Int) = path.moveTo(x * symScale, -y * symScale)
                override fun lineTo(x: Int, y: Int) = path.lineTo(x * symScale, -y * symScale)
                override fun curveTo(a: Int, b: Int, c: Int, d: Int, x: Int, y: Int) =
                    path.cubicTo(a * symScale, -b * symScale, c * symScale, -d * symScale, x * symScale, -y * symScale)
                override fun closePath() = path.close()
            })
            path
        }

        // Tailles liées à l’échelle de la feuille PDF pour éviter tout chevauchement à fontScale=2.0
        val titleStyle = TextStyle(color = paperInk, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = (18f * sx).toSp())
        val metaStyle = TextStyle(color = Color(0xFF5D5950), fontFamily = FontFamily.Monospace, fontSize = (9.5f * sx).toSp())
        val chordStyle = TextStyle(color = accentColor, fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = (9.5f * sx).toSp())
        val numStyle = TextStyle(color = Color(0xFF6B665B), fontFamily = FontFamily.Monospace, fontSize = (8.5f * sx).toSp())
        val timeStyle = TextStyle(color = paperInk, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = (16f * sx).toSp())
        val lyricStyle = TextStyle(color = paperInk, fontFamily = FontFamily.SansSerif, fontSize = (8.5f * sx).toSp())
        val dynStyle = TextStyle(color = paperInk, fontFamily = FontFamily.Serif, fontStyle = FontStyle.Italic, fontWeight = FontWeight.Bold, fontSize = (9.5f * sx).toSp())
        val tupStyle = TextStyle(color = paperInk, fontFamily = FontFamily.Serif, fontStyle = FontStyle.Italic, fontWeight = FontWeight.SemiBold, fontSize = (8f * sx).toSp())

        // Cadre de marge discret
        drawRect(
            color = Color(0xFFDAD6CC),
            topLeft = Offset(px(24f), py(page.heightPt - 24f)),
            size = Size((page.widthPt - 48f) * sx, (page.heightPt - 48f) * sy),
            style = Stroke(width = 1f),
        )

        // En-tête
        drawLine(
            color = accentColor,
            start = Offset(px(page.marginX), py(page.heightPt - 42f)),
            end = Offset(px(page.widthPt - page.marginX), py(page.heightPt - 42f)),
            strokeWidth = 2f,
        )
        drawText(
            textMeasurer = textMeasurer,
            text = title,
            style = titleStyle,
            topLeft = Offset(px(page.marginX + 8f), py(page.headerBottomY + 46f)),
            maxLines = 1,
        )
        val capoLabel = if (capoFret > 0) " · Capo $capoFret" else ""
        drawText(
            textMeasurer = textMeasurer,
            text = "${page.writtenTime.beats}/${page.writtenTime.unit} · $tempoBpm BPM$capoLabel",
            style = metaStyle,
            topLeft = Offset(px(page.marginX + 8f), py(page.headerBottomY + 22f)),
            maxLines = 1,
        )

        fun DrawScope.drawStaffEvents(
            measure: Measure,
            measureIndex: Int,
            eventXs: List<Float>,
            clef: Clef,
            bottomLinePdfY: Float,
            topPdfY: Float,
            chordPdfY: Float,
            labelPdfY: Float,
            dynamicPdfY: Float,
            startXPt: Float,
            isPrimaryVoice: Boolean,
        ) {
            val bottomD = clef.bottomLinePitch.diatonic
            val bottomY = py(bottomLinePdfY)
            val topY = py(topPdfY)
            val rx = spx * 0.56f
            val ry = spx * 0.39f
            val stepHalf = spx / 2f
            val wrapper = Melody(page.writtenKey, page.writtenTime, listOf(measure))

            val beamedStems = mutableMapOf<Int, Pair<Boolean, Float>>()
            val beamLayouts = wrapper.beamGroups(0).map { group ->
                val notes = group.map { measure.events[it.eventIndex] as Note }
                val stemUp = beamStemUp(notes.map { it.pitch.diatonic - bottomD - 4 })
                val stemOffset = spx * 0.50f * if (stemUp) 1f else -1f
                val beam = layoutBeam(
                    notes = group,
                    stemXs = group.map { px(eventXs[it.eventIndex]) + stemOffset },
                    headYs = notes.map { -(bottomY - (it.pitch.diatonic - bottomD) * stepHalf) },
                    stemUp = stemUp,
                    spacing = spx,
                    stemLength = spx * 2.65f,
                    stemWidth = (spx * 0.11f).coerceAtLeast(0.8f),
                )
                group.forEachIndexed { i, n -> beamedStems[n.eventIndex] = stemUp to -beam.stemEndYs[i] }
                beam
            }

            val accidentals = MeasureAccidentals(page.writtenKey)
            measure.events.forEachIndexed { eIdx, ev ->
                val xPt = eventXs.getOrNull(eIdx) ?: return@forEachIndexed
                val cx = px(xPt)
                when (ev) {
                    is Note -> {
                        val d = ev.pitch.diatonic
                        val cy = bottomY - (d - bottomD) * stepHalf

                        // Lignes supplémentaires
                        val ledgerHalfW = rx * 1.5f
                        if (d <= bottomD - 2) {
                            var ld = bottomD - 2
                            while (ld >= d) {
                                val ly = bottomY - (ld - bottomD) * stepHalf
                                drawLine(paperInk, Offset(cx - ledgerHalfW, ly), Offset(cx + ledgerHalfW, ly), thinStroke)
                                ld -= 2
                            }
                        } else if (d >= bottomD + 10) {
                            var ld = bottomD + 10
                            while (ld <= d) {
                                val ly = bottomY - (ld - bottomD) * stepHalf
                                drawLine(paperInk, Offset(cx - ledgerHalfW, ly), Offset(cx + ledgerHalfW, ly), thinStroke)
                                ld += 2
                            }
                        }

                        // Altération
                        accidentals.next(ev.pitch)?.let { sym ->
                            val accOffset = if (sym == StaffSymbol.DOUBLE_FLAT) 2.2f else 1.65f
                            translate(cx - spx * accOffset, cy) {
                                drawPath(paths.getValue(sym), color = paperInk)
                            }
                        }

                        // Tête de note (ronde / blanche creuses, noire et plus court pleines)
                        val isWhole = ev.written >= Durations.WHOLE
                        val isHalf = ev.written >= Durations.HALF && ev.written < Durations.WHOLE
                        rotate(degrees = if (isWhole) 0f else -16f, pivot = Offset(cx, cy)) {
                            if (isWhole || isHalf) {
                                drawOval(paperInk, Offset(cx - rx, cy - ry), Size(rx * 2, ry * 2), style = Stroke((spx * 0.14f).coerceAtLeast(0.8f)))
                            } else {
                                drawOval(paperInk, Offset(cx - rx, cy - ry), Size(rx * 2, ry * 2))
                            }
                        }

                        // Hampe & crochets
                        if (!isWhole) {
                            val beamed = beamedStems[eIdx]
                            val stemUp = beamed?.first ?: (d < bottomD + 4)
                            val stemX = if (stemUp) cx + rx * 0.88f else cx - rx * 0.88f
                            val stemEndY = beamed?.second ?: if (stemUp) cy - spx * 2.65f else cy + spx * 2.65f
                            drawLine(paperInk, Offset(stemX, cy), Offset(stemX, stemEndY), (spx * 0.11f).coerceAtLeast(0.8f))
                            val flags = if (beamed == null) flagCount(ev.written) else 0
                            repeat(flags) { f ->
                                val fy = if (stemUp) stemEndY + f * spx * 0.42f else stemEndY - f * spx * 0.42f
                                val dir = if (stemUp) spx else -spx
                                val flagPath = Path().apply {
                                    moveTo(stemX, fy)
                                    quadraticTo(stemX + spx * 0.62f, fy + dir * 0.38f, stemX + spx * 0.38f, fy + dir * 0.88f)
                                }
                                drawPath(flagPath, paperInk, style = Stroke((spx * 0.10f).coerceAtLeast(0.75f)))
                            }
                        }

                        // Point de prolongation
                        if (ev.written.numerator == 3L && ev.written.denominator >= 2L) {
                            drawCircle(paperInk, (spx * 0.15f).coerceAtLeast(1f), Offset(cx + rx + spx * 0.34f, cy - spx * 0.1f))
                        }

                        // Accord avec capodastre (voix 1)
                        if (isPrimaryVoice) {
                            ev.chordSymbol?.takeIf { it.isNotBlank() }?.let { raw ->
                                val chord = applyCapoToChordSymbol(raw, capoFret)
                                drawText(
                                    textMeasurer = textMeasurer,
                                    text = chord,
                                    style = chordStyle,
                                    topLeft = Offset(px((xPt - 6f).coerceAtLeast(startXPt + 2f)), py(chordPdfY + 9f)),
                                    maxLines = 1,
                                )
                            }
                        }

                        // Tuplet
                        ev.tuplet?.let { tup ->
                            val tl = textMeasurer.measure(tup.displayLabel, style = tupStyle)
                            drawText(tl, topLeft = Offset(cx - tl.size.width / 2f, topY - spx * 1.45f))
                        }

                        // Nuance
                        ev.dynamic?.let { dyn ->
                            val dl = textMeasurer.measure(dyn.label, style = dynStyle)
                            drawText(dl, topLeft = Offset(cx - dl.size.width / 2f, py(dynamicPdfY + 6f)))
                        }

                        // Paroles
                        ev.lyric?.trim()?.takeIf { it.isNotEmpty() }?.let { word ->
                            val ll = textMeasurer.measure(word, style = lyricStyle)
                            drawText(ll, topLeft = Offset(cx - ll.size.width / 2f, py(labelPdfY + 4f)))
                        }
                    }
                    is Rest -> {
                        val rest = ev.staffMark()
                        translate(cx + rest.x * spx, bottomY - rest.y * spx) {
                            drawPath(paths.getValue(rest.symbol), color = paperInk.copy(alpha = 0.85f))
                        }
                    }
                }
            }

            // Ligatures
            for (beamLayout in beamLayouts) {
                val half = beamLayout.thickness / 2f
                for (segment in beamLayout.segments) {
                    val beamPath = Path().apply {
                        moveTo(segment.startX, -segment.startY - half)
                        lineTo(segment.endX, -segment.endY - half)
                        lineTo(segment.endX, -segment.endY + half)
                        lineTo(segment.startX, -segment.startY + half)
                        close()
                    }
                    drawPath(beamPath, paperInk)
                }
            }

            // Suppression de l'avertissement inutilisé sur measureIndex
            if (measureIndex < 0) Unit
        }

        // Systèmes & portées
        val upperHeader = StaffHeader(page.clef, page.writtenKey.fifths)
        val lowerHeader = page.lowerClef?.let { StaffHeader(it, page.writtenKey.fifths) }

        page.systems.forEach { sys ->
            val endX = px(page.widthPt - page.marginX)
            val startX = px(page.marginX)
            val upperTopY = py(sys.topY)
            val upperBottomY = py(sys.bottomLineY)

            for (line in 0..4) {
                val y = py(sys.topY - line * lineStep)
                drawLine(paperInk.copy(alpha = 0.78f), Offset(startX, y), Offset(endX, y), thinStroke)
            }
            for (mark in upperHeader.symbols) {
                translate(px(sys.clefX) + mark.x * spx, upperBottomY - mark.y * spx) {
                    drawPath(paths.getValue(mark.symbol), color = paperInk)
                }
            }
            if (sys.hasTimeSignature) {
                val beatsL = textMeasurer.measure("${page.writtenTime.beats}", style = timeStyle)
                val unitL = textMeasurer.measure("${page.writtenTime.unit}", style = timeStyle)
                val tx = px(sys.timeX)
                drawText(beatsL, topLeft = Offset(tx - beatsL.size.width / 2f, upperTopY - spx * 0.1f))
                drawText(unitL, topLeft = Offset(tx - unitL.size.width / 2f, upperTopY + spx * 1.9f))
            }

            val lowerTop = sys.lowerTopY
            val lowerBottom = sys.lowerBottomLineY
            if (lowerTop != null && lowerBottom != null && lowerHeader != null) {
                val ltY = py(lowerTop)
                val lbY = py(lowerBottom)
                for (line in 0..4) {
                    val y = py(lowerTop - line * lineStep)
                    drawLine(paperInk.copy(alpha = 0.78f), Offset(startX, y), Offset(endX, y), thinStroke)
                }
                for (mark in lowerHeader.symbols) {
                    translate(px(sys.clefX) + mark.x * spx, lbY - mark.y * spx) {
                        drawPath(paths.getValue(mark.symbol), color = paperInk)
                    }
                }
                if (sys.hasTimeSignature) {
                    val beatsL = textMeasurer.measure("${page.writtenTime.beats}", style = timeStyle)
                    val unitL = textMeasurer.measure("${page.writtenTime.unit}", style = timeStyle)
                    val tx = px(sys.timeX)
                    drawText(beatsL, topLeft = Offset(tx - beatsL.size.width / 2f, ltY - spx * 0.1f))
                    drawText(unitL, topLeft = Offset(tx - unitL.size.width / 2f, ltY + spx * 1.9f))
                }
                // Barre de grand système + accolade piano
                drawLine(paperInk, Offset(startX, upperTopY), Offset(startX, lbY), thinStroke * 1.4f)
                val midY = (upperTopY + lbY) / 2f
                val brace = Path().apply {
                    moveTo(startX - spx * 0.12f, upperTopY)
                    cubicTo(startX - spx * 0.85f, upperTopY + spx * 1.2f, startX - spx * 0.1f, midY - spx, startX - spx * 0.65f, midY)
                    cubicTo(startX - spx * 0.1f, midY + spx, startX - spx * 0.85f, lbY - spx * 1.2f, startX - spx * 0.12f, lbY)
                }
                drawPath(brace, paperInk, style = Stroke(width = (spx * 0.18f).coerceAtLeast(1.1f)))
            } else {
                drawLine(paperInk, Offset(startX, upperTopY), Offset(startX, upperBottomY), thinStroke * 1.3f)
            }

            sys.measures.forEach { m ->
                drawText(
                    textMeasurer = textMeasurer,
                    text = "${m.index + 1}",
                    style = numStyle,
                    topLeft = Offset(px(m.startX + 2f), py(sys.numberY + 6f)),
                    maxLines = 1,
                )
                val barBottomY = if (lowerBottom != null) py(lowerBottom) else upperBottomY
                val mxStart = px(m.startX)
                val mxEnd = px(m.endX)
                if (m.measure.repeatStart) {
                    drawLine(paperInk, Offset(mxStart, upperTopY), Offset(mxStart, barBottomY), thinStroke * 2.2f)
                    drawLine(paperInk, Offset(mxStart + spx * 0.35f, upperTopY), Offset(mxStart + spx * 0.35f, barBottomY), thinStroke)
                    drawCircle(paperInk, (spx * 0.13f).coerceAtLeast(0.8f), Offset(mxStart + spx * 0.65f, upperTopY + spx * 1.5f))
                    drawCircle(paperInk, (spx * 0.13f).coerceAtLeast(0.8f), Offset(mxStart + spx * 0.65f, upperTopY + spx * 2.5f))
                }
                if (m.measure.repeatEnd) {
                    drawCircle(paperInk, (spx * 0.13f).coerceAtLeast(0.8f), Offset(mxEnd - spx * 0.65f, upperTopY + spx * 1.5f))
                    drawCircle(paperInk, (spx * 0.13f).coerceAtLeast(0.8f), Offset(mxEnd - spx * 0.65f, upperTopY + spx * 2.5f))
                    drawLine(paperInk, Offset(mxEnd - spx * 0.35f, upperTopY), Offset(mxEnd - spx * 0.35f, barBottomY), thinStroke)
                    drawLine(paperInk, Offset(mxEnd, upperTopY), Offset(mxEnd, barBottomY), thinStroke * 2.2f)
                } else if (m.index == totalMeasures - 1) {
                    drawLine(paperInk, Offset(mxEnd - spx * 0.35f, upperTopY), Offset(mxEnd - spx * 0.35f, barBottomY), thinStroke)
                    drawLine(paperInk, Offset(mxEnd, upperTopY), Offset(mxEnd, barBottomY), thinStroke * 2.2f)
                } else {
                    drawLine(paperInk, Offset(mxEnd, upperTopY), Offset(mxEnd, barBottomY), thinStroke)
                }

                m.measure.voltaEnding?.let { volta ->
                    val vy = py(sys.numberY + 12f)
                    drawLine(accentColor, Offset(mxStart + 2f, vy), Offset(mxStart + 2f, vy + spx * 0.9f), thinStroke)
                    drawLine(accentColor, Offset(mxStart + 2f, vy), Offset(mxEnd - 2f, vy), thinStroke)
                    drawText(textMeasurer.measure("$volta.", style = numStyle.copy(color = accentColor)), topLeft = Offset(mxStart + spx * 0.35f, vy + 1f))
                }
                m.measure.metricModulation?.let { mod ->
                    drawText(
                        textMeasurer.measure(mod.asciiLabel(), style = metaStyle.copy(color = accentColor), maxLines = 1),
                        topLeft = Offset(mxStart + spx * 1.6f, py(sys.numberY + 16f)),
                    )
                }
                m.measure.rehearsalMark?.takeIf { it.isNotBlank() }?.let { mark ->
                    val ml = textMeasurer.measure(mark, style = chordStyle.copy(color = paperInk))
                    val bx = mxStart + 2f
                    val by = py(sys.numberY + 20f)
                    drawRect(paperInk, Offset(bx, by), Size(ml.size.width + 6f, ml.size.height + 2f), style = Stroke(thinStroke))
                    drawText(ml, topLeft = Offset(bx + 3f, by + 1f))
                }

                drawStaffEvents(
                    measure = m.measure,
                    measureIndex = m.index,
                    eventXs = m.eventXs,
                    clef = page.clef,
                    bottomLinePdfY = sys.bottomLineY,
                    topPdfY = sys.topY,
                    chordPdfY = sys.chordY,
                    labelPdfY = sys.labelY,
                    dynamicPdfY = sys.dynamicY,
                    startXPt = m.startX,
                    isPrimaryVoice = true,
                )

                val lowerClef = page.lowerClef
                if (lowerClef != null && lowerTop != null && lowerBottom != null && m.lowerMeasure != null) {
                    drawStaffEvents(
                        measure = m.lowerMeasure!!,
                        measureIndex = m.index,
                        eventXs = m.lowerEventXs,
                        clef = lowerClef,
                        bottomLinePdfY = lowerBottom,
                        topPdfY = lowerTop,
                        chordPdfY = sys.chordY,
                        labelPdfY = sys.labelY,
                        dynamicPdfY = sys.dynamicY,
                        startXPt = m.startX,
                        isPrimaryVoice = false,
                    )
                }
            }
        }

        // Vrais QR codes vectoriels (uniquement quand la partition tient en <= 3 QR)
        if (qrMatrices.isNotEmpty()) {
            val qrSizePt = 74f
            val qrGapPt = 8f
            val totalQrPt = qrMatrices.size * qrSizePt + (qrMatrices.size - 1) * qrGapPt
            val firstQrX = page.widthPt - page.marginX - totalQrPt
            val qrY = 34f
            qrMatrices.forEachIndexed { idx, matrix ->
                val bx = px(firstQrX + idx * (qrSizePt + qrGapPt))
                val by = py(qrY + qrSizePt)
                val side = qrSizePt * sx
                drawRect(Color.White, Offset(bx, by), Size(side, side))
                drawRect(Color(0xFFDAD6CC), Offset(bx, by), Size(side, side), style = Stroke(thinStroke))
                val pad = side * 0.06f
                val cell = (side - 2f * pad) / matrix.size.toFloat()
                for (r in 0 until matrix.size) {
                    for (c in 0 until matrix.size) {
                        if (matrix.get(c, r)) {
                            drawRect(
                                paperInk,
                                Offset(bx + pad + c * cell, by + pad + r * cell),
                                Size(cell + 0.25f, cell + 0.25f),
                            )
                        }
                    }
                }
            }
        }
    }
}
