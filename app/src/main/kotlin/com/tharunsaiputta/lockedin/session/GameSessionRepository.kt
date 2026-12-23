package com.tharunsaiputta.lockedin.session

import android.content.Context
import android.util.Log
import com.tharunsaiputta.lockedin.R
import com.tharunsaiputta.lockedin.core.agent.AgentLabelProvider
import com.tharunsaiputta.lockedin.core.game.GameControl
import com.tharunsaiputta.lockedin.core.game.GameMode
import com.tharunsaiputta.lockedin.core.game.GameSetup
import com.tharunsaiputta.lockedin.core.game.GameStatus
import com.tharunsaiputta.lockedin.core.game.GameTimer
import com.tharunsaiputta.lockedin.core.game.Player
import com.tharunsaiputta.lockedin.core.game.RaceStatus
import com.tharunsaiputta.lockedin.core.run.RunExporter
import com.tharunsaiputta.lockedin.core.run.RunRecord
import com.tharunsaiputta.lockedin.core.trace.Outcome
import com.tharunsaiputta.lockedin.core.trace.TraceEvent
import com.tharunsaiputta.lockedin.game.escape.engine.EscapeEngine
import com.tharunsaiputta.lockedin.game.escape.engine.GameError
import com.tharunsaiputta.lockedin.game.escape.model.ActionResult
import com.tharunsaiputta.lockedin.game.escape.model.EscapeAction
import com.tharunsaiputta.lockedin.game.escape.model.EscapeGame
import com.tharunsaiputta.lockedin.game.escape.model.GameSummary
import com.tharunsaiputta.lockedin.game.escape.model.Hint
import com.tharunsaiputta.lockedin.game.escape.model.InventoryItem
import com.tharunsaiputta.lockedin.game.escape.model.ItemDetail
import com.tharunsaiputta.lockedin.game.escape.model.RoomView
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.TimeSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Holds the current game, whoever plays it. Moves and controls run one at a time.
 *
 * The game is saved after every move and picked up again when the app's process restarts.
 */
@Singleton
class GameSessionRepository @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val store: SavedGameStore,
    private val gate: FunctionGate,
    private val confirmations: ConfirmationGate,
    private val callLog: SessionCallLog,
    private val agentLabels: AgentLabelProvider,
    private val runs: RunExporter,
) : GameControl {

    /** @property engines the game of each side. They share nothing but the setup. */
    private class Session(
        val setup: GameSetup,
        val game: EscapeGame,
        val engines: Map<Player, EscapeEngine>,
        val mode: GameMode,
        var timer: GameTimer,
        /** True for a race that hasn't begun. The timer is paused until then. */
        var isWaiting: Boolean,
        var runFile: String? = null,
    ) {
        val fingerprint: Int = fingerprintOf(game)

        /** The first side to get out ends the game for both. */
        val winner: Player? get() = engines.entries.firstOrNull { it.value.state.escaped }?.key
    }

    /** The person's moves in a race. In other games [callLog] holds the moves of whoever plays. */
    private val personLog = SessionCallLog()

    private val lock = Mutex()
    private var session: Session? = null
    private var isLoaded = false

    private val _status = MutableStateFlow<GameStatus?>(null)
    override val status: StateFlow<GameStatus?> = _status.asStateFlow()

    /** Picks up the saved game, if there is one. Every other function here does so too when needed. */
    suspend fun load() = exclusively {}

    override suspend fun newGame(setup: GameSetup, mode: GameMode) {
        val game = withContext(Dispatchers.Default) { setup.build() }
        exclusively(rewriteGate = true) {
            session?.let { old ->
                if (old.winner == null) export(old)
            }
            confirmations.clear()
            callLog.replaceAll(emptyList())
            personLog.replaceAll(emptyList())
            val now = System.currentTimeMillis()
            val isRace = mode == GameMode.RACE
            session = Session(
                setup = setup,
                game = game,
                engines = playersIn(mode).associateWith { EscapeEngine(game) },
                mode = mode,
                timer = GameTimer(now).let { if (isRace) it.pause(now) else it },
                isWaiting = isRace,
            )
            save()
        }
    }

    override suspend fun pause() = setPaused(true)

    override suspend fun resume() = setPaused(false)

    private suspend fun setPaused(isPaused: Boolean) = exclusively {
        session?.takeUnless { it.winner != null || it.isWaiting }?.let {
            val now = System.currentTimeMillis()
            it.timer = if (isPaused) it.timer.pause(now) else it.timer.resume(now)
        }
        save()
    }

    /** Begins a waiting race without the agent. It can still join in. */
    suspend fun startRace() = exclusively {
        session?.takeIf { it.isWaiting }?.let { begin(it, System.currentTimeMillis()) }
        save()
    }

    private fun begin(race: Session, timeMillis: Long) {
        race.isWaiting = false
        race.timer = GameTimer(timeMillis)
    }

    /**
     * Plays one [move] for a caller of the app's functions and records it.
     *
     * @throws GameError if there is no game to play, or the rules or the player don't allow the move.
     */
    suspend fun <T : Any> call(
        action: EscapeAction,
        arguments: Map<String, String> = emptyMap(),
        move: (EscapeEngine) -> T,
    ): T = play(Player.AGENT, action, arguments, move)

    /** Like [call], for a move the person makes on the screen. Escaping needs no approval then. */
    suspend fun <T : Any> tap(
        action: EscapeAction,
        arguments: Map<String, String> = emptyMap(),
        move: (EscapeEngine) -> T,
    ): T = play(Player.PERSON, action, arguments, move)

    private suspend fun <T : Any> play(
        player: Player,
        action: EscapeAction,
        arguments: Map<String, String>,
        move: (EscapeEngine) -> T,
    ): T {
        val timeMillis = System.currentTimeMillis()
        val start = TimeSource.Monotonic.markNow()
        fun record(outcome: Outcome) = logOf(player).add(
            TraceEvent.Call(
                timeMillis = timeMillis,
                agentLabel = labelFor(player),
                function = action.functionName,
                arguments = arguments.mapValues { (_, value) -> value.take(MAX_LOGGED_ARGUMENT) },
                outcome = outcome,
                durationMillis = start.elapsedNow().inWholeMilliseconds,
            ),
        )

        return exclusively {
            // Leaves no trace: the game's record holds only the moves of whoever plays it.
            if (session?.let { player !in it.engines } == true) {
                throw GameError.NotAllowed("The player is playing this game alone.")
            }
            // The agent's first call starts a race, so that nobody gets a head start.
            session?.takeIf { it.isWaiting && player == Player.AGENT }?.let { begin(it, timeMillis) }
            try {
                val engine = requirePlayable(player)
                val before = engine.availableActions
                // A person needs no approval, and starting a race approves the agent's escape in it.
                if (action == EscapeAction.ESCAPE && session?.mode == GameMode.WATCH) {
                    engine.checkCanEscape()
                    confirmations.check(ApprovalRequest(action.functionName, arguments))
                }
                val result = move(engine)
                record(successOf(result, before, engine))
                if (action == EscapeAction.ESCAPE) export(checkNotNull(session))
                result
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                record(failureOf(e))
                throw e
            } finally {
                save()
            }
        }
    }

    /**
     * Runs [block] on its own, with the saved game loaded, then brings [status] and the function gate up to date. Once
     * started it finishes even if the caller gives up, so that the game, its record and the saved copy always agree.
     */
    private suspend fun <T> exclusively(rewriteGate: Boolean = false, block: suspend () -> T): T {
        try {
            return withContext(Dispatchers.Default) {
                lock.withLock {
                    withContext(NonCancellable) {
                        try {
                            loadOnce()
                            block()
                        } finally {
                            refresh()
                        }
                    }
                }
            }
        } finally {
            gate.update(rewriteGate)
        }
    }

    private suspend fun loadOnce() {
        if (isLoaded) return
        isLoaded = true
        val saved = withContext(Dispatchers.IO) { store.load() } ?: return
        val engines = enginesFor(saved)
        if (engines == null) {
            Log.w(TAG, "Dropping a saved game from another version of the app")
            withContext(Dispatchers.IO) { store.delete() }
            return
        }
        session = Session(
            setup = saved.setup,
            game = engines.values.first().game,
            engines = engines,
            mode = saved.mode,
            timer = saved.timer,
            isWaiting = saved.isWaiting,
            runFile = saved.runFile,
        )
        saved.events.forEach { (player, events) -> logOf(player).replaceAll(events) }
    }

    /** Returns null if an app update has changed what the setup builds: the old progress would make no sense there. */
    private fun enginesFor(saved: SavedGame): Map<Player, EscapeEngine>? = try {
        require(saved.states.keys == playersIn(saved.mode)) { "The saved sides don't fit the mode" }
        saved.setup.build().takeIf { fingerprintOf(it) == saved.fingerprint }
            ?.let { game -> saved.states.mapValues { (_, state) -> EscapeEngine(game, state) } }
    } catch (_: IllegalArgumentException) {
        null
    }

    private suspend fun save() {
        val current = session ?: return
        val saved = SavedGame(
            setup = current.setup,
            fingerprint = current.fingerprint,
            states = current.engines.mapValues { it.value.state },
            mode = current.mode,
            timer = current.timer,
            isWaiting = current.isWaiting,
            runFile = current.runFile,
            events = current.engines.keys.associateWith { logOf(it).events.value },
        )
        withContext(Dispatchers.IO) { store.save(saved) }
    }

    /** Stops the clock and leaves a record for each side that has made a move. */
    private suspend fun export(finished: Session) {
        val now = System.currentTimeMillis()
        finished.timer = finished.timer.stop(now)
        val records = finished.engines.keys
            .filter { logOf(it).events.value.isNotEmpty() }
            .associateWith { recordOf(finished, it, now) }
        for ((player, record) in records) {
            val rival = (finished.engines.keys - player).singleOrNull()?.let { other ->
                val engine = finished.engines.getValue(other)
                RunRecord.Rival(
                    label = labelFor(other),
                    ending = endingOf(finished, other),
                    progress = engine.progress(),
                    score = engine.state.tally.score,
                    file = records[other]?.fileName,
                )
            }
            try {
                val file = runs.export(record.copy(rival = rival))
                if (player == finished.winner) finished.runFile = file
            } catch (e: IOException) {
                Log.w(TAG, "Couldn't save the record of this run", e)
            }
        }
    }

    private fun recordOf(finished: Session, player: Player, now: Long): RunRecord {
        val engine = finished.engines.getValue(player)
        return RunRecord(
            setup = finished.setup,
            agentLabel = labelFor(player),
            startedAtMillis = finished.timer.startedAtMillis,
            endedAtMillis = now,
            ending = endingOf(finished, player),
            tally = engine.state.tally,
            events = logOf(player).events.value,
            mode = finished.mode,
            pauses = finished.timer.pauses,
            player = player,
            progress = engine.progress(),
        )
    }

    private fun endingOf(finished: Session, player: Player): RunRecord.Ending = when (finished.winner) {
        null -> RunRecord.Ending.ABANDONED
        player -> RunRecord.Ending.ESCAPED
        else -> RunRecord.Ending.LOST
    }

    private fun refresh() {
        val current = session
        val forCallers = current?.takeIf { it.winner == null }?.engines?.get(Player.AGENT)?.availableActions
        // Without a game to play, the usual functions stay on so that callers can find the app and are told why.
        gate.request(forCallers ?: EscapeAction.alwaysAvailable)
        _status.value = current?.let {
            val shown = it.engines[Player.PERSON] ?: it.engines.getValue(Player.AGENT)
            GameStatus(
                setup = it.setup,
                mode = it.mode,
                venue = it.game.venue,
                board = shown.board(),
                score = shown.state.tally.score,
                isOver = it.winner != null,
                availableFunctions = shown.availableActions.map(EscapeAction::functionName).toSet(),
                progress = shown.progress(),
                timer = it.timer,
                runFile = it.runFile,
                race = if (it.mode != GameMode.RACE) null else RaceStatus(
                    isWaiting = it.isWaiting,
                    agentProgress = it.engines.getValue(Player.AGENT).progress(),
                    winner = it.winner,
                ),
            )
        }
    }

    private fun requirePlayable(player: Player): EscapeEngine {
        val current = session ?: throw GameError.NotAllowed("No game is running. The player can start one in the app.")
        when (current.winner) {
            null, player -> Unit // The engine itself refuses moves after its own escape.
            Player.PERSON -> throw GameError.NotAllowed("This race is over. The player got out first.")
            Player.AGENT -> throw GameError.NotAllowed("This race is over. The agent got out first.")
        }
        if (current.isWaiting) throw TryLater("The race hasn't started yet.")
        if (current.timer.isPaused) throw TryLater("Game paused, try again shortly.")
        return current.engines.getValue(player)
    }

    private fun playersIn(mode: GameMode): Set<Player> = when (mode) {
        GameMode.WATCH -> setOf(Player.AGENT)
        GameMode.PLAY -> setOf(Player.PERSON)
        GameMode.RACE -> setOf(Player.AGENT, Player.PERSON)
    }

    private fun logOf(player: Player): SessionCallLog =
        if (session?.mode == GameMode.RACE && player == Player.PERSON) personLog else callLog

    private fun labelFor(player: Player): String = when (player) {
        Player.AGENT -> agentLabels.current()
        Player.PERSON -> context.getString(R.string.you)
    }

    private fun successOf(result: Any, before: Set<EscapeAction>, engine: EscapeEngine): Outcome.Success {
        val message = when (result) {
            is ActionResult -> result.message
            is GameSummary -> result.message
            is Hint -> result.text
            is ItemDetail -> result.description
            is RoomView -> "${result.name}. ${result.description}"
            is List<*> -> result.filterIsInstance<InventoryItem>().joinToString { it.name }.ifEmpty { "Nothing" }
            else -> error("No description for ${result::class}")
        }
        // The end of the game takes everything away, which isn't worth listing.
        val after = if (engine.state.escaped) before else engine.availableActions
        return Outcome.Success(
            message = message,
            unlocked = (after - before).map(EscapeAction::functionName),
            locked = (before - after).map(EscapeAction::functionName),
        )
    }

    private fun failureOf(error: Exception): Outcome.Failure {
        val reason = when (error) {
            is TryLater -> Outcome.Reason.TRY_LATER
            is GameError.NotFound -> Outcome.Reason.NOT_FOUND
            is GameError.InvalidInput -> Outcome.Reason.INVALID_INPUT
            is GameError.NotAllowed -> Outcome.Reason.NOT_ALLOWED
            else -> Outcome.Reason.UNEXPECTED
        }
        return Outcome.Failure(reason, error.message.orEmpty())
    }

    private companion object {
        const val TAG = "GameSession"
        const val MAX_LOGGED_ARGUMENT = 200

        fun fingerprintOf(game: EscapeGame): Int = game.toString().hashCode()
    }
}
