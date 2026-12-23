package com.tharunsaiputta.lockedin.core.game

import com.tharunsaiputta.lockedin.game.escape.gen.Difficulty
import com.tharunsaiputta.lockedin.game.escape.gen.SeedCode
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Everything needed to build a game. The same setup always builds the same game. */
@Serializable
sealed interface GameSetup {
    /** An escape room built from a seed. */
    @Serializable
    @SerialName("escape_room")
    data class EscapeRoom(val seed: SeedCode, val venueId: String, val difficulty: Difficulty) : GameSetup

    /** The curated escape room that is always the same. */
    @Serializable
    @SerialName("classic_lab")
    data object ClassicLab : GameSetup
}
