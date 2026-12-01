package fr.fredonne.app

import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration

@Composable
actual fun SystemBackHandler(enabled: Boolean, onBack: () -> Unit) {
    // Absent des rendus hors activité (captures d'écran).
    if (LocalOnBackPressedDispatcherOwner.current == null) return
    BackHandler(enabled = enabled, onBack = onBack)
}

@Composable
actual fun isLargeScreen(): Boolean = LocalConfiguration.current.smallestScreenWidthDp >= 600
