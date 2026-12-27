package fr.fredonne.app

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToDownIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.fredonne.core.music.Key
import kotlin.math.abs
import fr.fredonne.core.music.Mode
import fr.fredonne.core.music.Pitch
import fr.fredonne.core.music.Step

/**
 * Clavier tactile réactif :
 * - Déclenchement immédiat à l'appui (`awaitFirstDown`) + retour haptique + glissando continu.
 * - Mode 1 oct., 2 oct. (défilement horizontal si écran étroit pour garder >= 48 dp par touche),
 *   et mode simplifié « Gamme » (touches diatoniques de la tonalité affichée uniquement).
 * - Parcours TalkBack/VoiceOver dans l'ordre chromatique via `traversalIndex`.
 */
@Composable
internal fun PianoKeyboard(
    baseOctave: Int,
    octavesPreference: Int?,
    scaleOnly: Boolean,
    displayedKey: Key,
    onOctavesChange: (Int) -> Unit,
    onToggleScaleOnly: () -> Unit,
    onOctaveShift: (Int) -> Unit,
    onPressNote: (Pitch) -> Unit,
    keyHeight: Dp = 128.dp,
    modifier: Modifier = Modifier,
) {
    val palette = LocalFredonnePalette.current
    val haptic = LocalHapticFeedback.current
    val latestOnPress by rememberUpdatedState(onPressNote)

    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val availWidth = maxWidth
        val defaultOctaves = if (availWidth >= 600.dp) 2 else 1
        val octaves = (octavesPreference ?: defaultOctaves).coerceIn(1, 2)
        val totalWhiteCount = 7 * octaves
        val minKeyWidth = 52.dp
        val neededWidth = minKeyWidth * totalWhiteCount
        val useScroll = !scaleOnly && availWidth < neededWidth
        val whiteKeyWidth = if (useScroll) minKeyWidth else (availWidth / totalWhiteCount)

        Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            val headerScroll = rememberScrollState()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalFadeEdge(headerScroll, palette.paper)
                    .horizontalScroll(headerScroll)
                    .padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                KeyboardChip(
                    label = tr("−1 oct", "−1 oct"),
                    description = tr("Descendre d'une octave", "Shift down one octave"),
                    enabled = baseOctave > 2,
                    selected = false,
                    onClick = { onOctaveShift(-1) },
                )
                KeyboardChip(
                    label = trf("Do{0}", "C{0}", baseOctave),
                    description = trf("Octave courante : Do {0}", "Current octave: C {0}", baseOctave),
                    enabled = false,
                    selected = false,
                    onClick = {},
                )
                KeyboardChip(
                    label = tr("+1 oct", "+1 oct"),
                    description = tr("Monter d'une octave", "Shift up one octave"),
                    enabled = baseOctave < 6,
                    selected = false,
                    onClick = { onOctaveShift(1) },
                )
                KeyboardChip(
                    label = if (octaves == 2) tr("2 oct.", "2 oct.") else tr("1 oct.", "1 oct."),
                    description = if (octaves == 2) tr("Afficher une octave", "Show one octave") else tr("Afficher deux octaves", "Show two octaves"),
                    enabled = !scaleOnly,
                    selected = octaves == 2 && !scaleOnly,
                    onClick = { onOctavesChange(if (octaves == 2) 1 else 2) },
                )
                KeyboardChip(
                    label = tr("Gamme", "Scale"),
                    description = tr("Clavier simplifié sur la gamme courante", "Simplified keyboard for the current scale"),
                    enabled = true,
                    selected = scaleOnly,
                    onClick = onToggleScaleOnly,
                )
            }

            if (scaleOnly) {
                ScaleOnlyKeyboardRow(
                    baseOctave = baseOctave,
                    key = displayedKey,
                    keyHeight = keyHeight,
                    onPress = { pitch ->
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        latestOnPress(pitch)
                    },
                )
            } else {
                val hScroll = rememberScrollState()
                val containerModifier = if (useScroll) {
                    Modifier
                        .fillMaxWidth()
                        .horizontalFadeEdge(hScroll, palette.paper)
                        .horizontalScroll(hScroll)
                } else {
                    Modifier.fillMaxWidth()
                }
                Box(modifier = containerModifier) {
                    val boardWidth = if (useScroll) neededWidth else availWidth
                    ChromaticPianoBoard(
                        baseOctave = baseOctave,
                        octaves = octaves,
                        whiteKeyWidth = whiteKeyWidth,
                        keyHeight = keyHeight,
                        boardWidth = boardWidth,
                        scrollable = useScroll,
                        scrollState = hScroll,
                        onPress = { pitch ->
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            latestOnPress(pitch)
                        },
                    )
                }
            }
        }
    }
}

internal fun isScrollableKeyDrag(
    dx: Float,
    dy: Float,
    startScroll: Int,
    currentScroll: Int,
    consumed: Boolean,
    touchSlopPx: Float,
): Boolean = consumed || currentScroll != startScroll || abs(dx) > touchSlopPx || abs(dy) > touchSlopPx

/** Suit chaque doigt à part : une note n'est saisie qu'à la levée d'un doigt qui n'a pas fait défiler. */
internal class KeyTapTracker(private val touchSlopPx: Float) {
    private class Tap(val midi: Int, val x: Float, val y: Float, val scroll: Int)

    private val taps = LinkedHashMap<Long, Tap>()

    val pressedMidi: Int? get() = taps.values.lastOrNull()?.midi

    fun down(pointer: Long, midi: Int, x: Float, y: Float, scroll: Int) {
        taps[pointer] = Tap(midi, x, y, scroll)
    }

    /** Rend la note à saisir, s'il y en a une. */
    fun update(pointer: Long, x: Float, y: Float, scroll: Int, consumed: Boolean, released: Boolean): Int? {
        val tap = taps[pointer] ?: return null
        if (isScrollableKeyDrag(x - tap.x, y - tap.y, tap.scroll, scroll, consumed, touchSlopPx)) {
            taps.remove(pointer)
            return null
        }
        if (!released) return null
        taps.remove(pointer)
        return tap.midi
    }
}

@Composable
private fun ScaleOnlyKeyboardRow(
    baseOctave: Int,
    key: Key,
    keyHeight: Dp,
    onPress: (Pitch) -> Unit,
) {
    val palette = LocalFredonnePalette.current
    val intervals = if (key.mode == Mode.MAJOR) {
        intArrayOf(0, 2, 4, 5, 7, 9, 11, 12)
    } else {
        intArrayOf(0, 2, 3, 5, 7, 8, 10, 12)
    }
    val tonic = Pitch(key.tonicStep, baseOctave, key.tonicAlter)
    val scalePitches = remember(tonic, key.mode) {
        intervals.map { semitones ->
            val targetMidi = (tonic.midi + semitones).coerceIn(24, 108)
            fr.fredonne.core.music.MusicTheory.spellPitch(targetMidi, key)
        }
    }
    var pressedIndex by remember { mutableStateOf<Int?>(null) }

    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val minKeyWidth = 48.dp
        val spacing = 6.dp
        val neededWidth = minKeyWidth * scalePitches.size + spacing * (scalePitches.size - 1) + 16.dp
        val useScroll = maxWidth < neededWidth
        val rowScroll = rememberScrollState()
        val rowModifier = if (useScroll) {
            Modifier
                .fillMaxWidth()
                .height(keyHeight.coerceAtLeast(64.dp))
                .horizontalFadeEdge(rowScroll, palette.paper)
                .horizontalScroll(rowScroll)
                .padding(horizontal = 8.dp)
                .semantics { isTraversalGroup = true }
        } else {
            Modifier
                .fillMaxWidth()
                .height(keyHeight.coerceAtLeast(64.dp))
                .padding(horizontal = 8.dp)
                .semantics { isTraversalGroup = true }
        }

        Row(
            modifier = rowModifier,
            horizontalArrangement = Arrangement.spacedBy(spacing),
        ) {
            scalePitches.forEachIndexed { idx, pitch ->
                val pressed = pressedIndex == idx
                val isTonic = idx == 0 || idx == scalePitches.lastIndex
                val label = pitchDisplayName(pitch)
                val bg = when {
                    pressed -> palette.sage
                    isTonic -> palette.sageContainer
                    else -> palette.card
                }
                val fg = when {
                    pressed -> palette.onSage
                    isTonic -> palette.onSageContainer
                    else -> palette.ink
                }
                val keySizeModifier = if (useScroll) Modifier.width(minKeyWidth) else Modifier.weight(1f)
                Box(
                    modifier = keySizeModifier
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(10.dp))
                        .background(bg)
                        .border(1.dp, if (isTonic) palette.sage else palette.borderStrong, RoundedCornerShape(10.dp))
                        .pointerInput(pitch, useScroll, rowScroll) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                pressedIndex = idx
                                if (!useScroll) {
                                    onPress(pitch)
                                    try {
                                        do {
                                            val event = awaitPointerEvent()
                                        } while (event.changes.any { it.pressed })
                                    } finally {
                                        if (pressedIndex == idx) pressedIndex = null
                                    }
                                } else {
                                    val startScroll = rowScroll.value
                                    val pointerId = down.id
                                    var dragged = false
                                    var releasedCleanly = false
                                    try {
                                        while (true) {
                                            val event = awaitPointerEvent(PointerEventPass.Final)
                                            val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                                            if (isScrollableKeyDrag(
                                                    dx = change.position.x - down.position.x,
                                                    dy = change.position.y - down.position.y,
                                                    startScroll = startScroll,
                                                    currentScroll = rowScroll.value,
                                                    consumed = change.isConsumed,
                                                    touchSlopPx = viewConfiguration.touchSlop,
                                                )
                                            ) {
                                                dragged = true
                                                if (pressedIndex == idx) pressedIndex = null
                                                break
                                            }
                                            if (!change.pressed) {
                                                releasedCleanly = !dragged && !change.isConsumed
                                                break
                                            }
                                        }
                                    } finally {
                                        if (pressedIndex == idx) pressedIndex = null
                                    }
                                    if (releasedCleanly) {
                                        onPress(pitch)
                                    }
                                }
                            }
                        }
                        .semantics {
                            contentDescription = label
                            traversalIndex = pitch.midi.toFloat()
                            onClick(label = label) {
                                onPress(pitch)
                                true
                            }
                        },
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    Column(
                        modifier = Modifier.padding(bottom = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = pitchShortStepLabel(pitch),
                            fontSize = 14.sp,
                            fontWeight = if (isTonic) FontWeight.Bold else FontWeight.SemiBold,
                            color = fg,
                            maxLines = 1,
                        )
                        Text(
                            text = "${idx + 1}",
                            fontSize = 11.sp,
                            color = fg.copy(alpha = 0.72f),
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ChromaticPianoBoard(
    baseOctave: Int,
    octaves: Int,
    whiteKeyWidth: Dp,
    keyHeight: Dp,
    boardWidth: Dp,
    scrollable: Boolean,
    scrollState: ScrollState,
    onPress: (Pitch) -> Unit,
) {
    val palette = LocalFredonnePalette.current
    val whiteSteps = remember(baseOctave, octaves) {
        buildList {
            for (o in 0 until octaves) {
                for (s in Step.entries) {
                    add(Pitch(s, baseOctave + o, 0))
                }
            }
        }
    }
    val blackSpecs = remember(baseOctave, octaves) {
        buildList {
            for (o in 0 until octaves) {
                val baseIdx = o * 7
                add((baseIdx + 0.69f) to Pitch(Step.C, baseOctave + o, 1))
                add((baseIdx + 1.69f) to Pitch(Step.D, baseOctave + o, 1))
                add((baseIdx + 3.69f) to Pitch(Step.F, baseOctave + o, 1))
                add((baseIdx + 4.69f) to Pitch(Step.G, baseOctave + o, 1))
                add((baseIdx + 5.69f) to Pitch(Step.A, baseOctave + o, 1))
            }
        }
    }

    var pressedMidi by remember { mutableStateOf<Int?>(null) }
    val whiteBounds = remember { mutableMapOf<Int, Rect>() }
    val blackBounds = remember { mutableMapOf<Int, Rect>() }
    val midiToPitch = remember(whiteSteps, blackSpecs) {
        (whiteSteps + blackSpecs.map { it.second }).associateBy { it.midi }
    }

    val blackHitHalfWidthPx = with(LocalDensity.current) { 24.dp.toPx() }
    fun hitTestMidi(x: Float, y: Float): Int? {
        for ((midi, rect) in blackBounds) {
            val centerX = (rect.left + rect.right) / 2f
            val halfW = maxOf(rect.width / 2f, blackHitHalfWidthPx)
            if (y in rect.top..rect.bottom && x in (centerX - halfW)..(centerX + halfW)) return midi
        }
        for ((midi, rect) in whiteBounds) {
            if (rect.contains(androidx.compose.ui.geometry.Offset(x, y))) return midi
        }
        return null
    }

    val blackWidth = whiteKeyWidth * 0.68f
    val blackHeight = keyHeight * 0.60f

    Box(
        modifier = Modifier
            .width(boardWidth)
            .height(keyHeight)
            .padding(horizontal = 4.dp)
            .semantics { isTraversalGroup = true }
            .pointerInput(whiteSteps, blackSpecs, scrollable, scrollState) {
                if (scrollable) {
                    val taps = KeyTapTracker(viewConfiguration.touchSlop)
                    try {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Final)
                                event.changes.forEach { change ->
                                    val x = change.position.x
                                    val y = change.position.y
                                    if (change.changedToDownIgnoreConsumed()) {
                                        hitTestMidi(x, y)?.let {
                                            taps.down(change.id.value, it, x, y, scrollState.value)
                                        }
                                    } else {
                                        taps.update(
                                            pointer = change.id.value,
                                            x = x,
                                            y = y,
                                            scroll = scrollState.value,
                                            consumed = change.isConsumed,
                                            released = !change.pressed,
                                        )?.let { midi -> midiToPitch[midi]?.let(onPress) }
                                    }
                                }
                                pressedMidi = taps.pressedMidi
                            }
                        }
                    } finally {
                        pressedMidi = null
                    }
                } else {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        var active = hitTestMidi(down.position.x, down.position.y)
                        if (active != null) {
                            pressedMidi = active
                            midiToPitch[active]?.let(onPress)
                        }
                        try {
                            while (true) {
                                val event = awaitPointerEvent()
                                val current = event.changes.firstOrNull { it.pressed } ?: break
                                val next = hitTestMidi(current.position.x, current.position.y)
                                if (next != null && next != active) {
                                    active = next
                                    pressedMidi = next
                                    midiToPitch[next]?.let(onPress)
                                }
                            }
                        } finally {
                            pressedMidi = null
                        }
                    }
                }
            },
    ) {
        Row(modifier = Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            whiteSteps.forEach { pitch ->
                val isPressed = pressedMidi == pitch.midi
                val desc = pitchDisplayName(pitch)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .onGloballyPositioned { coords ->
                            val pos = coords.positionInParent()
                            whiteBounds[pitch.midi] = Rect(
                                pos.x, pos.y,
                                pos.x + coords.size.width, pos.y + coords.size.height,
                            )
                        }
                        .clip(RoundedCornerShape(bottomStart = 6.dp, bottomEnd = 6.dp))
                        .background(
                            Brush.verticalGradient(
                                if (isPressed) palette.whiteKeyPressed else palette.whiteKey,
                            ),
                        )
                        .border(1.dp, palette.keyBorder, RoundedCornerShape(bottomStart = 6.dp, bottomEnd = 6.dp))
                        .semantics {
                            contentDescription = desc
                            traversalIndex = pitch.midi.toFloat()
                            onClick(label = desc) {
                                onPress(pitch)
                                true
                            }
                        },
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    Text(
                        text = pitchShortStepLabel(pitch),
                        fontSize = 11.sp,
                        fontWeight = if (pitch.step == Step.C) FontWeight.Bold else FontWeight.Medium,
                        color = Color(0xFF2B2822),
                        maxLines = 1,
                        modifier = Modifier.padding(bottom = 8.dp),
                    )
                }
            }
        }

        blackSpecs.forEach { (slot, pitch) ->
            val isPressed = pressedMidi == pitch.midi
            val desc = pitchDisplayName(pitch)
            val xOffset = whiteKeyWidth * slot
            Box(
                modifier = Modifier
                    .offset(x = xOffset)
                    .width(blackWidth)
                    .height(blackHeight)
                    .onGloballyPositioned { coords ->
                        val pos = coords.positionInParent()
                        blackBounds[pitch.midi] = Rect(
                            pos.x, pos.y,
                            pos.x + coords.size.width, pos.y + coords.size.height,
                        )
                    }
                    .clip(RoundedCornerShape(bottomStart = 5.dp, bottomEnd = 5.dp))
                    .background(
                        Brush.verticalGradient(
                            if (isPressed) palette.blackKeyPressed else palette.blackKey,
                        ),
                    )
                    .semantics {
                        contentDescription = desc
                        traversalIndex = pitch.midi.toFloat()
                        onClick(label = desc) {
                            onPress(pitch)
                            true
                        }
                    },
            )
        }
    }
}

@Composable
private fun KeyboardChip(
    label: String,
    description: String,
    enabled: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val palette = LocalFredonnePalette.current
    val bg = when {
        selected -> palette.sage
        else -> palette.surfaceVariant
    }
    val fg = when {
        selected -> palette.onSage
        enabled -> palette.ink
        else -> palette.muted
    }
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .heightIn(min = 48.dp)
            .widthIn(min = 48.dp)
            .background(bg)
            .border(1.dp, if (selected) palette.sage else palette.borderStrong, RoundedCornerShape(8.dp))
            .then(
                if (enabled) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier,
            )
            .padding(horizontal = 8.dp, vertical = 4.dp)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Text(label, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = fg, maxLines = 1)
    }
}

internal fun pitchShortStepLabel(pitch: Pitch): String {
    val base = when (Strings.language) {
        AppLanguage.EN -> pitch.step.name
        AppLanguage.DE -> if (pitch.step == Step.B && pitch.alter == 0) "H" else if (pitch.step == Step.B && pitch.alter == -1) "B" else pitch.step.name
        AppLanguage.ES, AppLanguage.IT -> when (pitch.step) {
            Step.C -> "Do"
            Step.D -> "Re"
            Step.E -> "Mi"
            Step.F -> "Fa"
            Step.G -> "Sol"
            Step.A -> "La"
            Step.B -> "Si"
        }
        AppLanguage.PT -> when (pitch.step) {
            Step.C -> "Dó"
            Step.D -> "Ré"
            Step.E -> "Mi"
            Step.F -> "Fá"
            Step.G -> "Sol"
            Step.A -> "Lá"
            Step.B -> "Si"
        }
        AppLanguage.FR -> when (pitch.step) {
            Step.C -> "Do"
            Step.D -> "Ré"
            Step.E -> "Mi"
            Step.F -> "Fa"
            Step.G -> "Sol"
            Step.A -> "La"
            Step.B -> "Si"
        }
    }
    val acc = when {
        pitch.alter > 0 -> "♯"
        pitch.alter < 0 && !(Strings.language == AppLanguage.DE && pitch.step == Step.B && pitch.alter == -1) -> "♭"
        else -> ""
    }
    return "$base$acc"
}

internal fun pitchDisplayName(pitch: Pitch): String = "${pitchShortStepLabel(pitch)} ${pitch.octave}"
