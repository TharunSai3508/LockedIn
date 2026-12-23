package com.tharunsaiputta.lockedin.agent

import android.content.Context
import com.tharunsaiputta.lockedin.R
import com.tharunsaiputta.lockedin.core.agent.AgentLabelProvider
import com.tharunsaiputta.lockedin.core.agent.AgentLabelSource
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.Optional
import javax.inject.Inject

/** Uses the label from an [AgentLabelSource] if the build has one, and a general one otherwise. */
class DefaultAgentLabelProvider @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val source: Optional<AgentLabelSource>,
) : AgentLabelProvider {
    override fun current(): String =
        source.orElse(null)?.label() ?: context.getString(R.string.default_agent_label)
}
