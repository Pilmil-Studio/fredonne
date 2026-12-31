package fr.fredonne.core.music

/** Rôle pédagogique d'une étape dans une séance de répétition entrelacée. */
enum class PracticeStepKind {
    /** Premier passage lent et isolé sur une mesure difficile. */
    SLOW_ISOLATED,

    /** Retour sur une mesure déjà vue après travail d'une autre mesure (entrelacement). */
    INTERLEAVED_RETURN,

    /** Remontée progressive du tempo sur une mesure unique. */
    TEMPO_STEP,

    /** Enchaînement avec les mesures voisines pour replacer le trait dans son contexte. */
    CONTEXT_RUN,
}

/**
 * Étape élémentaire d'une séance de travail issue d'une analyse [PlayAlongReport].
 *
 * @property startMeasure Indice base 0 de la première mesure.
 * @property endMeasure Indice base 0 inclus de la dernière mesure.
 * @property speedFactor Facteur de tempo dans `0.25..2.0`.
 */
data class PracticeStep(
    val startMeasure: Int,
    val endMeasure: Int,
    val speedFactor: Double,
    val kind: PracticeStepKind,
) {
    /** Convertit l'étape en [PracticeLoop] prête pour le lecteur. */
    fun toLoop(): PracticeLoop = PracticeLoop(startMeasure, endMeasure, speedFactor)
}

/** Séquence ordonnée d'étapes de travail (entrelacée si plusieurs mesures sont fautives). */
data class PracticeSessionPlan(
    val steps: List<PracticeStep>,
    val targetMeasures: List<Int>,
    val isInterleaved: Boolean,
) {
    val isEmpty: Boolean get() = steps.isEmpty()
}

/**
 * Construit un plan de travail court, hors ligne et déterministe à partir d'un [PlayAlongReport] :
 * - si 1 seule mesure est fautive : rampe de tempo progressive (0,6× → 0,8× → 1,0×) puis contexte ;
 * - si 2 ou 3 mesures sont fautives : rotation entrelacée (A → B → A → B, sans répéter la même
 *   mesure deux fois d'affilée) suivie d'un enchaînement en contexte à 0,9× puis 1,0×.
 */
object PracticeSessionPlanner {
    private const val MAX_TARGET_MEASURES = 3
    private const val MAX_CONTEXT_SPAN = 4
    private const val SPEED_SLOW = 0.6
    private const val SPEED_MEDIUM = 0.8
    private const val SPEED_CONTEXT = 0.9
    private const val SPEED_FULL = 1.0

    fun plan(report: PlayAlongReport): PracticeSessionPlan {
        val maxMeasure = (report.measureCount - 1).coerceAtLeast(0)
        if (report.measureCount <= 0) {
            return PracticeSessionPlan(emptyList(), emptyList(), isInterleaved = false)
        }
        val targets = report.hardestMeasures
            .filter { it in 0..maxMeasure }
            .distinct()
            .take(MAX_TARGET_MEASURES)
        if (targets.isEmpty()) {
            return PracticeSessionPlan(emptyList(), emptyList(), isInterleaved = false)
        }

        val steps = ArrayList<PracticeStep>()
        if (targets.size == 1) {
            val m = targets.first()
            steps += PracticeStep(m, m, SPEED_SLOW, PracticeStepKind.SLOW_ISOLATED)
            steps += PracticeStep(m, m, SPEED_MEDIUM, PracticeStepKind.TEMPO_STEP)
            steps += PracticeStep(m, m, SPEED_FULL, PracticeStepKind.TEMPO_STEP)
            if (report.measureCount > 1) {
                val ctxStart = (m - 1).coerceAtLeast(0)
                val ctxEnd = (m + 1).coerceAtMost(maxMeasure)
                steps += PracticeStep(ctxStart, ctxEnd, SPEED_CONTEXT, PracticeStepKind.CONTEXT_RUN)
            }
            return PracticeSessionPlan(steps, targets, isInterleaved = false)
        }

        // Passage lent entrelacé : A -> B (-> C).
        for (m in targets) {
            steps += PracticeStep(m, m, SPEED_SLOW, PracticeStepKind.SLOW_ISOLATED)
        }
        // Retour entrelacé plus rapide : A -> B (-> C) (ne répète jamais la même mesure deux fois de suite).
        for (m in targets) {
            steps += PracticeStep(m, m, SPEED_MEDIUM, PracticeStepKind.INTERLEAVED_RETURN)
        }
        // Remise en contexte autour de la première mesure difficile ou de l'intervalle compact.
        val minT = targets.min()
        val maxT = targets.max()
        val (ctxStart, ctxEnd) = if (maxT - minT + 1 <= MAX_CONTEXT_SPAN) {
            minT to maxT
        } else {
            val anchor = targets.first()
            (anchor - 1).coerceAtLeast(0) to (anchor + 1).coerceAtMost(maxMeasure)
        }
        steps += PracticeStep(ctxStart, ctxEnd, SPEED_CONTEXT, PracticeStepKind.CONTEXT_RUN)
        steps += PracticeStep(ctxStart, ctxEnd, SPEED_FULL, PracticeStepKind.CONTEXT_RUN)
        return PracticeSessionPlan(steps, targets, isInterleaved = true)
    }
}
