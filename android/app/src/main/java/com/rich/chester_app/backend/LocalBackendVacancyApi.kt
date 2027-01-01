package com.rich.chester_app.backend

import com.rich.chester_app.data.CvSelectionResult
import com.rich.chester_app.data.JobSearchResponse
import com.rich.chester_app.data.Vacancy
import com.rich.chester_app.data.VacancyEdit
import kotlin.math.round

private val VACANCY_STATUSES = setOf("pending_review", "applied", "dismissed")

private fun requirePage(limit: Int?, offset: Int) {
    if (limit != null && limit !in 1..500) {
        throw IllegalArgumentException("limit must be between 1 and 500.")
    }
    if (offset < 0) {
        throw IllegalArgumentException("offset must be greater than or equal to 0.")
    }
}

private fun requireMaxLength(field: String, value: String?, maxLength: Int) {
    if (value != null && value.length > maxLength) {
        throw IllegalArgumentException(
            "$field must be at most $maxLength characters.",
        )
    }
}

private fun <T> List<T>.page(limit: Int?, offset: Int): List<T> {
    val shifted = drop(offset)
    return if (limit == null) shifted else shifted.take(limit)
}

fun LocalBackendEngine.listEmailVacancies(
    limit: Int? = null,
    offset: Int = 0,
): List<EmailVacancySummary> {
    requirePage(limit, offset)
    val recordedAttempts = sendGuard().statuses()
    val summaries = vacancyRepository.listVacancies().map { row ->
        val email = row.email.orEmpty()
        val sendStatus = recordedAttempts[row.id]
        EmailVacancySummary(
            id = row.id,
            role = row.role,
            company = row.company,
            position = row.position,
            language = row.language.ifBlank { "es" },
            email = email,
            origin = row.origin.ifBlank { "captured" },
            hasContact = email.trim().isNotEmpty(),
            isSent = row.isSent || sendStatus == "sent",
            sendStatus = sendStatus,
            status = row.status.ifBlank { "pending_review" },
            selectedCvFilename = row.selectedCvFilename,
            selectedCvReason = row.selectedCvReason,
        )
    }
    return summaries.page(limit, offset)
}

fun LocalBackendEngine.listCapturedVacancies(
    complete: Boolean? = null,
    hasEmail: Boolean? = null,
    role: String? = null,
    status: String? = null,
    limit: Int? = null,
    offset: Int = 0,
): List<Vacancy> {
    if (status != null && status !in VACANCY_STATUSES) {
        throw IllegalArgumentException("Unsupported vacancy status.")
    }
    requirePage(limit, offset)
    var responses = vacancyRepository.listVacancies(status)
        .map { buildCaptureResponse(it) }
    if (complete != null) {
        responses = responses.filter { it.isComplete == complete }
    }
    if (hasEmail != null) {
        responses = responses.filter { it.emailValid == hasEmail }
    }
    if (!role.isNullOrBlank()) {
        val roleId = roleRegistry.require(role).id
        responses = responses.filter { it.role == roleId }
    }
    return responses.page(limit, offset)
}

fun LocalBackendEngine.capturePost(
    capturedText: String,
    sourceApp: String,
    language: String,
): Vacancy {
    if (capturedText.length !in 30..20000) {
        throw IllegalArgumentException(
            "captured_text must contain between 30 and 20000 characters.",
        )
    }
    requireMaxLength("source_app", sourceApp, 255)
    if (language !in setOf("es", "en")) {
        throw IllegalArgumentException("Language must be 'es' or 'en'.")
    }
    val provider = provider()
    val extraction = provider.extractJobPost(
        capturedText = capturedText,
        language = language,
        roleRegistry = roleRegistry,
    )
    if (extraction.email.isNullOrBlank()) {
        throw BackendApiException(
            422,
            "A published contact email is required to capture a job post and send a CV by email.",
        )
    }
    Validator.validateEmail(extraction.email)
    val saved = vacancyRepository.saveCapture(
        sourceApp = sourceApp.trim().ifEmpty { "unknown" },
        role = extraction.role,
        company = extraction.company,
        position = extraction.position,
        jobDescription = extraction.jobDescription,
        language = extraction.language,
        email = extraction.email,
        subject = extraction.subject,
        jobUrl = extraction.jobUrl,
        applicationUrl = extraction.applicationUrl,
        confidence = extraction.confidence,
    )
    return buildCaptureResponse(saved)
}

fun LocalBackendEngine.updateCapturedVacancy(
    vacancyId: String,
    edit: VacancyEdit,
): Vacancy {
    val existing = vacancyRepository.getRecord(vacancyId)
        ?: throw BackendApiException(404, "Captured vacancy was not found.")
    if (existing.isSent) {
        throw BackendApiException(409, "A sent vacancy can no longer be edited.")
    }
    requireMaxLength("role", edit.role, 60)
    requireMaxLength("company", edit.company, 160)
    requireMaxLength("position", edit.position, 160)
    requireMaxLength("job_description", edit.description, 12000)
    requireMaxLength("email", edit.email, 254)
    requireMaxLength("subject", edit.subject, 180)
    requireMaxLength("job_url", edit.jobUrl, 2000)
    requireMaxLength("application_url", edit.applicationUrl, 2000)
    val updates = mutableMapOf<String, Any?>()
    if (edit.role != null) {
        val rawRole = edit.role.trim()
        updates["role"] = if (rawRole.isNotEmpty()) roleRegistry.require(rawRole).id else ""
    }
    if (edit.language != null) {
        if (edit.language !in setOf("es", "en")) {
            throw IllegalArgumentException("Language must be 'es' or 'en'.")
        }
        updates["language"] = edit.language
    }
    if (edit.company != null) updates["company"] = trimCollapse(edit.company)
    if (edit.position != null) updates["position"] = trimCollapse(edit.position)
    if (edit.description != null) updates["job_description"] = edit.description.trim()
    if (edit.subject != null) updates["subject"] = trimCollapse(edit.subject)
    if (edit.email != null) {
        val emailValue = edit.email.trim()
        if (emailValue.isNotEmpty()) Validator.validateEmail(emailValue)
        updates["email"] = emailValue.ifEmpty { null }
    }
    if (edit.jobUrl != null) {
        updates["job_url"] = Validator.validateHttpsUrl(edit.jobUrl, "job_url")
    }
    if (edit.applicationUrl != null) {
        updates["application_url"] = Validator.validateHttpsUrl(
            edit.applicationUrl,
            "application_url",
        )
    }
    val updated = vacancyRepository.updateCapture(vacancyId, updates)
        ?: throw BackendApiException(404, "Captured vacancy was not found.")
    return buildCaptureResponse(updated)
}

fun LocalBackendEngine.updateVacancyStatus(
    vacancyId: String,
    status: String,
    isSent: Boolean? = null,
): Vacancy {
    val updated = vacancyRepository.updateStatus(vacancyId, status=status, isSent=isSent)
    if (!updated) {
        throw BackendApiException(404, "Vacancy '$vacancyId' was not found.")
    }
    val row = vacancyRepository.getRecord(vacancyId)
        ?: throw BackendApiException(404, "Vacancy '$vacancyId' was not found.")
    return buildCaptureResponse(row)
}

fun LocalBackendEngine.deleteCapturedVacancy(vacancyId: String) {
    if (!vacancyRepository.deleteCapturedVacancy(vacancyId)) {
        throw BackendApiException(404, "Captured vacancy was not found.")
    }
}

fun LocalBackendEngine.updateCvSelection(
    jobId: String,
    cvId: String,
): CvSelectionResult {
    if (vacancyRepository.isSent(jobId)) {
        throw BackendApiException(409, "This vacancy has already been sent.")
    }
    val metadata = cvLibrary.getMetadata(cvId)
        ?: throw BackendApiException(404, "CV was not found.")
    val saved = vacancyRepository.saveCvSelection(
        jobId,
        cvId = cvId,
        cvFilename = metadata.filename,
        reason = "Manually selected by the user",
        confidence = null,
    )
    if (!saved) {
        throw BackendApiException(404, "Vacancy was not found.")
    }
    return CvSelectionResult(
        jobId = jobId,
        cvId = cvId,
        cvFilename = metadata.filename,
        reason = "Manually selected by the user",
        confidence = null,
    )
}

fun LocalBackendEngine.upsertEmailVacancy(vacancy: Vacancy) {
    vacancyRepository.upsertManualVacancy(vacancy)
}

fun LocalBackendEngine.searchJobs(
    role: String,
    query: String?,
    workplace: String,
    location: String?,
    employmentType: String?,
    excludeEnglish: Boolean,
): JobSearchResponse = components().searchService.search(
    role = role,
    query = query,
    workplace = workplace,
    location = location,
    employmentType = employmentType,
    excludeEnglish = excludeEnglish,
    maxResults = 100,
)

fun LocalBackendEngine.buildCaptureResponse(row: VacancyRow): Vacancy {
    val missing = mutableListOf<String>()
    val role = row.role.trim()
    if (role.isEmpty() || roleRegistry.resolve(role) == null) missing.add("role")
    if (row.company.trim().isEmpty()) missing.add("company")
    if (row.position.trim().isEmpty()) missing.add("position")
    if (row.jobDescription.trim().isEmpty()) missing.add("job_description")
    val email = row.email?.trim().orEmpty()
    val emailValid = email.isNotEmpty() && runCatching {
        Validator.validateEmail(email)
    }.isSuccess
    if (!emailValid) missing.add("email")
    val language = row.language.trim().lowercase()
    if (language !in setOf("es", "en")) missing.add("language")
    val completeness = round((6 - missing.size) / 6.0 * 100.0) / 100.0
    return Vacancy(
        id = row.id,
        origin = row.origin,
        sourceApp = row.sourceApp.orEmpty(),
        role = row.role,
        company = row.company,
        position = row.position,
        description = row.jobDescription,
        language = row.language,
        email = email.ifEmpty { null },
        subject = row.subject,
        jobUrl = row.jobUrl,
        applicationUrl = row.applicationUrl,
        isSent = row.isSent,
        status = row.status,
        extractionConfidence = row.extractionConfidence,
        createdAt = row.createdAt,
        updatedAt = row.updatedAt,
        completeness = completeness,
        missingFields = missing,
        isComplete = missing.isEmpty(),
        emailValid = emailValid,
        selectedCvId = row.selectedCvId,
        selectedCvFilename = row.selectedCvFilename,
        selectedCvReason = row.selectedCvReason,
        selectedCvConfidence = row.selectedCvConfidence,
    )
}
