package com.tharunsaiputta.lockedin.ui.history

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tharunsaiputta.lockedin.R
import com.tharunsaiputta.lockedin.core.game.GameMode
import com.tharunsaiputta.lockedin.core.game.GameSetup
import com.tharunsaiputta.lockedin.core.game.Player
import com.tharunsaiputta.lockedin.game.escape.gen.Difficulty
import com.tharunsaiputta.lockedin.ui.components.Page
import com.tharunsaiputta.lockedin.ui.components.Panel
import com.tharunsaiputta.lockedin.ui.components.SectionLabel
import com.tharunsaiputta.lockedin.ui.components.TopRow
import com.tharunsaiputta.lockedin.ui.components.formatTime
import com.tharunsaiputta.lockedin.ui.components.seedText
import com.tharunsaiputta.lockedin.ui.home.difficultyLabel
import com.tharunsaiputta.lockedin.ui.results.endingColor
import com.tharunsaiputta.lockedin.ui.results.endingLabel
import com.tharunsaiputta.lockedin.ui.theme.Palette
import com.tharunsaiputta.lockedin.ui.theme.Type
import java.text.DateFormat
import java.util.Date

@Composable
fun HistoryScreen(onBack: () -> Unit, onOpenRun: (file: String) -> Unit, model: HistoryViewModel = hiltViewModel()) {
    val loaded by model.history.collectAsStateWithLifecycle()
    Page {
        Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val count = loaded?.runs?.size ?: 0
            TopRow(stringResource(R.string.history_title), pluralStringResource(R.plurals.run_count, count, count), onBack)
            val history = loaded ?: return@Column
            if (history.runs.isEmpty()) {
                Text(stringResource(R.string.history_empty), style = Type.Body, color = Palette.Muted)
                return@Column
            }
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item { WinRates(history.winRates) }
                items(history.runs, key = { it.stored.file }) { RunRow(it, onClick = { onOpenRun(it.stored.file) }) }
            }
        }
    }
}

@Composable
private fun WinRates(rates: List<WinRate>) {
    Panel(Modifier.fillMaxWidth()) {
        SectionLabel(stringResource(R.string.win_rate))
        rates.forEach { rate ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "${rate.player} · ${difficultyText(rate.difficulty)}",
                    Modifier.weight(1f),
                    style = Type.Name,
                    color = Palette.Text,
                )
                Text(
                    stringResource(R.string.win_rate_value, rate.won, rate.played, rate.percent),
                    style = Type.Code,
                    color = Palette.Body,
                )
            }
        }
    }
}

@Composable
private fun RunRow(past: PastRun, onClick: () -> Unit) {
    val run = past.stored.run
    val shape = RoundedCornerShape(10.dp)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Palette.Surface)
            .border(1.dp, Palette.SoftBorder, shape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            val player = if (run.player == Player.PERSON) Palette.Human else Palette.Agent
            val name = if (run.mode == GameMode.RACE) stringResource(R.string.in_a_race, run.agentLabel) else run.agentLabel
            Text(name, style = Type.Name, color = player)
            val difficulty = difficultyText((run.setup as? GameSetup.EscapeRoom)?.difficulty)
            Text("${past.venue} · ${run.setup.seedText()} · $difficulty", style = Type.Small, color = Palette.Muted)
            val date = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(run.startedAtMillis))
            Text(date, style = Type.Small, color = Palette.Muted)
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(
                stringResource(endingLabel(run.ending)),
                style = Type.Name,
                color = endingColor(run.ending),
            )
            Text(formatTime(run.timer.elapsedAt(run.endedAtMillis)), style = Type.Code, color = Palette.Text)
            Text(pluralStringResource(R.plurals.points_short, run.tally.score, run.tally.score), style = Type.CodeSmall, color = Palette.Muted)
        }
    }
}

@Composable
private fun difficultyText(difficulty: Difficulty?): String =
    stringResource(difficulty?.let(::difficultyLabel) ?: R.string.classic)
