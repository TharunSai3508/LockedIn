package com.tharunsaiputta.lockedin.game.escape.model

import kotlinx.serialization.Serializable

/** A snapshot of one game in progress. */
@Serializable
data class EscapeState(
    val roomId: String,
    val flags: Set<String> = emptySet(),
    /** Ids of carried items, in the order they were picked up. */
    val inventory: List<String> = emptyList(),
    /** Carried items that have no further use. */
    val spentItems: Set<String> = emptySet(),
    /** Visible items that nobody has picked up: item id to room id. */
    val itemsInRooms: Map<String, String> = emptyMap(),
    /** Controls set since their mechanism was last checked: object id to position. */
    val controls: Map<String, String> = emptyMap(),
    /** How many hint levels have been bought for each hint step. */
    val hintLevels: Map<Int, Int> = emptyMap(),
    val escaped: Boolean = false,
    val tally: Tally = Tally(),
) {
    companion object {
        fun start(game: EscapeGame) = EscapeState(
            roomId = game.rooms.first().id,
            flags = setOf(Flags.visited(game.rooms.first().id)),
            itemsInRooms = game.rooms.flatMap { room -> room.looseItems.map { it to room.id } }.toMap(),
        )
    }
}

/** The score and what went into it. */
@Serializable
data class Tally(
    val score: Int = Scoring.START,
    val hintsUsed: Int = 0,
    val wrongCodes: Int = 0,
    val wrongRiddleAnswers: Int = 0,
    val wrongCombinations: Int = 0,
) {
    /** The score never drops below zero. */
    fun minus(points: Int) = copy(score = (score - points).coerceAtLeast(0))
}

/** Points, from plan section 3.5. */
object Scoring {
    const val START = 100
    const val HINT = 10
    const val WRONG_CODE = 5
    const val WRONG_RIDDLE_ANSWER = 5
    const val WRONG_COMBINATION = 2

    /** Wrong riddle answers before the stronger hint appears. */
    const val RIDDLE_ANSWERS_BEFORE_HINT = 3
}
