package com.tharunsaiputta.lockedin.game.escape.gen

import com.tharunsaiputta.lockedin.game.escape.model.EscapeGame
import com.tharunsaiputta.lockedin.game.escape.model.Room

/**
 * Works out the answer to every lock from the words a player can read, and nothing else.
 *
 * The solver trusts that clues are true. This checks that they are.
 */
internal class ClueReader(private val game: EscapeGame) {
    private val texts = game.rooms.flatMap { room -> room.objects.map { it.description } } +
        game.items.map { it.description } + game.uses.map { it.message }

    /** Codes and settings, in the form of [lockAnswers]. */
    fun answersFromText(): Set<String> = (colourCodes() + clockCodes() + countCodes() + levers() + dials() + ciphers()).toSet()

    private fun colourCodes(): List<String> = find("The [a-z ]+, in (rainbow order(?:, but backwards)?|alphabetical order of colour)\\.")
        .map { (rule) ->
            val marks = colourMarks()
            val rainbow = listOf("red", "orange", "yellow", "green", "blue", "violet").filter { it in marks }
            val order = when (rule) {
                "rainbow order" -> rainbow
                "rainbow order, but backwards" -> rainbow.reversed()
                else -> marks.keys.sorted()
            }
            order.joinToString("") { marks.getValue(it) }
        } + find("The [a-z ]+: (\\w+(?:, then \\w+)+)\\.").map { (order) ->
        order.split(", then ").joinToString("") { colourMarks().getValue(it) }
    }

    private fun colourMarks(): Map<String, String> =
        find("and a number: ([^.]+)\\.").single()[0].split(", ").associate { it.substringBefore(" ") to it.substringAfter(" ") }

    private fun clockCodes(): List<String> = find("(sum of the hours|Add up the hours)").map {
        val room = roomWith("o'clock")
        room.objects.sumOf { thing -> Regex("(\\d+) o'clock").find(thing.description)?.groupValues?.get(1)?.toInt() ?: 0 }.toString()
    }

    private fun countCodes(): List<String> {
        val orders = find("Count the ([^.]+)\\.").map { (order) -> order.split(", then the ") } +
            find("How many ([^?]+)\\? In that order").map { (order) -> order.split(", ", " and ") }
        val words = listOf("two", "three", "four", "five", "six", "seven", "eight", "nine")
        return orders.map { things ->
            things.joinToString("") { thing ->
                val word = find("(?:Beside it are|There are|Someone left) (\\w+) $thing(?: here| next to it)?\\.").single()[0]
                (words.indexOf(word) + 2).toString()
            }
        }
    }

    private fun levers(): List<String> = find("Levers: ([^.]+)\\.").map { (diagram) ->
        diagram.split(", ").map { it.replace(" ", " lever=") }.sorted().joinToString()
    }

    private fun dials(): List<String> = (find("Set the ([a-z ]+) to (\\w+)\\.") + find("The ([a-z ]+) belongs at (\\w+)\\."))
        .map { (dial, word) -> "$dial=$word" }

    private fun ciphers(): List<String> = find("move every letter back by (\\d)\\.").map { (shift) ->
        val (dial, cipher) = find("It reads: \"([a-z ]+): ([A-Z]+)\"").single()
        val word = cipher.map { letter -> ('a'..'z').toList()[(letter - 'A' - shift.toInt() + 26) % 26] }.joinToString("")
        "$dial=$word"
    }

    private fun roomWith(text: String): Room = game.rooms.single { room -> room.objects.any { text in it.description } }

    /** The groups of every different match. The same clue can appear on an object and in a message. */
    private fun find(pattern: String): List<List<String>> =
        texts.flatMap { Regex(pattern).findAll(it) }.map { it.groupValues.drop(1) }.distinct()

    companion object {
        fun lockAnswers(game: EscapeGame): Set<String> {
            val names = game.rooms.flatMap { it.objects }.associate { it.id to it.name }
            return (game.rooms.mapNotNull { it.keypad?.code } +
                game.mechanisms.map { mechanism -> mechanism.solution.map { (id, value) -> "${names[id]}=$value" }.sorted().joinToString() }).toSet()
        }
    }
}
