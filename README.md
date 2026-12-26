# 🍲 Spiżarnia — Co na obiad, Spiżarnia i Promocje

Rodzinny asystent kuchenny na rynek polski (**Android Native + Backend API**):
wpisz produkty, które masz w domu, od razu zobacz gotowe przepisy, automatycznie odejmuj zużyte składniki podczas gotowania i generuj listę zakupów opartą na aktualnych promocjach (**Biedronka, Lidl, Kaufland, Auchan, Dino, Netto**).

---

## 📱 Natywna aplikacja Android (`android/`)

Zbudowana w 100% natywnie (zero WebView / zero warstwy przeglądarkowej — płynne **60/120 FPS** i błyskawiczny start offline):

- **Stack:** Kotlin 2.3, Jetpack Compose (Material 3), natywna relacyjna baza **SQLite (WAL)**, `kotlinx.serialization`, Coroutines + `StateFlow`.
- **Pakiet (`applicationId`):** `pl.spizarnia.app` (`minSdk = 26`, `targetSdk = 36`).
- **Języki interfejsu:** 🇵🇱 **Polski** (domyślny) + 🇺🇦 **Ukraiński** (przełącznik 1 kliknięciem w nagłówku).
- **Kluczowe moduły MVP:**
  1. **🍳 Przepisy:** automatyczne sortowanie dań według zawartości Twojej spiżarni (`🟢 Gotowe teraz`, `🔥 Okazje w sklepie`, `🟡 Brakuje 1–2`), przeliczanie porcji, własne przepisy rodzinne oraz odliczanie zużytych składników ze spiżarni.
  2. **🧺 Spiżarnia:** szybkie dodawanie produktów z autouzupełnianiem, pakiety startowe 1 kliknięciem (*Podstawa w domu*, *Śniadania*, *Obiady*), konwersja jednostek (`g` ↔ `kg`, `ml` ↔ `l`).
  3. **🛒 Zakupy (Tryb sklepowy):** porównanie koszyka między sieciami (**Biedronka, Lidl, Kaufland, Auchan, Dino, Netto**), automatyczne podpinanie promocji i realnej wielkości opakowań (np. kostka masła `200 g`), grupowanie według alejek sklepowych, blokada wygaszania ekranu oraz przenoszenie kupionych produktów prosto do spiżarni.
  4. **🏷️ Promocje:** aktualne oferty w polskich sieciach z przyciskiem *„Dania z tym produktem”*, ulubione menu rodziny oraz historia gotowania.

### Budowanie aplikacji Android
```bash
cd android
./gradlew testDebugUnitTest assembleDebug
```
Wygenerowany plik instalacyjny APK znajdziesz w:
`android/app/build/outputs/apk/debug/app-debug.apk`

Aby zbudować paczkę `.aab` do Google Play Console:
```bash
cd android
./gradlew bundleRelease
```
Wynik: `android/app/build/outputs/bundle/release/app-release.aab`. Bez klucza (patrz niżej) paczka jest **niepodpisana** i Google Play ją odrzuci — build nadal przechodzi, więc debug i CI działają bez sekretów.

### Podpisywanie wersji release (Google Play)

Repozytorium jest publiczne: **klucz i hasła nigdy nie trafiają do gita** (`keystore.properties`, `*.jks`, `*.keystore` są w `.gitignore`). Aplikacja korzysta z **Play App Signing**: Google przechowuje właściwy klucz podpisywania aplikacji, a Ty podpisujesz paczki tylko swoim **kluczem przesyłania (upload key)**. Zgubiony upload key można zresetować w Play Console; zgubionego klucza aplikacji — nie, dlatego zostawiamy go Google.

1. **Utwórz upload key** (`keytool` jest w JDK) — poza repozytorium, np. w `%USERPROFILE%\keys`:
   ```bash
   keytool -genkeypair -v -keystore spizarnia-upload.jks -storetype PKCS12 -alias upload -keyalg RSA -keysize 2048 -validity 10000
   ```
   `keytool` zapyta o hasło i dane certyfikatu (imię, organizacja, kraj `PL`). W formacie PKCS12 hasło klucza jest takie samo jak hasło magazynu. Zrób kopię zapasową pliku `.jks` i hasła (np. w menedżerze haseł).
2. **Wskaż klucz Gradle'owi** — skopiuj `android/keystore.properties.example` do `android/keystore.properties` i uzupełnij `storeFile` (ścieżka względem `android/` lub bezwzględna, na Windows z `/`), `storePassword`, `keyAlias`, `keyPassword`. Na CI zamiast pliku ustaw zmienne środowiskowe `SPIZARNIA_UPLOAD_STORE_FILE`, `SPIZARNIA_UPLOAD_STORE_PASSWORD`, `SPIZARNIA_UPLOAD_KEY_ALIAS`, `SPIZARNIA_UPLOAD_KEY_PASSWORD` (mają pierwszeństwo przed plikiem). Gdy brakuje części wartości, Gradle wypisze ostrzeżenie i zbuduje paczkę niepodpisaną.
3. **Zbuduj i sprawdź podpis:**
   ```bash
   cd android
   ./gradlew bundleRelease
   keytool -printcert -jarfile app/build/outputs/bundle/release/app-release.aab
   ```
   Odcisk SHA-256 musi odpowiadać Twojemu upload key.
4. **Włącz Play App Signing** — w Play Console utwórz aplikację, a przy pierwszym wydaniu (np. *Testy wewnętrzne*) w sekcji podpisywania aplikacji wybierz klucz generowany przez Google i prześlij podpisany `.aab`. Pierwsza przesłana paczka rejestruje Twój upload key. Ustawienia i certyfikaty (SHA-1/SHA-256 klucza aplikacji, potrzebne np. dla zewnętrznych API) znajdziesz potem w *Integralność aplikacji → Podpisywanie aplikacji*.
5. **Zgubiony lub wyciekły upload key** — wygeneruj nowy (krok 1), wyeksportuj certyfikat `keytool -export -rfc -keystore spizarnia-upload.jks -alias upload -file upload_certificate.pem` i poproś o reset klucza przesyłania w *Podpisywanie aplikacji* w Play Console.

Każde kolejne wydanie wymaga wyższego `versionCode` w `android/app/build.gradle.kts`.

**Rozmiar APK do instalacji ręcznej:** uniwersalny APK waży ok. 120 MB, bo zawiera biblioteki natywne także dla emulatorów x86/x86_64. Google Play z paczki `.aab` dostarcza telefonowi tylko jego architekturę, więc dla Play nic nie trzeba zmieniać. Do instalacji poza Play (sideload) można zbudować mniejszy APK tylko dla telefonów ARM (debug: ok. 75 MB zamiast 120 MB):
```bash
./gradlew assembleRelease -Pspizarnia.abiFilters=arm64-v8a,armeabi-v7a
```
(APK release bez skonfigurowanego klucza będzie niepodpisany i nie da się go zainstalować; z `assembleDebug` filtr też działa.)

---

## ☁️ Backend API (Vercel + Upstash Redis)

Lekki serverless backend obsługujący aktualizację promocji oraz opcjonalną synchronizację między telefonami domowników:

- `GET /api/promos` (`?store=biedronka|lidl|kaufland|auchan|dino|netto`) — oferty odczytane z własnych stron i gazetek sieci (`lib/chains/`, workflow `promos-collect.yml`) oraz stan każdej sieci: `ok`, `empty` (brak ofert), `unavailable` (nie udało się odczytać), `off` (wyłączona). Zakończone oferty znikają o północy czasu warszawskiego.
- `GET /api/promos?photo=<id>` — fragment gazetki z ofertą albo wycięte zdjęcie produktu (WebP), tylko gdy przełącznik sieci, z której pochodzi, na to pozwala.
- `PUT /api/promos` — jedno z: `{ reading }` (oferty jednej sieci), `{ products }` (katalog produktów), `{ photos }`, `{ switches }`. Chronione nagłówkiem `Authorization: Bearer <PROMO_ADMIN_TOKEN>` lub `<ADMIN_TOKEN>`; tak samo `GET ?products=1`, `GET ?leafletPhotos=1` i `GET ?switches=1`.
- Wyłączniki: oferty i zdjęcia każdej sieci wyłącza się osobno, bez wdrożenia i bez aktualizacji aplikacji — w GitHubie *Actions → Chain switch* albo `node tools/promos/switch.mjs biedronka offers off`. Zdjęcia mają trzy stany: `leaflet` (fragment gazetki, domyślnie), `cutout` (same wycięte produkty) i `off`. Gdy sieć ma zastrzeżenia: `node tools/promos/switch.mjs biedronka photos cutout`. Wycięte produkty powstają w tle przy każdym zbieraniu ofert, więc zamiana działa od razu; oferta bez wyciętego zdjęcia pokazuje własny rysunek aplikacji.
- Katalog produktów (`lib/catalog/`): oferta jest łączona z istniejącym produktem tylko przy pewności co najmniej 85% i zgodnej marce, wariancie i opakowaniu; w innym wypadku powstaje nowa karta. Zdjęcie jest wycinane tylko dla nowych produktów (`tools/promos/cutout.mjs`).
- `POST /api/family/create` (body `{ state? }`) — tworzy nową rodzinę; **kod generuje serwer** (12 znaków, kryptograficznie losowy, np. `ABCD-EFGH-JKMN`). Klient nie może wybrać własnego kodu.
- `GET / PUT / DELETE /api/family` (nagłówek `X-Family-Code: <kod>`, PUT body `{ doc, state, baseRev }`) — synchronizacja spiżarni, listy zakupów i przepisów rodziny. `PUT` działa tylko dla istniejących kodów (nieznany kod → `404`) i tylko z wersją, którą telefon ostatnio widział (`baseRev`). `DELETE` usuwa dane rodziny dla wszystkich.
- Limity: 120 zapytań/min na rodzinę i 300/min na adres (dodatkowo 10 nowych rodzin/godz. na adres), stan rodziny maks. 300 KB (`413` powyżej). Logika w `lib/family.js`.

### Testy backendu i silnika webowego
```bash
npm install
npm test
```
