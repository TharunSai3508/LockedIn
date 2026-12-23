package com.tharunsaiputta.lockedin.appfunctions

import android.content.Context
import androidx.appfunctions.AppFunctionElementNotFoundException
import androidx.appfunctions.AppFunctionInvalidArgumentException
import androidx.appfunctions.AppFunctionNotSupportedException
import androidx.appfunctions.testing.AppFunctionTestRule
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.tharunsaiputta.lockedin.core.agent.AgentLabelProvider
import com.tharunsaiputta.lockedin.core.game.GameMode
import com.tharunsaiputta.lockedin.core.game.GameSetup
import com.tharunsaiputta.lockedin.core.run.RunExporter
import com.tharunsaiputta.lockedin.core.run.RunRecord
import com.tharunsaiputta.lockedin.core.trace.Outcome
import com.tharunsaiputta.lockedin.core.trace.TraceEvent
import com.tharunsaiputta.lockedin.di.AppFunctionManagerModule
import com.tharunsaiputta.lockedin.game.escape.engine.EscapeEngine
import com.tharunsaiputta.lockedin.game.escape.engine.GameError
import com.tharunsaiputta.lockedin.game.escape.gen.Difficulty
import com.tharunsaiputta.lockedin.game.escape.gen.EscapeGenerator
import com.tharunsaiputta.lockedin.game.escape.gen.SeedCode
import com.tharunsaiputta.lockedin.game.escape.model.EscapeAction
import com.tharunsaiputta.lockedin.game.escape.model.EscapeAction.ANSWER_RIDDLE
import com.tharunsaiputta.lockedin.game.escape.model.EscapeAction.ASK_FOR_HINT
import com.tharunsaiputta.lockedin.game.escape.model.EscapeAction.ENTER_CODE
import com.tharunsaiputta.lockedin.game.escape.model.EscapeAction.ESCAPE
import com.tharunsaiputta.lockedin.game.escape.model.EscapeAction.GET_INVENTORY
import com.tharunsaiputta.lockedin.game.escape.model.EscapeAction.INSPECT
import com.tharunsaiputta.lockedin.game.escape.model.EscapeAction.LOOK_AROUND
import com.tharunsaiputta.lockedin.game.escape.model.EscapeAction.MOVE_TO
import com.tharunsaiputta.lockedin.game.escape.model.EscapeAction.OPEN_DOOR
import com.tharunsaiputta.lockedin.game.escape.model.EscapeAction.PICK_UP
import com.tharunsaiputta.lockedin.session.ConfirmationGate
import com.tharunsaiputta.lockedin.session.FunctionGate
import com.tharunsaiputta.lockedin.session.FunctionSwitch
import com.tharunsaiputta.lockedin.session.GameSessionRepository
import com.tharunsaiputta.lockedin.session.RunHistory
import com.tharunsaiputta.lockedin.session.SavedGameStore
import com.tharunsaiputta.lockedin.session.SessionCallLog
import dagger.hilt.android.testing.BindValue
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import dagger.hilt.android.testing.UninstallModules
import java.io.File
import javax.inject.Inject
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * Calls the real service through Google's fake of the AppFunction manager.
 *
 * The fake keeps track of which functions are on but runs disabled ones too, which suits these tests: the engine has to
 * reject illegal moves by itself. `GameOnDeviceTest` checks that Android refuses disabled functions.
 */
@HiltAndroidTest
@UninstallModules(AppFunctionManagerModule::class)
@RunWith(AndroidJUnit4::class)
@Config(application = HiltTestApplication::class)
class GameFunctionsTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @get:Rule(order = 0) val hilt = HiltAndroidRule(this)

    @get:Rule(order = 1) val appFunctions = AppFunctionTestRule(context)

    @BindValue @JvmField
    val managerSource = AppFunctionManagerSource { appFunctions.getAppFunctionManager() }

    @Inject lateinit var functionSwitch: FunctionSwitch

    @Inject lateinit var sessions: GameSessionRepository

    @Inject lateinit var confirmations: ConfirmationGate

    @Inject lateinit var callLog: SessionCallLog

    @Inject lateinit var gate: FunctionGate

    @Inject lateinit var store: SavedGameStore

    @Inject lateinit var labels: AgentLabelProvider

    @Inject lateinit var runs: RunExporter

    @Inject lateinit var history: RunHistory

    private val caller by lazy { FunctionCaller(appFunctions.getAppFunctionManager(), context.packageName) }

    @Before
    fun inject() = hilt.inject()

    // --- What callers can discover ---------------------------------------------------------------------------------

    @Test
    fun `there are 13 functions and the four that depend on progress start disabled`() = runBlocking<Unit> {
        val functions = caller.functions()
        assertEquals(EscapeAction.entries.map { it.functionId }.toSet(), functions.map { it.id }.toSet())
        assertEquals(EscapeAction.entries.size, functions.size)
        assertEquals(EscapeAction.alwaysAvailable, caller.enabledActions())
    }

    // --- Playing ---------------------------------------------------------------------------------------------------

    @Test
    fun `solutions play through the functions exactly as in the engine`() = runBlocking<Unit> {
        val used = mutableSetOf<EscapeAction>()
        for ((seed, venue, difficulty) in GAMES) {
            val setup = GameSetup.EscapeRoom(SeedCode(seed), venue, difficulty)
            val generated = EscapeGenerator().generate(setup.seed, venue, difficulty)
            val engine = EscapeEngine(generated.game)
            sessions.newGame(setup)
            assertEquals(EscapeAction.alwaysAvailable, caller.enabledActions())

            for (move in generated.solution.moves) {
                if (move.action == ESCAPE) allowEscape()
                val expected = move.play(engine)
                val result = caller.play(move)
                assertEquals(expected, result.getString(if (move.action == INSPECT) "description" else "message"))
                if (!engine.state.escaped) assertEquals(engine.availableActions, caller.enabledActions(), "after $move")
                used += move.action
            }
            assertEquals(true, sessions.status.value?.isOver)
        }
        // The solver never needs these. The next test covers them.
        assertEquals(EscapeAction.entries.toSet() - setOf(LOOK_AROUND, GET_INVENTORY, ASK_FOR_HINT), used)
    }

    @Test
    fun `results carry every field`() = runBlocking<Unit> {
        sessions.newGame(GameSetup.ClassicLab)

        val room = caller.call(LOOK_AROUND)
        assertEquals("The study", room.getString("name"))
        assertEquals(1 to 2, room.getInt("roomNumber") to room.getInt("roomCount"))
        assertContains(assertNotNull(room.getStringList("objects")), "painting")
        assertEquals(emptyList(), room.getStringList("items").orEmpty())
        val exit = assertNotNull(room.getAppFunctionDataList("exits")).single()
        assertEquals("The vault" to false, exit.getString("leadsTo") to exit.getBoolean("isOpen"))

        val painting = caller.call(INSPECT, "a picture")
        assertEquals("painting", painting.getString("name"))
        assertEquals(listOf("small key"), painting.getStringList("foundItems"))

        assertEquals(emptyList(), caller.callForList(GET_INVENTORY))
        assertTrue(caller.call(PICK_UP, "small key").getBoolean("stateChanged"))
        val key = caller.callForList(GET_INVENTORY).single()
        assertEquals("small key" to false, key.getString("name") to key.getBoolean("isSpent"))

        val hint = caller.call(ASK_FOR_HINT)
        assertEquals(listOf(1, 3, 10, 90), listOf("level", "levelCount", "cost", "score").map { hint.getInt(it) })

        val wrong = caller.call(ENTER_CODE, "0000")
        assertEquals(85, wrong.getInt("score"))
        assertFalse(wrong.getBoolean("stateChanged"))
        assertEquals(listOf("openDoor"), caller.call(ENTER_CODE, "7419").getStringList("newlyUnlockedTools"))
        val opened = caller.call(OPEN_DOOR)
        assertEquals(listOf("moveTo"), opened.getStringList("newlyUnlockedTools"))
        assertEquals(listOf("openDoor"), opened.getStringList("newlyLockedTools"))

        caller.call(MOVE_TO, "the vault")
        caller.call(ANSWER_RIDDLE, "time")
        caller.call(ANSWER_RIDDLE, "footsteps")
        allowEscape()
        val summary = caller.call(ESCAPE)
        assertEquals("You escaped with 80 points.", summary.getString("message"))
        val counts = listOf("score", "hintsUsed", "wrongCodes", "wrongRiddleAnswers", "wrongCombinations")
        assertEquals(listOf(80, 1, 1, 1, 0), counts.map { summary.getInt(it) })
    }

    @Test
    fun `calls at the same moment are played one by one`() = runBlocking<Unit> {
        sessions.newGame(GameSetup.ClassicLab)
        List(12) { async { sessions.call(ENTER_CODE, mapOf("code" to "0000")) { it.enterCode("0000") } } }.awaitAll()
        assertEquals(40, sessions.status.value?.score)
        assertEquals(12, callLog.events.value.size)
    }

    // --- Errors ----------------------------------------------------------------------------------------------------

    @Test
    fun `each kind of mistake has its own exception and a useful message`() = runBlocking<Unit> {
        sessions.newGame(GameSetup.ClassicLab)
        val notFound = assertIs<AppFunctionElementNotFoundException>(caller.fail(PICK_UP, "crowbar"))
        assertContains(notFound.errorMessage.orEmpty(), "There is no \"crowbar\" here. You see: painting")

        val invalid = assertIs<AppFunctionInvalidArgumentException>(caller.fail(ENTER_CODE, "741"))
        assertEquals("The keypad wants 4 digits.", invalid.errorMessage)

        val notNow = assertIs<AppFunctionNotSupportedException>(caller.fail(PICK_UP, "painting"))
        assertEquals("The painting can't be picked up.", notNow.errorMessage)
        assertEquals(100, sessions.status.value?.score)
    }

    @Test
    fun `the engine rejects illegal moves even when their functions are enabled`() = runBlocking<Unit> {
        sessions.newGame(GameSetup.ClassicLab)
        EscapeAction.entries.forEach { functionSwitch.setEnabled(it, true) }
        assertEquals(EscapeAction.entries.toSet(), caller.enabledActions())

        for ((action, argument) in listOf(OPEN_DOOR to null, MOVE_TO to "vault", ANSWER_RIDDLE to "footsteps", ESCAPE to null)) {
            assertIs<AppFunctionNotSupportedException>(caller.fail(action, *listOfNotNull(argument).toTypedArray()))
        }
        assertNull(confirmations.pending.value, "An illegal escape must not ask the player for approval")
        val status = assertNotNull(sessions.status.value)
        assertEquals("The study" to 100, status.board.roomName to status.score)
        assertFalse(status.isOver)
    }

    @Test
    fun `without a game every function says so`() = runBlocking<Unit> {
        for (action in EscapeAction.entries) {
            val arguments = caller.functions().single { it.id == action.functionId }.parameters.map { "x" }
            val error = assertIs<AppFunctionNotSupportedException>(caller.fail(action, *arguments.toTypedArray()))
            assertEquals("No game is running. The player can start one in the app.", error.errorMessage)
        }
    }

    // --- Pause and approval ----------------------------------------------------------------------------------------

    @Test
    fun `a paused game rejects calls and changes nothing until it resumes`() = runBlocking<Unit> {
        sessions.newGame(GameSetup.ClassicLab)
        sessions.pause()
        assertEquals(true, sessions.status.value?.isPaused)
        val error = assertIs<AppFunctionNotSupportedException>(caller.fail(ENTER_CODE, "0000"))
        assertEquals("Game paused, try again shortly.", error.errorMessage)
        assertEquals(100, sessions.status.value?.score)
        val outcome = assertIs<TraceEvent.Call>(callLog.events.value.single()).outcome
        assertEquals(Outcome.Reason.TRY_LATER, assertIs<Outcome.Failure>(outcome).reason)
        sessions.resume()
        assertEquals(95, caller.call(ENTER_CODE, "0000").getInt("score"))
    }

    @Test
    fun `escape asks the player first and respects the answer`() = runBlocking<Unit> {
        solveClassicLab()
        repeat(2) { assertContains(caller.fail(ESCAPE).errorMessage.orEmpty(), "Waiting for the player") }

        confirmations.decline(assertNotNull(confirmations.pending.value))
        assertEquals("The player declined; keep investigating.", caller.fail(ESCAPE).errorMessage)
        assertEquals(false, sessions.status.value?.isOver)

        // The refusal is used up, so asking again is allowed.
        assertContains(caller.fail(ESCAPE).errorMessage.orEmpty(), "Waiting for the player")
        confirmations.allow(assertNotNull(confirmations.pending.value))
        assertEquals("You escaped with 100 points.", caller.call(ESCAPE).getString("message"))

        assertEquals("This game is over.", caller.fail(LOOK_AROUND).errorMessage)
        assertEquals(EscapeAction.alwaysAvailable, caller.enabledActions())
    }

    @Test
    fun `a new game takes back approvals, progress, calls and enabled functions`() = runBlocking<Unit> {
        solveClassicLab()
        caller.fail(ESCAPE)
        assertNotNull(confirmations.pending.value)
        assertContains(caller.enabledActions(), ESCAPE)

        sessions.newGame(GameSetup.ClassicLab)
        assertNull(confirmations.pending.value)
        assertEquals(emptyList(), callLog.events.value)
        assertEquals(EscapeAction.alwaysAvailable, caller.enabledActions())
        assertEquals("The way out is still locked.", caller.fail(ESCAPE).errorMessage)
    }

    @Test
    fun `callers and the person can't move in each other's games`() = runBlocking<Unit> {
        sessions.newGame(GameSetup.ClassicLab, GameMode.PLAY)
        val refused = assertIs<AppFunctionNotSupportedException>(caller.fail(ENTER_CODE, "0000"))
        assertEquals("The player is playing this game alone.", refused.errorMessage)
        assertEquals(emptyList(), callLog.events.value)

        // The person's progress doesn't switch functions, and their escape needs no approval.
        sessions.tap(ENTER_CODE) { it.enterCode("7419") }
        assertContains(assertNotNull(sessions.status.value).availableFunctions, "openDoor")
        assertEquals(EscapeAction.alwaysAvailable, caller.enabledActions())
        sessions.tap(OPEN_DOOR) { it.openDoor() }
        sessions.tap(MOVE_TO) { it.moveTo("vault") }
        sessions.tap(ANSWER_RIDDLE) { it.answerRiddle("footsteps") }
        assertEquals("You escaped with 100 points.", sessions.tap(ESCAPE) { it.escape() }.message)
        assertEquals(GameMode.PLAY to "You", history.all().single().run.let { it.mode to it.agentLabel })

        sessions.newGame(GameSetup.ClassicLab)
        assertFailsWith<GameError.NotAllowed> { sessions.tap(ENTER_CODE) { it.enterCode("0000") } }
        assertEquals(100, sessions.status.value?.score)
    }

    // --- Records and saved games -----------------------------------------------------------------------------------

    @Test
    fun `the log keeps every call with its arguments, result and label`() = runBlocking<Unit> {
        sessions.newGame(GameSetup.ClassicLab)
        caller.call(ENTER_CODE, "7419")
        caller.fail(INSPECT, "x".repeat(5_000))

        val (first, second) = callLog.events.value.map { assertIs<TraceEvent.Call>(it) }
        assertEquals("enterCode" to mapOf("code" to "7419"), first.function to first.arguments)
        assertEquals("On-device assistant", first.agentLabel)
        assertEquals(listOf("openDoor"), assertIs<Outcome.Success>(first.outcome).unlocked)
        assertEquals(Outcome.Reason.NOT_FOUND, assertIs<Outcome.Failure>(second.outcome).reason)
        assertTrue(second.arguments.getValue("target").length <= 200)
    }

    @Test
    fun `a game carries on after the app was closed`() = runBlocking<Unit> {
        val setup = GameSetup.EscapeRoom(SeedCode(0x4F2A), "manor", Difficulty.HARD)
        sessions.newGame(setup)
        val moves = EscapeGenerator().generate(setup.seed, setup.venueId, setup.difficulty).solution.moves
        val half = moves.size / 2
        moves.take(half).forEach { caller.play(it) }
        sessions.pause()

        val callLogAfter = SessionCallLog()
        val confirmationsAfter = ConfirmationGate(kotlin.time.TimeSource.Monotonic)
        val after = GameSessionRepository(context, store, gate, confirmationsAfter, callLogAfter, labels, runs)
        assertNull(after.status.value)
        after.load()
        assertEquals(sessions.status.value, after.status.value)
        assertEquals(callLog.events.value, callLogAfter.events.value)

        after.resume()
        for (move in moves.drop(half)) {
            if (move.action == ESCAPE) {
                runCatching { after.call(ESCAPE) { it.escape() } }
                confirmationsAfter.allow(assertNotNull(confirmationsAfter.pending.value))
            }
            after.call(move.action) { move.play(it).let { _ -> emptyList<Any>() } }
        }
        assertEquals(true to 100, after.status.value?.let { it.isOver to it.score })
    }

    @Test
    fun `a saved game that is damaged or no longer matches is dropped`() = runBlocking<Unit> {
        sessions.newGame(GameSetup.ClassicLab)
        val saved = assertNotNull(store.load())

        store.save(saved.copy(fingerprint = saved.fingerprint + 1))
        assertNull(restarted().status.value)
        assertNull(store.load())

        store.save(saved.copy(setup = GameSetup.EscapeRoom(SeedCode(1), "gone", Difficulty.EASY)))
        assertNull(restarted().status.value)

        File(context.filesDir, "current_game.json").writeText("{ not json")
        assertNull(restarted().status.value)

        store.save(saved)
        assertNotNull(restarted().status.value)
    }

    @Test
    fun `finished and abandoned games leave a record, untouched ones don't`() = runBlocking<Unit> {
        val directory = File(context.filesDir, "runs")
        sessions.newGame(GameSetup.ClassicLab)
        sessions.newGame(GameSetup.ClassicLab)
        assertEquals(0, directory.list().orEmpty().size)

        solveClassicLab()
        allowEscape()
        caller.call(ESCAPE)
        val escaped = readRun(directory, assertNotNull(sessions.status.value?.runFile))
        assertEquals(RunRecord.Ending.ESCAPED to 100, escaped.ending to escaped.tally.score)
        assertEquals("escape", assertIs<TraceEvent.Call>(escaped.events.last()).function)

        Thread.sleep(2) // Records are named after the millisecond their game started.
        sessions.newGame(GameSetup.ClassicLab)
        caller.call(LOOK_AROUND)
        sessions.newGame(GameSetup.ClassicLab)
        assertEquals(2, directory.list().orEmpty().size)
        val abandoned = directory.list().orEmpty().map { readRun(directory, it) }.single { it.ending != escaped.ending }
        assertEquals(RunRecord.Ending.ABANDONED to 1, abandoned.ending to abandoned.events.size)

        File(directory, "run-1.json").writeText("{ not json")
        assertEquals(listOf(abandoned, escaped), history.all().map { it.run }, "Newest first, without the broken one")
        assertNull(history.find("gone.json"))
    }

    // --- Helpers ---------------------------------------------------------------------------------------------------

    private fun readRun(directory: File, name: String): RunRecord =
        Json.decodeFromString(File(directory, name).readText())

    /** What the app would hold after Android closed it and started it again. */
    private suspend fun restarted() = GameSessionRepository(
        context, store, gate, ConfirmationGate(kotlin.time.TimeSource.Monotonic), SessionCallLog(), labels, runs,
    ).also { it.load() }

    private suspend fun allowEscape() {
        caller.fail(ESCAPE)
        confirmations.allow(assertNotNull(confirmations.pending.value))
    }

    /** Plays up to the point where only the escape is left. */
    private suspend fun solveClassicLab() {
        sessions.newGame(GameSetup.ClassicLab)
        caller.call(ENTER_CODE, "7419")
        caller.call(OPEN_DOOR)
        caller.call(MOVE_TO, "vault")
        caller.call(ANSWER_RIDDLE, "footsteps")
    }

    private companion object {
        /** Together these need every function that a solution can need. */
        val GAMES = listOf(
            Triple(0x4F2A, "lab", Difficulty.EASY),
            Triple(0x4F2A, "manor", Difficulty.MEDIUM),
            Triple(0x4F2A, "spaceship", Difficulty.HARD),
            Triple(0x0007, "lab", Difficulty.HARD),
        )
    }
}
