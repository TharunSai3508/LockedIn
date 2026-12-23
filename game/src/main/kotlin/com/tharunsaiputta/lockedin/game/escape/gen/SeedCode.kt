package com.tharunsaiputta.lockedin.game.escape.gen

import kotlinx.serialization.Serializable

/** The seed of a game, shown to players as four hex characters like #4F2A. */
@Serializable
@JvmInline
value class SeedCode(val value: Int) {
    init {
        require(value in 0..MAX) { "Seed out of range: $value" }
    }

    override fun toString(): String = "#" + value.toString(16).uppercase().padStart(LENGTH, '0')

    companion object {
        const val MAX = 0xFFFF
        private const val LENGTH = 4

        /** Reads a typed seed such as "4f2a" or "#4F2A". Returns null if it isn't one. */
        fun parse(text: String): SeedCode? {
            val digits = text.trim().removePrefix("#")
            val isHex = digits.length == LENGTH && digits.all { it in '0'..'9' || it.lowercaseChar() in 'a'..'f' }
            return if (isHex) SeedCode(digits.toInt(16)) else null
        }
    }
}
