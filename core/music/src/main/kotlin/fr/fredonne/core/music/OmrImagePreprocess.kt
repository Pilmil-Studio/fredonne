package fr.fredonne.core.music

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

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

/** Rectangle en pixels `(x0, y0, x1, y1)`, `x1` et `y1` exclusifs. */
data class PixelRect(
    val x0: Int,
    val y0: Int,
    val x1: Int,
    val y1: Int,
)

/** Bande de portée redressée et angle appliqué (degrés, positif = rotation anti-horaire). */
data class DeskewedStaff(
    val pixels: ByteArray,
    val width: Int,
    val height: Int,
    val angleDeg: Float,
)

/**
 * Prétraitement d'image et décodage du détecteur de portées en Kotlin pur,
 * alignés 1:1 avec `tools/omr/page_generator.py`, `staff_detector.py` et `render_synth.py`.
 */
object OmrImagePreprocess {

    const val PAGE_INPUT_SIZE = 640
    const val STAFF_TARGET_HEIGHT = 128

    /** Repli bandeau large : actif seulement si `largeur / hauteur > 2,2` (soit `largeur * 10 > hauteur * 22`). */
    const val WIDE_PAGE_RATIO = 2.2f
    const val DESKEW_MAX_DEG = 4.0f
    const val DESKEW_STEP_DEG = 0.5f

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

    /** Seuil d'encre (`pixel < seuil`) : 60 % du fond, le fond étant le 90e centile (au moins 64). */
    private fun inkThreshold(gray: ByteArray): Int {
        if (gray.isEmpty()) return 0
        val hist = IntArray(256)
        for (b in gray) hist[b.toInt() and 0xFF]++
        val target = (gray.size - 1).toLong() * 9L / 10L
        var cum = 0L
        var p90 = 255
        for (v in 0..255) {
            cum += hist[v]
            if (cum > target) {
                p90 = v
                break
            }
        }
        return max(p90, 64) * 6 / 10
    }

    /**
     * Étend `[x0, x1]` d'une boîte détectée `[y0, y1]` jusqu'aux vrais bords gauche et droit de la portée.
     *
     * Le profil d'encre vertical (nombre de pixels d'encre par colonne dans la bande `[y0, y1]`) est calculé
     * sur toute la largeur de la page ; une colonne appartient à la portée si elle porte au moins
     * `max(3, 3,5 % de la hauteur)` pixels d'encre. L'extension traverse les trous de `max(6, largeur / 100)`
     * colonnes au plus et ne réduit jamais la boîte d'origine. La bande verticale est inchangée.
     */
    fun expandBoxByInkProfile(
        grayPixels: ByteArray,
        width: Int,
        height: Int,
        x0: Int,
        y0: Int,
        x1: Int,
        y1: Int,
    ): PixelRect {
        if (width <= 0 || height <= 0 || grayPixels.size < width * height) return PixelRect(x0, y0, x1, y1)
        val top = y0.coerceIn(0, height - 1)
        val bottom = y1.coerceIn(top + 1, height)
        val left = x0.coerceIn(0, width - 1)
        val right = x1.coerceIn(left + 1, width)
        val thr = inkThreshold(grayPixels)
        val bandH = bottom - top
        val minInk = max(3, (bandH * 35 + 500) / 1000)
        val maxGap = max(6, width / 100)

        val cols = IntArray(width)
        for (y in top until bottom) {
            val row = y * width
            for (x in 0 until width) {
                if ((grayPixels[row + x].toInt() and 0xFF) < thr) cols[x]++
            }
        }

        var newLeft = left
        var gap = 0
        var x = left - 1
        while (x >= 0) {
            if (cols[x] >= minInk) {
                newLeft = x
                gap = 0
            } else {
                gap++
                if (gap > maxGap) break
            }
            x--
        }
        var newRight = right
        gap = 0
        x = right
        while (x < width) {
            if (cols[x] >= minInk) {
                newRight = x + 1
                gap = 0
            } else {
                gap++
                if (gap > maxGap) break
            }
            x++
        }
        return PixelRect(newLeft, top, newRight, bottom)
    }

    /**
     * Repli quand le détecteur ne retourne aucune boîte sur une image large (`largeur / hauteur > 2,2`).
     *
     * Les lignes de portée sont les rangées dont l'encre couvre au moins 25 % de la largeur et 40 % de la
     * rangée la plus chargée ; la plus grande grappe de rangées (écart `max(4, 12 % de la hauteur)`) donne la
     * bande, élargie d'une marge de 60 % de son épaisseur puis étendue horizontalement par
     * [expandBoxByInkProfile]. Retourne `null` si le repli ne s'applique pas ou si aucune bande n'est trouvée.
     */
    fun detectWideStaffBandFallback(
        grayPixels: ByteArray,
        width: Int,
        height: Int,
        detectedBoxCount: Int = 0,
    ): PixelRect? {
        if (detectedBoxCount > 0 || width <= 0 || height <= 0 || grayPixels.size < width * height) return null
        if (width * 10 <= height * 22) return null

        val thr = inkThreshold(grayPixels)
        val rowInk = IntArray(height)
        for (y in 0 until height) {
            val row = y * width
            var n = 0
            for (x in 0 until width) {
                if ((grayPixels[row + x].toInt() and 0xFF) < thr) n++
            }
            rowInk[y] = n
        }
        val maxRow = rowInk.max()
        val minRow = max(1, width * 25 / 100)
        val clusterGap = max(4, height * 12 / 100)

        // Grappes de rangées de lignes : (première, dernière, effectif)
        val clusters = mutableListOf<IntArray>()
        var cur: IntArray? = null
        for (y in 0 until height) {
            if (rowInk[y] < minRow || rowInk[y] * 10 < maxRow * 4) continue
            val c = cur
            if (c != null && y - c[1] <= clusterGap) {
                c[1] = y
                c[2]++
            } else {
                val fresh = intArrayOf(y, y, 1)
                cur = fresh
                clusters.add(fresh)
            }
        }
        if (clusters.isEmpty()) return null
        var best = clusters[0]
        for (c in clusters) if (c[2] > best[2]) best = c
        val first = best[0]
        val last = best[1]
        if (last - first < max(8, height / 10)) return null

        val pad = max(4, (last - first) * 6 / 10)
        val bandTop = max(0, first - pad)
        val bandBottom = min(height, last + 1 + pad)
        val mid = width / 2
        return expandBoxByInkProfile(grayPixels, width, height, mid, bandTop, mid + 1, bandBottom)
    }

    /**
     * Estime l'inclinaison d'une bande de portée (`-4,0°` à `+4,0°`, pas de `0,5°`) en maximisant la variance
     * de la projection horizontale de l'encre, puis redresse par rotation bilinéaire autour du centre
     * (fond rempli en blanc). L'angle `0` est conservé sauf gain de variance de plus de 1 %.
     */
    fun deskewStaffCrop(grayPixels: ByteArray, width: Int, height: Int): DeskewedStaff {
        if (width <= 0 || height <= 0 || grayPixels.size < width * height) {
            return DeskewedStaff(grayPixels, width, height, 0f)
        }
        val baseVar = projectionVariance(grayPixels, width, height)
        var bestVar = baseVar
        var bestAngle = 0f
        var bestPixels: ByteArray? = null
        val steps = (DESKEW_MAX_DEG / DESKEW_STEP_DEG).roundToInt()
        for (k in 1..steps) {
            for (sign in intArrayOf(1, -1)) {
                val angle = sign * k * DESKEW_STEP_DEG
                val rotated = rotateBilinear(grayPixels, width, height, angle)
                val v = projectionVariance(rotated, width, height)
                if (v > bestVar && v > baseVar * 1.01) {
                    bestVar = v
                    bestAngle = angle
                    bestPixels = rotated
                }
            }
        }
        return DeskewedStaff(bestPixels ?: grayPixels.copyOf(), width, height, bestAngle)
    }

    private fun projectionVariance(gray: ByteArray, width: Int, height: Int): Double {
        val sums = DoubleArray(height)
        for (y in 0 until height) {
            val row = y * width
            var acc = 0L
            for (x in 0 until width) acc += 255 - (gray[row + x].toInt() and 0xFF)
            sums[y] = acc.toDouble()
        }
        val mean = sums.sum() / height
        var variance = 0.0
        for (s in sums) variance += (s - mean) * (s - mean)
        return variance / height
    }

    /** Rotation bilinéaire de [angleDeg] degrés (positif = anti-horaire à l'écran) autour du centre. */
    private fun rotateBilinear(gray: ByteArray, width: Int, height: Int, angleDeg: Float): ByteArray {
        val rad = angleDeg * (PI / 180.0).toFloat()
        val c = cos(rad)
        val s = sin(rad)
        val cx = (width - 1) * 0.5f
        val cy = (height - 1) * 0.5f
        val out = ByteArray(width * height)
        for (y in 0 until height) {
            val dy = y - cy
            for (x in 0 until width) {
                val dx = x - cx
                val sx = cx + dx * c - dy * s
                val sy = cy + dx * s + dy * c
                if (sx < 0f || sy < 0f || sx > (width - 1).toFloat() || sy > (height - 1).toFloat()) {
                    out[y * width + x] = 255.toByte()
                    continue
                }
                val ix = sx.toInt()
                val iy = sy.toInt()
                val ix1 = min(ix + 1, width - 1)
                val iy1 = min(iy + 1, height - 1)
                val fx = sx - ix
                val fy = sy - iy
                val v00 = (gray[iy * width + ix].toInt() and 0xFF).toFloat()
                val v10 = (gray[iy * width + ix1].toInt() and 0xFF).toFloat()
                val v01 = (gray[iy1 * width + ix].toInt() and 0xFF).toFloat()
                val v11 = (gray[iy1 * width + ix1].toInt() and 0xFF).toFloat()
                val top = v00 + (v10 - v00) * fx
                val bot = v01 + (v11 - v01) * fx
                out[y * width + x] = (top + (bot - top) * fy + 0.5f).toInt().coerceIn(0, 255).toByte()
            }
        }
        return out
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
        val minH = max(1e-6f, min(a.h, b.h))
        return (vy / minH) >= 0.60f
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
