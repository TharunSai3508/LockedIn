# Locked In

An Android puzzle game where every action is an [AppFunction](https://developer.android.com/ai/appfunctions). The app contains no AI model: assistants play it by discovering and calling its functions, and the phone shows each call live.

Status: the escape room engine, generator and solver work (M2). The AppFunctions come in M3 and the screens in M4. See `plan.md` for the full plan and `docs/design/` for the approved screens.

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
./gradlew :game:test                    # JVM tests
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
| Compose BOM | 2026.09.00 | Newest that works with SDK Platform 37.0; later ones need 37.1 |

## Check the AppFunctions by hand

M0 has one temporary function, `ping`, in debug builds only. It is removed in M3.

The commands below need **Android 16 QPR2 (API 36.1) or newer**. The first Android 16 release (API 36.0) runs AppFunctions but has no `cmd app_function` shell command: it answers "No shell command implementation." Check yours with `adb shell getprop ro.build.version.sdk_full`.

```bash
./gradlew :app:installDebug

# List the app's functions. Right after installing, wait a few seconds for Android to index them.
adb shell cmd app_function list-app-functions --package com.tharunsaiputta.lockedin

# Call ping. Copy the function id from the list if it differs.
adb shell "cmd app_function execute-app-function \
  --package com.tharunsaiputta.lockedin \
  --function 'com.tharunsaiputta.lockedin.ping.BasePingAppFunctionService#ping' \
  --parameters '{}'"
```

The result should contain `pong from Locked In`.

Google's [AppFunctions testing agent](https://github.com/android/appfunctions/tree/main/agent) can list and call the same functions on the device.
