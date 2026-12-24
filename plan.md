# Locked In — implementation plan

An Android game whose every action is an **AppFunction**. The app contains **no LLM**. AI agents play it by discovering and calling its AppFunctions. The phone shows every incoming call live. Built for a team tech discussion: the brief is "build an app using AppFunctions and demo it".

**Every game is generated.** Escape rooms and cold cases are built from a seed, so the same venue (lab, manor, spaceship) produces a different puzzle chain, different codes, different item placements and, for cold cases, a different culprit each run.

Approved screen designs: `docs/design/` in this repo (screenshots + artboard sources; read `docs/design/README.md`). Original canvas: https://claude.ai/artifact/S5Z5AvEMCUsUMFk5Hs2oND (private to Tharun). 7 screens: Home, Watch, Race, Tool inspector, Cold case, Results, Connect. Connect is demo-branch only.

---

## 0. Two branches, two purposes

| | `main` | `demo/adb-bridge` |
|---|---|---|
| Purpose | Clean, shareable build for **Google validation** (Connected Apps preview / Gemini) and anyone else | Tharun's demo and testing setup: laptop agents over adb |
| Contains | Game, generators, AppFunctions, UI, call log, confirmation, release hardening | Everything in `main` **plus** debug hooks, the Python bridge, CLI, bench, replay, Connect screen, adb scripts and fixtures |
| Callers | On-device assistants (Gemini via preview), Google's AppFunctions testing agent, the app itself | Same, plus any laptop agent through adb |
| Never contains | Anything adb-, bridge- or debug-hook-specific | — |

```
main ──M0──M1──M2──M3──M4──M5──M6──M7──▶ (tag validation-vN) ──▶ Track G
                     │        ↘ merge      ↘ merge      ↘ merge
demo/adb-bridge      └──D1──D2──D3───D4─────────D5──────────────▶ talk build
```

**Branch rules (Claude Code must follow these):**
1. `demo/adb-bridge` is created from `main` **after M3** (it needs the AppFunctions layer).
2. Merge direction is **only `main` → `demo/adb-bridge`**. Never merge or cherry-pick demo commits into `main`.
3. A change that both branches need (bug fix, engine change, UI change) is made on `main` first, then merged into the demo branch.
4. Before every commit on `main`, run the **cleanliness check** (section 0.2). It must pass.
5. Tag `main` as `validation-vN` for every build sent to Google.
6. Work one phase at a time. At the end of each phase: stop, summarise, show how to verify, say which branch it is on, and wait for the go-ahead.

### 0.1 Extension points (in `main`, so the demo branch adds code instead of editing it)

Keeping the demo diff additive keeps merges from `main` painless.

| Interface in `main` | Default in `main` | Demo branch provides |
|---|---|---|
| `AgentLabelProvider` | "On-device assistant" | label from the bridge's `HELLO` |
| `GameControl` (new game, pause, resume, status snapshot) | used by the UI | called by `BridgeReceiver` / `StatusProvider` |
| `TraceEvent.Note(text)` | rendered in trace panels; nothing in `main` emits it | the bridge's `say` |
| `RunExporter` (run JSON for history) | writes to app files | read by replay and bench |
| `HomeExtra` (Hilt set: a label, a `Link` for Home, an own `Screen`) | empty set | "Connect" pill/link, Watch button and screen |

**Module layout (avoids a circular dependency):**
- `:game` — pure Kotlin/JVM module: engines, generators, solvers (JVM unit tests).
- `:core` — Android library: the extension-point interfaces above, `TraceEvent`, `IncomingCallLog` API, `GameControl`, `RunExporter`. Depends on `:game`.
- `:app` — UI, the single AppFunction service, Hilt wiring. Depends on `:core` and `:game`.
- `:demo-hooks` — **demo branch only**, depends on `:core` (never on `:app`); `:app` pulls it in with `debugImplementation`. On `main`, `settings.gradle.kts` has no `:demo-hooks`. It must **never** declare an AppFunction service (one service per app, see 5.3).

**Override without editing main:** `main` must not hard-bind defaults that the demo branch would have to replace (that causes a Hilt duplicate-binding error). Use `@BindsOptionalOf` for demo-supplied pieces (e.g. an optional `AgentLabelSource`; the default provider falls back to "On-device assistant" when it is absent) and `@IntoSet` multibindings for contributions (`HomeExtra`, nav destinations). The demo module then only *adds* bindings.

`bridge/` and the adb `scripts/` live at the repo root on the demo branch only.

### 0.2 Cleanliness check for `main`
`scripts/check_main_clean.sh` (lives on `main`; CI runs it **only for `main`** and `validation-*` tags, because it is expected to fail on the demo branch):
- no `bridge/` dir, no `:demo-hooks` module, no `demo-hooks` in any Gradle file;
- no `BridgeReceiver`, `StatusProvider`, `lockedin_bridge`, `am broadcast`, `content query` strings in module sources (`:app`, `:core`, `:game`, Gradle files). `README.md` may document the hand-typed `cmd app_function` verification commands;
- merged release manifest has no exported components except the AppFunction service, the launcher activity and `androidx.profileinstaller.ProfileInstallReceiver` (added by Compose, protected by the system-only `DUMP` permission; allowed by exact name);
- exactly one AppFunction service, `GameAppFunctionService`, in the merged release and debug manifests;
- no test/debug AppFunctions (e.g. `ping`) in the release schema.

---

## 1. Working agreement and toolchain

- Discuss before writing large chunks of code; raise it if an API or command differs from this plan.
- **Verify every AppFunctions API signature** (and, on the demo branch, every `cmd app_function` command and flag) against official sources and a real device. Capture real outputs as fixtures (demo branch).
- App: Kotlin, Jetpack Compose, Hilt, Coroutines + Flow. Bridge (demo branch): Python 3.11+ with the official MCP Python SDK 2.x (2.4 or later).
- `game/` is pure Kotlin (no Android imports). All randomness through one seeded RNG. Same seed + difficulty + venue ⇒ byte-identical game.
- The app is agent-agnostic. Agent names are display labels only.
- The Android project is **created from scratch in M0** (there was no existing project). Package name / applicationId: `com.tharunsaiputta.lockedin`. Ask before renaming the package or changing build tooling.

| Item | Value |
|---|---|
| compileSdk | **37** or higher (required by AppFunctions) |
| targetSdk / minSdk | 37 / 36 |
| Android Gradle Plugin | **9.3.1** (AppFunctions needs 9.1.0+; Android Studio 2026.1.2 opens up to 9.3) |
| Gradle | **9.7.0** |
| Kotlin | **2.4.21** with **KSP 2.3.16** (AGP's built-in Kotlin, no `kotlin-android` plugin). Don't move to Kotlin 2.5 until Hilt ships a matching metadata reader |
| Hilt | **2.61** |
| Compose BOM | **2026.09.00** (2026.11+ needs SDK Platform 37.1) |
| UI libraries | Navigation Compose 2.10.2, Lifecycle 2.11.1, Hilt ViewModel for Compose 1.4.0. Tests only: Compose UI test, Espresso 3.7.0 |
| AppFunctions | `androidx.appfunctions:appfunctions:1.0.0` + `ksp("androidx.appfunctions:appfunctions-compiler:1.0.0")`; `appfunctions-testing:1.0.0` for tests. 1.1.0 alphas only if adopted in M6 (`@AppFunctionBehaviorHints`, input-required exception). |
| JSON | `kotlinx.serialization` 1.12.0 (pure Kotlin, used by `:game` for venues) |
| Java target | 17 |
| Gradle JDK | **21**, JetBrains Runtime, the one Android Studio bundles (vendor and version pinned in `gradle/gradle-daemon-jvm.properties`) |
| Device (`main`) | Android 16+ phone (preferred) or emulator; API 36.0 is enough |
| Device (demo branch) | Android 16+ phone or emulator. On API 36.1+ (Android 16 QPR2) adb calls the functions itself; API 36.0 has no `cmd app_function` shell command, so there the app calls its own (§6.1). Check with `adb shell getprop ro.build.version.sdk_full` |
| Laptop (demo branch) | platform-tools (`adb`), Python 3.11+, an MCP client (Claude Desktop / Claude Code) |

No Firebase, no API keys, no model SDK anywhere.

---

## 2. Repository layout

```
── on main ───────────────────────────────────────────────
game/              (:game, pure Kotlin) rng/ escape/{model,venue,modules,gen,solve,engine}  case/{model,venue,gen,solve,engine}
  resources/       venues/escape/*.json  venues/case/*.json (here, not in :app assets, so tests and app read the same files)
  src/tools/       printRoom (developer tool, never in the app)
core/              (:core) AgentLabelProvider, GameControl, RunExporter, TraceEvent, IncomingCallLog API, HomeExtra
app/               (:app)
  session/         GameSessionRepository, SavedGameStore, FunctionGate, SessionCallLog, ConfirmationGate, RunHistory (writes and reads files/runs/*.json)
  appfunctions/    GameAppFunctionService (the only AppFunction service, both games), FunctionCatalog (reads back what callers find), dto/
  ui/              LockedInApp (navigation), components/ home/ watch/ play/ race/ tools/ coldcase/ results/ history/ theme/
docs/design/       screenshots + artboard sources of the approved screens
scripts/check_main_clean.sh
README.md          (build, run, manual verification with the AppFunctions testing agent)

── added on demo/adb-bridge only ─────────────────────────
demo-hooks/        Gradle module (debugImplementation only)
  BridgeReceiver, StatusProvider, BridgeAgentLabelProvider, ConnectScreen, HomeExtra impl
bridge/            lockedin_bridge/{adb.py, mcp_server.py, cli.py, bench.py, replay.py}, tests/fixtures/
scripts/           adb_playthrough.sh
DEMO.md
```

`./gradlew :game:printRoom --args="4F2A lab medium"` prints a readable walkthrough of a seed. It lives on `main`.

---

## 3. Escape rooms: generated puzzle chains (main)

### 3.1 Concepts
- **Venue skin** (JSON): nouns and look, not the puzzle. Room names, object slots by kind (`hider`, `container`, `surface`, `shelf`, `device`, `door`), synonyms, flavour lines, item noun variants, riddle pool, red-herring props.
- **Puzzle module** (Kotlin): reusable template with declared inputs and outputs.
- **Generator**: picks modules for a seed and difficulty, wires outputs to inputs, places them in venue slots, randomises values, adds red herrings.
- **Solver**: proves the room is solvable with only the public actions, with no shortcut. It works backwards from the exit, so it needs no step bound. Failing seeds regenerate deterministically. It only uses codes, settings and answers the player has clues for. A lucky guess still works in the game and isn't counted as a shortcut.
- **Riddle terminal**: in generated rooms it stays switched off until the last lock is solved, so the riddle can't be answered early. The classic lab has no such switch.
- **One keypad per room**, because `enterCode` doesn't say which one. Each room has exactly one lock puzzle (code, levers or dial); the other puzzles lead to its clue.

### 3.2 Module library (v1: at least 10)

| Module | Player does | Produces | Randomised |
|---|---|---|---|
| HiddenItem | `inspect(hider)` → item revealed, `pickUp` | item | hider, item noun |
| LockedContainer | `useItem(key, container)` | contents | container, key noun |
| ColourOrderCode | read order rule + `inspect(shelf)` → `enterCode` | door flag | colours, digits, rule |
| ClockSumCode | inspect clocks, sum the hours | code | number of clocks, times |
| CountingCode | count props in descriptions | code | props, counts |
| CaesarNote | decode a note with a shift found elsewhere; the word is the setting for a dial | knowledge | word, shift, shift location |
| Revealer | `useItem(tool, surface)` → hidden text | knowledge | tool, surface |
| CombineItems | `combineItems(a, b)` → working tool | item | pair |
| LeverSequence | `operate(lever, value)` ×N per a diagram | flag | count 2–4, positions |
| DialLock | `operate(dial, value)` from a clue | flag | value, clue source |
| RiddleFinale | `answerRiddle(answer)` | `riddleSolved` | riddle, synonyms |

### 3.3 Generation algorithm
1. `rng = SeededRng(seed)`; load venue skin.
2. Pick finale and room count from difficulty.
3. **Backward chaining** from goal tokens: pick modules (weighted, no type twice in a row) producing still-needed tokens; add their requirements; stop at the chain length for the difficulty when all remaining requirements are satisfiable at start.
4. Assign modules to rooms (earlier modules earlier) and free slots of the right kind.
5. Randomise values; render text through `TextTemplates` (2–3 phrasings each).
6. Add red herrings.
7. Build a 3-level hint ladder per module.
8. Run `EscapeSolver`. Reject if unsolvable, if the shortest solution skips any puzzle, or if a code is derivable without its clue. Keep the solver fast: it works **backwards from the exit** over what each step needs (items held, flags, knowledge, current room), then puts the steps in order. A plain action-level BFS would blow up on hard rooms.

Module counts include the final riddle.

| Difficulty | Rooms | Modules | Red herrings |
|---|---|---|---|
| Easy | 1 | 3 | 0 |
| Medium | 2 | 5 | 2 |
| Hard | 3 | 7 | 4 (one module needs knowledge from an earlier room) |

### 3.4 Seeds and runs
- Seed shown as 4 hex chars (`#4F2A`). Home: Easy/Medium/Hard + shuffle; tap or long-press the seed to type one or to pick the classic lab.
- Race mode: one seed for both players, each with an engine of their own. The first one out wins and ends the race for both; scores don't decide it.
- `RunHistory` keeps every run as a JSON file with the player's label ("You" for a person); History shows win rate per label and difficulty. An abandoned run counts as not won.
- Curated game `classic_lab` (painting → key → drawer → UV torch → rainbow → 7419 → vault riddle) stays fixed for rehearsals.

### 3.5 Scoring
Start 100.

| Event | Effect |
|---|---|
| Hint | −10 per level |
| Code of the right length but wrong | −5 |
| Code of the wrong length | `AppFunctionInvalidArgumentException`, no penalty |
| Wrong riddle answer | −5, unlimited attempts; a stronger hint is given after 3 wrong answers |
| Wrong `operate` combination | −2 |

---

## 4. Cold cases: generated mysteries (main)

- **Case venue** (JSON): cast pool (6–8), places with properties (`hasWindow`, `floor`, `muddy`), time slots, methods, motive and evidence templates.
- **Generator**: 3–4 suspects, incident, **random culprit**, true timeline; culprit lies about exactly one key fact; one innocent has a harmless secret and a motive; clues = contradiction, means, motive, corroboration of each innocent's alibi; mapped to `askAbout(suspect, topic)` and `examineEvidence(id)`, some unlocked by the right question.
- **Validator**: exactly one suspect consistent with all clues; contradiction reachable via available topics; otherwise retry.
- Easy: 3 suspects, 1 red herring, direct contradiction. Medium: 3 suspects, 2 red herrings. Hard: 4 suspects, two-hop contradiction.
- Curated case: **The Ashford case** (manor, culprit Harold Vance).

---

## 5. AppFunctions (main)

**One service, two function sets.** A single `GameAppFunctionService` declares the functions of both games. Before API 37 Android allows only one AppFunction service per app, and minSdk is 36, so no branch or module may ever add a second one. The active game decides which set is enabled: starting an escape room disables the cold case set and the reverse. `askForHint` is declared once and shared; it goes to the active game.

**The engine is authoritative.** Every move is validated by the engine even if its function is enabled, because `adb shell cmd app_function set-enabled` can enable any function from outside. Gating is only a discovery hint for callers, never a rule check. A call that belongs to the inactive game is rejected the same way.

### 5.1 Escape room tools (13, same for every room)

"Initially" means at the start of an escape game. In Easy games (one room) `openDoor` and `moveTo` stay disabled all game.

| Function | Initially | Notes |
|---|---|---|
| `lookAround(): RoomView` | enabled | room description, visible objects, exits |
| `inspect(target: String): ItemDetail` | enabled | |
| `getInventory(): List<InventoryItem>` | enabled | |
| `pickUp(item: String): ActionResult` | enabled | |
| `useItem(item: String, target: String): ActionResult` | enabled | |
| `combineItems(first: String, second: String): ActionResult` | enabled | |
| `operate(target: String, value: String): ActionResult` | enabled | levers, dials, switches |
| `enterCode(code: String): ActionResult` | enabled | wrong length → InvalidArgument, no penalty; right length but wrong → −5 |
| `askForHint(): Hint` | enabled | costs points |
| `openDoor(): ActionResult` | **disabled** | enabled when the current room's lock is solved; re-gated per room |
| `moveTo(room: String): ActionResult` | **disabled** | enabled after the first door opens |
| `answerRiddle(answer: String): ActionResult` | **disabled** | enabled in the finale room once the terminal is on; unlimited attempts |
| `escape(): GameSummary` | **disabled** | enabled when the riddle is solved; one-time, held for confirmation |

`ActionResult` = `{ message, stateChanged, newlyUnlockedTools, newlyLockedTools, score }`.

### 5.2 Cold case tools (6)
`getCaseFile()` (includes available topics), `listSuspects()`, `askAbout(suspect, topic)`, `examineEvidence(id)`, `askForHint()` (the shared function), `accuse(suspect)` (one-time, held for confirmation). Enabled only while a cold case is active.

### 5.3 Declaration pattern (from the official docs, adapt names)

```kotlin
@RequiresApi(36)
@AndroidEntryPoint
@AppFunctionServiceEntryPoint(
    serviceName = "GameAppFunctionService",
    appFunctionXmlFileName = "game_app_function_service",
)
abstract class BaseGameAppFunctionService : AppFunctionService() {
    @Inject internal lateinit var sessions: GameSessionRepository
    @Inject internal lateinit var calls: IncomingCallLog

    /**
     * Looks closely at one object in the current room. Clues are often hidden here.
     *
     * @param target The object to inspect, e.g. "painting" or "bookshelf".
     * @return What you notice about the object.
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    suspend fun inspect(target: String): ItemDetail =
        calls.traced("inspect", mapOf("target" to target)) {
            sessions.agentEscape().inspect(target).toDto()   // GameError → AppFunctionException
        }

    /** Opens the door of the current room. Only works once its lock is solved. */
    @AppFunctionDeclaration(isEnabled = false, isDescribedByKDoc = true)
    suspend fun openDoor(): ActionResult = ...
}
```
- KDoc is the only description any caller gets: clear, content-neutral, caller-neutral, short and imperative (works for a voice assistant too).
- **Hilt + KSP-generated service:** the docs' pattern annotates an abstract base and KSP generates the concrete service. `@AndroidEntryPoint` field injection works with it (verified in M3).
- KDoc never mentions another function (quality guidelines). The order of play is in `res/xml/app_metadata.xml`.
- Function ids: `GameAppFunctionService.FUNCTION_ID_…`, e.g. `com.tharunsaiputta.lockedin.appfunctions.BaseGameAppFunctionService#openDoor`.
- Manifest per the docs (service with `BIND_APP_FUNCTION_SERVICE`, `android.app.appfunctions.schema` + `android.app.appfunctions.v2` properties, intent filter; `android.app.appfunctions.app_metadata` → `@xml/app_metadata` using `appfn:instructions`).
- Follow the official **quality guidelines** from the start: `main` is what Google reviews.

### 5.4 Gotchas that must be handled
- `isDescribedByKDoc` has no default since 1.0.0-beta01: set it everywhere.
- Kotlin default params don't apply to agent calls; omitted values arrive as null/0/false/empty.
- Default implementation runs on the UI thread: every function is `suspend` and switches dispatcher.
- Map errors to specific `AppFunctionException` subclasses: `AppFunctionElementNotFoundException` (unknown object; message lists what is visible), `AppFunctionInvalidArgumentException` (input that could never work), and `AppFunctionNotSupportedException` for everything that isn't allowed right now: illegal moves, no game, paused, waiting for approval, declined, game over. There is no "wrong state" exception; this is the closest by its documentation.
- Normalise input: trim, lowercase, synonyms from the venue skin.
- `setAppFunctionEnabled` can throw before indexing finishes: retry with backoff. Each call waits up to 3 s for its changes, so the caller sees them at once.
- Gating state persists: on every new game, reset all gated functions to DISABLED and switch to the active game's function set.
- Gating can be bypassed (`cmd app_function set-enabled`): the engine validates every move itself.
- **Android can kill the app between two calls.** The setup, progress, pause and call log are saved after every call and restored by the next process. A saved game is dropped if an app update changed what its seed builds. A pending approval isn't saved: the caller just asks again.
- **No game running or game over:** the nine usual functions stay enabled so callers can find the app, and answer "No game is running…" or "This game is over."

### 5.5 IncomingCallLog, pause, confirmation, labels
- A game is either **Watch** (callers play) or **Play** (a person plays). In a Play game, function calls fail with "The player is playing this game alone.", leave no trace, and the four gated functions stay off. A person's own escape needs no approval.
- A **Race** has two engines, two call logs and one clock. It waits, with the room hidden, until the agent's first call or a tap on "Start now". The four gated functions follow the agent's engine only. After the end, the loser's calls fail with "This race is over. The player got out first."
- **Starting a race approves the agent's escape in it**, because the person would otherwise be asked to approve their own defeat. Home and the waiting screen say so.
- In a race, everything in `GameStatus` but `race` is the person's side. Never hand it to the agent (matters for the demo branch's `StatusProvider`).
- The timer stops during a pause. Calls refused because of a pause or a missing approval are logged as "try later", not as errors.
- `GameSessionRepository.call` plays one move at a time and records timestamp, function, args, result or error, duration, and `AgentLabelProvider.current()`. Feeds trace panels and `RunHistory`; `RunExporter` saves per-run JSON.
- **Pause** (Watch screen): while paused, calls fail fast with "Game paused, try again shortly."
- **ConfirmationGate (two-step, never holds a call open):** callers may time out on long calls (an on-device assistant certainly can), so don't suspend for a human.
  0. An illegal call is rejected by the engine before anyone is asked.
  1. First call to `escape()` / `accuse(x)` → show the confirmation card on the phone and fail immediately with "Waiting for the player to approve this. Call it again in a few seconds."
  2. Player taps **Allow** → the same call (same function and arguments) is approved for 2 minutes; the next call executes. **Keep digging** → the next call fails with "The player declined; keep investigating." and the approval is cleared.
  3. A call with different arguments replaces the pending card.
  The Cold case design already shows this ("The agent must ask again after you decide").
  Revisit in M6: 1.1.0-alpha02 adds `AppFunctionInputRequiredException` (elicitation), which may fit better than a plain failure.
- **Agent label** on `main`: "On-device assistant" (default `AgentLabelProvider`). The demo branch replaces it.

---

## 6. Demo branch: agents via adb (`demo/adb-bridge` only)

Everything in this section lives only on `demo/adb-bridge`.

```
 laptop                                              phone (debug build of demo branch)
 ┌──────────────────────────┐   adb (USB / Wi-Fi)   ┌───────────────────────────────┐
 │ any agent (MCP client or │   cmd app_function    │ Locked In (main code)          │
 │ shell-only)              │ ───────────────────▶  │ + :demo-hooks (debug only)     │
 │  lockedin_bridge         │   am broadcast /      │   BridgeReceiver, StatusProvider│
 │                          │   content query       │   ConnectScreen, label provider│
 └──────────────────────────┘                       └───────────────────────────────┘
```

### 6.1 What adb gives us (verify in D1)
The commands below need API 36.1+. On API 36.0 every `cmd app_function` call answers "No shell command implementation." (seen on a vivo V2403 and an Infinix X6871, 2026-12-22). `execute-app-function` arrived in Android 16 QPR1 and `list-app-functions` in QPR2.
```
adb shell cmd app_function list-app-functions --package <pkg>
adb shell "cmd app_function execute-app-function --package <pkg> \
   --function '<fully.qualified.Class#method>' --parameters '<json>'"
```
Real outputs are kept in `bridge/tests/fixtures/`. Seen on the API 37 emulator (2026-12-23):
- A result is JSON on standard output, exit code 0. Every value is a list, also single ones. `--brief-yaml` is shorter.
- An error is one line on **standard output**, exit code 255: `Error executing app function: …AppFunctionException: <message> (code <number>). See logcat for more details.` 1001 = a missing or wrong parameter, or one the game rejects, 1002 = disabled, 1003 = unknown function or package, 1500 = the app's own "not found", 3501 = not possible right now (locked, paused, waiting for approval, over). An unknown package lists as `{}`.
- The list has a runtime `enabled` value (0 or 1) only for functions whose state was ever set, here the 4 gated ones. The others show just `enabledByDefault`. `is-enabled --package … --function …` answers `true` or `false` for any function.
- A call takes about 1 s. The first one after the device starts took 16 to 26 s, and before that the command answers "User is not unlocked" for a few seconds. `--timeout-duration` is 30 s by default.

**On API 36.0** the bridge asks the debug app to call its own functions through `AppFunctionManager`. Android then sees the app as the caller, not adb. The answers and error codes are the same:
```
adb shell content call --uri content://<pkg>.demo --method list
adb shell "content call --uri content://<pkg>.demo --method execute --arg '<json with function and parameters>'"
```
A room played this way ended in an escape on a vivo V2403 (2026-12-24), at about 1.3 s a call. Other API 36.0 phones are untested.

### 6.2 `:demo-hooks` module (debugImplementation only)
Never declares an AppFunction service: the app's single service is `GameAppFunctionService` in `:app`.
- `BridgeReceiver` — `adb shell am broadcast -n <pkg>/<receiver> -a <action> …`: `HELLO --es agent "<label>"`, `SAY --es text "<…>"` (→ `TraceEvent.Note`), `NEW_GAME --es game … --es venue … --es difficulty … --es seed …`, `PAUSE` / `RESUME`. Calls `GameControl`. Names and texts are cut to a sensible length, and `SAY` is ignored while a person plays alone.
  - `NEW_GAME` starts Watch games only. Starting a race approves the agent's escape, so only the person can do that, on the phone.
  - **Nothing here can approve an `escape` or `accuse`.** That stays a tap on the phone.
- The receiver and the provider require the `DUMP` permission, which the adb shell holds and ordinary apps can't get.
- `StatusProvider` — `adb shell content query --uri content://<pkg>.demo/status` → one row with JSON: active game, seed, room, game over, outcome, score, currently enabled function IDs, last run file. In a race it shows only the agent's side and who won; while a person plays alone, only that they do.
- `BridgeAgentLabelProvider` — replaces the default label with the latest `HELLO`.
- `ConnectScreen` + `HomeExtra` implementation (Connect artboard; Home pill links to it).

### 6.3 `bridge/lockedin_bridge` (Python)
- `adb.py`: device selection (`-s`, `ANDROID_SERIAL`), USB or Wi-Fi (`adb pair`, `adb connect`), quoting (`shlex.quote` for the remote shell), timeouts (40 s, just above the command's own 30 s), retries, output parsing with fixture tests.
- `mcp_server.py` (stdio, any MCP client): at the first tool call, read the client name and send `HELLO` (`--agent-name` overrides). MCP 2026-07-28 has no `initialize` any more, and the first call works with old and new clients. Calls go to the device one at a time. Agent-neutral server instructions: list functions first; only enabled functions work; re-list after unlock/lock; read errors, they contain hints; use `say` to narrate briefly. Tools: `list_app_functions()` (shortened: the raw list is 58 KB), `execute_app_function(function, parameters)` (short or full names), `say(text)`. No game logic, and no access to status, records or solutions.
- `cli.py` — `lockedin list | call | say | hello | new-game | status | replay | bench`.
- `replay.py` — re-executes a recorded run through adb on the same seed (no LLM, no network).
- `bench.py` — `lockedin bench --agent-cmd '<command with {prompt}>' --agent-name … --venue … --difficulty … --seeds 5`: NEW_GAME → run agent → poll status until over/cap → record. Sequential, small batches (subscription limits).

### 6.4 Agents documented and tested
Claude Desktop (live demo), Claude Code (bench + second agent), any other MCP client (same config), shell-only agents (CLI).

---

## 7. UI (main, except Connect)

Design tokens:
- Background `#0E1116`, surface `#161B22`, raised `#1C2128`, trace bg `#0A0D11`, border `#30363D` / `#21262D`
- Text `#E6EDF3`, muted `#8B949E`, body-on-surface `#C9D1D9`
- Roles: human / game action = amber `#F5A524`; agent = cyan `#4CC2FF`; error = `#FF7B72`; success = `#3FB950`
- Venue accents: Lab `#F5A524`, Manor `#C792EA`, Spaceship `#3DDC97`
- Fonts: Space Grotesk, Inter, JetBrains Mono. Touch targets ≥ 44dp.

Wording on `main` is neutral and never mentions adb or a laptop, even where the artboards do: Watch panel "Incoming · <agent label>", Race ticker "Agent · live", Cold case panel "Incoming calls".

Screens on `main`:
1. **Home**: agent status pill (on `main`: "Waiting for an assistant" → "On-device assistant" after the first call; not a link), game, venue, mode, difficulty + seed + shuffle, Start, Tool inspector link, link to past games, `HomeExtra` slot. While a game is running, a card to continue it. A Watch game that something else starts while Home is open opens by itself. Cold case says "Coming later" until M6.
2. **Watch**: header (room, venue, seed, room n of m, timer, score) · room card · incoming calls panel labelled with the agent label (calls, results, notes, unlock/lock banners) · approval card for `escape` · Pause / Restart (asks first) / Tools. The room shows only what the player can know, so nothing is marked "clue found".
3. **Play** (M4) — the Race layout without the agent: tappable room, card for the selected thing, keypad, riddle, hint. While paused, the room is hidden.
   **Race** (M5): the Play screen plus progress bars (You / Agent, in hint steps) and a live agent ticker. The ticker hides codes, riddle answers, settings, results, notes and the arguments of failed calls; the replay shows everything afterwards.
4. **Tool inspector**: live list (13 escape / 6 case), enabled / just unlocked / disabled.
5. **Cold case**: suspects, evidence, incoming calls, confirmation card (two-step, 5.5).
6. **Results** (moments are picked by fixed rules, no AI; "Replay the trace" steps through the recorded calls; a race adds both sides and a link to the other side's run) and **History** (one record per side of a race; losing counts as not won).

Demo branch adds: **Connect** screen, the pill becomes "● <agent> via adb" linking to Connect, an "Agent" button on Watch. Connect differs from its artboard:
- The commands are the bridge's real ones: `lockedin list`, `lockedin mcp-config`, `lockedin call inspect target=desk`. An MCP client starts the bridge itself.
- There is no ping. Bridge shows when it was last heard, by a command or a function call. After 2 minutes of silence, Bridge, Agent and the Home pill turn grey.
- The button says "Back", because the screen also opens from Home, without a game.

---

## 8. Phases

### Main track (branch `main`)

**M0 — project setup**
- Create the project from scratch to match section 1, split into `:app`, `:core`, `:game` (0.1). Record the AGP / Kotlin / KSP / Hilt versions that work together. Add a temporary `ping(): String` AppFunction in `app/src/debug` only.
- ✅ Builds. Verify `ping` manually (README steps: the adb `list-app-functions` / `execute-app-function` commands typed by hand on API 36.1+, Google's AppFunctions testing agent app, or the app calling its own function through `AppFunctionManager`). No scripts committed. `scripts/check_main_clean.sh` exists and passes.

**M1 — escape engine + curated room**
- ✅ JVM tests for the classic lab: happy path, wrong code length, unknown object, wrong item, riddle synonyms, scoring, reset.

**M2 — escape generator + solver**
- ✅ 1,000 seeds per venue × difficulty generate, pass the solver, no shortcuts, < 200 ms each. Same seed ⇒ identical game; ≥ 95% distinct games (puzzles, codes, items and placement together; Easy has too few puzzle orders to count those alone). `:game:printRoom` prints walkthroughs.

**M3 — AppFunctions layer**
- **First delete the `ping` service** (`app/src/debug`), before adding any game function, so there is never more than one service.
- `GameAppFunctionService` with the 13 escape tools, per-game function sets, DTOs, exception mapping, FunctionGate, reset, app_metadata, IncomingCallLog, pause, ConfirmationGate, extension points from 0.1.
- Saved game, so a game survives Android closing the app. A plain temporary control screen (start, pause, approve, list of calls) until M4.
- ✅ `appfunctions-testing` (Robolectric) tests cover each function, error mapping, pause, approval, restoring, and illegal moves rejected by the engine while their function is enabled. That library ignores whether a function is enabled, so a few tests on a real device or emulator cover Android's own gating and a full playthrough. Manual check with the testing agent app. Cleanliness check passes.
- ➜ **Create `demo/adb-bridge` from `main` here.**

**M4 — touch UI**
- Home (with the `HomeExtra` slot), Watch, Play, Tool inspector, Results, Replay, History (reads the saved run files). Replaces the temporary `ui/control` screen.
- ✅ A human finishes an easy room by tapping; calls from outside the app appear live in Watch.

**M5 — race mode**
- Adds a Race card to Home (Watch / Race / Play) and reuses the Play layout.
- ✅ Human and an agent session play the same seed without sharing state (agent side verified on the demo branch after merge).

**M6 — cold cases**
- CaseGenerator, CaseValidator, CaseEngine, 6 tools (added to `GameAppFunctionService`), Ashford case, confirmation for `accuse`. Optionally the 1.1.0 alphas: `@AppFunctionBehaviorHints` on `accuse` and `escape`, and the input-required exception for confirmation.
- ✅ 1,000 seeds per difficulty uniquely solvable; culprit roughly uniform.

**M7 — release hardening for validation**
- R8/minify on, release signing config (keystore outside the repo), quality-guidelines review of every function and KDoc, `app_metadata` instructions, merged-manifest audit, cleanliness check in CI, README for reviewers.
- ✅ Signed release bundle builds; cleanliness check passes; tag `validation-v1`.

**Track G — Gemini on the phone (optional, after M7, depends on Google)**
1. Tharun applies for the **Connected Apps Platform developer preview** (start now; acceptance not guaranteed). A **Google Play Console developer account** is needed for the testing track, and the package name must be one you're happy to keep on Play.
2. If accepted: create an **Android MCP connected app** in Google Connected Console, upload the `validation-vN` bundle to a Play testing track, add the same testers to both. Until published, only listed testers can use it, and only with the submitted bundle version.
3. Tune `appfn:instructions` and KDoc for an assistant caller. Do not fork functions for Gemini.
- ✅ Gemini on the tester phone lists and calls Locked In functions, calls appear on the phone labelled "On-device assistant", Gemini escapes the classic lab at least once.

### Demo track (branch `demo/adb-bridge`)

Each D-phase starts by merging the latest `main`.

**D1 — adb reality check + demo hooks**
- `:demo-hooks` module (BridgeReceiver, StatusProvider, BridgeAgentLabelProvider), adb fixtures, `scripts/adb_playthrough.sh <seed>` (plays a seed end-to-end with raw adb using the solver's solution, and waits for a tap on Allow; an emulator-only option taps it for unattended checks).
- ✅ Fixtures captured; playthrough passes; gating and confirmation correct via adb; status JSON correct throughout.

**D2 — bridge**
- `adb.py`, `mcp_server.py`, `cli.py`, `replay.py`, fixture tests.
- ✅ Claude Desktop escapes the classic lab ≥ 4/5 and fresh medium seeds ≥ 3/5; phone shows "Claude Desktop" and narration. Claude Code completes a run via the same bridge. A shell-only run via the CLI works. Replay works with the laptop offline.

**D3 — Connect screen and demo UI**
- ConnectScreen, `HomeExtra` pill/link, Watch "Agent" button. A game started over adb opens by itself if Home is showing (on `main`).
- ✅ Matches the Connect artboard, apart from the differences in §7; shows phone / bridge / agent status live.

**D4 — bench + per-agent history**
- ✅ Bench runs 5 medium seeds with Claude Code unattended; results appear in History.

**D5 — demo prep** (after M6 is merged in)
- Cold case via adb, `DEMO.md` (talk script + checklist: curated seeds rehearsed, recorded runs saved for replay, subscription usage checked, USB and Wi-Fi adb both tested).
- ✅ Full talk rehearsed end to end on the demo build.

**Stretch (demo branch unless noted)**
- Two different agents on the same seed, side by side.
- Flavour rewriting of descriptions by an agent through the bridge, with a validator that every clue token survives.
- Room editor / import room JSON (could go to `main` if it has no adb dependency).
- Runtime-registered functions via the experimental `@AppFunctionSignature` (`main`, if it passes the quality guidelines).

---

## 9. Demo script (6–7 minutes, demo-branch build)

1. 30s — AppFunctions = "MCP tools, but on the phone". Show the Tool inspector.
2. 30s — Google's **AppFunctions testing agent** app lists and runs a Locked In function on the phone. No laptop, no LLM.
3. 30s — Terminal: `adb shell cmd app_function list-app-functions`, then one raw `execute-app-function`.
4. 30s — **Who can call AppFunctions?** slide (9.1). The annotations make the app an MCP server that only speaks Android; the bridge is a small adapter from MCP to adb. Mention the two branches: the build sent to Google contains none of this.
5. 15s — Connect screen.
6. 2m — Claude Desktop on the curated classic lab: crowbar → ElementNotFound recovery; 3-digit code → InvalidArgument recovery; door unlock → "+2 tools" → re-list.
7. 1m — **Audience calls out a seed**, medium. Show bench win rates in History.
8. 1m — Race: volunteer vs the agent on one seed.
9. 30s — Cold case, random culprit; `accuse` needs the player to tap Allow on the phone, then the agent asks again.
10. 30s — Takeaways: KDoc is the prompt; errors are feedback; gating shapes behaviour; keep tools static, vary content; human confirmation for final actions; adb is a developer path, production callers are authorised assistants.

Optional, only if Track G succeeded: 30s — the same seed played by **Gemini on the phone** using the `validation` build. "No code changed. Same annotations."

Backup: `lockedin replay` of a recorded run on the same seed.

### 9.1 Slide: who can call AppFunctions (as of Dec 2026)

| Caller | Can it call Locked In? | Why |
|---|---|---|
| Locked In itself | Yes | An app can always call its own functions |
| Gemini (system assistant) | Only via the Connected Apps preview | Holds the permission, but only uses apps registered and approved through the preview |
| Perplexity, the Claude app, other Play Store assistants | No | `EXECUTE_APP_FUNCTIONS` is granted only to preinstalled/system apps in the assistant role, even if set as default assistant |
| Google's AppFunctions testing agent | Yes (developer tool) | Built for verifying integrations on device |
| Any agent on a laptop via adb | Yes, on a dev device | Developer/testing path; this demo's main route |
| Future "qualified" assistants | Coming | Newer Android source makes the permission normal-level plus a device allowlist and per-user approval |

Takeaway: build the functions once; who may call them is Android's policy, not your code.

---

## 10. Risks

| Risk | Mitigation |
|---|---|
| Demo code leaks into `main` | One-way merges, `:demo-hooks` module only on the demo branch, cleanliness check on every `main` commit and in CI |
| Merge conflicts main → demo | Extension points (0.1) keep the demo diff additive; merge often |
| AppFunctions API names differ from this plan | Verify in M0/M3 against reference and samples |
| `cmd app_function` output/flags differ from docs | D1 fixtures and parser tests |
| adb execution blocked on some builds | Demo uses a debug build on a dev device; confirm in D1 |
| Demo phone is on API 36.0, so adb can't reach AppFunctions | The app calls its own functions when adb asks (§6.1); if a phone doesn't allow that, use an API 37 emulator |
| Quoting bugs (JSON through `adb shell`) | Single quoting helper + tests |
| Long-held calls time out (adb or an on-device assistant) | Two-step ConfirmationGate never holds a call open |
| AGP 9.x + KSP + Hilt compatibility | Check versions together in M0; pin a known-good set and record it in README |
| Hilt injection into the KSP-generated service | `ping` uses an injected class in M0; confirm again in M3; fallback to `EntryPointAccessors` |
| A second AppFunction service breaks Android 16 | Single `GameAppFunctionService`; cleanliness check allows at most one |
| Gating bypassed with `set-enabled` | Engine validates every move |
| Hilt duplicate bindings when the demo branch adds hooks | Optional bindings + multibindings on `main` (0.1) |
| Subscription limits during rehearsal/bench | Small bench sizes; bench days before; replay fallback |
| Unfair generated rooms/cases | Solver/validator, shortcut check, hand-play 20 seeds per venue |
| Connected Apps preview not accepted | Track G optional; demo unaffected |
| Testing agent app unavailable or changed | Skip talk step 2; raw adb makes the same point |

---

## 11. Decisions log
- No LLM in the app; external agents only (2026-12-10).
- Content generated per seed; tools static (2026-12-09).
- Bridge exposes generic list/execute tools, so discovery and re-discovery are visible.
- Phone assistants other than Gemini cannot call third-party AppFunctions today; Gemini only via the Connected Apps preview (Track G, optional).
- Project created from scratch in M0; package `com.tharunsaiputta.lockedin` (2026-12-22, replaces "start from Tharun's own project").
- One AppFunction service for both games; the active game selects the enabled set (2026-12-22).
- The engine is authoritative; gating is only a discovery hint (2026-12-22).
- Scoring: wrong-length codes are free, wrong codes and riddle answers −5, unlimited riddle attempts (2026-12-22).
- Gradle runs on Android Studio's JDK 21 (2026-12-22).
- API 36.0 devices are fine for `main`; the demo branch needs API 36.1+ and uses an API 37 emulator (2026-12-22; the demo branch now also runs on API 36.0, see D2).
- **Two branches**: `main` stays clean and shareable for Google validation; all adb/bridge/demo code lives on `demo/adb-bridge`, merged one way from `main` (2026-12-10).

- M2: riddle terminal switched off until the last lock is solved; venues in `:game` resources, read with `kotlinx.serialization`; `printRoom` is a Gradle task (2026-12-23).
- M3: `AppFunctionNotSupportedException` for "not now"; `moveTo` returns `ActionResult`; the game is saved after every call; `HomeExtras` and `RunHistory` move to M4; tests split between Robolectric and a device (2026-12-23).
- M4: a Play mode for one person, which Race builds on; no Room database, History reads the run files; the engine offers a read-only `board()` for the screen (2026-12-23).
- M5: a race waits for the agent's first call, needs no approval for the agent's escape, and leaves one record per side; the ticker shows nothing that would give an answer away (2026-12-23).
- D1: the demo hooks answer only to adb and can neither approve a final action nor start a race (2026-12-23).
- D2: on API 36.0 the app calls its own functions when adb asks it to; tried on a real phone (2026-12-24).

## 12. References (check before coding)

- AppFunctions overview: https://developer.android.com/ai/appfunctions
- Implementation guide + verification: https://developer.android.com/ai/appfunctions/add-appfunctions
- Quality guidelines: https://developer.android.com/ai/appfunctions/quality-guidelines
- Release notes / dependencies: https://developer.android.com/jetpack/androidx/releases/appfunctions
- `AppFunctionManager`: https://developer.android.com/reference/androidx/appfunctions/AppFunctionManager
- Samples: https://github.com/android/appfunctions
- Agent skill (adb debugging commands): https://github.com/android/skills/tree/main/device-ai/appfunctions
- Connected Apps (Gemini) setup: https://developer.android.com/ai/appfunctions/create-manage-connected-apps
- Android automation controls for assistants: https://support.google.com/android/answer/18921033
- Model Context Protocol (spec + Python SDK): https://modelcontextprotocol.io
