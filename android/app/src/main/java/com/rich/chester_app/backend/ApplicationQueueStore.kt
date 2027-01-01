package com.rich.chester_app.backend

import android.database.Cursor

data class QueueRow(
    val jobId: String,
    val role: String,
    val language: String,
    val matchScore: Int,
    val status: String,
    val draftSubject: String?,
    val draftBody: String?,
    val source: String,
    val sources: List<SourceReference>,
    val title: String,
    val company: String,
    val location: String,
    val description: String,
    val url: String,
    val applicationUrl: String,
    val applicationRoute: String,
    val publishedAt: String,
    val remote: Boolean,
    val tags: List<String>,
    val employmentType: String,
    val queuedAt: String,
    val queueUpdatedAt: String,
    val firstSeen: String,
    val lastSeen: String,
) {
    fun withCvFilename(filename: String): QueueItem = QueueItem(
        jobId = jobId,
        role = role,
        language = language,
        status = status,
        matchScore = matchScore,
        source = source,
        title = title,
        company = company,
        location = location,
        description = description,
        url = url,
        applicationUrl = applicationUrl,
        applicationRoute = applicationRoute,
        cvFilename = filename,
        publishedAt = publishedAt,
        remote = remote,
        tags = tags,
        employmentType = employmentType,
        draftSubject = draftSubject,
        draftBody = draftBody,
    )
}

fun SearchRepository.enqueueApplicationJobs(
    jobs: List<Pair<String, Int>>,
    role: String,
    language: String,
) {
    if (language !in setOf("es", "en")) {
        throw IllegalArgumentException("Application language must be 'es' or 'en'.")
    }
    val now = utcNowIso()
    val database = connect()
    database.use { database ->
        BackendDatabase.transaction(database) {
            for ([jobId, matchScore] in jobs) {
                val exists = database.rawQuery(
                    "SELECT 1 FROM search_jobs WHERE id = ?",
                    arrayOf(jobId),
                ).use { cursor -> cursor.moveToFirst() }
                if (!exists) {
                    throw NoSuchElementException("Search result '$jobId' was not found.")
                }
                database.execSQL(
                    """
                    INSERT OR IGNORE INTO application_queue (
                        job_id, role, language, match_score, status,
                        created_at, updated_at
                    ) VALUES (?, ?, ?, ?, 'pending_review', ?, ?)
                    """.trimIndent(),
                    arrayOf<Any?>(jobId, role, language, matchScore, now, now),
                )
            }
        }
    }
}

fun SearchRepository.listApplicationQueue(
    status: String? = null,
    jobIds: List<String>? = null,
): List<QueueRow> {
    if (status != null && status !in setOf("pending_review", "applied", "dismissed")) {
        throw IllegalArgumentException("Unsupported application queue status.")
    }
    if (jobIds != null && jobIds.isEmpty()) return emptyList()
    val conditions = mutableListOf<String>()
    val parameters = mutableListOf<String>()
    if (status != null) {
        conditions.add("q.status = ?")
        parameters.add(status)
    }
    if (jobIds != null) {
        conditions.add("q.job_id IN (${jobIds.joinToString(",") { "?" }})")
        parameters.addAll(jobIds)
    }
    val whereClause = if (conditions.isEmpty()) "" else "WHERE ${conditions.joinToString(" AND ")}"
    val database = connect()
    database.use { database ->
        database.rawQuery(
            """
            SELECT
                q.job_id, q.role AS application_role, q.language,
                q.match_score, q.status, q.draft_subject, q.draft_body,
                q.created_at AS queued_at, q.updated_at AS queue_updated_at,
                s.title, s.company, s.location, s.description, s.url,
                s.published_at, s.remote, s.tags_json, s.employment_type,
                s.sources_json, s.first_seen, s.last_seen
            FROM application_queue q
            JOIN search_jobs s ON s.id = q.job_id
            $whereClause
            ORDER BY q.match_score DESC, q.created_at DESC
            LIMIT 1000
            """.trimIndent(),
            parameters.toTypedArray(),
        ).use { cursor ->
            val results = mutableListOf<QueueRow>()
            while (cursor.moveToNext()) {
                results.add(queueRow(cursor))
            }
            return results
        }
    }
}

private fun SearchRepository.queueRow(cursor: Cursor): QueueRow {
    fun decrypted(column: String): String {
        val raw = cursor.stringOrNull(column)
        return if (raw.isNullOrEmpty()) "" else cipher.decrypt(raw)
    }
    fun decryptedNullable(column: String): String? {
        val raw = cursor.stringOrNull(column) ?: return null
        return if (raw.isEmpty()) raw else cipher.decrypt(raw)
    }
    val sources = SearchSchema.parseSources(decrypted("sources_json"))
    val applicationUrl = sources.firstOrNull { !it.applicationUrl.isNullOrBlank() }
        ?.applicationUrl.orEmpty()
    val url = decrypted("url")
    return QueueRow(
        jobId = cursor.stringOrNull("job_id").orEmpty(),
        role = cursor.stringOrNull("application_role").orEmpty(),
        language = cursor.stringOrNull("language").orEmpty(),
        matchScore = cursor.intOrZero("match_score"),
        status = cursor.stringOrNull("status").orEmpty(),
        draftSubject = decryptedNullable("draft_subject"),
        draftBody = decryptedNullable("draft_body"),
        source = sources.firstOrNull()?.source.orEmpty(),
        sources = sources,
        title = decrypted("title"),
        company = decrypted("company"),
        location = decrypted("location"),
        description = decrypted("description"),
        url = url,
        applicationUrl = applicationUrl,
        applicationRoute = classifyApplicationRoute(applicationUrl, url),
        publishedAt = cursor.stringOrNull("published_at").orEmpty(),
        remote = cursor.bool("remote"),
        tags = SearchSchema.parseTags(decrypted("tags_json")),
        employmentType = cursor.stringOrNull("employment_type").orEmpty(),
        queuedAt = cursor.stringOrNull("queued_at").orEmpty(),
        queueUpdatedAt = cursor.stringOrNull("queue_updated_at").orEmpty(),
        firstSeen = cursor.stringOrNull("first_seen").orEmpty(),
        lastSeen = cursor.stringOrNull("last_seen").orEmpty(),
    )
}

fun SearchRepository.saveApplicationDraft(jobId: String, subject: String, body: String) {
    val database = connect()
    database.use { database ->
        val changed = BackendDatabase.executeUpdate(
            database,
            """
            UPDATE application_queue
            SET draft_subject = ?, draft_body = ?, updated_at = ?
            WHERE job_id = ? AND status = 'pending_review'
            """.trimIndent(),
            arrayOf(
                seal(subject, cipher),
                seal(body, cipher),
                utcNowIso(),
                jobId,
            ),
        )
        if (changed != 1) {
            throw NoSuchElementException("Pending application '$jobId' was not found.")
        }
    }
}

fun SearchRepository.updateApplicationStatus(jobId: String, status: String) {
    if (status !in setOf("applied", "dismissed")) {
        throw IllegalArgumentException("Application status must be 'applied' or 'dismissed'.")
    }
    val database = connect()
    database.use { database ->
        val changed = BackendDatabase.executeUpdate(
            database,
            """
            UPDATE application_queue
            SET status = ?, updated_at = ?
            WHERE job_id = ? AND status = 'pending_review'
            """.trimIndent(),
            arrayOf(status, utcNowIso(), jobId),
        )
        if (changed != 1) {
            throw NoSuchElementException("Pending application '$jobId' was not found.")
        }
    }
}


