package com.tharunsaiputta.lockedin.game.escape.venue

import kotlinx.serialization.json.Json

/** The venues that come with the game. Each is read once, when it is first needed. */
object Venues {
    val ids: List<String> = listOf("lab", "manor", "spaceship")

    private val loaded = ids.associateWith { id -> lazy { load(id) } }

    fun get(id: String): Venue = requireNotNull(loaded[id]) { "Unknown venue: $id" }.value

    private fun load(id: String): Venue {
        val path = "/venues/escape/$id.json"
        val stream = checkNotNull(Venues::class.java.getResourceAsStream(path)) { "Missing resource: $path" }
        return Json.decodeFromString<Venue>(stream.use { it.readBytes().decodeToString() })
    }
}
