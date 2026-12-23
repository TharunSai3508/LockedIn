package com.tharunsaiputta.lockedin.ui.results

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tharunsaiputta.lockedin.R
import com.tharunsaiputta.lockedin.core.game.Player
import com.tharunsaiputta.lockedin.core.run.RunRecord
import com.tharunsaiputta.lockedin.game.escape.model.Progress
import com.tharunsaiputta.lockedin.game.escape.model.Scoring
import com.tharunsaiputta.lockedin.ui.components.MainButton
import com.tharunsaiputta.lockedin.ui.components.Page
import com.tharunsaiputta.lockedin.ui.components.Panel
import com.tharunsaiputta.lockedin.ui.components.PlainButton
import com.tharunsaiputta.lockedin.ui.components.SectionLabel
import com.tharunsaiputta.lockedin.ui.components.formatTime
import com.tharunsaiputta.lockedin.ui.theme.Palette
import com.tharunsaiputta.lockedin.ui.theme.Type

@Composable
fun ResultsScreen(
    onReplay: () -> Unit,
    onOpenRival: (runFile: String) -> Unit,
    onHome: () -> Unit,
    model: ResultsViewModel = hiltViewModel(),
) {
    val loaded by model.results.collectAsStateWithLifecycle()
    Page {
        val results = loaded ?: return@Page
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Heading(results)
            Statistics(results)
            RaceResult(results, onOpenRival)
            if (results.moments.isNotEmpty()) MomentList(results.moments)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                MainButton(stringResource(R.string.replay_trace), onReplay, Modifier.fillMaxWidth())
                PlainButton(stringResource(R.string.try_another), onHome, Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun Heading(results: Results) {
    val run = results.run
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            stringResource(endingLabel(run.ending)).uppercase(),
            style = Type.Eyebrow,
            color = endingColor(run.ending),
        )
        Text(
            formatTime(results.playedMillis),
            Modifier.semantics { heading() },
            style = Type.Display,
            color = Palette.Text,
        )
        val player = stringResource(if (run.player == Player.PERSON) R.string.your_run else R.string.agent_run)
        val points = pluralStringResource(R.plurals.points, run.tally.score, run.tally.score)
        Text("${results.venue} · $player · $points", style = Type.Body, color = Palette.Muted)
    }
}

@Composable
private fun Statistics(results: Results) {
    val hints = results.run.tally.hintsUsed
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            val calls = if (results.run.player == Player.PERSON) R.plurals.moves_label else R.plurals.calls_label
            Statistic(results.callCount, calls, Palette.Text, Modifier.weight(1f))
            Statistic(results.errorCount, R.plurals.errors_label, Palette.Error, Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Statistic(results.unlockCount, R.plurals.unlocks_label, Palette.Human, Modifier.weight(1f))
            val label = if (hints == 0) R.plurals.hints_label else R.plurals.hints_cost_label
            Statistic(hints, label, Palette.Agent, Modifier.weight(1f), hints * Scoring.HINT)
        }
    }
}

@Composable
private fun Statistic(value: Int, label: Int, color: Color, modifier: Modifier, cost: Int = 0) {
    Panel(modifier.semantics(mergeDescendants = true) {}) {
        Text(value.toString(), style = Type.Number, color = color)
        Text(pluralStringResource(label, value, cost), style = Type.Small, color = Palette.Muted)
    }
}

/** Both sides of a race, the winner first. */
@Composable
private fun RaceResult(results: Results, onOpenRival: (runFile: String) -> Unit) {
    val run = results.run
    val rival = run.rival ?: return
    val own = Side(run.agentLabel, run.player, run.ending, run.progress)
    val other = Side(rival.label, if (run.player == Player.AGENT) Player.PERSON else Player.AGENT, rival.ending, rival.progress)
    Panel(Modifier.fillMaxWidth()) {
        SectionLabel(stringResource(R.string.race_result))
        for (side in listOf(own, other).sortedByDescending { it.ending == RunRecord.Ending.ESCAPED }) {
            Row(Modifier.semantics(mergeDescendants = true) {}) {
                val color = if (side.player == Player.PERSON) Palette.Human else Palette.Agent
                Text(side.label, Modifier.weight(1f), style = Type.Button, color = color)
                if (side.ending == RunRecord.Ending.ESCAPED) {
                    val time = formatTime(results.playedMillis)
                    Text(stringResource(R.string.race_won, time), style = Type.Code, color = Palette.Text)
                } else {
                    side.progress?.let {
                        Text(stringResource(R.string.steps, it.done, it.total), style = Type.Code, color = Palette.Muted)
                    }
                }
            }
        }
        rival.file?.let { file ->
            PlainButton(stringResource(R.string.race_other_side), { onOpenRival(file) }, Modifier.fillMaxWidth())
        }
    }
}

private class Side(val label: String, val player: Player, val ending: RunRecord.Ending, val progress: Progress?)

fun endingLabel(ending: RunRecord.Ending): Int = when (ending) {
    RunRecord.Ending.ESCAPED -> R.string.escaped
    RunRecord.Ending.LOST -> R.string.lost
    RunRecord.Ending.ABANDONED -> R.string.abandoned
}

fun endingColor(ending: RunRecord.Ending): Color = when (ending) {
    RunRecord.Ending.ESCAPED -> Palette.Success
    RunRecord.Ending.LOST -> Palette.Error
    RunRecord.Ending.ABANDONED -> Palette.Muted
}

@Composable
private fun MomentList(moments: List<Moment>) {
    Panel(Modifier.fillMaxWidth(), background = Palette.Trace) {
        SectionLabel(stringResource(R.string.moments))
        moments.forEach { moment ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(formatTime(moment.atMillis), Modifier.widthIn(min = 40.dp), style = Type.Code, color = Palette.Muted)
                Text(moment.text(), style = Type.Name, color = Palette.Text)
            }
        }
    }
}

@Composable
private fun Moment.text(): String = when (this) {
    is Moment.Recovery -> stringResource(R.string.moment_recovery, failed, message, worked)
    is Moment.QuickUse -> stringResource(R.string.moment_quick_use, function, formatTime(afterMillis))
    is Moment.FirstHint -> stringResource(R.string.moment_hint, text)
    is Moment.LongThought -> stringResource(R.string.moment_thought, formatTime(lastedMillis), next)
}
