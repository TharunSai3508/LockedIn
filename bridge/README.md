# Locked In bridge

Lets an agent on your computer play Locked In on an Android device. The agent calls the app's own functions over adb and you watch on the device. The bridge knows nothing about the puzzles.

## What you need

- A computer with Python 3.11 or newer and [adb](https://developer.android.com/tools/releases/platform-tools)
- An Android 16 or 17 device with USB debugging on, or an emulator (API 37, Google APIs)
- The app's debug build, `app-debug.apk`
- An agent: Claude Code, Claude Desktop, any other MCP client, or any agent that can use a terminal

## Set up

Do this in the folder with the two files you were given, on Windows:

```
adb install app-debug.apk
py -m venv lockedin-env
lockedin-env\Scripts\python -m pip install lockedin_bridge-0.2.0-py3-none-any.whl
lockedin-env\Scripts\lockedin list
```

On a Mac or Linux:

```
adb install app-debug.apk
python3 -m venv lockedin-env
lockedin-env/bin/python -m pip install lockedin_bridge-0.2.0-py3-none-any.whl
lockedin-env/bin/lockedin list
```

The last command must show 13 functions. If it finds none, wait a few seconds: Android has to index a new app first.

Then ask for the lines that connect your agent, and follow them:

```
lockedin-env\Scripts\lockedin mcp-config
```

## Play

1. On the device, choose **Watch** and **Easy** and tap **Start**. Keep the screen on and the app open.
2. Tell the agent: *Play Locked In on the connected Android device until you escape.* In Claude Code, do this in an empty folder.
3. When it wants to escape, a card appears on the device. Tap **Allow**.

To see whether the bridge and the agent have been in touch, tap **Agent** during the game, or the label at the top of Home.

For a race, choose **Race** instead. It begins with the agent's first call. The agent then escapes without asking.

## Agents with only a terminal

Give them these commands:

```
lockedin hello "My agent"
lockedin list
lockedin call lookAround
lockedin call useItem item="small key" target="desk drawer"
lockedin say "The key fits."
```

`call` prints the result as JSON. If the call fails, it prints the reason and ends with exit code 1.

## More commands

| Command | What it does |
|---|---|
| `lockedin new-game 4F2A manor medium` | Starts a room, or the classic lab with `classic`. It opens by itself if Home is showing. Otherwise tap **Continue** on Home |
| `lockedin status` | The state of the game. In a race it never shows the person's side |
| `lockedin replay` | Plays the last game again without an agent. `--fast` skips the pauses |
| `lockedin replay last --save run.json` | Saves the last game. Play it later with `lockedin replay run.json` |

Records and `new-game` can give an agent an unfair advantage. The MCP server doesn't offer them.

## If something goes wrong

| Problem | What to do |
|---|---|
| "More than one device is connected" | Unplug one, or set `ANDROID_SERIAL`. For an MCP client: `lockedin -s <serial> mcp-config` |
| "User is not unlocked", or a slow first call | The device has just started. The first call can take 30 seconds |
| "No game is running" | Start one on the device |
| Claude Desktop shows no tools | Quit it completely, also in the tray or menu bar, and start it again |

**Android 16 without a feature update (API 36.0)** has no adb command for calling app functions. There the app calls its own functions when adb asks it to. Android then sees the app as the caller, not adb. This needs the debug build. Check yours with `adb shell getprop ro.build.version.sdk_full`.

## Tests

From the repository, with the bridge installed: `python -m unittest discover -s bridge/tests`. They need no device.
