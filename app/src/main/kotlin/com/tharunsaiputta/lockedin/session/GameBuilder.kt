package com.tharunsaiputta.lockedin.session

import com.tharunsaiputta.lockedin.core.game.GameSetup
import com.tharunsaiputta.lockedin.game.escape.gen.EscapeGenerator
import com.tharunsaiputta.lockedin.game.escape.model.EscapeGame
import com.tharunsaiputta.lockedin.game.escape.venue.ClassicLab

/** Builds the game that a setup describes. */
fun GameSetup.build(): EscapeGame = when (this) {
    is GameSetup.EscapeRoom -> EscapeGenerator().generate(seed, venueId, difficulty).game
    GameSetup.ClassicLab -> ClassicLab.game
}
