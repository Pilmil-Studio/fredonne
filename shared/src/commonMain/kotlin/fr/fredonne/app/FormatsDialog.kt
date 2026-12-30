package fr.fredonne.app

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import fr.fredonne.core.music.EnsemblePart
import fr.fredonne.core.music.Instrument
import fr.fredonne.core.music.Instruments
import fr.fredonne.core.music.Interval
import fr.fredonne.core.music.Note
import fr.fredonne.core.music.PdfOptions
import fr.fredonne.core.music.PdfPaperSize
import fr.fredonne.core.music.PdfStaffScale
import fr.fredonne.core.music.QrChunker
import fr.fredonne.core.music.QrCodeEncoder
import fr.fredonne.core.music.ScorePdfGenerator
import fr.fredonne.core.music.ZipWriter
import fr.fredonne.core.music.ensembleParts
import fr.fredonne.core.music.transposed
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun FormatsDialog(
    state: EditorState,
    initialTab: Int = 0,
    onUpdateState: (EditorState) -> Unit,
    onImportAudioFile: (ImportedFile) -> Unit = {},
    onNotify: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = LocalFredonnePalette.current
    var tab by remember { mutableIntStateOf(initialTab) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var showQrScanner by remember { mutableStateOf(false) }
    var showOmrCamera by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val exporter = rememberScoreExporter()

    val scoreImporter = rememberScoreImporter(
        onFileLoaded = { file ->
            if (isAudioFileName(file.fileName)) {
                onImportAudioFile(file)
                return@rememberScoreImporter
            }
            scope.launch {
                val res = withContext(Dispatchers.Default) {
                    runCatching { parseImportedScore(state, file) }
                }
                res.onSuccess { (updated, summary) ->
                    onUpdateState(updated)
                    onNotify(summary)
                }.onFailure { e ->
                    statusMessage = e.message ?: tr("Impossible de lire ce fichier.", "Unable to read this file.")
                }
            }
        },
        onError = { err -> statusMessage = err },
    )

    val ocrRecognizer = rememberStaffOcrRecognizer(
        onRecognized = { omr ->
            val melody = omr.decoded.melody
            val noteCount = melody.measures.sumOf { m -> m.events.count { it is Note } }
            val updated = state.importMelody(melody)
            val invalidNote = if (omr.decoded.invalidMeasures.isNotEmpty()) {
                trf(
                    " ({0} mesure(s) à vérifier)",
                    " ({0} measure(s) to check)",
                    omr.decoded.invalidMeasures.size,
                )
            } else ""
            onUpdateState(updated)
            onNotify(
                trf(
                    "Partition photographiée importée : {0} note(s){1}.",
                    "Photographed score imported: {0} note(s){1}.",
                    noteCount,
                    invalidNote,
                ),
            )
        },
        onError = { err -> statusMessage = err },
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Partager, exporter et importer", "Share, export and import")) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                val tabScroll = rememberScrollState()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalFadeEdge(tabScroll, palette.card)
                        .horizontalScroll(tabScroll),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    listOf(
                        tr("Exporter", "Export"),
                        tr("Ensemble", "Ensemble"),
                        tr("QR Code", "QR Code"),
                        tr("Importer", "Import"),
                    ).forEachIndexed { idx, label ->
                        FilterChip(
                            selected = tab == idx,
                            onClick = {
                                tab = idx
                                statusMessage = null
                            },
                            label = { Text(label, maxLines = 1) },
                            modifier = Modifier.heightIn(min = 48.dp),
                        )
                    }
                }

                statusMessage?.let { msg ->
                    Text(
                        text = msg,
                        fontSize = 13.sp,
                        color = palette.scaleHint,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(4.dp))
                            .background(palette.scaleHintContainer)
                            .padding(10.dp)
                            .semantics { liveRegion = LiveRegionMode.Polite },
                    )
                }

                when (tab) {
                    0 -> ExportFormatsSection(
                        state = state,
                        exporter = exporter,
                        busy = busy,
                        onBusy = { busy = it },
                        onStatus = { statusMessage = it },
                    )
                    1 -> EnsembleExportSection(
                        state = state,
                        exporter = exporter,
                        busy = busy,
                        onBusy = { busy = it },
                        onStatus = { statusMessage = it },
                    )
                    2 -> QrExportSection(
                        state = state,
                        onStatus = { statusMessage = it },
                    )
                    else -> ImportFormatsSection(
                        state = state,
                        busy = busy,
                        onPickFile = { scoreImporter.pickFile() },
                        onOpenQrScanner = { showQrScanner = true },
                        onPickPhoto = { ocrRecognizer.pickPageImage() },
                        onOpenOmrCamera = { showOmrCamera = true },
                        onPasteCode = { code ->
                            runCatching { state.importShareCode(code) }
                                .onSuccess { updated ->
                                    onUpdateState(updated)
                                    onNotify(tr("Code importé avec succès.", "Code imported successfully."))
                                }
                                .onFailure { e ->
                                    statusMessage = e.message ?: tr("Code invalide.", "Invalid code.")
                                }
                        },
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(tr("Fermer", "Close"))
            }
        },
    )

    if (showQrScanner) {
        QrScannerDialog(
            onPayloadAssembled = { payload ->
                showQrScanner = false
                runCatching { state.importShareCode(payload) }
                    .onSuccess { updated ->
                        onUpdateState(updated)
                        onNotify(tr("Partition importée depuis le QR code.", "Score imported from QR code."))
                    }
                    .onFailure { e ->
                        statusMessage = e.message ?: tr("QR code illisible.", "Unreadable QR code.")
                    }
            },
            onDismiss = { showQrScanner = false },
        )
    }

    if (showOmrCamera) {
        OmrCameraDialog(
            onRecognized = { omr ->
                showOmrCamera = false
                val melody = omr.decoded.melody
                val noteCount = melody.measures.sumOf { m -> m.events.count { it is Note } }
                onUpdateState(state.importMelody(melody))
                onNotify(
                    trf(
                        "Partition capturée : {0} note(s).",
                        "Captured score: {0} note(s).",
                        noteCount,
                    ),
                )
            },
            onDismiss = { showOmrCamera = false },
        )
    }
}

@Composable
private fun ExportFormatsSection(
    state: EditorState,
    exporter: ScoreExporter,
    busy: Boolean,
    onBusy: (Boolean) -> Unit,
    onStatus: (String) -> Unit,
) {
    val palette = LocalFredonnePalette.current
    val scope = rememberCoroutineScope()
    val baseName = remember(state.title) { sanitizeFileName(state.title) }
    val displayTitle = remember(state.title) { state.title.trim().ifBlank { tr("Partition Fredonne", "Fredonne Score") } }
    var paperSize by remember { mutableStateOf(PdfPaperSize.A4) }
    var staffScale by remember { mutableStateOf(PdfStaffScale.NORMAL) }
    var showPreview by remember { mutableStateOf(false) }
    val pdfOptions = PdfOptions(paperSize, staffScale)

    fun handleResult(res: ExportResult, fileName: String) {
        onStatus(
            when (res) {
                is ExportResult.Done -> trf(
                    "Enregistré : {0}",
                    "Saved: {0}",
                    res.location ?: fileName,
                )
                ExportResult.Opened -> trf("Partage ouvert : {0}", "Share sheet opened: {0}", fileName)
                ExportResult.Cancelled -> tr("Action annulée.", "Action cancelled.")
                ExportResult.Failed -> tr("Échec de l’export.", "Export failed.")
            },
        )
    }

    fun runExport(fileName: String, mime: String, save: Boolean, generate: () -> ByteArray) {
        scope.launch {
            onBusy(true)
            val bytes = withContext(Dispatchers.Default) { runCatching(generate) }
            onBusy(false)
            bytes.onSuccess { data ->
                if (save) exporter.saveBytes(fileName, mime, data) { handleResult(it, fileName) }
                else exporter.shareBytes(fileName, mime, data) { handleResult(it, fileName) }
            }.onFailure { e ->
                onStatus(e.message ?: tr("Impossible de générer ce fichier.", "Unable to generate this file."))
            }
        }
    }

    fun runPrint(opts: PdfOptions) {
        scope.launch {
            onBusy(true)
            val bytes = withContext(Dispatchers.Default) { runCatching { state.exportPdf(displayTitle, opts) } }
            onBusy(false)
            bytes.onSuccess { data ->
                exporter.printPdf(displayTitle, data) { res ->
                    onStatus(
                        when (res) {
                            ExportResult.Failed -> tr("Impression indisponible.", "Printing unavailable.")
                            ExportResult.Cancelled -> tr("Impression annulée.", "Printing cancelled.")
                            else -> tr("Impression ouverte.", "Print sheet opened.")
                        },
                    )
                }
            }.onFailure { e ->
                onStatus(e.message ?: tr("Impossible de générer ce PDF.", "Unable to generate this PDF."))
            }
        }
    }

    Text(
        tr("FORMAT PDF", "PDF FORMAT"),
        fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
        fontSize = 11.sp,
        letterSpacing = androidx.compose.ui.unit.TextUnit(0.08f, androidx.compose.ui.unit.TextUnitType.Em),
        color = palette.muted,
    )
    val optScroll = rememberScrollState()
    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.fillMaxWidth().horizontalScroll(optScroll),
    ) {
        PdfPaperSize.entries.forEach { size ->
            FilterChip(
                selected = paperSize == size,
                onClick = { paperSize = size },
                label = { Text(if (size == PdfPaperSize.A4) "A4" else "Letter") },
                shape = RoundedCornerShape(4.dp),
                modifier = Modifier.heightIn(min = 48.dp),
            )
        }
        PdfStaffScale.entries.forEach { scale ->
            val lbl = when (scale) {
                PdfStaffScale.COMPACT -> tr("Petit", "Small")
                PdfStaffScale.NORMAL -> tr("Normal", "Normal")
                PdfStaffScale.LARGE -> tr("Grand", "Large")
            }
            FilterChip(
                selected = staffScale == scale,
                onClick = { staffScale = scale },
                label = { Text(lbl) },
                shape = RoundedCornerShape(4.dp),
                modifier = Modifier.heightIn(min = 48.dp),
            )
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        OutlinedButton(
            onClick = { showPreview = true },
            enabled = !busy,
            shape = RoundedCornerShape(4.dp),
            border = BorderStroke(1.dp, palette.borderStrong),
            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
        ) { Text(tr("Aperçu", "Preview"), color = palette.ink, fontSize = 13.sp) }
        Button(
            onClick = { runPrint(pdfOptions) },
            enabled = !busy,
            shape = RoundedCornerShape(4.dp),
            colors = ButtonDefaults.buttonColors(containerColor = palette.sage, contentColor = palette.onSage),
            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
        ) { Text(tr("Imprimer", "Print"), fontSize = 13.sp) }
    }

    if (showPreview) {
        PdfPrintPreviewDialog(
            state = state,
            initialOptions = pdfOptions,
            onOptionsChange = { next ->
                paperSize = next.paperSize
                staffScale = next.staffScale
            },
            onPrint = { opts ->
                showPreview = false
                runPrint(opts)
            },
            onSave = { opts ->
                showPreview = false
                runExport("$baseName.pdf", "application/pdf", true) { state.exportPdf(displayTitle, opts) }
            },
            onShare = { opts ->
                showPreview = false
                runExport("$baseName.pdf", "application/pdf", false) { state.exportPdf(displayTitle, opts) }
            },
            onDismiss = { showPreview = false },
        )
    }

    HorizontalDivider(color = palette.divider)

    FormatRow(
        title = "PDF",
        subtitle = tr("Partition imprimable avec QR", "Printable score with QR"),
        enabled = !busy,
        onSave = { runExport("$baseName.pdf", "application/pdf", true) { state.exportPdf(displayTitle, pdfOptions) } },
        onShare = { runExport("$baseName.pdf", "application/pdf", false) { state.exportPdf(displayTitle, pdfOptions) } },
    )
    FormatRow(
        title = "MusicXML",
        subtitle = ".musicxml (MuseScore, Dorico, Sibelius)",
        enabled = !busy,
        onSave = { runExport("$baseName.musicxml", "application/vnd.recordare.musicxml+xml", true) { state.exportMusicXml(displayTitle).encodeToByteArray() } },
        onShare = { runExport("$baseName.musicxml", "application/vnd.recordare.musicxml+xml", false) { state.exportMusicXml(displayTitle).encodeToByteArray() } },
    )
    FormatRow(
        title = "MusicXML compressé",
        subtitle = ".mxl (archive standard)",
        enabled = !busy,
        onSave = { runExport("$baseName.mxl", "application/vnd.recordare.musicxml", true) { state.exportMxl(displayTitle) } },
        onShare = { runExport("$baseName.mxl", "application/vnd.recordare.musicxml", false) { state.exportMxl(displayTitle) } },
    )
    FormatRow(
        title = "MIDI",
        subtitle = tr(".mid · sons réels, nuances et liaisons", ".mid · concert pitch, dynamics & ties"),
        enabled = !busy,
        onSave = { runExport("$baseName.mid", "audio/midi", true) { state.exportMidi() } },
        onShare = { runExport("$baseName.mid", "audio/midi", false) { state.exportMidi() } },
    )
    FormatRow(
        title = "ABC",
        subtitle = tr(".abc · texte léger partageable", ".abc · lightweight shareable text"),
        enabled = !busy,
        onSave = { runExport("$baseName.abc", "text/plain", true) { state.exportAbc(displayTitle).encodeToByteArray() } },
        onShare = { runExport("$baseName.abc", "text/plain", false) { state.exportAbc(displayTitle).encodeToByteArray() } },
    )
    FormatRow(
        title = tr("Audio WAV", "WAV audio"),
        subtitle = if (state.lowerVoice != null) {
            tr(".wav · 44,1 kHz (voix 1 + voix 2)", ".wav · 44.1 kHz (voices 1 + 2)")
        } else {
            tr(".wav · 44,1 kHz mono", ".wav · 44.1 kHz mono")
        },
        enabled = !busy,
        onSave = { runExport("$baseName.wav", "audio/wav", true) { renderMelodyWav(state) } },
        onShare = { runExport("$baseName.wav", "audio/wav", false) { renderMelodyWav(state) } },
    )
}

@Composable
private fun FormatRow(
    title: String,
    subtitle: String,
    enabled: Boolean,
    onSave: () -> Unit,
    onShare: () -> Unit,
) {
    val palette = LocalFredonnePalette.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(4.dp))
            .background(palette.surfaceVariant.copy(alpha = 0.6f))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = palette.ink)
        Text(subtitle, fontSize = 12.sp, color = palette.muted)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(
                onClick = onSave,
                enabled = enabled,
                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                border = BorderStroke(1.dp, palette.borderStrong),
                contentPadding = PaddingValues(horizontal = 8.dp),
            ) {
                Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.size(4.dp))
                Text(tr("Enregistrer", "Save"), fontSize = 12.sp)
            }
            Button(
                onClick = onShare,
                enabled = enabled,
                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                colors = ButtonDefaults.buttonColors(containerColor = palette.sage, contentColor = palette.onSage),
                contentPadding = PaddingValues(horizontal = 8.dp),
            ) {
                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.size(4.dp))
                Text(tr("Partager", "Share"), fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun EnsembleExportSection(
    state: EditorState,
    exporter: ScoreExporter,
    busy: Boolean,
    onBusy: (Boolean) -> Unit,
    onStatus: (String) -> Unit,
) {
    val palette = LocalFredonnePalette.current
    val scope = rememberCoroutineScope()
    val defaultIds = listOf("flute", "clarinet_bb", "sax_alto", "trumpet_bb", "horn_f")
    val selectedIds = remember { mutableStateListOf<String>().apply { addAll(defaultIds) } }
    val octaveOverrides = remember { mutableStateMapOf<String, Int>() }
    var showAllInstruments by remember { mutableStateOf(false) }

    val baseName = remember(state.title) { sanitizeFileName(state.title) }
    val displayTitle = remember(state.title) { state.title.trim().ifBlank { tr("Partition Fredonne", "Fredonne Score") } }

    val chosenInstruments = Instruments.ALL.filter { it.id in selectedIds }
    val computedParts = remember(state.melody, chosenInstruments, octaveOverrides.toMap()) {
        ensembleParts(state.melody, chosenInstruments).map { part ->
            val override = part.instrument?.id?.let { octaveOverrides[it] }
            if (override != null && override != part.octaveShift) {
                val shifted = if (override == 0) state.melody else state.melody.transposed(Interval(override * 7, override * 12))
                part.copy(octaveShift = override, melody = shifted)
            } else part
        }
    }

    fun countOutOfRange(part: EnsemblePart): Int {
        val inst = part.instrument ?: return 0
        return part.melody.measures.sumOf { m ->
            m.events.count { e -> e is Note && (e.pitch.midi < inst.soundingLow.midi || e.pitch.midi > inst.soundingHigh.midi) }
        }
    }

    // Presets d'ensemble rapides
    Text(tr("Ensembles rapides", "Quick ensembles"), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = palette.ink)
    val presetScroll = rememberScrollState()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalFadeEdge(presetScroll, palette.card)
            .horizontalScroll(presetScroll),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        listOf(
            tr("Harmonie", "Wind band") to listOf("flute", "clarinet_bb", "sax_alto", "sax_tenor", "trumpet_bb", "horn_f", "trombone"),
            tr("Quatuor vents", "Wind quartet") to listOf("flute", "oboe", "clarinet_bb", "horn_f"),
            tr("Chœur SATB", "SATB choir") to listOf("voice_soprano", "voice_alto", "voice_tenor", "voice_bass"),
            tr("Cordes", "Strings") to listOf("violin", "guitar", "contrabass"),
        ).forEach { (label, ids) ->
            FilterChip(
                selected = ids.all { it in selectedIds } && selectedIds.size == ids.size,
                onClick = {
                    selectedIds.clear()
                    selectedIds.addAll(ids)
                },
                label = { Text(label) },
                modifier = Modifier.heightIn(min = 48.dp),
            )
        }
    }

    Text(
        tr("Aperçu des tessitures et octaves avant export", "Range and octave preview before export"),
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
        color = palette.ink,
    )

    val listToDisplay = if (showAllInstruments) Instruments.ALL else Instruments.ALL.filter { it.id in defaultIds || it.id in selectedIds }
    listToDisplay.forEach { inst ->
        val checked = inst.id in selectedIds
        val part = computedParts.firstOrNull { it.instrument?.id == inst.id }
        val oor = part?.let(::countOutOfRange) ?: 0
        val shift = part?.octaveShift ?: 0
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(4.dp))
                .background(if (checked) palette.sageContainer.copy(alpha = 0.55f) else palette.surfaceVariant.copy(alpha = 0.4f)),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .toggleable(
                        value = checked,
                        role = Role.Checkbox,
                        onValueChange = { next ->
                            if (next) {
                                if (inst.id !in selectedIds) selectedIds.add(inst.id)
                            } else {
                                selectedIds.remove(inst.id)
                            }
                        },
                    )
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Checkbox(checked = checked, onCheckedChange = null)
                Column(modifier = Modifier.weight(1f)) {
                    Text(instrumentDisplayLabel(inst), fontSize = 13.sp, fontWeight = FontWeight.Medium, color = palette.ink)
                    if (checked) {
                        val octStr = when {
                            shift > 0 -> "+$shift oct"
                            shift < 0 -> "$shift oct"
                            else -> tr("octave origine", "original octave")
                        }
                        val rangeStr = if (oor == 0) {
                            tr("tessiture OK", "range OK")
                        } else {
                            trf("{0} hors tessiture", "{0} out of range", oor)
                        }
                        Text("$octStr · $rangeStr", fontSize = 11.sp, color = if (oor == 0) palette.sage else palette.warnAmber)
                    }
                }
                if (checked) {
                    val instName = instrumentDisplayLabel(inst)
                    TextButton(
                        onClick = { octaveOverrides[inst.id] = (shift - 1).coerceAtLeast(-3) },
                        modifier = Modifier.heightIn(min = 48.dp).widthIn(min = 48.dp).semantics {
                            contentDescription = trf("Descendre {0} d’une octave", "Shift {0} down one octave", instName)
                        },
                    ) { Text("−", fontSize = 16.sp) }
                    TextButton(
                        onClick = { octaveOverrides[inst.id] = (shift + 1).coerceAtMost(3) },
                        modifier = Modifier.heightIn(min = 48.dp).widthIn(min = 48.dp).semantics {
                            contentDescription = trf("Monter {0} d’une octave", "Shift {0} up one octave", instName)
                        },
                    ) { Text("+", fontSize = 16.sp) }
                }
            }
        }
    }

    TextButton(
        onClick = { showAllInstruments = !showAllInstruments },
        modifier = Modifier.heightIn(min = 48.dp),
    ) {
        Text(
            if (showAllInstruments) tr("Masquer les autres instruments", "Hide other instruments")
            else trf("Afficher les {0} instruments", "Show all {0} instruments", Instruments.ALL.size),
        )
    }

    HorizontalDivider(color = palette.divider)

    // 1. PDF unique multi-parties
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        OutlinedButton(
            enabled = !busy,
            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
            border = BorderStroke(1.dp, palette.borderStrong),
            onClick = {
                scope.launch {
                    onBusy(true)
                    val pdf = withContext(Dispatchers.Default) {
                        ScorePdfGenerator.generateEnsembleBook(
                            title = displayTitle,
                            parts = computedParts.map { it to it.melody },
                            tempoBpm = state.tempoBpm,
                            lowerVoice = state.lowerVoice,
                            languageCode = Strings.language.code,
                        )
                    }
                    onBusy(false)
                    exporter.saveBytes("${baseName}_ensemble.pdf", "application/pdf", pdf) { res ->
                        onStatus(if (res is ExportResult.Done) tr("Livre PDF d’ensemble enregistré.", "Ensemble PDF book saved.") else tr("Export terminé.", "Export finished."))
                    }
                }
            },
        ) { Text(tr("PDF unique", "Single PDF"), fontSize = 12.sp) }

        Button(
            enabled = !busy,
            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
            colors = ButtonDefaults.buttonColors(containerColor = palette.sage, contentColor = palette.onSage),
            onClick = {
                scope.launch {
                    onBusy(true)
                    val pdf = withContext(Dispatchers.Default) {
                        ScorePdfGenerator.generateEnsembleBook(
                            title = displayTitle,
                            parts = computedParts.map { it to it.melody },
                            tempoBpm = state.tempoBpm,
                            lowerVoice = state.lowerVoice,
                            languageCode = Strings.language.code,
                        )
                    }
                    onBusy(false)
                    exporter.shareBytes("${baseName}_ensemble.pdf", "application/pdf", pdf) {
                        onStatus(tr("Livre PDF d’ensemble prêt à partager.", "Ensemble PDF book ready to share."))
                    }
                }
            },
        ) { Text(tr("Partager le livre PDF", "Share PDF book"), fontSize = 12.sp) }
    }

    // 2. Archive ZIP (PDF + MusicXML)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        OutlinedButton(
            enabled = !busy,
            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
            border = BorderStroke(1.dp, palette.borderStrong),
            onClick = {
                scope.launch {
                    onBusy(true)
                    val zipBytes = withContext(Dispatchers.Default) {
                        buildEnsembleZip(baseName, displayTitle, computedParts, state)
                    }
                    onBusy(false)
                    exporter.saveBytes("${baseName}_ensemble.zip", "application/zip", zipBytes) { res ->
                        onStatus(if (res is ExportResult.Done) tr("Archive ZIP enregistrée.", "ZIP archive saved.") else tr("Action annulée.", "Action cancelled."))
                    }
                }
            },
        ) { Text(tr("Enregistrer .zip", "Save .zip"), fontSize = 12.sp) }

        OutlinedButton(
            enabled = !busy,
            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
            border = BorderStroke(1.dp, palette.sage),
            onClick = {
                scope.launch {
                    onBusy(true)
                    val files = withContext(Dispatchers.Default) {
                        computedParts.map { part ->
                            val id = part.instrument?.id ?: "sons_reels"
                            val pdf = ScorePdfGenerator.generate(
                                melody = part.melody,
                                instrument = part.instrument,
                                tempoBpm = state.tempoBpm,
                                title = displayTitle,
                                lowerVoice = state.lowerVoice,
                                languageCode = Strings.language.code,
                            )
                            ExportFile("${baseName}_$id.pdf", "application/pdf", pdf)
                        }
                    }
                    onBusy(false)
                    exporter.shareMultipleBytes(files, displayTitle) { res ->
                        onStatus(
                            if (res is ExportResult.Failed) tr("Échec du partage multiple.", "Multi-file share failed.")
                            else trf("{0} partie(s) prête(s) à partager.", "{0} part(s) ready to share.", files.size),
                        )
                    }
                }
            },
        ) { Text(tr("Partager séparés", "Share separate PDFs"), fontSize = 12.sp) }
    }
}

private fun buildEnsembleZip(
    baseName: String,
    title: String,
    parts: List<EnsemblePart>,
    state: EditorState,
): ByteArray {
    val entries = mutableListOf<ZipWriter.Entry>()
    for (part in parts) {
        val id = part.instrument?.id ?: "sons_reels"
        val pdf = ScorePdfGenerator.generate(
            melody = part.melody,
            instrument = part.instrument,
            tempoBpm = state.tempoBpm,
            title = title,
            lowerVoice = state.lowerVoice,
            languageCode = Strings.language.code,
        )
        entries += ZipWriter.Entry("${baseName}_$id.pdf", pdf)
        val xml = fr.fredonne.core.music.MusicXmlCodec.export(
            melody = part.melody,
            instrument = part.instrument,
            title = title,
            lowerVoice = state.lowerVoice,
        )
        entries += ZipWriter.Entry("${baseName}_$id.musicxml", xml.encodeToByteArray())
    }
    return ZipWriter.build(entries)
}

@Composable
private fun QrExportSection(
    state: EditorState,
    onStatus: (String) -> Unit,
) {
    val palette = LocalFredonnePalette.current
    val clipboard = LocalClipboardManager.current
    val payload = remember(state.melody, state.instrument, state.tempoBpm, state.title) {
        state.exportAbc(state.title.trim().ifBlank { "Partition Fredonne" })
    }
    val chunks = remember(payload) { QrChunker.split(payload) }
    var chunkIndex by remember { mutableIntStateOf(0) }
    var fullscreenQr by remember { mutableStateOf(false) }
    val safeIndex = chunkIndex.coerceIn(0, (chunks.size - 1).coerceAtLeast(0))
    val matrix = remember(chunks, safeIndex) {
        chunks.getOrNull(safeIndex)?.let { QrCodeEncoder.encodeOrNull(it) }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (matrix != null) {
            QrCodeCanvas(
                matrix = matrix,
                modifier = Modifier
                    .size(210.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color.White)
                    .border(1.dp, palette.borderStrong, RoundedCornerShape(4.dp))
                    .padding(10.dp)
                    .clickable(role = Role.Button) { fullscreenQr = true }
                    .semantics {
                        contentDescription = trf(
                            "QR code {0} sur {1}. Appuyez pour agrandir en plein écran.",
                            "QR code {0} of {1}. Tap to enlarge full screen.",
                            safeIndex + 1,
                            chunks.size,
                        )
                    },
            )
            if (chunks.size > 1) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(
                        enabled = safeIndex > 0,
                        onClick = { chunkIndex = safeIndex - 1 },
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) { Text("‹") }
                    Text("${safeIndex + 1} / ${chunks.size}", fontWeight = FontWeight.SemiBold, color = palette.ink)
                    OutlinedButton(
                        enabled = safeIndex + 1 < chunks.size,
                        onClick = { chunkIndex = safeIndex + 1 },
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) { Text("›") }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = { fullscreenQr = true },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    border = BorderStroke(1.dp, palette.borderStrong),
                ) {
                    Icon(Icons.Default.Fullscreen, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(4.dp))
                    Text(tr("Plein écran", "Full screen"), fontSize = 12.sp)
                }
                OutlinedButton(
                    onClick = {
                        clipboard.setText(AnnotatedString(payload))
                        onStatus(tr("Code ABC copié dans le presse-papiers.", "ABC code copied to clipboard."))
                    },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    border = BorderStroke(1.dp, palette.borderStrong),
                ) {
                    Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.size(4.dp))
                    Text(tr("Copier ABC", "Copy ABC"), fontSize = 12.sp)
                }
            }
        } else {
            Text(tr("Partition trop longue pour le QR code : utilisez l’export .mxl ou .zip.", "Score too long for QR code: use .mxl or .zip export."), color = palette.muted)
        }
    }

    if (fullscreenQr && matrix != null) {
        Dialog(
            onDismissRequest = { fullscreenQr = false },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Surface(modifier = Modifier.fillMaxSize(), color = Color.White) {
                Column(
                    modifier = Modifier.fillMaxSize().padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(
                        text = state.title.ifBlank { tr("Sans titre", "Untitled") },
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF1E1D1A),
                    )
                    Spacer(Modifier.height(16.dp))
                    QrCodeCanvas(
                        matrix = matrix,
                        modifier = Modifier
                            .fillMaxWidth(0.88f)
                            .aspectRatio(1f)
                            .semantics {
                                contentDescription = tr("QR code plein écran de la partition", "Full-screen QR code of the score")
                            },
                    )
                    Spacer(Modifier.height(20.dp))
                    Button(
                        onClick = { fullscreenQr = false },
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Icon(Icons.Default.Close, contentDescription = null)
                        Spacer(Modifier.size(6.dp))
                        Text(tr("Fermer", "Close"))
                    }
                }
            }
        }
    }
}

@Composable
private fun QrCodeCanvas(matrix: QrCodeEncoder.QrMatrix, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val quiet = 2
        val total = matrix.size + quiet * 2
        val cell = size.minDimension / total
        for (y in 0 until matrix.size) {
            for (x in 0 until matrix.size) {
                if (matrix[x, y]) {
                    drawRect(
                        color = Color(0xFF1E1D1A),
                        topLeft = Offset((x + quiet) * cell, (y + quiet) * cell),
                        size = Size(cell + 0.5f, cell + 0.5f),
                    )
                }
            }
        }
    }
}

@Composable
private fun ImportFormatsSection(
    state: EditorState,
    busy: Boolean,
    onPickFile: () -> Unit,
    onOpenQrScanner: () -> Unit,
    onPickPhoto: () -> Unit,
    onOpenOmrCamera: () -> Unit,
    onPasteCode: (String) -> Unit,
) {
    val palette = LocalFredonnePalette.current
    var pastedCode by remember { mutableStateOf("") }

    Button(
        onClick = onPickFile,
        enabled = !busy,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        colors = ButtonDefaults.buttonColors(containerColor = palette.sage, contentColor = palette.onSage),
    ) {
        Icon(Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.size(6.dp))
        Text(tr("Importer un fichier (.musicxml, .mxl, .mid, .abc, .wav, .m4a)", "Import file (.musicxml, .mxl, .mid, .abc, .wav, .m4a)"))
    }

    OutlinedButton(
        onClick = onOpenQrScanner,
        enabled = !busy,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        border = BorderStroke(1.dp, palette.borderStrong),
    ) {
        Icon(Icons.Default.QrCodeScanner, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.size(6.dp))
        Text(tr("Scanner un QR code", "Scan a QR code"))
    }

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        OutlinedButton(
            onClick = onOpenOmrCamera,
            enabled = !busy,
            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
            border = BorderStroke(1.dp, palette.borderStrong),
        ) {
            Icon(Icons.Default.PhotoCamera, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.size(4.dp))
            Text(tr("Photo partition", "Snap score"), fontSize = 12.sp)
        }
        OutlinedButton(
            onClick = onPickPhoto,
            enabled = !busy,
            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
            border = BorderStroke(1.dp, palette.borderStrong),
        ) {
            Text(tr("Depuis galerie", "From photo"), fontSize = 12.sp)
        }
    }

    HorizontalDivider(color = palette.divider)

    OutlinedTextField(
        value = pastedCode,
        onValueChange = { pastedCode = it },
        label = { Text(tr("Coller un code ABC ou FR1", "Paste ABC or FR1 code")) },
        modifier = Modifier.fillMaxWidth(),
        minLines = 2,
        maxLines = 4,
    )
    OutlinedButton(
        onClick = { onPasteCode(pastedCode) },
        enabled = pastedCode.isNotBlank() && !busy,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        border = BorderStroke(1.dp, palette.sage),
    ) {
        Text(tr("Importer le texte collé", "Import pasted text"))
    }
}

internal fun parseImportedScore(state: EditorState, file: ImportedFile): Pair<EditorState, String> {
    val name = file.fileName.lowercase()
    return when {
        name.endsWith(".mid") || name.endsWith(".midi") -> {
            val updated = state.importMidi(file.bytes)
            updated to trf("MIDI importé : {0} mesure(s).", "MIDI imported: {0} measure(s).", updated.melody.measures.size)
        }
        name.endsWith(".mxl") || fr.fredonne.core.music.MxlArchive.isZip(file.bytes) -> {
            val xml = fr.fredonne.core.music.MxlArchive.extractScoreXml(file.bytes)
            val updated = state.importMusicXml(xml)
            updated to trf("MusicXML (.mxl) importé : {0} mesure(s).", "MusicXML (.mxl) imported: {0} measure(s).", updated.melody.measures.size)
        }
        name.endsWith(".abc") -> {
            val updated = state.importShareCode(file.bytes.decodeToString())
            updated to trf("ABC importé : {0} mesure(s).", "ABC imported: {0} measure(s).", updated.melody.measures.size)
        }
        else -> {
            val updated = state.importMusicXml(file.bytes.decodeToString())
            updated to trf("MusicXML importé : {0} mesure(s).", "MusicXML imported: {0} measure(s).", updated.melody.measures.size)
        }
    }
}

internal fun instrumentDisplayLabel(instrument: Instrument): String = when (instrument.id) {
    "flute" -> tr("Flûte (Ut)", "Flute (C)")
    "oboe" -> tr("Hautbois (Ut)", "Oboe (C)")
    "clarinet_bb" -> tr("Clarinette (Si♭)", "Clarinet (B♭)")
    "sax_soprano" -> tr("Sax. soprano (Si♭)", "Soprano sax (B♭)")
    "sax_alto" -> tr("Sax. alto (Mi♭)", "Alto sax (E♭)")
    "sax_tenor" -> tr("Sax. ténor (Si♭)", "Tenor sax (B♭)")
    "sax_baritone" -> tr("Sax. baryton (Mi♭)", "Baritone sax (E♭)")
    "trumpet_bb" -> tr("Trompette (Si♭)", "Trumpet (B♭)")
    "horn_f" -> tr("Cor (Fa)", "French horn (F)")
    "trombone" -> tr("Trombone (Ut)", "Trombone (C)")
    "violin" -> tr("Violon", "Violin")
    "harp_celtic" -> tr("Harpe celtique", "Celtic harp")
    "harp_pedal" -> tr("Harpe à pédales", "Pedal harp")
    "guitar" -> tr("Guitare", "Guitar")
    "bass_electric" -> tr("Basse électrique", "Electric bass")
    "contrabass" -> tr("Contrebasse", "Contrabass")
    "voice_soprano" -> tr("Soprano", "Soprano")
    "voice_alto" -> tr("Alto", "Alto")
    "voice_tenor" -> tr("Ténor", "Tenor")
    "voice_bass" -> tr("Basse", "Bass")
    else -> instrument.id
}
