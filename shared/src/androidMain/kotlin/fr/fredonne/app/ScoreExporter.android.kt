package fr.fredonne.app

import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import java.io.File

class AndroidScoreExporter(
    private val context: Context,
    private val onLaunchCreateDocument: (fileName: String, bytes: ByteArray, onResult: (ExportResult) -> Unit) -> Unit,
) : ScoreExporter {

    override fun shareBytes(fileName: String, mimeType: String, bytes: ByteArray, onResult: (ExportResult) -> Unit) {
        val opened = runCatching { openChooser(writeExportFile(fileName, bytes), mimeType, bytes) }.isSuccess
        onResult(if (opened) ExportResult.Opened else ExportResult.Failed)
    }

    private fun writeExportFile(fileName: String, bytes: ByteArray): File {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        return File(dir, fileName).apply { writeBytes(bytes) }
    }

    private fun openChooser(file: File, mimeType: String, bytes: ByteArray) {
        val fileName = file.name
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file,
        )
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_TITLE, fileName)
            putExtra(Intent.EXTRA_STREAM, uri)
            if (mimeType.contains("xml") || mimeType.startsWith("text/")) {
                putExtra(Intent.EXTRA_TEXT, bytes.decodeToString())
            }
            clipData = ClipData.newRawUri(fileName, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val chooser = Intent.createChooser(sendIntent, fileName).apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }

    override fun saveBytes(fileName: String, mimeType: String, bytes: ByteArray, onResult: (ExportResult) -> Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val saved = runCatching {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                    put(MediaStore.Downloads.MIME_TYPE, mimeType)
                    put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    ?: return@runCatching null
                try {
                    resolver.openOutputStream(uri)?.use { it.write(bytes) }
                        ?: error(tr("Flux de destination indisponible", "Destination stream unavailable"))
                    values.clear()
                    values.put(MediaStore.Downloads.IS_PENDING, 0)
                    check(resolver.update(uri, values, null, null) == 1)
                    "Téléchargements/$fileName"
                } catch (e: Exception) {
                    resolver.delete(uri, null, null)
                    null
                }
            }.getOrNull()
            if (saved != null) {
                onResult(ExportResult.Done(saved))
                return
            }
        }
        onLaunchCreateDocument(fileName, bytes, onResult)
    }
}

@Composable
actual fun rememberScoreExporter(): ScoreExporter {
    val context = LocalContext.current
    val registryOwner = LocalActivityResultRegistryOwner.current
    if (registryOwner == null) {
        return remember(context) {
            AndroidScoreExporter(context) { _, _, onResult -> onResult(ExportResult.Failed) }
        }
    }
    // Seul le nom du fichier temporaire traverse la rotation, jamais le PDF dans le Bundle.
    var pendingName by rememberSaveable { mutableStateOf<String?>(null) }
    var callback by remember { mutableStateOf<((ExportResult) -> Unit)?>(null) }
    val createDocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf"),
    ) { uri ->
        val file = pendingName?.let { File(context.cacheDir, it) }
        val finish = callback
        pendingName = null
        callback = null
        val result = when {
            uri == null -> ExportResult.Cancelled
            file == null || !file.isFile -> ExportResult.Failed
            else -> runCatching {
                val output = checkNotNull(context.contentResolver.openOutputStream(uri))
                output.use { stream -> file.inputStream().use { it.copyTo(stream) } }
                ExportResult.Done()
            }.getOrElse { ExportResult.Failed }
        }
        file?.delete()
        if (finish != null) {
            finish(result)
        } else {
            val message = when (result) {
                is ExportResult.Done -> "PDF enregistré"
                ExportResult.Cancelled -> tr("Enregistrement du PDF annulé", "PDF saving cancelled")
                else -> tr("Impossible d'enregistrer le PDF", "Unable to save the PDF")
            }
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        }
    }
    return remember(context, createDocLauncher) {
        AndroidScoreExporter(context) { fileName, bytes, onResult ->
            runCatching {
                val file = File.createTempFile("partition-", ".pdf", context.cacheDir)
                pendingName = file.name
                callback = onResult
                file.writeBytes(bytes)
                createDocLauncher.launch(fileName)
            }.onFailure {
                pendingName?.let { File(context.cacheDir, it).delete() }
                pendingName = null
                callback = null
                onResult(ExportResult.Failed)
            }
        }
    }
}
