# Locked In

An Android puzzle game where every action is an [AppFunction](https://developer.android.com/ai/appfunctions). The app contains no AI model: assistants play it by discovering and calling its functions, and the phone shows each call live.

Status: escape rooms can be played from start to escape, either by an assistant through 13 AppFunctions while you watch, by tapping, or by both in a race (M5). Cold cases come next. See `plan.md` for the full plan and `docs/design/` for the approved screens.

## Requirements

- Android Studio 2026.1.2 or newer
- Android SDK Platform 37 and Build Tools 36.0.0
- An Android 16 (API 36) or newer phone or emulator

Gradle runs on JetBrains Runtime 21, pinned in `gradle/gradle-daemon-jvm.properties`. Gradle downloads it if it can't find it.

## Modules

| Module | Contents |
|---|---|
| `:game` | Game engines, generators and solvers. Pure Kotlin, no Android |
| `:core` | Shared interfaces between the app and its extensions |
| `:app` | UI, the AppFunction service, dependency injection |

## Build and test

```bash
./gradlew :app:assembleDebug            # debug build
./gradlew :game:test                    # engine tests
./gradlew :app:testDebugUnitTest        # app tests on the PC (Robolectric, Android 16 and 17)
./gradlew :app:connectedDebugAndroidTest   # plays through Android itself; needs a device, uninstalls the app afterwards
./gradlew :game:printRoom --args="4F2A lab medium"   # walkthrough of a generated room (spoilers)
./gradlew test connectedAndroidTest     # all tests (needs a device)
scripts/check_main_clean.sh             # required before every commit on main
```

On Windows, run the script from Git Bash.

## Versions

Pinned as a set in `gradle/libs.versions.toml`:

| Tool | Version | Why this one |
|---|---|---|
| Android Gradle Plugin | 9.3.1 | Newest that Android Studio 2026.1.2 opens and Kotlin 2.4.21 officially supports |
| Gradle | 9.7.0 | AGP 9.3 needs 9.5+; Kotlin 2.4.21 supports up to 9.7.0 |
| Kotlin | 2.4.21 | Hilt 2.61 bundles a Kotlin 2.3 metadata reader, so 2.5 waits for a newer Hilt |
| KSP | 2.3.16 | Includes fixes for AGP's built-in Kotlin |
| Hilt | 2.61 | |
| kotlinx.serialization | 1.12.0 | Reads the venue files in `:game` |
| AppFunctions | 1.0.0 | Needs compileSdk 37 and AGP 9.1+ |
| Robolectric | 4.18.1 | Tests only. Runs the app tests on the PC, together with `appfunctions-testing` 1.0.0 |
| Compose BOM | 2026.09.00 | Newest that works with SDK Platform 37.0; later ones need 37.1 |
| Navigation, Lifecycle, Hilt ViewModel | 2.10.2, 2.11.1, 1.4.0 | Screens and their state |
| Espresso | 3.7.0 | Tests only. The version Compose asks for fails on Android 16 and newer |

The fonts Space Grotesk, Inter and JetBrains Mono are under the SIL Open Font License; the licences are in `app/src/main/assets/licenses`.

## Check the AppFunctions by hand

Install the app with `./gradlew :app:installDebug`, open it, choose **Watch** and tap **Start**. For the classic lab used below, tap the room's seed first, then **Use the classic lab**. Right after installing, Android needs a few seconds to index the functions.

### With Google's testing agent

Google's [AppFunctions testing agent](https://github.com/android/appfunctions/tree/main/agent) runs on the device and can list and call the functions. Calling them by hand needs no API key.

### With adb

These commands need **Android 16 QPR2 (API 36.1) or newer**. The first Android 16 release (API 36.0) runs AppFunctions but has no `cmd app_function` shell command: it answers "No shell command implementation." Check yours with `adb shell getprop ro.build.version.sdk_full`.

```bash
# List the app's functions.
adb shell cmd app_function list-app-functions --package com.tharunsaiputta.lockedin

# Call one.
adb shell "cmd app_function execute-app-function \
  --package com.tharunsaiputta.lockedin \
  --function 'com.tharunsaiputta.lockedin.appfunctions.BaseGameAppFunctionService#inspect' \
  --parameters '{\"target\":\"painting\"}'"
```

What to expect in the classic lab:

| Call | Result |
|---|---|
| `lookAround` `{}` | The study and its objects |
| `openDoor` `{}` | Android refuses: the function is disabled |
| `inspect` `{"target":"crowbar"}` | An error that lists what is visible |
| `enterCode` `{"code":"741"}` | An error: the keypad wants 4 digits |
| `enterCode` `{"code":"7419"}` | The door unlocks and `openDoor` becomes available |
| `openDoor` `{}`, `moveTo` `{"room":"vault"}`, `answerRiddle` `{"answer":"footsteps"}` | `escape` becomes available |
| `escape` `{}` | An error: waiting for approval. Tap **Allow** in the app and call it again |

Each finished game leaves a record in the app's files under `runs/`.
