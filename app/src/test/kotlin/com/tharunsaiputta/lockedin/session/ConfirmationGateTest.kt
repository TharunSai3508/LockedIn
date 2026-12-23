package com.tharunsaiputta.lockedin.session

import com.tharunsaiputta.lockedin.game.escape.engine.GameError
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TestTimeSource
import org.junit.Test

class ConfirmationGateTest {
    private val time = TestTimeSource()
    private val gate = ConfirmationGate(time)
    private val request = ApprovalRequest("accuse", mapOf("suspect" to "A"))
    private val other = ApprovalRequest("accuse", mapOf("suspect" to "B"))

    @Test
    fun `an approval works once`() {
        assertWaiting(request)
        assertEquals(request, gate.pending.value)
        gate.allow(request)
        assertNull(gate.pending.value)
        gate.check(request)
        assertWaiting(request)
    }

    @Test
    fun `an approval lasts two minutes`() {
        assertWaiting(request)
        gate.allow(request)
        time += 2.minutes - 1.seconds
        gate.check(request)

        assertWaiting(request)
        gate.allow(request)
        time += 2.minutes + 1.seconds
        assertWaiting(request)
    }

    @Test
    fun `a call with other arguments needs its own approval and replaces the first`() {
        assertWaiting(request)
        gate.allow(request)
        assertWaiting(other)
        assertEquals(other, gate.pending.value)
        assertWaiting(request)
    }

    @Test
    fun `an answer to a request that was replaced does nothing`() {
        assertWaiting(request)
        assertWaiting(other)
        gate.allow(request)
        assertEquals(other, gate.pending.value)
        assertWaiting(other)
    }

    @Test
    fun `a refusal is told once`() {
        assertWaiting(request)
        gate.decline(request)
        assertContains(assertFailsWith<GameError.NotAllowed> { gate.check(request) }.message.orEmpty(), "declined")
        assertWaiting(request)
    }

    @Test
    fun `clearing forgets an approval`() {
        assertWaiting(request)
        gate.allow(request)
        gate.clear()
        assertWaiting(request)
    }

    private fun assertWaiting(request: ApprovalRequest) {
        val error = assertFailsWith<GameError.NotAllowed> { gate.check(request) }
        assertContains(error.message.orEmpty(), "Waiting for the player")
    }
}
