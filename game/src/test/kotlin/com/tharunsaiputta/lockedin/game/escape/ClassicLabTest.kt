package com.tharunsaiputta.lockedin.game.escape

import com.tharunsaiputta.lockedin.game.escape.engine.EscapeEngine
import com.tharunsaiputta.lockedin.game.escape.engine.GameError
import com.tharunsaiputta.lockedin.game.escape.model.EscapeAction
import com.tharunsaiputta.lockedin.game.escape.model.EscapeAction.ANSWER_RIDDLE
import com.tharunsaiputta.lockedin.game.escape.model.EscapeAction.ESCAPE
import com.tharunsaiputta.lockedin.game.escape.model.EscapeAction.MOVE_TO
import com.tharunsaiputta.lockedin.game.escape.model.EscapeAction.OPEN_DOOR
import com.tharunsaiputta.lockedin.game.escape.model.EscapeState
import com.tharunsaiputta.lockedin.game.escape.venue.ClassicLab
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ClassicLabTest {
    private val engine = EscapeEngine(ClassicLab.game)

    @Test
    fun `happy path escapes with full points`() {
        val start = engine.lookAround()
        assertEquals("The study", start.name)
        assertEquals(1 to 2, start.roomNumber to start.roomCount)
        assertEquals(emptyList(), start.items)

        assertEquals(listOf("small key"), engine.inspect("painting").foundItems)
        engine.pickUp("small key")
        assertContains(engine.useItem("small key", "desk drawer").message, "UV torch")
        engine.pickUp("UV torch")
        assertContains(engine.useItem("UV torch", "wall").message, "Rainbow order")
        assertContains(engine.inspect("bookshelf").description, "red 7, blue 9, orange 4, green 1")

        assertEquals(setOf(OPEN_DOOR), engine.enterCode("7419").newlyUnlocked)
        val door = engine.openDoor()
        assertEquals(setOf(MOVE_TO), door.newlyUnlocked)
        assertEquals(setOf(OPEN_DOOR), door.newlyLocked)
        assertEquals(setOf(ANSWER_RIDDLE), engine.moveTo("the vault").newlyUnlocked)
        assertContains(engine.inspect("terminal").description, ClassicLab.game.riddle.question)

        val riddle = engine.answerRiddle("footsteps")
        assertEquals(setOf(ESCAPE), riddle.newlyUnlocked)
        assertEquals(setOf(ANSWER_RIDDLE), riddle.newlyLocked)
        assertEquals(100, engine.escape().tally.score)
        assertTrue(engine.state.escaped)
    }

    @Test
    fun `only the UV torch reveals the order rule`() {
        val texts = engine.game.rooms.flatMap { it.objects }.map { it.description } +
            engine.game.items.map { it.description } + engine.game.rooms.map { it.description }
        assertTrue(texts.none { it.contains("rainbow", ignoreCase = true) })

        openDrawer()
        engine.pickUp("torch")
        assertFalse(engine.inspect("wall").description.contains("rainbow", ignoreCase = true))
        engine.useItem("torch", "wall")
        assertContains(engine.inspect("wall").description, "Rainbow order")
    }

    @Test
    fun `code of the wrong length is rejected without a penalty`() {
        for (code in listOf("741", "74190", "", "abcd", "74a9")) {
            val error = assertFailsWith<GameError.InvalidInput>(code) { engine.enterCode(code) }
            assertEquals("The keypad wants 4 digits.", error.message)
        }
        assertEquals(EscapeState.start(engine.game), engine.state)
    }

    @Test
    fun `wrong code of the right length costs 5`() {
        val result = engine.enterCode("7941")
        assertEquals(95, result.score)
        assertFalse(result.stateChanged)
        assertEquals(emptySet(), result.newlyUnlocked)
        assertEquals(1, engine.state.tally.wrongCodes)
    }

    @Test
    fun `code may be typed with spaces or dashes`() {
        assertTrue(engine.enterCode(" 74-19 ").stateChanged)
        assertFailsWith<GameError.NotAllowed> { engine.enterCode("7419") }
        assertEquals(100, engine.state.tally.score)
    }

    @Test
    fun `unknown object is not found and lists what is visible`() {
        val message = "There is no \"crowbar\" here. You see: painting, desk drawer, bookshelf, wall, keypad door."
        assertEquals(message, assertFailsWith<GameError.NotFound> { engine.pickUp("crowbar") }.message)
        assertEquals(message, assertFailsWith<GameError.NotFound> { engine.inspect("crowbar") }.message)
        // Items that haven't been found yet are treated the same, so errors don't give them away.
        assertFailsWith<GameError.NotFound> { engine.pickUp("small key") }
        // Objects in other rooms too.
        assertFailsWith<GameError.NotFound> { engine.inspect("terminal") }
    }

    @Test
    fun `wrong item does nothing and is free`() {
        openDrawer()
        engine.pickUp("UV torch")
        val before = engine.state
        val result = engine.useItem("UV torch", "desk drawer")
        assertEquals("Using the UV torch on the desk drawer does nothing.", result.message)
        assertFalse(result.stateChanged)
        assertEquals(before, engine.state)
    }

    @Test
    fun `an item must be carried before it can be used`() {
        engine.inspect("painting")
        val error = assertFailsWith<GameError.NotFound> { engine.useItem("small key", "desk drawer") }
        assertEquals("You are not carrying \"small key\". You have: nothing.", error.message)
    }

    @Test
    fun `used key stays in the inventory as spent and can't be used twice`() {
        openDrawer()
        assertTrue(engine.getInventory().single().isSpent)
        val again = engine.useItem("key", "drawer")
        assertFalse(again.stateChanged)
        assertEquals(listOf("UV torch", "note"), engine.lookAround().items)
    }

    @Test
    fun `items are never duplicated`() {
        engine.inspect("painting")
        assertEquals(emptyList(), engine.inspect("painting").foundItems)
        engine.pickUp("small key")
        assertEquals(emptyList(), engine.inspect("painting").foundItems)
        assertEquals(emptyList(), engine.lookAround().items)
        assertFailsWith<GameError.NotAllowed> { engine.pickUp("small key") }
        assertFailsWith<GameError.NotAllowed> { engine.pickUp("painting") }
    }

    @Test
    fun `names ignore case, articles, separators and accept synonyms`() {
        for (name in listOf("Painting", " THE painting ", "a picture", "painting!")) {
            assertEquals("painting", engine.inspect(name).name)
        }
        for (name in listOf("desk", "drawer", "desk_drawer", "Desk-Drawer")) {
            assertEquals("desk drawer", engine.inspect(name).name)
        }
    }

    @Test
    fun `blank input is invalid`() {
        assertFailsWith<GameError.InvalidInput> { engine.inspect("  ") }
        assertFailsWith<GameError.InvalidInput> { engine.pickUp("") }
        assertFailsWith<GameError.InvalidInput> { engine.useItem("", "wall") }
        assertFailsWith<GameError.InvalidInput> { engine.combineItems("", "") }
        assertFailsWith<GameError.InvalidInput> { engine.operate("", "up") }
        assertFailsWith<GameError.InvalidInput> { engine.moveTo("!") }
    }

    @Test
    fun `every approved riddle answer works`() {
        for (answer in listOf("footsteps", "steps", "footprints", "Footsteps.", " the steps ")) {
            engine.reset()
            enterVault()
            assertEquals(setOf(ESCAPE), engine.answerRiddle(answer).newlyUnlocked, answer)
        }
    }

    @Test
    fun `wrong riddle answers cost 5 each and the third brings a stronger hint`() {
        enterVault()
        val hint = engine.game.riddle.strongerHint
        val results = List(4) { engine.answerRiddle("time") }
        assertEquals(listOf(95, 90, 85, 80), results.map { it.score })
        assertEquals(listOf(false, false, true, true), results.map { hint in it.message })
        assertEquals(0, engine.state.tally.hintsUsed)
        assertTrue(engine.answerRiddle("footsteps").stateChanged)
        assertFailsWith<GameError.InvalidInput> { engine.also { it.reset(); enterVault() }.answerRiddle(" ") }
    }

    @Test
    fun `each new hint level costs 10 and repeating the last is free`() {
        val hints = List(4) { engine.askForHint() }
        assertEquals(listOf(1, 2, 3, 3), hints.map { it.level })
        assertEquals(listOf(10, 10, 10, 0), hints.map { it.cost })
        assertEquals(listOf(90, 80, 70, 70), hints.map { it.score })
        assertEquals(hints[2].text, hints[3].text)
        assertEquals(3, engine.state.tally.hintsUsed)
    }

    @Test
    fun `hints follow the player's progress`() {
        assertContains(engine.askForHint().text, "hanging straight")
        engine.inspect("painting")
        engine.pickUp("key")
        assertEquals("A small key needs a small lock.", engine.askForHint().text)
        // Entering the code makes the earlier steps pointless.
        engine.enterCode("7419")
        assertEquals("The keypad is green.", engine.askForHint().text)
        engine.openDoor()
        engine.moveTo("vault")
        assertContains(engine.askForHint().text, "terminal")
        engine.answerRiddle("steps")
        assertContains(engine.askForHint().text, "escape")
    }

    @Test
    fun `score never drops below zero`() {
        repeat(19) { engine.enterCode("0000") }
        assertEquals(5, engine.state.tally.score)
        val hint = engine.askForHint()
        assertEquals(5 to 0, hint.cost to hint.score)
        assertEquals(0, engine.enterCode("0000").score)
        assertEquals(20, engine.state.tally.wrongCodes)
    }

    @Test
    fun `illegal moves are rejected and change nothing`() {
        val before = engine.state
        assertFailsWith<GameError.NotAllowed> { engine.openDoor() }
        assertFailsWith<GameError.NotAllowed> { engine.moveTo("vault") }
        assertFailsWith<GameError.NotAllowed> { engine.moveTo("study") }
        assertFailsWith<GameError.NotFound> { engine.moveTo("kitchen") }
        assertFailsWith<GameError.NotAllowed> { engine.answerRiddle("footsteps") }
        assertFailsWith<GameError.NotAllowed> { engine.escape() }
        assertFailsWith<GameError.NotAllowed> { engine.operate("painting", "up") }
        assertFailsWith<GameError.NotFound> { engine.combineItems("small key", "note") }
        assertEquals(before, engine.state)

        enterVault()
        val inVault = engine.state
        assertFailsWith<GameError.NotAllowed> { engine.openDoor() }
        assertFailsWith<GameError.NotAllowed> { engine.enterCode("7419") }
        assertFailsWith<GameError.NotAllowed> { engine.escape() }
        assertEquals(inVault, engine.state)
    }

    @Test
    fun `player can walk back and the riddle stays in the vault`() {
        enterVault()
        assertEquals(setOf(ANSWER_RIDDLE), engine.moveTo("study").newlyLocked)
        assertFailsWith<GameError.NotAllowed> { engine.answerRiddle("footsteps") }
        assertFailsWith<GameError.NotAllowed> { engine.openDoor() }
        assertTrue(engine.lookAround().exits.single().isOpen)
    }

    @Test
    fun `nothing works after the game is over`() {
        enterVault()
        engine.answerRiddle("footsteps")
        engine.escape()
        assertEquals(emptySet(), engine.availableActions)
        val actions = listOf<() -> Any>(
            { engine.lookAround() }, { engine.inspect("hatch") }, { engine.getInventory() }, { engine.pickUp("note") },
            { engine.useItem("a", "b") }, { engine.combineItems("a", "b") }, { engine.operate("a", "b") },
            { engine.enterCode("7419") }, { engine.askForHint() }, { engine.openDoor() }, { engine.moveTo("study") },
            { engine.answerRiddle("steps") }, { engine.escape() },
        )
        assertEquals(EscapeAction.entries.size, actions.size)
        actions.forEach { action ->
            assertEquals("This game is over.", assertFailsWith<GameError.NotAllowed> { action() }.message)
        }
    }

    @Test
    fun `reset brings back a fresh game`() {
        val fresh = EscapeEngine(ClassicLab.game)
        openDrawer()
        engine.askForHint()
        engine.enterCode("0000")
        enterVault()
        engine.answerRiddle("steps")
        engine.escape()

        engine.reset()
        assertEquals(fresh.state, engine.state)
        assertEquals(EscapeAction.alwaysAvailable, engine.availableActions)
        assertEquals(fresh.lookAround(), engine.lookAround())
        assertEquals(listOf("small key"), engine.inspect("painting").foundItems)
    }

    private fun openDrawer() {
        engine.inspect("painting")
        engine.pickUp("small key")
        engine.useItem("small key", "desk drawer")
    }

    private fun enterVault() {
        engine.enterCode("7419")
        engine.openDoor()
        engine.moveTo("vault")
    }
}
