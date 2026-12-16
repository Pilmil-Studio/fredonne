import Foundation
import Shared
#if canImport(OnnxRuntimeBindings)
import OnnxRuntimeBindings

/// Pont ONNX Runtime pour l'OMR page entière, branché sur `IosOmrOnnxRegistry` (module Shared).
/// Les modèles sont cherchés dans le bundle (dossier `omr/` ou racine) ; absents, `isAvailable()` vaut false.
final class OnnxOmrEngine: NSObject, IosOmrOnnxEngine {
    private static let detectorName = "fredonne_staff_detector.int8"
    private static let crnnName = "fredonne_omr_crnn.int8"
    private static let pageSize = 640

    private var env: ORTEnv?
    private var detector: ORTSession?
    private var crnn: ORTSession?
    private var failure: String?
    private let lock = NSLock()

    private static func modelPath(_ name: String) -> String? {
        Bundle.main.path(forResource: name, ofType: "onnx", inDirectory: "omr")
            ?? Bundle.main.path(forResource: name, ofType: "onnx")
    }

    private func loadSessions() {
        lock.lock()
        defer { lock.unlock() }
        if detector != nil && crnn != nil { return }
        guard let detPath = Self.modelPath(Self.detectorName),
              let crnnPath = Self.modelPath(Self.crnnName) else {
            failure = "Modèles OMR introuvables dans le bundle (omr/\(Self.detectorName).onnx, omr/\(Self.crnnName).onnx)."
            return
        }
        do {
            let environment = try ORTEnv(loggingLevel: .warning)
            env = environment
            detector = try ORTSession(env: environment, modelPath: detPath, sessionOptions: nil)
            crnn = try ORTSession(env: environment, modelPath: crnnPath, sessionOptions: nil)
            failure = nil
        } catch {
            failure = "ONNX Runtime : \(error.localizedDescription)"
        }
    }

    func isAvailable() -> Bool {
        loadSessions()
        return detector != nil && crnn != nil
    }

    func runDetector(tensor: Data) -> Data? {
        let side = NSNumber(value: Self.pageSize)
        return run(detector, input: "page_image", tensor: tensor, shape: [1, 1, side, side])
    }

    func runCrnn(tensor: Data, height: Int32, width: Int32) -> Data? {
        run(crnn, input: "staff_image", tensor: tensor, shape: [1, 1, NSNumber(value: height), NSNumber(value: width)])
    }

    func lastError() -> String? {
        failure
    }

    private func run(_ session: ORTSession?, input: String, tensor: Data, shape: [NSNumber]) -> Data? {
        guard let session = session else { return nil }
        do {
            let value = try ORTValue(tensorData: NSMutableData(data: tensor), elementType: .float, shape: shape)
            guard let outputName = try session.outputNames().first else { return nil }
            let outputs = try session.run(withInputs: [input: value], outputNames: [outputName], runOptions: nil)
            guard let out = outputs[outputName] else { return nil }
            return try out.tensorData() as Data
        } catch {
            failure = "ONNX Runtime : \(error.localizedDescription)"
            return nil
        }
    }
}
#else
final class OnnxOmrEngine: NSObject, IosOmrOnnxEngine {
    func isAvailable() -> Bool { false }
    func runDetector(tensor: Data) -> Data? { nil }
    func runCrnn(tensor: Data, height: Int32, width: Int32) -> Data? { nil }
    func lastError() -> String? {
        "ONNX Runtime iOS non lié dans ce build (ajouter onnxruntime.xcframework dans iosApp)."
    }
}
#endif
