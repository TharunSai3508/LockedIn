package com.tharunsaiputta.lockedin.game.rng

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class SeededRngTest {
    @Test
    fun `matches the published SplitMix64 values`() {
        // Reference output for seed 1234567. If this changes, every seed gives a different game.
        val rng = SeededRng(1234567L)
        val expected = listOf("6457827717110365317", "3203168211198807973", "9817491932198370423", "4593380528125082431", "16408922859458223821")
        assertEquals(expected, List(5) { rng.nextLong().toULong().toString() })
    }

    @Test
    fun `mixed seeds never change`() {
        assertEquals(SeededRng("lab", "EASY", 1, 0).nextLong(), SeededRng("lab", "EASY", 1, 0).nextLong())
        val neighbours = listOf(
            SeededRng("lab", "EASY", 1, 0), SeededRng("lab", "EASY", 2, 0), SeededRng("lab", "HARD", 1, 0), SeededRng("lab", "EASY", 1, 1),
        ).map { it.nextLong() }
        assertEquals(4, neighbours.toSet().size)
    }

    @Test
    fun `numbers stay in range and are spread evenly`() {
        val rng = SeededRng(7L)
        val counts = List(60_000) { rng.nextInt(1..6) }.groupingBy { it }.eachCount()
        assertEquals((1..6).toSet(), counts.keys)
        assertTrue(counts.values.all { it in 9_500..10_500 }, counts.toString())
    }

    @Test
    fun `shuffling keeps every entry and samples don't repeat`() {
        val rng = SeededRng(7L)
        val entries = (1..20).toList()
        val shuffled = rng.shuffled(entries)
        assertNotEquals(entries, shuffled)
        assertEquals(entries, shuffled.sorted())
        assertEquals(5, rng.sample(entries, 5).toSet().size)
    }

    @Test
    fun `weights are respected`() {
        val rng = SeededRng(7L)
        val counts = List(40_000) { rng.pickWeighted(mapOf("a" to 3, "b" to 1)) }.groupingBy { it }.eachCount()
        assertTrue(counts.getValue("a") in 29_300..30_700, counts.toString())
    }
}
