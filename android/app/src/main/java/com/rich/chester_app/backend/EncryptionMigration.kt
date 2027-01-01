package com.rich.chester_app.backend

import android.database.sqlite.SQLiteDatabase
import java.net.URI

object EncryptionMigration {
    fun run(
        database: SQLiteDatabase,
        migrationName: String,
        tables: List<EncryptedTableSpec>,
        cipher: FieldCipher,
    ): Int {
        database.execSQL(
            """
            CREATE TABLE IF NOT EXISTS data_migrations (
                name TEXT PRIMARY KEY,
                applied_at TEXT NOT NULL
            )
            """.trimIndent(),
        )
        val alreadyApplied = database.rawQuery(
            "SELECT 1 FROM data_migrations WHERE name = ?",
            arrayOf(migrationName),
        ).use { cursor -> cursor.moveToFirst() }
        if (alreadyApplied) return 0
        var migrated = 0
        for (table in tables) {
            if (!BackendDatabase.tableExists(database, table.table)) continue
            migrated += encryptPlaintextRows(database, table, cipher)
        }
        database.execSQL(
            "INSERT OR IGNORE INTO data_migrations (name, applied_at) VALUES (?, ?)",
            arrayOf(migrationName, utcNowIso()),
        )
        return migrated
    }

    private fun encryptPlaintextRows(
        database: SQLiteDatabase,
        spec: EncryptedTableSpec,
        cipher: FieldCipher,
    ): Int {
        val selected = (listOf(spec.idColumn) + spec.columns).joinToString(", ")
        var lastRowId = 0L
        var migrated = 0
        while (true) {
            val rows = mutableListOf<Triple<Long, String, List<String?>>>()
            database.rawQuery(
                "SELECT rowid, $selected FROM ${spec.table} " +
                    "WHERE rowid > ? ORDER BY rowid LIMIT 500",
                arrayOf(lastRowId.toString()),
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    lastRowId = cursor.getLong(0)
                    val idValue = cursor.getString(1) ?: ""
                    val values = spec.columns.indices.map { index ->
                        if (cursor.isNull(index + 2)) null else cursor.getString(index + 2)
                    }
                    rows.add(Triple(lastRowId, idValue, values))
                }
            }
            if (rows.isEmpty()) break
            for ([rowId, idValue, values] in rows) {
                val updates = mutableMapOf<String, String>()
                spec.columns.forEachIndexed { index, column ->
                    val value = values[index] ?: return@forEachIndexed
                    if (value.isEmpty() || cipher.isEncrypted(value)) return@forEachIndexed
                    updates[column] = cipher.encrypt(value)
                }
                if (updates.isEmpty()) continue
                val assignments = updates.keys.joinToString(", ") { "$it = ?" }
                if (spec.useRowid) {
                    database.execSQL(
                        "UPDATE ${spec.table} SET $assignments WHERE rowid = ?",
                        (updates.values + rowId.toString()).toTypedArray(),
                    )
                } else {
                    database.execSQL(
                        "UPDATE ${spec.table} SET $assignments WHERE ${spec.idColumn} = ?",
                        (updates.values + idValue).toTypedArray(),
                    )
                }
                migrated += 1
            }
        }
        return migrated
    }
}

private val EMAIL_RE = Regex(
    "^[A-Za-z0-9.!#$%&'*+/=?^_`{|}~-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$",
)
private val PUBLISHED_EMAIL_RE = Regex(
    "[A-Za-z0-9.!#$%&'*+/=?^_`{|}~-]+@" +
        "[A-Za-z0-9-]+(?:\\.[A-Za-z0-9-]+)*\\.[A-Za-z]{2,}",
)
private val SPACED_EMAIL_RE = Regex(
    "([A-Za-z0-9.!#$%&'*+/=?^_`{|}~-]+)" +
        "\\s*(?:[@＠©]|\\(\\s*at\\s*\\)|\\[\\s*at\\s*]|\\{\\s*at\\s*\\})\\s*" +
        "([A-Za-z0-9-]+(?:\\s*\\.\\s*[A-Za-z0-9-]+)*\\s*\\.\\s*[A-Za-z]{2,})",
    RegexOption.IGNORE_CASE,
)
private val VACANCY_ID_RE = Regex("^[A-Za-z0-9][A-Za-z0-9._-]{0,79}$")

object Validator {
    fun validateEmail(value: String) {
        if (value.length > 254 || !EMAIL_RE.matches(value)) {
            throw IllegalArgumentException("The vacancy email address is invalid.")
        }
    }

    fun extractPublishedEmail(text: String): String? {
        for (match in PUBLISHED_EMAIL_RE.findAll(text)) {
            val candidate = match.value.trim().trimEnd('.', ',', ';', ':')
            if (candidate.length > 254) continue
            if (runCatching { validateEmail(candidate) }.isSuccess) return candidate
        }
        for (match in SPACED_EMAIL_RE.findAll(text)) {
            val domain = match.groupValues[2].replace(Regex("\\s+"), "")
            val candidate = "${match.groupValues[1]}@$domain".trimEnd('.', ',', ';', ':')
            if (candidate.length > 254) continue
            if (runCatching { validateEmail(candidate) }.isSuccess) return candidate
        }
        return null
    }

    fun validateSubject(value: String) {
        if (value.isBlank() || value.length > 180) {
            throw IllegalArgumentException(
                "The subject must contain between 1 and 180 characters.",
            )
        }
        if ('\r' in value || '\n' in value) {
            throw IllegalArgumentException("The subject cannot contain line breaks.")
        }
    }

    fun validateVacancy(vacancy: com.rich.chester_app.data.Vacancy, roleRegistry: RoleRegistry? = null) {
        if (!VACANCY_ID_RE.matches(vacancy.id)) {
            throw IllegalArgumentException(
                "Each vacancy needs a unique ID (letters, digits, ._-).",
            )
        }
        validateEmail(vacancy.email.orEmpty())
        if (roleRegistry != null) {
            roleRegistry.require(vacancy.role)
        } else if (resolvePredefinedRole(vacancy.role) == null) {
            throw IllegalArgumentException("Role '${vacancy.role}' is not supported.")
        }
        if (vacancy.language !in setOf("es", "en")) {
            throw IllegalArgumentException("Language must be 'es' or 'en'.")
        }
        val fields = listOf(
            Triple("company", vacancy.company, 160),
            Triple("position", vacancy.position, 160),
            Triple("description", vacancy.description, 12000),
        )
        for ([label, value, limit] in fields) {
            if (value.isEmpty() || value.length > limit) {
                throw IllegalArgumentException(
                    "The $label field must contain between 1 and $limit characters.",
                )
            }
        }
        if (vacancy.subject.isNotEmpty()) validateSubject(vacancy.subject)
        if (vacancy.jobUrl.isNotEmpty() && !isValidHttpsUrl(vacancy.jobUrl)) {
            throw IllegalArgumentException("job_url must be a valid HTTPS URL.")
        }
    }

    fun validateHttpsUrl(value: String, fieldName: String): String {
        val cleaned = value.trim()
        if (cleaned.isEmpty()) return ""
        if (!isValidHttpsUrl(cleaned)) {
            throw IllegalArgumentException("$fieldName must be a valid HTTPS URL.")
        }
        return cleaned
    }

    fun isValidHttpsUrl(value: String): Boolean = try {
        val uri = URI(value.trim())
        uri.scheme == "https" && !uri.host.isNullOrBlank()
    } catch (_: Exception) {
        false
    }

    fun isValidJobUrl(value: String): Boolean = try {
        val uri = URI(value.trim())
        (uri.scheme == "https" || uri.scheme == "http") && !uri.host.isNullOrBlank()
    } catch (_: Exception) {
        false
    }
}
