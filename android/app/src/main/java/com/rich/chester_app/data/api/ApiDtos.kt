package com.rich.chester_app.data.api

import com.rich.chester_app.data.CvMetadata
import com.rich.chester_app.data.JobApiClient.ApplicationQueueEntry
import com.rich.chester_app.data.JobApiClient.ApplicationQueueResponse
import com.rich.chester_app.data.JobApiClient.EmailDraft
import com.rich.chester_app.data.JobApiClient.EmailVacancy
import com.rich.chester_app.data.RoleDefinition
import com.rich.chester_app.data.Vacancy
import com.rich.chester_app.data.VacancyEdit
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlin.math.roundToInt

private const val REQUIRED_VACANCY_FIELDS = 6
private val EMAIL_REGEX = Regex(
    "^[A-Za-z0-9.!#$%&'*+/=?^_`{|}~-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$",
)

@Serializable
internal data class ErrorResponseDto(val detail: String = "")

@Serializable
internal data class EmailVacancyDto(
    val id: String = "",
    val role: String = "",
    val company: String = "",
    val position: String = "",
    val language: String = "es",
    val email: String = "",
    val origin: String = "",
    @SerialName("has_contact") val hasContact: Boolean = false,
    @SerialName("is_sent") val isSent: Boolean = false,
    @SerialName("send_status") val sendStatus: String? = null,
    val status: String = "pending_review",
    @SerialName("selected_cv_filename") val selectedCvFilename: String = "",
    @SerialName("selected_cv_reason") val selectedCvReason: String = "",
) {
    fun toDomain() = EmailVacancy(
        id = id,
        role = role,
        company = company,
        position = position,
        language = language,
        email = email,
        origin = origin,
        hasContact = hasContact,
        isSent = isSent,
        sendStatus = sendStatus?.takeIf(String::isNotBlank),
        status = status,
        selectedCvFilename = selectedCvFilename,
        selectedCvReason = selectedCvReason,
    )
}

@Serializable
internal data class EmailDraftDto(
    @SerialName("job_id") val jobId: String = "",
    val recipient: String = "",
    @SerialName("cv_filename") val cvFilename: String = "",
    val subject: String = "",
    val body: String = "",
    @SerialName("cv_id") val cvId: String = "",
    @SerialName("selected_cv_reason") val selectedCvReason: String = "",
    @SerialName("selected_cv_confidence") val selectedCvConfidence: Double? = null,
) {
    fun toDomain() = EmailDraft(
        jobId = jobId,
        recipient = recipient,
        cvFilename = cvFilename,
        subject = subject,
        body = body,
        cvId = cvId,
        selectedCvReason = selectedCvReason,
        selectedCvConfidence = selectedCvConfidence,
    )
}

@Serializable
internal data class ApplicationDraftRequestDto(val subject: String, val body: String)

@Serializable
internal data class StatusUpdateRequestDto(val status: String)

@Serializable
internal data class ApplicationQueueEntryDto(
    @SerialName("job_id") val jobId: String = "",
    val role: String = "",
    val language: String = "",
    val status: String = "",
    @SerialName("match_score") val matchScore: Int = 0,
    val source: String = "",
    val title: String = "",
    val company: String = "",
    val location: String = "",
    val description: String = "",
    val url: String = "",
    @SerialName("application_url") val applicationUrl: String = "",
    @SerialName("application_route") val applicationRoute: String = "",
    @SerialName("cv_filename") val cvFilename: String = "",
    val remote: Boolean = false,
    @SerialName("employment_type") val employmentType: String = "",
    @SerialName("draft_subject") val draftSubject: String? = null,
    @SerialName("draft_body") val draftBody: String? = null,
    @SerialName("published_at") val publishedAt: String? = null,
    @SerialName("publishedAt") val publishedAtCamel: String? = null,
) {
    fun toDomain() = ApplicationQueueEntry(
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
        cvFilename = cvFilename,
        remote = remote,
        employmentType = employmentType,
        draftSubject = draftSubject?.takeIf(String::isNotBlank),
        draftBody = draftBody?.takeIf(String::isNotBlank),
        publishedAt = publishedAt ?: publishedAtCamel.orEmpty(),
    )
}

@Serializable
internal data class ApplicationQueueResponseDto(
    val total: Int = 0,
    val items: List<ApplicationQueueEntryDto> = emptyList(),
) {
    fun toDomain() = ApplicationQueueResponse(
        total = total,
        items = items.map(ApplicationQueueEntryDto::toDomain),
    )
}

@Serializable
internal data class RoleDefinitionDto(
    val id: String = "",
    @SerialName("display_name_es") val displayNameEs: String = "",
    @SerialName("display_name_en") val displayNameEn: String = "",
    val profession: String = "",
    val category: String = "",
    @SerialName("search_query") val searchQuery: String = "",
    val keywords: List<String> = emptyList(),
    val aliases: List<String> = emptyList(),
    val custom: Boolean = false,
) {
    fun toDomain() = RoleDefinition(
        id = id,
        displayNameEs = displayNameEs,
        displayNameEn = displayNameEn,
        profession = profession,
        category = category,
        searchQuery = searchQuery,
        keywords = keywords.map(String::trim).filter(String::isNotEmpty),
        aliases = aliases.map(String::trim).filter(String::isNotEmpty),
        custom = custom,
    )
}

@Serializable
internal data class CvMetadataDto(
    @SerialName("cv_id") val cvId: String = "",
    val role: String = "",
    val language: String = "es",
    val filename: String = "",
    @SerialName("original_filename") val originalFilename: String = "",
    @SerialName("device_path") val devicePath: String = "",
    val sha256: String = "",
    val tags: List<String> = emptyList(),
    val summary: String = "",
    @SerialName("created_at") val createdAt: String = "",
    @SerialName("updated_at") val updatedAt: String = "",
) {
    fun toDomain() = CvMetadata(
        cvId = cvId,
        role = role,
        language = language,
        filename = filename,
        originalFilename = originalFilename,
        devicePath = devicePath,
        sha256 = sha256,
        tags = tags.map(String::trim).filter(String::isNotEmpty),
        summary = summary,
        createdAt = createdAt,
        updatedAt = updatedAt,
    )

    companion object {
        fun fromDomain(metadata: CvMetadata) = CvMetadataDto(
            cvId = metadata.cvId,
            role = metadata.role,
            language = metadata.language,
            filename = metadata.filename,
            originalFilename = metadata.originalFilename,
            devicePath = metadata.devicePath,
            sha256 = metadata.sha256,
            tags = metadata.tags,
            summary = metadata.summary,
        )
    }
}

@Serializable
internal data class VacancyEditRequestDto(
    val role: String? = null,
    val company: String? = null,
    val position: String? = null,
    @SerialName("job_description") val jobDescription: String? = null,
    val language: String? = null,
    val email: String? = null,
    val subject: String? = null,
    @SerialName("job_url") val jobUrl: String? = null,
    @SerialName("application_url") val applicationUrl: String? = null,
    @SerialName("published_at") val publishedAt: String? = null,
) {
    companion object {
        fun fromDomain(edit: VacancyEdit) = VacancyEditRequestDto(
            role = edit.role,
            company = edit.company,
            position = edit.position,
            jobDescription = edit.description,
            language = edit.language,
            email = edit.email,
            subject = edit.subject,
            jobUrl = edit.jobUrl,
            applicationUrl = edit.applicationUrl,
            publishedAt = edit.publishedAt,
        )
    }
}

@Serializable
internal data class VacancyDto(
    val id: String = "",
    val origin: String = "",
    @SerialName("source_app") val sourceApp: String = "",
    val role: String = "",
    val company: String = "",
    val position: String = "",
    @SerialName("job_description") val jobDescription: String = "",
    val language: String = "es",
    val email: String? = null,
    val subject: String = "",
    @SerialName("job_url") val jobUrl: String = "",
    @SerialName("application_url") val applicationUrl: String = "",
    @SerialName("is_sent") val isSent: Boolean = false,
    val status: String = "pending_review",
    @SerialName("extraction_confidence") val extractionConfidence: Double? = null,
    @SerialName("created_at") val createdAt: String = "",
    @SerialName("updated_at") val updatedAt: String = "",
    @SerialName("published_at") val publishedAt: String? = null,
    @SerialName("publishedAt") val publishedAtCamel: String? = null,
    val completeness: Double? = null,
    @SerialName("missing_fields") val missingFields: List<String>? = null,
    @SerialName("is_complete") val isComplete: Boolean? = null,
    @SerialName("email_valid") val emailValid: Boolean? = null,
    @SerialName("selected_cv_id") val selectedCvId: String = "",
    @SerialName("selected_cv_filename") val selectedCvFilename: String = "",
    @SerialName("selected_cv_reason") val selectedCvReason: String = "",
    @SerialName("selected_cv_confidence") val selectedCvConfidence: Double? = null,
) {
    fun toDomain(): Vacancy {
        val cleanEmail = email?.trim()?.takeIf(String::isNotBlank)
        val fallbackEmailValid = cleanEmail?.let { EMAIL_REGEX.matches(it) } == true
        val resolvedMissing = missingFields?.map(String::trim)?.filter(String::isNotEmpty)
            ?: buildList {
                if (role.isBlank()) add("role")
                if (company.isBlank()) add("company")
                if (position.isBlank()) add("position")
                if (jobDescription.isBlank()) add("job_description")
                if (!fallbackEmailValid) add("email")
                val normalizedLanguage = language.trim().lowercase()
                if (normalizedLanguage != "es" && normalizedLanguage != "en") add("language")
            }
        val resolvedCompleteness = completeness
            ?: (((REQUIRED_VACANCY_FIELDS - resolvedMissing.size) /
                REQUIRED_VACANCY_FIELDS.toDouble() * 100).roundToInt() / 100.0)
        return Vacancy(
            id = id,
            origin = origin,
            sourceApp = sourceApp,
            role = role,
            company = company,
            position = position,
            description = jobDescription,
            language = language,
            email = cleanEmail,
            subject = subject,
            jobUrl = jobUrl,
            applicationUrl = applicationUrl,
            isSent = isSent,
            status = status,
            extractionConfidence = extractionConfidence,
            createdAt = createdAt,
            updatedAt = updatedAt,
            publishedAt = publishedAt ?: publishedAtCamel.orEmpty(),
            completeness = resolvedCompleteness,
            missingFields = resolvedMissing,
            isComplete = isComplete ?: resolvedMissing.isEmpty(),
            emailValid = emailValid ?: fallbackEmailValid,
            selectedCvId = selectedCvId,
            selectedCvFilename = selectedCvFilename,
            selectedCvReason = selectedCvReason,
            selectedCvConfidence = selectedCvConfidence,
        )
    }
}
