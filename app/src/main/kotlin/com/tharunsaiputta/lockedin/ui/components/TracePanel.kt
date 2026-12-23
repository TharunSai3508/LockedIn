package com.tharunsaiputta.lockedin.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.dp
import com.tharunsaiputta.lockedin.R
import com.tharunsaiputta.lockedin.core.trace.Outcome
import com.tharunsaiputta.lockedin.core.trace.TraceEvent
import com.tharunsaiputta.lockedin.ui.theme.Palette
import com.tharunsaiputta.lockedin.ui.theme.Type

/** The calls of a game, newest at the bottom and always in view. */
@Composable
fun TracePanel(title: String, events: List<TraceEvent>, emptyText: String, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(14.dp)
    val list = rememberLazyListState()
    LaunchedEffect(events.size) {
        if (events.isNotEmpty()) list.scrollToItem(events.lastIndex)
    }
    Column(modifier.clip(shape).background(Palette.Trace).border(1.dp, Palette.Border, shape)) {
        val calls = events.filterIsInstance<TraceEvent.Call>()
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            Text(title, Modifier.weight(1f), style = Type.CodeBold, color = Palette.Agent)
            Text(
                pluralStringResource(R.plurals.call_count, calls.size, calls.size) + " · " +
                    calls.count { it.isError }.let { pluralStringResource(R.plurals.error_count, it, it) },
                style = Type.CodeSmall,
                color = Palette.Muted,
            )
        }
        HorizontalDivider(color = Palette.SoftBorder)
        if (events.isEmpty()) {
            Text(emptyText, Modifier.padding(14.dp), style = Type.Small, color = Palette.Muted)
        }
        LazyColumn(state = list, contentPadding = PaddingValues(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            itemsIndexed(events) { _, event -> TraceRow(event) }
        }
    }
}

@Composable
private fun TraceRow(event: TraceEvent) {
    when (event) {
        is TraceEvent.Note -> Text(
            text = event.text,
            style = Type.Small.copy(fontStyle = FontStyle.Italic),
            color = Palette.Muted,
            modifier = Modifier.padding(6.dp),
        )
        is TraceEvent.Call -> Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            CallRow(event)
            (event.outcome as? Outcome.Success)?.let { AvailabilityBanner(it) }
        }
    }
}

@Composable
private fun CallRow(call: TraceEvent.Call) {
    val (text, color) = when (val outcome = call.outcome) {
        is Outcome.Success -> "✓ ${outcome.message}" to Palette.Success
        is Outcome.Failure -> when (outcome.reason) {
            Outcome.Reason.TRY_LATER -> "… ${outcome.message}" to Palette.Human
            Outcome.Reason.NOT_FOUND -> "✗ ElementNotFound: ${outcome.message}" to Palette.Error
            Outcome.Reason.INVALID_INPUT -> "✗ InvalidArgument: ${outcome.message}" to Palette.Error
            Outcome.Reason.NOT_ALLOWED -> "✗ NotSupported: ${outcome.message}" to Palette.Error
            Outcome.Reason.UNEXPECTED -> "✗ ${outcome.message}" to Palette.Error
        }
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(if (call.isError) Palette.Error.copy(alpha = 0.08f) else Color.Transparent)
            .semantics(mergeDescendants = true) {}
            .padding(6.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(call.asCode(), style = Type.Code, color = Palette.Text)
        Text(text, style = Type.Code, color = color)
    }
}

/** Tells which functions came or went with a call. */
@Composable
private fun AvailabilityBanner(outcome: Outcome.Success) {
    if (outcome.unlocked.isNotEmpty()) {
        Column(
            Modifier
                .fillMaxWidth()
                .dashedBorder(Palette.Human, radius = 8.dp)
                .padding(8.dp),
        ) {
            Text(
                pluralStringResource(R.plurals.tools_unlocked, outcome.unlocked.size, outcome.unlocked.size),
                style = Type.CodeBold,
                color = Palette.Human,
            )
            Text(outcome.unlocked.joinToString { "$it()" }, style = Type.Code, color = Palette.Text)
        }
    }
    if (outcome.locked.isNotEmpty()) {
        Text(
            stringResource(R.string.tools_locked, outcome.locked.joinToString { "$it()" }),
            style = Type.CodeSmall,
            color = Palette.Muted,
            modifier = Modifier.padding(horizontal = 6.dp),
        )
    }
}

/** A failure that the caller could have avoided. */
val TraceEvent.Call.isError: Boolean
    get() = (outcome as? Outcome.Failure)?.let { it.reason != Outcome.Reason.TRY_LATER } ?: false

/** For example `useItem("small key", "desk drawer")`. */
fun TraceEvent.Call.asCode(): String = function + arguments.values.joinToString(prefix = "(", postfix = ")") { "\"$it\"" }
