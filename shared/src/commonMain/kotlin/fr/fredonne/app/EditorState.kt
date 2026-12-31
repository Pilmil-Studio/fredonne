package fr.fredonne.app

import fr.fredonne.core.music.AbcCodec
import fr.fredonne.core.music.Articulation
import fr.fredonne.core.music.Direction
import fr.fredonne.core.music.Durations
import fr.fredonne.core.music.DynamicMark
import fr.fredonne.core.music.Event
import fr.fredonne.core.music.Fraction
import fr.fredonne.core.music.Instrument
import fr.fredonne.core.music.Interval
import fr.fredonne.core.music.Issue
import fr.fredonne.core.music.Key
import fr.fredonne.core.music.Measure
import fr.fredonne.core.music.MeasureTooShort
import fr.fredonne.core.music.Melody
import fr.fredonne.core.music.MetricModulation
import fr.fredonne.core.music.MidiCodec
import fr.fredonne.core.music.Mode
import fr.fredonne.core.music.MusicTheory
import fr.fredonne.core.music.MusicXmlCodec
import fr.fredonne.core.music.MxlArchive
import fr.fredonne.core.music.Note
import fr.fredonne.core.music.PdfOptions
import fr.fredonne.core.music.Pitch
import fr.fredonne.core.music.PracticeLoop
import fr.fredonne.core.music.PracticeSessionPlan
import fr.fredonne.core.music.Rest
import fr.fredonne.core.music.ScorePdfGenerator
import fr.fredonne.core.music.ShareCodec
import fr.fredonne.core.music.Step
import fr.fredonne.core.music.TimeSignature
import fr.fredonne.core.music.Tuplet
import fr.fredonne.core.music.Verifier
import fr.fredonne.core.music.enharmonicSwap
import fr.fredonne.core.music.measureCompletion
import fr.fredonne.core.music.respellPractical
import fr.fredonne.core.music.suggestAutoHarmonization
import fr.fredonne.core.music.transpose
import fr.fredonne.core.music.transposed

data class EditorSnapshot(
    val melody: Melody,
    val cursorMeasure: Int,
    val cursorEventIndex: Int,
    val tempoBpm: Int? = null,
    val lowerVoice: Melody? = null,
    val ignoredOutOfScale: Set<Int> = emptySet(),
)

/** Silences de valeurs valides dont la somme vaut [length] (le reste inférieur à une triple croche est ignoré). */
internal fun restsFor(length: Fraction): List<Event> {
    val sizes = listOf(
        Durations.WHOLE, Durations.dotted(Durations.HALF), Durations.HALF, Durations.dotted(Durations.QUARTER),
        Durations.QUARTER, Durations.dotted(Durations.EIGHTH), Durations.EIGHTH,
        Durations.dotted(Durations.SIXTEENTH), Durations.SIXTEENTH, Durations.THIRTY_SECOND,
    )
    var left = length
    val rests = mutableListOf<Event>()
    while (left > Fraction.ZERO) {
        val size = sizes.firstOrNull { it <= left } ?: break
        rests += Rest(size)
        left -= size
    }
    return rests
}

/** Mesure remplie de silences, pour une voix qui n'a encore rien reçu. */
internal fun silentMeasure(time: TimeSignature): Measure = Measure(restsFor(time.measureLength))

data class EditorState(
    val title: String = "",
    val melody: Melody = defaultMelody(),
    val instrument: Instrument? = null,
    val selectedDuration: Fraction = Durations.QUARTER,
    val dotted: Boolean = false,
    val cursorMeasure: Int = 0,
    val cursorEventIndex: Int = 0,
    val tempoBpm: Int = 96,
    val loopEnabled: Boolean = false,
    val loopStartMeasure: Int = 0,
    val loopEndMeasure: Int = 0,
    val playbackSpeed: Double = 1.0,
    /** Plan transitoire de répétition entrelacée ou de rampe de tempo (non persisté). */
    val activePracticePlan: PracticeSessionPlan? = null,
    val activePracticeStepIndex: Int = 0,
    val tunerReferenceA4Hz: Double = 440.0,
    /** Réglage d'affichage : false = notes écrites pour l'instrument, true = sons réels. */
    val concertPitchView: Boolean = false,
    /** Réglages de lecture : une mesure de décompte avant la lecture, métronome audible pendant. */
    val countInBeforePlayback: Boolean = false,
    val metronomeDuringPlayback: Boolean = false,
    val undoStack: List<EditorSnapshot> = emptyList(),
    val redoStack: List<EditorSnapshot> = emptyList(),
    /** Deuxième voix optionnelle (sons réels, même tonalité, même chiffrage, mêmes nombres de mesures que [melody]). */
    val lowerVoice: Melody? = null,
    /** Voix qui reçoit l'édition : 0 = [melody], 1 = [lowerVoice]. */
    val activeVoice: Int = 0,
    /** Classes de hauteur (`midi mod 12`) volontairement conservées dans ce morceau (« Toujours ignorer »). */
    val ignoredOutOfScalePitchClasses: Set<Int> = emptySet(),
    /** Active la vérification douce des notes hors gamme (style correcteur orthographique). */
    val scaleCheckEnabled: Boolean = true,
    /** Capodastre indicatif pour guitare/instruments frettés (0 = aucun). */
    val capoFret: Int = 0,
    /** Accompagnement harmonique automatique à la lecture et à l'export WAV. */
    val accompanimentEnabled: Boolean = false,
    /** Niveau de réverbération audio (0f..0.35f). */
    val reverbLevel: Float = ToneSynthesizer.DEFAULT_REVERB_MIX,
    /** Variation humaine de dynamique à la lecture (désactivée par défaut pour un travail régulier). */
    val humanizePlayback: Boolean = false,
    /** Plage de mesures sélectionnées (transitoire, pour copier/transposer/supprimer). */
    val selectedMeasureRange: IntRange? = null,
    /** Mesures copiées dans le presse-papiers local de l'éditeur (transitoire). */
    val clipboardMeasures: List<Measure> = emptyList(),
) {
    /** Édition dirigée vers la voix 2 : les fonctions d'édition s'exécutent alors sur une copie où les voix sont échangées. */
    private val onLowerVoice: Boolean get() = activeVoice == 1 && lowerVoice != null

    /** Voix visée par l'édition et par la barre de vérification. */
    val activeMelody: Melody get() = if (onLowerVoice) lowerVoice!! else melody

    /** Problèmes de la voix active : les indices correspondent à celle que modifient « Corriger » et « Ignorer ». */
    val activeVoiceIssues: List<Issue>
        get() {
            val lower = lowerVoice
            if (activeVoice != 1 || lower == null) return issues
            return lowerVoiceIssues + Verifier.checkVerticalOnly(melody, lower)
        }

    private fun swapped(snapshot: EditorSnapshot): EditorSnapshot {
        val other = snapshot.lowerVoice ?: return snapshot
        return snapshot.copy(melody = other, lowerVoice = snapshot.melody)
    }

    /** Vue où la voix 2 tient la place de [melody] ; l'historique est échangé de même, et [activeVoice] vaut 0. */
    private fun voiceView(): EditorState {
        val lower = lowerVoice ?: return this
        return copy(
            melody = lower,
            lowerVoice = melody,
            activeVoice = 0,
            undoStack = undoStack.map { swapped(it) },
            redoStack = redoStack.map { swapped(it) },
        )
    }

    private fun viaLowerVoice(block: EditorState.() -> EditorState): EditorState {
        val result = voiceView().block()
        val upper = result.lowerVoice ?: return result
        return result.copy(
            melody = upper,
            lowerVoice = result.melody,
            activeVoice = 1,
            undoStack = result.undoStack.map { swapped(it) },
            redoStack = result.redoStack.map { swapped(it) },
        ).withAlignedVoices()
    }

    /** Complète par des mesures de silences la voix la plus courte : les deux voix gardent le même nombre de mesures. */
    private fun withAlignedVoices(): EditorState {
        val lower = lowerVoice ?: return this
        val count = melody.measures.size
        val lowerCount = lower.measures.size
        return when {
            lowerCount < count -> copy(
                lowerVoice = lower.copy(measures = lower.measures + List(count - lowerCount) { silentMeasure(lower.time) }),
            )
            count < lowerCount -> copy(
                melody = melody.copy(measures = melody.measures + List(lowerCount - count) { silentMeasure(melody.time) }),
            )
            else -> this
        }
    }

    private fun mapVoices(transform: (Melody) -> Melody): EditorState =
        copy(melody = transform(melody), lowerVoice = lowerVoice?.let(transform))

    fun enableLowerVoice(): EditorState {
        if (lowerVoice != null) return this
        val base = pushUndo()
        return base.copy(
            lowerVoice = Melody(melody.key, melody.time, melody.measures.map { silentMeasure(melody.time) }),
        )
    }

    /** Active la double portée piano (voix 1 + voix 2 en clé de Fa). */
    fun enablePianoGrandStaff(): EditorState = enableLowerVoice()

    fun toggleAccompaniment(): EditorState = copy(accompanimentEnabled = !accompanimentEnabled)

    fun setCapoFret(fret: Int): EditorState = copy(capoFret = fret.coerceIn(0, 12))

    fun insertMidiNote(midi: Int): EditorState {
        val safeMidi = midi.coerceIn(24, 108)
        val spelled = MusicTheory.spellPitch(safeMidi, activeMelody.key, prevMidi = previousNoteMidi())
        return insertNote(spelled)
    }

    /** Baisse d'une octave la voix 2 sur la mesure [measure] pour résoudre un croisement de voix. */
    fun resolveVoiceCrossing(measure: Int): EditorState {
        val lower = lowerVoice ?: return this
        val m = lower.measures.getOrNull(measure) ?: return this
        if (m.events.none { it is Note }) return this
        val base = pushUndo()
        val updatedMeasures = lower.measures.toMutableList()
        updatedMeasures[measure] = m.copy(
            events = m.events.map { e ->
                if (e is Note && e.pitch.midi >= 36) e.copy(pitch = e.pitch.transpose(-Interval.OCTAVE)) else e
            },
        )
        return base.copy(lowerVoice = lower.copy(measures = updatedMeasures))
    }

    /** Remplit les mesures sans chiffrage d'accord avec une harmonisation diatonique automatique. */
    fun applyAutoHarmonization(): EditorState {
        val suggestions = suggestAutoHarmonization(melody)
        if (suggestions.isEmpty()) return this
        val suggestionMap = suggestions.toMap()
        val hasAnyExisting = melody.measures.any { m -> m.events.any { it is Note && !it.chordSymbol.isNullOrBlank() } }
        var changed = false
        val newMeasures = melody.measures.mapIndexed { idx, m ->
            val chord = suggestionMap[idx] ?: return@mapIndexed m
            val alreadyHasChord = m.events.any { it is Note && !it.chordSymbol.isNullOrBlank() }
            if (hasAnyExisting && alreadyHasChord) return@mapIndexed m
            val firstNoteIdx = m.events.indexOfFirst { it is Note }
            if (firstNoteIdx < 0) return@mapIndexed m
            val events = m.events.toMutableList()
            val note = events[firstNoteIdx] as Note
            if (note.chordSymbol == chord) return@mapIndexed m
            events[firstNoteIdx] = note.copy(chordSymbol = chord)
            changed = true
            m.copy(events = events)
        }
        if (!changed) return this
        return pushUndo().copy(melody = melody.copy(measures = newMeasures))
    }

    fun disableLowerVoice(): EditorState {
        if (lowerVoice == null) return this
        return pushUndo().copy(lowerVoice = null, activeVoice = 0)
    }

    fun selectVoice(voice: Int): EditorState {
        val target = if (voice == 1 && lowerVoice != null) 1 else 0
        if (target == activeVoice) return this
        return copy(activeVoice = target).setCursor(cursorMeasure, cursorEventIndex)
    }

    val activeLoop: PracticeLoop?
        get() {
            if (!loopEnabled || melody.measures.isEmpty()) return null
            val maxIdx = melody.measures.lastIndex
            val start = loopStartMeasure.coerceIn(0, maxIdx)
            val end = loopEndMeasure.coerceIn(start, maxIdx)
            return PracticeLoop(start, end, playbackSpeed.coerceIn(0.25, 2.0))
        }

    val playbackMelody: Melody
        get() = activeLoop?.sliceMelody(melody) ?: melody

    val playbackLowerVoice: Melody?
        get() = lowerVoice?.let { low -> activeLoop?.sliceMelody(low) ?: low }

    val effectivePlaybackBpm: Int
        get() = PracticeLoop(0, 0, playbackSpeed.coerceIn(0.25, 2.0)).effectiveBpm(tempoBpm)

    val noteBeforeCursor: Note?
        get() {
            if (onLowerVoice) return voiceView().noteBeforeCursor
            if (melody.measures.isEmpty()) return null
            val mIdx = cursorMeasure.coerceIn(0, melody.measures.lastIndex)
            val targetIdx = cursorEventIndex - 1
            val events = melody.measures[mIdx].events
            return if (targetIdx in events.indices) events[targetIdx] as? Note else null
        }
    val effectiveDuration: Fraction
        get() = if (dotted) Durations.dotted(selectedDuration) else selectedDuration

    /** Problèmes de la voix 1, plus ceux qui naissent de la superposition des deux voix (sans recalcul redondant). */
    val issues: List<Issue>
        get() {
            val own = Verifier.check(
                melody = melody,
                instrument = instrument,
                checkScale = scaleCheckEnabled,
                ignoredPitchClasses = ignoredOutOfScalePitchClasses,
            )
            val lower = lowerVoice ?: return own
            return own + Verifier.checkVerticalOnly(melody, lower)
        }

    /** Problèmes de mesure, de tessiture et de gamme propres à la voix 2 (vide sans voix 2). */
    val lowerVoiceIssues: List<Issue>
        get() = lowerVoice?.let {
            Verifier.check(
                melody = it,
                instrument = instrument,
                checkScale = scaleCheckEnabled,
                ignoredPitchClasses = ignoredOutOfScalePitchClasses,
            )
        }.orEmpty()

    fun completeMeasure(issue: MeasureTooShort, extendLastNote: Boolean): EditorState {
        if (onLowerVoice) return viaLowerVoice { completeMeasure(issue, extendLastNote) }
        val completion = melody.measureCompletion(issue.measure) ?: return this
        if (completion.missing != issue.missing) return this

        val events = melody.measures[issue.measure].events
        val completedEvents = if (extendLastNote) {
            events.dropLast(1) + (completion.extendedLastNote ?: return this)
        } else {
            events + (completion.appendedRests ?: return this)
        }
        val measures = melody.measures.toMutableList()
        measures[issue.measure] = measures[issue.measure].copy(events = completedEvents)
        val newCursorIndex = if (cursorMeasure == issue.measure && cursorEventIndex == events.size) {
            completedEvents.size
        } else {
            cursorEventIndex
        }
        return pushUndo().copy(
            melody = melody.copy(measures = measures),
            cursorEventIndex = newCursorIndex,
        )
    }

    /** Vrai si l'instrument choisi lit une partie transposée. */
    val isTransposingInstrument: Boolean
        get() = instrument != null && instrument.transposition != Interval.UNISON

    /** Tonalité écrite pour l'instrument, indépendamment de la vue choisie. */
    val writtenKey: Key
        get() = (if (isTransposingInstrument) melody.transposed(-instrument!!.transposition) else melody).respellPractical().key

    val soundingKey: Key
        get() = melody.respellPractical().key

    /** Mélodie affichée : écrite pour l'instrument (transposée, ré-orthographiée si l'armure dépasse 6 altérations), ou en sons réels. */
    val displayedMelody: Melody
        get() = if (concertPitchView || !isTransposingInstrument) {
            melody.respellPractical()
        } else {
            melody.transposed(-instrument!!.transposition).respellPractical()
        }

    /** Voix 2 affichée, avec la même transposition que [displayedMelody] (null sans voix 2). */
    val displayedLowerVoice: Melody?
        get() = lowerVoice?.let { low ->
            if (concertPitchView || !isTransposingInstrument) {
                low.respellPractical()
            } else {
                low.transposed(-instrument!!.transposition).respellPractical()
            }
        }

    /** Tonalité détectée automatiquement par le modèle cognitif de Krumhansl-Schmuckler (1990). */
    val detectedKey: Key
        get() = MusicTheory.detectKey(melody)

    val canUndo: Boolean get() = undoStack.isNotEmpty()
    val canRedo: Boolean get() = redoStack.isNotEmpty()

    private fun pushUndo(includeTempo: Boolean = false): EditorState {
        val snapshot = EditorSnapshot(melody, cursorMeasure, cursorEventIndex, tempoBpm.takeIf { includeTempo }, lowerVoice, ignoredOutOfScalePitchClasses)
        return copy(
            undoStack = (undoStack + snapshot).takeLast(50),
            redoStack = emptyList(),
        )
    }

    private fun previousNoteMidi(): Int? {
        if (melody.measures.isEmpty()) return null
        val mIdx = cursorMeasure.coerceIn(0, melody.measures.lastIndex)
        val events = melody.measures[mIdx].events
        val limit = cursorEventIndex.coerceIn(0, events.size)
        for (i in (limit - 1) downTo 0) {
            val e = events[i]
            if (e is Note) return e.pitch.midi
        }
        for (m in (mIdx - 1) downTo 0) {
            for (e in melody.measures[m].events.asReversed()) {
                if (e is Note) return e.pitch.midi
            }
        }
        return null
    }

    /** Son réel d'une touche lue dans la vue courante (identité en sons réels ou sans transpositeur). */
    fun soundingPitchFor(displayedPitch: Pitch): Pitch {
        if (onLowerVoice) return voiceView().soundingPitchFor(displayedPitch)
        val inst = instrument
        if (concertPitchView || inst == null || inst.transposition == Interval.UNISON) return displayedPitch
        // Le clavier n'a que des dièses : la note écrite s'orthographie d'abord dans la tonalité écrite.
        val written = if (displayedPitch.alter == 0) {
            displayedPitch
        } else {
            val prevWritten = previousNoteMidi()?.let { it - inst.transposition.semitones }
            MusicTheory.spellPitch(displayedPitch.midi, writtenKey, prevMidi = prevWritten)
        }
        val sounding = inst.toSounding(written)
        // Garde l'orthographe issue de l'intervalle (do écrit -> si♭ réel) sauf enharmonie peu lisible.
        val readable = when (sounding.alter) {
            0 -> true
            1 -> sounding.step != Step.E && sounding.step != Step.B
            -1 -> sounding.step != Step.C && sounding.step != Step.F
            else -> false
        }
        return if (readable) sounding else MusicTheory.spellPitch(sounding.midi, melody.key, prevMidi = previousNoteMidi())
    }

    /** Insère une touche lue dans la vue courante ; le son réel est stocké. */
    fun insertDisplayedNote(displayedPitch: Pitch): EditorState {
        if (onLowerVoice) return viaLowerVoice { insertDisplayedNote(displayedPitch, consumeRests = true) }
        return insertDisplayedNote(displayedPitch, consumeRests = false)
    }

    private fun insertDisplayedNote(displayedPitch: Pitch, consumeRests: Boolean): EditorState {
        if (concertPitchView || !isTransposingInstrument) return insertNote(displayedPitch, consumeRests)
        return insertEvent(Note(soundingPitchFor(displayedPitch), effectiveDuration), consumeRests)
    }

    /**
     * Déplace une note de [degrees] degrés sur la portée de la vue courante (positif = vers l'aigu).
     * L'altération vient de l'armure affichée ; en vue écrite, le son réel stocké suit la transposition.
     * Sans effet si l'événement n'est pas une note ou si la hauteur sort de la plage MIDI.
     */
    fun movePitchByDegrees(measure: Int, eventIndex: Int, degrees: Int): EditorState {
        if (degrees == 0) return this
        if (onLowerVoice) return viaLowerVoice { movePitchByDegrees(measure, eventIndex, degrees) }
        val event = melody.measures.getOrNull(measure)?.events?.getOrNull(eventIndex) as? Note ?: return this
        val shown = displayedMelody
        val shownNote = shown.measures.getOrNull(measure)?.events?.getOrNull(eventIndex) as? Note ?: return this
        val target = Pitch.natural(shownNote.pitch.diatonic + degrees)
        val displayed = target.copy(alter = shown.key.diatonicAlter(target.step))
        val sounding = soundingPitchFor(displayed)
        if (sounding.midi !in 0..127 || sounding == event.pitch) return this
        val base = pushUndo()
        val measures = base.melody.measures.toMutableList()
        val events = measures[measure].events.toMutableList()
        events[eventIndex] = event.copy(pitch = sounding)
        measures[measure] = measures[measure].copy(events = events)
        return base.copy(melody = base.melody.copy(measures = measures))
    }

    private fun updateNoteAt(measure: Int, eventIndex: Int, transform: (Note) -> Note): EditorState {
        if (onLowerVoice) return viaLowerVoice { updateNoteAt(measure, eventIndex, transform) }
        val m = melody.measures.getOrNull(measure) ?: return this
        val note = m.events.getOrNull(eventIndex) as? Note ?: return this
        val updated = transform(note)
        if (updated == note) return this
        val base = pushUndo()
        val measures = base.melody.measures.toMutableList()
        val events = measures[measure].events.toMutableList()
        events[eventIndex] = updated
        measures[measure] = measures[measure].copy(events = events)
        return base.copy(melody = base.melody.copy(measures = measures))
    }

    private fun targetNoteIndex(): Pair<Int, Int>? {
        val mList = if (onLowerVoice) lowerVoice!!.measures else melody.measures
        if (mList.isEmpty()) return null
        val mIdx = cursorMeasure.coerceIn(0, mList.lastIndex)
        val eIdx = (cursorEventIndex - 1).coerceIn(0, (mList[mIdx].events.size - 1).coerceAtLeast(0))
        return if (mList[mIdx].events.getOrNull(eIdx) is Note) mIdx to eIdx else null
    }

    /** Ignore l'alerte de gamme sur une note précise (comme « Ignorer » dans un correcteur). */
    fun ignoreOutOfScaleNote(measure: Int, eventIndex: Int): EditorState =
        updateNoteAt(measure, eventIndex) { it.copy(keepAccidental = true) }

    fun ignoreOutOfScaleAtCursor(): EditorState {
        val (m, e) = targetNoteIndex() ?: return this
        return ignoreOutOfScaleNote(m, e)
    }

    /** Ignore cette classe de hauteur (`midi mod 12`) dans tout le morceau courant. */
    fun ignoreOutOfScalePitchClass(pitchClass: Int): EditorState {
        val pc = pitchClass.mod(12)
        if (pc in ignoredOutOfScalePitchClasses) return this
        return pushUndo().copy(ignoredOutOfScalePitchClasses = ignoredOutOfScalePitchClasses + pc)
    }

    fun applyScaleSuggestion(measure: Int, eventIndex: Int, suggestedPitch: Pitch): EditorState =
        updateNoteAt(measure, eventIndex) { it.copy(pitch = suggestedPitch, keepAccidental = false) }

    fun swapEnharmonicAtCursor(): EditorState {
        val (m, e) = targetNoteIndex() ?: return this
        return updateNoteAt(m, e) { it.copy(pitch = it.pitch.enharmonicSwap()) }
    }

    fun shiftPitchBySemitones(delta: Int): EditorState {
        if (delta == 0) return this
        val (m, e) = targetNoteIndex() ?: return this
        return updateNoteAt(m, e) { note ->
            val targetMidi = (note.pitch.midi + delta).coerceIn(0, 127)
            val spelled = MusicTheory.spellPitch(targetMidi, melody.key)
            note.copy(pitch = spelled, keepAccidental = false)
        }
    }

    fun setNoteAccidentalAtCursor(alter: Int): EditorState {
        val (m, e) = targetNoteIndex() ?: return this
        return updateNoteAt(m, e) { note ->
            val nextPitch = Pitch(note.pitch.step, note.pitch.octave, alter.coerceIn(-1, 1))
            if (nextPitch.midi in 0..127) note.copy(pitch = nextPitch) else note
        }
    }

    fun toggleTieAtCursor(): EditorState {
        val (m, e) = targetNoteIndex() ?: return this
        return updateNoteAt(m, e) { it.copy(tieStart = !it.tieStart) }
    }

    fun toggleSlurAtCursor(): EditorState {
        val (m, e) = targetNoteIndex() ?: return this
        return updateNoteAt(m, e) { note ->
            when {
                !note.slurStart && !note.slurEnd -> note.copy(slurStart = true)
                note.slurStart -> note.copy(slurStart = false, slurEnd = true)
                else -> note.copy(slurEnd = false)
            }
        }
    }

    fun cycleArticulationAtCursor(): EditorState {
        val (m, e) = targetNoteIndex() ?: return this
        return updateNoteAt(m, e) { note ->
            val next = Articulation.entries[(note.articulation.ordinal + 1) % Articulation.entries.size]
            note.copy(articulation = next)
        }
    }

    fun setDynamicAtCursor(dynamic: DynamicMark?): EditorState {
        val (m, e) = targetNoteIndex() ?: return this
        return updateNoteAt(m, e) { it.copy(dynamic = dynamic) }
    }

    fun setChordSymbolAtCursor(chord: String?): EditorState {
        val (m, e) = targetNoteIndex() ?: return this
        val clean = chord?.trim()?.ifEmpty { null }
        return updateNoteAt(m, e) { it.copy(chordSymbol = clean) }
    }

    fun toggleTupletAtCursor(): EditorState {
        val (m, e) = targetNoteIndex() ?: return this
        return updateNoteAt(m, e) { note ->
            note.copy(tuplet = if (note.tuplet == null) Tuplet(3, 2) else null)
        }
    }

    fun setTupletAtCursor(tuplet: Tuplet?): EditorState {
        val (m, e) = targetNoteIndex() ?: return this
        return updateNoteAt(m, e) { note -> note.copy(tuplet = tuplet) }
    }

    fun nestTupletAtCursor(outer: Tuplet): EditorState {
        val (m, e) = targetNoteIndex() ?: return this
        return updateNoteAt(m, e) { note ->
            val inner = note.tuplet ?: Tuplet(3, 2)
            if (inner.depth >= Tuplet.MAX_NESTING_DEPTH) note else note.copy(tuplet = Tuplet.nested(outer, inner))
        }
    }

    fun setMeasureMetricModulation(measure: Int, modulation: MetricModulation?): EditorState {
        val m = melody.measures.getOrNull(measure) ?: return this
        val base = pushUndo()
        val measures = base.melody.measures.toMutableList()
        measures[measure] = m.copy(metricModulation = modulation)
        return base.copy(melody = base.melody.copy(measures = measures))
    }

    fun toggleRepeatStart(measure: Int): EditorState {
        val m = melody.measures.getOrNull(measure) ?: return this
        val base = pushUndo()
        val measures = base.melody.measures.toMutableList()
        measures[measure] = m.copy(repeatStart = !m.repeatStart)
        return base.copy(melody = base.melody.copy(measures = measures))
    }

    fun toggleRepeatEnd(measure: Int): EditorState {
        val m = melody.measures.getOrNull(measure) ?: return this
        val base = pushUndo()
        val measures = base.melody.measures.toMutableList()
        measures[measure] = m.copy(repeatEnd = !m.repeatEnd)
        return base.copy(melody = base.melody.copy(measures = measures))
    }

    fun cycleVoltaEnding(measure: Int): EditorState {
        val m = melody.measures.getOrNull(measure) ?: return this
        val next = when (m.voltaEnding) {
            null -> 1
            1 -> 2
            else -> null
        }
        val base = pushUndo()
        val measures = base.melody.measures.toMutableList()
        measures[measure] = m.copy(voltaEnding = next)
        return base.copy(melody = base.melody.copy(measures = measures))
    }

    fun selectMeasureRange(range: IntRange?): EditorState {
        if (range == null || melody.measures.isEmpty()) return copy(selectedMeasureRange = null)
        val start = range.first.coerceIn(0, melody.measures.lastIndex)
        val end = range.last.coerceIn(start, melody.measures.lastIndex)
        return copy(selectedMeasureRange = start..end)
    }

    fun copySelectedMeasures(): EditorState {
        val range = selectedMeasureRange ?: return this
        val slice = melody.measures.subList(
            range.first.coerceIn(0, melody.measures.lastIndex),
            (range.last.coerceIn(0, melody.measures.lastIndex) + 1),
        )
        return copy(clipboardMeasures = slice.toList())
    }

    fun pasteMeasuresAtCursor(): EditorState {
        if (clipboardMeasures.isEmpty()) return this
        val base = pushUndo()
        val measures = base.melody.measures.toMutableList()
        val insertAt = (base.cursorMeasure + 1).coerceIn(0, measures.size)
        measures.addAll(insertAt, clipboardMeasures)
        return base.copy(
            melody = base.melody.copy(measures = measures),
            cursorMeasure = insertAt,
            cursorEventIndex = 0,
        ).withAlignedVoices()
    }

    fun transposeSelectedMeasures(interval: Interval): EditorState {
        val range = selectedMeasureRange ?: return this
        val base = pushUndo()
        val measures = base.melody.measures.toMutableList()
        for (i in range.first.coerceAtLeast(0)..range.last.coerceAtMost(measures.lastIndex)) {
            val m = measures[i]
            measures[i] = m.copy(
                events = m.events.map { e ->
                    if (e is Note) e.copy(pitch = e.pitch.transpose(interval)) else e
                },
            )
        }
        return base.copy(melody = base.melody.copy(measures = measures))
    }

    fun deleteSelectedMeasures(): EditorState {
        val range = selectedMeasureRange ?: return this
        val base = pushUndo()
        val remaining = base.melody.measures.filterIndexed { idx, _ -> idx !in range }
            .ifEmpty { listOf(Measure(emptyList())) }
        val maxIdx = remaining.lastIndex
        return base.copy(
            melody = base.melody.copy(measures = remaining),
            selectedMeasureRange = null,
            cursorMeasure = range.first.coerceIn(0, maxIdx),
            cursorEventIndex = 0,
        ).withAlignedVoices()
    }

    fun appendTranscribedMelody(transcribed: Melody, bpm: Int = tempoBpm): EditorState {
        if (!transcribed.hasTranscribedNotes()) return this
        val selectedTempo = bpm.coerceIn(30, 240)
        val base = pushUndo(includeTempo = selectedTempo != tempoBpm).setTempo(selectedTempo)
        val existing = base.melody.measures.filter { it.events.isNotEmpty() }
        val combined = (existing + transcribed.measures).ifEmpty { transcribed.measures }
        val maxIdx = combined.lastIndex
        return base.copy(
            melody = base.melody.copy(measures = combined),
            cursorMeasure = existing.size.coerceIn(0, maxIdx),
            cursorEventIndex = 0,
            loopStartMeasure = loopStartMeasure.coerceIn(0, maxIdx),
            loopEndMeasure = loopEndMeasure.coerceIn(0, maxIdx),
        ).withAlignedVoices()
    }

    fun toggleConcertPitchView(): EditorState = copy(concertPitchView = !concertPitchView)

    fun insertNote(soundingPitch: Pitch): EditorState {
        if (onLowerVoice) return viaLowerVoice { insertNote(soundingPitch, consumeRests = true) }
        return insertNote(soundingPitch, consumeRests = false)
    }

    private fun insertNote(soundingPitch: Pitch, consumeRests: Boolean): EditorState {
        val spelled = if (soundingPitch.alter != 0) {
            MusicTheory.spellPitch(soundingPitch.midi, melody.key, prevMidi = previousNoteMidi())
        } else {
            soundingPitch
        }
        return insertEvent(Note(spelled, effectiveDuration), consumeRests)
    }

    fun insertRest(): EditorState = insertEvent(Rest(effectiveDuration))

    /**
     * Avec [consumeRests] (voix 2), une note remplace les silences placés sous le curseur ;
     * ce qui reste du dernier silence est redécoupé en silences de valeurs valides.
     */
    private fun insertEvent(event: Event, consumeRests: Boolean = false): EditorState {
        if (onLowerVoice) return viaLowerVoice { insertEvent(event, consumeRests = true) }
        val base = pushUndo()
        val measures = base.melody.measures.toMutableList()
        var targetMeasure = base.cursorMeasure.coerceIn(0, (measures.size - 1).coerceAtLeast(0))
        if (measures.isEmpty()) {
            measures += Measure(emptyList())
            targetMeasure = 0
        }

        val currentMeasure = measures[targetMeasure]
        val currentTotal = currentMeasure.events.fold(Fraction.ZERO) { acc, e -> acc + e.length }
        val measureFull = base.melody.time.measureLength
        val insertIndex = base.cursorEventIndex.coerceIn(0, currentMeasure.events.size)

        // Si on insère en fin de mesure déjà pleine, on passe automatiquement à la mesure suivante.
        val result = if (insertIndex == currentMeasure.events.size &&
            currentTotal + event.length > measureFull &&
            currentTotal >= measureFull
        ) {
            val nextIndex = targetMeasure + 1
            if (nextIndex >= measures.size) {
                measures += Measure(listOf(event))
                base.copy(
                    melody = base.melody.copy(measures = measures),
                    cursorMeasure = nextIndex,
                    cursorEventIndex = 1,
                )
            } else {
                val nextMeasure = measures[nextIndex]
                measures[nextIndex] = nextMeasure.copy(events = listOf(event) + nextMeasure.events)
                base.copy(
                    melody = base.melody.copy(measures = measures),
                    cursorMeasure = nextIndex,
                    cursorEventIndex = 1,
                )
            }
        } else {
            val updatedEvents = currentMeasure.events.toMutableList().apply {
                val span = if (consumeRests && event is Note) restSpanAt(currentMeasure.events, insertIndex, event.length) else 0
                if (span > 0) {
                    val covered = currentMeasure.events.subList(insertIndex, insertIndex + span).fold(Fraction.ZERO) { acc, e -> acc + e.length }
                    repeat(span) { removeAt(insertIndex) }
                    addAll(insertIndex, listOf(event) + restsFor((covered - event.length).coerceAtLeast(Fraction.ZERO)))
                } else {
                    add(insertIndex, event)
                }
            }
            measures[targetMeasure] = currentMeasure.copy(events = updatedEvents)
            base.copy(
                melody = base.melody.copy(measures = measures),
                cursorMeasure = targetMeasure,
                cursorEventIndex = insertIndex + 1,
            )
        }
        return result.withAlignedVoices()
    }

    /** Nombre de silences simples consécutifs à partir de [from] à consommer pour couvrir [needed] (0 si aucun silence). */
    private fun restSpanAt(events: List<Event>, from: Int, needed: Fraction): Int {
        var covered = Fraction.ZERO
        var count = 0
        while (covered < needed) {
            val e = events.getOrNull(from + count) as? Rest ?: break
            if (e.tuplet != null) break
            covered += e.length
            count++
        }
        return count
    }

    fun deleteAtCursor(): EditorState {
        if (melody.measures.isEmpty()) return this
        if (onLowerVoice) return viaLowerVoice { deleteAtCursor() }
        val mIdx = cursorMeasure.coerceIn(0, melody.measures.lastIndex)
        val events = melody.measures[mIdx].events
        return when {
            cursorEventIndex > 0 && events.isNotEmpty() -> {
                val base = pushUndo()
                val removeIdx = (cursorEventIndex - 1).coerceIn(0, events.lastIndex)
                val updated = events.toMutableList().apply { removeAt(removeIdx) }
                val measures = base.melody.measures.toMutableList().apply {
                    this[mIdx] = this[mIdx].copy(events = updated)
                }
                base.copy(
                    melody = base.melody.copy(measures = measures),
                    cursorMeasure = mIdx,
                    cursorEventIndex = removeIdx,
                )
            }
            mIdx > 0 -> {
                val base = pushUndo()
                val measures = base.melody.measures.toMutableList()
                // Avec une voix 2, la mesure ne disparaît que si l'autre voix n'y a aucune note : elle la perd aussi.
                val other = base.lowerVoice
                val otherEvents = other?.measures?.getOrNull(mIdx)?.events
                var otherVoice = other
                if (events.isEmpty() && measures.size > 1 && (other == null || otherEvents?.none { it is Note } == true)) {
                    measures.removeAt(mIdx)
                    otherVoice = other?.copy(measures = other.measures.filterIndexed { i, _ -> i != mIdx })
                }
                val prevIdx = mIdx - 1
                base.copy(
                    melody = base.melody.copy(measures = measures),
                    lowerVoice = otherVoice,
                    cursorMeasure = prevIdx,
                    cursorEventIndex = measures[prevIdx].events.size,
                )
            }
            else -> this
        }
    }

    fun addMeasure(): EditorState {
        if (onLowerVoice) return viaLowerVoice { addMeasure() }
        val base = pushUndo()
        val measures = base.melody.measures + Measure(emptyList())
        return base.copy(
            melody = base.melody.copy(measures = measures),
            cursorMeasure = measures.lastIndex,
            cursorEventIndex = 0,
        ).withAlignedVoices()
    }

    fun setCursor(measureIndex: Int, eventIndex: Int): EditorState {
        if (melody.measures.isEmpty()) return this
        if (onLowerVoice) return viaLowerVoice { setCursor(measureIndex, eventIndex) }
        val m = measureIndex.coerceIn(0, melody.measures.lastIndex)
        val e = eventIndex.coerceIn(0, melody.measures[m].events.size)
        return copy(cursorMeasure = m, cursorEventIndex = e)
    }

    fun moveCursorLeft(): EditorState {
        if (melody.measures.isEmpty()) return this
        if (onLowerVoice) return viaLowerVoice { moveCursorLeft() }
        return if (cursorEventIndex > 0) {
            copy(cursorEventIndex = cursorEventIndex - 1)
        } else if (cursorMeasure > 0) {
            val prev = cursorMeasure - 1
            copy(cursorMeasure = prev, cursorEventIndex = melody.measures[prev].events.size)
        } else {
            this
        }
    }

    fun moveCursorRight(): EditorState {
        if (melody.measures.isEmpty()) return this
        if (onLowerVoice) return viaLowerVoice { moveCursorRight() }
        val currentSize = melody.measures[cursorMeasure].events.size
        return if (cursorEventIndex < currentSize) {
            copy(cursorEventIndex = cursorEventIndex + 1)
        } else if (cursorMeasure < melody.measures.lastIndex) {
            copy(cursorMeasure = cursorMeasure + 1, cursorEventIndex = 0)
        } else {
            this
        }
    }

    fun setDuration(duration: Fraction): EditorState = copy(selectedDuration = duration)

    fun toggleDotted(): EditorState = copy(dotted = !dotted)

    fun setTimeSignature(beats: Int, unit: Int, grouping: List<Int> = emptyList()): EditorState {
        val base = pushUndo()
        val next = TimeSignature(beats, unit, grouping)
        return base.mapVoices { it.copy(time = next) }
    }

    fun setKey(key: Key): EditorState {
        val base = pushUndo()
        return base.mapVoices { it.copy(key = key).respellPractical() }
    }

    /** Applique la tonalité estimée par le profil de Krumhansl-Schmuckler sans transposer les hauteurs MIDI. */
    fun applyDetectedKey(): EditorState {
        val inferred = MusicTheory.detectKey(melody)
        if (inferred == melody.key) return this
        val base = pushUndo()
        fun respelled(voice: Melody): Melody {
            val notes = voice.measures.flatMap { it.events }.filterIsInstance<Note>()
            var idx = 0
            val respelledMeasures = voice.measures.map { m ->
                m.copy(
                    events = m.events.map { e ->
                        if (e is Note) {
                            val prev = if (idx > 0) notes[idx - 1].pitch.midi else null
                            val next = if (idx + 1 < notes.size) notes[idx + 1].pitch.midi else null
                            idx++
                            e.copy(pitch = MusicTheory.spellPitch(e.pitch.midi, inferred, prev, next))
                        } else {
                            e
                        }
                    }
                )
            }
            return voice.copy(key = inferred, measures = respelledMeasures)
        }
        return base.mapVoices(::respelled)
    }

    fun transposeToKey(targetStep: Step, targetAlter: Int, direction: Direction = Direction.NEAREST): EditorState {
        val interval = Key.intervalBetweenTonics(melody.key, targetStep, targetAlter, direction)
        if (interval == Interval.UNISON) return this
        val base = pushUndo()
        return base.mapVoices { it.transposed(interval).respellPractical() }
    }

    /**
     * Monte ou descend toute la mélodie d'un nombre de demi-tons ([deltaSemitones], ex. -2, -1, +1, +2)
     * en choisissant automatiquement l'armure enharmonique la plus lisible sur le cycle des quintes.
     */
    fun transposeSemitones(deltaSemitones: Int): EditorState {
        if (deltaSemitones == 0) return this
        val base = pushUndo()
        val fromKey = base.melody.key
        val newFifths = ((fromKey.fifths + 7 * deltaSemitones + 6).mod(12)) - 6
        val targetKey = Key.fromFifths(newFifths, fromKey.mode)
        val tonicA = Pitch(fromKey.tonicStep, 4, fromKey.tonicAlter)
        val targetMidi = tonicA.midi + deltaSemitones
        val targetOctave = (targetMidi - targetKey.tonicStep.semitone - targetKey.tonicAlter).floorDiv(12) - 1
        val tonicB = Pitch(targetKey.tonicStep, targetOctave, targetKey.tonicAlter)
        val totalInterval = Interval.between(tonicA, tonicB)
        return base.mapVoices { it.transposed(totalInterval).respellPractical() }
    }

    fun transposeOctave(up: Boolean): EditorState {
        val base = pushUndo()
        val interval = if (up) Interval.OCTAVE else -Interval.OCTAVE
        return base.mapVoices { it.transposed(interval) }
    }

    /**
     * Décale la mélodie principale (voix 1, contrôlée par [issues]) de [octaveShift] octaves
     * en une seule opération annulable, sans modifier la voix 2 ni les réglages de saisie.
     */
    fun adaptRangeOctave(octaveShift: Int): EditorState {
        val shift = octaveShift.coerceIn(-4, 4)
        if (shift == 0) return this
        val interval = Interval(7 * shift, 12 * shift)
        return pushUndo().copy(melody = melody.transposed(interval))
    }

    /** Variante de [adaptRangeOctave] qui agit sur la voix active (utilisée par la barre de vérification). */
    fun adaptActiveVoiceRangeOctave(octaveShift: Int): EditorState =
        if (onLowerVoice) viaLowerVoice { adaptRangeOctave(octaveShift) } else adaptRangeOctave(octaveShift)

    fun setInstrument(instrument: Instrument?): EditorState = copy(instrument = instrument)

    fun setTempo(bpm: Int): EditorState = copy(tempoBpm = bpm.coerceIn(30, 240))

    fun toggleLoop(): EditorState {
        if (melody.measures.isEmpty()) return copy(loopEnabled = false, activePracticePlan = null, activePracticeStepIndex = 0)
        val maxIdx = melody.measures.lastIndex
        val start = loopStartMeasure.coerceIn(0, maxIdx)
        val end = if (!loopEnabled && loopEndMeasure < start) maxIdx else loopEndMeasure.coerceIn(start, maxIdx)
        return copy(
            loopEnabled = !loopEnabled,
            loopStartMeasure = start,
            loopEndMeasure = end,
            activePracticePlan = null,
            activePracticeStepIndex = 0,
        )
    }

    fun setLoopRange(startMeasure: Int, endMeasure: Int): EditorState {
        if (melody.measures.isEmpty()) return this
        val maxIdx = melody.measures.lastIndex
        val start = startMeasure.coerceIn(0, maxIdx)
        val end = endMeasure.coerceIn(start, maxIdx)
        return copy(
            loopStartMeasure = start,
            loopEndMeasure = end,
            activePracticePlan = null,
            activePracticeStepIndex = 0,
        )
    }

    fun setPlaybackSpeed(speed: Double): EditorState =
        copy(
            playbackSpeed = speed.coerceIn(0.25, 2.0),
            activePracticePlan = null,
            activePracticeStepIndex = 0,
        )

    fun startPracticePlan(plan: PracticeSessionPlan): EditorState {
        if (plan.isEmpty || melody.measures.isEmpty()) return this
        val step = plan.steps.first()
        val maxIdx = melody.measures.lastIndex
        val start = step.startMeasure.coerceIn(0, maxIdx)
        val end = step.endMeasure.coerceIn(start, maxIdx)
        return copy(
            activePracticePlan = plan,
            activePracticeStepIndex = 0,
            loopEnabled = true,
            loopStartMeasure = start,
            loopEndMeasure = end,
            playbackSpeed = step.speedFactor.coerceIn(0.25, 2.0),
        )
    }

    fun stepPracticePlan(delta: Int): EditorState {
        val plan = activePracticePlan ?: return this
        if (plan.isEmpty || melody.measures.isEmpty()) return clearPracticePlan()
        val nextIndex = (activePracticeStepIndex + delta).coerceIn(0, plan.steps.lastIndex)
        val step = plan.steps[nextIndex]
        val maxIdx = melody.measures.lastIndex
        val start = step.startMeasure.coerceIn(0, maxIdx)
        val end = step.endMeasure.coerceIn(start, maxIdx)
        return copy(
            activePracticeStepIndex = nextIndex,
            loopEnabled = true,
            loopStartMeasure = start,
            loopEndMeasure = end,
            playbackSpeed = step.speedFactor.coerceIn(0.25, 2.0),
        )
    }

    fun clearPracticePlan(): EditorState =
        copy(
            activePracticePlan = null,
            activePracticeStepIndex = 0,
            loopEnabled = false,
            playbackSpeed = 1.0,
        )

    fun toggleCountIn(): EditorState = copy(countInBeforePlayback = !countInBeforePlayback)

    fun toggleMetronomeDuringPlayback(): EditorState =
        copy(metronomeDuringPlayback = !metronomeDuringPlayback)

    fun setTunerReferenceA4Hz(hz: Double): EditorState =
        copy(tunerReferenceA4Hz = hz.coerceIn(415.0, 466.0))

    fun setNoteLyricBeforeCursor(lyric: String?): EditorState {
        if (melody.measures.isEmpty()) return this
        if (onLowerVoice) return viaLowerVoice { setNoteLyricBeforeCursor(lyric) }
        val mIdx = cursorMeasure.coerceIn(0, melody.measures.lastIndex)
        val targetIdx = cursorEventIndex - 1
        val events = melody.measures[mIdx].events
        val note = (if (targetIdx in events.indices) events[targetIdx] as? Note else null) ?: return this
        val cleaned = lyric?.trim()?.takeIf { it.isNotEmpty() }
        if (note.lyric == cleaned) return this
        val base = pushUndo()
        val updatedEvents = events.toMutableList().apply { this[targetIdx] = note.copy(lyric = cleaned) }
        val updatedMeasures = base.melody.measures.toMutableList().apply { this[mIdx] = this[mIdx].copy(events = updatedEvents) }
        return base.copy(melody = base.melody.copy(measures = updatedMeasures))
    }

    fun toggleBreathMarkBeforeCursor(): EditorState {
        if (melody.measures.isEmpty()) return this
        if (onLowerVoice) return viaLowerVoice { toggleBreathMarkBeforeCursor() }
        val mIdx = cursorMeasure.coerceIn(0, melody.measures.lastIndex)
        val targetIdx = cursorEventIndex - 1
        val events = melody.measures[mIdx].events
        val note = (if (targetIdx in events.indices) events[targetIdx] as? Note else null) ?: return this
        val base = pushUndo()
        val updatedEvents = events.toMutableList().apply { this[targetIdx] = note.copy(breathMark = !note.breathMark) }
        val updatedMeasures = base.melody.measures.toMutableList().apply { this[mIdx] = this[mIdx].copy(events = updatedEvents) }
        return base.copy(melody = base.melody.copy(measures = updatedMeasures))
    }

    /** Place le curseur juste après la note précédente (en sautant les silences). */
    fun moveToPreviousNote(): EditorState {
        if (melody.measures.isEmpty()) return this
        if (onLowerVoice) return viaLowerVoice { moveToPreviousNote() }
        var m = cursorMeasure.coerceIn(0, melody.measures.lastIndex)
        var idx = (cursorEventIndex - 2).coerceAtMost(melody.measures[m].events.lastIndex)
        while (m >= 0) {
            val events = melody.measures[m].events
            while (idx >= 0) {
                if (events[idx] is Note) return copy(cursorMeasure = m, cursorEventIndex = idx + 1)
                idx--
            }
            m--
            if (m >= 0) idx = melody.measures[m].events.lastIndex
        }
        return this
    }

    /** Place le curseur juste après la note suivante (en sautant les silences). */
    fun moveToNextNote(): EditorState {
        if (melody.measures.isEmpty()) return this
        if (onLowerVoice) return viaLowerVoice { moveToNextNote() }
        var m = cursorMeasure.coerceIn(0, melody.measures.lastIndex)
        var idx = cursorEventIndex.coerceAtLeast(0)
        while (m <= melody.measures.lastIndex) {
            val events = melody.measures[m].events
            while (idx < events.size) {
                if (events[idx] is Note) return copy(cursorMeasure = m, cursorEventIndex = idx + 1)
                idx++
            }
            m++
            idx = 0
        }
        return this
    }

    /** Sélectionne une note (la première disponible après ou avant le curseur) si aucune n'est active. */
    fun ensureNoteSelectedForLyrics(): EditorState {
        if (onLowerVoice) return viaLowerVoice { ensureNoteSelectedForLyrics() }
        if (noteBeforeCursor != null) return this
        val next = moveToNextNote()
        if (next.noteBeforeCursor != null) return next
        return moveToPreviousNote()
    }

    fun undo(): EditorState {
        if (undoStack.isEmpty()) return this
        val previous = undoStack.last()
        val currentSnapshot = EditorSnapshot(melody, cursorMeasure, cursorEventIndex, previous.tempoBpm?.let { tempoBpm }, lowerVoice, ignoredOutOfScalePitchClasses)
        return copy(
            melody = previous.melody,
            lowerVoice = previous.lowerVoice,
            ignoredOutOfScalePitchClasses = previous.ignoredOutOfScale,
            activeVoice = if (previous.lowerVoice == null) 0 else activeVoice,
            tempoBpm = previous.tempoBpm ?: tempoBpm,
            cursorMeasure = previous.cursorMeasure,
            cursorEventIndex = previous.cursorEventIndex,
            undoStack = undoStack.dropLast(1),
            redoStack = (redoStack + currentSnapshot).takeLast(50),
        )
    }

    fun redo(): EditorState {
        if (redoStack.isEmpty()) return this
        val next = redoStack.last()
        val currentSnapshot = EditorSnapshot(melody, cursorMeasure, cursorEventIndex, next.tempoBpm?.let { tempoBpm }, lowerVoice, ignoredOutOfScalePitchClasses)
        return copy(
            melody = next.melody,
            lowerVoice = next.lowerVoice,
            ignoredOutOfScalePitchClasses = next.ignoredOutOfScale,
            activeVoice = if (next.lowerVoice == null) 0 else activeVoice,
            tempoBpm = next.tempoBpm ?: tempoBpm,
            cursorMeasure = next.cursorMeasure,
            cursorEventIndex = next.cursorEventIndex,
            undoStack = (undoStack + currentSnapshot).takeLast(50),
            redoStack = redoStack.dropLast(1),
        )
    }

    fun clearAll(): EditorState {
        val base = pushUndo()
        return base.copy(
            melody = Melody(melody.key, melody.time, listOf(Measure(emptyList()))),
            lowerVoice = null,
            activeVoice = 0,
            cursorMeasure = 0,
            cursorEventIndex = 0,
        )
    }

    fun loadSampleMelody(): EditorState {
        val base = pushUndo()
        return base.copy(
            melody = sampleMelody(),
            lowerVoice = null,
            activeVoice = 0,
            cursorMeasure = 1,
            cursorEventIndex = 3,
        )
    }

    fun exportMusicXml(title: String = this.title.trim().ifBlank { "Mélodie Fredonne" }): String =
        MusicXmlCodec.export(melody = melody, instrument = instrument, title = title, lowerVoice = lowerVoice)

    fun exportMxl(title: String = this.title.trim().ifBlank { "Mélodie Fredonne" }): ByteArray =
        MxlArchive.packMusicXml(exportMusicXml(title))

    fun importMusicXml(xml: String): EditorState {
        val imported = MusicXmlCodec.importScore(xml)
        val importedMelody = imported.melody
        val importedInstrument = imported.instrument
        val base = pushUndo()
        return base.copy(
            melody = importedMelody,
            lowerVoice = imported.lowerVoice,
            activeVoice = 0,
            instrument = importedInstrument ?: base.instrument,
            cursorMeasure = 0,
            cursorEventIndex = 0,
        )
    }

    fun exportMidi(): ByteArray =
        MidiCodec.export(melody = melody, bpm = tempoBpm, instrument = instrument, lowerVoice = lowerVoice)

    fun importMelody(imported: Melody): EditorState {
        val base = pushUndo()
        return base.copy(
            melody = imported,
            lowerVoice = null,
            activeVoice = 0,
            cursorMeasure = 0,
            cursorEventIndex = 0,
        )
    }

    fun importMidi(bytes: ByteArray): EditorState {
        val (importedMelody, importedBpm) = MidiCodec.import(bytes)
        val base = pushUndo()
        return base.copy(
            melody = importedMelody,
            lowerVoice = null,
            activeVoice = 0,
            tempoBpm = importedBpm,
            cursorMeasure = 0,
            cursorEventIndex = 0,
        )
    }

    fun exportPdf(
        title: String = this.title.trim().ifBlank { tr("Partition Fredonne", "Fredonne score") },
        options: PdfOptions = PdfOptions(),
        languageCode: String = Strings.language.code,
    ): ByteArray =
        ScorePdfGenerator.generate(
            melody = melody,
            instrument = instrument,
            tempoBpm = tempoBpm,
            title = title,
            lowerVoice = lowerVoice,
            options = options,
            languageCode = languageCode,
            capoFret = capoFret,
        )

    fun exportAbc(title: String = this.title.trim().ifBlank { "Partition Fredonne" }): String =
        AbcCodec.encode(melody = melody, instrument = instrument, tempoBpm = tempoBpm, title = title)

    fun exportShareCode(): String =
        AbcCodec.encode(melody = melody, instrument = instrument, tempoBpm = tempoBpm)

    fun importShareCode(code: String): EditorState {
        val shared = ShareCodec.decodeAny(code)
        val base = pushUndo()
        return base.copy(
            melody = shared.melody,
            lowerVoice = null,
            activeVoice = 0,
            instrument = shared.instrument,
            tempoBpm = shared.tempoBpm,
            cursorMeasure = 0,
            cursorEventIndex = 0,
        )
    }

    /** Remplace la mélodie par une transcription (fredonnement) ; annulable comme les autres modifications. */
    fun applyTranscribedMelody(transcribed: Melody, bpm: Int = tempoBpm): EditorState {
        if (!transcribed.hasTranscribedNotes()) return this
        val selectedTempo = bpm.coerceIn(30, 240)
        val base = pushUndo(includeTempo = selectedTempo != tempoBpm).setTempo(selectedTempo)
        val maxIdx = transcribed.measures.lastIndex
        val clampedLoopStart = loopStartMeasure.coerceIn(0, maxIdx)
        val clampedLoopEnd = loopEndMeasure.coerceIn(clampedLoopStart, maxIdx)
        return base.copy(
            melody = transcribed,
            lowerVoice = null,
            activeVoice = 0,
            cursorMeasure = 0,
            cursorEventIndex = 0,
            loopStartMeasure = clampedLoopStart,
            loopEndMeasure = clampedLoopEnd,
        )
    }

    companion object {
        fun defaultMelody(): Melody = Melody(
            key = Key(Step.C, 0, Mode.MAJOR),
            time = TimeSignature(4, 4),
            measures = listOf(Measure(emptyList())),
        )

        fun sampleMelody(): Melody = Melody(
            key = Key(Step.C, 0, Mode.MAJOR),
            time = TimeSignature(4, 4),
            measures = listOf(
                Measure(
                    listOf(
                        Note(Pitch(Step.C, 4), Durations.QUARTER),
                        Note(Pitch(Step.D, 4), Durations.QUARTER),
                        Note(Pitch(Step.E, 4), Durations.QUARTER),
                        Note(Pitch(Step.C, 4), Durations.QUARTER),
                    )
                ),
                Measure(
                    listOf(
                        Note(Pitch(Step.E, 4), Durations.QUARTER),
                        Note(Pitch(Step.F, 4), Durations.QUARTER),
                        Note(Pitch(Step.G, 4), Durations.HALF),
                    )
                ),
            ),
        )
    }
}
