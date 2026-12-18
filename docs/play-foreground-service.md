# Google Play: foreground service and alarms of the cooking timers

## What is used

| Item | Value |
| --- | --- |
| Service | `pl.spizarnia.app.timers.CookingTimerService` |
| Foreground service type | `specialUse` (Android 14+), subtype property `android.app.PROPERTY_SPECIAL_USE_FGS_SUBTYPE` |
| Permissions | `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_SPECIAL_USE`, `POST_NOTIFICATIONS`, `WAKE_LOCK`, `SCHEDULE_EXACT_ALARM` |
| Not used | `USE_EXACT_ALARM`, `USE_FULL_SCREEN_INTENT` |

## Why `specialUse`

A kitchen countdown timer does not fit any of the typed foreground service categories
(`mediaPlayback`, `location`, `dataSync`, `shortService`, ...). `shortService` is limited to about
3 minutes, while a cooking timer can run for an hour or more (stews, baking). `specialUse` is the
type Google lists for valid use cases that are not covered by the other types.

The service runs **only** while at least one timer started by the user counts down or rings
(at most 5 minutes after it ends). It stops itself as soon as no timer is left, when the user
taps "Stop", or ends the cooking session.

## Text for the Play Console declaration

Play Console → App content → Foreground service permissions → `FOREGROUND_SERVICE_SPECIAL_USE`:

> **Description:** Spiżarnia shows recipes step by step. When the user starts a cooking timer for
> a step (for example "boil the pasta 10 min" or "bake 40 min"), a foreground service keeps the
> countdown running and shows it in an ongoing notification with the dish name and the remaining
> time, so that the timer rings on time even when the screen is off or the user switched to
> another app. The service starts only after the user taps "Start" on a timer and stops by itself
> when no timer counts down or rings any more. It does not collect or send any data.
>
> **User impact if deferred or interrupted:** the timer would not ring when it ends and the food
> burns or overcooks. The user explicitly started the timer and expects an alarm at that exact
> time, like a kitchen timer.
>
> **Video:** start a timer in the cooking mode, lock the phone, wait for the alarm notification,
> tap "Stop".

## Why `SCHEDULE_EXACT_ALARM` and not `USE_EXACT_ALARM`

- `USE_EXACT_ALARM` is granted automatically, but Play allows it only for apps whose **core
  function** is an alarm clock or a calendar. A recipe app with timers is not one of them, so a
  declaration would be rejected.
- `SCHEDULE_EXACT_ALARM` is granted by the user in system settings ("Alarms & reminders"). On
  Android 14+ it is no longer granted by default, so the app checks
  `AlarmManager.canScheduleExactAlarms()`:
  - allowed: one `setExactAndAllowWhileIdle` alarm for the next moment a timer must ring;
  - not allowed: the foreground service holds a partial wake lock until that moment (plus 30 s)
    and an inexact `setAndAllowWhileIdle` alarm is the backup. The cooking mode shows a calm,
    dismissible hint once per install with a button to the "Alarms & reminders" screen.
- `USE_FULL_SCREEN_INTENT` is also limited to alarm-clock and calling apps; the timer uses a
  high-importance notification (category alarm, alarm sound, repeating until acted on) instead.

## What the user sees

1. The first time a timer is started on Android 13+, a short explanation, then the system
   permission dialog for notifications. If refused, the timer still rings inside the open app and
   the timers dock shows "notifications are off: the timer rings only in the open app" with a
   button to the app's notification settings. The app does not ask again by itself.
2. While a timer runs: a silent ongoing notification in the "Gotowanie / Готування" channel with
   the dish, the nearest timer and a system countdown; "+N" when several timers run. Tap opens the
   cooking mode.
3. When a timer ends with the app in the background or the screen off: a notification in the
   "Minutnik" channel with the alarm sound and vibration, repeating until "Stop" or "+1 min"
   (at most 5 minutes). With the app on screen, only the in-app alert rings (never both).
4. The channels can be changed by the user in the system notification settings.
