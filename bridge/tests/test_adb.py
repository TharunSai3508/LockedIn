import json
import shlex
import unittest
import unittest.mock
from pathlib import Path

from lockedin_bridge import adb
from lockedin_bridge.adb import AdbError, CallFailed, Device

FIXTURES = Path(__file__).parent / "fixtures"
ONE_DEVICE = "List of devices attached\nemulator-5554\tdevice\n\n"
HELP = "AppFunctionManagerService commands:\n  execute-app-function --package <PACKAGE_NAME>\n"


def fixture(name: str) -> str:
    return (FIXTURES / f"{name}.txt").read_bytes().decode().replace("\r\n", "\n")


class FakeAdb:
    """Answers adb commands from a list of (part of the command, answer). An answer can be a list, given one by one."""

    def __init__(self, *answers, help=HELP, devices=ONE_DEVICE):
        self.answers = [("cmd app_function help", help), ("devices", devices), *answers]
        self.commands = []

    def __call__(self, *arguments):
        command = arguments[-1]
        self.commands.append(command)
        for part, answer in self.answers:
            if part in command:
                return answer.pop(0) if isinstance(answer, list) else answer
        raise AssertionError(f"Unexpected command: {command}")


class ParsingTest(unittest.TestCase):
    def test_results(self):
        room = adb.parse_result(fixture("result_object"))
        self.assertEqual("The study", room["name"])
        self.assertEqual(["painting", "desk drawer", "bookshelf", "wall", "keypad door"], room["objects"])
        self.assertEqual([], adb.parse_result(fixture("result_empty_list")))
        action = adb.parse_result(fixture("result_action"))
        self.assertEqual((95, False, []), (action["score"], action["stateChanged"], action["newlyUnlockedTools"]))

    def test_every_captured_error_becomes_a_message_without_the_noise(self):
        expected = {
            "error_not_found": (1500, 'There is no "crowbar" here.'),
            "error_invalid_argument": (1001, "The keypad wants 4 digits."),
            "error_missing_parameter": (1001, "Parameter target"),
            "error_disabled": (1002, "The app function is disabled"),
            "error_unknown_function": (1003, "App function not found."),
            "error_paused": (3501, "Game paused, try again shortly."),
            "error_not_allowed": (3501, "The way out is still locked."),
            "error_broken_json": (None, "Expected"),
        }
        self.assertEqual({path.stem for path in FIXTURES.glob("error_*.txt")}, set(expected))
        for name, (code, message) in expected.items():
            with self.subTest(name), self.assertRaises(CallFailed) as caught:
                adb.parse_result(fixture(name))
            self.assertEqual(code, caught.exception.code)
            self.assertIn(message, str(caught.exception))
            for noise in ("logcat", "Exception", "(code"):
                self.assertNotIn(noise, str(caught.exception))

    def test_anything_else_is_trouble_with_adb(self):
        for output in ("", "error: device offline", "No shell command implementation.", '{"cut off": ['):
            with self.subTest(output), self.assertRaises(AdbError):
                adb.parse_result(output)

    def test_functions(self):
        functions = {f.name: f for f in adb.parse_functions(fixture("list"))}
        self.assertEqual(13, len(functions))
        self.assertEqual(
            {"openDoor", "moveTo", "answerRiddle", "escape"}, {f.name for f in functions.values() if not f.enabled}
        )
        self.assertEqual(["item", "target"], list(functions["useItem"].parameters))
        self.assertEqual({}, functions["lookAround"].parameters)
        self.assertTrue(all(f.description and "\n" not in f.description for f in functions.values()))
        self.assertEqual([], adb.parse_functions(fixture("list_unknown_package")))

    def test_an_unlocked_function_is_enabled(self):
        answer = json.loads(fixture("list"))
        for entry in answer[adb.APP]:
            state = entry.get(f"AppFunctionRuntimeMetadata-{adb.APP}", {}).get(f"AppFunctionRuntimeMetadata-{adb.APP}", {})
            if state.get("functionId") == [f"{adb.SERVICE}#openDoor"]:
                self.assertEqual([0], state["enabled"])
                state["enabled"] = [1]
        enabled = {f.name for f in adb.parse_functions(json.dumps(answer)) if f.enabled}
        self.assertIn("openDoor", enabled)
        self.assertNotIn("escape", enabled)

    def test_the_app_gives_the_same_answers_as_android(self):
        self.assertEqual(adb.parse_functions(fixture("list")), adb.parse_own_functions(fixture("own_list")))
        self.assertEqual("The study", adb.parse_own_result(fixture("own_result"))["name"])
        with self.assertRaises(CallFailed) as caught:
            adb.parse_own_result(fixture("own_error"))
        self.assertEqual(1500, caught.exception.code)

    def test_status_and_hooks(self):
        self.assertEqual("playing", adb.parse_status(fixture("status_playing"))["state"])
        self.assertEqual("Hello, Some agent", adb.parse_hook(fixture("hook_hello")))
        with self.assertRaisesRegex(CallFailed, "4 hex digits"):
            adb.parse_hook(fixture("hook_refused"))
        with self.assertRaisesRegex(CallFailed, "no demo hooks"):
            adb.parse_hook("Broadcast completed: result=0\n")


class DeviceTest(unittest.TestCase):
    def test_choosing_a_device(self):
        two = "List of devices attached\nA1\tdevice\nB2\tunauthorized\n"
        self.assertEqual("emulator-5554", Device(run=FakeAdb()).serial)
        self.assertEqual("A1", Device("A1", FakeAdb(devices=two)).serial)
        for serial, devices, message in [
            (None, two, "More than one"),
            (None, "List of devices attached\n\n", "No device"),
            ("B2", two, "accept the USB debugging prompt"),
            ("C3", two, "isn't connected"),
        ]:
            with self.subTest(message), self.assertRaisesRegex(AdbError, message):
                Device(serial, FakeAdb(devices=devices)).serial

    def test_arguments_reach_the_device_unharmed(self):
        run = FakeAdb(("execute-app-function", fixture("result_action")), ("am broadcast", fixture("hook_hello")))
        nasty = {"target": "it's; $(reboot) \"quoted\" `x` ünï"}
        Device(run=run).execute("inspect", nasty)
        words = shlex.split(run.commands[-1])
        self.assertEqual(nasty, json.loads(words[words.index("--parameters") + 1]))
        self.assertEqual(f"{adb.SERVICE}#inspect", words[words.index("--function") + 1])
        Device(run=run).hook("SAY", text=nasty["target"])
        self.assertEqual(nasty["target"], shlex.split(run.commands[-1])[-1])

    def test_a_locked_device_is_asked_again_but_a_failed_move_is_not(self):
        locked = "Exception: java.lang.IllegalArgumentException: User is not unlocked\n"
        run = FakeAdb(("execute-app-function", [locked, fixture("result_action")]))
        with unittest.mock.patch("time.sleep"):
            self.assertEqual(95, Device(run=run).execute("enterCode", {"code": "1234"})["score"])
        run = FakeAdb(("execute-app-function", [fixture("error_paused")]))
        with self.assertRaises(CallFailed):
            Device(run=run).execute("lookAround")

    def test_without_the_command_the_app_makes_the_calls(self):
        run = FakeAdb(
            ("--method list", fixture("own_list")),
            ("--method execute", fixture("own_result")),
            help="No shell command implementation.\n",
        )
        device = Device(run=run)
        self.assertEqual(13, len(device.functions()))
        self.assertEqual("The study", device.execute("lookAround")["name"])
        self.assertFalse(any("execute-app-function" in command for command in run.commands))

        run = FakeAdb(("--method", "Error while accessing provider\nCould not find provider: x"), help="No shell command")
        with self.assertRaisesRegex(AdbError, "API 36.0"):
            Device(run=run).execute("lookAround")


if __name__ == "__main__":
    unittest.main()
