package fr.fredonne.core.music

/**
 * Analyse et transposition légère des chiffrages d'accords courants (`C`, `Am7`, `F#m7b5`, `G7/B`, `BbMaj7`).
 * Ne modifie jamais un symbole inconnu : le renvoie tel quel.
 */
private val CHORD_REGEX = Regex("""^([A-Ga-g])([#b♯♭]{0,2})([^/]*)(?:/([A-Ga-g])([#b♯♭]{0,2}))?$""")

private val QUALITY_REGEX = Regex("""^(?:maj|Maj|MAJ|min|Min|dim|aug|sus|add|alt|no|[mM°ø+Δ-]|\d+|[#b♯♭]\d+|\([^)]*\))*$""")

private fun matchChord(symbol: String): MatchResult? =
    CHORD_REGEX.matchEntire(symbol.trim())?.takeIf { QUALITY_REGEX.matches(it.groupValues[3]) }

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
        quality.startsWith("dim") || quality.startsWith("°") || quality.contains("b5") -> 6
        quality.startsWith("aug") || quality.startsWith("+") || quality.contains("#5") -> 8
        else -> 7
    }
    return listOf(rootMidi, rootMidi + third, rootMidi + fifth)
}
