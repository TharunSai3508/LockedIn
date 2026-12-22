package com.tharunsaiputta.lockedin.game.escape

import com.tharunsaiputta.lockedin.game.escape.model.Combination
import com.tharunsaiputta.lockedin.game.escape.model.Door
import com.tharunsaiputta.lockedin.game.escape.model.Effect
import com.tharunsaiputta.lockedin.game.escape.model.EscapeGame
import com.tharunsaiputta.lockedin.game.escape.model.Flags
import com.tharunsaiputta.lockedin.game.escape.model.HintStep
import com.tharunsaiputta.lockedin.game.escape.model.Item
import com.tharunsaiputta.lockedin.game.escape.model.Keypad
import com.tharunsaiputta.lockedin.game.escape.model.Mechanism
import com.tharunsaiputta.lockedin.game.escape.model.Riddle
import com.tharunsaiputta.lockedin.game.escape.model.Room
import com.tharunsaiputta.lockedin.game.escape.model.RoomObject

/** Small games for the rules the classic lab doesn't use. */
object TestRooms {
    val riddle = Riddle("What is it?", setOf("echo"), "Solved.", "It answers back.")
    private val hints = listOf(HintStep(emptySet(), listOf("Look around.")))
    private val leverPositions = listOf("up", "middle", "down")

    /** One room with loose items, two levers that work together, a dial and a switch that does nothing. */
    val workshop = EscapeGame(
        id = "workshop",
        venue = "Test",
        rooms = listOf(
            Room(
                id = "workshop",
                name = "Workshop",
                description = "A workshop.",
                objects = listOf(
                    RoomObject("left", "left lever", "A lever.", positions = leverPositions),
                    RoomObject("right", "right lever", "A lever.", positions = leverPositions),
                    RoomObject("dial", "dial", "A dial.", positions = (1..9).map(Int::toString)),
                    RoomObject("switch", "switch", "A switch.", positions = listOf("on", "off")),
                    RoomObject("bench", "bench", "A bench."),
                ),
                looseItems = listOf("battery", "lamp", "rope"),
            ),
        ),
        items = listOf(
            Item("battery", "battery", "A battery."),
            Item("lamp", "lamp", "A lamp without power."),
            Item("rope", "rope", "A rope."),
            Item("lit-lamp", "lit lamp", "A shining lamp."),
            Item("coin", "coin", "A coin."),
        ),
        riddle = riddle,
        hints = hints,
        combinations = listOf(Combination("battery", "lamp", "lit-lamp", "The lamp lights up.")),
        mechanisms = listOf(
            Mechanism("levers", mapOf("left" to "up", "right" to "down"), "A panel slides open.", Effect(reveals = listOf("coin"))),
            Mechanism("dial", mapOf("dial" to "4"), "The dial clicks.", Effect(flags = setOf("dial-done"))),
        ),
    )

    /** Three rooms in a row, with codes 11 and 222. */
    val corridor = EscapeGame(
        id = "corridor",
        venue = "Test",
        rooms = listOf(
            keypadRoom("one", "11"),
            keypadRoom("two", "222"),
            Room("three", "Room three", "The last room.", listOf(RoomObject("hatch-three", "hatch", "A hatch."))),
        ),
        items = emptyList(),
        riddle = riddle,
        hints = hints,
    )

    private fun keypadRoom(id: String, code: String) = Room(
        id = id,
        name = "Room $id",
        description = "This is room $id.",
        objects = listOf(RoomObject("door-$id", "door", "A door.")),
        keypad = Keypad(code, "Click."),
        door = Door("door", unlockedBy = Flags.keypadSolved(id), lockedMessage = "The door is locked."),
    )
}
