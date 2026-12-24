# Locked In — project memory for Claude Code

Android game where every action is an AppFunction. No LLM in the app: external agents play it. Full spec: `plan.md` (read it before any phase). Approved screens: `docs/design/` (read `docs/design/README.md`).

## Branches (most important rule)
- `main` = clean build for Google validation. Phases M0–M7, then Track G.
- `demo/adb-bridge` = laptop agents over adb (bridge, CLI, bench, replay, debug hooks, Connect screen). Phases D1–D5. Created from `main` after M3.
- Merge **only** `main` → `demo/adb-bridge`. Never bring demo code to `main`.
- Shared fixes go on `main` first, then merge into the demo branch.
- The demo branch must never add a second AppFunction service.
- On `main`, run `scripts/check_main_clean.sh` before every commit. It must pass.
- Always say which branch you're on at the start and end of a phase.

## How we work
- One phase at a time. Before coding a phase: restate its goal, list the files you'll touch, flag anything in `plan.md` that looks wrong. Wait for "go".
- At the end of a phase: run tests, show how to verify, summarise, stop.
- Discuss before large changes. Ask before renaming the package or changing build tooling.
- Verify every AppFunctions API and `cmd app_function` command against official docs/samples (plan §12) before relying on it. If reality differs from `plan.md`, stop and tell me.
- Don't add features outside the current phase. Don't add an LLM, Firebase or API keys.

## Code rules
- Package / applicationId: `com.tharunsaiputta.lockedin`. Gradle runs on Android Studio's JDK 21; Java target 17. Pinned versions: plan §1.
- Kotlin, Compose, Hilt, Coroutines/Flow. Modules: `:game` (pure Kotlin, no Android), `:core` (interfaces), `:app`; `:demo-hooks` only on the demo branch.
- All randomness via the seeded RNG. Same seed ⇒ identical game.
- **One AppFunction service only**: `GameAppFunctionService` in `:app` serves both games (Android allows one per app before API 37). The active game decides which function set is enabled.
- **The engine is authoritative**: it validates every move even if the function is enabled (`cmd app_function set-enabled` can bypass gating). Gating is only a discovery hint.
- Scoring (plan §3.5): code of wrong length = InvalidArgument, no penalty; right length but wrong = −5; riddle attempts unlimited, −5 each, stronger hint after 3 wrong.
- UI wording on `main` is neutral: never mention adb or a laptop.
- AppFunctions: `isDescribedByKDoc = true` everywhere; `suspend` + switch dispatcher; specific `AppFunctionException` subclasses ("not now" = `AppFunctionNotSupportedException`); KDoc content-neutral and caller-neutral, and never mentions another function (call order goes in `app_metadata.xml`); reset gated functions on every new game.
- A game is Watch (callers play, `sessions.call`), Play (a person plays, `sessions.tap`) or Race (both, each on an engine of their own). Nothing one side does may show up on the other; what the person sees of the agent goes through `tickerLineOf`.
- The game is saved after every call and restored when Android restarts the process: keep new game state in `SavedGame`.
- Confirmation for `escape`/`accuse` is two-step (plan §5.5); never hold a call open. Only exception: starting a race approves the agent's `escape` in it.
- Match the design tokens in plan §7.

## Commands
- Build: `./gradlew :app:assembleDebug`
- Engine tests: `./gradlew :game:test`; app tests on the PC (Robolectric): `./gradlew :app:testDebugUnitTest`; on a device: `./gradlew :app:connectedDebugAndroidTest` (uninstalls the app afterwards)
- Walkthrough of a seed: `./gradlew :game:printRoom --args="4F2A lab medium"`
- All tests: `./gradlew test connectedAndroidTest`
- Clean check (main): `scripts/check_main_clean.sh`
- Manual AppFunction check: see README (`adb shell cmd app_function list-app-functions --package <pkg>`)
- Demo branch: play a room over adb with `scripts/adb_playthrough.sh 4F2A lab medium` (`--tap-allow` on an emulator); real adb outputs are in `bridge/tests/fixtures/`
- Demo branch: bridge tests, no device needed: `python -m pip install -e ./bridge`, then `python -m unittest discover -s bridge/tests`
