package com.tharunsaiputta.lockedin.session

import com.tharunsaiputta.lockedin.core.trace.IncomingCallLog
import com.tharunsaiputta.lockedin.core.trace.TraceEvent
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

@Singleton
class SessionCallLog @Inject constructor() : IncomingCallLog {
    private val _events = MutableStateFlow<List<TraceEvent>>(emptyList())
    override val events: StateFlow<List<TraceEvent>> = _events.asStateFlow()

    override fun add(event: TraceEvent) = _events.update { (it + event).takeLast(MAX_EVENTS) }

    /** Starts over with [events], for a new or a restored game. */
    fun replaceAll(events: List<TraceEvent>) {
        _events.value = events
    }

    private companion object {
        /** Far more than a game needs. Stops a caller stuck in a loop from filling the memory. */
        const val MAX_EVENTS = 1_000
    }
}
