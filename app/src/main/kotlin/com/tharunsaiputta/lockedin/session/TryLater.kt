package com.tharunsaiputta.lockedin.session

import com.tharunsaiputta.lockedin.game.escape.engine.GameError

/** The call was fine and can simply be repeated later. It doesn't count as the caller's mistake. */
class TryLater(message: String) : GameError.NotAllowed(message)
