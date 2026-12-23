package com.tharunsaiputta.lockedin.game.escape.model

/**
 * Everything that defines one escape game: rooms, items, puzzles and text. It never changes during play.
 *
 * Rooms are in order. Play starts in the first one and the riddle is in the last one.
 *
 * Puzzles are linked by flags, plain strings that are set as things happen. The engine sets the ones in [Flags]
 * itself; an [Effect] can set others.
 */
data class EscapeGame(
    val id: String,
    val venue: String,
    val rooms: List<Room>,
    val items: List<Item>,
    val riddle: Riddle,
    val hints: List<HintStep>,
    val uses: List<ItemUse> = emptyList(),
    val combinations: List<Combination> = emptyList(),
    val mechanisms: List<Mechanism> = emptyList(),
) {
    private val itemsById = items.associateBy { it.id }

    fun item(id: String): Item = itemsById.getValue(id)

    init {
        validate()
    }

    /** Catches mistakes in hand-written and generated games before anyone can play them. */
    private fun validate() {
        require(rooms.isNotEmpty()) { "A game needs at least one room" }
        requireUnique("room id", rooms.map { it.id })
        requireUnique("object id", rooms.flatMap { room -> room.objects.map { it.id } })
        requireUnique("item id", items.map { it.id })

        rooms.forEachIndexed { index, room ->
            val isLast = index == rooms.lastIndex
            require((room.door == null) == isLast) { "Every room except the last needs a door: ${room.id}" }
            room.keypad?.let { keypad ->
                require(keypad.code.isNotEmpty() && keypad.code.all { it in '0'..'9' }) { "Bad code in ${room.id}" }
            }
            // Any item can end up in any room's view, so its names must not clash with that room's objects.
            requireUnique(
                "name in ${room.id}",
                room.objects.flatMap { it.allNames.distinct() } + items.flatMap { it.allNames.distinct() },
            )
        }
        requireUnique("room name", rooms.flatMap { it.allNames.distinct() })

        val objectsById = rooms.flatMap { it.objects }.associateBy { it.id }
        val revealed = rooms.flatMap { room -> room.looseItems + room.objects.flatMap { it.onInspect.reveals } } +
            rooms.mapNotNull { it.keypad }.flatMap { it.effect.reveals } +
            uses.flatMap { it.effect.reveals } + mechanisms.flatMap { it.effect.reveals }
        val usedItems = uses.map { it.itemId } + combinations.flatMap { listOf(it.first, it.second, it.result) }
        (revealed + usedItems).forEach { require(it in itemsById) { "Unknown item: $it" } }
        uses.forEach { require(it.targetId in objectsById) { "Unknown object: ${it.targetId}" } }
        mechanisms.forEach { mechanism ->
            require(mechanism.solution.isNotEmpty()) { "A mechanism needs at least one control" }
            mechanism.solution.forEach { (objectId, value) ->
                val accepted = objectsById[objectId]?.positions.orEmpty()
                require(value in accepted) { "$objectId can't be set to $value" }
            }
        }
        requireUnique("control", mechanisms.flatMap { it.solution.keys })
        require(riddle.answers.isNotEmpty()) { "The riddle needs an answer" }
        require(riddle.exitName == null || rooms.last().objects.any { it.name == riddle.exitName }) {
            "Unknown exit: ${riddle.exitName}"
        }
        require(hints.isNotEmpty() && hints.all { it.levels.isNotEmpty() }) { "Every hint step needs text" }
    }

    private fun requireUnique(what: String, values: List<String>) {
        val repeated = values.groupingBy { it }.eachCount().filterValues { it > 1 }.keys
        require(repeated.isEmpty()) { "Repeated $what: $repeated" }
    }
}

/** Something the player can refer to by [name] or by one of its [synonyms]. */
interface Named {
    val name: String
    val synonyms: Set<String>

    /** Every accepted name, in the form that player input is compared with. */
    val allNames: List<String> get() = (listOf(name) + synonyms).map(::normaliseName)
}

data class Room(
    val id: String,
    override val name: String,
    val description: String,
    val objects: List<RoomObject>,
    override val synonyms: Set<String> = emptySet(),
    /** Items lying in plain view at the start. */
    val looseItems: List<String> = emptyList(),
    val keypad: Keypad? = null,
    /** The way to the next room. Only the last room has none. */
    val door: Door? = null,
) : Named

data class RoomObject(
    val id: String,
    override val name: String,
    val description: String,
    override val synonyms: Set<String> = emptySet(),
    /** Replacement descriptions. The last one whose flag is set wins. */
    val laterDescriptions: List<LaterDescription> = emptyList(),
    val onInspect: Effect = Effect.None,
    /** What a lever, dial or switch can be set to. Empty for anything that can't be operated. */
    val positions: List<String> = emptyList(),
) : Named

data class LaterDescription(val whenFlag: String, val text: String)

data class Item(
    val id: String,
    override val name: String,
    val description: String,
    override val synonyms: Set<String> = emptySet(),
) : Named

/** What happens when a puzzle step succeeds. */
data class Effect(
    val flags: Set<String> = emptySet(),
    /** Items that become visible in the current room. */
    val reveals: List<String> = emptyList(),
) {
    companion object {
        val None = Effect()
    }
}

/** Carrying [itemId] and using it on [targetId] does something. */
data class ItemUse(
    val itemId: String,
    val targetId: String,
    val message: String,
    val effect: Effect = Effect.None,
    /** True if the item has no further use, like a key in its lock. */
    val spendsItem: Boolean = false,
)

/** Two carried items that join into a third. The order doesn't matter. */
data class Combination(val first: String, val second: String, val result: String, val message: String)

data class Keypad(val code: String, val message: String, val effect: Effect = Effect.None)

/** The door opens once [unlockedBy] is set. */
data class Door(val name: String, val unlockedBy: String, val lockedMessage: String)

/**
 * One or more controls that must all be set correctly.
 *
 * It is checked once every control has been set, in any order. A wrong combination resets all of them.
 */
data class Mechanism(
    val id: String,
    /** Object id to the position it must be in. */
    val solution: Map<String, String>,
    val message: String,
    val effect: Effect,
)

data class Riddle(
    val question: String,
    val answers: Set<String>,
    val solvedMessage: String,
    /** Given for free after several wrong answers. */
    val strongerHint: String,
    /** The riddle can't be answered until this flag is set. Null if it is available from the start. */
    val availableWhen: String? = null,
    val unavailableMessage: String = "The riddle can't be answered yet.",
    /** The name of the object in the last room that the riddle unlocks. Null if there is nothing to see. */
    val exitName: String? = null,
)

/** Hints for one step of the solution, from vague to explicit. */
data class HintStep(
    /** The step is finished once any of these flags is set. */
    val doneWhenAny: Set<String>,
    val levels: List<String>,
)

/** Flags the engine sets by itself. */
object Flags {
    const val RIDDLE_SOLVED = "riddle-solved"

    fun inspected(id: String) = "inspected:$id"
    fun taken(itemId: String) = "taken:$itemId"
    fun used(itemId: String, targetId: String) = "used:$itemId>$targetId"
    fun combined(resultId: String) = "combined:$resultId"
    fun solved(mechanismId: String) = "solved:$mechanismId"
    fun keypadSolved(roomId: String) = "keypad:$roomId"
    fun doorOpened(roomId: String) = "door-opened:$roomId"
    fun visited(roomId: String) = "visited:$roomId"
}
