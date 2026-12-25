package fr.fredonne.app

/** Liste de concert (setlist) locale et ordonnée, ouvrable directement en mode pupitre. */
data class ConcertSetlist(
    val id: String,
    val name: String,
    val scoreIds: List<String>,
)

/**
 * Métadonnées locales de la bibliothèque (favoris, dossiers, listes de concert),
 * sérialisées dans un format texte échappé sans dépendance réseau ni librairie JSON.
 */
data class ScoreLibraryMeta(
    val favorites: Set<String> = emptySet(),
    val folders: Map<String, String> = emptyMap(),
    val setlists: List<ConcertSetlist> = emptyList(),
) {
    fun allFolders(): List<String> = folders.values.filter { it.isNotBlank() }.distinct().sorted()

    fun toggleFavorite(scoreId: String): ScoreLibraryMeta =
        copy(favorites = if (scoreId in favorites) favorites - scoreId else favorites + scoreId)

    fun setFolder(scoreId: String, folder: String?): ScoreLibraryMeta {
        val clean = folder?.trim().orEmpty()
        val next = folders.toMutableMap()
        if (clean.isEmpty()) next.remove(scoreId) else next[scoreId] = clean
        return copy(folders = next)
    }

    fun encode(): String {
        val sb = StringBuilder("fredonne-meta\t1\n")
        for (fav in favorites.sorted()) {
            sb.append("fav\t").append(esc(fav)).append('\n')
        }
        for ((id, folder) in folders.entries.sortedBy { it.key }) {
            sb.append("folder\t").append(esc(id)).append('\t').append(esc(folder)).append('\n')
        }
        for (list in setlists) {
            sb.append("setlist\t").append(esc(list.id)).append('\t').append(esc(list.name))
            for (sid in list.scoreIds) sb.append('\t').append(esc(sid))
            sb.append('\n')
        }
        return sb.toString()
    }

    companion object {
        fun decode(raw: String?): ScoreLibraryMeta {
            if (raw.isNullOrBlank()) return ScoreLibraryMeta()
            val lines = raw.split('\n').map { it.trimEnd('\r') }.filter { it.isNotEmpty() }
            if (lines.firstOrNull()?.startsWith("fredonne-meta\t1") != true) return ScoreLibraryMeta()
            val favs = mutableSetOf<String>()
            val folders = mutableMapOf<String, String>()
            val setlists = mutableListOf<ConcertSetlist>()
            for (line in lines.drop(1)) {
                val f = line.split('\t')
                when (f[0]) {
                    "fav" -> f.getOrNull(1)?.let { favs += unesc(it) }
                    "folder" -> {
                        val id = f.getOrNull(1)?.let(::unesc)
                        val name = f.getOrNull(2)?.let(::unesc)
                        if (!id.isNullOrEmpty() && !name.isNullOrEmpty()) folders[id] = name
                    }
                    "setlist" -> {
                        val id = f.getOrNull(1)?.let(::unesc)
                        val name = f.getOrNull(2)?.let(::unesc)
                        if (!id.isNullOrEmpty() && !name.isNullOrEmpty()) {
                            val ids = f.drop(3).map(::unesc).filter { it.isNotEmpty() }
                            setlists += ConcertSetlist(id, name, ids)
                        }
                    }
                }
            }
            return ScoreLibraryMeta(favs, folders, setlists)
        }

        private fun esc(s: String): String =
            s.replace("\\", "\\\\").replace("\t", "\\t").replace("\n", "\\n").replace("\r", "\\r")

        private fun unesc(s: String): String {
            val sb = StringBuilder(s.length)
            var i = 0
            while (i < s.length) {
                if (s[i] == '\\' && i + 1 < s.length) {
                    when (s[i + 1]) {
                        't' -> sb.append('\t')
                        'n' -> sb.append('\n')
                        'r' -> sb.append('\r')
                        '\\' -> sb.append('\\')
                        else -> sb.append(s[i + 1])
                    }
                    i += 2
                } else {
                    sb.append(s[i])
                    i++
                }
            }
            return sb.toString()
        }
    }
}
