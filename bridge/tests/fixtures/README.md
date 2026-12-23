# Real adb outputs

Captured on 2026-12-23 from an API 37 emulator with a debug build of this branch, in the classic lab. Byte for byte, for the bridge's parser tests.

`index.tsv` lists each file with its exit code and the command that was run on the device (`adb shell "<command>"`).

| Code in an error | Meaning |
|---|---|
| 1001 | Invalid argument: a missing or wrong parameter, or one that the game rejects |
| 1002 | The function is disabled |
| 1003 | No such function or package |
| 1500 | The game doesn't know that object or item |
| 3501 | Not possible right now: locked, paused, waiting for approval or over. The message says which |

- Errors are printed to standard output, with exit code 255. Broken JSON gives a plain `Exception: …` line without a code.
- Right after the device starts, every call answers `Exception: java.lang.IllegalArgumentException: User is not unlocked` for a few seconds (seen, not captured here).
- `am broadcast` always exits with 0. The hook worked if it says `result=-1`; with `result=0` the data is the reason.
