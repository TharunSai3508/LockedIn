# Prompts for Claude Code

## 0. One-time setup (in a terminal, before starting Claude Code)
```bash
# in your Android Studio project root, on main
git init && git add -A && git commit -m "Empty Android Studio project"   # skip git init if already a repo
# copy the kit in: CLAUDE.md, plan.md, docs/
git add -A && git commit -m "Add plan, CLAUDE.md and approved designs"
```
Optional: install Google's official AppFunctions agent skill so Claude Code knows the current APIs and adb commands:
```bash
tmp=$(mktemp -d) && git clone --depth 1 https://github.com/android/skills.git "$tmp" \
  && mkdir -p ~/.claude/skills && cp -R "$tmp/device-ai/appfunctions" ~/.claude/skills/appfunctions && rm -rf "$tmp"
```

## 1. First message (M0)
```
Read CLAUDE.md, plan.md (all of it) and docs/design/README.md, and look at both screenshots in docs/design.

We are on branch main. Do phase M0 only.

Before changing anything:
1. Inspect this Android Studio project and tell me what's there (package name, modules, AGP, Kotlin, Gradle, compileSdk/minSdk, Compose, Hilt).
2. List every change M0 needs, including the :app / :core / :game split and a version set for AGP, Kotlin, KSP and Hilt that works together.
3. List anything in plan.md you think is wrong, risky or unclear.

Then wait for my go before editing.
```

## 2. Starting any later phase on main
```
Phase M<N>. Branch: main. Re-read the M<N> section and anything it references in plan.md.
Restate the goal and acceptance criteria, list the files you'll create or change, and flag concerns. Wait for my go.
When done: run the tests, run scripts/check_main_clean.sh, show me how to verify by hand, and stop.
```

## 3. Creating the demo branch (right after M3 is accepted)
```
M3 is done and committed on main. Create branch demo/adb-bridge from main.
Then start D1: restate the goal, list files, flag concerns, and wait for my go.
Remember: merge only main → demo/adb-bridge, never the other way.
```

## 4. Starting any D-phase
```
Phase D<N>. Switch to demo/adb-bridge and merge the latest main into it first (tell me about any conflicts).
Re-read D<N> in plan.md, restate the goal, list files, flag concerns, wait for my go.
```

## 5. When a main fix is needed during demo work
```
Stop. This fix belongs on main. Switch to main, make the fix with a test, run check_main_clean.sh, commit.
Then switch back to demo/adb-bridge, merge main, and continue D<N>.
```

## 6. End-of-phase review (use before you say "accepted")
```
Review what you built in this phase against its acceptance criteria in plan.md, one by one, with evidence (test names, commands, output).
List anything not done, any shortcut you took, and anything you changed from the plan.
```

## Tips
- Use plan mode (Shift+Tab) for the "list changes, wait for go" step.
- Keep each phase in its own conversation if context gets long; CLAUDE.md and plan.md carry the context.
- If Claude Code finds the real AppFunctions API or adb output differs from plan.md, have it update plan.md in the same commit so the next phase reads the truth.
