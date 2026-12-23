package com.tharunsaiputta.lockedin.game.escape

import com.tharunsaiputta.lockedin.game.escape.engine.EscapeEngine
import com.tharunsaiputta.lockedin.game.escape.engine.GameError
import com.tharunsaiputta.lockedin.game.escape.gen.Difficulty
import com.tharunsaiputta.lockedin.game.escape.gen.EscapeGenerator
import com.tharunsaiputta.lockedin.game.escape.gen.SeedCode
import com.tharunsaiputta.lockedin.game.escape.model.EscapeState
import com.tharunsaiputta.lockedin.game.escape.venue.ClassicLab
import com.tharunsaiputta.lockedin.game.escape.venue.Venues
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json

/** Saving a game as JSON and carrying on from it. */
class SavedStateTest {
    @Test
    fun `a game saved after every move plays on exactly as if it had never stopped`() {
        for (venue in Venues.ids) for (difficulty in Difficulty.entries) for (seed in 0 until 25) {
            val generated = EscapeGenerator().generate(SeedCode(seed), venue, difficulty)
            val uninterrupted = EscapeEngine(generated.game)
            var resumed = EscapeEngine(generated.game)
            for (move in generated.solution.moves) {
                val expected = move.play(uninterrupted)
                assertEquals(expected, move.play(resumed))
                resumed = EscapeEngine(generated.game, resumed.state.saveAndLoad())
                assertEquals(uninterrupted.state, resumed.state)
                assertEquals(uninterrupted.availableActions, resumed.availableActions)
            }
            assertTrue(resumed.state.escaped)
        }
    }

    @Test
    fun `score and hint levels survive`() {
        val engine = EscapeEngine(ClassicLab.game)
        engine.askForHint()
        engine.enterCode("0000")
        val resumed = EscapeEngine(ClassicLab.game, engine.state.saveAndLoad())
        assertEquals(85, resumed.state.tally.score)
        assertEquals(2, resumed.askForHint().level)
    }

    @Test
    fun `a state from another game is refused`() {
        val start = EscapeState.start(ClassicLab.game)
        val foreign = listOf(
            start.copy(roomId = "elsewhere"),
            start.copy(inventory = listOf("crowbar")),
            start.copy(spentItems = setOf("crowbar")),
            start.copy(itemsInRooms = mapOf("note" to "elsewhere")),
            start.copy(controls = mapOf("lever" to "up")),
            start.copy(hintLevels = mapOf(99 to 1)),
            start.copy(hintLevels = mapOf(0 to 99)),
        )
        foreign.forEach { state -> assertFailsWith<IllegalArgumentException> { EscapeEngine(ClassicLab.game, state) } }
    }

    @Test
    fun `checking whether escape is possible changes nothing`() {
        val engine = EscapeEngine(ClassicLab.game)
        assertEquals("The way out is still locked.", assertFailsWith<GameError.NotAllowed> { engine.checkCanEscape() }.message)
        engine.enterCode("7419")
        engine.openDoor()
        engine.moveTo("vault")
        engine.answerRiddle("footsteps")
        val before = engine.state
        engine.checkCanEscape()
        assertEquals(before, engine.state)
        engine.escape()
        assertFailsWith<GameError.NotAllowed> { engine.checkCanEscape() }
    }

    private fun EscapeState.saveAndLoad(): EscapeState = Json.decodeFromString(Json.encodeToString(this))
}
