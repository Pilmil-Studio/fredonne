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

/**
 * Exporteur hors-ligne de partitions (MusicXML, MIDI, PDF) sans aucune permission de stockage.
 */
interface ScoreExporter {
    fun exportBytes(fileName: String, mimeType: String, bytes: ByteArray): String
    fun shareBytes(fileName: String, mimeType: String, bytes: ByteArray, onResult: (ExportResult) -> Unit)
    fun saveBytes(fileName: String, mimeType: String, bytes: ByteArray, onResult: (ExportResult) -> Unit)
}

@Composable
expect fun rememberScoreExporter(): ScoreExporter
