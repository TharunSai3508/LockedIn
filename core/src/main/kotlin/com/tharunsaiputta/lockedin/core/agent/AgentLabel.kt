package com.tharunsaiputta.lockedin.core.agent

/** Names whoever is calling the app's functions. It is only a display label and never affects the game. */
interface AgentLabelProvider {
    fun current(): String
}

/** An optional source of a more specific label. When there is none, or it returns null, the default label is used. */
fun interface AgentLabelSource {
    fun label(): String?
}
