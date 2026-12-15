package fr.fredonne.core.music

import kotlin.test.Test
import kotlin.test.assertEquals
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
}
