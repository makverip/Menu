import XCTest

/// Walks through the app as a cook would, on a fresh install, and saves a picture of every screen.
/// A step that cannot be done is written down in tour.log and the walk goes on; the test fails at the end.
final class ScreenTour: XCTestCase {
  private let app = XCUIApplication()
  private let system = XCUIApplication(bundleIdentifier: "com.apple.springboard")
  private let folder = URL(fileURLWithPath: ProcessInfo.processInfo.environment["SHOTS_DIR"] ?? NSTemporaryDirectory())
  private var number = 0
  private var log: [String] = []
  private var missing: [String] = []

  func testAllScreens() {
    continueAfterFailure = true
    app.launchArguments = ["-AppleLanguages", "(pl)", "-AppleLocale", "pl_PL"]

    // First start: Ukrainian, as on Android.
    app.launch()
    let launched = Date()
    waitFor("Почати", 90)
    note(String(format: "first screen %.1f s after the launch", Date().timeIntervalSince(launched)))
    shot("start")
    tap("Polski")
    shot("start-polski")
    tap("Zaczynamy")
    waitFor("Co dziś gotujemy?", 60)
    waitForPrefix("Wszystkie · 6", 90)
    note(String(format: "all recipes are listed %.1f s after the launch", Date().timeIntervalSince(launched)))

    shot("gotuj")
    app.swipeUp()
    shot("gotuj-nizej")
    app.swipeDown()
    tap("Filtry")
    shot("filtry")
    back()

    // Pantry and the catalogue
    tapTab("Spiżarnia")
    shot("spizarnia-pusta")
    tap("Dodaj do spiżarni")
    waitFor("Czego szukasz?", 10)
    shot("katalog")
    type("mleko", into: "Czego szukasz?")
    sleep(3)
    shot("katalog-szukanie")
    tapPlus()
    shot("katalog-wybrane")
    closeKeyboard()
    shot("katalog-bez-klawiatury")
    tapButton("Gotowe")
    waitFor("Szukaj w spiżarni…", 5)
    shot("spizarnia")

    // The scanner (the simulator has no camera)
    restart()
    tapTab("Spiżarnia")
    tap("Paragon")
    allowSystem()
    sleep(1)
    shot("skaner-paragon")
    tapIfThere("Owoce i warzywa")
    shot("skaner-warzywa")
    tapIfThere("Kod kreskowy")
    shot("skaner-kod")
    type("5900512300108", into: "Lub wpisz kod")
    tapIfThere("Szukaj")
    sleep(6)
    shot("skaner-kod-wynik")
    tapLastField()
    shot("skaner-ilosc-klawiatura")
    tapButton("Dodaj do spiżarni")
    sleep(1)
    shot("skaner-dodane")

    // Shopping list
    restart()
    tapTab("Lista")
    shot("lista-pusta")
    tapButton("Dodaj produkty")
    waitFor("Czego szukasz?", 10)
    shot("lista-katalog")
    type("chleb", into: "Czego szukasz?")
    sleep(3)
    tapPlus()
    shot("lista-wybrane")
    closeKeyboard()
    tapButton("Gotowe")
    waitFor("W 1 sklepie", 5)
    shot("lista")
    tapButton("Jestem w sklepie")
    sleep(1)
    shot("w-sklepie")
    back()
    shot("lista-po-sklepie")

    // Promotions come from the network
    tapTab("Promocje")
    sleep(8)
    shot("promocje")
    app.swipeUp()
    shot("promocje-nizej")

    // Profile
    restart()
    tap("Profil")
    shot("profil")
    app.swipeUp()
    shot("profil-nizej")
    tapIfThere("Historia gotowania")
    shot("historia")
    back()
    shot("profil-po-powrocie")
    app.swipeDown()
    tapButton("Mam kod — dołącz")
    tapLastField()
    shot("kod-rodziny-klawiatura")
    tapButton("Anuluj")
    app.swipeUp()
    tapButton("Dodaj własny przepis")
    sleep(1)
    shot("wlasny-przepis")
    tapField(0)
    shot("wlasny-przepis-klawiatura")
    tapField(1)
    shot("wlasny-przepis-liczby")

    // A dish whose second step has a timer of one minute
    restart()
    type("klasyczne", into: "Danie lub produkt")
    sleep(3)
    shot("szukanie-dania")
    closeKeyboard()
    shot("szukanie-dania-bez-klawiatury")
    tapFirst(startingWith: "Domowe naleśniki klasyczne")
    sleep(2)
    shot("przepis")
    app.swipeUp()
    shot("przepis-nizej")
    tap("Zacznij gotować")
    sleep(1)
    shot("gotowanie-przygotuj")
    tap("Zaczynamy")
    sleep(1)
    shot("gotowanie-krok-1")
    tap("Dalej")
    sleep(1)
    shot("gotowanie-krok-2")
    tapFirst(startingWith: "Start ")
    var started = Date()
    sleep(1)
    shot("pytanie-o-powiadomienia")
    tapIfThere("Zezwól")
    allowSystem()
    shot("minutnik")

    // The timer must ring with the app in the background, and "Stop" on the notification must end it.
    XCUIDevice.shared.press(.home)
    if let ring = waitForRing(since: started) {
      shot("powiadomienie", of: system)
      ring.press(forDuration: 1.5)
      sleep(1)
      shot("powiadomienie-przyciski", of: system)
      let stop = system.buttons["Stop"].firstMatch
      if stop.waitForExistence(timeout: 3) {
        stop.tap()
        if ringing().waitForExistence(timeout: 40) { miss("silence after Stop on the notification") }
      } else {
        miss("Stop on the notification")
      }
    }
    app.activate()
    sleep(2)
    shot("po-stop")

    // The second time the notification is tapped: the app opens on the ringing timer.
    tapIfThere("Stop")
    tapFirst(startingWith: "Start ")
    started = Date()
    sleep(1)
    XCUIDevice.shared.press(.home)
    if let ring = waitForRing(since: started) {
      ring.tap()
      waitFor("Czas minął!", 10)
      shot("po-dotknieciu-powiadomienia")
    }
    app.activate()
    tapButton("Stop")
    tapButton("Zakończ")
    sleep(1)
    shot("koniec-gotowania")
    tapButton("Gotowe")
    sleep(2)
    shot("po-gotowaniu")

    restart()
    tapTab("Lista")
    shot("lista-po-ponownym-uruchomieniu")
    tapTab("Gotuj")
    tap("Profil")
    app.swipeUp()
    tapIfThere("Historia gotowania")
    waitForPrefix("Domowe naleśniki klasyczne", 5)
    shot("historia-po-gotowaniu")

    XCTAssert(missing.isEmpty, "Not found: \(missing)")
  }

  private func restart() {
    app.terminate()
    app.launch()
    let start = Date()
    waitFor("Co dziś gotujemy?", 60)
    note(String(format: "restarted in %.1f s", Date().timeIntervalSince(start)))
  }

  private func any(_ format: String, _ label: String) -> XCUIElement {
    app.descendants(matching: .any).matching(NSPredicate(format: "label \(format) %@", label)).firstMatch
  }

  /// The notification of the one-minute timer, on screen now.
  private func ringing() -> XCUIElement {
    system.descendants(matching: .any)
      .matching(NSPredicate(format: "label CONTAINS[c] %@ OR label CONTAINS[c] %@", "Czas minął", "Jedna strona")).firstMatch
  }

  private func waitForRing(since start: Date) -> XCUIElement? {
    let ring = ringing()
    if ring.waitForExistence(timeout: 75) {
      note(String(format: "the timer rang %.0f s after its start: %@", Date().timeIntervalSince(start), ring.label))
      return ring
    }
    miss("notification of the timer")
    // Perhaps it is only in the Notification Centre.
    system.coordinate(withNormalizedOffset: CGVector(dx: 0.2, dy: 0.0))
      .press(forDuration: 0.1, thenDragTo: system.coordinate(withNormalizedOffset: CGVector(dx: 0.2, dy: 0.8)))
    sleep(2)
    shot("centrum-powiadomien", of: system)
    XCUIDevice.shared.press(.home)
    return nil
  }

  private func waitFor(_ label: String, _ seconds: TimeInterval) {
    if !any("==", label).waitForExistence(timeout: seconds) { miss(label) }
  }

  private func waitForPrefix(_ label: String, _ seconds: TimeInterval) {
    if !any("BEGINSWITH", label).waitForExistence(timeout: seconds) { miss(label + "…") }
  }

  private func tap(_ label: String) { press(any("==", label), label) }

  /// Where a text beside it begins with the same words.
  private func tapButton(_ label: String) {
    press(app.buttons.matching(NSPredicate(format: "label == %@", label)).firstMatch, "button \(label)")
  }

  private func tapField(_ index: Int) {
    press(app.textViews.element(boundBy: index), "field \(index)")
    if !app.keyboards.firstMatch.waitForExistence(timeout: 5) { miss("keyboard for field \(index)") }
    sleep(1)
  }

  /// The "+" of the first product found. The card, a button too, carries the names of all that is in it.
  private func tapPlus() {
    let plus = app.buttons.matching(NSPredicate(format: "label BEGINSWITH %@ OR label BEGINSWITH %@", "Dodaj", "Zwiększ ilość"))
    let found = plus.allElementsBoundByIndex.first { $0.frame.width < 60 && $0.frame.minY > 250 }
    guard let found else {
      miss("plus of a product")
      return shot("brak")
    }
    press(found, found.label)
  }

  /// Scrolls the list a little, which must close the keyboard.
  private func closeKeyboard() {
    app.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.5))
      .press(forDuration: 0.05, thenDragTo: app.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.35)))
    sleep(1)
    if app.keyboards.firstMatch.exists { miss("scrolling closes the keyboard") }
  }

  private func tapLastField() { tapField(max(app.textViews.count - 1, 0)) }

  /// A tab's icon and its text both carry its name.
  private func tapTab(_ label: String) {
    // "Lista, Lista", or "Lista, 4, Lista" with a number on it.
    press(app.buttons.matching(NSPredicate(format: "label BEGINSWITH %@ AND label ENDSWITH %@", label + ", ", ", " + label)).firstMatch, "tab \(label)")
  }

  private func tapFirst(startingWith label: String, orAny other: String? = nil) {
    let element = any("BEGINSWITH", label)
    if let other, !element.waitForExistence(timeout: 3) {
      press(any("BEGINSWITH", other), other + "…")
    } else {
      press(element, label + "…")
    }
  }

  private func tapIfThere(_ label: String) {
    let element = any("==", label)
    if element.waitForExistence(timeout: 2) { press(element, label) } else { note("not there: \(label)") }
  }

  private func press(_ element: XCUIElement, _ label: String) {
    guard element.waitForExistence(timeout: 10) else {
      miss(label)
      shot("brak")
      return
    }
    if !element.isHittable { note("covered: \(label)") }
    let start = Date()
    element.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.5)).tap()
    note(String(format: "tap %@: %.1f s", label, Date().timeIntervalSince(start)))
    usleep(700_000)
  }

  private func type(_ text: String, into label: String) {
    tapFirst(startingWith: label)
    if app.keyboards.firstMatch.waitForExistence(timeout: 5) {
      shot("klawiatura")
      app.typeText(text)
    } else {
      miss("keyboard for \(label)")
    }
  }

  /// Says yes to a question of iOS itself (camera, notifications).
  private func allowSystem() {
    let alert = system.alerts.firstMatch
    guard alert.waitForExistence(timeout: 5) else { return note("iOS asked nothing") }
    note("iOS asks: \(alert.label)")
    shot("pytanie-ios")
    for name in ["Pozwól", "Pozwalaj", "OK", "Allow"] where alert.buttons[name].exists {
      alert.buttons[name].tap()
      sleep(1)
      return
    }
    note("buttons: \(alert.buttons.allElementsBoundByIndex.map(\.label))")
    alert.buttons.element(boundBy: alert.buttons.count - 1).tap()
    sleep(1)
  }

  /// The iPhone's way back: a swipe from the left edge.
  private func back() {
    let edge = app.coordinate(withNormalizedOffset: CGVector(dx: 0.0, dy: 0.5))
    edge.press(forDuration: 0.05, thenDragTo: app.coordinate(withNormalizedOffset: CGVector(dx: 0.8, dy: 0.5)))
    usleep(900_000)
  }

  private func shot(_ name: String, of place: XCUIApplication? = nil) {
    number += 1
    let file = String(format: "%02d-%@", number, name)
    try? XCUIScreen.main.screenshot().pngRepresentation.write(to: folder.appendingPathComponent(file + ".png"))
    try? (place ?? app).debugDescription.write(to: folder.appendingPathComponent(file + ".txt"), atomically: true, encoding: .utf8)
    note("picture \(file)")
  }

  private func miss(_ label: String) {
    missing.append(label)
    note("MISSING \(label)")
  }

  private func note(_ line: String) {
    log.append(line)
    print("TOUR \(line)")
    try? log.joined(separator: "\n").write(to: folder.appendingPathComponent("tour.log"), atomically: true, encoding: .utf8)
  }
}
