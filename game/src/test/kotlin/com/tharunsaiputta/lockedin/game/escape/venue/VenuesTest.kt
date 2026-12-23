package com.tharunsaiputta.lockedin.game.escape.venue

import com.tharunsaiputta.lockedin.game.escape.model.normaliseName
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class VenuesTest {
    private val venues = Venues.ids.map(Venues::get)

    @Test
    fun `all three venues load`() {
        assertEquals(listOf("lab", "manor", "spaceship"), venues.map { it.id })
        assertFailsWith<IllegalArgumentException> { Venues.get("castle") }
    }

    @Test
    fun `names are unique within a venue`() {
        for (venue in venues) {
            val items = (venue.keys + venue.tools).flatMap { item -> listOf(item) + item.parts?.let { listOf(it.first, it.second) }.orEmpty() } + venue.notes + venue.codedNotes
            val fixed = items.map { it.name } + (venue.clocks + venue.dials + venue.terminal + venue.hatch).map { it.name } + "keypad"
            for (room in venue.rooms) assertNoRepeats(venue.id, fixed + room.nouns.map { it.name })
            assertNoRepeats(venue.id, venue.rooms.flatMap { listOf(it.name) + it.synonyms })
        }
    }

    @Test
    fun `sentences are complete`() {
        for (venue in venues) {
            val texts = venue.rooms.flatMap { room -> room.nouns.map { it.description } + room.description } +
                venue.riddles.flatMap { it.hints + it.question } + venue.tools.flatMap { listOf(it.trace, it.reveal) }
            texts.forEach { assertTrue(it.first().isUpperCase() && it.last() in ".?!", "${venue.id}: $it") }
        }
    }

    @Test
    fun `riddle answers aren't given away by their question or hints`() {
        for (riddle in venues.flatMap { it.riddles }) {
            val words = (riddle.hints + riddle.question).flatMap { it.lowercase().split(Regex("[^a-z]+")) }
            assertTrue(normaliseName(riddle.answers.first()) !in words, riddle.question)
        }
    }

    private fun assertNoRepeats(venue: String, names: List<String>) {
        val repeated = names.map(::normaliseName).groupingBy { it }.eachCount().filterValues { it > 1 }.keys
        assertEquals(emptySet(), repeated, venue)
    }
}
