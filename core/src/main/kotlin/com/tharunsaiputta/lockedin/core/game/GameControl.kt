package com.tharunsaiputta.lockedin.core.game

import com.tharunsaiputta.lockedin.game.escape.model.Board
import com.tharunsaiputta.lockedin.game.escape.model.Progress
import kotlinx.coroutines.flow.StateFlow

/** Who plays. */
enum class GameMode {
    /** Callers of the app's functions play, and the person watches. */
    WATCH,

    /** The person plays on the screen. Function calls are refused. */
    PLAY,

    /** Both play the same room, each in a copy of their own. The first one out wins. */
    RACE,
}

/** One side of a game. */
enum class Player {
    /** Whoever calls the app's functions. */
    AGENT,

    /** The person holding the phone. */
    PERSON,
}

/** Starts and steers games from outside the rules. Everything here is up to the person holding the phone. */
interface GameControl {
    /** The game in progress, or the last one until a new one starts. Null if there is none. */
    val status: StateFlow<GameStatus?>

    /** Replaces the current game, if any. */
    suspend fun newGame(setup: GameSetup, mode: GameMode = GameMode.WATCH)

    /** While paused, moves are rejected at once and the time stands still. */
    suspend fun pause()

    suspend fun resume()
}

/**
 * A snapshot of the current game. It holds nothing that a player couldn't know.
 *
 * In a race, everything but [race] is the person's side and must not be given to the agent.
 */
data class GameStatus(
    val setup: GameSetup,
    val mode: GameMode,
    val venue: String,
    val board: Board,
    val score: Int,
    val isOver: Boolean,
    /** Names of the functions worth calling right now, such as "openDoor". */
    val availableFunctions: Set<String>,
    val progress: Progress,
    val timer: GameTimer,
    /** The file name of this game's record, once the game is over. In a race it is the winner's. */
    val runFile: String?,
    /** Null unless this is a race. */
    val race: RaceStatus? = null,
) {
    val isPaused: Boolean get() = timer.isPaused && race?.isWaiting != true
}

data class RaceStatus(
    /** True until the agent's first call, or until the person starts the race without it. */
    val isWaiting: Boolean,
    val agentProgress: Progress,
    val winner: Player?,
)
