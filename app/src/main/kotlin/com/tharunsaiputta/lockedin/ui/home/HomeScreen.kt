package com.tharunsaiputta.lockedin.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.tharunsaiputta.lockedin.R
import com.tharunsaiputta.lockedin.core.game.GameMode
import com.tharunsaiputta.lockedin.core.game.GameStatus
import com.tharunsaiputta.lockedin.core.ui.HomeExtra
import com.tharunsaiputta.lockedin.game.escape.gen.Difficulty
import com.tharunsaiputta.lockedin.game.escape.gen.SeedCode
import com.tharunsaiputta.lockedin.game.escape.model.EscapeAction
import com.tharunsaiputta.lockedin.game.escape.venue.Venues
import com.tharunsaiputta.lockedin.ui.components.ChoiceChip
import com.tharunsaiputta.lockedin.ui.components.MainButton
import com.tharunsaiputta.lockedin.ui.components.Page
import com.tharunsaiputta.lockedin.ui.components.Panel
import com.tharunsaiputta.lockedin.ui.components.PlainButton
import com.tharunsaiputta.lockedin.ui.components.SectionLabel
import com.tharunsaiputta.lockedin.ui.components.TapHeight
import com.tharunsaiputta.lockedin.ui.components.seedText
import com.tharunsaiputta.lockedin.ui.components.venueAccent
import com.tharunsaiputta.lockedin.ui.theme.Palette
import com.tharunsaiputta.lockedin.ui.theme.Type

@Composable
fun HomeScreen(
    extras: List<HomeExtra>,
    onOpenGame: (GameMode) -> Unit,
    onOpenExtra: (HomeExtra) -> Unit,
    onOpenTools: () -> Unit,
    onOpenHistory: () -> Unit,
    model: HomeViewModel = hiltViewModel(),
) {
    val status by model.status.collectAsStateWithLifecycle()
    val caller by model.caller.collectAsStateWithLifecycle()
    val choice = model.choice

    LaunchedEffect(model.opened) {
        model.opened?.let {
            onOpenGame(it)
            model.onOpened()
        }
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            model.awaitGameFromElsewhere()
            onOpenGame(GameMode.WATCH)
        }
    }

    Page {
        Column(
            modifier = Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            FlowRow(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(R.string.app_name).uppercase(), style = Type.Eyebrow, color = Palette.Human)
                if (extras.isEmpty()) {
                    AssistantPill(caller)
                } else {
                    extras.forEach { extra -> extra.Link(open = { onOpenExtra(extra) }) }
                }
            }
            Text(
                stringResource(R.string.home_title),
                Modifier.semantics { heading() },
                style = Type.Headline,
                color = Palette.Text,
            )
            Text(stringResource(R.string.home_intro), style = Type.Body, color = Palette.Muted)

            status?.takeUnless { it.isOver }?.let { ContinueCard(it, onClick = { onOpenGame(it.mode) }) }

            Section(R.string.home_game) {
                CardRow {
                    ChoiceCard(
                        title = stringResource(R.string.escape_room),
                        text = stringResource(R.string.escape_room_text),
                        isSelected = true,
                        onSelect = {},
                        note = stringResource(R.string.tool_count, EscapeAction.entries.size),
                    )
                    ChoiceCard(
                        title = stringResource(R.string.cold_case),
                        text = stringResource(R.string.cold_case_text),
                        isSelected = false,
                        onSelect = null,
                        note = stringResource(R.string.coming_later),
                    )
                }
            }
            Section(R.string.home_setting) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Venues.ids.forEach { id ->
                        ChoiceChip(
                            text = stringResource(venueLabel(id)),
                            isSelected = !choice.isClassic && choice.venueId == id,
                            onSelect = { model.pickVenue(id) },
                            dot = venueAccent(id),
                        )
                    }
                }
            }
            Section(R.string.home_mode) {
                CardRow {
                    ChoiceCard(
                        title = stringResource(R.string.mode_watch),
                        text = stringResource(R.string.mode_watch_text),
                        isSelected = choice.mode == GameMode.WATCH,
                        onSelect = { model.pickMode(GameMode.WATCH) },
                    )
                    ChoiceCard(
                        title = stringResource(R.string.mode_race),
                        text = stringResource(R.string.mode_race_text),
                        isSelected = choice.mode == GameMode.RACE,
                        onSelect = { model.pickMode(GameMode.RACE) },
                    )
                    ChoiceCard(
                        title = stringResource(R.string.mode_play),
                        text = stringResource(R.string.mode_play_text),
                        isSelected = choice.mode == GameMode.PLAY,
                        onSelect = { model.pickMode(GameMode.PLAY) },
                    )
                }
            }
            DifficultyAndSeed(choice, model)
            MainButton(
                text = stringResource(startLabel(choice.mode)),
                onClick = model::start,
                enabled = !model.isStarting,
                icon = R.drawable.ic_play,
                modifier = Modifier.fillMaxWidth(),
            )
            if (choice.mode == GameMode.RACE) {
                Text(stringResource(R.string.race_approval), style = Type.Small, color = Palette.Muted)
            }
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                TextLink(stringResource(R.string.open_tools), onOpenTools)
                TextLink(stringResource(R.string.open_history), onOpenHistory)
            }
        }
    }
}

@Composable
private fun AssistantPill(caller: String?) {
    Text(
        text = "● " + (caller ?: stringResource(R.string.waiting_for_assistant)),
        style = Type.CodeSmall,
        color = if (caller == null) Palette.Muted else Palette.Success,
        modifier = Modifier.border(1.dp, Palette.Border, CircleShape).padding(12.dp),
    )
}

@Composable
private fun ContinueCard(status: GameStatus, onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Palette.Raised)
            .border(1.dp, Palette.Border, shape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(14.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(status.board.roomName, style = Type.Title, color = Palette.Text)
            Text("${status.venue} · ${status.setup.seedText()}", style = Type.Small, color = Palette.Muted)
        }
        Text(stringResource(R.string.continue_game), style = Type.Button, color = Palette.Human)
    }
}

@Composable
private fun DifficultyAndSeed(choice: Choice, model: HomeViewModel) {
    var isAsking by rememberSaveable { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SectionLabel(stringResource(R.string.home_difficulty), Modifier.weight(1f))
            Text(
                text = if (choice.isClassic) {
                    stringResource(R.string.classic_line)
                } else {
                    stringResource(R.string.seed_line, choice.seed.toString())
                },
                style = Type.Code,
                color = Palette.Muted,
                modifier = Modifier
                    .combinedClickable(
                        onClickLabel = stringResource(R.string.choose_seed),
                        onLongClickLabel = stringResource(R.string.choose_seed),
                        onLongClick = { isAsking = true },
                        onClick = { isAsking = !isAsking },
                    )
                    .heightIn(min = TapHeight)
                    .padding(vertical = 12.dp),
            )
        }
        if (isAsking) {
            SeedBox(
                onSeed = { model.pickSeed(it); isAsking = false },
                onClassic = { model.pickClassic(); isAsking = false },
            )
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Difficulty.entries.forEach { difficulty ->
                ChoiceChip(
                    text = stringResource(difficultyLabel(difficulty)),
                    isSelected = !choice.isClassic && choice.difficulty == difficulty,
                    onSelect = { model.pickDifficulty(difficulty) },
                )
            }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(TapHeight)
                    .clip(CircleShape)
                    .background(Palette.Surface)
                    .border(1.5.dp, Palette.Border, CircleShape)
                    .clickable(role = Role.Button, onClick = model::shuffle),
            ) {
                Icon(painterResource(R.drawable.ic_shuffle), stringResource(R.string.shuffle), Modifier.size(18.dp), Palette.Text)
            }
        }
    }
}

/** Lets the person type the seed of a room, for example one that somebody else has played. */
@Composable
private fun SeedBox(onSeed: (SeedCode) -> Unit, onClassic: () -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    val seed = SeedCode.parse(text)
    Panel(Modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = text,
            onValueChange = { text = it },
            label = { Text(stringResource(R.string.seed_hint)) },
            singleLine = true,
            textStyle = Type.Code,
            keyboardOptions = KeyboardOptions(KeyboardCapitalization.Characters, autoCorrectEnabled = false, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { seed?.let(onSeed) }),
            modifier = Modifier.fillMaxWidth(),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PlainButton(stringResource(R.string.use_classic), onClassic, Modifier.weight(1f))
            PlainButton(stringResource(R.string.use_seed), { seed?.let(onSeed) }, Modifier.weight(1f), enabled = seed != null)
        }
    }
}

@Composable
private fun Section(title: Int, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionLabel(stringResource(title))
        content()
    }
}

/** Cards side by side, equally wide and high. */
@Composable
private fun CardRow(content: @Composable CardRowScope.() -> Unit) {
    Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        CardRowScope(Modifier.weight(1f).fillMaxHeight()).content()
    }
}

private class CardRowScope(val cardModifier: Modifier)

/** @param onSelect null if this can't be picked yet. */
@Composable
private fun CardRowScope.ChoiceCard(title: String, text: String, isSelected: Boolean, onSelect: (() -> Unit)?, note: String? = null) {
    val shape = RoundedCornerShape(12.dp)
    Column(
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = cardModifier
            .clip(shape)
            .background(if (isSelected) Palette.Raised else Palette.Surface)
            .border(1.5.dp, if (isSelected) Palette.Human else Palette.Border, shape)
            .selectable(isSelected, enabled = onSelect != null, role = Role.RadioButton) { onSelect?.invoke() }
            .padding(14.dp),
    ) {
        Text(title, style = Type.Title, color = if (onSelect == null) Palette.Muted else Palette.Text)
        Text(text, style = Type.Small, color = Palette.Muted)
        if (note != null) Text(note, style = Type.CodeSmall, color = if (onSelect == null) Palette.Muted else Palette.Agent)
    }
}

@Composable
private fun TextLink(text: String, onClick: () -> Unit) {
    Text(
        text = "$text →",
        style = Type.Name,
        color = Palette.Muted,
        modifier = Modifier.clickable(role = Role.Button, onClick = onClick).heightIn(min = TapHeight).padding(12.dp),
    )
}

private fun startLabel(mode: GameMode): Int = when (mode) {
    GameMode.WATCH -> R.string.start_watch
    GameMode.PLAY -> R.string.start_play
    GameMode.RACE -> R.string.start_race
}

private fun venueLabel(id: String): Int = when (id) {
    "lab" -> R.string.venue_lab
    "manor" -> R.string.venue_manor
    else -> R.string.venue_spaceship
}

fun difficultyLabel(difficulty: Difficulty): Int = when (difficulty) {
    Difficulty.EASY -> R.string.easy
    Difficulty.MEDIUM -> R.string.medium
    Difficulty.HARD -> R.string.hard
}
