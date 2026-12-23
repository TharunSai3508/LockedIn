package com.tharunsaiputta.lockedin.appfunctions

import android.content.Context
import android.util.Log
import androidx.appfunctions.AppFunctionDisabledException
import androidx.appfunctions.AppFunctionElementNotFoundException
import androidx.appfunctions.AppFunctionInvalidArgumentException
import androidx.appfunctions.AppFunctionManager
import androidx.appfunctions.AppFunctionNotSupportedException
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.performClick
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
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Plays through Android's own AppFunction manager. An app may always call its own functions. */
@RunWith(AndroidJUnit4::class)
class GameOnDeviceTest {
    @get:Rule val screen = createAndroidComposeRule<MainActivity>()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val sessions = (context as LockedInApplication).sessions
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
        tap("Continue")
        assertEquals(EscapeAction.alwaysAvailable, caller.enabledActions())

        val times = mutableListOf<Duration>()
        for (move in generated.solution.moves) {
            if (move.action == EscapeAction.ESCAPE) {
                assertContains(caller.fail(EscapeAction.ESCAPE).errorMessage.orEmpty(), "Waiting for the player")
                tap("Allow")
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

        SystemFunctionSwitch(context) { AppFunctionManager.getInstance(context) }.setEnabled(EscapeAction.OPEN_DOOR, true)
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

    private fun tap(text: String) {
        val button = hasText(text) and hasClickAction()
        screen.waitUntil(10_000) { screen.onAllNodes(button).fetchSemanticsNodes().isNotEmpty() }
        screen.onNode(button).performClick()
        screen.waitForIdle()
    }
}
