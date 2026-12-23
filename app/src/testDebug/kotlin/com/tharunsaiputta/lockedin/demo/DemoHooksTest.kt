package com.tharunsaiputta.lockedin.demo

import android.Manifest
import android.app.Activity
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.tharunsaiputta.lockedin.core.agent.AgentLabelProvider
import com.tharunsaiputta.lockedin.core.game.GameMode
import com.tharunsaiputta.lockedin.core.game.GameSetup
import com.tharunsaiputta.lockedin.core.trace.TraceEvent
import com.tharunsaiputta.lockedin.game.escape.gen.Difficulty
import com.tharunsaiputta.lockedin.game.escape.gen.EscapeGenerator
import com.tharunsaiputta.lockedin.game.escape.gen.SeedCode
import com.tharunsaiputta.lockedin.game.escape.model.EscapeAction
import com.tharunsaiputta.lockedin.session.ConfirmationGate
import com.tharunsaiputta.lockedin.session.GameSessionRepository
import com.tharunsaiputta.lockedin.session.SessionCallLog
import com.tharunsaiputta.lockedin.session.TryLater
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** What a laptop can ask for and find out, and what it can't. */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
@Config(application = HiltTestApplication::class)
class DemoHooksTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @get:Rule val hilt = HiltAndroidRule(this)

    @Inject lateinit var commands: BridgeCommands

    @Inject lateinit var sessions: GameSessionRepository

    @Inject lateinit var callLog: SessionCallLog

    @Inject lateinit var labels: AgentLabelProvider

    @Inject lateinit var confirmations: ConfirmationGate

    private val setup = GameSetup.EscapeRoom(SeedCode(0x4F2A), "lab", Difficulty.EASY)
    private val moves = EscapeGenerator().generate(setup.seed, setup.venueId, setup.difficulty).solution.moves
    private val newGame = mapOf("seed" to "4f2a", "venue" to "lab", "difficulty" to "easy")
    private val notes get() = callLog.events.value.filterIsInstance<TraceEvent.Note>()

    @Before
    fun inject() = hilt.inject()

    private suspend fun run(name: String, arguments: Map<String, String> = emptyMap()) = commands.run(name, arguments::get)

    private fun json(): String = assertNotNull(
        context.contentResolver.query(Uri.parse("content://${context.packageName}.demo/status"), null, null, null, null),
    ).use {
        assertEquals(1, it.count)
        it.moveToFirst()
        it.getString(it.getColumnIndexOrThrow("json"))
    }

    private fun report(): StatusReport = Json.decodeFromString(json())

    private fun fieldsShown(): Set<String> = Json.parseToJsonElement(json()).jsonObject.keys

    // --- Commands ----------------------------------------------------------------------------------------------------

    @Test
    fun `hello names the agent until the next one`() = runBlocking<Unit> {
        assertEquals("On-device assistant", labels.current())
        assertEquals("Hello, Some agent", run("HELLO", mapOf("agent" to " Some\n agent ")))
        assertEquals("Some agent", labels.current())
        // Survives a restart of the app.
        assertEquals("Some agent", BridgeAgentLabelProvider(context).label())
        run("HELLO", mapOf("agent" to "x".repeat(500)))
        assertEquals(BridgeCommands.MAX_LABEL, labels.current().length)
        run("HELLO")
        assertEquals("On-device assistant", labels.current())
    }

    @Test
    fun `say adds a note only while the agent plays`() = runBlocking<Unit> {
        sessions.newGame(setup, GameMode.PLAY)
        assertContains(run("SAY", mapOf("text" to "hi")), "Ignored")
        sessions.newGame(setup, GameMode.RACE)
        assertContains(run("SAY", mapOf("text" to "hi")), "Ignored")
        assertEquals(emptyList(), callLog.events.value)

        sessions.newGame(setup)
        assertEquals("Said", run("SAY", mapOf("text" to "I'll try\nthe keypad. " + "x".repeat(500))))
        assertEquals(BridgeCommands.MAX_TEXT, notes.single().text.length)
        assertContains(notes.single().text, "I'll try the keypad.")
        assertFailsWith<IllegalArgumentException> { run("SAY", mapOf("text" to " \n ")) }
    }

    @Test
    fun `new game starts exactly the game that was asked for, for the agent to play`() = runBlocking<Unit> {
        run("NEW_GAME", newGame)
        assertEquals(setup, sessions.status.value?.setup)
        run("NEW_GAME", mapOf("game" to "classic_lab"))
        assertEquals(GameSetup.ClassicLab, sessions.status.value?.setup)
        // Not even by asking: starting a race would approve the agent's escape.
        run("NEW_GAME", newGame + ("mode" to "race"))
        assertEquals(GameMode.WATCH, sessions.status.value?.mode)
    }

    @Test
    fun `arguments that make no sense are refused and leave the game alone`() = runBlocking<Unit> {
        sessions.newGame(GameSetup.ClassicLab)
        for (wrong in listOf("seed" to "xyz", "venue" to "moon", "difficulty" to "brutal", "game" to "chess")) {
            val error = assertFailsWith<IllegalArgumentException>("$wrong") { run("NEW_GAME", newGame + wrong) }
            assertContains(error.message.orEmpty(), wrong.first)
        }
        for (missing in newGame.keys) assertFailsWith<IllegalArgumentException>(missing) { run("NEW_GAME", newGame - missing) }
        assertEquals(GameSetup.ClassicLab, sessions.status.value?.setup)
    }

    @Test
    fun `nothing approves an escape`() = runBlocking<Unit> {
        run("NEW_GAME", newGame)
        moves.dropLast(1).forEach { move -> sessions.call<Any>(move.action) { move.play(it).let { _ -> emptyList<Any>() } } }
        assertFailsWith<TryLater> { sessions.call<Any>(EscapeAction.ESCAPE) { it.escape() } }
        for (name in listOf("ALLOW", "APPROVE", "ESCAPE", "START_RACE", "")) {
            assertFailsWith<IllegalArgumentException>(name) { run(name) }
        }
        listOf("HELLO", "PAUSE", "RESUME").forEach { run(it) }
        assertFailsWith<TryLater> { sessions.call<Any>(EscapeAction.ESCAPE) { it.escape() } }
        assertEquals("playing", report().state)
    }

    // --- Status ------------------------------------------------------------------------------------------------------

    @Test
    fun `status follows the agent's game from start to end`() = runBlocking<Unit> {
        assertEquals(StatusReport(state = "none"), report())
        run("NEW_GAME", newGame)
        val start = report()
        assertEquals(listOf("playing", "watch", "escape_room", "4F2A", "lab", "easy"), start.run { listOf(state, mode, game, seed, venue, difficulty) })
        assertEquals(sessions.status.value?.board?.roomName, start.room)
        assertEquals(100, start.score)
        assertEquals(sessions.status.value?.availableFunctions, start.enabledFunctions?.toSet())

        run("PAUSE")
        assertEquals("paused", report().state)
        run("RESUME")
        assertEquals("playing", report().state)

        moves.dropLast(1).forEach { move -> sessions.call<Any>(move.action) { move.play(it).let { _ -> emptyList<Any>() } } }
        assertContains(assertNotNull(report().enabledFunctions), "escape")
        assertNull(report().outcome)
        assertFailsWith<TryLater> { sessions.call<Any>(EscapeAction.ESCAPE) { it.escape() } }
        confirmations.allow(assertNotNull(confirmations.pending.value))
        sessions.call<Any>(EscapeAction.ESCAPE) { it.escape() }
        val end = report()
        assertEquals("over" to "escaped", end.state to end.outcome)
        assertNull(end.enabledFunctions)
        assertEquals(sessions.status.value?.runFile, assertNotNull(end.runFile))
    }

    @Test
    fun `in a race only the agent's side and the winner show`() = runBlocking<Unit> {
        val shown = setOf("state", "mode", "game", "seed", "venue", "difficulty", "progress")
        sessions.newGame(setup, GameMode.RACE)
        assertEquals("waiting", report().state)
        sessions.startRace()
        val before = json()
        moves.dropLast(1).forEach { move -> sessions.tap<Any>(move.action) { move.play(it).let { _ -> emptyList<Any>() } } }
        sessions.tap<Any>(EscapeAction.ASK_FOR_HINT) { it.askForHint() }
        assertEquals(before, json(), "the person's moves must not show")
        assertEquals(shown, fieldsShown())

        sessions.tap<Any>(EscapeAction.ESCAPE) { it.escape() }
        assertEquals("over" to "lost", report().run { state to outcome })
        assertEquals(0, report().progress?.done)
        assertEquals(shown + setOf("outcome", "runFile"), fieldsShown())
    }

    @Test
    fun `a game the person plays alone stays private`() = runBlocking<Unit> {
        sessions.newGame(setup, GameMode.PLAY)
        moves.forEach { move ->
            assertEquals(StatusReport("playing", "play"), report())
            sessions.tap<Any>(move.action) { move.play(it).let { _ -> emptyList<Any>() } }
        }
        assertEquals(StatusReport("over", "play"), report())
    }

    // --- Android -----------------------------------------------------------------------------------------------------

    @Test
    fun `a broadcast runs the command and brings back the answer`() {
        assertEquals(Activity.RESULT_OK to "Hello, Some agent", broadcast("HELLO", "agent" to "Some agent"))
        assertEquals(Activity.RESULT_CANCELED, broadcast("NEW_GAME", "seed" to "xyz").first)
        assertEquals(Activity.RESULT_CANCELED to "Unknown command: NOPE", broadcast("NOPE"))
    }

    private fun broadcast(action: String, vararg extras: Pair<String, String>): Pair<Int, String?> {
        val intent = Intent(action).setComponent(ComponentName(context, BridgeReceiver::class.java))
        extras.forEach { (key, value) -> intent.putExtra(key, value) }
        val answer = CompletableFuture<Pair<Int, String?>>()
        val last = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                answer.complete(resultCode to resultData)
            }
        }
        context.sendOrderedBroadcast(intent, null, last, null, Activity.RESULT_FIRST_USER, null, null)
        repeat(100) {
            shadowOf(context.mainLooper).idle()
            if (answer.isDone) return answer.get()
            Thread.sleep(50)
        }
        return answer.get(1, TimeUnit.SECONDS)
    }

    @Test
    fun `only the shell can reach the hooks`() {
        val packages = context.packageManager
        assertEquals(Manifest.permission.DUMP, packages.getReceiverInfo(ComponentName(context, BridgeReceiver::class.java), 0).permission)
        val provider = packages.getProviderInfo(ComponentName(context, StatusProvider::class.java), 0)
        assertEquals(listOf(Manifest.permission.DUMP, Manifest.permission.DUMP), listOf(provider.readPermission, provider.writePermission))
    }
}
