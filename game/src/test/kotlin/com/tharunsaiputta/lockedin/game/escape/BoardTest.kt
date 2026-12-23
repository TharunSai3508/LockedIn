package com.tharunsaiputta.lockedin.game.escape

import com.tharunsaiputta.lockedin.game.escape.engine.EscapeEngine
import com.tharunsaiputta.lockedin.game.escape.gen.Difficulty
import com.tharunsaiputta.lockedin.game.escape.gen.EscapeGenerator
import com.tharunsaiputta.lockedin.game.escape.gen.SeedCode
import com.tharunsaiputta.lockedin.game.escape.model.ObjectStatus
import com.tharunsaiputta.lockedin.game.escape.venue.ClassicLab
import com.tharunsaiputta.lockedin.game.escape.venue.Venues
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** What the screen shows of a room. */
class BoardTest {
    private fun EscapeEngine.status(name: String) = board().objects.single { it.name == name }.status

    @Test
    fun `the board follows the classic lab from start to end`() {
        val engine = EscapeEngine(ClassicLab.game)
        assertTrue(engine.board().objects.none { it.status != ObjectStatus.UNSEEN && it.status != ObjectStatus.LOCKED })
        assertTrue(engine.board().wantsCode)
        assertEquals(1 to 2, engine.board().let { it.roomNumber to it.roomCount })

        engine.inspect("painting")
        assertEquals(ObjectStatus.INSPECTED, engine.status("painting"))
        assertEquals(listOf("small key"), engine.board().items)
        engine.pickUp("small key")
        assertEquals(listOf("small key"), engine.board().inventory.map { it.name })
        assertEquals(emptyList(), engine.board().items)

        engine.enterCode("7419")
        assertFalse(engine.board().wantsCode)
        assertTrue(engine.board().objects.any { it.status == ObjectStatus.UNLOCKED })
        engine.openDoor()
        assertTrue(engine.board().objects.any { it.status == ObjectStatus.OPEN })
        assertTrue(engine.board().exits.single().isOpen)

        engine.moveTo("vault")
        assertEquals(2, engine.board().roomNumber)
        assertEquals(ObjectStatus.LOCKED, engine.status("vault hatch"))
        engine.answerRiddle("footsteps")
        assertEquals(ObjectStatus.UNLOCKED, engine.status("vault hatch"))
        engine.escape()
        assertEquals("The vault", engine.board().roomName)
    }

    @Test
    fun `a control shows its position until its combination is solved`() {
        val engine = EscapeEngine(TestRooms.workshop)
        fun lever() = engine.board().objects.single { it.name == "right lever" }
        assertTrue(lever().positions.isNotEmpty())
        assertNull(lever().position)
        engine.operate("right lever", "down")
        assertEquals("down", lever().position)
        engine.operate("left lever", "up")
        assertEquals(ObjectStatus.SET, lever().status)
    }

    @Test
    fun `progress grows from none to all, and is complete only after the escape`() {
        for (venue in Venues.ids) for (difficulty in Difficulty.entries) for (seed in 0 until 25) {
            val generated = EscapeGenerator().generate(SeedCode(seed), venue, difficulty)
            val engine = EscapeEngine(generated.game)
            assertEquals(0, engine.progress().done)
            for (move in generated.solution.moves) {
                val before = engine.progress()
                assertTrue(before.done < before.total, "${generated.seed}: complete before $move")
                move.play(engine)
                assertTrue(engine.progress().done >= before.done)
            }
            assertEquals(engine.progress().total, engine.progress().done)
        }
    }

    @Test
    fun `looking at the board never changes the game`() {
        for (venue in Venues.ids) for (difficulty in Difficulty.entries) for (seed in 0 until 10) {
            val generated = EscapeGenerator().generate(SeedCode(seed), venue, difficulty)
            val engine = EscapeEngine(generated.game)
            for (move in generated.solution.moves) {
                val before = engine.state
                engine.board()
                assertEquals(before, engine.state)
                move.play(engine)
            }
            engine.board()
        }
    }
}
