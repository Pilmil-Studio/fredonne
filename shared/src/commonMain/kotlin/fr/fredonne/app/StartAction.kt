package fr.fredonne.app

import fr.fredonne.core.music.Instrument

/** Premier geste choisi à la fin de l'accueil. */
internal enum class StartAction {
    /** Ouvre le dialogue de fredonnement, après l'autorisation du micro. */
    HUM,

    /** Éditeur vide, prêt à la saisie au clavier. */
    PLAY,

    /** Éditeur vide, dialogue tonalité, mesure et tempo ouvert. */
    WRITE,

    /** Éditeur sur la mélodie d'exemple. */
    SAMPLE,

    /** Éditeur vide, onglet d’import ouvert. */
    IMPORT,

    /** Éditeur vide, bibliothèque ouverte. */
    LIBRARY,
}

/** État de départ : seul l'exemple contient des notes, le curseur y est placé sur la quatrième note. */
internal fun startEditorState(action: StartAction, instrument: Instrument?): EditorState {
    val withSample = action == StartAction.SAMPLE
    return EditorState(
        melody = if (withSample) EditorState.sampleMelody() else EditorState.defaultMelody(),
        instrument = instrument,
        cursorMeasure = if (withSample) 1 else 0,
        cursorEventIndex = if (withSample) 3 else 0,
    )
}
