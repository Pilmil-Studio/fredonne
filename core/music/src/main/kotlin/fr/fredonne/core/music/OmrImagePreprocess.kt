package fr.fredonne.core.music

import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Résultat du letterbox d'une page vers `(targetSize x targetSize)`. */
data class LetterboxedPage(
    val tensor: FloatArray,
    val targetSize: Int,
    val scale: Float,
    val padX: Int,
    val padY: Int,
)

/** Boîte englobante normalisée d'une portée détectée sur une page, dans `[0, 1]`. */
data class DetectedStaffBox(
    val cx: Float,
    val cy: Float,
    val w: Float,
    val h: Float,
    val score: Float,
)

/** Image de portée normalisée prête pour le CRNN `(1, 1, height, width)`. */
data class NormalizedStaffTensor(
    val tensor: FloatArray,
    val height: Int,
    val width: Int,
)

/**
 * Prétraitement d'image et décodage du détecteur de portées en Kotlin pur,
 * alignés 1:1 avec `tools/omr/page_generator.py`, `staff_detector.py` et `render_synth.py`.
 */
object OmrImagePreprocess {

    const val PAGE_INPUT_SIZE = 640
    const val STAFF_TARGET_HEIGHT = 128

    /** Redimensionne une image niveaux de gris (`0..255` non signé) par interpolation bilinéaire. */
    fun resizeBilinear(
        grayPixels: ByteArray,
        srcW: Int,
        srcH: Int,
        dstW: Int,
        dstH: Int,
    ): FloatArray {
        val out = FloatArray(dstW * dstH)
        if (srcW <= 0 || srcH <= 0 || dstW <= 0 || dstH <= 0) return out
        val scaleX = srcW.toFloat() / dstW.toFloat()
        val scaleY = srcH.toFloat() / dstH.toFloat()

        for (y in 0 until dstH) {
            val sy = ((y + 0.5f) * scaleY - 0.5f).coerceIn(0f, (srcH - 1).toFloat())
            val y0 = sy.toInt()
            val y1 = min(y0 + 1, srcH - 1)
            val fy = sy - y0
            val row0 = y0 * srcW
            val row1 = y1 * srcW

            for (x in 0 until dstW) {
                val sx = ((x + 0.5f) * scaleX - 0.5f).coerceIn(0f, (srcW - 1).toFloat())
                val x0 = sx.toInt()
                val x1 = min(x0 + 1, srcW - 1)
                val fx = sx - x0

                val v00 = (grayPixels[row0 + x0].toInt() and 0xFF).toFloat()
                val v10 = (grayPixels[row0 + x1].toInt() and 0xFF).toFloat()
                val v01 = (grayPixels[row1 + x0].toInt() and 0xFF).toFloat()
                val v11 = (grayPixels[row1 + x1].toInt() and 0xFF).toFloat()

                val top = v00 + (v10 - v00) * fx
                val bot = v01 + (v11 - v01) * fx
                out[y * dstW + x] = top + (bot - top) * fy
            }
        }
        return out
    }

    /** Normalise en `[0 = papier, 1 = encre]` via le 90e centile local. */
    fun normalizeInk(grayFloat0to255: FloatArray): FloatArray {
        if (grayFloat0to255.isEmpty()) return FloatArray(0)
        val sorted = FloatArray(grayFloat0to255.size) { grayFloat0to255[it] / 255f }
        sorted.sort()
        val p90Idx = ((sorted.size - 1) * 0.90f).toInt().coerceIn(0, sorted.lastIndex)
        val bg = max(sorted[p90Idx], 0.25f)
        return FloatArray(grayFloat0to255.size) { i ->
            val g = grayFloat0to255[i] / 255f
            ((bg - g) / bg).coerceIn(0f, 1f)
        }
    }

    /** Prépare une page entière pour le détecteur `(1, 1, targetSize, targetSize)`. */
    fun letterboxPage(
        grayPixels: ByteArray,
        width: Int,
        height: Int,
        targetSize: Int = PAGE_INPUT_SIZE,
    ): LetterboxedPage {
        val scale = min(targetSize.toFloat() / max(width, 1), targetSize.toFloat() / max(height, 1))
        val newW = max(1, (width * scale).roundToInt())
        val newH = max(1, (height * scale).roundToInt())
        val resized = resizeBilinear(grayPixels, width, height, newW, newH)
        val padX = (targetSize - newW) / 2
        val padY = (targetSize - newH) / 2

        val canvas = FloatArray(targetSize * targetSize) { 245f }
        for (y in 0 until newH) {
            val dstBase = (padY + y) * targetSize + padX
            val srcBase = y * newW
            for (x in 0 until newW) {
                canvas[dstBase + x] = resized[srcBase + x]
            }
        }
        return LetterboxedPage(
            tensor = normalizeInk(canvas),
            targetSize = targetSize,
            scale = scale,
            padX = padX,
            padY = padY,
        )
    }

    /** Prépare une bande de portée découpée pour le CRNN `(1, 1, targetHeight, width)`. */
    fun normalizeStaffCrop(
        grayPixels: ByteArray,
        width: Int,
        height: Int,
        targetHeight: Int = STAFF_TARGET_HEIGHT,
        minWidth: Int = 128,
        stride: Int = 4,
    ): NormalizedStaffTensor {
        val rawW = (width * (targetHeight.toFloat() / max(height, 1))).roundToInt()
        val clampedW = max(minWidth, rawW)
        val newW = ((clampedW + stride - 1) / stride) * stride
        val resized = resizeBilinear(grayPixels, width, height, newW, targetHeight)
        return NormalizedStaffTensor(
            tensor = normalizeInk(resized),
            height = targetHeight,
            width = newW,
        )
    }

    /** Extrait un rectangle `(x0, y0, x1, y1)` de l'image niveaux de gris. */
    fun cropGrayRegion(
        grayPixels: ByteArray,
        width: Int,
        height: Int,
        x0: Int,
        y0: Int,
        x1: Int,
        y1: Int,
    ): Triple<ByteArray, Int, Int> {
        val cx0 = x0.coerceIn(0, max(0, width - 1))
        val cy0 = y0.coerceIn(0, max(0, height - 1))
        val cx1 = x1.coerceIn(cx0 + 1, width)
        val cy1 = y1.coerceIn(cy0 + 1, height)
        val cw = cx1 - cx0
        val ch = cy1 - cy0
        val out = ByteArray(cw * ch)
        for (y in 0 until ch) {
            val srcRow = (cy0 + y) * width + cx0
            val dstRow = y * cw
            for (x in 0 until cw) {
                out[dstRow + x] = grayPixels[srcRow + x]
            }
        }
        return Triple(out, cw, ch)
    }

    private fun sigmoid(x: Float): Float {
        val c = x.coerceIn(-20f, 20f)
        return 1f / (1f + exp(-c))
    }

    private fun boxIou(a: DetectedStaffBox, b: DetectedStaffBox): Float {
        val ax0 = a.cx - a.w * 0.5f
        val ay0 = a.cy - a.h * 0.5f
        val ax1 = a.cx + a.w * 0.5f
        val ay1 = a.cy + a.h * 0.5f
        val bx0 = b.cx - b.w * 0.5f
        val by0 = b.cy - b.h * 0.5f
        val bx1 = b.cx + b.w * 0.5f
        val by1 = b.cy + b.h * 0.5f
        val ix0 = max(ax0, bx0)
        val iy0 = max(ay0, by0)
        val ix1 = min(ax1, bx1)
        val iy1 = min(ay1, by1)
        val inter = max(0f, ix1 - ix0) * max(0f, iy1 - iy0)
        if (inter <= 0f) return 0f
        val areaA = max(0f, a.w) * max(0f, a.h)
        val areaB = max(0f, b.w) * max(0f, b.h)
        return inter / max(areaA + areaB - inter, 1e-6f)
    }

    private fun sameStaffRow(a: DetectedStaffBox, b: DetectedStaffBox): Boolean {
        val vy = max(0f, min(a.cy + a.h * 0.5f, b.cy + b.h * 0.5f) - max(a.cy - a.h * 0.5f, b.cy - b.h * 0.5f))
        val vx = max(0f, min(a.cx + a.w * 0.5f, b.cx + b.w * 0.5f) - max(a.cx - a.w * 0.5f, b.cx - b.w * 0.5f))
        val minH = max(1e-6f, min(a.h, b.h))
        return (vy / minH) >= 0.55f && vx > 0f
    }

    /**
     * Décode la sortie `(5, gridSize, gridSize)` du détecteur de portées en boîtes triées de haut en bas.
     */
    fun decodeStaffBoxes(
        predMap: FloatArray,
        gridSize: Int = 40,
        confThresh: Float = 0.42f,
        iouThresh: Float = 0.35f,
    ): List<DetectedStaffBox> {
        val plane = gridSize * gridSize
        if (predMap.size < 5 * plane) return emptyList()

        val candidates = mutableListOf<DetectedStaffBox>()
        for (gy in 0 until gridSize) {
            for (gx in 0 until gridSize) {
                val idx = gy * gridSize + gx
                val score = sigmoid(predMap[idx])
                if (score >= confThresh) {
                    val dx = sigmoid(predMap[plane + idx])
                    val dy = sigmoid(predMap[2 * plane + idx])
                    val bw = sigmoid(predMap[3 * plane + idx])
                    val bh = sigmoid(predMap[4 * plane + idx])
                    candidates.add(
                        DetectedStaffBox(
                            cx = (gx + dx) / gridSize,
                            cy = (gy + dy) / gridSize,
                            w = bw,
                            h = bh,
                            score = score,
                        ),
                    )
                }
            }
        }

        candidates.sortByDescending { it.score }
        val kept = mutableListOf<DetectedStaffBox>()
        for (cand in candidates) {
            if (kept.none { boxIou(cand, it) >= iouThresh || sameStaffRow(cand, it) }) {
                kept.add(cand)
            }
        }
        kept.sortBy { it.cy }
        return kept
    }
}
