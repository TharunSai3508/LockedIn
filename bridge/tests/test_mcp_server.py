import json
import threading
import time
import unittest

import anyio
from mcp import Client, Implementation

from lockedin_bridge.adb import DISABLED, CallFailed, Function
from lockedin_bridge.mcp_server import create_server


class FakeDevice:
    def __init__(self):
        self.log = []
        self.busy = threading.Lock()

    def functions(self):
        return [Function("x#openDoor", "Opens the door.", {}, False), Function("x#inspect", "Looks.", {"target": "It."}, True)]

    def execute(self, function, parameters=None):
        if not self.busy.acquire(blocking=False):
            raise AssertionError("Two calls at once")
        try:
            time.sleep(0.02)
            self.log.append((function, parameters))
        finally:
            self.busy.release()
        if function == "openDoor":
            raise CallFailed("The app function is disabled", DISABLED)
        if function == "escape":
            raise CallFailed("Waiting for the player to approve this. Call it again in a few seconds.", 3501)
        return {"message": "Fine", "score": 100}

    def hook(self, action, **extras):
        self.log.append((action, extras))
        return "Said"


class McpServerTest(unittest.TestCase):
    def play(self, steps, name="some-client", agent_name=None, mode="auto"):
        device = FakeDevice()

        async def run():
            server = create_server(device, agent_name)
            async with Client(server, client_info=Implementation(name=name, version="1"), mode=mode) as client:
                return await steps(client)

        return device, anyio.run(run)

    def test_offers_three_tools_and_no_way_around_the_game(self):
        async def steps(client):
            return (await client.list_tools()).tools

        device, tools = self.play(steps)
        self.assertEqual({"list_app_functions", "execute_app_function", "say"}, {tool.name for tool in tools})
        self.assertEqual([], device.log)

    def test_the_agent_is_named_once_after_its_client(self):
        async def steps(client):
            await client.call_tool("list_app_functions", {})
            await client.call_tool("say", {"text": "Hi"})

        for name, given, shown in [
            ("claude-ai", None, "Claude Desktop"),
            ("some-client", None, "some-client"),
            ("claude-ai", "My agent", "My agent"),
        ]:
            # Both with the handshake of older clients and without it.
            for mode in ("legacy", "auto"):
                with self.subTest(shown, mode=mode):
                    device, _ = self.play(steps, name, given, mode)
                    self.assertEqual([("HELLO", {"agent": shown}), ("SAY", {"text": "Hi"})], device.log)

    def test_results_and_errors_reach_the_agent(self):
        async def steps(client):
            return [
                await client.call_tool(tool, arguments)
                for tool, arguments in [
                    ("list_app_functions", {}),
                    ("execute_app_function", {"function": "inspect", "parameters": {"target": "wall"}}),
                    ("execute_app_function", {"function": "lookAround"}),
                    ("execute_app_function", {"function": "openDoor"}),
                    ("execute_app_function", {"function": "escape"}),
                ]
            ]

        device, (listed, inspected, looked, locked, waiting) = self.play(steps)
        self.assertEqual([False, True], [f["enabled"] for f in json.loads(listed.content[0].text)])
        self.assertEqual({"message": "Fine", "score": 100}, json.loads(inspected.content[0].text))
        self.assertIn(("inspect", {"target": "wall"}), device.log)
        self.assertFalse(looked.is_error)
        self.assertTrue(locked.is_error and waiting.is_error)
        self.assertIn("disabled right now", locked.content[0].text)
        self.assertIn("Call it again", waiting.content[0].text)

    def test_calls_made_together_arrive_one_by_one_in_order(self):
        async def steps(client):
            async with anyio.create_task_group() as group:
                for number in range(8):
                    group.start_soon(client.call_tool, "execute_app_function", {"function": f"f{number}"})
                    await anyio.sleep(0.005)

        device, _ = self.play(steps)
        self.assertEqual([f"f{number}" for number in range(8)], [entry[0] for entry in device.log[1:]])


if __name__ == "__main__":
    unittest.main()
