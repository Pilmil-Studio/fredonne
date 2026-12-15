package fr.fredonne.core.music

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
