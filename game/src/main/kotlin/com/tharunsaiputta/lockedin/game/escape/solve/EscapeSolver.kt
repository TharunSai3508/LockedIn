package com.tharunsaiputta.lockedin.game.escape.solve

import com.tharunsaiputta.lockedin.game.escape.model.Effect
import com.tharunsaiputta.lockedin.game.escape.model.EscapeAction
import com.tharunsaiputta.lockedin.game.escape.model.EscapeGame
import com.tharunsaiputta.lockedin.game.escape.model.Flags

/** The shortest fair way through a game. */
data class Solution(
    val moves: List<Move>,
    /** Everything the player gains along the way: flags, and the facts named in [Facts]. */
    val facts: Set<String>,
)

/** Names for things the solver tracks that aren't engine flags. */
object Facts {
    const val ESCAPED = "escaped"

    fun inRoom(roomId: String) = "room:$roomId"
    fun visible(itemId: String) = "visible:$itemId"
    fun held(itemId: String) = "held:$itemId"
    fun knows(clueId: String) = "clue:$clueId"
}

/**
 * Finds the shortest solution that uses only public actions and only codes, settings and answers the player has the
 * clues for.
 *
 * It works backwards from the exit over the game's own rules, not over every possible input, so it stays fast. It
 * relies on two properties of the engine: progress is never lost, and items are only used up when they are done with.
 */
class EscapeSolver {

    /** Returns null if the game can't be solved. */
    fun solve(game: EscapeGame, clues: Clues): Solution? {
        val steps = stepsOf(game, clues)
        val producers = buildMap<String, MutableList<Step>> {
            steps.forEach { step -> step.gives.forEach { getOrPut(it) { mutableListOf() } += step } }
        }
        val startFacts = setOf(Facts.inRoom(game.rooms.first().id))

        // Usually every fact has one source. More than one means a choice, so try them all and keep the shortest.
        val choices = producers.filter { (fact, sources) -> sources.size > 1 && fact !in startFacts }.keys.toList()
        val combinations = choices.fold(1L) { total, fact -> total * producers.getValue(fact).size }
        check(combinations <= MAX_COMBINATIONS) { "Too many alternative solutions to compare" }

        return (0 until combinations.toInt()).mapNotNull { number ->
            var rest = number
            val chosen = choices.associateWith { fact ->
                val sources = producers.getValue(fact)
                sources[rest % sources.size].also { rest /= sources.size }
            }
            stepsNeeded(startFacts) { fact -> chosen[fact] ?: producers[fact]?.single() }
        }.minByOrNull { needed -> needed.sumOf { it.moves.size } }?.let { inOrder(game, startFacts, it) }
    }

    /** Something a player can do, with what it takes and what it brings. */
    private class Step(
        /** Null if it can be done anywhere. */
        val roomId: String?,
        needs: Set<String>,
        val gives: Set<String>,
        val moves: List<Move>,
    ) {
        val needs = if (roomId == null) needs else needs + Facts.inRoom(roomId)
    }

    private fun stepsOf(game: EscapeGame, clues: Clues): List<Step> = buildList {
        val roomOfObject = game.rooms.flatMap { room -> room.objects.map { it.id to room.id } }.toMap()
        val objectNames = game.rooms.flatMap { it.objects }.associate { it.id to it.name }
        val mechanismRooms = game.mechanisms.associateWith { roomOfObject.getValue(it.solution.keys.first()) }
        fun knowledgeFor(lockFlag: String) = clues.neededFor[lockFlag].orEmpty().map(Facts::knows).toSet()

        /** An effect reveals items in a room, where they can then be picked up or read. */
        fun revealIn(roomId: String, itemIds: List<String>): Set<String> {
            for (itemId in itemIds) {
                val name = game.item(itemId).name
                val visible = setOf(Facts.visible(itemId))
                add(
                    Step(
                        roomId, visible, setOf(Facts.held(itemId), Flags.taken(itemId)),
                        listOf(Move(EscapeAction.PICK_UP, name)),
                    ),
                )
                clues.readings.filterIsInstance<Reading.OnItem>().filter { it.itemId == itemId }.forEach {
                    add(Step(roomId, visible, setOf(Facts.knows(it.clueId)), listOf(Move(EscapeAction.INSPECT, name))))
                }
            }
            return itemIds.map(Facts::visible).toSet()
        }

        fun gains(roomId: String, effect: Effect) = effect.flags + revealIn(roomId, effect.reveals)

        for ((index, room) in game.rooms.withIndex()) {
            if (room.looseItems.isNotEmpty()) {
                add(Step(room.id, emptySet(), revealIn(room.id, room.looseItems), emptyList()))
            }
            for (thing in room.objects.filter { it.onInspect != Effect.None }) {
                val gains = gains(room.id, thing.onInspect)
                add(Step(room.id, emptySet(), gains, listOf(Move(EscapeAction.INSPECT, thing.name))))
            }
            room.keypad?.let { keypad ->
                val flag = Flags.keypadSolved(room.id)
                add(
                    Step(
                        room.id, knowledgeFor(flag), gains(room.id, keypad.effect) + flag,
                        listOf(Move(EscapeAction.ENTER_CODE, keypad.code)),
                    ),
                )
            }
            room.door?.let { door ->
                val gives = setOf(Facts.inRoom(game.rooms[index + 1].id), Flags.doorOpened(room.id))
                add(Step(room.id, setOf(door.unlockedBy), gives, listOf(Move(EscapeAction.OPEN_DOOR))))
            }
        }
        for (use in game.uses) {
            val roomId = roomOfObject.getValue(use.targetId)
            add(
                Step(
                    roomId, setOf(Facts.held(use.itemId)),
                    gains(roomId, use.effect) + Flags.used(use.itemId, use.targetId),
                    listOf(
                        Move(EscapeAction.USE_ITEM, game.item(use.itemId).name, objectNames.getValue(use.targetId)),
                    ),
                ),
            )
        }
        for (pair in game.combinations) {
            add(
                Step(
                    null, setOf(Facts.held(pair.first), Facts.held(pair.second)),
                    setOf(Facts.held(pair.result), Flags.combined(pair.result)),
                    listOf(Move(EscapeAction.COMBINE_ITEMS, game.item(pair.first).name, game.item(pair.second).name)),
                ),
            )
        }
        for ((mechanism, roomId) in mechanismRooms) {
            val flag = Flags.solved(mechanism.id)
            add(
                Step(
                    roomId, knowledgeFor(flag), gains(roomId, mechanism.effect) + flag,
                    mechanism.solution.map { (id, value) -> Move(EscapeAction.OPERATE, objectNames.getValue(id), value) },
                ),
            )
        }
        for (reading in clues.readings) {
            val known = setOf(Facts.knows(reading.clueId))
            when (reading) {
                is Reading.OnObject -> add(
                    Step(
                        roomOfObject.getValue(reading.objectId), setOfNotNull(reading.afterFlag), known,
                        listOf(Move(EscapeAction.INSPECT, objectNames.getValue(reading.objectId))),
                    ),
                )
                is Reading.InMessage -> add(Step(null, setOf(reading.flag), known, emptyList()))
                is Reading.OnItem -> Unit // Added where the item is revealed.
            }
        }
        add(
            Step(
                game.rooms.last().id,
                knowledgeFor(Flags.RIDDLE_SOLVED) + setOfNotNull(game.riddle.availableWhen),
                setOf(Flags.RIDDLE_SOLVED),
                listOf(Move(EscapeAction.ANSWER_RIDDLE, game.riddle.answers.first())),
            ),
        )
        add(Step(null, setOf(Flags.RIDDLE_SOLVED), setOf(Facts.ESCAPED), listOf(Move(EscapeAction.ESCAPE))))
    }

    /** Follows the needs back from the exit. Returns null if something is missing or needs itself. */
    private fun stepsNeeded(startFacts: Set<String>, sourceOf: (String) -> Step?): Set<Step>? {
        val done = LinkedHashSet<Step>()
        val inProgress = HashSet<Step>()

        fun reach(fact: String): Boolean {
            if (fact in startFacts) return true
            val step = sourceOf(fact) ?: return false
            if (step in done) return true
            if (!inProgress.add(step)) return false
            if (!step.needs.all(::reach)) return false
            inProgress -= step
            done += step
            return true
        }
        return if (reach(Facts.ESCAPED)) done else null
    }

    /** Puts the steps in a playable order, staying in a room while there is something to do. */
    private fun inOrder(game: EscapeGame, startFacts: Set<String>, needed: Set<Step>): Solution {
        val roomIds = game.rooms.map { it.id }
        val remaining = needed.toMutableList()
        val facts = startFacts.toMutableSet()
        val moves = mutableListOf<Move>()
        val seen = mutableSetOf<Pair<String, Move>>()
        var here = roomIds.first()
        while (remaining.isNotEmpty()) {
            val ready = remaining.filter { facts.containsAll(it.needs) }
            val next = ready.firstOrNull { it.roomId == null || it.roomId == here }
                ?: ready.minBy { roomIds.indexOf(it.roomId) }
            if (next.roomId != null && next.roomId != here) {
                here = next.roomId
                moves += Move(EscapeAction.MOVE_TO, game.rooms[roomIds.indexOf(here)].name)
            }
            // One look at an object shows everything about it, unless it changes later.
            val isPlainLook = next.needs == setOf(Facts.inRoom(here)) && next.moves.all { it.action == EscapeAction.INSPECT }
            if (!isPlainLook || seen.addAll(next.moves.map { here to it })) moves += next.moves
            facts += next.gives
            remaining -= next
        }
        return Solution(moves, facts)
    }

    private companion object {
        const val MAX_COMBINATIONS = 1024L
    }
}
