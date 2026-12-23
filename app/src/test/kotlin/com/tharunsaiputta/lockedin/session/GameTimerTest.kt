package com.tharunsaiputta.lockedin.session

import com.tharunsaiputta.lockedin.core.game.GameTimer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class GameTimerTest {
    private val timer = GameTimer(startedAtMillis = 1_000)

    @Test
    fun `time runs from the start`() {
        assertEquals(0, timer.elapsedAt(1_000))
        assertEquals(4_000, timer.elapsedAt(5_000))
        assertEquals(0, timer.elapsedAt(500), "The clock was set back")
    }

    @Test
    fun `pauses don't count`() {
        val paused = timer.pause(3_000)
        assertTrue(paused.isPaused)
        assertEquals(2_000, paused.elapsedAt(60_000))
        assertEquals(paused, paused.pause(4_000), "A second pause changes nothing")

        val resumed = paused.resume(10_000)
        assertFalse(resumed.isPaused)
        assertEquals(3_000, resumed.elapsedAt(11_000))
        assertEquals(1_000, resumed.elapsedAt(2_000), "Before the pause")
        assertEquals(2_000, resumed.elapsedAt(5_000), "During the pause")
        assertEquals(4_000, resumed.pause(12_000).resume(20_000).elapsedAt(20_000))
    }

    @Test
    fun `a stopped timer stands still`() {
        assertEquals(4_000, timer.stop(5_000).elapsedAt(99_000))
        val stoppedWhilePaused = timer.pause(3_000).stop(9_000)
        assertFalse(stoppedWhilePaused.isPaused)
        assertEquals(2_000, stoppedWhilePaused.elapsedAt(99_000))
    }
}
