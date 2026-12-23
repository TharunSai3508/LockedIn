package com.tharunsaiputta.lockedin.game.escape.gen

import com.tharunsaiputta.lockedin.game.escape.model.Door
import com.tharunsaiputta.lockedin.game.escape.model.EscapeGame
import com.tharunsaiputta.lockedin.game.escape.model.Flags
import com.tharunsaiputta.lockedin.game.escape.model.HintStep
import com.tharunsaiputta.lockedin.game.escape.model.Riddle
import com.tharunsaiputta.lockedin.game.escape.model.Room
import com.tharunsaiputta.lockedin.game.escape.model.normaliseName
import com.tharunsaiputta.lockedin.game.escape.modules.DraftFailed
import com.tharunsaiputta.lockedin.game.escape.modules.GameDraft
import com.tharunsaiputta.lockedin.game.escape.modules.LockGoal
import com.tharunsaiputta.lockedin.game.escape.modules.LockPuzzle
import com.tharunsaiputta.lockedin.game.escape.modules.PuzzleType
import com.tharunsaiputta.lockedin.game.escape.modules.RoomDraft
import com.tharunsaiputta.lockedin.game.escape.modules.SupportPuzzle
import com.tharunsaiputta.lockedin.game.escape.solve.Clues
import com.tharunsaiputta.lockedin.game.escape.solve.EscapeSolver
import com.tharunsaiputta.lockedin.game.escape.solve.Reading
import com.tharunsaiputta.lockedin.game.escape.solve.Solution
import com.tharunsaiputta.lockedin.game.escape.venue.Venue
import com.tharunsaiputta.lockedin.game.escape.venue.VenueRiddle
import com.tharunsaiputta.lockedin.game.escape.venue.Venues
import com.tharunsaiputta.lockedin.game.rng.SeededRng

/** One puzzle of a generated game. */
data class PlacedPuzzle(val type: PuzzleType, val roomId: String, /** The solver fact that shows it was solved. */ val solvedFact: String)

data class GeneratedGame(
    val seed: SeedCode,
    val difficulty: Difficulty,
    val game: EscapeGame,
    /** In solving order, ending with the riddle. */
    val puzzles: List<PlacedPuzzle>,
    val clues: Clues,
    val solution: Solution,
)

/** Turns a seed into a game. The same seed, venue and difficulty always give the same game. */
class EscapeGenerator(private val solver: EscapeSolver = EscapeSolver()) {

    fun generate(seed: SeedCode, venueId: String, difficulty: Difficulty): GeneratedGame {
        val venue = Venues.get(venueId)
        repeat(MAX_ATTEMPTS) { attempt ->
            val rng = SeededRng(venueId, difficulty.name, seed.value, attempt)
            val built = try {
                build(seed, venue, difficulty, rng)
            } catch (_: DraftFailed) {
                null
            }
            if (built != null && FairnessCheck.problemsWith(built.game, built.puzzles, built.clues, built.solution).isEmpty()) {
                return built
            }
        }
        error("No fair game found for $seed $venueId $difficulty")
    }

    private fun build(seed: SeedCode, venue: Venue, difficulty: Difficulty, rng: SeededRng): GeneratedGame? {
        val draft = GameDraft(venue, difficulty, rng)
        val rooms = rng.sample(venue.rooms, difficulty.roomCount).mapIndexed { index, room -> RoomDraft(index, room, rng) }
        val puzzles = mutableListOf<PlacedPuzzle>()
        val hints = mutableListOf<HintStep>()
        val lockFlags = mutableListOf<String>()

        for (plan in ChainPlanner(difficulty, rng).plan()) {
            val lockRoom = rooms[plan.lockRoom]
            val clueRoom = rooms[plan.clueRoom]
            val isFinale = plan.lockRoom == rooms.lastIndex
            val goal = LockGoal(
                if (isFinale) "The ${venue.terminal.name} lights up." else "The ${lockRoom.venueRoom.door.name} unlocks.",
            )
            val lock = LockPuzzle.byType.getValue(plan.lock).build(draft, lockRoom, goal)
            lockFlags += lock.solvedFact

            // Built from the lock backwards, so both lists are turned round at the end.
            val chainPuzzles = mutableListOf(PlacedPuzzle(plan.lock, lockRoom.id, lock.solvedFact))
            val chainHints = mutableListOf(HintStep(lock.doneFlags, lock.hints))
            var need = lock.need
            var pastFlags = lock.doneFlags
            for (type in plan.supports) {
                val built = SupportPuzzle.byType.getValue(type).build(draft, clueRoom, checkNotNull(need))
                need = built.need
                pastFlags = pastFlags + built.doneFlags
                chainPuzzles += PlacedPuzzle(type, clueRoom.id, built.solvedFact)
                // A note in cipher explains the dial as well, so its hints take the place of the dial's.
                if (type == PuzzleType.CAESAR_NOTE) chainHints.clear()
                chainHints += HintStep(pastFlags, built.hints)
            }
            need?.let { SupportPuzzle.placeInPlainSight(draft, clueRoom, it) }
            puzzles += chainPuzzles.reversed()
            hints += chainHints.reversed()
            if (!isFinale) hints += doorHint(lockRoom, rooms[plan.lockRoom + 1])
        }

        placeRedHerrings(rooms, difficulty.redHerrings, rng)
        rooms.forEach { room -> room.finishers.forEach { it() } }

        val riddle = addFinale(draft, rooms.last(), lockFlags.last())
        puzzles += PlacedPuzzle(PuzzleType.RIDDLE_FINALE, rooms.last().id, Flags.RIDDLE_SOLVED)
        hints += HintStep(
            setOf(Flags.RIDDLE_SOLVED),
            riddle.hints + "The answer is ${riddle.answers.first()}.",
        )
        hints += HintStep(emptySet(), listOf("The ${venue.hatch.name} is unlocked. All that is left is to escape."))

        val game = assemble(draft, rooms, lockFlags, riddle.toRiddle(venue, lockFlags.last()), hints, "${venue.id}-${difficulty.name.lowercase()}-$seed")
            ?: return null
        val clues = Clues(draft.readings.toList(), draft.neededFor.toMap())
        val solution = solver.solve(game, clues) ?: return null
        return GeneratedGame(seed, difficulty, game, puzzles, clues, solution)
    }

    private fun doorHint(room: RoomDraft, next: RoomDraft): HintStep {
        val door = room.venueRoom.door.name
        return HintStep(
            setOf(Flags.visited(next.id)),
            listOf(
                "The way out of ${room.name} is no longer locked.",
                "Go through the $door.",
                "In ${room.name}, open the $door, then move to ${next.name}.",
            ),
        )
    }

    private fun placeRedHerrings(rooms: List<RoomDraft>, count: Int, rng: SeededRng) {
        // Spread them evenly, starting anywhere.
        val order = rng.shuffled(rooms)
        repeat(count) { order[it % order.size].takeRedHerring() }
    }

    private fun addFinale(draft: GameDraft, room: RoomDraft, powerFlag: String) = draft.rng.pick(draft.venue.riddles).also { riddle ->
        val terminal = room.add(draft.venue.terminal)
        terminal.status = "It is dark and does not respond."
        terminal.statusAfter(powerFlag, "It is lit and asks: \"${riddle.question}\"")
        terminal.statusAfter(Flags.RIDDLE_SOLVED, "It says: \"Correct.\"")
        val hatch = room.add(draft.venue.hatch)
        hatch.status = "It is locked. It seems to be linked to the ${terminal.name}."
        hatch.statusAfter(Flags.RIDDLE_SOLVED, "It is unlocked.")
        draft.readings += Reading.OnObject(RIDDLE_QUESTION, terminal.id, afterFlag = powerFlag)
        draft.neededFor[Flags.RIDDLE_SOLVED] = setOf(RIDDLE_QUESTION)
    }

    private fun VenueRiddle.toRiddle(venue: Venue, powerFlag: String) = Riddle(
        question = question,
        answers = answers.toSet(),
        solvedMessage = "Correct. The ${venue.hatch.name} unlocks.",
        strongerHint = hints.last(),
        availableWhen = powerFlag,
        unavailableMessage = "The ${venue.terminal.name} is dark and does not respond.",
        exitName = venue.hatch.name,
    )

    /** Returns null if two things that can be in the same place have the same name. */
    private fun assemble(
        draft: GameDraft,
        rooms: List<RoomDraft>,
        lockFlags: List<String>,
        riddle: Riddle,
        hints: List<HintStep>,
        id: String,
    ): EscapeGame? {
        val builtRooms = rooms.mapIndexed { index, room ->
            val door = if (index == rooms.lastIndex) {
                null
            } else {
                val name = room.venueRoom.door.name
                val lockedMessage = "The $name is locked."
                room.add(room.venueRoom.door).apply {
                    status = "It is locked."
                    statusAfter(lockFlags[index], "It is unlocked.")
                    statusAfter(Flags.doorOpened(room.id), "It stands open.")
                }
                Door(name, unlockedBy = lockFlags[index], lockedMessage = lockedMessage)
            }
            Room(
                id = room.id,
                name = room.venueRoom.name,
                description = room.venueRoom.description,
                // Shuffled, so the order doesn't give away which objects matter.
                objects = draft.rng.shuffled(room.objects.map { it.build() }),
                synonyms = room.venueRoom.synonyms,
                looseItems = draft.rng.shuffled(room.looseItems),
                keypad = room.keypad,
                door = door,
            )
        }

        // "key" is a fine synonym until there are two keys. Drop synonyms that could mean more than one thing.
        val ambiguous = builtRooms.flatMap { room ->
            (room.objects + draft.items).flatMap { it.allNames.distinct() }.groupingBy { it }.eachCount().filterValues { it > 1 }.keys
        }.toSet()
        fun Set<String>.withoutAmbiguous() = filterNot { normaliseName(it) in ambiguous }.toSet()

        val items = draft.items.map { it.copy(synonyms = it.synonyms.withoutAmbiguous()) }
        val finalRooms = builtRooms.map { room ->
            room.copy(objects = room.objects.map { it.copy(synonyms = it.synonyms.withoutAmbiguous()) })
        }
        val hasClash = finalRooms.any { room -> (room.objects + items).map { normaliseName(it.name) }.let { it.size != it.toSet().size } }
        if (hasClash) return null
        return EscapeGame(
            id = id,
            venue = draft.venue.name,
            rooms = finalRooms,
            items = items,
            riddle = riddle,
            hints = hints,
            uses = draft.uses,
            combinations = draft.combinations,
            mechanisms = draft.mechanisms,
        )
    }

    private companion object {
        const val MAX_ATTEMPTS = 50
        const val RIDDLE_QUESTION = "riddle-question"
    }
}
