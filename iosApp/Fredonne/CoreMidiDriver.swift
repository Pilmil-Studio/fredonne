import Foundation
import CoreMIDI
import Shared

/// Pilote CoreMIDI (USB et Bluetooth LE MIDI) connecté au contrat KMP `IosMidiInputDriver`.
final class CoreMidiDriver: NSObject, IosMidiInputDriver {
    private var client = MIDIClientRef()
    private var inputPort = MIDIPortRef()
    private var connectedSources = Set<MIDIEndpointRef>()
    private var onPacket: ((KotlinByteArray) -> Void)?
    private var onDevicesChanged: (([String]) -> Void)?
    private var active = false

    func start(
        onPacket: @escaping (KotlinByteArray) -> Void,
        onDevicesChanged: @escaping ([String]) -> Void
    ) -> Bool {
        stop()
        self.onPacket = onPacket
        self.onDevicesChanged = onDevicesChanged

        let clientStatus = MIDIClientCreateWithBlock("FredonneMIDI" as CFString, &client) { [weak self] _ in
            DispatchQueue.main.async {
                self?.refreshSources()
            }
        }
        guard clientStatus == noErr else { return false }

        let portStatus = MIDIInputPortCreateWithBlock(client, "FredonneInput" as CFString, &inputPort) { [weak self] packetList, _ in
            guard let self = self else { return }
            let chunks = Self.extractBytes(from: packetList)
            guard !chunks.isEmpty else { return }
            DispatchQueue.main.async {
                for bytes in chunks {
                    let kArray = KotlinByteArray(size: Int32(bytes.count))
                    for (index, byte) in bytes.enumerated() {
                        kArray.set(index: Int32(index), value: Int8(bitPattern: byte))
                    }
                    self.onPacket?(kArray)
                }
            }
        }
        guard portStatus == noErr else {
            MIDIClientDispose(client)
            client = 0
            return false
        }

        active = true
        refreshSources()
        return true
    }

    func stop() {
        guard active || inputPort != 0 || client != 0 else { return }
        for source in connectedSources {
            MIDIPortDisconnectSource(inputPort, source)
        }
        connectedSources.removeAll()
        if inputPort != 0 {
            MIDIPortDispose(inputPort)
            inputPort = 0
        }
        if client != 0 {
            MIDIClientDispose(client)
            client = 0
        }
        active = false
        onPacket = nil
        onDevicesChanged = nil
    }

    private func refreshSources() {
        guard active else { return }
        var liveSources = Set<MIDIEndpointRef>()
        var names: [String] = []
        let count = MIDIGetNumberOfSources()
        for i in 0..<count {
            let source = MIDIGetSource(i)
            guard source != 0 else { continue }
            liveSources.insert(source)
            if !connectedSources.contains(source) {
                MIDIPortConnectSource(inputPort, source, nil)
            }
            if let name = Self.endpointName(source) {
                names.append(name)
            }
        }
        for stale in connectedSources.subtracting(liveSources) {
            MIDIPortDisconnectSource(inputPort, stale)
        }
        connectedSources = liveSources
        onDevicesChanged?(names.sorted())
    }

    private static func endpointName(_ endpoint: MIDIEndpointRef) -> String? {
        var param: Unmanaged<CFString>?
        let status = MIDIObjectGetStringProperty(endpoint, kMIDIPropertyDisplayName, &param)
        if status == noErr, let cfStr = param?.takeRetainedValue() {
            return cfStr as String
        }
        let fallbackStatus = MIDIObjectGetStringProperty(endpoint, kMIDIPropertyName, &param)
        if fallbackStatus == noErr, let cfStr = param?.takeRetainedValue() {
            return cfStr as String
        }
        return nil
    }

    private static func extractBytes(from packetList: UnsafePointer<MIDIPacketList>) -> [[UInt8]] {
        var results: [[UInt8]] = []
        for packetPtr in packetList.unsafeSequence() {
            let length = Int(packetPtr.pointee.length)
            guard length > 0 else { continue }
            var data = packetPtr.pointee.data
            let bytes = withUnsafeBytes(of: &data) { raw -> [UInt8] in
                Array(raw.prefix(min(length, raw.count)))
            }
            if !bytes.isEmpty {
                results.append(bytes)
            }
        }
        return results
    }
}
