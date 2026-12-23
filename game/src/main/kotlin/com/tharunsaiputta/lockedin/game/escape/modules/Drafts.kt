package com.tharunsaiputta.lockedin.game.escape.modules

import com.tharunsaiputta.lockedin.game.escape.gen.Difficulty
import com.tharunsaiputta.lockedin.game.escape.model.Combination
import com.tharunsaiputta.lockedin.game.escape.model.Effect
import com.tharunsaiputta.lockedin.game.escape.model.Item
import com.tharunsaiputta.lockedin.game.escape.model.ItemUse
import com.tharunsaiputta.lockedin.game.escape.model.Keypad
import com.tharunsaiputta.lockedin.game.escape.model.LaterDescription
import com.tharunsaiputta.lockedin.game.escape.model.Mechanism
import com.tharunsaiputta.lockedin.game.escape.model.RoomObject
import com.tharunsaiputta.lockedin.game.escape.model.normaliseName
import com.tharunsaiputta.lockedin.game.escape.solve.Reading
import com.tharunsaiputta.lockedin.game.escape.venue.ItemNoun
import com.tharunsaiputta.lockedin.game.escape.venue.Noun
import com.tharunsaiputta.lockedin.game.escape.venue.Venue
import com.tharunsaiputta.lockedin.game.escape.venue.VenueRoom
import com.tharunsaiputta.lockedin.game.rng.SeededRng

/** This attempt can't be finished, for example because a room is full. The generator tries again. */
internal class DraftFailed(message: String) : Exception(message)

/** A game while it is being put together. Puzzle modules add to it. */
internal class GameDraft(val venue: Venue, val difficulty: Difficulty, val rng: SeededRng) {
    val items = mutableListOf<Item>()
    val uses = mutableListOf<ItemUse>()
    val combinations = mutableListOf<Combination>()
    val mechanisms = mutableListOf<Mechanism>()
    val readings = mutableListOf<Reading>()

    /** For each lock's flag, the clues that open it. */
    val neededFor = mutableMapOf<String, Set<String>>()

    val keys = Supply("keys", rng.shuffled(venue.keys))
    val tools = Supply("tools", rng.shuffled(venue.tools))
    val notes = Supply("notes", rng.shuffled(venue.notes))

    fun addItem(noun: ItemNoun, description: String = noun.description) {
        items += Item(noun.id, noun.name, description, noun.synonyms)
    }
}

/** Hands out each entry once. */
internal class Supply<T>(private val name: String, entries: List<T>) {
    private val left = ArrayDeque(entries)

    fun take(): T = left.removeFirstOrNull() ?: throw DraftFailed("No $name left")
    fun takeAll(count: Int): List<T> = List(count) { take() }
}

internal class RoomDraft(index: Int, val venueRoom: VenueRoom, rng: SeededRng) {
    val id = "room-${index + 1}"

    /** The room's name in the middle of a sentence. */
    val name = venueRoom.name.replaceFirstChar(Char::lowercase)

    val looseItems = mutableListOf<String>()
    var keypad: Keypad? = null

    /** Work that has to wait until every puzzle has its objects. */
    val finishers = mutableListOf<() -> Unit>()

    private val placed = LinkedHashMap<String, ObjectDraft>()
    private val hiders = Supply("hiders", rng.shuffled(venueRoom.hiders))
    private val containers = Supply("containers", rng.shuffled(venueRoom.containers))
    private val surfaces = Supply("surfaces", rng.shuffled(venueRoom.surfaces))
    private val redHerrings = Supply("red herrings", rng.shuffled(venueRoom.redHerrings))

    val objects: Collection<ObjectDraft> get() = placed.values

    fun takeHider() = hiders.take().let { it to add(it) }
    fun takeContainer() = containers.take().let { it to add(it) }
    fun takeSurface() = surfaces.take().let { it to add(it) }
    fun takeRedHerring() = add(redHerrings.take())

    fun add(noun: Noun): ObjectDraft {
        val objectId = "$id/${normaliseName(noun.name).replace(' ', '-')}"
        if (objectId in placed) throw DraftFailed("Two objects called ${noun.name}")
        return ObjectDraft(objectId, noun).also { placed[objectId] = it }
    }
}

/** Builds descriptions from fixed text plus a status that changes as flags are set. */
internal class ObjectDraft(val id: String, private val noun: Noun) {
    val name = noun.name
    /** Always part of the description, after the status. */
    val details = mutableListOf<String>()
    var status = ""
    var onInspect = Effect.None
    var positions = emptyList<String>()
    private val laterStatuses = mutableListOf<Pair<String, String>>()

    fun statusAfter(flag: String, text: String) {
        laterStatuses += flag to text
    }

    fun build() = RoomObject(
        id = id,
        name = noun.name,
        description = describe(status),
        synonyms = noun.synonyms,
        laterDescriptions = laterStatuses.map { (flag, text) -> LaterDescription(flag, describe(text)) },
        onInspect = onInspect,
        positions = positions,
    )

    private fun describe(status: String) =
        (listOf(noun.description, status) + details).filter { it.isNotEmpty() }.joinToString(" ")
}
