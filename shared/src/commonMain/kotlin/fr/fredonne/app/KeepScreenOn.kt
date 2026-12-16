package fr.fredonne.app

import androidx.compose.runtime.Composable

/** Empêche la mise en veille de l'écran tant que ce composable est dans la composition. */
@Composable
expect fun KeepScreenOn()
