package com.tharunsaiputta.lockedin.session

import android.content.Context
import com.tharunsaiputta.lockedin.core.run.RunExporter
import com.tharunsaiputta.lockedin.core.run.RunRecord
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

/** Writes each run as JSON to the app's own files. */
class FileRunExporter @Inject constructor(@ApplicationContext context: Context) : RunExporter {
    private val directory = File(context.filesDir, "runs")

    override suspend fun export(run: RunRecord): String = withContext(Dispatchers.IO) {
        directory.mkdirs()
        val name = "run-${run.startedAtMillis}.json"
        File(directory, name).writeText(json.encodeToString(run))
        name
    }

    private companion object {
        val json = Json { prettyPrint = true }
    }
}
