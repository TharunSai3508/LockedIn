package com.tharunsaiputta.lockedin.game.escape.model

/**
 * The current room as a picture to show. It holds only what the player can see or has found out: no object says that it
 * is worth a look.
 */
data class Board(
    val roomName: String,
    /** Counts from 1. */
    val roomNumber: Int,
    val roomCount: Int,
    val objects: List<BoardObject>,
    /** Items lying in the room. */
    val items: List<String>,
    val inventory: List<InventoryItem>,
    val exits: List<Exit>,
    /** True if this room has a keypad that still wants a code. */
    val wantsCode: Boolean,
)

data class BoardObject(
    val name: String,
    val status: ObjectStatus,
    /** What a lever, dial or switch can be set to. Empty for anything that can't be operated. */
    val positions: List<String>,
    /** Where it has been set to, while its combination is unfinished. */
    val position: String?,
)

enum class ObjectStatus {
    UNSEEN,
    INSPECTED,

    /** An item opened it. */
    OPENED,

    /** An item brought out what was hidden on it. */
    REVEALED,

    /** A lever, dial or switch that is set correctly. */
    SET,

    LOCKED,
    UNLOCKED,

    /** A door that stands open. */
    OPEN,
}
