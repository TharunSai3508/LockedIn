package com.tharunsaiputta.lockedin.game.escape.gen

import com.tharunsaiputta.lockedin.game.escape.modules.LockPuzzle
import com.tharunsaiputta.lockedin.game.escape.modules.Need
import com.tharunsaiputta.lockedin.game.escape.modules.PuzzleType
import com.tharunsaiputta.lockedin.game.escape.modules.SupportPuzzle
import com.tharunsaiputta.lockedin.game.rng.SeededRng

/** The puzzles that open one lock. */
internal data class ChainPlan(
    /** The room with the lock. */
    val lockRoom: Int,
    /** The room with the clue and the puzzles that lead to it. */
    val clueRoom: Int,
    val lock: PuzzleType,
    /** From the lock backwards: each one supplies what the one before it needs. */
    val supports: List<PuzzleType>,
)

/** Chooses which puzzles a game has. It works backwards from each lock. */
internal class ChainPlanner(private val difficulty: Difficulty, private val rng: SeededRng) {

    fun plan(): List<ChainPlan> {
        val lengths = IntArray(difficulty.roomCount)
        repeat(difficulty.supportCount) { lengths[rng.nextInt(lengths.size)]++ }
        val remote = if (difficulty.hasClueInEarlierRoom) rng.nextInt(1 until difficulty.roomCount) else -1

        return rng.sample(LockPuzzle.byType.keys.toList(), difficulty.roomCount).mapIndexed { room, lock ->
            val clueKind = if (lock == PuzzleType.DIAL_LOCK) Need.Kind.DIAL_CLUE else Need.Kind.CLUE
            ChainPlan(
                lockRoom = room,
                clueRoom = if (room == remote) rng.nextInt(room) else room,
                lock = lock,
                supports = supports(clueKind, lengths[room]),
            )
        }
    }

    private fun supports(kind: Need.Kind, length: Int): List<PuzzleType> {
        if (length == 0) return emptyList()
        val options = weights.filterKeys { canContinue(it, kind, length) }
        if (options.isEmpty()) error("No puzzle supplies $kind with $length left")
        val type = rng.pickWeighted(options)
        val next = SupportPuzzle.byType.getValue(type).needs ?: return listOf(type)
        return listOf(type) + supports(next, length - 1)
    }

    /**
     * True if [type] can supply [kind] and exactly [length] puzzles, counting it, can follow from there.
     *
     * No puzzle supplies what it needs itself, so the same type never comes twice in a row.
     */
    private fun canContinue(type: PuzzleType, kind: Need.Kind, length: Int): Boolean {
        val puzzle = SupportPuzzle.byType.getValue(type)
        if (kind !in puzzle.supplies) return false
        if (length == 1) return true
        val next = puzzle.needs ?: return false
        return weights.keys.any { canContinue(it, next, length - 1) }
    }

    private companion object {
        val weights = mapOf(
            PuzzleType.HIDDEN_ITEM to 2,
            PuzzleType.LOCKED_CONTAINER to 3,
            PuzzleType.COMBINE_ITEMS to 3,
            PuzzleType.REVEALER to 3,
            PuzzleType.CAESAR_NOTE to 4,
        )
    }
}
