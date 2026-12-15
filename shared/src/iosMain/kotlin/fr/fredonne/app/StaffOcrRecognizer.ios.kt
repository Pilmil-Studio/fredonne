@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package fr.fredonne.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import platform.CoreGraphics.CGBitmapContextCreate
import platform.CoreGraphics.CGColorSpaceCreateDeviceGray
import platform.CoreGraphics.CGColorSpaceRelease
import platform.CoreGraphics.CGContextDrawImage
import platform.CoreGraphics.CGContextRelease
import platform.CoreGraphics.CGRectMake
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
                    val gray = extractGrayscale(uiImage)
                    if (gray == null) {
                        onError()(tr("Impossible de convertir l'image en niveaux de gris.", "Unable to convert image to grayscale."))
                        return
                    }
                    // Le moteur ONNX Runtime iOS (XCFramework) est à lier côté Xcode dans iosApp/.
                    onError()(
                        tr(
                            "Image prête (${gray.second}×${gray.third}) : le pont ONNX Runtime iOS reste à lier dans iosApp/.",
                            "Image ready (${gray.second}×${gray.third}): the iOS ONNX Runtime bridge remains to be linked in iosApp/.",
                        ),
                    )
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

    private fun extractGrayscale(image: UIImage): Triple<ByteArray, Int, Int>? {
        val cg = image.CGImage ?: return null
        val w = platform.CoreGraphics.CGImageGetWidth(cg).toInt()
        val h = platform.CoreGraphics.CGImageGetHeight(cg).toInt()
        if (w <= 0 || h <= 0) return null

        val pixels = ByteArray(w * h)
        val colorSpace = CGColorSpaceCreateDeviceGray()
        try {
            pixels.usePinned { pinned ->
                val ctx = CGBitmapContextCreate(
                    pinned.addressOf(0),
                    w.toULong(),
                    h.toULong(),
                    8u,
                    w.toULong(),
                    colorSpace,
                    0u,
                )
                if (ctx != null) {
                    CGContextDrawImage(ctx, CGRectMake(0.0, 0.0, w.toDouble(), h.toDouble()), cg)
                    CGContextRelease(ctx)
                }
            }
        } finally {
            CGColorSpaceRelease(colorSpace)
        }
        return Triple(pixels, w, h)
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
