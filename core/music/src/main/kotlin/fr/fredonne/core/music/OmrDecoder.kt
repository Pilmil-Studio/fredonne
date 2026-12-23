package fr.fredonne.core.music

import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min

/** Résultat du décodage OMR d'une ou plusieurs portées. */
data class OmrDecodedResult(
    val melody: Melody,
    val clef: Clef,
    val invalidMeasures: Set<Int>,
    val issues: List<Issue>,
)

/**
 * Décodeur déterministe des jetons visuels-sémantiques produits par le modèle OMR (CRNN + CTC).
 *
 * L'ordre du vocabulaire [VOCAB] est aligné 1:1 avec `tools/omr/omr_vocab.py`.
 */
object OmrDecoder {

    const val BLANK_TOKEN = "<blank>"
    const val BLANK_ID = 0

    private val DURATION_MAP: Map<String, Fraction> = linkedMapOf(
        "whole" to Durations.WHOLE,
        "half." to Durations.dotted(Durations.HALF),
        "half" to Durations.HALF,
        "quarter." to Durations.dotted(Durations.QUARTER),
        "quarter" to Durations.QUARTER,
        "eighth." to Durations.dotted(Durations.EIGHTH),
        "eighth" to Durations.EIGHTH,
        "16th" to Durations.SIXTEENTH,
    )

    /** Durées en 64es de ronde, pour le bonus rythmique de [decodeCtcBeamSearch] (aligné sur `omr_vocab.py`). */
    private val DURATION_UNITS: Map<String, Int> = mapOf(
        "whole" to 64,
        "half." to 48,
        "half" to 32,
        "quarter." to 24,
        "quarter" to 16,
        "eighth." to 12,
        "eighth" to 8,
        "16th" to 4,
    )

    private const val CTC_LOG_CUTOFF = -12.0
    private const val RHYTHM_BONUS = 1.0
    private const val RHYTHM_PENALTY = 0.5

    private class BeamState(var pb: Double, var pnb: Double)

    private class ScoredBeam(val prefix: List<Int>, val score: Double)

    private val REST_KEYS = listOf("whole", "half", "quarter.", "quarter", "eighth.", "eighth", "16th")

    val VOCAB: List<String> = buildList {
        add(BLANK_TOKEN)
        add("clef:G2")
        add("clef:F4")
        for (fifths in -5..5) {
            if (fifths != 0) {
                val sign = if (fifths > 0) "+" else ""
                add("key:$sign$fifths")
            }
        }
        add("time:2/4")
        add("time:3/4")
        add("time:4/4")
        add("time:6/8")
        add("barline")
        add("vis_acc:#")
        add("vis_acc:b")
        add("vis_acc:n")
        for (step in -6..14) {
            add("staff_step:$step")
        }
        for (dur in DURATION_MAP.keys) {
            add("dur:$dur")
        }
        for (rest in REST_KEYS) {
            add("rest:$rest")
        }
    }

    /** Décodage CTC glouton à partir des logits aplatis `(timeSteps * vocabSize)`. */
    fun decodeCtcGreedy(logits: FloatArray, timeSteps: Int, vocabSize: Int = VOCAB.size): List<String> {
        if (timeSteps <= 0 || vocabSize <= 0 || logits.size < timeSteps * vocabSize) return emptyList()
        val result = mutableListOf<String>()
        var prevId = -1
        for (t in 0 until timeSteps) {
            val base = t * vocabSize
            var bestId = 0
            var bestVal = logits[base]
            for (c in 1 until vocabSize) {
                val v = logits[base + c]
                if (v > bestVal) {
                    bestVal = v
                    bestId = c
                }
            }
            if (bestId != BLANK_ID && bestId != prevId && bestId in VOCAB.indices) {
                result.add(VOCAB[bestId])
            }
            prevId = bestId
        }
        return result
    }

    /**
     * Décodage CTC par recherche en faisceau de préfixes (largeur [beamWidth]) à partir des logits aplatis.
     *
     * Contraintes syntaxiques légères : `vis_acc:*` doit être suivi de `staff_step:*` et `staff_step:*`
     * de `dur:*` (les extensions qui les violent sont élaguées). Le score d'un préfixe est sa log-probabilité
     * CTC plus un bonus rythmique : à chaque `barline`, `+1` si la mesure (notes précédées d'un `staff_step`,
     * et silences) remplit exactement le chiffrage courant (4/4 par défaut), `-0,5` si elle est non vide mais
     * incomplète ou trop longue. Aligné sur `ctc_beam_search_decode` de `tools/omr/omr_vocab.py`.
     */
    fun decodeCtcBeamSearch(
        logits: FloatArray,
        timeSteps: Int,
        vocabSize: Int = VOCAB.size,
        beamWidth: Int = 6,
    ): List<String> {
        if (timeSteps <= 0 || vocabSize <= 0 || beamWidth <= 0 || logits.size < timeSteps * vocabSize) {
            return emptyList()
        }
        val neg = Double.NEGATIVE_INFINITY
        val limit = min(vocabSize, VOCAB.size)
        var beams: List<ScoredBeam> = listOf(ScoredBeam(emptyList(), 0.0))
        var states: Map<List<Int>, BeamState> = mapOf(emptyList<Int>() to BeamState(0.0, neg))
        val lp = DoubleArray(vocabSize)

        for (t in 0 until timeSteps) {
            val base = t * vocabSize
            var maxV = logits[base].toDouble()
            for (c in 1 until vocabSize) maxV = max(maxV, logits[base + c].toDouble())
            var sum = 0.0
            for (c in 0 until vocabSize) sum += exp(logits[base + c].toDouble() - maxV)
            val logZ = maxV + ln(sum)
            for (c in 0 until vocabSize) lp[c] = logits[base + c].toDouble() - logZ

            val next = LinkedHashMap<List<Int>, BeamState>()
            fun stateOf(prefix: List<Int>): BeamState = next.getOrPut(prefix) { BeamState(neg, neg) }

            for (beam in beams) {
                val prefix = beam.prefix
                val st = states.getValue(prefix)
                val total = logAdd(st.pb, st.pnb)
                val cur = stateOf(prefix)
                cur.pb = logAdd(cur.pb, total + lp[BLANK_ID])
                val last = prefix.lastOrNull()
                for (c in 1 until limit) {
                    if (lp[c] < CTC_LOG_CUTOFF) continue
                    if (c == last) {
                        cur.pnb = logAdd(cur.pnb, st.pnb + lp[c])
                        if (ctcAllowed(last, c)) {
                            val ext = stateOf(prefix + c)
                            ext.pnb = logAdd(ext.pnb, st.pb + lp[c])
                        }
                    } else if (ctcAllowed(last, c)) {
                        val ext = stateOf(prefix + c)
                        ext.pnb = logAdd(ext.pnb, total + lp[c])
                    }
                }
            }

            beams = next.entries
                .map { ScoredBeam(it.key, logAdd(it.value.pb, it.value.pnb) + rhythmBonus(it.key)) }
                .sortedWith { a, b ->
                    val byScore = b.score.compareTo(a.score)
                    if (byScore != 0) byScore else compareIdLists(a.prefix, b.prefix)
                }
                .take(beamWidth)
            states = next
        }
        return beams.firstOrNull()?.prefix?.map { VOCAB[it] } ?: emptyList()
    }

    private fun logAdd(a: Double, b: Double): Double {
        if (a == Double.NEGATIVE_INFINITY) return b
        if (b == Double.NEGATIVE_INFINITY) return a
        val m = max(a, b)
        return m + ln(exp(a - m) + exp(b - m))
    }

    private fun compareIdLists(a: List<Int>, b: List<Int>): Int {
        val n = min(a.size, b.size)
        for (i in 0 until n) {
            if (a[i] != b[i]) return a[i].compareTo(b[i])
        }
        return a.size.compareTo(b.size)
    }

    private fun ctcAllowed(last: Int?, next: Int): Boolean {
        if (last == null) return true
        val lastTok = VOCAB[last]
        val nextTok = VOCAB[next]
        return when {
            lastTok.startsWith("vis_acc:") -> nextTok.startsWith("staff_step:")
            lastTok.startsWith("staff_step:") -> nextTok.startsWith("dur:")
            else -> true
        }
    }

    private fun rhythmBonus(prefix: List<Int>): Double {
        var expected = 64
        var acc = 0
        var bonus = 0.0
        var afterStep = false
        for (id in prefix) {
            val tok = VOCAB[id]
            when {
                tok.startsWith("time:") -> {
                    val parts = tok.removePrefix("time:").split("/")
                    val b = parts.getOrNull(0)?.toIntOrNull()
                    val u = parts.getOrNull(1)?.toIntOrNull()
                    if (b != null && u != null && u > 0) expected = b * 64 / u
                    afterStep = false
                }
                tok == "barline" -> {
                    if (acc > 0) bonus += if (acc == expected) RHYTHM_BONUS else -RHYTHM_PENALTY
                    acc = 0
                    afterStep = false
                }
                tok.startsWith("staff_step:") -> afterStep = true
                tok.startsWith("dur:") -> {
                    if (afterStep) acc += DURATION_UNITS[tok.removePrefix("dur:")] ?: 0
                    afterStep = false
                }
                tok.startsWith("rest:") -> {
                    acc += DURATION_UNITS[tok.removePrefix("rest:")] ?: 0
                    afterStep = false
                }
            }
        }
        return bonus
    }

    /** Convertit une séquence de jetons OMR d'une portée en [OmrDecodedResult]. */
    fun decodeTokens(tokens: List<String>): OmrDecodedResult {
        var clef = Clef.TREBLE
        var fifths = 0
        var timeSig = TimeSignature(4, 4)

        val measures = mutableListOf<Measure>()
        var currentEvents = mutableListOf<Event>()
        var activeAccidentals = mutableMapOf<Int, Int>()
        var key = Key.fromFifths(fifths, Mode.MAJOR)
        var pendingAcc: Int? = null
        var pendingStep: Int? = null

        fun flushMeasure() {
            if (currentEvents.isNotEmpty()) {
                measures.add(Measure(currentEvents.toList()))
                currentEvents = mutableListOf()
            }
            activeAccidentals = mutableMapOf()
            pendingAcc = null
            pendingStep = null
        }

        for (tok in tokens) {
            when {
                tok == BLANK_TOKEN -> Unit
                tok == "clef:G2" -> clef = Clef.TREBLE
                tok == "clef:F4" -> clef = Clef.BASS
                tok.startsWith("key:") -> {
                    val parsed = tok.removePrefix("key:").toIntOrNull()
                    if (parsed != null) {
                        fifths = parsed.coerceIn(-7, 7)
                        key = Key.fromFifths(fifths, Mode.MAJOR)
                    }
                }
                tok.startsWith("time:") -> {
                    val parts = tok.removePrefix("time:").split("/")
                    if (parts.size == 2) {
                        val b = parts[0].toIntOrNull()
                        val u = parts[1].toIntOrNull()
                        if (b != null && b > 0 && u in setOf(1, 2, 4, 8, 16, 32, 64)) {
                            timeSig = TimeSignature(b, u!!)
                        }
                    }
                }
                tok == "barline" -> flushMeasure()
                tok == "vis_acc:#" -> pendingAcc = 1
                tok == "vis_acc:b" -> pendingAcc = -1
                tok == "vis_acc:n" -> pendingAcc = 0
                tok.startsWith("staff_step:") -> {
                    pendingStep = tok.removePrefix("staff_step:").toIntOrNull()
                }
                tok.startsWith("dur:") -> {
                    val dur = DURATION_MAP[tok.removePrefix("dur:")]
                    val stepOffset = pendingStep
                    if (dur != null && stepOffset != null) {
                        val diatonic = clef.bottomLinePitch.diatonic + stepOffset
                        val natural = Pitch.natural(diatonic)
                        val alter = if (pendingAcc != null) {
                            activeAccidentals[diatonic] = pendingAcc!!
                            pendingAcc!!
                        } else {
                            activeAccidentals[diatonic] ?: key.diatonicAlter(natural.step)
                        }
                        currentEvents.add(Note(Pitch(natural.step, natural.octave, alter), dur))
                    }
                    pendingAcc = null
                    pendingStep = null
                }
                tok.startsWith("rest:") -> {
                    val dur = DURATION_MAP[tok.removePrefix("rest:")]
                    if (dur != null) {
                        currentEvents.add(Rest(dur))
                    }
                    pendingAcc = null
                    pendingStep = null
                }
            }
        }
        if (currentEvents.isNotEmpty()) {
            flushMeasure()
        }

        val melody = Melody(key = key, time = timeSig, measures = measures)
        val issues = Verifier.check(melody)
        val invalidMeasures = issues
            .filter { it is MeasureTooShort || it is MeasureTooLong }
            .map { it.measure }
            .toSet()
        return OmrDecodedResult(
            melody = melody,
            clef = clef,
            invalidMeasures = invalidMeasures,
            issues = issues,
        )
    }

    /**
     * Fusionne les jetons de plusieurs portées détectées de haut en bas sur une page entière.
     *
     * L'en-tête initial (clé, armure, chiffrage) est conservé depuis la première portée ;
     * les répétitions d'en-tête en début des systèmes suivants sont ignorées.
     */
    fun mergeStaffTokens(stavesTokens: List<List<String>>): OmrDecodedResult {
        val merged = mutableListOf<String>()
        for ((index, staffToks) in stavesTokens.withIndex()) {
            if (index == 0) {
                merged.addAll(staffToks)
            } else {
                var headerPhase = true
                for (tok in staffToks) {
                    if (headerPhase && (tok.startsWith("clef:") || tok.startsWith("key:") || tok.startsWith("time:"))) {
                        continue
                    }
                    headerPhase = false
                    merged.add(tok)
                }
            }
        }
        return decodeTokens(merged)
    }
}
