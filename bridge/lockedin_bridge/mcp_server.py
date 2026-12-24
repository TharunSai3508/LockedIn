"""An MCP server that passes an app's functions on to any MCP client. It adds no knowledge of the game."""

from __future__ import annotations

import json
from collections.abc import Callable

import anyio
from mcp.server.mcpserver import Context, MCPServer
from mcp.server.mcpserver.exceptions import ToolError

from lockedin_bridge.adb import DISABLED, AdbError, CallFailed, Device

INSTRUCTIONS = """\
Locked In is a puzzle game on an Android device. You play it by calling the app's own functions, while the player \
watches on the device.

- List the functions first. Only enabled ones work.
- Functions can become enabled or disabled as you play. List them again when a result says so.
- Read errors: they often say what to do instead.
- Some calls need the player's approval on the device. If an error says so, tell the player, wait a few seconds and \
make the same call again.
- Use say now and then to tell the player briefly what you think.
"""

# What clients call themselves, where that isn't what people call them.
KNOWN_CLIENTS = {"claude-ai": "Claude Desktop", "claude-code": "Claude Code"}


def create_server(device: Device, agent_name: str | None = None) -> MCPServer:
    server = MCPServer("Locked In", instructions=INSTRUCTIONS, log_level="WARNING")
    # Moves must reach the game in the order they were made. Waiting calls take turns in the order they came.
    one_at_a_time = anyio.Lock()
    greeted_as: str | None = None

    async def run(context: Context, action: Callable[[], object]) -> object:
        nonlocal greeted_as
        async with one_at_a_time:
            try:
                name = agent_name or _name_of(context)
                if name != greeted_as:
                    await anyio.to_thread.run_sync(lambda: _greet(device, name))
                    greeted_as = name
                return await anyio.to_thread.run_sync(action)
            except (CallFailed, AdbError) as error:
                raise ToolError(_explain(error)) from error

    @server.tool(structured_output=False)
    async def list_app_functions(context: Context) -> str:
        """Lists the app's functions with their parameters, and whether each one is enabled right now."""
        functions = await run(context, device.functions)
        return json.dumps(
            [
                {"name": f.name, "description": f.description, "parameters": f.parameters, "enabled": f.enabled}
                for f in functions
            ],
            ensure_ascii=False,
        )

    @server.tool(structured_output=False)
    async def execute_app_function(context: Context, function: str, parameters: dict[str, str] | None = None) -> str:
        """Calls one of the app's functions and returns its result.

        Args:
            function: The function's name, as listed.
            parameters: The value of each parameter, by name. Leave it out if the function has none.
        """
        return json.dumps(await run(context, lambda: device.execute(function, parameters)), ensure_ascii=False)

    @server.tool(structured_output=False)
    async def say(context: Context, text: str) -> str:
        """Shows the player a short remark of yours, one or two sentences at most. It doesn't affect the game."""
        return str(await run(context, lambda: device.hook("SAY", text=text)))

    return server


def _greet(device: Device, name: str) -> None:
    try:
        device.hook("HELLO", agent=name)
    except CallFailed:
        pass  # A build without demo hooks shows a general name instead.


def _name_of(context: Context) -> str:
    # Read here and not when the client connects: since MCP 2026-07-28 there is no such moment.
    params = context.session.client_params
    client = params.client_info if params else None
    if client is None:
        return "MCP client"
    return KNOWN_CLIENTS.get(client.name) or client.title or client.name


def _explain(error: Exception) -> str:
    if isinstance(error, CallFailed) and error.code == DISABLED:
        return "This function is disabled right now."
    return str(error)
