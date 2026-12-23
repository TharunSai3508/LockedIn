package com.tharunsaiputta.lockedin.demo

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json

/** Answers `content query --uri content://<package>.demo/status` with one row that holds a [StatusReport] as JSON. */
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
        val context = checkNotNull(context).applicationContext
        val control = EntryPointAccessors.fromApplication(context, DemoEntryPoint::class.java).gameControl()
        // Queries from other processes come in on a background thread.
        val report = runBlocking { reportOf(control.loadedStatus()) }
        return MatrixCursor(arrayOf("json")).apply { addRow(arrayOf(Json.encodeToString(report))) }
    }

    override fun getType(uri: Uri): String? = null

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
}
