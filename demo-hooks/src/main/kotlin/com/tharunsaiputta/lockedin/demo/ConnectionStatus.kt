package com.tharunsaiputta.lockedin.demo

import android.content.Context
import android.provider.Settings
import androidx.core.content.edit
import com.tharunsaiputta.lockedin.core.game.GameControl
import com.tharunsaiputta.lockedin.core.game.GameMode
import com.tharunsaiputta.lockedin.core.trace.IncomingCallLog
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Who has been in touch from the laptop, and when. Times are 0 for never.
 *
 * @property agentName from the latest hello. Null if there was none, or it had no name.
 */
data class Contact(val bridgeMillis: Long = 0, val agentMillis: Long = 0, val agentName: String? = null) {
    fun isBridgeLive(nowMillis: Long) = isLive(bridgeMillis, nowMillis)

    fun isAgentLive(nowMillis: Long) = isLive(agentMillis, nowMillis)

    private fun isLive(heardMillis: Long, nowMillis: Long) =
        heardMillis > 0 && nowMillis - heardMillis < SILENCE.inWholeMilliseconds

    companion object {
        /** An agent can think for a while between two calls. After this long it is taken to be gone. */
        val SILENCE = 2.minutes
    }
}

/**
 * Notices signs of life. The bridge has no regular ping, so silence only means that nothing was asked.
 *
 * On API 36.1 and newer, function calls don't pass through the bridge's hooks and Android doesn't say who made them.
 * Here they all count as the agent's.
 */
@Singleton
class ConnectionStatus @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val agent: BridgeAgentLabelProvider,
    control: GameControl,
    log: IncomingCallLog,
) {
    private val preferences = context.getSharedPreferences(DEMO_PREFERENCES, Context.MODE_PRIVATE)
    private val commandMillis = MutableStateFlow(preferences.getLong(COMMAND_TIME, 0))

    /** Kept here because a new game empties the log. */
    private val callMillis = MutableStateFlow(0L)

    init {
        CoroutineScope(Dispatchers.Default).launch {
            combine(control.status, log.events) { status, events ->
                // When the person plays alone, the log holds their own moves.
                if (status == null || status.mode == GameMode.PLAY) 0 else events.lastOrNull()?.timeMillis ?: 0
            }.collect { latest -> callMillis.update { maxOf(it, latest) } }
        }
    }

    val contact: Flow<Contact> = combine(commandMillis, callMillis, agent.hello, ::contactOf)

    /** What [contact] holds right now. */
    val current: Contact get() = contactOf(commandMillis.value, callMillis.value, agent.hello.value)

    private fun contactOf(command: Long, call: Long, hello: Hello): Contact {
        val agentMillis = maxOf(call, hello.timeMillis)
        return Contact(maxOf(command, agentMillis), agentMillis, hello.name)
    }

    /** To be called for everything that comes in through the hooks. */
    fun onCommand(timeMillis: Long = System.currentTimeMillis()) {
        commandMillis.value = timeMillis
        preferences.edit { putLong(COMMAND_TIME, timeMillis) }
    }

    fun isUsbDebuggingOn(): Boolean = Settings.Global.getInt(context.contentResolver, Settings.Global.ADB_ENABLED, 0) != 0

    private companion object {
        const val COMMAND_TIME = "command_time"
    }
}
