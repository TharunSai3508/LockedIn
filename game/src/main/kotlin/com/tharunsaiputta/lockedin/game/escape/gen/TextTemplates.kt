package com.tharunsaiputta.lockedin.game.escape.gen

import com.tharunsaiputta.lockedin.game.rng.SeededRng

/** Phrasings for generated text. Each list holds different ways to say the same thing. */
internal object TextTemplates {
    private val numberWords =
        listOf("no", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine")

    fun numberWord(number: Int): String = numberWords[number]

    fun capitalise(text: String): String = text.replaceFirstChar(Char::uppercase)

    /** "red, green and blue" */
    fun list(entries: List<String>): String =
        if (entries.size < 2) entries.joinToString() else entries.dropLast(1).joinToString() + " and " + entries.last()

    fun hidden(rng: SeededRng, item: String, place: String) = capitalise(
        rng.pick(listOf("$item is hidden $place.", "$item is tucked away $place.", "there is $item $place.")),
    )

    fun written(rng: SeededRng, clue: String) =
        rng.pick(listOf("Someone has written on it: \"$clue\"", "It has writing on it: \"$clue\"", "A message on it says: \"$clue\""))

    fun counted(rng: SeededRng, count: Int, things: String): String {
        val word = numberWord(count)
        return rng.pick(listOf("Beside it are $word $things.", "There are $word $things next to it.", "Someone left $word $things here."))
    }

    fun colourMarks(rng: SeededRng, count: Int, things: String, marks: String): String {
        val word = capitalise(numberWord(count))
        return rng.pick(
            listOf(
                "$word $things have a coloured label and a number: $marks.",
                "$word of the $things are marked with a colour and a number: $marks.",
            ),
        )
    }

    fun clockTime(rng: SeededRng, hour: Int) =
        rng.pick(listOf("It has stopped at $hour o'clock.", "Its hands are stuck at $hour o'clock.", "It shows $hour o'clock."))
}
