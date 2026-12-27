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
