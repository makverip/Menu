# Spiżarnia для iPhone

Екрани й логіка — ті самі файли, що в Android-додатку (`android/app/src/main/kotlin`). Тут лише те, чого немає на iPhone.

| Папка | Що в ній |
|---|---|
| `shared/src/androidCompat` | Заміна класів Android і Java (файли, база, мережа, картинки, розпізнавання) засобами Apple |
| `shared/src/iosMain` | Частини лише для iPhone: запуск, камера, таймери й сповіщення (файли `*.ios.kt` — пари до файлів Android) |
| `shared/src/iosTest` | Тести цієї заміни; разом з ними в симуляторі йдуть тести Android-додатка |
| `app` | Оболонка на Swift, іконка, звук таймера, `project.yml` для XcodeGen |
| `tools` | Скрипти для збірки |

## Перевірка на Windows

Mac не потрібен, щоб побачити помилки в коді:

```powershell
cd ios; .\gradlew.bat :shared:compileKotlinIosArm64
```

## Збірка

Готовий додаток збирає GitHub на своєму Mac: `.github/workflows/ios.yml`. Результат — файл `Spizarnia-unsigned.ipa` (artifact `Spizarnia-ipa`) і знімки всіх екранів із симулятора (artifact `simulator`).

## Встановлення на свій iPhone з Windows

Без платного акаунта Apple додаток працює 7 днів, потім його треба встановити ще раз. Дані лишаються, якщо встановлювати поверх і з тим самим Apple ID.

Один раз:

1. Встановіть iTunes з Microsoft Store (<https://apple.co/ms>): без нього ПК не бачить iPhone.
2. Встановіть iloader (`iloader-windows-x64.msi`) лише з <https://github.com/nab138/iloader/releases>. Це безкоштовна програма з відкритим кодом, яка підписує додаток вашим Apple ID.
3. Під'єднайте iPhone кабелем і натисніть на ньому «Довіряти».

Щоразу:

1. На сторінці збірки в GitHub (Actions → iPhone app) завантажте `Spizarnia-ipa` і розпакуйте: всередині `Spizarnia-unsigned.ipa`.
2. В iloader увійдіть у свій Apple ID і виберіть імпорт файлу `.ipa`.
3. Перший раз на iPhone: Параметри → Приватність і безпека → Режим розробника → увімкнути й перезапустити. Потім Параметри → Загальні → VPN і керування пристроєм → довіряти своєму Apple ID.

Пароль від Apple ID вводьте самі. Такі програми входять в Apple неофіційним способом, тому краще мати для цього окремий Apple ID.

## Коли змінюється Android-додаток

- Звичайний код екранів і логіки потрапляє на iPhone сам.
- Новий клас Android або Java треба додати в `androidCompat`; збірка скаже, якого бракує.
- Новий файл у `res/font` чи `res/drawable-nodpi` треба вписати в `shared/src/iosMain/kotlin/pl/spizarnia/app/R.kt`.
- Файли, які не йдуть на iPhone, перелічені в `androidOnly` у `shared/build.gradle.kts`.

## Чого на iPhone немає

- Постійного сповіщення з відліком таймера: iOS дозволяє його лише окремим розширенням. Сигнал, «Стоп» і «+1 хв» є.
- Сигнал таймера при закритому додатку звучить уривками до 30 с, що повторюються до 5 хв (обмеження iOS).
