package com.tharunsaiputta.lockedin.demo

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.tharunsaiputta.lockedin.LockedInApplication
import com.tharunsaiputta.lockedin.appfunctions.functionId
import com.tharunsaiputta.lockedin.core.game.GameSetup
import com.tharunsaiputta.lockedin.game.escape.model.EscapeAction
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** The app calls its own functions through Android, for shells that can't. */
@RunWith(AndroidJUnit4::class)
class OwnFunctionsOnDeviceTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val sessions = (context as LockedInApplication).sessions

    private fun ask(method: String, argument: String? = null): String = assertNotNull(
        context.contentResolver.call(Uri.parse("content://${context.packageName}.demo"), method, argument, null),
    ).getString("json").orEmpty()

    private fun execute(action: EscapeAction, parameters: String = "{}") =
        ask("execute", """{"function":"${action.functionId}","parameters":$parameters}""")

    /** Android indexes the functions a moment after the app is installed. */
    @Before
    fun startGame() = runBlocking {
        withTimeout(60.seconds) {
            while (EscapeAction.entries.any { it.functionId !in ask("list") }) delay(500)
        }
        sessions.newGame(GameSetup.ClassicLab)
    }

    @Test
    fun callsReachTheGameAndTheirAnswersComeBack() {
        assertContains(execute(EscapeAction.LOOK_AROUND), """"name":["The study"]""")
        assertContains(execute(EscapeAction.INSPECT, """{"target":"painting"}"""), """"foundItems":["small key"]""")
        // The game itself has moved on.
        assertEquals(listOf("small key"), sessions.status.value?.board?.items)
    }

    @Test
    fun whatAndroidOrTheGameRefusesStaysRefused() {
        assertContains(execute(EscapeAction.OPEN_DOOR), """"errorCode":1002""")
        assertContains(execute(EscapeAction.ESCAPE), """"errorCode":1002""")
        assertContains(execute(EscapeAction.INSPECT, """{"target":"crowbar"}"""), """There is no \"crowbar\" here.""")
        assertContains(execute(EscapeAction.INSPECT), """"errorCode":1001""")
        assertContains(ask("execute", "{broken"), """"errorCode":1001""")
        assertContains(ask("execute", """{"function":"nope"}"""), """"errorCode":1003""")
    }
}
