package com.tharunsaiputta.lockedin.game.escape.engine

/**
 * A move the rules reject. It never changes the game or costs points.
 *
 * Messages are written for the player and say what would work instead where that gives nothing away.
 */
sealed class GameError(message: String) : Exception(message) {
    /** The named object, item or room isn't here. */
    class NotFound(message: String) : GameError(message)

    /** The input could never be right, whatever the state of the game. */
    class InvalidInput(message: String) : GameError(message)

    /** The move makes sense, but not now. */
    open class NotAllowed(message: String) : GameError(message)
}
