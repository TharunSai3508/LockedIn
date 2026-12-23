package com.tharunsaiputta.lockedin.game.escape.solve

import com.tharunsaiputta.lockedin.game.escape.TestRooms
import com.tharunsaiputta.lockedin.game.escape.engine.EscapeEngine
import com.tharunsaiputta.lockedin.game.escape.model.Effect
import com.tharunsaiputta.lockedin.game.escape.model.EscapeAction
import com.tharunsaiputta.lockedin.game.escape.model.EscapeGame
import com.tharunsaiputta.lockedin.game.escape.model.Flags
import com.tharunsaiputta.lockedin.game.escape.venue.ClassicLab
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class EscapeSolverTest {
    private val solver = EscapeSolver()
    private val codeClues = Clues(
        readings = listOf(
            Reading.InMessage("order", Flags.used("uv-torch", "wall")),
            Reading.OnObject("books", "bookshelf"),
        ),
        neededFor = mapOf(Flags.keypadSolved("study") to setOf("order", "books")),
    )

    @Test
    fun `solves the classic lab the way it is meant to be solved`() {
        val solution = assertNotNull(solver.solve(ClassicLab.game, codeClues))
        assertEquals(
            listOf(
                "inspect(\"painting\")", "pickUp(\"small key\")", "useItem(\"small key\", \"desk drawer\")", "pickUp(\"UV torch\")",
                "useItem(\"UV torch\", \"wall\")", "inspect(\"bookshelf\")", "enterCode(\"7419\")", "openDoor()",
                "moveTo(\"The vault\")", "answerRiddle(\"footsteps\")", "escape()",
            ).sorted(),
            solution.moves.map { it.toString() }.sorted(),
        )
        assertEscapes(ClassicLab.game, solution)
    }

    @Test
    fun `finds the shortcut when a clue isn't needed`() {
        val solution = assertNotNull(solver.solve(ClassicLab.game, Clues(emptyList(), emptyMap())))
        assertEquals(
            listOf(EscapeAction.ENTER_CODE, EscapeAction.OPEN_DOOR, EscapeAction.MOVE_TO, EscapeAction.ANSWER_RIDDLE, EscapeAction.ESCAPE),
            solution.moves.map { it.action },
        )
    }

    @Test
    fun `takes the shorter of two ways`() {
        val game = ClassicLab.game
        val study = game.rooms.first()
        val withLooseTorch = game.copy(rooms = listOf(study.copy(looseItems = listOf("uv-torch"))) + game.rooms.drop(1))
        val solution = assertNotNull(solver.solve(withLooseTorch, codeClues))
        assertTrue(solution.moves.none { it.arguments.contains("small key") }, solution.moves.toString())
        assertEscapes(withLooseTorch, solution)
    }

    @Test
    fun `reports games that can't be solved`() {
        val game = ClassicLab.game
        val noKey = game.copy(
            rooms = game.rooms.map { room -> room.copy(objects = room.objects.map { it.copy(onInspect = Effect.None) }) },
        )
        assertNull(solver.solve(noKey, codeClues))
        assertNull(solver.solve(game, codeClues.copy(readings = codeClues.readings.take(1))), "a clue is missing")

        // The key is locked in the drawer it opens.
        val keyInDrawer = noKey.copy(uses = noKey.uses.map { it.copy(effect = Effect(reveals = listOf("small-key", "uv-torch"))) })
        assertNull(solver.solve(keyInDrawer, codeClues))
    }

    @Test
    fun `an answer to a riddle without power doesn't count`() {
        val game = TestRooms.workshop.copy(riddle = TestRooms.riddle.copy(availableWhen = "dial-done"))
        val solution = assertNotNull(solver.solve(game, Clues(emptyList(), emptyMap())))
        assertEquals(listOf(EscapeAction.OPERATE, EscapeAction.ANSWER_RIDDLE, EscapeAction.ESCAPE), solution.moves.map { it.action })
        assertEscapes(game, solution)
        assertNull(solver.solve(game.copy(riddle = game.riddle.copy(availableWhen = "never")), Clues(emptyList(), emptyMap())))
    }

    private fun assertEscapes(game: EscapeGame, solution: Solution) {
        val engine = EscapeEngine(game)
        solution.moves.forEach { it.play(engine) }
        assertTrue(engine.state.escaped)
        assertEquals(100, engine.state.tally.score)
    }
}
