package fr.fredonne.core.music

import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals

class HumBenchmarkTest {
    private data class Segment(val midi: Int?, val croches: Int)

    private val phrase = listOf(Segment(60, 2), Segment(62, 1), Segment(64, 1), Segment(67, 4))

    @Test
    fun melodieEtRythmes() = mesurer("temoin", phrase)

    @Test
    fun vibrato() = mesurer("vibrato", phrase, vibratoCents = 25.0)

    @Test
    fun melodieBruitee() = mesurer("bruit_fond", phrase, bruit = 0.06)

    @Test
    fun sautsOctave() = mesurer(
        "octave",
        listOf(Segment(57, 2), Segment(69, 2), Segment(57, 2), Segment(69, 2)),
    )

    @Test
    fun repriseApresSilence() = mesurer(
        "pause",
        listOf(Segment(60, 2), Segment(null, 2), Segment(60, 2), Segment(64, 2)),
    )

    @Test
    fun silenceSeul() = mesurer("silence", listOf(Segment(null, 8)), statut = MelodyTranscriptionStatus.EMPTY)

    @Test
    fun bruitSeul() = mesurer(
        "bruit_seul",
        listOf(Segment(null, 8)),
        bruit = 0.3,
        statut = MelodyTranscriptionStatus.UNRELIABLE,
    )

    private fun mesurer(
        nom: String,
        source: List<Segment>,
        vibratoCents: Double = 0.0,
        bruit: Double = 0.0,
        statut: MelodyTranscriptionStatus = MelodyTranscriptionStatus.RELIABLE,
    ) {
        // Une mesure entière évite de confondre pause chantée et remplissage final.
        require(source.sumOf { it.croches } == 8)
        val resultat = AudioMelodyTranscriber().transcribePcmWithStatus(
            pcm = synthetiser(source, vibratoCents, bruit),
            bpm = 120,
            grid = Fraction.of(1, 8),
        )
        val attendus = if (statut == MelodyTranscriptionStatus.RELIABLE) source else emptyList()
        val evenements = resultat.melody.measures.flatMap { it.events }
        val hauteurs = attendus.mapNotNull { it.midi }
        val notes = evenements.filterIsInstance<Note>().map { it.pitch.midi }
        val durees = attendus.map { Fraction.of(it.croches, 8) }
        val rythmes = evenements.map { it.length }
        val bilan = "HUM_PCM cas=$nom statut=${resultat.status} notes=${notes.size} " +
            "hauteurs=${score(hauteurs, notes)} durees=${score(durees, rythmes)} " +
            "trames_voisees=${resultat.voicedFrameCount} trames_actives=${resultat.activeFrameCount}"
        println(bilan)
        assertEquals(statut, resultat.status, bilan)
        assertEquals(attendus.map { it.midi }, evenements.map { (it as? Note)?.pitch?.midi }, bilan)
        assertEquals(durees, rythmes, bilan)
    }

    // Correspondances au même rang, ajouts et omissions compris dans le dénominateur.
    private fun <T> score(attendus: List<T>, obtenus: List<T>): String {
        val total = maxOf(attendus.size, obtenus.size)
        if (total == 0) return "sans_objet"
        val exacts = attendus.zip(obtenus).count { (a, b) -> a == b }
        return "$exacts/$total"
    }

    private fun synthetiser(source: List<Segment>, vibratoCents: Double, bruit: Double): FloatArray {
        val taux = 16_000
        val parCroche = taux / 4 // 120 BPM
        val pcm = FloatArray(source.sumOf { it.croches } * parCroche)
        var graine = 1234567
        var position = 0
        for (segment in source) {
            val hz = segment.midi?.let { 440.0 * 2.0.pow((it - 69) / 12.0) } ?: 0.0
            var phase = 0.0
            repeat(segment.croches * parCroche) { i ->
                val cents = vibratoCents * sin(2 * PI * 5 * i / taux)
                val voix = 0.55 * sin(phase) + 0.15 * sin(2 * phase)
                phase += 2 * PI * hz * 2.0.pow(cents / 1200.0) / taux
                graine = (graine * 1103515245 + 12345) and 0x7fffffff
                pcm[position++] = (voix + bruit * (2.0 * graine / Int.MAX_VALUE - 1)).toFloat()
            }
        }
        return pcm
    }
}
