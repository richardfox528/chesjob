package com.rich.chester_app.backend

import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import com.rich.chester_app.data.Vacancy
import java.io.File
import java.util.UUID

class VacancyRepository(
    val databaseFile: File,
    val cipher: FieldCipher,
) {
    @Volatile
    private var initialized = false
    private val initLock = Any()

    fun connect(): SQLiteDatabase =
        BackendDatabase.open(databaseFile, timeoutSeconds = 15, foreignKeys = false)

    fun initialize() {
        if (initialized) return
        synchronized(initLock) {
            if (initialized) return
            val database = connect()
            database.use { database ->
                BackendDatabase.executeStatements(database, VacancySchema.statements)
                ensureVacancyColumns(database)
                BackendDatabase.transaction(database) {
                    EncryptionMigration.run(
                        database,
                        "encrypt_v1",
                        listOf(
                            EncryptedTableSpec("vacancies", "id", EncryptedColumns.vacancy),
                            EncryptedTableSpec("custom_roles", "id", EncryptedColumns.customRole),
                            EncryptedTableSpec("cvs", "cv_id", EncryptedColumns.cv),
                        ),
                        cipher,
                    )
                }
                initialized = true
            }
        }
    }

    private fun ensureVacancyColumns(database: SQLiteDatabase) {
        val existing = BackendDatabase.tableColumns(database, "vacancies")
        val additions = mapOf(
            "contact_source" to "TEXT NOT NULL DEFAULT ''",
            "selected_cv_id" to "TEXT NOT NULL DEFAULT ''",
            "selected_cv_filename" to "TEXT NOT NULL DEFAULT ''",
            "selected_cv_reason" to "TEXT NOT NULL DEFAULT ''",
            "selected_cv_confidence" to "REAL",
            "draft_subject" to "TEXT NOT NULL DEFAULT ''",
            "draft_body" to "TEXT NOT NULL DEFAULT ''",
        )
        for ([name, definition] in additions) {
            if (name !in existing) {
                database.execSQL("ALTER TABLE vacancies ADD COLUMN $name $definition")
            }
        }
    }

    private fun rowDict(cursor: Cursor): VacancyRow {
        val decrypted = mutableMapOf<String, String?>()
        EncryptedColumns.vacancy.forEach { column ->
            decrypted[column] = open(cursor.stringOrNull(column), cipher)
        }
        val rawRole = cursor.stringOrNull("role").orEmpty()
        return VacancyRow(
            id = cursor.stringOrNull("id").orEmpty(),
            origin = cursor.stringOrNull("origin").orEmpty(),
            sourceApp = decrypted["source_app"],
            sourceName = decrypted["source_name"],
            role = cleanRole(rawRole),
            company = decrypted["company"].orEmpty(),
            position = decrypted["position"].orEmpty(),
            jobDescription = decrypted["job_description"].orEmpty(),
            language = cursor.stringOrNull("language").orEmpty(),
            email = decrypted["email"],
            subject = decrypted["subject"].orEmpty(),
            jobUrl = decrypted["job_url"].orEmpty(),
            applicationUrl = decrypted["application_url"].orEmpty(),
            isSent = cursor.bool("is_sent"),
            status = cursor.stringOrNull("status").orEmpty(),
            extractionConfidence = cursor.doubleOrNull("extraction_confidence"),
            contactSource = decrypted["contact_source"].orEmpty(),
            selectedCvId = cursor.stringOrNull("selected_cv_id").orEmpty(),
            selectedCvFilename = decrypted["selected_cv_filename"].orEmpty(),
            selectedCvReason = decrypted["selected_cv_reason"].orEmpty(),
            selectedCvConfidence = cursor.doubleOrNull("selected_cv_confidence"),
            draftSubject = decrypted["draft_subject"].orEmpty(),
            draftBody = decrypted["draft_body"].orEmpty(),
            createdAt = cursor.stringOrNull("created_at").orEmpty(),
            updatedAt = cursor.stringOrNull("updated_at").orEmpty(),
        )
    }

    fun saveCapture(
        sourceApp: String,
        role: String,
        company: String,
        position: String,
        jobDescription: String,
        language: String,
        email: String?,
        subject: String,
        jobUrl: String,
        applicationUrl: String,
        confidence: Double,
        contactSource: String = "",
        vacancyId: String? = null,
    ): VacancyRow {
        initialize()
        val newId = vacancyId ?: UUID.randomUUID().toString()
        val now = utcNowIso()
        val normalizedRole = cleanRole(role)
        val clamped = confidence.coerceIn(0.0, 1.0)
        val stored = sealFields(
            mapOf(
                "source_app" to sourceApp.take(255),
                "company" to company.take(160),
                "position" to position.take(160),
                "job_description" to jobDescription.take(12000),
                "email" to email,
                "subject" to subject.take(180),
                "job_url" to jobUrl.take(2000),
                "application_url" to applicationUrl.take(2000),
                "contact_source" to contactSource.take(80),
            ),
            EncryptedColumns.vacancy,
            cipher,
        )
        val database = connect()
        database.use { database ->
            database.execSQL(
                """
                    INSERT INTO vacancies (
                        id, origin, source_app, role, company, position,
                        job_description, language, email, subject, job_url,
                        application_url, extraction_confidence, contact_source,
                        created_at, updated_at
                    ) VALUES (?, 'captured', ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """.trimIndent(),
                arrayOf(
                    newId,
                    stored["source_app"],
                    normalizedRole,
                    stored["company"],
                    stored["position"],
                    stored["job_description"],
                    language,
                    stored["email"],
                    stored["subject"],
                    stored["job_url"],
                    stored["application_url"],
                    clamped,
                    stored["contact_source"],
                    now,
                    now,
                ),
            )
        }
        return VacancyRow(
            id = newId,
            origin = "captured",
            sourceApp = sourceApp.take(255),
            sourceName = null,
            role = normalizedRole,
            company = company.take(160),
            position = position.take(160),
            jobDescription = jobDescription.take(12000),
            language = language,
            email = email,
            subject = subject.take(180),
            jobUrl = jobUrl.take(2000),
            applicationUrl = applicationUrl.take(2000),
            isSent = false,
            status = "pending_review",
            extractionConfidence = clamped,
            contactSource = contactSource.take(80),
            selectedCvId = "",
            selectedCvFilename = "",
            selectedCvReason = "",
            selectedCvConfidence = null,
            draftSubject = "",
            draftBody = "",
            createdAt = now,
            updatedAt = now,
        )
    }

    fun upsertManualVacancy(vacancy: Vacancy): Boolean {
        initialize()
        val now = utcNowIso()
        val stored = sealFields(
            mapOf(
                "company" to vacancy.company,
                "position" to vacancy.position,
                "job_description" to vacancy.description,
                "email" to vacancy.email,
                "subject" to vacancy.subject,
                "job_url" to vacancy.jobUrl,
                "application_url" to vacancy.applicationUrl,
            ),
            EncryptedColumns.vacancy,
            cipher,
        )
        val database = connect()
        database.use { database ->
            val changed = BackendDatabase.executeUpdate(
                database,
                """
                    INSERT OR IGNORE INTO vacancies (
                        id, origin, role, company, position, job_description,
                        language, email, subject, job_url, application_url,
                        created_at, updated_at
                    ) VALUES (?, 'manual', ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """.trimIndent(),
                arrayOf(
                    vacancy.id,
                    cleanRole(vacancy.role),
                    stored["company"],
                    stored["position"],
                    stored["job_description"],
                    vacancy.language,
                    stored["email"],
                    stored["subject"],
                    stored["job_url"],
                    stored["application_url"],
                    now,
                    now,
                ),
            )
            return changed == 1
        }
    }

    fun listVacancies(status: String? = null): List<VacancyRow> {
        initialize()
        val database = connect()
        database.use { database ->
            val selection = if (status == null) "" else "WHERE status = ?"
            val args = if (status == null) null else arrayOf(status)
            database.rawQuery(
                "SELECT ${VacancySchema.vacancyColumns.joinToString(", ")} FROM vacancies " +
                        "$selection ORDER BY created_at DESC LIMIT 500",
                args,
            ).use { cursor ->
                return buildList {
                    while (cursor.moveToNext()) add(rowDict(cursor))
                }
            }
        }
    }

    fun getRecord(vacancyId: String): VacancyRow? {
        initialize()
        val database = connect()
        database.use { database ->
            database.rawQuery(
                "SELECT ${VacancySchema.vacancyColumns.joinToString(", ")} FROM vacancies WHERE id = ?",
                arrayOf(vacancyId),
            ).use { cursor ->
                return if (cursor.moveToFirst()) rowDict(cursor) else null
            }
        }
    }

    fun getVacancy(vacancyId: String): Vacancy? {
        val row = getRecord(vacancyId) ?: return null
        return row.toUiVacancy()
    }

    fun isSent(vacancyId: String): Boolean {
        initialize()
        val database = connect()
        database.use { database ->
            database.rawQuery(
                "SELECT is_sent FROM vacancies WHERE id = ?",
                arrayOf(vacancyId),
            ).use { cursor ->
                return cursor.moveToFirst() && cursor.bool("is_sent")
            }
        }
    }

    fun markEmailSent(vacancyId: String): Boolean {
        initialize()
        val database = connect()
        database.use { database ->
            val changed = BackendDatabase.executeUpdate(
                database,
                """
                    UPDATE vacancies
                    SET is_sent = 1, status = 'applied', updated_at = ?
                    WHERE id = ? AND is_sent = 0
                    """.trimIndent(),
                arrayOf(utcNowIso(), vacancyId),
            )
            return changed == 1
        }
    }

    fun updateStatus(vacancyId: String, status: String, isSent: Boolean? = null): Boolean {
        if (status !in setOf("pending_review", "applied", "dismissed")) {
            throw IllegalArgumentException("Unsupported vacancy status.")
        }
        initialize()
        val database = connect()
        database.use { database ->
            val changed = if (isSent == null) {
                BackendDatabase.executeUpdate(
                    database,
                    "UPDATE vacancies SET status = ?, updated_at = ? WHERE id = ?",
                    arrayOf(status, utcNowIso(), vacancyId),
                )
            } else {
                BackendDatabase.executeUpdate(
                    database,
                    "UPDATE vacancies SET status = ?, is_sent = ?, updated_at = ? WHERE id = ?",
                    arrayOf<Any?>(status, if (isSent) 1 else 0, utcNowIso(), vacancyId),
                )
            }
            return changed == 1
        }
    }

    fun updateCapture(vacancyId: String, fields: Map<String, Any?>): VacancyRow? {
        val allowed = setOf(
            "role", "company", "position", "job_description", "language",
            "email", "subject", "job_url", "application_url",
        )
        val updates = fields.filterKeys { it in allowed }.toMutableMap()
        if (updates.isEmpty()) return getRecord(vacancyId)
        initialize()
        if ("role" in updates) updates["role"] = cleanRole(updates["role"]?.toString().orEmpty())
        val stored = sealFields(updates, EncryptedColumns.vacancy, cipher)
        val assignments = stored.keys.joinToString(", ") { "$it = ?" }
        val parameters = stored.values.toMutableList()
        parameters.add(utcNowIso())
        parameters.add(vacancyId)
        val database = connect()
        database.use { database ->
            val changed = BackendDatabase.executeUpdate(
                database,
                "UPDATE vacancies SET $assignments, updated_at = ? WHERE id = ?",
                parameters.toTypedArray(),
            )
            if (changed != 1) return null
        }
        return getRecord(vacancyId)
    }

    fun saveCvSelection(
        vacancyId: String,
        cvId: String?,
        cvFilename: String,
        reason: String,
        confidence: Double?,
    ): Boolean {
        initialize()
        val database = connect()
        database.use { database ->
            val changed = BackendDatabase.executeUpdate(
                database,
                """
                    UPDATE vacancies SET
                        selected_cv_id = ?,
                        selected_cv_filename = ?,
                        selected_cv_reason = ?,
                        selected_cv_confidence = ?,
                        updated_at = ?
                    WHERE id = ?
                    """.trimIndent(),
                arrayOf<Any?>(
                    (cvId ?: "").take(100),
                    seal(cvFilename.take(255), cipher),
                    seal(reason.take(500), cipher),
                    confidence,
                    utcNowIso(),
                    vacancyId,
                ),
            )
            return changed == 1
        }
    }

    fun saveEmailDraft(vacancyId: String, subject: String, body: String): Boolean {
        initialize()
        val database = connect()
        database.use { database ->
            val changed = BackendDatabase.executeUpdate(
                database,
                "UPDATE vacancies SET draft_subject = ?, draft_body = ?, updated_at = ? WHERE id = ?",
                arrayOf(
                    seal(subject.take(180), cipher),
                    seal(body.take(12000), cipher),
                    utcNowIso(),
                    vacancyId,
                ),
            )
            return changed == 1
        }
    }

    fun deleteCapturedVacancy(vacancyId: String): Boolean {
        initialize()
        val database = connect()
        database.use { database ->
            val changed = BackendDatabase.executeUpdate(
                database,
                "DELETE FROM vacancies WHERE id = ? AND origin = 'captured'",
                arrayOf(vacancyId),
            )
            return changed == 1
        }
    }

    fun checkConnection() {
        initialize()
        val database = connect()
        database.use { database ->
            database.rawQuery("SELECT 1", null).use { it.moveToFirst() }
        }
    }

    internal fun cleanRole(value: String): String {
        val raw = value.trim().lowercase()
        val normalized = normalizeRoleId(raw)
        return normalized.ifEmpty { raw }
    }

}

fun VacancyRow.toUiVacancy(): Vacancy = Vacancy(
    id = id,
    origin = origin,
    sourceApp = sourceApp.orEmpty(),
    role = role,
    company = company,
    position = position,
    description = jobDescription,
    language = language.lowercase().ifBlank { "es" },
    email = email?.trim()?.takeIf { it.isNotEmpty() },
    subject = subject,
    jobUrl = jobUrl,
    applicationUrl = applicationUrl,
    isSent = isSent,
    status = status,
    extractionConfidence = extractionConfidence,
    createdAt = createdAt,
    updatedAt = updatedAt,
    selectedCvId = selectedCvId,
    selectedCvFilename = selectedCvFilename,
    selectedCvReason = selectedCvReason,
    selectedCvConfidence = selectedCvConfidence,
)
