package com.tharunsaiputta.lockedin.game.escape.venue

import com.tharunsaiputta.lockedin.game.escape.model.normaliseName
import kotlinx.serialization.Serializable

private const val MIN_ROOMS = 3

/**
 * The look of a venue: names and descriptions, but no puzzles. Loaded from venues/escape/<id>.json.
 *
 * Descriptions are full sentences, because the generator adds sentences after them. They must not contain digits, so
 * they can't be mistaken for clues.
 */
@Serializable
data class Venue(
    val id: String,
    val name: String,
    val rooms: List<VenueRoom>,
    /** Open locked containers. */
    val keys: List<ItemNoun>,
    /** Reveal hidden writing. */
    val tools: List<ItemNoun>,
    /** Carry a clue. */
    val notes: List<ItemNoun>,
    /** Carry a word in cipher. */
    val codedNotes: List<ItemNoun>,
    val clocks: List<Noun>,
    val dials: List<Noun>,
    /** Settings of a dial. All the same length, so a word in cipher doesn't give itself away by its length. */
    val dialWords: List<String>,
    /** Plural things to count, like "candles". */
    val countables: List<String>,
    /** Shows the riddle. */
    val terminal: Noun,
    /** The way out once the riddle is solved. */
    val hatch: Noun,
    val riddles: List<VenueRiddle>,
) {
    init {
        require(rooms.size >= MIN_ROOMS) { "$id needs at least $MIN_ROOMS rooms" }
        require(keys.size >= 4 && tools.size >= 3 && notes.size >= 4 && codedNotes.isNotEmpty()) { "$id needs more items" }
        require((keys + tools).all { it.parts != null }) { "Every key and tool in $id needs parts" }
        require(tools.all { it.trace.isNotBlank() && it.reveal.isNotBlank() }) { "Every tool in $id needs trace and reveal" }
        require(clocks.size >= 4 && dials.isNotEmpty() && countables.size >= 4) { "$id needs more puzzle parts" }
        require(dialWords.size >= 6 && dialWords.map { it.length }.distinct().size == 1) { "Bad dial words in $id" }
        require(riddles.isNotEmpty()) { "$id needs riddles" }
        val withDigits = descriptions().filter { text -> text.any(Char::isDigit) }
        require(withDigits.isEmpty()) { "Descriptions in $id must not contain digits: $withDigits" }
    }

    private fun descriptions(): List<String> = rooms.flatMap { room -> room.nouns.map { it.description } + room.description } +
        (keys + tools + notes + codedNotes).map { it.description } + (clocks + dials + terminal + hatch).map { it.description }
}

@Serializable
data class VenueRoom(
    val name: String,
    val description: String,
    val synonyms: Set<String> = emptySet(),
    /** Leads to the next room. */
    val door: Noun,
    val hiders: List<Noun>,
    val containers: List<Noun>,
    /** Can carry writing, in plain sight or hidden. */
    val surfaces: List<Noun>,
    /** Holds [Noun.things], like bottles, that can have coloured marks. */
    val shelf: Noun,
    val redHerrings: List<Noun>,
) {
    init {
        require(hiders.size >= 2 && containers.size >= 2 && surfaces.size >= 3 && redHerrings.size >= 2) {
            "$name needs more objects"
        }
        require(hiders.all { it.place.isNotBlank() }) { "Every hider in $name needs a place" }
        require(shelf.things.isNotBlank()) { "The shelf in $name needs things" }
    }

    val nouns: List<Noun> get() = listOf(door, shelf) + hiders + containers + surfaces + redHerrings
}

@Serializable
data class Noun(
    val name: String,
    val description: String,
    val synonyms: Set<String> = emptySet(),
    /** For hiders: where something is hidden, like "behind it". */
    val place: String = "",
    /** For shelves: what stands on it, like "bottles". */
    val things: String = "",
)

@Serializable
data class ItemNoun(
    val name: String,
    val description: String,
    val synonyms: Set<String> = emptySet(),
    /** Only needed where the usual "a" or "an" is wrong, as in "a UV torch". */
    val article: String? = null,
    /** Two broken halves that can be joined into this item. */
    val parts: Parts? = null,
    /** For tools: what a surface looks like while its writing is hidden. */
    val trace: String = "",
    /** For tools: what happens when the writing is revealed. */
    val reveal: String = "",
) {
    val id: String get() = normaliseName(name).replace(' ', '-')

    /** The name with its article, like "a small key". */
    val withArticle: String get() = "${article ?: if (name.first().lowercaseChar() in "aeiou") "an" else "a"} $name"
}

@Serializable
data class Parts(val first: ItemNoun, val second: ItemNoun, val message: String)

@Serializable
data class VenueRiddle(
    val question: String,
    /** The first one is the usual answer. */
    val answers: List<String>,
    /** A vague hint and a stronger one. */
    val hints: List<String>,
) {
    init {
        require(answers.isNotEmpty() && hints.size == 2) { "Riddle needs answers and two hints: $question" }
    }
}
