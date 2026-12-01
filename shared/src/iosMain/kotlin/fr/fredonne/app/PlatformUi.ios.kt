package fr.fredonne.app

import androidx.compose.runtime.Composable
import platform.UIKit.UIDevice
import platform.UIKit.UIUserInterfaceIdiomPad

/** iOS n'a pas de bouton retour système : les écrans se ferment par leurs propres commandes. */
@Composable
actual fun SystemBackHandler(enabled: Boolean, onBack: () -> Unit) = Unit

@Composable
actual fun isLargeScreen(): Boolean =
    UIDevice.currentDevice.userInterfaceIdiom == UIUserInterfaceIdiomPad
