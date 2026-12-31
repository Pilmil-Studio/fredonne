package fr.fredonne.core.music

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PracticeSessionPlannerTest {

    private fun cleanNote(measure: Int, midi: Int = 60): NoteResult =
        NoteResult(measure, midi, PlayAlongVerdict.JUSTE, centsError = 2.0, onsetErrorMs = 0L, onTime = true)

    private fun wrongNote(measure: Int, midi: Int = 60, cents: Double = 45.0): NoteResult =
        NoteResult(measure, midi, PlayAlongVerdict.FAUSSE, centsError = cents, onsetErrorMs = 0L, onTime = true)

    @Test
    fun `aucune erreur produit un plan vide`() {
        val report = PlayAlongReport(listOf(cleanNote(0), cleanNote(1)), measureCount = 2)
        val plan = PracticeSessionPlanner.plan(report)
        assertTrue(plan.isEmpty)
        assertTrue(plan.steps.isEmpty())
        assertFalse(plan.isInterleaved)
    }

    @Test
    fun `une seule mesure fautive produit une rampe progressive et un contexte`() {
        val report = PlayAlongReport(
            listOf(cleanNote(0), wrongNote(1), cleanNote(2), cleanNote(3)),
            measureCount = 4,
        )
        val plan = PracticeSessionPlanner.plan(report)
        assertFalse(plan.isInterleaved)
        assertEquals(listOf(1), plan.targetMeasures)
        assertEquals(4, plan.steps.size)
        assertEquals(PracticeLoop(1, 1, 0.6), plan.steps[0].toLoop())
        assertEquals(PracticeLoop(1, 1, 0.8), plan.steps[1].toLoop())
        assertEquals(PracticeLoop(1, 1, 1.0), plan.steps[2].toLoop())
        assertEquals(PracticeLoop(0, 2, 0.9), plan.steps[3].toLoop())
        assertEquals(PracticeStepKind.CONTEXT_RUN, plan.steps[3].kind)
    }

    @Test
    fun `deux mesures fautives alternent sans repetition consecutive`() {
        val report = PlayAlongReport(
            listOf(wrongNote(2), wrongNote(2), wrongNote(0), cleanNote(1), cleanNote(3)),
            measureCount = 4,
        )
        val plan = PracticeSessionPlanner.plan(report)
        assertTrue(plan.isInterleaved)
        assertEquals(listOf(2, 0), plan.targetMeasures)
        val isolated = plan.steps.filter { it.kind != PracticeStepKind.CONTEXT_RUN }
        assertEquals(4, isolated.size)
        for (i in 1 until isolated.size) {
            assertTrue(isolated[i].startMeasure != isolated[i - 1].startMeasure)
        }
        assertEquals(0.6, isolated[0].speedFactor)
        assertEquals(0.6, isolated[1].speedFactor)
        assertEquals(0.8, isolated[2].speedFactor)
        assertEquals(0.8, isolated[3].speedFactor)
        assertEquals(PracticeStepKind.INTERLEAVED_RETURN, isolated[2].kind)
        // Contexte compact 0..2
        assertEquals(PracticeLoop(0, 2, 0.9), plan.steps[4].toLoop())
        assertEquals(PracticeLoop(0, 2, 1.0), plan.steps[5].toLoop())
    }

    @Test
    fun `quatre mesures fautives sont plafonnees aux trois principales et le contexte reste borne`() {
        val report = PlayAlongReport(
            listOf(
                wrongNote(0), wrongNote(0), wrongNote(0),
                wrongNote(2), wrongNote(2),
                wrongNote(7),
                wrongNote(5),
            ),
            measureCount = 8,
        )
        val plan = PracticeSessionPlanner.plan(report)
        assertTrue(plan.isInterleaved)
        assertEquals(listOf(0, 2, 5), plan.targetMeasures)
        // Écart 0..5 > 4 : le contexte s'ancre autour de la mesure 0 -> 0..1.
        val context = plan.steps.last()
        assertEquals(PracticeStepKind.CONTEXT_RUN, context.kind)
        assertEquals(0, context.startMeasure)
        assertEquals(1, context.endMeasure)
    }

    @Test
    fun `derive globale d accordage detectee sans masquer le score brut`() {
        // 4 notes toutes décalées d'environ -40 cents : intervalles justes mais trop bas.
        val report = PlayAlongReport(
            notes = listOf(
                wrongNote(0, 60, -40.0),
                wrongNote(0, 62, -38.0),
                wrongNote(1, 64, -42.0),
                wrongNote(1, 65, -40.0),
            ),
            measureCount = 2,
            pitchToleranceCents = 35.0,
        )
        assertEquals(0.0, report.justPercent, 1e-9)
        assertEquals(0, report.justCount)
        assertTrue(report.hasSystematicTuningDrift)
        assertTrue(abs(assertNotNull(report.medianCentsOffset) + 40.0) < 1e-6)
        assertEquals(4, report.driftCorrectedJustCount)
    }

    @Test
    fun `moins de trois notes jouees ne declenche pas de derive globale`() {
        val report = PlayAlongReport(
            notes = listOf(wrongNote(0, 60, -40.0), wrongNote(0, 62, -40.0)),
            measureCount = 1,
        )
        assertNull(report.medianCentsOffset)
        assertFalse(report.hasSystematicTuningDrift)
    }

    private fun noteWithCents(measure: Int, cents: Double, tolerance: Double = 35.0): NoteResult {
        val verdict = if (abs(cents) <= tolerance) PlayAlongVerdict.JUSTE else PlayAlongVerdict.FAUSSE
        return NoteResult(measure, 60, verdict, centsError = cents, onsetErrorMs = 0L, onTime = true)
    }

    @Test
    fun `erreur aleatoire centree ou trop grande ne declenche pas de derive globale`() {
        val scattered = PlayAlongReport(
            notes = listOf(
                wrongNote(0, 60, -50.0),
                wrongNote(0, 62, 50.0),
                wrongNote(1, 64, -50.0),
                wrongNote(1, 65, 50.0),
            ),
            measureCount = 2,
        )
        assertFalse(scattered.hasSystematicTuningDrift)

        val tooFar = PlayAlongReport(
            notes = listOf(
                wrongNote(0, 60, -100.0),
                wrongNote(0, 62, -100.0),
                wrongNote(1, 64, -100.0),
            ),
            measureCount = 2,
        )
        assertFalse(tooFar.hasSystematicTuningDrift)

        // Contre-exemples de revue : médiane < 35 cents (+20) ou écarts résiduels incohérents (-100, +40, +150).
        val belowThreshold = PlayAlongReport(
            notes = listOf(
                noteWithCents(0, 20.0),
                noteWithCents(0, 20.0),
                noteWithCents(0, 40.0),
            ),
            measureCount = 1,
        )
        assertFalse(belowThreshold.hasSystematicTuningDrift)

        val incoherentResiduals = PlayAlongReport(
            notes = listOf(
                noteWithCents(0, -100.0),
                noteWithCents(0, 40.0),
                noteWithCents(0, 150.0),
            ),
            measureCount = 1,
        )
        assertFalse(incoherentResiduals.hasSystematicTuningDrift)

        // Décalage uniforme exactement à +35 cents : déjà compté 100 % juste, aucun gain de score.
        val uniformAtTolerance = PlayAlongReport(
            notes = listOf(
                noteWithCents(0, 35.0),
                noteWithCents(0, 35.0),
                noteWithCents(0, 35.0),
            ),
            measureCount = 1,
        )
        assertEquals(3, uniformAtTolerance.justCount)
        assertFalse(uniformAtTolerance.hasSystematicTuningDrift)

        // Bornes ±35 cents avec gain réel et cohérence >= 75 %.
        val plusBoundary = PlayAlongReport(
            notes = listOf(
                noteWithCents(0, 32.0),
                noteWithCents(0, 35.0),
                noteWithCents(0, 38.0),
            ),
            measureCount = 1,
        )
        assertTrue(plusBoundary.hasSystematicTuningDrift)

        val minusBoundary = PlayAlongReport(
            notes = listOf(
                noteWithCents(0, -32.0),
                noteWithCents(0, -35.0),
                noteWithCents(0, -38.0),
            ),
            measureCount = 1,
        )
        assertTrue(minusBoundary.hasSystematicTuningDrift)
    }

    @Test
    fun `rapport avec indices de mesure hors bornes ignore les entrees invalides sans planter`() {
        val invalidReport = PlayAlongReport(
            notes = listOf(
                wrongNote(-1, 60, 45.0),
                wrongNote(99, 62, 45.0),
                wrongNote(1, 64, 45.0),
            ),
            measureCount = 3,
        )
        assertEquals(listOf(1), invalidReport.hardestMeasures)
        val plan = PracticeSessionPlanner.plan(invalidReport)
        assertEquals(listOf(1), plan.targetMeasures)
        assertTrue(PlayAlongReport(listOf(wrongNote(0)), measureCount = 0).hardestMeasures.isEmpty())
    }
}
