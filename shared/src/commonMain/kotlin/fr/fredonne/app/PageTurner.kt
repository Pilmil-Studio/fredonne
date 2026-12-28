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

internal enum class PedalActionMode(val prefCode: String) {
    PAGE_TURN("page"),
    HALF_PAGE_TURN("half"),
    PLAY_PAUSE_AND_NEXT("play_next"),
    ;

    companion object {
        fun fromPref(code: String?): PedalActionMode =
            entries.firstOrNull { it.prefCode == code } ?: PAGE_TURN
    }
}

internal data class PedalConfig(
    val mode: PedalActionMode = PedalActionMode.PAGE_TURN,
    val swapDirection: Boolean = false,
    val allowVolumeKeys: Boolean = false,
)

internal sealed interface PedalAction {
    data object NextPage : PedalAction
    data object PreviousPage : PedalAction
    data object TogglePlayPause : PedalAction
}

internal data class PedalDiagnostic(
    val keyLabel: String,
    val action: PedalAction,
    val timestampMs: Long,
)

/**
 * Associe une touche clavier/pédale Bluetooth HID à un changement de page.
 * Les pédales AirTurn, PageFlip, Donner, BlueTurn envoient généralement `PageUp`/`PageDown`,
 * les flèches directionnelles, parfois Volume ou Espace/Entrée.
 */
internal fun pageTurnDirectionForKey(
    key: Key,
    allowArrows: Boolean,
    allowVolumeKeys: Boolean = false,
    swapDirection: Boolean = false,
): PageTurnDirection? {
    val raw = when (key) {
        Key.PageDown -> PageTurnDirection.NEXT
        Key.PageUp -> PageTurnDirection.PREVIOUS
        Key.DirectionDown, Key.DirectionRight -> if (allowArrows) PageTurnDirection.NEXT else null
        Key.DirectionUp, Key.DirectionLeft -> if (allowArrows) PageTurnDirection.PREVIOUS else null
        Key.VolumeDown -> if (allowVolumeKeys) PageTurnDirection.NEXT else null
        Key.VolumeUp -> if (allowVolumeKeys) PageTurnDirection.PREVIOUS else null
        else -> null
    } ?: return null
    return if (!swapDirection) raw else when (raw) {
        PageTurnDirection.NEXT -> PageTurnDirection.PREVIOUS
        PageTurnDirection.PREVIOUS -> PageTurnDirection.NEXT
    }
}

internal fun pedalActionForKey(
    key: Key,
    allowArrows: Boolean,
    config: PedalConfig,
): PedalAction? {
    if (config.mode == PedalActionMode.PLAY_PAUSE_AND_NEXT && (key == Key.Spacebar || key == Key.Enter)) {
        return PedalAction.TogglePlayPause
    }
    val dir = pageTurnDirectionForKey(
        key = key,
        allowArrows = allowArrows,
        allowVolumeKeys = config.allowVolumeKeys,
        swapDirection = config.swapDirection,
    ) ?: return null
    return if (config.mode == PedalActionMode.PLAY_PAUSE_AND_NEXT) {
        when (dir) {
            PageTurnDirection.PREVIOUS -> PedalAction.TogglePlayPause
            PageTurnDirection.NEXT -> PedalAction.NextPage
        }
    } else {
        when (dir) {
            PageTurnDirection.NEXT -> PedalAction.NextPage
            PageTurnDirection.PREVIOUS -> PedalAction.PreviousPage
        }
    }
}

internal fun pageTurnDirectionForEvent(
    event: KeyEvent,
    allowArrows: Boolean,
    allowVolumeKeys: Boolean = false,
    swapDirection: Boolean = false,
): PageTurnDirection? {
    if (event.type != KeyEventType.KeyDown) return null
    if (event.isAltPressed || event.isCtrlPressed || event.isMetaPressed) return null
    return pageTurnDirectionForKey(
        key = event.key,
        allowArrows = allowArrows,
        allowVolumeKeys = allowVolumeKeys,
        swapDirection = swapDirection,
    )
}

internal fun pedalActionForEvent(
    event: KeyEvent,
    allowArrows: Boolean,
    config: PedalConfig,
): PedalAction? {
    if (event.type != KeyEventType.KeyDown) return null
    if (event.isAltPressed || event.isCtrlPressed || event.isMetaPressed) return null
    return pedalActionForKey(event.key, allowArrows, config)
}

internal fun pedalKeyDisplayName(key: Key): String = when (key) {
    Key.PageDown -> "Page Down"
    Key.PageUp -> "Page Up"
    Key.DirectionRight -> "→"
    Key.DirectionLeft -> "←"
    Key.DirectionDown -> "↓"
    Key.DirectionUp -> "↑"
    Key.VolumeDown -> "Volume −"
    Key.VolumeUp -> "Volume +"
    Key.Spacebar -> tr("Espace", "Space")
    Key.Enter -> tr("Entrée", "Enter")
    else -> key.toString()
}

/**
 * Calcule la position de défilement cible (en pixels) calée sur les systèmes de portée,
 * en conservant un système de recouvrement quand plusieurs systèmes tiennent à l'écran.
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

/**
 * Calcule la cible de défilement en mode demi-page (style forScore).
 */
internal fun computeHalfPageTurnTargetPx(
    currentScrollPx: Int,
    maxScrollPx: Int,
    viewportHeightPx: Float,
    direction: PageTurnDirection,
): Int {
    if (maxScrollPx <= 0) return 0
    val clamped = currentScrollPx.coerceIn(0, maxScrollPx)
    if (viewportHeightPx <= 0f) return clamped
    val halfStep = (viewportHeightPx * 0.52f).roundToInt().coerceAtLeast(48)
    return when (direction) {
        PageTurnDirection.NEXT -> (clamped + halfStep).coerceIn(0, maxScrollPx)
        PageTurnDirection.PREVIOUS -> (clamped - halfStep).coerceIn(0, maxScrollPx)
    }
}
