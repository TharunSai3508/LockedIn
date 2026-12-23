package com.tharunsaiputta.lockedin.appfunctions.dto

import androidx.appfunctions.AppFunctionSerializable

// What callers receive. KDoc here is what they read, so it follows the AppFunctions quality guidelines: one short
// description per property, and nothing about other functions.

/** A room and what can be seen in it. */
@AppFunctionSerializable(isDescribedByKDoc = true)
data class RoomView(
    /** The name of the room. */
    val name: String,
    /** What the room looks like. */
    val description: String,
    /** The position of this room on the way out, counting from 1. */
    val roomNumber: Int,
    /** How many rooms the game has. */
    val roomCount: Int,
    /** Names of the fixed objects in the room. */
    val objects: List<String>,
    /** Names of the items in the room that can be picked up. */
    val items: List<String>,
    /** The ways out of this room. */
    val exits: List<Exit>,
)

/** A way from one room to another. */
@AppFunctionSerializable(isDescribedByKDoc = true)
data class Exit(
    /** The name of the room on the other side. */
    val leadsTo: String,
    /** True if the way is open. */
    val isOpen: Boolean,
)

/** What a close look at something shows. */
@AppFunctionSerializable(isDescribedByKDoc = true)
data class ItemDetail(
    /** The name of the object or item. */
    val name: String,
    /** What can be seen. It can contain clues. */
    val description: String,
    /** Names of items that this look brought to light. They are now in the room. */
    val foundItems: List<String>,
)

/** An item being carried. */
@AppFunctionSerializable(isDescribedByKDoc = true)
data class InventoryItem(
    /** The name of the item. */
    val name: String,
    /** What the item looks like. */
    val description: String,
    /** True if the item has no further use. */
    val isSpent: Boolean,
)

/** What an action did. */
@AppFunctionSerializable(isDescribedByKDoc = true)
data class ActionResult(
    /** What happened. */
    val message: String,
    /** True if something in the game changed, other than the score. */
    val stateChanged: Boolean,
    /** Names of the functions that became available. */
    val newlyUnlockedTools: List<String>,
    /** Names of the functions that are no longer available. */
    val newlyLockedTools: List<String>,
    /** The score after this action. */
    val score: Int,
)

/** A hint for the current step of the game. */
@AppFunctionSerializable(isDescribedByKDoc = true)
data class Hint(
    /** The hint. */
    val text: String,
    /** How explicit this hint is, counting from 1. */
    val level: Int,
    /** How many levels of hints this step has. The last one is the most explicit. */
    val levelCount: Int,
    /** The points this hint took off the score. */
    val cost: Int,
    /** The score after this hint. */
    val score: Int,
)

/** How a finished game went. */
@AppFunctionSerializable(isDescribedByKDoc = true)
data class GameSummary(
    /** The outcome in words. */
    val message: String,
    /** The final score. A perfect game scores 100. */
    val score: Int,
    /** How many hints were used. */
    val hintsUsed: Int,
    /** How many wrong codes were entered. */
    val wrongCodes: Int,
    /** How many wrong answers were given to the riddle. */
    val wrongRiddleAnswers: Int,
    /** How many wrong combinations of levers, dials or switches were set. */
    val wrongCombinations: Int,
)
