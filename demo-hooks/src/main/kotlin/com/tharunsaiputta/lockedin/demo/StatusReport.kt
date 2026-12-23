package com.tharunsaiputta.lockedin.demo

import com.tharunsaiputta.lockedin.core.game.GameMode
import com.tharunsaiputta.lockedin.core.game.GameSetup
import com.tharunsaiputta.lockedin.core.game.GameStatus
import com.tharunsaiputta.lockedin.core.game.Player
import com.tharunsaiputta.lockedin.game.escape.model.Progress
import kotlinx.serialization.Serializable

/**
 * The state of the game as the agent may know it. Fields that don't apply are left out.
 *
 * What a person does stays private: in a race everything but the agent's progress and the winner is theirs, and in a
 * game they play alone, all of it is.
 */
@Serializable
data class StatusReport(
    /** One of none, waiting, playing, paused and over. */
    val state: String,
    /** One of watch, race and play. */
    val mode: String? = null,
    val game: String? = null,
    val seed: String? = null,
    val venue: String? = null,
    val difficulty: String? = null,
    val room: String? = null,
    val score: Int? = null,
    val progress: Progress? = null,
    /** Short names of the functions worth calling right now. Missing in a race. */
    val enabledFunctions: List<String>? = null,
    /** How it ended for the agent: escaped or lost. */
    val outcome: String? = null,
    /** The file name of the winner's record. */
    val runFile: String? = null,
)

internal fun reportOf(status: GameStatus?): StatusReport {
    if (status == null) return StatusReport(state = "none")
    val state = when {
        status.isOver -> "over"
        status.race?.isWaiting == true -> "waiting"
        status.isPaused -> "paused"
        else -> "playing"
    }
    val mode = status.mode.name.lowercase()
    if (status.mode == GameMode.PLAY) return StatusReport(state, mode)

    val room = status.setup as? GameSetup.EscapeRoom
    val shared = StatusReport(
        state = state,
        mode = mode,
        game = if (room == null) BridgeCommands.CLASSIC_LAB else BridgeCommands.ESCAPE_ROOM,
        seed = room?.seed?.toString()?.removePrefix("#"),
        venue = room?.venueId,
        difficulty = room?.difficulty?.name?.lowercase(),
        runFile = status.runFile,
    )
    val race = status.race
    return if (race != null) {
        shared.copy(
            progress = race.agentProgress,
            outcome = race.winner?.let { if (it == Player.AGENT) "escaped" else "lost" },
        )
    } else {
        shared.copy(
            room = status.board.roomName,
            score = status.score,
            progress = status.progress,
            enabledFunctions = status.availableFunctions.sorted().takeUnless { status.isOver },
            outcome = if (status.isOver) "escaped" else null,
        )
    }
}
