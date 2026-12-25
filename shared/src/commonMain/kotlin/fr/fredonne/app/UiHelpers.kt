package fr.fredonne.app

import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

internal enum class WindowWidthClass { COMPACT, MEDIUM, EXPANDED }

internal fun windowWidthClassFor(widthDp: Dp): WindowWidthClass = when {
    widthDp >= 840.dp -> WindowWidthClass.EXPANDED
    widthDp >= 600.dp -> WindowWidthClass.MEDIUM
    else -> WindowWidthClass.COMPACT
}

/**
 * Fondu latéral discret sur une rangée défilable horizontalement, afin de rendre
 * perceptible la présence d'actions hors champ (WCAG / Issue #33).
 */
internal fun Modifier.horizontalFadeEdge(
    scrollState: ScrollState,
    backgroundColor: Color,
    fadeWidthDp: Dp = 24.dp,
): Modifier = drawWithContent {
    drawContent()
    val fadePx = fadeWidthDp.toPx().coerceAtMost(size.width / 4f)
    if (fadePx <= 1f || scrollState.maxValue <= 0) return@drawWithContent
    if (scrollState.value > 0) {
        drawRect(
            brush = Brush.horizontalGradient(
                colors = listOf(backgroundColor, backgroundColor.copy(alpha = 0f)),
                startX = 0f,
                endX = fadePx,
            ),
            topLeft = Offset.Zero,
            size = Size(fadePx, size.height),
        )
    }
    if (scrollState.value < scrollState.maxValue) {
        drawRect(
            brush = Brush.horizontalGradient(
                colors = listOf(backgroundColor.copy(alpha = 0f), backgroundColor),
                startX = size.width - fadePx,
                endX = size.width,
            ),
            topLeft = Offset(size.width - fadePx, 0f),
            size = Size(fadePx, size.height),
        )
    }
}

/** Transforme un titre libre en nom de fichier sûr multiplateforme. */
internal fun sanitizeFileName(title: String, fallback: String = "fredonne_partition"): String {
    val normalized = title.trim()
        .lowercase()
        .replace(Regex("[àáâãäå]"), "a")
        .replace(Regex("[ç]"), "c")
        .replace(Regex("[èéêë]"), "e")
        .replace(Regex("[ìíîï]"), "i")
        .replace(Regex("[ñ]"), "n")
        .replace(Regex("[òóôõö]"), "o")
        .replace(Regex("[ùúûü]"), "u")
        .replace(Regex("[ýÿ]"), "y")
        .replace(Regex("[^a-z0-9]+"), "_")
        .trim('_')
    return normalized.take(48).ifEmpty { fallback }
}

/** Alias pratique pour éviter d'importer un composeur d'ombre partout. */
@Composable
internal fun currentWindowBackground(): Color = LocalFredonnePalette.current.paper
