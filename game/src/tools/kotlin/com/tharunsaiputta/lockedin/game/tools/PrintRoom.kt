package com.tharunsaiputta.lockedin.game.tools

import com.tharunsaiputta.lockedin.game.escape.engine.EscapeEngine
import com.tharunsaiputta.lockedin.game.escape.gen.Difficulty
import com.tharunsaiputta.lockedin.game.escape.gen.EscapeGenerator
import com.tharunsaiputta.lockedin.game.escape.gen.SeedCode
import com.tharunsaiputta.lockedin.game.escape.venue.Venues
import kotlin.system.exitProcess

/** Prints a generated game and plays its solution. Usage: seed venue difficulty, e.g. 4F2A lab medium. */
fun main(args: Array<String>) {
    val seed = args.getOrNull(0)?.let(SeedCode::parse)
    val venue = args.getOrNull(1)?.lowercase()?.takeIf { it in Venues.ids }
    val difficulty = Difficulty.entries.firstOrNull { it.name.equals(args.getOrNull(2), ignoreCase = true) }
    if (seed == null || venue == null || difficulty == null) {
        System.err.println("Usage: <seed> <${Venues.ids.joinToString("|")}> <easy|medium|hard>, e.g. 4F2A lab medium")
        exitProcess(1)
    }

    val generated = EscapeGenerator().generate(seed, venue, difficulty)
    val game = generated.game
    println("${game.venue} $seed ${difficulty.name.lowercase()}")
    println("Puzzles: ${generated.puzzles.joinToString(" > ") { it.type.name.lowercase().replace('_', ' ') }}")
    for (room in game.rooms) {
        println("\n== ${room.name} ==\n${room.description}")
        room.objects.forEach { println("  ${it.name}: ${it.description}") }
        room.looseItems.map(game::item).forEach { println("  [item] ${it.name}: ${it.description}") }
    }

    println("\n== Solution ==")
    val engine = EscapeEngine(game)
    generated.solution.moves.forEachIndexed { index, move ->
        println("${(index + 1).toString().padStart(2)}. $move\n      ${move.play(engine)}")
    }

    println("\n== Hints ==")
    game.hints.forEach { step -> println("- " + step.levels.joinToString(" | ")) }
}
