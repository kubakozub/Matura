import SwiftUI
import MaturaKit

/// Cala aplikacja to jeden ekran Compose Multiplatform (MaturaApp z kodu wspolnego).
/// Odpowiednik MainActivity na Androidzie.
@main
struct MaturaIOSApp: App {
    var body: some Scene {
        WindowGroup {
            ContentView()
        }
    }
}

struct ContentView: View {
    var body: some View {
        ComposeView()
            // Rysujemy od krawedzi do krawedzi — odstepy pod notch, pasek domowy i klawiature
            // liczy sam Compose (safeDrawingPadding), tak jak na Androidzie z enableEdgeToEdge.
            .ignoresSafeArea()
            .background(Color(red: Double(0x0D) / 255.0, green: Double(0x0F) / 255.0, blue: Double(0x1A) / 255.0))
    }
}

struct ComposeView: UIViewControllerRepresentable {
    func makeUIViewController(context: Context) -> UIViewController {
        MainViewControllerKt.MainViewController()
    }

    func updateUIViewController(_ uiViewController: UIViewController, context: Context) {}
}
