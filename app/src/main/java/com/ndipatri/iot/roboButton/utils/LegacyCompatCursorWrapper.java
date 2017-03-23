package com.ndipatri.iot.roboButton.utils;

/**
 * Thanks to https://github.com/commonsguy
 */

import android.database.Cursor;
import android.database.CursorWrapper;
import android.net.Uri;

import java.util.Arrays;

public class LegacyCompatCursorWrapper extends CursorWrapper {
    private final int fakeDataColumn;
    private final int fakeMimeTypeColumn;
    private final String mimeType;
    private final Uri uriForDataColumn;

    public LegacyCompatCursorWrapper(Cursor cursor) {
        this(cursor, (String)null);
    }

    public LegacyCompatCursorWrapper(Cursor cursor, String mimeType) {
        this(cursor, mimeType, (Uri)null);
    }

    public LegacyCompatCursorWrapper(Cursor cursor, String mimeType, Uri uriForDataColumn) {
        super(cursor);
        this.uriForDataColumn = uriForDataColumn;
        if(cursor.getColumnIndex("_data") >= 0) {
            this.fakeDataColumn = -1;
        } else {
            this.fakeDataColumn = cursor.getColumnCount();
        }

        if(cursor.getColumnIndex("mime_type") >= 0) {
            this.fakeMimeTypeColumn = -1;
        } else if(this.fakeDataColumn == -1) {
            this.fakeMimeTypeColumn = cursor.getColumnCount();
        } else {
            this.fakeMimeTypeColumn = this.fakeDataColumn + 1;
        }

        this.mimeType = mimeType;
    }

    public int getColumnCount() {
        int count = super.getColumnCount();
        if(!this.cursorHasDataColumn()) {
            ++count;
        }

        if(!this.cursorHasMimeTypeColumn()) {
            ++count;
        }

        return count;
    }

    public int getColumnIndex(String columnName) {
        return !this.cursorHasDataColumn() && "_data".equalsIgnoreCase(columnName)?this.fakeDataColumn:(!this.cursorHasMimeTypeColumn() && "mime_type".equalsIgnoreCase(columnName)?this.fakeMimeTypeColumn:super.getColumnIndex(columnName));
    }

    public String getColumnName(int columnIndex) {
        return columnIndex == this.fakeDataColumn?"_data":(columnIndex == this.fakeMimeTypeColumn?"mime_type":super.getColumnName(columnIndex));
    }

    public String[] getColumnNames() {
        if(this.cursorHasDataColumn() && this.cursorHasMimeTypeColumn()) {
            return super.getColumnNames();
        } else {
            String[] orig = super.getColumnNames();
            String[] result = (String[]) Arrays.copyOf(orig, this.getColumnCount());
            if(!this.cursorHasDataColumn()) {
                result[this.fakeDataColumn] = "_data";
            }

            if(!this.cursorHasMimeTypeColumn()) {
                result[this.fakeMimeTypeColumn] = "mime_type";
            }

            return result;
        }
    }

    public String getString(int columnIndex) {
        return !this.cursorHasDataColumn() && columnIndex == this.fakeDataColumn?(this.uriForDataColumn != null?this.uriForDataColumn.toString():null):(!this.cursorHasMimeTypeColumn() && columnIndex == this.fakeMimeTypeColumn?this.mimeType:super.getString(columnIndex));
    }

    public int getType(int columnIndex) {
        return !this.cursorHasDataColumn() && columnIndex == this.fakeDataColumn?3:(!this.cursorHasMimeTypeColumn() && columnIndex == this.fakeMimeTypeColumn?3:super.getType(columnIndex));
    }

    private boolean cursorHasDataColumn() {
        return this.fakeDataColumn == -1;
    }

    private boolean cursorHasMimeTypeColumn() {
        return this.fakeMimeTypeColumn == -1;
    }
}
