package com.tharunsaiputta.lockedin.session

import android.util.Log
import com.tharunsaiputta.lockedin.di.AppScope
import com.tharunsaiputta.lockedin.game.escape.model.EscapeAction
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Keeps the functions that callers can discover in step with the game.
 *
 * This is only a hint for callers. The engine checks every move itself, because functions can also be switched on from
 * outside the app.
 */
@Singleton
class FunctionGate @Inject constructor(
    private val switch: FunctionSwitch,
    @param:AppScope private val scope: CoroutineScope,
) {
    private val lock = Mutex()

    /** The states the system is known to have. Null until they have been read. */
    private var known: MutableMap<EscapeAction, Boolean>? = null

    @Volatile
    private var wanted: Set<EscapeAction> = EscapeAction.alwaysAvailable

    private var retry: Job? = null

    /** Sets which functions should be on. Takes effect with the next [update]. */
    fun request(actions: Set<EscapeAction>) {
        wanted = actions
    }

    /**
     * Applies the last [request]. Waits for the system so that callers see the change at once, but not for long: if it
     * is slow or refuses, the rest happens in the background. It isn't cut short if the caller gives up.
     *
     * @param rewriteAll sets every function again, even those that seem right already.
     */
    suspend fun update(rewriteAll: Boolean = false) = withContext(NonCancellable) {
        val isDone = withTimeoutOrNull(MAX_WAIT) { apply(rewriteAll) } ?: false
        if (!isDone) retryInBackground()
    }

    /** Returns true if every function is now as wanted. */
    private suspend fun apply(rewriteAll: Boolean): Boolean = lock.withLock {
        if (rewriteAll) known = mutableMapOf()
        val states = known ?: readStates().also { known = it }
        var isDone = true
        for (action in EscapeAction.entries) {
            val enabled = action in wanted
            if (states[action] == enabled) continue
            states -= action
            try {
                switch.setEnabled(action, enabled)
                states[action] = enabled
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Couldn't switch ${action.functionName} ${if (enabled) "on" else "off"}", e)
                isDone = false
            }
        }
        isDone
    }

    private suspend fun readStates(): MutableMap<EscapeAction, Boolean> = try {
        switch.states().toMutableMap()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w(TAG, "Couldn't read which functions are on", e)
        mutableMapOf()
    }

    @Synchronized
    private fun retryInBackground() {
        if (retry?.isActive == true) return
        retry = scope.launch {
            for (wait in RETRY_WAITS) {
                delay(wait)
                if (apply(rewriteAll = false)) return@launch
            }
            Log.w(TAG, "Gave up switching functions. The next call tries again.")
        }
    }

    private companion object {
        const val TAG = "FunctionGate"
        val MAX_WAIT = 3.seconds
        val RETRY_WAITS = listOf(1, 2, 4, 8, 15, 30, 60).map { it.seconds }
    }
}
