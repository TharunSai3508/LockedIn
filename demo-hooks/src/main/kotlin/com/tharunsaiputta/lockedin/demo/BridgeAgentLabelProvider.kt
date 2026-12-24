package com.tharunsaiputta.lockedin.demo

import android.content.Context
import androidx.core.content.edit
import com.tharunsaiputta.lockedin.core.agent.AgentLabelSource
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * An agent's latest hello.
 *
 * @property name null if the hello came without one.
 */
data class Hello(val name: String?, val timeMillis: Long)

/** Names the agent after its latest hello. Kept on disk, because Android can restart the app between two calls. */
@Singleton
class BridgeAgentLabelProvider @Inject constructor(@ApplicationContext context: Context) : AgentLabelSource {
    private val preferences = context.getSharedPreferences(DEMO_PREFERENCES, Context.MODE_PRIVATE)

    // A name without a time was saved by an older version.
    private val _hello = MutableStateFlow(Hello(preferences.getString(NAME, null), preferences.getLong(TIME, 0)))
    val hello: StateFlow<Hello> = _hello.asStateFlow()

    override fun label(): String? = hello.value.name

    /** Without a [name], callers get the app's own name for them again. */
    fun set(name: String?, timeMillis: Long = System.currentTimeMillis()) {
        _hello.value = Hello(name, timeMillis)
        preferences.edit { putString(NAME, name).putLong(TIME, timeMillis) }
    }

    private companion object {
        const val NAME = "agent"
        const val TIME = "agent_time"
    }
}

internal const val DEMO_PREFERENCES = "demo_hooks"
