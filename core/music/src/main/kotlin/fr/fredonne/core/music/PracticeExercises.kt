package fr.fredonne.core.music

/**
 * Exercices courts d'échauffement et de lecture, 100 % hors ligne et originaux.
 */
data class PracticeExercise(
    val id: String,
    val titleFr: String,
    val titleEn: String,
    val subtitleFr: String,
    val subtitleEn: String,
    val recommendedBpm: Int,
    val recommendedInstrumentId: String? = null,
    val melody: Melody,
)

object PracticeExercises {

    private fun n(step: Step, oct: Int, len: Fraction, alter: Int = 0, chord: String? = null): Note =
        Note(Pitch(step, oct, alter), len, chordSymbol = chord)

    fun all(): List<PracticeExercise> = listOf(
        majorScale(),
        minorHarmonicScale(),
        majorArpeggio(),
        brokenThirds(),
        dottedRhythm(),
        ternarySixEight(),
        bassClefWarmup(),
        windsLongTones(),
    )

    private fun majorScale(): PracticeExercise {
        val q = Durations.QUARTER
        val h = Durations.HALF
        return PracticeExercise(
            id = "ex_major_scale",
            titleFr = "Gamme de Do majeur",
            titleEn = "C major scale",
            subtitleFr = "Aller-retour régulier · 4/4",
            subtitleEn = "Even up and down · 4/4",
            recommendedBpm = 88,
            melody = Melody(
                key = Key(Step.C, 0, Mode.MAJOR),
                time = TimeSignature(4, 4),
                measures = listOf(
                    Measure(listOf(n(Step.C, 4, q, chord = "C"), n(Step.D, 4, q), n(Step.E, 4, q), n(Step.F, 4, q))),
                    Measure(listOf(n(Step.G, 4, q, chord = "G"), n(Step.A, 4, q), n(Step.B, 4, q), n(Step.C, 5, q))),
                    Measure(listOf(n(Step.C, 5, q, chord = "C"), n(Step.B, 4, q), n(Step.A, 4, q), n(Step.G, 4, q))),
                    Measure(listOf(n(Step.F, 4, q, chord = "F"), n(Step.E, 4, q), n(Step.D, 4, q), n(Step.C, 4, q))),
                ),
            ),
        )
    }

    private fun minorHarmonicScale(): PracticeExercise {
        val q = Durations.QUARTER
        return PracticeExercise(
            id = "ex_minor_harm",
            titleFr = "La mineur harmonique",
            titleEn = "A harmonic minor",
            subtitleFr = "Sensible Sol♯ · 4/4",
            subtitleEn = "Leading tone G# · 4/4",
            recommendedBpm = 84,
            melody = Melody(
                key = Key(Step.A, 0, Mode.MINOR),
                time = TimeSignature(4, 4),
                measures = listOf(
                    Measure(listOf(n(Step.A, 4, q, chord = "Am"), n(Step.B, 4, q), n(Step.C, 5, q), n(Step.D, 5, q))),
                    Measure(listOf(n(Step.E, 5, q, chord = "E7"), n(Step.F, 5, q), n(Step.G, 5, q, alter = 1), n(Step.A, 5, q))),
                    Measure(listOf(n(Step.A, 5, q, chord = "Am"), n(Step.G, 5, q, alter = 1), n(Step.F, 5, q), n(Step.E, 5, q))),
                    Measure(listOf(n(Step.D, 5, q, chord = "Dm"), n(Step.C, 5, q), n(Step.B, 4, q), n(Step.A, 4, q))),
                ),
            ),
        )
    }

    private fun majorArpeggio(): PracticeExercise {
        val q = Durations.QUARTER
        val h = Durations.HALF
        return PracticeExercise(
            id = "ex_arpeggio",
            titleFr = "Arpèges I – IV – V – I",
            titleEn = "I – IV – V – I arpeggios",
            subtitleFr = "Justesse des tierces et quintes",
            subtitleEn = "Thirds and fifths intonation",
            recommendedBpm = 80,
            melody = Melody(
                key = Key(Step.F, 0, Mode.MAJOR),
                time = TimeSignature(4, 4),
                measures = listOf(
                    Measure(listOf(n(Step.F, 4, q, chord = "F"), n(Step.A, 4, q), n(Step.C, 5, q), n(Step.A, 4, q))),
                    Measure(listOf(n(Step.B, 4, q, alter = -1, chord = "Bb"), n(Step.D, 5, q), n(Step.F, 5, q), n(Step.D, 5, q))),
                    Measure(listOf(n(Step.C, 5, q, chord = "C7"), n(Step.E, 4, q), n(Step.G, 4, q), n(Step.B, 4, q, alter = -1))),
                    Measure(listOf(n(Step.A, 4, q, chord = "F"), n(Step.F, 4, q), n(Step.F, 4, h))),
                ),
            ),
        )
    }

    private fun brokenThirds(): PracticeExercise {
        val e = Durations.EIGHTH
        val h = Durations.HALF
        return PracticeExercise(
            id = "ex_thirds",
            titleFr = "Tierces brisées",
            titleEn = "Broken thirds",
            subtitleFr = "Souplesse et égalité des croches",
            subtitleEn = "Even eighth-note agility",
            recommendedBpm = 76,
            melody = Melody(
                key = Key(Step.G, 0, Mode.MAJOR),
                time = TimeSignature(4, 4),
                measures = listOf(
                    Measure(
                        listOf(
                            n(Step.G, 4, e, chord = "G"), n(Step.B, 4, e), n(Step.A, 4, e), n(Step.C, 5, e),
                            n(Step.B, 4, e), n(Step.D, 5, e), n(Step.C, 5, e), n(Step.E, 5, e),
                        ),
                    ),
                    Measure(
                        listOf(
                            n(Step.D, 5, e, chord = "D7"), n(Step.B, 4, e), n(Step.C, 5, e), n(Step.A, 4, e),
                            n(Step.B, 4, e), n(Step.G, 4, e), n(Step.A, 4, e), n(Step.F, 4, e, alter = 1),
                        ),
                    ),
                    Measure(listOf(n(Step.G, 4, h, chord = "G"), Rest(h))),
                ),
            ),
        )
    }

    private fun dottedRhythm(): PracticeExercise {
        val dq = Durations.dotted(Durations.QUARTER)
        val e = Durations.EIGHTH
        val q = Durations.QUARTER
        val h = Durations.HALF
        return PracticeExercise(
            id = "ex_dotted",
            titleFr = "Rythmes pointés",
            titleEn = "Dotted rhythms",
            subtitleFr = "Noire pointée – croche · 4/4",
            subtitleEn = "Dotted quarter – eighth · 4/4",
            recommendedBpm = 92,
            melody = Melody(
                key = Key(Step.C, 0, Mode.MAJOR),
                time = TimeSignature(4, 4),
                measures = listOf(
                    Measure(listOf(n(Step.C, 4, dq), n(Step.D, 4, e), n(Step.E, 4, dq), n(Step.F, 4, e))),
                    Measure(listOf(n(Step.G, 4, dq), n(Step.F, 4, e), n(Step.E, 4, q), n(Step.D, 4, q))),
                    Measure(listOf(n(Step.C, 4, h), Rest(h))),
                ),
            ),
        )
    }

    private fun ternarySixEight(): PracticeExercise {
        val e = Durations.EIGHTH
        val dq = Durations.dotted(Durations.QUARTER)
        return PracticeExercise(
            id = "ex_6_8",
            titleFr = "Balancement en 6/8",
            titleEn = "6/8 compound feel",
            subtitleFr = "Deux temps ternaires par mesure",
            subtitleEn = "Two compound beats per bar",
            recommendedBpm = 108,
            melody = Melody(
                key = Key(Step.D, 0, Mode.MAJOR),
                time = TimeSignature(6, 8),
                measures = listOf(
                    Measure(listOf(n(Step.D, 4, e), n(Step.E, 4, e), n(Step.F, 4, e, alter = 1), n(Step.G, 4, e), n(Step.A, 4, e), n(Step.F, 4, e, alter = 1))),
                    Measure(listOf(n(Step.B, 4, e), n(Step.A, 4, e), n(Step.G, 4, e), n(Step.F, 4, e, alter = 1), n(Step.E, 4, e), n(Step.D, 4, e))),
                    Measure(listOf(n(Step.E, 4, dq), n(Step.A, 4, dq))),
                    Measure(listOf(n(Step.D, 4, dq), Rest(dq))),
                ),
            ),
        )
    }

    private fun bassClefWarmup(): PracticeExercise {
        val q = Durations.QUARTER
        val h = Durations.HALF
        return PracticeExercise(
            id = "ex_bass_clef",
            titleFr = "Lecture en clé de Fa",
            titleEn = "Bass clef reading",
            subtitleFr = "De Do3 à Do4 · trombone / basse",
            subtitleEn = "C3 to C4 · trombone / bass",
            recommendedBpm = 72,
            recommendedInstrumentId = "trombone",
            melody = Melody(
                key = Key(Step.B, -1, Mode.MAJOR),
                time = TimeSignature(4, 4),
                measures = listOf(
                    Measure(listOf(n(Step.B, 2, q, alter = -1), n(Step.C, 3, q), n(Step.D, 3, q), n(Step.E, 3, q, alter = -1))),
                    Measure(listOf(n(Step.F, 3, h), n(Step.D, 3, q), n(Step.B, 2, q, alter = -1))),
                ),
            ),
        )
    }

    private fun windsLongTones(): PracticeExercise {
        val w = Durations.WHOLE
        return PracticeExercise(
            id = "ex_long_tones",
            titleFr = "Sons filés pour les vents",
            titleEn = "Long tones for winds",
            subtitleFr = "Stabilité du souffle et respiration",
            subtitleEn = "Air support and breath control",
            recommendedBpm = 60,
            recommendedInstrumentId = "clarinet_bb",
            melody = Melody(
                key = Key(Step.C, 0, Mode.MAJOR),
                time = TimeSignature(4, 4),
                measures = listOf(
                    Measure(listOf(n(Step.G, 4, w).copy(breathMark = true, dynamic = DynamicMark.MP))),
                    Measure(listOf(n(Step.F, 4, w).copy(breathMark = true, dynamic = DynamicMark.MF))),
                    Measure(listOf(n(Step.E, 4, w).copy(breathMark = true, dynamic = DynamicMark.MP))),
                    Measure(listOf(n(Step.D, 4, w).copy(breathMark = true, dynamic = DynamicMark.P))),
                ),
            ),
        )
    }
}
