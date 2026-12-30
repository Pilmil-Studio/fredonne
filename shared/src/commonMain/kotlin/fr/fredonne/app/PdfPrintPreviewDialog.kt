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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import fr.fredonne.core.music.Note
import fr.fredonne.core.music.PdfOptions
import fr.fredonne.core.music.PdfPaperSize
import fr.fredonne.core.music.PdfPreviewPage
import fr.fredonne.core.music.PdfStaffScale
import fr.fredonne.core.music.applyCapoToChordSymbol
import fr.fredonne.core.music.computePdfPreview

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
                            tempoBpm = state.tempoBpm,
                            capoFret = state.capoFret,
                            paperInk = paperInk,
                            accentColor = Color(0xFF285D4D),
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
    tempoBpm: Int,
    capoFret: Int,
    paperInk: Color,
    accentColor: Color,
    modifier: Modifier = Modifier,
) {
    val textMeasurer = rememberTextMeasurer()

    Canvas(modifier = modifier) {
        val sx = size.width / page.widthPt
        val sy = size.height / page.heightPt
        fun px(x: Float) = x * sx
        fun py(pdfY: Float) = (page.heightPt - pdfY) * sy

        // Tailles liées à l’échelle de la feuille PDF pour éviter tout chevauchement à fontScale=2.0
        val titleStyle = TextStyle(color = paperInk, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = (18f * sx).toSp())
        val metaStyle = TextStyle(color = Color(0xFF5D5950), fontFamily = FontFamily.Monospace, fontSize = (10f * sx).toSp())
        val chordStyle = TextStyle(color = accentColor, fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = (11f * sx).toSp())
        val numStyle = TextStyle(color = Color(0xFF6B665B), fontFamily = FontFamily.Monospace, fontSize = (9.5f * sx).toSp())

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

        // Systèmes & portées
        val lineStep = page.lineSpacingPt
        page.systems.forEach { sys ->
            val endX = px(page.widthPt - page.marginX)
            val startX = px(page.marginX)
            for (line in 0..4) {
                val y = py(sys.topY - line * lineStep)
                drawLine(paperInk.copy(alpha = 0.72f), Offset(startX, y), Offset(endX, y), strokeWidth = 0.8f)
            }
            val lowerTop = sys.lowerTopY
            if (lowerTop != null) {
                for (line in 0..4) {
                    val y = py(lowerTop - line * lineStep)
                    drawLine(paperInk.copy(alpha = 0.72f), Offset(startX, y), Offset(endX, y), strokeWidth = 0.8f)
                }
                drawLine(accentColor, Offset(startX, py(sys.topY)), Offset(startX, py(lowerTop - 4f * lineStep)), strokeWidth = 2f)
            } else {
                drawLine(accentColor, Offset(startX, py(sys.topY)), Offset(startX, py(sys.bottomLineY)), strokeWidth = 1.6f)
            }

            sys.measures.forEach { m ->
                drawText(
                    textMeasurer = textMeasurer,
                    text = "${m.index + 1}",
                    style = numStyle,
                    topLeft = Offset(px(m.startX + 2f), py(sys.numberY + 4f)),
                    maxLines = 1,
                )
                val barBottom = if (sys.lowerBottomLineY != null) py(sys.lowerBottomLineY!!) else py(sys.bottomLineY)
                drawLine(paperInk, Offset(px(m.endX), py(sys.topY)), Offset(px(m.endX), barBottom), strokeWidth = 0.8f)

                // Notes voix 1 et symboles d'accords
                val bottomD = page.clef.bottomLinePitch.diatonic
                m.measure.events.forEachIndexed { eIdx, ev ->
                    val cx = m.eventXs.getOrNull(eIdx) ?: return@forEachIndexed
                    if (ev is Note) {
                        val ny = py(sys.bottomLineY + (ev.pitch.diatonic - bottomD) * lineStep / 2f)
                        drawCircle(paperInk, radius = (lineStep * 0.42f * sx).coerceAtLeast(1.8f), center = Offset(px(cx), ny))
                        ev.chordSymbol?.takeIf { it.isNotBlank() }?.let { raw ->
                            val chord = applyCapoToChordSymbol(raw, capoFret)
                            drawText(
                                textMeasurer = textMeasurer,
                                text = chord,
                                style = chordStyle,
                                topLeft = Offset(px((cx - 8f).coerceAtLeast(m.startX + 2f)), py(sys.chordY + 7f)),
                                maxLines = 1,
                            )
                        }
                    }
                }
                // Notes voix 2
                val lowerClef = page.lowerClef
                val lowerBottomY = sys.lowerBottomLineY
                if (lowerClef != null && lowerBottomY != null && m.lowerMeasure != null) {
                    val lbD = lowerClef.bottomLinePitch.diatonic
                    m.lowerMeasure!!.events.forEachIndexed { eIdx, ev ->
                        val cx = m.lowerEventXs.getOrNull(eIdx) ?: return@forEachIndexed
                        if (ev is Note) {
                            val ny = py(lowerBottomY + (ev.pitch.diatonic - lbD) * lineStep / 2f)
                            drawCircle(paperInk, radius = (lineStep * 0.42f * sx).coerceAtLeast(1.8f), center = Offset(px(cx), ny))
                        }
                    }
                }
            }
        }

        // Zone QR en pied de dernière page
        if (page.showFooterQrZone) {
            val qrSize = 74f
            val qx = px(page.widthPt - page.marginX - qrSize)
            val qy = py(34f + qrSize)
            drawRect(
                color = Color(0xFFDAD6CC),
                topLeft = Offset(qx, qy),
                size = Size(qrSize * sx, qrSize * sy),
                style = Stroke(width = 1f),
            )
            val qrLabel = textMeasurer.measure("QR", style = numStyle)
            drawText(
                textLayoutResult = qrLabel,
                topLeft = Offset(
                    qx + (qrSize * sx - qrLabel.size.width) / 2f,
                    qy + (qrSize * sy - qrLabel.size.height) / 2f,
                ),
            )
        }
    }
}
