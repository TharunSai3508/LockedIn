package com.tharunsaiputta.lockedin.game.escape.gen

import com.tharunsaiputta.lockedin.game.escape.model.EscapeGame
import com.tharunsaiputta.lockedin.game.escape.solve.Clues
import com.tharunsaiputta.lockedin.game.escape.solve.Facts
import com.tharunsaiputta.lockedin.game.escape.solve.Solution

/** Looks for ways around the puzzles of a game that can be solved. */
object FairnessCheck {

    /** Describes every problem found. Empty means the game is fair. */
    fun problemsWith(game: EscapeGame, puzzles: List<PlacedPuzzle>, clues: Clues, solution: Solution): List<String> = buildList {
        if (Facts.ESCAPED !in solution.facts) add("The solution doesn't end with an escape")

        // Stricter than the 60% in the plan: the shortest solution has to go through every puzzle.
        puzzles.filter { it.solvedFact !in solution.facts }.forEach { add("${it.type} in ${it.roomId} can be skipped") }

        val locks = game.rooms.mapNotNull { room -> room.door?.unlockedBy } + listOfNotNull(game.riddle.availableWhen)
        locks.filter { clues.neededFor[it].isNullOrEmpty() }.forEach { add("$it opens without a clue") }

        val texts = textsIn(game)
        for (room in game.rooms) {
            val code = room.keypad?.code ?: continue
            val written = Regex("(?<!\\d)$code(?!\\d)")
            texts.filter { written.containsMatchIn(it) }.forEach { add("The code of ${room.id} is written out in: $it") }
        }
    }

    /** Everything a player can read, except hints. */
    private fun textsIn(game: EscapeGame): List<String> =
        game.rooms.flatMap { room ->
            room.objects.flatMap { thing -> thing.laterDescriptions.map { it.text } + thing.description } + room.description
        } + game.items.map { it.description } + game.uses.map { it.message } + game.combinations.map { it.message } +
            game.mechanisms.map { it.message } + game.riddle.question
}
