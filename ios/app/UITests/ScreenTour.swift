import XCTest

/// Walks through the app as a cook would, on a fresh install, and saves a picture of every screen.
/// A step that cannot be done is written down in tour.log and the walk goes on; the test fails at the end.
final class ScreenTour: XCTestCase {
  private let app = XCUIApplication()
  private let folder = URL(fileURLWithPath: ProcessInfo.processInfo.environment["SHOTS_DIR"] ?? NSTemporaryDirectory())
  private var number = 0
  private var log: [String] = []
  private var missing: [String] = []

  func testAllScreens() throws {
    continueAfterFailure = true
    addUIInterruptionMonitor(withDescription: "permission") { alert in
      self.note("asked: \(alert.label)")
      for name in ["Pozwól", "OK", "Allow", "Allow While Using App"] where alert.buttons[name].exists {
        alert.buttons[name].tap()
        return true
      }
      return false
    }

    let start = Date()
    app.launchArguments = ["-AppleLanguages", "(pl)", "-AppleLocale", "pl_PL"]
    app.launch()
    _ = find("Zaczynamy").waitForExistence(timeout: 60)
    note(String(format: "first screen after %.1f s", Date().timeIntervalSince(start)))
    shot("start")
    tap("Polski")
    shot("start-polski")
    tap("Zaczynamy")

    // Cook
    _ = find("Co dziś gotujemy?").waitForExistence(timeout: 30)
    sleep(4)
    shot("gotuj")
    app.swipeUp()
    sleep(2)
    shot("gotuj-nizej")
    app.swipeDown()
    tap("Filtry")
    shot("filtry")
    back()

    // Pantry and the catalogue
    tap("Spiżarnia")
    shot("spizarnia-pusta")
    tap("Dodaj produkty")
    sleep(2)
    shot("katalog")
    type("mleko", into: "Czego szukasz?")
    sleep(3)
    shot("katalog-szukanie")
    tapFirst(startingWith: "Mleko")
    shot("katalog-wybrane")
    back()
    back()
    tap("Spiżarnia")
    shot("spizarnia")

    // Shopping list
    tap("Lista")
    shot("lista")
    tap("Dodaj produkty")
    sleep(2)
    shot("lista-katalog")
    back()

    // Promotions come from the network
    tap("Promocje")
    sleep(12)
    shot("promocje")
    app.swipeUp()
    shot("promocje-nizej")

    // A recipe and cooking it
    tap("Gotuj")
    sleep(1)
    app.coordinate(withNormalizedOffset: CGVector(dx: 0.3, dy: 0.55)).tap()
    sleep(3)
    shot("przepis")
    app.swipeUp()
    shot("przepis-nizej")
    tap("Zacznij gotować")
    sleep(2)
    shot("gotowanie-przygotuj")
    tap("Zaczynamy")
    sleep(2)
    app.tap()
    shot("gotowanie-krok")
    tap("Dalej")
    shot("gotowanie-krok-2")
    back()
    tapIfThere("Zakończ")
    back()

    app.terminate()
    app.launch()
    sleep(6)
    shot("po-ponownym-uruchomieniu")

    try log.joined(separator: "\n").write(to: folder.appendingPathComponent("tour.log"), atomically: true, encoding: .utf8)
    XCTAssert(missing.isEmpty, "Not found: \(missing)")
  }

  private func find(_ label: String) -> XCUIElement {
    app.descendants(matching: .any).matching(NSPredicate(format: "label == %@", label)).firstMatch
  }

  private func tap(_ label: String) { press(find(label), label) }

  private func tapFirst(startingWith label: String) {
    press(app.descendants(matching: .any).matching(NSPredicate(format: "label BEGINSWITH %@", label)).firstMatch, label + "…")
  }

  private func tapIfThere(_ label: String) {
    let element = find(label)
    if element.waitForExistence(timeout: 2) { element.tap() }
  }

  private func press(_ element: XCUIElement, _ label: String) {
    guard element.waitForExistence(timeout: 8) else {
      missing.append(label)
      note("MISSING \(label)")
      shot("brak")
      return
    }
    let start = Date()
    element.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.5)).tap()
    note(String(format: "tap %@: %.2f s", label, Date().timeIntervalSince(start)))
    usleep(700_000)
  }

  private func type(_ text: String, into label: String) {
    tapFirst(startingWith: label)
    app.typeText(text)
  }

  /// The iPhone's way back: a swipe from the left edge.
  private func back() {
    let edge = app.coordinate(withNormalizedOffset: CGVector(dx: 0.0, dy: 0.5))
    edge.press(forDuration: 0.05, thenDragTo: app.coordinate(withNormalizedOffset: CGVector(dx: 0.8, dy: 0.5)))
    usleep(900_000)
  }

  private func shot(_ name: String) {
    number += 1
    let file = String(format: "%02d-%@", number, name)
    try? XCUIScreen.main.screenshot().pngRepresentation.write(to: folder.appendingPathComponent(file + ".png"))
    try? app.debugDescription.write(to: folder.appendingPathComponent(file + ".txt"), atomically: true, encoding: .utf8)
    note("picture \(file)")
  }

  private func note(_ line: String) {
    log.append(line)
    print("TOUR \(line)")
  }
}
