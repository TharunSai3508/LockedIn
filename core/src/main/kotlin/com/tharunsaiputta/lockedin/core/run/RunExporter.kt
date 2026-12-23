package com.tharunsaiputta.lockedin.core.run

import com.tharunsaiputta.lockedin.core.game.GameMode
import com.tharunsaiputta.lockedin.core.game.GameSetup
import com.tharunsaiputta.lockedin.core.game.GameTimer
import com.tharunsaiputta.lockedin.core.game.Player
import com.tharunsaiputta.lockedin.core.trace.TraceEvent
import com.tharunsaiputta.lockedin.game.escape.model.Progress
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
    val player: Player = if (mode == GameMode.PLAY) Player.PERSON else Player.AGENT,
    /** Null in records from before races existed. */
    val progress: Progress? = null,
    /** How the other side did. Null unless this was a race. */
    val rival: Rival? = null,
) {
    val timer: GameTimer get() = GameTimer(startedAtMillis, pauses, endedAtMillis)

    /** Each side of a race has a record of its own. */
    val fileName: String
        get() = if (mode == GameMode.RACE && player == Player.PERSON) "run-$startedAtMillis-person.json" else "run-$startedAtMillis.json"

    @Serializable
    data class Rival(
        val label: String,
        val ending: Ending,
        val progress: Progress,
        val score: Int,
        /** The file name of the other record. Null if that side never made a move. */
        val file: String?,
    )

    enum class Ending {
        ESCAPED,

        /** The other side of the race got out first. */
        LOST,

        /** Another game was started before this one was finished. */
        ABANDONED,
    }
}
