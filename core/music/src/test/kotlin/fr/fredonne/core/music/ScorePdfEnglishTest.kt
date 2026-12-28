package fr.fredonne.core.music

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ScorePdfEnglishTest {

    @Test
    fun generatesEnglishHeaderMetadataAndInstrumentLabel() {
        val melody = Melody(
            key = Key(Step.F, 0, Mode.MAJOR),
            time = TimeSignature(4, 4),
            measures = listOf(
                Measure(
                    listOf(
                        Note(Pitch(Step.C, 0, 5), Durations.QUARTER),
                        Note(Pitch(Step.D, 0, 5), Durations.QUARTER),
                        Note(Pitch(Step.E, 0, 5), Durations.QUARTER),
                        Note(Pitch(Step.F, 0, 5), Durations.QUARTER),
                    ),
                ),
            ),
        )
        val pdfEn = ScorePdfGenerator.generate(
            melody = melody,
            instrument = Instruments.CLARINET_BB,
            tempoBpm = 108,
            title = "Morning Tune",
            languageCode = "en",
        ).decodeToString()
        assertTrue(pdfEn.contains("OFFLINE MELODY NOTEBOOK"))
        assertTrue(pdfEn.contains("Written key: G major"))
        assertTrue(pdfEn.contains("Clarinet \\(Bb\\)") || pdfEn.contains("Clarinet (Bb)"))
        assertFalse(pdfEn.contains("CARNET M"))

        val pdfFr = ScorePdfGenerator.generate(
            melody = melody,
            instrument = Instruments.CLARINET_BB,
            tempoBpm = 108,
            title = "Air du matin",
            languageCode = "fr",
        ).decodeToString()
        assertTrue(pdfFr.contains("Sol majeur"))
        assertTrue(pdfFr.contains("Clarinette \\(Sib\\)") || pdfFr.contains("Clarinette (Sib)"))
    }
}
