import copy
import unittest

from lockedin_bridge import replay
from lockedin_bridge.adb import NOT_NOW, CallFailed


def call(function, message, arguments=None, time=0, **outcome):
    return {
        "type": "call",
        "timeMillis": time,
        "function": function,
        "arguments": arguments or {},
        "outcome": {"type": "success", "message": message, **outcome},
    }


RECORD = {
    "setup": {"type": "escape_room", "seed": 0x02A, "venueId": "manor", "difficulty": "HARD"},
    "agentLabel": "Some agent",
    "events": [
        call("lookAround", "The hall. Dark."),
        {"type": "note", "timeMillis": 500, "text": "Hm"},
        call("inspect", 'There is no "x" here.', {"target": "x"}, 60_000, type="failure", reason="NOT_FOUND"),
        call("getInventory", "key, rope", time=60_100),
        call("escape", "Waiting for the player to approve this.", time=60_200, type="failure", reason="TRY_LATER"),
        call("escape", "You escaped with 100 points.", time=61_200),
    ],
}


class FakeDevice:
    def __init__(self):
        self.log = []
        self.is_approved = False

    def hook(self, action, **extras):
        self.log.append((action, extras))
        return ""

    def execute(self, function, arguments):
        self.log.append((function, arguments))
        if function == "inspect":
            raise CallFailed('There is no "x" here.', 1500)
        if function == "escape" and not self.is_approved:
            self.is_approved = True
            raise CallFailed("Waiting for the player to approve this. Call it again in a few seconds.", NOT_NOW)
        return {
            "lookAround": {"name": "The hall", "description": "Dark."},
            "getInventory": [{"name": "key"}, {"name": "rope"}],
            "escape": {"message": "You escaped with 100 points."},
        }[function]


class ReplayTest(unittest.TestCase):
    def test_a_game_that_goes_the_same_way(self):
        device, pauses = FakeDevice(), []
        self.assertTrue(replay.replay(device, RECORD, tell=lambda _: None, sleep=pauses.append))
        self.assertEqual(
            [
                ("HELLO", {"agent": "Some agent (replay)"}),
                ("NEW_GAME", {"seed": "002A", "venue": "manor", "difficulty": "hard"}),
            ],
            device.log[:2],
        )
        played = [entry[0] for entry in device.log[2:]]
        # The recorded wait for approval isn't repeated. The second escape is the retry after a new one.
        self.assertEqual(["lookAround", "SAY", "inspect", "getInventory", "escape", "escape"], played)
        self.assertEqual(replay.LONGEST_PAUSE, max(pauses))

    def test_a_different_outcome_is_noticed(self):
        for index, message in [(0, "The cellar. Dark."), (2, "Something else")]:
            record, told = copy.deepcopy(RECORD), []
            record["events"][index]["outcome"]["message"] = message
            self.assertFalse(replay.replay(FakeDevice(), record, fast=True, tell=told.append, sleep=lambda _: None))
            self.assertEqual(1, sum(line.startswith("DIFF") for line in told))

    def test_the_classic_lab(self):
        device = FakeDevice()
        replay.start_game(device, {"type": "classic_lab"})
        self.assertEqual([("NEW_GAME", {"game": "classic_lab"})], device.log)


if __name__ == "__main__":
    unittest.main()
