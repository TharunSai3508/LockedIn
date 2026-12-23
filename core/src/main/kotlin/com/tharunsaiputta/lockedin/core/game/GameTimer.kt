package com.tharunsaiputta.lockedin.core.game

import kotlinx.serialization.Serializable

/** Measures playing time by the clock, so it carries on when the app's process restarts. Pauses don't count. */
@Serializable
data class GameTimer(
    val startedAtMillis: Long,
    val pauses: List<Pause> = emptyList(),
    val stoppedAtMillis: Long? = null,
) {
    @Serializable
    data class Pause(val fromMillis: Long, /** Null while the pause lasts. */ val toMillis: Long? = null)

    val isPaused: Boolean get() = pauses.lastOrNull()?.let { it.toMillis == null } ?: false

    fun pause(timeMillis: Long): GameTimer = if (isPaused) this else copy(pauses = pauses + Pause(timeMillis))

    fun resume(timeMillis: Long): GameTimer =
        if (isPaused) copy(pauses = pauses.dropLast(1) + pauses.last().copy(toMillis = timeMillis)) else this

    fun stop(timeMillis: Long): GameTimer = resume(timeMillis).copy(stoppedAtMillis = timeMillis)

    /** The playing time up to [timeMillis]. */
    fun elapsedAt(timeMillis: Long): Long {
        val end = minOf(timeMillis, stoppedAtMillis ?: timeMillis)
        val paused = pauses.sumOf { (minOf(it.toMillis ?: end, end) - it.fromMillis).coerceAtLeast(0) }
        return (end - startedAtMillis - paused).coerceAtLeast(0)
    }
}
