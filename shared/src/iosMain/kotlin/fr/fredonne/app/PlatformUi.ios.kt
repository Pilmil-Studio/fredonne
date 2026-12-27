@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package fr.fredonne.app

import androidx.compose.runtime.Composable
import platform.UIKit.UIApplication
import platform.UIKit.UIDevice
import platform.UIKit.UISceneActivationStateForegroundActive
import platform.UIKit.UIUserInterfaceIdiomPad
import platform.UIKit.UIViewController
import platform.UIKit.UIWindow
import platform.UIKit.UIWindowScene

/** iOS n'a pas de bouton retour système : les écrans se ferment par leurs propres commandes. */
@Composable
actual fun SystemBackHandler(enabled: Boolean, onBack: () -> Unit) = Unit

@Composable
actual fun isLargeScreen(): Boolean =
    UIDevice.currentDevice.userInterfaceIdiom == UIUserInterfaceIdiomPad

@Composable
actual fun SystemBarsAppearance(darkBackground: Boolean) = Unit

/** Remonte la scène active et la pile de modales présentées pour les sélecteurs et partages iOS. */
@Suppress("DEPRECATION")
internal fun findTopViewController(): UIViewController? {
    val app = UIApplication.sharedApplication
    val scenes = app.connectedScenes.filterIsInstance<UIWindowScene>()
    val activeScene = scenes.firstOrNull {
        it.activationState == UISceneActivationStateForegroundActive
    } ?: scenes.firstOrNull()

    val window = activeScene?.windows
        ?.filterIsInstance<UIWindow>()
        ?.firstOrNull { it.isKeyWindow() }
        ?: activeScene?.windows?.filterIsInstance<UIWindow>()?.firstOrNull()
        ?: app.keyWindow

    var vc = window?.rootViewController
    while (vc?.presentedViewController != null) {
        vc = vc.presentedViewController
    }
    return vc
}
