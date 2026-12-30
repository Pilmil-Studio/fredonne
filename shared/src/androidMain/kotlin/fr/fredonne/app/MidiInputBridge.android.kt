package fr.fredonne.app

import android.content.Context
import android.media.midi.MidiDevice
import android.media.midi.MidiDeviceInfo
import android.media.midi.MidiManager
import android.media.midi.MidiOutputPort
import android.media.midi.MidiReceiver
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import fr.fredonne.core.music.MidiInputEvent
import fr.fredonne.core.music.MidiInputParser

@Composable
actual fun rememberMidiInputBridge(
    enabled: Boolean,
    onEvent: (MidiInputEvent) -> Unit,
): MidiInputStatus {
    if (LocalInspectionMode.current || !enabled) {
        return MidiInputStatus(supported = !LocalInspectionMode.current)
    }
    val context = LocalContext.current
    val currentOnEvent by rememberUpdatedState(onEvent)
    var supported by remember { mutableStateOf(true) }
    var connectedDevices by remember { mutableStateOf<List<String>>(emptyList()) }

    DisposableEffect(context, enabled) {
        val midiManager = runCatching {
            context.getSystemService(Context.MIDI_SERVICE) as? MidiManager
        }.getOrNull()
        if (midiManager == null) {
            supported = false
            return@DisposableEffect onDispose {}
        }
        supported = true
        val mainHandler = Handler(Looper.getMainLooper())
        val parser = MidiInputParser()
        val openDevices = mutableMapOf<Int, Pair<MidiDevice, List<MidiOutputPort>>>()
        val deviceNames = mutableMapOf<Int, String>()

        fun publishDevices() {
            connectedDevices = deviceNames.values.sorted()
        }

        val receiver = object : MidiReceiver() {
            override fun onSend(msg: ByteArray, offset: Int, count: Int, timestamp: Long) {
                val parsed = parser.parse(msg, offset, count)
                if (parsed.isNotEmpty()) {
                    mainHandler.post {
                        parsed.forEach { currentOnEvent(it) }
                    }
                }
            }
        }

        fun openDevice(info: MidiDeviceInfo) {
            if (info.outputPortCount <= 0 || openDevices.containsKey(info.id)) return
            val label = info.properties?.getString(MidiDeviceInfo.PROPERTY_NAME)
                ?.takeIf { it.isNotBlank() }
                ?: info.properties?.getString(MidiDeviceInfo.PROPERTY_PRODUCT)
                ?.takeIf { it.isNotBlank() }
                ?: "MIDI #${info.id}"
            midiManager.openDevice(info, { device ->
                if (device == null) return@openDevice
                val ports = mutableListOf<MidiOutputPort>()
                for (p in 0 until info.outputPortCount) {
                    val port = device.openOutputPort(p) ?: continue
                    port.connect(receiver)
                    ports += port
                }
                if (ports.isNotEmpty()) {
                    openDevices[info.id] = device to ports
                    deviceNames[info.id] = label
                    publishDevices()
                } else {
                    runCatching { device.close() }
                }
            }, mainHandler)
        }

        fun closeDevice(id: Int) {
            val pair = openDevices.remove(id)
            deviceNames.remove(id)
            if (pair != null) {
                pair.second.forEach { port ->
                    runCatching { port.disconnect(receiver) }
                    runCatching { port.close() }
                }
                runCatching { pair.first.close() }
            }
            publishDevices()
        }

        val callback = object : MidiManager.DeviceCallback() {
            override fun onDeviceAdded(device: MidiDeviceInfo) {
                openDevice(device)
            }

            override fun onDeviceRemoved(device: MidiDeviceInfo) {
                closeDevice(device.id)
            }
        }

        @Suppress("DEPRECATION")
        midiManager.devices.forEach(::openDevice)
        midiManager.registerDeviceCallback(callback, mainHandler)

        onDispose {
            runCatching { midiManager.unregisterDeviceCallback(callback) }
            openDevices.keys.toList().forEach(::closeDevice)
        }
    }

    return MidiInputStatus(supported = supported, connectedDevices = connectedDevices)
}
