# Approved screens

Two screenshots show all 7 screens (390×844 phone frames):

- `screens-1-home-watch-race-tools.png` — 1 Home, 2 Watch, 3 Race, 4 Tool inspector
- `screens-2-coldcase-results-connect.png` — 5 Cold case, 6 Results, 7 Connect (**demo branch only**)

`source/*.dc.html` are the original artboard files from the design tool. They use a custom runtime and won't render standalone: read them only for exact spacing, sizes, colours and copy. Build the real UI in Jetpack Compose.

## How to use these
- Match layout, hierarchy, colours, type and copy. Pixel-perfect isn't required; the structure and feel are.
- Design tokens are in `plan.md` §7. Fonts: Space Grotesk (headings), Inter (body), JetBrains Mono (tool calls, seeds, timers).
- Values on screen (seed `#4F2A`, times, scores, the trace lines) are sample data. Real values come from the engine.
- Where a screen and `plan.md` disagree, **`plan.md` wins**. Known differences:
  - Home pill on `main` says "Waiting for an assistant" / "On-device assistant" and isn't a link. "● Claude Desktop via adb" + link to Connect is demo-branch only.
  - Watch's "Agent" button is demo-branch only. On `main` the buttons are Pause / Restart / Tools.
  - Home has a third mode, Play (one person), and Cold case says "Coming later" until M6.
  - Nothing in a room is marked "clue found": that would give clues away.
  - Riddles have unlimited tries, not three.
  - The race ticker hides codes and answers, and a race needs no approval for the agent's escape.
  - Room grids show 6 objects; real rooms are generated and can have more or fewer.
  - Tool inspector shows the escape room's 13 tools; in a cold case it shows the 6 case tools.
