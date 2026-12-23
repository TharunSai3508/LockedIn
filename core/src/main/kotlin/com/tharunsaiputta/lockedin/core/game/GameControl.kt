package com.tharunsaiputta.lockedin.core.game

import com.tharunsaiputta.lockedin.game.escape.model.Board
import kotlinx.coroutines.flow.StateFlow

/** Who plays. */
enum class GameMode {
    /** Callers of the app's functions play, and the person watches. */
    WATCH,

    /** The person plays on the screen. Function calls are refused. */
    PLAY,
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

/** A snapshot of the current game. It holds nothing that a player couldn't know. */
data class GameStatus(
    val setup: GameSetup,
    val mode: GameMode,
    val venue: String,
    val board: Board,
    val score: Int,
    val isOver: Boolean,
    /** Names of the functions worth calling right now, such as "openDoor". */
    val availableFunctions: Set<String>,
    val timer: GameTimer,
    /** The file name of this game's record, once the game is over. */
    val runFile: String?,
) {
    val isPaused: Boolean get() = timer.isPaused
}
