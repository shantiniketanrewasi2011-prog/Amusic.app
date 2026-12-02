package com.example.player

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri

/**
 * Stub ContentProvider for the "androidx.car.app.connection" authority.
 *
 * Media3 session queries this authority via AndroidAutoConnectionStateObserver to
 * detect if the app is connected to Android Auto. In environments without the
 * Android Auto companion app (e.g. standard emulators/devices), Android's ActivityThread
 * would otherwise log "Failed to find provider info for androidx.car.app.connection".
 *
 * This provider safely returns a cursor with CarConnectionState = 0 (Not connected).
 */
class StubCarConnectionProvider : ContentProvider() {

    override fun onCreate(): Boolean = true

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?
    ): Cursor {
        val cursor = MatrixCursor(arrayOf("CarConnectionState", "CarConnectionType"))
        cursor.addRow(arrayOf(0, 0))
        return cursor
    }

    override fun getType(uri: Uri): String = "vnd.android.cursor.item/CarConnectionState"

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0

    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<out String>?
    ): Int = 0
}
