package com.rich.chester_app.backend

import java.io.File
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

class ReservationException(message: String) : RuntimeException(message)

class SQLiteSendGuard(
    private val databaseFile: File,
    private val maxPerDay: Int,
    private val maxPerMinute: Int,
) {
    init {
        if (maxPerDay < 1 || maxPerMinute < 1) {
            throw IllegalArgumentException("Email rate limits must be positive.")
        }
    }

    fun ensureSchema() {
        val database = connect()
        database.use { database ->
            database.execSQL(
                """
                    CREATE TABLE IF NOT EXISTS send_attempts (
                        job_id TEXT PRIMARY KEY,
                        attempted_at TEXT NOT NULL,
                        status TEXT NOT NULL CHECK (status IN ('reserved', 'sent', 'failed'))
                    )
                    """.trimIndent(),
            )
        }
    }

    private fun connect() = BackendDatabase.open(
        databaseFile,
        timeoutSeconds = 10,
        foreignKeys = false,
    )

    fun reserve(jobId: String) {
        val now = Instant.now().atOffset(ZoneOffset.UTC)
        val nowText = FORMAT.format(now)
        val dayStart = now.toLocalDate().atStartOfDay().atOffset(ZoneOffset.UTC)
        val minuteStart = now.minusSeconds(60)
        val dayStartText = FORMAT.format(dayStart)
        val minuteStartText = FORMAT.format(minuteStart)
        val database = connect()
        database.use { database ->
            database.execSQL(
                """
                    CREATE TABLE IF NOT EXISTS send_attempts (
                        job_id TEXT PRIMARY KEY,
                        attempted_at TEXT NOT NULL,
                        status TEXT NOT NULL CHECK (status IN ('reserved', 'sent', 'failed'))
                    )
                    """.trimIndent(),
            )
            BackendDatabase.transaction(database) {
                val existing = database.rawQuery(
                    "SELECT status FROM send_attempts WHERE job_id = ?",
                    arrayOf(jobId),
                ).use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                }
                if (existing != null) {
                    throw ReservationException(
                        "Vacancy $jobId already has a recorded attempt " +
                                "($existing); it will not be sent again automatically.",
                    )
                }
                val dayCount = countSince(database, dayStartText)
                val minuteCount = countSince(database, minuteStartText)
                if (dayCount >= maxPerDay) {
                    throw ReservationException("The daily email limit has been reached.")
                }
                if (minuteCount >= maxPerMinute) {
                    throw ReservationException("The per-minute email limit has been reached.")
                }
                database.execSQL(
                    "INSERT INTO send_attempts (job_id, attempted_at, status) VALUES (?, ?, 'reserved')",
                    arrayOf(jobId, nowText),
                )
            }
        }
    }

    private fun countSince(database: android.database.sqlite.SQLiteDatabase, start: String): Int {
        database.rawQuery(
            "SELECT COUNT(*) FROM send_attempts WHERE attempted_at >= ?",
            arrayOf(start),
        ).use { cursor ->
            return if (cursor.moveToFirst()) cursor.getInt(0) else 0
        }
    }

    fun complete(jobId: String, sent: Boolean) {
        val status = if (sent) "sent" else "failed"
        val database = connect()
        database.use { database ->
            database.execSQL(
                """
                    CREATE TABLE IF NOT EXISTS send_attempts (
                        job_id TEXT PRIMARY KEY,
                        attempted_at TEXT NOT NULL,
                        status TEXT NOT NULL CHECK (status IN ('reserved', 'sent', 'failed'))
                    )
                    """.trimIndent(),
            )
            val changed = BackendDatabase.executeUpdate(
                database,
                "UPDATE send_attempts SET status = ? WHERE job_id = ? AND status = 'reserved'",
                arrayOf(status, jobId),
            )
            if (changed != 1) {
                throw ReservationException("Could not update the status of attempt $jobId.")
            }
        }
    }

    fun clear() {
        ensureSchema()
        val database = connect()
        database.use { database ->
            database.execSQL("DELETE FROM send_attempts")
            try {
                database.rawQuery("PRAGMA wal_checkpoint(TRUNCATE)", null).use {
                    it.moveToFirst()
                }
                database.execSQL("VACUUM")
            } catch (_: Exception) {
                // Compaction is best-effort after the logical delete succeeds.
            }
        }
    }

    fun statuses(): Map<String, String> {
        val database = connect()
        database.use { database ->
            database.execSQL(
                """
                    CREATE TABLE IF NOT EXISTS send_attempts (
                        job_id TEXT PRIMARY KEY,
                        attempted_at TEXT NOT NULL,
                        status TEXT NOT NULL CHECK (status IN ('reserved', 'sent', 'failed'))
                    )
                    """.trimIndent(),
            )
            val statuses = mutableMapOf<String, String>()
            database.rawQuery(
                "SELECT job_id, status FROM send_attempts",
                null,
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    statuses[cursor.getString(0)] = cursor.getString(1)
                }
            }
            return statuses
        }
    }

    companion object {
        private val FORMAT: DateTimeFormatter =
            DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss'+00:00'")
    }
}
