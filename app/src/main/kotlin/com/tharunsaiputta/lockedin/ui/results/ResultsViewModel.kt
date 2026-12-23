package com.tharunsaiputta.lockedin.ui.results

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tharunsaiputta.lockedin.core.run.RunRecord
import com.tharunsaiputta.lockedin.core.trace.Outcome
import com.tharunsaiputta.lockedin.core.trace.TraceEvent
import com.tharunsaiputta.lockedin.session.RunHistory
import com.tharunsaiputta.lockedin.ui.Route
import com.tharunsaiputta.lockedin.ui.components.isError
import com.tharunsaiputta.lockedin.ui.components.venueName
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn

data class Results(
    val run: RunRecord,
    val venue: String,
    val playedMillis: Long,
    val callCount: Int,
    val errorCount: Int,
    val unlockCount: Int,
    val moments: List<Moment>,
)

fun resultsOf(run: RunRecord): Results {
    val calls = run.events.filterIsInstance<TraceEvent.Call>()
    return Results(
        run = run,
        venue = run.setup.venueName(),
        playedMillis = run.timer.elapsedAt(run.endedAtMillis),
        callCount = calls.size,
        errorCount = calls.count { it.isError },
        unlockCount = calls.sumOf { (it.outcome as? Outcome.Success)?.unlocked.orEmpty().size },
        moments = momentsOf(run),
    )
}

/** Serves both the results of a run and the step-by-step replay of its calls. */
@HiltViewModel
class ResultsViewModel @Inject constructor(saved: SavedStateHandle, history: RunHistory) : ViewModel() {
    /** Null while loading. */
    val results: StateFlow<Results?> = flow { emit(history.find(saved.get<String>(Route.RUN_FILE).orEmpty())?.let { resultsOf(it.run) }) }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.Lazily, null)
}
