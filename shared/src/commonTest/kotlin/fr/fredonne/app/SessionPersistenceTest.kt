package fr.fredonne.app

import fr.fredonne.core.music.Articulation
import fr.fredonne.core.music.Durations
import fr.fredonne.core.music.DynamicMark
import fr.fredonne.core.music.Instruments
import fr.fredonne.core.music.Key
import fr.fredonne.core.music.Measure
import fr.fredonne.core.music.Melody
import fr.fredonne.core.music.Mode
import fr.fredonne.core.music.Note
import fr.fredonne.core.music.Pitch
import fr.fredonne.core.music.Rest
import fr.fredonne.core.music.Step
import fr.fredonne.core.music.TimeSignature
import fr.fredonne.core.music.Tuplet
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private class FakeSessionStore(var content: String? = null) : SessionStore {
    var writes = 0
    var asideCalls = 0
    var asideContent: String? = null
    var failReads = 0

    override fun read(): String? {
        if (failReads > 0) {
            failReads--
            throw IllegalStateException("lecture impossible")
        }
        return content
    }
    override fun write(text: String) {
        writes++
        content = text
    }
    override fun setAsideCorrupt() {
        asideCalls++
        asideContent = content
        content = null
    }
}

private class FakeLibraryStore : ScoreLibraryStore {
    val files = mutableMapOf<String, String>()
    var failWrites = false
    private var ids = 0

    override fun list(): List<SavedScoreRecord> = files.map { SavedScoreRecord(it.key, 0L, it.value) }
    override fun read(id: String): String? = files[id]
    override fun write(id: String, text: String) {
        check(!failWrites) { "disque plein" }
        files[id] = text
    }
    override fun delete(id: String): Boolean {
        files.remove(id)
        return true
    }
    override fun newId(): String = "score_${++ids}"
}

class SessionPersistenceTest {

    /** Partition non triviale : altérations, silence, triolet, paroles avec caractères spéciaux, respiration. */
    private fun richState(): EditorState {
        val melody = Melody(
            key = Key(Step.E, -1, Mode.MINOR),
            time = TimeSignature(6, 8),
            measures = listOf(
                Measure(
                    listOf(
                        Note(Pitch(Step.F, 4, 1), Durations.EIGHTH, lyric = "la\ttab \\ et\nligne"),
                        Note(Pitch(Step.B, 3, -1), Durations.dotted(Durations.QUARTER), breathMark = true),
                        Rest(Durations.EIGHTH),
                    ),
                ),
                Measure(
                    listOf(
                        Note(Pitch(Step.G, 4, 2), Durations.EIGHTH, tuplet = Tuplet(3, 2)),
                        Rest(Durations.QUARTER, tuplet = Tuplet(3, 2)),
                    ),
                ),
                Measure(emptyList()),
            ),
        )
        return EditorState(
            melody = melody,
            instrument = Instruments.CLARINET_BB,
            selectedDuration = Durations.EIGHTH,
            dotted = true,
            cursorMeasure = 1,
            cursorEventIndex = 2,
            tempoBpm = 132,
            loopEnabled = true,
            loopStartMeasure = 0,
            loopEndMeasure = 1,
            playbackSpeed = 0.75,
            tunerReferenceA4Hz = 442.0,
        ).transposeSemitones(2)
    }

    @Test
    fun `sauvegarde puis rechargement retrouvent toute la partition`() {
        val store = FakeSessionStore()
        val repository = SessionRepository(store)
        val original = richState()

        assertTrue(repository.save(original))
        val reloaded = assertNotNull(SessionRepository(store).load())

        assertEquals(original.copy(undoStack = emptyList(), redoStack = emptyList()), reloaded)
        assertEquals(original.melody.key, reloaded.melody.key)
        assertEquals(6, reloaded.melody.time.beats)
        assertEquals("la\ttab \\ et\nligne", (reloaded.melody.measures[0].events[0] as Note).lyric)
    }

    @Test
    fun `une partition par defaut fait aussi l aller-retour`() {
        val store = FakeSessionStore()
        val repository = SessionRepository(store)
        repository.save(EditorState())
        assertEquals(EditorState(), repository.load())
    }

    @Test
    fun `sans fichier le chargement renvoie null sans rien mettre de cote`() {
        val store = FakeSessionStore()
        assertNull(SessionRepository(store).load())
        assertEquals(0, store.asideCalls)
    }

    @Test
    fun `fichier corrompu donne une partition vide et le fichier est mis de cote`() {
        val garbage = listOf(
            "n'importe quoi",
            "fredonne-session\t99\nkey\tC\t0\tM\ntime\t4\t4\n",
            "fredonne-session\t1\nkey\tC\t0\tM\n",
            "fredonne-session\t1\nkey\tZ\t0\tM\ntime\t4\t4\nmeasure\n",
            "fredonne-session\t1\nkey\tC\t0\tM\ntime\t4\t4\nmeasure\nN\tC\t4\t0\t1\t0\t0\t0\t0\t\n",
            "fredonne-session\t1\nkey\tC\t0\tM\ntime\t4\t4\nN\tC\t4\t0\t1\t4\t0\t0\t0\t\n",
        )
        for (content in garbage) {
            val store = FakeSessionStore(content)
            assertNull(SessionRepository(store).load(), content)
            assertEquals(1, store.asideCalls, content)
            assertEquals(content, store.asideContent)
        }
    }

    @Test
    fun `une mise de cote qui echoue ne fait pas planter le chargement`() {
        val store = object : SessionStore {
            override fun read() = "corrompu"
            override fun write(text: String) = Unit
            override fun setAsideCorrupt() = throw IllegalStateException("disque en lecture seule")
        }
        assertNull(SessionRepository(store).load())
    }

    @Test
    fun `une ecriture qui echoue est signalee sans exception`() {
        val store = object : SessionStore {
            override fun read(): String? = null
            override fun write(text: String) = throw IllegalStateException("disque plein")
            override fun setAsideCorrupt() = Unit
        }
        assertFalse(SessionRepository(store).save(EditorState()))
    }

    @Test
    fun `les lignes inconnues sont ignorees et le curseur est ramene dans la partition`() {
        val text = EditorSessionCodec.encode(EditorState()) + "champ-futur\tvaleur\n"
        val withBadCursor = text.replace(Regex("cursor\t\\d+\t\\d+"), "cursor\t40\t40")
        val state = EditorSessionCodec.decode(withBadCursor)
        assertTrue(state.cursorMeasure in state.melody.measures.indices)
        assertTrue(state.cursorEventIndex <= state.melody.measures[state.cursorMeasure].events.size)
    }

    private fun draft(tempo: Int = 90) = EditorState(
        melody = EditorState.defaultMelody().copy(
            measures = listOf(Measure(listOf(Note(Pitch(Step.G, 4), Durations.QUARTER)))),
        ),
        tempoBpm = tempo,
    )

    private fun autosaver(session: SessionStore, library: ScoreLibraryStore) =
        ScoreAutosaver(SessionRepository(session), ScoreLibraryRepository(library))

    @Test
    fun `un brouillon garde la meme entree apres redemarrage`() {
        val session = FakeSessionStore()
        val library = FakeLibraryStore()

        val first = autosaver(session, library).save(CurrentScore(null, draft()))
        assertTrue(first.saved)
        val restarted = autosaver(session, library)
        val restored = assertNotNull(restarted.restore())
        assertEquals(first.score.id, restored.id)
        assertTrue(restarted.save(restored.copy(state = draft(tempo = 120))).saved)

        assertEquals(1, library.files.size)
        assertEquals(120, ScoreLibraryRepository(library).load(assertNotNull(restored.id))?.tempoBpm)
    }

    @Test
    fun `une partition vide ou l exemple intact ne creent pas d entree`() {
        val library = FakeLibraryStore()
        val autosaver = autosaver(FakeSessionStore(), library)

        assertNull(autosaver.save(CurrentScore(null, EditorState())).score.id)
        assertNull(autosaver.save(CurrentScore(null, EditorState().loadSampleMelody())).score.id)
        assertTrue(library.files.isEmpty())
    }

    @Test
    fun `changer de partition conserve le brouillon quitte`() {
        val session = FakeSessionStore()
        val library = FakeLibraryStore()
        val autosaver = autosaver(session, library)

        val result = autosaver.switch(CurrentScore(null, draft()), CurrentScore(null, EditorState()))

        assertTrue(result.saved)
        assertNull(result.score.id)
        assertEquals(1, library.files.size)
        assertEquals(EditorState(), autosaver.restore()?.state)
    }

    @Test
    fun `un echec d ecriture bloque le changement de partition`() {
        val session = FakeSessionStore()
        val library = FakeLibraryStore()
        val autosaver = autosaver(session, library)
        library.failWrites = true

        val result = autosaver.switch(CurrentScore(null, draft()), CurrentScore(null, EditorState()))

        assertFalse(result.saved)
        assertEquals(draft(), result.score.state)
        assertEquals(result.score, autosaver.restore())

        library.failWrites = false
        assertTrue(autosaver.save(result.score).saved)
        assertEquals(setOf(result.score.id), library.files.keys.toSet<String?>())
    }

    @Test
    fun `sans session ecrite aucune entree n est creee`() {
        val session = object : SessionStore {
            override fun read(): String? = null
            override fun write(text: String) = throw IllegalStateException("disque plein")
            override fun setAsideCorrupt() = Unit
        }
        val library = FakeLibraryStore()

        assertFalse(autosaver(session, library).save(CurrentScore(null, draft())).saved)
        assertTrue(library.files.isEmpty())
    }

    @Test
    fun `supprimer la partition ouverte ne la recree pas`() {
        val session = FakeSessionStore()
        val library = FakeLibraryStore()
        val autosaver = autosaver(session, library)
        val open = autosaver.save(CurrentScore(null, draft())).score

        val result = autosaver.delete(assertNotNull(open.id), open, EditorState())

        assertTrue(result.saved)
        assertEquals(CurrentScore(null, EditorState()), result.score)
        val restarted = autosaver(session, library)
        assertTrue(restarted.save(assertNotNull(restarted.restore())).saved)
        assertTrue(library.files.isEmpty())
    }

    @Test
    fun `une ancienne session sans identifiant reprend l entree identique`() {
        val session = FakeSessionStore(EditorSessionCodec.encode(draft()))
        val library = FakeLibraryStore()
        library.write("ancienne", EditorSessionCodec.encode(draft()))

        assertEquals("ancienne", autosaver(session, library).restore()?.id)
    }

    @Test
    fun `la voix 2 fait l aller-retour avec sa voix active`() {
        val base = EditorState().enableLowerVoice()
        val upper = base.setCursor(0, 0).insertNote(Pitch(Step.C, 4, 0))
        val lowerEdit = upper.selectVoice(1).setCursor(0, 0).insertNote(Pitch(Step.E, 3, 0))
        val restored = EditorSessionCodec.decode(EditorSessionCodec.encode(lowerEdit))
        assertEquals(lowerEdit.melody, restored.melody)
        assertEquals(lowerEdit.lowerVoice, restored.lowerVoice)
        assertEquals(1, restored.activeVoice)
        assertEquals(lowerEdit.cursorEventIndex, restored.cursorEventIndex)
    }

    @Test
    fun `sans voix 2 le document est inchangé et se relit sans voix 2`() {
        val text = EditorSessionCodec.encode(EditorState())
        assertFalse(text.contains("measure2"))
        assertFalse(text.contains("voice"))
        val restored = EditorSessionCodec.decode(text)
        assertNull(restored.lowerVoice)
        assertEquals(0, restored.activeVoice)
    }

    @Test
    fun `une voix 2 trop courte est complétée de silences à la lecture`() {
        val text = EditorSessionCodec.encode(EditorState().addMeasure()) +
            "measure2\nR2\t1\t1\t0\t0\n"
        val restored = EditorSessionCodec.decode(text)
        assertEquals(2, restored.lowerVoice!!.measures.size)
        assertEquals(listOf(Rest(Durations.WHOLE)), restored.lowerVoice!!.measures[1].events)
    }

    @Test
    fun `une erreur de lecture au demarrage ne fait pas ecraser la session par un brouillon vide`() {
        val original = EditorSessionCodec.encode(draft(tempo = 108))
        val session = FakeSessionStore(original).apply { failReads = 1 }
        val library = FakeLibraryStore()
        val autosaver = autosaver(session, library)

        assertNull(autosaver.restore())
        assertEquals(0, session.asideCalls)

        val blankSave = autosaver.save(CurrentScore(null, EditorState()))
        assertFalse(blankSave.saved)
        assertEquals(0, session.writes)
        assertEquals(original, session.content)

        val recovered = assertNotNull(autosaver.restore())
        assertEquals(108, recovered.state.tempoBpm)
    }

    @Test
    fun `apres un echec d ecriture puis reessai la partition garde son identifiant et sa derniere version`() {
        val session = FakeSessionStore()
        val library = FakeLibraryStore()
        val autosaver = autosaver(session, library)

        val first = autosaver.save(CurrentScore(null, draft(tempo = 96)))
        assertTrue(first.saved)
        val id = assertNotNull(first.score.id)

        library.failWrites = true
        val failed = autosaver.save(CurrentScore(id, draft(tempo = 128)))
        assertFalse(failed.saved)
        assertEquals(id, failed.score.id)

        library.failWrites = false
        val retried = autosaver.save(failed.score)
        assertTrue(retried.saved)
        assertEquals(id, retried.score.id)
        assertEquals(1, library.files.size)
        assertEquals(128, ScoreLibraryRepository(library).load(id)?.tempoBpm)
        assertEquals(128, autosaver.restore()?.state?.tempoBpm)
    }

    @Test
    fun `apres recreation sur disque plein la derniere version n est pas perdue`() {
        val session = FakeSessionStore()
        val library = FakeLibraryStore()
        var full = false
        val disk = object : SessionStore by session {
            override fun write(text: String) {
                check(!full) { "disque plein" }
                session.write(text)
            }
        }
        val first = ScoreAutosaver(SessionRepository(disk), ScoreLibraryRepository(library))
        val saved = first.save(CurrentScore(null, draft())).score
        val edited = saved.state.copy(tempoBpm = 72)

        full = true
        assertFalse(first.save(saved.copy(state = edited)).saved)

        // Activité recréée, puis de la place se libère : le réessai annonce « Enregistré ».
        val second = ScoreAutosaver(SessionRepository(disk), ScoreLibraryRepository(library))
        val kept = unsavedSession(CurrentScore(saved.id, edited), lastWriteFailed = true)
        val restored = assertNotNull(second.restore(kept))
        full = false
        val retry = second.save(restored)

        assertTrue(retry.saved)
        assertEquals(saved.id, retry.score.id)
        assertEquals(72, retry.score.state.tempoBpm)
        assertEquals(72, assertNotNull(autosaver(session, library).restore()).state.tempoBpm)
        assertTrue(library.files.getValue(assertNotNull(saved.id)).contains("tempo\t72"))
    }

    @Test
    fun `rien n est garde hors du disque sans echec ni contenu`() {
        assertNull(unsavedSession(CurrentScore("score_1", draft()), lastWriteFailed = false))
        assertNull(unsavedSession(CurrentScore(null, EditorState()), lastWriteFailed = true))
    }

    @Test
    fun `une copie illisible laisse reprendre la session du disque`() {
        val session = FakeSessionStore()
        val library = FakeLibraryStore()
        val saved = autosaver(session, library).save(CurrentScore(null, draft())).score

        assertEquals(saved.id, autosaver(session, library).restore("abime")?.id)
    }

    @Test
    fun `une ecriture refusee a l arrivee garde la partition quittee`() {
        val session = FakeSessionStore()
        val library = FakeLibraryStore()
        var refused: String? = null
        val shelf = object : ScoreLibraryStore by library {
            override fun write(id: String, text: String) {
                check(id != refused) { "disque plein" }
                library.write(id, text)
            }
        }
        val autosaver = autosaver(session, shelf)
        val origin = autosaver.save(CurrentScore(null, draft(72))).score
        val target = autosaver.save(CurrentScore("score_b", draft(120))).score
        autosaver.save(origin)
        val targetText = library.files.getValue("score_b")

        refused = "score_b"
        val result = autosaver.switch(origin, target.copy(state = target.state.copy(tempoBpm = 60)))

        assertFalse(result.saved)
        assertEquals(origin, result.score)
        assertEquals(origin, autosaver(session, shelf).restore())
        assertEquals(targetText, library.files.getValue("score_b"))
    }

    @Test
    fun `une prise silencieuse ou annulee apres coup laisse la partition enregistree intacte`() {
        val session = FakeSessionStore()
        val library = FakeLibraryStore()
        val autosaver = autosaver(session, library)
        val saved = autosaver.save(CurrentScore(null, draft())).score
        val before = library.files.getValue(assertNotNull(saved.id))

        val silence = transcribeHumSamples(FloatArray(16_000), 90, TimeSignature(4, 4), saved.state.melody.key)
        assertEquals(HumTranscriptionOutcome.Silent, silence)

        // Prise appliquée puis annulée : le disque retrouve exactement l'ancienne version.
        val take = EditorState.defaultMelody().copy(
            measures = listOf(Measure(listOf(Note(Pitch(Step.B, 4), Durations.HALF)))),
        )
        val applied = saved.state.applyTranscribedMelody(take)
        autosaver.save(saved.copy(state = applied))
        autosaver.save(saved.copy(state = applied.undo()))

        assertEquals(before, library.files.getValue(saved.id!!))
        assertEquals(saved.state.melody, autosaver(session, library).restore()?.state?.melody)
    }

    @Test
    fun `un echec de lecture au demarrage n empeche pas d ouvrir une partition de la bibliotheque`() {
        val session = FakeSessionStore(EditorSessionCodec.encode(draft(tempo = 90))).apply { failReads = 1 }
        val library = FakeLibraryStore()
        library.write("existant", EditorSessionCodec.encode(draft(tempo = 112)))
        val autosaver = autosaver(session, library)

        assertNull(autosaver.restore())
        val switched = autosaver.switch(
            CurrentScore(null, EditorState()),
            CurrentScore("existant", draft(tempo = 112)),
        )
        assertTrue(switched.saved)
        assertEquals("existant", switched.score.id)
        assertEquals(112, autosaver.restore()?.state?.tempoBpm)
    }

    @Test
    fun `les nouveaux champs de note mesure et editeur font l aller-retour`() {
        val melody = Melody(
            key = Key(Step.G, 0, Mode.MAJOR),
            time = TimeSignature(4, 4),
            measures = listOf(
                Measure(
                    events = listOf(
                        Note(
                            pitch = Pitch(Step.F, 4, 0),
                            written = Durations.QUARTER,
                            keepAccidental = true,
                            tieStart = true,
                            slurStart = true,
                            articulation = Articulation.STACCATO,
                            dynamic = DynamicMark.MF,
                            chordSymbol = "G7",
                        ),
                        Note(
                            pitch = Pitch(Step.F, 4, 0),
                            written = Durations.QUARTER,
                            slurEnd = true,
                            articulation = Articulation.ACCENT,
                        ),
                        Rest(Durations.HALF),
                    ),
                    repeatStart = true,
                    repeatEnd = true,
                    voltaEnding = 1,
                    rehearsalMark = "B",
                ),
            ),
        )
        val original = EditorState(
            title = "Test Persistance",
            melody = melody,
            ignoredOutOfScalePitchClasses = setOf(5, 10),
            scaleCheckEnabled = false,
            capoFret = 3,
            reverbLevel = 0.2f,
            humanizePlayback = true,
        )

        val encoded = EditorSessionCodec.encode(original)
        val decoded = EditorSessionCodec.decode(encoded)

        assertEquals(original, decoded)
        val m = decoded.melody.measures.single()
        assertTrue(m.repeatStart)
        assertTrue(m.repeatEnd)
        assertEquals(1, m.voltaEnding)
        assertEquals("B", m.rehearsalMark)
        val n0 = m.events[0] as Note
        assertTrue(n0.keepAccidental)
        assertTrue(n0.tieStart)
        assertTrue(n0.slurStart)
        assertEquals(Articulation.STACCATO, n0.articulation)
        assertEquals(DynamicMark.MF, n0.dynamic)
        assertEquals("G7", n0.chordSymbol)
        val n1 = m.events[1] as Note
        assertTrue(n1.slurEnd)
        assertEquals(Articulation.ACCENT, n1.articulation)
        assertEquals(setOf(5, 10), decoded.ignoredOutOfScalePitchClasses)
        assertFalse(decoded.scaleCheckEnabled)
        assertEquals(3, decoded.capoFret)
        assertEquals(0.2f, decoded.reverbLevel)
        assertTrue(decoded.humanizePlayback)
    }

    @Test
    fun `les metadonnees de mesure de la voix 2 font l aller-retour`() {
        val upper = Melody(
            key = Key(Step.C, 0, Mode.MAJOR),
            time = TimeSignature(4, 4),
            measures = listOf(Measure(listOf(Note(Pitch(Step.C, 4), Durations.WHOLE)))),
        )
        val lower = Melody(
            key = Key(Step.C, 0, Mode.MAJOR),
            time = TimeSignature(4, 4),
            measures = listOf(
                Measure(
                    events = listOf(Note(Pitch(Step.E, 3), Durations.WHOLE)),
                    repeatStart = true,
                    repeatEnd = true,
                    voltaEnding = 2,
                    rehearsalMark = "V2",
                ),
            ),
        )
        val original = EditorState(melody = upper, lowerVoice = lower, activeVoice = 1)
        val decoded = EditorSessionCodec.decode(EditorSessionCodec.encode(original))
        val m2 = assertNotNull(decoded.lowerVoice).measures.single()
        assertTrue(m2.repeatStart)
        assertTrue(m2.repeatEnd)
        assertEquals(2, m2.voltaEnding)
        assertEquals("V2", m2.rehearsalMark)
    }

    @Test
    fun `ignorer une classe de hauteur est annule et retabli`() {
        val initial = EditorState(
            melody = Melody(
                key = Key(Step.C, 0, Mode.MAJOR),
                time = TimeSignature(4, 4),
                measures = listOf(Measure(listOf(Note(Pitch(Step.F, 4, 1), Durations.WHOLE)))),
            ),
        )
        val ignored = initial.ignoreOutOfScalePitchClass(Pitch(Step.F, 4, 1).midi.mod(12))
        assertEquals(setOf(6), ignored.ignoredOutOfScalePitchClasses)
        val undone = ignored.undo()
        assertTrue(undone.ignoredOutOfScalePitchClasses.isEmpty())
        val redone = undone.redo()
        assertEquals(setOf(6), redone.ignoredOutOfScalePitchClasses)
    }

    @Test
    fun `la barre de verification cible la voix active et ses corrections`() {
        val upper = Melody(
            key = Key(Step.C, 0, Mode.MAJOR),
            time = TimeSignature(4, 4),
            measures = listOf(Measure(listOf(Note(Pitch(Step.C, 4), Durations.WHOLE)))),
        )
        val lower = Melody(
            key = Key(Step.C, 0, Mode.MAJOR),
            time = TimeSignature(4, 4),
            measures = listOf(Measure(listOf(Note(Pitch(Step.F, 4, 1), Durations.WHOLE)))),
        )
        val onV2 = EditorState(melody = upper, lowerVoice = lower, activeVoice = 1, instrument = Instruments.FLUTE)
        assertTrue(onV2.activeVoiceIssues.any { it is fr.fredonne.core.music.OutOfScaleNote })
        val ignoredV2 = onV2.ignoreOutOfScaleNote(0, 0)
        assertFalse((ignoredV2.melody.measures[0].events[0] as Note).keepAccidental)
        assertTrue((ignoredV2.lowerVoice!!.measures[0].events[0] as Note).keepAccidental)
        val shiftedV2 = onV2.adaptActiveVoiceRangeOctave(-1)
        assertEquals(Pitch(Step.C, 4), (shiftedV2.melody.measures[0].events[0] as Note).pitch)
        assertEquals(Pitch(Step.F, 3, 1), (shiftedV2.lowerVoice!!.measures[0].events[0] as Note).pitch)
    }

    @Test
    fun `isScrollableKeyDrag distingue appui court et defilement`() {
        assertFalse(isScrollableKeyDrag(dx = 4f, dy = 2f, startScroll = 0, currentScroll = 0, consumed = false, touchSlopPx = 12f))
        assertTrue(isScrollableKeyDrag(dx = 15f, dy = 0f, startScroll = 0, currentScroll = 0, consumed = false, touchSlopPx = 12f))
        assertTrue(isScrollableKeyDrag(dx = 0f, dy = 14f, startScroll = 0, currentScroll = 0, consumed = false, touchSlopPx = 12f))
        assertTrue(isScrollableKeyDrag(dx = 1f, dy = 0f, startScroll = 0, currentScroll = 8, consumed = false, touchSlopPx = 12f))
        assertTrue(isScrollableKeyDrag(dx = 1f, dy = 0f, startScroll = 0, currentScroll = 0, consumed = true, touchSlopPx = 12f))
    }

    @Test
    fun `deux doigts qui se chevauchent saisissent deux notes`() {
        val taps = KeyTapTracker(touchSlopPx = 8f)
        taps.down(1L, 60, 10f, 10f, scroll = 0)
        taps.down(2L, 62, 60f, 10f, scroll = 0)
        assertEquals(60, taps.update(1L, 10f, 10f, 0, consumed = false, released = true))
        assertEquals(62, taps.pressedMidi)
        assertEquals(62, taps.update(2L, 61f, 10f, 0, consumed = false, released = true))
        assertEquals(null, taps.pressedMidi)
    }

    @Test
    fun `un balayage ne saisit aucune note`() {
        val taps = KeyTapTracker(touchSlopPx = 8f)
        taps.down(1L, 60, 100f, 10f, scroll = 0)
        assertEquals(null, taps.update(1L, 80f, 10f, 0, consumed = false, released = false))
        assertEquals(null, taps.update(1L, 80f, 10f, 0, consumed = false, released = true))
    }
}

