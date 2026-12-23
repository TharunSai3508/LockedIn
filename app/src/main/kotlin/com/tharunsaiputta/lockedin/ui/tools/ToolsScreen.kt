package com.tharunsaiputta.lockedin.ui.tools

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tharunsaiputta.lockedin.R
import com.tharunsaiputta.lockedin.ui.components.Page
import com.tharunsaiputta.lockedin.ui.components.TopRow
import com.tharunsaiputta.lockedin.ui.components.dashedBorder
import com.tharunsaiputta.lockedin.ui.theme.Palette
import com.tharunsaiputta.lockedin.ui.theme.Type

/** What callers can discover right now, read back from Android. */
@Composable
fun ToolsScreen(onBack: () -> Unit, model: ToolsViewModel = hiltViewModel()) {
    val tools by model.tools.collectAsStateWithLifecycle()
    val found = tools.orEmpty()
    Page {
        Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            TopRow(
                title = stringResource(R.string.tools_title),
                subtitle = stringResource(R.string.tools_subtitle, found.count { it.function.isEnabled }, found.size),
                onBack = onBack,
            )
            if (tools?.isEmpty() == true) {
                Text(stringResource(R.string.tools_missing), style = Type.Body, color = Palette.Muted)
            }
            LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(found, key = { it.function.name }) { ToolRow(it) }
            }
        }
    }
}

@Composable
private fun ToolRow(tool: Tool) {
    val shape = RoundedCornerShape(10.dp)
    val isEnabled = tool.function.isEnabled
    val (label, color) = when {
        tool.isJustUnlocked -> R.string.tool_just_unlocked to Palette.Human
        isEnabled -> R.string.tool_enabled to Palette.Success
        else -> R.string.tool_disabled to Palette.Muted
    }
    val border = when {
        tool.isJustUnlocked -> Modifier.border(1.dp, Palette.Human, shape)
        isEnabled -> Modifier.border(1.dp, Palette.SoftBorder, shape)
        else -> Modifier.dashedBorder(Palette.Border, radius = 10.dp)
    }
    Column(
        verticalArrangement = Arrangement.spacedBy(2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (isEnabled) Palette.Surface else Palette.Background)
            .then(border)
            .semantics(mergeDescendants = true) {}
            .padding(horizontal = 10.dp, vertical = 6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                tool.function.name + tool.function.parameters.joinToString(prefix = "(", postfix = ")"),
                Modifier.weight(1f),
                style = Type.CodeBold,
                color = if (isEnabled) Palette.Text else Palette.Muted,
            )
            Text(
                stringResource(label),
                style = Type.Small,
                color = color,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(color.copy(alpha = 0.12f))
                    .padding(horizontal = 8.dp, vertical = 3.dp),
            )
        }
        Text(tool.function.summary, style = Type.Small, color = Palette.Muted)
    }
}
