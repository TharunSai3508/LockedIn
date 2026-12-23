package com.tharunsaiputta.lockedin.game.rng

/**
 * The only source of randomness in the game (SplitMix64).
 *
 * It is written out here because the algorithm behind kotlin.random.Random may change between Kotlin versions, which
 * would change every game. Never change what this class returns for a given seed.
 */
class SeededRng(seed: Long) {
    private var state = seed

    /** Mixes several values into one seed, for example a seed code, a venue and a difficulty. */
    constructor(vararg parts: Any) : this(hash(parts.joinToString("|")))

    fun nextLong(): Long {
        state += -0x61c8864680b583ebL
        var z = state
        z = (z xor (z ushr 30)) * -0x40a7b892e31b1a47L
        z = (z xor (z ushr 27)) * -0x6b2fb644ecceee15L
        return z xor (z ushr 31)
    }

    /** A number from 0 until [bound]. */
    fun nextInt(bound: Int): Int {
        require(bound > 0) { "Bound must be positive: $bound" }
        return (nextLong() ushr 1).rem(bound).toInt()
    }

    fun nextInt(range: IntRange): Int = range.first + nextInt(range.last - range.first + 1)

    fun <T> pick(from: List<T>): T = from[nextInt(from.size)]

    /** Picks one entry, where an entry with weight 2 is twice as likely as one with weight 1. */
    fun <T> pickWeighted(weights: Map<T, Int>): T {
        var remaining = nextInt(weights.values.sum())
        for ((value, weight) in weights) {
            remaining -= weight
            if (remaining < 0) return value
        }
        error("Weights must be positive: $weights")
    }

    fun <T> shuffled(from: List<T>): List<T> {
        val result = from.toMutableList()
        for (i in result.lastIndex downTo 1) {
            val j = nextInt(i + 1)
            result[i] = result[j].also { result[j] = result[i] }
        }
        return result
    }

    /** Picks [count] different entries, in random order. */
    fun <T> sample(from: List<T>, count: Int): List<T> {
        require(count <= from.size) { "Can't pick $count from ${from.size}" }
        return shuffled(from).take(count)
    }

    private companion object {
        /** FNV-1a, 64 bit. */
        fun hash(text: String): Long = text.encodeToByteArray().fold(-0x340d631b7bdddcdbL) { hash, byte ->
            (hash xor (byte.toLong() and 0xff)) * 0x100000001b3L
        }
    }
}
