package fr.fredonne.app

import androidx.compose.runtime.Composable

sealed interface ExportResult {
    /** [location] : destination lisible, ou null si la plateforme ne la communique pas. */
    data class Done(val location: String? = null) : ExportResult

    /** Partage présenté, sans que la plateforme en signale l'issue. */
    data object Opened : ExportResult
    data object Cancelled : ExportResult
    data object Failed : ExportResult
}

data class ExportFile(
    val fileName: String,
    val mimeType: String,
    val bytes: ByteArray,
)

/**
 * Exporteur hors-ligne de partitions (MusicXML, MXL, MIDI, ABC, PDF, WAV, ZIP) sans permission de stockage.
 */
interface ScoreExporter {
    fun shareBytes(fileName: String, mimeType: String, bytes: ByteArray, onResult: (ExportResult) -> Unit)
    fun shareMultipleBytes(files: List<ExportFile>, subject: String, onResult: (ExportResult) -> Unit)
    fun saveBytes(fileName: String, mimeType: String, bytes: ByteArray, onResult: (ExportResult) -> Unit)
    fun printPdf(jobName: String, pdfBytes: ByteArray, onResult: (ExportResult) -> Unit)
}

@Composable
expect fun rememberScoreExporter(): ScoreExporter
