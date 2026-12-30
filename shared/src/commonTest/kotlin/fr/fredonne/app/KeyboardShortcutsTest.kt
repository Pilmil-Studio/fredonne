package fr.fredonne.app

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import fr.fredonne.core.music.Durations
import fr.fredonne.core.music.Step
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class KeyboardShortcutsTest {

    @Test
    fun `raccourcis de saisie musicale et navigation`() {
        fun keyDown(
            key: Key,
            ctrl: Boolean = false,
            shift: Boolean = false,
            alt: Boolean = false,
            meta: Boolean = false,
        ) = editorShortcutForKey(key, KeyEventType.KeyDown, ctrl, shift, alt, meta)

        assertEquals(EditorShortcut.InsertStep(Step.C), keyDown(Key.C))
        assertEquals(EditorShortcut.InsertStep(Step.G), keyDown(Key.G))
        assertEquals(EditorShortcut.InsertRest, keyDown(Key.R))
        assertEquals(EditorShortcut.SelectDuration(Durations.WHOLE), keyDown(Key.One))
        assertEquals(EditorShortcut.SelectDuration(Durations.EIGHTH), keyDown(Key.Four))
        assertEquals(EditorShortcut.ToggleDotted, keyDown(Key.Period))
        assertEquals(EditorShortcut.ToggleTuplet, keyDown(Key.T))
        assertEquals(EditorShortcut.ToggleVoice, keyDown(Key.V))
        assertEquals(EditorShortcut.AddMeasure, keyDown(Key.M))
        assertEquals(EditorShortcut.TogglePlayPause, keyDown(Key.Spacebar))
        assertNull(keyDown(Key.DirectionUp))
        assertNull(keyDown(Key.DirectionDown))
        assertNull(keyDown(Key.DirectionLeft))
        assertNull(keyDown(Key.DirectionRight))
        assertEquals(EditorShortcut.ShiftSemitone(1), keyDown(Key.DirectionUp, alt = true))
        assertEquals(EditorShortcut.ShiftSemitone(-1), keyDown(Key.DirectionDown, alt = true))
        assertEquals(EditorShortcut.ShiftOctave(-1), keyDown(Key.DirectionDown, shift = true))
        assertEquals(EditorShortcut.CursorLeft, keyDown(Key.DirectionLeft, shift = true))
        assertEquals(EditorShortcut.CursorRight, keyDown(Key.DirectionRight, shift = true))
        assertEquals(EditorShortcut.Undo, keyDown(Key.Z, ctrl = true))
        assertEquals(EditorShortcut.Redo, keyDown(Key.Z, ctrl = true, shift = true))
        assertEquals(EditorShortcut.CopyMeasures, keyDown(Key.C, meta = true))
        assertEquals(EditorShortcut.PasteMeasures, keyDown(Key.V, ctrl = true))
        assertEquals(EditorShortcut.OpenExport, keyDown(Key.E, ctrl = true))
        assertNull(editorShortcutForKey(Key.C, KeyEventType.KeyUp))
        assertNull(keyDown(Key.C, alt = true))
    }

    @Test
    fun `la pedale bluetooth reste prioritaire dans l editeur et en mode pupitre`() {
        val defaultPedal = PedalConfig(mode = PedalActionMode.PAGE_TURN, swapDirection = false)
        val swappedPedal = PedalConfig(mode = PedalActionMode.PAGE_TURN, swapDirection = true)
        val playNextPedal = PedalConfig(mode = PedalActionMode.PLAY_PAUSE_AND_NEXT)

        assertEquals(
            KeyResolution.Pedal(PedalAction.PreviousPage),
            resolveEditorOrPedalKey(Key.DirectionUp, allowArrows = true, allowEditorShortcuts = true, pedalConfig = defaultPedal),
        )
        assertEquals(
            KeyResolution.Pedal(PedalAction.NextPage),
            resolveEditorOrPedalKey(Key.DirectionDown, allowArrows = true, allowEditorShortcuts = true, pedalConfig = defaultPedal),
        )
        assertEquals(
            KeyResolution.Pedal(PedalAction.PreviousPage),
            resolveEditorOrPedalKey(Key.DirectionDown, allowArrows = true, allowEditorShortcuts = true, pedalConfig = swappedPedal),
        )
        assertEquals(
            KeyResolution.Pedal(PedalAction.TogglePlayPause),
            resolveEditorOrPedalKey(Key.Spacebar, allowArrows = true, allowEditorShortcuts = true, pedalConfig = playNextPedal),
        )
        assertEquals(
            KeyResolution.Shortcut(EditorShortcut.TogglePlayPause),
            resolveEditorOrPedalKey(Key.Spacebar, allowArrows = true, allowEditorShortcuts = true, pedalConfig = defaultPedal),
        )
        // Mode Pupitre : aucun raccourci d'édition ne doit muter la partition.
        assertNull(
            resolveEditorOrPedalKey(Key.C, allowArrows = true, allowEditorShortcuts = false, pedalConfig = defaultPedal),
        )
        assertEquals(
            KeyResolution.Pedal(PedalAction.NextPage),
            resolveEditorOrPedalKey(Key.DirectionDown, allowArrows = true, allowEditorShortcuts = false, pedalConfig = defaultPedal),
        )
    }
}
