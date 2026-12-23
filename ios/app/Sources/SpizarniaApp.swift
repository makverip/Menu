import Shared
import SwiftUI

@main
struct SpizarniaApp: App {
  var body: some Scene {
    WindowGroup {
      ComposeRoot().ignoresSafeArea()
    }
  }
}

/// The whole interface is the Compose code shared with the Android app.
struct ComposeRoot: UIViewControllerRepresentable {
  func makeUIViewController(context: Context) -> UIViewController {
    MainViewControllerKt.MainViewController()
  }

  func updateUIViewController(_ controller: UIViewController, context: Context) {}
}
