package fr.fredonne.app

import androidx.compose.runtime.Composable

interface FredonnePrefs {
    var onboarded: Boolean
    var preferredInstrumentId: String?

    /** Étendue du mini-clavier (1 ou 2 octaves) ; null = automatique selon la largeur. */
    var keyboardOctaves: Int?

    /** Langue de l'interface (« fr » ou « en ») ; null = automatique selon le système. */
    var language: String?
}

@Composable
expect fun rememberFredonnePrefs(): FredonnePrefs
