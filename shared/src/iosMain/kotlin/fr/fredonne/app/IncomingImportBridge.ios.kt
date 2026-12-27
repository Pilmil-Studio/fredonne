@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class, kotlinx.cinterop.BetaInteropApi::class)

package fr.fredonne.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import platform.Foundation.NSData
import platform.Foundation.NSDataReadingMappedIfSafe
import platform.Foundation.NSURL
import platform.Foundation.dataWithContentsOfURL
import platform.Foundation.getBytes
import platform.darwin.DISPATCH_QUEUE_PRIORITY_DEFAULT
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_global_queue
import platform.darwin.dispatch_get_main_queue

/**
 * Pont entre `.onOpenURL` côté Swift et `FredonneApp` pour importer un fichier ouvert depuis Fichiers.
 */
object IosIncomingImportBridge {
    var pendingImport by mutableStateOf<ImportedFile?>(null)
        private set

    fun consume(file: ImportedFile) {
        if (pendingImport === file) {
            pendingImport = null
        }
    }

    fun handleOpenUrl(url: NSURL): Boolean {
        if (url.scheme?.equals("file", ignoreCase = true) != true) return false
        val bgQueue = dispatch_get_global_queue(DISPATCH_QUEUE_PRIORITY_DEFAULT.toLong(), 0u)
        dispatch_async(bgQueue) {
            val accessed = url.startAccessingSecurityScopedResource()
            val imported = try {
                // Fichier projeté en mémoire, pas chargé : la taille est contrôlée avant la copie. Rend null en cas d'erreur.
                val data = NSData.dataWithContentsOfURL(url, NSDataReadingMappedIfSafe, null) ?: return@dispatch_async
                val length = data.length
                if (length == 0uL || length > MAX_IMPORT_FILE_BYTES.toULong()) return@dispatch_async
                val size = length.toInt()
                val bytes = ByteArray(size)
                bytes.usePinned { pinned ->
                    data.getBytes(pinned.addressOf(0), length = data.length)
                }
                val fileName = url.lastPathComponent?.takeIf { it.isNotBlank() } ?: "partition.musicxml"
                ImportedFile(fileName = fileName, bytes = bytes)
            } finally {
                if (accessed) url.stopAccessingSecurityScopedResource()
            }
            dispatch_async(dispatch_get_main_queue()) {
                pendingImport = imported
            }
        }
        return true
    }
}
