import Shared
import SwiftUI

@main
struct SpizarniaApp: App {
  @UIApplicationDelegateAdaptor(AppDelegate.self) private var delegate

  var body: some Scene {
    WindowGroup {
      ComposeRoot().ignoresSafeArea()
    }
  }
}

/// Runs before the first screen: gives the Kotlin code what only Swift can reach.
final class AppDelegate: NSObject, UIApplicationDelegate {
  func application(
    _ application: UIApplication,
    didFinishLaunchingWithOptions launchOptions: [UIApplication.LaunchOptionsKey: Any]? = nil
  ) -> Bool {
    IosPlatform.shared.openModel = { bytes, threads in
      ProduceModel(bytes: bytes, threads: threads.int32Value)
    }
    MainViewControllerKt.startNotifications()
    return true
  }
}

/// The whole interface is the Compose code shared with the Android app.
struct ComposeRoot: UIViewControllerRepresentable {
  // Spelled out, because the Kotlin code has a `Context` of its own.
  typealias Place = UIViewControllerRepresentableContext<ComposeRoot>

  func makeUIViewController(context: Place) -> UIViewController {
    MainViewControllerKt.MainViewController()
  }

  func updateUIViewController(_ controller: UIViewController, context: Place) {}
}
