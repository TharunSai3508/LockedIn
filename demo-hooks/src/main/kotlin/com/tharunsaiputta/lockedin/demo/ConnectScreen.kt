package com.tharunsaiputta.lockedin.demo

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flow

/** How to connect an agent on a laptop, and whether that has worked. Says nothing about the game. */
@Composable
internal fun ConnectScreen(contact: Contact, nowMillis: Long, isUsbDebuggingOn: Boolean, goBack: () -> Unit) {
    BoxWithConstraints(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).safeDrawingPadding().padding(16.dp),
    ) {
        // On its side, a phone has no room to keep the button in view.
        val isShort = maxHeight < 480.dp
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            TopRow(goBack)
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                StatusCard(contact, nowMillis, isUsbDebuggingOn)
                Step(R.string.connect_step_1, R.string.connect_code_1)
                Step(R.string.connect_step_2, R.string.connect_code_2, note = R.string.connect_step_2_note)
                Step(R.string.connect_step_3, R.string.connect_code_3)
                AgentTools()
                if (isShort) BackButton(goBack)
            }
            if (!isShort) BackButton(goBack)
        }
    }
}

@Composable
private fun BackButton(goBack: () -> Unit) {
    Button(
        onClick = goBack,
        shape = RoundedCornerShape(12.dp),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
    ) {
        Text(
            stringResource(R.string.connect_back),
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold, fontSize = 16.sp),
        )
    }
}

@Composable
private fun TopRow(goBack: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(colors.surface)
                .clickable(role = Role.Button, onClick = goBack),
        ) {
            Icon(
                painterResource(R.drawable.connect_back),
                stringResource(R.string.connect_back),
                Modifier.size(18.dp),
                colors.onSurfaceVariant,
            )
        }
        Column(Modifier.weight(1f)) {
            Text(
                stringResource(R.string.connect_title),
                Modifier.semantics { heading() },
                style = MaterialTheme.typography.headlineSmall,
                color = colors.onSurface,
            )
            Text(
                stringResource(R.string.connect_subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun StatusCard(contact: Contact, nowMillis: Long, isUsbDebuggingOn: Boolean) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(14.dp)
    Column(
        verticalArrangement = Arrangement.spacedBy(2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.surface)
            .border(1.dp, colors.outline, shape)
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        StatusRow(
            title = stringResource(R.string.connect_phone),
            detail = stringResource(if (isUsbDebuggingOn) R.string.connect_phone_on else R.string.connect_phone_off),
            isReady = isUsbDebuggingOn,
        )
        StatusRow(
            title = stringResource(R.string.connect_bridge),
            detail = if (contact.bridgeMillis > 0) {
                stringResource(R.string.connect_bridge_heard, ago(nowMillis - contact.bridgeMillis))
            } else {
                stringResource(R.string.connect_bridge_none)
            },
            isReady = contact.isBridgeLive(nowMillis),
        )
        val name = contact.agentName
        val isAgentLive = contact.isAgentLive(nowMillis)
        StatusRow(
            title = stringResource(R.string.connect_agent),
            detail = when {
                name != null && isAgentLive -> stringResource(R.string.connect_agent_live, name)
                name != null -> stringResource(R.string.connect_agent_silent, name, ago(nowMillis - contact.agentMillis))
                isAgentLive -> stringResource(R.string.connect_agent_no_name)
                else -> stringResource(R.string.connect_agent_none)
            },
            isReady = isAgentLive,
        )
    }
}

@Composable
private fun StatusRow(title: String, detail: String, isReady: Boolean) {
    val colors = MaterialTheme.colorScheme
    val color = if (isReady) colors.tertiary else colors.onSurfaceVariant
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxWidth().heightIn(min = 40.dp).semantics(mergeDescendants = true) {},
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(22.dp).clip(CircleShape).background(color.copy(alpha = 0.14f)),
        ) {
            if (isReady) {
                Icon(painterResource(R.drawable.connect_check), stringResource(R.string.connect_ready), Modifier.size(14.dp), color)
            } else {
                val notReady = stringResource(R.string.connect_not_ready)
                Box(Modifier.size(6.dp).clip(CircleShape).background(color).semantics { contentDescription = notReady })
            }
        }
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = colors.onSurface,
            )
            Text(detail, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        }
    }
}

@Composable
private fun Step(title: Int, code: Int, note: Int? = null) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(10.dp)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            stringResource(title).uppercase(),
            Modifier.semantics { heading() },
            style = MaterialTheme.typography.labelMedium,
            color = colors.onSurfaceVariant,
        )
        Text(
            stringResource(code),
            style = MaterialTheme.typography.labelSmall,
            color = colors.onSurface,
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(colors.surfaceContainerLowest)
                .border(1.dp, colors.outline, shape)
                .padding(horizontal = 12.dp, vertical = 10.dp),
        )
        if (note != null) {
            Text(stringResource(note), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        }
    }
}

/** The bridge's own tools. The game's functions are behind the first two. */
@Composable
private fun AgentTools() {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(6.dp)
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            stringResource(R.string.connect_agent_sees),
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant,
        )
        BRIDGE_TOOLS.forEach { tool ->
            Text(
                tool,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                color = colors.secondary,
                modifier = Modifier
                    .clip(shape)
                    .background(colors.surface)
                    .border(1.dp, colors.outline, shape)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }
    }
}

/** For example "12 s ago". */
@Composable
private fun ago(millis: Long): String {
    val time = millis.milliseconds
    return when {
        time.inWholeSeconds < 2 -> stringResource(R.string.connect_just_now)
        time.inWholeMinutes < 1 -> stringResource(R.string.connect_seconds_ago, time.inWholeSeconds)
        time.inWholeHours < 1 -> stringResource(R.string.connect_minutes_ago, time.inWholeMinutes)
        time.inWholeDays < 1 -> stringResource(R.string.connect_hours_ago, time.inWholeHours)
        else -> stringResource(R.string.connect_long_ago)
    }
}

/** The time, updated every second while the screen is in front. */
@Composable
internal fun currentMillis(): State<Long> = remember {
    flow {
        while (true) {
            emit(System.currentTimeMillis())
            delay(1.seconds)
        }
    }
}.collectAsStateWithLifecycle(System.currentTimeMillis())

private val BRIDGE_TOOLS = listOf("list_app_functions", "execute_app_function", "say")
