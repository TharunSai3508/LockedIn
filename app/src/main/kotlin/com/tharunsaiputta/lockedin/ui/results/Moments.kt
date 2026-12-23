package com.tharunsaiputta.lockedin.ui.results

import com.tharunsaiputta.lockedin.core.run.RunRecord
import com.tharunsaiputta.lockedin.core.trace.Outcome
import com.tharunsaiputta.lockedin.core.trace.TraceEvent
import com.tharunsaiputta.lockedin.game.escape.model.EscapeAction
import com.tharunsaiputta.lockedin.ui.components.asCode
import com.tharunsaiputta.lockedin.ui.components.isError

/** Something in a run worth pointing out. */
sealed interface Moment {
    /** Playing time at which it happened. */
    val atMillis: Long

    /** A mistake that the same function put right soon after. */
    data class Recovery(override val atMillis: Long, val failed: String, val message: String, val worked: String) : Moment

    /** A function that was used right after it became available. */
    data class QuickUse(override val atMillis: Long, val function: String, val afterMillis: Long) : Moment

    data class FirstHint(override val atMillis: Long, val text: String) : Moment

    data class LongThought(override val atMillis: Long, val lastedMillis: Long, val next: String) : Moment
}

/** Picks up to [limit] moments by fixed rules, the most telling kinds first, and returns them in order of time. */
fun momentsOf(run: RunRecord, limit: Int = 3): List<Moment> {
    val calls = run.events.filterIsInstance<TraceEvent.Call>()
    fun TraceEvent.Call.at() = run.timer.elapsedAt(timeMillis)

    val recoveries = calls.withIndex().filter { it.value.isError }.mapNotNull { (index, failed) ->
        calls.drop(index + 1).take(RECOVERY_CALLS)
            .firstOrNull { it.function == failed.function && it.outcome is Outcome.Success }
            ?.let { Moment.Recovery(failed.at(), failed.asCode(), (failed.outcome as Outcome.Failure).message, it.asCode()) }
    }
    val quickUses = calls.withIndex().flatMap { (index, call) ->
        (call.outcome as? Outcome.Success)?.unlocked.orEmpty().mapNotNull { function ->
            calls.getOrNull(index + 1)?.takeIf { it.function == function }
                ?.let { Moment.QuickUse(it.at(), function, it.at() - call.at()) }
        }
    }
    val firstHint = calls.firstOrNull { it.function == EscapeAction.ASK_FOR_HINT.functionName }?.let { call ->
        (call.outcome as? Outcome.Success)?.let { Moment.FirstHint(call.at(), it.message) }
    }
    val longThought = calls.zipWithNext { before, after ->
        Moment.LongThought(after.at(), after.at() - before.at(), after.asCode())
    }.maxByOrNull { it.lastedMillis }?.takeIf { it.lastedMillis >= LONG_THOUGHT_MILLIS }

    // One of each kind first, so that three alike don't crowd out the rest.
    val picked = listOfNotNull(recoveries.firstOrNull(), quickUses.firstOrNull(), firstHint, longThought)
    val more = recoveries.drop(1) + quickUses.drop(1)
    return (picked + more).take(limit).sortedBy { it.atMillis }
}

/** How soon the same function has to work for a mistake to count as put right. */
private const val RECOVERY_CALLS = 3
private const val LONG_THOUGHT_MILLIS = 20_000L
