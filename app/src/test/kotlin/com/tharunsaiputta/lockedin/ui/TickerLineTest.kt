package com.tharunsaiputta.lockedin.ui

import com.tharunsaiputta.lockedin.core.trace.Outcome
import com.tharunsaiputta.lockedin.core.trace.TraceEvent
import com.tharunsaiputta.lockedin.game.escape.model.EscapeAction
import com.tharunsaiputta.lockedin.ui.race.TickerLine
import com.tharunsaiputta.lockedin.ui.race.tickerLineOf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

/** What a person may see of the agent they race against. */
class TickerLineTest {
    private fun call(function: String, outcome: Outcome, vararg arguments: Pair<String, String>) =
        TraceEvent.Call(0, "Tester", function, mapOf(*arguments), outcome, durationMillis = 1)

    private val success = Outcome.Success("SECRET")
    private fun failure(reason: Outcome.Reason) = Outcome.Failure(reason, "SECRET")

    @Test
    fun `names of things stay, codes, answers and settings don't`() {
        val lines = listOf(
            call("inspect", success, "target" to "bookshelf"),
            call("useItem", success, "item" to "UV torch", "target" to "wall"),
            call("enterCode", success, "code" to "SECRET"),
            call("answerRiddle", success, "answer" to "SECRET"),
            call("operate", success, "target" to "left lever", "value" to "SECRET"),
            call("openDoor", success),
        ).map { tickerLineOf(it).call }
        val expected = listOf(
            "inspect(\"bookshelf\")", "useItem(\"UV torch\", \"wall\")", "enterCode(•••)", "answerRiddle(•••)",
            "operate(\"left lever\", •••)", "openDoor()",
        )
        assertEquals(expected, lines)
    }

    @Test
    fun `failed calls and notes show nothing but that they happened`() {
        val error = tickerLineOf(call("inspect", failure(Outcome.Reason.NOT_FOUND), "target" to "SECRET"))
        assertEquals(TickerLine(TickerLine.Mark.ERROR, "inspect(•••)"), error)
        val waiting = tickerLineOf(call("lookAround", failure(Outcome.Reason.TRY_LATER)))
        assertEquals(TickerLine(TickerLine.Mark.WAITING, "lookAround()"), waiting)
        assertEquals(TickerLine(TickerLine.Mark.NOTE, null), tickerLineOf(TraceEvent.Note(0, "Tester", "SECRET")))
    }

    @Test
    fun `no function and no outcome lets a value through that isn't a name`() {
        val outcomes = listOf(success) + Outcome.Reason.entries.map(::failure)
        for (function in EscapeAction.entries.map { it.functionName } + "somethingNew") for (outcome in outcomes) {
            for (argument in listOf("code", "answer", "value", "somethingNew")) {
                val line = tickerLineOf(call(function, outcome, argument to "SECRET")).toString()
                assertFalse("SECRET" in line, line)
            }
        }
    }
}
