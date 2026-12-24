"""The `lockedin` command, for people and for agents that only have a terminal."""

from __future__ import annotations

import argparse
import json
import sys
from pathlib import Path

from lockedin_bridge import replay
from lockedin_bridge.adb import AdbError, CallFailed, Device


def main(arguments: list[str] | None = None) -> None:
    # Windows would otherwise use an old code page when the output goes to another program.
    for stream in (sys.stdout, sys.stderr):
        stream.reconfigure(encoding="utf-8")
    options = _parser().parse_args(arguments)
    try:
        sys.exit(options.run(Device(options.serial), options))
    except (CallFailed, AdbError) as error:
        print(error, file=sys.stderr)
        sys.exit(1)
    except KeyboardInterrupt:
        sys.exit(130)


def _parser() -> argparse.ArgumentParser:
    parser = argparse.ArgumentParser(prog="lockedin", description="Play Locked In on a connected Android device.")
    parser.add_argument("-s", "--serial", help="the device, if more than one is connected (or set ANDROID_SERIAL)")
    commands = parser.add_subparsers(required=True, metavar="command")

    def add(name: str, run, about: str) -> argparse.ArgumentParser:
        command = commands.add_parser(name, help=about, description=about)
        command.set_defaults(run=run)
        return command

    add("list", _list, "List the app's functions")
    call = add("call", _call, "Call a function, such as: lockedin call inspect target=painting")
    call.add_argument("function")
    call.add_argument("parameters", nargs="*", metavar="name=value")
    add("say", _say, "Show the player a short remark").add_argument("text")
    add("hello", _hello, "Tell the app who is playing").add_argument("agent")
    game = add("new-game", _new_game, "Start a game for an agent to play, replacing the current one")
    game.add_argument("seed", help="4 hex digits such as 4F2A, or: classic")
    game.add_argument("venue", nargs="?", default="lab", help="lab, manor or spaceship (default: lab)")
    game.add_argument("difficulty", nargs="?", default="medium", help="easy, medium or hard (default: medium)")
    add("status", _status, "Show the state of the game as JSON")
    again = add("replay", _replay, "Play a recorded game again, without an agent")
    again.add_argument("record", nargs="?", default="last", help="a file, a record on the device, or: last (default)")
    again.add_argument("--fast", action="store_true", help="don't keep the recording's pace")
    again.add_argument("--save", metavar="FILE", help="only save the record to this file")
    mcp = add("mcp", _mcp, "Run as an MCP server, for an MCP client to start")
    mcp.add_argument("--agent-name", help="the name to show, instead of the client's own")
    add("mcp-config", _mcp_config, "Print how to add this MCP server to a client")
    return parser


def _list(device: Device, _) -> int:
    for function in device.functions():
        print(f"{function.name}({', '.join(function.parameters)}){'' if function.enabled else '  [disabled]'}")
        print(f"    {function.description}")
        for name, description in function.parameters.items():
            print(f"    {name}: {description}")
    return 0


def _call(device: Device, options) -> int:
    parameters = {}
    for given in options.parameters:
        name, separator, value = given.partition("=")
        if not separator:
            raise CallFailed(f"Write parameters as name=value, not: {given}")
        parameters[name] = value
    print(json.dumps(device.execute(options.function, parameters), ensure_ascii=False, indent=2))
    return 0


def _say(device: Device, options) -> int:
    print(device.hook("SAY", text=options.text))
    return 0


def _hello(device: Device, options) -> int:
    print(device.hook("HELLO", agent=options.agent))
    return 0


def _new_game(device: Device, options) -> int:
    if options.seed == "classic":
        print(device.hook("NEW_GAME", game="classic_lab"))
    else:
        print(device.hook("NEW_GAME", seed=options.seed, venue=options.venue, difficulty=options.difficulty))
    return 0


def _status(device: Device, _) -> int:
    print(json.dumps(device.status(), ensure_ascii=False, indent=2))
    return 0


def _replay(device: Device, options) -> int:
    record = replay.load(device, options.record)
    if options.save:
        Path(options.save).write_text(json.dumps(record, ensure_ascii=False, indent=2), encoding="utf-8")
        print(f"Saved to {options.save}")
        return 0
    if replay.replay(device, record, options.fast):
        print("The replay went exactly like the recording.")
        return 0
    print("The replay went differently.", file=sys.stderr)
    return 1


def _mcp(device: Device, options) -> int:
    from lockedin_bridge.mcp_server import create_server  # Slow to load, and only needed here.

    create_server(device, options.agent_name).run("stdio")
    return 0


def _mcp_config(_: Device, options) -> int:
    server = {"command": sys.executable, "args": ["-m", "lockedin_bridge", "mcp"]}
    if options.serial:
        server["env"] = {"ANDROID_SERIAL": options.serial}
    print("Claude Desktop: Settings > Developer > Edit Config, add this, then quit it completely and start it again.\n")
    print(json.dumps({"mcpServers": {"locked-in": server}}, indent=2))
    environment = f" -e ANDROID_SERIAL={options.serial}" if options.serial else ""
    print("\nClaude Code: run this in an empty folder.\n")
    print(f'claude mcp add locked-in{environment} -- "{sys.executable}" -m lockedin_bridge mcp')
    return 0
