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
import platform.UIKit.UIApplication
import platform.UIKit.UIDocumentPickerDelegateProtocol
import platform.UIKit.UIDocumentPickerViewController
import platform.UIKit.UISceneActivationStateForegroundActive
import platform.UIKit.UIViewController
import platform.UIKit.UIWindow
import platform.UIKit.UIWindowScene
import platform.UIKit.popoverPresentationController
import platform.darwin.NSObject

private val exportDirectory: String get() = NSTemporaryDirectory() + "fredonne-export"

class IosScoreExporter : ScoreExporter {

    // UIKit ne retient pas le délégué du sélecteur.
    private var activeDelegate: NSObject? = null

    override fun exportBytes(fileName: String, mimeType: String, bytes: ByteArray): String {
        shareBytes(fileName, mimeType, bytes) {}
        return fileName
    }

    override fun shareBytes(fileName: String, mimeType: String, bytes: ByteArray, onResult: (ExportResult) -> Unit) {
        val url = writeTemporaryFile(fileName, bytes)
        val rootVc = findRootViewController()
        if (url == null || rootVc == null) {
            removeTemporaryFiles()
            onResult(ExportResult.Failed)
            return
        }
        val activityVc = UIActivityViewController(
            activityItems = listOf(url),
            applicationActivities = null,
        )
        activityVc.completionWithItemsHandler = { activityType, completed, _, error ->
            // Une activité abandonnée peut laisser la feuille ouverte : le fichier doit rester disponible.
            if (completed || activityType == null || error != null) removeTemporaryFiles()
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
        val url = writeTemporaryFile(fileName, bytes)
        val rootVc = findRootViewController()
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

    /** Vide les restes d'un export précédent puis écrit le fichier ; null en cas d'échec. */
    private fun writeTemporaryFile(fileName: String, bytes: ByteArray): NSURL? {
        removeTemporaryFiles()
        if (bytes.isEmpty()) return null
        val created = NSFileManager.defaultManager.createDirectoryAtPath(
            exportDirectory,
            withIntermediateDirectories = true,
            attributes = null,
            error = null,
        )
        if (!created) return null
        val path = "$exportDirectory/$fileName"
        val data = bytes.usePinned { pinned ->
            NSData.create(bytes = pinned.addressOf(0), length = bytes.size.toULong())
        }
        return if (data?.writeToFile(path, atomically = true) == true) NSURL.fileURLWithPath(path) else null
    }

    private fun removeTemporaryFiles() {
        NSFileManager.defaultManager.removeItemAtPath(exportDirectory, error = null)
    }

    @Suppress("DEPRECATION")
    private fun findRootViewController(): UIViewController? {
        val app = UIApplication.sharedApplication
        val scenes = app.connectedScenes.filterIsInstance<UIWindowScene>()
        val activeScene = scenes.firstOrNull {
            it.activationState == UISceneActivationStateForegroundActive
        } ?: scenes.firstOrNull()

        val window = activeScene?.windows
            ?.filterIsInstance<UIWindow>()
            ?.firstOrNull { it.isKeyWindow() }
            ?: activeScene?.windows?.filterIsInstance<UIWindow>()?.firstOrNull()
            ?: app.keyWindow

        var vc = window?.rootViewController
        while (vc?.presentedViewController != null) {
            vc = vc.presentedViewController
        }
        return vc
    }
}

@Composable
actual fun rememberScoreExporter(): ScoreExporter = remember { IosScoreExporter() }
