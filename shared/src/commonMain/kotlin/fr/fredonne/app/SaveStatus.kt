package fr.fredonne.app

/**
 * État discret de persistance de la partition courante, affiché dans le pupitre et l'éditeur.
 */
enum class SaveStatus {
    /** Brouillon local non encore inscrit en bibliothèque. */
    DRAFT,
    /** Modifications locales en attente de l'enregistrement automatique. */
    SAVING,
    /** Partition synchronisée sur le stockage local. */
    SAVED,
    /** Dernière tentative d'écriture en échec (disque plein ou erreur E/S). */
    ERROR,
}

/**
 * Projection comparable d'un [EditorState] hors piles d'annulation et position du curseur,
 * afin que le suivi de lecture (`setCursor`) ne déclenche pas un faux « Enregistrement… ».
 */
internal fun EditorState.withoutTransientState(): EditorState = copy(
    undoStack = emptyList(),
    redoStack = emptyList(),
    cursorMeasure = 0,
    cursorEventIndex = 0,
    selectedMeasureRange = null,
    clipboardMeasures = emptyList(),
)

/**
 * Détermine l'état de sauvegarde à partir des faits observables, sans jamais annoncer
 * un faux « Enregistré » lorsqu'une écriture est en attente ou en échec.
 */
/**
 * Ce qu'il faut garder hors du disque quand il a refusé la dernière version. Un brouillon sans
 * contenu n'est pas gardé : il masquerait une session seulement illisible au démarrage.
 */
internal fun unsavedSession(current: CurrentScore, lastWriteFailed: Boolean): String? =
    if (lastWriteFailed && (current.id != null || current.state.isWorthKeeping())) {
        EditorSessionCodec.encode(current.state, current.id)
    } else {
        null
    }

internal fun resolveSaveStatus(
    persistenceEnabled: Boolean,
    hasScoreId: Boolean,
    hasUnsavedChanges: Boolean,
    lastWriteFailed: Boolean,
): SaveStatus = when {
    lastWriteFailed -> SaveStatus.ERROR
    !persistenceEnabled -> if (hasScoreId) SaveStatus.SAVED else SaveStatus.DRAFT
    hasUnsavedChanges -> SaveStatus.SAVING
    hasScoreId -> SaveStatus.SAVED
    else -> SaveStatus.DRAFT
}
