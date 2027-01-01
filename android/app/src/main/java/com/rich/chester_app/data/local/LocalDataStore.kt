package com.rich.chester_app.data.local

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.core.database.sqlite.transaction
import com.rich.chester_app.data.CustomSearch
import com.rich.chester_app.data.CustomSearchRun
import com.rich.chester_app.data.CvMetadata
import com.rich.chester_app.data.JobApiClient
import com.rich.chester_app.data.JobApiClient.ApplicationQueueEntry
import com.rich.chester_app.data.JobApiClient.EmailVacancy
import com.rich.chester_app.data.JobSearchResponse
import com.rich.chester_app.data.RoleDefinition
import com.rich.chester_app.data.SearchJob
import com.rich.chester_app.data.Vacancy
import com.rich.chester_app.data.api.ApplicationQueueEntryDto
import com.rich.chester_app.data.api.CustomSearchDto
import com.rich.chester_app.data.api.CustomSearchRunDto
import com.rich.chester_app.data.api.CvMetadataDto
import com.rich.chester_app.data.api.EmailVacancyDto
import com.rich.chester_app.data.api.JobSearchResponseDto
import com.rich.chester_app.data.api.RoleDefinitionDto
import com.rich.chester_app.data.api.VacancyDto
import com.rich.chester_app.data.api.toDto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class StoredEntity(
    val entityId: String,
    val payload: String,
    val position: Long,
)

data class PendingOperation(
    val id: Long,
    val operation: String,
    val entityId: String,
    val payload: String,
    val attempts: Int,
)

class LocalDataStore(context: Context) {
    private val appContext = context.applicationContext
    internal val helper = LocalDatabaseHelper(appContext)
    private val cacheCipher = LocalCacheCipher(appContext)

    internal suspend fun <T> read(block: () -> T): T =
        withContext(Dispatchers.IO) {
            cacheCipher.ensureEncrypted(helper.writableDatabase)
            block()
        }

    private fun seal(payload: String): String = cacheCipher.seal(payload)

    private fun open(payload: String): String = cacheCipher.open(payload)

    private fun readEntities(type: String, groupId: String? = null): List<StoredEntity> {
        val db = helper.readableDatabase
        val selection = if (groupId == null) "entity_type = ?" else "entity_type = ? AND group_id = ?"
        val args = if (groupId == null) arrayOf(type) else arrayOf(type, groupId)
        val rows = db.query(
            "entities",
            arrayOf("entity_id", "payload", "position"),
            selection,
            args,
            null,
            null,
            "position ASC, entity_id ASC",
        )
        return rows.use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    add(
                        StoredEntity(
                            entityId = cursor.getString(0),
                            payload = open(cursor.getString(1)),
                            position = cursor.getLong(2),
                        ),
                    )
                }
            }
        }
    }

    private fun replaceEntities(type: String, records: List<Pair<String, String>>) {
        val db = helper.writableDatabase
        db.transaction {
            delete("entities", "entity_type = ?", arrayOf(type))
            val now = System.currentTimeMillis()
            records.forEachIndexed { index, record ->
                insertOrThrow(
                    "entities",
                    null,
                    ContentValues().apply {
                        put("entity_type", type)
                        put("entity_id", record.first)
                        put("group_id", "")
                        put("payload", seal(record.second))
                        put("position", index.toLong())
                        put("updated_at", now)
                    },
                )
            }
        }
    }

    private fun upsertEntity(type: String, entityId: String, payload: String) {
        val db = helper.writableDatabase
        val now = System.currentTimeMillis()
        val existing = db.query(
            "entities",
            arrayOf("position"),
            "entity_type = ? AND entity_id = ?",
            arrayOf(type, entityId),
            null,
            null,
            null,
        ).use { cursor -> if (cursor.moveToFirst()) cursor.getLong(0) else null }
        val values = ContentValues().apply {
            put("entity_type", type)
            put("entity_id", entityId)
            put("group_id", "")
            put("payload", seal(payload))
            put("updated_at", now)
            if (existing != null) {
                put("position", existing)
            } else {
                val nextPosition = db.rawQuery(
                    "SELECT COALESCE(MAX(position), -1) + 1 FROM entities WHERE entity_type = ?",
                    arrayOf(type),
                ).use { cursor -> if (cursor.moveToFirst()) cursor.getLong(0) else 0L }
                put("position", nextPosition)
            }
        }
        db.insertWithOnConflict("entities", null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    private inline fun <reified T> decode(payload: String): T? =
        runCatching { JobApiClient.json.decodeFromString<T>(payload) }.getOrNull()

    suspend fun cacheVacancies(items: List<Vacancy>) = read {
        replaceEntities(
            TYPE_VACANCY,
            items.map { it.id to JobApiClient.json.encodeToString(it.toDto()) },
        )
    }

    suspend fun listVacancies(): List<Vacancy> = read {
        readEntities(TYPE_VACANCY).mapNotNull { decode<VacancyDto>(it.payload)?.toDomain() }
    }

    suspend fun upsertVacancy(vacancy: Vacancy) = read {
        upsertEntity(TYPE_VACANCY, vacancy.id, JobApiClient.json.encodeToString(vacancy.toDto()))
    }

    suspend fun deleteVacancy(vacancyId: String) = read {
        helper.writableDatabase.delete(
            "entities",
            "entity_type = ? AND entity_id = ?",
            arrayOf(TYPE_VACANCY, vacancyId),
        )
    }

    suspend fun cacheEmailVacancies(items: List<EmailVacancy>) = read {
        replaceEntities(
            TYPE_EMAIL_VACANCY,
            items.map { it.id to JobApiClient.json.encodeToString(it.toDto()) },
        )
    }

    suspend fun listEmailVacancies(): List<EmailVacancy> = read {
        readEntities(TYPE_EMAIL_VACANCY).mapNotNull {
            decode<EmailVacancyDto>(it.payload)?.toDomain()
        }
    }

    suspend fun cacheApplicationQueue(items: List<ApplicationQueueEntry>) = read {
        replaceEntities(
            TYPE_QUEUE_ITEM,
            items.map { it.jobId to JobApiClient.json.encodeToString(it.toDto()) },
        )
    }

    suspend fun listApplicationQueue(): List<ApplicationQueueEntry> = read {
        readEntities(TYPE_QUEUE_ITEM).mapNotNull {
            decode<ApplicationQueueEntryDto>(it.payload)?.toDomain()
        }
    }

    suspend fun getApplicationQueueEntry(jobId: String): ApplicationQueueEntry? = read {
        readEntities(TYPE_QUEUE_ITEM)
            .firstOrNull { it.entityId == jobId }
            ?.let { decode<ApplicationQueueEntryDto>(it.payload)?.toDomain() }
    }

    suspend fun upsertApplicationQueueEntry(entry: ApplicationQueueEntry) = read {
        upsertEntity(
            TYPE_QUEUE_ITEM,
            entry.jobId,
            JobApiClient.json.encodeToString(entry.toDto()),
        )
    }

    suspend fun cacheRoles(items: List<RoleDefinition>) = read {
        replaceEntities(
            TYPE_ROLE,
            items.map { it.id to JobApiClient.json.encodeToString(it.toDto()) },
        )
    }

    suspend fun listRoles(): List<RoleDefinition> = read {
        readEntities(TYPE_ROLE).mapNotNull {
            decode<RoleDefinitionDto>(it.payload)?.toDomain()
        }
    }

    suspend fun cacheCvs(items: List<CvMetadata>) = read {
        replaceEntities(
            TYPE_CV,
            items.map {
                it.cvId to JobApiClient.json.encodeToString(CvMetadataDto.fromDomain(it))
            },
        )
    }

    suspend fun listCvs(): List<CvMetadata> = read {
        readEntities(TYPE_CV).mapNotNull { decode<CvMetadataDto>(it.payload)?.toDomain() }
    }

    suspend fun upsertCv(cv: CvMetadata) = read {
        upsertEntity(
            TYPE_CV,
            cv.cvId,
            JobApiClient.json.encodeToString(CvMetadataDto.fromDomain(cv)),
        )
    }

    suspend fun deleteCv(cvId: String) = read {
        helper.writableDatabase.delete(
            "entities",
            "entity_type = ? AND entity_id = ?",
            arrayOf(TYPE_CV, cvId),
        )
    }

    suspend fun cacheSearchJobs(items: List<SearchJob>) = read {
        items.forEach { job ->
            upsertEntity(
                TYPE_SEARCH_JOB,
                job.id,
                JobApiClient.json.encodeToString(job.toDto()),
            )
        }
    }

    suspend fun saveLastSearchResponse(response: JobSearchResponse) = read {
        upsertEntity(
            TYPE_PUBLIC_SEARCH,
            LAST_RESPONSE_ID,
            JobApiClient.json.encodeToString(response.toDto()),
        )
    }

    suspend fun getLastSearchResponse(): JobSearchResponse? = read {
        readEntities(TYPE_PUBLIC_SEARCH)
            .firstOrNull { it.entityId == LAST_RESPONSE_ID }
            ?.let { decode<JobSearchResponseDto>(it.payload)?.toDomain() }
    }

    suspend fun cacheCustomSearches(items: List<CustomSearch>) = read {
        replaceEntities(
            TYPE_CUSTOM_SEARCH,
            items.map { it.id to JobApiClient.json.encodeToString(CustomSearchDto.fromDomain(it)) },
        )
    }

    suspend fun listCustomSearches(): List<CustomSearch> = read {
        readEntities(TYPE_CUSTOM_SEARCH).mapNotNull {
            decode<CustomSearchDto>(it.payload)?.toDomain()
        }
    }

    suspend fun upsertCustomSearch(search: CustomSearch) = read {
        upsertEntity(
            TYPE_CUSTOM_SEARCH,
            search.id,
            JobApiClient.json.encodeToString(CustomSearchDto.fromDomain(search)),
        )
    }

    suspend fun deleteCustomSearch(searchId: String) = read {
        val db = helper.writableDatabase
        db.beginTransaction()
        try {
            db.delete(
                "entities",
                "entity_type = ? AND entity_id = ?",
                arrayOf(TYPE_CUSTOM_SEARCH, searchId),
            )
            db.delete(
                "entities",
                "entity_type = ? AND group_id = ?",
                arrayOf(TYPE_CUSTOM_SEARCH_RUN, searchId),
            )
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    suspend fun cacheCustomSearchRuns(searchId: String, runs: List<CustomSearchRun>) = read {
        val db = helper.writableDatabase
        db.beginTransaction()
        try {
            db.delete(
                "entities",
                "entity_type = ? AND group_id = ?",
                arrayOf(TYPE_CUSTOM_SEARCH_RUN, searchId),
            )
            val now = System.currentTimeMillis()
            runs.forEachIndexed { index, run ->
                db.insertOrThrow(
                    "entities",
                    null,
                    ContentValues().apply {
                        put("entity_type", TYPE_CUSTOM_SEARCH_RUN)
                        put("entity_id", run.id)
                        put("group_id", searchId)
                        put(
                            "payload",
                            seal(
                                JobApiClient.json.encodeToString(
                                    CustomSearchRunDto(
                                        id = run.id,
                                        searchId = run.searchId,
                                        startedAt = run.startedAt,
                                        finishedAt = run.finishedAt,
                                        status = run.status,
                                        resultCount = run.resultCount,
                                        newCount = run.newCount,
                                        error = run.error.takeIf(String::isNotBlank),
                                        results = run.results.map { it.toDto() },
                                    ),
                                ),
                            ),
                        )
                        put("position", index.toLong())
                        put("updated_at", now)
                    },
                )
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    suspend fun listCustomSearchRuns(searchId: String): List<CustomSearchRun> = read {
        readEntities(TYPE_CUSTOM_SEARCH_RUN, searchId).mapNotNull {
            decode<CustomSearchRunDto>(it.payload)?.toDomain()
        }
    }

    suspend fun enqueueOperation(
        operation: String,
        entityId: String,
        payload: String,
    ): Int = read {
        val db = helper.writableDatabase
        db.transaction {
            insertOrThrow(
                "pending_ops",
                null,
                ContentValues().apply {
                    put("operation", operation)
                    put("entity_id", entityId)
                    put("payload", seal(payload))
                    put("created_at", System.currentTimeMillis())
                },
            )
            writeMetaInternal(db, META_LOCAL_CHANGES, "1")
        }
        countPendingInternal(db)
    }

    suspend fun pendingCount(): Int = read { countPendingInternal() }

    internal fun countPendingInternal(
        db: SQLiteDatabase = helper.readableDatabase,
    ): Int {
        db.rawQuery("SELECT COUNT(*) FROM pending_ops", null).use { cursor ->
            return if (cursor.moveToFirst()) cursor.getInt(0) else 0
        }
    }

    suspend fun listPendingOperations(): List<PendingOperation> = read {
        helper.readableDatabase.query(
            "pending_ops",
            arrayOf("id", "operation", "entity_id", "payload", "attempts"),
            null,
            null,
            null,
            null,
            "id ASC",
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    add(
                        PendingOperation(
                            id = cursor.getLong(0),
                            operation = cursor.getString(1),
                            entityId = cursor.getString(2),
                            payload = open(cursor.getString(3)),
                            attempts = cursor.getInt(4),
                        ),
                    )
                }
            }
        }
    }

    suspend fun deletePendingOperation(id: Long) = read {
        val db = helper.writableDatabase
        db.transaction {
            delete("pending_ops", "id = ?", arrayOf(id.toString()))
            if (countPendingInternal(db) == 0) {
                deleteMetaInternal(db, META_LOCAL_CHANGES)
            }
        }
    }

    suspend fun incrementPendingAttempts(id: Long) = read {
        helper.writableDatabase.execSQL(
            "UPDATE pending_ops SET attempts = attempts + 1 WHERE id = ?",
            arrayOf(id),
        )
    }

    suspend fun getMeta(key: String): String? = read { getMetaInternal(key) }

    internal fun getMetaInternal(key: String): String? =
        helper.readableDatabase.query(
            "sync_meta",
            arrayOf("value"),
            "meta_key = ?",
            arrayOf(key),
            null,
            null,
            null,
        ).use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }

    suspend fun setMeta(key: String, value: String) = read {
        writeMetaInternal(helper.writableDatabase, key, value)
    }

    internal fun writeMetaInternal(db: SQLiteDatabase, key: String, value: String) {
        db.insertWithOnConflict(
            "sync_meta",
            null,
            ContentValues().apply {
                put("meta_key", key)
                put("value", value)
            },
            SQLiteDatabase.CONFLICT_REPLACE,
        )
    }

    internal fun deleteMetaInternal(db: SQLiteDatabase, key: String) {
        db.delete("sync_meta", "meta_key = ?", arrayOf(key))
    }

    companion object {
        const val TYPE_VACANCY = "vacancy"
        const val TYPE_EMAIL_VACANCY = "email_vacancy"
        const val TYPE_QUEUE_ITEM = "queue_item"
        const val TYPE_ROLE = "role"
        const val TYPE_CV = "cv"
        const val TYPE_SEARCH_JOB = "search_job"
        const val TYPE_PUBLIC_SEARCH = "public_search"
        const val TYPE_CUSTOM_SEARCH = "custom_search"
        const val TYPE_CUSTOM_SEARCH_RUN = "custom_search_run"
        const val LAST_RESPONSE_ID = "last"

        const val OP_VACANCY_UPDATE = "vacancy_update"
        const val OP_VACANCY_STATUS = "vacancy_status"
        const val OP_VACANCY_DELETE = "vacancy_delete"
        const val OP_QUEUE_STATUS = "queue_status"
        const val OP_QUEUE_DRAFT = "queue_draft"
        const val OP_CUSTOM_SEARCH_CREATE = "custom_search_create"
        const val OP_CUSTOM_SEARCH_UPDATE = "custom_search_update"
        const val OP_CUSTOM_SEARCH_DELETE = "custom_search_delete"
        const val OP_CV_UPSERT = "cv_upsert"
        const val OP_CV_DELETE = "cv_delete"

        const val META_LAST_SYNC_AT = "last_sync_at"
        const val META_LAST_SYNC_STATUS = "last_sync_status"
        const val META_LOCAL_CHANGES = "local_changes"
    }
}
