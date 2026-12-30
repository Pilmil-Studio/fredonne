package fr.fredonne.core.music

/** Représentation structurée d'un chiffrage d'accord analysé. */
data class ParsedChord(
    val rootStep: Step,
    val rootAlter: Int,
    val quality: String,
    val bassStep: Step? = null,
    val bassAlter: Int = 0,
)

/**
 * Analyse et transposition légère des chiffrages d'accords courants (`C`, `Am7`, `F#m7b5`, `G7/B`, `BbMaj7`).
 * Ne modifie jamais un symbole inconnu : le renvoie tel quel.
 */
private val CHORD_REGEX = Regex("""^([A-Ga-g])([#b♯♭]{0,2})([^/]*)(?:/([A-Ga-g])([#b♯♭]{0,2}))?$""")

private val QUALITY_REGEX = Regex("""^(?:maj|Maj|MAJ|min|Min|dim|aug|sus|add|alt|no|[mM°ø+Δ-]|\d+|[#b♯♭]\d+|\([^)]*\))*$""")

private fun matchChord(symbol: String): MatchResult? =
    CHORD_REGEX.matchEntire(symbol.trim())?.takeIf { QUALITY_REGEX.matches(it.groupValues[3]) }

fun parseChordSymbol(symbol: String): ParsedChord? {
    val match = matchChord(symbol) ?: return null
    val rootStep = runCatching { Step.valueOf(match.groupValues[1].uppercase()) }.getOrNull() ?: return null
    val rootAlter = parseChordAlter(match.groupValues[2])
    val bassLetter = match.groupValues[4]
    val bassStep = if (bassLetter.isNotEmpty()) runCatching { Step.valueOf(bassLetter.uppercase()) }.getOrNull() else null
    val bassAlter = if (bassStep != null) parseChordAlter(match.groupValues[5]) else 0
    return ParsedChord(
        rootStep = rootStep,
        rootAlter = rootAlter,
        quality = match.groupValues[3],
        bassStep = bassStep,
        bassAlter = bassAlter,
    )
}

fun isValidChordSymbol(symbol: String): Boolean = parseChordSymbol(symbol) != null

fun transposeChordSymbol(symbol: String, interval: Interval): String {
    val match = matchChord(symbol) ?: return symbol
    val root = transposeChordRoot(match.groupValues[1], match.groupValues[2], interval) ?: return symbol
    val quality = match.groupValues[3]
    val bassLetter = match.groupValues[4]
    val bassAcc = match.groupValues[5]
    if (bassLetter.isEmpty()) return "$root$quality"
    val bass = transposeChordRoot(bassLetter, bassAcc, interval) ?: return "$root$quality/$bassLetter$bassAcc"
    return "$root$quality/$bass"
}

private fun transposeChordRoot(letter: String, accidental: String, interval: Interval): String? {
    val step = runCatching { Step.valueOf(letter.uppercase()) }.getOrNull() ?: return null
    val alter = parseChordAlter(accidental)
    val transposed = Pitch(step, 4, alter).transpose(interval)
    val normalized = if (transposed.alter in -1..1) transposed else MusicTheory.spellPitch(transposed.midi, Key(Step.C, 0, Mode.MAJOR))
    val acc = when (normalized.alter) {
        1 -> "#"
        -1 -> "b"
        2 -> "##"
        -2 -> "bb"
        else -> ""
    }
    return "${normalized.step.name}$acc"
}

private fun parseChordAlter(acc: String): Int {
    var total = 0
    for (ch in acc) {
        total += when (ch) {
            '#', '♯' -> 1
            'b', '♭' -> -1
            else -> 0
        }
    }
    return total
}

private fun formatChordRoot(step: Step, alter: Int): String = when (alter) {
    1 -> "${step.name}#"
    -1 -> "${step.name}b"
    2 -> "${step.name}##"
    -2 -> "${step.name}bb"
    else -> step.name
}

/**
 * Calcule la tonalité écrite (formes d'accords) lorsqu'un capodastre est placé à la case [capoFret].
 */
fun capoWrittenKey(soundingKey: Key, capoFret: Int): Key {
    val fret = capoFret.coerceIn(0, 12)
    if (fret == 0) return soundingKey
    val newFifths = ((soundingKey.fifths - 7 * fret + 6).mod(12)) - 6
    return Key.fromFifths(newFifths, soundingKey.mode)
}

/**
 * Adapte un chiffrage d'accord pour jouer avec un capodastre à la case [capoFret].
 * Exemple : `D` avec capo 2 -> `C` (positions jouées).
 */
fun applyCapoToChordSymbol(symbol: String, capoFret: Int): String {
    val fret = capoFret.coerceIn(0, 12)
    if (fret == 0 || symbol.isBlank()) return symbol
    val parsed = parseChordSymbol(symbol) ?: return symbol
    val targetKey = Key.fromFifths(((7 * (-fret) + 6).mod(12)) - 6, Mode.MAJOR)
    val rootMidi = Pitch(parsed.rootStep, 4, parsed.rootAlter).midi - fret
    val rootSpelled = MusicTheory.spellPitch(rootMidi, targetKey)
    val rootStr = formatChordRoot(rootSpelled.step, rootSpelled.alter)
    val bassStep = parsed.bassStep ?: return "$rootStr${parsed.quality}"
    val bassMidi = Pitch(bassStep, 4, parsed.bassAlter).midi - fret
    val bassSpelled = MusicTheory.spellPitch(bassMidi, targetKey)
    return "$rootStr${parsed.quality}/${formatChordRoot(bassSpelled.step, bassSpelled.alter)}"
}

/**
 * Renvoie les accords diatoniques usuels d'une tonalité pour la saisie rapide et l'harmonisation.
 */
fun diatonicChordsForKey(key: Key): List<String> {
    val practical = MusicTheory.practicalEnharmonicKey(key)
    val tonic = Pitch(practical.tonicStep, 4, practical.tonicAlter)
    val degrees = if (practical.mode == Mode.MAJOR) {
        listOf(
            Interval(0, 0) to "",
            Interval(1, 2) to "m",
            Interval(2, 4) to "m",
            Interval(3, 5) to "",
            Interval(4, 7) to "",
            Interval(4, 7) to "7",
            Interval(5, 9) to "m",
            Interval(6, 11) to "dim",
        )
    } else {
        listOf(
            Interval(0, 0) to "m",
            Interval(1, 2) to "dim",
            Interval(2, 3) to "",
            Interval(3, 5) to "m",
            Interval(4, 7) to "7",
            Interval(5, 8) to "",
            Interval(6, 10) to "",
        )
    }
    return degrees.map { (interval, quality) ->
        val p = tonic.transpose(interval)
        val clean = if (p.alter in -1..1) p else MusicTheory.spellPitch(p.midi, practical)
        "${formatChordRoot(clean.step, clean.alter)}$quality"
    }.distinct()
}

/**
 * Calcule la triade de base (hauteurs MIDI dans l'octave 3..4) d'un chiffrage d'accord pour l'accompagnement.
 */
fun chordSymbolToMidiTriad(symbol: String, rootOctave: Int = 3): List<Int>? {
    val match = matchChord(symbol) ?: return null
    val step = runCatching { Step.valueOf(match.groupValues[1].uppercase()) }.getOrNull() ?: return null
    val alter = parseChordAlter(match.groupValues[2])
    val rawQuality = match.groupValues[3]
    val quality = rawQuality.lowercase()
    val rootMidi = Pitch(step, rootOctave, alter).midi
    val third = when {
        quality.startsWith("sus2") -> 2
        quality.startsWith("sus4") || quality.startsWith("sus") -> 5
        quality.startsWith("min") -> 3
        rawQuality.startsWith("M") -> 4
        rawQuality.startsWith("m") && !quality.startsWith("maj") -> 3
        quality.startsWith("-") -> 3
        quality.startsWith("dim") || quality.startsWith("°") -> 3
        else -> 4
    }
    val fifth = when {
        quality.startsWith("dim") || quality.startsWith("°") || quality.contains("b5") || quality.contains("ø") -> 6
        quality.startsWith("aug") || quality.startsWith("+") || quality.contains("#5") -> 8
        else -> 7
    }
    return listOf(rootMidi, rootMidi + third, rootMidi + fifth)
}

/**
 * Calcule un voicing MIDI complet (triade + 7e / 6e / 9e et basse renversée si `/B`).
 */
fun chordSymbolToMidiVoicing(symbol: String, rootOctave: Int = 3): List<Int>? {
    val parsed = parseChordSymbol(symbol) ?: return null
    val triad = chordSymbolToMidiTriad(symbol, rootOctave) ?: return null
    val rootMidi = triad[0]
    val rawQuality = parsed.quality
    val q = rawQuality.lowercase()
    val notes = triad.toMutableList()
    when {
        q.contains("maj7") || rawQuality.contains("M7") || q.contains("Δ7") || q.contains("Δ") -> notes += rootMidi + 11
        q.contains("dim7") || q.contains("°7") -> notes += rootMidi + 9
        q.contains("m7b5") || q.contains("ø") -> notes += rootMidi + 10
        q.contains("7") -> notes += rootMidi + 10
        q.contains("6") -> notes += rootMidi + 9
    }
    if (q.contains("add9") || q.contains("9")) {
        notes += rootMidi + 14
    }
    parsed.bassStep?.let { bassStep ->
        var bassMidi = Pitch(bassStep, rootOctave - 1, parsed.bassAlter).midi
        while (bassMidi > rootMidi - 1) bassMidi -= 12
        while (bassMidi < rootMidi - 12) bassMidi += 12
        notes.add(0, bassMidi)
    }
    return notes.distinct().map { it.coerceIn(24, 96) }.sorted()
}

/**
 * Propose un chiffrage d'accord diatonique par mesure en maximisant la correspondance harmonique
 * avec les notes présentes (pondérées par durée et temps fort), avec une préférence cadentielle
 * tonique au début et V/I en fin de morceau.
 */
fun suggestAutoHarmonization(melody: Melody): List<Pair<Int, String>> {
    val allDiatonic = diatonicChordsForKey(melody.key)
    val candidates = if (melody.key.mode == Mode.MAJOR) {
        allDiatonic.filterNot { it == allDiatonic.lastOrNull() && it.endsWith("dim") }.ifEmpty { allDiatonic }
    } else {
        allDiatonic
    }
    val chordPcs = candidates.mapNotNull { sym ->
        val voicing = chordSymbolToMidiVoicing(sym, rootOctave = 4) ?: return@mapNotNull null
        Triple(sym, voicing.map { it.mod(12) }.toSet(), voicing.first().mod(12))
    }
    if (chordPcs.isEmpty()) return emptyList()
    val tonicChord = chordPcs.first().first
    val dominantChord = candidates.firstOrNull { it.endsWith("7") } ?: chordPcs.getOrNull(4)?.first ?: tonicChord

    val results = mutableListOf<Pair<Int, String>>()
    var prevChord: String? = null
    val lastIdx = melody.measures.lastIndex

    melody.measures.forEachIndexed { mIdx, measure ->
        val weights = DoubleArray(12)
        var pos = Fraction.ZERO
        var hasNotes = false
        var firstBeatPc: Int? = null
        for (ev in measure.events) {
            if (ev is Note) {
                hasNotes = true
                val pc = ev.pitch.midi.mod(12)
                if (firstBeatPc == null && pos.isZero) firstBeatPc = pc
                val strongBeatBonus = if (pos.isZero || pos == Fraction.of(1, 2)) 1.6 else 1.0
                weights[pc] += ev.length.toDouble() * strongBeatBonus
            }
            pos += ev.length
        }
        if (!hasNotes) {
            val fallback = prevChord ?: tonicChord
            results += mIdx to fallback
            prevChord = fallback
            return@forEachIndexed
        }

        val chosen = chordPcs.maxBy { (sym, pcs, rootPc) ->
            var score = 0.0
            for (pc in 0 until 12) {
                if (pc in pcs) score += weights[pc] * 2.0 else score -= weights[pc] * 0.45
            }
            if (firstBeatPc != null && firstBeatPc == rootPc) score += 0.25
            if (mIdx == 0 && sym == tonicChord) score += 0.35
            if (mIdx == lastIdx && sym == tonicChord) score += 0.55
            if (mIdx == lastIdx - 1 && sym == dominantChord) score += 0.30
            if (sym == prevChord && mIdx != lastIdx) score -= 0.08
            score
        }.first

        results += mIdx to chosen
        prevChord = chosen
    }
    return results
}
