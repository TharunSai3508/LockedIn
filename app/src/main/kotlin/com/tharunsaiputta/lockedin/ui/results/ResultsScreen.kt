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
import com.tharunsaiputta.lockedin.core.game.GameMode
import com.tharunsaiputta.lockedin.core.run.RunRecord
import com.tharunsaiputta.lockedin.ui.components.MainButton
import com.tharunsaiputta.lockedin.ui.components.Page
import com.tharunsaiputta.lockedin.ui.components.Panel
import com.tharunsaiputta.lockedin.ui.components.PlainButton
import com.tharunsaiputta.lockedin.ui.components.SectionLabel
import com.tharunsaiputta.lockedin.ui.components.formatTime
import com.tharunsaiputta.lockedin.ui.theme.Palette
import com.tharunsaiputta.lockedin.ui.theme.Type

@Composable
fun ResultsScreen(onReplay: () -> Unit, onHome: () -> Unit, model: ResultsViewModel = hiltViewModel()) {
    val loaded by model.results.collectAsStateWithLifecycle()
    Page {
        val results = loaded ?: return@Page
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Heading(results)
            Statistics(results)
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
    val hasEscaped = run.ending == RunRecord.Ending.ESCAPED
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            stringResource(if (hasEscaped) R.string.escaped else R.string.abandoned).uppercase(),
            style = Type.Eyebrow,
            color = if (hasEscaped) Palette.Success else Palette.Muted,
        )
        Text(
            formatTime(results.playedMillis),
            Modifier.semantics { heading() },
            style = Type.Display,
            color = Palette.Text,
        )
        val player = stringResource(if (run.mode == GameMode.PLAY) R.string.your_run else R.string.agent_run)
        val points = pluralStringResource(R.plurals.points, run.tally.score, run.tally.score)
        Text("${results.venue} · $player · $points", style = Type.Body, color = Palette.Muted)
    }
}

@Composable
private fun Statistics(results: Results) {
    val hints = results.run.tally.hintsUsed
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            val calls = if (results.run.mode == GameMode.PLAY) R.plurals.moves_label else R.plurals.calls_label
            Statistic(results.callCount, calls, Palette.Text, Modifier.weight(1f))
            Statistic(results.errorCount, R.plurals.errors_label, Palette.Error, Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Statistic(results.unlockCount, R.plurals.unlocks_label, Palette.Human, Modifier.weight(1f))
            Statistic(hints, R.plurals.hints_label, Palette.Agent, Modifier.weight(1f))
        }
    }
}

@Composable
private fun Statistic(value: Int, label: Int, color: Color, modifier: Modifier) {
    Panel(modifier.semantics(mergeDescendants = true) {}) {
        Text(value.toString(), style = Type.Number, color = color)
        Text(pluralStringResource(label, value), style = Type.Small, color = Palette.Muted)
    }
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
