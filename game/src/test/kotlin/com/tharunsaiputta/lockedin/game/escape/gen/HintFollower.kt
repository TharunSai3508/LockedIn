package com.tharunsaiputta.lockedin.game.escape.gen

import com.tharunsaiputta.lockedin.game.escape.engine.EscapeEngine
import com.tharunsaiputta.lockedin.game.escape.model.EscapeAction
import com.tharunsaiputta.lockedin.game.escape.model.EscapeGame
import com.tharunsaiputta.lockedin.game.escape.model.Hint
import com.tharunsaiputta.lockedin.game.escape.model.normaliseName

/**
 * A player who knows nothing but the words of the most explicit hints. It picks up whatever is lying around, asks for
 * hints until there are no more levels, and does what the last one says.
 */
internal class HintFollower(game: EscapeGame) {
    private val engine = EscapeEngine(game)

    private val instructions: List<Pair<Regex, (List<String>) -> Any>> = listOf(
        Regex("""inspect the (.+?), then""") to { (name) -> engine.inspect(name) },
        Regex("""use the (.+?) on the (.+?)(?:, then|\.)""") to { (item, target) -> engine.useItem(item, target) },
        Regex("""Combine the (.+?) with the (.+?)\.""") to { (first, second) -> engine.combineItems(first, second) },
        Regex("""then pick up the (.+?)\.""") to { (name) -> engine.pickUp(name) },
        Regex("""then read the (.+?)\.""") to { (name) -> engine.inspect(name) },
        Regex("""enter the code (\d+)\.""") to { (code) -> engine.enterCode(code) },
        Regex("""set the (?!levers)(.+?) to (\w+)\.""") to { (dial, word) -> engine.operate(dial, word) },
        Regex("""set the levers like this: (.+?)\.""") to { (diagram) ->
            diagram.split(", ").map { it.split(" ") }.forEach { (colour, position) -> engine.operate("$colour lever", position) }
        },
        Regex("""open the .+?, then move to (.+?)\.""") to { (room) ->
            engine.openDoor()
            engine.moveTo(room)
        },
        Regex("""The answer is (.+?)\.""") to { (answer) -> engine.answerRiddle(answer) },
        Regex("""All that is left is to escape""") to { _ -> engine.escape() },
    )

    fun escapes(): Boolean {
        val followed = mutableSetOf<String>()
        while (!engine.state.escaped) {
            pickUpEverything()
            val hint = generateSequence { engine.askForHint() }.first { it.level == it.levelCount }
            check(followed.add(hint.text)) { "Still stuck after: ${hint.text}" }
            follow(hint)
        }
        return true
    }

    private fun follow(hint: Hint) {
        Regex("""^In (.+?), """).find(hint.text)?.let { goTo(it.groupValues[1]) }
        if ("answer is" in hint.text) goTo(engine.game.rooms.last().name)
        val matches = instructions.mapNotNull { (pattern, action) -> pattern.find(hint.text)?.let { it.groupValues.drop(1) to action } }
        check(matches.isNotEmpty()) { "Nothing to do in: ${hint.text}" }
        matches.forEach { (words, action) -> action(words) }
    }

    private fun goTo(room: String) {
        if (normaliseName(engine.lookAround().name) != normaliseName(room)) engine.moveTo(room)
        pickUpEverything()
    }

    private fun pickUpEverything() {
        check(EscapeAction.PICK_UP in engine.availableActions)
        engine.lookAround().items.forEach(engine::pickUp)
    }
}
