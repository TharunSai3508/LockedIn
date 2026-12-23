package com.tharunsaiputta.lockedin.game.escape.model

import kotlinx.serialization.Serializable

/** How far a player has come, counted in the steps that hints are given for. */
@Serializable
data class Progress(val done: Int, val total: Int)
