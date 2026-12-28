package fr.fredonne.app

import fr.fredonne.core.music.Note

/** Millisecondes depuis l'époque Unix. */
expect fun epochMillis(): Long

/** Même contenu musical : le curseur, la boucle et les réglages de saisie ou d'écoute ne comptent pas. */
internal fun EditorState.hasSameContentAs(other: EditorState): Boolean = title == other.title &&
    melody == other.melody && lowerVoice == other.lowerVoice && instrument == other.instrument && tempoBpm == other.tempoBpm

internal val EditorState.noteCount: Int
    get() = melody.measures.sumOf { measure -> measure.events.count { it is Note } }

private val EditorState.eventCount: Int
    get() = melody.measures.sumOf { it.events.size }

/** État antérieur d'une partition, tel qu'il était avant la modification faite à [archivedAtMs]. */
data class ScoreVersion(val archivedAtMs: Long, val state: EditorState)

/** Copie à ouvrir depuis une version : son titre la distingue de l'original. */
internal fun ScoreVersion.asRestoredCopy(): EditorState {
    val suffix = tr(" (version restaurée)", " (restored)")
    val title = state.title.ifBlank { tr("Sans titre", "Untitled") }
    return state.copy(
        title = if (title.endsWith(suffix)) title else title + suffix,
        undoStack = emptyList(),
        redoStack = emptyList(),
    )
}

/**
 * Versions antérieures des partitions : un document par partition, la version la plus récente en tête.
 *
 * ```
 * fredonne-historique<TAB>1
 * =version<TAB>date en millisecondes
 * fredonne-session<TAB>1
 * …                              (document d'[EditorSessionCodec])
 * ```
 * Une version illisible est ignorée à l'affichage mais recopiée telle quelle aux écritures suivantes.
 */
class ScoreHistory(
    private val store: ScoreLibraryStore,
    private val nowMs: () -> Long = ::epochMillis,
) {

    private class Block(val archivedAtMs: Long, val document: String) {
        fun state(): EditorState? = try {
            EditorSessionCodec.decode(document)
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Appelé avant de remplacer [previous] par [next]. Ne lève jamais : un historique en échec
     * n'empêche pas d'enregistrer le travail en cours.
     */
    fun record(id: String, previous: String, next: EditorState) {
        try {
            val old = EditorSessionCodec.decode(previous)
            if (old.eventCount == 0 || old.hasSameContentAs(next)) return
            val blocks = parse(store.read(id))
            val now = nowMs()
            val newest = blocks.firstOrNull()
            if (newest != null) {
                if (newest.state()?.hasSameContentAs(old) == true) return
                // Une horloge reculée ne doit pas bloquer l'historique : d'où l'intervalle borné à zéro.
                val recent = now - newest.archivedAtMs in 0 until MIN_INTERVAL_MS
                val largeErasure = old.eventCount >= 4 && next.eventCount * 2 <= old.eventCount
                if (recent && !largeErasure) return
            }
            store.write(id, render((listOf(Block(now, previous)) + blocks).take(MAX_VERSIONS)))
        } catch (_: Exception) {
            // Voir la documentation de la fonction.
        }
    }

    /** Versions lisibles de la partition [id], ou null si l'historique ne peut pas être lu. */
    fun versions(id: String): List<ScoreVersion>? = try {
        parse(store.read(id)).mapNotNull { block ->
            block.state()?.let { ScoreVersion(block.archivedAtMs, it) }
        }
    } catch (_: Exception) {
        null
    }

    fun forget(id: String): Boolean = try {
        store.delete(id)
    } catch (_: Exception) {
        false
    }

    private fun parse(text: String?): List<Block> = text?.split("\n$MARK")?.drop(1)?.map { chunk ->
        Block(
            archivedAtMs = chunk.substringBefore('\n').toLongOrNull() ?: 0L,
            document = chunk.substringAfter('\n', ""),
        )
    }.orEmpty()

    private fun render(blocks: List<Block>): String = buildString {
        append("fredonne-historique\t1\n")
        for (block in blocks) {
            append(MARK).append(block.archivedAtMs).append('\n')
            append(block.document.trimEnd('\n')).append('\n')
        }
    }

    companion object {
        const val MAX_VERSIONS = 20
        const val MIN_INTERVAL_MS = 10 * 60 * 1000L
        private const val MARK = "=version\t"
    }
}

/** Ancienneté lisible, sans dépendre du format de date de la plateforme. */
internal fun formatAge(nowMs: Long, thenMs: Long): String {
    if (thenMs <= 0L) return tr("à une date inconnue", "at an unknown date")
    val minutes = ((nowMs - thenMs) / 60_000L).coerceAtLeast(0L)
    return when {
        minutes < 1 -> tr("à l’instant", "just now")
        minutes < 60 -> tr("il y a $minutes min", "$minutes min ago")
        minutes < 24 * 60 -> tr("il y a ${minutes / 60} h", "${minutes / 60} h ago")
        else -> tr("il y a ${minutes / (24 * 60)} j", "${minutes / (24 * 60)} d ago")
    }
}
