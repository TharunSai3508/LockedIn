package com.tharunsaiputta.lockedin.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.tharunsaiputta.lockedin.R
import com.tharunsaiputta.lockedin.game.escape.model.BoardObject
import com.tharunsaiputta.lockedin.game.escape.model.ObjectStatus
import com.tharunsaiputta.lockedin.ui.theme.Palette
import com.tharunsaiputta.lockedin.ui.theme.Type

/**
 * The objects of a room, three in a row.
 *
 * @param highlighted the name of the object that has the attention, drawn in [highlight].
 * @param onTap null if the room is only for looking at.
 */
@Composable
fun RoomGrid(objects: List<BoardObject>, highlighted: String?, highlight: Color, onTap: ((String) -> Unit)? = null) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (row in objects.chunked(COLUMNS)) {
            Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (item in row) {
                    ObjectCard(item, Modifier.weight(1f).fillMaxHeight(), highlight.takeIf { item.name == highlighted }, onTap)
                }
                repeat(COLUMNS - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun ObjectCard(item: BoardObject, modifier: Modifier, highlight: Color?, onTap: ((String) -> Unit)?) {
    val shape = RoundedCornerShape(10.dp)
    val tap = if (onTap != null) Modifier.clickable(role = Role.Button) { onTap(item.name) } else Modifier
    Column(
        verticalArrangement = Arrangement.SpaceBetween,
        modifier = modifier
            .heightIn(min = 64.dp)
            .clip(shape)
            .background(if (onTap != null) Palette.Surface else Palette.Background)
            .border(1.5.dp, highlight ?: Palette.SoftBorder, shape)
            .then(tap)
            .semantics(mergeDescendants = true) {}
            .padding(8.dp)
            .fillMaxWidth(),
    ) {
        Text(item.name.replaceFirstChar(Char::uppercase), style = Type.Name, color = Palette.Text)
        Text(statusText(item), style = Type.CodeSmall, color = statusColor(item))
    }
}

@Composable
private fun statusText(item: BoardObject): String {
    item.position?.let { return stringResource(R.string.status_position, it) }
    return stringResource(
        when (item.status) {
            ObjectStatus.UNSEEN -> R.string.status_unseen
            ObjectStatus.INSPECTED -> R.string.status_inspected
            ObjectStatus.OPENED -> R.string.status_opened
            ObjectStatus.REVEALED -> R.string.status_revealed
            ObjectStatus.SET -> R.string.status_set
            ObjectStatus.LOCKED -> R.string.status_locked
            ObjectStatus.UNLOCKED -> R.string.status_unlocked
            ObjectStatus.OPEN -> R.string.status_open
        },
    )
}

private fun statusColor(item: BoardObject): Color = when (item.status) {
    ObjectStatus.UNSEEN, ObjectStatus.INSPECTED -> Palette.Muted
    ObjectStatus.LOCKED -> Palette.Error
    ObjectStatus.OPENED, ObjectStatus.REVEALED, ObjectStatus.SET, ObjectStatus.UNLOCKED, ObjectStatus.OPEN -> Palette.Success
}

private const val COLUMNS = 3
