package fr.fredonne.app

import fr.fredonne.core.music.OmrDecoder
import fr.fredonne.core.music.Pitch
import fr.fredonne.core.music.Step
import fr.fredonne.core.music.Note
import kotlin.test.Test
import kotlin.test.assertEquals

class StaffOcrRecognizerTest {

    @Test
    fun fullPagePipelineDetectsAndMergesTwoStaves() {
        val w = 800
        val h = 1000
        val pageGray = ByteArray(w * h) { 250.toByte() }

        val grid = 40
        val plane = grid * grid
        val fakeDet = FloatArray(5 * plane) { -10f }
        // Deux portées détectées (en haut gy=10 et en bas gy=28)
        for (gy in listOf(10, 28)) {
            val idx = gy * grid + 20
            fakeDet[idx] = 4f
            fakeDet[plane + idx] = 0f
            fakeDet[2 * plane + idx] = 0f
            fakeDet[3 * plane + idx] = 2f
            fakeDet[4 * plane + idx] = -2f
        }

        val vocabSize = OmrDecoder.VOCAB.size
        val seq = listOf("clef:G2", "time:4/4", "staff_step:0", "dur:whole", "barline")
        val fakeLogits = FloatArray(seq.size * vocabSize) { -10f }
        seq.forEachIndexed { t, tok ->
            fakeLogits[t * vocabSize + OmrDecoder.VOCAB.indexOf(tok)] = 5f
        }

        val result = runFullPageOmrPipeline(
            grayPixels = pageGray,
            width = w,
            height = h,
            runDetector = { fakeDet },
            runCrnn = { _, _, _ -> fakeLogits to seq.size },
        )

        assertEquals(2, result.detectedStaves)
        assertEquals(2, result.decoded.melody.measures.size)
        val n0 = result.decoded.melody.measures[0].events.first() as Note
        assertEquals(Pitch(Step.E, 4, 0), n0.pitch)
    }
}
