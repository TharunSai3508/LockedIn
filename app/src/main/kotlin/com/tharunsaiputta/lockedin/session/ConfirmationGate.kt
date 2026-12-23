package com.tharunsaiputta.lockedin.session

import com.tharunsaiputta.lockedin.game.escape.engine.GameError
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.ComparableTimeMark
import kotlin.time.Duration.Companion.minutes
import kotlin.time.TimeSource
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** A call that ends the game and needs the player's approval. */
data class ApprovalRequest(val function: String, val arguments: Map<String, String>)

/**
 * Lets the player approve a final action in two steps, so that no call waits for a person: the first call fails and
 * shows [pending] on the phone, and the caller asks again after the player has decided.
 */
@Singleton
class ConfirmationGate @Inject constructor(private val timeSource: TimeSource.WithComparableMarks) {
    private sealed interface Answer {
        data class Allowed(val until: ComparableTimeMark) : Answer
        data object Declined : Answer
    }

    private var asked: ApprovalRequest? = null
    private var answer: Answer? = null

    private val _pending = MutableStateFlow<ApprovalRequest?>(null)

    /** The request that is waiting for the player. */
    val pending: StateFlow<ApprovalRequest?> = _pending.asStateFlow()

    /** Returns normally if the player has approved exactly this [request], which uses the approval up. */
    @Synchronized
    fun check(request: ApprovalRequest) {
        val current = answer.takeIf { asked == request }
        clear()
        when {
            current is Answer.Allowed && !current.until.hasPassedNow() -> return
            current is Answer.Declined -> throw GameError.NotAllowed("The player declined; keep investigating.")
            else -> {
                asked = request
                _pending.value = request
                throw GameError.NotAllowed(
                    "Waiting for the player to approve this. Call it again in a few seconds.",
                )
            }
        }
    }

    /** Does nothing if [request] is no longer the one waiting, for example because another one replaced it. */
    fun allow(request: ApprovalRequest) = decide(request, Answer.Allowed(timeSource.markNow() + APPROVAL_LASTS))

    /** Does nothing if [request] is no longer the one waiting. */
    fun decline(request: ApprovalRequest) = decide(request, Answer.Declined)

    @Synchronized
    fun clear() {
        asked = null
        answer = null
        _pending.value = null
    }

    @Synchronized
    private fun decide(request: ApprovalRequest, decision: Answer) {
        if (_pending.value != request) return
        answer = decision
        _pending.value = null
    }

    private companion object {
        val APPROVAL_LASTS = 2.minutes
    }
}
