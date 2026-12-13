package fr.fredonne.app

import androidx.compose.runtime.Composable

/** Stockage privé de la partition courante : un seul document texte. */
interface SessionStore {
    /** Contenu du document, ou null s'il n'existe pas encore. */
    fun read(): String?

    /** Remplace le document de façon atomique (fichier temporaire puis renommage). */
    fun write(text: String)

    /** Écarte le document illisible (renommé, jamais supprimé) pour repartir d'une partition vide. */
    fun setAsideCorrupt()
}

@Composable
expect fun rememberSessionStore(): SessionStore

/** Appelle [onBackground] quand l'appli quitte le premier plan (pause, arrêt, retour à l'accueil, rotation). */
@Composable
expect fun OnAppBackground(onBackground: () -> Unit)

/** Partition en cours d'édition et son entrée de bibliothèque (null tant qu'elle n'en a pas). */
data class CurrentScore(val id: String?, val state: EditorState)

/** Reprise et sauvegarde de la partition courante, indépendamment de la plateforme. */
class SessionRepository(private val store: SessionStore) {

    /** Dernière partition enregistrée, ou null (aucune, ou fichier illisible mis de côté). */
    fun load(): EditorState? = loadScore()?.state

    fun loadScore(): CurrentScore? {
        val text = try {
            store.read()
        } catch (e: Exception) {
            return null
        } ?: return null
        return try {
            CurrentScore(EditorSessionCodec.decodeScoreId(text), EditorSessionCodec.decode(text))
        } catch (e: Exception) {
            try {
                store.setAsideCorrupt()
            } catch (_: Exception) {
                // Mise de côté impossible : l'appli démarre quand même sur une partition vide.
            }
            null
        }
    }

    /** Une écriture qui échoue (disque plein) ne doit jamais faire planter l'appli. */
    fun save(state: EditorState, scoreId: String? = null): Boolean = try {
        store.write(EditorSessionCodec.encode(state, scoreId))
        true
    } catch (e: Exception) {
        false
    }
}

/**
 * Issue d'un enregistrement. [score] est la partition à garder à l'écran, avec l'identifiant
 * attribué ; [saved] est faux si une écriture a échoué.
 */
data class AutosaveResult(val score: CurrentScore, val saved: Boolean)

/**
 * Enregistre la partition courante dans la session et dans son entrée de bibliothèque. La session
 * est toujours écrite en premier : un arrêt entre les deux écritures ne crée pas de doublon.
 */
class ScoreAutosaver(
    private val session: SessionRepository,
    private val library: ScoreLibraryRepository,
) {

    /** Reprise au démarrage. Une session sans identifiant reprend celui d'une entrée identique. */
    fun restore(): CurrentScore? {
        val current = session.loadScore() ?: return null
        if (current.id != null || !current.state.isWorthKeeping()) return current
        val twin = try {
            library.list().firstOrNull { it.state.hasSameContentAs(current.state) }
        } catch (_: Exception) {
            null
        }
        return current.copy(id = twin?.id)
    }

    /** Un brouillon reçoit son entrée dès qu'il a un contenu à conserver. */
    fun save(current: CurrentScore): AutosaveResult {
        val id = try {
            current.id ?: if (current.state.isWorthKeeping()) library.newId() else null
        } catch (_: Exception) {
            return AutosaveResult(current, saved = false)
        }
        val saved = session.save(current.state, id) && (id == null || library.write(id, current.state))
        return AutosaveResult(current.copy(id = id), saved)
    }

    /** Passe de [from] à [to] ; en cas d'échec d'écriture, on reste sur [from]. */
    fun switch(from: CurrentScore, to: CurrentScore): AutosaveResult {
        val previous = save(from)
        if (!previous.saved) return previous
        val next = save(to)
        if (next.saved) return next
        session.save(previous.score.state, previous.score.id)
        return AutosaveResult(previous.score, saved = false)
    }

    /**
     * Supprime l'entrée [id]. Si c'est la partition ouverte, la session passe d'abord sur [blank],
     * pour que ni l'enregistrement automatique ni un redémarrage ne la recréent.
     */
    fun delete(id: String, current: CurrentScore, blank: EditorState): AutosaveResult {
        if (id != current.id) return AutosaveResult(current, library.delete(id))
        val empty = CurrentScore(null, blank)
        if (!session.save(blank)) return AutosaveResult(current, saved = false)
        if (library.delete(id)) return AutosaveResult(empty, saved = true)
        session.save(current.state, current.id)
        return AutosaveResult(current, saved = false)
    }

    /** L'exemple intact et sans titre se recharge à volonté : il n'encombre pas la bibliothèque. */
    private fun EditorState.isWorthKeeping(): Boolean = title.isNotBlank() ||
        (melody.measures.any { it.events.isNotEmpty() } && melody != EditorState.sampleMelody())

    private fun EditorState.hasSameContentAs(other: EditorState): Boolean = title == other.title &&
        melody == other.melody && instrument == other.instrument && tempoBpm == other.tempoBpm
}

/** Enregistrement brut d'une partition dans la bibliothèque locale. */
data class SavedScoreRecord(
    val id: String,
    val updatedAtMs: Long,
    val content: String,
)

/** Stockage privé de toutes les partitions enregistrées par l'utilisateur. */
interface ScoreLibraryStore {
    fun list(): List<SavedScoreRecord>
    fun read(id: String): String?
    fun write(id: String, text: String)
    fun delete(id: String): Boolean
    fun newId(): String
}

@Composable
expect fun rememberScoreLibraryStore(): ScoreLibraryStore

/** Partition décodée dans la bibliothèque locale. */
data class SavedScoreEntry(
    val id: String,
    val updatedAtMs: Long,
    val state: EditorState,
)

/** Gestion de la bibliothèque locale de partitions, indépendamment de la plateforme. */
class ScoreLibraryRepository(private val store: ScoreLibraryStore) {

    fun list(): List<SavedScoreEntry> = store.list()
        .sortedByDescending { it.updatedAtMs }
        .mapNotNull { rec ->
            try {
                SavedScoreEntry(rec.id, rec.updatedAtMs, EditorSessionCodec.decode(rec.content))
            } catch (_: Exception) {
                null
            }
        }

    fun newId(): String = store.newId()

    /** Écrit l'entrée [id] ; un contenu inchangé n'est pas réécrit, pour garder sa date. */
    fun write(id: String, state: EditorState): Boolean = try {
        val text = EditorSessionCodec.encode(state.copy(undoStack = emptyList(), redoStack = emptyList()))
        val previous = try {
            store.read(id)
        } catch (_: Exception) {
            null
        }
        if (previous != text) store.write(id, text)
        true
    } catch (_: Exception) {
        false
    }

    fun save(id: String?, state: EditorState): SavedScoreEntry? = try {
        val targetId = id ?: store.newId()
        val clean = state.copy(undoStack = emptyList(), redoStack = emptyList())
        if (!write(targetId, clean)) {
            null
        } else {
            SavedScoreEntry(targetId, updatedAtMs = store.list().firstOrNull { it.id == targetId }?.updatedAtMs ?: 0L, state = clean)
        }
    } catch (_: Exception) {
        null
    }

    fun load(id: String): EditorState? = try {
        store.read(id)?.let(EditorSessionCodec::decode)
    } catch (_: Exception) {
        null
    }

    fun delete(id: String): Boolean = try {
        store.delete(id)
    } catch (_: Exception) {
        false
    }
}
