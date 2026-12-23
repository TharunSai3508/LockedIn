package com.tharunsaiputta.lockedin.core.game

import kotlinx.coroutines.flow.StateFlow

/** Starts and steers games from outside the rules. Everything here is up to the person holding the phone. */
interface GameControl {
    /** The game in progress, or the last one until a new one starts. Null if there is none. */
    val status: StateFlow<GameStatus?>

    /** Replaces the current game, if any. */
    suspend fun newGame(setup: GameSetup)

    /** While paused, function calls are rejected at once. */
    suspend fun pause()

    suspend fun resume()
}

/** A snapshot of the current game. It holds nothing that a player couldn't know. */
data class GameStatus(
    val setup: GameSetup,
    val venue: String,
    val roomName: String,
    /** Counts from 1. */
    val roomNumber: Int,
    val roomCount: Int,
    val score: Int,
    val isPaused: Boolean,
    val isOver: Boolean,
    /** Names of the functions worth calling right now, such as "openDoor". */
    val availableFunctions: Set<String>,
    val startedAtMillis: Long,
    /** The file name of this game's record, once the game is over. */
    val runFile: String?,
)
