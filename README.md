# Target Tracker

Offline Android app (Kotlin 2.0, Jetpack Compose, Room, Glance, WorkManager) for a ₹3 Cr / 180-day net-profit target.
Free to build and run: no API keys, no accounts, no network. `INTERNET` is stripped from the merged manifest.

## Build
1. Open this folder in Android Studio (Ladybug or newer, JDK 17). It will sync Gradle and create the wrapper jar.
2. Run on a device (Android 8.0+). Unit tests: `./gradlew test`.

## First run
- Allow notifications, then Settings tab -> grant Notification Access (auto-capture) and Exact Alarms.
- Add the 4x2 "Target Tracker" widget from the home-screen widget picker.
- Sideloaded builds: if your phone blocks Notification Access, open App info -> ⋮ -> "Allow restricted settings".

## Layout
- `data/` Room entities, DAOs, `LedgerRepository` (only entry point to storage), JSON/CSV backup + optional AES-GCM passphrase.
- `domain/` pure math (`Metrics`), Indian number formatting (`Money`).
- `capture/` regex parser, `NotificationListenerService`, one-tap notification actions.
- `enforce/` exact-alarm ladder, hourly WorkManager safety net, boot receiver.
- `widget/` Glance widget. `ui/` Compose screens.
