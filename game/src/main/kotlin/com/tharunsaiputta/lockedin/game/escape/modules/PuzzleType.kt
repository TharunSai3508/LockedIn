package com.tharunsaiputta.lockedin.game.escape.modules

/** The kinds of puzzle a generated game is made of. */
enum class PuzzleType {
    // Support puzzles: they supply what another puzzle needs.
    HIDDEN_ITEM,
    LOCKED_CONTAINER,
    COMBINE_ITEMS,
    REVEALER,
    CAESAR_NOTE,

    // Locks: they open a door or switch on the riddle.
    COLOUR_ORDER_CODE,
    CLOCK_SUM_CODE,
    COUNTING_CODE,
    LEVER_SEQUENCE,
    DIAL_LOCK,

    // Always last.
    RIDDLE_FINALE,
}
