package com.tharunsaiputta.lockedin.demo

import com.tharunsaiputta.lockedin.core.agent.AgentLabelProvider
import com.tharunsaiputta.lockedin.core.game.GameControl
import com.tharunsaiputta.lockedin.core.game.GameMode
import com.tharunsaiputta.lockedin.core.game.GameSetup
import com.tharunsaiputta.lockedin.core.trace.IncomingCallLog
import com.tharunsaiputta.lockedin.core.trace.TraceEvent
import com.tharunsaiputta.lockedin.game.escape.gen.Difficulty
import com.tharunsaiputta.lockedin.game.escape.gen.SeedCode
import com.tharunsaiputta.lockedin.game.escape.venue.Venues
import javax.inject.Inject

/**
 * What a laptop may ask for besides playing.
 *
 * It can neither approve an escape nor start a race, which would approve one: both are up to the person at the phone.
 */
class BridgeCommands @Inject constructor(
    private val control: GameControl,
    private val log: IncomingCallLog,
    private val agent: BridgeAgentLabelProvider,
    private val labels: AgentLabelProvider,
    private val connection: ConnectionStatus,
) {
    /**
     * Runs the command [name] and returns a short answer.
     *
     * @throws IllegalArgumentException if there is no such command or its arguments make no sense.
     */
    suspend fun run(name: String, argument: (String) -> String?): String {
        connection.onCommand()
        return answer(name, argument)
    }

    private suspend fun answer(name: String, argument: (String) -> String?): String = when (name) {
        HELLO -> {
            agent.set(argument("agent").tidy(MAX_LABEL))
            "Hello, ${labels.current()}"
        }
        SAY -> say(requireNotNull(argument("text").tidy(MAX_TEXT)) { "Nothing to say: text is missing" })
        NEW_GAME -> {
            val setup = setupFrom(argument)
            control.newGame(setup, GameMode.WATCH)
            "Started"
        }
        PAUSE -> {
            control.pause()
            "Paused"
        }
        RESUME -> {
            control.resume()
            "Resumed"
        }
        else -> throw IllegalArgumentException("Unknown command: $name")
    }

    private suspend fun say(text: String): String {
        val status = control.loadedStatus()
        // Anything else would end up in the record of a game that the agent isn't playing.
        val isPlaying = status != null && !status.isOver && status.mode != GameMode.PLAY && status.race?.isWaiting != true
        if (!isPlaying) return "Ignored: the agent isn't playing"
        log.add(TraceEvent.Note(System.currentTimeMillis(), labels.current(), text))
        return "Said"
    }

    private fun setupFrom(argument: (String) -> String?): GameSetup = when (val game = argument("game") ?: ESCAPE_ROOM) {
        CLASSIC_LAB -> GameSetup.ClassicLab
        ESCAPE_ROOM -> GameSetup.EscapeRoom(
            seed = requireNotNull(argument("seed")?.let(SeedCode::parse)) { "seed must be 4 hex digits, such as 4F2A" },
            venueId = requireNotNull(argument("venue")?.lowercase()?.takeIf { it in Venues.ids }) {
                "venue must be one of ${Venues.ids.joinToString()}"
            },
            difficulty = requireNotNull(
                Difficulty.entries.firstOrNull { it.name.equals(argument("difficulty"), ignoreCase = true) },
            ) { "difficulty must be one of ${Difficulty.entries.joinToString { it.name.lowercase() }}" },
        )
        else -> throw IllegalArgumentException("game must be $ESCAPE_ROOM or $CLASSIC_LAB, not $game")
    }

    /** One line of at most [length] characters, or null if nothing is left. */
    private fun String?.tidy(length: Int): String? =
        this?.replace(Regex("[\\s\\p{Cntrl}]+"), " ")?.trim()?.take(length)?.ifEmpty { null }

    companion object {
        const val HELLO = "HELLO"
        const val SAY = "SAY"
        const val NEW_GAME = "NEW_GAME"
        const val PAUSE = "PAUSE"
        const val RESUME = "RESUME"

        const val ESCAPE_ROOM = "escape_room"
        const val CLASSIC_LAB = "classic_lab"

        const val MAX_LABEL = 40
        const val MAX_TEXT = 200
    }
}
