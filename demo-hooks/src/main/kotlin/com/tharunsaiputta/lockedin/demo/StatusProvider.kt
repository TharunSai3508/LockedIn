package com.tharunsaiputta.lockedin.demo

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.Bundle
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json

/**
 * Answers `content query --uri content://<package>.demo/status` with one row that holds a [StatusReport] as JSON.
 *
 * On devices whose shell can't call functions it also offers [OwnFunctions]:
 * - `content call --uri content://<package>.demo --method list`
 * - `content call --uri content://<package>.demo --method execute --arg '{"function":"<id>","parameters":{…}}'`
 */
class StatusProvider : ContentProvider() {
    override fun onCreate(): Boolean = true

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?,
    ): Cursor? {
        if (uri.path != "/status") return null
        hooks().connection().onCommand()
        // Queries and calls from other processes come in on a background thread.
        val report = runBlocking { reportOf(hooks().gameControl().loadedStatus()) }
        return MatrixCursor(arrayOf("json")).apply { addRow(arrayOf(Json.encodeToString(report))) }
    }

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle? {
        hooks().connection().onCommand()
        val functions = hooks().ownFunctions()
        val answer = runBlocking {
            when (method) {
                "list" -> functions.list()
                "execute" -> functions.execute(arg.orEmpty())
                else -> null
            }
        } ?: return null
        return Bundle().apply { putString("json", answer.toString()) }
    }

    /** Asked for late, because a provider can exist before the app has started. */
    private fun hooks(): DemoEntryPoint =
        EntryPointAccessors.fromApplication(checkNotNull(context).applicationContext, DemoEntryPoint::class.java)

    override fun getType(uri: Uri): String? = null

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
}
