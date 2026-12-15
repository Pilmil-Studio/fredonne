package fr.fredonne.core.music

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class OmrDecoderTest {

    @Test
    fun vocabMatchesSpecAndStartsWithBlank() {
        assertEquals(OmrDecoder.BLANK_TOKEN, OmrDecoder.VOCAB[0])
        assertEquals(57, OmrDecoder.VOCAB.size)
        assertEquals(57, OmrDecoder.VOCAB.toSet().size)
    }

    @Test
    fun ctcGreedyDecodeMergesRepeatsAndDropsBlank() {
        val v = OmrDecoder.VOCAB.size
        val clefIdx = OmrDecoder.VOCAB.indexOf("clef:G2")
        val timeIdx = OmrDecoder.VOCAB.indexOf("time:4/4")
        val frames = listOf(0, clefIdx, clefIdx, 0, clefIdx, timeIdx, 0)
        val logits = FloatArray(frames.size * v) { -10f }
        frames.forEachIndexed { t, id -> logits[t * v + id] = 5f }

        val decoded = OmrDecoder.decodeCtcGreedy(logits, frames.size, v)
        assertEquals(listOf("clef:G2", "clef:G2", "time:4/4"), decoded)
    }

    @Test
    fun decodesKeySignatureAndMeasureAccidentals() {
        val tokens = listOf(
            "clef:G2",
            "key:+1",
            "time:2/4",
            "staff_step:1", "dur:quarter",     // F4 -> F#4 (armure)
            "vis_acc:n", "staff_step:1", "dur:quarter", // F4 bécarre -> F4
            "barline",
            "staff_step:1", "dur:half",        // F4 -> redevient F#4 après barre de mesure
            "barline",
        )
        val res = OmrDecoder.decodeTokens(tokens)
        assertEquals(Clef.TREBLE, res.clef)
        assertEquals(1, res.melody.key.fifths)
        assertEquals(TimeSignature(2, 4), res.melody.time)
        assertTrue(res.invalidMeasures.isEmpty())

        val m0 = res.melody.measures[0].events.filterIsInstance<Note>()
        assertEquals(Pitch(Step.F, 4, 1), m0[0].pitch)
        assertEquals(Pitch(Step.F, 4, 0), m0[1].pitch)

        val m1 = res.melody.measures[1].events.filterIsInstance<Note>()
        assertEquals(Pitch(Step.F, 4, 1), m1[0].pitch)
    }

    @Test
    fun mergesMultipleStavesAndFlagsRhythmErrors() {
        val staff1 = listOf(
            "clef:F4", "key:-2", "time:3/4",
            "staff_step:0", "dur:half.", "barline",
        )
        val staff2 = listOf(
            "clef:F4", "key:-2", "time:3/4",
            "staff_step:2", "dur:quarter", "barline", // mesure incomplète (1/4 au lieu de 3/4)
        )
        val merged = OmrDecoder.mergeStaffTokens(listOf(staff1, staff2))
        assertEquals(Clef.BASS, merged.clef)
        assertEquals(-2, merged.melody.key.fifths)
        assertEquals(2, merged.melody.measures.size)
        assertEquals(setOf(1), merged.invalidMeasures)
    }

    @Test
    fun ctcBeamSearchPrefersCompleteMeasureOverGreedy() {
        val v = OmrDecoder.VOCAB.size
        fun id(tok: String) = OmrDecoder.VOCAB.indexOf(tok)
        val frames = listOf(
            mapOf("time:4/4" to 5f),
            mapOf("staff_step:0" to 5f),
            mapOf("dur:half" to 5f),
            mapOf("staff_step:2" to 5f),
            mapOf("dur:quarter" to 2f, "dur:half" to 1.8f), // ambigu : le glouton choisit la noire
            mapOf("barline" to 5f),
        )
        val logits = FloatArray(frames.size * v) { -10f }
        frames.forEachIndexed { t, scores -> scores.forEach { (tok, value) -> logits[t * v + id(tok)] = value } }

        val greedy = OmrDecoder.decodeCtcGreedy(logits, frames.size, v)
        val beam = OmrDecoder.decodeCtcBeamSearch(logits, frames.size, v)

        assertEquals("dur:quarter", greedy[4])
        assertEquals(
            listOf("time:4/4", "staff_step:0", "dur:half", "staff_step:2", "dur:half", "barline"),
            beam,
        )
        assertTrue(OmrDecoder.decodeTokens(greedy).invalidMeasures.isNotEmpty())
        assertTrue(OmrDecoder.decodeTokens(beam).invalidMeasures.isEmpty())
    }

    @Test
    fun ctcBeamSearchPrunesSyntaxViolations() {
        val v = OmrDecoder.VOCAB.size
        val logits = FloatArray(2 * v) { -10f }
        logits[OmrDecoder.VOCAB.indexOf("vis_acc:#")] = 5f
        logits[v + OmrDecoder.VOCAB.indexOf("dur:quarter")] = 5f
        logits[v + OmrDecoder.BLANK_ID] = 4.9f

        assertEquals(listOf("vis_acc:#"), OmrDecoder.decodeCtcBeamSearch(logits, 2, v))
        assertEquals(emptyList<String>(), OmrDecoder.decodeCtcBeamSearch(FloatArray(0), 0, v))
    }
}
