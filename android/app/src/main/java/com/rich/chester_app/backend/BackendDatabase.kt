package com.rich.chester_app.backend

import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import java.io.File

object BackendDatabase {
    fun open(
        file: File,
        timeoutSeconds: Int = 15,
        foreignKeys: Boolean = false,
        wal: Boolean = true,
    ): SQLiteDatabase {
        file.parentFile?.mkdirs()
        val database = SQLiteDatabase.openOrCreateDatabase(file, null)
        database.rawQuery("PRAGMA busy_timeout = ${timeoutSeconds * 1000}", null).use {
            it.moveToFirst()
        }
        if (foreignKeys) {
            database.rawQuery("PRAGMA foreign_keys = ON", null).use { it.moveToFirst() }
        }
        if (wal) {
            database.enableWriteAheadLogging()
        }
        return database
    }

    fun executeStatements(database: SQLiteDatabase, statements: List<String>) {
        statements.forEach { statement ->
            if (statement.isNotBlank()) database.execSQL(statement.trim())
        }
    }

    fun <T> transaction(database: SQLiteDatabase, block: () -> T): T {
        database.beginTransaction()
        try {
            val result = block()
            database.setTransactionSuccessful()
            return result
        } finally {
            database.endTransaction()
        }
    }

    /**
     * Executes a single write statement and returns the number of affected rows.
     * Reads `executeUpdateDelete` directly instead of `SELECT changes()` because
     * the latter can run on a different pooled connection where the count is 0.
     */
    fun executeUpdate(
        database: SQLiteDatabase,
        sql: String,
        args: Array<out Any?> = emptyArray(),
    ): Int {
        val statement = database.compileStatement(sql)
        statement.use { statement ->
            args.forEachIndexed { index, value ->
                val position = index + 1
                when (value) {
                    null -> statement.bindNull(position)
                    is String -> statement.bindString(position, value)
                    is Int -> statement.bindLong(position, value.toLong())
                    is Long -> statement.bindLong(position, value)
                    is Double -> statement.bindDouble(position, value)
                    is Float -> statement.bindDouble(position, value.toDouble())
                    is Boolean -> statement.bindLong(position, if (value) 1L else 0L)
                    else -> statement.bindString(position, value.toString())
                }
            }
            return statement.executeUpdateDelete()
        }
    }

    fun tableColumns(database: SQLiteDatabase, table: String): Set<String> {
        val columns = mutableSetOf<String>()
        database.rawQuery("PRAGMA table_info($table)", null).use { cursor ->
            while (cursor.moveToNext()) {
                val nameIndex = cursor.getColumnIndex("name")
                if (nameIndex >= 0) columns.add(cursor.getString(nameIndex))
            }
        }
        return columns
    }

    fun tableExists(database: SQLiteDatabase, table: String): Boolean {
        database.rawQuery(
            "SELECT 1 FROM sqlite_master WHERE type = 'table' AND name = ?",
            arrayOf(table),
        ).use { cursor -> return cursor.moveToFirst() }
    }
}

fun Cursor.stringOrNull(column: String): String? {
    val index = getColumnIndex(column)
    if (index < 0 || isNull(index)) return null
    return getString(index)
}

fun Cursor.intOrZero(column: String): Int {
    val index = getColumnIndex(column)
    return if (index < 0 || isNull(index)) 0 else getInt(index)
}

fun Cursor.intOrNull(column: String): Int? {
    val index = getColumnIndex(column)
    return if (index < 0 || isNull(index)) null else getInt(index)
}

fun Cursor.doubleOrNull(column: String): Double? {
    val index = getColumnIndex(column)
    return if (index < 0 || isNull(index)) null else getDouble(index)
}

fun Cursor.bool(column: String): Boolean = intOrZero(column) != 0
