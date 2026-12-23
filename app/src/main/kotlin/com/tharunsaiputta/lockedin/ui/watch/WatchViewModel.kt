package com.tharunsaiputta.lockedin.ui.watch

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tharunsaiputta.lockedin.core.agent.AgentLabelProvider
import com.tharunsaiputta.lockedin.core.game.GameControl
import com.tharunsaiputta.lockedin.core.game.GameStatus
import com.tharunsaiputta.lockedin.core.trace.IncomingCallLog
import com.tharunsaiputta.lockedin.core.trace.TraceEvent
import com.tharunsaiputta.lockedin.session.ApprovalRequest
import com.tharunsaiputta.lockedin.session.ConfirmationGate
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

@HiltViewModel
class WatchViewModel @Inject constructor(
    private val games: GameControl,
    private val confirmations: ConfirmationGate,
    private val labels: AgentLabelProvider,
    callLog: IncomingCallLog,
) : ViewModel() {
    val status: StateFlow<GameStatus?> = games.status
    val events: StateFlow<List<TraceEvent>> = callLog.events
    val approval: StateFlow<ApprovalRequest?> = confirmations.pending

    fun agentLabel(): String = labels.current()

    fun allow(request: ApprovalRequest) = confirmations.allow(request)

    fun decline(request: ApprovalRequest) = confirmations.decline(request)

    fun togglePause() {
        val isPaused = status.value?.isPaused ?: return
        viewModelScope.launch { if (isPaused) games.resume() else games.pause() }
    }

    /** Starts the same room again from the beginning. */
    fun restart() {
        val current = status.value ?: return
        viewModelScope.launch { games.newGame(current.setup, current.mode) }
    }
}
