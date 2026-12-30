package fr.fredonne.app

import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream

private data class CreateDocumentRequest(
    val fileName: String,
    val mimeType: String,
)

private class DynamicCreateDocumentContract : ActivityResultContract<CreateDocumentRequest, Uri?>() {
    override fun createIntent(context: Context, input: CreateDocumentRequest): Intent =
        Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = input.mimeType
            putExtra(Intent.EXTRA_TITLE, input.fileName)
        }

    override fun parseResult(resultCode: Int, intent: Intent?): Uri? =
        if (resultCode == android.app.Activity.RESULT_OK) intent?.data else null
}

class AndroidScoreExporter(
    private val context: Context,
    private val onLaunchCreateDocument: (fileName: String, mimeType: String, bytes: ByteArray, onResult: (ExportResult) -> Unit) -> Unit,
) : ScoreExporter {

    override fun shareBytes(fileName: String, mimeType: String, bytes: ByteArray, onResult: (ExportResult) -> Unit) {
        val opened = runCatching {
            openChooser(writeExportFile(fileName, bytes), mimeType, bytes)
        }.isSuccess
        onResult(if (opened) ExportResult.Opened else ExportResult.Failed)
    }

    override fun shareMultipleBytes(files: List<ExportFile>, subject: String, onResult: (ExportResult) -> Unit) {
        if (files.isEmpty()) {
            onResult(ExportResult.Failed)
            return
        }
        if (files.size == 1) {
            val single = files.first()
            shareBytes(single.fileName, single.mimeType, single.bytes, onResult)
            return
        }
        val opened = runCatching {
            val dir = File(context.cacheDir, "exports").apply { mkdirs() }
            val uris = ArrayList<Uri>(files.size)
            files.forEach { exportFile ->
                val f = File(dir, exportFile.fileName).apply { writeBytes(exportFile.bytes) }
                uris += FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", f)
            }
            val commonMime = files.map { it.mimeType }.distinct().singleOrNull() ?: "*/*"
            val sendIntent = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                type = commonMime
                putExtra(Intent.EXTRA_SUBJECT, subject)
                putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                val clip = ClipData.newRawUri(files.first().fileName, uris.first())
                for (i in 1 until uris.size) {
                    clip.addItem(ClipData.Item(uris[i]))
                }
                clipData = clip
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val chooser = Intent.createChooser(sendIntent, subject).apply {
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
        }.isSuccess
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
                    trf("Téléchargements/{0}", "Downloads/{0}", fileName)
                } catch (_: Exception) {
                    resolver.delete(uri, null, null)
                    null
                }
            }.getOrNull()
            if (saved != null) {
                onResult(ExportResult.Done(saved))
                return
            }
        }
        onLaunchCreateDocument(fileName, mimeType, bytes, onResult)
    }

    override fun printPdf(jobName: String, pdfBytes: ByteArray, onResult: (ExportResult) -> Unit) {
        val started = runCatching {
            val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager
                ?: return@runCatching false
            val adapter = object : PrintDocumentAdapter() {
                override fun onLayout(
                    oldAttributes: PrintAttributes?,
                    newAttributes: PrintAttributes?,
                    cancellationSignal: CancellationSignal?,
                    callback: LayoutResultCallback?,
                    extras: Bundle?,
                ) {
                    if (cancellationSignal?.isCanceled == true) {
                        callback?.onLayoutCancelled()
                        return
                    }
                    val info = PrintDocumentInfo.Builder("$jobName.pdf")
                        .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                        .setPageCount(PrintDocumentInfo.PAGE_COUNT_UNKNOWN)
                        .build()
                    callback?.onLayoutFinished(info, true)
                }

                override fun onWrite(
                    pages: Array<out PageRange>?,
                    destination: ParcelFileDescriptor?,
                    cancellationSignal: CancellationSignal?,
                    callback: WriteResultCallback?,
                ) {
                    if (destination == null) {
                        callback?.onWriteFailed(tr("Destination d’impression indisponible.", "Print destination unavailable."))
                        return
                    }
                    runCatching {
                        FileOutputStream(destination.fileDescriptor).use { out ->
                            out.write(pdfBytes)
                            out.flush()
                        }
                    }.onSuccess {
                        callback?.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                    }.onFailure { err ->
                        callback?.onWriteFailed(err.message)
                    }
                }
            }
            printManager.print(jobName, adapter, PrintAttributes.Builder().build())
            true
        }.getOrDefault(false)
        onResult(if (started) ExportResult.Opened else ExportResult.Failed)
    }
}

@Composable
actual fun rememberScoreExporter(): ScoreExporter {
    val context = LocalContext.current
    val registryOwner = LocalActivityResultRegistryOwner.current
    if (registryOwner == null) {
        return remember(context) {
            AndroidScoreExporter(context) { _, _, _, onResult -> onResult(ExportResult.Failed) }
        }
    }
    var pendingName by rememberSaveable { mutableStateOf<String?>(null) }
    var callback by remember { mutableStateOf<((ExportResult) -> Unit)?>(null) }
    val createDocLauncher = rememberLauncherForActivityResult(
        contract = DynamicCreateDocumentContract(),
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
                is ExportResult.Done -> tr("Fichier enregistré", "File saved")
                ExportResult.Cancelled -> tr("Enregistrement annulé", "Saving cancelled")
                else -> tr("Impossible d'enregistrer le fichier", "Unable to save the file")
            }
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        }
    }
    return remember(context, createDocLauncher) {
        AndroidScoreExporter(context) { fileName, mimeType, bytes, onResult ->
            runCatching {
                val file = File.createTempFile("partition-", ".tmp", context.cacheDir)
                pendingName = file.name
                callback = onResult
                file.writeBytes(bytes)
                createDocLauncher.launch(CreateDocumentRequest(fileName = fileName, mimeType = mimeType))
            }.onFailure {
                pendingName?.let { File(context.cacheDir, it).delete() }
                pendingName = null
                callback = null
                onResult(ExportResult.Failed)
            }
        }
    }
}
