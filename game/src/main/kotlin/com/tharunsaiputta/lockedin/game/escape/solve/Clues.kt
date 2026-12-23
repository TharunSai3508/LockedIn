package com.tharunsaiputta.lockedin.game.escape.solve

/**
 * What a player has to know before opening each lock, and where to learn it.
 *
 * The engine doesn't need this, because it accepts a lucky guess. The solver does, to prove a game is fair.
 */
data class Clues(
    val readings: List<Reading>,
    /** For each lock's flag, the ids of the clues that together give its answer. */
    val neededFor: Map<String, Set<String>>,
)

/** One place where a clue can be learned. */
sealed interface Reading {
    val clueId: String

    /** Inspecting the object shows the clue, once [afterFlag] is set if there is one. */
    data class OnObject(override val clueId: String, val objectId: String, val afterFlag: String? = null) : Reading

    /** Inspecting the item shows the clue. */
    data class OnItem(override val clueId: String, val itemId: String) : Reading

    /** The message that comes with [flag] contains the clue. */
    data class InMessage(override val clueId: String, val flag: String) : Reading
}
