package fr.fredonne.core.music

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class TwoVoicePdfTest {

    private val key = Key(Step.G, 0, Mode.MAJOR)
    private val time = TimeSignature(4, 4)

    private fun upper(count: Int) = Melody(key, time, List(count) { index ->
        Measure(List(4) { Note(Pitch(Step.D, 5), Durations.QUARTER, lyric = if (it == 0) "vers-$index" else null) })
    })

    private fun lower(count: Int) = Melody(key, time, List(count) { index ->
        if (index % 2 == 0) {
            Measure(List(4) { Note(Pitch(Step.G, 3), Durations.QUARTER) })
        } else {
            Measure(listOf(Note(Pitch(Step.B, 3), Durations.EIGHTH), Note(Pitch(Step.D, 4), Durations.EIGHTH), Rest(Durations.HALF), Rest(Durations.QUARTER)))
        }
    })

    private fun pageCount(pdf: String) = Regex("""/Count (\d+) """).find(pdf)!!.groupValues[1].toInt()

    @Test
    fun `PDF a deux voix est valide et garde toutes les mesures et les paroles de la voix 1`() {
        val pdf = ScorePdfGenerator.generate(upper(48), lowerVoice = lower(48)).decodeToString()
        assertTrue(pdf.startsWith("%PDF-1.4"))
        assertTrue(pdf.trimEnd().endsWith("%%EOF"))
        val lyrics = Regex("""\(vers-(\d+)\) Tj""").findAll(pdf).map { it.groupValues[1].toInt() }.toList()
        assertEquals((0 until 48).toList(), lyrics)
    }

    @Test
    fun `PDF a deux voix tient compte de la hauteur double des systemes`() {
        val single = pageCount(ScorePdfGenerator.generate(upper(48)).decodeToString())
        val double = pageCount(ScorePdfGenerator.generate(upper(48), lowerVoice = lower(48)).decodeToString())
        assertTrue(double > single, "$double pages contre $single")
    }

    @Test
    fun `PDF sans deuxieme voix est identique octet pour octet`() {
        val score = upper(20)
        assertContentEquals(ScorePdfGenerator.generate(score), ScorePdfGenerator.generate(score, lowerVoice = null))
        val two = ScorePdfGenerator.generate(score, lowerVoice = lower(20))
        assertTrue(two.size > ScorePdfGenerator.generate(score).size)
    }

    @Test
    fun `PDF a deux voix gere instrument transpositeur voix 2 plus courte et melodie vide`() {
        val clarinet = ScorePdfGenerator.generate(upper(6), Instruments.CLARINET_BB, lowerVoice = lower(3)).decodeToString()
        assertTrue(clarinet.startsWith("%PDF-1.4"))
        val longer = ScorePdfGenerator.generate(upper(2), lowerVoice = lower(5)).decodeToString()
        assertTrue(longer.startsWith("%PDF-1.4"))
        val empty = ScorePdfGenerator.generate(Melody(key, time, emptyList()), lowerVoice = Melody(key, time, emptyList()))
        assertTrue(empty.decodeToString().startsWith("%PDF-1.4"))
    }

    @Test
    fun `mise en page place la portee basse sous la haute sans chevauchement ni mesure perdue`() {
        val upperMeasures = upper(36).measures
        val rows = layoutPrintedSystems(
            upperMeasures, Clef.TREBLE, 7.8f, 450f, 728f,
            lowerMeasures = lower(36).measures, lowerClef = Clef.BASS,
        )
        assertEquals((0 until 36).toList(), rows.flatMap { it.measures }.map { it.index })
        for (row in rows) {
            val lowerTop = assertNotNull(row.lowerTop)
            assertTrue(lowerTop < row.labelY - 11f)
            assertTrue(lowerTop - 4f * 7.8f - 10f >= 116f)
        }
        for ((above, below) in rows.zipWithNext()) {
            if (!below.startsPage) assertTrue(assertNotNull(above.lowerTop) - 4f * 7.8f > below.numberY + 8f)
        }
        assertTrue(rows.any { it.startsPage })
    }

    @Test
    fun `mesure a deux voix prend la largeur de la plus large et remplit l autre`() {
        val dense = Measure(List(8) { Note(Pitch(Step.C, 4), Durations.EIGHTH) })
        val sparse = Measure(listOf(Rest(Durations.WHOLE)))
        val rows = layoutPrintedSystems(
            listOf(sparse), Clef.TREBLE, 7.8f, 450f, 728f,
            lowerMeasures = listOf(dense), lowerClef = Clef.TREBLE,
        )
        val spec = rows.single().measures.single()
        assertEquals(spec.lowerSlots.sum() + 12f, spec.width)
        assertTrue(spec.fill > 1f)
        assertEquals(1f, spec.lowerFill)
    }
}
