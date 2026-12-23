package com.tharunsaiputta.lockedin.ui.control

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.tharunsaiputta.lockedin.R
import com.tharunsaiputta.lockedin.core.game.GameControl
import com.tharunsaiputta.lockedin.core.game.GameSetup
import com.tharunsaiputta.lockedin.core.game.GameStatus
import com.tharunsaiputta.lockedin.core.trace.IncomingCallLog
import com.tharunsaiputta.lockedin.core.trace.Outcome
import com.tharunsaiputta.lockedin.core.trace.TraceEvent
import com.tharunsaiputta.lockedin.game.escape.gen.Difficulty
import com.tharunsaiputta.lockedin.game.escape.gen.SeedCode
import com.tharunsaiputta.lockedin.game.escape.venue.ClassicLab
import com.tharunsaiputta.lockedin.game.escape.venue.Venues
import com.tharunsaiputta.lockedin.session.ApprovalRequest
import com.tharunsaiputta.lockedin.session.ConfirmationGate
import kotlin.random.Random
import kotlinx.coroutines.launch

/**
 * Temporary: starts and pauses games, approves the final action and lists calls, so that the functions can be tried out
 * before the real screens exist. M4 replaces it with Home and Watch.
 */
@Composable
fun ControlScreen(games: GameControl, confirmations: ConfirmationGate, callLog: IncomingCallLog) {
    val scope = rememberCoroutineScope()
    val status by games.status.collectAsState()
    val approval by confirmations.pending.collectAsState()
    val events by callLog.events.collectAsState()

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        LazyColumn(
            modifier = Modifier
                .safeDrawingPadding()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item { NewGame(onStart = { setup -> scope.launch { games.newGame(setup) } }) }
            approval?.let { request ->
                item {
                    Approval(
                        request = request,
                        onAllow = { confirmations.allow(request) },
                        onDecline = { confirmations.decline(request) },
                    )
                }
            }
            item {
                CurrentGame(
                    status = status,
                    onPause = { scope.launch { games.pause() } },
                    onResume = { scope.launch { games.resume() } },
                )
            }
            item { Text(stringResource(R.string.incoming_calls), style = MaterialTheme.typography.titleMedium) }
            items(events.asReversed()) { event ->
                Text(event.asLine(), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun NewGame(onStart: (GameSetup) -> Unit) {
    var venue by rememberSaveable { mutableStateOf(ClassicLab.ID) }
    var difficulty by rememberSaveable { mutableStateOf(Difficulty.MEDIUM) }
    var seedText by rememberSaveable { mutableStateOf(randomSeed()) }
    val seed = SeedCode.parse(seedText)
    val isGenerated = venue != ClassicLab.ID

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = stringResource(R.string.app_name),
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.primary,
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            (listOf(ClassicLab.ID) + Venues.ids).forEach { id ->
                FilterChip(selected = venue == id, onClick = { venue = id }, label = { Text(id.replace('_', ' ')) })
            }
        }
        if (isGenerated) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Difficulty.entries.forEach { entry ->
                    FilterChip(
                        selected = difficulty == entry,
                        onClick = { difficulty = entry },
                        label = { Text(entry.name.lowercase()) },
                    )
                }
            }
            OutlinedTextField(
                value = seedText,
                onValueChange = { seedText = it },
                label = { Text(stringResource(R.string.seed)) },
                isError = seed == null,
                singleLine = true,
            )
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                enabled = !isGenerated || seed != null,
                onClick = {
                    onStart(
                        if (isGenerated && seed != null) {
                            GameSetup.EscapeRoom(seed, venue, difficulty)
                        } else {
                            GameSetup.ClassicLab
                        },
                    )
                },
            ) { Text(stringResource(R.string.start_game)) }
            if (isGenerated) {
                OutlinedButton(onClick = { seedText = randomSeed() }) { Text(stringResource(R.string.shuffle_seed)) }
            }
        }
    }
}

@Composable
private fun Approval(request: ApprovalRequest, onAllow: () -> Unit, onDecline: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.approval_question, request.function))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onAllow) { Text(stringResource(R.string.approval_allow)) }
                OutlinedButton(onClick = onDecline) { Text(stringResource(R.string.approval_decline)) }
            }
        }
    }
}

@Composable
private fun CurrentGame(status: GameStatus?, onPause: () -> Unit, onResume: () -> Unit) {
    if (status == null) {
        Text(stringResource(R.string.no_game))
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            stringResource(
                R.string.game_status,
                status.venue,
                status.roomName,
                status.roomNumber,
                status.roomCount,
                status.score,
            ),
        )
        when {
            status.isOver -> Text(stringResource(R.string.game_over))
            status.isPaused -> Button(onClick = onResume) { Text(stringResource(R.string.resume_game)) }
            else -> OutlinedButton(onClick = onPause) { Text(stringResource(R.string.pause_game)) }
        }
    }
}

private fun TraceEvent.asLine(): String = when (this) {
    is TraceEvent.Note -> "$agentLabel: $text"
    is TraceEvent.Call -> {
        val call = "$function(${arguments.values.joinToString()})"
        when (val result = outcome) {
            is Outcome.Success -> "$call → ${result.message}" +
                result.unlocked.joinToString("") { " +$it" } + result.locked.joinToString("") { " −$it" }
            is Outcome.Failure -> "$call ✕ ${result.message}"
        }
    }
}

private fun randomSeed(): String = SeedCode(Random.nextInt(SeedCode.MAX + 1)).toString()
