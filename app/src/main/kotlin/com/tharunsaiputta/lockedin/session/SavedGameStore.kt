package com.tharunsaiputta.lockedin.session

import android.content.Context
import android.util.AtomicFile
import android.util.Log
import com.tharunsaiputta.lockedin.core.game.GameMode
import com.tharunsaiputta.lockedin.core.game.GameSetup
import com.tharunsaiputta.lockedin.core.game.GameTimer
import com.tharunsaiputta.lockedin.core.game.Player
import com.tharunsaiputta.lockedin.core.trace.TraceEvent
import com.tharunsaiputta.lockedin.game.escape.model.EscapeState
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.IOException
import javax.inject.Inject
import kotlinx.serialization.SerializationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class SavedGame(
    val setup: GameSetup,
    /** Tells whether [setup] still builds the same game after an app update. */
    val fingerprint: Int,
    /** The progress of each side. Only a race has both. */
    val states: Map<Player, EscapeState>,
    val mode: GameMode,
    val timer: GameTimer,
    /** True for a race that hasn't begun. */
    val isWaiting: Boolean,
    val runFile: String?,
    val events: Map<Player, List<TraceEvent>>,
)

/** Keeps the current game on disk, because Android can close the app between two calls. */
class SavedGameStore @Inject constructor(@ApplicationContext context: Context) {
    private val file = AtomicFile(File(context.filesDir, "current_game.json"))

    /** Returns null if there is no saved game or it can't be read. */
    fun load(): SavedGame? {
        if (!file.baseFile.exists()) return null
        return try {
            Json.decodeFromString<SavedGame>(file.readFully().decodeToString())
        } catch (e: IOException) {
            discard(e)
        } catch (e: SerializationException) {
            discard(e)
        } catch (e: IllegalArgumentException) {
            discard(e)
        }
    }

    /** A failure is only logged: the game goes on, and the next call saves again. */
    fun save(game: SavedGame) {
        try {
            val stream = file.startWrite()
            try {
                stream.write(Json.encodeToString(game).encodeToByteArray())
                file.finishWrite(stream)
            } catch (e: IOException) {
                file.failWrite(stream)
                throw e
            }
        } catch (e: IOException) {
            Log.w(TAG, "Couldn't save the game", e)
        }
    }

    fun delete() = file.delete()

    private fun discard(reason: Exception): SavedGame? {
        Log.w(TAG, "Dropping a saved game that can't be read", reason)
        delete()
        return null
    }

    private companion object {
        const val TAG = "SavedGameStore"
    }
}
