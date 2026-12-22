package com.tharunsaiputta.lockedin.game.escape.model

/** Everything a player can do. [functionName] is the public name of the action. */
enum class EscapeAction(val functionName: String) {
    LOOK_AROUND("lookAround"),
    INSPECT("inspect"),
    GET_INVENTORY("getInventory"),
    PICK_UP("pickUp"),
    USE_ITEM("useItem"),
    COMBINE_ITEMS("combineItems"),
    OPERATE("operate"),
    ENTER_CODE("enterCode"),
    ASK_FOR_HINT("askForHint"),
    OPEN_DOOR("openDoor"),
    MOVE_TO("moveTo"),
    ANSWER_RIDDLE("answerRiddle"),
    ESCAPE("escape"),
    ;

    companion object {
        /** Available for the whole game. The rest come and go. */
        val alwaysAvailable: Set<EscapeAction> = entries.toSet() - setOf(OPEN_DOOR, MOVE_TO, ANSWER_RIDDLE, ESCAPE)
    }
}

data class RoomView(
    val name: String,
    val description: String,
    /** Counts from 1. */
    val roomNumber: Int,
    val roomCount: Int,
    val objects: List<String>,
    /** Items that can be picked up here. */
    val items: List<String>,
    val exits: List<Exit>,
)

data class Exit(val leadsTo: String, val isOpen: Boolean)

data class ItemDetail(
    val name: String,
    val description: String,
    /** Items this inspection brought to light. */
    val foundItems: List<String>,
)

data class InventoryItem(
    val name: String,
    val description: String,
    /** True if the item has no further use. */
    val isSpent: Boolean,
)

data class ActionResult(
    val message: String,
    /** True if something in the game changed, other than the score. */
    val stateChanged: Boolean,
    val newlyUnlocked: Set<EscapeAction>,
    val newlyLocked: Set<EscapeAction>,
    val score: Int,
)

data class Hint(
    val text: String,
    /** Counts from 1. */
    val level: Int,
    val levelCount: Int,
    /** Points this hint took off the score. */
    val cost: Int,
    val score: Int,
)

data class GameSummary(val message: String, val tally: Tally)
