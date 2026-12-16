package fr.fredonne.core.music

import kotlin.test.Test
import kotlin.test.assertEquals

class TranspositionRegressionTest {
    private data class Reference(
        val ids: List<String>,
        val pitches: List<Pitch>,
        val tonic: Step,
        val tonicAlter: Int,
        val fifthsMajor: Int,
        val fifthsMinor: Int,
        val transpose: Triple<Int, Int, Int>? = null,
    )

    private data class Rhythm(
        val time: TimeSignature,
        val measures: List<List<Figure>>,
    )

    private data class Figure(
        val pitchIndex: Int?,
        val written: Fraction,
        val type: String,
        val units: Int,
        val dotted: Boolean = false,
        val tuplet: Tuplet? = null,
    )

    private val writtenPitches = listOf(Pitch(Step.B, 3), Pitch(Step.C, 4), Pitch(Step.F, 4, 1))

    // Sons réels pour Si3, Do4 et Fa♯4 écrits. Triplet XML : diatonique, chromatique, octave.
    private val references = listOf(
        Reference(
            listOf(
                "flute", "oboe", "trombone", "violin", "harp_celtic", "harp_pedal",
                "voice_soprano", "voice_alto", "voice_tenor", "voice_bass",
            ),
            writtenPitches, Step.G, 0, 1, -2,
        ),
        Reference(
            listOf("clarinet_bb", "sax_soprano", "trumpet_bb"),
            listOf(Pitch(Step.A, 3), Pitch(Step.B, 3, -1), Pitch(Step.E, 4)),
            Step.F, 0, -1, -4, Triple(-1, -2, 0),
        ),
        Reference(
            listOf("sax_alto"),
            listOf(Pitch(Step.D, 3), Pitch(Step.E, 3, -1), Pitch(Step.A, 3)),
            Step.B, -1, -2, -5, Triple(-5, -9, 0),
        ),
        Reference(
            listOf("sax_tenor"),
            listOf(Pitch(Step.A, 2), Pitch(Step.B, 2, -1), Pitch(Step.E, 3)),
            Step.F, 0, -1, -4, Triple(-1, -2, -1),
        ),
        Reference(
            listOf("sax_baritone"),
            listOf(Pitch(Step.D, 2), Pitch(Step.E, 2, -1), Pitch(Step.A, 2)),
            Step.B, -1, -2, -5, Triple(-5, -9, -1),
        ),
        Reference(
            listOf("horn_f"),
            listOf(Pitch(Step.E, 3), Pitch(Step.F, 3), Pitch(Step.B, 3)),
            Step.C, 0, 0, -3, Triple(-4, -7, 0),
        ),
        Reference(
            listOf("guitar", "bass_electric", "contrabass"),
            listOf(Pitch(Step.B, 2), Pitch(Step.C, 3), Pitch(Step.F, 3, 1)),
            Step.G, 0, 1, -2, Triple(0, 0, -1),
        ),
    )

    // Durées attendues dans un fichier à 120 divisions par noire.
    private val triple = Tuplet(3, 2)
    private val major = Rhythm(
        TimeSignature(3, 4),
        listOf(
            listOf(
                Figure(0, Fraction.of(3, 8), "quarter", 180, dotted = true),
                Figure(null, Fraction.of(3, 8), "quarter", 180, dotted = true),
            ),
            listOf(
                Figure(1, Fraction.of(1, 8), "eighth", 40, tuplet = triple),
                Figure(null, Fraction.of(1, 8), "eighth", 40, tuplet = triple),
                Figure(2, Fraction.of(1, 8), "eighth", 40, tuplet = triple),
                Figure(0, Fraction.of(1, 2), "half", 240),
            ),
        ),
    )
    private val minor = Rhythm(
        TimeSignature(6, 8),
        listOf(
            listOf(
                Figure(2, Fraction.of(1, 16), "16th", 30),
                Figure(1, Fraction.of(1, 16), "16th", 30),
                Figure(null, Fraction.of(1, 8), "eighth", 60),
                Figure(0, Fraction.of(1, 2), "half", 240),
            ),
        ),
    )

    @Test
    fun `tous les instruments retrouvent les hauteurs écrites et réelles de référence`() {
        assertEquals(Instruments.ALL.map { it.id }.sorted(), references.flatMap { it.ids }.sorted())
        for (reference in references) for (id in reference.ids) {
            val instrument = Instruments.ALL.single { it.id == id }
            for ((written, sounding) in writtenPitches.zip(reference.pitches)) {
                assertEquals(sounding, instrument.toSounding(written), "$id, son réel de $written")
                assertEquals(written, instrument.toWritten(sounding), "$id, écrit pour $sounding")
            }
        }
    }

    @Test
    fun `MusicXML en sons réels et écrits conserve le corpus pour chaque instrument`() {
        for (reference in references) for (id in reference.ids) {
            val instrument = Instruments.ALL.single { it.id == id }
            for ((mode, rhythm) in listOf(Mode.MAJOR to major, Mode.MINOR to minor)) {
                val label = "$id, $mode"
                val soundingKey = Key(reference.tonic, reference.tonicAlter, mode)
                val sounding = melody(soundingKey, rhythm, reference.pitches)
                val soundingFifths = if (mode == Mode.MAJOR) reference.fifthsMajor else reference.fifthsMinor
                val writtenFifths = if (mode == Mode.MAJOR) 1 else -2

                val concertXml = MusicXmlCodec.export(sounding)
                assertScore(concertXml, reference.pitches, soundingFifths, mode, rhythm, "$label, ton réel")
                assertEquals(null, tag(concertXml, "transpose"), label)
                assertEquals(sounding to null, MusicXmlCodec.import(concertXml), label)

                val writtenXml = MusicXmlCodec.export(sounding, instrument)
                assertScore(writtenXml, writtenPitches, writtenFifths, mode, rhythm, "$label, ton écrit")
                assertEquals(id, tag(writtenXml, "instrument-name"), label)
                assertEquals(if (id == "voice_tenor") "-1" else null, tag(writtenXml, "clef-octave-change"), label)
                assertEquals(reference.transpose, readTranspose(writtenXml), label)
                assertEquals(sounding to instrument, MusicXmlCodec.import(writtenXml), label)

                // Sans l'identifiant Fredonne, seules les données de transposition XML décident des sons réels.
                val anonymousXml = writtenXml.replace(Regex("<instrument-name>[^<]*</instrument-name>"), "")
                assertEquals(sounding, MusicXmlCodec.import(anonymousXml).first, "$label, transposition XML seule")
            }
        }
    }

    private fun melody(key: Key, rhythm: Rhythm, pitches: List<Pitch>): Melody =
        Melody(key, rhythm.time, rhythm.measures.map { figures ->
            Measure(figures.map { figure ->
                val pitchIndex = figure.pitchIndex
                if (pitchIndex == null) Rest(figure.written, figure.tuplet)
                else Note(pitches[pitchIndex], figure.written, figure.tuplet)
            })
        })

    private fun assertScore(
        xml: String,
        pitches: List<Pitch>,
        fifths: Int,
        mode: Mode,
        rhythm: Rhythm,
        label: String,
    ) {
        assertEquals(fifths.toString(), tag(xml, "fifths"), label)
        assertEquals(mode.name.lowercase(), tag(xml, "mode"), label)
        assertEquals(rhythm.time.beats.toString(), tag(xml, "beats"), label)
        assertEquals(rhythm.time.unit.toString(), tag(xml, "beat-type"), label)
        assertEquals("120", tag(xml, "divisions"), label)

        val measures = blocks(xml, "measure")
        assertEquals(rhythm.measures.size, measures.size, label)
        for ((measureIndex, measure) in measures.withIndex()) {
            val notes = blocks(measure, "note")
            val figures = rhythm.measures[measureIndex]
            assertEquals(figures.size, notes.size, "$label, mesure ${measureIndex + 1}")
            for ((noteIndex, figure) in figures.withIndex()) {
                val note = notes[noteIndex]
                val context = "$label, mesure ${measureIndex + 1}, événement ${noteIndex + 1}"
                val pitch = figure.pitchIndex?.let { pitches[it] }
                assertEquals(pitch == null, "<rest/>" in note, context)
                assertEquals(pitch?.step?.name, tag(note, "step"), context)
                assertEquals(pitch?.octave, tag(note, "octave")?.toInt(), context)
                assertEquals(pitch?.alter ?: 0, tag(note, "alter")?.toInt() ?: 0, context)
                assertEquals(figure.units.toString(), tag(note, "duration"), context)
                assertEquals(figure.type, tag(note, "type"), context)
                assertEquals(figure.dotted, "<dot/>" in note, context)
                assertEquals(figure.tuplet?.actual, tag(note, "actual-notes")?.toInt(), context)
                assertEquals(figure.tuplet?.normal, tag(note, "normal-notes")?.toInt(), context)
            }
        }
    }

    private fun readTranspose(xml: String): Triple<Int, Int, Int>? =
        blocks(xml, "transpose").singleOrNull()?.let { transpose ->
            Triple(
                tag(transpose, "diatonic")!!.toInt(),
                tag(transpose, "chromatic")!!.toInt(),
                tag(transpose, "octave-change")?.toInt() ?: 0,
            )
        }

    private fun tag(xml: String, name: String): String? = blocks(xml, name).singleOrNull()?.trim()

    private fun blocks(xml: String, name: String): List<String> =
        Regex("""<$name(?:\s[^>]*)?>([\s\S]*?)</$name>""").findAll(xml).map { it.groupValues[1] }.toList()
}
