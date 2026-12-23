package androidx.core.database

import android.database.Cursor

fun Cursor.getStringOrNull(index: Int): String? = if (isNull(index)) null else getString(index)
