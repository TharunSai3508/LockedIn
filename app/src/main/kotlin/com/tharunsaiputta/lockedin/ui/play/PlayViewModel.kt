package com.tharunsaiputta.lockedin.ui.play

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tharunsaiputta.lockedin.core.game.GameStatus
import com.tharunsaiputta.lockedin.game.escape.engine.EscapeEngine
import com.tharunsaiputta.lockedin.game.escape.engine.GameError
import com.tharunsaiputta.lockedin.game.escape.model.ActionResult
import com.tharunsaiputta.lockedin.game.escape.model.EscapeAction
import com.tharunsaiputta.lockedin.session.GameSessionRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** What the last tap led to. */
data class Feedback(val text: String, val isError: Boolean = false)

/** Turns taps into the same moves that callers make through the app's functions. */
@HiltViewModel
class PlayViewModel @Inject constructor(private val sessions: GameSessionRepository) : ViewModel() {
    val status: StateFlow<GameStatus?> = sessions.status

    /** The object or item the person is looking at. */
    var selected by mutableStateOf<String?>(null)
        private set

    var feedback by mutableStateOf<Feedback?>(null)
        private set

    fun select(name: String) {
        selected = name
        move(EscapeAction.INSPECT, "target" to name, play = { it.inspect(name) }, text = { it.description })
    }

    fun pickUp(item: String) = act(EscapeAction.PICK_UP, "item" to item) { it.pickUp(item) }

    fun use(item: String, target: String) =
        act(EscapeAction.USE_ITEM, "item" to item, "target" to target) { it.useItem(item, target) }

    fun combine(first: String, second: String) =
        act(EscapeAction.COMBINE_ITEMS, "first" to first, "second" to second) { it.combineItems(first, second) }

    fun operate(target: String, value: String) =
        act(EscapeAction.OPERATE, "target" to target, "value" to value) { it.operate(target, value) }

    fun enterCode(code: String) = act(EscapeAction.ENTER_CODE, "code" to code) { it.enterCode(code) }

    fun askForHint() = move(EscapeAction.ASK_FOR_HINT, play = { it.askForHint() }, text = { it.text })

    fun openDoor() = act(EscapeAction.OPEN_DOOR) { it.openDoor() }

    fun moveTo(room: String) {
        selected = null
        act(EscapeAction.MOVE_TO, "room" to room) { it.moveTo(room) }
    }

    fun answerRiddle(answer: String) = act(EscapeAction.ANSWER_RIDDLE, "answer" to answer) { it.answerRiddle(answer) }

    fun escape() = move(EscapeAction.ESCAPE, play = { it.escape() }, text = { it.message })

    fun togglePause() {
        val isPaused = status.value?.isPaused ?: return
        viewModelScope.launch { if (isPaused) sessions.resume() else sessions.pause() }
    }

    /** Starts the same room again from the beginning. */
    fun restart() {
        val current = status.value ?: return
        viewModelScope.launch {
            sessions.newGame(current.setup, current.mode)
            selected = null
            feedback = null
        }
    }

    private fun act(action: EscapeAction, vararg arguments: Pair<String, String>, play: (EscapeEngine) -> ActionResult) =
        move(action, *arguments, play = play, text = { it.message })

    private fun <T : Any> move(
        action: EscapeAction,
        vararg arguments: Pair<String, String>,
        play: (EscapeEngine) -> T,
        text: (T) -> String,
    ) {
        viewModelScope.launch {
            feedback = try {
                Feedback(text(sessions.tap(action, mapOf(*arguments), play)))
            } catch (e: GameError) {
                Feedback(e.message.orEmpty(), isError = true)
            }
        }
    }
}
