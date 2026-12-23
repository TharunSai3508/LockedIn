package com.tharunsaiputta.lockedin.appfunctions

import androidx.appfunctions.AppFunctionDeclaration
import androidx.appfunctions.AppFunctionService
import androidx.appfunctions.AppFunctionServiceEntryPoint
import com.tharunsaiputta.lockedin.appfunctions.dto.ActionResult
import com.tharunsaiputta.lockedin.appfunctions.dto.GameSummary
import com.tharunsaiputta.lockedin.appfunctions.dto.Hint
import com.tharunsaiputta.lockedin.appfunctions.dto.InventoryItem
import com.tharunsaiputta.lockedin.appfunctions.dto.ItemDetail
import com.tharunsaiputta.lockedin.appfunctions.dto.RoomView
import com.tharunsaiputta.lockedin.game.escape.engine.EscapeEngine
import com.tharunsaiputta.lockedin.game.escape.engine.GameError
import com.tharunsaiputta.lockedin.game.escape.model.EscapeAction
import com.tharunsaiputta.lockedin.session.GameSessionRepository
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * Everything a caller can do in the game.
 *
 * This is the app's only AppFunction service, and it must stay that way: Android allows one per app before API 37.
 *
 * Callers read the KDoc of each function, so it follows the AppFunctions quality guidelines: what the function does and
 * returns, nothing about other functions, and nothing about any particular room or caller. The order of play is
 * described in `res/xml/app_metadata.xml`.
 *
 * The functions that start disabled are only worth calling at certain moments. [GameSessionRepository] switches them,
 * and the engine rejects a call at the wrong moment either way.
 */
@AndroidEntryPoint
@AppFunctionServiceEntryPoint(
    serviceName = "GameAppFunctionService",
    appFunctionXmlFileName = "game_app_function_service",
)
abstract class BaseGameAppFunctionService : AppFunctionService() {
    @Inject internal lateinit var sessions: GameSessionRepository

    /**
     * Describes the current room: its objects, the items lying in it and its exits.
     *
     * @return The current room.
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    suspend fun lookAround(): RoomView = play(EscapeAction.LOOK_AROUND) { it.lookAround() }.toDto()

    /**
     * Examines one object or item closely, which can reveal clues and hidden items.
     *
     * @param target The name of an object in the current room, or of an item in the room or being carried.
     * @return What there is to see, and any items this brought to light.
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    suspend fun inspect(target: String): ItemDetail =
        play(EscapeAction.INSPECT, "target" to target) { it.inspect(target) }.toDto()

    /**
     * Lists the items being carried.
     *
     * @return The carried items, in the order they were picked up. Empty if there are none.
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    suspend fun getInventory(): List<InventoryItem> =
        play(EscapeAction.GET_INVENTORY) { it.getInventory() }.map { it.toDto() }

    /**
     * Picks up an item that is visible in the current room.
     *
     * @param item The name of the item.
     * @return What happened.
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    suspend fun pickUp(item: String): ActionResult =
        play(EscapeAction.PICK_UP, "item" to item) { it.pickUp(item) }.toDto()

    /**
     * Uses a carried item on an object in the current room. A pair that doesn't fit has no effect and costs nothing.
     *
     * @param item The name of the carried item.
     * @param target The name of the object to use it on.
     * @return What happened.
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    suspend fun useItem(item: String, target: String): ActionResult =
        play(EscapeAction.USE_ITEM, "item" to item, "target" to target) { it.useItem(item, target) }.toDto()

    /**
     * Joins two carried items into a new one. A pair that doesn't fit has no effect and costs nothing.
     *
     * @param first The name of one carried item.
     * @param second The name of another carried item.
     * @return What happened.
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    suspend fun combineItems(first: String, second: String): ActionResult =
        play(EscapeAction.COMBINE_ITEMS, "first" to first, "second" to second) { it.combineItems(first, second) }.toDto()

    /**
     * Sets a lever, dial or switch in the current room to a position. Controls that work together are checked once all
     * of them are set: a wrong combination resets them and costs 2 points.
     *
     * @param target The name of the lever, dial or switch.
     * @param value The position to set. If it isn't one of the possible positions, the error lists them.
     * @return What happened.
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    suspend fun operate(target: String, value: String): ActionResult =
        play(EscapeAction.OPERATE, "target" to target, "value" to value) { it.operate(target, value) }.toDto()

    /**
     * Enters a code on the keypad in the current room. A wrong code costs 5 points.
     *
     * @param code The digits of the code. A code of the wrong length is rejected and costs nothing.
     * @return Whether the code was accepted.
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    suspend fun enterCode(code: String): ActionResult =
        play(EscapeAction.ENTER_CODE, "code" to code) { it.enterCode(code) }.toDto()

    /**
     * Gives a hint for the current step of the game. Each new hint costs 10 points and is more explicit than the one
     * before. Repeating the last hint of a step is free.
     *
     * @return The hint and what it cost.
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    suspend fun askForHint(): Hint = play(EscapeAction.ASK_FOR_HINT) { it.askForHint() }.toDto()

    /**
     * Opens the door of the current room. Works once its lock is solved.
     *
     * @return What happened, and where the door leads.
     */
    @AppFunctionDeclaration(isEnabled = false, isDescribedByKDoc = true)
    suspend fun openDoor(): ActionResult = play(EscapeAction.OPEN_DOOR) { it.openDoor() }.toDto()

    /**
     * Moves to another room. Works if every door on the way is open.
     *
     * @param room The name of the room to go to.
     * @return What happened, with a description of the new room.
     */
    @AppFunctionDeclaration(isEnabled = false, isDescribedByKDoc = true)
    suspend fun moveTo(room: String): ActionResult =
        play(EscapeAction.MOVE_TO, "room" to room) { it.moveTo(room) }.toDto()

    /**
     * Answers the final riddle. Works in the last room, once the riddle is showing. A wrong answer costs 5 points, and
     * there is no limit to the number of attempts.
     *
     * @param answer The answer, usually a single word.
     * @return Whether the answer was right.
     */
    @AppFunctionDeclaration(isEnabled = false, isDescribedByKDoc = true)
    suspend fun answerRiddle(answer: String): ActionResult =
        play(EscapeAction.ANSWER_RIDDLE, "answer" to answer) { it.answerRiddle(answer) }.toDto()

    /**
     * Leaves through the final exit and ends the game. Works once the riddle is solved and the player has approved it
     * on the phone. Without approval, the call fails and the phone asks the player; the next call uses their decision.
     *
     * @return The final score and how it came about.
     */
    @AppFunctionDeclaration(isEnabled = false, isDescribedByKDoc = true)
    suspend fun escape(): GameSummary = play(EscapeAction.ESCAPE) { it.escape() }.toDto()

    /** Plays one move away from the main thread, where the system calls these functions. */
    private suspend fun <T : Any> play(
        action: EscapeAction,
        vararg arguments: Pair<String, String>,
        move: (EscapeEngine) -> T,
    ): T = try {
        sessions.call(action, mapOf(*arguments), move)
    } catch (e: GameError) {
        throw e.toAppFunctionException()
    }
}
