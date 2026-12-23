package com.tharunsaiputta.lockedin.ui.play

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tharunsaiputta.lockedin.R
import com.tharunsaiputta.lockedin.core.game.GameStatus
import com.tharunsaiputta.lockedin.game.escape.model.EscapeAction
import com.tharunsaiputta.lockedin.game.escape.model.Scoring
import com.tharunsaiputta.lockedin.ui.components.GameHeader
import com.tharunsaiputta.lockedin.ui.components.ItemChip
import com.tharunsaiputta.lockedin.ui.components.MainButton
import com.tharunsaiputta.lockedin.ui.components.Page
import com.tharunsaiputta.lockedin.ui.components.Panel
import com.tharunsaiputta.lockedin.ui.components.PlainButton
import com.tharunsaiputta.lockedin.ui.components.RestartButton
import com.tharunsaiputta.lockedin.ui.components.RoomGrid
import com.tharunsaiputta.lockedin.ui.theme.Palette
import com.tharunsaiputta.lockedin.ui.theme.Type

/** The same rooms, played by a person. */
@Composable
fun PlayScreen(onBack: () -> Unit, onFinished: (runFile: String) -> Unit, model: PlayViewModel = hiltViewModel()) {
    val current by model.status.collectAsStateWithLifecycle()
    val status = current ?: return Page {}

    LaunchedEffect(status.runFile) {
        status.runFile?.takeIf { status.isOver }?.let(onFinished)
    }

    Page {
        Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            GameHeader(status, onBack)
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (status.isPaused) {
                    // The room is hidden, so that a pause can't be used to think for free.
                    Text(stringResource(R.string.paused_text), style = Type.Body, color = Palette.Muted)
                } else {
                    PlayRoom(status, model)
                }
            }
            PlayControls(status, model)
        }
    }
}

@Composable
fun PlayControls(status: GameStatus, model: PlayViewModel) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        PlainButton(
            text = stringResource(if (status.isPaused) R.string.resume_game else R.string.pause_game),
            onClick = model::togglePause,
            enabled = !status.isOver,
            icon = if (status.isPaused) R.drawable.ic_play else R.drawable.ic_pause,
            modifier = Modifier.weight(1.2f),
        )
        RestartButton(onRestart = model::restart, Modifier.weight(1f))
        PlainButton(
            text = stringResource(R.string.hint_button, Scoring.HINT),
            onClick = model::askForHint,
            enabled = !status.isPaused && !status.isOver,
            modifier = Modifier.weight(1.2f),
        )
    }
}

/** Everything the person can see and do in the current room. Has to be inside a column that scrolls. */
@Composable
fun PlayRoom(status: GameStatus, model: PlayViewModel) {
    val board = status.board
    RoomGrid(board.objects, highlighted = model.selected, highlight = Palette.Human, onTap = model::select)
    if (board.items.isNotEmpty()) {
        Chips(stringResource(R.string.in_the_room), board.items, model)
    }
    if (board.inventory.isNotEmpty()) {
        Chips(stringResource(R.string.inventory), board.inventory.map { it.name }, model, board.inventory.filter { it.isSpent }.map { it.name })
    }
    if (model.selected != null || model.feedback != null) SelectionCard(status, model)
    WaysOn(status, model)
}

@Composable
private fun Chips(label: String, names: List<String>, model: PlayViewModel, spent: List<String> = emptyList()) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = Type.Small, color = Palette.Muted)
        names.forEach { name ->
            ItemChip(name, isDimmed = name in spent, onClick = { model.select(name) }, isSelected = name == model.selected)
        }
    }
}

/** What the last tap showed, and what else can be done with the selected thing. */
@Composable
private fun SelectionCard(status: GameStatus, model: PlayViewModel) {
    val board = status.board
    val name = model.selected
    val carried = board.inventory.filterNot { it.isSpent }.map { it.name }
    Panel(Modifier.fillMaxWidth(), border = Palette.Human) {
        if (name != null) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(name.replaceFirstChar(Char::uppercase), Modifier.weight(1f), style = Type.Title, color = Palette.Text)
                Text(stringResource(R.string.same_as, name), style = Type.CodeSmall, color = Palette.Muted)
            }
        }
        model.feedback?.let {
            Text(
                it.text,
                Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                style = Type.Body,
                color = if (it.isError) Palette.Error else Palette.Body,
            )
        }
        val thing = board.objects.firstOrNull { it.name == name }
        when {
            name == null -> Unit
            name in board.items ->
                PlainButton(stringResource(R.string.pick_up), { model.pickUp(name) }, Modifier.fillMaxWidth())
            thing != null -> {
                if (thing.positions.isNotEmpty()) {
                    Options(stringResource(R.string.set_to), thing.positions) { model.operate(name, it) }
                }
                if (carried.isNotEmpty()) {
                    Options(stringResource(R.string.use_here), carried) { model.use(it, name) }
                }
            }
            name in carried && carried.size > 1 ->
                Options(stringResource(R.string.combine_with), carried - name) { model.combine(name, it) }
        }
    }
}

@Composable
private fun Options(label: String, options: List<String>, onPick: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, style = Type.Small, color = Palette.Muted)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEach { option -> PlainButton(option, { onPick(option) }) }
        }
    }
}

/** The keypad, the riddle, the doors and the way out: whatever leads on from this room right now. */
@Composable
private fun WaysOn(status: GameStatus, model: PlayViewModel) {
    fun can(action: EscapeAction) = action.functionName in status.availableFunctions
    // New fields for each room, so that an old code isn't left in the next one.
    val key = status.setup to status.board.roomName
    if (status.board.wantsCode) {
        AnswerField(key, R.string.keypad, R.string.enter_code, KeyboardType.Number, model::enterCode)
    }
    if (can(EscapeAction.ANSWER_RIDDLE)) {
        AnswerField(key, R.string.riddle_answer, R.string.give_answer, KeyboardType.Text, model::answerRiddle)
    }
    if (can(EscapeAction.OPEN_DOOR)) {
        MainButton(stringResource(R.string.open_door), model::openDoor, Modifier.fillMaxWidth())
    }
    status.board.exits.filter { it.isOpen }.forEach { exit ->
        PlainButton(stringResource(R.string.go_to, exit.leadsTo), { model.moveTo(exit.leadsTo) }, Modifier.fillMaxWidth())
    }
    if (can(EscapeAction.ESCAPE)) {
        MainButton(stringResource(R.string.escape), model::escape, Modifier.fillMaxWidth())
    }
}

@Composable
private fun AnswerField(key: Any, label: Int, button: Int, keyboard: KeyboardType, onSend: (String) -> Unit) {
    var text by rememberSaveable(key.toString()) { mutableStateOf("") }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = text,
            onValueChange = { text = it },
            label = { Text(stringResource(label)) },
            singleLine = true,
            textStyle = Type.Code,
            keyboardOptions = KeyboardOptions(keyboardType = keyboard, imeAction = ImeAction.Send),
            keyboardActions = KeyboardActions(onSend = { onSend(text) }),
            modifier = Modifier.weight(1f),
        )
        MainButton(stringResource(button), { onSend(text) }, enabled = text.isNotBlank())
    }
}
