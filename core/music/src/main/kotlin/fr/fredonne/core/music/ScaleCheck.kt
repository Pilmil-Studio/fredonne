package fr.fredonne.core.music

/**
 * Renvoie l'équivalent enharmonique courant d'une hauteur (`F♯4 ↔ G♭4`, `C♯4 ↔ D♭4`, etc.).
 * Les doubles altérations sont ramenées vers une orthographe simple lisible à vue.
 */
fun Pitch.enharmonicSwap(): Pitch {
    val pc = midi.mod(12)
    val oct = midi.floorDiv(12) - 1
    return when {
        alter > 0 -> when (pc) {
            1 -> Pitch(Step.D, oct, -1)
            3 -> Pitch(Step.E, oct, -1)
            6 -> Pitch(Step.G, oct, -1)
            8 -> Pitch(Step.A, oct, -1)
            10 -> Pitch(Step.B, oct, -1)
            5 -> Pitch(Step.F, oct, 0) // E# -> F
            0 -> Pitch(Step.C, oct, 0) // B# -> C
            else -> MusicTheory.spellPitch(midi, Key(Step.F, 0, Mode.MAJOR))
        }
        alter < 0 -> when (pc) {
            1 -> Pitch(Step.C, oct, 1)
            3 -> Pitch(Step.D, oct, 1)
            6 -> Pitch(Step.F, oct, 1)
            8 -> Pitch(Step.G, oct, 1)
            10 -> Pitch(Step.A, oct, 1)
            4 -> Pitch(Step.E, oct, 0) // Fb -> E
            11 -> Pitch(Step.B, oct, 0) // Cb -> B
            else -> MusicTheory.spellPitch(midi, Key(Step.G, 0, Mode.MAJOR))
        }
        else -> when (step) {
            Step.F -> Pitch(Step.E, oct, 1)
            Step.E -> Pitch(Step.F, oct, -1)
            Step.C -> Pitch(Step.B, oct - 1, 1)
            Step.B -> Pitch(Step.C, oct + 1, -1)
            else -> this
        }
    }
}

/**
 * Renvoie les classes de hauteur (`midi mod 12`) autorisées sans alerte dans [key].
 * En mineur, la sensible haussée (harmonique) et la sixte majeure (mélodique) sont tolérées
 * pour éviter les faux positifs sur les cadences et mouvements ascendants courants.
 */
internal fun allowedPitchClassesForScale(key: Key): Set<Int> {
    val tonicPc = (key.tonicStep.semitone + key.tonicAlter).mod(12)
    val intervals = if (key.mode == Mode.MAJOR) {
        intArrayOf(0, 2, 4, 5, 7, 9, 11)
    } else {
        // Mineur naturel + 6e degré haussé (mélodique) + sensible haussée (harmonique)
        intArrayOf(0, 2, 3, 5, 7, 8, 9, 10, 11)
    }
    return intervals.map { (tonicPc + it).mod(12) }.toSet()
}

/**
 * Calcule les 1 ou 2 hauteurs diatoniques de [key] les plus proches de [pitch] (à ±1 demi-ton).
 */
internal fun scaleSuggestionsFor(pitch: Pitch, key: Key): List<Pitch> {
    val tonicPc = (key.tonicStep.semitone + key.tonicAlter).mod(12)
    val diatonicOffsets = if (key.mode == Mode.MAJOR) {
        intArrayOf(0, 2, 4, 5, 7, 9, 11)
    } else {
        intArrayOf(0, 2, 3, 5, 7, 8, 10)
    }
    val diatonicPcs = diatonicOffsets.map { (tonicPc + it).mod(12) }.toSet()
    val candidates = mutableListOf<Pitch>()
    for (delta in intArrayOf(1, -1)) {
        val targetMidi = pitch.midi + delta
        if (targetMidi in 0..127 && targetMidi.mod(12) in diatonicPcs) {
            candidates += MusicTheory.spellPitch(targetMidi, key)
        }
    }
    return candidates.distinctBy { it.midi }.take(2)
}

/**
 * Détecte de façon douce les notes hors gamme non ignorées dans [melody].
 * N'alerte jamais si `note.keepAccidental` est vrai ou si la classe de hauteur est dans [ignoredPitchClasses].
 */
internal fun detectOutOfScaleNotes(
    melody: Melody,
    ignoredPitchClasses: Set<Int>,
): List<OutOfScaleNote> {
    val allowed = allowedPitchClassesForScale(melody.key)
    val raw = mutableListOf<Triple<Int, Int, Note>>()
    melody.measures.forEachIndexed { mIdx, measure ->
        measure.events.forEachIndexed { eIdx, event ->
            if (event is Note && !event.keepAccidental) {
                val pc = event.pitch.midi.mod(12)
                if (pc !in allowed && pc !in ignoredPitchClasses) {
                    raw += Triple(mIdx, eIdx, event)
                }
            }
        }
    }
    if (raw.isEmpty()) return emptyList()

    val suggestedKey = if (raw.size >= 2) {
        val detected = MusicTheory.detectKey(melody)
        if (detected != melody.key) {
            val altAllowed = allowedPitchClassesForScale(detected)
            val altCount = melody.measures.sumOf { measure ->
                measure.events.count { e ->
                    e is Note && !e.keepAccidental &&
                        e.pitch.midi.mod(12) !in altAllowed &&
                        e.pitch.midi.mod(12) !in ignoredPitchClasses
                }
            }
            if (altCount < raw.size) detected else null
        } else {
            null
        }
    } else {
        null
    }

    return raw.map { (mIdx, eIdx, note) ->
        OutOfScaleNote(
            measure = mIdx,
            eventIndex = eIdx,
            pitch = note.pitch,
            key = melody.key,
            suggestions = scaleSuggestionsFor(note.pitch, melody.key),
            suggestedKey = suggestedKey,
        )
    }
}
