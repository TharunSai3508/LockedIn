package com.tharunsaiputta.lockedin.appfunctions

import androidx.appfunctions.AppFunctionElementNotFoundException
import androidx.appfunctions.AppFunctionException
import androidx.appfunctions.AppFunctionInvalidArgumentException
import androidx.appfunctions.AppFunctionNotSupportedException
import com.tharunsaiputta.lockedin.appfunctions.dto.ActionResult
import com.tharunsaiputta.lockedin.appfunctions.dto.Exit
import com.tharunsaiputta.lockedin.appfunctions.dto.GameSummary
import com.tharunsaiputta.lockedin.appfunctions.dto.Hint
import com.tharunsaiputta.lockedin.appfunctions.dto.InventoryItem
import com.tharunsaiputta.lockedin.appfunctions.dto.ItemDetail
import com.tharunsaiputta.lockedin.appfunctions.dto.RoomView
import com.tharunsaiputta.lockedin.game.escape.engine.GameError
import com.tharunsaiputta.lockedin.game.escape.model.EscapeAction
import com.tharunsaiputta.lockedin.game.escape.model.ActionResult as GameActionResult
import com.tharunsaiputta.lockedin.game.escape.model.GameSummary as GameGameSummary
import com.tharunsaiputta.lockedin.game.escape.model.Hint as GameHint
import com.tharunsaiputta.lockedin.game.escape.model.InventoryItem as GameInventoryItem
import com.tharunsaiputta.lockedin.game.escape.model.ItemDetail as GameItemDetail
import com.tharunsaiputta.lockedin.game.escape.model.RoomView as GameRoomView

// Turns what the engine returns and throws into what callers receive.

internal fun GameRoomView.toDto() = RoomView(
    name = name,
    description = description,
    roomNumber = roomNumber,
    roomCount = roomCount,
    objects = objects,
    items = items,
    exits = exits.map { Exit(it.leadsTo, it.isOpen) },
)

internal fun GameItemDetail.toDto() = ItemDetail(name, description, foundItems)

internal fun GameInventoryItem.toDto() = InventoryItem(name, description, isSpent)

internal fun GameActionResult.toDto() = ActionResult(
    message = message,
    stateChanged = stateChanged,
    newlyUnlockedTools = newlyUnlocked.map(EscapeAction::functionName),
    newlyLockedTools = newlyLocked.map(EscapeAction::functionName),
    score = score,
)

internal fun GameHint.toDto() = Hint(text, level, levelCount, cost, score)

internal fun GameGameSummary.toDto() = GameSummary(
    message = message,
    score = tally.score,
    hintsUsed = tally.hintsUsed,
    wrongCodes = tally.wrongCodes,
    wrongRiddleAnswers = tally.wrongRiddleAnswers,
    wrongCombinations = tally.wrongCombinations,
)

/**
 * AppFunctions has no exception for "not now". "Not supported" is the closest: its documentation uses it for an action
 * that the current state rules out. "Denied" and "disabled" are about the caller's rights and the function's switch.
 */
internal fun GameError.toAppFunctionException(): AppFunctionException = when (this) {
    is GameError.NotFound -> AppFunctionElementNotFoundException(message)
    is GameError.InvalidInput -> AppFunctionInvalidArgumentException(message)
    is GameError.NotAllowed -> AppFunctionNotSupportedException(message)
}
