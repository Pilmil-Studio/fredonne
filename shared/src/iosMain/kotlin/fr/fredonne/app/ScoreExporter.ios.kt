@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class, kotlinx.cinterop.BetaInteropApi::class)

package fr.fredonne.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.useContents
import kotlinx.cinterop.usePinned
import platform.CoreGraphics.CGRectMake
import platform.Foundation.NSData
import platform.Foundation.NSFileManager
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSURL
import platform.Foundation.create
import platform.Foundation.writeToFile
import platform.UIKit.UIActivityViewController
import platform.UIKit.UIDocumentPickerDelegateProtocol
import platform.UIKit.UIDocumentPickerViewController
import platform.UIKit.UIPrintInfo
import platform.UIKit.UIPrintInteractionController
import platform.UIKit.popoverPresentationController
import platform.darwin.NSObject

private val exportDirectory: String get() = NSTemporaryDirectory() + "fredonne-export"

class IosScoreExporter : ScoreExporter {

    private var activeDelegate: NSObject? = null

    override fun shareBytes(fileName: String, mimeType: String, bytes: ByteArray, onResult: (ExportResult) -> Unit) {
        shareMultipleBytes(listOf(ExportFile(fileName, mimeType, bytes)), subject = fileName, onResult = onResult)
    }

    override fun shareMultipleBytes(files: List<ExportFile>, subject: String, onResult: (ExportResult) -> Unit) {
        val urls = writeTemporaryFiles(files)
        val rootVc = findTopViewController()
        if (urls.isEmpty() || rootVc == null) {
            removeTemporaryFiles()
            onResult(ExportResult.Failed)
            return
        }
        val activityVc = UIActivityViewController(
            activityItems = urls,
            applicationActivities = null,
        )
        var finished = false
        activityVc.completionWithItemsHandler = completion@{ activityType, completed, _, error ->
            if (finished || (!completed && activityType != null && error == null)) return@completion
            finished = true
            if (completed || activityType == null) removeTemporaryFiles()
            onResult(
                when {
                    error != null -> ExportResult.Failed
                    completed -> ExportResult.Done()
                    else -> ExportResult.Cancelled
                },
            )
        }
        activityVc.popoverPresentationController?.let { popover ->
            popover.sourceView = rootVc.view
            rootVc.view.bounds.useContents {
                popover.sourceRect = CGRectMake(
                    size.width / 2.0,
                    size.height / 2.0,
                    0.0,
                    0.0,
                )
            }
            popover.permittedArrowDirections = 0uL
        }
        rootVc.presentViewController(activityVc, animated = true, completion = null)
    }

    override fun saveBytes(fileName: String, mimeType: String, bytes: ByteArray, onResult: (ExportResult) -> Unit) {
        val url = writeTemporaryFiles(listOf(ExportFile(fileName, mimeType, bytes))).firstOrNull()
        val rootVc = findTopViewController()
        if (url == null || rootVc == null) {
            removeTemporaryFiles()
            onResult(ExportResult.Failed)
            return
        }
        val picker = UIDocumentPickerViewController(forExportingURLs = listOf(url), asCopy = true)
        val delegate = object : NSObject(), UIDocumentPickerDelegateProtocol {
            override fun documentPicker(
                controller: UIDocumentPickerViewController,
                didPickDocumentsAtURLs: List<*>,
            ) {
                val saved = didPickDocumentsAtURLs.firstOrNull() as? NSURL
                finish(if (saved != null) ExportResult.Done(saved.lastPathComponent) else ExportResult.Failed)
            }

            override fun documentPickerWasCancelled(controller: UIDocumentPickerViewController) {
                finish(ExportResult.Cancelled)
            }

            private fun finish(result: ExportResult) {
                activeDelegate = null
                removeTemporaryFiles()
                onResult(result)
            }
        }
        activeDelegate = delegate
        picker.delegate = delegate
        rootVc.presentViewController(picker, animated = true, completion = null)
    }

    override fun printPdf(jobName: String, pdfBytes: ByteArray, onResult: (ExportResult) -> Unit) {
        val data = pdfBytes.usePinned { pinned ->
            NSData.create(bytes = pinned.addressOf(0), length = pdfBytes.size.toULong())
        }
        val controller = UIPrintInteractionController.sharedPrintController()
        if (data == null || !UIPrintInteractionController.canPrintData(data)) {
            onResult(ExportResult.Failed)
            return
        }
        val info = UIPrintInfo.printInfo().apply {
            this.jobName = jobName
        }
        controller.printInfo = info
        controller.printingItem = data
        val presented = controller.presentAnimated(true) { _, completed, error ->
            onResult(
                when {
                    error != null -> ExportResult.Failed
                    completed -> ExportResult.Done()
                    else -> ExportResult.Cancelled
                },
            )
        }
        if (!presented) onResult(ExportResult.Failed)
    }

    private fun writeTemporaryFiles(files: List<ExportFile>): List<NSURL> {
        removeTemporaryFiles()
        if (files.isEmpty()) return emptyList()
        val created = NSFileManager.defaultManager.createDirectoryAtPath(
            exportDirectory,
            withIntermediateDirectories = true,
            attributes = null,
            error = null,
        )
        if (!created) return emptyList()
        val urls = mutableListOf<NSURL>()
        for (file in files) {
            if (file.bytes.isEmpty()) continue
            val path = "$exportDirectory/${file.fileName}"
            val data = file.bytes.usePinned { pinned ->
                NSData.create(bytes = pinned.addressOf(0), length = file.bytes.size.toULong())
            }
            if (data?.writeToFile(path, atomically = true) == true) {
                urls += NSURL.fileURLWithPath(path)
            }
        }
        return urls
    }

    private fun removeTemporaryFiles() {
        NSFileManager.defaultManager.removeItemAtPath(exportDirectory, error = null)
    }
}

@Composable
actual fun rememberScoreExporter(): ScoreExporter = remember { IosScoreExporter() }
