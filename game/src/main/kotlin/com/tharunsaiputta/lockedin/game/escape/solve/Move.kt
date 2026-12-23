package com.tharunsaiputta.lockedin.game.escape.solve

import com.tharunsaiputta.lockedin.game.escape.engine.EscapeEngine
import com.tharunsaiputta.lockedin.game.escape.model.EscapeAction

/** One public action with its arguments. */
data class Move(val action: EscapeAction, val arguments: List<String> = emptyList()) {

    constructor(action: EscapeAction, vararg arguments: String) : this(action, arguments.toList())

    /** Plays this move and returns what the player would be told. */
    fun play(engine: EscapeEngine): String {
        val (first, second) = arguments + listOf("", "")
        return when (action) {
            EscapeAction.LOOK_AROUND -> engine.lookAround().description
            EscapeAction.INSPECT -> engine.inspect(first).description
            EscapeAction.GET_INVENTORY -> engine.getInventory().joinToString { it.name }
            EscapeAction.PICK_UP -> engine.pickUp(first).message
            EscapeAction.USE_ITEM -> engine.useItem(first, second).message
            EscapeAction.COMBINE_ITEMS -> engine.combineItems(first, second).message
            EscapeAction.OPERATE -> engine.operate(first, second).message
            EscapeAction.ENTER_CODE -> engine.enterCode(first).message
            EscapeAction.ASK_FOR_HINT -> engine.askForHint().text
            EscapeAction.OPEN_DOOR -> engine.openDoor().message
            EscapeAction.MOVE_TO -> engine.moveTo(first).message
            EscapeAction.ANSWER_RIDDLE -> engine.answerRiddle(first).message
            EscapeAction.ESCAPE -> engine.escape().message
        }
    }

    override fun toString() = action.functionName + arguments.joinToString(prefix = "(", postfix = ")") { "\"$it\"" }
}
