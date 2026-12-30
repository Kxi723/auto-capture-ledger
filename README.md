# Auto Capture Ledger

[![Tests](https://github.com/Kxi723/auto-capture-ledger/actions/workflows/tests.yml/badge.svg?branch=main)](https://github.com/Kxi723/auto-capture-ledger/actions/workflows/tests.yml)

Kept is a native Android bookkeeping app that records most of your spending by itself. Payment notifications, receipts and short voice notes all turn into entries that wait for one tap to confirm. I built it to replace the bookkeeping app I had used for years, and I use it every day.

![Ledger, add entry, accounts and statistics in the light look](design/screenshots/light.png)

![Ledger, calendar, accounts and statistics in the dark look](design/screenshots/dark.png)

All names, cards and amounts in the pictures are made up.

## Download

Get the newest version from the [releases page](https://github.com/Kxi723/auto-capture-ledger/releases/latest). It needs Android 12 or newer and a 64 bit ARM phone. The app is free, has no ads and asks for no account.

Android may block notification access for an app that was not installed from a store. If that happens, open the app info page of Kept in the phone settings, tap the menu in the corner and choose **Allow restricted settings**.

## Permissions and privacy

Kept has no server, so your entries never reach the developer. Each permission below belongs to a feature you can leave off.

| Permission | Why Kept asks for it |
|---|---|
| Notification access | To turn payment notifications into entries. Android gives access to all notifications, and Kept reads only those from the apps you choose. |
| Show notifications | To let you confirm a payment right away, to warn you about a budget, and to tell you when something has stopped working. |
| Microphone | To record a voice note while you hold the button. |
| Install unknown apps | To update Kept. Android asks you before every update. |
| Google Drive | To save backups in your own Drive. Kept can see only the files it made. |

Kept connects to Google Drive for backups, the Gemini API for receipts and voice, frankfurter.dev for exchange rates and GitHub for updates. The [privacy policy](PRIVACY.md) says what each of them receives.

The app is built and signed on my own computer, because the signing key never leaves it. GitHub Actions checks the SHA‑256 of the signed app before it is added to the releases page.

## What it does

| Area | Details |
|---|---|
| Automatic entries | Reads payment notifications from the apps you choose. The same payment seen twice is recorded once. You make every rule behind it, for any app and in any language. |
| Receipts and voice | Sends a photo or a recording to the Gemini API with your own key. The result always waits to be confirmed next to its proof. |
| Ledger | Months turn like pages, a calendar pulls down from the top, and each row shows the card that paid. |
| Accounts | Cards in a fan with your own card photos. Dragging one card onto another starts a transfer. |
| Statistics and budgets | Category tiles, six month bars, spending pace against earlier months, and budget alerts. |
| Shared money | IOUs for each person, and split bills that count only your own part as spending. |
| Two currencies | A main currency and a second one for trips, out of 30, with daily rates. |
| Backup | Daily backup to your own Google Drive, restore, and Excel or CSV export. |
| Updates | The app checks this repository for a newer version and verifies it before Android installs it. |

## Engineering choices

* **No server.** All data lives in a Room database on the phone, so the app works offline. It goes online only for the services listed above.
* **Money is never a floating point number.** Every amount is a whole number of cents in a `Long`.
* **Uncertain data waits.** Whatever the app reads by itself starts as pending. A field that cannot be read with confidence is left empty for you to fill in.
* **Screens only take state.** Each `XxxRoute` connects a ViewModel, and each `XxxScreen` receives plain state and callbacks, so every screen can be tested with a picture and without a phone.
* **Privacy by default.** The Drive permission covers only files the app made. The API key is sealed by the Android Keystore and stays out of backups.
* **Safe updates.** A download must match its SHA‑256, package name, version and signing key.

## Built with

Kotlin, Jetpack Compose, Material 3, Room, WorkManager, ML Kit text recognition and Coroutines. Tests use JUnit, Robolectric and Roborazzi.

| Folder | Contents |
|---|---|
| `app/src/main/java/com/itskxi/money/domain` | Business rules in plain Kotlin |
| `app/src/main/java/com/itskxi/money/data` | Database, repositories, backup, import, export and updates |
| `app/src/main/java/com/itskxi/money/ui` | One package for each screen, and the theme |
| `app/src/test` | More than 500 unit, database and screenshot tests |
| `docs` | Plan, design specification and setup notes, written in Chinese |
| `tools` | Release scripts, the icon generator and the final design prototype |

## Build and test

You need Android Studio 2026.2.3 or newer. Open the folder in it, or point `JAVA_HOME` at a JDK 25 and use the command line. On Windows, write `.\gradlew.bat` in place of `./gradlew`.

```sh
./gradlew assembleDebug testDebugUnitTest
./gradlew recordRoborazziDebug
```

The last command writes a picture of every screen to `app/build/outputs/roborazzi`. The same build and tests run on GitHub when the code changes.

## How it was made

This is a personal project made with AI tools. I set the goals, chose the design, made the product decisions and tried the versions on my own phone. Claude planned the architecture, wrote much of the code and reviewed it. Gemini drew many of the screens from written tasks and gave second opinions.

## License

Kept is free to use, change and share under the [MIT License](LICENSE). If something does not work for you, please [open an issue](https://github.com/Kxi723/auto-capture-ledger/issues).
