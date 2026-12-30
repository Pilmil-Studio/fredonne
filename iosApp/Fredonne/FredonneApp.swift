import SwiftUI
import UIKit
import Shared

@main
struct FredonneApp: App {
    init() {
        IosOmrOnnxRegistry.shared.engine = OnnxOmrEngine()
        IosMidiInputRegistry.shared.driver = CoreMidiDriver()
    }

    var body: some Scene {
        WindowGroup {
            ContentView()
                .ignoresSafeArea()
                .onOpenURL { url in
                    _ = IosIncomingImportBridge.shared.handleOpenUrl(url: url)
                }
        }
    }
}

struct ContentView: UIViewControllerRepresentable {
    func makeUIViewController(context: Context) -> UIViewController {
        MainViewControllerKt.MainViewController()
    }

    func updateUIViewController(_ uiViewController: UIViewController, context: Context) {}
}
