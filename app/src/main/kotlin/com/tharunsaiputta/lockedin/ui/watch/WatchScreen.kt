package com.tharunsaiputta.lockedin.ui.watch

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tharunsaiputta.lockedin.R
import com.tharunsaiputta.lockedin.core.game.GameStatus
import com.tharunsaiputta.lockedin.core.trace.TraceEvent
import com.tharunsaiputta.lockedin.core.ui.HomeExtra
import com.tharunsaiputta.lockedin.game.escape.model.normaliseName
import com.tharunsaiputta.lockedin.session.ApprovalRequest
import com.tharunsaiputta.lockedin.ui.components.GameHeader
import com.tharunsaiputta.lockedin.ui.components.ItemChip
import com.tharunsaiputta.lockedin.ui.components.MainButton
import com.tharunsaiputta.lockedin.ui.components.Page
import com.tharunsaiputta.lockedin.ui.components.Panel
import com.tharunsaiputta.lockedin.ui.components.PlainButton
import com.tharunsaiputta.lockedin.ui.components.RestartButton
import com.tharunsaiputta.lockedin.ui.components.RoomGrid
import com.tharunsaiputta.lockedin.ui.components.TracePanel
import com.tharunsaiputta.lockedin.ui.theme.Palette
import com.tharunsaiputta.lockedin.ui.theme.Type

/** Shows a game while an assistant plays it through the app's functions. */
@Composable
fun WatchScreen(
    extras: List<HomeExtra>,
    onBack: () -> Unit,
    onOpenTools: () -> Unit,
    onOpenExtra: (HomeExtra) -> Unit,
    onFinished: (runFile: String) -> Unit,
    model: WatchViewModel = hiltViewModel(),
) {
    val current by model.status.collectAsStateWithLifecycle()
    val events by model.events.collectAsStateWithLifecycle()
    val approval by model.approval.collectAsStateWithLifecycle()
    val status = current ?: return Page {}

    LaunchedEffect(status.runFile) {
        status.runFile?.takeIf { status.isOver }?.let(onFinished)
    }

    Page {
        Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            GameHeader(status, onBack)
            BoxWithConstraints(Modifier.weight(1f)) {
                val trace: @Composable (Modifier) -> Unit = { modifier ->
                    TracePanel(
                        title = stringResource(R.string.incoming_calls, model.agentLabel()),
                        events = events,
                        emptyText = stringResource(R.string.no_calls_yet),
                        modifier = modifier,
                    )
                }
                val question: @Composable () -> Unit = {
                    approval?.let { ApprovalCard(it, onAllow = { model.allow(it) }, onDecline = { model.decline(it) }) }
                }
                if (maxWidth > maxHeight * WIDE) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Column(
                            Modifier.weight(1f).verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            question()
                            RoomCard(status, events)
                        }
                        trace(Modifier.weight(1f).fillMaxHeight())
                    }
                } else {
                    // The calls get what is left, which is at least half of it, however much there is in the room.
                    val roomHeight = (maxHeight - 12.dp) / 2
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Column(Modifier.heightIn(max = roomHeight).verticalScroll(rememberScrollState())) {
                            RoomCard(status, events)
                        }
                        trace(Modifier.weight(1f).fillMaxWidth())
                        question()
                    }
                }
            }
            Controls(status, extras, model, onOpenTools, onOpenExtra)
        }
    }
}

/** How much wider than high the space must be to put the room and the calls side by side. */
private const val WIDE = 1.3f

@Composable
private fun RoomCard(status: GameStatus, events: List<TraceEvent>) {
    Panel(Modifier.fillMaxWidth()) {
        val lastArguments = (events.lastOrNull() as? TraceEvent.Call)?.arguments?.values.orEmpty().map(::normaliseName)
        RoomGrid(
            objects = status.board.objects,
            highlighted = status.board.objects.firstOrNull { normaliseName(it.name) in lastArguments }?.name,
            highlight = Palette.Agent,
        )
        if (status.board.items.isNotEmpty()) {
            ChipLine(stringResource(R.string.in_the_room)) { status.board.items.forEach { ItemChip(it, isDimmed = false) } }
        }
        ChipLine(stringResource(R.string.inventory)) {
            if (status.board.inventory.isEmpty()) {
                Text(stringResource(R.string.empty), style = Type.Small, color = Palette.Muted)
            }
            status.board.inventory.forEach { ItemChip(it.name, isDimmed = it.isSpent) }
        }
    }
}

@Composable
private fun ChipLine(label: String, chips: @Composable () -> Unit) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = Type.Small, color = Palette.Muted)
        chips()
    }
}

@Composable
private fun ApprovalCard(request: ApprovalRequest, onAllow: () -> Unit, onDecline: () -> Unit) {
    Panel(Modifier.fillMaxWidth(), border = Palette.Manor) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(painterResource(R.drawable.ic_warning), contentDescription = null, Modifier.size(18.dp), Palette.Manor)
            Text(stringResource(R.string.approval_title, request.function), style = Type.Title, color = Palette.Text)
        }
        Text(
            request.function + request.arguments.values.joinToString(prefix = "(", postfix = ")") { "\"$it\"" },
            style = Type.Code,
            color = Palette.Text,
        )
        Text(stringResource(R.string.approval_text), style = Type.Small, color = Palette.Muted)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PlainButton(stringResource(R.string.approval_decline), onDecline, Modifier.weight(1f))
            MainButton(
                stringResource(R.string.approval_allow),
                onAllow,
                Modifier.weight(1f),
                color = Palette.Manor,
                onColor = Palette.OnHuman,
            )
        }
    }
}

@Composable
private fun Controls(
    status: GameStatus,
    extras: List<HomeExtra>,
    model: WatchViewModel,
    onOpenTools: () -> Unit,
    onOpenExtra: (HomeExtra) -> Unit,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        PlainButton(
            text = stringResource(if (status.isPaused) R.string.resume_game else R.string.pause_game),
            onClick = model::togglePause,
            enabled = !status.isOver,
            icon = if (status.isPaused) R.drawable.ic_play else R.drawable.ic_pause,
            modifier = Modifier.weight(1.3f),
        )
        RestartButton(onRestart = model::restart, Modifier.weight(1f))
        extras.forEach { extra -> PlainButton(extra.label, { onOpenExtra(extra) }, Modifier.weight(1f)) }
        MainButton(
            stringResource(R.string.tools),
            onOpenTools,
            Modifier.weight(1f),
            color = Palette.Agent,
            onColor = Palette.OnAgent,
        )
    }
}
