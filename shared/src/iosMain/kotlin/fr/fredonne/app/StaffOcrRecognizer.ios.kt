package fr.fredonne.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import platform.Foundation.NSData
import platform.Foundation.NSURL
import platform.Foundation.dataWithContentsOfURL
import platform.UIKit.UIApplication
import platform.UIKit.UIDocumentPickerDelegateProtocol
import platform.UIKit.UIDocumentPickerViewController
import platform.UIKit.UIImage
import platform.UniformTypeIdentifiers.UTTypeImage
import platform.darwin.NSObject

private class IosStaffOcrRecognizer(
    private val onRecognized: () -> (OmrRecognitionResult) -> Unit,
    private val onError: () -> (String) -> Unit,
) : StaffOcrRecognizer {

    private var activeDelegate: NSObject? = null

    override fun pickPageImage() {
        val rootVc = UIApplication.sharedApplication.keyWindow?.rootViewController
        if (rootVc == null) {
            onError()(tr("Impossible d'ouvrir le sélecteur d'image.", "Unable to open the image picker."))
            return
        }

        val picker = UIDocumentPickerViewController(forOpeningContentTypes = listOf(UTTypeImage))
        val delegate = object : NSObject(), UIDocumentPickerDelegateProtocol {
            override fun documentPicker(
                controller: UIDocumentPickerViewController,
                didPickDocumentsAtURLs: List<*>,
            ) {
                activeDelegate = null
                val url = didPickDocumentsAtURLs.firstOrNull() as? NSURL ?: return
                val accessed = url.startAccessingSecurityScopedResource()
                try {
                    val data = NSData.dataWithContentsOfURL(url)
                    val uiImage = data?.let { UIImage.imageWithData(it) }
                    if (uiImage == null) {
                        onError()(tr("Impossible de charger l'image sélectionnée.", "Unable to load the selected image."))
                        return
                    }
                    val gray = uiImageToGrayscale(uiImage)
                    if (gray == null) {
                        onError()(tr("Impossible de convertir l'image en niveaux de gris.", "Unable to convert image to grayscale."))
                        return
                    }
                    runIosFullPageOmrAsync(gray.first, gray.second, gray.third, onRecognized(), onError())
                } finally {
                    if (accessed) {
                        url.stopAccessingSecurityScopedResource()
                    }
                }
            }

            override fun documentPickerWasCancelled(controller: UIDocumentPickerViewController) {
                activeDelegate = null
            }
        }
        activeDelegate = delegate
        picker.delegate = delegate
        rootVc.presentViewController(picker, animated = true, completion = null)
    }
}

@Composable
actual fun rememberStaffOcrRecognizer(
    onRecognized: (OmrRecognitionResult) -> Unit,
    onError: (String) -> Unit,
): StaffOcrRecognizer {
    val currentOnRecognized by rememberUpdatedState(onRecognized)
    val currentOnError by rememberUpdatedState(onError)
    return remember {
        IosStaffOcrRecognizer(
            onRecognized = { currentOnRecognized },
            onError = { currentOnError },
        )
    }
}
