package com.tharunsaiputta.lockedin.core.run

import com.tharunsaiputta.lockedin.core.game.GameMode
import com.tharunsaiputta.lockedin.core.game.GameSetup
import com.tharunsaiputta.lockedin.core.game.GameTimer
import com.tharunsaiputta.lockedin.core.trace.TraceEvent
import com.tharunsaiputta.lockedin.game.escape.model.Tally
import kotlinx.serialization.Serializable

/** Keeps a record of each finished game. */
interface RunExporter {
    /** Saves [run] and returns the name of its file. */
    suspend fun export(run: RunRecord): String
}

@Serializable
data class RunRecord(
    val setup: GameSetup,
    /** Who played. */
    val agentLabel: String,
    val startedAtMillis: Long,
    val endedAtMillis: Long,
    val ending: Ending,
    val tally: Tally,
    val events: List<TraceEvent>,
    val mode: GameMode = GameMode.WATCH,
    val pauses: List<GameTimer.Pause> = emptyList(),
) {
    val timer: GameTimer get() = GameTimer(startedAtMillis, pauses, endedAtMillis)

    enum class Ending {
        ESCAPED,

        /** Another game was started before this one was finished. */
        ABANDONED,
    }
}
