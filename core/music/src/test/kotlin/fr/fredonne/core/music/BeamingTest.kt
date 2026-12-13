package fr.fredonne.core.music

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BeamingTest {

    private val q = Durations.QUARTER
    private val e = Durations.EIGHTH
    private val s = Durations.SIXTEENTH

    private fun n(value: Fraction, tuplet: Tuplet? = null) = Note(Pitch(Step.G, 4), value, tuplet)
    private fun r(value: Fraction) = Rest(value)

    private fun groups(beats: Int, unit: Int, vararg measures: List<Event>): List<List<Int>> =
        Melody(Key(Step.C, 0, Mode.MAJOR), TimeSignature(beats, unit), measures.map { Measure(it) })
            .beamGroups(0)
            .map { group -> group.map { it.eventIndex } }

    @Test
    fun `en mesure simple les croches se groupent par temps`() {
        assertEquals(
            listOf(listOf(0, 1), listOf(2, 3, 4, 5)),
            groups(4, 4, listOf(n(e), n(e), n(s), n(s), n(s), n(s), n(Durations.HALF))),
        )
    }

    @Test
    fun `en mesure composee les croches se groupent par trois`() {
        assertEquals(listOf(listOf(0, 1, 2), listOf(3, 4, 5)), groups(6, 8, List(6) { n(e) }))
        assertEquals(listOf(listOf(0, 1, 2)), groups(3, 8, List(3) { n(e) }))
    }

    @Test
    fun `un metre irregulier rattache la derniere croche au dernier groupe`() {
        assertEquals(listOf(listOf(0, 1), listOf(2, 3, 4)), groups(5, 8, List(5) { n(e) }))
        assertEquals(listOf(listOf(0, 1), listOf(2, 3), listOf(4, 5, 6)), groups(7, 8, List(7) { n(e) }))
    }

    @Test
    fun `silences noires et notes isolees coupent les ligatures`() {
        assertEquals(emptyList(), groups(4, 4, listOf(n(e), r(e), n(e), r(e), n(q), n(e), r(e))))
        assertEquals(
            listOf(listOf(2, 3)),
            groups(2, 4, listOf(r(e), n(e), n(e), n(e))),
        )
    }

    @Test
    fun `triolet de croches et levee restent dans leur temps`() {
        val triplet = Tuplet(3, 2)
        assertEquals(listOf(listOf(0, 1, 2)), groups(2, 4, List(3) { n(e, triplet) } + n(q)))
        // Levée de trois croches : la première termine un temps, les deux autres forment le dernier.
        assertEquals(listOf(listOf(1, 2)), groups(4, 4, List(3) { n(e) }, listOf(n(Durations.WHOLE))))
    }

    @Test
    fun `crochets et ligatures partielles suivent la valeur ecrite`() {
        assertEquals(1, flagCount(Durations.dotted(e)))
        assertEquals(2, flagCount(s))
        assertEquals(3, flagCount(Durations.THIRTY_SECOND))
        val melody = Melody(
            Key(Step.C, 0, Mode.MAJOR),
            TimeSignature(2, 4),
            listOf(Measure(listOf(n(Durations.dotted(e)), n(s), n(s), n(Durations.dotted(e))))),
        )
        val (first, second) = melody.beamGroups(0)
        assertFalse(first.last().hookForward)
        assertTrue(second.first().hookForward)
    }

    @Test
    fun `barres et hampes suivent les abscisses reelles`() {
        assertTrue(beamStemUp(listOf(-4, 1)))
        assertFalse(beamStemUp(listOf(-2, 2)))
        val notes = listOf(BeamedNote(0, 1, true), BeamedNote(1, 2, false))
        val layout = layoutBeam(notes, listOf(10f, 40f), listOf(0f, 30f), true, 8f, 22f, 1f)
        // Pente limitée à un interligne et hampes jamais plus courtes que la longueur demandée.
        assertEquals(listOf(44f, 52f), layout.stemEndYs)
        assertEquals(2, layout.segments.size)
        assertEquals(9.5f, layout.segments[0].startX)
        assertEquals(40.5f, layout.segments[0].endX)
        assertEquals(32f, layout.segments[1].startX)
    }
}
