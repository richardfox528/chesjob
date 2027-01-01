package com.rich.chester_app.backend

import com.rich.chester_app.data.CvMetadata
import com.rich.chester_app.data.Vacancy
import java.util.UUID

class CvLibraryService(
    private val repository: VacancyRepository,
    private val roleRegistry: RoleRegistry? = null,
) {
    fun listMetadata(): List<CvMetadata> = repository.listCvMetadata()

    fun getMetadata(cvId: String): CvMetadata? = repository.getCvMetadata(cvId)

    private fun normalizeRole(value: String): String {
        val raw = value.trim()
        if (raw.isEmpty()) {
            throw IllegalArgumentException("A CV must be associated with a role.")
        }
        if (roleRegistry != null) return roleRegistry.require(raw).id
        val predefined = resolvePredefinedRole(raw)
            ?: throw IllegalArgumentException("Role '$raw' is not supported.")
        return predefined.id
    }

    private fun normalizeTags(tags: List<String>): List<String> =
        tags.map { trimCollapse(it).take(60) }
            .filter { it.isNotEmpty() }
            .distinct()
            .take(20)

    fun upsertMetadata(payload: CvMetadata): CvMetadata {
        val cvId = payload.cvId.trim().ifEmpty {
            UUID.randomUUID().toString().replace("-", "")
        }
        if (!CV_ID_RE.matches(cvId)) {
            throw IllegalArgumentException(
                "CV id must start with a letter or digit and contain only " +
                    "letters, digits, '.', '_' or '-'.",
            )
        }
        val role = normalizeRole(payload.role)
        val language = payload.language.trim().lowercase().ifEmpty { "es" }
        if (language !in setOf("es", "en")) {
            throw IllegalArgumentException("CV language must be 'es' or 'en'.")
        }
        val original = safePdfFilename(payload.originalFilename)
        var filename = safePdfFilename(payload.filename)
        if (filename.isEmpty()) {
            filename = original.ifEmpty {
                val slug = slugifyRole(role).ifEmpty { "general" }
                "CV_${slug}_${language}.pdf"
            }
        }
        if (filename.isEmpty()) {
            throw IllegalArgumentException("The CV filename is invalid.")
        }
        val devicePath = payload.devicePath.trim().take(500)
        val sha256 = payload.sha256.trim().lowercase()
        if (sha256.isNotEmpty() && !SHA256_RE.matches(sha256)) {
            throw IllegalArgumentException(
                "The CV checksum must be a SHA-256 hex digest.",
            )
        }
        val summary = trimCollapse(payload.summary).take(500)
        val tags = normalizeTags(payload.tags)
        val duplicate = findDuplicate(
            sha256 = sha256,
            language = language,
            role = role,
            excludeCvId = cvId,
        )
        if (duplicate != null) {
            throw IllegalArgumentException(
                if (duplicate.sha256.equals(sha256, ignoreCase = true)) {
                    "This CV file is already saved. Delete the existing CV before uploading it again."
                } else {
                    "A CV in that language already exists for this role. " +
                        "Only one Spanish and one English CV per role are allowed."
                },
            )
        }
        val record = payload.copy(
            cvId = cvId,
            role = role,
            language = language,
            filename = filename,
            originalFilename = original.ifEmpty { filename },
            devicePath = devicePath,
            sha256 = sha256,
            tags = tags,
            summary = summary,
        )
        return repository.saveCvMetadata(record)
    }

    fun findDuplicate(
        sha256: String? = null,
        language: String? = null,
        role: String? = null,
        excludeCvId: String? = null,
    ): CvMetadata? {
        val checksum = sha256?.trim()?.lowercase().orEmpty()
        val normalizedLanguage = language?.trim()?.lowercase().orEmpty()
        val normalizedRole = role?.trim()?.lowercase().orEmpty()
        if (checksum.isEmpty() &&
            (normalizedLanguage.isEmpty() || normalizedRole.isEmpty())
        ) {
            return null
        }
        return repository.listCvMetadata().firstOrNull { item ->
            item.cvId != excludeCvId && (
                (checksum.isNotEmpty() &&
                    item.sha256.trim().equals(checksum, ignoreCase = true)) ||
                    (normalizedLanguage.isNotEmpty() &&
                        normalizedRole.isNotEmpty() &&
                        item.role.trim().equals(normalizedRole, ignoreCase = true) &&
                        item.language.trim().equals(normalizedLanguage, ignoreCase = true))
                )
        }
    }

    fun delete(cvId: String): Boolean = repository.deleteCvMetadata(cvId)

    fun resolveMetadata(vacancy: Vacancy, cvId: String? = null): CvMetadata? {
        if (!cvId.isNullOrBlank()) {
            return getMetadata(cvId)
                ?: throw IllegalArgumentException("CV '$cvId' was not found.")
        }
        if (vacancy.selectedCvId.isNotBlank()) {
            getMetadata(vacancy.selectedCvId)?.let { return it }
        }
        if (vacancy.selectedCvFilename.isNotBlank()) {
            listMetadata().firstOrNull { it.filename == vacancy.selectedCvFilename }
                ?.let { return it }
            return null
        }
        return listMetadata().firstOrNull { item ->
            item.role == vacancy.role && item.language == vacancy.language
        }
    }

    fun filenameForVacancy(vacancy: Vacancy, cvId: String? = null): String {
        val metadata = resolveMetadata(vacancy, cvId = cvId)
        if (metadata != null && metadata.filename.isNotEmpty()) return metadata.filename
        if (!cvId.isNullOrBlank()) {
            throw NoSuchElementException("CV '$cvId' was not found.")
        }
        throw NoSuchElementException(
            "No CV metadata is available for this role and language.",
        )
    }

    companion object {
        private val CV_ID_RE = Regex("^[A-Za-z0-9][A-Za-z0-9._-]{0,79}$")
        private val FILENAME_RE = Regex(
            "^[A-Za-z0-9][A-Za-z0-9 ._-]{0,180}\\.pdf$",
            RegexOption.IGNORE_CASE,
        )
        private val SHA256_RE = Regex("^[a-fA-F0-9]{64}$")

        fun safePdfFilename(value: String): String {
            var name = value.replace("\\", "/")
                .substringAfterLast("/")
                .trim()
            if (name.isEmpty()) return ""
            if (!name.lowercase().endsWith(".pdf")) name = "$name.pdf"
            var cleaned = name.replace(Regex("[^A-Za-z0-9 ._-]+"), "_")
                .trim(' ', '.', '_')
            if (cleaned.isEmpty() || !cleaned.lowercase().endsWith(".pdf")) return ""
            if (!FILENAME_RE.matches(cleaned)) return ""
            cleaned = cleaned.take(190)
            return cleaned
        }
    }
}
