package fr.fredonne.app

import androidx.compose.runtime.Composable
import fr.fredonne.core.music.MidiInputEvent

/** État observable de la connexion MIDI USB / Bluetooth. */
data class MidiInputStatus(
    val supported: Boolean,
    val connectedDevices: List<String> = emptyList(),
)

/** Pont multiplateforme de réception MIDI matériel (Android `MidiManager`, iOS `CoreMIDI`). */
@Composable
expect fun rememberMidiInputBridge(
    enabled: Boolean,
    onEvent: (MidiInputEvent) -> Unit,
): MidiInputStatus
