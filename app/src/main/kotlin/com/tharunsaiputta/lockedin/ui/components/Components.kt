package com.tharunsaiputta.lockedin.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.tharunsaiputta.lockedin.R
import com.tharunsaiputta.lockedin.ui.theme.Palette
import com.tharunsaiputta.lockedin.ui.theme.Type

// Building blocks that several screens share. Everything that can be tapped is at least 44 dp high.

val TapHeight = 44.dp

/** The dark page behind every screen. */
@Composable
fun Page(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(modifier.fillMaxSize().background(Palette.Background).safeDrawingPadding()) { content() }
}

/** Tells whether two panels fit side by side better than one above the other. */
fun BoxWithConstraintsScope.isWide(): Boolean = maxWidth > maxHeight * 1.3f

/** The top row of every screen but Home. [end] is the place for a timer. */
@Composable
fun TopRow(title: String, subtitle: String?, onBack: () -> Unit, end: @Composable () -> Unit = {}) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(TapHeight)
                .clip(RoundedCornerShape(10.dp))
                .background(Palette.Surface)
                .clickable(role = Role.Button, onClick = onBack),
        ) {
            Icon(painterResource(R.drawable.ic_back), stringResource(R.string.go_back), Modifier.size(18.dp), Palette.Muted)
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = Type.Title, color = Palette.Text, modifier = Modifier.semantics { heading() })
            if (subtitle != null) Text(subtitle, style = Type.Small, color = Palette.Muted)
        }
        end()
    }
}

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(text.uppercase(), modifier.semantics { heading() }, style = Type.Label, color = Palette.Muted)
}

@Composable
fun Panel(
    modifier: Modifier = Modifier,
    border: Color = Palette.Border,
    background: Color = Palette.Surface,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(background)
            .border(1.dp, border, RoundedCornerShape(14.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        content = content,
    )
}

/** The one main action of a screen or card. */
@Composable
fun MainButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    color: Color = Palette.Human,
    onColor: Color = Palette.OnHuman,
    @DrawableRes icon: Int? = null,
) {
    AppButton(text, onClick, modifier, enabled, color, onColor, border = null, icon, Type.MainButton)
}

@Composable
fun PlainButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    @DrawableRes icon: Int? = null,
) {
    AppButton(
        text, onClick, modifier, enabled, Palette.Surface, Palette.Text, BorderStroke(1.dp, Palette.Border), icon, Type.Button,
    )
}

/** Buttons side by side, sharing the room that is left. If their texts don't fit on one line each, they get two rows. */
@Composable
fun ButtonRow(content: @Composable () -> Unit) {
    Layout(content) { buttons, constraints ->
        val gap = 8.dp.roundToPx()
        val wanted = buttons.associateWith { it.maxIntrinsicWidth(Constraints.Infinity) }
        fun roomLeft(row: List<Measurable>) = constraints.maxWidth - gap * (row.size - 1) - row.sumOf(wanted::getValue)

        val rows = if (roomLeft(buttons) >= 0) listOf(buttons) else buttons.chunked((buttons.size + 1) / 2)
        val placed = rows.map { row ->
            val extra = roomLeft(row) / row.size
            val widths = row.map { (wanted.getValue(it) + extra).coerceAtLeast(0) }
            val height = row.zip(widths).maxOf { (button, width) -> button.minIntrinsicHeight(width) }
            row.zip(widths).map { (button, width) -> button.measure(Constraints.fixed(width, height)) }
        }
        layout(constraints.maxWidth, placed.sumOf { it.first().height } + gap * (placed.size - 1)) {
            var y = 0
            for (row in placed) {
                var x = 0
                for (button in row) {
                    button.placeRelative(x, y)
                    x += button.width + gap
                }
                y += row.first().height + gap
            }
        }
    }
}

@Composable
private fun AppButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier,
    enabled: Boolean,
    color: Color,
    onColor: Color,
    border: BorderStroke?,
    @DrawableRes icon: Int?,
    style: TextStyle,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.heightIn(min = 48.dp),
        shape = RoundedCornerShape(12.dp),
        border = border,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = color,
            contentColor = onColor,
            disabledContainerColor = Palette.Raised,
            disabledContentColor = Palette.Muted,
        ),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (icon != null) Icon(painterResource(icon), contentDescription = null, Modifier.size(18.dp))
            Text(text, style = style, textAlign = TextAlign.Center)
        }
    }
}

/** Like a border, but dashed. */
fun Modifier.dashedBorder(color: Color, radius: Dp): Modifier = drawBehind {
    val width = 1.dp.toPx()
    drawRoundRect(
        color = color,
        topLeft = Offset(width / 2, width / 2),
        size = Size(size.width - width, size.height - width),
        cornerRadius = CornerRadius(radius.toPx()),
        style = Stroke(width, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()))),
    )
}

/** One of several choices, of which exactly one is picked. */
@Composable
fun ChoiceChip(text: String, isSelected: Boolean, onSelect: () -> Unit, modifier: Modifier = Modifier, dot: Color? = null) {
    val shape = RoundedCornerShape(percent = 50)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier
            .heightIn(min = TapHeight)
            .clip(shape)
            .background(if (isSelected) Palette.Raised else Palette.Surface)
            .border(1.5.dp, if (isSelected) Palette.Human else Palette.Border, shape)
            .selectable(isSelected, role = Role.RadioButton, onClick = onSelect)
            .padding(horizontal = 14.dp),
    ) {
        if (dot != null) Box(Modifier.size(10.dp).clip(shape).background(dot))
        Text(text, style = Type.Name, color = if (isSelected) Palette.Text else Palette.Muted)
    }
}

/** A small rounded box with an item's name. */
@Composable
fun ItemChip(text: String, isDimmed: Boolean, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, isSelected: Boolean = false) {
    val shape = RoundedCornerShape(6.dp)
    val tap = if (onClick != null) Modifier.heightIn(min = TapHeight).clickable(role = Role.Button, onClick = onClick) else Modifier
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .clip(shape)
            .background(Palette.Background)
            .border(1.dp, if (isSelected) Palette.Human else Palette.Border, shape)
            .then(tap)
            .padding(horizontal = if (onClick != null) 12.dp else 8.dp, vertical = 4.dp),
    ) {
        Text(text, style = Type.Small, color = if (isDimmed) Palette.Muted else Palette.Text)
    }
}
