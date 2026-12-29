# Auto Capture Ledger

A native Android bookkeeping app that records most of my spending by itself. Payment notifications, shared payment screenshots, receipts and short voice notes all turn into entries that wait for one tap to confirm. I built it to replace the bookkeeping app I had used for years, and I use it every day.

![Ledger, add entry, accounts and statistics in the light look](design/screenshots/light.png)

![Ledger, calendar, accounts and statistics in the dark look](design/screenshots/dark.png)

All names, cards and amounts in the pictures are made up.

## Download

Get the newest version from the [releases page](https://github.com/Kxi723/auto-capture-ledger/releases/latest). It needs Android 12 or newer and a 64 bit ARM phone.

## What it does

| Area | Details |
|---|---|
| Automatic entries | Reads payment notifications from the apps the user chooses, and payment screenshots shared to it. The same payment seen twice is recorded once. The user can see and change the rules behind it, and add new ones. |
| Receipts and voice | Sends a photo or a recording to the Gemini API with the user's own key. The result always waits to be confirmed next to its proof. |
| Ledger | Months turn like pages, a calendar pulls down from the top, and each row shows the card that paid. |
| Accounts | Cards in a fan with the user's own card photos. Dragging one card onto another starts a transfer. |
| Statistics and budgets | Category tiles, six month bars, spending pace against earlier months, and budget alerts. |
| Shared money | IOUs for each person, and split bills that count only my own part as spending. |
| Two currencies | Malaysian ringgit and Singapore dollars with daily rates. |
| Backup | Daily backup to the user's own Google Drive, restore, and Excel or CSV export. |
| Updates | The app checks this repository for a newer version and verifies it before Android installs it. |

## Engineering choices

* **No server.** All data lives in a Room database on the phone, so the app works offline. The only outside services are Google Drive, the Gemini API and an exchange rate service.
* **Money is never a floating point number.** Every amount is a whole number of sen in a `Long`.
* **Uncertain data waits.** Whatever the app reads by itself starts as pending. A field that cannot be read with confidence is left empty for the user to fill in.
* **Screens only take state.** Each `XxxRoute` connects a ViewModel, and each `XxxScreen` receives plain state and callbacks, so every screen can be tested with a picture and without a phone.
* **Privacy by default.** Screenshots are read on the phone. The Drive permission covers only files the app made. The API key is sealed by the Android Keystore and stays out of backups.
* **Safe updates.** A download must match its SHA‑256, package name, version and signing key.

## Built with

Kotlin, Jetpack Compose, Material 3, Room, WorkManager, ML Kit text recognition and Coroutines. Tests use JUnit, Robolectric and Roborazzi.

| Folder | Contents |
|---|---|
| `app/src/main/java/com/itskxi/money/domain` | Business rules in plain Kotlin |
| `app/src/main/java/com/itskxi/money/data` | Database, repositories, backup, import, export and updates |
| `app/src/main/java/com/itskxi/money/ui` | One package for each screen, and the theme |
| `app/src/test` | More than 450 unit, database and screenshot tests |
| `docs` | Plan, design specification and setup notes, written in Chinese |
| `design` | Prototypes and design drafts |

## Build and test

You need Android Studio 2026.2.3 or newer. Open the folder in it, or use the command line.

```powershell
$env:JAVA_HOME = 'C:\Program Files\Android\Android Studio\jbr'
.\gradlew.bat assembleDebug testDebugUnitTest
.\gradlew.bat recordRoborazziDebug
```

The last command writes a picture of every screen to `app/build/outputs/roborazzi`.

## How it was made

This is a personal project made with AI tools. I set the goals, chose the design, made the product decisions and tested every version on my own phone. Claude planned the architecture, wrote much of the code and reviewed it. Gemini drew many of the screens from written tasks. The tasks and the reports are kept in `tasks` and `reports`, so the whole process can be followed.

You are welcome to install the app. The code is public to read, and no license is granted for reuse.
