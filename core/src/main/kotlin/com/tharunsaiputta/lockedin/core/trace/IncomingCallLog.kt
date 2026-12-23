package com.tharunsaiputta.lockedin.core.trace

import kotlinx.coroutines.flow.StateFlow

/** Everything callers have done in the current game, oldest first. */
interface IncomingCallLog {
    val events: StateFlow<List<TraceEvent>>

    /** Adds [event] at the end. */
    fun add(event: TraceEvent)
}
