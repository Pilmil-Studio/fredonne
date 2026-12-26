package fr.fredonne.core.music

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PlaybackCursorTest {

    private fun note(step: Step, octave: Int = 4, duration: Fraction = Durations.QUARTER): Note =
        Note(Pitch(step, octave, 0), duration)

    private val cMajor = Key(Step.C, 0, Mode.MAJOR)
    private val gMajor = Key(Step.G, 0, Mode.MAJOR)

    @Test
    fun curseur4x4_calculeTempsDureeEtProgression() {
        val melody = Melody(
            key = cMajor,
            time = TimeSignature(4, 4),
            measures = listOf(
                Measure(listOf(note(Step.C, duration = Durations.HALF), note(Step.D), note(Step.E))),
                Measure(listOf(note(Step.F), Rest(Durations.QUARTER), note(Step.G, duration = Durations.HALF))),
            ),
        )

        // À 120 BPM : noire = 500 ms, blanche = 1000 ms, mesure 4/4 = 2000 ms, total = 4000 ms.
        val cursor = melody.playbackCursorAt(measureIndex = 0, eventIndex = 2, bpm = 120)!!
        assertEquals(1, cursor.measureNumber)
        assertEquals(2, cursor.totalMeasures)
        assertEquals(3, cursor.beatIndex) // après blanche (2 temps) + noire (1 temps) -> 4e temps (index 3)
        assertEquals(4, cursor.pulsesInMeasure)
        assertEquals(1500L, cursor.elapsedMs)
        assertEquals(500L, cursor.eventDurationMs)
        assertEquals(4000L, cursor.totalDurationMs)
        assertEquals(0.375f, cursor.progressAt(0L), 0.001f)
        assertEquals(0.4375f, cursor.progressAt(250L), 0.001f)
        assertEquals(1750L, cursor.elapsedAt(250L))
    }

    @Test
    fun mesureComposee6x8_compteDeuxPulsationsParMesure() {
        val melody = Melody(
            key = gMajor,
            time = TimeSignature(6, 8),
            measures = listOf(
                Measure(
                    listOf(
                        note(Step.G, duration = Durations.EIGHTH),
                        note(Step.A, duration = Durations.EIGHTH),
                        note(Step.B, duration = Durations.EIGHTH),
                        note(Step.C, 5, duration = Durations.EIGHTH),
                        note(Step.D, 5, duration = Durations.EIGHTH),
                        note(Step.E, 5, duration = Durations.EIGHTH),
                    ),
                ),
            ),
        )

        val firstHalf = melody.playbackCursorAt(measureIndex = 0, eventIndex = 2, bpm = 120)!!
        assertEquals(2, firstHalf.pulsesInMeasure)
        assertEquals(0, firstHalf.beatIndex)

        val secondHalf = melody.playbackCursorAt(measureIndex = 0, eventIndex = 3, bpm = 120)!!
        assertEquals(2, secondHalf.pulsesInMeasure)
        assertEquals(1, secondHalf.beatIndex)
    }

    @Test
    fun boucleActive_calculeTempsSurLaPlageDeLaBoucle() {
        val melody = Melody(
            key = cMajor,
            time = TimeSignature(4, 4),
            measures = listOf(
                Measure(listOf(note(Step.C, duration = Durations.WHOLE))),
                Measure(listOf(note(Step.D, duration = Durations.HALF), note(Step.E, duration = Durations.HALF))),
                Measure(listOf(note(Step.F, duration = Durations.WHOLE))),
            ),
        )

        // Boucle sur la mesure 1 (index 1..1) à 120 BPM : durée totale 2000 ms.
        val cursor = melody.playbackCursorAt(
            measureIndex = 1,
            eventIndex = 1,
            bpm = 120,
            rangeStartMeasure = 1,
            rangeEndMeasure = 1,
        )!!
        assertEquals(2, cursor.measureNumber)
        assertEquals(1000L, cursor.elapsedMs)
        assertEquals(2000L, cursor.totalDurationMs)
        assertEquals(0.5f, cursor.progressAt(0L), 0.001f)
    }

    @Test
    fun positionsHorsBornesOuMelodieVide_retournentNull() {
        val empty = Melody(cMajor, TimeSignature(4, 4), emptyList())
        assertNull(empty.playbackCursorAt(0, 0, 120))
        assertEquals(0L, empty.playbackDurationMs(120))

        val oneBar = Melody(cMajor, TimeSignature(4, 4), listOf(Measure(listOf(note(Step.C)))))
        assertNull(oneBar.playbackCursorAt(-1, 0, 120))
        assertNull(oneBar.playbackCursorAt(1, 0, 120))
        assertNull(oneBar.playbackCursorAt(0, 1, 120))
    }

    @Test
    fun formatageTempsEtBorneDureeMinimale() {
        assertEquals("0:00", formatPlaybackTime(-500L))
        assertEquals("0:00", formatPlaybackTime(0L))
        assertEquals("0:04", formatPlaybackTime(4_200L))
        assertEquals("1:05", formatPlaybackTime(65_000L))

        val veryShort = note(Step.C, duration = Durations.THIRTY_SECOND)
        assertTrue(eventDurationMs(veryShort, bpm = 300) >= 60L)
    }

    @Test
    fun contretemps_calculeBeatOffsetMsDansLaPulsation() {
        val melody = Melody(
            key = cMajor,
            time = TimeSignature(4, 4),
            measures = listOf(
                Measure(
                    listOf(
                        note(Step.C, duration = Durations.EIGHTH),
                        note(Step.D, duration = Durations.QUARTER),
                        note(Step.E, duration = Durations.EIGHTH),
                        note(Step.F, duration = Durations.HALF),
                    ),
                ),
            ),
        )
        // À 120 BPM : noire = 500 ms ; après une croche (250 ms), on est toujours sur le temps 0 avec beatOffsetMs = 250 ms.
        val cursor = melody.playbackCursorAt(measureIndex = 0, eventIndex = 1, bpm = 120)!!
        assertEquals(0, cursor.beatIndex)
        assertEquals(250L, cursor.beatOffsetMs)
    }
}
