package com.tharunsaiputta.lockedin.ui

import android.content.Context
import androidx.appfunctions.testing.AppFunctionTestRule
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.SemanticsNodeInteractionCollection
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.tharunsaiputta.lockedin.MainActivity
import com.tharunsaiputta.lockedin.appfunctions.AppFunctionManagerSource
import com.tharunsaiputta.lockedin.appfunctions.FunctionCaller
import com.tharunsaiputta.lockedin.core.game.GameMode
import com.tharunsaiputta.lockedin.core.game.GameSetup
import com.tharunsaiputta.lockedin.core.trace.Outcome
import com.tharunsaiputta.lockedin.core.trace.TraceEvent
import com.tharunsaiputta.lockedin.di.AppFunctionManagerModule
import com.tharunsaiputta.lockedin.game.escape.engine.EscapeEngine
import com.tharunsaiputta.lockedin.game.escape.gen.Difficulty
import com.tharunsaiputta.lockedin.game.escape.gen.EscapeGenerator
import com.tharunsaiputta.lockedin.game.escape.gen.SeedCode
import com.tharunsaiputta.lockedin.game.escape.model.EscapeAction
import com.tharunsaiputta.lockedin.game.escape.solve.Move
import com.tharunsaiputta.lockedin.session.GameSessionRepository
import com.tharunsaiputta.lockedin.session.SessionCallLog
import dagger.hilt.android.testing.BindValue
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import dagger.hilt.android.testing.UninstallModules
import javax.inject.Inject
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Uses the app only through its screen, while functions are called from outside. */
@HiltAndroidTest
@UninstallModules(AppFunctionManagerModule::class)
@RunWith(AndroidJUnit4::class)
@Config(application = HiltTestApplication::class, qualifiers = "w390dp-h844dp-xhdpi")
class ScreensTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @get:Rule(order = 0) val hilt = HiltAndroidRule(this)

    @get:Rule(order = 1) val appFunctions = AppFunctionTestRule(context)

    @get:Rule(order = 2) val screen = createAndroidComposeRule<MainActivity>()

    @BindValue @JvmField
    val managerSource = AppFunctionManagerSource { appFunctions.getAppFunctionManager() }

    @Inject lateinit var sessions: GameSessionRepository

    @Inject lateinit var callLog: SessionCallLog

    private val caller by lazy { FunctionCaller(appFunctions.getAppFunctionManager(), context.packageName) }

    @Before
    fun inject() = hilt.inject()

    // --- A person plays --------------------------------------------------------------------------------------------

    @Test
    fun `an easy room is finished by tapping`() = playByTapping("lab", Difficulty.EASY)

    @Test
    fun `every kind of move can be tapped`() {
        val used = mutableSetOf<EscapeAction>()
        for ((venue, difficulty) in listOf("manor" to Difficulty.MEDIUM, "spaceship" to Difficulty.HARD, "lab" to Difficulty.HARD)) {
            playByTapping(venue, difficulty)
            used += solution(venue, difficulty).map { it.action }
            tap("Try another setting")
        }
        // Looking around and the inventory are always on the screen. The next test covers hints.
        val notNeeded = setOf(EscapeAction.LOOK_AROUND, EscapeAction.GET_INVENTORY, EscapeAction.ASK_FOR_HINT)
        assertEquals(EscapeAction.entries.toSet() - notNeeded, used)
    }

    @Test
    fun `mistakes and hints show their message and cost points`() {
        start("lab", Difficulty.EASY, GameMode.PLAY)
        type("Keypad code", "00")
        tap("Enter")
        waitForText("95 pts")
        tap("Hint · −10")
        waitForText("85 pts")
        waitForText("hides more than it shows", substring = true)
        type("Keypad code", "1")
        tap("Enter")
        waitForText("The keypad wants 2 digits.")
        waitForText("85 pts")
    }

    @Test
    fun `function calls are refused while a person plays and leave no trace`() {
        start("lab", Difficulty.EASY, GameMode.PLAY)
        runBlocking {
            assertEquals("The player is playing this game alone.", caller.fail(EscapeAction.ENTER_CODE, "00").errorMessage)
            assertEquals(EscapeAction.alwaysAvailable, caller.enabledActions())
        }
        assertEquals(emptyList(), callLog.events.value)
        assertEquals(100, sessions.status.value?.score)
    }

    // --- An assistant plays ----------------------------------------------------------------------------------------

    @Test
    fun `calls appear live and the escape waits for a tap on Allow`() {
        start("lab", Difficulty.EASY, GameMode.WATCH)
        waitForText("INCOMING · On-device assistant")
        waitForText("0 calls · 0 errors")

        runBlocking { caller.fail(EscapeAction.PICK_UP, "crowbar") }
        waitForText("pickUp(\"crowbar\")")
        waitForText("✗ ElementNotFound", substring = true)
        waitForText("1 call · 1 error")

        val moves = solution("lab", Difficulty.EASY)
        runBlocking { moves.dropLast(1).forEach { caller.play(it) } }
        waitForText("+1 tool unlocked")
        waitForText("escape()")

        assertContains(runBlocking { caller.fail(EscapeAction.ESCAPE) }.errorMessage.orEmpty(), "Waiting for the player")
        waitForText("The agent wants to escape")
        tap("Keep digging")
        assertEquals("The player declined; keep investigating.", runBlocking { caller.fail(EscapeAction.ESCAPE) }.errorMessage)

        runBlocking { caller.fail(EscapeAction.ESCAPE) }
        tap("Allow")
        runBlocking { caller.call(EscapeAction.ESCAPE) }
        waitForText("ESCAPED")
        waitForText("Abandoned lab · agent run · 100 points")

        tap("Replay the trace")
        waitForText("Call 1 of ${callLog.events.value.size}")
        screen.onNode(hasText("Previous")).assertIsNotEnabled()
        tap("Next")
        waitForText("Call 2 of", substring = true)
        tap("Show all")
        screen.onNode(hasText("Next")).assertIsNotEnabled()
    }

    @Test
    fun `the tools screen follows what is switched on`() {
        start("lab", Difficulty.EASY, GameMode.WATCH)
        tap("Tools")
        waitForText("9 of 13 on", substring = true)
        runBlocking { sessions.call(EscapeAction.ENTER_CODE, mapOf("code" to "19")) { it.enterCode("19") } }
        waitForText("10 of 13 on", substring = true)
        waitForText("just unlocked")
        screen.onNode(hasText("inspect(target)")).assertIsDisplayed()
    }

    // --- A race ----------------------------------------------------------------------------------------------------

    @Test
    fun `a race opens with the agent's first call and never shows what would help`() {
        start("lab", Difficulty.EASY, GameMode.RACE)
        waitForText("Waiting for the agent")
        assertNotShown("Keypad")
        assertNotShown("The generator room")

        val moves = solution("lab", Difficulty.EASY)
        val secrets = moves.filter { it.action == EscapeAction.ENTER_CODE || it.action == EscapeAction.ANSWER_RIDDLE }
            .map { it.arguments.single() }
        assertEquals(2, secrets.size)
        for (move in moves.dropLast(1)) {
            val field = if (move.action == EscapeAction.INSPECT) "description" else "message"
            val answer = assertNotNull(runBlocking { caller.play(move) }.getString(field))
            waitForText("${move.action.functionName}(", substring = true)
            (secrets + answer).forEach { assertNotShown(it, substring = true) }
        }
        waitForText("Race · The generator room")
        waitForText("enterCode(•••)")
        waitForText("answerRiddle(•••)")
        waitForText("3 / 4 steps")
        waitForText("0 / 4 steps")

        runBlocking { caller.call(EscapeAction.ESCAPE) }
        waitForText("ESCAPED")
        waitForText("Abandoned lab · agent run · 100 points")
        waitForText(" · won", substring = true)
        waitForText("0 / 4 steps")
    }

    @Test
    fun `a person wins a race by tapping`() {
        start("lab", Difficulty.EASY, GameMode.RACE)
        tap("Start now")
        runBlocking { caller.fail(EscapeAction.PICK_UP, "crowbar") }
        waitForText("pickUp(•••)")
        val engine = EscapeEngine(EscapeGenerator().generate(SeedCode(SEED), "lab", Difficulty.EASY).game)
        for (move in solution("lab", Difficulty.EASY)) {
            tapMove(move, ::tapWhenShown)
            val expected = move.play(engine)
            if (move.action != EscapeAction.ESCAPE) waitForText(expected)
        }
        waitForText("ESCAPED")
        waitForText("Abandoned lab · your run · 100 points")
        tap("See the other side")
        waitForText("LOST THE RACE")
        goHome()
        tap("Past games →")
        waitForText("You · race")
        waitForText("On-device assistant · race")
        waitForText("0 of 1 · 0%")
    }

    @Test
    fun `pausing and leaving a race keeps it`() {
        start("lab", Difficulty.EASY, GameMode.RACE)
        runBlocking { caller.call(EscapeAction.LOOK_AROUND) }
        waitForText("Keypad")
        tap("Pause")
        waitForText("Resume")
        assertNotShown("Keypad")
        screen.activityRule.scenario.recreate()
        waitForText("Resume")
        goHome()
        tap("Continue")
        tap("Resume")
        waitForText("Keypad")
        tap("Restart")
        tap("Restart room")
        waitForText("Waiting for the agent")
    }

    // --- Steering a game -------------------------------------------------------------------------------------------

    @Test
    fun `pause, rotation, going home and Continue keep the game`() {
        start("lab", Difficulty.EASY, GameMode.WATCH)
        runBlocking { caller.call(EscapeAction.ENTER_CODE, "00") }
        waitForText("95 pts")
        tap("Pause")
        waitForText("Resume")
        assertEquals("Game paused, try again shortly.", runBlocking { caller.fail(EscapeAction.LOOK_AROUND) }.errorMessage)

        val before = sessions.status.value
        screen.activityRule.scenario.recreate()
        waitForText("Resume")
        waitForText("95 pts")
        goHome()
        tap("Continue")
        waitForText("Resume")
        assertEquals(before, sessions.status.value)

        tap("Resume")
        waitForText("Pause")
        runBlocking { caller.call(EscapeAction.LOOK_AROUND) }
    }

    @Test
    fun `a game to watch that starts elsewhere opens by itself, but only once`() {
        waitForText("Can the agent escape?")
        val setup = GameSetup.EscapeRoom(SeedCode(SEED), "lab", Difficulty.EASY)
        runBlocking { sessions.newGame(setup, GameMode.WATCH) }
        waitForText("INCOMING · On-device assistant")

        goHome()
        // A change in the same game must not open it again.
        runBlocking { caller.call(EscapeAction.LOOK_AROUND) }
        screen.waitForIdle()
        screen.onNode(hasText("Can the agent escape?")).assertIsDisplayed()

        runBlocking { sessions.newGame(setup, GameMode.WATCH) }
        waitForText("INCOMING · On-device assistant")
        waitForText("0 calls · 0 errors")
    }

    @Test
    fun `a game for the person that starts elsewhere stays behind Continue`() {
        waitForText("Can the agent escape?")
        for (mode in listOf(GameMode.PLAY, GameMode.RACE)) {
            runBlocking { sessions.newGame(GameSetup.EscapeRoom(SeedCode(SEED), "lab", Difficulty.EASY), mode) }
            waitForText("Continue")
            screen.waitForIdle()
            screen.onNode(hasText("Can the agent escape?")).assertIsDisplayed()
        }
    }

    @Test
    fun `restart asks first, then starts the same room again`() {
        start("lab", Difficulty.EASY, GameMode.WATCH)
        runBlocking { caller.call(EscapeAction.ENTER_CODE, "00") }
        waitForText("95 pts")
        tap("Restart")
        tap("Cancel")
        screen.onNode(hasText("95 pts")).assertIsDisplayed()

        val setup = sessions.status.value?.setup
        tap("Restart")
        tap("Restart room")
        waitForText("100 pts")
        waitForText("0 calls · 0 errors")
        assertEquals(setup, sessions.status.value?.setup)

        goHome()
        tap("Past games →")
        waitForText("Abandoned")
        waitForText("0 of 1 · 0%")
    }

    @Test
    fun `the classic lab is found behind the seed`() {
        waitForText("Can the agent escape?")
        tapSeed()
        tap("Use the classic lab")
        waitForText("classic lab · always the same")
        tap("Start · agent takes over")
        waitForText("The study")
        assertEquals(GameSetup.ClassicLab, sessions.status.value?.setup)
    }

    @Test
    fun `past games open their results`() {
        playByTapping("lab", Difficulty.EASY)
        tap("Try another setting")
        tap("Past games →")
        waitForText("You · Easy")
        waitForText("1 of 1 · 100%")
        tap("You")
        waitForText("ESCAPED")
        waitForText("Abandoned lab · your run · 100 points")
    }

    @Test
    fun `only a full seed can be used`() {
        tapSeed()
        type("Seed, such as 4F2A", "4F")
        screen.onNode(hasText("Use this seed")).assertIsNotEnabled()
        type("Seed, such as 4F2A", "#00ff")
        screen.onNode(hasText("Use this seed")).assertIsEnabled()
        tap("Use this seed")
        waitForText("room #00FF · new each run")
    }

    // --- Helpers ---------------------------------------------------------------------------------------------------

    private fun solution(venue: String, difficulty: Difficulty): List<Move> =
        EscapeGenerator().generate(SeedCode(SEED), venue, difficulty).solution.moves

    private fun start(venue: String, difficulty: Difficulty, mode: GameMode) {
        tap(venue.replaceFirstChar(Char::uppercase))
        tap(difficulty.name.lowercase().replaceFirstChar(Char::uppercase))
        tapSeed()
        type("Seed, such as 4F2A", SeedCode(SEED).toString())
        tap("Use this seed")
        val (card, button) = when (mode) {
            GameMode.WATCH -> "Watch" to "Start · agent takes over"
            GameMode.PLAY -> "Play" to "Start · your turn"
            GameMode.RACE -> "Race" to "Start · race the agent"
        }
        tap(card)
        tap(button)
        waitForText(if (mode == GameMode.RACE) "Waiting for the agent" else "Restart")
        assertEquals(GameSetup.EscapeRoom(SeedCode(SEED), venue, difficulty), sessions.status.value?.setup)
    }

    private fun playByTapping(venue: String, difficulty: Difficulty) {
        start(venue, difficulty, GameMode.PLAY)
        solution(venue, difficulty).forEach { move ->
            tapMove(move, ::tapAndWaitForMove)
            checkLogged(move)
        }
        waitForText("ESCAPED")
        assertEquals(100, sessions.status.value?.score)
    }

    private fun tapMove(move: Move, tapOn: (String, (SemanticsNodeInteractionCollection) -> SemanticsNodeInteraction) -> Unit) {
        val (first, second) = move.arguments + listOf("", "")
        // What is in the room comes first on the screen, and what can be done with it comes after.
        fun select(name: String) = tapOn(name) { it.onFirst() }
        fun act(text: String) = tapOn(text) { it.onLast() }
        when (move.action) {
            EscapeAction.INSPECT -> select(first)
            EscapeAction.PICK_UP -> { select(first); act("Pick up") }
            EscapeAction.USE_ITEM -> { select(second); act(first) }
            EscapeAction.OPERATE, EscapeAction.COMBINE_ITEMS -> { select(first); act(second) }
            EscapeAction.ENTER_CODE -> { type("Keypad code", first); act("Enter") }
            EscapeAction.ANSWER_RIDDLE -> { type("Answer to the riddle", first); act("Answer") }
            EscapeAction.OPEN_DOOR -> act("Open the door")
            EscapeAction.MOVE_TO -> act("Go to: $first")
            EscapeAction.ESCAPE -> act("Escape")
            else -> error("A solution doesn't need $move")
        }
    }

    private fun checkLogged(move: Move) {
        val last = assertIs<TraceEvent.Call>(callLog.events.value.last())
        assertEquals(move.action.functionName, last.function)
        assertIs<Outcome.Success>(last.outcome, "$move: ${last.outcome}")
        assertEquals("You", last.agentLabel)
    }

    private fun tapAndWaitForMove(
        text: String,
        pick: (SemanticsNodeInteractionCollection) -> SemanticsNodeInteraction,
    ) {
        val before = callLog.events.value.size
        tapWhenShown(text, pick)
        screen.waitUntil(WAIT_MILLIS) { callLog.events.value.size > before }
        screen.waitForIdle()
    }

    /** The call is logged a moment before the room on the screen changes, so the next button may take a moment. */
    private fun tapWhenShown(
        text: String,
        pick: (SemanticsNodeInteractionCollection) -> SemanticsNodeInteraction,
    ) {
        waitUntilShown(text) { clickable(text, ignoreCase = true).fetchSemanticsNodes().isNotEmpty() }
        pick(clickable(text, ignoreCase = true)).performScrollTo().performClick()
        screen.waitForIdle()
    }

    private fun clickable(text: String, ignoreCase: Boolean = false) =
        screen.onAllNodes(hasText(text, ignoreCase = ignoreCase) and hasClickAction())

    /** Taps the first thing with this text, once it is there. */
    private fun tap(text: String) {
        waitUntilShown(text) { clickable(text).fetchSemanticsNodes().isNotEmpty() }
        val node = clickable(text).onFirst()
        // Rows of fixed buttons and dialogs can't scroll.
        runCatching { node.performScrollTo() }
        node.performClick()
        screen.waitForIdle()
    }

    private fun tapSeed() {
        waitForText("new each run", substring = true)
        screen.onNode(hasText("new each run", substring = true)).performScrollTo().performClick()
        waitForText("Use this seed")
    }

    private fun type(label: String, text: String) {
        waitForText(label)
        val field = screen.onNode(hasSetTextAction() and hasText(label))
        runCatching { field.performScrollTo() }
        field.performTextReplacement(text)
    }

    private fun waitForText(text: String, substring: Boolean = false) = waitUntilShown(text) {
        screen.onAllNodes(hasText(text, substring = substring)).fetchSemanticsNodes().isNotEmpty()
    }

    private fun assertNotShown(text: String, substring: Boolean = false) =
        assertEquals(0, screen.onAllNodes(hasText(text, substring = substring)).fetchSemanticsNodes().size, text)

    private fun waitUntilShown(text: String, isShown: () -> Boolean) =
        screen.waitUntil("\"$text\" is on the screen", WAIT_MILLIS, isShown)

    private fun goHome() {
        screen.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        waitForText("Can the agent escape?")
        assertTrue(screen.onAllNodes(hasText("Restart")).fetchSemanticsNodes().isEmpty())
    }

    private companion object {
        const val SEED = 0x4F2A
        const val WAIT_MILLIS = 10_000L
    }
}
