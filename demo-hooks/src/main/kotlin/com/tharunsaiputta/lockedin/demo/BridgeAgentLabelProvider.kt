package com.tharunsaiputta.lockedin.demo

import android.content.Context
import com.tharunsaiputta.lockedin.core.agent.AgentLabelSource
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

/** Names the agent after its latest hello. Kept on disk, because Android can restart the app between two calls. */
class BridgeAgentLabelProvider @Inject constructor(@ApplicationContext context: Context) : AgentLabelSource {
    private val preferences = context.getSharedPreferences("demo_hooks", Context.MODE_PRIVATE)

    override fun label(): String? = preferences.getString(KEY, null)

    /** Null goes back to the app's own name for whoever calls. */
    fun set(label: String?) = preferences.edit().putString(KEY, label).apply()

    private companion object {
        const val KEY = "agent"
    }
}
