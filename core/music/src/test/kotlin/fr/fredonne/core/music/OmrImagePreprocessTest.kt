package fr.fredonne.core.music

import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class OmrImagePreprocessTest {

    @Test
    fun letterboxPagePreservesAspectRatioAndNormalizesInk() {
        val w = 200
        val h = 400
        val gray = ByteArray(w * h) { 255.toByte() }
        // Bande noire horizontale au milieu
        for (x in 20 until 180) {
            gray[200 * w + x] = 0
        }
        val lb = OmrImagePreprocess.letterboxPage(gray, w, h, targetSize = 640)
        assertEquals(640, lb.targetSize)
        assertEquals(640 * 640, lb.tensor.size)
        assertTrue(lb.padX > 0)
        assertEquals(0, lb.padY)
        // Le fond blanc doit être proche de 0, l'encre proche de 1
        assertTrue(lb.tensor.max() > 0.7f)
        assertTrue(lb.tensor[0] < 0.05f)
    }

    @Test
    fun normalizeStaffCropAlignsWidthToStride4() {
        val gray = ByteArray(300 * 100) { 240.toByte() }
        val norm = OmrImagePreprocess.normalizeStaffCrop(gray, 300, 100)
        assertEquals(128, norm.height)
        assertEquals(0, norm.width % 4)
        assertEquals(128 * norm.width, norm.tensor.size)
    }

    @Test
    fun decodeStaffBoxesAppliesNmsAndSortsTopToBottom() {
        val grid = 40
        val plane = grid * grid
        val pred = FloatArray(5 * plane) { -10f }

        // Portée 1 en bas (gy = 30, gx = 20)
        val idx1 = 30 * grid + 20
        pred[idx1] = 4f
        pred[plane + idx1] = 0f
        pred[2 * plane + idx1] = 0f
        pred[3 * plane + idx1] = 2f
        pred[4 * plane + idx1] = -2f

        // Doublon proche de portée 1 (gy = 30, gx = 21) -> supprimé par NMS
        val idx1Dup = 30 * grid + 21
        pred[idx1Dup] = 2f
        pred[plane + idx1Dup] = 0f
        pred[2 * plane + idx1Dup] = 0f
        pred[3 * plane + idx1Dup] = 2f
        pred[4 * plane + idx1Dup] = -2f

        // Portée 2 en haut (gy = 10, gx = 20)
        val idx2 = 10 * grid + 20
        pred[idx2] = 3f
        pred[plane + idx2] = 0f
        pred[2 * plane + idx2] = 0f
        pred[3 * plane + idx2] = 2f
        pred[4 * plane + idx2] = -2f

        val boxes = OmrImagePreprocess.decodeStaffBoxes(pred, gridSize = grid)
        assertEquals(2, boxes.size)
        assertTrue(boxes[0].cy < boxes[1].cy)
    }

    private fun whitePage(w: Int, h: Int) = ByteArray(w * h) { 255.toByte() }

    private fun drawStaff(gray: ByteArray, w: Int, xFrom: Int, xTo: Int, rows: List<Int>) {
        for (y in rows) for (x in xFrom until xTo) gray[y * w + x] = 0
    }

    private fun projectionVariance(gray: ByteArray, w: Int, h: Int): Double {
        val sums = DoubleArray(h) { y -> (0 until w).sumOf { x -> 255 - (gray[y * w + x].toInt() and 0xFF) }.toDouble() }
        val mean = sums.average()
        return sums.sumOf { (it - mean) * (it - mean) } / h
    }

    @Test
    fun expandBoxByInkProfileReachesStaffEdges() {
        val w = 400
        val h = 100
        val gray = whitePage(w, h)
        drawStaff(gray, w, 50, 351, listOf(30, 35, 40, 45, 50))
        gray[35 * w + 5] = 0 // point isolé : ne compte pas comme portée

        val box = OmrImagePreprocess.expandBoxByInkProfile(gray, w, h, 150, 25, 250, 60)
        assertEquals(PixelRect(50, 25, 351, 60), box)

        // Une boîte déjà plus large que la portée n'est jamais réduite
        val wide = OmrImagePreprocess.expandBoxByInkProfile(gray, w, h, 20, 25, 380, 60)
        assertEquals(PixelRect(20, 25, 380, 60), wide)
    }

    @Test
    fun wideStaffBandFallbackOnlyAppliesWithoutDetectionOnWideImages() {
        val w = 600
        val h = 150
        val gray = whitePage(w, h)
        drawStaff(gray, w, 20, 581, listOf(50, 60, 70, 80, 90))

        val band = OmrImagePreprocess.detectWideStaffBandFallback(gray, w, h, detectedBoxCount = 0)
        assertNotNull(band)
        assertEquals(20, band.x0)
        assertEquals(581, band.x1)
        assertTrue(band.y0 <= 50 && band.y1 >= 91)
        assertTrue(band.y0 > 0 && band.y1 < h)

        // Une portée déjà détectée désactive le repli
        assertNull(OmrImagePreprocess.detectWideStaffBandFallback(gray, w, h, detectedBoxCount = 1))
        // Rapport 2 : pas de repli
        val narrow = whitePage(300, 150)
        drawStaff(narrow, 300, 10, 290, listOf(50, 60, 70, 80, 90))
        assertNull(OmrImagePreprocess.detectWideStaffBandFallback(narrow, 300, 150))
        // Image large sans portée
        assertNull(OmrImagePreprocess.detectWideStaffBandFallback(whitePage(600, 150), 600, 150))
    }

    @Test
    fun deskewStaffCropStraightensTiltedLinesAndKeepsStraightOnes() {
        val w = 400
        val h = 100
        val tilted = whitePage(w, h)
        val slope = 0.0349 // tan(2°)
        for (base in listOf(30, 40, 50, 60, 70)) {
            for (x in 0 until w) {
                val y = base + ((x - w / 2) * slope).roundToInt()
                tilted[y * w + x] = 0
            }
        }
        val fixed = OmrImagePreprocess.deskewStaffCrop(tilted, w, h)
        assertEquals(w, fixed.width)
        assertEquals(h, fixed.height)
        assertTrue(kotlin.math.abs(kotlin.math.abs(fixed.angleDeg) - 2f) <= 0.5f)
        assertTrue(projectionVariance(fixed.pixels, w, h) > projectionVariance(tilted, w, h))

        val straight = whitePage(w, h)
        drawStaff(straight, w, 10, 390, listOf(30, 40, 50, 60, 70))
        val same = OmrImagePreprocess.deskewStaffCrop(straight, w, h)
        assertEquals(0f, same.angleDeg)
        assertTrue(straight.contentEquals(same.pixels))
    }
}
