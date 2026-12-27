package fr.fredonne.app

import fr.fredonne.core.music.Durations
import fr.fredonne.core.music.Key
import fr.fredonne.core.music.Measure
import fr.fredonne.core.music.Melody
import fr.fredonne.core.music.Mode
import fr.fredonne.core.music.Note
import fr.fredonne.core.music.Pitch
import fr.fredonne.core.music.Step
import fr.fredonne.core.music.TimeSignature
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ScoreSessionCoordinatorTest {

    private class MemorySessionStore : SessionStore {
        @Volatile var content: String? = null
        override fun read(): String? = content
        override fun write(text: String) { content = text }
        override fun setAsideCorrupt() { content = null }
    }

    private class MemoryLibraryStore : ScoreLibraryStore {
        private val data = linkedMapOf<String, String>()
        private val next = AtomicInteger(1)
        @Synchronized override fun list(): List<SavedScoreRecord> =
            data.map { (id, text) -> SavedScoreRecord(id, 1L, text) }
        @Synchronized override fun read(id: String): String? = data[id]
        @Synchronized override fun write(id: String, text: String) { data[id] = text }
        @Synchronized override fun delete(id: String): Boolean = data.remove(id) != null
        override fun newId(): String = "id-${next.getAndIncrement()}"
    }

    private fun scoreState(title: String, step: Step): EditorState = EditorState(
        title = title,
        melody = Melody(
            key = Key(Step.C, 0, Mode.MAJOR),
            time = TimeSignature(4, 4),
            measures = listOf(Measure(listOf(Note(Pitch(step, 4), Durations.WHOLE)))),
        ),
    )

    @Test
    fun `un renommage lance pendant le changement vers B n ecrase pas B`() = runBlocking {
        val sessionStore = MemorySessionStore()
        val libraryStore = MemoryLibraryStore()
        val trashStore = MemoryLibraryStore()
        val sessionRepo = SessionRepository(sessionStore)
        val libraryRepo = ScoreLibraryRepository(libraryStore, trashStore)
        val autosaver = ScoreAutosaver(sessionRepo, libraryRepo)

        val stateA = scoreState("A", Step.C)
        val stateB = scoreState("B", Step.G)
        libraryRepo.write("a", stateA)
        libraryRepo.write("b", stateB)
        sessionRepo.save(stateA, "a")

        val switchStarted = CompletableDeferred<Unit>()
        val releaseSwitch = CompletableDeferred<Unit>()
        var current = CurrentScore("a", stateA)

        val coordinator = ScoreSessionCoordinator(autosaver, libraryRepo::newId) { block ->
            withContext(Dispatchers.Default) {
                if (!switchStarted.isCompleted) {
                    switchStarted.complete(Unit)
                    releaseSwitch.await()
                }
                block()
            }
        }

        val switchJob = async(Dispatchers.Default) {
            coordinator.switchTo(
                persistenceEnabled = true,
                readCurrent = { current },
                next = CurrentScore("b", stateB),
                onApplied = { res ->
                    if (res.saved) current = res.score
                },
            )
        }
        switchStarted.await()

        val renameJob = async(Dispatchers.Default, start = CoroutineStart.UNDISPATCHED) {
            coordinator.saveCurrent(
                expectedId = "a",
                expectedContent = stateA,
                trimmedTitle = "Renommé A",
                asNew = false,
                persistenceEnabled = true,
                canPersist = { true },
                readCurrent = { current },
                onStateUpdated = { current = it },
                onSaved = { res -> current = res.score },
            )
        }

        releaseSwitch.complete(Unit)
        switchJob.await()
        val renameResult = renameJob.await()

        assertNull(renameResult)
        assertEquals("b", current.id)
        assertEquals("B", current.state.title)
        assertEquals(Step.G, (current.state.melody.measures[0].events[0] as Note).pitch.step)
        val persistedB = assertNotNull(libraryRepo.list().firstOrNull { it.id == "b" })
        assertEquals("B", persistedB.state.title)
        assertEquals(Step.G, (persistedB.state.melody.measures[0].events[0] as Note).pitch.step)
    }

    @Test
    fun `supprimer B pendant son ouverture evalue wasOpen sous verrou et evite de la recreer`() = runBlocking {
        val sessionStore = MemorySessionStore()
        val libraryStore = MemoryLibraryStore()
        val trashStore = MemoryLibraryStore()
        val sessionRepo = SessionRepository(sessionStore)
        val libraryRepo = ScoreLibraryRepository(libraryStore, trashStore)
        val autosaver = ScoreAutosaver(sessionRepo, libraryRepo)

        val stateA = scoreState("A", Step.C)
        val stateB = scoreState("B", Step.G)
        val blank = EditorState()
        libraryRepo.write("a", stateA)
        libraryRepo.write("b", stateB)
        sessionRepo.save(stateA, "a")

        val switchStarted = CompletableDeferred<Unit>()
        val releaseSwitch = CompletableDeferred<Unit>()
        var current = CurrentScore("a", stateA)
        var observedWasOpen = false

        val coordinator = ScoreSessionCoordinator(autosaver, libraryRepo::newId) { block ->
            withContext(Dispatchers.Default) {
                if (!switchStarted.isCompleted) {
                    switchStarted.complete(Unit)
                    releaseSwitch.await()
                }
                block()
            }
        }

        val switchJob = async(Dispatchers.Default) {
            coordinator.switchTo(
                persistenceEnabled = true,
                readCurrent = { current },
                next = CurrentScore("b", stateB),
                onApplied = { res ->
                    if (res.saved) current = res.score
                },
            )
        }
        switchStarted.await()

        val deleteJob = async(Dispatchers.Default) {
            coordinator.deleteEntry(
                entryId = "b",
                blank = blank,
                readCurrent = { current },
                onDeleted = { wasOpen, res ->
                    observedWasOpen = wasOpen
                    if (wasOpen && res.saved) current = res.score
                },
            )
        }

        releaseSwitch.complete(Unit)
        switchJob.await()
        val deleteResult = deleteJob.await()

        assertTrue(observedWasOpen)
        assertTrue(deleteResult.saved)
        assertNull(current.id)
        assertEquals(blank.title, current.state.title)
        assertFalse(libraryRepo.list().any { it.id == "b" })
        assertTrue(libraryRepo.deleted().orEmpty().any { it.id == "b" })

        val persistedAfter = autosaver.save(current)
        assertTrue(persistedAfter.saved)
        assertFalse(libraryRepo.list().any { it.id == "b" })
    }

    @Test
    fun `un renommage sans changement concurrent met a jour et sauvegarde`() = runBlocking {
        val sessionStore = MemorySessionStore()
        val libraryStore = MemoryLibraryStore()
        val sessionRepo = SessionRepository(sessionStore)
        val libraryRepo = ScoreLibraryRepository(libraryStore)
        val autosaver = ScoreAutosaver(sessionRepo, libraryRepo)

        val stateA = scoreState("A", Step.C)
        libraryRepo.write("a", stateA)
        sessionRepo.save(stateA, "a")
        var current = CurrentScore("a", stateA)

        val coordinator = ScoreSessionCoordinator(autosaver, libraryRepo::newId) { block -> block() }
        val result = coordinator.saveCurrent(
            expectedId = "a",
            expectedContent = stateA,
            trimmedTitle = "Nocturne",
            asNew = false,
            persistenceEnabled = true,
            canPersist = { true },
            readCurrent = { current },
            onStateUpdated = { current = it },
            onSaved = { res -> current = res.score },
        )

        assertNotNull(result)
        assertTrue(result.saved)
        assertEquals("a", current.id)
        assertEquals("Nocturne", current.state.title)
        assertEquals("Nocturne", sessionRepo.loadScore()?.state?.title)
        assertEquals("Nocturne", libraryRepo.list().single { it.id == "a" }.state.title)
    }

    @Test
    fun `renommer un brouillon qui vient de recevoir son identifiant`() = runBlocking {
        val libraryRepo = ScoreLibraryRepository(MemoryLibraryStore(), MemoryLibraryStore())
        val autosaver = ScoreAutosaver(SessionRepository(MemorySessionStore()), libraryRepo)
        val coordinator = ScoreSessionCoordinator(autosaver, newId = { "neuf" }, runIo = { it() })
        val draft = scoreState("Brouillon", Step.C)
        var current = CurrentScore("a", draft)

        val result = coordinator.saveCurrent(
            expectedId = null,
            expectedContent = draft,
            trimmedTitle = "Titre",
            asNew = false,
            persistenceEnabled = true,
            canPersist = { true },
            readCurrent = { current },
            onStateUpdated = { current = it },
            onSaved = { current = it.score },
        )

        assertNotNull(result)
        assertEquals("a", current.id)
        assertEquals("Titre", current.state.title)
    }
}
