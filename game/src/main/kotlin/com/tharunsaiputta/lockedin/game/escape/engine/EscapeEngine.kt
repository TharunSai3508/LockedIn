package com.tharunsaiputta.lockedin.game.escape.engine

import com.tharunsaiputta.lockedin.game.escape.model.ActionResult
import com.tharunsaiputta.lockedin.game.escape.model.Board
import com.tharunsaiputta.lockedin.game.escape.model.BoardObject
import com.tharunsaiputta.lockedin.game.escape.model.Effect
import com.tharunsaiputta.lockedin.game.escape.model.EscapeAction
import com.tharunsaiputta.lockedin.game.escape.model.EscapeGame
import com.tharunsaiputta.lockedin.game.escape.model.EscapeState
import com.tharunsaiputta.lockedin.game.escape.model.Exit
import com.tharunsaiputta.lockedin.game.escape.model.Flags
import com.tharunsaiputta.lockedin.game.escape.model.GameSummary
import com.tharunsaiputta.lockedin.game.escape.model.Hint
import com.tharunsaiputta.lockedin.game.escape.model.InventoryItem
import com.tharunsaiputta.lockedin.game.escape.model.Item
import com.tharunsaiputta.lockedin.game.escape.model.ItemDetail
import com.tharunsaiputta.lockedin.game.escape.model.Named
import com.tharunsaiputta.lockedin.game.escape.model.ObjectStatus
import com.tharunsaiputta.lockedin.game.escape.model.Progress
import com.tharunsaiputta.lockedin.game.escape.model.Room
import com.tharunsaiputta.lockedin.game.escape.model.RoomObject
import com.tharunsaiputta.lockedin.game.escape.model.RoomView
import com.tharunsaiputta.lockedin.game.escape.model.Scoring
import com.tharunsaiputta.lockedin.game.escape.model.normaliseName

/**
 * Plays one [EscapeGame].
 *
 * The engine is the only judge of what is legal. Every action checks the rules itself and throws a [GameError] for
 * an illegal move, whether or not [availableActions] lists it.
 *
 * Not thread-safe: callers must make one call at a time.
 *
 * @param startState where to continue from, for example a saved game. It must belong to [game].
 */
class EscapeEngine(val game: EscapeGame, startState: EscapeState = EscapeState.start(game)) {

    var state: EscapeState = startState
        private set

    init {
        requireBelongsToGame(startState)
    }

    /** The actions worth offering right now. This is a hint for callers, not a rule check. */
    val availableActions: Set<EscapeAction>
        get() = availableActions(state)

    /** Starts the same game again from the beginning. */
    fun reset() {
        state = EscapeState.start(game)
    }

    /** The current room for a screen. Never counts as a move, and still works after the game is over. */
    fun board(): Board {
        val view = viewOf(room)
        return Board(
            roomName = view.name,
            roomNumber = view.roomNumber,
            roomCount = view.roomCount,
            objects = room.objects.map { BoardObject(it.name, statusOf(it), it.positions, state.controls[it.id]) },
            items = view.items,
            inventory = inventory(),
            exits = view.exits,
            wantsCode = room.keypad != null && Flags.keypadSolved(room.id) !in state.flags,
        )
    }

    /** Never counts as a move, and still works after the game is over. */
    fun progress(): Progress {
        val done = game.hints.count { step -> step.doneWhenAny.any { it in state.flags } }
        return Progress(if (state.escaped) game.hints.size else done, game.hints.size)
    }

    private fun statusOf(target: RoomObject): ObjectStatus {
        val flags = state.flags
        val door = room.door?.takeIf { normaliseName(it.name) in target.allNames }
        val finishedUse = game.uses.firstOrNull {
            it.targetId == target.id && Flags.used(it.itemId, it.targetId) in flags
        }
        return when {
            door != null && Flags.doorOpened(room.id) in flags -> ObjectStatus.OPEN
            door != null && door.unlockedBy in flags -> ObjectStatus.UNLOCKED
            door != null -> ObjectStatus.LOCKED
            target.name == game.riddle.exitName ->
                if (Flags.RIDDLE_SOLVED in flags) ObjectStatus.UNLOCKED else ObjectStatus.LOCKED
            game.mechanisms.any { target.id in it.solution && Flags.solved(it.id) in flags } -> ObjectStatus.SET
            finishedUse != null ->
                if (finishedUse.effect.reveals.isEmpty()) ObjectStatus.REVEALED else ObjectStatus.OPENED
            Flags.inspected(target.id) in flags -> ObjectStatus.INSPECTED
            else -> ObjectStatus.UNSEEN
        }
    }

    // --- Looking -------------------------------------------------------------------------------------------------

    fun lookAround(): RoomView {
        requireInProgress()
        return viewOf(room)
    }

    fun inspect(target: String): ItemDetail {
        requireInProgress()
        requireText(target, "Say what to inspect.")

        (visibleItems.find(target) ?: carriedItems.find(target))?.let { item ->
            state = state.withFlag(Flags.inspected(item.id))
            return ItemDetail(item.name, item.description, emptyList())
        }
        val found = room.objects.find(target) ?: throw notHere(target)

        val before = state
        state = state.with(found.onInspect).withFlag(Flags.inspected(found.id))
        val newItems = (state.itemsInRooms.keys - before.itemsInRooms.keys).map { game.item(it).name }
        return ItemDetail(found.name, describe(found), newItems)
    }

    fun getInventory(): List<InventoryItem> {
        requireInProgress()
        return inventory()
    }

    private fun inventory(): List<InventoryItem> =
        carriedItems.map { InventoryItem(it.name, it.description, isSpent = it.id in state.spentItems) }

    // --- Items ---------------------------------------------------------------------------------------------------

    fun pickUp(item: String): ActionResult = act {
        requireText(item, "Say what to pick up.")
        val found = visibleItems.find(item)
        if (found == null) {
            carriedItems.find(item)?.let { throw GameError.NotAllowed("You already have the ${it.name}.") }
            room.objects.find(item)?.let { throw GameError.NotAllowed("The ${it.name} can't be picked up.") }
            throw notHere(item)
        }
        val next = state.copy(
            inventory = state.inventory + found.id,
            itemsInRooms = state.itemsInRooms - found.id,
        ).withFlag(Flags.taken(found.id))
        next to "You pick up the ${found.name}."
    }

    fun useItem(item: String, target: String): ActionResult = act {
        requireText(item, "Say which item to use.")
        requireText(target, "Say what to use it on.")
        val held = carriedItems.find(item) ?: throw notCarried(item)
        val found = room.objects.find(target) ?: throw notHere(target)

        val use = game.uses.firstOrNull { it.itemId == held.id && it.targetId == found.id }
        val doneFlag = Flags.used(held.id, found.id)
        when {
            use == null -> state to "Using the ${held.name} on the ${found.name} does nothing."
            doneFlag in state.flags -> state to "You have already used the ${held.name} on the ${found.name}."
            else -> {
                val spent = if (use.spendsItem) state.spentItems + held.id else state.spentItems
                state.copy(spentItems = spent).with(use.effect).withFlag(doneFlag) to use.message
            }
        }
    }

    fun combineItems(first: String, second: String): ActionResult = act {
        requireText(first, "Name two items to combine.")
        requireText(second, "Name two items to combine.")
        val a = carriedItems.find(first) ?: throw notCarried(first)
        val b = carriedItems.find(second) ?: throw notCarried(second)
        if (a.id == b.id) throw GameError.InvalidInput("Name two different items to combine.")

        val match = game.combinations.firstOrNull { setOf(it.first, it.second) == setOf(a.id, b.id) }
        if (match == null) {
            state to "The ${a.name} and the ${b.name} don't fit together."
        } else {
            state.copy(inventory = state.inventory - a.id - b.id + match.result)
                .withFlag(Flags.combined(match.result)) to match.message
        }
    }

    // --- Locks ---------------------------------------------------------------------------------------------------

    fun operate(target: String, value: String): ActionResult = act {
        requireText(target, "Say what to operate.")
        val control = room.objects.find(target) ?: throw notHere(target)
        if (control.positions.isEmpty()) throw GameError.NotAllowed("The ${control.name} can't be operated.")
        val position = control.positions.firstOrNull { it.equals(value.trim(), ignoreCase = true) }
            ?: throw GameError.InvalidInput("The ${control.name} can be set to: ${control.positions.joinToString()}.")

        val mechanism = game.mechanisms.firstOrNull { control.id in it.solution }
            ?: return@act state to "The ${control.name} moves to $position. Nothing else happens."
        if (Flags.solved(mechanism.id) in state.flags) {
            throw GameError.NotAllowed("The ${control.name} is already set correctly.")
        }

        val controls = state.controls + (control.id to position)
        val set = controls.filterKeys { it in mechanism.solution }
        when {
            set.size < mechanism.solution.size ->
                state.copy(controls = controls) to "The ${control.name} is now at $position."
            set == mechanism.solution ->
                state.copy(controls = controls - set.keys).with(mechanism.effect)
                    .withFlag(Flags.solved(mechanism.id)) to mechanism.message
            else -> {
                val tally = state.tally.minus(Scoring.WRONG_COMBINATION)
                val next = state.copy(
                    controls = controls - set.keys,
                    tally = tally.copy(wrongCombinations = tally.wrongCombinations + 1),
                )
                next to if (set.size == 1) "Nothing happens. The ${control.name} springs back." else
                    "Nothing happens. All ${set.size} controls spring back."
            }
        }
    }

    fun enterCode(code: String): ActionResult = act {
        val keypad = room.keypad ?: throw GameError.NotAllowed("There is no keypad in this room.")
        val solvedFlag = Flags.keypadSolved(room.id)
        if (solvedFlag in state.flags) throw GameError.NotAllowed("The keypad has already accepted the code.")

        val digits = code.filterNot { it.isWhitespace() || it == '-' }
        if (digits.length != keypad.code.length || digits.any { it !in '0'..'9' }) {
            throw GameError.InvalidInput("The keypad wants ${keypad.code.length} digits.")
        }
        if (digits == keypad.code) {
            state.with(keypad.effect).withFlag(solvedFlag) to keypad.message
        } else {
            val tally = state.tally.minus(Scoring.WRONG_CODE)
            state.copy(tally = tally.copy(wrongCodes = tally.wrongCodes + 1)) to "The keypad flashes red. Wrong code."
        }
    }

    // --- Moving on -----------------------------------------------------------------------------------------------

    fun openDoor(): ActionResult = act {
        val door = room.door ?: throw GameError.NotAllowed("There is no door to open in this room.")
        val openedFlag = Flags.doorOpened(room.id)
        if (openedFlag in state.flags) throw GameError.NotAllowed("The ${door.name} is already open.")
        if (door.unlockedBy !in state.flags) throw GameError.NotAllowed(door.lockedMessage)
        state.withFlag(openedFlag) to "The ${door.name} opens. It leads to: ${game.rooms[roomIndex + 1].name}."
    }

    fun moveTo(room: String): ActionResult = act {
        requireText(room, "Say which room to go to.")
        val current = roomIndex
        val target = game.rooms.indexOfFirst { normaliseName(room) in it.allNames }
        // Rooms beyond the next door haven't been mentioned to the player yet.
        val isKnown = target != -1 && (target <= current + 1 || isReachable(current, target))
        if (!isKnown) {
            val known = viewOf(this.room).exits.joinToString { it.leadsTo }.ifEmpty { "nowhere" }
            throw GameError.NotFound("There is no way to ${quote(room)} from here. Exits lead to: $known.")
        }
        val destination = game.rooms[target]
        if (target == current) throw GameError.NotAllowed("You are already there: ${destination.name}.")
        if (!isReachable(current, target)) {
            throw GameError.NotAllowed("The way there is closed: ${destination.name}.")
        }
        state.copy(roomId = destination.id).withFlag(Flags.visited(destination.id)) to
            "You are now in: ${destination.name}. ${destination.description}"
    }

    fun answerRiddle(answer: String): ActionResult = act {
        if (!isFinale) throw GameError.NotAllowed("There is no riddle to answer in this room.")
        if (!isRiddleAvailable(state)) throw GameError.NotAllowed(game.riddle.unavailableMessage)
        if (Flags.RIDDLE_SOLVED in state.flags) throw GameError.NotAllowed("The riddle is already solved.")
        requireText(answer, "Give an answer to the riddle.")

        if (normaliseName(answer) in game.riddle.answers.map(::normaliseName)) {
            state.withFlag(Flags.RIDDLE_SOLVED) to game.riddle.solvedMessage
        } else {
            val lower = state.tally.minus(Scoring.WRONG_RIDDLE_ANSWER)
            val tally = lower.copy(wrongRiddleAnswers = lower.wrongRiddleAnswers + 1)
            val help = if (tally.wrongRiddleAnswers >= Scoring.RIDDLE_ANSWERS_BEFORE_HINT) {
                " ${game.riddle.strongerHint}"
            } else {
                ""
            }
            state.copy(tally = tally) to "That is not the answer.$help"
        }
    }

    /** Throws the error that [escape] would throw, without escaping. Lets a caller ask for approval first. */
    fun checkCanEscape() {
        requireInProgress()
        if (Flags.RIDDLE_SOLVED !in state.flags) throw GameError.NotAllowed("The way out is still locked.")
    }

    fun escape(): GameSummary {
        checkCanEscape()
        state = state.copy(escaped = true)
        return GameSummary("You escaped with ${state.tally.score} points.", state.tally)
    }

    // --- Hints ---------------------------------------------------------------------------------------------------

    /** Gives the next hint for the current step. Once the last level is reached, repeating it is free. */
    fun askForHint(): Hint {
        requireInProgress()
        // With every step done only the last one can still help, for example "escape".
        val index = game.hints.indexOfFirst { step -> step.doneWhenAny.none { it in state.flags } }
            .takeIf { it != -1 } ?: game.hints.lastIndex
        val levels = game.hints[index].levels
        val bought = state.hintLevels[index] ?: 0
        if (bought == levels.size) return Hint(levels.last(), bought, levels.size, cost = 0, state.tally.score)

        val scoreBefore = state.tally.score
        val tally = state.tally.minus(Scoring.HINT)
        state = state.copy(
            hintLevels = state.hintLevels + (index to bought + 1),
            tally = tally.copy(hintsUsed = tally.hintsUsed + 1),
        )
        return Hint(levels[bought], bought + 1, levels.size, scoreBefore - tally.score, tally.score)
    }

    // --- Helpers -------------------------------------------------------------------------------------------------

    private val roomIndex: Int get() = game.rooms.indexOfFirst { it.id == state.roomId }
    private val room: Room get() = game.rooms[roomIndex]
    private val isFinale: Boolean get() = roomIndex == game.rooms.lastIndex
    private val carriedItems: List<Item> get() = state.inventory.map(game::item)
    private val visibleItems: List<Item>
        get() = state.itemsInRooms.filterValues { it == state.roomId }.keys.map(game::item)

    /** Runs one action. [move] returns the next state and a message, or throws and leaves the game untouched. */
    private inline fun act(move: () -> Pair<EscapeState, String>): ActionResult {
        requireInProgress()
        val before = state
        val (after, message) = move()
        state = after
        val actionsBefore = availableActions(before)
        val actionsAfter = availableActions(after)
        return ActionResult(
            message = message,
            stateChanged = after.copy(tally = before.tally) != before,
            newlyUnlocked = actionsAfter - actionsBefore,
            newlyLocked = actionsBefore - actionsAfter,
            score = after.tally.score,
        )
    }

    private fun availableActions(state: EscapeState): Set<EscapeAction> {
        if (state.escaped) return emptySet()
        val room = game.rooms.first { it.id == state.roomId }
        val riddleSolved = Flags.RIDDLE_SOLVED in state.flags
        return buildSet {
            addAll(EscapeAction.alwaysAvailable)
            if (room.door != null && room.door.unlockedBy in state.flags && Flags.doorOpened(room.id) !in state.flags) {
                add(EscapeAction.OPEN_DOOR)
            }
            if (game.rooms.any { Flags.doorOpened(it.id) in state.flags }) add(EscapeAction.MOVE_TO)
            if (room.id == game.rooms.last().id && isRiddleAvailable(state) && !riddleSolved) {
                add(EscapeAction.ANSWER_RIDDLE)
            }
            if (riddleSolved) add(EscapeAction.ESCAPE)
        }
    }

    private fun isRiddleAvailable(state: EscapeState): Boolean =
        game.riddle.availableWhen?.let { it in state.flags } ?: true

    private fun viewOf(room: Room): RoomView {
        val index = game.rooms.indexOf(room)
        val exits = listOf(index - 1, index + 1).filter { it in game.rooms.indices }
            .map { Exit(game.rooms[it].name, isOpen = isReachable(index, it)) }
        return RoomView(
            name = room.name,
            description = room.description,
            roomNumber = index + 1,
            roomCount = game.rooms.size,
            objects = room.objects.map { it.name },
            items = visibleItems.map { it.name },
            exits = exits,
        )
    }

    /** True if every door between the two rooms is open. */
    private fun isReachable(from: Int, to: Int): Boolean =
        (minOf(from, to) until maxOf(from, to)).all { Flags.doorOpened(game.rooms[it].id) in state.flags }

    private fun describe(target: RoomObject): String =
        target.laterDescriptions.lastOrNull { it.whenFlag in state.flags }?.text ?: target.description

    private fun EscapeState.withFlag(flag: String) = copy(flags = flags + flag)

    /** Applies [effect]. An item is only ever revealed once, so looking again can't duplicate it. */
    private fun EscapeState.with(effect: Effect): EscapeState {
        val newItems = effect.reveals.filter { it !in itemsInRooms && Flags.taken(it) !in flags }
        return copy(flags = flags + effect.flags, itemsInRooms = itemsInRooms + newItems.associateWith { roomId })
    }

    private fun <T : Named> List<T>.find(name: String): T? {
        val wanted = normaliseName(name)
        return firstOrNull { wanted in it.allNames }
    }

    private fun requireBelongsToGame(state: EscapeState) {
        val roomIds = game.rooms.map { it.id }.toSet()
        val itemIds = game.items.map { it.id }.toSet()
        val objectIds = game.rooms.flatMap { room -> room.objects.map { it.id } }.toSet()
        require(state.roomId in roomIds && roomIds.containsAll(state.itemsInRooms.values)) { "Unknown room in state" }
        require(itemIds.containsAll(state.inventory + state.spentItems + state.itemsInRooms.keys)) { "Unknown item in state" }
        require(objectIds.containsAll(state.controls.keys)) { "Unknown control in state" }
        require(state.hintLevels.all { (step, level) -> level in 0..(game.hints.getOrNull(step)?.levels?.size ?: -1) }) {
            "Unknown hint in state"
        }
    }

    private fun requireInProgress() {
        if (state.escaped) throw GameError.NotAllowed("This game is over.")
    }

    private fun requireText(text: String, message: String) {
        if (normaliseName(text).isEmpty()) throw GameError.InvalidInput(message)
    }

    private fun notHere(name: String): GameError {
        val visible = (room.objects + visibleItems).joinToString { it.name }
        return GameError.NotFound("There is no ${quote(name)} here. You see: $visible.")
    }

    private fun notCarried(name: String): GameError {
        val carried = carriedItems.joinToString { it.name }.ifEmpty { "nothing" }
        return GameError.NotFound("You are not carrying ${quote(name)}. You have: $carried.")
    }

    private fun quote(input: String) = "\"${input.trim().take(MAX_QUOTED_INPUT)}\""

    private companion object {
        /** Keeps error messages short when the input is not. */
        const val MAX_QUOTED_INPUT = 40
    }
}
