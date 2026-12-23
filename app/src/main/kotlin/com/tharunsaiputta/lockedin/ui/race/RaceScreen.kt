package com.tharunsaiputta.lockedin.ui.race

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tharunsaiputta.lockedin.R
import com.tharunsaiputta.lockedin.core.game.GameStatus
import com.tharunsaiputta.lockedin.core.game.RaceStatus
import com.tharunsaiputta.lockedin.game.escape.model.Progress
import com.tharunsaiputta.lockedin.ui.components.GameHeader
import com.tharunsaiputta.lockedin.ui.components.MainButton
import com.tharunsaiputta.lockedin.ui.components.Page
import com.tharunsaiputta.lockedin.ui.components.Panel
import com.tharunsaiputta.lockedin.ui.components.isWide
import com.tharunsaiputta.lockedin.ui.play.PlayControls
import com.tharunsaiputta.lockedin.ui.play.PlayRoom
import com.tharunsaiputta.lockedin.ui.play.PlayViewModel
import com.tharunsaiputta.lockedin.ui.theme.Palette
import com.tharunsaiputta.lockedin.ui.theme.Type

/** The person's own room, with the agent's progress in its copy of the same room. */
@Composable
fun RaceScreen(
    onBack: () -> Unit,
    onFinished: (runFile: String) -> Unit,
    play: PlayViewModel = hiltViewModel(),
    model: RaceViewModel = hiltViewModel(),
) {
    val current by play.status.collectAsStateWithLifecycle()
    val ticker by model.ticker.collectAsStateWithLifecycle()
    val status = current ?: return Page {}
    val race = status.race ?: return Page {}

    LaunchedEffect(status.runFile) {
        status.runFile?.takeIf { status.isOver }?.let(onFinished)
    }

    Page {
        Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val title = if (race.isWaiting) {
                stringResource(R.string.mode_race)
            } else {
                stringResource(R.string.race_title, status.board.roomName)
            }
            GameHeader(status, onBack, title)
            BoxWithConstraints(Modifier.weight(1f)) {
                val person: @Composable () -> Unit = {
                    when {
                        race.isWaiting -> WaitingPanel(onStart = model::startWithoutAgent)
                        status.isPaused -> Text(stringResource(R.string.paused_text), style = Type.Body, color = Palette.Muted)
                        else -> PlayRoom(status, play)
                    }
                }
                val agent: @Composable () -> Unit = { if (!race.isWaiting) Ticker(ticker) }
                if (isWide()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        ScrollingColumn(Modifier.weight(1f)) { person() }
                        ScrollingColumn(Modifier.weight(1f)) {
                            ProgressPanel(status, race)
                            agent()
                        }
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        ScrollingColumn(Modifier.weight(1f)) {
                            ProgressPanel(status, race)
                            person()
                        }
                        agent()
                    }
                }
            }
            if (!race.isWaiting) PlayControls(status, play)
        }
    }
}

@Composable
private fun ScrollingColumn(modifier: Modifier, content: @Composable () -> Unit) {
    Column(modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) { content() }
}

@Composable
private fun ProgressPanel(status: GameStatus, race: RaceStatus) {
    Panel(Modifier.fillMaxWidth()) {
        ProgressRow(stringResource(R.string.you), status.progress, Palette.Human)
        ProgressRow(stringResource(R.string.agent), race.agentProgress, Palette.Agent)
    }
}

@Composable
private fun ProgressRow(name: String, progress: Progress, color: Color) {
    Column(Modifier.semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row {
            Text(name, Modifier.weight(1f), style = Type.Name, color = color)
            Text(stringResource(R.string.steps, progress.done, progress.total), style = Type.Code, color = Palette.Muted)
        }
        LinearProgressIndicator(
            progress = { progress.done / progress.total.toFloat() },
            color = color,
            trackColor = Palette.Trace,
            gapSize = 0.dp,
            drawStopIndicator = {},
            modifier = Modifier.fillMaxWidth().height(8.dp).clip(CircleShape),
        )
    }
}

/** Shown until the agent makes its first call, so that the person gets no head start. */
@Composable
private fun WaitingPanel(onStart: () -> Unit) {
    Panel(Modifier.fillMaxWidth(), border = Palette.Agent) {
        Text(stringResource(R.string.race_waiting_title), style = Type.Title, color = Palette.Text)
        Text(stringResource(R.string.race_waiting_text), style = Type.Body, color = Palette.Body)
        Text(stringResource(R.string.race_approval), style = Type.Small, color = Palette.Muted)
        MainButton(stringResource(R.string.race_start_now), onStart, Modifier.fillMaxWidth())
    }
}

@Composable
private fun Ticker(lines: List<TickerLine>) {
    Panel(Modifier.fillMaxWidth(), background = Palette.Trace) {
        Text(stringResource(R.string.race_ticker), style = Type.CodeBold, color = Palette.Agent)
        if (lines.isEmpty()) Text(stringResource(R.string.race_no_calls), style = Type.Small, color = Palette.Muted)
        lines.forEach { TickerRow(it) }
    }
}

@Composable
private fun TickerRow(line: TickerLine) {
    val call = line.call
    if (call == null) {
        Text(stringResource(R.string.race_thinking), style = Type.Small.copy(fontStyle = FontStyle.Italic), color = Palette.Muted)
        return
    }
    val (mark, color) = when (line.mark) {
        TickerLine.Mark.SUCCESS -> "✓" to Palette.Success
        TickerLine.Mark.ERROR -> "✗" to Palette.Error
        TickerLine.Mark.WAITING, TickerLine.Mark.NOTE -> "…" to Palette.Human
    }
    Row(Modifier.semantics(mergeDescendants = true) {}, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(mark, style = Type.Code, color = color)
        Text(call, style = Type.Code, color = Palette.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
