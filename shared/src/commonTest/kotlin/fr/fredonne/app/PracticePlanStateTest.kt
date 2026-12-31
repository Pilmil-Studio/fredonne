package fr.fredonne.app

import fr.fredonne.core.music.NoteResult
import fr.fredonne.core.music.PlayAlongReport
import fr.fredonne.core.music.PlayAlongVerdict
import fr.fredonne.core.music.PracticeSessionPlanner
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PracticePlanStateTest {

    @Test
    fun `start step et clear mettent a jour boucle et vitesse`() {
        val base = EditorState(melody = EditorState.sampleMelody())
        val last = base.melody.measures.lastIndex
        assertTrue(last >= 1)
        val report = PlayAlongReport(
            notes = listOf(
                NoteResult(0, 60, PlayAlongVerdict.FAUSSE, -40.0, 0L, true),
                NoteResult(0, 62, PlayAlongVerdict.FAUSSE, -39.0, 0L, true),
                NoteResult(last, 64, PlayAlongVerdict.FAUSSE, -41.0, 0L, true),
            ),
            measureCount = base.melody.measures.size,
        )
        val plan = PracticeSessionPlanner.plan(report)
        assertTrue(plan.isInterleaved)

        val started = base.startPracticePlan(plan)
        assertNotNull(started.activePracticePlan)
        assertEquals(0, started.activePracticeStepIndex)
        assertTrue(started.loopEnabled)
        assertEquals(0, started.loopStartMeasure)
        assertEquals(0, started.loopEndMeasure)
        assertEquals(0.6, started.playbackSpeed)

        val step1 = started.stepPracticePlan(1)
        assertEquals(1, step1.activePracticeStepIndex)
        assertEquals(last, step1.loopStartMeasure)
        assertEquals(last, step1.loopEndMeasure)
        assertEquals(0.6, step1.playbackSpeed)

        val back = step1.stepPracticePlan(-5)
        assertEquals(0, back.activePracticeStepIndex)

        val cleared = step1.clearPracticePlan()
        assertNull(cleared.activePracticePlan)
        assertEquals(0, cleared.activePracticeStepIndex)
    }

    @Test
    fun `plan vide laisse l etat inchange`() {
        val base = EditorState(melody = EditorState.sampleMelody())
        val emptyPlan = PracticeSessionPlanner.plan(PlayAlongReport(emptyList(), base.melody.measures.size))
        val unchanged = base.startPracticePlan(emptyPlan)
        assertNull(unchanged.activePracticePlan)
        assertFalse(unchanged.loopEnabled)
    }
}
