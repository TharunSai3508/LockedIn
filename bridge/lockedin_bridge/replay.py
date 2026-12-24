"""Plays a recorded game again on the device, with no agent and no internet, and checks that it goes the same way."""

from __future__ import annotations

import json
import time
from collections.abc import Callable
from pathlib import Path

from lockedin_bridge.adb import APP, NOT_NOW, AdbError, CallFailed, Device

APPROVAL_SECONDS = 90
# Long silences in a recording are cut to this.
LONGEST_PAUSE = 3.0


def load(device: Device, source: str) -> dict:
    """Reads a record from a file on this computer, or from the device: by its name there, or "last"."""
    path = Path(source)
    if path.is_file():
        text = path.read_text(encoding="utf-8")
    else:
        names = [n for n in device.shell(f"run-as {APP} ls files/runs").split() if n.startswith("run-")]
        # The person's own side of a race isn't something an agent played.
        name = max((n for n in names if "person" not in n), default=None) if source == "last" else source
        if name not in names:
            raise AdbError(f"No such record: {source}. On the device: {', '.join(sorted(names)[-5:]) or 'none'}.")
        text = device.shell(f"run-as {APP} cat files/runs/{name}")
    try:
        record = json.loads(text)
        record["setup"], record["events"], record["agentLabel"]
    except (json.JSONDecodeError, KeyError, TypeError) as error:
        raise AdbError(f"{source} isn't a readable record.") from error
    return record


def start_game(device: Device, setup: dict) -> None:
    if setup["type"] == "classic_lab":
        device.hook("NEW_GAME", game="classic_lab")
    else:
        device.hook(
            "NEW_GAME", seed=f"{setup['seed']:04X}", venue=setup["venueId"], difficulty=setup["difficulty"].lower()
        )


def replay(
    device: Device, record: dict, fast: bool = False, tell: Callable[[str], None] = print, sleep=time.sleep
) -> bool:
    """Returns whether every call had the same outcome as in the recording."""
    device.hook("HELLO", agent=f"{record['agentLabel']} (replay)")
    start_game(device, record["setup"])
    same = True
    previous = None
    for event in record["events"]:
        outcome = event.get("outcome", {})
        # Pauses and approvals depend on the person, not on the game.
        if outcome.get("reason") == "TRY_LATER":
            continue
        if previous is not None and not fast:
            sleep(min(max((event["timeMillis"] - previous) / 1000, 0), LONGEST_PAUSE))
        previous = event["timeMillis"]
        if event["type"] == "note":
            device.hook("SAY", text=event["text"])
            tell(f'      "{event["text"]}"')
            continue
        name, arguments = event["function"], event["arguments"]
        expected = outcome["message"]
        actual = _call(device, name, arguments, tell, sleep)
        call = f"{name}({', '.join(json.dumps(a, ensure_ascii=False) for a in arguments.values())})"
        if actual == expected:
            tell(f"same  {call}")
        else:
            same = False
            tell(f"DIFF  {call}\n      recorded: {expected}\n      now:      {actual}")
    return same


def _call(device: Device, name: str, arguments: dict, tell: Callable[[str], None], sleep) -> str:
    deadline = time.monotonic() + APPROVAL_SECONDS
    asked = False
    while True:
        try:
            return told(name, device.execute(name, arguments))
        except CallFailed as error:
            is_waiting = error.code == NOT_NOW and "Waiting for the player" in str(error)
            if not is_waiting or time.monotonic() > deadline:
                return str(error)
            if not asked:
                tell(f"...   {name}: open the game on the device and tap Allow")
                asked = True
            sleep(2)


def told(name: str, result) -> str:
    """The part of a result that the app keeps in its records."""
    if name == "getInventory":
        items = result if isinstance(result, list) else [result]
        return ", ".join(item["name"] for item in items) or "Nothing"
    if name == "lookAround":
        return f"{result['name']}. {result['description']}"
    return next(str(result[key]) for key in ("message", "text", "description") if key in result)
