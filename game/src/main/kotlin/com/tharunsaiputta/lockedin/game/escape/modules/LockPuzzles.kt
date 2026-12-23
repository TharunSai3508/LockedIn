package com.tharunsaiputta.lockedin.game.escape.modules

import com.tharunsaiputta.lockedin.game.escape.gen.TextTemplates
import com.tharunsaiputta.lockedin.game.escape.model.Effect
import com.tharunsaiputta.lockedin.game.escape.model.Flags
import com.tharunsaiputta.lockedin.game.escape.model.Keypad
import com.tharunsaiputta.lockedin.game.escape.model.Mechanism
import com.tharunsaiputta.lockedin.game.escape.solve.Reading
import com.tharunsaiputta.lockedin.game.escape.venue.Noun

/** What a lock does when it opens, like "The steel door unlocks." */
internal data class LockGoal(val successMessage: String)

/** A puzzle that opens a door or switches on the riddle. Every room has exactly one. */
internal sealed interface LockPuzzle {
    /** Adds the lock and returns the clue it needs. Its flag is the first of [Built.doneFlags]. */
    fun build(draft: GameDraft, room: RoomDraft, goal: LockGoal): Built

    companion object {
        val byType: Map<PuzzleType, LockPuzzle> = mapOf(
            PuzzleType.COLOUR_ORDER_CODE to ColourOrderCode,
            PuzzleType.CLOCK_SUM_CODE to ClockSumCode,
            PuzzleType.COUNTING_CODE to CountingCode,
            PuzzleType.LEVER_SEQUENCE to LeverSequence,
            PuzzleType.DIAL_LOCK to DialLock,
        )
    }
}

private val colours = listOf("red", "orange", "yellow", "green", "blue", "violet")

/** Adds a keypad for [code]. [clueIds] are the clues that together give the code. */
private fun addKeypad(
    draft: GameDraft,
    room: RoomDraft,
    goal: LockGoal,
    code: String,
    clueIds: Set<String>,
    rule: Need.Clue,
    vagueHint: String,
): Built {
    val flag = Flags.keypadSolved(room.id)
    room.keypad = Keypad(code, "The keypad flashes green. ${goal.successMessage}")
    room.add(Noun("keypad", "A keypad with a small display.", setOf("key pad", "panel"))).apply {
        status = "It wants ${code.length} digits."
        statusAfter(flag, "It glows green.")
    }
    draft.neededFor[flag] = clueIds + rule.id
    return Built(
        need = rule,
        solvedFact = flag,
        doneFlags = setOf(flag),
        hints = listOf(vagueHint, "The clue is: ${rule.text}", "In ${room.name}, enter the code $code."),
    )
}

/** Numbers with colours, and a rule for the order to type them in. */
internal data object ColourOrderCode : LockPuzzle {
    override fun build(draft: GameDraft, room: RoomDraft, goal: LockGoal): Built {
        val rng = draft.rng
        val things = room.venueRoom.shelf.things
        val shelf = room.add(room.venueRoom.shelf)
        val count = draft.difficulty.colourCount

        while (true) {
            val shown = rng.sample(colours, count).zip(rng.sample((1..9).toList(), count))
            val digitOf = shown.toMap()
            val (order, rule) = rng.pick(
                listOf(
                    colours.filter { it in digitOf } to "The $things, in rainbow order.",
                    colours.filter { it in digitOf }.reversed() to "The $things, in rainbow order, but backwards.",
                    digitOf.keys.sorted() to "The $things, in alphabetical order of colour.",
                    rng.shuffled(digitOf.keys.toList()).let { it to "The $things: ${it.joinToString(", then ")}." },
                ),
            )
            val digits = order.map(digitOf::getValue)
            // The code must not be what you'd type without the rule: as shown, or sorted by number.
            if (digits in listOf(shown.map { it.second }, digits.sorted(), digits.sortedDescending())) continue

            val marks = shown.joinToString { (colour, digit) -> "$colour $digit" }
            shelf.details += TextTemplates.colourMarks(rng, count, things, marks)
            val marksId = "marks:${room.id}"
            draft.readings += Reading.OnObject(marksId, shelf.id)
            return addKeypad(
                draft, room, goal, digits.joinToString(""), setOf(marksId), Need.Clue("rule:${room.id}", rule),
                "The numbers on the $things matter, but so does their order.",
            )
        }
    }
}

/** Several clocks, whose hours add up to the code. */
internal data object ClockSumCode : LockPuzzle {
    override fun build(draft: GameDraft, room: RoomDraft, goal: LockGoal): Built {
        val rng = draft.rng
        val count = draft.difficulty.partCount
        // At least 10, so the code always has two digits.
        val hours = generateSequence { List(count) { rng.nextInt(1..12) } }.first { it.sum() >= 10 }
        val clueIds = rng.sample(draft.venue.clocks, count).zip(hours).map { (noun, hour) ->
            val clock = room.add(noun)
            clock.details += TextTemplates.clockTime(rng, hour)
            "clock:${clock.id}".also { draft.readings += Reading.OnObject(it, clock.id) }
        }
        val rule = rng.pick(listOf("Add up the hours on the clocks.", "All the clocks together: what is the sum of the hours?"))
        return addKeypad(
            draft, room, goal, hours.sum().toString(), clueIds.toSet(), Need.Clue("rule:${room.id}", rule),
            "Time has stopped in ${room.name}. Look at every clock.",
        )
    }
}

/** Things to count around the room, and the order to type the counts in. */
internal data object CountingCode : LockPuzzle {
    private const val KINDS = 3

    override fun build(draft: GameDraft, room: RoomDraft, goal: LockGoal): Built {
        val rng = draft.rng
        val things = rng.sample(draft.venue.countables, KINDS)
        val counts = rng.sample((2..9).toList(), KINDS)
        val clueIds = things.map { "count:${room.id}:$it" }

        room.finishers += {
            // Spread the things over what is already in the room, adding objects only if there are too few.
            val hosts = rng.shuffled(room.objects.filter { it.name != "keypad" && it.positions.isEmpty() }).toMutableList()
            if (hosts.size < KINDS) hosts += room.add(room.venueRoom.shelf)
            while (hosts.size < KINDS) hosts += room.takeSurface().second
            things.forEachIndexed { index, thing ->
                hosts[index].details += TextTemplates.counted(rng, counts[index], thing)
                draft.readings += Reading.OnObject(clueIds[index], hosts[index].id)
            }
        }
        val rule = rng.pick(
            listOf(
                "Count the ${things.joinToString(", then the ")}.",
                "How many ${TextTemplates.list(things)}? In that order.",
            ),
        )
        return addKeypad(
            draft, room, goal, counts.joinToString(""), clueIds.toSet(), Need.Clue("rule:${room.id}", rule),
            "Some things in ${room.name} are worth counting.",
        )
    }
}

/** Levers that must all be in the right position. */
internal data object LeverSequence : LockPuzzle {
    private val positions = listOf("up", "middle", "down")

    override fun build(draft: GameDraft, room: RoomDraft, goal: LockGoal): Built {
        val rng = draft.rng
        val flag = Flags.solved("levers:${room.id}")
        val levers = rng.sample(colours, draft.difficulty.partCount).map { colour ->
            room.add(Noun("$colour lever", "A lever with its handle painted $colour.")).apply {
                positions = LeverSequence.positions
                status = "It can be set to up, middle or down."
                statusAfter(flag, "It is locked in place.")
            }
        }
        // Not all the same, or trying one position on every lever would do.
        val settings = generateSequence { levers.map { rng.pick(positions) } }.first { it.distinct().size > 1 }
        draft.mechanisms += Mechanism(
            id = "levers:${room.id}",
            solution = levers.map { it.id }.zip(settings).toMap(),
            message = "The levers lock in place with a clunk. ${goal.successMessage}",
            effect = Effect.None,
        )
        val order = rng.shuffled(levers.zip(settings))
        val diagram = order.joinToString { (lever, setting) -> "${lever.name.removeSuffix(" lever")} $setting" }
        val rule = Need.Clue("rule:${room.id}", "Levers: $diagram.")
        draft.neededFor[flag] = setOf(rule.id)
        return Built(
            need = rule,
            solvedFact = flag,
            doneFlags = setOf(flag),
            hints = listOf(
                "The levers in ${room.name} belong together.",
                "Somewhere it says how to set each lever.",
                "In ${room.name}, set the levers like this: $diagram.",
            ),
        )
    }
}

/** A dial with words on it. Only one is right. */
internal data object DialLock : LockPuzzle {
    private const val WORDS = 6

    override fun build(draft: GameDraft, room: RoomDraft, goal: LockGoal): Built {
        val rng = draft.rng
        val words = rng.sample(draft.venue.dialWords, WORDS)
        val word = rng.pick(words)
        val flag = Flags.solved("dial:${room.id}")
        val dial = room.add(rng.pick(draft.venue.dials)).apply {
            positions = words
            status = "It can be set to ${words.dropLast(1).joinToString()} or ${words.last()}."
            statusAfter(flag, "It is locked at $word.")
        }
        draft.mechanisms +=
            Mechanism("dial:${room.id}", mapOf(dial.id to word), "The ${dial.name} clicks. ${goal.successMessage}", Effect.None)
        val text = rng.pick(listOf("Set the ${dial.name} to $word.", "The ${dial.name} belongs at $word."))
        val rule = Need.Clue("rule:${room.id}", text, DialClue(flag, room.name, dial.name, word))
        draft.neededFor[flag] = setOf(rule.id)
        return Built(
            need = rule,
            solvedFact = flag,
            doneFlags = setOf(flag),
            hints = listOf(
                "One of the words on the ${dial.name} is the right one.",
                "Somewhere there is a clue about the ${dial.name}.",
                "In ${room.name}, set the ${dial.name} to $word.",
            ),
        )
    }
}
