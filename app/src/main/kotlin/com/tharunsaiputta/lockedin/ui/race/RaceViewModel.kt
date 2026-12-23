package com.tharunsaiputta.lockedin.ui.race

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tharunsaiputta.lockedin.core.trace.IncomingCallLog
import com.tharunsaiputta.lockedin.session.GameSessionRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** The agent's side of a race. The person's side is in [com.tharunsaiputta.lockedin.ui.play.PlayViewModel]. */
@HiltViewModel
class RaceViewModel @Inject constructor(
    private val sessions: GameSessionRepository,
    callLog: IncomingCallLog,
) : ViewModel() {
    /** The agent's latest calls, oldest first. */
    val ticker: StateFlow<List<TickerLine>> = callLog.events
        .map { events -> events.takeLast(TICKER_LINES).map(::tickerLineOf) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), emptyList())

    fun startWithoutAgent() {
        viewModelScope.launch { sessions.startRace() }
    }

    private companion object {
        const val TICKER_LINES = 3
    }
}
