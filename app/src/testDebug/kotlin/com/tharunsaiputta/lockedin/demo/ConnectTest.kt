package com.tharunsaiputta.lockedin.demo

import android.content.Context
import android.net.Uri
import android.provider.Settings
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.tharunsaiputta.lockedin.MainActivity
import com.tharunsaiputta.lockedin.core.game.GameMode
import com.tharunsaiputta.lockedin.core.game.GameSetup
import com.tharunsaiputta.lockedin.game.escape.gen.Difficulty
import com.tharunsaiputta.lockedin.game.escape.gen.SeedCode
import com.tharunsaiputta.lockedin.game.escape.model.EscapeAction
import com.tharunsaiputta.lockedin.session.GameSessionRepository
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import javax.inject.Inject
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The Connect screen, the pill on Home and the button on Watch. */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
@Config(application = HiltTestApplication::class, qualifiers = "w390dp-h844dp-xhdpi")
class ConnectTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @get:Rule(order = 0) val hilt = HiltAndroidRule(this)

    @get:Rule(order = 1) val screen = createAndroidComposeRule<MainActivity>()

    @Inject lateinit var commands: BridgeCommands

    @Inject lateinit var agent: BridgeAgentLabelProvider

    @Inject lateinit var connection: ConnectionStatus

    @Inject lateinit var sessions: GameSessionRepository

    private val setup = GameSetup.EscapeRoom(SeedCode(0x4F2A), "lab", Difficulty.EASY)

    @Before
    fun inject() = hilt.inject()

    @Test
    fun `the screen follows a bridge from the first contact to silence`() {
        Settings.Global.putInt(context.contentResolver, Settings.Global.ADB_ENABLED, 1)
        tap("● Connect an agent")
        waitForText("USB debugging on · debug build")
        waitForText("Not heard yet")
        waitForText("No agent yet")

        command("STATUS_OR_ANYTHING")
        waitForText("lockedin_bridge · last heard", substring = true)
        waitForText("No agent yet")

        command("HELLO", "agent" to "Claude Desktop")
        waitForText("Claude Desktop said hello")

        agent.set("Claude Desktop", minutesAgo(3))
        connection.onCommand(minutesAgo(3))
        waitForText("Claude Desktop · last heard 3 min ago")
        waitForText("lockedin_bridge · last heard 3 min ago")
        tap("Back", isLast = true)
        waitForText("● Claude Desktop via adb")
    }

    @Test
    fun `it says when USB debugging is off`() {
        Settings.Global.putInt(context.contentResolver, Settings.Global.ADB_ENABLED, 0)
        tap("● Connect an agent")
        waitForText("USB debugging off · debug build")
    }

    @Test
    fun `the Agent button opens it over the game, and Back returns to the game`() {
        waitForText("● Connect an agent")
        command("NEW_GAME", "seed" to "4F2A", "venue" to "lab", "difficulty" to "easy")
        waitForText("Restart")
        for (button in listOf("Pause", "Restart", "Agent", "Tools")) screen.onNode(hasText(button)).assertIsDisplayed()
        tap("Agent")
        waitForText("Connect an agent")
        assertNotShown("4F2A")
        assertNotShown("Keypad")
        tap("Back", isLast = true)
        waitForText("Restart")
    }

    @Test
    fun `the instructions name the bridge's real tools and commands`() {
        tap("● Connect an agent")
        for (text in listOf("list_app_functions", "execute_app_function", "say")) {
            screen.onNode(hasText(text)).performScrollTo().assertIsDisplayed()
        }
        for (text in listOf("lockedin mcp-config", "lockedin call inspect target=desk")) {
            screen.onNode(hasText(text, substring = true)).performScrollTo().assertIsDisplayed()
        }
    }

    @Test
    fun `calls count as signs of life, also after a new game, but a person's moves don't`() = runBlocking<Unit> {
        agent.set("Some agent", minutesAgo(10))
        sessions.newGame(setup, GameMode.PLAY)
        sessions.tap(EscapeAction.LOOK_AROUND) { it.lookAround() }
        Thread.sleep(300)
        assertFalse(connection.current.isAgentLive(System.currentTimeMillis()))

        sessions.newGame(setup, GameMode.WATCH)
        sessions.call(EscapeAction.LOOK_AROUND) { it.lookAround() }
        screen.waitUntil(WAIT_MILLIS) { connection.current.isAgentLive(System.currentTimeMillis()) }
        val heard = connection.current
        sessions.newGame(setup, GameMode.WATCH)
        Thread.sleep(300)
        assertEquals(heard, connection.current)
    }

    @Test
    fun `asking for the status counts for the bridge but not for the agent`() {
        context.contentResolver.query(Uri.parse("content://${context.packageName}.demo/status"), null, null, null, null)?.close()
        val now = System.currentTimeMillis()
        assertTrue(connection.current.isBridgeLive(now))
        assertFalse(connection.current.isAgentLive(now))
    }

    @Test
    fun `silence starts after two minutes`() {
        val contact = Contact(bridgeMillis = 1_000, agentMillis = 1_000)
        assertTrue(contact.isAgentLive(1_000 + 119_999))
        assertFalse(contact.isAgentLive(1_000 + 120_000))
        assertFalse(Contact().isBridgeLive(5))
    }

    private fun minutesAgo(minutes: Int) = System.currentTimeMillis() - minutes * 60_000

    private fun command(name: String, vararg arguments: Pair<String, String>) = runBlocking {
        runCatching { commands.run(name, mapOf(*arguments)::get) }
    }

    private fun tap(text: String, isLast: Boolean = false) {
        waitForText(text)
        val nodes = screen.onAllNodes(hasText(text) and hasClickAction())
        nodes[if (isLast) nodes.fetchSemanticsNodes().lastIndex else 0].performClick()
        screen.waitForIdle()
    }

    private fun waitForText(text: String, substring: Boolean = false) = screen.waitUntil("\"$text\" is shown", WAIT_MILLIS) {
        screen.onAllNodes(hasText(text, substring = substring)).fetchSemanticsNodes().isNotEmpty()
    }

    private fun assertNotShown(text: String) =
        assertEquals(0, screen.onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().size, text)

    private companion object {
        const val WAIT_MILLIS = 10_000L
    }
}
