# 🍲 Spiżarnia — Co na obiad, Spiżarnia i Promocje

Rodzinny asystent kuchenny na rynek polski (**Android Native + Backend API**):
wpisz produkty, które masz w domu, od razu zobacz gotowe przepisy, automatycznie odejmuj zużyte składniki podczas gotowania i generuj listę zakupów opartą na aktualnych promocjach (**Biedronka, Lidl, Kaufland, Auchan, Dino**).

---

## 📱 Natywna aplikacja Android (`android/`)

Zbudowana w 100% natywnie (zero WebView / zero warstwy przeglądarkowej — płynne **60/120 FPS** i błyskawiczny start offline):

- **Stack:** Kotlin 2.3, Jetpack Compose (Material 3), natywna relacyjna baza **SQLite (WAL)**, `kotlinx.serialization`, Coroutines + `StateFlow`.
- **Pakiet (`applicationId`):** `pl.spizarnia.app` (`minSdk = 26`, `targetSdk = 36`).
- **Języki interfejsu:** 🇵🇱 **Polski** (domyślny) + 🇺🇦 **Ukraiński** (przełącznik 1 kliknięciem w nagłówku).
- **Kluczowe moduły MVP:**
  1. **🍳 Przepisy:** automatyczne sortowanie dań według zawartości Twojej spiżarni (`🟢 Gotowe teraz`, `🔥 Okazje w sklepie`, `🟡 Brakuje 1–2`), przeliczanie porcji, własne przepisy rodzinne oraz odliczanie zużytych składników ze spiżarni.
  2. **🧺 Spiżarnia:** szybkie dodawanie produktów z autouzupełnianiem, pakiety startowe 1 kliknięciem (*Podstawa w domu*, *Śniadania*, *Obiady*), konwersja jednostek (`g` ↔ `kg`, `ml` ↔ `l`).
  3. **🛒 Zakupy (Tryb sklepowy):** porównanie koszyka między sieciami (**Biedronka, Lidl, Kaufland, Auchan, Dino**), automatyczne podpinanie promocji i realnej wielkości opakowań (np. kostka masła `200 g`), grupowanie według alejek sklepowych, blokada wygaszania ekranu oraz przenoszenie kupionych produktów prosto do spiżarni.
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

---

## ☁️ Backend API (Vercel + Upstash Redis)

Lekki serverless backend obsługujący aktualizację promocji oraz opcjonalną synchronizację między telefonami domowników:

- `GET /api/promos` (`?store=biedronka|lidl|kaufland|auchan|dino`) — zwraca znormalizowany feed promocji w `PLN (zł)`.
- `PUT /api/promos` — odczyty z gazetek (`{ readings }`: rabaty i mechaniki odczytane OCR z wycinków Blix przez workflow `promos-enrich.yml`, nakładane na promocje przy każdym GET, ważne 14 dni) albo cały zestaw promocji na 6 godzin (`{ promos }`). Chronione nagłówkiem `Authorization: Bearer <PROMO_ADMIN_TOKEN>` lub `<ADMIN_TOKEN>`.
- `POST /api/family/create` (body `{ state? }`) — tworzy nową rodzinę; **kod generuje serwer** (12 znaków, kryptograficznie losowy, np. `ABCD-EFGH-JKMN`). Klient nie może wybrać własnego kodu.
- `GET / PUT /api/family` (nagłówek `X-Family-Code: <kod>`, PUT body `{ state }`) — synchronizacja spiżarni i listy zakupów rodziny. `PUT` działa tylko dla istniejących kodów (nieznany kod → `404`).
- Limity: 30 zapytań/min na IP dla `/api/family*` (dodatkowo 10 nowych rodzin/godz. na IP), stan rodziny maks. 100 KB (`413` powyżej). Logika w `lib/family.js`.

### Testy backendu i silnika webowego
```bash
npm install
npm test
```
