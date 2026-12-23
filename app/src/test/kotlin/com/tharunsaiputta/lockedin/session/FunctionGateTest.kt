package com.tharunsaiputta.lockedin.session

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.tharunsaiputta.lockedin.game.escape.model.EscapeAction
import com.tharunsaiputta.lockedin.game.escape.model.EscapeAction.MOVE_TO
import com.tharunsaiputta.lockedin.game.escape.model.EscapeAction.OPEN_DOOR
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(application = android.app.Application::class)
class FunctionGateTest {
    private class FakeSwitch : FunctionSwitch {
        val states = EscapeAction.entries.associateWith { it in EscapeAction.alwaysAvailable }.toMutableMap()
        val writes = mutableListOf<EscapeAction>()
        var failures = 0
        var canRead = true
        var writeTime = Duration.ZERO

        val enabled get() = states.filterValues { it }.keys

        override suspend fun states(): Map<EscapeAction, Boolean> {
            check(canRead) { "Not indexed yet" }
            return states.toMap()
        }

        override suspend fun setEnabled(action: EscapeAction, enabled: Boolean) {
            delay(writeTime)
            require(failures-- <= 0) { "Function doesn't exist" }
            writes += action
            states[action] = enabled
        }
    }

    private val switch = FakeSwitch()

    @Test
    fun `only differences are written`() = runTest {
        val gate = FunctionGate(switch, this)
        gate.update()
        assertEquals(emptyList(), switch.writes)

        gate.request(EscapeAction.alwaysAvailable + OPEN_DOOR)
        gate.update()
        gate.update()
        assertEquals(listOf(OPEN_DOOR), switch.writes)

        gate.request(EscapeAction.alwaysAvailable + MOVE_TO)
        gate.update()
        assertEquals(listOf(OPEN_DOOR, OPEN_DOOR, MOVE_TO), switch.writes)
        assertEquals(EscapeAction.alwaysAvailable + MOVE_TO, switch.enabled)
    }

    @Test
    fun `functions left on by an earlier process or from outside are put right`() = runTest {
        switch.states[OPEN_DOOR] = true
        val gate = FunctionGate(switch, this)
        gate.update()
        assertEquals(EscapeAction.alwaysAvailable, switch.enabled)

        switch.states[MOVE_TO] = true
        gate.update(rewriteAll = true)
        assertEquals(EscapeAction.alwaysAvailable, switch.enabled)
    }

    @Test
    fun `failures are retried in the background until everything is as last requested`() = runTest {
        switch.canRead = false
        switch.failures = 30
        val gate = FunctionGate(switch, this)
        gate.request(EscapeAction.alwaysAvailable + OPEN_DOOR)
        gate.update()
        gate.request(EscapeAction.alwaysAvailable + MOVE_TO)
        advanceUntilIdle()
        assertEquals(EscapeAction.alwaysAvailable + MOVE_TO, switch.enabled)
    }

    @Test
    fun `a slow system doesn't hold up a call`() = runTest {
        switch.writeTime = 1.minutes
        val gate = FunctionGate(switch, this)
        gate.request(EscapeAction.alwaysAvailable + OPEN_DOOR)
        gate.update()
        assertTrue(currentTime <= 3_000, "Took $currentTime ms")
        advanceUntilIdle()
        assertEquals(EscapeAction.alwaysAvailable + OPEN_DOOR, switch.enabled)
    }
}
