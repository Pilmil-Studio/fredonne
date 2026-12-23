package fr.fredonne.app

import fr.fredonne.core.music.Durations
import fr.fredonne.core.music.Measure
import fr.fredonne.core.music.Note
import fr.fredonne.core.music.Pitch
import fr.fredonne.core.music.Step
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private class FolderStore : ScoreLibraryStore {
    val files = mutableMapOf<String, String>()
    var failReads = false
    var failWrites = false
    var failDeletes = false
    private var ids = 0

    override fun list(): List<SavedScoreRecord> {
        check(!failReads) { "lecture impossible" }
        return files.map { SavedScoreRecord(it.key, 0L, it.value) }
    }
    override fun read(id: String): String? {
        check(!failReads) { "lecture impossible" }
        return files[id]
    }
    override fun write(id: String, text: String) {
        check(!failWrites) { "disque plein" }
        files[id] = text
    }
    override fun delete(id: String): Boolean {
        if (failDeletes) return false
        files.remove(id)
        return true
    }
    override fun newId(): String = "score_${++ids}"
}

private class MemorySessionStore : SessionStore {
    var content: String? = null
    override fun read(): String? = content
    override fun write(text: String) {
        content = text
    }
    override fun setAsideCorrupt() {
        content = null
    }
}

class ScoreArchiveTest {

    private val scores = FolderStore()
    private val trash = FolderStore()
    private val versions = FolderStore()
    private val session = MemorySessionStore()
    private var now = 1_000_000L

    /** Une nouvelle instance à chaque appel : simule un redémarrage sur les mêmes fichiers. */
    private fun library() = ScoreLibraryRepository(scores, trash, ScoreHistory(versions) { now })

    private fun autosaver() = ScoreAutosaver(SessionRepository(session), library())

    private fun score(notes: Int, title: String = "Valse") = EditorState(
        title = title,
        melody = EditorState.defaultMelody().copy(
            measures = listOf(Measure(List(notes) { Note(Pitch(Step.G, 4), Durations.QUARTER) })),
        ),
    )

    private fun history(id: String = "a") = assertNotNull(library().versions(id))

    private fun later() {
        now += ScoreHistory.MIN_INTERVAL_MS
    }

    @Test
    fun `le curseur et les reglages d ecoute ne creent pas de version`() {
        val state = score(3)
        assertTrue(library().write("a", state))
        later()
        assertTrue(
            library().write(
                "a",
                state.copy(cursorEventIndex = 2, loopEnabled = true, playbackSpeed = 0.5, dotted = true),
            ),
        )

        assertTrue(history().isEmpty())
        assertTrue(versions.files.isEmpty())
    }

    @Test
    fun `les versions sont espacees et gardent l etat precedent`() {
        library().write("a", score(1))
        library().write("a", score(2))
        library().write("a", score(3))
        assertEquals(listOf(1), history().map { it.state.noteCount })

        later()
        library().write("a", score(4))
        assertEquals(listOf(3, 1), history().map { it.state.noteCount })
        assertEquals(now, history().first().archivedAtMs)
    }

    @Test
    fun `une horloge reculee ne bloque pas l historique`() {
        library().write("a", score(1))
        library().write("a", score(2))
        now -= 500_000L
        library().write("a", score(3))

        assertEquals(listOf(2, 1), history().map { it.state.noteCount })
    }

    @Test
    fun `un effacement important est conserve sans attendre`() {
        library().write("a", score(1))
        library().write("a", score(8))
        library().write("a", score(0))

        assertEquals(listOf(8, 1), history().map { it.state.noteCount })
    }

    @Test
    fun `le nombre de versions est borne et les plus recentes restent`() {
        val total = ScoreHistory.MAX_VERSIONS + 5
        for (n in 1..total) {
            library().write("a", score(n))
            later()
        }

        val kept = history().map { it.state.noteCount }
        assertEquals(ScoreHistory.MAX_VERSIONS, kept.size)
        assertEquals(total - 1, kept.first())
        assertEquals(total - ScoreHistory.MAX_VERSIONS, kept.last())
    }

    @Test
    fun `un historique en echec n empeche pas d enregistrer`() {
        library().write("a", score(1))
        versions.failWrites = true

        assertTrue(library().write("a", score(2)))
        assertEquals(2, library().load("a")?.noteCount)
    }

    @Test
    fun `un historique illisible n est pas ecrase`() {
        library().write("a", score(1))
        library().write("a", score(2))
        val before = versions.files.getValue("a")
        later()
        versions.failReads = true

        assertTrue(library().write("a", score(3)))
        assertNull(library().versions("a"))
        assertEquals(before, versions.files["a"])
    }

    @Test
    fun `une version abimee ne fait pas perdre les autres`() {
        library().write("a", score(1))
        library().write("a", score(2))
        versions.files["a"] = versions.files.getValue("a") + "=version\t5\ndocument abime\n"
        later()
        library().write("a", score(3))

        assertEquals(listOf(2, 1), history().map { it.state.noteCount })
        assertTrue("document abime" in versions.files.getValue("a"))
    }

    @Test
    fun `restaurer une version ouvre une copie sans rien ecraser`() {
        library().write("a", score(1))
        library().write("a", score(2))

        val result = autosaver().openVersion(CurrentScore("a", score(5)), history().single())

        assertTrue(result.saved)
        val copyId = assertNotNull(result.score.id)
        assertTrue(copyId != "a")
        assertEquals(5, library().load("a")?.noteCount)
        assertEquals("Valse (version restaurée)", library().load(copyId)?.title)
        assertEquals(1, library().load(copyId)?.noteCount)
        assertEquals(result.score, autosaver().restore())
    }

    @Test
    fun `une restauration de version en echec garde la partition ouverte`() {
        library().write("a", score(1))
        library().write("a", score(2))
        val version = history().single()
        scores.failWrites = true

        val result = autosaver().openVersion(CurrentScore("a", score(2)), version)

        assertFalse(result.saved)
        assertEquals("a", result.score.id)
        assertEquals(setOf("a"), scores.files.keys)
        assertEquals(2, library().load("a")?.noteCount)
    }

    @Test
    fun `supprimer met a la corbeille et restaurer rend le meme contenu`() {
        library().write("a", score(1))
        library().write("a", score(2))
        val content = scores.files.getValue("a")

        assertTrue(library().delete("a"))
        assertTrue(scores.files.isEmpty())
        assertEquals(listOf("a"), library().deleted()?.map { it.id })

        assertTrue(library().restoreDeleted("a"))
        assertEquals(content, scores.files["a"])
        assertTrue(trash.files.isEmpty())
        assertEquals(1, history().size)
    }

    @Test
    fun `restaurer depuis la corbeille n ecrase pas une entree de meme identifiant`() {
        library().write("a", score(1))
        library().delete("a")
        library().write("a", score(4, title = "Marche"))

        assertTrue(library().restoreDeleted("a"))

        assertEquals("Marche", library().load("a")?.title)
        assertEquals(setOf("Marche", "Valse"), library().list().map { it.state.title }.toSet())
    }

    @Test
    fun `la corbeille ne remplace pas une partition deja jetee sous le meme nom`() {
        library().write("a", score(1))
        library().delete("a")
        library().write("a", score(4, title = "Marche"))
        library().delete("a")

        assertEquals(setOf("Marche", "Valse"), library().deleted()?.map { it.state.title }?.toSet())
    }

    @Test
    fun `si la corbeille ne peut pas ecrire la partition reste`() {
        library().write("a", score(1))
        trash.failWrites = true

        assertFalse(library().delete("a"))
        assertEquals(1, library().load("a")?.noteCount)
    }

    @Test
    fun `si le retrait echoue la corbeille ne garde pas de doublon`() {
        library().write("a", score(1))
        scores.failDeletes = true

        assertFalse(library().delete("a"))
        assertEquals(setOf("a"), scores.files.keys)
        assertTrue(trash.files.isEmpty())
    }

    @Test
    fun `une restauration en echec laisse la corbeille intacte`() {
        library().write("a", score(1))
        library().delete("a")

        scores.failWrites = true
        assertFalse(library().restoreDeleted("a"))
        scores.failWrites = false
        scores.failReads = true
        assertFalse(library().restoreDeleted("a"))
        scores.failReads = false

        assertTrue(scores.files.isEmpty())
        assertEquals(setOf("a"), trash.files.keys)
        assertTrue(library().restoreDeleted("a"))
    }

    @Test
    fun `une corbeille illisible est signalee`() {
        trash.failReads = true
        assertNull(library().deleted())
    }

    @Test
    fun `la suppression definitive efface aussi l historique`() {
        library().write("a", score(1))
        library().write("a", score(2))
        library().delete("a")

        versions.failDeletes = true
        assertFalse(library().deleteForever("a"))
        assertEquals(setOf("a"), trash.files.keys)

        versions.failDeletes = false
        assertTrue(library().deleteForever("a"))
        assertTrue(trash.files.isEmpty())
        assertTrue(versions.files.isEmpty())
    }

    @Test
    fun `la suppression definitive garde l historique d une entree encore presente`() {
        library().write("a", score(1))
        library().write("a", score(2))
        trash.files["a"] = scores.files.getValue("a")

        assertTrue(library().deleteForever("a"))
        assertEquals(1, history().size)
    }

    @Test
    fun `la partition ouverte part a la corbeille avec ses dernieres notes`() {
        val open = autosaver().save(CurrentScore("a", score(1))).score

        val result = autosaver().delete("a", open.copy(state = score(3)), EditorState())

        assertTrue(result.saved)
        assertEquals(3, library().deleted()?.single()?.state?.noteCount)
        val restarted = autosaver()
        assertTrue(restarted.save(assertNotNull(restarted.restore())).saved)
        assertTrue(scores.files.isEmpty())
    }
}
