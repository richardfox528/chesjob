package com.rich.chester_app.backend

import android.database.Cursor
import com.rich.chester_app.data.CvMetadata
import com.rich.chester_app.data.RoleDefinition
import org.json.JSONArray

fun VacancyRepository.listCustomRoles(): List<RoleDefinition> {
    initialize()
    val database = connect()
    database.use { database ->
        database.rawQuery("SELECT * FROM custom_roles ORDER BY id", null).use { cursor ->
            return buildList {
                while (cursor.moveToNext()) add(customRoleRow(cursor))
            }
        }
    }
}

private fun VacancyRepository.customRoleRow(cursor: Cursor): RoleDefinition {
    fun text(column: String): String {
        val raw = cursor.stringOrNull(column)
        return if (raw.isNullOrEmpty()) "" else cipher.decrypt(raw)
    }
    return RoleDefinition(
        id = cursor.stringOrNull("id").orEmpty(),
        displayNameEs = text("display_name_es"),
        displayNameEn = text("display_name_en"),
        profession = text("profession"),
        category = cursor.stringOrNull("category").orEmpty(),
        searchQuery = text("search_query"),
        keywords = parseStringArray(text("keywords_json")),
        aliases = parseStringArray(text("aliases_json")),
        custom = true,
    )
}

fun VacancyRepository.saveCustomRole(role: RoleDefinition): RoleDefinition {
    initialize()
    val now = utcNowIso()
    val database = connect()
    database.use { database ->
        val createdAt = database.rawQuery(
            "SELECT created_at FROM custom_roles WHERE id = ?",
            arrayOf(role.id),
        ).use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else now
        }
        val stored = sealFields(
            mapOf(
                "display_name_es" to role.displayNameEs,
                "display_name_en" to role.displayNameEn,
                "profession" to role.profession,
                "search_query" to role.searchQuery,
                "keywords_json" to JSONArray(role.keywords).toString(),
                "aliases_json" to JSONArray(role.aliases).toString(),
            ),
            EncryptedColumns.customRole,
            cipher,
        )
        BackendDatabase.transaction(database) {
            database.execSQL(
                """
                INSERT OR IGNORE INTO custom_roles (
                    id, display_name_es, display_name_en, profession,
                    category, search_query, keywords_json, aliases_json,
                    created_at, updated_at
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """.trimIndent(),
                arrayOf(
                    role.id,
                    stored["display_name_es"],
                    stored["display_name_en"],
                    stored["profession"],
                    role.category,
                    stored["search_query"],
                    stored["keywords_json"],
                    stored["aliases_json"],
                    createdAt,
                    now,
                ),
            )
            database.execSQL(
                """
                UPDATE custom_roles SET
                    display_name_es = ?, display_name_en = ?, profession = ?,
                    category = ?, search_query = ?, keywords_json = ?,
                    aliases_json = ?, updated_at = ?
                WHERE id = ?
                """.trimIndent(),
                arrayOf(
                    stored["display_name_es"],
                    stored["display_name_en"],
                    stored["profession"],
                    role.category,
                    stored["search_query"],
                    stored["keywords_json"],
                    stored["aliases_json"],
                    now,
                    role.id,
                ),
            )
        }
        return role
    }
}

fun VacancyRepository.listCvMetadata(): List<CvMetadata> {
    initialize()
    val database = connect()
    database.use { database ->
        database.rawQuery("SELECT * FROM cvs ORDER BY created_at DESC", null).use { cursor ->
            return buildList {
                while (cursor.moveToNext()) add(cvRow(cursor))
            }
        }
    }
}

fun VacancyRepository.getCvMetadata(cvId: String): CvMetadata? {
    initialize()
    val database = connect()
    database.use { database ->
        database.rawQuery("SELECT * FROM cvs WHERE cv_id = ?", arrayOf(cvId)).use { cursor ->
            return if (cursor.moveToFirst()) cvRow(cursor) else null
        }
    }
}

private fun VacancyRepository.cvRow(cursor: Cursor): CvMetadata {
    fun text(column: String): String {
        val raw = cursor.stringOrNull(column)
        return if (raw.isNullOrEmpty()) "" else cipher.decrypt(raw)
    }
    return CvMetadata(
        cvId = cursor.stringOrNull("cv_id").orEmpty(),
        role = cleanRole(cursor.stringOrNull("role").orEmpty()),
        language = cursor.stringOrNull("language").orEmpty().ifBlank { "es" },
        filename = text("filename"),
        originalFilename = text("original_filename"),
        devicePath = text("device_path"),
        sha256 = text("sha256"),
        tags = parseStringArray(text("tags_json")),
        summary = text("summary"),
        createdAt = cursor.stringOrNull("created_at").orEmpty(),
        updatedAt = cursor.stringOrNull("updated_at").orEmpty(),
    )
}

fun VacancyRepository.saveCvMetadata(record: CvMetadata): CvMetadata {
    initialize()
    val now = utcNowIso()
    val database = connect()
    database.use { database ->
        val existingCreated = database.rawQuery(
            "SELECT created_at FROM cvs WHERE cv_id = ?",
            arrayOf(record.cvId),
        ).use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
        val createdAt = record.createdAt.ifBlank { existingCreated ?: now }
        val stored = sealFields(
            mapOf(
                "filename" to record.filename,
                "original_filename" to record.originalFilename,
                "device_path" to record.devicePath,
                "sha256" to record.sha256,
                "tags_json" to JSONArray(record.tags).toString(),
                "summary" to record.summary,
            ),
            EncryptedColumns.cv,
            cipher,
        )
        BackendDatabase.transaction(database) {
            database.execSQL(
                """
                INSERT OR IGNORE INTO cvs (
                    cv_id, role, language, filename, original_filename,
                    device_path, sha256, tags_json, summary, created_at, updated_at
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """.trimIndent(),
                arrayOf(
                    record.cvId,
                    cleanRole(record.role),
                    record.language,
                    stored["filename"],
                    stored["original_filename"],
                    stored["device_path"],
                    stored["sha256"],
                    stored["tags_json"],
                    stored["summary"],
                    createdAt,
                    now,
                ),
            )
            database.execSQL(
                """
                UPDATE cvs SET
                    role = ?, language = ?, filename = ?, original_filename = ?,
                    device_path = ?, sha256 = ?, tags_json = ?, summary = ?,
                    updated_at = ?
                WHERE cv_id = ?
                """.trimIndent(),
                arrayOf(
                    cleanRole(record.role),
                    record.language,
                    stored["filename"],
                    stored["original_filename"],
                    stored["device_path"],
                    stored["sha256"],
                    stored["tags_json"],
                    stored["summary"],
                    now,
                    record.cvId,
                ),
            )
        }
        return record.copy(
            role = cleanRole(record.role),
            createdAt = createdAt,
            updatedAt = now,
        )
    }
}

fun VacancyRepository.deleteCvMetadata(cvId: String): Boolean {
    initialize()
    val database = connect()
    database.use { database ->
        val changed = BackendDatabase.executeUpdate(
            database,
            "DELETE FROM cvs WHERE cv_id = ?",
            arrayOf(cvId),
        )
        return changed == 1
    }
}

private fun parseStringArray(raw: String): List<String> {
    if (raw.isBlank()) return emptyList()
    return try {
        val array = JSONArray(raw)
        buildList {
            for (index in 0 until array.length()) {
                val value = array.optString(index, "").trim()
                if (value.isNotEmpty()) add(value)
            }
        }
    } catch (_: Exception) {
        emptyList()
    }
}
