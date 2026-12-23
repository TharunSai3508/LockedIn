package com.tharunsaiputta.lockedin.ui

import com.tharunsaiputta.lockedin.core.game.GameMode
import com.tharunsaiputta.lockedin.core.game.GameSetup
import com.tharunsaiputta.lockedin.core.game.GameTimer
import com.tharunsaiputta.lockedin.core.run.RunRecord
import com.tharunsaiputta.lockedin.core.trace.Outcome
import com.tharunsaiputta.lockedin.core.trace.TraceEvent
import com.tharunsaiputta.lockedin.game.escape.gen.Difficulty
import com.tharunsaiputta.lockedin.game.escape.gen.SeedCode
import com.tharunsaiputta.lockedin.game.escape.model.Tally
import com.tharunsaiputta.lockedin.ui.components.formatTime
import com.tharunsaiputta.lockedin.ui.history.WinRate
import com.tharunsaiputta.lockedin.ui.history.winRatesOf
import com.tharunsaiputta.lockedin.ui.results.Moment
import com.tharunsaiputta.lockedin.ui.results.momentsOf
import com.tharunsaiputta.lockedin.ui.results.resultsOf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

/** What the results and history screens work out from the records. */
class ResultsTest {
    private fun call(second: Int, function: String, outcome: Outcome = Outcome.Success("Done."), argument: String? = null) =
        TraceEvent.Call(
            second * 1_000L, "Tester", function, listOfNotNull(argument).associateBy { "argument" }, outcome, durationMillis = 1,
        )

    private fun failure(reason: Outcome.Reason = Outcome.Reason.NOT_FOUND) = Outcome.Failure(reason, "No such thing.")

    private fun run(
        vararg events: TraceEvent,
        player: String = "Tester",
        difficulty: Difficulty? = Difficulty.EASY,
        ending: RunRecord.Ending = RunRecord.Ending.ESCAPED,
        pauses: List<GameTimer.Pause> = emptyList(),
    ) = RunRecord(
        setup = difficulty?.let { GameSetup.EscapeRoom(SeedCode(1), "lab", it) } ?: GameSetup.ClassicLab,
        agentLabel = player,
        startedAtMillis = 0,
        endedAtMillis = 100_000,
        ending = ending,
        tally = Tally(),
        events = events.toList(),
        mode = GameMode.WATCH,
        pauses = pauses,
    )

    @Test
    fun `a run without anything special has no moments`() {
        assertEquals(emptyList(), momentsOf(run()))
        assertEquals(emptyList(), momentsOf(run(call(1, "lookAround"), call(2, "inspect"))))
    }

    @Test
    fun `a mistake counts as put right only if the same function works soon after`() {
        val moment = momentsOf(run(call(5, "inspect", failure(), "vase"), call(6, "lookAround"), call(7, "inspect", argument = "lamp")))
        assertEquals(listOf(Moment.Recovery(5_000, "inspect(\"vase\")", "No such thing.", "inspect(\"lamp\")")), moment)

        val others = Array(3) { call(6 + it, "lookAround") }
        assertEquals(emptyList(), momentsOf(run(call(5, "inspect", failure()), *others, call(9, "inspect"))))
        val waiting = failure(Outcome.Reason.TRY_LATER)
        assertEquals(emptyList(), momentsOf(run(call(5, "escape", waiting), call(6, "escape"))), "Waiting isn't a mistake")
    }

    @Test
    fun `moments come in order of time, of different kinds first, and at most three`() {
        val moments = momentsOf(
            run(
                call(1, "askForHint", Outcome.Success("Look closely.")),
                call(2, "inspect", failure()),
                call(3, "inspect"),
                call(4, "pickUp", failure()),
                call(5, "pickUp"),
                call(10, "enterCode", Outcome.Success("Click.", unlocked = listOf("openDoor"))),
                call(12, "openDoor"),
                call(60, "lookAround"),
            ),
        )
        assertEquals(3, moments.size)
        assertEquals(Moment.FirstHint(1_000, "Look closely."), moments[0])
        assertEquals(2_000, assertIs<Moment.Recovery>(moments[1]).atMillis)
        assertEquals(Moment.QuickUse(12_000, "openDoor", 2_000), moments[2])
    }

    @Test
    fun `a pause isn't a long thought`() {
        val calls = arrayOf(call(1, "lookAround"), call(60, "inspect", argument = "lamp"))
        assertEquals(listOf(Moment.LongThought(60_000, 59_000, "inspect(\"lamp\")")), momentsOf(run(*calls)))
        val paused = run(*calls, pauses = listOf(GameTimer.Pause(2_000, 59_000)))
        assertEquals(emptyList(), momentsOf(paused))
        assertEquals(43_000, resultsOf(paused).playedMillis)
    }

    @Test
    fun `the four numbers count what they say`() {
        val results = resultsOf(
            run(
                call(1, "inspect", failure()),
                call(2, "escape", failure(Outcome.Reason.TRY_LATER)),
                call(3, "enterCode", Outcome.Success("Click.", unlocked = listOf("openDoor", "moveTo"))),
                TraceEvent.Note(4_000, "Tester", "Hm."),
            ),
        )
        assertEquals(listOf(3, 1, 2), listOf(results.callCount, results.errorCount, results.unlockCount))
        assertEquals("Abandoned lab", results.venue)
    }

    @Test
    fun `win rates are kept apart by player and difficulty`() {
        val abandoned = RunRecord.Ending.ABANDONED
        val rates = winRatesOf(
            listOf(
                run(player = "You", difficulty = Difficulty.HARD, ending = abandoned),
                run(), run(), run(ending = abandoned),
                run(difficulty = Difficulty.HARD),
                run(difficulty = null),
            ),
        )
        val expected = listOf(
            WinRate("Tester", null, 1, 1),
            WinRate("Tester", Difficulty.EASY, 2, 3),
            WinRate("Tester", Difficulty.HARD, 1, 1),
            WinRate("You", Difficulty.HARD, 0, 1),
        )
        assertEquals(expected, rates)
        assertEquals(66, rates[1].percent)
    }

    @Test
    fun `times read like a clock`() {
        assertEquals(listOf("00:00", "04:37", "1:00:05"), listOf(999L, 277_000L, 3_605_000L).map(::formatTime))
    }
}
