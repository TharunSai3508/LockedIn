package com.tharunsaiputta.lockedin.ui.home

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tharunsaiputta.lockedin.core.game.GameControl
import com.tharunsaiputta.lockedin.core.game.GameMode
import com.tharunsaiputta.lockedin.core.game.GameSetup
import com.tharunsaiputta.lockedin.core.game.GameStatus
import com.tharunsaiputta.lockedin.core.trace.IncomingCallLog
import com.tharunsaiputta.lockedin.core.trace.TraceEvent
import com.tharunsaiputta.lockedin.game.escape.gen.Difficulty
import com.tharunsaiputta.lockedin.game.escape.gen.SeedCode
import com.tharunsaiputta.lockedin.game.escape.venue.Venues
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlin.random.Random
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** What the person has picked for the next game. */
data class Choice(
    val venueId: String = Venues.ids.first(),
    val difficulty: Difficulty = Difficulty.MEDIUM,
    val seed: SeedCode,
    val mode: GameMode = GameMode.WATCH,
    /** The curated room, which has no setting, difficulty or seed of its own. */
    val isClassic: Boolean = false,
) {
    val setup: GameSetup get() = if (isClassic) GameSetup.ClassicLab else GameSetup.EscapeRoom(seed, venueId, difficulty)
}

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val games: GameControl,
    callLog: IncomingCallLog,
) : ViewModel() {
    var choice by mutableStateOf(Choice(seed = randomSeed()))
        private set

    /** True from the tap on Start until the game's screen is open. */
    var isStarting by mutableStateOf(false)
        private set

    /** Set once a game is ready to be shown. */
    var opened by mutableStateOf<GameMode?>(null)
        private set

    val status: StateFlow<GameStatus?> = games.status

    /** Who made the last function call in this game. Null if nobody has yet. */
    val caller: StateFlow<String?> = combine(games.status, callLog.events) { status, events ->
        events.lastOrNull { it is TraceEvent.Call }?.agentLabel?.takeIf { status?.mode != GameMode.PLAY }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS), null)

    fun pickVenue(venueId: String) {
        choice = choice.copy(venueId = venueId, isClassic = false)
    }

    fun pickDifficulty(difficulty: Difficulty) {
        choice = choice.copy(difficulty = difficulty, isClassic = false)
    }

    fun pickMode(mode: GameMode) {
        choice = choice.copy(mode = mode)
    }

    fun pickSeed(seed: SeedCode) {
        choice = choice.copy(seed = seed, isClassic = false)
    }

    fun shuffle() = pickSeed(randomSeed())

    fun pickClassic() {
        choice = choice.copy(isClassic = true)
    }

    fun start() {
        if (isStarting) return
        isStarting = true
        val picked = choice
        viewModelScope.launch {
            games.newGame(picked.setup, picked.mode)
            opened = picked.mode
        }
    }

    /** Returns once something other than Home, such as an extension, has started a game to watch. */
    suspend fun awaitGameFromElsewhere() {
        // A game that was already there, or that is only now loaded from disk, waits behind Continue.
        val since = System.currentTimeMillis()
        games.status.first { it?.mode == GameMode.WATCH && !it.isOver && it.timer.startedAtMillis >= since && !isStarting }
    }

    /** Home has moved on to the game's screen. Prepares a fresh room for the next visit. */
    fun onOpened() {
        opened = null
        isStarting = false
        choice = choice.copy(seed = randomSeed())
    }

    private companion object {
        const val STOP_AFTER_MILLIS = 5_000L

        /** Picking a seed is the only real chance in the app. Everything after it follows from the seed. */
        fun randomSeed() = SeedCode(Random.nextInt(SeedCode.MAX + 1))
    }
}
