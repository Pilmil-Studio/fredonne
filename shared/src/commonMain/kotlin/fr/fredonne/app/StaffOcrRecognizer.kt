package fr.fredonne.app

import androidx.compose.runtime.Composable
import fr.fredonne.core.music.OmrDecodedResult
import fr.fredonne.core.music.OmrDecoder
import fr.fredonne.core.music.OmrImagePreprocess
import fr.fredonne.core.music.PixelRect
import kotlin.math.roundToInt

data class OmrRecognitionResult(
    val decoded: OmrDecodedResult,
    val detectedStaves: Int,
)

interface StaffOcrRecognizer {
    fun pickPageImage()
}

@Composable
expect fun rememberStaffOcrRecognizer(
    onRecognized: (OmrRecognitionResult) -> Unit,
    onError: (String) -> Unit,
): StaffOcrRecognizer

/**
 * Exécute le pipeline OMR page entière (détecteur de portées -> découpe -> CRNN -> Melody)
 * à partir d'une image en niveaux de gris.
 */
fun runFullPageOmrPipeline(
    grayPixels: ByteArray,
    width: Int,
    height: Int,
    runDetector: (FloatArray) -> FloatArray,
    runCrnn: (FloatArray, Int, Int) -> Pair<FloatArray, Int>,
): OmrRecognitionResult {
    val lb = OmrImagePreprocess.letterboxPage(grayPixels, width, height)
    val detMap = runDetector(lb.tensor)
    val boxes = OmrImagePreprocess.decodeStaffBoxes(detMap)

    val pixelRects = mutableListOf<PixelRect>()
    for (box in boxes) {
        val bwPad = box.w * 1.06f
        val bhPad = box.h * 1.16f
        val x0Lb = (box.cx - bwPad * 0.5f) * lb.targetSize
        val y0Lb = (box.cy - bhPad * 0.5f) * lb.targetSize
        val x1Lb = (box.cx + bwPad * 0.5f) * lb.targetSize
        val y1Lb = (box.cy + bhPad * 0.5f) * lb.targetSize

        val x0 = ((x0Lb - lb.padX) / lb.scale).roundToInt().coerceIn(0, width - 1)
        val y0 = ((y0Lb - lb.padY) / lb.scale).roundToInt().coerceIn(0, height - 1)
        val x1 = ((x1Lb - lb.padX) / lb.scale).roundToInt().coerceIn(x0 + 1, width)
        val y1 = ((y1Lb - lb.padY) / lb.scale).roundToInt().coerceIn(y0 + 1, height)
        if (x1 - x0 < 24 || y1 - y0 < 12) continue
        pixelRects.add(OmrImagePreprocess.expandBoxByInkProfile(grayPixels, width, height, x0, y0, x1, y1))
    }

    if (pixelRects.isEmpty()) {
        OmrImagePreprocess.detectWideStaffBandFallback(grayPixels, width, height, detectedBoxCount = 0)
            ?.let { pixelRects.add(it) }
    }

    val allTokens = mutableListOf<List<String>>()
    for (rect in pixelRects) {
        val (cropBytes, cw, ch) = OmrImagePreprocess.cropGrayRegion(
            grayPixels, width, height, rect.left, rect.top, rect.right, rect.bottom,
        )
        val deskewed = OmrImagePreprocess.deskewStaffCrop(cropBytes, cw, ch)
        val staff = OmrImagePreprocess.normalizeStaffCrop(deskewed.pixels, deskewed.width, deskewed.height)
        val (logits, timeSteps) = runCrnn(staff.tensor, staff.height, staff.width)
        val tokens = OmrDecoder.decodeCtcBeamSearch(logits, timeSteps)
        if (tokens.isNotEmpty()) {
            allTokens.add(tokens)
        }
    }

    return OmrRecognitionResult(
        decoded = OmrDecoder.mergeStaffTokens(allTokens),
        detectedStaves = pixelRects.size,
    )
}
