package com.tharunsaiputta.lockedin.game.escape.gen

import com.tharunsaiputta.lockedin.game.escape.engine.EscapeEngine
import com.tharunsaiputta.lockedin.game.escape.engine.GameError
import com.tharunsaiputta.lockedin.game.escape.model.EscapeAction
import com.tharunsaiputta.lockedin.game.escape.modules.PuzzleType
import com.tharunsaiputta.lockedin.game.escape.solve.Reading
import com.tharunsaiputta.lockedin.game.escape.venue.Venues
import org.junit.jupiter.api.DynamicTest
import org.junit.jupiter.api.TestFactory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.measureTimedValue

class EscapeGeneratorTest {
    private val generator = EscapeGenerator()

    @TestFactory
    fun `1000 seeds are solvable, fair, fast and different`() = forEverySetting { venue, difficulty ->
        repeat(50) { generator.generate(SeedCode(it), venue, difficulty) } // Warm up, so the timing is fair.

        val contents = HashSet<Any>()
        for (seed in seeds) {
            val (generated, time) = measureTimedValue { generator.generate(seed, venue, difficulty) }
            assertTrue(time < 200.milliseconds, "$seed took $time")
            checkShape(generated)
            playSolution(generated)
            assertEquals(ClueReader.lockAnswers(generated.game), ClueReader(generated.game).answersFromText(), seed.toString())
            contents += generated.game.copy(id = "")
        }
        assertTrue(contents.size >= seeds.size * 95 / 100, "Only ${contents.size} of ${seeds.size} games are different")
    }

    @TestFactory
    fun `the same seed gives an identical game`() = forEverySetting { venue, difficulty ->
        for (seed in seeds.take(100)) {
            val first = generator.generate(seed, venue, difficulty)
            val second = EscapeGenerator().generate(seed, venue, difficulty)
            assertEquals(first.toString(), second.toString())
        }
    }

    @TestFactory
    fun `hints alone lead to the exit`() = forEverySetting { venue, difficulty ->
        for (seed in seeds.take(100)) {
            val generated = generator.generate(seed, venue, difficulty)
            assertTrue(HintFollower(generated.game).escapes(), seed.toString())
        }
    }

    @Test
    fun `every puzzle type turns up in every venue`() {
        for (venue in Venues.ids) {
            val types = seeds.take(200).flatMap { generator.generate(it, venue, Difficulty.HARD).puzzles }.map { it.type }.toSet()
            assertEquals(PuzzleType.entries.toSet(), types, venue)
        }
    }

    @Test
    fun `hard games have a clue in an earlier room`() {
        for (seed in seeds.take(200)) {
            val (_, _, game, _, clues) = generator.generate(seed, "lab", Difficulty.HARD)
            val roomOfObject = game.rooms.flatMapIndexed { index, room -> room.objects.map { it.id to index } }.toMap()
            val roomOfItem = buildMap {
                game.rooms.forEachIndexed { index, room ->
                    (room.looseItems + room.objects.flatMap { it.onInspect.reveals }).forEach { put(it, index) }
                }
                game.uses.forEach { use -> use.effect.reveals.forEach { put(it, roomOfObject.getValue(use.targetId)) } }
            }
            val roomOfClue = clues.readings.associate { reading ->
                reading.clueId to when (reading) {
                    is Reading.OnObject -> roomOfObject.getValue(reading.objectId)
                    is Reading.OnItem -> roomOfItem.getValue(reading.itemId)
                    is Reading.InMessage -> roomOfObject.getValue(reading.flag.substringAfter(">"))
                }
            }
            val locks = game.rooms.map { it.door?.unlockedBy ?: game.riddle.availableWhen!! }
            val remote = locks.withIndex().count { (index, flag) ->
                clues.neededFor.getValue(flag).any { roomOfClue.getValue(it) < index }
            }
            assertEquals(1, remote, seed.toString())
        }
    }

    @Test
    fun `the riddle can't be answered before the last lock is open`() {
        for (seed in seeds.take(100)) {
            val generated = generator.generate(seed, "manor", Difficulty.EASY)
            val engine = EscapeEngine(generated.game)
            val answer = generated.game.riddle.answers.first()
            assertTrue(EscapeAction.ANSWER_RIDDLE !in engine.availableActions)
            assertFailsWith<GameError.NotAllowed> { engine.answerRiddle(answer) }
            assertEquals(100, engine.state.tally.score)
        }
    }

    @Test
    fun `seed codes are four hex characters`() {
        assertEquals("#4F2A", SeedCode(0x4F2A).toString())
        assertEquals("#000A", SeedCode(10).toString())
        for (text in listOf("4f2a", "#4F2A", " 4F2a ")) assertEquals(SeedCode(0x4F2A), SeedCode.parse(text))
        for (text in listOf("", "4F2", "4F2AA", "XYZ1", "-F2A", "##F2A")) assertEquals(null, SeedCode.parse(text), text)
        assertFailsWith<IllegalArgumentException> { SeedCode(0x10000) }
    }

    private fun checkShape(generated: GeneratedGame) {
        val (_, difficulty, game, puzzles) = generated
        assertEquals(difficulty.roomCount, game.rooms.size)
        assertEquals(difficulty.puzzleCount, puzzles.size)
        assertEquals(PuzzleType.RIDDLE_FINALE, puzzles.last().type)
        puzzles.zipWithNext { a, b -> assertTrue(a.type != b.type, "${generated.seed}: ${a.type} twice in a row") }
        val problems = FairnessCheck.problemsWith(game, puzzles, generated.clues, generated.solution)
        assertEquals(emptyList(), problems, generated.seed.toString())
    }

    /** Plays the solver's moves through the real engine. None may fail, cost points or do nothing. */
    private fun playSolution(generated: GeneratedGame) {
        val engine = EscapeEngine(generated.game)
        for (move in generated.solution.moves) {
            val before = engine.state
            move.play(engine)
            assertTrue(engine.state != before, "${generated.seed}: $move did nothing")
        }
        assertTrue(engine.state.escaped, generated.seed.toString())
        assertEquals(100, engine.state.tally.score, generated.seed.toString())
    }

    private fun forEverySetting(test: (String, Difficulty) -> Unit): List<DynamicTest> = Venues.ids.flatMap { venue ->
        Difficulty.entries.map { DynamicTest.dynamicTest("$venue $it") { test(venue, it) } }
    }

    private companion object {
        /** Spread over the whole range of seeds. */
        val seeds = List(1000) { SeedCode(it * 65) }
    }
}
