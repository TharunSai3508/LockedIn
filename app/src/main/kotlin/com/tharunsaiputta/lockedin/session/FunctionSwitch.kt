package com.tharunsaiputta.lockedin.session

import com.tharunsaiputta.lockedin.game.escape.model.EscapeAction

/** Turns the app's functions on and off for callers. */
interface FunctionSwitch {
    /** Which functions are on. Functions the system doesn't know yet are missing. */
    suspend fun states(): Map<EscapeAction, Boolean>

    /** Can fail, for example while the system is still indexing the app's functions after an install. */
    suspend fun setEnabled(action: EscapeAction, enabled: Boolean)
}
