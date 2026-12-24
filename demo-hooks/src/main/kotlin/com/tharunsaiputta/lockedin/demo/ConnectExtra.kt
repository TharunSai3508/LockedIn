package com.tharunsaiputta.lockedin.demo

import android.content.Context
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tharunsaiputta.lockedin.core.ui.HomeExtra
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

/** Adds the Connect screen, the pill on Home that opens it, and the "Agent" button on the Watch screen. */
class ConnectExtra @Inject constructor(
    @ApplicationContext context: Context,
    private val status: ConnectionStatus,
) : HomeExtra {
    override val label: String = context.getString(R.string.connect_button)

    @Composable
    override fun Link(open: () -> Unit) {
        val contact by status.contact.collectAsStateWithLifecycle(status.current)
        val now by currentMillis()
        val isLive = contact.isAgentLive(now)
        val name = contact.agentName
        val text = when {
            name != null -> stringResource(R.string.connect_pill_agent, name)
            isLive -> stringResource(R.string.connect_pill_no_name)
            else -> stringResource(R.string.connect_pill)
        }
        val colors = MaterialTheme.colorScheme
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .clip(CircleShape)
                .border(1.dp, colors.outline, CircleShape)
                .clickable(role = Role.Button, onClick = open)
                .heightIn(min = 44.dp)
                .padding(horizontal = 12.dp),
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                color = if (isLive) colors.tertiary else colors.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }

    @Composable
    override fun Screen(goBack: () -> Unit) {
        val contact by status.contact.collectAsStateWithLifecycle(status.current)
        val now by currentMillis()
        ConnectScreen(contact, now, isUsbDebuggingOn = status.isUsbDebuggingOn(), goBack)
    }
}
