package com.rich.chester_app.backend

import android.database.sqlite.SQLiteDatabase
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

class SearchRepository(
    val databaseFile: File,
    val cipher: FieldCipher,
) {
    @Volatile
    private var timestampsNormalized = false

    @Volatile
    private var encryptionInitialized = false
    private val initLock = Any()

    fun connect(): SQLiteDatabase {
        val database = BackendDatabase.open(databaseFile, timeoutSeconds = 15, foreignKeys = false)
        BackendDatabase.executeStatements(database, SearchSchema.statements)
        if (!timestampsNormalized) {
            synchronized(initLock) {
                if (!timestampsNormalized) {
                    normalizeStoredSearchTimestamps(database)
                    timestampsNormalized = true
                }
            }
        }
        if (!encryptionInitialized) {
            synchronized(initLock) {
                if (!encryptionInitialized) {
                    BackendDatabase.transaction(database) {
                        EncryptionMigration.run(
                            database,
                            "encrypt_v1",
                            listOf(
                                EncryptedTableSpec(
                                    "search_jobs",
                                    "id",
                                    EncryptedColumns.searchJob,
                                ),
                                EncryptedTableSpec(
                                    "application_queue",
                                    "job_id",
                                    EncryptedColumns.applicationQueue,
                                ),
                            ),
                            cipher,
                        )
                    }
                    encryptionInitialized = true
                }
            }
        }
        return database
    }

    private fun normalizeStoredSearchTimestamps(database: SQLiteDatabase) {
        val updates = mutableListOf<Pair<String, String>>()
        database.rawQuery("SELECT id, published_at FROM search_jobs", null).use { cursor ->
            while (cursor.moveToNext()) {
                val id = cursor.getString(0)
                val published = cursor.getString(1) ?: ""
                val normalized = normalizeUtcTimestamp(published)
                if (normalized != published) updates.add(normalized to id)
            }
        }
        if (updates.isNotEmpty()) {
            BackendDatabase.transaction(database) {
                updates.forEach { [normalized, id] ->
                    database.execSQL(
                        "UPDATE search_jobs SET published_at = ? WHERE id = ?",
                        arrayOf(normalized, id),
                    )
                }
            }
        }
    }

    fun claimProviderFetch(providerKey: String, cooldownHours: Int): Boolean {
        val now = System.currentTimeMillis() / 1000.0
        val database = connect()
        database.use { database ->
            return BackendDatabase.transaction(database) {
                val blocked = database.rawQuery(
                    "SELECT last_attempt FROM provider_runs WHERE provider_key = ?",
                    arrayOf(providerKey),
                ).use { cursor ->
                    cursor.moveToFirst() &&
                            now - cursor.getDouble(0) < cooldownHours * 3600.0
                }
                if (blocked) {
                    false
                } else {
                    database.execSQL(
                        """
                            INSERT OR IGNORE INTO provider_runs
                                (provider_key, last_attempt, last_success, last_error)
                            VALUES (?, ?, NULL, NULL)
                            """.trimIndent(),
                        arrayOf<Any?>(providerKey, now),
                    )
                    database.execSQL(
                        """
                            UPDATE provider_runs
                            SET last_attempt = ?, last_error = NULL
                            WHERE provider_key = ?
                            """.trimIndent(),
                        arrayOf<Any?>(now, providerKey),
                    )
                    true
                }
            }
        }
    }

    fun markProviderSuccess(providerKey: String) {
        val database = connect()
        database.use { database ->
            val changed = BackendDatabase.executeUpdate(
                database,
                "UPDATE provider_runs SET last_success = ?, last_error = NULL WHERE provider_key = ?",
                arrayOf<Any?>(System.currentTimeMillis() / 1000.0, providerKey),
            )
            if (changed != 1) {
                throw RuntimeException("No search attempt exists for $providerKey.")
            }
        }
    }

    fun markProviderFailure(providerKey: String, message: String) {
        val database = connect()
        database.use { database ->
            val changed = BackendDatabase.executeUpdate(
                database,
                "UPDATE provider_runs SET last_error = ? WHERE provider_key = ?",
                arrayOf(message.take(500), providerKey),
            )
            if (changed != 1) {
                throw RuntimeException("No search attempt exists for $providerKey.")
            }
        }
    }

    fun upsertJobs(jobs: List<SearchResultItem>): Int {
        val now = utcNowIso()
        val database = connect()
        var inserted = 0
        database.use { database ->
            BackendDatabase.transaction(database) {
                for (job in jobs) {
                    val fingerprint = SearchSchema.fingerprint(job)
                    val jobId = fingerprint.take(24)
                    val existing = database.rawQuery(
                        "SELECT sources_json, tags_json FROM search_jobs WHERE fingerprint = ?",
                        arrayOf(fingerprint),
                    ).use { cursor ->
                        if (cursor.moveToFirst()) {
                            cursor.getString(0) to cursor.getString(1)
                        } else {
                            null
                        }
                    }
                    val sourceRef = JSONObject()
                        .put("source", job.source)
                        .put("url", job.url)
                    if (job.applicationUrl.isNotEmpty()) {
                        sourceRef.put("application_url", job.applicationUrl)
                    }
                    if (existing != null) {
                        val existingSources = parseJsonArray(
                            decryptOrEmpty(existing.first, cipher),
                        )
                        val sources = existingSources.filter { item ->
                            item.optString("source", "") != job.source
                        }.plus(sourceRef)
                        val existingTags = SearchSchema.parseTags(
                            decryptOrEmpty(existing.second, cipher),
                        )
                        val tags = (existingTags + job.tags).distinct()
                        database.execSQL(
                            """
                                UPDATE search_jobs SET
                                    sources_json = ?, tags_json = ?, last_seen = ?
                                WHERE fingerprint = ?
                                """.trimIndent(),
                            arrayOf(
                                seal(JSONArray(sources).toString(), cipher),
                                seal(JSONArray(tags).toString(), cipher),
                                now,
                                fingerprint,
                            ),
                        )
                        continue
                    }
                    database.execSQL(
                        """
                            INSERT INTO search_jobs (
                                id, fingerprint, title, company, location, description,
                                url, published_at, remote, tags_json, employment_type,
                                sources_json, first_seen, last_seen
                            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                            """.trimIndent(),
                        arrayOf<Any?>(
                            jobId,
                            fingerprint,
                            seal(job.title, cipher),
                            seal(job.company, cipher),
                            seal(job.location, cipher),
                            seal(job.description, cipher),
                            seal(job.url, cipher),
                            job.normalizedPublishedAt,
                            if (job.remote) 1 else 0,
                            seal(JSONArray(job.tags).toString(), cipher),
                            job.employmentType,
                            seal(JSONArray().put(sourceRef).toString(), cipher),
                            now,
                            now,
                        ),
                    )
                    inserted += 1
                }
            }
        }
        return inserted
    }

    private fun decryptOrEmpty(raw: String?, cipher: FieldCipher): String {
        if (raw.isNullOrEmpty()) return ""
        return cipher.decrypt(raw)
    }

    private fun parseJsonArray(raw: String): List<JSONObject> {
        if (raw.isBlank()) return emptyList()
        return try {
            val array = JSONArray(raw)
            buildList {
                for (index in 0 until array.length()) {
                    array.optJSONObject(index)?.let { add(it) }
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun listJobs(limit: Int = 5000, maxAgeDays: Int = 30): List<SearchJobRow> {
        val cutoff = DateTimeFormatter
            .ofPattern("yyyy-MM-dd'T'HH:mm:ss'+00:00'")
            .format(
                Instant.now().minusSeconds(maxAgeDays.toLong() * 24 * 3600)
                    .atOffset(ZoneOffset.UTC),
            )
        val database = connect()
        database.use { database ->
            database.rawQuery(
                """
                    SELECT id, title, company, location, description, url, published_at,
                           remote, tags_json, employment_type, sources_json,
                           first_seen, last_seen
                    FROM search_jobs
                    WHERE last_seen >= ?
                    ORDER BY last_seen DESC
                    LIMIT ?
                    """.trimIndent(),
                arrayOf(cutoff, limit.coerceIn(1, 10000).toString()),
            ).use { cursor ->
                return buildList {
                    while (cursor.moveToNext()) {
                        add(SearchSchema.rowToSearchJob(cursor, cipher))
                    }
                }
            }
        }
    }

    fun getJobsByIds(jobIds: List<String>): List<SearchJobRow> {
        if (jobIds.isEmpty()) return emptyList()
        val placeholders = jobIds.joinToString(",") { "?" }
        val database = connect()
        database.use { database ->
            val byId = mutableMapOf<String, SearchJobRow>()
            database.rawQuery(
                """
                    SELECT id, title, company, location, description, url,
                           published_at, remote, tags_json, employment_type,
                           sources_json, first_seen, last_seen
                    FROM search_jobs
                    WHERE id IN ($placeholders)
                    """.trimIndent(),
                jobIds.toTypedArray(),
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    val row = SearchSchema.rowToSearchJob(cursor, cipher)
                    byId[row.id] = row
                }
            }
            return jobIds.mapNotNull { byId[it] }
        }
    }

    fun providerStates(): Map<String, Map<String, Any?>> {
        val database = connect()
        database.use { database ->
            val states = linkedMapOf<String, Map<String, Any?>>()
            database.rawQuery(
                "SELECT provider_key, last_attempt, last_success, last_error FROM provider_runs",
                null,
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    states[cursor.getString(0)] = mapOf(
                        "last_attempt" to cursor.doubleOrNull("last_attempt"),
                        "last_success" to cursor.doubleOrNull("last_success"),
                        "last_error" to cursor.stringOrNull("last_error"),
                    )
                }
            }
            return states
        }
    }
}
