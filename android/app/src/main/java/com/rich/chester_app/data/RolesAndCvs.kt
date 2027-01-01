package com.rich.chester_app.data

import org.json.JSONArray
import org.json.JSONObject

data class RoleDefinition(
    val id: String,
    val displayNameEs: String,
    val displayNameEn: String,
    val profession: String,
    val category: String,
    val searchQuery: String,
    val keywords: List<String>,
    val aliases: List<String>,
    val custom: Boolean,
) {
    fun label(language: String): String {
        if (language == "es" && displayNameEs.isNotBlank()) return displayNameEs
        return displayNameEn.ifBlank { displayNameEs }.ifBlank { id }
    }

    companion object {
        fun fallbackRoles(): List<RoleDefinition> = listOf(
            fallback("fullstack", "Full stack", "Full stack development"),
            fallback("backend", "Backend", "Backend software development"),
            fallback("web-frontend", "Frontend", "Frontend web development"),
            fallback("data-analyst", "Análisis de datos", "Data analysis"),
            fallback("software-dev", "Desarrollo de software", "Software development"),
        )

        private fun fallback(id: String, label: String, profession: String) = RoleDefinition(
            id = id,
            displayNameEs = label,
            displayNameEn = label,
            profession = profession,
            category = "technology",
            searchQuery = profession,
            keywords = listOf(profession),
            aliases = emptyList(),
            custom = false,
        )
    }
}

data class CustomRoleDraft(
    val profession: String,
    val displayNameEs: String,
    val displayNameEn: String,
    val searchQuery: String,
    val keywords: List<String>,
    val aliases: List<String>,
)

data class CvMetadata(
    val cvId: String,
    val role: String,
    val language: String,
    val filename: String,
    val originalFilename: String,
    val devicePath: String,
    val sha256: String,
    val tags: List<String>,
    val summary: String,
    val createdAt: String = "",
    val updatedAt: String = "",
    val metadataSynced: Boolean = false,
    val availableOnDevice: Boolean = false,
) {
    fun toJson(): JSONObject = JSONObject()
        .put("cv_id", cvId)
        .put("role", role)
        .put("language", language)
        .put("filename", filename)
        .put("original_filename", originalFilename)
        .put("device_path", devicePath)
        .put("sha256", sha256)
        .put("tags", JSONArray(tags))
        .put("summary", summary)
        .put("created_at", createdAt)
        .put("updated_at", updatedAt)

    companion object {
        fun fromJson(json: JSONObject) = CvMetadata(
            cvId = json.optString("cv_id"),
            role = json.optString("role"),
            language = json.optString("language", "es"),
            filename = json.optString("filename"),
            originalFilename = json.optString("original_filename"),
            devicePath = json.optString("device_path"),
            sha256 = json.optString("sha256"),
            tags = json.optJSONArray("tags").toNonBlankStringList(),
            summary = json.optString("summary"),
            createdAt = json.optString("created_at"),
            updatedAt = json.optString("updated_at"),
        )
    }
}

fun List<CvMetadata>.usableCvsForVacancy(
    role: String,
    language: String,
): List<CvMetadata> {
    val normalizedRole = role.trim()
    val normalizedLanguage = language.trim().lowercase()
    return filter { cv ->
        cv.availableOnDevice &&
            cv.role.equals(normalizedRole, ignoreCase = true) &&
            (normalizedLanguage.isBlank() ||
                cv.language.equals(normalizedLanguage, ignoreCase = true))
    }
}

fun List<CvMetadata>.hasUsableCvForVacancy(
    role: String,
    language: String,
): Boolean = usableCvsForVacancy(role, language).isNotEmpty()

data class CvSelectionResult(
    val jobId: String,
    val cvId: String,
    val cvFilename: String,
    val reason: String,
    val confidence: Double?,
)
