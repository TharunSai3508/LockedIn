package com.tharunsaiputta.lockedin.appfunctions

import android.content.Context
import androidx.appfunctions.AppFunctionNotSupportedException
import androidx.appfunctions.testing.AppFunctionTestRule
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.tharunsaiputta.lockedin.core.agent.AgentLabelProvider
import com.tharunsaiputta.lockedin.core.game.GameMode
import com.tharunsaiputta.lockedin.core.game.GameSetup
import com.tharunsaiputta.lockedin.core.game.Player
import com.tharunsaiputta.lockedin.core.run.RunExporter
import com.tharunsaiputta.lockedin.core.run.RunRecord
import com.tharunsaiputta.lockedin.core.trace.TraceEvent
import com.tharunsaiputta.lockedin.di.AppFunctionManagerModule
import com.tharunsaiputta.lockedin.game.escape.engine.EscapeEngine
import com.tharunsaiputta.lockedin.game.escape.engine.GameError
import com.tharunsaiputta.lockedin.game.escape.gen.Difficulty
import com.tharunsaiputta.lockedin.game.escape.gen.EscapeGenerator
import com.tharunsaiputta.lockedin.game.escape.gen.SeedCode
import com.tharunsaiputta.lockedin.game.escape.model.EscapeAction
import com.tharunsaiputta.lockedin.game.escape.model.Progress
import com.tharunsaiputta.lockedin.game.escape.solve.Move
import com.tharunsaiputta.lockedin.session.ConfirmationGate
import com.tharunsaiputta.lockedin.session.FunctionGate
import com.tharunsaiputta.lockedin.session.GameSessionRepository
import com.tharunsaiputta.lockedin.session.RunHistory
import com.tharunsaiputta.lockedin.session.SavedGameStore
import com.tharunsaiputta.lockedin.session.SessionCallLog
import com.tharunsaiputta.lockedin.session.TryLater
import dagger.hilt.android.testing.BindValue
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import dagger.hilt.android.testing.UninstallModules
import javax.inject.Inject
import kotlin.random.Random
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.TimeSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** An agent and a person in the same room, each in a copy of their own. */
@HiltAndroidTest
@UninstallModules(AppFunctionManagerModule::class)
@RunWith(AndroidJUnit4::class)
@Config(application = HiltTestApplication::class)
class RaceTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @get:Rule(order = 0) val hilt = HiltAndroidRule(this)

    @get:Rule(order = 1) val appFunctions = AppFunctionTestRule(context)

    @BindValue @JvmField
    val managerSource = AppFunctionManagerSource { appFunctions.getAppFunctionManager() }

    @Inject lateinit var sessions: GameSessionRepository

    @Inject lateinit var confirmations: ConfirmationGate

    @Inject lateinit var callLog: SessionCallLog

    @Inject lateinit var gate: FunctionGate

    @Inject lateinit var store: SavedGameStore

    @Inject lateinit var labels: AgentLabelProvider

    @Inject lateinit var runs: RunExporter

    @Inject lateinit var history: RunHistory

    private val caller by lazy { FunctionCaller(appFunctions.getAppFunctionManager(), context.packageName) }
    private val status get() = assertNotNull(sessions.status.value)
    private val race get() = assertNotNull(status.race)

    @Before
    fun inject() = hilt.inject()

    // --- Two games that share nothing --------------------------------------------------------------------------------

    @Test
    fun `no move of one side changes anything for the other`() = runBlocking<Unit> {
        for ((venue, difficulty) in listOf("lab" to Difficulty.EASY, "manor" to Difficulty.MEDIUM, "spaceship" to Difficulty.HARD)) {
            val setup = GameSetup.EscapeRoom(SeedCode(0x4F2A), venue, difficulty)
            val generated = EscapeGenerator().generate(setup.seed, venue, difficulty)
            // What each side should see, played on engines that have never heard of each other.
            val agent = EscapeEngine(generated.game)
            val person = EscapeEngine(generated.game)
            sessions.newGame(setup, GameMode.RACE)
            sessions.startRace()

            val hint = Move(EscapeAction.ASK_FOR_HINT)
            val wrongCode = Move(EscapeAction.ENTER_CODE, "")
            val solution = generated.solution.moves.dropLast(1)
            val agentMoves = ArrayDeque(listOf(hint, wrongCode) + solution)
            val personMoves = ArrayDeque(solution.flatMap { listOf(Move(EscapeAction.LOOK_AROUND), it) } + hint)
            val random = Random(7)
            while (agentMoves.isNotEmpty() || personMoves.isNotEmpty()) {
                val isAgentsTurn = personMoves.isEmpty() || agentMoves.isNotEmpty() && random.nextBoolean()
                if (isAgentsTurn) {
                    val move = agentMoves.removeFirst()
                    val expected = runCatching { move.play(agent) }
                    val response = runCatching { sessions.call<Any>(move.action, move.named()) { it.apply(move) } }
                    assertEquals(expected.isSuccess, response.isSuccess, "$move")
                } else {
                    val move = personMoves.removeFirst()
                    move.play(person)
                    sessions.tap<Any>(move.action, move.named()) { it.apply(move) }
                }
                assertEquals(person.board(), status.board)
                assertEquals(person.state.tally.score, status.score)
                assertEquals(person.availableActions.map { it.functionName }.toSet(), status.availableFunctions)
                assertEquals(person.progress() to agent.progress(), status.progress to race.agentProgress)
                assertEquals(agent.availableActions, caller.enabledActions())
                val saved = assertNotNull(store.load())
                assertEquals(mapOf(Player.AGENT to agent.state, Player.PERSON to person.state), saved.states)
            }
            assertTrue(callLog.events.value.all { it.agentLabel == "On-device assistant" })
        }
    }

    // --- Starting ----------------------------------------------------------------------------------------------------

    @Test
    fun `the clock and the room wait for the agent's first call`() = runBlocking<Unit> {
        sessions.newGame(GameSetup.ClassicLab, GameMode.RACE)
        assertTrue(race.isWaiting)
        assertEquals(false, status.isPaused)
        val refused = assertFailsWith<TryLater> { sessions.tap<Any>(EscapeAction.LOOK_AROUND) { it.lookAround() } }
        assertEquals("The race hasn't started yet.", refused.message)
        sessions.resume()
        assertTrue(race.isWaiting, "Resume must not start a race")
        Thread.sleep(30)
        assertEquals(0, status.timer.elapsedAt(System.currentTimeMillis()))

        val before = System.currentTimeMillis()
        caller.call(EscapeAction.LOOK_AROUND)
        assertEquals(false, race.isWaiting)
        assertTrue(status.timer.startedAtMillis >= before)
        sessions.tap<Any>(EscapeAction.LOOK_AROUND) { it.lookAround() }
    }

    // --- Ending ------------------------------------------------------------------------------------------------------

    @Test
    fun `the agent wins without asking, and both sides get a record`() = runBlocking<Unit> {
        sessions.newGame(GameSetup.ClassicLab, GameMode.RACE)
        solve { action, argument -> caller.call(action, *listOfNotNull(argument).toTypedArray()) }
        sessions.tap<Any>(EscapeAction.ENTER_CODE, mapOf("code" to "0000")) { it.enterCode("0000") }
        caller.call(EscapeAction.ESCAPE)
        assertNull(confirmations.pending.value)

        assertEquals(Player.AGENT, race.winner)
        assertTrue(status.isOver)
        assertEquals(EscapeAction.alwaysAvailable, caller.enabledActions())
        val refused = assertFailsWith<GameError.NotAllowed> { sessions.tap<Any>(EscapeAction.LOOK_AROUND) { it.lookAround() } }
        assertEquals("This race is over. The agent got out first.", refused.message)

        val won = assertNotNull(history.find(assertNotNull(status.runFile))).run
        assertEquals(Player.AGENT to RunRecord.Ending.ESCAPED, won.player to won.ending)
        val rival = assertNotNull(won.rival)
        assertEquals(RunRecord.Ending.LOST to 95, rival.ending to rival.score)
        val lost = assertNotNull(history.find(assertNotNull(rival.file))).run
        assertEquals("You" to RunRecord.Ending.LOST, lost.agentLabel to lost.ending)
        assertEquals(status.runFile, lost.rival?.file)
        assertEquals(1, lost.events.size)
        assertEquals(Progress(won.progress!!.total, won.progress!!.total), won.progress)
        assertEquals(2, history.all().size)
    }

    @Test
    fun `the person wins, and the agent is told so`() = runBlocking<Unit> {
        sessions.newGame(GameSetup.ClassicLab, GameMode.RACE)
        caller.call(EscapeAction.LOOK_AROUND)
        personSolves()
        sessions.tap<Any>(EscapeAction.ESCAPE) { it.escape() }
        assertEquals(Player.PERSON, race.winner)
        val refused = assertIs<AppFunctionNotSupportedException>(caller.fail(EscapeAction.ESCAPE))
        assertEquals("This race is over. The player got out first.", refused.errorMessage)
        assertEquals("You", assertNotNull(history.find(assertNotNull(status.runFile))).run.agentLabel)
    }

    @Test
    fun `an agent that never came leaves no record`() = runBlocking<Unit> {
        sessions.newGame(GameSetup.ClassicLab, GameMode.RACE)
        sessions.startRace()
        personSolves()
        sessions.tap<Any>(EscapeAction.ESCAPE) { it.escape() }
        val run = history.all().single().run
        assertEquals("You", run.agentLabel)
        assertNull(assertNotNull(run.rival).file)
    }

    @Test
    fun `of two escapes at the same moment exactly one wins`() = runBlocking<Unit> {
        repeat(20) {
            sessions.newGame(GameSetup.ClassicLab, GameMode.RACE)
            solve { action, argument -> caller.call(action, *listOfNotNull(argument).toTypedArray()) }
            personSolves()
            val escapes = listOf(
                async(Dispatchers.Default) { runCatching { sessions.call<Any>(EscapeAction.ESCAPE) { it.escape() } } },
                async(Dispatchers.Default) { runCatching { sessions.tap<Any>(EscapeAction.ESCAPE) { it.escape() } } },
            ).awaitAll()
            assertEquals(1, escapes.count { it.isSuccess })
            assertEquals(if (escapes[0].isSuccess) Player.AGENT else Player.PERSON, race.winner)
            Thread.sleep(2) // Records are named after the millisecond their game started.
        }
        val endings = history.all().map { it.run.ending }
        assertEquals(20 to 20, endings.count { it == RunRecord.Ending.ESCAPED } to endings.count { it == RunRecord.Ending.LOST })
    }

    // --- Pause, restart and coming back ------------------------------------------------------------------------------

    @Test
    fun `a pause stops both sides`() = runBlocking<Unit> {
        sessions.newGame(GameSetup.ClassicLab, GameMode.RACE)
        caller.call(EscapeAction.LOOK_AROUND)
        sessions.pause()
        assertTrue(status.isPaused)
        assertEquals("Game paused, try again shortly.", caller.fail(EscapeAction.LOOK_AROUND).errorMessage)
        assertFailsWith<TryLater> { sessions.tap<Any>(EscapeAction.LOOK_AROUND) { it.lookAround() } }
        sessions.resume()
        caller.call(EscapeAction.LOOK_AROUND)
        sessions.tap<Any>(EscapeAction.LOOK_AROUND) { it.lookAround() }
    }

    @Test
    fun `a restart gives up both sides and waits again`() = runBlocking<Unit> {
        sessions.newGame(GameSetup.ClassicLab, GameMode.RACE)
        caller.call(EscapeAction.ENTER_CODE, "7419")
        sessions.tap<Any>(EscapeAction.LOOK_AROUND) { it.lookAround() }
        sessions.newGame(status.setup, status.mode)
        assertTrue(race.isWaiting)
        assertEquals(emptyList(), callLog.events.value)
        assertEquals(EscapeAction.alwaysAvailable, caller.enabledActions())
        assertEquals(listOf(RunRecord.Ending.ABANDONED, RunRecord.Ending.ABANDONED), history.all().map { it.run.ending })

        // Nothing of the old race may show up in the new one's records.
        sessions.newGame(status.setup, status.mode)
        assertEquals(2, history.all().size)
    }

    @Test
    fun `a race goes on after the app was closed, even before it has begun`() = runBlocking<Unit> {
        sessions.newGame(GameSetup.ClassicLab, GameMode.RACE)
        assertEquals(status, restarted().status.value)

        caller.call(EscapeAction.ENTER_CODE, "7419")
        sessions.tap<Any>(EscapeAction.ENTER_CODE, mapOf("code" to "0000")) { it.enterCode("0000") }
        val after = restarted()
        assertEquals(status, after.status.value)
        after.call<Any>(EscapeAction.OPEN_DOOR) { it.openDoor() }
        assertFailsWith<GameError.NotAllowed> { after.tap<Any>(EscapeAction.OPEN_DOOR) { it.openDoor() } }

        // The person's earlier move is still in the record.
        after.newGame(GameSetup.ClassicLab, GameMode.WATCH)
        val person = history.all().map { it.run }.single { it.player == Player.PERSON }
        assertEquals(listOf("enterCode", "openDoor"), person.events.map { (it as TraceEvent.Call).function })
    }

    // --- Helpers -----------------------------------------------------------------------------------------------------

    private suspend fun restarted() = GameSessionRepository(
        context, store, gate, ConfirmationGate(TimeSource.Monotonic), SessionCallLog(), labels, runs,
    ).also { it.load() }

    /** Everything but the escape itself. */
    private inline fun solve(play: (EscapeAction, String?) -> Unit) {
        play(EscapeAction.ENTER_CODE, "7419")
        play(EscapeAction.OPEN_DOOR, null)
        play(EscapeAction.MOVE_TO, "vault")
        play(EscapeAction.ANSWER_RIDDLE, "footsteps")
    }

    private suspend fun personSolves() = solve { action, argument ->
        val move = Move(action, listOfNotNull(argument))
        sessions.tap<Any>(action, move.named()) { it.apply(move) }
    }

    private fun Move.named(): Map<String, String> = arguments.withIndex().associate { "argument${it.index}" to it.value }

    /** Plays [move] and returns something the log can describe. */
    private fun EscapeEngine.apply(move: Move): List<Any> = emptyList<Any>().also { move.play(this) }
}
