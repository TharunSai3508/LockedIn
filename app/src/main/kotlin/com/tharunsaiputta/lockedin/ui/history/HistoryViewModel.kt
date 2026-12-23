package com.tharunsaiputta.lockedin.ui.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tharunsaiputta.lockedin.core.game.GameSetup
import com.tharunsaiputta.lockedin.core.run.RunRecord
import com.tharunsaiputta.lockedin.game.escape.gen.Difficulty
import com.tharunsaiputta.lockedin.session.RunHistory
import com.tharunsaiputta.lockedin.session.StoredRun
import com.tharunsaiputta.lockedin.ui.components.venueName
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn

/** How one player did at one difficulty. A lost race and an abandoned run count as not won. */
data class WinRate(val player: String, /** Null for the classic lab. */ val difficulty: Difficulty?, val won: Int, val played: Int) {
    val percent: Int get() = won * 100 / played
}

data class PastRun(val stored: StoredRun, val venue: String)

data class History(val winRates: List<WinRate>, val runs: List<PastRun>)

fun winRatesOf(runs: List<RunRecord>): List<WinRate> = runs
    .groupBy { it.agentLabel to (it.setup as? GameSetup.EscapeRoom)?.difficulty }
    .map { (key, group) -> WinRate(key.first, key.second, group.count { it.ending == RunRecord.Ending.ESCAPED }, group.size) }
    .sortedWith(compareBy({ it.player }, { it.difficulty?.ordinal ?: -1 }))

@HiltViewModel
class HistoryViewModel @Inject constructor(runs: RunHistory) : ViewModel() {
    /** Null while loading. Read again whenever the screen opens. */
    val history: StateFlow<History?> = flow {
        val all = runs.all()
        emit(History(winRatesOf(all.map { it.run }), all.map { PastRun(it, it.run.setup.venueName()) }))
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(), null)
}
