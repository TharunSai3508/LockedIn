package com.tharunsaiputta.lockedin.ui.results

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tharunsaiputta.lockedin.R
import com.tharunsaiputta.lockedin.ui.components.MainButton
import com.tharunsaiputta.lockedin.ui.components.Page
import com.tharunsaiputta.lockedin.ui.components.PlainButton
import com.tharunsaiputta.lockedin.ui.components.TopRow
import com.tharunsaiputta.lockedin.ui.components.TracePanel
import com.tharunsaiputta.lockedin.ui.components.formatTime
import com.tharunsaiputta.lockedin.ui.components.seedText
import com.tharunsaiputta.lockedin.ui.theme.Palette

/** Steps through the recorded calls of a run. It doesn't play the game again. */
@Composable
fun ReplayScreen(onBack: () -> Unit, model: ResultsViewModel = hiltViewModel()) {
    val loaded by model.results.collectAsStateWithLifecycle()
    var shown by rememberSaveable { mutableIntStateOf(1) }
    Page {
        val results = loaded ?: return@Page
        val events = results.run.events
        val step = shown.coerceIn(minOf(1, events.size), events.size)
        Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val time = events.getOrNull(step - 1)?.let { results.run.timer.elapsedAt(it.timeMillis) } ?: 0
            TopRow(
                title = stringResource(R.string.replay_title, step, events.size),
                subtitle = "${results.venue} · ${results.run.setup.seedText()} · ${formatTime(time)}",
                onBack = onBack,
            )
            LinearProgressIndicator(
                progress = { if (events.isEmpty()) 1f else step / events.size.toFloat() },
                color = Palette.Agent,
                trackColor = Palette.Surface,
                modifier = Modifier.fillMaxWidth(),
            )
            TracePanel(
                title = results.run.agentLabel,
                events = events.take(step),
                emptyText = stringResource(R.string.no_calls_yet),
                modifier = Modifier.weight(1f).fillMaxWidth(),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PlainButton(stringResource(R.string.previous), { shown = step - 1 }, Modifier.weight(1f), enabled = step > 1)
                PlainButton(stringResource(R.string.show_all), { shown = events.size }, Modifier.weight(1f))
                MainButton(stringResource(R.string.next), { shown = step + 1 }, Modifier.weight(1f), enabled = step < events.size)
            }
        }
    }
}
