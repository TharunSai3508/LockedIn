"""Talks to the app on the device through adb. Knows nothing about the game's rules."""

from __future__ import annotations

import json
import os
import re
import shlex
import shutil
import subprocess
import time
from collections.abc import Callable
from dataclasses import dataclass
from functools import cached_property
from pathlib import Path

APP = "com.tharunsaiputta.lockedin"
SERVICE = f"{APP}.appfunctions.BaseGameAppFunctionService"

# Just above the 30 s after which the device's own command gives up.
TIMEOUT_SECONDS = 40
# How long a device that has just started may keep refusing calls.
UNLOCK_SECONDS = 60

DISABLED = 1002
NOT_NOW = 3501


class AdbError(Exception):
    """The device couldn't be reached or gave no sensible answer."""


class CallFailed(Exception):
    """The app or Android refused a call. The message is meant for whoever made it."""

    def __init__(self, message: str, code: int | None = None):
        super().__init__(message)
        self.code = code


@dataclass(frozen=True)
class Function:
    id: str
    description: str
    parameters: dict[str, str]
    """The description of each parameter, by name. All of them are texts."""
    enabled: bool

    @property
    def name(self) -> str:
        return self.id.rpartition("#")[2]


# --- Reading what adb prints -------------------------------------------------------------------------------------------


def parse_result(output: str) -> object:
    """Reads the answer of execute-app-function. Raises CallFailed if it is an error."""
    text = output.strip()
    if text.startswith("{"):
        return _simplify(_json(text)).get("androidAppfunctionsReturnValue")
    # Only an answer that says so is a failed call. Anything else is trouble with adb.
    error = re.match(
        r"Error executing app function: (?:[\w.]+Exception: )?(.*?)(?: \(code (\d+)\)\. See logcat for more details\.)?$",
        text,
        re.DOTALL,
    )
    if error:
        raise CallFailed(error[1].strip(), int(error[2]) if error[2] else None)
    exception = re.match(r"Exception: (?:[\w.]+: )?(.*)", text, re.DOTALL)
    if exception:
        raise CallFailed(exception[1].strip())
    raise AdbError(text or "The device gave no answer.")


def parse_own_result(output: str) -> object:
    """Reads the same answer when the app itself made the call."""
    answer = parse_bundle(output)
    if "errorCode" in answer:
        raise CallFailed(answer["errorMessage"], answer["errorCode"])
    return _simplify(answer).get("androidAppfunctionsReturnValue")


def parse_functions(output: str) -> list[Function]:
    """Reads the answer of list-app-functions."""
    functions = []
    for entry in _json(output).get(APP, []):
        static = _simplify(entry.get(f"AppFunctionStaticMetadata-{APP}", {}))
        # Android lists the app's shared types here too. They have no function id.
        if "functionId" not in static:
            continue
        # The state is only there if it was ever changed.
        runtime = _simplify(entry.get(f"AppFunctionRuntimeMetadata-{APP}", {}))
        state = runtime.get(f"AppFunctionRuntimeMetadata-{APP}", runtime).get("enabled")
        functions.append(
            Function(
                id=static["functionId"],
                description=_one_line(static.get("description", "")),
                parameters={p["name"]: _one_line(p.get("description", "")) for p in _as_list(static.get("parameters"))},
                enabled=bool(static.get("enabledByDefault", True) if state is None else state),
            )
        )
    return sorted(functions, key=lambda function: function.name)


def parse_own_functions(output: str) -> list[Function]:
    """Reads the same list when the app itself gave it."""
    functions = [
        Function(
            id=entry["id"],
            description=_one_line(entry["description"]),
            parameters={p["name"]: _one_line(p["description"]) for p in entry["parameters"]},
            enabled=entry["enabled"],
        )
        for entry in parse_bundle(output)
    ]
    return sorted(functions, key=lambda function: function.name)


def parse_bundle(output: str):
    """Reads the JSON out of what `content call` prints."""
    text = output.strip()
    prefix, suffix = "Result: Bundle[{json=", "}]"
    if not (text.startswith(prefix) and text.endswith(suffix)):
        raise AdbError(text or "The device gave no answer.")
    return _json(text[len(prefix) : -len(suffix)])


def parse_status(output: str) -> dict:
    prefix, text = "Row: 0 json=", output.strip()
    if not text.startswith(prefix):
        raise AdbError(text or "The device gave no answer.")
    return _json(text[len(prefix) :])


def parse_hook(output: str) -> str:
    """Reads the answer of `am broadcast`. Raises CallFailed if the hook refused."""
    done = re.search(r'Broadcast completed: result=(-?\d+)(?:, data="(.*)")?', output, re.DOTALL)
    if not done:
        raise AdbError(output.strip() or "The device gave no answer.")
    if done[1] != "-1":
        raise CallFailed(done[2] or "This build of the app has no demo hooks.")
    return done[2] or ""


def parse_devices(output: str) -> dict[str, str]:
    """The state of each connected device, by serial number."""
    lines = (line.split("\t") for line in output.splitlines()[1:])
    return {line[0]: line[1].strip() for line in lines if len(line) == 2}


def _json(text: str):
    try:
        return json.loads(text)
    except json.JSONDecodeError as error:
        raise AdbError(f"Can't read the device's answer: {text[:200]}") from error


def _simplify(value):
    """Unpacks lists of one: Android prints every value as a list."""
    if isinstance(value, dict):
        return {key: _simplify(item) for key, item in value.items()}
    if isinstance(value, list):
        return _simplify(value[0]) if len(value) == 1 else [_simplify(item) for item in value]
    return value


def _as_list(value) -> list:
    return value if isinstance(value, list) else [] if value is None else [value]


def _one_line(text: str) -> str:
    return " ".join(text.split())


# --- The device --------------------------------------------------------------------------------------------------------


def find_adb() -> str:
    name = "adb.exe" if os.name == "nt" else "adb"
    roots = [os.environ.get("ANDROID_HOME"), os.environ.get("ANDROID_SDK_ROOT")]
    if os.environ.get("LOCALAPPDATA"):
        roots.append(os.path.join(os.environ["LOCALAPPDATA"], "Android", "Sdk"))
    roots += [Path.home() / "Library/Android/sdk", Path.home() / "Android/Sdk"]
    found = shutil.which("adb") or next(
        (str(path) for root in roots if root and (path := Path(root, "platform-tools", name)).is_file()), None
    )
    if not found:
        raise AdbError("adb not found. Install Android's platform-tools and add them to PATH, or set ANDROID_HOME.")
    return found


def run_adb(*arguments: str) -> str:
    """Runs adb and returns everything it prints. Input is closed, because adb would swallow the caller's."""
    try:
        done = subprocess.run(
            [find_adb(), *arguments],
            stdin=subprocess.DEVNULL,
            stdout=subprocess.PIPE,
            stderr=subprocess.STDOUT,
            timeout=TIMEOUT_SECONDS,
        )
    except subprocess.TimeoutExpired as error:
        raise AdbError(
            f"No answer within {TIMEOUT_SECONDS} seconds. The call may still have gone through, so check before repeating it."
        ) from error
    return done.stdout.decode("utf-8", errors="replace").replace("\r\n", "\n")


class Device:
    """One device with the app on it.

    Calls go through the device's own `cmd app_function`, or through the app where that doesn't exist (API 36.0). Then
    Android sees the app as the caller, and only a debug build of the demo branch can do it.
    """

    def __init__(self, serial: str | None = None, run: Callable[..., str] = run_adb):
        self._run = run
        self._serial = serial or os.environ.get("ANDROID_SERIAL")

    @cached_property
    def serial(self) -> str:
        devices = parse_devices(self._run("devices"))
        if self._serial:
            state = devices.get(self._serial)
            if state is None:
                raise AdbError(f"{self._serial} isn't connected. Connected: {', '.join(devices) or 'nothing'}.")
            chosen = self._serial
        elif len(devices) == 1:
            chosen, state = next(iter(devices.items()))
        elif devices:
            raise AdbError(f"More than one device is connected. Set ANDROID_SERIAL to one of: {', '.join(devices)}.")
        else:
            raise AdbError("No device is connected. Plug it in and turn on USB debugging.")
        if state == "unauthorized":
            raise AdbError(f"{chosen} hasn't allowed this computer yet. Unlock it and accept the USB debugging prompt.")
        if state != "device":
            raise AdbError(f"{chosen} is {state}.")
        return chosen

    def shell(self, command: str) -> str:
        return self._run("-s", self.serial, "shell", command)

    @cached_property
    def has_function_command(self) -> bool:
        """False on API 36.0."""
        return "execute-app-function" in self.shell("cmd app_function help")

    def functions(self) -> list[Function]:
        if self.has_function_command:
            functions = parse_functions(self.shell(f"cmd app_function list-app-functions --package {APP}"))
        else:
            functions = parse_own_functions(self._own("list"))
        if not functions:
            raise AdbError("No functions found. Is Locked In installed? Right after installing it, wait a few seconds.")
        return functions

    def execute(self, function: str, parameters: dict[str, str] | None = None) -> object:
        """Calls a function by its short name or its full id. Never repeats a call that may have gone through."""
        function_id = function if "#" in function else f"{SERVICE}#{function}"
        if not self.has_function_command:
            call = json.dumps({"function": function_id, "parameters": parameters or {}}, ensure_ascii=False)
            return parse_own_result(self._own("execute", call))
        command = (
            f"cmd app_function execute-app-function --package {APP} --function {shlex.quote(function_id)} "
            f"--parameters {shlex.quote(json.dumps(parameters or {}, ensure_ascii=False))}"
        )
        deadline = time.monotonic() + UNLOCK_SECONDS
        while True:
            output = self.shell(command)
            # Right after the device starts. The call wasn't even tried, so it is safe to repeat.
            if "User is not unlocked" not in output or time.monotonic() > deadline:
                return parse_result(output)
            time.sleep(2)

    def hook(self, action: str, **extras: str | None) -> str:
        """Sends a command to the demo hooks and returns their answer."""
        given = "".join(f" --es {name} {shlex.quote(value)}" for name, value in extras.items() if value is not None)
        return parse_hook(
            self.shell(f"am broadcast --include-stopped-packages -n {APP}/.demo.BridgeReceiver -a {action}{given}")
        )

    def status(self) -> dict:
        return parse_status(self.shell(f"content query --uri content://{APP}.demo/status"))

    def _own(self, method: str, argument: str | None = None) -> str:
        given = "" if argument is None else f" --arg {shlex.quote(argument)}"
        output = self.shell(f"content call --uri content://{APP}.demo --method {method}{given}")
        if "Could not find provider" in output:
            raise AdbError(
                "This Android version (API 36.0) can't call functions over adb by itself, and this build of the app "
                "can't help. Install a debug build of the demo branch."
            )
        return output
