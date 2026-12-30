package fr.fredonne.app

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import fr.fredonne.core.music.Durations
import fr.fredonne.core.music.Fraction
import fr.fredonne.core.music.Step

/** Actions clavier matérielles pour tablette, iPad et Chromebook. */
internal sealed interface EditorShortcut {
    data object TogglePlayPause : EditorShortcut
    data object Undo : EditorShortcut
    data object Redo : EditorShortcut
    data class InsertStep(val step: Step) : EditorShortcut
    data object InsertRest : EditorShortcut
    data class SelectDuration(val duration: Fraction) : EditorShortcut
    data object ToggleDotted : EditorShortcut
    data object ToggleTuplet : EditorShortcut
    data object CursorLeft : EditorShortcut
    data object CursorRight : EditorShortcut
    data class ShiftStep(val delta: Int) : EditorShortcut
    data class ShiftSemitone(val delta: Int) : EditorShortcut
    data class ShiftOctave(val delta: Int) : EditorShortcut
    data object Delete : EditorShortcut
    data object AddMeasure : EditorShortcut
    data object ToggleVoice : EditorShortcut
    data object CopyMeasures : EditorShortcut
    data object PasteMeasures : EditorShortcut
    data object OpenExport : EditorShortcut
}

/** Traduit une frappe clavier matériel (sans conflit avec la saisie de paroles ni le pupitre). */
internal fun editorShortcutForEvent(event: KeyEvent): EditorShortcut? = editorShortcutForKey(
    key = event.key,
    type = event.type,
    ctrl = event.isCtrlPressed,
    shift = event.isShiftPressed,
    alt = event.isAltPressed,
    meta = event.isMetaPressed,
)

/** Logique pure de traduction des raccourcis clavier (testable sans dépendance Android). */
internal fun editorShortcutForKey(
    key: Key,
    type: KeyEventType = KeyEventType.KeyDown,
    ctrl: Boolean = false,
    shift: Boolean = false,
    alt: Boolean = false,
    meta: Boolean = false,
): EditorShortcut? {
    if (type != KeyEventType.KeyDown) return null
    val mod = ctrl || meta

    if (mod && !alt) {
        return when (key) {
            Key.Z -> if (shift) EditorShortcut.Redo else EditorShortcut.Undo
            Key.Y -> EditorShortcut.Redo
            Key.C -> EditorShortcut.CopyMeasures
            Key.V -> EditorShortcut.PasteMeasures
            Key.E -> EditorShortcut.OpenExport
            else -> null
        }
    }
    if (alt) return null

    return when (key) {
        Key.Spacebar -> EditorShortcut.TogglePlayPause
        Key.A -> EditorShortcut.InsertStep(Step.A)
        Key.B -> EditorShortcut.InsertStep(Step.B)
        Key.C -> EditorShortcut.InsertStep(Step.C)
        Key.D -> EditorShortcut.InsertStep(Step.D)
        Key.E -> EditorShortcut.InsertStep(Step.E)
        Key.F -> EditorShortcut.InsertStep(Step.F)
        Key.G -> EditorShortcut.InsertStep(Step.G)
        Key.R, Key.Zero -> EditorShortcut.InsertRest
        Key.One -> EditorShortcut.SelectDuration(Durations.WHOLE)
        Key.Two -> EditorShortcut.SelectDuration(Durations.HALF)
        Key.Three -> EditorShortcut.SelectDuration(Durations.QUARTER)
        Key.Four -> EditorShortcut.SelectDuration(Durations.EIGHTH)
        Key.Five -> EditorShortcut.SelectDuration(Durations.SIXTEENTH)
        Key.Period -> EditorShortcut.ToggleDotted
        Key.T -> EditorShortcut.ToggleTuplet
        Key.V -> EditorShortcut.ToggleVoice
        Key.M -> EditorShortcut.AddMeasure
        Key.DirectionLeft -> EditorShortcut.CursorLeft
        Key.DirectionRight -> EditorShortcut.CursorRight
        Key.DirectionUp -> when {
            shift -> EditorShortcut.ShiftOctave(1)
            else -> EditorShortcut.ShiftSemitone(1)
        }
        Key.DirectionDown -> when {
            shift -> EditorShortcut.ShiftOctave(-1)
            else -> EditorShortcut.ShiftSemitone(-1)
        }
        Key.Equals -> EditorShortcut.ShiftStep(1)
        Key.Minus -> EditorShortcut.ShiftStep(-1)
        Key.Backspace, Key.Delete -> EditorShortcut.Delete
        else -> null
    }
}
