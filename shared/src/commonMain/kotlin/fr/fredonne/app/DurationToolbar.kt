package fr.fredonne.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.fredonne.core.music.Durations
import fr.fredonne.core.music.Fraction

/**
 * Barre de figures rythmiques avec icônes vectorielles (ronde, blanche, noire, croche,
 * double croche), point de prolongation, triolet et silence — cibles >= 48 dp.
 */
@Composable
internal fun DurationToolbar(
    selectedDuration: Fraction,
    dotted: Boolean,
    onSelectDuration: (Fraction) -> Unit,
    onToggleDotted: () -> Unit,
    onInsertRest: () -> Unit,
    onToggleTuplet: (() -> Unit)? = null,
    tupletActive: Boolean = false,
) {
    val palette = LocalFredonnePalette.current
    val items = listOf(
        Durations.WHOLE to tr("Ronde", "Whole"),
        Durations.HALF to tr("Blanche", "Half"),
        Durations.QUARTER to tr("Noire", "Quarter"),
        Durations.EIGHTH to tr("Croche", "Eighth"),
        Durations.SIXTEENTH to tr("Double", "16th"),
    )
    val scroll = rememberScrollState()

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalFadeEdge(scroll, palette.paper)
            .horizontalScroll(scroll)
            .padding(horizontal = 8.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items.forEach { (duration, label) ->
            val isSelected = selectedDuration == duration
            DurationChip(
                label = label,
                selected = isSelected,
                onClick = { onSelectDuration(duration) },
                icon = { fg -> NoteValueGlyph(duration = duration, color = fg, modifier = Modifier.size(18.dp)) },
            )
        }

        DurationChip(
            label = tr("Point", "Dot"),
            selected = dotted,
            activeBg = palette.amberContainer,
            activeFg = palette.onAmberContainer,
            activeBorder = palette.amberAccent,
            onClick = onToggleDotted,
            icon = { fg ->
                Canvas(modifier = Modifier.size(12.dp)) {
                    drawCircle(color = fg, radius = size.minDimension * 0.28f)
                }
            },
        )

        if (onToggleTuplet != null) {
            DurationChip(
                label = tr("Triolet", "Triplet"),
                selected = tupletActive,
                onClick = onToggleTuplet,
                icon = { fg ->
                    Text("3", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = fg)
                },
            )
        }

        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .heightIn(min = 48.dp)
                .background(palette.surfaceVariant)
                .border(1.dp, palette.borderStrong, RoundedCornerShape(10.dp))
                .clickable(role = Role.Button, onClick = onInsertRest)
                .padding(horizontal = 12.dp, vertical = 6.dp)
                .semantics { contentDescription = tr("Insérer un silence", "Insert a rest") },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            RestGlyph(color = palette.ink, modifier = Modifier.size(14.dp))
            Text(
                text = tr("Silence", "Rest"),
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = palette.ink,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun DurationChip(
    label: String,
    selected: Boolean,
    activeBg: Color = LocalFredonnePalette.current.sage,
    activeFg: Color = LocalFredonnePalette.current.onSage,
    activeBorder: Color = LocalFredonnePalette.current.sage,
    onClick: () -> Unit,
    icon: @Composable (Color) -> Unit,
) {
    val palette = LocalFredonnePalette.current
    val bg = if (selected) activeBg else palette.card
    val fg = if (selected) activeFg else palette.ink
    val border = if (selected) activeBorder else palette.borderStrong

    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .heightIn(min = 48.dp)
            .background(bg)
            .border(1.dp, border, RoundedCornerShape(10.dp))
            .clickable(role = Role.Tab, onClick = onClick)
            .semantics { this.selected = selected }
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        icon(fg)
        Text(
            text = label,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = fg,
            maxLines = 1,
        )
    }
}

@Composable
private fun NoteValueGlyph(duration: Fraction, color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val cx = w * 0.36f
        val cy = h * 0.72f
        val rx = w * 0.24f
        val ry = h * 0.17f
        val isWhole = duration >= Durations.WHOLE
        val isHalf = duration >= Durations.HALF && duration < Durations.WHOLE

        if (isWhole) {
            drawOval(
                color = color,
                topLeft = Offset(w * 0.5f - rx * 1.1f, h * 0.52f - ry),
                size = Size(rx * 2.2f, ry * 2f),
                style = Stroke(width = 2.dp.toPx()),
            )
            return@Canvas
        }

        if (isHalf) {
            drawOval(
                color = color,
                topLeft = Offset(cx - rx, cy - ry),
                size = Size(rx * 2f, ry * 2f),
                style = Stroke(width = 1.8.dp.toPx()),
            )
        } else {
            drawOval(
                color = color,
                topLeft = Offset(cx - rx, cy - ry),
                size = Size(rx * 2f, ry * 2f),
            )
        }

        val stemX = cx + rx - 0.5.dp.toPx()
        val stemTop = h * 0.14f
        drawLine(
            color = color,
            start = Offset(stemX, cy),
            end = Offset(stemX, stemTop),
            strokeWidth = 1.6.dp.toPx(),
        )

        val flagCount = when {
            duration <= Durations.SIXTEENTH -> 2
            duration <= Durations.EIGHTH -> 1
            else -> 0
        }
        repeat(flagCount) { idx ->
            val fy = stemTop + idx * h * 0.20f
            val path = Path().apply {
                moveTo(stemX, fy)
                quadraticTo(stemX + w * 0.32f, fy + h * 0.08f, stemX + w * 0.26f, fy + h * 0.28f)
            }
            drawPath(path, color = color, style = Stroke(width = 1.6.dp.toPx()))
        }
    }
}

@Composable
private fun RestGlyph(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val path = Path().apply {
            moveTo(w * 0.35f, h * 0.12f)
            lineTo(w * 0.68f, h * 0.40f)
            lineTo(w * 0.32f, h * 0.62f)
            lineTo(w * 0.68f, h * 0.88f)
        }
        drawPath(path, color = color, style = Stroke(width = 1.8.dp.toPx()))
    }
}
