package fr.fredonne.app

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

internal enum class PageTurnDirection {
    NEXT,
    PREVIOUS,
}

/**
 * Associe une touche clavier/pédale Bluetooth HID à un changement de page.
 *
 * Les pédales de tourneur de pages (AirTurn, PageFlip, Donner, BlueTurn…) envoient
 * généralement `PageUp`/`PageDown` ou les flèches directionnelles.
 * [allowArrows] est désactivé quand un autre contrôle (champ texte, curseur) peut
 * légitimement consommer les flèches.
 */
internal fun pageTurnDirectionForKey(
    key: Key,
    allowArrows: Boolean,
): PageTurnDirection? = when (key) {
    Key.PageDown -> PageTurnDirection.NEXT
    Key.PageUp -> PageTurnDirection.PREVIOUS
    Key.DirectionDown, Key.DirectionRight -> if (allowArrows) PageTurnDirection.NEXT else null
    Key.DirectionUp, Key.DirectionLeft -> if (allowArrows) PageTurnDirection.PREVIOUS else null
    else -> null
}

internal fun pageTurnDirectionForEvent(
    event: KeyEvent,
    allowArrows: Boolean,
): PageTurnDirection? {
    if (event.type != KeyEventType.KeyDown) return null
    if (event.isAltPressed || event.isCtrlPressed || event.isMetaPressed) return null
    return pageTurnDirectionForKey(event.key, allowArrows = allowArrows)
}

/**
 * Calcule la position de défilement cible (en pixels) pour un changement de page
 * calé sur les lignes de portée ([systemHeightPx]), en conservant une ligne de chevauchement
 * quand plusieurs systèmes tiennent à l'écran afin de garder un repère visuel.
 */
internal fun computePageTurnTargetPx(
    currentScrollPx: Int,
    maxScrollPx: Int,
    viewportHeightPx: Float,
    systemHeightPx: Float,
    contentTopPx: Float,
    systemCount: Int,
    direction: PageTurnDirection,
): Int {
    if (maxScrollPx <= 0) return 0
    val clampedCurrent = currentScrollPx.coerceIn(0, maxScrollPx)
    if (viewportHeightPx <= 0f || systemHeightPx <= 0f || systemCount <= 0) {
        return clampedCurrent
    }

    // Cas extrême (très grande police / écran paysage court) : une seule ligne dépasse la vue.
    if (systemHeightPx >= viewportHeightPx) {
        val stepPx = (viewportHeightPx * 0.85f).roundToInt().coerceAtLeast(1)
        val raw = when (direction) {
            PageTurnDirection.NEXT -> clampedCurrent + stepPx
            PageTurnDirection.PREVIOUS -> clampedCurrent - stepPx
        }
        return raw.coerceIn(0, maxScrollPx)
    }

    val systemsPerView = floor(viewportHeightPx / systemHeightPx).toInt().coerceAtLeast(1)
    val stepSystems = (systemsPerView - 1).coerceAtLeast(1)
    val lastSystem = systemCount - 1

    val targetPx = when (direction) {
        PageTurnDirection.NEXT -> {
            val currentTopSystem = floor(((clampedCurrent - contentTopPx) / systemHeightPx).coerceAtLeast(0f)).toInt()
            val targetSystem = (currentTopSystem + stepSystems).coerceAtMost(lastSystem)
            var candidate = (contentTopPx + targetSystem * systemHeightPx).roundToInt()
            if (candidate <= clampedCurrent) {
                val nextSystem = (currentTopSystem + 1).coerceAtMost(lastSystem)
                candidate = (contentTopPx + nextSystem * systemHeightPx).roundToInt()
            }
            if (candidate <= clampedCurrent) maxScrollPx else candidate
        }
        PageTurnDirection.PREVIOUS -> {
            val currentTopSystem = ceil(((clampedCurrent - contentTopPx) / systemHeightPx).coerceAtLeast(0f)).toInt()
            val targetSystem = (currentTopSystem - stepSystems).coerceAtLeast(0)
            var candidate = if (targetSystem == 0) 0 else (contentTopPx + targetSystem * systemHeightPx).roundToInt()
            if (candidate >= clampedCurrent && clampedCurrent > 0) {
                val prevSystem = (currentTopSystem - 1).coerceAtLeast(0)
                candidate = if (prevSystem == 0) 0 else (contentTopPx + prevSystem * systemHeightPx).roundToInt()
            }
            if (candidate >= clampedCurrent) 0 else candidate
        }
    }
    return targetPx.coerceIn(0, maxScrollPx)
}
