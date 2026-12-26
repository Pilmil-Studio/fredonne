package fr.fredonne.core.music

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class ScaleCheckAndChordTest {

    private val cMajor = Key(Step.C, 0, Mode.MAJOR)
    private val gMajor = Key(Step.G, 0, Mode.MAJOR)
    private val aMinor = Key(Step.A, 0, Mode.MINOR)

    @Test
    fun outOfScale_detectsNoteInMajorAndRespectsIgnore() {
        val melody = Melody(
            key = gMajor,
            time = TimeSignature(4, 4),
            measures = listOf(
                Measure(
                    listOf(
                        Note(Pitch(Step.G, 4), Durations.QUARTER),
                        Note(Pitch(Step.F, 4, 0), Durations.QUARTER), // Fa♮ hors Sol maj
                        Note(Pitch(Step.G, 4), Durations.HALF),
                    ),
                ),
            ),
        )
        val alerts = Verifier.check(melody, checkScale = true).filterIsInstance<OutOfScaleNote>()
        assertEquals(1, alerts.size)
        assertEquals(1, alerts[0].eventIndex)
        assertTrue(alerts[0].suggestions.any { it.midi == Pitch(Step.F, 4, 1).midi })

        // « Ignorer » sur cette note précise
        val ignoredNote = melody.copy(
            measures = listOf(
                Measure(
                    melody.measures[0].events.mapIndexed { idx, e ->
                        if (idx == 1 && e is Note) e.copy(keepAccidental = true) else e
                    },
                ),
            ),
        )
        assertTrue(Verifier.check(ignoredNote, checkScale = true).filterIsInstance<OutOfScaleNote>().isEmpty())

        // « Garder tous les Fa♮ » dans le morceau
        assertTrue(
            Verifier.check(
                melody,
                checkScale = true,
                ignoredPitchClasses = setOf(Pitch(Step.F, 4, 0).midi.mod(12)),
            ).filterIsInstance<OutOfScaleNote>().isEmpty(),
        )
    }

    @Test
    fun outOfScale_toleratesHarmonicAndMelodicMinor() {
        val melody = Melody(
            key = aMinor,
            time = TimeSignature(4, 4),
            measures = listOf(
                Measure(
                    listOf(
                        Note(Pitch(Step.E, 4), Durations.QUARTER),
                        Note(Pitch(Step.F, 4, 1), Durations.QUARTER), // 6e degré mélodique
                        Note(Pitch(Step.G, 4, 1), Durations.QUARTER), // sensible harmonique
                        Note(Pitch(Step.A, 4), Durations.QUARTER),
                    ),
                ),
            ),
        )
        assertTrue(Verifier.check(melody, checkScale = true).filterIsInstance<OutOfScaleNote>().isEmpty())
    }

    @Test
    fun outOfScale_notDuplicatedOnLeverOrPedalHarp() {
        val melody = Melody(
            key = cMajor,
            time = TimeSignature(4, 4),
            measures = listOf(
                Measure(
                    listOf(
                        Note(Pitch(Step.F, 4, 1), Durations.QUARTER),
                        Note(Pitch(Step.G, 4), Durations.QUARTER),
                        Note(Pitch(Step.A, 4), Durations.QUARTER),
                        Note(Pitch(Step.C, 4), Durations.QUARTER),
                    ),
                ),
            ),
        )
        val celtic = Verifier.check(melody, Instruments.HARP_CELTIC, checkScale = true)
        assertTrue(celtic.none { it is OutOfScaleNote })
        assertTrue(celtic.any { it is LeverChangeRequired })

        val pedal = Verifier.check(melody, Instruments.HARP_PEDAL, checkScale = true)
        assertTrue(pedal.none { it is OutOfScaleNote })
        assertTrue(pedal.any { it is PedalChangeRequired })
    }

    @Test
    fun outOfScale_suggestsBetterKeyWhenMultipleNotesMatchIt() {
        // Mélodie écrite en Sol majeur mais étiquetée Do majeur
        val melody = Melody(
            key = cMajor,
            time = TimeSignature(4, 4),
            measures = listOf(
                Measure(
                    listOf(
                        Note(Pitch(Step.G, 4), Durations.QUARTER),
                        Note(Pitch(Step.F, 4, 1), Durations.QUARTER),
                        Note(Pitch(Step.D, 5), Durations.QUARTER),
                        Note(Pitch(Step.F, 4, 1), Durations.QUARTER),
                    ),
                ),
            ),
        )
        val alerts = Verifier.check(melody, checkScale = true).filterIsInstance<OutOfScaleNote>()
        assertEquals(2, alerts.size)
        assertNotNull(alerts[0].suggestedKey)
    }

    @Test
    fun enharmonicSwapAndChordTransposition() {
        assertEquals(Pitch(Step.G, 4, -1), Pitch(Step.F, 4, 1).enharmonicSwap())
        assertEquals(Pitch(Step.F, 4, 1), Pitch(Step.G, 4, -1).enharmonicSwap())
        assertEquals("D7/F#", transposeChordSymbol("C7/E", Interval.MAJOR_SECOND))
        assertEquals("Am7", transposeChordSymbol("Gm7", Interval.MAJOR_SECOND))
        assertEquals("Fine", transposeChordSymbol("Fine", Interval.MAJOR_SECOND))
        assertEquals(null, chordSymbolToMidiTriad("Fine"))
        assertEquals(listOf(48, 52, 55), chordSymbolToMidiTriad("C", rootOctave = 3))
        assertEquals(listOf(48, 52, 55), chordSymbolToMidiTriad("CM7", rootOctave = 3))
        assertEquals(listOf(48, 51, 55), chordSymbolToMidiTriad("Cm7", rootOctave = 3))
        assertEquals(listOf(48, 51, 55), chordSymbolToMidiTriad("CMin7", rootOctave = 3))
    }

    @Test
    fun scaleSuggestionsStayWithinMidiBounds() {
        val bMajor = Key(Step.B, 0, Mode.MAJOR)
        val melody = Melody(
            key = bMajor,
            time = TimeSignature(4, 4),
            measures = listOf(
                Measure(
                    listOf(
                        Note(Pitch(Step.C, -1), Durations.HALF), // MIDI 0 hors Si majeur
                        Note(Pitch(Step.G, 9), Durations.HALF),  // MIDI 127 hors Si majeur
                    ),
                ),
            ),
        )
        val alerts = Verifier.check(melody, checkScale = true).filterIsInstance<OutOfScaleNote>()
        assertTrue(alerts.isNotEmpty())
        for (alert in alerts) {
            assertTrue(alert.suggestions.all { it.midi in 0..127 }, "Suggestion hors bornes MIDI : ${alert.suggestions}")
        }
    }

    @Test
    fun musicXmlExportOrdersBarStyleBeforeEndingAndRepeat() {
        val melody = Melody(
            key = cMajor,
            time = TimeSignature(4, 4),
            measures = listOf(
                Measure(
                    events = listOf(Note(Pitch(Step.C, 4), Durations.WHOLE)),
                    repeatEnd = true,
                    voltaEnding = 1,
                ),
            ),
        )
        val xml = MusicXmlCodec.export(melody, title = "Ordre Barline")
        val leftBarline = xml.substringAfter("""<barline location="left">""").substringBefore("</barline>")
        assertTrue(leftBarline.contains("""<ending number="1" type="start"/>"""), leftBarline)

        val rightBarline = xml.substringAfter("""<barline location="right">""").substringBefore("</barline>")
        val styleIdx = rightBarline.indexOf("<bar-style>light-heavy</bar-style>")
        val endingIdx = rightBarline.indexOf("""<ending number="1" type="stop"/>""")
        val repeatIdx = rightBarline.indexOf("""<repeat direction="backward"/>""")
        assertTrue(styleIdx in 0 until endingIdx && endingIdx < repeatIdx, rightBarline)
    }

    @Test
    fun musicXmlRoundTripPreservesExpressionAndRepeats() {
        val melody = Melody(
            key = cMajor,
            time = TimeSignature(4, 4),
            measures = listOf(
                Measure(
                    events = listOf(
                        Note(
                            pitch = Pitch(Step.C, 4),
                            written = Durations.QUARTER,
                            tieStart = true,
                            slurStart = true,
                            articulation = Articulation.ACCENT,
                            dynamic = DynamicMark.F,
                            chordSymbol = "C",
                        ),
                        Note(
                            pitch = Pitch(Step.C, 4),
                            written = Durations.QUARTER,
                            slurEnd = true,
                            articulation = Articulation.STACCATO,
                        ),
                        Note(
                            pitch = Pitch(Step.E, 4),
                            written = Durations.HALF,
                            articulation = Articulation.TENUTO,
                        ),
                    ),
                    repeatStart = true,
                    repeatEnd = true,
                    voltaEnding = 1,
                    rehearsalMark = "A",
                ),
            ),
        )
        val xml = MusicXmlCodec.export(melody, title = "Test Expression")
        val (decoded, _) = MusicXmlCodec.import(xml)
        val m = decoded.measures.single()
        assertTrue(m.repeatStart)
        assertTrue(m.repeatEnd)
        assertEquals(1, m.voltaEnding)
        assertEquals("A", m.rehearsalMark)
        val n0 = m.events[0] as Note
        assertTrue(n0.tieStart)
        assertTrue(n0.slurStart)
        assertEquals(Articulation.ACCENT, n0.articulation)
        assertEquals(DynamicMark.F, n0.dynamic)
        assertEquals("C", n0.chordSymbol)
        val n1 = m.events[1] as Note
        assertTrue(n1.slurEnd)
        assertEquals(Articulation.STACCATO, n1.articulation)
        assertFalse(n1.tieStart)
    }

    @Test
    fun pdfSupportsDottedWholeOptionsAndEnsembleBook() {
        val dottedWhole = Melody(
            key = cMajor,
            time = TimeSignature(3, 2),
            measures = listOf(
                Measure(listOf(Note(Pitch(Step.C, 4), Durations.dotted(Durations.WHOLE)))),
            ),
        )
        val pdf = ScorePdfGenerator.generate(
            melody = dottedWhole,
            title = "Ronde pointée",
            options = PdfOptions(PdfPaperSize.LETTER, PdfStaffScale.LARGE),
        )
        val text = pdf.decodeToString()
        assertTrue(text.startsWith("%PDF-1.4"))
        assertTrue(text.contains("/MediaBox [0 0 612 792]"))

        val parts = ensembleParts(dottedWhole, listOf(Instruments.FLUTE, Instruments.CLARINET_BB))
        val book = ScorePdfGenerator.generateEnsembleBook(
            title = "Ensemble Test",
            parts = parts.map { it to it.melody },
        )
        assertTrue(book.decodeToString().contains("/Count ${parts.size}"))
    }
}
