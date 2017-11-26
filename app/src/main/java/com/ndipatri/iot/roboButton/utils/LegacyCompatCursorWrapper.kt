package com.ndipatri.iot.roboButton.utils

/**
 * Thanks to https://github.com/commonsguy
 */

import android.database.Cursor
import android.database.CursorWrapper
import android.net.Uri

import java.util.Arrays

class LegacyCompatCursorWrapper @JvmOverloads constructor(cursor: Cursor, private val mimeType: String? = null, private val uriForDataColumn: Uri? = null) : CursorWrapper(cursor) {
    private val fakeDataColumn: Int
    private val fakeMimeTypeColumn: Int

    init {
        if (cursor.getColumnIndex("_data") >= 0) {
            this.fakeDataColumn = -1
        } else {
            this.fakeDataColumn = cursor.columnCount
        }

        if (cursor.getColumnIndex("mime_type") >= 0) {
            this.fakeMimeTypeColumn = -1
        } else if (this.fakeDataColumn == -1) {
            this.fakeMimeTypeColumn = cursor.columnCount
        } else {
            this.fakeMimeTypeColumn = this.fakeDataColumn + 1
        }
    }

    override fun getColumnCount(): Int {
        var count = super.getColumnCount()
        if (!this.cursorHasDataColumn()) {
            ++count
        }

        if (!this.cursorHasMimeTypeColumn()) {
            ++count
        }

        return count
    }

    override fun getColumnIndex(columnName: String): Int {
        return if (!this.cursorHasDataColumn() && "_data".equals(columnName, ignoreCase = true)) this.fakeDataColumn else if (!this.cursorHasMimeTypeColumn() && "mime_type".equals(columnName, ignoreCase = true)) this.fakeMimeTypeColumn else super.getColumnIndex(columnName)
    }

    override fun getColumnName(columnIndex: Int): String {
        return if (columnIndex == this.fakeDataColumn) "_data" else if (columnIndex == this.fakeMimeTypeColumn) "mime_type" else super.getColumnName(columnIndex)
    }

    override fun getColumnNames(): Array<String> {
        if (this.cursorHasDataColumn() && this.cursorHasMimeTypeColumn()) {
            return super.getColumnNames()
        } else {
            val orig = super.getColumnNames()
            val result = Arrays.copyOf(orig, this.columnCount) as Array<String>
            if (!this.cursorHasDataColumn()) {
                result[this.fakeDataColumn] = "_data"
            }

            if (!this.cursorHasMimeTypeColumn()) {
                result[this.fakeMimeTypeColumn] = "mime_type"
            }

            return result
        }
    }

    override fun getString(columnIndex: Int): String? {
        return if (!this.cursorHasDataColumn() && columnIndex == this.fakeDataColumn) if (this.uriForDataColumn != null) this.uriForDataColumn.toString() else null else if (!this.cursorHasMimeTypeColumn() && columnIndex == this.fakeMimeTypeColumn) this.mimeType else super.getString(columnIndex)
    }

    override fun getType(columnIndex: Int): Int {
        return if (!this.cursorHasDataColumn() && columnIndex == this.fakeDataColumn) 3 else if (!this.cursorHasMimeTypeColumn() && columnIndex == this.fakeMimeTypeColumn) 3 else super.getType(columnIndex)
    }

    private fun cursorHasDataColumn(): Boolean {
        return this.fakeDataColumn == -1
    }

    private fun cursorHasMimeTypeColumn(): Boolean {
        return this.fakeMimeTypeColumn == -1
    }
}
