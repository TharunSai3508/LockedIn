package com.tharunsaiputta.lockedin.game.escape.gen

enum class Difficulty(
    val roomCount: Int,
    /** Puzzles to solve, counting the final riddle. */
    val puzzleCount: Int,
    val redHerrings: Int,
    /** How many levers or clocks a puzzle has. */
    val partCount: Int,
    /** Digits in a colour code. */
    val colourCount: Int,
    /** True if one lock's clue is in an earlier room. */
    val hasClueInEarlierRoom: Boolean,
) {
    EASY(roomCount = 1, puzzleCount = 3, redHerrings = 0, partCount = 2, colourCount = 3, hasClueInEarlierRoom = false),
    MEDIUM(roomCount = 2, puzzleCount = 5, redHerrings = 2, partCount = 3, colourCount = 4, hasClueInEarlierRoom = false),
    HARD(roomCount = 3, puzzleCount = 7, redHerrings = 4, partCount = 4, colourCount = 4, hasClueInEarlierRoom = true),
    ;

    /** Every room has one lock. The other puzzles lead up to the locks. */
    val supportCount: Int get() = puzzleCount - 1 - roomCount
}
