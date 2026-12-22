package com.tharunsaiputta.lockedin.game.escape

import com.tharunsaiputta.lockedin.game.escape.engine.EscapeEngine
import com.tharunsaiputta.lockedin.game.escape.engine.GameError
import com.tharunsaiputta.lockedin.game.escape.model.EscapeAction
import com.tharunsaiputta.lockedin.game.escape.model.EscapeAction.ANSWER_RIDDLE
import com.tharunsaiputta.lockedin.game.escape.model.EscapeAction.OPEN_DOOR
import com.tharunsaiputta.lockedin.game.escape.model.Exit
import com.tharunsaiputta.lockedin.game.escape.model.Item
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Rules the classic lab doesn't use: combining, controls, one-room games and more than two rooms. */
class EscapeRulesTest {
    private val workshop = EscapeEngine(TestRooms.workshop)
    private val corridor = EscapeEngine(TestRooms.corridor)

    @Test
    fun `there are 13 actions and 9 are always available`() {
        assertEquals(13, EscapeAction.entries.size)
        assertEquals(9, EscapeAction.alwaysAvailable.size)
    }

    @Test
    fun `combining works in either order and replaces both items`() {
        for ((first, second) in listOf("battery" to "lamp", "lamp" to "battery")) {
            workshop.reset()
            listOf("battery", "lamp", "rope").forEach(workshop::pickUp)
            assertTrue(workshop.combineItems(first, second).stateChanged)
            assertEquals(listOf("rope", "lit lamp"), workshop.getInventory().map { it.name })
        }
    }

    @Test
    fun `items that don't fit stay as they are`() {
        listOf("battery", "rope").forEach(workshop::pickUp)
        assertFalse(workshop.combineItems("battery", "rope").stateChanged)
        assertFailsWith<GameError.InvalidInput> { workshop.combineItems("rope", "the rope") }
        assertFailsWith<GameError.NotFound> { workshop.combineItems("rope", "lamp") }
        assertEquals(2, workshop.getInventory().size)
        assertEquals(100, workshop.state.tally.score)
    }

    @Test
    fun `levers are checked once all are set, in any order`() {
        val first = workshop.operate("right lever", "DOWN")
        assertTrue(first.stateChanged)
        assertEquals(emptyList(), workshop.lookAround().items - setOf("battery", "lamp", "rope"))
        assertEquals("A panel slides open.", workshop.operate("left lever", "up").message)
        assertTrue("coin" in workshop.lookAround().items)
        assertEquals(100, workshop.state.tally.score)
        assertFailsWith<GameError.NotAllowed> { workshop.operate("left lever", "up") }
    }

    @Test
    fun `wrong combination costs 2 and resets the levers`() {
        workshop.operate("left lever", "up")
        assertEquals(98, workshop.operate("right lever", "up").score)
        assertEquals(emptyMap(), workshop.state.controls)
        assertEquals(1, workshop.state.tally.wrongCombinations)
        // One lever alone is not a full attempt.
        assertEquals(98, workshop.operate("right lever", "down").score)
        assertEquals("A panel slides open.", workshop.operate("left lever", "up").message)
    }

    @Test
    fun `a single dial is checked at once`() {
        assertEquals(98, workshop.operate("dial", "3").score)
        assertEquals("The dial clicks.", workshop.operate("dial", " 4 ").message)
        assertTrue("dial-done" in workshop.state.flags)
    }

    @Test
    fun `impossible positions are invalid and free`() {
        for (value in listOf("sideways", "", "-4", "10")) {
            assertFailsWith<GameError.InvalidInput>(value) { workshop.operate("dial", value) }
        }
        assertFailsWith<GameError.NotAllowed> { workshop.operate("bench", "up") }
        assertFalse(workshop.operate("switch", "on").stateChanged)
        assertEquals(100, workshop.state.tally.score)
    }

    @Test
    fun `one-room game never offers doors`() {
        assertEquals(EscapeAction.alwaysAvailable + ANSWER_RIDDLE, workshop.availableActions)
        assertEquals(emptyList(), workshop.lookAround().exits)
        assertFailsWith<GameError.NotAllowed> { workshop.openDoor() }
        assertFailsWith<GameError.NotFound> { workshop.moveTo("elsewhere") }
        assertEquals(EscapeAction.alwaysAvailable + EscapeAction.ESCAPE, workshop.also { it.answerRiddle("echo") }.availableActions)
    }

    @Test
    fun `the door is locked again in every new room`() {
        assertEquals(setOf(OPEN_DOOR), corridor.enterCode("11").newlyUnlocked)
        assertEquals(setOf(OPEN_DOOR), corridor.openDoor().newlyLocked)
        corridor.moveTo("room two")
        assertFailsWith<GameError.NotAllowed> { corridor.openDoor() }
        assertFailsWith<GameError.InvalidInput> { corridor.enterCode("22") }
        assertEquals(setOf(OPEN_DOOR), corridor.enterCode("222").newlyUnlocked)
        // Leaving the room takes the door out of reach, coming back restores it.
        assertEquals(setOf(OPEN_DOOR), corridor.moveTo("room one").newlyLocked)
        assertEquals(setOf(OPEN_DOOR), corridor.moveTo("room two").newlyUnlocked)
    }

    @Test
    fun `rooms can be crossed through open doors but not beyond`() {
        assertEquals(listOf(Exit("Room two", isOpen = false)), corridor.lookAround().exits)
        // Room three hasn't been mentioned yet, so the error doesn't confirm that it exists.
        assertFailsWith<GameError.NotFound> { corridor.moveTo("room three") }
        corridor.enterCode("11")
        corridor.openDoor()
        corridor.moveTo("room two")
        corridor.enterCode("222")
        corridor.openDoor()
        corridor.moveTo("room three")
        corridor.moveTo("room one")
        assertEquals("Room three", corridor.also { it.moveTo("room three") }.lookAround().name)
    }

    @Test
    fun `long input is shortened in errors`() {
        val error = assertFailsWith<GameError.NotFound> { workshop.inspect("x".repeat(5000)) }
        assertTrue(error.message!!.length < 200)
    }

    @Test
    fun `broken games are rejected when they are built`() {
        val game = TestRooms.workshop
        assertFailsWith<IllegalArgumentException> { game.copy(rooms = emptyList()) }
        assertFailsWith<IllegalArgumentException> { game.copy(items = game.items.drop(1)) }
        assertFailsWith<IllegalArgumentException> { game.copy(items = game.items + Item("x", "bench", "Same name as an object.")) }
        assertFailsWith<IllegalArgumentException> { TestRooms.corridor.copy(rooms = TestRooms.corridor.rooms.dropLast(1)) }
        assertFailsWith<IllegalArgumentException> {
            game.copy(mechanisms = listOf(game.mechanisms.first().copy(solution = mapOf("left" to "sideways"))))
        }
    }
}
