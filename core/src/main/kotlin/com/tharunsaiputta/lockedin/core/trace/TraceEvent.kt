package com.tharunsaiputta.lockedin.core.trace

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** One line in the record of a game. */
@Serializable
sealed interface TraceEvent {
    val timeMillis: Long
    val agentLabel: String

    /** A function call and how it ended. */
    @Serializable
    @SerialName("call")
    data class Call(
        override val timeMillis: Long,
        override val agentLabel: String,
        /** The function's short name, such as "inspect". */
        val function: String,
        val arguments: Map<String, String>,
        val outcome: Outcome,
        /** From the start of the call to its answer. */
        val durationMillis: Long,
    ) : TraceEvent

    /** Something the caller wanted to say. */
    @Serializable
    @SerialName("note")
    data class Note(
        override val timeMillis: Long,
        override val agentLabel: String,
        val text: String,
    ) : TraceEvent
}

@Serializable
sealed interface Outcome {
    @Serializable
    @SerialName("success")
    data class Success(
        val message: String,
        /** Names of functions this call made available. */
        val unlocked: List<String> = emptyList(),
        /** Names of functions this call took away. */
        val locked: List<String> = emptyList(),
    ) : Outcome

    @Serializable
    @SerialName("failure")
    data class Failure(val reason: Reason, val message: String) : Outcome

    enum class Reason {
        NOT_FOUND,
        INVALID_INPUT,
        NOT_ALLOWED,

        /** Not a mistake: the game is paused or the player has to approve the call first. */
        TRY_LATER,
        UNEXPECTED,
    }
}
