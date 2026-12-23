package com.tharunsaiputta.lockedin.game.escape.modules

import com.tharunsaiputta.lockedin.game.escape.venue.ItemNoun

/** What a puzzle can't be solved without. Another puzzle supplies it, or it is simply there to be found. */
internal sealed interface Need {
    val kind: Kind

    enum class Kind { CLUE, DIAL_CLUE, KEY, TOOL, PART }

    /** A text the player must read. */
    data class Clue(val id: String, val text: String, val dial: DialClue? = null) : Need {
        override val kind get() = if (dial == null) Kind.CLUE else Kind.DIAL_CLUE
    }

    /** An item the player must carry. */
    data class Carried(override val kind: Kind, val item: ItemNoun) : Need
}

/** Extra facts about a clue that is a single dial setting, so it can be put in cipher. */
internal data class DialClue(val lockFlag: String, val roomName: String, val dialName: String, val word: String)

/** What a puzzle module adds to a game besides objects and items. */
internal data class Built(
    /** What the puzzle needs, if anything. */
    val need: Need?,
    /** The solver fact that shows this puzzle was solved. */
    val solvedFact: String,
    /** Any of these flags means the player is past this puzzle. */
    val doneFlags: Set<String>,
    /** Hints from vague to explicit. Empty if the puzzle after it covers them. */
    val hints: List<String>,
)
