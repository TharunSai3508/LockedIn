package com.tharunsaiputta.lockedin.ui.race

import com.tharunsaiputta.lockedin.core.trace.Outcome
import com.tharunsaiputta.lockedin.core.trace.TraceEvent
import com.tharunsaiputta.lockedin.game.escape.model.EscapeAction

/** One line about the agent that is safe to show to the person racing against it. */
data class TickerLine(val mark: Mark, /** Null for something the agent said, which is never shown. */ val call: String?) {
    enum class Mark { SUCCESS, ERROR, WAITING, NOTE }
}

/**
 * Leaves out everything that would help the person: results, notes, codes, answers and settings, and all arguments of
 * calls that failed, because those can be any text. The names of things that worked stay.
 */
fun tickerLineOf(event: TraceEvent): TickerLine {
    if (event !is TraceEvent.Call) return TickerLine(TickerLine.Mark.NOTE, call = null)
    val mark = when (val outcome = event.outcome) {
        is Outcome.Success -> TickerLine.Mark.SUCCESS
        is Outcome.Failure ->
            if (outcome.reason == Outcome.Reason.TRY_LATER) TickerLine.Mark.WAITING else TickerLine.Mark.ERROR
    }
    val arguments = event.arguments.entries.joinToString { (name, value) ->
        if (mark == TickerLine.Mark.SUCCESS && name in SAFE_ARGUMENTS[event.function].orEmpty()) "\"$value\"" else HIDDEN
    }
    return TickerLine(mark, "${event.function}($arguments)")
}

private const val HIDDEN = "•••"

/** Anything not listed here is hidden, so a new function can't give something away by accident. */
private val SAFE_ARGUMENTS: Map<String, Set<String>> = mapOf(
    EscapeAction.INSPECT to setOf("target"),
    EscapeAction.PICK_UP to setOf("item"),
    EscapeAction.USE_ITEM to setOf("item", "target"),
    EscapeAction.COMBINE_ITEMS to setOf("first", "second"),
    EscapeAction.OPERATE to setOf("target"),
    EscapeAction.MOVE_TO to setOf("room"),
).mapKeys { it.key.functionName }
