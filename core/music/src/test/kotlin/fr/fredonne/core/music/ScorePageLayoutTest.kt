package fr.fredonne.core.music

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ScorePageLayoutTest {
    private fun layout(measures: List<Measure>) =
        layoutPrintedSystems(measures, Clef.TREBLE, 7.8f, 450f, 728f)

    @Test
    fun lesParolesElargissentLaMesureSansPerdreDeNotes() {
        val note = Note(Pitch(Step.G, 4), Durations.EIGHTH, lyric = "printemps")
        val measure = Measure(List(8) { note })
        val rows = layout(List(5) { measure })
        assertEquals(5, rows.size)
        val spec = rows.first().measures.single()
        assertEquals(8, spec.slots.size)
        assertTrue(spec.slots.all { it > lyricWidth("printemps") })
        assertEquals((0..4).toList(), rows.flatMap { it.measures }.map { it.index })
    }

    @Test
    fun lesRegistresExtremesLaissentLaPlaceAuTexteEtAuPiedDePage() {
        val measure = Measure(listOf(
            Note(Pitch(Step.C, 2), Durations.HALF, lyric = "grave"),
            Note(Pitch(Step.C, 7), Durations.HALF, lyric = "aigu"),
        ))
        val rows = layout(List(36) { measure })
        assertTrue(rows.any { it.startsPage })
        for (row in rows) {
            assertTrue(row.numberY < 728f)
            assertTrue(row.labelY - 20f >= 116f)
            assertTrue(row.top - row.labelY > 4f * 7.8f + 16f * 3.9f)
        }
        for ((above, below) in rows.zipWithNext()) {
            if (!below.startsPage) assertTrue(above.labelY - 11f > below.numberY + 8f)
        }
    }

    @Test
    fun laPaginationConserveLesMesuresEtLeursParoles() {
        val measures = List(48) { index ->
            Measure(listOf(Note(Pitch(Step.A, 4), Durations.WHOLE, lyric = "vers-$index")))
        }
        val score = Melody(Key(Step.D, 0, Mode.MAJOR), TimeSignature(4, 4), measures)
        val pdf = ScorePdfGenerator.generate(score).decodeToString()
        val lyrics = Regex("""\(vers-(\d+)\) Tj""").findAll(pdf).map { it.groupValues[1].toInt() }.toList()
        assertEquals(measures.indices.toList(), lyrics)
        assertTrue(pdf.contains("/Count 2 "))
    }
}
