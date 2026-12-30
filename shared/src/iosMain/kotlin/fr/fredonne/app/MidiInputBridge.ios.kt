package fr.fredonne.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import fr.fredonne.core.music.MidiInputEvent
import fr.fredonne.core.music.MidiInputParser

/** Contrat Swift (`CoreMidiDriver.swift`) pour recevoir les flux CoreMIDI USB et Bluetooth. */
interface IosMidiInputDriver {
    fun start(
        onPacket: (ByteArray) -> Unit,
        onDevicesChanged: (List<String>) -> Unit,
    ): Boolean

    fun stop()
}

/** Registre global permettant à l'application Swift d'enregistrer le pilote CoreMIDI. */
object IosMidiInputRegistry {
    var driver: IosMidiInputDriver? = null
}

@Composable
actual fun rememberMidiInputBridge(
    enabled: Boolean,
    onEvent: (MidiInputEvent) -> Unit,
): MidiInputStatus {
    val driver = IosMidiInputRegistry.driver
    if (!enabled || driver == null) {
        return MidiInputStatus(supported = driver != null)
    }
    val currentOnEvent by rememberUpdatedState(onEvent)
    var connectedDevices by remember { mutableStateOf<List<String>>(emptyList()) }

    DisposableEffect(driver, enabled) {
        val parser = MidiInputParser()
        val started = driver.start(
            onPacket = { packet ->
                parser.parse(packet).forEach { currentOnEvent(it) }
            },
            onDevicesChanged = { names ->
                connectedDevices = names
            },
        )
        if (!started) connectedDevices = emptyList()
        onDispose {
            driver.stop()
        }
    }

    return MidiInputStatus(supported = true, connectedDevices = connectedDevices)
}
