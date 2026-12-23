package com.tharunsaiputta.lockedin.appfunctions

import android.content.Context
import android.util.Log
import androidx.appfunctions.AppFunctionDisabledException
import androidx.appfunctions.AppFunctionElementNotFoundException
import androidx.appfunctions.AppFunctionInvalidArgumentException
import androidx.appfunctions.AppFunctionManager
import androidx.appfunctions.AppFunctionNotSupportedException
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.tharunsaiputta.lockedin.LockedInApplication
import com.tharunsaiputta.lockedin.MainActivity
import com.tharunsaiputta.lockedin.core.game.GameSetup
import com.tharunsaiputta.lockedin.game.escape.engine.EscapeEngine
import com.tharunsaiputta.lockedin.game.escape.gen.Difficulty
import com.tharunsaiputta.lockedin.game.escape.gen.EscapeGenerator
import com.tharunsaiputta.lockedin.game.escape.gen.SeedCode
import com.tharunsaiputta.lockedin.game.escape.model.EscapeAction
import com.tharunsaiputta.lockedin.session.ConfirmationGate
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.measureTime
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Plays through Android's own AppFunction manager. An app may always call its own functions. */
@RunWith(AndroidJUnit4::class)
class GameOnDeviceTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val sessions = (context as LockedInApplication).sessions
    private val confirmations = confirmationsOfTheApp()
    private val caller = FunctionCaller(assertNotNull(AppFunctionManager.getInstance(context)), context.packageName)

    /** Android indexes the functions a moment after the app is installed. */
    @Before
    fun waitForIndexing() = runBlocking {
        withTimeout(60.seconds) {
            while (caller.functions().size < EscapeAction.entries.size) delay(500)
        }
    }

    @Test
    fun aHardRoomIsPlayedFromStartToEscape() = runBlocking {
        val setup = GameSetup.EscapeRoom(SeedCode(0x4F2A), "manor", Difficulty.HARD)
        val generated = EscapeGenerator().generate(setup.seed, setup.venueId, setup.difficulty)
        val engine = EscapeEngine(generated.game)
        sessions.newGame(setup)
        assertEquals(EscapeAction.alwaysAvailable, caller.enabledActions())

        val times = mutableListOf<Duration>()
        for (move in generated.solution.moves) {
            if (move.action == EscapeAction.ESCAPE) {
                assertContains(caller.fail(EscapeAction.ESCAPE).errorMessage.orEmpty(), "Waiting for the player")
                confirmations.allow(assertNotNull(confirmations.pending.value))
            }
            val expected = move.play(engine)
            times += measureTime {
                val result = caller.play(move)
                val field = if (move.action == EscapeAction.INSPECT) "description" else "message"
                assertEquals(expected, result.getString(field))
            }
            // The switch has to be done by the time the caller has its answer.
            if (!engine.state.escaped) assertEquals(engine.availableActions, caller.enabledActions(), "after $move")
        }
        assertEquals(true, sessions.status.value?.isOver)
        assertEquals(EscapeAction.alwaysAvailable, caller.enabledActions())
        Log.i("GameOnDeviceTest", "${times.size} calls, slowest ${times.max()}, average ${times.reduce(Duration::plus) / times.size}")
        Unit
    }

    @Test
    fun androidRefusesDisabledFunctionsAndTheEngineRefusesIllegalMoves() = runBlocking {
        sessions.newGame(GameSetup.ClassicLab)
        assertIs<AppFunctionDisabledException>(caller.fail(EscapeAction.OPEN_DOOR))

        SystemFunctionSwitch(context).setEnabled(EscapeAction.OPEN_DOOR, true)
        assertIs<AppFunctionNotSupportedException>(caller.fail(EscapeAction.OPEN_DOOR))

        sessions.newGame(GameSetup.ClassicLab)
        assertIs<AppFunctionDisabledException>(caller.fail(EscapeAction.OPEN_DOOR))
        Unit
    }

    @Test
    fun errorsKeepTheirTypeAndMessage() = runBlocking {
        sessions.newGame(GameSetup.ClassicLab)
        val notFound = assertIs<AppFunctionElementNotFoundException>(caller.fail(EscapeAction.PICK_UP, "crowbar"))
        assertContains(notFound.errorMessage.orEmpty(), "You see: painting")
        assertIs<AppFunctionInvalidArgumentException>(caller.fail(EscapeAction.ENTER_CODE, "741"))
        sessions.pause()
        val paused = assertIs<AppFunctionNotSupportedException>(caller.fail(EscapeAction.LOOK_AROUND))
        assertEquals("Game paused, try again shortly.", paused.errorMessage)
        sessions.resume()
    }

    /** The same object that the approval card on the screen uses. */
    private fun confirmationsOfTheApp(): ConfirmationGate {
        lateinit var confirmations: ConfirmationGate
        ActivityScenario.launch(MainActivity::class.java).use { screen ->
            screen.onActivity { confirmations = it.confirmations }
        }
        return confirmations
    }
}
