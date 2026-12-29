package fr.fredonne.app

import androidx.compose.runtime.Composable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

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

    var lastReadFailed: Boolean = false
        private set

    /** Dernière partition enregistrée, ou null (aucune, ou fichier illisible mis de côté). */
    fun load(): EditorState? = loadScore()?.state

    fun loadScore(): CurrentScore? {
        lastReadFailed = false
        val text = try {
            store.read()
        } catch (_: Exception) {
            lastReadFailed = true
            return null
        } ?: return null
        return try {
            CurrentScore(EditorSessionCodec.decodeScoreId(text), EditorSessionCodec.decode(text))
        } catch (_: Exception) {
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

    private var preserveUnreadableSession = false

    /**
     * Reprise au démarrage. [unsaved] est la version que le disque a refusée avant la recréation
     * de l'écran : elle l'emporte sur celle, périmée, du disque.
     */
    fun restore(unsaved: String? = null): CurrentScore? {
        val onDisk = restoreFromDisk()
        val kept = unsaved?.let {
            try {
                CurrentScore(EditorSessionCodec.decodeScoreId(it), EditorSessionCodec.decode(it))
            } catch (_: Exception) {
                null
            }
        }
        return kept ?: onDisk
    }

    /** Une session sans identifiant reprend celui d'une entrée identique. */
    private fun restoreFromDisk(): CurrentScore? {
        val current = session.loadScore()
        if (current == null) {
            preserveUnreadableSession = session.lastReadFailed
            return null
        }
        preserveUnreadableSession = false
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
        if (preserveUnreadableSession && current.id == null && !current.state.isWorthKeeping()) {
            return AutosaveResult(current, saved = false)
        }
        val id = try {
            current.id ?: if (current.state.isWorthKeeping()) library.newId() else null
        } catch (_: Exception) {
            return AutosaveResult(current, saved = false)
        }
        val saved = session.save(current.state, id) && (id == null || library.write(id, current.state))
        if (saved) preserveUnreadableSession = false
        return AutosaveResult(current.copy(id = id), saved)
    }

    /** Passe de [from] à [to] ; en cas d'échec d'écriture, on reste sur [from]. */
    fun switch(from: CurrentScore, to: CurrentScore): AutosaveResult {
        val skipBlankFrom = preserveUnreadableSession && from.id == null && !from.state.isWorthKeeping() &&
            (to.id != null || to.state.isWorthKeeping())
        val previous = if (skipBlankFrom) AutosaveResult(from, saved = true) else save(from)
        if (!previous.saved) return previous
        val next = save(to)
        if (next.saved) return next
        if (!skipBlankFrom) {
            session.save(previous.score.state, previous.score.id)
        }
        return AutosaveResult(previous.score, saved = false)
    }

    /** Ouvre [version] dans une nouvelle entrée : aucune partition existante n'est remplacée. */
    fun openVersion(from: CurrentScore, version: ScoreVersion): AutosaveResult {
        val id = try {
            library.freeId()
        } catch (_: Exception) {
            return AutosaveResult(from, saved = false)
        }
        return switch(from, CurrentScore(id, version.asRestoredCopy()))
    }

    /**
     * Met l'entrée [id] à la corbeille. Si c'est la partition ouverte, la session passe d'abord sur
     * [blank], pour que ni l'enregistrement automatique ni un redémarrage ne la recréent.
     */
    fun delete(id: String, current: CurrentScore, blank: EditorState): AutosaveResult {
        if (id != current.id) return AutosaveResult(current, library.delete(id))
        // La corbeille doit recevoir ce qui est à l'écran, pas un enregistrement en retard.
        if (!library.write(id, current.state)) return AutosaveResult(current, saved = false)
        val empty = CurrentScore(null, blank)
        if (!session.save(blank)) return AutosaveResult(current, saved = false)
        if (library.delete(id)) return AutosaveResult(empty, saved = true)
        session.save(current.state, current.id)
        return AutosaveResult(current, saved = false)
    }
}

/** L'exemple intact et sans titre se recharge à volonté : il n'encombre pas la bibliothèque. */
internal fun EditorState.isWorthKeeping(): Boolean = title.isNotBlank() ||
    (melody.measures.any { it.events.isNotEmpty() } && melody != EditorState.sampleMelody())

/**
 * Sérialise les mutations de session (sauvegarde, changement, renommage, suppression, restauration)
 * pour empêcher qu'une action préparée avant un changement de partition n'écrase une autre entrée.
 */
class ScoreSessionCoordinator(
    private val autosaver: ScoreAutosaver,
    private val newId: () -> String,
    private val runIo: suspend (() -> AutosaveResult) -> AutosaveResult,
) {
    private val mutex = Mutex()

    suspend fun <T> withLock(block: suspend () -> T): T = mutex.withLock { block() }

    suspend fun switchTo(
        persistenceEnabled: Boolean,
        readCurrent: () -> CurrentScore,
        next: CurrentScore,
        onApplied: (AutosaveResult) -> Unit,
    ): AutosaveResult = mutex.withLock {
        val current = readCurrent()
        val result = if (persistenceEnabled) {
            runIo { autosaver.switch(current, next) }
        } else {
            AutosaveResult(next, saved = true)
        }
        onApplied(result)
        result
    }

    suspend fun saveCurrent(
        expectedId: String?,
        expectedContent: EditorState,
        trimmedTitle: String,
        asNew: Boolean,
        persistenceEnabled: Boolean,
        canPersist: () -> Boolean,
        readCurrent: () -> CurrentScore,
        onStateUpdated: (CurrentScore) -> Unit,
        onSaved: (AutosaveResult) -> Unit,
    ): AutosaveResult? = mutex.withLock {
        val current = readCurrent()
        // Un brouillon sans identifiant peut en recevoir un de la sauvegarde automatique avant le verrou.
        if ((expectedId != null && current.id != expectedId) ||
            current.state.withoutTransientState() != expectedContent.withoutTransientState()
        ) {
            return@withLock null
        }
        val updatedState = current.state.copy(title = trimmedTitle)
        if (asNew) {
            val next = CurrentScore(newId(), updatedState)
            val result = if (persistenceEnabled) {
                runIo { autosaver.switch(current, next) }
            } else {
                AutosaveResult(next, saved = true)
            }
            onSaved(result)
            result
        } else {
            val targetId = current.id ?: newId()
            val target = CurrentScore(targetId, updatedState)
            onStateUpdated(target)
            if (persistenceEnabled && canPersist()) {
                val result = runIo { autosaver.save(target) }
                onSaved(result)
                result
            } else {
                AutosaveResult(target, saved = true)
            }
        }
    }

    suspend fun deleteEntry(
        entryId: String,
        blank: EditorState,
        readCurrent: () -> CurrentScore,
        onDeleted: (wasOpen: Boolean, result: AutosaveResult) -> Unit,
    ): AutosaveResult = mutex.withLock {
        val current = readCurrent()
        val wasOpen = entryId == current.id
        val result = runIo { autosaver.delete(entryId, current, blank) }
        onDeleted(wasOpen, result)
        result
    }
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

const val SCORES_FOLDER = "scores"
const val TRASH_FOLDER = "corbeille"
const val HISTORY_FOLDER = "historique"

/** Dossier privé de documents texte, un par identifiant. */
@Composable
expect fun rememberScoreFolderStore(folder: String): ScoreLibraryStore

/** Partition décodée dans la bibliothèque locale. */
data class SavedScoreEntry(
    val id: String,
    val updatedAtMs: Long,
    val state: EditorState,
)

/**
 * Gestion de la bibliothèque locale de partitions, indépendamment de la plateforme.
 * Sans [trash], une suppression est définitive ; sans [history], aucune version n'est conservée.
 */
class ScoreLibraryRepository(
    private val store: ScoreLibraryStore,
    private val trash: ScoreLibraryStore? = null,
    private val history: ScoreHistory? = null,
) {

    fun list(): List<SavedScoreEntry> = decodeEntries(store.list())

    private fun decodeEntries(records: List<SavedScoreRecord>): List<SavedScoreEntry> = records
        .sortedByDescending { it.updatedAtMs }
        .mapNotNull { rec ->
            try {
                SavedScoreEntry(rec.id, rec.updatedAtMs, EditorSessionCodec.decode(rec.content))
            } catch (_: Exception) {
                null
            }
        }

    fun newId(): String = store.newId()

    /** Identifiant neuf et vérifié libre. @throws IllegalStateException s'il n'y en a pas. */
    fun freeId(): String {
        repeat(5) {
            val id = store.newId()
            if (store.read(id) == null) return id
        }
        error("Aucun identifiant libre")
    }

    /** Écrit l'entrée [id] ; un contenu inchangé n'est pas réécrit, pour garder sa date. */
    fun write(id: String, state: EditorState): Boolean = try {
        val text = EditorSessionCodec.encode(state.copy(undoStack = emptyList(), redoStack = emptyList()))
        val previous = try {
            store.read(id)
        } catch (_: Exception) {
            null
        }
        if (previous != text) {
            if (previous != null) history?.record(id, previous, state)
            store.write(id, text)
        }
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

    /** Versions antérieures de [id], ou null si l'historique ne peut pas être lu. */
    fun versions(id: String): List<ScoreVersion>? = if (history == null) emptyList() else history.versions(id)

    /** Met l'entrée [id] à la corbeille : la copie est écrite avant que l'original soit retiré. */
    fun delete(id: String): Boolean = try {
        val content = if (trash == null) null else store.read(id)
        if (trash == null || content == null) {
            store.delete(id)
        } else {
            val occupant = trash.read(id)
            // Une autre partition déjà jetée sous ce nom n'est pas remplacée.
            val trashId = if (occupant == null || occupant == content) id else store.newId()
            trash.write(trashId, content)
            val removed = store.delete(id)
            if (!removed && occupant != content) trash.delete(trashId)
            removed
        }
    } catch (_: Exception) {
        false
    }

    /** Partitions à la corbeille, ou null si elle ne peut pas être lue. */
    fun deleted(): List<SavedScoreEntry>? = try {
        decodeEntries(trash?.list().orEmpty())
    } catch (_: Exception) {
        null
    }

    /**
     * Sort [trashId] de la corbeille. Si son identifiant est repris, la partition revient sous un
     * autre : une entrée existante n'est jamais écrasée.
     */
    fun restoreDeleted(trashId: String): Boolean {
        val bin = trash ?: return false
        return try {
            val content = bin.read(trashId) ?: return false
            val target = if (store.read(trashId) == null) trashId else freeId()
            store.write(target, content)
            // Si ce retrait échoue, la partition est restaurée et reste aussi à la corbeille.
            bin.delete(trashId)
            true
        } catch (_: Exception) {
            false
        }
    }

    /** Efface définitivement une partition jetée et son historique. */
    fun deleteForever(trashId: String): Boolean {
        val bin = trash ?: return false
        return try {
            // L'historique part d'abord : en cas d'échec, l'entrée reste là pour réessayer.
            val historyDone = history == null || store.read(trashId) != null || history.forget(trashId)
            historyDone && bin.delete(trashId)
        } catch (_: Exception) {
            false
        }
    }
}
