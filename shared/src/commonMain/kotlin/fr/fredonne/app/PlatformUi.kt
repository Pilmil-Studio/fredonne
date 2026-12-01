package fr.fredonne.app

import androidx.compose.runtime.Composable

/** Intercepte le retour système (bouton ou geste Android) tant que [enabled] est vrai. */
@Composable
expect fun SystemBackHandler(enabled: Boolean, onBack: () -> Unit)

/** Grand écran (tablette) : plus petite dimension d'au moins 600 dp, clavier ouvert ou non. */
@Composable
expect fun isLargeScreen(): Boolean
