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

    private class Session(
        val setup: GameSetup,
        val engine: EscapeEngine,
        val mode: GameMode,
        var timer: GameTimer,
        var runFile: String? = null,
    ) {
        val fingerprint: Int = fingerprintOf(engine.game)
    }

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
                val wasPlayed = callLog.events.value.isNotEmpty()
                if (wasPlayed && !old.engine.state.escaped) export(old, RunRecord.Ending.ABANDONED)
            }
            confirmations.clear()
            callLog.replaceAll(emptyList())
            session = Session(setup, EscapeEngine(game), mode, GameTimer(System.currentTimeMillis()))
            save()
        }
    }

    override suspend fun pause() = setPaused(true)

    override suspend fun resume() = setPaused(false)

    private suspend fun setPaused(isPaused: Boolean) = exclusively {
        session?.takeUnless { it.engine.state.escaped }?.let {
            val now = System.currentTimeMillis()
            it.timer = if (isPaused) it.timer.pause(now) else it.timer.resume(now)
        }
        save()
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
    ): T = play(GameMode.WATCH, action, arguments, move)

    /** Like [call], for a move the person makes on the screen. Escaping needs no approval then. */
    suspend fun <T : Any> tap(
        action: EscapeAction,
        arguments: Map<String, String> = emptyMap(),
        move: (EscapeEngine) -> T,
    ): T = play(GameMode.PLAY, action, arguments, move)

    /** @param mode the kind of game that this move belongs to. It is refused in the other kind. */
    private suspend fun <T : Any> play(
        mode: GameMode,
        action: EscapeAction,
        arguments: Map<String, String>,
        move: (EscapeEngine) -> T,
    ): T {
        val timeMillis = System.currentTimeMillis()
        val start = TimeSource.Monotonic.markNow()
        fun record(outcome: Outcome) = callLog.add(
            TraceEvent.Call(
                timeMillis = timeMillis,
                agentLabel = labelFor(mode),
                function = action.functionName,
                arguments = arguments.mapValues { (_, value) -> value.take(MAX_LOGGED_ARGUMENT) },
                outcome = outcome,
                durationMillis = start.elapsedNow().inWholeMilliseconds,
            ),
        )

        return exclusively {
            // Leaves no trace: the game's record holds only the moves of whoever plays it.
            if (session?.let { it.mode != mode } == true) {
                throw GameError.NotAllowed("The player is playing this game alone.")
            }
            try {
                val engine = requirePlayable()
                val before = engine.availableActions
                if (action == EscapeAction.ESCAPE && mode == GameMode.WATCH) {
                    engine.checkCanEscape()
                    confirmations.check(ApprovalRequest(action.functionName, arguments))
                }
                val result = move(engine)
                record(successOf(result, before, engine))
                if (action == EscapeAction.ESCAPE) export(checkNotNull(session), RunRecord.Ending.ESCAPED)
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
        val engine = engineFor(saved)
        if (engine == null) {
            Log.w(TAG, "Dropping a saved game from another version of the app")
            withContext(Dispatchers.IO) { store.delete() }
            return
        }
        session = Session(
            setup = saved.setup,
            engine = engine,
            mode = saved.mode,
            timer = saved.timer,
            runFile = saved.runFile,
        )
        callLog.replaceAll(saved.events)
    }

    /** Returns null if an app update has changed what the setup builds: the old progress would make no sense there. */
    private fun engineFor(saved: SavedGame): EscapeEngine? = try {
        saved.setup.build().takeIf { fingerprintOf(it) == saved.fingerprint }?.let { EscapeEngine(it, saved.state) }
    } catch (_: IllegalArgumentException) {
        null
    }

    private suspend fun save() {
        val current = session ?: return
        val saved = SavedGame(
            setup = current.setup,
            fingerprint = current.fingerprint,
            state = current.engine.state,
            mode = current.mode,
            timer = current.timer,
            runFile = current.runFile,
            events = callLog.events.value,
        )
        withContext(Dispatchers.IO) { store.save(saved) }
    }

    private suspend fun export(finished: Session, ending: RunRecord.Ending) {
        val now = System.currentTimeMillis()
        finished.timer = finished.timer.stop(now)
        val run = RunRecord(
            setup = finished.setup,
            agentLabel = labelFor(finished.mode),
            startedAtMillis = finished.timer.startedAtMillis,
            endedAtMillis = now,
            ending = ending,
            tally = finished.engine.state.tally,
            events = callLog.events.value,
            mode = finished.mode,
            pauses = finished.timer.pauses,
        )
        try {
            finished.runFile = runs.export(run)
        } catch (e: IOException) {
            Log.w(TAG, "Couldn't save the record of this run", e)
        }
    }

    private fun refresh() {
        val current = session
        val available = current?.engine?.availableActions.orEmpty()
        // Without a game to play, the usual functions stay on so that callers can find the app and are told why.
        val isForCallers = current?.mode == GameMode.WATCH && available.isNotEmpty()
        gate.request(if (isForCallers) available else EscapeAction.alwaysAvailable)
        _status.value = current?.let {
            GameStatus(
                setup = it.setup,
                mode = it.mode,
                venue = it.engine.game.venue,
                board = it.engine.board(),
                score = it.engine.state.tally.score,
                isOver = it.engine.state.escaped,
                availableFunctions = available.map(EscapeAction::functionName).toSet(),
                timer = it.timer,
                runFile = it.runFile,
            )
        }
    }

    private fun requirePlayable(): EscapeEngine {
        val current = session ?: throw GameError.NotAllowed("No game is running. The player can start one in the app.")
        if (current.timer.isPaused) throw TryLater("Game paused, try again shortly.")
        return current.engine
    }

    private fun labelFor(mode: GameMode): String = when (mode) {
        GameMode.WATCH -> agentLabels.current()
        GameMode.PLAY -> context.getString(R.string.you)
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
