package com.ndipatri.iot.roboButton.utils

/**
 * Thanks to https://github.com/commonsguy
 */

import android.database.Cursor
import android.net.Uri
import android.support.v4.content.FileProvider

class LegacyCompatFileProvider : FileProvider() {
    override fun query(uri: Uri, projection: Array<String>?, selection: String?, selectionArgs: Array<String>?, sortOrder: String?): Cursor? {
        return LegacyCompatCursorWrapper(super.query(uri, projection, selection, selectionArgs, sortOrder)!!)
    }
}
