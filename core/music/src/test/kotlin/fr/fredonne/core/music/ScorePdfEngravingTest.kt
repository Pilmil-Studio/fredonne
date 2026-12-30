package fr.fredonne.core.music

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ScorePdfEngravingTest {

    @Test
    fun `accords au-dessus de la portee sans collision avec numeros ni respiration`() {
        val melody = Melody(
            Key(Step.D, 0, Mode.MAJOR),
            TimeSignature(4, 4),
            listOf(
                Measure(
                    listOf(
                        Note(Pitch(Step.A, 5), Durations.QUARTER, chordSymbol = "Dmaj7", breathMark = true, lyric = "jour", dynamic = DynamicMark.MF),
                        Note(Pitch(Step.B, 5), Durations.QUARTER, chordSymbol = "F#m7b5", lyric = "claire"),
                        Note(Pitch(Step.C, 6, 1), Durations.QUARTER, chordSymbol = "G7/B"),
                        Note(Pitch(Step.D, 6), Durations.QUARTER, chordSymbol = "A7sus4"),
                    ),
                ),
            ),
        )
        val systems = layoutPrintedSystems(melody.measures, Clef.TREBLE, 7.8f, 450f, 728f, capoFret = 2)
        val sys = systems.single()
        assertTrue(sys.hasChords)
        assertTrue(sys.numberY > sys.chordY)
        assertTrue(sys.chordY > sys.breathY)
        assertTrue(sys.breathY > sys.top)
        assertTrue(sys.labelY - 11f > sys.dynamicY)

        val pdfText = ScorePdfGenerator.generate(
            melody,
            options = PdfOptions(PdfPaperSize.LETTER, PdfStaffScale.LARGE),
            capoFret = 2,
        ).decodeToString()
        assertTrue(pdfText.contains("/MediaBox [0 0 612 792]"))
        assertTrue(pdfText.contains("Capo : case 2"))
        // Accord Dmaj7 avec capo 2 -> Cmaj7
        assertTrue(pdfText.contains("(Cmaj7) Tj"))
    }

    @Test
    fun `apercu PDF partage la pagination et numerote les pages multiples`() {
        val measures = List(48) { idx ->
            Measure(listOf(Note(Pitch(Step.G, 4), Durations.WHOLE, lyric = "m$idx")))
        }
        val melody = Melody(Key(Step.C, 0, Mode.MAJOR), TimeSignature(4, 4), measures)
        val preview = computePdfPreview(melody, options = PdfOptions(PdfPaperSize.A4, PdfStaffScale.NORMAL))
        val pdfText = ScorePdfGenerator.generate(melody, options = PdfOptions(PdfPaperSize.A4, PdfStaffScale.NORMAL)).decodeToString()
        val pdfCount = Regex("""/Count (\d+) """).find(pdfText)!!.groupValues[1].toInt()
        assertEquals(pdfCount, preview.size)
        assertTrue(preview.size >= 2)
        assertTrue(pdfText.contains("(Page 1 / ${preview.size}) Tj"))
        assertTrue(preview.last().showFooterQrZone)
        assertTrue(!preview.first().showFooterQrZone)
    }
}
