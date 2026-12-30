package fr.fredonne.core.music

/** Événement MIDI temps réel décodé depuis un contrôleur USB ou Bluetooth. */
sealed interface MidiInputEvent {
    val channel: Int

    data class NoteOn(override val channel: Int, val midiNote: Int, val velocity: Int) : MidiInputEvent
    data class NoteOff(override val channel: Int, val midiNote: Int) : MidiInputEvent
    data class ControlChange(override val channel: Int, val controller: Int, val value: Int) : MidiInputEvent
}

/**
 * Parseur de flux MIDI 1.0 pur Kotlin multiplateforme (zéro API JVM).
 * Gère le running status, les paquets multi-messages, NoteOn vélocité 0 -> NoteOff,
 * les octets System Realtime (`0xF8..0xFF`) intercalés et les blocs SysEx (`0xF0..0xF7`).
 */
class MidiInputParser {
    private var runningStatus: Int = 0
    private var inSysEx: Boolean = false
    private val dataBytes = IntArray(2)
    private var dataCount: Int = 0
    private var expectedDataBytes: Int = 0

    fun reset() {
        runningStatus = 0
        inSysEx = false
        dataCount = 0
        expectedDataBytes = 0
    }

    fun parse(packet: ByteArray, offset: Int = 0, count: Int = packet.size - offset): List<MidiInputEvent> {
        if (count <= 0) return emptyList()
        val end = (offset + count).coerceAtMost(packet.size)
        val events = mutableListOf<MidiInputEvent>()

        for (i in offset.coerceAtLeast(0) until end) {
            val b = packet[i].toInt() and 0xFF
            // Messages System Realtime : peuvent apparaître n'importe où sans casser le running status.
            if (b >= 0xF8) continue

            if (inSysEx) {
                if (b == 0xF7) {
                    inSysEx = false
                } else if (b >= 0x80) {
                    inSysEx = false
                    handleStatusByte(b)
                }
                continue
            }

            if (b >= 0x80) {
                handleStatusByte(b)
                continue
            }

            if (expectedDataBytes <= 0 || runningStatus == 0) continue
            dataBytes[dataCount++] = b
            if (dataCount >= expectedDataBytes) {
                emitChannelMessage(events)
                dataCount = 0
            }
        }

        return events
    }

    private fun handleStatusByte(status: Int) {
        dataCount = 0
        when {
            status == 0xF0 -> {
                inSysEx = true
                runningStatus = 0
                expectedDataBytes = 0
            }
            status >= 0xF1 -> {
                runningStatus = 0
                expectedDataBytes = when (status) {
                    0xF1, 0xF3 -> 1
                    0xF2 -> 2
                    else -> 0
                }
            }
            else -> {
                runningStatus = status
                expectedDataBytes = when (status and 0xF0) {
                    0xC0, 0xD0 -> 1
                    0x80, 0x90, 0xA0, 0xB0, 0xE0 -> 2
                    else -> 0
                }
            }
        }
    }

    private fun emitChannelMessage(events: MutableList<MidiInputEvent>) {
        val kind = runningStatus and 0xF0
        val channel = runningStatus and 0x0F
        when (kind) {
            0x90 -> {
                val note = dataBytes[0].coerceIn(0, 127)
                val velocity = dataBytes[1].coerceIn(0, 127)
                events += if (velocity > 0) {
                    MidiInputEvent.NoteOn(channel, note, velocity)
                } else {
                    MidiInputEvent.NoteOff(channel, note)
                }
            }
            0x80 -> {
                val note = dataBytes[0].coerceIn(0, 127)
                events += MidiInputEvent.NoteOff(channel, note)
            }
            0xB0 -> {
                events += MidiInputEvent.ControlChange(channel, dataBytes[0], dataBytes[1])
            }
        }
    }
}
