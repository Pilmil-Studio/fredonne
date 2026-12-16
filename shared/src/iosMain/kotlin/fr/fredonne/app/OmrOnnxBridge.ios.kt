@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package fr.fredonne.app

import kotlinx.cinterop.addressOf
import kotlinx.cinterop.useContents
import kotlinx.cinterop.usePinned
import platform.CoreGraphics.CGBitmapContextCreate
import platform.CoreGraphics.CGColorSpaceCreateDeviceGray
import platform.CoreGraphics.CGColorSpaceRelease
import platform.CoreGraphics.CGContextRelease
import platform.CoreGraphics.CGContextScaleCTM
import platform.CoreGraphics.CGContextTranslateCTM
import platform.CoreGraphics.CGRectMake
import platform.Foundation.NSData
import platform.Foundation.create
import platform.UIKit.UIGraphicsPopContext
import platform.UIKit.UIGraphicsPushContext
import platform.UIKit.UIImage
import platform.darwin.DISPATCH_QUEUE_PRIORITY_DEFAULT
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_global_queue
import platform.darwin.dispatch_get_main_queue
import platform.posix.memcpy

/**
 * Pont ONNX Runtime côté Swift : `iosApp/Fredonne/OnnxOmrEngine.swift` implémente ce protocole
 * (paquet SPM `onnxruntime-swift-package-manager`) et s'enregistre dans [IosOmrOnnxRegistry]
 * au lancement. Les tenseurs passent en `NSData` de float32 little-endian, sans copie intermédiaire côté Swift.
 */
interface IosOmrOnnxEngine {
    /** Modèles trouvés dans le bundle et sessions créées. */
    fun isAvailable(): Boolean

    /** Détecteur de portées : entrée `1×1×640×640`, sortie `5×40×40` aplatie ; `null` en cas d'échec. */
    fun runDetector(tensor: NSData): NSData?

    /** CRNN : entrée `1×1×height×width`, sortie `timeSteps×vocab` aplatie ; `null` en cas d'échec. */
    fun runCrnn(tensor: NSData, height: Int, width: Int): NSData?

    fun lastError(): String?
}

object IosOmrOnnxRegistry {
    var engine: IosOmrOnnxEngine? = null
}

private fun FloatArray.toNSData(): NSData {
    if (isEmpty()) return NSData()
    return usePinned { NSData.create(bytes = it.addressOf(0), length = (size * 4).toULong()) }
}

private fun NSData.toFloatArray(): FloatArray {
    val count = length.toInt() / 4
    val out = FloatArray(count)
    if (count > 0) {
        out.usePinned { memcpy(it.addressOf(0), bytes, (count * 4).toULong()) }
    }
    return out
}

/** Niveaux de gris (octets, largeur, hauteur) d'une image UIKit, orientation EXIF appliquée. */
internal fun uiImageToGrayscale(image: UIImage): Triple<ByteArray, Int, Int>? {
    val (wPts, hPts) = image.size.useContents { width to height }
    val w = (wPts * image.scale).toInt()
    val h = (hPts * image.scale).toInt()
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
            ) ?: return@usePinned
            CGContextTranslateCTM(ctx, 0.0, h.toDouble())
            CGContextScaleCTM(ctx, 1.0, -1.0)
            UIGraphicsPushContext(ctx)
            image.drawInRect(CGRectMake(0.0, 0.0, w.toDouble(), h.toDouble()))
            UIGraphicsPopContext()
            CGContextRelease(ctx)
        }
    } finally {
        CGColorSpaceRelease(colorSpace)
    }
    return Triple(pixels, w, h)
}

private fun requireEngine(): IosOmrOnnxEngine {
    val engine = IosOmrOnnxRegistry.engine
    if (engine == null || !engine.isAvailable()) {
        error(
            engine?.lastError() ?: tr(
                "Pont ONNX Runtime iOS non initialisé ou modèles OMR absents du bundle (omr/).",
                "iOS ONNX Runtime bridge not initialised or OMR models missing from the bundle (omr/).",
            ),
        )
    }
    return engine
}

internal fun runIosFullPageOmr(gray: ByteArray, width: Int, height: Int): OmrRecognitionResult {
    val engine = requireEngine()
    return runFullPageOmrPipeline(
        grayPixels = gray,
        width = width,
        height = height,
        runDetector = { tensor ->
            val out = engine.runDetector(tensor.toNSData())
                ?: error(engine.lastError() ?: tr("Échec du détecteur de portées.", "Staff detector failed."))
            out.toFloatArray()
        },
        runCrnn = { tensor, h, w ->
            val out = engine.runCrnn(tensor.toNSData(), h, w)
                ?: error(engine.lastError() ?: tr("Échec de la lecture des notes.", "Note recognition failed."))
            val logits = out.toFloatArray()
            logits to (logits.size / fr.fredonne.core.music.OmrDecoder.VOCAB.size)
        },
    )
}

/** Lecture hors du fil principal ; les rappels reviennent sur le fil principal. */
internal fun runIosFullPageOmrAsync(
    gray: ByteArray,
    width: Int,
    height: Int,
    onRecognized: (OmrRecognitionResult) -> Unit,
    onError: (String) -> Unit,
) {
    dispatch_async(dispatch_get_global_queue(DISPATCH_QUEUE_PRIORITY_DEFAULT.toLong(), 0u)) {
        val outcome = runCatching { runIosFullPageOmr(gray, width, height) }
        dispatch_async(dispatch_get_main_queue()) {
            outcome
                .onSuccess(onRecognized)
                .onFailure {
                    onError(it.message ?: tr("Échec de la lecture de partition.", "Failed to read sheet music."))
                }
        }
    }
}
