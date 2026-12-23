package com.tharunsaiputta.lockedin.session

import android.content.Context
import android.util.Log
import com.tharunsaiputta.lockedin.core.run.RunExporter
import com.tharunsaiputta.lockedin.core.run.RunRecord
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

data class StoredRun(val file: String, val run: RunRecord)

/** Keeps each run as a JSON file among the app's own files. */
class RunHistory @Inject constructor(@ApplicationContext context: Context) : RunExporter {
    private val directory = File(context.filesDir, "runs")

    override suspend fun export(run: RunRecord): String = withContext(Dispatchers.IO) {
        directory.mkdirs()
        val name = "run-${run.startedAtMillis}.json"
        File(directory, name).writeText(json.encodeToString(run))
        name
    }

    /** Every run that can be read, newest first. */
    suspend fun all(): List<StoredRun> = withContext(Dispatchers.IO) {
        directory.list().orEmpty().mapNotNull(::read).sortedByDescending { it.run.startedAtMillis }
    }

    /** Returns null if there is no such run or it can't be read. */
    suspend fun find(file: String): StoredRun? = withContext(Dispatchers.IO) { read(file) }

    private fun read(file: String): StoredRun? = try {
        StoredRun(file, json.decodeFromString(File(directory, file).readText()))
    } catch (e: IOException) {
        skip(file, e)
    } catch (e: IllegalArgumentException) { // Includes broken JSON.
        skip(file, e)
    }

    private fun skip(file: String, reason: Exception): StoredRun? {
        Log.w(TAG, "Can't read $file", reason)
        return null
    }

    private companion object {
        const val TAG = "RunHistory"
        val json = Json { prettyPrint = true }
    }
}
