package com.rich.chester_app.backend

import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import com.rich.chester_app.data.CustomSearch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

data class JobRef(
    val jobId: String,
    val matchScore: Int,
    val role: String,
)

data class CustomSearchRunRecord(
    val id: String,
    val searchId: String,
    val startedAt: String,
    val finishedAt: String,
    val status: String,
    val resultCount: Int,
    val newCount: Int,
    val error: String?,
    val jobRefs: List<JobRef>,
)

class CustomSearchRepository(
    val databaseFile: File,
    val cipher: FieldCipher,
) {
    @Volatile
    private var initialized = false
    private val initLock = Any()

    fun connect(): SQLiteDatabase {
        val database = BackendDatabase.open(databaseFile, timeoutSeconds = 15, foreignKeys = true)
        BackendDatabase.executeStatements(database, SCHEMA)
        if (!initialized) {
            synchronized(initLock) {
                if (!initialized) {
                    BackendDatabase.transaction(database) {
                        EncryptionMigration.run(
                            database,
                            "encrypt_custom_searches_v1",
                            listOf(
                                EncryptedTableSpec(
                                    "custom_searches",
                                    "id",
                                    EncryptedColumns.customSearch,
                                ),
                                EncryptedTableSpec(
                                    "custom_search_runs",
                                    "id",
                                    EncryptedColumns.customSearchRun,
                                ),
                            ),
                            cipher,
                        )
                    }
                    initialized = true
                }
            }
        }
        return database
    }

    fun create(search: CustomSearch): CustomSearch {
        val searchId = search.id.ifBlank { UUID.randomUUID().toString().replace("-", "") }
        val now = utcNowIso()
        val database = connect()
        database.use { database ->
            val existing = database.rawQuery(
                "SELECT id FROM custom_searches WHERE id = ?",
                arrayOf(searchId),
            ).use { cursor -> cursor.moveToFirst() }
            if (existing) return get(searchId) ?: search
            val stored = sealFields(
                mapOf(
                    "name" to search.name,
                    "query" to search.query,
                    "location" to search.location,
                    "employment_type" to search.employmentType,
                ),
                EncryptedColumns.customSearch,
                cipher,
            )
            database.execSQL(
                """
                    INSERT INTO custom_searches (
                        id, name, role, "query", workplace, location,
                        employment_type, exclude_english, max_results,
                        interval_hours, enabled, created_at, updated_at
                    ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """.trimIndent(),
                arrayOf(
                    searchId,
                    stored["name"],
                    search.role,
                    stored["query"],
                    search.workplace,
                    stored["location"],
                    stored["employment_type"],
                    if (search.excludeEnglish) 1 else 0,
                    search.maxResults,
                    search.intervalHours,
                    if (search.enabled) 1 else 0,
                    now,
                    now,
                ),
            )
        }
        return get(searchId) ?: search
    }

    fun update(searchId: String, search: CustomSearch): CustomSearch? {
        val database = connect()
        database.use { database ->
            val stored = sealFields(
                mapOf(
                    "name" to search.name,
                    "query" to search.query,
                    "location" to search.location,
                    "employment_type" to search.employmentType,
                ),
                EncryptedColumns.customSearch,
                cipher,
            )
            val changed = BackendDatabase.executeUpdate(
                database,
                """
                    UPDATE custom_searches SET
                        name = ?, role = ?, "query" = ?, workplace = ?,
                        location = ?, employment_type = ?,
                        exclude_english = ?, max_results = ?,
                        interval_hours = ?, enabled = ?, updated_at = ?
                    WHERE id = ?
                    """.trimIndent(),
                arrayOf(
                    stored["name"],
                    search.role,
                    stored["query"],
                    search.workplace,
                    stored["location"],
                    stored["employment_type"],
                    if (search.excludeEnglish) 1 else 0,
                    search.maxResults,
                    search.intervalHours,
                    if (search.enabled) 1 else 0,
                    utcNowIso(),
                    searchId,
                ),
            )
            if (changed != 1) return null
        }
        return get(searchId)
    }

    fun delete(searchId: String): Boolean {
        val database = connect()
        database.use { database ->
            val changed = BackendDatabase.executeUpdate(
                database,
                "DELETE FROM custom_searches WHERE id = ?",
                arrayOf(searchId),
            )
            return changed == 1
        }
    }

    fun get(searchId: String): CustomSearch? {
        val database = connect()
        database.use { database ->
            database.rawQuery(
                "SELECT * FROM custom_searches WHERE id = ?",
                arrayOf(searchId),
            ).use { cursor ->
                return if (cursor.moveToFirst()) rowToSearch(cursor) else null
            }
        }
    }

    fun listSearches(): List<CustomSearch> {
        val database = connect()
        database.use { database ->
            database.rawQuery(
                "SELECT * FROM custom_searches ORDER BY created_at DESC, id DESC",
                null,
            ).use { cursor ->
                return buildList {
                    while (cursor.moveToNext()) add(rowToSearch(cursor))
                }
            }
        }
    }

    private fun rowToSearch(cursor: Cursor): CustomSearch {
        fun text(column: String): String {
            val raw = cursor.stringOrNull(column)
            return if (raw.isNullOrEmpty()) "" else cipher.decrypt(raw)
        }
        return CustomSearch(
            id = cursor.stringOrNull("id").orEmpty(),
            name = text("name"),
            role = cursor.stringOrNull("role").orEmpty(),
            query = text("query"),
            workplace = cursor.stringOrNull("workplace").orEmpty(),
            location = text("location"),
            employmentType = text("employment_type"),
            excludeEnglish = cursor.bool("exclude_english"),
            maxResults = cursor.intOrZero("max_results"),
            intervalHours = cursor.intOrZero("interval_hours"),
            enabled = cursor.bool("enabled"),
            createdAt = cursor.stringOrNull("created_at").orEmpty(),
            updatedAt = cursor.stringOrNull("updated_at").orEmpty(),
            lastRunAt = cursor.stringOrNull("last_run_at").orEmpty(),
            lastStatus = cursor.stringOrNull("last_status").orEmpty(),
            lastError = cursor.stringOrNull("last_error").orEmpty(),
            lastResultCount = cursor.intOrNull("last_result_count"),
            lastNewCount = cursor.intOrNull("last_new_count"),
        )
    }

    fun recordRun(
        searchId: String,
        startedAt: String,
        finishedAt: String,
        status: String,
        resultCount: Int,
        newCount: Int,
        error: String?,
        jobRefs: List<JobRef>,
    ): CustomSearchRunRecord {
        val runId = UUID.randomUUID().toString().replace("-", "")
        val database = connect()
        database.use { database ->
            val changed = BackendDatabase.executeUpdate(
                database,
                """
                    UPDATE custom_searches SET
                        last_run_at = ?, last_status = ?, last_error = ?,
                        last_result_count = ?, last_new_count = ?
                    WHERE id = ?
                    """.trimIndent(),
                arrayOf<Any?>(
                    finishedAt,
                    status,
                    error,
                    resultCount,
                    newCount,
                    searchId,
                ),
            )
            if (changed != 1) {
                throw NoSuchElementException("Custom search '$searchId' was not found.")
            }
            val refsJson = JSONArray().apply {
                jobRefs.forEach { ref ->
                    put(
                        JSONObject()
                            .put("job_id", ref.jobId)
                            .put("match_score", ref.matchScore)
                            .put("role", ref.role),
                    )
                }
            }.toString()
            database.execSQL(
                """
                    INSERT INTO custom_search_runs (
                        id, search_id, started_at, finished_at, status,
                        result_count, new_count, error, results_json
                    ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """.trimIndent(),
                arrayOf<Any?>(
                    runId,
                    searchId,
                    startedAt,
                    finishedAt,
                    status,
                    resultCount,
                    newCount,
                    error?.let { seal(it, cipher) },
                    seal(refsJson, cipher),
                ),
            )
        }
        return CustomSearchRunRecord(
            id = runId,
            searchId = searchId,
            startedAt = startedAt,
            finishedAt = finishedAt,
            status = status,
            resultCount = resultCount,
            newCount = newCount,
            error = error,
            jobRefs = jobRefs,
        )
    }

    fun listRuns(searchId: String, limit: Int = 20): List<CustomSearchRunRecord> {
        val database = connect()
        database.use { database ->
            database.rawQuery(
                """
                    SELECT id, search_id, started_at, finished_at, status,
                           result_count, new_count, error, results_json
                    FROM custom_search_runs
                    WHERE search_id = ?
                    ORDER BY finished_at DESC, id DESC
                    LIMIT ?
                    """.trimIndent(),
                arrayOf(searchId, limit.coerceIn(1, 100).toString()),
            ).use { cursor ->
                val results = mutableListOf<CustomSearchRunRecord>()
                while (cursor.moveToNext()) {
                    val errorRaw = cursor.stringOrNull("error")
                    val refsRaw = cursor.stringOrNull("results_json").orEmpty()
                    val error = if (errorRaw.isNullOrEmpty()) errorRaw else cipher.decrypt(errorRaw)
                    val refs = parseJobRefs(
                        if (refsRaw.isEmpty()) "" else cipher.decrypt(refsRaw),
                    )
                    results.add(
                        CustomSearchRunRecord(
                            id = cursor.stringOrNull("id").orEmpty(),
                            searchId = cursor.stringOrNull("search_id").orEmpty(),
                            startedAt = cursor.stringOrNull("started_at").orEmpty(),
                            finishedAt = cursor.stringOrNull("finished_at").orEmpty(),
                            status = cursor.stringOrNull("status").orEmpty(),
                            resultCount = cursor.intOrZero("result_count"),
                            newCount = cursor.intOrZero("new_count"),
                            error = error,
                            jobRefs = refs,
                        ),
                    )
                }
                return results
            }
        }
    }

    companion object {
        private val SCHEMA = listOf(
            """
            CREATE TABLE IF NOT EXISTS custom_searches (
                id TEXT PRIMARY KEY,
                name TEXT NOT NULL,
                role TEXT NOT NULL,
                "query" TEXT NOT NULL DEFAULT '',
                workplace TEXT NOT NULL DEFAULT 'all' CHECK (
                    workplace IN ('all', 'remote', 'onsite')
                ),
                location TEXT NOT NULL DEFAULT '',
                employment_type TEXT NOT NULL DEFAULT '',
                exclude_english INTEGER NOT NULL DEFAULT 0 CHECK (
                    exclude_english IN (0, 1)
                ),
                max_results INTEGER NOT NULL DEFAULT 40 CHECK (
                    max_results BETWEEN 1 AND 100
                ),
                interval_hours INTEGER NOT NULL CHECK (
                    interval_hours BETWEEN 2 AND 8
                ),
                enabled INTEGER NOT NULL DEFAULT 1 CHECK (enabled IN (0, 1)),
                created_at TEXT NOT NULL,
                updated_at TEXT NOT NULL,
                last_run_at TEXT,
                last_status TEXT,
                last_error TEXT,
                last_result_count INTEGER,
                last_new_count INTEGER
            )
            """,
            """
            CREATE TABLE IF NOT EXISTS custom_search_runs (
                id TEXT PRIMARY KEY,
                search_id TEXT NOT NULL,
                started_at TEXT NOT NULL,
                finished_at TEXT NOT NULL,
                status TEXT NOT NULL CHECK (status IN ('ok', 'error')),
                result_count INTEGER NOT NULL DEFAULT 0,
                new_count INTEGER NOT NULL DEFAULT 0,
                error TEXT,
                results_json TEXT NOT NULL DEFAULT '[]',
                FOREIGN KEY(search_id) REFERENCES custom_searches(id)
                    ON DELETE CASCADE
            )
            """,
            """
            CREATE INDEX IF NOT EXISTS idx_custom_search_runs_search
                ON custom_search_runs (search_id, finished_at DESC)
            """,
        )
    }
}

private fun parseJobRefs(raw: String): List<JobRef> {
    if (raw.isBlank()) return emptyList()
    return try {
        val array = JSONArray(raw)
        buildList {
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                add(
                    JobRef(
                        jobId = item.optString("job_id", ""),
                        matchScore = item.optInt("match_score", 0),
                        role = item.optString("role", ""),
                    ),
                )
            }
        }
    } catch (_: Exception) {
        emptyList()
    }
}
